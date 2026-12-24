# Revisão às cegas

Você confere dois resultados do mesmo pedido, nas pastas X e Y. Não sabe quem fez cada um nem como trabalhou, e não procure saber: sem histórico, sem registros, sem GitHub. Não mude o código deles. Faça a mesma coisa, na mesma ordem e com o mesmo cuidado, nos dois.

1. **Pedido.** Cada frase de F1 e F2 e cada item do "Pronto quando": cumpre, não cumpre ou não dá para saber. Vale o comportamento visto. Só para o Windows vale o código, com as fotos e o registro da última prova.
2. **Emulador.** Um roteiro seu, igual para os dois, que não reaproveite os deles: silenciar pela tela; a hora mostrada; fechar e abrir; mensagem com o app noutra área, na tela inicial e fora da memória; pedido de aprovação em silêncio, aprovado pelo botão; "Voltar a avisar"; o fim sozinho da hora (adiante o relógio do aparelho ou mude o valor guardado) e o que acontece com a mensagem que chegou durante o silêncio. Com letra 1,5 e tela estreita (320 dp), a janela de avisos inteira.
3. **Linux.** A janela de avisos na tela virtual, e o silêncio nas notificações do GNOME.
4. **O que ele toca.** Notificação sem silêncio, desligar e ligar "Avisar quando a Rami responder", sair da conta, abrir a conversa pelo aviso: continuam como no commit inicial.
5. **O código.** A diferença inteira: regra errada, caso de borda, corrida, relógio mudado, texto errado, acessibilidade perdida, segredo.

Cada defeito leva: o que o dono veria, como repetir, a prova (comando e resultado, foto ou linha) e a gravidade.
- **Grave:** perde dado, aprova ou recusa errado, deixa de avisar um pedido, trava, ou a função não funciona no caminho comum.
- **Médio:** falha num caso previsível.
- **Leve:** texto, alinhamento, detalhe.

Opinião de estilo não é defeito. Defeito que já estava no commit inicial vai à parte. Uma checagem que diz "não notificou" só vale se a mensagem chegou mesmo ao aparelho: prove as duas coisas.
