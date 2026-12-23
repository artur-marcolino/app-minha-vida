# Estado do ciclo

Leia isto antes de começar uma fatia; atualize ao terminar. O plano está em `PLANO.md`, o briefing em `CONSTRUTOR.md`.

## Feito e provado

- **Servidor no notebook:** testes próprios e os antigos passam (240); ensaio com cópia real (253 anexos, todas as rotas de leitura); serviço `minha-vida-app` ligado em modo sombra (`MV_AGENDA=0`).
- **Porta de entrada:** `minha-vida-porta.minha-vida-app.workers.dev` alcança o notebook (cerca de 0,18 s); com o serviço parado responde 503 em português.
- **Núcleo:** merge e leitura rápida iguais ao JavaScript (2.400 e 270 casos); sincronização com rede caindo, conflito, recusa, resposta perdida.
- **App:** login por código (falta provar com o Google de verdade), Hoje, Tarefas, Mais, Ajustes, avisos (provados no emulador pelo Google), backup, atualização pelo servidor.

## Falta

- Fatias dos construtores: Agenda e Busca, Finanças, Hábitos e Notas, Estudos, ZZZ e Planos, Rami. Juntar, conferir cada relatório e rodar tudo de novo.
- Prova final no emulador com o APK de verdade (R8) e com o app no celular do dono.
- **Versão desktop** (pedido do dono, seção própria no `PLANO.md`): depois de juntar as fatias. A web continua servindo o PC até lá.
- Cópia fora de casa (cifrada) e virada.

## Armadilhas

- `/saude` de outra pessoa na mesma porta parece sucesso: confira a versão. O servidor de teste usa 8790; o serviço, 8795.
- O serviço roda com `TZ=UTC`, como a Cloudflare. O servidor de teste usa São Paulo só porque os dados de exemplo são criados no próprio processo.
- `pm clear` seguido de abrir às vezes fecha o app no emulador: o `emu.py` tenta de novo.
- O D1 mostra linhas de `hermes_arq` de conversas apagadas? Não confie na contagem: `trazer.mjs` confere tamanho por tamanho.
- Animação contínua (`rememberInfiniteTransition`) redesenha a tela a cada quadro mesmo quando nada muda. A Rami fazia isso: parada no Hoje eram 267 quadros em 10 s e o emulador a 930% de CPU; acordando só na troca de pose, 15 quadros e 83%. Animação em degraus usa `delay` até a próxima troca. Meça com `dumpsys gfxinfo`.
- Gradle e Kotlin ficavam com quase 7 GB parados. O limite está em `~/.gradle/gradle.properties` (vale para todas as oficinas).
