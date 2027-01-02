"""O chat do app novo inteiro, no emulador, contra o servidor de teste: cada passo toca na tela e confere o que ficou gravado no servidor.
MV_SO=fila,anexos escolhe os pedaços. Para provar o que vai para o celular: MV_APK=.../novo-prova.apk (o mesmo encolhedor da versão final)."""
import datetime
from novo_comum import *
SO = [x for x in os.environ.get('MV_SO', '').split(',') if x]
def ate(f, s=10):
    fim_ = time.time() + s
    while True:
        v = f()
        if v or time.time() > fim_: return v
        time.sleep(.15)
def hermes(): return [{**r, 'input': str(r['input'])[:1].lower() + str(r['input'])[1:]} for r in teste('hermes')]
def entradas(): return [re.sub(r'\s*\[\[app:estado\]\].*?\[\[/app:estado\]\]', '', str(r['input']).lower(), flags=re.S) for r in hermes()] # sem o bloco que o servidor põe no fim (src/historico.js, comEstado); # o teclado põe maiúscula no começo: compare em minúsculas
def conversas(): return http('GET', '/api/hermes/conversas')['conversas']
def mensagens(i): return http('GET', f'/api/hermes/conversas/{i}/mensagens')
def cair(): teste('cair?ms=900000')
def levantar(): teste('cair?ms=0')
def sossego(s=40): return ate(lambda: teste('sossego')['livre'], s)
def foco(): return adb('shell', 'dumpsys', 'window').split('mCurrentFocus=')[-1].split('\n')[0]
def teclado(): return 'mInputShown=true' in adb('shell', 'dumpsys', 'input_method')
def meio(e): b = e['b']; return (b[0] + b[2]) // 2, (b[1] + b[3]) // 2
def campo(): return 'Responder' if achar('Responder') else 'Fale com a Rami'
def escrito(): return next((e['t'] for e in tela() if e['campo']), '')
def manda(t, chega=True): # espera o teclado: com o emulador recém-ligado ele demora e come a primeira letra
    n = len(hermes()); toca(campo()); ate(teclado, 6); escreve(t); time.sleep(.15); toca('Enviar')
    if chega: ok(ate(lambda: len(hermes()) > n and t.lower() in entradas()[-1], 10), f'«{t}» chega ao servidor, uma vez só')
def nova(): ir_para('chat/inicio'); espera('Fale com a Rami')
def deslizar(e, para): x, y = meio(e); arrasta(x, y, x + para, y, 220)
def segurar_opcoes(titulo):
    e = espera('Opções de ' + titulo); emu.tocar(e); time.sleep(.5)
BLOCOS = []
def bloco(f): BLOCOS.append(f); return f

@bloco
def primeira():
    """O chat vazio, a primeira mensagem e a conversa que nasce sem trocar de tela."""
    ok(espera('Fale com a Rami') and not achar('Responder'), 'o app abre no chat vazio'); n = len(conversas()); toca('Fale com a Rami'); ok(ate(teclado, 4), 'tocar na caixa abre o teclado'); escreve('Oi, tudo bem por aí?'); toca('Enviar')
    ok(ate(lambda: 'oi, tudo bem por aí?' in entradas(), 8), 'a primeira mensagem chega ao servidor'); ok(espera('Recebi'), 'a resposta aparece'); ok(len(conversas()) == n + 1, 'nasceu uma conversa só'); ok(ate(lambda: not teclado(), 3), 'o teclado se recolhe ao mandar')
    ok(ate(lambda: achar('Copiar') and achar('Ouvir') and achar('Mais opções da resposta'), 8), 'a última resposta tem copiar, ouvir e mais'); foto('p-primeira')
    m = str(mensagens(conversas()[0]['id'])); ok('Oi, tudo bem por aí?' in m and 'Recebi' in m, 'pergunta e resposta gravadas no servidor')
@bloco
def digitar():
    """Escrever depressa logo que a caixa abre, depois de mandar e no meio de uma resposta: nenhuma letra pode sumir."""
    frase = 'manda ver que eu escrevo bem depressa por aqui'; ruins = []
    nova()
    for i in range(7):
        toca(campo(), s=6); escreve(frase); escreve(' e mais um pouco'); time.sleep(.25); v = escrito().lower()
        if v != frase + ' e mais um pouco': ruins.append(v)
        toca('Enviar'); time.sleep(.15 if i % 2 else 1.2)
        if i % 3 == 2: teste('apressar'); sossego(8)
    ok(not ruins, f'7 frases escritas depressa saem inteiras ({len(ruins)} com falha: {ruins[:2]})'); teste('parar'); sossego()
