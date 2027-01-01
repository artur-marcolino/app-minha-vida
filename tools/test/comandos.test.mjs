// Os comandos da Rami (servidor/rami/minha_vida.py) rodando de verdade contra este servidor, numa porta de teste.
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { execFile } from 'node:child_process';
import { createServer } from 'node:http';
import { mkdtempSync, rmSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { fileURLToPath } from 'node:url';
import { montar } from './servidor-de-teste.mjs';

const PY = fileURLToPath(new URL('../../servidor/rami/minha_vida.py', import.meta.url));

test('vr por linha de comando: registrar, consultar, acertar, mudar, apagar e desfazer', async t => {
  const s = await montar(t), casa = mkdtempSync(join(tmpdir(), 'mv-h-'));
  t.after(() => rmSync(casa, { recursive: true, force: true }));
  const porta = await new Promise(r => s.app.servidor.listen(0, '127.0.0.1', () => r(s.app.servidor.address().port)));
  writeFileSync(join(casa, '.env'), `MINHA_VIDA_AGENT_TOKEN=token-do-agente-de-teste\nMINHA_VIDA_URL=http://127.0.0.1:${porta}\n`);
  const mv = (...a) => new Promise(r => execFile('python3', ['-I', PY, ...a], { env: { ...process.env, HERMES_HOME: casa, MINHA_VIDA_URL: '' } }, (e, out) => r({ cod: e ? e.code : 0, j: JSON.parse(out) })));
  assert.equal((await mv('vr')).j.falta_dia_da_recarga, true);
  assert.equal((await mv('vr', 'ajustes', '--dia-da-recarga', '1')).j.dia_da_recarga, 1);
  const r = await mv('vr', 'registrar', '32,50', '--desc', 'Almoço');
  assert.deepEqual([r.cod, r.j.registro.valor, r.j.registro.descricao, r.j.resta], [0, 32.5, 'Almoço', 1767.5]);
  assert.equal((await mv('vr', 'saldo', '1.234,00')).j.resta, 1234);
  assert.equal((await mv('vr', 'editar', r.j.registro.id, '--valor', '30')).j.resta, 1236.5);
  const d = await mv('vr', 'apagar', r.j.registro.id);
  assert.equal((await mv('desfazer', String(d.j.n))).j.ok, true);
  assert.equal((await mv('vr')).j.resta, 1236.5);
  for (const ruim of [['vr', 'registrar'], ['vr', 'registrar', 'abc'], ['vr', 'voar'], ['vr', 'editar', 'nada', '--valor', '3']]) assert.equal((await mv(...ruim)).cod, 1, ruim.join(' '));
});

test('agente criar e corrigir levam o --modelo; sem ele, o pedido sai como sempre saiu', async t => {
  const casa = mkdtempSync(join(tmpdir(), 'mv-h-')), vistos = []; t.after(() => rmSync(casa, { recursive: true, force: true }));
  const s = createServer((req, res) => { let b = ''; req.on('data', x => { b += x; }).on('end', () => { vistos.push([req.method, req.url, JSON.parse(b || '{}')]); res.setHeader('content-type', 'application/json'); res.end('{"ok":true}'); }); });
  await new Promise(r => s.listen(0, '127.0.0.1', r)); t.after(() => s.close()); writeFileSync(join(casa, '.env'), `MINHA_VIDA_AGENT_TOKEN=x\nMINHA_VIDA_URL=http://127.0.0.1:${s.address().port}\n`);
  const mv = (...a) => new Promise(r => execFile('python3', ['-I', PY, ...a], { env: { ...process.env, HERMES_HOME: casa, MINHA_VIDA_URL: '' } }, (e, out) => r(JSON.parse(out))));
  await mv('agente', 'criar', '--conversa', 'c1', '--titulo', 'T', '--objetivo', 'O', '--modelo', 'sonnet'); await mv('agente', 'criar', '--conversa', 'c1', '--titulo', 'T', '--objetivo', 'O');
  await mv('agente', 'corrigir', 'api_1', '--texto', 'X', '--modelo', 'opus'); await mv('agente', 'corrigir', 'api_1', '--texto', 'X');
  assert.deepEqual(vistos.map(v => v[2]), [{ conversa: 'c1', titulo: 'T', objetivo: 'O', modelo: 'sonnet' }, { conversa: 'c1', titulo: 'T', objetivo: 'O' }, { texto: 'X', modelo: 'opus' }, { texto: 'X' }]);
});

test('destaque listar e fechar: a conversa é a dela, --conversa troca, e ajuda ou palavra estranha não fecha nada', async t => {
  const casa = mkdtempSync(join(tmpdir(), 'mv-h-')), vistos = []; let volta = '{"ok":true,"fechados":[{"id":"dq_a1","nome":"Um"}],"nao_achei":[]}'; t.after(() => rmSync(casa, { recursive: true, force: true }));
  const s = createServer((req, res) => { let b = ''; req.on('data', x => { b += x; }).on('end', () => { vistos.push([req.method, req.url, b && JSON.parse(b)]); res.end(volta); }); });
  await new Promise(r => s.listen(0, '127.0.0.1', r)); t.after(() => s.close()); writeFileSync(join(casa, '.env'), 'MINHA_VIDA_AGENT_TOKEN=x\n');
  const mv = (...a) => new Promise(r => execFile('python3', ['-I', PY, ...a], { env: { PATH: process.env.PATH, HERMES_HOME: casa, HERMES_SESSION_ID: 'conv-dela', MINHA_VIDA_URL: `http://127.0.0.1:${s.address().port}` } }, (e, out) => r({ cod: e ? e.code : 0, out, pediu: vistos.splice(0) })));
  assert.deepEqual((await mv('destaque', 'listar')).pediu, [['GET', '/api/agente/destaques?conversa=conv-dela', '']]);
  assert.deepEqual((await mv('destaque', 'fechar', 'dq_a1', 'arq_00000000000000000001', '--conversa', 'outra')).pediu, [['POST', '/api/agente/destaques/fechar', { conversa: 'outra', ids: ['dq_a1', 'arq_00000000000000000001'] }]]);
  for (const ruim of [['fechar'], ['fechar', 'tudo'], ['fechar', 'dq_a1', 'ajuda'], ['fechar', 'dq_a1', '--help'], ['voar'], ['listar', 'x'], []]) assert.deepEqual((await mv('destaque', ...ruim)).pediu, [], ruim.join(' '));
  volta = '{"ok":true,"fechados":[],"nao_achei":["dq_a1"]}'; const r = await mv('destaque', 'fechar', 'dq_a1'); assert.equal(r.cod, 1); assert.match(r.out, /Nenhum deles/);
});
