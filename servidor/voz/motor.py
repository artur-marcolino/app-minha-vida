#!/usr/bin/env python3
"""Voz da Rami: recebe uma frase e devolve o som, em fluxo. Só o próprio usuário abre a porta (um soquete em /run/user); quem confere o login é o servidor do app (src/voz.js).

  POST /falar    {"texto": "...", "ritmo": 1.0}  ->  PCM de 16 bits, 24 kHz, um canal, aos pedaços: cada oração sai assim que fica pronta
  POST /acordar  carrega o modelo, para a primeira frase não esperar por isso
  GET  /saude

O texto não é guardado nem escrito no registro, e este programa não abre rede nenhuma (minha-vida-voz.service proíbe). O systemd o liga no primeiro pedido; sem uso por OCIOSO segundos
ele sai e devolve a memória.

Voz: tiny-voca-ptbr, de SemFence (Gustavo Toledo), CC BY 4.0, https://huggingface.co/semfence/tiny-voca-ptbr. O modelo não foi alterado: só o ritmo, o tom e a entonação são escolhidos aqui.
A troca de texto por fonemas é do dizione-ptbr, da mesma SemFence (Apache-2.0; o léxico, CC BY 4.0). A montagem dos símbolos segue tiny_voca/text.py (Apache-2.0)."""
import http.server, json, os, re, socket, sys, threading, time
from pathlib import Path

HZ = 24000
RITMO, TOM, FAIXA = 1.18, 1.2 * .0578, 1.25     # a "Voz 1" que o Artur escolheu em 31/12/2026: a voz F_s4, animada
RESPIRO = .13                                    # s de silêncio entre uma oração e a outra, além da ponta de cada uma
OCIOSO = int(os.environ.get('MV_VOZ_OCIOSO', 600))
CASA = Path(os.environ.get('MV_VOZ_CASA') or Path.home() / 'servidor/voz')
MAX_TEXTO, MAX_ORACAO = 2000, 240                # o modelo lê até 512 símbolos por vez

UNIDADES = {'kg': 'quilos', 'g': 'gramas', 'mg': 'miligramas', 'km': 'quilômetros', 'm': 'metros', 'cm': 'centímetros', 'mm': 'milímetros', 'l': 'litros', 'ml': 'mililitros', 'gb': 'gigas', 'mb': 'megas', 'tb': 'teras', 'kb': 'kilobytes',
            'min': 'minutos', 's': 'segundos', 'seg': 'segundos', 'ms': 'milissegundos', 'km/h': 'quilômetros por hora', '°c': 'graus', '°': 'graus', 'm²': 'metros quadrados'}
UM_SO = {'gigas': 'giga', 'megas': 'mega', 'teras': 'tera', 'quilômetros por hora': 'quilômetro por hora', 'metros quadrados': 'metro quadrado'}
_UNIDADE = re.compile(r'(?<![\w.,])(\d[\d.]*(?:,\d+)?)\s?(' + '|'.join(sorted(map(re.escape, UNIDADES), key=len, reverse=True)) + r')(?![\w/²])', re.I)
_SINAIS = [(re.compile(r'\bUS\$\s?(\d[\d.]*(?:,\d+)?)'), r'\1 dólares'), (re.compile(r'\s&\s'), ' e '), (re.compile(r'(?<=\d)\s?[x×]\s?(?=\d)'), ' por '), (re.compile(r'(?<=\d)\s*\+\s*(?=\d)'), ' mais '), (re.compile(r'\s=\s'), ' igual a '), (re.compile(r'\bnº\s?', re.I), 'número '),
           (re.compile(r'(?<!\S)-(?=\d)'), 'menos '), (re.compile(r'(?<=\d)[-–](?=\d)'), ' a '), (re.compile(r'\s[-–—]\s'), ', '), (re.compile(r'\be/ou\b', re.I), 'e ou'), (re.compile(r'(?<=\w)/(?=[^\W\d])'), ' ou ')]
