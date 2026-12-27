#!/usr/bin/env bash
# O instalador e o registro do GitHub são públicos: falha se entrar segredo ou a arte da Eldreda. Roda nos dois modos do Windows, antes de guardar qualquer arquivo.
set -uo pipefail
cd "$(dirname "$0")/.."
command -v jar >/dev/null || PATH="$HOME/Android/jdk/bin:$PATH" # no notebook
PROIBIDO='estela-arte|eldreda|\.env$|\.jks$|\.keystore$|assinatura\.|dev\.vars|\.pem$|\.p12$'
find android/desktop/build/compose -name '*.jar' | while read -r j; do jar tf "$j"; done | sort -u > dentro.txt; echo "$(wc -l < dentro.txt) arquivos no instalador"
if grep -iE "$PROIBIDO" dentro.txt; then echo 'isto não pode ser publicado'; exit 1; fi
grep 'zzz/dados.json' dentro.txt >/dev/null || { echo 'o conteúdo do instalador não foi lido'; exit 1; }
# e o que foi enviado ao repositório
if git ls-files | grep -iE "$PROIBIDO" | grep -vE '^docs/|\.example$'; then echo 'arquivo proibido no repositório'; exit 1; fi
echo 'nada proibido'
