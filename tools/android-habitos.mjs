// Leva os ícones, os modelos e as palavras dos hábitos do app web para o Android (assets/kobo/habitos.json).
//   node tools/android-habitos.mjs      rode de novo se HI ou HTPL mudarem em habitos.js
// Cada desenho vira uma lista de caminhos SVG: d = caminho, k = classe (d preenchido suave, w branco, s sólido, t traço fino), r = giro [graus, x, y].
import { writeFileSync } from 'node:fs';
import { habitosDoWeb } from './habitos-fonte.mjs';

const { HI, HI_CAT, HEMO, HTPL } = habitosDoWeb(() => '2026-12-22');
const n = v => +(+v).toFixed(3);
const elipse = (x, y, a, b) => `M${n(x - a)} ${n(y)}a${a} ${b} 0 1 0 ${n(2 * a)} 0a${a} ${b} 0 1 0 ${n(-2 * a)} 0z`;
const caixa = (x, y, w, h, r) => r ? `M${n(x + r)} ${n(y)}h${n(w - 2 * r)}a${r} ${r} 0 0 1 ${r} ${r}v${n(h - 2 * r)}a${r} ${r} 0 0 1 ${-r} ${r}h${n(2 * r - w)}a${r} ${r} 0 0 1 ${-r} ${-r}v${n(2 * r - h)}a${r} ${r} 0 0 1 ${r} ${-r}z` : `M${n(x)} ${n(y)}h${n(w)}v${n(h)}h${n(-w)}z`;
function partes(svg) {
  const out = []; let grupo = null;
  for (const m of svg.matchAll(/<\/g>|<(\w+)([^>]*?)\/?>/g)) {
    if (m[0] === '</g>') { grupo = null; continue; }
    const a = Object.fromEntries([...m[2].matchAll(/([\w-]+)="([^"]*)"/g)].map(x => [x[1], x[2]]));
    const g = a.transform ? /^rotate\((-?[\d.]+) ([\d.]+) ([\d.]+)\)$/.exec(a.transform)?.slice(1).map(Number) : null;
    if (a.transform && !g) throw new Error('giro desconhecido: ' + a.transform);
    if (m[1] === 'g') { grupo = g; continue; }
    const v = k => Number(a[k] || 0);
    const d = { path: () => a.d, circle: () => elipse(v('cx'), v('cy'), v('r'), v('r')), ellipse: () => elipse(v('cx'), v('cy'), v('rx'), v('ry')), rect: () => caixa(v('x'), v('y'), v('width'), v('height'), v('rx')) }[m[1]]?.();
    if (!d) throw new Error('forma desconhecida: ' + m[0]);
    out.push({ d, ...(a.class ? { k: a.class } : {}), ...(g || grupo ? { r: g || grupo } : {}) });
  }
  return out;
}
const icones = Object.entries(HI).map(([id, [nome, cat, busca, svg]]) => ({ id, nome, cat, busca: busca.trim(), partes: partes(svg) }));
const HGEN = /const HGEN=new Set\('([^']+)'/.exec((await import('node:fs')).readFileSync(new URL('../src/client/app/habitos.js', import.meta.url), 'utf8'))[1].split(' ');
writeFileSync(new URL('../android/app/src/main/assets/kobo/habitos.json', import.meta.url), JSON.stringify({ categorias: HI_CAT.map(([id, nome]) => ({ id, nome })), icones, fracas: HGEN, antigos: HEMO, modelos: HTPL }));
console.log(icones.length, 'ícones,', HTPL.length, 'modelos');
