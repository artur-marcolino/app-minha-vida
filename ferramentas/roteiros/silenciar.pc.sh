# Silenciar por 1 hora, em Ajustes, no computador (Linux, tela virtual): ferramentas/tela-pc.sh ferramentas/roteiros/silenciar.pc.sh
# A tela é um desenho só: a janela de avisos é comparada ponto a ponto com ela mesma antes do silêncio, e o que vale é conferido no arquivo de preferências.
F="${MV_FOTOS:-$HOME/Android/filas/fotos}/silenciar-pc"; mkdir -p "$F"; certos=0; falhas=0; PREFS="$MV_PASTA/.local/share/prefs.properties"
ok() { if [ "$2" = 0 ]; then certos=$((certos + 1)); echo "ok    $1"; else falhas=$((falhas + 1)); echo "FALHA $1"; foto "$F/falha-$falhas.png"; fi; }
ate() { local s=$1; shift; for _ in $(seq "$s"); do "$@" >/dev/null 2>&1 && return 0; sleep 1; done; return 1; }
valor() { sed -n "s/^silencio\.$1=//p" "$PREFS"; }
agora() { date +%s%3N; }
janela() { "$X/bin/xdotool" mousemove 700 700; sleep .4; "$(ls -d "$HOME"/.hermes/tools/ffmpeg-*/bin | tail -1)/ffmpeg" -loglevel error -f x11grab -draw_mouse 0 -video_size 416x120 -i :77+545,104 -frames:v 1 -f rawvideo - | md5sum; } # AVISOS.CFG, sem a barra do título
igual() { [ "$(janela)" = "$1" ]; }
diferente() { [ "$(janela)" != "$1" ]; }
ajustes() { clicar 45 58; tecla ctrl+comma; sleep 2; } # o clique dá o foco à janela recém-aberta

abrir; clicar 681 709 1 5; ajustes; livre=$(janela); foto "$F/01-antes.png"; [ -z "$(valor ate)" ]; ok "começa sem silêncio" $?
t=$(agora); clicar 650 203; ate 5 diferente "$livre"; ok "silenciar muda a janela de avisos" $?; foto "$F/02-silencio.png"; quieto=$(janela)
f=$(valor ate); [ -n "$f" ] && [ $((f - t)) -ge 3600000 ] && [ $((f - t)) -lt 3605000 ]; ok "vale por uma hora" $?
tecla Escape; fecharX; wait "$app"; abrir; ajustes; igual "$quieto"; ok "fechar e abrir mantém, com a mesma hora" $?; [ "$(valor ate)" = "$f" ]; ok "e o fim não mudou" $?; foto "$F/03-reaberto.png"
clicar 640 235; ate 5 igual "$livre"; ok "voltar a avisar tira" $?; [ "$(valor ate)" -le "$(agora)" ]; ok "e o silêncio acabou" $?; foto "$F/04-voltou.png"
fecharX; wait "$app"; abrir; ajustes; igual "$livre"; ok "e continua sem silêncio depois de reabrir" $?
# o fim, sem esperar uma hora: o mesmo silêncio, começado há 59 min e tanto
fecharX; wait "$app"; f=$(($(agora) + 30000)); sed -i "s/^silencio\.ate=.*/silencio.ate=$f/;s/^silencio\.de=.*/silencio.de=$((f - 3600000))/" "$PREFS"
abrir; ajustes; diferente "$livre"; ok "quase no fim, ainda vale" $?; ate 40 igual "$livre"; ok "acaba sozinho, com a tela aberta" $?; a=$(agora); [ "$a" -ge "$f" ] && [ $((a - f)) -lt 5000 ]; ok "na hora certa" $?; fechar
q=$(grep -cE "Exception|^E/" "$T/app.log"); [ "$q" = 0 ]; ok "sem erros no registro do app" $?
echo "FIM silenciar-pc: $certos ok, $falhas falhas"; [ "$falhas" = 0 ] && [ "$certos" -gt 0 ]; resultado=$?
