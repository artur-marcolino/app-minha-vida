#!/usr/bin/env python3
"""Vigia da memória contra processos de verdade, numa fatia só da prova (provacaixa.slice, 1 GB).
Rode à mão: python3 -I tools/test/memoria_vigia_test.py     (MV_SO=estouro,caixa,faxina,pausa,vez,porta,emulador,dois,freio,esquecido,emuso,abas roda só essas partes;
as três últimas levam uns 4 min cada. MV_VIGIA=<arquivo> prova outro vigia, para ver a prova falhar no antigo)
O vigia da prova só mexe em processo com MV_PROVA no ambiente, a memória livre dele é simulada e o aviso vai para um servidor falso.
Nada dos agentes é tocado. Precisa de 4 GB livres (a caixa da prova é de 1 GB)."""
import glob, hashlib, http.server, importlib.util, json, os, re, shutil, signal, socket, subprocess, sys, tempfile, threading, time

RAIZ = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
VIGIA = os.environ.get('MV_VIGIA') or os.path.join(RAIZ, 'servidor/memoria/vigia.py')
UID, EU = os.getuid(), os.getpid()
BASE = f'/sys/fs/cgroup/user.slice/user-{UID}.slice/user@{UID}.service'
FATIA = 'provacaixa.slice'
GATEWAY = f'minha-vida-prova-gateway-{EU}.service'               # o vigia que está no ar não mexe no que começa assim
D = tempfile.mkdtemp(prefix='prova-memoria-', dir=os.environ.get('TMPDIR'))
MARCA = f'MV_PROVA={os.path.basename(D)}'
SIMULA, ESTADO = f'{D}/livre', f'{D}/estado.json'
UM, RECADO = f'{D}/um-por-vez', f'{D}/recado'                  # com o arquivo UM, um pesado por vez: é como rodam as partes antigas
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
def chrome(perfil, *extra, url='about:blank'):
    return ['google-chrome', f'--user-data-dir={D}/{perfil}', '--no-first-run', '--no-default-browser-check', '--password-store=basic', *extra, url]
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
        VIGIA_ESTADO=ESTADO, VIGIA_APP=f'http://127.0.0.1:{srv.server_port}', VIGIA_FATOR='0.05', VIGIA_UM=UM, VIGIA_AVISO=f'{D}/avisar', VIGIA_HERMES=GATEWAY, VIGIA_PESADO='150', VIGIA_FILAS=f'{D}/filas', VIGIA_PASSO=passo, VIGIA_COMANDOS=f'{D}/hbh-prova', VIGIA_COPIA=f'{D}/browser-profile/chrome', VIGIA_EMULADOR=r'/emulador-de-prova\0(?:.*\0)?-avd\0'))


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
    confere('navegador largado (quem abriu saiu, ninguém ligado) é fechado', bool(l and ate(lambda: not vivo(l), 90)))   # folga: ele passa um tempo congelado, esperando a vez do outro, e esse tempo não conta
    confere('navegador com alguém ligado continua', bool(cli) and vivo(u))
    cli.close(); confere('quando o último sai, ele também fecha', bool(ate(lambda: not vivo(u), 45)))


def pausa():
    global v
    a = escopo('pesado', [sys.executable, '-c', CONTA, f'{D}/a', '220', '350'], 'prova_a'); b = escopo('leve', [sys.executable, '-c', CONTA, f'{D}/b', '10', '350'], 'prova_b')
    ate(lambda: conta('a') > 5 and conta('b') > 5)
    livre(1200); time.sleep(4); n = conta('a'); confere('com 1200 MB livres ninguém para', bool(ate(lambda: conta('a') > n, 6)) and not parados())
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
    n = conta('c'); confere('desligar o vigia solta o que estava pausado', bool(ate(lambda: conta('c') > n, 10)) and not parados())   # parte dele volta do disco: 1 s não bastava com o notebook ocupado; v = vigiar()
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


