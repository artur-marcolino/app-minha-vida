// Minha Vida · arquivos e visualizador de artefatos do Hermes.
import { $, esc } from './base.js';
import { safeBack, toast } from './dialogos.js';
import { renderMarkdown } from './markdown.js';

export const MAX_ARQUIVO = 20 * 1024 * 1024;
export const MAX_ANEXOS = 10;
const MAX_PREVIEW_BYTES = 2 * 1024 * 1024;
const MAX_CSV_ROWS = 1000;
const RESIZE_MIN_BYTES = 2.5 * 1024 * 1024;
const RESIZE_TRIGGER_DIM = 2560;
const RESIZE_MAX_DIM = 2048;

const DISPLAY_IMG = new Set([
  'image/png', 'image/jpeg', 'image/gif', 'image/webp', 'image/avif', 'image/bmp', 'image/svg+xml',
]);
const RESIZABLE_IMG = new Set(['image/jpeg', 'image/png', 'image/webp']);

const CODE_TYPES = new Set([
  'application/json', 'text/html', 'text/xml', 'text/yaml',
  'text/javascript', 'text/typescript', 'text/x-python', 'text/css',
  'text/x-sql', 'text/x-shellscript',
]);

const TYPE_LABELS = {
  'image/png': 'PNG',
  'image/jpeg': 'JPEG',
  'image/gif': 'GIF',
  'image/webp': 'WebP',
  'image/avif': 'AVIF',
  'image/bmp': 'BMP',
  'image/svg+xml': 'SVG',
  'image/heic': 'HEIC',
  'image/heif': 'HEIF',
  'application/pdf': 'PDF',
  'text/markdown': 'Markdown',
  'text/plain': 'Texto',
  'text/csv': 'CSV',
  'text/tab-separated-values': 'TSV',
  'application/json': 'JSON',
  'text/html': 'HTML',
  'text/xml': 'XML',
  'text/yaml': 'YAML',
  'text/javascript': 'JavaScript',
  'text/typescript': 'TypeScript',
  'text/x-python': 'Python',
  'text/css': 'CSS',
  'text/x-sql': 'SQL',
  'text/x-shellscript': 'Shell',
  'application/vnd.openxmlformats-officedocument.wordprocessingml.document': 'Word',
  'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet': 'Excel',
  'application/vnd.openxmlformats-officedocument.presentationml.presentation': 'PowerPoint',
  'application/zip': 'ZIP',
  'audio/mpeg': 'MP3',
  'audio/mp4': 'M4A',
  'audio/ogg': 'OGG',
  'audio/wav': 'WAV',
  'audio/webm': 'Áudio',
  'video/mp4': 'MP4',
  'video/webm': 'WebM',
};

const SVG_PATHS = {
  clip: '<path d="M21 11.5l-8.8 8.8a5 5 0 0 1-7.1-7.1l9.2-9.2a3.3 3.3 0 0 1 4.7 4.7l-9.2 9.2a1.7 1.7 0 0 1-2.4-2.4l8.1-8.1"/>',
  files: '<path d="M3.5 7.5A2.5 2.5 0 0 1 6 5h4l2 2.5h6A2.5 2.5 0 0 1 20.5 10v7.5A2.5 2.5 0 0 1 18 20H6a2.5 2.5 0 0 1-2.5-2.5z"/>',
  download: '<path d="M12 4v11M7.5 11L12 15.5 16.5 11M5 19.5h14"/>',
  share: '<path d="M12 15V4M8 8l4-4 4 4"/><path d="M5 12.5V18a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2v-5.5"/>',
  copy: '<rect x="9" y="9" width="11" height="11" rx="2"/><path d="M5 15H4a1.5 1.5 0 0 1-1.5-1.5v-9A1.5 1.5 0 0 1 4 3h9a1.5 1.5 0 0 1 1.5 1.5V5"/>',
  wrap: '<path d="M4 6h16M4 12h12a3 3 0 0 1 0 6h-4M14 15.5L11.5 18 14 20.5M4 18h4"/>',
  zoom: '<circle cx="11" cy="11" r="6.5"/><path d="M20 20l-4-4M11 8v6M8 11h6"/>',
  zoomout: '<circle cx="11" cy="11" r="6.5"/><path d="M20 20l-4-4M8 11h6"/>',
  external: '<path d="M14 4h6v6M10 14L20 4M18 13.5V18a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2h4.5"/>',
  x: '<path d="M6 6l12 12M18 6L6 18"/>',
  left: '<path d="M14.5 6l-6 6 6 6"/>',
  doc: '<path d="M6.5 3.5h7.5L18 7.5v13h-11.5z"/><path d="M14 3.5V8h4M9.5 12h5M9.5 15.5h5"/>',
  code: '<path d="M8.5 8.5L4 12l4.5 3.5M15.5 8.5L20 12l-4.5 3.5M13.2 6.5l-2.4 11"/>',
  sheet: '<rect x="3.5" y="4.5" width="17" height="15" rx="2"/><path d="M3.5 9.5h17M3.5 14.5h17M9.5 9.5v10"/>',
  pdf: '<path d="M6.5 3.5h7.5L18 7.5v13h-11.5z"/><path d="M14 3.5V8h4M9.5 14h2.2a1.8 1.8 0 0 0 0-3.6H9.5V17"/>',
  audio: '<path d="M9.5 17.5V7l9-2v10.5"/><circle cx="7" cy="17.5" r="2.5"/><circle cx="16" cy="15.5" r="2.5"/>',
  video: '<rect x="3.5" y="5.5" width="17" height="13" rx="2.5"/><path d="M10 9.5l5 2.5-5 2.5z"/>',
  zip: '<path d="M6.5 3.5h11v17h-11z"/><path d="M12 6.5h.01M12 9.5h.01M12 12.5h.01M10.5 15.5h3v2h-3z"/>',
  img: '<rect x="3.5" y="4.5" width="17" height="15" rx="2.5"/><circle cx="9" cy="9.5" r="1.5"/><path d="M20.5 16l-4.8-4.8-4.2 4.2-2.2-2.2-5.8 5.8"/>',
  file: '<path d="M6.5 3.5h7.5L18 7.5v13h-11.5z"/><path d="M14 3.5V8h4"/>',
  down: '<path d="M6 9.5l6 6 6-6"/>',
  arrowdown: '<path d="M12 5v14M6.5 13.5L12 19l5.5-5.5"/>',
  sliders: '<path d="M4 7h9M17 7h3M4 17h3M11 17h9"/><circle cx="15" cy="7" r="2"/><circle cx="9" cy="17" r="2"/>',
  trash: '<path d="M4.5 7h15M9.5 7V5a1.5 1.5 0 0 1 1.5-1.5h2A1.5 1.5 0 0 1 14.5 5v2M7 7l.8 12a2 2 0 0 0 2 1.8h4.4a2 2 0 0 0 2-1.8L17 7"/>',
  check: '<path d="M5 12.5l4.5 4.5L19 7.5"/>',
};

