"""Ditado: falar escreve na caixa, sem áudio anexado; pausa, rede fora, servidor recusando, sair no meio, dois toques, cancelar e enviar. O som é silêncio (o emulador não tem microfone) e o servidor de teste "ouve" uma palavra a cada meio segundo."""
from comum import *
import emu as _emu

FALA = 'um dois três quatro cinco seis sete oito nove dez onze doze treze catorze quinze dezesseis dezessete dezoito dezenove vinte'.split()
def caixa(): return ver().split('C:\\HUB>')[-1].split('{')[0] # só a caixa de escrever: a conversa em cima repete as palavras
def dito():
    """As palavras do ditado que estão na tela, na ordem."""
    m = re.search(r'\b[Uu]m((?: (?:' + '|'.join(sorted(FALA, key=len, reverse=True)) + r'))*)', caixa()); return ('um' + m.group(1)).split() if m else []
def certo(p): return p == [FALA[i % len(FALA)] for i in range(len(p))]
def estado(q=''): return teste('ditado' + q)
def vazia():
    """A caixa vazia: o que sobrou do pedaço anterior vai embora como mensagem."""
    if re.search(r'\w', re.sub(r'\(.*?\)|\[campo\]|Fale com a Rami', '', caixa())): time.sleep(.8); tocar('Enviar mensagem'); quieta(600); sossegado() # logo depois do ditado, Enviar não aceita toque
    fechar_teclado(); return espera('Ditar', 8)
def duplo(t): e = _emu.parado(t); b = e['b']; _emu.leitor_diz(f'tocar {(b[0] + b[2]) // 2} {(b[1] + b[3]) // 2} 2 40')
def pronto(): return espera('Ditar', 15)
def comecar(): return tocar('Ditar') and espera('Parar o ditado', 8)

@bloco
def permissao():
    abrir(limpo=True); adb('shell', 'pm', 'revoke', PACOTE, 'android.permission.RECORD_AUDIO'); reabrir(); ir('RAMI|'); estado('?zerar=1'); tocar('Ditar'); ok('pede a permissão', ate(lambda: 'permission' in foco().lower(), 10), foco())
    tocar("Don't allow") or tocar('Don’t allow'); ok('recusada, diz onde liberar', espera('Sem permissão', 8)); foto('01-sem-permissao'); adb('shell', 'pm', 'grant', PACOTE, 'android.permission.RECORD_AUDIO'); reabrir(); ir('RAMI|')
@bloco
def falar_escreve():
    estado('?zerar=1'); vazia(); tocar('Fale com a Rami'); escrever('Antes'); fechar_teclado(); ok('começa', comecar()); a = ate(lambda: len(dito()) >= 3 and len(dito()), 12); foto('02-ouvindo'); b = ate(lambda: len(dito()) > (a or 99), 6)
    ok('as palavras aparecem durante a fala', a and b); ok('o que estava escrito fica', 'Antes um' in caixa()); time.sleep(6); ok('pausa não encerra', tem('Parar o ditado')); tocar('Parar o ditado'); ok('termina', pronto()); foto('03-parou')
    ok('nenhuma palavra perdida nem repetida', ate(lambda: len(dito()) > 10 and certo(dito()), 4), dito()); ok('nada anexado e nada enviado', not tem('Mensagem de voz') and not [r for r in hermes() if 'um dois' in str(r['input'])]); tocar('Enviar mensagem')
    ok('vai como texto comum, só com o toque', ate(lambda: [r for r in hermes() if 'Antes um dois' in str(r['input']) and '[[arquivo' not in str(r['input'])], 12))
@bloco
def rede_cai():
    sossegado(); estado('?zerar=1'); ok('começa', comecar()); ate(lambda: len(dito()) >= 3, 12); cair(); ok('avisa que está sem conexão', espera('Sem conexão', 30)); a = len(dito()); foto('04-sem-rede'); ok('o que apareceu fica', a >= 3); time.sleep(3); tocar('Parar o ditado')
    ok('parado e sem rede, espera', espera('Escrevo o resto quando voltar', 8)); foto('05-esperando'); levantar(); ok('termina quando a rede volta', pronto()); ok('a fala de quando estava sem rede entrou', ate(lambda: len(dito()) > a + 3 and certo(dito()), 4), (a, dito()))
