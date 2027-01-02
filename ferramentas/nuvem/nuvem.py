#!/usr/bin/env python3
"""Os testes do notebook em máquinas Linux do GitHub, de graça (o repositório é público). Quem usa é ferramentas/bancada.sh, sozinho; à mão, só para olhar ou desligar.
  nuvem.py rodar <pasta> [servidor] [app] [celular <roteiro[@11][:pedaços]>...]   manda ESTA pasta (com o que ainda não tem commit), espera e traz em <pasta>: saídas, fotos das falhas e placar.txt
        --tarefas=<json>: no lugar das provas do app inteiras, só estas tarefas do Gradle
        --encolhido: os roteiros usam o app encolhido, como o que se publica (é o da noite)   --inteiros: cada roteiro pedido é uma máquina, sem dividir os longos outra vez
        partes.tsv: cada parte (o que foi pedido, resultado, segundos, o que falhou)
        saída 0: passou   1: falhou, com o nome do que falhou   75: não rodou nada (trava, rede, GitHub fora): rode no notebook. 75 nunca é falha do app
        passou.txt: os roteiros pedidos que passaram inteiros
        falta.txt: as partes que não rodaram lá, porque a máquina não chegou a testar ou porque são do notebook ("servidor", "app <tarefas do Gradle>" ou o roteiro). O notebook roda só essas
  nuvem.py aceita <roteiro[@11][:pedaços]>   sai com 0 se alguma parte dele roda lá
  nuvem.py cancelar <pasta>            para a rodada que "rodar <pasta>" mandou e não terminou
  nuvem.py ver [n]                     as últimas rodadas e o tempo de cada parte
  nuvem.py pode                        sai com 0 se vale tentar agora: ligada, e o GitHub não estava atrasado há pouco
  nuvem.py desligar [motivo] | ligar   nada mais vai para a nuvem, até ligar
Antes de sair, a foto dos arquivos passa pela trava de segredo e de dado pessoal (ferramentas/enviar.sh nuvem). Nenhum segredo existe lá; servidor, Hermes e Google são os de mentira da bancada."""
import datetime, glob, json, os, re, shutil, subprocess, sys, tempfile, time
AQUI = os.path.dirname(os.path.realpath(__file__)); RAIZ = os.path.dirname(os.path.dirname(AQUI)); CASA = os.path.expanduser('~'); FILAS = os.environ.get('MV_FILAS', f'{CASA}/Android/filas')
PLANTAR = os.environ.get('MV_DEFEITOS', f'{CASA}/Documentos/plantao/testes-na-nuvem/defeitos') # para medir a própria bancada: rodar ... --defeitos=d01,d02 (testes do app) --defeitos-celular=d15 (o app dos roteiros)
REPO = 'artur-marcolino/app-minha-vida'; DESLIGADO = f'{FILAS}/nuvem-desligada'; REGISTRO = f'{FILAS}/nuvem.jsonl'; NAO = 75; LIMITE = 2700; COMECAR = int(os.environ.get('MV_NUVEM_COMECAR', '300')); DE_NOVO = 1800 # segundos: sem nenhuma máquina começar em COMECAR, volta para o notebook, e por DE_NOVO ninguém tenta outra vez
APP = [dict(nome='celular', tarefas=[':app:testDebugUnitTest', ':novo:testDebugUnitTest']), dict(nome='computador', tarefas=[':nucleo:test', ':desktop:test'])]
class Nao(Exception): pass          # não deu para usar a nuvem: segue no notebook
def diz(*a): print(*a, flush=True)
def gh(caminho, prazo=60):
    for i in range(6):
        try: r = subprocess.run(['gh', 'api', f'repos/{REPO}/{caminho}'], capture_output=True, text=True, timeout=prazo)
        except subprocess.TimeoutExpired: continue
        if r.returncode == 0: return json.loads(r.stdout)
        time.sleep(5 + 5 * i)
    raise Fora('o GitHub não respondeu')
def pode():
    if os.path.exists(DESLIGADO): raise Nao('desligada no notebook')
    try: ult = json.loads(open(REGISTRO).read().splitlines()[-1])
    except (OSError, IndexError, ValueError): return
    if ult.get('fora') and time.time() - ult['fora'] < DE_NOVO: raise Nao('o GitHub estava fora ou atrasado há pouco')
