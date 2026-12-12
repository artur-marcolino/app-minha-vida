# Modelo de dados

## Onde os dados moram

| Lugar | O que guarda |
|---|---|
| **D1 `minha-vida`** (nuvem) | A fonte da verdade. Os módulos pequenos ficam em `docs`, e os três módulos que crescem indefinidamente (`tx`, `cards`, `hist`) moram linha a linha em `tx_items`, `card_items` e `hist_items`, mais o login e o estado da sincronização. |
| **IndexedDB** (cada aparelho) | Uma cópia completa (`minhavida`) para abrir rápido e offline, a fila do que ainda não subiu (`mv.queue`), as bases do merge (`mv.base`) e os saves recusados (`mv.rej.`). |
| **localStorage** (cada aparelho) | Preferências pequenas do aparelho e caches leves (lista abaixo). |
| **Cache do service worker** | Só o app (HTML, JS, ícones), nunca dados. |

Não há outro armazenamento: nada de KV, R2 ou banco externo.

## Tabelas do D1

Criadas por `migrations/0001_init.sql`, `0002_revs_kv.sql` e `0003_tabelas_itens.sql`, aplicadas com `wrangler d1 migrations apply`. A migração `0003` cria as tabelas de itens sem apagar nada: documentos antigos em `docs` continuam sendo lidos normalmente e são movidos para as tabelas próprias na primeira gravação de cada módulo (`src/store.js`).

| Tabela | Colunas | Uso |
|---|---|---|
| `owner` | `id` (sempre 1), `email`, `name`, `created`, `access_token`, `access_exp`, `refresh_token`, `calendar` | A dona do app e os tokens do Google dela (cifrados com AES-256-GCM quando `TOKEN_ENC_KEY` está configurada). `calendar = 1` quando o login concedeu `calendar.events`. |
| `sessions` | `hash` (SHA-256 do cookie `mv_s`), `created`, `expires`, `ua` | Um aparelho conectado por linha. As expiradas são apagadas a cada login. |
| `docs` | `mod` (chave), `data` (JSON ou marcador `{_split:1, n, at}`), `at` (ms), `rev` (versão, +1 a cada gravação) | Os dados dos módulos pequenos e o controle de versão (`rev`) de todos os módulos. |
| `tx_items` | `id`, `date`, `imp`, `data` (JSON do lançamento) | Lançamentos financeiros (`tx`), linha por item, indexados por `date` e `imp`. |
| `card_items` | `id`, `deck`, `data` (JSON da nota de estudo) | Notas e cards de estudo (`cards`), linha por item, indexados por `deck`. |
| `hist_items` | `id`, `data` (JSON do histórico do card ou `_w`) | Histórico de revisões (`hist`), linha por item. |
| `kv` | `k`, `v`, `at` | Pequenos valores do servidor: `sync`, `src`, `lock` (banco), `rates` (taxas), `zzz_sync`/`zzz_lock`/`zzz_note`/`zzz_gacha` (ZZZ), `hermes_uso` (uso dos planos de IA, mandado pelo computador) e travas curtas `mlock:<mod>` para gravação atômica das tabelas de itens. |
| `hermes_conv` | `id`, `title`, `created`, `updated` | Conversas com o Hermes criadas pelo app (o histórico mora no Hermes). Até 200. |
| `hermes_runs` | `run_id`, `conv_id`, `created` | Mensagens enviadas ao Hermes nos últimos 7 dias (dono da execução e limite por minuto/dia). |
| `agente_log` | `n`, `at`, `mod`, `item_id`, `acao`, `antes`, `depois`, `desfeito` | Mudanças feitas pelo Hermes nos dados, com o antes e o depois (500 mais recentes). |

**Consultas úteis** (troque `--remote` por `--local` para o banco de teste):

```powershell
npx wrangler d1 execute minha-vida --remote --command "SELECT mod, length(data) AS bytes, rev, datetime(at/1000,'unixepoch') AS quando FROM docs ORDER BY bytes DESC"
```

```powershell
npx wrangler d1 execute minha-vida --remote --command "SELECT k, v, datetime(at/1000,'unixepoch') FROM kv"
```

```powershell
npx wrangler d1 execute minha-vida --remote --command "SELECT count(*) AS aparelhos FROM sessions"
```

