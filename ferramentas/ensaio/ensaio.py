"""Rode por ferramentas/ensaio-atualizacao.sh. O APK assinado, o mesmo que vai ao dono, contra o servidor de demonstração com o nome público: instala a versão antiga, entra, atualiza pelo botão de Ajustes e prova o Aprovar bloqueado."""
import shutil
from comum import *
import comum
from comum import _emu
AQUI = os.path.dirname(os.path.abspath(__file__)); ANTIGO = os.environ['ANTIGO']; NOVO = os.environ['NOVO']; COD_NOVO = os.environ['COD_NOVO']; NOME_NOVO = os.environ['NOME_NOVO']; HOST = 'minha-vida.minha-vida-app.workers.dev'
ANDROID = int(adb('shell', 'getprop', 'ro.build.version.release').split('.')[0]); PEDE = ANDROID >= 12
print(f'      Android {ANDROID}, de {ANTIGO} para {NOVO}', flush=True)
def esperar_adb(): subprocess.run([ADB, '-s', 'emulator-5580', 'wait-for-device'], timeout=60); time.sleep(1)
def descer(t, s=20): return ate(lambda: tem(t) or (emu('rolar', 'baixo') and False), s)
def parar(se):
    if not se: ok('dá para seguir', False); fim()
def mandar(t):
    c = [x for x in http('GET', '/api/hermes/conversas')['conversas'] if not x.get('pai')]
    http('POST', f"/api/hermes/conversas/{c[0]['id']}/enviar", {'texto': t, 'modoDaConversa': True})
comum.mandar = mandar
def versao(): return re.search(r'versionCode=(\d+)', adb('shell', 'dumpsys', 'package', PACOTE))[1]
def instalado(): return adb('shell', f'sha256sum $(pm path {PACOTE} | cut -d: -f2)').split(' ')[0]
sha = lambda p: hashlib.sha256(open(p, 'rb').read()).hexdigest()
import hashlib
def chave(): return re.search(r'signatures[^\n]*', adb('shell', 'dumpsys', 'package', PACOTE))[0]

@bloco
def ligar_porta():
    adb('root'); esperar_adb(); tirar_pin() # um ensaio morto no meio do "bloqueado" deixa o PIN posto, e este ficaria olhando para a tela de bloqueio
    adb('uninstall', PACOTE); adb('uninstall', 'app.minhavida.teste')
    c = [f for f in os.listdir(AQUI + '/tls') if f.endswith('.0')][0]; adb('push', f'{AQUI}/tls/{c}', '/data/local/tmp/' + c)
    adb('shell', f"""grep -q {HOST} /system/etc/hosts || {{ rm -rf /data/local/tmp/cac; mkdir /data/local/tmp/cac; cp /system/etc/security/cacerts/* /data/local/tmp/cac/; cp /data/local/tmp/{c} /data/local/tmp/cac/
mount -t tmpfs tmpfs /system/etc/security/cacerts; cp /data/local/tmp/cac/* /system/etc/security/cacerts/; chown root:root /system/etc/security/cacerts/*; chmod 644 /system/etc/security/cacerts/*; chcon u:object_r:system_file:s0 /system/etc/security/cacerts /system/etc/security/cacerts/*
printf '127.0.0.1 localhost\\n127.0.0.1 {HOST}\\n' > /data/local/tmp/hosts; chmod 644 /data/local/tmp/hosts; chcon u:object_r:system_file:s0 /data/local/tmp/hosts; mount -o bind /data/local/tmp/hosts /system/etc/hosts; }}""")
    adb('reverse', 'tcp:443', 'tcp:8443'); adb('reverse', 'tcp:8790', 'tcp:8790')
    ok('o nome público aponta para a demonstração', '127.0.0.1' in adb('shell', 'ping -c1 -W1 ' + HOST), adb('shell', 'ping -c1 -W1 ' + HOST))
@bloco
def instalar_antiga():
    r = adb('install', ANTIGO); ok('instala a versão antiga', 'Success' in r, r); print('      código', versao(), chave())
    adb('shell', 'pm', 'grant', PACOTE, 'android.permission.POST_NOTIFICATIONS'); adb('shell', 'am', 'set-debug-app', '--persistent', 'com.android.chrome')
    adb('shell', "echo '_ --disable-fre --no-default-browser-check --no-first-run --ignore-certificate-errors' > /data/local/tmp/chrome-command-line"); adb('shell', 'am', 'force-stop', 'com.android.chrome'); adb('logcat', '-c'); reabrir()
    ok('pede login', espera('Entrar com o Google', 20)); tocar('Entrar com o Google'); ok('entra pelo navegador', ate(lambda: PACOTE in foco() and tem('Tarefas') and not tem('Entrar com o Google'), 60), foco()); foto('01-dentro'); parar(tem('Tarefas') and not tem('Entrar com o Google'))
    teste('avisos?v=1'); ok('registrado para avisos', registrado(90))
