#!/usr/bin/env python3
"""Vigia da memória do notebook. Roda sempre (minha-vida-memoria.service), olha a cada segundo e faz quatro coisas:

1. Caixa: o que os agentes rodam nasce em agentes.slice pelos complementos do systemd (caixa-*.conf). O que escapa é puxado para dentro aqui:
   o Chrome aberto por um agente (ele pede ao systemd um lugar só dele), o que nasce dentro do serviço do Hermes (execute_code, servidores MCP)
   e serviço avulso de systemd-run. O Chrome do dono não tem as marcas do Hermes e nunca é tocado.
2. Navegador esquecido: quem abriu já saiu e ninguém está conectado, ou sem comando de agente há 10 minutos. Fecha. Uso é comando, não processador: página
   aberta que se mexe gasta processador para sempre (em 28 e 29/12/2026 uma delas segurou a vez do programa pesado por 3 horas). Fechado o navegador dos agentes, a lista de abas dele é apagada.
3. Memória baixa: primeiro manda para o disco a memória parada da caixa; se não basta, congela o agente que mais pesa (nada é morto) e solta
   quando a memória volta. Só se nem assim houver memória, e com tudo já congelado, encerra o maior trabalho: o notebook não pode travar.
4. A vez do programa pesado, de qualquer agente, também do que começou leve e abriu algo pesado no meio: quem chegou primeiro tem a vez e os outros
   ficam congelados, na ordem. A vez não é um arquivo de trava: é de quem tem o programa vivo e trabalhando. Morreu, acabou ou esqueceu aberto, ela passa.
   Há um segundo lugar quando a memória comporta os dois no pico, com folga (PICO, FOLGA). Acabou a folga, quem entrou por último congela. Um por vez de novo: criar o arquivo UM.

O estado do que está congelado mora no próprio Linux (cgroup.freeze), então reiniciar este programa não esquece ninguém.
Comando congelado com prazo no Hermes: o plugin minha-vida-memoria lê ESTADO e passa o comando para segundo plano, sem prazo.
Uso: vigia.py            vigia (para testar numa fatia separada, veja as variáveis VIGIA_*)
     vigia.py soltar     descongela tudo e sai
"""
import fcntl, glob, json, os, re, signal, stat, subprocess, sys, threading, time, urllib.request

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
PASSO = float(os.environ.get('VIGIA_PASSO', '1'))         # teste: segundos entre uma olhada e outra
COMANDOS = os.environ.get('VIGIA_COMANDOS', f'{RUN}/hbh-*')  # onde o Hermes carimba cada browser_exec (tools/browser_harness_lease.py)
COPIA = os.environ.get('VIGIA_COPIA', os.path.expanduser('~/.hermes/browser-profile/chrome'))  # a cópia do perfil do dono que os agentes usam; o perfil dele (~/.config/google-chrome) não entra aqui
FILAS = os.environ.get('VIGIA_FILAS', os.path.expanduser('~/Android/filas'))   # as senhas e a trava do emulador (ferramentas/bancada.sh)

# MB disponíveis. Com a caixa cheia (10 GB) e mais nada aberto sobram de 900 a 1400: aí não se pausa. O Chrome do dono (1 a 3 GB) ou o ditado
# (até 2,5 GB) por cima disso é que faltam, e aí a pausa vem antes de o Linux sufocar (perto de 100 a 200).
APERTO, PAUSA, VOLTA, FIM = 1500, 900, 1500, 350
SWAP_NORMAL, SWAP_APERTO = 1024 * MB, 3072 * MB           # quanto da caixa pode ir para o disco (o notebook tem 4 GB para isso)
PESO_AGENTE, PESO_SOLTO = 150, 1024                       # MB: abaixo disso congelar não ajuda; "solto" = sem agente conhecido (VM, execute_code, MCP)
ORFAO, PARADO, VELHO = 180 * FATOR, 1800 * FATOR, 3 * 3600 * FATOR  # navegador: sem dono e sem ninguém ligado; sem trabalhar; idade máxima
LARGADO = 600 * FATOR                                     # navegador do Hermes sem comando novo: fecha (com OCIOSO já deixou de segurar a vez)
LIVRE = 10                                                # segundos com a cópia do perfil sem ninguém antes de apagar a lista de abas
AVISA, EPISODIO = 20 * FATOR, 600 * FATOR                 # pausa mais curta que AVISA não incomoda; EPISODIO sem pausa = o próximo é outro
# A vez do programa pesado. PESADO: MB num comando só, seja qual for o programa. RAPIDO e MIUDO: navegador ou ffmpeg que não passa disto (uma foto, um quadro) não entra na fila.
PESADO, RAPIDO, MIUDO = int(os.environ.get('VIGIA_PESADO', '1024')), 15 * FATOR, 400
OCIOSO, RESPIRO, LONGO = 180 * FATOR, 30 * FATOR, 1200 * FATOR  # aberto sem trabalhar por OCIOSO não segura a vez; entre um programa e o próximo do mesmo agente ela espera RESPIRO, se ele não está nela há mais de LONGO
# O segundo lugar. PICO: MB que cada tipo chega a usar (memória e disco de troca, sem cópia de arquivo), medido em 30/12/2026 (docs/nativo/OPERACAO.md); sem medida, vale o pior. Quem faz duas coisas soma.
PICO = {'video': 1000, 'navegador': 1500, 'compilacao': 5000, 'emulador': 5500, 'outro': 5500}
FOLGA, SAI = 2560, 1800                                   # MB livres que têm de sobrar com os dois no pico; abaixo de SAI quem entrou por último congela, antes de a memória chegar ao APERTO
UM = os.environ.get('VIGIA_UM', os.path.expanduser('~/servidor/memoria/um-por-vez'))   # existe = um pesado por vez. Vale na hora, sem reiniciar; o freio cria este arquivo sozinho
AVISO = os.environ.get('VIGIA_AVISO', '')                 # teste: programa que recebe o recado, no lugar do lembrete do app
LIGANDO, SEM_USO = 120 * FATOR, 300 * FATOR               # emulador recém-ligado ainda é de quem o ligou; sem ninguém usar por SEM_USO, ele sai se falta memória para começar agente (4 GB)

