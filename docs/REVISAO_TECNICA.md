# Revisão Técnica Completa — Minha Vida

**Data da auditoria:** 07/12/2026  
**Escopo analisado:** arquitetura completa, backend Cloudflare Worker (`src/worker.js`, `src/bank.js`, `src/zzz.js`, `src/http.js`), esquema D1 (`migrations/`), frontend monolítico (`src/app.html`), ponte cliente/offline (`public/api.js`), PWA/Service Worker (`public/sw.js`, `public/_headers`, `public/manifest.webmanifest`), ferramentas de build/validação (`tools/`) e servidor MCP auxiliar (`extras/pluggy-mcp/server.mjs`).

---

## Sumário Executivo

O **Minha Vida** é um PWA pessoal surpreendentemente sofisticado para uma base sem frameworks e com praticamente zero dependências de runtime. A engenharia tem méritos reais e incomuns: OAuth 2.0 com PKCE + `state`, sessões armazenadas apenas como hash SHA-256, validação de webhook em tempo constante (`timingSafeEqual`), proteção contra SSRF na importação de gacha, motor FSRS-5 com cálculo de gradiente analítico e otimizador Adam em JS puro, e sincronização com controle de concorrência otimista (`rev` + merge de 3 vias).

Por outro lado, o crescimento rápido do produto — que nasceu como um *artifact* de página única (~350 KB) e hoje já passa de **4.550 linhas / 441 KB num único HTML**, somado a integrações pesadas (Google Agenda, Pluggy Open Finance, Banco Central e HoYoLAB/ZZZ + 4,24 MB de imagens) — levou a arquitetura original além do seu ponto ótimo. Hoje existem **riscos reais de perda silenciosa de dados**, **bugs lógicos concretos**, **lacunas de segurança (especialmente XSS/CSP e CSRF)** e **gargalos estruturais de performance** tanto no navegador quanto no plano gratuito da Cloudflare.

| Dimensão | Avaliação Atual | Principal Risco / Gargalo |
|---|---|---|
| **Segurança** | Média (boa base de auth, frágil no cliente/headers) | Ausência total de CSP, pontos de XSS/injeção via `innerHTML` e `onerror`, tokens Google em texto claro no D1, CSRF em `/auth/logout` e bypass de `Origin` ausente |
| **Confiabilidade / Bugs** | Média-Baixa em cenários de borda | `merge3` corrompe arrays numéricos posicionais (`sk`, pesos FSRS), perda de dados quando `localStorage` lota ou doc > 400 KB, exclusão de conta fixa não apaga transações ligadas, `lock` do cron pode apagar trava de outra execução |
| **Performance** | Boa no início, degrada com uso | `localStorage` síncrono serializando o app inteiro a cada save, `innerHTML` total a cada tecla digitada em buscas, limites de CPU (10 ms) e subrequests (50) do Worker no plano grátis |
| **Manutenibilidade** | Baixa | Monólito de 4.551 linhas sem tipagem, build baseado em 17 substituições de string para manter compatibilidade com v1 aposentada, lógica duplicada entre cliente e servidor, zero testes unitários/CI |

---

## 1. Radiografia da Construção e Arquitetura Atual

### 1.1 Métricas do Repositório

| Componente | Arquivo(s) | Tamanho | Papel |
|---|---|---:|---|
| Frontend fonte | `src/app.html` | ~431 KB (~4.551 linhas) | HTML + CSS (~868 linhas) + JS de todas as 8 áreas (inclui 113 SVGs inline e FSRS-5) |
| Frontend gerado | `public/index.html` | ~430 KB | Gerado via substituições textuais em `tools/build.mjs` |
| Ponte API / Offline | `public/api.js` | ~21 KB (402 linhas) | Simula `window.claude`, gerencia fila offline, `merge3`, login gate e fallback do BC |
| Service Worker | `public/sw.js` | ~1,6 KB (40 linhas) | Cache *network-first* com timeout de 4 s para tudo na mesma origem |
| Worker principal | `src/worker.js` | ~18,7 KB (341 linhas) | Roteamento `/auth/*`, `/api/*`, `/hooks/*`, OAuth Google, D1 docs, Google Agenda |
| Open Finance / BC | `src/bank.js` | ~23,4 KB (388 linhas) | Pluggy (contas, transações, investimentos, faturas), categorização, taxas BCB/BrasilAPI |
| Integração ZZZ | `src/zzz.js` | ~28,1 KB (~648 linhas) | HoYoLAB Battle Chronicle, MD5 + Dynamic Secret, times Shiyu/DA, histórico de gacha |
| Assets ZZZ | `public/zzz/*` | ~4,42 MB (412 imagens `.webp` + 5 JSONs) | Catálogo estático (`dados.json` = 150 KB) + retratos e ícones |
| Banco de dados | D1 (`migrations/*.sql`) | 4 tabelas | `owner`, `sessions`, `docs` (1 blob JSON por módulo), `kv` |

### 1.2 Fluxo Arquitetural Atual

```mermaid
flowchart LR
  subgraph Client["Navegador / PWA"]
    UI["index.html (440 KB monolítico)<br/>Estado global S + innerHTML total"]
    API["api.js<br/>Fila offline + merge3 + shim window.claude"]
    LS["localStorage (~5 MB limite)<br/>minhavida + mv.base + mv.queue + wcache"]
    SW["sw.js<br/>Network-first 4s"]
  end

  subgraph CF["Cloudflare Workers + D1"]
    W["worker.js<br/>Auth / API / Hooks / Cron"]
    B["bank.js (Pluggy + BCB)"]
    Z["zzz.js (HoYoLAB)"]
    D1[("SQLite D1<br/>docs (JSON <= 1.9MB)<br/>owner / sessions / kv")]
  end

  UI --> LS
  UI --> API
  API --> LS
  API -->|HTTPS + Cookie mv_s| W
  W --> D1
  W --> B
  W --> Z
```

### 1.3 Pontos Fortes da Arquitetura Atual
- **Custo operacional zero e baixa latência de borda:** Cloudflare Workers + Assets + D1 elimina servidores ociosos e simplifica o deploy.
- **Segurança de autenticação bem pensada na base:** uso de OAuth 2.0 com PKCE (`S256`) + `state`, cookie `HttpOnly; Secure; SameSite=Lax`, e armazenamento apenas do hash SHA-256 do token de sessão no banco.
- **Banco somente leitura e defesa contra SSRF:** `src/bank.js` nunca executa operações financeiras de escrita, e `importZzzGacha()` em `src/zzz.js` valida o host e reconstrói a URL base fixa em vez de fazer `fetch` direto na URL fornecida pelo usuário.
- **Modelo *offline-first* funcional:** o app abre instantaneamente sem internet e reconcilia divergências entre dispositivos com revisões (`rev`).
- **Higiene de segredos:** `.dev.vars` e `secrets/` estão devidamente fora do controle de versão do Git.

