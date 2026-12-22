# Guia de design da Apple aplicado à Estela

Lidas as 158 páginas da Apple Human Interface Guidelines (índice oficial completo, 17/12/2026), em 5 partes: fundamentos, padrões de uso, componentes (2 partes) e tecnologias. O resumo de cada página está nos anexos abaixo.

## O que já está no app
- Liquid Glass só na navegação; conteúdo em material desfocado; barra de abas que encolhe ao rolar.
- Folhas no padrão iOS 26 (X, título, check amarelo), formulários agrupados, cápsulas, segmentados, interruptores, busca em cápsula, aviso com Desfazer.
- Já existem e só precisam de acabamento: deslizar nas linhas (gestos.js), vibração curta (usada em 48 pontos), atalhos no ícone do app (manifest).

## Plano em ordem de impacto no dia a dia
| # | Melhoria | Onde | Situação |
|---|---|---|---|
| 1 | Menu de toque longo: prévia do item com fundo escurecido, até 3 grupos, ações rápidas no topo, Excluir em vermelho por último | Tarefas, Hábitos, lançamentos, contas, Notas, Agenda, Estudos | novo |
| 2 | Não perder rascunho: fechar folha com mudanças pergunta Salvar / Descartar / Continuar editando; sem mudanças fecha direto | todas as folhas | novo |
| 3 | Tamanho do texto: escala do iOS em rem (corpo 17, legenda 11, título 34) e ajuste até ~200%; linhas empilham em vez de cortar | app todo, Ajustes | novo |
| 4 | Busca que responde enquanto digita, agrupada por área, com buscas recentes e escopo (Tudo, Tarefas, Notas, Finanças) | Buscar | parcial |
| 5 | Telas vazias com próximo passo e mensagens de erro que dizem o que fazer | Tarefas, Notas, Hábitos, Finanças, Agenda | só Estudos tem |
| 6 | Gráficos no padrão Apple: frase de conclusão acima, barras a partir do zero, marcas redondas, eixo à direita, arrastar o dedo para ler valores, não depender só de cor | Finanças, Hábitos | novo |
| 7 | Título grande que encolhe ao rolar, com borda de rolagem sob os botões de vidro | topo de cada aba | novo |
| 8 | Carregamento honesto: "Salvando…" dentro do botão, esqueletos no formato das linhas, progresso real em envios, "Atualizado às hh:mm" na Agenda | app todo | parcial |
| 9 | Chat da Estela: Copiar, Tentar de novo e Editar pergunta em cada resposta; cartão de confirmação antes de criar, mudar ou apagar algo; progresso específico ("Transcrevendo seu áudio…") | Estela | parcial |
| 10 | Vibração com significado fixo: sucesso 2 pulsos, aviso 2, erro 4, seleção 1; chave para desligar; nada durante gravação | app todo, Ajustes | existe, padronizar |
| 11 | Deslizar nas linhas no visual do iOS (ações coloridas pelas cores da Estela, sempre com alternativa pelo menu) | listas | existe, revisar |
| 12 | Teclado nunca cobre o composer nem o check; tecla Enter com o rótulo certo (enviar, buscar, concluir); teclado numérico em valores | folhas, chat | verificar |
| 13 | Contraste: azul #2346af só como preenchimento (como texto fica ~2,3:1); texto pequeno mirando 7:1; variante para alto contraste | app todo | auditoria |
| 14 | Notificações enxutas: título com o nome do item, ações Concluir e Adiar, sem valores de dinheiro, permissão pedida só no primeiro lembrete | avisos | parcial |
| 15 | Arrastar para reordenar com linha azul de inserção e "Mover para…" no menu | Tarefas, Hábitos | novo |
| 16 | Abrir onde parou (aba, rolagem, rascunho do chat) e tela de abertura igual à primeira tela, sem logo | abertura | verificar |
| 17 | Ícone do app simples, sem texto e sem brilho, com versões maskable e monocromática para Android | ícone | rever |

## O que não se aplica
CarPlay, relógio, TV, Vision Pro, Mac, Apple Pay, HealthKit, HomeKit, jogos, AR, widgets e Live Activities (não existem para app web no Android). Só os princípios gerais foram aproveitados.

## Cores da Estela (não mudam)
Ação amarelo #ffcf45, seleção azul #2346af, progresso gelo #80cbeb, urgência e destrutivo #ff8a8a. Sem verde, sem brilho, sem emoji. A Apple usa verde no interruptor e brilho no toque; aqui ficam as cores da Estela.

---

# Anexos: resumo página por página


# Anexo: Fundamentos

# Grupo A_fundamentos: resumo das HIG para a Estela

Páginas lidas: 27 de 27, todas até o fim (typography tem 1120 linhas e foi lida em duas partes).
Observação: os arquivos-fonte `color.md` e `sf-symbols.md` vêm cortados em cerca de 20 mil caracteres. Faltam o fim da seção visionOS de Color e o fim do change log de SF Symbols. Nada de iOS foi perdido.
Convenção: 1 pt do iOS equivale a 1 px CSS na Estela.

---

## Design principles (`design-principles`)
Relevância: média. São princípios gerais e sem números, mas dão critérios para julgar qualquer tela da Estela.

Regras testáveis:
1. Toda ação deve poder ser revertida ou ter um caminho de volta ("Help people recover from mistakes"). Recuperar um erro não pode custar tempo nem trabalho.
2. Fluxos guiados precisam de um jeito evidente de pular ou sair ("easy to skip or escape").
3. Mostre feedback claro: quando um controle está disponível, quando o conteúdo mudou, e use padrões do sistema para alertas e escolhas.
4. Depois de definir a aparência ou o comportamento de um elemento, repita igual em todo o app.
5. Conteúdo e controles ficam em posições consistentes e previsíveis, com animações naturais nas transições.
6. Suporte várias formas de entrada: voz, toque e teclado.
7. Encanto não é decoração: o toque de personalidade não pode atrapalhar a tarefa principal.

Ideias para a Estela:
- Auditar Tarefas, Finanças, Notas e Hábitos e confirmar que toda exclusão passa pelo toast de desfazer. O toast existe; falta garantir que cobre tudo.
- Momentos marcantes ("defining moments"): concluir o último hábito do dia ou zerar as tarefas do Hoje pode ganhar um microfeedback com a personalidade da Estela, sem glow nem emoji. Ainda não feito.
- Fazer da consistência uma checklist: X à esquerda, check amarelo à direita e Excluir como linha vermelha em todas as sheets. Parece feito; vale auditar sheet por sheet.

## Designing for iOS (`designing-for-ios`)
Relevância: alta. Descreve o comportamento esperado de um app de iPhone, que é a referência do Artur.

Regras testáveis:
1. Poucos controles na tela; detalhes e ações secundárias ficam acessíveis com "minimal interaction".
2. O app se adapta a mudanças de aparência: orientação, Dark Mode e Dynamic Type.
3. Controles frequentes ficam no meio ou embaixo da tela, onde o polegar alcança.
4. É "especialmente importante" deixar a pessoa deslizar para voltar e deslizar numa linha de lista para iniciar ações.
5. Com permissão, aproveite recursos da plataforma (biometria, localização, pagamentos) em vez de pedir para digitar dados.
6. Recursos de sistema esperados: Widgets, Home Screen quick actions, Spotlight, Shortcuts e Activity views.
7. Distância de visão de no máximo "a foot or two" (30 a 60 cm). Sessões vão de 1 a 2 minutos até uma hora ou mais.

Ideias para a Estela:
- Swipe actions nas linhas de Tarefas (concluir, adiar), Finanças (excluir, editar) e Notas (fixar, excluir). Ainda não feito.
- Voltar por gesto: o gesto de voltar do Android e o deslize da borda devem fechar sheets e voltar de telas internas pelo `history`. Precisa verificar.
- Quick actions na tela inicial: `shortcuts` no manifest do PWA ("Nova tarefa", "Novo gasto", "Falar com a Estela"). Ainda não feito.
- Dynamic Type: escala de texto do usuário. Ainda não feito.
- Biometria: WebAuthn ou passkey para destravar Finanças. Ainda não feito; opcional.

## Designing for iPadOS (`designing-for-ipados`)
Relevância: baixa. O Artur só usa celular; o único ponto aproveitável (adaptar-se a Dark Mode e Dynamic Type) já aparece em iOS.

## Designing for macOS (`designing-for-macos`)
Relevância: nenhuma. Trata de Mac, janelas, barra de menus e ponteiro.

## Designing for tvOS (`designing-for-tvos`)
Relevância: nenhuma. Trata de TV, controle remoto e sistema de foco.

## Designing for visionOS (`designing-for-visionos`)
Relevância: nenhuma. Trata de computação espacial; o princípio geral de conforto (movimento que não seja brusco nem rápido demais) já está coberto em Motion.

## Designing for watchOS (`designing-for-watchos`)
Relevância: baixa. Específica do relógio; a lição de que "complications e notificações são usadas mais que o próprio app" vale como inspiração para os widgets e notificações da Estela (ver Top 10).

## Designing for games (`designing-for-games`)
Relevância: baixa. O hub ZZZ não é um jogo; as tabelas de texto (17/11 pt) e de botão (44×44/28×28 pt) se repetem em Accessibility e Typography.

## Designing for iPhone Duo (`designing-for-iphone-duo`)
Relevância: média. O aparelho dobrável não se aplica, mas as regras de toolbar, overflow e compressão da tab bar valem para qualquer iPhone.

Regras testáveis:
1. Ordem dos itens da toolbar: primeiro a navegação principal (Voltar ou Fechar), depois a ação de destaque (Concluído), e o resto mantém seus grupos.
2. Todo item de toolbar que não é só texto precisa de título e símbolo. O título é usado em menus de overflow e formas expandidas.
3. O símbolo de reticências fica reservado ao overflow; outros menus usam um símbolo próprio.
4. Experiências de navegação mantêm a tab bar e jogam itens da toolbar no overflow. Experiências de tarefa minimizam a tab bar para manter as ações da toolbar.
5. Agrupe os itens da toolbar em vez de espaçá-los à mão, porque grupos se adaptam ao espaço.
6. Controles ficam perto do conteúdo que afetam.
7. Nada de mudanças bruscas de layout: prefira ajustes pequenos a reorganizar a tela.
8. Prefira botões com símbolo a botões só com texto.
9. Em grades, use número par de colunas para o conteúdo se dividir limpo.

Ideias para a Estela:
- Tab bar flutuante: minimizar de vez (não só encolher) em telas de tarefa, como o editor de Nota e a conversa com a Estela, onde as ações do compositor importam mais. O encolhimento no scroll está feito; a minimização por contexto, não.
- Botões de vidro do topo: cada botão circular precisa de `aria-label` (o "título") e de um tooltip ou rótulo no menu longo. Precisa verificar.
- Menus "Mais" no topo de Finanças e Agenda: usar reticências só para overflow e um ícone próprio para menus como filtro ou ordenação. Precisa verificar.

## Accessibility (`accessibility`)
Relevância: alta. Traz números concretos de alvo, contraste, texto e movimento, quase todos aplicáveis à Estela.

Regras testáveis:
1. O texto precisa poder crescer pelo menos 200% (140% no watchOS).
2. Tamanho de texto no iOS: padrão 17 pt, mínimo 11 pt. Pesos finos pedem tamanhos maiores.
3. Contraste WCAG AA: 4,5:1 para texto de até 17 pt, 3:1 para 18 pt ou mais, 3:1 para qualquer texto em negrito. Se o padrão não atingir isso, ofereça um esquema de alto contraste quando "Increase Contrast" estiver ligado.
4. Alvo de toque no iOS: padrão 44×44 pt, mínimo 28×28 pt.
5. Espaçamento entre controles: cerca de 12 pt em volta de elementos com borda ou fundo, e cerca de 24 pt em volta das bordas visíveis de elementos sem borda.
6. Toda ação por gesto precisa de alternativa na tela. Exemplo da página: se um swipe fecha uma view, também deve existir um botão.
7. Evite elementos que somem por tempo; prefira fechar por ação explícita.
8. Com Reduce Motion: menos animações automáticas e repetitivas (zoom, escala, movimento periférico), springs mais firmes (menos quique), animação que segue o dedo, nada de animar profundidade no eixo z, fade no lugar de transições em x, y e z, e nada de animar entrando ou saindo de blur.
9. Informação nunca só por cor: use forma ou ícone também. Pense em deixar personalizar cores de gráficos.
10. Áudio nunca sozinho: dê equivalente em texto (legenda ou transcrição), junte háptico a sons de sucesso ou erro, e não toque áudio ou vídeo automaticamente sem controles.

Ideias para a Estela:
- Toast de desfazer: hoje ele provavelmente some sozinho. Deve ficar mais tempo, pausar enquanto o dedo está nele, ou ficar até a próxima ação. Toast feito; ajuste não feito.
- Swipe actions, quando vierem, precisam de botão equivalente, seja no menu de contexto ou na sheet de edição. Ainda não feito.
- Mensagens de voz da Estela: transcrição visível embaixo do player, sem autoplay e com play e pausa claros. Precisa verificar.
- Reduce motion: conferir se `prefers-reduced-motion` troca o deslize das sheets e o encolhimento da tab bar por fade, e se nenhum blur é animado. O suporte existe; a cobertura total precisa ser verificada.
- Gráficos de Finanças: não depender só de amarelo, gelo e vermelho; adicionar rótulo, padrão ou forma. Estilo de gráficos ainda não feito.

## App icons (`app-icons`)
Relevância: alta. O ícone do app ainda não foi feito, e a página dá especificações diretas.

Regras testáveis:
1. Arte quadrada de 1024×1024 px, sem máscara aplicada; o sistema arredonda os cantos. Máscara pré-aplicada deixa as bordas serrilhadas.
2. Conteúdo principal centralizado, para não ser cortado pela máscara.
3. Simplicidade: um conceito central com poucas formas e fundo simples (cor sólida ou degradê). Não precisa preencher a tela toda.
4. Texto só se for essencial. Nada de palavras como "Play" ou "New"; no máximo uma inicial como mnemônico.
5. Ilustração em vez de foto. Nada de screenshot nem de imitar componentes de UI. Evite traços muito finos e cantos muito agudos.
6. Sem efeitos próprios: nada de sombra, bisel, blur nem glow. O sistema aplica os seus.
7. Camadas de frente com bordas nítidas, sem feather. Varie a opacidade para dar profundidade. Fundo full-bleed e opaco.
8. Variantes padrão, escura, clear e tinted mantêm os mesmos traços principais. A variante escura parte da clara, sem imagens muito claras.
9. Vetor (SVG ou PDF) para as camadas; PNG para raster. Espaços de cor sRGB, Gray Gamma 2.2 e Display P3.
10. Ícones alternativos só se continuarem claramente ligados ao app.

Ideias para a Estela:
- Criar o ícone a partir de uma forma simples (por exemplo uma estrela, de "Estela") em amarelo #ffcf45 sobre navy, sem glow e sem texto. Ainda não feito.
- Android: gerar ícone `maskable` com conteúdo dentro da área segura central e um ícone `monochrome` para o tema do Android. São os equivalentes web das variantes tinted e dark. Ainda não feito.
- Opcional: ícone alternativo ligado ao ZZZ, escolhido nos Ajustes. Ainda não feito.

## Branding (`branding`)
Relevância: alta. Explica como uma identidade própria convive com o visual iOS, que é exatamente o desafio da Estela.

Regras testáveis:
1. Use a cor de destaque com parcimônia: só em ações primárias e indicadores de estado (badge de não lido, ícone da aba selecionada), não em todos os controles.
2. A cor da marca pode morar na camada de conteúdo, que rola por baixo do Liquid Glass.
3. Fonte personalizada precisa ser legível em todos os tamanhos e suportar negrito e Dynamic Type. Uma combinação boa é fonte própria em títulos e fonte do sistema no corpo.
4. Componentes personalizados mantêm tamanho, posição e comportamento familiares.
5. Nada de espaço gasto só com marca, e nada de logo espalhado pelo app.
6. A tela de abertura não é lugar de marca: some rápido demais. Use um onboarding ou tela de boas-vindas.
7. Voz e tom da marca aparecem em todo texto.

Ideias para a Estela:
- Auditar o uso do amarelo para que fique só no check das sheets, nos botões primários (capsule) e nos estados de ação, e não em ícones ou rótulos comuns. Provavelmente feito pelas regras de cor; vale auditar.
- Tela de abertura do PWA (`background_color` e splash): fundo navy liso, sem logo grande nem animação de marca. Ainda não feito.
- Geist com números tabulares continua; garantir que acompanha a escala de texto e o negrito. A escala ainda não foi feita.

## Color (`color`)
Relevância: alta. Define como a cor deve se comportar sobre Liquid Glass e sobre fundos ricos, como o wallpaper anime da Estela.

Regras testáveis:
1. Uma cor, um significado. Se a cor marca algo interativo, ela não pode estilizar texto que não é interativo.
2. Toda cor personalizada precisa de variante de contraste aumentado, com diferença "significativamente" maior.
3. Liquid Glass não tem cor própria; aplique cor nele com parcimônia, só em ações primárias ou status. Pinte o fundo do botão primário, não o símbolo nem o texto. Não pinte o fundo de vários controles.
4. Com fundo colorido ou conteúdo visual rico, toolbars e tab bars devem ser monocromáticas, ou usar uma cor de destaque bem diferenciada.
5. O estado de repouso (topo da tela, antes de rolar) precisa ter legibilidade clara entre o conteúdo e os controles de vidro.
6. Nunca use só cor para diferenciar, indicar interatividade ou comunicar algo essencial.
7. Hierarquia de fundo: primário para a view, secundário para grupos, terciário para grupos dentro de grupos. Use o conjunto "grouped" em listas agrupadas.
8. Hierarquia de rótulo: label, secondary, tertiary e quaternary, mais placeholder, separator e link, cada um com sua função. Não use cor de separador em texto.
9. Teste em luz forte (as cores ficam mais escuras e apagadas) e em ambiente escuro (ficam mais saturadas).
10. Pense no significado cultural da cor: vermelho é perigo em umas culturas e positivo em outras.

Ideias para a Estela:
- Com wallpaper anime ligado, os ícones e rótulos da tab bar e dos botões do topo ficam monocromáticos (branco ou gelo), e só a aba ativa ganha o azul de seleção. Precisa verificar.
- Azul #2346af é só fundo de seleção, nunca texto ou ícone sobre o navy. Estimativa local: cerca de 2,3:1 contra quase-preto, abaixo do 4,5:1. Precisa verificar.
- Criar tokens semânticos em CSS (`--label`, `--label-2`, `--label-3`, `--label-4`, `--separator`, `--bg-1`, `--bg-2`, `--bg-3`) e um bloco `@media (prefers-contrast: more)` com variantes mais fortes. Parcial ou não feito.
- Finanças: o vermelho #ff8a8a fica para despesa urgente ou estouro e exclusão, nunca como "saída" comum. Valores de saída levam sinal de menos ou ícone, além de cor. Precisa verificar.

## Dark Mode (`dark-mode`)
Relevância: alta. A Estela é só escura, e a página justifica isso e dá números de contraste.

Regras testáveis:
1. Usar só a aparência escura é aceitável "em casos raros". O modo escuro só faz sentido quando a interface recua para focar o conteúdo, o que combina com o wallpaper.
2. Contraste mínimo de 4,5:1. Para cores personalizadas, busque 7:1, principalmente em texto pequeno.
3. Dois níveis de fundo: base, mais escuro, para o que recua, e elevado, mais claro, para o que avança, como sheet e popover.
4. Imagens com fundo branco devem ser levemente escurecidas para não "brilhar" no escuro.
5. Teste com Increase Contrast e Reduce Transparency, separados e juntos. Texto escuro sobre fundo escuro some.
6. As cores do modo escuro não são simples inversões; fundos mais apagados, primeiro plano mais claro.
7. Ícones podem precisar de contorno sutil para aparecer sobre o escuro (o exemplo da página é a gota de óleo).

