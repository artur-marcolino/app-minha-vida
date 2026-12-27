"""Conversa por voz de verdade no emulador: fala sintética entra pelo microfone virtual, o reconhecedor local do Android (ou o do notebook) entende, e a voz do aparelho responde.
Precisa do emulador de voz e de ferramentas/voz/preparar.sh, uma vez:   MV_ANDROID=voz MV_DITADO=8798 ferramentas/bancada.sh usar python3 ferramentas/roteiros/voz.py
MV_SO escolhe os pedaços, como nos outros. As medidas saem em ~/Android/filas/voz-medidas.jsonl."""
import os, sys
PY = os.path.expanduser('~/Android/voz/venv/bin/python')
if sys.prefix != os.path.expanduser('~/Android/voz/venv'): os.execv(PY, [PY, *sys.argv]) # as peças de som moram lá
from comum import *
sys.path.insert(0, RAIZ + '/ferramentas/voz')
from som import Som
import hashlib, unicodedata

RECONHECEDOR = 'com.google.android.tts/com.google.android.apps.speech.tts.googletts.service.GoogleTTSRecognitionService'
CASA = os.path.expanduser('~/Android/voz'); FALAS = CASA + '/falas'; os.makedirs(FALAS, exist_ok=True)
if os.environ.get('MV_ANDROID') != 'voz': print('este roteiro só roda no emulador de voz (MV_ANDROID=voz): nada foi testado'); sys.exit(3)
def wav(t, voz='faber'):
    a = f'{FALAS}/{hashlib.sha256((voz + t).encode()).hexdigest()[:12]}.wav'
    if not os.path.exists(a): subprocess.run([CASA + '/venv/bin/python', RAIZ + '/ferramentas/voz/falar.py', a, t, voz], check=True)
    return a
SOM = None
def falar(t, voz='faber', junto=False):
    """Ele fala isto no microfone. Volta quando a fala acaba (junto = volta já, e quem chamou espera quando quiser)."""
    global SOM
    SOM = SOM or Som(); a = wav(t, voz)
    if os.environ.get('MV_MIC') == 'porta': f = SOM.por(a); return f if junto else f() # pelo microfone do emulador: só com o notebook livre, senão ele perde pedaços do som
    n = os.path.basename(a)
    if n not in adb('shell', 'run-as', PACOTE, 'ls', 'files'): adb('push', a, '/data/local/tmp/' + n); adb('shell', f"run-as {PACOTE} sh -c 'cp /data/local/tmp/{n} files/'")
    antes = sum(o == 'fala acabou' for _, o in marcas()); adb('shell', f'am broadcast -n {PACOTE}/app.minhavida.Digitar --es fala {n}')
    f = lambda: ate(lambda: sum(o == 'fala acabou' for _, o in marcas()) > antes, 25) and time.time()
    return f if junto else f()
def simples(t): return re.sub(r'[^a-z0-9 ]', '', unicodedata.normalize('NFD', t.lower().replace('-', ' ')).encode('ascii', 'ignore').decode()).split()
def erro(certo, ouvido):
    """Fração de palavras erradas (distância de edição por palavra)."""
    a, b = simples(certo), simples(ouvido); d = list(range(len(b) + 1))
    for i, x in enumerate(a, 1):
        q, d[0] = d[0], i
        for j, y in enumerate(b, 1): q, d[j] = d[j], min(d[j] + 1, d[j - 1] + 1, q + (x != y))
    return d[-1] / max(1, len(a))
def marcas():
    """[(ms, o quê)] que o app anotou (só a versão de teste anota)."""
    return [(int(m[1]), m[2].strip()) for m in re.finditer(r'I Voz\s*:\s*(\d+) (.*)', adb('logcat', '-d', '-s', 'Voz:I'))]
