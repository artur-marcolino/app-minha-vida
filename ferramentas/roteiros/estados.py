"""As mesmas funções com o aparelho em outro estado: bloqueado, com o conteúdo escondido, só com dados móveis, economizando bateria, com os avisos desligados e com a conversa à vista."""
from comum import *

def aprovou(n, q): return ate(lambda: decisoes()[n:] == [q], 15)
def de_fora(texto):
    """Pede com o app aberto e sai antes de a resposta chegar."""
    sossegado(); reabrir(); ir('RAMI|'); mandar(texto); casa()

def desbloquear(): adb('shell', 'input', 'keyevent', '82'); time.sleep(1.2); digitar_pin()
def barra_limpa():
    """Espera o que os blocos anteriores ainda vão avisar e tira tudo."""
    casa(); sossegado(); time.sleep(8); limpar(); return ate(lambda: not avisos() or limpar(), 10)
@bloco
def preparar():
    adb('shell', 'settings put secure lock_screen_show_notifications 1; settings put secure lock_screen_allow_private_notifications 1'); rede()
    ok('abre', abrir(limpo=True)); teste('avisos?v=1'); ok('aparelho registrado para receber avisos', registrado()); tocar('Rami')
@bloco
def bloqueado():
    """Aprovar é do dono: pede o desbloqueio. Recusar é seguro e vale na hora."""
    por_pin()
    try:
        n = len(decisoes()); de_fora('trabalho aprovar chamado fechado'); trancar(); ok('o pedido chega com o celular bloqueado', trancado() and ate(lambda: aviso('OK: Fechado'), 45)); trancar(); foto('01-bloqueado')
        ok('e aparece na tela de bloqueio', espera('Precisa do seu OK: Fechado', 8)); apertar('Aprovar', de='Fechado'); time.sleep(4); foto('02-pede-pin')
        ok('Aprovar não vale sem desbloquear', decisoes()[n:] == [] and trancado(), decisoes()[n:]); ok('pede o PIN', espera('PIN', 5)); digitar_pin(); ok('com o PIN, aprova', aprovou(n, 'once'), decisoes()[n:])
        n = len(decisoes()); de_fora('trabalho aprovar chamado negado'); trancar(); ate(lambda: aviso('OK: Negado'), 45); trancar(); apertar('Recusar', de='Negado'); ok('Recusar vale sem desbloquear', aprovou(n, 'deny') and trancado(), decisoes()[n:]); desbloquear()
        barra_limpa(); de_fora('trabalho de contas chamado trancado'); trancar(); ate(lambda: aviso('Terminou o “Trancado'), 60); trancar(); tocar('Terminou o “Trancado'); ok('tocar na mensagem pede o PIN', espera('PIN', 6) and trancado()); digitar_pin(); ok('e abre a conversa', espera('Fale com a Rami', 12) and espera('Terminou o “Trancado', 8)); foto('03-depois-do-pin')
    finally: tirar_pin()
@bloco
def conteudo_escondido():
    """Quem escolheu esconder o conteúdo na tela de bloqueio não vê o comando nem o texto."""
    por_pin(); adb('shell', 'settings', 'put', 'secure', 'lock_screen_allow_private_notifications', '0')
    try:
        de_fora('trabalho aprovar chamado oculto'); trancar(); ate(lambda: aviso('OK: Oculto'), 45); trancar(); ok('só diz que há um pedido', espera('Precisa do seu OK.', 8) or tem('Minha Vida')); t = ver(); foto('04-escondido'); ok('sem o nome nem o comando', 'Oculto' not in t and 'Publicar' not in t and 'instalar.sh' not in t, t[:300])
    finally: adb('shell', 'settings', 'put', 'secure', 'lock_screen_allow_private_notifications', '1'); tirar_pin()
    outro_aparelho(False); sumiu('oculto')
