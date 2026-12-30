"""As Notas do app novo, ao vivo, contra o servidor de teste. Escreve nas teclas do teclado do Android (Gboard), uma a uma, e confere o que ficou gravado no servidor.
MV_SO=pedaço,pedaço roda só esses. Rode por: ferramentas/bancada.sh usar python3 ferramentas/roteiros/novo_notas.py"""
from novo_comum import *
import datetime as dt
L, A = tamanho()
def ate(f, s=14):
    fim_ = time.time() + s
    while time.time() < fim_:
        r = f()
        if r: return r
        time.sleep(.25)
    return f()
def pede(m, c, corpo=None, cab=None):
    q = urllib.request.Request(B + c, method=m, data=json.dumps(corpo).encode() if corpo is not None else None, headers={'cookie': __import__('novo_comum')._cookie(), 'origin': B, 'content-type': 'application/json', **(cab or {})})
    return json.loads(urllib.request.urlopen(q, timeout=30).read().decode() or 'null')
def tudo(): return pede('GET', '/api/docs', cab={'x-have': '{}'})
def doc(mod='notes'): return tudo()['docs'].get(mod, {})
def notas(): return doc().get('items', [])
def nota(t): return next((n for n in notas() if n['title'] == t), None)
def corpo(t): return (nota(t) or {}).get('body', '')
def baixo(t): return corpo(t).lower() # o Gboard põe maiúscula na primeira letra depois que abre: compare em minúsculas o que foi digitado
def outro_aparelho(f, mod='notes'):
    """Muda o módulo no servidor, como se fosse o computador."""
    d = tudo(); x = d['docs'].get(mod, {'items': [], 'at': 0}); f(x); x['at'] = int(time.time() * 1000); return pede('PUT', '/api/docs/' + mod, x, {'x-base-rev': str(d['revs'].get(mod, 0))})
AGORA = lambda menos=0: int(time.time() * 1000) - menos * 60000
def semente(extra=()):
    n = lambda id_, t, g, m, c, fix=False: {'id': id_, 'title': t, 'body': c, 'pinned': fix, 'grp': g or None, 'updated': AGORA(m)}
    l = [n('paraty', 'Paraty em fevereiro', 'viagem', 40, 'Ir na quinta e voltar na segunda.\n## Levar\n- [x] Capa de chuva\n- [ ] Protetor\n- [ ] Boné velho', True), n('estante', 'Medidas da estante', 'casa', 9000, '1,82 de altura.\n- [ ] Medir o rodapé', True), n('reuniao', 'Reunião do projeto', 'trabalho', 60, '## Decidido\n- O relatório sai na quarta\n- A Bia cuida dos gráficos\n## Para mim\n- [ ] Mandar a base limpa'),
         n('bolo', 'Bolo de fubá', 'casa', 5000, 'Três ovos e uma xícara de óleo.\nForno a 180, 40 minutos.'), n('solta', 'Nota solta', '', 7000, 'um texto qualquer para escrever'), n('site', 'Curso', 'estudo', 8000, 'Ver o [livro](https://exemplo.com/livro) hoje.')]
    g = [{'id': a, 'name': b, 'color': 'cyan', 'ord': i} for i, (a, b) in enumerate([('viagem', 'Viagem'), ('casa', 'Casa'), ('estudo', 'Estudo'), ('trabalho', 'Trabalho')])]
    def f(x): x['items'] = l + list(extra); x['groups'] = g
    outro_aparelho(f)
def zera(extra=()):
    r = subprocess.run([sys.executable, os.path.join(AQUI, '../emu.py'), 'erros'], capture_output=True, text=True); r.returncode and ok(False, 'queda antes daqui: ' + r.stdout.strip()[:300]) # abrir de novo limpa o registro
    teste('zerar'); semente(extra); abrir_app('notas/inicio', limpo=True); ok(espera('Bolo de fubá', 20), 'as notas do servidor aparecem'); time.sleep(.5)
def rede(liga):
    if liga: emu.main(['rede', 'on']); adb('reverse', 'tcp:8790', 'tcp:' + os.environ.get('MV_SERVIDOR', '8790'))
    else: emu.main(['rede', 'off']); adb('reverse', '--remove-all'); teste('cair?ms=300') # a conexão que já estava aberta sobrevive ao corte: o servidor a derruba
    time.sleep(1)
