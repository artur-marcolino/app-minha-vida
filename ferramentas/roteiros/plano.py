"""Uso do plano e raciocínio da Rami na conversa, com letra grande e tela estreita."""
from comum import *
def pref(): return http('GET', '/api/hermes/preferencias')['preferencias']
def falar(t):
    n = len(hermes()); tocar('Fale com a Rami'); escrever(t); tocar('Enviar mensagem'); ate(lambda: len(hermes()) > n); fechar_teclado(); sossegado(); return hermes()[-1]
def outra_vez(): voltar(); tocar('Hoje'); tocar('Rami'); quieta()
def medida(larg, letra): adb('shell', 'wm', 'density', str(1080 * 160 // larg) if larg else 'reset'); adb('shell', 'settings', 'put', 'system', 'font_scale', letra); time.sleep(.5); quieta(500)

@bloco
def mostrador():
    medida(0, '1.0'); abrir(limpo=True); tocar('Rami'); ok('5 horas e semana', espera('Uso do plano Claude: 5 horas em 40%, renova') and tem('semana em 22%')); foto('01-plano')
    for cena, q in (('cheio', '96%'), ('renovou', 'sem leitura nova'), ('vazio', 'sem leitura')): teste('uso?cena=' + cena); outra_vez(); ok('mostrador ' + cena, espera(q, 10))
    teste('uso?cena=bom')
@bloco
def raciocinio():
    r = falar('oi'); ok('padrão sai sem raciocínio', r['esforco'] == 'none', r); tocar('Quem responde'); tocar('Muito alto'); ok('grava só na Rami', ate(lambda: pref()['rami']['esforco'] == 'xhigh') and pref()['claude']['esforco'] == 'padrao', pref()); foto('02-folha')
    voltar(); r = falar('de novo'); ok('a execução leva o esforço escolhido', r['esforco'] == 'xhigh', r); tocar('Quem responde'); tocar('Mínimo'); ok('volta ao padrão', ate(lambda: pref()['rami']['esforco'] == 'none')); voltar()
@bloco
def tela_estreita_e_letra_grande():
    try:
        for larg, letra in ((360, '1.0'), (320, '1.5')):
            medida(larg, letra); matar(); abrir(); tocar('Rami'); ok(f'mostrador em {larg} dp, letra {letra}', espera('Uso do plano Claude')); foto(f'03-{larg}'); ok('botões da conversa à vista', tem('Quem responde') and tem('Gravar áudio'))
    finally: medida(0, '1.0')
fim()
