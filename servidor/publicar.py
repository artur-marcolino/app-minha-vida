#!/usr/bin/env -S python3 -I
"""Publica o servidor do Minha Vida de ponta a ponta e para no primeiro problema, dizendo o que fazer.

  servidor/publicar.py --conferido-por "<quem conferiu e o que olhou>"    do ramo que vai ao ar, com tudo em commit
  servidor/publicar.py --voltar <commit>                                  volta, com a mesma vez e as mesmas contagens

Passos: confere se este ramo contém a versão publicada; os números das migrações; build e conferência; a vez de publicar; cópia do banco
conferida; ensaio da volta (tools/prova/ensaio-publicar.mjs); servidor/instalar.sh (que testa, troca e volta sozinho se não responder);
prova no ar (saúde, versão, arquivos iguais, nada sumiu do banco). No fim, uma linha com o resultado do GitHub.
Uma linha por passo; o resto vai para um arquivo. Leva uns 6 min: rode em segundo plano com aviso (ou timeout de 600 s), sem `timeout`
por fora. O conferente fica fora daqui. Saída 0: publicado e conferido; 1: parou (as últimas linhas dizem o que fazer).
"""
import argparse, datetime, fcntl, filecmp, hashlib, json, os, re, signal, sqlite3, subprocess, sys, tempfile, time, urllib.request

CASA_DONO = os.path.expanduser('~')
RAIZ = os.path.dirname(os.path.dirname(os.path.realpath(__file__)))
CASA = f'{CASA_DONO}/servidor/minha-vida'
BANCO = f'{CASA}/dados/banco.sqlite'
VEZ = f'{CASA_DONO}/.hermes/hub/publicar.lock'
REGISTROS = f'{CASA_DONO}/servidor/publicacoes'
COPIAS = f'{CASA_DONO}/backups/publicar'          # pasta própria: não empurra para fora as cópias diárias, que são guardadas por contagem
GUARDAR = 10
CONFERE = f'{CASA_DONO}/.hermes/skills/software-development/minha-vida-hermes/scripts/confere_ar.py'
SAUDE = 'http://127.0.0.1:8795/saude'
PODA_ANTIGA = 'NOT IN (SELECT id FROM hermes_conv ORDER BY updated DESC LIMIT ?)'   # a mesma marca de servidor/sem-poda.sh
# mudam sozinhas com o servidor ligado (sessão tem conta própria): linha que sai delas não é perda
VOLATEIS = {'sessions', 'login_codes', 'kv', 'd1_migrations', 'agente_log', 'controle_hist', 'push_deliveries', 'avisos_app',
            'porta_falas', 'porta_avisos', 'mesa_pecas', 'mesa_falas'}  # as da caixa única e da Mesa perdem linhas no uso normal

# Já aplicadas no banco do dono, e só o texto delas mudou depois, para a frase dele não ir ao repositório público (commit 43dedbd). Valem estes dois arquivos, com esta soma; qualquer outra edição continua recusada
TEXTO_TROCADO = {'0033_crivo.sql': '074c1cad6c7b2c91809f1c69a08272fbb213ee30817c8cd249d65b660577627a', '0034_oficina_direcao.sql': 'f172cce0d1ec6de0b320b15f0759a7732bf4c7fe08bb32634ff7bf62dc67b662'}

os.environ['PATH'] = f"{CASA_DONO}/servidor/node/bin:{os.environ.get('PATH', '/usr/bin:/bin')}"
registro = None
passo = ''


class Parou(Exception):
    def __init__(self, o_que, fazer):
        super().__init__(o_que)
        self.fazer = fazer


def anota(texto):
    if registro:
        registro.write(texto.rstrip('\n') + '\n')
        registro.flush()


def diz(texto):
    print(texto, flush=True)
    anota(texto)


def ok(texto):
    diz(f'{passo:<12} ok  {texto}')


