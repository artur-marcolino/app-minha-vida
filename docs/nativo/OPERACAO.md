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
| Node do serviço | `~/servidor/node` (separado do Node do Hermes, que muda de pasta) |
| Chave que assina o app | `~/servidor/minha-vida/chave/` e `android/assinatura.properties`. **Sem ela não dá para atualizar o app instalado.** |
| Cópias diárias (4h) | `~/backups/app-banco-*.sqlite` e `~/backups/app-arquivos/` |
| Android SDK e JDK | `~/Android` |

`MV_AGENDA=1` liga os horários automáticos (banco, ZZZ, avisos). Só um servidor pode estar com ela ligada: desde a virada é o notebook.

## Comandos

- Estado: `systemctl --user status minha-vida-app`, `journalctl --user -u minha-vida-app`, `curl 127.0.0.1:8795/saude`.
- Instalar a versão do repositório: `servidor/instalar.sh` (testa, troca, confere e volta sozinho se não responder).
- Voltar à mão: `ln -sfn ~/servidor/minha-vida/versoes/<commit> ~/servidor/minha-vida/atual` e reinicie o serviço.
- Publicar versão do app: suba `versionCode` e rode `ferramentas/publicar-app.sh`.
- Compilar e testar o app: `ferramentas/bancada.sh`.
- Publicar a porta de entrada: `npx wrangler deploy -c porta/wrangler.jsonc`.

## App de computador

- Instalar ou atualizar: `ferramentas/instalar-pc.sh` (vai para `~/.local/opt/minha-vida`, com atalho no menu). Tirar: `--remover`.
- Dados locais em `~/.local/share/minha-vida`. O `.deb` para outra máquina Linux: `./gradlew :desktop:packageDeb`.

## Cópia fora de casa

`servidor/fora.sh` roda dentro do backup das 4h. Guarda 60 dias do banco no KV `minha-vida-cofre` (id em `~/servidor/minha-vida/cofre.id`), sem cifra, na mesma conta onde o D1 já ficava. Os anexos de antes da virada seguem no KV `minha-vida-arquivos`.

Trazer de volta: `servidor/fora.sh --trazer <destino.sqlite> [AAAA-MM-DD]`.

## Virada (feita em 23/12/2026, 0h19)

`servidor/virada.sh` fez tudo num passo só: adiantou os anexos, publicou a porta no endereço de sempre, esperou o D1 parar de mudar, montou o banco final e ligou o notebook. Registro em `~/servidor/minha-vida/virada.log`; retrato final do D1 em `~/backups/d1-na-virada-20261223-0017.sql`.

**Voltar atrás:** em `app-minha-vida`, `npx wrangler versions deploy a487bca1-7e99-4a99-9608-eb14242b47b7@100% --name minha-vida -y` e `npx wrangler triggers deploy` põem o Worker antigo no ar, com o D1 e o KV como estavam na virada. Antes, pare o serviço (`systemctl --user stop minha-vida-app`). O que foi gravado depois só existe no notebook e nas cópias.
