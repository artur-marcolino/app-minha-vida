# Apple HIG aplicada à Estela (iOS 26, Liquid Glass)

Fontes (lidas em 17/12/2026): developer.apple.com/design/human-interface-guidelines — Materials, Typography, Buttons, Sheets, Toggles, Segmented controls, Text fields, Lists and tables, Tab bars, Toolbars, Search fields, Menus, Alerts, Action sheets, Progress indicators, Color, Dark Mode, Layout, Motion, Feedback, Loading, Writing, Accessibility; e developer.apple.com/documentation/technologyoverviews/liquid-glass e adopting-liquid-glass.

## 1. Camadas
- Liquid Glass é só a camada de navegação e controles que flutua sobre o conteúdo (barra de abas, barras de ferramentas, botões flutuantes). Conteúdo não é vidro líquido. Nada de vidro sobre vidro.
- Liquid Glass não tem cor própria: pega a cor do que está atrás. Cor no vidro só para dar ênfase a uma ação (estilo "prominent").
- Borda de rolagem: o conteúdo some desfocado sob as barras.

## 2. Tipografia (escala "Large", padrão do iPhone)
| Estilo | Peso | Tamanho/entrelinha |
|---|---|---|
| Large Title | Bold | 34/41 |
| Title 1 | Bold | 28/34 |
| Title 2 | Bold | 22/28 |
| Title 3 | Semibold | 20/25 |
| Headline | Semibold | 17/22 |
| Body | Regular | 17/22 |
| Callout | Regular | 16/21 |
| Subhead | Regular | 15/20 |
| Footnote | Regular | 13/18 |
| Caption 1 | Regular | 12/16 |
| Caption 2 | Regular | 11/13 |
- Tamanho padrão 17, mínimo 11. Evitar pesos Light/Thin; preferir Regular, Medium, Semibold, Bold.
- Hierarquia por peso, tamanho e cor; poucos tipos de letra. Entrelinha folgada em textos com 3+ linhas.

## 3. Botões
- Área de toque mínima 44x44. Sempre ter estado pressionado.
- Um ou dois botões "prominent" (cor de destaque) por tela, para a ação mais provável. Distinguir a opção preferida por estilo, não por tamanho.
- Preferir cápsulas e círculos. Botão flutuante usa vidro.
- Papéis: principal (cor de destaque), cancelar, destrutivo (vermelho). Nunca dar o papel principal a uma ação destrutiva.
- Não usar fundo branco com texto preto num botão comum: esse visual é reservado ao estado "ligado".
- Ação demorada: mostrar indicador de atividade dentro do botão ("Salvando…").

## 4. Folhas (sheets)
- Folha de uma tela só: Cancelar no canto esquerdo da barra superior, Concluído no canto direito. No iOS 26: X em círculo de vidro à esquerda, check em círculo com a cor de destaque à direita, título centralizado.
- Concluído sempre acompanhado de Cancelar (ou Voltar). Nunca mostrar Cancelar, Concluído e Voltar juntos.
- Puxador (grabber) em folha redimensionável; arrastar para baixo fecha. Se houver mudanças não salvas, confirmar.
- Só uma folha por vez.

## 5. Listas e formulários
- Estilo agrupado (inset grouped): grupos arredondados, cabeçalhos e rodapés fora do grupo, espaço entre grupos.
- Texto curto nas linhas; detalhes abrem em outra tela.
- Indicador de abertura (chevron) para entrar num item; botão de informação só para mais detalhes.
- Campos de texto: dica (placeholder) dentro do campo, botão de limpar no fim, teclado certo para o tipo de dado, campos com espaçamento igual.

## 6. Controles
- Interruptor (switch) só dentro de linha de lista; fora de lista, botão que alterna. Estado não pode depender só da cor.
- Controle segmentado: 2 a 5 segmentos de largura igual, só texto ou só ícone, rótulos substantivos.
- Busca: campo com lupa, botão limpar e dica do que se pode buscar; buscar enquanto digita; sugestões.
- Menus: rótulos curtos, itens mais usados primeiro, grupos lógicos, ícones com parcimônia, reticências quando pede mais dados.

## 7. Alertas e avisos
- Alerta só para informação crítica. Não usar alerta para ação comum que pode ser desfeita, mesmo destrutiva: melhor desfazer.
- Escolhas sobre uma ação iniciada pela pessoa: action sheet, não alerta.
- Feedback de status integrado à interface; confirmar quando algo importante terminou; explicar quando algo não pôde ser feito.

## 8. Cor, modo escuro, movimento, carregamento, texto
- Mesma cor nunca com dois significados. Não depender só de cor.
- Modo escuro: fundos mais escuros, textos mais claros, contraste suficiente; em claro, suavizar o branco.
- Movimento com propósito, breve, seguindo o gesto; opcional (reduzir movimento); evitar animação em ações muito frequentes.
- Carregamento: mostrar algo o quanto antes; indicador determinado quando possível.
- Texto: claro, orientado à ação, tela vazia sempre com o próximo passo.

## Como a Estela aplica (cores do dono)
- Destaque (prominent): amarelo #ffcf45. Seleção: azul #2346af. Uso e progresso: gelo #80cbeb. Urgência e destrutivo: #ff8a8a.
- Sem verde, sem brilho colorido, sem emoji; ícones SVG; Geist com números tabulares.
