// Controle, parte 4: a pausa que alcança as conversas do app, o limite de agentes, a permissão de nascença e o reinício em etapas.
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { cena } from './controle-cena.mjs';

const enviar = (c, conv, texto = 'oi') => c.api('POST', `/hermes/conversas/${conv}/enviar`, { texto, modoDaConversa: true });
const criar = (c, conv, titulo) => c.agente('POST', '/trabalhos', { conversa: conv, titulo, objetivo: 'faça ' + titulo });
const agentes = async c => Object.fromEntries((await c.agente('GET', '/trabalhos')).j.agentes.map(a => [a.titulo, a]));
const espera = n => new Promise(r => setTimeout(r, n));

test('pausado: mensagem nova não sai e volta com o motivo; soltou, sai', async t => {
  const c = await cena(t), conv = await c.conversa();
  assert.deepEqual((await c.ctl('POST', '/pausa', { ligar: true })).j.pausado, true);
  const r = await enviar(c, conv); assert.deepEqual([r.status, r.j.error.code], [409, 'pausado']); assert.match(r.j.error.message, /pausado/); assert.equal(c.h.runs.size, 0);
  assert.ok((await c.ctl('GET', '')).j.pausa.em); assert.equal((await c.ctl('POST', '/pausa', { ligar: true })).j.mudou, false);
  await c.ctl('POST', '/pausa', { ligar: false }); assert.equal((await enviar(c, conv)).status, 202);
  assert.deepEqual((await c.hist()).map(h => [h.nome, h.quem, h.tipo]), [['Pausa solta', 'dono', 'pausa'], ['Tudo pausado', 'dono', 'pausa']]);
  for (const b of [{}, { ligar: 'sim' }]) assert.equal((await c.ctl('POST', '/pausa', b)).status, 400);
});

test('pausado: agente novo espera na fila dizendo por quê; o que já trabalha termina e a notícia chega', async t => {
  const c = await cena(t), conv = await c.conversa(); await criar(c, conv, 'Velho'); await c.ctl('POST', '/pausa', { ligar: true });
  assert.match((await criar(c, conv, 'Novo')).j.estado, /tudo pausado/); const antes = c.h.runs.size;
  let a = await agentes(c); assert.deepEqual([a.Velho.estado, a.Novo.estado], ['rodando', 'fila']);
  Object.assign(c.h.runs.get(a.Velho.run), { status: 'completed', output: 'feito' }); a = await agentes(c);
  assert.deepEqual([a.Velho.estado, a.Novo.estado], ['pronto', 'fila']); assert.equal(c.h.runs.size, antes + 1, 'só a notícia do que terminou'); assert.equal([...c.h.runs.values()].at(-1).session_id, conv);
  await c.ctl('POST', '/pausa', { ligar: false }); a = await agentes(c); assert.equal(a.Novo.estado, 'rodando');
});

test('a pausa ligada no terminal vale igual, e aparece no histórico como de fora', async t => {
  const c = await cena(t, { HERMES_KEY: 'chave-do-hermes-de-teste' }), conv = await c.conversa(); c.h.pausa = { em: 1, motivo: 'pelo terminal' };
  assert.equal((await enviar(c, conv)).j.error.code, 'pausado');
  const { rondaControle } = await import('../../src/controle/nucleo.js'); await rondaControle(c.env, async () => null); await rondaControle(c.env, async () => null);
  assert.deepEqual((await c.hist()).map(h => [h.nome, h.quem]), [['Tudo pausado', 'fora']]);
  c.h.pausa = null; await rondaControle(c.env, async () => null); assert.equal((await c.hist())[0].nome, 'Pausa solta');
});

test('limite de agentes: aumentar puxa o próximo da fila, diminuir não corta ninguém', async t => {
  const c = await cena(t), conv = await c.conversa(); for (const n of ['A', 'B', 'C', 'D']) await criar(c, conv, n);
  const rodando = async () => Object.values(await agentes(c)).filter(a => a.estado === 'rodando').length;
  assert.equal(await rodando(), 3); await c.por('app.max_agentes', 4); assert.equal(await rodando(), 4); await c.por('app.max_agentes', 1); assert.equal(await rodando(), 4);
  assert.match((await criar(c, conv, 'E')).j.estado, /já há 1 agente trabalhando/); c.h.memoria = 1000; assert.match((await criar(c, conv, 'F')).j.estado, /pouca memória/);
});