export function hmSvg(name, cls = '') {
  return `<svg viewBox="0 0 24 24" class="${cls}" aria-hidden="true">${SVG_PATHS[name] || SVG_PATHS.file}</svg>`;
}

export function isDisplayImage(tipo) {
  return DISPLAY_IMG.has(String(tipo || '').toLowerCase());
}

export function isTextKind(tipo) {
  const t = String(tipo || '').toLowerCase();
  return t.startsWith('text/') || t === 'application/json';
}

export function fileIconKind(tipo, nome) {
  const t = String(tipo || '').toLowerCase();
  const n = String(nome || '').toLowerCase();
  if (DISPLAY_IMG.has(t) || t === 'image/heic' || t === 'image/heif') return 'img';
  if (t === 'application/pdf') return 'pdf';
  if (t === 'text/csv' || t === 'text/tab-separated-values' || t.includes('spreadsheetml')) return 'sheet';
  if (t === 'text/markdown' || t === 'text/plain' || t.includes('wordprocessingml') || t.includes('presentationml')) return 'doc';
  if (CODE_TYPES.has(t)) return 'code';
  if (t.startsWith('audio/')) return 'audio';
  if (t.startsWith('video/')) return 'video';
  if (t === 'application/zip' || n.endsWith('.zip')) return 'zip';
  return 'file';
}

export function fileTypeLabel(tipo, nome) {
  const t = String(tipo || '').toLowerCase();
  if (TYPE_LABELS[t]) return TYPE_LABELS[t];
  if (t.startsWith('audio/')) return 'Áudio';
  if (t.startsWith('video/')) return 'Vídeo';
  if (t.startsWith('image/')) return 'Imagem';
  if (t.startsWith('text/')) return 'Texto';
  const ext = (String(nome || '').match(/\.([A-Za-z0-9]{1,8})$/) || [])[1];
  return ext ? ext.toUpperCase() : 'Arquivo';
}

export function fmtBytes(n) {
  const v = Number(n) || 0;
  if (v < 1024) return `${v} B`;
  if (v < 1024 * 1024) return `${Math.round(v / 1024)} KB`;
  return `${(v / (1024 * 1024)).toFixed(1).replace('.', ',')} MB`;
}

export function fileUrl(id, baixar = false) {
  return `/api/hermes/arquivos/${encodeURIComponent(id)}${baixar ? '?baixar=1' : ''}`;
}

/* ---------- parser de CSV/TSV respeitando aspas (RFC 4180) ---------- */
export function parseDelimited(text, isTsv) {
  const clean = String(text || '').replace(/^\uFEFF/, '');
  let sep = isTsv ? '\t' : ',';
  if (!isTsv) {
    // detecta ';' quando for claramente o separador do cabeçalho (comum no Brasil)
    const nl = clean.indexOf('\n');
    const first = nl >= 0 ? clean.slice(0, nl) : clean;
    let commas = 0, semis = 0, q = false;
    for (let i = 0; i < first.length; i++) {
      const ch = first[i];
      if (ch === '"') q = !q;
      else if (!q && ch === ',') commas++;
      else if (!q && ch === ';') semis++;
    }
    if (semis > commas) sep = ';';
  }

  const rows = [];
  let row = [];
  let cell = '';
  let inQ = false;
  let totalRows = 0;
  let truncated = false;
  const maxStored = MAX_CSV_ROWS + 1; // cabeçalho + 1000 linhas

  for (let i = 0; i < clean.length; i++) {
    const ch = clean[i];
    if (inQ) {
      if (ch === '"') {
        if (clean[i + 1] === '"') { cell += '"'; i++; }
        else inQ = false;
      } else {
        cell += ch;
      }
      continue;
    }
    if (ch === '"') { inQ = true; continue; }
    if (ch === sep) { row.push(cell); cell = ''; continue; }
    if (ch === '\r' || ch === '\n') {
      if (ch === '\r' && clean[i + 1] === '\n') i++;
      row.push(cell);
      cell = '';
      if (row.length > 1 || row[0] !== '') {
        totalRows++;
        if (rows.length < maxStored) rows.push(row);
        else truncated = true;
      }
      row = [];
      continue;
    }
    cell += ch;
  }
  if (cell !== '' || row.length) {
    row.push(cell);
    totalRows++;
    if (rows.length < maxStored) rows.push(row);
    else truncated = true;
  }

  const header = rows[0] || [];
  const body = rows.slice(1);
  return { header, body, totalDataRows: Math.max(0, totalRows - 1), truncated };
}

