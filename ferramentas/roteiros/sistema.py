"""O que no app novo depende do Android ou de voltar no meio: a sessão vencer, instalar por cima, atualizar pelos Ajustes, enviar com o app fechado e o login com o app fora da memória.
Conversa, anexos, câmera, ditado, sair da conta e o login comum estão em novo_chat.py; sem rede em todas as áreas, em novo_inteiro.py; o arquivo assinado, em ferramentas/ensaio-atualizacao.sh."""
from comum import *
from comum import _emu
import hashlib, shutil
APK = _emu.APK
def criar(t):
    """Devolve a nota como o app a guardou: é ela que tem de chegar ao servidor."""
    antes = set(ate(anotadas, 10) or []); ir('TELA|notas/inicio'); tocar('Anotar'); ate(teclado, 6); escrever(t); tocar('Guardar'); n = nota_nova(antes, t); ate(lambda: not teclado(), 3) or fechar_teclado(); return n
def subiu(n, s=30): return ate(lambda: subiu_a(n), s)
def entrou(): return ate(lambda: tem('Menu') and not tem('Entrar com o Google'), 25)

@bloco
def sessao_vencida():
    ok('abre', abrir(limpo=True)); http('POST', '/auth/logout-all'); n = criar('Antes de entrar'); ok('nota feita com a sessão vencida', n); ok('pede login e diz que está guardado', espera('Sua sessão terminou', 25)); foto('01-vencida'); cookie(True)
    tocar('Entrar no servidor de teste'); ok('entra de novo', entrou()); ok('o que mudou sobe depois, uma vez', subiu(n))
@bloco
def por_cima():
    """A versão nova instalada sobre a que ele usa: a conta e o que falta enviar continuam."""
    cair(); n = criar('Antes de atualizar'); ok('a nota fica no aparelho', n); ok('tentou enviar', tentou()); matar(); r = adb('install', '-r', '-t', APK); ok('instala por cima', 'Success' in r, r); levantar(); reabrir(); ok('continua na conta', entrou()); ok('e envia o que faltava', subiu(n))
    s = guardado('sessao'); ok('a sessão fica cifrada no aparelho', re.search(r'name="t">[\w-]{16}\.[\w-]{40,}<', s) is not None, len(s))
@bloco
def atualizar():
    d = os.environ['MV_DADOS_TESTE'] + '/aplicativo'; os.makedirs(d, exist_ok=True); shutil.copy(APK, d + '/novo.apk'); b = open(APK, 'rb').read()
    json.dump({'codigo': 999, 'nome': '9.9.9', 'arquivo': 'novo.apk', 'tamanho': len(b), 'sha256': hashlib.sha256(b).hexdigest()}, open(d + '/versao.json', 'w')); adb('shell', 'appops', 'set', PACOTE, 'REQUEST_INSTALL_PACKAGES', 'allow')
    ir('TELA|chat/ajustes'); ok('oferece a versão nova', ate(lambda: tem('Versão 9.9.9') or emu('rolar', 'baixo') and False, 20)); [emu('rolar', 'baixo') for _ in range(2)]; quieta(500); foto('02-ajustes'); tocar('Atualizar'); ok('o instalador do Android pergunta se atualiza', ate(lambda: PACOTE not in foco() and re.search(r'(?i)update this app|atualizar este app', ver()), 40), foco()); foto('03-instalador')
    voltar(); os.remove(d + '/versao.json')
@bloco
def restaurar():
    d = docs()['docs']; d['notes'] = {**(d.get('notes') or {}), 'items': [{'id': 'rest1', 'title': 'Veio da cópia', 'body': 'texto', 'pinned': False, 'grp': None, 'updated': 1}]}; p = FOTOS + '/copia.json'; json.dump(d, open(p, 'w')); adb('push', p, '/sdcard/Download/copia-prova.json'); n = len(itens('notes'))
    ir('TELA|chat/ajustes'); ate(lambda: tem('Cópia de segurança') or emu('rolar', 'baixo') and False, 12); tocar('Cópia de segurança'); tocar('Restaurar'); ok('abre os arquivos', ate(lambda: 'documentsui' in foco(), 12), foco()); escolher('copia-prova.json'); foto('06-restaurar'); ok('pergunta antes de trocar os dados', espera('Restaurar', 5) and len(itens('notes')) == n)
    tocar('Restaurar'); ok('os dados da cópia chegam ao servidor', ate(lambda: [x['title'] for x in itens('notes')] == ['Veio da cópia'], 20), [x['title'] for x in itens('notes')][:4]); adb('shell', 'rm -f /sdcard/Download/copia-prova.json')
@bloco
def enviar_com_o_app_fechado():
    adb('shell', 'am', 'set-standby-bucket', PACOTE, 'active'); reabrir(); cair(); n = criar('Enviada com o app fechado'); ok('a nota fica no aparelho', n); tentou(); cair(); casa(); ok('ao sair, o Android tenta enviar', tentou()); time.sleep(1.5); ok('saiu da memória', sair_da_memoria()); levantar()
    ok('sobe sozinha, sem abrir o app', sobe_sozinha(n))
@bloco
def login_com_o_app_fora_da_memoria():
    """O navegador fica aberto e o Android tira o app da memória: a volta ainda completa o login."""
    emu('limpar'); adb('shell', 'pm', 'grant', PACOTE, 'android.permission.POST_NOTIFICATIONS'); adb('shell', 'am', 'set-debug-app', '--persistent', 'com.android.chrome'); adb('shell', "echo '_ --disable-fre --no-default-browser-check --no-first-run' > /data/local/tmp/chrome-command-line"); adb('shell', 'am', 'force-stop', 'com.android.chrome'); reabrir()
    cair(); tocar('Entrar com o Google', 15); ate(lambda: 'chrome' in foco().lower(), 15); ok('o navegador bateu na porta', tentou(15)); morto = sair_da_memoria(); quieta(500); foto('04-navegador'); levantar()
    if 'chrome' in foco().lower(): tocar('Reload', 4) or adb('shell', 'input', 'swipe', '540', '700', '540', '1700', '200')
    ok('entra', morto and entrou(), foco()); foto('05-dentro')
fim()
