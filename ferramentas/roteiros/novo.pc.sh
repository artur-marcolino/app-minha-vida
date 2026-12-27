# O app novo no programa do Linux: entrar, conversar, abrir ao lado, puxar a divisa, fechar e reabrir com a mesma janela e as mesmas colunas.
#   ferramentas/tela-pc.sh ferramentas/roteiros/novo.pc.sh [LARGURAxALTURA]
#   MV_SERVIDOR=8783 (com ferramentas/controle/servir.mjs no ar) prova também o Controle: mudar, conferir no Hermes da bancada, sem rede e reabrir.
export MV_NOVO=1; F="${MV_FOTOS:-$HOME/Android/filas/fotos}/novo-pc"; mkdir -p "$F"; B=http://127.0.0.1:$P; certos=0; falhas=0; L=${TAM%x*}; A=${TAM#*x}; G="$MV_PASTA/.local/share"
ok() { if [ "$2" = 0 ]; then certos=$((certos + 1)); echo "ok    $1"; else falhas=$((falhas + 1)); echo "FALHA $1"; foto "$F/falha-$falhas.png"; fi; }
ate() { local s=$1; shift; for _ in $(seq $((s * 4))); do "$@" >/dev/null 2>&1 && return 0; sleep .25; done; return 1; }
prefs() { cat "$G/prefs.properties"; }
pref() { prefs | grep "^$1=" | head -1 | cut -d= -f2-; }
sessao_guardada() { grep -rqs '^t=' "$G"; }
recebeu() { curl -s -XPOST $B/teste/hermes | grep -q "$1"; }
saiu() { ! grep -qs '^State:.[^Z]' /proc/$app/status; }
api() { curl -s -X "$1" -H "cookie: $(curl -s -o /dev/null -D - $B/auth/dev | tr -d '\r' | sed -n 's/^[Ss]et-[Cc]ookie: \(mv_s=[^;]*\).*/\1/p')" -H "origin: $B" -H 'content-type: application/json' "$B$2" ${3:+-d "$3"}; }
arrastar() { "$X/bin/xdotool" mousemove "$1" "$2" mousedown 1; for i in 1 2 3 4 5 6; do "$X/bin/xdotool" mousemove $(($1 + ($3 * i / 6))) "$2"; sleep .08; done; "$X/bin/xdotool" mouseup 1; sleep .8; }

abrir; foto "$F/01-entrar.png"; clicar $((L / 2)) $((A / 2 + 110)) 1 5; ate 10 sessao_guardada; ok "entra e guarda a sessão" $?; sleep 2; foto "$F/02-vazio.png"
if [ -z "${MV_SERVIDOR:-}" ]; then
  escrever "oi do programa novo"; tecla Return; ate 10 recebeu "oi do programa novo"; ok "a primeira mensagem chega ao Hermes, sem tocar em nada antes" $?; sleep 5; foto "$F/03-conversa.png"
  # uma imagem copiada em outro programa: um ajudante em Java segura a área de transferência
  cat >"$T/Copia.java" <<'E'
import java.awt.*; import java.awt.datatransfer.*; import java.awt.image.BufferedImage;
class Copia { public static void main(String[] a) throws Exception { var i = new BufferedImage(320, 200, BufferedImage.TYPE_INT_RGB); var g = i.createGraphics(); g.setColor(new Color(0xD6176B)); g.fillRect(0, 0, 320, 200);
  Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new Transferable() { public DataFlavor[] getTransferDataFlavors() { return new DataFlavor[] { DataFlavor.imageFlavor }; } public boolean isDataFlavorSupported(DataFlavor f) { return f.equals(DataFlavor.imageFlavor); } public Object getTransferData(DataFlavor f) { return i; } }, null); System.out.println("copiada"); Thread.sleep(60000); } }
E
  "${JAVA_HOME:-$HOME/Android/jdk}/bin/java" "$T/Copia.java" >"$T/copia.log" 2>&1 & cop=$!; ate 20 grep copiada "$T/copia.log"; ok "há uma imagem copiada" $?
  tecla ctrl+v; sleep 4; foto "$F/03b-colada.png"; escrever "olha a imagem"; tecla Return; ate 15 recebeu "arquivo"; ok "Ctrl V cola a imagem e ela vai com a mensagem" $?; kill $cop 2>/dev/null; sleep 4
  tecla ctrl+n; sleep 1; escrever "segunda conversa"; tecla Return; ate 10 recebeu "segunda conversa"; ok "Ctrl N começa outra" $?; sleep 4; foto "$F/04-segunda.png"
