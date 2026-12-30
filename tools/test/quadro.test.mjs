// O Quadro: ideias guardadas, ordem da fila, a espera que dá tempo de desfazer, o que sai do quadro e o robô de cada um. Servidor de verdade, Hermes de mentira.
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { tocarFila } from '../../src/hermes.js';
import { cena } from './controle-cena.mjs';

async function quadro(t, vagas = 6) {
  const c = await cena(t); await c.por('app.max_agentes', vagas); const conv = await c.conversa();
  const api = async (m, p, b) => { const r = await c.api(m, '/hermes' + p, b); return { s: r.status, ...r.j }; };
  const q = {
    c, conv, api, linha: id => c.db.prepare('SELECT * FROM hermes_trabalhos WHERE conv_id = ?').get(id), anda: () => tocarFila(c.env),
    ler: () => api('GET', '/agentes'), ideia: (id, texto, mais = {}) => api('POST', '/ideias', { id, texto, ...mais }),
    criar: async (titulo, peso) => (await c.agente('POST', '/trabalhos', { conversa: conv, titulo, objetivo: 'faça ' + titulo, ...(peso ? { peso } : {}) })).j.trabalho,
    solta: id => c.db.prepare('UPDATE hermes_trabalhos SET espera_ate = 1 WHERE conv_id = ?').run(id), // a espera de desfazer acabou
    acaba: async (id, como = { status: 'completed', output: 'feito' }) => { Object.assign(c.h.runs.get(q.linha(id).run_id), como); await q.anda(); },
    execucoes: id => [...c.h.runs.values()].filter(r => r.session_id === id).length,
    fila: async () => (await q.ler()).agentes.filter(a => a.estado === 'fila').map(a => a.titulo),
    depois: (titulo, n) => c.db.prepare('UPDATE hermes_trabalhos SET criado = criado + ? WHERE titulo = ?').run(n, titulo), // chega n ms depois dos outros
  };
  return q;
}

test('ideia guardada: a mesma mandada duas vezes entra uma, nada começa, e o título longo é cortado sem perder o texto', async t => {
  const q = await quadro(t), longo = 'comparar o seguro do carro em cinco seguradoras diferentes antes de março, com franquia';
  assert.equal((await q.ideia('i_a', longo)).s, 201); assert.equal((await q.ideia('i_a', longo)).s, 201);
  const { ideias, agentes } = await q.ler();
  assert.equal(ideias.length, 1); assert.equal(agentes.length, 0); assert.equal(q.c.h.runs.size, 0);
  assert.deepEqual([ideias[0].titulo, ideias[0].texto, ideias[0].de, ideias[0].oficio], ['Comparar o seguro do carro em cinco seguradoras di…', longo, 'dono', 'luneta']);
  assert.equal((await q.ideia('i_b', '   ')).s, 400); assert.equal((await q.ideia('../x', 'oi')).s, 400);
});

test('começar uma ideia: vai para a fila segura, nada roda antes da espera, e depois trabalha uma vez só', async t => {
  const q = await quadro(t); await q.ideia('i_a', 'Comparar seguros');
  const a = (await q.api('POST', '/ideias/i_a/comecar')).agente;
  assert.equal(a.estado, 'fila'); assert.equal(a.segura, true); assert.equal(a.motivo, 'Começa em instantes');
  await q.anda(); await q.anda(); assert.equal(q.execucoes(a.id), 0, 'na espera ninguém começa');
  const outra = (await q.api('POST', '/ideias/i_a/comecar')).agente; assert.equal(outra.id, a.id, 'toque duplo não cria outro');
  const x = await q.ler(); assert.equal(x.ideias.length, 0, 'saiu das Ideias'); assert.equal(x.agentes.length, 1);
  q.solta(a.id); await q.anda(); await q.anda();
  assert.equal(q.linha(a.id).estado, 'rodando'); assert.equal(q.execucoes(a.id), 1);
  assert.match(q.c.h.runs.get(q.linha(a.id).run_id).corpo.input, /Comparar seguros/);
});

