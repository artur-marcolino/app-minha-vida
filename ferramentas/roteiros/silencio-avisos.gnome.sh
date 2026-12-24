#!/usr/bin/env bash
# Em silêncio (Ajustes, "Silenciar por 1 hora"), no GNOME de verdade: a mensagem não notifica, o pedido de aprovação sim, com os botões; com "Voltar a avisar", a seguinte notifica. A sessão é a mesma de avisos.gnome.sh.
#   ferramentas/roteiros/silencio-avisos.gnome.sh        usa o programa de :desktop:createDistributable. Não toca na sessão nem nos dados do dono
set -uo pipefail
AQUI="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
if [ -z "${DENTRO:-}" ]; then
  T=$(mktemp -d "$HOME/.hermes/cache/scratch/gnome-XXXX"); mkdir -p $T/{cfg,data/applications,run,cache}; chmod 700 $T/run; X=$T/data/gnome-shell/extensions/prova@local; mkdir -p $X
  echo "{\"uuid\":\"prova@local\",\"name\":\"prova\",\"description\":\"x\",\"shell-version\":[\"$(gnome-shell --version | grep -oE '[0-9]+' | head -1)\"]}" > $X/metadata.json
  echo "import {Extension} from 'resource:///org/gnome/shell/extensions/extension.js'; export default class P extends Extension { enable() { global.context.unsafe_mode = true; } disable() {} }" > $X/extension.js
  printf '[Desktop Entry]\nType=Application\nName=Minha Vida\nExec=true\nStartupWMClass=minha-vida-app-minhavida-PrincipalKt\n' > $T/data/applications/minha-vida.desktop
  env -i HOME="$HOME" PATH="$PATH" USER="$USER" LANG=pt_BR.UTF-8 TMPDIR="${TMPDIR:-$T}" MV_FOTOS="${MV_FOTOS:-}" DENTRO=1 T=$T XDG_CONFIG_HOME=$T/cfg XDG_DATA_HOME=$T/data XDG_CACHE_HOME=$T/cache XDG_RUNTIME_DIR=$T/run XDG_CURRENT_DESKTOP=GNOME dbus-run-session -- bash "$0" "$@" 2>$T/bus.log; r=$?
  fusermount3 -uz $T/run/doc 2>/dev/null; fusermount3 -uz $T/run/gvfs 2>/dev/null; [ $r = 0 ] && rm -rf "$T" || echo "registros em $T"; exit $r
fi
P=8798; B=http://127.0.0.1:$P; F="${MV_FOTOS:-$HOME/Android/filas/fotos}/silencio-avisos-gnome"; mkdir -p "$F"; certos=0; falhas=0; export JAVA_HOME=$HOME/Android/jdk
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
"$AQUI/android/desktop/build/compose/binaries/main/app/minha-vida/bin/minha-vida" >$T/app.log 2>&1 & app=$!
export LD_LIBRARY_PATH=$HOME/Android/xvfb/usr/lib/x86_64-linux-gnu; xd() { $HOME/Android/xvfb/usr/bin/xdotool "$@"; }
sleep 9; CK=$(curl -s -o /dev/null -D - $B/auth/dev | grep -oi 'mv_s=[^;]*'); api() { curl -s -X "$1" -H "cookie: $CK" -H "origin: $B" -H 'content-type: application/json' "$B$2" ${3:+-d "$3"}; }
decisoes() { curl -s -XPOST $B/teste/decisoes; }
# o GNOME tira o aviso no clique, antes de a resposta chegar ao servidor: espera chegar e mais 2 s, para ver se não vem outra
decidiu() { for _ in $(seq 20); do [ "$(decisoes)" = "$1" ] && break; sleep .5; done; sleep 2; d=$(decisoes); [ "$d" = "$1" ] || { echo "      decisões: $d"; return 1; }; }
nova() { C=$(api POST /api/hermes/conversas '{}' | grep -oE 'api_[A-Za-z0-9_]+' | head -1); api POST /api/hermes/conversas/$C/enviar "{\"texto\":\"$1\",\"modoDaConversa\":true}" >/dev/null; }
na_frente() { js "Main.overview.hide(); global.get_window_actors().map(a => a.meta_window).find(w => w.title === 'Minha Vida').activate(global.get_current_time()); 1" >/dev/null; sleep 2; }
clicar() { xd mousemove --window $W "$1" "$2"; sleep .3; xd click 1; sleep 1; }
ajustes() { na_frente; clicar 45 58; xd key --clearmodifiers ctrl+comma; sleep 2; }
valor() { sed -n "s/^silencio\.$1=//p" "$MV_PASTA/.local/share/prefs.properties"; }
pronta() { for _ in $(seq 60); do api GET '/api/hermes/avisos?desde=1' | grep "“$1" >/dev/null && return 0; sleep 1; done; return 1; } # a mensagem que conta o fim do agente está no servidor
agora() { date +%s%3N; }
falhar() { clicar 1100 620; xd type --delay 15 'falhar agora'; xd key Return; xd windowminimize $W; sleep 8; } # na conversa aberta ao lado: a resposta falha com o app já minimizado
DUAS_VOLTAS=20 # o app pergunta ao servidor de 8 em 8 s

