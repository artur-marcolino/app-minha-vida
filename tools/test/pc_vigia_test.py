#!/usr/bin/env python3
r"""O vigia do PC do Artur contra programas de mentira, no próprio PC, por SSH, numa pasta só da prova (C:\RamiProva), que some no fim.
Nada dele é aberto, fechado ou mudado: o "jogo" é um programa nosso que dorme, na sessão dos serviços, sem janela. O que come memória nunca passa de uns 1500 MB, e só roda com 5 GB livres e sem jogo de verdade aberto.
Uso: python3 -I tools/test/pc_vigia_test.py     MV_SO=steam ou pesado roda só essa parte; MV_VIGIA_CS=<arquivo> MV_JOGOS=<arquivo> prova outra versão, para ver a prova falhar na antiga"""
import base64, fcntl, os, re, subprocess, sys, tempfile, threading, time
RAIZ = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__)))); PC = f'{RAIZ}/ferramentas/pc'; P = 'C:\\RamiProva'
SSH = ['ssh', '-o', 'BatchMode=yes', '-o', 'ConnectTimeout=5', '-o', 'LogLevel=ERROR', os.environ.get('MV_PC', 'pc-windows')]
feitas, falhas, medido = 0, [], []
def ps(t, prazo=90):
    c = "$ProgressPreference='SilentlyContinue';[Console]::OutputEncoding=[Text.Encoding]::UTF8;" + t
    r = subprocess.run([*SSH, 'powershell -NoProfile -ExecutionPolicy Bypass -EncodedCommand ' + base64.b64encode(c.encode('utf-16le')).decode()], stdin=subprocess.DEVNULL, capture_output=True, timeout=prazo); return r.stdout.decode('utf-8', 'replace').replace('\r', '').strip()
def confere(nome, ok, extra=''):
    global feitas; feitas += 1; print(('ok    ' if ok else 'FALHA ') + nome, '' if ok else str(extra)[:400], flush=True)
    if not ok: falhas.append(nome)
def pôr(nome, texto): subprocess.run([*SSH, f'cmd /c more > {P}\\{nome}'], input=texto.replace('\n', '\r\n').encode(), stdout=subprocess.DEVNULL, timeout=30)
BASE = dict(SESSAO=0, OLHO=0, CPU=101, CPUJOGO=101, GPU=101, NOVO=0, ATRASO=100000, FALHAS=1000000000)   # a prova roda na sessão dos serviços: o processador que ela mede ali é o nosso
def medidas(**k): pôr('vigia\\medidas.txt', ''.join(f'{a}={b}\n' for a, b in {**BASE, **k}.items()))
def vigia(cmd, prazo=60):
    """Roda o vigia mandando o byte de vida. Devolve (saída, texto, segundos)."""
    p = subprocess.Popen([*SSH, f'{P}\\vigia\\vigia.exe {cmd}'], stdin=subprocess.PIPE, stdout=subprocess.PIPE, stderr=subprocess.STDOUT); t = time.time(); fim = threading.Event()
    def pulsa():
        while not fim.wait(2):
            try: p.stdin.write(b'.'); p.stdin.flush()
            except OSError: return
    threading.Thread(target=pulsa, daemon=True).start(); r = []
    def le():
        for l in p.stdout: r.append((time.time() - t, l.decode('utf-8', 'replace').strip()))
    h = threading.Thread(target=le, daemon=True); h.start(); return p, r, fim, h, prazo
def espera(x):
    p, r, fim, h, prazo = x
    try: p.wait(prazo)
    except subprocess.TimeoutExpired: p.kill()
    fim.set(); h.join(5); return p.returncode, '\n'.join(l for _, l in r)
