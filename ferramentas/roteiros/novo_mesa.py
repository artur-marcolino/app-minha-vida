"""A Mesa do celular (MesaDeLer.kt) no emulador, contra o servidor de teste, com o dedo e com mais de 60 coisas: ler, consultar, buscar, abrir, fixar, escolher, levar, responder o que espera, o destaque e ficar sem rede.
Cada passo confere o que o servidor guardou. MV_SO=ler,destaque escolhe os pedaços."""
import datetime
from novo_comum import *
SO = [x for x in os.environ.get('MV_SO', '').split(',') if x]; QUANTAS = 62
def ate(f, s=10):
    fim_ = time.time() + s
    while True:
        v = f()
        if v or time.time() > fim_: return v
        time.sleep(.15)
def mesa(q=''): return teste('mesa' + ('?' + q if q else ''))
def nova(): return http('GET', '/api/hermes/mesa?tela=leitura&v=2')
def lugares(): return {x['id']: x for t in mesa()['telas'] if t['tela'] == 'leitura' for x in json.loads(t['lugares'])}
def fixas(): l = lugares(); return [i for i in sorted(l, key=lambda i: l[i]['o']) if l[i]['on'] and l[i].get('fix')]
def quantas(): return len(teste('hermes'))
def sossego(s=40): return ate(lambda: teste('sossego')['livre'], s)
def teclado(): return 'mInputShown=true' in adb('shell', 'dumpsys', 'input_method')
def com(t): return next((e for e in tela() if t in (e['t'] or '') or t in (e['d'] or '')), None)
def ve(t, s=8): return ate(lambda: com(t), s)
def toca_com(t, s=8, segurar=False):
    e = ve(t, s)
    if not e: ok(False, f'achar «{t}» para tocar'); return False
    time.sleep(.35); emu.tocar(com(t) or e, segurar); time.sleep(.2); return True
