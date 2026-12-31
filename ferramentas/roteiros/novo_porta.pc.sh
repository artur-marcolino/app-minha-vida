# A caixa única no programa do computador, com mouse e teclado, cada passo conferido no servidor de teste:
#   ferramentas/tela-pc.sh ferramentas/roteiros/novo_porta.pc.sh [LARGURAxALTURA]
F="${MV_FOTOS:-$HOME/Android/filas/fotos}/novo-porta-pc-$TAM"; mkdir -p "$F"; B=http://127.0.0.1:$P; certos=0; falhas=0; L=${TAM%x*}; A=${TAM#*x}; G="$MV_PASTA/.local/share"
ok() { if [ "$2" = 0 ]; then certos=$((certos + 1)); echo "ok    $1"; else falhas=$((falhas + 1)); echo "FALHA $1"; foto "$F/falha-$falhas.png" >/dev/null; fi; }
ate() { local s=$1; shift; for _ in $(seq $((s * 4))); do "$@" >/dev/null 2>&1 && return 0; sleep .25; done; return 1; }
sessao_guardada() { grep -rqs '^t=' "$G"; }
CK=$(curl -s -o /dev/null -D - $B/auth/dev | tr -d '\r' | sed -n 's/^[Ss]et-[Cc]ookie: \(mv_s=[^;]*\).*/\1/p')
api() { curl -s -X "$1" -H "cookie: $CK" -H "origin: $B" -H 'content-type: application/json' "$B/api/hermes$2" ${3:+-d "$3"}; }
teste() { curl -s -XPOST "$B/teste/$1"; }
campo() { python3 -I -c 'import json,sys; print(json.load(sys.stdin)[sys.argv[1]])' "$1"; }
sossego() { ate 25 sh -c "curl -s -XPOST $B/teste/sossego | grep -q '\"livre\":true'"; }
assunto() { local id; id=$(api POST /conversas "{\"titulo\":\"$1\"}" | campo id); api PATCH "/conversas/$id" "{\"titulo\":\"$1\"}" >/dev/null; api POST "/conversas/$id/enviar" "{\"texto\":\"$2\"}" >/dev/null; sossego; echo "$id"; }
foi() { teste hermes | python3 -I -c 'import json,sys; l=[r["sessao"] for r in json.load(sys.stdin) if r["input"].startswith(sys.argv[1])]; sys.exit(0 if l and l[-1] == sys.argv[2] else 1)' "$1" "$2"; }
fala() { teste porta | python3 -I -c 'import json,sys; l=[f for f in json.load(sys.stdin)["falas"] if f["texto"].startswith(sys.argv[1])]; sys.exit(0 if l and l[-1][sys.argv[2]] == sys.argv[3] else 1)' "$1" "$2" "$3"; }
quantas() { teste hermes | python3 -I -c 'import json,sys; print(len(json.load(sys.stdin)))'; }
# a linha da caixa fica no pé da coluna; a janela de escolher, no meio da tela (medido nas fotos)
na_linha() { clicar $((L - 235)) $((A - 153)) 1 1.2; }
opcao() { clicar $((L / 2)) $((A / 2 - 122 + $2 + 56 * ($1 - 1))) 1 1; } # a linha de número $1; $2 = quanto a janela é mais baixa, pela metade

teste 'porta?v=1' >/dev/null; HORTA=$(assunto 'Horta da varanda' 'primeira fala da horta'); JOGO=$(assunto 'Jogo do castelo' 'primeira fala do jogo')
abrir; clicar $((L / 2)) $((A / 2 + 110)) 1 5; ate 10 sessao_guardada; ok "entra e guarda a sessão" $?; sleep 3; foto "$F/01-vazio.png" >/dev/null
escrever "como anda o jogo?"; tecla Return; ate 10 foi "como anda o jogo?" "$JOGO"; ok "a caixa que abre leva a fala para o jogo" $?; sossego; sleep 2; foto "$F/02-levei.png" >/dev/null
escrever "e a horta, algo novo?"; tecla Return; ate 10 foi "e a horta" "$HORTA"; ok "a seguinte, na mesma caixa, vai para a horta" $?; sossego; sleep 2; foto "$F/03-mudou.png" >/dev/null
escrever "no jogo, crie uma tarefa: ligar para o viveiro"; tecla Return; ate 10 foi "no jogo, crie" "$JOGO"; sossego; sleep 1.5; N=$(quantas)
na_linha; foto "$F/04-folha.png" >/dev/null; opcao 1 0; ate 10 fala "no jogo, crie" conv "$HORTA"; ok "trocada para a horta" $?; sleep 2; foto "$F/05-trocada.png" >/dev/null; [ "$(quantas)" = "$N" ]; ok "e nada rodou de novo" $?
escrever "ficou caro demais"; tecla Return; ate 10 fala "ficou caro" estado duvida; ok "na dúvida, pergunta" $?; sleep 1; foto "$F/06-duvida.png" >/dev/null; [ "$(quantas)" = "$N" ]; ok "e nada começa antes da resposta" $?
tecla Escape; sleep 1; na_linha; foto "$F/06b-de-novo.png" >/dev/null; opcao 2 17; ate 10 fala "ficou caro" estado levada && { foi "ficou caro" "$JOGO" || foi "ficou caro" "$HORTA"; }; ok "a escolha dele vale" $?; [ "$(quantas)" = "$((N + 1))" ]; ok "e começa uma resposta só" $?; sossego; sleep 1.5; foto "$F/07-escolhida.png" >/dev/null
tecla ctrl+k; escrever "ajustes"; tecla Return; sleep 2; foto "$F/08-ajustes.png" >/dev/null
rm -f "$F/_agora.png"; grep -iE "exception|error" "$MV_PASTA"/*.log 2>/dev/null | head -5; echo "$certos passaram, $falhas falharam"; [ $falhas = 0 ]
