#!/usr/bin/env bash
# Bancada do Controle: um Hermes inteiro numa pasta só dele (porta 8652), como serviço próprio, e um modelo de mentira (porta 8791), sem conta e sem gastar plano.
# Não toca em ~/.hermes nem no serviço de verdade. Não liga sozinha com o notebook: some no próximo reinício dele. Só liga; desligar é à mão, de um terminal fora do Hermes.
set -euo pipefail
AQUI="$(cd "$(dirname "$0")" && pwd)"; B="${MV_BANCADA:-$HOME/Android/bancada-controle}"; NODE="$HOME/servidor/node/bin/node"
mkdir -p "$B/casa"; CASA="$(realpath "$B/casa")"
# o Hermes dá a cada pasta um nome de serviço: hermes-gateway-<8 letras>. O sem sufixo é o dele.
U="hermes-gateway-$(printf %s "$CASA" | sha256sum | cut -c1-8)"; ARQ="$HOME/.config/systemd/user/$U.service"
[ -f "$CASA/config.yaml" ] || cat > "$CASA/config.yaml" <<'E'
model:
  default: falso-1
  provider: custom
  base_url: http://127.0.0.1:8791/v1
  api_key: chave-falsa-do-modelo-000
telemetry:
  enabled: false
plugins:
  enabled:
    - minha-vida-permissao
E
[ -f "$CASA/.env" ] || { (umask 077; printf 'API_SERVER_ENABLED=true\nAPI_SERVER_KEY=%s\nAPI_SERVER_HOST=127.0.0.1\nAPI_SERVER_PORT=8652\n' "$(openssl rand -hex 24)" > "$CASA/.env"); }
# o plugin da permissão, perguntando ao servidor de teste (porta 8799, bancada.mjs), nunca ao de verdade
mkdir -p "$CASA/plugins"; rm -rf "$CASA/plugins/minha-vida-permissao"; cp -r "$AQUI/../../hermes/minha-vida-permissao" "$CASA/plugins/"
echo 'MINHA_VIDA_AGENT_TOKEN=token-da-bancada-do-controle' > "$B/app.env"
systemctl --user is-active -q bancada-modelo || systemd-run --user --quiet --collect --unit=bancada-modelo "$NODE" "$AQUI/modelo-falso.mjs" 8791
H="$HOME/.hermes/hermes-agent/.hermes/bin/hermes"
cat > "$ARQ" <<E
[Unit]
Description=Bancada do Controle (Minha Vida): Hermes de teste, pode apagar
StartLimitIntervalSec=0

[Service]
Type=simple
ExecStart="$H" "gateway" "run"
WorkingDirectory=$CASA
Environment="PATH=$HOME/.hermes/tools/node-26.15.1-linux-x64/bin:$HOME/.local/bin:/usr/local/bin:/usr/bin:/bin"
Environment="HERMES_HOME=$CASA"
Environment="HERMES_SUPERVISED_CHILD=1"
Restart=always
RestartSec=5
RestartForceExitStatus=75
SuccessExitStatus=75
RestartPreventExitStatus=78
KillMode=mixed
KillSignal=SIGTERM
ExecStop=-"$H" "--run-module" "gateway.systemd_stop_mark"
TimeoutStopSec=70
E
# o Hermes reescreve o serviço do jeito dele ao ligar: o que é só da bancada fica num complemento, que ele não mexe
mkdir -p "$ARQ.d"; printf '[Service]\nEnvironment="MINHA_VIDA_LOCAL=http://127.0.0.1:8799"\nEnvironment="MINHA_VIDA_ENV=%s"\nMemoryMax=2G\n' "$B/app.env" > "$ARQ.d/bancada.conf"
systemctl --user daemon-reload; systemctl --user start "$U"
for _ in $(seq 120); do curl -fsS -m 2 http://127.0.0.1:8652/health >/dev/null 2>&1 && { echo "bancada no ar ($U)"; exit 0; }; sleep 1; done
echo "a bancada não respondeu: journalctl --user -u $U"; exit 1
