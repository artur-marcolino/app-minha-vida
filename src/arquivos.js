// Minha Vida · arquivos das conversas com o Hermes
//
// O dono anexa fotos e documentos pelo app; o Hermes (no computador) baixa com o token do agente.
// O Hermes manda arquivos que gerou (imagens, .md, PDF, planilhas...) e o app mostra como cartões na conversa.
// Conteúdo no disco do notebook (servidor/arquivos.mjs, com a interface do KV de antes: binding ARQUIVOS, chave = id), dados na tabela hermes_arq (migração 0006).
//
// Na mensagem, um arquivo aparece como o marcador [[arquivo:arq_xxx]] no texto; o app troca pelo cartão.
//
// Rotas do dono (sessão; as que mudam algo exigem a mesma origem, ver api() em worker.js):
//   POST   /api/hermes/conversas/:id/arquivos   corpo = bytes do arquivo; cabeçalhos content-type e x-nome (encodeURIComponent)
//   GET    /api/hermes/conversas/:id/arquivos   lista
//   GET    /api/hermes/arquivos/:arq            conteúdo (?baixar=1 força download)
//   DELETE /api/hermes/arquivos/:arq            apaga
// Rotas do computador (AGENT_TOKEN):
//   POST   /api/agente/arquivos?conversa=ID&nome=X   corpo = bytes; o Hermes manda um arquivo para a conversa
//   GET    /api/agente/arquivos?conversa=ID           lista
//   GET    /api/agente/arquivos/:arq                  conteúdo (para o Hermes ler o que o dono anexou)
//   POST   /api/agente/arquivos/:arq/transcricao      {texto}: transcrição de uma mensagem de voz (aparece embaixo do áudio)
import { HttpError } from './http.js';

export const MAX_ARQUIVO = 20 * 1024 * 1024;     // a cópia fora de casa (servidor/fora.sh) aceita até 25 MiB por arquivo
// O disco aguenta muito mais. Quem segura é a cópia fora de casa: o depósito grátis tem 1 GB, divide o lugar com o banco do dia e nunca apaga. Para subir, mude antes para onde ela vai (docs/nativo/OPERACAO.md)
const MAX_TOTAL = 900 * 1024 * 1024;
const DISCO_MINIMO = 50 * 1024 ** 3;              // o resto do notebook precisa deste espaço
const LIMITE_HORA = 80;
export const ID_ARQ = /^arq_[a-z0-9]{20}$/;
export const MARCADOR = /\[\[arquivo:(arq_[a-z0-9]{20})\]\]/g;

// extensão -> tipo. O que não estiver aqui é guardado como application/octet-stream e só baixa.
const EXT = {
  png: 'image/png', jpg: 'image/jpeg', jpeg: 'image/jpeg', gif: 'image/gif', webp: 'image/webp', avif: 'image/avif',
  svg: 'image/svg+xml', heic: 'image/heic', heif: 'image/heif', bmp: 'image/bmp',
  pdf: 'application/pdf',
  md: 'text/markdown', markdown: 'text/markdown', txt: 'text/plain', log: 'text/plain', csv: 'text/csv', tsv: 'text/tab-separated-values',
  json: 'application/json', html: 'text/html', htm: 'text/html', xml: 'text/xml', yaml: 'text/yaml', yml: 'text/yaml',
  js: 'text/javascript', mjs: 'text/javascript', ts: 'text/typescript', py: 'text/x-python', css: 'text/css', sql: 'text/x-sql',
  sh: 'text/x-shellscript', ps1: 'text/plain', bat: 'text/plain', java: 'text/plain', c: 'text/plain', cpp: 'text/plain', go: 'text/plain', rs: 'text/plain', toml: 'text/plain', ini: 'text/plain',
  docx: 'application/vnd.openxmlformats-officedocument.wordprocessingml.document',
  xlsx: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet',
  pptx: 'application/vnd.openxmlformats-officedocument.presentationml.presentation',
  zip: 'application/zip', mp3: 'audio/mpeg', m4a: 'audio/mp4', ogg: 'audio/ogg', oga: 'audio/ogg', opus: 'audio/ogg', weba: 'audio/webm', wav: 'audio/wav', mp4: 'video/mp4', webm: 'video/webm',
};
// tipos que o navegador mostra sem risco direto da nossa origem (com nosniff)
const MOSTRA = new Set(['image/png', 'image/jpeg', 'image/gif', 'image/webp', 'image/avif', 'image/bmp', 'application/pdf', 'audio/mpeg', 'audio/mp4', 'audio/ogg', 'audio/wav', 'audio/webm', 'video/mp4', 'video/webm']);
const ehTexto = t => t.startsWith('text/') || t === 'application/json';

