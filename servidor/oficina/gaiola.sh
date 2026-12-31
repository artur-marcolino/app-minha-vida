#!/usr/bin/env bash
# A caixa da oficina: sem rede e só com os arquivos que ela lê, todos só para leitura. Chave, soquete, Hermes, serviços e dados dele não existem aqui dentro.
# Só dá para escrever na pasta de saída, que não pode ser qualquer uma.
#   gaiola.sh <pasta de saída> <programa> [argumentos]
set -euo pipefail
[ $# -ge 2 ] || { echo "uso: gaiola.sh <pasta de saída> <programa> [argumentos]" >&2; exit 2; }
saida=$(realpath -e -- "$1"); shift
aqui=$(cd "$(dirname "$(realpath -e -- "${BASH_SOURCE[0]}")")/../.." && pwd -P); d="$HOME/servidor/minha-vida"
case "$saida/" in "$HOME/Documentos/plantao/oficina/"*|"$HOME/.hermes/cache/scratch/"*) ;; *) echo "gaiola: a oficina não pode escrever em $saida" >&2; exit 2;; esac
case "$aqui/" in "$saida"/*) echo "gaiola: a pasta de saída contém o próprio código" >&2; exit 2;; esac
case "$saida/" in "$aqui"/*) echo "gaiola: a pasta de saída fica dentro do próprio código" >&2; exit 2;; esac
command -v bwrap >/dev/null || { echo "gaiola: falta o bwrap; sem caixa a oficina não roda" >&2; exit 2; }
ver=()
so_ler() { local f; for f; do [ ! -e "$f" ] || ver+=(--ro-bind "$f" "$f"); done; }
so_ler /usr /etc/machine-id /etc/localtime /etc/passwd /etc/group /var/log/journal "$HOME/servidor/node"
so_ler "$aqui/package.json" "$aqui/servidor/oficina" "$aqui/src/historico.js" "$aqui/migrations/0032_oficina.sql"
so_ler "$HOME/servidor/qualidade/dados" "$d/dados/banco.sqlite" "$d/dados/banco.sqlite-wal" "$d/dados/banco.sqlite-shm" "$HOME/servidor/backup.log" "$HOME/servidor/vigia.log" "$HOME/.hermes/hub/caderno/licoes.json" "$HOME/Documentos/plantao/economia-80/para-o-painel.json"
so_ler "$HOME/Documentos/app-minha-vida/.git"
no_ar=$(readlink -f "$d/atual" 2>/dev/null || true)
exec bwrap --unshare-all --die-with-parent --new-session --clearenv \
  --symlink usr/bin /bin --symlink usr/lib /lib --symlink usr/lib64 /lib64 --proc /proc --dev /dev --tmpfs /tmp --dir "$HOME" \
  "${ver[@]}" --bind "$saida" "$saida" --chdir "$saida" --remount-ro / \
  --setenv HOME "$HOME" --setenv PATH "$HOME/servidor/node/bin:/usr/bin" --setenv LANG C.UTF-8 --setenv TZ America/Sao_Paulo --setenv NODE_NO_WARNINGS 1 \
  --setenv MV_SAIDA "$saida" --setenv MV_NO_AR "$(basename "${no_ar:--}")" \
  "$@"
