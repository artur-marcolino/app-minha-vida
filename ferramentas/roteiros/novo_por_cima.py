"""O app de teste novo por cima do de teste já instalado, com conta e dados dentro: o banco do aparelho é o de antes e ganha o que é novo.
  MV_APK=<prova nova> ferramentas/bancada.sh usar python3 ferramentas/roteiros/novo_por_cima.py <prova antiga>"""
from novo_comum import *
from financas_cena import semeia, itens
def ate(f, s=15):
    fim_ = time.time() + s
    while True:
        v = f()
        if v or time.time() > fim_: return v
        time.sleep(.25)
def ve(p, s=10): return ate(lambda: next((x for x in textos() if x and re.search(p, x, re.I)), None), s)
v = lambda: re.search(r'versionCode=(\d+)', adb('shell', 'dumpsys', 'package', PAC))[1]
teste('zerar'); semeia(); adb('uninstall', PAC, ok=False); novo = emu.APK if hasattr(emu, 'APK') else os.environ['MV_APK']; print(adb('install', sys.argv[1]).strip()); adb('reverse', 'tcp:8790', 'tcp:8790'); a = v(); adb('logcat', '-c'); emu.iniciar()
ok(espera('Entrar no servidor de teste', 20), 'o de teste antigo abre'); toca('Entrar no servidor de teste'); ok(espera('Fale com a Rami', 20), 'e entra na conta'); time.sleep(4)
toca('Fale com a Rami'); ate(lambda: 'mInputShown=true' in adb('shell', 'dumpsys', 'input_method'), 8); time.sleep(1); escreve('rascunho de antes'); time.sleep(1); foto('pc-antes'); adb('shell', 'input', 'keyevent', '3'); time.sleep(1); teste('cair?ms=900000')
print(adb('install', '-r', os.environ['MV_APK']).strip()); ok(int(v()) > int(a), f'o novo entra por cima ({a} para {v()})'); adb('shell', 'am', 'force-stop', PAC); emu.iniciar()
ok(ve('rascunho de antes', 20) and not achar('Entrar no servidor de teste'), 'abre sem rede, na mesma conta, com o rascunho'); foto('pc-depois')
teste('cair?ms=0'); ir_para('financas/inicio'); ok(ve('Teto do custo de vida|Custo de vida', 25), 'Finanças abre com os dados'); ok(ate(lambda: not achar('Falta de onde ler') and not achar('Sem conexão'), 40), 'e o «Sem conexão» sai sozinho quando o servidor volta'); foto('pc-fin'); toca('Menu'); time.sleep(.7); ok(ve('Lista do mercado|Plano de estudos|Antes das 16h', 20), 'as conversas estão no menu'); foto('pc-menu'); voltar() # sem rede a lista não aparece: ela nunca foi guardada no aparelho, nem na 1.7.0
ir_para('agenda/inicio'); ok(ve('Abrir o mês') and ate(lambda: not achar('Sem conexão'), 15), 'a Agenda abre, também sem o aviso'); foto('pc-agenda'); ir_para('notas/inicio'); ok(ve('Lista do mercado|Ideias para as férias'), 'as Notas também'); foto('pc-notas'); fim()