# Palavras de fora, escritas do jeito que se fala: o conversor lê tudo pelas regras do português
PALAVRAS = {'python': 'páiton', 'whatsapp': 'uótzap', 'e-mail': 'imêiu', 'email': 'imêiu', 'e-mails': 'imêius', 'emails': 'imêius', 'site': 'sáiti', 'sites': 'sáitis', 'wi-fi': 'uái fái', 'wifi': 'uái fái', 'google': 'gúgou', 'chrome': 'crôumi',
            'windows': 'uíndous', 'android': 'andróid', 'linux': 'línucs', 'notebook': 'nôtibúqui', 'online': 'onláini', 'offline': 'ófiláini', 'youtube': 'iutúbi', 'claude': 'clódi', 'gemini': 'gêminai', 'hermes': 'érmes', 'backup': 'bécápi', 'feedback': 'fidibéqui',
            'login': 'loguín', 'link': 'línqui', 'links': 'línquis', 'pix': 'pícs', 'streaming': 'istrímin', 'download': 'daunlôudi', 'spotify': 'espótifai', 'uber': 'úber', 'ifood': 'aifúdi', 'commit': 'comíti', 'deploy': 'diplói'}
_PALAVRA = re.compile(r'(?<![\w-])(' + '|'.join(sorted(map(re.escape, PALAVRAS), key=len, reverse=True)) + r')(?![\w-])', re.I)


def escrever_por_extenso(t):
    """O que o conversor de texto em fonemas não sabe ler: unidades, sinais e intervalos."""
    def unidade(m):
        u = UNIDADES[m[2].lower()]
        if m[1] == '1': u = UM_SO.get(u, u[:-1] if u.endswith('s') else u)
        return f'{m[1]} {u}'
    t = _UNIDADE.sub(unidade, t)
    t = _PALAVRA.sub(lambda m: PALAVRAS[m[1].lower()], t)
    for r, x in _SINAIS: t = r.sub(x, t)
    return re.sub(r'(?<=[^\W\d])-(?=[^\W\d])', ' ', t)        # "segunda-feira": o hífen viraria uma pausa


_FIM = re.compile(r'(?<=[.!?…])["”’)]*\s+|\n+')
_ABREVIADO = re.compile(r'(?:^|[\s(])(?:dr|dra|sr|sra|srta|prof|profa|av|tel|obs|pág|ex)\.$', re.I)


def oracoes(texto):
    """O modelo lê uma frase por vez, com pontuação no fim: sem ela, a última palavra sai cortada."""
    t = escrever_por_extenso(texto); l, de = [], 0
    for m in _FIM.finditer(t):
        if '\n' in m.group() or not _ABREVIADO.search(t[de:m.start()]): l.append(t[de:m.end()]); de = m.end()
    l.append(t[de:]); saida = []
    for x in (' '.join(x.split()) for x in l):
        while len(x) > MAX_ORACAO:                       # comprida demais: corta na última vírgula que couber, ou no último espaço
            k = max(x.rfind(c, 40, MAX_ORACAO) for c in ',;:') + 1 or x.rfind(' ', 40, MAX_ORACAO) + 1 or MAX_ORACAO
            saida.append(x[:k].strip()); x = x[k:].strip()
        if x: saida.append(x)
    return [x if re.search(r'[.!?…,;:]["”’)]*$', x) else x + '.' for x in saida if re.search(r'\w', x)]


class Modelo:
    def __init__(self):
        import dizione_ptbr, dizione_ptbr.symbols as s, numpy, onnxruntime as ort
        o = ort.SessionOptions(); o.intra_op_num_threads = 2; o.add_session_config_entry('session.intra_op.allow_spinning', '0')   # sem isto os fios ficam girando à toa e atrasam o reconhecedor
        self.np, self.pecas = numpy, dizione_ptbr.engine.pieces; self.id = {x: i for i, x in enumerate(s.SYMBOLS)}; self.fones = set(s.PHONES)
        self.m = ort.InferenceSession(str(CASA / 'modelos/tiny-voca-ptbr.onnx'), o, providers=['CPUExecutionProvider']); self.trava = threading.Lock(); self.dizer('Oi.', 1)

    def simbolos(self, texto):
        """[(símbolo, tônica)], ou [] se não há o que dizer. Mesma regra de tiny_voca.text.tokenize."""
        l = [('<bos>', 0)]
        for ponto, v in self.pecas(texto):
            if ponto:
                if l[-1][0] != v: l.append((v, 0))
                continue
            for palavra in v:
                if l[-1][0] in self.fones or l[-1][0] == '<unk>': l.append(('<sp>', 0))
                l += [(f if f in self.fones else '<unk>', t) for f, t in palavra]
        return l + [('<eos>', 0)] if any(x in self.fones for x, _ in l) else []

    def dizer(self, texto, ritmo):
        np, l = self.np, self.simbolos(texto)
        if not l: return b''
        def um(v): return np.array([v], np.float32)
        def ids(v): return np.array([v[:512]], np.int64)
        if len(l) > 512: l = l[:511] + l[-1:]
        with self.trava: x = self.m.run(None, {'tokens': ids([self.id[a] for a, _ in l]), 'stress': ids([b for _, b in l]), 'voice': np.array([0], np.int64), 'speed': um(RITMO * ritmo), 'pitch_shift': um(TOM), 'pitch_range': um(FAIXA)})[0][0]
        f = np.flatnonzero(np.abs(x) > .012)
        if not len(f): return b''
        x = x[max(0, f[0] - int(.02 * HZ)):f[-1] + int(.09 * HZ)]
        return (x / max(.05, float(np.abs(x).max())) * .75 * 32767).astype('<i2').tobytes()   # todas as frases no mesmo volume