Ideias para a Estela:
- Bottom sheets em fundo elevado, um navy um pouco mais claro que a base, para separar da tela de trás. Precisa verificar.
- Miniaturas de anexos e imagens do chat e do ZZZ com fundo branco: aplicar `filter: brightness(.9)` ou overlay leve. Ainda não feito.
- Testar a matriz `prefers-reduced-transparency` com `prefers-contrast: more` e confirmar que o material borrado vira sólido e o texto continua legível. O suporte a transparência existe; a matriz precisa ser verificada.

## Icons (`icons`)
Relevância: média. A Estela usa ícones SVG próprios; a página dá regras de consistência e uma tabela de metáforas padrão.

Regras testáveis:
1. Todos os ícones com o mesmo tamanho, nível de detalhe, espessura de traço e perspectiva.
2. A espessura do ícone combina com o peso do texto ao lado.
3. Ícones assimétricos precisam de centralização óptica, com padding embutido no asset.
4. Não precisa de versão "selecionada" em tab bar e botões padrão, a não ser que seja necessário.
5. Use vetor (SVG ou PDF).
6. Todo ícone personalizado precisa de texto alternativo para leitores de tela.
7. Metáforas padrão: checkmark para Concluído ou Salvar; xmark para Cancelar ou Fechar; lixeira para Excluir; seta em U para trás para Desfazer; quadrado com lápis para Escrever; mais para Adicionar; reticências para Mais; clipe para Anexar; lupa para Buscar; três linhas decrescentes para Filtrar; quadrado com seta para cima para Compartilhar; calendar, alarm e archivebox.

Ideias para a Estela:
- Auditar o conjunto de SVGs para usar um só `stroke-width` (casando com o peso do Geist ao lado) e a mesma caixa, por exemplo 24×24. Precisa verificar.
- Conferir as metáforas: o toast usa seta em U para Desfazer, o compositor usa clipe para Anexar, o X fecha e o check confirma. Provavelmente feito.
- `aria-label` em todos os botões que só têm ícone: botões de vidro do topo, compositor e tab bar. Precisa verificar.

## Images (`images`)
Relevância: baixa. Trata de escalas @2x e @3x, formatos e camadas tvOS; para a Estela só valem SVG para ícones (já feito) e versões @2x/@3x (`srcset`) para o wallpaper e as imagens do ZZZ.

## Immersive experiences (`immersive-experiences`)
Relevância: nenhuma. É exclusiva do visionOS ("Not supported in iOS").

## Inclusion (`inclusion`)
Relevância: baixa. O app tem um único dono e só um idioma; o que vale (tratar por "você", evitar jargão e humor que envelhece) já está coberto em Writing.

## Layout (`layout`)
Relevância: alta. Cobre hierarquia, separação entre controles e conteúdo, áreas seguras e adaptação a texto grande.

Regras testáveis:
1. O mais importante fica no topo e no lado de início da leitura.
2. Alinhamento e recuo comunicam hierarquia: item recuado é subordinado ao anterior.
3. Agrupe com espaço vazio, contêineres ou separadores.
4. Use divulgação progressiva (menus, views aninhadas, seções) para reduzir o que aparece de início.
5. Separe controles do conteúdo com Liquid Glass e "scroll edge effect", não com fundo sólido ou semiopaco embaixo dos controles.
6. O fundo de tela cheia se estende por baixo das barras. Se o fundo tiver que ser escalado, mantenha a proporção e preencha a tela sem distorcer.
7. Respeite as áreas seguras: barra de status, recorte da câmera e barras.
8. Prepare-se para texto grande: elementos lado a lado viram pilha, linhas crescem em altura, e rótulos de uma linha passam a quebrar em várias.
9. Teste primeiro o menor e o maior layout.
10. A funcionalidade não muda com o espaço disponível; só muda quanto dela aparece.

Ideias para a Estela:
- Topo das telas: em vez de faixa sólida atrás dos botões de vidro, usar um "scroll edge effect", com gradiente de máscara e blur progressivo que só aparece ao rolar. Precisa verificar.
- O wallpaper anime cobre a tela toda, por baixo da tab bar e da área segura, com `object-fit: cover`. Provavelmente feito.
- Linhas de Finanças (descrição, valor, data) e de Tarefas: com texto grande, o valor desce para baixo da descrição em vez de truncar. Depende da escala de texto, ainda não feita.
- `env(safe-area-inset-*)` aplicado à tab bar, ao compositor e às sheets. Precisa verificar no Android com navegação por gestos.

## Materials (`materials`)
Relevância: alta. É a base do visual Liquid Glass que a Estela já adotou.

Regras testáveis:
1. Nada de Liquid Glass na camada de conteúdo, que usa materiais padrão. Exceção: sliders e toggles ganham aparência de vidro enquanto estão sendo ativados.
2. Use Liquid Glass com parcimônia e só nos elementos funcionais mais importantes.
3. Variante regular (blur e ajuste de luminosidade) para componentes com bastante texto, como alertas e popovers. Variante clear só sobre fundos visuais ricos (foto, vídeo).
4. Com vidro clear sobre conteúdo claro, adicione uma camada de escurecimento de 35% de opacidade. Sobre conteúdo escuro, não precisa.
5. Use cores "vibrantes" (rótulos e preenchimentos próprios para material) sobre os materiais.
6. Material grosso, mais opaco, dá mais contraste para texto e detalhes finos. Material fino, mais translúcido, preserva o contexto de fundo.
7. iOS tem quatro materiais de conteúdo: ultraThin, thin, regular (padrão) e thick. O nível quaternary de rótulo não deve ir sobre thin nem ultraThin, por falta de contraste.
8. Escolha o material pelo significado, não pela cor que ele produz.

Ideias para a Estela:
- Switches e controles segmentados: o polegar ganha vidro (cresce e fica translúcido) só durante o arrasto e volta ao normal depois. O feedback de pressão "glass grows" existe; vale confirmar nesses dois controles.
- Tab bar e botões do topo: quando o wallpaper estiver ligado e for claro, aplicar escurecimento de 35% atrás do vidro. Ainda não feito.
- Dois ou três níveis de material de conteúdo como tokens (`--material-thin`, `--material-regular`, `--material-thick`): thick nos cards com muito texto (Notas, Estudos), thin em chips. O material borrado existe; os níveis provavelmente não.
- Texto terciário e quaternário nunca sobre o material mais fino. Precisa verificar.

## Motion (`motion`)
Relevância: alta. A Estela usa Web Animations em tudo, e a página dita quando animar.

Regras testáveis:
1. Movimento tem propósito; nada de animar por animar.
2. Movimento é opcional: nunca é o único jeito de comunicar algo, e háptico e áudio entram como complemento.
3. O feedback segue o gesto: o que entrou deslizando de cima não sai pelo lado.
4. Animações de feedback são breves e precisas.
5. Evite movimento extra em interações frequentes.
6. Deixe cancelar o movimento: ninguém espera a animação acabar para agir, principalmente em animações repetidas.
7. Para jogos, 30 a 60 fps constantes; aqui isso vale só como referência de fluidez.

Ideias para a Estela:
- Animações interrompíveis: tocar durante a abertura de uma sheet ou troca de aba cancela ou inverte a animação (`animation.reverse()` ou `cancel()`) em vez de enfileirar. Precisa verificar.
- Marcar hábito ou tarefa (ação muito frequente): animação curta, menos de 200 ms, com `navigator.vibrate(10)` junto. Háptico ainda não feito.
- Sheets sobem de baixo e só fecham para baixo; a direção do arrasto bate com a de entrada. Provavelmente feito.

## Privacy (`privacy`)
Relevância: média. A Estela pede microfone (voz), arquivos (anexos), notificações e Google Calendar (OAuth).

Regras testáveis:
1. Peça só o que precisa, e no momento em que a pessoa usa o recurso. Não peça na abertura do app, a menos que seja indispensável.
2. O texto do pedido é uma frase completa, ativa, específica e com ponto final. Exemplo do que não fazer: "Microphone access is needed for a better experience." Também não pode ser só uma ordem sem justificativa.
3. A tela antes do alerta do sistema tem um único botão, "Continuar" ou "Próximo", nunca "Permitir". Não tem cancelar nem fechar.
4. Seja transparente sobre o que é coletado e como é usado.
5. Processe no aparelho quando possível.
6. Não dependa só de senha: use passkey, segundo fator ou biometria.
7. Dados sensíveis nunca em texto puro.

Ideias para a Estela:
- Microfone: só pedir no primeiro toque no botão de voz do compositor, com uma linha de contexto antes ("A Estela grava sua voz para transcrever e responder."). Precisa verificar.
- Notificações: pedir só quando o Artur ligar um lembrete numa tarefa ou hábito, nunca no primeiro acesso. A parte de notificações ainda não foi feita.
- Tokens do Google Calendar e chaves de API: só em secrets do Worker ou armazenamento cifrado, nunca em `localStorage` em texto puro. Precisa verificar.
- Bloqueio opcional de Finanças por WebAuthn com biometria. Ainda não feito.

## Right to left (`right-to-left`)
Relevância: nenhuma. A Estela é só em português; nenhuma regra de idiomas da direita para a esquerda se aplica.

## SF Symbols (`sf-symbols`)
Relevância: média. A Estela não usa SF Symbols, mas os conceitos de variante e de animação de símbolo valem para os SVGs próprios.

Regras testáveis:
1. Variante preenchida para a aba selecionada da tab bar, para swipe actions e onde a cor de destaque marca seleção. Variante de contorno em toolbars e listas, ao lado de texto.
2. Variante com barra diagonal (slash) para indisponível ou desligado. Variantes dentro de círculo ou quadrado melhoram a leitura em tamanho pequeno.
3. Nove pesos, de ultralight a black, casam com os pesos da fonte. Três escalas (small, medium, large) ajustam a ênfase sem quebrar essa combinação.
4. Modo hierárquico (opacidades de uma cor só) dá profundidade; cor variável comunica mudança (nível, progresso), não profundidade.
5. Animações e seus usos: bounce (ação aconteceu); replace down-up (mudança de estado); up-up (mudança com avanço); pulse e breathe (atividade em andamento, como gravação); rotate (tarefa em progresso); variable color (progresso); draw on/off (progresso ou reforço de sentido); wiggle (chamar atenção).
6. Use animações de símbolo "judiciously": cada uma com propósito claro e de acordo com o tom do app.
7. Ícone personalizado precisa ser simples, reconhecível, inclusivo, ligado à ação e com texto alternativo.

Ideias para a Estela:
- Tab bar: ícone de contorno nas abas inativas e preenchido na aba ativa. Precisa verificar.
- Botão de gravar no compositor da Estela: animação "breathe" (opacidade e escala) enquanto grava, e no envio uma troca do microfone pelo envio com replace down-up. Ainda não feito.
- Check de tarefa ou hábito: desenhar o check com `stroke-dashoffset` (equivalente ao Draw On) ao concluir, desligado com reduced motion. Ainda não feito.
- Notificações silenciadas e Google Calendar desconectado: ícone com barra diagonal (slash). Ainda não feito.

## Spatial layout (`spatial-layout`)
Relevância: nenhuma. É exclusiva do visionOS ("Not supported in iOS").

## Typography (`typography`)
Relevância: alta. Dá as tabelas de tamanho, entrelinha e peso que a Estela pode copiar, e é a base do Dynamic Type, que ainda não foi feito.

Regras testáveis:
1. iOS: texto padrão 17 pt, mínimo 11 pt.
2. Evite pesos Ultralight, Thin e Light; prefira Regular, Medium, Semibold e Bold.
3. Poucos tipos de letra, mesmo em interface muito personalizada.
4. Estilos no tamanho padrão do iOS (Large), em tamanho/entrelinha (pt):

   | Estilo | Tamanho/entrelinha |
   |---|---|
   | Large Title | 34/41 |
   | Title 1 | 28/34 |
   | Title 2 | 22/28 |
   | Title 3 | 20/25 |
   | Headline | 17/22, Semibold |
   | Body | 17/22 |
   | Callout | 16/21 |
   | Subhead | 15/20 |
   | Footnote | 13/18 |
   | Caption 1 | 12/16 |
   | Caption 2 | 11/13 |

   O peso enfatizado é Bold nos títulos e Semibold no resto.
5. Faixa do Dynamic Type: Body vai de 14 pt (xSmall) a 23 pt (xxxLarge), e nos tamanhos de acessibilidade de 28 pt (AX1) a 53 pt (AX5). Large Title vai até 60 pt.
6. Entrelinha apertada só em áreas de altura limitada, e nunca para três linhas ou mais.
7. Ao aumentar o texto, priorize o conteúdo. Títulos de abas não precisam crescer.
8. Ícones que comunicam algo importante crescem junto com o texto.
9. Mínimo de truncamento: no maior tamanho de acessibilidade, mostre tanto texto útil quanto no maior tamanho padrão. Use layout empilhado e menos colunas.
10. A hierarquia se mantém em qualquer tamanho: o principal continua no topo.
11. Tracking do SF Pro, de referência para fontes de interface: +0,06 pt em 11 pt, 0 em 12 pt, −0,43 pt em 17 pt, +0,38 pt em 28 pt e +0,40 pt em 34 pt. Isso vale para o SF; com Geist, ajuste no olho.

Ideias para a Estela:
- Criar a escala tipográfica em CSS espelhando a tabela Large (`--t-large-title: 34px/41px` até `--t-caption2: 11px/13px`), em `rem` com `html { font-size }` controlado por um ajuste "Tamanho do texto" nos Ajustes, de xSmall a AX3 (cerca de 200%). Ainda não feito, e é o item mais importante desta página.
- Barra de abas, rótulos da tab bar e botões do topo não escalam, ou escalam pouco; o conteúdo, as linhas e o chat escalam. Ainda não feito.
- Revisar onde há texto menor que 11 px (legendas de gráficos, datas, badges) e pesos Light. Precisa verificar.
- Notas e mensagens longas da Estela com entrelinha folgada (body 17/22 ou mais) e nunca apertada. Precisa verificar.

## Writing (`writing`)
Relevância: alta. A Estela fala com o Artur o tempo todo (chat, toasts, estados vazios, erros).

Regras testáveis:
1. Botões e links levam verbo, como "Enviar". Evite rótulos espertinhos, como "Bora!".
2. Defina um padrão de maiúsculas por tipo de elemento (por exemplo, só a primeira letra maiúscula em títulos) e siga sempre.
3. Fluxos de vários passos começam com "Começar", avançam com "Continuar" ou "Próximo" (sempre o mesmo termo) e terminam com "Concluído".
4. Erros ficam perto do problema, não culpam e dizem como resolver. Nada de "ops" nem "uh-oh". Exemplo: "Use pelo menos 8 caracteres" em vez de "Senha curta".
5. Evite "nós": "Não foi possível carregar" em vez de "Estamos com problemas…". Possessivos ("Seus favoritos") com moderação.
6. Estados vazios dão o próximo passo, de preferência com botão, e não trazem informação crucial, porque são temporários.
7. Rótulos de ajustes dizem o que acontece quando o ajuste está ligado; para mandar a pessoa a um ajuste, use link direto.
8. Campos de texto têm rótulo e dica no formato esperado (por exemplo "nome@exemplo.com"). O erro fica ao lado do campo e diz o que fazer; nada de "Nome inválido".
9. Escolha o canal (notificação, alerta, action sheet) pela urgência, e use "tocar", não "clicar".
10. Mantenha uma lista de termos para a linguagem ficar consistente.

Ideias para a Estela:
- Estado vazio no estilo ContentUnavailable, com botão de ação, em Tarefas ("Nenhuma tarefa" e "Nova tarefa"), Notas, Hábitos, Finanças do mês e Agenda do dia. Hoje só Estudos tem. Ainda não feito nas outras.
- Revisar os erros do chat e da sincronização com o Google, trocando "Ops, algo deu errado" por mensagens que dizem o que fazer ("Sem conexão. A mensagem será enviada quando a internet voltar."). Precisa verificar.
- Glossário da Estela (Concluir, Adiar, Excluir, Desfazer, Lançamento, Conta fixa) aplicado a botões, toasts e sheets. Ainda não feito.
- Formulários de Finanças: dica de formato em campos de valor e data, com erro ao lado do campo. Precisa verificar.

---

## Top 10 do grupo
Ordenado por impacto no uso diário.

1. **Escala de texto (Dynamic Type)**. Tokens tipográficos com os valores do iOS em tamanho Large (body 17/22, caption2 11/13, large title 34/41) em `rem`, mais um ajuste "Tamanho do texto" que chegue a cerca de 200%. Com texto grande, as linhas de Finanças e Tarefas empilham em vez de truncar, e os ícones importantes crescem junto. Fontes: Typography, Accessibility, Layout. Ainda não feito.
2. **Swipe actions nas linhas** de Tarefas (concluir, adiar), Finanças (editar, excluir) e Notas (fixar, excluir), com ícone preenchido, sempre com alternativa por botão ou menu e desfazer para exclusões. Fontes: Designing for iOS, Accessibility, SF Symbols. Ainda não feito.
3. **Toast de desfazer sem prazo curto**. Fica até a próxima ação ou pausa enquanto o dedo está nele, e cobre toda exclusão do app. Fontes: Accessibility ("minimize time-boxed elements"), Design principles. Toast feito, ajuste pendente.
4. **Legibilidade sobre o wallpaper**. Rótulos e ícones de tab bar e botões do topo monocromáticos quando houver wallpaper; escurecimento de 35% atrás do vidro quando o fundo for claro; topo da tela (estado de repouso) sempre legível; "scroll edge effect" em vez de faixa sólida. Fontes: Color, Materials, Layout. Parcial.
5. **Auditoria de contraste**. Mínimo de 4,5:1 e meta de 7:1 em texto pequeno; azul #2346af só como fundo de seleção, nunca como texto (cerca de 2,3:1 estimado); níveis terciário e quaternário nunca sobre material fino; variante `prefers-contrast: more`. Fontes: Dark Mode, Accessibility, Color, Materials. Precisa verificar.
6. **Háptico com propósito** via `navigator.vibrate`, junto do feedback visual ao concluir tarefa ou hábito, excluir, dar erro e enviar mensagem de voz. Movimento nunca é o único sinal. Fontes: Motion, Accessibility. Ainda não feito.
7. **Estados vazios com próximo passo** (ContentUnavailable com botão) em Tarefas, Notas, Hábitos, Finanças e Agenda, mais uma revisão dos textos de erro (perto do problema, dizendo o que fazer, sem "ops" nem "nós"). Fonte: Writing. Só Estudos está feito.
8. **Movimento acessível e interrompível**. Com reduced motion, fades no lugar de deslizes, nenhum blur animado e springs firmes; sheets e abas podem ser canceladas no meio da animação; ações frequentes com animação breve. Fontes: Motion, Accessibility. Parcial.
9. **Voz e permissões no chat da Estela**. Microfone pedido só no primeiro toque, com frase de propósito clara; transcrição visível em cada mensagem de voz; sem autoplay; indicador de gravação "breathe"; notificações pedidas só ao criar um lembrete. Fontes: Privacy, Accessibility, SF Symbols. Parcial ou não verificado.
10. **Ícone do app e tela de abertura**. Forma simples centralizada, sem texto e sem glow, 1024×1024 com versões `maskable` e `monochrome`; splash navy liso, sem logo grande. A identidade fica no conteúdo, com o amarelo só em ações. Fontes: App icons, Branding. Ainda não feito.


