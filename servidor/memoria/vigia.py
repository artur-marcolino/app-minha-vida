#!/usr/bin/env python3
"""Vigia da memória do notebook. Roda sempre (minha-vida-memoria.service), olha a cada segundo e faz três coisas:

1. Caixa: o que os agentes rodam nasce em agentes.slice pelos complementos do systemd (caixa-*.conf). O que escapa é puxado para dentro aqui:
   o Chrome aberto por um agente (ele pede ao systemd um lugar só dele), o que nasce dentro do serviço do Hermes (execute_code, servidores MCP)
   e serviço avulso de systemd-run. O Chrome do dono não tem as marcas do Hermes e nunca é tocado.
2. Navegador esquecido: quem abriu já saiu e ninguém está conectado, ou parado há muito tempo. Fecha.
3. Memória baixa: primeiro manda para o disco a memória parada da caixa; se não basta, congela o agente que mais pesa (nada é morto) e solta
   quando a memória volta. Só se nem assim houver memória, e com tudo já congelado, encerra o maior trabalho: o notebook não pode travar.

O estado do que está congelado mora no próprio Linux (cgroup.freeze), então reiniciar este programa não esquece ninguém.
Comando congelado com prazo no Hermes: o plugin minha-vida-memoria lê ESTADO e passa o comando para segundo plano, sem prazo.
Uso: vigia.py            vigia (para testar numa fatia separada, veja as variáveis VIGIA_*)
     vigia.py soltar     descongela tudo e sai
"""
import json, os, re, signal, subprocess, sys, threading, time, urllib.request

MB = 1 << 20
UID = os.getuid()
RUN = os.environ.get('XDG_RUNTIME_DIR') or f'/run/user/{UID}'
BASE = f'/sys/fs/cgroup/user.slice/user-{UID}.slice/user@{UID}.service'
FATIA = os.environ.get('VIGIA_FATIA', 'agentes.slice')
CAIXA = f'{BASE}/{FATIA}'
APPS = f'{BASE}/app.slice'
GATEWAY = os.environ.get('VIGIA_HERMES', 'hermes-gateway.service')
HERMES = f'{APPS}/{GATEWAY}'
SO_COM = os.environ.get('VIGIA_SO_COM', '').encode()      # teste: só mexe em processo com esta marca no ambiente
SIMULA = os.environ.get('VIGIA_SIMULA', '')               # teste: arquivo com a memória disponível, em MB
ESTADO = os.environ.get('VIGIA_ESTADO', f'{RUN}/minha-vida-memoria.json')
APP = os.environ.get('VIGIA_APP', 'http://127.0.0.1:8795')
FATOR = float(os.environ.get('VIGIA_FATOR', '1'))         # teste: encurta os prazos

# MB disponíveis. Com a caixa cheia (10 GB) e mais nada aberto sobram de 900 a 1400: aí não se pausa. O Chrome do dono (1 a 3 GB) ou o ditado
# (até 2,5 GB) por cima disso é que faltam, e aí a pausa vem antes de o Linux sufocar (perto de 100 a 200).
APERTO, PAUSA, VOLTA, FIM = 1500, 900, 1500, 350
SWAP_NORMAL, SWAP_APERTO = 1024 * MB, 3072 * MB           # quanto da caixa pode ir para o disco (o notebook tem 4 GB para isso)
PESO_AGENTE, PESO_SOLTO = 150, 1024                       # MB: abaixo disso congelar não ajuda; "solto" = sem agente conhecido (VM, execute_code, MCP)
ORFAO, PARADO, VELHO = 180 * FATOR, 1800 * FATOR, 3 * 3600 * FATOR  # navegador: sem dono e sem ninguém ligado; sem trabalhar; idade máxima
AVISA, EPISODIO = 20 * FATOR, 600 * FATOR                 # pausa mais curta que AVISA não incomoda; EPISODIO sem pausa = o próximo é outro