W=$(xd search --name "^Minha Vida$" | tail -1); xd windowmove $W 0 0 windowsize $W 1366 780 windowfocus $W mousemove 683 724 click 1; sleep 5
ajustes; foto "$F/01-ajustes.png"; clicar 650 203; [ "$(valor ate)" -gt "$(agora)" ]; ok "silenciado pela tela" $?; foto "$F/02-silencio.png"; xd windowminimize $W; sleep 3
nova "trabalho de gastos chamado quieto"; quieto=$C; pronta Quieto; ok "a mensagem está no servidor" $?; sleep $DUAS_VOLTAS; ! vem "Terminou o" 1; ok "em silêncio a mensagem não aparece no GNOME" $?
api GET "/api/hermes/conversas/$quieto/mensagens" | grep "Terminou o “Quieto" >/dev/null; ok "e está na conversa" $?
nova "trabalho aprovar chamado urgente"; vem "Precisa do seu OK: Urgente" 60; ok "o pedido aparece em silêncio" $?; pedido; foto "$F/03-pedido.png"; avisos | grep "Aprovar.*Recusar" >/dev/null; ok "com os dois botões" $?; clica Aprovar; decidiu "once"; ok "e o botão aprova" $?
pronta Urgente; sleep $DUAS_VOLTAS; ! vem "Terminou o" 1; ok "a mensagem do fim dele também não aparece" $?
ajustes; clicar 1080 281; sleep 3; foto "$F/04-a-conversa-e-o-silencio.png"; falhar; ! vem "A resposta falhou" 1; ok "a falha de uma resposta também não aparece" $?
ajustes; clicar 640 235; [ "$(valor ate)" -le "$(agora)" ]; ok "voltar a avisar tira o silêncio" $?; foto "$F/05-voltou.png"; xd windowminimize $W; sleep $DUAS_VOLTAS; ! vem "Terminou o" 1; ok "as que chegaram durante não aparecem depois" $?
nova "trabalho de contas chamado seguinte"; vem "Terminou o “Seguinte" 60; ok "a seguinte aparece" $?; foto "$F/06-seguinte.png"; ! avisos | grep "“Quieto\|“Urgente" >/dev/null; ok "só ela" $?

na_frente; falhar; vem "A resposta falhou" 10; ok "e a falha volta a aparecer" $?

# o fim sozinho, sem esperar uma hora: o mesmo silêncio, começado há 59 min. A mensagem fica pronta antes do fim, e o app só consegue buscá-la depois, porque estava sem conexão
kill -TERM $app; wait $app 2>/dev/null; f=$(($(agora) + 60000)); sed -i "s/^silencio\.ate=.*/silencio.ate=$f/;s/^silencio\.de=.*/silencio.de=$((f - 3600000))/" "$MV_PASTA/.local/share/prefs.properties"
LD_LIBRARY_PATH= "$AQUI/android/desktop/build/compose/binaries/main/app/minha-vida/bin/minha-vida" >>$T/app.log 2>&1 & app=$!
sleep 10; W=$(xd search --name "^Minha Vida$" | tail -1); xd windowminimize $W; nova "trabalho de contas chamado tardio"
for _ in $(seq 20); do api GET /api/hermes/agentes | grep '"Tardio"' >/dev/null && break; sleep .5; done; curl -s -XPOST "$B/teste/cair?ms=$((f + 3000 - $(agora)))" >/dev/null; while [ "$(agora)" -lt $((f + 4000)) ]; do sleep 1; done
api GET '/api/hermes/avisos?desde=1' | python3 -I -c "import json, sys; m = [x for x in json.load(sys.stdin)['mensagens'] if '“Tardio' in x['texto']]; sys.exit(0 if m and m[0]['em'] < $f else 1)"; ok "outra ficou pronta em silêncio, com o app sem conexão" $?
nova "trabalho de contas chamado ultimo"; vem "Terminou o “Ultimo" 100; ok "acabou sozinho: a seguinte aparece" $?; ! avisos | grep "“Tardio" >/dev/null; ok "e a que o app só buscou depois do fim, não" $?; foto "$F/07-ultima.png"
q=$(grep -cE "^E/|Exception in" $T/app.log); [ "$q" = 0 ]; ok "sem erros no registro do app" $?
echo "FIM silencio-avisos-gnome: $certos ok, $falhas falhas"; [ "$falhas" = 0 ] && [ "$certos" -gt 0 ]