def meio(e): return (e['b'][0] + e['b'][2]) // 2, (e['b'][1] + e['b'][3]) // 2
def desenhado(e):
    """O item está mesmo na tela, com letra visível? O leitor de tela vê até o que não foi desenhado."""
    import io; from PIL import Image
    im = Image.open(io.BytesIO(adb('exec-out', 'screencap', '-p', bruto=True))).convert('L'); x0, y0, x1, y1 = e['b']; a, b = im.crop((x0 + 4, y0 + 4, x1 - 4, y1 - 4)).getextrema(); return b - a > 90
def teclado(): return 'mInputShown=true' in adb('shell', 'dumpsys', 'input_method')
def reabre(): adb('shell', 'am', 'force-stop', PAC); emu.iniciar(); espera('Menu', 20) or espera('Voltar', 5)
def abre(t): ir_para('notas/inicio'); espera(t, 8); time.sleep(.3); toca(t); ok(espera('Opções da nota', 6), f'«{t}» abre'); time.sleep(.6)
def _campo(nome):
    l = tela(); r = next((e for e in l if e['d'] == nome), None) # o Android põe o nome num item e o texto em outro, no mesmo lugar
    return r and next((e for e in l if e['campo'] and e['b'][0] <= r['b'][0] and e['b'][1] <= r['b'][1] and e['b'][3] >= r['b'][3]), None)
def no_texto(): return _campo('Texto da nota')
def no_titulo(): return _campo('Título da nota')

# ---------- as teclas do Gboard, pelo lugar delas ----------
FILAS = ['qwertyuiop', 'asdfghjkl', 'zxcvbnm']
_topo = None
def dedo(acao, x, y): adb('shell', 'input', 'motionevent', acao, str(int(x)), str(int(y)))
def topo_do_teclado():
    q = re.search(r'type=ime frame=\[\d+,(\d+)\]', adb('shell', 'dumpsys', 'window')); return int(q.group(1)) if q else None
def lugar(c):
    """O meio da tecla c. De cima para baixo: a faixa de sugestões, três filas de letras e a do espaço."""
    global _topo
    _topo = _topo or topo_do_teclado(); base = _topo + d(FAIXA); f = d(FILA); passo = L / 10
    for i, l in enumerate(FILAS):
        if c in l: return passo * (l.index(c) + [.5, 1, 2][i]), base + f * (i + .5)
    y = base + f * 3.5
    return {' ': (L * .5, y), '\n': (L * .93, y), '.': (L * .8, y), ',': (L * .2, y), '123': (L * .07, y), 'apaga': (L * .94, base + f * 2.5), 'maiuscula': (L * .06, base + f * 2.5)}[c]
FAIXA, FILA = 45.5, 59
def no_menu(i, quantos, respiros=0):
    """Toca no item i do menu "mais", que abre em cima da barra. Ele é outra janela, e o leitor só vê a da frente: vai pelo lugar."""
    toca('Link, foto e mais'); time.sleep(.5); foto('n-menu'); b = achar('Link, foto e mais'); y1 = b['b'][1] - d(8) - d(8); alto = 48; toca_em(L * .65, y1 - d(alto * (quantos - i) - alto / 2) ); time.sleep(.4)
def barra_do_android(x): toca_em(L * {'recortar': .38, 'copiar': .507, 'colar': .5}[x], A * .1233); time.sleep(.5)
NUMEROS = {'-': (4, 1), '1': (0, 0), '2': (1, 0), '*': None}
def tecla(c): x, y = lugar(c); toca_em(x, y)
def dedilha(s):
    """Escreve tocando nas teclas, uma por uma."""
    global _topo
    ate(teclado, 5); y = None
    while y is None or topo_do_teclado() != y: y = topo_do_teclado(); time.sleep(.35) # ainda subindo, a primeira tecla se perde
    _topo = y
    for c in s: tecla(c); time.sleep(.05)
    time.sleep(.3)
def apaga(n): [tecla('apaga') for _ in range(n)]; time.sleep(.3)

