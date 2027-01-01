"""A conversa por voz do app novo, no emulador de voz: fala sintética entra pelo microfone, o texto vai ao servidor de teste e a voz do aparelho responde.
MV_ANDROID=voz MV_DITADO=8798 ferramentas/bancada.sh usar python3 ferramentas/roteiros/novo_voz.py     (MV_SO escolhe os pedaços)"""
import os, sys
PY = os.path.expanduser('~/Android/voz/venv/bin/python')
if sys.prefix != os.path.expanduser('~/Android/voz/venv'): os.execv(PY, [PY, *sys.argv]) # as peças de som moram lá
if os.environ.get('MV_ANDROID') != 'voz': print('este roteiro só roda no emulador de voz (MV_ANDROID=voz): nada foi testado'); sys.exit(3)
from novo_comum import *
import hashlib, unicodedata
CASA = os.path.expanduser('~/Android/voz'); FALAS = CASA + '/falas'; SO = [x for x in os.environ.get('MV_SO', '').split(',') if x]
RECONHECEDOR = 'com.google.android.tts/com.google.android.apps.speech.tts.googletts.service.GoogleTTSRecognitionService'
def ate(f, s=12):
    fim_ = time.time() + s
    while True:
        v = f()
        if v or time.time() > fim_: return v
        time.sleep(.15)
def wav(t):
    a = f'{FALAS}/{hashlib.sha256(("faber" + t).encode()).hexdigest()[:12]}.wav'
    if not os.path.exists(a): subprocess.run([CASA + '/venv/bin/python', RAIZ + '/ferramentas/voz/falar.py', a, t, 'faber'], check=True)
    return a
def marcas(): return [(int(m[1]), m[2].strip()) for m in re.finditer(r'I Voz\s*:\s*(\d+) (.*)', adb('logcat', '-d', '-s', 'Voz:I'))]
def falar(t, junto=False):
    a = wav(t); n = os.path.basename(a)
    if n not in adb('shell', 'run-as', PAC, 'ls', 'files'): adb('push', a, '/data/local/tmp/' + n); adb('shell', f"run-as {PAC} sh -c 'cp /data/local/tmp/{n} files/'")
    antes = sum(o == 'fala acabou' for _, o in marcas()); adb('shell', f'am broadcast -n {PAC}/app.minhavida.Digitar --es fala {n}')
    f = lambda: ate(lambda: sum(o == 'fala acabou' for _, o in marcas()) > antes, 25)
    return f if junto else f()
def calar(): adb('shell', f"run-as {PAC} sh -c 'head -c 44 /dev/zero > files/nada.wav'"); adb('shell', f'am broadcast -n {PAC}/app.minhavida.Digitar --es fala nada.wav') # o resto de uma fala cortada entraria na conversa seguinte
def recebidas(): return [str(r['input']) for r in teste('hermes')]
def simples(t): return re.sub(r'[^a-z0-9 ]', '', unicodedata.normalize('NFD', t.lower()).encode('ascii', 'ignore').decode()).split()
def parecido(a, b): x, y = simples(a), simples(b); return sum(w in y for w in x) / max(1, len(x)) > .6
def ha(*l): return ate(lambda: next((x for x in l if achar(x)), None), 20)
def entrar(quem=None):
    adb('logcat', '-c'); adb('shell', f"am broadcast -n {PAC}/app.minhavida.Digitar --es reconhecedor '{RECONHECEDOR}'"); teste('zerar'); teste('ditado?zerar=1'); ir_para('chat/inicio'); time.sleep(.6); toca('Conversar por voz'); r = espera('Pode falar', 12); ate(lambda: any(o.startswith('português: ') for _, o in marcas()), 25)
    if quem and not achar('Quem ouve: ' + quem): toca('Quem ouve'); time.sleep(.6); toca(quem); time.sleep(.6); r = espera('Pode falar', 8)
    time.sleep(.8); return r
def gravando(): return 'running' in adb('shell', 'appops', 'get', PAC, 'RECORD_AUDIO')
BLOCOS = []
def bloco(f): BLOCOS.append(f); return f

