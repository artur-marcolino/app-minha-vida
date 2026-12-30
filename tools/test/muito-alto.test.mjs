// Raciocínio "Muito alto" de um agente: só com o OK do dono, no cartão do Controle, também em YOLO. Quem não é ele tenta liberar de todo jeito e não consegue.
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { tocarFila } from '../../src/hermes.js';
import { cena } from './controle-cena.mjs';

async function casa(t, modo) {
  const c = await cena(t), conv = await c.conversa(); if (modo) assert.equal((await c.api('PUT', `/hermes/conversas/${conv}/modo`, { modo, confirmarYolo: true })).status, 200);
  const abrir = (titulo, o = {}) => c.agente('POST', '/trabalhos', { conversa: conv, titulo, objetivo: 'faça ' + titulo, modelo: 'opus', ...o });
  const linha = id => c.db.prepare('SELECT * FROM hermes_trabalhos WHERE conv_id = ?').get(id), esforco = id => c.h.runs.get(linha(id).run_id)?.corpo.model_options.reasoning.effort ?? null;
  const pedidos = async () => (await c.ctl('GET', '')).j.pedidos, responde = (id, resposta) => c.ctl('POST', '/pedidos/' + id, { resposta });
  const acaba = async id => { Object.assign(c.h.runs.get(linha(id).run_id), { status: 'completed', output: 'feito' }); await tocarFila(c.env); };
  return { c, conv, abrir, linha, esforco, pedidos, responde, acaba, corrige: (id, b) => c.agente('POST', `/trabalhos/${id}/corrigir`, b) };
}
const MUITO = { raciocinio: 'muito-alto', porque: 'conta delicada, com muitos casos' };

for (const modo of ['smart', 'yolo']) test(`em ${modo}: o agente espera o cartão; com o sim, começa no Muito alto e segue nele`, async t => {
  const f = await casa(t, modo), r = (await f.abrir('Conta', MUITO)).j, id = r.trabalho;
  assert.match(r.raciocinio, /Pedi a ele/); assert.match(r.estado, /na fila porque espera o OK do dono/); assert.deepEqual([f.linha(id).estado, f.linha(id).run_id], ['fila', null]);
  const outro = (await f.abrir('Leve')).j; assert.equal(outro.estado, 'em andamento'); assert.equal(f.esforco(outro.trabalho), 'high'); // quem não pediu passa na frente
  for (let i = 0; i < 3; i++) await tocarFila(f.c.env); assert.equal(f.linha(id).estado, 'fila');
  const [p, ...mais] = await f.pedidos(); assert.equal(mais.length, 0); assert.deepEqual([p.nome, p.de, p.para, p.porque, p.conversa], ['Raciocínio do agente "Conta"', 'Alto', 'Muito alto', MUITO.porque, f.conv]);
  assert.match(f.c.db.prepare('SELECT texto FROM hermes_recados WHERE conv_id = ?').get(f.conv).texto, /agente "Conta" pense no Muito alto.*Motivo: conta delicada.*Controle/); // é o que notifica o celular
  assert.equal((await f.responde(p.id, 'sim')).status, 200); assert.equal(f.linha(id).estado, 'rodando'); assert.equal(f.esforco(id), 'xhigh'); assert.equal((await f.pedidos()).length, 0);
  assert.equal((await f.responde(p.id, 'nao')).status, 409);
  await f.acaba(id); const de = (await f.corrige(id, { texto: 'mais' })).j; assert.ok(!de.raciocinio); assert.equal(f.esforco(id), 'xhigh'); await f.acaba(id);
  assert.match((await f.corrige(id, { texto: 'mais', ...MUITO })).j.raciocinio, /já liberou/); assert.equal((await f.pedidos()).length, 0);
  assert.equal(f.esforco((await f.abrir('Depois')).j.trabalho), 'high'); // só para aquele agente
});

test('recusou: começa no Alto, mesmo com o ajuste geral mais alto depois; e não se pede de novo em seguida', async t => {
  const f = await casa(t, 'yolo'), id = (await f.abrir('Conta', MUITO)).j.trabalho, [p] = await f.pedidos();
  await f.c.api('PUT', '/hermes/preferencias', { claude: { esforco: 'max' } }); assert.equal((await f.responde(p.id, 'nao')).j.estado, 'nao'); assert.equal(f.esforco(id), 'high'); await f.acaba(id);
  await f.c.api('PUT', '/hermes/preferencias', { claude: { esforco: 'high' } });
  assert.match((await f.corrige(id, { texto: 'mais', ...MUITO })).j.raciocinio, /já disse não/); assert.equal((await f.pedidos()).length, 0); assert.equal(f.esforco(id), 'high');
});

