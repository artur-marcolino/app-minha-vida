#!/usr/bin/env bash
# Bancada: compila e testa. Quem escolhe onde é este programa (docs/nativo/NUVEM.md; regra do Artur, 30/12/2026): toda prova roda na nuvem (GitHub, de graça, cada parte numa máquina), mesmo com o notebook livre;
# a volta curta (um) e o que precisa voltar como arquivo (compilar), no PC Windows dele quando ele não está jogando. No notebook, só o que não funciona fora (SO_AQUI e PEDACO_AQUI, em ferramentas/nuvem/nuvem.py), o arquivo assinado e a noite.
# Nuvem fora do ar não é falha: roda aqui só a parte que faltou, e a saída diz. Falhou lá, já foi repetido lá: não se refaz aqui. MV_SO_AQUI=1 na frente obriga o notebook, para medir ou investigar.
# O app é o novo (android/novo), que está no ar desde a 2.0.0; o de sempre (android/app) só aparece onde protege a volta.
#   ferramentas/bancada.sh rapido [--de-novo]    enquanto escreve: núcleo, computador, Android compilado e as fotos de tela (docs/nativo/FOTOS.md), sem emulador; diz qual estação falhou
#                                                --de-novo roda os testes outra vez mesmo sem mudança (para medir)
#   ferramentas/bancada.sh um <Classe...>         a volta curta, enquanto escreve: só estas provas (ex.: um MesaTest ChatFotosTest), no módulo em que cada uma mora. Não vale como "passou": antes de juntar, rode o mudanca
#   ferramentas/bancada.sh prova <roteiro> [pedaços]  a mesma ideia no emulador, enquanto escreve a prova da função: lê o roteiro antes de ligar qualquer coisa, compila se o código mudou e,
#                                                se a última volta falhou longe do começo, vai primeiro só ao pedaço que falhou. No fim, a volta inteira, uma vez. O mudanca aproveita essa volta se nenhum arquivo mudar depois
#   ferramentas/bancada.sh mudanca [base]        toda mudança, desde a base (padrão: onde este ramo saiu de nativo): o rapido e a prova da própria função. Tocou em aprovação, login, dados
#                                                ou atualização? Ele vê sozinho e soma os roteiros gerais dessa área (roteiros/escolher.py). Passou, pode publicar
#   ferramentas/bancada.sh completo [--do-zero]  tudo, neste notebook: é a noite inteira, uma por semana (ferramentas/madrugada.sh). Com alguém esperando, não rode
#                          completo --nuvem <pasta>     a noite comum: na nuvem, o que funciona lá, com o app encolhido; aqui, a lista de NUVEM.md, a volta ao app de sempre e as provas do Linux. Nuvem fora, ou máquina que não testou: aquela parte roda aqui
#                          completo --so-nuvem <pasta>  só a parte da nuvem, para comparar com a noite inteira; nada roda aqui
#                                                estação que já passou com exatamente os mesmos arquivos (código, roteiro e peças) não roda de novo; --do-zero roda tudo
#                                                o rapido só deixa de rodar na segunda volta da mesma noite, se passou na primeira
# Peças dos três acima, para quem escreve roteiro:
#   ferramentas/bancada.sh compilar [tarefas]    núcleo e computador (testes) + APK de teste desta pasta, ou outras tarefas do Gradle (ex.: :desktop:createDistributable); mostra só erros
#   ferramentas/bancada.sh usar <comando...>     com o emulador só para você: sobe o servidor de teste DESTA pasta na 8790 e roda o comando
#                                                MV_ANDROID=10|11|12 antes dele: o mesmo num Android antigo (troca de emulador sozinho, e destroca no próximo "usar"). O padrão é o 17
#   ferramentas/bancada.sh roteiros <nome[@android][:pedaços]>...   vários roteiros do emulador, com placar no fim
#   ferramentas/bancada.sh ligar                 só o emulador, até ele ser desligado. Rode num processo de segundo plano só dele antes de uma série: cada processo da Rami tem 4 GB, e emulador com compilador não cabem no mesmo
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
import datetime, json, os, subprocess, sys
arq, pasta, nota, modo, estacao, a, b, fila, saida = sys.argv[1:]; a, b = float(a), float(b)
git = lambda *x: subprocess.run(['git', '-C', pasta, *x], capture_output=True, text=True).stdout.strip()
hora = lambda t: datetime.datetime.fromtimestamp(t).astimezone().isoformat(timespec='seconds')
d = dict(modo=modo, estacao=estacao, inicio=hora(a), fim=hora(b), s=round(b - a, 1), fila=round(float(fila), 1), resultado='passou' if saida == '0' else 'falhou', saida=int(saida), onde=os.environ.get('MV_ONDE', 'notebook'), commit=git('rev-parse', '--short=10', 'HEAD'), sujo=bool(git('status', '--porcelain')), ramo=git('rev-parse', '--abbrev-ref', 'HEAD'), pasta=pasta, nota=nota)
open(arq, 'a').write(json.dumps(d, ensure_ascii=False) + '\n')
PY
}
# As mesmas tarefas do Gradle, na máquina que puder. Deixa em $saida o que ele escreveu, em $r a saída, em ONDE onde foi e em T_VEZ quando a espera acabou
# ORDEM: por onde tentar antes do notebook ("nuvem pc"). A nuvem devolve resultado, não arquivo: quem precisa do que foi compilado usa só "pc"
gradlear() {
  local d m k resto=() v r0 duvida o; ONDE=notebook; T_VEZ=$(agora); d=$(mktemp -d "$FILAS/pc-volta-XXXXXX"); r=75
  if [ "${MV_SO_AQUI:-}" != 1 ]; then for o in ${ORDEM:-pc}; do case $o in
    nuvem) app_na_nuvem "$d/n" "$@" && { rm -rf "$d"; return $r; }; r=75 ;;
    pc) python3 -I "$AQUI/ferramentas/pc/pc.py" bateria "$d" "$@"; r=$?; case $r in 0|1) break ;; *) r=75 ;; esac ;; esac; done; fi
  case $r in 0|1) ;; *) rm -rf "$d"; T_VEZ=$(agora); exec 9>"$FILAS/compilar"; flock 9; T_VEZ=$(agora); cd "$AQUI/android" || return 1; saida=$(./gradlew "$@" 2>&1 9>&-); r=$?; exec 9>&-; cd "$AQUI"; return $r ;; esac
  ONDE=pc; saida=$(cat "$d/saida.txt"); duvida=$(cat "$d/conferir.txt"); while read -r m k; do [ -n "$m" ] || continue; case "$m" in app|novo) v=":$m:testDebugUnitTest" ;; *) v=":$m:test" ;; esac; case " ${resto[*]} " in *" $v "*) ;; *) resto+=("$v") ;; esac; resto+=(--tests "$k"); done < <(sort -u "$d/falta.txt"); rm -rf "$d"
  [ ${#resto[@]} -gt 0 ] || return $r
  ONDE=pc+notebook; exec 9>"$FILAS/compilar"; flock 9; cd "$AQUI/android" || return 1; v=$(./gradlew --continue "${resto[@]}" 2>&1 9>&-); r0=$?; exec 9>&-; cd "$AQUI"
  [ $r0 != 0 ] || [ -z "$duvida" ] || { echo 'CONFERIR: falhou uma vez no Windows e passou na repetição e aqui. Prazo curto numa máquina ocupada, ou defeito que só aparece às vezes:'; printf '%s\n' "$duvida"; }
  if [ $r = 0 ]; then saida=$v; r=$r0; else saida+=$'\n'$v; fi; return $r
}
# A nuvem (ferramentas/nuvem/nuvem.py). Não rodou, ou rodou só um pedaço? O que faltou roda aqui
app_na_nuvem() { # <pasta> <argumentos do gradlear>: deixa $saida, $r e ONDE. Sai com 1 se a nuvem não rodou nada
  local d="$1" q t0 x o=() s0; shift; nuvem_pode || return 1; t0=$(agora)
  case "$*" in "$PROVAS_DO_APP") ;; "$PROVAS_DE_NOVO") o=(--de-novo) ;; *) o=("--tarefas=$(python3 -Ic 'import json, sys; print(json.dumps([a for a in sys.argv[1:] if a != "--continue"]))' "$@")") ;; esac
  "${NUVEM[@]}" rodar "$d" app "${o[@]}"; q=$?; case $q in 0|1) ;; *) return 1 ;; esac
  ONDE=nuvem; T_VEZ=$t0; r=$q; saida=$(for x in "$d"/app-*/saida.txt; do awk '/^== de novo, só o que falhou$/ { t = ""; next } { t = t $0 "\n" } END { printf "%s", t }' "$x"; done 2>/dev/null) # do que se repetiu, vale a repetição
  grep -h '(falhou uma vez' "$d/placar.txt"; [ "${#o[@]}" -gt 0 ] && [ "${o[0]}" != --de-novo ] || rm -f "$AQUI/$APK_AQUI"; fotos_da_nuvem "$d"; x=$(sed -n 's/^app //p' "$d/falta.txt" | tr '\n' ' ')
  if [ -n "$x" ]; then echo "faltou na nuvem, roda aqui: $x"; s0=$saida; read -ra x <<<"$x"; ORDEM=pc gradlear --continue "${x[@]}"; saida=$s0$'\n'$saida; ONDE="nuvem+$ONDE"; [ $q = 0 ] || r=$q; fi; return 0
}
NUVEM=(python3 -I "$AQUI/ferramentas/nuvem/nuvem.py")
nuvem_pode() { [ "${MV_SO_AQUI:-}" != 1 ] && "${NUVEM[@]}" pode; }
fotos_da_nuvem() { local m f; for m in app novo desktop; do for f in "$1"/app-*/"$m"/build/fotos/*_compare.png; do [ -e "$f" ] && mkdir -p "$AQUI/android/$m/build/fotos" && cp "$f" "$AQUI/android/$m/build/fotos/"; done; done; }
mudanca_na_nuvem() { # lê e reescreve $l: sai com o que ainda tem de rodar aqui. FALTA_RAPIDO (tarefas do Gradle) e FALTA_SERVIDOR dizem se as outras partes faltaram
  local r p n alvo=() fica='' d="$FILAS/nuvem-$$" q x dig=() ja=()
  while read -r r p; do [ -n "$r" ] || continue; n="${r/.py/}$([ "$p" = '*' ] || echo ":$p")"
    if ! "${NUVEM[@]}" aceita "$n"; then fica+="$r $p"$'\n'; continue; fi
    case "$r" in *@*) alvo+=("$n"); continue ;; esac
    x=$(ja_passou "$(digital "${P[@]}" "ferramentas/roteiros/$r")" "prova: ${r%.py}" 0); if [ -n "$x" ]; then ja+=("passou      0 s  emulador: ${r%.py} (inteiro às $x, mesmos arquivos)"); continue; fi
    [ "$p" != '*' ] || dig+=("${r%.py} $(digital "${P[@]}" "ferramentas/roteiros/$r")"); alvo+=("$n"); done <<<"$l"
  nuvem_pode || return 75
  "${NUVEM[@]}" rodar "$d" servidor app celular "${alvo[@]}"; q=$?; case $q in 0|1) ;; *) rm -rf "$d"; return 75 ;; esac
  RESUMO+=("${ja[@]}"); mapfile -t -O ${#RESUMO[@]} RESUMO < <(grep -v '^NÃO RODOU' "$d/placar.txt" | sed 's/^\(passou  \|FALHOU  \|CONFERIR\) \(.*\)$/\1 \2 (nuvem)/'); [ $q = 0 ] || RUIM=1; fotos_da_nuvem "$d"; rm -rf "$MV_FOTOS/nuvem"; cp -r "$d" "$MV_FOTOS/nuvem"
  while read -r x; do case "$x" in '') ;; servidor) FALTA_SERVIDOR=1 ;; 'app '*) FALTA_RAPIDO+=" ${x#app }" ;; *) p='*'; case "$x" in *:*) p=${x#*:}; x=${x%%:*} ;; esac; case "$x" in *@*) fica+="${x%@*}.py@${x#*@} $p"$'\n' ;; *) fica+="$x.py $p"$'\n' ;; esac ;; esac; done <"$d/falta.txt"
  for x in "${dig[@]}"; do r=${x% *}; grep -qxF "$r" "$d/passou.txt" && [ "${x#* }" = "$(digital "${P[@]}" "ferramentas/roteiros/$r.py")" ] && printf '%s\tprova: %s\t%s\t%s\n' "${x#* }" "$r" "$(date +%s)" "$(date +%H:%M)" >>"$PROVAS"; done
  app_de_la "$d"; rm -rf "$d"; l=$fica; [ -z "$l$FALTA_RAPIDO$FALTA_SERVIDOR" ] || echo "o resto roda neste notebook: ${FALTA_SERVIDOR:+servidor }${FALTA_RAPIDO:+provas do app: $FALTA_RAPIDO }$(tr '\n' ';' <<<"$l")"; return 0
}
APK_AQUI=android/novo/build/outputs/apk/debug/novo-debug.apk
app_de_la() { # o app de teste que a nuvem compilou desta mesma pasta serve aos roteiros daqui, sem compilar outra vez
  [ -s "$1/apk/debug/novo-debug.apk" ] && mkdir -p "$AQUI/$(dirname "$APK_AQUI")" && cp "$1/apk/debug/novo-debug.apk" "$AQUI/$APK_AQUI" && DE_LA=1; return 0; }
PROVAS_DO_APP='--continue :nucleo:test :desktop:test :app:testDebugUnitTest :novo:assembleDebug :novo:testDebugUnitTest' # o rapido, sem opção nenhuma
PROVAS_DE_NOVO='--continue :nucleo:test --rerun :desktop:test --rerun :app:testDebugUnitTest --rerun :novo:assembleDebug :novo:testDebugUnitTest --rerun'
mostrar() { grep -E '^e: |> Task .* FAILED|^.*Test.* FAILED|AssertionFailed|AssertionError|BUILD|went wrong' | sed "s#file://$AQUI/android/##" | cut -c1-320 | head -40; }
rapido() { # os argumentos extras vão para o Gradle
  local t0 t1 t2 r saida tarefas=(:nucleo:test :desktop:test :app:testDebugUnitTest :novo:assembleDebug :novo:testDebugUnitTest) # os testes de :app são os do que os dois apps dividem (dados e avisos)
  [ "${1:-}" = --so ] && { shift; tarefas=("$@"); set --; }
  [ "${1:-}" = --de-novo ] && { shift; tarefas=(:nucleo:test --rerun :desktop:test --rerun :app:testDebugUnitTest --rerun :novo:assembleDebug :novo:testDebugUnitTest --rerun); }
  t0=$(agora); cd "$AQUI/android" || return 1; rm -rf app/build/fotos desktop/build/fotos novo/build/fotos; cd "$AQUI"
  ORDEM="$([ $# = 0 ] && echo "${ORDEM:-nuvem pc}" || echo pc)" gradlear --continue "${tarefas[@]}" "$@"; t1=$T_VEZ; t2=$(agora)
  printf '%s\n' "$saida" | mostrar
  for f in "$AQUI"/android/{app,desktop,novo}/build/fotos/*_compare.png; do [ -e "$f" ] && echo "foto diferente (referência, diferença, agora): $f"; done
  # a estação que parou, pelo nome da tarefa do Gradle
  FALHOU=$(printf '%s\n' "$saida" | sed -nE 's/^> Task (:[^ ]+) FAILED.*/\1/p' | sort -u | tr '\n' ' '); FALHOU=${FALHOU% }
  [ $r = 0 ] || FALHOU=${FALHOU:-gradle}
  MV_ONDE=$ONDE anotar "${MODO:-rapido}" "${FALHOU:-rapido}" "$t1" "$t2" "$(echo "$t1 - $t0" | bc)" $r
  echo "rapido: $([ $r = 0 ] && echo passou || echo "FALHOU em $FALHOU"), $(printf %.0f "$(echo "$t2 - $t1" | bc)") s$([ "$ONDE" = notebook ] || echo " ($ONDE)")"; return $r
}
montar() { # só o app de teste, para o roteiro que sobrou aqui: as provas a nuvem já fez
  local r saida; [ -z "${DE_LA:-}" ] || return 0; gradlear :novo:assembleDebug; [ $r = 0 ] || printf '%s\n' "$saida" | mostrar; return $r
}
RESUMO=(); RUIM=0; NOTA=''
veredito() { case "$RUIM $(printf '%s\n' "${RESUMO[@]}")" in 0*) echo passou ;; *FALHOU*) echo FALHOU ;; *) echo CONFERIR ;; esac; }
# Um roteiro do emulador. Falhou? Primeiro roda de novo só o pedaço que falhou: a mesma conferência falhou outra vez, é defeito (do app ou da prova) e já se sabe, sem repetir o resto.
# Passou sozinho? A ordem importa (recusar logo depois de aprovar pode falhar e, sozinho, passar): rodam os pedaços do começo até ele, na mesma ordem. Passou de novo, a estação sai como CONFERIR, nunca como passou:
# daqui não dá para separar tropeço da bancada de defeito que só aparece às vezes. Abra a foto da falha antes de seguir.
pedacos_ruins() { # saída de um roteiro -> "ruins<tab>do começo até o último ruim", com os nomes que MV_SO aceita. O cabeçalho de cada pedaço é "== nome", "-- nome 12:34:56" ou "--- nome"
  awk '/^(==|---?) [^ ]/ { p = $0; sub(/^[=-]+ /, "", p); sub(/ [0-9:]+$/, "", p); gsub(/ /, "_", p); todos = todos (todos ? "," : "") p; next } /^REPETIR/ { exit }
    /^FALHA |^Traceback / { if (!p) fora = 1; else if (!(p in r)) { r[p] = 1; ruins = ruins (ruins ? "," : "") p }; ate = todos } END { if (ruins && !fora) printf "%s\t%s\n", ruins, ate }' "$1"; }
com_hora() { : >"$1"; : >"$1.t"; local l; while IFS= read -r l; do printf '%s\n' "$l"; printf '%s\n' "$l" >>"$1"; printf '%s\t%s\n' "$EPOCHSECONDS" "$l" >>"$1.t"; done; } # como o tee, e com a hora de cada linha ao lado
por_ele() { # saída com hora, pedaços ruins -> "sim" se vale começar por eles na próxima vez: juntos levam menos da metade do tempo até o fim do primeiro. Cerca de metade das voltas ainda falha; quando passa, o pedaço à parte foi tempo a mais
  awk -F'\t' -v r=",$2," 'function fecha() { if (p != "") { u += $1 - t; if (index(r, "," p ",")) { e += $1 - t; if (!ate) ate = u } } } $2 ~ /^(==|---?) [^ ]/ || $2 ~ /^REPETIR/ { fecha(); p = $2; if (p ~ /^REPETIR/) p = ""; else { sub(/^[=-]+ /, "", p); sub(/ [0-9:]+$/, "", p); gsub(/ /, "_", p) }; t = $1 } END { print (ate && 2 * e < ate) ? "sim" : "nao" }' "$1"; }
mesmas() { # a segunda saída repete alguma falha da primeira? Números mudam de uma vez para outra e não contam
  local -x LC_ALL=C; comm -12 <(sed -n 's/^FALHA *//p' "$1" | sed 's/  \[.*//; s/[0-9][0-9]*/N/g' | sort -u) <(sed -n 's/^FALHA *//p' "$2" | sed 's/  \[.*//; s/[0-9][0-9]*/N/g' | sort -u) | grep . >/dev/null; } # LC_ALL=C: com acentos, sort e comm discordam da ordem
lido() { python3 -I "$AQUI/ferramentas/roteiros/conferir.py" "$1" || { echo "roteiro com erro de escrita: nada foi ligado ($(basename "$1"))"; return 1; }; }
roteiro() { # caminho, pedaços (vazio = todos)
  lido "$1" || { NOTA='erro de escrita no roteiro'; return 1; }
  [ -n "${MV_ANDROID:-}" ] || folga
  local r="$1" so="${2:-}" s s2 _ ruins ate; NOTA=''; s=$(mktemp); MV_SO="$so" "$0" usar python3 "$r" | tee "$s"; [ "${PIPESTATUS[0]}" = 0 ] && { rm -f "$s"; return 0; }
  NOTA=$(sed -n 's/^FALHA //p' "$s" | cut -c1-90 | paste -sd'|'); grep -q '^REPETIR' "$s" || { rm -f "$s"; return 1; } # caiu sem dizer onde, ou houve queda do app
  if sed '1,/^REPETIR/d' "$s" | grep '^FALHA' >/dev/null; then rm -f "$s"; return 1; fi # falhou e ainda caiu: queda já é defeito
  IFS=$'\t' read -r ruins ate <<<"$(pedacos_ruins "$s")"
  if [ -z "$ruins" ]; then rm -f "$s"; for _ in 1 2; do echo '== de novo, na mesma ordem'; MV_SO="$so" "$0" usar python3 "$r" || return 1; done; NOTA="falhou 1 vez em 3: $NOTA"; return 3; fi
  s2=$(mktemp); echo "== de novo, só o que falhou: $ruins"; MV_SO="$ruins" "$0" usar python3 "$r" | tee "$s2"; [ "${PIPESTATUS[0]}" = 0 ] || ! mesmas "$s" "$s2" || { rm -f "$s" "$s2"; return 1; }
  rm -f "$s" "$s2"; echo "== de novo, na mesma ordem, até ele: $ate"; MV_SO="$ate" "$0" usar python3 "$r" || return 1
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
sem_versao() { sed -E 's/^( *versionCode = )[0-9]+$/\1N/; s/^( *versionName = )"[0-9.]+"$/\1N/; s/^( *version(Code|Name) = .*getOrElse\()"[0-9.]+"/\1N/; s/^(val (versao|codigo) = .*getOrElse\()"[0-9.]+"/\1N/' "$1"; }
digital() { (cd "$AQUI" || exit; l=$(git ls-files -co --exclude-standard -- "${CODIGO[@]}" "$@" | LC_ALL=C sort -u | while read -r f; do [ ! -f "$f" ] || printf '%s\n' "$f"; done); s=$(python3 -Ic 'import sys, hashlib
for f in sys.stdin.read().splitlines(): print(hashlib.sha256(open(f, "rb").read()).hexdigest() + "  " + f)' <<<"$l") # de uma vez: um programa por arquivo levava 17 s com o notebook ocupado. E sem a lista no comando: nela há gradle-wrapper.jar, e o vigia do notebook tomava isto por compilação e punha na fila
  for f in android/{app,novo,desktop}/build.gradle.kts; do grep -qxF "$f" <<<"$l" && s=$(awk -v f="$f" -v n="$(sem_versao "$f" | sha256sum) $f" 'substr($0, 67) == f { print n; next } { print }' <<<"$s"); done; printf '%s\n' "$s" | sha256sum | cut -c1-24); }
PROVAS="$FILAS/provas.txt"; DO_ZERO=''
P=(ferramentas/emu.py ferramentas/leitor ferramentas/controle ferramentas/roteiros/comum.py ferramentas/roteiros/novo_comum.py ferramentas/roteiros/financas_cena.py) # as peças que os roteiros usam
# Todo roteiro novo entra na noite sozinho, menos estes: peças, medidas de velocidade (mudam com o notebook, não com o app) e os que pedem argumento ou serviço ligado à mão (entregas de um arquivo só, novo_compressao, voz, voz_fluida), e ritmo, que leva 16 min. novo_voz tem emulador próprio
FORA="comum conferir novo_comum financas_cena escolher novo_fluidez novo_fluidez_an novo_financas_fluidez novo_entrega novo_no_antigo novo_por_cima novo_compressao novo_quadro_fluidez voz_medir voz voz_fluida ritmo"
# O que não roda de noite num roteiro: fotos (as sem emulador já conferem) e velocidade
pedacos_da_noite() { case "$1" in novo_inteiro) echo vaivem,tirado,semrede,avisos ;; novo_financas) echo custo,futuro,vr,detalhes,semrede,primeira ;; esac; }
ja_passou() { # digital, nome, desde (segundos): quando passou com estes mesmos arquivos; calado, não passou
  awk -v d="$1" -v n="$2" -v t="$3" -F'\t' '$1 == d && $2 == n && $3 >= t { q = strftime("%d/%m ", $3) $4 } END { print q }' "$PROVAS" 2>/dev/null; }
# O rapido olha tudo, testes e fotos também: vale qualquer arquivo da pasta, com o número da versão, que aparece nas fotos
digital_de_tudo() { (cd "$AQUI" && git ls-files -co --exclude-standard -z | LC_ALL=C sort -zu | xargs -0 sha256sum 2>/dev/null | sha256sum | cut -c1-24); }
provar() { # nome, comando, --, o que esta estação usa além do código
  local n="$1" d r cmd=() quando; shift; while [ "$1" != -- ]; do cmd+=("$1"); shift; done; shift; d=$(digital "$@")
  quando=$(ja_passou "$d" "$n" "${MV_ZERO_DESDE:-0}") # a noite inteira só aproveita o que passou nela mesma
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
# "-qemu -m", sempre no fim, dá 3 GB ao Android ("-memory" é ignorado no 17; com 2,5 ele trava; o 12 roda com 2,5, e o ensaio inteiro coube, no limite), e folga() religa entre um roteiro e outro.
# Sem som: o emulador nunca abre o microfone nem toca na caixa do notebook. MV_ANDROID=voz: um 17 com o português do reconhecedor local, em que o som entra e sai só pela porta de controle do emulador (ferramentas/voz/som.py, roteiro novo_voz.py).
PORTA=(); [ "${MV_ANDROID:-}" != voz ] || PORTA=(-grpc 8580 -grpc-use-token)
EMULADOR=("$ANDROID_HOME/emulator/emulator" -avd "$AVD" "${PORTA[@]}" -no-window -no-audio -no-boot-anim -gpu swiftshader_indirect -no-snapshot-save -no-metrics -port 5580 -qemu -m "$([ "${MV_ANDROID:-}" = 12 ] && echo 2560 || echo 3072)")
certo() { # o emulador ligado é o que se quer? Outro no lugar: desliga. Quem chama segura a trava
  local a="$ANDROID_HOME/platform-tools/adb" n; n=$("$a" -s emulator-5580 emu avd name 2>/dev/null | head -1 | tr -d '\r'); [ "$n" = "$AVD" ] && return
  if [ -n "$n" ]; then rm -f "$FILAS/religar"; "$a" -s emulator-5580 emu kill >/dev/null 2>&1; for _ in $(seq 40); do "$a" devices | grep emulator-5580 >/dev/null || break; sleep 1; done; sleep 2; fi
  [ -d "$HOME/.android/avd/$AVD.avd" ] && return # o de um Android antigo nasce aqui; a imagem dele vem do sdkmanager
  local api; api=$(case "$MV_ANDROID" in 10) echo 29 ;; 11) echo 30 ;; 12) echo 31 ;; voz) echo 37.0 ;; *) echo 0 ;; esac)
  echo no | "$ANDROID_HOME/cmdline-tools/latest/bin/avdmanager" create avd -n "$AVD" -k "system-images;android-$api;google_apis;x86_64" -d pixel_7 >/dev/null 2>&1 || { echo "falta a imagem: sdkmanager \"system-images;android-$api;google_apis;x86_64\""; return 1; }
}
# Aprovar com o celular bloqueado depende do Android: a prova roda também no 11, onde o defeito apareceu (o ensaio de atualização a faz no 12)
antigo() { # android [roteiro] [pedaços]. O de voz usa o reconhecedor de verdade do notebook, que não guarda nada
  local r apk="${MV_APK-}"; [ "$1" != voz ] || { export MV_DITADO="${MV_DITADO:-8798}"; unset MV_APK; } # a fala entra por dentro do app de teste, o que o encolhido do completo não deixa
  MV_ANDROID="$1" roteiro "ferramentas/roteiros/${2:-trancado.py}" "${3:-}"; r=$?; [ "$1" != voz ] || { unset MV_DITADO; [ -z "$apk" ] || export MV_APK="$apk"; }; return $r; }
