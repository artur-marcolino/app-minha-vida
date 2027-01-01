// Rascunho da conversa por voz: a fala vai antes de o fim estar confirmado, e nada dela tem efeito nem aparece até a confirmação. Servidor de verdade, Hermes de mentira.
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { cena } from './controle-cena.mjs';
import * as rascunho from '../../src/rascunho.js';

const dorme = ms => new Promise(r => setTimeout(r, ms));
let casas = 0;
async function casa(t) {
  const c = await cena(t, {}, { desde: ++casas * 100 }), conv = await c.conversa('Voz'), api = async (m, p, b) => { const r = await c.api(m, '/hermes' + p, b); return { s: r.status, ...r.j }; };
  return { c, conv, api, fala: (texto, mais) => api('POST', `/conversas/${conv}/${mais ? 'enviar' : 'rascunho'}`, { texto, voz: true, modoDaConversa: true, ...mais }),
    modo: async () => { const r = await c.agente('GET', `/permissao?sessao=${conv}`); return r.j.modo; }, tela: async () => (await api('GET', `/conversas/${conv}/mensagens`)).mensagens.map(m => m.texto).filter(Boolean),
    abertas: async () => (await api('GET', `/conversas/${conv}/execucoes`)).execucoes.map(e => e.run_id),
    grava(run, resposta) { const r = c.h.runs.get(run), l = ((c.h.linhas ??= {})[conv] ??= []), n = l.length, tt = Date.now() / 1000; l.push({ id: n + 1, role: 'user', content: r.corpo.input, timestamp: tt }); if (resposta) l.push({ id: n + 2, role: 'assistant', content: resposta, timestamp: tt }); } };
}

