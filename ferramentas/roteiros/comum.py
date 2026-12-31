"""Peças dos roteiros do emulador. Rode sempre pela bancada: ferramentas/bancada.sh usar python3 ferramentas/roteiros/<nome>.py
MV_APK escolhe o APK (o completo usa o encolhido); MV_FOTOS, a pasta das fotos."""
import contextlib, datetime, difflib, io, json, os, re, subprocess, sys, time, traceback, types, urllib.error, urllib.request

RAIZ = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
sys.path.insert(0, RAIZ + '/ferramentas'); import emu as _emu
NOME = os.path.splitext(os.path.basename(sys.argv[0]))[0]
FOTOS = os.path.join(os.environ.get('MV_FOTOS') or os.path.expanduser('~/Android/filas/fotos'), NOME); os.makedirs(FOTOS, exist_ok=True)
B = 'http://127.0.0.1:8790'; PACOTE = 'app.minhavida.teste'; ADB = os.path.expanduser('~/Android/Sdk/platform-tools/adb')
certos, ruins, repetir, INICIO = [], [], [], time.time()

# ---------- servidor de teste ----------
class _SemVolta(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, *a, **k): return None
_ck = None
def cookie(novo=False):
    global _ck
    if novo or not _ck:
        try: r = urllib.request.build_opener(_SemVolta).open(B + '/auth/dev')
        except urllib.error.HTTPError as e: r = e
        _ck = [v.split(';')[0] for k, v in r.headers.items() if k.lower() == 'set-cookie' and v.startswith('mv_s=')][0]
    return _ck
def http(m, caminho, corpo=None, cab={}):
    q = urllib.request.Request(B + caminho, method=m, data=json.dumps(corpo).encode() if corpo is not None else None if m == 'GET' else b'', headers={'cookie': cookie(), 'origin': B, 'content-type': 'application/json', **cab})
    t = urllib.request.urlopen(q, timeout=30).read().decode()
    try: return json.loads(t)
    except ValueError: return t
def teste(caminho): return http('POST', '/teste/' + caminho)
def cair(): teste('cair?ms=900000') # o servidor sai do ar até voltar(): sem contar segundos
def levantar(): teste('cair?ms=0')
def tentou(s=8): return ate(lambda: teste('recusados') > 0, s) # o app bateu na porta e ninguém atendeu
def docs(): return http('GET', '/api/docs', cab={'x-have': '{}'})
def itens(mod): return (docs()['docs'].get(mod) or {'items': []})['items']
def mudar(mod, f):
    d = docs(); x = d['docs'][mod]; f(x); http('PUT', '/api/docs/' + mod, x, {'x-base-rev': str(d['revs'][mod])})
def decisoes(): return str(teste('decisoes')).split()
def agentes(): return {a['titulo']: a for a in http('GET', '/api/hermes/agentes')['agentes']}
def hermes(): return teste('hermes')

# ---------- emulador ----------
def adb(*a): return subprocess.run([ADB, '-s', 'emulator-5580', *a], capture_output=True, text=True, timeout=120).stdout
def emu(*a, quieto=False):
    """O emu.py aqui dentro: abrir um Python novo a cada passo, com o leitor junto, passava de 1 s."""
    s = io.StringIO(); rc = 0
    try:
        with contextlib.redirect_stdout(s): _emu.main(list(a))
    except SystemExit as e: rc = e.code if isinstance(e.code, int) else 1 if e.code else 0; s.write(e.code if isinstance(e.code, str) else '')
    if rc and not quieto: print('      emu', a, s.getvalue().strip()[:200], flush=True)
    return types.SimpleNamespace(returncode=rc, stdout=s.getvalue(), stderr='')
def ver(): return emu('ver').stdout
def tem(t): return t in ver()
emu_teclas = _emu.teclas
def quieta(ms=300, prazo=3): return bool(_emu.tela(ms, int(prazo * 1000))) # a tela parou de mudar
def ate(f, s=15):
    fim_ = time.time() + s
    while True:
        try:
            r = f()
            if r: return r
        except (KeyError, IndexError, StopIteration, ValueError, urllib.error.URLError, ConnectionError): pass
        if time.time() > fim_: return False
        time.sleep(.15)
