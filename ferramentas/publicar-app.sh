#!/usr/bin/env bash
# Gera o APK assinado e o põe no servidor do notebook: o app instalado avisa em Ajustes que há versão nova.
#   ferramentas/publicar-app.sh [--so-gerar]
# Suba versionCode e versionName em android/app/build.gradle.kts antes.
set -euo pipefail
RAIZ="$(cd "$(dirname "$0")/.." && pwd)"; FIM="$HOME/servidor/minha-vida/dados/aplicativo"
export JAVA_HOME="$HOME/Android/jdk" ANDROID_HOME="$HOME/Android/Sdk"; export PATH="$JAVA_HOME/bin:$PATH"
cd "$RAIZ/android"
[ -f assinatura.properties ] || { echo "falta android/assinatura.properties (veja docs/nativo/OPERACAO.md)"; exit 1; }
mkdir -p "$HOME/Android/filas"; exec 9>"$HOME/Android/filas/compilar"; flock 9
./gradlew -q :nucleo:test :app:assembleRelease 9>&-
apk=app/build/outputs/apk/release/app-release.apk; F="$ANDROID_HOME/build-tools/37.0.0"
"$F/apksigner" verify --min-sdk-version 29 "$apk"
info=$("$F/aapt2" dump badging "$apk")
codigo=$(sed -nE "s/^package:.*versionCode='([0-9]+)'.*/\\1/p" <<<"$info"); nome=$(sed -nE "s/^package:.*versionName='([^']+)'.*/\\1/p" <<<"$info")
grep -q "^application-debuggable" <<<"$info" && { echo "APK de teste, não publico"; exit 1; }
echo "minha-vida $nome ($codigo), $(du -h "$apk" | cut -f1)"
[ "${1:-}" = --so-gerar ] && exit 0
if [ -f "$FIM/versao.json" ]; then ant=$(python3 -I -c "import json,sys; print(json.load(open(sys.argv[1]))['codigo'])" "$FIM/versao.json"); [ "$codigo" -gt "$ant" ] || { echo "versionCode $codigo não passa do publicado ($ant)"; exit 1; }; fi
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
