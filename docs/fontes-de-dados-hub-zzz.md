# Hub ZZZ no Minha Vida: onde buscar cada dado

Pesquisa feita em 06/12/2026, com o jogo na versão **3.4** (a 3.5 já está em beta). Este relatório diz de onde vem cada informação que a aba precisa, como buscar e o que é preciso manter à mão. Ele foi escrito para servir de briefing a quem for implementar (o Gemini) dentro das regras do repositório `app-minha-vida`.

## Resumo em uma tabela

| O que a aba precisa | Melhor fonte | Automático? |
|---|---|---|
| Seus agentes, nível, promoção, mindscape, habilidades, motor equipado | **HoYoLAB** (Battle Chronicle do ZZZ), com seu cookie | Sim, com login |
| O mesmo, sem login (só os agentes da vitrine) | **Enka.Network** pela UID | Sim, até ~10 agentes da vitrine |
| Nível de conta (Inter-Knot), bateria, tarefas diárias | **HoYoLAB** (`index` e `note`) | Sim |
| Materiais que faltam para cada agente, já descontando seu inventário | **HoYoLAB, calculadora oficial** (`nap_cultivate_tool`) | Sim |
| Lista de todos os agentes, motores, bangboos, discos e materiais | **Hakushin** (`static.nanoka.cc`) ou **Enka `store/zzz`** | Sim, por script |
| Custos de promoção, habilidades e núcleo por agente | **Hakushin** (detalhe do personagem) | Sim, por script |
| Banner atual, personagens e data de fim | **Arquivo manual** `banners.json`, conferido no anúncio oficial | Manual, 1 vez por fase |
| Como obter cada motor (W-Engine) | **Arquivo manual**, a partir da wiki Fandom | Manual, só para os novos |
| Onde farmar cada material e quanto custa de bateria | **Tabela manual** pequena (poucas linhas) | Manual, raramente muda |
| Histórico de sinais (gacha), se quiser | **Link de histórico** do jogo (authkey) | Semiautomático |

A ideia geral: **dados do jogo** vêm de um script que baixa JSON e gera um arquivo estático; **dados da sua conta** vêm do servidor (Worker) falando com a HoYoLAB; e **banners e fontes de farm** ficam em arquivos pequenos editados à mão a cada atualização.

---

## 1. Sua conta de verdade (é possível, sim)

### 1.1 HoYoLAB, a melhor opção

A HoYoLAB é o site oficial da HoYoverse. O Battle Chronicle e a calculadora de materiais usam uma API não documentada, mas estável, que vários projetos usam há anos. A referência mais confiável de como chamá-la é a biblioteca Python **genshin.py** (mantida por seriaati), que tem um cliente de ZZZ completo:

- Código do ZZZ: https://github.com/seriaati/genshin.py/blob/master/genshin/client/components/chronicle/zzz.py
- Rotas: https://github.com/seriaati/genshin.py/blob/master/genshin/client/routes.py

**Rotas (servidor global):**

Base do Battle Chronicle: `https://sg-act-public-api.hoyolab.com/event/game_record_zzz/api/zzz/`
Parâmetros: `role_id=<sua UID>` e `server=<região>` (a região sai da UID: `prod_gf_us` para América, `prod_gf_eu`, `prod_gf_jp` para Ásia, `prod_gf_sg` para TW/HK/MO).

| Rota | O que devolve |
|---|---|
| `index` | Perfil: **nível Inter-Knot**, dias ativos, conquistas, contagem de agentes |
| `avatar/basic` | **Todos os seus agentes**: id, nome, nível, rank (mindscape), atributo, especialidade |
| `avatar/info?id_list[]=<id>` | Detalhe de um agente: **níveis de habilidade**, núcleo, **motor equipado** (nível, refinamento), discos e atributos |
| `buddy/info` | Seus bangboos |
| `note` | **Bateria** atual e máxima, tempo para encher, tarefas diárias e semanais |

Calculadora oficial ("Upgrade Guide"):
Base: `https://sg-act-public-api.hoyolab.com/event/nap_cultivate_tool/`

