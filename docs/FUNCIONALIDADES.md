# Funcionalidades

Cada tela, o que ela faz e onde está no código. O código do navegador fica modularizado em `src/client/app/` (com CSS em `src/client/styles/app.css` e regras compartilhadas em `src/shared/`). Para achar uma função, busque pelo nome na pasta `src/client/app/`.

## Estrutura comum

- **Navegação:**
  - Rotas por `location.hash`, definidas em `ROUTES`: `#hoje`, `#agenda`, `#tarefas`, `#notas`, `#financas`, `#habitos`, `#estudos`, `#zzz`.
  - Cada rota tem uma cor de destaque (royal, azure, crimson, lav, gold, cyan, mint, amber).
- **Computador:**
  - barra lateral de vidro com as rotas e os atalhos (Backup, Instalar, Mascote e ajustes);
  - **paleta de comandos** em Ctrl/⌘ K (`cmdk()`): busca itens, cria tarefas e pula para telas e ações;
  - atalhos de teclado no estudo.
- **Celular:**
  - barra de abas embaixo (Hoje, Rami, Agenda, Tarefas, Mais) e botão + para criar; as outras áreas ficam em Mais. A barra continua ativa dentro da conversa da Rami, some com o teclado aberto e volta quando ele fecha; tocar em Rami de dentro dela volta ao começo;
  - **folhas** (sheets) que se arrastam para fechar;
  - **Mais → Buscar ou criar** abre a mesma busca global do computador;
  - **gestos** nas tarefas: para a direita conclui ou reabre, para a esquerda exclui. Lançamentos e contas não mudam com um deslize;
  - o botão voltar do Android fecha diálogos e o estudo (`history.pushState`).
- **Desfazer:** quase toda exclusão mostra um aviso (`toast`) com "Desfazer".
- **Identidade visual "Estandarte":**
  - fundo azul-marinho escuro, estrelas de quatro pontas, dourado e carmesim, com inspiração em apps como Linear, Things 3 e Amie;
  - ícones próprios em SVG: o objeto `P` (interface) e o `HI` (hábitos e baralhos), com traço 1.7 no grid de 24;
  - **sem emoji**, por decisão do usuário.
- **Mascote "Estela":** estrela original carregando um estandarte. O usuário pode trocar pela própria imagem em "Mascote e ajustes", que fica salva no doc `prefs`. A arte de personagens de terceiros **não** entra no código.
- **Primeira visita:** dados de exemplo (`samples()`, itens com `ex: 1`).
- **Barra de status de sincronização** (`#sync`):
  - "Salvo na sua conta";
  - "Sem internet: envio quando voltar".

## Hoje (`V.hoje`)

Resumo do dia em grade (`.dgrid`):
- agenda do dia (locais + Google);
- tarefas de hoje e atrasadas;
- hábitos do dia (`hToday(true)`);
- contas a vencer e dinheiro do mês;
- notas fixadas;
- quadro resumo de **Zenless Zone Zero** (`zTodayCard`): bateria atual e hora em que enche, banner acabando e próxima atividade de farm do dia.

No computador, as áreas da grade são `"ag tk" / "hb dn" / "nt nt"`. No celular, a ordem do HTML é a ordem de leitura.

## Agenda (`V.agenda`)

- **Calendário mensal** com o painel do dia (`.cols.eq` estica o painel até a altura do calendário).
- **Google Agenda (`src/client/app/google.js`):**
  - usa `tools.watchTool('gcal', 'list_events', …)` via `conta()`;
  - criar, editar e excluir passam por `tools.callTool`;
  - eventos em que o usuário é só convidado ficam **somente leitura**;
  - sem permissão, o app mostra "Conectar" (`MV.login()`, que pede o escopo da agenda de novo).
- **Compromissos locais** (doc `events`) para quem não quer usar o Google.

## Tarefas (`V.tarefas`)

- Seções: Atrasadas, Hoje, Próximas, Sem prazo e Concluídas.
- Prioridade alta, média ou baixa.
- Prazo com atalhos (Hoje, Amanhã, Em 1 semana, Sem prazo).
- Criação rápida pelo campo do topo ou pela busca global. Na busca, Enter prioriza o primeiro resultado existente. A opção de criar tarefa aparece no fim e interpreta data e prioridade.

