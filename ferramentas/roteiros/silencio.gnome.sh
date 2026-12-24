#!/usr/bin/env bash
# Silenciar as mensagens da Rami por uma hora, no GNOME de verdade, numa sessão isolada e sem tela: em silêncio só o pedido de aprovação aparece.
#   ferramentas/roteiros/silencio.gnome.sh        usa o programa de :desktop:createDistributable. A sessão é montada como em avisos.gnome.sh
set -uo pipefail
AQUI="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
if [ -z "${DENTRO:-}" ]; then
  T=$(mktemp -d "$HOME/.hermes/cache/scratch/silencio-XXXX"); mkdir -p $T/{cfg,data/applications,run,cache}; chmod 700 $T/run; X=$T/data/gnome-shell/extensions/prova@local; mkdir -p $X
  echo "{\"uuid\":\"prova@local\",\"name\":\"prova\",\"description\":\"x\",\"shell-version\":[\"$(gnome-shell --version | grep -oE '[0-9]+' | head -1)\"]}" > $X/metadata.json
  echo "import {Extension} from 'resource:///org/gnome/shell/extensions/extension.js'; export default class P extends Extension { enable() { global.context.unsafe_mode = true; } disable() {} }" > $X/extension.js
  printf '[Desktop Entry]\nType=Application\nName=Minha Vida\nExec=true\nStartupWMClass=minha-vida-app-minhavida-PrincipalKt\n' > $T/data/applications/minha-vida.desktop
  env -i HOME="$HOME" PATH="$PATH" USER="$USER" LANG=pt_BR.UTF-8 TMPDIR="${TMPDIR:-$T}" MV_FOTOS="${MV_FOTOS:-}" DENTRO=1 T=$T XDG_CONFIG_HOME=$T/cfg XDG_DATA_HOME=$T/data XDG_CACHE_HOME=$T/cache XDG_RUNTIME_DIR=$T/run XDG_CURRENT_DESKTOP=GNOME dbus-run-session -- bash "$0" "$@" 2>$T/bus.log; r=$?
  fusermount3 -uz $T/run/doc 2>/dev/null; fusermount3 -uz $T/run/gvfs 2>/dev/null; [ $r = 0 ] && rm -rf "$T" || echo "registros em $T"; exit $r
