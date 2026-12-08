# Arquitetura

## Visão geral

```
 Navegador / app instalado (PWA)                       Cloudflare
┌───────────────────────────────────┐        ┌────────────────────────────────────────┐
│ index.html  (gerado de app.html)  │        │ Worker "minha-vida"  (src/worker.js)    │
│   app inteiro: telas, regras, FSRS│        │  /auth/*   login Google (OAuth + PKCE)  │
│        │ window.claude.use(...)   │  HTTPS │  /api/*    dados, agenda, banco, taxas  │
│ api.js  ponte → /api, fila offline├───────►│  /hooks/*  aviso da Pluggy              │
│         merge de 3 vias, login    │ cookie │  cron      banco a cada 4 h             │
│ sw.js   cache do app (offline)    │  mv_s  │  assets    serve public/                │
│ IndexedDB: cópia de tudo          │        │        │                                │
└───────────────────────────────────┘        │   D1 "minha-vida": owner, sessions,     │
                                             │                    docs, kv             │
                                             └────────┬───────────────┬────────────────┘
                                                      │               │
                                          Google OAuth + Calendar   Pluggy (Open Finance, leitura)
                                                                    BrasilAPI / Banco Central (taxas)
```

- **Um arquivo de app.** Tudo o que o usuário vê está em `src/app.html`: HTML, CSS e JS, sem framework e sem dependências. O app nasceu como um *artifact* do Claude e por isso fala com o "mundo" por `window.claude.use('db' | 'user' | 'mcp')`.
- **A ponte.** Fora do Claude, `public/api.js` cria um `window.claude` falso que conversa com o Worker. O código do app quase não mudou para virar PWA. As poucas diferenças (textos, botões de instalar e sair) são trocas feitas pelo `tools/build.mjs`.
- **Um Worker só.** Ele serve os arquivos de `public/` (assets) e responde `/api/*`, `/auth/*` e `/hooks/*`, que passam primeiro pelo código, conforme o `run_worker_first` do `wrangler.jsonc`.
- **Um dono.** A tabela `owner` tem uma linha só (`CHECK (id = 1)`). A primeira conta que faz login vira a dona, e as outras recebem `/?erro=acesso`.

## Build: de `src/app.html` para `public/index.html`

`tools/build.mjs` lê `src/app.html` e aplica cerca de 20 trocas de texto exatas. Cada uma precisa achar o trecho **exatamente uma vez**; se não achar, o build para com "Troca falhou". As trocas fazem quatro coisas:

- **Cabeçalho:** manifest, ícones e meta tags de PWA.
- **Ponte:** carrega `<script src="/api.js">` antes do app.
- **Textos e botões:** as mensagens que falavam do Claude agora falam do servidor. Ganham os botões "Conectar" (agenda), "Instalar app", "Sair da conta" e "Conta" nos ajustes.
- **Comportamento:** sincroniza o banco sozinho ao abrir (se a última vez foi há mais de 3 h), recarrega os dados ao voltar para o app (com 30 s de intervalo mínimo) e usa 90 dias na primeira busca do banco.

Se você mudar um desses trechos em `src/app.html`, o build avisa e você ajusta a troca correspondente em `tools/build.mjs`. O build também recusa o resultado se aparecer `U+FFFD` (acento corrompido).

## O app (`src/app.html`)

| Bloco | Onde (procure o comentário `/* ---------- … ---------- */`) |
|---|---|
| CSS | `<style>`, linhas ~10–786 (tokens de cor, componentes, telas, estudo) |
| Utilitários, constantes (`CATS`, `MODS`, `CORE`) | início do `<script>` |
| Identidade: estrela de 4 pontas, ícones `P`, mascote Estela | `identity` |
| Google Agenda | `Google Agenda (connector "Google Calendar")` |
| Banco (Pluggy) no cliente: exibição, categorias, investimentos | `Banco: Open Finance pela Pluggy` |
| Dados de exemplo (primeira visita) | `sample data` |
| Armazenamento e sincronização (`save`, `pushDoc`, `connect`) | `storage` |
| Telas: `V.hoje`, `V.agenda`, `V.tarefas`, `V.notas`, `V.financas`, `V.habitos`, `V.estudos` | `views` e seções seguintes |
| Hábitos (força, ícones, detalhe, formulário) | `hábitos: …` |
| Estudos: FSRS, fila, revlog, página, estatísticas, ajuste, navegador, baralho, cards, sessão, importação | `agendamento` … `importar` |
| Diálogos, formulários genéricos (`FORMS`, `DEF`, `openForm`) | `dialogs and sheets` |
| Paleta de comandos (Ctrl/⌘ K) | `command palette` |
| Eventos (um `click`/`change`/`keydown` delegado por `data-act`) | `events` |
| Gestos (arrastar para os lados, arrastar folhas) | `swipe actions` |
| Início | `start` |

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

