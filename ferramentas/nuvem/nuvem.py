#!/usr/bin/env python3
"""Os testes do notebook em máquinas Linux do GitHub, de graça (o repositório é público). Quem usa é ferramentas/bancada.sh, sozinho; à mão, só para olhar ou desligar.
  nuvem.py rodar <pasta> [servidor] [app] [celular <roteiro[@11][:pedaços]>...]   manda ESTA pasta (com o que ainda não tem commit), espera e traz em <pasta>: saídas, fotos das falhas e placar.txt
        saída 0: passou   1: falhou, com o nome do que falhou   75: não rodou ou não terminou (trava, rede, GitHub fora): rode no notebook. 75 nunca é falha do app
  nuvem.py ver [n]                     as últimas rodadas e o tempo de cada parte
  nuvem.py desligar [motivo] | ligar   nada mais vai para a nuvem, até ligar
Antes de sair, a foto dos arquivos passa pela trava de segredo e de dado pessoal (ferramentas/enviar.sh nuvem). Nenhum segredo existe lá; servidor, Hermes e Google são os de mentira da bancada."""
import datetime, glob, json, os, re, shutil, subprocess, sys, tempfile, time
AQUI = os.path.dirname(os.path.realpath(__file__)); RAIZ = os.path.dirname(os.path.dirname(AQUI)); CASA = os.path.expanduser('~'); FILAS = os.environ.get('MV_FILAS', f'{CASA}/Android/filas')
REPO = 'artur-marcolino/app-minha-vida'; DESLIGADO = f'{FILAS}/nuvem-desligada'; REGISTRO = f'{FILAS}/nuvem.jsonl'; NAO = 75; LIMITE = 2700
APP = [dict(nome='celular', tarefas=[':app:testDebugUnitTest', ':novo:testDebugUnitTest']), dict(nome='computador', tarefas=[':nucleo:test', ':desktop:test'])]
class Nao(Exception): pass          # não deu para usar a nuvem: segue no notebook
def diz(*a): print(*a, flush=True)
def gh(caminho, prazo=60):
    for i in range(6):
        try: r = subprocess.run(['gh', 'api', f'repos/{REPO}/{caminho}'], capture_output=True, text=True, timeout=prazo)
        except subprocess.TimeoutExpired: continue
        if r.returncode == 0: return json.loads(r.stdout)
        time.sleep(5 + 5 * i)
    raise Nao('o GitHub não respondeu')
T = lambda s: datetime.datetime.fromisoformat(s.replace('Z', '+00:00')).timestamp()
def anotar(**d):
    with open(REGISTRO, 'a') as f: f.write(json.dumps(dict(em=time.strftime('%Y-%m-%dT%H:%M:%S%z'), pasta=RAIZ, **d), ensure_ascii=False) + '\n')

def maquinas(roteiros):
    """Um roteiro por máquina. O nome da máquina é o do roteiro; o mesmo roteiro partido em dois ganha número."""
    l, visto = [], {}
    for r in roteiros:
        n, _, p = r.partition(':'); base, _, a = n.partition('@')
        if not os.path.isfile(f'{RAIZ}/ferramentas/roteiros/{base}.py') or a not in ('', '11') or not re.fullmatch(r'[\w,]*', p): raise Nao(f'roteiro que a nuvem não roda: {r}')
        visto[n] = visto.get(n, 0) + 1; l.append(dict(nome=n.replace('@', '-') + (f'-{visto[n]}' if visto[n] > 1 else ''), android=a or '17', roteiros=[r]))
    return l
