// Minha Vida · voz no chat do Hermes
// Gravar mensagem de voz (MediaRecorder) e ouvir as respostas (speechSynthesis do próprio aparelho, em pt-BR).
// A transcrição da voz acontece no computador do dono (faster-whisper), pelo Hermes; aqui só grava; o envio é do dono (hermes.js).
import { px } from './k98-icones.js';
import { toast } from './dialogos.js';
import { semTitulo } from './markdown.js';
import { higVibrarAtivo, registrarGravando } from './hig-retorno.js';

const MAX_SEG = 300; // 5 minutos por mensagem
const LER_KEY = 'mv.hermes.lerVoz';

/* ---------- gravação ---------- */
const REC_BARS = 22;
const rec = { mr: null, stream: null, chunks: [], inicio: 0, timer: null, ctx: null, raf: 0, mime: '', onFim: null, cancelado: false, barras: Array(REC_BARS).fill(5) };

export function vozSuportada() {
  return !!(navigator.mediaDevices && navigator.mediaDevices.getUserMedia && typeof MediaRecorder !== 'undefined');
}
export function gravando() { return !!rec.mr && !rec.cancelado; }
registrarGravando(gravando);

function escolherMime() {
  for (const m of ['audio/webm;codecs=opus', 'audio/webm', 'audio/mp4', 'audio/ogg;codecs=opus']) {
    try { if (MediaRecorder.isTypeSupported(m)) return m; } catch { }
  }
  return '';
}

const pad = n => String(n).padStart(2, '0');
function fmtTempo(s) { return `${Math.floor(s / 60)}:${pad(Math.floor(s % 60))}`; }

function atualizarUI() {
  const t = document.getElementById('hm-rec-t');
  if (t) t.textContent = fmtTempo((Date.now() - rec.inicio) / 1000);
  if ((Date.now() - rec.inicio) / 1000 >= MAX_SEG) pararGravacao(false);
}

// medidor de volume: só visual, mostra que o microfone está captando
function medir() {
  try {
    const AC = window.AudioContext || window.webkitAudioContext;
    if (!AC) return;
    rec.ctx = new AC();
    const src = rec.ctx.createMediaStreamSource(rec.stream);
    const an = rec.ctx.createAnalyser();
    an.fftSize = 512;
    src.connect(an);
    const buf = new Uint8Array(an.fftSize);
    let lastAt = 0;
    const loop = now => {
      if (!rec.mr) return;
      an.getByteTimeDomainData(buf);
      let pico = 0;
      for (const v of buf) pico = Math.max(pico, Math.abs(v - 128));
      const el = document.getElementById('hm-rec-lvl');
      if (el) el.style.transform = `scaleX(${Math.min(1, 0.08 + pico / 70).toFixed(3)})`;
      if (!lastAt || now - lastAt >= 85) {
        lastAt = now;
        const h = Math.round(4 + Math.min(1, pico / 56) * 24);
        rec.barras.shift();
        rec.barras.push(h);
        const box = document.getElementById('hm-rec-bars');
        if (box) {
          box.classList.remove('idle');
          const kids = box.children;
          for (let i = 0; i < kids.length && i < rec.barras.length; i++) {
            kids[i].style.height = rec.barras[i] + 'px';
          }
        }
      }
      rec.raf = requestAnimationFrame(loop);
    };
    rec.raf = requestAnimationFrame(loop);
  } catch { }
}

function limpar() {
  clearInterval(rec.timer);
  cancelAnimationFrame(rec.raf);
  try { rec.stream && rec.stream.getTracks().forEach(t => t.stop()); } catch { }
  try { rec.ctx && rec.ctx.close(); } catch { }
  Object.assign(rec, { mr: null, stream: null, chunks: [], timer: null, ctx: null, raf: 0, barras: Array(REC_BARS).fill(5) });
}

