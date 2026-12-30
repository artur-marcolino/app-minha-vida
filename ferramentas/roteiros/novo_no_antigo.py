"""O app de teste antes e depois da publicação do servidor: primeiro com o servidor que está no ar hoje, que não conhece lembrete, VR, proposta nem Controle; depois o novo sobe sobre os mesmos dados, com o app em uso.
Nada do que ele fizer antes pode se perder nem prender o resto.
  ANTIGO=<pasta do código que está no ar> MV_SERVIDOR=8785 MV_APK=<prova> ferramentas/bancada.sh usar python3 ferramentas/roteiros/novo_no_antigo.py"""
import atexit, shutil, tempfile
from novo_comum import *
from financas_cena import itens
P = os.environ['MV_SERVIDOR']; DADOS = tempfile.mkdtemp(prefix='mv-antigo-'); sv = None
def ate(f, s=15):
    fim_ = time.time() + s
    while True:
        try: v = f()
        except Exception: v = None
        if v or time.time() > fim_: return v
        time.sleep(.25)
def servidor(pasta):
    global sv
    if sv: sv.terminate(); sv.wait()
    sv = subprocess.Popen(['node', '--no-warnings', 'ferramentas/servidor-teste.mjs', P, DADOS], cwd=pasta, env={**os.environ, **({} if pasta == os.environ['ANTIGO'] else {'MV_SEM_SEMEAR': '1'})}, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL); ok(ate(lambda: urllib.request.urlopen(B + '/saude').status == 200, 20), 'servidor no ar: ' + ('o de hoje' if pasta == os.environ['ANTIGO'] else 'o novo'))
atexit.register(lambda: (sv and sv.kill(), shutil.rmtree(DADOS, ignore_errors=True)))
def ve(p, s=10): return ate(lambda: next((x for x in textos() if x and re.search(p, x, re.I)), None), s)
def caixa(t, botao):
    e = [x for x in tela() if x['campo']][-1]; toca_em((e['b'][0] + e['b'][2]) / 2, (e['b'][1] + e['b'][3]) / 2); ate(lambda: 'mInputShown=true' in adb('shell', 'dumpsys', 'input_method'), 6); time.sleep(.6); escreve(t); time.sleep(.6); toca(botao); time.sleep(1)
servidor(os.environ['ANTIGO']); abrir_app(limpo=True); espera('Fale com a Rami', 15)
caixa('oi do teste', 'Enviar'); ok(ve('Recebi', 25), 'a conversa funciona com o servidor de hoje'); foto('a-conversa')
ir_para('notas/inicio'); ve('Ideias'); caixa('nota no servidor de hoje', 'Guardar'); ok(ate(lambda: len([x for x in itens('notes') if 'nota no servidor' in (x.get('title', '') + x.get('body', '')).lower()]) == 1, 30), 'a nota sobe')
ir_para('agenda/inicio'); ve('Abrir o mês'); caixa('comprar pilha', 'Marcar'); ok(ve('Comprar pilha'), 'o lembrete aparece na tela'); foto('a-lembrete'); time.sleep(6)
ir_para('financas/inicio', aba='vr'); time.sleep(1.5); foto('a-vr'); print('VR diz:', [x for x in textos() if x][3:12]); ir_para('financas/inicio', aba='custo'); time.sleep(1.5); foto('a-custo'); print('Custo diz:', [x for x in textos() if x][3:12])
ir_para('controle/geral'); time.sleep(2.5); foto('a-controle'); print('Controle diz:', [x for x in textos() if x][:8]); ok(not ve('undefined|null|Exception', 1), 'o Controle não mostra lixo')
ir_para('notas/inicio'); caixa('segunda nota', 'Guardar'); ok(ate(lambda: len([x for x in itens('notes') if 'segunda nota' in (x.get('title', '') + x.get('body', '')).lower()]) == 1, 40), 'o que o servidor de hoje não conhece não prende o resto: outra nota sobe'); foto('a-notas')
ir_para('chat/ajustes'); time.sleep(1); foto('a-ajustes'); print('Ajustes diz:', [x for x in textos() if x][:14])
adb('shell', 'am', 'force-stop', PAC); emu.iniciar(); time.sleep(2); ir_para('agenda/inicio'); ok(ve('Comprar pilha'), 'fechar e abrir: o lembrete continua no aparelho')
servidor(os.path.abspath(RAIZ)); ok(ate(lambda: len([x for x in itens('lembretes') if 'pilha' in x['title'].lower()]) == 1, 100), 'publicado o servidor novo, com o app aberto, o lembrete sobe sozinho, uma vez'); ok(ate(lambda: not achar('Sem conexão'), 30), 'e nada fica dizendo que não há conexão'); foto('b-agenda')
ir_para('notas/inicio'); ok(ve('segunda nota') and ve('nota no servidor'), 'as notas continuam'); ir_para('controle/geral'); time.sleep(2); foto('b-controle'); ir_para('financas/inicio', aba='vr'); time.sleep(1.5); foto('b-vr'); print('VR diz:', [x for x in textos() if x][3:12])
fim()
