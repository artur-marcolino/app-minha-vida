# Conta ao app Minha Vida o que as IAs estão fazendo fora do chat (a Constelação da Estela).
# Roda a cada minuto pela tarefa agendada "Hermes Hub Orquestra". Só usa a biblioteca padrão do Python.
#   python orquestra.py            coleta e envia (só se algo mudou ou a cada 5 min)
#   python orquestra.py --mostrar  só mostra o que enviaria
#   python orquestra.py --url http://127.0.0.1:8787   envia para outro servidor (teste local)
#
# Fontes (somente leitura):
#   Hermes  %LOCALAPPDATA%/hermes/state.db         sessões "hermes -z" (oneshot) e subagentes: Claude e GPT
#   agy     ~/.gemini/antigravity-cli/conversation_summaries.db   conversas do Antigravity: Gemini
# O texto dos pedidos não sai do computador: o app recebe só um título curto (papel + projeto).
import hashlib, json, os, re, sqlite3, sys, time, urllib.error, urllib.request
from datetime import datetime, timezone

LOCAL = os.environ.get("LOCALAPPDATA", "")
HUB = os.path.join(LOCAL, "hermes", "hub")
HERMES_ENV = os.path.join(LOCAL, "hermes", ".env")
STATE_DB = os.path.join(LOCAL, "hermes", "state.db")
AGY_DB = os.path.join(os.path.expanduser("~"), ".gemini", "antigravity-cli", "conversation_summaries.db")
ESTADO = os.path.join(HUB, "orquestra.estado.json")
LOG = os.path.join(HUB, "orquestra.log")
JANELA = 48 * 3600
ATIVO_HERMES = 10 * 60   # sem atividade há 10 min: a sessão do hermes -z já não conta como ativa
ATIVO_AGY = 3 * 60
REENVIO = 5 * 60


def log(msg):
    try:
        if os.path.exists(LOG) and os.path.getsize(LOG) > 256 * 1024:
            os.remove(LOG)
        with open(LOG, "a", encoding="utf-8") as f:
            f.write(f"{datetime.now():%Y-%m-%d %H:%M:%S} {msg}\n")
    except OSError:
        pass


def ler_env():
    out = {}
    with open(HERMES_ENV, encoding="utf-8") as f:
        for linha in f:
            m = re.match(r"^([A-Z0-9_]+)=(.*)$", linha.strip())
            if m:
                out[m.group(1)] = m.group(2).strip()
    return out


def abrir(caminho):
    return sqlite3.connect("file:" + caminho.replace("\\", "/") + "?mode=ro", uri=True, timeout=3)


def agente_do_modelo(modelo):
    m = (modelo or "").lower()
    if m.startswith("claude"):
        return "opus"
    if m.startswith("gpt") or "codex" in m:
        return "astra"
    if "gemini" in m:
        return "gemini"
    return None


def papel_do_pedido(texto):
    t = (texto or "")[:600].lower()
    if re.search(r"\brevis|\breview|\brevise\b|\baudit", t):
        return "revisar"
    if re.search(r"\bplanej|\bplano\b|\bplan\b|\bproposta|\barquitet", t):
        return "planejar"
    if re.search(r"\bimplement|\bconstru|\bcri[ea]\b|\bexecute\b|\bimpl-|\bbuild", t):
        return "construir"
    return "consultar"


def projeto_de(caminho):
    if not caminho:
        return ""
    base = os.path.basename(caminho.rstrip("/\\"))
    if not base or base.lower() in ("noeli", "users", "documents", "temp", "scratch"):
        return ""
    return base[:60]


ROTULO = {"revisar": "Revisão", "planejar": "Plano", "construir": "Construção", "consultar": "Consulta"}


PAGINAS = {"zzz": "ZZZ", "financas": "Finanças", "estudos": "Estudos", "agenda": "Agenda", "tarefas": "Tarefas", "notas": "Notas",
           "habitos": "Hábitos", "hoje": "Hoje", "conversa": "Conversa", "constelacao": "Constelação", "estela": "Estela"}


def nome_projeto(projeto):
    p = (projeto or "").lower()
    if p.startswith("app-estela") or p.startswith("app-minha-vida") or p in ("app-chat-funcional", "app-demo"):
        return "app Estela"
    return projeto


def titulo_curto(papel, projeto, extra=""):
    t = ROTULO[papel]
    if extra:
        partes = extra.split()
        nome = PAGINAS.get(partes[0].lower(), partes[0].capitalize())
        return (t + " · " + " ".join([nome, *partes[1:]]))[:80]
    if projeto:
        t += " · " + nome_projeto(projeto)
    return t[:80]


