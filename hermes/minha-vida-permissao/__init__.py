"""minha-vida-permissao: a permissão da conversa do app vale dentro do Hermes.

Antes de cada ação pergunta ao servidor do app (127.0.0.1) qual é o modo da sessão. O app responde pela conversa de origem, então
o agente herda o modo e a troca vale na ação seguinte, também para quem já está rodando.
  yolo    liga o /yolo da própria sessão, pelo contrato oficial (approval.gate), e nada é perguntado
  smart   o que apaga, publica ou mexe em dinheiro registrado pede o OK; o resto segue o modo inteligente do Hermes
  manual  tudo o que muda algo pede o OK
Ajuste do Hermes ou do app: a Rami e os agentes nunca mudam direto, nem em YOLO. Pedem pelo servidor (servidor/controle/ajuste.py) e ele decide.
As regras "sempre pede" (apagar, publicar, dinheiro e comandos escritos por ele) vêm do servidor junto com o modo.
Sessão que não é do app: não interfere. App numa versão sem Rami única (404): não interfere, vale o modo do Hermes. App fora do ar: nunca liga o YOLO, e o que apaga ou publica pede o OK.
"""
from __future__ import annotations

import json
import logging
import os
import fnmatch
import re
import shlex
import tempfile
import threading
import urllib.error
import urllib.parse
import urllib.request

logger = logging.getLogger(__name__)

URL = os.environ.get("MINHA_VIDA_LOCAL") or "http://127.0.0.1:8795"
_trava = threading.Lock()
_ligadas: dict[str, str] = {}   # chave de aprovação que ESTE plugin pôs em YOLO -> sessão do app
_donos: dict[str, str] = {}     # chave de aprovação -> última sessão do app vista nela (subagentes têm sessão própria e a mesma chave)

APAGA = re.compile(r"""(?<![\w./-])(?:rm|rmdir|unlink|shred|truncate)\s+|\bfind\b[^|;&]*\s-delete\b|\bgit\s+(?:clean|reset\s+--hard|branch\s+-D|push\s+\S*\s*--delete)\b
    |\b(?:DROP|TRUNCATE)\s+TABLE\b|\bDELETE\s+FROM\b|\bwrangler\b[^|;&]*\bdelete\b|\bgio\s+trash\b""", re.I | re.X)
APAGA_CODIGO = re.compile(r"\b(?:os\.(?:remove|unlink|rmdir|removedirs)|shutil\.rmtree|\.unlink\(|\.rmdir\(|rmSync|unlinkSync|fs\.rm\b)")
PUBLICA = re.compile(r"""\bgit\s+push\b|\benviar-github\b|\bwrangler\b[^|;&]*\bdeploy\b|\bnpm\s+(?:run\s+deploy|publish)\b|servidor/(?:instalar|virada)\.sh|publicar-app\.sh|scripts/publicar\.sh
    |\bgh\s+(?:release\s+create|pr\s+(?:create|merge)|repo\s+(?:create|delete|edit))\b""", re.I | re.X)
APP_APAGA = re.compile(r"minha_vida\.py['\"]?\s+(?:apagar|desfazer)\b", re.I)
APP_DINHEIRO = re.compile(r"minha_vida\.py['\"]?\s+editar\s+(?:tx|bills)\b", re.I)
LEITURA = re.compile(r"""^\s*(?:ls|cat|head|tail|wc|grep|rg|file|stat|du|df|date|pwd|which|ps|uname|echo|git\s+(?:status|log|diff|show|branch\s*$|worktree\s+list)
    |systemctl\s+(?:--user\s+)?(?:status|is-active|list-units)|journalctl
    |python3?\s+\S*minha_vida\.py\s+(?:resumo|listar|agenda|historico|agente|anotar|arquivo)\b
    |python3?\s+\S*/ajuste\.py\s+listar\b)(?![^|;&]*>)[^|;&`$]*$""", re.I | re.X)
MUDAM = {"terminal", "execute_code", "write_file", "patch", "browser_exec", "skill_manage", "memory", "cronjob_manage", "manage_connections", "delegate_task"}


def _token() -> str:
    casa = os.environ.get("MINHA_VIDA_ENV") or os.path.join(os.path.expanduser("~"), ".hermes", ".env")
    try:
        with open(casa, encoding="utf-8") as f:
            for linha in f:
                if linha.startswith("MINHA_VIDA_AGENT_TOKEN="):
                    return linha.split("=", 1)[1].strip().strip('"')
    except OSError:
        pass
    return ""


_regras = {"regras": ["apagar", "publicar", "dinheiro"], "comandos": [], "ajustes": "pede"}  # as últimas que o servidor mandou; valem se ele cair


