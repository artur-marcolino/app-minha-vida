# Status da implementação — Hub Zenless Zone Zero (ZZZ)

> Este documento registra o andamento, as decisões técnicas, as fontes de dados consultadas e pendências ("A CONFERIR") da implementação da aba **Zenless Zone Zero (ZZZ)** na branch `zzz-hub`.

## Resumo executivo
*(Será preenchido ao finalizar todas as etapas.)*

---

## Progresso das etapas

- [x] **Preparação:** commit inicial de trabalho pendente (`wip: antes do hub zzz`), criação da branch `zzz-hub`, leitura de toda a documentação e atualização da exceção de imagens no `CLAUDE.md`.
- [x] **Etapa 1:** script `tools/zzz-dados.mjs` + geração de `public/zzz/dados.json` (146,8 KB, versão 3.4) e `public/zzz/img/` (412 imagens `.webp`, 4,24 MB, 0 faltando).
- [x] **Etapa 2:** arquivos manuais criados e validados em `public/zzz/` (`banners.json`, `motores-obtencao.json`, `farm.json`, `regras.json`).
- [x] **Etapa 3:** aba `#zzz` (cor `--amber: #f28c38`), módulo `zzz` registrado em `MODS` (`src/app.html` e `src/worker.js`), catálogo de 65 agentes e 106 motores com imagens `.webp` e fallback neutro, cadastro manual completo, indicador de teto Inter-Knot e banners com contagem regressiva ao vivo.
- [x] **Etapa 4:** criador de equipes de 3 agentes + Bangboo, metas de evolução configuráveis, cálculo de materiais faltantes agrupado por atividade (`farm.json`), rotina diária respeitando 240/300 bateria e envio para o módulo de Tarefas (hoje ou 7 dias, com Desfazer).
- [x] **Etapa 5:** relatório exportável na aba Relatório com resumo da conta, tabela completa dos agentes possuídos, download em CSV (UTF-8 com BOM e separador `;` para Excel em PT-BR) e versão para impressão/PDF via `window.print` com `@media print` dedicado.
- [x] **Etapa 6:** sincronização HoYoLAB implementada no Worker (`src/zzz.js`, rota `POST /api/zzz/sync`, cron diário com intervalo de 20 h em `kv.zzz_sync` e ponte `MV.zzzSync()` em `public/api.js`), usando o algoritmo de assinatura `DS` (`salt=6s25p5ox5y14umn1p61aqyyvbvvl3lrt`) e rotas oficiais de `seriaati/genshin.py`. Segredos lidos apenas por `env.HOYOLAB_LTUID`, `env.HOYOLAB_LTOKEN` e `env.ZZZ_UID`; erros da HoYoLAB aparecem na aba sem travar a edição manual.
- [ ] **Etapa 7:** melhorias adicionais (próximos banners, planejador de tiros, bateria/semana, inventário manual, discos 4+2, dicas de time/Bangboo, integração Hoje/Ctrl+K, histórico de sinais).
- [ ] **Etapa 8:** testes de ponta a ponta (PC e celular 390 px) e atualização de `docs/FUNCIONALIDADES.md`, `docs/DADOS.md` e `docs/OPERACAO.md`.

---

## Decisões tomadas

- Branch criada: `zzz-hub` a partir da `main` (após commitar `docs/fontes-de-dados-hub-zzz.md` como `wip: antes do hub zzz`).
- Exceção registrada em `CLAUDE.md` liberando imagens oficiais de agentes, motores, bangboos e materiais do ZZZ na aba `#zzz` para uso pessoal, mantendo a restrição para a mascote Estela.
- **Formato do módulo `zzz` no D1:** armazenado em `S.zzz` como array de objetos com `id` estável (`cfg`, `ag:<id>`, `wp:<id>`, `tm:<id>`), garantindo compatibilidade nativa com `MODS`, `backupDlg` e o merge item a item (`merge3`) de `public/api.js`.
- **Paleta visual `#zzz`:** cor de destaque `--amber: #f28c38` na identidade Estandarte, com cores próprias por atributo (Físico, Fogo, Gelo, Elétrico, Vento, Éter, Lumifluxo) e raridade (S, A, B), e ícones SVG próprios em traço 1.7 (sem emojis).

---

## Fontes usadas para números e regras

### Etapa 1 — Dados do jogo e imagens
- **Hakushin (`https://static.nanoka.cc/manifest.json`)**: versão ativa (`zzz.live = "3.4"`), listas e detalhes de 65 agentes (excluindo protagonistas 2011/2021), 106 motores, 43 bangboos com ícone, 32 conjuntos de discos e 101 materiais usados em evolução (promoção, habilidades 1→12, Core Skill A→F, EXP de agente e EXP de motor).
- **Enka Network (`store/zzz/*.json`)**: tradução oficial em português (`locs.json` → `pt`) para nomes de agentes, motores e conjuntos de discos, além do vínculo `WeaponId` (motor assinatura de cada agente).
- **Imagens**: baixadas de `https://static.nanoka.cc/assets/zzz/*.webp` e redimensionadas com Pillow (`<= 128 px` para ícones, `<= 512 px` para retratos) em `public/zzz/img/` (412 arquivos, 4,24 MB, 0 faltando). Download incremental: re-execuções só baixam imagens novas.
- **Atributos e especialidades na v3.4**: além dos 5 atributos iniciais (Físico, Fogo, Gelo, Elétrico, Éter), a v3.4 inclui Vento (`204`) e Lumifluxo (`300`), além dos sub-atributos especiais (Frost, Auric Ink, Genesis Flare) e das especialidades Ruptura (`6`) e Armeiro (`7`). Todos foram mapeados dinamicamente.