MARCAS = (b'HERMES_SESSION_ID=', b'HERMES_AGENT=', b'HERMES_RPC_SOCKET=', b'HERMES_TURN_LINEAGE=')
FICAM = re.compile(rb'(?:^|/)claude\0|process_supervisor\.sh|hub/rami_mcp\.py|^(?:\S*/)?(?:systemd-run|systemctl|busctl)\0')
SERVIDORES = re.compile(rb'context-mode|codegraph')
NAVEGADOR = re.compile(rb'(?:^|/)(?:google-chrome[\w-]*|chrome|chromium[\w-]*|chrome-headless-shell|headless_shell)$')
PORTA = re.compile(rb'/com-trava\0(?:[^\0]*/)?(?:google-chrome|chrom)')   # navegador esperando a vez antes de abrir (servidor/memoria/com-trava)
VIDEO_OU_VM = re.compile(rb'(?:^|/)(?:ffmpeg|qemu-system-[\w-]+)$')
EMULADOR = re.compile(os.environ.get('VIGIA_EMULADOR', r'^[^\0]*qemu-system-[^\0]*\0(?:.*\0)?-avd\0minhavida').encode(), re.S)
COMPILA = re.compile(rb'gradle-wrapper\.jar|GradleWrapperMain')           # o pedido de compilação; quem trabalha é o compilador, que fica ligado e serve a todos
COMPILADOR = re.compile(rb'launcher\.daemon\.bootstrap\.GradleDaemon|KotlinCompileDaemon')
ADB = re.compile(rb'^(?:[^\0]*/)?adb\0(?:.*\0)?fork-server\0', re.S)      # a ponte com o emulador: nasce dentro do comando de alguém e fica ligada para todos
DO_HERMES = re.compile(rb'--user-data-dir=[^\0 ]*/(?:browser-profile|cache/browser)/')   # o navegador do browser_exec: só abre por comando, então dá para saber quando foi o último
DE_TODOS = ('caixa-servidor', 'caixa-solto', 'caixa-adb', 'vm-')          # servidor MCP, navegador do Hermes, adb e a VM não são de um agente só: não entram na vez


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
def lugar(p):
    """O escopo da caixa em que o processo está, ou ''."""
    c = ler(f'/proc/{p}/cgroup').decode().strip().split(f'/{FATIA}/')
    return c[1].split('/')[0] if len(c) > 1 else ''
def epoca(t): return round(time.time() - (time.monotonic() - t), 1)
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
AQUI = re.compile(rb'(?:0{16}FFFF0000)?0100007F:|0{24}01000000:')          # este computador, como o Linux escreve em /proc/net/tcp
def tomadas(p):
    """As conexões abertas por este processo. None = não deu para ver."""
    r = set()
    try:
        for f in os.scandir(f'/proc/{p}/fd'):
            try: s = os.readlink(f.path)
            except OSError: continue
            if s.startswith('socket:['): r.add(s[8:-1].encode())
    except OSError: return None
    return r
def controle(p):
    """(portas de controle deste navegador, conexões de quem está ligado a elas), ou None se não deu para ver."""
    if (meus := tomadas(p)) is None: return None
    l = [c for t in ('tcp', 'tcp6') for x in ler(f'/proc/{p}/net/{t}').splitlines()[1:] if len(c := x.split()) > 9]
    def porta(e): return int(e.rsplit(b':', 1)[1], 16)
    portas = {porta(c[1]) for c in l if c[3] == b'0A' and c[9] in meus}
    return portas, {c[9] for c in l if c[3] == b'01' and porta(c[2]) in portas and c[9] not in meus and AQUI.match(c[2])}


