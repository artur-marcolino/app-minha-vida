#!/usr/bin/env python3
"""Ícones Phosphor (MIT) do app novo, em Kotlin.

  python3 -I ferramentas/icones-novo.py <arquivo.kt> <pacote> <Objeto> nome nome-f ...
    nome = traço regular; nome-f = preenchido. Quem já está no arquivo fica; os novos vêm da rede.

Exemplo, na área de Agenda:
  python3 -I ferramentas/icones-novo.py android/novo/src/comum/kotlin/app/minhavida/novo/agenda/IconesAgenda.kt app.minhavida.novo.agenda IconesAgenda bell-ringing
"""
import os, re, sys, urllib.request
def camelo(n): p = n.split('-'); return p[0] + ''.join(x[:1].upper() + x[1:] for x in p[1:])
def escrever(arq, pacote, objeto, d):
    l = ['package ' + pacote, '', *([] if pacote.endswith('.base') else ['import app.minhavida.novo.base.Ph', '']), '/** Ícones Phosphor (MIT). Gerado por ferramentas/icones-novo.py; não edite à mão. */', f'object {objeto} {{']
    l += [f'    val {camelo(n)} = Ph("{n}", ' + ', '.join(f'"{x}"' for x in d[n]) + ')' for n in sorted(d)]
    open(arq, 'w').write('\n'.join(l) + '\n}\n'); print(len(d), 'ícones em', arq)
if __name__ == '__main__':
    if len(sys.argv) < 5: sys.exit(__doc__)
    arq, pacote, objeto, *nomes = sys.argv[1:]; d = {}
    if os.path.exists(arq):
        for m in re.finditer(r'Ph\("([a-z0-9-]+)", ((?:"[^"]*"(?:, )?)+)\)', open(arq).read()): d[m[1]] = re.findall(r'"([^"]*)"', m[2])
    for n in nomes:
        if n in d: continue
        f = n.endswith('-f'); b = n[:-2] if f else n
        s = urllib.request.urlopen(f"https://cdn.jsdelivr.net/npm/@phosphor-icons/core@2.1.1/assets/{'fill' if f else 'regular'}/{b}{'-fill' if f else ''}.svg", timeout=30).read().decode()
        d[n] = re.findall(r' d="([^"]+)"', s)
    escrever(arq, pacote, objeto, d)