### Etapa 2 — Regras, banners, farm e obtenção de motores
- **`public/zzz/regras.json`**:
  - Teto de nível de agente por Inter-Knot: IK 1–19 → Nv. 20, IK 20–29 → Nv. 30, IK 30–39 → Nv. 40, IK 40–49 → Nv. 50, IK 50–60 → Nv. 60 (fontes: Wiki Fandom ZZZ, Icy Veins, GameMarket, OneEsports; no jogo cada degrau também exige a missão de patente de Proxy).
  - Custos de bateria: Combat Simulation 20 por carta (até 5 cartas = 100), Expert Challenge 40, Routine Cleanup 60, Notorious Hunt 3 grátis/semana e 60 para extras (fontes: Wiki Fandom ZZZ, Icy Veins).
  - Bateria máxima: 240, recarga 1 a cada 6 min (240 naturais/dia + 60 do café diário).
  - Reset diário/semanal: 04:00 no horário do servidor América (UTC-5 = 06:00 BRT), semanal na segunda-feira.
  - Gacha: 160 Polychromes/tiro, hard pity 90 (agente) / 80 (motor), soft pity 74 / 65.
- **`public/zzz/banners.json`**:
  - Versão 3.4 Fase 1 (02/12/2026 a 12/01/2027 14:59 UTC-5): Alvorada/Sunbringer (`1601`) + Miragem Incendiária (`14160`), Robin (`1661`, também grátis por evento de login) + Gramofonia Estelar (`14166`).
  - Versão 3.4 Fase 2 (01/01/2027 12:00 a 21/01/2027 14:59 UTC-5): Kafka (`1651`) + Sinfonia Aracnídea (`14165`); reprise de Alice (`1401`) + Forja das Dez Direções (`14140`) até 12/01/2027 14:59 UTC-5.
  - Fontes: `docs/fontes-de-dados-hub-zzz.md` (timesaver.gg), Prydwen e relatórios da v3.4.
- **`public/zzz/motores-obtencao.json`**:
  - Todos os 106 motores classificados em 6 categorias: Banner Exclusivo (46), Estável e Loja (6), Busca de Sinal — assinaturas A (13), Oficina Box Galaxy e Sinais (27, sendo 11 A + 16 B), Passe de Batalha — New Eridu City Fund Nv. 30 (7), Evento Limitado (7).
  - Fontes: Wiki Fandom ZZZ, Icy Veins, Prydwen e anúncios oficiais da HoYoverse para os eventos de cada versão.
- **`public/zzz/farm.json`**:
  - Mapeamento por faixa de ID cobrindo todos os 101 materiais de `dados.json` (Denny, EXP de agente/motor, selos de promoção, chips de habilidade, componentes de motor, Higher Dimensional Data, chefes semanais da Caça Notória, Hamster Cage Pass e Discos).
  - Fontes: Wiki Fandom ZZZ e Icy Veins (guia Agent Leveling).

---

## Itens "A CONFERIR" e pendências

- **A CONFERIR (`banners.json`):** lista de agentes A em destaque (`agentesA`) das fases 1 e 2 da versão 3.4 não constava completa nas fontes secundárias — mantida vazia (`[]`) para conferência no anúncio oficial ou no jogo.
- **A CONFERIR (`regras.json`):** datas de referência exatas da rotação quinzenal de Shiyu Defense (`2026-12-04`) e Deadly Assault (`2026-12-11`) — estimadas no ciclo alternado de sexta-feira às 04:00 (UTC-5); confirmar se não estão invertidas entre si.
- **A CONFERIR (`farm.json`):** rendimentos médios exatos por carta de 20 bateria no nível máximo do Clube HIA (25.000 Denny, 7.500 EXP, ~1,3 roxo / 3 azuis / 6 verdes) e nomes exatos dos chefes semanais `110009` a `110012` (v2.x/3.x).
- **Fontes Etapa 6 (HoYoLAB):** `genshin/utility/ds.py`, `genshin/utility/uid.py`, `genshin/constants.py`, `genshin/client/components/chronicle/zzz.py` e `genshin/models/zzz/` de `seriaati/genshin.py`. MD5 RFC 1321 em JS puro validado contra `node:crypto`.
- **A CONFERIR (`src/zzz.js`):** testar o botão "Sincronizar HoYoLAB" com a conta real no `npm run dev` local (não foram lidos valores de `.dev.vars` nem disparadas chamadas reais à HoYoLAB fora do Worker).
