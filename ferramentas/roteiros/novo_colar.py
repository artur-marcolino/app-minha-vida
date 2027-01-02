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
def menu():
    """O menu de anexar só oferece colar quando há imagem copiada."""
    nova(); outro('texto'); toca('Anexar'); ok(espera('Fotos e vídeos') and not achar('Colar imagem'), 'com texto copiado, o menu não oferece colar imagem'); voltar(); time.sleep(.4)
    outro('foto'); toca('Anexar'); time.sleep(.6); foto('c-menu'); ok(achar('Colar imagem'), 'com imagem copiada, oferece'); toca('Colar imagem'); ok(espera_anexos(1), 'a imagem vira anexo'); foto('c-colada')
    m = manda(); ok(quantos(m) == 1, 'e chega ao servidor, numa conversa nova')
@bloco
def segurar():
    """Toque longo: na caixa vazia, com texto escrito, duas de uma vez."""
    nova(); outro('foto'); ok(cola_segurando(), 'segurar a caixa vazia mostra Colar, só com imagem copiada'); ok(espera_anexos(1), 'a imagem entra'); ok(escrito() == '', 'e nada de endereço no texto'); foto('c-segurar'); fecha_teclado()
    nova(); toca('Fale com a Rami'); time.sleep(.8); escreve('olha isto'); outro('duas'); ok(cola_segurando(), 'com texto escrito também'); ok(espera_anexos(2), 'duas imagens de uma vez'); ok(escrito().lower() == 'olha isto', f'o texto continua lá («{escrito()}»)'); foto('c-com-texto'); m = manda(); ok(quantos(m) == 2 and 'olha isto' in m.lower(), 'os dois anexos e o texto chegam juntos')
    toca('Responder'); outro('foto'); ok(cola_segurando() and espera_anexos(1), 'na conversa já aberta também'); fecha_teclado()
@bloco
def outros():
    """O que os outros apps copiam: navegador, foto com legenda, texto, PDF, foto enorme."""
    nova(); outro('navegador'); cola_segurando(); ok(espera_anexos(1) and escrito() == '', 'imagem do navegador: entra a imagem, sem o endereço')
    nova(); outro('legenda'); cola_segurando(); ok(espera_anexos(1), 'foto com legenda: a foto vai'); ok(ate(lambda: escrito().lower() == 'olha a foto', 4), f'e a legenda também («{escrito()}»)')
    nova(); outro('texto'); cola_segurando(); ok(ate(lambda: escrito() == 'so texto', 4) and anexos() == 0, 'texto continua texto')
    nova(); outro('pdf'); cola_segurando(); ok(espera('Tirar conta.pdf', 10), 'arquivo copiado entra como arquivo')
    nova(); outro('grande'); cola_segurando(); ok(espera_anexos(1, 25), 'foto de 19 megapixels entra'); m = manda(); ok(quantos(m) == 1, 'e sobe'); fecha_teclado()
@bloco
def teclado():
    """Um teclado que manda a imagem direto, como a sugestão do Gboard."""
    antes = adb('shell', 'settings', 'get', 'secure', 'default_input_method').strip(); adb('shell', 'ime', 'enable', OUTRO + '/.Teclado'); adb('shell', 'ime', 'set', OUTRO + '/.Teclado')
    try:
        nova(); toca('Fale com a Rami'); ok(ate(lambda: 'mInputShown=true' in adb('shell', 'dumpsys', 'input_method'), 6), 'o teclado da prova abre'); r = outro('teclado', foto='foto.png', tipo='image/png'); ok('true' in r, f'a caixa diz ao teclado que aceita imagem ({r})'); ok(espera_anexos(1), 'a imagem do teclado vira anexo')
        escreve('com texto'); outro('teclado', foto='outra.jpg', tipo='image/jpeg'); ok(espera_anexos(2) and escrito().lower() == 'com texto', 'outra, com texto escrito: o texto fica'); foto('c-teclado'); m = manda(); ok(quantos(m) == 2, 'e as duas chegam')
    finally: adb('shell', 'ime', 'set', antes); adb('shell', 'ime', 'disable', OUTRO + '/.Teclado')
