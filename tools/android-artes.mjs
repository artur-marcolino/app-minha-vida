// Leva os ícones em pixel e o bichinho da Rami do app web para o Android (assets/kobo). Rode de novo se a arte mudar.
import { mkdirSync, readFileSync, writeFileSync } from 'node:fs';
import { rami, RAMI_EXPRESSOES } from '../src/client/app/k98-rami.js';
const fim = new URL('../android/app/src/main/assets/kobo/', import.meta.url);
mkdirSync(fim, { recursive: true });
writeFileSync(new URL('icones.json', fim), JSON.stringify(JSON.parse(readFileSync(new URL('../src/client/k98/icones.json', import.meta.url), 'utf8'))));
const out = {};
for (const e of RAMI_EXPRESSOES) {
  const partes = []; let grupo = '';
  for (const m of rami(e, 32).matchAll(/<g class="([^"]+)">|<\/g>|<path([^>]*)>/g)) {
    if (m[1]) grupo = m[1]; else if (m[0] === '</g>') grupo = '';
    else partes.push({ c: /class="([^"]+)"/.exec(m[2])?.[1] || grupo, f: /fill="([^"]+)"/.exec(m[2])[1], d: / d="([^"]+)"/.exec(m[2])[1] });
  }
  out[e] = partes;
}
writeFileSync(new URL('rami.json', fim), JSON.stringify(out));
writeFileSync(new URL('rami_100.txt', fim), readFileSync(new URL('../src/client/k98/rami_100.txt', import.meta.url)));
console.log(Object.entries(out).map(([k, v]) => k + ':' + v.length).join(' '));