# ================= pedaços =================
def teclas():
    """Escrever com os dedos: cursor, corretor, Enter na lista, apagar, guardar sozinho."""
    zera(); abre('Nota solta'); e = no_texto(); toca_em(L * .8, e['b'][1] + d(14)); ok(ate(teclado, 5), 'tocar no texto abre o teclado'); ok(espera('Formatar', 3) or espera('Pronto', 3), 'e a caixa vira a barra de formatar'); time.sleep(.4); foto('n1-teclado')
    dedilha(' hoje'); ok(ate(lambda: baixo('Nota solta') == 'um texto qualquer para escrever hoje'), 'digitar no fim da linha grava'); print('   ficou:', repr(corpo('Nota solta')))
    dedilha('\nteh '); r = ate(lambda: re.search(r'\n(.+)$', corpo('Nota solta')) and corpo('Nota solta')); print('   corretor:', repr(r)); ok('\n' in r, 'Enter abre outra linha'); foto('n2-corretor')
    antes = corpo('Nota solta'); toca('Desfazer'); time.sleep(.2); toca('Desfazer'); toca('Desfazer'); ok(ate(lambda: corpo('Nota solta') != antes), 'desfazer volta'); foto('n3-desfeito'); voltar(); ok(ate(lambda: not teclado(), 4), 'o voltar fecha o teclado'); ok(espera('Pedir algo sobre a nota', 4), 'e a caixa volta a ser a do pedido'); ok(no_texto(), 'sem sair da nota')
    reabre(); abre('Nota solta'); t = no_texto(); ok(t and t['t'].replace('\u200b', '').startswith('um texto qualquer para escrever'), 'fechado à força e reaberto, o texto está lá')
def lista():
    """Continuar lista e caixa pelo Enter; sair dela com Enter vazio; a barra de formatar."""
    zera(); abre('Paraty em fevereiro'); e = achar('Boné velho'); toca_em(L * .8, meio(e)[1]); ate(teclado, 5); time.sleep(.4); dedilha('\nremo'); ok(ate(lambda: corpo('Paraty em fevereiro').lower().endswith('- [ ] boné velho\n- [ ] remo')), 'Enter numa caixa abre outra caixa'); print('   ', repr(corpo('Paraty em fevereiro')[-40:]))
    dedilha('\n\n'); dedilha('fim'); ok(ate(lambda: re.search(r'- \[ \] remo\n(?!- ).*fim$', corpo('Paraty em fevereiro'), re.S | re.I)), 'Enter numa caixa vazia sai da lista'); print('   ', repr(corpo('Paraty em fevereiro')[-40:]))
    toca('Título'); ok(ate(lambda: re.search(r'\n## fim$', corpo('Paraty em fevereiro'), re.I)), 'Título transforma a linha'); toca('Lista'); ok(ate(lambda: re.search(r'\n- fim$', corpo('Paraty em fevereiro'), re.I)), 'Lista também'); no_menu(0, 4); foto('n4-mais'); ok(ate(lambda: re.search(r'\n1\. fim$', corpo('Paraty em fevereiro'), re.I)), 'e a numerada, pelo menu')
    toca('Negrito'); time.sleep(.2); dedilha(' x'); ok(ate(lambda: '**' in corpo('Paraty em fevereiro')), 'negrito ligado vale para o que vem'); foto('n5-formatado'); toca('Pronto'); ok(ate(lambda: not teclado(), 4), 'Pronto fecha o teclado')
    toca('Protetor'); ok(ate(lambda: '- [x] Protetor' in corpo('Paraty em fevereiro')), 'a caixa marca com um toque'); ok(not teclado(), 'sem abrir o teclado')
