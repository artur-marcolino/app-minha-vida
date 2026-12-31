"""Quanto o app pesa no celular, por passo, com os gestos de sempre: Java, código nativo, desenho (Graphics) e o cache do desenhista do Android.
  ferramentas/bancada.sh roteiros novo_memoria
No emulador quem desenha é o processador: a parte da placa serve para ver se cresce, não quanto é no celular dele."""
import re, time
from novo_comum import *
L, A = tamanho(); V = {}
def medir(nome):
    time.sleep(2); m = adb('shell', 'dumpsys', 'meminfo', PAC); g = adb('shell', 'dumpsys', 'gfxinfo', PAC)
    n = lambda k: int((re.search(k + r':\s+(\d+)', m) or [0, 0])[1]) // 1024
    cache = re.search(r'Total GPU memory usage:\s*\n\s*(\d+) bytes', g) or re.search(r'Total memory usage:\s*\n?\s*(\d+) bytes', g); teto = re.search(r'Max (?:Resource|Cache)[^\d]*([\d.]+)', g)
    V[nome] = {'total': n('TOTAL PSS'), 'java': n('Java Heap'), 'nativo': n('Native Heap'), 'desenho': n('Graphics'), 'cache': int(cache[1]) >> 20 if cache else None, 'teto': teto[1] if teto else None}
    print(f'  {nome}: {V[nome]}', flush=True); return V[nome]
teste('zerar'); teste('demora?ms=0'); i = http('POST', '/api/hermes/conversas', {})['id']
for n in range(12): http('POST', f'/api/hermes/conversas/{i}/enviar', {'texto': 'me manda um arquivo grande' if n % 2 else 'Me mostra markdown', 'modoDaConversa': True}); teste('apressar')
for _ in range(80):
    if teste('sossego')['livre']: break
    teste('apressar'); time.sleep(.5)
abrir_app(limpo=True); time.sleep(3); antes = medir('aberto')
def conversa(): adb('shell', 'am', 'start', '-n', f'{PAC}/app.minhavida.MainActivity', '-e', 'destino', f"'RAMI|conversa:{i}'"); time.sleep(1.5)
def rolar():
    for _ in range(6): arrasta(L // 2, A * .35, L // 2, A * .75, 90); time.sleep(.4)
    for _ in range(6): arrasta(L // 2, A * .75, L // 2, A * .35, 90); time.sleep(.4)
def volta():
    conversa(); rolar()
    for t in ('agenda/inicio', 'financas/inicio', 'notas/inicio', 'chat/agentes', 'controle/geral'): ir_para(t); time.sleep(.6)
for k in range(1, 5): volta(); ultima = medir(f'volta {k}')
conversa(); foto('memoria-conversa'); time.sleep(20); medir('parado')
print('gfxinfo:', '\n'.join(x for x in adb('shell', 'dumpsys', 'gfxinfo', PAC).splitlines() if re.search(r'(?i)cache|memory|bytes|pipeline', x))[:1500])
meio = V['volta 2']
ok(antes['total'] > 30, 'a medida leu o app')
ok(ultima['total'] <= meio['total'] * 1.25, f"não cresce a cada volta ({meio['total']} MB na segunda, {ultima['total']} na quarta)")
fim()