test('conversa nova nasce com a permissão escolhida; as que já existem não mudam', async t => {
  const c = await cena(t), velha = await c.conversa(), modo = async id => c.db.prepare('SELECT modo FROM hermes_conv WHERE id = ?').get(id).modo;
  await c.por('conversa.modo', 'manual'); const nova = await c.conversa('Outra'); assert.deepEqual([await modo(velha), await modo(nova)], ['smart', 'manual']);
});

test('conta velha do Hermes não segura o reinício para sempre: depois de um minuto, quem diz se há trabalho é ele', async t => {
  const c = await cena(t), fase = async () => (await c.ctl('GET', '/reinicio')).j.reinicio, pedidos = () => c.h.pedidos.filter(p => p.rota === 'POST /reiniciar').length; c.h.saude.active_agents = 1;
  assert.equal((await c.ctl('POST', '/reinicio', { quando: 'livre' })).j.reinicio.fase, 'esperando'); assert.equal((await fase()).fase, 'esperando'); assert.equal(pedidos(), 0, 'no primeiro minuto, espera');
  const passou = ms => c.db.prepare("UPDATE kv SET v = json_set(v, '$.pediu', CAST(json_extract(v, '$.pediu') - ?1 AS INTEGER), '$.tentou', CAST(COALESCE(json_extract(v, '$.tentou'), 0) - ?1 AS INTEGER)) WHERE k = 'controle_reinicio'").run(ms);
  passou(61e3); assert.equal((await fase()).fase, 'reiniciando'); assert.equal(pedidos(), 1);
  c.h.reinicio = { fase: 'ocupado' }; const f = await fase(); assert.equal(f.fase, 'esperando', 'ele recusou: há trabalho de verdade'); assert.equal((await fase()).fase, 'esperando'); assert.equal(pedidos(), 1, 'não insiste a cada olhada'); passou(61e3); await fase(); assert.equal(pedidos(), 2);
});

test('reiniciar quando todos terminarem: espera, segura agente novo, reinicia sozinho e conta quanto levou', async t => {
  const c = await cena(t), conv = await c.conversa(), fase = async () => (await c.ctl('GET', '/reinicio')).j.reinicio; await criar(c, conv, 'Longo'); const { run } = (await agentes(c)).Longo;
  const r = await c.ctl('POST', '/reinicio', { quando: 'livre' }); assert.deepEqual([r.status, r.j.reinicio.fase, r.j.reinicio.faltam.agentes], [202, 'esperando', ['Longo']]);
  assert.match((await criar(c, conv, 'Depois')).j.estado, /vai reiniciar/); assert.equal(c.h.pedidos.filter(p => p.rota === 'POST /reiniciar').length, 0);
  Object.assign(c.h.runs.get(run), { status: 'completed', output: 'feito' }); await agentes(c); assert.equal((await fase()).fase, 'esperando', 'a notícia do agente ainda está sendo escrita');
  for (const x of c.h.runs.values()) if (x.status === 'running') Object.assign(x, { status: 'completed', output: 'pronto' }); await agentes(c); c.db.prepare('UPDATE hermes_runs SET fim = 1 WHERE fim IS NULL').run();
  assert.equal((await fase()).fase, 'reiniciando'); assert.deepEqual(c.h.pedidos.findLast(p => p.rota === 'POST /reiniciar').corpo, { agora: false });
  const m = await enviar(c, conv); assert.deepEqual([m.status, m.j.error.code], [503, 'reiniciando']);
  c.h.forado = true; assert.equal((await fase()).fase, 'reiniciando'); // fora do ar: o app espera sem erro
  await espera(5); c.h.forado = false; c.h.reinicio = { fase: 'voltou' }; c.h.ligado = { pid: 9, desde: Date.now() }; const f = await fase(); assert.equal(f.fase, 'voltou'); assert.ok(f.seg >= 1);
  assert.equal((await enviar(c, conv)).status, 202); assert.equal((await agentes(c)).Depois.estado, 'rodando'); const h = await c.hist(); assert.equal(h.filter(x => x.tipo === 'reinicio').length, 1);
  await fase(); assert.equal((await c.hist()).filter(x => x.tipo === 'reinicio').length, 1, 'uma vez só');
});

