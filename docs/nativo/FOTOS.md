# Fotos de tela sem emulador (piloto)

Uma tela só: a conversa com um pedido de aprovação, da própria Rami e de um agente, em tamanho de celular e de computador. Rodam no `bancada.sh rapido`, em segundos.

- A cena é uma só: `android/fotos/Cena.kt`, com dados fixos. Testes: `FotosTest.kt` em `app` (Robolectric, Android 16) e em `desktop`.
- Referências: `android/app/src/test/fotos` e `android/desktop/src/test/fotos`. A comparação não aceita nenhum ponto diferente.
- O app tem um tema só. "Nos dois temas" virou: com o Android no claro e no escuro, a imagem tem de ser a mesma.
- Mudou a tela de propósito? O `rapido` falha e diz onde está a imagem com referência, diferença e resultado. **Abra e olhe.** Só depois troque a referência: `ferramentas/bancada.sh compilar :app:testDebugUnitTest :desktop:test --tests 'app.minhavida.FotosTest' -Pmv.fotos=gravar`, e ponha a imagem no mesmo commit. Nunca troque sem abrir.
- As do computador só rodam no notebook: a letra sai um pouco diferente em cada sistema.
- Foto não prova notificação, teclado, voz, login nem toque: isso continua no emulador, na tela virtual e no Windows.
- Versões: Roborazzi 1.83.0 e Robolectric 4.18.1, com Kotlin 2.5.0, AGP 9.5.3 e Compose 1.13.0. No computador, o suporte do Roborazzi é experimental.