/* ---------- redução de fotos grandes antes de subir ---------- */
function renameToJpg(nome) {
  const s = String(nome || 'foto').trim() || 'foto';
  if (/\.[A-Za-z0-9]{1,8}$/.test(s)) return s.replace(/\.[A-Za-z0-9]{1,8}$/, '.jpg');
  return s + '.jpg';
}

export async function prepareUploadFile(file) {
  const origName = file.name || 'arquivo';
  const origType = file.type || 'application/octet-stream';
  if (!RESIZABLE_IMG.has(origType.toLowerCase()) || typeof createImageBitmap !== 'function') {
    return { blob: file, nome: origName, tipo: origType };
  }
  let bmp = null;
  try {
    bmp = await createImageBitmap(file);
    const w = bmp.width, h = bmp.height;
    const bigDim = w > RESIZE_TRIGGER_DIM || h > RESIZE_TRIGGER_DIM;
    const bigBytes = file.size > RESIZE_MIN_BYTES;
    if (!bigDim && !bigBytes) {
      bmp.close();
      return { blob: file, nome: origName, tipo: origType };
    }
    const scale = Math.min(1, RESIZE_MAX_DIM / Math.max(w, h));
    const tw = Math.max(1, Math.round(w * scale));
    const th = Math.max(1, Math.round(h * scale));
    let outBlob = null;
    if (typeof OffscreenCanvas !== 'undefined') {
      const c = new OffscreenCanvas(tw, th);
      const ctx = c.getContext('2d');
      if (ctx) {
        ctx.drawImage(bmp, 0, 0, tw, th);
        outBlob = await c.convertToBlob({ type: 'image/jpeg', quality: 0.85 });
      }
    } else {
      const c = document.createElement('canvas');
      c.width = tw;
      c.height = th;
      const ctx = c.getContext('2d');
      if (ctx) {
        ctx.drawImage(bmp, 0, 0, tw, th);
        outBlob = await new Promise(res => c.toBlob(res, 'image/jpeg', 0.85));
      }
    }
    bmp.close();
    bmp = null;
    if (outBlob && outBlob.size > 0 && (bigDim || outBlob.size < file.size)) {
      return { blob: outBlob, nome: renameToJpg(origName), tipo: 'image/jpeg' };
    }
    return { blob: file, nome: origName, tipo: origType };
  } catch {
    if (bmp) try { bmp.close(); } catch {}
    return { blob: file, nome: origName, tipo: origType };
  }
}

/* ---------- upload cru com progresso via XMLHttpRequest ---------- */
export function uploadFileXHR(convId, blob, nome, tipo, onProgress) {
  let xhr;
  const promise = new Promise((resolve, reject) => {
    xhr = new XMLHttpRequest();
    xhr.open('POST', `/api/hermes/conversas/${encodeURIComponent(convId)}/arquivos`);
    xhr.withCredentials = true;
    xhr.setRequestHeader('content-type', tipo || 'application/octet-stream');
    xhr.setRequestHeader('x-nome', encodeURIComponent(nome || 'arquivo'));
    xhr.upload.addEventListener('progress', e => {
      if (e.lengthComputable && typeof onProgress === 'function') {
        onProgress(Math.min(99, Math.round((e.loaded / e.total) * 100)));
      }
    });
    xhr.addEventListener('load', () => {
      let j = null;
      try { j = JSON.parse(xhr.responseText || 'null'); } catch {}
      if (xhr.status >= 200 && xhr.status < 300 && j && j.id) {
        if (typeof onProgress === 'function') onProgress(100);
        resolve(j);
      } else {
        const msg = (j && j.error && j.error.message)
          || (xhr.status === 413 ? 'Arquivo grande demais (máximo 20 MB).'
            : xhr.status === 429 ? 'Muitos arquivos em pouco tempo. Espere um pouco.'
            : xhr.status === 507 ? 'Espaço de arquivos cheio.'
            : `Não consegui enviar (${xhr.status}).`);
        const err = new Error(msg);
        err.status = xhr.status;
        reject(err);
      }
    });
    xhr.addEventListener('error', () => reject(new Error('Sem conexão ao enviar o arquivo.')));
    xhr.addEventListener('abort', () => {
      const e = new Error('Envio cancelado.');
      e.aborted = true;
      reject(e);
    });
    xhr.send(blob);
  });
  return { promise, abort: () => { try { xhr && xhr.abort(); } catch {} } };
}