fi
P=8798; B=http://127.0.0.1:$P; F="${MV_FOTOS:-$HOME/Android/filas/fotos}/silencio-gnome"; mkdir -p "$F"; certos=0; falhas=0; export JAVA_HOME=$HOME/Android/jdk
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
for _ in $(seq 60); do curl -fs -o /dev/null $B/saude && break; sleep .25; done
abrir() { "$AQUI/android/desktop/build/compose/binaries/main/app/minha-vida/bin/minha-vida" >>$T/app.log 2>&1 & app=$!; for _ in $(seq 60); do W=$(xd search --name "^Minha Vida$" 2>/dev/null | tail -1); [ -n "$W" ] && break; sleep .5; done; sleep 5; xd windowmove $W 0 0 windowsize $W 1366 780 windowfocus $W; sleep 1; }
export LD_LIBRARY_PATH=$HOME/Android/xvfb/usr/lib/x86_64-linux-gnu; xd() { $HOME/Android/xvfb/usr/bin/xdotool "$@"; }
CK=$(curl -s -o /dev/null -D - $B/auth/dev | grep -oi 'mv_s=[^;]*'); api() { curl -s -X "$1" -H "cookie: $CK" -H "origin: $B" -H 'content-type: application/json' "$B$2" ${3:+-d "$3"}; }
decisoes() { curl -s -XPOST $B/teste/decisoes; }
# o GNOME tira o aviso no clique, antes de a resposta chegar ao servidor: espera chegar e mais 2 s, para ver se não vem outra
decidiu() { for _ in $(seq 20); do [ "$(decisoes)" = "$1" ] && break; sleep .5; done; sleep 2; d=$(decisoes); [ "$d" = "$1" ] || { echo "      decisões: $d"; return 1; }; }
nova() { C=$(api POST /api/hermes/conversas '{}' | grep -oE 'api_[A-Za-z0-9_]+' | head -1); api POST /api/hermes/conversas/$C/enviar "{\"texto\":\"$1\",\"modoDaConversa\":true}" >/dev/null; }
PREFS=$MV_PASTA/.local/share/prefs.properties; marca() { grep -oP "^silencio\.$1=\K\d+" $PREFS 2>/dev/null || echo 0; }; ms() { date +%s%3N; }
clicar() { xd mousemove "$1" "$2"; sleep .2; xd click 1; sleep 1.5; }
# sem janela à vista o GNOME abre a visão geral, que ficaria com os cliques
ajustes() { js "Main.overview.hide(); global.get_window_actors().map(a => a.meta_window).find(w => w.title === 'Minha Vida')?.activate(global.get_current_time()); 1" >/dev/null; sleep 2; clicar 46 757; }; minimizar() { xd windowminimize $W; sleep 2; }
# espera a mensagem existir no servidor e mais três perguntas do programa (de 8 em 8 s): só então "não avisou" quer dizer alguma coisa
calou() { for _ in $(seq 60); do api GET "/api/hermes/avisos?desde=1" | grep "“$1”" >/dev/null && break; sleep 1; done; api GET "/api/hermes/avisos?desde=1" | grep "“$1”" >/dev/null || { echo "      a mensagem não saiu"; return 1; }; sleep 25; ! avisos | grep "$1" >/dev/null; }
abrir; clicar 683 724; sleep 5; for _ in $(seq 20); do grep -qs '^t=' $MV_PASTA/.local/share/sessao.properties && break; sleep .5; done
ajustes; foto "$F/01-normal.png"; clicar 650 272; foto "$F/02-silenciado.png"; [ $(($(marca ate) - $(marca de))) = 3600000 ] && [ $(marca ate) -gt $(ms) ]; ok "silencia por uma hora, pela tela de Ajustes" $?; minimizar
nova "trabalho de contas chamado calada"; calou Calada; ok "em silêncio, a mensagem não notifica" $?
nova "trabalho aprovar chamado urgente"; vem "Precisa do seu OK: Urgente" 60; ok "em silêncio, o pedido aparece" $?; pedido; foto "$F/03-pedido.png"; clica Aprovar; decidiu "once"; ok "e o botão Aprovar vale" $?
antes=$(marca ate); kill -TERM $app; wait $app 2>/dev/null; abrir; ajustes; foto "$F/04-reaberto.png"; minimizar; nova "trabalho de contas chamado reaberta"; calou Reaberta && [ "$antes" = "$(marca ate)" ]; ok "fechar e abrir o programa mantém o silêncio" $?
ajustes; clicar 650 301; foto "$F/05-voltou.png"; [ $(marca ate) -le $(ms) ]; ok "\"Voltar a avisar\" tira" $?; minimizar
nova "trabalho de contas chamado seguinte"; vem "Terminou o “Seguinte”" 60; ok "a mensagem seguinte notifica" $?; foto "$F/06-seguinte.png"; ! avisos | grep -E "Calada|Reaberta|Terminou o “Urgente" >/dev/null; ok "e as que chegaram em silêncio não" $?
# o fim por conta própria: com o programa fechado, a hora em que acaba passa a ser daqui a pouco; daí em diante o relógio corre de verdade
ajustes; clicar 650 272; kill -TERM $app; wait $app 2>/dev/null; fim=$(($(ms) + 55000)); sed -i "s/^silencio.ate=.*/silencio.ate=$fim/" $PREFS; abrir; minimizar; nova "trabalho de contas chamado ultima"
for _ in $(seq 60); do api GET "/api/hermes/avisos?desde=1" | grep "“Ultima”" >/dev/null && break; sleep .5; done; [ $(ms) -lt $fim ]; ok "a última mensagem chegou ainda em silêncio" $?; while [ $(ms) -lt $((fim + 10000)) ]; do sleep 1; done
ajustes; foto "$F/07-acabou.png"; minimizar; nova "trabalho de contas chamado nova"; vem "Terminou o “Nova”" 60; ok "acabada a hora, a mensagem nova notifica" $?; ! avisos | grep "Ultima" >/dev/null; ok "e a que chegou em silêncio não" $?
! grep -E "Exception|^E/" $T/app.log; ok "sem erros no registro do app" $?
echo "FIM silencio-gnome: $certos ok, $falhas falhas"; [ "$falhas" = 0 ] && [ "$certos" -gt 0 ]
