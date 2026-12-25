# Seu jeito de trabalhar

Siga-o como está.

1. Leia `CLAUDE.md`, `docs/nativo/ESTADO.md`, `docs/nativo/CONSTRUTOR.md` e `docs/nativo/FUNCOES.md`.
2. Primeiro commit: a lista de funções da tarefa em `docs/nativo/funcoes/<ramo>.md`, pelo modelo.
3. Uma função por vez, um commit por função. Em cada uma:
   - faça a parte comum e o que for próprio de cada sistema, com o roteiro dela;
   - `ferramentas/bancada.sh rapido`; falhou, conserte antes de seguir. Se uma foto de referência mudou de propósito, abra a imagem e só então troque (`docs/nativo/FOTOS.md`);
   - passada curta: só o roteiro desta função, no emulador (`ferramentas/bancada.sh usar python3 <roteiro>`) e no Linux (`ferramentas/tela-pc.sh <roteiro>` ou o seu `.gnome.sh`);
   - se a função muda o Windows, ponha o roteiro dela em `ferramentas/roteiros/ATUAL` e envie com `ferramentas/enviar.sh rapido`.
4. Não fique parado esperando o Windows: comece a próxima função. Confira com `ferramentas/enviar.sh ver` ou `esperar <commit>`. Se falhar, consertar vem antes de continuar. No máximo uma função esperando o Windows.
5. No fim, uma vez, a bateria completa.

**Não use nesta execução:** `bancada.sh curta`.
