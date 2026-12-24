# Status da implementação — Hub Zenless Zone Zero (ZZZ)

## Resumo executivo

- **O que ficou pronto:** aba completa **Zenless Zone Zero (ZZZ)** (`#zzz`, identidade visual Estandarte com destaque `--amber: #f28c38`, zero emojis, ícones SVG próprios) na branch `zzz-hub`:
  - Script incremental `tools/zzz-dados.mjs` gerando `public/zzz/dados.json` (v3.4: 65 agentes, 106 motores, 43 bangboos, 32 conjuntos de discos, 101 materiais) e 412 imagens `.webp` compactas em `public/zzz/img/` (4,24 MB, 0 faltando, ícones ≤ 128 px, retratos ≤ 512 px).
  - Arquivos manuais fáceis de manter em `public/zzz/`: `regras.json`, `banners.json`, `farm.json` e `motores-obtencao.json` (106/106 motores classificados).
  - Catálogo completo de agentes e motores, cadastro manual salvo no módulo `zzz` (em `MODS` no `src/app.html` e `src/worker.js`), indicador de nível máximo por Inter-Knot (`No teto IK` / `Falta p/ X`), banners com contagem regressiva ao vivo.
  - Criador de equipes (3 agentes + Bangboo), cálculo de materiais faltantes por atividade, rotina de farm diária (240 ou 300 bateria com Café) e envio para o módulo **Tarefas** (hoje ou 7 dias, com Desfazer).
  - Relatório exportável em **CSV** (UTF-8 com BOM, separador `;`) e impressão/PDF via `window.print` com `@media print`.
  - Sincronização com a **HoYoLAB** pelo Worker (`src/zzz.js`, `POST /api/zzz/sync` e cron diário) com algoritmo `DS` copiado de `seriaati/genshin.py` e fallback seguro para edição manual em caso de erro.
  - Testes ponta a ponta (`tools/dev/teste-zzz.mjs`) aprovados no Edge headless em desktop (1280×900) e celular (390×844): 29/29 verificações, 0 erros de console, 0 imagens quebradas, 0 overflow horizontal.
- **Melhorias extras acrescentadas (todas as 8, uma por commit):**
  1. Próximos banners separados com data de início e marcação "Quero".
  2. Planejador de tiros (Polychromes, fitas, pity, 50/50, projeção até o fim do banner objetivo) + Lista de desejos com prioridade.
  3. Painel de Bateria e semana (bateria atual HoYoLAB/manual a 1 pt/6 min, hora que enche, atalhos −40/−60/+60 Café, contagens regressivas de reset diário, semanal/Caça Notória com contador 0/3, Shiyu Defense e Deadly Assault).
  4. Inventário de materiais manual descontado automaticamente da rotina de farm.
  5. Discos (Drive Discs) 4+2 em uso, objetivo e status (`em andamento` / `pronto`) por agente e no relatório.
  6. Dicas de time com verificação automática da Habilidade Adicional (ativa/inativa) e exibição do Bangboo com imagem.
  7. Integração com o app: quadro resumo ZZZ em **Hoje** e atalhos + busca direta de agentes na paleta **Ctrl/⌘ K**.
  8. Histórico de sinais via link `authkey` importado pelo Worker (`POST /api/zzz/gacha`), com cálculo automático de pity.
- **O que ficou "A CONFERIR":**
  - `public/zzz/banners.json`: lista de agentes A em destaque (`agentesA`) nas fases 1 e 2 da v3.4 (vazia por falta de confirmação secundária).
  - `public/zzz/regras.json`: datas-base da rotação alternada quinzenal de Shiyu Defense (`2026-12-04`) e Deadly Assault (`2026-12-11`) — confirmar no jogo se não estão invertidas.
  - `public/zzz/farm.json`: rendimentos médios estimados por carta de 20 bateria no nível máximo do Clube HIA e nomes exatos dos chefes semanais mais recentes (`110009`–`110012`).
  - `src/zzz.js`: testar o botão **Sincronizar HoYoLAB** e o importador de histórico de sinais com sua conta real no ambiente local.
- **Como testar localmente:**
  1. Garanta que está na branch `zzz-hub` e rode `npm run dev` (o `.dev.vars` local já tem `DEV_LOGIN=1` e os segredos da HoYoLAB).
  2. Abra `http://127.0.0.1:8787/auth/dev` e navegue para **ZZZ** (`#zzz`) e **Hoje** (`#hoje`).
  3. Teste **Sincronizar HoYoLAB**, edição manual de agentes/discos/motores, criação de equipe + envio de rotina de farm para **Tarefas**, **Sinais e Desejos** e **Relatório** (CSV e PDF).
  4. Para rodar o roteiro automatizado: siga `docs/OPERACAO.md` e execute `node tools/dev/teste-zzz.mjs`.
