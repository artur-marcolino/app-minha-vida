"""A visão leve da conversa por voz: o que o modelo lê numa fala por voz, sem mudar nada do que está guardado. Medidas e motivos: docs/nativo/VOZ-LEVE.md.

Entra pelo gancho select_context do Hermes, que troca só a lista daquele pedido. Vale quando a mensagem de agora traz MARCA no bloco de estado do app (o servidor só a põe com o ajuste ligado) e a
conversa passa de PEQUENA. O que ela lê:
  1. um começo fixo: as anotações do trabalho antigo, encurtadas, e a conversa antiga com a fala dele inteira e a resposta dela encurtada;
  2. as últimas trocas ao pé da letra (de RECENTE a RECENTE + PASSO letras); o trabalho com ferramentas delas em uma linha por passo;
  3. a mensagem de agora e o que ela já fez para responder, intactos.

O cache manda no desenho. O corte entre 1 e 2 é uma conta só sobre o que já foi dito e anda de PASSO em PASSO: de uma fala para a outra o pedido é o de antes mais o que é novo, sem guardar estado em
lugar nenhum. Por isso a troca por voz, que já foi lida assim, entra como foi mandada, com o bloco dela; só a escrita é encurtada, porque aqui ela aparece pela primeira vez."""
from __future__ import annotations

import json
import re
from typing import Any

from . import ANEXO, BLOCO, HORA, RESUMO, curto, resultado, texto

MARCA = "Conversa por voz leve."       # igual a VOZ_LEVE, em src/una.js
PEQUENA = 150_000                      # letras: conversa menor que isto vai inteira
RECENTE, PASSO = 40_000, 40_000        # letras ao pé da letra; de quanto em quanto o corte anda
NOTAS, ANTIGAS = 24_000, 40_000        # teto das anotações e da conversa antiga no começo fixo
RESPOSTA, NOTICIA = 420, 520           # quanto fica de cada resposta dela e de cada notícia de agente, na parte antiga
TRABALHO, PESADA = 2_000, 16_000       # o trabalho de uma troca escrita, em letras; a troca por voz com mais ferramenta que isto também é encurtada
SEM_RESPOSTA = "Your request was not processed."      # o que o Hermes grava num pedido largado antes de responder
GUIA = """[VISÃO LEVE DESTA CONVERSA, montada pelo app para você responder rápido por voz. É informação, não pedido.]
Você está vendo uma parte: aqui vão as anotações do trabalho antigo e as conversas antigas encurtadas (… marca o corte); depois desta mensagem, as últimas trocas inteiras.
Nada se perdeu: a conversa completa está guardada e se busca com session_search, pelo ID dela (está nas suas instruções) ou sem ID, para achar em todas. Perguntou de algo que não está aqui, ou que aqui está cortado ou sem o detalhe que ele quer? Não adivinhe, não diga que não sabe e não diga que não existe: avise em uma frase curta que vai olhar e procure antes de responder. Se a resposta está aqui, responda direto, sem procurar. Não comente com ele que a visão é leve."""
FIM = "[FIM DA PARTE ANTIGA. O que foi pedido acima já foi respondido: não refaça nem retome.]"
_BLOCO_ABERTO = re.compile(r"\[\[app:estado\]\].*?(?:\[\[/app:estado\]\]|\Z)", re.S)      # num resumo antigo o bloco vem cortado no meio
_NOTA = re.compile(r"\[ANOTAÇÕES DO TRABALHO ATÉ AQUI\]\n(.*?)\n\[FIM DAS ANOTAÇÕES\]", re.S)
_COMUM = re.compile(r"^## (?:Goal|Constraints & Preferences|Completed Actions|Key Decisions|Errors & Fixes|Critical Context)\n.*?(?=^## |\Z)", re.S | re.M)      # as partes do resumo comum do Hermes que valem aqui
_DATADA = re.compile(r"^(\d\d/\d\d)/\d{4} (\d\d:\d\d) (.+)$", re.M)
_AGENTE = re.compile(r'^\[\[app\]\] O agente "([^"\n]+)" (.*)', re.S)
_LARGADO = re.compile(r"A mensagem anterior a esta, «(.*?)», era o começo desta fala")      # contarComeco, em src/rascunho.js
_MARCADOR = re.compile(r"[ \t]*\[\[(?:titulo|assunto|destaque)\s*:[^\]\n]*\]\][ \t]*")


def e_voz(m: dict[str, Any]) -> bool:
    return m.get("role") == "user" and any(MARCA in b for b in BLOCO.findall(texto(m.get("content"))))


def _sem_bloco(m: dict[str, Any]) -> str:
    return BLOCO.sub("", texto(m.get("content"))).strip()