class Uso:
    """Há quanto tempo ninguém manda nada no navegador. O Hermes carimba o começo e o fim de cada browser_exec, e o ajudante dele diz no ambiente qual navegador dirige. Nem o processador nem
    a conexão servem: a página trabalha sozinha, e o Hermes continua ligado (e mandando sinais de vida) depois do último comando. Qualquer outro ligado à porta é script de agente."""
    def __init__(self, dono_de): self.dono_de, self.mandou, self.ligou, self.ajudantes, self.parados = dono_de, {}, {}, [], set()

    def volta(self, congelados):
        self.parados, self.ajudantes = {self.dono_de(n) for n in congelados}, []
        for p in [p for p in self.mandou if not navegador(comando(p))]: del self.mandou[p], self.ligou[p]
        travas = ler('/proc/locks')
        for f in glob.glob(f'{COMANDOS}/bu-*.pid'):
            if not (q := re.search(rb'\d+', ler(f))) or not (m := re.search(rb'(?:^|\0)BU_CDP_(?:WS|URL)=\w+://[^\0/]*:(\d+)', ambiente(int(q[0])))): continue
            try:
                quando = os.stat(f + '.activity').st_mtime      # sem carimbo não se sabe de nada: o ajudante fica fora da lista e a conexão dele conta como script
                if any(b':%d ' % os.stat(x).st_ino in travas for x in glob.glob(glob.escape(f) + '.lease-*')): quando = time.time()   # comando em andamento: o Hermes segura a trava até ele acabar
            except OSError: continue
            self.ajudantes.append((int(m[1]), int(q[0]), quando))

    def parado(self, n): return self.dono_de(n) in self.parados    # agente congelado não tem como mandar comando: o tempo não corre
    def sem(self, p, c, n):
        """Segundos desde o último comando do Hermes e desde a última vez que um script esteve ligado. Sem porta de controle (Playwright por cano, foto de uma linha) não dá para medir: conta como script."""
        agora = time.monotonic()
        if p not in self.mandou or self.parado(n): self.mandou[p] = self.ligou[p] = agora
        quem = controle(p); portas, ligados = quem or ((), ())
        if ligados and DO_HERMES.search(c):                     # tira o próprio Hermes: os ajudantes, quem abriu e, se ele reiniciou, o serviço de agora
            for q in (*(q for porta, q, _ in self.ajudantes if porta in portas), (ficha(p) or (0,))[0], *pids(HERMES)): ligados = ligados and ligados - (tomadas(q) or set())
        for porta, _, quando in self.ajudantes:
            if porta in portas: self.mandou[p] = max(self.mandou[p], agora - max(0, time.time() - quando))
        if ligados or not portas: self.ligou[p] = agora
        return agora - self.mandou[p], agora - self.ligou[p]

    def lugar(self, n, l, cmd):
        """Um lugar onde só há navegador: (segundos sem comando, segundos sem script, só do Hermes?). None = há outro programa junto, ou não há navegador."""
        navs = [p for p, c in cmd.items() if navegador(c)]; familia = {x for p in navs for x in arvore(p, l)}
        if not navs or any(c and p not in familia and b'chrom' not in re.split(rb'[\0 ]', c, maxsplit=1)[0] for p, c in cmd.items()): return None
        t = [self.sem(p, cmd[p], n) for p in navs]
        return min(a for a, _ in t), min(b for _, b in t), all(DO_HERMES.search(cmd[p]) for p in navs)


class Faxina:
    def __init__(self, nav): self.nav, self.sozinho, self.uso, self.fechando = nav, {}, {}, {}

    def volta(self, congelados):
        agora, vivos = time.monotonic(), set()
        for n in pastas(CAIXA):
            cg = f'{CAIXA}/{n}'
            l = pids(cg)
            for p in l:
                if not navegador(c := comando(p)) or not (f := ficha(p)) or not any(map(meu, parentes(l))): continue
                vivos.add(p)
                if p in self.fechando:
                    if agora - self.fechando[p] > 10:           # não saiu com educação
                        for x in arvore(p, l): matar(x, signal.SIGKILL)
                    continue
                mandou, ligou = self.nav.sem(p, c, n); hermes = bool(DO_HERMES.search(c))
                if n in congelados or self.nav.parado(n): self.sozinho.pop(p, None); self.uso.pop(p, None); continue   # pausado não é esquecido
                orfao = f[0] == 1 or comando(f[0]).startswith((b'/usr/lib/systemd/systemd', b'/lib/systemd/systemd'))
                if orfao and (q := controle(p)) and not q[1]: self.sozinho.setdefault(p, agora)
                else: self.sozinho.pop(p, None)
                gasto, (g0, t0) = num_cpu(cg), self.uso.get(p, (0, 0))
                if not t0 or gasto - g0 > .01 * (agora - t0) * 1e6 + 2e5: self.uso[p] = t0, _ = gasto, agora
                porque = ('ninguém usa e quem abriu já saiu' if agora - self.sozinho.get(p, agora) > ORFAO else f'sem comando de agente há {min(mandou, ligou) / 60:.0f} min' if hermes and min(mandou, ligou) > LARGADO
                          else '' if hermes and mandou <= LARGADO else 'parado há muito tempo' if agora - self.uso[p][1] > PARADO else 'aberto há horas' if f[2] > VELHO else '')
                if porque: diz(f'navegador {p} ({n}) fechado: {porque}'); self.fechando[p] = agora; matar(p, signal.SIGTERM)
        for d in (self.sozinho, self.uso, self.fechando):
            for p in set(d) - vivos: del d[p]


