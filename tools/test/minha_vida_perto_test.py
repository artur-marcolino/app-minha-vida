"""O comando da Rami fala direto com o servidor quando ele está nesta máquina. Rodar: python3 -I tools/test/minha_vida_perto_test.py"""
import http.server, importlib.util, os, pathlib, tempfile, threading, unittest

os.environ.pop("MINHA_VIDA_URL", None)
CASA = tempfile.mkdtemp()
os.environ["HERMES_HOME"] = CASA
pathlib.Path(CASA, ".env").write_text("MINHA_VIDA_URL=https://minha-vida.minha-vida-app.workers.dev\nMINHA_VIDA_AGENT_TOKEN=t\n")
spec = importlib.util.spec_from_file_location("mv", pathlib.Path(__file__).parents[2] / "servidor/rami/minha_vida.py")
mv = importlib.util.module_from_spec(spec)
spec.loader.exec_module(mv)


class Sv(http.server.BaseHTTPRequestHandler):
    saude, vistos = b"", []

    def do_GET(self):
        Sv.vistos.append((self.path, self.headers.get("authorization")))
        b = Sv.saude if self.path == "/saude" else b'{"de":"casa"}'
        self.send_response(200); self.send_header("content-length", str(len(b))); self.end_headers(); self.wfile.write(b)

    def log_message(self, *a): pass


class Perto(unittest.TestCase):
    def setUp(self):
        mv.perto.cache_clear(); Sv.vistos.clear(); os.environ.pop("MINHA_VIDA_PUBLICO", None)
        self.s = http.server.ThreadingHTTPServer(("127.0.0.1", 0), Sv); threading.Thread(target=self.s.serve_forever, daemon=True).start()
        mv.DIRETO = f"http://127.0.0.1:{self.s.server_port}"; Sv.saude = b'{"ok":true,"versao":"3e945536eb"}'

    def tearDown(self): self.s.shutdown(); self.s.server_close()

    def test_direto(self):
        self.assertEqual(mv.chamar("GET", "/x"), {"de": "casa"}); mv.chamar("GET", "/y")
        self.assertEqual([p for p, _ in Sv.vistos], ["/saude", "/api/agente/x", "/api/agente/y"])
        self.assertIsNone(Sv.vistos[0][1], "a chave só vai depois de conferir quem atende")

    def test_outro_programa_na_porta(self):
        Sv.saude = b'{"ok":true}'; self.assertEqual(mv.cfg()[0], mv.PUBLICO)

    def test_servidor_parado(self):
        self.s.shutdown(); self.s.server_close(); self.assertEqual(mv.cfg()[0], mv.PUBLICO); self.setUp()

    def test_escolha_de_quem_chama(self):
        os.environ["MINHA_VIDA_PUBLICO"] = "1"; self.assertEqual(mv.cfg()[0], mv.PUBLICO); del os.environ["MINHA_VIDA_PUBLICO"]
        self.assertEqual(mv.perto("http://127.0.0.1:8790"), "http://127.0.0.1:8790"); self.assertEqual(Sv.vistos, [])


unittest.main()
