# Operação: app nativo e servidor no notebook

```
celular (app Android) ─┐
app do PC e navegador ─┴─ https://minha-vida.minha-vida-app.workers.dev
                            porta/porta.js (Worker, não guarda nada)
                              └ Workers VPC "minha-vida-casa" → túnel minha-vida-tunel
                                  └ 127.0.0.1:8795  minha-vida-app.service  (servidor/index.mjs → src/worker.js)
                                       └ ~/servidor/minha-vida/dados: banco.sqlite, arquivos/, aplicativo/
```

## Onde fica cada coisa no notebook

| O quê | Onde |
|---|---|
| Programa em uso | `~/servidor/minha-vida/atual` → `versoes/<commit>` |
| Banco e anexos | `~/servidor/minha-vida/dados` |
| Segredos | `~/servidor/minha-vida/ambiente.env` (600, nunca imprimir) |
| Ditado (Python, modelo) | `~/servidor/ditado`; refaz com `servidor/ditado/preparar.sh` |
| Node do serviço | `~/servidor/node` (separado do Node do Hermes, que muda de pasta) |
| Chave que assina o app | `~/servidor/minha-vida/chave/` e `android/assinatura.properties`. **Sem ela não dá para atualizar o app instalado.** |
| Cópias diárias (4h) | `~/backups/app-banco-*.sqlite` e `~/backups/app-arquivos/` |
| Android SDK e JDK | `~/Android` |

`MV_AGENDA=1` liga os horários automáticos (banco, ZZZ, avisos). Só um servidor pode estar com ela ligada: desde a virada é o notebook.

## Comandos

- Estado: `systemctl --user status minha-vida-app`, `journalctl --user -u minha-vida-app`, `curl 127.0.0.1:8795/saude`.
- Instalar a versão do repositório: `servidor/instalar.sh` (testa, troca, confere e volta sozinho se não responder).
- Voltar à mão: `ln -sfn ~/servidor/minha-vida/versoes/<commit> ~/servidor/minha-vida/atual` e reinicie o serviço.
- Ensaio antes de publicar o app (uns 3 min): `ferramentas/ensaio-atualizacao.sh [11|12]`. O APK assinado entra por cima do publicado, no emulador, sem tocar nos dados do dono.
- Publicar versão do app: suba `versionCode` e rode `ferramentas/publicar-app.sh`.
- Voltar o app: o Android não instala versão menor por cima. Publique o código anterior com `versionCode` maior.
- Compilar e testar o app: `ferramentas/bancada.sh`.
- Bateria da madrugada: `ferramentas/madrugada.sh ver` mostra as últimas noites; `systemctl --user disable --now minha-vida-madrugada.timer` desliga. O timer roda o arquivo desta pasta principal.
- Publicar a porta de entrada: `npx wrangler deploy -c porta/wrangler.jsonc`.

## Ditado (fala vira texto)

```
microfone → app (dados/Ditado.kt, regras em nucleo/Ditado.kt) → POST /api/ditado/<sessão> (login, src/ditado.js) → 127.0.0.1:8798 (servidor/ditado/motor.py, Parakeet)
```

- O som vai aos pedaços, só até o notebook, e fica só na memória. Nada vai para o banco, os anexos, o registro ou outra empresa.
- `minha-vida-ditado.socket` fica aberto e quase não gasta memória. O primeiro pedido carrega o modelo (1,5 a 4 s, cerca de 1 GB); 5 minutos sem uso, o programa sai. `servidor/instalar.sh` instala os dois.
- Estado: `systemctl --user status minha-vida-ditado.socket minha-vida-ditado`, `curl 127.0.0.1:8798/saude` (isso liga o programa, não o modelo).
- Palavras que ele sempre entende errado: `servidor/ditado/palavras.json` (escrito → certo). Vale na próxima vez que o programa ligar.
- Testes: `tools/test/ditado*` (rota e motor), `DitadoTest` no núcleo (texto e fila) e no computador (do botão ao texto), `ferramentas/roteiros/ditado.py` (emulador, com um reconhecedor de mentira; `MV_DITADO=<porta>` usa o de verdade).

### Conversa por voz (só no Android)

- Modo Celular: o notebook não ouve nada, só recebe o texto. Modo Notebook: usa o mesmo reconhecedor do ditado, só enquanto há voz.
- Provar: `ferramentas/voz/preparar.sh` (uma vez; vozes sintéticas em `~/Android/voz`) e `MV_ANDROID=voz MV_DITADO=8798 ferramentas/bancada.sh usar python3 ferramentas/roteiros/voz.py`. `MV_SO=gasto` mede o processador do notebook, `MV_SO=pontas` o acerto do reconhecedor do aparelho. Medidas em `~/Android/filas/voz-medidas.jsonl`.
- Tempo de cada passo no app de teste: `adb logcat -s Voz:I`.

## Memória do notebook (agentes)
Em 26/12/2026 o notebook ficou sem memória e travou 20 minutos. Regra dele: demorar mais, tudo bem; travar, nunca.

