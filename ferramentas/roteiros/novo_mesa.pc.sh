# A Mesa no programa do computador, com mouse e teclado de verdade (xdotool), com a mesma cena da maquete aprovada e contra o servidor de teste:
#   ferramentas/tela-pc.sh ferramentas/roteiros/novo_mesa.pc.sh [LARGURAxALTURA]
# TAM=1920x1080
# Os lugares não são adivinhados: um condutor dentro do programa (ferramentas/pc/memoria/ProvaRami.java) diz onde cada nome está na tela. O programa é uma cópia com a porta dele aberta; o código é o mesmo.
F="${MV_FOTOS:-$HOME/Android/filas/fotos}/novo-mesa-pc-$TAM"; mkdir -p "$F"; C=$((P + 40)); while ocupada $C; do C=$((C + 1)); done; D=$((C + 40)); while ocupada $D; do D=$((D + 1)); done
curl -s -XPOST "http://127.0.0.1:$P/teste/porta?v=1" >/dev/null; curl -s -XPOST "http://127.0.0.1:$P/teste/mesa?v=1" >/dev/null
node "$AQUI/ferramentas/roteiros/cena_mesa_pc.mjs" $C $P >"$T/cena.log" 2>&1 & cena=$!
trap 'kill ${app:-} $sv $xv $cena 2>/dev/null; wait 2>/dev/null' EXIT; for _ in $(seq 40); do curl -fs -o /dev/null http://127.0.0.1:$C/cena/estado && break; sleep .25; done
E="$AQUI/android/desktop/build/compose/binaries/main/app/minha-vida"; cp -al "$E" "$T/programa"; J=$(ls ~/.gradle/caches/modules-2/files-2.1/net.java.dev.jna/{jna,jna-platform}/*/*/*.jar | grep -v sources | paste -sd:); mkdir -p "$T/prova"
"$JAVA_HOME/bin/javac" -nowarn -cp "$J" -d "$T/prova" "$AQUI/ferramentas/pc/memoria/ProvaRami.java" 2>/dev/null && "$JAVA_HOME/bin/jar" cf "$T/programa/lib/app/prova.jar" -C "$T/prova" . || { echo "o condutor não compilou: nada foi testado"; exit 3; }
G=$(ls "$T"/programa/lib/app/*.cfg); sed -e 's/^app.mainclass=.*/app.mainclass=ProvaRami/' -e 's/^\[Application\]$/[Application]\napp.classpath=$APPDIR\/prova.jar/' "$G" >"$T/cfg"; grep -q '^\[JavaOptions\]' "$T/cfg" || echo '[JavaOptions]' >>"$T/cfg"; for o in java.desktop/java.awt java.desktop/java.awt.peer java.base/java.lang java.desktop/sun.awt java.desktop/sun.awt.X11; do sed -i "s#^\[JavaOptions\]\$#[JavaOptions]\njava-options=--add-opens=$o=ALL-UNNAMED#" "$T/cfg"; done; rm "$G"; cp "$T/cfg" "$G"
export MV_BIN="$T/programa/bin/minha-vida" MV_TESTE="http://127.0.0.1:$C" MV_PROVA_PORTA=$D X TAM F C D; resultado=0
for TEMA in ${MV_TEMAS:-CLARO ESCURO}; do export TEMA; [ -z "${app:-}" ] || fechar; find "$MV_PASTA" -name prefs.properties | while read -r q; do sed -i "/^novo.tema=/d;/^mesa\.\(lugares\|copia\)/d" "$q"; echo "novo.tema=$TEMA" >>"$q"; done; curl -s "http://127.0.0.1:$C/cena?nome=cheia&muitas=20" >/dev/null; abrir; python3 "$AQUI/ferramentas/roteiros/novo_mesa_pc.py" "$app" || resultado=1; done; fechar
