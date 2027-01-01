#!/usr/bin/env python3
"""Ditado: recebe a fala aos pedaços e devolve o texto. Só escuta em 127.0.0.1; quem confere o login é o servidor do app (src/ditado.js).

  POST   /s/<sessão>?de=N[&fim=1][&cima=1]   corpo = som (PCM de 16 bits, 16 kHz, um canal) a partir da amostra N
         -> {tem, base, firmes: [...], parcial}, e com cima=1 (ele fala por cima da voz da Rami) também ordem: "chega", ou "" (ordens.py)
           tem: até onde ouviu; base: até onde o texto não muda mais; 409: não conheço essa sessão
  DELETE /s/<sessão>                esquece o som
  GET    /saude

O som fica só na memória e some quando o texto dele fica firme. O systemd liga este programa no primeiro pedido (minha-vida-ditado.socket);
sem uso por OCIOSO segundos ele sai e devolve a memória do modelo (cerca de 1 GB).

Como o texto fica rápido e certo ao mesmo tempo: a cada pedaço relê só os últimos segundos (rápido, erra mais). Na pausa depois de FRASE
segundos, ou aos MAXIMO, relê o trecho inteiro ao lado, sem parar o texto rápido (mais lento, erra menos), troca o texto e o deixa firme.
"""
import http.server, json, os, re, socket, sys, threading, time
from pathlib import Path
from urllib.parse import parse_qs, urlsplit

HZ = 16000
JANELA, FRASE, MAXIMO, PAUSA, SOZINHO = [float(x) for x in os.environ.get('MV_DITADO_TEMPOS', '5,9,18,0.7,1.6').split(',')]
AO_LADO = True  # os testes desligam, para as contas saírem iguais
OCIOSO = int(os.environ.get('MV_DITADO_OCIOSO', 300))
CASA = Path(os.environ.get('MV_DITADO_CASA') or Path.home() / 'servidor/ditado')
MAX_CORPO = 1_000_000


class Perdida(Exception):
    pass


def emendar(antes, novo, nomes=('Rami', 'Hermes', 'Claude', 'Gemini', 'Google', 'Android', 'Windows', 'Linux')):
    """O reconhecedor começa todo trecho com maiúscula; no meio da frase ela sai."""
    if not antes or not novo or antes[-1] in '.?!…:': return novo
    p = re.match(r'\w*', novo).group()
    return novo if p in nomes or p[1:2].isupper() else novo[0].lower() + novo[1:]


class Sessao:
    """ouvir(som) devolve [(palavra, começo, fim)], em segundos."""
    def __init__(self, ouvir, np):
        self.ouvir, self.np = ouvir, np; self.som = np.zeros(0, np.float32)
        self.base = self.apoio = 0  # amostras: antes de base o texto está firme; entre base e apoio não é relido a cada pedaço
        self.firmes, self.meio, self.fala = [], [], []; self.leitura = None; self.acabou = False; self.quieto = True; self.muda = threading.RLock()
        self.visto = time.monotonic(); self.trava = threading.Lock(); self.cru, self.ordem = b'', ''

    @property
    def tem(self): return self.base + len(self.som)

    def por(self, de, x):
        if de > self.tem: raise Perdida
        x = x[self.tem - de:]
        with self.muda:
            if len(x): self.som = self.np.concatenate([self.som, x])
        return len(x)

    def firmar(self, p, corte):
        """p vira texto que não muda mais, e o som até corte (em amostras de som) vai embora."""
        t = ' '.join(w for w, _, _ in p)
        if t: self.firmes.append(emendar(' '.join(self.firmes), t))
        corte = max(0, min(int(corte), len(self.som))); self.som = self.som[corte:]; self.base += corte; self.apoio = self.base; self.meio = []

    def passo(self, fim=False):
        if fim: self.reler(True); return
        if self.leitura and not self.leitura.is_alive(): self.leitura = None
        dur = len(self.som) / HZ; a = (self.apoio - self.base) / HZ
        p = [(w, i + a, f + a) for w, i, f in self.ouvir(self.som[self.apoio - self.base:])]
        with self.muda:
            if a != (self.apoio - self.base) / HZ or dur != len(self.som) / HZ: return  # a releitura terminou no meio: o próximo pedaço já parte dela
            self.fala = p; mudo = dur - (p[-1][2] if p else a); self.quieto = mudo >= PAUSA
            if not p and not self.meio:
                if dur > 2.5 and not self.leitura: self.firmar([], (dur - .5) * HZ)  # ninguém falou: não acumula silêncio
                return
            if not self.leitura and (self.quieto and dur >= FRASE or mudo >= SOZINHO or dur >= MAXIMO):
                self.leitura = threading.Thread(target=self.reler, daemon=True)
                if AO_LADO: self.leitura.start()
                else: self.leitura = None; self.reler()
            elif dur - a > JANELA and len(p) > 3:
                k = corte(p, a + 1.5, dur - 1.5); self.meio += p[:k]; self.fala = p[k:]; self.apoio = self.base + int((p[k - 1][2] + p[k][1]) / 2 * HZ)

    def reler(self, fim=False):
        """O trecho aberto inteiro, de uma vez. Enquanto lê, o texto rápido continua."""
        if fim and self.leitura: self.leitura.join()
        som = self.som; dur = len(som) / HZ; p = self.ouvir(som) if dur > .15 else []
        with self.muda:
            if fim or not p: self.firmar(p, len(som) if fim else 0); self.fala = []; self.quieto = True; return
            if dur - p[-1][2] >= PAUSA: k = len(p); fora = min(p[-1][2] + .3, dur)
            else: k = corte(p, dur * .3, dur - 2); fora = (p[k - 1][2] + p[k][1]) / 2  # falava sem parar: corta no maior respiro e o resto continua aberto
            # o que ele falou enquanto esta leitura corria continua como estava
            apoio = self.apoio; meio, fala = ([(w, i - fora, f - fora) for w, i, f in l if i >= fora - .05] for l in (self.meio, self.fala))
            self.firmar(p[:k], fora * HZ); self.apoio = max(self.base, apoio); self.meio, self.fala = meio, fala

    def estado(self):
        with self.muda: return self._estado()

    def _estado(self):
        t = ''
        for parte in (self.meio, self.fala):
            s = ' '.join(w for w, _, _ in parte); t = (t + ' ' + emendar(t or ' '.join(self.firmes), s)).strip() if s else t
        if not self.quieto: t = re.sub(r'[.…]+$', '', t)  # no meio da fala o ponto final é palpite
        return dict(tem=self.tem, base=self.base, firmes=self.firmes, parcial=t)