def rodar(*cmd, env=None, prazo=1800, ate_o_fim=False):
    """Roda, guarda tudo no registro e devolve (código, saída). Nada espera para sempre: no prazo, o grupo inteiro morre.
    A saída vai para um arquivo, e o programa nasce em sessão própria: se este comando for interrompido, ele não fica pela metade.
    Com ate_o_fim (a instalação), a interrupção espera ele terminar."""
    anota(f"\n$ {' '.join(cmd)}")
    with tempfile.TemporaryFile() as f:
        try:
            p = subprocess.Popen(cmd, cwd=RAIZ, stdin=subprocess.DEVNULL, stdout=f, stderr=subprocess.STDOUT, env={**os.environ, **(env or {})}, start_new_session=True)
        except OSError as e:
            anota(str(e))
            return 127, str(e)
        fim, interrompido, estourou = time.time() + prazo, False, False
        while True:
            try:
                p.wait(timeout=max(0.1, fim - time.time()))
                break
            except subprocess.TimeoutExpired:
                estourou = True
                os.killpg(p.pid, signal.SIGKILL)
            except KeyboardInterrupt:
                interrompido = True
                if not ate_o_fim:
                    os.killpg(p.pid, signal.SIGKILL)
        f.seek(0)
        saida = f.read().decode(errors='replace')
    if estourou:
        saida += f'\npassou do prazo de {prazo} s e foi morto'
    anota(saida)
    if interrompido:
        raise KeyboardInterrupt
    return (124 if estourou else p.returncode), saida


def git(*a):
    codigo, saida = rodar('git', *a)
    if codigo:
        raise Parou(f"git {a[0]} falhou: {saida.strip()[-200:]}", 'confira a pasta do ramo e rode de novo')
    return saida.strip()


def no_ar():
    """A versão que responde agora, ou '' se ninguém responde."""
    try:
        with urllib.request.urlopen(SAUDE, timeout=5) as r:
            d = json.load(r)
        return d['versao'] if d.get('ok') else ''
    except Exception:
        return ''


def esperar_no_ar(prazo=20):
    """Depois de um restart o servidor leva um instante: o instalar.sh, ao voltar sozinho, sai sem esperar por ele."""
    fim = time.time() + prazo
    while True:
        v = no_ar()
        if v or time.time() > fim:
            return v
        time.sleep(1)


def comando_de_volta(v):
    return f'{RAIZ}/servidor/publicar.py --voltar {v}'


def banco_ro(arquivo=BANCO):
    return sqlite3.connect(f'file:{arquivo}?mode=ro', uri=True, timeout=30)


# ---------- retrato do banco: quais linhas existem (nunca o conteúdo), para saber se algo sumiu ----------
def retrato(agora=None):
    """Com o `agora` do retrato de antes, o corte de idade é o mesmo nos dois: linha que só envelheceu não conta como sumida."""
    db, agora, foto = banco_ro(), agora or int(time.time() * 1000), {}
    anexos = f'{CASA}/dados/arquivos'
    try:
        db.execute('BEGIN')  # uma foto só, mesmo com o servidor gravando
        for (t,) in db.execute("SELECT name FROM sqlite_master WHERE type = 'table' AND name NOT LIKE 'sqlite_%'").fetchall():
            colunas = db.execute(f'PRAGMA table_info("{t}")').fetchall()
            nomes = {c[1] for c in colunas}
            chave = [c[1] for c in sorted(colunas, key=lambda c: c[5]) if c[5]] or ['rowid']
            onde = ''
            if t == 'push_subs':
                chave = ['id', 'session_hash', 'created']  # endpoint e chaves são cifrados de novo a cada registro
            elif t == 'sessions':
                onde = f' WHERE expires > {agora + 600_000}'
            elif t == 'hermes_runs' and 'created' in nomes:
                onde = f' WHERE created > {agora - 6 * 86_400_000}'  # o servidor apaga as de mais de 7 dias
            elif t in VOLATEIS:
                continue
            foto[t] = {repr(l) for l in db.execute(f'SELECT {",".join(chr(34) + c + chr(34) for c in chave)} FROM "{t}"{onde}')}
        itens, revs = set(), {}
        for mod, dados, rev in db.execute('SELECT mod, data, rev FROM docs').fetchall():
            revs[mod] = rev
            try:
                doc = json.loads(dados)
            except ValueError:
                raise Parou(f'o documento "{mod}" do banco não é JSON', 'não publique: olhe o banco e as cópias antes')
            for nome, lista in (doc.items() if isinstance(doc, dict) else []):
                if isinstance(lista, list):
                    itens |= {f'{mod}.{nome}:{x["id"]}' for x in lista if isinstance(x, dict) and 'id' in x}
        arquivos = {f for f in os.listdir(anexos) if not f.startswith('.')} if os.path.isdir(anexos) else set()
        return {'tabelas': foto, 'itens': itens, 'revs': revs, 'arquivos': arquivos, 'agora': agora}
    finally:
        db.close()