| Rota | O que devolve |
|---|---|
| `user/avatar_basic_list` (GET) | Lista de agentes para a calculadora |
| `user/batch_avatar_detail_v2` (POST, corpo `{"avatar_list":[{"avatar_id":ID,"is_teaser":false,"teaser_need_weapon":false,"teaser_sp_skill":false}]}`) | **Materiais necessários para levar o agente ao máximo**, já cruzados com o que você tem |

Essa calculadora é o atalho para a "rotina de farm": ela já entrega quanto falta de cada item. Atenção a um detalhe que o genshin.py documenta: essas rotas **recusam** o cabeçalho `x-rpc-device_id`.

Diário de renda (Polychrome, fitas): `https://sg-public-api.hoyolab.com/event/nap_ledger/month_info`.

**Autenticação:**
- Cookies da sua sessão na hoyolab.com: `ltuid_v2` e `ltoken_v2` (pegos no navegador, em DevTools > Application > Cookies).
- Cabeçalho `DS` (assinatura com data, número aleatório e um "salt"). O cálculo está no genshin.py (`genshin/utility/ds.py`). O Gemini deve **copiar o algoritmo de lá**, e não inventar.
- Cabeçalhos `x-rpc-app_version`, `x-rpc-client_type` e `x-rpc-language` (veja o genshin.py).

**Como encaixar no Minha Vida:**
- Essas chamadas **têm de sair do Worker** (`src/worker.js`), nunca do navegador: o navegador não passa no CORS e o cookie não pode ficar no app.
- O cookie entra como segredo: `npx wrangler secret put HOYOLAB_LTOKEN` e `HOYOLAB_LTUID` (regra do CLAUDE.md: segredo nunca no git nem no chat).
- Uma rota nova, por exemplo `/api/zzz/sync`, junta `index`, `avatar/basic`, `avatar/info` e a calculadora, e grava no doc do módulo `zzz` (lembrar de pôr `zzz` em `MODS` no `src/app.html` **e** no `src/worker.js`).
- Dá para reaproveitar o cron que já existe e sincronizar 1 vez por dia, como o banco faz.

**Riscos que você precisa aceitar:**
- A API não é oficial para terceiros. A HoYoverse pode mudar a rota ou o salt do `DS` sem aviso; quando isso acontece, o genshin.py costuma ser atualizado em dias, e é lá que se olha.
- O `ltoken_v2` dá acesso à sua conta HoYoLAB (não ao jogo em si). Trate como senha. Ele expira de tempos em tempos e precisa ser trocado.
- O Battle Chronicle precisa estar público ou ao menos ativado no seu perfil da HoYoLAB.

### 1.2 Enka.Network, sem login

- Rota: `https://enka.network/api/zzz/uid/<UID>` (JSON). Documentação: https://github.com/EnkaNetwork/API-docs/blob/master/docs/zzz/api.md
- Devolve só os agentes que você colocou na **vitrine** do perfil no jogo (Agent Showcase), com nível, promoção, mindscape, habilidades, motor e discos completos.
- Campo `ttl`: respeite o cache (não chame de novo antes do tempo). Mande um `User-Agent` próprio, como pede a documentação.
- Bom como **plano B** ou para mostrar builds, mas não serve para "todos os agentes que possuo".

### 1.3 O que nenhuma fonte entrega

- **Inventário completo** de materiais e motores parados no inventário: não há rota pública. A calculadora oficial já desconta o inventário, mas não lista tudo. Para motores fora de uso, a saída é cadastro manual no app.
- Se a sincronização falhar, o app precisa permitir **editar à mão** nível, promoção, habilidades e motor de cada agente. Isso também cobre quem não quiser pôr o cookie.

---

## 2. Dados do jogo (agentes, motores, materiais, custos)

### 2.1 Hakushin, a principal

O hakush.in é o site de dados minerados mais usado pela comunidade, e atualiza na mesma semana de cada versão (inclui as versões beta). Os JSON estão em `static.nanoka.cc`:

