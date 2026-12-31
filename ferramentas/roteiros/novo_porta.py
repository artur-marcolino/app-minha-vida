"""A caixa única no emulador, contra o servidor de teste: Levei para, Trocar, dúvida, assunto novo, sem carteiro, sem rede, a lista e o interruptor. Cada passo toca na tela e confere o servidor.
MV_SO=trocar,duvida escolhe os pedaços."""
import datetime
from novo_comum import *
SO = [x for x in os.environ.get('MV_SO', '').split(',') if x]
def ate(f, s=10):
    fim_ = time.time() + s
    while True:
        v = f()
        if v or time.time() > fim_: return v
        time.sleep(.15)
def hermes(): return teste('hermes')
def porta(q=''): return teste('porta' + ('?' + q if q else ''))
def conversas(): return http('GET', '/api/hermes/conversas')['conversas']
def ids(): return {c['titulo']: c['id'] for c in conversas()}
def na_tela(i): return [m['texto'] for m in http('GET', f'/api/hermes/conversas/{i}/mensagens')['mensagens'] if m.get('texto')]
def sossego(s=40): return ate(lambda: teste('sossego')['livre'], s)
def teclado(): return 'mInputShown=true' in adb('shell', 'dumpsys', 'input_method')
def campo(): return 'Responder' if achar('Responder') else 'Fale com a Rami'
def manda(t): toca(campo()); ate(teclado, 6); escreve(t); time.sleep(.15); toca('Enviar')
def onde(t): return next((r['sessao'] for r in reversed(hermes()) if t.lower() in str(r['input']).split('[[app:estado]]')[0].lower()), None)
def caixa(): ir_para('chat/inicio'); return espera('Fale com a Rami')
def assunto(titulo, fala):
    c = http('POST', '/api/hermes/conversas', {'titulo': titulo}); http('PATCH', f"/api/hermes/conversas/{c['id']}", {'titulo': titulo}); http('POST', f"/api/hermes/conversas/{c['id']}/enviar", {'texto': fala}); sossego(); return c['id']
BLOCOS = []
def bloco(f): BLOCOS.append(f); return f

@bloco
def levar():
    """A caixa que abre: a fala vai para o assunto certo e nenhuma conversa nasce. A seguinte, dita ali mesmo, pode ser de outro assunto."""
    n = len(conversas()); caixa(); manda('como anda o jogo?'); ok(espera('Levei para Jogo do castelo', 20), 'diz para onde levou'); ok(achar('Trocar'), 'com o Trocar à vista'); foto('porta-levei')
    ok(onde('como anda o jogo?') == JOGO and len(conversas()) == n, 'foi para a conversa do jogo e nenhuma nasceu'); ok(espera('Recebi', 10), 'a resposta aparece'); ok(espera('primeira fala do jogo', 6) or arrasta(300, 700, 300, 1500) or achar('primeira fala do jogo'), 'com o histórico daquele assunto em cima'); sossego()
    manda('e a horta, algo novo?'); ok(espera('Levei para Horta', 20), 'mudou de assunto sem sair da caixa'); ok(onde('e a horta') == HORTA, 'e foi para a horta'); sossego(); time.sleep(1); foto('porta-mudou'); ok(not achar('como anda o jogo?'), 'sem misturar com o do jogo')
@bloco
def trocar():
    """Trocar leva a pergunta e a resposta, e a tarefa que ela criou não é criada de novo."""
    caixa(); manda('no jogo, crie uma tarefa: ligar para o viveiro'); espera('Levei para Jogo do castelo', 20); sossego(); time.sleep(1); tarefas = lambda: sum('viveiro' in str(x).lower() for x in http('GET', '/api/docs')['docs']['tasks']['items']); t0 = tarefas(); n = len(hermes()); ok(t0 == 1, f'a tarefa foi criada uma vez ({t0})')
    toca('Trocar'); ok(espera('Trocar de assunto', 4), 'abre a folha com os assuntos'); time.sleep(.6); foto('porta-folha'); toca('Horta da varanda'); ok(espera('Levei para Horta', 20), 'a tela vai junto para a horta'); time.sleep(1.2); foto('porta-trocada')
    ok(any('viveiro' in x.lower() for x in na_tela(HORTA)) and not any('viveiro' in x.lower() for x in na_tela(JOGO)), 'a fala saiu do jogo e está na horta'); ok(tarefas() == 1 and len(hermes()) == n, 'nada rodou de novo: a tarefa continua uma só')
    ok(ate(lambda: any('viveiro' in x.lower() for x in textos()), 6), 'e ele a vê na tela')
@bloco
def trocar_no_meio():
    """Trocou enquanto ela ainda só escrevia: ela para, e o assunto certo responde."""
    caixa(); manda('no jogo, responde bem lento'); espera('Levei para Jogo do castelo', 20); espera('Linha 2 de 60', 20); n = len(hermes()); toca('Trocar'); time.sleep(.6); toca('Horta da varanda'); ok(ate(lambda: len(hermes()) == n + 1 and onde('no jogo, responde bem lento') == HORTA, 10), 'a horta responde a mesma pergunta')
    ok(ate(lambda: [r['status'] for r in hermes() if 'responde bem lento' in str(r['input']).split('[[app:estado]]')[0]][-2:-1] == ['cancelled'], 8), 'e a do jogo parou'); ok(espera('Linha 1 de 60', 10) or achar('Linha 2 de 60'), 'a resposta nova aparece na tela'); teste('apressar'); sossego()
