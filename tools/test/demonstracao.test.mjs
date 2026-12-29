// O servidor de demonstração (ferramentas/servidor-teste.mjs) responde o Controle sozinho: é com ele que o app novo é provado no Windows, onde não há Hermes.
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { spawn } from 'node:child_process';
import { mkdtempSync, rmSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';

test('Controle no servidor de demonstração: lê todas as telas, grava, desfaz e anota', { timeout: 60e3 }, async t => {
  const porta = 18000 + process.pid % 2000, base = 'http://127.0.0.1:' + porta, pasta = mkdtempSync(join(tmpdir(), 'mv-demo-'));
  const p = spawn(process.execPath, ['ferramentas/servidor-teste.mjs', String(porta), pasta], { stdio: 'ignore' }); t.after(async () => { const fim = new Promise(ok => p.on('exit', ok)); p.kill(); await fim; rmSync(pasta, { recursive: true, force: true }); });
  for (let i = 0; i < 100; i++) { try { if ((await fetch(base + '/saude')).ok) break; } catch { /* subindo */ } await new Promise(ok => setTimeout(ok, 200)); }
  const cookie = (await fetch(base + '/auth/dev', { redirect: 'manual' })).headers.getSetCookie().map(x => x.split(';')[0]).find(x => x.startsWith('mv_s=')); assert.ok(cookie, 'entrou');
  const ctl = async (m, c, b) => { const r = await fetch(base + '/api/controle' + c, { method: m, headers: { cookie, origin: base, 'content-type': 'application/json' }, ...(b ? { body: JSON.stringify(b) } : {}) }); return { status: r.status, j: await r.json() }; };
  const geral = await ctl('GET', ''); assert.equal(geral.status, 200); assert.equal(geral.j.hermes.ok, true); assert.ok(geral.j.ajustes.length >= 70);
  const vazios = geral.j.ajustes.filter(x => !x.fixo && (x.valor == null || x.texto == null || /null|NaN|undefined/.test(x.texto))); assert.deepEqual(vazios.map(x => [x.id, x.valor, x.texto]), [], 'todo ajuste tem valor e palavras');
  for (const area of ['modelos', 'permissoes', 'ferramentas', 'skills', 'memoria', 'conexoes', 'agendadas', 'agentes', 'saude', 'avancado']) { const r = await ctl('GET', '/' + area); assert.deepEqual([area, r.status, r.j.faltou], [area, 200, undefined]); }
  assert.equal((await ctl('GET', '/saude')).j.saude.hermes.no_ar, true); assert.equal((await ctl('GET', '/agendadas')).j.agendadas.length, 1);
  const valor = async () => (await ctl('GET', '/ajuste/memory.write_approval')).j.ajuste.valor; assert.equal(await valor(), false);
  const r = await ctl('PUT', '/ajuste/memory.write_approval', { valor: true }); assert.deepEqual([r.status, r.j.mudou], [200, true]); assert.equal(await valor(), true);
  assert.equal((await ctl('GET', '/historico')).j.mudancas[0].ajuste, 'memory.write_approval');
  assert.equal((await ctl('POST', `/historico/${r.j.n}/desfazer`, {})).status, 200); assert.equal(await valor(), false);
  const m = await ctl('POST', '/memoria', { onde: 'voce', acao: 'por', texto: 'Uma anotação de teste.' }); assert.equal(m.status, 200); assert.ok((await ctl('GET', '/memoria')).j.memoria.voce.itens.includes('Uma anotação de teste.'));
  const g = await ctl('POST', '/agendadas', { nome: 'Teste', pedido: 'Diga oi.', dias: [1], hora: '08:00' }); assert.equal(g.status < 300, true, JSON.stringify(g.j)); assert.equal((await ctl('GET', '/agendadas')).j.agendadas.length, 2);
});
