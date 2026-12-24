# Silenciar as mensagens da Rami por uma hora

Pedido em 24/12/2026: "silenciar as mensagens da Rami por uma hora". Ramo `silencio-2`, a partir de `955e5a6`.
Agora: F2, calar a mensagem em `avisos/Avisos.kt` e `AvisosPc.kt`, com a F1 esperando o Windows.

| Nº | Função | Pronto quando | Android | Linux | Windows | Roteiro | Commit |
|---|---|---|---|---|---|---|---|
| F1 | Silenciar por 1 hora, em Ajustes | "Silenciar por 1 hora" mostra até que horas; fechar e abrir o app mantém; "Voltar a avisar" tira; acaba sozinho. Regra pura no núcleo, com teste, inclusive passando da meia-noite | provada | provada | esperando Windows | silenciar | F1 |
| F2 | Respeitar o silêncio | Em silêncio a mensagem não vira notificação (no Android também com o app fora da memória) e está na conversa; o pedido de aprovação chega com os botões. Depois do silêncio, a que chegou durante ele não é notificada, e a seguinte é | fazendo | fazendo | a fazer | silencio-avisos | |

Fica fora: "Até amanhã às 7h", outros tempos e silenciar em todos os aparelhos.

## Evidência
- F1 regra: `android/nucleo/.../SilencioTest.kt`, 6 testes (uma hora, meia-noite, virada do ano, voltar a avisar, entrega atrasada, relógio atrasado).
- F1 Android: `bancada.sh usar python3 ferramentas/roteiros/silenciar.py` com o APK encolhido, 20 ok, 0 falhas, 24/12.
- F1 Linux: `tela-pc.sh ferramentas/roteiros/silenciar.pc.sh`, 12 ok, 0 falhas, 24/12.

## Notas
- O silêncio fica guardado como começo e fim, e não só como fim: uma mensagem que terminou durante ele mas só é entregue depois (celular sem rede, nova tentativa do servidor, pergunta de 8 em 8 s do computador) também não pode ser notificada.
- A janela de avisos cresceu com o botão, e no computador SOBRE.TXT passou para a coluna da esquerda. `atualizar.ps1` clica no botão "Atualizar" por posição: o ponto mudou de 640,510 para 200,510. O de `prova-windows.ps1` continua, porque clica na versão 1.3.0.
- Os roteiros não esperam uma hora: no emulador o relógio do aparelho é atrasado antes de silenciar e acertado depois; no computador o arquivo de preferências recebe o mesmo silêncio, começado há 59 min.
