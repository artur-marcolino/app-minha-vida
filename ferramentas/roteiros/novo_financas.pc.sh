# Finanças no programa do Linux, com o mouse: arrastar o teto, simular pela régua, registrar no VR e reabrir. Dados inventados (financas_cena.py).
#   ferramentas/tela-pc.sh ferramentas/roteiros/novo_financas.pc.sh
# TAM=1920x1080
F="${MV_FOTOS:-$HOME/Android/filas/fotos}/financas-pc"; mkdir -p "$F"; B=http://127.0.0.1:$P; certos=0; falhas=0; L=${TAM%x*}; A=${TAM#*x}; G="$MV_PASTA/.local/share"
ok() { if [ "$2" = 0 ]; then certos=$((certos + 1)); echo "ok    $1"; else falhas=$((falhas + 1)); echo "FALHA $1"; foto "$F/falha-$falhas.png"; fi; }
ate() { local s=$1; shift; for _ in $(seq $((s * 4))); do "$@" >/dev/null 2>&1 && return 0; sleep .25; done; return 1; }
# lê o que está gravado no servidor de teste: a expressão recebe d (os módulos) e devolve verdadeiro ou falso
vale() { MV_SERVIDOR=$P python3 - "$1" <<'PY'
import os, sys; sys.path.insert(0, os.path.join(os.getcwd(), 'ferramentas/roteiros')); import financas_cena as c
d = lambda m: c.itens(m); aj = c.aj; sys.exit(0 if eval(sys.argv[1]) else 1)
PY
}
sessao_guardada() { grep -rqs '^t=' "$G"; }
arrastar() { "$X/bin/xdotool" mousemove "$1" "$2" mousedown 1; for i in $(seq 12); do "$X/bin/xdotool" mousemove $(($1 + ($3 * i / 12))) $(($2 + ($4 * i / 12))); sleep .03; [ -n "${5:-}" ] && [ "$i" = 11 ] && foto "$5"; done; "$X/bin/xdotool" mouseup 1; sleep .8; }
cd "$AQUI"; MV_SERVIDOR=$P python3 -c "import sys; sys.path.insert(0, 'ferramentas/roteiros'); import financas_cena as c; c.semeia()" || { echo 'sem dados: nada foi testado'; exit 3; }
abrir; clicar $((L / 2)) $((A / 2 + 110)) 1 5; ate 10 sessao_guardada; ok "entra" $?; sleep 2; tecla ctrl+k; escrever "financas"; tecla Return; sleep 3; foto "$F/01-inicio.png"
py=$(python3 - "$F/01-inicio.png" <<'PY'
# a linha do teto é o traço escuro mais largo que atravessa a coluna: acha a altura da pílula sem depender dos números
import sys; from PIL import Image
i = Image.open(sys.argv[1]).convert('L'); print(next((y for y in range(250, i.height - 200) if all(i.getpixel((x, y)) < 60 for x in range(425, 506, 5))), 0))
PY
); ok "a coluna e a linha do teto estão na tela (y $py)" $([ "$py" -gt 0 ]; echo $?)
arrastar 374 "$py" 0 50 "$F/02-arrastando.png"; ate 6 vale "aj('teto') and aj('teto') < 3000 and aj('teto') % 50 == 0"; ok "arrastar o teto com o mouse grava" $?; foto "$F/03-teto.png"
tecla bracketleft; foto "$F/04-mes.png"; tecla bracketright; tecla slash; escrever "18,90 na padaria no vr"; foto "$F/05-previa.png"; tecla Return; ate 6 vale "any(v.get('valor') == 18.9 and v['desc'] == 'Padaria' for v in d('vr'))"; ok "a tecla / leva à caixa sem escrever a barra, e o gasto vai para o VR" $?; foto "$F/06-registrado.png"
tecla ctrl+z; ate 6 vale "not any(v.get('valor') == 18.9 for v in d('vr'))"; ok "Ctrl Z desfaz" $?
fechar; abrir; sleep 3; foto "$F/07-reaberto.png"; vale "aj('teto') < 3000"; ok "reaberto, o teto continua gravado" $?
echo "$certos passaram, $falhas falharam"; [ "$falhas" = 0 ] || resultado=1
