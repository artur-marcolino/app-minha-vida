"""Da fala dele à voz dela, medido no som: o que entrou no microfone virtual (canal esquerdo) e o que saiu do programa (canal direito), no mesmo relógio. Rode com ~/Android/voz/venv/bin/python.
  medir.py falas <pasta>             gera as perguntas (fala sintética, nunca a do dono)
  medir.py ler <gravação.wav> [nome] uma linha por troca: do fim da fala dele até a voz dela, e os silêncios de mais de 0,3 s dentro da resposta. Os bipes do app (0,06 e 0,11 s) não contam como voz"""
import json, os, statistics as S, sys, wave
import numpy as np
PERGUNTAS = ['Oi Rami, tudo bem com você?', 'O que eu tenho para fazer hoje?', 'Quanto eu gastei no mercado este mês?', 'Me lembra de comprar café amanhã cedo.', 'Que horas começa a minha aula?', 'Qual é a capital da Austrália?', 'Você acha que eu devia dormir mais cedo?', 'Me conta uma coisa curiosa sobre o mar.',
             'Quantos dias faltam para o feriado?', 'Que cor combina com azul?', 'Preciso levar guarda chuva hoje?']
def trechos(x, hz, limiar, junta, minimo):
    """[(começo, fim)] em segundos, do que passa do limiar; silêncio menor que junta não separa, trecho menor que minimo não conta."""
    n = hz // 100; e = np.sqrt((x[:len(x) // n * n].reshape(-1, n).astype(np.float64) ** 2).mean(1)); l = []
    for i in np.flatnonzero(e > limiar):
        if l and i - l[-1][1] <= junta * 100: l[-1][1] = i + 1
        else: l.append([i, i + 1])
    return [(a / 100, b / 100) for a, b in l if b - a >= minimo * 100]
def ler(arq):
    with wave.open(arq) as w: hz = w.getframerate(); x = np.frombuffer(w.readframes(w.getnframes()), '<i2').reshape(-1, 2)
    ele, ela = trechos(x[:, 0], hz, 150, 1.2, .3), trechos(x[:, 1], hz, 150, .12, .13); r = []
    for i, (a, b) in enumerate(ele):
        ate = ele[i + 1][0] if i + 1 < len(ele) else len(x) / hz; l = [t for t in ela if b < t[0] < ate]
        if l: r.append(dict(s=round(l[0][0] - b, 2), buracos=[round(l[k + 1][0] - l[k][1], 2) for k in range(len(l) - 1) if l[k + 1][0] - l[k][1] > .3], fala=round(l[-1][1] - l[0][0], 1)))
        else: r.append(dict(s=None, buracos=[], fala=0))
    return r
def resumo(nome, r):
    if not any(t['s'] is not None for t in r): return f'{nome}: nenhuma troca de {len(r)} teve voz'
    s = sorted(t['s'] for t in r if t['s'] is not None); b = [x for t in r for x in t['buracos']]
    return f"{nome}: {len(s)} de {len(r)} trocas | mediana {S.median(s):.2f} s, de {s[0]:.2f} a {s[-1]:.2f} | silêncios de mais de 0,3 s no meio: {len(b)}" + (f" (o maior {max(b):.2f} s)" if b else '')
if __name__ == '__main__':
    if sys.argv[1] == 'falas':
        sys.path.insert(0, os.path.dirname(os.path.abspath(__file__))); from falar import falar, gravar
        os.makedirs(sys.argv[2], exist_ok=True)
        for i, p in enumerate(PERGUNTAS):
            a = f'{sys.argv[2]}/{i:02}.wav'
            if not os.path.exists(a): gravar(a, *falar(p))
    else:
        r = ler(sys.argv[2]); print(json.dumps(r, ensure_ascii=False)); print(resumo(sys.argv[3] if len(sys.argv) > 3 else 'medida', r))