/* ---------- leitura de texto com limite de 2 MB ---------- */
async function fetchTextLimited(url, signal) {
  const res = await fetch(url, { credentials: 'same-origin', signal });
  if (res.status === 404) {
    const e = new Error('Este arquivo não existe mais.');
    e.status = 404;
    throw e;
  }
  if (!res.ok) {
    const e = new Error(`Não consegui abrir o arquivo (${res.status}).`);
    e.status = res.status;
    throw e;
  }
  if (!res.body || typeof res.body.getReader !== 'function') {
    const buf = await res.arrayBuffer();
    const truncated = buf.byteLength > MAX_PREVIEW_BYTES;
    const slice = truncated ? buf.slice(0, MAX_PREVIEW_BYTES) : buf;
    return { text: new TextDecoder('utf-8').decode(slice), truncated };
  }
  const reader = res.body.getReader();
  const chunks = [];
  let total = 0;
  let truncated = false;
  while (true) {
    const { done, value } = await reader.read();
    if (done) break;
    if (!value) continue;
    if (total + value.byteLength > MAX_PREVIEW_BYTES) {
      const keep = MAX_PREVIEW_BYTES - total;
      if (keep > 0) chunks.push(value.subarray(0, keep));
      truncated = true;
      try { await reader.cancel(); } catch {}
      break;
    }
    chunks.push(value);
    total += value.byteLength;
  }
  const merged = new Uint8Array(chunks.reduce((s, c) => s + c.byteLength, 0));
  let off = 0;
  for (const c of chunks) { merged.set(c, off); off += c.byteLength; }
  return { text: new TextDecoder('utf-8').decode(merged), truncated };
}

/* ---------- compartilhamento nativo (Web Share com arquivos) ---------- */
function canShareFile(meta) {
  try {
    if (typeof navigator === 'undefined' || typeof navigator.share !== 'function' || typeof navigator.canShare !== 'function') {
      return false;
    }
    const probe = new File(['x'], meta.nome || 'arquivo', { type: meta.tipo || 'application/octet-stream' });
    return navigator.canShare({ files: [probe] });
  } catch {
    return false;
  }
}

/* ---------- Visualizador de Artefatos ---------- */
const DESKTOP_MQ = () => matchMedia('(min-width: 1100px)');

const vw = {
  open: false,
  file: null, // { id, nome, tipo, tamanho, origem, criado }
  loading: false,
  error: '',
  text: '',
  truncated: false,
  tab: 'view', // 'view' | 'code' (para markdown e csv)
  wrap: false,
  scale: 1,
  tx: 0,
  ty: 0,
  abortCtrl: null,
  returnFocus: null,
  mdOptsFn: null, // () => opts para renderMarkdown dentro do visualizador
};

export function hmViewerIsOpen() {
  return vw.open;
}

export function hmSetViewerMdOpts(fn) {
  vw.mdOptsFn = fn;
}

function getViewerKind(file) {
  const t = String(file.tipo || '').toLowerCase();
  if (isDisplayImage(t)) return 'image';
  if (t === 'text/markdown') return 'markdown';
  if (t === 'text/csv' || t === 'text/tab-separated-values') return 'csv';
  if (isTextKind(t)) return 'text';
  if (t === 'application/pdf') return 'pdf';
  if (t.startsWith('audio/')) return 'audio';
  if (t.startsWith('video/')) return 'video';
  return 'other';
}

function formatTextDisplay(file, text) {
  const t = String(file.tipo || '').toLowerCase();
  if (t === 'application/json') {
    try { return JSON.stringify(JSON.parse(text), null, 2); } catch {}
  }
  return text;
}