def espera(t, s=12): return ate(lambda: tem(t), s)
def tocar(t, s=6):
    """Espera o elemento aparecer, em vez de dormir um tempo fixo."""
    r = ate(lambda: emu('tocar', t, quieto=True).returncode == 0, s)
    if not r: print(f'      não achei «{t}»', flush=True)
    return bool(r)
def escrever(t): emu('escrever', t)
def voltar(): emu('tecla', 'voltar')
def casa(): emu('tecla', 'casa')
def teclado(): return 'mInputShown=true' in adb('shell', 'dumpsys', 'input_method')
def fechar_teclado():
    quieta() # depois de enviar, o próprio app fecha o teclado: um Voltar atrasado sairia da conversa
    if teclado(): voltar(); ate(lambda: not teclado(), 3); quieta()
def ir(destino): adb('shell', f"am start -n {PACOTE}/app.minhavida.MainActivity --es destino '{destino}'"); time.sleep(.3); quieta()
def abrir(limpo=False):
    """Não abriu nem na segunda vez: o roteiro acaba aqui. Seguir sem o app gastaria minutos em falhas que não dizem nada."""
    if trancado(): tirar_pin() # uma rodada morta no meio deixa o PIN posto, e nada mais abre
    if any(emu('abrir', *(['--limpo'] if limpo else [])).returncode == 0 for _ in range(2)): return True
    raise NaoAbriu
class NaoAbriu(Exception): pass
def aberto(): return PACOTE + '/' in foco() and bool(ver().strip()) # na frente e já desenhado
def reabrir(): adb('shell', 'am', 'start', '-n', PACOTE + '/app.minhavida.MainActivity'); ate(aberto, 8); quieta(400)
def sair_da_memoria():
    """O Android só tira quem já está quieto no fundo: pede até conseguir."""
    return ate(lambda: adb('shell', f'am kill {PACOTE}; sleep .2; pidof {PACOTE}').strip() == '', 12)
def escolher(arquivo):
    """No seletor de arquivos do Android, que ignora o toque enquanto ainda arruma a lista."""
    ate(lambda: 'documentsui' in foco(), 12); espera(arquivo, 8) or (tocar('Show roots'), tocar('Downloads'))
    return ate(lambda: tocar(arquivo) and ate(aberto, 3), 20) and quieta(500)
def matar(): adb('shell', 'am', 'force-stop', PACOTE)
def foto(n): emu('foto', f'{FOTOS}/{n}.png')

# ---------- notificações ----------
def avisos():
    """[(marca, título, texto)] do app, como o Android guarda."""
    l = []
    for r in re.split(r'NotificationRecord\(', adb('shell', 'dumpsys', 'notification', '--noredact').split('mArchive')[0])[1:]:
        if 'pkg=' + PACOTE not in r[:300]: continue
        p = lambda e: (re.search(e, r) or [None, ''])[1].strip()
        l.append((p(r'tag=([^ )]+)'), p(r'android\.title=\w+ \((.*)\)'), p(r'android\.text=\w+ \((.*)\)')))
    return l
def aviso(t): return [a for a in avisos() if any(t in x for x in a)]
def cortina(aberta=True): adb('shell', 'cmd', 'statusbar', 'expand-notifications' if aberta else 'collapse'); ate(lambda: ('NotificationShade' in foco()) == aberta, 3); quieta()

def limpar():
    """Tira os avisos que sobraram. Com muitos na barra, o "Clear all" fica abaixo do que se vê: rola até ele, e confere."""
    for i in range(4):
        cortina(); [adb('shell', 'input swipe 540 1700 540 500 200') for _ in range(i)]; quieta(); emu('tocar', 'Clear all', quieto=True); time.sleep(.5); cortina(False)
        if not avisos(): return
def guardado(arquivo='prefs'):
    """As preferências do app, como estão no disco do aparelho (o emulador deixa ler também o APK encolhido)."""
    return adb('shell', 'su', '0', 'cat', f'/data/data/{PACOTE}/shared_prefs/{arquivo}.xml')
def registrado(s=20): return ate(lambda: 'avisos.endereco' in guardado(), s)

# ---------- conversa e pedidos ----------
def mandar(t):
    tocar('Responder' if tem('Responder') else 'Fale com a Rami'); sobra = max([len(x.split('[campo] ')[1]) for x in ver().splitlines() if '[campo] ' in x and 'Fale com a Rami' not in x and 'Responder' not in x] or [0])
    if sobra: emu_teclas(123, *[67] * sobra) # no Android 11 o teclado devolve à barra o texto que acabou de ser enviado
    escrever(t); n = len(hermes()); tocar('Enviar'); ate(lambda: len(hermes()) > n, 5)
