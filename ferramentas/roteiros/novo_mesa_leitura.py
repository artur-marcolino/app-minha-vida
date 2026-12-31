"""O que o Artur apontou em 31/12/2026, no emulador, com o dedo: tocar na imagem de uma peça abre aquela, com pinça, arrastar, toque duplo e voltar; e a resposta comprida se lê inteira, sem voz.
MV_SO=imagem,resposta escolhe os pedaços. MV_PRANCHAS=a.png,b.png (no servidor de teste) usa pranchas de verdade."""
import datetime
from novo_comum import *
SO = [x for x in os.environ.get('MV_SO', '').split(',') if x]
def ate(f, s=10):
    fim_ = time.time() + s
    while True:
        v = f()
        if v or time.time() > fim_: return v
        time.sleep(.15)
def sossego(s=40): return ate(lambda: teste('sossego')['livre'], s)
def zoom():
    e = achar('Imagem aberta'); m = re.match(r'(\d+)%, (\S+), (-?\d+) (-?\d+)', (e or {}).get('s', '')) if e else None
    return (int(m[1]), m[2], int(m[3]), int(m[4])) if m else None
def meio(): b = achar('Imagem aberta')['b']; return (b[0] + b[2]) / 2, (b[1] + b[3]) / 2
def duplo(x, y): leitor_diz(f'tocar {int(x)} {int(y)} 2 40'); time.sleep(.7)
def memoria(): return int(re.search(r'TOTAL PSS:\s+(\d+)', adb('shell', 'dumpsys', 'meminfo', PAC))[1]) // 1024
BLOCOS = []
def bloco(f): BLOCOS.append(f); return f

@bloco
def imagem():
    antes = memoria(); ok(espera('Abrir prancha-2.png', 15), 'a peça mostra as duas imagens'); foto('leitura-peca'); toca('Abrir prancha-2.png'); ok(espera('2 de 2', 8), 'tocar abre aquela imagem, em tela cheia'); ok(ate(lambda: (zoom() or (0,))[0] > 0, 15), 'e lê o tamanho dela'); cabe = zoom()[0]; time.sleep(.6); foto('leitura-imagem-cabe')
    x, y = meio(); duplo(x, y); ok(ate(lambda: zoom()[0] > cabe * 2, 4), f'toque duplo aproxima ({cabe}% -> {zoom()[0]}%)'); ok(ate(lambda: zoom()[1] == 'nítida', 12), 'e fica nítida'); time.sleep(.4); foto('leitura-imagem-perto')
    a = zoom(); arrasta(x, y + d(120), x, y - d(120), 400); time.sleep(.8); b = zoom(); ok(b[3] < a[3] and b[0] == a[0], 'arrastar move'); ok(ate(lambda: zoom()[1] == 'nítida', 12), 'e continua nítida'); print('      memória do app, MB: antes', antes, 'com a prancha aberta e perto', memoria(), flush=True)
    duplo(x, y); ok(ate(lambda: zoom()[0] == cabe, 4), 'toque duplo volta a caber'); leitor_diz(f'pinca {int(x)} {int(y)} {d(40)} {d(150)} 500'); time.sleep(.7); ok(zoom()[0] > cabe * 1.8, f'pinça aproxima (até {zoom()[0]}%)'); leitor_diz(f'pinca {int(x)} {int(y)} {d(150)} {d(30)} 500'); time.sleep(.7); ok(zoom()[0] < cabe * 1.8, 'e afasta')
    if zoom()[0] != cabe: duplo(x, y); ate(lambda: zoom()[0] == cabe, 3)
    arrasta(x - d(120), y, x + d(130), y, 200); ok(espera('1 de 2', 5), 'de lado passa para a outra'); time.sleep(.6); foto('leitura-imagem-outra'); voltar(); ok(espera('Abrir prancha-2.png', 6) and not achar('Imagem aberta'), 'voltar devolve à Mesa')
@bloco
def resposta():
    http('POST', f'/api/hermes/conversas/{CASA}/enviar', {'texto': 'resumo das frentes'}); sossego(); ok(espera('Resposta inteira', 20), 'a resposta comprida abre em letra de leitura'); time.sleep(.8); foto('leitura-resposta')
    ok(achar('Resumo das frentes. Duas esperam você.') and achar('Como está'), 'com a frase e a tabela do começo'); b = achar('Resposta inteira')['b']; x = (b[0] + b[2]) / 2
    for _ in range(12):
        if achar('Quer que eu siga com as seis?'): break
        arrasta(x, b[3] - d(60), x, b[1] + d(40), 300); time.sleep(.3)
    ok(achar('Quer que eu siga com as seis?') and achar('Falta: a segunda parte de Compras.'), 'rolando, chega ao fim: a lista da última frente e a pergunta'); time.sleep(.5); foto('leitura-resposta-fim')
    toca('Recolher a resposta'); ok(espera('Ler inteira', 5) and not achar('Resposta inteira'), 'recolhe'); time.sleep(.5); foto('leitura-recolhida'); toca('Ler inteira'); ok(espera('Resposta inteira', 5), 'e abre de novo'); voltar(); ok(ate(lambda: not achar('Resposta inteira'), 4), 'voltar também recolhe')

abrir_app(limpo=True); teste('zerar'); teste('demora?ms=200'); teste('porta?v=1'); teste('mesa?v=1'); c = http('POST', '/api/hermes/conversas', {'titulo': 'Casa'}); CASA = c['id']; http('PATCH', f'/api/hermes/conversas/{CASA}', {'titulo': 'Casa'})
http('POST', f'/api/hermes/conversas/{CASA}/enviar', {'texto': 'manda as pranchas'}); sossego()
for _ in range(2): adb('shell', 'am', 'force-stop', PAC); emu.iniciar(); espera('Menu', 10) # na primeira ele soube que a Mesa existe
for f in BLOCOS:
    if SO and f.__name__ not in SO: continue
    print('--', f.__name__, datetime.datetime.now().strftime('%H:%M:%S'), flush=True)
    try: f()
    except SystemExit: raise
    except Exception as x: ok(False, f'{f.__name__} parou: {x!r}'[:200])
    teste('parar')
fim()
