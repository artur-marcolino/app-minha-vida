// Reserva para quando a cota do Claude acaba: desligada de fábrica, agente só com as três linhas, conversa nunca troca sozinha.
import test from 'node:test';
import assert from 'node:assert/strict';
import { mkdtempSync, readFileSync, readdirSync, rmSync, writeFileSync, chmodSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { DatabaseSync } from 'node:sqlite';
import { guardarTrabalho, pedidoDoTrabalho, tocarTrabalhos, trabalhosDaConversa } from '../../src/rami.js';
import { ehCota, marcaDaJanela, pedidoDeFora, quandoVolta } from '../../src/reserva.js';
import { hfetch, tocarFila, execucoesAbertas } from '../../src/hermes.js';
import { guardarKv } from '../../src/controle/estado.js';
import { MARCA_APP } from '../../src/historico.js';
import { ligarFora } from '../../servidor/fora.mjs';

// a frase é a do Claude Code 2.1.358 quando a conta responde "cota esgotada" (lida em 30/12/2026, com servidor de mentira), do jeito que o Hermes a embrulha
const COTA = "HTTP 429: Incomplete upstream response (first upstream attempt: status 429, capture incomplete, native retries denied: 0, upstream said: This request would exceed your account's rate limit. Please try again later.): You've hit your 5-hour limit · resets 3:45pm (America/Sao_Paulo)", MARCADO = 'Kit: kit-codigo\nReserva: gpt\nProjeto: /tmp/projeto\nTeste: node --test a.mjs\n\nConserte a soma em a.mjs e escreva o teste.';
const pasta = new URL('../../migrations/', import.meta.url);
function banco() {
  const db = new DatabaseSync(':memory:');
  for (const f of readdirSync(pasta).filter(f => f.endsWith('.sql')).sort()) db.exec(readFileSync(new URL(f, pasta), 'utf8'));
  const prepare = sql => { let a = []; const s = { bind(...x) { a = x; return s; }, async first() { return db.prepare(sql).get(...a) ?? null; }, async all() { return { results: db.prepare(sql).all(...a) }; }, async run() { return { meta: { changes: Number(db.prepare(sql).run(...a).changes) } }; } }; return s; };
  db.exec("INSERT INTO hermes_conv (id, title, created, updated) VALUES ('conversa1', 'x', 1, 1)");
  return { raw: db, prepare, async batch(l) { const o = []; for (const s of l) o.push(await s.run()); return o; } };
}
function cena({ ligada = true, pedido = MARCADO, fora = true } = {}) {
  const env = { DB: banco() }, runs = {}, saiu = [], avisos = [], largou = [], parou = []; let n = 2;
  if (fora) env.fora = { preparar: () => 'fora_abc12' + ++n, largar: id => largou.push(id), comecar: async (id, p) => { await new Promise(r => setTimeout(r, 30)); if (fora === 'falha') return false; saiu.push(p); return true; }, responder: c => parou.push(c) };
  const acoes = { estado: async r => runs[r] || { fim: false, status: 'running' }, continuar: async () => ({ abertas: [], run_id: null }), comecar: async t => 'run_' + t.conv_id, avisar: async t => { avisos.push([t.titulo, t.estado]); return 'run_n'; }, parar: async () => {}, reserva: async () => ligada };
  return { env, runs, saiu, avisos, largou, parou, tocar: () => tocarTrabalhos(env, acoes), novo: () => guardarTrabalho(env, 'trab_a', 'conversa1', { ...pedidoDoTrabalho({ titulo: 'Soma', objetivo: 'x', nivel: 'simples' }), pedido }, 1), t: async () => (await trabalhosDaConversa(env, 'conversa1'))[0], recados: () => env.DB.raw.prepare('SELECT * FROM hermes_recados').all() };
}

test('só cota do Claude conta como cota', () => {
  for (const s of [COTA, "You've hit your weekly limit", 'You have reached your usage limit', 'Session limit reached', 'Claude plan limit reached (resets 2026-12-30T18:31:00Z): a plan window']) assert.equal(ehCota(s), true, s);
  for (const s of ['', null, 'Connection error', 'overloaded', 'max_tokens limit', 'Codex: you have hit your usage limit', 'context limit exceeded', "API Error: Server is temporarily limiting requests (not your usage limit) · This request would exceed your account's rate limit."]) assert.equal(ehCota(s), false, String(s));
  assert.equal(quandoVolta(COTA), '15h45'); assert.equal(quandoVolta("You've hit your weekly limit · resets Jan 5, 12am (America/Sao_Paulo)"), '5/1, 0h'); assert.equal(quandoVolta('x · resets 12pm'), '12h'); assert.equal(quandoVolta('Claude plan limit reached (resets 2026-12-31T01:31:00Z): a plan window'), '30/12, 22h31');
  const as14 = Date.parse('2026-12-30T17:00:00Z'); assert.equal(marcaDaJanela(COTA, as14), '30/12, 15h45'); assert.equal(marcaDaJanela('resets 2026-12-30T18:45:00Z', as14), '30/12, 15h45'); assert.equal(marcaDaJanela(COTA, as14 + 3 * 3600e3), '31/12, 15h45'); assert.equal(marcaDaJanela('resets Jan 5, 3pm', as14), marcaDaJanela('resets Jan 5, 3pm', as14 + 864e5)); assert.equal(quandoVolta('sem hora'), '');
});

test('vai para fora só o pedido com as três linhas, e sem elas no texto', () => {
  assert.deepEqual(pedidoDeFora(MARCADO), { projeto: '/tmp/projeto', teste: 'node --test a.mjs', texto: 'Conserte a soma em a.mjs e escreva o teste.' });
  for (const tira of ['Reserva: gpt\n', 'Projeto: /tmp/projeto\n', 'Teste: node --test a.mjs\n']) assert.equal(pedidoDeFora(MARCADO.replace(tira, '')), null, tira);
  assert.equal(pedidoDeFora(MARCADO.replace('/tmp/projeto', '/tmp/../home')), null); assert.equal(pedidoDeFora(MARCADO.replace('Teste: node --test a.mjs', 'Teste:')), null, 'Teste vazio não pega a linha de baixo'); assert.equal(pedidoDeFora(MARCADO.replace('Teste: node --test a.mjs', 'Teste:      ') + '\nTeste: cubra a lista vazia'), null);
  assert.equal(pedidoDeFora(MARCADO + '\nAbra src/casa.mjs e corrija.\nTeste: cubra a lista vazia').texto, 'Conserte a soma em a.mjs e escreva o teste.\nAbra src/casa.mjs e corrija.\nTeste: cubra a lista vazia'); assert.equal(pedidoDeFora('Reserva: claude\nProjeto: /a/b\nTeste: node x\nConserte a soma toda.'), null);
});

test('ligada e marcado: o agente segue no GPT, o aviso aparece uma vez, e o fim volta para a conversa', async () => {
  const c = cena(); await c.novo(); await c.tocar(); c.runs['run_trab_a'] = { fim: true, status: 'failed', erro: COTA };
  await Promise.all([c.tocar(), c.tocar(), c.tocar()]); await c.tocar(); // três telas ao mesmo tempo: um GPT só
  assert.equal(c.largou.length, 2);
  assert.equal(c.saiu.length, 1); assert.equal((await c.t()).estado, 'rodando'); assert.equal((await c.t()).run_id, 'fora_abc123');
  assert.equal(c.recados().length, 1); assert.match(c.recados()[0].texto, /cota do Claude acabou.*15h45.*continua no GPT/); assert.deepEqual(c.avisos, []);
  c.runs.fora_abc123 = { fim: true, status: 'completed', saida: 'Feito pelo GPT' }; await c.tocar();
  assert.deepEqual([(await c.t()).estado, (await c.t()).resultado], ['pronto', 'Feito pelo GPT']);
});

test('desligada, não marcado, sem programa ou erro comum: nada sai, e o agente diz por que parou', async () => {
  for (const [o, erro, diz] of [[{ ligada: false }, COTA, /cota do Claude acabou/], [{ pedido: 'Conserte a soma em a.mjs.' }, COTA, /não foi marcado/], [{ fora: false }, COTA, /tentei passá-lo ao GPT e não consegui/], [{}, 'Connection error', /Connection error/]]) {
    const c = cena(o); await c.novo(); await c.tocar(); c.runs['run_trab_a'] = { fim: true, status: 'failed', erro }; await c.tocar();
    assert.equal(c.saiu.length, 0); assert.equal((await c.t()).estado, 'falhou'); assert.match((await c.t()).resultado, diz); assert.equal(c.recados().length, 0);
  }
});

test('parado enquanto o GPT começava: o GPT para e ninguém avisa que ele continua', async () => {
  const c = cena(); await c.novo(); await c.tocar(); c.runs['run_trab_a'] = { fim: true, status: 'failed', erro: COTA };
  const v = c.tocar(); await new Promise(r => setTimeout(r, 10)); c.env.DB.raw.exec("UPDATE hermes_trabalhos SET estado = 'parado'"); await v;
  assert.deepEqual(c.parou, ['/v1/runs/fora_abc123/stop']); assert.equal(c.recados().length, 0); assert.equal((await c.t()).estado, 'parado');
});

test('o programa de verdade vira execução: anda, termina, falha com o motivo e para a pedido', async t => {
  const d = mkdtempSync(join(tmpdir(), 'fora-')), prog = join(d, 'pedir'), env = { HERMES_KEY: 'k', HERMES_URL: 'http://127.0.0.1:1' }; t.after(() => rmSync(d, { recursive: true, force: true }));
  const pede = s => { writeFileSync(prog, '#!/bin/bash\n' + s); chmodSync(prog, 0o755); }, espera = async (id, st) => { for (let i = 0; i < 100; i++) { const j = await (await hfetch(env, '/v1/runs/' + id)).json(); if (j.status === st) return j; await new Promise(r => setTimeout(r, 30)); } assert.fail('não chegou a ' + st); };
  assert.equal((await hfetch(env, '/v1/runs/fora_zzzzzz')).status, 404); ligarFora(env, { pasta: join(d, 'p'), programa: join(d, 'nao-existe') }); assert.equal(env.fora, undefined);
  pede('sleep .3; echo "$@"; cat "${@: -1}"'); ligarFora(env, { pasta: join(d, 'p'), programa: prog, unidade: false }); const p = { projeto: '/tmp/x', teste: 'node --test a', texto: 'Conserte a soma' };
  const comeca = async (e = env) => { const id = e.fora.preparar(p); assert.equal(await e.fora.comecar(id, p), true); return id; };
  let id = await comeca(); await espera(id, 'running'); let j = await espera(id, 'completed'); assert.match(j.output, /GPT[\s\S]*Falta o Claude ler o diff inteiro[\s\S]*codigo --com gpt --projeto \/tmp\/x --teste node --test a[\s\S]*Conserte a soma/);
  pede('echo barrado; exit 2'); j = await espera(await comeca(), 'failed'); assert.match(j.error, /trava de dados pessoais/);
  pede('exec sleep 60'); id = await comeca(); await espera(id, 'running'); await hfetch(env, `/v1/runs/${id}/stop`, { method: 'POST' }); await espera(id, 'cancelled'); id = env.fora.preparar(p); await hfetch(env, `/v1/runs/${id}/stop`, { method: 'POST' }); await env.fora.comecar(id, p); await espera(id, 'cancelled'); // parado antes de nascer
  // o servidor reiniciou: outro processo lê o mesmo estado, e o trabalho continua valendo
  pede('sleep .4; echo pronto'); id = await comeca(); const outro = { ...env, fora: undefined }; ligarFora(outro, { pasta: join(d, 'p'), programa: prog, unidade: false }); assert.equal((await outro.fora.responder('/v1/runs/' + id).json()).status, 'running'); await espera(id, 'completed');
  assert.equal((await env.fora.responder('/v1/runs/' + id + '/steer')).status, 409);
});

for (const ligada of [false, true]) test(`conversa com a Rami, reserva ${ligada ? 'ligada: o app pergunta uma vez' : 'desligada (de fábrica): o app só avisa, sem falar em GPT'}; nunca troca`, async () => {
  const env = { DB: banco(), RAMI_UNA: '1', HERMES_KEY: 'k', HERMES_URL: 'http://hermes.teste' }, velho = globalThis.fetch;
  env.DB.raw.exec("INSERT INTO hermes_runs (run_id, conv_id, created, texto, status) VALUES ('run_11', 'conversa1', " + (Date.now() - 1) + ", '" + MARCA_APP + " notícia', 'running'), ('run_1', 'conversa1', " + Date.now() + ", 'oi', 'running'), ('run_12', 'conversa1', " + Date.now() + ", 'oi?', 'running')"); const pedidos = [];
  if (ligada) await guardarKv(env, 'controle_app', { 'app.reserva': 'gpt' });
  globalThis.fetch = async (u, o) => { pedidos.push([o?.method || 'GET', String(u)]); return Response.json(String(u).includes('/v1/runs/run_1') ? { status: 'failed', error: COTA, usage: {} } : {}); };
  try {
    await execucoesAbertas(env, 'conversa1'); await execucoesAbertas(env, 'conversa1'); await tocarFila(env);
    const r = env.DB.raw.prepare('SELECT * FROM hermes_recados').all(); assert.equal(r.length, 1); assert.equal(/GPT/.test(r[0].texto), ligada); assert.match(r[0].texto, ligada ? /Não troco sozinha\. Quer continuar esta conversa no GPT\?/ : /acabou e eu parei\. Ela volta: 15h45\. Me chame/); assert.match(r[0].id, /^cota:conversa1:.* 15h45$/); assert.equal(r[0].conv_id, 'conversa1');
    assert.equal(pedidos.some(p => p[0] === 'POST' && /\/v1\/runs$/.test(p[1])), false, 'nenhuma execução nova');
  } finally { globalThis.fetch = velho; }
});
