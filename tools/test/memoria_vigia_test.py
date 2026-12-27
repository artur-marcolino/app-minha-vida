#!/usr/bin/env python3
"""Vigia da memória contra processos de verdade, numa fatia só da prova (provacaixa.slice, 1 GB).
Rode à mão: python3 -I tools/test/memoria_vigia_test.py     (MV_SO=estouro,caixa,faxina,pausa roda só essas partes)
O vigia da prova só mexe em processo com MV_PROVA no ambiente, a memória livre dele é simulada e o aviso vai para um servidor falso.
Nada dos agentes é tocado. Precisa de 6 GB livres (o estouro usa pouco mais de 1 GB)."""
import http.server, json, os, re, signal, socket, subprocess, sys, tempfile, threading, time

RAIZ = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
VIGIA = os.path.join(RAIZ, 'servidor/memoria/vigia.py')
UID, EU = os.getuid(), os.getpid()
BASE = f'/sys/fs/cgroup/user.slice/user-{UID}.slice/user@{UID}.service'
FATIA = 'provacaixa.slice'
GATEWAY = f'prova-gateway-{EU}.service'
D = tempfile.mkdtemp(prefix='prova-memoria-', dir=os.environ.get('TMPDIR'))
MARCA = f'MV_PROVA={os.path.basename(D)}'
SIMULA, ESTADO = f'{D}/livre', f'{D}/estado.json'
LIMPO = {k: v for k, v in os.environ.items() if 'HERMES' not in k}
LIMPO.update([MARCA.split('=')])
falhas, feitas, avisos = [], 0, []


def confere(nome, ok, extra=''):
    global feitas
    feitas += 1
    print(('ok    ' if ok else 'FALHA ') + nome, '' if ok else extra, flush=True)
    if not ok: falhas.append(nome)
def sh(*a, **k): return subprocess.run(a, capture_output=True, text=True, **k)
def livre(mb):
    with open(SIMULA + '.n', 'w') as f: f.write(str(mb))
    os.replace(SIMULA + '.n', SIMULA)
def onde(p):
    try: return open(f'/proc/{p}/cgroup').read().strip().split('::')[1]
    except OSError: return ''
def ate(f, s=15):
    fim = time.time() + s
    while time.time() < fim:
        if r := f(): return r
        time.sleep(.1)
    return f()
def escopo(nome, cmd, sessao='', fatia=FATIA, env=LIMPO):
    env = dict(env, **({'HERMES_SESSION_ID': sessao} if sessao else {}))
    return subprocess.Popen(['systemd-run', '--user', '--scope', '--quiet', '--collect', f'--slice={fatia}', f'--unit=prova-{nome}-{EU}', '--', *cmd],
                            env=env, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL, start_new_session=True)
def servico(nome, *cmd): return sh('systemd-run', '--user', '--quiet', '--collect', f'--unit={nome}', f'--setenv={MARCA}', *cmd)
def ativo(nome): return sh('systemctl', '--user', 'is-active', nome).stdout.strip() == 'active'
def chrome(perfil, *extra):
    return ['google-chrome', f'--user-data-dir={D}/{perfil}', '--no-first-run', '--no-default-browser-check', '--password-store=basic', *extra, 'about:blank']
def linha(p):
    try: return open(f'/proc/{p}/cmdline', 'rb').read()
    except OSError: return b''
def principal(perfil):
    for p in filter(str.isdigit, os.listdir('/proc')):
        c = linha(p).replace(b' ', b'\0')                      # o Chrome troca os separadores por espaço
        if f'--user-data-dir={D}/{perfil}\0'.encode() in c and b'--type=' not in c and c.startswith(b'/opt/google/chrome/chrome\0'): return int(p)
    return 0
def vivo(p):
    try: return open(f'/proc/{p}/stat', 'rb').read().rsplit(b') ', 1)[1][:1] != b'Z'
    except OSError: return False
