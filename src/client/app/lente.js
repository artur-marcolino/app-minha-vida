// Lente de vidro líquido (estilo iOS): nas peças que flutuam (barra de baixo, barra de escrever, botões redondos do topo),
// o que está atrás entorta na borda, como uma lente. É um filtro SVG com mapa de deslocamento do tamanho de cada peça.
// Só no Chromium (Android/Chrome/Edge), que aceita url() no backdrop-filter; nos outros fica o vidro normal.
// Sem efeito quando o sistema pede transparência reduzida.

const ALVOS = '.estela-nav, .hm-barra.hm-comp.hm-composer, .tb-btn:not(.tb-add), .hm-tb-ico, .trf-tb-btn, .fin-tb-btn, .pg-agenda .ag-topo-btn';
const MAX = 24;
const NS = 'http://www.w3.org/2000/svg';
const suporta = !!(navigator.userAgentData && window.CSS && CSS.supports('backdrop-filter', 'url(#a) blur(2px)'));
const poucaTransparencia = matchMedia('(prefers-reduced-transparency: reduce)');
let defs = null, seq = 0;
const mapas = new Map(); // "w×h×r" -> dataURL
const vistos = new Map(); // elemento -> { id, chave }

function base() {
  if (defs) return defs;
  const svg = document.createElementNS(NS, 'svg');
  svg.setAttribute('aria-hidden', 'true');
  svg.setAttribute('width', '0'); svg.setAttribute('height', '0');
  svg.style.position = 'absolute'; svg.style.width = '0'; svg.style.height = '0'; svg.style.pointerEvents = 'none';
  defs = document.createElementNS(NS, 'defs');
  svg.appendChild(defs);
  document.body.appendChild(svg);
  return defs;
}

// Mapa: vermelho = deslocamento em x, verde = em y (128 = parado). Perto da borda o conteúdo vem de dentro (lente convexa).
function mapa(w, h, r) {
  const chave = `${w}x${h}x${r}`;
  if (mapas.has(chave)) return mapas.get(chave);
  const cv = document.createElement('canvas'); cv.width = w; cv.height = h;
  const ctx = cv.getContext('2d'); const img = ctx.createImageData(w, h); const d = img.data;
  const cx = w / 2, cy = h / 2, hw = w / 2, hh = h / 2;
  const faixa = Math.max(6, Math.min(h * 0.42, w * 0.42, 22));
  for (let y = 0; y < h; y++) {
    for (let x = 0; x < w; x++) {
      const px = x + 0.5 - cx, py = y + 0.5 - cy;
      const qx = Math.abs(px) - (hw - r), qy = Math.abs(py) - (hh - r);
      let nx = 0, ny = 0, dist;
      if (qx > 0 && qy > 0) { const l = Math.hypot(qx, qy) || 1; nx = Math.sign(px) * qx / l; ny = Math.sign(py) * qy / l; dist = r - l; }
      else if (qx > qy) { nx = Math.sign(px); dist = hw - Math.abs(px); }
      else { ny = Math.sign(py); dist = hh - Math.abs(py); }
      let m = 0;
      if (dist > 0 && dist < faixa) { const t = 1 - dist / faixa; m = t * t; }
      const i = (y * w + x) * 4;
      d[i] = 128 - nx * m * 127; d[i + 1] = 128 - ny * m * 127; d[i + 2] = 128; d[i + 3] = 255;
    }
  }
  ctx.putImageData(img, 0, 0);
  const url = cv.toDataURL('image/png');
  if (mapas.size > 40) mapas.clear();
  mapas.set(chave, url);
  return url;
}

function filtro(el) {
  const b = el.getBoundingClientRect();
  const w = Math.round(b.width), h = Math.round(b.height);
  if (w < 20 || h < 20 || w > 1400) return;
  const r = Math.min(parseFloat(getComputedStyle(el).borderTopLeftRadius) || 0, h / 2, w / 2);
  const chave = `${w}x${h}x${Math.round(r)}`;
  let v = vistos.get(el);
  if (v && v.chave === chave) return;
  const id = v ? v.id : `mv-lente-${++seq}`;
  let f = document.getElementById(id);
  if (!f) {
    f = document.createElementNS(NS, 'filter'); f.id = id;
    f.setAttribute('filterUnits', 'userSpaceOnUse'); f.setAttribute('primitiveUnits', 'userSpaceOnUse');
    f.setAttribute('color-interpolation-filters', 'sRGB');
    const im = document.createElementNS(NS, 'feImage'); im.setAttribute('result', 'mapa'); im.setAttribute('preserveAspectRatio', 'none');
    const dm = document.createElementNS(NS, 'feDisplacementMap');
    dm.setAttribute('in', 'SourceGraphic'); dm.setAttribute('in2', 'mapa');
    dm.setAttribute('xChannelSelector', 'R'); dm.setAttribute('yChannelSelector', 'G');
    f.append(im, dm); base().appendChild(f);
  }
  for (const [k, val] of [['x', 0], ['y', 0], ['width', w], ['height', h]]) f.setAttribute(k, val);
  const im = f.querySelector('feImage');
  for (const [k, val] of [['x', 0], ['y', 0], ['width', w], ['height', h]]) im.setAttribute(k, val);
  im.setAttribute('href', mapa(w, h, Math.round(r)));
  f.querySelector('feDisplacementMap').setAttribute('scale', String(Math.round(Math.min(h, 64) * 0.9)));
  vistos.set(el, { id, chave });
  el.style.setProperty('--mv-lente', `url(#${id})`);
}

const medidor = typeof ResizeObserver === 'function' ? new ResizeObserver(ents => { for (const e of ents) filtro(e.target); }) : null;
let agendado = false;
function varrer() {
  agendado = false;
  for (const [el, v] of vistos) {
    if (!el.isConnected) { medidor.unobserve(el); vistos.delete(el); const f = document.getElementById(v.id); if (f) f.remove(); }
  }
  let n = vistos.size;
  for (const el of document.querySelectorAll(ALVOS)) {
    if (n >= MAX) break;
    if (vistos.has(el) || !el.getClientRects().length) continue;
    medidor.observe(el); filtro(el); n++;
  }
}
function agendar() { if (!agendado) { agendado = true; requestAnimationFrame(varrer); } }

function ligar() {
  const on = suporta && medidor && !poucaTransparencia.matches;
  document.documentElement.classList.toggle('tem-lente', on);
  if (on) agendar();
}
if (suporta && medidor) {
  // A resposta chega em fragmentos. Não varra a página a cada trecho de texto.
  new MutationObserver(lote => {
    for (const m of lote) {
      if (m.target.closest?.('#hm-msgs, #layer, svg')) continue;
      if ([...m.addedNodes, ...m.removedNodes].some(n => n.nodeType === 1)) { agendar(); break; }
    }
  }).observe(document.body, { childList: true, subtree: true });
  if (poucaTransparencia.addEventListener) poucaTransparencia.addEventListener('change', ligar);
  addEventListener('hashchange', agendar);
}
ligar();
