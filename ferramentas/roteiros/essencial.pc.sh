# O caminho essencial no computador (Linux, tela virtual): ferramentas/tela-pc.sh ferramentas/roteiros/essencial.pc.sh
# Cliques em pontos da janela de 1366x860; cada passo é conferido no servidor de teste, e as fotos ficam em MV_FOTOS.
F="${MV_FOTOS:-$HOME/Android/filas/fotos}/essencial-pc"; mkdir -p "$F"; B=http://127.0.0.1:$P; certos=0; falhas=0; CK=$(sessao)
ok() { if [ "$2" = 0 ]; then certos=$((certos + 1)); echo "ok    $1"; else falhas=$((falhas + 1)); echo "FALHA $1"; foto "$F/falha-$falhas.png"; fi; }
ate() { local s=$1; shift; for _ in $(seq "$s"); do "$@" >/dev/null 2>&1 && return 0; sleep 1; done; return 1; } # espera o comando dar certo
api() { curl -s -X "$1" -H "cookie: $CK" -H "origin: $B" -H 'content-type: application/json' "$B$2" ${3:+-d "$3"}; }
tarefa() { docs | grep "\"$1\""; }
hermes() { curl -s -XPOST $B/teste/hermes | grep "$1"; }
saiu() { ! grep -qs '^State:.[^Z]' /proc/$app/status; } # um processo que acabou fica como zumbi até o wait
decisoes() { [ "$(curl -s -XPOST $B/teste/decisoes)" = "$1" ]; }
agente() { api GET /api/hermes/agentes | python3 -I -c "import json,sys; sys.exit(0 if any(a['titulo'].startswith('$1') and a['estado'] == '$2' for a in json.load(sys.stdin)['agentes']) else 1)"; }

abrir; foto "$F/01-entrar.png"; clicar 681 709 1 5; ate 10 grep -q '^t=' "$MV_PASTA/.local/share/sessao.properties"; ok "entra e guarda a sessão" $?
foto "$F/02-hoje.png"; tecla ctrl+4; clicar 444 142; escrever "Prova no Linux"; tecla Return; ate 15 tarefa "Prova no Linux"; ok "tarefa criada chega ao servidor" $?; foto "$F/03-tarefas.png"
for n in 3 5 6 7 8 9; do tecla "ctrl+$n"; sleep 1; foto "$F/04-area-$n.png"; done
tecla ctrl+2; sleep 2; escrever "oi do computador"; tecla Return; ate 10 hermes "oi do computador"; ok "mensagem chega ao Hermes" $?; sleep 3; foto "$F/05-conversa.png"
api POST /teste/zerar >/dev/null; CK=$(sessao); curl -s -XPOST $B/teste/agentes >/dev/null; tecla ctrl+1; tecla ctrl+2; sleep 16; foto "$F/06-agentes.png"
clicar 1057 131; ate 25 agente "Publicar a corre" pronto; ok "aprovar na coluna: o agente segue até o fim" $?; decisoes once; ok "uma aprovação só" $?; foto "$F/07-aprovado.png"
tecla Escape; fecharX; ate 10 saiu; ok "fecha pelo X e o processo termina" $?
abrir; foto "$F/08-reaberto.png"; clicar 45 58; tecla ctrl+4; clicar 444 142; escrever "Depois de reabrir"; tecla Return; ate 15 tarefa "Depois de reabrir"; ok "reabre com a sessão" $?; fechar
q=$(grep -cE "Exception|^E/" "$T/app.log"); [ "$q" = 0 ]; ok "sem erros no registro do app" $?
echo "FIM essencial-pc: $certos ok, $falhas falhas"; [ "$falhas" = 0 ] && [ "$certos" -gt 0 ]; resultado=$?
