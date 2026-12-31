"""O Quadro no celular simulado, contra o servidor de teste, que roda as regras de verdade: começar, desfazer, arrastar, mudar a ordem, sem rede, app fechado no meio.
Cada passo toca na tela e confere o que ficou no servidor e o que o Hermes de mentira recebeu. MV_SO=ordem,semrede escolhe os pedaços."""
import datetime
from novo_comum import *
SO = [x for x in os.environ.get('MV_SO', '').split(',') if x]
def ate(f, s=10):
    fim_ = time.time() + s
    while True:
        v = f()
        if v or time.time() > fim_: return v
        time.sleep(.2)
def quadro(): return http('GET', '/api/hermes/agentes')
def ag(): return {a['titulo']: a for a in quadro()['agentes']}
def vivos(): return [t for t, a in ag().items() if not a['fora']] # o agente de um começo desfeito continua no servidor, marcado como fora do quadro: a ideia recomeça com ele
def estado(t): return (ag().get(t) or {'estado': ''})['estado']
def fila(): return [a['titulo'] for a in quadro()['agentes'] if a['estado'] == 'fila']
def ideias(): return [i['titulo'] for i in quadro()['ideias']]
def recebeu(t): return sum(t.lower() in str(r['input']).lower() for r in teste('hermes'))
def ideia(t, comecar=False): return http('POST', '/api/hermes/ideias', {'id': 'p_' + re.sub(r'[^a-z0-9]', '', t.lower()), 'texto': t, 'comecar': comecar})
def agente(t): r = ideia(t, True); ate(lambda: not (ag().get(r['agente']['titulo']) or {}).get('segura'), 14); return r['agente']['titulo'] # passados os 8 s de desfazer
def cena(): teste('zerar'); teste('demora?ms=100')
# passa por outra tela antes: pedir a mesma tela com os mesmos dados não muda nada (Casca.ir), e o quadro ficaria na coluna em que estava
def abre(coluna): ir_para('chat/inicio'); time.sleep(.5); ir_para('chat/agentes', coluna=coluna); ok(espera('Quadro', 8), f'o quadro abre em {coluna}'); time.sleep(.6)
def coluna(nome): toca(nome + ':'); time.sleep(.8)
def meio(e): b = e['b']; return (b[0] + b[2]) // 2, (b[1] + b[3]) // 2
def robo(titulo): e = achar('Abrir ' + titulo); return (e['b'][0] + d(60), meio(e)[1]) if e else (achar(titulo)['b'][0] - d(50), meio(achar(titulo))[1])
def leva(de, para, ms=900): adb('shell', 'input', 'draganddrop', *map(str, (*de, *para, ms))) # segura parado, como o dedo, e só então anda
def vivo(): return bool(adb('shell', f'pidof {PAC}; true').strip())
def levantar(): teste('cair?ms=0')
def teclado(): return 'mInputShown=true' in adb('shell', 'dumpsys', 'input_method')
def digita(caixa, t): toca(caixa); ate(teclado, 6); escreve(t); time.sleep(.2); toca('Enviar'); time.sleep(.3)
BLOCOS = []
def bloco(f): BLOCOS.append(f); return f

@bloco
def comecar():
    """Uma ideia vira agente por toque ou arrastando, e o Desfazer chega a tempo: nada roda."""
    cena(); t = 'Pesquisar passagem demorado'; ideia('pesquisar passagem demorado'); abre('ideias'); ok(espera(t), 'a ideia está na coluna'); foto('q-ideias')
    toca('Começar ' + t); ok(espera('vai começar', 4) and achar('Desfazer'), 'começar oferece o Desfazer'); ok(ate(lambda: fila() == [t], 6), 'no servidor ela está na fila'); toca('Desfazer'); ok(ate(lambda: ideias() == [t] and not vivos(), 8), 'desfazer devolve a ideia'); ok(espera(t, 4), 'e ela volta à tela')
    time.sleep(10); ok(recebeu('passagem') == 0, 'passados os 8 s, nada foi pedido ao Hermes')
    leva(robo(t), meio(achar('Fila:'))); ok(espera('vai começar', 4), 'arrastar até a Fila também começa'); foto('q-arrastou'); ok(ate(lambda: estado(t) == 'rodando', 25), 'e ele trabalha'); ok(recebeu('passagem') == 1, 'o Hermes recebeu o pedido uma vez só'); ok(ideias() == [], 'e não sobrou ideia repetida')
    coluna('Fazendo'); ok(espera('Abrir ' + t, 6), 'o cartão está em Fazendo'); foto('q-fazendo')
