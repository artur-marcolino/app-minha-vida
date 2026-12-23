"""Hábitos: marcar, desfazer, quantidade, dia passado, criar e sem rede."""
from comum import *
D = lambda n=0: (datetime.date.today() + datetime.timedelta(n)).isoformat()
def hab(n): return next(x for x in itens('habits') if x['name'] == n)
def lg(n, d=0): return hab(n)['log'].get(D(d))
SEM = ['segunda', 'terça', 'quarta', 'quinta', 'sexta', 'sábado', 'domingo']; MES = 'janeiro fevereiro março abril maio junho julho agosto setembro outubro novembro dezembro'.split()
def por_extenso(n): d = datetime.date.today() + datetime.timedelta(n); return f'{SEM[d.weekday()]}, {d.day} de {MES[d.month - 1]}'

@bloco
def marcar():
    mudar('habits', lambda d: d['items'].append({'id': 'hler', 'name': 'Ler', 'color': 'gold', 'goal': 30, 'unit': 'min', 'part': 'n', 'log': {D(): 10}, 'start': D(-9), 'novo': 7})); abrir(limpo=True); ir('HABITOS|')
    tocar('Marcar Meditar'); ok('marca', ate(lambda: lg('Meditar') is True)); tocar('Desmarcar Meditar'); ate(lambda: lg('Meditar') is None, 5); tocar('Desfazer'); ok('desfazer devolve a marca', ate(lambda: lg('Meditar') is True)); tocar('Desmarcar Meditar'); ok('desmarca', ate(lambda: lg('Meditar') is None))
@bloco
def quantidade():
    tocar('Completar a meta de Ler'); ok('completa a meta', ate(lambda: lg('Ler') == 30)); ok('campo desconhecido fica', hab('Ler').get('novo') == 7)
    antes = lg('Beber água') or 0; [tocar('Beber água: mais 1') for _ in range(3)]; tocar('Beber água: menos 1'); ok('mais e menos', ate(lambda: (lg('Beber água') or 0) == antes + 2), lg('Beber água'))
@bloco
def dia_passado():
    tocar(por_extenso(-1)); antes = lg('Meditar', -1); tocar('Desmarcar Meditar' if antes else 'Marcar Meditar'); ok('muda ontem sem mexer em hoje', ate(lambda: lg('Meditar', -1) != antes) and lg('Meditar') is None)
@bloco
def criar():
    ir('HABITOS|novo'); tocar('Nome'); escrever('Regar as plantas'); fechar_teclado(); emu('rolar', 'baixo'); emu('rolar', 'baixo'); tocar('Salvar'); ok('cria', ate(lambda: hab('Regar as plantas')))
fim()