@bloco
def duvida():
    """Pouca certeza: nada começa; ele escolhe entre dois, e a pergunta continua lá se ele fechar o app."""
    n = len(hermes()); caixa(); manda('ficou caro demais'); ok(espera('De qual assunto é?', 8), 'pergunta em vez de chutar'); time.sleep(.6); foto('porta-duvida'); ok(len(hermes()) == n and porta()['falas'][-1]['estado'] == 'duvida', 'nada começou, e a fala está guardada')
    voltar(); ok(espera('Escolher', 5), 'fechou a folha: a pergunta fica na linha da caixa'); adb('shell', 'am', 'force-stop', PAC); emu.iniciar(); caixa(); ok(espera('Escolher', 10), 'e continua lá com o app fechado e aberto'); foto('porta-duvida-linha')
    toca('Escolher'); time.sleep(.6); toca('Horta da varanda'); ok(ate(lambda: onde('ficou caro demais') == HORTA, 8), 'um toque manda para o assunto que ele escolheu'); ok(espera('Levei para Horta', 20), 'e a tela vai para lá'); sossego()
@bloco
def novo():
    n = len(conversas()); caixa(); manda('quero aprender violão'); ok(espera('Comecei um assunto novo', 8), 'assunto novo diz que começou um'); ok(len(conversas()) == n + 1, 'e nasce uma conversa'); foto('porta-novo'); sossego()
@bloco
def sem_carteiro():
    """Sem quem decida (serviço parado, limite do plano): o jeito de sempre, e a mensagem chega."""
    porta('fora=1'); n = len(conversas()); caixa(); manda('sem carteiro um'); ok(ate(lambda: onde('sem carteiro um'), 10), 'a mensagem chega assim mesmo'); ok(len(conversas()) == n + 1, 'numa conversa nova, como antes'); time.sleep(1); ok(not achar('Trocar'), 'e a caixa não diz que levou'); sossego()
    c = onde('sem carteiro um'); manda('sem carteiro dois'); ok(ate(lambda: onde('sem carteiro dois') == c, 10), 'a seguinte fica na conversa da tela'); sossego(); porta('fora=0')
@bloco
def sem_rede():
    caixa(); teste('cair?ms=900000'); manda('horta sem rede'); ok(espera('horta sem rede', 6), 'sem internet a mensagem fica na tela'); time.sleep(2); teste('cair?ms=0'); ok(ate(lambda: onde('horta sem rede') == HORTA, 45), 'e vai para o assunto certo quando a rede volta'); sossego()
    ok(sum('sem rede' in str(r['input']).split('[[app:estado]]')[0] for r in hermes()) == 1, 'uma vez só')
@bloco
def lista():
    """Conversa aberta pela lista, e a conversa nova pedida no menu: como sempre foram."""
    p = porta()['pedidos']; ir_para('chat/conversa', id=JOGO); espera('Responder'); manda('aqui falo da horta mesmo'); ok(ate(lambda: onde('aqui falo da horta mesmo') == JOGO, 8), 'pela lista a fala fica na conversa aberta'); ok(porta()['pedidos'] == p and not achar('Trocar'), 'e o carteiro nem é chamado'); sossego()
    n = len(conversas()); toca('Menu'); time.sleep(.7); toca('Nova conversa'); espera('Fale com a Rami'); manda('conversa nova da horta'); ok(ate(lambda: len(conversas()) == n + 1, 8), 'Nova conversa, no menu, começa uma nova'); sossego()
@bloco
def interruptor():
    ir_para('chat/ajustes'); e = espera('Caixa única', 8)
    if not e:
        for _ in range(3):
            arrasta(300, 1500, 300, 800); time.sleep(.5); e = achar('Caixa única')
            if e: break
    if not ok(e, 'o interruptor está em Ajustes'): return
    foto('porta-ajustes'); toca('Caixa única'); ok(ate(lambda: http('GET', '/api/hermes/porta')['ligada'] is False, 8), 'desligar vale no servidor'); n = len(conversas()); caixa(); manda('jogo com a caixa desligada'); ok(ate(lambda: len(conversas()) == n + 1, 8), 'desligada, cada começo é uma conversa nova, como hoje'); ok(not achar('Trocar'), 'sem a linha do Trocar'); sossego(); porta('v=1')

abrir_app(limpo=True); teste('zerar'); teste('demora?ms=300'); porta('v=1')
HORTA = assunto('Horta da varanda', 'primeira fala da horta'); JOGO = assunto('Jogo do castelo', 'primeira fala do jogo')
adb('shell', 'am', 'force-stop', PAC); emu.iniciar(); espera('Fale com a Rami')
for f in BLOCOS:
    n_ = f.__name__.strip('_')
    if SO and n_ not in SO: continue
    print('--', n_, datetime.datetime.now().strftime('%H:%M:%S'), flush=True)
    try: f()
    except SystemExit: raise
    except Exception as x: ok(False, f'{n_} parou: {x!r}'[:200])
    teste('cair?ms=0'); porta('fora=0&v=1'); sossego(6); teste('parar')
fim()
