#!/usr/bin/env python3
"""Vigia da memória contra processos de verdade, numa fatia só da prova (provacaixa.slice, 1 GB).
Rode à mão: python3 -I tools/test/memoria_vigia_test.py     (MV_SO=estouro,caixa,faxina,pausa,vez,porta,emulador roda só essas partes)
O vigia da prova só mexe em processo com MV_PROVA no ambiente, a memória livre dele é simulada e o aviso vai para um servidor falso.
Nada dos agentes é tocado. Precisa de 6 GB livres (o estouro usa pouco mais de 1 GB)."""
import http.server, json, os, re, signal, socket, subprocess, sys, tempfile, threading, time

RAIZ = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
VIGIA = os.path.join(RAIZ, 'servidor/memoria/vigia.py')
UID, EU = os.getuid(), os.getpid()
BASE = f'/sys/fs/cgroup/user.slice/user-{UID}.slice/user@{UID}.service'
FATIA = 'provacaixa.slice'
GATEWAY = f'minha-vida-prova-gateway-{EU}.service'               # o vigia que está no ar não mexe no que começa assim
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
    estados = {}                                                # o que o app diz de cada agente
    def do_GET(self): self.send_response(200); self.end_headers(); self.wfile.write(json.dumps({'estados': Falso.estados}).encode())
    def do_POST(self):
        b = json.loads(self.rfile.read(int(self.headers['content-length'])))
        if Falso.recusa: Falso.recusa -= 1; self.send_response(503); self.end_headers(); return
        if b['episodio'] not in [x['episodio'] for _, x in avisos]: avisos.append((self.path, b))   # como o servidor de verdade: o mesmo episódio não entra duas vezes (una.test.mjs)
        self.send_response(200); self.end_headers(); self.wfile.write(b'{}')
    def log_message(self, *_): pass


srv = http.server.ThreadingHTTPServer(('127.0.0.1', 0), Falso)
threading.Thread(target=srv.serve_forever, daemon=True).start()
log = open(f'{D}/vigia.log', 'w')
def vigiar(passo='1'):
    return subprocess.Popen([sys.executable, '-I', VIGIA], stdout=log, stderr=log, env=dict(os.environ, VIGIA_FATIA=FATIA, VIGIA_SO_COM=MARCA, VIGIA_SIMULA=SIMULA,
        VIGIA_ESTADO=ESTADO, VIGIA_APP=f'http://127.0.0.1:{srv.server_port}', VIGIA_FATOR='0.05', VIGIA_HERMES=GATEWAY, VIGIA_PESADO='150', VIGIA_FILAS=f'{D}/filas', VIGIA_PASSO=passo, VIGIA_EMULADOR=r'/emulador-de-prova\0(?:.*\0)?-avd\0'))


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
    # O vigia de verdade está no ar e também recolhe o que foge: aqui o da prova olha dez vezes mais depressa, e quando o outro chega antes (o lugar é a caixa dele) a tentativa não vale e se repete
    global v; v.terminate(); v.wait(); v = vigiar('.1')
    def valeu(tentar, limpar):
        for _ in range(8):
            p = tentar(); bom = bool(ate(lambda: f'/{FATIA}/caixa-' in onde(p), 6)); lugar = onde(p)
            if bom or '/agentes.slice/caixa-' not in lugar: return bom, p, lugar
            limpar(); time.sleep(1)
        return False, p, 'o vigia do ar chegou antes nas 8 vezes'
    vez = iter(range(9))
    def abrir(): n = next(vez); escopo(f'agente{n}', chrome('agente', '--headless=new', '--remote-debugging-port=0'), 'prova_nav'); return ate(lambda: principal('agente'))
    bom, p, lugar = valeu(abrir, lambda: fechar('agente')); confere('Chrome do agente, que foge do comando que o abriu, vai parar na caixa', bom and '/caixa-navegador' in lugar, lugar); fechar('agente')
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
    s = f'prova-avulso-{EU}.service'
    def avulso(): servico(s, 'sleep', '60'); return int(sh('systemctl', '--user', 'show', s, '-p', 'MainPID', '--value').stdout)
    bom, q, lugar = valeu(avulso, lambda: sh('systemctl', '--user', 'stop', s)); confere('serviço avulso de systemd-run entra na caixa e segue ativo', bom and ativo(s), lugar)
    sh('systemctl', '--user', 'stop', s); confere('e ainda obedece ao parar', bool(ate(lambda: not vivo(q), 5)))
    v.terminate(); v.wait(); v = vigiar()


