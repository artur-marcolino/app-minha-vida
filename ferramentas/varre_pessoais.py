# uso: python3 -I varre_pessoais.py <pasta do ramo> [commit]   (NOVO = ainda não é público; o resto já está no GitHub)
# Procura dados pessoais reais no que o GitHub ainda não tem. Termos vêm do banco do app, das memórias e dos perfis (só leitura). Separa o que já é público no remoto. Acusa o mesmo que a versão da skill minha-vida-hermes, em 7 s e 280 MB no lugar de 2 min e 1,4 GB: com isso não entra na fila do programa pesado.
import fcntl, functools, glob, hashlib, json, os, re, sqlite3, subprocess, sys, unicodedata
O = os.path.abspath(sys.argv[1]); H = os.path.expanduser('~'); REV = sys.argv[2] if len(sys.argv) > 2 else 'HEAD'
def git(*a, **k): return subprocess.run(['git', *a], cwd=O, capture_output=True, **k).stdout
def nor(s): return re.sub(r'\s+', ' ', ''.join(c for c in unicodedata.normalize('NFD', s.lower()) if unicodedata.category(c) != 'Mn'))
def ler(rev):
    """(caminho, número, texto) de cada arquivo que estes ramos alcançam, um de cada vez: tudo junto passava de 1 GB, e aí o vigia do notebook põe a varredura na fila do programa pesado."""
    objs = {}
    for l in git('rev-list', '--objects', '--stdin', input='\n'.join(rev).encode()).decode(errors='replace').splitlines():
        h, _, p = l.partition(' '); objs.setdefault(h, p)
    tp = git('cat-file', '--batch-check', input='\n'.join(objs).encode()).decode().splitlines()
    hs = [l.split()[0] for l in tp if l.split()[1] == 'blob' and int(l.split()[2]) < 3_000_000]
    p = subprocess.Popen(['git', 'cat-file', '--batch'], cwd=O, stdin=subprocess.PIPE, stdout=subprocess.PIPE)
    for h in hs:
        p.stdin.write((h + '\n').encode()); p.stdin.flush(); n = int(p.stdout.readline().split()[2]); d = p.stdout.read(n); p.stdout.read(1)
        if b'\0' in d[:4000]: continue
        yield objs[h], h, d.decode(errors='replace')
    p.stdin.close(); p.wait()
def publico():
    """(quantos, texto normalizado, só as palavras) do que já está no GitHub. Fica guardado e só cresce: a cada envio entra o que é novo. Sumiu um ramo de lá, refaz do zero, porque o que só ele tinha deixou de ser público."""
    pasta = H + '/.cache/varre-pessoais'; os.makedirs(pasta, 0o700, exist_ok=True); trava = open(pasta + '/trava', 'w'); fcntl.flock(trava, fcntl.LOCK_EX)
    agora = sorted(set(git('for-each-ref', '--format=%(objectname)', 'refs/remotes').decode().split())); eu = hashlib.sha256(open(__file__, 'rb').read() + O_git).hexdigest(); tem = []; n = 0
    try: g = json.load(open(pasta + '/tem.json')); tem, n = (g['ramos'], g['n']) if g['eu'] == eu and all(os.path.getsize(f'{pasta}/{x}') == g[x] for x in ('texto', 'palavras')) else ([], 0)
    except (OSError, ValueError, KeyError): pass
    if tem and git('rev-list', '-1', '--stdin', input='\n'.join([*tem, *('^' + x for x in agora)]).encode()).strip(): tem, n = [], 0
    if tem != agora:
        if os.path.exists(pasta + '/tem.json'): os.unlink(pasta + '/tem.json') # morreu no meio? A próxima refaz
        with open(pasta + '/texto', 'ab' if tem else 'wb') as f, open(pasta + '/palavras', 'ab' if tem else 'wb') as g:
            def poe(t): t = nor(t); f.write(t.encode(errors='replace') + b'\n'); g.write((' '.join(re.findall(r'[a-z0-9]+', t)) + ' ').encode())
            for _, _, t in ler([*agora, *('^' + x for x in tem)]): n += 1; poe(t)
            poe(git('log', '--format=%B', '--stdin', input='\n'.join([*agora, *('^' + x for x in tem)]).encode()).decode(errors='replace'))
        json.dump(dict(eu=eu, ramos=agora, n=n, texto=os.path.getsize(pasta + '/texto'), palavras=os.path.getsize(pasta + '/palavras')), open(pasta + '/tem.json', 'w'))
    return n, open(pasta + '/texto', 'rb').read(), open(pasta + '/palavras', 'rb').read()
