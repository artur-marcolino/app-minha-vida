# Redesign do Minha Vida no KŌBŌ 98

Canvas com todas as telas: https://claude.ai/artifact/9YAfzG86tcSRHRuPfsgB2w
Páginas do canvas: PC, Celular, Movimento e diálogos. No modo Play, os ícones e as abas levam de uma tela a outra.

## O que tem neste pacote

- `PROMPT-HERMES.md`: como preparar o Hermes e o pedido pronto para colar, com o fluxo multi-agente (um agente planeja e revisa, subagentes constroem uma rota cada).
- `REDESIGN.md`: este arquivo. Leia primeiro.
- `DESIGN.md`: tokens e regras do sistema, com os tempos de movimento usados no redesign.
- `k98.css`: a folha de estilo usada nas telas. Tem os componentes e todas as animações. Serve de base para o `src/client/styles/app.css`.
- `telas/`: as 30 telas como páginas HTML soltas, que abrem direto no navegador (`telas/index.html` lista todas). São a referência visual: a marcação e as classes de cada tela estão ali. Os nomes dos arquivos são os da tabela abaixo.
- `icones.json`: os 27 ícones em pixel (grade de 16 × 16), cada um como lista de caminhos SVG. Use com `fill-rule="evenodd"` e `shape-rendering="crispEdges"`.
- `rami/`: o bichinho da Rami em SVG (seis expressões e a folha com todas), o favicon e os ícones do app.
- `rami_100.txt`: o retrato em texto (100 colunas × 44 linhas). O que vem aqui é o bichinho guardando o lugar; o dono do app troca pelo arquivo dele, com o mesmo nome e tamanho.

Nas telas, os dados são de exemplo. Os dados de verdade continuam vindo de onde o app já busca.

## Telas

| Rota | Prancha do PC | Prancha do celular |
| --- | --- | --- |
| entrada (login), com o retrato em texto | PcBoot | MBoot |
| #hoje | Main | MHoje |
| conversa com a Rami | PcRami | MRami |
| modelo, esforço e permissão | PcRamiModelo | MRamiModelo |
| uso dos planos e ajustes da conversa | PcPlanos | MPlanos |
| lista de conversas | coluna direita de PcRami e PcPlanos | MConversas |
| #agenda | PcAgenda | MAgenda |
| #tarefas | PcTarefas | MTarefas |
| #notas | PcNotas | MNotas (a nota abre em folha) |
| #financas | PcFinancas (abas Mês e Investimentos) | MFinancas |
| #habitos | PcHabitos | MHabitos |
| #estudos | PcEstudos (abas Visão geral, Cards, Estatísticas) | MEstudos |
| sessão de estudo | PcSessao | MSessao |
| #zzz | PcZzz (abas Início, Agentes, Motores, Equipes, Sinais, Relatório) | MZzz |
| diálogos, formulários e estados | Dialogos | MFolhas |
| animações e tempos | Movimento | Movimento |

## Tela Hoje

A tela Hoje é uma peça só: uma janela escura, sem divisórias internas e, no PC, sem a doca da Rami ao lado.

- **Esquerda (PC) ou embaixo (celular):** a data, a saudação, a fala da Rami com o resumo do dia, o próximo compromisso, a próxima tarefa e a linha `C:\HUB>` para falar com ela.
- **Direita (PC) ou no topo (celular):** o retrato da Rami em texto (100 colunas × 44 linhas, `rami_100.txt`), em rosa, direto sobre o fundo da janela, sem moldura. Tocar no retrato abre a conversa.
- Nada de atalhos ou resumos das outras áreas; para isso existem os ícones (PC) e as abas (celular).

Ao abrir a tela, o retrato desce de cima para baixo em 500 ms (`k-scan`, 22 degraus). Texto e retrato não têm linhas nem pontilhados ligando um ao outro.

### O retrato em texto

- O conteúdo vem de um arquivo de texto do dono do app (`rami_100.txt`, 100 colunas × 44 linhas). O que está nas pranchas é só o bichinho guardando o lugar. No app, leia o arquivo e ponha o texto dentro do `<pre>`; não embuta o desenho no código.
- Use o componente `.asc` da folha de estilo: o texto é sempre 10px/12px (cada letra ocupa 6 × 12 px, medidas inteiras) e o tamanho final vem de `--s`, por `transform: scale`. Não diminua o `font-size` para caber: em telas pequenas o navegador arredonda letras muito miúdas e o desenho sai cortado.
- Escalas usadas: 1,05 no Hoje do PC, 0,52 no Hoje do celular, 0,9 na abertura do PC e 0,57 na abertura do celular.

No PC, a casca usa `.pctop.solo` (duas colunas, sem a doca). As outras telas continuam com a doca.

## Conversa da Rami

É a rota `#hermes` do app. Tudo o que a conversa tem hoje continua existindo, com uma exceção: **"Trabalhos grandes" sai** (o item do diálogo Modelo que configurava quem planeja, constrói e revisa). Tire o item e a tela dele.

- **Barra de escrita:** anexar, o botão do modelo com o esforço (`OPUS 5.5 · MUITO ALTO`), o botão da permissão (cadeado + `INTELIGENTE`), o atalho `40% DO PLANO` e o microfone. No celular, a permissão vira só o cadeado e o uso do plano vai para o cabeçalho.
- **MODELO.CFG:** abre pelo botão do modelo ou pelo da permissão. No PC é uma janela sobre a direita da tela; no celular, uma folha. Tem três blocos e um atalho:
  - *Quem responde:* Claude (Fable 5.2, Opus 5.5, Sonnet 5.5) e GPT (GPT-6.3 Astra, GPT-6.2 Sol), mais "Mais modelos" (Padrão do computador, Haiku 5.5, GPT-6.1 Terra, GPT-6 Luna).
  - *Esforço:* Padrão, Baixo, Médio, Alto, Muito alto, Máximo.
  - *Permissão:* Inteligente (padrão), Perguntar e YOLO (só a próxima resposta), com a descrição da opção marcada embaixo.
  - *Uso dos planos:* a linha com a barrinha e a porcentagem leva à tela de planos.