test('ninguém além dele libera: a Rami e outro agente tentam por todas as portas', async t => {
  const f = await casa(t, 'yolo'), { c } = f, id = (await f.abrir('Conta', MUITO)).j.trabalho, [p] = await f.pedidos(), quieto = () => { assert.equal(f.linha(id).estado, 'fila'); assert.equal(c.db.prepare('SELECT estado FROM controle_pedidos').get().estado, 'aberto'); };
  const cab = { authorization: 'Bearer token-do-agente-de-teste', cookie: '' };
  for (const [m, rota] of [['POST', '/controle/pedidos/' + p.id], ['PUT', '/controle/pedidos/' + p.id], ['POST', `/controle/pedidos/${p.id}/sim`], ['POST', '/controle/responder']]) { const r = await c.agente(m, rota, { resposta: 'sim', estado: 'sim', id: p.id }); assert.ok(r.status >= 400, rota + r.status); quieto(); }
  assert.equal((await c.api('POST', '/controle/pedidos/' + p.id, { resposta: 'sim' }, cab)).status, 401); quieto(); // o token dela na porta dele
  assert.ok((await c.agente('POST', '/controle/pedir', { ajuste: 'agente.raciocinio:' + id, valor: 'xhigh', porque: 'x' })).status >= 400); quieto();
  for (const b of [{ esforco: 'xhigh' }, { raciocinio: 'xhigh' }, { raciocinio: 'max' }, { muito_alto: 1 }, { nivel: 'xhigh' }]) { const r = (await f.abrir('X', { ...b, porque: 'porque sim' })).j; if (r.trabalho) assert.equal(f.linha(r.trabalho).estado === 'rodando' ? f.esforco(r.trabalho) : 'high', 'high', JSON.stringify(b)); }
  assert.match((await f.corrige(id, { texto: 'comece já' })).j.como, /juntei ao pedido/); quieto(); assert.match((await f.corrige(id, { texto: 'comece já', ...MUITO })).j.raciocinio, /já está com ele/); quieto(); assert.equal((await f.pedidos()).length, 1);
  // o cartão comum do chat, que o YOLO aprova sozinho, não responde este pedido: só a rota dele no Controle responde
  assert.ok(![...c.h.runs.values()].some(r => r.escolha));
  // parar cancela o pedido: recomeça no Alto, e o cartão velho não vale mais
  await c.agente('POST', `/trabalhos/${id}/parar`); assert.equal((await f.responde(p.id, 'sim')).status, 409); await f.acaba((await f.abrir('Y')).j.trabalho).catch(() => {}); await c.por('app.max_agentes', 8); await f.corrige(id, { texto: 'vá' }); assert.equal(f.esforco(id), 'high');
});

test('sem motivo, com valor errado ou no meio do trabalho: erro claro, e nada muda; o pedido não vence', async t => {
  const f = await casa(t), n = () => f.c.db.prepare('SELECT COUNT(*) AS n FROM hermes_trabalhos').get().n;
  assert.match((await f.abrir('A', { raciocinio: 'muito-alto' })).j.error.message, /pede um motivo/); assert.match((await f.abrir('A', { raciocinio: 'alto', porque: 'porque sim' })).j.error.message, /só pode ser muito-alto/); assert.equal(n(), 0);
  const id = (await f.abrir('A')).j.trabalho; assert.match((await f.corrige(id, { texto: 'x', ...MUITO })).j.error.message, /não muda no meio\. Nada foi enviado/); assert.equal((await f.pedidos()).length, 0); await f.acaba(id);
  const r = (await f.corrige(id, { texto: 'agora sim', modelo: 'sonnet', ...MUITO })).j; assert.match(r.raciocinio, /Pedi a ele/); assert.match(r.modelo, /trocou de Claude Opus 5\.6 para Claude Sonnet 5\.6/); assert.equal(f.linha(id).estado, 'fila');
  f.c.db.exec('UPDATE controle_pedidos SET em = em - 5 * 86400000'); const [p] = await f.pedidos(); assert.ok(p); await f.responde(p.id, 'sim'); assert.equal(f.esforco(id), 'xhigh'); assert.match(f.c.h.runs.get(f.linha(id).run_id).corpo.model, /sonnet-5-6/);
  await f.c.api('PUT', '/hermes/preferencias', { claude: { esforco: 'xhigh' } }); const g = (await f.abrir('G', MUITO)).j; assert.match(g.raciocinio, /ajuste geral já é Muito alto/); assert.equal((await f.pedidos()).length, 0); assert.equal(f.linha(g.trabalho).estado, 'rodando');
});

test('subir o ajuste geral para Muito alto também passa por ele, mesmo quando a Rami "muda e conta"', async t => {
  const f = await casa(t, 'yolo'); assert.equal((await f.c.por('controle.rami', 'conta', { confirmado: true })).status, 200); const pede = valor => f.c.agente('POST', '/controle/pedir', { ajuste: 'agentes.raciocinio', valor, porque: 'teste do ajuste' });
  for (const v of ['xhigh', 'max']) { const r = (await pede(v)).j; assert.equal(r.estado, 'esperando', JSON.stringify(r)); } assert.equal((await pede('medium')).j.estado, 'mudou');
});
