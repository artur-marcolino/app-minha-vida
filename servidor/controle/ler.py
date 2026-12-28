"""Leituras do Hermes para a mão do Controle (mao.mjs). Roda com o Python do próprio Hermes e só lê.

    python3 -I ler.py <pasta do código do Hermes>      um pedido por linha, em JSON: {"q": o quê, ...}; a resposta sai numa linha que começa com \\x1e

Fica ligado enquanto a mão estiver: carregar o Hermes leva 1 s, ler de novo leva centésimos.

Chave que guarda senha nunca sai com valor: só "configurado" ou "faltando". A mão ainda passa um segundo filtro, com os valores reais.
"""
import json
import os
import re
import sqlite3
import sys
import time
from pathlib import Path

sys.path.insert(0, sys.argv[1])
sys._hermes_pin_default_home = True
import hermes_bootstrap  # noqa: E402,F401  (prepara o ambiente de bibliotecas do Hermes)

CASA = Path(os.environ["HERMES_HOME"])
SENHA = re.compile(r"(api_?keys?|token|secret|password|passphrase|credentials?|webhook_url|private_key|_key|cookie|authorization)$", re.I)
NAO_SENHA = re.compile(r"(tokens|max_tokens|_token_count|token_budget|threshold_tokens)$", re.I)


def e_senha(chave: str) -> bool:
    from hermes_cli.config import _is_secret_config_key
    folha = chave.rsplit(".", 1)[-1]
    return not NAO_SENHA.search(folha) and (_is_secret_config_key(chave) or bool(SENHA.search(folha)))


def estado(v) -> str:
    return "configurado" if v not in (None, "", [], {}) else "faltando"


def sem_senha(v, chave=""):
    """Cópia sem senha: o que fica sob nome de senha vira o estado; cabeçalhos e variáveis de programa viram só os nomes."""
    if isinstance(v, dict):
        if chave.rsplit(".", 1)[-1] in ("env", "headers", "extra_headers"):
            return {k: estado(x) for k, x in v.items()}
        return {k: estado(x) if e_senha(str(k)) and not isinstance(x, (dict, list, bool)) else sem_senha(x, f"{chave}.{k}") for k, x in v.items()}
    if isinstance(v, list):
        return [sem_senha(x, chave) for x in v]
    return re.sub(r"(//)[^/@\s]+@", r"\1", v) if isinstance(v, str) else v


FALTA = object()


def pega(d, chave):
    for p in chave.split("."):
        if not isinstance(d, dict) or p not in d:
            return FALTA
        d = d[p]
    return d


def config(pedido):
    from hermes_cli.config import DEFAULT_CONFIG, load_config, read_raw_config
    from tools.toolsets import _get_platform_tools
    tudo, cru = load_config(), read_raw_config()
    chaves, campos = set(pedido.get("chaves") or []), {}
    if pedido.get("esquema"):
        from hermes_cli.web_server_config import _schema_with_dynamic_provider_options
        campos = _schema_with_dynamic_provider_options()
        chaves |= set(campos)
    saida = {}
    for k in sorted(chaves):
        v, p, g = pega(tudo, k), pega(DEFAULT_CONFIG, k), pega(cru, k)
        if e_senha(k) and not isinstance(v, bool):
            saida[k] = {"senha": True, "v": estado(None if v is FALTA else v), "gravado": g is not FALTA}
            continue
        o = {"v": None if v is FALTA else sem_senha(v, k), "padrao": None if p is FALTA else sem_senha(p, k), "gravado": g is not FALTA}
        if k in campos:
            f = campos[k]
            o["tipo"], o["grupo"] = f.get("type"), f.get("category")
            if f.get("options"):
                o["opcoes"] = f["options"][:200]
        saida[k] = o
    # tudo o que está gravado no arquivo, chave por chave: é a foto que mostra mudança feita por fora
    foto = {}

    def anda(d, pre=""):
        for k, v in d.items():
            c = f"{pre}{k}"
            if isinstance(v, dict) and v:
                anda(v, c + ".")
            else:
                foto[c] = estado(v) if e_senha(c) and not isinstance(v, bool) else sem_senha(v, c)
    anda({k: v for k, v in cru.items() if not str(k).startswith("_") and k not in ("known_plugin_toolsets", "known_builtin_toolsets")})
    ligadas = _get_platform_tools(tudo, "api_server", include_default_mcp_servers=False)
    return {"valores": saida, "foto": foto, "ferramentas": sorted(ligadas)}


def _uso_skills():
    try:
        return json.loads((CASA / "skills" / ".usage.json").read_text("utf-8"))
    except (OSError, ValueError):
        return {}


def _skills():
    from tools.skills_tool import find_all_skills, sort_skills
    return sort_skills(find_all_skills(skip_disabled=False))


def _pasta_da_skill(nome):
    raiz = (CASA / "skills").resolve()
    for f in raiz.rglob("SKILL.md"):
        if any(p.startswith(".") for p in f.relative_to(raiz).parts):
            continue
        cab = f.read_text("utf-8", "replace")[:1500]
        m = re.search(r"^name:\s*[\"']?([^\"'\n]+)", cab, re.M)
        if (m.group(1).strip() if m else f.parent.name) == nome or f.parent.name == nome:
            return f
    return None