def cancelar(pasta):
    """Quem desiste de esperar para também a rodada: o notebook vai refazer aquelas provas, e as duas não correm juntas."""
    try: sha = open(f'{pasta}/enviado').read().strip()
    except OSError: return
    try:
        for x in gh(f'actions/runs?head_sha={sha}&per_page=20')['workflow_runs']:
            if x['status'] != 'completed': subprocess.run(['gh', 'api', '-X', 'POST', f"repos/{REPO}/actions/runs/{x['id']}/cancel"], capture_output=True, timeout=60); diz(f"nuvem: parei a rodada {x['id']}")
        os.unlink(f'{pasta}/enviado')
    except (Nao, OSError, subprocess.TimeoutExpired) as e: diz(f'nuvem: não consegui parar a rodada ({e})')
def comecou(run):
    """Alguma máquina já pegou uma parte? Com mais partes que máquinas (29 para 20, a noite), a rodada inteira aparece como «na fila» enquanto sobra parte esperando, mesmo com 20 trabalhando. «plano» é só a divisão."""
    return bool(run) and (run['status'] == 'in_progress' or any(j['name'] != 'plano' and j['status'] in ('in_progress', 'completed') for j in gh(f"actions/runs/{run['id']}/jobs?per_page=100")['jobs']))
class Fora(Nao): pass               # o defeito é do lado de lá: não adianta insistir
T = lambda s: datetime.datetime.fromisoformat(s.replace('Z', '+00:00')).timestamp()
def anotar(**d):
    with open(REGISTRO, 'a') as f: f.write(json.dumps(dict(em=time.strftime('%Y-%m-%dT%H:%M:%S%z'), pasta=RAIZ, **d), ensure_ascii=False) + '\n')

SO_AQUI = {'novo_pecas', 'novo_voz'} # gestos de décimos de segundo saem tortos numa máquina que varia (falhou nas 2 rodadas em que foi); a voz tem emulador próprio
PEDACO_AQUI = {'novo_inteiro': {'fluidez'}, 'novo_notas': {'imagem'}, 'novo_agenda': {'dia'}, 'novo_chat': {'fila'}, 'novo_pagina': {'mesa'}} # idem, só um pedaço. Entra aqui o que der FALHOU, ou tropeçar em mais de 1 rodada em 3; motivo e saída de cada um em docs/nativo/NUVEM.md. fluidez mede velocidade, e a de lá muda de máquina para máquina. O resto do roteiro vai
LONGOS = {'avisos', 'novo_agenda', 'novo_chat', 'novo_colar', 'novo_financas', 'novo_inteiro', 'novo_mesa', 'novo_notas', 'novo_pagina', 'novo_porta', 'novo_quadro'} # mais de uns 3 min lá: divididos em duas máquinas, para nenhuma segurar o resultado
def pedacos(base):
    """Os nomes que MV_SO aceita, na ordem do arquivo."""
    s = open(f'{RAIZ}/ferramentas/roteiros/{base}.py').read()
    return [n.strip('_') for n in dict.fromkeys([*re.findall(r'^@bloco\ndef (\w+)', s, re.M), *(n for l in re.findall(r'^(?:TODOS|PARTES) = \[(.*?)\]', s, re.M) for n in l.split(', ')), *re.findall(r"^if quer\('(\w+)'\)", s, re.M)])]
def maquinas(roteiros, dividir=True):
    """Um roteiro por máquina, ou meio, se é longo. [(o que foi pedido, a máquina)]"""
    l = []; usados = {}
    for r in roteiros:
        n, _, p = r.partition(':'); base, _, a = n.partition('@')
        if not os.path.isfile(f'{RAIZ}/ferramentas/roteiros/{base}.py') or a not in ('', '11') or base in SO_AQUI or not re.fullmatch(r'[\w,]*', p): raise Nao(f'roteiro que a nuvem não roda: {r}')
        ps = p.split(',') if p else pedacos(base) if base in LONGOS else []; meio = (len(ps) + 1) // 2
        partes = [ps[:meio], ps[meio:]] if dividir and base in LONGOS and len(ps) > 3 else [p.split(',') if p else []]
        for k, x in enumerate(partes):
            nome = n.replace('@', '-') + (f'-{k + 1}' if len(partes) > 1 else ''); usados[nome] = usados.get(nome, 0) + 1; nome += f'-m{usados[nome]}' if usados[nome] > 1 else '' # duas máquinas nunca com o mesmo nome
            l.append((r, dict(nome=nome, android=a or '17', roteiros=[n + (':' + ','.join(x) if x else '')])))
    return l
