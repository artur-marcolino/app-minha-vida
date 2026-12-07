// Confere a sintaxe de tudo o que vai para o ar, sem rodar nada:
//   - cada <script> embutido de public/index.html (o app gerado pelo build);
//   - public/api.js e public/sw.js (scripts do navegador);
//   - src/*.js (o Worker, em módulos ES) com `node --check`.
// Uso: node tools/check.mjs   (depois de node tools/build.mjs). Sai com código 1 se algo falhar.
import { readFileSync, readdirSync } from 'node:fs';
import { spawnSync } from 'node:child_process';
import vm from 'node:vm';

const root = new URL('..', import.meta.url);
const rd = p => readFileSync(new URL(p, root), 'utf8');
let bad = 0;
const ok = (what, fn) => { try { fn(); console.log('ok   ', what); } catch (e) { bad++; console.error('ERRO ', what, '\n     ', e.message); } };

const html = rd('public/index.html');
const scripts = [...html.matchAll(/<script(?![^>]*\bsrc=)[^>]*>([\s\S]*?)<\/script>/g)].map(m => m[1]);
scripts.forEach((code, i) => ok(`public/index.html <script> ${i + 1}/${scripts.length}`, () => new vm.Script(code, { filename: `index.html#script${i + 1}` })));
if (html.includes('�')) { bad++; console.error('ERRO  public/index.html tem o caractere U+FFFD (acento corrompido)'); }

for (const f of ['public/api.js', 'public/sw.js']) ok(f, () => new vm.Script(rd(f), { filename: f }));

for (const f of readdirSync(new URL('src/', root)).filter(f => f.endsWith('.js'))) {
  const r = spawnSync(process.execPath, ['--check', new URL('src/' + f, root).pathname.replace(/^\/([A-Za-z]:)/, '$1')], { encoding: 'utf8' });
  ok('src/' + f, () => { if (r.status !== 0) throw new Error((r.stderr || '').trim().split('\n').slice(0, 4).join(' | ')); });
}

const v = (rd('public/sw.js').match(/const V = '([^']+)'/) || [])[1];
console.log(`\nversão do service worker: ${v || '(não achei)'}  ← suba este número a cada publicação`);
if (bad) { console.error(`\n${bad} problema(s).`); process.exit(1); }
console.log('tudo certo.');
