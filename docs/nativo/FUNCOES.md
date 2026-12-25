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
- Peças prontas dos roteiros: `ferramentas/roteiros/comum.py`. Os que já existem (essencial, avisos, agentes, plano, agenda, habitos) entram sozinhos no `completo`.
- A lista é atualizada no mesmo commit que muda o estado. Decisão que alguém precisaria saber para continuar vai em "Notas".

## O que cada mudança exige

| Mudança | Durante | Antes de publicar |
|---|---|---|
| Qualquer função do app | `bancada.sh mudanca`, com a prova própria da função em `ferramentas/roteiros/` ou nos testes | `bancada.sh completo` + Windows completo |
| Notificação, teclado, voz, login | `mudanca` + emulador e computador de verdade | igual |
| Aprovar pelo aviso, tela de bloqueio | `mudanca` | `bancada.sh completo` + `bancada.sh antigos` + Windows completo |
| Só Windows | `rapido` + Windows rápido | igual |
| Só servidor | `TZ=UTC npm test` | `npm test` + conferir os apps contra ele |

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