> Nunca rode `SELECT * FROM owner` com a saída indo para algum lugar compartilhado: a linha tem os tokens do Google.

## Documentos (`docs.mod`)

A lista válida mora em um único lugar: **`src/shared/mods.ts`** (TypeScript estrito), importada tanto pelo servidor quanto pelo app:

- **`ALL_MODS` / `SERVER_MODS`:** `notes, events, tasks, tx, bills, habits, decks, cards, revlog, hist, zzz, bank, prefs`.
- **`CLIENT_MODS`:** os mesmos, menos `bank` e `prefs`, que o app trata à parte.
- **`CORE_MODS`:** os 6 módulos originais (`notes, events, tasks, tx, bills, habits`). Ele decide se uma cópia local ou um backup é válido. Os módulos mais novos são criados vazios se faltarem (`fixS()`).
- **`SPLIT_MODS`:** `tx, cards, hist` — salvos item a item nas tabelas próprias do D1 (`tx_items`, `card_items`, `hist_items`).

Todo doc de módulo tem o formato `{ items: [...], at: <ms> }`. `notes` também leva `groups`. Os itens têm sempre `id` (string, `uid()` = tempo em base 36 + aleatório), e é isso que permite o merge item a item entre aparelhos. `ex: 1` marca os **dados de exemplo** da primeira visita.

Os formatos de cada documento estão abaixo. Campos com `?` são opcionais.

### `events` (compromissos locais)
```js
{ id, title, date: 'AAAA-MM-DD', time: 'HH:MM' | '', note }
```
Os eventos do Google Agenda **não** ficam aqui: vêm ao vivo por `list_events`, com cache em `mv.wcache.*`. Ao criar um compromisso com "Salvar no Google Agenda" marcado, ele vai direto para o Google.

### `tasks`
```js
{ id, title, due: 'AAAA-MM-DD' | '', prio: 1 | 2 | 3 /* alta, média, baixa */, done: boolean }
```

### `notes`
```js
// doc: { items: [nota], groups: [{ id, name, color }], at }
{ id, title, body, pinned: boolean, updated: <ms>, grp?: <id do grupo> }
```
Apagar um grupo não apaga as notas: elas ficam sem `grp` ("Sem grupo"). Dentro do app, os grupos ficam em `S.ngroups`.

### `tx` (lançamentos)
```js
{ id, type: 'out' | 'in', desc, amount: <número positivo>, cat: <uma de CATS>, date: 'AAAA-MM-DD',
  imp?: 'p:<id na Pluggy>',     // veio do banco
  bank?: <nome da conta>, pcat?: <categoria da Pluggy>, mcc?: <código do cartão>,
  man?: 1,                      // o usuário mudou a categoria à mão: o servidor não recategoriza e aprende com isso
  bill?: '<id da conta fixa>@AAAA-MM' }  // gerado ao marcar uma conta fixa como paga
```
**Categorias** (`CATS`): Moradia, Mercado, Restaurantes, Transporte, Saúde, Lazer, Compras, Educação, Assinaturas, Contas, Salário, Freelance, Bônus e 13º, Transferências, Outros. `Transferências` fica fora dos totais.

A importação de extrato (OFX/CSV) cria lançamentos com `imp` próprio, para não duplicar ao importar de novo.

### `bills` (contas fixas)
```js
{ id, name, amount, day: 1..31, cat, paid: { 'AAAA-MM': true } }
```

### `habits`
```js
{ id, name, log: { 'AAAA-MM-DD': true | <quantidade> },
  icon?: <chave de HI>, color?: <chave de GCOL>,
  freq?: 'd' | 's' | 'w',       // todo dia | dias escolhidos | n vezes por semana
  days?: [0..6], n?: <vezes por semana>,
  goal?: <meta de quantidade>, unit?: 'copos',
  part?: 'm' | 't' | 'n',       // manhã, tarde, noite
  cue?: 'Depois de…', why?, start?: 'AAAA-MM-DD', arch?: boolean }
```
Hábitos antigos, só com `name` e `log`, contam como diários. Emojis antigos em `icon` são convertidos pela tabela `HEMO`.

### `decks` (baralhos)
```js
{ id, name, color, icon, desc, cr: <ms>, opt: { /* só o que difere de DOPT */ } }
```
`DOPT` (padrões de cada baralho):

