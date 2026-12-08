// Testes das proteções do servidor (src/worker.js) que não dependem do banco de dados. Roda com: npm test
import { test } from 'node:test';
import assert from 'node:assert/strict';
import worker from '../../src/worker.js';

// D1 falso: responde "sem sessão" para tudo (o suficiente para as rotas testadas aqui)
const env = {
  DB: { prepare: () => ({ bind() { return this; }, first: async () => null, run: async () => ({ meta: { changes: 0 } }), all: async () => ({ results: [] }) }) },
  GOOGLE_CLIENT_ID: 'x', GOOGLE_CLIENT_SECRET: 'y',
};
const ctx = { waitUntil() { } };
const go = (path, init = {}) => worker.fetch(new Request('https://app.test' + path, init), env, ctx);

test('PUT de outro site é recusado antes de qualquer coisa', async () => {
  const r = await go('/api/docs/tasks', { method: 'PUT', headers: { origin: 'https://mal.example' }, body: '{}' });
  assert.equal(r.status, 403);
});

test('POST sem Origin e sem Sec-Fetch-Site é recusado', async () => {
  const r = await go('/api/bank/sync', { method: 'POST', body: '{}' });
  assert.equal(r.status, 403);
});

test('POST da própria origem passa da checagem (e cai no login)', async () => {
  const a = await go('/api/bank/sync', { method: 'POST', headers: { origin: 'https://app.test' }, body: '{}' });
  assert.equal(a.status, 401);
  const b = await go('/api/bank/sync', { method: 'POST', headers: { 'sec-fetch-site': 'same-origin' }, body: '{}' });
  assert.equal(b.status, 401);
});

test('GET /auth/logout não desloga: só volta para o app', async () => {
  const r = await go('/auth/logout', { headers: { cookie: 'mv_s=abc' } });
  assert.equal(r.status, 302);
  assert.equal(r.headers.get('location'), '/');
  assert.equal(r.headers.get('set-cookie'), null);
});

test('POST /auth/logout de outro site é recusado', async () => {
  const r = await go('/auth/logout', { method: 'POST', headers: { origin: 'https://mal.example', cookie: 'mv_s=abc' } });
  assert.equal(r.status, 403);
});

test('POST /auth/logout da própria página apaga o cookie', async () => {
  const r = await go('/auth/logout', { method: 'POST', headers: { origin: 'https://app.test', cookie: 'mv_s=abc' } });
  assert.equal(r.status, 200);
  assert.match(r.headers.get('set-cookie') || '', /mv_s=; .*Max-Age=0/);
});

test('cookie malformado não derruba a requisição', async () => {
  const r = await go('/api/me', { headers: { cookie: 'outro=%E0%A4%A; mv_s=abc' } });
  assert.equal(r.status, 401);
});

/* ---------- tokens cifrados ---------- */
import { sealToken, openToken } from '../../src/worker.js';

test('token do Google: cifra com TOKEN_ENC_KEY e abre de volta', async () => {
  const e = { TOKEN_ENC_KEY: 'chave-de-teste-bem-comprida-e-aleatoria' };
  const s = await sealToken(e, 'ya29.token-de-exemplo');
  assert.match(s, /^enc1:/);
  assert.ok(!s.includes('ya29'));
  assert.equal(await openToken(e, s), 'ya29.token-de-exemplo');
  assert.notEqual(await sealToken(e, 'x'), await sealToken(e, 'x')); // IV novo a cada vez
});

test('token do Google: sem a chave fica como antes; cifrado sem a chave pede reconexão', async () => {
  assert.equal(await sealToken({}, 'abc'), 'abc');
  assert.equal(await openToken({}, 'abc'), 'abc');
  const s = await sealToken({ TOKEN_ENC_KEY: 'k1-k1-k1-k1-k1-k1' }, 'abc');
  await assert.rejects(openToken({}, s), e => e.code === 'needs_reauth');
  await assert.rejects(openToken({ TOKEN_ENC_KEY: 'outra-chave-outra-chave' }, s), e => e.code === 'needs_reauth');
});

/* ---------- GET /api/docs só com o que mudou ---------- */
function fakeDb(docs) {
  return {
    prepare(sql) {
      let args = [];
      return {
        bind(...a) { args = a; return this; },
        async first() { return /FROM sessions/.test(sql) ? { expires: Date.now() + 864e5 * 170 } : null; },
        async run() { return { meta: { changes: 1 } }; },
        async all() {
          if (/SELECT mod, rev FROM docs/.test(sql)) return { results: docs.map(d => ({ mod: d.mod, rev: d.rev })) };
          if (/SELECT mod, data, rev FROM docs WHERE mod IN/.test(sql)) return { results: docs.filter(d => args.includes(d.mod)).map(d => ({ mod: d.mod, rev: d.rev, data: JSON.stringify(d.data) })) };
          return { results: [] };
        },
      };
    },
  };
}

test('GET /api/docs manda só os módulos com versão diferente da que o aparelho tem', async () => {
  const db = fakeDb([{ mod: 'tasks', rev: 5, data: { items: [{ id: 'a' }] } }, { mod: 'notes', rev: 9, data: { items: [] } }, { mod: 'tx', rev: 2, data: { items: [] } }]);
  const r = await worker.fetch(new Request('https://app.test/api/docs', { headers: { cookie: 'mv_s=abc', 'x-have': JSON.stringify({ tasks: 5, notes: 8 }) } }), { ...env, DB: db }, ctx);
  assert.equal(r.status, 200);
  const j = await r.json();
  assert.deepEqual(Object.keys(j.docs).sort(), ['notes', 'tx']);
  assert.deepEqual(j.same, ['tasks']);
  assert.deepEqual(j.revs, { tasks: 5, notes: 9, tx: 2 });
});

test('GET /api/docs sem x-have manda tudo (aparelho novo ou versão antiga do app)', async () => {
  const db = fakeDb([{ mod: 'tasks', rev: 5, data: { items: [] } }, { mod: 'notes', rev: 9, data: { items: [] } }]);
  const j = await (await worker.fetch(new Request('https://app.test/api/docs', { headers: { cookie: 'mv_s=abc' } }), { ...env, DB: db }, ctx)).json();
  assert.deepEqual(Object.keys(j.docs).sort(), ['notes', 'tasks']);
  assert.deepEqual(j.same, []);
});

test('respostas da API levam os cabeçalhos de segurança', async () => {
  const r = await go('/api/me');
  assert.equal(r.headers.get('x-content-type-options'), 'nosniff');
  assert.match(r.headers.get('strict-transport-security') || '', /max-age=/);
});