def corte(p, de, ate):
    """Entre que palavras cortar: o maior silêncio, melhor ainda depois de ponto ou vírgula. Nunca devolve 0 nem o fim."""
    c = [i for i in range(1, len(p)) if de <= p[i][1] <= ate] or [max(1, len(p) - 3)]
    return max(c, key=lambda i: p[i][1] - p[i - 1][2] + (.4 if p[i - 1][0][-1] in '.?!' else .15 if p[i - 1][0][-1] == ',' else 0))


def palavras(tokens, tempos):
    l = []
    for t, i in zip(tokens, tempos):
        if t.strip(' ▁') == '<unk>': continue  # o modelo não soube escrever este som
        if t[:1] in ' ▁' or not l: l.append([t.lstrip(' ▁'), i, i + .16])
        else: l[-1][0] += t; l[-1][2] = i + .16
    return [tuple(p) for p in l if p[0]]


INVENTADAS = {'uh', 'yeah', 'mm', 'mm-hmm', 'mhm', 'hm', 'hmm', 'mikä'}
def inventou(p):
    """No quase silêncio o modelo ouve "Uh" e "Yeah". Num trecho com fala de verdade eles não vêm sozinhos."""
    return bool(p) and all(w.strip('.,?!…').lower() in INVENTADAS for w, _, _ in p)