@bloco
def previa():
    """A sugestão que o teclado do Google mostra logo depois de uma cópia."""
    if 'com.google.android.inputmethod.latin' not in adb('shell', 'settings', 'get', 'secure', 'default_input_method'): print('      sem o Gboard neste aparelho: nada a provar aqui'); return
    nova(); outro('foto'); toca('Fale com a Rami'); b = ate(lambda: no_teclado('copied image') or no_teclado('imagem copiada'), 8); foto('c-previa')
    if ok(b, 'o Gboard oferece a imagem copiada'): toca_em(*b); ok(espera_anexos(1), 'tocar na prévia põe a imagem na caixa'); fecha_teclado()
@bloco
def semrede():
    """Sem rede a mensagem com a imagem fica na conversa, à espera, e sai sozinha quando a rede volta."""
    teste('cair?ms=900000'); nova(); outro('foto'); ok(cola_segurando() and espera_anexos(1), 'sem rede a imagem entra na caixa'); fecha_teclado(); n = len(hermes()); guardada = lambda: achar('sai quando a rede voltar') and achar('foto.png'); toca('Enviar'); ok(ate(guardada, 20), 'mandar sem rede não a perde: fica na conversa, à espera')
    adb('shell', 'am', 'force-stop', PAC); emu.iniciar(); ok(ate(guardada, 20), 'nem fechar o app'); teste('cair?ms=0'); ok(ate(lambda: len(hermes()) > n, 60) and quantos(str(hermes()[-1]['input'])) == 1, 'a rede volta e ela vai sozinha'); time.sleep(4); ok(len(hermes()) == n + 1, 'uma vez só')
@bloco
def mesa():
    """Na Mesa, que é a tela que abre, a caixa também recebe imagem."""
    teste('mesa?v=1')
    for _ in range(2): adb('shell', 'am', 'force-stop', PAC); emu.iniciar(); espera('Menu', 12); time.sleep(1.5) # na primeira abertura o app fica sabendo que a Mesa existe
    ir_para('chat/mesa'); outro('foto'); ok(espera('Fale com a Rami', 10) and achar('Respostas'), 'a Mesa abre com a caixa dela'); toca('Anexar'); time.sleep(.6); ok(achar('Colar imagem'), 'o menu de anexar da Mesa oferece colar'); toca('Colar imagem'); ok(espera_anexos(1), 'a imagem entra na caixa da Mesa'); foto('c-mesa')
    m = manda(); ok(quantos(m) == 1, 'e vai na mensagem'); teste('mesa?v=0'); ir_para('chat/inicio')
@bloco
def intrusos():
    """Um app de fora não faz este ler um arquivo dele mesmo; e imagem que sumiu avisa."""
    adb('logcat', '-c')
    for c in ('dele', 'dele2'):
        nova(); outro('nada'); r = outro(c, quem=PAC)
        if 'recusado' in r: ok(True, f'o Android já não deixa outro app copiar isso ({c})'); continue
        toca('Anexar'); time.sleep(.6)
        if achar('Colar imagem'): toca('Colar imagem'); time.sleep(1.2)
        else: voltar()
        ok(anexos() == 0, f'endereço de arquivo do próprio app não entra pelo menu ({c})'); cola_segurando(); time.sleep(1); ok(anexos() == 0 and 'prefs' not in escrito(), 'nem pelo toque longo'); fecha_teclado()
    nova(); outro('sumiu'); toca('Fale com a Rami'); time.sleep(.6); escreve('fica'); cola_segurando(); ok(espera('Não consegui abrir', 6), 'imagem que não existe mais: diz que não deu'); ok(escrito().lower() == 'fica', 'e o texto fica')

apk = subprocess.run([os.path.join(RAIZ, 'ferramentas/outro-app/montar.sh')], capture_output=True, text=True, check=True).stdout.strip(); adb('install', '-r', '-t', apk)
abrir_app(limpo=True); teste('zerar') if not SO else None
for b in BLOCOS:
    if SO and b.__name__ not in SO: continue
    print('==', b.__name__, flush=True)
    try: b()
    except Exception as x: ok(False, f'{b.__name__} parou: {type(x).__name__} {x}')
adb('uninstall', OUTRO, ok=False); fim()
