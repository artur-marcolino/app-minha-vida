# Status da implementação — Hub Zenless Zone Zero (ZZZ)

> Este documento registra o andamento, as decisões técnicas, as fontes de dados consultadas e pendências ("A CONFERIR") da implementação da aba **Zenless Zone Zero (ZZZ)** na branch `zzz-hub`.

## Resumo executivo
*(Será preenchido ao finalizar todas as etapas.)*

---

## Progresso das etapas

- [x] **Preparação:** commit inicial de trabalho pendente (`wip: antes do hub zzz`), criação da branch `zzz-hub`, leitura de toda a documentação e atualização da exceção de imagens no `CLAUDE.md`.
- [x] **Etapa 1:** script `tools/zzz-dados.mjs` + geração de `public/zzz/dados.json` (146,8 KB, versão 3.4) e `public/zzz/img/` (412 imagens `.webp`, 4,24 MB, 0 faltando).
- [ ] **Etapa 2:** arquivos manuais em `public/zzz/` (`banners.json`, `motores-obtencao.json`, `farm.json`, `regras.json`).
- [ ] **Etapa 3:** aba `#zzz`, catálogo de agentes/motores, cadastro manual no módulo `zzz`, indicador Inter-Knot e banner com contagem regressiva.
- [ ] **Etapa 4:** criador de equipes, cálculo de materiais faltantes e rotina de farm integrada às Tarefas.
- [ ] **Etapa 5:** relatório exportável (CSV e impressão/PDF via `window.print`).
- [ ] **Etapa 6:** sincronização HoYoLAB pelo Worker (`/api/zzz/sync` + cron diário).
- [ ] **Etapa 7:** melhorias adicionais (próximos banners, planejador de tiros, bateria/semana, inventário manual, discos 4+2, dicas de time/Bangboo, integração Hoje/Ctrl+K, histórico de sinais).
- [ ] **Etapa 8:** testes de ponta a ponta (PC e celular 390 px) e atualização de `docs/FUNCIONALIDADES.md`, `docs/DADOS.md` e `docs/OPERACAO.md`.

---

## Decisões tomadas

- Branch criada: `zzz-hub` a partir da `main` (após commitar `docs/fontes-de-dados-hub-zzz.md` como `wip: antes do hub zzz`).
- Exceção registrada em `CLAUDE.md` liberando imagens oficiais de agentes, motores, bangboos e materiais do ZZZ na aba `#zzz` para uso pessoal, mantendo a restrição para a mascote Estela.

---

## Fontes usadas para números e regras

### Etapa 1 — Dados do jogo e imagens
- **Hakushin (`https://static.nanoka.cc/manifest.json`)**: versão ativa (`zzz.live = "3.4"`), listas e detalhes de 65 agentes (excluindo protagonistas 2011/2021), 106 motores, 43 bangboos com ícone, 32 conjuntos de discos e 101 materiais usados em evolução (promoção, habilidades 1→12, Core Skill A→F, EXP de agente e EXP de motor).
- **Enka Network (`store/zzz/*.json`)**: tradução oficial em português (`locs.json` → `pt`) para nomes de agentes, motores e conjuntos de discos, além do vínculo `WeaponId` (motor assinatura de cada agente).
- **Imagens**: baixadas de `https://static.nanoka.cc/assets/zzz/*.webp` e redimensionadas com Pillow (`<= 128 px` para ícones, `<= 512 px` para retratos) em `public/zzz/img/` (412 arquivos, 4,24 MB, 0 faltando). Download incremental: re-execuções só baixam imagens novas.
- **Atributos e especialidades na v3.4**: além dos 5 atributos iniciais (Físico, Fogo, Gelo, Elétrico, Éter), a v3.4 inclui Vento (`204`) e Lumifluxo (`300`), além dos sub-atributos especiais (Frost, Auric Ink, Genesis Flare) e das especialidades Ruptura (`6`) e Armeiro (`7`). Todos foram mapeados dinamicamente.

---

## Itens "A CONFERIR" e pendências

*(Nenhum até o momento.)*
