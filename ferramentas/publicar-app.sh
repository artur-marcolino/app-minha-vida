#!/usr/bin/env bash
# Gera o APK assinado e o põe no servidor do notebook: o app instalado avisa em Ajustes que há versão nova.
#   ferramentas/publicar-app.sh [--so-gerar]
# Suba versionCode e versionName em android/app/build.gradle.kts antes.
set -euo pipefail
RAIZ="$(cd "$(dirname "$0")/.." && pwd)"; FIM="${MV_APLICATIVO:-$HOME/servidor/minha-vida/dados/aplicativo}"
export JAVA_HOME="$HOME/Android/jdk" ANDROID_HOME="$HOME/Android/Sdk"; export PATH="$JAVA_HOME/bin:$PATH"
cd "$RAIZ/android"
[ -f assinatura.properties ] || { echo "falta android/assinatura.properties (veja docs/nativo/OPERACAO.md)"; exit 1; }
mkdir -p "$HOME/Android/filas"; exec 9>"$HOME/Android/filas/compilar"; flock 9
./gradlew -q :nucleo:test :app:assembleRelease 9>&-
./gradlew --stop >/dev/null 2>&1 9>&- || true # ainda com a fila na mão: ligado junto com o emulador, o compilador passa do teto de memória e o ensaio morre com 143
apk=app/build/outputs/apk/release/app-release.apk; F="$ANDROID_HOME/build-tools/37.0.0"
"$F/apksigner" verify --min-sdk-version 29 "$apk"
info=$("$F/aapt2" dump badging "$apk")
codigo=$(sed -nE "s/^package:.*versionCode='([0-9]+)'.*/\\1/p" <<<"$info"); nome=$(sed -nE "s/^package:.*versionName='([^']+)'.*/\\1/p" <<<"$info")
grep -q "^application-debuggable" <<<"$info" && { echo "APK de teste, não publico"; exit 1; }
echo "minha-vida $nome ($codigo), $(du -h "$apk" | cut -f1)"
[ "${1:-}" = --so-gerar ] && exit 0
if [ -f "$FIM/versao.json" ]; then ant=$(python3 -I -c "import json,sys; print(json.load(open(sys.argv[1]))['codigo'])" "$FIM/versao.json"); [ "$codigo" -gt "$ant" ] || { echo "versionCode $codigo não passa do publicado ($ant)"; exit 1; }; fi
# O Android não aceita versão menor por cima, e o botão de atualizar mora dentro do app: um APK que não abre não se conserta de longe. Só sai o que passou no ensaio
exec 9>&-; grep "^$(sha256sum "$apk" | cut -d' ' -f1)" "$HOME/Android/filas/ensaiados.txt" >/dev/null 2>&1 || "$RAIZ/ferramentas/ensaio-atualizacao.sh" 12 '' "$PWD/$apk"
mkdir -p "$FIM"; arq="minha-vida-$codigo.apk"; cp "$apk" "$FIM/$arq"
python3 -I - "$FIM" "$arq" "$codigo" "$nome" <<'PY'
import hashlib, json, os, sys
pasta, arq, codigo, nome = sys.argv[1:]
b = open(os.path.join(pasta, arq), 'rb').read()
tmp = os.path.join(pasta, '.versao.parcial')
json.dump({'codigo': int(codigo), 'nome': nome, 'arquivo': arq, 'tamanho': len(b), 'sha256': hashlib.sha256(b).hexdigest()}, open(tmp, 'w'))
os.replace(tmp, os.path.join(pasta, 'versao.json'))
PY
echo "publicado em $FIM"
