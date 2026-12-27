#!/usr/bin/env bash
# Volta o servidor para uma versão que já esteve no ar:   servidor/voltar.sh <commit, como em ~/servidor/minha-vida/versoes>
# Os dados não são tocados: o banco migrado abre na versão antiga, e o que o app novo gravou fica guardado (tools/prova/ensaio-publicar.mjs).
# Versão de antes do Controle: a porta dele é fechada e o plugin de permissão volta ao que era (quem o carrega é o Hermes, no próximo reinício dele).
set -euo pipefail
CASA="$HOME/servidor/minha-vida"; v="${1:-}"; destino="$CASA/versoes/$v"; plugin="$HOME/.hermes/plugins/minha-vida-permissao/__init__.py"
[ -n "$v" ] && [ -f "$destino/servidor/index.mjs" ] || { echo "diga uma destas versões:"; ls -1t "$CASA/versoes"; exit 1; }
if [ ! -f "$destino/servidor/controle/mao.mjs" ] && [ -f "$HOME/.config/systemd/user/minha-vida-controle.socket" ]; then
  systemctl --user disable -q --now minha-vida-controle.socket || true; systemctl --user stop minha-vida-controle.service 2>/dev/null || true; echo "controle: desligado"
fi
[ ! -f "$destino/plugin-permissao.py" ] || cmp -s "$destino/plugin-permissao.py" "$plugin" || { cp "$destino/plugin-permissao.py" "$plugin.novo" && mv "$plugin.novo" "$plugin" && echo "plugin de permissão: voltou ao que era"; }
ln -sfn "$destino" "$CASA/atual"; systemctl --user restart minha-vida-app.service
for _ in $(seq 40); do
  [ "$(curl -fsS -m 3 http://127.0.0.1:8795/saude 2>/dev/null)" != "{\"ok\":true,\"versao\":\"$v\"}" ] || { echo "no ar: $v"; exit 0; }
  sleep .5
done
echo "a versão $v não respondeu (journalctl --user -u minha-vida-app)"; exit 1
