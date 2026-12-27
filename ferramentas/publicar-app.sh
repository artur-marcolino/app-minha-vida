#!/usr/bin/env bash
# Gera o APK assinado e o põe no servidor do notebook: o app instalado avisa em Ajustes que há versão nova.
#   ferramentas/publicar-app.sh [--so-gerar]
# Suba versionCode e versionName em android/app/build.gradle.kts antes.
#   MV_QUE=novo   o app novo ao lado do atual (só atualiza quem já tem o de teste)
#   MV_QUE=troca  o app novo no lugar do atual, com a mesma identidade: entra por cima da 1.7.0
#   MV_QUE=volta  o app de sempre com número maior que o do novo, para desfazer a troca (MV_CODIGO e MV_NOME, ex. 12 e 1.7.1)
set -euo pipefail
RAIZ="$(cd "$(dirname "$0")/.." && pwd)"; FIM="${MV_APLICATIVO:-$HOME/servidor/minha-vida/dados/aplicativo}"
export JAVA_HOME="$HOME/Android/jdk" ANDROID_HOME="$HOME/Android/Sdk"; export PATH="$JAVA_HOME/bin:$PATH"
cd "$RAIZ/android"
[ -f assinatura.properties ] || { echo "falta android/assinatura.properties (veja docs/nativo/OPERACAO.md)"; exit 1; }
mkdir -p "$HOME/Android/filas"; exec 9>"$HOME/Android/filas/compilar"; flock 9
case "${MV_QUE:-}" in
  '') tarefa=(:app:assembleRelease); apk=app/build/outputs/apk/release/app-release.apk; pre=minha-vida; ficha=versao.json;;
  volta) tarefa=(:app:assembleRelease "-Pmv.codigo=${MV_CODIGO:?diga MV_CODIGO}" "-Pmv.versao=${MV_NOME:?diga MV_NOME}"); apk=app/build/outputs/apk/release/app-release.apk; pre=minha-vida; ficha=versao.json;;
  troca) tarefa=(:novo:assembleRelease -Pmv.troca=1 ${MV_CODIGO:+"-Pmv.codigo=$MV_CODIGO"} ${MV_NOME:+"-Pmv.versao=$MV_NOME"}); apk=novo/build/outputs/apk/release/novo-release.apk; pre=minha-vida; ficha=versao.json;;
  novo) tarefa=(:novo:assembleRelease); apk=novo/build/outputs/apk/release/novo-release.apk; pre=novo; ficha=versao-novo.json;;
  *) echo "MV_QUE é novo, troca ou volta"; exit 1;;
esac
./gradlew -q :nucleo:test "${tarefa[@]}" 9>&-
./gradlew --stop >/dev/null 2>&1 9>&- || true # ainda com a fila na mão: ligado junto com o emulador, o compilador passa do teto de memória e o ensaio morre com 143
F="$ANDROID_HOME/build-tools/37.0.0"
"$F/apksigner" verify --min-sdk-version 29 "$apk"
info=$("$F/aapt2" dump badging "$apk")
codigo=$(sed -nE "s/^package:.*versionCode='([0-9]+)'.*/\\1/p" <<<"$info"); nome=$(sed -nE "s/^package:.*versionName='([^']+)'.*/\\1/p" <<<"$info")
grep -q "^application-debuggable" <<<"$info" && { echo "APK de teste, não publico"; exit 1; }
echo "$pre $nome ($codigo), $(du -h "$apk" | cut -f1), $(sed -nE "s/^package: name='([^']+)'.*/\1/p" <<<"$info")"; [ -z "${MV_COPIA:-}" ] || cp "$apk" "$MV_COPIA"
[ "${1:-}" = --so-gerar ] && exit 0
if [ -f "$FIM/$ficha" ]; then ant=$(python3 -I -c "import json,sys; print(json.load(open(sys.argv[1]))['codigo'])" "$FIM/$ficha"); [ "$codigo" -gt "$ant" ] || { echo "versionCode $codigo não passa do publicado ($ant)"; exit 1; }; fi
# O Android não aceita versão menor por cima, e o botão de atualizar mora dentro do app: um APK que não abre não se conserta de longe. Só sai o que passou no ensaio
exec 9>&-; grep "^$(sha256sum "$apk" | cut -d' ' -f1)" "$HOME/Android/filas/ensaiados.txt" >/dev/null 2>&1 || { [ "$pre" = minha-vida ] || { echo "este arquivo não passou no novo_entrega.py: não publico"; exit 1; }; "$RAIZ/ferramentas/ensaio-atualizacao.sh" 12 '' "$PWD/$apk"; }
mkdir -p "$FIM"; arq="$pre-$codigo.apk"; cp "$apk" "$FIM/$arq"
python3 -I - "$FIM" "$arq" "$codigo" "$nome" "$ficha" <<'PY'
import hashlib, json, os, sys
pasta, arq, codigo, nome, ficha = sys.argv[1:]
b = open(os.path.join(pasta, arq), 'rb').read()
tmp = os.path.join(pasta, '.versao.parcial')
json.dump({'codigo': int(codigo), 'nome': nome, 'arquivo': arq, 'tamanho': len(b), 'sha256': hashlib.sha256(b).hexdigest()}, open(tmp, 'w'))
os.replace(tmp, os.path.join(pasta, ficha))
PY
echo "publicado em $FIM"
