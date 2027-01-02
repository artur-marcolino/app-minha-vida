#!/usr/bin/env bash
# A bateria completa do app que está no ar (o novo, android/novo, 2.x), de madrugada e sem ninguém esperando, e ao mesmo tempo o Windows (enviar.sh completo). Não publica nada.
# Noite comum: na nuvem o que funciona lá, com o app encolhido; no notebook, a lista de docs/nativo/NUVEM.md, a volta ao app de sempre e as provas do Linux (bancada.sh completo --nuvem). Nuvem fora: aquela parte volta sozinha para o notebook.
# Noite inteira, a de domingo: tudo no notebook, e a nuvem prova o mesmo código ao lado. O registro compara as duas; o que falhou só aqui vai no aviso, porque a nuvem deixou escapar. Domingo pulado? É a primeira noite que der, mesmo com o código parado.
#   Domingo porque é a manhã em que ele não trabalha: a noite inteira leva umas 2 h e pode passar das 7h sem atrasar pedido dele.
#   ferramentas/madrugada.sh            o que o minha-vida-madrugada.timer chama de 20 em 20 min, das 4h40 às 8h (o backup é às 4h). Roda uma vez por noite, na primeira hora em que dá
#   ferramentas/madrugada.sh instalar   põe o timer no lugar e o liga
#   ferramentas/madrugada.sh ver        as últimas noites
# Só roda se o código de "nativo" mudou desde a última noite, na tomada e com internet. Usa uma pasta só dela, ~/Android/oficinas/madrugada. ENSAIO=1 (com ESTADO, PASTA, MV e WINDOWS trocados) roda de dia, como um agente qualquer na fila.
# Agentes mudando o app: espera 40 min sem ninguém mexer no código (às 8h, a última chance, basta a bancada livre). Se um agente pedir a bancada no meio, ela sai da frente; o que já passou fica anotado e não repete.
# Falhou? Roda de novo só o que falhou: o que passou na primeira volta, com os mesmos arquivos, a segunda não repete, nem os testes pequenos. Falhou outra vez: vira um agente da Rami, que conserta sem publicar e conta ao dono na conversa. Não se repetiu: fica só no registro.
set -uo pipefail
CASA="$(cd "$(dirname "$0")/.." && pwd)"; FILAS="$HOME/Android/filas"
E="${ESTADO:-$FILAS/madrugada}"; REG="$E/registro.log"; PASTA="${PASTA:-$HOME/Android/oficinas/madrugada}"
COMPLETO="${COMPLETO:-ferramentas/bancada.sh completo}"; WINDOWS="${WINDOWS:-windows}"; MEMORIA="${MEMORIA:-memoria_pc}" # trocáveis, para provar o caminho do aviso sem rodar a bateria
MV="${MV:-python3 $HOME/.hermes/hub/minha_vida.py}"
CONVERSA="${CONVERSA:-api_1798065114_02096cd4}" # "Oficina da Rami", onde se fala do app; se ela sumir, vale a do agente mais recente
for d in "$HOME"/.hermes/tools/{node,npm}-*/bin; do [ -d "$d" ] && PATH="$d:$PATH"; done; export PATH MV_NOTA="${MV_NOTA:-madrugada}" DA_NOITE=1 # o Node vem com o Hermes e a pasta muda de nome a cada versão
RAMO="${RAMO:-nativo}"; mkdir -p "$E"; hoje() { echo "${HOJE:-$(date +%F)}"; }; anota() { printf '%s %s\n' "$(date '+%F %T')" "$*" | tee -a "$REG"; }
impede() { # diz o que impede de rodar agora; calado, pode
  local b=/sys/class/power_supply s; [ -z "${ENSAIO:-}" ] || return
  [ "$(cat $b/A*/online 2>/dev/null | head -1)" = 0 ] && { echo 'fora da tomada'; return; }
  [ "$(cat $b/BAT*/capacity 2>/dev/null | head -1)" -lt 30 ] 2>/dev/null && { echo 'bateria abaixo de 30%'; return; }
  curl -fsS -m 10 -o /dev/null "${URL_INTERNET:-https://1.1.1.1/cdn-cgi/trace}" 2>/dev/null || { echo 'sem internet'; return; }
  for s in "$FILAS/emulador" "$FILAS/compilar" "$HOME/.hermes/hub/publicar.lock"; do [ ! -e "$s" ] || flock -n "$s" true || { echo "em uso: $(basename "$s")"; return; }; done
  s=$(agente); [ -z "$s" ] || { echo "um agente está testando ($s)"; return; }
  # entre um roteiro e outro as travas ficam livres: quem usou há menos de 10 min ainda está no meio
  [ -n "$(find "$FILAS/senhas" -maxdepth 0 -mmin "-${FOLGA:-10}" 2>/dev/null)" ] && { echo 'um agente usou o emulador há menos de 10 min'; return; }
  [ "$(date +%-H)" -ge 8 ] && return
  s=$(git -C "$CASA" worktree list --porcelain | sed -n 's/^worktree //p' | grep -vx "$PASTA" | while read -r d; do
    find "$d" \( -name node_modules -o -name build -o -name dist -o -name .git -o -name .gradle -o -name .kotlin -o -name .codegraph -o -name __pycache__ \) -prune -o -type f -mmin "-${QUIETO:-40}" -print -quit 2>/dev/null; done | head -1)
  [ -z "$s" ] || echo "o código ainda está mudando ($s)"
}
agente() { # alguém de fora desta pasta usando a bancada? "ligar" não conta: esquecido em segundo plano, impediria para sempre
  # nem o que nasceu desta noite (DA_NOITE no ambiente): tools/test/noite.test.mjs abre bancadas de mentira em /tmp, e a noite cedia a vez a elas (1 e 2/01/2027)
  [ -z "${ENSAIO:-}" ] || return; local p c e; for p in $(pgrep -f 'ferramentas/(bancada\.sh (rapido|mudanca|completo|compilar|usar)|ensaio-atualizacao\.sh|publicar-app\.sh)'); do
    c=$(readlink "/proc/$p/cwd") || continue; case "$c" in "$PASTA"*) continue ;; esac; e=$(tr '\0' '\n' 2>/dev/null <"/proc/$p/environ"); case $'\n'"$e" in $'\n' | *$'\nDA_NOITE='*) continue ;; esac; echo "$c"; return; done # ambiente vazio: acabou enquanto eu olhava
}
desligar() { "$HOME/Android/Sdk/platform-tools/adb" -s emulator-5580 emu kill >/dev/null 2>&1 && for _ in $(seq 20); do pgrep qemu-system >/dev/null || break; sleep 1; done; }
bateria() { # <registro> [opções do completo]: numa sessão só dela. Um agente pediu a bancada? Para tudo, desliga o emulador e sai: ninguém espera por ela
  local p quem log="$1"; shift; setsid $COMPLETO "$@" >"$log" 2>&1 & p=$!
  while kill -0 $p 2>/dev/null; do sleep 5; quem=$(agente); [ -z "$quem" ] || { pkill -STOP -s $p; desligar; pkill -KILL -s $p; [ -z "${LADO:-}" ] || pkill -KILL -s "$LADO"; python3 -I ferramentas/nuvem/nuvem.py cancelar "$E"/nuvem-{1,2}/r; kill "$w" 2>/dev/null; anota "cedi a vez a $quem"; exit 0; }; done; wait $p
  grep -E '^completo: ' "$log" >/dev/null || { anota "a bateria parou no meio: $(tail -1 "$log" | cut -c1-120)"; [ -z "${LADO:-}" ] || pkill -KILL -s "$LADO"; python3 -I ferramentas/nuvem/nuvem.py cancelar "$E"/nuvem-{1,2}/r; kill "$w" 2>/dev/null; exit 1; }
}
tipo_da_noite() { # deixa TIPO (comum ou inteira) e DESDE: quando a inteira desta semana começou. O que passou nela não se repete se ela for interrompida
  local d k s feita dom; read -r d k s 2>/dev/null <"$E/tipo"; read -r feita _ 2>/dev/null <"$E/inteira"; dom=$(date -d "$(hoje) -$(date -d "$(hoje)" +%w) days" +%F); TIPO=comum; DESDE=$(date +%s)
  if [ "${d:-}" = "$(hoje)" ]; then TIPO=$k; DESDE=$s # outra tentativa na mesma noite
  elif [[ "${feita:-0}" < "$dom" ]]; then TIPO=inteira; [ "${k:-}" != inteira ] || [[ ! "$d" > "${feita:-0}" ]] || DESDE=$s; fi
}
ao_lado() { # a nuvem prova o mesmo código que a noite inteira, com a mesma regra: o que falhou roda outra vez, em outra máquina
  rm -rf "$E"/nuvem-{1,2}; $COMPLETO --so-nuvem "$E/nuvem-1" >"$E/nuvem-1.log" 2>&1; ! grep -E '^FALHOU ' "$E/nuvem-1.log" | grep -v 'nuvem: não rodou' >/dev/null || MV_DESDE=$t0 $COMPLETO --so-nuvem "$E/nuvem-2" >"$E/nuvem-2.log" 2>&1; }
