"""O app novo inteiro, com todas as áreas juntas: o que nenhum roteiro de área vê sozinho. MV_SO=pedaço,pedaço roda só esses.
  MV_APK=.../novo-prova.apk ferramentas/bancada.sh usar python3 ferramentas/roteiros/novo_inteiro.py
fotos: cada tela, claro e escuro, letra normal e grande (para olhar, e para o leitor não achar nada fora da tela); vaivem: ida e volta entre áreas; semrede: mexer em todas sem rede, matar o app e conferir no servidor;
avisos: lembrete, compromisso e VR pelo Google de verdade até a barra do Android, e o toque; tirado: o Android tira o app da memória em cada área."""
import datetime as dt, random
# fluidez: trocar de área pelo menu, quadro a quadro
from novo_comum import *
from financas_cena import semeia, itens, put
SO = [x for x in os.environ.get('MV_SO', '').split(',') if x]; L, A = tamanho(); HOJE = dt.date.today()
def ate(f, s=12):
    fim_ = time.time() + s
    while True:
        v = f()
        if v or time.time() > fim_: return v
        time.sleep(.25)
def topo_de(area): return {'chat': 'Fale com a Rami', 'agenda': r'(Segunda|Terça|Quarta|Quinta|Sexta|Sábado|Domingo), \\d+$', 'financas': 'Custo de vida', 'notas': 'Notas', 'controle': 'Controle'}[area]
def ve(p, s=8): return ate(lambda: next((x for x in textos() if x and re.search(p, x, re.I)), None), s)
def menu(): toca('Menu'); time.sleep(.6)
def foco(): return adb('shell', 'dumpsys', 'window').split('mCurrentFocus=')[-1].split('\n')[0]
def teclado(): return 'mInputShown=true' in adb('shell', 'dumpsys', 'input_method')
def quedas(onde):
    r = subprocess.run([sys.executable, os.path.join(AQUI, '../emu.py'), 'erros'], capture_output=True, text=True); r.returncode and ok(False, f'queda em {onde}: ' + r.stdout.strip()[:400])
def cena():
    teste('zerar'); semeia(); d = http('GET', '/api/docs')['docs'].get('notes', {}); agora = int(time.time() * 1000)
    put('notes', {'items': [{'id': 'nviagem', 'title': 'Viagem em fevereiro', 'body': 'Ir na quinta à noite.\n\n## Levar\n- [x] Capa de chuva\n- [ ] Tênis velho\n- [ ] Protetor\n\n**Barco** sai às 10h.', 'up': agora, 'created': agora}] + (d.get('items') or []), 'groups': d.get('groups') or [], 'at': agora})
BLOCOS = []
def bloco(f): BLOCOS.append(f); return f

TELAS = [('chat', 'chat/inicio', {}), ('conversas', 'chat/conversas', {}), ('agentes', 'chat/agentes', {}), ('planos', 'chat/planos', {}), ('ajustes', 'chat/ajustes', {}), ('busca', 'chat/busca', {}), ('agenda', 'agenda/inicio', {}), ('fin', 'financas/inicio', {}), ('fin-futuro', 'financas/inicio', {'aba': 'futuro'}),
    ('fin-vr', 'financas/inicio', {'aba': 'vr'}), ('fin-lanc', 'financas/lancamentos', {}), ('fin-banco', 'financas/banco', {}), ('fin-repete', 'financas/repete', {}), ('notas', 'notas/inicio', {}), ('nota', 'notas/nota', {'id': 'nviagem'}), ('controle', 'controle/geral', {}), ('ct-modelos', 'controle/modelos', {}), ('ct-perm', 'controle/permissoes', {}), ('ct-saude', 'controle/saude', {})]
@bloco
def fotos():
    cena(); abrir_app(limpo=True); so = [x for x in os.environ.get('MV_TELAS', '').split(',') if x]
    for escuro in (False, True):
        for letra in (1.0, 1.3):
            adb('shell', 'cmd', 'uimode', 'night', 'yes' if escuro else 'no'); adb('shell', 'settings', 'put', 'system', 'font_scale', str(letra)); time.sleep(1.5); m = f"{'e' if escuro else 'c'}{'g' if letra > 1 else 'n'}"; adb('shell', 'am', 'force-stop', PAC); emu.iniciar(); espera('Menu', 12) # a aba de Finanças é lembrada enquanto o app vive
            for n, t, p in TELAS:
                if so and n not in so: continue
                ir_para(t, **p); time.sleep(1.1); foto(f'{m}-{n}')
                fora = [(e['t'] or e['d'], e['b']) for e in tela() if (e['t'] or e['d']) and (e['b'][0] < -2 or e['b'][2] > L + 2) and e['b'][2] - e['b'][0] > 4 and e['b'][1] < A]
                ok(not fora, f'{m} {n}: nada passa da beirada {fora[:3]}')
            if not so: ir_para('chat/inicio'); menu(); foto(f'{m}-menu'); voltar()
    adb('shell', 'cmd', 'uimode', 'night', 'no'); adb('shell', 'settings', 'put', 'system', 'font_scale', '1.0')

