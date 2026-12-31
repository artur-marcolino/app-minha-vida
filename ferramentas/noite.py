#!/usr/bin/env python3
"""As contas da noite (ferramentas/madrugada.sh e bancada.sh completo --nuvem): o que vai para a nuvem, o que voltou e o que ela deixou escapar. Só lê e escreve texto; não liga nada.
  noite.py plano                       lê na entrada os roteiros da noite ("novo_chat", "novo_inteiro:vaivem,semrede", "trancado@11") e escreve "vai|fica <tab> nome <tab> roteiro": uma linha por máquina
  noite.py placar <pasta> <pedidos>    <pasta>/partes.tsv, da nuvem, nas linhas de placar da bancada; escreve ao lado passou.lst e falta.lst
  noite.py aqui <plano> [<falta>]      o que o notebook roda dos roteiros: os pedaços que são dele e o que faltou na nuvem. Faltou o roteiro inteiro? Vai inteiro, com os pedaços dele dentro
  noite.py comparar <pasta da noite>   a noite inteira contra a nuvem, no mesmo código: 1.log e 2.log de um lado, nuvem-1 e nuvem-2 do outro
  noite.py conhecido <pasta da noite>  dos roteiros que falharam nas duas voltas da nuvem, os que só têm alarme falso já visto (alarmes-da-nuvem.tsv)
  noite.py tempo <segundos> <pasta>    minutos que o notebook trabalhou desde então, pelo registro da bancada"""
import collections, datetime, json, os, re, sys
sys.dont_write_bytecode = True; AQUI = os.path.dirname(os.path.realpath(__file__)); sys.path.insert(0, f'{AQUI}/nuvem')
import nuvem
def le(p):
    try: return open(p, errors='replace').read()
    except OSError: return ''
def nome(r, k='', so=''): n, _, a = r.partition(':')[0].partition('@'); return (f'Android {a}: {n}' if a else f'emulador: {n}') + (f', parte {k}' if k else '') + (f', só {so}' if so else '')
def plano(roteiros):
    l = []
    for r in roteiros:
        try: vai, fica = nuvem.separar([r]); ms = nuvem.maquinas(vai)
        except nuvem.Nao: l.append(('fica', nome(r), r)); continue
        l += [('vai', nome(r, k + 1 if len(ms) > 1 else ''), m['roteiros'][0]) for k, (_, m) in enumerate(ms)] + [('fica', nome(r, so=x.partition(':')[2]), x) for x in fica]
    return l
tabela = lambda p: [l.split('\t') for l in le(p).split('\n') if l]
# "[...]" no fim é o que o app mostrou, e número muda de uma vez para outra: não fazem parte do nome da conferência
limpa = lambda s: re.sub(r'\d+', 'N', re.sub(r'\s*\[.*', '', s)).strip()
def falhas_de(texto, base=''):
    """{(estação, pedaço, conferência)} de uma saída. Estação: "== emulador: x"; pedaço: "== x", "-- x 12:34:56" ou "--- x"."""
    est, ped, r = base, '', set()
    for l in texto.split('\n'):
        if m := re.match(r'^== (?=rapido$|servidor$|emulador: |Android |Linux|APK )(.+?)(?:: já passou.*)?$', l): est, ped = m[1], ''; continue
        if re.match(r'^== de novo', l): continue
        if m := re.match(r'^(?:==|---?) (.+?)(?: [\d:]{8})?$', l): ped = m[1].strip().replace(' ', '_'); continue
        if m := re.match(r'^FALHA\s+(.*)', l): r.add((est, ped, limpa(m[1])))
        elif est == 'rapido' and (m := re.match(r'^(.+ > .+) FAILED$', l)): r.add((est, '', limpa(m[1])))
    return r