falhas() { sed -nE 's/^FALHOU +([0-9]+ s +)?//p' "$1" | sed -E 's/  \(.*//; s/^rapido:.*/testes pequenos (rapido)/; s/, na nuvem$//; s/, (parte [0-9]+|só [a-z_,]+)$//' | LC_ALL=C sort -u; } # só as linhas do placar final. O lugar sai do nome: falhou na nuvem e depois aqui é a mesma falha
conhecidos() { # alarme falso que a nuvem já deu numa noite inteira, e hoje deu de novo nas duas voltas: quem decide é o notebook, só com aquele pedaço. Passou aqui, fica no registro e não vira aviso
  local n r x; while IFS=$'\t' read -r n r; do [ "$(falhas "$E/2.log" | grep -cxF "$n")" = 1 ] && [ "$(sed -nE 's/^FALHOU +([0-9]+ s +)?//p' "$E/2.log" | grep -cE "^$n(,|  |\$)")" = 1 ] || continue # o mesmo roteiro falhou em mais de um pedaço: não é só o alarme conhecido
    x=0; MV_SO_AQUI=1 MV_APK="$PASTA/android/novo/build/outputs/apk/prova/novo-prova.apk" ${UM_SO:-ferramentas/bancada.sh roteiros} "$r" >"$E/3.log" 2>&1 || x=1; [ $x = 0 ] || continue
    certas=$(grep -vxF "$n" <<<"$certas"); anota "alarme falso conhecido da nuvem: $n falhou lá nas duas voltas e passou aqui ($r)"; done < <(python3 -I ferramentas/noite.py conhecido "$E"); }