O_git = git('rev-parse', '--path-format=absolute', '--git-common-dir'); ramos = git('for-each-ref', '--format=^%(objectname)', 'refs/remotes').decode().split()
n_velhos, V, VP = publico(); novos = list(ler([git('rev-parse', REV).decode().strip(), *ramos]))
msgs = [('mensagem do commit', c, git('log', '-1', '--format=%B', c).decode(errors='replace')) for c in git('rev-list', REV, '--not', '--remotes').decode().split()]
novos += msgs; N = [(p, h, nor(t)) for p, h, t in novos]
print(len(novos), 'textos novos,', n_velhos, 'textos já públicos')
c = sqlite3.connect(f'file:{H}/servidor/minha-vida/dados/banco.sqlite?mode=ro', uri=True); termos = {}; valores = {}; textos = []
def poe(s, de, mi=6):
    s = str(s).strip()
    if mi <= len(s) <= 90 and re.search('[A-Za-zÀ-ú]{3}', s): termos.setdefault(nor(s), de)
PULA = re.compile(r'^(id|cor|color|icon|icone|kind|tipo|type|rev|at|created|updated|date|data|start|end|due|dia|mod|status|rrule|tz|theme|freq|src|imp|uid|etag|hash|calendarId|calId|gid)$', re.I)
def anda(o, de, k=''):
    if isinstance(o, dict):
        for a, b in o.items(): anda(b, de, a)
    elif isinstance(o, list):
        for b in o: anda(b, de, k)
    elif isinstance(o, str):
        if len(o) > 90: textos.append((de, o))
        elif not PULA.match(k): poe(o, de)
    elif isinstance(o, (int, float)) and not isinstance(o, bool) and re.search('val|amount|preco|price|saldo|limit|total|cent', k, re.I) and abs(o) > 20: valores.setdefault(round(abs(float(o)), 2), de)
for m, d in c.execute('select mod, data from docs'): anda(json.loads(d), 'doc ' + m)
for (d,) in c.execute('select data from tx_items'): anda(json.loads(d), 'lançamento')
for (t,) in c.execute('select title from hermes_conv'): poe(t, 'título de conversa', 9)
for (t,) in c.execute('select titulo from hermes_trabalhos'): poe(t, 'título de agente', 12)
for (t,) in c.execute('select nome from hermes_arq'): poe(t, 'nome de arquivo', 9)
for e, n in c.execute('select email, name from owner'): poe(e, 'e-mail do dono'); poe(n, 'nome do dono')
for (e,) in c.execute('select endpoint from push_subs'): poe(e[-60:], 'endereço de aviso')
for (t,) in c.execute("select texto from hermes_runs where texto is not null"): textos.append(('mensagem dele na conversa', t))
for (t,) in c.execute("select saida from hermes_runs where saida is not null"): textos.append(('resposta da Rami', t))
for t in c.execute("select texto from hermes_recados"): textos.append(('recado', t[0]))
for f in glob.glob(H + '/.hermes/skills/perfil/*/**/*.md', recursive=True) + glob.glob(H + '/.hermes/memories/*.md'): textos.append((f.replace(H, '~'), open(f, errors='replace').read()))
import datetime as dt; hoje = dt.date.today() # os compromissos moram no Google, não no banco. Sem eles a varredura estaria incompleta: para aqui
for x, y in ((-90, 0), (1, 90)):
    r = subprocess.run(['python3', '-I', H + '/.hermes/hub/minha_vida.py', 'agenda', '--de', str(hoje + dt.timedelta(x)), '--ate', str(hoje + dt.timedelta(y))], capture_output=True, text=True)
    try: o = json.loads(r.stdout)
    except ValueError: o = {'erro': r.stdout + r.stderr}
    if isinstance(o, dict) and (o.get('erro') or o.get('error')): sys.exit('a agenda dele não veio: ' + str(o.get('erro') or o.get('error'))[:200])
    anda(o, 'agenda')