def rodar(cmd, **k): return espera(vigia(cmd, **k))
def livre(): return int(ps('[int]((Get-CimInstance Win32_OperatingSystem).FreePhysicalMemory/1024)'))
JOGO, CLIENTE = f'{P}\\Riot Games\\League of Legends\\Game\\League of Legends.exe', f'{P}\\Riot Games\\League of Legends\\LeagueClient.exe'
def abrir(exe): ps(f"([wmiclass]'Win32_Process').Create('\"{exe}\" 1 1 600') | Out-Null; Start-Sleep -Milliseconds 700")    # filho do WMI: não morre com esta ligação
def fechar(exe=''): ps(f"Get-Process | Where-Object {{ $_.Path -like '{exe or P + chr(92) + '*'}' }} | Stop-Process -Force; Start-Sleep -Milliseconds 500")
COME = f'{P}\\come.exe'
CS = r"""using System; using System.Collections.Generic; using System.Diagnostics; using System.Runtime.InteropServices; using System.Threading;
static class Come { // come.exe <MB> <MB por segundo> <segundos parado no fim>   |   come.exe diz   |   come.exe atraso <0 ou 1>
  [DllImport("ntdll")] static extern int NtQueryInformationProcess(IntPtr p, int c, out int v, int n, IntPtr r); [DllImport("winmm")] static extern uint timeBeginPeriod(uint ms);
  static int Main(string[] a) {
    var eu = Process.GetCurrentProcess();
    if (a[0] == "diz") { Thread.Sleep(1500); if (a.Length == 1) { using (var f = Process.Start(new ProcessStartInfo(eu.MainModule.FileName, "diz filho") { UseShellExecute = false })) f.WaitForExit(); return 0; } int io, pag; NtQueryInformationProcess(eu.Handle, 33, out io, 4, IntPtr.Zero); NtQueryInformationProcess(eu.Handle, 39, out pag, 4, IntPtr.Zero); Console.WriteLine("nucleos=" + eu.ProcessorAffinity.ToInt64().ToString("x") + " de " + Environment.ProcessorCount + " classe=" + eu.PriorityClass + " disco=" + io + " memoria=" + pag + " cuda=" + Environment.GetEnvironmentVariable("CUDA_VISIBLE_DEVICES")); return 0; }
    if (a[0] == "gira") { eu.PriorityClass = ProcessPriorityClass.Idle; for (int i = 0; i < Environment.ProcessorCount / 2; i++) new Thread(() => { while (true) ; }) { IsBackground = true }.Start(); Thread.Sleep(int.Parse(a[1]) * 1000); return 0; }
    if (a[0] == "atraso") { eu.ProcessorAffinity = (IntPtr)0x800; if (a[1] == "1") for (int i = 0; i < 3; i++) new Thread(() => { while (true) ; }) { IsBackground = true }.Start(); timeBeginPeriod(1); int n = 0; double pior = 0; var s = Stopwatch.StartNew(); while (s.ElapsedMilliseconds < 4000) { double t = s.Elapsed.TotalMilliseconds; Thread.Sleep(5); double d = s.Elapsed.TotalMilliseconds - t - 5; if (d > 12) n++; pior = Math.Max(pior, d); } Console.WriteLine("atrasos=" + n + " pior=" + (int)pior); return 0; }
    int mb = int.Parse(a[0]), ritmo = int.Parse(a[1]); var l = new List<byte[]>(); var w = Stopwatch.StartNew(); var acaso = new Random(1);
    try { for (int i = 0; i * 16 < mb; i++) { var b = new byte[16 << 20]; for (int j = 0; j < b.Length; j += 4096) b[j] = (byte)acaso.Next(); l.Add(b); long falta = (long)((i + 1) * 16000.0 / ritmo) - w.ElapsedMilliseconds; if (falta > 0) Thread.Sleep((int)falta); } } catch (OutOfMemoryException) { Console.WriteLine("acabou a memória que me deram: " + l.Count * 16); return 3; }
    Thread.Sleep(int.Parse(a[2]) * 1000); GC.KeepAlive(l); Console.WriteLine("comi " + l.Count * 16); return 0; } }"""