## Notas (`V.notas`)

- Notas com título e corpo, que podem ser fixadas (`pinned`).
- **Grupos:**
  - cada grupo tem nome e cor (doc `notes.groups`);
  - um filtro por grupo fica no topo, e o grupo aberto é lembrado em `minhavida.ng`;
  - nota nova entra no grupo aberto;
  - dentro da nota, uma lista troca o grupo e tem "+ Novo grupo…";
  - apagar um grupo deixa as notas "Sem grupo", com Desfazer.
- Editor em folha (`openNote`), que salva enquanto você digita.

## Finanças (`V.financas`)

No computador, a grade é `.fgrid` de 2 colunas iguais a partir de 981 px. Quadros da mesma linha têm a mesma altura, e Resumo e Banco ocupam a linha toda (`.fspan`).

- **Resumo do mês:**
  - receitas, gastos e saldo;
  - gastos por categoria;
  - `Transferências` fica fora dos totais.
- **Lançamentos:**
  - criar, editar e excluir;
  - filtro por mês e categoria;
  - mudar a categoria de um lançamento do banco também muda os parecidos (mesma descrição normalizada, `dkey`) e marca `man: 1`, e o servidor passa a usar essa regra nos próximos.
- **Contas fixas** (`bills`):
  - vencimento por dia do mês;
  - marcar como paga cria o lançamento (`bill: '<id>@AAAA-MM'`).
- **Importar extrato:**
  - OFX (`parseOFX`) e CSV (`parseCSV`, `splitCSV`), com prévia;
  - cada linha ganha uma chave `imp`, para não duplicar.
- **Banco (Open Finance)** (`bankCard`, `pSync`, `pSyncServer`):
  - contas, saldos, cartões com limite, fatura atual e faturas anteriores (`cardBillsSec`);
  - o botão "Sincronizar" chama `MV.bankSync()`;
  - o servidor também sincroniza sozinho a cada 4 h e quando a Pluggy avisa;
  - erros da Pluggy aparecem no próprio card.
- **Investimentos** (`invSec`, `openInv`, `invData`, `portData`):
  - lista por tipo;
  - o detalhe mostra aplicado, bruto, IR + IOF e líquido, o gráfico até o vencimento e a tabela das faixas de IR (22,5% → 15%) e do IOF regressivo (`IOFT`);
  - **Previsão** mostra a carteira inteira no tempo;
  - a previsão usa o "CDI de hoje" ou a "Projeção do mercado" (Boletim Focus), e a escolha fica em `minhavida.invmode`;
  - as taxas vêm de `MV.rates()` (`loadRates`).
- **Olho** no cabeçalho de Finanças: esconde todos os valores em R$ no app inteiro (`brl()` passa a mostrar `R$ •••••`; `minhavida.hide`).
- **Regras de renda específicas do usuário** (`pIncome`, cliente e servidor):
  - TED de "XP Investimentos" de R$ 3.500 ou mais vira `Salário`;
  - de R$ 500 a R$ 3.500, `Bônus e 13º`;
  - para outra pessoa usar o app, ajuste essa função.

## Hábitos (`V.habitos`)

**Hub:**
- resumo com anel;
- Hoje, por período do dia;
- últimos 7 dias;
- **Evolução**: força média de 90 dias, com marcas quando um hábito novo começa;
- dias da semana;
- mapa do ano;
- cards de cada hábito.

**Regras:**
- **Força:** fórmula do Loop Habit Tracker (`hScores`).
- **Sequência:** `hStreak`.
- **Constância de 30 dias:** `hRate`.
- **Aviso "não falhe 2×":** `hMissed`.
- A semana vai de domingo a sábado.

**Detalhe** (`openHabit`):
- números do hábito;
- barra de formação até ~66 repetições, com base num estudo da UCL;
- calendário mensal;
- gráfico de força e dias da semana.

**Formulário** (`openHabitForm`):
- modelos prontos;
- frequência: todo dia, dias escolhidos ou n vezes por semana;
- meta de quantidade com unidade;
- período do dia;
- "Depois de…" (gatilho) e "Por quê".

