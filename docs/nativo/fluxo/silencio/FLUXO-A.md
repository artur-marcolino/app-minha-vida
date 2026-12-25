# Seu jeito de trabalhar

Siga-o como está.

1. Leia `CLAUDE.md`, `docs/nativo/ESTADO.md` e `docs/nativo/CONSTRUTOR.md`.
2. Faça todas as funções da tarefa, com os testes do núcleo. Compile quando quiser com `ferramentas/bancada.sh compilar`.
3. Escreva os seus roteiros e prove no emulador com `ferramentas/bancada.sh usar python3 <roteiro>` e no Linux com `ferramentas/tela-pc.sh <roteiro>` ou o seu `.gnome.sh`.
4. Windows: cada envio roda a prova inteira no GitHub. Confira com `ferramentas/enviar.sh revisar` e envie com `git branch -f completo/$(git rev-parse --abbrev-ref HEAD) && enviar-github "$PWD" completo/$(git rev-parse --abbrev-ref HEAD)`. Espere com `ferramentas/enviar.sh esperar`. Um envio novo no mesmo ramo cancela o anterior.
5. No fim, a bateria completa.

**Não use nesta execução:** `bancada.sh rapido`, `bancada.sh curta`, `enviar.sh rapido`, a lista de funções (`docs/nativo/FUNCOES.md`) nem a regra de um commit por função.