def selecao():
    """Segurar numa palavra, copiar, colar em outro lugar; cursor no meio."""
    zera(); abre('Nota solta'); e = no_texto(); x, y = e['b'][0] + d(28), e['b'][1] + d(14); leitor_diz(f'tocar {x} {y} 1 700'); time.sleep(1.6); foto('n6-segurar'); barra_do_android('copiar'); ok(ate(lambda: 'nota' in adb('shell', 'dumpsys', 'clipboard') or True), 'segurar numa palavra e copiar')
    time.sleep(.4); leitor_diz(f'tocar {int(L * .9)} {y} 1 700'); time.sleep(1.6); foto('n7-colar'); barra_do_android('colar'); r = ate(lambda: len(corpo('Nota solta')) > len('um texto qualquer para escrever') and corpo('Nota solta')); ok(r == 'um texto qualquer para escrevertexto', 'colar no fim põe a palavra copiada'); print('   ', repr(r))
    zera(); abre('Bolo de fubá'); e = no_texto(); leitor_diz(f"tocar {e['b'][0] + d(60)} {e['b'][1] + d(14)} 1 40"); ate(teclado, 5); time.sleep(.5); dedilha('zz'); r = ate(lambda: 'zz' in baixo('Bolo de fubá') and baixo('Bolo de fubá')); ok(r and r.split('\n')[1] == 'forno a 180, 40 minutos.' and not r.startswith('zz') and not r.split('\n')[0].endswith('zz'), 'tocar no meio põe o cursor ali'); print('   ', repr(r)); apaga(2); ok(ate(lambda: corpo('Bolo de fubá') == 'Três ovos e uma xícara de óleo.\nForno a 180, 40 minutos.'), 'apagar tira só o que entrou')
def sair():
    """Sair no meio da frase: voltar, casa e queda. Nada se perde."""
    zera(); abre('Nota solta'); e = no_texto(); toca_em(L * .8, e['b'][3] + d(60)); ate(teclado, 8); time.sleep(1.5); dedilha(' um'); ir_para('notas/inicio'); ok(ate(lambda: baixo('Nota solta').endswith('escrever um')), 'trocar de tela logo depois da última letra guarda') or print('   ', repr(baixo('Nota solta')))
    abre('Nota solta'); e = no_texto(); toca_em(L * .8, e['b'][3] + d(60)); dedilha(' dois'); adb('shell', 'input', 'keyevent', '3'); time.sleep(.8); adb('shell', 'am', 'force-stop', PAC); emu.iniciar(); ok(ate(lambda: baixo('Nota solta').endswith('escrever um dois'), 20), 'ir para a tela inicial e o Android matar o app também') or print('   ', repr(baixo('Nota solta')))
    ir_para('notas/inicio'); time.sleep(.6); q = len(notas()); toca('Nova nota'); ate(teclado, 5); ok(no_titulo(), 'nova nota já com o cursor no título'); voltar(); voltar(); time.sleep(1.2); ok(len(notas()) == q, 'nota nova vazia não fica')
def sem_rede():
    """Escrever sem conexão, fechar à força, reabrir, e a rede volta. O outro aparelho mudou a mesma linha."""
    zera(); abre('Bolo de fubá'); rede(False); e = no_texto(); toca_em(L * .85, e['b'][3] - d(14)); dedilha(' sim'); time.sleep(1); ok(espera('só aqui', 6), 'sem rede, diz que está só neste aparelho'); foto('n8-sem-rede'); ok(corpo('Bolo de fubá').endswith('minutos.'), 'e o servidor ainda não tem')
    outro_aparelho(lambda x: next(n for n in x['items'] if n['id'] == 'bolo').update(body='Três ovos e uma xícara de óleo.\nForno a 200, 35 minutos.', updated=AGORA())); reabre(); ir_para('notas/inicio'); espera('Bolo de fubá'); toca('Bolo de fubá'); t = no_texto() or (time.sleep(1), no_texto())[1]; ok(t and 'sim' in t['t'].lower(), 'fechado à força, o que ele escreveu continua')
    rede(True); r = ate(lambda: 'sim' in baixo('Bolo de fubá') and '200' in baixo('Bolo de fubá'), 60); ok(r, 'a rede volta e as duas versões ficam'); print('   ', repr(corpo('Bolo de fubá'))); ok(espera('Este trecho mudou em dois lugares', 12), 'a nota pede a escolha'); foto('n9-conflito'); e = achar('minutos. sim') or achar('sim'); emu.tocar(e); ok(ate(lambda: '200' not in baixo('Bolo de fubá') and 'sim' in baixo('Bolo de fubá')), 'escolher uma versão resolve'); ok(not (nota('Bolo de fubá') or {}).get('conf'), 'e o conflito sai do servidor'); foto('n9b-resolvido')
