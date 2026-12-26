#!/usr/bin/env bash
# A bateria completa, de madrugada e sem ninguém esperando: notebook (bancada.sh completo) e Windows (enviar.sh completo). Não publica nada.
#   ferramentas/madrugada.sh            o que o minha-vida-madrugada.timer roda às 4h40, 5h20 e 6h (o backup é às 4h). A primeira hora em que dá, roda; as outras saem na hora
#   ferramentas/madrugada.sh instalar   põe o timer no lugar e o liga
#   ferramentas/madrugada.sh ver        as últimas noites
# Só roda se o código de "nativo" mudou desde a última noite, na tomada, com internet e com o emulador livre. Usa uma pasta só dela, ~/Android/oficinas/madrugada.
# Falhou? Roda de novo só o que falhou. Falhou outra vez: vira um agente da Rami, que conserta sem publicar e conta ao dono na conversa. Não se repetiu: fica só no registro.
set -uo pipefail
CASA="$(cd "$(dirname "$0")/.." && pwd)"; FILAS="$HOME/Android/filas"
E="${ESTADO:-$FILAS/madrugada}"; REG="$E/registro.log"; PASTA="${PASTA:-$HOME/Android/oficinas/madrugada}"
COMPLETO="${COMPLETO:-ferramentas/bancada.sh completo}"; WINDOWS="${WINDOWS:-windows}" # trocáveis, para provar o caminho do aviso sem rodar a bateria
MV="${MV:-python3 $HOME/.hermes/hub/minha_vida.py}"
CONVERSA="${CONVERSA:-api_1798065114_02096cd4}" # "Oficina da Rami", onde se fala do app; se ela sumir, vale a do agente mais recente
for d in "$HOME"/.hermes/tools/{node,npm}-*/bin; do [ -d "$d" ] && PATH="$d:$PATH"; done; export PATH MV_NOTA=madrugada # o Node vem com o Hermes e a pasta muda de nome a cada versão
mkdir -p "$E"; anota() { printf '%s %s\n' "$(date '+%F %T')" "$*" | tee -a "$REG"; }
impede() { # diz o que impede de rodar agora; calado, pode
  local b=/sys/class/power_supply s
  [ "$(cat $b/A*/online 2>/dev/null | head -1)" = 0 ] && { echo 'fora da tomada'; return; }
  [ "$(cat $b/BAT*/capacity 2>/dev/null | head -1)" -lt 30 ] 2>/dev/null && { echo 'bateria abaixo de 30%'; return; }
  curl -fsS -m 10 -o /dev/null "${URL_INTERNET:-https://1.1.1.1/cdn-cgi/trace}" 2>/dev/null || { echo 'sem internet'; return; }
  for s in "$FILAS/emulador" "$FILAS/compilar" "$HOME/.hermes/hub/publicar.lock"; do [ ! -e "$s" ] || flock -n "$s" true || { echo "em uso: $(basename "$s")"; return; }; done
  # entre um roteiro e outro as travas ficam livres: quem usou há menos de 10 min ainda está no meio
  pgrep -f 'ferramentas/(bancada|ensaio-atualizacao|publicar-app)\.sh' >/dev/null && { echo 'um agente está testando'; return; }
  [ -n "$(find "$FILAS/senhas" -maxdepth 0 -mmin -10 2>/dev/null)" ] && echo 'um agente usou o emulador há menos de 10 min'
}
falhas() { sed -nE 's/^FALHOU +([0-9]+ s +)?//p' "$1" | sed -E 's/  \(.*//; s/^rapido:.*/testes pequenos (rapido)/' | sort -u; } # só as linhas do placar final
inteira() { grep -E '^completo: ' "$1" >/dev/null || { anota 'a bateria parou no meio: nada concluído'; exit 1; }; }
windows() {
  ferramentas/enviar.sh completo >"$E/envio.log" 2>&1 || { anota "Windows não rodou: $(tail -1 "$E/envio.log" | cut -c1-160)"; return 2; }
  esperar_windows; local s=$? r; [ $s = 1 ] || return $s
  r=$(sed -nE 's#.*/actions/runs/([0-9]+)$#\1#p' "$E/windows.log" | head -1)
  gh run rerun "$r" --failed -R artur-marcolino/app-minha-vida && sleep 30 || return 2 # só a parte que falhou, com o mesmo instalador
  esperar_windows
}
esperar_windows() { # 0 passou, 1 um passo falhou, 2 não dá para saber (GitHub fora do ar, rodada cancelada)
  ferramentas/enviar.sh esperar | tee "$E/windows.log"; [ "${PIPESTATUS[0]}" = 0 ] && return 0
  grep 'falhou em' "$E/windows.log" >/dev/null && return 1; anota "Windows sem resultado: $(tail -1 "$E/windows.log" | cut -c1-160)"; return 2
}
avisar() { # o aviso é o fim de um agente: a Rami conta na conversa e o celular notifica. O que não saiu fica guardado e sai na próxima hora
  [ -s "$E/avisar.txt" ] || return 0
  local c; for c in "$CONVERSA" "$($MV agente listar | python3 -I -c 'import json, sys; print(next((a["conversa"]["id"] for a in json.load(sys.stdin).get("agentes", []) if a.get("conversa")), ""))')"; do
    [ -n "$c" ] && $MV agente criar --conversa "$c" --titulo 'Conserto da madrugada' --projeto "$CASA" --objetivo "$(cat "$E/avisar.txt")" \
      --pronto 'O dono sabe, em português simples, o que quebrou e se já está consertado. Nada publicado.' >"$E/aviso.json" && { rm -f "$E/avisar.txt"; anota "avisado na conversa $c"; return 0; }
  done
  anota 'o aviso não saiu: fica para a próxima hora'; return 1
}
noite() {
  avisar; local novo velho cor por f1 f2 certas w t0
  # silêncio só vale como boa notícia se a rotina estiver viva
  if [ -n "$(find "$E/viva" -mmin +4320 2>/dev/null)" ]; then
    printf 'A bateria completa da madrugada não consegue terminar há mais de três noites. Descubra por quê e conserte, sem publicar nada. As últimas linhas de %s:\n%s\n' "$REG" "$(tail -12 "$REG")" >"$E/avisar.txt"; touch "$E/viva"; avisar; fi
  novo=$(git -C "$CASA" rev-parse nativo) || exit 1; read -r velho cor 2>/dev/null <"$E/ultima"
  [ -n "${velho:-}" ] && git -C "$CASA" diff --quiet "$velho" "$novo" -- . ':!docs' ':!*.md' 2>/dev/null && { touch "$E/viva"; echo "nada mudou desde a última noite ($cor)"; exit 0; }
  por=$(impede); [ -z "$por" ] || { anota "não rodei: $por"; exit 0; }
  t0=$(date +%s); anota "começo: ${novo:0:10}"
  [ -d "$PASTA" ] || git -C "$CASA" worktree add -q -B madrugada "$PASTA" "$novo" || exit 1
  cd "$PASTA" && git reset -q --hard && git clean -fdq && git checkout -q -B madrugada "$novo" || { anota 'a pasta da madrugada não atualizou'; exit 1; }
  if ! cmp -s package-lock.json "$E/package-lock.json" || [ ! -d node_modules ]; then npm ci --silent && cp package-lock.json "$E/" || { anota 'npm ci falhou'; exit 1; }; fi
  mkdir -p public && cp -r "$CASA/public/estela-arte" public/
  $COMPLETO 2>&1 | tee "$E/1.log"; inteira "$E/1.log"; f1=$(falhas "$E/1.log"); certas=''
  if [ -n "$f1" ]; then $COMPLETO 2>&1 | tee "$E/2.log"; inteira "$E/2.log"; f2=$(falhas "$E/2.log"); certas=$(comm -12 <(echo "$f1") <(echo "$f2")); anota "não se repetiu: $(comm -23 <(echo "$f1") <(echo "$f2") | paste -sd';')"; fi
  grep '^CONFERIR' "$E/1.log" | while read -r l; do anota "tropeço: $l"; done
  $WINDOWS; w=$?; [ $w = 1 ] && certas=$(printf '%s\n%s' "$certas" "Windows: $(sed -nE 's/^ +falhou em //p' "$E/windows.log" 2>/dev/null | paste -sd';')" | sed '/^$/d')
  if [ -n "$certas" ]; then cor=vermelha
    cat >"$E/avisar.txt" <<TXT
A bateria completa da madrugada de $(date +%d/%m/%Y) falhou duas vezes seguidas, no ramo nativo, commit ${novo:0:10}. Falhou em:
$certas

Registros: $E/1.log, $E/2.log e, do Windows, $E/windows.log. Fotos: $FILAS/fotos/$(git rev-parse --short HEAD). O que mudou desde a última noite: git -C $CASA log --oneline ${velho:-$novo~10}..$novo
1. Leia a skill minha-vida-hermes (testes) e descubra a causa: defeito do app ou erro do teste. Abra a foto da falha antes de concluir.
2. Conserte em ramo próprio a partir de nativo, prove com ferramentas/bancada.sh mudanca e junte em nativo. NÃO publique app nem servidor.
3. Termine dizendo ao dono, sem termo técnico e em até cinco linhas: o que quebrou e em que tela, se isso já está no celular dele ou só no código novo, se já está consertado, e se falta o OK dele para publicar. Se era só erro do teste, diga em uma linha que o app está bom.
TXT
  elif [ $w = 2 ]; then cor=''; else cor=verde; fi
  [ -z "$cor" ] || { echo "$novo $cor" >"$E/ultima"; touch "$E/viva"; } # sem o Windows a noite não fecha: a próxima hora tenta de novo, e o que já passou no notebook não repete
  anota "fim: ${cor:-incompleta}, $((($(date +%s) - t0) / 60)) min${certas:+, falhou em: $(echo "$certas" | paste -sd';')}"; avisar
}
case "${1:-}" in
'') exec 7>"$E/trava"; flock -n 7 || { echo 'já está rodando'; exit 0; }; noite; exit ;;
instalar) cp "$CASA"/ferramentas/minha-vida-madrugada.{service,timer} "$HOME/.config/systemd/user/" && systemctl --user daemon-reload && systemctl --user enable -q --now minha-vida-madrugada.timer && touch "$E/viva" && systemctl --user list-timers minha-vida-madrugada.timer --no-pager | head -2 ;;
ver) tail -20 "$REG" ;;
*) sed -n '2,8p' "$0"; exit 2 ;;
esac
