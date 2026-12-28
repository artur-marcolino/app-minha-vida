# Estado do ciclo

Leia isto antes de começar uma fatia; atualize ao terminar. O plano está em `PLANO.md`, o briefing em `CONSTRUTOR.md`.

## Feito e provado

- **Virada feita em 23/12/2026, 0h19.** Quem responde em `minha-vida.minha-vida-app.workers.dev` é o notebook (`/saude` diz a versão). Conferido depois: 13 módulos e revisões iguais ao D1, 253 anexos com o tamanho certo, Google Agenda, banco, ZZZ, avisos e Hermes respondendo com os segredos de produção sobre uma cópia do banco.
- **Cópias:** `~/backups` todo dia às 4h e, no mesmo passo, o banco do dia e os anexos novos num depósito KV só disso (`servidor/fora.sh`). A volta foi provada: baixado e idêntico.
- **App Android:** as seis fatias juntas (Agenda e Busca, Finanças, Hábitos e Notas, Estudos, ZZZ e Planos, Rami), mais Hoje, Tarefas, Ajustes, avisos e atualização pelo servidor.
- **App de computador:** `android/desktop`, as mesmas telas em layout próprio (ícones à esquerda, colunas, conversa fixa à direita, barra de tarefas), atalhos de teclado, voz, login pelo navegador. Instala com `ferramentas/instalar-pc.sh`, sem sudo. Testes numa tela virtual com `ferramentas/tela-pc.sh`.

- **App de computador no Windows** (ramo `nativo-windows`, 23/12/2026): o mesmo programa num `.msi` que o GitHub gera, instala, abre, usa, atualiza e desinstala numa máquina Windows Server 2025, com fotos (`.github/workflows/windows.yml`, `ferramentas/prova-windows.ps1`, `docs/nativo/WINDOWS.md`). O login foi provado com o Google de mentira do servidor de teste. No mesmo ramo: os avisos do sistema passam a existir também no Linux (a função existia e ninguém chamava), e o servidor ganha `/api/app/versao?para=windows` e `/api/app/instalador`, ainda não instalados na produção.

- **Madrugada de 28/12/2026, a vermelha em tudo do emulador** (ramo `nativo-conserto-madrugada`). O app estava bom; eram cinco erros da bancada e, por baixo deles, um defeito raro do servidor:
  - *Defeito do servidor, consertado no código e ainda não publicado:* o Google às vezes responde 410 ("inscrição expirada") para o endereço de avisos que acabou de criar, e `src/push.js` tirava o aparelho da lista. O celular ficava sem notificação até o app ser aberto de novo. Agora, nos dois primeiros minutos, a mensagem é tentada outra vez (10 e 30 s) e o aparelho fica. Prova: `push.test.mjs`, 5b, e no emulador com a recusa simulada. O servidor no ar (95076121b9, app novo) tem o mesmo defeito.
  - *Porta 8791 ocupada* por outro programa de teste: nenhum roteiro enxergava a tela. O leitor usa agora uma porta livre que o adb escolhe.
  - *Fila por memória no Windows:* sem `/proc/meminfo` nenhum agente de demonstração começava. O servidor de teste tem memória de mentira (`servidor-teste.test.mjs`).
  - *Agente retomado* pode responder "está na fila" (são 3 vagas): `agentes.py` esperava só "voltou a trabalhar".
  - *Mouse parado sobre o aviso do Windows* escurecia o botão, e a prova não o reconhecia. *Voz* rodava no app encolhido, que não aceita a fala injetada.
  - Cada "abrir limpo" gasta um registro do emulador no Google, que recusa depois de umas dezenas (`TOO_MANY_REGISTRATIONS`). A bancada desinstala o app de teste sempre que liga um emulador, e isso cancela os velhos.

- **Memória do notebook** (ramo `nativo-memoria`, 26/12/2026). No ar no servidor (a229599743): até 3 agentes, nenhum começa com menos de 4 GB livres, retomado também espera na fila; provado na versão instalada com um Hermes de mentira. **Caixa de 10 GB, vigia e complemento do Hermes instalados às 22:39**, sem reiniciar Hermes, app nem túnel. Provado na caixa de verdade: comando comum do Hermes e navegador aberto por ele sem com-trava nascem ou entram em `agentes.slice`; janela comum do Chrome, sem marca de agente e em perfil separado, fica fora; com essa janela aberta, um programa encheu a caixa até o teto e só ele morreu (mínimo de 1965 MB livres no notebook, app respondendo 33 de 33 consultas, a pior em 2 ms); um comando congelado à mão foi solto pelo vigia e terminou; o complemento está carregado no Hermes. Falta provar: tudo de volta depois de reiniciar o notebook, a pausa por falta de memória real com agente trabalhando e o Chrome do dono com as abas dele