**Ícones:**
- 113 ícones próprios em 9 categorias (`HI`, `HI_CAT`), escolhidos por busca, categoria ou **Auto**;
- **Auto** (`hAuto`) decide pelo nome do hábito: as palavras genéricas de `HGEN` não decidem sozinhas e, entre palavras fortes, vence a primeira;
- o seletor (`hPick`) também é usado pelos baralhos.

## Estudos (`V.estudos`)

Abas: **Visão geral** (baralhos e números do dia), **Cards** (navegador) e **Estatísticas**.

### Baralhos e cards

- Baralho com nome, ícone, cor, descrição e opções (veja `DOPT` em [DADOS.md](DADOS.md#decks-baralhos)).
- **Tipos de card:**
  - básico;
  - ida e volta (dois cards);
  - **digitar**;
  - **omissão** `{{c1::…}}` (um card por número).
- Navegador de cards com busca, filtro, suspender, esquecer ("Recomeçar", `cAct cforget`) e editar (`openCardForm`).
- "Difícil" (leech) marca o card depois de 8 esquecimentos.
- Voz (TTS) por baralho, opcional.

### Agendamento: FSRS-5 (`sched`)

- **Algoritmo:** pesos padrão `FW` (19 números), ou os pesos ajustados (`wNow()` lê `hist._w`).
- **Retenção desejada** por baralho (`ret`, padrão 90%). O intervalo sai de `fI(s, ret)` com *fuzz* (`fFuzz`).
- **Passos de aprendizado** à moda do Anki: 1 e 10 min, e 10 min no reaprendizado. Respostas no mesmo dia usam a fórmula de curto prazo (`fSs`).
- **Dia de estudo:** vira às 4h (`sday`).
- **Fila** (`sQueue`): limites diários por baralho e separação de irmãos (`bury`, que esconde o outro lado até amanhã).

### Sessão de estudo (`sOpen`, `sRender`, `sAns`, `sUndo`, `sClose`)

- **Mostrar a resposta:** espaço ou Enter.
- **Notas:** 1 Errei, 2 Difícil, 3 Bom, 4 Fácil. Cada botão mostra o próximo intervalo.
- **Desfazer:** `z`.
- **Escrever a resposta** em qualquer card:
  - liga e desliga pelo botão de teclado ou pela tecla `W`;
  - a escolha é por aparelho (`mv.swr`);
  - o app mostra "Você escreveu" acima da resposta **sem dar veredito**, porque o usuário prefere escolher a nota.
- **Cards "Digitar":**
  - a correção é tolerante (`tyJudge(digitado, verso, tolerância)`);
  - aceita acento, pontuação, alternativas (`;` `,` `/`, texto sem parênteses, inglês sem "to") e erro de digitação;
  - palavras de até 4 letras só aceitam duas letras trocadas, e números têm de ser exatos;
  - o veredito sugere uma nota: o botão sugerido ganha um anel, e espaço ou Enter respondem com ela;
  - a tolerância é por baralho: exata, normal ou flexível (ordem das palavras, artigos e "ou").
- **Gravações:**
  - durante o estudo, `save(mod, 5000)` junta as gravações por 5 s;
  - ao fechar, `flushSaves()`.
- **Cada resposta:**
  - entra no `hist` (`hAdd`) e no `revlog` do dia;
  - o desfazer remove as duas (`hRm`);
  - "Recomeçar" grava uma entrada `0`.

### Importar (`sImport`, `sParse`, `sImpPv`, `sImpGo`, `sImpFile`)

- **Formato:** uma linha por card, `pergunta ; resposta ; etiquetas`.
- **Separadores:** também aceita `|` e tab, até misturados no mesmo texto.
- **Arquivos:**
  - `.txt` exportado do Anki (lê o `#separator`);
  - CSV com cabeçalho;
  - um modelo para baixar.
- **Não aceita** `.apkg`.
- **Cards "Digitar"** também podem ser criados pela importação.

### Estatísticas (`sStats`, `drawStudy`)

- **Filtros:** período (7, 30, 90, 365 dias ou tudo) e baralho.
- **Resumo:**
  - % de acertos nas revisões contra a meta (anel), com a frase-guia;
  - acertos em tudo;
  - respostas, tempo estudando, tempo por card, cards novos;
  - dias estudados, sequência e recorde;
  - variação contra o período anterior.
- **Gráficos:**
  - acertos ao longo do tempo (`lineChart`, com a linha da meta);
  - respostas por dia, semana ou mês (barras empilhadas novos/aprendendo/revisões, `sStack`);
  - uso de cada botão, intervalos, dificuldade, acertos por baralho, jovens × maduros e "memória agora";
  - horário do dia, que vem do `hist` e mostra a melhor janela de 3 h;
  - cards mais difíceis.

### Ajuste ao seu jeito (otimizador do FSRS)

- **Quando libera:** com **300 revisões completas** (`HMIN`), contadas só para cards cujo histórico está inteiro (sem `p: 1`).
- **Como treina** (`fOpt` em `estudos-historico.js` + `fsrs-worker.ts` + `src/shared/fsrs-opt.ts`):
  - otimiza os 19 pesos com Adam, gradiente exato (`fGrad`) e uma penalidade que puxa para o padrão;
  - roda num **Web Worker dedicado** (`fsrs-worker.ts`) para não travar a interface (com fallback em fatias se o navegador não suportar Worker);
  - a perda é a entropia cruzada das revisões com 1 dia ou mais, e as respostas no mesmo dia seguem a fórmula de curto prazo, igual ao `sched`;
  - separa 20% das sequências fora do treino (`pSplit`) para medir o ganho real sem decorar os dados.
- **Quando adota:** só se o erro melhorar (`fEval`, RMSE por faixas). Aí grava `hist._w` e refaz estabilidade e dificuldade dos cards com histórico completo (`hRecalc`).
- **Volta atrás:** Desfazer (`sOptUndo`) e "Voltar ao padrão" (`sOptReset`).
- **Ponto de partida:** o histórico começou na v13 (2026-12-06). As revisões anteriores não contam.

## Zenless Zone Zero (ZZZ) (`V.zzz`)

Hub completo para gerenciamento da conta de Zenless Zone Zero (`#zzz`, cor de destaque `amber` `#f28c38`). Os dados estáticos do jogo ficam em `public/zzz/` (`dados.json`, `regras.json`, `banners.json`, `farm.json`, `motores-obtencao.json` e `img/*.webp`) e o progresso da conta no documento `zzz`.

Abas internas:
- **Visão geral (`zVisao`):**
  - nível de conta **Inter-Knot** (1–60), patente de Proxy e teto de nível máximo de agente/motor (`zCapInfo`); depois da primeira sincronização o IK fica só leitura ("da conta");
  - painel **Bateria e semana** (`zBatWeekCard`): com a HoYoLAB ligada mostra a bateria da conta, o botão **Atualizar bateria** (`MV.zzzNote()`, lido sozinho a cada 10 min com o hub ou Hoje abertos) e as diárias (atividade x/400, raspadinha, locadora); sem a HoYoLAB volta ao modo manual (1 ponto a cada 6 min, atalhos −40/−60/+60 Café). Contagens regressivas do reset diário, semanal/Caça Notória (marcador manual de 3 lutas grátis/semana, a HoYoLAB não informa), Shiyu Defense e Deadly Assault (fim real da temporada lido da conta, com a regra de ciclo do `regras.json` como reserva);
  - **Banners atual e próxima fase** (`zRenderBanners` + `zBanners`) vindos do calendário da conta (`gacha_calendar`, com os rank A e motores em destaque; `banners.json` só como reserva), contagem regressiva ao vivo e botão "Quero" vinculado ao planejador de tiros;
  - resumo rápido dos agentes abaixo do teto do Inter-Knot.
- **Agentes (`zAgentesView`, `zOpenAg`):**
  - catálogo completo (65 agentes na v3.4) com ícone e retrato `.webp` locais (fallback neutro com iniciais e cor do atributo), filtros por posse, abaixo do teto IK, raridade, atributo e especialidade;
  - indicador visual por agente se está no nível máximo para o Inter-Knot atual (`No teto IK` ou `Falta p/ X`);
  - folha de edição completa: posse, nível (1–60), promoção (0–5), Mindscape (0–6), 5 habilidades (1–12), Núcleo/Core (A–F), motor equipado (nível e refinamento), conjunto de Discos 4+2 em uso, objetivo e status (`pronto` / `em andamento`), e prévia dos materiais necessários até o teto. Para agentes da conta (`src: 'hoyolab'`) os campos sincronizados ficam travados e só as metas de discos e o status são editáveis.
- **Motores (`zMotoresView`, `zOpenWp`):**
  - catálogo completo (106 W-Engines na v3.4) com ícone, ATQ, sub-atributo, passiva, **forma de obtenção** (`motores-obtencao.json`) e cadastro manual de posse, nível, refinamento e quantidade. Os motores equipados e os que aparecem no histórico de sinais são marcados como seus sozinhos (com o número de cópias obtidas).
- **Equipes e Farm (`zEquipesView`, `zOpenTeamForm`, `zBuildFarmPlan`):**
  - criador de equipes de até 3 agentes + Bangboo e metas configuráveis (nível, habilidades, núcleo, motor); agentes e Bangboos da conta aparecem primeiro, com ★ e nível;
  - times usados no Shiyu Defense e no Deadly Assault entram sozinhos (selo HoYoLAB). Os times salvos dentro do jogo **não** vêm: a HoYoLAB não tem rota para eles;
  - **Sinergia da equipe:** verifica automaticamente a Habilidade Adicional de cada agente (`zCheckAdditional`, dados da Hakushin) e mostra o Bangboo escolhido;
  - **Meu inventário (`zOpenInvDlg`):** cadastro manual de materiais possuídos, descontado automaticamente do cálculo;
  - cálculo de materiais faltantes agrupado por desafio (`farm.json`), rotina de farm distribuída por dia (240 ou 300 bateria com Café) e envio direto para **Tarefas** (Hoje ou próximos 7 dias, com Desfazer).
- **Sinais e Desejos (`zSinaisView`, `zOpenWishDlg`):**
  - planejador de tiros com Polychromes, fitas, pity, garantia do 50/50 (e 75/25 do motor) e Inter-Knot Membership (com data de fim) lidos da conta; o formulário manual só aparece antes da primeira sincronização. A projeção até o fim do banner objetivo soma 60/dia das diárias, 90/dia enquanto a Membership durar e os Policromos que faltam pegar nos eventos;
  - quadro **Eventos com Policromos** (`activity_calendar`): quanto cada evento dá, quanto já foi pego e contagem regressiva;
  - **histórico de sinais** atualizado sozinho: ao abrir o hub, se a última leitura passou de 15 min, o app chama `MV.zzzGachaSync()` (`zAutoGacha`) e avisa quantas puxadas novas entraram; o cabeçalho mostra quando foi lido. O histórico é completado até a primeira puxada da conta (cursor por canal);
  - lista de desejos de agentes e motores com prioridade (Alta, Média, Baixa);
  - importação de histórico de sinais via link `authkey` (`POST /api/zzz/gacha` no Worker).
- **Relatório (`zRelatorioView`, `zExportCSV`):**
  - resumo da conta e tabela de todos os agentes possuídos com exportação em **CSV** (UTF-8 com BOM, separador `;`) e impressão/PDF via `window.print` (`@media print` dedicado).
- **Sincronização HoYoLAB (`zSyncNow`):**
  - botão no cabeçalho chama `MV.zzzSync()` → `POST /api/zzz/sync` (`src/zzz.js`) e também roda a cada 4 h no cron próprio do ZZZ (minuto 47); se a HoYoLAB recusar, o aviso aparece na aba e a edição manual continua funcionando normalmente.
- **Paleta Ctrl/⌘ K:** atalhos para Equipes e Farm, Sincronizar HoYoLAB e busca direta por qualquer agente do catálogo.

## Ajustes e conta

- **"Mascote e ajustes":** imagem da mascote, estado da Agenda e do Banco, conta logada, instalar o app e sair.
- **"Backup dos dados"** (`backupDlg`): baixar e restaurar um JSON.
- **Instalar:**
  - no Android e no computador, usa o prompt do navegador;
  - no iPhone, mostra a instrução "Compartilhar → Adicionar à Tela de Início".
