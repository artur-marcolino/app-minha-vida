# A conversa comprimida na pausa, vista no programa do computador. Cena e bancada como em novo_compressao.py; as fotos se olham, porque aqui não há leitor de tela.
#   MV_NOVO=1 MV_CONV=<id> MV_SERVIDOR=8799 [MV_BIN=~/.local/opt/minha-vida/bin/minha-vida] ferramentas/tela-pc.sh ferramentas/roteiros/novo_compressao.pc.sh
F="${MV_FOTOS:-$HOME/Android/filas/fotos}/compressao-pc"; mkdir -p "$F"; rm -f "$F"/*.png; B=http://127.0.0.1:$P; L=${TAM%x*}; A=${TAM#*x}; certos=0; falhas=0; FALSO=http://127.0.0.1:8791
ok() { if [ "$2" = 0 ]; then certos=$((certos + 1)); echo "ok    $1"; else falhas=$((falhas + 1)); echo "FALHA $1"; foto "$F/falha-$falhas.png"; fi; }
ate() { local s=$1; shift; for _ in $(seq $((s * 4))); do "$@" >/dev/null 2>&1 && return 0; sleep .25; done; return 1; }
conversa() { curl -s -H "cookie: $(curl -s -o /dev/null -D - $B/auth/dev | tr -d '\r' | sed -n 's/^[Ss]et-[Cc]ookie: \(mv_s=[^;]*\).*/\1/p')" "$B/api/hermes/conversas/$MV_CONV/mensagens"; }
diz() { conversa | grep -q "$1"; }
rodar() { for _ in $(seq "$1"); do "$X/bin/xdotool" click 4; sleep .02; done; sleep 1; }
abrir; clicar $((L / 2)) $((A / 2 + 110)) 1 5; sleep 3
achar_conversa() { tecla ctrl+k; escrever "rvores da rua"; sleep 1; tecla Return; sleep 3; }
achar_conversa; foto "$F/1-antes.png"; "$X/bin/xdotool" mousemove $((L / 2)) $((A / 2)); rodar 200; foto "$F/2-antes-comeco.png"
sleep 28; curl -s -XPOST $FALSO/zerar >/dev/null; NOTA=$(printf 'ANOTACAO-INTERNA-7731 a lista tinha 900 linhas; nada ficou por fazer. %.0s' 1 2 3 4 5)
curl -s -XPOST $FALSO/roteiro -d "{\"apoio\":\"$NOTA\",\"apoioDemora\":15000,\"passos\":[{\"texto\":\"Estou aqui. Paramos no lote 8.\"},{\"texto\":\"A da esquina e o jacaranda.\"}]}" >/dev/null
clicar $((L / 2)) $((A - 97)); escrever "voltei, onde paramos?"; tecla Return; sleep 4; foto "$F/3-durante.png"; escrever "e a da esquina?"; tecla Return; sleep 2; foto "$F/4-durante-outra.png"
ate 60 diz "Paramos no lote 8."; ok "a resposta chega depois da compressão" $?; ate 40 diz "e a da esquina?"; ok "a segunda mensagem entrou" $?; sleep 5; foto "$F/5-depois.png"
conversa | grep -qE 'ANOTACAO-INTERNA|CONTEXT COMPACTION|\(segue\)'; [ $? = 1 ]; ok "nada interno no que o servidor manda para a tela" $?
"$X/bin/xdotool" mousemove $((L / 2)) $((A / 2)); rodar 200; foto "$F/6-depois-comeco.png"
fechar; abrir; sleep 4; clicar $((L / 2)) $((A / 5)); achar_conversa; foto "$F/7-reaberto.png"
echo "$certos certos, $falhas falhas; fotos em $F"; resultado=$falhas
