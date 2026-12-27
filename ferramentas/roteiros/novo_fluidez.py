"""Fluidez do chat, quadro a quadro, no app novo e no atual, com as mesmas ações e a mesma conversa. Mede as versões encolhidas, que são as iguais às do celular.
  ferramentas/bancada.sh usar python3 ferramentas/roteiros/novo_fluidez.py novo=<apk> [atual=<apk>]      MV_SO=rolar,menu escolhe; MV_MODO=recem|assentado|os dois (padrão)
recem: recém-instalado, sem nada compilado pelo Android (o pior dia dele). assentado: depois que o Android compilou o que se usa (de noite, no carregador).
"trabalho" é o que o app gasta na linha principal por quadro. Desenhar na tela fica à parte: no emulador quem desenha é o processador, e o número não vale para o celular."""
import json, os, re, statistics as st, subprocess, sys, threading, time
APKS = dict(a.split('=', 1) for a in sys.argv[1:] if '=' in a); PACS = {'novo': 'app.minhavida.novo.teste', 'atual': 'app.minhavida.teste'}
if len(APKS) > 1 or not os.environ.get('MV_FILHO'):
    saida = {}
    for n, apk in APKS.items():
        for modo in os.environ.get('MV_MODO', 'recem,assentado').split(','):
            r = subprocess.run([sys.executable, __file__, f'{n}={apk}'], env={**os.environ, 'MV_FILHO': n, 'MV_PACOTE': PACS[n], 'MV_APK': apk, 'MV_MODO': modo}, capture_output=True, text=True); print(r.stdout, r.stderr[-1500:], flush=True)
            for l in r.stdout.splitlines():
                if l.startswith('{'): saida[f'{n} {modo}'] = json.loads(l)
    json.dump(saida, open(os.path.expanduser(os.environ.get('MV_SAIDA', '~/.hermes/cache/scratch/novo/fluidez.json')), 'w'), indent=1)
    sys.exit(0 if len(saida) == len(APKS) * len(os.environ.get('MV_MODO', 'recem,assentado').split(',')) else 1)
from novo_comum import *
QUEM = os.environ['MV_FILHO']; NOVO = QUEM == 'novo'; SO = [x for x in os.environ.get('MV_SO', '').split(',') if x]; MODO = os.environ['MV_MODO']
_, _raiz = 0, None
class Quadros:
    """Lê os quadros enquanto a ação corre: o Android só guarda os últimos 120."""
    def __enter__(self): self.q = {}; self.vivo = True; adb('shell', 'dumpsys', 'gfxinfo', PAC, 'reset'); self.t = threading.Thread(target=self.gira); self.t.start(); return self
    def gira(self):
        while self.vivo: self.le(); time.sleep(.7)
    def le(self):
        for bloco in adb('shell', 'dumpsys', 'gfxinfo', PAC, 'framestats').split('---PROFILEDATA---')[1::2]:
            l = [x for x in bloco.strip().splitlines() if x]; nomes = l[0].rstrip(',').split(',')
            for x in l[1:]:
                v = dict(zip(nomes, map(int, x.rstrip(',').split(','))))
                if v.get('FrameCompleted', 0) > 0: self.q[v['IntendedVsync']] = v
    def __exit__(self, *a): time.sleep(.3); self.vivo = False; self.t.join(); self.le()
    def conta(self):
        v = sorted(self.q.values(), key=lambda v: v['IntendedVsync'])
        if len(v) < 5: return {'quadros': len(v)}
        tr = sorted((x['SyncQueued'] - x['HandleInputStart']) / 1e6 for x in v); de = sorted((x['FrameCompleted'] - x['SyncStart']) / 1e6 for x in v); p = lambda l, q: round(l[min(len(l) - 1, int(len(l) * q))], 1)
        # quadro perdido: a linha principal passou do tempo de um quadro (16,7 ms)
        return {'quadros': len(v), 'trabalho_p50': p(tr, .5), 'p90': p(tr, .9), 'p99': p(tr, .99), 'pior': round(tr[-1], 1), 'acima_16': sum(t > 16.7 for t in tr), 'acima_50': sum(t > 50 for t in tr), 'desenho_p50': p(de, .5), 'desenho_p90': p(de, .9)}
L, A = tamanho(); R = {}
def mede(nome, f):
    if SO and nome not in SO: return
    with Quadros() as q: f()
    R[nome] = q.conta(); print(f'  {QUEM} {MODO} {nome}: {R[nome]}', flush=True)
def dorme(s): time.sleep(s)