def comparar(antes, depois):
    sumiu = []
    for t, linhas in antes['tabelas'].items():
        if t not in depois['tabelas']:
            sumiu.append(f'tabela {t} inteira')
        elif linhas - depois['tabelas'][t]:
            sumiu.append(f"{t}: {len(linhas - depois['tabelas'][t])} de {len(linhas)}")
    fora = antes['itens'] - depois['itens']
    if fora:
        sumiu.append(f"itens dos documentos: {len(fora)} ({', '.join(sorted({x.split(':')[0] for x in fora}))})")
    if antes['arquivos'] - depois['arquivos']:
        sumiu.append(f"arquivos anexados: {len(antes['arquivos'] - depois['arquivos'])} (as cópias deles ficam em ~/backups/app-arquivos)")
    sumiu += [f'documento {m} voltou de revisão' for m, r in antes['revs'].items() if depois['revs'].get(m, -1) < r]
    mais = sum(len(depois['tabelas'].get(t, set()) - l) for t, l in antes['tabelas'].items())
    return sumiu, sum(map(len, antes['tabelas'].values())), mais


# ---------- os passos ----------
def guardar_fora_do_rodizio(copia):
    """A cópia de antes de uma perda não pode ser empurrada para fora pelas próximas."""
    novo = f'{os.path.dirname(copia)}/perda-{os.path.basename(copia)}'
    os.rename(copia, novo)
    return novo


def conferir_dados(antes, copia, v):
    """Depois de instalar: para se algo sumiu, ou se não dá mais para ler o banco."""
    try:
        sumiu, total, mais = comparar(antes, retrato(antes['agora']))
    except Exception as e:
        sumiu, total, mais = [f'não consegui ler o banco depois da troca ({e})'], 0, 0
    if sumiu:
        raise Parou(f"SUMIRAM DADOS entre antes e depois: {'; '.join(sumiu)}. No ar: {esperar_no_ar(10) or 'SEM RESPOSTA'}",
                    f'se não foi o dono apagando agora, volte: {comando_de_volta(v)}  (a volta não devolve dados: eles estão em {guardar_fora_do_rodizio(copia)})')
    return total, mais


def pegar_a_vez():
    """A mesma trava de `flock publicar.lock`. Se quem chamou já está com ela (flock por fora), usa a dele em vez de esperar por si mesmo."""
    os.makedirs(os.path.dirname(VEZ), exist_ok=True)
    for n in os.listdir('/proc/self/fd'):
        try:
            if os.path.realpath(f'/proc/self/fd/{n}') == os.path.realpath(VEZ):
                fcntl.flock(int(n), fcntl.LOCK_EX | fcntl.LOCK_NB)
                return int(n), 0
        except OSError:
            pass
    fd, comeco = os.open(VEZ, os.O_RDWR | os.O_CREAT, 0o600), time.time()
    avisou = False
    while True:
        try:
            fcntl.flock(fd, fcntl.LOCK_EX | fcntl.LOCK_NB)
            return fd, time.time() - comeco
        except BlockingIOError:
            if not avisou:
                diz('             outro está publicando: espero a vez (até 30 min)')
                avisou = True
            if time.time() - comeco > 1800:
                raise Parou('a vez de publicar não abriu em 30 min', 'veja quem segura (`fuser -v ~/.hermes/hub/publicar.lock`) e rode de novo')
            time.sleep(2)


