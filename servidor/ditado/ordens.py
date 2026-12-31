"""Ordem curta por cima da voz da Rami: "chega", "pode parar", "calma aí". O reconhecedor do ditado não sabe em que língua está e, num som curto, inventa: tosse vira "Thank you", e "Para" vira "Oh".
Este só conhece as palavras daqui (lista fechada): o resto é barulho. Medido em 31/12/2026: nenhum alarme em 114 barulhos gravados (tosse, espirro, porta, riso, teclado, cachorro) e 40 concordâncias; entendeu 28 de 40 ordens (4 vozes sintéticas).
"Para" sozinho, nenhuma de 4: é som curto demais.
Vosk, vosk-model-small-pt-0.3 (Alpha Cephei), Apache 2.0, no processador; o som não sai daqui e não é guardado."""
import json

ORDENS = {'para', 'pare', 'chega', 'espera', 'peraí', 'calma', 'cala', 'parar'}
LISTA = ['para', 'pare', 'chega', 'espera', 'peraí', 'calma', 'cala a boca', 'pode parar', 'rami', 'não', 'aí', '[unk]']
CERTEZA, NOME, HZ, MAXIMO = .4, .6, 16000, 5          # MAXIMO: segundos; depois disso já é uma fala, e quem decide é o texto dela


def escolher(palavras):
    """palavras = [(palavra, certeza)]. A ordem que há ali, ou ''."""
    return next((w for w, c in palavras if w in ORDENS and c >= CERTEZA or w == 'rami' and c >= NOME), '')  # chamar pelo nome por cima da voz dela também a cala: em "Para, Rami" o nome é o que melhor se ouve


class Ordens:
    def __init__(self, pasta):
        import vosk
        vosk.SetLogLevel(-1); self.vosk, self.m, self.lista = vosk, vosk.Model(str(pasta)), json.dumps(LISTA, ensure_ascii=False)

    def ouvir(self, som):
        """som = PCM de 16 bits, 16 kHz, desde que ele abriu a boca."""
        if not 0 < len(som) <= MAXIMO * HZ * 2: return ''
        r = self.vosk.KaldiRecognizer(self.m, HZ, self.lista); r.SetWords(True); r.AcceptWaveform(bytes(6400) + som + bytes(16000))
        return escolher([(w['word'], w['conf']) for w in json.loads(r.FinalResult()).get('result', [])])