MARCAS = (b'HERMES_SESSION_ID=', b'HERMES_AGENT=', b'HERMES_RPC_SOCKET=', b'HERMES_TURN_LINEAGE=')
FICAM = re.compile(rb'(?:^|/)claude\0|process_supervisor\.sh|hub/rami_mcp\.py|^(?:\S*/)?(?:systemd-run|systemctl|busctl)\0')
SERVIDORES = re.compile(rb'context-mode|codegraph')
NAVEGADOR = re.compile(rb'(?:^|/)(?:google-chrome[\w-]*|chrome|chromium[\w-]*|chrome-headless-shell|headless_shell)$')


def ler(p):
    try:
        with open(p, 'rb') as f: return f.read()
    except OSError: return b''
def num(p):
    try: return int(ler(p))
    except ValueError: return 0
def por(p, v):
    try:
        with open(p, 'w') as f: f.write(str(v))
        return True
    except OSError: return False
def diz(*a): print(*a, flush=True)
def pastas(p):
    try:
        with os.scandir(p) as l: return [x.name for x in l if x.is_dir(follow_symlinks=False)]
    except OSError: return []
def pids(cg):
    """Todos os processos do cgroup e do que houver dentro dele."""
    l = [int(x) for x in ler(f'{cg}/cgroup.procs').split()]
    for s in pastas(cg): l += pids(f'{cg}/{s}')
    return l
def comando(p): return ler(f'/proc/{p}/cmdline')
def ambiente(p): return ler(f'/proc/{p}/environ')
def navegador(c):
    """Processo principal de um navegador de agente. Janela comum, no perfil de sempre, é do dono mesmo que um agente a tenha aberto."""
    return bool(NAVEGADOR.search(re.split(rb'[\0 ]', c, maxsplit=1)[0])) and b'--type=' not in c and any(x in c for x in (b'--headless', b'--remote-debugging', b'--user-data-dir'))
def ficha(p):
    """(pai, tiques de processador, segundos de vida) ou None."""
    try: c = ler(f'/proc/{p}/stat').rsplit(b') ', 1)[1].split()
    except IndexError: return None
    return int(c[1]), int(c[11]) + int(c[12]), time.clock_gettime(time.CLOCK_BOOTTIME) - int(c[19]) / os.sysconf('SC_CLK_TCK')
def parentes(l):
    """Os processos e o ajudante de queda do Chrome: o Chrome apaga o próprio ambiente ao abrir, mas o ajudante guarda, e fica no lugar de onde ele fugiu."""
    return list(dict.fromkeys(l + [int(m[1]) for p in l if (m := re.search(rb'--crashpad-handler-pid=(\d+)', comando(p)))]))
def meu(p): return not SO_COM or SO_COM in ambiente(p).split(b'\0')
def disponivel():
    if SIMULA: return num(SIMULA)
    m = re.search(rb'^MemAvailable:\s+(\d+)', ler('/proc/meminfo'), re.M)
    return int(m[1]) // 1024 if m else 1 << 20


# ---------- 1. caixa ----------
def mover(l, nome, porque):
    """Põe os processos num escopo novo dentro da caixa. É o systemd que move, então tudo continua com nome e se apaga sozinho no fim."""
    l = [p for p in l if os.path.exists(f'/proc/{p}')]
    if not l: return True
    nome = f'{nome}-{l[0]}-{int(time.time() * 10) % 10 ** 7}.scope'
    r = subprocess.run(['busctl', '--user', 'call', 'org.freedesktop.systemd1', '/org/freedesktop/systemd1', 'org.freedesktop.systemd1.Manager', 'StartTransientUnit', 'ssa(sv)a(sa(sv))', nome, 'fail',
                        '4', 'Description', 's', porque, 'Slice', 's', FATIA, 'CollectMode', 's', 'inactive-or-failed', 'PIDs', 'au', str(len(l)), *map(str, l), '0'], capture_output=True, text=True, timeout=20)
    diz(f'caixa: {porque} -> {nome}' if r.returncode == 0 else f'caixa: não consegui mover {l[:3]}: {r.stderr.strip()[:200]}')
    return r.returncode == 0


