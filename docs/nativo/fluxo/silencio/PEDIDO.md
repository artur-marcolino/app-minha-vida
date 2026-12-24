# Tarefa: silenciar as mensagens da Rami por uma hora

- **F1. Silenciar.** Em Ajustes, na janela de avisos: "Silenciar por 1 hora" e "Voltar a avisar". Enquanto vale, a tela mostra até que horas. Vale só neste aparelho, sobrevive a fechar o app e acaba sozinho.
- **F2. Respeitar.** Durante o silêncio, mensagem da Rami não notifica no Android (também com o app fora da memória), no Linux e no Windows. Pedido de aprovação continua chegando, com os botões. A mensagem fica na conversa e não é notificada depois.

Fica fora: "Até amanhã às 7h", outros tempos e silenciar em todos os aparelhos.

**Pronto quando:**

1. A regra (até quando vale, o texto mostrado, a hora em que acaba) é função pura no núcleo, com teste, inclusive passando da meia-noite.
2. No emulador, pela tela de Ajustes: silenciar mostra até que horas; fechar e abrir o app mantém; "Voltar a avisar" tira.
3. No emulador, em silêncio: a mensagem não vira notificação, com o app aberto noutra área e com ele fora da memória, e está na conversa; o pedido de aprovação chega com os botões. Terminado o silêncio, a mensagem que chegou durante ele não é notificada, e a seguinte é.
4. No Linux (GNOME) e no Windows (máquina do GitHub): em silêncio a mensagem não notifica e o pedido sim; com "Voltar a avisar", a mensagem seguinte notifica.
5. A bateria completa passa no commit final.
