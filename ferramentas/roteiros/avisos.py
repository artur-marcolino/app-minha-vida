"""Notificações no Android, com push de verdade pelo Google: o texto da Rami, tocar abre a conversa, aprovar e recusar pelos botões, outro aparelho, vencido e sem rede. Precisa de internet."""
from comum import *

def mandar(t): tocar('Fale com a Rami'); escrever(t); tocar('Enviar mensagem'); time.sleep(1.5)
def pedir(t):
    """Pede com o app fora da frente; espera a notificação e abre a cortina sem as outras em cima."""
    velhos = {a[0] for a in aviso('ok-')}; reabrir(); mandar('trabalho aprovar ' + t); casa(); v = ate(lambda: {a[0] for a in aviso('ok-')} - velhos, 45); cortina(); return ok(f'{t}: o pedido chega como notificação', v)
def botao(nome):
    """O texto exato: títulos também têm a palavra."""
    l = ate(lambda: [x for x in ver().splitlines() if re.search(r'\)\s+' + nome + '$', x)], 8)
    if not l: return ok(f'botão {nome} à vista', False)
    x1, y1, x2, y2 = map(int, re.findall(r'\d+', l[0])[:4]); return (x1 + x2) // 2, (y1 + y2) // 2
def apertar(nome, vezes=1):
    p = botao(nome)
    if isinstance(p, tuple): adb('shell', '; '.join([f'input tap {p[0]} {p[1]}'] * vezes)); time.sleep(.5)
vistos = set()
def outro_aparelho(sim):
    p = ate(lambda: [x for x in http('GET', '/api/hermes/avisos?desde=1')['pedidos'] if x['id'] not in vistos], 20)[-1]; vistos.add(p['id']); http('POST', f"/api/hermes/execucoes/{p['run']}/aprovacao", {'request_id': p['id'], 'escolha': 'once' if sim else 'deny'})

@bloco
def preparar():
    ok('abre', abrir(limpo=True)); teste('avisos?v=1'); ok('aparelho registrado para receber avisos', ate(lambda: 'avisos.endereco' in adb('shell', 'run-as', PACOTE, 'cat', 'shared_prefs/prefs.xml'), 15) if 'debug' in (os.environ.get('MV_APK') or 'debug') else time.sleep(8) or True); tocar('Rami')
@bloco
def mensagem():
    mandar('trabalho de gastos'); espera('Aviso quando ficar pronto', 25); casa(); a = ate(lambda: aviso('Terminou o'), 60)
    ok('a mensagem da Rami vira notificação, com o texto', a, avisos()); ok('uma só', len(avisos()) == 1, avisos()); cortina(); foto('01-mensagem')
    tocar('Terminou o'); ok('tocar abre a conversa', espera('Fale com a Rami', 10) and espera('Terminou o', 10)); ok('e tira o aviso da barra', ate(lambda: not avisos(), 8), avisos())
@bloco
def aprovar_com_toque_duplo():
    n = len(decisoes()); pedir('um'); foto('02-pedido'); apertar('Aprovar', 2); ok('o aviso sai', ate(lambda: not aviso('ok-'), 15)); ok('aprovou uma vez só', decisoes()[n:] == ['once'], decisoes()); cortina(False)
@bloco
def recusar():
    n = len(decisoes()); pedir('dois'); apertar('Recusar'); ok('o aviso sai', ate(lambda: not aviso('ok-'), 15)); ok('a recusa chega', decisoes()[n:] == ['deny'], decisoes()); cortina(False)
@bloco
def respondido_em_outro_aparelho():
    pedir('tres'); outro_aparelho(True); ok('o aviso some sozinho', ate(lambda: not aviso('ok-'), 30)); cortina(False)
@bloco
def vencido():
    pedir('quatro'); teste('avisos?v=0'); outro_aparelho(False); n = decisoes(); apertar('Aprovar'); ok('diz que já não vale', ate(lambda: aviso('já expirou ou já foi respondido'), 12), avisos()); ok('e não aprova nada', decisoes() == n); foto('03-vencido'); teste('avisos?v=1'); tocar('Precisa do seu OK'); cortina(False)
@bloco
def sem_rede():
    pedir('cinco'); n = decisoes(); emu('rede', 'off'); adb('reverse', '--remove-all')
    try: apertar('Aprovar'); ok('diz que não foi enviado', ate(lambda: aviso('Não foi enviado') or aviso('Não consegui confirmar') or aviso('não confirmou'), 15), avisos()); ok('e nada foi aprovado', decisoes() == n)
    finally: emu('rede', 'on'); adb('reverse', 'tcp:8790', 'tcp:8790')
    time.sleep(4); cortina(); apertar('Aprovar'); ok('com a rede de volta, o mesmo botão funciona', ate(lambda: decisoes()[len(n):] == ['once'], 15), decisoes()); cortina(False)
fim()