class Porteiro:
    def __init__(self): self.vistos, self.principal, self.antes = {}, 0, set()

    def do_hermes(self):
        """O serviço do Hermes fica fora da caixa; o que ele abriu para os agentes, não. Fica lá só o que é dele (FICAM e os filhos deles)."""
        aqui = pids(HERMES)
        if self.principal not in aqui:
            r = subprocess.run(['systemctl', '--user', 'show', GATEWAY, '-p', 'MainPID', '--value'], capture_output=True, text=True, timeout=20)
            self.principal = int(r.stdout.strip() or 0)
        if not self.principal: return
        novos = set(aqui) - {self.principal}
        maduros, self.antes = novos & self.antes, novos       # só quem já estava na volta passada: comando de um instante não paga a mudança
        if not maduros: return
        cmd, dono = {p: comando(p) for p in novos}, comando(self.principal)
        pai = {p: (ficha(p) or (0,))[0] for p in novos}
        def raiz(p):
            while pai.get(p) in novos: p = pai[p]
            return p
        def fica(p):
            while p in novos:
                if not cmd[p] or cmd[p] == dono or FICAM.search(cmd[p]): return True   # vazio = acabando; igual ao Hermes = ainda vai virar outro programa
                p = pai[p]
            return False
        arvores = {}
        for p in aqui:
            if p in novos and not fica(p) and meu(p): arvores.setdefault(raiz(p), []).append(p)
        for r, l in arvores.items():
            if not maduros & set(l): continue
            nome, oq = (('caixa-codigo', 'execute_code') if b'hermes_kernel_runner' in cmd[r] else ('caixa-servidor', 'servidor MCP') if SERVIDORES.search(cmd[r]) else ('caixa-solto', 'aberto pelo Hermes'))
            mover(l, nome, f'{oq}, {len(l)} processo(s)')

    def dos_apps(self):
        """app.slice: Chrome que fugiu do comando que o abriu, comando que nasceu fora da caixa e serviço avulso de systemd-run."""
        agora = {}
        for n in pastas(APPS):
            if not n.endswith(('.scope', '.service')) or n in ('hermes-gateway.service', GATEWAY) or n.startswith('minha-vida-'): continue
            cg = f'{APPS}/{n}'
            try: chave = (n, os.stat(cg).st_ino)
            except OSError: continue
            v = agora[chave] = self.vistos.get(chave, 0)
            if v >= 5: continue                                # já se sabe que não é de agente
            l = pids(cg)
            if n.endswith('.service'):                         # os da área de trabalho têm arquivo; avulso só nasce de systemd-run, que aqui só os agentes usam
                de_agente = os.path.exists(f'{RUN}/systemd/transient/{n}')
            elif 'hrom' in n: l_ = parentes(l); de_agente = any(navegador(c) and (b'--headless' in c or any(m in x for x in map(ambiente, l_) for m in MARCAS)) for c in map(comando, l))
            else: de_agente = any(m in x for x in map(ambiente, l[:4]) for m in MARCAS)
            if not (de_agente and any(map(meu, parentes(l))) and mover(l, 'caixa-navegador' if 'hrom' in n else 'caixa-escapou', n)): agora[chave] = v + 1
        self.vistos = agora

    def volta(self): self.dos_apps(); self.do_hermes()


# ---------- 2. navegador esquecido ----------
def ligados(p):
    """Alguém conectado à porta de controle deste navegador?"""
    meus = set()
    try:
        for f in os.scandir(f'/proc/{p}/fd'):
            try: s = os.readlink(f.path)
            except OSError: continue
            if s.startswith('socket:['): meus.add(s[8:-1].encode())
    except OSError: return True
    for t in ('tcp', 'tcp6'):
        for l in ler(f'/proc/{p}/net/{t}').splitlines()[1:]:
            c = l.split()
            if c[3] == b'01' and c[9] in meus and (c[1].startswith(b'0100007F') or t == 'tcp6'): return True
    return False


