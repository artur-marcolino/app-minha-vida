"""O pico esperado de cada trabalho no PC do Artur, tirado do registro. python3 -I tools/test/pc_pico_test.py"""
import json, os, sys, tempfile
sys.path.insert(0, os.path.join(os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__)))), 'ferramentas/pc')); import pc
A, B, C = ':novo:assembleDebug', ':desktop:test', ':nucleo:test'
L = [dict(resultado='passou', tarefas=[A], detalhe='fim 0; 15 s, pico 800 MB, sobraram no mínimo 7000 MB'), dict(resultado='passou', tarefas=[A], detalhe='fim 0; 174 s, pico 3300 MB, sobraram no mínimo 5400 MB'),
     dict(resultado='falhou', tarefas=['--continue', A, B, C], detalhe='fim 1; 460 s, pico 3900 MB, sobraram no mínimo 4500 MB, olhada; comecei, com 8400 MB livres'), dict(resultado='passou', tarefas=[A, B, C], detalhe='fim 0; pico 6200 MB, sobraram no mínimo 4100 MB; comecei, com 10300 MB livres'),
     dict(resultado='voltou', tarefas=[B], motivo='parei: jogo aberto; pico 100 MB'), dict(resultado='voltou', tarefas=[':x:y'], motivo='parei: chegou ao teto de 2000 MB, pico 2005 MB'), dict(resultado='passou', tarefas=['msi'], detalhe='pico 900 MB')]
with tempfile.NamedTemporaryFile('w', suffix='.jsonl') as f:
    f.write('\n'.join(map(json.dumps, L)) + '\nlinha estragada\n'); f.flush(); p = lambda *t: pc.pico_esperado(t, f.name)
    for nome, veio, era in (('o maior já visto, não o último nem o do que já estava pronto', p(A), 3795), ('a rodada com 9 GB livres faz mais coisa junta: não conta', p('--continue', C, B, A), 4485), ('trabalho dentro de um maior: vale o do maior', p(B, '--tests', 'x.Y'), 4485),
                            ('bateu no teto: da próxima vez pede mais', p(':x:y'), 2306), ('nunca visto: não inventa', p(':z:z'), None), ('sem tarefa do Gradle: não inventa', p('msi'), None)):
        print('ok   ' if veio == era else 'FALHA', nome, '' if veio == era else (veio, era)); assert veio == era
assert pc.pico_esperado([A], '/nao/existe') is None

# os lugares: o segundo só com o modo pesado ligado e quando este trabalho cabe; senão, espera o primeiro em vez de voltar para o notebook
import fcntl, threading, time
with tempfile.TemporaryDirectory() as d:
    pc.FILAS, pc.PESADO, pc.DESLIGADO = d, d + '/pc-pesado', d + '/x'; pc.notebook_livre = lambda: False; cabe = [False]; pc.cabe_la = lambda n, t: cabe[0]; a = pc.vez(); assert pc.LUGAR == ''
    try: pc.vez(limite=3); raise SystemExit('FALHA: sem modo pesado achou lugar')
    except pc.Nao: print('ok    sem modo pesado, um por vez')
    open(pc.PESADO, 'w').write('2'); threading.Timer(4, a.close).start(); t = time.monotonic(); b = pc.vez(limite=30); assert pc.LUGAR == '' and time.monotonic() - t >= 3; print('ok    não cabe no segundo: espera o primeiro')
    cabe[0] = True; time.sleep(.1); c = pc.vez(limite=30); assert pc.LUGAR == '2'; print('ok    cabe: vai no segundo')
print('10 ok, 0 falhas')
