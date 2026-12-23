"""Peças dos roteiros do emulador. Rode sempre pela bancada: ferramentas/bancada.sh usar python3 ferramentas/roteiros/<nome>.py
MV_APK escolhe o APK (o completo usa o encolhido); MV_FOTOS, a pasta das fotos."""
import datetime, json, os, re, subprocess, sys, time, traceback, urllib.error, urllib.request

RAIZ = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
NOME = os.path.splitext(os.path.basename(sys.argv[0]))[0]
FOTOS = os.path.join(os.environ.get('MV_FOTOS') or os.path.expanduser('~/Android/filas/fotos'), NOME); os.makedirs(FOTOS, exist_ok=True)
B = 'http://127.0.0.1:8790'; PACOTE = 'app.minhavida.teste'; ADB = os.path.expanduser('~/Android/Sdk/platform-tools/adb')
certos, ruins, INICIO = [], [], time.time()

# ---------- servidor de teste ----------
class _SemVolta(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, *a, **k): return None
_ck = None
def cookie(novo=False):
    global _ck
    if novo or not _ck:
        try: r = urllib.request.build_opener(_SemVolta).open(B + '/auth/dev')
        except urllib.error.HTTPError as e: r = e
        _ck = [v.split(';')[0] for k, v in r.headers.items() if k.lower() == 'set-cookie' and v.startswith('mv_s=')][0]
    return _ck
def http(m, caminho, corpo=None, cab={}):
    q = urllib.request.Request(B + caminho, method=m, data=json.dumps(corpo).encode() if corpo is not None else None if m == 'GET' else b'', headers={'cookie': cookie(), 'origin': B, 'content-type': 'application/json', **cab})
    t = urllib.request.urlopen(q, timeout=30).read().decode()
    try: return json.loads(t)
    except ValueError: return t
def teste(caminho): return http('POST', '/teste/' + caminho)
def docs(): return http('GET', '/api/docs', cab={'x-have': '{}'})
def itens(mod): return (docs()['docs'].get(mod) or {'items': []})['items']
def mudar(mod, f):
    d = docs(); x = d['docs'][mod]; f(x); http('PUT', '/api/docs/' + mod, x, {'x-base-rev': str(d['revs'][mod])})
def decisoes(): return str(teste('decisoes')).split()
def agentes(): return {a['titulo']: a for a in http('GET', '/api/hermes/agentes')['agentes']}
def hermes(): return teste('hermes')

# ---------- emulador ----------
def adb(*a): return subprocess.run([ADB, '-s', 'emulator-5580', *a], capture_output=True, text=True, timeout=120).stdout
def emu(*a, quieto=False):
    r = subprocess.run([sys.executable, RAIZ + '/ferramentas/emu.py', *a], capture_output=True, text=True, timeout=180)
    if r.returncode and not quieto: print('      emu', a, (r.stdout + r.stderr).strip()[:200], flush=True)
    return r
def ver(): return emu('ver').stdout
def tem(t): return t in ver()
def ate(f, s=15):
    fim_ = time.time() + s
    while True:
        try:
            r = f()
            if r: return r
        except (KeyError, IndexError, StopIteration, ValueError, urllib.error.URLError, ConnectionError): pass
        if time.time() > fim_: return False
        time.sleep(.5)
def espera(t, s=12): return ate(lambda: tem(t), s)
def tocar(t, s=6):
    """Espera o elemento aparecer, em vez de dormir um tempo fixo."""
    r = ate(lambda: emu('tocar', t, quieto=True).returncode == 0, s)
    if not r: print(f'      não achei «{t}»', flush=True)
    return bool(r)
def escrever(t): emu('escrever', t)
def voltar(): emu('tecla', 'voltar')
def casa(): emu('tecla', 'casa')
def teclado(): return 'mInputShown=true' in adb('shell', 'dumpsys', 'input_method')
def fechar_teclado():
    if teclado(): voltar(); time.sleep(.8)
def ir(destino): adb('shell', f"am start -n {PACOTE}/app.minhavida.MainActivity --es destino '{destino}'"); time.sleep(1.8)
def abrir(limpo=False): r = emu('abrir', *(['--limpo'] if limpo else [])); return r.returncode == 0
def reabrir(): adb('shell', 'am', 'start', '-n', PACOTE + '/app.minhavida.MainActivity'); time.sleep(3)
def matar(): adb('shell', 'am', 'force-stop', PACOTE)
def foto(n): emu('foto', f'{FOTOS}/{n}.png')

# ---------- notificações ----------
def avisos():
    """[(marca, título, texto)] do app, como o Android guarda."""
    l = []
    for r in re.split(r'NotificationRecord\(', adb('shell', 'dumpsys', 'notification', '--noredact').split('mArchive')[0])[1:]:
        if 'pkg=' + PACOTE not in r[:300]: continue
        p = lambda e: (re.search(e, r) or [None, ''])[1].strip()
        l.append((p(r'tag=([^ )]+)'), p(r'android\.title=\w+ \((.*)\)'), p(r'android\.text=\w+ \((.*)\)')))
    return l
def aviso(t): return [a for a in avisos() if any(t in x for x in a)]
def cortina(aberta=True): adb('shell', 'cmd', 'statusbar', 'expand-notifications' if aberta else 'collapse'); time.sleep(1.5)

# ---------- resultado ----------
def ok(nome, v, extra=''):
    (certos if v else ruins).append(nome); print(('ok    ' if v else 'FALHA ') + nome + (f'  [{str(extra)[:300]}]' if extra != '' and not v else ''), flush=True)
    if not v: foto('falha-' + re.sub(r'\W+', '-', nome)[:40]); open(FOTOS + '/falha-' + re.sub(r'\W+', '-', nome)[:40] + '.txt', 'w').write(ver())
    return bool(v)
def bloco(f):
    """Uma falha num pedaço não derruba o resto do roteiro."""
    so = os.environ.get('MV_SO') # MV_SO="preparar,vencido" roda só esses pedaços
    if so and f.__name__ not in so.split(','): return f
    t = time.time(); print('== ' + f.__name__.replace('_', ' '), flush=True)
    try: f()
    except Exception as e: traceback.print_exc(limit=2, file=sys.stdout); ok(f'{f.__name__}: o roteiro seguiu até o fim', False, e)
    print(f'      {time.time() - t:.0f} s', flush=True); return f
def fim():
    r = emu('erros', quieto=True); ok('sem quedas no app', r.returncode == 0, r.stdout[:600])
    print(f'FIM {NOME}: {len(certos)} ok, {len(ruins)} falhas, {time.time() - INICIO:.0f} s', ruins or '', flush=True); sys.exit(1 if ruins or not certos else 0)