# ---------- dois pesados quando a memória comporta ----------
# Os picos por tipo são os de verdade (PICO, no vigia): video 1000 MB, compilação 5000, programa desconhecido 5500. A memória livre é simulada, e a folga exigida depois dos dois é 2560
def segundo(d, s=8): return ate(lambda: daVez().get('segundo') == d, s)
def sem_segundo(s=8): return bool(ate(lambda: daVez() and not daVez().get('segundo'), s))
def gradle(nome, voltas, sessao):
    """Uma compilação de mentira: o pedido (com gradle-wrapper.jar no comando), que espera, e o compilador, que trabalha."""
    return escopo(nome, ['bash', '-c', f'"$0" -c "$1" "$2" {voltas} launcher.daemon.bootstrap.GradleDaemon & exec "$0" -c "import subprocess, sys, time; time.sleep({voltas} * .11 + 1)" gradle-wrapper.jar', ferramenta('java-de-prova'), TRABALHA, f'{D}/{nome}'], sessao)
def dois_vigia(um=False):
    global v; v.terminate(); v.wait(); (open(UM, 'w').close() if um else os.path.exists(UM) and os.unlink(UM)); livre(8000); v = vigiar()


def dois():
    global v; dois_vigia(); ja = len(avisos)
    a = pesado('w1', 330, 'prova_w1'); dono('prova_w1'); b = pesado('w2', 120, 'prova_w2')
    confere('sobra memória: dois pesados andam juntos', segundo('prova_w2') and anda('w1') and anda('w2'), daVez())
    c = pesado('w3', 40, 'prova_w3'); confere('o terceiro espera', espera_vez('prova_w3') and parou('w3') and anda('w1') and anda('w2'), daVez())
    v.kill(); v.wait(); time.sleep(.5); v = vigiar(); time.sleep(3); confere('o vigia caiu e voltou: os mesmos dois e a mesma fila', (daVez().get('dono'), daVez().get('segundo'), list(daVez().get('esperando', {}))) == ('prova_w1', 'prova_w2', ['prova_w3']) and parou('w3'), daVez())
    b.wait(30); confere('acabou o segundo: o terceiro entra no lugar dele, sem esperar o primeiro', segundo('prova_w3') and anda('w3') and a.poll() is None, daVez()); c.wait(20)
    livre(4400); time.sleep(.5); d = pesado('w4', 20, 'prova_w4'); confere('não cabe com folga (4400 livres, dois vídeos de 1000): espera como antes', espera_vez('prova_w4') and not daVez().get('segundo') and parou('w4'), daVez())
    livre(8000); confere('a memória voltou: entra', segundo('prova_w4')); d.wait(20); a.wait(40)
    confere('nada se perdeu nem repetiu', all((inteiro('w1', 330), inteiro('w2', 120), inteiro('w3', 40), inteiro('w4', 20), (a.returncode, b.returncode, c.returncode, d.returncode) == (0,) * 4))); ate(lambda: not daVez(), 10)

    # sem folga, o segundo a chegar para onde está, e depois retoma do mesmo ponto
    a = pesado('y1', 250, 'prova_y1'); dono('prova_y1'); b = pesado('y2', 90, 'prova_y2'); segundo('prova_y2'); anda('y2'); livre(1700)
    confere('acabou a folga: o segundo para, o primeiro segue', sem_segundo() and parou('y2') and anda('y1') and 'prova_y2' in daVez()['esperando'], daVez()); confere('e não vira aviso de pausa no celular', len(avisos) == ja, avisos)
    livre(8000); confere('a folga voltou: ele continua', segundo('prova_y2', 15) and anda('y2'), daVez()); a.wait(40); b.wait(30); confere('os dois terminam inteiros', inteiro('y1', 250) and inteiro('y2', 90)); ate(lambda: not daVez(), 10)

    # ordem de chegada: o leve passa na frente do que não cabe, mas quando o primeiro acaba a vez é de quem chegou antes
    a = pesado('z1', 130, 'prova_z1'); dono('prova_z1'); livre(8000); g = escopo('z2', [sys.executable, '-c', CONTA, f'{D}/z2', '200', '90'], 'prova_z2'); espera_vez('prova_z2', 12); livre(6500)
    confere('programa sem medida conta pelo pior: com 6500 MB não entra', not segundo('prova_z2', 3) and parou('z2'), daVez()); c = pesado('z3', 260, 'prova_z3'); confere('um leve que chegou depois aproveita o lugar', segundo('prova_z3') and anda('z3') and parou('z2'), daVez())
    a.wait(40); confere('acabou o primeiro: a vez é do que chegou antes, e o leve que não cabe com ele volta a esperar', dono('prova_z2') and anda('z2') and parou('z3') and 'prova_z3' in daVez()['esperando'], daVez())
    g.wait(60); c.wait(60); confere('todos terminam', inteiro('z1', 130) and inteiro('z2', 90) and inteiro('z3', 260)); livre(8000); ate(lambda: not daVez(), 10)

    # combinações: compilação com vídeo cabe em 9000; duas compilações nunca; emulador sempre sozinho
    livre(9500); a = gradle('k1', 260, 'prova_k1'); confere('quem compila tem a vez', dono('prova_k1') and anda('k1'), daVez()); b = pesado('k2', 60, 'prova_k2'); confere('compilação e vídeo juntos', segundo('prova_k2') and anda('k2') and anda('k1'), daVez())
    livre(14000); c = gradle('k3', 30, 'prova_k3'); b.wait(20); confere('duas compilações nunca, por mais memória que haja', espera_vez('prova_k3') and not segundo('prova_k3', 3) and anda('k1'), daVez()); a.wait(60); confere('a segunda roda depois', dono('prova_k3')); c.wait(30); ate(lambda: not daVez(), 10)
    os.makedirs(f'{D}/filas/senhas', exist_ok=True); open(f'{D}/filas/emulador', 'w').close(); x = pesado('q1', 120, 'prova_q1'); dono('prova_q1')
    b = escopo('q2', ['bash', '-c', f'exec "{ferramenta("qemu-system-x86_64")}" -c "$0" "$1" 60 -avd outra', TRABALHA, f'{D}/q2'], 'prova_q2'); confere('emulador não entra como segundo', espera_vez('prova_q2', 12) and not segundo('prova_q2', 3) and parou('q2'), daVez())
    x.wait(30); dono('prova_q2'); c = pesado('q3', 20, 'prova_q3'); confere('nem aceita companhia: o que fica dele aqui mede décimos de segundo', espera_vez('prova_q3') and not segundo('prova_q3', 3) and anda('q2'), daVez()); b.wait(30); c.wait(30); ate(lambda: not daVez(), 10)

    Falso.estados = {'prova_n1': 'rodando', 'prova_n2': 'pronto'}; a = pesado('n1', 90, 'prova_n1'); dono('prova_n1'); b = pesado('n2', 20, 'prova_n2'); espera_vez('prova_n2', 3); time.sleep(2)
    confere('o que um agente encerrado largou não ganha o segundo lugar', parou('n2') and daVez().get('segundo') is None, daVez()); a.wait(20); b.wait(30); Falso.estados = {}; ate(lambda: not daVez(), 10)
    dois_vigia(um=True)