- Versões disponíveis: `https://static.nanoka.cc/manifest.json`. Em 06/12/2026, `zzz.live_version = "3.4"` e `latest_version = "3.5.1+…"` (beta).
- Listas (sem idioma): `https://static.nanoka.cc/zzz/<versão>/character.json`, `weapon.json`, `bangboo.json`, `equipment.json` (discos), `item.json`.
- Detalhe (com idioma `en`, `ja`, `ko`, `chs`…): `https://static.nanoka.cc/zzz/<versão>/<idioma>/character/<id>.json`, `weapon/<id>.json`, `bangboo/<id>.json`, `equipment/<id>.json`.
- Imagens: `https://static.nanoka.cc/assets/zzz/<caminho>.webp`.
- Referência de como chamar: o wrapper https://github.com/seriaati/hakushin-py (veja `hakushin/clients/zzz.py` e `clients/base.py`).

O detalhe do personagem traz atributo, especialidade, facção, **materiais de cada promoção**, **materiais de habilidade** e de **núcleo**, e os custos em Denny. Não há português: use `en` para os nomes, ou mantenha um mapa de tradução seu.

Use sempre a `live_version`, não a `latest_version`, para não mostrar personagens que ainda são beta.

### 2.2 Enka `store/zzz`, alternativa e mapa de IDs

- https://github.com/EnkaNetwork/API-docs/tree/master/store/zzz : `avatars.json`, `weapons.json`, `equipments.json`, `property.json`, `locs.json` (nomes em vários idiomas; confira se o português está incluído).
- Os IDs são os mesmos da HoYoLAB e da Hakushin, então serve para cruzar tudo.
- Se o `locs.json` tiver português, é a melhor fonte para os nomes traduzidos.

### 2.3 Dados brutos (só se as duas acima falharem)

- **ZenlessData** (Dimbreath), em `git.mero.moe`: tabelas originais do jogo. É de onde tudo sai, mas exige muito mais trabalho para interpretar.

### 2.4 Regras do jogo que o app precisa (para conferir na wiki)

Na versão 3.4, segundo os guias:
- Agente: nível máximo **60**. Promoções a cada 10 níveis (10, 20, 30, 40, 50). Cada promoção pede selos de certificação da especialidade (C, B, A) e Denny.
- Habilidades: nível 1 a 12, com chips de habilidade e, nos últimos, o "Hamster Cage Pass". Mindscape 3 e 5 somam +2 cada nas habilidades.
- Núcleo (Core Skill): A a F, com material de Expert Challenge e de Notorious Hunt (chefe semanal).
- Motor (W-Engine): nível máximo 60, com componentes de modificação e baterias de EXP.

**Nível de conta x nível máximo do agente:** o nível Inter-Knot limita até onde cada agente pode ser promovido. Não achei uma tabela confiável e completa em fonte secundária. Pegue a tabela no **wiki Fandom** (página "Inter-Knot Level" ou "Agent/Promotion") ou nos dados minerados, e guarde num arquivo `regras.json`. Com ela, o "mostrador de nível máximo" é uma comparação simples: `nivel_do_agente == teto_para(nivel_inter_knot)`.

Fontes para conferir:
- Guia de evolução do Icy Veins (totais de materiais e onde farmar): https://www.icy-veins.com/zenless-zone-zero/agent-leveling
- Wiki Fandom: https://zenless-zone-zero.fandom.com/wiki/Zenless_Zone_Zero
- Game8 (tabelas e guias): https://game8.co/games/Zenless-Zone-Zero

---

## 3. Banner atual e contagem regressiva

Não existe uma API pública confiável com a agenda dos banners. A forma mais robusta é um arquivo **`banners.json` editado à mão** a cada fase (2 fases por versão, a cada ~3 semanas), conferido no **anúncio oficial** ("Version X.Y Intel Report" na HoYoLAB ou no site oficial).

Situação em 06/12/2026, segundo timesaver.gg (que cita o anúncio oficial da 3.4):

| Fase | Agente S | Motor S | Fim (horário do servidor) |
|---|---|---|---|
| 1 (desde 02/12/2026) | Sunbringer (Genesis Flare, Armorer) | Dragonfire Mirage | 12/01/2027, 14:59 |
| 1 (desde 02/12/2026) | Robin (Ether, Defense), também grátis por login no evento | Iridescent Starsong | 12/01/2027, 14:59 |
| 2 (desde 01/01/2027, 12:00) | Kafka (Electric, Anomaly) | Requiem Araneae | 21/01/2027, 14:59 |
| 2, reprise (desde 01/01/2027, 12:00) | Alice (Physical, Anomaly) | Practiced Perfection | 12/01/2027, 14:59 |