@bloco
def papo():
    for quem in ('Notebook', 'Celular'):
        ok(entrar(quem), f'{quem}: um toque abre ouvindo')
        if not achar('Quem ouve: ' + quem): print('      o português do celular não está pronto neste emulador:', textos()); continue
        for i, t in enumerate(['O que eu tenho para fazer hoje?', 'Quanto eu gastei no mercado este mês?']):
            falar(t); ok(ate(lambda: len(recebidas()) == i + 1, 25) and parecido(t, recebidas()[-1]), f'{quem}: «{t}» chega ({recebidas()[-1:]})'); f = ha('Falando'); foto(f'z-{quem}-falando'); ok(f, 'ela fala a resposta'); ok(espera('Pode falar', 30), 'e volta a ouvir sozinha')
        toca('Fechar'); ok(espera('Responder', 6), 'fechar volta ao chat, já na conversa'); ok(achar('Copiar') and len(http('GET', '/api/hermes/conversas')['conversas']) >= 1, 'com tudo por escrito'); foto(f'z-{quem}-depois'); ok(ate(lambda: not gravando(), 5), 'e o microfone fecha')
@bloco
def mandar_apagar():
    entrar('Notebook'); f = falar('Isto aqui não era para mandar porque eu ainda estou pensando em outra coisa bem diferente, e quero apagar tudo antes de continuar a conversa, então vou falando sem parar', junto=True); ok(espera('Apagar o que falei', 14), 'com fala no ar, aparece apagar'); foto('z-ouvindo'); toca('Apagar o que falei'); f(); time.sleep(3); ok(not recebidas(), 'apagar não manda nada'); espera('Pode falar', 15)
    falar('Cria uma tarefa para amanhã de manhã bem cedo, e outra para depois do almoço, e mais uma para a noite', junto=True); toca('Mandar', s=14); calar(); ok(ate(lambda: len(recebidas()) == 1, 20), 'Mandar envia sem esperar o silêncio'); ha('Falando'); toca('Parar de falar'); ok(espera('Pode falar', 8), 'parar de falar cala e devolve a vez')
    n = len(recebidas()); toca('Pausar'); ok(espera('Pausado', 5) and ate(lambda: not gravando(), 5), 'pausar fecha o microfone'); foto('z-pausado'); toca('Continuar'); ok(espera('Pode falar', 8), 'continuar volta a ouvir')
    # toca com a fala ainda no ar: 2 s depois da última palavra ela é mandada sozinha, e quem esperasse a fala acabar chegaria quase junto (medido: 1,9 s)
    falar('O cachorro precisa de ração nova, e eu também quero ver com calma o preço da coleira, do banho e da consulta, antes de resolver qualquer coisa nesta semana, porque ainda não sei quanto sobra', junto=True)
    ok(ate(lambda: any('cachorro' in t.lower() for t in textos()), 14), 'as palavras aparecem durante a fala'); toca('Escrever'); ok(ate(lambda: any('cachorro' in (e['t'] or '').lower() for e in tela() if e['campo']), 10) and len(recebidas()) == n, 'Escrever leva a fala não enviada para a caixa, com o teclado'); foto('z-escrever'); calar()
@bloco
def por_cima():
    # interromper falando, e continuar a frase que já tinha ido. O microfone fica aberto do começo ao fim
    entrar('Notebook'); falar('O que eu tenho para fazer hoje?'); ok(ha('Falando') and gravando(), 'ela fala com o microfone aberto'); falar('Não, me fala dos gastos deste mês.'); ok(ate(lambda: len(recebidas()) == 2, 25) and parecido('me fala dos gastos deste mês', recebidas()[-1]), f'falar por cima vira a vez dele ({recebidas()[-1:]})'); ok(any('falou por cima' in o for _, o in marcas()), 'e ela calou pela fala'); ok(ha('Falando') and espera('Pode falar', 40), 'responde a nova e devolve a vez')
    m = [o for _, o in marcas()]; ok(m[next(i for i, o in enumerate(m) if 'enviado' in o or 'firmado' in o):].count('ouvindo') == 0, f'o microfone não fecha entre as falas ({m[:60]})'); foto('z-por-cima')
