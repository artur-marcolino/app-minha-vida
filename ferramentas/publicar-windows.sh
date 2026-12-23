#!/usr/bin/env bash
# Põe no servidor do notebook o instalador do Windows feito pelo GitHub (.github/workflows/windows.yml): o programa instalado avisa em Ajustes que há versão nova.
#   ferramentas/publicar-windows.sh <minha-vida.msi> <codigo> <nome>      ex.: ... 5 1.4.0
# O código e o nome são os de android/desktop/build.gradle.kts no commit que gerou o arquivo. Precisa do servidor com a rota /api/app/instalador.
set -euo pipefail
[ $# -eq 3 ] || { sed -n '2,4p' "$0"; exit 2; }
FIM="${MV_APLICATIVO:-$HOME/servidor/minha-vida/dados/aplicativo}"
mkdir -p "$FIM"
python3 -I - "$FIM" "$1" "$2" "$3" <<'PY'
import hashlib, json, os, re, sys
pasta, de, codigo, nome = sys.argv[1:]; codigo = int(codigo)
b = open(de, 'rb').read()
if b[:8] != bytes.fromhex('d0cf11e0a1b11ae1'): sys.exit('isto não é um .msi')
if not re.fullmatch(r'\d+\.\d+\.\d+', nome): sys.exit('nome de versão inválido')
v = os.path.join(pasta, 'versao-windows.json')
if os.path.exists(v) and codigo <= (ant := json.load(open(v))['codigo']): sys.exit(f'o código {codigo} não passa do publicado ({ant})')
arq = f'minha-vida-{codigo}.msi'
def gravar(n, d):
    t = os.path.join(pasta, '.parcial'); open(t, 'wb').write(d); os.replace(t, os.path.join(pasta, n))
gravar(arq, b)
gravar('versao-windows.json', json.dumps({'codigo': codigo, 'nome': nome, 'arquivo': arq, 'tamanho': len(b), 'sha256': hashlib.sha256(b).hexdigest()}).encode())
print('publicado:', arq, len(b), 'bytes')
PY
