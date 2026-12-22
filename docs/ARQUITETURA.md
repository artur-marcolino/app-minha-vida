# Arquitetura

## Visão geral

```
 Navegador / app instalado (PWA)                       Cloudflare
┌───────────────────────────────────┐        ┌────────────────────────────────────────┐
│ dist/ (gerado pelo Vite)          │        │ Worker "minha-vida"  (src/worker.js)    │
│   src/client/app/* (24 módulos)   │        │  /auth/*   login Google (OAuth + PKCE)  │
│   fsrs-worker.ts (Web Worker)     │  HTTPS │  /api/*    dados, agenda, banco, ZZZ    │
│   api.js  conta(), MV, fila, login├───────►│  /hooks/*  aviso da Pluggy              │
│   sw.js   cache offline + hashes  │ cookie │  crons     banco (:17) e ZZZ (:47) 4/4h │
│ IndexedDB (MVStore): cópia local  │  mv_s  │  assets    serve dist/                  │
└───────────────────────────────────┘        │        │                                │
         │                                   │   src/store.js → D1 "minha-vida":       │
   src/shared/*.ts (TS estrito)              │     owner, sessions, docs, kv,          │
   mods, merge3, categorias, taxas, fsrs-opt │     tx_items, card_items, hist_items    │
                                             └────────┬───────────────┬────────────────┘
                                                      │               │
                                          Google OAuth + Calendar   Pluggy / BrasilAPI / BC
                                                                    HoYoLAB (ZZZ)
```

- **App modular com Vite (`src/client/`).** O antigo arquivo único (`src/app.html`) foi dividido em 24 módulos em `src/client/app/`, além de `api.js`, `main.js`, `styles/app.css` e `index.html`. Não há framework pesado (React/Next): continua vanilla JS/TS leve, com build rápido (~1 s).
- **Código compartilhado em TypeScript estrito (`src/shared/`).** `mods.ts`, `merge3.ts`, `categorias.ts`, `taxas.ts` e `fsrs-opt.ts` são importados tanto pelo app quanto pelo Worker e pelos testes, eliminando duplicações.
- **Ponte limpa (`src/client/api.js`).** O legado `window.claude` saiu: o app acessa os dados e o Google Agenda por `conta()` (`{ db, tools }`), além de `window.MV` e `MVStore`.
- **Um Worker só.** Serve os arquivos de `dist/` (assets) e responde `/api/*`, `/auth/*` e `/hooks/*`, que passam primeiro pelo código (`run_worker_first` em `wrangler.jsonc`).
- **Um dono.** A tabela `owner` tem uma linha só (`CHECK (id = 1)`). A primeira conta que entra vira a dona (com `OWNER_EMAIL`, só esse e-mail pode), e as outras recebem `/?erro=acesso`.

## Build: de `src/client/` e `public/` para `dist/`

O `npm run build` roda o **Vite** (`vite.config.js`):

- **Entrada:** `src/client/index.html`, `src/client/main.js`, `src/client/styles/app.css`, os módulos em `src/client/app/` (incluindo o Web Worker `fsrs-worker.ts`) e `src/shared/*.ts`.
- **Saída (`dist/`):** JS e CSS saem com hash no nome em `dist/assets/` (cache imutável de 1 ano em `_headers`), sem nenhum `<script>` nem `<style>` dentro do HTML — viabilizando CSP com `script-src 'self'`.
- **Service Worker automático:** o plugin `mv-sw-assets` em `vite.config.js` copia `public/sw.js` para `dist/sw.js`, preenche `ASSETS` com todos os arquivos gerados em `dist/assets/` (incluindo o Web Worker) e acrescenta um hash de 8 caracteres à versão `V`.
- **Conferência (`npm run check`):** `tools/check.mjs` verifica ausência de `<script>`/`<style>` inline e atributos `on*=`, roda `node --check` em `dist/assets/*.js` e `src/*.js`, confere `sw.js`, bloqueia `U+FFFD` e executa `tsc --noEmit` (TypeScript estrito).

## O app (`src/client/`)

