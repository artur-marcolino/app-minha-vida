"""minha-vida-permissao: a permissão da conversa do app vale dentro do Hermes.

Antes de cada ação pergunta ao servidor do app (127.0.0.1) qual é o modo da sessão. O app responde pela conversa de origem, então
o agente herda o modo e a troca vale na ação seguinte, também para quem já está rodando.
  yolo    liga o /yolo da própria sessão, pelo contrato oficial (approval.gate), e nada é perguntado
  smart   o que apaga, publica ou mexe em dinheiro registrado pede o OK; o resto segue o modo inteligente do Hermes
  manual  tudo o que muda algo pede o OK
Sessão que não é do app: não interfere. App numa versão sem Rami única (404): não interfere, vale o modo do Hermes. App fora do ar: nunca liga o YOLO, e o que apaga ou publica pede o OK.
"""
from __future__ import annotations

import json
import logging
import os
import re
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
    |python3?\s+\S*minha_vida\.py\s+(?:resumo|listar|agenda|historico|agente|anotar|arquivo)\b)(?![^|;&]*>)[^|;&`$]*$""", re.I | re.X)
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


def modo_da(sessao: str):
    """'smart' | 'manual' | 'yolo'; None = a sessão não é do app; 'fora' = o app não respondeu."""
    try:
        req = urllib.request.Request(f"{URL}/api/agente/permissao?" + urllib.parse.urlencode({"sessao": sessao}), headers={"authorization": "Bearer " + _token()})
        with urllib.request.urlopen(req, timeout=2) as r:
            return json.loads(r.read()).get("modo")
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


def motivo(nome: str, args: dict, modo: str):
    """Frase curta do que precisa do OK, ou None."""
    cmd = str(args.get("command") or "") if nome == "terminal" else str(args.get("code") or "") if nome == "execute_code" else ""
    if nome == "terminal" and _so_texto(cmd):
        if modo == "manual" and re.search(r"minha_vida\.py\s+(?:criar|agenda-criar)\b", cmd):
            return "Fazer uma mudança"
        return None
    if cmd:
        if APP_DINHEIRO.search(cmd):
            return "Mudar um lançamento ou uma conta já registrados"
        if APP_APAGA.search(cmd):
            return "Apagar um item do app"
        if PUBLICA.search(cmd):
            return "Publicar"
        if (APAGA.search(cmd) and not _so_temporario(cmd)) or (nome == "execute_code" and APAGA_CODIGO.search(cmd)):
            return "Apagar"
    if nome == "memory" and any(isinstance(o, dict) and o.get("action") == "remove" for o in args.get("operations") or []):
        return "Apagar da memória"
    if nome == "skill_manage" and any(isinstance(o, dict) and o.get("action") in ("delete", "remove_file") for o in args.get("operations") or []):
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
    porque = motivo(tool_name, args, modo)
    if not porque:
        return None
    detalhe = str(args.get("command") or args.get("code") or args.get("path") or json.dumps(args, ensure_ascii=False))[:1500]
    # rule_key por ação: "sempre" não existe no app, e um OK nunca vale para outra ação
    return {"action": "approve", "message": f"{porque}\n{detalhe}", "rule_key": f"minha-vida:{porque}:{abs(hash(detalhe))}"}


def register(ctx):
    ctx.register_hook("pre_tool_call", _antes)
