// Minha Vida · camada de persistência no D1.
// Módulos pequenos ficam inteiros em `docs(mod, data, at, rev)`.
// Os três módulos que crescem sem limite (`tx`, `cards`, `hist`) moram linha a linha em `tx_items`,
// `card_items` e `hist_items`, mantendo `docs.rev` como versão autoritativa para OCC e sincronização delta.
// Migração segura: documentos antigos ainda guardados inteiros em `docs.data` são lidos normalmente e
// migrados de forma atômica para as tabelas próprias na primeira gravação (sem perder dados nem exigir parada).
import { SPLIT_MOD_SET } from './shared/mods.ts';

const SPLIT_SPEC = {
  tx: {
    table: 'tx_items',
    cols: ['id', 'date', 'imp', 'data'],
    chunk: 20, // 20 × 4 = 80 parâmetros (limite do D1: 100 por comando)
    row: (item, raw) => [String(item.id), String(item.date || ''), item.imp ? String(item.imp) : null, raw],
  },
  cards: {
    table: 'card_items',
    cols: ['id', 'deck', 'data'],
    chunk: 30, // 30 × 3 = 90 parâmetros
    row: (item, raw) => [String(item.id), String(item.deck || ''), raw],
  },
  hist: {
    table: 'hist_items',
    cols: ['id', 'data'],
    chunk: 45, // 45 × 2 = 90 parâmetros
    row: (item, raw) => [String(item.id), raw],
  },
};

const tableCache = new WeakMap();

async function hasSplitTable(db, mod) {
  const spec = SPLIT_SPEC[mod];
  if (!spec) return false;
  let known = tableCache.get(db);
  if (!known) { known = new Map(); tableCache.set(db, known); }
  if (known.has(spec.table)) return known.get(spec.table);
  try {
    const r = await db.prepare("SELECT name FROM sqlite_master WHERE type = 'table' AND name = ?").bind(spec.table).first();
    const ok = !!(r && r.name === spec.table);
    known.set(spec.table, ok);
    return ok;
  } catch {
    known.set(spec.table, false);
    return false;
  }
}

function parseJsonSafe(s) {
  try { return s ? JSON.parse(s) : null; } catch { return null; }
}

function makeMarker(obj, count, at) {
  const out = { _split: 1, n: count, at };
  for (const [k, v] of Object.entries(obj || {})) {
    if (k !== 'items' && k !== 'at' && k !== '_split' && k !== 'n') out[k] = v;
  }
  return JSON.stringify(out);
}

async function hydrateRow(db, mod, row) {
  if (!row) return null;
  const parsed = parseJsonSafe(row.data);
  if (!parsed || typeof parsed !== 'object') return null;
  if (parsed._split !== 1 || !SPLIT_SPEC[mod]) return parsed;
  const spec = SPLIT_SPEC[mod];
  const { results } = await db.prepare(`SELECT data FROM ${spec.table} ORDER BY rowid`).all();
  const items = [];
  for (const r of results || []) {
    const it = parseJsonSafe(r.data);
    if (it != null) items.push(it);
  }
  const out = { items, at: row.at || parsed.at || 0 };
  for (const [k, v] of Object.entries(parsed)) {
    if (k !== '_split' && k !== 'n' && k !== 'items' && k !== 'at') out[k] = v;
  }
  return out;
}

export function isSplitMod(mod) {
  return SPLIT_MOD_SET.has(mod);
}

export async function readDoc(env, mod) {
  const row = await env.DB.prepare('SELECT data, rev FROM docs WHERE mod = ?').bind(mod).first();
  if (!row) return null;
  const doc = await hydrateRow(env.DB, mod, row);
  return { doc, rev: row.rev, at: doc?.at || 0 };
}

export async function readDocsDelta(env, have = {}) {
  const { results: rows } = await env.DB.prepare('SELECT mod, rev FROM docs').all();
  const revs = {}, need = [], same = [];
  for (const r of rows || []) {
    revs[r.mod] = r.rev;
    (have[r.mod] === r.rev ? same : need).push(r.mod);
  }
  const docs = {};
  if (need.length) {
    const { results } = await env.DB.prepare(`SELECT mod, data, rev FROM docs WHERE mod IN (${need.map(() => '?').join(',')})`).bind(...need).all();
    await Promise.all((results || []).map(async r => {
      const doc = await hydrateRow(env.DB, r.mod, r);
      if (doc != null) { docs[r.mod] = doc; revs[r.mod] = r.rev; }
    }));
  }
  return { docs, revs, same };
}