def placar(log): return {m[2].strip(): m[1] for m in re.finditer(r'^(passou|FALHOU|CONFERIR) +(?:\d+ s +)?(.+?)(?:  \(.*| \((?:às|inteiro).*)?$', log, re.M)}
def da_nuvem(p):
    """(as conferências que falharam numa volta da nuvem, as que falharam de vez)"""
    todas, vez = set(), set()
    for parte, res, _, nota in ((x + [''])[:4] for x in tabela(f'{p}/r/partes.tsv')):
        if res not in ('FALHOU', 'CONFERIR') and not nota.startswith('falhou uma vez'): continue
        if parte == 'servidor': f = {('servidor', '', 'servidor')}
        elif parte.startswith('app '): f = {('rapido', '', limpa(x)) for x in nota.split(' | ')}
        else: f = set()
        if not f:
            for d in os.listdir(f'{p}/r'):
                t = le(f'{p}/r/{d}/saida.txt')
                if d.startswith('celular-') and le(f'{p}/r/{d}/roteiro.txt').strip() == parte: f |= {(nome(parte), b, c) for _, b, c in falhas_de(t)}
        todas |= f; vez |= f if res == 'FALHOU' else set()
    return todas, vez
def comparar(E):
    """[linhas do registro], [o que a nuvem deixou escapar]"""
    if not tabela(f'{E}/nuvem-1/r/partes.tsv'): return ['sem comparação: a nuvem não rodou esta noite'], []
    um, dois = le(f'{E}/1.log'), le(f'{E}/2.log'); ruins = {k for k, v in placar(um).items() if v == 'FALHOU'} & {k for k, v in placar(dois).items() if v == 'FALHOU'}; ruins = {'rapido' if k.startswith('rapido') else k for k in ruins}
    a, b = falhas_de(um), falhas_de(dois); n1, v1 = da_nuvem(f'{E}/nuvem-1'); n2, v2 = da_nuvem(f'{E}/nuvem-2'); viu = {(e, c) for e, _, c in n1 | n2}
    foi = {nome(x[0]) if x[0] != 'servidor' and not x[0].startswith('app ') else 'servidor' if x[0] == 'servidor' else 'rapido' for x in tabela(f'{E}/nuvem-1/r/partes.tsv') if x[1] != 'NÃO RODOU'}
    dela = {(nome(r), p) for r, ps in nuvem.PEDACO_AQUI.items() for p in ps}; escapou = []
    for e in sorted(ruins & foi): # só o que as duas provaram: o que é do notebook não tem com quem comparar
        c = {(x, p, t) for x, p, t in a & b if x == e}; 
        if e == 'servidor' or not c: escapou += [] if any(x == e for x, _ in viu) else [e]; continue
        escapou += [f'{e}: {t}' for x, p, t in sorted(c) if (e, p) not in dela and (e, t) not in viu]
    aqui = {(e, c) for e, _, c in a | b}; so = sorted({(e, c) for e, _, c in v1} & {(e, c) for e, _, c in v2} - aqui) # falhou de vez nas duas voltas de lá, e aqui nenhuma vez
    so = [x for x in so if x[0] not in ruins]; dia = os.environ.get('HOJE') or datetime.date.today().isoformat(); velhos = {tuple(x[1:3]) for x in tabela(f'{E}/alarmes-da-nuvem.tsv')}
    with open(f'{E}/alarmes-da-nuvem.tsv', 'a') as f: f.writelines(f'{dia}\t{e}\t{c}\n' for e, c in so if (e, c) not in velhos)
    l = [f'comparação com a nuvem: {len(foi)} partes nas duas, {len(ruins & foi)} falharam aqui, {len(escapou)} escaparam lá, {len(so)} só lá']
    return l + [f'a nuvem deixou escapar: {x}' for x in escapou] + [f'só na nuvem, passou aqui: {e}: {c}' for e, c in so], escapou
