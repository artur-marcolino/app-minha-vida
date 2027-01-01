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
controle() { # a mão que muda os ajustes do Hermes (servidor/controle) e o plugin que fecha o atalho do terminal. Falhar aqui não derruba o app: o Controle diz que está desligado
  [ -f servidor/controle/mao.mjs ] || return 0
  local p="$HOME/.hermes/plugins/minha-vida-permissao" s="${XDG_RUNTIME_DIR:-/run/user/$(id -u)}/minha-vida-controle.sock"
  if [ -d "$p" ] && ! cmp -s hermes/minha-vida-permissao/__init__.py "$p/__init__.py"; then
    [ -z "$anterior" ] || [ -f "$anterior/plugin-permissao.py" ] || cp "$p/__init__.py" "$anterior/plugin-permissao.py" # servidor/voltar.sh devolve este
    cp hermes/minha-vida-permissao/__init__.py "$p/__init__.py.novo" && mv "$p/__init__.py.novo" "$p/__init__.py" && echo "plugin de permissão atualizado"
  fi
  cp servidor/controle/minha-vida-controle.{socket,service} "$HOME/.config/systemd/user/" && systemctl --user daemon-reload && systemctl --user enable -q --now minha-vida-controle.socket && systemctl --user stop minha-vida-controle.service && systemctl --user start minha-vida-controle.socket \
    && [ "$(curl -s -o /dev/null -w '%{http_code}' -m 20 --unix-socket "$s" http://mao/config)" = 401 ] && echo "controle: no ar" || echo "ATENÇÃO: o Controle não subiu (journalctl --user -u minha-vida-controle)"
}
motor() { # a compressão que guarda a fala (docs/nativo/OPERACAO.md). Instalar não liga: quem liga é o ajuste "Resumir quando você para". Falhar aqui não derruba o app
  [ -f servidor/fala-guardada/__init__.py ] || return 0
  local p="$HOME/.hermes/plugins/fala-guardada"; diff -rq -x __pycache__ servidor/fala-guardada "$p" >/dev/null 2>&1 && return 0
  local n="$CASA/motor.novo" v="$CASA/motor.velho" # montado fora da pasta de plugins; a troca são dois "mv" seguidos, e o de antes volta se o segundo falhar
  rm -rf "$n" "$v" && cp -r servidor/fala-guardada "$n" && { [ ! -d "$p" ] || mv "$p" "$v"; } && { mv "$n" "$p" || { [ ! -d "$v" ] || mv "$v" "$p"; false; }; } && rm -rf "$v" && echo "motor da compressão: instalado (se o Hermes já tinha carregado um, o novo vale quando ele reiniciar)" || echo "ATENÇÃO: o motor da compressão não foi instalado"
}
carteiro() { # a caixa única: de qual assunto é cada fala (servidor/carteiro). Falhar aqui não derruba o app: sem ele, a caixa funciona como antes
  [ -f servidor/carteiro/carteiro.mjs ] || return 0
  cp servidor/carteiro/minha-vida-carteiro.{socket,service} "$HOME/.config/systemd/user/" && systemctl --user daemon-reload && systemctl --user enable -q --now minha-vida-carteiro.socket && systemctl --user stop minha-vida-carteiro.service && systemctl --user start minha-vida-carteiro.socket \
    && [ "$(curl -s -o /dev/null -w '%{http_code}' -m 20 -X POST --unix-socket "${XDG_RUNTIME_DIR:-/run/user/$(id -u)}/minha-vida-carteiro.sock" http://carteiro/acordar)" = 204 ] && echo "carteiro: no ar" || echo "ATENÇÃO: o carteiro não subiu (journalctl --user -u minha-vida-carteiro)"
}
boca() { # boca rápida: o Sonnet do papo leve na conversa por voz (servidor/boca). Falhar aqui não derruba o app: sem ela, o Opus responde tudo
  [ -f servidor/boca/boca.mjs ] || return 0
  cp servidor/boca/minha-vida-boca.{socket,service} "$HOME/.config/systemd/user/" && systemctl --user daemon-reload && systemctl --user enable -q --now minha-vida-boca.socket && systemctl --user stop minha-vida-boca.service && systemctl --user start minha-vida-boca.socket \
    && [ "$(curl -s -o /dev/null -w '%{http_code}' -m 20 -X POST --unix-socket "${XDG_RUNTIME_DIR:-/run/user/$(id -u)}/minha-vida-boca.sock" http://boca/acordar)" = 204 ] && echo "boca rápida: no ar" || echo "ATENÇÃO: a boca rápida não subiu (journalctl --user -u minha-vida-boca)"
}
voz() { # a voz da Rami: a porta fica aberta e o modelo só carrega quando alguém conversa por voz. Falhar aqui não derruba o app: ele fala com a voz do aparelho
  [ -f servidor/voz/motor.py ] || return 0
  local s="${XDG_RUNTIME_DIR:-/run/user/$(id -u)}/minha-vida-voz.sock"
  servidor/voz/preparar.sh && cp servidor/voz/{minha-vida-voz.socket,minha-vida-voz.service,voz.slice} "$HOME/.config/systemd/user/" && systemctl --user daemon-reload && systemctl --user enable -q --now minha-vida-voz.socket && systemctl --user stop minha-vida-voz.service 2>/dev/null && systemctl --user start minha-vida-voz.socket \
    && [ "$(curl -s -m 20 --unix-socket "$s" -d '{"texto":"Oi."}' http://voz/falar | wc -c)" -gt 10000 ] && echo "voz: no ar" || echo "ATENÇÃO: a voz da Rami não subiu (journalctl --user -u minha-vida-voz)"
}
oficina() { # a rodada da noite: o relógio chama a versão no ar. Quem liga e desliga a oficina é o botão dela, no banco. Falhar aqui não derruba o app
  [ -f servidor/oficina/minha-vida-oficina.timer ] || return 0
  cp servidor/oficina/minha-vida-oficina.{timer,service} "$HOME/.config/systemd/user/" && systemctl --user daemon-reload && systemctl --user enable -q --now minha-vida-oficina.timer && echo "oficina: agendada" || echo "ATENÇÃO: a rodada da oficina não foi agendada"
}
anterior=$(readlink "$CASA/atual" 2>/dev/null || true)
ln -sfn "$destino" "$CASA/atual"
systemctl --user restart minha-vida-app.service
for _ in $(seq 40); do
  # tem de ser ESTA versão respondendo, não outro programa na mesma porta
  if [ "$(curl -fsS -m 3 http://127.0.0.1:8795/saude 2>/dev/null)" = "{\"ok\":true,\"versao\":\"$c\"}" ]; then echo "no ar: $c"; ditado; voz; controle; carteiro; boca; oficina; motor; exit 0; fi
  sleep .5
done
echo "a versão $c não respondeu"
[ -n "$anterior" ] && servidor/sem-poda.sh "$anterior" && { ln -sfn "$anterior" "$CASA/atual"; systemctl --user restart minha-vida-app.service; echo "voltei para $(basename "$anterior")"; }
exit 1
