"""Só na cópia descartável: a mensagem do chat escrita sem conexão, com o app fechado em seguida."""
from comum import *
def liga(v): adb('shell', 'setprop', 'debug.mv.mensagem', '1' if v else '0')
def na_barra(t): return any(t.lower() in x.lower() for x in ver().splitlines() if '[campo]' in x)
def escreve(t): ir('TELA|chat/inicio'); tocar('Fale com a Rami'); ate(teclado, 5); escrever(t); tocar('Enviar')
def olha(quando, t): print(f'      MENSAGEM {quando}: na barra={na_barra(t)} na tela={t.lower() in ver().lower()} no servidor={any(t.lower() in str(h).lower() for h in hermes())}', flush=True); return na_barra(t)
@bloco
def servidor_fora():
    ok('abre', abrir(limpo=True)); cair(); t = 'Teste sem conexao'; escreve(t); time.sleep(3); olha('3 s depois', t); foto('fora-antes'); casa(); time.sleep(2); adb('shell', f'su 0 kill -9 $(pidof {PACOTE})'); levantar(); reabrir(); ir('TELA|chat/inicio'); time.sleep(3); foto('fora-depois'); ok('falhou na hora: o texto volta para a barra e resiste a fechar o app', olha('reaberto', t))
@bloco
def pendurada():
    liga(False); reabrir(); liga(True); t = 'Teste pendurado agora'; escreve(t); time.sleep(3); olha('3 s depois', t); foto('pend-antes'); adb('shell', f'su 0 kill -9 $(pidof {PACOTE})'); liga(False); reabrir(); time.sleep(3); foto('pend-inicio'); a = olha('reaberto', t); ir('TELA|chat/inicio'); time.sleep(3); foto('pend-depois'); ok('pendurada: o texto volta para a barra', olha('no inicio', t) or a)
    print('      conversas na tela:', ver()[:600].replace('\n', ' / '), flush=True)
fim()
