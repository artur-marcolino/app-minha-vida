# Fotos de tela sem emulador

Rodam no `bancada.sh rapido`, em segundos. Duas partes:

- **Conversa com um pedido de aprovação**, da Rami e de um agente: `android/fotos/Cena.kt`, `FotosTest.kt` em `app` (Robolectric, Android 16) e em `desktop`.
- **Todas as áreas**, com dados de exemplo (`android/fotos/exemplo.json`): `android/fotos/CenaTelas.kt`, `TelasTest.kt`. No celular, em celular estreito com letra grande e no computador (menos ZZZ, cuja arte chega em outra hora a cada vez). Área nova entra em `CenaTelas.TODAS`.
- As telas olham o relógio. Nos testes ele fica parado em 23/12/2026, 10h (`android/fotos/relogio.c`, compilado pelo Gradle com o `gcc`): a foto de amanhã é igual à de hoje. A libfaketime não serve: para também o relógio que conta tempo, e o Java gira em falso.
- Referências: `android/app/src/test/fotos` e `android/desktop/src/test/fotos`. A comparação não aceita nenhum ponto diferente.
- O app tem um tema só. "Nos dois temas" virou: com o Android no claro e no escuro, a imagem tem de ser a mesma.
- Mudou a tela de propósito? O `rapido` falha e diz onde está a imagem com referência, diferença e resultado. **Abra e olhe.** Só depois troque a referência: `ferramentas/bancada.sh compilar :app:testDebugUnitTest :desktop:test -Pmv.fotos=gravar`, e ponha a imagem no mesmo commit. Nunca troque sem abrir.
- As do computador só rodam no notebook: a letra sai um pouco diferente em cada sistema.
- Foto não prova notificação, teclado, voz, login nem toque: isso continua no emulador, na tela virtual e no Windows.
- Versões: Roborazzi 1.83.0 e Robolectric 4.18.1, com Kotlin 2.5.0, AGP 9.5.3 e Compose 1.13.0. No computador, o suporte do Roborazzi é experimental.
