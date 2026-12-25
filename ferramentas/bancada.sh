#!/usr/bin/env bash
# Bancada única (o notebook não aguenta duas): compila e testa um de cada vez, na ordem de chegada.
#   ferramentas/bancada.sh compilar              núcleo e computador (testes) + APK de teste desta pasta; mostra só erros
#   ferramentas/bancada.sh compilar <tarefas>    outras tarefas do Gradle, na mesma fila (ex.: :desktop:createDistributable)
#   ferramentas/bancada.sh usar <comando...>     com o emulador só para você: sobe o servidor de teste DESTA pasta na 8790 e roda o comando
#   ferramentas/bancada.sh rapido [--de-novo]    a cada função: núcleo, computador, Android compilado e as fotos de tela (docs/nativo/FOTOS.md), aproveitando o que o Gradle guardou; diz qual estação falhou
#                                                --de-novo roda os testes outra vez mesmo sem mudança (para medir)
#   ferramentas/bancada.sh mudanca [base]        a cada função: o rapido e, no emulador, os pedaços de roteiro que executam as linhas mexidas desde a base (padrão: o último commit), mais as áreas críticas, sempre
#   ferramentas/bancada.sh ligar                 só o emulador, até ele ser desligado. Rode num processo de segundo plano só dele antes de uma série de "mudanca": cada processo da Rami tem 4 GB, e emulador com compilador não cabem no mesmo
#   MV_ANDROID=10|11|12 ferramentas/bancada.sh usar <comando...>   o mesmo num Android antigo: troca de emulador sozinho (e destroca no próximo "usar"). O padrão é o 17
#   ferramentas/bancada.sh antigos               mexeu em aprovar pelo aviso? A prova da tela de bloqueio nos Androids 10, 11 e 12 (uns 11 min), com o APK encolhido que já está compilado
#   ferramentas/bancada.sh mapear                refaz a medida de que linhas cada pedaço executa (~/Android/filas/mapa.json); de vez em quando, e depois de criar roteiro
#   ferramentas/bancada.sh completo [--do-zero]  uma vez por entrega: o rapido, o servidor, os roteiros do emulador com o APK encolhido, a aprovação com o celular bloqueado no Android 11 e, ao mesmo tempo, o Linux
#                                                estação que já passou com exatamente os mesmos arquivos (código, roteiro e peças) não roda de novo; --do-zero roda tudo
# rapido e completo anotam cada estação (começo, fim, fila, resultado, commit) em ~/Android/filas/medidas.jsonl; MV_NOTA vai junto.
# O Windows não roda aqui: ferramentas/enviar.sh (docs/nativo/WINDOWS.md).
# Dentro de "usar", trabalhe em um script só (abrir, tocar, ver, foto) e termine: os outros estão esperando. Limite: 10 min.
set -uo pipefail; export LC_NUMERIC=C
AQUI="$(cd "$(dirname "$0")/.." && pwd)"
export JAVA_HOME="$HOME/Android/jdk" ANDROID_HOME="$HOME/Android/Sdk"
FILAS="$HOME/Android/filas"; mkdir -p "$FILAS"
MEDIDAS="$FILAS/medidas.jsonl"; agora() { date +%s.%N; }
anotar() { # modo estação começo fim fila saída
  python3 -I - "$MEDIDAS" "$AQUI" "${MV_NOTA:-}" "$@" <<'PY'
import datetime, json, subprocess, sys
arq, pasta, nota, modo, estacao, a, b, fila, saida = sys.argv[1:]; a, b = float(a), float(b)
git = lambda *x: subprocess.run(['git', '-C', pasta, *x], capture_output=True, text=True).stdout.strip()
hora = lambda t: datetime.datetime.fromtimestamp(t).astimezone().isoformat(timespec='seconds')
d = dict(modo=modo, estacao=estacao, inicio=hora(a), fim=hora(b), s=round(b - a, 1), fila=round(float(fila), 1), resultado='passou' if saida == '0' else 'falhou', saida=int(saida), commit=git('rev-parse', '--short=10', 'HEAD'), sujo=bool(git('status', '--porcelain')), ramo=git('rev-parse', '--abbrev-ref', 'HEAD'), pasta=pasta, nota=nota)
open(arq, 'a').write(json.dumps(d, ensure_ascii=False) + '\n')
PY
}
mostrar() { grep -E '^e: |> Task .* FAILED|^.*Test.* FAILED|AssertionFailed|AssertionError|BUILD|went wrong' | sed "s#file://$AQUI/android/##" | cut -c1-320 | head -40; }
rapido() { # os argumentos extras vão para o Gradle
  local t0 t1 t2 r saida tarefas=(:nucleo:test :desktop:test :app:assembleDebug :app:testDebugUnitTest)
  [ "${1:-}" = --de-novo ] && { shift; tarefas=(:nucleo:test --rerun :desktop:test --rerun :app:assembleDebug :app:testDebugUnitTest --rerun); }
  t0=$(agora); exec 9>"$FILAS/compilar"; flock 9; t1=$(agora)
  cd "$AQUI/android" || return 1; rm -rf app/build/fotos desktop/build/fotos
  saida=$(./gradlew --continue "${tarefas[@]}" "$@" 2>&1 9>&-); r=$?; exec 9>&-; t2=$(agora); cd "$AQUI"
  printf '%s\n' "$saida" | mostrar
  for f in "$AQUI"/android/{app,desktop}/build/fotos/*_compare.png; do [ -e "$f" ] && echo "foto diferente (referência, diferença, agora): $f"; done
  # a estação que parou, pelo nome da tarefa do Gradle
  FALHOU=$(printf '%s\n' "$saida" | sed -nE 's/^> Task (:[^ ]+) FAILED.*/\1/p' | sort -u | tr '\n' ' '); FALHOU=${FALHOU% }
  [ $r = 0 ] || FALHOU=${FALHOU:-gradle}
  anotar "${MODO:-rapido}" "${FALHOU:-rapido}" "$t1" "$t2" "$(echo "$t1 - $t0" | bc)" $r
  echo "rapido: $([ $r = 0 ] && echo passou || echo "FALHOU em $FALHOU"), $(printf %.0f "$(echo "$t2 - $t1" | bc)") s"; return $r
}
RESUMO=(); RUIM=0; NOTA=''
veredito() { case "$RUIM $(printf '%s\n' "${RESUMO[@]}")" in 0*) echo passou ;; *FALHOU*) echo FALHOU ;; *) echo CONFERIR ;; esac; }
# Um roteiro do emulador. Falhou? Os mesmos pedaços, na mesma ordem, rodam mais duas vezes: defeito falha de novo; rede ou Google lento, não.
# A ordem importa: recusar logo depois de aprovar pode falhar e, sozinho, passar. Passou nas duas, a estação sai como CONFERIR, nunca como passou: daqui não dá para separar tropeço da bancada de defeito que só aparece às vezes. Abra a foto da falha antes de seguir.
roteiro() { # caminho, pedaços (vazio = todos)
  [ -n "${MV_ANDROID:-}" ] || folga
  local r="$1" so="${2:-}" s _; NOTA=''; s=$(mktemp); MV_SO="$so" "$0" usar python3 "$r" | tee "$s"; [ "${PIPESTATUS[0]}" = 0 ] && { rm -f "$s"; return 0; }
  NOTA=$(sed -n 's/^FALHA //p' "$s" | cut -c1-90 | paste -sd'|'); grep -q '^REPETIR' "$s" || { rm -f "$s"; return 1; }; rm -f "$s" # caiu sem dizer onde, ou houve queda do app
  for _ in 1 2; do echo '== de novo, na mesma ordem'; MV_SO="$so" "$0" usar python3 "$r" || return 1; done
  NOTA="falhou 1 vez em 3: $NOTA"; return 3
}
MODO=completo
estacao() { # nome comando...
  local n="$1" t0 t1 r l; shift; NOTA=''; echo "== $n"; t0=$(agora); "$@"; r=$?; t1=$(agora); anotar "$MODO" "$n" "$t0" "$t1" 0 $r
  l="$(case $r in 0) echo 'passou ' ;; 3) echo 'CONFERIR' ;; *) echo 'FALHOU ' ;; esac) $(printf '%4.0f s' "$(echo "$t1 - $t0" | bc)")  $n${NOTA:+  ($NOTA)}"; if [ -n "${PLACAR:-}" ]; then echo "$l" >>"$PLACAR"; else RESUMO+=("$l"); [ $r = 0 ] || RUIM=1; fi; return $r
}
servidor() { cd "$AQUI" && npx tsc --noEmit && npx vite build --logLevel error && node tools/check.mjs && TZ=UTC npm test 2>&1 | grep -E '^not ok|^✖|^ℹ (pass|fail)' ; return "${PIPESTATUS[0]}"; }
# O que uma estação usa, em um número só: mudou qualquer byte, ela roda de novo. Caminhos demais só custam tempo; de menos, escondem defeito: na dúvida, ponha.
CODIGO=(android ':!android/*/src/test' ':!android/fotos' public/zzz servidor src package-lock.json ferramentas/servidor-teste.mjs ferramentas/hermes-falso.mjs ferramentas/bancada.sh)
# O número da versão fica de fora: trocá-lo não muda o que o app faz, e o ensaio de atualização confere o número.
sem_versao() { sed -E 's/^( *versionCode = )[0-9]+$/\1N/; s/^( *versionName = )"[0-9.]+"$/\1N/; s/^(val (versao|codigo) = .*getOrElse\()"[0-9.]+"/\1N/' "$1"; }
digital() { (cd "$AQUI" && git ls-files -co --exclude-standard -- "${CODIGO[@]}" "$@" | LC_ALL=C sort -u | while read -r f; do [ -f "$f" ] || continue; case "$f" in android/app/build.gradle.kts|android/desktop/build.gradle.kts) echo "$(sem_versao "$f" | sha256sum) $f" ;; *) sha256sum "$f" ;; esac; done | sha256sum | cut -c1-24); }
PROVAS="$FILAS/provas.txt"; DO_ZERO=''
provar() { # nome, comando, --, o que esta estação usa além do código
  local n="$1" d r cmd=() quando; shift; while [ "$1" != -- ]; do cmd+=("$1"); shift; done; shift; d=$(digital "$@")
  quando=$(awk -v d="$d" -v n="$n" -F'\t' '$1 == d && $2 == n { q = strftime("%d/%m ", $3) $4 } END { print q }' "$PROVAS" 2>/dev/null)
  if [ -n "$quando" ] && [ -z "$DO_ZERO" ]; then echo "== $n: já passou às $quando com estes mesmos arquivos"; echo "passou      0 s  $n (às $quando, mesmos arquivos)" >>"$PLACAR"; return 0; fi
  estacao "$n" "${cmd[@]}"; r=$?; [ $r = 0 ] && printf '%s\t%s\t%s\t%s\n' "$d" "$n" "$(date +%s)" "$(date +%H:%M)" >>"$PROVAS"; return $r
}
emulador_novo() { # depois de horas ligado ele cai no meio. Quem ligou com "ligar" religa no processo dele
  local a="$ANDROID_HOME/platform-tools/adb"; ( flock 8; kill -0 "$(cat "$FILAS/ligar.pid" 2>/dev/null)" 2>/dev/null && : >"$FILAS/religar"
    "$a" -s emulator-5580 emu kill >/dev/null 2>&1; for _ in $(seq 30); do "$a" devices | grep emulator-5580 >/dev/null || break; sleep 1; done; sleep 2
    for _ in $(seq 60); do [ -e "$FILAS/religar" ] || kill -0 "$(cat "$FILAS/ligar.pid" 2>/dev/null)" 2>/dev/null || break; [ "$("$a" -s emulator-5580 shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ] && break; sleep 2; done
    sossego "$a" ) 8>"$FILAS/emulador"
}
sossego() { # recém-ligado, o Android ainda arruma a casa e repete teclas ("PProva"): espera ele ficar 60% parado por 2 s seguidos, no máximo 45 s
  local bom=0 p q; p=$("$1" -s emulator-5580 shell head -1 /proc/stat 2>/dev/null)
  for _ in $(seq 45); do sleep 1; q=$("$1" -s emulator-5580 shell head -1 /proc/stat 2>/dev/null); [ "$(printf '%s\n%s\n' "$p" "$q" | awk '{t = 0; for (i = 2; i <= 9; i++) t += $i; if (NR == 2) print (t > t0 && ($5 - o) / (t - t0) > .6) ? 1 : 0; t0 = t; o = $5}')" = 1 ] && bom=$((bom + 1)) || bom=0; p=$q; [ $bom -ge 2 ] && break; done
}
AVD="minhavida${MV_ANDROID:+-$MV_ANDROID}"
# Memória: cada processo da Rami tem 4 GB, e o emulador passa disso com o uso (medido: 5 GB em 4 min). Aí fica lento e é morto no meio.
# "-qemu -m", sempre no fim, dá 3 GB ao Android ("-memory" é ignorado no 17; com 2,5 ele trava), e folga() religa entre um roteiro e outro.
EMULADOR=("$ANDROID_HOME/emulator/emulator" -avd "$AVD" -no-window -no-audio -no-boot-anim -gpu swiftshader_indirect -no-snapshot-save -no-metrics -port 5580 -qemu -m 3072)
certo() { # o emulador ligado é o que se quer? Outro no lugar: desliga. Quem chama segura a trava
  local a="$ANDROID_HOME/platform-tools/adb" n; n=$("$a" -s emulator-5580 emu avd name 2>/dev/null | head -1 | tr -d '\r'); [ "$n" = "$AVD" ] && return
  if [ -n "$n" ]; then rm -f "$FILAS/religar"; "$a" -s emulator-5580 emu kill >/dev/null 2>&1; for _ in $(seq 40); do "$a" devices | grep emulator-5580 >/dev/null || break; sleep 1; done; sleep 2; fi
  [ -d "$HOME/.android/avd/$AVD.avd" ] && return # o de um Android antigo nasce aqui; a imagem dele vem do sdkmanager
  local api; api=$(case "$MV_ANDROID" in 10) echo 29 ;; 11) echo 30 ;; 12) echo 31 ;; *) echo 0 ;; esac)
  echo no | "$ANDROID_HOME/cmdline-tools/latest/bin/avdmanager" create avd -n "$AVD" -k "system-images;android-$api;google_apis;x86_64" -d pixel_7 >/dev/null 2>&1 || { echo "falta a imagem: sdkmanager \"system-images;android-$api;google_apis;x86_64\""; return 1; }
}
# Aprovar com o celular bloqueado depende do Android: a prova roda também num antigo. Sempre no 11; nos três, com "antigos"
antigo() { MV_ANDROID="$1" roteiro ferramentas/roteiros/trancado.py; }
desligar_antigo() { local a="$ANDROID_HOME/platform-tools/adb"; case "$("$a" -s emulator-5580 emu avd name 2>/dev/null | head -1 | tr -d '\r')" in minhavida-*) "$a" -s emulator-5580 emu kill >/dev/null 2>&1; sleep 4 ;; esac; }
folga() { local q; q=$(pgrep -o qemu-system) && [ "$(awk '/^Vm(RSS|Swap)/{s += $2} END{print s + 0}' "/proc/$q/status" 2>/dev/null)" -gt 4900000 ] && { echo '      emulador inchado: religando'; emulador_novo; }; return 0; }
soltar_memoria() { ( flock 9; cd "$AQUI/android" && ./gradlew --stop 9>&- ) 9>"$FILAS/compilar" >/dev/null 2>&1; } # o compilador fica ligado com uns 2 GB: com o emulador junto, falta memória
case "${1:-}" in
rapido) shift; MODO=rapido; rapido "$@"; exit $? ;;
mudanca)
  # a cada função: tudo o que roda no notebook, e no emulador só os pedaços que executam o que mudou, mais as áreas críticas
  cd "$AQUI" || exit 1; T0=$(agora); export MV_FOTOS="${MV_FOTOS:-$FILAS/fotos/mudanca}"; mkdir -p "$MV_FOTOS"; base=$(git rev-parse --verify "${2:-HEAD}^{commit}") || exit 1
  [ -f "$FILAS/mapa.json" ] || { echo 'falta o mapa: ferramentas/bancada.sh mapear'; exit 1; }
  git add -N android src servidor ferramentas; l=$(python3 -I ferramentas/roteiros/escolher.py "$base" "$FILAS/mapa.json") || exit 1
  MODO=mudanca; echo '== rapido'; t0=$(agora); if rapido; then RESUMO+=("passou  $(printf '%4.0f s' "$(echo "$(agora) - $t0" | bc)")  rapido"); else RESUMO+=("FALHOU          rapido: $FALHOU"); RUIM=1; [ -n "${MV_SEGUIR:-}" ] || l=''; fi
  [ -z "$(git diff --name-only "$base" -- src servidor public tools migrations package.json)" ] || estacao servidor servidor
  unset MV_APK; soltar_memoria; [ "$(ps -o etimes= -C qemu-system-x86_64-headless,qemu-system-x86 | sort -rn | head -1 | tr -d ' ')" -gt 3600 ] 2>/dev/null && emulador_novo # ligado há mais de uma hora, já ocupa o dobro da memória e perde toques
  while read -r r p; do [ -n "$r" ] || continue; estacao "emulador: ${r%.py}" roteiro "ferramentas/roteiros/$r" "$([ "$p" = '*' ] || echo "$p")" </dev/null; done <<<"$l"
  if [ -n "$l" ] && git diff --name-only "$base" | grep -E '/avisos/|roteiros/trancado\.py' >/dev/null; then estacao 'Android 11: trancado' antigo 11 </dev/null; desligar_antigo; fi
  if git diff --name-only "$base" | grep -qE '^android/desktop/|^ferramentas/(prova-windows|roteiros/.*\.ps1)'; then RESUMO+=("falta           Windows: ferramentas/enviar.sh rapido"); fi
  anotar mudanca TOTAL "$T0" "$(agora)" 0 $RUIM; echo; printf '%s\n' "${RESUMO[@]}"; echo "mudanca: $(veredito), $(printf %.1f "$(echo "($(agora) - $T0) / 60" | bc -l)") min"; exit $RUIM ;;
