"""Quanto o app do celular demora, do fim da fala dele à voz dela: a voz da Rami de verdade contra a do aparelho, alternadas, no mesmo app. Não é prova: só mede (MV_NOTA dá nome à linha).
MV_ANDROID=voz MV_DITADO=8798 MV_VOZ=1 ferramentas/bancada.sh usar python3 ferramentas/roteiros/voz_medir.py [trocas por bloco] [Celular|Notebook] [pasta para o som]
Relógio: as marcas do app de teste ("fala acabou" e "voz", dadas quando o som é entregue à caixa). O som do app sai pela porta de controle do emulador e fica gravado na pasta."""
import os, sys
PY = os.path.expanduser('~/Android/voz/venv/bin/python')
if sys.prefix != os.path.expanduser('~/Android/voz/venv'): os.execv(PY, [PY, *sys.argv])
if os.environ.get('MV_ANDROID') != 'voz': print('só no emulador de voz (MV_ANDROID=voz): nada foi medido'); sys.exit(3)
import json, statistics as S, urllib.parse, wave
sys.argv, ARGS = sys.argv[:1], sys.argv[1:]; os.environ['MV_SO'] = 'nenhum'
AQUI = os.path.dirname(os.path.abspath(__file__)); sys.path[:0] = [AQUI, AQUI + '/../voz']
import medir
from novo_comum import *
M = dict(globals()); exec(compile(open(AQUI + '/novo_voz.py').read().split('\nabrir_app(limpo=True)')[0].split("nada foi testado'); sys.exit(3)\n", 1)[1], 'novo_voz.py', 'exec'), M)   # as mãos do roteiro da voz, sem rodar os pedaços dele
falar, entrar, marcas, ate = M['falar'], M['entrar'], M['marcas'], M['ate']
from som import Som
N = int(ARGS[0]) if ARGS else 5; QUEM = ARGS[1] if len(ARGS) > 1 else 'Celular'; PASTA = ARGS[2] if len(ARGS) > 2 else os.path.expanduser('~/Android/filas/fotos/voz-celular'); os.makedirs(PASTA, exist_ok=True)
RESPOSTAS = [l.split('"') for l in open(AQUI + '/voz.pc.sh') if l.startswith('RESPOSTAS=(')][0][1::2]
abrir_app(limpo=True); adb('shell', 'pm', 'grant', PAC, 'android.permission.RECORD_AUDIO'); emu.iniciar(); time.sleep(1); som = Som(); R = {'Da Rami': [], 'Do aparelho': []}
def escolher(q): ir_para('chat/ajustes'); espera('Voz da conversa', 8); toca('Voz da conversa'); espera(q, 5); toca(q); time.sleep(.6); voltar()
for bloco_, q in enumerate(['Da Rami', 'Do aparelho', 'Do aparelho', 'Da Rami']):
    escolher(q); entrar(QUEM); de = time.time()
    if not achar('Quem ouve: ' + QUEM): print('quem ouve não é o', QUEM)
    for i in range(N):
        k = (i + bloco_ * N) % 11; teste('resposta?' + urllib.parse.urlencode({'texto': RESPOSTAS[k]})); adb('logcat', '-c'); falar(medir.PERGUNTAS[k])
        m = ate(lambda: (lambda x: x if any(o == 'voz' for _, o in x) else None)(marcas()), 25)
        if not m: print('sem voz:', q, medir.PERGUNTAS[k], marcas()[-5:]); espera('Pode falar', 20); continue
        t = {o: a for a, o in reversed(m)}; R[q].append(dict(s=round((t['voz'] - t['fala acabou']) / 1000, 2), frase=round((t['voz'] - t['primeira frase']) / 1000, 2) if 'primeira frase' in t else None, carga=round(os.getloadavg()[0], 1))); print(q, R[q][-1], flush=True)
        espera('Pode falar', 40); time.sleep(.6)
    ate_ = time.time(); b = b''.join(p for t, p in list(som.caixa) if de <= t <= ate_)
    with wave.open(f'{PASTA}/{bloco_ + 1}-{q.split()[-1].lower()}.wav', 'wb') as w: w.setparams((1, 2, 16000, 0, 'NONE', '')); w.writeframes(b)
    toca('Fechar'); espera('Responder', 6)
teste('resposta')
with open(PASTA + '/medidas.jsonl', 'a') as f: f.write(json.dumps({'em': time.strftime('%F %T'), 'nota': os.environ.get('MV_NOTA', ''), 'quem_ouve': QUEM, **R}, ensure_ascii=False) + '\n')
for q, l in R.items():
    s = sorted(x['s'] for x in l); print(f"{q}: {len(s)} trocas, mediana {S.median(s):.2f} s, de {s[0]:.2f} a {s[-1]:.2f} | da frase pronta à voz: mediana {S.median([x['frase'] for x in l if x['frase'] is not None]):.2f} s | carga mediana {S.median([x['carga'] for x in l])}")
