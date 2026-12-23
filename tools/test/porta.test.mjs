// A porta de entrada (porta/porta.js): repassa tudo como veio e responde direito quando o notebook está fora.
import { test } from 'node:test';
import assert from 'node:assert/strict';
import porta from '../../porta/porta.js';

const casa = f => ({ CASA: { fetch: async (u, o) => f(new Request(u, { ...o, ...(o.body ? { duplex: 'half' } : {}) }), o) } });

test('repassa método, caminho, corpo, cookies e marca que veio da porta', async () => {
  let visto;
  const env = casa(async (r, o) => {
    visto = { m: r.method, u: r.url, p: r.headers.get('x-mv-porta'), c: r.headers.get('cookie'), o: r.headers.get('origin'), b: await r.text(), red: o.redirect };
    const h = new Headers([['Set-Cookie', 'a=1'], ['Set-Cookie', 'b=2'], ['x-y', 'z']]);
    return new Response('feito', { status: 201, headers: h });
  });
  const r = await porta.fetch(new Request('https://app.test/api/docs/tasks?x=1', { method: 'PUT', body: '{"a":"ção"}', headers: { cookie: 'mv_s=k', origin: 'https://app.test', 'x-mv-porta': '0' } }), env);
  assert.deepEqual(visto, { m: 'PUT', u: 'http://minha-vida.casa/api/docs/tasks?x=1', p: '1', c: 'mv_s=k', o: 'https://app.test', b: '{"a":"ção"}', red: 'manual' });
  assert.equal(r.status, 201); assert.equal(await r.text(), 'feito'); assert.deepEqual(r.headers.getSetCookie(), ['a=1', 'b=2']);
});
test('redirecionamento e 304 passam sem mudar', async () => {
  for (const [st, h] of [[302, { location: 'https://accounts.google.com/x' }], [304, { etag: '"a"' }]]) {
    const r = await porta.fetch(new Request('https://app.test/'), casa(() => new Response(null, { status: st, headers: h })));
    assert.equal(r.status, st); for (const [k, v] of Object.entries(h)) assert.equal(r.headers.get(k), v);
  }
});
test('notebook fora: JSON para o app, página para o navegador', async () => {
  const env = casa(() => { throw new Error('sem túnel'); });
  const a = await porta.fetch(new Request('https://app.test/api/me'), env);
  assert.equal(a.status, 503); assert.equal((await a.json()).error.code, 'casa_fora');
  const p = await porta.fetch(new Request('https://app.test/', { headers: { accept: 'text/html' } }), env);
  assert.equal(p.status, 503); assert.match(await p.text(), /notebook/);
});
