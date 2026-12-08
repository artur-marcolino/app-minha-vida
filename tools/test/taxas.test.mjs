// Taxas (CDI, Selic, IPCA): quando a fonte vem incompleta, guarda o último valor bom e marca como parcial.
// fetch e D1 são simulados; nada sai da máquina.
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { rates } from '../../src/bank.js';

function kvDb(rates0, at0) {
  const kv = new Map(rates0 ? [['rates', { v: JSON.stringify(rates0), at: at0 }]] : []);
  return {
    kv,
    prepare(sql) {
      let args = [];
      return {
        bind(...a) { args = a; return this; },
        async first() { return /FROM kv WHERE k = 'rates'/.test(sql) ? kv.get('rates') || null : null; },
        async run() { if (/INSERT INTO kv/.test(sql)) kv.set('rates', { v: args[0], at: args[1] }); return { meta: { changes: 1 } }; },
      };
    },
  };
}

// Banco Central fora (403) e BrasilAPI só com o CDI
async function comFonte(fn) {
  const f0 = globalThis.fetch, w0 = console.warn;
  globalThis.fetch = async u => {
    const h = new URL(u).host;
    if (h === 'brasilapi.com.br') return new Response(JSON.stringify([{ nome: 'CDI', valor: 14.9 }]), { status: 200 });
    return new Response('negado', { status: 403 });
  };
  console.warn = () => {};
  try { return await fn(); } finally { globalThis.fetch = f0; console.warn = w0; }
}

test('Selic e IPCA ausentes: usa o último valor bom e marca parcial', async () => {
  const db = kvDb({ cdi: 14.8, selic: 15, ipca: 4.6 }, Date.now() - 13 * 3600e3);
  const r = await comFonte(() => rates({ DB: db }));
  assert.equal(r.cdi, 14.9);
  assert.equal(r.selic, 15);
  assert.equal(r.ipca, 4.6);
  assert.equal(r.parcial, true);
  assert.equal(JSON.parse(db.kv.get('rates').v).parcial, true);
});

test('resultado parcial vale só 1 hora no cache; completo vale 12', async () => {
  let chamou = false;
  const f0 = globalThis.fetch; globalThis.fetch = async () => { chamou = true; throw new Error('não devia buscar'); };
  try {
    const r = await rates({ DB: kvDb({ cdi: 14.9, selic: 15, ipca: 4.6 }, Date.now() - 2 * 3600e3) });
    assert.equal(chamou, false);
    assert.equal(r.selic, 15);
  } finally { globalThis.fetch = f0; }
  const r2 = await comFonte(() => rates({ DB: kvDb({ cdi: 14.9, selic: 15, ipca: 4.6, parcial: true }, Date.now() - 2 * 3600e3) }));
  assert.equal(r2.parcial, true, 'buscou de novo porque o cache parcial passou de 1 h');
});
