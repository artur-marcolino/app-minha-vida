# Lista de funções (modelo)

Um pedido com mais de uma função vira uma lista destas, em `docs/nativo/funcoes/<nome-do-ramo>.md`, no primeiro commit do ramo. Quem chega depois continua o trabalho lendo só a lista e `git log`. Pedido de uma função só dispensa a lista.

## Regras

- **Uma por vez, na ordem.** Um commit por função, com o número dela na mensagem: `F2: ...`.
- **Estados:** `a fazer`, `fazendo`, `esperando Windows`, `provada`. Só vira `provada` com a evidência escrita: o comando, o resultado e, no Windows, o número da rodada.
- **No máximo uma função em `esperando Windows`.** Enquanto ela roda, comece a próxima. Se falhar, consertar vem antes de continuar.
- **Pedido novo do Artur:** correção entra na função atual; função nova entra no fim da lista, com a data.
- **"Pronto quando" é conferível:** o que se faz e o que se vê ou fica gravado no servidor. "Funciona bem" não serve.
- **Cada sistema tem o seu estado.** `não muda` quando a função não toca nele, com o motivo se não for óbvio. Tela comum toca nos três.
- **O roteiro nasce com a função:** `ferramentas/roteiros/<função>.py` (emulador), `.pc.sh` (Linux) e `.ps1` (Windows). O nome dele vai na linha da função.
- Peças prontas dos roteiros: `ferramentas/roteiros/comum.py`. Todo roteiro da pasta entra sozinho na bateria da madrugada.
- A lista é atualizada no mesmo commit que muda o estado. Decisão que alguém precisaria saber para continuar vai em "Notas".

## O que cada mudança exige

A regra (26/12/2026) e de onde ela vem: `~/Documentos/fluxo-app/6-embasamento-dos-testes.md`.

| Quando | Comando | O que faz |
|---|---|---|
| Toda mudança | `bancada.sh mudanca` | testes pequenos e a prova da própria função. Tocou em aprovação, login, dados ou atualização, soma sozinho os roteiros gerais da área |
| Ao publicar os apps, uma vez para o conjunto, ao mesmo tempo | `ensaio-atualizacao.sh` e `enviar.sh rapido` | o arquivo final entra por cima do publicado e abre; o Windows, no GitHub. `publicar-app.sh` recusa APK que não passou no ensaio |
| De madrugada, sozinha | `madrugada.sh` (timer) | tudo, no notebook e no Windows. Falha que se repete vira um agente, que conserta e avisa |

Várias mudanças numa noite: cada uma passa no seu `mudanca` e entra em `nativo`; número de versão, ensaio e Windows ficam para a hora de publicar todas. Só servidor: `mudanca` já roda os testes dele. Com alguém esperando, ninguém roda a completa.

## Modelo, para copiar

```
# <Pedido em uma linha>

Pedido em <data>: "<palavras do Artur>". Ramo `<ramo>`, a partir de `<commit>`.
Agora: <função atual e o próximo passo concreto, em uma frase>.

| Nº | Função | Pronto quando | Android | Linux | Windows | Roteiro | Commit |
|---|---|---|---|---|---|---|---|
| F1 | Adiar o aviso por 1 h | Tocar em "Mais tarde" tira o aviso e ele volta em 1 h; o servidor grava `adiado_ate` | provada | provada | esperando Windows | adiar-aviso | 1a2b3c4 |
| F2 | Escolher o tempo de adiar | ... | fazendo | a fazer | a fazer | adiar-aviso | |

## Evidência
- F1 Android: `bancada.sh usar python3 ferramentas/roteiros/adiar-aviso.py`, 6 ok, 0 falhas, 23/12 18:40.
- F1 Windows: rodada 51428135174, em andamento.

## Notas
- <o que foi decidido, o que foi tentado e não serviu, o que falta perguntar>
```
