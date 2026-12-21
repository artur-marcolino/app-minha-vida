---
version: alpha
name: KŌBŌ 98
description: Sistema visual do hub pessoal. PC japonês dos anos 90 com uma camada de terminal, paleta "grade de laser" e a assistente Rami.
colors:
  primary: "#2B2DFF"
  primary-pressed: "#1E20C8"
  on-primary: "#FFFFFF"
  secondary: "#00F5FF"
  on-secondary: "#0B0B0F"
  tertiary: "#FF2E88"
  on-tertiary: "#0B0B0F"
  neutral: "#0B0B0F"
  background: "#0B0B0F"
  dither: "#17132E"
  surface: "#E7E7FF"
  on-surface: "#000000"
  on-surface-muted: "#5A5A80"
  field: "#FFFFFF"
  bevel-light: "#FFFFFF"
  bevel-dark: "#5A5A80"
  shadow: "#000000"
  screen: "#07070B"
  on-screen: "#00F5FF"
  rami: "#FF2E88"
  error: "#FFD84A"
  on-error: "#0B0B0F"
typography:
  display:
    fontFamily: DotGothic16
    fontSize: 112px
    fontWeight: 400
    lineHeight: 1
  headline-lg:
    fontFamily: DotGothic16
    fontSize: 40px
    fontWeight: 400
    lineHeight: 1.2
  headline-md:
    fontFamily: DotGothic16
    fontSize: 24px
    fontWeight: 400
    lineHeight: 1.3
  title-bar:
    fontFamily: DotGothic16
    fontSize: 15px
    fontWeight: 400
    lineHeight: 1.2
  label-caps:
    fontFamily: DotGothic16
    fontSize: 15px
    fontWeight: 400
    lineHeight: 1.2
    letterSpacing: 0.12em
  label-md:
    fontFamily: DotGothic16
    fontSize: 13px
    fontWeight: 400
    lineHeight: 1.3
  body-lg:
    fontFamily: IBM Plex Mono
    fontSize: 16px
    fontWeight: 500
    lineHeight: 1.55
  body-md:
    fontFamily: IBM Plex Mono
    fontSize: 15px
    fontWeight: 400
    lineHeight: 1.65
  body-sm:
    fontFamily: IBM Plex Mono
    fontSize: 13px
    fontWeight: 400
    lineHeight: 1.6
  caption:
    fontFamily: IBM Plex Mono
    fontSize: 12px
    fontWeight: 400
    lineHeight: 1.5
  terminal-lg:
    fontFamily: VT323
    fontSize: 26px
    fontWeight: 400
    lineHeight: 1.2
  terminal-md:
    fontFamily: VT323
    fontSize: 22px
    fontWeight: 400
    lineHeight: 1.25
  terminal-sm:
    fontFamily: VT323
    fontSize: 18px
    fontWeight: 400
    lineHeight: 1.25
  ascii:
    fontFamily: IBM Plex Mono
    fontSize: 12px
    fontWeight: 400
    lineHeight: 1.2
rounded:
  none: 0px
spacing:
  unit: 4px
  xs: 4px
  sm: 8px
  md: 12px
  lg: 16px
  xl: 24px
  xxl: 32px
  gutter: 24px
  window-padding: 24px
  page-margin: 64px
  bevel: 2px
  shadow-offset: 5px
  dither-cell: 4px
  touch-target: 44px
motion:
  state-change:
    duration: 80ms
    delay: 0ms
    timingFunction: steps(2)
  surface-enter:
    duration: 120ms
    delay: 0ms
    timingFunction: steps(3)
  surface-exit:
    duration: 80ms
    delay: 0ms
    timingFunction: steps(2)
  window-open:
    duration: 280ms
    delay: 0ms
    timingFunction: steps(4)
  sheet-enter:
    duration: 160ms
    delay: 0ms
    timingFunction: steps(4)
  row-enter:
    duration: 200ms
    delay: 40ms
    timingFunction: steps(3)
  bar-fill:
    duration: 800ms
    delay: 200ms
    timingFunction: steps(12)
  chart-grow:
    duration: 500ms
    delay: 300ms
    timingFunction: steps(6)
  count-up:
    duration: 900ms
    delay: 200ms
    timingFunction: steps(12)
  card-flip:
    duration: 240ms
    delay: 0ms
    timingFunction: steps(4)
  cursor-blink:
    duration: 1000ms
    delay: 0ms
    timingFunction: steps(1)
  rami-idle:
    duration: 1600ms
    delay: 0ms
    timingFunction: steps(2)
  rami-thinking:
    duration: 400ms
    delay: 0ms
    timingFunction: steps(1)
