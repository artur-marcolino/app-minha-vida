// Uma mensagem que ele mandou não se perde nem vai duas vezes: o aparelho dá o nome (id), repete até ter resposta, e o servidor reconhece a repetida.
// Servidor de verdade; Hermes de mentira, com a mesma regra de chave repetida do de verdade.
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync, readdirSync } from 'node:fs';
import { DatabaseSync } from 'node:sqlite';
import { comEstado } from '../../src/historico.js';
import { cena } from './controle-cena.mjs';

let vez = 0;
const nome = () => 'e_teste' + String(++vez).padStart(4, '0');
async function casa(t) {
  const c = await cena(t), api = async (m, p, b) => { const r = await c.api(m, '/hermes' + p, b); return { s: r.status, ...r.j }; };
  const q = { c, api, conv: await c.conversa('Uma'), feitas: () => [...c.h.runs.values()].filter(r => !r.corpo.input.startsWith('[[app]]')),
    mandar: (conv, id, texto, mais = {}) => api('POST', `/conversas/${conv}/enviar`, { texto, id, modoDaConversa: true, ...mais }), ver: id => api('GET', '/envios/' + id),
    linha: (conv, x) => { const l = ((c.h.linhas ??= {})[conv] ??= []); l.push({ id: l.length + 1, timestamp: Date.now() / 1000, ...x }); } };
  return q;
}

test('a mesma mensagem duas vezes é uma execução só: em seguida, ao mesmo tempo e depois de respondida', async t => {
  const q = await casa(t), id = nome(), a = await q.mandar(q.conv, id, 'compra café'); assert.equal(a.s, 202);
  const b = await q.mandar(q.conv, id, 'compra café'); assert.deepEqual([b.s, b.run_id, b.repetida], [202, a.run_id, true]); assert.equal(a.repetida, undefined);
  const outra = nome(), l = await Promise.all([1, 2, 3, 4].map(() => q.mandar(q.conv, outra, 'e pão'))); assert.equal(new Set(l.map(x => x.run_id)).size, 1); assert.equal(q.feitas().length, 2);
  Object.assign(q.c.h.runs.get(a.run_id), { status: 'completed', output: 'Feito.' }); await q.api('GET', '/execucoes/' + a.run_id);
  const d = await q.mandar(q.conv, id, 'compra café'); assert.deepEqual([d.run_id, d.status, d.repetida], [a.run_id, 'completed', true]); assert.equal(q.feitas().length, 2);
});

test('o mesmo texto com outro nome é outra mensagem, e sem nome tudo segue como antes', async t => {
  const q = await casa(t); await q.mandar(q.conv, nome(), 'sim'); await q.mandar(q.conv, nome(), 'sim'); await q.mandar(q.conv, undefined, 'sim'); assert.equal((await q.mandar(q.conv, undefined, 'sim')).s, 202); assert.equal(q.feitas().length, 4);
  assert.equal((await q.mandar(q.conv, 'x', 'nome curto demais')).s, 400); assert.equal(q.feitas().length, 4);
});

test('o Hermes aceitou e o aceite se perdeu: repetir devolve a mesma, mesmo com o estado da conversa já diferente', async t => {
  const q = await casa(t), id = nome(); q.c.h.engolir = 1;
  const a = await q.mandar(q.conv, id, 'apaga os rascunhos'); assert.equal(a.s, 503); assert.equal(q.feitas().length, 1); assert.equal((await q.ver(id)).estado, 'indo', 'pode ter chegado: ninguém diz que não');
  await q.c.agente('POST', '/trabalhos', { conversa: q.conv, titulo: 'Agente novo', objetivo: 'x' }); // muda o que vai junto da mensagem
  const b = await q.mandar(q.conv, id, 'apaga os rascunhos'); assert.equal(b.s, 202); assert.equal(q.feitas().filter(r => /rascunhos/.test(r.corpo.input)).length, 1); assert.equal(q.c.db.prepare('SELECT COUNT(*) n FROM hermes_runs WHERE run_id = ?').get(b.run_id).n, 1);
  assert.deepEqual([(await q.ver(id)).estado, (await q.ver(id)).run_id], ['recebida', b.run_id]); assert.equal(q.c.db.prepare("SELECT COUNT(*) n FROM hermes_pedidos WHERE corpo <> ''").get().n, 0, 'o corpo guardado sai depois do aceite');
});

