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
import hashlib, os, re, socket, subprocess, sys, time, urllib.parse, xml.etree.ElementTree as ET
ADB = os.path.expanduser('~/Android/Sdk/platform-tools/adb'); SERIE = os.environ.get('MV_EMU', 'emulator-5580'); PACOTE = os.environ.get('MV_PACOTE', 'app.minhavida.teste') # o que está no ar e o de sempre (a volta) têm o mesmo nome; o que instala ao lado (-Pmv.novo=1) é app.minhavida.novo.teste
APK = os.environ.get('MV_APK') or os.path.join(os.path.dirname(os.path.abspath(__file__)), '../android/novo/build/outputs/apk/debug/novo-debug.apk')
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
LIGADO = False; PORTA = None
def porta_do_leitor(nome, abrir=False):
    """A porta do computador que o adb já ligou a este leitor. Com abrir, liga uma, livre, que o adb escolhe: num número fixo, qualquer outro programa que o ocupe cega todos os roteiros."""
    for l in adb('forward', '--list').splitlines():
        c = l.split()
        if len(c) == 3 and c[0] == SERIE and c[2] == 'localabstract:' + nome: return int(c[1].removeprefix('tcp:'))
    return int(adb('forward', 'tcp:0', 'localabstract:' + nome)) if abrir else None
def _pedir(linha):
    ler_ = linha.startswith('ler ') # ler de novo não muda nada; digitar ou tocar de novo, sim: numa máquina ocupada a frase entrava dez vezes na caixa
    with socket.create_connection(('127.0.0.1', PORTA), timeout=20 if ler_ else 120) as s:
        s.sendall((linha + '\n').encode())
        try: b = b''.join(iter(lambda: s.recv(65536), b''))
        except TimeoutError:
            if ler_: raise
            sys.exit(f'o emulador levou mais de 2 min em «{linha[:40]}»: máquina ocupada demais, nada se conclui')
    if not b: raise ConnectionError('o leitor não respondeu') # o adb aceita a conexão mesmo sem ninguém do outro lado
    return b.decode(errors='replace')
def colar(t): adb('shell', 'am', 'broadcast', '-n', PACOTE + '/app.minhavida.Digitar', '--es', 'texto', "'" + t.replace("'", "'\\''") + "'"); teclas(279)
def trocado(t, campos):
    """O texto de um campo que é quase o digitado, com alguma palavra trocada pelo corretor. Só maiúscula diferente não conta."""
    import difflib
    d = t.casefold().strip()
    for c in campos:
        x = c.casefold().strip()
        if x != d and len(x.split()) == len(d.split()) and any(p in d.split() for p in x.split()) and difflib.SequenceMatcher(None, x, d).ratio() > .6: return c
def leitor_diz(linha):
    """Fala com o Leitor que fica ligado no emulador; se ele não está lá (emulador novo, código mudou), põe e liga. Um só por vez: o Android não aceita dois."""
    global LIGADO, PORTA
    try:
        if not LIGADO: PORTA = porta_do_leitor(os.path.basename(leitor()[1])[:-4])
        if PORTA: r = _pedir(linha); LIGADO = True; return r # o que atende é deste código, e não o de antes
    except (OSError, ConnectionError): pass
    aqui, la = leitor(); nome = os.path.basename(la)[:-4]
    if 'No such' in adb('shell', f'ls {la} 2>&1', ok=False): adb('push', aqui, la)
    adb('shell', "pkill -f '[L]eitor leitor-'", ok=False); PORTA = porta_do_leitor(nome, abrir=True); adb('shell', f'CLASSPATH={la} setsid app_process / Leitor {nome} >/data/local/tmp/leitor.log 2>&1 &')
    for _ in range(60):
        try: return _pedir(linha)
        except (OSError, ConnectionError): time.sleep(.1)
    sys.exit('o leitor não ligou: ' + adb('shell', 'tail -5 /data/local/tmp/leitor.log', ok=False))
def ler(quieta=150, prazo=1200):
    """quieta: há quanto tempo nada muda na tela (o Compose avisa mudanças em lotes de 100 ms); prazo: depois dele, lê como estiver."""
    global TAMANHO
    TAMANHO = globals().get('TAMANHO') or re.findall(r'\d+', adb('shell', 'wm', 'size'))[-2:]
    return leitor_diz(f'ler {" ".join(TAMANHO)} {quieta} {prazo}')