def faxina():
    porta = 9797                                                # sem o barramento da sessão (como no com-trava) o Chrome não foge da caixa, e o vigia que está no ar não o recolhe para a dele
    for n, pt in (('largado', 0), ('usado', porta)): escopo(n, ['bash', '-c', 'export DBUS_SESSION_BUS_ADDRESS=/dev/null; ' + ' '.join(chrome(n, '--headless=new', f'--remote-debugging-port={pt}')) + ' & sleep 1'], 'prova_' + n)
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


# ---------- a vez do programa pesado ----------
# Um "ffmpeg" de mentira que conta: gasta um pouco de processador a cada volta, como um programa que trabalha
TRABALHA = '''import sys, time
for i in range(int(sys.argv[2])):
    open(sys.argv[1], "a").write(f"{i}\\n"); f = time.time() + .03
    while time.time() < f: pass
    time.sleep(.07)
'''
# Um agente que começa leve e, no meio do mesmo comando, abre o programa pesado
VIRA = '''import subprocess, sys, time
for i in range(20): open(sys.argv[1] + "-antes", "a").write("x\\n"); time.sleep(.1)
sys.exit(subprocess.call([sys.argv[2], "-c", sys.argv[3], sys.argv[1], sys.argv[4]]))
'''
def ferramenta(nome):
    if not os.path.exists(f'{D}/{nome}'): os.symlink(sys.executable, f'{D}/{nome}')
    return f'{D}/{nome}'
def pesado(nome, voltas, sessao, prog='ffmpeg'): return escopo(nome, [ferramenta(prog), '-c', TRABALHA, f'{D}/{nome}', str(voltas)], sessao)
def daVez():
    try: return json.load(open(ESTADO)).get('vez') or {}
    except (OSError, ValueError): return {}
def dono(d, s=8): return ate(lambda: daVez().get('dono') == d, s)
def espera_vez(d, s=8): return ate(lambda: d in daVez().get('esperando', {}), s)
def anda(nome, s=8): n = conta(nome); return bool(ate(lambda: conta(nome) > n + 2, s))
def parou(nome): time.sleep(.3); n = conta(nome); time.sleep(1.5); return conta(nome) == n
def inteiro(nome, voltas): return open(f'{D}/{nome}').read().split() == [str(i) for i in range(voltas)]


def encerrar(nome): sh('systemctl', '--user', 'kill', '-s', 'KILL', f'prova-{nome}-{EU}.scope')
def gelado(p): return open(f'/sys/fs/cgroup{onde(p)}/cgroup.freeze').read().strip() == '1'


