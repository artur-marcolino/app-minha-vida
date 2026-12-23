"""Notificações no Android, com push de verdade pelo Google: o texto da Rami, tocar abre a conversa, aprovar e recusar pelos botões, outro aparelho, vencido e sem rede. Precisa de internet."""
from comum import *

def mandar(t): tocar('Fale com a Rami'); escrever(t); tocar('Enviar mensagem'); time.sleep(1.5)
def sossegado():
    """Um pedido feito com a Rami ainda respondendo vira orientação, e não um trabalho novo."""
    ate(lambda: not [a for a in agentes().values() if a['estado'] in ('rodando', 'fila')], 30); time.sleep(2)
def pedir(t):
    """Um agente chamado t pede aprovação com o app fora da frente; a cortina fica aberta. O nome separa este aviso dos que sobraram."""
    sossegado(); reabrir(); mandar('trabalho aprovar chamado ' + t); casa(); v = ate(lambda: aviso('OK: ' + t.title()), 45); cortina(); return ok(f'{t}: o pedido chega como notificação', v, avisos())
sumiu = lambda t: ate(lambda: not aviso('OK: ' + t.title()), 25)
def botao(nome, de=''):
    """O texto exato: títulos também têm a palavra. Aviso recolhido não mostra os botões: abre pela seta dele."""
    def procura():
        t = [(list(map(int, re.findall(r'-?\d+', x)[:4])), x) for x in ver().splitlines()]; topo = sorted(p[1] for p, x in t if 'Precisa do seu OK' in x and de in x)
        if not topo: return
        fim_ = min([p[1] for p, x in t if ('Precisa do seu OK' in x or re.search(r'\{(Expand|Collapse|Expandir|Recolher)\}', x)) and p[1] > topo[0] + 60] or [9999]) # onde começa o aviso de baixo
        l = [p for p, x in t if re.search(r'\)\s+' + nome + '$', x) and topo[0] < p[1] < fim_]
        if l: return l[0]
        setas = [p for p, x in t if re.search(r'\{(Expand|Expandir)\}', x) and p[1] <= topo[0]] # a do próprio aviso ou a do grupo em que o Android o guardou
        if setas: p = max(setas, key=lambda p: p[1]); adb('shell', 'input', 'tap', str((p[0] + p[2]) // 2), str((p[1] + p[3]) // 2)); time.sleep(1)
    l = ate(procura, 16)
    if not l: return ok(f'botão {nome} à vista', False)
    return (l[0] + l[2]) // 2, (l[1] + l[3]) // 2
def apertar(nome, vezes=1, de=''):
    p = botao(nome, de)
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
    n = len(decisoes()); pedir('um'); foto('02-pedido'); apertar('Aprovar', 2, 'Um'); ok('o aviso sai', sumiu('um')); ok('aprovou uma vez só', decisoes()[n:] == ['once'], decisoes()); cortina(False)
@bloco
def recusar():
    n = len(decisoes()); pedir('dois'); apertar('Recusar', de='Dois'); ok('o aviso sai', sumiu('dois')); ok('a recusa chega', decisoes()[n:] == ['deny'], decisoes()); cortina(False)
@bloco
def respondido_em_outro_aparelho():
    pedir('tres'); outro_aparelho(True); ok('o aviso some sozinho', sumiu('tres')); cortina(False)
def limpar(): cortina(); emu('tocar', 'Clear all', quieto=True); cortina(False)
@bloco
def tocar_com_o_app_em_outro_lugar():
    """O toque leva à conversa certa de onde quer que o app esteja: noutra área, noutra conversa ou fora da memória."""
    for onde in ('noutra área', 'fora da memória'):
        limpar(); sossegado(); reabrir(); ir('RAMI|'); mandar('trabalho de contas'); time.sleep(3)
        if onde == 'noutra área': ir('HABITOS|'); ok('está em Hábitos', espera('Hábitos') and not tem('Fale com a Rami')) # antes de a mensagem chegar: com a conversa à vista ela nem vira aviso
        casa(); ok(f'{onde}: a mensagem chega', ate(lambda: aviso('Terminou o'), 60), avisos())
        if onde == 'fora da memória': adb('shell', 'am', 'kill', PACOTE); ate(lambda: not adb('shell', 'pidof', PACOTE).strip(), 8)
        cortina(); tocar('Terminou o'); ok(f'{onde}: tocar abre a conversa', espera('Fale com a Rami', 12) and espera('Terminou o', 10)); cortina(False)
@bloco
def dois_pedidos_ao_mesmo_tempo():
    """Cada botão responde ao seu pedido: aprova o primeiro, que não é o de cima, e recusa o outro."""
    limpar()
    for nome in ('alfa', 'beta'): reabrir(); ir('RAMI|'); mandar('trabalho aprovar chamado ' + nome); casa(); ok(f'{nome}: o pedido chega', ate(lambda: aviso('OK: ' + nome.title()), 45), avisos())
    for nome, bot, fala in (('Alfa', 'Aprovar', 'Relatório pronto'), ('Beta', 'Recusar', 'negou')):
        cortina(); apertar(bot, de=nome); ok(f'{bot} no aviso de {nome} vale para {nome}', ate(lambda: fala in agentes()[nome]['resultado'], 25), {k: (v['estado'], v['resultado'][:60]) for k, v in agentes().items()}); cortina(False)
@bloco
def vencido():
    pedir('quatro'); teste('avisos?v=0'); outro_aparelho(False); n = decisoes(); apertar('Aprovar', de='Quatro'); ok('diz que já não vale', ate(lambda: aviso('já expirou ou já foi respondido'), 12), avisos()); ok('e não aprova nada', decisoes() == n); foto('03-vencido'); teste('avisos?v=1'); emu('tocar', 'Clear all', quieto=True); cortina(False)
@bloco
def sem_rede():
    pedir('cinco'); n = decisoes(); p = botao('Aprovar', 'Cinco'); t = time.time(); teste('cair?ms=20000') # tirar o "adb reverse" não basta: a conexão já aberta continua valendo
    if isinstance(p, tuple): adb('shell', 'input', 'tap', str(p[0]), str(p[1]))
    ok('diz que não foi enviado', ate(lambda: aviso('Não foi enviado') or aviso('Não consegui confirmar') or aviso('não confirmou'), 15), avisos())
    time.sleep(max(0, 21 - (time.time() - t))); ok('e nada foi aprovado', decisoes() == n)
    cortina(); apertar('Aprovar', de='Cinco'); ok('com a rede de volta, o mesmo botão funciona', ate(lambda: decisoes()[len(n):] == ['once'], 15), decisoes()); cortina(False)
fim()