def freio():
    """Memória que falta repetida, ou programa encerrado, com dois juntos: volta sozinho a um por vez, avisa uma vez e fica assim até alguém tirar o arquivo."""
    with open(f'{D}/avisar', 'w') as f: f.write(f'#!/bin/bash\n[ -e "{D}/recusou" ] || {{ touch "{D}/recusou"; exit 1; }}\necho "$1" >>"{RECADO}"\n')
    os.chmod(f'{D}/avisar', 0o755); dois_vigia()
    a = pesado('j1', 3000, 'prova_j1'); dono('prova_j1'); b = pesado('j2', 3000, 'prova_j2'); segundo('prova_j2'); livre(1700); sem_segundo(); livre(8000)
    confere('faltou uma vez: volta a dois', segundo('prova_j2', 15) and not os.path.exists(UM), daVez()); livre(1700); confere('faltou de novo na mesma hora: um por vez', bool(ate(lambda: os.path.exists(UM), 8)) and sem_segundo())
    livre(8000); confere('com a memória de volta, continua um por vez', not segundo('prova_j2', 5) and parou('j2') and anda('j1'), daVez())
    confere('avisa o dono uma vez, mesmo com o app fora do ar na primeira tentativa', bool(ate(lambda: conta('recado'), 20)) and not time.sleep(3) and conta('recado') == 1, conta('recado'))
    os.unlink(UM); confere('tirado o arquivo, voltam os dois, sem reiniciar nada', segundo('prova_j2', 10) and anda('j2'), daVez()); open(UM, 'w').close(); confere('posto à mão, um por vez na hora', sem_segundo() and parou('j2'), daVez()); time.sleep(2); confere('e sem aviso, porque foi alguém que pediu', conta('recado') == 1)
    os.unlink(UM); segundo('prova_j2', 10); x = escopo('estouro2', [sys.executable, '-c', 'x=[]\nwhile 1: x.append(bytearray(b"1"*(20<<20)))'], 'prova_leve2'); x.wait(60)
    confere('a caixa encerrou um programa com dois juntos: um por vez', bool(ate(lambda: os.path.exists(UM), 8)), x.returncode); encerrar('j1'); encerrar('j2'); a.wait(10); b.wait(10); dois_vigia(um=True)


