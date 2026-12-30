"""O app DE SEMPRE (módulo :app): fica na noite só porque é ele que sai se o novo precisar ser desfeito (MV_QUE=volta em publicar-app.sh). Entrar, gravar, sem rede, conversar, aprovar na tela, teclado e abrir cada área.
MV_APK=android/app/build/outputs/apk/debug/app-debug.apk ferramentas/bancada.sh usar python3 ferramentas/roteiros/essencial.py"""
from comum import *

@bloco
def entrar():
    ok('instala, abre e entra', abrir(limpo=True)); foto('01-hoje')
@bloco
def tarefa():
    tocar('Tarefas'); tocar('Pagar boleto sexta'); escrever('Prova essencial'); fechar_teclado(); tocar('Adicionar tarefa')
    ok('tarefa criada chega ao servidor', ate(lambda: [t for t in itens('tasks') if t['title'] == 'Prova essencial'])); foto('02-tarefa')
    tocar('Concluir Prova essencial'); ok('concluir grava', ate(lambda: [t for t in itens('tasks') if t['title'] == 'Prova essencial' and t['done']]))
    tocar('Desfazer'); ok('desfazer volta', ate(lambda: [t for t in itens('tasks') if t['title'] == 'Prova essencial' and not t['done']]))
@bloco
def sem_rede():
    cair(); tocar('Pagar boleto sexta'); escrever('Criada sem rede'); fechar_teclado(); tocar('Adicionar tarefa'); ok('aparece na hora', espera('Criada sem rede', 4)); ok('tentou enviar', tentou()); matar(); levantar()
    time.sleep(1); ok('ainda não subiu', not [t for t in itens('tasks') if t['title'] == 'Criada sem rede'])
    reabrir(); ok('reabre sem pedir login', espera('Tarefas') and not tem('Entrar com o Google')); ok('sobe uma vez quando a rede volta', ate(lambda: len([t for t in itens('tasks') if t['title'] == 'Criada sem rede']) == 1, 25))
@bloco
def conversa():
    tocar('Rami'); espera('RAMI.SYS'); tocar('Fale com a Rami'); ok('teclado abre', ate(teclado, 6))
    # o campo fica acima do teclado: o alto do teclado vem do próprio Android
    quieta(400); q = re.search(r'type=ime frame=\[\d+,(\d+)\]', adb('shell', 'dumpsys', 'window')); l = [x for x in ver().splitlines() if '[campo]' in x]; pe = int(re.findall(r'\d+', l[0])[3]) if l else 9999
    ok('campo da conversa acima do teclado', q and pe <= int(q[1]), f'pé {pe}, teclado {q and q[1]}'); foto('03-teclado')
    escrever('oi'); tocar('Enviar mensagem'); ok('a mensagem chega ao Hermes', ate(lambda: any('oi' in r['input'] for r in hermes()))); fechar_teclado()
    ok('a resposta aparece', espera('Mais opções da resposta', 15)); foto('04-resposta')
@bloco
def aprovar_na_tela():
    n = len(decisoes())
    for pedido, botao, frase in (('pode aprovar isso', 'Aprovar', 'Pasta apagada'), ('aprovar outra vez', 'Negar', 'não apaguei nada')):
        tocar('Fale com a Rami'); escrever(pedido); tocar('Enviar mensagem'); fechar_teclado(); ok(f'{botao}: o cartão aparece com o comando', espera('quer rodar este comando', 15) and tem('rm -rf ~/rascunhos')); foto('05-cartao-' + botao.lower())
        tocar(botao); ok(f'{botao}: a Rami segue', espera(frase, 15))
@bloco
def aprovar_na_tela_sem_servidor():
    """Sem conseguir enviar, o cartão não pode dizer que aprovou; e o mesmo botão vale quando a rede volta."""
    n = len(decisoes()); tocar('Fale com a Rami'); escrever('pode aprovar isso'); tocar('Enviar mensagem'); fechar_teclado(); espera('quer rodar este comando', 15); cair(); tocar('Aprovar'); ok('tentou enviar', tentou())
    quieta(600, 5); ok('não diz que aprovou, e o botão continua', not tem('APROVADO') and tem('Aprovar'), ver()[-900:]); foto('06-sem-servidor'); levantar(); ok('nada foi aprovado', decisoes()[n:] == [], decisoes()[n:]); time.sleep(1); tocar('Aprovar'); ok('com o servidor de volta, aprova uma vez', ate(lambda: decisoes()[n:] == ['once'], 10), decisoes()[n:])
@bloco
def areas():
    for a, t in (('HOJE', 'Hoje'), ('AGENDA', 'Agenda'), ('MAIS', 'Finanças'), ('FINANCAS', 'Finanças'), ('HABITOS', 'Hábitos'), ('NOTAS', 'Notas'), ('ESTUDOS', 'Estudos'), ('ZZZ', 'ZZZ'), ('PLANOS', 'Planos'), ('AJUSTES', 'Ajustes'), ('BUSCA', 'Buscar')):
        ir(a + '|'); ok('abre ' + a, espera(t, 8)); foto('10-' + a.lower())
fim()