teste('zerar'); teste('demora?ms=0'); adb('reverse', 'tcp:8790', 'tcp:8790')
i = http('POST', '/api/hermes/conversas', {})['id']
for n in range(12): http('POST', f'/api/hermes/conversas/{i}/enviar', {'texto': 'me mostra etapas' if n % 4 == 3 else 'Me mostra markdown', 'modoDaConversa': True}); teste('apressar')
for _ in range(80):
    if teste('sossego')['livre']: break
    teste('apressar'); time.sleep(.5)
print('mensagens na conversa medida:', len(http('GET', f'/api/hermes/conversas/{i}/mensagens')['mensagens']))
adb('uninstall', PAC, ok=False); emu.instalar()
if NOVO: abrir_app()
else:
    emu.iniciar(); time.sleep(1.5)
    for _ in range(20):
        e = achar('Entrar no servidor de teste')
        if e: emu.tocar(e); time.sleep(2); break
        time.sleep(.3)
time.sleep(3)
def abre_conversa(c=i): adb('shell', 'am', 'start', '-n', f'{PAC}/app.minhavida.MainActivity', '-e', 'destino', f"'RAMI|conversa:{c}'")
if MODO == 'assentado': # usa um pouco e compila só o que foi usado, como o Android faz de noite
    abre_conversa(); time.sleep(2)
    for _ in range(3): arrasta(L // 2, A * .4, L // 2, A * .8, 120); time.sleep(.4)
    adb('shell', 'cmd', 'package', 'compile', '-m', 'speed-profile', '-f', PAC)
print('compilado:', re.findall(r'\[status=([^\]]+)\]', adb('shell', 'dumpsys', 'package', PAC))[:1])
def frio():
    t = []
    for _ in range(7):
        adb('shell', 'am', 'force-stop', PAC); time.sleep(1); s = adb('shell', 'am', 'start', '-W', '-n', f'{PAC}/app.minhavida.MainActivity'); t.append(int(re.search(r'TotalTime: (\d+)', s)[1])); time.sleep(1.2)
    R['abrir'] = {'ms': st.median(t), 'todas': t}; print(f'  {QUEM} {MODO} abrir:', R['abrir'], flush=True)
if not SO or 'abrir' in SO: frio()
time.sleep(1)
mede('conversa', lambda: (abre_conversa(), dorme(2)))
def rola():
    for _ in range(6): arrasta(L // 2, A * .35, L // 2, A * .75, 90); dorme(.55)
    for _ in range(6): arrasta(L // 2, A * .75, L // 2, A * .35, 90); dorme(.55)
mede('rolar', rola); mede('rolar_de_novo', rola)
def campo(): return next((e for e in tela() if e['campo']), None) or achar('Responder') or achar('Mensagem')
def tecl():
    e = campo(); x, y = (e['b'][0] + e['b'][2]) // 2, (e['b'][1] + e['b'][3]) // 2
    for _ in range(4): toca_em(x, y); dorme(.9); emu.teclas(4); dorme(.8)
abre_conversa(); time.sleep(1.5); mede('teclado', tecl)
if NOVO:
    def menu():
        for _ in range(6): toca_em(d(40), d(66)); dorme(.75); emu.teclas(4); dorme(.65)
    mede('menu', menu)
    m = achar('Modelo, permissão e plano')
    def descer(): # do começo da conversa ao fim, num toque
        e = achar('Ir para o fim')
        if e: emu.tocar(e); dorme(1.2)
    for _ in range(9): arrasta(L // 2, A * .3, L // 2, A * .8, 60)
    time.sleep(1); mede('descer', descer); time.sleep(.5)
else: m = achar('Permissão') or achar('Inteligente')
if m:
    mx, my = (m['b'][0] + m['b'][2]) // 2, (m['b'][1] + m['b'][3]) // 2
    def folha():
        for _ in range(6): toca_em(mx, my); dorme(.8); emu.teclas(4); dorme(.65)
    mede('folha', folha)
else: print('  sem folha para medir:', textos()[:12])
def resposta():
    dorme(14)
if not SO or 'resposta' in SO:
    c2 = http('POST', '/api/hermes/conversas', {})['id']; abre_conversa(c2); time.sleep(1.5); emu.tocar(campo()); time.sleep(.6); escreve('responde lento'); time.sleep(.2); toca('Enviar'); espera('Linha 2 de 60', 10); mede('resposta', resposta); teste('apressar')
    if NOVO: foto('fl-resposta')
print(json.dumps(R))