function viewerBodyHTML() {
  const f = vw.file;
  if (!f) return '';
  if (vw.loading) {
    return `<div class="hm-vstate"><span class="hm-pulse"></span><span>Carregando arquivo…</span></div>`;
  }
  if (vw.error) {
    return `<div class="hm-vstate err">
      <p class="hm-verr">${esc(vw.error)}</p>
      <div class="hm-vstate-acts">
        ${!f.missing ? `<button type="button" class="btn sm" data-act="hmvretry">Tentar novamente</button>
        <a class="btn sm" href="${fileUrl(f.id, true)}" download="${esc(f.nome)}">Baixar</a>` : ''}
      </div>
    </div>`;
  }

  const kind = getViewerKind(f);
  const truncBanner = vw.truncated
    ? `<div class="hm-vnote">Arquivo grande: mostrando apenas os primeiros 2 MB. Baixe para ver o conteúdo completo.</div>`
    : '';

  if (kind === 'image') {
    return `<div class="hm-vimg-stage${vw.scale > 1.05 ? ' zoomed' : ''}" id="hm-vimg-stage">
      <img id="hm-vimg" class="hm-vimg" src="${fileUrl(f.id)}" alt="${esc(f.nome)}" draggable="false">
    </div>`;
  }

  if (kind === 'markdown') {
    const mdOpts = vw.mdOptsFn ? vw.mdOptsFn() : {};
    return `
      <div class="hm-vbar">
        <div class="hm-vseg" role="tablist" aria-label="Modo de exibição">
          <button type="button" class="hm-vseg-btn" data-act="hmvtab" data-v="view" aria-pressed="${vw.tab === 'view'}">Visualizar</button>
          <button type="button" class="hm-vseg-btn" data-act="hmvtab" data-v="code" aria-pressed="${vw.tab === 'code'}">Código</button>
        </div>
        ${vw.tab === 'code' ? `<button type="button" class="btn sm" data-act="hmvwrap" aria-pressed="${vw.wrap}">${hmSvg('wrap')}<span>Quebrar linhas</span></button>` : ''}
      </div>
      ${truncBanner}
      <div class="hm-vscroll">
        ${vw.tab === 'view'
          ? `<div class="hm-vmd">${renderMarkdown(vw.text, mdOpts)}</div>`
          : `<pre class="hm-vcode${vw.wrap ? ' wrap' : ''}"><code>${esc(vw.text)}</code></pre>`}
      </div>`;
  }

  if (kind === 'csv') {
    const parsed = parseDelimited(vw.text, String(f.tipo).toLowerCase() === 'text/tab-separated-values');
    const cols = Math.max(parsed.header.length, parsed.body.reduce((m, r) => Math.max(m, r.length), 0));
    return `
      <div class="hm-vbar">
        <div class="hm-vseg" role="tablist" aria-label="Modo de exibição">
          <button type="button" class="hm-vseg-btn" data-act="hmvtab" data-v="view" aria-pressed="${vw.tab === 'view'}">Tabela</button>
          <button type="button" class="hm-vseg-btn" data-act="hmvtab" data-v="code" aria-pressed="${vw.tab === 'code'}">Texto</button>
        </div>
        ${vw.tab === 'code' ? `<button type="button" class="btn sm" data-act="hmvwrap" aria-pressed="${vw.wrap}">${hmSvg('wrap')}<span>Quebrar linhas</span></button>` : ''}
      </div>
      ${truncBanner}
      ${vw.tab === 'view' && parsed.truncated
        ? `<div class="hm-vnote">Mostrando as primeiras 1.000 linhas de ${parsed.totalDataRows.toLocaleString('pt-BR')}. Baixe para ver a planilha inteira.</div>`
        : ''}
      ${vw.tab === 'view'
        ? `<div class="hm-vcsv-wrap">
            ${cols
              ? `<table class="hm-vcsv">
                  <thead><tr>${Array.from({ length: cols }, (_, c) => `<th>${esc(parsed.header[c] ?? '')}</th>`).join('')}</tr></thead>
                  <tbody>${parsed.body.map(r => `<tr>${Array.from({ length: cols }, (_, c) => `<td>${esc(r[c] ?? '')}</td>`).join('')}</tr>`).join('')}</tbody>
                </table>`
              : `<p class="meta hm-vempty">Arquivo vazio.</p>`}
          </div>`
        : `<div class="hm-vscroll"><pre class="hm-vcode${vw.wrap ? ' wrap' : ''}"><code>${esc(vw.text)}</code></pre></div>`}`;
  }

  if (kind === 'text') {
    const formatted = formatTextDisplay(f, vw.text);
    return `
      <div class="hm-vbar">
        <span class="hm-vtag">${esc(fileTypeLabel(f.tipo, f.nome))}</span>
        <button type="button" class="btn sm" data-act="hmvwrap" aria-pressed="${vw.wrap}">${hmSvg('wrap')}<span>Quebrar linhas</span></button>
      </div>
      ${truncBanner}
      <div class="hm-vscroll">
        <pre class="hm-vcode${vw.wrap ? ' wrap' : ''}"><code>${esc(formatted)}</code></pre>
      </div>`;
  }

  if (kind === 'pdf') {
    return `<div class="hm-vcard-box">
      <div class="hm-vbig-ic hm-ic-pdf">${hmSvg('pdf')}</div>
      <div class="hm-vbig-nm">${esc(f.nome)}</div>
      <div class="meta">PDF · ${esc(fmtBytes(f.tamanho))}</div>
      <div class="hm-vbig-acts">
        <a class="btn pri" href="${fileUrl(f.id)}" target="_blank" rel="noopener noreferrer">${hmSvg('external')}<span>Abrir PDF</span></a>
        <a class="btn" href="${fileUrl(f.id, true)}" download="${esc(f.nome)}">${hmSvg('download')}<span>Baixar</span></a>
      </div>
    </div>`;
  }

  if (kind === 'audio') {
    return `<div class="hm-vcard-box">
      <div class="hm-vbig-ic">${hmSvg('audio')}</div>
      <div class="hm-vbig-nm">${esc(f.nome)}</div>
      <div class="meta">${esc(fileTypeLabel(f.tipo, f.nome))} · ${esc(fmtBytes(f.tamanho))}</div>
      <audio class="hm-vaudio" controls preload="metadata" src="${fileUrl(f.id)}"></audio>
    </div>`;
  }

  if (kind === 'video') {
    return `<div class="hm-vmedia-wrap">
      <video class="hm-vvideo" controls playsinline preload="metadata" src="${fileUrl(f.id)}"></video>
    </div>`;
  }

  const icon = fileIconKind(f.tipo, f.nome);
  return `<div class="hm-vcard-box">
    <div class="hm-vbig-ic">${hmSvg(icon)}</div>
    <div class="hm-vbig-nm">${esc(f.nome)}</div>
    <div class="meta">${esc(fileTypeLabel(f.tipo, f.nome))} · ${esc(fmtBytes(f.tamanho))}</div>
    <div class="hm-vbig-acts">
      <a class="btn pri" href="${fileUrl(f.id, true)}" download="${esc(f.nome)}">${hmSvg('download')}<span>Baixar</span></a>
    </div>
  </div>`;
}

