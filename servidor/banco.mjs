// Banco do app no notebook: a interface do D1 (prepare/bind/first/all/run/batch) sobre o SQLite do Node.
// O código de src/ não muda: recebe este objeto em env.DB.
import { DatabaseSync } from 'node:sqlite';
import { readdirSync, readFileSync } from 'node:fs';
import { join } from 'node:path';

const LEITURA = /^\s*(SELECT|WITH|PRAGMA|EXPLAIN)\b/i;
const DEVOLVE = /\bRETURNING\b/i;
const valor = v => v === undefined ? null : typeof v === 'boolean' ? Number(v) : v;

export function abrirBanco(caminho) {
  const db = new DatabaseSync(caminho);
  db.exec('PRAGMA journal_mode = WAL; PRAGMA synchronous = FULL; PRAGMA busy_timeout = 5000; PRAGMA foreign_keys = ON;');
  const guardados = new Map(); // comandos já preparados
  const comando = sql => {
    let s = guardados.get(sql);
    if (!s) {
      s = db.prepare(sql);
      if (guardados.size > 400) guardados.delete(guardados.keys().next().value);
      guardados.set(sql, s);
    }
    return s;
  };
  const executar = (sql, args) => {
    const s = comando(sql);
    if (LEITURA.test(sql) || DEVOLVE.test(sql)) {
      const results = s.all(...args).map(r => ({ ...r }));
      return { success: true, results, meta: { changes: DEVOLVE.test(sql) ? results.length : 0 } };
    }
    const r = s.run(...args);
    return { success: true, results: [], meta: { changes: Number(r.changes) || 0, last_row_id: Number(r.lastInsertRowid) || 0 } };
  };
  const preparar = (sql, args = []) => ({
    bind: (...a) => preparar(sql, a.map(valor)),
    async first(coluna) {
      const r = executar(sql, args).results[0] ?? null;
      return coluna && r ? r[coluna] ?? null : r;
    },
    async all() { return executar(sql, args); },
    async run() { return executar(sql, args); },
    _agora: () => executar(sql, args),
  });
  return {
    prepare: sql => preparar(sql),
    // Tudo ou nada. É síncrono do começo ao fim, então nenhum outro pedido entra no meio.
    async batch(lista) {
      db.exec('BEGIN IMMEDIATE');
      try {
        const out = lista.map(s => s._agora());
        db.exec('COMMIT');
        return out;
      } catch (e) {
        db.exec('ROLLBACK');
        throw e;
      }
    },
    cru: db,
    fechar: () => db.close(),
  };
}

// Aplica as migrações que faltam, na mesma tabela de controle do wrangler (d1_migrations):
// um banco trazido da Cloudflare já chega sabendo quais tem.
export function migrar(banco, pasta) {
  const db = banco.cru;
  db.exec('CREATE TABLE IF NOT EXISTS d1_migrations (id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT UNIQUE, applied_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP NOT NULL)');
  const feitas = new Set(db.prepare('SELECT name FROM d1_migrations').all().map(r => r.name));
  const novas = readdirSync(pasta).filter(f => f.endsWith('.sql') && !feitas.has(f)).sort();
  for (const nome of novas) {
    db.exec('BEGIN IMMEDIATE');
    try {
      db.exec(readFileSync(join(pasta, nome), 'utf8'));
      db.prepare('INSERT INTO d1_migrations (name) VALUES (?)').run(nome);
      db.exec('COMMIT');
    } catch (e) {
      db.exec('ROLLBACK');
      throw new Error(`migração ${nome}: ${e.message}`);
    }
  }
  return novas;
}