- **Ditado** (versão 1.5.0, código 8, 25/12/2026): o botão do microfone escreve na caixa enquanto o dono fala, no cursor, e nada é enviado sem o toque em Enviar. Celular, Linux e Windows, com o mesmo código. Gravar um áudio continua no menu de anexar. A web segue gravando áudio.
  - Motor medido com 12 áudios do dono: Parakeet v3 no notebook, 8 a 10% de palavras diferentes do Whisper large-v3 (que também erra), atraso mediano de 0,7 a 1,2 s (90% das palavras em até 1,7 a 3,5 s) com outro agente usando o processador. O Whisper turbo leva cerca de 9 s por trecho neste processador, qualquer que seja o tamanho; o Nemotron de fluxo contínuo não pontuou o português. O reconhecedor do próprio Android não foi medido: manda o som ao Google na maioria dos aparelhos e só dá para medir no celular do dono.
  - Ideia do texto rápido e certo: o começo de `servidor/ditado/motor.py`.

- **Uma Rami só, com agentes** (`RAMI_UNA`, ver OPERACAO.md): registro, consulta, correção e parada de agentes; permissão por conversa, sem prazo; modelos da Rami e dos agentes separados. Provado no emulador contra o Hermes de verdade, num perfil de bancada.
- **Raciocínio da Rami e uso do plano na conversa** (versão 1.3.0, código 4, publicada em 23/12/2026: servidor, web, APK e computador):
  - `pref.rami.esforco`, separado do dos agentes; padrão `none`. Cada modelo da lista traz em `raciocinio` o que aceita (`raciocinioDe`, em `src/modelos.js`). Do Claude 5.5 em diante e no Fable o raciocínio não desliga: `none` sai do Hermes como `--effort low`, igual a `low`. Por isso a primeira opção se chama "Mínimo" e "Baixo" não aparece. Trocar para um modelo sem o nível escolhido leva ao mais próximo abaixo.
  - A linha do plano fica sob o título da conversa (`RamiPlano.kt`, regra em `mostradorDoPlano`, no núcleo). Janela que renovou depois da leitura fica sem número; leitura com mais de 30 min mostra a idade; sem leitura, diz isso. Quando falta espaço saem as palavras, as barras e por fim a semana. Tocar abre Planos.
  - Provado no emulador com o APK encolhido (411, 360 e 320 dp, letra até 1,5) e no computador pela tela virtual, com o servidor de demonstração. Contra o Hermes de verdade, no perfil de bancada, o processo do Claude saiu com `--effort` low, high, max e low de novo, conforme a escolha no app.
- **Tela de agentes** (versão 1.2.0, código 3): pelo raio no topo da Rami; no computador, a coluna ao lado da conversa. Grupos "precisa de você", "trabalhando" e "terminados"; a tela de cada um mostra pedido, etapa, última atividade, tarefas, resultado e detalhes, com corrigir, continuar e parar. O pedido de aprovação aparece também no fim da conversa de origem. Regras em `nucleo/Agentes.kt`, estado em `dados/Agentes.kt`, telas em `RamiAgentes.kt`; o servidor não mudou. Provado com dados de demonstração, conferindo no servidor: no emulador com o APK encolhido (31 checagens) e no computador pela tela virtual: aprovar, negar, corrigir, parar, abrir um terminado, voltar e lista vazia.