function buildUpsertStmts(db, spec, upserts) {
  const stmts = [];
  const cols = spec.cols.join(', ');
  const ph = '(' + spec.cols.map(() => '?').join(', ') + ')';
  const upd = spec.cols.slice(1).map(c => `${c} = excluded.${c}`).join(', ');
  for (let i = 0; i < upserts.length; i += spec.chunk) {
    const slice = upserts.slice(i, i + spec.chunk);
    const sql = `INSERT INTO ${spec.table} (${cols}) VALUES ${slice.map(() => ph).join(', ')} ON CONFLICT(id) DO UPDATE SET ${upd}`;
    const binds = [];
    for (const [item, raw] of slice) binds.push(...spec.row(item, raw));
    stmts.push(db.prepare(sql).bind(...binds));
  }
  return stmts;
}

function buildDeleteStmts(db, table, ids) {
  const stmts = [];
  const CHUNK = 90;
  for (let i = 0; i < ids.length; i += CHUNK) {
    const slice = ids.slice(i, i + CHUNK);
    stmts.push(db.prepare(`DELETE FROM ${table} WHERE id IN (${slice.map(() => '?').join(',')})`).bind(...slice));
  }
  return stmts;
}

// Grava um módulo normalizado (tx, cards, hist) por diferença de itens, com trava curta em `kv`
// e confirmação atômica de `docs.rev` + itens + soltura da trava.
async function writeSplitDoc(env, mod, obj, at, baseRev) {
  const db = env.DB;
  const spec = SPLIT_SPEC[mod];
  const lockKey = 'mlock:' + mod;
  const lockId = crypto.randomUUID().slice(0, 12);
  let locked = false;
  for (let attempt = 0; attempt < 10; attempt++) {
    const now = Date.now();
    const r = await db.prepare('INSERT INTO kv (k, v, at) VALUES (?, ?, ?) ON CONFLICT(k) DO UPDATE SET v = excluded.v, at = excluded.at WHERE kv.at < ?')
      .bind(lockKey, lockId, now, now - 30e3).run();
    if (r.meta.changes) { locked = true; break; }
    await new Promise(res => setTimeout(res, 25 + attempt * 20));
  }
  if (!locked) {
    const cur = await readDoc(env, mod);
    return { conflict: true, doc: cur ? cur.doc : null, rev: cur ? cur.rev : 0 };
  }

  let released = false;
  try {
    const row = await db.prepare('SELECT data, rev FROM docs WHERE mod = ?').bind(mod).first();
    const curRev = row ? row.rev : 0;
    if (baseRev != null) {
      const base = Number(baseRev) || 0;
      if ((base > 0 && curRev !== base) || (base === 0 && row)) {
        const doc = row ? await hydrateRow(db, mod, row) : null;
        return { conflict: true, doc, rev: curRev };
      }
    }

    const rawItems = Array.isArray(obj.items) ? obj.items : [];
    const seen = new Map();
    for (const it of rawItems) {
      if (!it || typeof it !== 'object') continue;
      const id = it.id != null && String(it.id) !== '' ? String(it.id) : null;
      if (!id) continue;
      seen.set(id, [it, JSON.stringify(it)]);
    }

    const { results: existingRows } = await db.prepare(`SELECT id, data FROM ${spec.table}`).all();
    const curMap = new Map((existingRows || []).map(r => [String(r.id), r.data]));

    const upserts = [];
    for (const [id, pair] of seen) {
      if (curMap.get(id) !== pair[1]) upserts.push(pair);
    }
    const deletes = [];
    for (const id of curMap.keys()) {
      if (!seen.has(id)) deletes.push(id);
    }

    const nextRev = curRev + 1;
    const marker = makeMarker(obj, seen.size, at);
    const docsStmt = row
      ? db.prepare('UPDATE docs SET data = ?, at = ?, rev = ? WHERE mod = ? AND rev = ?').bind(marker, at, nextRev, mod, curRev)
      : db.prepare('INSERT INTO docs (mod, data, at, rev) VALUES (?, ?, ?, 1)').bind(mod, marker, at);
    const unlockStmt = db.prepare('DELETE FROM kv WHERE k = ? AND v = ?').bind(lockKey, lockId);

    const allDiffStmts = [
      ...buildUpsertStmts(db, spec, upserts),
      ...buildDeleteStmts(db, spec.table, deletes),
    ];

    // Se houver muitos comandos (ex.: primeira migração ou restauração de backup grande),
    // grava em lotes de até 50 comandos antes de atualizar o cabeçalho `docs` no lote final atômico.
    const BATCH_MAX = 50;
    for (let i = 0; i < allDiffStmts.length; i += BATCH_MAX) {
      const slice = allDiffStmts.slice(i, i + BATCH_MAX);
      const isLast = i + BATCH_MAX >= allDiffStmts.length;
      if (isLast) {
        await db.batch([...slice, docsStmt, unlockStmt]);
        released = true;
      } else {
        await db.batch(slice);
      }
    }
    if (!released) {
      await db.batch([docsStmt, unlockStmt]);
      released = true;
    }

    return { ok: true, at, rev: nextRev };
  } finally {
    if (!released) {
      await db.prepare('DELETE FROM kv WHERE k = ? AND v = ?').bind(lockKey, lockId).run().catch(() => {});
    }
  }
}