def _trocas(linhas):
    """(linhas de resumo no começo, trocas). Cada troca: a mensagem dele e tudo o que ela fez e disse até a próxima."""
    guia, out = [], []
    for m in linhas:
        if m["role"] == "user": out.append([m])
        elif out: out[-1].append(m)
        else: guia.append(m)
    return guia, out


def _final(t) -> str:
    return texto(t[-1].get("content")).strip() if t[-1]["role"] == "assistant" and not t[-1].get("tool_calls") else ""


def _passos(t, teto=TRABALHO) -> str:
    """O trabalho de uma troca: uma linha por passo."""
    n = sum(m["role"] == "tool" for m in t)
    if not n: return ""
    lim, chamou, ls = max(50, min(700, teto // (2 * n))), {}, []
    for m in t[1:] if not _final(t) else t[1:-1]:
        if m["role"] == "tool": nome, arg = chamou.get(m.get("tool_call_id"), ("ferramenta", "")); ls.append(f"- {nome} {curto(arg, lim)} => {resultado(m.get('content'), lim)}"); continue
        if texto(m.get("content")).strip(): ls.append("- você disse no caminho: " + curto(texto(m["content"]), 300))
        for x in m.get("tool_calls") or []: f = x.get("function") or {}; chamou[x.get("id") or x.get("call_id")] = (f.get("name") or "ferramenta", f.get("arguments") or "")
    out, tam = [], 0
    for l in ls:
        if tam > teto: out.append(f"- … mais {len(ls) - len(out)} passos, guardados"); break
        out.append(l); tam += len(l)
    return "\n".join(out)


def _curta(t):
    """Uma troca escrita, na parte recente: a fala dele e a resposta dela iguais; o bloco vencido e o trabalho viram um bloco curto."""
    u, h, p = t[0], HORA.search(texto(t[0].get("content"))), _passos(t); anexos = ANEXO.findall(texto(u.get("content")))
    nota = "\n".join(x for x in (h and f"Hora desta mensagem: {h[1]} de {h[2]}.", anexos and "Arquivos que ele anexou: " + "; ".join(anexos), p and "O que você fez para responder, em uma linha por passo (o inteiro está guardado):\n" + p) if x)
    poe = lambda s, ultimo: BLOCO.sub("", s) + (f"\n\n[[app:estado]]\nEscrito pelo app, não pelo dono. {nota}\n[[/app:estado]]" if nota and ultimo else ""); c = u.get("content")
    if isinstance(c, str) or c is None: novo = poe(c or "", True)
    else: k = max((i for i, q in enumerate(c) if isinstance(q, dict) and isinstance(q.get("text"), str)), default=-1); novo = [dict(q, text=poe(q["text"], i == k)) if isinstance(q, dict) and isinstance(q.get("text"), str) else q for i, q in enumerate(c)]
    f = _final(t); return [{"role": "user", "content": novo}] + ([{"role": "assistant", "content": f}] if f else [])


def _letras(L) -> int:
    return sum(len(texto(m.get("content"))) + sum(len((x.get("function") or {}).get("arguments") or "") for x in m.get("tool_calls") or []) for m in L)


def _largada(t, prox) -> bool:
    """O começo de uma fala que foi mandado antes da hora e largado: a próxima mensagem dele é a mesma fala, maior."""
    a = re.sub(r"\s+", " ", _sem_bloco(t[0]))[:24].lower(); return bool(a) and _final(t).startswith(SEM_RESPOSTA) and re.sub(r"\s+", " ", _sem_bloco(prox[0])).lower().startswith(a)


def sem_largados(pedido: list[dict[str, Any]]) -> list[dict[str, Any]]:
    """A conversa sem os começos de fala que o app largou (src/rascunho.js): o Hermes não apaga uma troca, e sem isto ela ficaria na memória da Rami. Só sai a que a mensagem seguinte cita no bloco do
    app, com o mesmo texto, e em que ela não usou nada. Sai sempre, e igual, em toda leitura: o começo do pedido não muda de uma fala para a outra, e o cache vale. Nada a tirar: a mesma lista."""
    donos = [i for i, m in enumerate(pedido) if m.get("role") == "user" and not m.get(RESUMO) and m.get("display_kind") != "steer"]; fora = set()
    for a, b in zip(donos, donos[1:]):
        t = texto(pedido[b].get("content"))
        if "era o começo desta fala" not in t: continue
        ditos = [x for bloco in BLOCO.findall(t) for x in _LARGADO.findall(bloco)]
        if re.sub(r"\s+", " ", _sem_bloco(pedido[a]))[:300].strip() in [x.strip() for x in ditos] and not any(m.get("role") == "tool" or m.get("tool_calls") for m in pedido[a:b]): fora.update(range(a, b))
    return [m for i, m in enumerate(pedido) if i not in fora] if fora else pedido


def _encurtar(nota: str, teto: int) -> str:
    """Cada assunto da nota perde na mesma proporção, sempre do fim dele: fica o começo de todos."""
    if len(nota) <= teto: return nota
    partes = re.split(r"(?m)^(?=#{1,4} )", nota); r, out = teto / len(nota), []
    for p in partes:
        cabe, usado, ls = r * len(p), 0, p.rstrip().split("\n")
        for i, l in enumerate(ls):
            l = curto(l, 260) if l.strip() else l
            if i > 1 and usado + len(l) > cabe: out.append("- …"); break
            out.append(l); usado += len(l) + 1
    return "\n".join(out)


def _notas(guia: str, teto: int) -> str:
    """As anotações que as compressões deixaram, da mais antiga à mais nova, sem o que elas repetem. A metade do teto é da mais nova."""
    limpo = _BLOCO_ABERTO.sub("", guia); L = ["\n".join(x.strip() for x in _COMUM.findall(limpo))] + [x.strip() for x in _NOTA.findall(limpo)]; L = [x for x in L if len(x) > 80]
    if not L: return ""
    out = []
    for i, x in enumerate(reversed(L)): q = teto if i == len(L) - 1 else teto // 2; y = _encurtar(x, q); out.append(y); teto -= min(len(y), teto)
    return "\n\n".join(reversed(out))


def _antiga(trocas, quando, teto: int) -> str:
    """A conversa antiga, em linhas. A fala dele inteira; se não couber, encurtam primeiro as respostas, depois as mensagens dele mais antigas."""
    def linhas(resp, notic, dele):
        for t in trocas:
            u = _sem_bloco(t[0]); h = HORA.search(texto(t[0].get("content"))); q = f"{h[2][:5]} {h[1]}" if h else quando.get(curto(u, 40), ""); a = _AGENTE.match(u); f = _MARCADOR.sub("", _final(t)).strip(); f = "" if f.startswith(SEM_RESPOSTA) else f
            yield f'{q} AGENTE "{a[1]}" {curto(re.sub(r"Resultado dele [^:]{0,60}:", "", a[2]), notic)}' if a else f"{q} ELE: {curto(u, dele)}"
            if f: yield "  VOCÊ: " + curto(f, resp if not a else resp // 2)
    for c in ((RESPOSTA, NOTICIA, 10**9), (260, 360, 10**9), (160, 240, 1200), (90, 160, 400)):
        L = list(linhas(*c))
        if sum(map(len, L)) + len(L) <= teto: return "\n".join(L)
    tam, out = 0, []
    for l in reversed(L):
        tam += len(l) + 1
        if tam > teto: out.append("… (o que veio antes está guardado: procure)"); break
        out.append(l)
    return "\n".join(reversed(out))


def leve(pedido: list[dict[str, Any]], atual: dict[str, Any] | None = None) -> list[dict[str, Any]] | None:
    """A lista que vai ao modelo, ou None para mandar a conversa inteira. `atual` é a mensagem que abriu a resposta de agora: recado falado no meio de um trabalho escrito não troca a visão dele."""
    if atual is not None and not e_voz(atual): return None
    k = next((i for i, m in enumerate(pedido) if m["role"] != "system"), len(pedido)); agora = next((i for i in range(len(pedido) - 1, -1, -1) if e_voz(pedido[i])), -1)
    if agora <= k or _letras(pedido[k:agora]) < PEQUENA: return None
    passado = pedido[k:agora]; guia = [m for m in passado if m.get(RESUMO) or texto(m.get("content")).startswith("[CONTEXT COMPACTION")]; guias = "\n".join(texto(m["content"]) for m in guia)
    solta, T = _trocas([m for m in passado if m not in guia]); T = [t for i, t in enumerate(T) if i + 1 == len(T) or not _largada(t, T[i + 1])]
    V = [t if e_voz(t[0]) and _letras([m for m in t if m["role"] == "tool" or m.get("tool_calls")]) <= PESADA else _curta(t) for t in T]
    fim, soma = [], 0
    for t in V: soma += _letras(t); fim.append(soma)
    corte = max(0, soma - RECENTE) // PASSO * PASSO; n = next((i for i, x in enumerate(fim) if x > corte), len(V)) if corte else 0
    quando = {r: f"{d} {h}" for d, h, r in _DATADA.findall(guias)}; notas, antiga = _notas(guias, NOTAS), _antiga(T[:n], quando, ANTIGAS)
    cab = GUIA + (f"\n\n[ANOTAÇÕES DO TRABALHO ANTIGO]\n{notas}" if notas else "") + (f"\n\n[A CONVERSA ANTIGA, NA ORDEM]\n{antiga}" if antiga else "") + "\n\n" + FIM
    return pedido[:k] + [{"role": "user", "content": cab}, {"role": "assistant", "content": "Certo."}] + [m for t in V[n:] for m in t] + pedido[agora:]
