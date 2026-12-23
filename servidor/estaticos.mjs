// Serve a pasta dist/ como o binding ASSETS da Cloudflare: mesmos tipos, ETag e cabeçalhos de public/_headers.
import { createReadStream, readFileSync } from 'node:fs';
import { stat } from 'node:fs/promises';
import { extname, join, normalize, sep } from 'node:path';
import { Readable } from 'node:stream';

const TIPO = {
  '.html': 'text/html; charset=utf-8', '.js': 'text/javascript; charset=utf-8', '.css': 'text/css; charset=utf-8',
  '.json': 'application/json', '.webmanifest': 'application/manifest+json', '.svg': 'image/svg+xml', '.png': 'image/png',
  '.webp': 'image/webp', '.jpg': 'image/jpeg', '.ico': 'image/x-icon', '.woff2': 'font/woff2', '.txt': 'text/plain; charset=utf-8',
  '.apk': 'application/vnd.android.package-archive',
};

export function lerCabecalhos(texto) {
  const regras = [];
  for (const linha of texto.split(/\r?\n/)) {
    if (!linha.trim() || linha.trim().startsWith('#')) continue;
    if (!/^\s/.test(linha)) {
      const alvo = linha.trim().split('*').map(p => p.replace(/[.+?^${}()|[\]\\]/g, '\\$&')).join('.*');
      regras.push({ re: new RegExp('^' + alvo + '$'), h: [] });
      continue;
    }
    const i = linha.indexOf(':');
    regras.at(-1)?.h.push([linha.slice(0, i).trim(), linha.slice(i + 1).trim()]);
  }
  return regras;
}

export function abrirEstaticos(pasta) {
  let regras = [];
  try { regras = lerCabecalhos(readFileSync(join(pasta, '_headers'), 'utf8')); } catch { /* build sem _headers */ }
  const base = normalize(pasta) + sep;

  async function achar(caminho) {
    const tentativas = caminho.endsWith('/') ? [caminho + 'index.html'] : [caminho, caminho + '.html'];
    for (const t of tentativas) {
      const c = normalize(join(pasta, t));
      if (!c.startsWith(base) || c.endsWith(sep + '_headers')) continue;
      const s = await stat(c).catch(() => null);
      if (s?.isFile()) return { c, s };
    }
    return null;
  }

  return {
    async fetch(req) {
      if (req.method !== 'GET' && req.method !== 'HEAD') return new Response(null, { status: 405, headers: { allow: 'GET, HEAD' } });
      const url = new URL(req.url);
      let caminho;
      try { caminho = decodeURIComponent(url.pathname); } catch { return new Response('Endereço inválido.', { status: 400 }); }
      if (caminho.includes('\0')) return new Response('Endereço inválido.', { status: 400 });
      const h = new Headers();
      for (const r of regras) if (r.re.test(url.pathname)) for (const [k, v] of r.h) h.set(k, v);
      const a = await achar(caminho);
      if (!a) { h.set('content-type', 'text/plain; charset=utf-8'); return new Response('Página não encontrada.', { status: 404, headers: h }); }
      const etag = `"${a.s.size.toString(36)}-${Math.trunc(a.s.mtimeMs).toString(36)}"`;
      h.set('etag', etag);
      if (!h.has('cache-control')) h.set('cache-control', 'public, max-age=0, must-revalidate');
      if ((req.headers.get('if-none-match') || '').split(',').some(x => x.trim().replace(/^W\//, '') === etag)) return new Response(null, { status: 304, headers: h });
      h.set('content-type', TIPO[extname(a.c).toLowerCase()] || 'application/octet-stream');
      h.set('content-length', String(a.s.size));
      return new Response(req.method === 'HEAD' ? null : Readable.toWeb(createReadStream(a.c)), { status: 200, headers: h });
    },
  };
}
