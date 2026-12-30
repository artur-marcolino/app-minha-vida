"""Quanto pesa o Quadro parado com os robôs se mexendo: quadros por segundo, trabalho por quadro e processador, com 0, 1 e 3 agentes trabalhando, e rolando ou trocando de coluna.
  ferramentas/bancada.sh usar python3 ferramentas/roteiros/novo_quadro_fluidez.py      MV_APK=<apk encolhido>  MV_ANTES=1: o app de antes do Quadro (a lista com a rodinha), para comparar
O tempo de desenhar não vale para o celular (no emulador quem desenha é o processador); quadros por segundo e trabalho na linha principal valem."""
import threading
from novo_comum import *
ANTES = os.environ.get('MV_ANTES') == '1'; S = 12
class Quadros:
    """Lê os quadros enquanto a cena corre: o Android só guarda os últimos 120."""
    def __enter__(self): self.q = {}; self.vivo = True; adb('shell', 'dumpsys', 'gfxinfo', PAC, 'reset'); self.t0 = time.time(); self.c0 = cpu(); self.t = threading.Thread(target=self.gira); self.t.start(); return self
    def gira(self):
        while self.vivo: self.le(); time.sleep(.9)
    def le(self):
        for bloco in adb('shell', 'dumpsys', 'gfxinfo', PAC, 'framestats').split('---PROFILEDATA---')[1::2]:
            l = [x for x in bloco.strip().splitlines() if x]; nomes = l[0].rstrip(',').split(',')
            for x in l[1:]:
                v = dict(zip(nomes, map(int, x.rstrip(',').split(','))))
                if v.get('FrameCompleted', 0) > 0: self.q[v['IntendedVsync']] = v
    def __exit__(self, *a): self.dura = time.time() - self.t0; self.c = cpu() - self.c0; self.vivo = False; self.t.join(); self.le()
    def conta(self):
        tr = sorted((x['SyncQueued'] - x['HandleInputStart']) / 1e6 for x in self.q.values()); p = lambda q: round(tr[min(len(tr) - 1, int(len(tr) * q))], 1) if tr else 0
        return {'quadros por segundo': round(len(tr) / self.dura, 1), 'trabalho p50 ms': p(.5), 'p90': p(.9), 'pior': p(1), 'acima de 16,7': sum(t > 16.7 for t in tr), 'processador %': round(100 * self.c / self.dura)}
def cpu():
    """Segundos de processador que o app já gastou."""
    c = adb('shell', f'cat /proc/$(pidof {PAC})/stat').rsplit(')', 1)[1].split(); return (int(c[11]) + int(c[12])) / 100
def ideia(t, comecar): return http('POST', '/api/hermes/ideias', {'id': 'p_' + re.sub(r'[^a-z0-9]', '', t.lower()), 'texto': t, 'comecar': comecar})
def mede(nome, f=lambda: time.sleep(S)):
    time.sleep(2.5)
    with Quadros() as q: f()
    print(f'{nome}: {json.dumps(q.conta(), ensure_ascii=False)}', flush=True); foto('fl-' + re.sub(r'\W+', '-', nome))
def abre(c): ir_para('chat/agentes', **({} if ANTES else {'coluna': c})); time.sleep(1)

abrir_app(limpo=True); teste('zerar'); teste('demora?ms=50')
for t in ('comparar o seguro', 'arrumar as notas', 'capa do álbum', 'pesquisar passagem'): ideia(t, False)
abre('ideias'); mede('parado, ninguém trabalhando')
n = 0
for alvo in (1, 3):
    while n < alvo: ideia(f'pesquisar e testar o caso {n} demorado', True); n += 1
    time.sleep(11); abre('fazendo'); mede(f'parado, {alvo} trabalhando')
w, h = tamanho()
def rolar():
    for _ in range(4): arrasta(w // 2, h * 3 // 4, w // 2, h // 3, 220); time.sleep(.5); arrasta(w // 2, h // 3, w // 2, h * 3 // 4, 220); time.sleep(.5)
def lados():
    for _ in range(4): arrasta(w * 4 // 5, h // 2, w // 5, h // 2, 180); time.sleep(.7); arrasta(w // 5, h // 2, w * 4 // 5, h // 2, 180); time.sleep(.7)
mede('rolando a coluna', rolar)
if not ANTES: mede('trocando de coluna', lados)
teste('parar'); ok(bool(adb('shell', f'pidof {PAC}; true').strip()), 'o app segue de pé'); fim()
