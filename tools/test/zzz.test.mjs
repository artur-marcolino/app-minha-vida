// Importação do histórico de Sinais pelo link com authkey: orçamento de chamadas e salto sobre o trecho já salvo.
// fetch e D1 são simulados; nada sai da máquina.
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { importZzzGacha } from '../../src/zzz.js';

const id = n => String(1_700_000_000_000 + n);
const LINK = 'https://public-operation-nap-sg.hoyoverse.com/common/gacha_record/api/getGachaLog?authkey=teste';

// D1 mínimo: só a tabela docs, com a mesma checagem de rev do casDoc
function fakeDb(zzz) {
  const docs = new Map([['zzz', { data: JSON.stringify(zzz), rev: 1 }]]);
  return {
    docs,
    prepare(sql) {
      let args = [];
      return {
        bind(...a) { args = a; return this; },
        async first() {
          const m = /WHERE mod = '(\w+)'/.exec(sql)?.[1] || args[0];
          const d = docs.get(m);
          return /SELECT data/.test(sql) && d ? { data: d.data, rev: d.rev } : null;
        },
        async run() {
          if (/^UPDATE docs/.test(sql)) {
            const [data, , mod, rev] = args; const d = docs.get(mod);
            if (!d || d.rev !== rev) return { meta: { changes: 0 } };
            docs.set(mod, { data, rev: rev + 1 }); return { meta: { changes: 1 } };
          }
          if (/^INSERT INTO docs/.test(sql)) { const [mod, data] = args; if (docs.has(mod)) return { meta: { changes: 0 } }; docs.set(mod, { data, rev: 1 }); return { meta: { changes: 1 } }; }
          return { meta: { changes: 1 } };
        },
      };
    },
  };
}

// Servidor da HoYoverse simulado: histórico do canal 2001 com ids 1..total, mais novos primeiro, 20 por página
async function rodar({ total, salvos, cur = {} }) {
  const calls = [];
  const fetch0 = globalThis.fetch, st = globalThis.setTimeout;
  globalThis.fetch = async url => {
    const u = new URL(url); const tp = Number(u.searchParams.get('real_gacha_type')); const end = u.searchParams.get('end_id');
    calls.push({ tp, end });
    let ids = tp === 2001 ? Array.from({ length: total }, (_, i) => total - i) : [];
    if (end !== '0') ids = ids.filter(n => id(n) < end);
    const list = ids.slice(0, 20).map(n => ({ id: id(n), rank_type: '3', name: 'Teste', time: '2026-01-01 00:00:00', item_id: '1' }));
    return new Response(JSON.stringify({ retcode: 0, data: { list } }), { status: 200 });
  };
  globalThis.setTimeout = (fn, ms, ...a) => st(fn, 0, ...a); // sem a pausa de 220 ms entre páginas
  const pulls = salvos.map(n => ({ id: id(n), tp: 2001, rk: 'B', nm: 'Teste', tm: '2026-01-01 00:00:00', itemId: 1 }));
  const db = fakeDb({ items: [{ id: 'cfg', pulls, pullsCur: cur, gacha: {} }], at: 1 });
  try {
    const r = await importZzzGacha({ DB: db }, LINK);
    const cfg = JSON.parse(db.docs.get('zzz').data).items.find(x => x.id === 'cfg');
    return { r, calls, cfg };
  } finally { globalThis.fetch = fetch0; globalThis.setTimeout = st; }
}

const range = (a, b) => Array.from({ length: b - a + 1 }, (_, i) => a + i);

test('histórico incompleto: depois da primeira puxada conhecida, salta para a mais antiga salva', async () => {
  const { r, calls, cfg } = await rodar({ total: 120, salvos: range(61, 115) });
  const ex = calls.filter(c => c.tp === 2001);
  assert.equal(ex.length, 5, 'página nova + 3 mais antigas + a vazia, sem reler 100..61');
  assert.equal(ex[1].end, id(61));
  assert.equal(r.added, 65);
  assert.equal(r.total, 120);
  assert.equal(r.pend, false);
  assert.equal(cfg.pulls[0].id, id(120));
  assert.equal(cfg.pulls.at(-1).id, id(1));
});

test('histórico completo: para na primeira página que já tem puxada conhecida', async () => {
  const { r, calls } = await rodar({ total: 120, salvos: range(1, 115), cur: { CHARACTER_UP: { fim: true } } });
  assert.equal(calls.filter(c => c.tp === 2001).length, 1);
  assert.equal(calls.length, 4, 'uma chamada por canal');
  assert.equal(r.added, 5);
  assert.deepEqual(r.pend, false);
});

test('orçamento: no máximo 45 chamadas externas, e avisa que ficou faltando', async () => {
  const { r, calls, cfg } = await rodar({ total: 1200, salvos: [] });
  assert.equal(calls.length, 45);
  assert.equal(r.pend, true);
  assert.equal(r.added, 900);
  assert.equal(cfg.gacha.pity, 89, 'sem S nas puxadas: pity no teto');
});

test('import não mexe nos cursores do Battle Chronicle', async () => {
  const cur = { CHARACTER_UP: { fim: false, end: id(61) } };
  const { cfg } = await rodar({ total: 70, salvos: range(61, 65), cur });
  assert.deepEqual(cfg.pullsCur, cur);
});
