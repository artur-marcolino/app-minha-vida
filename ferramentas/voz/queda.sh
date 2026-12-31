# Lido por roteiros/voz.pc.sh com MV_QUEDA=1. Três trocas numa conversa só: com a voz da Rami, com o serviço derrubado no meio da resposta, e com ele de volta. Para de verdade o serviço do notebook por uns 30 s e o religa no fim.
servico() { systemctl --user "$1" minha-vida-voz.socket minha-vida-voz.service 2>/dev/null; }
bloco_da_queda() { ja=0; curl -s -XPOST $B/teste/zerar >/dev/null; abrir; clicar 683 409 1 5; sleep 2; gravar "$F/queda.wav"; clicar 1105 444 1 1; ate 10 microfone; ok "um clique abre ouvindo" $?
  trocas 1 1; ok "1. fala com a voz da Rami" $?
  curl -s -G -XPOST "$B/teste/resposta" --data-urlencode "texto=Você tem três tarefas hoje, e a primeira delas é comprida de propósito, para dar tempo de cair. A segunda é buscar o remédio na farmácia da esquina, antes das seis da tarde. A terceira é ligar para o dentista e remarcar a consulta da semana que vem. E a última é descansar um pouco, porque hoje é feriado para quase todo mundo." -X POST >/dev/null; ate 40 microfone; sleep 1.2
  pw-cat -p --target voz_mic_entrada "$F/falas/01.wav" >/dev/null 2>&1; ate 20 recebeu 2; ate 20 mudo; sleep 1.5; servico stop; echo "      serviço derrubado com ela falando"; ja=2; ate 60 microfone; ok "2. o serviço caiu no meio: a voz do aparelho termina, e a vez volta" $?
  trocas 1 5; ok "3. ainda sem o serviço: a conversa segue na voz do aparelho" $?
  servico start; systemctl --user start minha-vida-voz.socket; sleep 16; trocas 1 7; trocas 1 9; ok "4. serviço de volta: segue" $?; foto "$F/queda.png" >/dev/null; sleep 1; parar_gravar; fechar
  "$PY" "$AQUI/ferramentas/voz/medir.py" ler "$F/queda.wav" queda; }
bloco_da_queda
