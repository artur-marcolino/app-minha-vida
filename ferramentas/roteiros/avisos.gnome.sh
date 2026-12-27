#!/usr/bin/env bash
# Notificações do app no GNOME de verdade, numa sessão isolada e sem tela, com o servidor de demonstração: o texto, e os botões clicados com o mouse virtual.
#   ferramentas/roteiros/avisos.gnome.sh        usa o programa de :desktop:createDistributable. Não toca na sessão nem nos dados do dono
set -uo pipefail
AQUI="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
if [ -z "${DENTRO:-}" ]; then
  T=$(mktemp -d "$HOME/.hermes/cache/scratch/gnome-XXXX"); mkdir -p $T/{cfg,data/applications,run,cache}; chmod 700 $T/run; X=$T/data/gnome-shell/extensions/prova@local; mkdir -p $X
  echo "{\"uuid\":\"prova@local\",\"name\":\"prova\",\"description\":\"x\",\"shell-version\":[\"$(gnome-shell --version | grep -oE '[0-9]+' | head -1)\"]}" > $X/metadata.json
  echo "import {Extension} from 'resource:///org/gnome/shell/extensions/extension.js'; export default class P extends Extension { enable() { global.context.unsafe_mode = true; } disable() {} }" > $X/extension.js
  printf '[Desktop Entry]\nType=Application\nName=Minha Vida\nExec=true\nStartupWMClass=minha-vida-app-minhavida-PrincipalKt\n' > $T/data/applications/minha-vida.desktop
  env -i HOME="$HOME" PATH="$PATH" USER="$USER" LANG=pt_BR.UTF-8 TMPDIR="${TMPDIR:-$T}" MV_FOTOS="${MV_FOTOS:-}" MV_NOVO="${MV_NOVO:-}" DENTRO=1 T=$T XDG_CONFIG_HOME=$T/cfg XDG_DATA_HOME=$T/data XDG_CACHE_HOME=$T/cache XDG_RUNTIME_DIR=$T/run XDG_CURRENT_DESKTOP=GNOME dbus-run-session -- bash "$0" "$@" 2>$T/bus.log; r=$?
  fusermount3 -uz $T/run/doc 2>/dev/null; fusermount3 -uz $T/run/gvfs 2>/dev/null; [ $r = 0 ] && rm -rf "$T" || echo "registros em $T"; exit $r