fi
mesa() { pref novo.pc.mesa | sed 's/\\//g'; }
quantas() { mesa | python3 -I -c 'import json,sys; sys.exit(0 if len(json.load(sys.stdin)["colunas"]) == int(sys.argv[1]) else 1)' "$1"; }
pesos() { mesa | python3 -I -c 'import json,sys; print(*(round(float(c["peso"]), 2) for c in json.load(sys.stdin)["colunas"]))'; }
puxou() { [ "$(pesos | cut -d' ' -f1)" != "$(pesos | cut -d' ' -f2)" ]; }
# o mouse fica parado no meio: a busca não pode escolher a linha que está embaixo dele
"$X/bin/xdotool" mousemove $((L / 2)) $((A * 6 / 10)); tecla ctrl+k; escrever "ajustes"; foto "$F/05-busca.png"; tecla Return; sleep 1.5; foto "$F/06-ajustes.png"
if [ -z "${MV_SERVIDOR:-}" ]; then
  tecla ctrl+k; escrever "segunda"; tecla Return; sleep 2; clicar $((L - 80)) 28; sleep 1; foto "$F/07-menu-ao-lado.png"; tecla Down; tecla Return; sleep 2; foto "$F/08-duas.png"; ate 12 quantas 2; ok "outra conversa ao lado" $?; echo "      $(mesa)"
  escrever "da coluna nova"; tecla Return; ate 10 recebeu "da coluna nova"; ok "o que ele escreve vai para a coluna em uso" $?; sleep 4
  D=$(((L + 280) / 2)); arrastar "$D" $((A / 2)) 120; ate 4 puxou; ok "puxar a divisa muda a largura" $?; echo "      pesos: $(pesos)"; foto "$F/09-divisa.png"
else
  C=/api/controle; valor() { api GET "$C/ajuste/$1" | python3 -I -c 'import json,sys; print(json.dumps(json.load(sys.stdin)["ajuste"]["valor"]))'; }; vale() { [ "$(valor "$1")" = "$2" ]; }; mudou() { [ "$(valor "$1")" != "$2" ]; }; tem() { curl -s "$B/teste/casa/config.yaml" | grep -q "$1"; }
  api PUT "$C/ajuste/memory.write_approval" '{"valor":false}' >/dev/null; tecla ctrl+k; escrever "pedir ok para lembrar"; sleep 1; foto "$F/10-busca-ajuste.png"; tecla Return; ate 8 vale memory.write_approval true; ok "Ctrl K acha o ajuste e o Enter liga, no servidor" $?; tem 'write_approval: true'; ok "e no arquivo do Hermes da bancada" $?
  tecla Escape; tecla ctrl+z; ate 8 vale memory.write_approval false; ok "Ctrl Z desfaz" $?
  tecla ctrl+k; escrever "controle"; tecla Return; sleep 4; foto "$F/11-controle.png"
  curl -s -XPOST "$B/teste/cair?ms=900000" >/dev/null; tecla ctrl+k; escrever "pedir ok para lembrar"; sleep 1; tecla Return; sleep 3; foto "$F/12-sem-rede.png"; tecla Escape
fi
sleep 1; antes=$(mesa); lugar="$(pref pc.l)"; "$X/bin/xdotool" windowsize "$W" $((L - 120)) $((A - 90)); sleep 1.5; fecharX; ate 12 saiu; ok "fecha pelo X" $?; [ "$(pref pc.l)" = $((L - 120)) ] && [ "$(pref pc.a)" = $((A - 90)) ]; ok "guarda o tamanho da janela" $?
( TAM="$((L - 120))x$((A - 90))"; abrir; "$X/bin/xdotool" getwindowgeometry "$W" >"$T/geo"; echo "$W $app" >"$T/quem"; TAM=${L}x$A; foto "$F/13-reaberto.png" ); read -r W app <"$T/quem"
[ "$(mesa)" = "$antes" ]; ok "reabre com a mesma arrumação" $?
# sem gerenciador de janelas, só o clique dá o teclado à janela: no retrato, que não muda nada
clicar 140 $((A - 260))
if [ -z "${MV_SERVIDOR:-}" ]; then escrever "depois de reabrir"; tecla Return; ate 10 recebeu "depois de reabrir"; ok "e dá para escrever na hora" $?; sleep 2; foto "$F/14-escreveu.png"
else curl -s -XPOST "$B/teste/cair?ms=0" >/dev/null; vale memory.write_approval false; ok "sem rede, nada foi mudado no servidor" $?; tecla ctrl+k; escrever "pedir ok para lembrar"; sleep 1; tecla Return; ate 10 vale memory.write_approval true; ok "com a rede de volta, muda" $?; tecla Escape; api PUT "$C/ajuste/memory.write_approval" '{"valor":false}' >/dev/null; fi
kill -TERM "$app" 2>/dev/null; ate 8 saiu
q=$(grep -v Gjs "$T/app.log" | grep -cE "Exception|^E/"); [ "$q" = 0 ]; ok "sem erros no registro do app" $?
echo "FIM novo-pc: $certos ok, $falhas falhas"; [ "$falhas" = 0 ] && [ "$certos" -gt 0 ]; resultado=$?
