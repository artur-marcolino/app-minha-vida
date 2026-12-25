"""Agenda: compromissos do app e do Google (de mentira), editar só o que mudou, convidados, repetição e vários dias."""
from comum import *
H = datetime.date.today(); iso = lambda n: (H + datetime.timedelta(n)).isoformat()
google = lambda: teste('google')
if isinstance(google(), str): _g = google; google = lambda: json.loads(_g())
def campo(nome): tocar(nome); ate(teclado, 4); quieta() # antes do teclado, o campo ainda não tem o cursor: a tecla Fim se perderia
def mandou():
    """O que o Google recebeu de escrita: espera chegar a primeira e mais 1 s, para ver se não vem outra."""
    l = []; escritas = lambda: l.extend(x for x in google()['pedidos'] if x.startswith('PATCH')) or l
    ate(escritas, 8); time.sleep(1); return escritas()
def acrescenta(t): emu_teclas(123); time.sleep(.2); escrever(t); fechar_teclado()
def meu(): return [x for x in itens('events') if x['id'] == 'zz1']

@bloco
def local():
    mudar('events', lambda d: d['items'].append(dict(id='zz1', title='Campo extra', date=iso(1), time='15:00', note='nota antiga', zz={'a': 1}, ex=1))); abrir(limpo=True); ir('AGENDA|dia:' + iso(1)); ok('dia pelo endereço', espera('Reunião de planejamento'))
    tocar('Campo extra'); campo('Título'); acrescenta(' EDITADO'); tocar('Salvar'); e = ate(lambda: [x for x in meu() if x['title'] == 'Campo extra EDITADO']); ok('editar preserva o campo que o app não conhece', e and e[0]['zz'] == {'a': 1} and e[0]['note'] == 'nota antiga', meu())
    tocar('Campo extra'); tocar('Apagar compromisso'); ok('apaga no servidor', ate(lambda: not meu(), 6)); tocar('Desfazer'); ok('desfazer devolve', ate(meu))
@bloco
def do_google():
    ir('AGENDA|dia:' + iso(1)); tocar('Reunião de planejamento'); ok('evento de outra pessoa não se edita', espera('Só quem organizou') and not tem('Editar')); voltar()
    ir('AGENDA|evento:g:gsem'); ok('abre pelo endereço', espera('Orientação semanal')); google(); tocar('Editar'); campo('Título'); acrescenta(' X'); ok('avisa que repete', espera('só para este dia')); tocar('Salvar'); q = mandou(); ok('manda só o título e avisa os convidados', len(q) == 1 and '"start"' not in q[0] and ' all ' in q[0], q)
    ir('AGENDA|evento:g:gferias'); tocar('Editar'); campo('Título'); acrescenta(' ao sul'); tocar('Salvar'); mandou(); v = [x for x in google()['eventos'] if x['id'] == 'gferias'][0]; ok('vários dias mantém as datas', v['summary'] == 'Viagem ao sul' and v['start'] == {'date': iso(3)} and v['end'] == {'date': iso(6)}, v)
fim()
