#!/usr/bin/env python3
"""Comando congelado pelo vigia, com prazo no Hermes: usa o código de verdade do Hermes instalado, num processo à parte, com pasta descartável.
Rode com o Python do Hermes: ~/.hermes/installs/*/environments/*/venv/bin/python3 tools/test/memoria_plugin_test.py"""
import importlib.util, json, os, shutil, sys, tempfile, threading, time
RAIZ = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
D = tempfile.mkdtemp(prefix='prova-plugin-', dir=os.environ.get('TMPDIR')); ESTADO = f'{D}/estado.json'
os.environ.update(HERMES_HOME=D, MINHA_VIDA_MEMORIA=ESTADO)
sys.path.insert(0, os.path.expanduser('~/.hermes/hermes-agent'))
from terminal_backends import local
from terminal_backends.process_registry import process_registry
from tools.terminal_tool_background import yield_to_background_handler
s = importlib.util.spec_from_file_location('mvm', f'{RAIZ}/hermes/minha-vida-memoria/__init__.py'); plug = importlib.util.module_from_spec(s); s.loader.exec_module(plug)
UID = os.getuid(); FATIA = f'/sys/fs/cgroup/user.slice/user-{UID}.slice/user@{UID}.service/provacaixa.slice'
falhas, n = [], 0

def confere(nome, ok, extra=''):
    print(('ok    ' if ok else 'FALHA ') + nome, '' if ok else extra, flush=True)
    if not ok: falhas.append(nome)
def escopar(args, env):  # o que o Hermes faz quando é o serviço de verdade, mas na fatia da prova
    global n
    n += 1; u = f'prova-fg-{os.getpid()}-{n}'
    return ['systemd-run', '--user', '--scope', '--quiet', '--collect', '--slice=provacaixa.slice', f'--unit={u}', '--', *args], u + '.scope', env
local._foreground_scope_argv = escopar
def congelar(u, v):
    with open(f'{FATIA}/{u}/cgroup.freeze', 'w') as f: f.write(str(v))
def rodar(nome, prazo, com_plugin, parado):
    """Comando de 4 s, congelado depois de 1 s por `parado` segundos."""
    arq, r = f'{D}/{nome}', {}
    cmd = f'for i in 1 2 3 4 5 6 7 8; do echo $i >> {arq}; sleep .5; done; echo fim >> {arq}'
    env = local.LocalEnvironment(cwd=D, timeout=60); u = f'prova-fg-{os.getpid()}-{n + 1}.scope'
    h = yield_to_background_handler(command=cmd, env_type='local', cwd=D, effective_task_id='t', task_id='t', session_key='')
    t = threading.Thread(target=lambda: r.update(env.execute(cmd, timeout=prazo, yield_handler=h))); t0 = time.time(); t.start(); time.sleep(1.2)
    congelar(u, 1); des = time.time(); fim = des + parado; pedidos = set()
    while time.time() < fim:
        with open(ESTADO + '.n', 'w') as f: json.dump({'em': time.time(), 'congelados': {u: des}}, f)
        os.replace(ESTADO + '.n', ESTADO)
        if com_plugin: plug.passar(pedidos)
        time.sleep(.3)
    ja = not t.is_alive(); tarde = time.time() - t0
    if os.path.exists(f'{FATIA}/{u}'): congelar(u, 0)
    os.unlink(ESTADO); t.join(20)
    ate = time.time() + 8
    while time.time() < ate and 'fim' not in open(arq).read(): time.sleep(.2)
    return r, open(arq).read().split(), ja, pedidos

r, l, *_ = rodar('sem', 5, False, 8)
confere('sem o complemento: o Hermes encerra o comando congelado quando o prazo acaba (é o problema)', r.get('returncode') == 124 and 'fim' not in l, (r, l))
r, l, ja, _ = rodar('com', 5, True, 8)
confere('com o complemento: o comando passa para segundo plano, sem prazo', bool(r.get('yielded_session_id')) and ja, r)
confere('e termina inteiro depois da pausa', l == [*'12345678', 'fim'], l)
s = process_registry.get(r['yielded_session_id']) if r.get('yielded_session_id') else None
ate = time.time() + 8
while s and not s.exited and time.time() < ate: time.sleep(.2)
confere('o Hermes vê o fim dele, com código 0', bool(s) and s.exited and s.exit_code == 0, s)
r, l, ja, p = rodar('curta', 120, True, 3)
confere('pausa curta com prazo folgado não muda nada: o comando termina onde estava', r.get('returncode') == 0 and not p and l[-1] == 'fim', (r, l, p))
with open(ESTADO, 'w') as f: json.dump({'em': time.time() - 60, 'congelados': {'x.scope': 0}}, f)
confere('estado velho (vigia caído) não vale', plug.congelados(time.time()) == {})
shutil.rmtree(D, ignore_errors=True)
print(f'{len(falhas)} falhas' if falhas else 'tudo certo'); sys.exit(bool(falhas))
