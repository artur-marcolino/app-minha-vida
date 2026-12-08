# Histórico, decisões e armadilhas

## Linha do tempo

| Data | Versão (`sw.js`) | O que entrou |
|---|---|---|
| 2026-12-05 | — | **v1 como artifact do Claude:** Hoje, Agenda (Google Agenda pelo conector do Claude), Tarefas, Notas, Finanças (lançamentos, contas fixas, importação OFX/CSV) e Hábitos. Banco pela Pluggy via servidor MCP local (`extras/pluggy-mcp`). |
| 2026-12-05 | — | **Redesenho "Estandarte":** identidade azul-marinho, dourado e carmesim, estrelas de quatro pontas, barra lateral de vidro, Ctrl K, folhas e gestos no celular. Mascote própria "Estela". |
| 2026-12-05 | mv-v1 → | **PWA independente na Cloudflare:** Worker + D1, login Google com dono único, ponte `api.js` e build a partir do artifact. Tela de consentimento do Google publicada (em produção, não verificada). |
| 2026-12-06 | — | **Open Finance v2:** sincronização no servidor (cron de 4 h, aviso da Pluggy, botão), versões (`rev`) nos docs com merge de 3 vias, categorias novas (Restaurantes, Compras) e aprendizado com as correções do usuário. |
| 2026-12-06 | — | **Investimentos v3:** detalhe com IR/IOF e valor líquido, previsão pelo CDI ou pelo Focus, olho para ocultar valores. |
| 2026-12-06 | — | **Grupos de notas.** Finanças e Hoje em grade regular no computador. |
| 2026-12-06 | mv-v9 | **Hub de hábitos:** força (Loop), sequência, constância, evolução, mapa do ano, detalhe e formulário próprio. |
| 2026-12-06 | mv-v10 | **113 ícones próprios para hábitos** (sem emoji), escolha automática pelo nome. |
| 2026-12-06 | mv-v11 | **Estudos:** baralhos, cards (básico, ida e volta, digitar, omissão), FSRS-5, fila com limites, importação fácil. |
| 2026-12-06 | mv-v12 | **Cards "Digitar" tolerantes:** acento, alternativas, erro de digitação, tolerância por baralho. |
| 2026-12-06 | mv-v13 | **Histórico de cada resposta** (`hist`), **ajuste do FSRS ao histórico**, **escrever a resposta** em qualquer card, **aba Estatísticas**. |
| 2026-12-06 | — | **Código no GitHub** (este repositório) com a documentação de handover. |
| 2026-12-07 | mv-v16 | **ZZZ sincronizado de verdade:** banners, eventos com Policromos, temporadas de Shiyu/Deadly Assault, Bangboos, garantia do 50/50, Inter-Knot Membership, diárias e motores do histórico passam a vir da conta; campos sincronizados ficam travados no app; cron próprio do ZZZ (minuto 47) e leitura leve da bateria (`/api/zzz/note`). Times salvos no jogo e inventário seguem manuais (a HoYoLAB não expõe; o inventário exigiria o cookie `cookie_token_v2`). |
| 2026-12-08 | mv-v17 | **Histórico de sinais completo e automático:** cursor por canal para buscar o trecho antigo que ficava para trás (faltavam 50 puxadas) e leitura automática ao abrir o hub a cada 15 min. |
| 2026-12-08 | mv-v18 | **Correções P0 da revisão técnica** (`docs/REVISAO_TECNICA.md`): merge não corrompe mais vetores (`sk`, pesos do FSRS, botões do revlog); aviso e cópia local quando o servidor recusa um save ou o aparelho fica sem espaço; edições no debounce vão antes de ler a conta; limpeza de ids/cores contra injeção; `id_token` conferido (`aud`, `iss`, `exp`, e-mail verificado) e `OWNER_EMAIL` opcional; mutações só da própria origem e sair por POST; cookie renovado junto com a sessão; limite em bytes; travas com dono e timeout nas chamadas externas; conta fixa apagada leva os lançamentos dela; transferências pareadas 1 para 1; parcela não cortada; 13 faturas por cartão. Primeiros testes automáticos (`npm test`). |
| 2026-12-08 | mv-v19 | **Fase P1 da revisão técnica:** dados do aparelho no IndexedDB (`MVStore`, com migração do localStorage); `GET /api/docs` só manda os módulos que mudaram (`x-have`); tokens do Google cifrados no D1 com `TOKEN_ENC_KEY` (opcional); "Sair de todos os aparelhos"; CSP e HSTS; imagens e ícones em cache próprio do service worker; buscas atualizam só a lista; índice por id no ZZZ; relógio do ZZZ parado em segundo plano; catálogo do ZZZ no Hoje só quando o navegador está livre; Google 401 tenta renovar 1 vez; CI no GitHub Actions. |
| 2026-12-08 | mv-v20 | **Restante dos bugs e da seção 4 da revisão técnica:** valores de extrato com milhar só de ponto e negativo contábil (`(30,00)`, `30,00-`) e CSV com aspas escapadas; marcar tarefa, conta ou hábito não atropela mais o que você está fazendo (`softRender`); planejador de farm conta as Caças Notórias já feitas na semana; o ajuste do FSRS mede o ganho em revisões que ficaram fora do treino; a aba Estudos não decodifica o histórico inteiro a cada render; Hábitos guarda os cálculos pesados por hábito; merge compara sem serializar a árvore; envio `keepalive` respeita os 64 KiB somados; servidor: lixeira do banco relida antes de gravar, taxas incompletas valem só 1 h, chamadas à Pluggy em paralelo (uma chave só), importação de sinais por authkey com orçamento de 45 chamadas e salto sobre o trecho já salvo, aviso da Pluggy limitado a 64 KB e logs de invocação desligados (a URL do aviso leva o segredo). |

