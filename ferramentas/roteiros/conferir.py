"""Lê um roteiro do emulador antes de ligar qualquer coisa: nome que não existe, expressão de busca quebrada, conferência com os argumentos trocados. Leva menos de 1 s.   conferir.py <roteiro.py>...
Nas 7 funções de 23 a 26/12, erros assim custaram voltas inteiras no celular simulado (até 13 min cada), porque só apareciam no meio delas.
Não confere o que o roteiro prova: isso só se vê rodando, e vendo falhar com o defeito."""
import ast, builtins, os, re, sys
AQUI = os.path.dirname(os.path.abspath(__file__))
DE_FORA = {'__file__', '__name__', '__doc__', 'sys', 'os'}

def modulo(nome):
    for p in (f'{AQUI}/{nome}.py', f'{AQUI}/../{nome}.py'):
        if os.path.exists(p): return p
def nomes_de(p, vistos=()):
    """O que "from <módulo> import *" traz: os nomes sem _ do nível de cima, também os que ele mesmo importou."""
    if not p or p in vistos: return set()
    a = ast.parse(open(p).read()); s = set()
    for n in ast.walk(a):
        if isinstance(n, ast.ImportFrom) and any(x.name == '*' for x in n.names): s |= nomes_de(modulo(n.module), (*vistos, p))
    return {x for x in s | definidos(a) if not x.startswith('_')}
def definidos(a):
    s = set()
    for n in ast.walk(a):
        if isinstance(n, (ast.FunctionDef, ast.AsyncFunctionDef, ast.ClassDef)): s.add(n.name)
        if isinstance(n, ast.Name) and isinstance(n.ctx, (ast.Store, ast.Del)): s.add(n.id)
        if isinstance(n, (ast.Import, ast.ImportFrom)): s |= {(x.asname or x.name).split('.')[0] for x in n.names if x.name != '*'}
        if isinstance(n, ast.arg): s.add(n.arg)
        if isinstance(n, ast.ExceptHandler) and n.name: s.add(n.name)
        if isinstance(n, (ast.Global, ast.Nonlocal)): s |= set(n.names)
        if isinstance(n, (ast.MatchAs, ast.MatchStar)) and n.name: s.add(n.name)
    return s
def usado_antes(a, blocos):
    """@bloco roda na hora em que é lido: o que ele usa do nível de cima precisa vir antes dele no arquivo."""
    onde = {}
    for n in a.body:
        for x in ([n.name] if isinstance(n, (ast.FunctionDef, ast.ClassDef)) else [t.id for t in ast.walk(n) if isinstance(t, ast.Name) and isinstance(t.ctx, ast.Store)] if isinstance(n, (ast.Assign, ast.AnnAssign)) else []): onde.setdefault(x, n.lineno)
    funcs = {n.name: n for n in a.body if isinstance(n, ast.FunctionDef)}
    for b in blocos:
        ver, vistos = [b], set()
        while ver:
            f = ver.pop(); locais = definidos(ast.Module(body=f.body, type_ignores=[])) | {x.arg for x in ast.walk(f) if isinstance(x, ast.arg)}
            for x in ast.walk(f):
                if isinstance(x, ast.Name) and isinstance(x.ctx, ast.Load) and x.id in onde and x.id not in locais and x.id not in vistos:
                    vistos.add(x.id)
                    if onde[x.id] > b.lineno: yield x.lineno, f'«{x.id}» só é criado na linha {onde[x.id]}, depois do pedaço «{b.name}», que roda ao ser lido'
                    elif x.id in funcs: ver.append(funcs[x.id])

def conferir(p):
    t = open(p).read()
    try: a = ast.parse(t)
    except SyntaxError as e: return [(e.lineno or 0, f'não é Python: {e.msg}')]
    ruins, tem = [], definidos(a) | set(dir(builtins)) | DE_FORA; estrelas = [n.module for n in ast.walk(a) if isinstance(n, ast.ImportFrom) and any(x.name == '*' for x in n.names)]
    if any(not modulo(m) for m in estrelas): return [] # módulo que não é daqui: não dá para saber os nomes dele
    for m in estrelas: tem |= nomes_de(modulo(m))
    for n in ast.walk(a):
        if isinstance(n, ast.Name) and isinstance(n.ctx, ast.Load) and n.id not in tem: ruins.append((n.lineno, f'«{n.id}» não existe'))
        if isinstance(n, ast.Call) and isinstance(n.func, ast.Attribute) and isinstance(n.func.value, ast.Name) and n.func.value.id == 're' and n.args and isinstance(n.args[0], ast.Constant) and isinstance(n.args[0].value, str):
            try: re.compile(n.args[0].value)
            except re.error as e: ruins.append((n.lineno, f'busca quebrada: {e}'))
            if '\x08' in n.args[0].value: ruins.append((n.lineno, 'a busca tem \\b fora de r\'...\': vira outro caractere e nunca acha'))
        # ok(nome, valor) em comum.py, ok(valor, frase) em novo_comum.py: trocados, a frase conta como verdade e a prova passa sempre
        if isinstance(n, ast.Call) and isinstance(n.func, ast.Name) and n.func.id == 'ok' and 'ok' not in {f.name for f in ast.walk(a) if isinstance(f, ast.FunctionDef)} and len(n.args) >= 2:
            texto = [isinstance(x, (ast.Constant, ast.JoinedStr)) and not (isinstance(x, ast.Constant) and not isinstance(x.value, str)) for x in n.args[:2]]
            if 'novo_comum' in estrelas and texto[0] and not texto[1] or 'comum' in estrelas and texto[1] and not texto[0]: ruins.append((n.lineno, 'ok() com os argumentos trocados: passaria sempre'))
    if 'comum' in estrelas: ruins += usado_antes(a, [n for n in a.body if isinstance(n, ast.FunctionDef) and any(isinstance(d, ast.Name) and d.id == 'bloco' for d in n.decorator_list)])
    return sorted(set(ruins))
if __name__ == '__main__':
    n = 0
    for p in sys.argv[1:]:
        for l, m in conferir(p): n += 1; print(f'{os.path.basename(p)}, linha {l}: {m}')
    sys.exit(1 if n else 0)