def vez():
    global v; ja = len(avisos)
    a = pesado('v1', 450, 'prova_v1'); confere('o primeiro programa pesado fica com a vez', dono('prova_v1') and anda('v1'), daVez())
    leve = escopo('vleve', [sys.executable, '-c', TRABALHA, f'{D}/vleve', '200'], 'prova_leve')
    b = escopo('v2', [sys.executable, '-c', VIRA, f'{D}/v2', ferramenta('ffmpeg'), TRABALHA, '40'], 'prova_v2')
    ate(lambda: conta('v2-antes') > 5); confere('o leve trabalha junto enquanto é leve', 'prova_v2' not in daVez().get('esperando', {}) and conta('v2-antes') < 20)
    confere('o leve abriu algo pesado no meio: espera a vez, pausado', espera_vez('prova_v2') and parou('v2'), daVez())
    confere('o estado diz ao Hermes qual comando parou, para ele passar para segundo plano', any('prova-v2-' in n for n in parados()), parados())
    confere('quem tem a vez e quem é leve continuam', anda('v1') and anda('vleve')); confere('e isso não vira aviso no celular', len(avisos) == ja, avisos)
    c = pesado('v3', 40, 'prova_v3'); espera_vez('prova_v3'); m = pesado('v1b', 25, 'prova_v1'); confere('outro programa pesado do mesmo agente não espera por ele mesmo', anda('v1b'), daVez())
    r = escopo('vrapido', [ferramenta('ffmpeg'), '-c', f'import time; time.sleep(.05); open({D!r} + "/vrapido", "w").write("0")'], 'prova_rapido'); confere('ffmpeg de um instante (tirar um quadro) não entra na fila', r.wait(5) == 0 and conta('vrapido') == 1)
    v.kill(); v.wait(); time.sleep(.5); v = vigiar(); time.sleep(3); confere('o vigia caiu e voltou: a mesma vez e a mesma fila', daVez().get('dono') == 'prova_v1' and list(daVez()['esperando']) == ['prova_v2', 'prova_v3'] and parou('v2'), daVez())
    a.wait(90); m.wait(30); confere('acabou: a vez é de quem chegou primeiro', dono('prova_v2') and anda('v2') and parou('v3'), daVez())
    b.wait(30); confere('depois, a do outro', dono('prova_v3') and anda('v3'), daVez()); c.wait(30); leve.wait(60)
    confere('nada se perdeu nem repetiu', all((inteiro('v1', 450), inteiro('v2', 40), inteiro('v3', 40), inteiro('vleve', 200), (a.returncode, b.returncode, c.returncode, leve.returncode) == (0,) * 4)))

    a = pesado('m1', 600, 'prova_m1'); dono('prova_m1'); b = pesado('m2', 30, 'prova_m2'); espera_vez('prova_m2'); encerrar('m1')
    confere('o programa de quem tinha a vez morre: o próximo anda sozinho', dono('prova_m2') and b.wait(20) == 0 and inteiro('m2', 30), daVez()); a.wait(10)

    a = pesado('f1', 3000, 'prova_f1'); dono('prova_f1'); b = pesado('f2', 60, 'prova_f2'); espera_vez('prova_f2'); Falso.estados = {'prova_f1': 'pronto', 'prova_f2': 'rodando'}
    confere('o agente acabou e largou o programa aberto: a vez passa adiante', dono('prova_f2', 12) and anda('f2') and parou('f1'), daVez())
    b.wait(20); confere('e o programa largado não é morto: volta quando ninguém espera', a.poll() is None and anda('f1', 12), daVez()); encerrar('f1'); a.wait(10); Falso.estados = {}

    a = escopo('o1', [ferramenta('ffmpeg'), '-c', 'import time; time.sleep(120)'], 'prova_o1'); dono('prova_o1'); b = pesado('o2', 30, 'prova_o2'); espera_vez('prova_o2')
    confere('programa pesado aberto sem trabalhar não segura a vez para sempre', dono('prova_o2', 25) and b.wait(20) == 0 and a.poll() is None, daVez()); encerrar('o1'); a.wait(10)

    a = escopo('g1', [sys.executable, '-c', CONTA, f'{D}/g1', '200', '480'], 'prova_g1'); confere('programa sem nome conhecido, mas gordo, também é pesado', dono('prova_g1', 12), daVez())
    b = escopo('g2', [sys.executable, '-c', CONTA, f'{D}/g2', '200', '60'], 'prova_g2'); confere('e o segundo gordo espera', espera_vez('prova_g2', 12) and parou('g2'), daVez())
    livre(800); confere('faltou memória: para também quem tem a vez', bool(ate(lambda: any('prova-g1-' in n for n in parados()), 10)) and parou('g1'), parados()); livre(8000)
    confere('a memória voltou: ele continua, e quem espera a vez não é solto junto', anda('g1', 15) and parou('g2') and daVez().get('dono') == 'prova_g1', daVez())
    v.kill(); v.wait(); v = vigiar(); n = conta('g2'); time.sleep(4); confere('o vigia caiu e voltou: o gordo que esperava não é solto nem por um instante', conta('g2') == n and daVez().get('dono') == 'prova_g1', (n, conta('g2'), daVez()))
    v.terminate(); v.wait(); sh(sys.executable, '-I', VIGIA, 'soltar', env=dict(os.environ, VIGIA_FATIA=FATIA, VIGIA_ESTADO=ESTADO)); confere('desligar o vigia solta quem esperava a vez', anda('g2')); v = vigiar()
    a.wait(90); b.wait(60); confere('os dois terminam bem', (a.returncode, b.returncode) == (0, 0) and inteiro('g1', 480) and inteiro('g2', 60)); confere('sem ninguém pesado, não há vez nem fila', bool(ate(lambda: not daVez(), 15)), daVez())