---

## 2. Vulnerabilidades de Segurança

### Resumo das Vulnerabilidades

| ID | Severidade | Local | Vulnerabilidade |
|---|---|---|---|
| SEC-01 | **Alta** | `public/_headers`, `src/app.html` | Ausência total de `Content-Security-Policy` (CSP) e `HSTS`, aliada a uso extensivo de `innerHTML` e handlers inline |
| SEC-02 | **Alta** | `src/app.html:2543`, `3046`, `1424+`, `4249` | Pontos de Stored/DOM XSS e injeção de atributo (`openDeck`, `zImg` `onerror`, restauração de backup sem validação de schema) |
| SEC-03 | **Média-Alta** | `migrations/0001_init.sql`, `src/worker.js:121-122` | `access_token` e `refresh_token` do Google Calendar armazenados em texto claro no D1 |
| SEC-04 | **Média** | `src/worker.js:111-119` | Validação incompleta do `id_token` (`aud`/`iss`/`exp` ignorados, `email_verified === false` aceita `undefined`) + risco de TOFU sem allowlist |
| SEC-05 | **Média** | `src/worker.js:126-130`, `163-166` | Proteção CSRF incompleta (aceita `Origin` ausente em mutações + `/auth/logout` via `GET`) |
| SEC-06 | **Média** | `src/worker.js:44-55`, `62-65` | Segredo do webhook da Pluggy trafegando na URL + headers de segurança ausentes nas respostas dinâmicas do Worker |
| SEC-07 | **Baixa-Média** | `src/worker.js:66-73` | `decodeURIComponent` sem `try/catch` ao ler cookies (crash 500 / DoS trivial por cookie malformado) |
| SEC-08 | **Baixa-Média** | `src/worker.js:142-158` | Sessões de 180 dias sem mecanismo para listar/revogar outros aparelhos conectados |

---

### Detalhamento e Remediação

#### SEC-01 — Ausência de Content-Security-Policy (CSP) e HSTS
- **Onde:** `public/_headers` e `src/worker.js`.
- **Problema:** `public/_headers` define `X-Frame-Options`, `X-Content-Type-Options`, `Referrer-Policy` e `Permissions-Policy`, mas **não define `Content-Security-Policy` nem `Strict-Transport-Security`**. Além disso, `_headers` no Cloudflare Assets **não se aplica** às respostas geradas diretamente por `src/worker.js` (`/api/*`, `/auth/*`). Como todo o código JS e CSS vive inline dentro de `public/index.html` e usa `onerror="..."` em `<img>`, hoje não é possível ativar uma CSP restritiva sem `'unsafe-inline'`.
- **Impacto:** Qualquer XSS em qualquer módulo compromete silenciosamente dados financeiros (Pluggy), eventos privados do Google Agenda, notas pessoais e pode executar ações autenticadas via `/api/*`.
- **Remediação:**
  1. Extrair o JS e CSS de `index.html` para arquivos externos (`.js` / `.css`) e remover handlers inline (`onerror="..."`).
  2. Aplicar CSP estrita (`default-src 'self'; script-src 'self'; style-src 'self' https://fonts.googleapis.com; font-src https://fonts.gstatic.com; img-src 'self' data:; connect-src 'self' https://api.bcb.gov.br https://olinda.bcb.gov.br; object-src 'none'; base-uri 'self'; frame-ancestors 'none'`) e `Strict-Transport-Security: max-age=31536000; includeSubDomains`.
  3. Adicionar função central de headers de segurança no `worker.js` para todas as respostas dinâmicas.

#### SEC-02 — Pontos de Injeção de Atributo / DOM XSS no Frontend
- **Onde:**
  - `src/app.html:2543` (`openDeck`): passa `d.name` **sem `esc()`** como segundo argumento (`label`) de `sheet(...)`, interpolado diretamente em `aria-label="${label}"` (`src/app.html:3901`). Um nome de baralho contendo aspas escapa do atributo HTML.
  - `src/app.html:3046` (`zImg`): `onerror="this.remove();this.parentNode.textContent='${init}'"`. Embora `init` passe por `esc()`, o navegador decodifica entidades HTML (`&#39;` → `'`) **antes** de executar o JavaScript do atributo `onerror`, quebrando a string JS caso haja apóstrofo nas iniciais.
  - `src/app.html:1424, 1431, 1436, 1441, 1510, 1748, 1871, 2528, 4077`: diversos atributos (`data-id`, `value`, `style="--c:var(--${...})"`) são interpolados **sem `esc()`** assumindo que `id` e `color` sempre vêm de `uid()`/`GCOL`. Porém, `bkload` (`src/app.html:4249`) e `connect()` (`src/app.html:1399`) carregam JSON arbitrário sem validar o formato dos campos de cada item (exceto `fixNG()` para grupos de notas).
  - `src/app.html:983` vs `1380`: na leitura inicial de `localStorage` (`minhavida.prefs`), `PREF.img` aceita `/^data:image\//` (incluindo `image/svg+xml`), enquanto `prefFrom()` exige corretamente `/^data:image\/(png|jpeg|webp);base64,/`.
- **Remediação:**
  1. Escapar `label` dentro da própria função `sheet()` (`aria-label="${esc(label)}"`) e escapar **todo** valor interpolado em atributos HTML (incluindo `id`, `color`, `d`).
  2. Substituir `onerror="..."` em `zImg` por um listener delegado `document.addEventListener('error', ..., true)` em fase de captura.
  3. Validar/sanitizar todos os campos (`id`, `color`, `icon`, tipos primitivos) na restauração de backup (`bkload`) e na hidratação de documentos, unificando a validação de `PREF.img` para `png|jpeg|webp`.

#### SEC-03 — Tokens OAuth do Google em Texto Claro no D1
- **Onde:** `migrations/0001_init.sql:7-9` e `src/worker.js:121-122, 245, 257`.
- **Problema:** `access_token` e `refresh_token` (com permissão de leitura e escrita no Google Agenda) ficam gravados em texto puro na tabela `owner`.
- **Impacto:** Qualquer exposição de dump/backup do banco D1 ou acesso indevido ao painel concede acesso persistente à agenda Google do proprietário.
- **Remediação:** Criptografar `access_token` e `refresh_token` com **AES-256-GCM** usando a Web Crypto API nativa do Worker e uma chave dedicada via `wrangler secret put TOKEN_ENC_KEY`.