test('recusada antes de chegar ao Hermes: não chegou, e pode ir de novo', async t => {
  const q = await casa(t), id = nome(); assert.equal((await q.ver(id)).estado, 'nao'); assert.equal((await q.mandar(q.conv, id, '  ')).s, 400); assert.equal((await q.ver(id)).estado, 'nao');
  q.c.h.pausa = { em: 1, motivo: 'x' }; assert.ok((await q.mandar(q.conv, id, 'oi')).s >= 400); assert.equal((await q.ver(id)).estado, 'nao'); q.c.h.pausa = null;
  q.c.h.semRun = true; assert.equal((await q.mandar(q.conv, id, 'oi')).s, 502); assert.equal((await q.ver(id)).estado, 'nao', 'o Hermes disse que não'); q.c.h.semRun = false; assert.equal((await q.mandar(q.conv, id, 'oi')).s, 202); assert.equal(q.feitas().length, 1);
});

test('a conversa que nasce com a mensagem nasce uma vez só', async t => {
  const q = await casa(t), envio = nome(), n = () => q.c.db.prepare('SELECT COUNT(*) n FROM hermes_conv').get().n, antes = n();
  const l = await Promise.all([1, 2, 3].map(() => q.api('POST', '/conversas', { envio }))); assert.equal(new Set(l.map(x => x.id)).size, 1); assert.equal((await q.api('POST', '/conversas', { envio })).id, l[0].id); assert.equal(n(), antes + 1);
  const r = await q.mandar(l[0].id, envio, 'primeira'); assert.equal(r.s, 202); assert.deepEqual([(await q.ver(envio)).conversa, (await q.ver(envio)).run_id], [l[0].id, r.run_id]); assert.notEqual((await q.api('POST', '/conversas', {})).id, l[0].id);
});

test('orientação no meio da resposta: repetida não entra de novo, e a que ficou em dúvida espera', async t => {
  const q = await casa(t), r = await q.mandar(q.conv, nome(), 'longa'), run = q.c.h.runs.get(r.run_id), id = nome(), meio = (i, texto) => q.api('POST', `/execucoes/${r.run_id}/orientar`, { texto, id: i });
  assert.equal((await meio(id, 'em azul')).ok, true); assert.equal((await meio(id, 'em azul')).ok, true); assert.deepEqual(run.meio, ['em azul']);
  assert.deepEqual([(await q.mandar(q.conv, id, 'em azul')).repetida, q.feitas().length], [true, 1], 'por outro caminho também é a mesma');
  const d = nome(); q.c.h.engolir = 1; assert.equal((await meio(d, 'maior')).s, 503); const e = await meio(d, 'maior'); assert.deepEqual([e.s, e.error?.code], [409, 'incerta'], 'a resposta ainda anda: não dá para saber'); assert.equal((await q.mandar(q.conv, d, 'maior')).error?.code, 'incerta'); assert.deepEqual(run.meio, ['em azul', 'maior']);
  q.linha(q.conv, { role: 'user', display_kind: 'steer', content: '[OUT-OF-BAND USER MESSAGE]\nmaior\n[/OUT-OF-BAND USER MESSAGE]' }); assert.equal((await meio(d, 'maior')).ok, true); assert.equal(run.meio.length, 2);
  // a que nunca entrou vira mensagem comum quando a resposta acaba
  const f = nome(); q.c.h.engolir = 1; await meio(f, 'menor'); run.status = 'completed'; assert.equal((await meio(f, 'menor')).error?.code, 'nao_orientavel'); assert.equal((await q.mandar(q.conv, f, 'menor')).s, 202); assert.equal(q.feitas().length, 2);
});

test('Mandar já: sai da fila e entra na resposta num pedido só, e repetir não faz de novo', async t => {
  const q = await casa(t), a = await q.mandar(q.conv, nome(), 'longa'), b = await q.mandar(q.conv, nome(), 'no meio'), ra = q.c.h.runs.get(a.run_id), rb = q.c.h.runs.get(b.run_id); rb.status = 'queued';
  const ja = () => q.api('POST', `/execucoes/${b.run_id}/ja`, { para: a.run_id }); const x = await ja(); assert.deepEqual([x.s, x.como], [200, 'meio']); assert.deepEqual([ra.meio, rb.status], [['no meio'], 'cancelled']); assert.equal((await ja()).como, 'meio'); assert.equal(ra.meio.length, 1);
  const c = await q.mandar(q.conv, nome(), 'tarde'), rc = q.c.h.runs.get(c.run_id); rc.status = 'queued'; ra.status = 'completed';
  const y = await q.api('POST', `/execucoes/${c.run_id}/ja`, { para: a.run_id }); assert.equal(y.como, 'fila'); assert.equal(q.c.h.runs.get(y.run_id).corpo.input.startsWith('tarde'), true); const n = q.feitas().length; assert.equal((await q.api('POST', `/execucoes/${c.run_id}/ja`, { para: a.run_id })).run_id, y.run_id); assert.equal(q.feitas().length, n);
});