def separar(roteiros):
    """(o que vai, os pedaços que ficam no notebook)"""
    vai, fica = [], []
    for r in roteiros:
        n, _, p = r.partition(':'); aqui = PEDACO_AQUI.get(n, set())
        if not aqui: vai.append(r); continue
        ps = p.split(',') if p else pedacos(n); fora = [x for x in ps if x in aqui]; dentro = [x for x in ps if x not in aqui]
        if dentro: vai.append(n + ':' + ','.join(dentro) if fora else r)
        if fora: fica.append(n + ':' + ','.join(fora))
    return vai, fica
def rodar(pasta, servidor=False, app=False, roteiros=(), defeitos=(), defeitos_celular=(), nota='', de_novo=False, tarefas=None, encolhido=False, inteiros=False):
    pode(); t0 = time.time(); roteiros, fica = separar(roteiros); divisao = maquinas(roteiros, not inteiros); shutil.rmtree(pasta, ignore_errors=True); os.makedirs(pasta)
    provas = [dict(nome='avulso', tarefas=tarefas)] if tarefas else APP
    pedido = dict(servidor=servidor, app=[] if not app else [{**x, 'tarefas': [y for t in x['tarefas'] for y in (t, '--rerun')]} for x in APP] if de_novo and not tarefas else provas, celular=[m for _, m in divisao], defeitos=list(defeitos), defeitos_celular=list(defeitos_celular), encolhido=encolhido, em=round(t0))
    with tempfile.NamedTemporaryFile('w', suffix='.json', delete=False) as f: json.dump(pedido, f, ensure_ascii=False)
    remendos = tempfile.mkdtemp()
    for d in dict.fromkeys([*defeitos, *defeitos_celular]): # só pasta/arquivo: o caminho inteiro quem acha é a máquina de lá (parte.py)
        s = re.sub(r'^(diff --git|index) .*\n', '', open(f'{PLANTAR}/{d}.patch').read(), flags=re.M); open(f'{remendos}/{d}.patch', 'w').write(re.sub(r'^(---|\+\+\+) [ab]/.*?([^/\n]+/[^/\n]+)$', r'\1 \2', s, flags=re.M))
    try: r = subprocess.run([f'{RAIZ}/ferramentas/enviar.sh', 'nuvem', f.name, *sorted(glob.glob(remendos + '/*'))], capture_output=True, text=True, timeout=1500)
    except subprocess.TimeoutExpired: raise Nao('o envio não terminou em 25 min')
    finally: shutil.rmtree(remendos, ignore_errors=True); [os.unlink(x) for x in (f.name, f.name + '.revisao') if os.path.exists(x)]
    m = re.search(r'^enviado ([0-9a-f]{40})$', r.stdout, re.M)
    if not m: raise Nao(('a trava barrou o envio: ' if r.returncode == 4 else 'o envio não saiu: ') + (r.stdout + r.stderr).strip()[-600:])
    sha = m[1]; open(f'{pasta}/enviado', 'w').write(sha); t1 = time.time(); diz(f'nuvem: enviado em {t1 - t0:.0f} s'); run = None; avisei = 0; viva = False
    while time.time() - t1 < LIMITE:
        l = [x for x in gh(f'actions/runs?head_sha={sha}&per_page=20')['workflow_runs'] if x['name'] == 'nuvem']
        if l: run = l[0]
        if run and run['status'] == 'completed': break
        if not viva and time.time() - t1 > COMECAR and not (viva := comecou(run)): # são 20 máquinas ao mesmo tempo para todos os agentes: atrás de rodada nossa é fila, não é defeito do GitHub
            nossas = [x for x in gh('actions/runs?status=in_progress&per_page=50')['workflow_runs'] if not run or x['id'] != run['id']]
            if not run or not nossas: cancelar(pasta); raise Fora(f'nenhuma máquina do GitHub começou em {COMECAR // 60} min')
            if not avisei: avisei = 1; diz(f'nuvem: na fila do GitHub, atrás de {len(nossas)} rodada(s) nossa(s)')
        time.sleep(6)
    else: cancelar(pasta); raise Nao(f"não terminou em {LIMITE // 60} min: https://github.com/{REPO}/actions/runs/{run and run['id']}")
    os.path.exists(f'{pasta}/enviado') and os.unlink(f'{pasta}/enviado'); t2 = time.time(); js = gh(f"actions/runs/{run['id']}/jobs?per_page=100")['jobs']
    if not js or run['conclusion'] in ('cancelled', 'startup_failure', 'action_required'): raise Nao(f"a rodada não valeu ({run['conclusion']}): {run['html_url']}")
    parte = {'servidor': 'servidor', **{f"app {x['nome']}": 'app ' + ' '.join(x['tarefas']) for x in pedido['app']}, **{f"celular {x['nome']}": x['roteiros'][0] for x in pedido['celular']}}; falta = []
    subprocess.run(['gh', 'run', 'download', str(run['id']), '-R', REPO, '-D', pasta], capture_output=True, timeout=300); placar, ruim, sem = [], 0, 0; tabela = []; tab = lambda j, r, s, x='': j['name'] in parte and tabela.append('\t'.join([parte[j['name']], r, f'{s:.0f}', re.sub(r'[\t\n]', ' ', x)]))
    for j in js:
        if j['name'] in ('plano',): continue
        s = T(j['completed_at']) - T(j['started_at']) if j.get('completed_at') and j.get('started_at') else 0; saida = f"{pasta}/{j['name'].replace(' ', '-')}/saida.txt"; txt = (open(saida, errors='replace').read() if os.path.exists(saida) else ''); txt = txt.split('== de novo, só o que falhou\n')[-1] if j['name'].startswith('app ') else txt
        if j['conclusion'] == 'success':
            c = os.path.dirname(saida) + '/conferir.txt'; tab(j, 'passou', s, 'falhou uma vez e passou na repetição: ' + ', '.join(x.rsplit('.', 1)[-1] for x in open(c).read().split()) if os.path.exists(c) else ''); placar.append(f"passou   {s:4.0f} s  {j['name']}" + (' (falhou uma vez e passou na repetição: ' + ', '.join(x.rsplit('.', 1)[-1] for x in open(c).read().split()) + ')' if os.path.exists(c) else '')); continue
        if j['conclusion'] == 'skipped': continue
        passo = next((p['name'] for p in j['steps'] if p['conclusion'] == 'failure'), '')
        # só conta como falha do app o que chegou a testar: placar do roteiro, prova do Gradle com nome, ou os testes do servidor. Máquina que não montou é 75
        achou = re.findall(r'^(?:FALHOU|CONFERIR) .*$', txt, re.M) or sorted(set(re.findall(r'^(.+ > .+) FAILED$', txt, re.M))) or re.findall(r'^e: .*$', txt, re.M)[:5]
        if j['name'] == 'servidor' and re.search('npm (test|ci)|tsc', passo) or achou: ruim += 1; tab(j, 'CONFERIR' if achou and all(x.startswith('CONFERIR') for x in achou) else 'FALHOU', s, ' | '.join(re.sub(r'^(?:FALHOU|CONFERIR) .*?  \((.*)\)$', r'\1', x) for x in achou)[:900] or passo); placar.append(f"{'CONFERIR' if achou and all(x.startswith('CONFERIR') for x in achou) else 'FALHOU  '} {s:4.0f} s  {j['name']}: " + (' | '.join(achou)[:700] or passo))
        else:
            sem += 1; falta += [parte[j['name']]] if j['name'] in parte else []; tab(j, 'NÃO RODOU', s, passo); placar.append(f"NÃO RODOU {s:3.0f} s  {j['name']}: parou em «{passo}»")
    d = dict(resultado='falhou' if ruim else 'nao_terminou' if sem else 'passou', envio=round(t1 - t0, 1), nuvem=round(t2 - t1, 1), total=round(time.time() - t0, 1), rodada=run['id'], maquinas=len(js), pedido={k: v for k, v in pedido.items() if k != 'app'}, nota=nota,
        partes=[[j['name'], round(T(j['started_at']) - T(run['created_at'])), round(T(j['completed_at']) - T(j['started_at'])), j['conclusion']] for j in js if j.get('completed_at') and j['conclusion'] != 'skipped'])
    anotar(**d); open(f'{pasta}/placar.txt', 'w').write('\n'.join(placar) + '\n'); json.dump(d, open(f'{pasta}/rodada.json', 'w'), ensure_ascii=False); diz('\n'.join(placar)); diz(f"nuvem: {d['resultado']}, {d['total'] / 60:.1f} min (envio {d['envio'] / 60:.1f}, máquinas {d['nuvem'] / 60:.1f}). {run['html_url']}")
    open(f'{pasta}/partes.tsv', 'w').write(''.join(x + '\n' for x in tabela))
    foi = {j['name'] for j in js if j['conclusion'] == 'success'}; open(f'{pasta}/passou.txt', 'w').write(''.join(r + '\n' for r in roteiros if all(f"celular {m['nome']}" in foi for x, m in divisao if x == r))) # o roteiro pedido, com todas as metades dele
    open(f'{pasta}/falta.txt', 'w').write(''.join(x + '\n' for x in dict.fromkeys([*falta, *fica])))
    if not ruim and not any(p.startswith('passou') and 'app de teste' not in p for p in placar): raise Nao('nenhuma máquina chegou a testar')
    return 1 if ruim else 0

