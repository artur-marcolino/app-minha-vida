#!/usr/bin/env bash
# Instala no notebook a versão desta pasta: testa, monta em ~/servidor/minha-vida/versoes/<commit>, troca, reinicia e confere.
# Se a versão nova não responder, volta sozinha para a anterior. Os dados (~/servidor/minha-vida/dados) nunca são tocados aqui.
set -euo pipefail
RAIZ="$(cd "$(dirname "$0")/.." && pwd)"; CASA="$HOME/servidor/minha-vida"; NODE="$HOME/servidor/node/bin"
export PATH="$NODE:$PATH"
cd "$RAIZ"
[ -z "$(git status --porcelain --untracked-files=no)" ] || { echo "há mudança sem commit"; exit 1; }
[ -f "$CASA/ambiente.env" ] || { echo "falta $CASA/ambiente.env (veja docs/nativo/OPERACAO.md)"; exit 1; }
c=$(git rev-parse --short=10 HEAD); destino="$CASA/versoes/$c"
npm run -s build >/dev/null
npm run -s check >/dev/null
TZ=UTC npm test 2>&1 | grep -E '^ℹ (pass|fail)'; [ "${PIPESTATUS[0]}" = 0 ]
[ -d dist/estela-arte ] || { echo "dist sem a arte (public/estela-arte)"; exit 1; }
if [ ! -d "$destino" ]; then
  t="$destino.parcial"; mkdir -p "$t"
  git archive HEAD src servidor migrations package.json package-lock.json | tar -x -C "$t"
  cp -r dist "$t/dist"
  (cd "$t" && npm ci --omit=dev --ignore-scripts --silent)
  mv "$t" "$destino"
fi
ditado() { # o reconhecedor de voz: a porta dele fica aberta e o modelo só carrega quando alguém dita. Falhar aqui não derruba o app
  [ -f servidor/ditado/motor.py ] || return 0
  servidor/ditado/preparar.sh && cp servidor/ditado/minha-vida-ditado.{socket,service} "$HOME/.config/systemd/user/" && systemctl --user daemon-reload && systemctl --user enable -q --now minha-vida-ditado.socket && systemctl --user stop minha-vida-ditado.service && systemctl --user start minha-vida-ditado.socket \
    && curl -fsS -m 15 http://127.0.0.1:8798/saude >/dev/null && echo "ditado: no ar" || echo "ATENÇÃO: o ditado não subiu (journalctl --user -u minha-vida-ditado)"
}
anterior=$(readlink "$CASA/atual" 2>/dev/null || true)
ln -sfn "$destino" "$CASA/atual"
systemctl --user restart minha-vida-app.service
for _ in $(seq 40); do
  # tem de ser ESTA versão respondendo, não outro programa na mesma porta
  if [ "$(curl -fsS -m 3 http://127.0.0.1:8795/saude 2>/dev/null)" = "{\"ok\":true,\"versao\":\"$c\"}" ]; then echo "no ar: $c"; ditado; exit 0; fi
  sleep .5
done
echo "a versão $c não respondeu"
[ -n "$anterior" ] && { ln -sfn "$anterior" "$CASA/atual"; systemctl --user restart minha-vida-app.service; echo "voltei para $(basename "$anterior")"; }
exit 1
