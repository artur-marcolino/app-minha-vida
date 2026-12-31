# As regras do motor do ditado com um modelo de mentira: cada "palavra" é um trecho de som com um número próprio. Sem numpy: roda em qualquer lugar.
import importlib.util, pathlib
f = pathlib.Path(__file__).resolve().parents[2] / 'servidor/ditado/motor.py'
e = importlib.util.spec_from_file_location('motor', f); M = importlib.util.module_from_spec(e); e.loader.exec_module(M); M.AO_LADO = False
HZ = M.HZ = 100  # som curto, contas iguais


class np:  # o pouco do numpy que a sessão usa
    float32 = None
    zeros = staticmethod(lambda n, t: [])
    concatenate = staticmethod(lambda l: [x for y in l for x in y])


lidos = []
def ouvir(som):
    lidos.append(len(som) / HZ); l = []; i = 0
    while i < len(som):
        j = i
        while j < len(som) and som[j] == som[i]: j += 1
        if som[i] and j - i > 15: l.append((f'P{som[i]}', i / HZ, j / HZ))  # palavra cortada quase no fim não é ouvida
        i = j
    return l


def som(roteiro):
    """'10 _2 5' = 10 palavras, 2 s de silêncio, 5 palavras. Cada palavra: 0,3 s e 0,1 s de respiro."""
    s = []; n = 0
    for x in roteiro.split():
        if x[0] == '_': s += [0] * int(float(x[1:]) * HZ)
        else:
            for _ in range(int(x)): n += 1; s += [n] * 30 + [0] * 10
    return s, n


def ditar(roteiro, pedaco=.5):
    x, n = som(roteiro); s = M.Sessao(ouvir, np); vistas = 0; firme = ''; p = int(pedaco * HZ)
    for i in range(0, len(x), p):
        s.por(i, x[i:i + p]); s.passo(); o = s.estado(); t = ' '.join(o['firmes'] + [o['parcial']]).upper().split()
        assert t == [f'P{k + 1}' for k in range(len(t))], (roteiro, t)
        assert len(t) >= vistas - 1, ('sumiu texto', roteiro, vistas, len(t)); vistas = len(t)
        f = ' '.join(o['firmes']); assert f.startswith(firme), 'o que era firme mudou'; firme = f
    s.passo(True); o = s.estado(); assert o['parcial'] == '' and o['base'] == o['tem'] == len(x); assert ' '.join(o['firmes']).upper().split() == [f'P{k + 1}' for k in range(n)], (roteiro, o)
    return s


for r in ('3', '1 _5 1', '30', '200', '40 _1 40 _3 10', '_10 5 _20 5', '_30', '5 _.9 5 _.9 5 _.9 60', '', '2 _2 2 _2 2 _2 2', '150 _4 150'):
    for p in (.2, .5, 1.3, 10): lidos.clear(); ditar(r, p); assert not lidos or max(lidos) < M.MAXIMO + 11, (r, p, max(lidos))
lidos.clear(); ditar('_60'); assert max(lidos) < 4, 'silêncio não pode custar caro'

# com a releitura ao lado, como na vida real: a ordem muda, o texto final não
M.AO_LADO = True
for r in ('60', '20 _1 20 _2 30', '5 _3 80'): ditar(r)

# rede: pedaço repetido não duplica, buraco é recusado, fim repetido responde o mesmo
class Falso: ouvir = staticmethod(ouvir); np = np
c = M.Central(lambda: Falso); x, _ = som('10')
np.frombuffer = staticmethod(lambda b, t: type('L', (list,), dict(astype=lambda s, t: type('D', (list,), dict(__truediv__=lambda s, k: list(s)))(s)))(b)); np.float32 = float
a = c.atender('sessao-1', 0, bytes(x[:200]), False); assert a['tem'] == 200
assert c.atender('sessao-1', 0, bytes(x[:200]), False) == a and c.atender('sessao-1', 100, bytes(x[100:300]), False)['tem'] == 300
for id, de in (('sessao-1', 301), ('sessao-2', 5)):
    try: c.atender(id, de, b'', False); raise SystemExit('aceitou buraco')
    except M.Perdida: pass
f1 = c.atender('sessao-1', 300, bytes(x[300:]), True); assert ' '.join(f1['firmes']).upper().split() == [f'P{k + 1}' for k in range(10)] and c.atender('sessao-1', 300, bytes(x[300:]), True) == f1
c.esquecer('sessao-1'); assert not [k for k in c.sessoes if k == 'sessao-1']

assert M.emendar('uma coisa que eu', 'Queria') == 'queria' and M.emendar('Fim.', 'Queria') == 'Queria' and M.emendar('com a', 'Rami, oi') == 'Rami, oi' and M.emendar('a', 'UX') == 'UX'
assert M.palavras([' Ol', 'á', ',', ' eu'], [0, .1, .2, .6]) == [('Olá,', 0, .2 + .16), ('eu', .6, .6 + .16)]
assert M.palavras([' <unk>', ' Oi', '<unk>', ','], [0, .1, .2, .3]) == [('Oi,', .1, .3 + .16)]  # a marca do modelo para "não sei" não é palavra
assert M.inventou([('Uh', 0, 1)]) and M.inventou([('Yeah.', 0, 1), ('Uh', 1, 2)]) and not M.inventou([]) and not M.inventou([('Um', 0, 1)]) and not M.inventou([('Uh', 0, 1), ('não', 1, 2)])
# por cima da voz dela: ordem curta, só quando pedida, com o som desde o começo e sem derrubar o ditado se faltar
import sys; sys.path.insert(0, str(f.parent)); from ordens import escolher
assert escolher([('não', .9), ('chega', .8)]) == 'chega' and escolher([('para', .2)]) == '' and escolher([('não', 1), ('rami', .5)]) == '' and escolher([('rami', .9), ('aí', .3)]) == 'rami' and escolher([]) == ''
class Ouve:
    def __init__(self): self.sons = []
    def ouvir(self, s): self.sons.append(len(s)); return 'chega' if len(s) >= 400 else ''
o = Ouve(); c = M.Central(Falso, lambda: o); c.modelo = Falso; dobro = lambda n: bytes(2 * n)
class npB(np):
    frombuffer = staticmethod(lambda b, t: type('V', (list,), {'astype': lambda s, t: type('W', (list,), {'__truediv__': lambda s, n: list(s)})(s)})(b[::2]))
class FalsoB: ouvir = staticmethod(ouvir); np = npB
c.modelo = FalsoB
assert 'ordem' not in c.atender('sessao-9', 0, dobro(100), False) and not o.sons, 'só quando pedida'
assert c.atender('cima-1', 0, dobro(100), False, True)['ordem'] == '' and c.atender('cima-1', 100, dobro(100), False, True)['ordem'] == 'chega' and o.sons == [200, 400] and c.atender('cima-1', 100, dobro(100), True, True)['ordem'] == 'chega' and len(o.sons) == 2, 'repetido não ouve de novo'
def quebra(): raise ImportError('vosk')
c = M.Central(Falso, quebra); c.modelo = FalsoB; r = c.atender('cima-2', 0, dobro(100), False, True); assert r['ordem'] == '' and r['tem'] == 100 and c.abrir_ordens is None, 'sem as ordens, o ditado segue'
print('tudo certo')