def conversa_nova(): ir('TELA|chat/inicio'); return espera('Fale com a Rami')
def na_conversa(texto, s=12): return espera('Responder', s) and espera(texto, 10)
def sossegado():
    """Um pedido feito com a Rami ainda respondendo vira orientação, e não um trabalho novo."""
    return ate(lambda: teste('sossego')['livre'], 45)
def avisados(margem=4):
    """Nada mais por avisar: o que tinha de virar notificação já saiu do servidor, e o Google teve tempo de entregar. Para poder dizer "não avisou"."""
    sossegado(); teste('ronda'); time.sleep(margem)
def pedir(t):
    """Um agente chamado t pede aprovação com o app fora da frente; a cortina fica aberta. O nome separa este aviso dos que sobraram."""
    sossegado(); reabrir(); conversa_nova(); mandar('trabalho aprovar chamado ' + t); casa(); v = ate(lambda: aviso('OK: ' + t.title()), 45); cortina(); return ok(f'{t}: o pedido chega como notificação', v, avisos())
sumiu = lambda t: ate(lambda: not aviso('OK: ' + t.title()), 25)
def botao(nome, de=''):
    """O texto exato: títulos também têm a palavra. Aviso recolhido não mostra os botões: abre pela seta dele."""
    def procura():
        t = [(list(map(int, re.findall(r'-?\d+', x)[:4])), x) for x in ver().splitlines()]; topo = sorted(p[1] for p, x in t if 'Precisa do seu OK' in x and de in x)
        if not topo:
            if 'NotificationShade' not in foco(): cortina() # um aviso que chegou empurrou a lista, e o toque na seta abriu o app: volta à barra
            return
        fim_ = min([p[1] for p, x in t if ('Precisa do seu OK' in x or re.search(r'\{(Expand|Collapse|Expandir|Recolher)\}', x)) and p[1] > topo[0] + 60] or [9999]) # onde começa o aviso de baixo
        l = [p for p, x in t if re.search(r'\)\s+' + nome + '$', x) and topo[0] < p[1] < fim_]
        if l: return l[0]
        setas = [p for p, x in t if re.search(r'\{(Expand|Expandir)\}', x) and p[1] <= topo[0]] # a do próprio aviso ou a do grupo em que o Android o guardou
        if setas: p = max(setas, key=lambda p: p[1]); adb('shell', 'input', 'tap', str((p[0] + p[2]) // 2), str((p[1] + p[3]) // 2)); time.sleep(.2)
    l = ate(procura, 16)
    if not l: return ok(f'botão {nome} à vista', False)
    return (l[0] + l[2]) // 2, (l[1] + l[3]) // 2
def apertar(nome, vezes=1, de=''):
    """Toca uma vez só, e só com o botão parado: outro aviso que chega empurra a lista, e o toque cairia em outro lugar."""
    for _ in range(3):
        antes = aviso('OK: ' + de) if de else []; n = len(avisos()); p = botao(nome, de)
        for _ in range(6):
            quieta(400); q, p = p, botao(nome, de)
            if q == p: break
        if not isinstance(p, tuple): return
        _emu.leitor_diz(f'tocar {p[0]} {p[1]} {vezes} 40')
        # chegou outro aviso bem na hora do toque (o fim da resposta que pediu o agente)? O botão andou e o toque caiu fora: de novo, no lugar novo. Botão parado e aviso ainda lá é defeito, e não se repete
        time.sleep(1.2)
        if not de or len(avisos()) <= n: return
        if ate(lambda: aviso('OK: ' + de) != antes, 6): return # saiu ou mudou de texto: o toque valeu, só demorou. Procurar o botão outra vez acusava à toa (31/12/2026)
        cortina()
vistos = set()
def outro_aparelho(sim):
    p = ate(lambda: [x for x in http('GET', '/api/hermes/avisos?desde=1')['pedidos'] if x['id'] not in vistos], 20)[-1]; vistos.add(p['id']); http('POST', f"/api/hermes/execucoes/{p['run']}/aprovacao", {'request_id': p['id'], 'escolha': 'once' if sim else 'deny'})

# ---------- estado do aparelho ----------
foco = lambda: adb('shell', 'dumpsys', 'window').split('mCurrentFocus=')[-1].split('\n')[0]
PIN = '1234'
def trancado(): t = adb('shell', 'dumpsys', 'window'); return 'isKeyguardShowing=true' in t if 'isKeyguardShowing=' in t else bool(re.search(r'KeyguardServiceDelegate\s+showing=true', t)) # o Android 10 diz de outro jeito
def por_pin(): adb('shell', 'locksettings', 'set-pin', PIN)
def trancar(): adb('shell', 'input keyevent 223; sleep 1; input keyevent 224'); ate(trancado, 5); quieta()
def digitar_pin(): adb('shell', f'input text {PIN}; input keyevent 66'); ate(lambda: not trancado(), 5); quieta()
def tirar_pin():
    adb('shell', 'input keyevent 224; input keyevent 82'); time.sleep(.5)
    if trancado(): digitar_pin()
    adb('shell', f'locksettings clear --old {PIN}; wm dismiss-keyguard'); ate(lambda: not trancado(), 5)
def anotadas():
    """As notas como estão no disco do aparelho, já enviadas ou não: {id: nota}."""
    g = json.loads(adb('shell', 'su', '0', 'cat', f'/data/data/{PACOTE}/files/docs/notes.json')); return {x['id']: x for x in (g.get('atual') or g.get('base') or {}).get('items', [])}
def nota_nova(antes, escrito):
    """A nota que acabou de nascer, como o app a guardou. O teclado do Android corrige sozinho, e não em toda máquina ("com o" virou "combo" em 2 de 14): dali em diante vale o que ficou guardado, não o que a prova digitou."""
    junta = lambda t: re.sub(r'\W', '', t.lower()); perto = lambda x: difflib.SequenceMatcher(None, junta(x['title']), junta(escrito)).ratio() > .85
    n = ate(lambda: [x for i, x in anotadas().items() if i not in antes and perto(x)], 8); n = n[0] if n and len(n) == 1 else None
    if n and n['title'] != escrito: print(f"      o teclado trocou «{escrito}» por «{n['title']}»", flush=True)
    return n
def subiu_a(n): return bool(n) and [(x['id'], x['title'], x['body']) for x in itens('notes') if x['id'] == n['id'] or x['title'] == n['title']] == [(n['id'], n['title'], n['body'])]
def sobe_sozinha(n):
    """A nota que ficou por enviar chega ao servidor com o app fechado, igual à do aparelho e uma vez só. O app deixa o envio agendado no Android, com 30 s de espera depois de uma tentativa que falhou.
    O Android do emulador às vezes esquece o despertador interno do agendador, sem culpa do app: passada a espera, peço que ele confira. "-s" só roda se TODAS as exigências do app (rede, espera) estão cumpridas."""
    if not n: return False
    # o número é procurado a cada vez: rodado um instante antes da hora, o WorkManager não envia e agenda de novo com outro número ("executed before schedule")
    agendado = lambda: list(dict.fromkeys(re.findall(r'JOB (?:(\S+):|#)?u0a\d+/(\d+): .*' + PACOTE, adb('shell', 'dumpsys', 'jobscheduler', PACOTE)))); ok('o envio fica agendado no Android', ate(agendado, 5)); t = time.time() # podem ser dois: o de agora e a garantia
    disse = []
    def chegou():
        if subiu_a(n): return True
        if time.time() - t > 32:
            for onde, num in agendado(): disse.append(num + ': ' + adb('shell', f"cmd jobscheduler run -s {'-n ' + onde if onde else ''} {PACOTE} {num}").strip()[:160])
            time.sleep(1)
    r = ate(chegou, 70)
    if not r:
        print(f'      ao pedir: {list(dict.fromkeys(disse))}; ainda agendado: {bool(agendado())}; rede {rede_ativa()} {rede_em_uso()}\n      no servidor: {[x["title"] for x in itens("notes")]}', flush=True)
        print('      ' + '\n      '.join([l[:300] for l in adb('shell', 'logcat', '-d', '-v', 'time').splitlines() if 'adbd' not in l and re.search(r'WM-|eystore|KeyStore|minhavida|AndroidRuntime', l)][-70:]), flush=True) # o que o WorkManager fez com o envio (SUCCESS, RETRY, cancelado ou nem começou), e se a chave da sessão abriu
        print(f'      no aparelho: {anotadas().get(n["id"])}', flush=True)
        t = time.time(); reabrir(); print('      reaberto o app, a nota ' + (f'sobe em {time.time() - t:.0f} s' if ate(lambda: subiu_a(n), 30) else 'NÃO sobe em 30 s'), flush=True)
    return r
def rede(wifi=True, dados=True):
    """As redes do aparelho. O servidor de teste chega pelo cabo e continua respondendo: para ele cair junto, teste('cair?ms=N')."""
    adb('shell', f"svc wifi {'enable' if wifi else 'disable'}; svc data {'enable' if dados else 'disable'}")
    return ate(lambda: ('none' in rede_ativa()) if not (wifi or dados) else rede_em_uso() == ('WIFI' if wifi else 'CELLULAR'), 40)
def rede_ativa(): return (re.search(r'Active default network: (\w+)', adb('shell', 'dumpsys', 'connectivity')) or ['', 'none'])[1]
def rede_em_uso():
    t = adb('shell', 'dumpsys', 'connectivity'); n = (re.search(r'Active default network: (\d+)', t) or [0, 0])[1]; return (re.search(r'NetworkAgentInfo\{network\{%s\}.*?Transports: (\w+)' % n, t) or ['', ''])[1] if n else ''

# ---------- resultado ----------
def ok(nome, v, extra=''):
    (certos if v else ruins).append(nome); print(('ok    ' if v else 'FALHA ') + nome + (f'  [{str(extra)[:300]}]' if extra != '' and not v else ''), flush=True)
    if not v:
        t = ver(); print('      na tela: ' + ' · '.join(dict.fromkeys(re.sub(r'^\s*[\[(][^\])]*[\])]\s*', '', x).strip() for x in t.splitlines() if x.strip()))[:420] + f'\n      foto: {FOTOS}/falha-' + re.sub(r'\W+', '-', nome)[:40] + '.png', flush=True)
        foto('falha-' + re.sub(r'\W+', '-', nome)[:40]); open(FOTOS + '/falha-' + re.sub(r'\W+', '-', nome)[:40] + '.txt', 'w').write(ver())
    return bool(v)
_primeiro, _pronto = True, False; DESISTIR = int(os.environ.get('MV_DESISTIR') or 0) # enquanto se escreve a prova: com tantos pedaços falhando, o resto da volta só gasta tempo. No mudanca e na madrugada vai sempre até o fim
def bloco(f):
    """Uma falha num pedaço não derruba o resto do roteiro."""
    global _primeiro, _pronto
    so = os.environ.get('MV_SO'); eh_o_primeiro, _primeiro = _primeiro, False # MV_SO="preparar,vencido" roda só esses pedaços
    if so and f.__name__ not in so.split(','): return f
    if not _pronto and not eh_o_primeiro: # pulou o começo do roteiro: deixa o app como ele deixaria
        try: abrir(limpo=True); teste('avisos?v=1'); registrado()
        except NaoAbriu: ok('o app abre', False); repetir.append(f.__name__); fim()
    _pronto = True
    t = time.time(); antes = len(ruins); print('== ' + f.__name__.replace('_', ' '), flush=True)
    try: f()
    except NaoAbriu: ok('o app abre', False); repetir.append(f.__name__); fim()
    except Exception as e: traceback.print_exc(limit=2, file=sys.stdout); ok(f'{f.__name__}: o roteiro seguiu até o fim', False, e)
    if len(ruins) > antes:
        repetir.append(f.__name__) # um pedido sem resposta prenderia os pedaços seguintes, e uma falha viraria dez
        with contextlib.suppress(Exception): teste('parar'); cortina(False)
    s = time.time() - t; print(f'      {s:.0f} s', flush=True)
    if DESISTIR and len(repetir) >= DESISTIR: print(f'      parei aqui: {len(repetir)} pedaços com falha'); fim()
    return f
def fim():
    if repetir: print('REPETIR')
    r = emu('erros', quieto=True); ok('sem quedas no app', r.returncode == 0, r.stdout[:600])
    print(f'FIM {NOME}: {len(certos)} ok, {len(ruins)} falhas, {time.time() - INICIO:.0f} s', ruins or '', flush=True); sys.exit(1 if ruins or not certos else 0)