# Anexo: Padrões de uso

# Grupo B_padroes: resumo do HIG para a Estela

Fonte: 25 páginas de padrões do Apple HIG, todas lidas na íntegra. Seções de macOS, tvOS, visionOS, watchOS e jogos foram ignoradas, salvo quando trazem um princípio geral.
Legenda das ideias: **[feito]** já existe na Estela · **[parcial]** existe em parte · **[novo]** ainda não existe.

---

## Charting data (`charting-data`)
Relevância: **alta**. Finanças tem gráficos, e o estilo deles ainda está pendente.

Regras:
1. Só use gráfico quando ele destacar algo sobre os dados. Se a ideia é apenas mostrar valores, prefira lista ou tabela que dê para rolar, buscar e ordenar.
2. Mantenha o gráfico simples e revele detalhes aos poucos (níveis de detalhe ou subconjuntos que a pessoa escolhe).
3. Prefira tipos comuns, como barras e linhas. Um tipo novo precisa ensinar a ler o gráfico, como fazem os anéis do Activity, animados um por um.
4. Junte texto descritivo: título, subtítulo, anotações e uma frase-resumo no topo. O exemplo é o Weather: "Chance of light rain in the next hour" acima da previsão das próximas 24 horas.
5. Analise os dados em três níveis: macro (totais e médias), médio (subconjuntos) e ponto individual (valores de destaque).
6. Dimensione o gráfico pela função: pequeno para leitura de relance ou prévia, grande quando há interação e mudança de escopo.
7. Gráficos com o mesmo propósito usam o mesmo tipo e estilo. Mude o estilo só para destacar uma diferença real.
8. Na versão pequena e na expandida do mesmo conjunto de dados, mantenha tipo, cores, marcas, anotações e layout (padrão Health Trends).
9. Todo gráfico precisa de rótulos de acessibilidade para valores e componentes. A frase-resumo não substitui esses rótulos.

