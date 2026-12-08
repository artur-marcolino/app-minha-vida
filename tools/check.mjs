// Confere o que vai para o ar, sem rodar nada (depois de `npm run build`):
//   - dist/index.html sem <script> embutido (a CSP só aceita scripts de arquivo);
//   - JS do build (dist/assets) com `node --check`, e sem <style> nem atributos on*= nos templates;
//   - public/sw.js e dist/sw.js (o service worker, script clássico);
//   - src/*.js (o Worker, em módulos ES) com `node --check`;
//   - src/shared/*.ts e Web Worker com `tsc --noEmit` (TypeScript estrito);
//   - nenhum caractere U+FFFD (acento corrompido).
// Uso: node tools/check.mjs. Sai com código 1 se algo falhar.
import { readFileSync, readdirSync, existsSync } from 'node:fs';
import { spawnSync } from 'node:child_process';
import { fileURLToPath } from 'node:url';
import vm from 'node:vm';

const root = new URL('..', import.meta.url);
const path = p => fileURLToPath(new URL(p, root));
const rd = p => readFileSync(new URL(p, root), 'utf8');
let bad = 0;
const ok = (what, fn) => { try { fn(); console.log('ok   ', what); } catch (e) { bad++; console.error('ERRO ', what, '\n     ', e.message); } };
const nodeCheck = p => { const r = spawnSync(process.execPath, ['--check', path(p)], { encoding: 'utf8' }); if (r.status !== 0) throw new Error((r.stderr || '').trim().split('\n').slice(0, 4).join(' | ')); };
const semFFFD = (p, s) => { if (s.includes('�')) throw new Error(p + ' tem o caractere U+FFFD (acento corrompido)'); };

if (!existsSync(new URL('dist/index.html', root))) { console.error('ERRO  dist/ não existe: rode `npm run build` antes.'); process.exit(1); }
ok('dist/index.html', () => {
  const html = rd('dist/index.html');
  semFFFD('dist/index.html', html);
  if (/<script(?![^>]*\bsrc=)[^>]*>/.test(html)) throw new Error('tem <script> embutido: a CSP (script-src \'self\') vai bloquear');
  if (/<style[\s>]/.test(html)) throw new Error('tem <style> embutido: a CSP (style-src-elem) vai bloquear');
});
for (const f of readdirSync(new URL('dist/assets/', root)).filter(f => f.endsWith('.js'))) ok('dist/assets/' + f, () => {
  const p = 'dist/assets/' + f, s = rd(p);
  nodeCheck(p);
  semFFFD(p, s);
  if (/<style[\s>]/.test(s)) throw new Error('um template cria <style>: mova o CSS para src/client/styles (a CSP bloqueia)');
  const on = s.match(/\son(click|error|load|input|change|submit|keydown|keyup|focus|blur|mouse\w*|pointer\w*)="/i);
  if (on) throw new Error(`atributo ${on[0].trim()} num template: use data-act e o manipulador de eventos (a CSP bloqueia)`);
});
for (const f of ['public/sw.js', 'dist/sw.js']) ok(f, () => new vm.Script(rd(f), { filename: f }));
for (const f of readdirSync(new URL('src/', root)).filter(f => f.endsWith('.js'))) ok('src/' + f, () => nodeCheck('src/' + f));
for (const f of readdirSync(new URL('src/shared/', root)).filter(f => f.endsWith('.ts'))) ok('src/shared/' + f, () => semFFFD('src/shared/' + f, rd('src/shared/' + f)));
ok('TypeScript (tsc --noEmit)', () => {
  const r = spawnSync(process.execPath, [path('node_modules/typescript/bin/tsc'), '--noEmit', '-p', path('tsconfig.json')], { encoding: 'utf8' });
  if (r.status !== 0) throw new Error((r.stdout || r.stderr || '').trim().split('\n').slice(0, 8).join(' | '));
});

const v = (rd('public/sw.js').match(/const V = '([^']+)'/) || [])[1];
console.log(`\nversão do service worker: ${v || '(não achei)'}  ← suba este número a cada publicação (o build acrescenta um hash)`);
if (bad) { console.error(`\n${bad} problema(s).`); process.exit(1); }
console.log('tudo certo.');