def skills(_):
    from hermes_cli.config import load_config
    uso, desligadas = _uso_skills(), set((load_config().get("skills") or {}).get("disabled") or [])
    try:
        fabrica = {x.split(":")[0].strip() for x in (CASA / "skills" / ".bundled_manifest").read_text("utf-8").splitlines() if x.strip()}
    except OSError:
        fabrica = set()
    l = []
    for s in _skills():
        n = s["name"]
        u = uso.get(n) or {}
        f = _pasta_da_skill(n)
        l.append({"nome": n, "descricao": s.get("description") or "", "grupo": s.get("category"), "ligada": n not in desligadas, "de": "fabrica" if n in fabrica else "sua",
                  "vezes": u.get("use_count") or 0, "uso": u.get("last_used_at"), "fixa": bool(u.get("pinned")), "mudou": int(f.stat().st_mtime * 1000) if f else None})
    return {"skills": l}


def skill(pedido):
    f = _pasta_da_skill(str(pedido.get("nome") or ""))
    if not f:
        return {"erro": "nao_achei"}
    t = f.read_text("utf-8", "replace")
    m = re.match(r"^---\n(.*?)\n---\n", t, re.S)
    raiz = f.parent
    anexos = sorted(str(x.relative_to(raiz)) for x in raiz.rglob("*") if x.is_file() and x != f)[:200]
    return {"nome": pedido["nome"], "texto": t[m.end():] if m else t, "arquivos": anexos, "mudou": int(f.stat().st_mtime * 1000)}


def memoria(_):
    from hermes_cli.config import load_config
    m = load_config().get("memory") or {}
    saida = {}
    for nome, arq, limite in (("trabalho", "MEMORY.md", m.get("memory_char_limit")), ("voce", "USER.md", m.get("user_char_limit"))):
        f = CASA / "memories" / arq
        t = f.read_text("utf-8", "replace") if f.exists() else ""
        itens = [x.strip() for x in t.split("\n§\n") if x.strip()]
        saida[nome] = {"itens": itens, "letras": len("\n§\n".join(itens)), "limite": limite, "mudou": int(f.stat().st_mtime * 1000) if f.exists() else None}
    textos = []
    for titulo, f in (("Jeito de ser", CASA / "SOUL.md"), *((("Perfil: " + p.parent.name.removeprefix("perfil-")), p) for p in sorted((CASA / "skills" / "perfil").glob("*/SKILL.md")))):
        if f.exists():
            textos.append({"titulo": titulo, "texto": re.sub(r"^---\n.*?\n---\n", "", f.read_text("utf-8", "replace"), flags=re.S), "mudou": int(f.stat().st_mtime * 1000)})
    pedidos = []
    for area in ("memory", "skills"):
        for p in sorted((CASA / "pending" / area).glob("*.json")) if (CASA / "pending" / area).is_dir() else []:
            try:
                pedidos.append({"area": area, "id": p.stem, "em": int(p.stat().st_mtime * 1000), "pedido": sem_senha(json.loads(p.read_text("utf-8")))})
            except (OSError, ValueError):
                continue
    return {**saida, "textos": textos, "pedidos": pedidos}


def conexoes(_):
    """Nomes e estados. Nenhum valor de senha entra aqui, nem cortado."""
    from hermes_cli.config import load_config
    c = load_config()
    contas = []
    try:
        guardado = json.loads((CASA / "auth.json").read_text("utf-8"))
    except (OSError, ValueError):
        guardado = {}
    for nome, d in {**(guardado.get("providers") or {}), **{k: v for k, v in (guardado.get("credential_pool") or {}).items() if v}}.items():
        contas.append({"nome": nome, "estado": estado(d)})
    for arq, nome in ((Path.home() / ".claude" / ".credentials.json", "claude"),):
        if arq.exists() and not any(x["nome"] == nome for x in contas):
            contas.append({"nome": nome, "estado": "configurado"})
    chaves = []
    try:
        for linha in (CASA / ".env").read_text("utf-8").splitlines():
            m = re.match(r"^\s*(?:export\s+)?([A-Z][A-Z0-9_]*)=(.*)$", linha)
            if m:
                chaves.append({"nome": m.group(1), "estado": estado(m.group(2).strip().strip("\"'"))})
    except OSError:
        pass
    programas = [{"nome": n, "ligado": (d or {}).get("enabled", True) is not False, "tipo": "endereço" if (d or {}).get("url") else "programa"} for n, d in (c.get("mcp_servers") or {}).items()]
    p = c.get("plugins") or {}
    ligados, fora = set(p.get("enabled") or []), set(p.get("disabled") or [])
    pastas = {x.name for x in (CASA / "plugins").iterdir() if x.is_dir() and not x.name.startswith(".")} if (CASA / "plugins").is_dir() else set()

    def e_provedor(n):  # plugin que traz um modelo (o do plano Claude): o Hermes carrega sem estar na lista de ligados
        try:
            return bool(re.search(r"^kind:\s*[\"']?model-provider", (CASA / "plugins" / n / "plugin.yaml").read_text("utf-8"), re.M))
        except OSError:
            return False
    complementos = [{"nome": n, "ligado": n not in fora and (n in ligados or e_provedor(n))} for n in sorted(pastas | ligados)]
    canais = [{"nome": n, "ligado": bool((d or {}).get("enabled"))} for n, d in (c.get("platforms") or {}).items() if isinstance(d, dict)]
    return {"contas": contas, "chaves": sorted(chaves, key=lambda x: x["nome"]), "programas": programas, "complementos": complementos, "canais": canais}


