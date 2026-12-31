# Colar imagem na conversa, no programa do computador: o que cada programa deixa na área de transferência, na caixa vazia, com texto escrito e em conversa nova.
#   ferramentas/tela-pc.sh ferramentas/roteiros/colar.pc.sh        MV_BIN=~/.local/opt/minha-vida/bin/minha-vida para ver o que está instalado
# TAM=1366x860
F="${MV_FOTOS:-$HOME/Android/filas/fotos}/colar-pc"; mkdir -p "$F"; B=http://127.0.0.1:$P; certos=0; falhas=0; G="$MV_PASTA/.local/share"; I="$T/copiar"; mkdir -p "$I"; R="$AQUI/ferramentas/roteiros"
ok() { if [ "$2" = 0 ]; then certos=$((certos + 1)); echo "ok    $1"; else falhas=$((falhas + 1)); echo "FALHA $1"; foto "$F/falha-$falhas.png" >/dev/null; fi; }
ate() { local s=$1; shift; for _ in $(seq $((s * 4))); do "$@" >/dev/null 2>&1 && return 0; sleep .25; done; return 1; }
sessao_guardada() { grep -rqs '^t=' "$G"; }
/usr/bin/python3 -I - "$I" <<'PY'
import sys, zlib, struct, random
def png(f, l, a, ruido=False):
    r = random.Random(1); linha = lambda y: b'\0' + (r.randbytes(l * 3) if ruido else bytes((200, 30, 90) if (x // 20 + y // 20) % 2 else (30, 40, 120) for x in range(l) for _ in [0]) if False else b''.join(bytes((200, 30, 90) if (x // 20 + y // 20) % 2 else (30, 40, 120)) for x in range(l)))
    k = lambda t, d: struct.pack('>I', len(d)) + t + d + struct.pack('>I', zlib.crc32(t + d)); open(f, 'wb').write(b'\x89PNG\r\n\x1a\n' + k(b'IHDR', struct.pack('>IIBBBBB', l, a, 8, 2, 0, 0, 0)) + k(b'IDAT', zlib.compress(b''.join(linha(y) for y in range(a)), 1)) + k(b'IEND', b''))
png(sys.argv[1] + '/foto.png', 400, 260); png(sys.argv[1] + '/grande.png', 3440, 1440, True)
PY
"$(ls -d "$HOME"/.hermes/tools/ffmpeg-*/bin | tail -1)/ffmpeg" -loglevel error -y -i "$I/foto.png" "$I/outra.jpg"
copia() { [ -z "${quem:-}" ] || kill $quem 2>/dev/null; GDK_BACKEND=x11 GSK_RENDERER=cairo gjs -m "$R/copiado.js" "$1" "$I" >"$T/copia.log" 2>&1 & quem=$!; ate 10 grep -q "^posto $1" "$T/copia.log" || { echo "não consegui copiar $1: $(tail -2 "$T/copia.log")"; exit 3; }; sleep .3; }
# as conversas do servidor, da mais nova: quantas mensagens, o texto da última e os arquivos que foram com ela
ultima() { curl -s -H "cookie: $CK" "$B/teste/hermes" -XPOST -H "origin: $B" | /usr/bin/python3 -I -c "import json,sys; l=json.load(sys.stdin); print(len(l), json.dumps(l[-1]['input'] if l else '', ensure_ascii=False))"; }
nova() { tecla ctrl+n; sleep .6; }
manda() { local n; n=$(ultima | cut -d' ' -f1); tecla Return; ate 15 eval "[ \"\$(ultima | cut -d' ' -f1)\" -gt $n ]"; }
anexos() { ultima | grep -o 'arquivo:arq_' | wc -l; }
caso() { # caso, anexos esperados, texto esperado, nome
  nova; [ -z "${escrito:-}" ] || escrever "$escrito"; copia "$1"; tecla ctrl+v; sleep "${5:-1.2}"; foto "$F/$1${escrito:+-com-texto}.png" >/dev/null; manda; local u n; u=$(ultima); n=$(anexos); [ "$n" = "$2" ] && { [ -z "$3" ] || grep -qF "$3" <<<"$u"; } && { [ -n "$3" ] || ! grep -q "exemplo.com\|/foto.png" <<<"$u"; }; ok "$4 ($n anexo(s))" $?; curl -s -XPOST -H "cookie: $CK" -H "origin: $B" "$B/teste/sossego" >/dev/null; }

# com o notebook cheio, a janela aparece depois do prazo do abrir: espera por ela, e tenta de novo até entrar
entrar_() { local n; for n in 1 2 3 4 5 6; do W=$("$X/bin/xdotool" search --name "^Minha Vida$" 2>/dev/null | tail -1); [ -n "$W" ] && "$X/bin/xdotool" windowmove "$W" 0 0 windowsize "$W" ${TAM/x/ } windowfocus "$W" 2>/dev/null; sleep 2; clicar $((${TAM%x*} / 2)) $((${TAM#*x} / 2 + 110)) 1 2; ate 8 sessao_guardada && { sleep 2; return 0; }; done; return 1; }
curl -s -XPOST "$B/teste/zerar" >/dev/null; CK=$(sessao); abrir; entrar_; ok "entra" $?; sleep 2
caso print 1 '' 'print da tela, na caixa vazia de uma conversa nova'
escrito='olha isto'; caso print 1 'lha isto' 'print da tela, com texto já escrito: o texto fica'; escrito=
caso chrome 1 '' 'imagem copiada no Chrome'
caso firefox 1 '' 'imagem copiada no Firefox, que manda o endereço junto'
caso arquivos 2 '' 'dois arquivos de imagem copiados no gerenciador'
caso misto 1 'Olha este grafico' 'texto com imagem: vão os dois'
caso planilha 0 'Luz' 'pedaço de planilha: continua texto'
caso texto 0 'so texto' 'texto continua texto'
caso grande 1 '' 'print de monitor ultrawide' 4
# o Colar do botão direito e o do menu de anexar
nova; copia print; foto "$F/antes-direito.png" >/dev/null; clicar 760 390 3; foto "$F/direito.png" >/dev/null; X_COLAR=$(( ${COLAR_X:-800} )); tecla Escape
nova; copia firefox; "$X/bin/xdotool" key --clearmodifiers shift+Insert; sleep 1.2; manda; n=$(anexos); [ "$n" = 1 ]; ok "Shift+Insert com imagem ($n)" $?
nova; copia estragada; tecla ctrl+v; sleep .8; foto "$F/estragada.png" >/dev/null
kill $quem 2>/dev/null; echo "FIM colar-pc: $certos ok, $falhas falhas"; [ "$falhas" = 0 ] && [ "$certos" -gt 0 ]; resultado=$?
