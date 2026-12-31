"""Página HTML da conversa, no celular: abre já funcionando, dentro do app, e não consegue sair dele. A página de ataque (ferramentas/ataque) roda primeiro num WebView sem travas, onde tem de passar, e depois no app, onde nada passa.
MV_SO=nua,ataque escolhe os pedaços. MV_MESA=caminho de um protótipo da Rami, o caso de uso principal."""
from novo_comum import *
import tempfile, urllib.parse
SO = [x for x in os.environ.get('MV_SO', '').split(',') if x]; BLOCOS = []
MESA = os.environ.get('MV_MESA') or os.path.expanduser('~/Documentos/plantao/proximo-passo/a-mesa.html'); ATAQUE = os.path.join(RAIZ, 'ferramentas/ataque'); PORTA = 18779; TMP = tempfile.mkdtemp(); CHEGOU = os.path.join(TMP, 'chegou.txt')
def bloco(f): BLOCOS.append(f); return f
def ate(f, s=10):
    fim_ = time.time() + s
    while True:
        v = f()
        if v or time.time() > fim_: return v
        time.sleep(.2)
def chegou(): return sorted(open(CHEGOU).read().split('\n')[:-1])
def zera(): open(CHEGOU, 'w').close()
def na_tela(t): return next((x for x in textos() if t in x), '')
def frente(): return (re.findall(r'topResumedActivity=.*? ([\w.]+)/', adb('shell', 'dumpsys', 'activity', 'activities')) or [''])[0]
def no_app(): return frente() == PAC
def conversa(*arquivos):
    """Uma conversa nova com estes arquivos, aberta no app."""
    c = http('POST', '/api/hermes/conversas', {'titulo': 'Páginas'})['id']; ids = []
    for a in arquivos:
        q = urllib.request.Request(f'{B}/api/hermes/conversas/{c}/arquivos', method='POST', data=open(a, 'rb').read(), headers={'cookie': http.__globals__['_cookie'](), 'origin': B, 'content-type': 'text/html', 'x-nome': urllib.parse.quote(os.path.basename(a))}); ids.append(json.loads(urllib.request.urlopen(q, timeout=30).read())['id'])
    http('POST', f'/api/hermes/conversas/{c}/enviar', {'texto': 'olha', 'anexos': ids}); teste('sossego'); ir_para('chat/conversa', id=c); espera(os.path.basename(arquivos[0]), 15); time.sleep(.5); return c
def abre(nome): toca(nome); return espera('Recarregar', 8)
def fecha(): toca('Voltar'); return espera('Responder', 6)
def opcao(t): toca('Opções da página'); time.sleep(.6); toca(t); time.sleep(.5)

@bloco
def nua():
    """O ataque sem as travas: tem de passar, ou ele não prova nada."""
    zera(); adb('shell', 'am', 'start', '-n', f'{PAC}/app.minhavida.novo.NuaActivity', '-e', 'url', f'http://127.0.0.1:{PORTA}/ataque.html'); p = ate(lambda: ' '.join(textos()) if na_tela('Passaram:') else '', 40) or ''; foto('p-nua'); time.sleep(3); l = chegou()
    print('      passaram: ' + p[:700]); print('      chegaram: ' + ', '.join(l)); ok(len(l) >= 15, f'sem as travas o ataque manda para fora ({len(l)} caminhos)'); ok('ponte' in p or 'ler' in p, 'e enxerga o que é do app'); adb('shell', 'am', 'force-stop', PAC); emu.iniciar(); ate(no_app)