def tela(quieta=150, prazo=1200):
    for _ in range(12):
        s = ler(quieta, prazo); i = s.find('<?xml'); f = s.rfind('</hierarchy>')
        if i >= 0 and f > 0:
            out = []
            for n in ET.fromstring(s[i:f + 12]).iter('node'):
                t = n.get('text') or ''; d = n.get('content-desc') or ''; x1, y1, x2, y2 = map(int, re.findall(r'-?\d+', n.get('bounds')))
                if (t or d or n.get('class', '').endswith('EditText')) and x2 > x1 and y2 > y1: out.append(dict(t=t, d=d, s=n.get('state') or '', b=(x1, y1, x2, y2), marcado=n.get('checked') == 'true', campo=n.get('class', '').endswith('EditText'), toque=n.get('clickable') == 'true'))
            return out
        time.sleep(.3)
    sys.exit('não consegui ler a tela')
def achar(txt, l=None):
    l = l or tela(); b = txt.lower() # inteiro; depois o começo até a vírgula ("Sexta, 1" é "Sexta, 1, com algo marcado", e não "Sexta, 11"); por fim, um pedaço
    for f in (lambda e: b in (e['t'].lower(), e['d'].lower()), lambda e: e['d'].lower().startswith(b + ', '), lambda e: b in e['t'].lower() or b in e['d'].lower()):
        c = [e for e in l if f(e)]
        if c: return sorted(c, key=lambda e: not e['toque'])[0]
def parado(txt):
    """O elemento, depois que parou de se mexer: com a tela ainda entrando, o toque cairia no lugar antigo."""
    e = achar(txt)
    for _ in range(8):
        if not e: return
        time.sleep(.05); n = achar(txt, tela(60, 300))
        if n and n['b'] == e['b']: return n
        e = n or achar(txt)
    return e
def instalar():
    """Só se o que está no aparelho não é este mesmo arquivo."""
    la = adb('shell', f'p=$(pm path {PACOTE} | cut -d: -f2); [ -n "$p" ] && sha256sum $p', ok=False).split(' ')[0]
    if la != hashlib.sha256(open(APK, 'rb').read()).hexdigest() and 'Success' not in adb('install', '-r', '-t', APK, ok=False): adb('uninstall', PACOTE, ok=False); adb('install', '-t', APK) # do novo para o de sempre a versão desce, e o Android só aceita do zero
def limpar_dados():
    """O Android ainda tira a tarefa antiga depois que o "pm clear" volta, e mata o processo que nascer nesse meio-tempo: a tela ficaria presa na abertura."""
    adb('shell', 'am', 'force-stop', PACOTE); adb('shell', 'pm', 'clear', PACOTE)
    for _ in range(20):
        if PACOTE not in adb('shell', 'dumpsys activity recents | grep -E "Recent #|realActivity"', ok=False): break
        time.sleep(.1)
    time.sleep(.5)
def iniciar():
    for _ in range(3):
        r = adb('shell', 'timeout', '25', 'am', 'start', '-W', '-n', PACOTE + '/app.minhavida.MainActivity', ok=False)
        if 'Complete' in r and adb('shell', 'pidof', PACOTE, ok=False).strip(): return r.strip().splitlines()[-2]
        adb('shell', 'am', 'force-stop', PACOTE); time.sleep(2)
    sys.exit('o Android não abriu o app: ' + r[-200:])
def quedas_nossas(l):
    """Tira do registro a queda que o Android diz ser de OUTRO programa ("Process: com.google.android.gms"). Sem essa linha, ou com o nome do app nela, fica: na dúvida, é nossa."""
    pid = lambda x: (re.match(r'E/AndroidRuntime\s*\(\s*(\d+)', x) or [None, ''])[1]; dono = {}
    for x in l:
        m = re.search(r': Process: ([\w.]+)', x)
        if pid(x) and m: dono.setdefault(pid(x), set()).add(m[1])
    alheio = {p for p, d in dono.items() if not any(n.startswith('app.minhavida') for n in d)}
    return [x for x in l if pid(x) not in alheio]