components:
  window:
    backgroundColor: "{colors.surface}"
    textColor: "{colors.on-surface}"
    typography: "{typography.body-md}"
    rounded: "{rounded.none}"
    padding: 24px
  window-titlebar:
    backgroundColor: "{colors.primary}"
    textColor: "{colors.on-primary}"
    typography: "{typography.title-bar}"
    padding: 6px
  window-titlebar-inactive:
    backgroundColor: "{colors.bevel-dark}"
    textColor: "{colors.surface}"
    typography: "{typography.title-bar}"
    padding: 6px
  window-titlebar-rami:
    backgroundColor: "{colors.rami}"
    textColor: "{colors.on-tertiary}"
    typography: "{typography.title-bar}"
    padding: 6px
  window-titlebar-error:
    backgroundColor: "{colors.error}"
    textColor: "{colors.on-error}"
    typography: "{typography.title-bar}"
    padding: 6px
  button:
    backgroundColor: "{colors.surface}"
    textColor: "{colors.on-surface}"
    typography: "{typography.label-md}"
    rounded: "{rounded.none}"
    padding: 10px
    height: 36px
  button-primary:
    backgroundColor: "{colors.primary}"
    textColor: "{colors.on-primary}"
    typography: "{typography.label-md}"
    rounded: "{rounded.none}"
    padding: 10px
    height: 36px
  button-primary-active:
    backgroundColor: "{colors.primary-pressed}"
    textColor: "{colors.on-primary}"
  input:
    backgroundColor: "{colors.field}"
    textColor: "{colors.on-surface}"
    typography: "{typography.body-md}"
    rounded: "{rounded.none}"
    padding: 8px
    height: 36px
  list-item:
    backgroundColor: "{colors.surface}"
    textColor: "{colors.on-surface}"
    typography: "{typography.body-md}"
    padding: 8px
  list-item-selected:
    backgroundColor: "{colors.primary}"
    textColor: "{colors.on-primary}"
    typography: "{typography.body-md}"
    padding: 8px
  status-bar:
    backgroundColor: "{colors.surface}"
    textColor: "{colors.on-surface}"
    typography: "{typography.label-md}"
    padding: 8px
    height: 60px
  terminal:
    backgroundColor: "{colors.screen}"
    textColor: "{colors.on-screen}"
    typography: "{typography.terminal-md}"
    padding: 18px
  terminal-rami:
    backgroundColor: "{colors.screen}"
    textColor: "{colors.rami}"
    typography: "{typography.terminal-md}"
  terminal-error:
    backgroundColor: "{colors.screen}"
    textColor: "{colors.error}"
    typography: "{typography.terminal-md}"
  tooltip:
    backgroundColor: "{colors.screen}"
    textColor: "{colors.on-screen}"
    typography: "{typography.terminal-sm}"
    padding: 6px
  tag:
    backgroundColor: "{colors.background}"
    textColor: "{colors.secondary}"
    typography: "{typography.label-md}"
    padding: 4px
  desktop-icon:
    backgroundColor: "{colors.background}"
    textColor: "{colors.field}"
    typography: "{typography.label-md}"
    width: 44px
    height: 36px
  rami-avatar:
    backgroundColor: "{colors.background}"
    textColor: "{colors.rami}"
    size: 44px
  ascii-portrait:
    backgroundColor: "{colors.screen}"
    textColor: "{colors.rami}"
    typography: "{typography.ascii}"
  desktop:
    backgroundColor: "{colors.neutral}"
    textColor: "{colors.field}"
    padding: 64px
  desktop-dither:
    backgroundColor: "{colors.dither}"
    size: 4px
  window-meta:
    backgroundColor: "{colors.surface}"
    textColor: "{colors.on-surface-muted}"
    typography: "{typography.caption}"
  bevel-highlight:
    backgroundColor: "{colors.bevel-light}"
    size: 2px
  bevel-shade:
    backgroundColor: "{colors.bevel-dark}"
    size: 2px
  hard-shadow:
    backgroundColor: "{colors.shadow}"
    size: 5px
