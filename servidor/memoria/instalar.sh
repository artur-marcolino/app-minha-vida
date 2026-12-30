#!/usr/bin/env bash
# Põe no lugar a caixa de memória dos agentes, o vigia dela e o complemento do Hermes. Pode rodar de novo quantas vezes quiser.
# É um passo à parte: servidor/instalar.sh não chama. Fica fora da pasta da versão de propósito: voltar o app para uma versão antiga não desliga
# a proteção do notebook. Como tirar: docs/nativo/OPERACAO.md.
set -euo pipefail
AQUI="$(cd "$(dirname "$0")" && pwd)"; U="$HOME/.config/systemd/user"; P=minha-vida-memoria; PLUG="$HOME/.hermes/plugins/$P"
# O nome termina em "-": vale para todo escopo ou serviço que começa assim, também para os que o Hermes cria na hora.
ESCOPOS="hermes-fg- hermes-worker- run-"      # comando em primeiro plano, em segundo plano, systemd-run avulso
SERVICOS="run- vm- minha-vida-madrugada"      # systemd-run avulso, a VM do agente, a bateria da madrugada
por() { cmp -s "$1" "$2" || { mkdir -p "$(dirname "$2")"; cp "$1" "$2.novo"; mv "$2.novo" "$2"; mudou=1; }; }
mudou=''
por "$AQUI/agentes.slice" "$U/agentes.slice"
for x in $ESCOPOS; do por "$AQUI/caixa-escopo.conf" "$U/$x.scope.d/50-caixa.conf"; done
for x in $SERVICOS; do por "$AQUI/caixa-servico.conf" "$U/$x.service.d/50-caixa.conf"; done
por "$AQUI/$P.service" "$U/$P.service"; por "$AQUI/vigia.py" "$HOME/servidor/memoria/vigia.py"
por "$AQUI/com-trava" "$HOME/servidor/trava/com-trava"      # por onde os agentes abrem navegador e vídeo: espera a vez antes de abrir
[ -z "$mudou" ] || systemctl --user daemon-reload
systemctl --user enable -q $P.service
if [ -n "$mudou" ] || ! systemctl --user -q is-active $P.service; then systemctl --user restart $P.service; fi
mudou=''; por "$AQUI/../../hermes/$P/plugin.yaml" "$PLUG/plugin.yaml"; por "$AQUI/../../hermes/$P/__init__.py" "$PLUG/__init__.py"
[ -z "$mudou" ] || "$HOME/.local/bin/hermes" plugins enable $P >/dev/null
[ "$(systemctl --user show agentes.slice -p MemoryMax --value)" = 10737418240 ] && systemctl --user -q is-active $P.service && echo "memória: caixa de 10 GB e vigia no ar"
