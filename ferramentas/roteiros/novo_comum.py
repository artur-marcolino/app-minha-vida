"""O que os roteiros do app novo (android/novo) usam. Rode por: ferramentas/bancada.sh usar python3 ferramentas/roteiros/<roteiro>.py"""
import json, os, re, subprocess, sys, time, urllib.error, urllib.request
AQUI = os.path.dirname(os.path.abspath(__file__)); RAIZ = os.path.join(AQUI, '../..')
sys.path.insert(0, os.path.join(AQUI, '..')); import emu  # noqa: E402
from emu import adb, achar, tela, tocar as _tocar, leitor_diz  # noqa: E402
# o emulador lembra do que o roteiro de antes mudou, ainda mais se foi desligado logo depois: começa sempre igual
for x in (('settings', 'put', 'system', 'font_scale', '1.0'), ('wm', 'density', 'reset'), ('wm', 'size', 'reset'), ('cmd', 'uimode', 'night', 'no')): adb('shell', *x, ok=False)
FOTOS = os.environ.get('MV_FOTOS', os.path.expanduser('~/.hermes/cache/scratch/novo/emu')); os.makedirs(FOTOS, exist_ok=True); PAC = emu.PACOTE; FALHAS = []; PASSOU = 0
DESISTIR = int(os.environ.get('MV_DESISTIR') or 0) # enquanto se escreve a prova (bancada.sh prova): com 3 falhas por pedaço que pode falhar, o resto da volta só gasta tempo. No mudanca e na madrugada vai sempre até o fim
def d(x): return int(x * densidade() / 160)
_dens = None
def densidade():
    global _dens
    _dens = _dens or int(re.findall(r'\d+', adb('shell', 'wm', 'density'))[-1]); return _dens
def tamanho(): return tuple(map(int, re.findall(r'\d+', adb('shell', 'wm', 'size'))[-2:]))
def foto(n): p = os.path.join(FOTOS, n + '.png'); open(p, 'wb').write(adb('exec-out', 'screencap', '-p', bruto=True)); return p
def ok(cond, frase):
    global PASSOU
    if cond: PASSOU += 1; print('ok    ', frase, flush=True)
    else:
        FALHAS.append(frase); print('FALHA ', frase, flush=True); f = foto('falha-' + re.sub(r'\W+', '-', frase)[:50])
        try: print('      na tela: ' + ' · '.join(dict.fromkeys(textos()))[:420] + '\n      foto: ' + f, flush=True)
        except SystemExit: pass
        if DESISTIR and len(FALHAS) == 3 * DESISTIR: print(f'      parei aqui: {len(FALHAS)} falhas'); fim()
    return bool(cond)
def espera(txt, s=8, some=False):
    fim = time.time() + s
    while time.time() < fim:
        e = achar(txt)
        if bool(e) != some: return e or True
        time.sleep(.12)
    return None
def toca(txt, segurar=False, s=8):
    e = espera(txt, s)
    if not e: ok(False, f'achar «{txt}» para tocar'); return False
    e = emu.parado(txt) or e; _tocar(e, segurar); time.sleep(.12); return True
def toca_em(x, y): leitor_diz(f'tocar {int(x)} {int(y)} 1 40')
def arrasta(x1, y1, x2, y2, ms=250): leitor_diz(f'arrastar {int(x1)} {int(y1)} {int(x2)} {int(y2)} {ms}'); time.sleep(.1)
def escreve(t): emu.main(['escrever', t])
def voltar(): emu.teclas(4); time.sleep(.35)
def textos(): return [e['t'] or e['d'] for e in tela()]
def _instalar():
    # app na frente durante a atualização: o Android 17 o reabre sozinho logo depois, por cima do que o roteiro abriu
    adb('shell', 'input', 'keyevent', '3'); adb('shell', 'am', 'force-stop', PAC); emu.instalar()
def abrir_vitrine(t='vitrine/pecas'):
    _instalar(); adb('shell', 'am', 'force-stop', PAC); adb('logcat', '-c'); adb('shell', 'am', 'start', '-W', '-n', f'{PAC}/app.minhavida.novo.VitrineActivity', '-e', 'tela', t)
def abrir_app(t=None, limpo=False, **p):
    """O app de verdade, com a conta do servidor de teste (8790). t = a tela, ex.: abrir_app('financas/conta', id=3)."""
    adb('reverse', 'tcp:8790', 'tcp:' + os.environ.get('MV_SERVIDOR', '8790')); _instalar(); adb('shell', 'am', 'force-stop', PAC); adb('logcat', '-c')
    if limpo: emu.limpar_dados()
    emu.iniciar()
    for n in range(100):
        l = tela(); e = achar('Entrar no servidor de teste', l)
        if e: _tocar(e); time.sleep(1)
        elif achar('Menu', l) or achar('Voltar', l) or achar('Fechar', l): break
        else: time.sleep(.2)
    else: sys.exit('o app não abriu')
    if t: ir_para(t, **p)
def ir_para(t, **p): adb('shell', 'am', 'start', '-n', f'{PAC}/app.minhavida.MainActivity', '-e', 'destino', "'TELA|" + t + ''.join(f'&{k}={v}' for k, v in p.items()) + "'"); time.sleep(.8)
# ---------- servidor de teste: para semear e para conferir o que ficou gravado ----------
B = 'http://127.0.0.1:' + os.environ.get('MV_SERVIDOR', '8790')
class _SemVolta(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, *a, **k): return None
_ck = None
def _cookie():
    global _ck
    if not _ck:
        try: r = urllib.request.build_opener(_SemVolta).open(B + '/auth/dev')
        except urllib.error.HTTPError as e: r = e
        _ck = [v.split(';')[0] for k, v in r.headers.items() if k.lower() == 'set-cookie' and v.startswith('mv_s=')][0]
    return _ck
def http(m, caminho, corpo=None):
    q = urllib.request.Request(B + caminho, method=m, data=json.dumps(corpo).encode() if corpo is not None else None if m == 'GET' else b'', headers={'cookie': _cookie(), 'origin': B, 'content-type': 'application/json'})
    t = urllib.request.urlopen(q, timeout=30).read().decode()
    try: return json.loads(t)
    except ValueError: return t
def teste(caminho): return http('POST', '/teste/' + caminho)
def fim():
    if FALHAS: print('REPETIR') # a bancada roda de novo, para separar defeito de tropeço; queda do app não se repete: já é defeito
    r = subprocess.run([sys.executable, os.path.join(AQUI, '../emu.py'), 'erros'], capture_output=True, text=True); print('erros do app:', r.stdout.strip()[:1500]); ok(r.returncode == 0, 'nenhuma queda nem erro no registro')
    print(f'{PASSOU} passaram, {len(FALHAS)} falharam' + (': ' + '; '.join(FALHAS) if FALHAS else '')); sys.exit(1 if FALHAS else 0)
