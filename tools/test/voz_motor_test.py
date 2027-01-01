# As regras do motor da voz (servidor/voz/motor.py) sem o modelo: o que vai para o conversor de fonemas, e a porta. Roda em qualquer lugar, sem numpy.
import http.client, importlib.util, json, os, pathlib, socket, tempfile, threading, time
f = pathlib.Path(__file__).resolve().parents[2] / 'servidor/voz/motor.py'
e = importlib.util.spec_from_file_location('motor', f); M = importlib.util.module_from_spec(e); e.loader.exec_module(M)
def eh(a, b): assert a == b, f'\n  veio  {a!r}\n  devia {b!r}'

for t, s in {'São 4 GB e 12 km em 30 min.': 'São 4 gigas e 12 quilômetros em 30 minutos.', '1 GB em 1 min.': '1 giga em 1 minuto.', 'A 80 km/h.': 'A 80 quilômetros por hora.', 'Às 15h30.': 'Às 15h30.', 'O 5 m² e 3 m.': 'O 5 metros quadrados e 3 metros.',
             'US$ 20 e R$ 1.250,00.': '20 dólares e R$ 1.250,00.', 'De 10-12 dias.': 'De 10 a 12 dias.', 'Faz -3 °C.': 'Faz menos 3 graus.', 'Café e/ou chá.': 'Café e ou chá.', 'Segunda-feira, avise-me.': 'Segunda feira, avise me.', 'Um - dois.': 'Um, dois.',
             'O site e o e-mail.': 'O sáiti e o imêiu.', 'O website.': 'O website.', '3 s depois.': '3 segundos depois.', '3 são meus.': '3 são meus.'}.items(): eh(M.escrever_por_extenso(t), s)
eh(M.oracoes('Oi, Artur. Tudo bem? Sim'), ['Oi, Artur.', 'Tudo bem?', 'Sim.']); eh(M.oracoes('O Dr. Silva ligou. Fim'), ['O Dr. Silva ligou.', 'Fim.']); eh(M.oracoes(' \n … 😀 '), []); eh(M.oracoes('Leite\nCafé'), ['Leite.', 'Café.'])
for t in ('palavra ' * 200, 'uma parte, ' * 100, 'x' * 1500): l = M.oracoes(t); assert max(map(len, l)) <= M.MAX_ORACAO + 1 and ''.join(l).replace('.', '').replace(' ', '') == t.replace(' ', ''), 'comprida: corta sem perder nada'

# a porta: em fluxo, frase por frase, e nada depois de ele calar
class Falso:
    ditas = []
    def dizer(self, t, r): self.ditas.append((t, r)); time.sleep(.15); return b'\1\0' * 48000 * 2
class C(http.client.HTTPConnection):
    def connect(self): self.sock = socket.socket(socket.AF_UNIX); self.sock.connect(self.host)
with tempfile.TemporaryDirectory() as d:
    s = d + '/v'; threading.Thread(target=M.servir, args=(M.Central(Falso), s), daemon=True).start()
    while not os.path.exists(s): time.sleep(.02)
    time.sleep(.1)
    def pedir(corpo, caminho='/falar'): c = C(s); c.request('POST', caminho, corpo); return c, c.getresponse()
    c, r = pedir(json.dumps({'texto': 'Uma. Duas. Três.', 'ritmo': 1.1})); a = time.monotonic(); assert r.status == 200 and 'rate=24000' in r.getheader('content-type'); r.read(1000); assert time.monotonic() - a < .1, 'a primeira sai antes das outras'
    assert len(Falso.ditas) < 3; eh(len(r.read()) + 1000, 3 * (48000 * 4 + int(M.RESPIRO * M.HZ) * 2)); eh(Falso.ditas, [('Uma.', 1.1), ('Duas.', 1.1), ('Três.', 1.1)])
    for x in ('', '{', '{}', '{"texto":""}', '{"texto":5}', '{"texto":"a","ritmo":9}', json.dumps({'texto': 'a' * 3000})): eh(pedir(x)[1].status, 400)
    eh(pedir('x' * 20000)[1].status, 413); eh(pedir('{}', '/outra')[1].status, 404); eh(pedir('{}', '/acordar')[1].status, 200)
    c, r = pedir(json.dumps({'texto': '😀'})); eh((r.status, r.read()), (200, b''))
    Falso.ditas.clear(); c, r = pedir(json.dumps({'texto': 'Oi. ' * 40})); r.read(10); r.close(); c.close(); time.sleep(1); n = len(Falso.ditas); time.sleep(.6); assert n == len(Falso.ditas) < 20, f'calada, continuou gerando: {n}, {len(Falso.ditas)}'
print('tudo certo')