test('desfazer o começo: nada rodou, a ideia volta igual, e a conversa de origem nem chegou a nascer', async t => {
  const q = await quadro(t); await q.ideia('i_a', 'Comparar seguros', { porque: 'Vence em março.' });
  const antes = (await q.ler()).ideias[0], convs = q.c.db.prepare("SELECT COUNT(*) n FROM hermes_conv WHERE title = 'Comparar seguros' AND id NOT IN (SELECT conv_id FROM hermes_trabalhos)");
  const a = (await q.api('POST', '/ideias/i_a/comecar')).agente;
  assert.equal((await q.api('POST', `/agentes/${a.id}/voltar`)).s, 200); q.solta(a.id); await q.anda();
  const x = await q.ler(); assert.deepEqual(x.ideias, [antes]); assert.equal(x.agentes.filter(y => !y.fora).length, 0); assert.equal(q.execucoes(a.id), 0); assert.equal(convs.get().n, 0);
  // começa de novo: é o mesmo agente, com o mesmo robô
  const b = (await q.api('POST', '/ideias/i_a/comecar')).agente; assert.deepEqual([b.id, b.cor, b.oficio], [a.id, a.cor, a.oficio]);
  q.solta(b.id); await q.anda(); assert.equal(q.linha(b.id).estado, 'rodando');
  assert.equal(convs.get().n, 1, 'começou de verdade: agora existe a conversa em que a notícia vai chegar');
});

test('o desfazer que chega tarde para o agente e devolve a ideia', async t => {
  const q = await quadro(t); await q.ideia('i_a', 'Comparar seguros'); const a = (await q.api('POST', '/ideias/i_a/comecar')).agente;
  q.solta(a.id); await q.anda(); const run = q.linha(a.id).run_id;
  assert.equal((await q.api('POST', `/agentes/${a.id}/voltar`)).s, 200);
  assert.equal(q.c.h.runs.get(run).status, 'cancelled'); assert.equal((await q.ler()).ideias.length, 1); assert.equal(q.linha(a.id).aviso, null, 'desfazer não vira notícia');
});

test('pedir algo novo pelo quadro: a conversa nasce com o agente, diz de onde ele veio e não notifica', async t => {
  const q = await quadro(t); const a = (await q.ideia('i_n', 'achar internet mais barata', { comecar: true })).agente;
  assert.equal(a.titulo, 'Achar internet mais barata'); assert.equal(a.conversa.id, ''); q.solta(a.id); await q.anda();
  const pai = q.linha(a.id).pai, conv = q.c.db.prepare('SELECT * FROM hermes_conv WHERE id = ?').get(pai), rec = q.c.db.prepare('SELECT * FROM hermes_recados WHERE conv_id = ?').all(pai);
  assert.equal(conv.title, 'Achar internet mais barata'); assert.equal(rec.length, 1); assert.match(rec[0].texto, /Quadro/); assert.equal(rec[0].tipo, 'quadro');
  await q.acaba(a.id); assert.ok([...q.c.h.runs.values()].some(r => r.session_id === pai), 'a notícia do fim sai nessa conversa');
});

test('ideia de uma conversa: o agente nasce ligado a ela, com a permissão dela', async t => {
  const q = await quadro(t); assert.equal((await q.api('PUT', `/conversas/${q.conv}/modo`, { modo: 'yolo', confirmarYolo: true })).s, 200);
  const r = await q.c.agente('POST', '/ideias', { conversa: q.conv, titulo: 'Juntar as notas repetidas', objetivo: 'Comparar as notas e propor.', porque: 'Achei três pares.' }); assert.equal(r.status, 201);
  const i = (await q.ler()).ideias[0]; assert.deepEqual([i.titulo, i.de, i.porque], ['Juntar as notas repetidas', 'rami', 'Achei três pares.']);
  const a = (await q.api('POST', `/ideias/${i.id}/comecar`)).agente; q.solta(a.id); await q.anda();
  assert.equal(q.linha(a.id).pai, q.conv); assert.equal((await q.ler()).agentes[0].modo, 'yolo');
  assert.equal((await q.c.agente('GET', '/ideias')).j.ideias.length, 0);
});

test('descartar uma ideia e desfazer', async t => {
  const q = await quadro(t); await q.ideia('i_a', 'Uma'); q.c.db.exec('UPDATE quadro_ideias SET criada = criada - 5'); await q.ideia('i_b', 'Outra');
  await q.api('POST', '/ideias/i_a/descartar'); assert.deepEqual((await q.ler()).ideias.map(i => i.id), ['i_b']);
  await q.api('POST', '/ideias/i_a/descartar', { volta: true }); assert.deepEqual((await q.ler()).ideias.map(i => i.id), ['i_b', 'i_a'], 'a mais nova em cima');
  assert.equal((await q.api('POST', '/ideias/nada/comecar')).s, 404);
});