A v1 em artifact ainda existe no claude.ai da conta do dono, mas não é mais atualizada. A versão oficial é esta, o PWA.

## Decisões e porquês

**App e arquitetura**
- **Um arquivo só (`src/app.html`), sem framework nem dependências.**
  - Por quê: o app nasceu como artifact do Claude, que é uma página única.
  - Ganho: zero build pesado, abre instantâneo, roda offline com um service worker simples.
  - Custo: arquivo grande (~350 KB, ~3.400 linhas). Use as seções `/* ---------- … ---------- */` para navegar.
- **Imitar `window.claude` em vez de reescrever o app.**
  - Por quê: o mesmo código continua funcionando no artifact e no PWA.
  - As diferenças ficam concentradas nas trocas do `tools/build.mjs`.
- **Dono único:** é um app pessoal. A primeira conta que entra vira a dona e as outras são recusadas. Para várias pessoas, seria preciso separar os `docs` por usuário (hoje a chave é só o `mod`).

**Dados e sincronização**
- **Um documento JSON por módulo** em vez de uma linha por item.
  - Por quê: simplicidade. O app já pensava em "coleção por módulo".
  - Os conflitos entre aparelhos são resolvidos com `rev` + merge de 3 vias no cliente, que junta item a item.
  - Limite: 1,9 MB por doc.

**Banco e taxas**
- **Banco somente leitura:** o app nunca move dinheiro e só faz `GET` na Pluggy.
- **Sincronizar o banco no servidor** (não no aparelho).
  - Por quê: o celular não roda o servidor local, e o banco precisava atualizar sozinho.
  - O servidor primeiro pergunta à Pluggy se algo mudou (`lastUpdatedAt`/`status`), para gastar o mínimo de CPU no plano grátis.
- **Webhooks cadastrados à mão:** a API da Pluggy devolveu 403 ("configure no Dashboard") para gerenciar webhooks desta Application.
- **Taxas:** o Banco Central bloqueia a Cloudflare (403). Por isso o servidor usa a BrasilAPI e o navegador completa o Focus direto do BC, que tem CORS liberado.

