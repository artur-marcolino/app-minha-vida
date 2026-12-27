// Cópia de segurança do app no notebook, com o servidor ligado: banco conferido + anexos e imagens de notas novos.
//   node servidor/copia.mjs <pasta de backups> [quantas manter]
import { copyFileSync, existsSync, mkdirSync, readdirSync, realpathSync, renameSync, rmSync, statSync } from 'node:fs';
import { homedir } from 'node:os';
import { join } from 'node:path';
import { DatabaseSync } from 'node:sqlite';
import { pathToFileURL } from 'node:url';

export function copiar(dados, destino, manter = 14, agora = new Date()) {
  mkdirSync(join(destino, 'app-arquivos'), { recursive: true, mode: 0o700 });
  const p = n => String(n).padStart(2, '0');
  const nome = `app-banco-${agora.getFullYear()}${p(agora.getMonth() + 1)}${p(agora.getDate())}-${p(agora.getHours())}${p(agora.getMinutes())}.sqlite`;
  const tmp = join(destino, '.' + nome + '.parcial');
  rmSync(tmp, { force: true });
  const db = new DatabaseSync(join(dados, 'banco.sqlite'), { readOnly: true });
  db.prepare('VACUUM INTO ?').run(tmp); // retrato consistente, mesmo com o app gravando
  db.close();
  const c = new DatabaseSync(tmp, { readOnly: true });
  const ok = c.prepare('PRAGMA integrity_check').get().integrity_check, docs = c.prepare('SELECT count(*) n FROM docs').get().n;
  const tabelas = ['hermes_arq', 'nota_img'].filter(t => c.prepare("SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = ?").get(t)); // o banco pode ser de antes das imagens das notas
  const anexos = tabelas.flatMap(t => c.prepare(`SELECT id, tamanho FROM ${t}`).all());
  c.close();
  if (ok !== 'ok' || !docs) { rmSync(tmp, { force: true }); throw new Error('a cópia do banco não passou no teste'); }
  renameSync(tmp, join(destino, nome));
  // Anexo nunca muda depois de gravado: copia só os que faltam. Os apagados no app continuam na cópia.
  let novos = 0; const faltam = [];
  for (const a of anexos) {
    const de = join(dados, 'arquivos', a.id), para = join(destino, 'app-arquivos', a.id);
    if (!existsSync(de)) { faltam.push(a.id); continue; }
    if (existsSync(para) && statSync(para).size === a.tamanho) continue;
    copyFileSync(de, para + '.parcial'); renameSync(para + '.parcial', para); novos++;
  }
  const velhos = readdirSync(destino).filter(f => /^app-banco-\d{8}-\d{4}\.sqlite$/.test(f)).sort().reverse().slice(manter);
  for (const f of velhos) rmSync(join(destino, f));
  return { banco: nome, docs, anexos: anexos.length, novos, faltam, apagados: velhos.length };
}

if (process.argv[1] && import.meta.url === pathToFileURL(realpathSync(process.argv[1])).href) {
  const r = copiar(process.env.MV_DADOS || join(homedir(), 'servidor/minha-vida/dados'), process.argv[2], Number(process.argv[3]) || 14);
  console.log(JSON.stringify(r));
  if (r.faltam.length) process.exitCode = 1;
}