- **O que você precisa fazer para publicar:**
  1. Revisar as mudanças na branch `zzz-hub` e fazer merge na `main`.
  2. Conferir se `HOYOLAB_LTUID`, `HOYOLAB_LTOKEN` e `ZZZ_UID` estão configurados na Cloudflare (`npx wrangler secret list`).
  3. Subir a versão do service worker em `public/sw.js` (`const V = 'mv-v13'` → `'mv-v14'`).
  4. Publicar com `servidor/instalar.sh` (o `npm run deploy` está desligado) e enviar a `main` ao GitHub (`git push`).

## Sincronização ampliada (mv-v16, 2026-12-07)

- **Passou a vir da conta (HoYoLAB):**
  - banners atuais e da próxima fase com rank A e motores em destaque (`gacha_calendar`), no lugar do `banners.json`;
  - fim real das temporadas de Shiyu Defense e Deadly Assault (`index.challenge_schedule_list`), no lugar das datas de `regras.json`;
  - eventos com Policromos, quanto já foi pego e quanto falta (`activity_calendar`), somados na previsão de tiros;
  - garantia do 50/50 do agente e do 75/25 do motor (`cur_gacha_detail.sup_lock_show`);
  - Inter-Knot Membership ativa e data de fim (`note.member_card`);
  - diárias: atividade x/400, raspadinha e locadora (`note`), com leitura leve automática a cada 10 min (`POST /api/zzz/note`);
  - Bangboos da conta com nível e estrelas (`index.buddy_list`), marcados com ★ no formulário de equipe;
  - motores obtidos no histórico de sinais (ids 12xxx/13xxx/14xxx), com o número de cópias;
  - IK, agentes, Policromos, fitas e pity já vinham; agora os campos sincronizados ficam travados no app.
- **Continua manual, e por quê:**
  - **times salvos dentro do jogo:** a HoYoLAB não tem rota para eles (conferido em todos os endpoints do Battle Chronicle). Só os times usados no Shiyu Defense e no Deadly Assault aparecem, e a conta ainda não tem registros nesses modos;
  - **contador semanal da Caça Notória:** a nota da HoYoLAB não traz;
  - **inventário de materiais:** só pela calculadora (`nap_cultivate_tool`), que exige o cookie `cookie_token_v2`. Falta o dono pôr esse segredo e escrever o código;
  - **nível e refinamento de motores não equipados**, café, banner objetivo, desejos e metas (são escolhas suas).
- **Validado:** `syncZzz` contra a conta real com D1 em memória (30 subrequests) e `tools/dev/teste-zzz-sync.mjs` no Edge sem janela: 28/28 verificações, incluindo celular 390 px.
- **Corrigido de quebra:** as datas-base de `regras.json` estavam erradas (Shiyu termina em 11/12 e Deadly Assault em 18/12); a reserva foi alinhada.

## Histórico de sinais completo e automático (mv-v17, 2026-12-08)

- **Problema:** a busca parava na primeira puxada já salva e nunca voltava às páginas mais antigas. Na conta faltavam 50 puxadas (10 no Exclusivo, 10 no Estável, 30 no Bangboo), e o histórico só mudava pelo botão ou pela sincronização completa.
- **Correção:** cursor por canal (`cfg.pullsCur`): primeiro as puxadas novas, depois o trecho antigo até `has_more=false`. Ao abrir o hub, o app lê o histórico sozinho se passou de 15 min.
- **Validado com a conta real:** 140 puxadas, igual à HoYoLAB, e o pity de cada canal no histórico bate com o do jogo (Exclusivo 0, Estável 30, Bangboo 50).

---

## Progresso das etapas