- **Fila** (servidor, `src/una.js`): até 3 agentes, e nenhum começa com menos de 4 GB disponíveis. Agente retomado (`corrigir` em parado, falhou ou pronto) entra na mesma fila; o texto fica em `hermes_trabalhos.retomar` até ser entregue. Correção em quem está rodando chega na hora. Quem espera começa sozinho (a cada consulta e a cada minuto).
- **Caixa** (`servidor/memoria`, passo à parte: `servidor/memoria/instalar.sh`): `agentes.slice` com 10 GB, e complementos do systemd que fazem `hermes-fg-*`, `hermes-worker-*`, `run-*`, a VM e a madrugada nascerem nela. Não precisa reiniciar o Hermes.
- **Vigia** (`servidor/memoria/vigia.py`, serviço `minha-vida-memoria`, confere a cada segundo): puxa para a caixa o que escapa (Chrome de agente, `execute_code`, servidores MCP, serviço avulso), fecha navegador esquecido e age na memória baixa: abaixo de 1500 MB manda para o disco a memória parada da caixa; abaixo de 900 congela o agente que mais pesa, um por vez; solta quando há 1500 de volta (já contando o que ele vai trazer do disco); abaixo de 350, com tudo pausado, encerra o maior.
- **Complemento do Hermes** (`hermes/minha-vida-memoria`): comando congelado com prazo passa para segundo plano, em vez de ser encerrado pelo prazo.
- Aviso: `POST /api/agente/memoria`, uma mensagem por episódio na conversa do agente pausado. É ela que vira a notificação.
- Ver: `journalctl --user -u minha-vida-memoria`, `systemd-cgls --user -u agentes.slice`, `systemctl --user show agentes.slice -p MemoryCurrent,MemoryMax`.
- Tirar a caixa e o vigia: `systemctl --user disable --now minha-vida-memoria`, remover `50-caixa.conf` das pastas `*.scope.d` e `*.service.d` e `agentes.slice` em `~/.config/systemd/user`, `systemctl --user daemon-reload` e `hermes plugins disable minha-vida-memoria`.
- Provas: `python3 -I tools/test/memoria_vigia_test.py` (processos de verdade, fatia própria de 1 GB) e, com o Python do Hermes, `tools/test/memoria_plugin_test.py`. Rode a segunda depois de atualizar o Hermes: ela usa o código dele.
- Limites conhecidos: `execute_code` e `browser_exec` têm prazo e não passam para segundo plano; por isso só são pausados se passarem de 1 GB. Script que mede tempo pelo relógio pode reclamar de demora ao voltar de uma pausa.

## Uma Rami só (RAMI_UNA)

- `servidor/rami.sh ligar`: Rami única com agentes. Põe o plugin `minha-vida-permissao` no Hermes, escreve `RAMI_UNA` e `MV_FICHA` no `ambiente.env` e reinicia o servidor do app (o Hermes não reinicia).
- `servidor/rami.sh voltar`: Rami e Hermes separados, como antes. `servidor/rami.sh voltar bde2d4dffd` volta também a versão do servidor de antes da unificação. Conversas novas continuam lá.
- `servidor/rami.sh estado`. Ensaio fora do ar pelas variáveis no topo do arquivo.
- Cópia de tudo de antes: tag `antes-unificar-20261223` e `~/backups/antes-unificar-20261223`.

Como funciona (`src/una.js`): a Rami é a sessão da conversa no perfil principal do Hermes. Cada agente é uma linha em `hermes_trabalhos` e uma sessão própria. A permissão mora em `hermes_conv.modo`; o plugin pergunta em `/api/agente/permissao` antes de cada ação, então a troca vale na ação seguinte, também para agentes rodando. O perfil `rami` fica parado, só com a ficha do dono e as falas antigas, que entram como contexto.

## App de computador

- Instalar ou atualizar: `ferramentas/instalar-pc.sh` (vai para `~/.local/opt/minha-vida`, com atalho no menu). Tirar: `--remover`.
- Dados locais em `~/.local/share/minha-vida`. O `.deb` para outra máquina Linux: `ferramentas/bancada.sh compilar :desktop:packageDeb`.
- Windows: `docs/nativo/WINDOWS.md` (instalar, pastas, gerar o `.msi` pelo GitHub e publicar a atualização).

## Cópia fora de casa

`servidor/fora.sh` roda dentro do backup das 4h. Guarda 60 dias do banco no KV `minha-vida-cofre` (id em `~/servidor/minha-vida/cofre.id`), sem cifra, na mesma conta onde o D1 já ficava. Os anexos de antes da virada seguem no KV `minha-vida-arquivos`.

Trazer de volta: `servidor/fora.sh --trazer <destino.sqlite> [AAAA-MM-DD]`.

## Virada (feita em 23/12/2026, 0h19)

`servidor/virada.sh` fez tudo num passo só: adiantou os anexos, publicou a porta no endereço de sempre, esperou o D1 parar de mudar, montou o banco final e ligou o notebook. Registro em `~/servidor/minha-vida/virada.log`; retrato final do D1 em `~/backups/d1-na-virada-20261223-0017.sql`.

**Voltar atrás:** em `app-minha-vida`, `npx wrangler versions deploy a487bca1-7e99-4a99-9608-eb14242b47b7@100% --name minha-vida -y` e `npx wrangler triggers deploy` põem o Worker antigo no ar, com o D1 e o KV como estavam na virada. Antes, pare o serviço (`systemctl --user stop minha-vida-app`). O que foi gravado depois só existe no notebook e nas cópias.