- **PLANOS.DAT:** uma faixa por plano (Claude pelo Hermes, ChatGPT, Gemini pelo Antigravity, Claude no Antigravity), cada uma com a janela de 5 horas e a semana: barra, porcentagem e quando renova. A partir de 90% a barra fica âmbar e aparece a etiqueta "quase no limite". Em cima, o resumo ("Folga até o fim do dia."); embaixo, a dica da Rami, o estado da conexão e o botão Atualizar.
- **RAMI.CFG (ajustes da conversa):** modelo e permissão, ler respostas em voz alta, avisos no celular e conexão.
- **Conversas:** Nova conversa, busca pelo título, Chat local (no computador), grupos por data, a etiqueta "em andamento" piscando na conversa que está rodando e o menu de cada conversa (Renomear, Arquivos da conversa, Apagar conversa).
- **Dentro da conversa:** depois de cada resposta, a linha `[TRABALHOU 12 S · 2 ETAPAS]` com etapas, ouvir, copiar e refazer. Quando a Rami precisa de aprovação, aparece a janela âmbar `APROVAR.DLG` com Permitir e Negar, e a linha `[AGUARDANDO APROVAÇÃO]`.

A janela `APROVAR.DLG` é uma proposta: o desenho não partiu da tela de aprovação que o app tem hoje. Mantenha o comportamento atual e use só o visual.

Não há tela nova para a Constelação nem para a Linha do dia.

## Inicialização

Ordem na tela, de cima para baixo: o retrato da Rami em texto, a barra "Carregando RAMI.SYS", e só então o logotipo, as linhas de `[ OK ]` e a janela de entrada.

1. Só na partida a frio: quando o app abre do zero e ainda precisa buscar os dados. Ao trocar de tela ou voltar para o app já aberto, nada disso aparece.
2. O retrato é o indicador de carregamento: cada linha revelada corresponde a uma fração do que já carregou. A barra anda junto.
3. Quando o retrato fecha, as linhas de `[ OK ]` surgem embaixo, rápidas (cerca de 5 ms por letra), como relatório do que foi carregado. Em seguida a Rami diz "Tudo pronto." e a janela de entrada aparece.
4. Nunca atrasa o app. Se o carregamento terminar antes do desenho, o resto do retrato e os textos aparecem de uma vez e a tela segue.
5. Esc (PC) ou toque (celular) pula a abertura.
6. Com `prefers-reduced-motion`, tudo aparece inteiro, sem construção.

Na folha de estilo, o efeito é `k-scan` (`clip-path` de cima para baixo, em 44 degraus). Na implementação, troque a duração fixa (1,8 s no protótipo) pelo progresso real do carregamento.

## Estrutura

**PC:** coluna de ícones à esquerda (`.icons`, `.dico`), área principal com as janelas (`.main`), doca fixa da Rami à direita (`.dock`) e barra de tarefas embaixo (`.task`) com menu, janela atual, letreiro de sincronização, Buscar (Ctrl K), Novo e relógio.

**Celular:** barra de título (`.mbar`), conteúdo rolável (`.mmain`), faixa da Rami (`.mrami`), cinco abas (`.mtabs`: Hoje, Agenda, Tarefas, Finanças, Mais) e o botão + (`.fab`). Mais, Novo, Busca e a nota aberta são folhas (`.sheet`) com véu pontilhado (`.scrim`).

## Componentes no k98.css

Janela `.win` + `.bar` (variações `.rami`, `.err`, `.off`) + `.bd` + `.status`; botões `.btn` (`.pri`, `.rm`, `.lg`, `.sq`); campo `.fld`; filtro `.chip`; etiqueta `.tag`; linha `.row`; caixa `.chk`; seção `.sec`; barra `.pbar` + `.fill`; colunas `.vb`; mapa `.heat`; tabela `.tbl`; abas `.tabset`; terminal `.screen` com `.ra` (Rami), `.wa` (aviso), `.sy` (sistema), `.type` (digitação) e `.cur` (cursor); calendário `.cal` + `.cd`; aviso `.toast`; carregando `.load`.

## Na hora de implementar

1. Troque "Estela" por "Rami" em toda a interface: títulos das abas, "Fale com a Estela", o aviso de instalar e "Mascote e ajustes" (vira "Rami e ajustes").
2. O visual mora em `src/client/styles/app.css`. A CSP do app já libera o Google Fonts e estilo em atributo; continue sem `<style>` nem `<script>` embutidos.
3. As cores por rota (royal, azure, crimson…) saem. O sistema usa azul para ação, ciano para o usuário e rosa só para a Rami.
4. O olho de Finanças troca os valores por barras pontilhadas (`.money` dentro de um contêiner com o estado ligado).
5. Na aba ZZZ, os retratos dos agentes continuam sendo os do próprio app; nas pranchas eles aparecem como blocos com as iniciais, que é o reserva do app.
6. Respeite `prefers-reduced-motion`: o `k98.css` já desliga tudo nesse caso.
7. Os dados das pranchas são de exemplo.
8. Ao publicar, suba a versão em `public/sw.js`.