- [x] **Preparação:** commit inicial (`wip: antes do hub zzz`), criação da branch `zzz-hub`, leitura de toda a documentação e exceção de imagens ZZZ registrada em `CLAUDE.md`.
- [x] **Etapa 1:** script `tools/zzz-dados.mjs` + geração de `public/zzz/dados.json` (146,8 KB, versão 3.4) e `public/zzz/img/` (412 imagens `.webp`, 4,24 MB, 0 faltando).
- [x] **Etapa 2:** arquivos manuais criados e validados em `public/zzz/` (`banners.json`, `motores-obtencao.json`, `farm.json`, `regras.json`).
- [x] **Etapa 3:** aba `#zzz` (cor `--amber: #f28c38`), módulo `zzz` registrado em `MODS` (`src/app.html` e `src/worker.js`), catálogo de 65 agentes e 106 motores com imagens `.webp` e fallback neutro, cadastro manual completo, indicador de teto Inter-Knot e banners com contagem regressiva ao vivo.
- [x] **Etapa 4:** criador de equipes de 3 agentes + Bangboo, metas de evolução configuráveis, cálculo de materiais faltantes agrupado por atividade (`farm.json`), rotina diária respeitando 240/300 bateria e envio para o módulo de Tarefas (hoje ou 7 dias, com Desfazer).
- [x] **Etapa 5:** relatório exportável na aba Relatório com resumo da conta, tabela completa dos agentes possuídos, download em CSV (UTF-8 com BOM e separador `;` para Excel em PT-BR) e versão para impressão/PDF via `window.print` com `@media print` dedicado.
- [x] **Etapa 6:** sincronização HoYoLAB implementada no Worker (`src/zzz.js`, rota `POST /api/zzz/sync`, cron diário com intervalo de 20 h em `kv.zzz_sync` e ponte `MV.zzzSync()` em `public/api.js`), usando algoritmo `DS` e rotas de `seriaati/genshin.py`.
- [x] **Etapa 7:** todas as 8 melhorias extras implementadas, uma por commit.
- [x] **Etapa 8:** testes de ponta a ponta no Edge headless (desktop + celular 390 px, `tools/dev/teste-zzz.mjs`) e atualização de `docs/FUNCIONALIDADES.md`, `docs/DADOS.md`, `docs/OPERACAO.md` e `docs/ZZZ-STATUS.md`.

---

## Decisões tomadas

- **Branch:** `zzz-hub` criada a partir da `main` após commitar `docs/fontes-de-dados-hub-zzz.md` (`wip: antes do hub zzz`).
- **Exceção de imagens:** registrada em `CLAUDE.md` liberando imagens oficiais de agentes, motores, bangboos e materiais do ZZZ na aba `#zzz` para uso pessoal, mantendo a restrição para a mascote Estela.
- **Formato do módulo `zzz` no D1:** armazenado em `S.zzz` como array de objetos com `id` estável (`cfg`, `ag:<id>`, `wp:<id>`, `tm:<id>`), garantindo compatibilidade nativa com `MODS`, `backupDlg`, `casDoc` e o merge item a item (`merge3`) de `public/api.js`.
- **Paleta visual `#zzz`:** cor de destaque `--amber: #f28c38` na identidade Estandarte, com cores próprias por atributo (Físico, Fogo, Gelo, Elétrico, Vento, Éter, Lumifluxo) e raridade (S, A, B), e ícones SVG próprios em traço 1.7 (sem emojis).
- **MD5 em JS puro:** implementado em `src/zzz.js` (RFC 1321, validado contra `node:crypto`) para gerar o cabeçalho `DS` da HoYoLAB sem dependências externas no Cloudflare Workers.
- **Segurança no importador de histórico de sinais:** `POST /api/zzz/gacha` valida protocolo `https:` e domínio oficial (`hoyoverse.com` / `mihoyo.com`) para evitar SSRF, limita páginas por chamada e deduplica por `id`.

---

## Fontes usadas para números e regras

### Etapa 1 — Dados do jogo e imagens
- **Hakushin (`https://static.nanoka.cc/manifest.json`)**: versão ativa (`zzz.live = "3.4"`), listas e detalhes de 65 agentes (excluindo protagonistas 2011/2021), 106 motores, 43 bangboos com ícone, 32 conjuntos de discos e 101 materiais usados em evolução (promoção, habilidades 1→12, Core Skill A→F, EXP de agente e EXP de motor).
- **Enka Network (`store/zzz/*.json`)**: tradução oficial em português (`locs.json` → `pt`) para nomes de agentes, motores e conjuntos de discos, além do vínculo `WeaponId` (motor assinatura de cada agente).
- **Imagens**: baixadas de `https://static.nanoka.cc/assets/zzz/*.webp` e redimensionadas com Pillow (`<= 128 px` para ícones, `<= 512 px` para retratos) em `public/zzz/img/` (412 arquivos, 4,24 MB, 0 faltando). Download incremental: re-execuções só baixam imagens novas.
- **Atributos e especialidades na v3.4**: além dos 5 atributos iniciais (Físico, Fogo, Gelo, Elétrico, Éter), a v3.4 inclui Vento (`204`) e Lumifluxo (`300`), além dos sub-atributos especiais (Frost, Auric Ink, Genesis Flare) e das especialidades Ruptura (`6`) e Armeiro (`7`).

