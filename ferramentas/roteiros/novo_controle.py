"""O Controle do app novo no emulador. Cada passo toca na tela e confere o que ficou gravado no servidor e, na bancada, no arquivo do Hermes.
Na noite, com o Hermes inventado do servidor de demonstração. Com um Hermes inteiro: ferramentas/controle/ligar-bancada.sh, node ferramentas/controle/servir.mjs e MV_SERVIDOR=8783. MV_SO=mudar,rede escolhe os pedaços; MV_APK=.../novo-prova.apk prova a versão encolhida."""
from novo_comum import *
import novo_comum
SO = [x for x in os.environ.get('MV_SO', '').split(',') if x]
def ate(f, s=10):
    fim_ = time.time() + s
    while True:
        try: v = f()
        except (urllib.error.URLError, ConnectionError, OSError): v = None
        if v or time.time() > fim_: return v
        time.sleep(.15)
def ctl(m, p, b=None): return http(m, '/api/controle' + p, b)
def aj(i): return ctl('GET', '/ajuste/' + i)['ajuste']
def valor(i): return aj(i)['valor']
def hist(): return ctl('GET', '/historico?limite=8')['mudancas']
def casa(f):
    try: return http('GET', '/teste/casa/' + f)
    except urllib.error.HTTPError: return ''
COM_HERMES = 'model' in str(casa('config.yaml')) # na bancada há um Hermes inteiro; no servidor de demonstração (a noite) ele é inventado, sem pasta
def no_hermes(f, q): ok(f(), q) if COM_HERMES else print(f'sem prova aqui: {q} (só na bancada com o Hermes inteiro)')
def cair(ms=900000): http('POST', f'/teste/cair?ms={ms}')
def ligado(nome): e = next((e for e in tela() if (e['d'] == nome or e['t'] == nome) and e.get('marcavel')), None); return e
def aviso(t, s=8): return espera(t, s)
def rola(txt, n=14):
    """Desce até o texto aparecer inteiro acima da caixa de baixo."""
    L, A = tamanho()
    for _ in range(n):
        e = achar(txt)
        if e and e['b'][3] < A * .84 and e['b'][1] > d(90): return e
        arrasta(L * .5, A * .72, L * .5, A * .42, 260); time.sleep(.45)
    return achar(txt)
def alto(): L, A = tamanho(); [arrasta(L * .5, A * .35, L * .5, A * .85, 120) for _ in range(3)]; time.sleep(.5)
def inter(nome):
    """O interruptor desta linha: fica à direita, na altura do nome."""
    e = rola(nome); L, _ = tamanho(); y = (e['b'][1] + e['b'][3]) // 2 + d(8); toca_em(L - d(50), y); time.sleep(.2)
BLOCOS = []
def bloco(f): BLOCOS.append(f); return f

@bloco
def mudar():
    """Um interruptor: muda na tela, no servidor e no arquivo do Hermes; entra no histórico; o aviso desfaz."""
    era = valor('memory.write_approval'); ir_para('controle/memoria'); espera('De você'); inter('Pedir OK para lembrar'); ok(ate(lambda: valor('memory.write_approval') != era), 'o interruptor muda o ajuste no servidor')
    no_hermes(lambda: ('write_approval: true' in casa('config.yaml')) == (not era), 'e no arquivo do Hermes'); time.sleep(.5); h = hist()[0]; ok(h['ajuste'] == 'memory.write_approval' and h['quem'] == 'dono', 'entra no histórico em nome dele'); foto('c-mudar')
    ok(toca('Desfazer'), 'o aviso oferece desfazer'); ok(ate(lambda: valor('memory.write_approval') == era), 'desfazer devolve o valor de antes'); ok(ate(lambda: any(x.get('desfeita') for x in hist())), 'e a linha fica marcada como desfeita')
@bloco
def contador():
    era = valor('approvals.timeout'); n = len(hist()); ir_para('controle/permissoes'); espera('As três listas'); rola('Tempo para você responder'); toca('Tempo para você responder'); espera('O caminho da mudança'); e = emu.parado('Mais: Tempo para você responder'); time.sleep(.3); [emu.tocar(e) for _ in range(5)]
    ok(ate(lambda: valor('approvals.timeout') == era + 5, 6), f'cinco toques seguidos somam cinco (deu {valor("approvals.timeout") - era})'); time.sleep(1); h = [x for x in hist() if x['ajuste'] == 'approvals.timeout'][:2]; ok(h[0]['para'].startswith(str(era + 5)) and h[0]['de'].startswith(str(era)), 'e viram uma linha só no histórico'); ok(achar('Antes') and achar('Agora'), 'o caminho mostra antes e agora'); foto('c-caminho')
    toca('Desfazer'); ok(ate(lambda: valor('approvals.timeout') == era), 'desfazer no caminho volta de uma vez'); voltar()
