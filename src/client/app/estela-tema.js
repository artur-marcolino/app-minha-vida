// Estela · tema (auto/light/dark) aplicado no início do boot, inclusive offline.
const TEMA_KEY = 'mv.estela.tema';
const VALID = new Set(['auto', 'light', 'dark']);
const META_COLORS = { dark: '#0B0B0F', light: '#0B0B0F' };
const mqLight = typeof matchMedia === 'function' ? matchMedia('(prefers-color-scheme: light)') : null;

export function getTemaPref() {
  try {
    const v = localStorage.getItem(TEMA_KEY);
    if (VALID.has(v)) return v;
  } catch (e) { }
  return 'auto';
}

export function resolveTema(pref = getTemaPref()) {
  if (pref === 'light' || pref === 'dark') return pref;
  return mqLight && mqLight.matches ? 'light' : 'dark';
}

export function getTema() {
  return document.documentElement.dataset.theme || resolveTema();
}

export function syncTemaBtns(pref = getTemaPref()) {
  document.querySelectorAll('[data-es-tema]').forEach(b => {
    b.setAttribute('aria-pressed', String(b.dataset.esTema === pref));
  });
}

// KŌBŌ 98: tema único. O visual novo não tem claro/escuro; o legado roda sempre na variante escura,
// que é a base sobre a qual styles/k98/comum.css remapeia as cores.
export function applyTema(pref = getTemaPref()) {
  const mode = VALID.has(pref) ? pref : 'auto';
  const theme = 'dark';
  document.documentElement.dataset.theme = theme;
  const meta = document.querySelector('meta[name="theme-color"]');
  if (meta) meta.setAttribute('content', META_COLORS[theme]);
  syncTemaBtns(mode);
  try {
    dispatchEvent(new CustomEvent('estela:tema', { detail: { pref: mode, theme } }));
  } catch (e) { }
  return theme;
}

export function setTema(pref) {
  const mode = VALID.has(pref) ? pref : 'auto';
  try { localStorage.setItem(TEMA_KEY, mode); } catch (e) { }
  return applyTema(mode);
}

export function temaControlesHTML() {
  return ''; // KŌBŌ 98: tema único, sem seletor
}
export function temaControlesAntigoHTML() {
  const cur = getTemaPref();
  const opts = [
    ['auto', 'Automático'],
    ['light', 'Claro'],
    ['dark', 'Escuro'],
  ];
  return `<div class="es-tema-row">
   <span class="es-tema-lbl" id="es-tema-lbl">Tema</span>
   <div class="es-tema-seg" role="group" aria-labelledby="es-tema-lbl">
    ${opts.map(([v, l]) => `<button type="button" class="es-tema-btn" data-es-tema="${v}" aria-pressed="${cur === v}">${l}</button>`).join('')}
   </div>
  </div>`;
}

// Aplica imediatamente na carga do módulo (antes de qualquer API ou render).
applyTema();

if (mqLight) {
  const onSys = () => { if (getTemaPref() === 'auto') applyTema('auto'); };
  if (mqLight.addEventListener) mqLight.addEventListener('change', onSys);
  else if (mqLight.addListener) mqLight.addListener(onSys);
}

addEventListener('storage', e => {
  if (e.key === TEMA_KEY) applyTema();
});

document.addEventListener('click', e => {
  const b = e.target && e.target.closest && e.target.closest('[data-es-tema]');
  if (!b) return;
  const v = b.dataset.esTema;
  if (VALID.has(v)) setTema(v);
});
