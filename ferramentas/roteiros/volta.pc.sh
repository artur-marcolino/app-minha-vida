# A volta no Linux: o programa de antes (a cópia guardada, que sai se o novo precisar ser desfeito) e o novo abrem na mesma pasta de dados, ida e volta, sem perder conta nem o que falta enviar.
#   ferramentas/tela-pc.sh ferramentas/roteiros/volta.pc.sh        VELHO=<pasta> e NOVO=<pasta> trocam os programas
# Só usa o PROGRAMA instalado: a pasta de dados é a do ensaio (MV_PASTA), nunca a dele.
unset MV_NOVO MV_TROCA; VELHO=${VELHO:-$HOME/.local/opt/minha-vida-antes}; NOVO=${NOVO:-$AQUI/android/desktop/build/compose/binaries/main/app/minha-vida}; F="${MV_FOTOS:-$HOME/Android/filas/fotos}/volta-pc"; mkdir -p "$F"; B=http://127.0.0.1:$P; certos=0; falhas=0; CK=$(sessao); G="$MV_PASTA/.local/share"
ok() { if [ "$2" = 0 ]; then certos=$((certos + 1)); echo "ok    $1"; else falhas=$((falhas + 1)); echo "FALHA $1"; foto "$F/falha-$falhas.png" >/dev/null; fi; }
ate() { local s=$1; shift; for _ in $(seq "$s"); do "$@" >/dev/null 2>&1 && return 0; sleep 1; done; return 1; }
quantas() { [ "$(docs | grep -o "\"$1\"" | wc -l)" = "$2" ]; }
saiu() { ! grep -qs '^State:.[^Z]' /proc/$app/status; }
chave() { grep '^t=' "$G/sessao.properties" | sha256sum | cut -c1-16; }
fila() { curl -s -XPOST "$B/teste/cair?ms=$1" >/dev/null; }
qual() { grep -o 'mv.versao=.*' "$MV_BIN_PASTA/lib/app/minha-vida.cfg" | cut -d= -f2; }
usa() { MV_BIN_PASTA=$1; export MV_BIN="$1/bin/minha-vida"; }
usa "$VELHO"; de=$(qual); abrir; clicar 681 709 1 5; ate 10 grep -q '^t=' "$G/sessao.properties"; ok "o $de entra e guarda a sessão" $?; k=$(chave)
tecla ctrl+4; clicar 444 142; escrever "Subiu antes"; tecla Return; ate 15 quantas "Subiu antes" 1; ok "uma tarefa chega ao servidor" $?
fila 900000; clicar 444 142; escrever "Presa na troca"; tecla Return; sleep 2; foto "$F/01-antes.png" >/dev/null; fecharX; ate 12 saiu; ok "fecha com uma tarefa por enviar" $?
usa "$NOVO"; abrir; clicar 160 560; foto "$F/02-novo-sem-rede.png" >/dev/null; [ "$(chave)" = "$k" ]; ok "o $(qual) abre com a mesma sessão, sem rede" $?; for i in 2 3 4 6; do tecla "ctrl+$i"; sleep 1; foto "$F/03-novo-$i.png" >/dev/null; done
fila 0; ate 60 quantas "Presa na troca" 1; ok "a tarefa presa sobe pelo app novo, uma vez" $?; tecla ctrl+comma; sleep 1.5; foto "$F/04-ajustes.png" >/dev/null
tecla ctrl+4; tecla n; sleep .8; escrever "Nota do app novo"; tecla Return; escrever "escrita depois da troca"; ate 15 quantas "Nota do app novo" 1; ok "e o app novo grava" $?; fecharX; ate 12 saiu
usa "$VELHO"; abrir; [ "$(chave)" = "$k" ]; ok "a volta: o $de abre com a mesma sessão" $?; clicar 45 58; tecla ctrl+4; sleep 1; foto "$F/05-volta.png" >/dev/null; clicar 444 142; escrever "Depois da volta"; tecla Return; ate 15 quantas "Depois da volta" 1; ok "e grava normalmente" $?; quantas "Presa na troca" 1; ok "sem repetir a que estava presa" $?; fechar
q=$(grep -v Gjs "$T/app.log" | grep -cE "Exception|^E/"); [ "$q" = 0 ]; ok "sem erros no registro" $?
echo "FIM volta-pc: $certos ok, $falhas falhas"; [ "$falhas" = 0 ] && [ "$certos" -gt 0 ]; resultado=$?
