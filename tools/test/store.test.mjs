// Testes da camada de persistência D1 (src/store.js) e das tabelas normalizadas (tx_items, card_items, hist_items)
// rodando contra SQLite real em memória (node:sqlite) com as migrações reais do projeto.
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { DatabaseSync } from 'node:sqlite';
import worker from '../../src/worker.js';
import { casDoc, putDoc, readDoc, readDocsDelta } from '../../src/store.js';

const sql01 = readFileSync(new URL('../../migrations/0001_init.sql', import.meta.url), 'utf8');
const sql02 = readFileSync(new URL('../../migrations/0002_revs_kv.sql', import.meta.url), 'utf8');
const sql03 = readFileSync(new URL('../../migrations/0003_tabelas_itens.sql', import.meta.url), 'utf8');

// Adaptador mínimo de node:sqlite para a interface D1 (prepare/bind/first/all/run/batch)
function makeD1({ with03 = true } = {}) {
  const db = new DatabaseSync(':memory:');
  db.exec(sql01);
  db.exec(sql02);
  if (with03) db.exec(sql03);

  const prepare = sql => {
    let args = [];
    const stmt = {
      bind(...a) { args = a; return stmt; },
      async first() { return db.prepare(sql).get(...args) ?? null; },
      async all() { return { results: db.prepare(sql).all(...args) }; },
      async run() {
        const r = db.prepare(sql).run(...args);
        return { meta: { changes: Number(r.changes) || 0 } };
      },
      _execSync() {
        const s = db.prepare(sql);
        if (/^\s*SELECT\b|\bRETURNING\b/i.test(sql)) return { results: s.all(...args) };
        const r = s.run(...args);
        return { meta: { changes: Number(r.changes) || 0 } };
      },
    };
    return stmt;
  };

  return {
    raw: db,
    prepare,
    async batch(list) {
      db.exec('BEGIN');
      try {
        const out = list.map(s => s._execSync());
        db.exec('COMMIT');
        return out;
      } catch (e) {
        db.exec('ROLLBACK');
        throw e;
      }
    },
  };
}

test('migração transparente: lê legado em docs e move para tx_items na primeira gravação sem perder nada', async () => {
  const DB = makeD1();
  const legado = {
    items: [
      { id: 't1', type: 'out', desc: 'Mercado', amount: 120.5, cat: 'Mercado', date: '2026-12-01', imp: 'p:1' },
      { id: 't2', type: 'in', desc: 'Freela', amount: 800, cat: 'Freelance', date: '2026-12-02' },
    ],
    at: 1000,
  };
  DB.raw.prepare('INSERT INTO docs (mod, data, at, rev) VALUES (?, ?, ?, ?)').run('tx', JSON.stringify(legado), 1000, 7);

  // Leitura antes de qualquer gravação devolve os itens do blob legado intactos
  const before = await readDoc({ DB }, 'tx');
  assert.equal(before.rev, 7);
  assert.deepEqual(before.doc.items, legado.items);

  // Gravação com novo item migra para tx_items e sobe rev para 8
  const updated = { items: [...legado.items, { id: 't3', type: 'out', desc: 'Café', amount: 15, cat: 'Restaurantes', date: '2026-12-03' }], at: 2000 };
  const res = await putDoc({ DB }, 'tx', updated, JSON.stringify(updated), '7');
  assert.equal(res.ok, true);
  assert.equal(res.rev, 8);

  // Confere que o cabeçalho em docs agora é o marcador leve e as linhas estão em tx_items
  const head = DB.raw.prepare("SELECT data, rev FROM docs WHERE mod = 'tx'").get();
  assert.equal(head.rev, 8);
  assert.equal(JSON.parse(head.data)._split, 1);
  assert.equal(DB.raw.prepare('SELECT COUNT(*) AS n FROM tx_items').get().n, 3);
  assert.equal(DB.raw.prepare("SELECT date FROM tx_items WHERE imp = 'p:1'").get().date, '2026-12-01');

  // Leitura posterior hidrata os 3 itens de tx_items
  const after = await readDoc({ DB }, 'tx');
  assert.equal(after.rev, 8);
  assert.equal(after.doc.items.length, 3);
  assert.deepEqual(after.doc.items.map(x => x.id), ['t1', 't2', 't3']);
});

