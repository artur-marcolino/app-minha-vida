# O app novo inteiro no programa do computador, com todas as áreas juntas: o que nenhum roteiro de área vê sozinho.
#   ferramentas/tela-pc.sh ferramentas/roteiros/novo_inteiro.pc.sh
# TAM=1920x1080
# Anda por todas com o teclado, claro e escuro, letra grande; põe uma conversa ao lado; mexe em três áreas sem rede, fecha, reabre e confere no servidor.
F="${MV_FOTOS:-$HOME/Android/filas/fotos}/novo-inteiro-pc-$TAM"; mkdir -p "$F"; B=http://127.0.0.1:$P; certos=0; falhas=0; L=${TAM%x*}; A=${TAM#*x}; G="$MV_PASTA/.local/share"
ok() { if [ "$2" = 0 ]; then certos=$((certos + 1)); echo "ok    $1"; else falhas=$((falhas + 1)); echo "FALHA $1"; foto "$F/falha-$falhas.png" >/dev/null; fi; }
ate() { local s=$1; shift; for _ in $(seq $((s * 2))); do "$@" >/dev/null 2>&1 && return 0; sleep .5; done; return 1; }
foto_() { foto "$F/$1.png" >/dev/null; }
sessao_guardada() { grep -rqs '^t=' "$G"; }
pref() { grep "^$1=" "$G/prefs.properties" | head -1 | cut -d= -f2-; }
# tem <módulo> <expressão em l>: l são os itens do módulo no servidor
tem() { CK=$(sessao) docs | python3 -I -c "
import json,sys
l=json.load(sys.stdin)['docs'].get(sys.argv[1],{}).get('items',[])
sys.exit(0 if eval(sys.argv[2]) else 1)" "$1" "$2"; }
quieto() { [ "$(grep -v Gjs "$T/app.log" | grep -cE 'Exception|^E/')" = 0 ]; }
area() { tecla "ctrl+$1"; sleep "${2:-1.2}"; } # 1 conversa, 2 agenda, 3 finanças, 4 notas, 5 agentes, 6 controle
saiu() { ! grep -qs '^State:.[^Z]' /proc/$app/status; }

curl -s -XPOST "$B/teste/zerar" >/dev/null; MV_SERVIDOR=$P python3 -I - "$AQUI" <<'PY'
import os, sys, types
# a cena de Finanças dos roteiros do celular, sem o emulador
sys.path.insert(0, sys.argv[1] + '/ferramentas/roteiros'); import urllib.request, urllib.error, json
B = 'http://127.0.0.1:' + os.environ['MV_SERVIDOR']; m = types.ModuleType('novo_comum'); m.B = B
class S(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, *a, **k): return None
def _cookie():
    try: r = urllib.request.build_opener(S).open(B + '/auth/dev')
    except urllib.error.HTTPError as e: r = e
    return [v.split(';')[0] for k, v in r.headers.items() if k.lower() == 'set-cookie' and v.startswith('mv_s=')][0]
c = _cookie(); m._cookie = lambda: c
m.http = lambda met, cam, corpo=None: json.loads(urllib.request.urlopen(urllib.request.Request(B + cam, method=met, headers={'cookie': c, 'origin': B})).read())
sys.modules['novo_comum'] = m; import financas_cena; financas_cena.semeia(); print('cena pronta')
PY
abrir; foto_ 00-entrar; clicar $((L / 2)) $((A / 2 + 110)) 1 5; ate 10 sessao_guardada; ok "entra e guarda a sessão" $?; curl -s -XPOST "$B/teste/agenda?v=1" >/dev/null; tecla ctrl+r; sleep 4
i=0; for n in conversa agenda financas notas agentes controle; do i=$((i + 1)); area $i 2; foto_ "1$i-$n"; done; quieto; ok "as seis áreas abrem pelo teclado, sem erro no registro" $?
tecla ctrl+comma; sleep 1.5; foto_ 17-ajustes
# rascunho na conversa, volta pelas áreas, e ele continua lá
area 1; escrever "rascunho que fica"; for i in 2 3 4 5 6; do tecla "ctrl+$i"; done; area 1; foto_ 18-rascunho; tecla ctrl+a; tecla ctrl+c; tecla BackSpace
# trinta trocas depressa: sem erro e sem inchar
rss() { local s=0 p; for p in $(pgrep -P "$app"; echo "$app"); do s=$((s + $(awk '/^VmRSS/{print $2}' "/proc/$p/status" 2>/dev/null || echo 0))); done; echo $((s / 1024)); }
antes=$(rss); for i in 3 2 4 6 5 3 1 2 4 3 6 2 5 4 3 2 1 6 4 2 3 5 6 1 2 3 4 5 6 3; do "$X/bin/xdotool" key "ctrl+$i"; sleep .12; done; sleep 2; depois=$(rss); foto_ 19-depois; quieto && [ "$depois" -lt $((antes * 3 / 2)) ]; ok "trinta trocas seguidas: $antes MB antes, $depois MB depois, sem erro" $?
# sem rede: mexe em três áreas, fecha, reabre ainda sem rede, e só então ela volta
area 2 2; curl -s -XPOST "$B/teste/cair?ms=900000" >/dev/null
tecla ctrl+n; sleep 1; foto_ 20-agenda-nova; tecla Escape; sleep .5
area 4; tecla n; sleep .8; escrever "Nota sem rede"; tecla Return; escrever "escrita sem servidor"; sleep 1; foto_ 21-nota-sem-rede
area 3 1.5; tecla slash; sleep .5; escrever "padaria 12,50"; sleep .8; foto_ 22-gasto-sem-rede; tecla Return; sleep 1.2
fecharX; ate 12 saiu; ok "fecha pelo X sem rede" $?; abrir; sleep 1; clicar 140 $((A - 260)); area 4 2; foto_ 23-reaberto-sem-rede
curl -s -XPOST "$B/teste/cair?ms=0" >/dev/null; ate 60 tem notes "sum('escrita sem servidor' in x.get('body','') for x in l)==1"; ok "a nota escrita sem rede chega, uma vez" $?; ate 20 tem tx "sum(x.get('amount')==12.5 and 'adaria' in x['desc'] for x in l)==1" || ate 2 tem vr "sum(x.get('valor')==12.5 for x in l)==1"; ok "o gasto também" $?
# escuro e letra grande
sed -n 1,3p /dev/null; fecharX; ate 12 saiu; printf 'novo.tema=ESCURO\n' >>"$G/prefs.properties"; abrir; clicar 140 $((A - 260)); i=0; for n in conversa agenda financas notas agentes controle; do i=$((i + 1)); area $i 1.8; foto_ "3$i-escuro-$n"; done
[ "$(pref novo.tema)" = ESCURO ]; ok "o tema fica guardado" $?
fecharX; ate 12 saiu; sed -i '/^novo.tema=/d;/^novo.letra=/d' "$G/prefs.properties"; printf 'novo.letra=1.3\n' >>"$G/prefs.properties"; abrir; clicar 140 $((A - 260)); i=0; for n in conversa agenda financas notas agentes controle; do i=$((i + 1)); area $i 1.8; foto_ "4$i-grande-$n"; done
kill -TERM "$app" 2>/dev/null; ate 8 saiu; quieto; ok "sem erros no registro do app" $?
echo "FIM novo-inteiro-pc: $certos ok, $falhas falhas"; [ "$falhas" = 0 ] && [ "$certos" -gt 0 ]; resultado=$?