class Quadros:
    """Lê os quadros enquanto a ação corre: o Android só guarda os últimos 120."""
    def __enter__(self): self.q = {}; self.vivo = True; adb('shell', 'dumpsys', 'gfxinfo', PAC, 'reset'); self.t = __import__("threading").Thread(target=self.gira); self.t.start(); return self
    def gira(self):
        while self.vivo: self.le(); time.sleep(.7)
    def le(self):
        for bloco in adb('shell', 'dumpsys', 'gfxinfo', PAC, 'framestats').split('---PROFILEDATA---')[1::2]:
            l = [x for x in bloco.strip().splitlines() if x]; nomes = l[0].rstrip(',').split(',')
            for x in l[1:]:
                v = dict(zip(nomes, map(int, x.rstrip(',').split(','))))
                if v.get('FrameCompleted', 0) > 0: self.q[v['IntendedVsync']] = v
    def __exit__(self, *a): time.sleep(.3); self.vivo = False; self.t.join(); self.le()
    def conta(self):
        v = list(self.q.values())
        if len(v) < 5: return {'quadros': len(v)}
        tr = sorted((x['SyncQueued'] - x['HandleInputStart']) / 1e6 for x in v); p = lambda q: round(tr[min(len(tr) - 1, int(len(tr) * q))], 1)
        return {'quadros': len(v), 'p50': p(.5), 'p90': p(.9), 'p99': p(.99), 'pior': round(tr[-1], 1), 'acima_16': sum(t > 16.7 for t in tr), 'acima_33': sum(t > 33.4 for t in tr)}
@bloco
def fluidez():
    """Trocar de área pelo menu, do toque até a tela parada: a primeira vez em cada uma (a que monta tudo) e a segunda. Só vale na versão encolhida."""
    cena(); adb('uninstall', PAC, ok=False); abrir_app(limpo=True); time.sleep(3)
    for volta in ('primeira vez', 'segunda vez'):
        for a, sinal in (('Agenda', 'Abrir o mês'), ('Finanças', 'Teto do custo de vida'), ('Notas', 'Viagem em fevereiro'), ('Controle', 'Modelos'), ('Nova conversa', 'Fale com a Rami')):
            toca('Menu'); time.sleep(.9)
            with Quadros() as q: toca(a); time.sleep(1.1)
            r = q.conta(); print(f'  {volta}, {a:<14}', r, flush=True); ok(ve(sinal) and r.get('acima_33', 0) <= (4 if volta == 'primeira vez' else 1), f'{volta}, {a}: a troca corre lisa')

@bloco
def vaivem():
    """Sair no meio e voltar: o rascunho, a rolagem e o dia ficam; trinta trocas seguidas não derrubam nem incham."""
    cena(); abrir_app(limpo=True); toca('Fale com a Rami'); ate(teclado, 6); escreve('rascunho que fica'); time.sleep(.4)
    for a, sinal in (('Agenda', 'Abrir o mês'), ('Finanças', 'Teto do custo de vida'), ('Notas', 'Viagem em fevereiro'), ('Agentes', 'Quadro')):
        menu(); toca(a); ok(espera(sinal, 8), f'o menu abre {a}'); time.sleep(.5); ok(not teclado(), f'e {a} abre sem o teclado')
    menu(); toca('Controle'); ok(ve('Modelos'), 'o menu abre o Controle'); menu(); toca('Nova conversa'); ok(ve('rascunho que fica'), 'o rascunho do chat continua lá depois de passar por todas'); foto('v-rascunho')
    menu(); toca('Notas'); toca('Viagem em fevereiro'); ok(ve('Capa de chuva'), 'a nota abre'); voltar(); ok(espera('Viagem em fevereiro'), 'o voltar volta para a lista'); voltar(); time.sleep(.8); print('voltar na raiz de Notas:', foco()); foto('v-raiz')
    PAC in foco() or emu.iniciar(); espera('Menu', 10); mem = lambda: int(re.search(r'TOTAL PSS:\s+(\d+)', adb('shell', 'dumpsys', 'meminfo', PAC))[1]); antes = None; random.seed(7)
    for i in range(36):
        t, p = random.choice([(t, p) for _, t, p in TELAS]); ir_para(t, **p); time.sleep(.15)
        if i == 8: antes = mem()
    time.sleep(2); depois = mem(); ok(depois < antes * 1.6, f'trinta e seis trocas não incham o app: {antes // 1024} MB na oitava, {depois // 1024} MB no fim'); quedas('trocas'); ir_para('chat/inicio'); ok(espera('Fale com a Rami'), 'e ele continua respondendo')