class Central:
    def __init__(self, abrir): self.abrir, self._m, self.trava, self.uso, self.agora = abrir, None, threading.Lock(), time.monotonic(), 0
    def modelo(self):
        with self.trava:
            if self._m is None: self._m = self.abrir()
            return self._m
    def falar(self, texto, ritmo):
        m, silencio = self.modelo(), bytes(int(RESPIRO * HZ) * 2)
        for o in oracoes(texto):
            self.uso = time.monotonic(); som = m.dizer(o, ritmo)
            if som: yield som + silencio


def servir(central, caminho=None):
    class Pedido(http.server.BaseHTTPRequestHandler):
        protocol_version, timeout = 'HTTP/1.1', 30
        def responder(self, status, o):
            b = json.dumps(o).encode(); self.send_response(status); self.send_header('content-type', 'application/json'); self.send_header('content-length', str(len(b))); self.end_headers(); self.wfile.write(b)
        def log_message(self, *a): pass
        def address_string(self): return 'app'
        def do_GET(self): self.responder(200, dict(ok=True, modelo=central._m is not None)) if self.path == '/saude' else self.responder(404, {})
        def do_POST(self):
            n = int(self.headers.get('content-length') or 0)
            if n > MAX_TEXTO * 6: self.close_connection = True; return self.responder(413, {})
            corpo = self.rfile.read(n)
            if self.path == '/acordar': central.uso = time.monotonic(); central.modelo(); return self.responder(200, dict(ok=True))
            if self.path != '/falar': return self.responder(404, {})
            try: p = json.loads(corpo); texto, ritmo = p['texto'], float(p.get('ritmo', 1)); assert isinstance(texto, str) and 0 < len(texto) <= MAX_TEXTO and .5 <= ritmo <= 2
            except (ValueError, KeyError, TypeError, AssertionError): return self.responder(400, {})
            central.agora += 1
            try:
                l = central.falar(texto, ritmo); som = next(l, b'')          # a primeira oração antes do cabeçalho: se o modelo falhar, a resposta é um erro, e não um som vazio
                self.send_response(200); self.send_header('content-type', f'audio/L16;rate={HZ};channels=1'); self.send_header('transfer-encoding', 'chunked'); self.end_headers()
                while som: self.wfile.write(b'%x\r\n' % len(som) + som + b'\r\n'); self.wfile.flush(); som = next(l, b'')
                self.wfile.write(b'0\r\n\r\n')
            except (BrokenPipeError, ConnectionResetError, TimeoutError): self.close_connection = True   # ele calou a Rami: não gera o resto
            finally: central.agora -= 1; central.uso = time.monotonic()

    class Servidor(http.server.ThreadingHTTPServer):
        daemon_threads, address_family = True, socket.AF_UNIX
        def server_bind(self): self.socket.bind(self.server_address); self.server_name, self.server_port = 'voz', 0
        def get_request(self): return self.socket.accept()[0], ('app', 0)
        def handle_error(self, *a):                      # quem pediu foi embora no meio: normal. O resto fica no registro, sem o texto
            e = sys.exc_info()[1]
            if not isinstance(e, (ConnectionError, TimeoutError)): print(f'erro: {type(e).__name__}', file=sys.stderr, flush=True)
    if os.environ.get('LISTEN_FDS') == '1':
        s = Servidor('', Pedido, bind_and_activate=False); s.socket.close(); s.socket = socket.socket(fileno=3)
    else: Path(caminho).unlink(missing_ok=True); s = Servidor(caminho, Pedido)

    def vigiar():
        while True:
            time.sleep(5)
            if not central.agora and time.monotonic() - central.uso > OCIOSO: os._exit(0)
    threading.Thread(target=vigiar, daemon=True).start()
    s.serve_forever()


if __name__ == '__main__': servir(Central(Modelo), sys.argv[1] if len(sys.argv) > 1 else None)