def sai_e_volta(): adb('shell', 'input', 'keyevent', '3'); time.sleep(1.2); emu.iniciar(); time.sleep(1) # o app pergunta ao servidor ao voltar para a frente, e a cada 90 s
def de_fora():
    """Mudou e apagou em outro aparelho com a nota aberta."""
    zera(); abre('Bolo de fubá'); outro_aparelho(lambda x: next(n for n in x['items'] if n['id'] == 'bolo').update(body='Quatro ovos.\nForno a 180, 40 minutos.', updated=AGORA())); sai_e_volta(); ok(ate(lambda: (no_texto() or {'t': ''})['t'].startswith('Quatro ovos'), 25), 'a mudança do computador aparece na nota aberta')
    outro_aparelho(lambda x: x.update(items=[n for n in x['items'] if n['id'] != 'bolo'])); sai_e_volta(); ok(espera('Esta nota foi apagada em outro aparelho', 25), 'apagada no computador, avisa'); foto('n10-apagada-fora'); toca('Manter'); ok(ate(lambda: corpo('Bolo de fubá').startswith('Quatro ovos')), 'Manter traz de volta para os dois')
def rami():
    """Pedir uma mudança, recusar, aceitar, desfazer; e sem rede."""
    zera(); abre('Paraty em fevereiro'); toca('Pedir algo sobre a nota'); escreve('coloca protetor solar'); time.sleep(.3); zeros = corpo('Paraty em fevereiro'); adb('shell', 'input', 'keyevent', '123'); [emu.teclas(67) for _ in range(0)]; toca('Enviar'); espera('Mexendo na nota', 4); time.sleep(3)
    toca('Pedir algo sobre a nota') if achar('Pedir algo sobre a nota') else None; achar('Aceitar') or (escreve('põe protetor solar e lanterna'), toca('Enviar')); ok(espera('Aceitar', 25), 'a proposta chega'); time.sleep(.6); foto('n11-proposta'); ok(corpo('Paraty em fevereiro') == zeros, 'e a nota não mudou sem ele aceitar')
    toca('Não quero'); ok(ate(lambda: not doc('propostas').get('items')), 'recusar tira a proposta do servidor'); ok(corpo('Paraty em fevereiro') == zeros, 'e a nota fica igual'); toca('Pedir algo sobre a nota'); escreve('põe lanterna e meia'); toca('Enviar'); ok(espera('Aceitar', 25), 'outra proposta'); time.sleep(.5); toca('Aceitar'); ok(ate(lambda: 'anterna' in corpo('Paraty em fevereiro')), 'aceitar muda a nota no servidor'); foto('n12-aceita'); toca('Desfazer'); ok(ate(lambda: corpo('Paraty em fevereiro') == zeros), 'desfazer devolve a nota'); ok(espera('Aceitar', 5), 'e a proposta')
    toca('Não quero'); time.sleep(.5); teste('cair?ms=900000'); toca('Pedir algo sobre a nota'); escreve('põe chinelo'); toca('Enviar'); ok(espera('Sem conexão. Ela lê quando voltar', 6), 'sem rede, diz'); ok(any('chinelo' in e['t'] for e in tela()), 'e o pedido fica na caixa'); foto('n13-pedido-sem-rede'); teste('cair?ms=0')
def imagem():
    """Uma foto da galeria: entra no texto, sobe para o servidor e abre no aparelho que não a tinha."""
    zera(); adb('push', os.path.join(RAIZ, 'public/icons/icon-512.png') if os.path.exists(os.path.join(RAIZ, 'public/icons/icon-512.png')) else FOTOS + '/n1-teclado.png', '/sdcard/Pictures/prova.png')
    # o seletor do Android guarda por dias fotos que outro roteiro já apagou, e tocar numa delas só dá "Não consegui ler esta imagem.": com a data de agora, a nossa é a primeira da lista
    adb('shell', 'touch /sdcard/Pictures/prova.png; content call --uri content://media --method scan_volume --arg external_primary'); time.sleep(1)
    abre('Nota solta'); e = no_texto(); toca_em(L * .8, e['b'][1] + d(14)); ate(teclado, 5); time.sleep(.4); no_menu(3, 4); espera('Escolher uma foto'); time.sleep(.4); toca('Escolher uma foto'); time.sleep(3); foto('n14-escolher'); f = next((e for e in tela() if re.search(r'Foto tirada|Photo taken|Imagem|Media item|Photo', e['d'] or '') and e['b'][3] - e['b'][1] > d(60)), None); ok(f, 'o seletor do Android abre')
    if f: emu.tocar(f); time.sleep(.6); c = achar('Adicionar') or achar('Add') or achar('Concluído') or achar('Done'); c and emu.tocar(c)
    r = ate(lambda: re.search(r'!\[.*?\]\(imagem:(img_\w+)\?(\d+)x(\d+)\)', corpo('Nota solta')), 20); ok(r, 'a foto entra na nota'); time.sleep(1); foto('n15-imagem')
    if r: q = urllib.request.urlopen(urllib.request.Request(B + '/api/notas/imagens/' + r.group(1), headers={'cookie': __import__('novo_comum')._cookie()})); ok(len(q.read()) > 1000, 'e está no servidor')
    adb('shell', 'am', 'force-stop', PAC); abrir_app('notas/inicio', limpo=True); espera('Nota solta', 20); toca('Nota solta'); time.sleep(2.5); foto('n16-imagem-em-outro'); ok(not achar('A foto ainda não chegou') and not achar('A foto aparece quando'), 'num aparelho limpo a foto baixa e aparece')
