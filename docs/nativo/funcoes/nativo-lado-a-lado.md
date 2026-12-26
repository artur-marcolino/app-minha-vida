# Conversa ativa, monitor ultrawide e conversas lado a lado

Pedido em 26/12/2026: "Tem um subagente rodando numa conversa, então deve mostrar que essa conversa também está rodando. [...] Dê uma revisada no tamanho das telas, porque tenho o meu monitor aqui no Windows, é um ultrawide de 34 polegadas. [...] Coloque também a possibilidade de eu estar com vários chats na tela ao mesmo tempo." Ramo `nativo-lado-a-lado`, a partir de `d836451`.
Agora: as três escritas; falta a rodada de testes do conjunto e publicar.

| Nº | Função | Pronto quando | Android | Linux | Windows | Roteiro | Commit |
|---|---|---|---|---|---|---|---|
| F1 | Conversa com agente trabalhando aparece ativa | Com agente rodando, na fila ou esperando o OK: ativa na lista, na entrada, dentro dela, na barra do computador e na web; apaga sozinha, com a tela parada, quando ele acaba; escrever continua livre | provada | provada | a fazer | agentes, `ConversaAtivaTest`, `una.test.mjs` | 0b8ebbf |
| F2 | Telas no ultrawide | Todas as telas conferidas em 3440x1440, 2560x1080, 1920 e 1366, a 100% e 125%, com folhas; a janela abre num monitor que existe | não muda | provada | a fazer | `LarguraTest`, `FotosLargasTest`, lado (Windows) | 8a972ad |
| F3 | Conversas lado a lado | Duas ou mais usáveis por inteiro ao mesmo tempo, sem trocar rascunho, anexo ou ditado; a arrumação volta ao reabrir | não muda | provada | a fazer | `LadoALadoTest`, lado.pc, lado (Windows) | 8a972ad |

## Evidência
- F1 Android: `bancada.sh usar python3 ferramentas/roteiros/agentes.py`, 29 ok, 0 falhas, 26/12 03:08. `avisos`, 32 ok.
- F1 Linux: `ConversaAtivaTest`, vista falhando sem a mudança.
- F1 servidor e web: `una.test.mjs`, 275 no conjunto, e as três telas da web olhadas com agentes de mentira.

- F2: `LarguraTest` (8), vista falhando: nota com linha de 2664 pontos, folha a 1414 do lado esquerdo com o painel a 2980. Fotos de todas as telas olhadas em 3440x1440, 2560x1080, 1920x1080 e 1366x768; 8 delas também a 125% e em meia tela.
- F3: `LadoALadoTest` (11), vista falhando com as proteções desligadas (rascunho trocado, arrumação perdida, conversa repetida). `tela-pc.sh ferramentas/roteiros/lado.pc.sh`, 9 ok, em 1366x860 e em 3440x1440.

- F2 e F3 no Android, só para provar que nada mudou: `agentes` 29 ok; `avisos` 34 ok, em duas partes, porque o emulador passou dos 4 GB do processo dele e foi morto duas vezes. "Recusar" do segundo pedido falhou uma vez com o notebook a 30 de carga (uma mensagem empurrou a lista e o robô tocou nela) e passou nas duas seguintes. Nenhuma foto do celular mudou.

## Notas
- `trabalhando` continua sendo só a vez da própria Rami. Os agentes vão em `agentes: {rodando, fila}` e `precisa`: juntar os dois faria a próxima mensagem ir para a fila sem motivo.
- A lista não espera mais que 2,5 s pelo Hermes para tirar da conta quem acabou.
- F2 e F3 dividem arquivos (casca, conversa, folhas) e foram testadas juntas, numa rodada só de `mudanca`.
- No computador o painel ao lado das áreas e a área da Rami são a mesma coisa: o painel mostra a conversa em uso. Antes eram dois caminhos separados, e a mesma conversa podia abrir nos dois.
- A gaveta (`ConversaAberta.guarda`) separa o rascunho de duas conversas novas. Fechar e abrir de novo no mesmo lugar traz o rascunho de volta.
- `FotosLargasTest` não compara nada: tira as fotos para alguém olhar, e só roda com `MV_LARGAS`. O Gradle ignora variável mudada com o ajudante dele ligado: `pkill -f GradleDaemon` antes de trocar os tamanhos.
- Colar e arrastar arquivo para a conversa não existe hoje; não foi criado.
- Dois monitores com escalas diferentes no Windows não foram testados de verdade: só as contas de `pc/Janela.kt`.
- Variável de foto (`MV_LARGAS`, `MV_SO`) exportada no terminal vaza para o `bancada.sh`: o `rapido` foi de 109 para 341 s tirando fotos, e um roteiro rodou sem nenhum bloco e disse "0 falhas". Ponha na frente do comando, sem `export`.
- O Windows achou um defeito antigo que o Linux não via: `Conversas` criada sem conta conectada tentava limpar campos que ainda não existiam (o `init` ficava no meio da classe). A limpeza ficava pela metade. O `init` foi para o fim; prova em `SemContaTest`.
- As provas da casca rodam em meia escala (`ProvaPc.janela`): mesmas medidas, um quarto dos pontos. `LarguraTest` com dados de exemplo só roda no Linux, por causa do relógio parado.
