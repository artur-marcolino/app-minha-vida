"""Ida e volta: sair do app e voltar no meio de uma resposta, a rede cair e voltar, a sessão vencer, sair da conta, instalar por cima, login com o app fora da memória e áudio."""
from comum import *

def linha():
    """A última linha da resposta comprida que está na tela."""
    return max([int(x) for x in re.findall(r'Linha (\d+) de 60', ver())] or [0])
def criar(t): ir('TAREFAS|'); tocar('Pagar boleto sexta'); escrever(t); fechar_teclado(); tocar('Adicionar tarefa'); return espera(t, 5)
def subiu(t, s=30): return ate(lambda: len([x for x in itens('tasks') if x['title'] == t]) == 1, s)
def entrou(): return ate(lambda: tem('Tarefas') and not tem('Entrar com o Google'), 20)

@bloco
def sair_e_voltar_no_meio_da_resposta():
    ok('abre', abrir(limpo=True)); tocar('Rami'); espera('RAMI.SYS'); mandar('bem lento, por favor'); fechar_teclado(); ok('a resposta começa', ate(linha, 20))
    for como, sair, volta in (('pela tela inicial', casa, reabrir), ('apagando a tela', lambda: adb('shell', 'input', 'keyevent', '223'), lambda: adb('shell', 'input keyevent 224; wm dismiss-keyguard')), ('por outro app', lambda: adb('shell', 'am', 'start', '-a', 'android.settings.SETTINGS'), reabrir)):
        sair(); time.sleep(3); volta(); time.sleep(2); a = ate(linha, 5); b = ate(lambda: (x := linha()) > a and x, 6); c = b and ate(lambda: (x := linha()) > b and x, 6); ok(f'{como}: na volta a resposta continua chegando', a and b and c, (a, b, c)) # duas vezes: uma só pode ser a leitura da volta
    foto('01-de-volta'); teste('apressar'); ok('chega ao fim, inteira', ate(lambda: linha() == 60, 60)); sossegado(); mandar('pode aprovar isso'); casa(); ate(lambda: any(r['status'] == 'waiting_for_approval' for r in hermes()), 10); time.sleep(1); reabrir(); ok('pedido feito enquanto estava fora aparece na volta', espera('quer rodar este comando', 12)); tocar('Negar'); ok('e responde', espera('não apaguei nada', 15))
@bloco
def rede_cai_e_volta():
    try:
        ir('RAMI|'); mandar('bem lento, por favor'); fechar_teclado(); ate(linha, 20); cair(); t = time.time(); ok('sem rede nenhuma', rede(wifi=False, dados=False)); a = linha(); time.sleep(3); ok('a resposta para de chegar', linha() - a <= 1, (a, linha()))
        ok('sem rede, a tarefa entra', criar('Criada no avião')); time.sleep(max(0, 25 - (time.time() - t))) # passa das tentativas de 5 e 15 s: a próxima sozinha só viria aos 50
    finally: levantar(); teste('apressar'); antes = any(x['title'] == 'Criada no avião' for x in itens('tasks')); volta = rede(); t = time.time()
    ok('não subiu antes da hora', not antes); ok('a rede volta', volta); ok('sobe sozinha logo que a rede volta', subiu('Criada no avião', 14), time.time() - t); ir('RAMI|'); linha() or tocar('lento'); ok('a resposta interrompida chega inteira', ate(lambda: linha() == 60, 80))
@bloco
def sessao_vencida():
    http('POST', '/auth/logout-all'); ok('mudança feita com a sessão vencida', criar('Antes de entrar') or tem('Entrar com o Google')); ok('pede login e diz que está guardado', espera('Sua sessão terminou', 20)); foto('02-vencida'); cookie(True)
    tocar('Entrar no servidor de teste'); ok('entra de novo', entrou()); ok('o que mudou sobe depois', subiu('Antes de entrar'))
@bloco
def por_cima():
    """A versão nova instalada sobre a que ele usa: a conta e o que falta enviar continuam."""
    cair(); criar('Antes de atualizar'); ok('tentou enviar', tentou()); matar(); adb('install', '-r', '-t', os.environ.get('MV_APK') or RAIZ + '/android/app/build/outputs/apk/debug/app-debug.apk'); levantar(); reabrir(); ok('continua na conta', entrou()); ok('e envia o que faltava', subiu('Antes de atualizar'))
    s = guardado('sessao'); ok('a sessão fica cifrada no aparelho', re.search(r'name="t">[\w-]{16}\.[\w-]{40,}<', s) is not None, len(s))
@bloco
def audio():
    adb('shell', 'pm', 'grant', PACOTE, 'android.permission.RECORD_AUDIO'); reabrir(); ir('RAMI|'); tocar('Anexar'); tocar('Gravar áudio'); ok('grava', espera('Cancelar', 8)); time.sleep(2); foto('03-gravando'); tocar('Concluir'); ok('o áudio entra na barra', espera('Mensagem de voz', 10)); foto('04-audio'); n = len(hermes()); tocar('Enviar mensagem'); ok('chega ao Hermes', ate(lambda: any('[[arquivo:' in r['input'] for r in hermes()[n:]), 15), hermes()[n:]); ok('e é transcrito', espera('café', 25)); foto('05-transcrito')
@bloco
def sair_da_conta():
    teste('avisos?v=1'); registrado(); ir('AJUSTES|'); tocar('Sair'); quieta(500); foto('06-sair'); emu('tocar', 'Sair'); ok('volta ao login', espera('Entrar com o Google', 15)); g = guardado(); ok('os dados saem do aparelho', 'avisos.endereco' not in g and 'eu' not in re.findall(r'name="([\w.]+)"', g), re.findall(r'name="([\w.]+)"', g)); ok('e a sessão também', 'name="t"' not in guardado('sessao')); matar(); reabrir(); ok('fechado e reaberto, continua fora', espera('Entrar com o Google', 12))
@bloco
def login_com_o_app_fora_da_memoria():
    """O navegador fica aberto e o Android tira o app da memória: a volta ainda completa o login."""
    adb('shell', 'am', 'set-debug-app', '--persistent', 'com.android.chrome'); adb('shell', "echo '_ --disable-fre --no-default-browser-check --no-first-run' > /data/local/tmp/chrome-command-line"); adb('shell', 'am', 'force-stop', 'com.android.chrome')
    cair(); tocar('Entrar com o Google'); ate(lambda: 'chrome' in foco().lower(), 15); ok('o navegador bateu na porta', tentou(15)); morto = sair_da_memoria(); quieta(500); foto('07-navegador'); levantar()
    if 'chrome' in foco().lower(): tocar('Reload', 4) or adb('shell', 'input', 'swipe', '540', '700', '540', '1700', '200')
    ok('entra', morto and entrou(), foco()); foto('08-dentro')
fim()
