"""Só para provas: o motor do ditado desta oficina sem carregar outra vez o modelo de 1 GB. O texto vem do serviço que está no ar (127.0.0.1:8798, que não guarda o som); as ordens curtas, do código daqui.
~/Documentos/plantao/voz-fluida/.venv/bin/python ferramentas/voz/ordens-ao-lado.py 8794 <pasta do vosk-pt>"""
import http.client, http.server, json, pathlib, sys
from urllib.parse import parse_qs, urlsplit
sys.path.insert(0, str(pathlib.Path(__file__).resolve().parents[2] / 'servidor/ditado')); from ordens import Ordens
O, cru, ditas = Ordens(sys.argv[2]), {}, {}
class P(http.server.BaseHTTPRequestHandler):
    protocol_version = 'HTTP/1.1'
    def log_message(self, *a): pass
    def leva(self):
        u = urlsplit(self.path); q = parse_qs(u.query); b = self.rfile.read(int(self.headers.get('content-length') or 0)); k = http.client.HTTPConnection('127.0.0.1', 8798, timeout=60)
        k.request(self.command, self.path.replace('&cima=1', ''), b or None); r = k.getresponse(); t = r.read()
        if 'cima' in q and r.status == 200:
            de = int(q['de'][0]) * 2; s = cru.get(u.path, b''); novo = b[max(0, len(s) - de):]; cru[u.path] = s + novo
            if novo and not ditas.get(u.path): ditas[u.path] = O.ouvir(cru[u.path])
            t = json.dumps({**json.loads(t), 'ordem': ditas.get(u.path, '')}).encode()
        if self.command == 'DELETE': cru.pop(u.path, None); ditas.pop(u.path, None)
        self.send_response(r.status); self.send_header('content-type', 'application/json'); self.send_header('content-length', str(len(t))); self.end_headers(); self.wfile.write(t)
    do_GET = do_POST = do_DELETE = leva
http.server.ThreadingHTTPServer(('127.0.0.1', int(sys.argv[1])), P).serve_forever()
