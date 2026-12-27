# O ditado no programa do Linux, com um microfone virtual (PipeWire): o microfone de verdade nunca é aberto e nada sai pela caixa de som.
#   ferramentas/tela-pc.sh ferramentas/roteiros/ditado.pc.sh
#   MV_DITADO=8798 MV_VOZ=<fala.wav> ferramentas/tela-pc.sh ferramentas/roteiros/ditado.pc.sh     com o reconhecedor de verdade e uma fala gravada; mostra o texto da caixa
F="${MV_FOTOS:-$HOME/Android/filas/fotos}/ditado-pc"; mkdir -p "$F"; B=http://127.0.0.1:$P; certos=0; falhas=0; export PIPEWIRE_NODE=mic_ditado
ok() { if [ "$2" = 0 ]; then certos=$((certos + 1)); echo "ok    $1"; else falhas=$((falhas + 1)); echo "FALHA $1"; foto "$F/falha-$falhas.png"; fi; }
ate() { local s=$1; shift; for _ in $(seq $((s * 4))); do "$@" >/dev/null 2>&1 && return 0; sleep .25; done; return 1; }
caixa() { cat "$MV_PASTA"/.local/share/*.properties 2>/dev/null | grep '^rascunho.conversa' | tail -1 | cut -d= -f2- | python3 -I -c 'import re, sys; print(re.sub(r"\\u([0-9a-fA-F]{4})|\\(.)", lambda m: chr(int(m[1], 16)) if m[1] else m[2], sys.stdin.read().strip()))'; } # o rascunho, como está guardado no disco
palavras() { [ "$(caixa | wc -w)" -ge "$1" ]; }
aberto() { pw-link -l | grep -q 'mic_ditado:capture'; }
fechado() { ! aberto; }
recebeu() { curl -s -XPOST $B/teste/hermes | python3 -I -c 'import json,sys; r = json.load(sys.stdin); sys.exit(0 if r and len(str(r[-1]["input"]).split()) >= 3 and "[[arquivo" not in str(r[-1]["input"]) else 1)'; }
MIC_X=${MIC_X:-903}; MIC_Y=${MIC_Y:-759}; ENTRAR_Y=709 # o botão do microfone, que vira "Parar" no mesmo lugar
PARA_X=$MIC_X; PARA_Y=$MIC_Y; [ -n "${MV_NOVO:-}" ] && { MIC_X=1061; MIC_Y=444; PARA_X=1097; PARA_Y=448; ENTRAR_Y=540; } # MV_NOVO=1: o app novo, no chat vazio

pw-loopback -n mic-ditado --capture-props='media.class=Audio/Sink node.name=mic_ditado_entrada' --playback-props='media.class=Audio/Source node.name=mic_ditado' >/dev/null 2>&1 & mic=$!
sleep 1; abrir; clicar 681 $ENTRAR_Y 1 5; [ -n "${MV_NOVO:-}" ] || tecla ctrl+2; sleep 2; foto "$F/01-antes.png"
clicar $MIC_X $MIC_Y 1 .3; ate 5 aberto; ok "o botão abre o microfone (o virtual)" $?
if [ -n "${MV_VOZ:-}" ]; then
  t0=$(date +%s.%N); env -u PIPEWIRE_NODE pw-cat -p --target mic_ditado_entrada "$MV_VOZ" >/dev/null 2>&1 & voz=$!
  ( while kill -0 $voz 2>/dev/null; do echo "$(echo "($(date +%s.%N) - $t0) / 1" | bc) s  $(caixa)"; sleep 1; done ) >"$F/durante.txt"; sleep .6
else ate 8 palavras 3; ok "as palavras aparecem durante a fala" $?; fi
foto "$F/02-ditando.png"; clicar $PARA_X $PARA_Y 1 .3; ate 8 fechado; ok "parar fecha o microfone" $?; sleep ${MV_VOZ:+4} 1; foto "$F/03-parou.png"
palavras 3; ok "o texto fica na caixa" $?; [ -n "${MV_VOZ:-}" ] && { echo "TEXTO: $(caixa)"; caixa >"$F/texto.txt"; }
! curl -s -XPOST $B/teste/hermes | grep -q input; ok "nada foi enviado sem o toque" $?
tecla Return; ate 8 recebeu; ok "Enter envia o texto, sem áudio anexado" $?; foto "$F/04-enviado.png"
kill $mic 2>/dev/null; fechar; q=$(grep -cE "Exception|^E/" "$T/app.log"); [ "$q" = 0 ]; ok "sem erros no registro do app" $?
echo "FIM ditado-pc: $certos ok, $falhas falhas"; [ "$falhas" = 0 ] && [ "$certos" -gt 0 ]; resultado=$?