Fonte: https://timesaver.gg/blog/zzz-3-4-banners. As datas de fim seguem o padrão "14:59 no horário do servidor"; no servidor América isso é UTC-5. Os agentes A em destaque não estavam na página, então confirme no anúncio oficial.

Formato sugerido (os valores abaixo são só exemplo de formato):

```json
[{ "fase": "3.4-1", "inicio": "2026-12-02T11:00:00-05:00", "fim": "2027-01-12T14:59:00-05:00",
   "agentesS": [1xxx], "agentesA": [], "motoresS": [14xxx] }]
```

Os IDs vêm do `character.json`/`weapon.json` da Hakushin. A contagem regressiva é só `fim - agora`.

Alternativa automática (frágil): as rotas de anúncios do jogo (`https://sg-announcement-static.hoyoverse.com/common/nap_global/…`, usadas pelo genshin.py) trazem os avisos de banner, mas em texto livre, que precisa ser interpretado. Não recomendo como fonte principal.

---

## 4. Como obter cada motor (W-Engine)

Nenhuma das fontes automáticas traz esse campo de forma consistente. Mantenha um `motores-obtencao.json` com `id → forma de obter`, preenchido a partir da wiki Fandom (cada motor tem a seção "Obtain"). As categorias que cobrem quase todos:

- **Exclusive Channel do motor** (banner limitado de motor) para os S de personagens limitados;
- **Stable Channel** (banner padrão) para os S padrão e vários A;
- **Gear Exchange / Residual Signal Exchange** (loja com moeda de sinais repetidos) para A e B;
- **New Eridu City Fund** (passe de batalha), com motores próprios;
- **Eventos** (motores grátis de evento, com refinamento por evento);
- **Lojas e recompensas específicas** (por exemplo, loja do Hollow Zero ou recompensas de conquista).

Como isso só muda quando sai motor novo, o custo de manutenção é baixo: 2 a 4 linhas por versão.

---

## 5. Onde farmar cada material (para a rotina de farm)

Também é uma tabela pequena e manual (`farm.json`), porque é regra de jogo e quase não muda:

| Material | Onde | Observação |
|---|---|---|
| EXP de agente (Investigator Logs) | HIA Combat Simulation (Agent EXP) | Também na troca de Fading Signal |
| Selos de promoção (por especialidade) | HIA Combat Simulation (Agent Promotion) | Também por Crafting e Desmontar |
| Chips de habilidade (por atributo) | HIA Combat Simulation (Agent Skills) | Também Video Store e Crafting |
| Hamster Cage Pass | Eventos e New Eridu City Fund | Não é farmável |
| Material de núcleo A (Higher Dimensional Data) | HIA **Expert Challenge** (um chefe por material) | O chefe certo depende do agente |
| Material de núcleo S (do chefe semanal) | **Notorious Hunt** | Limite semanal |
| Componentes de motor | HIA Combat Simulation (W-Engine Modification) | |
| EXP de motor (Energy Modules) | HIA Combat Simulation (W-Engine EXP) | |
| Discos (Drive Discs) | Routine Cleanup / desafios de disco | Por conjunto |

Fonte dos locais: guia do Icy Veins (link acima). O **custo em bateria** de cada tipo de desafio e o **material de cada Expert Challenge** devem ser conferidos na wiki ou no jogo e anotados no `farm.json`.

**Como a rotina sai disso:**
1. Você escolhe um time (3 agentes + motores).
2. O app pega o que falta para cada um: pela calculadora oficial da HoYoLAB, se houver login, ou calculando com os custos da Hakushin menos o estado atual de cada agente.
3. Soma por material, cruza com o `farm.json` e agrupa por desafio ("Combat Simulation, selos de Attack: 4 vezes"; "Expert Challenge X: 2 vezes").
4. Divide pela bateria diária (240 de máximo; recarga natural de 1 a cada 6 min) e mostra um plano por dia. Isso pode virar tarefas no módulo de Tarefas que o app já tem.

---

## 6. Histórico de sinais (opcional)