## A ponte (`public/api.js`)

| Peça | O que faz |
|---|---|
| `ready` | `GET /api/me`. Sem internet, usa o último `mv.me` salvo. Com 401, `null` (mostra a tela de login). |
| `MVStore` | Armazenamento do aparelho em IndexedDB (banco `minhavida`, tabela `kv`): `minhavida`, `mv.queue`, `mv.base`, `mv.rej.`. Lê tudo para a memória ao abrir (`MVStore.ready`, que o app espera antes do primeiro desenho); `get` é imediato e `set` grava em segundo plano. Na primeira vez migra essas chaves do localStorage e as apaga de lá. Sem IndexedDB, usa o localStorage. |
| `window.claude.use('db')` | `collection().doc(mod).get()` lê de `GET /api/docs` (cache de 2 s) mandando `x-have` com a versão que o aparelho já tem de cada módulo: o servidor só devolve os que mudaram e o resto sai da cópia em `mv.base`. `set(obj)` põe o JSON na **fila** (`mv.queue`) e chama `flush()`. |
| Fila offline | Guarda o **último** estado de cada módulo. `flush()` envia um por um. Sem internet ou com 5xx/401, para e tenta de novo no evento `online`. Erros 4xx definitivos descartam o item. |
| Versões (`rev`) | Cada doc tem `rev` no D1. O `PUT` manda `x-base-rev` (a versão em que este aparelho se baseou). Se outro aparelho ou o servidor gravou antes, volta **409** com o doc atual. |
| `merge3(base, meu, deles, chave, {mod, nb})` | Junta as duas versões. Listas de itens com `id` são juntadas item a item: criado lá entra, apagado aqui continua apagado, editado nos dois lados vale o deste aparelho campo a campo. Só as listas simples que são conjuntos (`h`, `skip`, `tags`, `days`) juntam adições e remoções; `sk` junta posição por posição; os contadores do `revlog` (`n`, `a`, `t`, `nw`, `rv`, `rok`, `ry`, `ryok`) somam o que cada aparelho acrescentou; qualquer outra lista (pesos `w`, `ags`) vale inteira, a deste aparelho. Sem a base guardada (`nb`), junta os dois lados sem perder nada do outro (contador usa o maior). Depois dispara `mv:merged`, e o app troca `S[mod]` e redesenha. |
| `mv.base` | Cópia do doc na versão-base (até 1,9 MB por módulo), para o merge e para a sincronização delta. |
| `use('mcp')` | `callTool('Google Calendar', ...)` vai para `POST /api/tool/gcal/<tool>`, e `callTool('host:pluggy', ...)` vai para `/api/tool/bank/<tool>`. `watchTool` refaz a chamada a cada 5 min com a tela visível e guarda a última resposta em `mv.wcache.*`. |
| `MV` | `me()`, `busy()`, `install()`, `login()`, `logout(all)` (POST em `/auth/logout` ou `/auth/logout-all`, depois limpa `minhavida*` e `mv.*` do navegador), `rejected()` / `dropRejected(mod)` (saves recusados de vez pelo servidor, guardados em `mv.rej.<mod>`), `bankSync()`, `rates()`. |
| Avisos para o app | `mv:storage` (o `localStorage` lotou), `mv:rejected` (o servidor recusou um save de vez: 400/413). O app mostra o aviso, e `connect()` não sobrescreve o módulo recusado até um save dele dar certo. |
| Tela de login e aviso de instalar | `gate()` cobre o app quando não há sessão. O aviso "instale o app" volta 14 dias depois de "Agora não" (`mv.instnao`). |

## O servidor (`src/worker.js`, `src/bank.js`)

### Rotas

