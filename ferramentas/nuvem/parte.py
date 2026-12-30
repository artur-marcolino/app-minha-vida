"""O que cada máquina do GitHub faz (.github/workflows/nuvem.yml). O pedido vem em pedido.json, escrito por nuvem.py:
  {"servidor": true, "app": [{"nome": "computador", "tarefas": [":nucleo:test"]}], "celular": [{"nome": "avisos", "android": "17", "roteiros": ["avisos"]}], "defeitos": ["d01"]}
Nada aqui fala com o notebook nem conhece dado do dono: servidor, Hermes e Google são de mentira, os da bancada."""
import glob, json, os, re, shutil, subprocess, sys, time
AQUI = os.path.dirname(os.path.abspath(__file__)); RAIZ = os.path.dirname(os.path.dirname(AQUI)); os.chdir(RAIZ)
P = json.load(open(f'{AQUI}/pedido.json')); APK = f'{RAIZ}/apk/novo-debug.apk'
CASA = {k: v for k, v in os.environ.items() if k != 'CI'} # com CI, o Gradle daqui desliga o relógio parado e as fotos (é assim no Windows). Nesta máquina vale o mesmo que no notebook
def roda(cmd, log, **amb):
    """Mostra e guarda. Devolve a saída do comando."""
    with open(log, 'a') as f:
        p = subprocess.Popen(cmd, env={**CASA, **amb}, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True, errors='replace')
        for l in p.stdout: sys.stdout.write(l); sys.stdout.flush(); f.write(l)
    return p.wait()
def gradle(tarefas):
    os.makedirs('saida', exist_ok=True)
    for i in range(6): # baixar o Gradle, na primeira vez, às vezes responde erro
        if subprocess.run(['./android/gradlew', '-p', 'android', '--version'], env=CASA, stdout=subprocess.DEVNULL).returncode == 0: break
        time.sleep(10 * (i + 1))
    return roda(['./android/gradlew', '-p', 'android', '--continue', *tarefas], 'saida/saida.txt', JAVA_HOME=os.environ['JAVA_HOME'])
def parte(tipo, nome): return next(x for x in P[tipo] if x['nome'] == nome)
o = sys.argv[1]
if o == 'plano':
    for k in ('app', 'celular'): print(f"{k}={json.dumps(P.get(k) or [], ensure_ascii=False)}")
    print('servidor=' + ('true' if P.get('servidor') else 'false'))
elif o == 'defeitos': # o código com defeito nunca vai ao repositório: nasce aqui, nesta máquina, e some com ela
    for d in P.get(sys.argv[2] if len(sys.argv) > 2 else 'defeitos') or []: 
        s = open(f'{AQUI}/plantar/{d}.patch').read(); fim = re.search(r'^--- (.+)$', s, re.M)[1]; onde = [x for x in subprocess.run(['git', 'ls-files', 'android'], capture_output=True, text=True).stdout.split('\n') if x.endswith('/' + fim)]
        como = {x: re.sub(r'^(---|\+\+\+) .+$', lambda m: f"{m[1]} {'a' if m[1] == '---' else 'b'}/{x}", s, flags=re.M) for x in onde}; servem = [t for t in como.values() if subprocess.run(['git', 'apply', '--check'], input=t, text=True, capture_output=True).returncode == 0]
        if len(servem) != 1: sys.exit(f'{d}: {fim} serve em {len(servem)} lugares')
        print('plantando', d, flush=True); subprocess.run(['git', 'apply'], input=servem[0], text=True, check=True)
elif o == 'gradle': sys.exit(gradle(sys.argv[2:]))
elif o == 'app':
    r = gradle(parte('app', sys.argv[2])['tarefas'])
    for f in glob.glob('android/*/build/test-results/*/*.xml') + glob.glob('android/*/build/fotos/*_compare.png'):
        d = 'saida/' + f.removeprefix('android/'); os.makedirs(os.path.dirname(d), exist_ok=True); shutil.copy(f, d)
    sys.exit(r)
elif o == 'ligar': # o "usar" da bancada liga, espera sossegar e deixa ligado
    amb = {} if sys.argv[2] == '17' else {'MV_ANDROID': sys.argv[2]}; os.makedirs('saida', exist_ok=True); t = time.time()
    r = roda(['ferramentas/bancada.sh', 'usar', 'true'], 'saida/ligar.txt', **amb); print(f'emulador: {time.time() - t:.0f} s, saída {r}'); sys.exit(r)
elif o == 'esperar-app':
    api = lambda c: json.loads(subprocess.run(['gh', 'api', f"repos/{os.environ['GITHUB_REPOSITORY']}/actions/runs/{os.environ['GITHUB_RUN_ID']}/{c}"], capture_output=True, text=True).stdout or '{}'); t = time.time()
    while time.time() - t < 1200:
        if api('artifacts?name=apk').get('total_count'): break
        if any(j['name'] == 'app de teste' and j['conclusion'] in ('failure', 'cancelled') for j in api('jobs?per_page=100').get('jobs', [])): sys.exit('o app de teste não compilou')
        time.sleep(4)
    else: sys.exit('o app de teste não chegou em 20 min')
    subprocess.run(['gh', 'run', 'download', os.environ['GITHUB_RUN_ID'], '-R', os.environ['GITHUB_REPOSITORY'], '-n', 'apk', '-D', 'apk'], check=True); print(f'esperei o app {time.time() - t:.0f} s')
elif o == 'celular':
    os.makedirs('saida/fotos', exist_ok=True); r = roda(['ferramentas/bancada.sh', 'roteiros', *parte('celular', sys.argv[2])['roteiros']], 'saida/saida.txt', MV_APK=APK, MV_FOTOS=f'{RAIZ}/saida/fotos')
    for f in ('servidor.log', 'emulador.log'): os.path.exists(p := os.path.expanduser(f'~/Android/filas/{f}')) and shutil.copy(p, 'saida/' + f)
    sys.exit(r)
else: sys.exit(__doc__)
