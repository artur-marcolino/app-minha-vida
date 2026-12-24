#!/usr/bin/env python3
"""Mãos e olhos no emulador, para testar o app como o dono usa.

  emu.py abrir [--limpo]          instala o APK de teste, abre e entra no servidor de teste (127.0.0.1:8790)
  emu.py limpar                   apaga os dados do app
  emu.py ver                      lista o que está na tela: texto, descrição e posição
  emu.py tocar "texto"            toca no elemento com esse texto ou descrição (exato, depois por trecho); --segurar
  emu.py escrever "texto"         digita no campo com foco (aceita acentos)
  emu.py tecla voltar|enter|casa
  emu.py rolar baixo|cima
  emu.py foto <arquivo.png>
  emu.py esperar "texto" [seg]
  emu.py erros                    quedas e erros do app no logcat desde o último abrir
  emu.py rede on|off
  MV_SERVIDOR=porta               usa outro servidor do computador em vez do de teste (8790)
"""
import hashlib, os, re, subprocess, sys, time, xml.etree.ElementTree as ET
ADB = os.path.expanduser('~/Android/Sdk/platform-tools/adb'); SERIE = os.environ.get('MV_EMU', 'emulator-5580'); PACOTE = 'app.minhavida.teste'
APK = os.environ.get('MV_APK') or os.path.join(os.path.dirname(os.path.abspath(__file__)), '../android/app/build/outputs/apk/debug/app-debug.apk')
def adb(*a, ok=True, bruto=False):
    r = subprocess.run([ADB, '-s', SERIE, *a], capture_output=True, timeout=120)
    if ok and r.returncode: sys.exit('adb ' + ' '.join(a[:3]) + ': ' + (r.stderr or r.stdout).decode(errors='replace')[:400])
    return r.stdout if bruto else r.stdout.decode(errors='replace')
LEITOR = os.path.join(os.path.dirname(os.path.abspath(__file__)), 'leitor/Leitor.java')
def leitor():
    """Compila uma vez e deixa no aparelho; o nome leva o resumo do código."""
    n = f"leitor-{hashlib.sha256(open(LEITOR, 'rb').read()).hexdigest()[:12]}.jar"; aqui = os.path.expanduser('~/Android/filas/' + n); la = '/data/local/tmp/' + n
    if not os.path.exists(aqui):
        import glob, tempfile
        sdk = os.path.expanduser('~/Android/Sdk'); jdk = os.path.expanduser('~/Android/jdk'); base = sorted(glob.glob(sdk + '/platforms/android-37*/android.jar'))[-1]; amb = {**os.environ, 'JAVA_HOME': jdk, 'PATH': jdk + '/bin:' + os.environ['PATH']}
        with tempfile.TemporaryDirectory() as t:
            subprocess.run([jdk + '/bin/javac', '-nowarn', '--release', '17', '-cp', base, '-d', t, LEITOR], check=True, capture_output=True); subprocess.run([sorted(glob.glob(sdk + '/build-tools/*/d8'))[-1], '--release', '--min-api', '29', '--lib', base, '--output', t + '/l.jar', *glob.glob(t + '/*.class')], check=True, env=amb); os.replace(t + '/l.jar', aqui) if os.stat(t).st_dev == os.stat(os.path.dirname(aqui)).st_dev else __import__('shutil').copy(t + '/l.jar', aqui)
    return aqui, la
def ler():
    global TAMANHO
    aqui, la = leitor(); TAMANHO = globals().get('TAMANHO') or re.findall(r'\d+', adb('shell', 'wm', 'size'))[-2:]; c = lambda: adb('exec-out', f'CLASSPATH={la} app_process / Leitor {" ".join(TAMANHO)} 2>&1', ok=False); s = c()
    if 'ClassNotFound' in s or 'NoClassDef' in s or 'Aborted' in s and '<?xml' not in s: adb('push', aqui, la); s = c()
    return s
def tela():
    for _ in range(6):
        s = ler(); i = s.find('<?xml'); f = s.rfind('</hierarchy>')
        if i >= 0 and f > 0:
            out = []
            for n in ET.fromstring(s[i:f + 12]).iter('node'):
                t = n.get('text') or ''; d = n.get('content-desc') or ''; x1, y1, x2, y2 = map(int, re.findall(r'-?\d+', n.get('bounds')))
                if (t or d or n.get('class', '').endswith('EditText')) and x2 > x1 and y2 > y1: out.append(dict(t=t, d=d, b=(x1, y1, x2, y2), marcado=n.get('checked') == 'true', campo=n.get('class', '').endswith('EditText'), toque=n.get('clickable') == 'true'))
            return out
        time.sleep(.6)
    sys.exit('não consegui ler a tela')
def achar(txt, l=None):
    l = l or tela(); b = txt.lower()
    for f in (lambda e: b in (e['t'].lower(), e['d'].lower()), lambda e: b in e['t'].lower() or b in e['d'].lower()):
        c = [e for e in l if f(e)]
        if c: return sorted(c, key=lambda e: not e['toque'])[0]
