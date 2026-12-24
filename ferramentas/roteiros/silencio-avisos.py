"""Em silêncio, com push de verdade pelo Google: a mensagem da Rami não vira notificação (app aberto noutra área e fora da memória) e está na conversa; o pedido de aprovação chega com os botões.
Terminado o silêncio, a que chegou durante ele não aparece, nem se o Google só a entregar depois, e a seguinte avisa. Precisa de internet."""
from comum import *
import sqlite3

SIM, NAO = 'Silenciar por 1 hora', 'Voltar a avisar'
def acertar(t=None): adb('shell', f'settings put global auto_time {0 if t else 1}; su 0 date @{int(t or time.time())}'); time.sleep(.5)
def ajustes():
    ir('AJUSTES|'); [emu('rolar', 'baixo') for _ in range(2) if not (tem(SIM) or tem(NAO))]
def silenciar(segundos):
    """Silencia pela tela com o relógio do aparelho atrasado e o acerta em seguida: o fim chega em tantos segundos. Devolve a hora do fim."""
    reabrir(); acertar(time.time() - 3600 + segundos)
    try:
        ajustes()
        if tem(NAO): tocar(NAO); espera(SIM, 5) # atrasar o relógio volta para dentro do silêncio anterior
        tocar(SIM); ok('silenciado pela tela', espera('Em silêncio até', 5))
    finally: acertar()
    f = int((re.search(r'name="silencio\.ate" value="(\d+)"', guardado()) or [0, 0])[1]) / 1000; ok('e falta o que devia', abs(f - time.time() - segundos) < 30, f - time.time()); return f
def pronta(t, s=60):
    """A mensagem que conta o fim do agente t, como o servidor a tem."""
    return ate(lambda: [m for m in http('GET', '/api/hermes/avisos?desde=1')['mensagens'] if f'“{t}' in m['texto']][-1], s)
def entrega(m):
    """(estado, tentativas, quando) da entrega ao aparelho, no banco do servidor de teste."""
    b = sqlite3.connect(f"file:{os.environ['MV_DADOS_TESTE']}/banco.sqlite?mode=ro", uri=True)
    try: return b.execute('SELECT status, attempts, updated FROM push_deliveries WHERE run_id = ? ORDER BY updated DESC', (m['id'],)).fetchone() or ('nada', 0, 0)
    finally: b.close()
def entregue(m, s=40): return ate(lambda: entrega(m)[0] == 'sent', s)
def rodando(): return adb('shell', 'pidof', PACOTE).strip()
def tirar_da_memoria(): casa(); return ate(lambda: adb('shell', 'am', 'kill', PACOTE) + rodando() == '', 12) # o Android só o tira quando já está parado
def trabalho(t, resto='de gastos'): sossegado(); reabrir(); ir('RAMI|'); mandar(f'trabalho {resto} chamado {t.lower()}')
FIM_ = [0]; caladas = []

@bloco
def preparar():
    acertar(); ok('abre', abrir(limpo=True)); teste('avisos?v=1'); ok('aparelho registrado para receber avisos', registrado()); limpar(); FIM_[0] = silenciar(290)
@bloco
def aberto_noutra_area():
    trabalho('Quieto'); ir('HABITOS|'); ok('está em Hábitos', espera('Hábitos') and not tem('Fale com a Rami')); m = pronta('Quieto'); ok('a mensagem saiu do servidor para o aparelho', m and entregue(m)); time.sleep(8); ok('app aberto noutra área: não vira notificação', not avisos(), avisos()); caladas.append('Quieto')
    ir('RAMI|conversa:' + m['conversa']); ok('e está na conversa', espera('Terminou o “Quieto', 10)); foto('01-na-conversa')
@bloco
def fora_da_memoria():
    trabalho('Calado'); ok('saiu da memória', tirar_da_memoria()); ok('antes de a mensagem ficar pronta', not [x for x in http('GET', '/api/hermes/avisos?desde=1')['mensagens'] if '“Calado' in x['texto']]); m = pronta('Calado'); ok('a mensagem saiu do servidor para o aparelho', m and entregue(m)); ok('e o aparelho a recebeu: o Android acordou o app', ate(rodando, 20)); time.sleep(8); ok('fora da memória: não vira notificação', not avisos(), avisos()); caladas.append('Calado')
    reabrir(); ir('RAMI|conversa:' + m['conversa']); ok('e está na conversa', espera('Terminou o “Calado', 10))
@bloco
def pedido_de_aprovacao():
    n = len(decisoes()); trabalho('Urgente', 'aprovar'); ok('saiu da memória', tirar_da_memoria()); ok('o pedido chega em silêncio, com o app fora da memória', ate(lambda: aviso('OK: Urgente'), 45), avisos()); cortina(); foto('02-pedido')
    ok('com os dois botões', isinstance(botao('Aprovar', 'Urgente'), tuple) and isinstance(botao('Recusar', 'Urgente'), tuple)); apertar('Aprovar', de='Urgente'); ok('e o botão aprova', ate(lambda: decisoes()[n:] == ['once'], 15), decisoes()); cortina(False)
    m = pronta('Urgente'); ok('a mensagem do fim dele também sai do servidor', m and entregue(m)); time.sleep(6); ok('e não vira notificação', not aviso('Terminou o'), avisos()); caladas.append('Urgente'); ok('tudo isto em silêncio', time.time() < FIM_[0], FIM_[0] - time.time())
@bloco
def acabou():
    ajustes(); ok('ainda diz até que horas', tem('Em silêncio até') or time.time() >= FIM_[0]); ok('acaba sozinho', ate(lambda: tem(SIM) and not tem('Em silêncio'), max(5, FIM_[0] - time.time() + 10))); casa(); time.sleep(20); ok('as que chegaram durante não aparecem depois', not avisos(), avisos())
    trabalho('Seguinte'); casa(); ok('a seguinte vira notificação', ate(lambda: aviso('Terminou o “Seguinte'), 60), avisos()); ok('só ela', not [t for t in caladas if aviso(f'“{t}')] and len(caladas) == 3, avisos()); cortina(); foto('03-seguinte'); cortina(False)
@bloco
def entregue_so_depois():
    """O Google recusa na hora e o servidor tenta de novo um minuto depois: a mensagem é do silêncio, a entrega já não é."""
    limpar(); sossegado(); f = silenciar(75); teste('avisos?v=0'); ir('RAMI|'); mandar('trabalho de contas chamado atrasado'); casa(); m = pronta('Atrasado'); ok('ficou pronta em silêncio', m and m['em'] / 1000 < f, m and m['em'] / 1000 - f); ok('e não foi entregue', ate(lambda: entrega(m)[0] == 'retry', 15), entrega(m)); teste('avisos?v=1')
    ok('é entregue depois do fim', ate(lambda: entrega(m)[0] == 'sent', 100) and entrega(m)[2] / 1000 > f, entrega(m)); time.sleep(10); ok('e não vira notificação', not avisos(), avisos())
@bloco
def voltar_a_avisar():
    reabrir(); ajustes(); tocar(SIM); espera('Em silêncio até', 5); trabalho('Baixinho'); ir('HABITOS|'); m = pronta('Baixinho'); ok('em silêncio, sai do servidor', m and entregue(m)); time.sleep(8); ok('e não avisa', not avisos(), avisos())
    ajustes(); tocar(NAO); ok('tirado pela tela', espera(SIM, 5)); trabalho('Normal'); casa(); ok('a seguinte avisa', ate(lambda: aviso('Terminou o “Normal'), 60), avisos()); ok('só ela', not aviso('“Baixinho'), avisos()); limpar()
fim()