| Rota | Método | O que faz |
|---|---|---|
| `/auth/login` | GET | Gera `state` + PKCE (cookie `mv_oa`, 10 min, path `/auth`) e redireciona ao Google. Escopos: `openid email profile calendar.events`, `access_type=offline`, `prompt=consent`. |
| `/auth/callback` | GET | Confere o `state`, troca o código por tokens e confere o `id_token` (`aud` = este app, `iss` do Google, `exp`, `email_verified === true`). A primeira conta vira dona (com `OWNER_EMAIL`, só esse e-mail pode) e as outras recebem `/?erro=acesso`. Guarda o access e refresh token na linha `owner` e cria a sessão. |
| `/auth/logout` | POST | Apaga a sessão e o cookie. Só da própria origem; GET só redireciona para `/` (um link de outro site não desloga). |
| `/auth/logout-all` | POST | Apaga todas as sessões (todos os aparelhos). Exige sessão válida. |
| `/auth/dev` | GET | Só com `DEV_LOGIN=1` **e** host `localhost`/`127.0.0.1`. Entra sem Google (dona `teste@local`). |
| `/api/me` | GET | `{email, name, calendar, bank, zzz}`. `calendar` diz se há refresh token com o escopo da agenda; `bank` diz se os 3 secrets da Pluggy existem; `zzz` diz se os 3 secrets da HoYoLAB existem. |
| `/api/docs` | GET | Todos os docs: `{docs: {mod: obj}, revs: {mod: n}}`. |
| `/api/docs/:mod` | PUT | Grava um doc. `mod` precisa estar em `MODS`. Limite de 1,9 MB e o corpo tem de ser um objeto JSON. Com `x-base-rev`, a gravação é condicional (409 se mudou); sem ele, o último a gravar vence (compatibilidade). |
| `/api/tool/gcal/:tool` | POST | `list_events`, `create_event`, `update_event`, `delete_event` na agenda `primary`, fuso `America/Sao_Paulo`. |
| `/api/tool/bank/contas` | POST | Contas e saldos direto da Pluggy. |
| `/api/bank/sync` | POST | Sincroniza o banco agora (veja abaixo). |
| `/api/rates` | GET | CDI, Selic, IPCA e Focus (cache de 12 h em `kv.rates`). |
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
- `PUT /api/docs/:mod` mede o corpo em bytes UTF-8 (limite 1,9 MB; o D1 aceita 2 MB por valor).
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

### Taxas (`rates`)

O `api.bcb.gov.br` e o `olinda.bcb.gov.br` recusam (403) pedidos vindos da Cloudflare. Por isso:
- O servidor tenta o BC e, se falhar, usa a **BrasilAPI** (`/api/taxas/v1`), que traz CDI e Selic, mas não o Boletim Focus.
- `MV.rates()` no navegador completa o que faltar buscando direto no BC, que libera CORS.
- O navegador guarda a resposta em `minhavida.rates`.

## Offline e cache (`public/sw.js`)

- **Pré-cache:** `/`, `/api.js`, `/manifest.webmanifest` e os ícones.
- **Páginas e arquivos do próprio site:** "rede primeiro" com limite de 4 s. Se a rede falhar ou demorar, usa o cache; a resposta que chegar depois ainda atualiza o cache (`e.waitUntil`).
- **Imagens (`/zzz/img/*`, `/icons/*`):** "cache primeiro" num cache próprio (`mv-img-1`) que sobrevive às publicações. O `_headers` também manda `Cache-Control: public, max-age=2592000` para elas.
- **Google Fonts:** "cache primeiro".
- **`/api/*` e `/auth/*`:** nunca passam pelo cache.
- **Ao publicar:** a versão `V` nova faz o service worker apagar os caches antigos (`activate`), menos o das imagens. `_headers` impede o cache do próprio `sw.js` (`no-cache`), para o navegador sempre achar a versão nova.

## Segurança: resumo

- **Segredos:** só em `wrangler secret` (nuvem) e `.dev.vars` (local), nunca no código. A lista está em [OPERACAO.md](OPERACAO.md#segredos).
- **Login:** OAuth com PKCE e `state`. O cookie é `HttpOnly; Secure; SameSite=Lax` e o D1 guarda só o hash da sessão.
- **Banco:** **somente leitura**. O app nunca move dinheiro e só usa `GET` na Pluggy (além do `POST /auth` para obter a chave).
- **Aviso da Pluggy:** o segredo vai no caminho da URL e é comparado com `timingSafeEqual`. Qualquer erro devolve 404 genérico.
- **Cabeçalhos** (`public/_headers`): `Content-Security-Policy` (só a própria origem, Google Fonts e as APIs do Banco Central; scripts e estilos embutidos ainda exigem `'unsafe-inline'` enquanto o app for um HTML só), `Strict-Transport-Security`, `X-Frame-Options: DENY`, `nosniff`, `Referrer-Policy: same-origin`, `Permissions-Policy` sem câmera, microfone ou localização. As respostas da API (geradas pelo Worker) levam os mesmos cabeçalhos básicos e o HSTS.
- **Tokens do Google:** com o segredo `TOKEN_ENC_KEY`, o access e o refresh token ficam cifrados no D1 (AES-256-GCM, prefixo `enc1:`). Tokens antigos em texto puro são cifrados na próxima leitura.
- **Sessões:** "Sair de todos os aparelhos" (Mascote e ajustes) apaga todas as sessões; precisa de dois toques.
- **Tela de entrada:** o app "não verificado" do Google aparece no login porque o projeto OAuth está em produção sem verificação. É esperado para uso pessoal.