@bloco
def pendente():
    """Uma tarefa que ainda não subiu quando a atualização acontece."""
    ir('TAREFAS|'); espera('Pagar boleto sexta'); cair(); tocar('Pagar boleto sexta'); adb('shell', "input text 'Qzx%s7431'"); quieta(); fechar_teclado(); tocar('Adicionar tarefa'); ok('a tarefa entra sem rede', espera('7431', 6)); ok('tentou enviar', tentou()); foto('02-pendente'); matar(); levantar(); ok('e não subiu', not [x for x in itens('tasks') if '7431' in x['title']])
@bloco
def atualizar_pelo_botao():
    antes = guardado('sessao'); n0 = versao(); d = os.environ['MV_DADOS_TESTE'] + '/aplicativo'; os.makedirs(d, exist_ok=True); shutil.copy(NOVO, d + f'/minha-vida-{COD_NOVO}.apk')
    json.dump({'codigo': int(COD_NOVO), 'nome': NOME_NOVO, 'arquivo': f'minha-vida-{COD_NOVO}.apk', 'tamanho': os.path.getsize(NOVO), 'sha256': sha(NOVO)}, open(d + '/versao.json', 'w'))
    ir('AJUSTES|'); parar(ok('oferece a versão nova', descer('Atualizar para ' + NOME_NOVO))); foto('03-ajustes'); tocar('Atualizar para ' + NOME_NOVO)
    ate(lambda: PACOTE + '/' not in foco(), 60); ate(lambda: re.search(r'(?i)unknown apps|allowed to install|\b(update|install)\b', ver()), 20); quieta(600); foto('04-android-pergunta'); print('      ' + ' | '.join(x.split(') ')[-1] for x in ver().splitlines())[:400])
    if re.search(r'(?i)unknown apps|not allowed to install', ver()):
        tocar('Settings'); quieta(600); foto('05-permitir'); tocar('Allow from this source'); quieta(900); ate(lambda: 'Allow from this source' not in ver() or (voltar(), quieta(900)) and False, 20); quieta(800); foto('06-de-volta'); print('      ' + ' | '.join(x.split(') ')[-1] for x in ver().splitlines())[:400])
        if PACOTE + '/' in foco(): tocar('Atualizar para ' + NOME_NOVO); ate(lambda: PACOTE + '/' not in foco(), 60); quieta(600)
    foto('07-instalar'); b = 'Update' if re.search(r'\)\s+(\[x\] )?UPDATE$', ver(), re.M | re.I) else 'Install'; tocar(b)
    parar(ok('o Android instala por cima', ate(lambda: versao() == COD_NOVO, 60), versao())); quieta(800); foto('08-instalado')
    ok('o que ficou instalado é o arquivo publicado, byte a byte', instalado() == sha(NOVO)); ok('a sessão guardada é a mesma', antes and 'name="t"' in antes and re.search(r'name="t">([^<]+)', antes)[1] == re.search(r'name="t">([^<]+)', guardado('sessao'))[1])
    ate(lambda: re.search(r'(?i)app installed', ver()), 15) and tocar('Done') # a janela do Android pode nascer depois, e cobrir o app já aberto
    reabrir(); ok('abre já dentro da conta', espera('Tarefas', 20) and not tem('Entrar com o Google')); ir('TAREFAS|'); ok('as tarefas continuam', espera('7431', 10)); foto('09-depois')
    ok('o que faltava enviar sobe, uma vez', ate(lambda: len([x for x in itens('tasks') if '7431' in x['title']]) == 1, 40), [x['title'] for x in itens('tasks')][:6])
    ir('AJUSTES|'); ok('Ajustes diz a versão nova', descer('Minha Vida ' + NOME_NOVO)); foto('10-versao'); ok('continua registrado para avisos', registrado(60))
@bloco
def primeiro_aviso():
    def primeiro(): reabrir(); ir('HOJE|'); mandar('trabalho de contas'); casa(); return ate(lambda: aviso('Terminou o'), 70)
    ok('o primeiro aviso chega', primeiro() or primeiro() or primeiro(), avisos()); limpar()
# as funções e os pedaços da tela de bloqueio, os mesmos de roteiros/trancado.py, sem o preparo e sem o fim dele
_t = open(os.environ['TRANCADO']).read(); exec(_t[_t.index('def decidiu'):_t.index('@bloco\ndef preparar')]); exec(_t[_t.index('@bloco\ndef aprovar_bloqueado'):_t.rindex('fim()')])
r = adb('logcat', '-d', '-s', 'AndroidRuntime:E'); ok('sem quedas', PACOTE not in r, r[-600:])
adb('uninstall', PACOTE); adb('shell', 'umount /system/etc/hosts; umount /system/etc/security/cacerts; rm -rf /data/local/tmp/cac /data/local/tmp/hosts'); adb('unroot'); esperar_adb()
fim()
