"""Os pontos em que o app encosta no Android: login pelo navegador, atualização, compartilhar, arquivos, microfone, girar, sair da memória e enviar com o app fechado."""
from comum import *
import hashlib, shutil

@bloco
def login_pelo_navegador():
    abrir(limpo=True); emu('limpar'); adb('shell', 'pm', 'grant', PACOTE, 'android.permission.POST_NOTIFICATIONS'); adb('shell', 'am', 'set-debug-app', '--persistent', 'com.android.chrome')
    adb('shell', "echo '_ --disable-fre --no-default-browser-check --no-first-run' > /data/local/tmp/chrome-command-line"); adb('shell', 'am', 'force-stop', 'com.android.chrome'); reabrir()
    ok('pede login', espera('Entrar com o Google', 15)); foto('01-entrar'); tocar('Entrar com o Google'); ok('volta do navegador já dentro da conta', ate(lambda: PACOTE in foco() and tem('Tarefas') and not tem('Entrar com o Google'), 40)); foto('02-dentro')
@bloco
def atualizar():
    d = os.environ['MV_DADOS_TESTE'] + '/aplicativo'; os.makedirs(d, exist_ok=True); apk = os.environ.get('MV_APK') or RAIZ + '/android/app/build/outputs/apk/debug/app-debug.apk'; shutil.copy(apk, d + '/novo.apk'); b = open(apk, 'rb').read()
    json.dump({'codigo': 999, 'nome': '9.9.9', 'arquivo': 'novo.apk', 'tamanho': len(b), 'sha256': hashlib.sha256(b).hexdigest()}, open(d + '/versao.json', 'w')); adb('shell', 'appops', 'set', PACOTE, 'REQUEST_INSTALL_PACKAGES', 'allow')
    ir('AJUSTES|'); [emu('rolar', 'baixo') for _ in range(2)]; ok('oferece a versão nova', espera('Atualizar para 9.9.9')); tocar('Atualizar para 9.9.9'); ok('o instalador do Android pergunta se atualiza', ate(lambda: PACOTE not in foco() and re.search(r'(?i)update this app|atualizar este app', ver()), 40), foco()); foto('03-instalador')
    voltar(); os.remove(d + '/versao.json')
@bloco
def compartilhar():
    n = itens('notes')[0]; ir('NOTAS|'); espera('Notas'); emu('tocar', n['title'], '--segurar'); tocar('Compartilhar'); ok('abre a escolha do Android com a nota', ate(lambda: re.search('intentresolver|ResolverActivity|ChooserActivity', foco()), 12), foco()); foto('04-compartilhar'); voltar(); voltar()
@bloco
def copia_num_arquivo():
    adb('shell', 'rm -f /sdcard/Download/minha-vida-*'); ir('AJUSTES|'); emu('rolar', 'baixo'); tocar('Salvar uma cópia'); ok('abre o lugar para salvar', ate(lambda: 'documentsui' in foco(), 12), foco()); ate(lambda: re.search(r'(?i)\bsave\b', ver()), 6); quieta(); emu('tocar', 'SAVE') if tem('SAVE') else tocar('Save')
    a = ate(lambda: adb('shell', 'cat /sdcard/Download/minha-vida-*.json 2>/dev/null').strip(), 12); ok('o arquivo tem os dados', a and len(json.loads(a)['tasks']['items'] if isinstance(json.loads(a)['tasks'], dict) else json.loads(a)['tasks']) == len(itens('tasks'))); adb('shell', 'rm -f /sdcard/Download/minha-vida-*')
@bloco
def anexar():
    adb('shell', "echo 'linha do arquivo' > /sdcard/Download/prova-anexo.txt"); ir('RAMI|'); tocar('Anexar'); foto('05-mais'); tocar('Arquivo'); ok('abre os arquivos do Android', ate(lambda: 'documentsui' in foco(), 12), foco()); escolher('prova-anexo.txt'); ok('o anexo entra na barra', espera('prova-anexo', 10)); foto('06-anexo')
    tocar('Fale com a Rami'); escrever('veja o anexo'); tocar('Enviar mensagem'); ok('o Hermes recebe com o anexo', ate(lambda: any('veja o anexo' in str(r['input']).lower() and '[[arquivo:' in r['input'] for r in hermes()), 12), hermes()[-1:]); fechar_teclado(); adb('shell', 'rm /sdcard/Download/prova-anexo.txt')
@bloco
def microfone():
    adb('shell', 'pm', 'revoke', PACOTE, 'android.permission.RECORD_AUDIO'); reabrir(); ir('RAMI|'); tocar('Gravar áudio'); ok('pede a permissão', ate(lambda: 'permission' in foco().lower(), 10), foco()); foto('07-permissao'); tocar('While using the app'); ate(aberto, 5); quieta(500)
    tem('Gravar áudio') and tocar('Gravar áudio'); ok('grava', espera('Cancelar', 8)); foto('08-gravando'); tocar('Cancelar'); ok('cancelar volta ao campo', espera('Gravar áudio', 8))
def deitado(): return re.search(r'mCurrentRotation=(ROTATION_90|1)|mRotation=1\b|mDisplayRotation=ROTATION_90', adb('shell', 'dumpsys', 'window', 'displays'))
@bloco
def girar_e_sair_da_memoria():
    ir('HABITOS|'); adb('shell', 'settings', 'put', 'system', 'accelerometer_rotation', '0'); adb('shell', 'settings', 'put', 'system', 'user_rotation', '1'); ok('girou', ate(deitado, 5)); quieta(500); ok('deitado continua em Hábitos', espera('Hábitos', 4)); foto('09-deitado'); adb('shell', 'settings', 'put', 'system', 'user_rotation', '0'); ate(lambda: not deitado(), 5); quieta(500); ok('em pé de novo', espera('Hábitos', 4))
    casa(); ok('saiu da memória', sair_da_memoria()); reabrir(); ok('volta onde estava', espera('Hábitos', 10) and tem('Marcar') or tem('Desmarcar')); foto('10-de-volta')
@bloco
def enviar_com_o_app_fechado():
    adb('shell', 'am', 'set-standby-bucket', PACOTE, 'active'); ir('TAREFAS|'); cair(); tocar('Pagar boleto sexta'); escrever('Enviada com o app fechado'); fechar_teclado(); tocar('Adicionar tarefa'); espera('Enviada com o app fechado', 5); tentou(); cair(); casa(); ok('ao sair, o Android tenta enviar', tentou()); time.sleep(1.5); ok('saiu da memória', sair_da_memoria()); levantar()
    ok('sobe sozinha, sem abrir o app', ate(lambda: any(x['title'] == 'Enviada com o app fechado' for x in itens('tasks')), 160))
fim()
