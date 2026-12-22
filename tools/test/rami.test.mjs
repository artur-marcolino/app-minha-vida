// Rami e trabalhos: rota de cada execução, históricos juntos e a fila com dois ao mesmo tempo (SQLite de verdade).
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync, readdirSync } from 'node:fs';
import { DatabaseSync } from 'node:sqlite';
import { caminhoHermes, juntarHistoricos, instrucoesRami, quandoAgora, pedidoDoTrabalho, guardarTrabalho, tocarTrabalhos, trabalhosDaConversa, resumoDaOutra } from '../../src/rami.js';
import { limparMensagens } from '../../src/historico.js';
import { hermesRoute } from '../../src/hermes.js';

const pasta = new URL('../../migrations/', import.meta.url);
function banco() {
  const db = new DatabaseSync(':memory:');
  for (const f of readdirSync(pasta).filter(f => f.endsWith('.sql')).sort()) db.exec(readFileSync(new URL(f, pasta), 'utf8'));
  const prepare = sql => { let a = []; const s = {
    bind(...x) { a = x; return s; }, async first() { return db.prepare(sql).get(...a) ?? null; }, async all() { return { results: db.prepare(sql).all(...a) }; },
    async run() { return { meta: { changes: Number(db.prepare(sql).run(...a).changes) } }; } }; return s; };
  return { raw: db, prepare, async batch(l) { const o = []; for (const s of l) o.push(await s.run()); return o; } };
}

test('execução da Rami vai para o perfil dela, com a chave dela', () => {
  const env = { HERMES_KEY: 'h', RAMI_KEY: 'r' };
  assert.deepEqual(caminhoHermes(env, '/v1/runs/run_rami_abc123/events'), { path: '/p/rami/v1/runs/run_abc123/events', chave: 'r' });
  assert.deepEqual(caminhoHermes(env, '/v1/runs/run_abc123/stop'), { path: '/v1/runs/run_abc123/stop', chave: 'h' });
  assert.deepEqual(caminhoHermes(env, '/v1/runs', 'rami'), { path: '/p/rami/v1/runs', chave: 'r' });
});

test('históricos juntos: ordem do tempo e mensagem repassada aparece uma vez', () => {
  const rami = [
    { id: 1, role: 'user', content: 'oi', timestamp: 10 }, { id: 2, role: 'assistant', content: 'Oi!', timestamp: 11 },
    { id: 3, role: 'user', content: 'e agora?', timestamp: 20 },
  ];
  const hermes = [{ id: 1, role: 'user', content: 'e agora?', timestamp: 36 }, { id: 2, role: 'assistant', content: 'Sou o Hermes.', timestamp: 40 }];
  assert.deepEqual(juntarHistoricos(hermes, rami).map(m => m.id), ['r1', 'r2', 1, 2]);
  assert.equal(juntarHistoricos([], rami).length, 3);
  assert.equal(juntarHistoricos(hermes, []), hermes);
});

test('a Rami sabe que dia é hoje em São Paulo, mesmo de madrugada em UTC', () => {
  const t = quandoAgora(Date.parse('2026-12-23T01:30:00Z')); // 22/12, 22:30 em São Paulo
  assert.match(t, /22:30/);
  assert.match(t, /hoje, terça-feira = 2026-12-22/);
  assert.match(t, /sexta-feira = 2026-12-25/);
  const i = instrucoesRami('api_1', { trabalhos: [{ titulo: 'X', estado: 'fila' }] });
  assert.match(i, /ID desta conversa: api_1/);
  assert.match(i, /"X" \(na fila\)/);
});

test('cartão de trabalho sai do resultado embrulhado da ferramenta', () => {
  const m = limparMensagens([
    { id: 1, role: 'assistant', content: '', tool_calls: [{ id: 't', function: { name: 'mcp__app__passar_ao_hermes', arguments: '{"titulo":"A"}' } }], timestamp: 1 },
    { id: 2, role: 'tool', tool_call_id: 't', timestamp: 2, content: '<untrusted_tool_result source="mcp__app__passar_ao_hermes">\nAviso.\n\n{"result": "{\\"ok\\": true, \\"trabalho\\": \\"api_9\\", \\"titulo\\": \\"A\\"}"}\n</untrusted_tool_result>' },
  ]);
  assert.deepEqual(m[0].chamadas[0].trabalho, { id: 'api_9', titulo: 'A' });
});

test('resumo da outra: só falas, da mais antiga para a mais nova, com teto', () => {
  const r = resumoDaOutra([{ papel: 'dono', texto: 'oi' }, { papel: 'hermes', texto: 'fala' }, { papel: 'sistema', texto: 'x' }], 'Hermes');
  assert.match(r, /Dono: oi\nHermes: fala$/);
  assert.equal(resumoDaOutra([], 'Rami'), '');
});

function cena() {
  const DB = banco(), env = { DB };
  const runs = {}, avisos = [];
  let n = 0;
  const acoes = {
    estado: async r => runs[r] || { fim: false, status: 'running' },
    continuar: async () => ({ abertas: [], run_id: null }),
    comecar: async t => `run_${t.conv_id}_${++n}`,
    avisar: async t => { avisos.push([t.pai, t.titulo, t.estado]); },
  };
  const novo = (id, pai = 'conversa1', at = Date.now()) => guardarTrabalho(env, id, pai, pedidoDoTrabalho({ titulo: id, objetivo: 'faça', nivel: 'simples' }), at);
  const estados = async pai => Object.fromEntries((await trabalhosDaConversa(env, pai || 'conversa1')).map(t => [t.conv_id, t.estado]));
  const run = id => DB.raw.prepare('SELECT run_id FROM hermes_trabalhos WHERE conv_id = ?').get(id).run_id;
  return { env, acoes, runs, avisos, novo, estados, run, tocar: () => tocarTrabalhos(env, acoes) };
}

