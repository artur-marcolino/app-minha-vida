"""Tela de agentes: lista, aprovar, negar, corrigir, parar, continuar e o caminho do Voltar."""
from comum import *
P = 'Publicar a correção da Agenda'; G = 'Gráfico de gastos por categoria'
def cena():
    teste('zerar'); cookie(True); teste('agentes'); ok('o pedido está no servidor', ate(lambda: agentes()[P].get('pedidos'), 20))

@bloco
def lista():
    abrir(limpo=True); tocar('Rami'); espera('RAMI.SYS'); tocar('Agentes'); ok('lista vazia', espera('Nenhum agente')); cena()
    ok('três grupos', espera('PRECISA DE VOCÊ', 25) and tem('TRABALHANDO')); foto('01-lista')
@bloco
def aprovar():
    tocar('Aprovar: ' + P); ok('sai de "precisa de você" na hora', ate(lambda: not tem('PRECISA DE VOCÊ'), 1.5)); ok('servidor: seguiu e terminou', ate(lambda: agentes()[P]['estado'] == 'pronto', 30) and 'Relatório pronto' in agentes()[P]['resultado'], agentes()[P])
@bloco
def negar_pelo_detalhe():
    cena(); espera('PRECISA DE VOCÊ', 20); tocar(P); ok('cartão com o comando inteiro', espera('APROVAR.DLG') and tem('servidor/instalar.sh')); foto('02-pedido')
    tocar('Negar: ' + P); ok('servidor: negado', ate(lambda: 'negou' in agentes()[P]['resultado'], 20), agentes()[P]); ok('o detalhe mostra o resultado', espera('Parei porque você negou', 10)); voltar()
@bloco
def corrigir_e_parar():
    espera('TRABALHANDO'); tocar(G); espera('AGENTE.EXE'); tocar('Corrigir este agente'); escrever('Usa só o mês atual, por favor'); tocar('Enviar'); ok('confirma', espera('ele recebeu no meio do trabalho', 8))
    n = lambda: sum(r['orientacoes'].count('Usa só o mês atual, por favor') for r in hermes()); ate(n, 8); time.sleep(1); ok('a orientação chegou uma vez', n() == 1, [r['orientacoes'] for r in hermes()]); fechar_teclado()
    tocar('Parar este agente'); ok('tela: parado', espera('PARADO', 8)); ok('servidor: parado', ate(lambda: agentes()[G]['estado'] == 'parado', 8)); foto('03-parado')
@bloco
def continuar():
    # com as três vagas ocupadas o retomado espera a vez, e o app diz isso; quando uma abre, ele começa sozinho
    tocar('Pedir mais a este agente'); escrever('Continua (demorado)'); tocar('Enviar'); ok('volta a trabalhar, ou diz que espera a vez', ate(lambda: re.search('ele voltou a trabalhar|ele está na fila.*começa sozinho', ver()), 8)); ok('servidor: rodando de novo, sem outro toque', ate(lambda: agentes()[G]['estado'] == 'rodando', 25))
    fechar_teclado()
    if tem('AGENTE.EXE'): voltar()
@bloco
def terminado_e_voltar():
    ok('lista', espera('TERMINADOS') or emu('rolar', 'baixo') and espera('TERMINADOS')); tocar('Planilha do aluguel'); ok('resultado', espera('12 meses lançados')); ok('terminado não tem Parar', not tem('Parar este agente'))
    tocar('Ver tudo o que ele fez'); ok('conversa do agente', espera('Pedido: Planilha do aluguel', 10)); voltar(); ok('volta ao detalhe', espera('AGENTE.EXE')); voltar(); voltar(); ok('volta à Rami', espera('RAMI.SYS'))
@bloco
def conversa_ativa():
    # a Rami já respondeu e só os agentes trabalham: a conversa aparece ativa na entrada, na lista e dentro dela, e apaga sozinha quando eles acabam
    ok('entrada: agentes trabalhando', espera('agentes trabalhando', 20)); tocar('Conversas'); ok('lista: agentes trabalhando', espera('CONVERSAS.DIR') and espera('agentes trabalhando', 8)); foto('04-lista-de-conversas')
    tocar('Ideias para Finanças'); ok('dentro: agentes trabalhando', espera('Ver os agentes', 10)); ok('sem parecer que a Rami responde', not tem('Parar resposta')); foto('05-dentro'); mandar('oi'); ok('escrever continua livre', ate(lambda: any(r['input'].startswith('oi') for r in hermes()), 8), hermes()[-1:])
    teste('parar'); ok('dentro: apaga com a tela parada', ate(lambda: not tem('Ver os agentes') and not tem('Ver o agente'), 25)); fechar_teclado(); voltar(); ok('lista: apaga', espera('CONVERSAS.DIR') and ate(lambda: not tem('trabalhando'), 25)); foto('06-apagou'); voltar()
fim()
