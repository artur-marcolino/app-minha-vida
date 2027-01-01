#!/usr/bin/env bash
# Prepara o reconhecedor do ditado numa máquina nova: Python próprio e o modelo Parakeet TDT 0.6B v3 (NVIDIA, CC-BY-4.0), uns 480 MB. Uma vez só; de novo, não faz nada.
set -euo pipefail
CASA="$HOME/servidor/ditado"; M="$CASA/modelos/parakeet-v3"; N=sherpa-onnx-nemo-parakeet-tdt-0.6b-v3-int8; SOMA=45894326b0394a80b928be7f80dad937e94275acd0ebbd8de356c95f4d539f9d
mkdir -p "$CASA/modelos"
[ -x "$CASA/venv/bin/python" ] || python3 -m venv "$CASA/venv"
"$CASA/venv/bin/python" -c 'import sherpa_onnx, numpy' 2>/dev/null || "$CASA/venv/bin/pip" install -q sherpa-onnx==2.0.4 numpy==2.5.5
if [ ! -f "$M/encoder.int8.onnx" ]; then
  t=$(mktemp -d "$CASA/baixando.XXXX"); trap 'rm -rf "$t"' EXIT
  curl -fL -o "$t/m.tar.bz2" "https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/$N.tar.bz2"
  echo "$SOMA  $t/m.tar.bz2" | sha256sum -c - || { echo "o modelo baixado não é o que foi medido"; exit 1; }
  tar -xjf "$t/m.tar.bz2" -C "$t" --no-same-owner; rm -f "$t/$N/ort.config" # com ele, a conta leva o dobro do tempo neste processador
  mv "$t/$N" "$M"
fi
echo "ditado pronto em $CASA"