class Abas:
    """A conta do dono pede "continuar de onde parou", e a cópia que os agentes usam herda isso: cada aba deixada voltava em toda abertura, para sempre. Com a cópia livre, apaga só os
    arquivos de Default/Sessions. Olha o estado do disco e não o fechamento, então vale para qualquer jeito de fechar, também com o vigia parado."""
    def __init__(self): self.vistos, self.desde, self.queixa = {}, 0, ''

    def pasta(self):
        """Desce pasta por pasta sem aceitar link: um link no caminho levaria ao perfil do dono."""
        modo = os.O_RDONLY | os.O_DIRECTORY | os.O_NOFOLLOW; raiz, perfil, nome = COPIA.rsplit('/', 2); fd = os.open(raiz, modo)
        for x in (perfil, nome, 'Default', 'Sessions'):
            try: dentro = os.open(x, modo, dir_fd=fd)
            finally: os.close(fd)
            fd = dentro
        return fd

    def em_uso(self):
        """Algum processo com esta cópia, também congelado ou ainda abrindo. A trava do Chrome sozinha não serve: ela sobra depois que ele fecha."""
        alvo = re.compile(rb'--user-data-dir=' + re.escape(COPIA.encode()) + rb'/?(?:[\0 ]|$)')
        try: trava = os.readlink(f'{COPIA}/SingletonLock').rsplit('-', 1)[-1]
        except OSError: trava = ''
        return any(alvo.search(c := comando(p)) or (p == trava and b'chrom' in c) for p in os.listdir('/proc') if p.isdigit())

    def volta(self):
        try: fd = self.pasta()
        except FileNotFoundError: return
        except OSError as e: return self.reclamar(e)
        try:
            ha = {x: (i.st_ino, i.st_mtime_ns) for x in os.listdir(fd) if stat.S_ISREG((i := os.stat(x, dir_fd=fd, follow_symlinks=False)).st_mode)}
            if not ha or self.em_uso(): self.vistos = {}; return
            if ha != self.vistos: self.vistos, self.desde = ha, time.monotonic(); return
            if time.monotonic() - self.desde < LIVRE: return
            for x in ha: os.unlink(x, dir_fd=fd)                # só o que já estava lá antes de conferir se há alguém: se um navegador abrir neste instante, a lista dele é outro arquivo
            diz(f'abas: lista do navegador dos agentes limpa, {len(ha)} arquivo(s)'); self.vistos, self.queixa = {}, ''
        except OSError as e: self.reclamar(e)
        finally: os.close(fd)

    def reclamar(self, e):
        self.vistos = {}
        if str(e) != self.queixa: self.queixa = str(e); diz(f'abas: não consegui limpar a lista: {e}')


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
    def __init__(self, avisar): self.avisar, self.donos, self.semdono, self.fila, self.parados, self.baixa, self.boa, self.fundo, self.mexeu, self.ultima = avisar, {}, {}, {}, {}, 0, 0, 0, 0, time.monotonic(); self.episodio = estado().get('episodio'); self.encerrou = 0

    def dono(self, n):
        """A sessão do Hermes que abriu isto. Pausar é por agente: o script e o navegador dele param juntos."""
        cg = f'{CAIXA}/{n}'
        try: chave = (n, os.stat(cg).st_ino)
        except OSError: return n
        if chave not in self.donos:
            s = next((m[1].decode('ascii', 'ignore') for p in parentes(pids(cg)) if (m := re.search(rb'(?:^|\0)HERMES_SESSION_ID=([\w-]+)', ambiente(p)))), '')
            if len(self.donos) > 500: self.donos.clear()
            # recém-nascido, o escopo ainda pode não mostrar de quem é (o Chrome apaga o próprio ambiente antes de abrir o ajudante): só desiste depois de olhar umas vezes
            self.semdono[chave] = v = self.semdono.get(chave, 0) + 1
            if not s and v < 10: return n
            self.semdono.pop(chave); self.donos[chave] = s or n
        return self.donos[chave]

    def grupos(self):
        g = {}
        for n in pastas(CAIXA): g.setdefault(self.dono(n), []).append(n)
        return g

    def volta(self, livre, na_vez=()):
        """na_vez: escopos congelados à espera da vez (Vez). Não são desta pausa: ela não os solta nem os conta, mas pode mandar a memória parada deles para o disco."""
        agora, g = time.monotonic(), {d: s for d, l in self.grupos().items() if (s := [n for n in l if n not in na_vez])}
        parados = {d: l for d, l in g.items() if any(congelado(f'{CAIXA}/{n}') for n in l)}
        for d in parados: self.fila.setdefault(d, agora)
        for d in set(self.fila) - set(parados): del self.fila[d]
        for l in parados.values():                              # o agente pausado abriu mais alguma coisa: para também
            for n in l: congelado(f'{CAIXA}/{n}') or por(f'{CAIXA}/{n}/cgroup.freeze', 1)
        self.baixa = self.baixa + 1 if livre < PAUSA else 0

        if livre < APERTO:                                      # memória parada vai para o disco, aos poucos; dos congelados, mais depressa (eles não a usam)
            num(f'{CAIXA}/memory.swap.max') == SWAP_APERTO or por(f'{CAIXA}/memory.swap.max', SWAP_APERTO)
            if num(f'{CAIXA}/memory.swap.current') < SWAP_APERTO - 128 * MB:
                for l in (*parados.values(), na_vez):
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
        if self.fundo >= 5 and (parados or na_vez):
            p, n = max((peso(f'{CAIXA}/{n}') + no_disco(f'{CAIXA}/{n}'), n) for l in (*parados.values(), na_vez) for n in l)
            diz(f'ENCERRADO: {n} ({p} MB), com {livre} MB livres e tudo já pausado'); por(f'{CAIXA}/{n}/cgroup.kill', 1); self.encerrou += 1; self.fundo, self.mexeu = 0, agora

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
        """Avisa o dono uma vez por episódio, e guarda desde quando cada escopo está parado (publicar)."""
        self.parados = {n: epoca(self.fila[d]) for d, l in parados.items() for n in l}
        if parados:
            self.ultima = agora
            if not self.episodio: self.episodio = {'id': str(int(time.time())), 'avisou': False}
            if not self.episodio['avisou'] and agora - min(self.fila.values()) >= AVISA: self.avisar(self.episodio, [d for d, l in parados.items() if d not in l])
        elif self.episodio and agora - self.ultima > EPISODIO: self.episodio = None