class Faxina:
    def __init__(self): self.sozinho, self.uso, self.fechando = {}, {}, {}

    def volta(self, congelados):
        agora, vivos = time.monotonic(), set()
        for n in pastas(CAIXA):
            cg = f'{CAIXA}/{n}'
            l = pids(cg)
            for p in l:
                if not navegador(comando(p)) or not (f := ficha(p)) or not any(map(meu, parentes(l))): continue
                vivos.add(p)
                if p in self.fechando:
                    if agora - self.fechando[p] > 10:           # não saiu com educação
                        for x in arvore(p, l): matar(x, signal.SIGKILL)
                    continue
                if n in congelados: self.sozinho.pop(p, None); self.uso.pop(p, None); continue   # pausado não é esquecido
                orfao = f[0] == 1 or comando(f[0]).startswith((b'/usr/lib/systemd/systemd', b'/lib/systemd/systemd'))
                if orfao and not ligados(p): self.sozinho.setdefault(p, agora)
                else: self.sozinho.pop(p, None)
                gasto, (g0, t0) = num_cpu(cg), self.uso.get(p, (0, 0))
                if not t0 or gasto - g0 > .01 * (agora - t0) * 1e6 + 2e5: self.uso[p] = t0, _ = gasto, agora
                porque = ('ninguém usa e quem abriu já saiu' if agora - self.sozinho.get(p, agora) > ORFAO else 'parado há muito tempo' if agora - self.uso[p][1] > PARADO
                          else 'aberto há horas' if f[2] > VELHO else '')
                if porque: diz(f'navegador {p} ({n}) fechado: {porque}'); self.fechando[p] = agora; matar(p, signal.SIGTERM)
        for d in (self.sozinho, self.uso, self.fechando):
            for p in set(d) - vivos: del d[p]


def num_cpu(cg):
    m = re.match(rb'usage_usec (\d+)', ler(f'{cg}/cpu.stat'))
    return int(m[1]) if m else 0
def arvore(p, l):
    f, a = {x: (ficha(x) or (0,))[0] for x in l}, [p]
    for x in a: a += [y for y in l if f[y] == x and y not in a]
    return a
def matar(p, s):
    try: os.kill(p, s)
    except OSError: pass


# ---------- 3. memória baixa ----------
def congelado(cg): return ler(f'{cg}/cgroup.freeze').strip() == b'1'
def peso(cg):
    """MB que só voltam congelando ou encerrando: o que é cópia de arquivo o Linux já devolve sozinho."""
    s = dict(l.split() for l in ler(f'{cg}/memory.stat').splitlines() if l.startswith((b'anon ', b'shmem ')))
    return sum(map(int, s.values())) // MB
def no_disco(cg): return num(f'{cg}/memory.swap.current') // MB


