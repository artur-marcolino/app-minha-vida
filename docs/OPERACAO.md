# Operação

Tudo o que é preciso para manter, publicar, testar e, se for o caso, remontar o app do zero.

## Serviços e contas

| Serviço | Para quê | Onde |
|---|---|---|
| **Cloudflare** | Worker `minha-vida`, banco D1 `minha-vida`, cron, logs | dash.cloudflare.com → Workers & Pages. O endereço `minha-vida.minha-vida-app.workers.dev` usa o subdomínio `minha-vida-app` da conta. |
| **Google Cloud** | Login (OAuth) e a API do Google Agenda | Projeto `minha-vida-516822`: APIs e serviços → Credenciais / Tela de consentimento. |
| **Pluggy** | Open Finance, somente leitura | dashboard.pluggy.ai (Application com Client ID e Secret, e os webhooks); meu.pluggy.ai (a conexão com o banco, o *item*). |
| **BrasilAPI / Banco Central** | CDI, Selic, IPCA, Boletim Focus | Públicas, sem conta. |
| **GitHub** | Este repositório (privado) | github.com/artur-marcolino/app-minha-vida |

Todas as contas são do dono do app. Quem assumir a manutenção precisa de acesso à conta Cloudflare (ou de um token de API com permissão de Workers e D1). Para mexer no login, precisa também do projeto Google.

## Segredos

Nenhum segredo fica no código nem no git.

- **Na nuvem:** são *secrets* do Worker.
- **No computador:** ficam em `.dev.vars` (modelo em `.dev.vars.example`).
- **Cópias de referência no PC do dono:** ficam em `secrets/` (fora do git): `google.json`, `hook-secret.txt` e `endereco-aviso-pluggy.txt`.

| Nome | O que é | De onde vem |
|---|---|---|
| `GOOGLE_CLIENT_ID` | Id do cliente OAuth (não é secreto, mas fica junto) | Google Cloud → Credenciais → cliente OAuth "Aplicativo da Web" |
| `GOOGLE_CLIENT_SECRET` | Segredo do cliente OAuth | Mesmo lugar (dá para gerar um novo e desativar o antigo) |
| `PLUGGY_CLIENT_ID` | Id da Application na Pluggy | dashboard.pluggy.ai → Applications |
| `PLUGGY_CLIENT_SECRET` | Segredo da Application | Mesmo lugar |
| `PLUGGY_ITEM_IDS` | Id(s) da conexão com o banco, separados por vírgula | Meu Pluggy / dashboard, na conexão |
| `HOOK_SECRET` | Parte secreta do endereço de aviso `/hooks/pluggy/<HOOK_SECRET>` | Gerado por nós: 20 a 200 caracteres `A-Z a-z 0-9 _ -` |
| `DEV_LOGIN` | `1` libera `/auth/dev` em localhost | **Só no `.dev.vars`. Nunca na nuvem.** |
| `PLUGGY_API` | (opcional) outro endereço da API | Padrão `https://api.pluggy.ai` |
| `HOYOLAB_LTUID` | ID da conta HoYoLAB (`ltuid_v2`) para sincronizar o ZZZ | Cookies de `hoyolab.com` (DevTools → Application → Cookies) |
| `HOYOLAB_LTOKEN` | Token de sessão HoYoLAB (`ltoken_v2`) — trate como senha | Mesmo lugar (trocar quando expirar) |
| `ZZZ_UID` | Sua UID de Zenless Zone Zero (10 dígitos global) | Perfil dentro do jogo ou Battle Chronicle |
| `TOKEN_ENC_KEY` | (opcional, recomendado) chave que cifra os tokens do Google no D1 (AES-256-GCM) | Gerada por você, aleatória (veja o comando abaixo da tabela). Se for trocada ou apagada, basta conectar a agenda de novo |
| `OWNER_EMAIL` | (opcional) único e-mail que pode virar dono numa instalação nova | O seu e-mail Google. Só importa antes do primeiro login: depois a linha `owner` já existe |
| `HERMES_KEY` | Chave do servidor de API do Hermes (o Worker usa para falar com ele) | `API_SERVER_KEY` no `.env` do Hermes (`%LOCALAPPDATA%\hermes\.env`) |
| `RAMI_KEY` | Chave do perfil `rami` do Hermes, que atende primeiro. Sem ela, as mensagens vão direto ao Hermes | `API_SERVER_KEY` em `~/.hermes/profiles/rami/.env` |
| `RAMI_DONO` | Resumo curto sobre o dono, mandado à Rami (fora do código porque o repositório é público) | texto livre, até 800 letras |
| `AGENT_TOKEN` | Token com que o computador manda dados ao app (`/api/agente/*`) | `MINHA_VIDA_AGENT_TOKEN` no `.env` do Hermes |
| `HERMES_URL` | `http://127.0.0.1:8642`: no computador, o Worker vai direto ao Hermes | **Só no `.dev.vars`.** Na nuvem o Worker usa o binding `HERMES` (Workers VPC) |