def rodar(pasta, servidor=False, app=False, roteiros=(), defeitos=(), defeitos_celular=(), nota=''):
    if os.path.exists(DESLIGADO): raise Nao('desligada no notebook')
    t0 = time.time(); shutil.rmtree(pasta, ignore_errors=True); os.makedirs(pasta)
    pedido = dict(servidor=servidor, app=APP if app else [], celular=maquinas(roteiros), defeitos=list(defeitos), defeitos_celular=list(defeitos_celular), em=round(t0))
    with tempfile.NamedTemporaryFile('w', suffix='.json', delete=False) as f: json.dump(pedido, f, ensure_ascii=False)
    try: r = subprocess.run([f'{RAIZ}/ferramentas/enviar.sh', 'nuvem', f.name], capture_output=True, text=True, timeout=1500)
    except subprocess.TimeoutExpired: raise Nao('o envio não terminou em 25 min')
    finally: [os.unlink(x) for x in (f.name, f.name + '.revisao') if os.path.exists(x)]
    m = re.search(r'^enviado ([0-9a-f]{40})$', r.stdout, re.M)
    if not m: raise Nao(('a trava barrou o envio: ' if r.returncode == 4 else 'o envio não saiu: ') + (r.stdout + r.stderr).strip()[-600:])
    sha = m[1]; t1 = time.time(); diz(f'nuvem: enviado em {t1 - t0:.0f} s'); run = None
    while time.time() - t1 < LIMITE:
        l = [x for x in gh(f'actions/runs?head_sha={sha}&per_page=20')['workflow_runs'] if x['name'] == 'nuvem']
        if l: run = l[0]
        elif time.time() - t1 > 180: raise Nao('o GitHub não começou a rodada em 3 min')
        if run and run['status'] == 'completed': break
        time.sleep(6)
    else: raise Nao(f"não terminou em {LIMITE // 60} min: https://github.com/{REPO}/actions/runs/{run and run['id']}")
    t2 = time.time(); js = gh(f"actions/runs/{run['id']}/jobs?per_page=100")['jobs']
    if not js or run['conclusion'] in ('cancelled', 'startup_failure', 'action_required'): raise Nao(f"a rodada não valeu ({run['conclusion']}): {run['html_url']}")
    subprocess.run(['gh', 'run', 'download', str(run['id']), '-R', REPO, '-D', pasta], capture_output=True, timeout=300); placar, ruim, sem = [], 0, 0
    for j in js:
        if j['name'] in ('plano',): continue
        s = T(j['completed_at']) - T(j['started_at']) if j.get('completed_at') and j.get('started_at') else 0; saida = f"{pasta}/{j['name'].replace(' ', '-')}/saida.txt"; txt = open(saida, errors='replace').read() if os.path.exists(saida) else ''
        if j['conclusion'] == 'success': placar.append(f"passou   {s:4.0f} s  {j['name']}"); continue
        if j['conclusion'] == 'skipped': continue
        passo = next((p['name'] for p in j['steps'] if p['conclusion'] == 'failure'), '')
        # só conta como falha do app o que chegou a testar: placar do roteiro, prova do Gradle com nome, ou os testes do servidor. Máquina que não montou é 75
        achou = re.findall(r'^(?:FALHOU|CONFERIR) .*$', txt, re.M) or sorted(set(re.findall(r'^(.+ > .+) FAILED$', txt, re.M))) or re.findall(r'^e: .*$', txt, re.M)[:5]
        if j['name'] == 'servidor' and re.search('npm (test|ci)|tsc', passo) or achou: ruim += 1; placar.append(f"FALHOU   {s:4.0f} s  {j['name']}: " + (' | '.join(achou)[:700] or passo))
        else: sem += 1; placar.append(f"NÃO RODOU {s:3.0f} s  {j['name']}: parou em «{passo}»")
    d = dict(resultado='falhou' if ruim else 'nao_terminou' if sem else 'passou', envio=round(t1 - t0, 1), nuvem=round(t2 - t1, 1), total=round(time.time() - t0, 1), rodada=run['id'], maquinas=len(js), pedido={k: v for k, v in pedido.items() if k != 'app'}, nota=nota,
        partes=[[j['name'], round(T(j['started_at']) - T(run['created_at'])), round(T(j['completed_at']) - T(j['started_at'])), j['conclusion']] for j in js if j.get('completed_at') and j['conclusion'] != 'skipped'])
    anotar(**d); open(f'{pasta}/placar.txt', 'w').write('\n'.join(placar) + '\n'); json.dump(d, open(f'{pasta}/rodada.json', 'w'), ensure_ascii=False); diz('\n'.join(placar)); diz(f"nuvem: {d['resultado']}, {d['total'] / 60:.1f} min (envio {d['envio'] / 60:.1f}, máquinas {d['nuvem'] / 60:.1f}). {run['html_url']}")
    if ruim: return 1
    if sem: raise Nao('parte das máquinas não chegou a testar')
    return 0

if __name__ == '__main__':
    a = sys.argv[1:]; os.makedirs(FILAS, exist_ok=True)
    try:
        if a[:1] == ['rodar'] and len(a) > 2:
            k = {}; o = a[2:]
            for x in ('defeitos', 'defeitos-celular', 'nota'):
                for y in [y for y in o if y.startswith(f'--{x}=')]: o.remove(y); v = y.split('=', 1)[1]; k[x.replace('-', '_')] = v if x == 'nota' else v.split(',')
            i = o.index('celular') if 'celular' in o else len(o)
            try: sys.exit(rodar(a[1], 'servidor' in o[:i], 'app' in o[:i], o[i + 1:], **k))
            except Nao: raise
            except Exception as e: raise Nao(f'tropecei ({e!r})') # erro deste programa nunca vira falha do app
        if a[:1] == ['ver']:
            for l in open(REGISTRO).read().splitlines()[-int((a[1:] or ['5'])[0]):]:
                d = json.loads(l); diz(d['em'][5:16], d['resultado'], f"{d.get('total', 0) / 60:.1f} min", d.get('motivo', '') or ' '.join(f'{n}={s}s' for n, _, s, _ in d['partes']))
            sys.exit(0)
        if a[:1] == ['desligar']: open(DESLIGADO, 'w').write(' '.join(a[1:]) or 'pela Rami'); diz('nada mais vai para a nuvem'); sys.exit(0)
        if a[:1] == ['ligar']: os.path.exists(DESLIGADO) and os.unlink(DESLIGADO); diz('ligada'); sys.exit(0)
    except Nao as e: anotar(resultado='voltou', motivo=str(e)[:400]); diz(f'nuvem: {e}'); sys.exit(NAO)
    diz(__doc__); sys.exit(2)
