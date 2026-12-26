# Conversa ativa, monitor ultrawide e conversas lado a lado

Pedido em 26/12/2026: "Tem um subagente rodando numa conversa, então deve mostrar que essa conversa também está rodando. [...] Dê uma revisada no tamanho das telas, porque tenho o meu monitor aqui no Windows, é um ultrawide de 34 polegadas. [...] Coloque também a possibilidade de eu estar com vários chats na tela ao mesmo tempo." Ramo `nativo-lado-a-lado`, a partir de `d836451`.
Agora: F2, fotografar todas as telas do computador nos tamanhos dele.

| Nº | Função | Pronto quando | Android | Linux | Windows | Roteiro | Commit |
|---|---|---|---|---|---|---|---|
| F1 | Conversa com agente trabalhando aparece ativa | Com agente rodando, na fila ou esperando o OK: ativa na lista, na entrada, dentro dela, na barra do computador e na web; apaga sozinha, com a tela parada, quando ele acaba; escrever continua livre | provada | provada | a fazer | agentes, `ConversaAtivaTest`, `una.test.mjs` | |
| F2 | Telas no ultrawide | Todas as telas conferidas em 3440x1440, 2560x1080, 1920 e 1366, a 100% e 125%, com folhas; a janela abre num monitor que existe | não muda | a fazer | a fazer | `FotosLargasTest` | |
| F3 | Conversas lado a lado | Duas ou mais usáveis por inteiro ao mesmo tempo, sem trocar rascunho, anexo ou ditado; a arrumação volta ao reabrir | não muda | a fazer | a fazer | | |

## Evidência
- F1 Android: `bancada.sh usar python3 ferramentas/roteiros/agentes.py`, 29 ok, 0 falhas, 26/12 03:08. `avisos`, 32 ok.
- F1 Linux: `ConversaAtivaTest`, vista falhando sem a mudança.
- F1 servidor e web: `una.test.mjs`, 275 no conjunto, e as três telas da web olhadas com agentes de mentira.

## Notas
- `trabalhando` continua sendo só a vez da própria Rami. Os agentes vão em `agentes: {rodando, fila}` e `precisa`: juntar os dois faria a próxima mensagem ir para a fila sem motivo.
- A lista não espera mais que 2,5 s pelo Hermes para tirar da conta quem acabou.
