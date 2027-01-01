# A conversa por voz medida de ponta a ponta no programa do Linux: ferramentas/voz/prova-fluida.py fala, faz barulho e interrompe; o Claude é o de verdade, com guarda (ferramentas/voz/hermes-com-guarda.mjs).
# O som é isolado (voz/som-isolado.sh): nada é gravado do quarto nem toca nele.
#   MV_NOME=nova ferramentas/tela-pc.sh ferramentas/roteiros/voz_fluida.pc.sh      MV_BIN=<programa> para medir outro; MV_QUANTAS=N; MV_CENAS=simples,pausa; MV_ECO=1 devolve a voz dela ao microfone, como no viva-voz
# Quem chama já ligou o guarda na porta MV_HERMES, com o mesmo arquivo MV_MARCAS.
F="${MV_SAIDA:-$HOME/Documentos/plantao/voz-fluida/medidas/ponta}"; mkdir -p "$F"; B=http://127.0.0.1:$P; PY=$HOME/Documentos/plantao/voz-fluida/.venv/bin/python
ate() { local s=$1; shift; for _ in $(seq $((s * 5))); do "$@" >/dev/null 2>&1 && return 0; sleep .2; done; return 1; }
microfone() { pw-link -l | awk '/^[^ ]/ { eu = ($1 ~ /^voz_mic:/) } eu && /\|->/ && !/voz_grava/ { a = 1 } END { exit !a }'; }
source "$AQUI/ferramentas/voz/som-isolado.sh"
trap 'kill ${app:-} $ajudas ${ecoa:-} $sv $xv 2>/dev/null; wait 2>/dev/null' EXIT
sleep 1.5; som_isolado || { echo "o som virtual não subiu: nada foi testado"; exit 3; }
[ -z "${MV_ECO:-}" ] || { pw-loopback -n eco -d 0.03 -C voz_caixa_ouvida -P voz_mic_entrada --playback-props='node.name=voz_eco' >/dev/null 2>&1 & ecoa=$!; sleep 1; wpctl set-volume "$(pw-dump | python3 -I -c 'import json,sys; print(next(o["id"] for o in json.load(sys.stdin) if o.get("info",{}).get("props",{}).get("node.name")=="voz_eco"))')" "${MV_ECO_VOLUME:-0.4}"; }
curl -s -XPOST $B/teste/zerar >/dev/null; abrir; clicar 683 409 1 5; fechar
# MV_PREFS="voz.boca=true voz.adiantada=true": as chaves de Ajustes, Voz da conversa, gravadas com o programa fechado
if [ -n "${MV_PREFS:-}" ]; then arq=$(find "$MV_PASTA" -name prefs.properties | head -1); [ -n "$arq" ] || { echo "sem arquivo de ajustes: nada foi testado"; exit 3; }; printf '%s\n' $MV_PREFS >>"$arq"; fi
abrir; sleep 2
# com o notebook cheio a janela demora a aceitar o lugar, e o clique cairia no vazio
no_lugar() { "$X/bin/xdotool" windowmove "$W" 0 0 windowfocus "$W"; sleep .4; "$X/bin/xdotool" getwindowgeometry "$W" | grep -q 'Position: 0,0 '; }; ate 30 no_lugar; sleep 1
clicar 1105 444 1 1; ate 12 microfone || { clicar 1105 444 1 1; ate 15 microfone; } || { foto "$F/$MV_NOME-nao-abriu.png"; echo "a conversa por voz não abriu: nada foi testado"; exit 3; }
"$PY" -W ignore "$AQUI/ferramentas/voz/prova-fluida.py" "$F" "$MV_NOME" "$MV_MARCAS" ${MV_QUANTAS:-}; resultado=$?; foto "$F/$MV_NOME.png" >/dev/null; fechar