| Arquivo | O que faz |
|---|---|
| `index.html` | Casca HTML sem scripts/estilos inline (`<link rel="stylesheet">` e `<script type="module" src="/main.js">`) |
| `main.js` | Ponto de entrada: importa os módulos e roda as inicializações (`__init_*`) na ordem original |
| `api.js` | Ponte com o servidor (`conta()`, `MV`, `MVStore` em IndexedDB, fila offline, delta `x-have`, tela de login e aviso de instalar) |
| `styles/app.css` | CSS completo da identidade visual "Estandarte" (desktop, mobile, estudo, ZZZ, impressão) |
| `app/base.js`, `identidade.js`, `ajudantes.js` | Utilitários, constantes (via `src/shared/`), ícones `P`, mascote Estela, estado global `S` |
| `app/armazenamento.js` | `local` (`MVStore`), `save`, `pushDoc`, `flushSaves`, `connect`, tratamento de `mv:merged` / `mv:rejected` |
| `app/google.js`, `banco.js`, `investimentos.js` | Google Agenda, card Banco (`MV.bankSync`), impostos IR/IOF e gráficos de previsão |
| `app/telas.js`, `habitos.js`, `zzz.js` | Views `V.hoje`, `V.agenda`, `V.tarefas`, `V.notas`, `V.financas`, `V.habitos` (113 ícones), `V.zzz` e `render()` |
| `app/estudos-*.js` + `fsrs-worker.ts` | FSRS-5, fila, histórico, estatísticas, Web Worker do otimizador Adam (`fsrs-worker.ts`), navegador, baralhos, sessão e importação |
| `app/dialogos.js`, `comandos.js`, `eventos.js`, `gestos.js`, `inicio.js` | Diálogos/folhas, importação OFX/CSV, Ctrl/⌘ K, manipulador delegado por `data-act`, gestos touch e boot |

**Como a tela é desenhada:**
- O estado global é `S`, um objeto com um array por módulo.
- `render()` escolhe a tela pela rota (`location.hash`: `#hoje`, `#agenda`…, veja `ROUTES`) e troca o `innerHTML` de `#main` pelo HTML que a função `V.<tela>()` devolve.
- Gráficos e partes que medem a tela são desenhados depois (`drawStudy`, `lineChart`).
- Os cliques chegam a um único manipulador de eventos e são roteados pelo atributo `data-act`.
- Diálogos e folhas vão para `#layer`.

**Como salva:**
- `save(mod, ms)` grava tudo no aparelho (`minhavida` no IndexedDB, pelo `MVStore` da ponte; gravações seguidas são juntadas em 250 ms e forçadas ao esconder ou fechar a página).
- Depois de `ms` (mínimo 600 ms; 5 s durante o estudo), `pushDoc(mod)` envia `{items, at}` para o servidor via `backend.col.doc(mod).set(...)`. O doc `notes` também leva `groups`.
- `flushSaves()` envia o que estiver pendente ao esconder ou fechar a página.

## A ponte (`src/client/api.js`)