test('reiniciar agora: com gente trabalhando pede confirmação e diz quem para; sem ninguém, vai', async t => {
  const c = await cena(t), conv = await c.conversa(); await criar(c, conv, 'Longo');
  const r = await c.ctl('POST', '/reinicio', { quando: 'agora' }); assert.deepEqual([r.status, r.j.error.code], [409, 'confirme']); assert.match(r.j.error.perigo.texto, /Longo/); assert.equal((await c.ctl('GET', '/reinicio')).j.reinicio.fase, 'nenhum');
  assert.equal((await c.ctl('POST', '/reinicio', { quando: 'agora', confirmado: true })).j.reinicio.fase, 'reiniciando'); assert.deepEqual(c.h.pedidos.findLast(p => p.rota === 'POST /reiniciar').corpo, { agora: true });
  assert.equal((await c.ctl('DELETE', '/reinicio')).j.error.code, 'tarde'); assert.equal((await c.ctl('POST', '/reinicio', { quando: 'depois' })).status, 400);
});

test('trabalho que só o Hermes conhece (agendada, terminal) também segura o reinício', async t => {
  const c = await cena(t); c.h.saude = { status: 'ok', active_agents: 1, readiness: { checks: {} } };
  assert.equal((await c.ctl('POST', '/reinicio', { quando: 'livre' })).j.reinicio.faltam.hermes, 1); assert.equal((await c.ctl('POST', '/reinicio', { quando: 'agora' })).j.error.code, 'confirme');
  // sem resposta do Hermes não dá para saber quem trabalha: espera, em vez de cortar no escuro
  c.h.saude = null; assert.equal((await c.ctl('GET', '/reinicio')).j.reinicio.fase, 'esperando');
  assert.equal((await c.ctl('DELETE', '/reinicio')).j.reinicio.fase, 'nenhum'); assert.equal(c.h.pedidos.filter(p => p.rota === 'POST /reiniciar').length, 0);
});

test('dois toques e a ronda juntos: um reinício só; e o que não volta diz que falhou e solta as mensagens', async t => {
  const c = await cena(t), conv = await c.conversa(); await Promise.all([c.ctl('POST', '/reinicio', { quando: 'livre' }), c.ctl('GET', '/reinicio'), c.ctl('GET', '/reinicio'), c.ctl('POST', '/reinicio', { quando: 'livre' })]);
  await c.ctl('GET', '/reinicio'); assert.equal(c.h.pedidos.filter(p => p.rota === 'POST /reiniciar').length, 1);
  c.h.reinicio = { fase: 'falhou' }; assert.equal((await c.ctl('GET', '/reinicio')).j.reinicio.fase, 'falhou'); assert.equal((await enviar(c, conv)).status, 202);
  assert.equal((await c.ctl('POST', '/reinicio', { quando: 'livre' })).j.reinicio.fase, 'esperando', 'a mensagem acima está sendo respondida');
});

test('mudança que só vale reiniciando se junta na Saúde e some depois que ele volta', async t => {
  const c = await cena(t); await espera(3); await c.por('logging.level', 'DEBUG'); await c.por('security.redact_secrets', false, { confirmado: true });
  assert.deepEqual((await c.ctl('GET', '/saude')).j.saude.espera_reiniciar.map(x => x.nome), ['Detalhe dos registros', 'Esconder senhas nas respostas']);
  await espera(3); c.h.ligado = { pid: 3, desde: Date.now() }; assert.deepEqual((await c.ctl('GET', '/saude')).j.saude.espera_reiniciar, []);
});
