#!/usr/bin/env bash
# Prepara, uma vez, o que as provas de voz usam (ferramentas/roteiros/voz.py): as vozes sintéticas e a porta de som do emulador, em ~/Android/voz. O emulador "minhavida-voz" nasce sozinho
# (MV_ANDROID=voz ferramentas/bancada.sh usar ...), e o português do reconhecedor local é baixado pelo próprio app na primeira prova.
set -euo pipefail
D="$HOME/Android/voz"; mkdir -p "$D/piper"; cd "$D"
[ -x venv/bin/python ] || python3 -m venv venv
venv/bin/python -c 'import piper_tts' 2>/dev/null || venv/bin/python -m pip install -q piper-tts numpy
for v in faber-medium dii-high; do [ -d "piper/vits-piper-pt_BR-$v" ] || curl -sfL "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/vits-piper-pt_BR-$v.tar.bz2" | tar xj -C piper; done
venv/bin/python -c 'import grpc_tools' 2>/dev/null || venv/bin/python -m pip install -q grpcio grpcio-tools
mkdir -p grpc; venv/bin/python -m grpc_tools.protoc -I "$HOME/Android/Sdk/emulator/lib" --python_out=grpc --grpc_python_out=grpc emulator_controller.proto # a porta de controle do emulador: microfone e caixa de som
echo pronto