test('a ordem da fila é a prioridade: quem ele pôs na frente começa primeiro, e quem chega depois entra atrás', async t => {
  const q = await quadro(t, 1), ids = {}; let n = 0;
  for (const x of ['A', 'B', 'C', 'D']) { ids[x] = await q.criar(x); q.depois(x, ++n); }
  assert.deepEqual(await q.fila(), ['B', 'C', 'D']);
  assert.equal((await q.api('PUT', '/agentes/ordem', { ids: [ids.D, ids.B, ids.C] })).s, 200); assert.deepEqual(await q.fila(), ['D', 'B', 'C']);
  await new Promise(r => setTimeout(r, 20)); ids.E = await q.criar('E'); assert.deepEqual(await q.fila(), ['D', 'B', 'C', 'E']);
  await q.acaba(ids.A); assert.equal(q.linha(ids.D).estado, 'rodando'); assert.deepEqual(await q.fila(), ['B', 'C', 'E']);
  // lista velha, com quem já saiu da fila e sem quem chegou: não estraga nada
  await q.api('PUT', '/agentes/ordem', { ids: [ids.C, ids.D, ids.B, 'inventado'] }); assert.deepEqual(await q.fila(), ['C', 'B', 'E']); assert.equal(q.linha(ids.D).estado, 'rodando');
});

test('por que ainda não começou, em poucas palavras', async t => {
  const q = await quadro(t, 6), p1 = await q.criar('Emulador', 'pesado'); await q.criar('Vídeo', 'pesado'); q.depois('Vídeo', 1); await q.criar('Fotos', 'pesado'); q.depois('Fotos', 2);
  const m = async () => Object.fromEntries((await q.ler()).agentes.filter(a => a.estado === 'fila').map(a => [a.titulo, a.motivo]));
  assert.deepEqual(await m(), { Vídeo: 'Espera “Emulador”', Fotos: 'Depois de “Vídeo”' }); assert.equal((await q.ler()).limite, 6);
  q.c.h.memoria = 1000; await q.criar('Leve'); assert.equal((await m()).Leve, 'Espera memória livre no notebook');
  q.c.h.memoria = 9000; await q.c.por('app.max_agentes', 1); assert.equal((await m()).Leve, 'Já há 1 trabalhando'); assert.equal(q.linha(p1).estado, 'rodando');
});

test('voltar da fila para as Ideias guarda o pedido inteiro, e guardado não começa sozinho', async t => {
  const q = await quadro(t, 1), a = await q.criar('Primeiro'), b = await q.criar('Segundo');
  assert.equal((await q.api('POST', `/agentes/${b}/guardar`)).s, 200); const x = await q.ler();
  assert.deepEqual([x.ideias.length, x.ideias[0].titulo, x.ideias[0].texto], [1, 'Segundo', 'faça Segundo']); assert.ok(x.agentes.find(y => y.id === b).fora > 0);
  await q.acaba(a); assert.equal(q.linha(b).estado, 'parado');
  assert.equal((await q.api('POST', `/agentes/${a}/guardar`)).s, 409, 'quem não está na fila não vira ideia');
});

test('guardar quem já tinha trabalhado: recomeça a mesma conversa, com o que faltava dizer', async t => {
  const q = await quadro(t, 1), a = await q.criar('Primeiro'); await q.acaba(a); const tapa = await q.criar('Tapa');
  await q.api('POST', `/agentes/${a}/corrigir`, { texto: 'Faça de novo.' }); assert.equal(q.linha(a).estado, 'fila'); await q.api('POST', `/agentes/${a}/guardar`);
  const i = (await q.ler()).ideias[0], c = (await q.api('POST', `/ideias/${i.id}/comecar`)).agente; assert.equal(c.id, a);
  q.solta(a); await q.acaba(tapa); assert.equal(q.linha(a).estado, 'rodando'); assert.equal(q.c.h.runs.get(q.linha(a).run_id).corpo.input, 'Faça de novo.');
});