desligar_antigo() { local a="$ANDROID_HOME/platform-tools/adb"; case "$("$a" -s emulator-5580 emu avd name 2>/dev/null | head -1 | tr -d '\r')" in minhavida-*) "$a" -s emulator-5580 emu kill >/dev/null 2>&1; sleep 4 ;; esac; }
folga() { local q; q=$(pgrep -o qemu-system) && [ "$(awk '/^Vm(RSS|Swap)/{s += $2} END{print s + 0}' "/proc/$q/status" 2>/dev/null)" -gt 4900000 ] && { echo '      emulador inchado: religando'; emulador_novo; }; return 0; }
# Às vezes o emulador trava ao ligar: aparece no "adb devices", gasta processador e nunca responde (28/12: 15 min perdidos antes de alguém notar). Toda pergunta a ele tem prazo; não ficou pronto em 150 s (o normal é 20 a 60), desliga e liga de novo.
pronto() { local x; x=$(timeout 8 "$ANDROID_HOME/platform-tools/adb" -s emulator-5580 shell getprop sys.boot_completed 2>/dev/null); MUDO=$?; [ "${x//$'\r'/}" = 1 ]; } # MUDO=124: não respondeu em 8 s
aberto() { local p; for p in $(pgrep -x qemu-system-x86); do tr '\0' ' ' <"/proc/$p/cmdline" 2>/dev/null | grep -e '-port 5580 ' >/dev/null && { echo "$p"; return; }; done; }
liga() { # quem chama segura a trava 8
  local a="$ANDROID_HOME/platform-tools/adb" i gasto t q mudas; for i in 1 2 3; do
    if [ -z "$(aberto)" ]; then setsid "${EMULADOR[@]}" >"$FILAS/emulador.log" 2>&1 8>&- & fi # num "if": com "||", o & deixaria uma cópia deste script viva, segurando a trava e a saída enquanto o emulador estiver ligado
    # em dez ligadas a frio (20 a 25 s) nenhuma pergunta ficou sem resposta; travado, todas ficam. Três seguidas já bastam para religar; na última tentativa, espera o prazo todo
    gasto=0; mudas=0; while [ $gasto -lt "${MV_PRAZO_LIGAR:-150}" ]; do t=$SECONDS; pronto && return 0; if [ $MUDO = 124 ]; then mudas=$((mudas + 1)); else mudas=0; fi; [ $mudas -lt 3 ] || [ $i = 3 ] || break; sleep 2; t=$((SECONDS - t)); gasto=$((gasto + (t > 12 ? 12 : t))); done # uma volta leva no máximo uns 10 s: mais que isso é tempo congelado na fila do programa pesado, com o emulador junto, e não conta
    echo "      o emulador travou ao ligar ($i de 3): desligo e ligo de novo"; q=$(aberto); timeout 10 "$a" -s emulator-5580 emu kill >/dev/null 2>&1; sleep 4; [ -z "$q" ] || kill -9 "$q" 2>/dev/null; sleep 2
  done; echo 'o emulador não ligou em 3 tentativas: nada foi testado'; return 1
}
# Ninguém usando nem esperando? O celular simulado do notebook desliga: são 4,6 GB parados
apagar() { [ -z "${GITHUB_ACTIONS:-}${MV_DENTRO:-}" ] || return 0; ( flock -n 8 || exit 0; for f in "$FILAS"/senhas/*; do [ -e "$f" ] && kill -0 "${f##*-}" 2>/dev/null && exit 0; done; kill -0 "$(cat "$FILAS/ligar.pid" 2>/dev/null)" 2>/dev/null && exit 0
  [ -z "$(aberto)" ] || timeout 10 "$ANDROID_HOME/platform-tools/adb" -s emulator-5580 emu kill >/dev/null 2>&1 ) 8>"$FILAS/emulador"; return 0; }
depois() { [ -n "${GITHUB_ACTIONS:-}" ] || { : >"$FILAS/usado"; setsid bash -c 'sleep 180; [ -z "$(find "$1/usado" -mmin -2.8 2>/dev/null)" ] && "$2" apagar' _ "$FILAS" "$AQUI/ferramentas/bancada.sh" </dev/null >/dev/null 2>&1 7>&- 8>&- 9>&- & }; } # três minutos sem ninguém usar. Sem as travas na mão: congelado pela fila com a do emulador, parou três agentes por 25 min (31/12/2026)
soltar_memoria() { ( flock 9; cd "$AQUI/android" && ./gradlew --stop 9>&- ) 9>"$FILAS/compilar" >/dev/null 2>&1; } # o compilador fica ligado com uns 2 GB: com o emulador junto, falta memória
case "${1:-}" in
rapido) shift; MODO=rapido; rapido "$@"; exit $? ;;
um) # classe de teste, ou classe.pedaço. Resto que começa com "-" vai para o Gradle (ex.: -Pmv.fotos=gravar)
  shift; tarefas=(); extras=(); T0=$(agora)
  for c in "$@"; do case "$c" in -*) extras+=("$c"); continue ;; esac
    fs=$(find "$AQUI"/android/*/src/test -name "${c%%.*}.kt"); [ -n "$fs" ] || { echo "não achei a prova ${c%%.*} em android/*/src/test"; exit 2; }
    while read -r f; do m=${f#"$AQUI/android/"}; m=${m%%/*}; case "$m" in app|novo) t=":$m:testDebugUnitTest" ;; *) t=":$m:test" ;; esac
    case " ${tarefas[*]} " in *" $t "*) ;; *) tarefas+=("$t") ;; esac; tarefas+=(--tests "$(sed -nE 's/^package ([A-Za-z0-9_.]+).*/\1/p' "$f" | head -1).$c"); done <<< "$fs"; done # o mesmo nome em dois módulos (ConversaPorVozTest): rodam os dois. O nome inteiro: com "*Classe" o Gradle abre um processo para cada classe do módulo só para ver que não é ela (34 s viraram 4)
  [ ${#tarefas[@]} -gt 0 ] || { echo 'diga a prova: bancada.sh um MesaTest'; exit 2; }
  ORDEM="pc$([ ${#extras[@]} -gt 0 ] || echo ' nuvem')" gradlear "${tarefas[@]}" "${extras[@]}" # com opção (gravar foto), o que interessa é o arquivo: não vai para a nuvem
  printf '%s\n' "$saida" | grep -E '^e: |FAILED|AssertionFailed|AssertionError|Exception:|não aconteceu|BUILD|went wrong|No tests found' | sed "s#file://$AQUI/android/##" | cut -c1-420 | head -40
  for f in "$AQUI"/android/{app,desktop,novo}/build/fotos/*_compare.png; do [ -e "$f" ] && [ "$(stat -c %Y "$f")" -ge "${T0%.*}" ] && echo "foto diferente (referência, diferença, agora): $f"; done
  echo "um: $([ $r = 0 ] && echo passou || echo FALHOU), $(printf %.0f "$(echo "$(agora) - $T0" | bc)") s"; exit $r ;;
prova)
  cd "$AQUI" || exit 1; T0=$(agora); r="ferramentas/roteiros/$(basename "${2:-}" .py).py"; [ -f "$r" ] || { echo "não achei $r"; exit 2; }; n=$(basename "$r" .py); lido "$r" || exit 2
  G="$FILAS/prova/$(git rev-parse --abbrev-ref HEAD | tr / -)"; mkdir -p "$G"; G="$G/$n${MV_ANDROID:+-$MV_ANDROID}"; s=$(mktemp); trap 'rm -f "$s" "$s.t"' EXIT
  apk=$APK_AQUI; x="$n$([ -z "${MV_ANDROID:-}" ] || echo "@$MV_ANDROID")${3:+:$3}"; fica=''
  if [ -z "${MV_APK:-}" ] && nuvem_pode && "${NUVEM[@]}" aceita "$x"; then d=$(digital "${P[@]}" "$r"); v="$FILAS/nuvem-$$"; "${NUVEM[@]}" rodar "$v" celular "$x"; q=$?
    case $q in 0|1) export MV_FOTOS="${MV_FOTOS:-$FILAS/fotos/prova}"; mkdir -p "$MV_FOTOS"; rm -rf "$MV_FOTOS/nuvem"; cp -r "$v" "$MV_FOTOS/nuvem"; grep -hE '^(FALHA|      (na tela|foto))|^Traceback' "$v"/celular-*/saida.txt | cut -c1-420; fica=$(cat "$v/falta.txt"); app_de_la "$v"; rm -rf "$v"
      if [ $q = 1 ]; then echo "prova: $(grep -qh '^FALHOU' "$MV_FOTOS/nuvem/placar.txt" && echo FALHOU || echo CONFERIR), $(printf %.0f "$(echo "$(agora) - $T0" | bc)") s (nuvem). Saídas e fotos em $MV_FOTOS/nuvem"; exit 1; fi
      if [ -z "$fica" ]; then if [ -z "${3:-}${MV_ANDROID:-}" ] && [ "$d" = "$(digital "${P[@]}" "$r")" ]; then printf '%s\tprova: %s\t%s\t%s\n' "$d" "$n" "$(date +%s)" "$(date +%H:%M)" >>"$PROVAS"; fi; echo "prova: passou${3:+ ($3; falta a volta inteira)}, $(printf %.0f "$(echo "$(agora) - $T0" | bc)") s (nuvem)"; exit 0; fi
      echo "o resto roda neste notebook: $fica"; [ -n "${DE_LA:-}" ] || "$0" compilar :novo:assembleDebug || exit 1; for x in $fica; do case "$x" in *:*) x=${x#*:} ;; *) x="${3:-}" ;; esac; estacao "emulador: $n" roteiro "$r" "$x"; done; apagar; printf '%s\n' "${RESUMO[@]}"; echo "prova: $(veredito), $(printf %.0f "$(echo "$(agora) - $T0" | bc)") s (nuvem+notebook)"; exit $RUIM ;; esac; rm -rf "$v"; fi
  trap 'rm -f "$s" "$s.t"; apagar' EXIT
  if [ -z "${MV_APK:-}" ] && { [ ! -f "$apk" ] || [ -n "$(find android/novo/src/main android/novo/src/comum android/app/src/main android/nucleo/src/main android/*.kts android/novo/*.kts android/nucleo/*.kts android/gradle -newer "$apk" -type f -print -quit)" ]; }; then "$0" compilar :novo:assembleDebug || exit 1; fi
  volta() { MV_SO="$1" MV_DESISTIR="$2" "$0" usar python3 "$r" 2>&1 | com_hora "$s"; return "${PIPESTATUS[0]}"; } # pedaços (vazio = todos), quantos podem falhar antes de parar
  acaba() { local ruins; if [ "$1" = 0 ]; then rm -f "$G"; else IFS=$'\t' read -r ruins _ <<<"$(pedacos_ruins "$s")"; if [ -n "$ruins" ]; then printf '%s\t%s\n' "$ruins" "$(por_ele "$s.t" "$ruins")" >"$G"; elif [ -z "$2" ]; then rm -f "$G"; fi; fi
    echo "prova: $3, $(printf %.0f "$(echo "$(agora) - $T0" | bc)") s$([ -s "$G" ] && echo ". Falhou em: $(cut -f1 "$G"). Conserte e rode o mesmo comando")"; exit "$1"; }
  if [ -n "${3:-}" ]; then volta "$3" '' && { echo "prova: $3 passou, $(printf %.0f "$(echo "$(agora) - $T0" | bc)") s (só isso; falta a volta inteira)"; exit 0; }; acaba 1 "$3" 'FALHOU'; fi
  so=''; ele=''; [ ! -s "$G" ] || IFS=$'\t' read -r so ele <"$G"
  if [ "$ele" = sim ]; then echo "== primeiro, só o que falhou da última vez: $so"; volta "$so" 1 || acaba 1 "$so" 'FALHOU ainda'; echo '== agora a volta inteira'; fi
  d=$(digital "${P[@]}" "$r"); volta '' 2 || acaba 1 '' 'FALHOU'
  if [ -z "${MV_APK:-}${MV_ANDROID:-}" ] && [ "$d" = "$(digital "${P[@]}" "$r")" ]; then printf '%s\tprova: %s\t%s\t%s\n' "$d" "$n" "$(date +%s)" "$(date +%H:%M)" >>"$PROVAS"; fi
  acaba 0 '' 'passou, a volta inteira' ;;
mudanca)
  cd "$AQUI" || exit 1; T0=$(agora); export MV_FOTOS="${MV_FOTOS:-$FILAS/fotos/mudanca}"; mkdir -p "$MV_FOTOS"; base=$(git rev-parse --verify "${2:-$(git merge-base HEAD nativo 2>/dev/null || echo HEAD)}^{commit}") || exit 1
  git add -N android src servidor ferramentas; l=$(python3 -I ferramentas/roteiros/escolher.py "$base") || exit 1
  MODO=mudanca; FALTA_RAPIDO=''; FALTA_SERVIDOR=''; DE_LA=''; echo '== nuvem'; tudo=''; mudanca_na_nuvem || { tudo=1; FALTA_SERVIDOR=1; echo 'a nuvem não rodou: a mudança inteira roda aqui'; }
  if [ -n "$l" ] && [ -z "$tudo" ]; then echo '== app de teste'; montar || { RESUMO+=('FALHOU          app de teste: não compilou aqui'); RUIM=1; l=''; }; fi
  if [ -n "$tudo$FALTA_RAPIDO" ]; then echo '== rapido'; t0=$(agora); read -ra so <<<"$FALTA_RAPIDO"; if ORDEM=pc rapido ${FALTA_RAPIDO:+--so "${so[@]}"}; then RESUMO+=("passou  $(printf '%4.0f s' "$(echo "$(agora) - $t0" | bc)")  rapido"); else RESUMO+=("FALHOU          rapido: $FALHOU"); RUIM=1; l=''; fi; fi
  [ -z "$FALTA_SERVIDOR" ] || [ -z "$(git diff --name-only "$base" -- src servidor public tools migrations package.json)" ] || estacao servidor servidor
  if [ -n "$l" ]; then unset MV_APK; soltar_memoria; [ "$(ps -o etimes= -C qemu-system-x86_64-headless,qemu-system-x86 | sort -rn | head -1 | tr -d ' ')" -gt 3600 ] 2>/dev/null && emulador_novo; fi # ligado há mais de uma hora, já ocupa o dobro da memória e perde toques
  while read -r r p; do case "$r" in '') ;; *@*) estacao "Android ${r#*@}: ${r%%.*}" antigo "${r#*@}" "${r%@*}" "$([ "$p" = '*' ] || echo "$p")" </dev/null; desligar_antigo ;; *) quando=$(ja_passou "$(digital "${P[@]}" "ferramentas/roteiros/$r")" "prova: ${r%.py}" 0); if [ -n "$quando" ]; then echo "== emulador: ${r%.py}: já passou inteiro às $quando, com estes mesmos arquivos"; RESUMO+=("passou      0 s  emulador: ${r%.py} (inteiro às $quando, mesmos arquivos)"); continue; fi
    estacao "emulador: ${r%.py}" roteiro "ferramentas/roteiros/$r" "$([ "$p" = '*' ] || echo "$p")" </dev/null ;; esac; done <<<"$l"; apagar
  if git diff --name-only "$base" | grep -E '^android/(app|novo|nucleo|desktop)/(src/(main|comum)|build)|^ferramentas/(prova-windows|roteiros/.*\.ps1)' >/dev/null; then RESUMO+=("ao publicar     Windows e ensaio de atualização, uma vez só para o conjunto de mudanças"); fi
  anotar mudanca TOTAL "$T0" "$(agora)" 0 $RUIM; echo; printf '%s\n' "${RESUMO[@]}"; echo "mudanca: $(veredito), $(printf %.1f "$(echo "($(agora) - $T0) / 60" | bc -l)") min"; exit $RUIM ;;