test('fila: dois rodam juntos, o terceiro espera, e parar um não mexe no outro', async () => {
  const c = cena();
  await c.novo('trab_a', 'conversa1', 1); await c.novo('trab_b', 'conversa2', 2); await c.novo('trab_c', 'conversa1', 3);
  await c.tocar();
  assert.deepEqual(await c.estados(), { trab_a: 'rodando', trab_c: 'fila' });
  assert.deepEqual(await c.estados('conversa2'), { trab_b: 'rodando' });
  c.env.DB.raw.exec("UPDATE hermes_trabalhos SET estado = 'parado' WHERE conv_id = 'trab_a'");
  await c.tocar();
  assert.deepEqual(await c.estados(), { trab_a: 'parado', trab_c: 'rodando' });
  assert.deepEqual(await c.estados('conversa2'), { trab_b: 'rodando' });
  assert.deepEqual(c.avisos, []);
});

test('fila: cada resultado volta para a conversa certa, com um aviso só', async () => {
  const c = cena();
  await c.novo('trab_a', 'conversa1', 1); await c.novo('trab_b', 'conversa2', 2);
  await c.tocar();
  c.runs[c.run('trab_a')] = { fim: true, status: 'completed', saida: 'feito A' };
  c.runs[c.run('trab_b')] = { fim: true, status: 'failed', erro: 'token=abcdef123456' };
  await Promise.all([c.tocar(), c.tocar(), c.tocar()]);
  assert.deepEqual(c.avisos.sort(), [['conversa1', 'trab_a', 'pronto'], ['conversa2', 'trab_b', 'falhou']]);
  assert.equal((await trabalhosDaConversa(c.env, 'conversa1'))[0].resultado, 'feito A');
  assert.equal((await trabalhosDaConversa(c.env, 'conversa2'))[0].resultado, 'token=***');
});

test('fila: subagentes ainda abertos seguram o trabalho, e a continuação vira a execução dele', async () => {
  const c = cena();
  await c.novo('trab_a');
  await c.tocar();
  c.runs[c.run('trab_a')] = { fim: true, status: 'completed', saida: 'deleguei' };
  c.acoes.continuar = async () => ({ abertas: ['deleg_1'], run_id: null });
  await c.tocar();
  assert.equal((await c.estados()).trab_a, 'rodando');
  c.acoes.continuar = async () => ({ abertas: [], run_id: 'run_continuacao1' });
  await c.tocar();
  assert.equal(c.run('trab_a'), 'run_continuacao1');
  assert.equal(c.avisos.length, 0);
});

test('Rami desligada ou recusando: a mensagem chega ao Hermes', async () => {
  for (const chave of ['', 'r']) {
    const DB = banco(), vistos = [];
    DB.raw.exec("INSERT INTO hermes_conv (id, title, created, updated) VALUES ('conversa1', 'x', 1, 1)");
    const env = { DB, HERMES_KEY: 'h', RAMI_KEY: chave, HERMES: { fetch: async u => {
      const p = new URL(u).pathname; vistos.push(p);
      if (p.startsWith('/p/rami/')) return new Response('{}', { status: 503 });
      return Response.json(p === '/v1/runs' ? { run_id: 'run_hermes0001' } : {});
    } } };
    const req = new Request('https://x/api/hermes/conversas/conversa1/enviar', { method: 'POST', body: JSON.stringify({ texto: 'oi', para: 'rami' }) });
    const r = await hermesRoute(req, env, new URL(req.url));
    assert.equal(r.status, 202);
    assert.equal((await r.json()).com, 'hermes');
    assert.equal(vistos.some(p => p.startsWith('/p/rami/')), !!chave);
  }
});

test('conversa sem histórico neste computador continua na lista e abre com um aviso', async () => {
  const DB = banco();
  DB.raw.exec("INSERT INTO hermes_conv (id, title, created, updated) VALUES ('conversa1', 'antiga', 1, 1)");
  const env = { DB, HERMES_KEY: 'h', RAMI_KEY: 'r', HERMES: { fetch: async () => new Response('{}', { status: 404 }) } };
  const u = new URL('https://x/api/hermes/conversas/conversa1/mensagens');
  const r = await hermesRoute(new Request(u), env, u);
  assert.equal(r.status, 200);
  const j = await r.json();
  assert.match(j.mensagens[0].texto, /não está neste computador/);
  assert.equal(DB.raw.prepare('SELECT COUNT(*) AS n FROM hermes_conv').get().n, 1);
});

test('desfazer um evento criado no Google Agenda apaga o evento lá', async () => {
  const { agenteDados } = await import('../../src/agente.js');
  const DB = banco(), apagados = [];
  DB.raw.exec("INSERT INTO agente_log (n, at, mod, item_id, acao) VALUES (7, 1, 'gcal', 'ev1', 'criar')");
  const u = new URL('https://x/api/agente/desfazer/7');
  const r = await agenteDados(new Request(u, { method: 'POST' }), { DB }, u, { gcalTool: async (_, t, a) => { apagados.push([t, a.eventId]); } });
  assert.equal(r.status, 200);
  assert.deepEqual(apagados, [['delete_event', 'ev1']]);
  assert.equal(DB.raw.prepare('SELECT desfeito FROM agente_log WHERE n = 7').get().desfeito, 1);
});
