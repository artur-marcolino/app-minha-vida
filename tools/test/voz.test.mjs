// A voz da Rami no servidor: a rota com login (src/voz.js), o caminho até o soquete (servidor/voz/ligar.mjs) e as regras do motor (servidor/voz/motor.py). Roda com: npm test
import { test } from 'node:test';
import assert from 'node:assert/strict';
import http from 'node:http';
import { execFileSync } from 'node:child_process';
import { mkdtempSync, readFileSync, rmSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import worker from '../../src/worker.js';
import { ligarVoz } from '../../servidor/voz/ligar.mjs';
import { vozRoute } from '../../src/voz.js';

const COOKIE = 'mv_s=' + 'a'.repeat(16) + '.' + 'b'.repeat(43), ORIGEM = 'https://mv.teste';
const banco = logado => ({ prepare: sql => ({ bind() { return this; }, async first() { return logado && /FROM sessions/.test(sql) ? { expires: Date.now() + 40 * 86400_000 } : null; }, async run() { return { meta: { changes: 1 } }; }, async all() { return { results: [] }; } }) });
const pedir = (corpo, { logado = true, motor, caminho = '/api/voz', metodo = 'POST', origem = ORIGEM, signal } = {}) => worker.fetch(new Request(ORIGEM + caminho, { method: metodo, signal, headers: { cookie: COOKIE, ...(origem ? { origin: origem } : {}) }, ...(metodo === 'POST' ? { body: typeof corpo === 'string' ? corpo : JSON.stringify(corpo) } : {}) }), { DB: banco(logado), ...(motor ? { VOZ_DELA: motor } : {}) }, { waitUntil() {} });
const ate = async f => { for (let i = 0; i < 200 && !f(); i++) await new Promise(r => setTimeout(r, 20)); };
const som = b => new Response(b, { headers: { 'content-type': 'audio/L16;rate=24000;channels=1' } });

test('voz: a frase vai ao motor e o som volta, sem ficar guardado', async () => {
  const visto = []; const r = await pedir({ texto: 'Oi, Artur.', ritmo: 1.2, outra: 'x' }, { motor: async (c, o) => { visto.push([c, o]); return som(new Uint8Array([1, 2, 3, 4])); } });
  assert.equal(r.status, 200); assert.deepEqual([...new Uint8Array(await r.arrayBuffer())], [1, 2, 3, 4]); assert.match(r.headers.get('content-type'), /L16;rate=24000/); assert.match(r.headers.get('cache-control'), /no-store/);
  assert.deepEqual(visto, [['/falar', { texto: 'Oi, Artur.', ritmo: 1.2 }]]);
});
test('voz: sem login, de outra origem ou com pedido torto, o motor não recebe nada', async () => {
  let n = 0; const motor = async () => { n++; return som(''); }, ok = { texto: 'Oi.' };
  assert.equal((await pedir(ok, { motor, logado: false })).status, 401);
  for (const origem of ['https://outro.site', '']) assert.equal((await pedir(ok, { motor, origem })).status, 403);
  for (const x of ['', '{', {}, { texto: '' }, { texto: '  ' }, { texto: 5 }, { texto: 'a'.repeat(2001) }, { texto: 'a', ritmo: 9 }, { texto: 'a', ritmo: '1' }]) assert.equal((await pedir(x, { motor })).status, 400, JSON.stringify(x).slice(0, 40));
  assert.equal((await pedir(ok, { motor, caminho: '/api/voz/../saude' })).status, 404); assert.equal((await pedir(ok, { motor, caminho: '/api/voz/outra' })).status, 404); assert.equal((await pedir(null, { motor, metodo: 'GET' })).status, 404);
  assert.equal(n, 0);
});
test('voz: motor fora do ar chega ao app com o nome certo', async () => {
  for (const motor of [undefined, async () => { throw new Error('ENOENT'); }, async () => new Response('x', { status: 500 })]) for (const caminho of ['/api/voz', '/api/voz/acordar']) {
    const r = await pedir({ texto: 'Oi.' }, { motor, caminho }); assert.equal(r.status, 503); assert.equal((await r.json()).error.code, 'voz_fora');
  }
});
test('voz: acordar não manda texto nenhum', async () => {
  const visto = []; const r = await pedir('', { caminho: '/api/voz/acordar', motor: async (c, o) => { visto.push([c, o]); return Response.json({ ok: true }); } }); assert.equal(r.status, 204); assert.deepEqual(visto, [['/acordar', {}]]);
  { let n = 0; const env = { BOCA: { acordar: () => n++ } }; for (const [q, v] of [['', 0], ['?boca=1', 1]]) { const u = new URL('http://x/api/voz/acordar' + q); await vozRoute(new Request(u, { method: 'POST' }), { ...env, VOZ_DELA: async () => Response.json({ ok: true }) }, u); assert.equal(n, v, 'o Sonnet só acorda com a chave ligada'); } }
});
test('voz: pelo soquete, em fluxo; motor lento não prende; quem saiu corta a geração', { skip: process.platform === 'win32' }, async () => {
  const d = mkdtempSync(join(tmpdir(), 'voz-')), soquete = join(d, 's'); let fechou = 0, resto;
  const s = http.createServer((q, r) => { r.on('close', () => { if (!r.writableFinished) fechou++; }); if (q.url === '/mudo') return; r.writeHead(200, { 'content-type': 'audio/L16' }); r.write('um'); resto = () => r.end('dois'); }); await new Promise(r => s.listen(soquete, r));
  try {
    const env = {}; ligarVoz(env, { MV_VOZ_SOQUETE: soquete });
    const r = await env.VOZ_DELA('/falar', { texto: 'a' }), l = r.body.getReader(); assert.equal(Buffer.from((await l.read()).value).toString(), 'um', 'a primeira parte chega antes do fim'); resto(); assert.equal(Buffer.from((await l.read()).value).toString(), 'dois'); assert.ok((await l.read()).done);
    await assert.rejects(env.VOZ_DELA('/mudo', {}, { prazo: 80 }), /demorou/); await ate(() => fechou); assert.equal(fechou, 1, 'o pedido que demorou foi largado');
    const c = new AbortController(); fechou = 0; const x = await env.VOZ_DELA('/falar', {}, { corta: c.signal }); const lendo = x.arrayBuffer().catch(() => 'cortado'); c.abort(); assert.equal(await lendo, 'cortado'); await ate(() => fechou); assert.equal(fechou, 1);
    const longe = {}; ligarVoz(longe, { MV_VOZ_SOQUETE: join(d, 'nada') }); await assert.rejects(longe.VOZ_DELA('/falar', {}));
  } finally { s.closeAllConnections(); s.close(); rmSync(d, { recursive: true, force: true }); }
});
test('voz: o motor escreve por extenso, corta em orações e para quando ele cala (com um modelo de mentira)', { skip: process.platform === 'win32' }, () => {
  assert.match(execFileSync('python3', ['-I', new URL('./voz_motor_test.py', import.meta.url).pathname], { encoding: 'utf8' }), /^tudo certo/m);
});
test('voz: o serviço nasce sem rede, com teto de memória e fora da fatia dos agentes', () => {
  const u = readFileSync(new URL('../../servidor/voz/minha-vida-voz.service', import.meta.url), 'utf8'), l = readFileSync(new URL('../../servidor/voz/voz.slice', import.meta.url), 'utf8'), q = readFileSync(new URL('../../servidor/voz/minha-vida-voz.socket', import.meta.url), 'utf8');
  assert.match(u, /^RestrictAddressFamilies=AF_UNIX$/m); assert.match(u, /^MemoryMax=\d+M$/m); assert.match(u, /^Slice=voz\.slice$/m); assert.match(l, /^CPUWeight=1000$/m); assert.match(q, /^ListenStream=%t\//m); assert.match(q, /^SocketMode=0600$/m);
});