// Gravação direta (usada por PUT /api/docs/:mod).
export async function putDoc(env, mod, obj, bodyStr, baseHdr) {
  const at = Number(obj.at) || Date.now();
  if (SPLIT_SPEC[mod] && await hasSplitTable(env.DB, mod)) {
    return writeSplitDoc(env, mod, obj, at, baseHdr);
  }
  if (baseHdr == null) {
    const r = await env.DB.prepare('INSERT INTO docs (mod, data, at, rev) VALUES (?, ?, ?, 1) ON CONFLICT(mod) DO UPDATE SET data = excluded.data, at = excluded.at, rev = docs.rev + 1 RETURNING rev')
      .bind(mod, bodyStr, at).first();
    return { ok: true, at, rev: r?.rev ?? null };
  }
  const base = Number(baseHdr) || 0;
  const r = base > 0
    ? await env.DB.prepare('UPDATE docs SET data = ?, at = ?, rev = rev + 1 WHERE mod = ? AND rev = ? RETURNING rev').bind(bodyStr, at, mod, base).first()
    : await env.DB.prepare('INSERT INTO docs (mod, data, at, rev) VALUES (?, ?, ?, 1) ON CONFLICT(mod) DO NOTHING RETURNING rev').bind(mod, bodyStr, at).first();
  if (r) return { ok: true, at, rev: r.rev };
  const cur = await readDoc(env, mod);
  return { conflict: true, doc: cur ? cur.doc : null, rev: cur ? cur.rev : 0 };
}

// Gravação compare-and-swap usada pelo servidor (syncBank, syncZzz, gacha).
export async function casDoc(env, mod, mutate) {
  const useSplit = SPLIT_SPEC[mod] && await hasSplitTable(env.DB, mod);
  for (let i = 0; i < 6; i++) {
    const row = await env.DB.prepare('SELECT data, rev FROM docs WHERE mod = ?').bind(mod).first();
    const cur = row ? await hydrateRow(env.DB, mod, row) : null;
    const next = mutate(cur && typeof cur === 'object' ? cur : null);
    if (!next) return { data: cur, rev: row ? row.rev : 0, changed: false };
    const now = Date.now();
    if (useSplit) {
      const r = await writeSplitDoc(env, mod, next, Number(next.at) || now, row ? row.rev : 0);
      if (r.ok) return { data: next, rev: r.rev, changed: true };
      continue;
    }
    const body = JSON.stringify(next);
    const r = row
      ? await env.DB.prepare('UPDATE docs SET data = ?, at = ?, rev = rev + 1 WHERE mod = ? AND rev = ?').bind(body, now, mod, row.rev).run()
      : await env.DB.prepare('INSERT INTO docs (mod, data, at, rev) VALUES (?, ?, ?, 1) ON CONFLICT(mod) DO NOTHING').bind(mod, body, now).run();
    if (r.meta.changes) return { data: next, rev: row ? row.rev + 1 : 1, changed: true };
  }
  throw new Error('Não consegui gravar ' + mod + ' (muitas edições ao mesmo tempo).');
}