def meio(e): b = e['b']; return (b[0] + b[2]) // 2, (b[1] + b[3]) // 2
L, A = tamanho()
def sobe(n=1, forca=.45, ms=260):
    for _ in range(n): arrasta(L // 2, A * .72, L // 2, A * (.72 - forca), ms); time.sleep(.45)
def desce(n=1, forca=.45): 
    for _ in range(n): arrasta(L // 2, A * .32, L // 2, A * (.32 + forca), 260); time.sleep(.45)
def fala(conv, texto, resposta): teste('resposta?texto=' + urllib.parse.quote(resposta)); http('POST', f'/api/hermes/conversas/{conv}/enviar', {'texto': texto}); sossego(); teste('resposta')
def na_mesa():
    """Rolando para baixo os ícones se recolhem: puxa um pouco antes de achar que está noutra tela. Fora do app, abre de novo."""
    for _ in range(5):
        if not achar('Voltar') and not achar('Fechar'): desce(1, .08)
        if achar('Menu') and com('Respostas') and not achar('Consultar'): return True
        if achar('Voltar') or achar('Fechar') or achar('Consultar'): voltar()
        elif not achar('Menu'): reabre()
    return False
def reabre(): adb('shell', 'am', 'force-stop', PAC); emu.iniciar(); espera('Menu', 12); time.sleep(1.2)
def no_pe(): return com('espera você. ') or com('esperam você. ')
PASSOS = """**Passos grandes gastam menos da metade dos passos pequenos.** Comparei os três jeitos na mesma tarefa.

| Jeito | Gasto por tarefa | Quando serve | O que se perde |
|---|---|---|---|
| Passos grandes | 40 mil | Trabalho longo, com o plano já fechado | Menos paradas para você corrigir |
| Passos pequenos | 95 mil | Assunto novo, em que ainda há dúvida | Quase o dobro da espera |
| Dividir em dois agentes | 120 mil | Partes que não dependem uma da outra | A conferência final fica maior |

O ganho vem de reler menos: cada passo novo obriga a ler a conversa inteira outra vez.

Para tarefa curta a diferença some, então não vale mudar tudo de uma vez."""
CHEFE = 'Está: só 2 de 10 tentativas passaram.\n\nQuase todas acabam no segundo golpe dele, que sai rápido demais para reagir.\n\nPrefere o golpe mais lento ou a sua defesa mais forte?'
BLOCOS = []
def bloco(f): BLOCOS.append(f); return f

@bloco
def ler():
    ok(ve('Passos grandes gastam menos', 15), 'abre na primeira resposta nova, em letra grande'); ok(com('Prefere o golpe mais lento'), 'com o que espera por ele no pé'); foto('cel-novas'); n = {p['id'] for p in nova()['pecas']}; ok(len(n) >= QUANTAS, f'com {len(n)} coisas no servidor'); ok(not com('mapa das praias') and not com('parte 1'), 'e nenhuma delas espalhada na Mesa')
    ok(com('Respostas, 2 novas'), 'o ícone conta as novas'); nao = [f for f in nova()['falas'] if not f['vista']]; ok(len(nao) == 2, f'o servidor também: {len(nao)}')
    for _ in range(14):
        if com('sua defesa mais forte?') and com('Quase todas acabam'): break
        sobe()
    ok(com('Quase todas acabam'), 'rolando, chega ao fim da segunda'); sobe(2); time.sleep(1.2); foto('cel-fim'); ok(ate(lambda: all(f['vista'] for f in nova()['falas']), 8), 'lidas até o fim, deixam de ser novas'); ok(ate(lambda: not com('Respostas, '), 5), 'e o número some do ícone')
@bloco
def consultar():
    na_mesa(); toca_com('Arquivos'); ok(espera('Consultar', 6), 'o ícone abre a consulta'); ok(ve('parte 1', 8), 'com as coisas pelo nome que diz o que são'); ok(not com('.pdf'), 'sem nome de arquivo'); time.sleep(.6); foto('cel-arquivos')
    vistos, ordem = {}, []
    for i in range(40):
        novos = 0
        for e in tela():
            m = re.search(r'^(.+ parte \d+), .*?(\d\d:\d\d)', e['d'] or e['t'] or '')
            if m and m[1].lower() not in vistos: vistos[m[1].lower()] = m[2]; ordem.append(m[1].lower()); novos += 1
        if not novos and i > 2 and len(vistos) >= QUANTAS: break
        sobe()
    certa = [re.sub(r'\s+', ' ', p['nome']).lower() for p in sorted(nova()['pecas'], key=lambda p: -p['em'])]; certa = [x for x in certa if x in vistos]
    ok(len(vistos) == QUANTAS, f'rolando, aparecem todas: {len(vistos)} de {QUANTAS}'); ok(ordem == certa, 'da que chegou por último à mais antiga'); foto('cel-arquivos-fim'); voltar(); ok(na_mesa(), 'voltar devolve à Mesa')
@bloco
def buscar():
    toca_com('Respostas'); espera('Consultar', 6); toca('Buscar em tudo'); ate(teclado, 6); escreve('onibus aulas'); ok(ve('orários do ônibus na volta às aulas', 6), 'a busca acha sem acento, em tudo'); ok(not com('livros emprestados'), 'e só o que tem as palavras'); time.sleep(.5); foto('cel-busca'); voltar(); voltar(); ok(na_mesa(), 'e volta')
@bloco
def fixar():
    toca_com('Arquivos'); ve('parte 1'); toca_com('edidas da sala'); ok(espera('Fixar na mesa', 6), 'tocar abre a coisa inteira'); time.sleep(.5); foto('cel-peca'); toca('Fixar na mesa'); ok(ate(lambda: len(fixas()) == 1, 6), 'e ela se fixa'); na_mesa(); ok(ve('Fixada: ', 6), 'fica no alto da Mesa'); time.sleep(.5); foto('cel-fixada')
    n = quantas(); reabre(); ok(ve('Fixada: ', 10), 'fechou e abriu: continua lá'); ok(quantas() == n, 'sem chamar a Rami')
@bloco
def levar():
    """Segurar escolhe; levar uma tabela em cima da outra compara."""
    toca_com('Arquivos'); ve('parte 1'); sobe(1, .2, 500); time.sleep(.6); l = [e for e in tela() if re.search(r' parte \d+, .*\d\d:\d\d', e['d'] or '') and A * .22 < meio(e)[1] < A * .66]; ok(len(l) >= 3, 'há coisas na tela para levar')
    a, b = l[0], l[2]; antes = fixas(); (x1, y1), (x2, y2) = meio(a), meio(b); leitor_diz(f'levar {x1} {y1} {x2} {y2} 520 700'); ok(ve('Desfazer', 4), 'com o desfazer na caixa, mesmo depois de rolar'); ok(ate(lambda: any(i.startswith('jt_') for i in fixas()), 8), 'soltar uma em cima da outra junta as duas no alto'); foto('cel-juntas'); toca('Desfazer'); ok(ate(lambda: fixas() == antes, 8), 'e ele devolve como estava'); na_mesa()
@bloco
def escolher():
    na_mesa(); desce(3); acha = lambda: next((x for x in tela() if (x['t'] or '').startswith(('Quase todas', 'O ganho vem', 'Comparei')) and A * .2 < meio(x)[1] < A * .65), None); e = acha()
    for _ in range(8):
        if e: break
        sobe(1, .25, 400); time.sleep(.3); e = acha()
    ok(e, 'há uma resposta para segurar')
    if not e: return
    emu.tocar(e, True); ok(espera('1 escolhida', 5), 'segurar a resposta escolhe'); time.sleep(.4); foto('cel-escolhida'); ok(all(achar(x) for x in ('Falar', 'Refazer', 'Copiar', 'Fixar', 'Guardar')), 'com as cinco ações'); n = len(fixas()); toca('Fixar'); ok(ate(lambda: len(fixas()) == n + 1, 6), 'fixa a resposta'); ok(not achar('1 escolhida'), 'e solta')
    emu.tocar(e, True); espera('1 escolhida', 5); voltar(); ok(ate(lambda: not achar('1 escolhida'), 4), 'voltar solta sem sair da Mesa')
@bloco
def esperando():
    na_mesa(); n = quantas(); ok(no_pe(), 'o pé diz o que espera'); emu.tocar(no_pe()); ok(espera('Espera você', 6), 'Ver abre o que espera por ele'); time.sleep(.5); foto('cel-pedidos'); toca('Responder'); ok(ve('Respondendo em', 6), 'Responder já diz para onde vai'); ate(teclado, 6); time.sleep(.5); foto('cel-respondendo'); escreve('a defesa mais forte'); teste('resposta?texto=' + urllib.parse.quote('Anotado: a defesa mais forte.')); toca('Enviar')
    ok(ate(lambda: quantas() == n + 1, 15), 'vai uma mensagem só'); sossego(); teste('resposta'); u = http('GET', f'/api/hermes/conversas/{JOGO}/mensagens'); ok('a defesa mais forte' in json.dumps(u, ensure_ascii=False).lower(), 'na conversa certa'); ok(ate(lambda: not any(p['conversa'] == JOGO for p in nova()['pede']), 10), 'e ela não espera mais'); ok(ate(lambda: not no_pe(), 8), 'e o pé fica livre'); na_mesa(); ok(ate(lambda: [e['t'] for e in tela() if e['campo']] in ([''], ['Fale com a Rami']), 5), 'e a caixa fica vazia'); reabre(); ok([e['t'] for e in tela() if e['campo']] in ([''], ['Fale com a Rami']), 'também depois de fechar e abrir'); foto('cel-respondida')
@bloco
def destaque():
    a = next(x for x in nova()['pecas'] if x['conteudo'].get('arquivos')); arq = a['conteudo']['arquivos'][0]['arquivo']; na_mesa(); fala(CASA, 'e a prancha?', f'A prancha ficou pronta.\n\n[[destaque: {arq} | frente: Mesa celular | nome: Prancha do celular | diz: Antes e depois: a resposta no centro. | quer: Aprova, ou o que muda?]]')
    ok(ate(lambda: len(mesa()['destaques']) == 1, 15), 'o servidor guarda o destaque'); ok(ve('Aprovar', 8) or ve('Prancha do celular', 8), 'e ele chega à tela, na Mesa ou no pé'); foto('cel-destaque-chegou')
    if not achar('Aprovar'):
        na_mesa(); ok(ate(no_pe, 8), 'o pé diz que há algo'); emu.tocar(no_pe()); toca('Ver grande')
    ok(ve('Aprovar', 8), 'grande, com o que ele precisa dizer'); ok(not com('[[destaque'), 'sem a marca à vista'); ate(lambda: False, 1.5); foto('cel-destaque'); toca('Ver a figura inteira: Prancha do celular'); ok(espera('Imagem aberta', 8), 'tocar na figura abre com zoom'); voltar()
    toca('Recolher Prancha do celular'); ok(espera('Ver grande: Prancha do celular, Mesa celular', 6) or com('Ver grande'), 'o X recolhe em miniatura'); time.sleep(.5); foto('cel-recolhido'); toca_com('Ver grande'); ok(ve('Aprovar', 6), 'tocar mostra grande de novo'); n = quantas()
    toca('Já falei disso'); ok(ate(lambda: mesa()['destaques'][0]['estado'] == 'recolhido', 8), 'Já falei disso fica no servidor'); ok(ate(lambda: not com('Prancha do celular') and not achar('Aprovar'), 8), 'e o destaque sai da tela e do pé'); time.sleep(.5); foto('cel-ja-falei'); toca('Desfazer'); ok(ate(lambda: mesa()['destaques'][0]['estado'] is None, 8), 'Desfazer devolve no servidor'); ok(ve('Aprovar', 10) or ve('Prancha do celular', 4), 'e na tela'); ok(quantas() == n, 'sem chamar a Rami nenhuma vez')
    if not achar('Aprovar'): toca_com('Ver grande'); ve('Aprovar', 8)
    toca('Aprovar')
    ok(ate(lambda: mesa()['destaques'][0]['estado'] == 'aprovado', 8), 'Aprovar fica no servidor'); ok(ate(lambda: quantas() == n + 1, 15), 'e a Rami recebe uma mensagem'); sossego(); ok('Aprovado: Prancha do celular' in str(teste('hermes')[-1]), 'que diz o que foi aprovado'); time.sleep(1); foto('cel-aprovado')
@bloco
def sem_rede():
    na_mesa()
    if not any(i.startswith('pc_') for i in fixas()):
        toca_com('Arquivos'); toca_com('edidas da sala'); toca('Fixar na mesa'); ate(fixas, 8); na_mesa()
    teste('cair?ms=900000'); toca_com('Arquivos'); ok(ve('parte 1', 6), 'sem internet a consulta continua'); toca_com('edidas da sala'); espera('Soltar da mesa', 6); toca('Soltar da mesa'); time.sleep(1); reabre(); ok(ve('Respostas', 12), 'fechou e abriu sem internet: a Mesa está lá'); foto('cel-sem-rede'); teste('cair?ms=0'); ok(ate(lambda: not any(i.startswith('pc_') for i in fixas()), 45), 'e o que ele soltou sobe quando a rede volta')
@bloco
def tamanhos():
    """Só fotos: 360 e 390, claro e escuro, letra grande. Largura do app = pontos da tela dividido pela densidade."""
    fala(ECO, 'e os três jeitos, de novo?', PASSOS); 
    for nome, larg, noite, letra in (('390-claro', 390, 'no', '1.0'), ('390-escuro', 390, 'yes', '1.0'), ('360-claro', 360, 'no', '1.0'), ('360-escuro', 360, 'yes', '1.0'), ('360-letra-grande', 360, 'no', '1.3')):
        adb('shell', 'wm', 'density', str(L * 160 // larg)); adb('shell', 'cmd', 'uimode', 'night', noite); adb('shell', 'settings', 'put', 'system', 'font_scale', letra); time.sleep(1); reabre(); ok(ve('Respostas', 15), f'abre em {nome}'); time.sleep(1); foto('tam-' + nome + '-mesa'); toca_com('Arquivos'); ve('parte 1', 8); time.sleep(.8); foto('tam-' + nome + '-arquivos'); na_mesa()
    adb('shell', 'wm', 'density', 'reset'); adb('shell', 'cmd', 'uimode', 'night', 'no'); adb('shell', 'settings', 'put', 'system', 'font_scale', '1.0')

abrir_app(limpo=True); teste('zerar'); teste('demora?ms=200'); teste('porta?v=1'); teste('mesa?v=1')
def assunto(t): c = http('POST', '/api/hermes/conversas', {'titulo': t})['id']; http('PATCH', f'/api/hermes/conversas/{c}', {'titulo': t}); return c
CASA, JOGO, ECO, VIAGEM, AULAS = map(assunto, ('Casa', 'Jogo', 'Economia', 'Viagem', 'Aulas')); fala(VIAGEM, 'Dá para ir a Paraty de ônibus no feriado?', 'Dá, com saída às 7h ou às 13h.\n\nO das 13h costuma lotar primeiro.'); http('POST', f'/api/hermes/conversas/{CASA}/enviar', {'texto': 'manda as pranchas'}); sossego(); mesa(f'muitas={QUANTAS}&convs={VIAGEM},{CASA},{JOGO},{AULAS}'); nova() # a tela nova estreia aqui: o que é de antes já conta como visto
time.sleep(1.1); fala(ECO, 'Qual jeito de trabalhar gasta menos?', PASSOS); fala(JOGO, 'O chefe da segunda fase está difícil demais?', CHEFE)
for _ in range(2): reabre() # na primeira ele soube que a Mesa existe
for f in BLOCOS:
    if SO and f.__name__ not in SO: continue
    print('--', f.__name__, datetime.datetime.now().strftime('%H:%M:%S'), flush=True)
    try: f()
    except SystemExit: raise
    except Exception as x: ok(False, f'{f.__name__} parou: {x!r}'[:200])
    teste('parar')
fim()
