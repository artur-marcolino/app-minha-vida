# A Mesa no programa do computador, com mouse e teclado de verdade, contra o servidor de teste:
#   ferramentas/tela-pc.sh ferramentas/roteiros/novo_mesa.pc.sh [LARGURAxALTURA]
# TAM=1920x1080
F="${MV_FOTOS:-$HOME/Android/filas/fotos}/novo-mesa-pc-$TAM"; mkdir -p "$F"; B=http://127.0.0.1:$P; certos=0; falhas=0; L=${TAM%x*}; A=${TAM#*x}; G="$MV_PASTA/.local/share"
ok() { if [ "$2" = 0 ]; then certos=$((certos + 1)); echo "ok    $1"; else falhas=$((falhas + 1)); echo "FALHA $1"; foto "$F/falha-$falhas.png" >/dev/null; fi; }
ate() { local s=$1; shift; for _ in $(seq $((s * 4))); do "$@" >/dev/null 2>&1 && return 0; sleep .25; done; return 1; }
sessao_guardada() { grep -rqs '^t=' "$G"; }
CK=$(curl -s -o /dev/null -D - $B/auth/dev | tr -d '\r' | sed -n 's/^[Ss]et-[Cc]ookie: \(mv_s=[^;]*\).*/\1/p')
api() { curl -s -X "$1" -H "cookie: $CK" -H "origin: $B" -H 'content-type: application/json' "$B/api/hermes$2" ${3:+-d "$3"}; }
teste() { curl -s -XPOST "$B/teste/$1"; }
campo() { python3 -I -c 'import json,sys; print(json.load(sys.stdin)[sys.argv[1]])' "$1"; }
sossego() { ate 25 sh -c "curl -s -XPOST $B/teste/sossego | grep -q '\"livre\":true'"; }
assunto() { local id; id=$(api POST /conversas "{\"titulo\":\"$1\"}" | campo id); api PATCH "/conversas/$id" "{\"titulo\":\"$1\"}" >/dev/null; [ -z "${2:-}" ] || { api POST "/conversas/$id/enviar" "{\"texto\":\"$2\"}" >/dev/null; sossego; }; echo "$id"; }
quantas() { teste hermes | python3 -I -c 'import json,sys; print(len(json.load(sys.stdin)))'; }
# uma pergunta em Python sobre o que o servidor guardou: m["pecas"], m["telas"]
mesa() { teste mesa | python3 -I -c 'import json,sys; m=json.load(sys.stdin); P={p["titulo"]:p for p in m["pecas"]}; T={x["id"]:x for t in m["telas"] for x in json.loads(t["lugares"])}; sys.exit(0 if eval(sys.argv[1]) else 1)' "$1"; }
# o canto de cima de uma peça, em px da janela: "x y", pela arrumação guardada
lugar() { teste mesa | L=$L A=$A python3 -I -c '
import json,sys,os
m=json.load(sys.stdin); i={p["titulo"]:p["id"] for p in m["pecas"]}[sys.argv[1]]; q={x["id"]:x for t in m["telas"] for x in json.loads(t["lugares"])}[i]; L=int(os.environ["L"]); g=L>=2600; z=1.25 if g else 1
esq,dir_,v,pi,pf,top=(440,480,56,32,60,40) if g else (300,330,36,14,36,26) if L-72>=1430 else (230,270,24,8,24,26); x0=72+pi+esq+v; W=L-x0-v-dir_-pf; C=max(3,round((W+16*z)/(195*z))); cw=(W-16*z*(C-1))/C
print(round(x0+q["c"]*(cw+16*z)), round(top+q["r"]*76*z))' "$1"; }
pegar() { "$X/bin/xdotool" mousemove "$1" "$2" sleep .15 mousedown 1; for i in 1 2 3 4 5 6 7 8 9 10; do "$X/bin/xdotool" mousemove $(($1 + ($3 - $1) * i / 10)) $(($2 + ($4 - $2) * i / 10)); sleep .03; done; sleep .5; }
soltar() { "$X/bin/xdotool" mouseup 1; sleep 1.6; }

teste 'porta?v=1' >/dev/null; CASA=$(assunto 'Casa' 'meus gastos do mês'); assunto 'Aplicativo' 'manda o arquivo' >/dev/null; api POST "/conversas/$CASA/enviar" '{"texto":"os gastos de novembro"}' >/dev/null; sossego; teste agentes >/dev/null; teste 'mesa?v=1' >/dev/null
api POST "/conversas/$CASA/enviar" '{"texto":"meus gastos do mês"}' >/dev/null; sleep 3; api POST "/conversas/$CASA/enviar" '{"texto":"os gastos de novembro, crie uma tarefa: comprar café"}' >/dev/null; sleep 4
abrir; clicar $((L / 2)) $((A / 2 + 110)) 1 5; ate 10 sessao_guardada; ok "entra e guarda a sessão" $?; ate 15 mesa 'len(T) > 0 and "Gastos do mês" in P'; ok "abre na Mesa, com peças de verdade" $?; sleep 3; foto "$F/01-abre.png" >/dev/null
N=$(quantas); read -r x y < <(lugar 'Gastos do mês'); read -r x2 y2 < <(lugar 'Gastos de novembro')
pegar $((x2 + 90)) $((y2 + 26)) $((x + 170)) $((y + 170)); foto "$F/02-juntando.png" >/dev/null; soltar; mesa 'any(k.startswith("jt_") for k in T)'; ok "soltar no meio junta" $?; foto "$F/03-comparar.png" >/dev/null
tecla ctrl+z; sleep 2; mesa 'not any(k.startswith("jt_") for k in T)'; ok "Ctrl Z separa" $?; foto "$F/04-desfeito.png" >/dev/null
read -r x y < <(lugar 'Gastos do mês'); era="$x $y"; pegar $((x + 90)) $((y + 26)) $((x + 90 + 260)) $((y + 26 + 230)); foto "$F/05-na-mao.png" >/dev/null; soltar; [ "$(lugar 'Gastos do mês')" != "$era" ]; ok "mover muda o lugar guardado" $?; foto "$F/06-moveu.png" >/dev/null
[ "$(quantas)" = "$N" ]; ok "nada disso chamou a Rami" $?
read -r x y < <(lugar 'Gastos do mês'); clicar $((x + 90)) $((y + 26)) 1 1; escrever "refaz isso, os gastos"; foto "$F/07-apontada.png" >/dev/null; tecla Return; ate 15 mesa 'json.loads(P["Gastos do mês"]["conteudo"]).get("v") == 2'; ok "refaz isso traz a versão nova da mesma peça" $?; sleep 2; foto "$F/08-refeita.png" >/dev/null; [ "$(quantas)" = "$((N + 1))" ]; ok "com uma mensagem só" $?
rm -f "$F/_agora.png"; echo "$certos passaram, $falhas falharam"; [ $falhas = 0 ]; resultado=$?
