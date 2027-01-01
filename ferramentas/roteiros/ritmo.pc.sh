# Quantos pedidos o programa do computador faz por minuto, em uso e sem ninguém mexendo (docs/nativo/LIMITE.md). Demora uns 16 min: espera os 10 do prazo.
#   ferramentas/tela-pc.sh ferramentas/roteiros/ritmo.pc.sh        MV_BIN=<programa publicado> mede o de antes. MV_MESA=1: aberto na Mesa, com 62 coisas e a conversa da última resposta no centro
# TAM=1366x820
B=http://127.0.0.1:$P; F="${MV_FOTOS:-$HOME/Android/filas/fotos}/ritmo-pc${MV_MESA:+-mesa}${MV_BIN:+-antes}"; mkdir -p "$F"; certos=0; falhas=0; CK=$(sessao); C=$((P + 100)); while ocupada $C; do C=$((C + 1)); done
ok() { if [ "$2" = 0 ]; then certos=$((certos + 1)); echo "ok    $1"; else falhas=$((falhas + 1)); echo "FALHA $1"; fi; }
pede() { curl -s -X "$1" -H "cookie: $CK" -H "origin: $B" -H 'content-type: application/json' "$B$2" ${3:+-d "$3"}; }
# o contador fica entre o programa e o servidor de teste, e anota a hora e a rota de cada pedido
cat >"$T/conta.mjs" <<'JS'
import http from 'node:http'; import { appendFileSync } from 'node:fs';
const [, , de, para, log] = process.argv;
http.createServer((q, r) => {
  appendFileSync(log, `${Date.now()} ${q.method} ${q.url.split('?')[0].replace(/\/[a-z]*_[\w-]+/g, '/:id')}\n`);
  const p = http.request({ host: '127.0.0.1', port: para, path: q.url, method: q.method, headers: q.headers }, s => { r.writeHead(s.statusCode, s.rawHeaders); s.pipe(r); });
  p.on('error', () => r.destroy()); r.on('close', () => p.destroy()); q.pipe(p);
}).listen(Number(de), '127.0.0.1');
JS
node "$T/conta.mjs" $C $P "$T/pedidos.log" & ct=$!; trap 'kill ${app:-} $ct $sv $xv 2>/dev/null; wait 2>/dev/null' EXIT; sleep 1
mede() { local a b; a=$(date +%s%3N); sleep "$2"; b=$(date +%s%3N); awk -v a="$a" -v b="$b" '$1 >= a && $1 < b {n++; k[$2 " " $3]++} END {printf "%.1f por minuto\n", n * 60000 / (b - a); for (x in k) printf "      %5.1f  %s\n", k[x] * 60000 / (b - a), x}' "$T/pedidos.log" >"$T/m"; echo "medida $1: $(head -1 "$T/m")"; tail -n +2 "$T/m" | sort -rn; N=$(sed -n '1s/[^0-9].*//p' "$T/m"); }
curl -s -XPOST "$B/teste/zerar" >/dev/null; curl -s -XPOST "$B/teste/demora?ms=3600000" >/dev/null
export MV_TESTE=http://127.0.0.1:$C
abrir; clicar 683 520 1 5; for _ in $(seq 10); do grep -rqs '^t=' "$MV_PASTA/.local/share" && break; sleep 1; done; grep -rqs '^t=' "$MV_PASTA/.local/share"; ok "entrou" $?
if [ -n "${MV_MESA:-}" ]; then c=$(pede POST /api/hermes/conversas '{}' | sed -n 's/.*"id":"\([^"]*\)".*/\1/p'); pede POST "/api/hermes/conversas/$c/enviar" '{"texto":"meus gastos do mês","modoDaConversa":true}' >/dev/null; curl -s -XPOST "$B/teste/apressar" >/dev/null; sleep 3
  curl -s -XPOST "$B/teste/porta?v=1" >/dev/null; curl -s -XPOST "$B/teste/mesa?v=1&muitas=62&convs=$c" | python3 -Ic 'import json,sys; print("peças na Mesa:",len(json.load(sys.stdin)["pecas"]))'; fechar; abrir; sleep 4; fechar; abrir; sleep 4; fi # na primeira abertura ele fica sabendo que a Mesa existe
pede POST /api/hermes/ideias '{"id":"p_ritmo","texto":"trabalho demorado","comecar":true}' >/dev/null; sleep 5
clicar 683 400; foto "$F/1-em-uso.png" >/dev/null; mede "em uso" 90; USO=$N
echo "      esperando 10 min e meio sem tocar"; sleep 555; mede "sem uso há 10 min" 120; SEM=$N; foto "$F/2-sem-uso.png" >/dev/null
[ "$SEM" -lt $((USO / 2)) ]; ok "sem uso pergunta menos da metade ($USO para $SEM)" $?
a=$(date +%s%3N); "$X/bin/xdotool" mousemove 700 300; "$X/bin/xdotool" mousemove 720 330; sleep 1.5; n=$(awk -v a="$a" '$1 >= a' "$T/pedidos.log" | grep -c /api/hermes/agentes); [ "$n" -ge 1 ]; ok "mexeu o mouse: os agentes foram lidos em menos de 1,5 s" $?
mede "de volta" 60; [ "$N" -gt $((USO * 7 / 10)) ]; ok "de volta ao ritmo de sempre" $?
echo "FIM: $certos certos, $falhas falhas"; fechar; resultado=$((falhas > 0))
