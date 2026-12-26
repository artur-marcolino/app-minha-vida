#!/usr/bin/env bash
# Microfone e caixa de som de mentira (PipeWire) para provar voz sem abrir o microfone do dono nem tocar nada no quarto dele.
#   ferramentas/som-virtual.sh ligar | desligar | ver
#   mv_mic:   o que se toca em mv_mic_entrada (pw-cat -p --target mv_mic_entrada fala.wav) sai como microfone
#   mv_caixa: o que o emulador toca cai aqui; grave com pw-record --target mv_caixa -P '{ stream.capture.sink=true }' x.wav
set -uo pipefail
PIDS="$HOME/Android/filas/som-virtual.pid"
ligado() { pw-cli ls Node 2>/dev/null | grep '"mv_caixa"' >/dev/null && pw-cli ls Node 2>/dev/null | grep '"mv_mic"' >/dev/null; }
case "${1:-}" in
ligar)
  ligado && exit 0
  # setsid e sem as travas 8 e 9 da bancada: estes ficam ligados depois dela
  setsid pw-loopback -n mv-mic --capture-props='media.class=Audio/Sink node.name=mv_mic_entrada audio.position=[MONO]' --playback-props='media.class=Audio/Source node.name=mv_mic audio.position=[MONO]' >/dev/null 2>&1 8>&- 9>&- & echo $! >"$PIDS"
  setsid pw-cli -m create-node adapter '{ factory.name=support.null-audio-sink node.name=mv_caixa media.class=Audio/Sink object.linger=false audio.position=[FL FR] }' >/dev/null 2>&1 8>&- 9>&- </dev/null & echo $! >>"$PIDS"
  for _ in $(seq 40); do ligado && exit 0; sleep .1; done; echo "o som virtual não ligou"; exit 1 ;;
desligar) [ -f "$PIDS" ] && xargs -r kill <"$PIDS" 2>/dev/null; rm -f "$PIDS" ;;
ver) ligado && echo ligado || echo desligado ;;
*) sed -n '2,5p' "$0"; exit 2 ;;
esac