def recebidas(): return [str(r['input']) for r in hermes()]
def fase(): v = ver(); return next((f for f in ('Ouvindo', 'Pensando', 'Falando', 'Pausada', 'Sem conexão', 'Preciso do seu OK', 'Parei aqui') if re.search(r'\)\s+' + f + r'$', v, re.M)), '')
def em(f, s=20): return ate(lambda: fase() == f, s)
def chegou(n, s=25): return ate(lambda: len(recebidas()) >= n, s)
def zerar(): teste('zerar'); teste('ditado?zerar=1')
def entrar(quem=None):
    """Uma conversa nova, já por voz, com o reconhecedor decidido."""
    adb('logcat', '-c')
    adb('shell', f"am broadcast -n {PACOTE}/app.minhavida.Digitar --es reconhecedor '{RECONHECEDOR}'")
    if tem('Sair da conversa por voz'): tocar('Sair da conversa por voz'); quieta()
    ir('RAMI|nova'); r = tocar('Conversar por voz') and em('Ouvindo'); ate(lambda: any(o.startswith('português: ') for _, o in marcas()), 25)
    if quem: tocar(quem); quieta(300)
    return r
def sair(): tem('Sair da conversa por voz') and tocar('Sair da conversa por voz'); quieta()
def medir(**k): open(os.path.expanduser('~/Android/filas/voz-medidas.jsonl'), 'a').write(json.dumps(dict(quando=datetime.datetime.now().isoformat(timespec='seconds'), **k), ensure_ascii=False) + '\n')
PAPO = ['Oi Rami, tudo bem?', 'O que eu tenho para fazer hoje?', 'Cria uma tarefa para amanhã: ligar para o dentista.', 'Quanto eu gastei no mercado este mês?', 'Me lembra de levar a carteirinha do plano.', 'Está bom, obrigado, até mais.']

def gravando():
    """O Android diz que este app está com o microfone aberto agora."""
    return 'running' in adb('shell', 'appops', 'get', PACOTE, 'RECORD_AUDIO')
adb('emu', 'gsm', 'cancel', '5551234') # uma rodada morta no meio deixa a ligação tocando, e o Android nega o som

@bloco
def preparar():
    abrir(limpo=True); ir('RAMI|'); foto('00-botao'); ok('o botão está na conversa', tem('Conversar por voz')); ok('abre ouvindo', entrar('Celular'))
    if tem('Falta baixar'): tocar('Baixar o português'); tocar('Download', 15); time.sleep(2); reabrir(); tem('Continuar a conversa') and tocar('Continuar a conversa'); ate(lambda: not tem('português'), 240)
    time.sleep(2); ok('o português do celular está pronto', not tem('português'), ver()[-400:]); sair()
def papo(quem):
    zerar(); adb('logcat', '-c'); ok(f'{quem}: começa com um toque', entrar(quem)); l = []; reais = []; time.sleep(1.5)
    for i, t in enumerate(PAPO):
        parou = falar(t); chegou_ = chegou(i + 1); d = recebidas()[-1] if chegou_ else ''; e = erro(t, d); l.append(e); print(f'      disse «{t}»  chegou «{d}»  {e:.0%}', flush=True)
        if not chegou_: ok(f'{quem}: a fala {i + 1} chega', False, fase()); return
        i == 1 and (ate(lambda: fase() in ('Falando',), 12), foto(f'10-{quem}-falando')); ok(f'{quem}: vez {i + 1}, responde e volta a ouvir sozinha', ate(lambda: any('voz' == m for _, m in marcas()[-12:]), 15) and em('Ouvindo', 25)); v = SOM.primeira_voz(parou + .5); reais.append(round((v - parou) * 1000) if v else None); time.sleep(.8)
    ok(f'{quem}: {len(PAPO)} idas e voltas, uma mensagem para cada fala', len(recebidas()) == len(PAPO), recebidas()); ok(f'{quem}: entende a maior parte das palavras', sum(l) / len(l) < .3, l)
    m = marcas(); vezes = []; at = {}; parou_ = 0
    for t, o in m:
        if o.startswith('fim da vez'): at = {'fim': t, 'espera': int(re.search(r'(\d+) ms', o)[1]), 'parou': parou_}
        elif o == 'fala acabou': parou_ = t
        elif o in ('texto pronto', 'enviado', 'primeira frase', 'voz') and 'fim' in at: at.setdefault(o, t)
        if o == 'voz' and 'fim' in at: vezes.append(at); at = {}
    print('      da última palavra dele à voz dela (ms, pelo relógio do aparelho):', [v['voz'] - v['parou'] for v in vezes if v['parou']])
    for v in vezes: print('      espera {espera} ms; texto {a}; enviado {b}; primeira frase {c}; voz {d}'.format(espera=v['espera'], **{k: v.get(n, v['fim']) - v['fim'] for k, n in zip('abcd', ('texto pronto', 'enviado', 'primeira frase', 'voz'))}), flush=True)
    print('      do fim da fala dele à voz dela, ouvido na caixa de som (ms):', reais); medir(o='tempos', quem=quem, vezes=vezes, erro=l, reais=reais); sair()
