"""A Mesa no emulador, contra o servidor de teste, com o dedo: abrir e apontar, editar, mudar a ordem, juntar, guardar deslizando, falar da peça, sem rede, fechar e abrir, a decisão e o interruptor. Cada passo confere o que o servidor guardou.
MV_SO=editar,juntar escolhe os pedaços."""
import datetime
from novo_comum import *
SO = [x for x in os.environ.get('MV_SO', '').split(',') if x]
def ate(f, s=10):
    fim_ = time.time() + s
    while True:
        v = f()
        if v or time.time() > fim_: return v
        time.sleep(.15)
def mesa(q=''): return teste('mesa' + ('?' + q if q else ''))
def peca(t): return next((p for p in mesa()['pecas'] if p['titulo'] == t), None)
def lugares(): return {x['id']: x for t in mesa()['telas'] if t['tela'] == 'celular' for x in json.loads(t['lugares'])}
def ultima(): return str(teste('hermes')[-1])
def quantas(): return len(teste('hermes'))
def sossego(s=40): return ate(lambda: teste('sossego')['livre'], s)
def teclado(): return 'mInputShown=true' in adb('shell', 'dumpsys', 'input_method')
def caixa_da(t): e = espera('Peça ' + t, 6); return e['b'] if e else None
def pelo_punho(t, x, y, ms=900): b = caixa_da(t); arrasta(b[0] + d(24), b[1] + d(26), x, y, ms); time.sleep(.9)
def manda(t, campo): toca(campo); ate(teclado, 6); escreve(t); time.sleep(.15); toca('Enviar')
def assunto(titulo, *falas):
    c = http('POST', '/api/hermes/conversas', {'titulo': titulo}); http('PATCH', f"/api/hermes/conversas/{c['id']}", {'titulo': titulo})
    for f in falas: http('POST', f"/api/hermes/conversas/{c['id']}/enviar", {'texto': f}); sossego(); time.sleep(.5)
    return c['id']
def ordem(): l = lugares(); return [i for i in sorted(l, key=lambda i: l[i]['o']) if l[i]['on']]
MES, NOV, CAFE = 'Gastos do mês', 'Gastos de novembro', 'comprar café'
BLOCOS = []
def bloco(f): BLOCOS.append(f); return f

@bloco
def abre():
    ok(espera('Peça ' + MES, 15), 'o app abre na Mesa, com as peças de verdade'); ok(achar('Peça ' + NOV) and achar('Peça ' + CAFE), 'com a tarefa que ela criou'); ok(ate(lambda: len(ordem()) >= 3, 6), 'a arrumação subiu'); foto('mesa-abre')
@bloco
def editar():
    """Mudar um número refaz a conta, sem mensagem; Desfazer devolve."""
    n = quantas(); toca(MES); ok(espera('Tirar ' + MES, 5), 'tocar abre e aponta'); time.sleep(.6); foto('mesa-aberta'); toca('Luz: R$ 140,00. Editar'); ate(teclado, 6); time.sleep(.5); foto('mesa-editando')
    escreve('200'); emu.teclas(66); ok(ate(lambda: 'R$ 200,00' in str(peca(MES)['edicao']), 8), 'escreveu 200, e fica R$ 200,00'); ok(espera('R$ 1.119,90', 4), 'com o total refeito na hora'); ok(espera('Desfazer: mudar Luz', 5), 'com o desfazer à vista'); time.sleep(.5); foto('mesa-editada')
    toca('Desfazer: mudar Luz'); ok(ate(lambda: not peca(MES)['edicao'], 8), 'desfazer devolve o de antes'); ok(quantas() == n, 'e nada disso chamou a Rami'); voltar()
@bloco
def ordenar():
    n = quantas(); antes = ordem(); a, b = antes[0], antes[-1]; nome = {p['id']: p['titulo'] for p in mesa()['pecas']}; alvo = caixa_da(nome[a]); pelo_punho(nome[b], alvo[0] + d(24), alvo[1] - d(6)); ok(ate(lambda: ordem()[0] == b, 6), 'levar pelo punho muda a ordem'); foto('mesa-ordem')
    ok(quantas() == n, 'sem chamar a Rami'); toca('Desfazer: mover ' + nome[b]); ok(ate(lambda: ordem() == antes, 6), 'e o desfazer devolve')
@bloco
def juntar():
    a = caixa_da(MES); pelo_punho(NOV, a[0] + (a[2] - a[0]) / 2, (a[1] + a[3]) / 2, 1200); ok(ate(lambda: any(i.startswith('jt_') for i in ordem()), 6), 'soltar no meio da outra junta'); ok(espera('O que mais muda é Mercado', 6), 'e ela compara sem chamar ninguém'); foto('mesa-juntas')
    toca('Separa'); ok(ate(lambda: not any(i.startswith('jt_') for i in ordem()), 6) and espera('Peça ' + NOV, 5), 'Separa devolve as duas'); voltar() if achar('Tirar ' + MES) or achar('Tirar ' + NOV) else None