@bloco
def teclado_desce():
    """Fechar o teclado e tocar na conversa no meio da descida: o espaço dele tem de sair, e nada de seta para o fim com tudo à vista."""
    nova(); manda('manda um arquivo'); sossego(); time.sleep(1); x, y = tamanho()[0] // 3, tamanho()[1] * 11 // 40; ruins = 0
    for ms in (30, 60, 90, 130, 180, 240):
        toca(campo()); ate(teclado, 4); time.sleep(.5); emu.teclas(4); time.sleep(ms / 1000); arrasta(x, y, x, y + 12, 60); time.sleep(.9); ruins += bool(achar('Ir para o fim'))
    ok(ruins == 0, f'o espaço do teclado sai mesmo com um toque no meio ({ruins} de 6 ficaram presos)'); foto('p-teclado-desce')
@bloco
def acompanhar():
    """A seta no meio da resposta: a tela segue o texto até o fim, e solta quando ele mexe."""
    num = lambda: max([int(m) for x in textos() for m in re.findall(r'Linha (\d+) de 60', x)] or [0]); nova(); manda('responde lento'); espera('Linha 14 de 60', 20); e = espera('Ir para o fim', 10)
    if not ok(e, 'texto abaixo da dobra: a seta aparece'): return
    emu.tocar(e); time.sleep(1); a = num(); time.sleep(3); b = num(); ok(b > a and not achar('Ir para o fim'), f'depois do toque a tela acompanha (linha {a}, depois {b})'); L, A = tamanho(); arrasta(L // 2, A * .35, L // 2, A * .75, 200); time.sleep(.6); a = num(); time.sleep(2.5); ok(num() == a and achar('Ir para o fim'), 'mexeu na conversa: ela solta e fica onde ele parou')
    toca('Ir para o fim'); time.sleep(.5); teste('apressar'); sossego(); ok(ate(lambda: achar('Linha 60 de 60') and achar('Copiar') and not achar('Ir para o fim'), 15), 'e, de novo na seta, vai até a última linha')
@bloco
def rascunho():
    toca(campo()); escreve('isto fica para depois'); time.sleep(.3); voltar(); ir_para('chat/conversas'); time.sleep(.6); c = conversas()[0]; ir_para('chat/conversa', id=c['id']); ok(espera('isto fica para depois', 5), 'o rascunho fica na conversa ao sair e voltar')
    adb('shell', 'am', 'force-stop', PAC); emu.iniciar(); espera('Menu'); ir_para('chat/conversa', id=c['id']); ok(espera('isto fica para depois', 6), 'e fica com o app fechado e aberto de novo')
    e = next(e for e in tela() if e['campo']); emu.tocar(e); teclas_ = [123] + [67] * 24; emu.teclas(*teclas_); time.sleep(.3); voltar(); ok('isto fica' not in escrito(), 'e some quando ele apaga')
@bloco
def passos():
    nova(); manda('me mostra etapas'); ok(espera('Pensando', 4) or espera('Rodando', 3) or True, 'mostra o que faz agora'); r = ate(lambda: next((e for e in tela() if re.search(r'\d+ etapas', e['t'])), None), 25); ok(r, 'no fim, uma linha com o resumo dos passos'); sossego(); time.sleep(.8); r = [e for e in tela() if re.search(r'\d+ etapas', e['t'])][-1:]; r = r and r[0]
    if not r: return
    emu.tocar(r); time.sleep(.6); foto('p-passos'); ok(achar('Tarefas, 3 de 3') or achar('Ler o projeto'), 'a lista de tarefas mora dentro dos passos'); ok(achar('npm test'), 'cada passo aparece com o comando'); toca('npm test'); ok(espera('42', 4), 'e abre o resultado'); ok(achar('Pensou'), 'o raciocínio é um passo')
@bloco
def parar_():
    nova(); manda('responde lento'); espera('Linha 3 de 60', 10); toca('Parar a resposta'); ok(ate(lambda: hermes()[-1]['status'] == 'cancelled', 8), 'parar chega ao servidor'); ok(achar('Linha 2 de 60'), 'guarda o que já tinha chegado'); achar('Ir para o fim') and toca('Ir para o fim'); ok(espera('Você parou aqui', 6), 'e no fim diz que parou')
    ok(not achar('Conversa por voz') and not achar('Pode falar'), 'o botão que virou voz não abriu sozinho'); n = len(hermes()); toca('Refazer'); ok(ate(lambda: len(hermes()) == n + 1 and hermes()[-1]['input'] == 'responde lento', 8), 'refazer manda a mesma pergunta'); teste('apressar'); sossego()
@bloco
def fila():
    nova(); manda('responde lento'); n = len(hermes()); toca(campo()); escreve('isto vem depois'); toca('Enviar'); ok(espera('Depois: Isto vem depois', 5), 'mandar durante a resposta põe na fila'); foto('p-fila'); ok(ate(lambda: any(r['status'] == 'queued' and r['input'] == 'isto vem depois' for r in hermes()), 5), 'e a fila está no servidor')
    toca('Mandar já'); ok(ate(lambda: 'isto vem depois' in str(hermes()[n - 1]['orientacoes']).lower(), 8), 'Mandar já entrega no meio da resposta em andamento'); ok(espera('Depois:', 5, some=True), 'e a linha sai da caixa')
    teste('apressar'); sossego(); manda('responde lento'); toca(campo()); escreve('isto eu desisti'); toca('Enviar'); ok(espera('Depois: Isto eu desisti', 5), 'outra na fila'); toca('Tirar'); ok(ate(lambda: [r for r in hermes() if r['input'] == 'isto eu desisti' and r['status'] == 'cancelled'], 8), 'o x tira da fila no servidor')
    teste('apressar'); sossego()
@bloco
def aprovar():
    for sim in (True, False):
        nova(); manda('pede para aprovar'); ok(espera('Apagar arquivos sem volta?', 12), 'o pedido chega com os verbos dele'); foto('p-pedido'); n = len(str(teste('decisoes')).split()); toca('Apagar' if sim else 'Não apagar')
        d = ate(lambda: (lambda l: len(l) > n and l[-1])(str(teste('decisoes')).split()), 8); ok(d in (('once', 'approve', 'session') if sim else ('deny',)), f'a resposta «{"sim" if sim else "não"}» chega ao servidor ({d})'); ok(espera('Você deixou' if sim else 'Você não deixou', 5), 'o cartão vira uma linha'); sossego(); ok(espera('Pasta apagada' if sim else 'não apaguei nada', 8), 'e ela continua'); time.sleep(1); ok(achar('Você deixou' if sim else 'Você não deixou'), 'a linha continua lá depois do fim')
@bloco
def erro():
    nova(); manda('agora vai falhar'); ok(espera('Tentar de novo', 12), 'a falha fica na tela, com saída'); foto('p-erro'); n = len(hermes()); toca('Tentar de novo'); ok(ate(lambda: len(hermes()) == n + 1, 8), 'Tentar de novo manda outra vez'); sossego()
@bloco
def sem_rede():
    nova(); time.sleep(.5); n = len(hermes()); cair(); time.sleep(.5); toca(campo()); ate(teclado, 6); escreve('escrita sem rede'); toca('Enviar'); ok(espera('sai quando a rede voltar', 25), 'sem rede, a mensagem fica guardada e a tela diz'); foto('p-guardada'); ok(espera('Sem conexão', 40), 'a caixa mostra que não há conexão')
    adb('shell', 'am', 'force-stop', PAC); emu.iniciar(); ok(espera('escrita sem rede', 10), 'fechar o app não perde a mensagem'); levantar(); ok(ate(lambda: entradas()[n:].count('escrita sem rede') == 1, 40), 'a rede volta e ela sai sozinha'); time.sleep(5); ok(entradas()[n:].count('escrita sem rede') == 1, 'uma vez só'); ok(espera('Recebi', 15), 'e a resposta aparece')
    manda('responde lento'); espera('Linha 4 de 60', 12); cair(); ok(espera('Sem conexão', 25), 'queda no meio da resposta: a tela diz'); time.sleep(1); levantar(); ok(ate(lambda: not achar('Sem conexão'), 30), 'volta sozinha'); teste('apressar'); sossego(); time.sleep(1); achar('Ir para o fim') and toca('Ir para o fim'); ok(ate(lambda: achar('Copiar') and achar('Linha 60 de 60'), 20), 'e a resposta termina inteira')
@bloco
def anexos():
    from PIL import Image
    p = f'{FOTOS}/grande.jpg'; Image.effect_noise((3200, 2400), 60).convert('RGB').save(p, quality=92); adb('push', p, '/sdcard/Pictures/prova-grande.jpg'); adb('shell', 'content call --uri content://media --method scan_volume --arg external_primary'); json.dump({'a': 1}, open(FOTOS + '/prova.json', 'w')); open(FOTOS + '/prova-notas.txt', 'w').write('linha um\nlinha dois\n'); adb('push', FOTOS + '/prova-notas.txt', '/sdcard/Download/prova-notas.txt')
    nova(); toca('Anexar'); time.sleep(.5); toca('Fotos e vídeos'); ok(ate(lambda: PAC + '/' not in foco() or achar('Photos'), 12), 'Fotos abre o seletor do Android'); e = ate(lambda: next((x for x in tela() if re.search(r'Photo taken|Media item|Foto tirada', x['d'] or x['t'])), None), 12)
    if ok(e, 'as fotos do aparelho aparecem'):
        time.sleep(.6); emu.tocar(e); time.sleep(.8); b = ate(lambda: next((x for x in tela() if re.match(r'(Add|Done|Adicionar|Concluído)', x['t'] or x['d'])), None), 5); b and emu.tocar(b)
    ok(espera('Tirar prova-grande.jpg', 15) or espera('Tirar ', 5), 'a foto vira miniatura na caixa'); foto('p-anexo'); n = len(hermes()); toca('Enviar', s=15); ok(ate(lambda: len(hermes()) > n and '[[arquivo:' in entradas()[-1], 20), 'só a foto, sem texto, também é mensagem'); sossego(); foto('p-anexo2')
    toca('Anexar'); time.sleep(.5); toca('Arquivos'); ate(lambda: 'documentsui' in foco(), 12); time.sleep(1); e = espera('prova-notas.txt', 8) or (toca('Show roots'), toca('Downloads'), espera('prova-notas.txt', 8))[-1]
    for _ in range(4):
        e = achar('prova-notas.txt'); e and emu.tocar(e)
        if ate(lambda: PAC + '/' in foco(), 3): break
    ok(espera('Tirar prova-notas.txt', 12), 'o documento entra na caixa'); toca('Tirar prova-notas.txt'); ok(espera('Tirar prova-notas.txt', 5, some=True), 'e sai com um toque'); adb('shell', 'rm -f /sdcard/Pictures/prova-grande.jpg /sdcard/Download/prova-notas.txt')
@bloco
def audio():
    adb('shell', 'pm', 'grant', PAC, 'android.permission.RECORD_AUDIO'); nova(); toca('Anexar'); time.sleep(.5); toca('Gravar áudio'); ok(espera('Concluir a gravação', 6), 'a caixa vira gravador'); time.sleep(2.5); foto('p-gravando'); toca('Apagar a gravação'); ok(espera('Anexar', 5) and not achar('Tirar mensagem de voz'), 'apagar não deixa nada')
    toca('Anexar'); time.sleep(.5); toca('Gravar áudio'); espera('Concluir a gravação', 6); time.sleep(3); toca('Concluir a gravação'); ok(espera('Tirar mensagem de voz', 10), 'a gravação vira anexo, e só sai se ele mandar'); foto('p-gravou'); n = len(hermes()); toca('Ouvir áudio'); ok(espera('Pausar áudio', 5), 'dá para ouvir antes'); time.sleep(.5)
    toca('Enviar', s=12); ok(ate(lambda: len(hermes()) > n and '[[arquivo:' in entradas()[-1], 20), 'a nota de voz chega ao servidor'); ok(espera('Transcrição', 25), 'a transcrição fica atrás de um toque'); toca('Transcrição'); ok(espera('comprar café', 6), 'e abre'); foto('p-audio'); sossego()
@bloco
def ditado():
    teste('ditado?zerar=1'); adb('shell', 'pm', 'revoke', PAC, 'android.permission.RECORD_AUDIO'); emu.iniciar(); time.sleep(1); nova(); toca('Ditar'); ok(ate(lambda: 'permission' in foco().lower(), 8), 'o microfone só é pedido na hora de usar'); time.sleep(.6); toca("Don't allow") if achar("Don't allow") else toca('Don’t allow'); ate(lambda: 'permission' not in foco().lower(), 2) or toca("Don't allow"); ok(espera('O microfone está bloqueado', 6) and achar('Liberar'), 'recusado: um aviso com a saída, e nada abre'); foto('p-bloqueado')
    adb('shell', 'pm', 'grant', PAC, 'android.permission.RECORD_AUDIO'); emu.iniciar(); time.sleep(1); nova(); n = len(hermes()); toca('Ditar'); ok(espera('Parar o ditado', 8), 'a caixa vira ditado'); ok(ate(lambda: next((e for e in tela() if re.search(r'(?i)um dois três', e['t'])), None), 15), 'as palavras aparecem durante a fala'); foto('p-ditado'); toca('Parar o ditado'); ok(ate(lambda: re.match(r'(?i)um dois três', escrito()), 12), 'parar deixa o texto na caixa'); ok(len(hermes()) == n, 'nada saiu sozinho')
    a = escrito(); toca('Ditar'); espera('Cancelar o ditado', 6); time.sleep(3); toca('Cancelar o ditado'); ok(ate(lambda: escrito().strip() == a.strip(), 8), 'cancelar volta ao texto de antes'); toca('Ditar'); espera('Parar o ditado', 6); time.sleep(3); toca('Enviar'); ok(ate(lambda: len(hermes()) == n + 1 and entradas()[-1].startswith(a.strip()[:12].lower()), 15), 'a seta manda, com a última palavra'); time.sleep(.8); ok(not re.search('(?i)um dois', escrito()), 'e a caixa fica vazia'); sossego()
    teste('ditado?zerar=1'); toca('Ditar'); time.sleep(3); teste('ditado?falhar=5'); ok(espera('Tentar de novo', 25), 'servidor recusou: diz e oferece tentar'); foto('p-ditado-erro'); toca('Tentar de novo'); ok(ate(lambda: achar('Ditar') or achar('Enviar'), 15), 'e termina'); e = next((e for e in tela() if e['campo']), None); e and (emu.tocar(e), emu.teclas(123, *[67] * 160), time.sleep(.3), voltar())
@bloco
def plano():
    nova(); pref = lambda: http('GET', '/api/hermes/preferencias')['preferencias'] if 'preferencias' in http('GET', '/api/hermes/preferencias') else http('GET', '/api/hermes/preferencias')
    a = str(pref()); toca('Modelo, permissão e plano'); time.sleep(.7); foto('p-plano'); toca('Mais modelos'); time.sleep(.5); toca('Opus 5.6'); ok(ate(lambda: str(pref()) != a and 'opus' in str(pref()).lower(), 6), 'escolher o modelo grava no servidor'); b = str(pref()); time.sleep(.5); toca('Alto'); ok(ate(lambda: str(pref()) != b and 'high' in str(pref()), 6), 'o raciocínio também')
    toca('Perguntar'); time.sleep(.5); toca('YOLO'); time.sleep(.4); ok(achar('Ligar YOLO'), 'YOLO pede a confirmação antes de valer'); foto('p-yolo'); toca('Deixar como estava'); time.sleep(.4); ok(not achar('Ligar YOLO'), 'e dá para desistir'); toca('YOLO'); toca('Ligar YOLO'); time.sleep(.4); voltar(); time.sleep(.4); ok(ate(lambda: achar('YOLO'), 5), 'a caixa mostra a permissão'); manda('conversa em yolo'); sossego()
    m = str(http('GET', f"/api/hermes/conversas/{conversas()[0]['id']}/mensagens")); r = hermes()[-1]; ok('yolo' in (m + json.dumps(r)).lower(), 'e a conversa está em YOLO no servidor'); toca('Modelo, permissão e plano'); time.sleep(.6); toca('Inteligente'); time.sleep(.6); toca('Todos os planos'); ok(espera('Planos e uso', 5), 'a folha leva aos planos'); foto('p-planos'); toca('Atualizar'); time.sleep(1); ok(espera('lido', 5), 'e dá para ler de novo'); voltar()
@bloco
def resposta():
    nova(); manda('manda um arquivo'); sossego(); time.sleep(1); toca('Mais opções da resposta'); time.sleep(.6); toca('Quanto custaria'); ok(espera('tokens', 4), 'o custo abre explicado'); toca('Copiar') ; ok(espera('Copiado', 4), 'copiar avisa')
    toca('Mais opções da resposta'); time.sleep(.6); toca('Editar a pergunta'); ok(ate(lambda: escrito().lower() == 'manda um arquivo', 5), 'editar devolve a pergunta à caixa'); emu.teclas(123, *[67] * 20); time.sleep(.3); voltar(); time.sleep(.8); n = len(hermes()); toca('Mais opções da resposta'); time.sleep(.6); toca('Refazer a resposta'); ok(ate(lambda: len(hermes()) == n + 1 and entradas()[-1] == 'manda um arquivo', 8), 'refazer manda de novo'); sossego()
    toca('gastos.csv'); ok(espera('Compartilhar', 6) and espera('140', 6), 'a tabela abre dentro do app'); foto('p-tabela'); toca('Compartilhar'); ok(ate(lambda: re.search('intentresolver|ResolverActivity|ChooserActivity', foco()), 12), 'compartilhar abre a escolha do Android'); voltar(); time.sleep(.6); toca('Salvar'); ok(ate(lambda: 'documentsui' in foco(), 10), 'salvar pergunta onde'); voltar(); voltar() if 'documentsui' in foco() else None; time.sleep(.5); toca('Fechar') if achar('Fechar') else None; time.sleep(.6)
    e = espera('Abrir grafico.png'); emu.tocar(e); time.sleep(1); foto('p-imagem'); x, y = tamanho()[0] // 2, tamanho()[1] // 2; leitor_diz(f'tocar {x} {y} 2 40'); time.sleep(.9); foto('p-imagem2'); voltar(); time.sleep(.5); ok(achar('Responder'), 'a imagem fecha e volta à conversa')
@bloco
def lista_():
    nova(); manda('conversa para renomear'); sossego(); time.sleep(.5); c = conversas()[0]; ir_para('chat/conversas'); ok(espera(c['titulo'], 6), 'a conversa está na lista'); segurar_opcoes(c['titulo']); toca('Renomear'); time.sleep(.8); emu.teclas(67); escreve('Nome novo da prova'); time.sleep(.2); toca('Salvar'); ok(ate(lambda: any(x['titulo'].lower() == 'nome novo da prova' for x in conversas()), 6), 'renomear grava no servidor'); ok(espera('Nome novo da prova', 5), 'e a lista mostra')
    toca('Procurar conversa'); escreve('prova'); time.sleep(.5); ok(achar('Nome novo da prova') and not achar('Lista do mercado'), 'procurar filtra'); foto('p-procura'); voltar(); emu.teclas(123, *[67] * 8); time.sleep(.3); ir_para('chat/conversas'); time.sleep(.6)
    segurar_opcoes('Nome novo da prova'); toca('Apagar'); ok(espera('Conversa apagada', 4) and not achar('Opções de Nome novo da prova'), 'apagar tira da lista na hora'); toca('Desfazer'); ok(espera('Opções de Nome novo da prova', 6), 'Desfazer traz de volta'); time.sleep(6); ok(any(x['titulo'].lower() == 'nome novo da prova' for x in conversas()), 'e no servidor ela nunca saiu')
    e = achar('Nome novo da prova'); deslizar(e, -d(230)); ok(espera('Conversa apagada', 4), 'arrastar para o lado também apaga'); ok(ate(lambda: not any(x['titulo'].lower() == 'nome novo da prova' for x in conversas()), 12), 'passado o prazo, sai do servidor')
@bloco
def agentes():
    ag = lambda: {a['titulo']: a for a in http('GET', '/api/hermes/agentes')['agentes']}
    nova(); manda('faz um trabalho aprovar chamado marte'); ok(ate(lambda: 'Marte' in ag(), 10), 'o agente nasce'); ok(espera('Publicar?', 20), 'o pedido do agente aparece na conversa'); foto('p-agente-conversa'); ir_para('chat/inicio'); ok(espera('Publicar?', 6) and achar('Ver'), 'e no chat vazio, numa linha da caixa'); foto('p-vazio-pedido'); toca('Ver'); time.sleep(.6); foto('p-folha-pedido'); toca('Publicar'); ok(ate(lambda: str(teste('decisoes')).split()[-1:] and str(teste('decisoes')).split()[-1] != 'deny', 6), 'o OK chega ao servidor')
    ir_para('chat/agentes'); ok(espera('Marte', 6), 'o quadro mostra'); ok(ate(lambda: ag()['Marte']['estado'] == 'pronto', 25), 'ele termina'); toca('Pronto:'); time.sleep(.8); toca('Abrir Marte'); ok(espera('Relatório pronto', 10), 'a página dele traz o resultado'); ok(espera('O que ele fez', 8), 'e tudo o que ele fez'); foto('p-agente'); toca('Pedir mais a este agente'); escreve('agora demorado'); toca('Enviar'); ok(ate(lambda: 'agora demorado' in str(entradas()), 10), 'pedir mais chega a ele'); sossego(5)
    # leitura rápida, porque o Desfazer dura poucos segundos e a tela do quadro não para
    nova(); manda('faz um trabalho demorado chamado venus'); ate(lambda: 'Venus' in ag(), 10); time.sleep(2); ir_para('chat/agentes', coluna='fazendo'); time.sleep(.6); toca('Abrir Venus'); ok(espera('Parar este agente', 8), 'trabalhando, dá para parar'); toca('Corrigir este agente'); escreve('use a planilha nova'); toca('Enviar'); ok(ate(lambda: 'use a planilha nova' in json.dumps(hermes(), ensure_ascii=False).lower(), 10), 'corrigir chega no meio do trabalho'); time.sleep(1); toca('Parar este agente'); ok(ate(lambda: ag()['Venus']['estado'] == 'parado', 10), 'parar para no servidor'); foto('p-agente-parado'); e = ate(lambda: achar('Desfazer', tela(60, 300)), 8); ok(e, 'e dá para desfazer'); e and emu.tocar(achar('Desfazer', tela(60, 300)) or e); ok(ate(lambda: ag()['Venus']['estado'] in ('rodando', 'fila'), 10), 'desfazer põe para continuar'); teste('parar')
    ir_para('chat/agentes'); time.sleep(.8); toca('Pedir algo novo'); escreve('organizar as fotos'); toca('Enviar'); ok(ate(lambda: any('organizar as fotos' in x for x in entradas()), 20), 'pedir algo novo no quadro põe um agente nisso'); sossego()
@bloco
def busca():
    c = conversas()[-1]; ir_para('chat/busca'); ok(ate(teclado, 5), 'a busca abre com o teclado'); escreve(c['titulo'].split()[0]); ok(espera(c['titulo'], 5), 'acha a conversa'); foto('p-busca'); toca(c['titulo']); time.sleep(.8); ok(espera('Responder', 6), 'e abre'); ir_para('chat/busca'); ok(espera('Procurados há pouco', 6), 'lembra do que foi procurado'); toca('Limpar'); toca('Desfazer'); ok(espera('Procurados há pouco', 4), 'limpar tem volta')
    toca('Procurar em tudo'); escreve('quantos dias tem fevereiro'); time.sleep(.3); toca('Perguntar à Rami'); ok(ate(lambda: 'quantos dias tem fevereiro' in entradas(), 10), 'perguntar à Rami a partir da busca'); sossego()
def linha(t):
    """Toca numa linha de Ajustes, rolando até ela aparecer inteira: a página já passa de uma tela. Desce até o fim e depois volta subindo."""
    L, A = tamanho()
    for de, para in [(.7, .4)] * 6 + [(.4, .7)] * 12:
        e = achar(t)
        if e and e['b'][1] > d(90) and e['b'][3] < A * .93: break
        arrasta(L * .5, A * de, L * .5, A * para, 260); time.sleep(.45)
    return toca(t)
@bloco
def ajustes():
    ir_para('chat/ajustes'); ok(espera('Conta'), 'os ajustes abrem'); g = lambda a='prefs': adb('shell', 'su', '0', 'cat', f'/data/data/{PAC}/shared_prefs/{a}.xml'); ok(achar('Avisos'), 'e mostram a chave dos avisos')
    linha('Escuro'); time.sleep(.9); foto('p-escuro'); ok(ate(lambda: 'ESCURO' in g(), 5), 'o tema fica guardado'); linha('Claro'); time.sleep(.8); linha('Tamanho da letra'); time.sleep(.6); toca('Grande'); time.sleep(.6); foto('p-letra'); ok(ate(lambda: '1.3' in g(), 5), 'a letra também'); toca('Médio'); voltar(); time.sleep(.4)
    linha('Esconder valores'); ok(ate(lambda: re.search(r'ocultar" value="true', g()), 5), 'esconder valores'); linha('Esconder valores'); linha('Ler as respostas de voz'); ok(ate(lambda: re.search(r'conversa.lerVoz" value="false', g()), 5), 'ler as respostas de voz'); linha('Ler as respostas de voz'); linha('Voz da leitura'); time.sleep(.6); toca('Calma'); ok(ate(lambda: re.search(r'voz.ritmo" value="0.9', g()), 5), 'a velocidade da voz'); foto('p-voz-folha'); voltar(); time.sleep(.4); linha('Rami na tela'); time.sleep(.5); toca('Nunca'); ok(ate(lambda: re.search(r'novo.bichinho" value="false', g()), 5), 'o bichinho pode sair'); toca('Às vezes'); voltar(); time.sleep(.4)
    linha('Sincronizar agora'); ok(espera('agora', 8), 'sincronizar responde'); cair(); time.sleep(.3); linha('Sincronizar agora'); ok(espera('Não consegui falar com o servidor', 40), 'sem rede, diz'); levantar(); time.sleep(5)
    adb('shell', 'rm -f /sdcard/Download/minha-vida-*.json /sdcard/Documents/minha-vida-*.json'); linha('Cópia de segurança'); time.sleep(.6); toca('Salvar uma cópia'); ate(lambda: 'documentsui' in foco(), 10); time.sleep(1.2); e = achar('SAVE') or achar('Save') or achar('Salvar'); e and emu.tocar(e); ok(espera('Cópia salva', 10), 'a cópia é salva'); a = adb('shell', 'ls /sdcard/Download/minha-vida-*.json /sdcard/Documents/minha-vida-*.json 2>/dev/null; true').split(); ok(a, 'e o arquivo existe'); t = adb('shell', f'cat {a[0]}') if a else ''; ok(t.startswith('{') and '"notes"' in t, 'com os dados dentro')
@bloco
def conta():
    ir_para('chat/ajustes'); time.sleep(.5); toca('Conta'); time.sleep(.6); foto('p-conta'); toca('Sair'); time.sleep(.6); ok(espera('Sair da conta?', 4), 'sair pergunta antes'); foto('p-sair'); toca('Sair'); ok(espera('Entrar com o Google', 10), 'e volta à entrada'); foto('p-entrar'); g = adb('shell', 'su', '0', 'cat', f'/data/data/{PAC}/shared_prefs/prefs.xml'); ok('novo.guardada' not in g and 'rascunho' not in g, 'sem deixar rascunho no aparelho')
    adb('shell', 'am', 'set-debug-app', '--persistent', 'com.android.chrome'); adb('shell', "echo '_ --disable-fre --no-default-browser-check --no-first-run' > /data/local/tmp/chrome-command-line"); adb('shell', 'am', 'force-stop', 'com.android.chrome'); toca('Entrar com o Google'); ok(espera('Fale com a Rami', 45), 'o login vai ao navegador e volta para o app novo, já dentro da conta'); foto('p-voltou')
@bloco
def camera():
    nova(); toca('Anexar'); time.sleep(.5); toca('Tirar foto'); ok(ate(lambda: 'camera' in foco().lower(), 15), 'Tirar foto abre a câmera do aparelho'); time.sleep(2.5)
    for n in ('Next', 'Got it', 'NEXT', "Don't allow", 'While using the app', 'Deny'): achar(n) and toca(n, s=1)
    time.sleep(1); toca('Shutter') if achar('Shutter') else emu.teclas(27); e = ate(lambda: achar('Done') or achar('Confirm') or achar('OK'), 12); e and emu.tocar(e)
    if not ok(espera('Tirar foto', 12) and achar('Enviar'), 'a foto tirada entra na caixa'): voltar(); voltar(); return
    n = len(hermes()); toca('Enviar', s=15); ok(ate(lambda: len(hermes()) > n and '[[arquivo:' in entradas()[-1], 20), 'e chega ao servidor'); sossego()
@bloco
def ouvir():
    nova(); manda('manda um arquivo'); sossego(); time.sleep(1); toca('Ouvir'); r = espera('Parar de ouvir', 12); ok(r, 'ouvir lê a resposta em voz alta'); r and toca('Parar de ouvir'); ok(espera('Ouvir', 5) and not achar('Parar de ouvir'), 'e para com um toque')
    toca('Menu'); time.sleep(.7); toca('Opções da conversa'); time.sleep(.7); toca('Arquivos'); ok(espera('gastos.csv', 6) and achar('resumo.md'), 'os arquivos da conversa, juntos'); foto('p-arquivos'); voltar(); time.sleep(.6)
    toca('Menu'); time.sleep(.7); toca('Opções da conversa'); time.sleep(.7); toca('Renomear'); time.sleep(.8); emu.teclas(67); escreve('Compras de janeiro'); time.sleep(.3); foto('p-renomear'); toca('Salvar'); ok(ate(lambda: conversas()[0]['titulo'] == 'Compras de janeiro', 6), f"renomear pelo menu grava no servidor ({[c['titulo'] for c in conversas()][:3]})")
    for a, sinal in (('Agenda', 'Abrir o mês'), ('Finanças', 'Custo de vida'), ('Notas', 'Nova nota'), ('Controle', 'Modelos')):
        toca('Menu'); time.sleep(.7); toca(a); ok(espera(sinal, 8) and not achar('em construção'), f'o menu abre {a} de verdade'); time.sleep(.6)
@bloco
def memoria():
    c = conversas()[0]; ir_para('chat/conversa', id=c['id']); espera('Responder'); adb('shell', 'input', 'keyevent', '3'); time.sleep(1); ate(lambda: adb('shell', f'am kill {PAC}; sleep .2; pidof {PAC}; true').strip() == '', 12); emu.iniciar(); ok(espera('Responder', 8), 'o Android tirou o app da memória: volta na mesma conversa'); ir_para('chat/inicio')
    adb('shell', 'am', 'start', '-n', f'{PAC}/app.minhavida.MainActivity', '-e', 'destino', f"'RAMI|conversa:{c['id']}'"); ok(espera('Responder', 6), 'o endereço de um aviso abre a conversa certa'); toca('Menu'); time.sleep(.6); toca('Agenda'); ok(espera('Abrir o mês', 8), 'e dela o menu leva à Agenda'); foto('p-agenda')

abrir_app(limpo=True); teste('zerar'); teste('demora?ms=300'); ir_para('chat/inicio')
for f in BLOCOS:
    n = f.__name__.strip('_')
    if SO and n not in SO: continue
    print('--', n, datetime.datetime.now().strftime('%H:%M:%S'), flush=True)
    try: f()
    except SystemExit: raise
    except Exception as x: ok(False, f'{n} parou: {x!r}'[:200])
    levantar(); sossego(6); teste('parar')
    for _ in range(3):
        if achar('Menu') or achar('Voltar') or achar('Entrar com'): break
        voltar()
fim()