// Começa a gravar. onFim(file, segundos) é chamado ao terminar (file null se cancelado ou vazio). onEstado() redesenha a interface.
let solicitacao = null;
export async function iniciarGravacao(onFim, onEstado) {
  if (rec.mr || solicitacao) return false;
  if (!vozSuportada()) { toast('Este navegador não grava áudio.'); return false; }
  pararLeitura();
  const pedido = solicitacao = {};
  try {
    const stream = await navigator.mediaDevices.getUserMedia({ audio: { echoCancellation: true, noiseSuppression: true } });
    if (solicitacao !== pedido) {
      stream.getTracks().forEach(t => t.stop());
      return false;
    }
    rec.stream = stream;
  } catch (e) {
    if (solicitacao !== pedido) return false;
    toast(e && e.name === 'NotAllowedError' ? 'Permita o uso do microfone para gravar.' : 'Não consegui acessar o microfone.');
    return false;
  } finally {
    if (solicitacao === pedido) solicitacao = null;
  }
  rec.mime = escolherMime();
  try {
    rec.mr = new MediaRecorder(rec.stream, rec.mime ? { mimeType: rec.mime, audioBitsPerSecond: 32000 } : undefined);
  } catch {
    limpar();
    toast('Não consegui começar a gravação.');
    return false;
  }
  rec.chunks = [];
  rec.cancelado = false;
  rec.onFim = onFim;
  rec.mr.ondataavailable = e => { if (e.data && e.data.size) rec.chunks.push(e.data); };
  rec.mr.onstop = () => {
    const tipo = (rec.mr && rec.mr.mimeType) || rec.mime || 'audio/webm';
    const dur = (Date.now() - rec.inicio) / 1000;
    const chunks = rec.chunks, cancelado = rec.cancelado, cb = rec.onFim;
    limpar();
    if (onEstado) onEstado();
    if (cancelado || !chunks.length || dur < 0.6) { if (!cancelado && dur < 0.6) toast('Áudio curto demais.'); cb && cb(null); return; }
    const base = tipo.split(';')[0];
    const ext = base === 'audio/mp4' ? 'm4a' : base === 'audio/ogg' ? 'ogg' : 'webm';
    const d = new Date();
    const file = new File(chunks, `Áudio ${pad(d.getHours())}h${pad(d.getMinutes())}.${ext}`, { type: base === 'audio/mp4' ? 'audio/mp4' : base });
    cb && cb(file, dur);
  };
  try { rec.mr.start(1000); }
  catch { limpar(); toast('Não consegui começar a gravação.'); return false; }
  rec.inicio = Date.now();
  rec.timer = setInterval(atualizarUI, 250);
  if (higVibrarAtivo() && navigator.vibrate) try { navigator.vibrate(12); } catch { }
  if (onEstado) onEstado();
  medir();
  return true;
}

export function pararGravacao(cancelar) {
  if (cancelar) solicitacao = null;
  if (!rec.mr) return;
  rec.cancelado ||= !!cancelar;
  try {
    if (rec.mr.state !== 'inactive') rec.mr.stop();
    if (cancelar) rec.stream?.getTracks().forEach(t => t.stop());
  } catch { limpar(); }
}

export function gravacaoHTML(svg) {
  const tempo = rec.inicio ? fmtTempo((Date.now() - rec.inicio) / 1000) : '0:00';
  const barras = rec.barras.map(h => `<i style="height:${h}px"></i>`).join('');
  return `<div id="hm-rec" class="hm-rec" role="group" aria-label="Gravando mensagem de voz">
    <button type="button" class="btn icon hm-rec-x" data-act="hmgravcancel" aria-label="Cancelar gravação" title="Cancelar">${svg('x')}</button>
    <span class="hm-rec-dot" aria-hidden="true"></span>
    <span id="hm-rec-t" class="hm-rec-t" aria-live="off">${tempo}</span>
    <span id="hm-rec-bars" class="hm-rec-meter hm-rec-bars idle" aria-hidden="true">${barras}</span>
    <button type="button" class="btn pri hm-sbtn hm-rec-ok" data-act="hmgravenviar" aria-label="Concluir gravação" title="Concluir gravação"><span class="hm-send-circle" aria-hidden="true">${px('check', 16)}</span></button>
  </div>`;
}

/* ---------- ouvir respostas ---------- */
const fala = { mid: null, onEstado: null };