# ---------- navegador esquecido, medido por comando de agente ----------
# Prazos encurtados 20 vezes: 3 min sem comando = 9 s (a vez passa), 10 min = 30 s (fecha). O navegador nasce como o do Hermes: lugar só dele na caixa, pai vivo e porta de controle.
# Os comandos saem do Hermes instalado (o ajudante browser_harness e o carimbo browser_harness_lease): se uma atualização dele mudar isso, é aqui que aparece.
PAGINA = '<title>anima</title><canvas></canvas><script>setInterval(() => { const f = performance.now() + 12; while (performance.now() < f); document.title = f }, 40)</script>'   # como a busca de imagens de 29/12: gasta processador para sempre, sem ninguém mandar
GORDA = PAGINA + '<script>const peso = new Uint8Array(120 << 20).fill(7)</script>'   # a pausa por memória só olha agente acima de 150 MB, e o navegador vazio fica bem nesse limite
COMANDO = '''import os, pathlib, subprocess, sys
sys.path.insert(0, os.path.expanduser('~/.hermes/hermes-agent'))
from tools import browser_harness_lease as marca
l = marca.acquire(pathlib.Path(os.environ['BH_RUNTIME_DIR']) / f"bu-{os.environ['BU_NAME']}.pid")
try: r = subprocess.run([sys.executable, '-m', 'browser_harness.run', *sys.argv[1:]], input=sys.stdin.read(), text=True, capture_output=True)
finally: marca.release(l)
print(r.stdout[-300:], r.stderr[-300:]); sys.exit(r.returncode)
'''
# Um script de agente ligado ao navegador, calado: esperando uma gravação acabar
LIGADO = '''import base64, os, socket, sys, time
porta, caminho = open(sys.argv[1] + '/DevToolsActivePort').read().split()
s = socket.create_connection(('127.0.0.1', int(porta))); s.sendall(f'GET {caminho} HTTP/1.1\\r\\nHost: 127.0.0.1:{porta}\\r\\nUpgrade: websocket\\r\\nConnection: Upgrade\\r\\nSec-WebSocket-Key: {base64.b64encode(os.urandom(16)).decode()}\\r\\nSec-WebSocket-Version: 13\\r\\n\\r\\n'.encode())
assert b' 101 ' in s.recv(4096); print('ligado', flush=True); time.sleep(600)
'''
# Como o Playwright: fala com o navegador por um cano, sem porta
CANO = '''import os, subprocess, sys, time
a, b = os.pipe(); c, d = os.pipe()
for x, y in ((a, 13), (d, 14)): os.dup2(x, y)
def fios(): os.dup2(13, 3); os.dup2(14, 4)
subprocess.Popen(sys.argv[1:], preexec_fn=fios, close_fds=False); time.sleep(600)
'''
def abrir(nome, sessao, perfil, *extra, url=None, antes=()):
    return escopo(nome, ['env', 'DBUS_SESSION_BUS_ADDRESS=/dev/null', *antes, *chrome(perfil, '--headless=new', *(extra or ['--remote-debugging-port=0']), url=url or f'file://{D}/anima.html')], sessao) and ate(lambda: principal(perfil))
def do_hermes(nome, sessao, **k):
    v.send_signal(signal.SIGSTOP)                               # com a vez ocupada, ele seria congelado antes de abrir a porta de controle
    try: p = abrir(nome, sessao, f'browser-profile/{nome}', **k); ate(lambda: os.path.exists(f'{D}/browser-profile/{nome}/DevToolsActivePort')); return p
    finally: v.send_signal(signal.SIGCONT)
