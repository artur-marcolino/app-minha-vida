#!/usr/bin/env bash
# A reta final numa ordem só: número da versão, testes, APK assinado, ensaio e Windows, cada coisa assim que pode e o que dá ao mesmo tempo. Antes eram uns 25 passos à mão.
#   ferramentas/lancar.sh preparar [nome]   deixa tudo pronto e NÃO publica. nome: ex. 2.0.1 (sem ele, sobe o último número)
#                                           o celular fica pronto antes; o Windows continua no GitHub, sem segurar ninguém
#   ferramentas/lancar.sh publicar          só com o OK do dono para esta publicação: celular na hora, Windows e este computador quando o Windows passar
#   ferramentas/lancar.sh ver               em que pé está
#   MV_SEM_WINDOWS=1                        não manda ao GitHub (ex.: para medir)
# Não corta nada: publicar-app.sh continua recusando arquivo que não passou no ensaio, e o Windows só sai do instalador que passou.
# Servidor e web não saem daqui: se mudaram, vão ANTES do app (servidor/instalar.sh), e o "preparar" avisa.
set -uo pipefail; export LC_NUMERIC=C
AQUI="$(cd "$(dirname "$0")/.." && pwd)"; cd "$AQUI" || exit 1
FIM="${MV_APLICATIVO:-$HOME/servidor/minha-vida/dados/aplicativo}"; RAMO=$(git rev-parse --abbrev-ref HEAD); L="$HOME/Android/filas/lancar/$RAMO"; mkdir -p "$L"
APK="$AQUI/android/novo/build/outputs/apk/release/novo-release.apk"; T0=$(date +%s)
diz() { printf '%s  %3d s  %s\n' "$(date +%T)" "$(($(date +%s) - T0))" "$*" | tee -a "$L/passos.txt"; }
parar() { diz "PAREI: $*"; exit 1; }
publicado() { python3 -I -c "import json, sys; print(json.load(open(sys.argv[1]))[sys.argv[2]])" "$FIM/versao.json" "$1"; }
sem_emulador() { ( flock -n 8 || exit 0; "$HOME/Android/Sdk/platform-tools/adb" -s emulator-5580 emu kill; for _ in $(seq 20); do pgrep -x 'qemu-system-x86' || break; sleep 1; done ) 8>"$HOME/Android/filas/emulador" >/dev/null 2>&1; } # com o compilador não cabe na memória. Outro agente usando: não mexe
no_codigo() { sed -nE "s/.*versionCode = .*getOrElse\(\"([0-9]+)\"\).*/\1/p" android/novo/build.gradle.kts; }
nome_no_codigo() { sed -nE "s/.*versionName = .*getOrElse\(\"([0-9.]+)\"\).*/\1/p" android/novo/build.gradle.kts; }

