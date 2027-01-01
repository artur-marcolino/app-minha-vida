"""Mede a conversa por voz inteira: perguntas simples, gente que para e continua, tosse e porta durante a resposta, e fala por cima. Voz sintética, som isolado, tempos lidos da gravação dos dois lados (nunca do que o app diz de si).
Quem chama é ferramentas/roteiros/voz_fluida.pc.sh.   prova-fluida.py <pasta> <nome> <marcas.jsonl> [quantas]
etapas: das marcas do servidor de teste e do guarda do Claude. Rode com ~/Documentos/plantao/voz-fluida/.venv/bin/python."""
import json, os, random, statistics as S, subprocess, sys, threading, time, wave
import numpy as np
sys.path.insert(0, os.path.expanduser('~/Documentos/plantao/voz-fluida/ferramentas')); from falas import fala, ler, gravar, AQ
HZ = 24000
LONGA = ['Me conta em quatro frases como funciona um motor de carro.', 'Me conta em quatro frases por que o mar é salgado.', 'Me conta em quatro frases como as abelhas fazem mel.', 'Me conta em quatro frases por que a gente sonha.', 'Me conta em quatro frases como surgiu o xadrez.', 'Me conta em quatro frases como o avião voa.', 'Me conta em quatro frases por que o céu é azul.', 'Me conta em quatro frases como se faz queijo.']
CENAS = [('simples', x) for x in ['Oi Rami, tudo bem com você?', 'Qual é a capital da Austrália?', 'Você acha que eu devia dormir mais cedo?', 'Me conta uma coisa curiosa sobre o mar.', 'Que cor combina com azul?', 'Vale mais a pena correr de manhã ou de noite?', 'Me explica o que é um intervalo de confiança.', 'Tô com preguiça de estudar hoje.', 'Quantos lados tem um hexágono?', 'Me dá uma ideia de jantar rápido.']] + \
    [('pausa', x) for x in [('Eu queria saber', 1.2, 'qual é a capital da Mongólia.'), ('Me explica', .9, 'o que é uma média móvel.'), ('Você acha que eu devia estudar', 1.0, 'de manhã ou de noite?'), ('Me conta uma coisa curiosa', 1.3, 'sobre os polvos.'), ('Se eu dormir às duas da manhã', 1.5, 'dá para acordar às sete?'), ('Que cor combina', .8, 'com verde escuro?')]] + \
    [('barulho', (LONGA[i], b)) for i, b in enumerate(['coughing', 'door_wood_knock', 'Aham.', 'laughing'])] + \
    [('por cima', (LONGA[4 + i], x)) for i, x in enumerate(['Não, me fala de outra coisa.', 'Para.', 'Chega, Rami.', 'Espera, qual é a capital da Argentina?'])]

# Quem pensa em voz alta: pausas do tamanho das estimadas em duas falas compridas dele (01/01/2027; mediana uns 2 s, de 0,7 a 3,2). O texto é inventado. Só com MV_CENAS=monologo.
MONOLOGOS = [('monologo', x) for x in [
    ('Eu testei o jogo do dragão ontem', 1.6, 'a primeira fase ficou bem mais bonita', .9, 'só que a segunda ainda está fácil', 2.2, 'o dragão anda muito devagar', 2.0, 'ele avisa cada golpe cedo demais', .8, 'dá tempo de tomar um café', 2.3, 'o fogo dele quase não machuca', 1.7, 'eu queria mais golpes diferentes.', 2.4, 'um giro com a cauda', 1.3, 'ou duas mordidas seguidas.', 2.0, 'a música podia acelerar no final', 2.5, 'o cenário podia escurecer aos poucos', 3.1, 'no fim ele cai numa explosão enorme.'),
    ('Pensei numa coisa para a viagem', 2.1, 'a gente podia sair na sexta de noite', 1.5, 'chega lá de madrugada', .8, 'dorme um pouco', 2.6, 'no sábado a praia fica mais vazia cedo', 1.6, 'depois do almoço enche bastante.', 2.2, 'dá para andar até o farol', 1.8, 'são uns quarenta minutos a pé', .9, 'levando água e chapéu', 2.7, 'no domingo eu queria voltar antes do trânsito.', 1.4, 'o que você acha desse plano?')]]

