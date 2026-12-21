# Plano do redesign KŌBŌ 98

Ramo `redesign-kobo98`, worktree `C:/Users/noeli/Documents/app-kobo98`, criado a partir do `hermes` (mv-v61, o que está no ar).
O dono pediu o fluxo inteiro sem paradas ("yolo até terminar e publicar"): os pontos de parada viram checagens internas do maestro.

## Decisões de arquitetura

1. **CSS em duas camadas.** Os 33 arquivos antigos vão para `src/client/styles/legado/` e entram no build dentro de `@layer legado`, sem `!important` (plugin `legado` no `vite.config.js`). Tudo o que é KŌBŌ 98 fica fora de camada e por isso sempre ganha do legado, sem briga de especificidade. O legado continua dando estrutura e comportamento (folhas, gestos, estados escondidos) até cada rota ser refeita.
2. **Entrada única do visual:** `src/client/styles/app.css` só importa a pasta `styles/k98/`:
   - `fontes.css`: DotGothic16, VT323 e IBM Plex Mono **hospedadas no próprio app** (`public/fonts/k98/`). A CSP real (`font-src 'self'`, `style-src-elem 'self'`) bloqueia o Google Fonts, ao contrário do que diz o REDESIGN.md, e o app precisa abrir sem internet.
   - `base.css`: o `k98.css` adaptado (raiz `.k98` no lugar de `.k`, `.knum` no lugar de `.num`, porque `.k` e `.num` já existem no app com outro sentido; sem os interruptores de protótipo `.tg`/`.ov`/`.scrim`, porque `.ov` já é a camada de diálogos do app).
   - `comum.css`: neutraliza o legado (cantos, desfoque, sombras difusas, fontes) e remapeia os tokens antigos para a paleta nova, para que nada fique com cara de vidro enquanto não for refeito.
   - `casca.css`: casca do PC e do celular.
   - Um arquivo por rota: `hoje.css`, `rami.css`, `agenda.css`, `tarefas.css`, `notas.css`, `financas.css`, `habitos.css`, `estudos.css`, `zzz.css`, `dialogos.css`, `boot.css`. Cada construtor mexe só no seu.
3. **Casca nova** em `index.html` + `app/k98-casca.js` (chamado pelo `render()`):
   - PC (≥ 1100 px): coluna de ícones `.icons`, `#main`, doca da Rami `.dock` (some no Hoje e na própria conversa) e barra de tarefas `.task` (MENU, janela atual, RAMI.SYS, letreiro com o `#sync`, Buscar, Novo, relógio).
   - Celular: `.mbar` (工房 · Rota + busca), `#main`, faixa `.mrami` (fala da Rami com dados reais da rota; toque abre a conversa), abas `.mtabs` (Hoje, Agenda, Tarefas, Finanças, Mais) e `.fab`.
   - Reaproveita o que já funciona: MENU e Mais abrem a gaveta (`gavetaMenu`), Novo abre `newMenu`, Buscar abre a paleta (`cmdk`), o + chama `runFab`. Os IDs `#estela-nav`, `#tb-add`, `#sync` continuam existindo porque `dialogos.js` e outros dependem deles.
   - A doca do PC mostra as últimas falas da conversa aberta e tem o `C:\HUB>`; enviar usa o mesmo caminho da barra do Hoje (rascunho, modo Perguntar/YOLO, trava de toque duplo).
4. **Ícones:** `app/k98-icones.js` lê `icones.json` (copiado para `src/client/k98/icones.json`) e gera os SVG em pixel. O `ic()` de `identidade.js` passa a devolver o ícone em pixel quando existe um equivalente; os outros continuam com o traço antigo, recolorido.
5. **Rami:** os seis bichinhos (`src/client/k98/rami-*.svg`, extraídos das pranchas com as classes `halo`/`blk` para piscar) via `app/k98-rami.js`. Retrato em texto: `src/client/k98/rami_100.txt`, lido com `?raw` e posto no `<pre>` do `.asc`. **O dono troca esse arquivo** (mesmo nome, 100 × 44) e publica de novo.
6. **Nome:** "Estela" vira "Rami" em toda a interface (títulos, rótulos, aria, manifesto, aviso de instalar, "Rami e ajustes"). Nomes técnicos (classes `estela-*`, chaves do `localStorage`, `data-act`) ficam como estão.
7. **Tema único.** O KŌBŌ 98 tem um visual só; claro/escuro/automático e papel de parede deixam de aparecer nos ajustes (as preferências gravadas continuam lá, sem efeito). A arte da Eldreda sai da interface.

## Tarefas por rota (ordem do pedido)

Cada construtor recebe o briefing do PROMPT-HERMES.md. Arquivos permitidos abaixo; **tudo o resto é proibido** (base, casca, `index.html`, `main.js`, `api.js`, Worker, dados).

