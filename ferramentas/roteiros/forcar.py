"""Só na cópia descartável: força cada hipótese e conta onde a nota foi parar."""
from comum import *
from comum import _emu
AQ = f'/data/data/{PACOTE}/files/docs/notes.json'
def liga(k, v=True): adb('shell', 'setprop', f'debug.mv.{k}', '1' if v else '0')
def agendado(): return re.search(r'JOB (?:(\S+):|#)?u0a\d+/(\d+): .*' + PACOTE, adb('shell', 'dumpsys', 'jobscheduler', PACOTE))
def registro(p='WM-MVD|WorkerWrapper|KeyStore'): return [l[6:19] + l[l.find(':', 30) + 1:][:230] for l in adb('shell', 'logcat', '-d', '-v', 'time').splitlines() if re.search(p, l) and ('Worker result' not in l or 'app.minhavida.dados.Enviar' in l)]
def pedir_ja():
    for onde_, num in dict.fromkeys(re.findall(r'JOB (?:(\S+):|#)?u0a\d+/(\d+): .*' + PACOTE, adb('shell', 'dumpsys', 'jobscheduler', PACOTE))): adb('shell', f"cmd jobscheduler run -s {'-n ' + onde_ if onde_ else ''} {PACOTE} {num}")
    time.sleep(1)
def anota(t):
    antes = set(ate(anotadas, 10) or []); ir('TELA|notas/inicio'); tocar('Anotar'); ate(teclado, 6); escrever(t); tocar('Guardar'); n = nota_nova(antes, t); ate(lambda: not teclado(), 3) or fechar_teclado(); return n
def cena(titulo):
    """A cena dele até o app sair da memória: a nota só existe no aparelho."""
    for k in ('chave', 'arquivo', 'antes', 'depois'): liga(k, False)
    adb('shell', 'am', 'set-standby-bucket', PACOTE, 'active'); reabrir(); cair(); n = anota(titulo); ok('a nota fica no aparelho', n); tentou(); cair(); casa(); ok('o Android tenta enviar', tentou()); time.sleep(1.5); ok('saiu da memória', sair_da_memoria()); adb('logcat', '-c'); return n
def onde(n, quando):
    a = {}
    try: a = anotadas()
    except Exception as e: print('      notes.json nao abriu:', e)
    print(f"      ONDE {quando}: servidor={subiu_a(n)} aparelho={n['id'] in a} agendado={bool(agendado())}", flush=True); return subiu_a(n), n['id'] in a
def roda_ate(p, s=75):
    """Espera o envio rodar, pedindo ao agendador depois da espera dele."""
    t = time.time(); return ate(lambda: any(re.search(p, l) for l in registro()) or (time.time() - t > 32 and pedir_ja()), s)
def mostra(): print('      ' + '\n      '.join(registro()[-14:]), flush=True)
def reabre(n):
    reabrir(); time.sleep(2); foto('reaberto-' + n['title'][:12].replace(' ', '-')); print('      TELA ao reabrir:', ' / '.join(x.split(') ', 1)[-1].strip()[:60] for x in ver().splitlines()[:7]), flush=True); print('      sobe ao abrir:', bool(ate(lambda: subiu_a(n), 20)), flush=True)

@bloco
def chave():
    """A chave da sessão não abre quando o Android vem enviar; depois volta a abrir."""
    ok('abre', abrir(limpo=True)); n = cena('Mercado amanha cedo'); liga('chave'); levantar(); ok('o envio rodou', roda_ate('Worker result')); time.sleep(2); mostra(); onde(n, 'com a chave falhando')
    reabre_ja = adb('shell', f'pidof {PACOTE}').strip(); print('      processo vivo:', bool(reabre_ja)); liga('chave', False); t = time.time()
    r = ate(lambda: subiu_a(n) or pedir_ja(), 170); print(f'      RESULTADO chave: {"sobe sozinha quando a chave volta" if r else "NAO sobe sozinha"} ({time.time() - t:.0f} s)', flush=True); onde(n, 'com a chave boa'); mostra()
    ok('a nota sobe sozinha quando a chave volta', r)
    if not r: reabre(n); matar(); print('      app fechado de vez e aberto de novo'); reabre(n)
