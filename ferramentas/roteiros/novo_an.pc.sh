# Agenda e Notas do app novo na janela de verdade do computador, com mouse e teclado, cada passo conferido no servidor de teste:
#   ferramentas/tela-pc.sh ferramentas/roteiros/novo_an.pc.sh
# TAM=1920x1080
F="${MV_FOTOS:-$HOME/Android/filas/fotos}/novo-an-pc"; mkdir -p "$F"; B=http://127.0.0.1:$P; certos=0; falhas=0; CK=$(sessao)
ok() { if [ "$2" = 0 ]; then certos=$((certos + 1)); echo "ok    $1"; else falhas=$((falhas + 1)); echo "FALHA $1"; foto "$F/falha-$falhas.png" >/dev/null; fi; }
ate() { local s=$1; shift; for _ in $(seq $((s * 2))); do "$@" >/dev/null 2>&1 && return 0; sleep .5; done; return 1; }
escrever() { "$X/bin/xdotool" type --delay 90 -- "$1"; sleep .5; }
teste() { curl -s -XPOST "$B/teste/$1"; }
# nota <título> <expressão em b>: o corpo da nota no servidor obedece
nota() { docs | python3 -I -c "
import json,sys,re
l=[n for n in json.load(sys.stdin)['docs'].get('notes',{}).get('items',[]) if n['title']==sys.argv[1]]
b=l[0].get('body','') if l else None; n=l[0] if l else None
sys.exit(0 if eval(sys.argv[2]) else 1)" "$1" "$2"; }
mostra() { docs | python3 -I -c "import json,sys; print('     ', [n['title']+' | '+repr(n.get('body','')) for n in json.load(sys.stdin)['docs']['notes']['items'] if n['title']==sys.argv[1]])" "$1"; }
# gg <expressão em l>: l são os compromissos vivos da agenda principal do Google simulado
gg() { teste google | python3 -I -c "
import json,sys
l=[e for e in json.load(sys.stdin)['agendas'].get('teste@local',[]) if e.get('status')!='cancelled']
h=lambda t: next((e['start'].get('dateTime','')[11:16] for e in l if e.get('summary')==t), None)
sys.exit(0 if eval(sys.argv[1]) else 1)" "$1"; }
arrasta() { local X_="$X/bin/xdotool"; "$X_" mousemove "$1" "$2"; sleep .2; "$X_" mousedown 1; for i in 1 2 3 4 5 6 7 8; do "$X_" mousemove $(($1 + ($3 - $1) * i / 8)) $(($2 + ($4 - $2) * i / 8)); sleep .05; done; sleep .3; "$X_" mouseup 1; sleep .9; }

abrir; clicar 960 650 1 5; CK=$(sessao); teste zerar >/dev/null; tecla ctrl+r; sleep 2 # entrar desliga a agenda de mentira; zerar liga de novo
# ---------- agenda ----------
tecla ctrl+2; sleep 5; foto "$F/01-agenda.png" >/dev/null; teste google | grep '"pedidos":\[[^]]' >/dev/null; ok "agenda: ao abrir, já busca o Google" $?
clicar 1680 1022; escrever "dentista novo amanha 15h"; tecla Return; ate 10 gg "h('Dentista novo')=='15:00'"; ok "agenda: o que escreve na caixa vira compromisso no Google" $?; foto "$F/02-marcado.png" >/dev/null
tecla Escape; tecla Escape; H=$(teste google | python3 -I -c "import json,sys; print(next((e['start']['dateTime'][11:16] for e in json.load(sys.stdin)['agendas']['teste@local'] if e.get('summary')=='Dentista novo'), 'nenhuma'))")
D=$(date +%w); AX=$([ "$D" = 6 ] && echo 464 || echo $((382 + 153 * (D + 2)))) # a coluna de amanhã: a de hoje é mais larga que as outras, e no sábado a tela já está na semana seguinte
# a altura muda com o que há de dia inteiro na semana (cada linha a mais desce a grade): acha na foto a borda escura do compromisso recém-marcado, que tem uma hora de altura
read -r AY HORA < <(python3 -I -c "
import sys; from PIL import Image
im = Image.open(sys.argv[1]).convert('L'); x = int(sys.argv[2]); l = [y for y in range(150, im.height) if all(im.getpixel((k, y)) < 90 for k in range(x - 50, x + 51, 5))]
pe = next((y for y in l if y > l[0] + 20), None) if l else None
print((l[0] + pe) // 2, pe - l[0]) if pe and pe - l[0] < 100 else print(0, 0)" "$F/02-marcado.png" $AX)
[ "$AY" -gt 0 ]; ok "agenda: o compromisso marcado aparece na coluna de amanhã" $?
arrasta $AX $AY $AX $((AY - HORA)); foto "$F/03-arrastado.png" >/dev/null; ate 10 gg "h('Dentista novo')=='14:00'"; ok "agenda: puxar com o mouse muda a hora (era $H)" $?
tecla ctrl+z; ate 10 gg "h('Dentista novo')=='15:00'"; ok "agenda: Ctrl Z devolve" $?
tecla m; sleep .6; foto "$F/04-mes.png" >/dev/null; tecla d; sleep .6; foto "$F/05-dia.png" >/dev/null; tecla s
teste "cair?ms=9000" >/dev/null; clicar 1680 1022; escrever "sem rede hoje 18h"; tecla Return; sleep 1.5; foto "$F/06-sem-rede.png" >/dev/null; ate 40 gg "h('Sem rede')=='18:00'"; ok "agenda: marcado sem servidor, sobe quando ele volta" $?; gg "sum(e.get('summary')=='Sem rede' for e in l)==1"; ok "agenda: e uma vez só" $?
clicar 1680 1022; escrever "correndo hoje 20h"; tecla Return; sleep 1; fecharX; sleep 4; gg "h('Correndo')=='20:00'"; ok "agenda: fechar logo depois de marcar não deixa para trás" $?; abrir; clicar 95 272; sleep 1.5
# ---------- notas ----------
tecla Escape; tecla n; sleep .6; escrever "Prova no computador"; tecla Return; escrever "- um"; tecla Return; escrever "dois com ação"; ate 10 nota "Prova no computador" "b=='- um\n- dois com ação'"; ok "notas: N cria, Enter desce, a lista continua, acento entra" $?; mostra "Prova no computador"
tecla ctrl+shift+Left; tecla ctrl+b; ate 8 nota "Prova no computador" "b.endswith('com **ação**')"; ok "notas: Ctrl B faz negrito, e o menu do lado não recolhe" $?; foto "$F/10-negrito.png" >/dev/null; mostra "Prova no computador"
tecla ctrl+k; sleep .5; foto "$F/11-link.png" >/dev/null; escrever "https://exemplo.com/x"; tecla Return; ate 8 nota "Prova no computador" "'](https://exemplo.com/x)' in b"; ok "notas: Ctrl K põe link no que está marcado" $?; mostra "Prova no computador"
tecla ctrl+z; tecla ctrl+z; ate 8 nota "Prova no computador" "b=='- um\n- dois com ação'"; ok "notas: Ctrl Z desfaz os dois" $?
tecla ctrl+a; tecla ctrl+c; tecla ctrl+End; tecla Return; tecla ctrl+v; ate 8 nota "Prova no computador" "b=='- um\n- dois com ação\n- um\n- dois com ação'"; ok "notas: copiar e colar traz a lista" $?; mostra "Prova no computador"
tecla ctrl+z; tecla Home; escrever "x"; tecla BackSpace; tecla Up; tecla End; escrever " e meio"; ate 8 nota "Prova no computador" "' e meio' in b"; ok "notas: setas, Home e End levam ao lugar certo" $?; mostra "Prova no computador"
escrever " saindo"; fecharX; sleep 3; nota "Prova no computador" "' e meio saindo' in b"; ok "notas: fechar no meio da frase guarda" $?
teste "cair?ms=400000" >/dev/null; abrir; clicar 95 272; sleep 1.5; clicar 400 310; sleep .8; clicar 1500 600; tecla ctrl+End; escrever " sozinho"; sleep 1.5; foto "$F/12-sem-rede.png" >/dev/null; fecharX; sleep 3; teste "cair?ms=0" >/dev/null; nota "Prova no computador" "'sozinho' not in b"; ok "notas: sem servidor, ele ainda não tem" $?
abrir; clicar 95 272; ate 40 nota "Prova no computador" "' sozinho' in b"; ok "notas: reaberto com rede, sobe o que foi escrito sem ela" $?; mostra "Prova no computador"; foto "$F/13-reaberto.png" >/dev/null; fechar
q=$(grep -cE "Exception|^E/" "$T/app.log"); [ "$q" = 0 ]; ok "sem erros no registro do app" $?
echo "FIM novo-an-pc: $certos ok, $falhas falhas"; [ "$falhas" = 0 ] && [ "$certos" -gt 0 ]; resultado=$?
