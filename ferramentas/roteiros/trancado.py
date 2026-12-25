"""Os botões do pedido de aprovação com o celular bloqueado, com e sem PIN. Aprovar exige o aparelho desbloqueado; recusar vale sempre.
Roda no Android 17 e, com MV_ANDROID=10, 11 ou 12, nos antigos (bancada.sh antigos): a tela de bloqueio de cada um é diferente."""
from comum import *
from comum import _emu
ANDROID = int(adb('shell', 'getprop', 'ro.build.version.release').split('.')[0] or 0); PEDE = ANDROID >= 12 # do 12 em diante o próprio Android pede o PIN antes de entregar o toque
print(f'      Android {ANDROID}', flush=True)

def decidiu(n, q, s=15): return ate(lambda: decisoes()[n:] == [q], s) and not ate(lambda: decisoes()[n:] != [q], 2)
def nada(n): return not ate(lambda: decisoes()[n:], 6)
def pedido_trancado(nome):
    """O pedido chega e o aparelho está bloqueado, com ele na tela de bloqueio."""
    sossegado(); reabrir(); ir('RAMI|'); mandar('trabalho aprovar chamado ' + nome); casa(); trancar(); v = ate(lambda: aviso('OK: ' + nome.title()), 45 if PEDE else 120); trancar() # nos antigos o Google às vezes demora a entregar
    return ok(f'{nome}: o pedido está na tela de bloqueio', v and trancado() and espera('OK: ' + nome.title(), 10), avisos()) or desistir(nome)
def desistir(nome): raise RuntimeError('sem o pedido na tela de bloqueio não há o que provar')
def tocar_no(t):
    """O 10 e o 11 pedem dois toques quase juntos na tela de bloqueio; outro aviso que chega empurra a lista, e por isso quem chama insiste."""
    e = _emu.parado(t)
    if e: _emu.leitor_diz(f"tocar {(e['b'][0] + e['b'][2]) // 2} {(e['b'][1] + e['b'][3]) // 2} {1 if PEDE else 2} 40")
    return e
def digitar_pin():
    adb('shell', f'input text {PIN}; input keyevent 66')
    if not ate(lambda: not trancado(), 3): emu('tocar', 'Enter', quieto=True) # o Android 10 às vezes não ouve a tecla: vai o botão da tela
    ate(lambda: not trancado(), 5); quieta()
def abrir_com_pin():
    """O 10 às vezes ignora a tecla que chama o PIN: aí é arrastar para cima, como o dono faz."""
    def tenta():
        if trancado(): adb('shell', 'input', 'keyevent', '82'); espera('PIN', 2) or (emu('rolar', 'baixo'), espera('PIN', 2)); tem('PIN') and digitar_pin()
        return not trancado()
    return ate(tenta, 30)

@bloco
def preparar():
    tirar_pin() # uma rodada cortada no meio o deixa posto
    adb('shell', 'settings put secure lock_screen_show_notifications 1; settings put secure lock_screen_allow_private_notifications 1')
    ok('abre', abrir(limpo=True)); teste('avisos?v=1'); ok('aparelho registrado para receber avisos', registrado(60)); tocar('Rami')
    if ANDROID < 17: # recém-ligado, o emulador antigo demora a se ligar ao Google
        def primeiro(): reabrir(); ir('RAMI|'); mandar('trabalho de contas'); casa(); return ate(lambda: aviso('Terminou o'), 70)
        ok('o primeiro aviso chega', primeiro() or primeiro() or primeiro(), avisos()); limpar()
