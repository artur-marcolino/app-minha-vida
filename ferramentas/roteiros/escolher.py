"""Que pedaços do emulador provam a mudança.   escolher.py <base> [mapa.json]
Não adivinha pelo nome do arquivo: usa o que "bancada.sh mapear" MEDIU, isto é, os pedaços que de fato executaram as linhas mexidas desde a base (dentro e fora de commit).
As áreas críticas (aprovação, dados, login, atualização) rodam sempre, mudem ou não. Escreve em stdout "<roteiro.py> <pedaços ou *>"; a explicação vai para stderr."""
import collections, json, os, re, subprocess, sys
AQUI = os.path.dirname(os.path.abspath(__file__)); RAIZ = os.path.dirname(os.path.dirname(AQUI)); base = sys.argv[1]; arq = sys.argv[2] if len(sys.argv) > 2 else os.path.expanduser('~/Android/filas/mapa.json')
SEMPRE = {'essencial': '*', 'avisos': ['preparar', 'aprovar_com_toque_duplo', 'recusar'], 'sistema': ['login_pelo_navegador', 'atualizar'], 'vaivem': ['sessao_vencida', 'por_cima']}
INTEIROS = {'essencial', 'agenda', 'agentes', 'habitos', 'plano'} # curtos, e um pedaço continua o outro
DE_TODOS = 8 # linha que mais pedaços do que isto executam é peça compartilhada: bastam os mais baratos, cada um de um roteiro
diz = lambda *a: print(*a, file=sys.stderr)
git = lambda *x: subprocess.run(['git', '-C', RAIZ, *x], capture_output=True, text=True, check=True).stdout
mapa = json.load(open(arq)); blocos = mapa['blocos']; feito = mapa['commit']
VAZIA = re.compile(r'\s*(import\b.*|package\b.*|//.*|/?\*.*|)$') # não executa: import, comentário, linha em branco
def trechos(de, para=None):
    """{arquivo: [(linha antiga, quantas, linha nova, quantas)]}"""
    out = collections.defaultdict(list); f = None; cheio = {}
    for l in git('diff', '-U0', '--no-renames', de, *([para] if para else []), '--', 'android', 'src', 'servidor', 'ferramentas').split('\n'):
        if l.startswith('--- '): f = l[6:] if l.startswith('--- a/') else None
        elif l.startswith('+++ '): f = l[6:] if l.startswith('+++ b/') else f; out[f]
        elif l.startswith('@@') and f: a, b, c, d = re.match(r'@@ -(\d+)(?:,(\d+))? \+(\d+)(?:,(\d+))? @@', l).groups(); t = (int(a), int(b or 1), int(c), int(d or 1)); out[f].append(t)
        elif l[:1] in '+-' and l and f and out[f] and not VAZIA.match(l[1:]): cheio[f, out[f][-1]] = 1
    return out if para else collections.defaultdict(list, {f: [t for t in ts if (f, t) in cheio] for f, ts in out.items()})
mudou = trechos(base); desvio = trechos(feito, base)
def no_mapa(f, n):
    """A linha n da base, na numeração de quando o mapa foi medido."""
    d = 0
    for a, qa, c, qc in desvio.get(f, []):
        if n >= c + max(qc, 1): d = a + qa - c - qc if qa and qc else (a + 1 if not qa else a + qa) - (c + qc if qc else c + 1)
        elif n >= c and qc: return a # linha mudada depois do mapa: o começo do trecho
    return n + d
quem = collections.defaultdict(lambda: collections.defaultdict(set)) # arquivo -> linha -> pedaços
for nome, b in blocos.items():
    for f, fx in b['linhas'].items():
        for a, z in fx:
            for n in range(a, z + 1): quem[f][n].add(nome)