| Campo | Padrão | Significado |
|---|---|---|
| `nw` | 20 | novos por dia |
| `rv` | 200 | revisões por dia |
| `st` | `'1 10'` | passos de aprendizado (min) |
| `rs` | `'10'` | passos de reaprendizado (min) |
| `ret` | 0.9 | retenção desejada |
| `max` | 36500 | intervalo máximo (dias) |
| `ord` | `'add'` | ordem dos novos |
| `bury` | 1 | separar irmãos |
| `tts`, `tta` | `''`, 0 | voz (idioma) e leitura automática |
| `tol` | `'n'` | tolerância dos cards "Digitar": `e` exata, `n` normal, `f` flexível |

### `cards` (notas de estudo, com os cards dentro)
```js
{ id, deck: <id do baralho>, t: 'b' | 'r' | 'y' | 'c',   // básico, ida e volta, digitar, omissão
  f: <frente>, b: <verso>, tags: [..], cr: <ms>,
  c: [ {                       // um card por "lado": b/y → [o:0]; r → [o:0, o:1]; c → um por {{cN::}}
    o,                         // ordinal (lado ou número da omissão)
    st: 0 | 1 | 2 | 3,         // novo, aprendendo, revisão, reaprendendo
    due: <ms>, ivl?: <dias>, s?: <estabilidade>, d?: <dificuldade 1–10>,
    reps?, lap?: <esquecimentos>, last?: <ms>, fr?: <ms da 1ª resposta>,
    step?, lg?: <última nota>, leech?: 1, susp?: 1, bur?: 'AAAA-MM-DD' /* escondido até este dia */ } ] }
```
O texto aceita `**negrito**`, `*itálico*`, `` `código` `` e omissões `{{c1::resposta::dica}}`. `nCards(n)` recria a lista `c` quando o tipo ou as omissões mudam, mantendo o progresso dos cards que continuam existindo.

### `revlog` (resumo diário)
```js
{ id: 'AAAA-MM-DD|<deck>', d: 'AAAA-MM-DD', k: <deck>,
  n: <respostas>, a: [errei, difícil, bom, fácil], t: <ms estudando>,
  nw: <novos>, rv: <revisões>, rok: <revisões certas>, ry: <revisões de cards jovens>, ryok }
```
O "dia" do estudo vira às **4h** (`sday`). No merge entre aparelhos, os contadores (`n`, `a`, `t`, `nw`, `rv`, `rok`, `ry`, `ryok`) somam o que cada um acrescentou.

### `hist` (cada resposta, desde a v13)
```js
{ id: '<id da nota>.<o>', h: ['tttttt' + nota, ...], p?: 1 }
```
- **Cada entrada** tem 6 caracteres em base 36 com os **segundos desde 2024-01-01 UTC** (`H0 = 1704067200`), seguidos da nota: `1`–`4`, ou `0` quando o usuário mandou recomeçar.
- **`p: 1`:** o card já tinha revisões antes do histórico existir. Esse histórico fica incompleto e não entra no ajuste.
- **Item especial `_w`:** `{ id: '_w', w: [19 pesos], at, n, e0, e1 }` guarda os pesos do FSRS ajustados, quantas revisões entraram no ajuste e o erro antes e depois. Sem `_w`, valem os pesos padrão `FW`.
- **Poda:** `hTrim()` mantém o doc abaixo de ~1,5 MB, tirando primeiro os cards apagados e depois os mais antigos.
- **Merge:** como `h` é uma lista de strings, duas respostas dadas em aparelhos diferentes ao mesmo tempo são **somadas** no merge.

### `bank` (escrito pelo servidor)
```js
{ items: [conta], con: [conexão], inv: [investimento], bills: [fatura],
  at: <ms>, last: 'AAAA-MM-DD', v: 2, err: '', errAt: 0,
  skip: ['p:<id>', ...] }       // lançamentos do banco que o usuário apagou: não voltam
```
- **conta:** `{ id, banco, nome, tipo: 'conta' | 'cartao', final, saldo, limite, disponivel, vencimento, fechamento }`
- **conexão:** `{ banco, status, erro, atualizadoEm, proxima }`
- **investimento:** `{ id, nome, tipo, sub, emissor, valor, bruto, aplicado, ir, taxa, venc, compra, em, idx, pct, fixa, iof, isento, liq, r12, r1, qtd, cota }`
- **fatura:** `{ id, contaId, conta, venc, fech, total, minimo, pago }` (as últimas 13 de cada cartão)