#### SEC-04 — Validação Incompleta do `id_token` e Risco de TOFU no Primeiro Login
- **Onde:** `src/worker.js:80-85, 111-119`.
- **Problema:**
  1. `jwtPayload(tok.id_token)` decodifica o payload sem validar `aud === env.GOOGLE_CLIENT_ID`, `iss` (`https://accounts.google.com` ou `accounts.google.com`) nem `exp`.
  2. A linha 112 verifica `if (!id.email || id.email_verified === false)`, o que **permite passar** se `email_verified` vier ausente (`undefined`). O correto é `id.email_verified !== true`.
  3. O modelo TOFU (*Trust On First Use*) torna a primeira conta Google que acessar uma instância recém-criada dona permanente do app. Como o Worker é publicado em URL pública (`workers_dev: true`), um terceiro que acessar um novo deploy antes do dono assumiria a propriedade.
- **Remediação:** Validar `id.aud === env.GOOGLE_CLIENT_ID`, `iss`, `exp > Date.now() / 1000`, `id.email_verified === true`, e suportar um segredo opcional `OWNER_EMAIL` que restringe quem pode inicializar a linha `owner`.

#### SEC-05 — Proteção CSRF Incompleta em `/api/*` e Logout CSRF
- **Onde:** `src/worker.js:126-130, 163-166`.
- **Problema:**
  1. Na linha 165, `if (o && o !== url.origin)` só bloqueia se o cabeçalho `Origin` estiver presente. Se uma requisição mutante chegar sem `Origin`, ela passa.
  2. `/auth/logout` é um `GET` sem proteção CSRF: qualquer link ou redirecionamento externo em outro site consegue encerrar a sessão do usuário (Logout CSRF).
  3. As rotas `POST` aceitam qualquer `Content-Type`, engolindo falhas de parsing via `req.json().catch(() => ({}))`.
- **Remediação:**
  1. Em requisições mutantes (`POST`, `PUT`, `DELETE`, `PATCH`), exigir `Origin === url.origin` **ou** `Sec-Fetch-Site === 'same-origin'`, além de validar `Content-Type: application/json` (ou header customizado `X-MV-Client: 1`).
  2. Transformar `/auth/logout` em `POST` (acionado via `fetch` em `MV.logout()`).

#### SEC-06 — Segredo do Webhook na URL e Headers Dinâmicos
- **Onde:** `src/worker.js:44-55, 62-65`.
- **Problema:** Passar `HOOK_SECRET` no *pathname* da URL (`/hooks/pluggy/<segredo>`) expõe o segredo em logs de observabilidade da Cloudflare (`"observability": { "enabled": true }` em `wrangler.jsonc`!), proxies intermediários e histórico do painel da Pluggy. Além disso, o payload do webhook não tem limite de tamanho antes de `req.json()`.
- **Remediação:** Se a Pluggy suportar cabeçalho customizado ou assinatura HMAC, migrar o segredo para header; enquanto depender de URL, garantir que o logger/observability não persista o path completo de `/hooks/*` e validar `Content-Length` antes de ler o corpo.

#### SEC-07 — `URIError` Não Tratado ao Decodificar Cookies
- **Onde:** `src/worker.js:70`.
- **Problema:** `decodeURIComponent(part.slice(i + 1).trim())` não está envolvido em `try/catch`. Qualquer cookie contendo `%` malformado (por exemplo, deixado por uma extensão ou ferramenta no domínio) faz **todas** as requisições `/api/*` e `/auth/*` falharem com HTTP 500.
- **Remediação:** Envolver `decodeURIComponent` em `try/catch`, ignorando apenas o cookie malformado.

#### SEC-08 — Gestão de Sessões de Longa Duração
- **Onde:** `src/worker.js:18, 142-158`.
- **Problema:** Sessões duram 180 dias com renovação deslizante e não existe tela/endpoint para listar dispositivos conectados ou revogar todas as sessões (ex.: em caso de perda ou roubo de celular).
- **Remediação:** Adicionar `POST /auth/logout-all` (`DELETE FROM sessions`) acessível em *Mascote e ajustes*, e considerar reduzir `SESSION_DAYS` para 30–60 dias com renovação real do cookie (ver BUG-03).

---

## 3. Bugs Funcionais e de Lógica de Programação

### Resumo dos Bugs Encontrados

| ID | Gravidade | Local | Descrição Resumida |
|---|---|---|---|
| BUG-01 | **Crítica** | `public/api.js:84-89` | `merge3` trata arrays de primitivos como conjuntos, **corrompendo vetores posicionais** (`sk` de 5 habilidades do ZZZ e vetor de 19 pesos do FSRS) |
| BUG-02 | **Crítica** | `public/api.js:47-51, 118, 127-130` | Perda silenciosa de dados quando `localStorage` excede 5 MB, quando um doc passa de 400 KB em conflito 409, ou quando o servidor retorna 400/413 |
| BUG-03 | **Alta** | `src/worker.js:156` | Renovação deslizante atualiza `expires` no D1, mas **nunca reenvia `Set-Cookie`**, fazendo a sessão expirar no navegador após 180 dias mesmo ativa |
| BUG-04 | **Alta** | `src/app.html:3968` vs `3982` | Excluir uma conta fixa (`bills`) **nunca remove** os lançamentos (`tx`) associados por divergência de formato do campo `bill` (`id` vs `id@YYYY-MM`) |
| BUG-05 | **Alta** | `src/bank.js:267-335`, `src/zzz.js:164-171` | `finally` deleta a trava global `lock`/`zzz_lock` sem checar ownership, podendo apagar a trava de uma execução concorrente após timeout de 120 s |
| BUG-06 | **Alta** | `src/app.html:1118, 3449` | `pSyncServer()` e `zSyncNow()` chamam `connect()` sem rodar `flushSaves()`, podendo **sobrescrever edições locais pendentes no debounce** |
| BUG-07 | **Média-Alta** | `src/bank.js:230-240`, `src/app.html:1132-1136` | `pairTransfers` / `pFix` não marca saídas já pareadas, gerando pareamento duplicado em transferências de mesmo valor |
| BUG-08 | **Média-Alta** | `src/worker.js:185-186` | Limite de 1,9 MB mede `body.length` (caracteres UTF-16) em vez de bytes UTF-8; textos com acentos podem estourar o limite de 2 MB do D1 com erro 500 |
| BUG-09 | **Média** | `src/worker.js:268-271` | `gcal()` recebe HTTP 401 do Google e joga erro `needs_reauth` imediatamente em vez de tentar 1 refresh automático com `refresh_token` |
| BUG-10 | **Média** | `src/bank.js:94` | `.slice(0, 80)` após concatenar `parc` **corta fora o indicador de parcela `(3/12)`** em descrições longas de cartão |
| BUG-11 | **Média** | `src/bank.js:152` | `faturas()` aplica `.slice(0, 13)` no agregado de **todos os cartões juntos** em vez de por cartão |
| BUG-12 | **Média** | `src/bank.js:283-301` | `bank.skip` é lido antes de chamar a Pluggy; transações excluídas pelo usuário durante o sync são reimportadas |
| BUG-13 | **Média** | `src/bank.js:358-380` | Fallback da BrasilAPI não valida `selic`/`ipca` (`NaN` vira `null` e fica em cache por 12 horas) |
| BUG-14 | **Média** | `src/zzz.js:349, 402, 406-411, 604-648` | Importação de gacha limitada a 200 puxadas/canal (descarta silenciosamente), sort lexicográfico de IDs numéricos, pity de motor não atualizado e `syncZzzChronicleGacha` sem trava/rate-limit |
| BUG-15 | **Média** | `src/app.html:3986, 3992` | `num()` multiplica por 1000 valores com 3+ casas decimais após vírgula; `splitCSV` não trata aspas escapadas (`""`) |
| BUG-16 | **Média** | `src/app.html:3189-3192` | Planejador de farm do ZZZ ignora `cfg.nhDone` (as 3 Caças Notórias grátis já feitas na semana) |
| BUG-17 | **Baixa-Média** | `src/app.html:1913, 3978, 3984` | `setTimeout(render, 420)` após marcar tarefa/conta/hábito sobrescreve digitação ou cliques feitos durante os 420 ms seguintes |
| BUG-18 | **Baixa** | `src/app.html:2480` | Otimizador FSRS (`sOptRun`) mede redução de perda no mesmo conjunto de treino (risco de sobreajuste em históricos pequenos de 300–500 revisões) |