def conhecido(E):
    """[(nome, roteiro)] em que tudo o que falhou de vez, nas duas voltas, já foi visto como alarme falso numa noite inteira."""
    velhos = {tuple(x[1:3]) for x in tabela(f'{E}/alarmes-da-nuvem.tsv')}; _, v1 = da_nuvem(f'{E}/nuvem-1'); _, v2 = da_nuvem(f'{E}/nuvem-2'); r = []
    for parte, res, *_ in tabela(f'{E}/nuvem-2/r/partes.tsv'):
        if res != 'FALHOU' or parte == 'servidor' or parte.startswith('app '): continue
        n = nome(parte); ped = set(parte.partition(':')[2].split(',')) - {''}; c = {(e, t) for e, p, t in v1 & v2 if e == n and (not ped or p in ped or not p)}
        if c and c <= velhos: r.append((n, parte))
    return r
if __name__ == '__main__':
    o, *a = sys.argv[1:] or ['']
    if o == 'plano': [print(*x, sep='\t') for x in plano(sys.stdin.read().split())]
    elif o == 'placar':
        nomes = {r: n for _, n, r in tabela(a[1])}; app = []; falta = []; passou = []
        for parte, res, s, nota in ((x + [''])[:4] for x in tabela(f'{a[0]}/partes.tsv')):
            if res == 'NÃO RODOU': falta.append(parte); continue
            if parte.startswith('app '): app.append((res, int(s), nota)); continue
            n = 'servidor' if parte == 'servidor' else nomes[parte]; passou += [n] if res == 'passou' else []; print(f"{res:<8} {int(s):4d} s  {n}, na nuvem{f'  ({nota})' if nota else ''}")
        if app and not any(x.startswith('app ') for x in falta) or any(r != 'passou' for r, *_ in app):
            ruim = [n for r, _, n in app if r != 'passou']; s = max(x for _, x, _ in app); tropeco = ' | '.join(n for r, _, n in app if r == 'passou' and n); print(f'FALHOU   {s:4d} s  rapido: {" | ".join(ruim)[:700]}' if ruim else f"passou   {s:4d} s  rapido, na nuvem{f'  ({tropeco})' if tropeco else ''}"); passou += [] if ruim else ['rapido']
        open(f'{a[0]}/passou.lst', 'w').write(''.join(x + '\n' for x in passou)); open(f'{a[0]}/falta.lst', 'w').write(''.join(x + '\n' for x in falta))
    elif o == 'aqui':
        p = tabela(a[0]); falta = set(le(a[1]).split('\n')) - {''} if len(a) > 1 else set(); inteiro = {}
        for t, n, r in p:
            b = r.partition(':')[0]; inteiro.setdefault(b, True)
            if t == 'vai' and r not in falta: inteiro[b] = False
        inteiros = {b for b, x in inteiro.items() if x and any(t == 'vai' and r.partition(':')[0] == b for t, _, r in p)}; dito = set()
        for t, n, r in p:
            b = r.partition(':')[0]
            if b in inteiros:
                if b in dito: continue
                dito.add(b); ps = [x for _, _, y in p if y.partition(':')[0] == b for x in y.partition(':')[2].split(',') if x]; ordem = nuvem.pedacos(b.partition('@')[0]); print(nome(b), b + (':' + ','.join(sorted(ps, key=lambda x: ordem.index(x) if x in ordem else 99)) if ps and set(ps) != set(ordem) else ''), sep='\t')
            elif t == 'fica' or r in falta: print(n, r, sep='\t')
    elif o == 'comparar':
        l, escapou = comparar(a[0]); open(f'{a[0]}/escapou.txt', 'w').write(''.join(x + '\n' for x in escapou)); print('\n'.join(l))
    elif o == 'conhecido': [print(*x, sep='\t') for x in conhecido(a[0])]
    elif o == 'tempo':
        t = lambda s: datetime.datetime.fromisoformat(s).timestamp(); s = sum(d['s'] for d in map(json.loads, le(os.path.expanduser('~/Android/filas/medidas.jsonl')).splitlines()) if t(d['inicio']) >= float(a[0]) - 1 and d['pasta'] == a[1] and d['estacao'] != 'TOTAL' and 'notebook' in d.get('onde', 'notebook') and not d['modo'].startswith(('windows', 'computador'))); print(round(s / 60))
    else: sys.exit(__doc__)
