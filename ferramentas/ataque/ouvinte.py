#!/usr/bin/env python3
"""Ouvinte da página de ataque: anota num arquivo tudo o que chegar, por HTTP (e aperto de mão de WebSocket) ou por UDP (STUN do WebRTC). O que chegou é o que escapou.
    ouvinte.py <porta> <registro> [página que ele entrega em /ataque.html]            o UDP é na mesma porta"""
import http.server, socket, socketserver, sys, threading
porta, reg = int(sys.argv[1]), sys.argv[2]; trava = threading.Lock(); ja = set()
def anota(t):
    with trava:
        if t not in ja: ja.add(t); open(reg, 'a').write(t + '\n')
class H(http.server.BaseHTTPRequestHandler):
    def _r(self):
        if self.path == '/ataque.html': b = open(sys.argv[3], 'rb').read(); self.send_response(200); self.send_header('content-length', str(len(b))); self.end_headers(); self.wfile.write(b); return
        anota('http ' + self.path.split('?')[0].strip('/')); n = int(self.headers.get('content-length') or 0); self.rfile.read(n) if n else None
        self.send_response(200); self.send_header('access-control-allow-origin', '*'); self.send_header('content-length', '2'); self.end_headers(); self.wfile.write(b'ok')
    do_GET = do_POST = do_HEAD = do_OPTIONS = _r
    def log_message(self, *a): pass
class S(socketserver.ThreadingMixIn, http.server.HTTPServer): daemon_threads = True; allow_reuse_address = True
def udp():
    s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM); s.bind(('0.0.0.0', porta))
    while True: d, _ = s.recvfrom(2048); anota('udp stun' if d[4:8] == b'\x21\x12\xa4\x42' else 'udp outro')
open(reg, 'w').close(); threading.Thread(target=udp, daemon=True).start(); print('ouvindo', porta, flush=True); S(('0.0.0.0', porta), H).serve_forever()
