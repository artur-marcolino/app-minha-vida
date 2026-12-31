#!/usr/bin/env bash
# Roda o motor da oficina dentro da caixa. O relógio (minha-vida-oficina.timer) chama "noite"; o resto é à mão.   oficina.sh noite | ensaio | placar | ligar | desligar | responder ... | conferir ...
set -euo pipefail
for x; do case "$x" in -h|--help|ajuda) sed -n '2p' "$0" | cut -c3-; exit 0;; esac; done # em qualquer posição: pedir ajuda nunca executa, nem abre a caixa
aqui=$(cd "$(dirname "$(realpath -e -- "${BASH_SOURCE[0]}")")" && pwd -P); saida="${MV_OFICINA:-$HOME/Documentos/plantao/oficina}"
mkdir -p "$saida"
exec "$aqui/gaiola.sh" "$saida" node "$aqui/oficina.mjs" "$@"