def mandar(nome, codigo='print(page_info())', *a, ate_o_fim=True):
    """Um browser_exec na sessão `nome`, com o Hermes de verdade."""
    os.makedirs(f'{D}/hbh-prova', exist_ok=True); porta, caminho = open(f'{D}/browser-profile/{nome}/DevToolsActivePort').read().split()
    x = subprocess.Popen([sorted(glob.glob(os.path.expanduser('~/.hermes/installs/*/environments/*/venv/bin/python3')), key=os.path.getmtime)[-1], '-c', COMANDO, *a], stdin=subprocess.PIPE, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True, start_new_session=True,
                         env=dict(LIMPO, BU_NAME=nome, BU_CDP_WS=f'ws://127.0.0.1:{porta}{caminho}', BH_RUNTIME_DIR=f'{D}/hbh-prova', BH_RUNTIME_DIR_SHARED='1', BH_TMP_DIR=f'{D}/hbh-tmp', BH_TMP_DIR_SHARED='1', BH_AGENT_WORKSPACE=D, BH_NAMED_LOCAL_DAEMON='1', BH_OWNER='default', BH_UPDATE_CHECK='0', ANONYMIZED_TELEMETRY='false'))
    x.stdin.write(codigo); x.stdin.close(); ajudantes.add(nome)
    if ate_o_fim: x.wait(60)
    return x
ajudantes = set()
def gasto(p): return int(re.search(r'usage_usec (\d+)', open(f'/sys/fs/cgroup{onde(p)}/cpu.stat').read())[1]) / 1e6
def segue(f, s):
    """Vale o tempo todo, por s segundos?"""
    fim = time.time() + s
    while time.time() < fim:
        if not f(): return False
        time.sleep(.5)
    return True
def limpar(*nomes):
    for n in nomes: encerrar(n)
    ate(lambda: not daVez(), 15)


