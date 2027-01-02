// O ditado no servidor: a rota com login (src/ditado.js) e a parte do motor que não depende do modelo (servidor/ditado/motor.py). Roda com: npm test
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { execFileSync } from 'node:child_process';
import worker from '../../src/worker.js';

const COOKIE = 'mv_s=' + 'a'.repeat(16) + '.' + 'b'.repeat(43), ORIGEM = 'https://mv.teste';
const banco = logado => ({ prepare: sql => ({ bind() { return this; }, async first() { return logado && /FROM sessions/.test(sql) ? { expires: Date.now() + 40 * 86400_000 } : null; }, async run() { return { meta: { changes: 1 } }; }, async all() { return { results: [] }; } }) });
const pedir = (caminho, { logado = true, motor, metodo = 'POST', corpo = new Uint8Array(3200), origem = ORIGEM } = {}) => worker.fetch(new Request(ORIGEM + caminho, { method: metodo, headers: { cookie: COOKIE, ...(origem ? { origin: origem } : {}) }, ...(metodo === 'POST' ? { body: corpo } : {}) }), { DB: banco(logado), ...(motor ? { DITADO: motor } : {}) }, { waitUntil() {} });
const ID = '/api/ditado/abcdef1234567890';

test('ditado: o som vai ao motor e o texto volta', async () => {
  const visto = [];
  const r = await pedir(ID + '?de=1600&fim=1', { motor: async (c, o) => { visto.push([c, o.method, new Uint8Array(await new Response(o.body).arrayBuffer()).length]); return Response.json({ tem: 3200, base: 0, firmes: [], parcial: 'oi' }); } });
  assert.equal(r.status, 200); assert.deepEqual(await r.json(), { tem: 3200, base: 0, firmes: [], parcial: 'oi' });
  assert.deepEqual(visto, [['/s/abcdef1234567890?de=1600&fim=1', 'POST', 3200]]);
  await pedir(ID + '?de=0&cima=1&x=2', { motor: async c => { visto.push(c); return Response.json({ ordem: 'chega' }); } }); assert.equal(visto[1], '/s/abcdef1234567890?de=0&cima=1', 'por cima da voz dela');
  assert.match(r.headers.get('cache-control'), /no-store/);
});
test('ditado: sem login, de outra origem ou com pedido torto, o motor não ouve nada', async () => {
  let ouviu = 0; const motor = async () => { ouviu++; return Response.json({}); };
  assert.equal((await pedir(ID + '?de=0', { motor, logado: false })).status, 401);
  assert.equal((await pedir(ID + '?de=0', { motor, origem: 'https://outro.site' })).status, 403);
  assert.equal((await pedir(ID + '?de=0', { motor, origem: '' })).status, 403);
  for (const c of [ID + '?de=-1', ID + '?de=x', ID, '/api/ditado/../saude?de=0', '/api/ditado/a?de=0']) assert.ok([400, 404].includes((await pedir(c, { motor })).status), c);
  assert.equal((await pedir(ID + '?de=0', { motor, corpo: new Uint8Array(3201) })).status, 400);
  assert.equal((await pedir(ID + '?de=0', { motor, corpo: new Uint8Array(1_100_000) })).status, 413);
  assert.equal(ouviu, 0);
});
test('ditado: sessão perdida e motor fora do ar chegam ao app com o nome certo', async () => {
  let r = await pedir(ID + '?de=0', { motor: async () => Response.json({ erro: 'perdida' }, { status: 409 }) });
  assert.equal(r.status, 409); assert.equal((await r.json()).error.code, 'ditado_perdido');
  for (const motor of [undefined, async () => { throw new TypeError('fetch failed'); }, async () => new Response('x', { status: 500 })]) {
    r = await pedir(ID + '?de=0', { motor }); assert.equal(r.status, 503); assert.equal((await r.json()).error.code, 'ditado_fora');
  }
});
test('ditado: cancelar apaga o som no motor', async () => {
  const visto = []; const r = await pedir(ID, { metodo: 'DELETE', motor: async (c, o) => { visto.push(o.method + ' ' + c); return Response.json({ ok: true }); } });
  assert.equal(r.status, 200); assert.deepEqual(visto, ['DELETE /s/abcdef1234567890']);
});
test('ditado: o motor corta nas pausas, corrige e não perde som (com um modelo de mentira)', () => {
  const s = execFileSync('python3', ['-I', new URL('./ditado_motor_test.py', import.meta.url).pathname], { encoding: 'utf8' });
  assert.match(s, /^tudo certo/m);
});