@bloco
def semquerer():
    """Rolar, encostar, segurar e soltar, ou levar para onde não pode: nada começa."""
    cena(); t = 'Arrumar os downloads demorado'; ideia('arrumar os downloads demorado'); abre('ideias'); espera(t); x, y = robo(t); f = meio(achar('Fila:'))
    arrasta(x, y, f[0], f[1], 160); time.sleep(.6); abre('ideias'); toca_em(x, y); time.sleep(.4); leitor_diz(f'tocar {x} {y} 1 700'); time.sleep(.6); leva((x, y), (x + d(30), y + d(120))); time.sleep(.6)
    leva((x, y), meio(achar('Pronto:'))); ok(espera('Só o próprio agente chega aí', 3) or espera('Daqui ele não vai', 1), 'soltar onde não pode diz por quê'); time.sleep(9); ok(ideias() == [t] and not vivos() and recebeu('downloads') == 0, 'nenhum desses gestos começou o agente')
@bloco
def ordem():
    """Três trabalhando e três na fila: seta, menu e arrastar mudam quem começa primeiro."""
    cena(); nomes = [agente(f'{n} demorado') for n in ('primeiro', 'segundo', 'terceiro')]; ok(ate(lambda: all(estado(n) == 'rodando' for n in nomes), 20), 'três trabalham'); a, b, c = [agente(f'{n} demorado') for n in ('quarto', 'quinto', 'sexto')]; ok(fila() == [a, b, c], 'três esperam, na ordem de chegada')
    abre('fila'); ok(espera('Já há 3 trabalhando'), 'o cartão diz por que ainda não começou'); foto('q-fila'); toca(f'Passar {b} um lugar à frente'); ok(ate(lambda: fila() == [b, a, c], 6), 'a seta sobe um lugar'); time.sleep(.6)
    toca('Mover ' + c); time.sleep(.7); foto('q-menu'); toca('Passar para o primeiro lugar'); ok(ate(lambda: fila() == [c, b, a], 6), 'o menu passa para o primeiro'); time.sleep(.8)
    x, y = robo(a); leva((x, y), (x, robo(c)[1])); ok(ate(lambda: fila()[0] == a, 6), 'arrastar para cima também'); ok(fila() == [a, c, b], 'e os outros ficam na ordem em que estavam'); foto('q-ordem')
    coluna('Fazendo'); toca('Mover ' + nomes[0]); time.sleep(.6); toca('Parar'); ok(ate(lambda: estado(nomes[0]) == 'parado', 8), 'parar pelo quadro para no servidor'); ok(ate(lambda: estado(a) == 'rodando', 12), 'e quem ele pôs na frente começa')
    coluna('Fila'); toca('Mover ' + c); time.sleep(.6); toca('Guardar nas Ideias'); ok(ate(lambda: ideias() == [c] and c not in fila(), 6), 'da fila ele volta para as Ideias'); toca('Desfazer'); ok(ate(lambda: fila() == [c, b], 8), 'e desfazer o devolve ao mesmo lugar')
@bloco
def voce():
    """Quem espera por ele: o pedido de OK, quem falhou, quem ele parou; e tirar do quadro."""
    cena(); p = agente('aprovar a publicação'); f = agente('falhar no extrato'); ok(ate(lambda: estado(f) == 'falhou' and ag()[p].get('aprovar'), 25), 'um pede o OK e outro falhou'); ir_para('chat/inicio'); time.sleep(.5); ir_para('chat/agentes'); ok(espera('Publicar?', 8), 'sem dizer a coluna, o quadro abre em quem precisa dele'); foto('q-voce')
    toca('Tentar ' + f); ok(espera('vai tentar de novo', 4), 'tentar de novo oferece desfazer'); toca('Desfazer'); ok(ate(lambda: estado(f) == 'falhou', 8), 'e desfazer o deixa como estava'); toca('Publicar'); ok(ate(lambda: ag()[p].get('aprovar') in (None, False), 8), 'o OK chega'); ok(ate(lambda: estado(p) == 'pronto', 25), 'e ele termina')
    coluna('Pronto'); ok(espera('Relatório pronto', 8), 'o resultado aparece no cartão'); foto('q-pronto'); toca('Mover ' + p); time.sleep(.6); toca('Tirar do quadro'); ok(ate(lambda: ag()[p]['fora'] > 0, 6), 'tirar do quadro marca no servidor'); ok(espera('Abrir ' + p, 4, some=True) is None or not achar('Abrir ' + p), 'e sai da tela'); toca('Desfazer'); ok(ate(lambda: not ag()[p]['fora'], 6) and espera('Abrir ' + p, 5), 'e volta')
    toca('Abrir ' + p); ok(espera('O que ele fez', 10), 'tocar no cartão abre o agente'); foto('q-aberto'); voltar(); time.sleep(.6); ok(achar('Quadro') and achar('Abrir ' + p), 'voltar cai na mesma coluna')
