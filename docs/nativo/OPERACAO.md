# Operação: app nativo e servidor no notebook

```
celular (app Android) ─┐
navegador (PC) ────────┴─ https://minha-vida.minha-vida-app.workers.dev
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

`MV_AGENDA=1` liga os horários automáticos (banco, ZZZ, avisos). Só um servidor pode estar com ela ligada: antes da virada é a Cloudflare.

## Comandos

- Estado: `systemctl --user status minha-vida-app`, `journalctl --user -u minha-vida-app`, `curl 127.0.0.1:8795/saude`.
- Instalar a versão do repositório: `servidor/instalar.sh` (testa, troca, confere e volta sozinho se não responder).
- Voltar à mão: `ln -sfn ~/servidor/minha-vida/versoes/<commit> ~/servidor/minha-vida/atual` e reinicie o serviço.
- Publicar versão do app: suba `versionCode` e rode `ferramentas/publicar-app.sh`.
- Compilar e testar o app: `ferramentas/bancada.sh`.
- Publicar a porta de entrada: `npx wrangler deploy -c porta/wrangler.jsonc`.

## Virada (uma vez)

1. Segredos que só existem na Cloudflare entram no `ambiente.env`: `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET`, `PLUGGY_CLIENT_ID`, `PLUGGY_CLIENT_SECRET`, `PLUGGY_ITEM_IDS`, `HOOK_SECRET`, `HOYOLAB_LTUID`, `HOYOLAB_LTOKEN`, `ZZZ_UID`.
2. Publique a porta com o nome `minha-vida` só depois do passo 5; até lá o app antigo segue gravando no D1.
3. Pare o serviço e guarde a pasta `dados` de ensaio com outro nome.
4. Exporte o D1 e monte o banco: `node servidor/trazer.mjs banco <sql> ~/servidor/minha-vida/dados`; depois `trazer.mjs arquivos`.
5. Ligue `MV_AGENDA="1"`, inicie o serviço, publique a porta. Confira se o D1 não mudou entre a exportação e a troca (`SELECT mod, rev FROM docs`); se mudou, repita a exportação.
6. Aponte `MINHA_VIDA_URL` dos scripts do Hermes para `http://127.0.0.1:8795`.

**Voltar atrás:** `npx wrangler rollback --name minha-vida` põe o Worker antigo no ar, com o D1 e o KV como estavam na hora da virada. O que foi gravado depois só existe no notebook.