O app lê esse doc com `bankFrom()`. Quem preenche o `bank` é o servidor, com `casDoc`. O app só regrava o doc para atualizar `skip` (`pSkip`, ao apagar ou restaurar um lançamento do banco), e o merge de 3 vias preserva o que o servidor gravou nesse meio-tempo.

### `prefs`
```js
{ img: 'data:image/jpeg;base64,...' }   // a imagem da mascote escolhida pelo usuário (até ~900 KB)
```

### `zzz` (Zenless Zone Zero)
Armazenado como lista de itens com `id` estável em `{ items: [...], at }` para funcionar nativamente com o merge de 3 vias (`merge3`) e com `casDoc` do Worker:
```js
// 1) Configuração geral, bateria, inventário, gacha, desejos e histórico (id fixo 'cfg'):
{ id: 'cfg', interKnot: 50, ikAt?: <ms>, bat: 180, batAt: <ms>, cafe: true, nhWk?: '<ms>', nhDone?: 0..3,
  syncAt?: <ms>, syncErr?: '', activeDays?, reputation?, stats?: { conquistas, agentes, bangboos },
  syncNote?: { bat, batMax, restoreSec, vit, vitMax, vhs, cardSign, bounty?, weekly?, survey?,
              member?: { open, ate: <ms> }, at },
  gacha: { poly, tapes, mono, stdTapes, boopon, pity, pityW, pityStd, pityBb, guar, guarW,
           interKnotPass, memberAte?, alvo, syncAt? },
  wish: [{ id, tipo: 'ag' | 'wp', itemId, prio: 1 | 2 | 3, nota }],
  inv: { '<materialId>': <quantidade> },
  pulls: [{ id, tp: 2001 | 3001 | 1001 | 5001, rk: 'S' | 'A' | 'B', nm, tm, itemId, itemType?, gk? }],
  // gk: canal da HoYoLAB (CHARACTER_UP, WEAPON_UP, PERMANENT, BANGBOO, CHARACTER_RETURN, WEAPON_RETURN)
  pullsCur?: { '<gk>': { fim: true } | { fim: false, end: '<id>' } },  // até onde o histórico de cada canal foi lido
  pullsAt?: <ms> }

// 2) Agente cadastrado ou sincronizado (um por agente):
{ id: 'ag:<agentId>', tipo: 'ag', aid: <id>, owned: boolean, lv: 1..60, promo: 0..5, mind: 0..6,
  sk: [básico, esquiva, assistência, especial, cadeia], core: 0..6,
  wid: <motorId>, wlv: 1..60, wref: 1..5,
  d4?: <suitId>, d2?: <suitId>, d4g?: <suitId>, d2g?: <suitId>, dst?: 'andamento' | 'pronto',
  src?: 'hoyolab', detAt?: <ms> }   // src: veio da conta (o app trava esses campos); detAt: última leitura de avatar/info

// 3) Motor (W-Engine) no inventário:
{ id: 'wp:<weaponId>', tipo: 'wp', wid: <id>, owned: boolean, lv: 1..60, ref: 1..5, qty: 1..20,
  obt?: <cópias no histórico de sinais> }

// 4) Equipe montada (à mão, ou src: 'hoyolab' com id 'tm:hoyo:<ids>' vinda do Shiyu/Deadly Assault):
{ id: 'tm:<uid>', tipo: 'tm', nome, ags: [<agentId>, ...], bb: <bangbooId>, src?: 'hoyolab',
  alvos: { lv: 1..60, sk: 1..12, core: 0..6, wlv: 1..60 } }

// 5) Bangboo da conta (index da HoYoLAB):
{ id: 'bb:<bangbooId>', tipo: 'bb', bid: <id>, owned: true, lv, star }

// 6) Calendário lido da conta (só o servidor grava; id fixo 'cal'):
{ id: 'cal', tipo: 'cal', at: <ms>,
  banners: [{ id: 'hl:<inicio_ts>:<agenteS>', versao, fase, titulo, inicio, fim, agentesS, agentesA,
              motoresS, wS, motoresA }],          // gacha_calendar, um cartão por agente S
  nomes: { '<id>': 'nome' },                     // nomes que a HoYoLAB mandou (para itens fora do catálogo)
  eventos: [{ id, nome, ini, fim, mono, got }],  // activity_calendar: Policromos de cada evento
  temporadas: { shiyu: { ini, fim }, da: { ini, fim } } }  // index.challenge_schedule_list
```