test('retomar pelo quadro também espera, e desfazer devolve o terminado com o resultado e a hora de antes', async t => {
  const q = await quadro(t), a = await q.criar('Planilha'); await q.acaba(a); const era = q.linha(a), de = { texto: 'Faça de novo.', segura: true };
  assert.equal((await q.api('POST', `/agentes/${a}/corrigir`, de)).s, 200); await q.anda(); assert.equal(q.linha(a).estado, 'fila'); assert.equal(q.execucoes(a), 1);
  assert.equal((await q.api('POST', `/agentes/${a}/voltar`)).s, 200); const e = q.linha(a);
  for (const k of ['estado', 'fim', 'inicio', 'resultado', 'run_id', 'retomar', 'pedido', 'aviso', 'aviso_run']) assert.equal(e[k], era[k], k);
  await q.anda(); assert.equal(q.linha(a).estado, 'pronto'); assert.equal((await q.api('POST', `/agentes/${a}/voltar`)).s, 409, 'não há o que desfazer');
  await q.api('POST', `/agentes/${a}/corrigir`, de); q.solta(a); await q.anda(); assert.equal(q.execucoes(a), 2); assert.equal(q.linha(a).antes, null);
});

test('tirar do quadro só marca: volta, e quem trabalha não sai', async t => {
  const q = await quadro(t), a = await q.criar('Planilha'), fora = async () => (await q.ler()).agentes[0].fora;
  assert.equal((await q.api('POST', `/agentes/${a}/tirar`)).s, 409); await q.acaba(a);
  await q.api('POST', `/agentes/${a}/tirar`); assert.ok(await fora() > 0); await q.api('POST', `/agentes/${a}/tirar`, { volta: true }); assert.equal(await fora(), 0);
  await q.api('POST', `/agentes/${a}/tirar`); await q.api('POST', `/agentes/${a}/corrigir`, { texto: 'mais uma coisa' }); assert.equal(await fora(), 0, 'voltou a trabalhar: volta ao quadro');
});

test('o robô nasce com o agente e não muda: cabeça pelo pedido, cor que nenhum vivo está usando', async t => {
  const q = await quadro(t, 6), l = [];
  for (const n of ['Consertar o lembrete', 'Pesquisar hotel', 'Planilha de gastos', 'Escrever o texto', 'Testar o app', 'Capa do álbum', 'Mandar e-mail', 'Oi']) l.push(await q.criar(n));
  const de = async id => (await q.ler()).agentes.find(a => a.id === id), todos = await Promise.all(l.map(de));
  assert.deepEqual(todos.map(a => a.oficio), ['chave', 'luneta', 'barras', 'datilo', 'ponteiro', 'lapis', 'carteiro', 'chaleira']); assert.equal(new Set(todos.map(a => a.cor)).size, 8, 'oito vivos, oito cores');
  await q.acaba(l[0]); await q.criar('Mais um'); assert.equal((await de(l[0])).cor, todos[0].cor);
  // agente de antes desta versão: sem robô gravado, sai sempre o mesmo
  q.c.db.prepare('UPDATE hermes_trabalhos SET cor = NULL, oficio = NULL WHERE conv_id = ?').run(l[1]); const x = await de(l[1]), y = await de(l[1]); assert.ok(x.cor); assert.deepEqual([x.cor, x.oficio], [y.cor, 'luneta']);
});