@bloco
def servidor_recusa():
    vazia(); estado('?zerar=1'); comecar(); ate(lambda: len(dito()) >= 3, 12); estado('?falhar=5'); ok('diz que falhou', espera('Tentar de novo', 25)); a = dito(); foto('06-falhou'); ok('o texto continua', len(a) >= 3)
    tocar('Tentar de novo'); ok('de novo, termina', pronto()); ok('sem perder palavra', ate(lambda: len(dito()) > len(a) and certo(dito()), 4), dito())
    estado('?zerar=1'); vazia(); comecar(); ate(lambda: len(dito()) >= 6, 12); estado('?esquecer=1'); n = len(dito()); ate(lambda: len(dito()) > n + 3, 10); tocar('Parar o ditado'); pronto(); ok('servidor reiniciado no meio: nada some nem repete', ate(lambda: len(dito()) > n + 3 and certo(dito()), 4), dito())
@bloco
def sair_no_meio():
    vazia(); estado('?zerar=1'); comecar(); ate(lambda: len(dito()) >= 3, 12); casa(); time.sleep(3); s = estado()['som']; time.sleep(2); ok('fora do app o microfone fecha', estado()['som'] == s); reabrir(); ok('na volta o texto está lá', pronto() and ate(lambda: len(dito()) >= 3 and certo(dito()), 4), dito())
    comecar(); time.sleep(1.5); tocar('Agenda'); espera('Hoje'); ate(lambda: estado()['sessoes'] >= 0, 2); tocar('Rami'); tem('CONVERSAS RECENTES') and tocar('Um dois três'); ok('ditando e trocando de aba: o texto está lá, e o microfone fechou', pronto() and ate(lambda: len(dito()) >= 3, 8), caixa()); matar(); reabrir(); ir('RAMI|'); ok('e depois de o app ser morto', ate(lambda: len(dito()) >= 3, 12))
@bloco
def dois_toques_e_cancelar():
    vazia(); estado('?zerar=1'); duplo('Ditar'); time.sleep(3); ok('dois toques rápidos: termina parado, sem enviar', tem('Ditar') and not tem('Parar o ditado')); vazia()
    n = len(hermes()); comecar(); ate(lambda: len(dito()) >= 2, 12); e = _emu.parado('Parar o ditado')['b']; x, y = (e[0] + e[2]) // 2, (e[1] + e[3]) // 2; _emu.leitor_diz(f'tocar {x} {y} 1 40'); [(_emu.leitor_diz(f'tocar {x} {y} 1 40'), time.sleep(.2)) for _ in range(1)]; time.sleep(3); ok('tocar duas vezes em Parar não envia', len(hermes()) == n); tem('Parar o ditado') and tocar('Parar o ditado'); pronto(); vazia()
    tocar('Fale com a Rami'); escrever('Rascunho meu'); fechar_teclado(); comecar(); ate(lambda: len(dito()) >= 3, 12); tocar('Cancelar o ditado'); ok('cancelar volta ao texto de antes', pronto() and ate(lambda: 'Rascunho meu' in caixa() and not dito(), 4)); ok('o servidor esquece o som', ate(lambda: estado()['apagadas'], 5)); foto('07-cancelou')
@bloco
def enviar_no_meio():
    vazia(); estado('?zerar=1'); comecar(); ate(lambda: len(dito()) >= 4, 12); n = len(dito()); tocar('Enviar mensagem'); ok('Enviar espera a última palavra e manda', ate(lambda: [r for r in hermes() if re.search(r'^Um dois três quatro', str(r['input']))], 15)); ok('a caixa fica vazia', ate(lambda: not dito(), 8))
fim()