def modo_da(sessao: str):
    """'smart' | 'manual' | 'yolo'; None = a sessão não é do app; 'fora' = o app não respondeu."""
    global _regras
    try:
        req = urllib.request.Request(f"{URL}/api/agente/permissao?" + urllib.parse.urlencode({"sessao": sessao}), headers={"authorization": "Bearer " + _token()})
        with urllib.request.urlopen(req, timeout=2) as r:
            o = json.loads(r.read())
        if isinstance(o.get("regras"), list):  # servidor sem o Controle não manda: ficam as de sempre
            _regras = {"regras": o["regras"], "comandos": o.get("comandos") or [], "ajustes": o.get("ajustes") or "pede"}
        return o.get("modo")
    except urllib.error.HTTPError as e:
        if e.code == 404:
            return None
        logger.warning("permissão do app recusada: HTTP %s", e.code)
        return "fora"
    except Exception as e:  # noqa: BLE001
        logger.warning("permissão do app indisponível: %s", type(e).__name__)
        return "fora"


def _so_temporario(cmd: str) -> bool:
    """rm só de arquivos temporários do próprio agente não precisa de OK."""
    casa = os.path.expanduser("~")
    zonas = tuple({casa + "/.hermes/cache/scratch/", "~/.hermes/cache/scratch/", "$TMPDIR/", tempfile.gettempdir() + "/", "/tmp/"})
    achou = False
    for m in re.finditer(r"(?<![\w./-])(?:rm|rmdir|unlink)\s+([^|;&\n]*)", cmd):
        alvos = [x.strip("'\"") for x in m.group(1).split() if not x.startswith("-")]
        if not alvos or any(".." in x or not x.startswith(zonas) for x in alvos):
            return False
        achou = True
    resto = re.sub(r"(?<![\w./-])(?:rm|rmdir|unlink)\s+[^|;&\n]*", "", cmd)
    return achou and not APAGA.search(resto)


_CITADO = re.compile(r"""\\.|'[^']*'|"(?:\\.|[^"\\`$])*\"""", re.S)
_CONVERSA = re.compile(r"^\s*python3?\s+\S*minha_vida\.py\s+(?:agente|anotar|criar|listar|resumo|agenda|agenda-criar)\b[^;|&`$<>\n]*$")


def _so_texto(cmd: str) -> bool:
    """Um comando só do app, sem emenda: 'rm' dentro do pedido a um agente ou de uma nota é texto, não ação."""
    return bool(_CONVERSA.match(_CITADO.sub("", cmd).strip()))


# ---------- ajuste do Hermes: quem muda é ele, pelo app ----------
_CASA = os.path.join(os.path.expanduser("~"), ".hermes")
# Só o que o Controle do app cobre, mais o que roda comando sozinho (ganchos, avisos de fora) e este próprio plugin. Conta, MCP e outros plugins seguem as regras de sempre.
_MUDA_AJUSTE = re.compile(r"""(?:config\s+(?:set|unset|edit|restore|migrate)|tools\s+(?:enable|disable)|tools\s*$|pause|resume|setup|model|fallback\s+(?:add|remove|clear|set)|approvals\s+suggest\b.*--apply
    |hooks\s+(?!list|test|doctor)\w+|webhook\s+(?!list|test)\w+|gateway\s+(?:restart|stop|uninstall|setup)|plugins\s+(?:disable|remove|rm|uninstall|update)\b.*minha-vida[\w-]*)(?![\w-])""", re.I | re.X)
_HERMES = re.compile(r"(?:^|[\s;&|(`'\"/])hermes['\"]?\s+((?:(?:-p|--profile)[ =]\S+\s+|--?[a-z]\S*\s+)*)([^;&|\n]*)", re.I)
_RODA_TEXTO = re.compile(r"\b(?:bash|sh|zsh|dash|eval|xargs|python3?|node|perl|ruby|su|sudo|ssh|script|expect|systemd-run)\b|<<")  # aqui o que está entre aspas também roda
_ALVO = r"['\"]?[^\s'\"|;&<>]*(?:\.hermes|HERMES_HOME\}?)/+(?:config\.ya?ml|\.env|auth\.json|ESTOP|plugins/minha-vida-permissao[^\s'\"|;&]*)['\"]?(?=$|[\s|;&)])"
_GRAVA = re.compile("|".join((rf">{{1,2}}\|?\s*{_ALVO}", rf"\btee\b[^|;&\n]*{_ALVO}", rf"\b(?:sed|perl|ruby|yq)\b(?=[^|;&\n]*\s-(?:[a-zA-Z.]*i|-in-?place))[^|;&\n]*{_ALVO}", rf"\b(?:cp|install|ln|rsync)\b[^|;&\n]*\s{_ALVO}\s*(?:$|[|;&\n)])",
    rf"\b(?:mv|rm|unlink|truncate|touch|shred|nano|vim?|ed|patch|chmod|chown)\b[^|;&\n]*{_ALVO}", rf"\bdd\b[^|;&\n]*of={_ALVO}")), re.I)