def fechar(perfil):
    if p := principal(perfil):
        os.kill(p, signal.SIGTERM)
        ate(lambda: not vivo(p), 10)


class Falso(http.server.BaseHTTPRequestHandler):
    recusa = 1                                                  # o app fora do ar na primeira tentativa
    def do_POST(self):
        b = json.loads(self.rfile.read(int(self.headers['content-length'])))
        if Falso.recusa: Falso.recusa -= 1; self.send_response(503); self.end_headers(); return
        if b['episodio'] not in [x['episodio'] for _, x in avisos]: avisos.append((self.path, b))   # como o servidor de verdade: o mesmo episódio não entra duas vezes (una.test.mjs)
        self.send_response(200); self.end_headers(); self.wfile.write(b'{}')
    def log_message(self, *_): pass


srv = http.server.ThreadingHTTPServer(('127.0.0.1', 0), Falso)
threading.Thread(target=srv.serve_forever, daemon=True).start()
log = open(f'{D}/vigia.log', 'w')
def vigiar():
    return subprocess.Popen([sys.executable, '-I', VIGIA], stdout=log, stderr=log, env=dict(os.environ, VIGIA_FATIA=FATIA, VIGIA_SO_COM=MARCA, VIGIA_SIMULA=SIMULA,
        VIGIA_ESTADO=ESTADO, VIGIA_APP=f'http://127.0.0.1:{srv.server_port}', VIGIA_FATOR='0.05', VIGIA_HERMES=GATEWAY))


CONTA = '''import sys, time
x = bytearray(int(sys.argv[2]) << 20); n = len(x) >> 12
for i in range(int(sys.argv[3])):
    x[::4096] = bytes([i % 251]) * n        # usa a memória toda o tempo todo: parada, ela iria para o disco e não haveria o que pausar
    open(sys.argv[1], "a").write(f"{i}\\n"); time.sleep(.1)
'''
def parados():
    try: return json.load(open(ESTADO))['congelados']
    except (OSError, ValueError): return {}
def conta(nome): return len(open(f'{D}/{nome}').read().splitlines()) if os.path.exists(f'{D}/{nome}') else 0
def servicos(): return sh('systemctl', '--user', 'is-active', 'hermes-gateway', 'minha-vida-app', 'minha-vida-tunel').stdout.split()


def estouro():
    antes, cg = servicos(), f'{BASE}/{FATIA}'
    m = lambda: int(re.search(r'^oom_kill (\d+)', open(f'{cg}/memory.events').read(), re.M)[1])
    vizinho = escopo('vizinho', ['sleep', '60']); time.sleep(.5); m0 = m()
    r = escopo('estouro', [sys.executable, '-c', 'x=[]\nwhile 1: x.append(bytearray(b"1"*(20<<20)))']); r.wait(60)
    confere('passou do teto: o programa morre', r.returncode in (-9, 137), r.returncode)
    confere('foi a caixa que matou', m() > m0, (m0, m()))
    confere('Hermes, app e túnel seguem no ar', antes == servicos() == ['active'] * 3, servicos())
    confere('o vizinho pequeno da mesma caixa sobrevive', vizinho.poll() is None); vizinho.terminate()


