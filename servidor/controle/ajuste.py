#!/usr/bin/env python3
"""Ajustes do Hermes e do app, do lado da Rami e dos agentes: ver e pedir. Quem muda é o dono; o servidor garante (src/controle/nucleo.js).

    ajuste.py listar [busca]
    ajuste.py pedir <ajuste> <valor> --porque 'motivo curto'

O valor é o que a lista mostra em "aceita": um id (claude-opus-5-6), true ou false, um número, ou uma lista em JSON (["git push*"]).
"""
import argparse
import json
import os
import sys
import urllib.error
import urllib.parse
import urllib.request

# O endereço é o deste computador; MINHA_VIDA_LOCAL é o mesmo nome que o plugin de permissão usa (bancada e testes).
URL = os.environ.get("MINHA_VIDA_LOCAL") or "http://127.0.0.1:8795"


def token():
    with open(os.environ.get("MINHA_VIDA_ENV") or os.path.expanduser("~/.hermes/.env"), encoding="utf-8") as f:
        for linha in f:
            if linha.startswith("MINHA_VIDA_AGENT_TOKEN="):
                return linha.split("=", 1)[1].strip().strip('"')
    sys.exit("falta MINHA_VIDA_AGENT_TOKEN")


def chamar(caminho, corpo=None):
    req = urllib.request.Request(URL + "/api/agente/controle" + caminho, data=json.dumps(corpo).encode() if corpo else None, headers={"authorization": "Bearer " + token(), "content-type": "application/json"})
    try:
        with urllib.request.urlopen(req, timeout=60) as r:
            return json.loads(r.read())
    except urllib.error.HTTPError as e:
        try:
            sys.exit(json.loads(e.read())["error"]["message"])
        except (ValueError, KeyError):
            sys.exit(f"O servidor do app respondeu {e.code}.")
    except OSError:
        sys.exit("O servidor do app não respondeu.")


def valor(t):
    try:
        return json.loads(t)
    except ValueError:
        return t


p = argparse.ArgumentParser(description="Ver e pedir ajustes")
s = p.add_subparsers(dest="acao", required=True)
a = s.add_parser("listar"); a.add_argument("busca", nargs="?", default="")
a = s.add_parser("pedir"); a.add_argument("ajuste"); a.add_argument("valor"); a.add_argument("--porque", default="")
o = p.parse_args()
if o.acao == "listar":
    r = chamar("/ajustes?" + urllib.parse.urlencode({"q": o.busca}))
    for x in r["ajustes"]:
        print(f"{x['id']} | {x['nome']} | agora: {x['texto']} | vale {x['vale']}" + (f" | aceita: {json.dumps(x['aceita'], ensure_ascii=False)}" if x.get("aceita") else "") + (f" | não muda: {x['fixo']}" if x.get("fixo") else ""))
    if not r["ajustes"]:
        print("Nenhum ajuste com esse nome.")
else:
    print(chamar("/pedir", {"ajuste": o.ajuste, "valor": valor(o.valor), "porque": o.porque, "sessao": os.environ.get("HERMES_SESSION_ID") or ""})["diz"])