test('confirmado: vira uma pergunta comum, e só então aparece como resposta em andamento', async t => {
  const q = await casa(t), r = await q.fala('Que horas são?'); assert.equal(r.s, 202); assert.deepEqual(await q.abertas(), [], 'sem confirmação, nenhuma tela mostra');
  assert.equal((await q.api('POST', `/execucoes/${r.run_id}/firmar`)).s, 200); assert.equal((await q.api('POST', `/execucoes/${r.run_id}/firmar`)).s, 200, 'duas vezes dá no mesmo'); assert.deepEqual(await q.abertas(), [r.run_id]);
  assert.equal(q.c.h.runs.get(r.run_id).status, 'running');
});
test('ele continuou: a resposta para, a troca some e a próxima fala conta à Rami que aquilo era o começo', async t => {
  const q = await casa(t), r = await q.fala('Me lembra de comprar café'); q.grava(r.run_id, 'Anotei.');
  assert.deepEqual(await q.api('POST', `/execucoes/${r.run_id}/largar`), { s: 200, largado: true }); assert.equal(q.c.h.runs.get(r.run_id).status, 'cancelled'); assert.deepEqual(await q.tela(), [], 'some do histórico');
  assert.equal((await q.api('POST', `/execucoes/${r.run_id}/firmar`)).s, 410);
  const x = await q.fala('Me lembra de comprar café e pão.'), e = q.c.h.runs.get(x.run_id).corpo.input; assert.equal(x.s, 202, 'a conversa ficou livre'); assert.match(e, /«Me lembra de comprar café»/); assert.match(e, /Ignore-a/);
  await q.api('POST', `/execucoes/${x.run_id}/firmar`); q.c.h.runs.get(x.run_id).status = 'completed'; await q.abertas(); q.grava(x.run_id, 'Certo.'); assert.deepEqual(await q.tela(), ['Me lembra de comprar café e pão.', 'Certo.']);
  const y = await q.fala('E leite.', {}); assert.doesNotMatch(q.c.h.runs.get(y.run_id).corpo.input, /Ignore-a/, 'dito uma vez');
});
test('começo de fala comprida que o Hermes não chegou a gravar: some só ele, e a fala inteira, que começa igual, fica na tela', async t => {
  const q = await casa(t), comeco = 'Eu testei o jogo do dragão ontem de noite e achei a primeira fase muito mais bonita do que a de antes, só que a segunda ainda está fácil';
  const a = await q.fala(comeco); await q.api('POST', `/execucoes/${a.run_id}/largar`); // cancelado antes de virar linha no histórico
  const b = await q.fala(comeco + ' demais, e o chefe cai rápido'), inteira = comeco + ' demais, e o chefe cai rápido'; await q.api('POST', `/execucoes/${b.run_id}/firmar`); q.grava(b.run_id, 'Entendi.'); q.c.h.runs.get(b.run_id).status = 'completed'; await q.abertas();
  assert.deepEqual(await q.tela(), [inteira, 'Entendi.']);
});
test('a resposta curta já estava inteira quando ele continuou: ainda se desfaz, se ela não usou nada', async t => {
  const q = await casa(t), a = await q.fala('Pensei numa coisa'); await q.api('POST', `/execucoes/${a.run_id}/firmar`); q.grava(a.run_id, 'Conta!'); q.c.h.runs.get(a.run_id).status = 'completed'; await q.abertas(); assert.deepEqual(await q.tela(), ['Pensei numa coisa', 'Conta!']);
  assert.deepEqual(await q.api('POST', `/execucoes/${a.run_id}/largar`), { s: 200, largado: true }); assert.deepEqual(await q.tela(), []); const b = await q.fala('Pensei numa coisa para a viagem'); assert.match(q.c.h.runs.get(b.run_id).corpo.input, /era o começo desta fala/);
  const d = await q.fala('Cria uma tarefa', {}); q.c.h.runs.get(d.run_id).eventos = [{ event: 'tool.started', tool: 'terminal' }]; q.c.h.runs.get(d.run_id).status = 'completed'; await q.abertas(); assert.equal((await q.api('POST', `/execucoes/${d.run_id}/largar`)).error.code, 'ja_agiu');
});
test('ação antes da confirmação espera por ela: solta quando ele terminou, e pede o OK se não terminou', async t => {
  const q = await casa(t); await q.api('PUT', `/conversas/${q.conv}/modo`, { modo: 'yolo', confirmarYolo: true }); assert.equal(await q.modo(), 'yolo');
  const r = await q.fala('Cria uma tarefa.'); let veio = null; const p = q.modo().then(m => { veio = m; }); await dorme(300); assert.equal(veio, null, 'a ação está segura');
  await q.api('POST', `/execucoes/${r.run_id}/firmar`); await p; assert.equal(veio, 'yolo');
  q.c.h.runs.get(r.run_id).status = 'completed'; await q.abertas();
  const x = await q.fala('Apaga a tarefa'); const m = q.modo(); await dorme(100); await q.api('POST', `/execucoes/${x.run_id}/largar`); assert.equal(await m, 'manual', 'largado no meio: nada com efeito sai sozinho'); assert.equal(await q.modo(), 'manual');
  const y = await q.fala('Apaga a tarefa de ontem.', {}); assert.equal(await q.modo(), 'yolo', 'o começo largado não segura a fala seguinte'); assert.ok(y.run_id);
});
test('ninguém confirmou nem largou (o celular sumiu): a ação não sai, e a fala é largada sozinha', async t => {
  rascunho.abrir.prazo = 2300; t.after(() => { rascunho.abrir.prazo = 6000; });
  const q = await casa(t), r = await q.fala('Cria uma tarefa.'), t0 = Date.now(); assert.equal(await q.modo(), 'manual'); assert.ok(Date.now() - t0 < 1950, 'responde antes de o plugin desistir (2 s)');
  await dorme(1000); assert.equal(q.c.h.runs.get(r.run_id).status, 'cancelled'); assert.equal((await q.api('POST', `/execucoes/${r.run_id}/firmar`)).s, 410, 'confirmar tarde diz que nada aconteceu, e o app manda de novo');
});
test('já confirmada, continuar a frase ainda desfaz, mas só enquanto ela não fez nada', async t => {
  const q = await casa(t), a = await q.fala('Que dia é'); await q.api('POST', `/execucoes/${a.run_id}/firmar`); assert.equal((await q.api('POST', `/execucoes/${a.run_id}/largar`)).largado, true);
  const b = await q.fala('Cria uma tarefa'); await q.api('POST', `/execucoes/${b.run_id}/firmar`); q.c.h.runs.get(b.run_id).eventos = [{ event: 'tool.started', tool: 'terminal' }];
  const r = await q.api('POST', `/execucoes/${b.run_id}/largar`); assert.equal(r.s, 409); assert.equal(r.error.code, 'ja_agiu'); assert.equal(q.c.h.runs.get(b.run_id).status, 'running', 'segue trabalhando'); assert.equal(q.c.db.prepare('SELECT COUNT(*) n FROM porta_levadas WHERE run_id = ?').get(b.run_id).n, 0);
});
test('ela agiu entre olhar e parar: a troca volta à tela e nada é pedido de novo', async t => {
  const q = await casa(t), b = await q.fala('Cria uma tarefa', {}); q.c.h.aoParar = r => { r.eventos = [{ event: 'tool.started', tool: 'terminal' }]; };
  assert.equal((await q.api('POST', `/execucoes/${b.run_id}/largar`)).error.code, 'ja_agiu'); assert.equal(q.c.db.prepare('SELECT COUNT(*) n FROM porta_levadas').get().n, 0);
});
test('com outra resposta no meio, sem voz ou com anexo, não há rascunho', async t => {
  const q = await casa(t), a = await q.fala('Pesquisa um voo.', {}); assert.equal(a.s, 202); assert.equal((await q.fala('E um hotel')).error.code, 'rascunho_nao_cabe'); assert.equal(q.c.h.runs.size, 1);
  q.c.h.runs.get(a.run_id).status = 'completed'; await q.abertas(); const s = await q.api('POST', `/conversas/${q.conv}/enviar`, { texto: 'por escrito', modoDaConversa: true, rascunho: true }); assert.deepEqual(await q.abertas(), [s.run_id], 'escrita é escrita');
});
test('a conversa que ganhou nome de um começo largado volta a esperar o nome', async t => {
  const q = await casa(t); q.c.db.prepare("UPDATE hermes_conv SET title = 'Nova conversa' WHERE id = ?").run(q.conv); const r = await q.fala('Eu queria'); await q.api('POST', `/execucoes/${r.run_id}/largar`);
  assert.equal(q.c.db.prepare('SELECT title FROM hermes_conv WHERE id = ?').get(q.conv).title, 'Nova conversa');
});
test('interrompida: a Rami sabe até onde foi ouvida, só naquela mensagem', async t => {
  const q = await casa(t), r = await q.fala('E amanhã?', { ouviu: 'Você tem três tarefas hoje. A mais' }); assert.match(q.c.h.runs.get(r.run_id).corpo.input, /só ouviu até «Você tem três tarefas hoje\. A mais»/);
  q.c.h.runs.get(r.run_id).status = 'completed'; await q.abertas(); const s = await q.fala('Certo.', {}); assert.doesNotMatch(q.c.h.runs.get(s.run_id).corpo.input, /só ouviu até/);
});
test('a confirmação leva o nome da mensagem: se a resposta dela se perde, repetir não faz a Rami responder duas vezes', async t => {
  const q = await casa(t), r = await q.fala('Que horas são?'), id = 'f_voz_0001'; assert.equal((await q.api('GET', '/envios/' + id)).estado, 'nao');
  assert.equal((await q.api('POST', `/execucoes/${r.run_id}/firmar`, { id })).s, 200); const v = await q.api('GET', '/envios/' + id); assert.deepEqual([v.estado, v.conversa, v.run_id], ['recebida', q.conv, r.run_id]);
  const n = q.c.h.runs.size; assert.equal((await q.api('POST', `/execucoes/${r.run_id}/firmar`, { id })).s, 200); const x = await q.fala('Que horas são?', { id }); assert.deepEqual([x.run_id, x.repetida], [r.run_id, true]); assert.equal(q.c.h.runs.size, n);
});
test('a confirmação não chegou: a mesma fala, mandada do jeito comum, tira o rascunho do caminho e vai uma vez só', async t => {
  const q = await casa(t), r = await q.fala('Que horas são?'), x = await q.fala('Que horas são?', { id: 'f_voz_0002' }); assert.equal(x.s, 202); assert.notEqual(x.run_id, r.run_id);
  assert.equal(q.c.h.runs.get(r.run_id).status, 'cancelled'); assert.deepEqual(await q.abertas(), [x.run_id]); const f = await q.api('POST', `/execucoes/${r.run_id}/firmar`, { id: 'f_voz_0003' }); assert.equal(f.s, 410); assert.equal((await q.api('GET', '/envios/f_voz_0003')).estado, 'nao', 'recusada: o nome continua livre');
});
test('a Mesa também só mostra a fala depois de confirmada', async t => {
  const q = await casa(t), r = await q.fala('Que horas são?'), mesa = async () => { const m = await q.api('GET', '/mesa?tela=pc'); assert.equal(m.s, 200, JSON.stringify(m)); return m.falas.map(f => f.run); };
  assert.deepEqual(await mesa(), []); await q.api('POST', `/execucoes/${r.run_id}/firmar`); assert.deepEqual(await mesa(), [r.run_id]);
});
test('as Mesas novas, do computador e do celular, também esperam a confirmação', async t => {
  const q = await casa(t), ver = async tela => { const m = await q.api('GET', `/mesa?tela=${tela}&v=2`); assert.equal(m.s, 200, JSON.stringify(m)); return m.falas.map(f => f.run); }; await ver('bancada');
  const r = await q.fala('Que horas são?'); for (const x of ['bancada', 'leitura']) assert.deepEqual(await ver(x), [], x);
  await q.api('POST', `/execucoes/${r.run_id}/firmar`); for (const x of ['bancada', 'leitura']) assert.deepEqual(await ver(x), [r.run_id], x);
});
test('o rascunho só existe no endereço dele: no /enviar, a fala é mensagem de verdade', async t => {
  const q = await casa(t), r = await q.fala('Que horas são?', { rascunho: true }); assert.equal(r.s, 202); assert.deepEqual(await q.abertas(), [r.run_id]);
});