test('diff incremental e conflito OCC 409 em card_items e hist_items', async () => {
  const DB = makeD1();
  const c1 = { items: [{ id: 'n1', deck: 'd1', f: 'Q1', b: 'A1' }, { id: 'n2', deck: 'd1', f: 'Q2', b: 'A2' }], at: 10 };
  const r1 = await putDoc({ DB }, 'cards', c1, JSON.stringify(c1), '0');
  assert.equal(r1.ok, true);
  assert.equal(r1.rev, 1);

  // Atualiza n2, remove n1, cria n3
  const c2 = { items: [{ id: 'n2', deck: 'd1', f: 'Q2-edit', b: 'A2' }, { id: 'n3', deck: 'd2', f: 'Q3', b: 'A3' }], at: 20 };
  const r2 = await putDoc({ DB }, 'cards', c2, JSON.stringify(c2), '1');
  assert.equal(r2.ok, true);
  assert.equal(r2.rev, 2);
  assert.equal(DB.raw.prepare('SELECT COUNT(*) AS n FROM card_items').get().n, 2);
  assert.equal(DB.raw.prepare("SELECT deck FROM card_items WHERE id = 'n3'").get().deck, 'd2');

  // Outro aparelho tenta gravar com baseRev = 1 -> conflito 409 com o estado real hidratado
  const stale = { items: [{ id: 'n1', deck: 'd1', f: 'velho', b: 'x' }], at: 25 };
  const r3 = await putDoc({ DB }, 'cards', stale, JSON.stringify(stale), '1');
  assert.equal(r3.conflict, true);
  assert.equal(r3.rev, 2);
  assert.deepEqual(r3.doc.items.map(x => x.id), ['n2', 'n3']);
  assert.equal(r3.doc.items[0].f, 'Q2-edit');

  // hist_items também funciona incluindo item especial '_w' (pesos FSRS)
  const h1 = { items: [{ id: '_w', w: [0.4, 1.2] }, { id: 'n2.0', h: ['aaaaaa3'] }], at: 30 };
  const rh = await putDoc({ DB }, 'hist', h1, JSON.stringify(h1), '0');
  assert.equal(rh.ok, true);
  const rhRead = await readDoc({ DB }, 'hist');
  assert.deepEqual(rhRead.doc.items, h1.items);
});

test('casDoc em módulo normalizado (usado pelo syncBank) atualiza tx_items e mantém rev', async () => {
  const DB = makeD1();
  const r1 = await casDoc({ DB }, 'tx', () => ({ items: [{ id: 'a', type: 'out', amount: 10, date: '2026-12-01', desc: 'A' }], at: 1 }));
  assert.equal(r1.changed, true);
  assert.equal(r1.rev, 1);
  const r2 = await casDoc({ DB }, 'tx', cur => ({ items: [...cur.items, { id: 'b', type: 'in', amount: 50, date: '2026-12-02', desc: 'B' }], at: 2 }));
  assert.equal(r2.changed, true);
  assert.equal(r2.rev, 2);
  const delta = await readDocsDelta({ DB }, { tx: 1 });
  assert.deepEqual(delta.docs.tx.items.map(x => x.id), ['a', 'b']);
  const same = await readDocsDelta({ DB }, { tx: 2 });
  assert.deepEqual(same.same, ['tx']);
  assert.equal('tx' in same.docs, false);
});

test('PUT /api/docs/cards aceita documento acima de 1,9 MB quando tabela normalizada existe', async () => {
  const DB = makeD1();
  // Cria sessão válida para autenticar na rota HTTP
  const token = 'sessao-teste-grande';
  const hash = [...new Uint8Array(await crypto.subtle.digest('SHA-256', new TextEncoder().encode(token)))].map(b => b.toString(16).padStart(2, '0')).join('');
  DB.raw.prepare('INSERT INTO sessions (hash, created, expires, ua) VALUES (?, ?, ?, ?)').run(hash, Date.now(), Date.now() + 864e5, 'test');

  // ~2,1 MB em JSON (~1.000 cards com texto de 2 KB cada)
  const padText = 'x'.repeat(2000);
  const items = Array.from({ length: 1050 }, (_, i) => ({ id: 'c' + i, deck: 'd1', f: padText, b: 'ok' }));
  const body = JSON.stringify({ items, at: Date.now() });
  assert.ok(body.length > 2_000_000, 'corpo de teste passa de 2 MB');

  const env = { DB, GOOGLE_CLIENT_ID: 'x', GOOGLE_CLIENT_SECRET: 'y' };
  const ctx = { waitUntil() {} };
  const req = new Request('https://app.test/api/docs/cards', {
    method: 'PUT',
    headers: { origin: 'https://app.test', cookie: 'mv_s=' + token, 'content-type': 'application/json', 'x-base-rev': '0' },
    body,
  });
  const res = await worker.fetch(req, env, ctx);
  assert.equal(res.status, 200);
  const j = await res.json();
  assert.equal(j.ok, true);
  assert.equal(j.rev, 1);
  assert.equal(DB.raw.prepare('SELECT COUNT(*) AS n FROM card_items').get().n, 1050);
});

test('fallback seguro: sem migração 0003 aplicada, tx continua funcionando em docs', async () => {
  const DB = makeD1({ with03: false });
  const tx = { items: [{ id: 't1', type: 'out', amount: 25, date: '2026-12-05', desc: 'Lanche' }], at: 500 };
  const res = await putDoc({ DB }, 'tx', tx, JSON.stringify(tx), '0');
  assert.equal(res.ok, true);
  const got = await readDoc({ DB }, 'tx');
  assert.deepEqual(got.doc.items, tx.items);
});
