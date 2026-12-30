"""Dados inventados de Finanças para os roteiros do emulador, na forma dos de verdade: menos de quatro meses de banco."""
import datetime as dt, json, re, time, urllib.request
import novo_comum as nc
from novo_comum import http
HOJE = dt.date.today(); INI = HOJE.replace(day=9) - dt.timedelta(days=100); iso = lambda d: d.isoformat(); MES = iso(HOJE)[:7]
TAXAS = {'cdi': 13.15, 'cdiEm': iso(HOJE), 'selic': 13.25, 'ipca': 4.4, 'em': int(time.time() * 1000), 'focus': {'selic': {'data': iso(HOJE), 'anos': {str(HOJE.year + 1): 11.5, str(HOJE.year + 2): 10, str(HOJE.year + 3): 9.5}}, 'ipca': {'data': iso(HOJE), 'anos': {str(HOJE.year + 1): 4.1, str(HOJE.year + 2): 3.8, str(HOJE.year + 3): 3.6}}}}
FIXOS = [('aluguel', 'Aluguel', 'PIX IMOBILIARIA CASA BOA', 1450, 10, 'Moradia'), ('condominio', 'Condomínio', 'BOLETO COND EDIFICIO SOL', 325.5, 10, 'Moradia'), ('energia', 'Energia', 'DEB AUT ENERGIA', 118.9, 15, 'Contas'), ('internet', 'Internet', 'DEB AUT INTERNET FIBRA', 99.9, 12, 'Contas'), ('video', 'Streaming de vídeo', 'STREAMING VIDEO', 39.9, 5, 'Assinaturas'), ('ia', 'Inteligência artificial', 'IA ASSINATURA', 84, 14, 'Assinaturas'), ('academia', 'Academia', 'ACADEMIA CENTRAL', 119.9, 5, 'Saúde'), ('estacionamento', 'Estacionamento', 'ESTACIONAMENTO CENTRAL', 260, 3, 'Transporte')]
def chave(s): return re.sub('[^a-z]+', '', s.lower())
def cena():
    tx = []; n = 0
    def banco(d, desc, v, cat, tipo='out'):
        nonlocal n
        if INI <= d <= HOJE: n += 1; tx.append({'id': f't{n}', 'type': tipo, 'desc': desc, 'amount': round(v, 2), 'cat': cat, 'date': iso(d), 'imp': f'p:cena-{n}', 'bank': 'Banco Teste'})
    m = INI.replace(day=1); i = 0
    while m <= HOJE:
        ult = (m.replace(day=28) + dt.timedelta(days=4)).replace(day=1) - dt.timedelta(days=1); d = lambda x: m.replace(day=min(x, ult.day)); p = [1, .92, 1.08, 1.2][i % 4]
        banco(d(7), 'SALARIO EMPRESA TESTE', 4200, 'Salário', 'in')
        for f in FIXOS: banco(d(f[4]), f[2], f[3], f[5])
        for k, v in enumerate([18.4, 23.9, 15.7, 31.2, 19.8, 26.5, 17.3, 22.6, 29.4]): banco(d(2 + k * 3), f'CORRIDA APP {k}', v * p, 'Transporte')
        for k, v in enumerate([86.3, 142.7, 64.9, 118.2, 97.4]): banco(d(3 + k * 5), 'MERCADO BOA PRACA', v * p, 'Mercado')
        for k, v in enumerate([38.5, 24.9, 61.8, 33.2, 47.6, 19.9]): banco(d(4 + k * 4), ['PIZZARIA DO LARGO', 'PADARIA NOVA', 'ENTREGA DE COMIDA'][k % 3], v * p, 'Restaurantes')
        banco(d(11), 'FARMACIA SAUDE', 42.6 * p, 'Saúde'); banco(d(18), 'CINEMA CENTRO', 58 * p, 'Lazer'); banco(d(17), 'LJ G JOGOS ONLINE', 27.9, 'Outros'); banco(d(6), 'PAGAMENTO FATURA CARTAO', 812.4, 'Transferências'); banco(d(19), 'TENIS ESPORTIVO', 189.9, 'Compras')
        m = ult + dt.timedelta(days=1); i += 1
    bills = [{'id': f[0], 'name': f[1], 'amount': f[3], 'day': f[4], 'cat': f[5], 'paid': {}, 'chaves': {chave(f[2]): 1}} for f in FIXOS]
    rec = ultimo_util(HOJE)[0]; vr = [{'id': 'ajustes', 'valor': 1800, 'recarga': 'util', 'acumula': True, 'inicio': iso(rec), 'saldoEm': iso(rec)}]; d = rec; k = 0
    while d <= HOJE:
        if d.weekday() < 5: vr.append({'id': f'v{k}', 'dia': iso(d), 'desc': 'Almoço', 'valor': 33 + k * 7 % 9, 'origem': 'app'})
        if k % 7 == 3: vr.append({'id': f'm{k}', 'dia': iso(d), 'desc': 'Mercado', 'valor': 171.5, 'origem': 'app'})
        d += dt.timedelta(days=1); k += 1
    bank = {'at': int(time.time() * 1000), 'con': [{'banco': 'Banco Teste', 'status': 'UPDATED', 'atualizadoEm': dt.datetime.now(dt.timezone.utc).strftime('%Y-%m-%dT%H:%M:%SZ')}], 'items': [{'id': 'c1', 'nome': 'Conta Banco Teste', 'tipo': 'conta', 'final': '0001', 'saldo': 1286.4}, {'id': 'k1', 'nome': 'Cartão Banco Teste', 'tipo': 'cartao', 'final': '0002', 'saldo': 934.7, 'vencimento': iso(HOJE + dt.timedelta(days=9))}],
            'inv': [{'id': 'i1', 'nome': 'CDB Banco Teste', 'tipo': 'Renda fixa', 'sub': 'CDB', 'taxa': '105% do CDI', 'idx': 'CDI', 'pct': 105, 'valor': 6240.35, 'bruto': 6318.2, 'aplicado': 5900, 'ir': 77.85, 'iof': 0, 'compra': iso(HOJE - dt.timedelta(days=253)), 'venc': iso(HOJE + dt.timedelta(days=473)), 'em': iso(HOJE), 'liq': iso(HOJE)}]}
    return {'tx': tx, 'bills': bills, 'fixos': [], 'vr': vr, 'ajustes': []}, bank