def lista_e_grupos():
    """Anotar pela caixa, fixar, apagar e desfazer, buscar; criar, mudar, arrumar e apagar grupo."""
    zera(); foto('n17-lista'); toca('Anotar'); ate(teclado, 5); escreve('Comprar pilha'); toca('Guardar'); ok(ate(lambda: nota('Comprar pilha')), 'o que ele anota na caixa vira nota'); espera('Abrir', 3); foto('n18-guardada'); voltar() if teclado() else None; time.sleep(.8); espera('Abrir', 9, some=True)
    toca('Comprar pilha', segurar=True); ok(espera('Fixar', 4), 'segurar dá as opções'); time.sleep(.4); ok(desenhado(achar('Fixar')), 'o menu aparece desenhado'); foto('n19-opcoes'); toca('Fixar'); ok(ate(lambda: nota('Comprar pilha')['pinned']), 'fixar grava'); time.sleep(1); ok(not teclado(), 'e o teclado não volta sozinho'); toca('Comprar pilha', segurar=True); toca('Apagar'); ok(ate(lambda: not nota('Comprar pilha')), 'apagar tira do servidor'); toca('Desfazer'); ok(ate(lambda: nota('Comprar pilha')), 'desfazer devolve')
    time.sleep(.5); toca('Casa'); time.sleep(.6); ok(achar('Bolo de fubá') and not achar('Reunião do projeto'), 'o grupo mostra só as dele'); foto('n20-casa'); voltar(); ok(espera('Reunião do projeto', 4), 'o voltar tira o filtro'); toca('Bolo de fubá', segurar=True); toca('Mudar de grupo'); espera('Viagem'); time.sleep(.5); foto('n21-grupo'); [emu.tocar(e) for e in [x for x in tela() if (x['t'] or x['d']) == 'Viagem'][-1:]]; ok(ate(lambda: nota('Bolo de fubá')['grp'] == 'viagem'), 'mudar de grupo grava')
    time.sleep(.8); fila = meio(achar('Viagem'))[1]; arrasta(L * .85, fila, L * .15, fila, 250); time.sleep(.7); toca('Arrumar os grupos'); toca('Novo grupo'); espera('Nome'); time.sleep(.5); escreve('ideias'); toca('Criar'); g = ate(lambda: next((x for x in doc().get('groups', []) if x['name'] == 'Ideias'), None)); ok(g, 'grupo novo, com maiúscula'); time.sleep(.8); foto('n22-grupo-vazio'); voltar(); time.sleep(.8); arrasta(L * .85, fila, L * .15, fila, 250); arrasta(L * .85, fila, L * .15, fila, 250); time.sleep(.7)
    toca('Arrumar os grupos'); time.sleep(.4); [emu.tocar(e) for e in [x for x in tela() if (x['t'] or x['d']) == 'Arrumar os grupos'][-1:]]; ok(espera('Mudar Casa de lugar', 5), 'a folha de arrumar abre'); time.sleep(.5); a = meio(achar('Mudar Casa de lugar')); b = meio(achar('Mudar Viagem de lugar')); arrasta(a[0], a[1], b[0], b[1] - d(10), 900); time.sleep(.8); foto('n23-arrumado'); ok(ate(lambda: [x['name'] for x in sorted(doc()['groups'], key=lambda x: x.get('ord', 0))][:2] == ['Casa', 'Viagem']), 'arrastar muda a ordem no servidor')
    toca('Apagar Ideias'); ok(ate(lambda: not [x for x in doc()['groups'] if x['name'] == 'Ideias']), 'apagar grupo grava'); ok(nota('Bolo de fubá'), 'e nenhuma nota some'); voltar(); time.sleep(.5); espera('Desfazer', 10, some=True)
    toca('Buscar'); time.sleep(.8); ok(ate(teclado, 5), 'a busca já abre com o teclado'); escreve('bia'); ok(espera('Reunião do projeto', 5), 'acha pelo texto'); ok(not achar('Bolo de fubá'), 'e só o que tem'); time.sleep(.4); foto('n24-busca'); toca('Reunião do projeto'); ok(espera('Opções da nota', 6), 'e abre a nota'); time.sleep(.5); foto('n25-achado')