---

### Detalhamento dos Principais Bugs

#### BUG-01 — `merge3` Corrompe Arrays Numéricos Posicionais (`sk` e Pesos FSRS)
Em `public/api.js:84-89`, qualquer array cujos elementos são primitivos é mesclado como um **conjunto (Set)**:
```js
if (m.concat(t).every(x => x === null || typeof x !== 'object')) {
  const k = x => JSON.stringify(x), bs = new Set(bb.map(k)), ms = new Set(m.map(k)), ts = new Set(t.map(k));
  const out = t.filter(x => !(bs.has(k(x)) && !ms.has(k(x))));
  for (const x of m) if (!bs.has(k(x)) && !ts.has(k(x))) out.push(x);
  return out;
}
```
Isso funciona para listas de strings únicas (`bank.skip`, `hist[].h`), **mas quebra completamente arrays posicionais** onde ordem e repetição importam:
- `rec.sk` no módulo ZZZ (`[1, 1, 1, 1, 1]`): se a base era `[1,1,1,1,1]`, o aparelho altera a habilidade 0 para `5` (`[5,1,1,1,1]`) e o servidor (HoYoLAB) altera a habilidade 2 para `3` (`[1,1,3,1,1]`), o resultado vira **`[1, 1, 3, 1, 1, 5]`** (6 elementos, desalinhando todas as habilidades).
- `S.hist` item `_w.w` (19 pesos float do FSRS-5): um conflito pode produzir array com comprimento `!= 19`, fazendo `wNow()` descartar silenciosamente os pesos personalizados.
- `revlog[].a` (`[0, 0, 0, 0]` — contadores dos 4 botões Errei/Difícil/Bom/Fácil!): em caso de estudo em dois dispositivos no mesmo dia, o vetor de 4 contadores é tratado como Set e perde/duplica elementos!
- **Correção:** Restringir merge de conjunto apenas a chaves explicitamente configuradas como conjuntos (ex.: `h`, `skip`, `tags`, `days`), tratando arrays numéricos posicionais (`sk`, `w`, `a`, `ags`) como valores atômicos (ou merge por índice/soma no caso de `revlog.a`).

#### BUG-02 — Perda Silenciosa de Dados em `localStorage`, Conflitos > 400 KB e Erros 4xx
1. `setBase()` (`public/api.js:50`) descarta `body` quando `body.length >= 400000`. Quando ocorre um conflito HTTP 409 num módulo grande (`cards`, `hist`, `tx`, `zzz`), a linha 118 cai em `Object.assign({}, theirs, mine)` — que **substitui integralmente `theirs.items` por `mine.items`**, apagando todas as alterações feitas em outro dispositivo ou pela sincronização do banco/HoYoLAB.
2. `saveQueue()` e `setBase()` (`public/api.js:47, 51`) e `local.save()` (`src/app.html:1361`) engolem silenciosamente `QuotaExceededError`. Se o `localStorage` atingir ~5 MB offline, as alterações não ficam salvas na fila nem no disco local e desaparecem ao fechar a aba.
3. Em `flush()` (`public/api.js:127-130`), se o servidor rejeitar um `PUT` com `400` ou `413` (`too_large`), a fila simplesmente executa `delete queue[mod]` sem alertar de forma persistente nem oferecer recuperação.
- **Correção:** Migrar o armazenamento local (`minhavida`, `mv.base`, `mv.queue`) de `localStorage` para **IndexedDB** (limite de centenas de MB/GB e assíncrono), remover o teto de 400 KB da base de merge e sinalizar visualmente qualquer falha definitiva de sincronização sem descartar silenciosamente a fila.

#### BUG-03 — Sessão no Navegador Nunca Renova o Cookie
Em `src/worker.js:156`, quando falta menos de 150 dias para expirar, o servidor faz `UPDATE sessions SET expires = ...`, mas **não anexa `Set-Cookie` na resposta HTTP**. O navegador mantém o `Max-Age` original do dia do login e apaga o cookie exatamente após 180 dias.
- **Correção:** Quando `session()` estender `expires` no D1, retornar um flag/header para que a resposta de `/api/*` inclua o novo `Set-Cookie: mv_s=...; Max-Age=...`.

#### BUG-04 — Exclusão de Conta Fixa Deixa Transações Órfãs
Em `src/app.html:3982`, ao marcar uma conta fixa como paga, o lançamento é criado com `bill: bl.id + '@' + m`. Porém, em `remove()` (`src/app.html:3968`), a limpeza faz:
```js
if (mod === 'bills') S.tx = S.tx.filter(x => x.bill !== id), save('tx');
```
Como `x.bill` tem o sufixo `@YYYY-MM`, a comparação `x.bill !== id` é sempre verdadeira e **nenhuma transação é removida**.
- **Correção:** Usar `!(x.bill === id || String(x.bill || '').startsWith(id + '@'))` e guardar as transações removidas no closure de *Desfazer* (`toast`).

