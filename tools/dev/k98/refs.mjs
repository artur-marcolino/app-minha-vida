// Fotografa as telas de referência do redesign KŌBŌ 98 (docs/redesign/telas) no Edge 9333.
// Uso: node tools/dev/k98/refs.mjs <pasta-saida> [Tela1,Tela2]
import { connect } from '../cdp.mjs';
import { writeFileSync, mkdirSync, readdirSync } from 'node:fs';
import { resolve } from 'node:path';
const out = resolve(process.argv[2] || 'k98-refs');
mkdirSync(out, { recursive: true });
const dir = resolve('docs/redesign/telas');
const so = process.argv[3] ? process.argv[3].split(',') : null;
const telas = readdirSync(dir).filter(f => f.endsWith('.html') && f !== 'index.html').map(f => f.replace('.html', '')).filter(t => !so || so.includes(t));
const c = await connect(9333);
for (const t of telas) {
  const pc = !t.startsWith('M') || t === 'Main' || t === 'Movimento';
  const w = pc ? 1440 : 390, h = pc ? 900 : 844;
  await c.size(w, h, !pc, 1);
  await c.go('file:///' + dir.replace(/\\/g, '/') + '/' + t + '.html');
  await c.sleep(2600);
  const full = await c.js('Math.max(document.documentElement.scrollHeight, document.body.scrollHeight)');
  const r = await c.send('Page.captureScreenshot', { format: 'png', captureBeyondViewport: true, clip: { x: 0, y: 0, width: w, height: Math.min(full, 4000), scale: 1 } });
  writeFileSync(out + '/' + t + '.png', Buffer.from(r.data, 'base64'));
  console.log(t, w + 'x' + full);
}
c.close();
