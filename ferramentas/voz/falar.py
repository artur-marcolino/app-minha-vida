"""Fala sintética em português para as provas de voz: nunca a voz do dono. falar.py <saida.wav> "texto com {2.5} de pausa" [faber|dii]
Vozes públicas do Piper, em ~/Android/voz (ferramentas/voz/preparar.sh). Rode com ~/Android/voz/venv/bin/python. Sai em 16 kHz, um canal."""
import re, sys, os, wave, warnings; warnings.filterwarnings('ignore')
import numpy as np
from piper_tts import PiperVoice, SynthesisConfig
D = os.path.expanduser('~/Android/voz/piper'); _m = {}
def motor(v='faber'):
    if v not in _m:
        d = f"{D}/vits-piper-pt_BR-{ {'faber': 'faber-medium', 'dii': 'dii-high'}[v] }"; on = [f for f in os.listdir(d) if f.endswith('.onnx')][0]; _m[v] = PiperVoice.load(f'{d}/{on}')
    return _m[v]
def falar(texto, v='faber', ritmo=1.0):
    out = []; hz = 16000
    for i, p in enumerate(re.split(r'\{([\d.]+)\}', texto)):
        if i % 2: out.append(np.zeros(int(float(p) * hz), np.float32)); continue
        if not p.strip(): continue
        x = np.concatenate([c.audio_float_array for c in motor(v).synthesize(p.strip(), SynthesisConfig(length_scale=1 / ritmo))]); h = motor(v).config.sample_rate
        x = np.interp(np.arange(0, len(x), h / hz), np.arange(len(x)), x).astype(np.float32)
        a = np.abs(x) > .01 * np.abs(x).max(); i0, i1 = np.argmax(a), len(x) - np.argmax(a[::-1]); out.append(x[i0:i1]) # sem o silêncio das pontas: as pausas são as que pedi
    x = np.concatenate(out); return x / max(1e-6, np.abs(x).max()) * .4, hz
def gravar(caminho, x, hz=16000):
    with wave.open(caminho, 'wb') as w: w.setnchannels(1); w.setsampwidth(2); w.setframerate(hz); w.writeframes((np.clip(x, -1, 1) * 32767).astype('<i2').tobytes())
if __name__ == '__main__': gravar(sys.argv[1], *falar(sys.argv[2], *(sys.argv[3:4])))