#### BUG-05 — Trava (`lock` / `zzz_lock`) Pode Liberar Lock de Outra Execução
Em `src/bank.js:267, 335` e `src/zzz.js:164, 168`: a trava expira após 120 s. Se a execução A demorar mais que 120 s (ex.: timeout de API externa sem `AbortSignal.timeout`), a execução B assume o lock; quando A termina, o `finally` executa `DELETE FROM kv WHERE k = 'lock'` sem checar se o lock ainda pertence a A, liberando a trava de B prematuramente.
- **Correção:** Gerar um `lockId = rand(12)` único por execução, gravá-lo em `kv.v`, liberar com `DELETE FROM kv WHERE k = 'lock' AND v = ?` e adicionar `AbortSignal.timeout(15000)` em **todos** os `fetch()` externos (`pluggy`, `gcal`, `googleToken`, `hoyoReq`, `importZzzGacha`).

#### BUG-06 — Race Condition Entre Debounce de Save e `connect()`
`pSyncServer()` (`src/app.html:1118`) e `zSyncNow()` (`src/app.html:3449`) chamam `await connect()` logo após a sincronização. `MV.bankSync()` e `MV.zzzSync()` chamam `flush()` na fila da ponte `api.js`, mas **não** chamam `flushSaves()` em `app.html`. Qualquer alteração aguardando os timers de debounce (600 ms ou 5 s no Estudo, ou 400 ms nas Notas) ainda não foi enviada para `api.js` e acaba sendo sobrescrita em memória por `connect()`.
- **Correção:** Chamar `flushSaves()` antes de qualquer `MV.bankSync()`, `MV.zzzSync()`, `MV.zzzGacha()` ou `connect()` disparado por `visibilitychange`.

#### BUG-07 — `pairTransfers` Reutiliza a Mesma Saída para Múltiplas Entradas
Em `src/bank.js:230-240` (e duplicado em `src/app.html:1132-1136`):
```js
const o = outs.find(y => y.bank && i.bank && y.bank !== i.bank && Math.abs(+y.amount - +i.amount) < 0.005 && Math.abs(dd(y.date, i.date)) <= 1);
```
Se houver duas transferências de mesmo valor no mesmo dia ou em dias consecutivos (ex.: dois PIX de R\$ 200,00), duas entradas podem casar com a **mesma** saída `o`, deixando a segunda saída sem ser marcada como `Transferências` (inflando gastos do mês) ou marcando erroneamente uma receita legítima de mesmo valor.
- **Correção:** Manter um `Set` de `usedOuts` para garantir pareamento 1-para-1.

#### BUG-08 a BUG-16 (Destaques Adicionais)
- **UTF-8 vs UTF-16 (`worker.js:186`):** Checar `enc.encode(body).byteLength > 1_850_000` (e `Content-Length` antecipadamente) para não estourar o limite de 2 MB do D1.
- **`gcal()` 401 (`worker.js:268-271`):** Ao receber 401, limpar `access_token` e fazer 1 retry com `gAccess(env)` antes de exigir reautenticação do usuário.
- **Parcelas cortadas (`bank.js:94`):** Montar `desc` como `desc.slice(0, Math.max(0, 80 - parc.length)) + parc`.
- **Faturas por cartão (`bank.js:152`):** Aplicar o limite de 13 faturas *dentro* do loop por cartão, não no array global.
- **`syncZzzChronicleGacha` (`zzz.js:604`):** Adicionar `zzz_lock` e controle de intervalo mínimo (`GAP`), além de limitar subrequests por chamada (43 subrequests atuais beiram o teto de 50 do Cloudflare Free tier).
- **Sort de gacha (`zzz.js:402, 410, 641`):** Comparar IDs via `BigInt` (ou tamanho + lexicográfico) em vez de `localeCompare` puro; atualizar também `pityW` (canal 3001).

---

## 4. Problemas de Performance, Limites e Escalabilidade

### 4.1 Frontend e Experiência do Usuário

1. **Destruição Total do DOM (`innerHTML`) a Cada Interação e a Cada Tecla Digitada**
   - `render()` (`src/app.html:3887-3898`) substitui o `innerHTML` inteiro de `#snav`, `#tbar` e `#main` a cada mudança de estado.
   - Nas buscas de **Notas (`#nq`)**, **Cards (`#cq`)**, **Agentes ZZZ (`#z-aq`)** e **Motores ZZZ (`#z-wq`)** (`src/app.html:4389-4394`), cada caractere digitado destrói o próprio `<input>` focado e tenta re-focar com `setSelectionRange`. Isso causa:
     - Piscada/fechamento do teclado virtual em celulares iOS/Android;
     - Quebra de composição IME (acentos `á`, `ã`, `ç` no Windows/macOS/mobile);
     - Travamentos crescentes conforme `S.cards` ou `S.notes` crescem.
2. **Serialização Síncrona Completa do `localStorage` a Cada `save()`**
   - `local.save()` (`src/app.html:1361`) executa `localStorage.setItem('minhavida', JSON.stringify(S))` no fio principal para **todos os 11 módulos juntos** a cada alteração (até a cada resposta de flashcard ou a cada 400 ms editando uma nota).
   - Somado a `mv.base` (até 400 KB por módulo) e `mv.queue`, o uso de `localStorage` multiplica o tamanho real dos dados em **2× a 3×**, aproximando o app rapidamente do teto de ~5 MB.
3. **Complexidade $O(N^2)$ e Recomutações Pesadas no Render**
   - **`merge3` (`public/api.js:55-61`):** chama `same(a, b)` → `stable(a)` (serialização recursiva com ordenação de chaves) em **cada nó da árvore** durante um merge. Em documentos grandes (`cards`, `tx`, `hist`), isso gera dezenas de MB de strings temporárias e congela a UI.
   - **Aba Hábitos (`V.habitos`):** a cada clique de marcação, recalcula toda a curva Loop de 90 dias + mapa de calor de 371 dias (`371 × N hábitos`, chamando `parse()`/`addDays()` milhares de vezes).
   - **Aba Estudos (`sStats` → `sOptHTML`):** `hPack(null)` decodifica e percorre **todo o `S.hist`** em cada render da aba de estatísticas só para exibir o total `m`. E `fOpt()` executa 200 épocas de Adam + backprop no fio principal (mesmo cedendo a cada 40 ms, causa engasgos em celulares) em vez de rodar em um **Web Worker**.
   - **Aba ZZZ (`zAgentesView`, `zMotoresView`):** chama `zAgRec(a.id)` (busca linear `S.zzz.find`) dentro de `.filter()`, dentro do comparador de `.sort()` ($O(N \log N \times M)$) e novamente em `.map()`. Um simples `new Map()` antes do filtro reduz isso para $O(N \log N)$.
   - **Aba Hoje (`V.hoje` → `zTodayCard`):** dispara `zInit()` que baixa 5 JSONs (~180 KB, incluindo `dados.json` de 150 KB) e força um segundo `render()` completo da tela inicial mesmo quando o usuário só quer ver agenda e tarefas.
   - **Timer ZZZ em background (`zStartTick`, `src/app.html:3132`):** roda `setInterval` de 1 em 1 segundo mesmo com a aba oculta (`document.visibilityState === 'hidden'`), drenando bateria no celular.
