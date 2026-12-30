"""As peças comuns do app novo, ao vivo, sem conta: menu, folha, aviso, voltar, teclado, barras."""
from novo_comum import *
L, A = tamanho()
abrir_vitrine(); ok(espera('Finanças', 20), 'a vitrine abre'); time.sleep(1.2); foto('v1')
# menu pelo botão, e fechar pelos três caminhos
toca('Menu'); ok(espera('Nova conversa'), 'o menu abre pelo botão'); time.sleep(.5); foto('v2-menu'); toca('Fechar'); ok(espera('Nova conversa', some=True), 'fecha pelo x')
for n in range(4): arrasta(L * .3, A * (.2 + .15 * n), L * .8, A * (.2 + .15 * n), 180); ok(espera('Nova conversa', 3), f'o menu abre puxando da esquerda ({n + 1})'); tela(300, 2000); arrasta(L * .7, A * .5, L * .2, A * .5, 180); ok(espera('Nova conversa', 3, some=True), f'e fecha puxando de volta ({n + 1})')
toca('Menu'); espera('Nova conversa'); toca_em(L * .95, A * .6); ok(espera('Nova conversa', some=True), 'fecha tocando fora')
toca('Menu'); espera('Nova conversa'); voltar(); ok(espera('Nova conversa', some=True), 'fecha pelo voltar do Android')
arrasta(L * .3, A * .5, L * .4, A * .5, 700); time.sleep(.6); ok(not achar('Nova conversa'), 'puxar pouco e devagar não abre')
# abrir de dentro do que foi tocado e voltar
toca('Energia'); ok(espera('Conta 3'), 'a tela abre saindo da linha'); time.sleep(.5); foto('v3-dentro'); ok(achar('Voltar') and not achar('Menu'), 'o botão vira voltar')
arrasta(L * .5, A * .8, L * .5, A * .4, 250); time.sleep(.5); ok(not achar('Voltar'), 'descendo, o botão do alto sai'); foto('v4-descendo')
arrasta(L * .5, A * .4, L * .5, A * .5, 250); time.sleep(.5); ok(achar('Voltar'), 'subindo um pouco, ele volta')
arrasta(2, A * .5, L * .5, A * .5, 250); ok(espera('Energia') and espera('Conta 3', some=True), 'o gesto de voltar do Android volta para a de baixo')
toca('Energia'); espera('Conta 3'); voltar(); ok(espera('Energia') and espera('Conta 3', some=True), 'e a tecla também')
# folha: arrastar para baixo fecha, pouco volta; rola por dentro; teclado
toca('Marcar'); ok(espera('Opção 1'), 'a folha abre'); time.sleep(.6); foto('v6-folha'); topo = achar('Opção 1')['b'][1]
arrasta(L * .5, topo, L * .5, topo + d(40), 500); time.sleep(.6); ok(achar('Opção 1') and abs(achar('Opção 1')['b'][1] - topo) < 6, 'puxar pouco e devagar: a folha volta ao lugar')
arrasta(L * .5, A * .9, L * .5, A * .6, 300); time.sleep(.6); ok(achar('Opção 14') and (not achar('Opção 1') or achar('Opção 1')['b'][1] < topo - d(60)), 'a folha rola por dentro')
arrasta(L * .5, A * .5, L * .5, A * .9, 250); time.sleep(.8); ok(achar('Opção 1'), 'puxar com a folha rolada só rola de volta')
toca('Nome na folha'); time.sleep(1.2); c = achar('Nome na folha'); ok(c and c['b'][3] < A * .65, 'com o teclado, o campo da folha fica à vista'); foto('v7-folha-teclado'); voltar(); time.sleep(.5)
arrasta(L * .5, topo, L * .5, topo + d(260), 160); ok(espera('Opção 1', some=True), 'jogar a folha para baixo fecha')
toca('Marcar'); espera('Opção 1'); voltar(); ok(espera('Opção 1', some=True), 'o voltar fecha a folha')
toca('Deixar'); ok(espera('Apagar a conta?'), 'a confirmação abre'); toca('Apagar'); ok(espera('Apagada'), 'e faz o que promete')
toca('Adiar'); ok(espera('Desfazer'), 'o aviso tem desfazer'); toca('Desfazer'); ok(espera('Voltou'), 'desfazer funciona'); ok(espera('Voltou', 8, some=True), 'o aviso some sozinho')
# teclado e caixa
e = [x for x in tela() if x['campo']][0]; toca_em((e['b'][0] + e['b'][2]) / 2, (e['b'][1] + e['b'][3]) / 2); time.sleep(1.2); escreve('27 mercado'); time.sleep(.5); foto('v5-teclado'); c = [x for x in tela() if x['campo']]
ok(c and c[0]['b'][3] < A * .72, 'com o teclado, a caixa sobe para cima dele'); ok(achar('Enviar'), 'com texto, aparece o enviar'); toca('Enviar'); time.sleep(.4); c = [x for x in tela() if x['campo']]; ok(c and c[0]['t'] in ('', 'Lançar um gasto'), 'enviar esvazia a caixa'); voltar()
fim()
