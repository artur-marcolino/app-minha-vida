// Arquivos das conversas numa pasta do notebook, com a interface do KV que src/arquivos.js usa (put, get, delete).
import { mkdirSync, createReadStream } from 'node:fs';
import { open, readFile, rename, rm, stat } from 'node:fs/promises';
import { join } from 'node:path';
import { Readable } from 'node:stream';

const CHAVE = /^[A-Za-z0-9_-]{1,200}$/; // sem ponto nem barra: a chave nunca sai da pasta

export function abrirArquivos(pasta) {
  mkdirSync(pasta, { recursive: true, mode: 0o700 });
  const onde = k => {
    if (!CHAVE.test(String(k))) throw new Error('chave de arquivo inválida');
    return join(pasta, k);
  };
  return {
    // Grava ao lado e troca de nome só depois de estar no disco: queda de luz não deixa arquivo pela metade.
    async put(k, dados) {
      const fim = onde(k), tmp = join(pasta, `.${k}.${process.pid}.${Date.now()}.parcial`);
      const bytes = typeof dados === 'string' ? Buffer.from(dados) : dados instanceof ArrayBuffer ? Buffer.from(dados) : dados;
      const f = await open(tmp, 'w', 0o600);
      try { await f.writeFile(bytes); await f.sync(); } finally { await f.close(); }
      await rename(tmp, fim);
    },
    async get(k, tipo = 'text') {
      const c = onde(k);
      try {
        if (tipo === 'stream') { await stat(c); return Readable.toWeb(createReadStream(c)); }
        const b = await readFile(c);
        if (tipo === 'arrayBuffer') return b.buffer.slice(b.byteOffset, b.byteOffset + b.byteLength);
        return tipo === 'json' ? JSON.parse(b.toString('utf8')) : b.toString('utf8');
      } catch (e) {
        if (e.code === 'ENOENT') return null;
        throw e;
      }
    },
    async delete(k) { await rm(onde(k), { force: true }); },
  };
}
