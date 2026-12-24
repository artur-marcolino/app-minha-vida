"""Silenciar por 1 hora, em Ajustes: mostra até que horas, continua depois de fechar o app, "Voltar a avisar" tira, acaba sozinho e passa da meia-noite."""
from comum import *

SIM, NAO = 'Silenciar por 1 hora', 'Voltar a avisar'
def relogio(): return int(adb('shell', 'date', '+%s'))
def hora(t): return adb('shell', 'date', '-d', f'@{t}', '+%H:%M').strip()
def acertar(t=None):
    """O relógio do aparelho. Sem t, volta para a hora certa."""
    adb('shell', f'settings put global auto_time {0 if t else 1}; su 0 date @{int(t or time.time())}'); time.sleep(1)
def meia_noite():
    """O começo do dia seguinte, no fuso do aparelho."""
    h, m, s = map(int, adb('shell', 'date', '+%H:%M:%S').split(':')); return relogio() + 86400 - (h * 3600 + m * 60 + s)
def texto(): return (re.search(r'Em silêncio até [^{\n]*', ver()) or [''])[0].strip()
def guardado_ate(): return int((re.search(r'name="silencio\.ate" value="(\d+)"', guardado()) or [0, 0])[1])
def ajustes():
    ir('AJUSTES|'); [emu('rolar', 'baixo') for _ in range(2) if not (tem(SIM) or tem(NAO))]

@bloco
def silenciar():
    ok('abre', abrir(limpo=True)); ajustes(); ok('oferece silenciar, e nada diz que está em silêncio', tem(SIM) and not tem(NAO) and not texto()); foto('01-antes')
    a = relogio(); tocar(SIM); ok('mostra até que horas', ate(texto, 5)); b = relogio(); ok('é daqui a uma hora', texto() in {'Em silêncio até ' + hora(x + 3600) + (' de amanhã' if x + 3600 >= meia_noite() else '') for x in (a, b)}, texto()); ok('e troca o botão', tem(NAO) and not tem(SIM)); foto('02-silencio')
@bloco
def fechar_e_abrir():
    # fora da memória: o Android só tira o app quando ele já está parado, por isso insiste
    t, f = texto(), guardado_ate(); ok('o fim está guardado no aparelho', 3500 < f / 1000 - relogio() <= 3600, f)
    casa(); ok('saiu da memória', ate(lambda: adb('shell', 'am', 'kill', PACOTE) + adb('shell', 'pidof', PACOTE).strip() == '', 30)); reabrir(); ajustes(); ok('fora da memória e de volta: a mesma hora', t and ate(lambda: texto() == t, 8), (t, texto()))
    matar(); reabrir(); ajustes(); ok('fechado à força e aberto: a mesma hora', t and ate(lambda: texto() == t, 8), (t, texto())); ok('e o fim não mudou', guardado_ate() == f); foto('03-reaberto')
@bloco
def voltar_a_avisar():
    tocar(NAO); ok('tira na hora', ate(lambda: tem(SIM) and not texto(), 5), texto()); matar(); reabrir(); ajustes(); ok('e continua assim depois de reabrir', ate(lambda: tem(SIM), 8) and not texto()); foto('04-voltou')
@bloco
def acaba_sozinho():
    """Começa com o relógio do aparelho 58 min atrasado e o acerta em seguida: o fim chega em 2 min, com a hora de verdade."""
    try:
        acertar(time.time() - 58 * 60); ajustes(); tocar(SIM); ok('silenciado', ate(texto, 5)); f = guardado_ate() / 1000; acertar()
        ok('perto do fim, ainda vale', texto() and relogio() < f, texto()); ok('acaba sozinho, com a tela aberta', ate(lambda: tem(SIM) and not texto(), 150)); ok('na hora certa', f <= relogio() < f + 8, (f, relogio()))
    finally: acertar()
@bloco
def passa_da_meia_noite():
    try:
        m = meia_noite(); acertar(m - 20 * 60); reabrir(); ajustes(); tocar(SIM); ok('antes da meia-noite diz que é amanhã', ate(lambda: re.fullmatch(r'Em silêncio até 00:4\d de amanhã', texto()), 5), texto()); foto('05-amanha')
        acertar(m + 60); ok('depois dela, só a hora', ate(lambda: re.fullmatch(r'Em silêncio até 00:4\d', texto()), 8), texto())
    finally: acertar()
    ok('relógio de volta para antes do começo: não fica silenciado', ate(lambda: tem(SIM) and not texto(), 8), texto())
fim()