def esquecido():
    for n, c in (('anima', PAGINA), ('gorda', GORDA)):
        with open(f'{D}/{n}.html', 'w') as f: f.write(c)
    tela = subprocess.Popen([os.path.expanduser('~/Android/xvfb/usr/bin/Xvfb'), ':96', '-screen', '0', '800x600x24'], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL); time.sleep(1)
    escopo('dele', chrome('dele', url=f'file://{D}/anima.html'), fatia='app.slice', env=dict({k: v for k, v in LIMPO.items() if k != 'WAYLAND_DISPLAY'}, DISPLAY=':96')); dele = ate(lambda: principal('dele'))

    # 29/12, 07:18: uma busca de imagens, e ninguém mais mandou nada. O outro agente também usa navegador: o comando dele fica pendurado na fila, e isso não pode contar como uso do esquecido
    a = do_hermes('h1', 'prova_h1'); hermes = socket.create_connection(('127.0.0.1', int(open(f'{D}/browser-profile/h1/DevToolsActivePort').readline())))   # quem o abriu segue ligado a ele até o fim, como o Hermes
    r = mandar('h1'); t0 = time.time(); confere('o comando do Hermes chega ao navegador', r.returncode == 0, r.stdout.read()); confere('quem usa o navegador fica com a vez', dono('prova_h1'), daVez())
    b = do_hermes('h2', 'prova_h2'); confere('o navegador do outro agente espera', espera_vez('prova_h2') and bool(ate(lambda: gelado(b), 5)), daVez()); r = mandar('h2', ate_o_fim=False)
    g = gasto(a); time.sleep(3); g = (gasto(a) - g) / 3; confere('a página esquecida gasta processador, como a do caso real (21% de um núcleo)', g > .1, g)
    time.sleep(max(0, 7 - (time.time() - t0))); mandar('h1', '', '--reload')          # o que o Hermes faz 2 min depois: encerra a sessão e deixa o navegador aberto
    confere('CASO REAL: navegador esquecido com página que se mexe solta a vez', dono('prova_h2', 25), daVez()); ate(lambda: r.poll() is not None, 20); r = mandar('h2'); confere('e o outro agente consegue mandar no navegador dele', r.returncode == 0, r.stdout.read())   # o que ficou pendurado pode ter desistido: o Hermes só espera 10 s por um navegador congelado
    confere('soltou a vez sem ser fechado antes da hora', vivo(a) and time.time() - t0 < 30, time.time() - t0)
    confere('CASO REAL: sem comando novo ele fecha sozinho', bool(ate(lambda: not vivo(a), 45 - (time.time() - t0)))); hermes.close(); limpar('h1', 'h2')

    # na dúvida (navegador de script, com porta, ninguém ligado, quem abriu ainda vivo): passa a vez, mas não fecha
    a = abrir('d1', 'prova_d1', 'duvida'); dono('prova_d1'); t0 = time.time(); b = pesado('d2', 600, 'prova_d2'); espera_vez('prova_d2')
    confere('navegador de script que ninguém comanda passa a vez', dono('prova_d2', 25), daVez()); time.sleep(max(0, 45 - (time.time() - t0))); confere('mas não é fechado: pode ser trabalho', vivo(a)); limpar('d1', 'd2')

    # agente congelado não pode mandar comando: o tempo parado não conta. Primeiro pela fila, depois por falta de memória
    q = pesado('q1', 420, 'prova_q1'); dono('prova_q1'); a = do_hermes('c1', 'prova_c1', url=f'file://{D}/gorda.html'); r = mandar('c1', ate_o_fim=False); confere('na fila, o navegador congela', espera_vez('prova_c1') and bool(ate(lambda: gelado(a), 5)), daVez())
    q.wait(60); confere('ficou mais de 10 min (encurtados) na fila e não foi dado como esquecido', dono('prova_c1') and vivo(a) and ate(lambda: r.poll() is not None, 20) and mandar('c1').returncode == 0, (daVez(), vivo(a), r.poll()))
    livre(800); confere('falta de memória congela o agente', bool(ate(lambda: gelado(a), 10)), parados()); time.sleep(42); livre(8000); confere('volta depois de 14 min (encurtados) parado, sem ser fechado', bool(ate(lambda: not gelado(a), 15)) and segue(lambda: vivo(a), 6))
    confere('e obedece ao próximo comando', mandar('c1').returncode == 0); limpar('c1')

    confere('o Chrome do dono, aberto e com página que se mexe o tempo todo, nunca foi tocado', vivo(dele) and '/app.slice/' in onde(dele) and f' {dele} ' not in open(f'{D}/vigia.log').read(), onde(dele)); fechar('dele'); tela.terminate()


def emuso():
    with open(f'{D}/anima.html', 'w') as f: f.write(PAGINA)
    with open(f'{D}/quieta.html', 'w') as f: f.write('<title>quieta</title>')
    a = do_hermes('u1', 'prova_u1', url=f'file://{D}/quieta.html'); mandar('u1'); dono('prova_u1'); b = pesado('u2', 60, 'prova_u2'); espera_vez('prova_u2'); parou('u2'); n = conta('u2'); fica = lambda: vivo(a) and daVez().get('dono') == 'prova_u1' and conta('u2') == n; bom = True
    for _ in range(6): bom = bom and mandar('u1').returncode == 0 and segue(fica, 6)
    confere('navegador em uso, um comando de vez em quando numa página quieta: continua aberto e com a vez', bom, (vivo(a), daVez()))
    x = mandar('u1', 'import time; time.sleep(45); print("fim do comando longo")', ate_o_fim=False); confere('um comando só, mais longo que o prazo de fechar: continua', segue(fica, 44) and x.wait(20) == 0 and 'fim do comando longo' in x.stdout.read(), (vivo(a), daVez(), x.poll()))
    confere('acabaram os comandos: a vez passa', dono('prova_u2', 20) and b.wait(20) == 0, daVez()); limpar('u1')

    a = abrir('s1', 'prova_s1', 'script'); ate(lambda: os.path.exists(f'{D}/script/DevToolsActivePort')); s = escopo('s1b', [sys.executable, '-c', LIGADO, f'{D}/script'], 'prova_s1'); dono('prova_s1'); b = pesado('s2', 60, 'prova_s2'); espera_vez('prova_s2'); parou('s2'); n = conta('s2')
    confere('script próprio ligado ao navegador, calado por mais de 10 min (encurtados): não perde a vez nem é fechado', segue(lambda: vivo(a) and s.poll() is None and daVez().get('dono') == 'prova_s1' and conta('s2') == n, 45), (vivo(a), s.poll(), daVez())); limpar('s1b', 's1'); b.wait(20)
    abrir('s3', 'prova_s3', 'cano', '--remote-debugging-pipe', antes=(sys.executable, '-c', CANO)); a = principal('cano'); dono('prova_s3'); b = pesado('s4', 60, 'prova_s4'); espera_vez('prova_s4'); parou('s4'); n = conta('s4')
    confere('script que fala com o navegador por um cano (Playwright), sem porta: o mesmo', bool(a) and segue(lambda: vivo(a) and daVez().get('dono') == 'prova_s3' and conta('s4') == n, 45), (vivo(a), daVez())); limpar('s3'); b.wait(20)
    a = do_hermes('m1', 'prova_m9'); mandar('m1'); s = escopo('m1b', [sys.executable, '-c', LIGADO, f'{D}/browser-profile/m1'], 'prova_m9'); mandar('m1', '', '--reload')
    confere('script próprio ligado ao navegador do Hermes também conta como uso', segue(lambda: vivo(a) and s.poll() is None, 45), (vivo(a), s.poll())); encerrar('m1b'); confere('o script saiu: ele fecha', bool(ate(lambda: not vivo(a), 45))); limpar()


