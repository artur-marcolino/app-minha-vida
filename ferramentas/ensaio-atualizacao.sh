#!/usr/bin/env bash
# Ensaio de atualização, antes de toda publicação do app (uns 3 min, ao mesmo tempo que o Windows): no emulador, o APK ASSINADO que vai ao dono entra por cima da versão publicada, pelo botão de Ajustes.
# Confere conta, dados e o que faltava enviar, a versão nova e o Aprovar com o celular bloqueado. Não publica e não toca nos dados do dono:
# o endereço público, dentro do emulador, aponta para o servidor de demonstração (certificado de mentira feito na hora).
#   ferramentas/ensaio-atualizacao.sh [android] [apk antigo] [apk novo]
#     android: 11 ou 12 (padrão 12; no 14 em diante o certificado não entra). apk antigo: o publicado logo abaixo do novo. apk novo: gera e assina o desta pasta.
#   MV_QUE=troca: a troca pelo app novo. O novo entra por cima da 1.7.0, e depois o de sempre volta por cima dele (VOLTA=apk com número maior, feito com MV_QUE=volta).
# Fica fora de roteiros/ de propósito: não é parte do "completo". Passou, o arquivo entra em ~/Android/filas/ensaiados.txt; publicar-app.sh só publica o que está lá, e ensaia sozinho o que não estiver.
set -euo pipefail
AQUI="$(cd "$(dirname "$0")/.." && pwd)"; PUB="$HOME/servidor/minha-vida/dados/aplicativo"; F="$HOME/Android/Sdk/build-tools/37.0.0"; A="${1:-12}"
NOVO="${3:-}"; [ -n "$NOVO" ] || { "$AQUI/ferramentas/publicar-app.sh" --so-gerar; NOVO="$AQUI/android/app/build/outputs/apk/release/app-release.apk"; [ "${MV_QUE:-}" != troca ] || NOVO="$AQUI/android/novo/build/outputs/apk/release/novo-release.apk"; }
info=$("$F/aapt2" dump badging "$NOVO"); COD_NOVO=$(sed -nE "s/^package:.*versionCode='([0-9]+)'.*/\1/p" <<<"$info"); NOME_NOVO=$(sed -nE "s/^package:.*versionName='([^']+)'.*/\1/p" <<<"$info")
ANTIGO="${2:-$(for f in "$PUB"/minha-vida-*.apk; do n=${f##*-}; n=${n%.apk}; if [ "$n" -lt "$COD_NOVO" ]; then echo "$n $f"; fi; done | sort -n | tail -1 | cut -d' ' -f2-)}"; [ -f "$ANTIGO" ] || { echo "falta o APK antigo"; exit 1; }
T=$(mktemp -d "$HOME/.hermes/cache/scratch/ensaio-XXXX"); porta=''; trap '[ -z "$porta" ] || kill "$porta" 2>/dev/null; rm -rf "$T"' EXIT; mkdir "$T/tls"
( cd "$T/tls"; H=minha-vida.minha-vida-app.workers.dev
  openssl req -x509 -newkey rsa:2048 -nodes -days 2 -keyout ca.key -out ca.pem -subj "/CN=Ensaio Minha Vida"; openssl req -newkey rsa:2048 -nodes -keyout s.key -out s.csr -subj "/CN=$H"
  printf 'subjectAltName=DNS:%s\nextendedKeyUsage=serverAuth\n' "$H" >ext; openssl x509 -req -in s.csr -CA ca.pem -CAkey ca.key -CAcreateserial -days 2 -extfile ext -out s.pem
  cp ca.pem "$(openssl x509 -in ca.pem -subject_hash_old -noout).0" ) 2>/dev/null
# as peças dos roteiros, com o nome do app de verdade no lugar do de teste
sed -e "s/'MV_PACOTE', 'app.minhavida.teste'/'MV_PACOTE', 'app.minhavida'/" -e "s#os.path.join(os.path.dirname(os.path.abspath(__file__)), 'leitor/Leitor.java')#'$AQUI/ferramentas/leitor/Leitor.java'#" "$AQUI/ferramentas/emu.py" >"$T/emu.py"
sed -e "s/PACOTE = 'app.minhavida.teste'/PACOTE = 'app.minhavida'/" -e "s#^RAIZ = .*#RAIZ = '$AQUI'#" -e "s#sys.path.insert(0, RAIZ + '/ferramentas')#sys.path.insert(0, '$T')#" "$AQUI/ferramentas/roteiros/comum.py" >"$T/comum.py"
: "${MV_PACOTE:=app.minhavida}"; export MV_PACOTE
! grep -n "minhavida.teste'" "$T/emu.py" "$T/comum.py" || { echo "as peças mudaram: ajuste os sed deste arquivo"; exit 1; }
cp "$AQUI"/ferramentas/ensaio/*.py "$T/"; roteiro=ensaio.py; [ "${MV_QUE:-}" != troca ] || roteiro=troca.py; export ANTIGO NOVO COD_NOVO NOME_NOVO VOLTA="${VOLTA:-}" TRANCADO="$AQUI/ferramentas/roteiros/trancado.py" MV_FOTOS="${MV_FOTOS:-$HOME/Android/filas/fotos/ensaio-$NOME_NOVO-android$A}"
node "$AQUI/ferramentas/ensaio/porta.mjs" "$T/tls" >"$T/porta.log" 2>&1 & porta=$!
MV_ANDROID="$A" "$AQUI/ferramentas/bancada.sh" usar python3 "$T/$roteiro"
sha256sum "$NOVO" >>"$HOME/Android/filas/ensaiados.txt"