test('desistir: a que não chegou não entra mais, nem se o pedido atrasado aparecer; a que chegou diz que chegou', async t => {
  const q = await casa(t), id = nome(); assert.equal((await q.api('POST', `/envios/${id}/desistir`, {})).estado, 'desistiu'); const r = await q.mandar(q.conv, id, 'atrasada'); assert.deepEqual([r.s, r.error?.code], [409, 'desistiu']); assert.equal(q.feitas().length, 0);
  const b = nome(), m = await q.mandar(q.conv, b, 'chegou'), d = await q.api('POST', `/envios/${b}/desistir`, {}); assert.deepEqual([d.estado, d.conversa, d.run_id], ['recebida', q.conv, m.run_id]);
  const k = nome(); q.c.h.engolir = 1; await q.mandar(q.conv, k, 'em dúvida'); assert.equal((await q.api('POST', `/envios/${k}/desistir`, {})).estado, 'indo');
});

test('a caixa única e o envio direto reconhecem a mesma mensagem, e a caixa desligada ainda responde pela que já recebeu', async t => {
  const q = await casa(t), porta = b => q.api('POST', '/porta', b), id = nome(); q.c.env.CARTEIRO = async () => ({ texto: '#0 95 #0 1' }); q.c.env.portaLog = () => {};
  const f = await porta({ id, texto: 'do violão' }); assert.equal(f.estado, 'levada'); assert.equal((await q.ver(id)).estado, 'recebida'); const r = await q.mandar(q.conv, id, 'do violão'); assert.deepEqual([r.repetida, r.run_id, r.conversa], [true, f.run_id, f.conversa.id]); assert.equal(q.feitas().length, 1);
  await q.c.ctl('PUT', '/ajuste/app.porta', { valor: false }); assert.equal((await porta({ id, texto: 'do violão' })).run_id, f.run_id); assert.equal((await porta({ id: nome(), texto: 'outra' })).error.code, 'porta_desligada'); assert.equal(q.feitas().length, 1);
  await q.c.ctl('PUT', '/ajuste/app.porta', { valor: true }); const z = nome(); assert.equal((await q.api('POST', `/envios/${z}/desistir`, {})).estado, 'desistiu'); assert.equal((await porta({ id: z, texto: 'do violão, tirada' })).error?.code, 'desistiu', 'tirada não entra pela caixa única'); assert.equal(q.feitas().length, 1);
  q.c.h.engolir = 1; const k = nome(); assert.equal((await porta({ id: k, texto: 'da flauta' })).s, 503); await q.c.agente('POST', '/trabalhos', { conversa: q.c.db.prepare('SELECT conv FROM porta_falas WHERE id = ?').get(k).conv, titulo: 'Agente', objetivo: 'x' });
  assert.equal((await porta({ id: k, texto: 'da flauta' })).estado, 'levada', 'o aceite que se perdeu, pela caixa única'); assert.equal(q.feitas().filter(r => /flauta/.test(r.corpo.input)).length, 1);
});

test('mais velha que a memória do Hermes: antes de mandar de novo, procura no histórico', async t => {
  const q = await casa(t), velha = i => { q.c.db.prepare('UPDATE envios SET em = em - 90000000 WHERE id = ?').run(i); q.c.db.prepare('UPDATE hermes_pedidos SET em = em - 90000000').run(); q.c.h.chaves.clear(); };
  const a = nome(); q.c.h.engolir = 1; await q.mandar(q.conv, a, 'liga para o banco'); q.linha(q.conv, { role: 'user', content: comEstado('liga para o banco', 'x') }); velha(a);
  const r = await q.mandar(q.conv, a, 'liga para o banco'); assert.deepEqual([r.s, r.repetida], [202, true]); assert.equal(q.feitas().length, 1);
  const b = nome(); q.c.h.engolir = 1; await q.mandar(q.conv, b, 'paga a luz'); velha(b); assert.equal((await q.mandar(q.conv, b, 'paga a luz')).s, 202); assert.equal(q.feitas().length, 3, 'não está no histórico: vai');
});

test('a 0040 só acrescenta, e a volta deixa o banco como era', () => {
  const pasta = new URL('../../migrations/', import.meta.url), db = new DatabaseSync(':memory:'), le = f => readFileSync(new URL(f, pasta), 'utf8'), foto = () => JSON.stringify(db.prepare('SELECT name, sql FROM sqlite_master ORDER BY name').all());
  db.exec('CREATE TABLE d1_migrations (id INTEGER PRIMARY KEY, name TEXT)'); for (const f of readdirSync(pasta).filter(f => f.endsWith('.sql') && f < '0040').sort()) db.exec(le(f));
  const antes = foto(); db.exec(le('0040_envios.sql')); assert.notEqual(foto(), antes); db.exec(le('volta/0040_envios.sql')); assert.equal(foto(), antes);
});