# A boca rápida contra só o Opus: doze trocas sempre nesta ordem, quatro de papo leve e oito de pensar, quatro com pausa no meio. MV_CENAS=rapida.
RAPIDA = [('simples', 'Oi Rami, boa tarde.'), ('simples', 'Vale mais a pena estudar de manhã ou de noite?'), ('simples', 'Ah, legal, entendi.'), ('pausa', ('Eu queria saber', 1.2, 'qual é a capital da Mongólia.')), ('simples', 'Me explica o que é um intervalo de confiança.'), ('simples', 'Pois é, faz sentido.'),
    ('pausa', ('Você acha que eu devia dormir mais cedo', 1.0, 'ou isso é bobagem?')), ('simples', 'Me dá uma ideia de jantar rápido.'), ('pausa', ('Me conta uma coisa curiosa', 1.3, 'sobre os polvos.')), ('simples', 'Boa, valeu.'), ('simples', 'Que passeio barato eu faço no domingo?'), ('pausa', ('Se eu dormir às duas da manhã', 1.5, 'dá para acordar às sete?'))]

# Falas de 15 a 25 palavras, como as dele: é onde a resposta adiantada tem o que ganhar, porque o aplicativo espera mais para saber se ele acabou. MV_CENAS=longa.
LONGAS = [('simples', 'Eu estava pensando em trocar o café da tarde por um chá porque ando dormindo muito mal nessas últimas semanas'), ('pausa', ('Amanhã eu acordo cedo para pegar o ônibus e queria saber', .9, 'se vale a pena deixar a mochila pronta hoje de noite')), ('simples', 'Eu comecei a ler um livro enorme sobre a história dos números e ainda não sei se devo continuar até o fim'),
    ('pausa', ('No domingo vai ter almoço na casa da minha avó', 1.1, 'e eu queria levar uma sobremesa simples que não precise de forno')), ('simples', 'Se eu correr meia hora três vezes por semana já dá para sentir alguma diferença no fôlego em um mês'), ('simples', 'Estou em dúvida entre aprender violão ou teclado porque moro em apartamento e os vizinhos reclamam de barulho de noite')]

class Som:
    """A gravação ao vivo: coluna 0, o que entrou no microfone; coluna 1, o que saiu do programa."""
    def __init__(self):
        self.p = subprocess.Popen(['pw-record', '--rate', str(HZ), '--channels', '2', '--format', 's16', '--latency', '20ms', '-P', '{ node.autoconnect=false node.name=voz_grava }', '-'], stdout=subprocess.PIPE, stderr=subprocess.DEVNULL); time.sleep(1)
        for a, b in (('voz_mic:capture_MONO', 'voz_grava:input_FL'), ('voz_caixa_ouvida:capture_MONO', 'voz_grava:input_FR')): subprocess.run(['pw-link', a, b], check=True)
        self.b = bytearray(); self.fios = threading.Thread(target=self.ler, daemon=True); self.fios.start(); time.sleep(.5); assert self.b, 'a gravação não começou'
    def ler(self):
        while True:
            x = self.p.stdout.read1(65536)
            if not x: break
            self.b += x
    @property
    def s(self): return len(self.b) / 4 / HZ
    def rms(self, col, de, ate):
        a, b = max(0, int(de * HZ)), int(ate * HZ); x = np.frombuffer(bytes(self.b[a * 4:b * 4]), '<i2').reshape(-1, 2)[:, col].astype(np.float32); n = HZ // 100; return np.sqrt((x[:len(x) // n * n].reshape(-1, n) ** 2).mean(1)) if len(x) >= n else np.zeros(0)
    def trechos(self, col, de, ate=None, junta=12, minimo=13, limiar=150):
        e = self.rms(col, de, ate or self.s); l = []
        for i in np.flatnonzero(e > limiar):
            if l and i - l[-1][1] <= junta: l[-1][1] = i + 1
            else: l.append([i, i + 1])
        return [(float(de + a / 100), float(de + b / 100)) for a, b in l if b - a >= minimo]
    def ate(self, f, s):
        t = time.monotonic()
        while time.monotonic() - t < s:
            x = f()
            if x: return x
            time.sleep(.03)
    def voz(self, de, s=25): return self.ate(lambda: self.trechos(1, de), s)
    def calou(self, de, folga=1.6, s=60): return self.ate(lambda: self.s - max([de] + [b for _, b in self.trechos(1, de)]) > folga and max([de] + [b for _, b in self.trechos(1, de)]), s)
    def guardar(self, a):
        with wave.open(a, 'wb') as w: w.setnchannels(2); w.setsampwidth(2); w.setframerate(HZ); w.writeframes(bytes(self.b))