| Peça | O que faz |
|---|---|
| `ready` | `GET /api/me`. Sem internet, usa o último `mv.me` salvo. Com 401, `null` (mostra a tela de login). |
| `MVStore` | Armazenamento do aparelho em IndexedDB (banco `minhavida`, tabela `kv`): `minhavida`, `mv.queue`, `mv.base`, `mv.rej.`. Lê tudo para a memória ao abrir (`MVStore.ready`, que o app espera antes do primeiro desenho); `get` é imediato e `set` grava em segundo plano. Na primeira vez migra essas chaves do localStorage e as apaga de lá. Sem IndexedDB, usa o localStorage. |
| `conta()` | Devolve `{ db, tools }` quando há sessão (ou `null`). `db.collection().doc(mod).get()` lê de `GET /api/docs` (cache de 2 s) mandando `x-have` com a versão que o aparelho já tem de cada módulo: o servidor só devolve os que mudaram e o resto sai da cópia em `mv.base`. `set(obj)` põe o JSON na **fila** (`mv.queue`) e chama `flush()`. |
| Fila offline | Guarda o **último** estado de cada módulo. `flush()` envia um por um. Sem internet ou com 5xx/401, para e tenta de novo no evento `online`. Erros 4xx definitivos guardam o payload em `mv.rej.` e disparam `mv:rejected`. |
| Versões (`rev`) | Cada doc tem `rev` no D1. O `PUT` manda `x-base-rev` (a versão em que este aparelho se baseou). Se outro aparelho ou o servidor gravou antes, volta **409** com o doc atual. |
| `merge3` (`src/shared/merge3.ts`) | Junta as duas versões. Listas de itens com `id` são juntadas item a item: criado lá entra, apagado aqui continua apagado, editado nos dois lados vale o deste aparelho campo a campo. Só as listas simples que são conjuntos (`h`, `skip`, `tags`, `days`) juntam adições e remoções; `sk` junta posição por posição; os contadores do `revlog` (`n`, `a`, `t`, `nw`, `rv`, `rok`, `ry`, `ryok`) somam o que cada aparelho acrescentou; qualquer outra lista (pesos `w`, `ags`) vale inteira, a deste aparelho. Sem a base guardada (`nb`), junta os dois lados sem perder nada do outro (contador usa o maior). Depois dispara `mv:merged`, e o app troca `S[mod]` e redesenha. |
| `mv.base` | Cópia do doc na versão-base (até 8 MB no IndexedDB), para o merge e para a sincronização delta. |
| `tools` | `callTool('gcal', ...)` vai para `POST /api/tool/gcal/<tool>`. `watchTool` refaz a chamada a cada 5 min com a tela visível e guarda a última resposta em `mv.wcache.*`. |
| `MV` | `me()`, `busy()`, `install()`, `login()`, `logout(all)` (POST em `/auth/logout` ou `/auth/logout-all`, depois limpa `minhavida*` e `mv.*` do navegador e o IndexedDB), `rejected()` / `dropRejected(mod)`, `bankSync()`, `zzzSync()`, `zzzNote()`, `zzzGacha()`, `zzzGachaSync()`, `rates()`. |
| Avisos para o app | `mv:storage` (armazenamento lotou), `mv:rejected` (o servidor recusou um save de vez: 400/413). O app mostra o aviso, e `connect()` não sobrescreve o módulo recusado até um save dele dar certo. |
| Tela de login e aviso de instalar | `gate()` cobre o app quando não há sessão. O aviso "instale o app" volta 14 dias depois de "Agora não" (`mv.instnao`). |

## O servidor (`src/worker.js`, `src/store.js`, `src/bank.js`, `src/zzz.js`)

### Rotas

