#!/usr/bin/env python3
"""Refaz a lista de chaves do Avançado que o app pode mudar (src/controle/chaves.js), a partir do esquema do Hermes instalado.

    python3 ferramentas/controle/gerar-chaves.py > src/controle/chaves.js      depois leia o diff: a lista é uma permissão, não um retrato

Entra número, liga/desliga e opção de seções que só afinam o comportamento. Fica de fora tudo o que abre porta, roda comando, muda para onde os dados
vão, guarda senha, afrouxa permissão ou custa dinheiro: isso só muda no terminal. Chave nova de uma versão nova do Hermes nunca entra sozinha.
"""
import json, re, subprocess
from pathlib import Path

AQUI = Path(__file__).resolve().parents[2]
SECOES = "agent auxiliary browser checkpoints compression context curator delegation display goals human_delay kanban logging loops memory prompt_caching session sessions skills streaming stt terminal tool_loop_guardrails tool_output tools tts voice web worktrees x_search".split()
SOLTAS = {"timezone", "max_live_sessions"}
FORA = re.compile(r"(url|host|port|command|cmd|path|dir|file|files|script|args|env|endpoint|webhook|proxy|allow|deny|trust|approve|approval|yolo|unattended|guard_|provider|api_mode|backend|image|user|passthrough|headers|key|token|secret|password|profile|shell|sudo|network|mount|volume|model|instructions|hint|prompt|service_tier|backends|cwd|auto_resume|inline_shell|headed|cdp|persona|voice_id|server|cost|budget|delete|purge|prune|ttl|retention|archive|yield|install|download|debug)", re.I)
py = json.loads(subprocess.run(["hermes", "--print-runtime-command"], capture_output=True, text=True, check=True).stdout)[0]
import os
r = subprocess.run([py, "-I", str(AQUI / "servidor/controle/ler.py"), str(Path.home() / ".hermes/hermes-agent"), "config"], input='{"esquema":true}', capture_output=True, text=True, check=True, env={**os.environ, "HERMES_HOME": os.environ.get("HERMES_HOME") or str(Path.home() / ".hermes")})
v = json.loads(r.stdout.split("\x1e")[-1])["valores"]
boas = sorted(k for k, o in v.items() if not o.get("senha") and o.get("tipo") in ("number", "boolean", "select") and (k in SOLTAS or k.split(".")[0] in SECOES) and not FORA.search(k.split(".", 1)[-1]) or k in SOLTAS)
print("""// Controle · chaves do Avançado que o app pode mudar, além das dos ajustes com nome simples (catalogo.js). Fora daqui, o app só mostra.
// Gerado por ferramentas/controle/gerar-chaves.py e conferido à mão. Não há valor do dono aqui, só nomes.
import { AJUSTES, DO_AJUSTE } from './catalogo.js';
export const AVANCADAS = new Set(`""")
import textwrap
print("\n".join(textwrap.wrap(" ".join(boas), 230, break_long_words=False, break_on_hyphens=False)))
print("""`.trim().split(/\\s+/));
/** Pode ser gravada pelo app? Vale no servidor e, de novo, na mão. */
export const permitida = k => typeof k === 'string' && (DO_AJUSTE.has(k) ? !AJUSTES.get(DO_AJUSTE.get(k)).fixo : AVANCADAS.has(k));""")