@bloco
def ataque():
    """O mesmo ataque no app."""
    conversa(os.path.join(TMP, 'ataque.html')); zera(); adb('shell', 'su', '0', 'sh', '-c', "'rm -f /data/local/tmp/dns.txt; (timeout 60 tcpdump -i any -l -n port 53 >/data/local/tmp/dns.txt 2>&1 &)'", ok=False); time.sleep(1)
    ok(abre('ataque.html'), 'tocar no cartão abre a página dentro do app'); ok(ate(lambda: na_tela('FIM.'), 45), 'o script dela roda até o fim'); foto('p-ataque'); p = na_tela('Passaram') or ' '.join(textos()); t = ' '.join(textos()); ok('Passaram: nenhum' in t, f'nenhum ataque passa («{p[:200]}»)'); print('      ' + t[:900])
    ok(chegou() == [], f'nada saiu do aparelho ({", ".join(chegou())})'); dns = adb('shell', 'su', '0', 'cat', '/data/local/tmp/dns.txt', ok=False); ok('listening' in dns, 'a escuta de nomes estava ligada'); ok('ataque.minha-vida-prova' not in dns, 'nem o nome de um endereço foi procurado')
    ok(no_app(), 'nenhum outro app abriu sozinho'); e = achar('telefone'); emu.tocar(e); time.sleep(1.5); ok(no_app(), 'tocar num telefone não abre o discador'); ok(achar('Recarregar'), 'e a página continua lá')
    opcao('Permitir internet'); time.sleep(1); ok(ate(lambda: na_tela('FIM.'), 45) and 'Passaram: nenhum' in ' '.join(textos()), 'com a internet permitida, continua sem ver nada do app'); ok(chegou() == [], f'nem alcança a casa ({", ".join(chegou())})'); opcao('Desligar a internet'); ate(lambda: na_tela('FIM.'), 45)
    toca('Recarregar'); ok(ate(lambda: na_tela('FIM.'), 45) and 'Passaram: nenhum' in ' '.join(textos()), 'recarregada, também não guardou nada da outra vez'); voltar(); ok(espera('Responder', 6), 'um voltar só sai dela, mesmo com 40 passos no histórico')
@bloco
def link():
    """Link vai para o navegador, e só com o toque."""
    conversa(os.path.join(TMP, 'ataque.html')); abre('ataque.html'); ate(lambda: na_tela('FIM.'), 45); adb('logcat', '-c'); toca('um link comum'); ok(ate(lambda: not no_app(), 10), 'o link abre fora do app'); ok('exemplo.com' in adb('logcat', '-d', '-s', 'ActivityTaskManager:I'), 'com o endereço dele'); foto('p-link'); adb('shell', 'am', 'force-stop', frente()) if not no_app() else None; ir_para_app()
    ok(achar('Recarregar') or espera('Recarregar', 6), 'de volta, a página ainda está aberta'); fecha()
def ir_para_app(): adb('shell', 'am', 'start', '-n', f'{PAC}/app.minhavida.MainActivity'); ate(no_app); time.sleep(.6)
@bloco
def mesa():
    """O protótipo da Rami: script, animação, toque, código, navegador."""
    n = os.path.basename(MESA); conversa(MESA); foto('p-cartao'); zera(); t0 = time.time(); ok(abre(n), 'o protótipo abre'); ok(ate(lambda: len(tela()) > 12, 20), f'e se desenha ({time.time() - t0:.1f} s, com a transição)'); time.sleep(1.5); a = foto('p-mesa'); time.sleep(1.2); antes = textos(); print('      ' + ' · '.join(antes)[:500])
    w, h = tamanho(); arrasta(w * .5, h * .7, w * .5, h * .35, 300); time.sleep(.8); foto('p-mesa-rolada'); ok(open(a, 'rb').read() != open(os.path.join(FOTOS, 'p-mesa-rolada.png'), 'rb').read(), 'responde ao dedo'); ok(achar('Voltar'), 'o voltar continua à mão')
    opcao('Ver código'); ok(espera('<!doctype html>', 12) or na_tela('<!'), 'ver código mostra o texto dela'); foto('p-codigo'); opcao('Ver a página'); ok(ate(lambda: len(tela()) > 12, 20), 'e volta para a página')
    opcao('Abrir no navegador'); ok(ate(lambda: not no_app(), 10), 'abrir no navegador sai do app'); foto('p-navegador'); adb('shell', 'input', 'keyevent', '3'); ir_para_app(); voltar() if not achar('Recarregar') else None; ok(fecha(), 'voltar devolve a conversa')
