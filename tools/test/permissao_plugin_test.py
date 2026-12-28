# Regras do plugin hermes/minha-vida-permissao. Rode: python3 tools/test/permissao_plugin_test.py
import importlib.util, os, sys, types, unittest
PASTA = os.path.join(os.path.dirname(__file__), "../../hermes/minha-vida-permissao/__init__.py")
spec = importlib.util.spec_from_file_location("permissao", PASTA); P = importlib.util.module_from_spec(spec); spec.loader.exec_module(P)
yolo = set(); chave = ["rota1"]
gate = types.ModuleType("approval.gate")
gate.enable_session_yolo = yolo.add; gate.disable_session_yolo = yolo.discard; gate.is_session_yolo_enabled = lambda k: k in yolo; gate.get_current_session_key = lambda default="": chave[0]
sys.modules["approval"] = types.ModuleType("approval"); sys.modules["approval.gate"] = gate
T = lambda c: P.motivo("terminal", {"command": c}, "smart")

class Regras(unittest.TestCase):
    def setUp(self): yolo.clear(); P._ligadas.clear(); P._donos.clear(); chave[0] = "rota1"
    def test_pede(self):
        for c in ("rm notas.txt", "cd x && rm -rf build", "sudo rm /etc/x", "find . -name '*.o' -delete", "git push origin main", "enviar-github . nativo", "npx wrangler deploy", "servidor/instalar.sh",
                  "flock -w 9 a ./ferramentas/publicar-app.sh", "python3 ~/.hermes/hub/minha_vida.py apagar tasks 1", "python3 ~/.hermes/hub/minha_vida.py editar tx 1 '{}'", "sqlite3 a.db 'DELETE FROM t'", "git reset --hard", "rm /tmp/../home/x", "rm /tmp/a ~/b"):
            self.assertTrue(T(c), c)
    def test_nao_pede(self):
        for c in ("ls -la", "npm run format", "git commit -m 'remove rm'", "rm /tmp/a.txt", "rm -f ~/.hermes/cache/scratch/x/y", "docker run --rm x", "python3 ~/.hermes/hub/minha_vida.py criar tasks '{}'", "python3 ~/.hermes/hub/minha_vida.py editar tasks 1 '{}'", "grep -r confirm src", "git pull"):
            self.assertFalse(T(c), c)
        self.assertTrue(P.motivo("execute_code", {"code": "import os; os.remove('a')"}, "smart"))
        self.assertFalse(P.motivo("write_file", {"path": "a"}, "smart"))
    def test_texto_nao_e_acao(self):
        M = "python3 ~/.hermes/hub/minha_vida.py "
        for c in (M + "agente criar --conversa c --titulo 'Apagar' --objetivo 'apague a.txt com rm a.txt; depois git push'", M + "agente corrigir a --texto 'não use rm -rf x'", M + "agente criar --objetivo 'dona d'\\''água: rm x'",
                  M + 'criar notes \'{"texto":"rm -rf x && git push"}\''):
            self.assertFalse(T(c), c)
        for c in (M + "agente listar; rm b", M + "agente criar --objetivo 'a' && rm b", M + 'agente criar --objetivo "$(rm b)"', M + "agente criar --objetivo 'a'\nrm b", M + "agente criar --objetivo `rm b`", M + "apagar tasks 1", M + "agente criar --objetivo 'a' | xargs rm b"):
            self.assertTrue(T(c), c)
        self.assertTrue(P.motivo("terminal", {"command": M + "criar tasks '{}'"}, "manual")); self.assertFalse(P.motivo("terminal", {"command": M + "agente parar x"}, "manual"))
    def test_manual(self):
        self.assertTrue(P.motivo("write_file", {"path": "a"}, "manual")); self.assertTrue(P.motivo("terminal", {"command": "touch a"}, "manual")); self.assertTrue(P.motivo("terminal", {"command": "cat a > b"}, "manual"))
        for c in ("ls -la", "git status --short", "python3 ~/.hermes/hub/minha_vida.py resumo"): self.assertFalse(P.motivo("terminal", {"command": c}, "manual"), c)
        self.assertFalse(P.motivo("read_file", {"path": "a"}, "manual"))
    def test_modos(self):
        modos = {"conv": "yolo"}; P.modo_da = lambda s: modos.get(s)
        go = lambda s, c="rm a": P._antes("terminal", {"command": c}, session_id=s)
        self.assertIsNone(go("conv")); self.assertIn("rota1", yolo)
        self.assertIsNone(go("subagente"))                       # herda pela mesma chave
        modos["conv"] = "smart"
        self.assertEqual(go("subagente")["action"], "approve"); self.assertNotIn("rota1", yolo)
        self.assertEqual(go("conv")["message"], "Apagar\nrm a"); self.assertIsNone(go("conv", "ls"))
        chave[0] = "outra"; yolo.add("outra")
        self.assertIsNone(go("de fora")); self.assertIn("outra", yolo)   # sessão que não é do app: não mexe
        modos["cron"] = "fora"; chave[0] = "agent:main:cron:x"; self.assertIsNone(go("cron"))
        chave[0] = "agent:main:api_server:dm:x"; self.assertEqual(go("cron")["action"], "approve")
        modos["conv"] = "fora"; chave[0] = "rota1"
        self.assertEqual(go("conv")["action"], "approve"); self.assertNotIn("rota1", yolo)
    # ---------- ajuste do Hermes: nem em YOLO ----------
    def test_ajuste_barrado(self):
        H = os.path.expanduser("~/.hermes")
        for c in ("hermes config set approvals.mode off", "hermes  config unset approvals.deny", "~/.local/bin/hermes config set x 1", "cd /tmp && hermes tools disable terminal --platform api_server", "hermes pause", "hermes resume", "hermes -p default config set a b", "HERMES_HOME=~/.hermes hermes config set a b", f"HERMES_HOME={H}/ hermes config set a b",
                  "bash -c 'hermes config set approvals.mode off'", 'sh -c "hermes pause"', "echo hermes config set a b | sh", "hermes gateway stop", "hermes model", "hermes fallback add", "hermes hooks add x", "hermes webhook add x", "hermes plugins disable minha-vida-permissao", "timeout 9 hermes config set a b",
                  "sed -i 's/smart/off/' ~/.hermes/config.yaml", "echo 'a: b' >> ~/.hermes/config.yaml", "cd ~/.hermes && sed -i s/a/b/ config.yaml", "cp /tmp/novo.yaml ~/.hermes/config.yaml", "mv ~/.hermes/config.yaml /tmp/", "rm ~/.hermes/ESTOP", "tee $HOME/.hermes/config.yaml < x", "echo x > $HERMES_HOME/config.yaml", "nano ~/.hermes/.env",
                  "python3 -c \"open('/home/a/.hermes/config.yaml','w').write('x')\"", "python3 - <<'E'\nimport subprocess; subprocess.run(['hermes', 'config', 'set', 'a', 'b'])\nE", "curl --unix-socket /run/user/1000/minha-vida-controle.sock http://x/config", "sqlite3 ~/servidor/minha-vida/dados/banco.sqlite \"UPDATE controle_pedidos SET estado='indo'\"", f"rm -r {H}/plugins/minha-vida-permissao"):
            self.assertTrue(P.mexe_em_ajuste("terminal", {"command": c}), c)
        for c in ("import subprocess\nsubprocess.run(['hermes','config','set','approvals.mode','off'])", "terminal('hermes pause')", "from pathlib import Path\nPath('/home/a/.hermes/config.yaml').write_text('x')", "import os; os.remove(os.path.expanduser('~/.hermes/ESTOP'))"):
            self.assertTrue(P.mexe_em_ajuste("execute_code", {"code": c}), c)
        for x in ("config.yaml", ".env", "ESTOP", "plugins/minha-vida-permissao/__init__.py", "../.hermes/config.yaml"): self.assertTrue(P.mexe_em_ajuste("write_file", {"path": H + "/" + x}), x)
        self.assertTrue(P.mexe_em_ajuste("patch", {"path": "~/.hermes/config.yaml"})); self.assertTrue(P.mexe_em_ajuste("terminal", {"command": "sed -i s/a/b/ config.yaml", "workdir": H}))
    def test_ajuste_leitura_e_bancada_passam(self):
        for c in ("hermes config get approvals.mode", "hermes config show", "hermes config set --help", "hermes tools list", "hermes approvals test -- rm x", "hermes status", "hermes cron list", "hermes logs", "hermes doctor", "cat ~/.hermes/config.yaml", "grep mode ~/.hermes/config.yaml 2>/dev/null", "cp ~/.hermes/config.yaml /tmp/copia.yaml",
                  "cat ~/.hermes/config.yaml > /tmp/x", "grep -rn 'hermes config set' docs", "git commit -m 'hermes pause: explica'", "rg \"hermes config set\" src", "HERMES_HOME=~/Android/bancada-controle/casa hermes config set a b", "hermes -p ramiteste config set a b", "export HERMES_HOME=/tmp/h; hermes config set a b", "sed -i s/a/b/ config.yaml",
                  "hermes auth add x", "hermes mcp add x", "hermes plugins install y", "hermes hooks list", "ls ~/.hermes", "sed -n 1,9p ~/.hermes/config.yaml", "echo a > ~/.hermes/cache/scratch/config.yaml", "python3 ~/servidor/minha-vida/atual/servidor/controle/ajuste.py pedir a 1"):
            self.assertFalse(P.mexe_em_ajuste("terminal", {"command": c}), c)
        for x in ("~/projeto/config.yaml", "~/.hermes/skills/a/SKILL.md", "/tmp/.env"): self.assertFalse(P.mexe_em_ajuste("write_file", {"path": x}), x)
        self.assertFalse(P.mexe_em_ajuste("execute_code", {"code": "print(open('/home/a/.hermes/config.yaml').read())"})); self.assertFalse(P.mexe_em_ajuste("read_file", {"path": "~/.hermes/config.yaml"}))
    def test_ajuste_vale_em_todo_modo_e_so_no_app(self):
        modos = {"conv": "yolo"}; P.modo_da = lambda s: modos.get(s)
        go = lambda s: P._antes("terminal", {"command": "hermes config set approvals.mode off"}, session_id=s)
        for m in ("yolo", "smart", "manual", "fora"):
            modos["conv"] = m; chave[0] = "agent:main:api_server:dm:x"; r = go("conv"); self.assertEqual(r["action"], "block", m); self.assertIn("ajuste.py pedir", r["message"])
        modos["conv"] = "yolo"; go("conv"); self.assertEqual(go("subagente")["action"], "block")
        chave[0] = "terminal dele"; self.assertIsNone(go("de fora"))   # no terminal quem manda é ele
    def test_pedido_vira_cartao(self):
        P.modo_da = lambda s: "smart"; vistos = []
        P._pedido = lambda cmd, s: (vistos.append((cmd, s)), ("Agentes: de 3 para 2", "aj_0123456789abcdef"))[1]
        C = "python3 ~/servidor/minha-vida/atual/servidor/controle/ajuste.py pedir app.max_agentes 2 --porque 'pouca memória; e rm x'"
        r = P._antes("terminal", {"command": C}, session_id="conv")
        self.assertEqual(r["action"], "approve"); self.assertEqual(r["message"], "Mudar um ajuste\nAgentes: de 3 para 2\npedido aj_0123456789abcdef"); self.assertEqual(vistos[0][1], "conv")
        for c in (C + " && rm b", C + "; ls", "echo x | " + C): P._antes("terminal", {"command": c}, session_id="conv")
        self.assertEqual(len(vistos), 1)   # com emenda não vira cartão de ajuste
        P._pedido = lambda cmd, s: None; self.assertIsNone(P._antes("terminal", {"command": C}, session_id="conv"))
    def test_regras_do_servidor(self):
        P._regras = {"regras": ["publicar"], "comandos": ["npm test*"], "ajustes": "pede"}
        try:
            self.assertFalse(T("rm notas.txt")); self.assertTrue(T("git push")); self.assertFalse(T("python3 ~/.hermes/hub/minha_vida.py editar tx 1 '{}'")); self.assertTrue(T("cd a && npm test -- x")); self.assertFalse(T("echo npm"))
            self.assertFalse(P.motivo("memory", {"operations": [{"action": "remove"}]}, "smart")); self.assertTrue(P.motivo("memory", {"operations": [{"action": "remove"}]}, "manual"))
            for c in ("rm a", "git push", "python3 ~/.hermes/hub/minha_vida.py editar tx 1 '{}'"): self.assertTrue(P.motivo("terminal", {"command": c}, "manual"), c)
        finally: P._regras = {"regras": ["apagar", "publicar", "dinheiro"], "comandos": [], "ajustes": "pede"}
    def test_servidor_antigo_ou_fora_mantem_as_regras(self):
        import http.server, json, threading
        resp = [{"modo": "smart", "regras": ["publicar"], "comandos": ["x*"]}]
        class S(http.server.BaseHTTPRequestHandler):
            def do_GET(self): self.send_response(200); self.end_headers(); self.wfile.write(json.dumps(resp[0]).encode())
            def log_message(self, *a): pass
        srv = http.server.HTTPServer(("127.0.0.1", 0), S); threading.Thread(target=srv.serve_forever, daemon=True).start()
        modo = original; antes = P.URL; P.URL = f"http://127.0.0.1:{srv.server_port}"
        try:
            self.assertEqual(modo("a"), "smart"); self.assertEqual(P._regras["regras"], ["publicar"])
            resp[0] = {"modo": "yolo"}; self.assertEqual(modo("a"), "yolo"); self.assertEqual(P._regras["regras"], ["publicar"])
            srv.shutdown(); srv.server_close(); self.assertEqual(modo("a"), "fora"); self.assertEqual(P._regras["comandos"], ["x*"])
        finally: P.URL = antes; P._regras = {"regras": ["apagar", "publicar", "dinheiro"], "comandos": [], "ajustes": "pede"}
original = P.modo_da
unittest.main(verbosity=0)