def porta():
    """com-trava: o navegador só abre quando chega a vez, em vez de abrir e ser pausado (o prazo de 10 min dele e o do script correriam à toa)."""
    global v
    trava = [os.path.join(RAIZ, 'servidor/memoria/com-trava')]; env = dict(LIMPO, TRAVA_FATIA=FATIA, MINHA_VIDA_MEMORIA=ESTADO)
    a = pesado('p1', 150, 'prova_p1'); dono('prova_p1'); b = escopo('p2', trava + chrome('daporta', '--headless=new', '--remote-debugging-port=0'), 'prova_p2', env=dict(env, TRAVA_NOME=f'prova-nav2-{EU}'))
    confere('com a vez ocupada o navegador nem abre', espera_vez('prova_p2') and not principal('daporta'), daVez()); time.sleep(2); confere('e segue sem abrir', a.poll() is None and not principal('daporta'))
    a.wait(40); p = ate(lambda: principal('daporta'), 20); confere('chegou a vez: abre sozinho, na caixa, e fica com ela', bool(p) and bool(ate(lambda: f'/{FATIA}/' in onde(p))) and dono('prova_p2'), (onde(p), daVez())); fechar('daporta'); b.wait(20)
    v.terminate(); v.wait(); sh(sys.executable, '-I', VIGIA, 'soltar', env=dict(os.environ, VIGIA_FATIA=FATIA, VIGIA_ESTADO=ESTADO))
    b = escopo('p3', trava + chrome('semvigia', '--headless=new', '--remote-debugging-port=0'), 'prova_p3', env=dict(env, TRAVA_NOME=f'prova-nav3-{EU}')); confere('sem vigia, o com-trava não prende ninguém', bool(ate(lambda: principal('semvigia'), 30))); fechar('semvigia'); b.wait(20); v = vigiar()


