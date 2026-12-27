"""minha-vida-memoria: comando pausado por falta de memória não morre pelo prazo.

O vigia (servidor/memoria/vigia.py) congela os processos do agente que mais pesa e escreve quais em ESTADO. O Hermes não sabe disso: o prazo do
comando em primeiro plano continua correndo e, no fim, ele encerraria o comando congelado. O próprio Hermes já sabe largar um comando sem matar
(é o que faz quando chega uma mensagem no meio): passa para segundo plano, onde não há prazo, e o agente espera por ele. Aqui só se pede isso.
Pausa curta não deixa rastro: o pedido sai depois de ESPERA segundos, ou antes, se o prazo estiver no fim. Não há gancho em ação nenhuma, então
um defeito aqui não bloqueia o Hermes. Se uma versão nova dele mudar por dentro, nada é encontrado e vale o prazo, como antes.
"""
from __future__ import annotations

import json
import logging
import os
import sys
import threading
import time

logger = logging.getLogger(__name__)
ESTADO = os.environ.get("MINHA_VIDA_MEMORIA") or f"/run/user/{os.getuid()}/minha-vida-memoria.json"
ESPERA, PRAZO_NO_FIM = 20.0, 45.0


def congelados(agora: float) -> dict:
    """{escopo: desde quando}, ou vazio. Arquivo velho (o vigia caiu) não vale."""
    try:
        with open(ESTADO, encoding="utf-8") as f:
            o = json.load(f)
        return dict(o["congelados"]) if agora - o["em"] < 15 else {}
    except (OSError, ValueError, KeyError, TypeError):
        return {}


def esperando() -> list:
    """Comandos em primeiro plano agora: (escopo, segundos até o prazo, linha que espera, processo)."""
    achados = []
    for quadro in list(sys._current_frames().values()):
        while quadro is not None:
            if quadro.f_code.co_name == "_wait_for_process":
                v = quadro.f_locals
                proc, tid, prazo = v.get("proc"), v.get("watch_interrupt_tid"), v.get("deadline")
                escopo = getattr(proc, "_hermes_scope_unit", None)
                if escopo and tid is not None and prazo is not None and v.get("yield_handler") is not None:
                    achados.append((escopo, prazo - time.monotonic(), tid, proc))
                break
            quadro = quadro.f_back
    return achados


def passar(pedidos: set) -> None:
    agora = time.time()
    parados = congelados(agora)
    if not parados:
        pedidos.clear()
        return
    from tools.context import request_yield
    for escopo, falta, tid, _proc in esperando():
        if escopo in parados and escopo not in pedidos and (agora - parados[escopo] >= ESPERA or falta < PRAZO_NO_FIM):
            pedidos.add(escopo)
            request_yield(tid)
            logger.info("memória baixa: %s passou para segundo plano (faltavam %.0f s do prazo)", escopo, falta)


def _vigiar(vez: object) -> None:
    pedidos: set = set()
    while getattr(sys, "_minha_vida_memoria", None) is vez:  # o Hermes recarregou o plugin: a linha antiga sai
        try:
            passar(pedidos)
        except Exception as e:  # noqa: BLE001
            logger.warning("memória: %s: %s", type(e).__name__, e)
        time.sleep(2)


def register(ctx):
    vez = sys._minha_vida_memoria = object()
    threading.Thread(target=_vigiar, args=(vez,), daemon=True, name="minha-vida-memoria").start()