@bloco
def perigo():
    ir_para('controle/permissoes'); espera('As três listas'); inter('Agendada em ação perigosa'); ok(espera('Deixar como está'), 'liberar agendada pergunta antes'); foto('c-perigo'); toca('Deixar como está'); time.sleep(.8); ok(valor('approvals.cron_mode') is False, 'desistir não muda nada')
    inter('Agendada em ação perigosa'); espera('Deixar como está'); time.sleep(.3); sim = next(e for e in tela() if e['t'].startswith('Liberar')); emu.tocar(sim); ok(ate(lambda: valor('approvals.cron_mode') is True), 'confirmar libera'); toca('Desfazer'); ok(ate(lambda: valor('approvals.cron_mode') is False), 'e desfazer barra de novo')
@bloco
def ferramentas():
    ir_para('controle/ferramentas'); espera('Ligadas'); era = valor('fer.tts'); inter('Falar em voz alta'); ok(ate(lambda: valor('fer.tts') != era), 'ligar uma ferramenta grava'); time.sleep(1); foto('c-ferramentas'); alto(); inter('Falar em voz alta'); ok(ate(lambda: valor('fer.tts') == era), 'e desligar também')
@bloco
def rede():
    """Sem rede dá para olhar, não para mudar; nada fica pela metade; fechado e aberto, mostra a última leitura."""
    ir_para('controle/memoria'); espera('De você'); era = valor('memory.memory_enabled'); time.sleep(1); cair(); inter('Lembrar entre conversas'); ok(aviso('Sem conexão'), 'sem rede, avisa'); time.sleep(.6); foto('c-sem-rede')
    adb('shell', 'am', 'force-stop', PAC); emu.iniciar(); espera('Menu', 15); ir_para('controle/geral'); ok(espera('Sem conexão.', 10), 'fechado e aberto sem rede, diz que está sem conexão'); ok(achar('Modelos e raciocínio'), 'e mostra os assuntos'); ir_para('controle/memoria'); ok(rola('Lembrar entre conversas'), 'com os valores da última leitura'); foto('c-reaberto')
    cair(0); ok(ate(lambda: valor('memory.memory_enabled') == era), 'o servidor não recebeu a mudança'); ir_para('controle/geral'); toca('Tentar', s=3) if achar('Tentar') else None; ok(espera('Tudo funcionando.', 20), 'com a rede de volta, fica em dia'); inter_ = None
@bloco
def memoria():
    ir_para('controle/memoria'); espera('De você'); toca('Anotar'); escreve('Gosta de prova bem feita.'); toca('Enviar'); ok(ate(lambda: 'prova bem feita' in str(ctl('GET', '/memoria')).lower()), 'anotar chega à memória do Hermes'); no_hermes(lambda: any('prova bem feita' in str(casa('memories/' + f)).lower() for f in ('USER.md', 'MEMORY.md')), 'e ao arquivo'); x_ = espera('prova bem feita'); ok(x_, 'e aparece na lista')
    voltar() if teclado() else None; rola('prova bem feita'); toca('prova bem feita'); ok(espera('Esquecer'), 'tocar abre para corrigir'); foto('c-anotacao'); toca('Esquecer'); ok(ate(lambda: 'prova bem feita' not in str(ctl('GET', '/memoria')['memoria']).lower()), 'esquecer tira de lá')