def emulador():
    """O emulador é um só e passa de mão em mão pela bancada: a vez é de quem está com a senha da frente, não de quem o ligou. Aqui, um de mentira, com outro nome para não confundir as bancadas de verdade."""
    os.makedirs(f'{D}/filas/senhas', exist_ok=True); open(f'{D}/filas/emulador', 'w').close(); ferramenta('emulador-de-prova'); ferramenta('adb')
    with open(f'{D}/bancada.sh', 'w') as f: f.write('senha="$1/filas/senhas/$(date +%s%N)-$$"; : >"$senha"; trap \'rm -f "$senha"\' EXIT\n' 'if ! pgrep -f "^$1/emulador-de-prova " >/dev/null; then setsid "$1/emulador-de-prova" -c "import time; time.sleep(300)" -avd prova & sleep 1; fi\n' 'for i in $(seq 0 $(($3 - 1))); do echo $i >>"$1/$2"; sleep .1; done\n')
    def bancada(nome, voltas, sessao): return escopo(nome, ['bash', f'{D}/bancada.sh', D, nome, str(voltas)], sessao)
    def emu(): return next((int(x) for x in sh('pgrep', '-f', f'^{D}/emulador-de-prova ').stdout.split()), 0)
    a = bancada('e1', 150, 'prova_e1'); confere('quem usa o emulador tem a vez', dono('prova_e1'), daVez()); q = ate(emu); confere('o emulador ganha um lugar só dele, fora do comando que o ligou', bool(q and ate(lambda: '/caixa-emulador-' in onde(q))), onde(q))
    b = pesado('e2', 60, 'prova_e2'); confere('outro pesado espera', espera_vez('prova_e2') and parou('e2') and anda('e1'), daVez()); a.wait(40)
    confere('ninguém mais usa: a vez passa e o emulador esquecido é desligado para dar lugar', dono('prova_e2') and bool(ate(lambda: not vivo(q), 15)) and anda('e2'), (daVez(), vivo(q))); b.wait(30)
    ate(lambda: not daVez(), 10); a = bancada('e3', 80, 'prova_e3'); dono('prova_e3'); q = ate(emu); a.wait(30); time.sleep(4); confere('entre um uso e outro, sem ninguém pedindo a vez, o emulador fica ligado', vivo(q) and not daVez(), daVez())
    c = bancada('e4', 200, 'prova_e4'); confere('outro agente usa o mesmo emulador: a vez é dele', dono('prova_e4') and emu() == q, daVez()); d = pesado('e5', 20, 'prova_e3'); confere('quem ligou o emulador quer outra coisa: espera, e o emulador segue para quem usa', espera_vez('prova_e3') and parou('e5') and anda('e4') and vivo(q) and not gelado(q), daVez())
    c.wait(40); d.wait(30); ate(lambda: not daVez(), 10)
    a = pesado('x1', 120, 'prova_x1'); dono('prova_x1'); b = bancada('e6', 20, 'prova_e6'); espera_vez('prova_e6'); q = ate(emu); confere('quem usa o emulador espera a vez: o emulador para junto', bool(q and ate(lambda: gelado(q), 6)) and parou('e6') and anda('x1'), daVez())
    a.wait(30); b.wait(30); confere('chegou a vez: os dois continuam', b.returncode == 0 and not gelado(q)); confere('todos terminam', all((inteiro('e1', 150), inteiro('e2', 60), inteiro('e4', 200), inteiro('e5', 20), inteiro('x1', 120), inteiro('e6', 20)))); (q := emu()) and os.kill(q, signal.SIGKILL)

    ate(lambda: not daVez(), 10); a = pesado('x2', 120, 'prova_x2'); dono('prova_x2')
    b = escopo('ponte', ['bash', '-c', f'"$0/adb" -c "import time; time.sleep(60)" fork-server server & exec "$0/ffmpeg" -c "$1" "$0/ponte" 20', D, TRABALHA], 'prova_ponte'); espera_vez('prova_ponte')
    p = ate(lambda: next((int(x) for x in sh('pgrep', '-f', f'^{D}/adb ').stdout.split()), 0)); confere('a ponte com o emulador (adb), nascida dentro de um comando que espera, não para com ele', bool(p and ate(lambda: '/caixa-adb-' in onde(p))) and not gelado(p) and parou('ponte'), onde(p))
    a.wait(30); b.wait(30); p and vivo(p) and os.kill(p, signal.SIGKILL)


disp = int(re.search(r'MemAvailable:\s+(\d+)', open('/proc/meminfo').read())[1]) // 1024
if disp < 6000: sys.exit(f'só {disp} MB livres: nada foi testado')
sh('systemctl', '--user', 'set-property', '--runtime', FATIA, 'MemoryMax=1G', 'MemorySwapMax=0'); livre(8000)
so = set(filter(None, os.environ.get('MV_SO', '').split(',')))
v = vigiar()
try:
    for f in (estouro, caixa, faxina, pausa, vez, porta, emulador):
        if not so or f.__name__ in so: print('==', f.__name__, flush=True); f()
finally:
    v.terminate(); v.wait(); srv.shutdown()
    for p in ('agente', 'dono', 'largado', 'usado', 'daporta', 'semvigia'): fechar(p)
    sh('systemctl', '--user', 'stop', FATIA)
    log.close(); print('--- vigia'); print(open(f'{D}/vigia.log').read())
print(f'{feitas - len(falhas)} ok, {len(falhas)} falhas' + (': ' + '; '.join(falhas) if falhas else ''))
sys.exit(bool(falhas) or not feitas)