fi
P=8797; B=http://127.0.0.1:$P; F="${MV_FOTOS:-$HOME/Android/filas/fotos}/avisos-gnome"; mkdir -p "$F"; certos=0; falhas=0; export JAVA_HOME=$HOME/Android/jdk
ok() { if [ "$2" = 0 ]; then certos=$((certos + 1)); echo "ok    $1"; else falhas=$((falhas + 1)); echo "FALHA $1"; foto "$F/falha-$falhas.png"; fi; }
gsettings set org.gnome.shell enabled-extensions "['prova@local']"; gsettings set org.gnome.shell disable-user-extensions false; gsettings set org.gnome.shell welcome-dialog-last-shown-version 999
gnome-shell --headless --wayland-display=prova-0 --virtual-monitor 1366x820 >$T/gnome.log 2>&1 & gs=$!
(cd "$AQUI" && TZ=America/Sao_Paulo exec node ferramentas/servidor-teste.mjs $P >$T/servidor.log 2>&1) & sv=$!
trap 'kill -CONT $sv 2>/dev/null; kill ${app:-} $sv $gs 2>/dev/null; wait 2>/dev/null' EXIT
js() { gdbus call --session --dest org.gnome.Shell --object-path /org/gnome/Shell --method org.gnome.Shell.Eval "$1"; }
for _ in $(seq 60); do js '1+1' 2>/dev/null | grep "true, '2'" >/dev/null && break; sleep .5; done
js "Main.overview.hide(); globalThis.Clutter = imports.gi.Clutter; globalThis.St = imports.gi.St; globalThis.GLib = imports.gi.GLib; globalThis.R = Clutter.get_default_backend().get_default_seat().create_virtual_device(Clutter.InputDeviceType.POINTER_DEVICE); 1" >/dev/null
foto() { gdbus call --session --dest org.gnome.Shell.Screenshot --object-path /org/gnome/Shell/Screenshot --method org.gnome.Shell.Screenshot.Screenshot false false "$1" >/dev/null && echo "      $1"; }
avisos() { js 'JSON.stringify(Main.messageTray.getSources().flatMap(s => s.notifications.map(n => [s.title, n.title, n.body, n.actions.map(a => a.label ?? a._label)])))'; }
vem() { for _ in $(seq ${2:-40}); do avisos | grep "$1" >/dev/null && return 0; sleep 1; done; return 1; }
some() { for _ in $(seq ${2:-25}); do avisos | grep "$1" >/dev/null || return 0; sleep 1; done; return 1; }
# só o pedido na tela, com alguém mexendo no mouse: parado, o GNOME segura o aviso anterior
pedido() { js "Main.messageTray.getSources().forEach(s => s.notifications.filter(n => !n.title.startsWith('Precisa')).forEach(n => n.destroy())); 1" >/dev/null; for i in $(seq 24); do js "R.notify_absolute_motion(GLib.get_monotonic_time(), 200 + $i * 9, 600); 1" >/dev/null; sleep .5; js "Main.messageTray._notification?.title ?? ''" | grep Precisa >/dev/null && break; done; sleep 1.5; }
clica() { js "(() => { let alvo = null; const ver = a => { if (a.visible === false) return; if (a instanceof St.Button && a.mapped && (a.label === '$1' || a.get_child?.()?.text === '$1')) alvo = a; a.get_children().forEach(ver); }; ver(Main.layoutManager.uiGroup); if (!alvo) return 'sem botão'; const [x, y] = alvo.get_transformed_position(), [w, h] = alvo.get_transformed_size(); const t = () => GLib.get_monotonic_time(); R.notify_absolute_motion(t(), x + w / 2, y + h / 2); for (let i = 0; i < ${2:-1}; i++) { R.notify_button(t(), 1, 1); R.notify_button(t(), 1, 0); } return 'cliquei'; })()" | grep cliquei >/dev/null; }
export WAYLAND_DISPLAY=; XAUTHORITY=$(ls $T/run/.mutter-Xwaylandauth.* 2>/dev/null | head -1); DISPLAY=$(grep -oE "display '?:[0-9]+|public X11 display :[0-9]+" $T/gnome.log | grep -oE ":[0-9]+" | head -1); export XAUTHORITY DISPLAY MV_TESTE=$B MV_PASTA=$T/casa SKIKO_RENDER_API=SOFTWARE; mkdir -p $MV_PASTA
NOME="Minha Vida"; ENTRAR_Y=724; [ -n "$MV_NOVO" ] && { NOME="Minha Vida Novo"; ENTRAR_Y=555; mkdir -p $T/casa/.local/share; echo "avisos=true" >$T/casa/.local/share/prefs.properties; } # MV_NOVO=1: o app novo, onde os avisos nascem desligados enquanto o de sempre existir
for _ in $(seq 60); do curl -fs -o /dev/null $B/saude && break; sleep .25; done
"$AQUI/android/desktop/build/compose/binaries/main/app/minha-vida/bin/minha-vida" >$T/app.log 2>&1 & app=$!
export LD_LIBRARY_PATH=$HOME/Android/xvfb/usr/lib/x86_64-linux-gnu; xd() { $HOME/Android/xvfb/usr/bin/xdotool "$@"; }
sleep 9; CK=$(curl -s -o /dev/null -D - $B/auth/dev | grep -oi 'mv_s=[^;]*'); api() { curl -s -X "$1" -H "cookie: $CK" -H "origin: $B" -H 'content-type: application/json' "$B$2" ${3:+-d "$3"}; }
decisoes() { curl -s -XPOST $B/teste/decisoes; }
# o GNOME tira o aviso no clique, antes de a resposta chegar ao servidor: espera chegar e mais 2 s, para ver se não vem outra
decidiu() { for _ in $(seq 20); do [ "$(decisoes)" = "$1" ] && break; sleep .5; done; sleep 2; d=$(decisoes); [ "$d" = "$1" ] || { echo "      decisões: $d"; return 1; }; }
nova() { C=$(api POST /api/hermes/conversas '{}' | grep -oE 'api_[A-Za-z0-9_]+' | head -1); api POST /api/hermes/conversas/$C/enviar "{\"texto\":\"$1\",\"modoDaConversa\":true}" >/dev/null; }
outro() { python3 -I - "$B" "$CK" "$1" "$C" <<'PY'
import json, sys, time, urllib.request
b, ck, sim, conversa = sys.argv[1:]
def p(m, u, d=None): return json.load(urllib.request.urlopen(urllib.request.Request(b + u, method=m, data=json.dumps(d).encode() if d is not None else None, headers={'cookie': ck, 'origin': b, 'content-type': 'application/json'})))
for _ in range(30):
    a = [x for x in p('GET', '/api/hermes/avisos?desde=1')['pedidos'] if x['conversa'] == conversa]
    if a: break
    time.sleep(1)
p('POST', f"/api/hermes/execucoes/{a[-1]['run']}/aprovacao", {'request_id': a[-1]['id'], 'escolha': sim})
PY
}
W=$(xd search --name "^$NOME$" | tail -1); xd windowmove $W 0 0 windowsize $W 1366 780 windowfocus $W mousemove 683 $ENTRAR_Y click 1; sleep 5; foto "$F/01-aberto.png"; xd windowminimize $W; sleep 3
nova "trabalho de gastos"; vem "Terminou o" 60; ok "a mensagem da Rami aparece no GNOME, com o texto" $?; foto "$F/02-mensagem.png"
nova "trabalho aprovar um"; vem "Precisa do seu OK" 60; ok "o pedido aparece" $?; pedido; foto "$F/03-pedido.png"; clica Aprovar 2; some "Precisa do seu OK" 20; ok "sai depois de aprovar" $?; decidiu "once"; ok "toque duplo aprova uma vez" $?
nova "trabalho aprovar dois"; vem "Precisa do seu OK" 60; pedido; clica Recusar; some "Precisa do seu OK" 20; decidiu "once deny"; ok "a recusa chega" $?
nova "trabalho aprovar tres"; vem "Precisa do seu OK" 60; outro once; some "Precisa do seu OK" 20; ok "respondido em outro aparelho: sai sozinho" $?
# o app também descobre sozinho, de 8 em 8 s: se o aviso saiu antes do clique, faz outro pedido
for t in quatro cinco seis; do nova "trabalho aprovar $t"; vem "Precisa do seu OK" 60; pedido; outro deny; sleep .6; n=$(decisoes); clica Aprovar && break; done
vem "já foi respondido" 10; ok "vencido: diz que não vale" $?; [ "$n" = "$(decisoes)" ]; ok "e não aprova nada" $?
kill -TERM $app; sleep 4; avisos | grep "Precisa do seu OK" >/dev/null; [ $? = 1 ]; ok "fechar o programa tira os botões" $?
echo "FIM avisos-gnome: $certos ok, $falhas falhas"; [ "$falhas" = 0 ] && [ "$certos" -gt 0 ]