def limpar_dados():
    """O Android ainda tira a tarefa antiga depois que o "pm clear" volta, e mata o processo que nascer nesse meio-tempo: a tela ficaria presa na abertura."""
    adb('shell', 'am', 'force-stop', PACOTE); adb('shell', 'pm', 'clear', PACOTE)
    for _ in range(20):
        if PACOTE not in adb('shell', 'dumpsys activity recents | grep -E "Recent #|realActivity"', ok=False): break
        time.sleep(.3)
    time.sleep(1)
def iniciar():
    for _ in range(3):
        r = adb('shell', 'timeout', '25', 'am', 'start', '-W', '-n', PACOTE + '/app.minhavida.MainActivity', ok=False)
        if 'Complete' in r and adb('shell', 'pidof', PACOTE, ok=False).strip(): return r.strip().splitlines()[-2]
        adb('shell', 'am', 'force-stop', PACOTE); time.sleep(2)
    sys.exit('o Android não abriu o app: ' + r[-200:])
def main():
    a = sys.argv[1:]; o = a[0] if a else ''
    if o == 'abrir':
        adb('reverse', 'tcp:8790', 'tcp:' + os.environ.get('MV_SERVIDOR', '8790')); adb('install', '-r', '-t', APK)
        if '--limpo' in a: limpar_dados()
        adb('shell', 'pm', 'grant', PACOTE, 'android.permission.POST_NOTIFICATIONS', ok=False); adb('shell', 'pm', 'grant', PACOTE, 'android.permission.RECORD_AUDIO', ok=False)
        adb('logcat', '-c'); adb('shell', 'am', 'force-stop', PACOTE); print(iniciar())
        for n in range(40):
            if n % 8 == 7: adb('shell', 'am', 'start', '-n', PACOTE + '/app.minhavida.MainActivity')
            l = tela(); e = achar('Entrar no servidor de teste', l)
            if e: tocar(e); time.sleep(3); continue
            if achar('Tarefas', l) and achar('Mais', l): break
            time.sleep(.7)
        else: sys.exit('o app não abriu')
        time.sleep(1.5)
    elif o == 'limpar': limpar_dados()
    elif o == 'ver':
        for e in tela(): print(f"{e['b']} {'[campo] ' if e['campo'] else ''}{'[x] ' if e['marcado'] else ''}{e['t']}{' {' + e['d'] + '}' if e['d'] and e['d'] != e['t'] else ''}")
    elif o == 'tocar':
        e = achar(a[1]) or sys.exit(f'não achei «{a[1]}»'); tocar(e, '--segurar' in a); time.sleep(.6)
    elif o == 'escrever':
        # o "input text" do Android não aceita acento; o colar aceita
        if a[1].isascii(): adb('shell', 'input', 'text', "'" + a[1].replace("'", "'\\''").replace(' ', '%s') + "'")
        else: adb('shell', 'am', 'broadcast', '-n', PACOTE + '/app.minhavida.Digitar', '--es', 'texto', "'" + a[1].replace("'", "'\\''") + "'"); adb('shell', 'input', 'keyevent', '279')
        time.sleep(.4)
    elif o == 'tecla': adb('shell', 'input', 'keyevent', {'voltar': '4', 'enter': '66', 'casa': '3'}[a[1]]); time.sleep(.6)
    elif o == 'rolar': y = (1700, 700) if a[1] == 'baixo' else (700, 1700); adb('shell', 'input', 'swipe', '540', str(y[0]), '540', str(y[1]), '300'); time.sleep(.8)
    elif o == 'foto': open(a[1], 'wb').write(adb('exec-out', 'screencap', '-p', bruto=True)); print(a[1])
    elif o == 'esperar':
        fim = time.time() + float(a[2] if len(a) > 2 else 10)
        while time.time() < fim:
            if achar(a[1]): return print('ok')
            time.sleep(.5)
        sys.exit(f'não apareceu «{a[1]}»')
    elif o == 'erros':
        s = adb('logcat', '-d', '-v', 'brief', '*:E'); pid = adb('shell', 'pidof', PACOTE, ok=False).strip() or 'nenhum'
        # só o que é do app: quedas e o que ele mesmo registrou como erro
        l = [x for x in s.splitlines() if re.match(r'E/(AndroidRuntime|Armazem|Avisos|Conversas?|CoilImage\w*)\s*\(', x)]; l = [x for x in l if 'AndroidRuntime' in x or f'({pid:>5})' in x]
        print('\n'.join(l[:60]) or 'sem erros'); sys.exit(1 if l else 0)
    elif o == 'rede': adb('shell', 'svc', 'wifi', 'enable' if a[1] == 'on' else 'disable'); adb('shell', 'svc', 'data', 'enable' if a[1] == 'on' else 'disable'); time.sleep(2)
    else: sys.exit(__doc__)
def tocar(e, segurar=False):
    x = (e['b'][0] + e['b'][2]) // 2; y = (e['b'][1] + e['b'][3]) // 2
    adb('shell', 'input', 'swipe', str(x), str(y), str(x), str(y), '900') if segurar else adb('shell', 'input', 'tap', str(x), str(y))
main()
