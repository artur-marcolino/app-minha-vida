"""A conversa comprimida na pausa, vista no celular. Precisa do Hermes da bancada e da cena no ar:
  MV_BANCADA=<pasta> node ferramentas/controle/prova-compressao.mjs --cena        diz "conversa <id>"
  MV_CONV=<id> MV_SERVIDOR=8799 ferramentas/bancada.sh usar python3 ferramentas/roteiros/novo_compressao.py"""
import re, sqlite3
from novo_comum import *
CONV = os.environ['MV_CONV']; INTERNO = re.compile(r'ANOTACAO-INTERNA|CONTEXT COMPACTION|ANOTAÇÕES DO TRABALHO|\(segue\)|sem resposta escrita|app:estado')
def ate(f, s=10):
    fim_ = time.time() + s
    while True:
        v = f()
        if v or time.time() > fim_: return v
        time.sleep(.2)
def modelo(p, b): return urllib.request.urlopen(urllib.request.Request('http://127.0.0.1:8791' + p, method='POST', data=json.dumps(b).encode()), timeout=20).read()
def msgs(): return http('GET', f'/api/hermes/conversas/{CONV}/mensagens')['mensagens']
def teclado(): return 'mInputShown=true' in adb('shell', 'dumpsys', 'input_method')
def manda(t): toca('Responder'); ate(teclado, 6); escreve(t); time.sleep(.2); toca('Enviar')
def percorre(nome, n=60):
    """Sobe da última mensagem até a primeira juntando o que a tela mostrou."""
    L, A = tamanho(); vistos, igual = [], 0
    for i in range(n):
        t = [x for x in textos() if x]; novos = [x for x in t if x not in vistos]; vistos += novos; igual = 0 if novos else igual + 1
        if igual > 2: break
        arrasta(L * .5, A * .35, L * .5, A * .72, 200); time.sleep(.35)
    foto(nome + '-comeco'); return vistos
FALAS = ['Oi! Vamos montar um relatório de teste sobre as árvores da rua?', 'Guarda este código para mim: jacaranda-4419. É o da árvore da esquina.', 'essa eu estou falando em voz alta', 'Olha esta planta.'] + [f'Etapa {k}: conte as folhas do lote {k}.' for k in range(1, 9)]
RESPOSTAS = ['Guardado: jacaranda-4419, a da esquina.', 'Vi a planta. Está em ordem.', 'Ouvi. Sigo com as contas.', 'O contador acabou: deu três.'] + [f'Lote {k}: contei {899 + k} folhas.' for k in range(1, 9)]
def confere(v, quando):
    tudo = '\n'.join(v); falta = [x for x in FALAS + RESPOSTAS if x not in tudo]
    ok(not falta, f'{quando}: as {len(FALAS)} falas dele e as {len(RESPOSTAS)} dela estão na tela, como foram escritas' + (f' (falta {falta[:4]})' if falta else ''))
    ok(not INTERNO.search(tudo), f'{quando}: nenhum texto interno' + (f' ({INTERNO.search(tudo).group(0)})' if INTERNO.search(tudo) else '')); ok('planta.txt' in tudo, f'{quando}: o cartão do anexo aparece')

abrir_app(limpo=True); ir_para('chat/conversa', id=CONV); ok(espera('O contador acabou: deu três.', 15), 'a conversa abre no fim'); time.sleep(1); foto('z-antes'); antes = percorre('z-antes'); confere(antes, 'antes de comprimir')
time.sleep(27); ir_para('chat/inicio'); time.sleep(.5); ir_para('chat/conversa', id=CONV); espera('O contador acabou: deu três.', 15)
modelo('/zerar', {}); modelo('/roteiro', dict(apoio='ANOTACAO-INTERNA-7731 o relatório ficou em /tmp/x; a lista tinha 900 linhas; nada ficou por fazer. ' * 4, apoioDemora=25000, passos=[dict(texto='Estou aqui. Paramos no lote 8.'), dict(texto='A da esquina é o jacarandá.')]))
manda('voltei, onde paramos?'); time.sleep(5); foto('z-durante'); t = textos(); print('durante a compressão a tela diz:', [x for x in t if x][-14:]); ok(any('voltei, onde paramos?' in x.lower() for x in t) and 'Pensando' in t, 'a mensagem dele aparece na hora, e a tela diz que ela está pensando')
manda('e a árvore da esquina?'); time.sleep(3); foto('z-durante-2'); ok(ate(lambda: any('árvore da esquina?' in x for x in textos()[-40:]), 5), 'dá para mandar outra enquanto ela comprime')
ok(espera('Paramos no lote 8', 60), 'a resposta chega depois da compressão'); ate(lambda: any('e a árvore da esquina?' in m['texto'].lower() for m in msgs()), 30); time.sleep(4); foto('z-depois')
m = msgs(); ok(sum(x['papel'] == 'dono' and x['texto'].lower() == 'voltei, onde paramos?' for x in m) == 1 and sum(x['papel'] == 'dono' and 'árvore da esquina?' in x['texto'].lower() for x in m) == 1, 'as duas mensagens novas ficaram uma vez cada')
depois = percorre('z-depois'); confere(depois, 'depois de comprimir')
adb('shell', 'am', 'force-stop', PAC); emu.iniciar(); espera('Menu', 15); ir_para('chat/conversa', id=CONV); ok(espera('Paramos no lote 8', 15), 'fechado e aberto, a conversa está lá'); confere(percorre('z-reaberto'), 'fechado e aberto')
# um agente que termina depois
modelo('/zerar', {}); modelo('/roteiro', dict(passos=[dict(so='Conte até cinco', texto='Contei até cinco.'), dict(so='terminou', texto='O segundo contador acabou: deu cinco.')]))
q = urllib.request.Request(B + '/api/agente/trabalhos', method='POST', data=json.dumps(dict(conversa=CONV, titulo='Contador 2', objetivo='Conte até cinco e encerre.')).encode(), headers={'authorization': 'Bearer token-da-bancada-do-controle', 'content-type': 'application/json'}); urllib.request.urlopen(q, timeout=30).read()
ir_para('chat/inicio'); time.sleep(.5); ir_para('chat/conversa', id=CONV); ok(espera('O segundo contador acabou: deu cinco.', 90), 'agente que termina depois da compressão escreve a notícia na conversa'); foto('z-agente')
fim()
