#!/usr/bin/env bash
# Uma Rami só no servidor do notebook. Liga, volta e mostra o estado. Não apaga nada: memórias, conversas e perfis ficam onde estão.
#   servidor/rami.sh ligar            Rami única com agentes (precisa da versão nova já instalada por instalar.sh)
#   servidor/rami.sh voltar           Rami e Hermes separados, como antes; os agentes já registrados continuam no banco
#   servidor/rami.sh voltar <commit>  o mesmo e ainda troca o servidor para uma versão antiga de ~/servidor/minha-vida/versoes
#   servidor/rami.sh estado
# Para ensaiar fora do ar: MV_CASA, HERMES_CASA, HERMES_CMD, MV_SERVICO, MV_URL.
set -euo pipefail
AQUI="$(cd "$(dirname "$0")/.." && pwd)"; CASA="${MV_CASA:-$HOME/servidor/minha-vida}"; H="${HERMES_CASA:-$HOME/.hermes}"; URL="${MV_URL:-http://127.0.0.1:8795}"
HERMES="${HERMES_CMD:-$HOME/.local/bin/hermes}"; AMB="$CASA/ambiente.env"; P=minha-vida-permissao
reiniciar() { if [ -n "${MV_SERVICO:-}" ]; then $MV_SERVICO; else systemctl --user restart minha-vida-app.service; fi; }
# 200 = a rota da Rami única existe; 404 = servidor no jeito antigo
rota() { curl -s -o /dev/null -m 3 -w '%{http_code}' -H "authorization: Bearer $(sed -nE 's/^AGENT_TOKEN="?([^"]*)"?$/\1/p' "$AMB")" "$URL/api/agente/permissao?sessao=x" || true; }
esperar() { for _ in $(seq 40); do [ "$(rota)" = "$1" ] && return 0; sleep .5; done; return 1; }
sem_chave() { local t; t=$(mktemp "$CASA/.ambiente.XXXX"); grep -vE '^(RAMI_UNA|MV_FICHA)=' "$AMB" >"$t"; chmod 600 "$t"; mv "$t" "$AMB"; }
estado() { [ "$(rota)" = 200 ] && echo "Rami única ligada" || echo "Rami e Hermes separados"; echo "versão: $(basename "$(readlink "$CASA/atual" 2>/dev/null || echo '?')")"; }
case "${1:-}" in
ligar)
  [ -f "$CASA/atual/src/una.js" ] || { echo "a versão instalada ainda não tem a Rami única: rode servidor/instalar.sh"; exit 1; }
  mkdir -p "$H/plugins/$P"; cp "$AQUI/hermes/$P/plugin.yaml" "$AQUI/hermes/$P/__init__.py" "$H/plugins/$P/"
  sem_chave; printf 'RAMI_UNA="1"\nMV_FICHA="%s"\n' "$H/profiles/rami/memories/USER.md" >>"$AMB"
  reiniciar
  if esperar 200 && "$HERMES" plugins enable "$P" >/dev/null; then estado; else echo "não respondeu, voltando"; "$0" voltar; exit 1; fi ;;
voltar)
  "$HERMES" plugins disable "$P" >/dev/null 2>&1 || true
  sem_chave
  if [ -n "${2:-}" ]; then [ -d "$CASA/versoes/$2" ] || { echo "não achei a versão $2"; exit 1; }; ln -sfn "$CASA/versoes/$2" "$CASA/atual"; fi
  reiniciar; esperar 404 || { echo "o servidor não respondeu como esperado"; exit 1; }
  estado ;;
estado) estado ;;
*) sed -n '2,7p' "$0"; exit 2 ;;
esac
