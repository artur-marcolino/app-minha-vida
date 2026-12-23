#!/usr/bin/env bash
# Cópia fora de casa: o banco do dia e os anexos novos vão para um depósito KV só disso, na conta Cloudflare do dono.
#   servidor/fora.sh <banco.sqlite conferido> <pasta dos anexos>       servidor/fora.sh --trazer <destino.sqlite> [AAAA-MM-DD]
# Os anexos de antes da virada já estão no KV antigo (minha-vida-arquivos), que ficou intacto: só sobem os que faltam nos dois.
set -euo pipefail
umask 077
export PATH="$HOME/servidor/node/bin:$HOME/.local/bin:$PATH" CI=1
COFRE="$(cat "$HOME/servidor/minha-vida/cofre.id")"; ANTIGO=561b07d9c41c46b19df6fb9a0ed5d8c8
cd "${PROJETO_NATIVO:-$HOME/Documentos/app-minha-vida-nativo}"
kv() { npx --no-install wrangler kv key "$@" --remote; }
T="$(mktemp -d "$HOME/servidor/minha-vida/.fora-XXXX")"; trap 'rm -rf "$T"' EXIT
nomes() { kv list --namespace-id "$1" 2>/dev/null | python3 -I -c 'import json,sys; [print(k["name"]) for k in json.load(sys.stdin)]'; }
if [ "$1" = --trazer ]; then
  dia="${3:-$(nomes "$COFRE" | sed -n 's/^banco://p' | sort | tail -1)}"
  kv get "banco:$dia" --namespace-id "$COFRE" > "$T/b.gz" 2>/dev/null; gzip -dc "$T/b.gz" > "$2"; echo "trouxe o banco de $dia"; exit 0
fi
dia=$(date +%F); gzip -9c "$1" > "$T/ida.gz"
[ "$(stat -c %s "$T/ida.gz")" -lt 25000000 ] || { echo "banco grande demais para o KV"; exit 1; }
kv put "banco:$dia" --path "$T/ida.gz" --namespace-id "$COFRE" --ttl 5184000 >/dev/null 2>&1
# só vale depois de baixar de novo e comparar
kv get "banco:$dia" --namespace-id "$COFRE" > "$T/volta.gz" 2>/dev/null
cmp -s "$T/ida.gz" "$T/volta.gz" || { sleep 65; kv get "banco:$dia" --namespace-id "$COFRE" > "$T/volta.gz" 2>/dev/null; cmp -s "$T/ida.gz" "$T/volta.gz" || { echo "o banco subiu diferente"; exit 1; }; }
{ nomes "$COFRE" | sed -n 's/^arq://p'; nomes "$ANTIGO"; } | sort -u > "$T/tem"; [ -s "$T/tem" ] || { echo "não li a lista de anexos"; exit 1; }
n=0; while read -r a; do kv put "arq:$a" --path "$2/$a" --namespace-id "$COFRE" >/dev/null 2>&1; n=$((n+1)); done < <(ls "$2" | grep -v parcial | sort | comm -23 - "$T/tem")
echo "banco de $dia conferido ($(du -h "$T/ida.gz" | cut -f1)), $n anexos novos"
