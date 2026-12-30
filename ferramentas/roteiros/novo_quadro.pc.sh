# O Quadro no programa do computador de verdade, contra o servidor de teste, que roda as regras de verdade: arrastar com o mouse, contar o que chegou ao Hermes, e quanto pesam os robôs se mexendo.
#   ferramentas/tela-pc.sh ferramentas/roteiros/novo_quadro.pc.sh [LARGURAxALTURA]       as fotos se olham: aqui não há leitor de tela
# TAM=1920x1080
# O processador medido aqui é um teto: sem placa de vídeo, quem desenha é ele.
F="${MV_FOTOS:-$HOME/Android/filas/fotos}/quadro-pc-$TAM"; mkdir -p "$F"; rm -f "$F"/*.png; B=http://127.0.0.1:$P; L=${TAM%x*}; A=${TAM#*x}; certos=0; falhas=0; CK=$(sessao)
ok() { if [ "$2" = 0 ]; then certos=$((certos + 1)); echo "ok    $1"; else falhas=$((falhas + 1)); echo "FALHA $1"; foto "$F/falha-$falhas.png" >/dev/null; fi; }
ate() { local s=$1; shift; for _ in $(seq $((s * 4))); do "$@" >/dev/null 2>&1 && return 0; sleep .25; done; return 1; }
foto_() { foto "$F/$1.png" >/dev/null; }
pede() { curl -s -X "$1" -H "cookie: $CK" -H "origin: $B" -H 'content-type: application/json' "$B$2" ${3:+-d "$3"}; }
# tem <expressão>: a = agentes no quadro, i = ideias, h = pedidos que o Hermes recebeu
tem() { { pede GET /api/hermes/agentes; echo; curl -s -XPOST "$B/teste/hermes"; } | python3 -I -c "
import json,sys
x,y=sys.stdin.read().split('\n',1); x=json.loads(x); a=[k for k in x['agentes'] if not k.get('fora')]; i=x['ideias']; h=[str(r['input']).lower() for r in json.loads(y)]
sys.exit(0 if eval(sys.argv[1]) else 1)" "$1"; }
leva() { "$X/bin/xdotool" mousemove "$1" "$2"; sleep .2; "$X/bin/xdotool" mousedown 1; for k in $(seq 1 12); do "$X/bin/xdotool" mousemove $(($1 + ($3 - $1) * k / 12)) $(($2 + ($4 - $2) * k / 12)); sleep .03; done; sleep .3; [ -z "${5:-}" ] || foto_ "$5"; "$X/bin/xdotool" mouseup 1; sleep .6; }
gasto() { local s=0 p; for p in $app $(pgrep -P $app); do s=$((s + $(sed 's/.*) //' /proc/$p/stat 2>/dev/null | awk '{n = $12 + $13} END {print n + 0}'))); done; echo $s; } # centésimos de segundo
mede() { "$X/bin/xdotool" mousemove $((L / 2)) $((A - 4)); sleep 4; local a b; a=$(gasto); sleep 15; b=$(gasto); printf 'peso  %-34s %s%% de um núcleo\n' "$1" $(((b - a) / 15)); }
quieto() { [ "$(grep -v Gjs "$T/app.log" | grep -cE 'Exception|^E/')" = 0 ]; }

curl -s -XPOST "$B/teste/zerar" >/dev/null; curl -s -XPOST "$B/teste/demora?ms=100" >/dev/null
for t in "comparar o seguro demorado" "arrumar as notas demorado" "capa do album demorado"; do pede POST /api/hermes/ideias "{\"id\":\"p_$(echo "$t" | tr -dc a-z)\",\"texto\":\"$t\"}" >/dev/null; done; ate 5 tem 'len(i)==3'; ok "três ideias guardadas" $?
abrir; clicar $((L / 2)) $((A / 2 + 110)) 1 5; ate 10 grep -rqs '^t=' "$MV_PASTA/.local/share"; ok "entrou" $?; clicar 140 $((A - 260)); mede "conversa vazia"; tecla ctrl+5; sleep 2; foto_ 1-ideias; mede "quadro, ninguém trabalhando"
W5=$(((L - 300) / 5)); X1=$((300 + 80)); XF=$((300 + W5 + W5 / 2)); Y1=230 # o robô do primeiro cartão de Ideias, e o meio da coluna Fila
# MV_ANTES=1 com MV_BIN=<programa publicado>: só o peso da lista de antes, para comparar
if [ -n "${MV_ANTES:-}" ]; then for n in 1 2 3; do pede POST /api/hermes/ideias "{\"id\":\"q_$n\",\"texto\":\"pesquisar e testar o caso $n demorado\",\"comecar\":true}" >/dev/null; [ $n = 2 ] || { sleep 14; foto_ "antes-$n"; mede "lista de antes, $n trabalhando"; }; done; fechar; return 0; fi
leva $X1 $Y1 $((X1 + 30)) $((Y1 + 60)); sleep 1; tem 'len(i)==3 and not a'; ok "soltar na mesma coluna não começa nada" $?
leva $X1 $Y1 $XF 500 2-levando; ate 5 tem 'len(i)==2 and len(a)==1'; ok "arrastar até a Fila começa um agente" $?; foto_ 3-na-fila
ate 25 tem 'a[0]["estado"]=="rodando"'; ok "passada a espera, ele trabalha" $?; sleep 2; tem 'len([x for x in h if "demorado" in x])==1'; ok "o Hermes recebeu um pedido só" $?; foto_ 4-fazendo; mede "quadro, 1 trabalhando"
for n in 1 2 3 4 5; do pede POST /api/hermes/ideias "{\"id\":\"q_$n\",\"texto\":\"pesquisar e testar o caso $n demorado\",\"comecar\":true}" >/dev/null; done; ate 40 tem 'len([k for k in a if k["estado"]=="rodando"])==x["limite"]'; ok "trabalham juntos até o limite, e os outros esperam" $?; sleep 3; foto_ 5-seis; mede "quadro, no limite"
clicar $((300 + W5 * 2 + W5 * 3 / 4)) 260 1 2; foto_ 6-aberto; mede "quadro e um agente aberto ao lado"
tecla ctrl+1; sleep 1; mede "outra tela, no limite"
curl -s -XPOST "$B/teste/parar" >/dev/null; quieto; ok "nenhum erro no registro do programa" $?
echo "$certos certos, $falhas falhas; fotos em $F"; resultado=$falhas