- **Mensagens e notificações** (1.3.1 e 1.4.0, 23/12/2026):
  - O fim de um agente é uma mensagem da Rami na conversa que o criou. `limparMensagens` marca `noticia`, e `juntarTurnos` (web e núcleo) começa um turno novo; antes ela virava mais um parágrafo da resposta anterior, com a hora de lá, e o dono não a via.
  - A notícia só conta como dada depois de escrita (`hermes_trabalhos.aviso`: pendente, enviando, escrevendo, dado). Falhou ou saiu vazia: três tentativas, e então o servidor escreve no lugar dela (`hermes_recados`, estado `reserva`). Agente que espera aprovação também deixa mensagem.
  - A única notificação é a da mensagem. O texto sai limpo, cortado e sem segredos de `src/avisos.js`, só dentro do push cifrado. Títulos automáticos: até 24 letras (`tituloCurto`).
  - Pedido de aprovação tem Aprovar e Recusar no Android, no GNOME, no Windows e no navegador (`avisos/Pedidos.kt`, `sw.js`). Vale uma vez, para aquele pedido; respondido em outro lugar, sai dos aparelhos (`{fora: id}`). O computador não tem push: pergunta a `GET /api/hermes/avisos` a cada 8 s enquanto está aberto.
  - **Aprovar pelo aviso exige o celular desbloqueado** (versão 1.4.1, código 7, publicada em 25/12/2026: servidor, web, APK, Windows e o computador do dono). A regra fica em `Avisos.liberado()`, por onde todo toque passa. Bloqueado, o aviso diz "Desbloqueie o celular e toque em Aprovar de novo." e guarda os botões; quando o próprio Android pede o PIN, o app espera até 3 s ele se dar por desbloqueado (medido: até 1,5 s) e aprova. Recusar vale sempre, porque não autoriza nada. Sem PIN configurado, aprovar vale direto. No aviso da versão web, no celular, Aprovar abre a conversa. Provas: `RespostaTest`, `sw-avisos.test.mjs` e `roteiros/trancado.py` nos Androids 10, 11, 12 e 17 (`bancada.sh antigos`).

- **Conversa ativa, monitor largo e conversas lado a lado** (versão 1.6.0, código 9; lista em `funcoes/nativo-lado-a-lado.md`):
  - Conversa com agente rodando, na fila ou esperando o OK aparece ativa em todo lugar (`agentes` e `precisa` em `GET /api/hermes/conversas`). `trabalhando` continua sendo só a vez da própria Rami: escrever fica livre.
  - No computador, `naPagina()` e `ComMargemDePagina` (`ui/Pagina.kt`) seguram texto e listas em 860 dp; a quarta coluna só abre com 560 dp para cada uma. `LocalMeioDaFolha` põe a folha em cima da conversa que a abriu. `pc/Janela.kt` guarda o lugar da janela e nunca abre num monitor que saiu.
  - `Mesa.kt`: até seis conversas lado a lado, cada uma com o próprio `Navegador` e a própria gaveta de rascunho (`LocalLugar`). O painel ao lado das áreas é a conversa em uso da mesma mesa. Se não cabem todas (mínimo de 440 dp), viram abas em cima. Guardado em `pc.conversas`.
  - Provas sem emulador: `ProvaPc` (a casca inteira contra o servidor de mentira), `ConversaAtivaTest`, `LarguraTest`, `LadoALadoTest`; no programa montado, `roteiros/lado.pc.sh` e `lado.ps1`. `FotosLargasTest` tira a foto de todas as telas no tamanho pedido.

- **Agente que chama subagentes** (26/12/2026, servidor 443f58569a): o agente era dado como pronto na hora em que o subagente entregava, e a continuação rodava sem ninguém acompanhar.
  - Causa: a continuação nascia como fala da Rami, que antes de falar passa pela fila; a fila via a execução velha terminada e a entrega já marcada, e fechava o próprio agente. Bastava uma passada, sem tela aberta.
  - Regra agora (`continuarDelegacao` em `src/hermes.js`, `tocarTrabalhos` em `src/rami.js`): o trabalho só fecha sem subagente aberto, sem continuação nascendo e sem execução mais nova na conversa dele. `hermes_conv.continuou` guarda `<entrega>` (já continuou) ou `<entrega> <desde> <vez>` (nascendo). Falhou ao nascer: até três tentativas, com 2 min entre elas e a mesma `Idempotency-Key`; depois vira `falhou`, com notícia. Subagente que não entrega em 6 h depois de o agente parar para esperar também vira `falhou`.
  - Provado: testes em `una.test.mjs` e `rami.test.mjs`, vistos falhar no código anterior; e no Hermes de verdade, com um servidor à parte e banco vazio: um agente que delegou duas vezes foi sozinho até o fim, também com a resposta da criação perdida de propósito. O mesmo roteiro no código anterior parou no primeiro subagente.

- **Jeito de testar** (26/12/2026): `bancada.sh mudanca` a cada mudança, o ensaio de atualização antes de publicar os apps e a bateria completa só de madrugada (`madrugada.sh`, timer `minha-vida-madrugada`). A tabela está em `FUNCOES.md`. O mapa de linhas (`mapear`) e o `antigos` saíram. O teste comparativo "Silenciar" (`docs/nativo/fluxo/silencio`) entrou só como registro: a função não existe no app.