### Etapa 2 — Regras, banners, farm e obtenção de motores
- **`public/zzz/regras.json`**:
  - Teto de nível de agente por Inter-Knot: IK 1–19 → Nv. 20, IK 20–29 → Nv. 30, IK 30–39 → Nv. 40, IK 40–49 → Nv. 50, IK 50–60 → Nv. 60 (fontes: Wiki Fandom ZZZ, Icy Veins, GameMarket, OneEsports).
  - Custos de bateria: Combat Simulation 20 por carta (até 5 cartas = 100), Expert Challenge 40, Routine Cleanup 60, Notorious Hunt 3 grátis/semana e 60 para extras (fontes: Wiki Fandom ZZZ, Icy Veins).
  - Bateria máxima: 240, recarga 1 a cada 6 min (240 naturais/dia + 60 do café diário).
  - Reset diário/semanal: 04:00 no horário do servidor América (UTC-5 = 06:00 BRT), semanal na segunda-feira.
  - Gacha: 160 Polychromes/tiro, hard pity 90 (agente) / 80 (motor), soft pity 74 / 65.
- **`public/zzz/banners.json`**:
  - Versão 3.4 Fase 1 (02/12/2026 a 12/01/2027 14:59 UTC-5): Alvorada/Sunbringer (`1601`) + Miragem Incendiária (`14160`), Robin (`1661`, também grátis por evento de login) + Gramofonia Estelar (`14166`).
  - Versão 3.4 Fase 2 (01/01/2027 12:00 a 21/01/2027 14:59 UTC-5): Kafka (`1651`) + Sinfonia Aracnídea (`14165`); reprise de Alice (`1401`) + Forja das Dez Direções (`14140`) até 12/01/2027 14:59 UTC-5.
  - Fontes: `docs/fontes-de-dados-hub-zzz.md` (timesaver.gg), Prydwen e relatórios da v3.4.
- **`public/zzz/motores-obtencao.json`**:
  - Todos os 106 motores classificados em 6 categorias: Banner Exclusivo (46), Estável e Loja (6), Busca de Sinal — assinaturas A (13), Oficina Box Galaxy e Sinais (27), Passe de Batalha — New Eridu City Fund Nv. 30 (7), Evento Limitado (7).
  - Fontes: Wiki Fandom ZZZ, Icy Veins, Prydwen e anúncios oficiais da HoYoverse.
- **`public/zzz/farm.json`**:
  - Mapeamento por faixa de ID cobrindo todos os 101 materiais de `dados.json`. Fontes: Wiki Fandom ZZZ e Icy Veins.

### Etapa 6 e Melhoria 8 — HoYoLAB e Histórico de Sinais
- **HoYoLAB (`src/zzz.js`)**: `genshin/utility/ds.py`, `genshin/utility/uid.py`, `genshin/constants.py`, `genshin/client/components/chronicle/zzz.py` e `genshin/models/zzz/` de `seriaati/genshin.py`.
- **Histórico de Sinais (`importZzzGacha`)**: `getGachaLog` com `real_gacha_type` `2001` (Exclusivo), `3001` (Motor), `1001` (Estável) e `5001` (Bangboo).

---

## Itens "A CONFERIR" e pendências

- **Resolvido (`banners.json`):** os rank A em destaque vêm do calendário da conta desde a mv-v16.
- **Resolvido (`regras.json`):** as temporadas vêm da conta desde a mv-v16; a reserva foi corrigida para Shiyu `2026-12-11` e Deadly Assault `2026-12-18`.
- **A CONFERIR (`farm.json`):** rendimentos médios exatos por carta de 20 bateria no nível máximo do Clube HIA (25.000 Denny, 7.500 EXP, ~1,3 roxo / 3 azuis / 6 verdes) e nomes exatos dos chefes semanais `110009` a `110012`.
- **Sincronização HoYoLAB validada ao vivo (v15):** testada com a conta real pelo Worker local (`agents: 15`, `detailed: 15` com habilidades/núcleo/motor/discos, `interKnot: 28`, bateria `note: true`, moedas/pity `cur_gacha_detail: true` com Polychromes, Monochromes, Fitas e Boopons, e 80 puxadas importadas automaticamente via `gacha_record` sem precisar de `authkey`; times de Shiyu Defense e Deadly Assault entram automaticamente via `hadal_info_v2` / `hadal_mem_detail_v2` assim que houver registros de temporada).