export function leituraSuportada() { return typeof speechSynthesis !== 'undefined' && typeof SpeechSynthesisUtterance !== 'undefined'; }
export function lendo(mid) { return fala.mid != null && (mid == null || String(fala.mid) === String(mid)); }
export function lerAuto() { try { return localStorage.getItem(LER_KEY) !== '0'; } catch { return true; } }
export function setLerAuto(on) { try { localStorage.setItem(LER_KEY, on ? '1' : '0'); } catch { } }

// Markdown -> texto para falar: tira marcadores de arquivo, código, links, tabelas e símbolos
export function textoParaFala(md) {
  let t = semTitulo(md || '');
  t = t.replace(/\[\[arquivo:arq_[a-z0-9]{20}\]\]/g, ' ');
  t = t.replace(/```[\s\S]*?(```|$)/g, ' (trecho de código) ');
  t = t.replace(/`([^`]+)`/g, '$1');
  t = t.replace(/!\[([^\]]*)\]\([^)]*\)/g, '$1');
  t = t.replace(/\[([^\]]+)\]\([^)]*\)/g, '$1');
  t = t.replace(/https?:\/\/\S+/g, ' link ');
  t = t.split('\n').filter(l => !/^\s*\|?\s*:?-{3,}/.test(l)).map(l => l.replace(/\|/g, ', ')).join('\n');
  t = t.replace(/^\s{0,3}#{1,6}\s+/gm, '').replace(/^\s*>\s?/gm, '').replace(/^\s*[-*+]\s+\[[ xX]\]\s+/gm, '').replace(/^\s*[-*+]\s+/gm, '').replace(/^\s*-{3,}\s*$/gm, '');
  t = t.replace(/(\*\*|__|\*|_|~~)(.+?)\1/g, '$2');
  t = t.replace(/R\$\s?/g, 'R$ ');
  return t.replace(/[ \t]+/g, ' ').replace(/\n{2,}/g, '.\n').trim();
}

function pedacos(t) {
  // frases de até ~220 caracteres: o Chrome no Android corta falas longas
  const frases = t.match(/[^.!?\n]+[.!?]*|\n/g) || [t];
  const out = [];
  let cur = '';
  for (const f of frases) {
    const s = f.trim();
    if (!s) continue;
    if ((cur + ' ' + s).length > 220 && cur) { out.push(cur); cur = s; } else cur = cur ? cur + ' ' + s : s;
  }
  if (cur) out.push(cur);
  return out;
}

function vozPt() {
  const vs = speechSynthesis.getVoices() || [];
  return vs.find(v => /pt[-_]BR/i.test(v.lang) && /natural|neural|online|google/i.test(v.name))
    || vs.find(v => /pt[-_]BR/i.test(v.lang)) || vs.find(v => /^pt/i.test(v.lang)) || null;
}

export function pararLeitura() {
  if (!leituraSuportada()) return;
  const cb = fala.onEstado;
  fala.mid = null;
  fala.onEstado = null;
  try { speechSynthesis.cancel(); } catch { }
  if (cb) cb();
}

export function lerTexto(mid, markdown, onEstado) {
  if (!leituraSuportada()) { toast('Este aparelho não lê textos em voz alta.'); return; }
  if (lendo(mid)) { pararLeitura(); return; }
  pararLeitura();
  const partes = pedacos(textoParaFala(markdown));
  if (!partes.length) return;
  fala.mid = mid;
  fala.onEstado = onEstado;
  const voz = vozPt();
  partes.forEach((p, i) => {
    const u = new SpeechSynthesisUtterance(p);
    u.lang = 'pt-BR';
    if (voz) u.voice = voz;
    u.rate = 1.05;
    if (i === partes.length - 1) u.onend = u.onerror = () => { if (String(fala.mid) === String(mid)) pararLeitura(); };
    speechSynthesis.speak(u);
  });
  if (onEstado) onEstado();
}

// as vozes chegam depois no Chrome
if (leituraSuportada()) try { speechSynthesis.getVoices(); speechSynthesis.addEventListener('voiceschanged', () => { }); } catch { }