function viewerInnerHTML(isDesktop) {
  const f = vw.file;
  if (!f) return '';
  const kind = getViewerKind(f);
  const showCopy = !vw.loading && !vw.error && (kind === 'markdown' || kind === 'csv' || kind === 'text');
  const showZoom = !vw.loading && !vw.error && kind === 'image';
  const showShare = !f.missing && canShareFile(f);
  const isZoomedNow = vw.scale > 1.05;

  return `
    <header class="hm-vhead">
      ${!isDesktop ? `<button type="button" class="btn sm icon hm-vclose" data-act="hmvclose" aria-label="Fechar visualizador">${hmSvg('left')}</button>` : ''}
      <div class="hm-vtitle-w">
        <b class="hm-vtitle" title="${esc(f.nome)}">${esc(f.nome)}</b>
        <span class="hm-vsub">${esc(fileTypeLabel(f.tipo, f.nome))} · ${esc(fmtBytes(f.tamanho))}</span>
      </div>
      <div class="hm-vacts">
        ${showZoom ? `<button type="button" class="btn sm icon" data-act="hmvzoom" aria-label="${isZoomedNow ? 'Ajustar imagem à tela' : 'Ver em 100%'}" title="${isZoomedNow ? 'Ajustar à tela' : 'Ver em 100%'}">${hmSvg(isZoomedNow ? 'zoomout' : 'zoom')}</button>` : ''}
        ${showCopy ? `<button type="button" class="btn sm icon" data-act="hmvcopy" aria-label="Copiar texto" title="Copiar">${hmSvg('copy')}</button>` : ''}
        ${showShare ? `<button type="button" class="btn sm icon" data-act="hmvshare" aria-label="Compartilhar arquivo" title="Compartilhar">${hmSvg('share')}</button>` : ''}
        <a class="btn sm icon" href="${fileUrl(f.id, true)}" download="${esc(f.nome)}" aria-label="Baixar arquivo" title="Baixar">${hmSvg('download')}</a>
        ${isDesktop ? `<button type="button" class="btn sm icon hm-vclose" data-act="hmvclose" aria-label="Fechar visualizador" title="Fechar">${hmSvg('x')}</button>` : ''}
      </div>
    </header>
    <div class="hm-vbody">${viewerBodyHTML()}</div>`;
}

function updateZoomButton() {
  const btn = document.querySelector('#hm-viewer-modal [data-act="hmvzoom"], #hm-viewer-pane [data-act="hmvzoom"]');
  if (!btn) return;
  const zoomed = vw.scale > 1.05;
  btn.setAttribute('aria-label', zoomed ? 'Ajustar imagem à tela' : 'Ver em 100%');
  btn.setAttribute('title', zoomed ? 'Ajustar à tela' : 'Ver em 100%');
  btn.innerHTML = hmSvg(zoomed ? 'zoomout' : 'zoom');
}

function applyImageTransform() {
  const img = $('#hm-vimg');
  const stage = $('#hm-vimg-stage');
  if (!img) return;
  if (vw.scale <= 1.01) {
    vw.scale = 1;
    vw.tx = 0;
    vw.ty = 0;
    img.style.transform = '';
    if (stage) stage.classList.remove('zoomed');
  } else {
    img.style.transform = `translate3d(${vw.tx.toFixed(1)}px, ${vw.ty.toFixed(1)}px, 0) scale(${vw.scale.toFixed(3)})`;
    if (stage) stage.classList.add('zoomed');
  }
  updateZoomButton();
}

