#!/usr/bin/env bash
# Bancada única (o notebook não aguenta duas): compila e testa um de cada vez, na ordem de chegada.
#   ferramentas/bancada.sh compilar              núcleo e computador (testes) + APK de teste desta pasta; mostra só erros
#   ferramentas/bancada.sh compilar <tarefas>    outras tarefas do Gradle, na mesma fila (ex.: :desktop:createDistributable)
#   ferramentas/bancada.sh usar <comando...>     com o emulador só para você: sobe o servidor de teste DESTA pasta na 8790 e roda o comando
# Dentro de "usar", trabalhe em um script só (abrir, tocar, ver, foto) e termine: os outros estão esperando. Limite: 10 min.
set -uo pipefail
AQUI="$(cd "$(dirname "$0")/.." && pwd)"
export JAVA_HOME="$HOME/Android/jdk" ANDROID_HOME="$HOME/Android/Sdk"
FILAS="$HOME/Android/filas"; mkdir -p "$FILAS"
case "${1:-}" in
compilar)
  exec 9>"$FILAS/compilar"; flock 9
  shift; [ $# -gt 0 ] || set -- :nucleo:test :desktop:test :app:assembleDebug
  cd "$AQUI/android" || exit 1
  saida=$(./gradlew "$@" 2>&1 9>&-); r=$?
  printf '%s\n' "$saida" | grep -E '^e: |FAILED|AssertionFailed|BUILD|went wrong' | sed "s#file://$AQUI/android/##" | cut -c1-320 | head -40
  exit $r ;;
usar)
  shift
  # Senha por ordem de chegada: o flock sozinho sorteia quem passa. Senha de processo morto é descartada.
  mkdir -p "$FILAS/senhas"; senha="$FILAS/senhas/$(date +%s%N)-$$"; : >"$senha"; trap 'rm -f "$senha"' EXIT
  while :; do
    frente=""
    for f in "$FILAS"/senhas/*; do [ -e "$f" ] || continue; if kill -0 "${f##*-}" 2>/dev/null; then frente="$f"; break; else rm -f "$f"; fi; done
    [ "$frente" = "$senha" ] && break; sleep 1
  done
  ADB="$ANDROID_HOME/platform-tools/adb"; "$ADB" start-server >/dev/null 2>&1 # antes da trava: o servidor do adb fica vivo e a seguraria para sempre
  exec 8>"$FILAS/emulador"; flock 8
  if ! "$ADB" -s emulator-5580 shell true 2>/dev/null; then
    setsid "$ANDROID_HOME/emulator/emulator" -avd minhavida -no-window -no-audio -no-boot-anim -gpu swiftshader_indirect -no-snapshot-save -no-metrics -port 5580 >"$FILAS/emulador.log" 2>&1 8>&- &
    for _ in $(seq 90); do [ "$("$ADB" -s emulator-5580 shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ] && break; sleep 2; done
  fi
  cd "$AQUI" || exit 1
  TZ=America/Sao_Paulo node ferramentas/servidor-teste.mjs >"$FILAS/servidor.log" 2>&1 8>&- & sv=$!
  trap 'kill $sv 2>/dev/null; wait $sv 2>/dev/null; rm -f "$senha"' EXIT
  for _ in $(seq 40); do curl -fs -o /dev/null http://127.0.0.1:8790/saude && break; sleep .25; done
  timeout 600 "$@" ;;
*) sed -n '2,7p' "$0"; exit 2 ;;
esac