completo)
  cd "$AQUI" || exit 1; T0=$(agora); export MV_FOTOS="${MV_FOTOS:-$FILAS/fotos/$(git rev-parse --short HEAD)}"; mkdir -p "$MV_FOTOS"; echo "fotos em $MV_FOTOS"
  [ "${2:-}" = --do-zero ] && DO_ZERO=1; MODO=completo; PLACAR=$(mktemp); export PLACAR
  echo '== rapido'; if rapido --de-novo; then echo 'passou          rapido' >>"$PLACAR"; else echo "FALHOU          rapido: $FALHOU" >>"$PLACAR"; fi
  estacao servidor servidor
  if estacao 'APK encolhido e programa do Linux' "$0" compilar :app:assembleProva :desktop:createDistributable; then
    export MV_APK="$AQUI/android/app/build/outputs/apk/prova/app-prova.apk"
    ( for r in ferramentas/roteiros/*.pc.sh; do provar "Linux: $(basename "$r" .pc.sh)" timeout 400 ferramentas/tela-pc.sh "$r" -- ferramentas/tela-pc.sh "$r"; done
      for r in ferramentas/roteiros/*.gnome.sh; do provar "Linux, GNOME: $(basename "$r" .gnome.sh)" timeout 500 "$r" -- "$r"; done ) >"$PLACAR.linux" 2>&1 & linux=$!
    soltar_memoria; emulador_novo
    for r in ferramentas/roteiros/*.py; do n=$(basename "$r" .py); case "$n" in comum|quais|mapear|escolher) continue ;; esac; so=''; [ "$n" = trancado ] && so=aprovar_por_fora,sem_pin # o resto, no 17, já está em estados.py
      provar "emulador: $n" roteiro "$r" "$so" -- ferramentas/emu.py ferramentas/leitor ferramentas/roteiros/comum.py "$r"; done
    provar 'Android 11: trancado' antigo 11 -- ferramentas/emu.py ferramentas/leitor ferramentas/roteiros/comum.py ferramentas/roteiros/trancado.py; desligar_antigo
    wait $linux; cat "$PLACAR.linux"
  fi
  mapfile -t RESUMO <"$PLACAR"; grep -qE '^(FALHOU|CONFERIR)' "$PLACAR" && RUIM=1; rm -f "$PLACAR" "$PLACAR.linux"
  anotar completo TOTAL "$T0" "$(agora)" 0 $RUIM
  echo; printf '%s\n' "${RESUMO[@]}"; echo "completo: $(veredito), $(printf %.0f "$(echo "($(agora) - $T0) / 60" | bc -l)") min, commit $(git rev-parse --short HEAD)$([ -z "$(git status --porcelain)" ] || echo ' COM MUDANÇAS FORA DO COMMIT')"; exit $RUIM ;;
ligar)
  "$ANDROID_HOME/platform-tools/adb" -s emulator-5580 shell true 2>/dev/null && { echo 'o emulador já está ligado'; exit 0; }
  echo $$ >"$FILAS/ligar.pid"; trap 'rm -f "$FILAS/ligar.pid" "$FILAS/religar"' EXIT; while :; do "${EMULADOR[@]}" >"$FILAS/emulador.log" 2>&1; [ -e "$FILAS/religar" ] || break; rm -f "$FILAS/religar"; done ;;
antigos)
  cd "$AQUI" || exit 1; T0=$(agora); MODO=antigos; export MV_FOTOS="${MV_FOTOS:-$FILAS/fotos/antigos}"; export MV_APK="$AQUI/android/app/build/outputs/apk/prova/app-prova.apk"; [ -f "$MV_APK" ] || { echo 'falta o APK: ferramentas/bancada.sh compilar :app:assembleProva'; exit 1; }
  soltar_memoria; for v in 10 11 12; do estacao "Android $v: trancado" antigo "$v"; done; desligar_antigo
  echo; printf '%s\n' "${RESUMO[@]}"; echo "antigos: $(veredito), $(printf %.0f "$(echo "($(agora) - $T0) / 60" | bc -l)") min, commit $(git rev-parse --short HEAD)"; exit $RUIM ;;
mapear)
  cd "$AQUI" || exit 1; [ -z "$(git status --porcelain)" ] || { echo 'há mudanças fora do commit: o mapa valeria para outro código'; exit 1; }
  export MV_MEDIR; MV_MEDIR=$(mktemp -d); export MV_FOTOS="$MV_MEDIR/fotos"; T0=$(agora); "$0" compilar :app:assembleDebug -Pmv.medir=1 || exit 1; unset MV_APK; soltar_memoria; emulador_novo
  for r in ferramentas/roteiros/*.py; do case "$(basename "$r")" in comum.py|quais.py|mapear.py|escolher.py) continue ;; esac; echo "== $r"; "$0" usar python3 "$r" | grep -E '^(FALHA|FIM)'; done
  python3 ferramentas/roteiros/mapear.py "$MV_MEDIR" "$FILAS/mapa.json" || exit 1; rm -rf "$MV_MEDIR"; "$0" compilar :app:assembleDebug >/dev/null; echo "mapa pronto em $(printf %.0f "$(echo "($(agora) - $T0) / 60" | bc -l)") min" ;;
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
  exec 8>"$FILAS/emulador"; flock 8; certo || exit 3
  if ! "$ADB" -s emulator-5580 shell true 2>/dev/null; then
    setsid "${EMULADOR[@]}" >"$FILAS/emulador.log" 2>&1 8>&- &
    for _ in $(seq 90); do [ "$("$ADB" -s emulator-5580 shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ] && break; sleep 2; done; sossego "$ADB"
  fi
  # recém-ligado, o emulador às vezes abre "Pixel Launcher isn't responding" por cima do app e engole os toques. Travamento do nosso app continua sendo falha: emu.py erros lê no registro
  "$ADB" -s emulator-5580 shell settings put global hide_error_dialogs 1 >/dev/null 2>&1
  cd "$AQUI" || exit 1; export MV_DADOS_TESTE="$FILAS/servidor-dados"; rm -rf "$MV_DADOS_TESTE"; mkdir -p "$MV_DADOS_TESTE"
  [ -n "${MV_MEDIR:-}" ] && export NODE_V8_COVERAGE="$MV_MEDIR"
  TZ=America/Sao_Paulo node ferramentas/servidor-teste.mjs 8790 "$MV_DADOS_TESTE" >"$FILAS/servidor.log" 2>&1 8>&- & sv=$!
  trap 'kill $sv 2>/dev/null; wait $sv 2>/dev/null; "$ADB" -s emulator-5580 shell "pkill -f \"[L]eitor leitor\"" 2>/dev/null; rm -f "$senha"' EXIT # o Android só aceita um leitor de tela por vez: ligado, ele cegaria os roteiros dos ramos antigos
  for _ in $(seq 40); do curl -fs -o /dev/null http://127.0.0.1:8790/saude && break; sleep .25; done
  curl -fs -o /dev/null http://127.0.0.1:8790/saude || { echo "o servidor de teste não subiu: nada foi testado"; tail -5 "$FILAS/servidor.log"; exit 3; } # pasta nova: rode npm ci
  env -u NODE_V8_COVERAGE timeout 900 "$@" ;;
*) sed -n '/^#   /p' "$0"; exit 2 ;;
esac