| # | Rota | Telas | Pode alterar | Pronto quando |
|---|------|-------|--------------|---------------|
| 1 | Hoje | Main, MHoje | `app/telas.js` (só `V.hoje` e helpers dele), `styles/k98/hoje.css` | janela HOJE.EXE única, retrato à direita (PC, escala 1,05) / no topo (celular, 0,52), data, saudação, fala da Rami, próximo compromisso, próxima tarefa, linha `C:\HUB>`; tocar no retrato abre a conversa |
| 2 | Rami | PcRami, MRami | `app/hermes.js`, `hermes-arquivos.js`, `hermes-pensamento.js`, `hermes-voz.js`, `hermes-movimento.js`, `estela-controles.js`, `constelacao.js`, `markdown.js`, `styles/k98/rami.css` | conversa como terminal (você em ciano `C:\HUB>`, Rami em rosa `RAMI>`), lista CONVERSAS.LOG, RAMI.CHR com estados, seletor de modelo, anexos, voz, fila e pensamento funcionando |
| 3 | Agenda | PcAgenda, MAgenda | `app/pagina-agenda.js`, `styles/k98/agenda.css` | AGENDA.CAL (mês), janela do dia, PROXIMOS.TXT (PC) |
| 4 | Tarefas | PcTarefas, MTarefas | `app/pagina-tarefas.js`, `styles/k98/tarefas.css` | TAREFAS.TXT com grupos, prioridade em etiqueta, concluídas riscadas; TAREFA.DET no PC |
| 5 | Notas | PcNotas, MNotas | `app/pagina-notas.js`, `styles/k98/notas.css` | NOTAS.DIR com busca, grupos e fixadas; editor .TXT ao lado (PC) / em folha (celular) |
| 6 | Finanças | PcFinancas, MFinancas | `app/pagina-financas.js`, `app/investimentos.js`, `styles/k98/financas.css` | RESUMO.DAT, CONTAS.FIX, BANCO.XP, LANCAMENTOS.CSV, abas Mês/Investimentos, olho troca valores por barras pontilhadas |
| 7 | Hábitos | PcHabitos, MHabitos | `app/habitos.js`, `styles/k98/habitos.css` | HOJE.HAB, EVOLUCAO.GRF, MAPA-DO-ANO.MAP, cartões por hábito |
| 8 | Estudos + sessão | PcEstudos, MEstudos, PcSessao, MSessao | `app/estudos-pagina.js`, `estudos-sessao.js`, `estudos-baralho.js`, `estudos-estatisticas.js`, `estudos-importar.js`, `styles/k98/estudos.css` | HOJE.FSRS, BARALHOS.DIR, AJUSTE.FSRS, abas; SESSAO.FSRS com virada do card e notas Errei/Difícil/Bom/Fácil |
| 9 | ZZZ | PcZzz, MZzz | `app/zzz.js` **exceto** `navHTML`, `syncEstelaNav`, `render`, `renderPart`, `styles/k98/zzz.css` | BATERIA.SAV, RESETS.CLK, CONTA.DAT, BANNERS.CAL, abas; retratos reais do app |
| 10 | Diálogos | Dialogos, MFolhas | `app/dialogos.js` (exceto `syncChromeInert`, `gavetaToolsHTML`), `app/comandos.js`, `app/folha-ios.js`, `app/hig-menu.js`, `styles/k98/dialogos.css` | folhas/janelas de formulário, confirmações, MENU, NOVO, busca, avisos, ajustes no padrão novo |

**Fica com o maestro (compartilhado):** `index.html`, `main.js`, `vite.config.js`, `styles/app.css`, `styles/k98/{fontes,base,comum,casca,boot}.css`, `app/k98-*.js`, `app/identidade.js`, `app/ajudantes.js`, `app/base.js`, `render()`/`navHTML()`/`syncEstelaNav()` em `zzz.js`, `public/` (ícones, manifesto, `sw.js`), a inicialização (`api.js` → tela de entrada) e a troca de Estela por Rami fora das rotas.

## Execução

- Fase 1 (maestro): base + casca + ícones + Rami + nome; commit.
- Fase 2 (piloto): Hoje com um construtor no Haiku (`hermes -z ... -m claude-haiku-5-5 --provider anthropic`, worktree própria), revisão.
- Fase 3 (ondas de três): Rami, Agenda, Tarefas → Notas, Finanças, Hábitos → Estudos, ZZZ, diálogos. Um commit por rota.
- Inicialização (maestro), revisão final em 390/360/1440, build + check + testes, publicação.

**Por que `hermes -z` e não `delegate_task`:** esta conversa vem pelo servidor de API, onde a delegação roda em segundo plano e o resultado chega depois que o turno acaba (o app daria a resposta como encerrada no meio do trabalho). Rodar cada construtor como processo `hermes -z` com `-m claude-haiku-5-5` dá o mesmo resultado (subagente Haiku, sem contexto da conversa, numa worktree própria) com o modelo garantido na linha de comando e sem mexer na configuração global do Hermes.

## Decisões tomadas sem perguntar (modo yolo; regra 8 do prompt)

O prompt pede para perguntar quando a prancha conflita com o app. Como o dono pediu o fluxo inteiro sem paradas, a regra usada foi: **nada de função nova, nada de função perdida**.

