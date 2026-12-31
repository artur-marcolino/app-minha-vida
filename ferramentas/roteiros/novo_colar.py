"""Colar imagem na conversa, no celular: pelo toque longo, pelo teclado (como a prévia do Gboard) e por "Colar imagem" no menu de anexar. Quem copia é outro app de verdade (ferramentas/outro-app), com licença só para quem cola.
MV_SO=menu,teclado escolhe os pedaços."""
from novo_comum import *
import xml.etree.ElementTree as ET
SO = [x for x in os.environ.get('MV_SO', '').split(',') if x]
OUTRO = 'app.outro'; BLOCOS = []
def bloco(f): BLOCOS.append(f); return f
def ate(f, s=10):
    fim_ = time.time() + s
    while True:
        v = f()
        if v or time.time() > fim_: return v
        time.sleep(.15)
def outro(caso, **p): # o recado do outro app no registro diz que ele terminou
    n = adb('logcat', '-d', '-s', 'Outro:I').count('Outro   :'); adb('shell', 'am', 'broadcast', '-n', f'{OUTRO}/.Copiar', '--es', 'caso', caso, *[x for k, v in p.items() for x in ('--es', k, v)])
    ate(lambda: adb('logcat', '-d', '-s', 'Outro:I').count('Outro   :') > n, 8) or sys.exit(f'o outro app não copiou {caso}'); return adb('logcat', '-d', '-s', 'Outro:I').strip().splitlines()[-1].split('Outro   : ')[-1]
def campo(): return next((e for e in tela() if e['campo']), None)
def campo_parado():
    """O campo depois que o teclado acabou de subir: antes disso o toque cairia numa tecla."""
    antes = None
    for _ in range(30):
        e = campo()
        if e and antes and e['b'] == antes['b'] and 'mInputShown=true' in adb('shell', 'dumpsys', 'input_method'): return e
        antes = e; time.sleep(.35)
    return antes
def quantos(m): return len(set(re.findall(r'arquivo:(arq_\w+)', m)))
def escrito(): e = campo(); return '' if not e or e['t'] in ('Responder', 'Fale com a Rami') else e['t']
def anexos(): return len([e for e in tela() if e['d'].startswith('Tirar ')])
def espera_anexos(n, s=15): return ate(lambda: anexos() == n, s)
def nova(): ir_para('chat/inicio'); espera('Fale com a Rami'); limpa(); anexos() and sys.exit('sobrou anexo do caso de antes')
def limpa():
    while (e := next((e for e in tela() if e['d'].startswith('Tirar ')), None)): emu.tocar(e); time.sleep(.4)
    if escrito(): emu.tocar(campo()); time.sleep(.5); emu.teclas(123, *[67] * (len(escrito()) + 2)); time.sleep(.2)
def no_teclado(nome):
    """Uma peça do teclado, que é outra janela."""
    w, h = tamanho(); x = leitor_diz(f'balao {w} {h}'); i = x.find('<hierarchy>')
    if i < 0: return None
    for n in ET.fromstring(x[i:]).iter('node'):
        x1, y1, x2, y2 = map(int, re.findall(r'-?\d+', n.get('bounds')))
        if nome in (n.get('text') or n.get('content-desc') or '') and x2 > x1: return ((x1 + x2) / 2, (y1 + y2) / 2)
def balao():
    """O balão de copiar e colar não se deixa ler; o Android diz onde ele está. Sem texto escolhido, Colar é o primeiro."""
    l = [tuple(map(int, m)) for m in re.findall(r'PopupWindow:\w+\}:[^#]*?[^\w]frame=\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]', adb('shell', 'dumpsys', 'window', 'windows'))]; l = [x for x in l if x[2] - x[0] > d(100)] # as estreitas são as gotas do cursor
    if l: x1, y1, x2, y2 = l[0]; return (x1 + d(50), (y1 + y2) / 2)
def cola_segurando():
    """Toque longo no campo e Colar, como no dedo."""
    if 'mInputShown=true' not in adb('shell', 'dumpsys', 'input_method'): y = campo()['b'][1]; emu.tocar(campo()); ate(lambda: (e := campo()) and e['b'][1] < y - 200, 8) # o teclado subiu e levou a caixa
    emu.tocar(campo_parado(), True); time.sleep(.7); b = ate(balao, 4); time.sleep(.5); b = b and (balao() or b) # ele se ajeita depois de nascer
    if b: toca_em(*b); time.sleep(.4)
    return b
def fecha_teclado(): 'mInputShown=true' in adb('shell', 'dumpsys', 'input_method') and (emu.teclas(4), time.sleep(.5))
def hermes(): return teste('hermes')
def manda():
    n = len(hermes()); toca('Enviar', s=15); return ate(lambda: len(hermes()) > n and str(hermes()[-1]['input']), 25) or ''

@bloco
def outros():
    """So texto, no app de antes."""
    for k in range(5):
        nova(); toca('Fale com a Rami'); time.sleep(.6); escreve('oi'); manda(); toca('Responder'); outro('texto'); a = cola_segurando(); time.sleep(1); x = escrito(); fecha_teclado()
        nova(); outro('texto'); b = cola_segurando(); e = ate(lambda: escrito() == 'so texto', 5); print('VOLTA', k, bool(a), repr(x), bool(b), repr(escrito()), flush=True)
        nova(); outro('texto'); cola_segurando(); time.sleep(1); print('   outra', repr(escrito()), flush=True)

apk = subprocess.run([os.path.join(RAIZ, 'ferramentas/outro-app/montar.sh')], capture_output=True, text=True, check=True).stdout.strip(); adb('install', '-r', '-t', apk)
abrir_app(limpo=True); teste('zerar') if not SO else None
for b in BLOCOS:
    if SO and b.__name__ not in SO: continue
    print('==', b.__name__, flush=True)
    try: b()
    except Exception as x: ok(False, f'{b.__name__} parou: {type(x).__name__} {x}')
adb('uninstall', OUTRO, ok=False); fim()