@bloco
def celular(): papo('Celular')
@bloco
def notebook(): papo('Notebook')
@bloco
def eco():
    """O que ela fala volta pelo microfone, como no viva-voz: nada disso pode virar mensagem."""
    zerar(); entrar('Celular'); time.sleep(1); t = time.time()
    try: falar('Oi Rami, tudo bem com você hoje?'); SOM.eco = True; ok('chega', chegou(1)); ok('ela fala', em('Falando', 15)); ok('e volta a ouvir', em('Ouvindo', 25)); time.sleep(6); ok('a voz dela saiu mesmo', SOM.primeira_voz(t)); ok('ela não se ouviu', len(recebidas()) == 1 and fase() == 'Ouvindo', (recebidas(), fase()))
    finally: SOM.eco = False
    sair()
@bloco
def pausa_longa():
    """Parou para pensar 2,8 s no meio da frase. Se a primeira parte já parecia inteira, ela pode ter ido: a continuação vai para a mesma resposta."""
    for t in ('Quero comprar café e {2.8} também açúcar para o fim de semana.', 'Quero comprar café {2.8} e também açúcar para o fim de semana.', 'Me lembra de {3} pagar o condomínio na segunda.'):
        zerar(); teste('demora?ms=9000'); entrar('Celular'); time.sleep(1); falar(t); chegou(1); time.sleep(5); r = recebidas(); x = simples(' '.join(r + [o for h in hermes() for o in h['orientacoes']])); fim_ = simples(t)[-1]
        ok(f'«{t}»: nada se perde, e é uma pergunta só', len(r) == 1 and fim_ in x, (r, hermes()[-1]['orientacoes'])); print('      foi:', r, '+', hermes()[-1]['orientacoes'], flush=True); em('Ouvindo', 25); sair()
@bloco
def mandar_e_apagar():
    COMPRIDA = 'Isto aqui não era para mandar porque eu ainda estou pensando em outra coisa bem diferente, e quero apagar tudo antes de continuar a conversa, então vou falando sem parar por um bom tempo para dar tempo de tocar no botão com calma, e'
    zerar(); entrar('Celular'); time.sleep(1); f = falar(COMPRIDA, junto=True); ok('dá para apagar no meio da fala', tocar('Apagar o que você disse', 14)); foto('20-apagou'); f(); m = [o for _, o in marcas()]; ok('as palavras aparecem enquanto ele fala', 'primeiras palavras' in m and m.index('primeiras palavras') < m.index('fala acabou'), m); time.sleep(7); ok('apagar esquece', not recebidas(), recebidas())
    adb('logcat', '-c'); falar('Cria uma tarefa para amanhã de manhã bem cedo, e outra para depois do almoço, e mais uma para a noite, antes de dormir, para eu não esquecer do remédio, e também uma para domingo, porque nesse dia eu costumo esquecer de tudo', junto=True); tocar('Mandar agora', 14); ok('mandar no meio da fala não espera o fim', chegou(1, 8) and not any(o == 'fala acabou' for _, o in marcas()), marcas()[-6:]); print('     ', recebidas()); em('Ouvindo', 25); sair()
@bloco
def calar():
    zerar(); entrar('Celular'); time.sleep(1); falar('Responde lento, por favor.'); ok('chega', chegou(1), recebidas()); ok('fala antes de a resposta acabar', em('Falando', 12) and hermes()[-1]['status'] == 'running', (fase(), hermes()[-1].get('status'))); time.sleep(2); foto('30-falando'); t = time.time(); tocar('Calar a Rami'); ok('um toque cala e volta a ouvir', em('Ouvindo', 5)); c = time.time() + .5; time.sleep(3.5); ok('silêncio na caixa de som', not SOM.primeira_voz(c), [p for _, p in SOM.picos(c) if p > 700][:20]); ok('e antes ela falava', SOM.primeira_voz(t - 2))
    falar('Que dia é hoje?'); ok('a fala seguinte entra na mesma sessão', ate(lambda: any('dia' in str(x) for x in hermes()[-1]['orientacoes'] + recebidas()[1:]), 20), hermes()[-1]); teste('apressar'); sossegado(); sair(); ok('a resposta inteira ficou por escrito', ate(lambda: tem('Linha 60 de 60'), 15))
