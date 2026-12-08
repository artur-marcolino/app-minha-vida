// Sincronização do banco pelo servidor (syncBank) contra uma Pluggy simulada: as chamadas independentes vão em
// paralelo, mas o resultado (contas, lançamentos, faturas, investimentos) sai igual e na mesma ordem.
// fetch e D1 são simulados; nada sai da máquina e nenhum segredo de verdade é usado.
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { syncBank } from '../../src/bank.js';

const API = 'https://pluggy.test';
const env0 = { PLUGGY_CLIENT_ID: 'id-teste', PLUGGY_CLIENT_SECRET: 'segredo-teste', PLUGGY_ITEM_IDS: 'item1,item2', PLUGGY_API: API };

function fakeDb(docs0 = {}) {
  const docs = new Map(Object.entries(docs0).map(([k, v]) => [k, { data: JSON.stringify(v), rev: 1 }]));
  const kv = new Map();
  const stmt = sql => {
    let args = [];
    const s = {
      bind(...a) { args = a; return s; },
      async first() {
        const m = /WHERE mod = '(\w+)'/.exec(sql)?.[1] || (/WHERE mod = \?/.test(sql) ? args[0] : null);
        const d = m && docs.get(m);
        return d ? { data: d.data, rev: d.rev } : null;
      },
      async all() { return { results: [...kv].filter(([k]) => /'sync'|'src'/.test(sql) && (k === 'sync' || k === 'src')).map(([k, v]) => ({ k, ...v })) }; },
      async run() {
        if (/^UPDATE docs/.test(sql)) { const [data, , mod, rev] = args; const d = docs.get(mod); if (!d || d.rev !== rev) return { meta: { changes: 0 } }; docs.set(mod, { data, rev: rev + 1 }); return { meta: { changes: 1 } }; }
        if (/^INSERT INTO docs/.test(sql)) { const [mod, data] = args; if (docs.has(mod)) return { meta: { changes: 0 } }; docs.set(mod, { data, rev: 1 }); return { meta: { changes: 1 } }; }
        if (/INSERT INTO kv/.test(sql)) { const k = /VALUES \('(\w+)'/.exec(sql)[1]; kv.set(k, { v: args[0], at: args[1] }); return { meta: { changes: 1 } }; }
        if (/DELETE FROM kv/.test(sql)) { kv.delete('lock'); return { meta: { changes: 1 } }; }
        return { meta: { changes: 1 } };
      },
    };
    return s;
  };
  return { docs, kv, prepare: stmt, async batch(list) { for (const x of list) await x.run(); return []; } };
}

// Pluggy simulada: item1 com conta corrente + cartão, item2 com outra conta; transações em 2 páginas
function pluggyFake() {
  const log = [];
  let ativos = 0, pico = 0;
  const contas = { item1: [{ id: 'a1', type: 'BANK', name: 'Conta 1', number: '1111', balance: 100 }, { id: 'c1', type: 'CREDIT', name: 'Cartão', number: '2222', balance: 50, creditData: { creditLimit: 1000, balanceDueDate: '2026-12-20' } }], item2: [{ id: 'a2', type: 'BANK', name: 'Conta 2', number: '3333', balance: 7 }] };
  const tx = conta => [1, 2, 3].map(n => ({ id: conta + '-t' + n, type: n % 2 ? 'DEBIT' : 'CREDIT', amount: n * 10, date: '2026-12-0' + n + 'T15:00:00Z', description: 'Compra ' + conta + ' ' + n, status: 'POSTED' }));
  const fetch = async (url, opt = {}) => {
    const u = new URL(url); const p = u.pathname; log.push(p + (u.search ? '?' + u.searchParams.toString() : ''));
    ativos++; pico = Math.max(pico, ativos);
    await new Promise(r => setTimeout(r, 5));
    ativos--;
    const json = (o, st = 200) => new Response(JSON.stringify(o), { status: st });
    if (p === '/auth') { assert.equal(opt.method, 'POST'); return json({ apiKey: 'k-teste' }); }
    if (p.startsWith('/items/')) { const id = p.split('/')[2]; return json({ id, status: 'UPDATED', lastUpdatedAt: '2026-12-07T10:00:00Z', connector: { name: id === 'item1' ? 'Banco Um' : 'Banco Dois' } }); }
    if (p === '/accounts') return json({ results: contas[u.searchParams.get('itemId')] });
    if (p === '/v2/transactions') {
      const all = tx(u.searchParams.get('accountId')), after = u.searchParams.get('after');
      return after ? json({ results: all.slice(2), next: null }) : json({ results: all.slice(0, 2), next: 'pg2' });
    }
    if (p === '/investments') return json(u.searchParams.get('itemId') === 'item1' ? { results: [{ id: 'i1', name: 'CDB X', type: 'FIXED_INCOME', subtype: 'CDB', balance: 500, status: 'ACTIVE' }], totalPages: 1 } : { results: [], totalPages: 1 });
    if (p === '/bills') return json({ results: [{ id: 'b1', dueDate: '2026-12-20', totalAmount: 321.5, minimumPaymentAmount: 50, payments: [] }] });
    return json({}, 404);
  };
  return { fetch, log, pico: () => pico };
}

test('syncBank: chamadas em paralelo, um pedido de chave só e resultado completo', async () => {
  const pf = pluggyFake(), f0 = globalThis.fetch, w0 = console.warn;
  globalThis.fetch = pf.fetch; console.warn = () => {};
  const db = fakeDb();
  try {
    const r = await syncBank({ ...env0, DB: db }, { reason: 'manual' });
    assert.equal(r.ok, true);
    assert.equal(r.added.length, 9, '3 contas × 3 lançamentos');
    assert.equal(pf.log.filter(x => x === '/auth').length, 1, 'chave pedida uma vez só');
    assert.ok(pf.pico() > 1, 'houve chamadas ao mesmo tempo');
    const bank = JSON.parse(db.docs.get('bank').data);
    assert.deepEqual(bank.items.map(a => a.id), ['a1', 'c1', 'a2'], 'contas na ordem das conexões');
    assert.deepEqual(bank.con.map(x => x.banco), ['Banco Um', 'Banco Dois']);
    assert.equal(bank.bills.length, 1);
    assert.equal(bank.bills[0].total, 321.5);
    assert.equal(bank.inv.length, 1);
    const tx = JSON.parse(db.docs.get('tx').data).items;
    assert.equal(tx.length, 9);
    assert.ok(!db.kv.has('lock'), 'trava solta');
  } finally { globalThis.fetch = f0; console.warn = w0; }
});

test('syncBank: falha nas faturas mantém as que já tinha', async () => {
  const pf = pluggyFake(), f0 = globalThis.fetch, w0 = console.warn;
  globalThis.fetch = async (url, opt) => new URL(url).pathname === '/bills' ? new Response('erro', { status: 500 }) : pf.fetch(url, opt);
  console.warn = () => {};
  const velhas = [{ id: 'velha', venc: '2026-11-20', total: 10 }];
  const db = fakeDb({ bank: { v: 2, last: '2026-12-01', bills: velhas, skip: [] } });
  try {
    const r = await syncBank({ ...env0, DB: db }, { reason: 'manual' });
    assert.equal(r.ok, true);
    assert.deepEqual(JSON.parse(db.docs.get('bank').data).bills, velhas);
  } finally { globalThis.fetch = f0; console.warn = w0; }
});
