# Conversas lado a lado no programa do Linux: abrir ao lado, escrever em cada uma, puxar a divisa, fechar e reabrir com a mesma arrumação.
#   ferramentas/tela-pc.sh ferramentas/roteiros/lado.pc.sh [LARGURAxALTURA]     a janela ocupa a tela toda; o padrão é 1366x860
F="${MV_FOTOS:-$HOME/Android/filas/fotos}/lado-pc"; mkdir -p "$F"; B=http://127.0.0.1:$P; certos=0; falhas=0; L=${TAM%x*}; A=${TAM#*x}; G="$MV_PASTA/.local/share"; mkdir -p "$G"
ok() { if [ "$2" = 0 ]; then certos=$((certos + 1)); echo "ok    $1"; else falhas=$((falhas + 1)); echo "FALHA $1"; foto "$F/falha-$falhas.png"; fi; }
ate() { local s=$1; shift; for _ in $(seq $((s * 4))); do "$@" >/dev/null 2>&1 && return 0; sleep .25; done; return 1; }
prefs() { cat "$G/prefs.properties"; }
recebeu() { curl -s -XPOST $B/teste/hermes | python3 -I -c 'import json,sys; r = json.load(sys.stdin); sys.exit(0 if any(str(x["input"]).startswith(sys.argv[1]) for x in r) else 1)' "$1"; }
conversas() { prefs | grep '^pc.conversas=' | python3 -I -c 'import json,re,sys; t = re.sub(r"\\(.)", r"\1", sys.stdin.read().split("=", 1)[1]); d = json.loads(t); print(len(d["vagas"]), *(str(round(float(v["peso"]), 2)) for v in d["vagas"]))'; }
quantas() { [ "$(conversas | cut -d' ' -f1)" = "$1" ]; }
largura_mudou() { [ "$(conversas | cut -d' ' -f2)" != "$(conversas | cut -d' ' -f3)" ]; }
saiu() { ! grep -qs '^State:.[^Z]' /proc/$app/status; }
AO_LADO_X=$((L - 500)); PE=$((A - 25))
arrastar() { "$X/bin/xdotool" mousemove "$1" "$2" mousedown 1; for i in 1 2 3 4 5 6; do "$X/bin/xdotool" mousemove $(($1 + ($3 * i / 6))) "$2"; sleep .08; done; "$X/bin/xdotool" mouseup 1; sleep .8; }

printf 'pc.x=0\npc.y=0\npc.l=%s\npc.a=%s\n' "$L" "$A" >"$G/prefs.properties"
abrir; clicar $((L / 2)) $((A / 2 + 279)) 1 5; ate 10 grep -q '^t=' "$G/sessao.properties"; ok "entra" $?
curl -s -XPOST $B/teste/zerar >/dev/null; curl -s -XPOST $B/teste/agentes >/dev/null
tecla ctrl+2; sleep 3; escrever "primeira conversa"; tecla Return; ate 10 recebeu "primeira conversa"; ok "a primeira conversa envia" $?
clicar $AO_LADO_X $PE; ate 6 quantas 2; ok "Abrir ao lado põe outra na tela" $?; escrever "segunda conversa"; sleep 1; foto "$F/01-duas.png"
tecla Return; ate 10 recebeu "segunda conversa"; ok "o que foi escrito foi para a segunda" $?; sleep 6; foto "$F/02-duas-respondendo.png"
[ -n "${MV_TERCEIRA:-}" ] && { clicar $AO_LADO_X $PE; sleep 2; foto "$F/03-tres.png"; }
D=$(python3 -I -c "
n = $(conversas | cut -d' ' -f1); l = $L - 92; ag = 424 if l - 424 - 16 >= n * 456 else 0
esp = l - 16 * n - (0 if ag else 11) - ag; print(round(92 + 16 + esp / n + 8))")
arrastar "$D" $((A / 2)) 60; largura_mudou; ok "puxar a divisa muda a largura" $?; foto "$F/04-divisa.png"
antes=$(conversas); fecharX; ate 10 saiu; ok "fecha pelo X" $?
abrir; clicar 45 58; tecla ctrl+2; sleep 4; [ "$(conversas)" = "$antes" ]; ok "reabre com a mesma arrumação ($antes)" $?; foto "$F/05-reaberto.png"
escrever "depois de reabrir"; tecla Return; ate 10 recebeu "depois de reabrir"; ok "e dá para escrever na hora" $?; fechar
q=$(grep -cE "Exception|^E/" "$T/app.log"); [ "$q" = 0 ]; ok "sem erros no registro do app" $?
echo "FIM lado-pc: $certos ok, $falhas falhas"; [ "$falhas" = 0 ] && [ "$certos" -gt 0 ]; resultado=$?