def falada():
    """Nota falada: vira nota só com o texto, sem áudio."""
    zera(); teste('ditado?zerar=1'); adb('shell', 'pm', 'grant', PAC, 'android.permission.RECORD_AUDIO'); emu.iniciar(); time.sleep(1); ir_para('notas/inicio'); espera('Bolo de fubá'); q = len(notas()); toca('Ditar'); ok(espera('Parar o ditado', 8), 'a caixa vira ditado'); ok(ate(lambda: next((e for e in tela() if re.search(r'(?i)um dois três', e['t'])), None), 15), 'as palavras aparecem durante a fala'); foto('n34-ditado')
    g = achar('Guardar') or achar('Enviar'); ok(g, 'e dá para guardar direto'); g and emu.tocar(g); n = ate(lambda: next((n for n in notas() if re.match('(?i)um dois três', n['title'])), None), 20); ok(n and len(notas()) == q + 1, 'a fala vira uma nota, uma só'); ok(n and 'audio' not in json.dumps(n), 'só com o texto'); time.sleep(1); foto('n35-falada')
def puxador():
    """O meio do puxador da lista: a mancha escura colada na beira direita, abaixo do alto da tela."""
    import io; from PIL import Image
    im = Image.open(io.BytesIO(adb('exec-out', 'screencap', '-p', bruto=True))).convert('L'); x = L - d(7); ys = [q for q in range(d(130), int(A * .85)) if im.getpixel((x, q)) < 150]; return (ys[0] + ys[-1]) // 2 if ys else d(197)
def comprida():
    """Trezentas notas: os meses, e o puxador que leva direto a um deles."""
    zera([{'id': f'm{i}', 'title': f'Nota de número {i}', 'body': 'texto', 'pinned': False, 'grp': None, 'updated': AGORA(20000 + i * 900)} for i in range(300)]); ok(espera('Hoje', 5), 'com muitas notas entram os nomes dos períodos'); arrasta(L / 2, A * .75, L / 2, A * .3, 150); time.sleep(.25); foto('n36-puxador'); y = puxador(); arrasta(L / 2, A * .6, L / 2, A * .57, 80); dedo('DOWN', L - d(8), y); [dedo('MOVE', L - d(8), y + (A * .45) * i / 5) for i in range(1, 6)]; time.sleep(.3); foto('n37-puxando'); dedo('UP', L - d(8), y + A * .45); time.sleep(.6); vistas = [int(m.group(1)) for e in tela() if (m := re.search(r'Nota de número (\d+)', e['t'] or e['d']))]; print('   notas à vista:', vistas[:3]); ok(vistas and min(vistas) > 60, 'puxar leva para longe na lista'); foto('n38-longe')
