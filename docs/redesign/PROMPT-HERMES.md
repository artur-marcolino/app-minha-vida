# Pedido para o Hermes (fluxo multi-agente)

A ideia: um agente principal no Opus, com raciocínio no máximo, planeja, divide, revisa e junta. Subagentes no Haiku constroem, uma rota cada um, em paralelo. Você só aprova nos pontos de parada.

Esta pasta deve estar dentro do projeto do app (por exemplo em `docs/redesign/`).

## 1. Preparar o Hermes (uma vez)

Rode no terminal, antes de abrir a conversa:

```
hermes config set agent.reasoning_effort xhigh
hermes config set delegation.model ID_DO_HAIKU
hermes config set delegation.max_concurrent_children 3
hermes config set delegation.worktree_isolation true
```

- **Modelo principal:** deixe o Opus como modelo da sessão (`hermes model`).
- **`ID_DO_HAIKU`:** o nome do Haiku do jeito que o seu provedor escreve. Veja em `hermes model`; pela API da Anthropic o Haiku atual é `claude-haiku-5-5`. Se os subagentes precisarem de outro provedor, defina também `delegation.provider`.
- **`xhigh`:** é o nível mais alto do Hermes. Se o seu provedor recusar, use `high`.
- **`worktree_isolation`:** cada subagente trabalha numa cópia própria do repositório (ramo e pasta separados), para um não pisar no arquivo do outro. Só funciona com git e no terminal local.
- **Três por vez:** dá para subir depois. Com a assinatura do Claude, Opus no máximo mais vários Haiku em paralelo gasta o limite de uso rápido.

Para voltar ao normal depois do teste:

```
hermes config unset delegation.model
hermes config set delegation.worktree_isolation false
hermes config set agent.reasoning_effort medium
```

## 2. O pedido

Cole o texto abaixo no Hermes.

---

Vamos aplicar o redesign KŌBŌ 98 no app minha-vida. Tudo o que você precisa está em `docs/redesign/`.

### Seu papel

Você é o maestro: planeja, divide o trabalho, delega aos subagentes com `delegate_task`, revisa o que voltar e junta tudo. Os subagentes são os construtores. Eles rodam num modelo menor e mais rápido, então o que garante a qualidade é o seu plano e a sua revisão, não a esperteza deles.

### Regras que valem para todo mundo

1. Trabalho no ramo `redesign-kobo98`. Não mexa no `main`.
2. É só a camada visual: HTML, CSS e o que for preciso no cliente para as animações e para a nova casca (ícones e barra de tarefas no PC, abas no celular). Não mude regras de negócio, dados, rotas da API nem o Worker.
3. A assistente passa a se chamar Rami onde hoje aparece Estela.
4. O retrato em texto vem do arquivo `rami_100.txt`. Leia o arquivo e ponha o conteúdo no `<pre>` do componente `.asc`. Não embuta o desenho no código e não troque o arquivo: eu mesmo vou substituir.
5. Os números e nomes das telas de referência são de exemplo. Use os dados reais que o app já carrega.
6. Respeite `prefers-reduced-motion` e mantenha tudo funcionando sem internet, como hoje.
7. Não publique. Nada de `npm run deploy` sem eu dizer que pode.
8. Se uma tela do app não tiver referência em `telas/`, ou se a referência conflitar com o que o app realmente faz, pergunte para mim em vez de inventar.

### Fase 0: plano (só você, sem delegar)

1. Leia `REDESIGN.md` inteiro, depois `DESIGN.md`, e abra as telas em `telas/`.
2. Leia o código do cliente e descubra, para cada rota, quais arquivos ela usa.
3. Escreva `docs/redesign/PLANO.md` com:
   - a lista de tarefas, uma por rota, na ordem: Hoje, Rami, Agenda, Tarefas, Notas, Finanças, Hábitos, Estudos (com a sessão), ZZZ, diálogos;
   - para cada tarefa: as telas de referência, os arquivos que ela pode alterar e como saber que terminou;
   - o que é compartilhado entre rotas e por isso fica com você.
4. Pare e me mostre o plano.

### Fase 1: base (só você, sem delegar)

Tudo de que as rotas dependem é feito por um agente só, antes de qualquer paralelo:

- tokens, componentes e animações do `k98.css` no estilo do app, fontes e ícones de `icones.json`;
- a casca do PC e a do celular, com a Rami no lugar da Estela;
- os componentes usados em mais de uma rota (janela, botões, campos, folhas, avisos, `.asc`).

Organize o CSS para que cada rota tenha o seu próprio arquivo, importado pelo estilo principal. Assim cada construtor mexe só no arquivo da rota dele. Se o projeto exigir um arquivo único de estilo, diga isso no plano e rode os construtores um por vez.