def copiar_banco(v):
    os.makedirs(COPIAS, mode=0o700, exist_ok=True)
    arq = f'{COPIAS}/banco-{datetime.datetime.now():%Y%m%d-%H%M%S}-{v}.sqlite'
    db = banco_ro()
    try:
        tabelas = db.execute("SELECT count(*) FROM sqlite_master WHERE type = 'table'").fetchone()[0]
        db.execute('VACUUM INTO ?', (arq,))
    finally:
        db.close()
    os.chmod(arq, 0o600)
    c = banco_ro(arq)
    try:
        inteiro = c.execute('PRAGMA integrity_check').fetchone()[0] == 'ok'
        na_copia = [t for (t,) in c.execute("SELECT name FROM sqlite_master WHERE type = 'table'")]
        linhas = sum(c.execute(f'SELECT count(*) FROM "{t}"').fetchone()[0] for t in na_copia)
    finally:
        c.close()
    if not inteiro or len(na_copia) != tabelas:
        raise Parou('a cópia do banco não passou na conferência', 'não publique: confira o disco e o banco (PRAGMA integrity_check)')
    for velha in sorted(f for f in os.listdir(COPIAS) if f.startswith('banco-') and f.endswith('.sqlite'))[:-GUARDAR]:
        os.remove(f'{COPIAS}/{velha}')
    return arq, linhas


def migracoes():
    aqui = sorted(f for f in os.listdir(f'{RAIZ}/migrations') if f.endswith('.sql'))
    db = banco_ro()
    try:
        feitas = {r[0] for r in db.execute('SELECT name FROM d1_migrations')}
    finally:
        db.close()
    somem = sorted(feitas - set(aqui))
    if somem:
        raise Parou(f"o banco já tem migração que o seu ramo não tem: {', '.join(somem)}", 'junte o ramo que a publicou (git branch -a --contains <o que está no ar>) e rode de novo')
    mudou = [f for f in aqui if f in feitas and os.path.exists(f'{CASA}/atual/migrations/{f}') and not filecmp.cmp(f'{RAIZ}/migrations/{f}', f'{CASA}/atual/migrations/{f}', shallow=False)]
    mudou = [f for f in mudou if TEXTO_TROCADO.get(f) != hashlib.sha256(open(f'{RAIZ}/migrations/{f}', 'rb').read()).hexdigest()]
    if mudou:
        raise Parou(f"migração já aplicada foi editada: {', '.join(mudou)}", 'devolva o arquivo ao que está no ar e ponha a mudança numa migração nova')
    novas = [f for f in aqui if f not in feitas]
    numero = lambda f: int(re.match(r'\d+', f).group()) if re.match(r'\d+', f) else 0
    maior = max(map(numero, feitas), default=0)
    ruins = [f for f in novas if numero(f) <= maior or sum(numero(g) == numero(f) for g in aqui) > 1]
    if ruins:
        raise Parou(f"número de migração repetido ou atrasado: {', '.join(ruins)} (o banco já vai na {maior:04d})", f'renomeie para {maior + 1:04d} em diante, teste e rode de novo')
    return novas


def diferencas(a, b):
    """Arquivos que não são iguais entre duas pastas."""
    lista = lambda p: {os.path.relpath(os.path.join(r, f), p) for r, _, fs in os.walk(p) for f in fs}
    x, y = lista(a), lista(b)
    return sorted((x ^ y) | {f for f in x & y if not filecmp.cmp(f'{a}/{f}', f'{b}/{f}', shallow=False)})


def versao_web(pasta):
    try:
        m = re.search(r"mv-v(\d+)", open(f'{pasta}/sw.js').read())
    except OSError:
        return None
    return int(m.group(1)) if m else None