windows() {
  local s r; ferramentas/enviar.sh completo >"$E/envio.log" 2>&1; s=$?
  if [ $s = 4 ]; then echo "   falhou em envio barrado: $(tail -1 "$E/envio.log" | cut -c1-200)" >"$E/windows.log"; return 1; fi # esperar não resolve: alguém tem de tirar o que não pode ser público
  [ $s = 0 ] || { anota "Windows não rodou: $(tail -1 "$E/envio.log" | cut -c1-160)"; return 2; }
  esperar_windows; s=$?; [ $s = 1 ] || return $s
  r=$(sed -nE 's#.*/actions/runs/([0-9]+)$#\1#p' "$E/windows.log" | head -1)
  gh run rerun "$r" --failed -R artur-marcolino/app-minha-vida && sleep 30 || return 2 # só a parte que falhou, com o mesmo instalador
  esperar_windows
}
memoria_pc() { # a placa de vídeo só existe no PC dele: instalador desta noite, desempacotado e medido lá, uns 10 min. 0 passou, 1 engordou, 2 não deu para medir (e isso não é falha)
  local m; rm -rf "$E/msi"; python3 ferramentas/pc/pc.py msi "$E/msi" >"$E/memoria-pc.log" 2>&1 || return 2
  m=$(ls "$E"/msi/*.msi 2>/dev/null | head -1); [ -n "$m" ] || return 2; MV_ESPERA_PC=20 python3 ferramentas/pc/memoria.py "$m" >>"$E/memoria-pc.log" 2>&1; case $? in 0) return 0 ;; 1) return 1 ;; *) return 2 ;; esac
}
esperar_windows() { # 0 passou, 1 um passo falhou, 2 não dá para saber (GitHub fora do ar, rodada cancelada)
  ferramentas/enviar.sh esperar | tee "$E/windows.log"; [ "${PIPESTATUS[0]}" = 0 ] && return 0
  grep 'falhou em' "$E/windows.log" >/dev/null && return 1; anota "Windows sem resultado: $(tail -1 "$E/windows.log" | cut -c1-160)"; return 2
}
avisar() { # o aviso é o fim de um agente: a Rami conta na conversa e o celular notifica. O que não saiu fica guardado e sai na próxima hora
  [ -s "$E/avisar.txt" ] || return 0
  local c; for c in "$CONVERSA" "$($MV agente listar | python3 -I -c 'import json, sys; print(next((a["conversa"]["id"] for a in json.load(sys.stdin).get("agentes", []) if a.get("conversa")), ""))')"; do
    [ -n "$c" ] && $MV agente criar --conversa "$c" --titulo 'Conserto da madrugada' --projeto "$CASA" --objetivo "$(cat "$E/avisar.txt")" \
      --pronto 'O dono sabe, em português simples, o que quebrou e se já está consertado. Nada publicado.' >"$E/aviso.json" && { rm -f "$E/avisar.txt"; anota "avisado na conversa $c"; return 0; }
  done
  anota 'o aviso não saiu: fica para a próxima hora'; return 1
}
noite() {
  avisar; local novo velho cor por f1 f2 certas w t0 parado='' a b LADO='' escapou=''
  # silêncio só vale como boa notícia se a rotina estiver viva
  if [ -n "$(find "$E/viva" -mmin +4320 2>/dev/null)" ]; then
    printf 'A bateria completa da madrugada não consegue terminar há mais de três noites. Descubra por quê e conserte, sem publicar nada. As últimas linhas de %s:\n%s\n' "$REG" "$(tail -12 "$REG")" >"$E/avisar.txt"; touch "$E/viva"; avisar; fi
  novo=$(git -C "$CASA" rev-parse "$RAMO") || exit 1; read -r velho cor 2>/dev/null <"$E/ultima"
  [ -n "${velho:-}" ] && git -C "$CASA" diff --quiet "$velho" "$novo" -- . ':!docs' ':!*.md' 2>/dev/null && parado=1
  tipo_da_noite; [ -n "$parado" ] && [ $TIPO = comum ] && { touch "$E/viva"; echo "nada mudou desde a última noite ($cor)"; exit 0; }
  [ "$(date -r "$E/ultima" +%F 2>/dev/null)" = "$(hoje)" ] && { echo 'já rodou hoje: o que entrou depois fica para a próxima noite'; exit 0; }
  por=$(impede); [ -z "$por" ] || { anota "não rodei: $por"; exit 0; }
  t0=$(date +%s); echo "$(hoje) $TIPO $DESDE" >"$E/tipo"; anota "começo: ${novo:0:10}, noite $TIPO"
  [ -d "$PASTA" ] || git -C "$CASA" worktree add -q -B "$(basename "$PASTA")" "$PASTA" "$novo" || exit 1
  cd "$PASTA" && git reset -q --hard && git clean -fdq && git checkout -q -B "$(basename "$PASTA")" "$novo" || { anota 'a pasta da madrugada não atualizou'; exit 1; }
  if ! cmp -s package-lock.json "$E/package-lock.json" || [ ! -d node_modules ]; then npm ci --silent && cp package-lock.json "$E/" || { anota 'npm ci falhou'; exit 1; }; fi
  mkdir -p public && cp -r "$CASA/public/estela-arte" public/
  # um "bancada.sh ligar" esquecido prenderia o emulador num processo apertado de memória: a noite começa com um novo
  [ -n "${ENSAIO:-}" ] || { kill "$(cat "$FILAS/ligar.pid" 2>/dev/null)" 2>/dev/null; desligar; }
  pgrep -x adb >/dev/null || systemd-run --user --scope -q "$HOME/Android/Sdk/platform-tools/adb" start-server >/dev/null 2>&1 # nascido aqui dentro, ele morreria com a noite, no meio do trabalho de um agente
  [ -z "$parado" ] || WINDOWS=true # a noite inteira com o código parado: o Windows já o provou
  rm -rf "$E"/{1,2,3}.log "$E"/nuvem-{1,2} "$E"/nuvem-{1,2}.log; ( for _ in $(seq 360); do grep '^rapido: ' "$E/1.log" >/dev/null 2>&1 && break; sleep 5; done; $WINDOWS ) 7>&- & w=$! # na máquina do GitHub, enquanto o celular simulado trabalha aqui: só precisa dos testes pequenos deste commit
  if [ $TIPO = inteira ]; then export MV_ZERO_DESDE=$DESDE t0 E COMPLETO; export -f ao_lado; setsid bash -c ao_lado 7>&- & LADO=$!; a=(); b=(); else a=(--nuvem "$E/nuvem-1"); b=(--nuvem "$E/nuvem-2"); fi
  bateria "$E/1.log" "${a[@]}"; f1=$(falhas "$E/1.log"); certas=''
  if [ -n "$f1" ]; then MV_DESDE=$t0 bateria "$E/2.log" "${b[@]}"; f2=$(falhas "$E/2.log"); certas=$(LC_ALL=C comm -12 <(echo "$f1") <(echo "$f2")); anota "não se repetiu: $(LC_ALL=C comm -23 <(echo "$f1") <(echo "$f2") | paste -sd';')"; fi
  grep -hE '^CONFERIR|^passou .*falhou uma vez e passou' "$E/1.log" | while read -r l; do anota "tropeço: $l"; done
  [ -z "$(grep -h 'a nuvem não rodou' "$E"/{1,2}.log 2>/dev/null)" ] || anota "a nuvem não rodou: a parte dela rodou no notebook ($(cat "$E"/nuvem-{1,2}/envio.log 2>/dev/null | grep -E '^nuvem: ' | tail -1 | cut -c1-200))"
  if [ $TIPO = inteira ]; then echo "$(hoje) ${novo:0:10}" >"$E/inteira"; wait "$LADO"; while read -r l; do anota "$l"; done < <(python3 -I ferramentas/noite.py comparar "$E"); escapou=$(cat "$E/escapou.txt" 2>/dev/null); elif [ -n "$certas" ]; then conhecidos; fi
  wait $w; w=$?; [ $w = 1 ] && certas=$(printf '%s\n%s' "$certas" "Windows: $(sed -nE 's/^ +falhou em //p' "$E/windows.log" 2>/dev/null | paste -sd';')" | sed '/^$/d')
  $MEMORIA; case $? in 0) anota 'memória no PC: passou' ;; 1) certas=$(printf '%s\n%s' "$certas" "Memória no PC dele: $(grep -E '^(FALHA|só )' "$E/memoria-pc.log" 2>/dev/null | paste -sd';') ($E/memoria-pc.log)" | sed '/^$/d') ;; *) anota 'memória no PC: não deu para medir' ;; esac
  if [ -n "$certas" ]; then cor=vermelha
    cat >"$E/avisar.txt" <<TXT
A bateria completa da madrugada de $(date +%d/%m/%Y) falhou duas vezes seguidas, no ramo nativo, commit ${novo:0:10}. Falhou em:
$certas
${escapou:+
A nuvem provou o mesmo código e NÃO acusou o que está abaixo. Além de consertar o defeito, descubra por que ela deixou passar; se não der para consertar a prova de lá, ponha o pedaço em PEDACO_AQUI (ferramentas/nuvem/nuvem.py), para ficar no notebook toda noite, e diga isso ao dono:
$escapou
}
Onde cada uma rodou:
$(grep -hE '^FALHOU ' "$E/2.log" 2>/dev/null | cut -c1-300)

Registros: $E/1.log, $E/2.log, o que veio da nuvem em $E/nuvem-1 e $E/nuvem-2 (saída e fotos de cada parte) e, do Windows, $E/windows.log. Fotos: $FILAS/fotos/$(git rev-parse --short HEAD). O que mudou desde a última noite: git -C $CASA log --oneline ${velho:-$novo~10}..$novo
O app testado é o que está no ar, o novo (telas em android/novo, dados e avisos nas pastas dados e avisos de android/app, que os dois dividem). Só "a volta" e o atualizar do Windows usam o app de sempre (android/app).
1. Leia a skill minha-vida-hermes (testes) e descubra a causa: defeito do app ou erro do teste. Abra a foto da falha antes de concluir.
2. Conserte em ramo próprio a partir de nativo, prove com ferramentas/bancada.sh mudanca e junte em nativo. NÃO publique app nem servidor. NÃO mande ramo nenhum ao GitHub: o repositório é público e o histórico tem dado pessoal dele. Para o Windows, só ferramentas/enviar.sh, que manda uma foto sem histórico.
3. Termine dizendo ao dono, sem termo técnico e em até cinco linhas: o que quebrou e em que tela, se isso já está no celular dele ou só no código novo, se já está consertado, e se falta o OK dele para publicar. Se era só erro do teste, diga em uma linha que o app está bom.
TXT
  elif [ $w = 2 ]; then cor=''; else cor=verde; fi
  [ -z "$cor" ] || { echo "$novo $cor" >"$E/ultima"; touch "$E/viva"; } # sem o Windows a noite não fecha: a próxima hora tenta de novo, e o que já passou no notebook não repete
  anota "fim: ${cor:-incompleta}, $((($(date +%s) - t0) / 60)) min, $(python3 -I ferramentas/noite.py tempo "$t0" "$PASTA" 2>/dev/null || echo '?') min de provas no notebook${certas:+, falhou em: $(echo "$certas" | paste -sd';')}"; avisar
}
case "${1:-}" in
'') exec 7>"$E/trava"; flock -n 7 || { echo 'já está rodando'; exit 0; }; noite; exit ;;
instalar) cp "$CASA"/ferramentas/minha-vida-madrugada.{service,timer} "$HOME/.config/systemd/user/" && systemctl --user daemon-reload && systemctl --user enable -q --now minha-vida-madrugada.timer && touch "$E/viva" && systemctl --user list-timers minha-vida-madrugada.timer --no-pager | head -2 ;;
ver) tail -20 "$REG" ;;
*) sed -n '2,12p' "$0"; exit 2 ;;
esac
