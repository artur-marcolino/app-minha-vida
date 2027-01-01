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
if [ ! -f "$destino/servidor/oficina/minha-vida-oficina.timer" ] && [ -f "$HOME/.config/systemd/user/minha-vida-oficina.timer" ]; then
  # desligar enquanto o servidor de agora ainda responde: é ele que para o agente que estiver preparando. A versão antiga não conhece o crivo e mostraria o resultado sem ele
  python3 "$CASA/atual/servidor/rami/minha_vida.py" oficina desligar >/dev/null 2>&1 && echo "oficina: desligada, sem agente preparando" || echo "ATENÇÃO: não consegui desligar a oficina; veja se há um agente \"Oficina: ...\" trabalhando e pare-o"
  systemctl --user disable -q --now minha-vida-oficina.timer || true; systemctl --user stop minha-vida-oficina.service 2>/dev/null || true; echo "oficina: a rodada da noite foi desligada"
fi
if [ ! -f "$destino/servidor/voz/motor.py" ] && [ -f "$HOME/.config/systemd/user/minha-vida-voz.socket" ]; then
  systemctl --user disable -q --now minha-vida-voz.socket || true; systemctl --user stop minha-vida-voz.service 2>/dev/null || true; echo "voz: desligada (o app fala com a voz do aparelho)"
fi
if [ ! -f "$destino/servidor/carteiro/carteiro.mjs" ] && [ -f "$HOME/.config/systemd/user/minha-vida-carteiro.socket" ]; then
  systemctl --user disable -q --now minha-vida-carteiro.socket || true; systemctl --user stop minha-vida-carteiro.service 2>/dev/null || true; echo "carteiro: desligado"
fi
if [ ! -f "$destino/servidor/boca/boca.mjs" ] && [ -f "$HOME/.config/systemd/user/minha-vida-boca.socket" ]; then
  systemctl --user disable -q --now minha-vida-boca.socket || true; systemctl --user stop minha-vida-boca.service 2>/dev/null || true; echo "boca rápida: desligada (o Opus responde tudo)"
fi
[ ! -f "$destino/plugin-permissao.py" ] || cmp -s "$destino/plugin-permissao.py" "$plugin" || { cp "$destino/plugin-permissao.py" "$plugin.novo" && mv "$plugin.novo" "$plugin" && echo "plugin de permissão: voltou ao que era"; }
# a compressão na pausa mora no Hermes, não aqui: voltar o servidor não a desliga. Quem desliga é o ajuste dela
motor="$HOME/.hermes/plugins/fala-guardada"; dela="$destino/servidor/fala-guardada"; n="$CASA/motor.novo"; velho="$CASA/motor.velho"
if [ -d "$dela" ] && ! diff -rq -x __pycache__ "$dela" "$motor" >/dev/null 2>&1; then
  rm -rf "$n" "$velho" && cp -r "$dela" "$n" && { [ ! -d "$motor" ] || mv "$motor" "$velho"; } && { mv "$n" "$motor" || { [ ! -d "$velho" ] || mv "$velho" "$motor"; false; }; } && rm -rf "$velho" && echo "motor da compressão: o desta versão (vale quando o Hermes reiniciar)" || echo "ATENÇÃO: o motor da compressão não voltou"
elif [ ! -d "$dela" ] && [ -d "$motor" ]; then echo "compressão na pausa: continua como estiver. Nesta versão, para desligar: Controle, Avançado, compression.idle_compact_after_seconds em 0 e context.engine em compressor"; fi
"$(dirname "$(realpath "$0")")/sem-poda.sh" "$destino"
ln -sfn "$destino" "$CASA/atual"; systemctl --user restart minha-vida-app.service
for _ in $(seq 40); do
  [ "$(curl -fsS -m 3 http://127.0.0.1:8795/saude 2>/dev/null)" != "{\"ok\":true,\"versao\":\"$v\"}" ] || { echo "no ar: $v"; exit 0; }
  sleep .5
done
echo "a versão $v não respondeu (journalctl --user -u minha-vida-app)"; exit 1