print(len(termos), 'nomes e títulos reais;', len(valores), 'valores de dinheiro;', len(textos), 'textos longos')
comum = 0; ach = {}
for t, de in termos.items():
    e = re.compile(r'(?<![a-z0-9])' + re.escape(t) + r'(?![a-z0-9])')
    l = [(p, h[:8]) for p, h, x in N if t in x and e.search(x)]
    if l: ach[t] = (de, t.encode() in V, l)
print('\n== nomes e títulos iguais aos reais'); 
for t, (de, pub, l) in sorted(ach.items(), key=lambda x: (x[1][1], x[1][0])): print('já público' if pub else 'NOVO      ', '|', de, '|', t, '|', len(l), '|', '; '.join(f'{p}[{h}]' for p, h in l[:3]))
print('\n== valores de dinheiro com centavos ou quatro dígitos')
for v, de in sorted(valores.items()):
    cent = round(v * 100) % 100
    if not cent and (v < 1000 or v % 100 == 0): continue
    br = f'{v:,.2f}'.replace(',', '_').replace('.', ',').replace('_', '.'); fs = {br, f'{v:.2f}', br.replace('.', '')} | ({f'{int(v)}', f'{int(v):,}'.replace(',', '.')} if not cent else {f'{v:g}'}) | {str(round(v * 100))} if v > 100 else {br, f'{v:.2f}'}
    l = [(p, h[:8], f) for p, h, x in N for f in fs if f in x and re.search(r'(?<![\d.,])' + re.escape(f) + r'(?![\d]|[.,]\d)', x)]
    if l: print(de, '|', br, '| público' if any(re.search((r'(?<![\d.,])' + re.escape(f) + r'(?![\d]|[.,]\d)').encode(), V) for f in fs) else '| NOVO', '|', '; '.join(f'{p}[{h}] "{f}"' for p, h, f in l[:3]))
print('\n== frases de 8 palavras seguidas iguais às de conversas, memórias e perfis')
pal = lambda s: re.findall(r'[a-z0-9]+', nor(s)); ind = {}
for p, h, x in N:
    w = re.findall(r'[a-z0-9]+', x)
    for i in range(len(w) - 7): ind.setdefault(' '.join(w[i:i + 8]), (p, h[:8]))
nova = functools.cache(lambda g: g.encode() not in VP) # a mesma frase aparece em muitas conversas, e cada procura lê tudo o que é público
tres = {tuple(g.split(' ', 3)[:3]) for g in ind}; tot = {} # as três primeiras palavras já descartam quase tudo, sem montar a frase
for de, t in textos:
    w = pal(t); u = None
    for i, x in enumerate(zip(w, w[1:], w[2:])):
        if x not in tres or i > len(w) - 8: continue
        g = ' '.join(w[i:i + 8])
        if g in ind and nova(g):
            k = (de, *ind[g]); tot.setdefault(k, []).append(g)
for (de, p, h), g in sorted(tot.items(), key=lambda x: (x[0][0], -len(x[1]))): print(de, '|', p, h, '|', len(g), '|', g[0], '...', g[-1][-40:])