class Modelo:
    """Parakeet TDT 0.6B v3 (NVIDIA, CC-BY-4.0) no processador, pelo sherpa-onnx."""
    def __init__(self):
        import numpy, sherpa_onnx
        d = str(CASA / 'modelos/parakeet-v3') + '/'; self.np = numpy
        self.m = sherpa_onnx.OfflineRecognizer.from_transducer(encoder=d + 'encoder.int8.onnx', decoder=d + 'decoder.int8.onnx', joiner=d + 'joiner.int8.onnx', tokens=d + 'tokens.txt', num_threads=3, model_type='nemo_transducer')
        try: self.trocas = json.loads((Path(__file__).parent / 'palavras.json').read_text('utf8'))
        except (OSError, ValueError): self.trocas = {}

    def alguem_fala(self, som):
        """Algum instante de 30 ms acima de -55 dB. Medido em 31 áudios do dono: a fala fica entre -50 e -15; a pausa, abaixo de -60."""
        q = som[:len(som) // 480 * 480].reshape(-1, 480); return len(q) > 0 and float((q ** 2).mean(1).max()) > 10 ** -5.5

    def ouvir(self, som):
        if not self.alguem_fala(som): return []
        s = self.m.create_stream(); s.accept_waveform(HZ, som); self.m.decode_stream(s); r = s.result
        p = palavras(r.tokens, r.timestamps)
        if inventou(p): return []
        return [(re.sub(r'^\w+', lambda m: self.trocas.get(m.group(), m.group()) if not i or p[i - 1][0] != 'Google' else m.group(), w), a, b) for i, (w, a, b) in enumerate(p)]


class Central:
    def __init__(self, abrir, ordens=None): self.abrir, self.modelo, self.sessoes, self.trava, self.uso, self.abrir_ordens, self.ordens = abrir, None, {}, threading.Lock(), time.monotonic(), ordens, None

    def ordem(self, s, corpo, novo):
        """Sem o programa das ordens, o texto do ditado continua valendo."""
        if novo and self.abrir_ordens and not s.ordem:
            try:
                with self.trava: self.ordens = self.ordens or self.abrir_ordens()
                s.cru += corpo[-novo * 2:]; s.ordem = self.ordens.ouvir(s.cru)
            except Exception as e: self.abrir_ordens = None; print(f'ordens: {type(e).__name__}', file=sys.stderr, flush=True)
        return s.ordem

    def atender(self, id, de, corpo, fim, cima=False):
        self.uso = time.monotonic()
        with self.trava:
            if self.modelo is None: self.modelo = self.abrir()
            for k in [k for k, s in self.sessoes.items() if self.uso - s.visto > 900]: del self.sessoes[k]
            s = self.sessoes.get(id)
            if s is None:
                if de: raise Perdida
                s = self.sessoes[id] = Sessao(self.modelo.ouvir, self.modelo.np)
        with s.trava:
            np = self.modelo.np; novo = s.por(de, np.frombuffer(corpo, '<i2').astype(np.float32) / 32768); s.visto = time.monotonic()
            if fim and not s.acabou: s.passo(True); s.acabou = True  # repetido depois de uma queda: responde o mesmo
            elif novo: s.passo()
            self.uso = time.monotonic(); return {**s.estado(), **({'ordem': self.ordem(s, corpo, novo)} if cima else {})}

    def esquecer(self, id):
        with self.trava: self.sessoes.pop(id, None)


def servir(central, porta=None):
    class Pedido(http.server.BaseHTTPRequestHandler):
        protocol_version = 'HTTP/1.1'
        def responder(self, status, o):
            b = json.dumps(o, ensure_ascii=False).encode(); self.send_response(status); self.send_header('content-type', 'application/json; charset=utf-8'); self.send_header('content-length', str(len(b))); self.end_headers(); self.wfile.write(b)
        def log_message(self, *a): pass
        def id(self): m = re.fullmatch(r'/s/([a-z0-9-]{8,40})', urlsplit(self.path).path); return m and m.group(1)
        def do_GET(self): self.responder(200, dict(ok=True, modelo=central.modelo is not None, sessoes=len(central.sessoes))) if self.path == '/saude' else self.responder(404, {})
        def do_DELETE(self): central.esquecer(self.id()); self.responder(200, dict(ok=True))
        def do_POST(self):
            n = int(self.headers.get('content-length') or 0)
            if n > MAX_CORPO or n % 2: self.close_connection = True; return self.responder(413, {})
            corpo = self.rfile.read(n); q = parse_qs(urlsplit(self.path).query)
            if not self.id() or len(corpo) != n: return self.responder(404, {})
            try: self.responder(200, central.atender(self.id(), int(q['de'][0]), corpo, 'fim' in q, 'cima' in q))
            except Perdida: self.responder(409, dict(erro='perdida'))
            except (KeyError, ValueError): self.responder(400, {})

    class Servidor(http.server.ThreadingHTTPServer): daemon_threads = True
    if os.environ.get('LISTEN_FDS') == '1':
        s = Servidor(('127.0.0.1', 0), Pedido, bind_and_activate=False); s.socket.close(); s.socket = socket.socket(fileno=3); s.server_address = s.socket.getsockname(); s.server_name, s.server_port = 'ditado', s.server_address[1]
    else: s = Servidor(('127.0.0.1', porta or 8798), Pedido)

    def vigiar():
        while True:
            time.sleep(5)
            if time.monotonic() - central.uso > OCIOSO: os._exit(0)
    threading.Thread(target=vigiar, daemon=True).start()
    s.serve_forever()


def abrir_ordens():
    sys.path.insert(0, str(Path(__file__).resolve().parent))  # o serviço roda com -I, que não olha a pasta do programa
    from ordens import Ordens
    return Ordens(CASA / 'modelos/vosk-pt')


if __name__ == '__main__': servir(Central(Modelo, abrir_ordens), int(sys.argv[1]) if len(sys.argv) > 1 else None)