def abas():
    """A lista de abas da cópia do perfil que os agentes usam: fechou, some. Aqui a cópia é inventada; os segundos de espera são os de verdade."""
    with open(f'{D}/gorda.html', 'w') as f: f.write(GORDA)
    copia = f'{D}/browser-profile/chrome'; pasta = f'{copia}/Default/Sessions'
    def lista():
        try: return os.listdir(pasta)
        except OSError: return []
    def limpou(s=25): return bool(ate(lambda: not lista(), s)) and os.path.isdir(pasta)
    def abrir_copia(): ate(lambda: not ativo(f'prova-chrome-{EU}.scope'), 8); a = do_hermes('chrome', 'prova_abas', url=f'file://{D}/gorda.html'); ate(lista); return a
    def resto(): return {os.path.relpath(x, copia): os.readlink(x) if os.path.islink(x) else hashlib.sha256(open(x, 'rb').read()).hexdigest() for r, _, l in os.walk(copia) for x in (os.path.join(r, y) for y in l) if not x.startswith(pasta + '/')}
    def registro(t): return open(f'{D}/vigia.log').read().count(t)

    a = abrir_copia(); confere('o navegador aberto guarda a lista de abas', bool(lista()), copia); confere('aberto: não limpa', segue(lambda: vivo(a) and lista(), 18), (vivo(a), lista()))
    livre(800); ate(lambda: gelado(a), 10); confere('congelado conta como aberto: não limpa', gelado(a) and segue(lambda: gelado(a) and lista(), 18), (gelado(a), lista())); livre(8000); ate(lambda: not gelado(a), 15)
    fechar('browser-profile/chrome'); velha = lista(); a = abrir_copia(); confere('fechou e reabriu logo em seguida: não limpa', bool(velha) and segue(lambda: vivo(a) and lista(), 18) and not registro('abas:'), (velha, lista(), registro('abas:')))
    fechar('browser-profile/chrome'); time.sleep(1); antes = resto(); confere('fechado há um instante, a lista ainda está lá', bool(lista())); confere('fechou: a lista de abas é limpa', limpou(), lista())
    confere('e o resto do perfil fica igual, arquivo por arquivo (cookies e preferências incluídos)', antes == resto() and any(x.endswith('Cookies') for x in antes) and 'Default/Preferences' in antes, set(antes.items()) ^ set(resto().items()))
    a = abrir_copia(); encerrar('chrome'); ate(lambda: not vivo(a), 10); confere('caiu de repente: limpa também', limpou(), lista())
    a = abrir_copia(); confere('esquecido: o vigia fecha e a lista é limpa', bool(ate(lambda: not vivo(a), 50)) and limpou(), (vivo(a), lista()))
    global v; a = abrir_copia(); v.terminate(); v.wait(); fechar('browser-profile/chrome'); sobrou = lista(); v = vigiar(); confere('fechou com o vigia parado (notebook ou vigia reiniciando): limpa quando ele volta', bool(sobrou) and limpou(), (sobrou, lista()))

    def montar(onde):
        os.makedirs(onde, exist_ok=True)
        with open(f'{onde}/Session_1', 'w') as f: f.write('abas do dono')
        return f'{onde}/Session_1'
    shutil.rmtree(copia); fora = montar(f'{D}/dono/Default/Sessions')
    for nome, link, alvo in (('a lista', pasta, f'{D}/dono/Default/Sessions'), ('a pasta Default', f'{copia}/Default', f'{D}/dono/Default'), ('a cópia inteira', copia, f'{D}/dono')):
        os.makedirs(os.path.dirname(link), exist_ok=True); os.symlink(alvo, link); confere(f'{nome} é um link para outro perfil: não é seguido', segue(lambda: os.path.exists(fora) and os.path.islink(link), 17)); os.unlink(link); shutil.rmtree(copia, ignore_errors=True)
    montar(pasta); os.symlink(fora, f'{pasta}/Session_2'); confere('link dentro da lista: o arquivo de fora fica', bool(ate(lambda: 'Session_1' not in lista(), 25)) and open(fora).read() == 'abas do dono', lista())
    shutil.rmtree(copia); montar(pasta); os.chmod(pasta, 0o500); erros = registro('abas: não consegui'); confere('erro ao apagar vai para o registro, uma vez só, e o vigia segue', bool(ate(lambda: registro('abas: não consegui') > erros, 25)) and segue(lambda: v.poll() is None, 12) and registro('abas: não consegui') == erros + 1 and bool(lista()), registro('abas: não consegui'))
    os.chmod(pasta, 0o700); confere('passou o erro: limpa', limpou(), lista())

    # a corrida, no instante exato: alguém abre depois de o vigia conferir que não há ninguém. Só dá para acertar esse instante chamando a função
    os.environ['VIGIA_COPIA'] = copia2 = f'{D}/corrida/browser-profile/chrome'; sp = importlib.util.spec_from_file_location('vigia_da_prova', VIGIA); m = importlib.util.module_from_spec(sp); sp.loader.exec_module(m)
    velho = montar(f'{copia2}/Default/Sessions'); novo = velho[:-1] + '2'; x = m.Abas(); x.volta(); x.desde -= 60
    def ninguem():
        with open(novo, 'w') as f: f.write('a lista de quem acabou de abrir')
        return False
    x.em_uso = ninguem; x.volta(); confere('navegador que abre entre a conferência e a limpeza não perde a lista dele', not os.path.exists(velho) and os.path.exists(novo), os.listdir(os.path.dirname(velho)))