def github():
    """Uma linha com as rodadas do GitHub para este commit ou, se não houver, para o ramo. Nunca segura a publicação."""
    try:
        r = subprocess.run(['git', 'remote', 'get-url', 'origin'], cwd=RAIZ, capture_output=True, text=True)
        repo = re.search(r'github\.com[:/](.+?)(\.git)?$', r.stdout.strip()).group(1)
        ramo = subprocess.run(['git', 'rev-parse', '--abbrev-ref', 'HEAD'], cwd=RAIZ, capture_output=True, text=True).stdout.strip()
        cabeca = subprocess.run(['git', 'rev-parse', 'HEAD'], cwd=RAIZ, capture_output=True, text=True).stdout.strip()
        foto = subprocess.run(['git', 'rev-parse', '-q', '--verify', f'refs/enviado/{cabeca}'], cwd=RAIZ, capture_output=True, text=True).stdout.strip()
        def rodadas(filtro):
            r = subprocess.run(['gh', 'api', f'repos/{repo}/actions/runs?{filtro}&per_page=30'], capture_output=True, text=True, timeout=20)
            if r.returncode:
                raise OSError(r.stderr)
            return json.loads(r.stdout)['workflow_runs']
        l, de = rodadas(f'head_sha={foto or cabeca}'), 'deste commit'
        if not l and ramo != 'HEAD':
            l = [x for b in (ramo, f'rapido/{ramo}', f'completo/{ramo}') for x in rodadas(f'branch={b}')]
            de = 'de um envio anterior do ramo, não deste commit'
        if not l:
            return 'GitHub: nenhuma rodada deste ramo'
        ultima = {}
        for x in sorted(l, key=lambda x: x['created_at']):
            ultima[x['name']] = x
        nomes = {'success': 'passou', 'failure': 'FALHOU', 'cancelled': 'cancelada'}
        return f"GitHub ({de}): " + '; '.join(f"{n} {nomes.get(x['conclusion'], x['conclusion'] or 'rodando')}" + (f" ({x['id']})" if x['conclusion'] == 'failure' else '') for n, x in sorted(ultima.items()))
    except Exception as e:
        anota(f'github: {e}')
        return 'GitHub: não consegui consultar'