4. **Payload Monolítico e Estratégia de Cache Subótima**
   - `public/index.html` tem **440 KB sem minificação** (incluindo ~113 ícones SVG inline e módulos inteiros que o usuário talvez nem abra naquela visita). Qualquer correção de 1 linha invalida os 440 KB inteiros.
   - `public/sw.js` usa `fresh()` (*network-first* com timeout de 4 s) para **todas** as requisições da mesma origem, incluindo as **412 imagens estáticas WebP** de `public/zzz/img/` (4,24 MB) e os JSONs estáticos de ZZZ. Em redes móveis lentas, o navegador espera até 4 segundos antes de servir imagens que já estão no cache. Além disso, `c.put()` não é aguardado com `e.waitUntil()` nem cancela o `fetch` pendente via `AbortController`.

### 4.2 Backend (Cloudflare Workers + D1)

1. **Violação do Limite de CPU do Plano Grátis (10 ms) e Arquitetura de Documentos Monolíticos**
   - Como documentado em `docs/DECISOES.md:67`, `syncBank` já consome **~17 ms de CPU** quando há dados novos (acima do teto oficial de 10 ms do plano Workers Free — hoje tolerado por burstable CPU, mas sujeito a `Error 1102: Worker exceeded CPU time limit` conforme o histórico `tx` cresce).
   - **Causa raiz:** toda a tabela `tx` vive num único JSON gigante em `docs`. A cada sync, o Worker faz `JSON.parse` de todo o histórico, roda `learnRules`, recategoriza todos os itens, executa `pairTransfers` em $O(N^2)$ sobre todo o histórico e faz `JSON.stringify` do documento inteiro novamente!
2. **Risco de Estouro do Limite de Subrequests (50/invocação no plano Free)**
   - `syncBank` faz chamadas sequenciais em loop: itens + contas + até 25 páginas de transações por conta + até 5 páginas de investimentos por item + faturas por cartão + consultas D1.
   - `syncZzz` faz chamadas para card, index, note, basic, lotes de 8 agentes, Shiyu, Deadly Assault, gacha detail e páginas de gacha; e `syncZzzChronicleGacha` pode disparar **43+ requisições HTTP sequenciais** numa única invocação.
   - Além do teto de subrequests, loops `for ... await` estritamente sequenciais (ex.: contas em `bank.js:79`, investimentos em `bank.js:121`, lotes de 8 agentes em `zzz.js:193`) multiplicam desnecessariamente a latência total (wall time).
3. **Transferência Completa de Dados em `GET /api/docs`**
   - `GET /api/docs` devolve **todos os 13 documentos completos** em uma única resposta JSON, toda vez que o app volta para primeiro plano após 30 s (`visibilitychange`), mesmo quando **nenhum `rev` mudou**!
   - **Ganho imediato simples:** adicionar `GET /api/docs?since=...` ou enviar `ETag` / mapa `{ mod: rev }` para baixar apenas os módulos cuja revisão mudou (economia de 90%+ de banda, memória e CPU no D1 e no celular).
4. **Limite de `keepalive` no `PUT` (`public/api.js:98`)**
   - `keepalive: body.length < 60000` usa comprimento UTF-16 e não considera que o limite de 64 KiB do navegador é **compartilhado entre todas as requisições `keepalive` simultâneas** (no fechamento da aba após estudar, `cards`, `decks`, `revlog` e `hist` são disparados juntos e podem ultrapassar 64 KiB combinados, falhando silenciosamente).

---

## 5. Análise da Construção, Build e Manutenibilidade

1. **Herança do Claude Artifact (`tools/build.mjs`) Tornou-se Dívida Técnica**
   - `docs/DECISOES.md:20` confirma que a v1 no claude.ai não é mais atualizada. Mesmo assim, o projeto mantém:
     - Uma camada de simulação falsa `window.claude.use('db' | 'user' | 'mcp')` em `public/api.js`;
     - Código morto no `src/app.html` para MCP local da Pluggy (`pSync`, `PDENY`, `GDENY` mencionando `claude.ai`);
     - `tools/build.mjs` aplicando **17 substituições exatas de texto** (`src/app.html` → `public/index.html`) que quebram a cada pequena refatoração e permitem facilmente que `public/index.html` fique dessincronizado de `src/app.html`.
2. **Duplicação de Regras de Negócio Entre Cliente e Servidor**
   - `PFIX`, `AUTO`, `pIncome`, `pairTransfers`/`pFix` e `descKey`/`dkey` existem duplicados em `src/bank.js` e `src/app.html`.
   - `SGS`, `FOCUS`, `brNum`, `brDate` e `focusPath` existem duplicados em `src/bank.js` e `public/api.js`.
   - `MODS` precisa ser mantido manualmente em sincronia em `src/app.html` e `src/worker.js` (e note que `bank` e `prefs` estão em `worker.js`, mas fora de `MODS` em `app.html`, exigindo tratamento especial espalhado pelo código).
   - `PCAT` no servidor (`bank.js:173`) usa códigos numéricos da Pluggy, enquanto `PCAT` no cliente (`app.html:1070`) usa regexes em inglês do legado v1.
3. **Ausência de Testes Automatizados e CI**
   - `tools/check.mjs` valida apenas sintaxe (`vm.Script` e `node --check`). Não há testes unitários para os núcleos algorítmicos críticos (`merge3`, `sched`/FSRS-5, `fGrad`, `invTax`, `categorize`, `pairTransfers`, `zBuildFarmPlan`), nem GitHub Actions rodando `build + check + test`.
4. **Ferramentas Auxiliares (`tools/zzz-dados.mjs`)**
   - Mesmo quando imagens já existem localmente e são puladas (`!FORCE_IMG`), `downloadImg()` ainda adiciona todas as 412 imagens ao array `toResize`, fazendo o script Python/Pillow reabrir todas elas a cada execução.
   - `parseAdditional()` constrói `new RegExp('\\b' + name.toLowerCase() + '\\b')` sem escapar metacaracteres regex vindos da API externa.