@bloco
def tirado():
    """O Android tira o app da memória enquanto ele está em outra coisa: volta na mesma tela, em cada área."""
    cena(); abrir_app(limpo=True)
    for n, t, p, sinal in (('Agenda', 'agenda/inicio', {}, 'Abrir o mês'), ('Finanças, VR', 'financas/inicio', {'aba': 'vr'}, 'Restam|Resta|VR de'), ('uma nota', 'notas/nota', {'id': 'nviagem'}, 'Capa de chuva'), ('Controle', 'controle/modelos', {}, 'Modelo')):
        ir_para(t, **p); ok(ve(sinal), f'{n} abre'); time.sleep(.6); adb('shell', 'input', 'keyevent', '3'); time.sleep(1.2)
        ok(ate(lambda: adb('shell', f'am kill {PAC}; sleep .2; pidof {PAC}; true').strip() == '', 14), f'{n}: o Android tirou da memória'); emu.iniciar(); ok(ve(sinal, 12), f'{n}: volta no mesmo lugar'); foto('t-' + re.sub(r'\W+', '-', n))

@bloco
def semrede():
    """Tudo sem rede, o app morto no meio, e a rede de volta: o servidor fica com o que ele fez, uma vez só."""
    cena(); abrir_app(limpo=True)
    for t, p, s in (('agenda/inicio', {}, 'Abrir o mês'), ('financas/inicio', {}, 'Teto do custo'), ('notas/inicio', {}, 'Viagem'), ('controle/geral', {}, 'Modelos')): ir_para(t, **p); ve(s, 12)
    time.sleep(2); teste('cair?ms=900000')
    for t, p, s in (('agenda/inicio', {}, 'Aula de desenho'), ('financas/inicio', {'aba': 'custo'}, 'Teto do custo'), ('financas/inicio', {'aba': 'vr'}, 'VR'), ('notas/nota', {'id': 'nviagem'}, 'Capa de chuva'), ('chat/conversas', {}, 'Conversas')):
        ir_para(t, **p); ok(ve(s), f'sem rede, {t} mostra o que tinha'); foto('s-' + t.replace('/', '-'))
    ir_para('controle/geral'); time.sleep(1); foto('s-controle'); ok(not ve('undefined|null|Exception', 1), 'sem rede, o Controle não mostra lixo')
    ir_para('agenda/inicio'); e = [x for x in tela() if x['campo']][-1]; toca_em((e['b'][0] + e['b'][2]) / 2, (e['b'][1] + e['b'][3]) / 2); ate(teclado, 6); escreve('trocar a lâmpada'); time.sleep(.5); toca('Marcar'); time.sleep(.6)
    ir_para('financas/inicio', aba='custo'); time.sleep(.6); e = [x for x in tela() if x['campo']][-1]; toca_em((e['b'][0] + e['b'][2]) / 2, (e['b'][1] + e['b'][3]) / 2); ate(teclado, 6); escreve('padaria 12,50'); time.sleep(.6); toca('Enviar'); time.sleep(.8); foto('s-gasto')
    ir_para('notas/inicio'); time.sleep(.5); e = [x for x in tela() if x['campo']][-1]; toca_em((e['b'][0] + e['b'][2]) / 2, (e['b'][1] + e['b'][3]) / 2); ate(teclado, 6); escreve('ideia sem rede'); time.sleep(.5); foto('s-nota'); toca('Guardar'); time.sleep(.8)
    time.sleep(1); adb('shell', 'am', 'force-stop', PAC); time.sleep(.5); emu.iniciar(); time.sleep(2); ir_para('agenda/inicio'); ok(ve('[Tt]rocar a lâmpada'), 'morto e reaberto sem rede, o lembrete continua lá')
    teste('cair?ms=0')
    ok(ate(lambda: len([x for x in itens('lembretes') if 'lâmpada' in x['title'].lower()]) == 1, 40), 'com a rede de volta: o lembrete chega, uma vez'); ok(ate(lambda: len([x for x in itens('tx') if 'padaria' in x['desc'].lower() and x['amount'] == 12.5]) + len([x for x in itens('vr') if 'padaria' in x.get('desc', '').lower() and x['valor'] == 12.5]) == 1, 30), 'o gasto chega, uma vez (no VR ou no salário, conforme a aba)'); ok(ate(lambda: len([x for x in itens('notes') if 'ideia sem rede' in (x.get('title', '') + x.get('body', '')).lower()]) == 1, 30), 'a nota chega, uma vez')

