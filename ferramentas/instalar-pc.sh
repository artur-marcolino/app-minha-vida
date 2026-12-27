#!/usr/bin/env bash
# Instala o app de computador só para este usuário, sem sudo: programa em ~/.local/opt/minha-vida e atalho no menu do Ubuntu.
# Os dados do app (~/.local/share/minha-vida) não são tocados. Para tirar: ferramentas/instalar-pc.sh --remover
set -euo pipefail
RAIZ="$(cd "$(dirname "$0")/.." && pwd)"; FIM="$HOME/.local/opt/minha-vida"; MENU="$HOME/.local/share/applications/minha-vida.desktop"
export JAVA_HOME="$HOME/Android/jdk" ANDROID_HOME="$HOME/Android/Sdk"
if [ "${1:-}" = --remover ]; then rm -rf "$FIM"; rm -f "$MENU"; echo "removido (os dados ficaram)"; exit 0; fi
cd "$RAIZ/android"
mkdir -p "$HOME/Android/filas"; exec 9>"$HOME/Android/filas/compilar"; flock 9
# MV_QUE=troca: as telas novas no lugar das de sempre, com os mesmos dados e a mesma conta. A volta é rodar isto da pasta do código antigo
./gradlew -q :nucleo:test :desktop:createDistributable $([ "${MV_QUE:-}" != troca ] || echo -Pmv.troca=1) 9>&-
flock -u 9
novo=desktop/build/compose/binaries/main/app/minha-vida; [ -x "$novo/bin/minha-vida" ] || { echo "o programa não foi gerado"; exit 1; }
mkdir -p "$(dirname "$FIM")" "$(dirname "$MENU")"
rm -rf "$FIM.novo"; cp -a "$novo" "$FIM.novo"; cp desktop/icone.png "$FIM.novo/icone.png"
# o programa aberto continua com os arquivos antigos até ser fechado
rm -rf "$FIM.antigo"; [ -d "$FIM" ] && mv "$FIM" "$FIM.antigo"; mv "$FIM.novo" "$FIM"; rm -rf "$FIM.antigo"
cat > "$MENU" <<EOF
[Desktop Entry]
Type=Application
Name=Minha Vida
Comment=Tarefas, agenda, finanças e a Rami
Exec="$FIM/bin/minha-vida"
Icon=$FIM/icone.png
Terminal=false
Categories=Office;
StartupWMClass=minha-vida-app-minhavida-PrincipalKt
EOF
desktop-file-validate "$MENU" 2>/dev/null || true
update-desktop-database "$(dirname "$MENU")" 2>/dev/null || true
echo "instalado em $FIM ($(du -sh "$FIM" | cut -f1))"