@bloco
def rede_cai():
    zerar(); entrar('Celular'); time.sleep(1); cair(); falar('Anota isso aí: comprar pão na volta.'); ok('sem rede: avisa e guarda', em('Sem conexão', 15) and tem('volta'), ver()[-600:]); foto('40-sem-rede'); levantar(); ok('voltou: manda', chegou(1, 30)); time.sleep(5); ok('uma vez só', len(recebidas()) == 1, recebidas()); em('Ouvindo', 25); sair()
    zerar(); entrar('Notebook'); time.sleep(1); cair(); falar('Agora com o notebook fora do ar.'); em('Sem conexão', 40); ok('notebook fora: avisa', fase() == 'Sem conexão', fase()); time.sleep(3); levantar(); ok('a fala de quando estava sem rede chega', chegou(1, 40)); time.sleep(4); r = recebidas(); ok('uma vez só', len(r) == 1 and erro('Agora com o notebook fora do ar', r[0]) < .5, r); em('Ouvindo', 25); sair()
@bloco
def aprovacao():
    zerar(); entrar('Celular'); time.sleep(1); falar('Quero aprovar a limpeza da pasta.'); ok('o pedido aparece na tela da voz', ate(lambda: tem('APROVAR.DLG'), 20), recebidas()); em('Preciso do seu OK', 15); foto('50-pedido'); tocar('Aprovar'); ok('aprovado dali mesmo', ate(lambda: decisoes() == ['once'], 10), decisoes()); ok('e a conversa segue', em('Ouvindo', 30)); sair()
@bloco
def interrupcoes():
    zerar(); entrar('Celular'); time.sleep(1); falar('Eu queria te contar uma coisa que aconteceu ontem na faculdade, depois da aula de inferência, quando a gente foi conversar com o professor sobre a prova da semana passada, que', junto=True); ate(lambda: any('começou a falar' in o for _, o in marcas()), 8); time.sleep(2.5); adb('emu', 'gsm', 'call', '5551234'); ok('ligação: pausa', ate(lambda: not gravando(), 10)); time.sleep(1); adb('emu', 'gsm', 'cancel', '5551234'); time.sleep(1); reabrir(); ok('pausada, com o que ele disse guardado', em('Pausada', 8) and 'contar' in ver(), (fase(), ver()[-500:])); foto('60-ligacao')
    tocar('Continuar a conversa'); em('Ouvindo'); time.sleep(.6); falar('e o resultado foi muito bom.'); ok('continua a mesma fala', chegou(1) and 'contar' in recebidas()[0] and 'resultado' in recebidas()[0], recebidas()); em('Ouvindo', 25)
    adb('shell', 'su', '0', 'am', 'broadcast', '-a', 'android.media.AUDIO_BECOMING_NOISY'); ok('fone tirado: pausa', em('Pausada', 8) and tem('fone'), fase()); foto('61-fone'); tocar('Continuar a conversa'); em('Ouvindo'); casa(); ok('fora do app o microfone fecha', ate(lambda: not gravando(), 6)); reabrir(); ok('na volta está pausada', em('Pausada', 8)); sair(); ok('sair volta à conversa', tem('Conversar por voz') and not gravando()); emu('tecla', 'voltar')
@bloco
def sem_microfone():
    sair(); adb('shell', 'pm', 'revoke', PACOTE, 'android.permission.RECORD_AUDIO'); reabrir(); ir('RAMI|nova'); tocar('Conversar por voz'); ok('pede a permissão', ate(lambda: 'permission' in foco().lower(), 10), foco()); tocar("Don't allow") or tocar('Don’t allow'); ok('recusada, diz onde liberar', espera('Sem permissão', 8)); foto('70-sem-permissao'); ok('e não abre a voz', not tem('Sair da conversa por voz')); adb('shell', 'pm', 'grant', PACOTE, 'android.permission.RECORD_AUDIO'); reabrir()
