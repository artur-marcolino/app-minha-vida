"""O que a mão do Controle (mao.mjs) escreve no Hermes além dos ajustes: memória, pedidos dela, skills, textos e chaves.

    python3 -I fazer.py <pasta do código do Hermes>      um pedido em JSON pela entrada; a resposta sai numa linha que começa com \\x1e

Usa as funções do próprio Hermes, com as travas e a conferência dele. Nasce e morre a cada pedido. Quem confere quem pediu é a mão.
"""
import json
import os
import re
import sys
import tempfile
from pathlib import Path

sys.path.insert(0, sys.argv[1])
sys._hermes_pin_default_home = True
import hermes_bootstrap  # noqa: E402,F401

CASA = Path(os.environ["HERMES_HOME"])
CABECALHO = re.compile(r"^---\n.*?\n---\n", re.S)
ALVO = {"voce": "user", "trabalho": "memory"}


class Nao(Exception):
    pass


def loja():
    from hermes_cli.config import load_config
    from tools.memory_tool_store import MemoryStore
    m = load_config().get("memory") or {}
    s = MemoryStore(int(m.get("memory_char_limit") or 2200), int(m.get("user_char_limit") or 1375))
    s.load_from_disk()
    return s


def conferir(r):
    r = json.loads(r) if isinstance(r, str) else r
    if not r.get("success"):
        t = str(r.get("error") or "")
        raise Nao("A memória está cheia. Tire ou encurte alguma anotação antes." if re.search(r"limit|exceed|over", t, re.I) else "O Hermes não aceitou o texto." if "Blocked" in t or "threat" in t else "Isso mudou enquanto você olhava. Abra de novo.")
    return r


def memoria(p):
    """acao: por, trocar ou tirar. era: a anotação inteira, como estava na tela; se já não existe, nada muda."""
    s, alvo, era, texto = loja(), ALVO[p["onde"]], str(p.get("era") or ""), str(p.get("texto") or "").strip()
    itens = lambda: list(s._entries_for(alvo))  # noqa: E731
    if p["acao"] == "por":
        if texto in itens():
            raise Nao("Ela já sabe disso.")
        conferir(s.add(alvo, texto))
    elif era not in itens():
        raise Nao("Essa anotação já mudou. Abra de novo.")
    elif p["acao"] == "tirar":
        conferir(s.remove(alvo, era, matched_entry=era))
    else:
        conferir(s.replace(alvo, era, texto, matched_entry=era))
    s = loja()
    agora = list(s._entries_for(alvo))
    entrou = p["acao"] == "tirar" or texto in agora
    saiu = p["acao"] == "por" or era == texto or era not in agora
    if not entrou or not saiu:
        raise Nao("O Hermes disse que gravou, mas não ficou.")
    return {"itens": agora}


def pedido(p):
    from approval.write_approval import discard_pending, get_pending
    x = get_pending(p["area"], p["id"])
    if not x:
        raise Nao("Esse pedido já foi respondido.")
    if p["sim"]:
        if p["area"] == "memory":
            from tools.memory_tool import apply_memory_pending
            conferir(apply_memory_pending(x["payload"], loja()))
        else:
            from tools.skill_manager_tool import apply_skill_pending
            conferir(apply_skill_pending(x["payload"], origin=x.get("origin") or "foreground"))
    if not discard_pending(p["area"], p["id"]):
        raise Nao("Respondi, mas o pedido não saiu da fila.")
    return {"ok": True}


def _achar(nome):
    from tools.skill_manager_tool import _find_skill
    s = _find_skill(nome)
    f = Path(s["path"]) / "SKILL.md" if s else None
    if not f or not f.exists() or not f.resolve().is_relative_to((CASA / "skills").resolve()):
        raise Nao("Skill não encontrada.")
    return f


def skill(p):
    """Troca o texto da skill. O cabeçalho (nome e quando usar) fica como está."""
    from tools.skill_manager_tool import apply_skill_pending
    f = _achar(p["nome"])
    t = f.read_text("utf-8")
    m = CABECALHO.match(t)
    antes = t[m.end():] if m else t
    if p.get("era") is not None and p["era"].strip() != antes.strip():
        raise Nao("Essa skill mudou enquanto você escrevia. Abra de novo.")
    novo = (m.group(0) if m else "") + "\n" + p["texto"].strip("\n") + "\n"
    conferir(apply_skill_pending({"action": "edit", "name": p["nome"], "content": novo}))
    if f.read_text("utf-8").strip() != novo.strip():
        raise Nao("O Hermes disse que gravou, mas não ficou.")
    return {"antes": antes}


def fixar(p):
    from tools.skill_usage import set_pinned
    _achar(p["nome"])
    if set_pinned(p["nome"], bool(p["fixar"])) is False:
        raise Nao("O Hermes não deixa fixar esta skill: a faxina não mexe nela.")
    return {"fixa": bool(p["fixar"])}


def jeito(p):
    """O texto do jeito de ser (SOUL.md). O de antes fica ao lado, com .antes no nome."""
    f = CASA / "SOUL.md"
    antes = f.read_text("utf-8") if f.exists() else ""
    if p.get("era") is not None and p["era"].strip() != CABECALHO.sub("", antes).strip():
        raise Nao("Esse texto mudou enquanto você escrevia. Abra de novo.")
    m = CABECALHO.match(antes)
    d, tmp = tempfile.mkstemp(dir=CASA, prefix=".soul-")
    with os.fdopen(d, "w", encoding="utf-8") as h:
        h.write((m.group(0) if m else "") + p["texto"].strip() + "\n")
    if antes:
        (CASA / "SOUL.md.antes").write_text(antes, "utf-8")
        os.chmod(tmp, f.stat().st_mode & 0o777)
    os.replace(tmp, f)
    return {"antes": CABECALHO.sub("", antes)}


def chave(p):
    """Troca uma chave que já está no .env. O valor não volta em resposta nenhuma."""
    from hermes_cli.config import load_env, save_env_value
    if p["nome"] not in load_env():
        raise Nao("Essa chave não existe aqui.")
    save_env_value(p["nome"], p["valor"])
    if load_env().get(p["nome"]) != p["valor"]:
        raise Nao("O Hermes não gravou a chave.")
    return {"ok": True}


if __name__ == "__main__":
    try:
        entrada = json.loads(sys.stdin.read())
        r = {"memoria": memoria, "pedido": pedido, "skill": skill, "fixar": fixar, "jeito": jeito, "chave": chave}[entrada["q"]](entrada)
    except Nao as e:
        r = {"nao": str(e)}
    except Exception as e:  # noqa: BLE001
        r = {"falhou": type(e).__name__}  # só o tipo: o texto do erro pode trazer um valor
    print("\x1e" + json.dumps(r, ensure_ascii=False, default=str), flush=True)
