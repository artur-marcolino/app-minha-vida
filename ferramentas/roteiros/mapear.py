"""Junta o que "bancada.sh mapear" mediu: que linhas do app (JaCoCo) e do servidor (V8) cada pedaço de roteiro executou.   mapear.py <pasta das medidas> <saída.json>"""
import bisect, collections, glob, json, os, re, subprocess, sys, tempfile
from concurrent.futures import ThreadPoolExecutor
RAIZ = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__)))); pasta, saida = sys.argv[1:]
JAVA = os.path.expanduser('~/Android/jdk/bin/java'); CLI = os.path.expanduser('~/Android/filas/jacococli-0.8.14.jar')
CLASSES = [RAIZ + '/android/app/build/intermediates/built_in_kotlinc/debug/compileDebugKotlin/classes', RAIZ + '/android/nucleo/build/classes/kotlin/main']
fontes = {}
for base in ('android/app/src/main/kotlin/', 'android/nucleo/src/main/kotlin/'):
    for f in glob.glob(RAIZ + '/' + base + '**/*.kt', recursive=True): fontes[f[len(RAIZ + '/' + base):]] = f[len(RAIZ) + 1:]
def do_app(execs):
    with tempfile.TemporaryDirectory() as t:
        r = subprocess.run([JAVA, '-jar', CLI, 'report', *execs, *[x for c in CLASSES for x in ('--classfiles', c)], '--xml', t + '/r.xml'], capture_output=True, text=True)
        if r.returncode: sys.exit('jacoco: ' + r.stderr[-500:])
        s = open(t + '/r.xml').read()
    out = {}
    for p, corpo in re.findall(r'<package name="([^"]+)">(.*?)</package>', s, re.S):
        for f, b in re.findall(r'<sourcefile name="([^"]+)">(.*?)</sourcefile>', corpo, re.S):
            l = [int(n) for n, ci in re.findall(r'<line nr="(\d+)" mi="\d+" ci="(\d+)"', b) if int(ci)]
            if l and f'{p}/{f}' in fontes: out[fontes[f'{p}/{f}']] = l
    return out
def do_servidor(arqs):
    out = collections.defaultdict(set)
    for a in arqs:
        for r in json.load(open(a))['result']:
            f = re.sub(r'^file://' + re.escape(RAIZ) + '/', '', r['url'])
            if not re.match(r'(src|servidor)/', f): continue
            t = open(f'{RAIZ}/{f}').read(); ini = [0] + [i + 1 for i, c in enumerate(t) if c == '\n']; vivo = bytearray(len(t) + 1)
            for fn in r['functions']:
                for g in fn['ranges']: vivo[g['startOffset']:g['endOffset']] = bytes([1 if g['count'] else 0]) * (g['endOffset'] - g['startOffset'])
            for n, i in enumerate(ini):
                fim = ini[n + 1] - 1 if n + 1 < len(ini) else len(t); j = i + len(t[i:fim]) - len(t[i:fim].lstrip())
                if j < fim and vivo[(j + fim) // 2]: out[f].add(n + 1)
    return {k: sorted(v) for k, v in out.items()}
def faixas(l):
    r = []
    for x in l:
        if r and x == r[-1][1] + 1: r[-1][1] = x
        else: r.append([x, x])
    return r
tempos = dict(l.rstrip().split('\t') for l in open(pasta + '/tempos.txt')); por = collections.defaultdict(list)
for f in sorted(os.listdir(pasta)):
    if '--' in f and os.path.getsize(f'{pasta}/{f}') > 200: por[':'.join(f.split('--')[:2])].append(f'{pasta}/{f}')
def um(n): return n, dict(s=float(tempos.get(n, 0)), linhas={f: faixas(l) for f, l in {**do_app([x for x in por[n] if x.endswith('.exec')]), **do_servidor([x for x in por[n] if x.endswith('.json')])}.items()})
ordem = [n for n in tempos if n in por]
with ThreadPoolExecutor(4) as ex: blocos = dict(ex.map(um, ordem))
json.dump(dict(commit=subprocess.run(['git', '-C', RAIZ, 'rev-parse', 'HEAD'], capture_output=True, text=True).stdout.strip(), blocos=blocos), open(saida, 'w'))
print(f'{len(blocos)} pedaços, {len(set(f for b in blocos.values() for f in b["linhas"]))} arquivos, {sum(b["s"] for b in blocos.values()):.0f} s de roteiros')