**Estudos**
- **FSRS-5 em vez de SM-2:** é o algoritmo atual do Anki, que se adapta à dificuldade de cada card. Os passos de aprendizado e o dia virando às 4h seguem o Anki, para ficar familiar.
- **Escrever a resposta sem veredito:** a pedido do usuário, a nota continua sendo escolhida nos botões. Só os cards do tipo "Digitar" têm correção automática.
- **Histórico compacto** (6 caracteres base 36 + nota por resposta): cabe muito mais no limite de 1,9 MB. As entradas são strings, e por isso o merge entre aparelhos soma as respostas.
- **O ajuste do FSRS só é adotado se melhorar o erro de previsão**, e só com 300 ou mais revisões completas. Abaixo disso, ajustar 19 pesos é mais ruído do que sinal.

**Identidade visual**
- **Sem emoji, ícones próprios:** decisão do usuário. Os ícones seguem o traço dos ícones da interface.
- **Sem arte de personagens de terceiros no código** (direitos autorais): a mascote padrão é original. O usuário pode pôr a própria imagem, que fica no doc `prefs` da conta dele e não no repositório.

## Armadilhas conhecidas

- **Acentos no Windows:** o PowerShell 5.1 (`Get-Content`/`Set-Content`) lê os arquivos como ANSI e grava com BOM, o que estraga os acentos. Edite com o editor ou com node. O build recusa `U+FFFD`.
- **`public/index.html` é gerado:** editar ali não adianta, o próximo build sobrescreve.
- **Trocas do build:** mexer num trecho que o `tools/build.mjs` troca quebra o build, de propósito. Ajuste a troca.
- **`MODS` nos dois lados:** um módulo novo que só está no app faz o servidor responder 400.
- **Versão do service worker:** sem subir o `V`, os aparelhos ficam com o app antigo.
- **`wrangler dev` antigo** ocupando a porta 8787 com variáveis velhas: feche-o antes de testar.
- **Edge de teste:** sempre com `--disable-extensions --disable-sync` e perfil descartável, apagado no fim. Sem isso, o Edge entra na conta do dono e sincroniza as extensões dele.
- **CPU no plano grátis:** a sincronização com dados novos gasta ~17 ms, acima do limite de 10 ms. Até agora a Cloudflare tem aceitado.

## Notas para quem usa o Claude Code neste projeto

- No Bash do Claude Code no Windows, o *heredoc* engole contrabarras (`\\` vira `\`). Para código com contrabarra, use as ferramentas Write/Edit.
- O modo automático do Claude Code bloqueou `wrangler dev --remote`, que cria um worker de teste na conta Cloudflare. Não insista sem pedir ao dono.
- Cliques finais de "Confirmar" no Google Cloud (publicar a tela de consentimento, por exemplo) ficam com o dono.
- Segredos nunca são impressos nem colados no chat: leia os arquivos de `secrets/` só por programa e envie à Cloudflare por `wrangler secret put`, que lê da entrada padrão.

## Limitações e ideias em aberto

- **Importação `.apkg` do Anki:** não suportada (só `.txt` exportado e CSV).
- **Ajuste do FSRS:** precisa de 300 revisões completas a partir de 2026-12-06. Vale avisar o dono quando o botão liberar.
- **Testes:** `npm test` roda os testes de unidade (`tools/test/`, com `node:test`, sem dependências) e entra no `npm run deploy` e no GitHub Actions (`.github/workflows/verificar.yml`). Os roteiros com navegador ficam em `tools/dev/`.
- **App do Google não verificado:** a tela de aviso aparece no login. Verificar exige a revisão do Google por causa do escopo da agenda.
- **Regras pessoais no código:** `pIncome` (salário e bônus da XP) é específico do dono. Se o app for usado por outra pessoa, isso deve virar configuração.
- **Conflito no mesmo campo:** se o mesmo campo do mesmo item for editado em dois aparelhos offline, vale o do aparelho que sincronizar por último.
- **Tamanho dos docs:** `cards` e `hist` são os que mais crescem. Se um dia passarem de ~1,5 MB, será preciso dividir (por baralho, por exemplo).