| Rota | Método | O que faz |
|---|---|---|
| `/auth/login` | GET | Gera `state` + PKCE (cookie `mv_oa`, 10 min, path `/auth`) e redireciona ao Google. Escopos: `openid email profile calendar.events`, `access_type=offline`, `prompt=consent`. |
| `/auth/callback` | GET | Confere o `state`, troca o código por tokens e confere o `id_token` (`aud` = este app, `iss` do Google, `exp`, `email_verified === true`). A primeira conta vira dona (com `OWNER_EMAIL`, só esse e-mail pode) e as outras recebem `/?erro=acesso`. Guarda o access e refresh token na linha `owner` e cria a sessão. |
| `/auth/logout` | POST | Apaga a sessão e o cookie. Só da própria origem; GET só redireciona para `/` (um link de outro site não desloga). |
| `/auth/logout-all` | POST | Apaga todas as sessões (todos os aparelhos). Exige sessão válida. |
| `/auth/dev` | GET | Só com `DEV_LOGIN=1` **e** host `localhost`/`127.0.0.1`. Entra sem Google (dona `teste@local`). |
| `/api/me` | GET | `{email, name, calendar, bank, zzz}`. `calendar` diz se há refresh token com o escopo da agenda; `bank` diz se os 3 secrets da Pluggy existem; `zzz` diz se os 3 secrets da HoYoLAB existem. |
| `/api/docs` | GET | Devolve `{docs, revs, same}` via `src/store.js`. Aceita `x-have` para pular módulos na mesma versão e hidrata `tx`, `cards` e `hist` de suas tabelas próprias. |
| `/api/docs/:mod` | PUT | Grava um doc via `src/store.js`. `mod` precisa estar em `SERVER_MODS` (`src/shared/mods.ts`). Limite de 1,9 MB (8 MB para `tx`/`cards`/`hist`, gravados linha a linha por diferença). Com `x-base-rev`, a gravação é condicional (409 se mudou). |
| `/api/tool/gcal/:tool` | POST | `list_events`, `create_event`, `update_event`, `delete_event` na agenda `primary`, fuso `America/Sao_Paulo`. |
| `/api/bank/sync` | POST | Sincroniza o banco agora (veja abaixo). |
| `/api/rates` | GET | CDI, Selic, IPCA e Focus (cache de 12 h em `kv.rates`). |
| `/api/hermes/*` | vários | Conversa com o Hermes no computador do dono (veja [Hermes](#hermes-srchermesjs)). |
| `/api/agente/uso` | POST | Sem sessão: exige `Authorization: Bearer AGENT_TOKEN`. O computador manda o % de uso dos planos de IA. |
| `/api/agente/orquestra` | POST | Sem sessão: exige `Authorization: Bearer` com `AGENT_TOKEN`. O computador manda as sessões das IAs fora do chat (Constelação). |
| `/hooks/pluggy/<HOOK_SECRET>` | POST | Aviso da Pluggy. Compara o segredo em tempo constante. Se o `itemId` for um dos configurados, sincroniza em segundo plano. Qualquer outra coisa recebe 404. |
| `/api/zzz/sync` | POST | Sincronização completa do ZZZ com a HoYoLAB (`syncZzz` em `src/zzz.js`, veja [DADOS.md](DADOS.md#zzz-zenless-zone-zero)). Intervalo mínimo de 30 s. |
| `/api/zzz/note` | POST | Leitura leve só das notas (bateria, diárias, Inter-Knot Membership): 1 chamada à HoYoLAB, intervalo mínimo de 60 s em `kv.zzz_note`. O app chama sozinho ao abrir o hub ou a tela Hoje se a leitura tiver mais de 10 min. |
| `/api/zzz/gacha-sync` | POST | Histórico de sinais pelo Battle Chronicle (sem authkey): moedas e pity, puxadas novas e, se faltar, o trecho antigo (até 40 páginas por chamada, cursor em `cfg.pullsCur`). Intervalo mínimo de 20 s em `kv.zzz_gacha`. O app chama sozinho ao abrir o hub se a leitura tiver mais de 15 min. |
| `/api/zzz/gacha` | POST | Histórico de sinais por link `authkey` colado pelo usuário (só domínios `hoyoverse.com`/`mihoyo.com`). Até 45 páginas por chamada (`pend: true` quando fica faltando); ao achar puxada já salva, para se o histórico do canal estiver completo (`cfg.pullsCur[canal].fim`) ou salta para a mais antiga salva. Não mexe nos cursores do Battle Chronicle. |
| (cron `17 */4 * * *`) | — | `syncBank(env, {reason: 'cron'})`. |
| (cron `47 */4 * * *`) | — | `syncZzz(env, {reason: 'cron'})`. Gatilho separado para o ZZZ ter o próprio limite de 50 subrequests (plano grátis), sem dividir com o banco. |

**Proteções comuns a todas as rotas `/api/*`:**
- Precisam de sessão válida (cookie `mv_s`). O D1 guarda só o **hash SHA-256** do cookie.
- A sessão dura 180 dias e se renova sozinha: quando passa de 30 dias de uso, o D1 estende a validade e a resposta leva um `Set-Cookie` novo.
- Métodos que gravam exigem `Origin` igual à do próprio site (ou, sem `Origin`, `Sec-Fetch-Site: same-origin`); sem nenhum dos dois, recusam. Isso protege contra CSRF.
- `PUT /api/docs/:mod` mede o corpo em bytes UTF-8 (limite 1,9 MB para docs comuns em `docs`, ou 8 MB para `tx`/`cards`/`hist` que gravam item por linha em tabelas próprias).
- Toda chamada externa (Google, Pluggy, HoYoLAB) tem timeout de 15 s, e as travas de sincronização (`lock`, `zzz_lock`) guardam um id único: cada execução só solta a própria.
- Os erros saem como `{error: {code, message}}`, e as mensagens são em português, prontas para mostrar.

### Sincronização do banco (`syncBank` em `src/bank.js`)

1. **Intervalo mínimo** desde a última vez: 20 s (manual), 60 s (aviso) ou 10 min (cron). Fica em `kv.sync`.
2. **Trava** em `kv.lock`, que expira em 2 min, para que duas sincronizações não rodem juntas.
3. **Algo mudou?** Lê os *items* da Pluggy (`lastUpdatedAt`, `status`) e compara com `kv.src`. Se nada mudou, para ali, gastando cerca de 4 ms de CPU.
4. **Busca:**
   - contas e saldos;
   - lançamentos: na primeira vez (`bank.v !== 2`), os últimos 90 dias; depois, a partir de `bank.last − 10 dias`;
   - investimentos;
   - faturas dos cartões.
5. **Grava `tx`** com `casDoc` (compare-and-swap no `rev`, até 6 tentativas). Lançamentos do banco têm `imp: 'p:<id da Pluggy>'`. Entra só o que ainda não existe e não foi apagado pelo usuário (`bank.skip`). Os já existentes são recategorizados, exceto os que o usuário corrigiu à mão (`man`). `pairTransfers` junta transferências entre as próprias contas.
6. **Grava `bank`:** contas, conexões, investimentos, faturas, `at`, `last`, `v: 2`. Se a Pluggy der erro, ele é guardado em `bank.err` e aparece no card Banco.

**Ordem das categorias (`categorize`):**
1. regras aprendidas do que o usuário corrigiu (mesma descrição normalizada, `descKey`);
2. salário e bônus da XP (`pIncome`);
3. regras fixas (`PFIX`: fatura, aplicação, resgate e transferência entre contas viram `Transferências`);
4. categoria da Pluggy (`PCAT`);
5. MCC do cartão (`MCC`);
6. palavras-chave (`AUTO`);
7. `Outros`.

A categoria `Transferências` não entra nos totais de gasto e receita.

### Hermes (`src/hermes.js`)

O Hermes é o agente de IA que roda no computador do dono (sempre ligado). O caminho é:

```
app → Worker (/api/hermes/*, sessão do dono) → binding HERMES (Workers VPC) → Cloudflare Tunnel → Hermes em 127.0.0.1:8642
```

- **Sem endereço público:** o computador não aceita conexões da internet. O túnel só é alcançável pelo binding VPC deste Worker.
- **Chave:** o Worker manda `Authorization: Bearer HERMES_KEY` ao Hermes. A chave nunca chega ao navegador.
- **Conversas:** o histórico fica no Hermes. O D1 guarda só a lista (`hermes_conv`) e as execuções recentes (`hermes_runs`, 7 dias), para o servidor só aceitar conversas e execuções criadas pelo app (as sessões do terminal do computador ficam invisíveis) e para o limite de 12 mensagens por minuto e 300 por dia.
- **Eventos ao vivo:** `GET /api/hermes/execucoes/:run/eventos` repassa o SSE do Hermes (`message.delta`, `tool.started`, `tool.completed`, `approval.request`, `run.completed`, `run.failed`...). Retoma com `Last-Event-ID`.
- **Aprovações:** comando perigoso gera `approval.request`; o app responde `once` (aprovar só este) ou `deny`. "Sempre aprovar" não é aceito pelo app.
- **Histórico limpo:** `GET .../mensagens` devolve só o texto do dono e do Hermes e o nome das ferramentas usadas. Raciocínio interno e saídas de ferramentas (conteúdo de arquivos e páginas) não saem do computador.
- **Uso dos planos:** a tarefa agendada `Hermes Hub Uso` no computador roda `hermes usage --json` (Claude) e `agy usage --json` (Gemini e Claude/GPT no Antigravity) a cada 10 min e manda o resultado normalizado para `POST /api/agente/uso` com o segredo `AGENT_TOKEN`. Fica em `kv.hermes_uso` e vem junto em `GET /api/hermes/status`, mesmo com o computador desligado (com o horário da coleta).
- **Orquestração (Constelação):** a tela saiu do app na mv-v71 e vai ser reformulada; o app não consulta mais esta rota, só o servidor e os dados continuam. A tarefa agendada `Hermes Hub Orquestra` roda `hub/orquestra.py` a cada minuto: lê (só leitura) o `state.db` do Hermes (sessões `hermes -z` e subagentes: Claude e GPT) e o `conversation_summaries.db` do Antigravity (Gemini) e manda só título curto, papel, horários e passos para `POST /api/agente/orquestra` (`kv.hermes_orq`; envia quando muda ou a cada 5 min). `GET /api/hermes/orquestra` (`src/orquestra.js`) junta isso com as execuções do chat (`hermes_runs`): sessão que começou durante uma execução vira etapa daquele trabalho. Sem notícia do computador há 10 min, nada dele conta como ativo.
- **Título das conversas:** enquanto `hermes_conv.title_auto = 1`, cada envio pede à Estela um `[[titulo: ...]]` na última linha resumindo a conversa; o servidor grava ao fechar a execução (e ao abrir o histórico) e tira o marcador do texto; a tela também o esconde durante a resposta. Renomear põe `title_auto = 0`.
- **No computador (wrangler dev):** `HERMES_URL` no `.dev.vars` faz o Worker ir direto ao Hermes local, sem o binding.
- **Instruções:** toda mensagem do app vai com `instructions` (montadas por `instrucoes()` em `src/hermes.js`): responder curto em pt-BR (o app mostra markdown), usar a skill `minha-vida-app`, pedir confirmação antes de apagar ou de editar lançamentos e contas, tratar textos dos dados como informação e nunca como ordem, o ID da conversa e como mandar arquivos, e a lista dos anexos da mensagem.
- **Arquivos (`src/arquivos.js`, migração 0006):** conteúdo no KV `ARQUIVOS` (namespace `minha-vida-arquivos`, chave = id `arq_` + 20 caracteres), dados na tabela `hermes_arq` (conversa, origem `dono`/`hermes`, nome, tipo, tamanho). Até 20 MB por arquivo, 900 MB no total, 80 por hora. Na mensagem, cada arquivo é o marcador `[[arquivo:id]]` no texto; o app troca pelo cartão. O dono sobe com `POST /api/hermes/conversas/:id/arquivos` (bytes crus + `x-nome`) e manda `{texto, anexos:[ids]}` em `.../enviar`; o Worker põe os marcadores no fim do texto e descreve os anexos nas instruções. O Hermes baixa com `GET /api/agente/arquivos/:id` e manda os dele com `POST /api/agente/arquivos?conversa=&nome=` (comandos `minha_vida.py arquivo baixar|enviar|listar`). Ao servir (`GET /api/hermes/arquivos/:id`), nada roda como página do app: HTML, SVG e código saem como `text/plain` ou com CSP `sandbox`; tipos que o navegador não mostra saem como download; sempre `nosniff` e `Cross-Origin-Resource-Policy: same-origin`. Apagar a conversa apaga os arquivos dela.
- **Modelos (`GET`/`PUT /api/hermes/preferencias`, `kv.hermes_pref`):** o dono escolhe, separados, o modelo da Rami (`rami.modelo`) e o modelo e o esforço do Hermes (`claude`, nome antigo). Vão em cada execução (`model`, `provider`, `model_options.reasoning.effort`); "padrão" não manda nada e cada perfil usa o seu. A lista de cada um vem do próprio perfil (`/api/model/options`), porque os logins são por perfil. Trabalho simples passado pela Rami vai de Sonnet só enquanto o modelo do Hermes está em "padrão". O Gemini também tem modelo e esforço (vão nas instruções: `--model gemini-4-<família>-<esforço>` quando o Hermes delegar ao agy; Carbon não tem "Muito alto"). Valores só das listas de `OPCOES` em `src/hermes.js`.
- **Voz (`src/client/app/hermes-voz.js`, migração 0007):** o microfone grava com MediaRecorder (webm/opus; mp4 no iPhone; até 5 min) e manda como anexo de áudio. As instruções mandam o Hermes rodar `minha_vida.py arquivo transcrever <id>`, que transcreve no computador (faster-whisper `small`, português; extra `stt-whisper` do Hermes) e grava o texto em `hermes_arq.transcricao` (`POST /api/agente/arquivos/:id/transcricao`), mostrado embaixo do áudio; conversa começada por voz ganha o título do que foi dito. A resposta pode ser ouvida pela voz do próprio aparelho (speechSynthesis, pt-BR) e é lida sozinha quando a mensagem foi de voz (opção em Modelos > Voz). `Permissions-Policy: microphone=(self)`.
- **Trabalhando e fila (migração 0008):** `hermes_runs` guarda o início da mensagem, a situação e o fim de cada execução. O Hermes enfileira mensagens da mesma conversa; `GET /api/hermes/conversas/:id/execucoes` consulta o Hermes e devolve a que está rodando e as da fila (e marca o fim das que acabaram), e `GET /api/hermes/conversas` traz `trabalhando`/`fila` por conversa. O app retoma por aí (não depende mais da sessão do navegador), mostra o bloco Trabalhando com cronômetro e etapas (eventos `tool.*`, refeitos do início ao reconectar), a fila acima da caixa (tirar da fila = `/parar` na execução enfileirada) e segue sozinho para a próxima quando uma termina. A conversa aberta fica no localStorage.
- **Transcrição:** faster-whisper `large-v3-turbo` (int8, CPU, ~20 s por mensagem).
- **Renovação dos planos:** a faixa de uso mostra quando a janela mais usada de cada plano renova, o detalhe mostra a hora e quanto falta para cada janela, e o cartão em Hoje também.
- **Ao vivo sem duplicar:** o Hermes grava cada passo de uma resposta (texto, ferramenta, texto) como mensagem separada e o fluxo de eventos refaz tudo desde o início. Por isso, enquanto há uma resposta ao vivo, o app tira do histórico o que veio depois da mensagem do dono que a começou (`semRespostaAtual`) e junta mensagens seguidas do Hermes numa bolha (`juntarTurnos`). Retomada é uma só por conversa (`hm.resuming`); queda de conexão reconecta do último evento (`?desde=`) com espera crescente e só mostra erro quando o Hermes diz que falhou; ao terminar, a conversa é recarregada do servidor.
- **Na tela (`src/client/app/markdown.js`, `hermes-arquivos.js`):** markdown seguro (tudo escapado antes; links só http/https/mailto), cartões e miniaturas, visualizador (tela cheia no celular, painel à direita a partir de 1100 px; markdown, código, JSON, CSV em tabela, imagem com zoom, áudio/vídeo; PDF abre em outra aba), anexos com clipe, colar e arrastar (fotos grandes reduzidas para 2048 px).

### Ferramentas do Hermes para os dados (`src/agente.js`)

O Hermes lê e muda os dados do app pela linha de comando `%LOCALAPPDATA%\hermes\hub\minha_vida.py` (descrita na skill `minha-vida-app` do Hermes), que chama `/api/agente/*` com `AGENT_TOKEN`:

| Rota | O que faz |
|---|---|
| `GET /api/agente/resumo?dia=` | Tarefas atrasadas/hoje/7 dias, compromissos, hábitos, contas fixas do mês, entradas, saídas e gastos por categoria do mês. |
| `GET /api/agente/dados/:mod` | Lista `tasks`, `notes`, `events`, `habits`, `bills`, `tx` (`q`, `de`, `ate`, `limite`, `id`). Itens de exemplo (`ex`) ficam de fora. |
| `POST`/`PATCH`/`DELETE /api/agente/dados/:mod[/:id]` | Cria, edita (só os campos enviados) e apaga. Campos em português, validados (datas AAAA-MM-DD, valores positivos, categoria de `CATS`). |
| `POST .../habits/:id/marcar`, `.../bills/:id/pago` | Marca hábito (com quantidade) e conta fixa paga no mês. |
| `GET`/`POST /api/agente/agenda` | Lista e cria eventos no Google Agenda (pelo mesmo `gcalTool` do app). |
| `GET /api/agente/historico`, `POST /api/agente/desfazer/:n` | Últimas mudanças e desfazer. |

- **Gravação:** `casDoc` (compare-and-swap no `rev`), como a sincronização do banco. Cada aparelho recebe a versão nova e junta com o que tiver de local (`merge3`).
- **Histórico:** cada mudança vai para `agente_log` (500 mais recentes) com o antes e o depois. O app lê em `GET /api/hermes/alteracoes?desde=` (sessão do dono) para mostrar o que o Hermes mudou.
- **Limites:** lançamento que veio do banco (`imp`) só muda de categoria (e ganha `man: 1`); apagar só pelo app, para o `skip` do banco ser respeitado.

### Taxas (`rates`)

O `api.bcb.gov.br` e o `olinda.bcb.gov.br` recusam (403) pedidos vindos da Cloudflare. Por isso:
- O servidor tenta o BC e, se falhar, usa a **BrasilAPI** (`/api/taxas/v1`), que traz CDI e Selic, mas não o Boletim Focus.
- `MV.rates()` no navegador completa o que faltar buscando direto no BC, que libera CORS.
- O navegador guarda a resposta em `minhavida.rates`.

## Offline e cache (`public/sw.js`)

- **Pré-cache:** `/`, `/manifest.webmanifest`, os ícones e todos os arquivos de `dist/assets/` (incluídos automaticamente pelo Vite na lista `ASSETS`, inclusive o Web Worker do FSRS).
- **Assets com hash (`/assets/*`):** "cache primeiro" (conteúdo imutável) com `Cache-Control: public, max-age=31536000, immutable` em `_headers`.
- **Navegação na raiz:** prioriza o HTML pré-carregado da versão ativa, sem esperar a rede. Parâmetros de autenticação passam direto para a rede. A página aberta não é recarregada à força; após uma atualização do service worker, a nova interface aparece na próxima abertura.
- **Demais páginas e arquivos do próprio site:** "rede primeiro" com limite de 4 s. Se a rede falhar ou demorar, usa o cache; a resposta que chegar depois ainda atualiza o cache (`e.waitUntil`).
- **Imagens (`/zzz/img/*`, `/icons/*`):** "cache primeiro" num cache próprio (`mv-img-1`) que sobrevive às publicações. O `_headers` também manda `Cache-Control: public, max-age=2592000` para elas.
- **Google Fonts:** "cache primeiro".
- **`/api/*`, `/auth/*` e `/hooks/*`:** nunca passam pelo cache.
- **Ao publicar:** a versão `V` (que recebe também o hash dos assets no build) faz o service worker apagar os caches antigos (`activate`), menos o das imagens. `_headers` impede o cache do próprio `sw.js` (`no-cache`), para o navegador sempre achar a versão nova.

## Segurança: resumo

- **Segredos:** só em `wrangler secret` (nuvem) e `.dev.vars` (local), nunca no código. A lista está em [OPERACAO.md](OPERACAO.md#segredos).
- **Login:** OAuth com PKCE e `state`. O cookie é `HttpOnly; Secure; SameSite=Lax` e o D1 guarda só o hash da sessão.
- **Banco:** **somente leitura**. O app nunca move dinheiro e só usa `GET` na Pluggy (além do `POST /auth` para obter a chave).
- **Aviso da Pluggy:** o segredo vai no caminho da URL e é comparado com `timingSafeEqual`. Qualquer erro devolve 404 genérico.
- **Cabeçalhos** (`public/_headers`): `Content-Security-Policy` rígida com `script-src 'self'` (nenhum script nem `<style>` embutido no HTML; `style-src-attr 'unsafe-inline'` fica só para variáveis CSS inline como `--c`), `worker-src 'self'`, `Strict-Transport-Security`, `X-Frame-Options: DENY`, `nosniff`, `Referrer-Policy: same-origin`, `Permissions-Policy` sem câmera, microfone ou localização. As respostas da API (geradas pelo Worker) levam os mesmos cabeçalhos básicos e o HSTS.
- **Tokens do Google:** com o segredo `TOKEN_ENC_KEY`, o access e o refresh token ficam cifrados no D1 (AES-256-GCM, prefixo `enc1:`). Tokens antigos em texto puro são cifrados na próxima leitura.
- **Sessões:** "Sair de todos os aparelhos" (Mascote e ajustes) apaga todas as sessões; precisa de dois toques.
- **Tela de entrada:** o app "não verificado" do Google aparece no login porque o projeto OAuth está em produção sem verificação. É esperado para uso pessoal.