# ---------- 4. a vez do programa pesado ----------
class Freio:
    """Dois juntos só enquanto isso não custar nada: segunda falta de memória dentro de uma hora, ou um programa encerrado, e volta a um por vez até alguém apagar o arquivo UM. Avisa o dono uma vez."""
    def __init__(self, encerrou): self.encerrou, self.antes, self.faltas, self.pausados, self.proxima, self.indo = encerrou, self.mortos(encerrou), [], False, 0, None
    def mortos(self, encerrou): m = re.search(rb'^oom_kill (\d+)', ler(f'{CAIXA}/memory.events'), re.M); return encerrou() + (int(m[1]) if m else 0)
    def um(self): return os.path.exists(UM)
    def faltou(self): self.faltas = [t for t in self.faltas if time.monotonic() - t < 3600 * FATOR] + [time.monotonic()]
    def volta(self, dois, parados):
        n = self.mortos(self.encerrou); morreu, self.antes = n > self.antes, n
        if dois and parados and not self.pausados: self.faltou()
        self.pausados = bool(parados)
        if not self.um() and ((dois and morreu) or len(self.faltas) >= 2):
            porque = 'um programa foi encerrado por falta de memória' if morreu else 'faltou memória duas vezes em uma hora'; self.faltas = []
            json_em(UM, {'em': time.strftime('%Y-%m-%d %H:%M'), 'porque': porque, 'avisar': True}); diz(f'freio: um pesado por vez de novo, porque {porque} com dois juntos')
        self.avisar()
    def avisar(self):
        try: r = json.loads(ler(UM) or b'{}')
        except ValueError: return
        if not isinstance(r, dict) or not r.get('avisar') or time.monotonic() < self.proxima or (self.indo and self.indo.is_alive()): return
        self.proxima = time.monotonic() + 60 * FATOR; self.indo = threading.Thread(target=self.ir, args=(r,), daemon=True); self.indo.start()
    def ir(self, r):
        texto = f'O notebook voltou sozinho a um trabalho pesado por vez: {r["porque"]}. Nada para você fazer; a Rami decide quando voltar a dois.'
        t = time.localtime(time.time() + 60); dia = time.strftime('%Y-%m-%d', time.localtime(time.time() + (86400 if t.tm_hour >= 23 else 60))); hora = '07:00' if t.tm_hour >= 23 or t.tm_hour < 7 else time.strftime('%H:%M', t)
        cmd = [AVISO, texto] if AVISO else ['/usr/bin/python3', os.path.expanduser('~/.hermes/hub/minha_vida.py'), 'criar', 'lembretes', json.dumps({'titulo': texto, 'dia': dia, 'hora': hora}, ensure_ascii=False)]
        try:
            x = subprocess.run(cmd, capture_output=True, text=True, timeout=90)
            if x.returncode or '"erro"' in x.stdout: raise RuntimeError(x.stdout[:120] + x.stderr[:120])
            if os.path.exists(UM): json_em(UM, {**r, 'avisar': False})
            diz('freio: aviso mandado ao dono')
        except Exception as e: diz(f'freio: aviso não saiu, tento de novo: {type(e).__name__} {e}')