preparar() {
  : >"$L/passos.txt"; rm -f "$L"/*.txt.saida
  case "$RAMO" in HEAD | main | nativo) parar "faça num ramo tirado de nativo, não em $RAMO" ;; esac
  [ -z "$(git status --porcelain)" ] || parar 'há mudanças fora do commit'
  [ -f android/assinatura.properties ] || parar 'falta android/assinatura.properties (docs/nativo/OPERACAO.md); apague a cópia no fim'
  local ar cod nome; ar=$(curl -fs -m 5 http://127.0.0.1:8795/saude | sed -nE 's/.*"versao":"([0-9a-f]+)".*/\1/p')
  if [ -n "$ar" ] && ! git diff --quiet "$ar" HEAD -- src public servidor migrations 2>/dev/null; then diz "ATENÇÃO: servidor ou web mudaram desde o que está no ar ($ar). Eles saem antes do app, por servidor/instalar.sh"; fi
  # 1. o número, uma vez para o conjunto. Os testes não o veem (android/novo/build.gradle.kts), então nada roda de novo por causa dele
  cod=$(($(publicado codigo) + 1)); nome="${1:-$(publicado nome | awk -F. '{print $1 "." $2 "." $3 + 1}')}"
  if [ "$(no_codigo)" -lt "$cod" ] || { [ $# -gt 0 ] && [ "$(nome_no_codigo)" != "$nome" ]; }; then
    sed -i -E "s/(versionCode = .*getOrElse\(\")[0-9]+\"/\1$cod\"/; s/(versionName = .*getOrElse\(\")[0-9.]+\"/\1$nome\"/" android/novo/build.gradle.kts
    sed -i -E "s/^(val versao = .*if \(troca\) .*mv\.versao\"\)\.getOrElse\(\")[0-9.]+(\"\) else .*)$/\1$nome\2/; s/^(val codigo = .*if \(troca\) .*mv\.codigo\"\)\.getOrElse\(\")[0-9]+(\"\) else .*)$/\1$cod\2/" android/desktop/build.gradle.kts
    [ "$(no_codigo) $(nome_no_codigo)" = "$cod $nome" ] && [ "$(grep -c "getOrElse(\"$nome\")\|getOrElse(\"$cod\")" android/desktop/build.gradle.kts)" = 2 ] || { git checkout -q -- android; parar 'não achei onde trocar o número nos dois build.gradle.kts'; }
    git commit -qam "Versão $nome (código $cod)" -m 'Co-authored-by: Rami <372470536+rami-dan10@users.noreply.github.com>' || parar 'o commit da versão não saiu'
  fi
  nome=$(nome_no_codigo); cod=$(no_codigo); diz "versão $nome (código $cod), commit $(git rev-parse --short HEAD)"
  # 2. o rapido neste commit: o que não mudou vem guardado
  sem_emulador
  MV_NOTA="lancar $nome" ferramentas/bancada.sh rapido >"$L/rapido.txt" 2>&1 || { tail -25 "$L/rapido.txt"; parar 'o rapido falhou'; }; diz "$(tail -1 "$L/rapido.txt")"
  # 3. o Windows vai para o GitHub e fica lá
  if [ -z "${MV_SEM_WINDOWS:-}" ]; then
    ferramentas/enviar.sh rapido >"$L/envio.txt" 2>&1 || { tail -8 "$L/envio.txt"; parar 'o envio ao GitHub foi barrado: leia acima antes de tentar de novo'; }
    setsid nohup bash -c 'ferramentas/enviar.sh esperar >"$0/windows.txt" 2>&1; echo $? >"$0/windows.txt.saida"' "$L" >/dev/null 2>&1 &
    diz 'Windows: enviado, rodando no GitHub'
  fi
  # 4. o arquivo assinado e o ensaio dele. publicar-app.sh desliga o compilador antes do emulador: juntos não cabem na memória
  ferramentas/publicar-app.sh --so-gerar >"$L/apk.txt" 2>&1 || { tail -25 "$L/apk.txt"; parar 'o APK assinado não saiu'; }; diz "$(tail -1 "$L/apk.txt")"
  if grep "^$(sha256sum "$APK" | cut -d' ' -f1)" "$HOME/Android/filas/ensaiados.txt" >/dev/null 2>&1; then diz 'ensaio: este mesmo arquivo já passou'
  else ferramentas/ensaio-atualizacao.sh 12 '' "$APK" >"$L/ensaio.txt" 2>&1 || { grep -E '^FALHA|^FIM' "$L/ensaio.txt" | head; tail -5 "$L/ensaio.txt"; parar "o ensaio falhou: $L/ensaio.txt"; }; diz "ensaio: $(grep -E '^FIM' "$L/ensaio.txt" | tail -1)"; fi
  sem_emulador
  sha256sum "$APK" | cut -d' ' -f1 >"$L/pronto"; git rev-parse HEAD >>"$L/pronto"
  diz "CELULAR PRONTO: $nome (código $cod). Nada foi publicado: com o OK do dono, ferramentas/lancar.sh publicar"
}

publicar() {
  [ -f "$L/pronto" ] || parar 'rode antes o preparar'
  [ "$(sed -n 1p "$L/pronto")" = "$(sha256sum "$APK" | cut -d' ' -f1)" ] && [ "$(sed -n 2p "$L/pronto")" = "$(git rev-parse HEAD)" ] || parar 'o arquivo ou o commit mudaram depois do preparar: rode-o de novo'
  local cod nome m; nome=$(nome_no_codigo); cod=$(no_codigo)
  ferramentas/publicar-app.sh >"$L/publicar.txt" 2>&1 || { tail -8 "$L/publicar.txt"; parar 'o celular não foi publicado'; }
  [ "$(publicado codigo) $(publicado sha256)" = "$cod $(sed -n 1p "$L/pronto")" ] || parar 'o que ficou publicado não é o arquivo ensaiado'
  diz "celular: $nome no ar, o mesmo arquivo do ensaio"
  [ -z "${MV_SEM_WINDOWS:-}" ] || { diz 'Windows e este computador: pulados (MV_SEM_WINDOWS)'; return 0; }
  for _ in $(seq 180); do [ -f "$L/windows.txt.saida" ] && break; sleep 10; done
  [ "$(cat "$L/windows.txt.saida" 2>/dev/null)" = 0 ] || { cut -c1-240 "$L/windows.txt" 2>/dev/null; parar 'o Windows não passou: o celular já saiu, o computador fica na versão anterior'; }
  m=$(sed -nE 's/^windows rápido ([0-9]+): success.*/\1/p' "$L/windows.txt" | tail -1); rm -rf "$L/msi"; mkdir "$L/msi"
  gh run download "$m" -R "$(git remote get-url origin | sed -E 's#.*github\.com[:/]##;s#\.git$##')" -n instalador -D "$L/msi" || parar "o instalador da rodada $m não baixou"
  ferramentas/publicar-windows.sh "$L"/msi/*.msi "$cod" "$nome" || parar 'o instalador do Windows não foi publicado'; diz "Windows: $nome no ar"
  ferramentas/instalar-pc.sh >"$L/pc.txt" 2>&1 || { tail -5 "$L/pc.txt"; parar 'este computador ficou na versão anterior'; }; diz "este computador: $(tail -1 "$L/pc.txt")"
}

case "${1:-}" in
preparar) shift; preparar "$@" ;;
publicar) publicar ;;
ver) cat "$L/passos.txt" 2>/dev/null || echo 'nada em andamento neste ramo'; [ ! -f "$L/windows.txt" ] || cut -c1-240 "$L/windows.txt" ;;
*) sed -n '2,9p' "$0"; exit 2 ;;
esac