---

# KŌBŌ 98

## Overview

KŌBŌ 98 (工房, "oficina") é o sistema visual do hub pessoal: organização, IA, construções e anotações num só lugar. A referência é um PC japonês dos anos 90. Janelas com relevo, fonte bitmap, ícones em pixel e um fundo preto pontilhado.

O sistema tem duas camadas numa máquina só. **As janelas servem para navegar e ver**: são claras, lavanda, com barra de título azul elétrico. **O terminal serve para comandar e conversar com a Rami**: tela escura, letra de fósforo ciano, linhas de varredura. O brilho e as linhas de varredura aparecem só no terminal, para o resto continuar limpo e legível.

A sensação buscada é de uma oficina pessoal arrumada: densa, precisa, com alto contraste e um toque de nostalgia. Nada de gradientes suaves, vidro fosco ou cantos arredondados. É uma interface de uso pessoal, então pode ser densa e cheia de atalhos.

A Rami é a assistente do hub. Ela aparece como um bichinho quadrado em pixel art, rosa, com franjinha, asas retas de anjo na altura do pescoço e uma auréola ciano. Também tem uma versão ilustrada em estilo anime. A cor dela é sempre o rosa choque.

## Colors

A paleta "grade de laser" usa preto como base e quatro cores fortes, cada uma com um papel fixo.

