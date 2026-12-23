"""Os roteiros que uma mudança pede, por mapa.txt.   quais.py <base> [--sufixo .ps1]   ou   quais.py --arquivos <lista...>
Conta o que mudou desde a base, dentro e fora de commit."""
import os, re, subprocess, sys
AQUI = os.path.dirname(os.path.abspath(__file__)); a = sys.argv[1:]; suf = ''
if '--sufixo' in a: i = a.index('--sufixo'); suf = a[i + 1]; del a[i:i + 2]
git = lambda *x: subprocess.run(['git', '-C', AQUI + '/../..', *x], capture_output=True, text=True, check=True).stdout.split('\n')
arquivos = a[1:] if a and a[0] == '--arquivos' else git('diff', '--name-only', a[0] if a else 'HEAD') + git('ls-files', '--others', '--exclude-standard')
regras = [(re.compile(l.split()[0]), l.split()[1:]) for l in open(AQUI + '/mapa.txt') if l.strip() and not l.startswith('#')]
saida = []
for f in arquivos:
    if not re.search(r'^android/(app|nucleo|desktop)/', f) or '/src/test/' in f:
        # um roteiro novo ou mudado também roda
        if re.match(r'ferramentas/roteiros/[^/]+\.(py|sh|ps1)$', f) and os.path.basename(f) not in ('comum.py', 'quais.py'): saida.append(os.path.basename(f))
        continue
    saida += [r for e, rs in regras if e.search(f) for r in rs] or ['essencial.py']
vistos = [r for r in dict.fromkeys(saida) if os.path.exists(f'{AQUI}/{r}') and r.endswith(suf)]
print('\n'.join(vistos))