Se quiser contar pity e tiros:
- O jogo gera um link com `authkey` (válido por ~24 h) ao abrir o histórico de Signal Search. Sites como o **stardb.gg** e o **genshin-builds** ensinam a pegar com um script de PowerShell que lê o cache do jogo no PC: https://genshin-builds.com/en/zenless/blog/zzz-signal-search-records-tool-how-to-check-your-pulls
- Rota: `https://public-operation-nap-sg.hoyoverse.com/common/gacha_record/api/getGachaLog?authkey=…&real_gacha_type=…` (paginação por `end_id`), conforme o genshin.py (`genshin/client/components/gacha.py`).
- Também precisa passar pelo Worker (CORS). Como o link expira, o fluxo é: você cola o link no app de vez em quando e ele busca o que for novo.

---

## 7. Como deixar fácil de atualizar a cada versão

Proposta de organização, alinhada às regras do repositório:

- **`tools/zzz-dados.mjs`**: um script Node que lê o `manifest.json` da Hakushin, baixa as listas e os detalhes da `live_version`, junta com os nomes em português do `locs.json` da Enka e grava **`public/zzz/dados.json`** (um arquivo estático, servido com o app e guardado no cache do service worker).
- **Arquivos manuais** em `public/zzz/`: `banners.json`, `motores-obtencao.json`, `farm.json` e `regras.json` (teto de nível por Inter-Knot).
- **Rotina a cada versão nova (~6 semanas):**
  1. `node tools/zzz-dados.mjs` (pega agentes, motores e materiais novos sozinho).
  2. Atualizar `banners.json` (2 fases) e `motores-obtencao.json` (motores novos).
  3. Subir a versão do `sw.js` e publicar, como manda o CLAUDE.md.
- **Sua conta** fica no doc `zzz` do D1 e é atualizada pela rota do Worker, sem relação com a versão do jogo.
- Imagens: usar as URLs da Hakushin direto ou baixar só os ícones usados. O CLAUDE.md proíbe arte de terceiros **para a mascote**; para retratos de agentes num app pessoal, decida você se quer usá-los ou só nomes e cores por atributo.

**Ordem de implementação que recomendo ao Gemini:**
1. Script de dados do jogo e a aba com o catálogo (agentes e motores) e o seu cadastro manual.
2. Banner atual com contagem regressiva (`banners.json`).
3. Times, materiais que faltam e rotina de farm.
4. Relatório exportável (CSV ou PDF pelo `window.print`).
5. Sincronização com a HoYoLAB pelo Worker (o passo com mais risco; deixe por último).

---

## Fontes

- genshin.py, cliente do ZZZ e rotas: https://github.com/seriaati/genshin.py
- Documentação da Enka para ZZZ: https://github.com/EnkaNetwork/API-docs/blob/master/docs/zzz/api.md
- hakushin-py (como acessar a Hakushin): https://github.com/seriaati/hakushin-py e https://seria.is-a.dev/hakushin-py/
- Manifesto da Hakushin: https://static.nanoka.cc/manifest.json
- HoYoVista (rotas e hosts da HoYoLAB para ZZZ): https://www.mintlify.com/ScobbleQ/HoYoVista/support/supported-games
- Banners da 3.4: https://timesaver.gg/blog/zzz-3-4-banners
- Guia de evolução e farm: https://www.icy-veins.com/zenless-zone-zero/agent-leveling
- Níveis de agente: https://www.oneesports.gg/zenless-zone-zero/max-level-of-agents-zzz/
- Histórico de sinais: https://genshin-builds.com/en/zenless/blog/zzz-signal-search-records-tool-how-to-check-your-pulls e https://stardb.gg/posts/signal-tracker-updates
- Wiki Fandom: https://zenless-zone-zero.fandom.com/wiki/Zenless_Zone_Zero

**O que conferi e o que não conferi:** as rotas da HoYoLAB e da Hakushin foram lidas no código-fonte atual do genshin.py e do hakushin-py, e o manifesto da Hakushin respondeu com a versão 3.4. Não testei chamadas com a sua conta. A tabela de Inter-Knot x nível máximo e os custos de bateria ficaram para conferir na wiki, porque as fontes que li não traziam esses números completos.
