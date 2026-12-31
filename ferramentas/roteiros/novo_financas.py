"""Finanças do app novo no emulador: os gestos, o que cada um grava no servidor de teste, sem rede e depois de reabrir.
  ferramentas/bancada.sh usar python3 ferramentas/roteiros/novo_financas.py      MV_SO=custo,futuro,vr,detalhes,semrede,primeira,abas escolhe os pedaços
Dados inventados (financas_cena.py)."""
import datetime as dt, os, re, time
from novo_comum import *
from financas_cena import *
SO = [x for x in os.environ.get('MV_SO', '').split(',') if x]
def quer(n): v = not SO or n in SO; v and print('==', n, flush=True); return v

def grava(f, frase, s=12):
    """Espera o servidor ter o dado."""
    fim = time.time() + s; r = None
    while time.time() < fim:
        try: r = f()
        except Exception as e: r = None; erro = e
        if r: break
        time.sleep(.25)
    ok(r, frase); return r
def pega(p):
    """Rola até o texto que casa e toca nele."""
    for _ in range(10):
        t = next((x for x in textos() if x and re.search(p, x)), None); e = achar(t) if t else None
        if e and e['b'][3] < A * .82: return toca(t)
        arrasta(L * .5, A * .7, L * .5, A * .45, 350); time.sleep(.5)
    ok(False, f'achar «{p}» para tocar'); return False
def meio(e): b = e['b']; return (b[0] + b[2]) / 2, (b[1] + b[3]) / 2
def tem(p, s=8):
    """Algum texto da tela que case com a expressão."""
    fim = time.time() + s
    while time.time() < fim:
        for x in textos():
            if x and re.search(p, x): return x
        time.sleep(.15)
def teclado(): return 'mInputShown=true' in adb('shell', 'dumpsys', 'input_method')
def sem_teclado():
    if teclado(): voltar(); time.sleep(.5)
def topo(): arrasta(L / 2, A * .35, L / 2, A * .8, 180); time.sleep(.5)
def desce(txt, n=8):
    for _ in range(n):
        e = achar(txt)
        if e and e['b'][3] < A * .82: return e
        arrasta(L * .5, A * .7, L * .5, A * .42, 350); time.sleep(.5)
    return achar(txt)
teste('zerar'); semeia(); abrir_app('financas/inicio', limpo=True); L, A = tamanho()
ok(tem(r'^Passa [\d.]+ do teto$', 20), 'abre no custo de vida e diz quanto passa'); time.sleep(1); foto('fin-custo')

if quer('custo'):
    x, y = meio(espera('Teto do custo de vida')); arrasta(x, y, x, y + d(40), 700); t = grava(lambda: aj('teto'), 'arrastar o teto grava'); ok(t and t % 50 == 0 and t < 3000, f'o teto encaixa de 50 em 50 ({t})'); foto('fin-teto')
    toca('Teto do custo de vida'); ok(espera('Teto por mês'), 'tocar no teto abre para digitar'); toca('3.000'); grava(lambda: aj('teto') == 3000, 'o valor escolhido na folha grava')
    n = tem(r'^Passa'); toca('Fazer caber'); ok(espera('Guardar plano'), 'a caixa vira a barra do resultado'); time.sleep(.6); e = espera('Transporte'); b = e['b']; xm = L * .75; arrasta(xm, (b[1] + b[3]) / 2, xm - d(70), (b[1] + b[3]) / 2, 600); ok(tem(r'em 10 anos'), 'a barra diz o efeito em 10 anos'); foto('fin-simular')
    toca('Guardar plano'); p = grava(lambda: aj('plano'), 'guardar o plano grava'); ok(p and 0 <= p['Transporte'] < 480, f"o plano leva o valor da régua ({p and p.get('Transporte')})")
    toca('Fazer caber'); espera('Guardar plano'); voltar(); ok(espera('Fazer caber'), 'Voltar sai do simulador'); ok(aj('plano') == p, 'sair não mexe no plano')
    e = espera('Transporte'); toca('Transporte'); ok(espera('O que varia'), 'tocar na linha abre a categoria'); time.sleep(.5); foto('fin-categoria'); voltar(); ok(espera('Fazer caber'), 'Voltar fecha a categoria')

if quer('futuro'):
    toca('Futuro'); ok(tem(r'^Em 10 anos'), 'Futuro abre'); time.sleep(1); foto('fin-futuro')
    e = espera('Meta'); x, y = meio(e); arrasta(x, y, x, y + d(50), 700); m = grava(lambda: aj('meta'), 'arrastar a meta grava'); ok(m and m < 100000 and m % 1000 == 0, f'a meta encaixa em número redondo ({m})')
    e = espera('Guardar por mês'); r = [z for z in tela() if z['d'] == 'Guardar por mês'][-1]['b']; yy = r[3] - d(18); arrasta(L * .35, yy, L * .75, yy, 700); a = grava(lambda: aj('aporte'), 'a régua de guardar grava'); ok(a and a > 500, f'o valor é o de onde o dedo parou ({a})'); foto('fin-futuro-2')
    toca('Como está'); grava(lambda: aj('aporte') is None, 'voltar a "Como está" solta o valor escolhido'); voltar(); ok(espera('Fazer caber'), 'Voltar volta para o custo de vida')