Faça o commit, pare e me mostre no PC e no celular.

### Fase 2: piloto (um construtor)

Delegue só a rota Hoje, usando o modelo de briefing abaixo. Revise como descrito em "Revisão". Antes de seguir:

- confira em qual modelo o subagente rodou e me diga; se não for o Haiku, pare, porque a configuração de delegação não pegou;
- me mostre o resultado e espere o meu ok.

### Fase 3: ondas (até três construtores por vez)

Delegue em lotes, com `delegate_task(tasks=[...])`:

1. Rami, Agenda, Tarefas
2. Notas, Finanças, Hábitos
3. Estudos (com a sessão), ZZZ, diálogos

Depois de cada onda: revise as três, junte no ramo `redesign-kobo98`, faça um commit por rota, pare e me mostre.

A inicialização fica por último e é sua, sem delegar, porque mexe na partida do app.

### Modelo de briefing para cada construtor

O subagente começa do zero: não sabe nada desta conversa nem do plano. Ele não pode me fazer perguntas. Então cada tarefa leva tudo o que ele precisa, no `context`:

- **Objetivo:** uma frase. Exemplo: "Aplicar o visual KŌBŌ 98 na rota Agenda, no PC e no celular."
- **Leia antes:** `docs/redesign/REDESIGN.md` e as telas de referência da rota, pelo caminho do arquivo (exemplo: `docs/redesign/telas/PcAgenda.html` e `docs/redesign/telas/MAgenda.html`).
- **Pode alterar:** a lista exata de arquivos da rota.
- **Não pode alterar:** os arquivos compartilhados da Fase 1, dados, API, Worker e qualquer arquivo de outra rota. Se precisar de mudança num arquivo compartilhado, não faça: descreva o que falta na resposta.
- **Regras:** copie as oito regras de "Regras que valem para todo mundo".
- **Pronto quando:** a rota bate com a referência nos dois tamanhos, as animações da prancha `Movimento.html` usadas na tela estão aplicadas, o projeto compila e os testes passam.
- **Responda com:** os arquivos alterados, o que ficou diferente da referência e por quê, e as dúvidas que surgiram.

### Revisão (você, em cada rota)

1. Leia o diff inteiro do construtor. Recuse qualquer alteração fora da lista de arquivos permitidos.
2. Compare com a tela de referência, no PC e no celular.
3. Rode os comandos de verificação do projeto (veja o `package.json` e o `CLAUDE.md`).
4. Ajuste pequeno, você mesmo corrige. Problema maior, devolva ao mesmo construtor com a lista do que corrigir.
5. Só junte no ramo o que passou nos três primeiros passos.

### Pontos de parada

Pare e espere o meu ok: depois do plano, depois da base, depois do piloto e depois de cada onda. Em cada parada, diga o que foi feito, o que ficou diferente da referência e o que você teve de corrigir no trabalho dos construtores.

---

## 3. Como saber se funcionou

- **O Haiku foi mesmo usado?** `hermes insights --days 1` mostra os modelos e os tokens do período. Há relatos de versões do Hermes em que o modelo de delegação era ignorado e os subagentes rodavam no modelo da sessão, por isso o piloto confere isso antes das ondas.
- **Os construtores ficaram no seu quadrado?** Na revisão, o maestro lista os arquivos que cada um alterou.
- **Valeu a pena?** Compare o piloto (um construtor) com a primeira onda (três): tempo, quantas correções o maestro precisou fazer e quanto do limite de uso foi embora.

Se o fluxo não se comportar, o mesmo pedido serve para um agente só: tire as seções de "Fase 2" até "Revisão" e peça para ele seguir uma rota por vez, parando para você ver cada uma.

## 4. Se quiser escolher o modelo por tarefa

O jeito acima põe todos os subagentes no mesmo modelo. O plugin oficial `advanced-delegation` (Hermes 0.22.5 ou mais novo) deixa o maestro escolher uma rota de modelo por tarefa, por exemplo `construtor` no Haiku e `revisor` no Opus:

```
hermes plugins install advanced-delegation
hermes delegation config
```

O segundo comando abre um editor para criar as rotas com os mesmos seletores do `hermes model`. Só vale a pena depois de o fluxo simples funcionar.

## Fontes

- [Subagent Delegation](https://hermesagent.com/docs/user-guide/features/delegation)
- [Advanced Delegation](https://hermesagent.com/marketplace/advanced-delegation)
- [Configuration options](https://www.mintlify.com/NousResearch/hermes-agent/reference/configuration-options)