Ideias para a Estela:
- **Finanças > Saldo do mês**: frase-resumo em texto acima do gráfico, como "Você gastou R$ 312 a menos que em novembro". **[novo]**
- **Finanças**: um único estilo de barras e linhas com a paleta fixa (gelo #80cbeb para progresso, #ff8a8a só para estouro de orçamento ou conta vencida). O mini-gráfico do card deve abrir a versão expandida com o mesmo estilo. **[novo]**
- **Finanças > gráfico expandido**: segmentado Semana/Mês/Ano para trocar o nível de detalhe, mais destaque para o maior gasto e para a média (linha tracejada). **[novo]**
- **Hábitos**: se houver anéis ou grade de sequência, animar cada série uma vez na primeira exibição para ensinar a leitura, respeitando prefers-reduced-motion. **[novo]**
- Todo gráfico SVG com `role="img"` e `aria-label` contendo os valores. **[novo]**

## Collaboration and sharing (`collaboration-and-sharing`)
Relevância: **baixa**. O app tem um único dono e não há colaboração. No máximo vale pôr um botão Compartilhar na barra superior (Web Share), por exemplo numa nota.

## Drag and drop (`drag-and-drop`)
Relevância: **média**. Serve para reordenar tarefas e hábitos e para soltar anexos no chat.

Regras:
1. Mostre a imagem de arrasto assim que o dedo se mover cerca de **3 pontos**. Use uma representação translúcida do item e mantenha-a até soltar.
2. Ofereça sempre um caminho alternativo ao arrastar, como um comando de menu para mover ou copiar.
3. Dentro do mesmo contêiner, arrastar move. Entre contêineres diferentes, copia. Na dúvida, escolha o comportamento com menor risco de perda de dados.
4. Permita desfazer o arrasto. Se não houver como desfazer, peça confirmação.
5. Destaque o destino só quando ele aceita o item e só enquanto o item está em cima dele. Com vários destinos possíveis, destaque um de cada vez.
6. Se o drop falhar ou for inválido, dê retorno visual: o item volta à origem ou cresce e some.
7. Em listas longas, role automaticamente enquanto o item é arrastado. Fora do contêiner, pare a rolagem.
8. Se o conteúdo solto demorar para chegar, mostre progresso e um placeholder no ponto de destino.
9. Depois de soltar, o item continua selecionado no destino.

Ideias para a Estela:
- **Tarefas e Hábitos**: reordenar por arrasto com cópia translúcida e elevada, linha de inserção em azul #2346af, autoscroll nas bordas e desfazer pelo toast de vidro. **[novo]** (o toast já existe)
- **Tarefas**: um "Mover para…" no futuro menu de contexto como alternativa ao arrasto. **[novo]**
- **Estela (chat)**: soltar ou colar arquivo no compositor gera um chip-placeholder com progresso até o upload terminar. **[novo]**
- **Agenda**: arrastar um evento sobre o segmentado Dia/Semana/Mês para trocar a visão (spring loading). Opcional. **[novo]**

## Entering data (`entering-data`)
Relevância: **alta**. Os formulários de transação, tarefa e evento são usados todo dia.

Regras:
1. Não peça o que dá para obter do sistema ou do contexto (data atual, agenda, configurações).
2. Deixe claro o que se pede, com placeholder de exemplo ou rótulo, e preencha valores padrão razoáveis.
3. Prefira escolhas (picker, menu, seleção) a digitação, mesmo com teclado disponível.
4. Aceite colar e arrastar como forma de entrada.
5. Valide em tempo real e avise do erro assim que ele for detectado. Em campos numéricos, use um formatador que aceite só números e mostre moeda ou casas decimais.
6. O botão Avançar/Concluir só fica disponível depois que os dados obrigatórios forem preenchidos.
7. Use campo seguro (pontos no lugar dos caracteres) para dados sensíveis e nunca preencha senha por conta própria.

Ideias para a Estela:
- **Finanças > nova transação**: valor com máscara BRL (`inputmode="decimal"`, `Intl.NumberFormat('pt-BR', {style:'currency'})`), data padrão "Hoje" e última categoria/conta já selecionada. **[provável parcial]**
- **Sheets (check amarelo)**: check desabilitado (opacidade reduzida, sem ação) enquanto faltar um campo obrigatório, com erro inline em #ff8a8a abaixo da linha. **[novo]**
- **Tarefas e Agenda**: escolher data, prioridade e lista com chips e pickers em vez de texto. Atalhos como "Hoje", "Amanhã" e "Próx. semana". **[parcial]**
- **Tarefas**: colar texto com várias linhas cria várias tarefas, após confirmar. **[novo]**

## Feedback (`feedback`)
Relevância: **alta**. Define quando usar toast, alerta e confirmação.

Regras:
1. Ajuste a intensidade do feedback à importância da informação. Status vai de forma passiva; risco de perda de dados interrompe.
2. Entregue o mesmo feedback por mais de um canal (cor, texto, som, háptico) para alcançar todo mundo.
3. Mostre o status perto do item a que ele se refere, como o Mail, que mostra "atualizado agora" e a contagem de não lidos na barra.
4. Alertas só para informação crítica e, de preferência, acionável. Se usados demais, perdem força.
5. Avise só quando a perda de dados for inesperada e irreversível. Não avise quando apagar é o resultado esperado da ação.
6. Confirme a conclusão apenas de tarefas importantes. No geral, a pessoa só precisa saber quando algo falha.
7. Quando um comando não puder ser executado, diga o motivo.

Ideias para a Estela:
- **Exclusões (Tarefas, Notas, Finanças)**: sem diálogo de confirmação. Apaga na hora e oferece Desfazer no toast. **[feito/parcial]** (o toast existe; falta confirmar se ainda há confirm() em algum ponto)
- **Agenda**: status de sincronização do Google em texto discreto no cabeçalho ("Sincronizado às 14:32") em vez de spinner ou toast. **[novo]**
- **Erros**: mensagem com motivo e ação ("Sem conexão. A transação foi salva e será enviada depois"), não só "Erro". **[novo]**
- Toda confirmação importante combina texto, ícone SVG e háptico. **[novo]**

## File management (`file-management`)
Relevância: **média**. Vale para os anexos do chat e para o salvamento das Notas.

Regras:
1. Não exija uma ação explícita de salvar. Salve periodicamente enquanto a pessoa edita, ao fechar e ao trocar de app.
2. Garanta à pessoa que o trabalho fica guardado, a menos que ela cancele ou apague.
3. Dê um botão Adicionar (+) para criar um documento novo.
4. Ofereça visualização (estilo Quick Look) mesmo para arquivos que o app não sabe abrir.
5. Esconda as extensões de arquivo por padrão.
6. No launcher, a animação deve ser rara e suave, por exemplo "respirar" ou "balançar".

Ideias para a Estela:
- **Notas**: salvar automaticamente a cada pausa de digitação e em `visibilitychange`/`pagehide`. Sem botão Salvar e sem indicador de "não salvo" quando o salvamento automático estiver ativo. **[verificar]**
- **Estela (chat) > anexos**: tocar no anexo abre uma prévia em tela cheia (imagem, PDF, áudio) sem sair da conversa. O nome aparece sem extensão e o tipo vai num ícone SVG. **[novo]**

## Going full screen (`going-full-screen`)
Relevância: **média**. Aplica-se a sessões de foco, como revisar flashcards em Estudos ou ver o wallpaper.

Regras:
1. Ofereça tela cheia para tarefas de concentração ou mídia.
2. Nela, mantenha os controles essenciais acessíveis, sem obrigar a sair para concluir a tarefa.
3. Pode esconder barras temporariamente, mas elas voltam com um gesto familiar (toque, deslizar para baixo). Controles de navegação essenciais continuam visíveis.
4. Ao voltar ao app, retome de onde parou. Uma sessão pausa sozinha quando a pessoa sai.
5. A pessoa decide quando sair. A tela cheia não termina sozinha.
6. No iOS, o indicador da Home some pouco depois de entrar e um deslizar sai. Use dois deslizes só se houver saídas acidentais.

Ideias para a Estela:
- **Estudos > sessão de revisão**: modo focado que esconde a tab bar flutuante. Um toque revela o X de vidro. Fechar e reabrir o app retoma no mesmo cartão. **[novo]**
- **Wallpaper**: um modo de visualização que esconde a interface com um toque e a traz de volta com outro toque. **[novo]**

## Launching (`launching`)
Relevância: **alta**. A tela de abertura está pendente e restaurar o estado pesa no uso diário.

Regras:
1. Abra na hora. A pessoa não quer esperar mais que "um par de segundos".
2. A tela de abertura é quase idêntica à primeira tela. Se o app começa numa cor sólida, a tela de abertura é só essa cor.
3. Sem texto na tela de abertura, nem mesmo o da primeira tela.
4. Sem propaganda, logo ou cara de splash/"Sobre", a menos que o logo faça parte fixa da primeira tela.
5. Combine com a orientação e o modo de aparência atuais.
6. Splash, se existir, entra no início do onboarding, não no lançamento.
7. Restaure o estado anterior em detalhe: aba, posição de rolagem, telas abertas.

Ideias para a Estela:
- **Launch screen do PWA**: `background_color` do manifest e cor do splash Android iguais ao navy do app (`theme_color` também). Ícone mínimo, sem texto e sem flash entre o splash e a tela Hoje. **[novo]**
- **App shell**: renderizar o esqueleto do Hoje (tab bar e cabeçalho) direto do cache do Service Worker para a primeira pintura ser imediata. **[verificar]**
- **Restaurar estado**: guardar a última aba, o scroll de cada aba e o rascunho do compositor do chat em localStorage. Ao reabrir, voltar exatamente ali. **[novo]**

## Live-viewing apps (`live-viewing-apps`)
Relevância: **nenhuma**. A página trata de TV ao vivo, guia de programação e DVR, nada que se aplique à Estela.

## Loading (`loading`)
Relevância: **alta**. Afeta a Agenda, o chat com IA, a sincronização com o Worker e a hub ZZZ.

Regras:
1. Mostre algo o quanto antes, com placeholders de texto, gráficos ou animação, e troque pelo conteúdo quando ele chegar. Tela vazia parece defeito.
2. Deixe a pessoa fazer outras coisas enquanto carrega (carregamento em segundo plano).
3. Se demorar muito, mostre algo útil enquanto espera, como dicas ou novidades.
4. Quando a carga leva mais que "um momento ou dois", use um indicador de progresso: determinado se o tempo é conhecido, indeterminado se não é.
5. Baixe recursos grandes em segundo plano para não atrasar a instalação nem a abertura.

Ideias para a Estela:
- **Hoje, Agenda e Finanças**: skeletons com a forma real das linhas no material borrado (sem shimmer se reduced-motion), com dados do cache primeiro e atualização depois. **[provável parcial]**
- **Estela (chat)**: a bolha da resposta aparece na hora com o indicador de digitação e faz streaming do texto. O upload de anexo mostra progresso determinado no chip, em gelo #80cbeb. **[verificar]**
- **ZZZ**: pré-carregar imagens e dados da hub em segundo plano depois que o Hoje terminar de carregar. **[novo]**

## Managing accounts (`managing-accounts`)
Relevância: **baixa**. Há um só dono. Se houver login ou integração (Google Calendar), o botão deve nomear o método, como "Entrar com Google", e citar só métodos disponíveis no aparelho.

## Managing notifications (`managing-notifications`)
Relevância: **alta**. O polimento das notificações está pendente: contas a vencer, eventos e hábitos.

Regras:
1. Peça permissão antes de enviar qualquer notificação.
2. Há **4** níveis de interrupção: Passiva (ver quando puder), Ativa (padrão), Sensível ao tempo e Crítica (saúde ou segurança, rara, exige direito especial).
3. Só Sensível ao tempo e Crítica furam o modo Foco e a entrega agendada.
4. Sensível ao tempo é para algo que acontece agora ou **dentro de uma hora**.
5. Represente a urgência com honestidade. Exagerar faz a pessoa desligar tudo.
6. Marketing só com consentimento explícito e nunca como Sensível ao tempo.
7. Ofereça uma tela de ajustes de notificação dentro do app.
8. (de multitasking) Notifique quando termina uma tarefa importante iniciada pela pessoa. Tarefas rotineiras ou secundárias não geram notificação.

Ideias para a Estela:
- **Notificações (Worker com Web Push)**: classificar em três tipos. Lembrete de evento ou conta que vence em menos de 1h é urgente (`requireInteraction`, vibração). Lembrete de hábito é normal. Resumo diário é silencioso (`silent: true`). **[novo]**
- **Ajustes > Notificações**: switches por categoria (Agenda, Contas fixas, Hábitos, Estudos, Estela) e horário do resumo. **[novo]**
- **Pedido de permissão**: pedir quando ele criar o primeiro lembrete, com uma explicação de uma linha antes do prompt do sistema. Nunca na abertura do app. **[verificar]**
- **Estela (chat)**: notificar quando uma resposta longa ou o processamento de um anexo terminar com o app em segundo plano. Não notificar sincronizações rotineiras. **[novo]**

## Modality (`modality`)
Relevância: **alta**. As bottom sheets são o principal padrão de edição do app.

Regras:
1. Use modal só quando houver benefício claro: foco ou decisão que afeta o conteúdo.
2. Tarefas modais devem ser simples, curtas e diretas.
3. Não crie um "app dentro do app". Se houver subtelas, um único caminho, e nenhum botão que pareça o de fechar.
4. Fechar deve ser óbvio. No iOS, há um botão na barra superior ou deslizar para baixo.
5. Se fechar perder conteúdo do usuário, explique e ofereça saída (por exemplo, uma action sheet com Salvar), seja fechando por gesto ou por botão.
6. Um título nomeia a tarefa do modal.
7. Feche um modal antes de abrir outro. Nunca mostre mais de um alerta ao mesmo tempo.
8. Use tela cheia para tarefas complexas ou de várias etapas e para mídia.

Ideias para a Estela:
- **Bottom sheets**: X de vidro à esquerda, título centralizado e check à direita. **[feito]**
- **Bottom sheets com edição**: se o rascunho mudou e a pessoa toca no X ou arrasta para baixo, mostrar uma action sheet com "Descartar alterações" em #ff8a8a, "Salvar" e "Continuar editando". Sem alterações, fecha direto. **[novo]**
- **Sheets empilhadas**: auditar fluxos como Nova transação → Nova categoria e trocar o empilhamento por navegação push dentro da mesma sheet, com um caminho só. **[verificar]**
- **Títulos**: títulos que nomeiam a tarefa ("Nova transação", "Editar hábito"), não genéricos. **[provável feito]**

## Multitasking (`multitasking`)
Relevância: **média**. O PWA vai para segundo plano no Android o tempo todo.

Regras:
1. Esteja sempre pronto para salvar e restaurar o contexto, porque você não sabe quando a pessoa vai trocar de app.
2. Pause o que exige atenção ao sair e continue como se ela nunca tivesse saído.
3. Em interrupções de áudio longas (música, podcast), pause indefinidamente. Nas curtas, abaixe o volume ou pause e depois retome.
4. Termine em segundo plano as tarefas iniciadas pela pessoa, como upload ou processamento.
5. Use notificações com moderação (veja managing-notifications).

Ideias para a Estela:
- **Estela (chat) > gravação de voz**: em `visibilitychange: hidden` durante a gravação, pausar e guardar o trecho. Ao voltar, mostrar "Gravação pausada" com as opções continuar ou enviar. **[novo]**
- **Envio de mensagem e anexo**: fila no Service Worker (Background Sync) para terminar o envio mesmo se o app for fechado. **[novo]**
- **Estudos**: o timer da sessão pausa ao sair do app. **[novo]**

## Offering help (`offering-help`)
Relevância: **média**. Serve para ensinar gestos novos (pressão longa, swipe) quando forem criados.

Regras:
1. A ajuda tem relação direta com a ação atual e é fácil de dispensar.
2. Não explique componentes padrão. Explique o que o elemento faz no seu app.
3. Dica (tip) só para recurso simples. Mais de **3 ações** é complexo demais para uma dica.
4. Dicas curtas e acionáveis: **1 a 2 frases**, sem conteúdo promocional.
5. Mostre só a quem se beneficia (regras por parâmetro ou evento). Quem já usou o recurso não vê a dica.
6. Com várias dicas, limite a frequência, por exemplo a **uma a cada 24 horas**.
7. Se houver um símbolo associado ao recurso, use a variante preenchida. Não repita o ícone quando a dica aponta para ele.
8. Use o vocabulário da plataforma ("toque", nunca "clique").

Ideias para a Estela:
- **Tarefas e Hábitos**: quando os swipes e o menu de pressão longa chegarem, mostrar uma dica inline do tipo "Deslize para a esquerda para adiar". Ela some depois do primeiro uso real e respeita o limite de uma dica por dia. **[novo]**
- **Estela (chat)**: dica inline única ao lado do microfone: "Segure para gravar uma mensagem de voz". **[novo]**

## Onboarding (`onboarding`)
Relevância: **baixa**. O dono já usa o app. O que se aproveita: pedir permissões (microfone, notificações) no primeiro uso do recurso, explicando o motivo, e usar bons padrões em vez de etapas de configuração.

## Playing audio (`playing-audio`)
Relevância: **média**. As mensagens de voz da Estela gravam e tocam áudio.

Regras:
1. No modo silencioso, toque só o áudio que a pessoa iniciou explicitamente (mídia, alarmes, mensagens de áudio). Sons de interface e efeitos ficam mudos.
2. O volume do sistema governa tudo. O app ajusta só níveis relativos, nunca o volume geral.
3. Ao conectar fones, o áudio troca de saída sem interromper. Ao desconectar, pausa na hora.
4. Há **5** categorias de áudio. Gravar e reproduzir (mensagens de áudio) não obedece ao silencioso e pode tocar e gravar em segundo plano.
5. Não interrompa o áudio de outro app sem necessidade e avise quando o seu áudio temporário terminar.
6. Responda a controles externos (fone, central de controle) só quando estiver tocando ou em contexto de áudio. Nunca reaproveite esses controles para outra função.
7. Depois de uma interrupção, só retome sozinho se ela for do tipo retomável e a reprodução tinha sido iniciada pela pessoa.
8. Nunca comunique informação importante apenas por som.

Ideias para a Estela:
- **Estela (chat) > player de voz**: pausar no evento `devicechange` ou na pausa do sistema. Expor Media Session (`navigator.mediaSession`) com título e play/pause só enquanto um áudio estiver tocando. **[novo]**
- **Mensagens de voz**: transcrição ou legenda em texto ao lado do áudio, porque informação não pode depender só de som. **[verificar]**
- **Sons de UI**: se algum for criado, não tocar quando o usuário iniciou o áudio de outra fonte, e deixá-los desligados por padrão. **[novo]**

## Playing haptics (`playing-haptics`)
Relevância: **alta**. Hápticos via `navigator.vibrate` estão na lista de pendências e o app roda num Android.

Regras:
1. Use cada padrão de háptico com o significado documentado. Se não houver um que sirva, use um genérico em vez de reaproveitar outro.
2. Mantenha consistência: cada háptico forma uma relação clara de causa e efeito. O mesmo padrão nunca serve para sucesso e para falha.
3. O háptico complementa o visual e o som, com intensidade e "nitidez" iguais às da animação.
4. Não abuse. O melhor háptico é aquele que a pessoa nem percebe, mas sente falta quando é desligado.
5. Em apps, prefira hápticos curtos para eventos discretos. Evite vibração contínua.
6. Torne os hápticos opcionais: a pessoa pode desligar e o app funciona igual sem eles.
7. Não vibre durante câmera, microfone ou giroscópio (por exemplo, durante a gravação de voz).
8. Padrões do iOS: notificação **Sucesso (2 pulsos)**, **Aviso (2 pulsos)**, **Erro (4 pulsos)**. Impacto **Leve, Médio, Pesado, Rígido e Suave** (1 pulso cada). **Seleção** (1 pulso) quando um valor muda.
9. Os componentes padrão (switch, slider, picker) já vibram sozinhos no iPhone.

Ideias para a Estela:
- **Módulo `haptics.ts`**: um mapa semântico fixo com sucesso (dois pulsos curtos), aviso (dois pulsos), erro (quatro pulsos), seleção (um pulso bem curto) e impacto leve/médio (um pulso). As durações em ms são escolha nossa; a página não traz números em ms. Os componentes só chamam `haptic('success')` e nunca `vibrate()` direto. **[novo]**
- **Seleção**: switches iOS, segmentados, troca de aba na tab bar e pickers de data e valor. **[novo]**
- **Sucesso**: marcar tarefa ou hábito como feito, salvar com o check amarelo. **Erro**: falha de validação ou envio. **Impacto médio**: quando o encaixe de pressão longa e swipe for implementado. **[novo]**
- **Ajustes > Hápticos**: switch para desligar. Também desligar durante a gravação de voz. **[novo]**

## Playing video (`playing-video`)
Relevância: **baixa**. A Estela não tem vídeo. Se o chat aceitar anexos de vídeo, use o player nativo (`<video controls>`) na proporção original e retome do ponto onde parou.

## Printing (`printing`)
Relevância: **nenhuma**. Não há impressão num organizador pessoal usado no celular.

## Ratings and reviews (`ratings-and-reviews`)
Relevância: **nenhuma**. O PWA é pessoal e não está na App Store, então não faz sentido pedir avaliação.

## Searching (`searching`)
Relevância: **alta**. A busca em cápsula já existe; falta estrutura de busca.

Regras:
1. Se a busca é importante, ela fica em posição de destaque: aba dedicada ou barra inferior.
2. Procure ter um único lugar para buscar todo o conteúdo do app. Uma busca local que filtra a tela atual pode coexistir.
3. Deixe claro o escopo atual com placeholder descritivo, barra de escopo ou título.
4. Mostre buscas recentes antes da digitação e sugestões preditivas durante.
5. Pense na privacidade antes de mostrar o histórico e ofereça um jeito de limpá-lo.
6. Ofereça filtros e escopo por atributo (data, tipo).

Ideias para a Estela:
- **Busca em cápsula**: placeholder com o escopo ("Buscar em Notas", "Buscar transações"). **[parcial]**
- **Busca global**: um ponto único, como o botão de vidro no topo do Hoje, que procura em Tarefas, Notas, Agenda, Finanças e Estudos com resultados agrupados por área. **[novo]**
- **Recentes**: últimas 5–8 buscas antes de digitar, com "Limpar". Tokens de escopo (Tarefas / Notas / Finanças) num segmentado acima dos resultados. **[novo]**

## Settings (`settings`)
Relevância: **média**. A Estela tem ajustes de wallpaper, integrações e notificações.

Regras:
1. Padrões que sirvam bem à maioria, para não precisar ajustar nada antes de usar.
2. Poucos ajustes. Muitos tornam o app menos acessível e difícil de navegar.
3. Não peça em ajustes o que dá para detectar, como o modo escuro.
4. Respeite os ajustes do sistema e não duplique ajustes globais (acessibilidade, rolagem, autenticação).
5. Na tela de ajustes ficam só opções gerais e raramente alteradas.
6. Opções da tarefa (mostrar/ocultar, ordenar, filtrar) ficam na própria tela que elas afetam.

Ideias para a Estela:
- **Ajustes**: não criar switches próprios de "reduzir movimento" ou "reduzir transparência". Seguir `prefers-reduced-motion` e `prefers-reduced-transparency`. **[feito]**
- **Tarefas, Finanças e Notas**: ordenação e filtros num botão de vidro na própria tela (menu), não em Ajustes. **[verificar]**
- **Ajustes**: só wallpaper, notificações, hápticos e conta Google, em grupos inset. **[parcial]**

## Undo and redo (`undo-and-redo`)
Relevância: **alta**. O toast de desfazer já existe, e esta página diz como deixá-lo previsível.

Regras:
1. Ajude a prever o que será desfeito descrevendo o resultado.
2. Mostre o resultado do desfazer. Se o item afetado está fora da tela, role até ele e destaque.
3. Permita desfazer várias vezes, sem limite desnecessário.
4. Considere reverter um lote de mudanças relacionadas de uma vez.
5. Botões dedicados de desfazer/refazer só quando necessário, com os símbolos padrão e na barra de ferramentas.
6. Não redefina gestos padrão de desfazer (no iOS, chacoalhar e deslizar com três dedos).
7. O título é o prefixo "Desfazer " mais **uma ou duas palavras** sobre a operação (ex.: "Undo Name", "Redo Address Change").

Ideias para a Estela:
- **Toast de desfazer**: texto específico como "Tarefa excluída · Desfazer" ou "Desfazer conclusão" em vez de um "Desfeito" genérico. **[parcial]**
- **Após desfazer**: rolar até o item restaurado e fazer um destaque breve (fundo azul #2346af que some, ou um flash simples se reduced-motion). **[novo]**
- **Pilha de desfazer**: uma pilha curta por sessão, para que vários toques em sequência desfaçam várias ações. Também desfazer em lote (por exemplo, "Desfazer 3 conclusões"). **[novo]**

## Workouts (`workouts`)
Relevância: **baixa**. A página é focada em Apple Watch e treinos. Por analogia, uma sessão de Estudos pode terminar com um resumo e descartar sessões de poucos segundos.

---

## Top 10 do grupo
Ordem: impacto no uso diário.

1. **Hápticos semânticos (`navigator.vibrate`)**: mapa fixo com sucesso (2 pulsos), aviso (2), erro (4), seleção e impacto. Vibra em switches, segmentados, abas, conclusão de tarefa/hábito e salvamento. Curtos, consistentes, com switch para desligar e sem vibrar durante a gravação de voz. *(playing-haptics, feedback)*
2. **Formulários de Finanças e Tarefas mais rápidos**: padrões preenchidos (Hoje, última categoria/conta), escolhas em vez de digitação, máscara BRL, validação inline em #ff8a8a e check amarelo desabilitado até haver dados obrigatórios. *(entering-data)*
3. **Desfazer previsível**: toast com a operação nomeada ("Tarefa excluída · Desfazer"), rolagem e destaque do item restaurado, pilha com vários níveis e sem diálogo de confirmação para exclusões esperadas. *(undo-and-redo, feedback)*
4. **Proteger rascunhos nas sheets**: ao fechar pelo X ou deslizando com alterações, oferecer action sheet com Salvar, Descartar (vermelho) e Continuar editando. Uma sheet por vez e caminho único nas subtelas. *(modality)*
5. **Abrir instantâneo e restaurar o estado**: launch screen igual à primeira tela (navy sólido, sem texto nem logo), shell pelo cache, e reabrir na mesma aba, rolagem e rascunho do chat. *(launching, multitasking)*
6. **Carregamento que não parece carregamento**: cache primeiro, skeletons com a forma real, streaming da resposta da Estela, progresso determinado nos uploads e status de sincronização da Agenda em texto passivo. *(loading, feedback)*
7. **Notificações com urgência honesta**: urgente só quando falta menos de 1h (evento, conta vencendo), lembretes normais, resumo silencioso, ajustes por categoria dentro do app e permissão pedida no primeiro lembrete. *(managing-notifications, multitasking, onboarding)*
8. **Gráficos de Finanças com frase-resumo**: barras/linhas num estilo único, cores fixas, frase em texto no topo, mini → expandido com o mesmo estilo, segmentado Semana/Mês/Ano e `aria-label` com valores. *(charting-data)*
9. **Busca com estrutura**: um ponto global de busca, escopo no placeholder, buscas recentes com Limpar e tokens de escopo por área. *(searching)*
10. **Reordenar por arrasto em Tarefas e Hábitos**: cópia translúcida após ~3 pt, linha de inserção azul, autoscroll, desfazer pelo toast e "Mover para…" no menu de contexto como alternativa. *(drag-and-drop)*


# Anexo: Componentes, parte 1

# Grupo C_componentes1 — resumo HIG aplicado à Estela

Escopo: 31 páginas lidas por inteiro. Seções de macOS, tvOS, visionOS, watchOS e games foram ignoradas, exceto quando contêm princípio geral. "Já feito?" compara com a lista de estado atual da Estela.

---

## Charts (`charts`)
Relevância: **alta**. Finanças (saldo mensal, gráficos) e Hábitos dependem de gráficos, e "chart styling" ainda não foi feito.

Regras:
1. Barras servem para comparar categorias ou somas por período (ex.: total por dia). Linhas servem para tendência no tempo. Pontos sobre a linha destacam valores individuais.
2. Em gráfico de barras, o eixo Y começa em 0. Faixa fixa só quando min/max têm sentido (ex.: 0–100%). Nos demais casos, use faixa dinâmica para o maior valor ficar perto do topo.
3. Os ticks seguem sequências familiares (0, 5, 10…), não sequências como 1, 6, 11.
4. Título e subtítulo resumem a mensagem principal (como o Weather faz com a chuva da próxima hora). A informação crítica não pode exigir interação.
5. Em tela compacta, maximize a largura da área de plotagem: rótulos do eixo vertical curtos, unidade no título. Considere o eixo Y no lado trailing para manter a borda leading alinhada com o resto da tela.
6. Quando as marcas são pequenas demais para o dedo, a área de toque é a área de plotagem inteira, e o usuário arrasta um indicador vertical (scrub) para ver cada valor.
7. Não dependa só de cor: use forma ou padrão também. Em barras empilhadas, coloque separadores entre os segmentos.
8. Mudanças de dados ou eixos podem ser animadas, mas precisam de outro sinal para quem desliga animações (reduced motion).
9. Labels de acessibilidade usam valores reais, sem termos subjetivos como "rapidamente". Escreva "6 de junho", não "6/6", e "60 minutos", não "60m". Descreva o que a série representa, não a cor dela.
10. Grade e rótulos ficam discretos (cor de label leve, poucas linhas) para os dados dominarem a hierarquia.

Ideias para a Estela:
- **Finanças > saldo mensal/gastos**: barras com base 0, ticks redondos (R$ 0, 500, 1.000) e um título-resumo do tipo "Você gastou R$ 1.240 em junho, R$ 180 a menos que maio". *Não feito.*
- **Finanças**: scrub na área inteira do gráfico, mostrando valor e data num rótulo flutuante, com `navigator.vibrate` curto ao trocar de barra. *Não feito* (haptics e chart styling pendentes).
- **Finanças por categoria (barras empilhadas)**: separador de 1–2px entre segmentos e rótulo/legenda textual. A paleta fixa da Estela (amarelo, azul, gelo, vermelho) não basta para distinguir categorias só pela cor. *Não feito.*
- **Hábitos**: série no tempo em linha + pontos, usando o gelo #80cbeb para progresso. Com reduced motion, troque a animação de entrada por um fade. *Não feito.*
- `aria-label` em cada barra com data por extenso e valor, por exemplo "12 de março, R$ 84,90". *Provavelmente não feito.*

## Image views (`image-views`)
Relevância: **média**. O wallpaper anime opcional e o hub ZZZ põem texto sobre imagem.

Regras:
1. Texto sobre imagem precisa de contraste. Use sombra de texto ou uma camada de fundo atrás do texto.
2. Imagem interativa vira botão. Não adicione comportamento de botão a uma imagem pura.
3. Para ícones, prefira símbolos ou ícones vetoriais a imagens.
4. Imagens de uma sequência animada devem ter o mesmo tamanho, pré-escaladas.

Ideias para a Estela:
- **Fundo com wallpaper**: garanta uma camada de scrim ou material sob títulos grandes e textos fora dos cards. Parcialmente feito: o conteúdo usa material blur, mas títulos soltos sobre o wallpaper precisam ser verificados.
- **ZZZ (artes de personagens)**: cards clicáveis como `<button>`, com o nome do personagem sobre um gradiente ou camada, nunca direto sobre a arte. *Verificar.*

## Text views (`text-views`)
Relevância: **média**. Afeta Notas, o composer do chat e os campos de valor em Finanças.

Regras:
1. Use text view para texto longo, editável ou formatado. Para pouco texto, use label ou text field.
2. Adote Dynamic Type e teste com texto em negrito.
3. Texto útil deve ser selecionável e copiável: mensagens de erro, números de série, endereços.
4. No iOS, mostre o teclado adequado ao conteúdo.

Ideias para a Estela:
- **Finanças > novo lançamento**: `inputmode="decimal"` no valor, `inputmode="numeric"` em dias, `type="date"`/`time` onde couber. *Verificar.*
- **Notas**: o editor deve respeitar um tamanho de fonte escalável (rem ligado à preferência). *Dynamic Type não feito.*
- **Mensagens de erro (sync do Google Calendar, Worker)**: texto selecionável (`user-select: text`). *Verificar.*

## Web views (`web-views`)
Relevância: **baixa**. A Estela não embute navegador. Se algum dia abrir links dentro do app, dê voltar/avançar e não tente replicar o Safari.

## Boxes (`boxes`)
Relevância: **média**. Cards e grupos inset aparecem em todas as telas.

Regras:
1. A caixa deve ser pequena em relação ao container. Perto do tamanho da tela, ela deixa de comunicar agrupamento.
2. Não aninhe caixas. Subgrupos se fazem com espaçamento e alinhamento.
3. Título opcional, curto, em sentence case e sem pontuação final.
4. No iOS, os fundos de caixa usam as cores de fundo secundária e terciária.

Ideias para a Estela:
- **Hoje / Finanças**: elimine cards dentro de cards (ex.: card do saldo com sub-cards de entradas e saídas) e separe por espaçamento. *Verificar.*
- Dois níveis de fundo (secundário e terciário) derivados do navy, em vez de bordas extras. Parcialmente feito (material blur).

## Collections (`collections`)
Relevância: **média**. Grades de decks em Estudos, personagens em ZZZ e talvez anexos no chat.

Regras:
1. Use o layout padrão de linha horizontal ou grade e evite layouts exóticos.
2. Para texto, prefira lista ou tabela a uma coleção.
3. Dê padding suficiente para que o efeito de foco ou toque não se sobreponha aos vizinhos.
4. Interações padrão: tocar seleciona, tocar e segurar edita, arrastar rola.
5. Anime inserção, exclusão e reordenação.
6. No iOS, não mude o layout enquanto a pessoa interage, a menos que ela tenha pedido.

Ideias para a Estela:
- **Estudos (decks)**: long-press no deck abre editar/excluir, alinhado ao menu de contexto. *Não feito.*
- **Tarefas/Hábitos**: animação ao concluir ou remover um item (colapso de altura com WAAPI) e ao reordenar. *Provavelmente parcial.*
- **Hoje**: não reordene a timeline sozinho enquanto o usuário rola (ex.: ao chegar a hora de um evento). Atualize sem saltos. *Verificar.*

## Column views (`column-views`)
Relevância: **nenhuma**. Só existe no macOS.

## Disclosure controls (`disclosure-controls`)
Relevância: **média**. Útil para esconder opções avançadas em formulários e para seções recolhíveis.

Regras:
1. As opções mais usadas ficam no topo e sempre visíveis. As avançadas ficam ocultas por padrão.
2. O triângulo aponta para dentro (leading) quando fechado e para baixo quando aberto.
3. O rótulo descreve o que se revela, por exemplo "Opções avançadas".
4. No máximo um botão de disclosure por view, perto do conteúdo que ele controla.

Ideias para a Estela:
- **Sheet de nova tarefa/evento**: título, data e hora visíveis. Recorrência, lembretes e notas ficam em "Mais opções" recolhível. *Não feito.*
- **Hoje**: seções recolhíveis ("Concluídas", "Mais tarde") que lembram o estado entre sessões. *Verificar.*

## Labels (`labels`)
Relevância: **média**. A hierarquia tipográfica atravessa o app.

Regras:
1. Há quatro níveis de cor de label: primário (informação principal), secundário (subtítulo), terciário (item indisponível) e quaternário (marca d'água).
2. Labels suportam Dynamic Type por padrão. Fontes customizadas precisam continuar legíveis.
3. Texto útil em label deve ser copiável.

Ideias para a Estela:
- Defina 4 tokens de texto (ex.: branco 100%, 60%, 30% e 18% sobre o navy) e use o terciário para itens desabilitados. *Verificar; provavelmente parcial.*
- **Chat Estela**: respostas da IA selecionáveis e copiáveis. *Verificar.*

## Lists and tables (`lists-and-tables`)
Relevância: **alta**. Tarefas, transações, contas fixas, hábitos e notas são listas.

Regras:
1. Exiba texto em listas. Itens de tamanhos muito variados ou muitas imagens vão para coleção.
2. Permita reordenar quando fizer sentido. No iOS, selecionar vários itens exige modo de edição.
3. Feedback de seleção: em listas de navegação, a linha fica destacada. Em listas de opções, o destaque é breve e depois aparece um checkmark.
4. Texto de linha sucinto. Para conteúdo longo, mostre só o título e abra os detalhes.
5. Quando o espaço é estreito, considere reticências no meio para preservar começo e fim.
6. O estilo agrupado do iOS usa headers, footers e espaço extra entre grupos.
7. Use chevron (disclosure indicator) para entrar num item. O botão "info" serve só para mostrar informação e não navega.
8. Não coloque índice alfabético quando as linhas já têm controles no lado trailing.

Ideias para a Estela:
- **Formulários das sheets (categoria, conta, recorrência)**: opção escolhida com checkmark amarelo, não com fundo destacado. *Provavelmente parcial (inset grouped feito).*
- **Finanças > contas fixas / Notas**: chevron trailing nas linhas que abrem detalhe. *Verificar.*
- **Tarefas/Hábitos**: reordenar por arrastar (alça ou modo editar). *Não feito.*
- Títulos de transação longos com reticências no meio quando o fim importa (ex.: "PIX … 1234"). *Não feito.*

## Lockups (`lockups`)
Relevância: **nenhuma**. Só existe no tvOS.

## Outline views (`outline-views`)
Relevância: **nenhuma**. Só existe no macOS. O único princípio geral, lembrar o estado de expansão, já aparece em Disclosure controls.

## Split views (`split-views`)
Relevância: **baixa**. No iPhone, em retrato, a HIG recomenda não usar split view. A Estela é só celular.

## Tab views (`tab-views`)
Relevância: **baixa**. Não existe no iOS, onde a HIG manda usar segmented control (que a Estela já tem). Princípio geral: abas controlam só o próprio painel, e o limite é de 6.

## Activity views (`activity-views`)
Relevância: **média**. Compartilhar notas, transações e respostas da Estela pela Web Share API.

Regras:
1. O botão Share (ícone de seta saindo da caixa, `square.and.arrow.up`) abre a folha de compartilhamento. Não crie caminho alternativo para a mesma coisa.
2. Não duplique ações do sistema. Se a ação for parecida, dê um título específico ("Imprimir transação").
3. Título de ação custom: um verbo ou frase verbal curta, sem nome da empresa ou do produto.
4. Ícone custom centralizado numa área de cerca de 70×70 px.
5. Mostre só atividades relevantes ao contexto.
6. Tarefa longa continua em segundo plano com status no app principal. Não notifique só porque terminou.

Ideias para a Estela:
- **Notas / resposta da Estela no chat**: botão Share com o ícone padrão, chamando `navigator.share()`. *Não feito (provável).*
- **Finanças > transação**: "Compartilhar comprovante" como ação no menu de contexto. *Não feito.*

## Buttons (`buttons`)
Relevância: **alta**. Todos os controles.

Regras:
1. Área de toque mínima de 44×44 pt e espaço visual entre botões.
2. Todo botão custom tem estado pressionado.
3. No máximo 1–2 botões proeminentes (com cor de acento) por view, para a ação mais provável.
4. Para destacar a opção preferida, mude o estilo, não o tamanho. Opções do mesmo conjunto têm o mesmo tamanho.
5. Não use, nos rótulos dos botões, cor parecida com a do conteúdo de fundo. Se o conteúdo for colorido, use rótulo monocromático.
6. Ícones familiares para ações familiares. Para texto, use verbo curto ("Adicionar ao carrinho").
7. Papéis: primário (cor de acento), cancelar, destrutivo (vermelho). Ação destrutiva nunca recebe o papel primário.
8. iOS: para ação que não conclui na hora, mostre um indicador de atividade dentro do botão e troque o rótulo ("Checkout" vira "Checking out…").

Ideias para a Estela:
- **Check amarelo das sheets / Enviar no chat / Sincronizar Google Calendar**: spinner dentro do botão com rótulo "Salvando…" ou "Sincronizando…" enquanto o Worker responde. *Provavelmente não feito.*
- Audite cada tela para ter no máximo 1–2 botões amarelos. Os demais ficam em capsule neutra. *Verificar.*
- **Delete**: nunca amarelo nem primário. Mantenha a linha vermelha no fim. *Já feito.*
- Estado pressionado em todos os botões custom. *Já feito (sink/grow).*

## Context menus (`context-menus`)
Relevância: **alta**. Long-press é o principal item pendente da lista.

Regras:
1. Inclua só os comandos mais prováveis no contexto. Poucos itens.
2. No máximo cerca de 3 grupos separados por divisores.
3. Submenus com no máximo 1 nível e título que antecipe o conteúdo.
4. Esconda itens indisponíveis em vez de esmaecê-los.
5. Os itens mais usados ficam mais perto do dedo. Inverta a ordem se o menu abrir acima do item.
6. Ações destrutivas ficam no fim, marcadas como destrutivas (texto vermelho).
7. Todo item do menu de contexto também precisa existir na interface principal.
8. Apoie o menu de forma consistente: se existe num tipo de item, deve existir em todos os análogos.
9. iOS: mostre uma prévia do item. Ao abrir, a tela atrás escurece, e o clip-path da prévia acompanha os cantos arredondados durante a animação.
10. Não ofereça menu de contexto e menu de edição no mesmo item. Título no menu só se esclarecer (ex.: "3 itens selecionados").

Ideias para a Estela:
- **Tarefas / Hábitos / Transações / Contas fixas / Notas / Eventos da Agenda / Decks**: long-press de cerca de 500 ms com `navigator.vibrate(10)`. Mostre a prévia do card com o fundo escurecido e um menu glass com até 3 grupos, por exemplo: Concluir/Editar/Adiar | Duplicar/Compartilhar | Excluir em #ff8a8a por último. *Não feito.*
- **Chat Estela (balões)**: menu de contexto com Copiar, Compartilhar e Tentar de novo. Como o balão tem menu de contexto, não use também a edit menu nativa nele: a seleção de texto fica dentro de "Selecionar texto". *Não feito.*
- Garanta que cada ação do menu também exista na sheet de detalhe (Editar, Excluir etc.). *Parcialmente feito (as sheets já têm Delete).*

## Dock menus (`dock-menus`)
Relevância: **nenhuma**. Só existe no macOS. O equivalente no iOS é Home Screen quick actions.

## Edit menus (`edit-menus`)
Relevância: **média**. Seleção e cópia de texto em Notas e no chat.

Regras:
1. Prefira o menu de edição do sistema e as interações conhecidas (tocar e segurar). Não invente gesto.
2. Mostre só comandos aplicáveis: sem Copiar sem seleção, sem Colar com área de transferência vazia.
3. Comandos custom vêm depois dos comandos do sistema do mesmo grupo, e são poucos.
4. Deixe copiar texto não editável (legenda, status), mas não rótulos de controles.
5. Suporte desfazer/refazer, já que o menu não pede confirmação.
6. Não crie controles redundantes que repetem Copiar, Colar etc.
7. Posicione o menu para não cobrir conteúdo importante.

Ideias para a Estela:
- **Chat Estela / Notas**: não bloqueie a seleção nativa do Android no texto de conteúdo, mas use `user-select: none` em rótulos de botão. *Verificar.*
- Toast de desfazer após ações de edição ou exclusão. *Já feito (undo toast).*

## Home Screen quick actions (`home-screen-quick-actions`)
Relevância: **alta**. O equivalente web são os `shortcuts` do manifest, que o Android mostra ao segurar o ícone da PWA.

Regras:
1. Crie ações para tarefas de alto valor. O usuário espera pelo menos uma, e o máximo é 4.
2. Título curto que diga o resultado ("Nova mensagem"). Subtítulo opcional para contexto.
3. Não ponha o nome do app nem informação supérflua no título. Evite truncamento.
4. Use ícone de interface familiar e monocromático. Nunca emoji.
5. Ações dinâmicas devem mudar de forma previsível.

Ideias para a Estela:
- **manifest.webmanifest `shortcuts`** com 4 itens: "Nova tarefa", "Novo gasto", "Falar com a Estela" (abre o composer, talvez já gravando voz) e "Hoje". Ícones SVG/PNG monocromáticos. *Não feito.*

## Menus (`menus`)
Relevância: **alta**. Vale para todos os menus que a Estela vai criar (contexto, "Mais", pull-down).

Regras:
1. Rótulos com verbo ("Editar", "Excluir"), sem artigos.
2. Reticências (…) quando a ação pede mais informação em outra view.
3. Itens importantes primeiro. Agrupe itens relacionados com separadores.
4. Ícones nos itens com parcimônia, e uniformes no grupo: todos com ícone ou nenhum.
5. Use submenu quando o mesmo termo se repete em mais de 2 itens (ex.: "Ordenar por"). Um único nível. Acima de cerca de 5 itens, considere outro menu.
6. Atributos ativos ganham checkmark. Itens alternáveis têm rótulo que muda ("Mostrar concluídas" / "Ocultar concluídas").
7. Menu com todos os itens indisponíveis continua abrível.
8. iOS: há três layouts. Small tem uma linha de 4 ícones sem rótulo no topo. Medium tem uma linha de 3 ícones com rótulo curto. Large, o padrão, é uma lista. Use medium para 3 ações frequentes (o Notes usa para Scan, Lock e Pin).

Ideias para a Estela:
- **Menu de contexto da tarefa**: layout medium com 3 botões no topo (Concluir, Adiar, Fixar) e a lista abaixo. *Não feito.*
- **Tarefas / Finanças**: "Ordenar por ▸ Data / Prioridade / Valor" num submenu com checkmark na opção ativa. *Não feito.*

## Ornaments (`ornaments`)
Relevância: **nenhuma**. Só existe no visionOS.

## Pop-up buttons (`pop-up-buttons`)
Relevância: **média**. Seleções únicas dentro das sheets.

Regras:
1. Lista plana de opções mutuamente exclusivas. Para ações, multisseleção ou submenu, use pull-down.
2. O padrão é a opção que a maioria quer. O botão mostra a seleção atual.
3. O rótulo permite prever as opções sem abrir.
4. Inclua uma opção "Personalizado…" para casos raros, com texto explicativo se precisar.

Ideias para a Estela:
- **Sheet de tarefa/evento > Repetir**: pop-up com "Nunca, Diário, Semanal, Mensal, Personalizado…", como no Calendar do iPhone. *Verificar (pode ser segmented ou linha de navegação hoje).*
- **Finanças > Categoria / Conta**: pop-up em vez de abrir outra tela, quando a lista for pequena. *Verificar.*

## Pull-down buttons (`pull-down-buttons`)
Relevância: **média**. Botão "Mais" e "+" com opções nos botões glass do topo.

Regras:
1. Itens diretamente ligados à ação do botão (ex.: "+" pergunta o que adicionar, "Ordenar" pergunta por qual atributo).
2. No mínimo 3 itens. Para 1–2, use botões ou switches.
3. Não esconda todas as ações principais da view num pull-down.
4. Ação destrutiva em vermelho, e pede confirmação numa action sheet.
5. Título do menu só se acrescentar sentido.
6. O botão "Mais" (reticências) economiza espaço, mas prejudica a descoberta. Equilibre.

Ideias para a Estela:
- **Botão glass "+" em Hoje**: pull-down com "Tarefa, Evento, Gasto, Nota". *Não feito (provável).*
- **Botão "Mais" no topo de Finanças/Notas**: Ordenar, Filtrar, Exportar. "Excluir tudo" fica em vermelho e abre confirmação. *Não feito.*

## The menu bar (`the-menu-bar`)
Relevância: **nenhuma**. Só existe no macOS e no iPadOS, e a Estela não tem barra de menus.

## Toolbars (`toolbars`)
Relevância: **alta**. Os botões glass do topo e a barra superior das sheets são toolbars.

Regras:
1. Título conciso, com menos de 15 caracteres. Nunca o nome do app como título.
2. Use os botões padrão Voltar e Fechar só com símbolo (chevron, X), sem o texto "Voltar" ou "Fechar".
3. Ação-chave (Concluído, Enviar) em estilo prominent. Só uma, no lado trailing.
4. Três zonas: leading (voltar e título), centro e trailing (ações importantes, busca, "Mais", primária). No máximo 3 grupos.
5. Prefira símbolos sem borda dentro da barra, sem ícones em círculos contornados.
6. Reduza fundos customizados e controles tingidos na toolbar. Use um efeito de borda de rolagem (scroll edge) para separar barra e conteúdo.
7. Não use, nos itens da barra, cor parecida com a do conteúdo. Se o conteúdo for colorido, use rótulos monocromáticos.
8. Separe com espaço fixo os botões de texto adjacentes a botões de símbolo, para não parecerem um só.
9. Raio dos componentes concêntrico com o raio da barra.
10. iOS: título grande que vira título padrão ao rolar e volta ao topo. Só o essencial na barra; o resto vai para "Mais".

Ideias para a Estela:
- **Topo de cada aba**: título grande ("Hoje", "Finanças") que colapsa para um título pequeno centralizado entre os botões glass ao rolar, com WAAPI e fade sob reduced motion. *Provavelmente não feito.*
- **Barra das sheets**: X glass à esquerda, título central e check amarelo único à direita. *Já feito.* Falta confirmar títulos com menos de 15 caracteres ("Nova transação" tem 14).
- Efeito de borda de rolagem (gradiente ou blur progressivo) sob os botões glass do topo, em vez de faixa sólida. *Verificar.*

## Path controls (`path-controls`)
Relevância: **nenhuma**. Só existe no macOS.

## Search fields (`search-fields`)
Relevância: **alta**. A busca em capsule já existe, e a página dá o comportamento.

Regras:
1. Placeholder diz o que é pesquisável ("Buscar tarefas e notas").
2. Busque enquanto a pessoa digita, refinando continuamente.
3. Antes de digitar, mostre buscas recentes ou sugestões.
4. Resultados mais relevantes primeiro, se possível agrupados por categoria.
5. Scope bar para categorias claras. Comece pelo escopo amplo e deixe estreitar.
6. Tokens para filtros comuns (ex.: uma pessoa, tipo "fotos"), combinados com sugestões para que sejam descobertos.
7. iOS: busca pode ser aba, toolbar (embaixo se houver espaço, em cima se o conteúdo de baixo for prioritário) ou campo inline. Inline fica acima da lista e pode fixar no topo ao rolar.
8. A aba de busca em estilo "botão" foca o campo e abre o teclado direto. Ao sair, volta para a aba anterior.

Ideias para a Estela:
- **Busca global (capsule)**: resultados enquanto digita, agrupados por Tarefas, Notas, Transações e Eventos, com scope bar em segmented "Tudo | Tarefas | Notas | Finanças" começando em "Tudo". *Parcial: capsule feita, comportamento a verificar.*
- Buscas recentes quando o campo está vazio. *Não feito (provável).*
- **Finanças**: tokens de filtro (categoria, mês) que aparecem como chips na capsule. *Não feito.*
- Campo de busca no rodapé, perto do polegar, se a tela não tiver o composer ou outra barra inferior. *Verificar.*

## Sidebars (`sidebars`)
Relevância: **baixa**. No iPhone a HIG manda considerar a tab bar primeiro. Sem aplicação direta; o princípio "no máximo 2 níveis de hierarquia" vale para organizar áreas.

## Tab bars (`tab-bars`)
Relevância: **alta**. A tab bar glass flutuante é o elemento central de navegação.

Regras:
1. Use a tab bar para navegar, nunca para ações (ações vão para a toolbar).
2. Mantenha a barra visível ao navegar entre seções. Ela só some sob um modal.
3. Prefira poucas abas e evite overflow de "Mais".
4. Não desabilite nem esconda abas. Se a seção estiver vazia, explique o motivo dentro dela.
5. Rótulo em cada aba, de preferência uma palavra. Ícones preenchidos (filled).
6. Badge vermelho com número ou "!" só para informação crítica.
7. Não use, nos rótulos da barra, cor parecida com a do conteúdo. Use monocromático ou um acento bem diferenciado.
8. iOS: flutua sobre o conteúdo em Liquid Glass. Pode minimizar ao rolar para baixo, com um acessório (como o MiniPlayer) ficando inline, e volta ao tocar numa aba ou rolar ao topo.
9. Pode haver uma aba de busca dedicada no fim. iPad: com personalização, a HIG recomenda 5 ou menos abas por padrão.

Ideias para a Estela:
- **Tab bar**: com 9 áreas, fixe no máximo cerca de 5 (ex.: Hoje, Tarefas, Agenda, Finanças, Estela) e deixe as outras acessíveis por um hub, nunca por abas escondidas ou desabilitadas. *Verificar a contagem atual.*
- Badge #ff8a8a só para o crítico (conta fixa vencendo hoje, tarefa atrasada), nunca como contador genérico. *Não feito (provável).*
- **Minimizar ao rolar**: a barra que encolhe já está feita. Avalie um acessório inline (ex.: timer de estudo ou atalho do composer da Estela). *Parcial.*
- Ícone preenchido na aba ativa e contorno nas inativas, além do azul #2346af para seleção. *Verificar.*

## Token fields (`token-fields`)
Relevância: **baixa**. Só existe no macOS. O conceito de token aplicado à busca no iOS está coberto em Search fields.

---

## Top 10 do grupo (ordenado por impacto no uso diário)

1. **Menus de contexto por long-press** em Tarefas, Hábitos, Transações, Contas fixas, Notas, Eventos e Decks. Prévia do card com fundo escurecido, até 3 grupos, layout medium com 3 ações rápidas no topo, Excluir em #ff8a8a por último, itens indisponíveis ocultos e vibração curta. Toda ação também deve existir na sheet de detalhe. (context-menus, menus; não feito)
2. **Busca que responde enquanto se digita**, com resultados agrupados por área, buscas recentes com o campo vazio, scope "Tudo / Tarefas / Notas / Finanças" começando amplo, e o campo perto do polegar quando houver espaço. (search-fields; capsule feita, comportamento pendente)
3. **Atalhos no ícone da PWA** (`shortcuts` do manifest, até 4): Nova tarefa, Novo gasto, Falar com a Estela, Hoje. Títulos curtos, ícones monocromáticos, sem emoji. (home-screen-quick-actions; não feito)
4. **Gráficos de Finanças e Hábitos**: título-resumo com a conclusão, barras com base 0, ticks redondos, eixo Y trailing, scrub na área inteira, separadores em barras empilhadas, nada dependente só de cor, aria-labels com data por extenso. (charts; não feito)
5. **Tab bar disciplinada**: no máximo cerca de 5 abas fixas, uma palavra por rótulo, ícone preenchido na ativa, nunca esconder ou desabilitar abas, badge #ff8a8a só para o crítico (conta vencendo, tarefa atrasada). (tab-bars; parcial)
6. **Botões com estado de carregamento**: spinner dentro do check amarelo, do Enviar do chat e do Sincronizar, com rótulo "Salvando…"/"Sincronizando…". No máximo 1–2 botões amarelos por tela. (buttons; não feito)
7. **Título grande que colapsa ao rolar** no topo de cada aba, título com menos de 15 caracteres, efeito de borda de rolagem sob os botões glass, Voltar/Fechar só com símbolo. (toolbars; provavelmente não feito)
8. **Botão "+" e "Mais" como pull-down**: em Hoje, "+" pergunta Tarefa/Evento/Gasto/Nota. "Mais" traz Ordenar por (submenu com checkmark), Filtrar e Exportar, com pelo menos 3 itens e destrutivo confirmado. (pull-down-buttons, menus; não feito)
9. **Listas e formulários mais iOS**: checkmark amarelo na opção escolhida, chevron para entrar em detalhes, pop-up para Repetir/Categoria com opção "Personalizado…", "Mais opções" recolhível nas sheets, reordenar por arrastar, inserção e remoção animadas sem saltos de layout. (lists-and-tables, pop-up-buttons, disclosure-controls, collections; parcial)
10. **Legibilidade sobre o wallpaper e texto copiável**: scrim ou material sob qualquer texto fora dos cards, 4 níveis de cor de texto, respostas da Estela e mensagens de erro selecionáveis, Compartilhar via `navigator.share()` com o ícone padrão. (image-views, labels, text-views, edit-menus, activity-views; parcial)


# Anexo: Componentes, parte 2 e entradas

# Resumo HIG — Grupo D_componentes2 (foco: Estela)

46 páginas lidas por completo. Medidas em pt da Apple: no PWA, considere 1 pt ≈ 1 CSS px.
Legenda das ideias: **[feito]** já existe na Estela, **[parcial]** existe em parte, **[novo]** não existe.

---

## Action sheets (`action-sheets`)
Relevância: **alta**. É o padrão do iPhone para escolhas ligadas a uma ação que a própria pessoa iniciou, como descartar uma edição.
**Regras**
1. Use action sheet, e não alert, para oferecer escolhas ligadas a uma ação intencional. Exemplo do Mail: apagar ou salvar o rascunho.
2. No iOS, prefira action sheet a menu quando as escolhas surgem de uma ação. O menu é para quando a pessoa pede para abri-lo.
3. Use com moderação, porque interrompe a tarefa.
4. O título deve caber em 1 linha. Inclua mensagem só quando for necessária.
5. Coloque o botão Cancelar **embaixo**.
6. Ações destrutivas usam o estilo destrutivo e ficam **no topo**.
7. A action sheet não deve rolar: poucos botões.

**Ideias para a Estela**
- Ao fechar um bottom sheet de edição com alterações não salvas (pelo X ou arrastando para baixo), mostrar uma action sheet: "Descartar alterações" em #ff8a8a no topo, "Continuar editando" e "Cancelar" embaixo. **[novo]**
- Em "Apagar" de itens com dependências, como um baralho do Estudos com cartões, usar action sheet com 2 ou 3 escolhas: "Apagar baralho e cartões" / "Cancelar". **[novo]**

## Alerts (`alerts`)
Relevância: **alta**. Define quando interromper com confirmação, e a Estela já tem toast de desfazer.
**Regras**
1. Título, texto opcional e **no máximo 3 botões**.
2. O título deve ter **no máximo 2 linhas**. Nada de "Erro" ou "Erro 329347".
3. Não use alert só para informar. Mostre a informação no contexto, como o indicador de servidor offline do Mail.
4. **Não use alert para ações comuns que podem ser desfeitas**, mesmo destrutivas. Reserve o alert para ações destrutivas raras e irreversíveis.
5. Não mostre alert na abertura do app. Para falta de rede, use dados em cache e um rótulo discreto.
6. Botões com 1 ou 2 palavras e verbo ("Apagar", "Limpar"). Evite "OK", exceto em alert só informativo, e evite "Sim" e "Não". O botão de cancelar sempre se chama "Cancelar".
7. O botão mais provável fica à direita (trailing) numa linha, ou no topo de uma pilha. Cancelar fica à esquerda ou embaixo, e nunca é o botão padrão.
8. O estilo destrutivo é para ações destrutivas que a pessoa **não** escolheu deliberadamente. Se houver ação destrutiva, inclua Cancelar.
9. Evite alert com rolagem.

**Ideias para a Estela**
- Exclusões comuns (tarefa, transação, nota, hábito) seguem **sem** alert, só com o toast de desfazer. **[feito]**. Verificar se todas as telas seguem isso.
- Alert só para ações irreversíveis e raras: limpar histórico do chat, desconectar o Google Calendar, apagar tudo. Botão com verbo ("Apagar histórico") mais "Cancelar". **[novo]**
- Problemas na abertura (offline, sync do Google falhou) aparecem como rótulo discreto no Hoje ou na Agenda, sem alert. **[parcial]**

## Page controls (`page-controls`)
Relevância: **média**. Serve para carrosséis paginados, como cartões do ZZZ ou destaques do Hoje.
**Regras**
1. Use só para uma lista ordenada e plana de páginas. Não serve para hierarquia.
2. Centralize horizontalmente, perto da base da view.
3. **No máximo cerca de 10 pontos.** Acima disso, use grade.
4. No máximo 2 tipos de imagem de indicador, por exemplo um ícone especial mais pontos.
5. Não colora os indicadores manualmente: deixe o contraste atual × inativo.
6. Toque anima a transição. Durante o scrub (arrastar), não anime cada página.
7. Com paginação, não mostre também a barra de rolagem no mesmo eixo.

**Ideias para a Estela**
- Em carrosséis horizontais (ZZZ, ou um carrossel de baralhos no Estudos), usar pontos centralizados embaixo, limitar a cerca de 10 e esconder a scrollbar horizontal. **[novo]**

## Panels (`panels`)
Relevância: **nenhuma**. Componente exclusivo do macOS.

## Popovers (`popovers`)
Relevância: **baixa**. No iPhone (tela compacta), a regra é **não** usar popover: use sheet. A Estela já usa bottom sheets.

## Scroll views (`scroll-views`)
Relevância: **alta**. A navegação flutuante em vidro da Estela fica sobre conteúdo que rola.
**Regras**
1. Mantenha a rolagem elástica padrão se fizer rolagem customizada.
2. Deixe claro que há mais conteúdo, por exemplo com conteúdo parcial aparecendo na borda.
3. **Não aninhe scroll views com a mesma orientação.** Horizontal dentro de vertical é permitido.
4. Rolagem automática só o necessário para manter o contexto. Por exemplo, levar o campo focado ou o resultado de busca para a área visível.
5. Use o scroll edge effect **apenas** atrás de elementos flutuantes. Ele não é decorativo e não deve escurecer como overlay.
6. **Um scroll edge effect por view.** Prefira o estilo automático. Se usar o estilo "soft", teste a legibilidade.
7. Com zoom, defina escala mínima e máxima.

**Ideias para a Estela**
- Aplicar um desfoque de borda suave apenas sob os botões circulares de vidro do topo e sob a tab bar e o composer flutuantes, um por tela. Hoje o conteúdo usa material borrado, mas é preciso conferir se há efeito de borda duplicado. **[parcial]**
- Em listas horizontais do Hoje, Estudos e ZZZ, deixar o próximo card aparecendo parcialmente (peek). **[novo]**
- Auditar se há rolagem vertical dentro de bottom sheet que também rola verticalmente, como lista longa dentro do sheet de transação. **[novo]**

## Sheets (`sheets`)
Relevância: **alta**. É o componente central de criação e edição na Estela.
**Regras**
1. **Um sheet por vez.** Se uma ação dentro do sheet abre outro, feche o primeiro antes.
2. Num sheet de uma etapa, Cancelar fica à esquerda (leading) e Concluir à direita (trailing).
3. Concluir sempre vem acompanhado de Cancelar ou Voltar. **Nunca mostre Cancelar, Concluir e Voltar juntos.**
4. Fluxo multi-etapas: na 1ª etapa, Cancelar à esquerda e Concluir inativo. Nas etapas seguintes, Voltar à esquerda.
5. Há dois detents: large (cheio) e medium (cerca de **metade** da altura). Use medium para divulgação progressiva. Composição longa fica só em large, como no Mail e no Messages.
6. Sheet redimensionável tem grabber, e **tocar no grabber alterna entre os detents**.
7. **Arrastar para baixo fecha o sheet.** Se houver alterações não salvas, confirme com action sheet.
8. Para fluxos longos ou complexos, como edição de mídia ou várias etapas, prefira modal em tela cheia.

**Ideias para a Estela**
- Top bar com X de vidro à esquerda e check amarelo à direita, que corresponde a Cancelar/Concluir. **[feito]**
- Swipe-down com confirmação quando há edição pendente. **[novo/parcial]** O gesto pode existir, mas a confirmação não.
- Medium detent para criação rápida (nova tarefa, novo gasto) e expansão para large ao rolar ou ao tocar no grabber. **[parcial]**
- Em formulários multi-etapas, como importação de extrato ou criação de baralho, trocar o X por "Voltar" a partir da 2ª etapa. **[novo]**

## Windows (`windows`)
Relevância: **nenhuma**. Recurso sem suporte no iOS: é de iPadOS, macOS e visionOS.

## Color wells (`color-wells`)
Relevância: **baixa**. Só importa se a Estela permitir escolher cor de categoria. Mesmo assim, a paleta é fixa.

## Combo boxes (`combo-boxes`)
Relevância: **nenhuma**. Componente exclusivo do macOS.

## Digit entry views (`digit-entry-views`)
Relevância: **nenhuma**. Componente exclusivo do tvOS.

## Image wells (`image-wells`)
Relevância: **nenhuma**. Componente exclusivo do macOS.

## Pickers (`pickers`)
Relevância: **alta**. Usado em datas e horas de Tarefas, Agenda, Hábitos e Finanças.
**Regras**
1. Picker é para listas médias a longas. Para lista curta, use botão pull-down (menu). Para lista enorme, use lista ou tabela.
2. Valores previsíveis e ordenados logicamente.
3. **Não troque de tela para mostrar o picker.** Mostre no contexto, perto do campo.
4. Minutos: por padrão são 60 valores (0 a 59). Use intervalos que dividam 60, por exemplo **0, 15, 30, 45**.
5. O date picker compacto mostra o valor na cor de destaque e abre o editor de calendário e hora.
6. O modo timer vai até **23 h 59 min**.

**Ideias para a Estela**
- Horários de evento e tarefa com intervalo de 5 ou 15 minutos, em linha dentro do sheet, como uma linha do formulário agrupado que expande. **[parcial]**
- Valor de data e hora exibido em amarelo #ffcf45 (cor de ação) na linha do formulário, abrindo o calendário em linha. **[novo]**
- Listas curtas (categoria de gasto, prioridade) em menu, não em roda. **[novo]**

## Segmented controls (`segmented-controls`)
Relevância: **alta**. A Estela já usa segmented controls.
**Regras**
1. No máximo **cerca de 5 segmentos no iPhone**.
2. Segmentos de largura igual e conteúdo de tamanho parecido.
3. Use só texto ou só ícone, sem misturar no mesmo controle.
4. Rótulos com substantivos, sem texto introdutório.
5. Não misture segmentos de ação com segmentos de seleção.
6. Serve para alternar subviews relacionadas, como Evento/Lembrete no Calendário. Para seções separadas do app, use a tab bar.

**Ideias para a Estela**
- Auditar Finanças (Despesa/Receita, Mês/Ano) e Agenda (Dia/Semana/Mês): no máximo 5 segmentos, larguras iguais, sem ícone misturado com texto. **[feito/verificar]**

## Sliders (`sliders`)
Relevância: **média**. Pouco uso hoje, mas útil em metas e preferências.
**Regras**
1. Mínimo à esquerda (leading) e máximo à direita (trailing). Na vertical, mínimo embaixo.
2. Para faixas amplas, combine com campo de texto e stepper.
3. A trilha se preenche do mínimo até o polegar.
4. Ícones nas pontas podem ilustrar o mínimo e o máximo.
5. No iOS, não use slider para volume de áudio.

**Ideias para a Estela**
- Se houver ajuste de meta (por exemplo, limite de orçamento ou cartões por dia), mostrar o valor numérico tabular ao lado e preencher a trilha com gelo #80cbeb. **[novo]**

## Steppers (`steppers`)
Relevância: **média**. Útil em Hábitos (meta diária) e Estudos (cartões novos por dia).
**Regras**
1. O stepper não exibe valor: deixe óbvio qual valor está sendo alterado, com um campo ao lado.
2. Para mudanças grandes, combine com campo de texto.

**Ideias para a Estela**
- Meta de repetições do hábito: linha do formulário com o valor em Geist tabular e stepper −/+ de 44 px. Tocar no número abre teclado numérico. **[novo]**

## Text fields (`text-fields`)
Relevância: **alta**. É a entrada de dados em todos os formulários.
**Regras**
1. Text field é para pouco texto. Texto longo vai em text view, como as Notas.
2. Placeholder como dica, e um **rótulo separado** porque o placeholder some ao digitar.
3. Largura do campo proporcional ao texto esperado. Campos empilhados com espaçamento e larguras consistentes.
4. Valide no momento certo: e-mail ao sair do campo; nome de usuário e senha antes de sair.
5. Use formatador numérico (decimais, moeda) e respeite o locale.
6. Mostre o teclado adequado ao tipo de conteúdo.
7. No iOS, botão **Limpar à direita (trailing)**. Ícone à esquerda indica o propósito, e à direita ficam funções extras.
8. Use campo seguro para dados sensíveis.

**Ideias para a Estela**
- Valor em Finanças: `inputmode="decimal"`, formatação BRL via `Intl.NumberFormat('pt-BR')` e números tabulares. **[parcial]**
- Botão de limpar (X) no fim dos campos de título e da busca em cápsula. **[parcial]** A busca provavelmente já tem.
- Validar o valor da transação ao sair do campo, com mensagem em linha e não em alert. **[novo]**

## Toggles (`toggles`)
Relevância: **alta**. A Estela tem switches no tamanho do iOS.
**Regras**
1. Use switch **apenas dentro de uma linha de lista**. Nesse caso não precisa de rótulo extra.
2. Fora de listas, use um **botão que se comporta como toggle**, com o fundo mudando conforme o estado. Exemplo: o filtro do Telefone com destaque azul.
3. O botão-toggle dispensa rótulo explicativo: o ícone mais o fundo bastam.
4. A diferença entre estados deve ser óbvia e **não depender só de cor**.
5. A cor do switch pode ser a cor de destaque do app, com contraste suficiente em relação ao estado desligado. O padrão da Apple é verde, que a Estela proíbe.

**Ideias para a Estela**
- Switch ligado com cor de marca (amarelo ou azul) em vez de verde, com bom contraste em relação ao trilho desligado. **[feito/verificar]**
- Filtros fora de lista (por exemplo "Só pendentes" em Tarefas ou "Só fixas" em Finanças) como botão-ícone que ganha fundo azul #2346af quando ativo, sem switch solto. **[novo]**

## Virtual keyboards (`virtual-keyboards`)
Relevância: **alta**. O chat e os formulários dependem do teclado do Android.
**Regras**
1. Escolha o tipo de teclado pelo conteúdo: decimal pad, e-mail, URL, web search e outros.
2. Personalize a tecla Return quando isso esclarecer a ação, como a tecla Buscar.
3. **Mantenha a interface importante visível acima do teclado.** Campo e botão não podem ficar cobertos (keyboard layout guide).
4. Controles extras acima do teclado devem ser relevantes à tarefa. Se o resto do app usa Liquid Glass, a barra acima do teclado também usa vidro.
5. Uma view de entrada customizada precisa fazer sentido e manter o som de tecla padrão.

**Ideias para a Estela**
- Composer flutuante do chat sempre acima do teclado, via `VisualViewport` ou `interactive-widget=resizes-content`. Check do sheet e último campo nunca cobertos. **[parcial]**
- `enterkeyhint`: "send" no chat, "search" na busca, "done" ou "next" nos formulários. **[novo]**
- Barra de vidro acima do teclado nas Notas, com atalhos de formatação e checklist. **[novo]**

## Activity rings (`activity-rings`)
Relevância: **baixa**. Só vale como restrição: se Hábitos usar anéis, eles não podem imitar os anéis Mover/Exercitar/Ficar em Pé da Apple. Use padding, rótulos e cor para diferenciar.

## Gauges (`gauges`)
Relevância: **média**. Serve para orçamento do mês em Finanças e progresso de hábitos.
**Regras**
1. Rótulos curtos para o **valor atual e as duas pontas** da faixa. O VoiceOver lê esses rótulos.
2. Use o estilo capacity (preenchimento até o valor) ou indicador (marcador no ponto).
3. Um gradiente pode comunicar o propósito.
4. No macOS: pode-se mudar a cor de preenchimento em níveis significativos (muito baixo, muito alto).
5. Faixas grandes pedem o estilo contínuo em vez de segmentos discretos.

**Ideias para a Estela**
- Gauge de orçamento mensal em Finanças: trilha preenchida em gelo #80cbeb, rótulos "R$ 0" e "R$ limite" e o valor atual. Ao estourar o limite, preencher com #ff8a8a e incluir o texto "acima do limite", para não depender só da cor. **[novo]**

## Progress indicators (`progress-indicators`)
Relevância: **alta**. Cobre respostas da IA, uploads, sync do Google e pull-to-refresh.
**Regras**
1. Prefira indicador **determinado** quando possível. Troque de indeterminado para determinado assim que souber a duração.
2. Avanço honesto e regular. Não mostre 90% em 5 segundos e os 10% finais em 5 minutos.
3. Mantenha o indicador em movimento. Se travar, explique o problema e o que fazer.
4. **Não troque de spinner para barra** ou vice-versa.
5. Descrição opcional precisa e curta. Evite "Carregando…" ou "Autenticando…".
6. Coloque o indicador sempre no mesmo lugar.
7. Ofereça **Cancelar** quando possível, e Pausar se cancelar fizer perder progresso. Avise com alert se cancelar perde trabalho.
8. Atualize automaticamente. O pull-to-refresh é extra, e seu título informa algo útil, como a última atualização, e não como usar o gesto.

**Ideias para a Estela**
- Upload de anexo no chat com barra determinada em gelo #80cbeb e botão cancelar. **[novo]**
- Pull-to-refresh na Agenda com o texto "Atualizado às 14:32". Sync automático em segundo plano. **[novo]**
- Indicador de "Estela digitando" sempre no mesmo lugar (bolha no fim da conversa), com botão Parar. **[parcial]**

## Rating indicators (`rating-indicators`)
Relevância: **nenhuma**. Componente exclusivo do macOS.

## App Shortcuts (`app-shortcuts`)
Relevância: **média**. No PWA Android, o equivalente é `shortcuts` no manifest, que aparece ao pressionar e segurar o ícone.
**Regras**
1. Ofereça atalhos para as tarefas **mais comuns e importantes**, de preferência concluíveis sem sair do contexto.
2. Até **10** App Shortcuts por app.
3. **Ordene por importância.** Depois o sistema prioriza os mais usados.
4. Um parâmetro opcional no máximo, com valores previsíveis. Peça o que faltar num passo seguinte.
5. Torne os atalhos descobríveis com dicas ocasionais no app.
6. Respostas: snippet para resultado ou confirmação, Live Activity para algo que muda ao longo do tempo.

**Ideias para a Estela**
- Manifest `shortcuts`: "Nova tarefa", "Registrar gasto", "Falar com Estela" e "Hábitos de hoje", nessa ordem. Cada um abre o sheet ou a tela certa via URL. **[novo]**

## Complications (`complications`)
Relevância: **nenhuma**. É exclusivo do watchOS e a Estela não tem relógio.

## Controls (`controls`)
Relevância: **baixa**. Central de Controle e Lock Screen são iOS-only, sem equivalente no PWA. Princípio aproveitável: toggles com símbolo para cada estado e estado sempre atualizado.

## Live Activities (`live-activities`)
Relevância: **média**. Não existe no PWA Android, mas os princípios valem para um card "em andamento" no Hoje e para notificações atualizáveis.
**Regras**
1. Use para tarefas com começo e fim definidos, de **até 8 horas**.
2. Mostre só o essencial para uma olhada rápida. Tocar abre o app **no local certo** (deep link).
3. Sem anúncios. Esconda dados sensíveis, mostrando um resumo inócuo.
4. Texto grande e de peso **médio ou mais forte**.
5. Animações de no máximo **2 s**. Anime mudanças de layout preservando os elementos existentes.
6. Atualize **só quando houver conteúdo novo**. Alerte só em atualizações essenciais e não duplique com push.
7. Encerre imediatamente ao terminar. Um tempo de dispensa de **15 a 30 min** costuma bastar.
8. Margem padrão na Lock Screen de **14 pt**. Largura limitada cabe num círculo de **28 pt**.
9. No máximo 1 elemento interativo, e só para o essencial (pausar ou retomar).

**Ideias para a Estela**
- Card "Agora" no topo do Hoje para sessão de estudo ou evento em andamento: contagem regressiva com números tabulares, 1 botão (Pausar ou Concluir), desaparecendo de 15 a 30 min após o fim. **[novo]**
- Notificação de evento iminente que se atualiza com a mesma `tag` em vez de criar várias. **[novo]**

## Notifications (`notifications`)
Relevância: **alta**. Polimento de notificações está pendente na Estela.
**Regras**
1. Conteúdo conciso e de alto valor. **Não envie várias notificações sobre a mesma coisa.**
2. Não use notificação para dizer à pessoa o que fazer no app. Use ações de notificação.
3. Erros vão em alert, não em notificação.
4. Com o app em primeiro plano, mostre a informação de forma discreta no próprio app.
5. **Nada de dado sensível ou pessoal** na notificação.
6. Título curto com informação útil (nome do evento). Não inclua o nome do app, que o sistema já mostra.
7. Corpo em frases completas, sem truncar manualmente. Inclua texto genérico para quando a prévia está oculta ("Lembrete", "Novo comentário").
8. **Até 4 ações**, curtas e com verbo. Não inclua ação que só "abre o app". Prefira ações não destrutivas.
9. O badge serve **só para a contagem de não lidas**. Mantenha atualizado e não imite badges com elementos próprios.
10. Som curto e distinto, mas nunca como única via de informação.

**Ideias para a Estela**
- Lembretes de tarefa e evento com título igual ao nome do item e ações "Concluir" e "Adiar 15 min", dentro do limite de ações do Chrome Android (`Notification.maxActions`). **[novo]**
- Valores de Finanças **não** aparecem na notificação ("Conta fixa vence hoje" em vez de "Aluguel R$ 2.300"). **[novo]**
- Com o app aberto, a nova resposta da Estela ou o novo lembrete entra na interface sem notificação do sistema. **[novo]**
- Usar `tag` e `renotify` para não empilhar notificações duplicadas. **[novo]**

## Snippets (`snippets`)
Relevância: **média**. Siri é exclusivo do iOS, mas o padrão de resultado ou confirmação serve direto para as respostas da Estela (IA) que criam itens.
**Regras**
1. Há dois tipos: **confirmação**, com Cancelar secundário e um botão primário rotulado, e **resultado**, com um único botão Concluir.
2. O primário tem rótulo descritivo ("Pedir"), não "OK" nem "Continuar".
3. A view customizada tem **no máximo 400 pt** de altura. Para mais detalhes, use deep link para o app.
4. Garanta contraste e margens consistentes nas aparências clara e escura.
5. Comunique visualmente. Não repita no card o texto do diálogo falado.

**Ideias para a Estela**
- Quando a Estela propõe criar tarefa, evento ou gasto, mostrar um card de confirmação no chat com os campos, "Cancelar" e um botão amarelo com verbo ("Criar tarefa"). Depois, um card de resultado compacto com link para o item. Altura até cerca de 400 px. **[novo]**
- A mensagem de texto da IA não repete o que o card já mostra. **[novo]**

## Status bars (`status-bars`)
Relevância: **média**. O PWA desenha atrás da barra de status (wallpaper e safe-area).
**Regras**
1. Deixe o conteúdo sob a barra de status desfocado, via scroll edge effect, para manter a legibilidade e não sugerir interatividade.
2. Pode esconder a barra **temporariamente** em mídia em tela cheia.
3. Não esconda permanentemente. Um gesto simples, como um toque, a traz de volta.

**Ideias para a Estela**
- Faixa de desfoque sob `env(safe-area-inset-top)` quando o conteúdo rola por baixo, com `theme-color` coerente com o navy. **[parcial]**
- Visualizador de wallpaper ou anexo em tela cheia: esconder o cromo e mostrá-lo de novo com 1 toque. **[novo]**

## Top Shelf (`top-shelf`)
Relevância: **nenhuma**. Componente exclusivo do tvOS.

## Watch faces (`watch-faces`)
Relevância: **nenhuma**. Componente exclusivo do watchOS.

## Widgets (`widgets`)
Relevância: **média**. PWA no Android não tem widgets nativos, mas as regras servem para os cards de resumo do Hoje.
**Regras**
1. Ideia simples ligada ao propósito principal. Conteúdo dinâmico que muda ao longo do dia.
2. Densidade equilibrada: essencial de relance e detalhes numa olhada mais longa.
3. Margens padrão de **16 pt**, ou **11 pt** em agrupamentos mais apertados. Cantos internos concêntricos ao container.
4. Texto com **no mínimo 11 pt**. Não rasterize texto.
5. Animações de atualização de **até 2 s**.
6. Se a pessoa olha mais vezes do que o conteúdo atualiza, mostre "atualizado há…".
7. Placeholder com formas semiopacas: retângulos de larguras variadas para linhas e círculos para ícones.
8. Tocar abre **o local exato** no app. Alvos de toque sem risco de toque acidental.
9. Não dependa só de cor para transmitir significado.
10. Não imite a aparência de widget dentro do app se o elemento não se comportar como widget.

**Ideias para a Estela**
- Cards do Hoje (próximo evento, saldo do mês, hábitos pendentes) com margem interna de 16 px, texto ≥ 11 px e toque com deep link para o item. **[parcial]**
- Skeleton com barras semiopacas enquanto carrega o Google Calendar e Finanças, sem spinner central. **[novo]**
- "Atualizado às 09:12" discreto no card de agenda sincronizada. **[novo]**

## Action button (`action-button`)
Relevância: **baixa**. É hardware do iPhone. A regra de rótulo serve para os atalhos do manifest: até 3 palavras, começando com verbo no presente ("Registrar gasto").

## Apple Pencil and Scribble (`apple-pencil-and-scribble`)
Relevância: **nenhuma**. Recurso exclusivo do iPad.

## Camera Control (`camera-control`)
Relevância: **nenhuma**. É hardware do iPhone 16 e a Estela não tem câmera própria.

## Digital Crown (`digital-crown`)
Relevância: **nenhuma**. Recurso de Apple Watch e Vision Pro.

## Eyes (`eyes`)
Relevância: **nenhuma**. Recurso exclusivo do visionOS.

## Focus and selection (`focus-and-selection`)
Relevância: **baixa**. Não há suporte no iOS. Só importa para uso com teclado no desktop: anel de foco em campos e destaque de linha inteira em listas.

## Game controls (`game-controls`)
Relevância: **média**. Sem foco em jogo, mas traz números de alvo de toque e feedback de pressão.
**Regras**
1. Controles frequentes com **no mínimo 44×44 pt**. Secundários, como menus, com **no mínimo 28×28 pt**.
2. O estado de pressão deve ser visível **mesmo com o dedo cobrindo o controle**, idealmente com som e háptico.
3. Use símbolos que comuniquem a ação, e não formas abstratas.
4. Esconda controles quando a ação não estiver disponível ou relevante.
5. Combine variações num só controle: toque e toque-e-segure.

**Ideias para a Estela**
- Feedback de pressão que ultrapassa a borda do dedo (o vidro cresce). **[feito]** Ponto de atenção: o exemplo da Apple usa glow, que a Estela proíbe, então manter escala e opacidade.
- Adicionar `navigator.vibrate` curto no press de ações principais, como concluir tarefa ou enviar mensagem. **[novo]**

## Gestures (`gestures`)
Relevância: **alta**. Swipe actions e long-press ainda não existem na Estela.
**Regras**
1. Gestos padrão: **tocar** ativa ou seleciona, **deslizar (swipe) revela ações** e controles, dispensa views e rola, **tocar e segurar revela controles ou funções extras**, **toque duplo** dá zoom.
2. Não use gesto familiar para ação exclusiva do app, nem gesto novo para ação padrão.
3. Dê feedback imediato durante o gesto, comunicando quanto movimento falta para completar.
4. **Indique quando um gesto não está disponível**, por exemplo um item travado ou um botão inativo claramente distinto.
5. Gestos customizados devem ser descobríveis, fáceis, distintos e **nunca a única forma** de executar algo importante.
6. Atalhos por gesto complementam, sem substituir. Exemplo: o botão Voltar continua junto do swipe da borda.
7. Não conflite com gestos do sistema, como o voltar por borda do Android.
8. iOS: deslizar com 3 dedos desfaz e refaz, e sacudir desfaz.
9. Ofereça mais de uma forma de interagir, por acessibilidade.

**Ideias para a Estela**
- Swipe em linhas de Tarefas (concluir), Finanças (apagar em #ff8a8a) e Notas (fixar), com feedback progressivo e a mesma ação também disponível no sheet ou num menu. **[novo]**
- Long-press em linhas e cards abre o menu de contexto (Editar, Duplicar, Mover, Apagar). **[novo]**
- Swipes horizontais afastados da borda para não brigar com o voltar do Android. **[novo]**
- Estado inativo claro em botões e itens bloqueados, como baralho sem cartões. **[parcial]**

## Gyroscope and accelerometer (`gyro-and-accelerometer`)
Relevância: **baixa**. Não use sensores de movimento para manipular a interface fora de jogos. Isso desaconselha parallax do wallpaper por giroscópio. Qualquer uso exige texto explicando a permissão.

## Keyboards (`keyboards`)
Relevância: **baixa**. Teclado físico não é o uso de Artur. Se houver uso no desktop: respeitar atalhos padrão (Esc cancela, ⌘/Ctrl-Z desfaz) e criar atalhos próprios só para os comandos mais frequentes.

## Nearby interactions (`nearby-interactions`)
Relevância: **nenhuma**. Recurso de UWB de dispositivos Apple.

## Pointing devices (`pointing-devices`)
Relevância: **baixa**. É de iPad e Mac. Princípio útil: ampliar a área de clique sem aumentar o controle, com cerca de 12 pt de padding em elementos com bezel e 24 pt sem bezel, e áreas contíguas entre botões vizinhos de uma barra.

## Remotes (`remotes`)
Relevância: **nenhuma**. Siri Remote do tvOS.

---

## Top 10 do grupo
Ordenado por impacto no uso diário da Estela.

1. **Swipe actions e long-press nas listas** (gestures). Swipe para concluir, apagar ou fixar em Tarefas, Finanças e Notas, com feedback progressivo. Long-press abre o menu de contexto. Ambos têm alternativa visível e ficam longe da borda do voltar do Android. **[novo]**
2. **Teclado nunca cobre o que importa** (virtual-keyboards, text-fields). Composer do chat e check dos sheets acima do teclado via `VisualViewport` ou `interactive-widget`. Usar `inputmode="decimal"` em valores e `enterkeyhint` com send, search e done. **[parcial]**
3. **Fechar sheet com segurança** (sheets, action-sheets). Arrastar para baixo fecha, mas com edição pendente aparece uma action sheet com "Descartar alterações" no topo em #ff8a8a e Cancelar embaixo. Um sheet por vez e medium detent na criação rápida. **[parcial]**
4. **Notificações de qualidade** (notifications). Título com o nome do item, sem nome do app, ações "Concluir" e "Adiar", sem valores financeiros, sem duplicatas (`tag`), texto genérico para prévia oculta e nada de notificação com o app em uso. **[novo]**
5. **Cards de confirmação e resultado no chat da Estela** (snippets). A IA propõe um item num card com "Cancelar" e um botão amarelo com verbo, e depois mostra um card de resultado com link. Altura ≤ ~400 px e sem repetir o texto. **[novo]**
6. **Confirmações destrutivas corretas** (alerts). Nada de alert em exclusões comuns, que mantêm o toast de desfazer. Alert só em ações raras e irreversíveis, com no máximo 3 botões, título de até 2 linhas, verbo em vez de "OK" e "Cancelar". Nada de alert na abertura. **[parcial]**
7. **Progresso honesto e sync visível** (progress-indicators, widgets). Barra determinada em gelo nos uploads, com Cancelar. "Atualizado às hh:mm" na Agenda. Skeletons em vez de spinner e sem "Carregando…". **[novo]**
8. **Pickers de data e hora no contexto** (pickers). Em linha dentro do sheet, minutos em passos de 5 ou 15, valor em amarelo e menu para listas curtas. **[parcial]**
9. **Atalhos do ícone do app** (app-shortcuts, action-button). Manifest `shortcuts` ordenados por importância: "Nova tarefa", "Registrar gasto", "Falar com Estela". Rótulos de até 3 palavras começando com verbo. **[novo]**
10. **Bordas de rolagem e barra de status** (scroll-views, status-bars). Um único scroll edge effect sob os elementos flutuantes e a status bar, sem scroll aninhado no mesmo eixo, e conteúdo parcial aparecendo nos carrosséis. **[parcial]**


# Anexo: Tecnologias

# Grupo E_tecnologias — resumo HIG aplicado à Estela

29 páginas lidas por completo. Ignorei as seções de macOS, tvOS, visionOS, watchOS e jogos, salvo quando traziam um princípio geral. Onde a regra é da Apple e a adaptação é para web/Android (ex.: VoiceOver → leitor de tela/ARIA/TalkBack), isso está indicado.

---

## AirPlay (`airplay`)
Relevância: baixa. A Estela não transmite mídia. Vale só um princípio para as mensagens de voz do chat: não interromper o áudio de outro app, a menos que o conteúdo seja imersivo, e manter o resto do app usável durante a reprodução.

## Always On (`always-on`)
Relevância: média. O Android não tem o Always On do iPhone, mas os princípios valem para widgets, notificações e tela bloqueada, que ainda faltam.

Regras:
- Ocultar informação sensível (o exemplo é "saldos bancários", ao lado de dados de saúde) no estado de baixo consumo e também nas notificações.
- Manter legível o que importa e escurecer o secundário. No exemplo de lista de tarefas, tirar o fundo das linhas e escurecer os detalhes para destacar o título.
- Trocar imagens ricas e áreas grandes de cor por cores escurecidas.
- Manter o layout consistente na entrada e na saída do estado. Um controle interativo passa para a aparência "indisponível" em vez de sumir.
- Atualizar pouco e de forma sutil. Ex.: só atualizar o placar quando ele muda.
- Levar o movimento até um estado de repouso de forma suave, sem cortar na hora, para não parecer que algo deu errado.

Ideias para a Estela:
- Notificações e futuro widget de Finanças: esconder valores por padrão (mostrar "Conta vence hoje" em vez do valor). Não feito.
- Controles desativados de tela/sheet: mostrar estado "indisponível" em vez de remover o controle, para o layout não pular. Verificar; provavelmente parcial.
- Com prefers-reduced-motion, as animações (Web Animations) devem terminar no estado final com um fade curto, e não parar no meio. Verificar; provavelmente parcial.

## App Clips (`app-clips`)
Relevância: baixa. É tecnologia nativa da Apple. Princípio aproveitável para a launch screen (não feita): abrir direto na parte mais relevante, sem splash nem espera. Notificações de App Clip duram no máximo 8 h e só podem responder a ações explícitas.

## Apple In-App Purchase (`apple-in-app-purchase`)
Relevância: nenhuma. A Estela não vende nada. Inspiração distante para as contas fixas de Finanças: a página pede mostrar a data da próxima renovação sem obrigar a pessoa a procurar.

## Apple Pay (`apple-pay`)
Relevância: média. Pagamento não se aplica, mas as regras de validação de dados e mensagens de erro servem direto para os formulários de Finanças e as sheets.

Regras:
- Não forçar a lógica do negócio sobre a entrada. Ignorar dados irrelevantes e inferir o que falta: CEP Zip+4 vira 5 dígitos; telefone aceito com ou sem traço e com ou sem código do país, sem dar erro.
- A mensagem de erro cita o campo e diz exatamente o que se espera ("Zip code doesn't match city", e não "Address is invalid").
- Usar frases nominais, capitalização de frase, sem pontuação final e no máximo 128 caracteres para não truncar.
- Se falta informação, destacar o campo (realce ou texto de aviso) e navegar automaticamente até ele.
- Não esconder o botão de ação nem deixá-lo com cara de indisponível enquanto falta uma opção. Apontar o problema depois do toque. Essa regra é do botão Apple Pay; avaliar se cabe na Estela.
- Não pôr spinners extras quando o componente do sistema já mostra o progresso, porque confunde o estado.
- Itens de linha curtos, de preferência em uma linha só.
- Botões: mínimo de 100 pt × 30 pt (140 pt para variantes com texto) e margem mínima de 1/10 da altura. O raio do canto pode virar cápsula para combinar com os outros botões.
- Depois da transação, tela de confirmação ("obrigado") com detalhes e próximos passos.

Ideias para a Estela:
- Nova transação (sheet de Finanças): aceitar "12,50", "12.50", "R$ 12,5" e "12" sem erro e normalizar. Não confirmado.
- Ao tocar no check amarelo com campo obrigatório vazio: rolar até o campo, destacá-lo em #ff8a8a e mostrar um texto curto ("Valor obrigatório"). Provavelmente não feito.
- Mensagens de erro nos formulários: curtas, sem ponto final, citando o campo. Revisar textos.

## Augmented reality (`augmented-reality`)
Relevância: baixa. Não há AR na Estela. Princípios gerais aproveitáveis: usar linguagem amigável em vez de termos técnicos ("Tente se mover mais devagar", e não "Excessive motion detected"), sempre oferecer um jeito de recomeçar e usar som/háptica para confirmar contato.

## CareKit (`carekit`)
Relevância: alta. Os padrões de tarefas, registro e gráficos encaixam em Hábitos, Tarefas e nos gráficos de Finanças (estilização de gráficos ainda não feita).

Regras:
- Tarefa tem título e agenda (obrigatórios), instruções e grupo (opcionais). Ex.: "Ibuprofeno", "Quatro vezes ao dia".
- São 5 estilos de tarefa, cada um com seu uso:
  - simples: um passo, botão que enche com check
  - instruções: simples com texto extra
  - registro (log): botão que grava horário a cada toque
  - checklist: vários passos com descrição
  - grade: vários passos compactos com títulos curtos
- Cor pode reforçar categoria (ex.: medicação × atividade física), mas nunca como único meio de transmitir informação.
- Texto preciso e enxuto: não repetir palavras que o contexto já dá (ex.: "tomar" numa lista de remédios).
- Gráficos: 3 estilos (barra, dispersão, linha), cada um com título e subtítulo descritivos e marcadores de eixo (ex.: dias da semana).
- Rótulos curtos, sem repetir a unidade em cada ponto: "BPM" vai no eixo, não em cada valor.
- Cores distintas, sem tons do mesmo matiz para coisas diferentes e com contraste suficiente. Legenda quando as cores não forem óbvias.
- Deixar clara a unidade de tempo (segundos/minutos/horas/dias/semanas/meses/anos) no eixo ou em outro lugar do gráfico.
- Consolidar conjuntos grandes de dados e compensar a escala quando valores muito pequenos somem ao lado de valores muito grandes.
- Notificações: minimizar e agrupar vários itens numa só notificação. Oferecer uma visão de detalhe que permita marcar tarefas como feitas sem abrir o app.

Ideias para a Estela:
- Hábitos: oferecer tipos de hábito com esses modelos:
  - "simples": um toque para concluir
  - "checklist": hábito com N vezes por dia, cada uma com horário
  - "registro": contador com timestamp, ex. copos de água
  - "grade": círculos compactos

  Não feito (a estrutura atual não é conhecida).
- Gráficos de Finanças (saldo mensal) e Hábitos:
  - eixo com unidade ("R$", "dias")
  - rótulos curtos
  - legenda quando houver mais de uma série
  - séries com cores realmente distintas (amarelo/azul/gelo), nunca dois tons de azul
  - agrupar por semana ou mês quando houver muitos pontos

  Não feito (estilização de gráficos está na lista de pendentes).
- Categorias de Finanças e Hábitos: cor + ícone SVG, nunca só cor. Verificar.
- Notificações de hábitos e tarefas do dia: uma notificação agrupada ("3 hábitos pendentes") com ação de concluir. Não feito (polimento de notificações pendente).

## CarPlay (`carplay`)
Relevância: baixa. Não há CarPlay. Princípios gerais que reforçam o que já existe:
- não usar a mesma cor para elementos interativos e não interativos (o amarelo só em ações já cumpre isso)
- conteúdo principal na metade de cima da tela
- testar as cores em luz real
- ícone sem fundo preto puro, clareando ou pondo borda para não se perder no fundo escuro, o que vale para o futuro ícone do app

## Game Center (`game-center`)
Relevância: nenhuma. O hub do ZZZ não é um jogo da Estela. Inspirações gerais: título e descrição de conquista com no máximo 2 linhas cada, e mensagens de progresso que motivam ("mais da metade do caminho").

## Generative AI (`generative-ai`)
Relevância: alta. A aba Estela é um chat com IA que a pessoa usa todo dia.

Regras:
- Manter a pessoa no controle. Ela pode descartar conteúdo gerado indesejado e reverter ou refazer transformações. Identificar claramente quando e onde há IA.
- Nunca fazer parecer que um conteúdo de IA foi escrito por humano.
- Deixar claro o que o recurso faz e o que não faz. Em campos abertos (prompt), oferecer sugestões curadas para começar.
- Comunicar que o conteúdo gerado pode ter erros (alucinação). Não pedir fatos ao modelo sem acesso a dados verificados e atuais.
- Não automatizar ações destrutivas (ex.: apagar fotos) nem difíceis de desfazer (ex.: comprar). Pedir confirmação antes de qualquer ação significativa em nome da pessoa.
- Deixar Editar, Desfazer, Tentar de novo e Ajustar perto do conteúdo gerado. Quando a pessoa corrige ou personaliza, dar um sinal claro de que a ação teve efeito.
- Quando um pedido é bloqueado ou dá resultado ruim, orientar como pedir melhor e, se possível, mostrar exemplos de pedidos.
- Prever a latência. Fazer um estado de carregamento ou gerar em segundo plano enquanto a pessoa usa outra parte do app.
- Dar feedback específico durante a geração ("Resumindo os temas das suas notas" em vez de "Processando…"). Se falhar, explicar em linguagem simples e oferecer o próximo passo.
- Considerar oferecer versões alternativas para a pessoa escolher.
- Feedback sobre respostas sempre voluntário, num lugar que não interrompa (ex.: polegar para cima/baixo), com opção de detalhar.
- Privacidade:
  - processar localmente o máximo possível
  - avisar quando os dados vão para o servidor e mostrar o que é compartilhado
  - pedir permissão antes de usar dados pessoais, com opção clara de sair
- Separar o modelo da experiência para poder trocar de modelo depois.
- Garantir uma boa experiência quando a IA estiver indisponível (oferecer alternativa sem IA quando possível).

Ideias para a Estela:
- Chat Estela: em cada resposta, uma fileira discreta com Copiar, Tentar de novo e Editar a pergunta, mais polegar para cima/baixo. Provavelmente não feito.
- Indicador de geração com texto específico ("Transcrevendo seu áudio", "Lendo o PDF anexado", "Consultando sua agenda") em vez de "digitando…" genérico. Erro com botão "Tentar de novo". Provavelmente não feito.
- Quando a Estela vai criar, apagar ou alterar algo (tarefa, transação, evento no Google Calendar):
  - criação: mostrar um cartão de confirmação com o check amarelo
  - exclusão/alteração: exigir confirmação explícita; depois, usar o undo toast de vidro que já existe

  Parcial (o undo toast existe; o gatilho a partir da IA, não se sabe).
- Composer vazio: 3 a 4 sugestões curadas ("O que tenho hoje?", "Quanto gastei este mês?"). Verificar.
- Modo offline/sem IA: o composer explica que a Estela está indisponível e as outras abas seguem funcionando. Verificar.

## HealthKit (`healthkit`)
Relevância: baixa. Não há integração de saúde. Alerta de design para Hábitos: não imitar os anéis de Atividade (Move/Exercise/Stand). Anéis de progresso precisam se diferenciar claramente com espaçamento, rótulos, cor e escala. Pedir permissão só no momento em que for necessária.

## HomeKit (`homekit`)
Relevância: nenhuma. Princípio aproveitável: logo após configurar algo, ensinar com exemplos de comandos de voz usando os nomes que a pessoa escolheu (pode inspirar sugestões no chat da Estela).

## iCloud (`icloud`)
Relevância: alta. A Estela sincroniza pelo Worker. Os princípios de sincronização transparente valem igual.

Regras:
- A pessoa não precisa saber onde o conteúdo está e supõe que sempre vê a versão mais recente.
- Não perguntar quais itens sincronizar. Automatizar a gestão.
- Se a atualização demorar mais que alguns segundos, mostrar feedback sutil.
- Sem conexão, não exibir alerta. Avisar de forma discreta que as mudanças não vão aparecer nos outros dispositivos até a conexão voltar.
- Sincronizar também o estado do app (ex.: última página vista), mas só as configurações que a pessoa quer em todos os dispositivos.
- Avisar e pedir confirmação antes de excluir, porque a exclusão some de todos os dispositivos.
- Resolver conflitos automaticamente quando possível. Senão, notificação discreta que facilite comparar e escolher a versão, e o quanto antes.
- Incluir o conteúdo sincronizado nos resultados de busca.
- Não ocupar armazenamento com o que pode ser regenerado.

Ideias para a Estela:
- Pequeno indicador nos botões de topo ou na tab bar ("Offline · 3 alterações pendentes") em vez de alerta. Não confirmado.
- Conflito (ex.: nota editada em dois lugares): toast ou sheet com as duas versões lado a lado. Provavelmente não feito.
- Restaurar no reabrir: aba, data da Agenda e deck de Estudos em andamento. Verificar.
- Busca em capsule (já feita): garantir que cubra tudo o que está sincronizado, não só o cache local.

## ID Verifier (`id-verifier`)
Relevância: nenhuma. Princípio geral: pedir só os dados estritamente necessários.

## iMessage apps and stickers (`imessage-apps-and-stickers`)
Relevância: nenhuma. Princípio geral: imagens expressivas precisam de descrição alternativa para leitores de tela.

## Live Photos (`live-photos`)
Relevância: nenhuma. Princípio geral: se usar um badge sobre imagens, deixá-lo sempre no mesmo canto. Download com indicador de progresso e sinal claro de conclusão.

## Mac Catalyst (`mac-catalyst`)
Relevância: baixa. É iPad→Mac. Dois princípios gerais:
- "toda entidade deve oferecer um menu de contexto com ações relevantes", o que reforça os menus de toque longo pendentes
- oferecer mais de um modo de trocar de página: botões Anterior/Próximo além do gesto de swipe

## Machine learning (`machine-learning`)
Relevância: alta. Cobre o chat da Estela e qualquer sugestão automática (categoria de transação, sugestões em Hoje, ordem de cartões em Estudos).

Regras:
- Pedir feedback explícito só quando necessário e sempre voluntário. Descrever cada opção pela consequência ("Sugerir menos X", "Silenciar Y por uma semana") e não com termos vagos como "não gostei".
- Ícone só como reforço do texto, nunca sozinho.
- Agir imediatamente sobre o feedback e persistir: o item rejeitado some e não volta em outro lugar do app.
- Feedback implícito: priorizar o recente, usar vários sinais, não reduzir a exploração e evitar sugestões baseadas em temas sensíveis.
- Calibração: só quando o recurso não funciona sem ela, uma vez só, rápida, com objetivo e progresso visíveis, cancelável a qualquer momento sem julgamento e com dados editáveis depois.
- Correções:
  - familiares (os mesmos controles da automação)
  - valor imediato
  - persistidas
  - preferir correção guiada (alternativas prontas) a correção livre
- Múltiplas opções: poucas, todas cabendo numa tela sem rolar, a mais provável primeiro e pré-selecionada, fáceis de distinguir.
- Confiança: traduzir em conceitos ("Bom momento para comprar") em vez de "97% de correspondência". Abaixo de um limiar, não mostrar sugestão proativa.
- Atribuição: factual ("Porque você leu não ficção"), nem específica demais nem genérica demais, sem jargão estatístico e sem julgar emoções ("Porque você ama…" é errado).
- Limitações: definir expectativas antes do uso, mostrar como obter bons resultados (ex.: placeholder "Fotos, Pessoas, Lugares…") e explicar quando o resultado é ruim. Em vez de "nenhum resultado", sugerir alternativas.
- Erros em recursos proativos pesam mais, porque a pessoa não pediu.

Ideias para a Estela:
- Finanças: categoria sugerida automaticamente numa transação nova, pré-selecionada, com 2 a 3 alternativas em chips (correção guiada). A troca é lembrada para o mesmo estabelecimento. Provavelmente não feito.
- Hoje: sugestões proativas só com alta confiança, com atribuição curta ("Porque você treina às terças") e opção "Sugerir menos isso" no menu de toque longo. Não feito.
- Placeholder do composer da Estela mostrando o que ela sabe fazer ("Pergunte sobre agenda, gastos, notas…"). Verificar.
- Busca sem resultado: sugerir termo parecido ou outra aba em vez de vazio puro (o empty state de Estudos já existe; estender para a busca). Parcial.

## Maps (`maps`)
Relevância: baixa. Só se Agenda mostrar locais:
- estilo de mapa "muted" para destacar conteúdo próprio
- agrupar pins próximos
- anotação com 2 a 3 caracteres
- seleção destacada com contorno e cor
- logo/link legal com 7 pt nas laterais e 10 pt acima e abaixo (omitidos em mapas menores que 200×100 px)

## NFC (`nfc`)
Relevância: nenhuma. Princípio geral: usar linguagem amigável e não termos técnicos ("Aproxime o iPhone do [objeto]", e não "Escaneie a tag NFC").

## Photo editing (`photo-editing`)
Relevância: média. Página curta, mas a regra de cancelamento se aplica a todas as sheets de edição da Estela.

Regras:
- Ao tocar em Cancelar, não descartar na hora. Pedir confirmação e avisar que as edições serão perdidas.
- Se nenhuma edição foi feita, não mostrar a confirmação.
- Não pôr uma segunda barra superior dentro de uma vista que já tem barra.
- Deixar pré-visualizar o resultado antes de confirmar.

Ideias para a Estela:
- Sheets (X de vidro à esquerda): se o formulário estiver "sujo", o X ou o arrastar para baixo abre uma confirmação "Descartar alterações?" com a ação em #ff8a8a. Se estiver limpo, fecha direto. Não confirmado.
- Sheets com conteúdo próprio (nota, transação): garantir que não haja uma segunda barra de título dentro do conteúdo. Verificar.

## ResearchKit (`researchkit`)
Relevância: média. Os padrões de questionário, tarefa ativa e painel de progresso servem para as sessões de Estudos e para um eventual onboarding.

Regras:
- Onboarding em ordem fixa de 4 passos: Introdução → Elegibilidade → Consentimento → Permissões.
- Introdução com objetivo claro, chamada para ação e acesso rápido para quem já participa.
- Questionário:
  - informar quantas perguntas são e quanto tempo leva
  - uma pergunta por tela
  - mostrar o progresso
  - ser o mais curto possível (várias sessões curtas são melhores que uma longa)
  - texto explicativo em fonte um pouco menor
  - avisar quando terminou
- Tarefa ativa: instruções simples, requisitos explícitos e conclusão evidente.
- Formulário longo dividido em seções digeríveis, cada uma com "Saiba mais" opcional.
- Pedir permissões (dados, notificações) explicando o porquê e só as críticas.
- Perfil para editar dados que mudam e painel que motiva com progresso diário e semanal, ambos acessíveis a qualquer momento.

Ideias para a Estela:
- Estudos: ao iniciar um deck, mostrar "24 cartões · ~6 min". Durante a sessão, barra de progresso em gelo #80cbeb. No fim, tela de conclusão clara com resumo (acertos, próxima revisão). Provavelmente parcial.
- Estudos/Hábitos: painel semanal de progresso que motive (dias seguidos, cartões revisados). Não confirmado.
- Pedido de permissão de notificações e microfone só no contexto de uso (1ª mensagem de voz, 1º lembrete), com frase explicando o motivo. Verificar.

## SharePlay (`shareplay`)
Relevância: nenhuma. App de um único dono, sem atividades compartilhadas em tempo real.

## ShazamKit (`shazamkit`)
Relevância: baixa. Princípio útil para as mensagens de voz do chat: explicar por que o microfone é pedido e parar de gravar assim que possível, sem deixar o microfone ligado além do necessário.

## Sign in with Apple (`sign-in-with-apple`)
Relevância: nenhuma. Dono único, sem fluxo de contas. Dado de referência: 44 pt é a altura padrão (recomendada) de botão no iOS, o que bate com os 44 px da Estela.

## Siri (`siri`)
Relevância: alta. As regras de diálogo de assistente se aplicam diretamente ao tom e à forma das respostas da Estela (texto e voz).

Regras:
- Resposta clara e descritiva do que aconteceu. Pergunta de acompanhamento específica ("Qual sopa?" em vez de "Qual?").
- Ser o mais sucinto possível, usando o contexto da conversa para cortar detalhes. Sem palavras desnecessárias nem tentativas de humor, que irritam com a repetição.
- A resposta precisa funcionar em áudio e na tela. A versão falada se sustenta sozinha, sem depender de elementos visuais.
- Interações inclusivas: evitar pronomes desnecessários ("Para quem devo enviar?" em vez de "Qual o nome dele ou dela?").
- Se a lista de opções for longa demais para ler, fazer uma pergunta aberta para afunilar.
- Erros específicos da situação ("Acabou a sopa de frango", não "Não foi possível concluir").
- Respostas independentes do dispositivo e sem o nome do app.
- Expor as ações mais usadas e quando ocorrem. Usar termos familiares para conteúdo e ações. Oferecer conteúdo relevante (recentes, favoritos) e não tudo.
- Não anunciar nem vender nada nas respostas.
- Nunca se passar pela Siri nem usar frases reservadas ("Hey Siri").

Ideias para a Estela:
- Revisar o prompt de sistema da Estela:
  - respostas curtas por padrão
  - sem piadas repetitivas
  - perguntas de acompanhamento nomeando o objeto ("Qual conta: luz ou internet?")
  - erros específicos ("Não achei evento amanhã às 15h")

  Verificar.
- Respostas em voz: o texto falado não pode depender de "veja abaixo". Se houver lista longa, perguntar para afunilar. Verificar.
- Ações do chat com termos do app ("tarefa", "conta fixa", "deck") e não termos técnicos. Verificar.

## Tap to Pay on iPhone (`tap-to-pay-on-iphone`)
Relevância: nenhuma. Princípios gerais:
- indicador determinado quando o progresso é conhecido, indeterminado quando não
- deixar claro tanto o sucesso quanto a recusa
- em erros, dar uma descrição clara e a solução recomendada

## VoiceOver (`voiceover`)
Relevância: alta. A página é de VoiceOver, mas os princípios valem para leitores de tela na web/Android (TalkBack via ARIA). A Estela usa muitos botões só com ícone SVG.

Regras:
- Rótulo alternativo para todos os elementos-chave, descritivo da função, e não genérico. Rotular os elementos personalizados e manter os rótulos atualizados.
- Descrever imagens significativas apenas pela informação que a própria imagem traz.
- Gráficos e infográficos totalmente acessíveis: descrição concisa do que comunicam, e interações também disponíveis pelo leitor de tela.
- Excluir imagens puramente decorativas.
- Cada tela com título único e cabeçalhos de seção precisos.
- Explicitar agrupamento e ordem quando a relação entre elementos é só visual (ex.: imagem + legenda lidas juntas).
- Avisar o leitor quando conteúdo ou layout mudam.
- Suportar navegação por cabeçalhos, links etc. (rotor).

Ideias para a Estela:
- Botões de topo circulares de vidro, X/check das sheets e ícones da tab bar: aria-label em português ("Fechar", "Salvar", "Nova tarefa"). Verificar; provavelmente parcial.
- Wallpaper de anime e ícones decorativos com aria-hidden/alt vazio. Verificar.
- Undo toast, novas mensagens da Estela e resultado de envio em região aria-live. Não confirmado.
- Gráficos de Finanças: aria-label com resumo ("Saldo de dezembro: R$ X, 12% abaixo de novembro") e tabela alternativa. Não feito (gráficos pendentes).
- Linhas de transação/tarefa agrupadas num único elemento acessível (título + valor + data) e cabeçalhos h1/h2 por aba e seção. Verificar.

## Wallet (`wallet`)
Relevância: baixa. Sem passes nem pedidos. Princípios gerais:
- mensagens de mudança (notificação) só para informação crítica no tempo, nunca marketing
- pedir permissão antes de apagar algo que a pessoa salvou
- frente do cartão limpa, com o essencial (ex.: saldo) no topo visível
- contraste suficiente sobre imagens de fundo, o que vale para texto sobre o wallpaper
- textos breves
- informar logo após o pedido, mesmo que os detalhes venham depois

---

## Top 10 do grupo

Ordenado por impacto no uso diário da Estela:

1. **Chat Estela: controles junto a cada resposta.** Copiar, Tentar de novo e Editar pergunta, mais polegar para cima/baixo voluntário e sinal visível quando uma correção tem efeito. (generative-ai, machine-learning) Não feito.
2. **Chat Estela: progresso e erros específicos.** "Transcrevendo seu áudio…", "Lendo o anexo…" em vez de "Processando". Falha explicada em linguagem simples, com botão de próximo passo. (generative-ai) Não feito.
3. **Tom das respostas da Estela.** Sucinto, sem humor repetitivo, perguntas de acompanhamento nomeando o objeto, erros específicos, versão falada que se sustenta sozinha e pergunta aberta quando a lista é longa. (siri) Ajustar o prompt.
4. **IA confirma antes de agir.** Criar, alterar ou apagar tarefa, transação ou evento pelo chat mostra um cartão de confirmação com o check amarelo. Nada destrutivo automático, e depois vem o undo toast existente. (generative-ai) Parcial.
5. **Descarte seguro nas sheets.** X ou arrastar com edições abre "Descartar alterações?" (ação em #ff8a8a). Sem edições, fecha direto. (photo-editing) Não confirmado.
6. **Acessibilidade de leitor de tela.**
   - aria-label em todos os botões só com ícone SVG
   - wallpaper e decoração ocultos
   - toast e novas mensagens em aria-live
   - cabeçalhos por aba
   - linhas agrupadas

   (voiceover) Provavelmente parcial.
7. **Sincronização transparente.**
   - indicador discreto de offline e pendências, sem alerta
   - confirmação de exclusão lembrando que vale em todos os dispositivos
   - conflitos com as versões lado a lado
   - restaurar o estado (aba, data, deck) ao reabrir

   (icloud) Não confirmado.
8. **Notificações enxutas e privadas.** Poucas, agrupadas ("3 hábitos pendentes"), com ação de concluir direto, valores de Finanças ocultos e mensagens só para o que é crítico no tempo. (carekit, always-on, wallet) Não feito (polimento pendente).
9. **Gráficos de Finanças e Hábitos.**
   - rótulos curtos
   - unidade no eixo ("R$", "dias")
   - legenda
   - cores realmente distintas da paleta fixa (nunca tons do mesmo azul)
   - dados consolidados por semana ou mês
   - descrição acessível

   (carekit, voiceover) Não feito.
10. **Tipos de hábito e sugestões guiadas.** Hábitos nos modelos simples, checklist (N vezes ao dia), registro com horário e grade. Em Finanças, categoria pré-selecionada com 2 a 3 alternativas que a pessoa corrige com um toque e o app lembra. (carekit, machine-learning) Não feito.