class Vez:
    """Não pede nada a ninguém: olha os programas vivos na caixa. O dono é o agente (a sessão do Hermes), então o script, o navegador e o vídeo dele não esperam uns pelos outros.
    Para quem espera, congela o comando que abriu o programa e quem o chamou; o resto do agente segue. O emulador e o compilador passam de mão em mão, por isso ganham um lugar só deles:
    pausar quem os ligou não para quem os usa agora."""
    def __init__(self, dono_de, encerrados, nav, freio):
        v, agora = estado().get('vez') or {}, time.monotonic()     # o vigia voltou: a mesma vez e a mesma ordem
        self.dono_de, self.encerrados, self.nav, self.dono, self.desde = dono_de, encerrados, nav, v.get('dono'), agora - (time.time() - v.get('desde', time.time()))
        self.chegou = {d: agora - (time.time() - t) for d, t in (v.get('esperando') or {}).items()}
        self.presos = {n: t for n, t in (v.get('presos') or {}).items() if congelado(f'{CAIXA}/{n}')}
        self.freio, self.segundo, self.desde2 = freio, v.get('segundo'), agora - (time.time() - v.get('segundo_desde', time.time()))
        self.tipos, self.usa, self.par, self.aperto, self.saiu = {}, {}, None, 0, -1e9   # o que cada um está rodando, quanto já usa (MB), a combinação já conferida, leituras baixas seguidas, quando o segundo congelou
        self.visto = {d: agora for d in (*self.chegou, self.dono, self.segundo) if d}
        self.uso, self.gordo, self.pode, self.esperando, self.sobra, self.desligando = {}, dict.fromkeys(self.presos, 2), [], {}, agora, None   # 2: quem já esperava por ser gordo não é solto enquanto se confere de novo

    def trabalha(self, n, parado, mais=()):
        """Gastou processador há pouco? Congelado não conta como ocioso: ele não pode trabalhar."""
        agora, gasto = time.monotonic(), sum(num_cpu(f'{CAIXA}/{x}') for x in (n, *mais)); g0, t0 = self.uso.get(n, (0, 0))
        if not t0 or parado or gasto < g0 or gasto - g0 > .01 * (agora - t0) * 1e6 + 2e5: self.uso[n] = gasto, agora
        return agora - self.uso[n][1] <= OCIOSO

    def olhar(self, parados):
        """Quem tem programa pesado trabalhando e onde {dono: {escopos}}, quem compila, os emuladores {escopo: processos}, os compiladores, os adb, os com-trava esperando e quem usa o emulador."""
        itens, compila, emu, adb, portas, vistos, nomes = {}, set(), {}, {}, {}, set(), pastas(CAIXA); comp = {n for n in nomes if n.startswith('caixa-compilador')}
        tipos, usam = {}, {}; usa = na_bancada(); usa = usa and lugar(usa) or usa         # texto = escopo de quem usa o emulador; número = alguém de fora da caixa; 0 = ninguém
        for n in nomes:
            if n.startswith((*DE_TODOS, 'caixa-compilador')): continue
            l = pids(f'{CAIXA}/{n}')
            if SO_COM and not any(map(meu, parentes(l))): continue
            vistos.add(n); quer, servo, cmd = n == usa, False, {p: comando(p) for p in l}; tem = {'emulador'} if quer else set()
            for p, c in cmd.items():
                if EMULADOR.search(c):
                    emu.setdefault(n, []).append(p); servo = True
                    if not usa and (f := ficha(p)) and f[2] < LIGANDO: quer = True; tem.add('emulador')
                elif COMPILADOR.search(c): comp.add(n); servo = True
                elif ADB.search(c): adb.setdefault(n, []).append(p)
                elif COMPILA.search(c): compila.add(n)
                elif PORTA.search(c): portas[p] = n; quer = True; tem.add('navegador')
            if n.startswith('caixa-emulador') and not quer: continue
            m = peso(f'{CAIXA}/{n}') + no_disco(f'{CAIXA}/{n}')      # parado, a memória dele vai para o disco: continua sendo dele e volta quando ele andar
            self.gordo[n] = self.gordo.get(n, 0) + 1 if m >= PESADO and not servo else 0
            def conhecido(p, c): return p not in emu.get(n, ()) and (VIDEO_OU_VM.search(re.split(rb'[\0 ]', c, maxsplit=1)[0]) or navegador(c)) and (m >= MIUDO or ((f := ficha(p)) and f[2] >= RAPIDO))
            if not quer and (n in compila or self.gordo[n] >= 3 or any(conhecido(p, c) for p, c in cmd.items())):
                quer = self.trabalha(n, n in parados or n in self.presos, comp if n in compila else ())
                if so_nav := self.nav.lugar(n, l, cmd): mandou, ligou, hermes = so_nav; quer = (hermes and mandou <= OCIOSO) or (quer and min(mandou, ligou) <= OCIOSO)   # navegador se mede por comando
                if not quer: compila.discard(n)
            if quer:
                itens.setdefault(d := self.dono_de(n), set()).add(n); usam[d] = usam.get(d, 0) + peso(f'{CAIXA}/{n}')
                tem |= {'compilacao'} if n in compila else set(); tem |= {t for p, c in cmd.items() if conhecido(p, c) for t in ('navegador' if navegador(c) else 'video' if b'ffmpeg' in c.split(b'\0')[0] else 'emulador' if b'\0-avd\0' in c else 'outro',)}
                if not tem or (self.gordo[n] >= 3 and m > sum(PICO[t] for t in tem)): tem.add('outro')
                tipos.setdefault(d, set()).update(tem)
        for d in itens: usam[d] += sum(peso(f'{CAIXA}/{n}') for n in comp if n.startswith('caixa-compilador') and 'compilacao' in tipos[d]) + sum(peso(f'{CAIXA}/{n}') for n in emu if n.startswith('caixa-emulador') and 'emulador' in tipos[d])
        self.tipos = {**{d: t for d, t in self.tipos.items() if d in (self.dono, self.segundo)}, **tipos}; self.usa = {**{d: 0 for d in self.tipos}, **usam}   # entre um programa e o próximo, vale o último tipo visto
        for d in (self.uso, self.gordo):
            for n in set(d) - vistos: del d[n]
        return itens, {self.dono_de(n) for n in compila}, emu, comp, adb, portas, usa

    def separar(self, emu, comp, adb):
        """O que é de todos ganha lugar próprio."""
        for n, l in emu.items():
            if not n.startswith('caixa-emulador'): mover(arvore(l[0], pids(f'{CAIXA}/{n}')), 'caixa-emulador', 'emulador, de quem estiver usando')
        for n in comp:
            if n.startswith('caixa-compilador'): continue
            todos = pids(f'{CAIXA}/{n}'); mover(list(dict.fromkeys(x for p in todos if COMPILADOR.search(comando(p)) for x in arvore(p, todos))), 'caixa-compilador', 'compilador, de quem estiver usando')
        for l in adb.values(): mover(l, 'caixa-adb', 'adb, de todos')

    def cabe(self, a, b, livre):
        """Os dois juntos, cada um no pico do que está rodando? Emulador roda sozinho: o que sobrou dele no notebook mede décimos de segundo, e vizinho pesado o reprova à toa. Duas compilações, nunca: o compilador é de todos."""
        ta, tb = self.tipos.get(a, {'outro'}), self.tipos.get(b, {'outro'})
        if 'emulador' in ta | tb or 'compilacao' in ta & tb: return False
        return livre - sum(max(0, sum(PICO[t] for t in x) - self.usa.get(d, 0)) for d, x in ((a, ta), (b, tb))) >= FOLGA

    def outro_lugar(self, agora, livre, itens, fila, ultimo, parados):
        """O segundo lugar: o primeiro da fila que couber com quem tem a vez. Passar na frente não faz ninguém perder: quando a vez abre, ela é sempre de quem chegou antes."""
        d, antes = self.segundo, self.segundo
        self.freio.volta(bool(d), parados)
        self.aperto = self.aperto + 1 if livre < SAI else 0; par = (self.dono, d, tuple(sorted(self.tipos.get(self.dono, ()))), tuple(sorted(self.tipos.get(d, ()))))
        if d and (not self.dono or d == self.dono or (d not in itens and agora - self.visto.get(d, 0) > (RESPIRO if not fila or agora - self.desde2 < LONGO else 0))): d = None; (antes in itens or antes == self.dono) or self.chegou.pop(antes, None)
        elif d and (self.freio.um() or ultimo(d)): d = None; diz(f'vez: {antes} sai do segundo lugar')
        elif d and self.aperto >= 2: d = None; self.saiu = agora; self.freio.faltou(); diz(f'vez: {antes} congela, com {livre} MB livres')
        elif d and par != self.par and not self.cabe(self.dono, d, livre): d = None; self.saiu = agora; diz(f'vez: {antes} não cabe mais com {self.dono} ({"+".join(par[2])} e {"+".join(par[3])}, {livre} MB livres)')
        if not d and self.dono and not self.freio.um() and not ultimo(self.dono) and not parados and agora - self.saiu > RESPIRO:
            d = next((x for x in fila if not ultimo(x) and self.cabe(self.dono, x, livre)), None)
            if d: self.desde2 = agora; diz(f'vez: {d} no segundo lugar, com {self.dono} ({"+".join(sorted(self.tipos[d]))} e {"+".join(sorted(self.tipos.get(self.dono, ())))}, {livre} MB livres)')
        self.segundo = d; self.par = (self.dono, d, tuple(sorted(self.tipos.get(self.dono, ()))), tuple(sorted(self.tipos.get(d, ()))))

    def volta(self, livre, parados):
        agora = time.monotonic(); itens, compila, emu, comp, adb, portas, usa = self.olhar(parados); self.separar(emu, comp, adb)
        for d in itens: self.chegou.setdefault(d, agora); self.visto[d] = agora
        for d in [d for d in self.chegou if d not in itens and agora - self.visto.get(d, 0) > RESPIRO]: del self.chegou[d]
        mortos = self.encerrados(list(itens)) if len(itens) > 1 else set()
        def ultimo(d): return d in mortos or d.startswith('minha-vida-madrugada')   # o que um agente já encerrado largou, e a bateria da noite, só rodam se ninguém mais quer
        def ordem(d): return ultimo(d), self.chegou[d]
        fila = sorted((d for d in itens if d not in (self.dono, self.segundo)), key=ordem); antes = self.dono
        if antes:
            respiro = RESPIRO if not fila or agora - self.desde < LONGO else 0
            if (antes not in itens and agora - self.visto.get(antes, 0) > respiro) or (fila and ultimo(antes) and not ultimo(fila[0])):
                self.dono = None; self.chegou.pop(antes, None)
                if antes in itens: self.chegou[antes] = agora        # ainda quer: volta para o fim da fila
        if not self.dono and (prox := sorted({*fila, *({self.segundo} & set(itens))}, key=ordem)): self.dono, self.desde = prox[0], agora; fila = [d for d in fila if d != self.dono]
        if self.dono != antes: diz(f'vez: {self.dono or "livre"}' + (f', depois de {antes}' if antes else ''))

        self.outro_lugar(agora, livre, itens, fila, ultimo, parados); com = {self.dono, self.segundo} - {None}
        esperam = {d: l for d, l in itens.items() if d not in com}
        prender = {x for l in esperam.values() for n in l for x in linhagem(n) if not x.startswith((*DE_TODOS, 'caixa-emulador'))} - {n for d in com for n in itens.get(d, ())}
        # o compilador para com quem pediu, mas só no lugar dele: antes de ser separado, está dentro do comando de alguém
        if compila and not compila & com: prender |= {n for n in comp if n.startswith('caixa-compilador')}
        usuario = self.dono_de(usa) if usa and isinstance(usa, str) else next((self.dono_de(n) for n in emu if not usa and any(n in l for l in itens.values())), None)
        if usuario and usuario not in com: prender |= {n for n in emu if n.startswith('caixa-emulador')}   # quem usa o emulador espera, e ele espera junto
        for n in prender - set(self.presos):
            if por(f'{CAIXA}/{n}/cgroup.freeze', 1): self.presos[n] = time.time(); diz(f'vez: {self.dono_de(n)} espera ({n})')
        for n in set(self.presos) - prender:
            del self.presos[n]
            if n not in parados: por(f'{CAIXA}/{n}/cgroup.freeze', 0)
            self.uso.pop(n, None)
        self.pode = [p for p, n in portas.items() if self.dono_de(n) in com]
        self.esperando = {d: epoca(self.chegou[d]) for d in sorted(esperam, key=self.chegou.get)}
        self.emulador(agora, livre, emu, bool(usa) or any(n in l for n in emu for l in itens.values()), bool(com & set(itens)))

    def emulador(self, agora, livre, emu, em_uso, vez_ocupada):
        """Emulador que ninguém usa, com outro programa pesado na vez (ou faltando memória para um agente começar): desliga, e a bancada religa quando precisar.
        Entre um uso e outro, sem ninguém pedindo a vez, ele fica. Segura a trava da bancada até ele sair, para ninguém o pegar no meio."""
        if self.desligando:
            l, t, f = self.desligando; vivos = [p for p in l if EMULADOR.search(comando(p))]
            if not vivos: f.close(); self.desligando = None
            elif agora - t > 30: [matar(p, signal.SIGKILL) for p in vivos]
            return
        if em_uso or not emu: self.sobra = agora; return
        if not vez_ocupada and not (livre < 4096 and agora - self.sobra > SEM_USO): return
        try: f = open(f'{FILAS}/emulador', 'a')
        except OSError: return
        try: fcntl.flock(f, fcntl.LOCK_EX | fcntl.LOCK_NB)
        except OSError: f.close(); return                          # alguém está com ele agora
        if na_bancada(): f.close(); return
        l = [p for x in emu.values() for p in x]; self.desligando = l, agora, f
        diz('emulador sem uso: desligado para dar lugar'); [matar(p, signal.SIGTERM) for p in l]

    def foto(self): return {'dono': self.dono, 'desde': epoca(self.desde), **({'segundo': self.segundo, 'segundo_desde': epoca(self.desde2)} if self.segundo else {}), 'esperando': self.esperando, 'pode': self.pode, 'presos': self.presos} if self.dono or self.presos else None


