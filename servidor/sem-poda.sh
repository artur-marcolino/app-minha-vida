#!/usr/bin/env bash
# Antes de pôr no ar uma versão ANTIGA: até 30/12/2026 a "Nova conversa" tinha 200 vagas para tudo, e as conversas de agentes tiravam do lugar as antigas do dono.
# Com o banco de hoje a versão antiga apagaria conversas do dono de uma vez. Aqui o limite dessa versão sobe até não alcançar ninguém. Quem usa: voltar.sh e instalar.sh, na volta.   servidor/sem-poda.sh <pasta da versão>
set -euo pipefail
f="$1/src/hermes.js"
if grep -q "NOT IN (SELECT id FROM hermes_conv ORDER BY updated DESC LIMIT ?)" "$f"; then
  sed -i 's/^const MAX_CONVERSAS = 200;$/const MAX_CONVERSAS = 1e6; \/\/ posto por servidor\/sem-poda.sh na volta: com 200, esta versão apagaria conversas do dono/' "$f"
  grep -q "^const MAX_CONVERSAS = 1e6;" "$f" || { echo "não consegui proteger as conversas nesta versão: não vou voltar para ela"; exit 1; }
  echo "conversas: nesta versão, a \"Nova conversa\" deixou de apagar as antigas"
fi
