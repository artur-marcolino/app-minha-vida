"""Fluidez de Finanças, quadro a quadro, na versão encolhida (a igual à do celular). Mesmos dados inventados de novo_financas.py.
  ferramentas/bancada.sh usar python3 ferramentas/roteiros/novo_financas_fluidez.py <apk encolhido>      MV_SO=teto,abas escolhe; MV_MODO=recem|assentado (padrão: os dois); MV_VOLTAS=3
"trabalho" é o que o app gasta na linha principal por quadro: acima de 16,7 ms, perdeu o quadro. O desenho sai à parte: no emulador quem desenha é o processador, e o número não vale para o celular."""
import json, os, re, subprocess, sys, threading, time
APK = os.path.abspath(next((a for a in sys.argv[1:] if a.endswith('.apk')), '')); os.environ['MV_APK'] = APK
MODOS = os.environ.get('MV_MODO', 'recem,assentado').split(','); QUERO = [x for x in os.environ.pop('MV_SO', '').split(',') if x]; VOLTAS = int(os.environ.get('MV_VOLTAS', '3'))
os.environ['MV_SO'] = 'nada'; sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from novo_comum import *
import financas_cena as cena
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
        return {'quadros': len(v), 'p50': p(.5), 'p90': p(.9), 'p99': p(.99), 'pior': round(tr[-1], 1), 'acima_16': sum(t > 16.7 for t in tr), 'acima_32': sum(t > 33.4 for t in tr)}
L, A = tamanho(); R = {}
def mede(modo, nome, f):
    if QUERO and nome not in QUERO: return
    l = []
    for _ in range(VOLTAS):
        with Quadros() as q: f()
        l.append(q.conta()); time.sleep(.4)
    R[f'{modo} {nome}'] = l; print(f'  {modo:9} {nome:12}', ' | '.join(f"{x['quadros']}q p50 {x.get('p50')} p90 {x.get('p90')} p99 {x.get('p99')} pior {x.get('pior')} perdidos {x.get('acima_16')}" for x in l), flush=True)
def meio(e): b = e['b']; return (b[0] + b[2]) / 2, (b[1] + b[3]) / 2
def onde(t, s=8): e = espera(t, s); return meio(e) if e else ok(False, f'achar «{t}»') or (0, 0)
def dorme(s): time.sleep(s)
def tudo(modo):
    ir_para('financas/inicio', aba='custo'); time.sleep(2.5); espera('Fazer caber')
    x, y = onde('Teto do custo de vida')
    def teto(): arrasta(x, y, x, y + d(70), 700); dorme(.7); x2, y2 = onde('Teto do custo de vida'); arrasta(x2, y2, x2, y, 700); dorme(.7)
    mede(modo, 'teto', teto)
    def rolar():
        for _ in range(3): arrasta(L / 2, A * .75, L / 2, A * .3, 90); dorme(.5)
        for _ in range(3): arrasta(L / 2, A * .3, L / 2, A * .75, 90); dorme(.5)
    mede(modo, 'rolar', rolar); time.sleep(.5)
    cx, cy = onde('Custo de vida'); fx, fy = onde('Futuro'); vx, vy = onde('VR')
    def abas():
        for a, b in ((fx, fy), (cx, cy), (vx, vy), (cx, cy), (fx, fy), (cx, cy)): toca_em(a, b); dorme(.75)
    mede(modo, 'abas', abas)
    toca('Fazer caber'); time.sleep(1)
    e = espera('Transporte'); yy = (e['b'][1] + e['b'][3]) / 2
    def simular():
        for _ in range(3): arrasta(L * .75, yy, L * .55, yy, 500); arrasta(L * .55, yy, L * .75, yy, 500)
    mede(modo, 'simular', simular); voltar(); time.sleep(.8)
    toca('Futuro'); time.sleep(1.5); mx, my = onde('Meta')
    def meta(): arrasta(mx, my, mx, my + d(60), 700); dorme(.4); a, b = onde('Meta'); arrasta(a, b, a, my, 700); dorme(.4)
    mede(modo, 'meta', meta)
    r = [z for z in tela() if z['d'] == 'Guardar por mês'][-1]['b']; ry = r[3] - d(18)
    def regua():
        for _ in range(3): arrasta(L * .35, ry, L * .8, ry, 600); arrasta(L * .8, ry, L * .35, ry, 600)
    mede(modo, 'regua', regua); toca('Como está'); toca('VR'); time.sleep(1.5); px, py = onde('Até que dia o VR precisa durar')
    def puxar():
        for _ in range(3): arrasta(px, py, px - d(20), py, 400); dorme(.6)
    mede(modo, 'vr', puxar); toca('Custo de vida'); time.sleep(1); tx, ty = onde('Transporte')
    def categoria():
        for _ in range(4): toca_em(tx, ty); dorme(.8); emu.teclas(4); dorme(.7)
    mede(modo, 'categoria', categoria)
teste('zerar'); cena.semeia(); adb('reverse', 'tcp:8790', 'tcp:8790')
for modo in MODOS:
    adb('uninstall', PAC, ok=False); emu.instalar(); abrir_app(); time.sleep(2)
    if modo == 'assentado': # usa um pouco e compila só o que foi usado, como o Android faz de noite
        ir_para('financas/inicio', aba='custo'); time.sleep(2)
        for t in ('Futuro', 'VR', 'Custo de vida', 'Fazer caber'): toca(t); time.sleep(1)
        voltar(); toca('Transporte'); time.sleep(1); voltar(); adb('shell', 'cmd', 'package', 'compile', '-m', 'speed-profile', '-f', PAC); time.sleep(1)
    tudo(modo)
json.dump(R, open(os.path.expanduser(os.environ.get('MV_SAIDA', '~/.hermes/cache/scratch/financas/fluidez.json')), 'w'), indent=1); fim()