def publicar(conferente):
    global passo
    passo = '1/8 ramo'
    if git('status', '--porcelain', '--untracked-files=no'):
        raise Parou('há mudança sem commit', 'faça o commit (ou desfaça) e rode de novo')
    # o instalar.sh monta a versão do que está no git, menos a web, que o build tira da pasta: arquivo solto ficaria de fora de um lado e iria ao ar do outro
    soltos = git('ls-files', '--others', '--exclude-standard', '--', 'src', 'servidor', 'migrations', 'public').splitlines()
    soltos += [f for f in git('ls-files', '--others', '--ignored', '--exclude-standard', '--', 'public').splitlines() if not f.startswith('public/estela-arte/')]
    if soltos:
        raise Parou(f"arquivo fora do git: {', '.join(soltos[:5])}" + (f' e mais {len(soltos) - 5}' if len(soltos) > 5 else ''), 'faça o commit dele (git add) ou tire da pasta, e rode de novo')
    c, v = git('rev-parse', '--short=10', 'HEAD'), no_ar()
    if not v:
        raise Parou('o servidor no ar não responde', 'veja `journalctl --user -u minha-vida-app` antes de publicar por cima')
    atual = os.path.basename(os.path.realpath(f'{CASA}/atual'))
    if atual != v:
        raise Parou(f'a pasta "atual" aponta para {atual}, mas quem responde é {v}: uma publicação ficou pela metade', f'deixe os dois iguais primeiro: {comando_de_volta(v)}')
    if c == v:
        raise Parou(f'{c} já é o que está no ar', 'nada a publicar')
    diz(f'publicar {c} por cima de {v} · conferido por: {conferente}')
    if rodar('git', 'cat-file', '-e', f'{v}^{{commit}}')[0]:
        raise Parou(f'não conheço o commit que está no ar ({v})', 'busque o ramo que o publicou e junte-o ao seu')
    if rodar('git', 'merge-base', '--is-ancestor', v, 'HEAD')[0]:
        raise Parou(f'ramo velho: o que está no ar ({v}) não está no seu', f'git merge {v} (guardando o comportamento dos dois lados), teste e rode de novo. Publicar assim desfaz o que outro publicou')
    # depois de uma volta, um ramo sem o conserto das vagas passa no teste acima e traria a poda de volta
    with open(f'{RAIZ}/src/hermes.js') as f:
        if PODA_ANTIGA in f.read():
            raise Parou('o seu src/hermes.js ainda tem a regra antiga que apagava conversas do dono na "Nova conversa"', 'junte o commit c017d00 (git merge c017d00526), teste e rode de novo')
    ok(f"o que está no ar é antepassado; {git('rev-list', '--count', v + '..HEAD')} commit(s) novo(s)")

    passo = '2/8 migrações'
    novas = migracoes()
    ok(f"novas: {', '.join(novas)}" if novas else 'nenhuma nova')

    passo = '3/8 build'
    if not os.path.isdir(f'{RAIZ}/node_modules'):
        raise Parou('falta node_modules', f'(cd {RAIZ} && npm ci) e rode de novo')
    if not os.path.isdir(f'{RAIZ}/public/estela-arte'):
        raise Parou('falta public/estela-arte (a publicação tiraria a arte do app)', f'copie a pasta de ~/Documentos/app-minha-vida-nativo/public/estela-arte para {RAIZ}/public/')
    for alvo in ('build', 'check'):
        codigo, saida = rodar('npm', 'run', '-s', alvo)
        if codigo:
            raise Parou(f'npm run {alvo} falhou: {saida.strip()[-300:]}', 'conserte, faça o commit e rode de novo')
    mudou = diferencas(f'{RAIZ}/dist', f'{CASA}/atual/dist')
    antes_v, agora_v = versao_web(f'{CASA}/atual/dist'), versao_web(f'{RAIZ}/dist')
    web = 'web igual à do ar' if not mudou else f'web muda ({len(mudou)} arquivo(s), mv-v{antes_v} → mv-v{agora_v})'
    if mudou and antes_v == agora_v:
        web += '. ATENÇÃO: a web mudou e o número em public/sw.js não subiu'
    ok(web)

    passo = '4/8 vez'
    _, espera = pegar_a_vez()
    if no_ar() != v:
        raise Parou(f'o que está no ar mudou enquanto eu preparava (agora {no_ar() or "sem resposta"}, era {v})', 'junte o novo ao seu ramo e rode de novo')
    ok('é a minha vez' + (f' (esperei {espera:.0f} s)' if espera else ''))

    passo = '5/8 cópia'
    copia, linhas = copiar_banco(v)
    ok(f'íntegra, {linhas} linhas: {copia}')

    passo = '6/8 volta'
    codigo, saida = rodar('node', '--no-warnings', 'tools/prova/ensaio-publicar.mjs', os.path.realpath(f'{CASA}/atual'), env={'MV_SEM_CLIENTES': '1'}, prazo=900)
    placar = re.findall(r'^\d+ certos, \d+ falha\(s\)', saida, re.M)
    if codigo or not placar:
        falhas = '; '.join(l[7:][:160] for l in saida.splitlines() if l.startswith('FALHA'))[:500] or saida.strip()[-300:]
        raise Parou(f'o ensaio da volta falhou: {falhas}', 'nada mudou no ar. Conserte e rode de novo; se a mudança de dados é de propósito, publique pelos passos da skill')
    ok(f'ensaio numa cópia: {placar[-1]}')

    passo = '7/8 instalar'
    antes, quando = retrato(), datetime.datetime.now().strftime('%Y-%m-%d %H:%M:%S')
    codigo, saida = rodar('bash', 'servidor/instalar.sh', ate_o_fim=True)
    for l in saida.splitlines():
        if l.startswith('ATENÇÃO'):
            diz(f'             {l}')
    conferir_dados(antes, copia, v)  # a versão que apaga e cai não pode passar sem ser vista
    if codigo:
        agora = esperar_no_ar()
        ar = f'o ar está em {agora}' if agora else 'O SERVIDOR NÃO RESPONDE'
        volta = '' if agora == v else f' Volte: {comando_de_volta(v)}'
        if re.search(r'^ℹ fail [1-9]', saida, re.M):
            quais = [l.split(' (')[0] for l in rodar('npm', 'test', env={'TZ': 'UTC'})[1].splitlines() if l.startswith('✖ ') and 'failing tests' not in l]
            raise Parou(f"testes falharam: {'; '.join(dict.fromkeys(q[2:] for q in quais))[:500] or 'não se repetiram na segunda rodada (instável?)'}. {ar}", 'conserte, faça o commit e rode de novo.' + volta)
        if 'voltei para' in saida:
            raise Parou(f'a versão {c} não respondeu e o instalar.sh voltou sozinho; {ar}', 'veja `journalctl --user -u minha-vida-app`, conserte e rode de novo.' + volta)
        raise Parou(f"instalar.sh falhou: {saida.strip().splitlines()[-1][:300] if saida.strip() else codigo}. {ar}", 'leia o registro, conserte e rode de novo.' + volta)
    testes = re.search(r'^ℹ pass (\d+)', saida, re.M)
    ok(f"{testes.group(1) + ' testes passaram; ' if testes else ''}instalar.sh trocou para {c}")

    passo = '8/8 no ar'
    time.sleep(8)  # quem sobe e cai logo depois já respondeu ao instalar.sh
    total, mais = conferir_dados(antes, copia, v)
    # o systemd religa sozinho quem cai (Restart=always) e zera a conta a cada restart pedido: religada é queda da versão nova
    religadas = rodar('systemctl', '--user', 'show', 'minha-vida-app.service', '-p', 'NRestarts', '--value')[1].strip()
    if esperar_no_ar(10) != c or religadas not in ('', '0') or rodar('systemctl', '--user', 'is-active', 'minha-vida-app.service')[1].strip() != 'active':
        caiu = f'caiu e foi religada {religadas} vez(es)' if religadas not in ('', '0') else 'parou de responder'
        raise Parou(f'a versão {c} respondeu à instalação e depois {caiu}', f'volte agora: {comando_de_volta(v)}  e veja `journalctl --user -u minha-vida-app`')
    arquivos = 'sem confere_ar.py'
    if os.path.exists(CONFERE):
        codigo, saida = rodar('python3', CONFERE, f'{RAIZ}/dist', prazo=600)
        if codigo:
            raise Parou(f'o endereço público não entrega o que foi instalado: {saida.strip()[-300:]}', f'confira o túnel e a porta; se for a versão nova: {comando_de_volta(v)}')
        arquivos = saida.strip().splitlines()[0]
    erros = [l for l in rodar('journalctl', '--user', '-u', 'minha-vida-app', '--since', quando, '--no-pager', '-o', 'cat')[1].splitlines() if re.search(r'\b(erro|error)\b|Error:', l, re.I)]
    ok(f'saúde e versão, serviço ativo; {arquivos}; nada sumiu ({total} linhas, {mais} novas)' + (f'; ATENÇÃO: {len(erros)} linha(s) de erro no log do serviço' if erros else ''))
    return c, v


