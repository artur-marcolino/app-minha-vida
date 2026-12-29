// O servidor do app de verdade, com o Hermes da bancada, à mão do emulador e do programa do computador: porta 8799 (a que o plugin também usa) e, na frente dela, a 8783, que sabe cair.
//   node ferramentas/controle/servir.mjs            depois: MV_SERVIDOR=8783 ferramentas/bancada.sh usar python3 ferramentas/roteiros/novo_controle.py
//   POST /teste/cair?ms=9000 derruba a porta 8783 por esse tempo (0 levanta); GET /teste/casa/<arquivo> lê um arquivo da pasta do Hermes da bancada, sem senhas
import { createServer, request } from 'node:http';
import { readFileSync } from 'node:fs';
import { join, resolve } from 'node:path';
import { CASA, UNIDADE, ligar } from './bancada.mjs';

const c = await ligar({ porta: 8799, unidade: UNIDADE }); let volta = 0; const vivos = new Set();
const frente = createServer((q, r) => {
  const u = new URL(q.url, 'http://x');
  if (u.pathname === '/teste/cair') { volta = Date.now() + Number(u.searchParams.get('ms') || 0); if (volta > Date.now()) for (const s of vivos) if (s !== q.socket) s.destroy(); return r.end('{}'); }
  if (u.pathname.startsWith('/teste/casa/')) { const f = resolve(CASA, decodeURIComponent(u.pathname.slice(12))); if (!f.startsWith(CASA + '/') || /\.env|auth/.test(f)) { r.statusCode = 403; return r.end(); } try { return r.end(readFileSync(f)); } catch { r.statusCode = 404; return r.end(); } }
  if (Date.now() < volta) return q.socket.destroy();
  const p = request({ host: '127.0.0.1', port: 8799, path: q.url, method: q.method, headers: q.headers }, x => { r.writeHead(x.statusCode, x.headers); x.pipe(r); x.on('error', () => r.destroy()); });
  p.on('error', () => r.destroy()); r.on('close', () => p.destroy()); q.pipe(p);
});
frente.on('connection', s => { vivos.add(s); s.on('close', () => vivos.delete(s)); });
frente.listen(8783, '127.0.0.1', () => process.stdout.write('no ar em 8783\n'));
for (const s of ['SIGINT', 'SIGTERM']) process.on(s, async () => { frente.close(); await c.fechar(); process.exit(0); });
