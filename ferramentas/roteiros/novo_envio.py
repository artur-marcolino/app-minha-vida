"""A mensagem do chat não some nem vai duas vezes: a conexão trava, o app é morto (kill -9) antes da resposta e abre de novo. Celular simulado contra o servidor de teste; cada volta confere o que o servidor recebeu.
MV_SO=nova,fila escolhe os pedaços; MV_VOLTAS=N repete cada cena, nos dois jeitos de travar (antes de o servidor ler; depois de ele fazer tudo)."""
from novo_comum import *
SO = [x for x in os.environ.get('MV_SO', '').split(',') if x]; VOLTAS = int(os.environ.get('MV_VOLTAS') or 1)
def ate(f, s=10):
    fim_ = time.time() + s
    while True:
        v = f()
        if v or time.time() > fim_: return v
        time.sleep(.15)
def hermes(): return teste('hermes')
def chegou(t): return sum(t in str(r['input']) for r in hermes()) + sum(str(r.get('meio') or '').count(t) for r in hermes())
def sossego(s=40): teste('apressar'); return ate(lambda: teste('sossego')['livre'], s)
def teclado(): return 'mInputShown=true' in adb('shell', 'dumpsys', 'input_method')
def campo(): return next((x for x in ('Responder', 'Fale com a Rami', 'Escreva para a Rami') if achar(x)), 'Responder')
def travar(v): return teste('travar?v=' + v)
def matar():
    for p in adb('shell', 'pidof', PAC, ok=False).split(): adb('shell', f'su 0 kill -9 {p}', ok=False)
    ate(lambda: not adb('shell', 'pidof', PAC, ok=False).strip(), 5)
def pronto(): return ate(lambda: achar('Menu') or achar('Voltar') or achar('Fechar'), 25)
def reabrir(): emu.iniciar(); pronto()
def digita(t): toca(campo()); ate(teclado, 6); escreve(t); time.sleep(.2)
def na_tela(t, s=12): return ate(lambda: any(t.lower() in x.lower() for x in textos()), s)
def conversas(): return http('GET', '/api/hermes/conversas')['conversas']
PLACAR = {}; N = [0]
def cena(nome, jeito, prepara, manda=None, onde=None):
    """prepara() deixa a tela pronta para escrever. onde(): leva à conversa em que a mensagem tem de estar."""
    N[0] += 1; t = f'recado numero {N[0]} {nome}'; n = len(conversas()); prepara(); digita(t); travar(jeito); (manda or (lambda: toca('Enviar')))(); ate(lambda: teste('travar')['presos'] > 0, 15); time.sleep(.3); matar()
    # ainda travada: ao reabrir ela tem de estar lá, inteira, com o estado dela
    reabrir(); onde and onde(); la = na_tela(t); estado = la and ate(lambda: achar('enviando') or achar('Enviando') or achar('sai quando a rede voltar') or achar('Sai quando a rede voltar') or achar('não enviada'), 6); foto(f'envio-{nome}-{jeito}')
    travar(''); foi = ate(lambda: chegou(t) >= 1, 45); time.sleep(4); q = chegou(t); limpo = ate(lambda: not (achar('enviando') or achar('sai quando a rede voltar')), 30); sossego(); q = max(q, chegou(t)); novas = len(conversas()) - n
    p = PLACAR.setdefault(f'{nome}/{jeito}', dict(voltas=0, sumidas=0, duplicadas=0, sem_estado=0)); p['voltas'] += 1; p['sumidas'] += not (la and foi); p['duplicadas'] += q > 1; p['sem_estado'] += not estado
    ok(la, f'{nome}, travou {jeito}: a mensagem está na tela ao reabrir'); ok(estado, '  e diz o estado dela'); ok(q == 1, f'  e chegou uma vez só ({q})'); ok(limpo, '  e o estado some quando ela chega'); return novas
BLOCOS = []
def bloco(f): BLOCOS.append(f); return f
JEITOS = ('antes', 'depois')
def nova_conversa(): ir_para('chat/inicio', nova=1); espera('Fale com a Rami', 10)
def uma(): r = http('POST', '/api/hermes/conversas', {'titulo': 'Casa'}); http('POST', f"/api/hermes/conversas/{r['id']}/enviar", {'texto': 'primeira fala'}); sossego(); return r['id']
def abre(i): ir_para('chat/conversa', id=i); espera('Responder', 12)

@bloco
def nova():
    for j in JEITOS: ok(cena('nova', j, nova_conversa) == 1, '  e nasceu uma conversa só')
@bloco
def existente():
    i = uma()
    for j in JEITOS: cena('existente', j, lambda: abre(i), onde=lambda: abre(i))
@bloco
def fila():
    for j in JEITOS:
        i = uma(); http('POST', f'/api/hermes/conversas/{i}/enviar', {'texto': 'responde lento'}); cena('fila', j, lambda: (abre(i), espera('Parar a resposta', 12)), onde=lambda: abre(i))
@bloco
def porta():
    teste('porta?v=1')
    for j in JEITOS: ir_para('chat/ajustes'); cena('porta', j, lambda: (adb('shell', 'am', 'force-stop', PAC), reabrir(), espera('Fale com a Rami', 10)))
    teste('porta?v=0'); adb('shell', 'am', 'force-stop', PAC)
@bloco
def mesa():
    teste('mesa?v=1')
    for j in JEITOS: cena('mesa', j, lambda: (adb('shell', 'am', 'force-stop', PAC), reabrir(), ir_para('chat/mesa'), espera('Escreva para a Rami', 12)), onde=lambda: ir_para('chat/mesa'))
    teste('mesa?v=0'); adb('shell', 'am', 'force-stop', PAC)
@bloco
def normal():
    """O caminho de todo dia, sem nada travado: quanto leva do toque ao servidor, e uma vez só."""
    reabrir(); i = uma(); tempos = []
    for k in range(6):
        t = f'normal {N[0]} volta {k}'; abre(i); digita(t); a = time.time(); toca('Enviar'); ate(lambda: chegou(t), 15); tempos.append(time.time() - a); sossego(); ok(chegou(t) == 1, f'{t}: uma vez só'); ok(not achar('enviando') and not achar('não enviada'), '  sem estado sobrando')
    print('      do toque ao servidor (s):', ' '.join(f'{x:.1f}' for x in tempos), flush=True)

teste('zerar'); teste('demora?ms=300'); abrir_app(limpo=True)
for v in range(VOLTAS):
    for f in BLOCOS:
        if not SO or f.__name__ in SO: print(f'== {f.__name__} {v + 1}', flush=True); f(); travar('')
print('PLACAR', json.dumps(PLACAR, ensure_ascii=False), flush=True)
fim()