def uso(pedido):
    """Vezes que cada ferramenta foi usada, contadas no banco de conversas (só leitura)."""
    dias = int(pedido.get("dias") or 7)
    banco = sqlite3.connect(f"file:{CASA / 'state.db'}?mode=ro", uri=True, timeout=5)
    try:
        linhas = banco.execute("SELECT tool_name, COUNT(*) FROM messages WHERE role = 'tool' AND timestamp > ? GROUP BY tool_name", (time.time() - dias * 86400,)).fetchall()
        modelos = banco.execute("SELECT model, COUNT(*), SUM(input_tokens + output_tokens + cache_read_tokens + cache_write_tokens) FROM sessions WHERE started_at > ? GROUP BY model ORDER BY 3 DESC", (time.time() - dias * 86400,)).fetchall()
        conversas = banco.execute("SELECT COUNT(*) FROM sessions").fetchone()[0]
    finally:
        banco.close()
    from tools.toolsets import resolve_toolset
    from hermes_cli.tools_config import _get_effective_configurable_toolsets
    vezes, grupos = {n or "": q for n, q in linhas}, {}
    for nome, *_ in _get_effective_configurable_toolsets():
        try:
            grupos[nome] = sum(vezes.get(t, 0) for t in set(resolve_toolset(nome)))
        except Exception:  # noqa: BLE001
            grupos[nome] = 0
    return {"dias": dias, "grupos": grupos, "ferramentas": vezes, "modelos": [{"modelo": m or "", "conversas": q, "tokens": t or 0} for m, q, t in modelos], "conversas": conversas, "bytes": (CASA / "state.db").stat().st_size}


def vezes(pedido):
    """As últimas vezes que uma agendada rodou, e a primeira linha do que ela contou."""
    from agent.redact import redact_sensitive_text
    pasta = CASA / "cron" / "output" / re.sub(r"[^A-Za-z0-9_-]", "", str(pedido.get("id") or "x"))
    l = []
    for f in sorted(pasta.glob("*.md"), reverse=True)[:6] if pasta.is_dir() else []:
        t = f.read_text("utf-8", "replace")
        m = re.search(r"^## (?:Response|Output|Error)[^\n]*\n(.*)", t, re.S | re.M)
        linhas = [x.strip(" #*-") for x in (m.group(1) if m else t).splitlines() if x.strip(" #*-")]
        l.append({"em": int(f.stat().st_mtime * 1000), "contou": redact_sensitive_text((linhas or [""])[0][:200], force=True), "texto": redact_sensitive_text((m.group(1) if m else t).strip()[:6000], force=True)})
    return {"vezes": l}


QUAIS = {"agente": "agent.log", "erros": "errors.log", "servidor": "gateway.log"}


def registros(pedido):
    from agent.redact import redact_sensitive_text
    f = CASA / "logs" / QUAIS.get(pedido.get("qual") or "agente", "agent.log")
    quantas, nivel, busca = min(500, int(pedido.get("linhas") or 100)), pedido.get("nivel"), str(pedido.get("busca") or "").lower()
    if not f.exists():
        return {"linhas": [], "bytes": 0}
    with open(f, "rb") as h:
        h.seek(max(0, f.stat().st_size - 2_000_000))
        t = h.read().decode("utf-8", "replace").splitlines()
    if nivel:
        t = [x for x in t if re.search(rf"\b{re.escape(nivel)}\b", x[:60])]
    if busca:
        t = [x for x in t if busca in x.lower()]
    return {"linhas": [redact_sensitive_text(x[:600], force=True) for x in t[-quantas:]], "bytes": sum(x.stat().st_size for x in (CASA / "logs").rglob("*") if x.is_file())}


if __name__ == "__main__":
    for linha in sys.stdin:
        try:
            pedido = json.loads(linha)
            r = {"config": config, "skills": skills, "skill": skill, "memoria": memoria, "conexoes": conexoes, "uso": uso, "registros": registros, "vezes": vezes}[pedido["q"]](pedido)
        except Exception as e:  # noqa: BLE001
            r = {"falhou": type(e).__name__}  # só o tipo: o texto do erro pode trazer um valor
        print("\x1e" + json.dumps(r, ensure_ascii=False, default=str), flush=True)