@bloco
def dados_moveis():
    try:
        adb('shell', 'am', 'set-standby-bucket', PACOTE, 'active') # o app muito aberto e fechado pela prova cai na fila dos pouco usados
        ok('só dados móveis', rede(wifi=False)); n = len(decisoes()); pedir('movel'); apertar('Aprovar', de='Movel'); ok('aprova pelos dados móveis', aprovou(n, 'once')); cortina(False); reabrir()
        ir('TAREFAS|'); teste('cair?ms=9000'); t = time.time(); tocar('Pagar boleto sexta'); escrever('Enviada pelos dados'); fechar_teclado(); tocar('Adicionar tarefa'); espera('Enviada pelos dados', 5); casa(); time.sleep(1.5); adb('shell', 'am', 'kill', PACOTE); time.sleep(max(0, 10 - (time.time() - t)))
        ok('o que faltava enviar sobe com o app fechado', ate(lambda: any(x['title'] == 'Enviada pelos dados' for x in itens('tasks')), 160)); ok('sem Wi-Fi o tempo todo', rede_em_uso() == 'CELLULAR')
    finally: rede()
@bloco
def economia_de_bateria():
    try:
        de_fora('trabalho aprovar chamado cochilo'); adb('shell', 'dumpsys battery unplug; input keyevent 223; dumpsys deviceidle force-idle deep'); ok('cochilando', 'IDLE' in adb('shell', 'dumpsys', 'deviceidle', 'get', 'deep')); ok('o pedido chega mesmo assim', ate(lambda: aviso('OK: Cochilo'), 45), avisos())
    finally: adb('shell', 'dumpsys deviceidle unforce; dumpsys battery reset; input keyevent 224; wm dismiss-keyguard')
    time.sleep(1); outro_aparelho(False); sumiu('cochilo')
@bloco
def conversa_a_vista():
    barra_limpa(); reabrir(); ir('RAMI|'); mandar('trabalho de gastos'); fechar_teclado(); ok('a mensagem aparece na conversa', espera('Terminou o', 60)); time.sleep(5); ok('e não vira aviso', not aviso('Terminou o'), avisos())
    # de outra conversa, com o app aberto: avisa
    mandar('trabalho de contas'); time.sleep(2); ir('HABITOS|'); ok('com o app aberto noutra área, avisa', ate(lambda: aviso('Terminou o'), 60), avisos())
    a = aviso('Terminou o'); ir('RAMI|conversa:' + (a[0][0][5:] if a else '')); ok('abrir a conversa tira o aviso', a and ate(lambda: not aviso('Terminou o'), 12), avisos())
@bloco
def avisos_desligados():
    ir('AJUSTES|'); chave = 'Avisar quando a Rami responder'; [emu('rolar', 'baixo') for _ in range(2) if not tem(chave)]; tocar(chave); ok('desligar tira o registro do aparelho', ate(lambda: 'avisos.endereco' not in guardado(), 12)); barra_limpa(); de_fora('trabalho de gastos'); time.sleep(22); ok('desligado não avisa', not avisos(), avisos())
    ir('AJUSTES|'); [emu('rolar', 'baixo') for _ in range(2) if not tem(chave)]; tocar(chave); ok('ligar registra de novo', registrado()); barra_limpa(); de_fora('trabalho de contas'); ok('e volta a avisar', ate(lambda: aviso('Terminou o'), 60), avisos())
    # a permissão tirada nos Ajustes do Android
    adb('shell', 'pm', 'revoke', PACOTE, 'android.permission.POST_NOTIFICATIONS'); reabrir(); ok('sem a permissão o app funciona', espera('Tarefas') and not tem('Entrar com o Google')); adb('shell', 'pm', 'grant', PACOTE, 'android.permission.POST_NOTIFICATIONS'); matar(); barra_limpa(); reabrir(); time.sleep(4); de_fora('trabalho de gastos'); ok('devolvida a permissão, avisa', ate(lambda: aviso('Terminou o'), 60), avisos())
fim()