def provas():
    L = livre(); print('livres no PC:', L, 'MB'); medidas(COMECO=2000, FOLGA=1000, PISO=800, MINIMO=700)
    abrir(CLIENTE); c, s = rodar('pode ja'); confere('cliente do LoL aberto, sem partida: não conta como jogo', c == 0, s); fechar(CLIENTE)
    abrir(JOGO); c, s = rodar(f'rodar --pico 400 {COME} diz'); confere('com a partida aberta, trabalho pequeno roda', c == 0 and 'ele em jogo' in s, s)
    m = re.search(r'nucleos=(\w+) de (\d+) classe=(\w+) disco=(\d) memoria=(\d) cuda=(\S+)', s); n = int(m[2]) if m else 0
    confere('metade dos núcleos, prioridade mínima (processador, disco e memória), sem placa de vídeo, também no filho', bool(m) and bin(int(m[1], 16)).count('1') <= n // 2 and m[3] == 'Idle' and m[4] == '0' and m[5] == '1' and m[6] == '-1', s)
    grande = L - 1000 + 700; c, s = rodar(f'rodar --pico {grande} {COME} 100 100 1'); confere('com a partida aberta, o que não deixa a folga não começa', c == 3 and 'têm de sobrar' in s and 'comecei' not in s, s)
    c, s = rodar(f'rodar {COME} 100 100 1'); confere('quem não diz o pico conta pelo pior já visto', 'pede até 5700' in s or L - 5700 >= 1000, s)
    c, s = rodar(f'rodar --pico 500 {COME} 3000 600 1'); sob = re.search(r'pico (\d+) MB', s); confere('não passa do teto combinado, e isso não vira falha do que se provava', c == 4 and 'chegou ao teto' in s and sob and int(sob[1]) <= 525, s)   # o Windows conta também o pedido que ele recusou
    medidas(COMECO=2000, FOLGA=300, MINIMO=700, PISO=(p := livre() - 400)); c, s = rodar(f'rodar --pico 1500 {COME} 1400 700 20'); m = re.search(r'fechado em (\d+) ms, (\d+) MB livres', s); x = re.search(r'no fim \((\d+) MB', s)
    confere(f'abaixo do piso ({p} MB) encerra tudo em menos de 1 s', c == 4 and 'memória no fim' in s and m and int(m[1]) < 1000, s); confere('e a memória livre quase não passou do piso', bool(x) and int(x[1]) > p - 150, s); x and medido.append(f'piso {p}, viu {x[1]}, fechou em {m[1]} ms, {m[2]} livres depois')
    medidas(COMECO=2000, FOLGA=1000, PISO=800, MINIMO=700, NOVO=600); c, s = rodar(f'rodar --pico 300 {COME} diz'); confere('jogo que acabou de abrir ainda enche a memória: não começa', c == 3 and 'acabou de abrir' in s, s); fechar(JOGO)

    medidas(COMECO=2000, FOLGA=1000, PISO=800, MINIMO=700); x = vigia(f'rodar --pico 600 {COME} 200 400 14'); time.sleep(4); abrir(JOGO); c, s = espera(x)
    confere('ele entra em jogo no meio e os dois cabem: o trabalho segue até o fim', c == 0 and 'comi' in s, s); r = ps(f'Get-Content {P}\\estado\\registro.txt -Encoding UTF8 -Tail 4'); confere('e as regras apertaram', 'regras de jogo' in r, r); fechar(JOGO)
    x = vigia(f'rodar --pico {L + 2000} {COME} 200 400 20'); time.sleep(4); abrir(JOGO); t = time.time(); c, s = espera(x); confere('entra em jogo e não cabem os dois: sai', c == 4 and 'não cabem os dois' in s and time.time() - t < 6, s)
    x = vigia(f'rodar --pico 400 {COME} 200 400 30'); time.sleep(5); pôr('DESLIGADO', 'prova'); t = time.time(); c, s = espera(x); confere('o interruptor continua valendo, com jogo aberto', c == 4 and 'desligado por ele' in s and time.time() - t < 3, (time.time() - t, s)); ps(f'Remove-Item {P}\\DESLIGADO')
    medidas(COMECO=2000, FOLGA=1000, PISO=800, MINIMO=700, ATRASO=-100, VEZES=1); c, s = rodar(f'rodar --pico 400 {COME} 100 400 20'); confere('sinal de engasgo encerra (ou nem começa)', c in (3, 4) and 'engasgar' in s, s); fechar(JOGO)
    a, b = ps(f'{COME} atraso 0'), ps(f'{COME} atraso 1'); na, nb = (int(re.search(r'atrasos=(\d+)', z)[1]) for z in (a, b)); confere('a medida de engasgo enxerga um núcleo tomado por programa comum, e fica calada sem ele', nb >= 4 and na < 4, (a, b)); medido.append(f'canário: calmo {a}; núcleo tomado {b}')
    c, s = rodar('limites 32700'); confere('com 32 GB os limites dobram', re.findall(r'\d+', s) == ['12305', '6152', '3004', '5127'], s)
    pesado(L)

def steam(L):
    M = dict(COMECO=2000, FOLGA=1000, PISO=800, MINIMO=700, RESERVA=1000, LUGARES=2); medidas(**M); rodar('pesado ligar')
    # o download dele: a Steam gastando processador não para o trabalho; outro programa, sim. (o "steam.exe" daqui é nosso, em C:\\RamiProva; a de verdade nunca é tocada)
    medidas(**{**M, 'CPUPESADO': 20}); ps(f"Copy-Item {COME} {P}\\steam.exe; Copy-Item {COME} {P}\\outro.exe")
    def gira(n): ps(f"([wmiclass]'Win32_Process').Create('\"{P}\\{n}.exe\" gira 22') | Out-Null; Start-Sleep 1")
    gira('steam'); c, s = rodar(f'rodar --pico 400 {COME} 100 400 9'); confere('a Steam baixando não conta como ele usando o PC', c == 0 and 'comi 112' in s and ps("(Get-Process steam | Where-Object { $_.Path -like 'C:\\RamiProva*' }).Count") == '1', s); fechar(f'{P}\\steam.exe')
    gira('outro'); c, s = rodar(f'rodar --pico 400 {COME} 100 400 9'); confere('outro programa dele com a mesma carga conta', c in (3, 4) and 'processador ocupado' in s, s); fechar(f'{P}\\outro.exe')
def registro(n=12): return ps(f'Get-Content {P}\\estado\\registro.txt -Encoding UTF8 -Tail {n}')
def pesado(L):
    """O modo pesado: só ligado por alguém, dois trabalhos juntos com reserva, sem hora para acabar. Jogo suspende e ele volta sozinho."""
    M = dict(COMECO=2000, FOLGA=1000, PISO=800, MINIMO=700, RESERVA=1000, LUGARES=2); medidas(**M)
    c, s = rodar(f'rodar --pico 300 --lugar 2 {COME} 50 400 1'); confere('sem modo pesado, o segundo lugar não existe', c == 3 and 'já há um trabalho' in s, s)
    c, s = rodar('pesado ligar'); confere('liga', c == 0 and rodar('pesado')[0] == 0, s)
    a = vigia(f'rodar --pico 500 {COME} 200 400 25'); time.sleep(5); b = vigia(f'rodar --pico 500 --lugar 2 {COME} 200 400 6'); time.sleep(5)
    c, s = rodar(f'rodar --pico 300 --lugar 2 {COME} 50 400 1'); confere('um trabalho por lugar', c == 3 and 'já há um trabalho' in s, s); c, s = rodar(f'rodar --pico 300 --lugar 3 {COME} 50 400 1'); confere('o terceiro lugar não existe', c == 3, s)
    c, s = espera(b); confere('dois trabalhos juntos', c == 0 and 'comi 208' in s and 'lugar 2' in s, s); x = livre(); c, s = rodar(f'rodar --pico {x - 1000 + 250} --lugar 2 {COME} 50 400 1'); confere('o que o primeiro ainda pode pedir conta: o segundo não entra se a reserva não sobrar', c == 3 and 'prometidos' in s, s)
    c, s = espera(a); confere('o primeiro termina inteiro', c == 0 and 'comi 208' in s, s); c, s = rodar(f'rodar --pico 300 {COME} diz'); m = re.search(r'nucleos=(\w+) de (\d+) classe=(\w+) disco=(\d)', s); confere('todos os núcleos menos dois, na prioridade mais baixa', bool(m) and bin(int(m[1], 16)).count('1') == int(m[2]) - 2 and m[3] == 'Idle' and m[4] == '0', s)

    a = vigia(f'rodar --pico 500 {COME} 200 400 12'); time.sleep(4.5); b = vigia(f'rodar --pico 500 --lugar 2 {COME} 200 400 10'); time.sleep(4); ps(f"[IO.File]::WriteAllText('{P}\\estado\\olho.txt', \"livre`n\" + (Get-Date).ToFileTimeUtc())")
    (c1, s1), (c2, s2) = espera(a), espera(b); fonte = open(f'{PC}/vigia.cs').read() + open(f'{PC}/olho.cs', encoding='utf-8-sig').read(); confere('ele mexe e os dois continuam: nada no vigia nem no olho pergunta pelo último toque', (c1, c2) == (0, 0) and 'GetLastInputInfo' not in fonte, (s1, s2))

    # jogo abre: segura; fecha: volta sozinho
    a = vigia(f'rodar --pico 500 {COME} 200 400 62', prazo=120); time.sleep(4.5); b = vigia(f'rodar --pico 500 --lugar 2 {COME} 200 400 60', prazo=120); time.sleep(4.5); abrir(JOGO); t = time.time(); c, s = espera(b)
    confere('jogo abre: o segundo trabalho sai na hora', c == 4 and 'jogo' not in s[:20] and 'modo pesado esperou' in s and time.time() - t < 3, (time.time() - t, s)); c, s = rodar('pesado'); confere('o modo fica suspenso, sem se perder', c == 3 and 'suspenso' in s, s)
    c, s = rodar(f'rodar --pico 300 --lugar 2 {COME} 50 400 1'); confere('com o jogo aberto, segundo trabalho não entra', c == 3, s); fechar(JOGO); c, s = rodar('pesado'); confere('jogo fechou: volta a valer, sem religar', c == 0, s)
    c, s = rodar(f'rodar --pico 300 --lugar 2 {COME} 50 400 1'); confere('e o segundo lugar volta', c == 0 and 'lugar 2' in s, s); c, s = espera(a); r = registro(); confere('o primeiro atravessou o jogo inteiro, apertou e afrouxou sozinho', c == 0 and 'comi 208' in s and 'regras de jogo' in r and 'ele saiu do jogo' in r, (s, r))

    steam(L)
    medidas(**M, DISCO=100000); c, s = rodar(f'rodar --pico 300 {COME} 50 400 1'); confere('disco dele no fim: não começa', c == 3 and 'disco' in s, s); medidas(**M)
    pôr('DESLIGADO', 'prova'); c, s = rodar(f'rodar --pico 300 {COME} 50 400 1'); confere('o interruptor dele manda', c == 3 and 'desligado por ele' in s and rodar('pesado')[0] == 3, s); ps(f'Remove-Item {P}\\DESLIGADO'); confere('religado, o modo volta', rodar('pesado')[0] == 0)
    rodar('pesado ligar'); a = vigia(f'rodar --pico 500 {COME} 200 400 14'); time.sleep(4.5); b = vigia(f'rodar --pico 500 --lugar 2 {COME} 200 400 40'); time.sleep(4.5); rodar('pesado desligar'); c, s = espera(b); confere('desligar tira o segundo trabalho', c == 4 and 'desligado' in s, s); c, s = espera(a); confere('e o primeiro termina', c == 0, s)
    r = ps(f'Test-Path {P}\\estado\\lugar-1.txt, {P}\\estado\\lugar-2.txt'); confere('nenhum lugar fica preso', r.split() == ['False', 'False'], r)

if __name__ == '__main__':
    for n in ('pc', 'pc2'):                                                                            # um lugar da fila de verdade, para não somar três trabalhos no PC
        trava = open(os.path.expanduser(f'~/Android/filas/{n}'), 'a')
        try: fcntl.flock(trava, fcntl.LOCK_EX | (fcntl.LOCK_NB if n == 'pc' else 0)); break
        except OSError: pass
    aberto = ps("(Get-Process | Where-Object { $_.Path -match '\\\\Riot Games\\\\League of Legends\\\\Game\\\\|\\\\steamapps\\\\common\\\\(?!wallpaper)' }).Name"); L = livre()
    if aberto or L < 5000: sys.exit(f'jogo de verdade aberto ({aberto}) ou só {L} MB livres: nada foi testado')
    try:
        ps(f"New-Item -ItemType Directory -Force {P}\\vigia, {P}\\estado, '{P}\\Riot Games\\League of Legends\\Game' | Out-Null")
        for nome, de in (('vigia\\vigia.cs', os.environ.get('MV_VIGIA_CS') or f'{PC}/vigia.cs'), ('vigia\\jogos.txt', os.environ.get('MV_JOGOS') or f'{PC}/jogos.txt'), ('come.cs', None)):
            d = open(de, 'rb').read() if de else CS.encode()
            with tempfile.TemporaryDirectory() as tmp:                                                  # por tar: a entrada do sshd do Windows às vezes não fecha com arquivo grande
                os.makedirs(os.path.dirname(f'{tmp}/{nome}'.replace(chr(92), '/')), exist_ok=True); open(f'{tmp}/{nome}'.replace(chr(92), '/'), 'wb').write(d)
                t = subprocess.Popen(['tar', '-C', tmp, '-cf', '-', '.'], stdout=subprocess.PIPE); subprocess.run([*SSH, f'tar -xf - -C {P}'], stdin=t.stdout, timeout=30); t.wait()
        r = ps(f"$c=\"$env:windir\\Microsoft.NET\\Framework64\\v4.0.30319\\csc.exe\"; & $c /nologo /codepage:65001 /optimize /platform:x64 /out:{P}\\vigia\\vigia.exe {P}\\vigia\\vigia.cs; & $c /nologo /codepage:65001 /optimize /platform:x64 /out:{COME} {P}\\come.cs; Copy-Item {COME} '{JOGO}'; Copy-Item {COME} '{CLIENTE}'")
        if 'error' in r: sys.exit('não compilou:\n' + r)
        L = livre(); medidas(); (steam if os.environ.get('MV_SO') == 'steam' else pesado if os.environ.get('MV_SO') == 'pesado' else lambda _: provas())(L)
    finally:
        fechar(); print('sobrou da prova no PC:', ps(f"Start-Sleep 1; Remove-Item {P} -Recurse -Force -EA 0; (Test-Path {P}); (Get-Process | Where-Object {{ $_.Path -like '{P}\\*' }}).Count").replace('\n', ' '))
    print('\n'.join(medido)); print(f'{feitas - len(falhas)} ok, {len(falhas)} falhas' + (': ' + '; '.join(falhas) if falhas else '')); sys.exit(bool(falhas) or not feitas)