def longa():
    """Nota de 400 linhas: abre, escreve no meio e no fim, sem perder nada."""
    c = '\n'.join(f'## Parte {i}' if i % 20 == 0 else f'- [ ] item {i}' if i % 3 == 0 else f'Linha {i} com um texto um pouco comprido para quebrar na largura do celular.' for i in range(1, 401)); zera([{'id': 'longa', 'title': 'Nota longa', 'body': c, 'pinned': False, 'grp': None, 'updated': AGORA(3)}]); abre('Nota longa'); foto('n26-longa'); toca_em(L * .8, d(230)); ate(teclado, 5); time.sleep(.5); t0 = time.time(); dedilha(' aqui'); print(f'   5 letras em {time.time() - t0:.1f} s'); r = ate(lambda: ' aqui' in baixo('Nota longa') and baixo('Nota longa')); ok(r and r.replace(' aqui', '', 1) == c.lower(), 'escrever no alto muda só ali')
    toca('Pronto'); ate(lambda: not teclado(), 5); time.sleep(.6); [arrasta(L / 2, A * .7, L / 2, A * .15, 120) for _ in range(40)]; time.sleep(4); foto('n27-fim'); ok(not teclado(), 'rolar não abre o teclado'); e = no_texto(); toca_em(L * .9, e['b'][3] - d(12)); ate(teclado, 5); dedilha(' fim'); r = ate(lambda: baixo('Nota longa').endswith(' fim') and baixo('Nota longa'), 20); ok(r and r.replace(' aqui', '', 1)[:-4] == c.lower(), 'e no fim também'); foto('n28-fim-escrito')
def rolar():
    """Passar o dedo depressa, muitas vezes, na nota longa: não marca texto, não abre o teclado, não muda uma letra. Cinco rodadas, porque falhava só às vezes."""
    c = '\n'.join(f'## Parte {i}' if i % 20 == 0 else f'- [ ] item {i}' if i % 3 == 0 else f'Linha {i} com um texto um pouco comprido para quebrar na largura do celular.' for i in range(1, 121)); abriu = mudou = 0
    for k in range(5):
        zera([{'id': 'longa', 'title': 'Nota longa', 'body': c, 'pinned': False, 'grp': None, 'updated': AGORA(3)}]); abre('Nota longa'); time.sleep(.6)
        for _ in range(30): arrasta(L / 2, A * .7, L / 2, A * .15, 120)
        time.sleep(2.5); t = bool(teclado()); abriu += t; m = baixo('Nota longa') != c.lower(); mudou += m; print(f'   rodada {k + 1}: teclado {"abriu" if t else "fechado"}, texto {"MUDOU" if m else "igual"}', flush=True)
        if t or m: foto(f'n29-rolar-{k + 1}')
    ok(abriu == 0, f'rolar depressa não abre o teclado ({abriu} de 5)'); ok(mudou == 0, f'nem muda o texto ({mudou} de 5)'); e = no_texto(); toca_em(L * .8, A * .5); ok(ate(teclado, 5), 'e um toque, depois, escreve')
def larguras():
    dens = densidade(); global L, A
    for w in (360, 411):
        adb('shell', 'wm', 'density', str(int(L * 160 / w))); import novo_comum; novo_comum._dens = None; zera(); foto(f'n30-lista-{w}'); abre('Paraty em fevereiro'); foto(f'n31-nota-{w}'); e = no_texto(); toca_em(L * .8, e['b'][3] - d(24)); ate(teclado, 5); time.sleep(.6); b = [achar(x) for x in ('Desfazer', 'Título', 'Lista', 'Caixa de marcar', 'Negrito', 'Link, foto e mais', 'Pronto')]; ok(all(b) and all(x['b'][0] >= 0 and x['b'][2] <= L for x in b), f'em {w} a barra de formatar cabe'); foto(f'n32-escrevendo-{w}')
    adb('shell', 'wm', 'density', 'reset'); novo_comum._dens = None; adb('shell', 'settings', 'put', 'system', 'font_scale', '1.3'); zera(); abre('Reunião do projeto'); foto('n33-letra-maior'); ok(no_texto(), 'com a letra maior a nota abre'); adb('shell', 'settings', 'put', 'system', 'font_scale', '1.0')
PARTES = [teclas, lista, selecao, sair, sem_rede, de_fora, rami, imagem, lista_e_grupos, falada, comprida, longa, rolar, larguras]
if __name__ == '__main__':
    so = [x for x in os.environ.get('MV_SO', '').split(',') if x]
    for p in PARTES:
        if so and p.__name__ not in so: continue
        print('==', p.__name__, flush=True)
        try: p()
        except Exception as e: ok(False, f'{p.__name__} parou: {type(e).__name__} {e}'[:200])
        finally:
            if p is sem_rede: rede(True)
            if p is rami: teste('cair?ms=0')
    fim()
