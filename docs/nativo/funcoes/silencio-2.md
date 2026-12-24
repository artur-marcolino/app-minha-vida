# Silenciar as mensagens da Rami por uma hora

Pedido em 24/12/2026: "silenciar as mensagens da Rami por uma hora". Ramo `silencio-2`, a partir de `955e5a6`.
Agora: F1, a regra no núcleo e a janela de avisos em Ajustes.

| Nº | Função | Pronto quando | Android | Linux | Windows | Roteiro | Commit |
|---|---|---|---|---|---|---|---|
| F1 | Silenciar por 1 hora, em Ajustes | "Silenciar por 1 hora" mostra até que horas; fechar e abrir o app mantém; "Voltar a avisar" tira; acaba sozinho. Regra pura no núcleo, com teste, inclusive passando da meia-noite | fazendo | fazendo | a fazer | silenciar | |
| F2 | Respeitar o silêncio | Em silêncio a mensagem não vira notificação (no Android também com o app fora da memória) e está na conversa; o pedido de aprovação chega com os botões. Depois do silêncio, a que chegou durante ele não é notificada, e a seguinte é | a fazer | a fazer | a fazer | silencio-avisos | |

Fica fora: "Até amanhã às 7h", outros tempos e silenciar em todos os aparelhos.

## Evidência

## Notas
- O silêncio fica guardado como começo e fim, e não só como fim: uma mensagem que terminou durante ele mas só é entregue depois (celular sem rede, nova tentativa do servidor, pergunta de 8 em 8 s do computador) também não pode ser notificada.