@bloco
def gasto():
    """Tempo de processador do notebook em cada modo, medido no próprio processo: não depende de quanto os outros programas usam. Só quando pedido pelo nome."""
    if 'gasto' not in os.environ.get('MV_SO', ''): return
    motor = lambda: int(subprocess.run(['systemctl', '--user', 'show', 'minha-vida-ditado', '-p', 'MainPID', '--value'], capture_output=True, text=True).stdout or 0); node = int(subprocess.run(['pgrep', '-of', 'servidor-teste.mjs'], capture_output=True, text=True).stdout.split()[0])
    def cpu(p):
        try: c = open(f'/proc/{p}/stat').read().rsplit(')', 1)[1].split(); return (int(c[11]) + int(c[12])) / os.sysconf('SC_CLK_TCK')
        except OSError: return 0
    def medida(nome, quem, f):
        m = motor(); a, b, t = cpu(m), cpu(node), time.time(); f(); t = time.time() - t; r = dict(reconhecedor=round((cpu(m) - a) / t, 2) if m == motor() else None, servidor=round((cpu(node) - b) / t, 3), segundos=round(t)); print(f'      {quem}, {nome}: {r}', flush=True); medir(o='gasto', quem=quem, estado=nome, **r)
    fala = 'Eu estava pensando na rotina da semana que vem, porque na segunda tem prova, na terça tem reunião com o professor, e na quarta eu preciso entregar o relatório, então queria deixar tudo combinado agora, para não esquecer de nada, e também separar um tempo para jogar um pouco no sábado, porque ninguém é de ferro, e eu ando trabalhando demais, e'
    for quem in ('Celular', 'Notebook'):
        zerar(); entrar(quem); time.sleep(4); medida('em silêncio', quem, lambda: time.sleep(20)); medida('ele falando', quem, lambda: falar(fala)); tocar('Apagar o que você disse'); time.sleep(4); falar('Responde bem lento, por favor.'); em('Falando', 20); medida('ela falando', quem, lambda: time.sleep(20)); ok(f'{quem}: ela falou o tempo todo', fase() == 'Falando', fase()); tocar('Calar a Rami'); teste('parar'); sair(); sossegado()
@bloco
def pontas():
    """Quanto o reconhecedor do celular erra com mais ou menos silêncio antes e depois da fala. Mede, não reprova."""
    if 'pontas' not in os.environ.get('MV_SO', ''): return
    frases = PAPO + ['Anota isso aí: comprar pão na volta.', 'Qual é a previsão do tempo para sábado?', 'Abre um agente para arrumar a tela de finanças.', 'Marca uma reunião com o professor na quinta às dez.', 'Paguei trinta e dois reais no almoço.', 'Troca o botão azul por um rosa.', 'Quantas horas eu estudei esta semana?', 'Pode publicar a versão nova do aplicativo.']
    entrar('Celular'); time.sleep(2); sair()
    for a, d in ((0, 500), (400, 500), (1000, 500)):
        l = []
        for voz in ('faber', 'dii'):
            for t in frases:
                w = wav(t, voz); n = os.path.basename(w); falar_ = n in adb('shell', 'run-as', PACOTE, 'ls', 'files')
                if not falar_: adb('push', w, '/data/local/tmp/' + n); adb('shell', f"run-as {PACOTE} sh -c 'cp /data/local/tmp/{n} files/'")
                adb('logcat', '-c'); adb('shell', f'am broadcast -n {PACOTE}/app.minhavida.Digitar --es provar {n} --ei antes {a} --ei depois {d}')
                r = ate(lambda: re.search(r'prova \S+ \d+ \d+: ?(.*)', adb('logcat', '-d', '-s', 'Voz:I')), 20); l.append((erro(t, r[1]) if r else 1, t, r and r[1]))
        print(f'      {a} ms antes, {d} depois: {sum(x[0] for x in l) / len(l):.0%} de palavras erradas', flush=True); medir(o='pontas', antes=a, depois=d, erro=[x[0] for x in l], texto=[x[2] for x in l])
fim()