if quer('vr'):
    toca('VR'); ok(tem(r'^Resta no VR de '), 'VR abre com o nome do ciclo'); time.sleep(1); foto('fin-vr'); n0 = len(itens('vr'))
    toca('32 no almoço'); escreve('32,50 no almoço'); ok(tem(r'^Almoço, hoje'), 'a prévia diz o que entendeu'); foto('fin-previa'); toca('Enviar'); grava(lambda: len(itens('vr')) == n0 + 1 and any(v.get('valor') == 32.5 for v in itens('vr')), 'o gasto escrito vai para o VR'); toca('Desfazer'); grava(lambda: len(itens('vr')) == n0, 'Desfazer tira')
    sem_teclado(); toca('Registrar'); ok(espera('Quanto foi no VR'), 'Registrar abre a folha'); time.sleep(.6); escreve('18,90'); sem_teclado(); toca('Padaria'); toca('Ontem'); foto('fin-registrar'); toca_em(*meio([q for q in tela() if 'Registrar' in (q['t'], q['d'])][-1]))
    r = grava(lambda: next((v for v in itens('vr') if v.get('valor') == 18.9), None), 'a folha registra'); ok(r and r['desc'] == 'Padaria' and r['dia'] == iso(HOJE - dt.timedelta(days=1)), 'com o nome e o dia escolhidos')
    toca('Acertar pelo saldo'); espera('Quanto o aplicativo do VR mostra?'); time.sleep(.6); escreve('300'); toca_em(*meio([q for q in tela() if 'Acertar' in (q['t'], q['d'])][-1])); s = grava(lambda: next((v for v in itens('vr') if v.get('acerto')), None), 'o acerto entra como não registrado'); ok(tem(r'^300$'), 'a tela mostra o saldo do aplicativo'); foto('fin-acertado')
    prox = ultimo_util(HOJE)[1]; pega(r'^Próxima recarga'); ok(espera('Só esta recarga'), 'a folha da data abre'); time.sleep(.4); pega(r'^A próxima, '); toca('Um dia antes'); toca('Guardar'); u = grava(lambda: (um('vr', 'ajustes') or {}).get('datas'), 'corrigir a data de uma recarga só'); ok((um('vr', 'ajustes') or {}).get('recarga') == 'util', f'a regra continua ({u})')
    pega(r'^Recarga de 1.800'); espera('Quando cai'); time.sleep(.4); toca('Dia fixo'); toca('Todo dia'); escreve('5'); sem_teclado(); toca('Guardar'); grava(lambda: (um('vr', 'ajustes') or {}).get('recarga') == 5, 'troca para dia fixo'); toca('Desfazer'); grava(lambda: (um('vr', 'ajustes') or {}).get('recarga') == 'util', 'Desfazer volta ao último dia útil')
    ir_para('financas/inicio', aba='vr')

if quer('detalhes'):
    ir_para('financas/inicio', aba='custo'); toca('Custo de vida'); espera('Fazer caber'); toca('Transporte'); espera('O que varia'); g = [t for t in itens('tx') if t['desc'].startswith('CORRIDA APP')][-1]; pega(r'^Corrida App'); espera('Como conta'); time.sleep(.4); toca('Foi uma vez'); foto('fin-lancamento'); toca('Guardar'); grava(lambda: any(t.get('nat') == 'e' for t in itens('tx')), 'mudar a natureza grava'); ok(tem(r'^Guardado|^Custo de vida foi de'), 'o aviso aparece'); ok(sum(t.get('nat') == 'e' for t in itens('tx')) == 1, 'e só aquele mudou'); toca('Desfazer'); grava(lambda: not any(t.get('nat') == 'e' for t in itens('tx')), 'Desfazer devolve a natureza')
    voltar(); ir_para('financas/repete'); espera('O que se repete'); pega(r'^Streaming de vídeo'); espera('Cancelei'); time.sleep(.4); toca('Cancelei'); grava(lambda: um('fixos', 'video') and not um('bills', 'video'), 'cancelar guarda a conta fora das do mês'); toca('Desfazer'); grava(lambda: um('bills', 'video') and not um('fixos', 'video'), 'Desfazer traz de volta')
    desce('Outro gasto que se repete'); toca('Outro gasto que se repete'); espera('Todo mês'); time.sleep(.5); toca('Nome'); escreve('Seguro'); toca('Valor'); escreve('240'); toca('Dia'); escreve('18'); sem_teclado(); toca('Uma vez por ano'); sem_teclado(); desce('Guardar', 5); toca('Guardar'); k = grava(lambda: next((x for x in itens('fixos') if x['name'] == 'Seguro'), None), 'a conta anual grava em fixos'); ok(k and k['cada'] == 'ano' and k['amount'] == 240, f'com o valor e o mês ({k and k.get("quando")})')
    n = len(itens('tx')); ir_para('financas/inicio', aba='custo'); espera('Fazer caber'); toca('Pergunte ou anote um gasto'); escreve('cinema 45 em dinheiro'); ok(tem(r'^Entra em Lazer|Entra em Lazer'), 'a prévia diz a categoria'); toca('Enviar'); grava(lambda: any(t['desc'] == 'Cinema' and t['amount'] == 45 and t['cat'] == 'Lazer' for t in itens('tx')), 'anotar pela caixa grava'); toca('Desfazer'); grava(lambda: len(itens('tx')) == n, 'Desfazer tira o lançamento'); sem_teclado()
    toca('Pergunte ou anote um gasto'); escreve('quanto foi de transporte este mes?'); toca('Enviar'); ok(espera('Abrir Transporte'), 'a pergunta responde na hora'); time.sleep(.8); foto('fin-resposta'); voltar(); time.sleep(.4)
    toca('Mais em Finanças'); toca('Esconder valores'); voltar(); ok(tem(r'^•••$'), 'esconder valores esconde'); foto('fin-escondido'); toca('Mais em Finanças'); toca('Esconder valores'); voltar()

