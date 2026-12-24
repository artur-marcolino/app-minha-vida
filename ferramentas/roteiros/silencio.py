"""Silenciar as mensagens da Rami por uma hora: a tela de Ajustes, a mensagem calada com o app aberto e fora da memória, o pedido de aprovação que continua chegando e o fim do silêncio. Precisa de internet.
O fim da hora não é esperado: com o app fora da memória, o roteiro adianta no arquivo do aparelho a hora em que acaba, e daí em diante o relógio corre de verdade."""
from comum import *
import sqlite3

LIGAR, VOLTAR, TEXTO = 'Silenciar por 1 hora', 'Voltar a avisar', 'Mensagens silenciadas até '
PREFS = f'/data/data/{PACOTE}/shared_prefs/prefs.xml'
def marca(k): return int((re.search(rf'name="silencio\.{k}" value="(\d+)"', guardado()) or [0, 0])[1])
def relogio(ms): return adb('shell', f'date -d @{ms // 1000} +%H:%M').strip()
def agora(): return int(adb('shell', 'date', '+%s').strip()) * 1000
def ajustes(): ir('AJUSTES|'); [emu('rolar', 'baixo') for _ in range(2) if not (tem(LIGAR) or tem(VOLTAR))]
def silenciar(): ajustes(); tocar(LIGAR); return ok('silencia pela tela', espera(TEXTO, 6) and marca('ate') > agora(), guardado()[:300])
def vivo(): return adb('shell', 'pidof', PACOTE).strip()
def tirar_da_memoria(): casa(); time.sleep(1); adb('shell', 'am', 'kill', PACOTE); return ate(lambda: not vivo(), 10)
def mensagem(nome): return ([m for m in http('GET', '/api/hermes/avisos?desde=1')['mensagens'] if f'“{nome}”' in m['texto']] or [None])[0]
def saiu(nome):
    """A mensagem existe no servidor e o Google aceitou o aviso dela: sem isto, "não avisou" não provaria nada. Devolve a conversa."""
    def f():
        m = mensagem(nome)
        with sqlite3.connect(f"file:{os.environ['MV_DADOS_TESTE']}/banco.sqlite?mode=ro", uri=True) as b: return m and b.execute("SELECT 1 FROM push_deliveries WHERE run_id = ? AND status = 'sent'", (m['id'],)).fetchone() and m['conversa']
    return ate(f, 70)
def pedir_a_rami(nome, tipo='de contas'): sossegado(); reabrir(); ir('RAMI|'); mandar(f'trabalho {tipo} chamado {nome.lower()}')
def calada(nome, onde):
    c = saiu(nome); ok(f'{onde}: a mensagem saiu para o aparelho', c); time.sleep(12); ok(f'{onde}: e não vira notificação', not aviso(nome), avisos()); return c
def na_conversa(c, nome): ir(f'RAMI|conversa:{c}'); fechar_teclado(); ok(f'{nome}: está na conversa', espera(f'Terminou o “{nome}', 12))
def acabar_em(segundos):
    """Com o app fora da memória: a hora em que o silêncio acaba passa a ser daqui a pouco."""
    ok('fora da memória para adiantar o fim', tirar_da_memoria()); fim_ = agora() + segundos * 1000
    adb('shell', f"su 0 sh -c 'sed \"s/\\(silencio.ate. value=.\\)[0-9]*/\\1{fim_}/\" {PREFS} > /data/local/tmp/p.xml && cat /data/local/tmp/p.xml > {PREFS}; rm /data/local/tmp/p.xml'"); ok('o fim foi adiantado', marca('ate') == fim_, guardado()[:300]); return fim_

@bloco
def preparar():
    rede(); ok('abre', abrir(limpo=True)); teste('avisos?v=1'); ok('aparelho registrado para receber avisos', registrado())
