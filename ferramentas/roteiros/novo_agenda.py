"""A Agenda do app novo, ao vivo, contra o Google de mentira do servidor de teste. Cada passo confere o que ficou gravado, e não só a tela.
MV_SO=pedaço,pedaço roda só esses. Rode por: ferramentas/bancada.sh usar python3 ferramentas/roteiros/novo_agenda.py"""
from novo_comum import *
import datetime as dt
L, A = tamanho(); HOJE = dt.date.today(); SEM = ['segunda', 'terça', 'quarta', 'quinta', 'sexta', 'sábado', 'domingo']
def g(): return teste('google')
def vivos(ag='teste@local'): return [e for e in g()['agendas'].get(ag, []) if e.get('status') != 'cancelled']
def tem(nome, ag='teste@local'): return next((e for e in vivos(ag) if e.get('summary') == nome), None)
def ate(f, s=14):
    fim_ = time.time() + s
    while time.time() < fim_:
        r = f()
        if r: return r
        time.sleep(.3)
    return f()
def docs(mod): return http('GET', '/api/docs')['docs'].get(mod, {}).get('items', [])
def nome_do_dia(x): return f'{SEM[x.weekday()].capitalize()}, {x.day}'
def curto(x): return f'{SEM[x.weekday()][:3]}, {x.day}'
def dia_na_tela(): return next((e['d'] for e in tela() if e['b'][1] < A * .14 and re.match(r'(Segunda|Terça|Quarta|Quinta|Sexta|Sábado|Domingo), \d+$', e['d'])), '')
def campo(): e = [x for x in tela() if x['campo']]; return e[-1] if e else None
def na_caixa(t):
    e = campo(); toca_em((e['b'][0] + e['b'][2]) / 2, (e['b'][1] + e['b'][3]) / 2); time.sleep(.9); escreve(t); time.sleep(.5)
def meio(e): return (e['b'][0] + e['b'][2]) // 2, (e['b'][1] + e['b'][3]) // 2
def dedo(acao, x, y): adb('shell', 'input', 'motionevent', acao, str(int(x)), str(int(y)))
def segura_e_leva(x, y, dx, dy, passos=6, tempo=.62):
    dedo('DOWN', x, y); time.sleep(tempo)
    for i in range(1, passos + 1): dedo('MOVE', x + dx * i / passos, y + dy * i / passos)
    time.sleep(.15)
def solta(x, y): dedo('UP', x, y); time.sleep(.5)
def desenhado(e):
    """O item está mesmo na tela, com letra visível? O leitor de tela vê até o que não foi desenhado."""
    import io; from PIL import Image
    im = Image.open(io.BytesIO(adb('exec-out', 'screencap', '-p', bruto=True))).convert('L'); x0, y0, x1, y1 = e['b']; a, b = im.crop((x0 + 4, y0 + 4, x1 - 4, y1 - 4)).getextrema(); return b - a > 90
def abre(**p): ir_para('agenda/inicio', **p); time.sleep(.6)
def zera():
    r = subprocess.run([sys.executable, os.path.join(AQUI, '../emu.py'), 'erros'], capture_output=True, text=True); r.returncode and ok(False, 'queda antes daqui: ' + r.stdout.strip()[:300]) # abrir de novo limpa o registro
    teste('zerar'); abrir_app('agenda/inicio', limpo=True); espera('Aula de desenho', 15); time.sleep(.5)