if quer('semrede'):
    ir_para('financas/inicio', aba='vr'); ok(tem(r'^Resta no VR de '), 'VR à frente'); n0 = len(itens('vr')); teste('cair?ms=25000'); t0 = time.time(); toca('32 no almoço'); escreve('41,70 na padaria'); toca('Enviar'); ok(tem(r'^Padaria, 41,70'), 'sem rede, registra na hora'); adb('shell', 'am', 'force-stop', PAC); emu.iniciar(); time.sleep(2); ir_para('financas/inicio', aba='vr'); time.sleep(.8); ok(desce('41,70') is not None, 'fechado à força e reaberto ainda sem rede, o gasto está lá'); foto('fin-semrede'); time.sleep(max(0, 26 - (time.time() - t0)))
    grava(lambda: any(v.get('valor') == 41.7 for v in itens('vr')), 'quando a rede volta, chega ao servidor', 40); ok(len(itens('vr')) == n0 + 1, 'uma vez só')

if quer('primeira'):
    semeia(vr=[]); adb('shell', 'am', 'force-stop', PAC); emu.iniciar(); time.sleep(2); ir_para('financas/inicio', aba='vr'); ok(espera('Quanto cai de VR, e quando?', 20), 'conta sem regra pergunta quanto e quando'); ok(not any(x and 'ritmo' in x for x in textos()), 'e não mostra ritmo'); foto('fin-sem-regra'); toca('Último dia útil'); ok(espera('Recarga do VR'), 'sem o valor, ele pergunta em vez de supor'); time.sleep(.5); toca('Valor por mês'); escreve('900'); sem_teclado(); toca('Guardar'); grava(lambda: (um('vr', 'ajustes') or {}).get('recarga') == 'util' and um('vr', 'ajustes').get('valor') == 900, 'a regra grava, com o valor dele')
    ultimo = (HOJE.replace(day=28) + dt.timedelta(days=4)).replace(day=1) - dt.timedelta(days=1); util = ultimo - dt.timedelta(days=max(0, ultimo.weekday() - 4)) # a regra é "último dia útil": nesse dia o VR acabou de cair, e o app parte do valor cheio sem perguntar
    if HOJE == util: ok(tem(r'^900$') and not tem('Quanto tem no VR agora'), 'no dia da recarga, parte do valor cheio, sem perguntar o saldo'); foto('fin-primeiro')
    else:
        ok(espera('Quanto tem no VR agora?'), 'depois pede o saldo'); toca('Saldo do aplicativo do VR'); escreve('812,40'); foto('fin-primeiro'); toca('Começar com este saldo'); grava(lambda: (um('vr', 'ajustes') or {}).get('saldoEm') == iso(HOJE), 'o saldo conferido grava'); ok(tem(r'^812$'), 'a tela parte do saldo dele')
    semeia(tx=[], bills=[], fixos=[], vr=[]); adb('shell', 'am', 'force-stop', PAC); emu.iniciar(); time.sleep(2); ir_para('financas/inicio', aba='custo'); toca('Custo de vida'); ok(espera('Falta de onde ler.', 20), 'conta vazia diz o que falta'); foto('fin-vazio'); toca('Futuro'); time.sleep(.6); toca('Custo de vida'); semeia()

if quer('abas'):
    semeia(); adb('shell', 'settings', 'put', 'global', 'animator_duration_scale', '8'); adb('shell', 'am', 'force-stop', PAC); emu.iniciar(); time.sleep(3); ir_para('financas/inicio', aba='custo'); time.sleep(5)
    for alvo, n in (('Futuro', 'futuro'), ('Custo de vida', 'volta'), ('VR', 'vr')):
        e = achar(alvo)
        if not e: ok(False, f'achar a aba {alvo}'); continue
        toca_em(*meio(e))
        for k in range(4): foto(f'fin-aba-{n}-{k}')
        time.sleep(4)
    adb('shell', 'settings', 'put', 'global', 'animator_duration_scale', '1'); ok(tem(r'^Resta no VR'), 'depois das trocas, a aba certa fica')
fim()