if __name__ == '__main__':
    a = sys.argv[1:]; os.makedirs(FILAS, exist_ok=True)
    try:
        if a[:1] == ['rodar'] and len(a) > 2:
            k = {}; o = a[2:]
            for x in ('defeitos', 'defeitos-celular', 'nota'):
                for y in [y for y in o if y.startswith(f'--{x}=')]: o.remove(y); v = y.split('=', 1)[1]; k[x.replace('-', '_')] = v if x == 'nota' else v.split(',')
            for y in [y for y in o if y.startswith('--tarefas=')]: o.remove(y); k['tarefas'] = json.loads(y.split('=', 1)[1])
            for x in ('encolhido', 'inteiros'):
                if f'--{x}' in o: o.remove(f'--{x}'); k[x] = True
            if '--de-novo' in o: o.remove('--de-novo'); k['de_novo'] = True # as provas do app rodam mesmo sem mudança: para medir
            i = o.index('celular') if 'celular' in o else len(o)
            try: sys.exit(rodar(a[1], 'servidor' in o[:i], 'app' in o[:i], o[i + 1:], **k))
            except Nao: raise
            except Exception as e: raise Nao(f'tropecei ({e!r})') # erro deste programa nunca vira falha do app
        if a[:1] == ['ver']:
            for l in open(REGISTRO).read().splitlines()[-int((a[1:] or ['5'])[0]):]:
                d = json.loads(l); diz(d['em'][5:16], d['resultado'], f"{d.get('total', 0) / 60:.1f} min", d.get('motivo', '') or ' '.join(f'{n}={s}s' for n, _, s, _ in d['partes']))
            sys.exit(0)
        if a[:1] == ['cancelar'] and len(a) > 1: [cancelar(x) for x in a[1:]]; sys.exit(0)
        if a[:1] == ['aceita']:
            try: vai, _ = separar(a[1:]); maquinas(vai); sys.exit(0 if vai else 1)
            except Nao: sys.exit(1)
        if a[:1] == ['pode']:
            try: pode(); sys.exit(0)
            except Nao as e: diz(f'nuvem: {e}'); sys.exit(NAO)
        if a[:1] == ['desligar']: open(DESLIGADO, 'w').write(' '.join(a[1:]) or 'pela Rami'); diz('nada mais vai para a nuvem'); sys.exit(0)
        if a[:1] == ['ligar']: os.path.exists(DESLIGADO) and os.unlink(DESLIGADO); diz('ligada'); sys.exit(0)
    except Nao as e: anotar(resultado='voltou', motivo=str(e)[:400], **({'fora': round(time.time())} if isinstance(e, Fora) else {})); diz(f'nuvem: {e}. Nada rodou lá: roda aqui'); sys.exit(NAO)
    diz(__doc__); sys.exit(2)