def salvar():
    # com o formulário comprido, o botão fica abaixo da dobra
    for _ in range(3):
        b = achar('Salvar')
        if b and b['b'][3] < A - 40: break
        arrasta(L // 2, int(A * .82), L // 2, int(A * .45), 300); time.sleep(.6)
    toca('Salvar')

def dia():
    zera(); ok(achar('Aula de desenho'), 'o compromisso do Google aparece no dia'); ok(dia_na_tela() == nome_do_dia(HOJE), 'o título é o dia de hoje'); foto('a1-dia')
    for n in range(3): arrasta(L * .8, A * .5, L * .2, A * .5, 160)
    ok(ate(lambda: dia_na_tela() == nome_do_dia(HOJE + dt.timedelta(3)), 4), 'três puxões seguidos somam três dias'); ok(espera('Viagem', 4), 'a viagem de vários dias aparece'); ok(espera('dia 1 de 3', 3), 'com o dia dela'); foto('a2-tres-dias')
    toca('Voltar para hoje'); ok(ate(lambda: dia_na_tela() == nome_do_dia(HOJE), 4), 'Hoje volta para hoje'); ok(espera('Voltar para hoje', 3, some=True), 'e o botão some')
    arrasta(L * .5, A * .17, L * .5, A * .45, 260); ok(espera('Fechar o mês', 4), 'puxar a semana para baixo abre o mês'); time.sleep(.6); foto('a3-mes'); alvo = HOJE + dt.timedelta(1); toca(f'{nome_do_dia(alvo)}'); ok(ate(lambda: dia_na_tela() == nome_do_dia(alvo), 4), 'tocar num dia do mês vai para ele'); voltar(); ok(espera('Abrir o mês', 4), 'o voltar fecha o mês')
    arrasta(L * .8, A * .17, L * .2, A * .17, 160); ok(ate(lambda: dia_na_tela() == nome_do_dia(alvo + dt.timedelta(7)), 4), 'puxar a semana de lado anda sete dias'); toca('Voltar para hoje')
    arrasta(L * .7, A * .5, L * .55, A * .5, 700); time.sleep(.6); ok(dia_na_tela() == nome_do_dia(HOJE), 'puxar pouco e devagar volta ao mesmo dia'); arrasta(3, A * .5, L * .6, A * .5, 250); time.sleep(.5)

def caixa():
    zera(); x = HOJE + dt.timedelta(2); na_caixa(f'dentista {SEM[x.weekday()]} às 15h'); ok(espera('15:00 às 16:00', 4), 'a caixa mostra a hora entendida'); ok(ate(lambda: dia_na_tela() == nome_do_dia(x), 4), 'e o dia de trás acompanha'); foto('a4-caixa'); toca('Marcar', s=3)
    e = ate(lambda: tem('Dentista')); ok(e and e['start']['dateTime'].startswith(f'{x}T15:00') and e['end']['dateTime'].startswith(f'{x}T16:00'), 'o compromisso nasce no Google com dia e hora certos'); ok(espera('Desfazer', 3), 'com desfazer'); foto('a5-marcado'); toca('Desfazer'); ok(ate(lambda: not tem('Dentista')), 'desfazer tira do Google'); ok(espera('Dentista', 4, some=True), 'e da tela')
    toca('Voltar para hoje'); time.sleep(.6); na_caixa('comprar pilha'); ok(espera('Lembrete', 3), 'sem hora, vira lembrete'); toca('Marcar', s=3); l = ate(lambda: [i for i in docs('lembretes') if i['title'].lower() == 'comprar pilha']); ok(l and l[0]['date'] == str(HOJE) and not l[0].get('done'), 'o lembrete fica gravado hoje'); time.sleep(.5)
    toca('Comprar pilha'); time.sleep(.3)
    if achar('Salvar'): voltar(); m = [e for e in tela() if 'omprar pilha' in e['d'] and e['b'][2] < L * .3]; toca_em(*meio(m[0])) if m else None
    ok(ate(lambda: [i for i in docs('lembretes') if i.get('done')]), 'marcar grava feito'); ok(achar('omprar pilha'), 'e ele continua no lugar, sem sumir do dedo'); foto('a6-lembrete')

def compromisso():
    zera(); toca('Aula de desenho'); ok(espera('Editar', 4), 'a linha abre o compromisso'); time.sleep(.6); foto('a7-compromisso'); ok(achar('Sala 5'), 'com o lugar'); voltar(); ok(espera('Editar', 4, some=True), 'o voltar fecha'); ok(achar('Aula de desenho'), 'e a linha está de volta')
    toca('Aula de desenho'); toca('Editar'); ok(espera('Salvar', 4), 'Editar vira formulário no lugar'); time.sleep(.5); foto('a8-editar'); toca('Começa às 19:00'); time.sleep(.6); foto('a9-roda'); h = achar('Hora'); x, y = meio(h); arrasta(x, y, x, y + d(48), 500); time.sleep(.9); ok(achar('Começa às 18:00'), 'a roda anda uma hora'); ok(achar('Termina às 20:00'), 'e o fim anda junto')
    salvar(); e = ate(lambda: (lambda q: q if q['start']['dateTime'].startswith(f'{HOJE}T18:00') else None)(tem('Aula de desenho'))); ok(e and e['end']['dateTime'].startswith(f'{HOJE}T20:00') and e.get('location') == 'Sala 5', 'a hora nova chega ao Google, e o lugar fica'); toca('Desfazer'); ok(ate(lambda: tem('Aula de desenho')['start']['dateTime'].startswith(f'{HOJE}T19:00')), 'desfazer devolve a hora')
    toca('Aula de desenho'); espera('Editar'); time.sleep(.4); toca('Apagar'); ok(espera('Compromisso apagado', 3), 'apagar não pergunta e oferece a volta'); toca('Desfazer'); ok(espera('Aula de desenho', 4) and tem('Aula de desenho'), 'desfazer devolve o compromisso')
    toca('Aula de desenho'); espera('Editar'); time.sleep(.4); toca('Apagar'); ok(ate(lambda: not tem('Aula de desenho'), 25), 'sem desfazer, ele sai do Google')

def regua():
    zera(); e = achar('Aula de desenho'); x, y = meio(e); segura_e_leva(x, y, 0, -d(66), 3); foto('b1-regua-na-mao'); ok(espera('18:00 às 20:00', 3), 'segurar e puxar uma hora para cima mostra 18:00 às 20:00'); solta(x, y - d(66)); ok(ate(lambda: tem('Aula de desenho')['start']['dateTime'].startswith(f'{HOJE}T18:00')), 'soltar grava no Google'); time.sleep(.5); foto('b2-regua-solta')
    ok(achar('Pronto'), 'a régua fica aberta, com Pronto'); toca('Pronto'); ok(espera('Pronto', 4, some=True), 'Pronto volta para a lista'); time.sleep(.5); ok(achar('Aula de desenho'), 'com a linha no lugar'); foto('b3-lista')
    e = achar('Aula de desenho'); x, y = meio(e); alvo = achar(nome_do_dia(HOJE + dt.timedelta(1 if HOJE.weekday() != 5 else -1))); ax, ay = meio(alvo); segura_e_leva(x, y, ax - x, ay - y); foto('b4-outro-dia'); solta(ax, ay); d2 = HOJE + dt.timedelta(1 if HOJE.weekday() != 5 else -1); ok(ate(lambda: tem('Aula de desenho')['start']['dateTime'].startswith(f'{d2}T18:00')), 'levar até outro dia da semana muda o dia'); toca('Desfazer'); ok(ate(lambda: tem('Aula de desenho')['start']['dateTime'].startswith(f'{HOJE}T18:00')), 'e desfazer volta'); voltar(); ok(espera('Pronto', 4, some=True), 'o voltar sai da régua')

def repete():
    zera(); x = HOJE + dt.timedelta((0 - HOJE.weekday()) % 7 or 7); ir_para('agenda/inicio', d=x); time.sleep(1); ok(espera('Aula de violão', 6), 'a aula de segunda aparece'); toca('Aula de violão'); toca('Editar'); espera('Salvar'); time.sleep(.5); toca('Começa às 19:00'); time.sleep(.6); hx, hy = meio(achar('Hora')); arrasta(hx, hy, hx, hy + d(48), 500); time.sleep(.9); salvar(); ok(espera('Mudar quais dias?', 4), 'pergunta quais dias'); foto('b5-quais'); toca('Só este dia')
    f = lambda: [e for e in vivos('curso@group')]; ok(ate(lambda: [e for e in f() if e.get('recurringEventId') and e['start']['dateTime'].startswith(f'{x}T18:00')]), 'só este dia muda'); ok([e for e in f() if e.get('recurrence') and 'T19:00' in e['start']['dateTime']], 'e a série continua às 19h')
    time.sleep(.6); toca('Aula de violão'); espera('Editar'); time.sleep(.4); toca('Apagar'); ok(espera('Apagar quais dias?', 4), 'apagar também pergunta'); toca('Este e os próximos'); ok(ate(lambda: [e for e in f() if e.get('recurrence') and 'UNTIL' in ' '.join(e['recurrence'])], 25), 'este e os próximos: a série termina antes')

def escolhe(linha, item): toca(linha); espera(item, 4); time.sleep(.4); toca(item); time.sleep(.5)
def ve(t):
    """Rola a folha até isto ficar à vista, longe do pé."""
    for _ in range(4):
        b = achar(t)
        if b and b['b'][3] < A - d(60): return b
        arrasta(L // 2, int(A * .8), L // 2, int(A * .5), 300); time.sleep(.6)
    return achar(t)
def formulario():
    """O formulário inteiro: outra agenda, repetição, aviso, local e observação; dia inteiro de vários dias; o fim antes do começo; sair sem salvar."""
    zera(); toca('Anexar'); toca('Novo compromisso'); ok(espera('O que é?', 4) or campo(), 'o formulário abre com o cursor no título'); time.sleep(.6); escreve('Natacao'); time.sleep(.3); voltar(); time.sleep(.6); n = SEM[HOJE.weekday()]
    escolhe('Repete', ('Todo ' if HOJE.weekday() > 4 else 'Toda ') + n); escolhe('Agenda', 'Curso'); ve('Aviso'); escolhe('Aviso', '1h antes'); ve('Local'); toca('Local'); time.sleep(.7); escreve('Rua Um, 10'); voltar(); time.sleep(.5); foto('d1-formulario'); b = ve('Marcar'); toca('Marcar')
    f = lambda: next((e for e in vivos('curso@group') if e.get('summary') == 'Natacao'), None); e = ate(f); ok(e, 'nasce na agenda escolhida'); e = e or {}; print('   ', json.dumps(e, ensure_ascii=False)[:420])
    ok(any('WEEKLY' in x for x in e.get('recurrence', [])), 'com a repetição'); ok(e.get('location') == 'Rua Um, 10', 'com o local'); ok([x.get('minutes') for x in e.get('reminders', {}).get('overrides', [])] == [60], 'com o aviso'); ok(not tem('Natacao'), 'e só nela')
    abre(d=HOJE + dt.timedelta(7)); ok(espera('Natacao', 6), 'na semana seguinte ela aparece também')
    abre(d=HOJE); toca('Anexar'); toca('Novo compromisso'); time.sleep(.9); escreve('Feira'); time.sleep(.3); voltar(); time.sleep(.6); toca('Dia inteiro'); time.sleep(.5); toca('Termina: hoje'); time.sleep(.8); foto('d2-termina'); x = HOJE + dt.timedelta(1 if HOJE.weekday() != 5 else 7)
    alvos = [e for e in tela() if (e['d'] or e['t']).startswith(nome_do_dia(x))] or [e for e in tela() if e['t'] == str(x.day)]; ok(alvos, 'o mês pequeno abre no fim'); alvos and emu.tocar(alvos[-1]); time.sleep(.5); ve('Marcar'); toca('Marcar'); e = ate(lambda: tem('Feira')) or {}; print('   ', e.get('start'), e.get('end')); ok(e.get('start', {}).get('date') == str(HOJE) and e.get('end', {}).get('date') == str(x + dt.timedelta(1)), 'dia inteiro, de hoje até o dia escolhido')
    toca('Anexar'); toca('Novo compromisso'); time.sleep(.9); escreve('Rascunho'); time.sleep(.3); voltar(); time.sleep(.6); voltar(); ok(espera('Não ficou salvo', 4), 'sair sem salvar avisa'); toca('Voltar'); ok(ate(lambda: any('Rascunho' in e['t'] for e in tela()), 4), 'e um toque devolve o que ele escreveu'); ok(not tem('Rascunho'), 'sem ter gravado nada')
def convidados():
    """Compromisso com convidados: avisar ou não; o convite de outra pessoa não se edita."""
    zera(); x = HOJE + dt.timedelta(next(i for i in range(1, 8) if (HOJE + dt.timedelta(i)).weekday() in (0, 2, 4))); abre(d=x); ok(espera('Reunião do projeto', 6), 'a reunião com convidados aparece'); toca('Reunião do projeto'); espera('Editar'); time.sleep(.5); foto('d3-convidados'); ok(achar('Entrar na chamada'), 'com o botão da chamada'); ok(achar('2 convidados'), 'e quantos são'); g()
    toca('Apagar'); espera('Apagar quais dias?'); toca('Só este dia'); ok(espera('Avisar os 2 convidados?', 4), 'pergunta se avisa'); time.sleep(.5); foto('d4-avisar'); toca('Avisar'); juntos = []; ok(ate(lambda: juntos.extend(g()['pedidos']) or [p for p in juntos if 'sendUpdates' not in p and re.match(r'(DELETE|PATCH|PUT)', p) and ' all' in p], 25), 'e o Google recebe o pedido de mandar o e-mail'); print('   ', [p[:110] for p in juntos if not p.startswith('GET')][:4])
    abre(d=HOJE + dt.timedelta(1)); ok(espera('Almoço com a equipe', 6), 'o convite de outra pessoa aparece'); toca('Almoço com a equipe'); time.sleep(.9); ok(not achar('Editar'), 'sem Editar'); ok(achar('Quem organizou foi Bia'), 'dizendo quem organizou'); foto('d5-convite'); voltar(); time.sleep(.6); e = achar('Almoço com a equipe'); a, b = meio(e); segura_e_leva(a, b, 0, d(66), 3); solta(a, b + d(66)); ok(espera('Só quem organizou pode mudar', 3), 'segurar e puxar explica por que não anda'); h = next((e['start']['dateTime'][11:16] for e in vivos('trabalho@group') if e.get('summary') == 'Almoço com a equipe'), ''); ok(h == '12:30', 'e nada mudou no Google')
def recusa():
    """O Google recusa depois de a tela já ter mudado: volta como era, avisa, e Tentar manda de novo."""
    zera(); teste('google-dono?id=gaula'); toca('Aula de desenho'); toca('Editar'); espera('Salvar'); time.sleep(.5); toca('Começa às 19:00'); time.sleep(.6); x, y = meio(achar('Hora')); arrasta(x, y, x, y + d(48), 500); time.sleep(.9); salvar(); ok(espera('O Google recusou a mudança', 15), 'a recusa aparece'); foto('d6-recusa'); ok(espera('19:00', 3), 'e o compromisso volta como era'); teste('google-dono?id=gaula&eu=1'); toca('Tentar'); ok(ate(lambda: tem('Aula de desenho')['start']['dateTime'].startswith(f'{HOJE}T18:00'), 25), 'Tentar manda de novo, e agora vai')
def enderecos():
    """O que abre a Agenda de fora: um dia, um compromisso, um texto; e a busca do app."""
    def vai(x): adb('shell', 'am', 'start', '-n', f'{PAC}/app.minhavida.MainActivity', '-e', 'destino', "'AGENDA|" + x + "'"); time.sleep(1.2)
    zera(); x = HOJE + dt.timedelta(5); vai(f'dia:{x}'); ok(ate(lambda: dia_na_tela() == nome_do_dia(x), 5), 'dia: abre no dia'); vai('evento:gaula'); ok(espera('Sala 5', 6), 'evento: abre o compromisso'); voltar(); time.sleep(.5); vai('novo:dentista amanhã às 14h'); ok(espera('14:00', 5) or espera('14h', 2), 'novo: põe o texto na caixa, já entendido'); foto('d7-endereco')
def sem_rede():
    zera(); emu.main(['rede', 'off']); adb('reverse', '--remove-all'); teste('cair?ms=300'); time.sleep(1); x = HOJE + dt.timedelta(1); na_caixa('barbeiro amanhã às 16h'); toca('Marcar', s=4); ok(espera('Barbeiro', 4), 'sem rede, aparece na hora'); foto('b6-sem-rede'); ok(not tem('Barbeiro'), 'e ainda não está no Google'); time.sleep(1)
    adb('shell', 'am', 'force-stop', PAC); emu.iniciar(); ir_para('agenda/inicio', d=x); ok(espera('Barbeiro', 10), 'fechado à força e reaberto, continua lá'); ok(achar('Sem conexão') or achar('Vai para o Google'), 'e diz que falta mandar'); foto('b7-reaberto')
    emu.main(['rede', 'on']); adb('reverse', 'tcp:8790', 'tcp:' + os.environ.get('MV_SERVIDOR', '8790')); ok(ate(lambda: tem('Barbeiro'), 60), 'a rede volta e o compromisso chega ao Google'); ok(len([e for e in vivos() if e.get('summary') == 'Barbeiro']) == 1, 'uma vez só')

def estados():
    zera(); teste('google-fora'); toca('Anexar'); espera('Agendas'); time.sleep(.5); ok(desenhado(achar('Agendas')), 'o menu aparece desenhado'); toca('Agendas'); time.sleep(.6); foto('b8-agendas'); toca('Atualizar'); ok(espera('Não respondeu', 8), 'Google fora do ar: Agendas diz'); voltar(); ok(espera('O Google Agenda não respondeu', 4), 'e a linha em cima da caixa também'); ok(achar('Aula de desenho'), 'sem perder o que já tinha'); foto('b9-falhou'); teste('google-ok'); toca('Tentar'); ok(espera('O Google Agenda não respondeu', 8, some=True), 'Tentar resolve')
    toca('Anexar'); toca('Agendas'); time.sleep(.6); toca('Mostrar Pessoal'); time.sleep(.4); voltar(); ok(espera('Aula de desenho', 4, some=True), 'esconder a agenda tira da tela'); ok(ate(lambda: [i for i in docs('ajustes') if i['id'] == 'agenda' and i.get('ocultas')]), 'e a escolha fica gravada'); toca('Anexar'); toca('Agendas'); time.sleep(.6); toca('Mostrar Pessoal'); voltar(); ok(espera('Aula de desenho', 4), 'mostrar devolve')
    teste('agenda?v=0'); abrir_app('agenda/inicio', limpo=True); ok(espera('Ver também o Google Agenda?', 10), 'sem o Google ligado, oferece'); foto('c1-nunca'); na_caixa('padaria hoje às 23h'); toca('Marcar', s=4); ok(ate(lambda: [i for i in docs('events') if i['title'] == 'Padaria']), 'sem o Google, o compromisso fica só no app'); teste('agenda?v=1')

def larguras():
    zera(); teste('zerar'); w, h = tamanho(); de = densidade()
    for larg in (360, 390, 411):
        adb('shell', 'wm', 'density', str(round(w * 160 / larg))); time.sleep(1.5); abrir_app('agenda/inicio'); espera('Aula de desenho', 12); time.sleep(.6); foto(f'c2-dia-{larg}'); toca('Abrir o mês'); time.sleep(.7); foto(f'c3-mes-{larg}'); voltar(); toca('Anexar'); toca('Novo compromisso'); time.sleep(1.2); foto(f'c4-form-{larg}'); ok([x for x in textos() if x.startswith('Começa às')] and [x for x in textos() if x.startswith('Termina às')], f'o formulário cabe em {larg}'); voltar(); voltar()
    adb('shell', 'wm', 'density', 'reset')


TODOS = [dia, caixa, compromisso, regua, repete, formulario, convidados, recusa, enderecos, sem_rede, estados, larguras]; so = [x for x in os.environ.get('MV_SO', '').split(',') if x]
try:
    for f in TODOS:
        if not so or f.__name__ in so: print('==', f.__name__, flush=True); f()
finally: adb('shell', 'wm', 'density', 'reset', ok=False); emu.main(['rede', 'on'])
fim()