def na_bancada():
    """O processo da bancada que está com o emulador: a senha mais antiga de quem ainda vive. 0 = ninguém."""
    try: l = sorted(os.listdir(f'{FILAS}/senhas'))
    except OSError: return 0
    return next((int(p) for s in l if (p := s.rsplit('-', 1)[-1]).isdigit() and b'bancada' in comando(p)), 0)
def linhagem(n):
    """O escopo e os de quem o abriu (o script que chamou o navegador), dentro da caixa."""
    r, l = {n}, set(pids(f'{CAIXA}/{n}'))
    for p in l:
        while (f := ficha(p)) and f[0] > 1:
            p = f[0]
            if p in l: continue
            if not (x := lugar(p)): break
            r.add(x)
    return r


def estado():
    try: return json.loads(ler(ESTADO)) or {}
    except ValueError: return {}
def json_em(p, o):
    with open(p + '.novo', 'w') as f: json.dump(o, f)
    os.replace(p + '.novo', p)


def pedir(caminho, corpo=None):
    chave = re.search(r'^MINHA_VIDA_AGENT_TOKEN="?([^"\n]+)', ler(os.path.expanduser('~/.hermes/.env')).decode(), re.M)[1].strip()
    return urllib.request.urlopen(urllib.request.Request(APP + caminho, corpo and json.dumps(corpo).encode(), {'authorization': 'Bearer ' + chave, 'content-type': 'application/json'}), timeout=10).read()