def teclado(): return 'mInputShown=true' in adb('shell', 'dumpsys', 'input_method')
@bloco
def agendar():
    ir_para('controle/agendadas'); espera('Valem para todas'); toca('Agendar algo'); escreve('Todo domingo às 21h, separe a roupa'); ok(espera('Entendi'), 'a prévia mostra o que entendeu'); foto('c-previa'); toca('Enviar'); g = ate(lambda: next((x for x in ctl('GET', '/agendadas')['agendadas'] if 'roupa' in x['nome'].lower() or 'roupa' in x['pedido']), None)); ok(g and g['regra'] == '0 21 * * 0', 'a agendada nasce no Hermes com a regra certa')
    if not g: return
    voltar() if teclado() else None; time.sleep(.5); e = next(e for e in tela() if e['t'] == g['nome']); toca_em(d(60), (e['b'][1] + e['b'][3]) // 2); ok(espera('Últimas vezes'), 'tocar abre o detalhe'); time.sleep(.5); foto('c-agendada'); toca('quarta'); ok(ate(lambda: next(x for x in ctl('GET', '/agendadas')['agendadas'] if x['id'] == g['id'])['regra'] == '0 21 * * 0,3', 8), 'mudar o dia grava sozinho')
    toca('Apagar ' + g['nome']); ok(ate(lambda: not [x for x in ctl('GET', '/agendadas')['agendadas'] if x['id'] == g['id']]), 'apagar tira do Hermes'); toca('Desfazer'); v = ate(lambda: next((x for x in ctl('GET', '/agendadas')['agendadas'] if 'roupa' in x['pedido']), None)); ok(v and v['regra'] == '0 21 * * 0,3', 'e desfazer traz de volta'); v and ctl('DELETE', '/agendadas/' + v['id'])
@bloco
def busca():
    ir_para('controle/geral'); espera('Permissões e regras'); toca('O que quer mudar?'); escreve('quantos agentes'); ok(espera('Agentes ao mesmo tempo'), 'procurar pelo que faz acha o ajuste'); era = valor('app.max_agentes'); toca('Mais: Agentes ao mesmo tempo' if era < 8 else 'Menos: Agentes ao mesmo tempo'); ok(ate(lambda: valor('app.max_agentes') != era), 'e muda ali mesmo'); foto('c-busca'); ctl('PUT', '/ajuste/app.max_agentes', {'valor': era}); voltar(); voltar()
@bloco
def testar():
    ir_para('controle/permissoes'); espera('As três listas'); toca('Testar um comando'); escreve('rm -rf /tmp/x'); no_hermes(lambda: espera('Pediria o seu OK.', 15), 'testar um comando diz o que aconteceria'); foto('c-testar'); voltar() if teclado() else None
@bloco
def avancado():
    ir_para('controle/avancado'); espera('Mudadas'); toca('Nome simples ou técnico'); escreve('tool_loop'); ok(espera('tool_loop', 10) or espera('Freio de repetição', 3), 'achar uma chave pelo nome técnico'); foto('c-avancado'); voltar() if teclado() else None
@bloco
def historico():
    ctl('PUT', '/ajuste/memory.write_approval', {'valor': not valor('memory.write_approval')}); era = valor('memory.write_approval'); ir_para('controle/historico'); espera('Hoje'); time.sleep(1); toca('Desfazer Pedir OK para lembrar'); ok(ate(lambda: valor('memory.write_approval') != era), 'desfazer pelo histórico'); time.sleep(1); foto('c-historico')
@bloco
def pausa():
    ir_para('controle/saude'); espera('Pausar tudo'); toca('Pausar'); ok(ate(lambda: ctl('GET', '')['pausa']), 'pausar chega ao servidor'); ok(espera('Tudo pausado desde'), 'o cartão diz desde quando'); foto('c-pausado'); toca('Soltar'); ok(ate(lambda: not ctl('GET', '')['pausa']), 'e soltar também')
@bloco
def dentro():
    ir_para('controle/saude'); espera('Pausar tudo'); rola('Registros'); toca('Registros'); ok(espera('Só avisos', 12), 'os registros abrem'); time.sleep(2); foto('c-registros'); voltar(); time.sleep(.5); rola('Onde o plano é gasto'); toca('Onde o plano é gasto'); ok(espera('Nos últimos'), 'e onde o plano é gasto'); foto('c-uso'); voltar()
@bloco
def reiniciar():
    """Reinicia o Hermes da bancada de verdade, quando ninguém está trabalhando."""
    ir_para('controle/saude'); espera('Saúde do sistema'); alto(); rola('Quando terminarem'); toca('Pedir'); ok(espera('Vou reiniciar quando todos terminarem.', 5) or achar('Reiniciando') or achar('Desligando'), 'o cartão diz o que falta'); foto('c-espera'); ok(espera('Desligando', 90), 'o cartão mostra as fases'); foto('c-reiniciando'); ok(espera('De volta em', 120), 'e a volta, com o tempo'); foto('c-voltou'); toca('Pronto'); ok(ate(lambda: ctl('GET', '')['hermes']['ok'], 30), 'o Hermes responde de novo')
def quadros(f, dura=1.2):
    """Os quadros que o Android desenhou enquanto f acontecia: [(duração inteira, trabalho do app)] em ms."""
    adb('shell', 'dumpsys', 'gfxinfo', PAC, 'reset'); f(); time.sleep(dura); t = adb('shell', 'dumpsys', 'gfxinfo', PAC, 'framestats'); r = []; cab = None
    for l in t.splitlines():
        c = l.strip().rstrip(',').split(',')
        if c[0] == 'Flags': cab = {n: i for i, n in enumerate(c)}; continue
        if cab and len(c) >= len(cab) and c[0].isdigit():
            v = lambda n: int(c[cab[n]])
            if v('Flags') & 1: continue # o primeiro da janela
            r.append(((v('FrameCompleted') - v('IntendedVsync')) / 1e6, (v('SyncQueued') - v('HandleInputStart')) / 1e6, v('IntendedVsync') / 1e6))
    return r
def resume(nome, r):
    r = [x for x in r if x[0] < 5000]; t = sorted(x[0] for x in r); u = sorted(x[1] for x in r); q = lambda l, p: l[min(len(l) - 1, int(len(l) * p))] if l else 0
    print(f'{nome}: {len(r)} quadros; inteiro: metade em até {q(t, .5):.0f}, 95% em até {q(t, .95):.0f}, pior {max(t, default=0):.0f} ms, {sum(x > 34 for x in t)} acima de 34; só o app: metade {q(u, .5):.1f}, 95% {q(u, .95):.1f}, pior {max(u, default=0):.1f} ms', flush=True); return r
def fluidez():
    """Mudar um ajuste no celular, 4 vezes seguidas, como no protótipo (10, 0, 0 e 1 quadros acima de 34 ms). O emulador não tem placa de vídeo: vale a comparação com o piso (abrir o menu da base), na mesma sessão,
    com a tela na metade dos pontos (as medidas em dp são as mesmas), o app já compilado, como fica no celular depois de instalado, e o notebook sossegado."""
    fim_ = time.time() + 150
    while os.getloadavg()[0] > 2.5 and time.time() < fim_: time.sleep(5)
    print('carga do notebook', os.getloadavg()[0]); adb('shell', 'cmd', 'package', 'compile', '-m', 'speed', '-f', PAC); w, h = tamanho(); de = densidade()
    adb('shell', 'wm', 'size', f'{w // 2}x{h // 2}'); adb('shell', 'wm', 'density', str(de // 2)); novo_comum._dens = None
    try: time.sleep(3); adb('shell', 'am', 'force-stop', PAC); emu.iniciar(); espera('Menu', 20); time.sleep(2); _fluidez()
    finally: adb('shell', 'wm', 'size', 'reset'); adb('shell', 'wm', 'density', 'reset'); novo_comum._dens = None
def _fluidez():
    ir_para('controle/geral'); espera('Permissões e regras'); time.sleep(1.5)
    for i in range(3): e = achar('Menu'); resume('PISO: abrir o menu', quadros(lambda: emu.tocar(e), .8)); resume('PISO: fechar o menu', quadros(voltar, .5))
    e = achar('Modelos e raciocínio')
    for i in range(3): resume('abrir um assunto', quadros(lambda: emu.tocar(e), .9)); time.sleep(.6); resume('voltar', quadros(voltar, .6)); time.sleep(.5)
    ir_para('controle/modelos'); time.sleep(1.5); e = achar('Agendadas e terminal'); resume('abrir a folha do modelo', quadros(lambda: emu.tocar(e))); a = aj('model.default'); outros = [x['nome'] for x in a['opcoes'] if x['nome'] != a['texto'] and achar(x['nome'])][:2]
    for i in range(4): x = emu.parado(outros[i % 2]); resume(f'MUDAR o modelo, vez {i + 1}', quadros(lambda: emu.tocar(x), 1.6))
    foto('f-modelo'); voltar(); ir_para('controle/permissoes'); espera('As três listas'); rola('Tempo para você responder'); toca('Tempo para você responder'); espera('O caminho da mudança'); time.sleep(1); x = emu.parado('Mais: Tempo para você responder')
    for i in range(3): resume(f'MUDAR o contador, cinco toques, vez {i + 1}', quadros(lambda: [emu.tocar(x) for _ in range(5)], 1.6))
    ctl('PUT', '/ajuste/approvals.timeout', {'valor': 5}); voltar(); time.sleep(.5); ir_para('controle/memoria'); espera('De você'); e = rola('Resumir quando encher'); L, _ = tamanho(); y = (e['b'][1] + e['b'][3]) // 2 + d(8)
    for i in range(4): resume(f'MUDAR um interruptor na lista, vez {i + 1}', quadros(lambda: toca_em(L - d(50), y), 1.4))
    ir_para('controle/ferramentas'); espera('Ligadas'); time.sleep(1)
    for i in range(3): alto(); e = rola('Criar imagem'); y = (e['b'][1] + e['b'][3]) // 2; resume(f'MUDAR uma ferramenta, a linha atravessa, vez {i + 1}', quadros(lambda: toca_em(L - d(50), y), 1.4)); time.sleep(.6)
    ir_para('controle/avancado'); espera('Mudadas'); time.sleep(1.5); emu.tocar(next(x for x in tela() if x['t'].startswith('Todas'))); time.sleep(1.5); L, A = tamanho()
    for i in range(2): resume('rolar quase mil chaves', quadros(lambda: [arrasta(L * .5, A * .75, L * .5, A * .25, 180) for _ in range(5)], .8))
if SO == ['fluidez']: BLOCOS = [fluidez]
abrir_app('controle/geral'); ok(espera('Tudo funcionando.', 25), 'o Controle abre em dia'); foto('c-geral')
for b in BLOCOS:
    if not SO or b.__name__ in SO:
        print('---', b.__name__, flush=True)
        try: b()
        except Exception as e: ok(False, f'{b.__name__} parou: {e!r}'[:300])
fim()