def por(x, pasta=[0]):
    pasta[0] += 1; a = f'{SAIDA}/tmp-{pasta[0]}.wav'; gravar(a, x); return subprocess.Popen(['pw-cat', '-p', '--target', 'voz_mic_entrada', a], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
def barulho(classe, k):
    import csv
    l = sorted(c['filename'] for c in csv.DictReader(open(AQ + '/sons/esc50.csv')) if c['category'] == classe and os.path.exists(AQ + '/sons/esc/' + c['filename'])); x = ler(AQ + '/sons/esc/' + l[k % len(l)]); n = 160; e = np.sqrt((x[:len(x) // n * n].reshape(-1, n) ** 2).mean(1)); i = np.flatnonzero(e > max(.004, .08 * e.max()))[0]; x = x[max(0, i - 5) * n:(i + 120) * n]; return x / np.abs(x).max() * .4
def microfone():
    t = subprocess.run(['pw-link', '-l'], capture_output=True, text=True).stdout; eu = False
    for l in t.splitlines():
        if l[:1].strip(): eu = l.startswith('voz_mic:')
        elif eu and '|->' in l and 'voz_grava' not in l: return True
    return False

RESPOSTA_INTEIRA = os.environ.get('MV_CENAS') in ('rapida', 'longa')
def quieta():
    """Nenhum pedido ao Claude em aberto há mais de um segundo."""
    m = [json.loads(l) for l in open(sys.argv[3])]; f = {x['run'] for x in m if x['o'].startswith('claude: run.') or x['o'] == 'claude: parado'}; return all(x['run'] in f for x in m if x['o'] == 'claude: pedido') and (not m or time.time() * 1000 - m[-1]['t'] > 1000)

def cena(som, i, tipo, x):
    t = time.monotonic()
    while not microfone() and time.monotonic() - t < 40: time.sleep(.1)
    if RESPOSTA_INTEIRA: som.ate(quieta, 90); som.calou(som.s - 2.5, 2.2)   # o "vou olhar" não é o fim da resposta
    time.sleep(1.0); r = dict(i=i, tipo=tipo, em=time.time() * 1000, s0=round(som.s, 2)); de = som.s; v = VOZES[i % len(VOZES)]
    if tipo == 'monologo': y = np.concatenate([np.zeros(int(p * 16000), np.float32) if isinstance(p, float) else fala(p, v) for p in x]); r['fala'] = ' '.join(p for p in x if isinstance(p, str))
    elif tipo == 'pausa': a, p, b = x; y = np.concatenate([fala(a, v), np.zeros(int(p * 16000), np.float32), fala(b, v)]); r['fala'] = f'{a} [{p} s] {b}'
    else: r['fala'] = x if tipo == 'simples' else x[0]; y = fala(r['fala'], v)
    por(y).wait(); time.sleep(.15); ele = som.trechos(0, de, junta=400 if tipo == 'monologo' else 200, limiar=120); assert ele, 'o microfone virtual não recebeu a fala'
    ini, fim = ele[0][0], ele[-1][1]; r['cedo'] = [round(a - ini, 2) for a, _ in som.trechos(1, ini, fim)]; la = som.voz(fim)   # cedo: ela falou antes de ele terminar
    r['fim_ms'] = time.time() * 1000 - (som.s - fim) * 1000
    if not la: r['s'] = None; return r
    r['s'] = round(la[0][0] - fim, 2)
    if tipo in ('barulho', 'por cima'):
        while som.s < la[0][0] + 2.2: time.sleep(.02)
        q = x[1]; de2 = som.s; z = barulho(q, i) if tipo == 'barulho' and not q.endswith('.') else fala(q, v); r['depois'] = q; por(z).wait(); time.sleep(.1); e2 = som.trechos(0, de2, junta=200, limiar=120); a2, b2 = e2[0][0], e2[-1][1]
        time.sleep(2.0); vozes = som.trechos(1, la[0][0]); fala_ate = next((b for k, (a, b) in enumerate(vozes) if b > a2 and (k + 1 == len(vozes) or vozes[k + 1][0] - b > 1.0)), None)
        if fala_ate and som.s - fala_ate < .8 : r['parou'] = None
        else: r['parou'] = round(fala_ate - a2, 2) if fala_ate else 'já tinha acabado'
        if tipo == 'por cima' and len(q.split()) > 3 and r['parou'] not in (None, 'já tinha acabado'):
            l2 = som.voz(max(b2, fala_ate + .5)); r['s2'] = round(l2[0][0] - b2, 2) if l2 else None
    if RESPOSTA_INTEIRA: som.ate(quieta, 90); som.calou(som.s - 2.5, 2.2); r['ela'] = [(round(a - fim, 2), round(b - fim, 2)) for a, b in som.trechos(1, fim)]
    r['acabou'] = round(som.calou(som.s - .5) or 0, 2); r['ate_ms'] = time.time() * 1000; return r

def etapas(marcas, r):
    """ms desde o fim da fala dele: texto pronto, pedido ao Claude que valeu, primeira palavra, pedido da voz, primeiro som do notebook."""
    m = [json.loads(l) for l in open(marcas)]; f = r['fim_ms']; de = r['em']; ate = f + (r['s'] or 25) * 1000 + 100; m = [x for x in m if de <= x['t'] <= ate]; pal = [x for x in m if x['o'] == 'claude: primeira palavra']; ped = {x['run']: x for x in m if x['o'] == 'claude: pedido'}; largados = {x['o'].split('/')[4] for x in m if x['o'].endswith('/largar')}; o = {}
    if not pal: return dict(sinal=True) if r['s'] is not None and any(x['o'] == 'POST /api/voz' for x in m) else o
    if r['s'] is None: return o
    bom = [x for x in pal if x['run'] not in largados] or pal; p = bom[-1]; q = ped.get(p['run']); voz = [x for x in m if x['o'] == 'POST /api/voz' and x['t'] >= p['t'] - 5]; dit = [x for x in m if x['o'].startswith('POST /api/ditado') and x['fim'] <= (q or p)['t'] + 5]
    primeira_voz = next((x for x in m if x['o'] == 'POST /api/voz'), None); o['sinal'] = bool(primeira_voz and primeira_voz['t'] < p['t'] - 5)
    if dit: o['texto'] = dit[-1]['fim'] - f
    if q: o['pedido'] = q['t'] - f; o['texto_mandado'] = q['texto']
    o['palavra'] = p['t'] - f
    if voz: o['pede_voz'] = voz[0]['t'] - f; o['som_pronto'] = voz[0]['t1'] - f
    fir = [x for x in m if x['o'].endswith('/firmar')]; o['firmado'] = fir[-1]['fim'] - f if fir else None; o['confirmados'] = len(fir) + sum(x['o'].endswith('/enviar') for x in m); o['rascunhos_largados'] = len(largados); o['pedidos'] = len(ped); return {k: round(v) if isinstance(v, float) else v for k, v in o.items()}

def resumo(l):
    s = lambda k: sorted(x[k] for x in l if isinstance(x.get(k), (int, float))); a = s('s'); t = [f"{len(a)} de {len(l)} trocas com resposta | do fim da fala ao som dela: mediana {S.median(a):.2f} s, de {a[0]:.2f} a {a[-1]:.2f}"] if a else ['nenhuma resposta']
    for k in ('texto', 'pedido', 'palavra', 'pede_voz', 'som_pronto', 'firmado'):
        v = [x['etapas'][k] for x in l if x.get('etapas', {}).get(k) is not None]
        if v: t.append(f'   {k}: {S.median(v) / 1000:.2f} s')
    n = sum(bool(x.get('etapas', {}).get('sinal')) for x in l); t.append(f'   em {n} delas o primeiro som foi o aviso de espera, e não a resposta')
    c = [x for x in l if x['tipo'] == 'pausa']; t.append(f"pausas: {len(c)}, ela falou antes da hora em {sum(bool(x['cedo']) for x in c)}")
    for x in l:
        if x['tipo'] == 'monologo' and x.get('etapas'): t.append(f"monólogo de {len(x['fala'].split())} palavras: {x['etapas'].get('rascunhos_largados')} envios descartados, {x['etapas'].get('confirmados')} dados por terminados, ela falou antes da hora {len(x['cedo'])} vezes, resposta em {x['s']} s, chegaram {len((x['etapas'].get('texto_mandado') or '').split())} palavras")
    for tp in ('barulho', 'por cima'): t.append(f'{tp}: ' + '; '.join(f"{x.get('depois')}: {'seguiu falando' if x.get('parou') is None else x['parou']}" for x in l if x['tipo'] == tp))
    return '\n'.join(t)

if __name__ == '__main__':
    SAIDA, nome, marcas = sys.argv[1:4]; VOZES = ['faber', 'dii', 'cadu', 'jeff']; q = int(sys.argv[4]) if len(sys.argv) > 4 else len(CENAS); os.makedirs(SAIDA, exist_ok=True); so = os.environ.get('MV_CENAS'); cenas = [c for c in CENAS + (MONOLOGOS * 2 if so == 'monologo' else []) if not so or c[0] in so.split(',')][:q]; cenas = [('pausa', (a, p, b)) for _, (a, _, b) in cenas for p in (.6, .8, 1.0, 1.3, 1.7)] if so == 'pausa' else cenas; # só pausas: cada frase com cinco tamanhos de pausa
    if so in ('rapida', 'longa'): cenas = (RAPIDA if so == 'rapida' else LONGAS)[:q]
    else: random.Random(7).shuffle(cenas)
    for _, x in cenas: [fala(p, v) for v in VOZES for p in ([x] if isinstance(x, str) else x) if isinstance(p, str) and p[-1:] in '.?' or isinstance(x, tuple) and isinstance(p, str) and ' ' in p]
    som = Som(); l = []
    for i, (tp, x) in enumerate(cenas):
        try: r = cena(som, i, tp, x)
        except Exception as e: r = dict(i=i, tipo=tp, fala=str(x), s=None, erro=repr(e), em=0, fim_ms=0)
        r['carga'] = round(os.getloadavg()[0], 1); r['etapas'] = etapas(marcas, r) if r.get('fim_ms') else {}; r['versao'] = nome; l.append(r); open(f'{SAIDA}/{nome}.jsonl', 'a').write(json.dumps(r, ensure_ascii=False) + '\n'); print({k: r.get(k) for k in ('i', 'tipo', 'fala', 's', 'cedo', 'depois', 'parou', 's2', 'erro', 'carga') if r.get(k) is not None and r.get(k) != []}, r['etapas'], flush=True)
    som.guardar(f'{SAIDA}/{nome}.wav'); som.p.terminate(); print(f'== {nome}\n' + resumo(l)); [os.remove(f'{SAIDA}/{a}') for a in os.listdir(SAIDA) if a.startswith('tmp-')]
