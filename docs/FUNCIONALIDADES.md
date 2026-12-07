# Funcionalidades

Cada tela, o que ela faz e onde está no código. Todo o código do app está em `src/app.html`. Para achar uma função, busque o nome. Para achar uma seção, busque o comentário `/* ---------- … ---------- */`.

## Estrutura comum

- **Navegação:**
  - Rotas por `location.hash`, definidas em `ROUTES`: `#hoje`, `#agenda`, `#tarefas`, `#notas`, `#financas`, `#habitos`, `#estudos`.
  - Cada rota tem uma cor de destaque (royal, azure, crimson, lav, gold, cyan, mint).
- **Computador:**
  - barra lateral de vidro com as rotas e os atalhos (Backup, Instalar, Mascote e ajustes);
  - **paleta de comandos** em Ctrl/⌘ K (`cmdk()`): busca itens, cria tarefas e pula para telas e ações;
  - atalhos de teclado no estudo.
- **Celular:**
  - barra de abas embaixo e botão-estrela para criar;
  - **folhas** (sheets) que se arrastam para fechar;
  - **gestos** de arrastar para os lados nos itens (concluir, excluir);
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
- notas fixadas.

No computador, as áreas da grade são `"ag tk" / "hb dn" / "nt nt"`. No celular, a ordem do HTML é a ordem de leitura.

## Agenda (`V.agenda`)

- **Calendário mensal** com o painel do dia (`.cols.eq` estica o painel até a altura do calendário).
- **Google Agenda:**
  - a seção `Google Agenda` usa `watchTool('Google Calendar', 'list_events', …)`;
  - criar, editar e excluir passam por `callTool`;
  - eventos em que o usuário é só convidado ficam **somente leitura**;
  - sem permissão, o app mostra "Conectar" (`gAsk` → `MV.login()`, que pede o escopo da agenda de novo).
- **Compromissos locais** (doc `events`) para quem não quer usar o Google.

## Tarefas (`V.tarefas`)

- Seções: Atrasadas, Hoje, Próximas, Sem prazo e Concluídas.
- Prioridade alta, média ou baixa.
- Prazo com atalhos (Hoje, Amanhã, Em 1 semana, Sem prazo).
- Criação rápida pelo campo do topo ou por Ctrl K.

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
- **Como treina** (`fOpt`):
  - otimiza os 19 pesos com Adam, gradiente exato (`fGrad`) e uma penalidade que puxa para o padrão;
  - a perda é a entropia cruzada das revisões com 1 dia ou mais, e as respostas no mesmo dia seguem a fórmula de curto prazo, igual ao `sched`;
  - o progresso libera a tela a cada 40 ms;
  - em dados simulados, leva cerca de 2 s.
- **Quando adota:** só se o erro melhorar (`fEval`, RMSE por faixas). Aí grava `hist._w` e refaz estabilidade e dificuldade dos cards com histórico completo (`hRecalc`).
- **Volta atrás:** Desfazer (`sOptUndo`) e "Voltar ao padrão" (`sOptReset`).
- **Ponto de partida:** o histórico começou na v13 (2026-12-06). As revisões anteriores não contam.

## Ajustes e conta

- **"Mascote e ajustes":** imagem da mascote, estado da Agenda e do Banco, conta logada, instalar o app e sair.
- **"Backup dos dados"** (`backupDlg`): baixar e restaurar um JSON.
- **Instalar:**
  - no Android e no computador, usa o prompt do navegador;
  - no iPhone, mostra a instrução "Compartilhar → Adicionar à Tela de Início".