@bloco
def avisos():
    """Do servidor, pelo Google, até a barra do Android com o app fechado: lembrete, compromisso só do app e VR. O toque abre o lugar certo."""
    cena(); abrir_app(limpo=True); teste('avisos?v=1'); ir_para('chat/ajustes'); time.sleep(.8); toca('Avisos'); ok(ate(lambda: 'permission' in foco().lower(), 8), 'ligar os avisos pede a permissão ao Android'); time.sleep(.6)
    for _ in range(4): # a janela é do Android, e engole o toque que chega com ela ainda abrindo
        toca('Allow') if achar('Allow') else toca('Permitir')
        if ate(lambda: 'permission' not in foco().lower(), 3): break
    r = ate(lambda: teste('push').get('versoes'), 60); ok(r and r == [3], f'permitido, o aparelho se registra na versão que recebe lembrete e VR ({r})'); foto('w-ajustes')
    adb('shell', 'input', 'keyevent', '3'); time.sleep(1.5); agora = dt.datetime.now(); m = agora - dt.timedelta(minutes=1); antes = int((agora - dt.timedelta(minutes=30)).timestamp() * 1000)
    put('lembretes', {'items': [{'id': 'lx1', 'title': 'Regar as plantas', 'date': str(m.date()), 'time': m.strftime('%H:%M'), 'criado': antes}], 'at': int(time.time() * 1000)})
    vr = itens('vr'); ini = next(x['inicio'] for x in vr if x['id'] == 'ajustes'); d0 = dt.date.fromisoformat(ini); dias = (HOJE - d0).days
    nota = lambda: re.findall(r'tag=(app-\S+)', adb('shell', 'dumpsys', 'notification', '--noredact'))
    ok(ate(lambda: [x for x in nota() if x.startswith('app-lem-lx1')], 90), 'o lembrete chega à barra do Android, com o app fora da tela'); adb('shell', 'cmd', 'statusbar', 'expand-notifications'); time.sleep(1.5); foto('w-barra')
    toca('Regar as plantas'); ok(ate(lambda: PAC in foco(), 10) and espera('Abrir o mês', 10), 'o toque abre a Agenda'); ok(ve('Regar as plantas'), 'no dia do lembrete'); foto('w-agenda'); adb('shell', 'input', 'keyevent', '3')
    h = agora.hour
    if dias >= 7 and 8 <= h < 22:
        put('vr', {'items': [x for x in vr if x['id'] == 'ajustes'] + [{'id': f'g{k}', 'dia': str(d0 + dt.timedelta(k)), 'desc': 'Almoço', 'valor': 1750 / dias, 'origem': 'app'} for k in range(dias)], 'at': int(time.time() * 1000)})
        ok(ate(lambda: [x for x in nota() if x.startswith('app-vr-')], 90), 'o VR que não chega à recarga avisa'); adb('shell', 'cmd', 'statusbar', 'expand-notifications'); time.sleep(1.5); foto('w-vr'); toca('VR'); ok(ate(lambda: PAC in foco(), 10) and ve('VR de', 10), 'e o toque abre o VR'); foto('w-vr-aberto')
    else: print('VR não testado agora: fora do horário ou ciclo com menos de 7 dias')
    teste('avisos?v=0')

for f in BLOCOS:
    if SO and f.__name__ not in SO: continue
    print('==', f.__name__, flush=True)
    try: f()
    except Exception as e: import traceback; traceback.print_exc(); ok(False, f'{f.__name__} parou: {e}')
    quedas(f.__name__)
teste('cair?ms=0'); fim()