**Enviar as chaves do Hermes** sem que apareçam na tela (Git Bash):

```bash
E="$LOCALAPPDATA/hermes/.env"
grep '^API_SERVER_KEY=' "$E" | cut -d= -f2- | tr -d '\r\n' | npx wrangler secret put HERMES_KEY
grep '^MINHA_VIDA_AGENT_TOKEN=' "$E" | cut -d= -f2- | tr -d '\r\n' | npx wrangler secret put AGENT_TOKEN
```

**Criar a `TOKEN_ENC_KEY`** sem que a chave apareça na tela (gera 48 bytes aleatórios e manda direto para a Cloudflare):

```powershell
$b=New-Object byte[] 48; [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($b); [Convert]::ToBase64String($b) | npx wrangler secret put TOKEN_ENC_KEY
```

**Ver quais existem na nuvem** (mostra só os nomes):

```powershell
npx wrangler secret list
```

**Criar ou trocar um** (o valor é pedido no terminal e não aparece no histórico):

```powershell
npx wrangler secret put GOOGLE_CLIENT_SECRET
```

### Trocar um segredo (rotação)

- **Google:**
  1. Gere um novo segredo no cliente OAuth.
  2. Grave-o com `wrangler secret put GOOGLE_CLIENT_SECRET` e atualize o `.dev.vars`.
  3. Desative o segredo antigo no Google.
  - As sessões continuam valendo. O refresh token da agenda continua válido, porque é do mesmo cliente.
- **Pluggy:**
  1. Gere um novo segredo na Application.
  2. Grave-o com `wrangler secret put PLUGGY_CLIENT_SECRET` e atualize o `.dev.vars`.
  3. Atualize também o `extras/pluggy-mcp/config.env`, se o servidor local ainda for usado.
- **`HOOK_SECRET`:**
  1. Gere um valor aleatório novo.
  2. Grave-o com `wrangler secret put HOOK_SECRET`.
  3. **No dashboard da Pluggy, troque o endereço dos 3 webhooks** (`item/updated`, `transactions/created`, `item/error`) para `https://minha-vida.minha-vida-app.workers.dev/hooks/pluggy/<novo>`.
  4. Atualize `secrets/hook-secret.txt` e `secrets/endereco-aviso-pluggy.txt`.
  - A API da Pluggy recusou (403) gerenciar webhooks por código para esta Application, então a troca é feita à mão no dashboard.
