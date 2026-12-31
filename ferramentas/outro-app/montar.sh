#!/usr/bin/env bash
# Monta o "outro app" das provas de colar, sem o Gradle: uns 4 s, uma vez só enquanto o código não muda. Escreve o caminho do APK.
set -euo pipefail; A="$(cd "$(dirname "$0")" && pwd)"; S="$HOME/Android/Sdk"; [ ! -d "$HOME/Android/jdk" ] || export JAVA_HOME="$HOME/Android/jdk"; PATH="${JAVA_HOME:+$JAVA_HOME/bin:}$PATH"; B="$S/build-tools/$(ls "$S/build-tools" | sort -V | tail -1)"; P="$S/platforms/$(ls "$S/platforms" | sort -V | tail -1)/android.jar"
K="$HOME/Android/filas/outro-app-$(cat "$A"/*.java "$A"/*.xml "$A"/res/xml/*.xml | sha256sum | cut -c1-12).apk"; [ -f "$K" ] && { echo "$K"; exit 0; }
T=$(mktemp -d); trap 'rm -rf "$T"' EXIT; mkdir "$T/f" "$T/c"
# o Android só cria componente público, e o Java quer um arquivo por classe pública
python3 -I - "$A/Outro.java" "$T/f" <<'PY'
import re, sys
s = open(sys.argv[1]).read(); cab, resto = s.split('/* Um app', 1); partes = re.split(r'(?m)^(?=class )', resto.split('*/', 1)[1])
for p in partes[1:]: n = re.match(r'class (\w+)', p)[1]; open(f'{sys.argv[2]}/{n}.java', 'w').write(cab + 'public ' + p)
PY
javac -nowarn --release 17 -cp "$P" -d "$T/c" "$T"/f/*.java 2>&1 | grep -v '^Note' >&2 || true
"$B/d8" --release --min-api 29 --lib "$P" --output "$T" $(find "$T/c" -name '*.class')
"$B/aapt2" compile --dir "$A/res" -o "$T/r.zip"; "$B/aapt2" link -I "$P" --manifest "$A/AndroidManifest.xml" -o "$T/a.apk" "$T/r.zip"; (cd "$T" && jar uf a.apk classes.dex 2>/dev/null || (cd "$T" && zip -q a.apk classes.dex))
D="$HOME/.android/debug.keystore"; [ -f "$D" ] || { mkdir -p "$HOME/.android"; keytool -genkeypair -keystore "$D" -storepass android -keypass android -alias androiddebugkey -dname "CN=Android Debug,O=Android,C=US" -keyalg RSA -validity 10000 >&2; } # máquina nova ainda não tem a chave de teste
"$B/zipalign" -f 4 "$T/a.apk" "$T/b.apk"; "$B/apksigner" sign --ks "$D" --ks-pass pass:android --out "$K.novo" "$T/b.apk"; rm -f "$K.novo.idsig"; mv "$K.novo" "$K"; echo "$K"
