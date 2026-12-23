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
unittest.main(verbosity=0)
