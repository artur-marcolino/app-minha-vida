# O caminho do dono no Linux: o programa instalado (VELHO, padrão ~/.local/opt/minha-vida), com conta e uma nota por enviar, dá lugar ao desta pasta (NOVO) sobre os mesmos dados; a recarga do VR que caiu hoje, ou ontem, é marcada; e a volta ao de antes abre igual.
#   ferramentas/tela-pc.sh ferramentas/roteiros/publicado.pc.sh        O mesmo percurso no Windows: publicado.ps1 e vr.ps1
# TAM=1366x820
# Só usa o PROGRAMA instalado: a pasta de dados é a do ensaio (MV_PASTA), nunca a dele.
unset MV_NOVO MV_TROCA; VELHO=${VELHO:-$HOME/.local/opt/minha-vida}; NOVO=${NOVO:-$AQUI/android/desktop/build/compose/binaries/main/app/minha-vida}; F="${MV_FOTOS:-$HOME/Android/filas/fotos}/publicado-pc"; mkdir -p "$F"; B=http://127.0.0.1:$P; certos=0; falhas=0; QUE=; CK=$(sessao); G="$MV_PASTA/.local/share"
ok() { if [ "$2" = 0 ]; then certos=$((certos + 1)); echo "ok    $1"; else falhas=$((falhas + 1)); echo "FALHA $1"; foto "$F/falha-$falhas.png" >/dev/null; fi; }
ate() { local s=$1; shift; for _ in $(seq "$s"); do "$@" >/dev/null 2>&1 && return 0; sleep 1; done; return 1; }
quantas() { [ "$(docs | grep -o "\"$1\"" | wc -l)" = "$2" ]; }
saiu() { ! grep -qs '^State:.[^Z]' /proc/$app/status; }
chave() { grep '^t=' "$G/sessao.properties" | sha256sum | cut -c1-16; }
rede() { curl -s -XPOST "$B/teste/cair?ms=$1" >/dev/null; }
qual() { sed -n 's/.*mv.versao=//p' "$PROGRAMA/lib/app/minha-vida.cfg"; }
usa() { PROGRAMA=$1; export MV_BIN="$1/bin/minha-vida"; }
reabrir() { abrir; clicar 160 640; tecla Escape; } # na tela virtual não há quem dê o foco à janela: sem um clique, o programa não ouve o teclado. O Esc fecha a lista de conversas, que o clique abre
cena() { node "$AQUI/ferramentas/roteiros/novo-cena.mjs" "$B" "$@" >/dev/null || { echo 'sem dados: nada foi testado'; exit 3; }; tecla ctrl+r; sleep 4; }
nota() { tecla ctrl+4; sleep 1; tecla ctrl+n; sleep 1; escrever "$1"; tecla Return; escrever "escrita na prova"; sleep 1.5; tecla Escape; }
marca() { tecla ctrl+2; sleep 3; clicar 780 768; escrever "$1 amanha 15h"; sleep 1; tecla Return; sleep 2; foto "$F/agenda-$1.png" >/dev/null; tecla Escape; }
google() { [ "$(curl -s -XPOST "$B/teste/google" | python3 -I -c "import json, sys; print(sum((e.get('summary') or '').lower() == '$1' for e in json.load(sys.stdin)['eventos']))")" = "$2" ]; }
fila() { grep -rqsi "$1" "$G/agenda/agenda-fila.json"; }
fala() { tecla ctrl+1; sleep 1; tecla ctrl+n; sleep 1; escrever "$1"; tecla Return; sleep 14; foto "$F/chat-${1// /-}.png" >/dev/null; } # sem rede, a de antes e a nova guardam a mensagem no computador, em lugares diferentes
falou() { [ "$(curl -s -XPOST "$B/teste/hermes" | python3 -I -c "import json, sys; print(sum('$1' in str(x['input']) for x in json.load(sys.stdin)))")" = "$2" ]; }
falapresa() { grep -qs "$1" "$G/prefs.properties"; }
dia() { TZ=America/Sao_Paulo date -d "$1 days" +%F; }
caiu() { [ "$(docs | python3 -I -c "import json, sys; print(','.join((next((i for i in json.load(sys.stdin)['docs']['vr']['items'] if i['id'] == 'ajustes'), {}).get('datas') or {'': 'nenhum'}).values()))")" = "$1" ]; }
marcar() { # quantos toques em "Um dia antes", foto. O fim da página deixa a linha da próxima recarga sempre no mesmo lugar
  tecla ctrl+3; sleep 1.5; clicar 517 33; sleep 1; "$X/bin/xdotool" mousemove 683 500; for _ in $(seq 40); do "$X/bin/xdotool" click 5; sleep .04; done; sleep 1; clicar 820 560; sleep 1
  clicar 533 483; for _ in $(seq 2 "$1"); do clicar 533 460; done; foto "$F/$2.png" >/dev/null; clicar 683 "$([ "$QUE" = parado ] && echo 557 || echo 534)"; sleep 1.5; } # com o dia mudado a folha ganha "Voltar ao dia da regra" e sobe 23 pontos
usa "$VELHO"; de=$(qual); [ "$(printf '%s\n' 2.5.4 "$de" | sort -V | head -1)" = 2.5.4 ] && SABE=1 || SABE=; abrir; clicar 683 409 1 5; ate 10 grep -q '^t=' "$G/sessao.properties"; ok "o $de entra e guarda a sessão" $?; k=$(chave); curl -s -XPOST "$B/teste/agenda?v=1" >/dev/null; cena teto=4100 vespera
nota "Criada na publicada"; ate 15 quantas "Criada na publicada" 1; ok "uma nota chega ao servidor" $?
if [ "$de" = 2.0.0 ]; then QUE=parado marcar 1 01-antes-do-conserto; sleep 3; caiu nenhum; ok "o defeito existe na 2.0.0: caiu hoje não grava" $?; tecla Escape; fi
tecla ctrl+2; ate 20 grep -qs teste@local "$G/agenda/agenda-google.json"; ok "a Agenda abre com o Google" $? # aberta uma vez com rede, como a dele
rede 900000; nota "Presa na atualizacao"; marca zebra; fila zebra && google zebra 0; ok "o compromisso sem rede fica na fila" $?; fala "mensagem kiwi"; falapresa "mensagem kiwi" && falou "mensagem kiwi" 0; ok "a mensagem do chat sem rede fica no computador" $?; fecharX; ate 12 saiu; ok "fecha com uma nota por enviar" $?
usa "$NOVO"; para=$(qual); reabrir; [ "$(chave)" = "$k" ]; ok "o $para abre na mesma conta, sem rede" $?; tecla ctrl+4; sleep 1; foto "$F/02-sem-rede.png" >/dev/null
fila zebra && google zebra 0; ok "o compromisso atravessou a troca, ainda por enviar" $?
falapresa "mensagem kiwi" && falou "mensagem kiwi" 0; ok "a mensagem do chat também" $?; tecla ctrl+1; sleep 1; tecla ctrl+n; sleep 2; foto "$F/02-mensagem-presa.png" >/dev/null
# da 2.5.4 em diante a presa há menos de 30 min vai sozinha (docs/nativo/ENVIO.md, 6); a guardada por versão mais velha espera o clique
rede 0; if [ -n "$SABE" ]; then ate 60 falou "mensagem kiwi" 1; ok "com a rede de volta, a mensagem vai sozinha" $?; else sleep 6; falou "mensagem kiwi" 0; ok "com a rede de volta, a mensagem antiga espera o clique dele" $?; clicar 1078 188; ate 40 falou "mensagem kiwi" 1; ok "no clique ela chega" $?; fi; sleep 8; falou "mensagem kiwi" 1; ok "uma vez só" $?; foto "$F/02-mensagem-foi.png" >/dev/null
 tecla ctrl+2; ate 60 google zebra 1; sleep 3; google zebra 1; ok "e chega ao Google, uma vez" $?; ate 60 quantas "Presa na atualizacao" 1; ok "a nota presa sobe, uma vez" $?; quantas "Criada na publicada" 1; ok "e a de antes continua lá" $?; docs | grep -q '"teto":4100'; ok "o teto da conta ficou" $?; tecla ctrl+comma; sleep 2; foto "$F/03-ajustes.png" >/dev/null
caiu nenhum; ok "nenhum dia do VR corrigido ainda" $?; marcar 1 04-caiu-hoje; ate 15 caiu "$(dia 0)"; ok "VR: caiu hoje grava" $?; foto "$F/05-ciclo-novo.png" >/dev/null; tecla ctrl+z; ate 15 caiu nenhum; ok "Ctrl Z desfaz" $?; marcar 2 06-caiu-ontem; ate 15 caiu "$(dia -1)"; ok "VR: caiu ontem grava" $?; rede 900000; fala "mensagem manga"; falapresa "mensagem manga" && falou "mensagem manga" 0; ok "a nova também guarda a mensagem sem rede" $?; fecharX; ate 12 saiu; rede 0
usa "$VELHO"; reabrir; [ "$(chave)" = "$k" ]; ok "a volta: o $de abre na mesma conta" $?; nota "Depois da volta"; ate 15 quantas "Depois da volta" 1; ok "e grava normalmente" $?; caiu "$(dia -1)"; ok "sem perder o dia do VR marcado" $?; tecla ctrl+3; sleep 2; foto "$F/07-volta.png" >/dev/null; if [ -n "$SABE" ]; then ate 60 falou "mensagem manga" 1; sleep 6; falou "mensagem manga" 1; ok "a mensagem presa na nova sai pela de antes, uma vez só" $?; else falapresa "mensagem manga" && falou "mensagem manga" 0; ok "a mensagem que a versão de antes não conhece continua no disco, e não foi sozinha" $?; fi; fechar
q=$(grep -v Gjs "$T/app.log" | grep -cE "Exception|^E/"); [ "$q" = 0 ]; ok "sem erros no registro" $?
echo "FIM publicado-pc: $certos ok, $falhas falhas"; [ "$falhas" = 0 ] && [ "$certos" -gt 0 ]; resultado=$?
