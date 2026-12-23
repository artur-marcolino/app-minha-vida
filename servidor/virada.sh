#!/usr/bin/env bash
# Virada para o notebook (uma vez). O endereço público passa a repassar ao notebook; só depois o banco é exportado, então nada grava dos dois lados.
#   servidor/virada.sh <id da versão que está no ar>       se algo falhar antes do fim, volta sozinho para ela
set -uo pipefail
RAIZ="$(cd "$(dirname "$0")/.." && pwd)"; CASA="$HOME/servidor/minha-vida"; ANTIGA="${1:?id da versão no ar}"
export PATH="$HOME/servidor/node/bin:$HOME/.local/bin:$PATH" CI=1
URL=https://minha-vida.minha-vida-app.workers.dev; hora=$(date +%Y%m%d-%H%M); T="$CASA/virada-$hora"; umask 077
diz() { printf '%s %s\n' "$(date +%T)" "$*"; }
w() { npx --no-install wrangler "$@"; }
cd "$RAIZ"; mkdir -p "$T"; cortou=0; pronto=0
voltar() {
  [ "$pronto" = 1 ] && return
  diz "FALHOU. Voltando."
  systemctl --user stop minha-vida-app.service
  sed -i 's/^MV_AGENDA=.*/MV_AGENDA="0"/' "$CASA/ambiente.env"
  [ -d "$CASA/dados-sombra-$hora" ] && { mv "$CASA/dados" "$T/dados-que-falhou"; mv "$CASA/dados-sombra-$hora" "$CASA/dados"; }
  if [ "$cortou" = 1 ]; then
    w versions deploy "$ANTIGA@100%" --name minha-vida -y --message "volta da virada" >/dev/null 2>&1 && w triggers deploy -c wrangler.jsonc >/dev/null 2>&1
    sleep 8; diz "endereço público: $(curl -s -o /dev/null -w '%{http_code}' "$URL/api/me") versão $(curl -s "$URL/sw.js" | grep -m1 -o 'mv-v[0-9a-z-]*')"
  fi
  systemctl --user start minha-vida-app.service
}
trap voltar EXIT
falha() { diz "ERRO: $*"; exit 1; }
exportar() { w d1 export minha-vida --remote --output "$1" >/dev/null 2>&1 && [ -s "$1" ]; }

grep -q '^GOOGLE_CLIENT_SECRET=' "$CASA/ambiente.env" || falha "faltam segredos no ambiente.env"
[ "$(w deployments list --name minha-vida --json 2>/dev/null | python3 -I -c 'import json,sys; print(sorted(json.load(sys.stdin),key=lambda x:x["created_on"])[-1]["versions"][0]["version_id"])')" = "$ANTIGA" ] || falha "a versão no ar não é $ANTIGA"

diz "1. adiantando os anexos, com tudo ainda no ar"
exportar "$T/antes.sql" || falha "exportação"
node servidor/trazer.mjs banco "$T/antes.sql" "$T/previa" >/dev/null || falha "banco de prévia"
cp -a "$CASA/dados/arquivos" "$T/previa/arquivos"
AGENT_TOKEN=$(node -e 'import(process.argv[1]).then(m=>process.stdout.write(m.lerEnv(require("fs").readFileSync(process.argv[2],"utf8")).AGENT_TOKEN))' "$RAIZ/servidor/index.mjs" "$CASA/ambiente.env") node servidor/trazer.mjs arquivos "$T/previa" "$URL" | cut -c1-300 || falha "anexos"

diz "2. corte: o endereço público deixa de gravar na Cloudflare"
systemctl --user stop minha-vida-app.service
sed 's/"minha-vida-porta"/"minha-vida"/; s/"workers_dev": true,/"workers_dev": true, "triggers": { "crons": [] },/' porta/wrangler.jsonc > porta/.virada.jsonc
cortou=1; w deploy -c porta/.virada.jsonc > "$T/deploy.log" 2>&1; r=$?; rm -f porta/.virada.jsonc; [ $r = 0 ] || { tail -5 "$T/deploy.log"; falha "publicação da porta"; }
n=0; for _ in $(seq 60); do if curl -s -m 10 "$URL/api/me" | grep -q casa_fora; then n=$((n+1)); else n=0; fi; [ $n -ge 6 ] && break; sleep 2; done; [ $n -ge 6 ] || falha "a porta não assumiu"

diz "3. exportação final, até duas saírem iguais"
sleep 45; exportar "$T/a.sql" || falha "exportação final"; igual=0
for _ in 1 2 3 4 5; do sleep 25; exportar "$T/b.sql" || falha "exportação final"; if [ "$(sort "$T/a.sql" | sha256sum)" = "$(sort "$T/b.sql" | sha256sum)" ]; then igual=1; break; fi; mv "$T/b.sql" "$T/a.sql"; done
[ $igual = 1 ] || falha "o D1 continua mudando"
cp "$T/b.sql" "$HOME/backups/d1-na-virada-$hora.sql"
node servidor/trazer.mjs banco "$T/b.sql" "$T/dados" || falha "banco final"
mv "$T/previa/arquivos" "$T/dados/arquivos"
# anexo que tenha chegado depois da prévia vem direto do KV
sqlite() { python3 -I -c 'import sqlite3,sys; [print(*r) for r in sqlite3.connect("file:"+sys.argv[1]+"?mode=ro",uri=True).execute(sys.argv[2])]' "$@"; }
while read -r id tam; do
  [ "$(stat -c %s "$T/dados/arquivos/$id" 2>/dev/null)" = "$tam" ] && continue
  w kv key get "$id" --namespace-id 561b07d9c41c46b19df6fb9a0ed5d8c8 --remote > "$T/dados/arquivos/$id" 2>/dev/null
  [ "$(stat -c %s "$T/dados/arquivos/$id")" = "$tam" ] || falha "anexo $id incompleto"; diz "anexo $id veio do KV"
done < <(sqlite "$T/dados/banco.sqlite" "SELECT id, tamanho FROM hermes_arq")
[ -d "$CASA/dados/aplicativo" ] && cp -a "$CASA/dados/aplicativo" "$T/dados/"

diz "4. o notebook assume"
mv "$CASA/dados" "$CASA/dados-sombra-$hora" && mv "$T/dados" "$CASA/dados" || falha "troca das pastas"
sed -i 's/^MV_AGENDA=.*/MV_AGENDA="1"/' "$CASA/ambiente.env"
systemctl --user start minha-vida-app.service
for _ in $(seq 40); do curl -fs -m 3 "$URL/saude" 2>/dev/null | grep -q '"ok":true' && break; sleep 1; done
curl -fs -m 5 "$URL/saude" | grep -q '"ok":true' || falha "o notebook não respondeu pelo endereço público"
[ "$(curl -s -o /dev/null -w '%{http_code}' "$URL/api/me")" = 401 ] || falha "a API não respondeu como devia"
[ "$(curl -s "$URL/sw.js" | sha256sum)" = "$(sha256sum < "$CASA/atual/dist/sw.js")" ] || falha "o app web servido não é o do notebook"
pronto=1; diz "PRONTO: $(curl -s "$URL/saude")"