**De onde vem cada campo do ZZZ (`syncZzz`):** `getGameRecordCard` (Inter-Knot), `index` (dias ativos, conquistas, Bangboos, temporadas), `note` (bateria, diárias, Membership), `avatar/basic` + `avatar/info` (agentes, até 20 detalhes por execução, em rodízio pelo `detAt`), `hadal_info_v2` e `hadal_mem_detail_v2` (times usados; tenta a temporada anterior se a atual estiver vazia), `cur_gacha_detail` (moedas, pity e `sup_lock_show` → garantia), `gacha_calendar` (banners), `activity_calendar` (eventos) e `gacha_record` (puxadas, 20 por página: lê do mais novo até a primeira já salva e, enquanto um canal não tiver sido lido até o fim, continua do ponto mais antigo salvo; o cursor fica em `cfg.pullsCur`. Os motores 12xxx/13xxx/14xxx do histórico viram `wp` com `obt`). Ficam manuais, porque a HoYoLAB não expõe: times salvos dentro do jogo, contador semanal da Caça Notória, inventário de materiais (precisaria do cookie `cookie_token_v2` para a calculadora), nível/refinamento de motores não equipados, preferências (café, banner objetivo, desejos, metas).
Os dados estáticos do jogo ficam fora do D1, em `public/zzz/` (`dados.json`, `regras.json`, `banners.json`, `farm.json`, `motores-obtencao.json` e `img/*.webp`). `banners.json` e as datas de Shiyu/Deadly Assault em `regras.json` só são usados enquanto não houver `cal` sincronizado. No `kv` do servidor, a sincronização usa as chaves `zzz_sync`, `zzz_lock` e `zzz_note`.

## Chaves do navegador

No **IndexedDB** (banco `minhavida`, tabela `kv`, pelo `MVStore` de `src/client/api.js`): `minhavida` (cópia de `S`), `mv.queue`, `mv.base` e `mv.rej.` (saves recusados pelo servidor, por módulo). Até a v18 essas chaves ficavam no localStorage; a v19 as copia para o IndexedDB e apaga de lá na primeira abertura.

No **localStorage**:

| Chave | Dono | O que guarda |
|---|---|---|
| `minhavida.bank` | app | Cópia do doc `bank`. |
| `minhavida.pluggy` | app | Marca de que o banco já foi conectado neste aparelho (legado do v1). |
| `minhavida.prefs` | app | Cópia de `prefs`. |
| `minhavida.hide` | app | `1` = valores em R$ ocultos (o "olho" de Finanças). |
| `minhavida.invmode` | app | Previsão dos investimentos: "CDI de hoje" ou "Projeção do mercado". |
| `minhavida.ng` | app | Grupo de notas aberto. |
| `minhavida.rates` | app | Últimas taxas (CDI, Selic, IPCA, Focus). |
| `mv.swr` | app | `1` = modo "escrever a resposta" no estudo (por aparelho). |
| `mv.me` | api.js | Última resposta de `/api/me` (para abrir offline). |
| `mv.wcache.<servidor>\|<ferramenta>` | api.js | Última resposta da agenda ou do banco. |
| `mv.instnao` | api.js | Quando o usuário tocou "Agora não" no aviso de instalar. |

"Sair da conta" (`MV.logout`) apaga todas as chaves `minhavida*` e `mv.*` do aparelho.

## Backup e restauração

- **Pelo app:** o botão "Backup dos dados" (menu lateral) baixa um JSON com todos os módulos, e o mesmo diálogo restaura. Para ser aceito, o arquivo precisa ter os módulos de `CORE`.
- **Pela linha de comando** (cópia completa do banco da nuvem para um arquivo SQL):

```powershell
npx wrangler d1 export minha-vida --remote --output backup-minha-vida.sql
```

O arquivo exportado tem os tokens do Google, então trate-o como segredo e não o coloque no git.
