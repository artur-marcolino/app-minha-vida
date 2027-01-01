"""A prioridade da voz vale de verdade? O mesmo motor em dois lugares, com o processador cheio de trabalho na fatia dos agentes: o serviço (voz.slice) e uma cópia dentro da fatia dos agentes,
que é onde a prova de 30/12/2026 rodou sem querer. Uso: python3 ferramentas/voz/prioridade.py [rodadas]   (uns 40 s; ocupa o processador inteiro)"""
import http.client, json, os, socket, statistics as S, subprocess, sys, time
RAIZ = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__)))); RUN = os.environ.get('XDG_RUNTIME_DIR', f'/run/user/{os.getuid()}'); N = int(sys.argv[1]) if len(sys.argv) > 1 else 40; CPUS = os.cpu_count()
FRASES = ['Oi, Artur.', 'Já arrumei as suas tarefas de amanhã, e são só três, então nem vem com drama.', 'Hoje tem dentista às quatro da tarde.', 'Quer abrir a primeira agora, ou prefere correr dela?']
class C(http.client.HTTPConnection):
    def __init__(self, s): super().__init__('voz', timeout=60); self.s = s
    def connect(self): self.sock = socket.socket(socket.AF_UNIX); self.sock.connect(self.s)
def pede(s, t):
    c = C(s); a = time.monotonic(); c.request('POST', '/falar', json.dumps({'texto': t})); r = c.getresponse(); r.read(1); um = time.monotonic() - a; r.read(); return um * 1000
def linha(l): l = sorted(l); return f'mediana {S.median(l):.0f} ms, 9 em 10 até {l[int(len(l) * .9)]:.0f}, pior {l[-1]:.0f}'
copia = RUN + '/voz-copia.sock'; servico = RUN + '/minha-vida-voz.sock'
def nos_agentes(nome, *c): return subprocess.Popen(['systemd-run', '--user', '--scope', '--quiet', '--collect', '--slice=agentes.slice', f'--unit=voz-prova-{nome}-{os.getpid()}', *c])
p = [nos_agentes('copia', os.path.expanduser('~/servidor/voz/venv/bin/python'), '-I', RAIZ + '/servidor/voz/motor.py', copia)]
try:
    while not os.path.exists(copia): time.sleep(.1)
    for s in (servico, copia): [pede(s, FRASES[1]) for _ in range(3)]
    def rodada(): r = {servico: [], copia: []}; [r[s].append(pede(s, FRASES[i % 4])) for i in range(N) for s in ((servico, copia) if i % 2 else (copia, servico))]; return r
    r = rodada(); print(f'como está agora (carga {os.getloadavg()[0]:.1f}):\n  serviço: {linha(r[servico])}\n  dentro dos agentes: {linha(r[copia])}', flush=True)
    p.append(nos_agentes('carga', 'bash', '-c', f'for i in $(seq {CPUS * 3}); do timeout 90 sh -c "while :; do :; done" & done; wait')); time.sleep(3)
    r = rodada(); print(f'processador cheio, {CPUS * 3} trabalhos dos agentes em {CPUS} núcleos:\n  serviço: {linha(r[servico])}\n  dentro dos agentes: {linha(r[copia])}')
    pid = subprocess.run(['systemctl', '--user', 'show', '-p', 'MainPID', '--value', 'minha-vida-voz'], capture_output=True, text=True).stdout.strip(); print('o serviço mora em', open(f'/proc/{pid}/cgroup').read().strip().split('.service/')[-1])
finally:
    for n in ('copia', 'carga'): subprocess.run(['systemctl', '--user', 'stop', f'voz-prova-{n}-{os.getpid()}.scope'], capture_output=True)
    if os.path.exists(copia): os.unlink(copia)