_ARQUIVO = re.compile(r"\.hermes\b[\s\S]{0,200}?(?:config\.ya?ml|ESTOP|minha-vida-permissao)|(?:config\.ya?ml|ESTOP)[\s\S]{0,200}\.hermes\b", re.I)
_ESCREVE = re.compile(r"open\([^)]*['\"][rb]*[wax+]|write_text|write_bytes|writeFile|\bdump\([^)]*,|os\.(?:remove|unlink|rename|replace)|\.unlink\(|shutil\.(?:copy|move)", re.I)
_PORTA_DA_MAO = re.compile(r"minha-vida-controle\.sock|controle_(?:app|pedidos|hist|visto)\b[\s\S]*(?:banco\.sqlite|servidor/minha-vida/dados)|(?:banco\.sqlite|servidor/minha-vida/dados)[\s\S]*controle_(?:app|pedidos|hist|visto)\b", re.I)
_PEDE = re.compile(r"^\s*(?:python3?\s+)?\S*/ajuste\.py\s+(pedir)\b[^;|&`$<>\n]*$")
AJUSTE_NAO = ("Ajuste não se muda por aqui, em nenhum modo de permissão: quem decide é o dono. Para pedir a ele, rode: "
              "python3 ~/servidor/minha-vida/atual/servidor/controle/ajuste.py pedir <ajuste> <valor> --porque 'motivo curto' (a lista: ajuste.py listar [busca]). Não tente por outro caminho.")


def _da_bancada(cmd: str, opcoes: str) -> bool:
    """O comando é de outra pasta ou perfil do Hermes (bancada, teste)? Aí não é o Hermes dele."""
    p = re.search(r"(?:-p|--profile)[ =](\S+)", opcoes or "")
    if p:
        return p.group(1).strip("'\"").lower() not in ("default", "padrao", "")
    casas = re.findall(r"HERMES_HOME=(\S+)", cmd)
    return bool(casas) and all(os.path.realpath(os.path.expanduser(os.path.expandvars(x.strip("'\";")))) != os.path.realpath(_CASA) and "$(" not in x and "`" not in x for x in casas)


def mexe_em_ajuste(nome: str, args: dict) -> bool:
    """Muda a configuração do Hermes dele por fora do app? Ler pode."""
    if nome in ("write_file", "patch"):
        alvo = os.path.realpath(os.path.expanduser(str(args.get("path") or "")))
        casa = os.path.realpath(_CASA)
        return alvo in {casa + "/" + x for x in ("config.yaml", ".env", "auth.json", "ESTOP", "shell-hooks-allowlist.json")} or alvo.startswith(casa + "/plugins/minha-vida-permissao/")
    cmd = str(args.get("command") or args.get("code") or "") if nome in ("terminal", "execute_code") else ""
    if not cmd:
        return False
    if _PORTA_DA_MAO.search(cmd):
        return True
    codigo = nome == "execute_code" or bool(_RODA_TEXTO.search(cmd))
    if nome == "terminal":
        if re.search(r"\.hermes/?$", str(args.get("workdir") or "")) or re.search(r"\bcd\s+['\"]?\S*\.hermes/?['\"]?\s*(?:&&|;|\n)", cmd):
            cmd = re.sub(r"(?<![\w/.-])(config\.ya?ml|\.env|auth\.json|ESTOP)\b", r"~/.hermes/\1", cmd)
        if _GRAVA.search(cmd) and not _da_bancada(cmd, ""):
            return True
    # entre aspas é texto (uma busca, a mensagem de um commit), a não ser que alguém vá rodar as aspas
    texto = re.sub(r"['\",\[\]()]+\s*,?\s*", " ", cmd) if codigo else _CITADO.sub(" ", cmd)
    for m in _HERMES.finditer(texto):
        if _MUDA_AJUSTE.match(m.group(2)) and not re.search(r"\s(?:--help|-h)(?:\s|$)", " " + m.group(2)) and not _da_bancada(cmd, m.group(1)):
            return True
    return bool(codigo and _ARQUIVO.search(cmd) and _ESCREVE.search(cmd) and not _da_bancada(cmd, ""))


def _pedido(cmd: str, sessao: str):
    """'ajuste.py pedir ...': o servidor confere e diz a frase do cartão. Devolve (frase, id) ou None, se não há o que perguntar."""
    try:
        p = shlex.split(cmd)
        p = p[p.index("pedir") + 1:]
        porque = p[p.index("--porque") + 1] if "--porque" in p else ""
        corpo = {"ajuste": p[0], "valor": ler_valor(p[1]), "porque": porque, "sessao": sessao, "previa": True}
        req = urllib.request.Request(f"{URL}/api/agente/controle/pedir", data=json.dumps(corpo).encode(), headers={"authorization": "Bearer " + _token(), "content-type": "application/json"})
        with urllib.request.urlopen(req, timeout=8) as r:
            o = json.loads(r.read())
        return (o["frase"], o["pedido"]) if o.get("estado") == "pede" else None
    except Exception:  # noqa: BLE001  (o próprio comando roda e explica o erro; sem o OK dele, o servidor não muda nada)
        return None