@bloco
def deslizar():
    b = caixa_da(CAFE); y = (b[1] + b[3]) / 2; arrasta(b[0] + d(110), y, b[0] + d(330), y, 260); ok(ate(lambda: peca(CAFE)['guardada'], 8), 'deslizar guarda na lista'); time.sleep(.8); ok(not achar('Peça ' + CAFE), 'e ela sai da mesa'); foto('mesa-guardada')
    toca('Desfazer: guardar ' + CAFE); ok(espera('Peça ' + CAFE, 6) and ate(lambda: not peca(CAFE)['guardada'], 6), 'o desfazer traz de volta')
@bloco
def falar():
    """Falar da peça apontada: vai à conversa dela, uma mensagem só, e a peça ganha versão nova no mesmo lugar."""
    n = quantas(); toca(MES); espera('Tirar ' + MES, 5); manda('refaz isso, os gastos', 'O que fazer com isso?'); ok(ate(lambda: json.loads(peca(MES)['conteudo']).get('v') == 2, 20), 'refaz isso traz a versão nova da mesma peça'); ok(quantas() == n + 1, 'com uma mensagem só'); sossego()
    u = ultima(); ok('Na mesa ele aponta' in u and MES in u, 'e a Rami soube o que ele apontou: ' + u[:300]); ok(espera('versão 2', 10), 'a peça diz que é a versão 2'); time.sleep(.8); foto('mesa-refeita'); voltar() if achar('Tirar ' + MES) else None
@bloco
def sem_rede():
    teste('cair?ms=900000'); b = caixa_da(CAFE); y = (b[1] + b[3]) / 2; arrasta(b[0] + d(110), y, b[0] + d(330), y, 260); time.sleep(3); ok(not achar('Peça ' + CAFE), 'sem internet o gesto vale na tela'); foto('mesa-sem-rede')
    adb('shell', 'am', 'force-stop', PAC); emu.iniciar(); ok(espera('Peça ' + MES, 15) and not achar('Peça ' + CAFE), 'fechou e abriu sem internet: a mesa está como ele deixou'); teste('cair?ms=0'); ok(ate(lambda: peca(CAFE)['guardada'], 45), 'e sobe quando a rede volta')
@bloco
def decidir():
    """Uma pergunta que espera por ele vira peça, e o toque responde."""
    http('POST', f'/api/hermes/conversas/{CASA}/enviar', {'texto': 'precisa aprovar uma coisa'}); ok(espera('1 espera você', 15), 'o alto diz que algo espera por ele'); toca('1 espera você'); ok(espera('Peça Pede o seu OK', 6), 'e a peça está na mesa'); time.sleep(.8); foto('mesa-decidir')
    toca('Apagar'); ok(ate(lambda: not peca('Pede o seu OK'), 15), 'o toque responde e a peça sai'); sossego()
@bloco
def voz():
    """A conversa por voz abre da Mesa, no assunto da peça apontada, e devolve à Mesa."""
    adb('shell', 'pm', 'grant', PAC, 'android.permission.RECORD_AUDIO', ok=False); toca('Conversar por voz'); ok(espera('Ouvindo', 12) or espera('Encerrar', 3), 'abre a conversa por voz: ' + ' · '.join(textos())[:160]); time.sleep(.8); foto('mesa-voz'); voltar(); ok(espera('Peça ' + MES, 8), 'e voltar devolve à Mesa')
@bloco
def interruptor():
    ir_para('chat/ajustes'); e = espera('Mesa', 8)
    for _ in range(3):
        if e: break
        arrasta(300, 1500, 300, 800); time.sleep(.5); e = achar('Mesa')
    if not ok(e, 'o interruptor está em Ajustes'): return
    foto('mesa-ajustes'); toca('Mesa'); ok(ate(lambda: http('GET', '/api/hermes/mesa?tela=celular').get('ligada') is False, 8), 'desligar vale no servidor'); adb('shell', 'am', 'force-stop', PAC); emu.iniciar(); ok(espera('Fale com a Rami', 15), 'e o app volta a abrir na conversa'); foto('mesa-desligada'); mesa('v=1')

abrir_app(limpo=True); teste('zerar'); teste('demora?ms=300'); teste('porta?v=1'); mesa('v=1')
CASA = assunto('Casa', 'meus gastos do mês', 'os gastos de novembro', 'crie uma tarefa: comprar café')
adb('shell', 'am', 'force-stop', PAC); emu.iniciar(); espera('Menu', 10)
adb('shell', 'am', 'force-stop', PAC); emu.iniciar() # na primeira ele soube que a Mesa existe; é daqui em diante que abre nela
for f in BLOCOS:
    n_ = f.__name__.strip('_')
    if SO and n_ not in SO: continue
    print('--', n_, datetime.datetime.now().strftime('%H:%M:%S'), flush=True)
    if n_ != 'abre' and not achar('Peça ' + MES): ir_para('chat/mesa'); espera('Peça ' + MES, 10)
    try: f()
    except SystemExit: raise
    except Exception as x: ok(False, f'{n_} parou: {x!r}'[:200])
    teste('cair?ms=0'); sossego(6); teste('parar')
fim()
