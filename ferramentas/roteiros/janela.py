"""Só na cópia descartável: em que instante a morte do app deixa o envio fora da lista do Android."""
from comum import *
import random
def agendado(): return re.search(r'JOB (?:(\S+):|#)?u0a\d+/(\d+): .*' + PACOTE, adb('shell', 'dumpsys', 'jobscheduler', PACOTE))
def anota(t):
    antes = set(ate(anotadas, 10) or []); ir('TELA|notas/inicio'); tocar('Anotar'); ate(teclado, 6); escrever(t); tocar('Guardar'); n = nota_nova(antes, t); ate(lambda: not teclado(), 3) or fechar_teclado(); return n
@bloco
def janela():
    ok('abre', abrir(limpo=True)); cair(); n = anota('Mercado amanha cedo'); ok('a nota fica no aparelho', n); random.seed(time.time_ns()); fora = 0; soma = 0
    for i, d in enumerate([0, .05, .1, .15, .2, .25, .3, .4, .5, .6, .7, .8, .9, 1, 1.2, 1.4, 1.6, 1.8, 2, 3] * 2):
        reabrir(); time.sleep(1.2); teste('cair?ms=900000'); adb('logcat', '-c'); adb('shell', f'input keyevent 3; sleep {d}; su 0 kill -9 $(pidof {PACOTE})'); time.sleep(4); vivo = bool(adb('shell', f'pidof {PACOTE}').strip()); a = bool(agendado()); soma += 1; fora += not a
        l = [x[6:19] + x[x.find(':', 30) + 1:][:120] for x in adb('shell', 'logcat', '-d', '-v', 'time').splitlines() if re.search(r'WM-SystemJobSched|WM-WorkerWrapper|WM-MVD', x) and 'TikTok' not in x][-5:] if not a else []
        print(f'      JANELA {d:.2f} s: {"na lista" if a else "FORA DA LISTA"} vivo={vivo} pendente={n["id"] in anotadas()}', l, flush=True)
    print(f'      RESULTADO janela: fora da lista em {fora} de {soma}', flush=True)
    # o último: sem nada na lista, sobe quando o app abre?
    levantar(); reabrir(); ok('sobe ao abrir', ate(lambda: subiu_a(n), 25))
fim()
