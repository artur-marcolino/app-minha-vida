#!/usr/bin/env bash
# Prepara a voz da Rami numa máquina nova: Python próprio e o modelo tiny-voca-ptbr (SemFence, CC BY 4.0), uns 21 MB. Uma vez só; de novo, não faz nada.
set -euo pipefail
CASA="$HOME/servidor/voz"; M="$CASA/modelos/tiny-voca-ptbr.onnx"
REVISAO=f231cbe318c9f972e27fd8dad5d8ebcfb40a672f; SOMA=0ac1ffc83e508973513182ed79d4626556e35bcffcccd99ee066dde6d2c77e5b
FONEMAS=6a3baa3432a16ca84ec67529e47399aa31866f39 # commit do dizione-ptbr com que a voz foi escolhida
mkdir -p "$CASA/modelos"
[ -x "$CASA/venv/bin/python" ] || python3 -m venv "$CASA/venv"
"$CASA/venv/bin/python" -I -c 'import onnxruntime, numpy, dizione_ptbr' 2>/dev/null || "$CASA/venv/bin/pip" install -q onnxruntime==1.32.0 numpy==2.6.0 "dizione-ptbr @ git+https://github.com/SemFence/dizione-ptbr@$FONEMAS"
if ! echo "$SOMA  $M" | sha256sum -c --status - 2>/dev/null; then
  trap 'rm -f "$M.parte"' EXIT
  curl -fL -o "$M.parte" "https://huggingface.co/semfence/tiny-voca-ptbr/resolve/$REVISAO/onnx/model.onnx"
  echo "$SOMA  $M.parte" | sha256sum -c --status - || { echo "o modelo baixado não é o que foi escolhido"; exit 1; }
  mv "$M.parte" "$M"
fi
printf '%s\n' 'tiny-voca-ptbr, por SemFence (Gustavo Toledo), CC BY 4.0, https://huggingface.co/semfence/tiny-voca-ptbr' 'Modelo sem alteração. Fonemas: dizione-ptbr, da SemFence (Apache-2.0; léxico CC BY 4.0, derivado do dicionário MFA).' > "$CASA/modelos/CREDITO.txt"
echo "voz pronta em $CASA"
