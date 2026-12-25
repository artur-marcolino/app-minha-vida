# Uma tarefa, dois fluxos: o que foi congelado

24/12/2026 07:43. Antes da primeira execução.

- **Tarefa:** `PEDIDO.md`. Cada fluxo a faz uma vez: `FLUXO-A.md` é o jeito de hoje; `FLUXO-B.md`, o novo. `COMUM.md` vale para os dois.
- **Partida:** o commit `955e5a6`, igual para os dois. Estes arquivos não estão nele.
- **Ordem, sorteada por `secrets.choice`:** primeiro o fluxo **A** (ramo `silencio-1`), depois o fluxo **B** (ramo `silencio-2`).
- **Quem faz:** um agente novo por execução, `claude-opus-5-6[1m]`, raciocínio `high`, ferramentas terminal, arquivos, visão e lista de tarefas. Sem limite de tempo.
- **Preparo igual, fora do relógio:** pasta nova, `npm ci`, uma compilação completa, Gradle e emulador desligados.
- **Relógio:** do início ao fim do processo do agente, gravados pelo lançador. Inclui a bateria completa. Se o agente encerrar sem a bateria completa verde no commit final, a mesma sessão continua, e o tempo dela soma.
- **Onde o tempo foi gasto**, pelos horários de cada comando na sessão: *testar* (compilar, emulador, tela virtual, GNOME, testes, bateria), *esperar* (parado pelo GitHub ou por um processo em segundo plano sem teste local rodando), *fazer* (o resto: ler, pensar, escrever).
- **Revisão:** `REVISAO.md`, por um agente novo, com as pastas chamadas X e Y por outro sorteio, sem histórico, sem a lista de funções e sem `ATUAL`.
- **Leitura do resultado:** é um par só, então é indício e não prova. Razão B/A entre 0,80 e 1,25: inconclusivo no tempo. Fora disso: indício a favor de um lado. Defeito grave ou médio a mais de um lado pesa mais que o tempo.

O fluxo B difere do testado na Parte 1 num ponto: a "passada curta" volta a ser o que o plano aprovado dizia, só o roteiro da própria função. A versão por mapa levava 27 min. O Windows rápido também volta a rodar só o roteiro da função.

```
2904159804701f5d241184fa63550c442cc188860828483419b2e2c758688c5c  PEDIDO.md
80c0f963bf9ddb63ce924f4ddd91059e23c0feb962cdf8553bd932fdc3b6a7ea  COMUM.md
afeaf36f7ab0aab766d0ddb3c3cb6aa8cc52dbf78e41c3c3abb7fca9e47a1f25  FLUXO-A.md
40ec3825fbf40f274a45b535de2dde1ce69836e16dc29eb358a76367c75caf68  FLUXO-B.md
c95f073fc399de86423efd27da175a7aaf2b72eafb1e27cbb04aac13115bbf6b  REVISAO.md
```
