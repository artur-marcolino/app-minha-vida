# Minha Vida nativo e hospedado no notebook

**Objetivo:** o app deixa de ser um site instalado e vira um app Android nativo (Kotlin + Jetpack Compose), com servidor, banco e arquivos no notebook do dono.

**Caminho:** o servidor atual (`src/worker.js`) roda sem reescrita num adaptador Node (`servidor/`). O endereço `minha-vida.minha-vida-app.workers.dev` continua, só como porta de entrada: repassa tudo ao notebook pelo túnel que já existe. O app novo usa a mesma API e a mesma sincronização (`rev` + merge de 3 vias).

## Regras fixas

- Nada de WebView para telas do app. O login do Google abre no navegador do sistema (Custom Tab) e volta por código de uso único com PKCE.
- O servidor escuta só em `127.0.0.1`. Nenhuma porta aberta no roteador.
- Campo desconhecido de um item nunca se perde: o app guarda e devolve o JSON inteiro.
- Segredos fora do git e fora da tela. O repositório é público: arte de terceiros também fica fora.
- O que está no ar não muda até a virada. D1 e KV ficam intactos depois dela, como volta garantida.
- Interface em português, sem emoji, sem verde, identidade KŌBŌ 98, alvos de toque de 48 dp, abas Hoje, Rami, Agenda, Tarefas, Mais.

## O ciclo (loop)

| Peça | Aqui |
|---|---|
| Gatilho | fatia seguinte em `ESTADO.md` |
| Contexto | `ESTADO.md` + consulta ao codegraph pelos símbolos da fatia, nunca o arquivo inteiro |
| Ação | uma fatia por vez, com teste |
| Verificação | `ferramentas/portao.sh` (tudo automático, falha com código diferente de zero) |
| Memória | `ESTADO.md` (feito, falta, armadilhas) e um commit por fatia |
| Parada | portão verde e critérios abaixo provados; ou 3 falhas seguidas na mesma causa: registrar e mudar de caminho |

Paridade com o app atual: os testes geram casos rodando o JavaScript original e o Kotlin tem de dar o mesmo resultado.

## Fatias e critério de pronto

1. **Servidor** (`servidor/`): D1 sobre SQLite, KV em pasta, estáticos com os mesmos cabeçalhos, agendador, `waitUntil`. Pronto: testes próprios, os testes antigos e um pedido de cada rota passando com cópia dos dados reais.
2. **Entrada do app** (`/auth/app`, `/auth/app/trocar`): Pronto: código serve uma vez, vence em 2 min, e verificador errado é recusado.
3. **Núcleo Kotlin** (`android/nucleo`, JVM puro): merge3, datas, repetição, categorias, FSRS, leitura rápida, fila de sincronização. Pronto: mesmos resultados do JavaScript nos casos gerados.
4. **Base do app** (`android/app`): tema KŌBŌ 98, navegação, armazenamento local, sincronização, login, notificações.
5. **Telas**: Hoje, Tarefas, Agenda, Finanças, Hábitos, Notas, Estudos, ZZZ, Rami/Hermes, Ajustes.
6. **Prova no emulador**: cada tela abre, cria, edita, conclui e funciona sem internet, com dados de teste e sem erro no logcat.
7. **Virada**: segredos no notebook, cópia final com contagem linha a linha, porta de entrada publicada, backup e vigia novos, volta ensaiada.

## Falhas prováveis que precisam de teste

- Duas edições do mesmo item no celular e no servidor (409 e merge).
- App fechado no meio de um envio: a fila sobrevive e não duplica.
- Notebook desligado: o app abre, mostra os dados e guarda as mudanças.
- Virada de dia com o app aberto: "hoje" muda.
- Resposta da Rami interrompida pela queda da rede: retoma sem repetir texto.

## Versão desktop (pedido do dono em 22/12/2026, faz parte da entrega)

O app precisa ter versão para computador. Não é o app do celular esticado: a composição de desktop é própria (menu lateral, mais de uma coluna, teclado e mouse), com a mesma identidade, os mesmos dados e a mesma conta.

- **Até ela existir,** o PC usa a versão web, que continua no ar pelo mesmo servidor depois da virada. Ela não pode quebrar.
- **Como:** Compose Multiplatform (alvo desktop estável; 1.13.0 consultada em 22/12), reaproveitando `:nucleo` (sem nada de Android) e as telas e peças que não usam Android. Primeiro instalador: `.deb`, para o Ubuntu do notebook. O de Windows só pode ser gerado num Windows: quem faz é o GitHub (`docs/nativo/WINDOWS.md`).
- **O que é preso ao Android e precisa de par no desktop:** sessão no Keystore, rede e sincronização em segundo plano, login (navegador do sistema e volta por endereço local), avisos, seletor de arquivos, data e hora, gravação de voz, leitura em voz alta, compartilhar, atualização.
- **Quando:** depois de juntar as seis fatias e estabilizar o Android. Mover as telas para um módulo comum antes disso daria conflito com os seis ramos.
- **Pronto quando:** instala pelo `.deb`, entra com o Google, todas as áreas funcionam em 1366 e 1920 px, atalhos de teclado (busca com Ctrl K, novo, voltar com Esc), fecha e reabre sem perder nada, sem rede também, e o que muda no PC aparece no celular e vice-versa.
