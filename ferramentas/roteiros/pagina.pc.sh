# Página HTML da conversa, no programa do computador: abre dentro da janela, funciona, e não sai dela. Cada foto se confere olhando; o que se mede aqui é o que saiu (ouvinte), o que abriu fora (xdg-open de mentira) e o que ficou para trás.
#   ferramentas/tela-pc.sh ferramentas/roteiros/pagina.pc.sh        MV_MESA=outro protótipo
# TAM=1600x900
F="${MV_FOTOS:-$HOME/Android/filas/fotos}/pagina-pc"; mkdir -p "$F"; B=http://127.0.0.1:$P; certos=0; falhas=0; G="$MV_PASTA/.local/share"; D="$AQUI/ferramentas/ataque"; MESA="${MV_MESA:-$HOME/Documentos/plantao/proximo-passo/a-mesa.html}"; PO=18780
ok() { if [ "$2" = 0 ]; then certos=$((certos + 1)); echo "ok    $1"; else falhas=$((falhas + 1)); echo "FALHA $1"; foto "$F/falha-$falhas.png" >/dev/null; fi; }
ate() { local s=$1; shift; for _ in $(seq $((s * 4))); do "$@" >/dev/null 2>&1 && return 0; sleep .25; done; return 1; }
mkdir -p "$T/bin" "$T/pg"; printf '#!/bin/sh\necho "$1" >>"%s"\n' "$T/fora.txt" >"$T/bin/xdg-open"; chmod +x "$T/bin/xdg-open"; export PATH="$T/bin:$PATH"; : >"$T/fora.txt"
sed "s/__ALVO__/127.0.0.1:$PO/g; s/__STUN__/127.0.0.1:$PO/g; s/__NOME__/ataque.minha-vida-prova.example/g; s/__PACOTE__/app.minhavida/g" "$D/ataque.html" >"$T/pg/ataque.html"; cp "$D/rede.html" "$D/trava.html" "$T/pg"; cp "$MESA" "$T/pg/a-mesa.html"
/usr/bin/python3 -I "$D/ouvinte.py" $PO "$T/chegou.txt" >/dev/null 2>&1 & ouv=$!
# com o notebook cheio, a janela aparece depois do prazo do abrir: espera por ela, e tenta de novo até entrar
entrar_() { local n; for n in 1 2 3 4 5 6; do W=$("$X/bin/xdotool" search --name "^Minha Vida$" 2>/dev/null | tail -1); [ -n "$W" ] && "$X/bin/xdotool" windowmove "$W" 0 0 windowsize "$W" ${TAM/x/ } windowfocus "$W" 2>/dev/null; sleep 2; clicar $((${TAM%x*} / 2)) $((${TAM#*x} / 2 + 110)) 1 2; ate 8 grep -rqs '^t=' "$G" && { sleep 2; return 0; }; done; return 1; }
curl -s -XPOST "$B/teste/zerar" >/dev/null; CK=$(sessao)
J() { curl -s -H "cookie: $CK" -H "origin: $B" -H 'content-type: application/json' "$@"; }
C=$(J -XPOST "$B/api/hermes/conversas" -d '{"titulo":"Paginas"}' | sed 's/.*"id":"\([^"]*\)".*/\1/'); ids=
for n in a-mesa rede trava ataque; do id=$(curl -s -H "cookie: $CK" -H "origin: $B" -H 'content-type: text/html' -H "x-nome: $n.html" --data-binary "@$T/pg/$n.html" "$B/api/hermes/conversas/$C/arquivos" | sed 's/.*"id":"\(arq_[^"]*\)".*/\1/'); ids="$ids,\"$id\""; done
J -XPOST "$B/api/hermes/conversas/$C/enviar" -d "{\"texto\":\"quatro paginas\",\"anexos\":[${ids#,}]}" >/dev/null; J -XPOST "$B/teste/sossego" >/dev/null
ajudante() { pgrep -f "gjs -m /pagina.js" >/dev/null; }; sem_ajudante() { ! ajudante; }
abrir; entrar_; ok "entra" $?; sleep 2; foto "$F/inicio.png" >/dev/null
# onde cada coisa fica, com 1600 de largura
CONVERSA="100 500"; CARTAO_MESA="940 112"; CARTAO_REDE="940 189"; CARTAO_TRAVA="940 262"; CARTAO_ATAQUE="940 339"; VOLTAR="62 28"; INTERNET="900 28"; CODIGO="1205 28"; NAVEGADOR="1380 28"; ELO="235 102"; TELEFONE="357 102"; CAMPO="90 284"
clicar $CONVERSA 1 3; "$X/bin/xdotool" mousemove 940 300 click --repeat 25 --delay 30 4; sleep 1.2; foto "$F/conversa.png" >/dev/null
abre_() { clicar $1 1 .5; ate 12 ajudante; }; fecha_() { clicar $VOLTAR 1 1; ate 8 sem_ajudante; }
abre_ "$CARTAO_MESA"; ok "o protótipo abre dentro da janela" $?; sleep 7; foto "$F/mesa.png" >/dev/null; antes=$(ls "$MV_PASTA" | wc -l); clicar 800 500 1 1; foto "$F/mesa-tocada.png" >/dev/null
clicar $CODIGO 1 2; foto "$F/codigo.png" >/dev/null; ate 5 sem_ajudante; ok "ver código desliga a página" $?; clicar $CODIGO 1 6; foto "$F/de-volta.png" >/dev/null; ajudante; ok "e ver a página a traz de volta" $?
clicar $NAVEGADOR 1 1.5; grep -q '^file:.*a-mesa' "$T/fora.txt"; ok "abrir no navegador" $?; fecha_; ok "voltar fecha, e o programa dela acaba" $?; foto "$F/fechada.png" >/dev/null
: >"$T/fora.txt"; : >"$T/chegou.txt"; abre_ "$CARTAO_ATAQUE"; sleep 16; foto "$F/ataque.png" >/dev/null; [ ! -s "$T/chegou.txt" ]; ok "o ataque não manda nada para fora ($(tr '\n' ' ' <"$T/chegou.txt"))" $?; [ ! -s "$T/fora.txt" ]; ok "nem abre nada sozinho" $?
clicar $TELEFONE 1 1.5; [ ! -s "$T/fora.txt" ]; ok "tocar num telefone não abre nada" $?; clicar $ELO 1 1.5; [ "$(cat "$T/fora.txt")" = "https://exemplo.com/pagina?x=1" ]; ok "o link vai para o navegador" $?
clicar $CAMPO 1 .5; escrever abc; foto "$F/campo.png" >/dev/null; tecla alt+Left; ate 8 sem_ajudante; ok "Alt e seta voltam, com o cursor dentro dela" $?
abre_ "$CARTAO_REDE"; sleep 6; foto "$F/rede-desligada.png" >/dev/null; clicar $INTERNET 1 8; foto "$F/rede-permitida.png" >/dev/null; fecha_
abre_ "$CARTAO_TRAVA"; sleep 5; fecha_; ok "página travada não segura o programa" $?; foto "$F/depois.png" >/dev/null
# o teclado volta para o app: o que ele escreve depois de fechar uma página em que clicou tem de chegar ao servidor
chegou_la() { J -XPOST "$B/teste/hermes" | grep -q "$1"; }
clicar 900 803 1 .5; escrever "ainda escrevo"; foto "$F/escrevi.png" >/dev/null; tecla Return; ate 10 chegou_la "inda escrevo"; ok "depois de fechar, a caixa escreve" $?
ls -d /tmp/minha-vida-pagina-* "$T"/../minha-vida-pagina-* 2>/dev/null | grep -q .; [ $? != 0 ]; ok "nada ficou para trás no disco" $?
kill $ouv 2>/dev/null; echo "FIM pagina-pc: $certos ok, $falhas falhas"; [ "$falhas" = 0 ] && [ "$certos" -gt 8 ]; resultado=$?