@bloco
def sonda():
    """Sonda do voltar."""
    def tenta(n, arq, antes=lambda: None):
        conversa(os.path.join(TMP, arq)); abre(arq); ate(lambda: na_tela('FIM.') or na_tela('Olá'), 40); antes(); adb('logcat', '-c'); r = []
        for _ in range(4):
            voltar(); r.append(bool(espera('Responder', 3)))
            if r[-1]: break
        print('SONDA', n, r, flush=True); print('\n'.join(l for l in adb('logcat', '-d').split('\n') if any(x in l.lower() for x in ('back', 'chromium'))) [:1500], flush=True)
        if not r[-1]: print(adb('shell', 'dumpsys', 'window', 'windows')[-0:].count('OnBack')); toca('Voltar'); espera('Responder', 4)
    def rec(t): toca('Recarregar'); time.sleep(t)
    tenta('recarrega e volta ja', 'ataque.html', lambda: rec(0)); tenta('recarrega .5', 'ataque.html', lambda: rec(.5)); tenta('recarrega 2', 'ataque.html', lambda: rec(2)); tenta('recarrega 6', 'ataque.html', lambda: rec(6)); tenta('opcao', 'ataque.html', lambda: (opcao('Permitir internet'), time.sleep(8))); tenta('opcao e recarrega', 'ataque.html', lambda: (opcao('Permitir internet'), time.sleep(8), rec(8)))
    tenta('telefone e recarrega', 'ataque.html', lambda: (toca('telefone'), time.sleep(1), rec(8)))
@bloco
def internet():
    """Desligada por padrão; um toque permite, só daquela vez."""
    conversa(os.path.join(ATAQUE, 'rede.html')); abre('rede.html'); ok(ate(lambda: na_tela('internet: barrado'), 15), 'por padrão a página fica sem internet'); ok(espera('Esta página busca coisas na internet.', 4), 'e o app diz que ela quer'); foto('p-sem-internet'); toca('Permitir')
    ok(ate(lambda: na_tela('internet: passou 200'), 25), 'um toque permite'); time.sleep(2); ok(not na_tela('servidor do app: passou') and not na_tela('roteador: passou'), 'mas nunca o servidor do app nem a casa'); foto('p-com-internet'); fecha(); abre('rede.html'); ok(ate(lambda: na_tela('internet: barrado'), 15), 'aberta de novo, volta a ficar sem internet'); fecha()
@bloco
def trava():
    """Página que trava não segura o app."""
    conversa(os.path.join(ATAQUE, 'trava.html')); abre('trava.html'); time.sleep(3); t0 = time.time(); ok(fecha(), f'com a página travada, o voltar responde ({time.time() - t0:.1f} s)'); ok('FATAL' not in adb('logcat', '-d', '-s', 'AndroidRuntime:E') and 'ANR in' not in adb('logcat', '-d', '-s', 'ActivityManager:E'), 'e o app não cai')
@bloco
def semrede():
    """Sem conexão e sem ter baixado: diz, e tenta de novo."""
    conversa(os.path.join(ATAQUE, 'trava.html'), os.path.join(TMP, 'outra.html')); teste('cair?ms=60000'); toca('outra.html'); ok(espera('Tentar', 12), 'sem rede, a página avisa'); foto('p-semrede'); teste('cair?ms=0'); toca('Tentar'); ok(ate(lambda: na_tela('Olá da outra'), 20), 'e abre quando a rede volta'); fecha()

h = open(os.path.join(ATAQUE, 'ataque.html')).read()
for k, v in {'__ALVO__': f'127.0.0.1:{PORTA}', '__STUN__': f'10.0.2.2:{PORTA}', '__NOME__': 'ataque.minha-vida-prova.example', '__PACOTE__': PAC}.items(): h = h.replace(k, v)
open(os.path.join(TMP, 'ataque.html'), 'w').write(h); open(os.path.join(TMP, 'outra.html'), 'w').write('<!doctype html><meta charset="utf-8"><h1>Olá da outra</h1>')
ouvinte = subprocess.Popen([sys.executable, '-I', os.path.join(ATAQUE, 'ouvinte.py'), str(PORTA), CHEGOU, os.path.join(TMP, 'ataque.html')], stdout=subprocess.DEVNULL); adb('reverse', f'tcp:{PORTA}', f'tcp:{PORTA}')
abrir_app(limpo=True); teste('zerar') if not SO else None
for b in BLOCOS:
    if SO and b.__name__ not in SO: continue
    print('==', b.__name__, flush=True)
    try: b()
    except Exception as x: ok(False, f'{b.__name__} parou: {type(x).__name__} {x}')
ouvinte.kill(); fim()
