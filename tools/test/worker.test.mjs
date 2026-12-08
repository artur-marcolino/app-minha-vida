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
