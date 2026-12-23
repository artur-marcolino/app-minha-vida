// Traz os dados da Cloudflare para o notebook. Só lê de lá.
//   node servidor/trazer.mjs banco <exportacao.sql> <pasta dados nova>     monta banco.sqlite e confere linha a linha
//   node servidor/trazer.mjs arquivos <pasta dados> <endereço do app>      baixa os anexos que faltam (AGENT_TOKEN no ambiente)
import { existsSync, mkdirSync, readFileSync, realpathSync, renameSync } from 'node:fs';
import { stat } from 'node:fs/promises';
import { join } from 'node:path';
import { DatabaseSync } from 'node:sqlite';
import { pathToFileURL } from 'node:url';
import { abrirArquivos } from './arquivos.mjs';

const tabelas = db => db.prepare("SELECT name FROM sqlite_master WHERE type = 'table' AND name NOT LIKE 'sqlite_%' AND name NOT LIKE '_cf_%' ORDER BY name").all().map(r => r.name);
const retrato = db => Object.fromEntries(tabelas(db).map(t => [t, db.prepare(`SELECT * FROM "${t}"`).all().map(r => JSON.stringify(r)).sort()]));

export function trazerBanco(sql, pasta) {
  const fim = join(pasta, 'banco.sqlite');
  if (existsSync(fim)) throw new Error('já existe um banco nesta pasta; use uma pasta nova');
  mkdirSync(pasta, { recursive: true, mode: 0o700 });
  const texto = readFileSync(sql, 'utf8');
  const ref = new DatabaseSync(':memory:');
  ref.exec(texto);
  const tmp = fim + '.parcial';
  const db = new DatabaseSync(tmp);
  db.exec('BEGIN'); db.exec(texto.replace(/^\s*(BEGIN TRANSACTION|COMMIT)\s*;\s*$/gim, '')); db.exec('COMMIT');
  const a = retrato(ref), b = retrato(db);
  if (JSON.stringify(a) !== JSON.stringify(b)) throw new Error('a cópia não bate com a exportação');
  const ok = db.prepare('PRAGMA integrity_check').get().integrity_check;
  if (ok !== 'ok') throw new Error('banco com problema: ' + ok);
  db.close(); ref.close();
  renameSync(tmp, fim);
  return Object.fromEntries(Object.entries(b).map(([k, v]) => [k, v.length]));
}

export async function trazerArquivos(pasta, endereco, token, avisar = () => {}) {
  const db = new DatabaseSync(join(pasta, 'banco.sqlite'), { readOnly: true });
  const lista = db.prepare('SELECT id, tamanho FROM hermes_arq ORDER BY criado').all();
  db.close();
  const dir = join(pasta, 'arquivos'), kv = abrirArquivos(dir), falhas = [];
  let novos = 0, prontos = 0, bytes = 0;
  const fila = [...lista];
  const baixar = async a => {
    const s = await stat(join(dir, a.id)).catch(() => null);
    if (s?.size === a.tamanho) { prontos++; bytes += a.tamanho; return; }
    for (let i = 0; i < 3; i++) {
      try {
        const r = await fetch(`${endereco}/api/agente/arquivos/${a.id}`, { headers: { authorization: 'Bearer ' + token }, signal: AbortSignal.timeout(90e3) });
        if (r.status === 404) { falhas.push([a.id, 404]); return; }
        if (!r.ok) throw new Error('HTTP ' + r.status);
        const b = await r.arrayBuffer();
        if (b.byteLength !== a.tamanho) throw new Error('tamanho diferente');
        await kv.put(a.id, b); novos++; bytes += b.byteLength;
        return;
      } catch (e) { if (i === 2) falhas.push([a.id, e.message]); else await new Promise(r => setTimeout(r, 1000 * (i + 1))); }
    }
  };
  await Promise.all(Array.from({ length: 6 }, async () => { while (fila.length) { await baixar(fila.shift()); avisar(lista.length - fila.length, lista.length); } }));
  return { total: lista.length, prontos, novos, bytes, falhas };
}

if (process.argv[1] && import.meta.url === pathToFileURL(realpathSync(process.argv[1])).href) {
  const [, , o, a, b] = process.argv;
  if (o === 'banco' && a && b) console.log(JSON.stringify(trazerBanco(a, b)));
  else if (o === 'arquivos' && a && b) {
    const r = await trazerArquivos(a, b.replace(/\/$/, ''), process.env.AGENT_TOKEN);
    console.log(JSON.stringify(r));
    if (r.falhas.length) process.exitCode = 1;
  } else { console.error('uso: trazer.mjs banco <sql> <pasta> | arquivos <pasta> <endereço>'); process.exitCode = 2; }
}