function json(obj, status = 200) {
  return new Response(JSON.stringify(obj), {
    status,
    headers: { 'content-type': 'application/json; charset=utf-8', 'cache-control': 'no-store', 'x-content-type-options': 'nosniff' },
  });
}

export function limparNome(nome) {
  let n = String(nome ?? '').normalize('NFC').replace(/[\u0000-\u001f\u007f<>:"/\\|?*]+/g, ' ').replace(/\s+/g, ' ').trim();
  n = n.replace(/(^|\s)\.{2,}(?=\s|$)/g, ' ').replace(/^[\s.]+/, '').replace(/\s+/g, ' ').trim();
  if (n.length > 120) {
    const m = n.match(/(\.[A-Za-z0-9]{1,8})$/);
    n = n.slice(0, 120 - (m ? m[1].length : 0)) + (m ? m[1] : '');
  }
  return n || 'arquivo';
}

export function tipoDe(nome, informado) {
  const ext = (String(nome).match(/\.([A-Za-z0-9]{1,10})$/) || [])[1];
  const inf = String(informado || '').split(';')[0].trim().toLowerCase();
  // gravação de voz: .webm/.mp4 só com áudio chegam com o tipo audio/... informado pelo navegador
  if (ext && /^(webm|mp4)$/i.test(ext) && /^audio\/(webm|mp4)$/.test(inf)) return inf;
  if (ext && EXT[ext.toLowerCase()]) return EXT[ext.toLowerCase()];
  const t = String(informado || '').split(';')[0].trim().toLowerCase();
  if (Object.values(EXT).includes(t)) return t;
  return 'application/octet-stream';
}

function novoId() {
  const b = crypto.getRandomValues(new Uint8Array(20));
  const abc = 'abcdefghijklmnopqrstuvwxyz0123456789';
  return 'arq_' + Array.from(b, x => abc[x % 36]).join('');
}

const meta = a => ({ id: a.id, nome: a.nome, tipo: a.tipo, tamanho: a.tamanho, origem: a.origem, criado: a.criado, ...(a.transcricao ? { transcricao: a.transcricao } : {}) });

function kv(env) {
  if (!env.ARQUIVOS) throw new HttpError(503, 'arquivos_off', 'O armazenamento de arquivos não está configurado.');
  return env.ARQUIVOS;
}

async function lerCorpo(req) {
  const cl = Number(req.headers.get('content-length'));
  if (cl > MAX_ARQUIVO) throw new HttpError(413, 'too_large', 'Arquivo grande demais (máximo 20 MB).');
  const buf = await req.arrayBuffer();
  if (buf.byteLength > MAX_ARQUIVO) throw new HttpError(413, 'too_large', 'Arquivo grande demais (máximo 20 MB).');
  if (!buf.byteLength) throw new HttpError(400, 'bad_request', 'Arquivo vazio.');
  return buf;
}

async function guardar(env, convId, origem, nome, tipoInformado, buf) {
  const now = Date.now();
  const h = await env.DB.prepare('SELECT COUNT(*) AS n FROM hermes_arq WHERE criado > ?').bind(now - 3600e3).first();
  if ((h && h.n) >= LIMITE_HORA) throw new HttpError(429, 'rate_limited', 'Muitos arquivos em pouco tempo. Espere um pouco.');
  const s = await env.DB.prepare('SELECT COALESCE(SUM(tamanho), 0) AS t FROM hermes_arq').first();
  const livre = await env.discoLivre?.(); // só no servidor do notebook; sem resposta, não barra
  if (((s && s.t) || 0) + buf.byteLength > MAX_TOTAL || livre < DISCO_MINIMO) throw new HttpError(507, 'sem_espaco', 'O espaço dos arquivos está cheio. Apague arquivos ou conversas antigas.');
  const n = limparNome(nome);
  const a = { id: novoId(), conv_id: convId, origem, nome: n, tipo: tipoDe(n, tipoInformado), tamanho: buf.byteLength, criado: now };
  await kv(env).put(a.id, buf);
  await env.DB.prepare('INSERT INTO hermes_arq (id, conv_id, origem, nome, tipo, tamanho, criado) VALUES (?, ?, ?, ?, ?, ?, ?)')
    .bind(a.id, a.conv_id, a.origem, a.nome, a.tipo, a.tamanho, a.criado).run();
  return a;
}

async function achar(env, id) {
  if (!ID_ARQ.test(id)) throw new HttpError(400, 'bad_request', 'Arquivo inválido.');
  const a = await env.DB.prepare('SELECT id, conv_id, origem, nome, tipo, tamanho, criado FROM hermes_arq WHERE id = ?').bind(id).first();
  if (!a) throw new HttpError(404, 'not_found', 'Arquivo não encontrado.');
  return a;
}

export async function listarArquivos(env, convId) {
  const { results } = await env.DB.prepare('SELECT id, conv_id, origem, nome, tipo, tamanho, criado, transcricao FROM hermes_arq WHERE conv_id = ? ORDER BY criado LIMIT 500').bind(convId).all();
  return (results || []).map(meta);
}

// Confere que os anexos de uma mensagem existem, são da conversa e foram mandados pelo dono.
export async function anexosDaConversa(env, convId, ids) {
  if (ids == null) return [];
  if (!Array.isArray(ids) || ids.length > 10) throw new HttpError(400, 'bad_request', 'Anexos inválidos (máximo 10).');
  const out = [];
  for (const id of [...new Set(ids)]) {
    const a = await achar(env, String(id));
    if (a.conv_id !== convId || a.origem !== 'dono') throw new HttpError(400, 'bad_request', 'Anexo não pertence a esta conversa.');
    out.push(a);
  }
  return out;
}

async function apagarIds(env, ids) {
  for (const id of ids) {
    await kv(env).delete(id).catch(() => null);
    await env.DB.prepare('DELETE FROM hermes_arq WHERE id = ?').bind(id).run();
  }
}

export async function apagarDaConversa(env, convId) {
  if (!env.ARQUIVOS) return;
  const { results } = await env.DB.prepare('SELECT id FROM hermes_arq WHERE conv_id = ?').bind(convId).all();
  await apagarIds(env, (results || []).map(r => r.id));
}

// Arquivos de conversas que saíram da lista (limite de conversas guardadas)
export async function apagarOrfaos(env) {
  if (!env.ARQUIVOS) return;
  const { results } = await env.DB.prepare('SELECT id FROM hermes_arq WHERE conv_id NOT IN (SELECT id FROM hermes_conv) LIMIT 200').all();
  await apagarIds(env, (results || []).map(r => r.id));
}

function rfc5987(n) {
  return encodeURIComponent(n).replace(/['()*]/g, c => '%' + c.charCodeAt(0).toString(16).toUpperCase());
}

// Resposta com o conteúdo. Nada vindo de arquivo roda como página do app: HTML/SVG/JS vão como texto ou com
// CSP "sandbox" (sem scripts, sem acesso a cookies da origem), e o resto que o navegador não mostra vai como download.
export async function servir(env, a, baixar) {
  const obj = await kv(env).get(a.id, 'stream');
  if (!obj) throw new HttpError(404, 'not_found', 'O conteúdo do arquivo sumiu.');
  let tipo, inline;
  if (MOSTRA.has(a.tipo)) { tipo = a.tipo; inline = true; }
  else if (a.tipo === 'image/svg+xml') { tipo = a.tipo; inline = true; }
  else if (ehTexto(a.tipo)) { tipo = 'text/plain; charset=utf-8'; inline = true; }
  else { tipo = 'application/octet-stream'; inline = false; }
  if (baixar) inline = false;
  const csp = a.tipo === 'application/pdf'
    ? "default-src 'none'; img-src 'self' data:; style-src 'unsafe-inline'; object-src 'self'"
    : "default-src 'none'; img-src 'self' data:; media-src 'self'; style-src 'unsafe-inline'; sandbox";
  return new Response(obj, {
    status: 200,
    headers: {
      'content-type': tipo,
      'content-length': String(a.tamanho),
      'content-disposition': (inline ? 'inline' : 'attachment') + "; filename*=UTF-8''" + rfc5987(a.nome),
      'cache-control': 'private, max-age=86400, immutable',
      'x-content-type-options': 'nosniff',
      'content-security-policy': csp,
      'cross-origin-resource-policy': 'same-origin',
      'referrer-policy': 'no-referrer',
    },
  });
}

function nomeDoCabecalho(req) {
  const raw = req.headers.get('x-nome') || '';
  try { return decodeURIComponent(raw); } catch { return raw; }
}

/* ---------- rotas do dono (chamadas por hermesRoute, depois de conferir a conversa) ---------- */
export async function arquivosDono(req, env, url, conversa) {
  const m = req.method, p = url.pathname;
  let r = p.match(/^\/api\/hermes\/conversas\/([^/]+)\/arquivos$/);
  if (r) {
    const c = await conversa(env, r[1]);
    if (m === 'GET') return json({ arquivos: await listarArquivos(env, c.id) });
    if (m === 'POST') {
      const buf = await lerCorpo(req);
      const a = await guardar(env, c.id, 'dono', nomeDoCabecalho(req), req.headers.get('content-type'), buf);
      return json(meta(a), 201);
    }
  }
  r = p.match(/^\/api\/hermes\/arquivos\/([^/]+)$/);
  if (r) {
    const a = await achar(env, r[1]);
    if (m === 'GET') return servir(env, a, url.searchParams.get('baixar') === '1');
    if (m === 'DELETE') { await apagarIds(env, [a.id]); return json({ ok: true }); }
  }
  return null;
}

/* ---------- rotas do computador ---------- */
export async function arquivosAgente(req, env, url) {
  const m = req.method, p = url.pathname;
  if (p === '/api/agente/arquivos') {
    const convId = url.searchParams.get('conversa') || '';
    if (!/^[A-Za-z0-9_-]{6,80}$/.test(convId)) throw new HttpError(400, 'bad_request', 'Informe ?conversa=ID (o ID vem nas instruções da mensagem).');
    const c = await env.DB.prepare('SELECT id FROM hermes_conv WHERE id = ?').bind(convId).first();
    if (!c) throw new HttpError(404, 'not_found', 'Conversa do app não encontrada.');
    if (m === 'GET') return json({ arquivos: await listarArquivos(env, c.id) });
    if (m === 'POST') {
      const buf = await lerCorpo(req);
      const nome = url.searchParams.get('nome') || nomeDoCabecalho(req);
      const a = await guardar(env, c.id, 'hermes', nome, req.headers.get('content-type'), buf);
      await env.DB.prepare('UPDATE hermes_conv SET updated = ? WHERE id = ?').bind(Date.now(), c.id).run();
      return json({ ...meta(a), marcador: `[[arquivo:${a.id}]]` }, 201);
    }
  }
  const t = p.match(/^\/api\/agente\/arquivos\/([^/]+)\/transcricao$/);
  if (t && m === 'POST') {
    const a = await achar(env, t[1]);
    if (!a.tipo.startsWith('audio/')) throw new HttpError(400, 'bad_request', 'Só arquivos de áudio têm transcrição.');
    let b = {};
    try { b = JSON.parse(await req.text()); } catch { b = {}; }
    const texto = String(b.texto ?? '').trim().slice(0, 20000);
    if (!texto) throw new HttpError(400, 'bad_request', 'Transcrição vazia.');
    await env.DB.prepare('UPDATE hermes_arq SET transcricao = ? WHERE id = ?').bind(texto, a.id).run();
    // conversa começada por voz ganha o título do que foi dito
    const titulo = texto.replace(/\s+/g, ' ').slice(0, 24).trim();
    await env.DB.prepare("UPDATE hermes_conv SET title = ? WHERE id = ? AND title = 'Mensagem de voz'").bind(titulo, a.conv_id).run();
    return json({ ok: true });
  }
  const r = p.match(/^\/api\/agente\/arquivos\/([^/]+)$/);
  if (r && m === 'GET') {
    const a = await achar(env, r[1]);
    const res = await servir(env, a, true);
    res.headers.set('x-nome', encodeURIComponent(a.nome));
    res.headers.set('x-tipo', a.tipo);
    return res;
  }
  return null;
}
