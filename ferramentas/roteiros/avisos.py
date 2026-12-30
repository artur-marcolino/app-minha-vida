"""Notificações no Android, com push de verdade pelo Google: o texto da Rami, tocar abre a conversa, aprovar e recusar pelos botões, outro aparelho, vencido e sem rede. Precisa de internet."""
from comum import *

@bloco
def preparar():
    ok('abre', abrir(limpo=True)); teste('avisos?v=1'); ok('aparelho registrado para receber avisos', registrado())
@bloco
def mensagem():
    conversa_nova(); mandar('trabalho de gastos'); espera('Aviso quando ficar pronto', 25); casa(); a = ate(lambda: aviso('Terminou o'), 60)
    ok('a mensagem da Rami vira notificação, com o texto', a, avisos()); ok('uma só', len(avisos()) == 1, avisos()); cortina(); foto('01-mensagem')
    tocar('Terminou o'); ok('tocar abre a conversa', na_conversa('Terminou o')); ok('e tira o aviso da barra', ate(lambda: not avisos(), 8), avisos())
@bloco
def aprovar_com_toque_duplo():
    n = len(decisoes()); pedir('um'); foto('02-pedido'); apertar('Aprovar', 2, 'Um'); ok('o aviso sai', sumiu('um')); ok('aprovou uma vez só', decisoes()[n:] == ['once'], decisoes()); cortina(False)
@bloco
def recusar():
    n = len(decisoes()); pedir('dois'); apertar('Recusar', de='Dois'); ok('o aviso sai', sumiu('dois')); ok('a recusa chega', decisoes()[n:] == ['deny'], decisoes()); cortina(False)
@bloco
def respondido_em_outro_aparelho():
    pedir('tres'); outro_aparelho(True); ok('o aviso some sozinho', sumiu('tres')); cortina(False)
@bloco
def tocar_com_o_app_em_outro_lugar():
    """O toque leva à conversa certa de onde quer que o app esteja: noutra área, noutra conversa ou fora da memória."""
    for onde in ('noutra área', 'fora da memória'):
        limpar(); sossegado(); reabrir(); conversa_nova(); mandar('trabalho de contas')
        if onde == 'noutra área': ir('TELA|notas/inicio'); ok('está em Notas', espera('Nova nota') and not tem('Responder')) # antes de a mensagem chegar: com a conversa à vista ela nem vira aviso
        casa(); ok(f'{onde}: a mensagem chega', ate(lambda: aviso('Terminou o'), 60), avisos())
        if onde == 'fora da memória': ok('saiu da memória', sair_da_memoria())
        cortina(); tocar('Terminou o'); ok(f'{onde}: tocar abre a conversa', na_conversa('Terminou o')); cortina(False)
@bloco
def dois_pedidos_ao_mesmo_tempo():
    """Cada botão responde ao seu pedido: aprova o primeiro, que não é o de cima, e recusa o outro."""
    limpar()
    for nome in ('alfa', 'beta'): reabrir(); conversa_nova(); mandar('trabalho aprovar chamado ' + nome); casa(); ok(f'{nome}: o pedido chega', ate(lambda: aviso('OK: ' + nome.title()), 45), avisos())
    for nome, bot, fala in (('Alfa', 'Aprovar', 'Relatório pronto'), ('Beta', 'Recusar', 'negou')):
        cortina(); apertar(bot, de=nome); ok(f'{bot} no aviso de {nome} vale para {nome}', ate(lambda: fala in agentes()[nome]['resultado'], 25), {k: (v['estado'], v['resultado'][:60]) for k, v in agentes().items()}); cortina(False)
@bloco
def vencido():
    pedir('quatro'); teste('avisos?v=0'); outro_aparelho(False); n = decisoes(); apertar('Aprovar', de='Quatro'); ok('diz que já não vale', ate(lambda: aviso('já expirou ou já foi respondido'), 12), avisos()); ok('e não aprova nada', decisoes() == n); foto('03-vencido'); teste('avisos?v=1'); emu('tocar', 'Clear all', quieto=True); cortina(False)
@bloco
def sem_rede():
    pedir('cinco'); n = decisoes(); p = botao('Aprovar', 'Cinco'); cair() # tirar o "adb reverse" não basta: a conexão já aberta continua valendo
    if isinstance(p, tuple): adb('shell', 'input', 'tap', str(p[0]), str(p[1]))
    ok('diz que não foi enviado', ate(lambda: aviso('Não foi enviado') or aviso('Não consegui confirmar') or aviso('não confirmou'), 15), avisos())
    levantar(); time.sleep(2); ok('e nada foi aprovado, nem quando a rede volta', decisoes() == n)
    cortina(); apertar('Aprovar', de='Cinco'); ok('com a rede de volta, o mesmo botão funciona', ate(lambda: decisoes()[len(n):] == ['once'], 15), decisoes()); cortina(False)
@bloco
def chave_nos_ajustes():
    reabrir(); ir('TELA|chat/ajustes'); tocar('Avisos'); ok('desligar tira o registro do aparelho', ate(lambda: 'avisos.endereco' not in guardado(), 12)); casa(); avisados(2); limpar(); reabrir(); conversa_nova(); mandar('trabalho de gastos'); casa(); avisados(5); ok('desligado não avisa', not avisos(), avisos())
    reabrir(); ir('TELA|chat/ajustes'); tocar('Avisos'); ok('ligar registra de novo', registrado()); conversa_nova(); mandar('trabalho de contas'); casa(); ok('e volta a avisar', ate(lambda: aviso('Terminou o'), 60), avisos())
fim()