- **Derrubar todos os aparelhos conectados:** `DELETE FROM sessions` (veja [Consultas úteis](DADOS.md#tabelas-do-d1)).

## Desenvolvimento no computador

1. Instale as dependências:

```powershell
npm install
```

2. Crie o `.dev.vars` a partir do modelo. Para testar sem Google, basta `DEV_LOGIN=1`; para testar o banco, preencha também os campos `PLUGGY_*`.

```powershell
copy .dev.vars.example .dev.vars
```

3. Crie as tabelas no banco local (fica em `.wrangler/`):

```powershell
npx wrangler d1 migrations apply minha-vida --local
```

4. Rode o servidor (faz o build e roda o wrangler em http://127.0.0.1:8787):

```powershell
npm run dev
```

5. Entre em http://127.0.0.1:8787/auth/dev.
6. A cada mudança em `src/client/` ou `src/shared/`, rode `npm run build` e recarregue a página. O wrangler recarrega os arquivos de `src/` (Worker) sozinho.

**Dicas:**
- **Service worker atrapalhando:** no DevTools, em Application → Service Workers, marque "Bypass for network", ou teste numa janela anônima.
- **Porta 8787 ocupada por um `wrangler dev` antigo**, possivelmente com variáveis velhas: feche o processo antes.

```powershell
Get-NetTCPConnection -LocalPort 8787 -ErrorAction SilentlyContinue | ForEach-Object { Stop-Process -Id $_.OwningProcess }
```

- **Login com Google no local:** o endereço `http://127.0.0.1:8787/auth/callback` precisa estar cadastrado como URI de redirecionamento no cliente OAuth. Para o dia a dia, o `/auth/dev` basta.
- **Banco de teste:** é separado do da nuvem. Para começar do zero, apague `.wrangler/state` e rode as migrações de novo.

## Publicar

> **Servidor antigo.** Desde 23/12/2026 o servidor, o banco e os arquivos ficam no notebook, e publicar é com `servidor/instalar.sh`, no ramo `nativo` (guia: `docs/nativo/OPERACAO.md`). O `npm run deploy` está desligado, e `npx wrangler deploy`, `npx wrangler rollback` ou migração com `--remote` na raiz mexeriam no servidor antigo e no banco congelado: não rode.

**Checklist:**

1. As mudanças estão em `src/client/`, `src/shared/` e/ou `src/*.js`, e não em `dist/`.
2. Suba a versão do service worker em `public/sw.js`: `const V = 'mv-v20'` → `'mv-v21'`.
3. Faça o commit e rode `servidor/instalar.sh`: ele testa, instala, confere a versão que respondeu e volta sozinho se algo falhar.
4. Confira no ar:
   - abra https://minha-vida.minha-vida-app.workers.dev;
   - na primeira visita depois da publicação, o service worker novo entra e o app atualiza na próxima abertura.
5. Se mudou o esquema do banco:
   - crie `migrations/000N_nome.sql`;
   - teste numa cópia; no notebook, o servidor aplica a migração ao iniciar.
6. Envie o ramo ao GitHub.

**Voltar uma versão:** está em `docs/nativo/OPERACAO.md`. O banco não volta junto: se a versão nova gravou dados num formato novo, confira antes.

## Testes

### Conferência rápida (sempre)

```powershell
npm run build
```

```powershell
npm run check
```

O `check` confere `dist/index.html` (sem `<script>`/`<style>` inline), os arquivos em `dist/assets/` (sintaxe e sem `on*=`), `sw.js`, `src/*.js`, ausência de `U+FFFD` e os tipos em TypeScript estrito (`tsc --noEmit`).

### Testes de unidade (sempre; entram na instalação)

```powershell
npm test
```

Ficam em `tools/test/` e usam o `node:test` do próprio Node, sem dependências:
- `merge3.test.mjs`: o merge de 3 vias compartilhado (`src/shared/merge3.ts`);
- `bank.test.mjs`: pareamento de transferências (`pairTransfers` em `src/shared/categorias.ts`);
- `pluggy.test.mjs`: `syncBank` contra uma Pluggy simulada (chamadas em paralelo, uma chave só, ordem das contas, falha nas faturas mantém as antigas);
- `taxas.test.mjs`: taxas incompletas usam o último valor bom e ficam 1 h no cache;
- `zzz.test.mjs`: importação de sinais por authkey (orçamento de chamadas, salto sobre o trecho já salvo, cursores intactos);
- `importar.test.mjs`: leitura de valores e CSV de extrato (`num` e `splitCSV` de `src/client/app/dialogos.js`);
- `worker.test.mjs`: proteções do Worker (origem, sair por POST, cookie malformado, criptografia de tokens, sincronização delta `x-have`);
- `store.test.mjs`: persistência D1 com SQLite real (`node:sqlite`) e migrações `0001..0003` (migração transparente de blobs legados, diff incremental, conflito OCC 409, envio >2 MB e fallback);
- `fsrs.test.mjs`: gradiente analítico (`fGrad`) conferido por diferenças finitas nos 19 pesos, `pSplit` e otimização Adam (`fOptSync`).

O `servidor/instalar.sh` roda os testes antes de instalar; se algum falhar, nada vai para o ar. O GitHub Actions (`.github/workflows/verificar.yml`, Node 24) roda o mesmo a cada push.

### Ponta a ponta com navegador (Estudos)

`tools/dev/` tem as ferramentas usadas nos testes:
- `cdp.mjs`: um driver mínimo do DevTools Protocol;
- `gen-data.cjs`: 900 cards simulados, 2 baralhos e 120 dias de histórico;
- `teste-estudos.mjs`: um roteiro que passa por estatísticas, ajuste do FSRS, escrever a resposta, desfazer, recomeçar e a tela de celular.
- `teste-zzz.mjs`: roteiro completo do hub ZZZ (catálogo, edição de agentes/discos/motores, equipes/sinergia/rotina de farm para Tarefas, planejador de tiros, relatório, quadro em Hoje, Ctrl K e celular 390 px). Espera um banco local sem dados da HoYoLAB.
- `teste-p0.mjs`: as correções P0 da revisão técnica (id/cor maliciosos, rótulo escapado, conta fixa leva os lançamentos, imagem quebrada do ZZZ, save recusado com aviso, sair por POST). Substitui baralhos, contas fixas e lançamentos do banco **local**.
- `teste-p1.mjs`: a fase P1 (migração do localStorage para o IndexedDB, sincronização delta, busca sem recriar o campo, nenhuma violação de CSP, cache de imagens do service worker, "Sair de todos os aparelhos"). Encerra a sessão local no fim.
- `teste-chat-celular.mjs`: chat da Rami no celular com API simulada (não toca em dados reais): ordem e toque das abas dentro da conversa, Voltar, teclado simulado de três jeitos (VirtualKeyboard, janela que encolhe, só a área visível), rascunho longo e envio com o teclado aberto. `node tools/dev/teste-chat-celular.mjs 360,390,1366`, com `ESTELA_URL` apontando para o dist servido;
- `teste-hermes.mjs`: a aba Hermes com o Hermes de verdade (precisa de `HERMES_URL`, `HERMES_KEY` e `AGENT_TOKEN` no `.dev.vars` e do Hermes rodando no computador): painel de uso dos planos, status online, conversa nova com resposta ao vivo, cartão de mudança feita pelo agente, tarefa aparecendo na aba Tarefas, histórico após recarregar, cartão "Planos de IA" na tela Hoje, celular 390 px, CSP e console. Cria uma tarefa e conversas no banco **local**.
- `teste-hermes-retomar.mjs`: resposta duplicada e erro falso: recarrega a página e troca de aba no meio de uma resposta com ferramentas, derruba a internet do navegador e volta; a tela tem de bater com o servidor (uma bolha, nada repetido, sem erro).
- `teste-hermes-fila.mjs`: bloco Trabalhando com etapas, duas mensagens na fila, tirar uma, fechar e abrir o app no meio, lista com Trabalhando, segunda respondida sozinha e nada repetido.
- `teste-hermes-voz.mjs`: mensagem de voz com microfone falso (Edge com `--use-fake-device-for-media-stream --use-fake-ui-for-media-stream --use-file-for-fake-audio-capture=<wav>`), transcrição, título, leitura automática e renovação na faixa de uso. O `minha_vida.py` do Hermes precisa apontar para o servidor local durante o teste (`MINHA_VIDA_URL` no `.env` do Hermes; volte depois).
- `teste-hermes-modelos.mjs`: chip e sheet de modelos, regras do Gemini, a resposta seguinte vindo do Haiku, e volta ao padrão.
- `teste-arquivos.mjs`: arquivos no chat do Hermes (mesmos requisitos do anterior; antes, `npx wrangler d1 migrations apply minha-vida --local`): anexar imagem e .md pelo clipe, arquivos mandados pela rota do agente, resposta do Hermes com marcadores virando cartões, visualizador (markdown com tabela, CSV, imagem no celular), Esc e Voltar fechando, lista de arquivos, recarregar, CSP e console. Cria conversas e arquivos só no local.
- `teste-zzz-sync.mjs`: sincroniza o banco local com a conta real da HoYoLAB (segredos do `.dev.vars`) e confere tudo o que vem da conta: banners, eventos, temporadas, Bangboos, motores do histórico, bateria e diárias, planejador sem campos manuais, formulário de equipe com ★, agente travado e celular 390 px.

1. Gere os dados simulados:

```powershell
node tools/dev/gen-data.cjs
```

2. Em outro terminal, rode o servidor local com `DEV_LOGIN=1`:

```powershell
npm run dev
```

3. Abra o Edge sem janela, com um perfil descartável. `--disable-extensions --disable-sync` são obrigatórios: sem eles, o Edge entra na conta Microsoft do PC e sincroniza as extensões do dono para o perfil de teste.

```powershell
& "C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe" --headless=new --remote-debugging-port=9333 --user-data-dir="$PWD\tools\dev\edge-perfil" --no-first-run --disable-extensions --disable-sync --disable-gpu --hide-scrollbars about:blank
```

4. Rode o roteiro. Ele **substitui** os baralhos, cards e histórico do banco **local**. As capturas vão para `tools/dev/shots/`.

```powershell
node tools/dev/teste-estudos.mjs
```

5. No fim, feche o Edge e apague o perfil:

```powershell
Get-CimInstance Win32_Process -Filter "Name='msedge.exe'" | Where-Object { $_.CommandLine -like '*edge-perfil*' } | ForEach-Object { Stop-Process -Id $_.ProcessId }
Remove-Item -Recurse -Force tools\dev\edge-perfil
```

Use o `cdp.mjs` para escrever outros roteiros. Nos testes locais (`localhost`/`127.0.0.1`), `src/client/main.js` expõe no `window` os ajudantes usados pelos roteiros (`closeLayer`, `conta`, `remove`, `flushSaves`, `openCardForm`, `openDeck`, `prefsDlg`, `render`, `sInfo`, `sOpen`, `toast`, `wNow`, `ui`); no ar nada é exposto. O estado salvo no aparelho se lê com `MVStore.get('minhavida')`.

## Zenless Zone Zero (ZZZ): como atualizar a cada versão nova do jogo

A cada nova versão (~6 semanas) ou virada de fase de banner (~3 semanas), siga este passo a passo:

1. **Atualizar catálogo, custos e imagens automaticamente** (baixa apenas imagens novas):
   ```powershell
   node tools/zzz-dados.mjs
   ```
   O script lê a versão `live` em `https://static.nanoka.cc/manifest.json` (Hakushin), cruza traduções em português de `EnkaNetwork/API-docs/store/zzz/locs.json`, gera `public/zzz/dados.json` e salva somente as imagens novas em `public/zzz/img/` (`.webp`, ícones ≤ 128 px, retratos ≤ 512 px).

2. **`public/zzz/banners.json` virou reserva:** os banners vêm do calendário da conta (`gacha_calendar`) a cada sincronização. Só vale a pena editar o arquivo para escrever a `nota` de um agente (o app mostra a nota no cartão do banner da conta quando o agente S bate) ou se a HoYoLAB ficar fora do ar.

3. **Atualizar `public/zzz/motores-obtencao.json`** (somente para os 2–4 motores novos da versão):
   - Adicione `id → { "cat": "...", "texto": "...", "detalhe": "..." }` para cada motor recém-lançado.

4. **Conferir `public/zzz/farm.json` e `public/zzz/regras.json`** (raramente mudam):
   - Se entrar chefe semanal novo na Caça Notória (`1100xx`), adicione o nome dele em `farm.json` → `chefes`.

5. **Validar e publicar:**
   ```powershell
   npm run build
   npm run check
   ```
   - Suba `const V = 'mv-vN'` em `public/sw.js` e publique com `servidor/instalar.sh` (seção Publicar).

### Se a sincronização da HoYoLAB parar
- **Cookie expirado (`-100` / `10001`):** copie `ltuid_v2` e `ltoken_v2` atualizados em `hoyolab.com` e atualize os secrets com `npx wrangler secret put HOYOLAB_LTOKEN` (e `.dev.vars` local).
- **Perfil privado (`10102`):** ative a visibilidade pública do Battle Chronicle do ZZZ na HoYoLAB.
- **Mudança de salt do cabeçalho `DS`:** confira `DS_SALT` em `github.com/seriaati/genshin.py` (`genshin/constants.py`) e atualize `DS_SALT_OVERSEAS` em `src/zzz.js`.
- **Quando sincroniza:** cron próprio a cada 4 h no minuto 47 (`47 */4 * * *`, separado do banco para ter 50 subrequests só para ele), botão **Sincronizar HoYoLAB** e, para a bateria, a leitura leve `POST /api/zzz/note` ao abrir o hub ou Hoje. Uma sincronização completa gasta até ~43 subrequests (9 em paralelo, até 2 da temporada anterior, até 20 `avatar/info` em rodízio e até 12 páginas de sinais).
- **Histórico de sinais incompleto:** cada canal tem um cursor em `cfg.pullsCur`. Para forçar a releitura de tudo, apague o cursor (o `rev + 1` faz os aparelhos aceitarem a mudança): no D1, com `npx wrangler d1 execute minha-vida --remote --command "..."`, `UPDATE docs SET data = json_remove(data, '$.items[' || (SELECT key FROM json_each(data, '$.items') WHERE json_extract(value, '$.id') = 'cfg') || '].pullsCur'), rev = rev + 1 WHERE mod = 'zzz'` e toque em **Atualizar histórico** (repita enquanto o aviso disser que falta buscar o resto).
- **Testar com a conta real no local:** com `npm run dev` e o Edge sem janela da seção de testes, rode `node tools/dev/teste-zzz-sync.mjs` (sincroniza o banco local e confere banners, eventos, Bangboos, motores, bateria, sinais, equipes, agente travado e celular). O `teste-zzz.mjs` antigo edita agentes à mão e espera um banco local **sem** dados sincronizados.
- **Inventário de materiais automático (pendente):** a calculadora da HoYoLAB (`nap_cultivate_tool/user/item_list`) só responde com o cookie `cookie_token_v2`, que troca por um token próprio (`e_nap_token`). Para ligar, o dono precisa pôr esse cookie como segredo novo (`npx wrangler secret put HOYOLAB_COOKIE_TOKEN`) e o código ainda precisa ser escrito.

## Pluggy (Open Finance)

- **Como funciona:** o servidor lê as contas, lançamentos, faturas e investimentos dos *items* em `PLUGGY_ITEM_IDS`, **somente leitura**.
- **Quando sincroniza:**
  - **cron** a cada 4 h, no minuto 17;
  - **aviso** da Pluggy em `/hooks/pluggy/<HOOK_SECRET>`;
  - botão **Sincronizar** no app.
- **Webhooks:** foram cadastrados à mão no dashboard da Pluggy: `item/updated`, `transactions/created` e `item/error`, todos no mesmo endereço. Para conferir quais estão cadastrados, faça um `GET https://api.pluggy.ai/webhooks` com a API key (obtida em `POST /auth` com Client ID e Secret).
- **A conexão com o banco pede login de novo** (status `LOGIN_ERROR`/`OUTDATED`, ou erro no card Banco): o dono reconecta pelo Meu Pluggy. O id do *item* normalmente não muda. Se mudar, atualize o `PLUGGY_ITEM_IDS`.
- **Forçar uma sincronização** mesmo sem novidade na Pluggy: apague a marca (`DELETE FROM kv WHERE k = 'src'`) e toque em Sincronizar. Ela busca a partir de `bank.last − 10 dias`.
- **Forçar uma busca completa** (90 dias, refazendo as categorias dos lançamentos do banco que não foram corrigidos à mão): tire o `v` do doc `bank` e apague a marca. Depois sincronize.

```powershell
npx wrangler d1 execute minha-vida --remote --command "UPDATE docs SET data = json_remove(data, '$.v'), rev = rev + 1 WHERE mod = 'bank'; DELETE FROM kv WHERE k = 'src'"
```

- **CPU no plano grátis:**
  - limite de 10 ms por execução;
  - uma sincronização sem novidade gasta ~4 ms, e uma com dados novos ~17 ms;
  - a Cloudflare tem aceitado até aqui;
  - se aparecer o erro 1102 ou "Exceeded CPU" nos logs, as opções são o plano pago (Workers Paid) ou dividir o trabalho.
- **Servidor MCP local** (`extras/pluggy-mcp/`): é a versão 1, de quando o app rodava como *artifact* dentro do Claude Desktop. Não é necessário para o PWA. Instruções em `extras/pluggy-mcp/LEIA-ME.txt`; as credenciais vão num `config.env` local, fora do git.

## Google (login e agenda)

- **Tela de consentimento:**
  - está **"Em produção"** e **não verificada**;
  - no login aparece "O Google não verificou este app": clique em Avançado → Acessar. É esperado para uso pessoal;
  - verificar o app exigiria passar pela revisão do Google (o escopo `calendar.events` é sensível).
- **URIs de redirecionamento** do cliente OAuth: precisa estar cadastrado pelo menos `https://minha-vida.minha-vida-app.workers.dev/auth/callback`. Se o endereço do app mudar (domínio próprio, outro subdomínio), cadastre o novo **antes** de publicar.
- **A agenda parou** ("Conecte sua agenda"):
  - o refresh token foi revogado ou expirou (o servidor apaga quando recebe `invalid_grant`);
  - basta sair e entrar de novo, ou tocar em "Conectar";
  - tokens emitidos enquanto o projeto estava em "Teste" expiravam em 7 dias. Depois da publicação, não expiram mais.
- **Trocar a conta dona:**
  1. Rode `DELETE FROM owner; DELETE FROM sessions;` no D1 remoto.
  2. A próxima conta que entrar vira a dona.
  - Os dados (`docs`) continuam lá.

## Monitoramento

- **Logs ao vivo:**

```powershell
npx wrangler tail
```

- **Histórico de logs:** no painel da Cloudflare, Workers → `minha-vida` → Logs (a observabilidade está ligada no `wrangler.jsonc`). O cron registra `banco (agendado)`, `zzz (agendado)` e os avisos `banco (aviso)`.
- **Estado da sincronização:**

```powershell
npx wrangler d1 execute minha-vida --remote --command "SELECT k, v, datetime(at/1000,'unixepoch') FROM kv"
```

- **Tamanho dos documentos** (o limite de gravação é 1,9 MB por doc): veja a consulta em [DADOS.md](DADOS.md#tabelas-do-d1).

## Problemas comuns

| Sintoma | Causa provável | O que fazer |
|---|---|---|
| Publiquei e o celular continua com o app antigo | `V` do `sw.js` não mudou, ou o app não foi reaberto | Suba o `V`, publique, feche e abra o app duas vezes |
| `npm run check` falha no TypeScript ou CSP | Erro de tipo em `src/shared/`, ou `<script>`/`<style>`/`on*=` embutido | Corrija o tipo (`npm run typecheck`) ou mova o CSS/evento para `src/client/styles/` e `data-act` |
| Acentos viraram `Ã©` ou `�` | O arquivo foi salvo em ANSI ou com BOM (PowerShell `Set-Content`) | Reverta pelo git. Edite só com editor ou node, em UTF-8 sem BOM |
| "Não salvou na conta; salvo neste aparelho" | Erro do servidor ao gravar | Veja `wrangler tail`. Se for 413, o doc passou de 1,9 MB |
| "Dados grandes demais para salvar" | Doc acima de 1,9 MB (o mais provável é `hist` ou `cards`) | Rode a poda (`hTrim`) ou divida o módulo |
| Login volta para `/?erro=acesso` | A conta não é a dona | Entre com a conta dona (ou troque a dona, acima) |
| Login volta para `/?erro=sessao` | O cookie do OAuth expirou (mais de 10 min) ou foi bloqueado | Tente de novo. Confira se os cookies estão liberados |
| Card Banco com erro da Pluggy | Credenciais trocadas, conexão pedindo login ou *item* errado | Veja a mensagem. Confira os secrets e o Meu Pluggy |
| Banco não atualiza sozinho | Cron parado, webhooks fora ou nada novo na Pluggy | `wrangler tail` na hora do cron (minuto 17); `SELECT * FROM kv` |
| Previsão de investimentos sem Focus | O BC recusou a nuvem e o navegador também não conseguiu | Tente de novo. O app usa o CDI de hoje como reserva |
| Dados diferentes entre celular e PC | Fila offline num dos aparelhos | Abra o app com internet nos dois. A fila sobe e o merge junta |

## Remontar do zero (outra conta Cloudflare ou outro dono)

1. **Código:**

```powershell
git clone https://github.com/artur-marcolino/app-minha-vida.git
cd app-minha-vida
npm install
npx wrangler login
```

2. **Banco:** crie o banco, copie o `database_id` que o comando mostra para o `wrangler.jsonc` e aplique as migrações.

```powershell
npx wrangler d1 create minha-vida
```

```powershell
npx wrangler d1 migrations apply minha-vida --remote
```

3. **Google Cloud:**
   1. Crie um projeto.
   2. Ative a **Google Calendar API**.
   3. Configure a tela de consentimento (externa; escopos `openid`, `email`, `profile`, `.../auth/calendar.events`).
   4. Crie um cliente OAuth "Aplicativo da Web" com o URI `https://<seu-worker>.workers.dev/auth/callback`.
   5. Publique a tela de consentimento ("Em produção") para o refresh token não expirar em 7 dias.
4. **Secrets:** `npx wrangler secret put` para `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET` e, se houver banco, `PLUGGY_CLIENT_ID`, `PLUGGY_CLIENT_SECRET`, `PLUGGY_ITEM_IDS` e `HOOK_SECRET`.
5. **Publicar:** só numa conta Cloudflare nova e vazia, `npm run build` e depois `npx wrangler deploy`. Na conta do dono, nunca: poria o servidor antigo no lugar do atual.
6. **Primeiro login:** abra o endereço e entre com o Google. Essa conta vira a dona.
7. **Dados:** restaure um backup JSON pelo app ("Backup dos dados" → Restaurar). Se houver um `.sql` do `d1 export`, importe com `wrangler d1 execute minha-vida --remote --file backup.sql` num banco vazio.
8. **Pluggy** (opcional): cadastre os 3 webhooks no dashboard apontando para `/hooks/pluggy/<HOOK_SECRET>`.

## Rami e trabalhos (Linux, dez/2026)

- A Rami é o perfil `rami` do Hermes (`~/.hermes/profiles/rami`): Sonnet, sem raciocínio, só as ferramentas de `~/.hermes/hub/rami_mcp.py`. O mesmo gateway atende os dois perfis; o dela fica em `/p/rami`.
- A sessão da Rami é `<id da conversa>_rami`: o Hermes tranca cada id de sessão durante uma resposta, mesmo entre perfis, e com o mesmo id a mensagem para ela falhava depois de 5 s se ele estivesse trabalhando. Até a mv-v68 o id era o da conversa; essas falas continuam lá e são lidas junto. As execuções dela são guardadas como `run_rami_<id>` e `src/rami.js` (`caminhoHermes`) traduz o caminho.
- **Conversas de antes da mv-v69:** com o mesmo id nos dois perfis, o gateway acha primeiro o registro da Rami (`_owner_key_for_session_id`, que não olha o perfil) e dá ao Hermes o histórico dela. Nessas conversas o app manda `conversation_history` com as falas do próprio Hermes (`historicoTrocado` em `src/hermes.js`). O preço: só nelas, os subagentes rodam dentro da resposta, não em segundo plano. Nunca reutilizar um id de sessão entre perfis.
- Trabalho passado ao Hermes = uma conversa própria ligada à de origem em `hermes_trabalhos`. Dois por vez; a fila anda quando a tela pergunta e no cron de um minuto.
- **Andamento:** cada mensagem para a Rami leva, nas instruções, os trabalhos lidos na hora (lista de tarefas, últimas ações, última fala, último sinal de atividade): `andamento` em `src/hermes.js` e `linhaDoTrabalho` em `src/rami.js`. Ela não tem ferramenta para isso, então não é preciso reiniciar o gateway.
- **Fim ou falha:** a notificação sai do próprio trabalho (`src/push.js`, entrega `trab_<id>`, urgência alta, validade de um dia), no mesmo tique do cron que o fecha, sem depender da Rami. A fala dela na conversa é à parte: `hermes_trabalhos.aviso` vai de `pendente` a `dado`, e repete por até uma hora se ela não atender. Trabalho parado pelo dono não avisa.
- O Hermes responde às execuções da Rami com o id sem `rami` e a sessão `<conversa>_rami`; quem compara ids (o cron, em `acompanharEstela`) tem de traduzir. Sem isso, até a mv-v69, as respostas dela só viravam notificação depois que o app era aberto.
- Na conversa, a faixa `RAMI | modelo` e `HERMES | modelo` troca quem responde e o modelo de cada um. Quem responde fica guardado por conversa no aparelho (`mv.hermes.com`); os modelos, no servidor (`kv.hermes_pref`).
- Desligar a Rami: `npx wrangler secret delete RAMI_KEY`. O chat volta a falar só com o Hermes.
- Testes de tela com o Hermes de verdade: `tools/dev/teste-duas-vozes.mjs`, `tools/dev/teste-trabalho.mjs`, `tools/dev/teste-avisos-trabalho.mjs` (notificação de verdade; pede um perfil de teste sem ferramentas) e `tools/dev/teste-rami.mjs` (Chrome sem janela na 9333). **As ferramentas da Rami gravam no app de produção mesmo com o servidor local:** teste com ações chama `falarComHermes` antes, e o caso `evento` do `teste-rami` cria um compromisso de verdade.