- Prancha mostra algo que o app não tem → fica de fora: feriados na agenda, TAREFA.DET com seleção, legenda de estados do RAMI.CHR (só o estado atual aparece), janela TAREFAS.TXT dentro da conversa no celular, seção CRIAR da Rami.
- App tem algo que a prancha não mostra → continua, no estilo novo: chat local, custos e pensamento da Rami, convite de instalar, aviso de dados de exemplo, tarefas e contas do dia na agenda.
- Agenda: o app abria em semana. Agora a grade do mês fica sempre à vista e a semana atual vem marcada nela. Mês e semana continuam usando os mesmos dados e as mesmas ações.
- Hoje no celular: a fala da Rami aparece só na faixa de baixo (`.mrami`), para não repetir.
- Entrada: as linhas do teste de memória dizem só o que é verdade nessa hora (acervo local, rede, conta ainda não entrou). Os números inventados da prancha saíram.
- Nomes técnicos com "estela" (classes, chaves, `data-act`, nomes de função) ficaram iguais. Só o texto que aparece na tela mudou.

## Verificação

`npm run build && npm run check && npm test`; capturas no Edge headless (9333) com a API simulada (`tools/dev/k98/fotos.mjs`) em 390, 360 e 1440, comparadas às pranchas; medida de texto cortado e rolagem lateral.

## Revisão de 21 de dezembro de 2026 (celular e PC)

O dono relatou botões saindo do lugar ao rolar, principalmente no celular, e mandou o retrato da Rami em texto. A revisão foi feita com dois mapeamentos independentes (celular e PC) e correção em seguida.

- **Retrato da Rami:** `src/client/k98/rami_100.txt` (100 × 44, celular) e `rami_160.txt` (160 × 70, PC, classe `hd` do `.asc`) são o desenho do dono. Ficam em rosa sobre o fundo escuro da janela, como o `DESIGN.md` manda; as versões `.ans` com fundo ciano são arte decorativa e não entram na interface.
- **Nada se mexe ao rolar:** o botão + descia 140 px por cima das abas (`fab-hide`); saiu. `barra.js` e `lente.js` foram removidos e `hig-retorno.js` deixou de ligar `ph-min`: as três classes já não mudavam nada no visual novo e só forçavam o recálculo de estilo da página inteira.
- **Movimento só em degraus:** a camada `k98-comum` zera todas as transições do visual antigo (`transition: none`); o toque que encolhia e voltava com mola (`mv-afunda`) está desligado em `movimento.js`; fechar folha (80 ms) e soltar a linha deslizada (120 ms) usam `steps()`; a faísca de concluir virou quadradinhos em 4 degraus.
- **Convite de instalar no PC:** é um balão fixo acima da barra de tarefas. Dentro do fluxo ele chegava segundos depois e encolhia a janela do Hoje.
- **Doca da Rami:** só a partir de 1280 px de largura (antes 1100), e só redesenha quando o texto muda.
- **Botão + no celular:** um só por tela (a Agenda tinha um segundo, próprio, exatamente em cima do da casca). No Hoje os controles do campo `C:\HUB>` recuam 46 px à direita para não ficar embaixo dele.
- **Rolagem elástica:** `overscroll-behavior: none` na página e `contain` no `#main`; puxar para baixo no topo não desloca mais a tela.
- **Conversa da Rami (pranchas MRami, MRamiModelo, MPlanos, MConversas e as três do PC):** barra de escrita com anexar, modelo com esforço, permissão e `N% DO PLANO`; `MODELO.CFG` (à direita no PC, folha no celular); `PLANOS.DAT` com faixa por plano e `RAMI.CFG` ao lado; `CONVERSAS.LOG` com busca e grupos por data; linha `[TRABALHOU N S · N ETAPAS]` com etiquetas; `APROVAR.DLG` em âmbar. "Trabalhos grandes" saiu da interface (o Worker não mudou).
- **Onde a conversa difere da prancha, de propósito:** as sugestões preenchem o campo em vez de enviar (para "Criar tarefa" poder ser completada); a aprovação fica no bloco acima do prompt, não no meio das mensagens; `RAMI.CHR` mostra só o estado atual; no celular nenhuma aba fica marcada na conversa.
- **Um corte de largura só:** o JS da conversa usava 1020 px e o CSS 760 px; agora os dois usam 760.
- **Método de teste que engana:** ir para a mesma URL com outro `#rota` não recarrega a página. Depois de `npm run build`, os roteiros precisam de `Page.reload` com `ignoreCache`, senão medem o CSS antigo.
- **Ficou de fora:** alvos de toque de 32 px nas abas e setas (as pranchas desenham 32 px; só fechar e opções das barras de título ganharam área de 44 px); os chips de filtro e o rodapé de contagem da prancha MTarefas (função nova); o foco que cai no `body` ao fechar com Esc um formulário aberto pelo Novo; anexos, gravação de voz e o visualizador de arquivos da conversa, que seguem com o visual anterior e não foram testados nesta rodada.