@bloco
def aprovacao():
    entrar('Notebook'); falar('Quero aprovar a limpeza da pasta.'); ok(ate(lambda: len(recebidas()) == 1, 25), 'o pedido chega'); ok(espera('Apagar arquivos sem volta?', 25), 'o cartão aparece na voz'); espera('Preciso do seu OK', 15); time.sleep(.6); foto('z-pede'); toca('Apagar'); ok(ate(lambda: str(teste('decisoes')).split()[-1:] == ['once'], 8), 'aprovado dali mesmo'); ok(ha('Falando'), 'e ela conta'); espera('Pode falar', 30)
@bloco
def rede():
    entrar('Notebook'); teste('cair?ms=900000'); falar('Anota isso aí, comprar pão na volta.'); ok(espera('Sem conexão', 40), 'sem rede: diz'); foto('z-semrede'); teste('cair?ms=0'); ok(ate(lambda: len(recebidas()) >= 1, 60), 'voltou: a fala chega'); time.sleep(4); ok(len(recebidas()) == 1, 'uma vez só')
@bloco
def sair_do_app():
    entrar('Notebook'); adb('shell', 'input', 'keyevent', '3'); ok(ate(lambda: not gravando(), 6), 'fora do app o microfone fecha'); emu.iniciar(); ok(espera('Pausei porque o app saiu da tela', 8), 'e na volta diz por quê'); foto('z-motivo'); voltar(); ok(espera('Fale com a Rami', 6), 'o voltar do Android sai da voz')
@bloco
def voz_dela():
    # quem fala: a voz da Rami, que o notebook gera (aqui, um tom de mentira; MV_VOZ=1 usa a de verdade), a queda para a do aparelho e a escolha em Ajustes
    def acabou(): return espera('Pode falar', 40)
    teste('voz?zerar=1'); entrar('Notebook'); ok(ate(lambda: teste('voz')['acordadas'] == 1, 8), 'abrir a conversa acorda a voz'); falar('O que eu tenho para fazer hoje?'); ok(ha('Falando') and teste('voz')['pedidos'] >= 1, 'a resposta sai na voz da Rami'); foto('z-voz-dela'); ok(acabou(), 'e volta a ouvir'); ok(not any('voz do notebook' in o or 'caixa de som' in o for _, o in marcas()), f'sem trocar de voz no meio ({[o for _, o in marcas()][-6:]})')
    teste('voz?cortar=1'); falar('Quanto eu gastei no mercado este mês?'); ok(ate(lambda: any('voz do notebook falhou' in o for _, o in marcas()), 30), 'som cortado no meio: percebe'); ok(acabou(), 'a voz do aparelho termina a resposta e devolve a vez')
    toca('Fechar'); espera('Responder', 6); teste('voz?zerar=1'); teste('voz?falhar=99'); entrar('Notebook'); falar('O que eu tenho para fazer hoje?'); ok(ha('Falando') and acabou(), 'notebook sem a voz: fala a do aparelho, e a conversa segue'); ok(teste('voz')['pedidos'] == 0, 'sem insistir com quem não respondeu')
    toca('Fechar'); espera('Responder', 6); teste('voz?zerar=1'); ir_para('chat/ajustes'); ok(espera('Voz da conversa', 8), 'a escolha está em Ajustes'); toca('Voz da conversa'); ok(espera('Do aparelho', 5) and ate(lambda: any('SemFence' in t for t in textos()), 5), 'com o crédito da voz'); foto('z-voz-escolha'); toca('Do aparelho'); time.sleep(.6); voltar(); entrar('Notebook'); falar('O que eu tenho para fazer hoje?'); ok(ha('Falando') and acabou(), 'voz antiga: fala'); v = teste('voz'); ok(v['pedidos'] + v['acordadas'] == 0, 'e nada vai ao notebook')
    toca('Fechar'); espera('Responder', 6); ir_para('chat/ajustes'); espera('Voz da conversa', 8); toca('Voz da conversa'); espera('Da Rami', 5); toca('Da Rami'); time.sleep(.6); voltar()

abrir_app(limpo=True); adb('shell', 'pm', 'grant', PAC, 'android.permission.RECORD_AUDIO'); emu.iniciar(); time.sleep(1)
for f in BLOCOS:
    if SO and f.__name__ not in SO: continue
    print('--', f.__name__, flush=True)
    try: f()
    except SystemExit: raise
    except Exception as x: ok(False, f'{f.__name__} parou: {x!r}'[:200])
    teste('cair?ms=0'); teste('parar')
fim()