@bloco
def semrede():
    """Sem servidor nada começa e nada se perde, mesmo fechando o app."""
    cena(); t = 'Comparar o seguro demorado'; ideia('comparar o seguro demorado'); abre('ideias'); espera(t); teste('cair?ms=900000'); toca('Começar ' + t); ok(espera('Nada começou', 25), 'começar sem rede diz que nada começou'); ok(espera(t, 4), 'e a ideia continua lá')
    digita('Anotar uma ideia', 'trocar o filtro da cafeteira'); n = 'Trocar o filtro da cafeteira'; ok(espera(n, 5) and achar('Guardada neste aparelho'), 'anotar funciona sem rede, e diz onde está'); foto('q-semrede'); adb('shell', 'am', 'force-stop', PAC); emu.iniciar(); time.sleep(1); ir_para('chat/agentes', coluna='ideias'); ok(espera(n, 10), 'fechar o app não a perde')
    levantar(); ok(ate(lambda: n in ideias(), 40), 'com a rede de volta, ela vai sozinha'); ok(ideias().count(n) == 1, 'uma vez só'); ok(recebeu('seguro') + recebeu('cafeteira') == 0, 'e nada começou por conta própria')
@bloco
def fechar():
    """Fechou o app logo depois de começar: o agente começa do mesmo jeito, uma vez."""
    cena(); abre('fazendo'); digita('Pedir algo novo', 'organizar as fotos demorado'); t = 'Organizar as fotos demorado'; acha = lambda: [k for k in ag() if k.lower() == t.lower()]; ok(ate(acha, 5), 'pedir algo novo põe um agente na fila') or print('      no servidor: ', list(ag())); t = (acha() or [t])[0]; adb('shell', 'am', 'force-stop', PAC); ok(ate(lambda: estado(t) == 'rodando', 25), 'com o app fechado, ele começa'); ok(recebeu('organizar as fotos') == 1, 'uma vez só')
    c = ag()[t]['conversa']; ok(c['id'], 'a conversa dele nasceu'); emu.iniciar(); time.sleep(1); ir_para('chat/conversa', id=c['id']); ok(espera('Você pediu isto pelo Quadro', 10), 'e diz de onde ele veio'); ir_para('chat/agentes'); ok(espera('Abrir ' + t, 8), 'reaberto, o quadro o mostra em Fazendo')
@bloco
def girar():
    """Letra grande, tela estreita e tema escuro: nada some."""
    cena(); teste('agentes'); time.sleep(1); adb('shell', 'settings', 'put', 'system', 'font_scale', '1.3'); time.sleep(1.5); abre('voce'); ok(espera('Publicar?', 8), 'com a letra grande o pedido aparece'); foto('q-letra'); coluna('Fazendo'); foto('q-letra-fazendo'); ok(vivo(), 'o app segue de pé'); adb('shell', 'settings', 'put', 'system', 'font_scale', '1.0'); time.sleep(1)
    adb('shell', 'cmd', 'uimode', 'night', 'yes'); time.sleep(1.5); ir_para('chat/agentes', coluna='fazendo'); time.sleep(1); foto('q-escuro'); ok(achar('Fazendo:'), 'no escuro também'); adb('shell', 'cmd', 'uimode', 'night', 'no'); time.sleep(1)

abrir_app(limpo=True); teste('zerar')
for f in BLOCOS:
    n = f.__name__.strip('_')
    if SO and n not in SO: continue
    print('--', n, datetime.datetime.now().strftime('%H:%M:%S'), flush=True)
    try: f()
    except SystemExit: raise
    except Exception as x: ok(False, f'{n} parou: {x!r}'[:200])
    levantar(); teste('parar')
fim()