def caixa():
    escopo('agente', chrome('agente', '--headless=new', '--remote-debugging-port=0'), 'prova_nav')
    p = ate(lambda: principal('agente'))
    confere('Chrome do agente, que foge do comando que o abriu, vai parar na caixa', bool(ate(lambda: f'/{FATIA}/caixa-navegador' in onde(p), 12)), onde(p)); fechar('agente')
    x = subprocess.Popen([os.path.expanduser('~/Android/xvfb/usr/bin/Xvfb'), ':97', '-screen', '0', '800x600x24'], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL); time.sleep(1)
    escopo('dono', chrome('dono'), fatia='app.slice', env=dict({k: v for k, v in LIMPO.items() if k != 'WAYLAND_DISPLAY'}, DISPLAY=':97'))
    p = ate(lambda: principal('dono')); ate(lambda: 'app-com.google.Chrome' in onde(p), 10); time.sleep(12)
    confere('Chrome sem marca de agente fica fora da caixa e aberto', '/app.slice/app-com.google.Chrome' in onde(p) and vivo(p), onde(p)); fechar('dono'); x.terminate()

    # um "Hermes" de mentira com um execute_code, um servidor MCP e o programa do modelo dentro do próprio serviço
    os.symlink(sys.executable, f'{D}/claude')
    for n, c in {'hermes_kernel_runner.py': 'import subprocess, time; subprocess.Popen(["sleep", "41"]); time.sleep(40)', 'context-mode.py': 'import time; time.sleep(40)',
                 'pai.py': f'import subprocess, sys, time\nfor a in ([sys.executable, "{D}/hermes_kernel_runner.py"], [sys.executable, "{D}/context-mode.py"], ["{D}/claude", "-c", "import time; time.sleep(40)"]): subprocess.Popen(a)\ntime.sleep(40)'}.items():
        with open(f'{D}/{n}', 'w') as f: f.write(c)
    servico(GATEWAY, sys.executable, f'{D}/pai.py')
    def quem(cg):
        a = [linha(q).decode().split('\0') for q in open(f'{cg}/cgroup.procs').read().split()]
        return sorted(os.path.basename(x[1] if 'python' in os.path.basename(x[0]) else x[0]) for x in a)
    def dentro(): return {re.sub(r'-\d+.*', '', n): quem(f'{BASE}/{FATIA}/{n}') for n in os.listdir(f'{BASE}/{FATIA}') if n.startswith(('caixa-codigo', 'caixa-servidor', 'caixa-solto'))}
    ate(lambda: len(dentro()) >= 2, 12); time.sleep(3)
    confere('execute_code (com o que ele abriu) e servidor MCP saem do Hermes para a caixa', dentro() == {'caixa-codigo': ['hermes_kernel_runner.py', 'sleep'], 'caixa-servidor': ['context-mode.py']}, dentro())
    fora = quem(f'{BASE}/app.slice/{GATEWAY}'); confere('o Hermes e o programa do modelo ficam onde estavam', fora == ['claude', 'pai.py'], fora)
    confere('e o serviço continua ativo', ativo(GATEWAY)); sh('systemctl', '--user', 'stop', GATEWAY)
    s = f'prova-avulso-{EU}.service'; servico(s, 'sleep', '30'); q = int(sh('systemctl', '--user', 'show', s, '-p', 'MainPID', '--value').stdout)
    confere('serviço avulso de systemd-run entra na caixa e segue ativo', bool(ate(lambda: f'/{FATIA}/' in onde(q))) and ativo(s), onde(q))
    sh('systemctl', '--user', 'stop', s); confere('e ainda obedece ao parar', bool(ate(lambda: not vivo(q), 5)))


def faxina():
    porta = 9797
    for n, pt in (('largado', 0), ('usado', porta)): escopo(n, ['bash', '-c', ' '.join(chrome(n, '--headless=new', f'--remote-debugging-port={pt}')) + ' & sleep 1'], 'prova_' + n)
    l, u = ate(lambda: principal('largado')), ate(lambda: principal('usado'))
    def ligar():
        s = socket.socket()
        return s if s.connect_ex(('127.0.0.1', porta)) == 0 else None
    cli = ate(ligar, 10)
    confere('navegador largado (quem abriu saiu, ninguém ligado) é fechado', bool(l and ate(lambda: not vivo(l), 45)))
    confere('navegador com alguém ligado continua', bool(cli) and vivo(u))
    cli.close(); confere('quando o último sai, ele também fecha', bool(ate(lambda: not vivo(u), 45)))


