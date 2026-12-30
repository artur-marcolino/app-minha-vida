"""O APK que vai para o celular, num aparelho limpo, ao lado do app atual publicado. Fala com o servidor de VERDADE, sem entrar em conta nenhuma: só abre a página de login e confere quem recebe a volta.
  MV_ANDROID=limpo ferramentas/bancada.sh usar python3 ferramentas/roteiros/novo_entrega.py <novo.apk> <atual.apk> [o de teste que ele já tem, que entra antes]     (o aparelho: avdmanager create avd -n minhavida-limpo ...)"""
import os, sys
os.environ['MV_PACOTE'] = 'app.minhavida.novo'; os.environ['MV_APK'] = sys.argv[1]
from novo_comum import *
ATUAL = 'app.minhavida'
def ate(f, s=15):
    fim_ = time.time() + s
    while True:
        v = f()
        if v or time.time() > fim_: return v
        time.sleep(.2)
def foco(): return adb('shell', 'dumpsys', 'window').split('mCurrentFocus=')[-1].split('\n')[0]
def pacotes(): return adb('shell', 'pm', 'list', 'packages').split()
def abre(u): return adb('shell', f"am start -W -a android.intent.action.VIEW -c android.intent.category.BROWSABLE -d '{u}'")
for p in (PAC, ATUAL, PAC + '.teste', ATUAL + '.teste'): adb('uninstall', p, ok=False)
ok(not [p for p in pacotes() if 'minhavida' in p], 'o aparelho está limpo')
len(sys.argv) > 3 and print('antes:', adb('install', sys.argv[3]).strip()); print(adb('install', sys.argv[2]).strip(), adb('install', *(['-r'] if len(sys.argv) > 3 else []), sys.argv[1]).strip()); l = pacotes(); ok(f'package:{PAC}' in l and f'package:{ATUAL}' in l, 'os dois instalados, um ao lado do outro')
v = lambda p: re.search(r'versionName=(\S+)', adb('shell', 'dumpsys', 'package', p))[1]; ok(v(ATUAL) == '1.7.0', f'o atual continua {v(ATUAL)}; o de teste é {v(PAC)}')
adb('shell', 'input', 'keyevent', '3'); time.sleep(1.5); L, A = tamanho(); arrasta(L // 2, A * .8, L // 2, A * .2, 200); time.sleep(2); foto('e-gaveta')
adb('logcat', '-c'); adb('shell', 'am', 'start', '-W', '-n', f'{PAC}/app.minhavida.MainActivity'); ok(espera('Entrar com o Google', 12), 'abre na entrada, sem dado nenhum'); foto('e-entrar'); ok(not achar('Entrar no servidor de teste'), 'sem atalho de teste'); ok('permission' not in foco().lower(), 'não pede permissão ao abrir')
adb('shell', 'am', 'set-debug-app', '--persistent', 'com.android.chrome'); adb('shell', "echo '_ --disable-fre --no-default-browser-check --no-first-run' > /data/local/tmp/chrome-command-line"); adb('shell', 'am', 'force-stop', 'com.android.chrome')
toca('Entrar com o Google'); ok(ate(lambda: 'chrome' in foco().lower(), 20), 'o login abre no navegador'); e = ate(lambda: any('google' in x.lower() for x in textos()), 25); time.sleep(3); t = textos(); print(t[:14]); ok(any('Sign in' in x or 'Fazer login' in x or 'Email' in x for x in t), 'na página do Google, pelo servidor de verdade'); foto('e-google')
adb('shell', 'input', 'keyevent', '4'); time.sleep(.6); voltar() if 'chrome' in foco().lower() else None; ok(ate(lambda: achar('Entrar com o Google'), 12), 'fechou o navegador sem entrar: o botão volta'); foto('e-desistiu'); toca('Entrar com o Google'); ate(lambda: 'chrome' in foco().lower(), 20); time.sleep(2)
for quem, u in ((PAC, 'app.minhavida.novo:/entrar?codigo=invalido-invalido-invalido'), (ATUAL, 'app.minhavida:/entrar?codigo=invalido-invalido-invalido')):
    q = adb('shell', f"cmd package query-activities --brief -a android.intent.action.VIEW -c android.intent.category.BROWSABLE -d '{u}'"); ok('1 activities found' in q and quem + '/' in q, f'só {quem} atende {u.split("?")[0]}')
    abre(u); ok(ate(lambda: re.search(r' ' + re.escape(quem) + '/', foco()), 10), f'a volta abre {quem}, sem perguntar qual'); time.sleep(2.5); foto('e-volta-' + quem.split('.')[-1]); print([x for x in textos()][:8]); quem == PAC and ok(any('Tente' in x for x in textos()) and achar('Entrar com o Google'), 'código que não vale: diz e deixa tentar de novo')
print(adb('install', '-r', sys.argv[1]).strip()); ok(v(PAC) and v(ATUAL) == '1.7.0', 'instalar de novo por cima funciona e não toca no atual')
adb('shell', 'am', 'start', '-W', '-n', f'{ATUAL}/app.minhavida.MainActivity'); time.sleep(2); ok(ATUAL + '/' in foco() and PAC not in foco(), 'o atual abre normalmente'); foto('e-atual')
adb('shell', 'am', 'clear-debug-app', ok=False); fim()
