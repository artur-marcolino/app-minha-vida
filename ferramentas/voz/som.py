"""O microfone e a caixa de som do emulador, pela porta de controle dele (gRPC). Nada passa pelo som do notebook: não grava o quarto do dono nem toca nada nele.
O microfone é contínuo, como um de verdade: ruído fraco o tempo todo e a fala quando ela é posta. Quem fala com o microfone do app fechado não é ouvido depois."""
import array, glob, os, queue, random, re, sys, threading, time, wave
sys.path.insert(0, os.path.expanduser('~/Android/voz/grpc'))
import grpc, emulator_controller_pb2 as pb, emulator_controller_pb2_grpc as rpc
HZ = 16000; PASSO = 960; ADIANTE = .18 # pedaços de 60 ms, mandados um pouco antes da hora: com o notebook ocupado, o microfone não engasga (o emulador guarda até 0,3 s)

def _porta():
    for a in glob.glob(os.environ.get('XDG_RUNTIME_DIR', '') + '/avd/running/pid_*.ini') + glob.glob(os.path.expanduser('~/.android/avd/running/pid_*.ini')):
        t = dict(l.split('=', 1) for l in open(a).read().splitlines() if '=' in l)
        if t.get('port.serial') == '5580' and os.path.exists('/proc/' + re.search(r'pid_(\d+)', a)[1]): return t['grpc.port'], t.get('grpc.token', '')
    sys.exit('o emulador não abriu a porta de controle')

class Som:
    def __init__(self, ruido=12):
        p, t = _porta(); self.meta = [('authorization', 'Bearer ' + t)] if t else []; self.c = rpc.EmulatorControllerStub(grpc.insecure_channel('127.0.0.1:' + p))
        self.falas = queue.Queue(); self.eco = False; self.caixa = []; self.vivo = True; self.falando = threading.Event(); self.erro = ''
        r = random.Random(3); self.fundo = [array.array('h', [r.randint(-ruido, ruido) for _ in range(PASSO)]) for _ in range(50)]
        for f in (self._mic, self._ouve): threading.Thread(target=f, daemon=True).start()
    def _mic(self):
        while self.vivo:
            try: self.c.injectAudio(self._pacotes(), metadata=self.meta)
            except grpc.RpcError as e: self.erro = str(e.code()); time.sleep(.5)
    def _pacotes(self):
        f = pb.AudioFormat(samplingRate=HZ, channels=pb.AudioFormat.Mono, format=pb.AudioFormat.AUD_FMT_S16); atual, i = None, 0; prox = time.time(); n = 0
        while self.vivo:
            prox += PASSO / HZ; d = prox - ADIANTE - time.time()
            if d > 0: time.sleep(d)
            elif d < -.5: i += int(-d * HZ) // PASSO * PASSO; prox = time.time() # o app fechou o microfone: o que se falou nesse tempo não é guardado
            if atual is None and not self.falas.empty(): atual, i = self.falas.get(), 0; self.falando.set()
            b = self.fundo[n % 50]; n += 1
            if atual is not None:
                x = atual[i:i + PASSO]; i += PASSO
                if len(x) < PASSO: atual = None; self.fim = prox; self.falando.clear()
                else: b = array.array('h', [max(-32768, min(32767, u + v)) for u, v in zip(x, b)])
            elif self.eco:
                k = b''.join(b_ for t, b_ in self.caixa[-20:] if t > time.time() - .3)[-PASSO * 2:]
                if len(k) == PASSO * 2: b = array.array('h', k)
            yield pb.AudioPacket(format=f, timestamp=int(time.time() * 1e6), audio=b.tobytes())
    def _ouve(self):
        f = pb.AudioFormat(samplingRate=HZ, channels=pb.AudioFormat.Mono, format=pb.AudioFormat.AUD_FMT_S16)
        while self.vivo:
            try:
                for p in self.c.streamAudio(f, metadata=self.meta): self.caixa.append((time.time(), p.audio))
            except grpc.RpcError as e: self.erro = str(e.code()); time.sleep(.5)
    def por(self, arquivo):
        """Fala este arquivo no microfone. Volta quando a fala acaba."""
        with wave.open(arquivo) as w: assert (w.getframerate(), w.getnchannels()) == (HZ, 1); x = array.array('h', w.readframes(w.getnframes()))
        self.fim = 0; self.falas.put(x)
        def terminou():
            t = time.time()
            while not self.fim:
                if time.time() - t > len(x) / HZ + 8: raise RuntimeError("o microfone do emulador parou de receber som: " + self.erro)
                time.sleep(.01)
            return self.fim
        return terminou
    def picos(self, desde):
        """[(quando, pico)] do que o aparelho tocou."""
        return [(t, max(map(abs, array.array('h', b)), default=0)) for t, b in list(self.caixa) if t >= desde]
    def primeira_voz(self, desde, minimo=700, janela=12):
        """Quando a voz começou a sair da caixa: a maior parte de um quarto de segundo acima do volume, para não contar um bipe."""
        l = self.picos(desde)
        for i in range(len(l) - janela):
            if l[i][1] > minimo and sum(p > minimo for _, p in l[i:i + janela]) >= janela * .7: return l[i][0]