def pausa():
    global v
    a = escopo('pesado', [sys.executable, '-c', CONTA, f'{D}/a', '220', '350'], 'prova_a'); b = escopo('leve', [sys.executable, '-c', CONTA, f'{D}/b', '10', '350'], 'prova_b')
    ate(lambda: conta('a') > 5 and conta('b') > 5)
    livre(1200); time.sleep(4); n = conta('a'); time.sleep(1); confere('com 1200 MB livres ninguém para', conta('a') > n)
    livre(800); parou = ate(parados, 8); livre(1000); time.sleep(.5); n, m = conta('a'), conta('b'); time.sleep(2)
    confere('com 800 MB o agente mais pesado pausa', bool(parou) and conta('a') == n, (n, conta('a'))); confere('o leve continua', conta('b') > m)
    e = parados(); confere('o estado diz qual comando parou', len(e) == 1 and 'prova-pesado' in next(iter(e)), e)
    v.kill(); v.wait(); time.sleep(1); v = vigiar(); time.sleep(3); confere('o vigia caiu e voltou: a pausa continua conhecida', conta('a') == n and bool(parados()))
    ate(lambda: avisos, 25); time.sleep(3)
    confere('um aviso, mesmo com o app fora do ar na primeira tentativa', [(p, x['sessoes']) for p, x in avisos] == [('/api/agente/memoria', ['prova_a'])], avisos)
    livre(4500); confere('a memória volta: ele continua de onde parou', bool(ate(lambda: conta('a') > n, 12)))
    time.sleep(1); livre(800); ate(parados, 8); time.sleep(4); livre(4500); ate(lambda: not parados(), 12)
    confere('segunda pausa logo depois não avisa de novo', len(avisos) == 1, avisos)
    a.wait(60); b.wait(60)
    confere('os dois terminam bem e nada se perdeu', (a.returncode, b.returncode, open(f'{D}/a').read().split()) == (0, 0, [str(i) for i in range(350)]), (a.returncode, b.returncode, conta('a')))
    time.sleep(32); c = escopo('outro', [sys.executable, '-c', CONTA, f'{D}/c', '220', '400'], 'prova_c'); ate(lambda: conta('c') > 5)
    livre(800); ate(lambda: len(avisos) > 1, 12); confere('outro episódio, outro aviso', len(avisos) == 2, avisos)
    v.terminate(); v.wait(); sh(sys.executable, '-I', VIGIA, 'soltar', env=dict(os.environ, VIGIA_FATIA=FATIA, VIGIA_ESTADO=ESTADO))
    n = conta('c'); time.sleep(1); confere('desligar o vigia solta o que estava pausado', conta('c') > n and not parados()); v = vigiar()
    livre(200); c.wait(40); confere('último recurso, com tudo pausado e a memória acabando: encerra o maior', c.returncode in (-9, 137), c.returncode); livre(8000)


disp = int(re.search(r'MemAvailable:\s+(\d+)', open('/proc/meminfo').read())[1]) // 1024
if disp < 6000: sys.exit(f'só {disp} MB livres: nada foi testado')
sh('systemctl', '--user', 'set-property', '--runtime', FATIA, 'MemoryMax=1G', 'MemorySwapMax=0'); livre(8000)
so = set(filter(None, os.environ.get('MV_SO', '').split(',')))
v = vigiar()
try:
    for f in (estouro, caixa, faxina, pausa):
        if not so or f.__name__ in so: print('==', f.__name__, flush=True); f()
finally:
    v.terminate(); v.wait(); srv.shutdown()
    for p in ('agente', 'dono', 'largado', 'usado'): fechar(p)
    sh('systemctl', '--user', 'stop', FATIA)
    log.close(); print('--- vigia'); print(open(f'{D}/vigia.log').read())
print(f'{feitas - len(falhas)} ok, {len(falhas)} falhas' + (': ' + '; '.join(falhas) if falhas else ''))
sys.exit(bool(falhas) or not feitas)