class Pausa:
    def __init__(self, avisar): self.avisar, self.donos, self.fila, self.baixa, self.boa, self.fundo, self.mexeu, self.ultima = avisar, {}, {}, 0, 0, 0, 0, time.monotonic(); self.episodio = estado().get('episodio')

    def dono(self, n):
        """A sessão do Hermes que abriu isto. Pausar é por agente: o script e o navegador dele param juntos."""
        cg = f'{CAIXA}/{n}'
        try: chave = (n, os.stat(cg).st_ino)
        except OSError: return n
        if chave not in self.donos:
            s = next((m[1].decode('ascii', 'ignore') for p in parentes(pids(cg)) if (m := re.search(rb'(?:^|\0)HERMES_SESSION_ID=([\w-]+)', ambiente(p)))), '')
            if len(self.donos) > 500: self.donos.clear()
            self.donos[chave] = s or n
        return self.donos[chave]

    def grupos(self):
        g = {}
        for n in pastas(CAIXA): g.setdefault(self.dono(n), []).append(n)
        return g

    def volta(self, livre):
        agora, g = time.monotonic(), self.grupos()
        parados = {d: l for d, l in g.items() if any(congelado(f'{CAIXA}/{n}') for n in l)}
        for d in parados: self.fila.setdefault(d, agora)
        for d in set(self.fila) - set(parados): del self.fila[d]
        for l in parados.values():                              # o agente pausado abriu mais alguma coisa: para também
            for n in l: congelado(f'{CAIXA}/{n}') or por(f'{CAIXA}/{n}/cgroup.freeze', 1)
        self.baixa = self.baixa + 1 if livre < PAUSA else 0

        if livre < APERTO:                                      # memória parada vai para o disco, aos poucos; dos congelados, mais depressa (eles não a usam)
            num(f'{CAIXA}/memory.swap.max') == SWAP_APERTO or por(f'{CAIXA}/memory.swap.max', SWAP_APERTO)
            if num(f'{CAIXA}/memory.swap.current') < SWAP_APERTO - 128 * MB:
                for l in parados.values():
                    for n in l: peso(f'{CAIXA}/{n}') > 20 and por(f'{CAIXA}/{n}/memory.reclaim', 256 * MB)
                if not parados and livre >= PAUSA and self.g_pesa(g): por(f'{CAIXA}/memory.reclaim', 128 * MB)
        elif not parados and num(f'{CAIXA}/memory.swap.max') == SWAP_APERTO: por(f'{CAIXA}/memory.swap.max', SWAP_NORMAL)

        if self.baixa >= 2 and agora - self.mexeu >= 3:
            soltos = sorted(((sum(peso(f'{CAIXA}/{n}') + no_disco(f'{CAIXA}/{n}') for n in l), d) for d, l in g.items() if d not in parados), reverse=True)
            soltos = [(p, d) for p, d in soltos if p >= (PESO_SOLTO if d in g[d] else PESO_AGENTE)]
            if soltos:
                p, d = soltos[0]
                for n in g[d]: por(f'{CAIXA}/{n}/cgroup.freeze', 1)
                self.fila[d] = self.mexeu = agora; parados[d] = g[d]; diz(f'pausa: {d} ({p} MB), com {livre} MB livres')
        # último recurso: tudo o que pesa já está pausado e a memória continua acabando
        self.fundo = self.fundo + 1 if livre < FIM and agora - self.mexeu >= 3 else 0
        if self.fundo >= 5 and parados:
            p, n = max((peso(f'{CAIXA}/{n}') + no_disco(f'{CAIXA}/{n}'), n) for l in parados.values() for n in l)
            diz(f'ENCERRADO: {n} ({p} MB), com {livre} MB livres e tudo já pausado'); por(f'{CAIXA}/{n}/cgroup.kill', 1); self.fundo, self.mexeu = 0, agora

        if parados:                                             # um de cada vez, o que parou primeiro; conta a memória que ele vai trazer de volta do disco
            d = min(parados, key=lambda d: self.fila[d]); folga = livre - sum(no_disco(f'{CAIXA}/{n}') for n in parados[d])
            esperou = agora - self.fila[d] > 300 * FATOR and folga >= PAUSA + 150   # não volta ao que era, mas cabe: tenta
            self.boa = self.boa + 1 if folga >= VOLTA or esperou else 0
            if self.boa >= 5 and agora - self.mexeu >= 10 * FATOR:
                for n in parados[d]: por(f'{CAIXA}/{n}/cgroup.freeze', 0)
                diz(f'continua: {d}, parado por {int(agora - self.fila[d])} s, com {livre} MB livres'); del parados[d], self.fila[d]; self.mexeu, self.boa = agora, 0
        self.contar(agora, parados, livre)
        return {n for l in parados.values() for n in l}

    def g_pesa(self, g): return any(peso(f'{CAIXA}/{n}') > PESO_AGENTE for l in g.values() for n in l)

    def contar(self, agora, parados, livre):
        """Deixa o estado para o plugin do Hermes e avisa o dono uma vez por episódio."""
        if parados:
            self.ultima = agora
            if not self.episodio: self.episodio = {'id': str(int(time.time())), 'avisou': False}
            json_em(ESTADO, {'em': time.time(), 'livre': livre, 'episodio': self.episodio, 'congelados': {n: round(time.time() - (agora - self.fila[d]), 1) for d, l in parados.items() for n in l}})
            if not self.episodio['avisou'] and agora - min(self.fila.values()) >= AVISA: self.avisar(self.episodio, [d for d, l in parados.items() if d not in l])
        elif self.episodio:
            if agora - self.ultima > EPISODIO: self.episodio = None; os.unlink(ESTADO)
            elif estado().get('congelados') != {}: json_em(ESTADO, {'em': time.time(), 'livre': livre, 'episodio': self.episodio, 'congelados': {}})