def sessoes_hermes(agora):
    out = []
    db = abrir(STATE_DB)
    try:
        linhas = db.execute(
            "SELECT id, source, model, started_at, ended_at, last_activity_at, cwd, tool_call_count "
            "FROM sessions WHERE source IN ('oneshot', 'subagent') AND started_at > ? ORDER BY started_at DESC LIMIT 60",
            (agora - JANELA,)).fetchall()
        for sid, fonte, modelo, ini, fim, ult, cwd, passos in linhas:
            agente = agente_do_modelo(modelo)
            if not agente:
                continue
            r = db.execute("SELECT MAX(timestamp) FROM messages WHERE session_id = ?", (sid,)).fetchone()
            ultima = max(x for x in (ini, ult, r and r[0]) if x)
            p = db.execute("SELECT content FROM messages WHERE session_id = ? AND role = 'user' ORDER BY id LIMIT 1", (sid,)).fetchone()
            pedido = p[0] if p and isinstance(p[0], str) else ""
            papel = papel_do_pedido(pedido)
            ativo = fim is None and agora - ultima < ATIVO_HERMES
            out.append({
                "id": "hz_" + hashlib.sha1(sid.encode()).hexdigest()[:16],
                "agente": agente, "modelo": modelo or "", "papel": papel,
                "titulo": titulo_curto(papel, projeto_de(cwd)) + (" (subagente)" if fonte == "subagent" else ""),
                "projeto": projeto_de(cwd),
                "inicio": int(ini * 1000), "fim": None if ativo else int(ultima * 1000),
                "ativo": ativo, "passos": int(passos or 0),
            })
    finally:
        db.close()
    return out


def ts_agy(v):
    try:
        return datetime.fromisoformat(re.sub(r"(\.\d{6})\d+", r"\1", v)).timestamp()
    except Exception:  # noqa: BLE001
        return None


def sessoes_agy(agora):
    out = []
    if not os.path.exists(AGY_DB):
        return out
    db = abrir(AGY_DB)
    try:
        linhas = db.execute(
            "SELECT conversation_id, preview, step_count, last_modified_time, last_user_input_time, workspace_uris, status "
            "FROM conversation_summaries ORDER BY last_modified_time DESC LIMIT 60").fetchall()
    finally:
        db.close()
    for cid, preview, passos, mod, ini, ws, status in linhas:
        t_mod, t_ini = ts_agy(mod or ""), ts_agy(ini or "")
        if not t_mod:
            continue
        t_ini = t_ini or t_mod
        if agora - t_ini > JANELA:
            continue
        try:
            pasta = json.loads(ws or "[]")[0].replace("file:///", "")
        except Exception:  # noqa: BLE001
            pasta = ""
        rodando = status and "IDLE" not in status
        ativo = (rodando and agora - t_mod < 30 * 60) or agora - t_mod < ATIVO_AGY
        papel = papel_do_pedido(preview)
        if papel == "consultar":
            papel = "construir"  # o Gemini é o construtor
        m = re.search(r"(?:impl|brief|tarefa)-(?:(?:impl|brief)-)?([a-z0-9-]+)\.(?:txt|md)", preview or "", re.I)
        out.append({
            "id": "ag_" + hashlib.sha1(cid.encode()).hexdigest()[:16],
            "agente": "gemini", "modelo": "gemini", "papel": papel,
            "titulo": titulo_curto(papel, projeto_de(pasta), m.group(1).replace("-", " ") if m else ""),
            "projeto": projeto_de(pasta),
            "inicio": int(t_ini * 1000), "fim": None if ativo else int(t_mod * 1000),
            "ativo": bool(ativo), "passos": int(passos or 0),
        })
    return out


def coletar():
    agora = time.time()
    sessoes = []
    for fonte in (sessoes_hermes, sessoes_agy):
        try:
            sessoes += fonte(agora)
        except Exception as e:  # noqa: BLE001
            log(f"{fonte.__name__}: {e}")
    sessoes.sort(key=lambda s: s["inicio"], reverse=True)
    return {"coletado": int(agora * 1000), "sessoes": sessoes[:80]}


def main():
    dados = coletar()
    if "--mostrar" in sys.argv:
        print(json.dumps(dados, ensure_ascii=False, indent=1))
        return
    env = ler_env()
    url = env.get("MINHA_VIDA_URL", "https://minha-vida.minha-vida-app.workers.dev")
    teste = "--url" in sys.argv
    if teste:
        url = sys.argv[sys.argv.index("--url") + 1]
    assinatura = hashlib.sha1(json.dumps(dados["sessoes"], sort_keys=True).encode()).hexdigest()
    try:
        with open(ESTADO, encoding="utf-8") as f:
            antes = json.load(f)
    except Exception:  # noqa: BLE001
        antes = {}
    if not teste and antes.get("assinatura") == assinatura and time.time() - antes.get("enviado", 0) < REENVIO:
        return
    req = urllib.request.Request(url.rstrip("/") + "/api/agente/orquestra", method="POST", data=json.dumps(dados).encode("utf-8"),
                                 headers={"content-type": "application/json", "authorization": "Bearer " + env["MINHA_VIDA_AGENT_TOKEN"],
                                          "user-agent": "hermes-hub-orquestra/1"})
    try:
        with urllib.request.urlopen(req, timeout=30) as r:
            print("enviado", r.status, len(dados["sessoes"]))
        if not teste:
            with open(ESTADO, "w", encoding="utf-8") as f:
                json.dump({"assinatura": assinatura, "enviado": time.time()}, f)
    except urllib.error.HTTPError as e:
        log(f"servidor recusou: {e.code}")
        print("servidor recusou", e.code)
        sys.exit(1)
    except Exception as e:  # noqa: BLE001
        log(f"falha ao enviar: {e}")
        print("falha ao enviar", e)
        sys.exit(1)


if __name__ == "__main__":
    main()