- **Conversa por voz com a Rami** (versão 1.7.0, código 10, 26/12/2026, só no Android): o botão do telefone, ao lado do ditado, abre a tela; daí ele fala, ela responde em voz alta e volta a ouvir, sem toque.
  - Onde: regras em `nucleo/ConversaPorVoz.kt` (quando há voz, quando ele terminou, em que frases ela fala), motor em `dados/ConversaPorVoz.kt`, o que é do Android em `dados/VozAndroid.kt`, tela em `ui/telas/RamiVoz.kt`. No computador o botão não aparece (`VozPc.kt` diz isso se alguém abrir).
  - Quem ouve, à escolha dele na tela: **Celular** (só `createOnDeviceSpeechRecognizer`, do Android 13 em diante; nenhum áudio sai do aparelho) ou **Notebook** (o mesmo caminho do ditado, com pedidos de 1 s e som só enquanto há voz). Celular sem português, ou que falha duas vezes seguidas, cai para o notebook com o mesmo som, e a tela diz.
  - O Android diz que falta baixar um idioma que já funciona, e responde várias vezes à mesma pergunta: `VozAndroid.kt` prova o reconhecedor com meio segundo de silêncio, uma prova por vez.
  - Fim da vez pelo silêncio e pelo texto (`pacienciaDe`): 1,1 s depois de "sim", 1,2 s depois de pergunta com "?", 1,6 a 2 s em frase comum, 4 s quando a frase ficou no ar ("... café e"). Depois de mandar, o microfone fica aberto por mais 8 s enquanto ela pensa: se ele continua a frase, a resposta à metade não é falada e a continuação vai para a mesma conversa (como orientação, se ela ainda responde).
  - Com ela falando o microfone fica fechado. A fala dele mora no rascunho até ser enviada; o rascunho que já existia volta ao sair. Envio que falha confere no servidor antes de repetir.
  - A instrução de resposta falada (`INSTRUCAO_VOZ` em `src/una.js`) vai só na mensagem com `voz: true`. Modelo e raciocínio são os escolhidos no app.
  - Provas: `ConversaPorVozTest` no núcleo e no computador (28 cenas com microfone, voz e servidor de mentira), oito fotos (`celular-voz-*`), `roteiros/voz.py` no emulador com fala sintética.
  - Medido em 26/12/2026, no emulador, com a Rami de mentira (0,8 s até a primeira frase) e o notebook carregado por outros agentes. Do fim da fala dele à voz dela, mediana de 6 falas: Celular 3,1 s (2,8 a 4,9), Notebook 4,8 s (4,2 a 10,2; a primeira espera o modelo carregar). Uns 2 s disso são a espera para ter certeza de que ele acabou.
  - Processador do notebook só com a conversa (1 = um núcleo inteiro): Celular, 0 no reconhecedor em qualquer estado; Notebook, 1,2 com ele falando e 0 em silêncio e com ela falando.
  - Reconhecedor do Android com duas vozes sintéticas e 14 frases: 15% das palavras erradas, metade das frases sem erro nenhum. "Rami" costuma virar "amigo"; a instrução de voz avisa a Rami disso.
  - A versão encolhida (R8, `:app:assembleProva`) conversou nos dois modos: `MV_APK=<app-prova.apk> MV_MIC=porta`.

## Falta

- Conversa por voz, só dá para saber no celular dele: quanto o reconhecedor local acerta com a voz dele, viva-voz, fone com fio e Bluetooth, barulho de rua. De propósito fora desta versão: interromper por voz, tela apagada, voz melhor, computador.

- Subagentes, sem prova: parar o agente no instante em que a continuação está nascendo (a execução nova pode seguir sozinha) e um agente que faz mais de 300 linhas de histórico depois de chamar o subagente e termina antes dele (a chamada sai da janela lida e o trabalho fecharia).
- Tela de agentes, sem prova ainda: sem conexão, toque duplo em Aprovar com dois pedidos na lista, rascunho da correção depois de fechar o app, agente apagado, celular estreito com letra grande e aprovar pelo cartão da conversa (este só foi visto, no computador). O código trata cada um deles.
- Windows, sem prova ainda: login com o Google de verdade, microfone, som na caixa, voz em português (a máquina do GitHub não tem; a fala foi provada em inglês, gravada em arquivo), caixas de abrir e salvar arquivo, a tela do SmartScreen, Windows 10, o monitor ultrawide de verdade e dois monitores com escalas diferentes.
- Login com a conta Google de verdade nos dois apps (só o dono faz) e uso no celular dele.
- Backup fora do Google e da Cloudflare, se o dono quiser um terceiro lugar.

## Armadilhas