completo)
  cd "$AQUI" || exit 1; T0=$(agora); export MV_SO_AQUI=1 # o que é deste notebook roda nele, e não no PC
  D=''; SO_LA=''; case "${2:-}" in --nuvem) D=$3 ;; --so-nuvem) D=$3; SO_LA=1 ;; --do-zero) DO_ZERO=1 ;; esac
  export MV_FOTOS="${MV_FOTOS:-$FILAS/fotos/$(git rev-parse --short HEAD)}"; mkdir -p "$MV_FOTOS"; echo "fotos em $MV_FOTOS"
  MODO=completo; [ -z "$SO_LA" ] || MODO=comparar-nuvem; PLACAR=$(mktemp); export PLACAR; NOITE=(python3 -I "$AQUI/ferramentas/noite.py"); LA=''
  # rapido e servidor não se repetem na segunda volta da mesma noite (MV_DESDE, de madrugada.sh: quando a noite começou), se passaram na primeira com estes mesmos arquivos
  T=$(digital_de_tudo); na_primeira() { local q; [ -z "${MV_DESDE:-}" ] || [ -n "$DO_ZERO" ] || q=$(ja_passou "$T" "$1" "$MV_DESDE"); [ -n "${q:-}" ] && { echo "== $1: já passou às $q com estes mesmos arquivos"; echo "passou      0 s  $1 (às $q, mesmos arquivos)" >>"$PLACAR"; }; }
  passou_agora() { printf '%s\t%s\t%s\n' "$1" "$2" "$(date +%s$'\t'%H:%M)" >>"$PROVAS"; }
  meu_rapido() { echo '== rapido'; if rapido "$@"; then echo 'passou          rapido' >>"$PLACAR"; [ "$1" != --de-novo ] || passou_agora "$T" rapido; else echo "FALHOU          rapido: $FALHOU" >>"$PLACAR"; fi; }
  um_roteiro() { # nome, roteiro da noite: "novo_chat", "novo_chat:fila" ou "trancado@11"
    local p='' x="$2"; case "$x" in *:*) p=${x#*:}; x=${x%%:*} ;; esac
    case "$x" in *@*) provar "$1" antigo "${x#*@}" "${x%@*}.py" "$p" -- "${P[@]}" "ferramentas/roteiros/${x%@*}.py"; desligar_antigo ;; *) provar "$1" roteiro "ferramentas/roteiros/$x.py" "$p" -- "${P[@]}" "ferramentas/roteiros/$x.py" ;; esac; }
  L=$(for r in ferramentas/roteiros/*.py; do n=$(basename "$r" .py); case " $FORA essencial novo_voz " in *" $n "*) continue ;; esac; p=$(pedacos_da_noite "$n"); echo "$n${p:+:$p}"; done; echo trancado@11)
  if [ -n "$D" ]; then
    mkdir -p "$D"; rm -rf "$D/r"; : >"$D/pediu.lst"; "${NOITE[@]}" plano <<<"$L" >"$D/plano.tsv" || exit 1; pede=(); alvo=(); na_primeira rapido || { pede+=(app); echo app >>"$D/pediu.lst"; }; na_primeira servidor || { pede+=(servidor); echo servidor >>"$D/pediu.lst"; }
    while IFS=$'\t' read -r v n r; do [ "$v" = vai ] || continue; x=${r%%:*}; d=$(digital "${P[@]}" "ferramentas/roteiros/${x%@*}.py"); q=$(ja_passou "$d" "$n, na nuvem" "${MV_ZERO_DESDE:-0}"); [ -n "$q$SO_LA" ] || q=$(ja_passou "$d" "${n%%, *}" 0); [ -n "$q$SO_LA" ] || q=$(ja_passou "$d" "$n" 0) # voltou para o notebook na primeira volta e passou, inteiro ou só esta parte: a nuvem não repete
      if [ -n "$q" ]; then echo "passou      0 s  $n, na nuvem (às $q, mesmos arquivos)" >>"$PLACAR"; else alvo+=("$r"); echo "$r" >>"$D/pediu.lst"; fi; done <"$D/plano.tsv"
    # corre enquanto o notebook faz a parte dele. A saída fica em $D/envio.log e o código em $D/saiu
    rm -f "$D/saiu"; ( if [ ! -s "$D/pediu.lst" ]; then echo 0; elif "${NUVEM[@]}" pode >"$D/envio.log" 2>&1; then "${NUVEM[@]}" rodar "$D/r" "${pede[@]}" celular "${alvo[@]}" --de-novo --encolhido --inteiros "--nota=${MV_NOTA:-noite}" >>"$D/envio.log" 2>&1; echo $?; else echo 75; fi >"$D/saiu" ) & LA=$!
    da_nuvem() { # espera, põe no placar e anota o que passou; em $D/falta.lst, o que ela não provou
      wait $LA; local q n r x s; q=$(cat "$D/saiu"); sed 's/^/  | /' "$D/envio.log" 2>/dev/null | cut -c1-600; : >"$D/falta.lst" # recuado: "FALHOU" no começo da linha é só do placar, e a noite contaria a mesma falha duas vezes
      case $q in 0|1) ;; *) cp "$D/pediu.lst" "$D/falta.lst"; NUVEM_FORA=1; return ;; esac; [ -s "$D/r/partes.tsv" ] || return 0
      "${NOITE[@]}" placar "$D/r" "$D/plano.tsv" >"$D/placar.txt"; cat "$D/placar.txt" >>"$PLACAR"; cp "$D/r/falta.lst" "$D/falta.lst"
      while read -r n; do case "$n" in rapido|servidor) passou_agora "$T" "$n" ;; *) r=$(awk -F'\t' -v n="$n" '$2 == n { print $3 }' "$D/plano.tsv"); x=${r%%:*}; passou_agora "$(digital "${P[@]}" "ferramentas/roteiros/${x%@*}.py")" "$n, na nuvem" ;; esac; done <"$D/r/passou.lst"
      s=$(sed -nE 's/^(passou|FALHOU) +([0-9]+) s  rapido.*/\2/p' "$D/placar.txt"); if [ -n "$s" ]; then grep -qE '^FALHOU .* rapido' "$D/placar.txt"; r=$((1 - $?)); FALHOU=$(grep -hoE '^> Task :[^ ]+ FAILED' "$D"/r/app-*/saida.txt 2>/dev/null | cut -d' ' -f3 | sort -u | paste -sd' '); MV_ONDE=nuvem anotar "$MODO" "$([ $r = 0 ] && echo rapido || echo "${FALHOU:-:gradle}")" "$(echo "$(agora) - $s" | bc)" "$(agora)" 0 $r; echo "rapido: $([ $r = 0 ] && echo passou || echo "FALHOU em ${FALHOU:-gradle}"), $s s (nuvem)"; fi
      rm -rf "$MV_FOTOS/$(basename "$D")"; [ -n "$SO_LA" ] || cp -r "$D/r" "$MV_FOTOS/$(basename "$D")"; for x in debug prova; do [ -n "$SO_LA" ] || [ ! -s "$D/r/apk/$x/novo-$x.apk" ] || { mkdir -p "android/novo/build/outputs/apk/$x"; cp "$D/r/apk/$x/novo-$x.apk" "android/novo/build/outputs/apk/$x/"; }; done; }
  fi
  linux() { ( for r in ferramentas/roteiros/*.pc.sh; do case " $FORA " in *" $(basename "$r" .pc.sh) "*) continue ;; esac; [ "$r" != ferramentas/roteiros/volta.pc.sh ] || [ -d "$HOME/.local/opt/minha-vida-antes" ] || continue # sem a cópia guardada, não há volta a provar
        provar "Linux: $(basename "$r" .pc.sh)" timeout 400 ferramentas/tela-pc.sh "$r" -- ferramentas/tela-pc.sh "$r"; done
      for r in ferramentas/roteiros/*.gnome.sh; do provar "Linux, GNOME: $(basename "$r" .gnome.sh)" timeout 500 "$r" -- "$r"; done ) >"$PLACAR.linux" 2>&1 & linux=$!; }
  volta_antiga() { local r=ferramentas/roteiros/essencial.py; MV_APK="$AQUI/android/app/build/outputs/apk/prova/app-prova.apk" provar 'emulador: a volta (o app de sempre)' roteiro "$r" '' -- "${P[@]}" "$r"; }
  voz() { [ ! -d "$HOME/Android/voz/grpc" ] || { provar 'Android 17, conversa por voz' antigo voz novo_voz.py -- "${P[@]}" ferramentas/voz ferramentas/roteiros/novo_voz.py; desligar_antigo; }; }
  ENCOLHIDO="$AQUI/android/novo/build/outputs/apk/prova/novo-prova.apk"
  if [ -n "$SO_LA" ]; then da_nuvem; [ -z "${NUVEM_FORA:-}" ] || echo 'FALHOU          nuvem: não rodou' >>"$PLACAR"
  elif [ -n "$D" ]; then # enquanto a nuvem trabalha, o que nunca depende dela
    if estacao "app de sempre encolhido e programa do Linux" "$0" compilar :app:assembleProva :desktop:createDistributable; then linux; soltar_memoria; emulador_novo; volta_antiga; fi
    da_nuvem; [ -z "${NUVEM_FORA:-}" ] || echo 'a nuvem não rodou: a parte dela roda neste notebook. Não é falha do app'; [ ! -s "$D/falta.lst" ] || echo "o resto roda neste notebook: $(paste -sd';' "$D/falta.lst")"
    tarefas=$(sed -n 's/^app //p' "$D/falta.lst" | paste -sd' '); read -ra tarefas <<<"$tarefas"
    if grep -qx app "$D/falta.lst"; then meu_rapido --de-novo; elif [ ${#tarefas[@]} -gt 0 ]; then meu_rapido --so "${tarefas[@]}"; fi; ! grep -qx servidor "$D/falta.lst" || { estacao servidor servidor && passou_agora "$T" servidor; }
    "${NOITE[@]}" aqui "$D/plano.tsv" "$D/falta.lst" >"$D/aqui.tsv"; tem_app() { [ -s "$D/r/apk/prova/novo-prova.apk" ] || { [ -n "${MV_DESDE:-}" ] && [ "$(stat -c %Y "$ENCOLHIDO" 2>/dev/null || echo 0)" -ge "$MV_DESDE" ] && [ -s "$AQUI/$APK_AQUI" ]; }; }
    if tem_app || estacao 'APK encolhido' "$0" compilar :novo:assembleDebug :novo:assembleProva; then
      export MV_APK="$ENCOLHIDO"; soltar_memoria; while IFS=$'\t' read -r n r; do um_roteiro "$n" "$r" </dev/null; done < <(grep -v ^Android "$D/aqui.tsv"; grep ^Android "$D/aqui.tsv"); voz; fi
    [ -z "${linux:-}" ] || { wait $linux; cat "$PLACAR.linux"; }
  else # tudo aqui
    na_primeira rapido || meu_rapido --de-novo; na_primeira servidor || { estacao servidor servidor && passou_agora "$T" servidor; }
    if estacao 'APK encolhido e programa do Linux' "$0" compilar :novo:assembleProva :app:assembleProva :desktop:createDistributable; then
      export MV_APK="$ENCOLHIDO"; linux; soltar_memoria; emulador_novo
      while read -r r; do case "$r" in *@*) ;; *) um_roteiro "emulador: ${r%%:*}" "$r" </dev/null ;; esac; done <<<"$L"
      volta_antiga; um_roteiro 'Android 11: trancado' trancado@11; voz; wait $linux; cat "$PLACAR.linux"
    fi
  fi
  mapfile -t RESUMO <"$PLACAR"; grep -qE '^(FALHOU|CONFERIR)' "$PLACAR" && RUIM=1; rm -f "$PLACAR" "$PLACAR.linux"; [ -n "$SO_LA" ] || apagar
  anotar "$MODO" TOTAL "$T0" "$(agora)" 0 $RUIM
  echo; printf '%s\n' "${RESUMO[@]}"; echo "completo: $(veredito), $(printf %.0f "$(echo "($(agora) - $T0) / 60" | bc -l)") min, commit $(git rev-parse --short HEAD)$([ -z "$(git status --porcelain)" ] || echo ' COM MUDANÇAS FORA DO COMMIT')"; exit $RUIM ;;
roteiros) # <nome[@android][:pedaços]>...  os do emulador, com o APK de MV_APK ou o já compilado, com a mesma regra de repetir só o que falhou. É o que a nuvem roda em cada máquina
  shift; cd "$AQUI" || exit 1; MODO=roteiros; T0=$(agora); for x in "$@"; do p=''; case "$x" in *:*) p=${x#*:}; x=${x%%:*} ;; esac
    case "$x" in *@*) estacao "Android ${x#*@}: ${x%@*}" antigo "${x#*@}" "${x%@*}.py" "$p" </dev/null; desligar_antigo ;; *) estacao "emulador: $x" roteiro "ferramentas/roteiros/$x.py" "$p" </dev/null ;; esac; done
  echo; printf '%s\n' "${RESUMO[@]}"; echo "roteiros: $(veredito), $(printf %.1f "$(echo "($(agora) - $T0) / 60" | bc -l)") min"; exit $RUIM ;;
apagar) apagar ;;
ligar)
  "$ANDROID_HOME/platform-tools/adb" -s emulator-5580 shell true 2>/dev/null && { echo 'o emulador já está ligado'; exit 0; }
  echo $$ >"$FILAS/ligar.pid"; trap 'rm -f "$FILAS/ligar.pid" "$FILAS/religar"' EXIT; while :; do "${EMULADOR[@]}" >"$FILAS/emulador.log" 2>&1; [ -e "$FILAS/religar" ] || break; rm -f "$FILAS/religar"; done ;;
compilar)
  shift; [ $# -gt 0 ] || set -- :nucleo:test :desktop:test :novo:assembleDebug
  gradlear "$@"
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
  # sobra de uma rodada que morreu no meio: PIN posto, rede desligada, ligação tocando, letra grande. E o certificado de mentira do ensaio, que só sai religando
  if pronto; then
    case "$(timeout 20 "$ADB" -s emulator-5580 shell 'grep -q workers.dev /system/etc/hosts && echo CERTIFICADO; locksettings verify 2>&1 | grep -qi successfully || { input keyevent 224; input keyevent 82; sleep .5; input text 1234; input keyevent 66; sleep .5; locksettings clear --old 1234; }; wm dismiss-keyguard; svc wifi enable; svc data enable; cmd statusbar collapse; wm size reset; wm density reset; settings put system font_scale 1.0; cmd uimode night no >/dev/null' 2>/dev/null)" in *CERTIFICADO*) echo '      sobrou o certificado do ensaio: religando'; "$ADB" -s emulator-5580 emu kill >/dev/null 2>&1; for _ in $(seq 30); do [ -n "$(aberto)" ] || break; sleep 1; done; sleep 2 ;; esac
    for f in $(timeout 8 "$ADB" -s emulator-5580 emu gsm list 2>/dev/null | sed -nE 's/^(inbound from|outbound to) +([0-9]+).*/\2/p'); do "$ADB" -s emulator-5580 emu gsm cancel "$f" >/dev/null 2>&1; done
  fi
  if ! pronto; then
    liga || exit 3; sossego "$ADB"
    # cada "abrir limpo" registra o app de novo no Google para receber avisos, e limpar os dados não cancela o registro velho: um dia o Google recusa (TOO_MANY_REGISTRATIONS). Desinstalar cancela todos
    "$ADB" -s emulator-5580 uninstall app.minhavida.teste >/dev/null 2>&1
  fi
  # recém-ligado, o emulador às vezes abre "Pixel Launcher isn't responding" por cima do app e engole os toques. Travamento do nosso app continua sendo falha: emu.py erros lê no registro
  "$ADB" -s emulator-5580 shell 'settings put global hide_error_dialogs 1; settings put system notification_cooldown_enabled 0; settings put secure key_repeat_enabled 0' >/dev/null 2>&1 # o Android 17 põe sozinho o aviso "Notification cooldown" no meio da barra, e o toque que ia no botão cai em outro lugar. Tecla que demora a subir numa máquina ocupada repetia a letra ("PProva"): sem repetição
  cd "$AQUI" || exit 1; export MV_DADOS_TESTE="$FILAS/servidor-dados"; rm -rf "$MV_DADOS_TESTE"; mkdir -p "$MV_DADOS_TESTE"
  TZ=America/Sao_Paulo node ferramentas/servidor-teste.mjs 8790 "$MV_DADOS_TESTE" >"$FILAS/servidor.log" 2>&1 8>&- & sv=$!
  trap 'kill $sv 2>/dev/null; wait $sv 2>/dev/null; "$ADB" -s emulator-5580 shell "pkill -f \"[L]eitor leitor\"" 2>/dev/null; rm -f "$senha"; depois' EXIT # o Android só aceita um leitor de tela por vez: ligado, ele cegaria os roteiros dos ramos antigos
  for _ in $(seq 40); do curl -fs -o /dev/null http://127.0.0.1:8790/saude && break; sleep .25; done
  curl -fs -o /dev/null http://127.0.0.1:8790/saude || { echo "o servidor de teste não subiu: nada foi testado"; tail -5 "$FILAS/servidor.log"; exit 3; } # pasta nova: rode npm ci
  timeout 900 "$@" ;;
*) sed -n '/^#   /p' "$0"; exit 2 ;;
esac