function bindImageInteractions() {
  const stage = $('#hm-vimg-stage');
  const img = $('#hm-vimg');
  if (!stage || !img) return;

  img.addEventListener('error', async () => {
    if (!vw.open || !vw.file) return;
    let msg = 'Não foi possível carregar esta imagem.';
    try {
      const r = await fetch(fileUrl(vw.file.id), { credentials: 'same-origin' });
      if (r.status === 404) msg = 'Este arquivo não existe mais.';
      if (r.body && r.body.cancel) r.body.cancel().catch(() => {});
    } catch {}
    vw.error = msg;
    renderViewerDOM();
  }, { once: true });

  const pointers = new Map();
  let pinchStartDist = 0;
  let pinchStartScale = 1;
  let panStartX = 0;
  let panStartY = 0;
  let panOrigX = 0;
  let panOrigY = 0;
  let lastTapAt = 0;
  let lastTapX = 0;
  let lastTapY = 0;
  let moved = false;

  const dist = (a, b) => Math.hypot(a.x - b.x, a.y - b.y);

  stage.addEventListener('dblclick', e => {
    e.preventDefault();
    hmViewerToggleZoom();
  });

  stage.addEventListener('pointerdown', e => {
    if (e.pointerType === 'mouse' && e.button !== 0) return;
    pointers.set(e.pointerId, { x: e.clientX, y: e.clientY });
    try { stage.setPointerCapture(e.pointerId); } catch {}
    moved = false;

    if (pointers.size === 2) {
      const [a, b] = [...pointers.values()];
      pinchStartDist = dist(a, b) || 1;
      pinchStartScale = vw.scale;
    } else if (pointers.size === 1) {
      panStartX = e.clientX;
      panStartY = e.clientY;
      panOrigX = vw.tx;
      panOrigY = vw.ty;
    }
  });

  stage.addEventListener('pointermove', e => {
    if (!pointers.has(e.pointerId)) return;
    pointers.set(e.pointerId, { x: e.clientX, y: e.clientY });

    if (pointers.size === 2) {
      const [a, b] = [...pointers.values()];
      const d = dist(a, b);
      vw.scale = Math.max(1, Math.min(4, pinchStartScale * (d / pinchStartDist)));
      if (vw.scale <= 1.02) { vw.scale = 1; vw.tx = 0; vw.ty = 0; }
      moved = true;
      applyImageTransform();
    } else if (pointers.size === 1 && vw.scale > 1.02) {
      const dx = e.clientX - panStartX;
      const dy = e.clientY - panStartY;
      if (Math.abs(dx) > 4 || Math.abs(dy) > 4) moved = true;
      const limitX = stage.clientWidth * (vw.scale - 1) * 0.65;
      const limitY = stage.clientHeight * (vw.scale - 1) * 0.65;
      vw.tx = Math.max(-limitX, Math.min(limitX, panOrigX + dx));
      vw.ty = Math.max(-limitY, Math.min(limitY, panOrigY + dy));
      applyImageTransform();
    }
  });

  const endPointer = e => {
    const wasSingle = pointers.size === 1;
    pointers.delete(e.pointerId);
    if (wasSingle && !moved && e.pointerType === 'touch') {
      const now = Date.now();
      if (now - lastTapAt < 300 && Math.hypot(e.clientX - lastTapX, e.clientY - lastTapY) < 34) {
        lastTapAt = 0;
        hmViewerToggleZoom();
      } else {
        lastTapAt = now;
        lastTapX = e.clientX;
        lastTapY = e.clientY;
      }
    }
    if (pointers.size === 1) {
      const [p] = [...pointers.values()];
      panStartX = p.x;
      panStartY = p.y;
      panOrigX = vw.tx;
      panOrigY = vw.ty;
    }
  };

  stage.addEventListener('pointerup', endPointer);
  stage.addEventListener('pointercancel', endPointer);
  applyImageTransform();
}

export function renderViewerDOM(focusViewer = false) {
  const isDesktop = DESKTOP_MQ().matches;
  const shell = $('#hm-shell');
  const wrap = $('.hm-wrap');
  const pane = $('#hm-viewer-pane');
  let modal = $('#hm-viewer-modal');

  if (!vw.open || !vw.file) {
    if (shell) shell.classList.remove('viewing');
    if (wrap) wrap.classList.remove('viewing');
    if (pane) { pane.hidden = true; pane.innerHTML = ''; }
    if (modal) modal.remove();
    return;
  }

  if (isDesktop && pane) {
    if (modal) modal.remove();
    if (shell) shell.classList.add('viewing');
    if (wrap) wrap.classList.add('viewing');
    pane.hidden = false;
    pane.setAttribute('role', 'region');
    pane.removeAttribute('aria-modal');
    pane.setAttribute('aria-label', `Visualizador: ${vw.file.nome}`);
    pane.innerHTML = viewerInnerHTML(true);
    if (getViewerKind(vw.file) === 'image' && !vw.loading && !vw.error) bindImageInteractions();
    if (focusViewer) {
      const btn = pane.querySelector('.hm-vclose');
      if (btn) btn.focus();
      else pane.focus();
    }
  } else {
    if (shell) shell.classList.remove('viewing');
    if (wrap) wrap.classList.remove('viewing');
    if (pane) { pane.hidden = true; pane.innerHTML = ''; }
    if (!modal) {
      modal = document.createElement('section');
      modal.id = 'hm-viewer-modal';
      modal.className = 'hm-viewer hm-viewer-modal';
      modal.tabIndex = -1;
      document.body.appendChild(modal);
    }
    modal.setAttribute('role', 'dialog');
    modal.setAttribute('aria-modal', 'true');
    modal.setAttribute('aria-label', `Visualizador: ${vw.file.nome}`);
    modal.innerHTML = viewerInnerHTML(false);
    if (getViewerKind(vw.file) === 'image' && !vw.loading && !vw.error) bindImageInteractions();
    if (focusViewer) {
      const btn = modal.querySelector('.hm-vclose');
      if (btn) btn.focus();
      else modal.focus();
    }
  }
}

