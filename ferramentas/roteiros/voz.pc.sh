# A conversa por voz no programa do Linux, com a voz da Rami de verdade (servidor/voz) e o reconhecedor de verdade. O som é isolado (voz/som-isolado.sh): nada é gravado do quarto nem toca nele.
#   MV_DITADO=8798 MV_VOZ=1 ferramentas/tela-pc.sh ferramentas/roteiros/voz.pc.sh      MV_QUANTAS=11 trocas; MV_QUEM="rami aparelho aparelho rami" a ordem dos blocos; "hoje" num bloco = o programa instalado neste notebook;
#   MV_QUEDA=1 prova a queda: o serviço da voz cai no meio da conversa e a voz do aparelho assume
# A voz do aparelho é a do Linux (speech-dispatcher), numa cópia só da prova. As gravações ficam em $F: esquerda, ele; direita, ela.
F="${MV_FOTOS:-$HOME/Android/filas/fotos}/voz-pc"; mkdir -p "$F"; B=http://127.0.0.1:$P; certos=0; falhas=0; PY=$HOME/Android/voz/venv/bin/python; Q=${MV_QUANTAS:-3}
ok() { if [ "$2" = 0 ]; then certos=$((certos + 1)); echo "ok    $1"; else falhas=$((falhas + 1)); echo "FALHA $1"; foto "$F/falha-$falhas.png" >/dev/null; fi; }
ate() { local s=$1; shift; for _ in $(seq $((s * 5))); do "$@" >/dev/null 2>&1 && return 0; sleep .2; done; return 1; }
recebeu() { [ "$(curl -s -XPOST $B/teste/hermes | python3 -I -c 'import json,sys; print(len(json.load(sys.stdin)))')" -ge "$1" ]; }
# o programa está com o microfone aberto? A gravação da prova também se liga a ele e não conta
microfone() { pw-link -l | awk '/^[^ ]/ { eu = ($1 ~ /^voz_mic:/) } eu && /\|->/ && !/voz_grava/ { a = 1 } END { exit !a }'; }
mudo() { ! microfone; }
"$PY" "$AQUI/ferramentas/voz/medir.py" falas "$F/falas"
source "$AQUI/ferramentas/voz/som-isolado.sh"
cp -r /etc/speech-dispatcher "$T/spd"; echo 'AudioOutputMethod "pipewire"' >> "$T/spd/speechd.conf"
export SPEECHD_ADDRESS="unix_socket:$T/fala.sock"; speech-dispatcher -s -t 0 -c unix_socket -S "$T/fala.sock" -P "$T/fala.pid" -L "$T" -C "$T/spd" >/dev/null 2>&1 & ajudas="$ajudas $!"
trap 'kill ${app:-} $ajudas ${grava:-} $sv $xv 2>/dev/null; [ -z "${MV_QUEDA:-}" ] || systemctl --user start minha-vida-voz.socket; wait 2>/dev/null' EXIT
sleep 1.5; som_isolado || { echo "o som virtual não subiu: nada foi testado"; exit 3; }
gravar() { pw-record --rate 24000 --channels 2 -P '{ node.autoconnect=false node.name=voz_grava }' "$1" >/dev/null 2>&1 & grava=$!; ate 5 sh -c 'pw-link -i | grep -q voz_grava'; pw-link voz_mic:capture_MONO voz_grava:input_FL; pw-link voz_caixa_ouvida:capture_MONO voz_grava:input_FR; }
parar_gravar() { kill -INT $grava 2>/dev/null; wait $grava 2>/dev/null; grava=; }
RESPOSTAS=("Tudo bem por aqui, inteirinha. E você, tudo certo?" "Você tem três tarefas hoje. A mais chata eu deixei por último. Quer começar pela primeira?" "Foram 412 reais e 30 centavos no mercado. É um pouco menos do que no mês passado." "Anotado. Eu te lembro do café amanhã, às oito." "A aula começa às sete da noite, na sala cinco. Dá tempo de jantar antes." "É Camberra. Quase todo mundo responde Sydney, então não fica triste." "Acho que sim. Ontem você foi dormir às duas da manhã." "Os polvos têm três corações. Um deles para de bater quando o bicho nada, por isso ele prefere andar." "Faltam quatro dias. Cai numa segunda-feira, então dá para emendar." "Branco e laranja combinam bem. Se quiser algo mais calmo, vai de cinza." "Hoje não. A chuva só chega na sexta, no fim da tarde.")
trocas() { # quantas, a partir de qual
  local i k n; for i in $(seq 0 $(($1 - 1))); do k=$(((i + ${2:-0}) % 11)); curl -s -G -XPOST "$B/teste/resposta" --data-urlencode "texto=${RESPOSTAS[$k]}" -X POST >/dev/null; ate 40 microfone || return 1; sleep 1.2
    n=$((ja + 1)); pw-cat -p --target voz_mic_entrada "$F/falas/$(printf %02d $k).wav" >/dev/null 2>&1; ate 20 recebeu $n || { echo "      a pergunta $k não chegou"; return 1; }; ja=$n; ate 20 mudo || { echo "      a resposta $k não foi falada"; return 1; }; done; ate 40 microfone; } # pensando, o microfone fica aberto; falando, fecha
bloco() { # quem, começo
  ja=0; curl -s -XPOST $B/teste/zerar >/dev/null; curl -s -XPOST "$B/teste/voz?zerar=1" >/dev/null; local p="$MV_PASTA/.local/share/prefs.properties"; [ ! -f "$p" ] || { grep -v '^voz.fala=' "$p" > "$p.n"; echo "voz.fala=$1" >> "$p.n"; mv "$p.n" "$p"; }
  if [ "$1" = hoje ]; then MV_BIN=$HOME/.local/opt/minha-vida/bin/minha-vida; else MV_BIN=${NOVO_BIN:-}; fi; [ -n "$MV_BIN" ] && export MV_BIN || unset MV_BIN
  abrir; [ -n "${entrou:-}" ] || { clicar 683 409 1 5; entrou=1; fechar; bloco "$@"; return; }; sleep 2; gravar "$F/$3.wav"; clicar 1105 444 1 1; ate 10 microfone || { clicar 1105 444 1 1; ate 15 microfone; }; ok "$3: um clique abre ouvindo" $?; pw-link -l > "$F/$3.ligacoes"; trocas "$Q" "$2"; ok "$3: $Q idas e voltas" $?; foto "$F/$3.png" >/dev/null; sleep 1; parar_gravar; fechar
  "$PY" "$AQUI/ferramentas/voz/medir.py" ler "$F/$3.wav" "$3 (carga $(cut -d' ' -f1 /proc/loadavg))" | tee -a "$F/medidas.txt"
  echo "      pedidos à voz da Rami: $(curl -s -XPOST $B/teste/voz | python3 -I -c 'import json,sys; o=json.load(sys.stdin); print(o["pedidos"], "frases,", o["acordadas"], "acordadas")')"; }
if [ -z "${MV_QUEDA:-}" ]; then n=0; for q in ${MV_QUEM:-rami aparelho}; do n=$((n + 1)); bloco $q $((n * 3)) "$n-$q${MV_NOME:+-$MV_NOME}"; done
else source "$AQUI/ferramentas/voz/queda.sh"; fi
q=$(grep -v Gjs "$T/app.log" | grep -cE "Exception|^E/"); [ "$q" = 0 ]; ok "sem erros no registro do app" $?
echo "FIM voz-pc: $certos ok, $falhas falhas"; [ "$falhas" = 0 ] && [ "$certos" -gt 0 ]; resultado=$?