test('ajudantes: aparecem com a tarefa de cada um, terminam juntos e ficam guardados quando o histórico anda', async t => {
  const q = await quadro(t), a = await q.criar('Vagas'), goals = ['Ler as vagas da frente A. Depois, resuma.', 'Conferir as repetidas'], h = q.c.h.linhas ??= {}, aj = async () => (await q.ler()).agentes[0].ajudantes;
  const pediu = { id: 1, role: 'assistant', timestamp: 1, content: '', tool_calls: [{ id: 'c1', function: { name: 'delegate_task', arguments: JSON.stringify({ tasks: goals.map(goal => ({ goal })) }) } }] };
  h[a] = [pediu, { id: 2, role: 'tool', tool_call_id: 'c1', timestamp: 2, content: JSON.stringify({ status: 'dispatched', mode: 'background', delegation_id: 'deleg_1', goals }) }];
  assert.deepEqual(await aj(), [{ id: '1', meta: 'Ler as vagas da frente A', estado: 'trabalhando' }, { id: '2', meta: 'Conferir as repetidas', estado: 'trabalhando' }]);
  const volta = `[ASYNC DELEGATION BATCH COMPLETE — deleg_1]\nx\n--- ✓ TASK 1/2: ${goals[0]} (status=completed, 5.2s) ---\nLi 12.\n--- ✗ TASK 2/2: ${goals[1]} (status=error, 6.1s) ---\nA página não abriu.`;
  h[a] = [{ id: 3, role: 'user', timestamp: 3, display_kind: 'async_delegation_complete', content: volta }];
  assert.deepEqual((await aj()).map(x => [x.estado, x.fala]), [['pronto', 'Li 12.'], ['falhou', 'A página não abriu.']]);
  h[a] = []; assert.equal((await aj()).length, 2, 'saiu da janela lida, mas está no registro dele'); await q.acaba(a); assert.equal((await aj()).length, 2);
});

test('a que parou há pouco não some atrás de quarenta terminadas', async t => {
  const q = await quadro(t), a = await q.criar('Quebrou'); await q.acaba(a, { status: 'failed', error: 'login' });
  const p = q.c.db.prepare("INSERT INTO hermes_trabalhos (conv_id, pai, titulo, pedido, estado, criado, inicio, fim) VALUES (?, ?, ?, 'x', 'pronto', ?, ?, ?)"), d = Date.now() + 1000;
  for (let i = 0; i < 60; i++) p.run('api_v' + i, q.conv, 'V' + i, d + i, d + i, d + i);
  const l = (await q.ler()).agentes; assert.equal(l.length, 40); assert.ok(l.some(x => x.id === a));
});

test('ideia de um agente cuja conversa já foi limpa: nasce outro, com o pedido inteiro, e o velho fica como estava', async t => {
  const q = await quadro(t, 1), a = await q.criar('Primeiro'); await q.acaba(a); const tapa = await q.criar('Tapa');
  await q.api('POST', `/agentes/${a}/corrigir`, { texto: 'Faça de novo.' }); await q.api('POST', `/agentes/${a}/guardar`);
  q.c.db.prepare('UPDATE hermes_trabalhos SET limpo = 5 WHERE conv_id = ?').run(a); const i = (await q.ler()).ideias[0], b = (await q.api('POST', `/ideias/${i.id}/comecar`)).agente;
  assert.notEqual(b.id, a); assert.equal(q.linha(a).estado, 'parado'); q.solta(b.id); await q.acaba(tapa);
  assert.match(q.c.h.runs.get(q.linha(b.id).run_id).corpo.input, /faça Primeiro[^]*Faça de novo\./);
});

test('quem espera o OK do Muito alto diz isso na fila, não passa na frente dele, e segue esperando depois de reordenar', async t => {
  const q = await quadro(t), a = (await q.c.agente('POST', '/trabalhos', { conversa: q.conv, titulo: 'Conta', objetivo: 'faça a conta', raciocinio: 'muito-alto', porque: 'conta difícil' })).j.trabalho;
  const eu = (await q.ler()).agentes.find(x => x.id === a); assert.equal(eu.estado, 'fila'); assert.equal(eu.motivo, 'Espera seu OK em Controle');
  assert.equal((await q.api('PUT', '/agentes/ordem', { ids: [a] })).s, 200); await q.anda(); assert.equal(q.linha(a).estado, 'fila'); assert.equal(q.execucoes(a), 0);
});

test('agente da oficina noturna não vira ideia: a oficina acompanha o preparo dele', async t => {
  const q = await quadro(t, 1); await q.criar('Tapa'); const a = await q.criar('Preparo'); assert.equal(q.linha(a).estado, 'fila');
  q.c.db.exec('PRAGMA foreign_keys = OFF; DROP TRIGGER oficina_preparo_com_crivo; DROP TRIGGER oficina_preparo_com_ok'); q.c.db.prepare("INSERT INTO oficina_preparos (crivo, proposta, agente, aberto, desde) VALUES ('c', 'p', ?, 1, 1)").run(a);
  assert.equal((await q.api('POST', `/agentes/${a}/guardar`)).s, 409); assert.equal(q.linha(a).estado, 'fila');
});