disp = int(re.search(r'MemAvailable:\s+(\d+)', open('/proc/meminfo').read())[1]) // 1024
sh('systemctl', '--user', 'set-property', '--runtime', FATIA, 'MemoryMax=1G', 'MemorySwapMax=0'); livre(8000); open(UM, 'w').close()
so = set(filter(None, os.environ.get('MV_SO', '').split(',')))
precisa = 1800 if so and so <= {'vez', 'dois', 'freio', 'pausa', 'porta', 'emulador'} else 4000   # tudo cabe na caixa de 1 GB; as outras abrem também um Chrome fora dela
if disp < precisa: sys.exit(f'só {disp} MB livres: nada foi testado')
v = vigiar()
try:
    for f in (estouro, caixa, faxina, pausa, vez, porta, emulador, dois, freio, esquecido, emuso, abas):
        if not so or f.__name__ in so: print('==', f.__name__, flush=True); f()
finally:
    v.terminate(); v.wait(); srv.shutdown()
    for n in ajudantes: mandar(n, '', '--reload')
    for p in ('agente', 'dono', 'largado', 'usado', 'daporta', 'semvigia', 'dele', 'browser-profile/chrome'): fechar(p)
    sh('systemctl', '--user', 'stop', FATIA)
    log.close(); print('--- vigia'); print(open(f'{D}/vigia.log').read())
print(f'{feitas - len(falhas)} ok, {len(falhas)} falhas' + (': ' + '; '.join(falhas) if falhas else ''))
sys.exit(bool(falhas) or not feitas)