@bloco
def aprovar_bloqueado():
    por_pin()
    try:
        n = len(decisoes()); pedido_trancado('fechado'); foto('01-bloqueado'); apertar('Aprovar', de='Fechado')
        ok('Aprovar não vale com o celular bloqueado', nada(n) and trancado(), decisoes()[n:]); foto('02-depois-do-toque')
        if PEDE: ok('o Android pede o PIN', tem('PIN')); digitar_pin(); ok('com o PIN, aprova uma vez', decidiu(n, 'once'), decisoes()[n:])
        else:
            ok('o aviso diz o que fazer', aviso('Desbloqueie o celular e toque em Aprovar de novo.'), avisos()); ok('desbloqueia com o PIN', abrir_com_pin()); ok('desbloquear, sozinho, não aprova', nada(n), decisoes()[n:])
            cortina(); apertar('Aprovar', de='Fechado'); ok('desbloqueado, aprova uma vez', decidiu(n, 'once'), decisoes()[n:]); cortina(False)
        ok('o aviso sai', sumiu('fechado'), avisos())
    finally: tirar_pin()
@bloco
def aprovar_por_fora():
    """O toque entregue direto ao app, sem passar pela tela de bloqueio: a regra tem de valer nele também."""
    por_pin()
    try:
        n = len(decisoes()); pedido_trancado('relogio'); p = [x for x in http('GET', '/api/hermes/avisos?desde=1')['pedidos'] if x['quem'].lower() == 'relogio'][-1]; corpo = json.dumps({'conversa': p['conversa'], 'titulo': p['titulo'], 'pedido': {k: p[k] for k in ('id', 'run', 'quem', 'motivo', 'comando')}}, ensure_ascii=True)
        def direto(acao): return adb('shell', f"su 0 am broadcast -n {PACOTE}/app.minhavida.avisos.Resposta -a app.minhavida.{acao} -d pedido:{p['id']} --es corpo '{corpo}'")
        r = direto('APROVAR'); ok('o toque chega ao app', 'Broadcast completed' in r and 'rror' not in r, r); ok('e não aprova', nada(n) and trancado(), decisoes()[n:]); ok('o aviso diz o que fazer', aviso('Desbloqueie o celular'), avisos()); foto('03-por-fora')
        direto('RECUSAR'); ok('Recusar vale: não autoriza nada', decidiu(n, 'deny'), decisoes()[n:])
    finally: tirar_pin()
@bloco
def recusar_e_abrir_bloqueado():
    por_pin()
    try:
        n = len(decisoes()); pedido_trancado('negado'); apertar('Recusar', de='Negado'); ok('Recusar vale bloqueado', decidiu(n, 'deny') and trancado(), decisoes()[n:]); ok('e desbloqueia com o PIN', abrir_com_pin())
        n = len(decisoes()); pedido_trancado('corpo'); ate(lambda: tem('PIN') or (tocar_no('OK: Corpo') and espera('PIN', 4)), 25)
        ok('tocar no aviso pede o PIN', tem('PIN') and trancado()); foto('04-tocar'); ok('e não aprova', nada(n)); digitar_pin(); ok('com o PIN, abre a conversa', espera('Fale com a Rami', 15))
        outro_aparelho(False); sumiu('corpo')
    finally: tirar_pin()
@bloco
def sem_pin():
    """Sem PIN não há dono a conferir: quem pega o celular já entra no app. Aprovar vale direto, como em qualquer aviso."""
    era = adb('shell', 'locksettings', 'get-disabled').strip(); adb('shell', 'locksettings', 'set-disabled', 'false') # o emulador costuma vir sem tela de bloqueio nenhuma
    try: n = len(decisoes()); pedido_trancado('livre'); apertar('Aprovar', de='Livre'); foto('05-sem-pin'); ok('sem PIN, aprova uma vez', decidiu(n, 'once'), decisoes()[n:]); ok('o aviso sai', sumiu('livre'), avisos())
    finally: adb('shell', f"locksettings set-disabled {'true' if era == 'true' else 'false'}; wm dismiss-keyguard"); ate(lambda: not trancado(), 5)
@bloco
def desbloqueado():
    por_pin()
    try: n = len(decisoes()); pedir('aberto'); apertar('Aprovar', 2, 'Aberto'); ok('desbloqueado, aprova na hora e uma vez, mesmo com toque duplo', decidiu(n, 'once', 8), decisoes()[n:]); ok('o aviso sai', sumiu('aberto')); cortina(False)
    finally: tirar_pin()
fim()