---

## 6. Existe uma Linguagem ou Stack Melhor e Mais Performática?

Esta é a pergunta central de arquitetura. A resposta técnica honesta exige separar **onde está o gargalo real** (arquitetura de dados + renderização DOM + I/O de rede) do que **trocar de linguagem realmente resolve**.

### 6.1 Camada 1 — Frontend (PWA no Navegador)

No navegador, todo código roda no motor JS ou em WebAssembly (WASM).

| Alternativa | Performance Real | Tamanho / Cold Load | Manutenibilidade | Veredito para o Minha Vida |
|---|---|---|---|---|
| **JavaScript Vanilla monolítico (atual)** | Rápido no boot, mas sofre com `innerHTML` total e `localStorage` síncrono | ~440 KB HTML (sem compressão) | Baixa (4.551 linhas sem tipos) | Não escala bem para a complexidade atual |
| **TypeScript + Vite + Preact (ou Svelte 5 / SolidJS)** | **Excelente** (atualizações granulares de DOM sem destruir inputs, code-splitting por rota, zero flicker) | **Menor que hoje**: shell inicial ~30–60 KB gzipped; módulos `Estudos` e `ZZZ` carregam sob demanda (*lazy load*) | **Muito Alta** (tipagem estrita compartilhada com o backend, componentes isolados por pasta) | **Melhor escolha disparada** |
| **TypeScript + React + Next.js** | Boa, mas over-engineered para PWA pessoal | Runtime maior (~50–90 KB só de base + roteador) | Alta | Mais pesado que o necessário; Preact/Svelte 5 entregam a mesma DX com fração do peso |
| **Rust → WebAssembly (Leptos / Yew / Dioxus)** | **Pior para UI comum** (custo de cruzar a ponte JS↔DOM em cada evento; só ganha em CPU pura) | **Muito maior** (binário `.wasm` de 300 KB–1,5 MB+ apenas para começar) | Curva de build/debug bem mais lenta para UI | **Não recomendado** para a interface |
| **Flutter Web / Dart** | Canvas/WASM pesado, ruim para SEO/texto nativo/acessibilidade e seleção de texto | 1,5–3 MB de runtime | Boa se quisesse app nativo iOS/Android | **Não recomendado** para PWA web-first |

> **E onde WebAssembly (Rust) *poderia* entrar no frontend?**  
> Apenas para o otimizador FSRS-5 (`fOpt`/`fGrad` sobre 15.000+ revisões), **se** um dia o histórico ficar enorme. Na prática, hoje o algoritmo já usa `Float64Array`/`Uint8Array` (o JIT V8/JavaScriptCore compila esse loop numérico quase à velocidade de código nativo — 2x a 4x de C/Rust). Mover `fOpt()` para um **Web Worker em TypeScript** já elimina 100% do travamento de interface sem adicionar toolchain de Rust/WASM.

---

### 6.2 Camada 2 — Backend (API + Cron + Sincronizações)

Aqui há duas decisões acopladas: **a linguagem** e **onde o servidor roda**.

| Alternativa | Latência / CPU | Custo | Ecossistema Cloudflare / D1 | Veredito |
|---|---|---|---|---|
| **JS puro em Cloudflare Workers (atual)** | ~1–4 ms em rotas normais; ~17 ms no `syncBank` por causa dos JSON blobs | **R\$ 0/mês** (Free tier) | Nativo | O gargalo **não é o V8/JS**, e sim a modelagem em JSON monolítico + falta de paginação/delta |
| **TypeScript + Hono em Cloudflare Workers + D1 Normalizado** | **1–3 ms de CPU** (mesmo no `syncBank`, gravando só linhas novas via SQL em vez de parsear 500 KB de JSON) | **R\$ 0/mês** (cabe com folga no Free tier) | **100% nativo**; permite compartilhar tipos (`shared/types.ts`) e regras (`categorize`, `FSRS`) com o frontend | **Melhor escolha mantendo infraestrutura serverless gratuita** |
| **Rust → WASM em Cloudflare Workers (`workers-rs`)** | **Frequentemente igual ou pior em APIs I/O-bound**: cada `fetch`, JSON e query D1 paga serialização na fronteira JS↔WASM; cold start maior | R\$ 0/mês | Suporte oficial, porém menos maduro que JS/TS para Workers | **Não vale a troca no Cloudflare Workers** — complexidade alta sem ganho real em código I/O-bound |
| **Go (net/http ou Chi) ou Rust (Axum) + SQLite (WAL) em VPS** | **Máxima performance absoluta** (<1 ms CPU, zero limite de 10 ms CPU ou 50 subrequests, suporta cron pesado, importação `.apkg` do Anki com ZIP/SQLite, etc.) | ~R\$ 20–40/mês (VPS / Fly.io / Hetzner) + manutenção de SO/TLS/backup | Sai da Cloudflare (ou usa Cloudflare Tunnel na frente) | **Melhor opção apenas se** quiser sair dos limites do Workers Free (ex.: importador `.apkg`, syncs longos sem limite de subrequest, jobs pesados) |
| **Python (FastAPI)** | Mais lento e maior uso de RAM que Node/Go/Rust; suporte a Python no Workers ainda limitado/mais pesado no cold start | R\$ 20–40/mês em VPS | Inferior a TS no Workers | Não traz vantagem sobre TS ou Go aqui |

---

### 6.3 Conclusão sobre Linguagem e Arquitetura

1. **Não troque JavaScript por Rust/Go esperando mágica de performance enquanto os dados continuarem em JSON blobs e o DOM continuar sendo reescrito com `innerHTML`:**  
   85% dos problemas de performance e bugs encontrados são **estruturais**, não limitações da linguagem JS/V8.
2. **A evolução de linguagem com maior retorno técnico é migrar de JavaScript solto para TypeScript (`strict: true`) ponta a ponta** (frontend + Worker + `shared/`):
   - Compartilha tipos, schemas (`MODS`), regras de categorização (`PFIX`, `AUTO`, `descKey`), helpers de data e taxas do BC em um único lugar (`src/shared/`), eliminando toda duplicação e dessincronização entre cliente e servidor.
   - Aposenta `tools/build.mjs` (substituições frágeis de string) e `window.claude` (shim legado).