def ler_valor(t: str):
    try:
        return json.loads(t)
    except ValueError:
        return t


def motivo(nome: str, args: dict, modo: str):
    """Frase curta do que precisa do OK, ou None."""
    cmd = str(args.get("command") or "") if nome == "terminal" else str(args.get("code") or "") if nome == "execute_code" else ""
    if nome == "terminal" and _so_texto(cmd):
        if modo == "manual" and re.search(r"minha_vida\.py\s+(?:criar|agenda-criar)\b", cmd):
            return "Fazer uma mudança"
        return None
    if cmd:
        vale = lambda r: modo == "manual" or r in _regras["regras"]  # noqa: E731  (no Perguntar, tudo pede)
        if vale("dinheiro") and APP_DINHEIRO.search(cmd):
            return "Mudar um lançamento ou uma conta já registrados"
        if vale("apagar") and APP_APAGA.search(cmd):
            return "Apagar um item do app"
        if vale("publicar") and PUBLICA.search(cmd):
            return "Publicar"
        if any(fnmatch.fnmatch(t.strip(), c) for c in _regras["comandos"] for t in [cmd, *re.split(r"\|\||&&|[;|&\n]", cmd)]):
            return "Você pediu para sempre perguntar"
        if vale("apagar") and ((APAGA.search(cmd) and not _so_temporario(cmd)) or (nome == "execute_code" and APAGA_CODIGO.search(cmd))):
            return "Apagar"
    apaga = modo == "manual" or "apagar" in _regras["regras"]
    if apaga and nome == "memory" and any(isinstance(o, dict) and o.get("action") == "remove" for o in args.get("operations") or []):
        return "Apagar da memória"
    if apaga and nome == "skill_manage" and any(isinstance(o, dict) and o.get("action") in ("delete", "remove_file") for o in args.get("operations") or []):
        return "Apagar uma skill"
    if modo == "manual" and nome in MUDAM and not (nome == "terminal" and LEITURA.match(cmd)):
        return "Fazer uma mudança"
    return None


def _antes(tool_name: str = "", args=None, session_id: str = "", **_):
    from approval.gate import disable_session_yolo, enable_session_yolo, get_current_session_key, is_session_yolo_enabled
    args = args if isinstance(args, dict) else {}
    chave = get_current_session_key(default="") or ""
    modo = modo_da(session_id) if session_id else None
    if modo == "fora" and chave not in _donos and ":api_server:" not in chave:
        modo = None  # terminal, agendamento e outros canais não dependem do app
    if modo is None and chave in _donos:  # subagente: vale a sessão do app que o criou
        modo = modo_da(_donos[chave])
    elif modo not in (None, "fora"):
        with _trava:
            _donos[chave] = session_id
    if modo is None:
        return None
    if mexe_em_ajuste(tool_name, args):  # antes do YOLO: quem é regulado não solta a própria regra
        return {"action": "block", "message": AJUSTE_NAO}
    if modo == "yolo":
        if chave and not is_session_yolo_enabled(chave):
            enable_session_yolo(chave)
        with _trava:
            _ligadas[chave] = session_id
        return None
    if chave and (chave in _ligadas or is_session_yolo_enabled(chave)):
        disable_session_yolo(chave)
        with _trava:
            _ligadas.pop(chave, None)
    if tool_name == "terminal" and _PEDE.match(_CITADO.sub("", str(args.get("command") or ""))):
        p = _pedido(args["command"], _donos.get(chave) or session_id)
        # a última linha liga o cartão ao pedido no servidor (src/controle/nucleo.js, antesDoCartao); o app não a mostra
        return {"action": "approve", "message": f"Mudar um ajuste\n{p[0]}\npedido {p[1]}", "rule_key": f"minha-vida:ajuste:{p[1]}"} if p else None
    porque = motivo(tool_name, args, modo)
    if not porque:
        return None
    detalhe = str(args.get("command") or args.get("code") or args.get("path") or json.dumps(args, ensure_ascii=False))[:1500]
    # rule_key por ação: "sempre" não existe no app, e um OK nunca vale para outra ação
    return {"action": "approve", "message": f"{porque}\n{detalhe}", "rule_key": f"minha-vida:{porque}:{abs(hash(detalhe))}"}


def register(ctx):
    ctx.register_hook("pre_tool_call", _antes)