def ultimo_util(h):
    """(a recarga que passou, a próxima). Sem feriado: a cena só precisa ficar perto; quem sabe dos feriados é o núcleo."""
    def u(y, m): d = dt.date(y + m // 12, m % 12 + 1, 1) - dt.timedelta(days=1); return d - dt.timedelta(days=max(0, d.weekday() - 4))
    l = [u(h.year, h.month + k) if h.month + k > 0 else u(h.year - 1, 12 + h.month + k) for k in (-1, 0, 1)]; return [x for x in l if x <= h][-1], [x for x in l if x > h][0]
def docs(): return http('GET', '/api/docs')
def itens(mod): return (docs()['docs'].get(mod) or {}).get('items', [])
def put(mod, corpo):
    d = docs(); q = urllib.request.Request(nc.B + '/api/docs/' + mod, method='PUT', data=json.dumps(corpo).encode(), headers={'cookie': nc._cookie(), 'origin': nc.B, 'content-type': 'application/json', 'x-base-rev': str((d.get('revs') or {}).get(mod, 0))}); urllib.request.urlopen(q, timeout=30).read()
def semeia(**troca):
    c, b = cena(); c.update(troca)
    for m, l in c.items(): put(m, {'items': l, 'at': int(time.time() * 1000)})
    put('bank', b); urllib.request.urlopen(urllib.request.Request(nc.B + '/teste/taxas', method='POST', data=json.dumps(TAXAS).encode())).read()
def aj(k): return next((x.get(k) for x in itens('ajustes') if x['id'] == 'financas'), None)
def um(mod, i): return next((x for x in itens(mod) if x['id'] == i), None)