def voltar(v):
    global passo
    passo = 'vez'
    pegar_a_vez()
    antes_no_ar = no_ar()
    ok('é a minha vez')
    # voltar é o socorro: banco ruim ou disco cheio avisam e não seguram a volta
    passo = 'cópia'
    copia, antes = '', None
    try:
        copia, linhas = copiar_banco(antes_no_ar or 'sem-resposta')
        ok(f'íntegra, {linhas} linhas: {copia}')
        antes = retrato()
    except Exception as e:
        diz(f'ATENÇÃO: não consegui copiar ou ler o banco ({e}); volto assim mesmo, sem comparar. Cópias de antes: {COPIAS} e ~/backups')
    passo = 'voltar'
    # o voltar.sh deste ramo, não o da versão no ar: o de uma versão antiga não protege as conversas, ou nem existe
    codigo, saida = rodar('bash', f'{RAIZ}/servidor/voltar.sh', v, ate_o_fim=True)
    for l in saida.splitlines():
        if l.startswith('ATENÇÃO'):
            diz(f'             {l}')
    agora = esperar_no_ar(10)
    if codigo or agora != v:
        raise Parou(f"o voltar.sh não deixou {v} no ar: {saida.strip().splitlines()[-1][:300] if saida.strip() else codigo}; o ar está em {agora or 'SEM RESPOSTA'}", 'veja `journalctl --user -u minha-vida-app` e as versões em ~/servidor/minha-vida/versoes')
    if antes is None:
        ok(f'no ar: {v}; SEM comparação de dados')
        return
    try:
        sumiu, total, mais = comparar(antes, retrato(antes['agora']))
    except Exception as e:
        sumiu, total, mais = [f'não consegui ler o banco ({e})'], 0, 0
    if sumiu:
        raise Parou(f"voltou para {v}, mas SUMIRAM DADOS: {'; '.join(sumiu)}", f'não publique mais nada; os dados de antes estão em {guardar_fora_do_rodizio(copia)}')
    ok(f'no ar: {v}; nada sumiu ({total} linhas, {mais} novas)')


