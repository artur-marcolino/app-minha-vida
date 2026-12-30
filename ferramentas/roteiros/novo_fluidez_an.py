"""Fluidez da Agenda e das Notas, quadro a quadro, na versão encolhida (a igual à do celular).
  cd android && ./gradlew :novo:assembleProva ; MV_APK=android/novo/build/outputs/apk/prova/novo-prova.apk ferramentas/bancada.sh usar python3 ferramentas/roteiros/novo_fluidez_an.py
MV_SO=digitar,rolar escolhe; MV_MODO=recem|assentado (padrão). "trabalho" é o que o app gasta na linha principal por quadro; desenhar fica à parte, porque no emulador quem desenha é o processador."""
import threading
import novo_notas as N
from novo_notas import *
SO = [x for x in os.environ.get('MV_SO', '').split(',') if x]; R = {}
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
        v = list(self.q.values())
        if len(v) < 5: return {'quadros': len(v)}
        tr = sorted((x['SyncQueued'] - x['HandleInputStart']) / 1e6 for x in v); p = lambda q: round(tr[min(len(tr) - 1, int(len(tr) * q))], 1)
        return {'quadros': len(v), 'p50': p(.5), 'p90': p(.9), 'p99': p(.99), 'pior': round(tr[-1], 1), 'acima_16': sum(t > 16.7 for t in tr), 'acima_33': sum(t > 33.4 for t in tr)}
def mede(nome, f):
    if SO and nome.split('_')[0] not in SO: return
    with Quadros() as q: f()
    R[nome] = q.conta(); print(f'  {nome:<22}', R[nome], flush=True)
def linhas(n): return '\n'.join(f'## Parte {i}' if i % 12 == 0 else f'- [ ] item {i}' if i % 3 == 0 else f'Linha {i} com um texto um pouco comprido para quebrar na largura do celular.' for i in range(1, n + 1))
MUITAS = [{'id': f'm{i}', 'title': f'Nota de número {i}', 'body': f'O prazo ficou para sexta.\n- [ ] item {i}', 'pinned': False, 'grp': ['viagem', 'casa', 'estudo', 'trabalho'][i % 4], 'updated': AGORA(20000 + i * 900)} for i in range(300)]
LONGAS = [{'id': f'l{n}', 'title': f'Longa {n}', 'body': linhas(n), 'pinned': False, 'grp': None, 'updated': AGORA(3)} for n in (15, 60, 200, 600)]
teste('zerar'); semente(MUITAS + LONGAS); adb('uninstall', PAC, ok=False); abrir_app('notas/inicio', limpo=True); ok(espera('Longa 60', 30), 'as notas chegam'); time.sleep(2)
def ao_alto():
    ir_para('notas/inicio')
    for _ in range(12):
        if achar('Longa 15') and achar('Longa 600'): break
        arrasta(L / 2, A * .3, L / 2, A * .8, 60); time.sleep(.5)
    time.sleep(.6)
def usa():
    for _ in range(4): arrasta(L / 2, A * .75, L / 2, A * .3, 90); time.sleep(.4)
    ao_alto(); toca('Longa 15'); time.sleep(1); e = no_texto(); toca_em(L * .8, e['b'][1] + d(12)); dedilha('abc def'); voltar(); voltar(); ir_para('agenda/inicio'); time.sleep(1.5); arrasta(L * .8, A * .5, L * .2, A * .5, 120); time.sleep(.6)
if os.environ.get('MV_MODO', 'assentado') == 'assentado': usa(); adb('shell', 'cmd', 'package', 'compile', '-m', 'speed-profile', '-f', PAC); adb('shell', 'am', 'force-stop', PAC); emu.iniciar(); espera('Menu', 20)
print('compilado:', re.findall(r'\[status=([^\]]+)\]', adb('shell', 'dumpsys', 'package', PAC))[:1])

ir_para('notas/inicio'); espera('Longa 60'); time.sleep(1.5)
def rola():
    for _ in range(6): arrasta(L / 2, A * .75, L / 2, A * .3, 80); time.sleep(.5)
    for _ in range(6): arrasta(L / 2, A * .3, L / 2, A * .75, 80); time.sleep(.5)
mede('rolar_300_notas', rola); mede('rolar_de_novo', rola); ao_alto()
mede('grupo_trocar', lambda: [(toca(g), time.sleep(.5)) for g in ('Casa', 'Viagem', 'Todas', 'Casa', 'Todas')]); ao_alto()
def abre_e_volta():
    e = achar('Longa 15'); x, y = meio(e)
    for _ in range(5): toca_em(x, y); time.sleep(.9); voltar(); time.sleep(.6)
mede('abrir_nota', abre_e_volta)
for n in (15, 60, 200, 600):
    if SO and 'digitar' not in SO: break
    ao_alto(); toca(f'Longa {n}'); time.sleep(1.5); mede(f'teclado_{n}', lambda: (toca_em(L * .8, no_texto()['b'][1] + d(12)), time.sleep(1.2))); ate(teclado, 5); time.sleep(.5); mede(f'digitar_{n}_linhas', lambda: dedilha('um texto novo aqui ')); voltar(); time.sleep(.4)
    mede(f'rolar_nota_{n}', lambda: [(arrasta(L / 2, A * .75, L / 2, A * .3, 90), time.sleep(.45)) for _ in range(5)]); voltar(); time.sleep(.5)
ao_alto(); toca('Buscar'); ate(teclado, 5); time.sleep(.6); mede('buscar', lambda: dedilha('prazo')); voltar(); voltar()

ir_para('agenda/inicio'); time.sleep(2.5)
def dias():
    for _ in range(5): arrasta(L * .8, A * .55, L * .2, A * .55, 110); time.sleep(.55)
    for _ in range(5): arrasta(L * .2, A * .55, L * .8, A * .55, 110); time.sleep(.55)
mede('agenda_dias', dias); mede('agenda_dias_de_novo', dias)
def semana():
    for _ in range(4): arrasta(L / 2, d(118), L / 2, d(420), 160); time.sleep(.8); arrasta(L / 2, d(420), L / 2, d(118), 160); time.sleep(.8)
mede('agenda_mes', semana)
e = achar('Aula de desenho')
if e:
    x, y = meio(e)
    def abre():
        for _ in range(4): toca_em(x, y); time.sleep(.9); voltar(); time.sleep(.7)
    mede('agenda_compromisso', abre)
    def regua(): leitor_diz(f'tocar {x} {y} 1 700'); time.sleep(.8); [(arrasta(L / 2, A * .5, L / 2, A * .7, 120), time.sleep(.5)) for _ in range(3)]; toca('Pronto') if achar('Pronto') else voltar(); time.sleep(.8)
    mede('agenda_regua', regua)
print(json.dumps(R)); json.dump(R, open(os.path.expanduser(os.environ.get('MV_SAIDA', '~/.hermes/cache/scratch/fluidez-an.json')), 'w'), indent=1); fim()