@bloco
def arquivo():
    """O arquivo das notas não abre quando o Android vem enviar; depois volta a abrir."""
    n = cena('Pilha do controle'); liga('arquivo'); levantar(); ok('o envio rodou', roda_ate('Worker result')); time.sleep(2); mostra(); s, a = onde(n, 'com o arquivo falhando'); ok('a nota continua em algum lugar', s or a)
    liga('arquivo', False); r = ate(lambda: subiu_a(n) or pedir_ja(), 170); onde(n, 'com o arquivo bom'); ok('a nota sobe sozinha quando o arquivo volta', r)
    if not r: matar(); reabre(n); print(f'      RESULTADO arquivo: {"" if any(onde(n, "no fim")) else "PERDIDA"}')
def morte(quando, titulo):
    n = cena(titulo); liga(quando); levantar(); ok('o envio parou no meio', roda_ate('FORCADO: parado')); adb('shell', f'su 0 kill -9 $(pidof {PACOTE})'); liga(quando, False); onde(n, 'morto no meio'); r = ate(lambda: subiu_a(n) or pedir_ja(), 120); onde(n, 'depois'); ok(f'morto {quando} de o servidor responder, sobe sozinha e uma vez só', r)
    if not r: mostra(); reabre(n)
@bloco
def morte_antes(): morte('antes', 'Livro da biblioteca')
@bloco
def morte_depois(): morte('depois', 'Vacina do gato')
@bloco
def aos_poucos():
    """A rede volta aos pedaços: o servidor atende por um instante e cai, três vezes."""
    n = cena('Tinta da impressora'); vezes = 0
    for _ in range(3):
        cair(); ok('tentou com o servidor fora', ate(lambda: teste('recusados') > 0 or pedir_ja(), 150)); time.sleep(2)
    levantar(); t = time.time(); r = ate(lambda: subiu_a(n) or pedir_ja(), 330); print(f'      RESULTADO aos poucos: {time.time() - t:.0f} s depois de a rede firmar'); onde(n, 'no fim'); ok('sobe sozinha depois de três quedas', r); mostra()
@bloco
def trancado_depois_de_religar():
    """O celular reinicia e fica trancado: a chave só pode ser usada depois do primeiro desbloqueio."""
    n = cena('Revisao do carro'); levantar(); cair(); por_pin(); adb('shell', 'svc', 'power', 'reboot'); time.sleep(15); subprocess.run([ADB, '-s', 'emulator-5580', 'wait-for-device'], timeout=240); ok('religou', ate(lambda: adb('shell', 'getprop', 'sys.boot_completed').strip() == '1', 240)); adb('reverse', 'tcp:8790', 'tcp:8790'); levantar(); time.sleep(60)
    onde(n, 'religado e trancado, 60 s'); print('      processo com o aparelho trancado:', bool(adb('shell', f'pidof {PACOTE}').strip()), 'usuario:', re.findall(r'RUNNING_\w+', adb('shell', 'dumpsys', 'user'))[:1], flush=True)
    adb('shell', 'input keyevent 224; input keyevent 82'); time.sleep(1); adb('shell', f'input text {PIN}; input keyevent 66'); t = time.time(); r = ate(lambda: subiu_a(n) or (time.time() - t > 60 and pedir_ja()), 200); print(f'      RESULTADO trancado: {"sobe" if r else "NAO sobe"} {time.time() - t:.0f} s depois do desbloqueio, sem abrir o app', flush=True); onde(n, 'desbloqueado'); mostra(); ok('sobe sozinha depois do desbloqueio', r); tirar_pin()
    if not r: reabre(n)
fim()