def estado():
    try: return json.loads(ler(ESTADO)) or {}
    except ValueError: return {}
def json_em(p, o):
    with open(p + '.novo', 'w') as f: json.dump(o, f)
    os.replace(p + '.novo', p)


class Avisador:
    """Pede ao servidor do app a mensagem que vira a notificação. Em outra linha, para um servidor lento não atrasar a vigia; repete até conseguir."""
    def __init__(self): self.proxima, self.indo = 0, None
    def __call__(self, ep, sessoes):
        if time.monotonic() < self.proxima or (self.indo and self.indo.is_alive()): return
        self.proxima = time.monotonic() + 15 * FATOR
        self.indo = threading.Thread(target=self.ir, args=(ep, sessoes), daemon=True); self.indo.start()
    def ir(self, ep, sessoes):
        try:
            chave = re.search(r'^MINHA_VIDA_AGENT_TOKEN="?([^"\n]+)', ler(os.path.expanduser('~/.hermes/.env')).decode(), re.M)[1].strip()
            urllib.request.urlopen(urllib.request.Request(APP + '/api/agente/memoria', json.dumps({'episodio': ep['id'], 'sessoes': sessoes}).encode(), {'authorization': 'Bearer ' + chave, 'content-type': 'application/json'}), timeout=10).read()
            ep['avisou'] = True; diz('aviso mandado ao dono')
        except Exception as e: diz('aviso não saiu, tento de novo:', type(e).__name__, getattr(e, 'code', ''))


def soltar():
    for n in pastas(CAIXA): congelado(f'{CAIXA}/{n}') and por(f'{CAIXA}/{n}/cgroup.freeze', 0) and diz('solto:', n)
    if num(f'{CAIXA}/memory.swap.max') == SWAP_APERTO: por(f'{CAIXA}/memory.swap.max', SWAP_NORMAL)
    if e := estado(): json_em(ESTADO, {**e, 'congelados': {}})   # o episódio fica: se o vigia voltar já, o dono não recebe outro aviso


def vigiar():
    signal.signal(signal.SIGTERM, lambda *_: sys.exit(0))
    porteiro, faxina, pausa, n = Porteiro(), Faxina(), Pausa(Avisador()), 0
    diz(f'vigiando {FATIA}: {disponivel()} MB livres')
    while True:
        parados = set()
        # a memória primeiro, e um erro numa parte não para as outras
        for nome, f in (('pausa', lambda: parados.update(pausa.volta(disponivel()))), ('caixa', porteiro.volta), ('faxina', lambda: n % 10 or faxina.volta(parados))):
            try: f()
            except Exception as e: diz(f'erro em {nome}: {type(e).__name__} {e}')
        n += 1; time.sleep(1)


if __name__ == '__main__':
    soltar() if sys.argv[1:] == ['soltar'] else vigiar()