def main(a):
    o = a[0] if a else ''
    if o == 'abrir':
        adb('reverse', 'tcp:8790', 'tcp:' + os.environ.get('MV_SERVIDOR', '8790')); instalar()
        if '--limpo' in a: limpar_dados()
        adb('shell', 'pm', 'grant', PACOTE, 'android.permission.POST_NOTIFICATIONS', ok=False); adb('shell', 'pm', 'grant', PACOTE, 'android.permission.RECORD_AUDIO', ok=False)
        adb('logcat', '-c'); adb('shell', 'am', 'force-stop', PACOTE); print(iniciar())
        for n in range(120):
            if n % 25 == 24: adb('shell', 'am', 'start', '-n', PACOTE + '/app.minhavida.MainActivity')
            l = tela(); e = achar('Entrar no servidor de teste', l)
            if e:
                # o toque do leitor pode não chegar logo depois de instalar: a cada 8 vezes, o do próprio Android; na 24ª, o app começa de novo
                if n % 24 == 23: adb('shell', 'am', 'force-stop', PACOTE); iniciar()
                elif n % 8 == 7: adb('shell', 'input', 'tap', str((e['b'][0] + e['b'][2]) // 2), str((e['b'][1] + e['b'][3]) // 2)); time.sleep(2)
                else: tocar(e); time.sleep(.5)
                continue
            if achar('Menu', l) or achar('Voltar', l) or achar('Tarefas', l) and achar('Mais', l): break # o app novo, ou o de sempre
            time.sleep(.2)
        else: sys.exit('o app não abriu')
        tela(400, 3000) # a primeira sincronia ainda desenha
    elif o == 'limpar': limpar_dados()
    elif o == 'ver':
        for e in tela(): print(f"{e['b']} {'[campo] ' if e['campo'] else ''}{'[x] ' if e['marcado'] else ''}{e['t']}{' {' + e['d'] + '}' if e['d'] and e['d'] != e['t'] else ''}")
    elif o == 'tocar':
        e = parado(a[1]) or sys.exit(f'não achei «{a[1]}»'); tocar(e, '--segurar' in a); time.sleep(.15)
    elif o == 'escrever':
        # digitar antes de o teclado estar de pé perde a primeira letra ("rabalho aprovar"): espera por ele, até 4 s. Campo sem teclado segue assim mesmo
        for _ in range(20):
            if 'mInputShown=true' in adb('shell', 'dumpsys', 'input_method', ok=False): break
            time.sleep(.2)
        # o teclado virtual não tem acento; o colar aceita
        # e nos Androids antigos ele corrige sozinho: "aprovar" virava "approval"
        if a[1].isascii() and int(adb('shell', 'getprop', 'ro.build.version.sdk')) >= 31:
            r = leitor_diz('texto ' + urllib.parse.quote(a[1])); r == 'ok' or sys.exit(r)
            if ' ' in a[1]: # o corretor troca a palavra quando vem o espaço ("Comprar pilha" virou "Compared pilha" em 31/12/2026)
                time.sleep(.15); e = trocado(a[1], [x['t'] for x in tela() if x['campo']])
                if e: teclas(*[67] * (len(e) + 8)); colar(a[1]); print(f'o teclado trocou «{a[1]}» por «{e}»: pus de volta')
        else: colar(a[1])
        time.sleep(.15)
    elif o == 'tecla': teclas({'voltar': 4, 'enter': 66, 'casa': 3}[a[1]]); time.sleep(.2)
    elif o == 'rolar': y = (1700, 700) if a[1] == 'baixo' else (700, 1700); leitor_diz(f'arrastar 540 {y[0]} 540 {y[1]} 300'); time.sleep(.2)
    elif o == 'foto': open(a[1], 'wb').write(adb('exec-out', 'screencap', '-p', bruto=True)); print(a[1])
    elif o == 'esperar':
        fim = time.time() + float(a[2] if len(a) > 2 else 10)
        while time.time() < fim:
            if achar(a[1]): return print('ok')
            time.sleep(.15)
        sys.exit(f'não apareceu «{a[1]}»')
    elif o == 'erros':
        s = adb('logcat', '-d', '-v', 'brief', '*:E'); pid = adb('shell', 'pidof', PACOTE, ok=False).strip() or 'nenhum'
        # só o que é do app: quedas e o que ele mesmo registrou como erro
        l = [x for x in s.splitlines() if re.match(r'E/(AndroidRuntime|Armazem|Avisos|Conversas?|CoilImage\w*)\s*\(', x)]; l = quedas_nossas(l); l = [x for x in l if 'AndroidRuntime' in x or f'({pid:>5})' in x] + [x for x in s.splitlines() if f'ANR in {PACOTE}' in x] # e travamento
        print('\n'.join(l[:60]) or 'sem erros'); sys.exit(1 if l else 0)
    elif o == 'rede': adb('shell', 'svc', 'wifi', 'enable' if a[1] == 'on' else 'disable'); adb('shell', 'svc', 'data', 'enable' if a[1] == 'on' else 'disable'); time.sleep(2)
    else: sys.exit(__doc__)
def tocar(e, segurar=False): leitor_diz(f"tocar {(e['b'][0] + e['b'][2]) // 2} {(e['b'][1] + e['b'][3]) // 2} 1 {900 if segurar else 40}")
def teclas(*k): leitor_diz('teclas ' + ' '.join(map(str, k)))
if __name__ == '__main__': main(sys.argv[1:])