def main():
    global registro
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument('--conferido-por', metavar='QUEM', help='quem conferiu o ramo (conferente de conversa nova) e o que olhou; obrigatório para publicar')
    p.add_argument('--voltar', metavar='COMMIT', help='volta o servidor para uma versão que já esteve no ar')
    a = p.parse_args()
    if not a.voltar and not (a.conferido_por or '').strip():
        print('PAROU antes de começar: falta --conferido-por "<quem conferiu e o que olhou>".\nFazer: passe o ramo a um conferente de conversa nova e só então publique. Nada mudou no ar.')
        return 1
    os.makedirs(REGISTROS, mode=0o700, exist_ok=True)
    arq = f'{REGISTROS}/{datetime.datetime.now():%Y%m%d-%H%M%S}.log'
    registro, comeco = open(arq, 'w'), time.time()
    signal.signal(signal.SIGTERM, signal.default_int_handler)  # quem mata o comando também recebe o relato do que ficou no ar
    signal.signal(signal.SIGHUP, signal.default_int_handler)
    try:
        if a.voltar:
            voltar(a.voltar)
        else:
            c, v = publicar(a.conferido_por.strip())
            diz(github())
            if os.path.exists(f'{CASA_DONO}/.hermes/hub/minha_vida.py') and not filecmp.cmp(f'{RAIZ}/servidor/rami/minha_vida.py', f'{CASA_DONO}/.hermes/hub/minha_vida.py', shallow=False):
                diz('ATENÇÃO: o minha_vida.py deste ramo é diferente do que a Rami usa: se os comandos mudaram, veja servidor/rami/instalar.sh')
            diz(f'PUBLICADO: {c} no ar (antes {v}). Falta com você: abrir o app com o login (só olhar) e anotar. Voltar: {comando_de_volta(v)}')
        diz(f'({time.time() - comeco:.0f} s; detalhe: {arq})')
        return 0
    except BaseException as e:  # também Ctrl-C e erro do próprio comando: quem chamou precisa saber o que ficou no ar
        if isinstance(e, Parou):
            o_que, fazer = str(e), e.fazer
        else:
            import traceback
            anota(traceback.format_exc())
            o_que = 'fui interrompido' if isinstance(e, KeyboardInterrupt) else f'o próprio comando falhou ({type(e).__name__}: {e})'
            fazer = 'leia o registro; confira o que está no ar antes de repetir'
        diz(f'PAROU em {passo or "começo"}: {o_que}')
        diz(f'Fazer: {fazer}')
        diz(f'No ar agora: {esperar_no_ar(10) or "SEM RESPOSTA"}. Detalhe: {arq}')
        return 1


if __name__ == '__main__':
    sys.exit(main())
