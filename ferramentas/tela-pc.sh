#!/usr/bin/env bash
# App de computador numa tela virtual, com o servidor de demonstração. Não aparece na tela do dono nem usa os dados dele.
#   ferramentas/tela-pc.sh <roteiro> [LARGURAxALTURA]     o roteiro recebe as funções foto, clicar, tecla, escrever, e diz o tamanho da tela dele em "# TAM=" (padrão 1366x860). MV_NOVO=1 abre o de teste, ao lado
# Xvfb e xdotool ficam em ~/Android/xvfb (pacotes do Ubuntu abertos com dpkg -x, sem instalar).
set -uo pipefail
AQUI="$(cd "$(dirname "$0")/.." && pwd)"; X="$HOME/Android/xvfb/usr"; export LD_LIBRARY_PATH="$X/lib/x86_64-linux-gnu"
T="$(mktemp -d "$HOME/.hermes/cache/scratch/tela-pc-XXXX")"; TAM="${2:-$(sed -n 's/^# TAM=//p' "$1")}"; TAM="${TAM:-1366x860}"; export JAVA_HOME="$HOME/Android/jdk"
# uma tela livre: outro agente pode estar com a dele aberta, e os cliques iriam para o programa errado
N=77; while [ -e "/tmp/.X$N-lock" ] || [ -e "/tmp/.X11-unix/X$N" ]; do N=$((N + 1)); [ $N -gt 97 ] && { echo "nenhuma tela virtual livre: nada foi testado"; exit 3; }; done
"$X/bin/Xvfb" ":$N" -screen 0 "${TAM}x24" -nolisten tcp >"$T/xvfb.log" 2>&1 & xv=$!
# e uma porta livre, pelo mesmo motivo. Fora da 8796, que as cópias antigas deste arquivo usam sempre: o /teste/zerar de uma apagaria as conversas da outra
ocupada() { ss -ltnH "sport = :$1" | grep -q .; }; P=8810; while ocupada "$P"; do P=$((P + 1)); [ "$P" -gt 8840 ] && { echo "nenhuma porta livre: nada foi testado"; exit 3; }; done
if [ -n "${MV_SERVIDOR:-}" ]; then P=$MV_SERVIDOR; sv=; else (cd "$AQUI" && TZ=America/Sao_Paulo exec node ferramentas/servidor-teste.mjs $P >"$T/servidor.log" 2>&1) & sv=$!; fi # MV_SERVIDOR=8783: um servidor que já está no ar (ferramentas/controle/servir.mjs)
export DISPLAY=:$N MV_TESTE=http://127.0.0.1:$P MV_PASTA="$T/casa" DBUS_SESSION_BUS_ADDRESS=unix:path=/nada
export SKIKO_RENDER_API=SOFTWARE # sem placa de vídeo, o desenho por OpenGL da Mesa às vezes prende o programa ao fechar
unset WAYLAND_DISPLAY; mkdir -p "$MV_PASTA"
# o "abrir no navegador" do programa: aqui, um curl que só fala com este computador. Sem isto, entrar na conta de teste abria o Chrome do dono, com o perfil dele, e deixava uma aba lá a cada prova (visto em 31/12/2026)
mkdir -p "$T/bin"; printf '#!/bin/sh\ncase "$1" in http://127.0.0.1:*|http://localhost:*) exec curl -s -L -m 20 -c "%s" -b "%s" -o /dev/null "$1" ;; esac\necho "$1" >>"%s"\n' "$T/biscoitos" "$T/biscoitos" "$T/fora.txt" >"$T/bin/xdg-open"; chmod +x "$T/bin/xdg-open"; export PATH="$T/bin:$PATH" BROWSER="$T/bin/xdg-open"
trap 'kill ${app:-} $sv $xv 2>/dev/null; wait 2>/dev/null' EXIT
for _ in $(seq 60); do curl -fs -o /dev/null http://127.0.0.1:$P/saude && break; sleep .25; done
curl -fs -o /dev/null http://127.0.0.1:$P/saude || { echo "o servidor de teste não subiu: nada foi testado (pasta nova? npm ci)"; exit 3; }
abrir() { ( cd "$AQUI/android/desktop" && exec "${MV_BIN:-$AQUI/android/desktop/build/compose/binaries/main/app/minha-vida/bin/minha-vida}" >>"$T/app.log" 2>&1 ) & app=$!; for _ in $(seq 60); do W=$("$X/bin/xdotool" search --name "^Minha Vida${MV_NOVO:+ Novo}$" 2>/dev/null | tail -1); [ -n "$W" ] && break; sleep .5; done; sleep 4; "$X/bin/xdotool" windowmove "$W" 0 0 windowsize "$W" ${TAM/x/ } windowfocus "$W" 2>/dev/null; sleep 1.5; }
foto() { "$(ls -d "$HOME"/.hermes/tools/ffmpeg-*/bin | tail -1)/ffmpeg" -loglevel error -y -f x11grab -video_size "$TAM" -i "$DISPLAY" -frames:v 1 "$1" && echo "$1"; }
clicar() { "$X/bin/xdotool" mousemove "$1" "$2"; sleep .15; "$X/bin/xdotool" click "${3:-1}"; sleep "${4:-.8}"; }
tecla() { "$X/bin/xdotool" key --clearmodifiers "$@"; sleep .7; }
escrever() { "$X/bin/xdotool" type --delay 25 "$1"; sleep .5; }
sessao() { curl -s -o /dev/null -D - http://127.0.0.1:$P/auth/dev | grep -i '^set-cookie: mv_s=' | sed 's/^[^:]*: //;s/;.*//'; }
docs() { curl -s -H "cookie: ${CK:=$(sessao)}" http://127.0.0.1:$P/api/docs; }
fecharX() { python3 - "$W" <<'PY'
import ctypes, os, sys
# pede para fechar como o X da janela faz (WM_DELETE_WINDOW)
x = ctypes.CDLL('libX11.so.6'); x.XOpenDisplay.restype = ctypes.c_void_p; x.XInternAtom.argtypes = [ctypes.c_void_p, ctypes.c_char_p, ctypes.c_int]; x.XInternAtom.restype = ctypes.c_ulong
d = x.XOpenDisplay(None)
class E(ctypes.Structure): _fields_ = [('type', ctypes.c_int), ('serial', ctypes.c_ulong), ('send', ctypes.c_int), ('dpy', ctypes.c_void_p), ('win', ctypes.c_ulong), ('mt', ctypes.c_ulong), ('fmt', ctypes.c_int), ('l', ctypes.c_long * 5), ('pad', ctypes.c_long * 16)]
e = E(33, 0, 1, d, int(sys.argv[1]), x.XInternAtom(d, b'WM_PROTOCOLS', 0), 32); e.l[0] = x.XInternAtom(d, b'WM_DELETE_WINDOW', 0)
x.XSendEvent.argtypes = [ctypes.c_void_p, ctypes.c_ulong, ctypes.c_int, ctypes.c_long, ctypes.c_void_p]; x.XSendEvent(d, int(sys.argv[1]), 0, 0, ctypes.byref(e)); x.XFlush.argtypes = [ctypes.c_void_p]; x.XFlush(d)
PY
}
fechar() { kill -TERM $app 2>/dev/null; wait $app 2>/dev/null; }
source "$1"
echo "== erros do app"; grep -vE "^\s*$|WARNING" "$T/app.log" | head -30; exit "${resultado:-0}"
