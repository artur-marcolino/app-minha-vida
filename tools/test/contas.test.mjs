// Contas anuais, parceladas e canceladas pela Rami, e a natureza dos lançamentos. Contra o SQLite de verdade, com as migrações.
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { hoje } from '../../src/agente.js';
import { contasFixas, moraEmBills, mudarPreco, somaMes, venceNoMes } from '../../src/shared/contas.ts';
import { montar } from './servidor-de-teste.mjs';

const MES = hoje().slice(0, 7);

test('onde cada conta mora: só a mensal sem fim fica em bills', () => {
  assert.equal(moraEmBills({ id: 'a' }), true);
  for (const c of [{ cada: 'ano' }, { ate: '2026-10' }, { parcelas: 3 }]) assert.equal(moraEmBills({ id: 'a', ...c }), false);
  assert.deepEqual([somaMes('2026-12', 1), somaMes('2026-01', -1), somaMes('2026-11', 14)], ['2027-01', '2025-12', '2028-01']);
  assert.equal(venceNoMes({ id: 'i', cada: 'ano', quando: 3 }, '2027-03'), true);
  assert.equal(venceNoMes({ id: 'i', cada: 'ano', quando: 3 }, '2027-04'), false);
  assert.equal(venceNoMes({ id: 'i', desde: '2027-01', ate: '2027-03' }, '2027-04'), false);
  assert.deepEqual(contasFixas([{ id: 'a', v: 1 }, { id: 'b' }], [{ id: 'a', v: 2 }]), [{ id: 'b' }, { id: 'a', v: 2 }]);
  assert.deepEqual(mudarPreco({ id: 'a', amount: 99 }, 219, '2026-12', '2026-10'), { id: 'a', amount: 219, hist: { '2026-10': 99, '2026-11': 99 } });
});

test('a conta muda de casa sem perder campo, e desfazer traz de volta', async t => {
  const s = await montar(t);
  const conta = { id: 'net', name: 'Internet', amount: 100, day: 13, cat: 'Contas', paid: { '2026-10': true }, futuro: { a: [1, null] } };
  await s.por('bills', { items: [conta, { id: 'luz', name: 'Luz', amount: 80, day: 5, cat: 'Contas', paid: {} }], at: 1 });
  const c = await s.agente('PATCH', '/dados/bills/net', { cancelada: true });
  assert.equal(c.j.item.cancelada, true);
  assert.deepEqual((await s.doc('bills')).items.map(x => x.id), ['luz']);
  const [f] = (await s.doc('fixos')).items;
  assert.deepEqual(f, { ...conta, ate: somaMes(MES, -1) });
  assert.deepEqual((await s.agente('GET', '/dados/bills')).j.itens.map(x => x.id).sort(), ['luz', 'net']);
  assert.deepEqual((await s.agente('GET', '/resumo')).j.contas_fixas_do_mes.map(x => x.id), ['luz']);
  assert.equal((await s.agente('POST', '/desfazer/' + c.j.n)).status, 200);
  assert.deepEqual((await s.doc('bills')).items.find(x => x.id === 'net'), conta);
  assert.deepEqual((await s.doc('fixos')).items, []);
});

test('anual e parcelada nascem fora de bills; pagar e apagar funcionam lá', async t => {
  const s = await montar(t);
  await s.por('bills', { items: [], at: 1 });
  const a = await s.agente('POST', '/dados/bills', { nome: 'IPTU', valor: 468, dia: 10, categoria: 'Moradia', cada: 'ano', quando: 3 });
  const p = await s.agente('POST', '/dados/bills', { nome: 'Sofá', valor: 200, dia: 8, categoria: 'Compras', parcelas: 10, primeira: '2026-12' });
  assert.deepEqual([a.status, p.status, a.j.item.quando, p.j.item.ultima], [201, 201, 3, '2027-09']);
  assert.equal((await s.doc('bills')).items.length, 0);
  assert.equal((await s.doc('fixos')).items.length, 2);
  await s.agente('POST', `/dados/bills/${p.j.item.id}/pago`, { mes: '2026-12' });
  assert.deepEqual((await s.doc('fixos')).items.find(x => x.id === p.j.item.id).paid, { '2026-12': true });
  const d = await s.agente('DELETE', '/dados/bills/' + a.j.item.id);
  assert.equal((await s.doc('fixos')).items.length, 1);
  await s.agente('POST', '/desfazer/' + d.j.n);
  assert.equal((await s.doc('fixos')).items.length, 2);
  for (const ruim of [{ cada: 'semana' }, { quando: 13 }, { parcelas: 1 }]) assert.equal((await s.agente('PATCH', '/dados/bills/' + a.j.item.id, ruim)).status, 400);
  assert.equal((await s.agente('PATCH', '/dados/bills/nada', { valor: 3 })).status, 404);
});

test('natureza pela Rami: vale para lançamento do banco e não mexe no resto', async t => {
  const s = await montar(t);
  const x = { id: 'l1', type: 'out', desc: 'Pix', amount: 10, cat: 'Outros', date: '2026-12-01', imp: 'p:1', futuro: 7 };
  await s.por('tx', { items: [x], at: 1 });
  const r = await s.agente('PATCH', '/dados/tx/l1', { natureza: 'fora' });
  assert.equal(r.j.item.natureza, 'fora');
  const [y] = (await s.doc('tx')).items;
  assert.equal(y.nat, 'x'); assert.ok(y.natem > 1e12); assert.equal(y.natso, undefined);
  assert.deepEqual({ ...y, nat: undefined, natem: undefined }, { ...x, nat: undefined, natem: undefined });
  await s.agente('PATCH', '/dados/tx/l1', { natureza: 'eventual', so_este: true });
  assert.equal((await s.doc('tx')).items[0].natso, 1);
  assert.equal((await s.agente('PATCH', '/dados/tx/l1', { valor: 3 })).status, 400);
});