async function loadViewerContent() {
  const f = vw.file;
  if (!f) return;
  if (vw.abortCtrl) { try { vw.abortCtrl.abort(); } catch {} }
  vw.abortCtrl = null;
  vw.error = '';
  vw.text = '';
  vw.truncated = false;

  if (f.missing) {
    vw.loading = false;
    vw.error = 'Este arquivo não existe mais.';
    renderViewerDOM();
    return;
  }

  const kind = getViewerKind(f);
  if (kind === 'markdown' || kind === 'csv' || kind === 'text') {
    vw.loading = true;
    renderViewerDOM();
    const ctrl = new AbortController();
    vw.abortCtrl = ctrl;
    try {
      const res = await fetchTextLimited(fileUrl(f.id), ctrl.signal);
      if (!vw.open || vw.file !== f) return;
      vw.text = res.text;
      vw.truncated = res.truncated;
      vw.loading = false;
      renderViewerDOM();
    } catch (e) {
      if (e && e.name === 'AbortError') return;
      if (!vw.open || vw.file !== f) return;
      vw.loading = false;
      vw.error = (e && e.message) || 'Não consegui carregar este arquivo.';
      renderViewerDOM();
    }
  } else {
    vw.loading = false;
    renderViewerDOM();
  }
}

export function hmOpenViewer(fileMeta) {
  if (!fileMeta || !fileMeta.id) return;
  const wasOpen = vw.open;
  if (!wasOpen) {
    vw.returnFocus = document.activeElement instanceof HTMLElement ? document.activeElement : null;
  }
  vw.open = true;
  vw.file = fileMeta;
  vw.loading = false;
  vw.error = fileMeta.missing ? 'Este arquivo não existe mais.' : '';
  vw.text = '';
  vw.truncated = false;
  vw.tab = 'view';
  vw.wrap = false;
  vw.scale = 1;
  vw.tx = 0;
  vw.ty = 0;

  if (history.state && history.state.mvLayer) {
    // reaproveita a entrada da folha que abriu o arquivo, evitando dupla entrada
    try { history.replaceState({ hmViewer: 1 }, ''); } catch {}
  } else if (!(history.state && history.state.hmViewer)) {
    try { history.pushState({ hmViewer: 1 }, ''); } catch {}
  }

  renderViewerDOM(true);
  loadViewerContent();
}

export function hmCloseViewer(pop = false) {
  if (!vw.open) return;
  if (vw.abortCtrl) { try { vw.abortCtrl.abort(); } catch {} vw.abortCtrl = null; }
  vw.open = false;
  vw.file = null;
  vw.loading = false;
  vw.error = '';
  vw.text = '';
  renderViewerDOM(false);

  if (!pop && history.state && history.state.hmViewer) {
    safeBack();
  }

  const back = vw.returnFocus;
  vw.returnFocus = null;
  if (back && back.isConnected) {
    try { back.focus(); } catch {}
  }
}

export function hmViewerSetTab(tab) {
  if (!vw.open) return;
  vw.tab = tab === 'code' ? 'code' : 'view';
  renderViewerDOM();
}

export function hmViewerToggleWrap() {
  if (!vw.open) return;
  vw.wrap = !vw.wrap;
  renderViewerDOM();
}

export function hmViewerToggleZoom() {
  if (!vw.open || !vw.file || getViewerKind(vw.file) !== 'image') return;
  if (vw.scale > 1.05) {
    vw.scale = 1;
    vw.tx = 0;
    vw.ty = 0;
  } else {
    const img = $('#hm-vimg');
    const nat = img && img.naturalWidth && img.clientWidth ? img.naturalWidth / img.clientWidth : 2;
    vw.scale = Math.max(1.8, Math.min(4, nat));
    vw.tx = 0;
    vw.ty = 0;
  }
  applyImageTransform();
}

export function hmViewerRetry() {
  if (vw.open && vw.file) loadViewerContent();
}

export function hmViewerCopy() {
  if (!vw.open || !vw.file) return;
  const txt = formatTextDisplay(vw.file, vw.text);
  if (!navigator.clipboard || !navigator.clipboard.writeText) {
    toast('Não foi possível copiar neste navegador.');
    return;
  }
  navigator.clipboard.writeText(txt)
    .then(() => toast('Copiado'))
    .catch(() => toast('Não foi possível copiar.'));
}

export async function hmViewerShare() {
  if (!vw.open || !vw.file) return;
  const f = vw.file;
  try {
    const res = await fetch(fileUrl(f.id), { credentials: 'same-origin' });
    if (!res.ok) throw new Error('Falha ao baixar arquivo para compartilhar.');
    const blob = await res.blob();
    const file = new File([blob], f.nome || 'arquivo', { type: f.tipo || blob.type || 'application/octet-stream' });
    if (!navigator.canShare || !navigator.canShare({ files: [file] })) {
      toast('Este navegador não permite compartilhar esse tipo de arquivo.');
      return;
    }
    await navigator.share({ files: [file], title: f.nome });
  } catch (e) {
    if (e && e.name === 'AbortError') return;
    toast('Não foi possível compartilhar este arquivo.');
  }
}

export function initViewerListeners() {
  addEventListener('popstate', () => {
    if (vw.open) hmCloseViewer(true);
  });
  const mq = DESKTOP_MQ();
  const onResize = () => {
    if (vw.open) renderViewerDOM(false);
  };
  if (mq.addEventListener) mq.addEventListener('change', onResize);
  else if (mq.addListener) mq.addListener(onResize);
}