- O emulador não aceita o som do PipeWire. O microfone e a caixa dele entram e saem pela porta de controle (`ferramentas/voz/som.py`, `-grpc`), sem tocar no som do notebook. Com o notebook ocupado ele perde pedaços do que entra: por isso `voz.py` põe a fala por cima do microfone dentro do app de teste (`Digitar.kt`); `MV_MIC=porta` usa o caminho de fora.
- Ligação de teste (`adb emu gsm call`) que ficou tocando faz o Android negar o som ao app.
- O `notify-send` 0.8.8 do Ubuntu 26.04 diz que o GNOME não aceita botões e mostra o aviso sem eles. O app usa um ajudante em `gjs` (`resources/linux/avisos.js`). Aviso com `desktop-entry` de um programa com a janela em foco é descartado pelo GNOME na hora.
- O Android 16 junta sozinho os avisos do app num grupo, e tocar no grupo apaga todos. O pedido de aprovação é "ongoing" para não ir junto.
- GNOME de verdade sem tela, para provar avisos: `gnome-shell --headless --virtual-monitor` dentro de `dbus-run-session`, com XDG_* próprios e uma extensão que liga `global.context.unsafe_mode`; daí `org.gnome.Shell.Eval` clica com um ponteiro virtual.
- O Hermes de mentira imita a Rami única por padrão (`MV_UNA=0` volta às duas vozes). `POST /teste/agentes` monta a cena da maquete. Um pedido de aprovação leva até 8 s para aparecer na lista, como na produção: quem o descobre é a ronda do servidor.
- `return@key` dentro de `key { }` compila, mas o D8 recusa o nome gerado e o APK não sai. Use `?.let { }`.
- O esforço de uma execução não aparece no `agent.log` do Hermes. Para conferir, olhe o `--effort` do processo `claude` enquanto a resposta roda. `POST /teste/uso?cena=bom|cheio|renovou|vazio|erro` troca o uso do plano no servidor de teste; `POST /teste/hermes` mostra modelo e esforço recebidos.
- `/saude` de outra pessoa na mesma porta parece sucesso: confira a versão. O servidor de teste usa 8790; o serviço, 8795.
- O serviço roda com `TZ=UTC`, como a Cloudflare. O servidor de teste usa São Paulo só porque os dados de exemplo são criados no próprio processo.
- `pm clear` seguido de abrir às vezes fecha o app no emulador: o `emu.py` tenta de novo.
- O D1 mostra linhas de `hermes_arq` de conversas apagadas? Não confie na contagem: `trazer.mjs` confere tamanho por tamanho.
- Animação contínua (`rememberInfiniteTransition`) redesenha a tela a cada quadro mesmo quando nada muda. A Rami fazia isso: parada no Hoje eram 267 quadros em 10 s e o emulador a 930% de CPU; acordando só na troca de pose, 15 quadros e 83%. Animação em degraus usa `delay` até a próxima troca. Meça com `dumpsys gfxinfo`.
- Gradle e Kotlin ficavam com quase 7 GB parados. O limite está em `~/.gradle/gradle.properties` (vale para todas as oficinas).
- Lista de estado do Compose ignora trocar um item por outro "igual": duas `Rota` com `vez` diferente são iguais, e a folha não reabria. Por isso `Navegador.repor` tira e põe.
- O servidor do `adb` nasce dentro de quem o chama primeiro e herda as travas abertas. Ligue-o antes da trava (`bancada.sh` já faz) e nunca o reinicie no meio de um roteiro.
- Plugin de permissão: `rm` escrito dentro do pedido a um agente é texto, não ação. Regra nova em `motivo()` precisa de um caso em `tools/test/permissao_plugin_test.py`.
- No desktop, a trava de "uma cópia só" precisa ficar numa variável do programa; solta, o coletor de lixo fecha o arquivo e a trava some.
- No desktop, o Esc e a letra de um atalho chegam também à janela de trás e ao campo com foco: ver `FecharComEsc` e o `onPreviewKeyEvent` de `Principal.kt`.
- `File.renameTo` no Windows não troca por cima de um arquivo que existe e só devolve `false`. Use `trocarArquivo` (núcleo).
- O PowerShell chamado pelo app precisa de `-InputFormat None`, ou toma a entrada para si e o programa espera para sempre. Aspas duplas se perdem no caminho: os roteiros de `resources/windows` não usam.
- O jpackage recusa subpasta em instalação de um usuário só, e o Compose perde a barra invertida de `installationPath`.
- O Windows Server proíbe instalar sem ser administrador (`DisableMSI`) e liga "Não incomodar": a prova desfaz o primeiro e procura os avisos na central.
- Num script que já segura `~/Android/filas/compilar` (fd 9), não chame `bancada.sh compilar`: ele espera a fila de quem o chamou.