- **Preto (#0B0B0F) · `background`:** fundo de toda tela. Ganha um pontilhado em xadrez de 4 px com o **Índigo de dither (#17132E)**.
- **Lavanda (#E7E7FF) · `surface`:** o corpo das janelas. O texto sobre ela é preto puro (#000000).
- **Azul elétrico (#2B2DFF) · `primary`:** barras de título, item selecionado e a ação principal de cada janela.
- **Ciano (#00F5FF) · `secondary`:** **você**. É o que o usuário digita no terminal, além do foco e dos links nas áreas escuras.
- **Rosa choque (#FF2E88) · `tertiary` / `rami`:** **a Rami**. Tudo o que ela diz ou faz sai em rosa, e nada mais usa essa cor.
- **Tela (#07070B) · `screen`:** fundo do terminal, com letra ciano (`on-screen`).
- **Relevo:** claro #FFFFFF em cima e à esquerda, escuro #5A5A80 embaixo e à direita, sombra dura #000000.
- **Âmbar (#FFD84A) · `error`:** avisos e erros, no terminal e na barra de título dos diálogos de erro, sempre com texto preto.
- **Cinza-lavanda (#5A5A80) · `on-surface-muted`:** texto secundário sobre a lavanda e barra de título de janela inativa.

No terminal, a cor diz quem falou: ciano é você, rosa é a Rami, âmbar é aviso. Essa regra não tem exceção.

## Typography

São três fontes, cada uma com um papel.

- **DotGothic16** (bitmap japonesa): marca, títulos, barras de título, rótulos e ícones. Tem um peso só (400) e aceita kanji (工房, 起動中).
- **VT323**: tudo o que acontece no terminal, como prompt, respostas da Rami, logs e barras de progresso em texto.
- **IBM Plex Mono**: textos longos, como notas, documentos e descrições. Use 400 para leitura e 500 para destaque.

Regras:

- Os nomes de janela vão em MAIÚSCULAS com extensão de arquivo: `CONCEITO.TXT`, `PALETA.PAL`, `RAMI.CHR`.
- Os rótulos de cabeçalho (`label-caps`) vão em maiúsculas com espaçamento de 0.12em.
- O título de tela (`display`) leva a sombra dura de 6 px na cor de acento: `text-shadow: 6px 6px 0 #FF2E88`.
- Não use negrito sintético na DotGothic16 nem na VT323.
- Carregue as três fontes do Google Fonts: `family=DotGothic16&family=VT323&family=IBM+Plex+Mono:wght@400;500`.

## Layout

A metáfora é uma área de trabalho. O fundo preto pontilhado ocupa a tela toda, e o conteúdo vive em janelas. Os atalhos principais ficam em ícones de área de trabalho: Organização, IA, Construções e Anotações. No rodapé, uma barra de status mostra a Rami e o que está pendente.

- A escala é de 4 px: 4, 8, 12, 16, 24 e 32.
- O espaço entre janelas é de 24 px e o recheio interno das janelas também é de 24 px.
- A margem da página é de 64 px no desktop e de 16 px no celular.
- Grids usam colunas iguais, como `repeat(3, minmax(0, 1fr))`, com 24 px de vão.
- Em telas estreitas, as janelas viram uma coluna só, em largura total, e mantêm a barra de título.
- Os alvos de toque e clique têm no mínimo 44 px.

## Elevation & Depth

A profundidade vem do **relevo** e da **sombra dura**, nunca de desfoque.

- **Janela elevada:** borda de 2 px com claro (#FFFFFF) em cima e à esquerda e escuro (#5A5A80) embaixo e à direita, mais `box-shadow: 5px 5px 0 #000000`.
- **Afundado** (campos de texto, área de lista, tela de terminal dentro de janela): o mesmo relevo invertido, com o escuro em cima e à esquerda e sem sombra.
- **Botão apertado:** relevo invertido, sem sombra e conteúdo deslocado 1 px para baixo e para a direita.
- **Terminal:** fundo #07070B com linhas de varredura `repeating-linear-gradient(0deg, rgba(255,255,255,0.045) 0 1px, transparent 1px 3px)` e brilho de fósforo no texto (`text-shadow: 0 0 6px rgba(0,245,255,0.55)` no ciano e `0 0 6px rgba(255,46,136,0.6)` no rosa).
- **Fundo da tela:** `background-image: conic-gradient(#17132E 25%, transparent 0 50%, #17132E 0 75%, transparent 0); background-size: 4px 4px;` sobre #0B0B0F.

## Shapes

Tudo é quadrado. O raio é 0 em janelas, botões, campos, tags e avatares.

- As bordas têm 2 px. No terminal, os divisores são tracejados de 2 px em ciano.
- Os ícones são pixel art desenhados pixel a pixel, com `shape-rendering: crispEdges` e `image-rendering: pixelated`. Os ícones da área de trabalho medem 44 × 36 px.
- O sprite da Rami é uma grade de 32 × 32. Mostre em 32, 64 ou 96 px, sempre em múltiplos inteiros.
- O emblema é uma flor de ameixeira (梅) em pixel art, dentro de uma moldura de ícone.
- Indicadores de status são quadrados de 10 px, não bolinhas.

## Motion & Micro-interaction

O movimento é seco e em degraus, como num PC antigo. Todas as transições usam `steps()`, nunca curvas suaves.

- **Mudança de estado** (hover, apertar, selecionar): 80 ms, em 2 degraus.
- **Janela abrindo** (`window-open`): 280 ms, em 4 degraus. Ela se desenrola a partir da barra de título. Janelas da mesma tela entram com 60 ms de intervalo.
- **Menu, busca e avisos** (`surface-enter`): 120 ms, em 3 degraus. **Fechando:** 80 ms.
- **Folha do celular** (`sheet-enter`): 160 ms, em 4 degraus, subindo da borda, com véu pontilhado atrás.
- **Linhas de lista** (`row-enter`): 200 ms, em 3 degraus, com 40 ms entre uma linha e a próxima.
- **Barras, gráficos e números** (`bar-fill`, `chart-grow`, `count-up`): enchem, crescem e contam em degraus depois que a janela abre.
- **Card de estudo** (`card-flip`): a resposta abre de cima para baixo em 240 ms.
- **Cursor do terminal:** o bloco `█` pisca a cada 1 s. A Rami digita 22 ms por letra.
- **Rami:** respira subindo 2 px a cada 1,6 s e pisca a cada 4,6 s. Pensando, a auréola pisca rápido.
- **Ordem de entrada de uma tela:** barra de tarefas ou de título, ícones, janelas, conteúdo das janelas e, por último, a fala da Rami. Tudo pronto em cerca de 1,2 s.
- Anime só `transform` e `opacity`.
- Com `prefers-reduced-motion: reduce`, desligue o piscar e o giro, e as janelas aparecem sem transição.

## Voice & Content Strategy

- **Tom:** sereno, acolhedor, com humor leve. Frases curtas. Nada de exclamação em excesso ou papo de marketing.
- **A Rami fala em primeira pessoa**, em frases curtas, sempre em rosa e com o prefixo `RAMI>` no terminal. Exemplo: `RAMI> Duas construções e uma nota sem lugar. Organizo agora? [S/n]`.
- **O usuário** aparece com o prompt `C:\HUB>` (ou `C:\HUB\PASTA>`) em ciano.
- **As mensagens do sistema** usam etiquetas entre colchetes: `[ OK ]`, `[ERRO]`, `[CARREGANDO... OK]`, `[PRONTO 100%]`.
- **Os nomes de janela** vão em maiúsculas com extensão (`NOTAS.TXT`). Botões e menus vão com a inicial maiúscula e um verbo que diz o resultado: "Salvar nota", "Guardar no acervo", nunca "OK" sozinho.
- **Termos fixos:** hub, acervo, ramos (as áreas: Organização, IA, Construções, Anotações), construções, notas. A assistente é sempre "Rami".
- **Estados:** uma lista vazia diz o que cabe nela e como criar o primeiro item. Um erro diz o que falhou e o próximo passo, em âmbar.
- **Números e datas:** padrão brasileiro (21/12/2026, 1.234,5). Progresso em texto: `[######....] 62%`.

## Components

Os tokens de `components` no topo deste arquivo dão cores, fontes e medidas. O relevo e a sombra seguem a seção Elevation & Depth.

- **Janela (`window`):** corpo lavanda com relevo e sombra dura. A barra de título (`window-titlebar`) é azul, com o nome em maiúsculas à esquerda e dois quadradinhos de 14 px à direita (minimizar e fechar), lavanda com borda #5A5A80. A janela inativa usa `window-titlebar-inactive`. Janelas da Rami usam `window-titlebar-rami` (rosa com texto preto). Diálogos de erro usam `window-titlebar-error`.
- **Botões:** o `button` padrão é lavanda com relevo e o `button-primary` é azul com texto branco, um por janela no máximo. Ao apertar, o relevo inverte (`button-primary-active`).
- **Campo (`input`):** branco, afundado, com texto em IBM Plex Mono. O foco é um contorno tracejado de 2 px em #2B2DFF por fora do campo.
- **Lista (`list-item`):** linhas sobre lavanda. O item selecionado (`list-item-selected`) fica azul com texto branco, como no Windows 98.
- **Terminal (`terminal`):** tela escura com linhas de varredura, VT323 em ciano. As falas da Rami usam `terminal-rami` e os avisos usam `terminal-error`. Termina com o prompt e o cursor piscando.
- **Barra de status (`status-bar`):** no rodapé de uma janela ou da tela, com o avatar da Rami (44 px), o rótulo `RAMI · ONLINE`, um quadrado rosa de 10 px e, à direita, a contagem de pendências.
- **Ícone de área de trabalho (`desktop-icon`):** ícone pixel de 44 × 36 px com rótulo branco em DotGothic16 embaixo. O foco e a seleção são um fundo azul só no rótulo.
- **Tag (`tag`):** borda de 2 px em ciano sobre preto, texto ciano.
- **Tooltip (`tooltip`):** mini terminal, fundo de tela e texto ciano em VT323.
- **Avatar da Rami (`rami-avatar`):** o bichinho em pixel art de 32 × 32 dentro de um quadrado preto de 44 px.
- **Área de trabalho (`desktop`, `desktop-dither`):** fundo preto com o xadrez de 4 px em índigo e margem de 64 px.
- **Relevo (`bevel-highlight`, `bevel-shade`, `hard-shadow`):** as três peças da janela elevada: 2 px de claro, 2 px de escuro e 5 px de sombra dura.
- **Texto secundário (`window-meta`):** legendas e metadados sobre a lavanda, em cinza-lavanda.
- **Retrato em texto (`ascii-portrait`):** arte ASCII em fonte monoespaçada, com cabeçalho de comando (`rami@kobo98:~$ cat rami_160.ans`) e rodapé de status (`[PRONTO 100%]`). Na interface, use texto rosa sobre a tela escura. A versão com fundo ciano é arte decorativa, não texto de leitura.

Receita CSS do relevo, para qualquer stack:

```css
.k98-window   { background:#E7E7FF; border:2px solid; border-color:#FFFFFF #5A5A80 #5A5A80 #FFFFFF; box-shadow:5px 5px 0 #000; }
.k98-sunken   { border:2px solid; border-color:#5A5A80 #FFFFFF #FFFFFF #5A5A80; }
.k98-pressed  { border-color:#5A5A80 #FFFFFF #FFFFFF #5A5A80; box-shadow:none; transform:translate(1px,1px); }
.k98-titlebar { background:#2B2DFF; color:#FFFFFF; font-family:'DotGothic16',sans-serif; font-size:15px; padding:6px 10px; }
.k98-screen   { background:#07070B repeating-linear-gradient(0deg,rgba(255,255,255,.045) 0 1px,transparent 1px 3px); color:#00F5FF; font-family:'VT323',monospace; text-shadow:0 0 6px rgba(0,245,255,.55); }
.k98-desktop  { background:#0B0B0F conic-gradient(#17132E 25%,transparent 0 50%,#17132E 0 75%,transparent 0) 0 0/4px 4px; }
```

## Rami

A Rami é a assistente e a guardiã do acervo. O nome vem de *rami*, "ramos" em latim.

- **Cor:** sempre rosa choque (#FF2E88). Nenhum outro elemento usa essa cor.
- **Formas:** o bichinho em pixel art (ícone, avatar, estados), a ilustração em estilo anime (telas de boas-vindas e "sobre") e o retrato em texto (terminal).
- **O bichinho:** um bloquinho quadrado rosa com franjinha e cabelo rosa simples, asas retas de anjo na altura do pescoço, auréola ciano e rosto feminino em 8 bits.
- **Estados** (o bichinho troca de expressão conforme o que ela está fazendo):

| Estado do sistema | Expressão | Detalhe |
| --- | --- | --- |
| Ociosa | dormindo | auréola apagada |
| Ouvindo | neutra | olhos abertos, auréola acesa |
| Pensando | pensando | olha para cima, auréola girando (`rami-thinking`) |
| Concluiu | comemorando | brilhos em volta |
| Erro | confusa | aviso em âmbar ao lado |

- **Onde aparece:** na barra de status, no terminal (falas em rosa), no ícone do app (bichinho neutro num quadrado preto) e no banner de inicialização do terminal.

## Do's and Don'ts

- Faça: um `button-primary` por janela, no máximo.
- Faça: ciano para o usuário e rosa para a Rami, sempre.
- Faça: relevo e sombra dura para dar profundidade.
- Faça: mantenha o contraste AA (4,5:1) em todo texto de leitura.
- Faça: escale pixel art só em múltiplos inteiros, com `crispEdges` ou `pixelated`.
- Não faça: cantos arredondados, gradientes suaves, desfoque, vidro fosco ou sombras difusas.
- Não faça: brilho de fósforo e linhas de varredura fora do terminal.
- Não faça: rosa em nada que não seja a Rami, nem ciano como cor de fundo de texto longo.
- Não faça: negrito sintético na DotGothic16 ou na VT323.
- Não faça: emoji. Use ícones em pixel art.