@bloco
def tela_de_ajustes():
    ajustes(); ok('sem silêncio, só oferece silenciar', tem(LIGAR) and not tem(VOLTAR) and not tem(TEXTO)); foto('01-normal'); a = agora(); tocar(LIGAR); espera(TEXTO, 6); fim_ = marca('ate')
    ok('vale uma hora', fim_ - marca('de') == 3600_000 and abs(fim_ - a - 3600_000) < 15_000, (a, fim_)); ok('mostra até que horas', tem(TEXTO + relogio(fim_)) and tem(VOLTAR) and not tem(LIGAR), relogio(fim_)); foto('02-silenciado')
    matar(); reabrir(); ajustes(); ok('fechar e abrir o app mantém', tem(TEXTO + relogio(fim_)) and marca('ate') == fim_); foto('03-reaberto')
    tocar(VOLTAR); ok('"Voltar a avisar" tira', espera(LIGAR, 6) and not tem(TEXTO) and marca('ate') <= agora()); matar(); reabrir(); ajustes(); ok('e continua tirado depois de reabrir', tem(LIGAR) and not tem(TEXTO))
@bloco
def app_aberto_noutra_area():
    silenciar(); limpar(); pedir_a_rami('Calada'); ir('HABITOS|'); ok('está em Hábitos', espera('Hábitos') and not tem('Fale com a Rami')); c = calada('Calada', 'app aberto noutra área'); foto('04-aberto'); na_conversa(c, 'Calada')
@bloco
def app_fora_da_memoria():
    pedir_a_rami('Sumida'); ok('saiu da memória', tirar_da_memoria()); c = saiu('Sumida'); ok('o aviso acordou o app', ate(vivo, 30)); calada('Sumida', 'fora da memória'); cortina(); foto('05-barra'); cortina(False); na_conversa(c, 'Sumida')
@bloco
def pedido_continua_chegando():
    n = len(decisoes()); pedir('um'); foto('06-pedido'); ok('com Aprovar e Recusar', isinstance(botao('Aprovar', 'Um'), tuple) and isinstance(botao('Recusar', 'Um'), tuple)); apertar('Aprovar', de='Um'); ok('aprova pelo aviso', ate(lambda: decisoes()[n:] == ['once'], 15), decisoes()); cortina(False); sumiu('um')
    pedir_a_rami('Dois', 'aprovar'); ok('saiu da memória', tirar_da_memoria()); ok('fora da memória: o pedido chega', ate(lambda: aviso('OK: Dois'), 45), avisos()); cortina(); apertar('Recusar', de='Dois'); ok('e recusa pelo aviso', ate(lambda: decisoes()[n:] == ['once', 'deny'], 15), decisoes()); cortina(False)
    calada('Um', 'o fim do agente aprovado')
@bloco
def acaba_sozinho():
    limpar(); sossegado(); fim_ = acabar_em(50); reabrir(); ajustes(); ok('a tela mostra a hora em que acaba', tem(TEXTO + relogio(fim_))); ok('acaba sozinho, sem tocar em nada', ate(lambda: tem(LIGAR) and not tem(TEXTO), 60) and agora() >= fim_)
    casa(); time.sleep(20); ok('o que chegou durante não é notificado depois', not avisos(), avisos()); pedir_a_rami('Seguinte'); casa(); ok('a mensagem seguinte notifica', ate(lambda: aviso('Terminou o “Seguinte'), 70), avisos()); ok('e só ela', len(avisos()) == 1, avisos()); cortina(); foto('07-seguinte'); cortina(False)
@bloco
def sem_rede_ate_depois_do_fim():
    """Terminou no silêncio com o aparelho sem internet: o Google só entrega depois, e mesmo assim não avisa."""
    try:
        limpar(); silenciar(); pedir_a_rami('Atrasada'); ok('sem rede', rede(wifi=False, dados=False)); fim_ = acabar_em(75); ok('a mensagem saiu do servidor no silêncio', saiu('Atrasada') and mensagem('Atrasada')['em'] < fim_ - 3000, (mensagem('Atrasada'), fim_)); ok('e não chegou aqui', not vivo())
        time.sleep(max(0, (fim_ - agora()) / 1000 + 5))
    finally: rede()
    ok('com a rede de volta, o aviso chega e acorda o app', ate(vivo, 150)); time.sleep(12); ok('mas não vira notificação', not aviso('Atrasada'), avisos())
@bloco
def voltar_a_avisar():
    silenciar(); tocar(VOLTAR); espera(LIGAR, 6); pedir_a_rami('Depois'); casa(); ok('depois de "Voltar a avisar", a mensagem notifica', ate(lambda: aviso('Terminou o “Depois'), 70), avisos()); limpar()
fim()