class Encerrados:
    """Quais destes agentes já acabaram, segundo o app. Em outra linha, de tempos em tempos; sem resposta (app fora do ar ou antigo), vale a última e ninguém novo é dado como encerrado."""
    def __init__(self): self.proxima, self.indo, self.sao = 0, None, set()
    def __call__(self, donos):
        if time.monotonic() >= self.proxima and not (self.indo and self.indo.is_alive()):
            self.proxima = time.monotonic() + 15 * FATOR
            self.indo = threading.Thread(target=self.ir, args=([d for d in donos if '.' not in d],), daemon=True); self.indo.start()
        return self.sao
    def ir(self, donos):
        try: self.sao = {d for d, e in json.loads(pedir('/api/agente/memoria?sessoes=' + ','.join(donos)))['estados'].items() if e not in ('fila', 'rodando')}
        except Exception: pass


class Avisador:
    """Pede ao servidor do app a mensagem que vira a notificação. Em outra linha, para um servidor lento não atrasar a vigia; repete até conseguir."""
    def __init__(self): self.proxima, self.indo = 0, None
    def __call__(self, ep, sessoes):
        if time.monotonic() < self.proxima or (self.indo and self.indo.is_alive()): return
        self.proxima = time.monotonic() + 15 * FATOR
        self.indo = threading.Thread(target=self.ir, args=(ep, sessoes), daemon=True); self.indo.start()
    def ir(self, ep, sessoes):
        try:
            pedir('/api/agente/memoria', {'episodio': ep['id'], 'sessoes': sessoes})
            ep['avisou'] = True; diz('aviso mandado ao dono')
        except Exception as e: diz('aviso não saiu, tento de novo:', type(e).__name__, getattr(e, 'code', ''))


def publicar(pausa, vez, livre):
    """O que está parado agora, para o plugin do Hermes (congelados), o servidor do app e o com-trava (vez). Sem nada para dizer, o arquivo some."""
    v = vez.foto()
    if pausa.episodio or v: json_em(ESTADO, {'em': time.time(), 'livre': livre, **({'episodio': pausa.episodio} if pausa.episodio else {}), **({'vez': v} if v else {}), 'congelados': {**vez.presos, **pausa.parados}})
    elif os.path.exists(ESTADO): os.unlink(ESTADO)


def soltar():
    for n in pastas(CAIXA): congelado(f'{CAIXA}/{n}') and por(f'{CAIXA}/{n}/cgroup.freeze', 0) and diz('solto:', n)
    if num(f'{CAIXA}/memory.swap.max') == SWAP_APERTO: por(f'{CAIXA}/memory.swap.max', SWAP_NORMAL)
    if e := estado(): json_em(ESTADO, {**e, 'congelados': {}})   # o episódio e a ordem da vez ficam: se o vigia voltar já, o dono não recebe outro aviso e ninguém perde o lugar


def vigiar():
    signal.signal(signal.SIGTERM, lambda *_: sys.exit(0))
    porteiro, pausa, n = Porteiro(), Pausa(Avisador()), 0; nav = Uso(pausa.dono); faxina, vez, abas = Faxina(nav), Vez(pausa.dono, Encerrados(), nav, Freio(lambda: pausa.encerrou)), Abas()
    diz(f'vigiando {FATIA}: {disponivel()} MB livres')
    while True:
        parados, livre = set(), disponivel()
        # a memória primeiro, e um erro numa parte não para as outras
        for nome, f in (('pausa', lambda: parados.update(pausa.volta(livre, set(vez.presos)))), ('caixa', porteiro.volta), ('uso', lambda: nav.volta(parados | set(vez.presos))), ('vez', lambda: vez.volta(livre, parados)),
                        ('estado', lambda: publicar(pausa, vez, livre)), ('faxina', lambda: n % 10 or faxina.volta(parados | set(vez.presos))), ('abas', lambda: n % 5 or abas.volta())):
            try: f()
            except Exception as e: diz(f'erro em {nome}: {type(e).__name__} {e}')
        n += 1; time.sleep(PASSO)


if __name__ == '__main__':
    soltar() if sys.argv[1:] == ['soltar'] else vigiar()