3. **No frontend:** **TypeScript + Vite + Preact (3 KB) ou Svelte 5** + **IndexedDB** (no lugar de `localStorage`) + **Web Worker** para `fOpt()` resolve simultaneamente:
   - tamanho inicial de download (code-splitting por rota: *ZZZ* e *Estudos* só baixam quando abertos),
   - fluidez de digitação/teclado mobile (fim do `innerHTML` total por tecla),
   - eliminação de perda de dados por cota de 5 MB,
   - habilitação de **CSP estrita** (zero scripts/handlers inline) e **minificação automática** + hash de arquivos para cache imutável no Service Worker.
4. **No backend:** manter **Cloudflare Workers (TypeScript + Hono)** + **D1**, mas evoluir a persistência dos módulos que crescem muito (`tx`, `cards`, `hist`) para **tabelas SQL indexadas** (ou particionadas por mês/baralho). Isso derruba o consumo de CPU do `syncBank` de ~17 ms para **<3 ms** e elimina para sempre o teto de 1,9 MB por documento.
5. **Quando considerar Go ou Rust (Axum) em VPS?** Somente se no futuro o app precisar de recursos incompatíveis com Workers Free (como processar arquivos `.apkg` do Anki com dezenas de MB de áudio/imagens no servidor, rodar scrapers/syncs com 100+ requisições por execução, ou hospedar modelos/análises pesadas).

---

## 7. Plano de Ação Priorizado (Roadmap)

### Fase P0 — Correções Críticas Imediatas (Sem Reescrever o App)
*Esforço estimado: 1–2 dias. Elimina riscos de corrupção/perda de dados e vulnerabilidades principais.*

1. **Corrigir `merge3` (`public/api.js:84-89`):** não aplicar merge de conjunto em arrays posicionais (`sk`, `w`, `a`, `ags`); limitar set-merge a campos conhecidos (`h`, `skip`, `tags`, `days`).
2. **Corrigir perda de dados e erros silenciosos:**
   - Avisar o usuário se `localStorage` lançar `QuotaExceededError` ou se `flush()` descartar um `PUT` 4xx;
   - Chamar `flushSaves()` antes de `connect()` em `pSyncServer`, `zSyncNow` e `visibilitychange`.
3. **Corrigir XSS e validação de auth/cookies:**
   - Escapar `label` em `sheet()` (`src/app.html:3901`) e todos os `data-id` / `value` / `color`;
   - Trocar `onerror="..."` de `zImg` por listener delegado;
   - Envolver `decodeURIComponent` em `try/catch` (`src/worker.js:70`);
   - Validar `id.email_verified === true`, `id.aud === env.GOOGLE_CLIENT_ID`, `iss` e `exp` (`src/worker.js:111-112`);
   - Exigir `Origin === url.origin || Sec-Fetch-Site === 'same-origin'` em mutações da API e mudar `/auth/logout` para `POST`.
4. **Corrigir bugs de lógica imediatos:**
   - `remove('bills', id)` usando `startsWith(id + '@')` (`src/app.html:3968`);
   - Ownership token na trava `lock`/`zzz_lock` + `AbortSignal.timeout()` em todos os `fetch` externos (`src/bank.js`, `src/zzz.js`, `src/worker.js`);
   - `pairTransfers` 1-para-1 com `Set` de saídas usadas (`src/bank.js:230`, `src/app.html:1132`);
   - Renovar `Set-Cookie` quando `session()` estender `expires` (`src/worker.js:156`);
   - Checar tamanho em bytes UTF-8 no `PUT /api/docs/:mod` (`src/worker.js:186`);
   - Corrigir truncamento de parcelas (`src/bank.js:94`) e limite de faturas por cartão (`src/bank.js:152`);
   - Adicionar `zzz_lock` e `GAP` em `syncZzzChronicleGacha` (`src/zzz.js:604`).

### Fase P1 — Performance, Segurança Avançada e Confiabilidade
*Esforço estimado: 3–5 dias.*

1. **Sincronização delta no `GET /api/docs`:** enviar mapa `{ mod: rev }` do cliente e devolver apenas módulos alterados.
2. **Criptografia de tokens OAuth em repouso** no D1 (AES-256-GCM via Web Crypto API) + opção de `OWNER_EMAIL` + botão "Sair de todos os aparelhos".
3. **Otimizar Service Worker (`public/sw.js`) e `_headers`:**
   - Estratégia *cache-first* para `/zzz/img/*` e `/icons/*` com `Cache-Control: public, max-age=31536000, immutable`;
   - Usar `AbortController` + `e.waitUntil()` no `fresh()`.
4. **Corrigir gargalos quentes no frontend:**
   - Atualizar apenas a lista filtrada nos campos de busca (`#nq`, `#cq`, `#z-aq`, `#z-wq`) em vez de chamar `render()` inteiro;
   - Substituir `S.zzz.find()` repetido por `Map`;
   - Carregar `zInit()` sob demanda apenas ao abrir `#zzz` (ou salvar resumo leve no doc `zzz` para o card da aba Hoje);
   - Pausar `zStartTick()` quando `document.visibilityState === 'hidden'`;
   - Migrar `minhavida`, `mv.base` e `mv.queue` de `localStorage` para **IndexedDB**.
5. **Adicionar testes unitários** (com `node:test`, nativo do Node 20+, zero dependências!) para `merge3`, `categorize`, `pairTransfers`, `sched` (FSRS-5), `invTax` e `zBuildFarmPlan` + workflow de CI no GitHub Actions.

### Fase P2 — Evolução Arquitetural (Modularização e TypeScript)
*Esforço estimado: 1–2 semanas (incremental, módulo por módulo).*

1. **Remover o legado Claude Artifact:** eliminar `tools/build.mjs` e o shim `window.claude`, falando diretamente com um cliente HTTP tipado (`src/client/api.ts`).
2. **Adotar TypeScript + Vite + Preact (ou Svelte 5):**
   - Separar `src/app.html` em módulos por domínio (`hoje`, `agenda`, `tarefas`, `notas`, `financas`, `habitos`, `estudos`, `zzz`), carregando `estudos` e `zzz` via `import()` dinâmico (*code-splitting*);
   - Extrair CSS e JS para arquivos versionados por hash, viabilizando **CSP estrita sem `'unsafe-inline'`**;
   - Mover `fOpt()` (otimizador FSRS-5) para um **Web Worker** dedicado;
   - Criar `src/shared/` para código compartilhado entre frontend e Worker (tipos, categorização, helpers de data e taxas).
3. **Normalizar tabelas grandes no D1:** tirar `tx`, `cards` e `hist` do blob monolítico `docs` para tabelas SQL relacionais com índices por data/baralho/updated_at — eliminando o limite de 1,9 MB e mantendo o CPU do Worker abaixo de 3 ms mesmo com anos de histórico.
