# Briefing do construtor (app Android nativo)

Você constrói **uma fatia** do app Android do Minha Vida em Kotlin e Jetpack Compose, na sua worktree e no seu ramo. O app web atual é a especificação: mesmas funções, mesmos dados, mesma identidade. Tudo em português do Brasil: interface, comentários e commit.

## Leia, nesta ordem (e só isto, para poupar contexto)

1. Este arquivo.
2. `android/app/src/main/kotlin/app/minhavida/ui/telas/Tarefas.kt`: o modelo a seguir.
3. `ui/kobo/Pecas.kt`, `Folhas.kt`, `Tema.kt` (peças prontas), `ui/Casca.kt` (`Tela`, `BarraTela`, `Navegador`), `ui/Dados.kt`, `dados/Mv.kt`, `nucleo/Json.kt`, `nucleo/Datas.kt`.
4. As fotos do app atual em `~/Android/referencias/390-<rota>.jpg` (use vision_analyze).
5. A parte dos seus módulos em `docs/DADOS.md` e os arquivos JavaScript da sua fatia. Para achar quem chama o quê, use o codegraph com `projectPath` = `/home/artur/Documentos/app-minha-vida-nativo` e nomes de símbolos; `data-act="..."` se acha com busca de texto em `eventos.js` e `acoes.js`.

## Regras

- **Só os seus arquivos.** `ui/telas/<Sua>.kt` (e novos `ui/telas/<Sua>*.kt`), `nucleo/<Sua>*.kt` e testes. Não mude peças, casca, Mv nem as telas dos outros: outros construtores estão trabalhando ao mesmo tempo. Falta algo numa peça? Faça a sua versão privada no seu arquivo e anote no relatório.
- **Nada de WebView**, nenhuma dependência nova, nenhuma permissão nova, nenhum emoji, nenhum verde. Rosa só para a Rami. Ícones só de `Icone`.
- **Regra de negócio vai no `nucleo`**, em função pura, com teste. Quando existe a função em JavaScript, prove paridade: crie `tools/paridade-<fatia>.mjs` no estilo de `tools/paridade.mjs`, grave em `android/nucleo/src/test/resources/paridade/<nome>.json` e compare com `casos("<nome>")`.
- **Dados:** leia com `itens("mod")` e `doc("mod")`; grave só com `mv.criar/editar/apagar/mudarItens/mudarDoc`, sempre transformando o item recebido na lambda (nunca regravando a cópia que a tela tinha). Item é `JsonObject`: use `.com(...)` e preserve campos que não conhece. Nomes e tipos de campo iguais aos do app web, porque os dois usam a mesma conta. Não invente campo novo.
- **"Hoje"** vem de `hojeAgora()`; nada de `LocalDate.now()` guardado em `remember`.
- **Rede:** `mv.http.api(...)` dentro de coroutine; trate `SemRede` e `ErroServidor` (a mensagem já vem pronta). Nenhum trabalho pesado na thread da tela.
- **Desfazer** em vez de confirmação para o que tem volta; `Confirmar` só para o que não tem.
- **Estado que sobrevive:** `rememberSaveable` para texto digitado, aba, filtro e folha aberta. Texto longo (nota, card) grava enquanto digita ou pergunta antes de descartar (`Folha(mudou = ...)`).
- **Voltar do Android:** tela de dentro usa `nav.ir(Area.X, "tipo:id")` e recebe em `arg`.

## O que o dono já decidiu (vale em toda tela)

- Sem contadores nem resumos ("4 pendentes") e sem notas explicativas fixas.
- Cada linha mostra só o que é e quando ou quanto. O resto aparece ao tocar.
- Linhas compactas (48 dp), grupos com rótulo pequeno, uma lista por urgência em vez de abas de filtro.
- Data curta à direita ("sáb, 19", "ontem"). O que já foi feito ou pago fica recolhido no fim.
- Toda função alcançável por um controle visível; gesto é só atalho.

## Conferir

```
ferramentas/bancada.sh compilar
ferramentas/bancada.sh usar bash meu-teste.sh     # seu roteiro com python3 ferramentas/emu.py ...
```

- A bancada é compartilhada: outro construtor pode estar usando e o comando espera. Use `timeout` de 600 no terminal. Escreva bastante código antes de compilar e junte vários passos num roteiro só. Não rode gradle nem emulador por fora dela.
- O servidor de teste tem dados de demonstração, Google Agenda simulado e nada de verdade. Precisa de mais dados? Grave pela própria API com a sessão de `/auth/dev`, dentro do roteiro.
- Prove com o dado **gravado no servidor**, não só com o que a tela mostra: criar, editar, apagar, desfazer, abrir sem rede (`POST /teste/cair?ms=8000`) e reabrir o app.
- Olhe as fotos (`emu.py foto`, depois vision_analyze) e compare com a referência: nada cortado, sobreposto ou colado na borda. `emu.py erros` tem de dizer "sem erros".
- Pare quando: compila, testes do núcleo passam, o roteiro prova cada função e o visual está limpo. Três tentativas na mesma falha sem avanço: mude de caminho e registre.

## Entregar

`git add` só dos seus arquivos e um commit no seu ramo, autor `Artur Marcolino <arturlobocosta@gmail.com>`, com a linha final `Co-authored-by: Rami <372470536+rami-dan10@users.noreply.github.com>`. Não faça push, não publique, não mexa em `~/Documentos/app-minha-vida*` nem nos serviços do computador.

Relatório curto: hash do commit; funções entregues e como cada uma foi provada; o que existe no app web e ficou de fora, com o motivo; defeitos que achou no original; o que precisa mudar nas peças comuns.