CODIGO = re.compile(r'(android/(app|nucleo)/src/main/kotlin/|src/|servidor/).*\.(kt|js|mjs)$'); escolhidos = {}; motivo = collections.defaultdict(set); sem = []; app = False
for f, ts in mudou.items():
    if re.match(r'ferramentas/roteiros/[^/]+\.py$', f):
        n = os.path.basename(f)[:-3]
        if n not in ('comum', 'quais', 'mapear', 'escolher') and os.path.exists(f'{RAIZ}/{f}'): escolhidos[n] = '*'; motivo[n].add('o roteiro mudou')
        continue
    if re.match(r'android/(app|nucleo)/src/main/|src/client/|src/|servidor/|android/[^/]*$|android/app/[^/]*$', f): app = app or not f.startswith('src/client/')
    if not CODIGO.match(f) or f.startswith('src/client/'):
        if re.match(r'android/(app/src/main/|app/[^/]*$|gradle|[^/]*\.kts)', f): sem.append(f + ' (não é código: só a completa prova)')
        continue
    linhas = quem.get(f)
    if not linhas: sem.append(f + (' (arquivo novo)' if not subprocess.run(['git', '-C', RAIZ, 'cat-file', '-e', f'{base}:{f}'], capture_output=True).returncode == 0 else ' (nenhum pedaço passa por aqui)')); continue
    for a, qa, c, qc in ts:
        # só acréscimo: vale quem executa a linha de cima ou a de baixo. A linha pode ser comentário: vai até a vizinha executada
        alvo = range(a, a + qa) if qa else (a, a + 1); l = {no_mapa(f, n) for n in alvo}; b = set().union(*[linhas.get(n, set()) for n in l])
        for longe in range(1, 7):
            if b: break
            b = linhas.get(min(l) - longe, set()) | linhas.get(max(l) + longe, set())
        if not b: sem.append(f'{f}:{a}'); continue
        if len(b) > DE_TODOS:
            baratos = {}
            for n in sorted(b, key=lambda n: blocos[n]['s']): baratos.setdefault(n.split(':')[0], n)
            b = set(sorted(baratos.values(), key=lambda n: blocos[n]['s'])[:4])
        for n in b: r, p = n.split(':'); motivo[n].add(f'{os.path.basename(f)}:{a}'); escolhidos[r] = '*' if r in INTEIROS or escolhidos.get(r) == '*' else sorted({*escolhidos.get(r, []), p})
if not app and not escolhidos: diz('a mudança não chega ao app: nada a rodar no emulador'); sys.exit(0)
total = 0
if app:
    for r, ps in SEMPRE.items(): escolhidos[r] = '*' if ps == '*' or escolhidos.get(r) == '*' else [p for p in dict.fromkeys(n.split(':')[1] for n in blocos if n.startswith(r + ':')) if p in ps or p in escolhidos.get(r, [])]
for r in sorted(escolhidos, key=lambda r: ('o roteiro mudou' not in motivo[r], r)): # a prova própria primeiro: é onde o erro costuma estar
    ps = escolhidos[r]
    if ps != '*': ps = [p for p in dict.fromkeys(n.split(':')[1] for n in blocos if n.startswith(r + ':')) if p in ps]
    print(r + '.py', ps if ps == '*' else ','.join(ps)); s = sum(b['s'] for n, b in blocos.items() if n.startswith(r + ':') and (ps == '*' or n.split(':')[1] in ps)); total += s
    pq = sorted({m for n, ms in motivo.items() if n == r or n.startswith(r + ':') for m in ms}); diz(f"  {r}: {'inteiro' if ps == '*' else ', '.join(ps)} ({s:.0f} s){'  por ' + ', '.join(pq[:6]) if pq else '  área crítica'}")
diz(f'cerca de {total:.0f} s no emulador, de {sum(b["s"] for b in blocos.values()):.0f} s da completa')
for x in dict.fromkeys(sem): diz(f'  ATENÇÃO, nenhum roteiro executa: {x}. Escreva a prova desta função e veja-a falhar antes')
