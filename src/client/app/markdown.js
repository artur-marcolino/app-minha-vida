// Minha Vida · renderizador seguro de Markdown (GFM) e marcadores [[arquivo:id]].
// Todo HTML de entrada é escapado antes de qualquer transformação; nenhuma tag do texto passa.
import { esc } from './base.js';

// Marcador de título que a Estela põe no fim da resposta ([[titulo: ...]]): o servidor usa como nome da
// conversa e a tela nunca mostra. Também esconde o pedaço ainda incompleto enquanto a resposta chega.
const TITULO_RE = /[ \t]*\[\[\s*(?:t[íi]tulo|assunto|destaque)\s*:[^\]\n]*\]\][ \t]*/gi;
const TITULO_PARCIAL_RE = new RegExp('\\[\\[(?:\\s*(?:' + [['t', '[íi]', 't', 'u', 'l', 'o'], [...'assunto'], [...'destaque']].map(p => p.slice(0, -1).reduceRight((r, l) => `${l}(?:${r})?`, p.at(-1) + '(?:\\s*:[^\\]\\n]*\\]?)?')).join('|') + ')?)?$', 'i'); // letra por letra, enquanto a resposta chega
export function semTitulo(texto) {
  return String(texto ?? '').replace(TITULO_RE, '').replace(TITULO_PARCIAL_RE, '').replace(/\s+$/, '');
}

export const ARQ_MARKER_RE = /\[\[arquivo:(arq_[a-z0-9]{20})\]\]/g;
const ARQ_IMG_URL_RE = /^\/api\/hermes\/arquivos\/(arq_[a-z0-9]{20})$/;
const SAFE_URL_RE = /^(?:https?:\/\/|mailto:)/i;
const ONLY_MARKERS_RE = /^\s*(?:\[\[arquivo:arq_[a-z0-9]{20}\]\]\s*)+$/;

function isSafeUrl(u) {
  const s = String(u || '').trim();
  if (!s || /[\s\x00-\x1f]/.test(s)) return false;
  return SAFE_URL_RE.test(s);
}

function splitAutoLinkTrail(url) {
  let u = url;
  let trail = '';
  while (u.length > 0) {
    const last = u[u.length - 1];
    if (/[.,;:!?]/.test(last)) {
      // preserva entidades HTML como &amp; no fim da URL
      if (last === ';' && /&(?:amp|lt|gt|quot|#39);$/.test(u)) break;
      trail = last + trail;
      u = u.slice(0, -1);
      continue;
    }
    if (last === ')' || last === ']') {
      const open = last === ')' ? '(' : '[';
      let o = 0, c = 0;
      for (let i = 0; i < u.length; i++) {
        if (u[i] === open) o++;
        else if (u[i] === last) c++;
      }
      if (c > o) {
        trail = last + trail;
        u = u.slice(0, -1);
        continue;
      }
    }
    break;
  }
  return [u, trail];
}

function isImageCard(id, html, opts) {
  if (opts && typeof opts.isImage === 'function') return !!opts.isImage(id);
  return /class="[^"]*\bhm-fimg\b/.test(html);
}

// Agrupa uma lista de IDs de arquivo em blocos: imagens consecutivas (2+) viram galeria em grade.
function renderMarkerSequence(ids, opts) {
  if (!ids.length) return '';
  if (!opts || typeof opts.arquivo !== 'function') {
    return `<p class="md-p">${ids.map(id => `[[arquivo:${id}]]`).join('<br>')}</p>`;
  }
  const items = ids.map(id => {
    const html = String(opts.arquivo(id) || '');
    return { id, html, img: isImageCard(id, html, opts) };
  });
  const out = [];
  let i = 0;
  while (i < items.length) {
    if (items[i].img) {
      let j = i;
      while (j < items.length && items[j].img) j++;
      const slice = items.slice(i, j);
      if (slice.length >= 2) {
        out.push(`<div class="hm-fgal">${slice.map(x => x.html).join('')}</div>`);
      } else {
        out.push(`<div class="hm-fblk hm-fblk-img">${slice[0].html}</div>`);
      }
      i = j;
    } else {
      let j = i;
      while (j < items.length && !items[j].img) j++;
      const slice = items.slice(i, j);
      out.push(`<div class="hm-fblk">${slice.map(x => x.html).join('')}</div>`);
      i = j;
    }
  }
  return out.join('');
}

function extractMarkerIds(line) {
  const ids = [];
  ARQ_MARKER_RE.lastIndex = 0;
  let m;
  while ((m = ARQ_MARKER_RE.exec(line)) !== null) ids.push(m[1]);
  return ids;
}

// Encontra o ']' correspondente ignorando '\' e spans de código já tokenizados.
function findBracketEnd(s, start) {
  let depth = 0;
  for (let i = start; i < s.length; i++) {
    const ch = s[i];
    if (ch === '\\' && i + 1 < s.length) { i++; continue; }
    if (ch === '[') depth++;
    else if (ch === ']') {
      depth--;
      if (depth === 0) return i;
    }
  }
  return -1;
}

// Encontra o ')' correspondente de um link (url), aceitando parênteses balanceados (ex.: Wikipedia).
function findParenEnd(s, start) {
  let depth = 0;
  for (let i = start; i < s.length; i++) {
    const ch = s[i];
    if (ch === '\\' && i + 1 < s.length) { i++; continue; }
    if (ch === '(') depth++;
    else if (ch === ')') {
      depth--;
      if (depth === 0) return i;
    }
  }
  return -1;
}

function unescapeUrlTarget(raw) {
  let u = raw.trim();
  // remove título opcional entre aspas: (url "título") ou (url &quot;título&quot;)
  const sp = u.search(/\s+/);
  if (sp > 0) u = u.slice(0, sp);
  // remove <...> escapado (&lt;...&gt;)
  if (u.startsWith('&lt;') && u.endsWith('&gt;')) u = u.slice(4, -4);
  return u;
}

function formatEmphasis(s) {
  // riscado ~~texto~~
  let t = s.replace(/~~(?=\S)(.+?)(?<=\S)~~/g, '<del>$1</del>');
  // negrito + itálico ***texto***
  t = t.replace(/\*\*\*(?=\S)(.+?)(?<=\S)\*\*\*/g, '<strong><em>$1</em></strong>');
  // negrito **texto** e __texto__ (este último só fora de palavras)
  t = t.replace(/\*\*(?=\S)(.+?)(?<=\S)\*\*/g, '<strong>$1</strong>');
  t = t.replace(/(^|[^A-Za-z0-9_])__(?=\S)(.+?)(?<=\S)__(?=$|[^A-Za-z0-9_])/g, '$1<strong>$2</strong>');
  // itálico *texto* e _texto_ (fora de palavras, para não estragar snake_case)
  t = t.replace(/(^|[^*])\*(?!\s|\*)([^*\n]+?)(?<!\s)\*(?!\*)/g, '$1<em>$2</em>');
  t = t.replace(/(^|[^A-Za-z0-9_])_(?!\s|_)([^_\n]+?)(?<!\s)_(?=$|[^A-Za-z0-9_])/g, '$1<em>$2</em>');
  return t;
}

function formatInline(escapedLine, opts) {
  if (!escapedLine) return '';
  const tokens = [];
  const hold = html => {
    const idx = tokens.push(html) - 1;
    return `\x01T${idx}\x01`;
  };

  // 1) Código inline (`...` e ``...``) — protegido antes de tudo
  let s = escapedLine.replace(/``([^`\n]+(?:`[^`\n]+)*)``|`([^`\n]+)`/g, (_, dbl, sgl) => {
    const body = dbl !== undefined ? dbl.trim() : sgl;
    return hold(`<code class="md-code">${body}</code>`);
  });

  // 2) Marcadores inline [[arquivo:id]] (quando misturados com texto na mesma linha)
  if (opts && typeof opts.arquivo === 'function') {
    ARQ_MARKER_RE.lastIndex = 0;
    s = s.replace(ARQ_MARKER_RE, (_, id) => hold(String(opts.arquivo(id) || '')));
  }

  // 3) Imagens ![alt](url) e links [texto](url) via varredura linear (sem backtracking)
  let out = '';
  let i = 0;
  while (i < s.length) {
    const isImg = s[i] === '!' && s[i + 1] === '[';
    const isLnk = s[i] === '[';
    if (isImg || isLnk) {
      const bStart = isImg ? i + 1 : i;
      const bEnd = findBracketEnd(s, bStart);
      if (bEnd > bStart && s[bEnd + 1] === '(') {
        const pEnd = findParenEnd(s, bEnd + 1);
        if (pEnd > bEnd + 1) {
          const labelRaw = s.slice(bStart + 1, bEnd);
          const urlRaw = unescapeUrlTarget(s.slice(bEnd + 2, pEnd));
          if (isImg) {
            const imgMatch = urlRaw.match(ARQ_IMG_URL_RE);
            if (imgMatch) {
              const altTxt = labelRaw.replace(/\x01T\d+\x01/g, '').trim();
              out += hold(`<button type="button" class="md-img-btn" data-act="hmview" data-id="${imgMatch[1]}" aria-label="${altTxt || 'Abrir imagem'}"><img class="md-img" src="${urlRaw}" alt="${altTxt}" loading="lazy"></button>`);
            } else if (isSafeUrl(urlRaw)) {
              const lbl = formatEmphasis(labelRaw) || urlRaw;
              out += hold(`<a class="md-link" href="${urlRaw}" target="_blank" rel="noopener noreferrer">${lbl}</a>`);
            } else {
              out += labelRaw || urlRaw;
            }
          } else {
            if (isSafeUrl(urlRaw)) {
              const lbl = formatEmphasis(labelRaw) || urlRaw;
              out += hold(`<a class="md-link" href="${urlRaw}" target="_blank" rel="noopener noreferrer">${lbl}</a>`);
            } else {
              // esquema não permitido (javascript:, data:, etc.) vira texto puro
              out += formatEmphasis(labelRaw);
            }
          }
          i = pEnd + 1;
          continue;
        }
      }
    }
    out += s[i];
    i++;
  }
  s = out;

  // 4) URLs soltas (apenas http:, https:, mailto:)
  s = s.replace(/(?:https?:\/\/|mailto:)[^\s<>"'\x01]+/gi, rawUrl => {
    const [url, trail] = splitAutoLinkTrail(rawUrl);
    if (!isSafeUrl(url)) return rawUrl;
    const label = url.startsWith('mailto:') ? url.slice(7) : url;
    return hold(`<a class="md-link" href="${url}" target="_blank" rel="noopener noreferrer">${label}</a>`) + trail;
  });

  // 5) Negrito, itálico, riscado
  s = formatEmphasis(s);

  // 6) Restaura tokens (duas passadas para links contendo código inline)
  for (let pass = 0; pass < 2; pass++) {
    if (!s.includes('\x01T')) break;
    s = s.replace(/\x01T(\d+)\x01/g, (_, k) => tokens[+k] ?? '');
  }
  return s;
}

// Divide uma linha de tabela GFM respeitando \| e spans com crase.
function splitTableRow(line) {
  let s = line.trim();
  if (s.startsWith('|')) s = s.slice(1);
  if (s.endsWith('|') && !s.endsWith('\\|')) s = s.slice(0, -1);
  const cells = [];
  let cur = '';
  let inCode = false;
  for (let i = 0; i < s.length; i++) {
    const ch = s[i];
    if (ch === '`') { inCode = !inCode; cur += ch; continue; }
    if (!inCode && ch === '\\' && s[i + 1] === '|') { cur += '|'; i++; continue; }
    if (!inCode && ch === '|') { cells.push(cur.trim()); cur = ''; continue; }
    cur += ch;
  }
  cells.push(cur.trim());
  return cells;
}

function parseTableSeparator(line) {
  if (!line || !line.includes('|')) return null;
  const cells = splitTableRow(line);
  if (!cells.length) return null;
  const aligns = [];
  for (const c of cells) {
    const t = c.trim();
    if (!/^:?-{1,}:?$/.test(t)) return null;
    const left = t.startsWith(':');
    const right = t.endsWith(':');
    if (left && right) aligns.push('center');
    else if (right) aligns.push('right');
    else if (left) aligns.push('left');
    else aligns.push('');
  }
  return aligns;
}

function isFenceOpen(line) {
  const m = line.match(/^ {0,3}(`{3,}|~{3,})(.*)$/);
  if (!m) return null;
  const ch = m[1][0];
  const info = m[2].trim();
  // em CommonMark, fence de crase não pode ter crase na info string
  if (ch === '`' && info.includes('`')) return null;
  return { ch, len: m[1].length, lang: info.split(/\s+/)[0].slice(0, 30) };
}

function isFenceClose(line, fence) {
  const m = line.match(/^ {0,3}(`{3,}|~{3,})\s*$/);
  return !!(m && m[1][0] === fence.ch && m[1].length >= fence.len);
}

function isHr(line) {
  return /^ {0,3}(?:(?:-\s*){3,}|(?:\*\s*){3,}|(?:_\s*){3,})$/.test(line);
}

function matchListItem(line) {
  const expanded = line.replace(/^\t+/, t => '  '.repeat(t.length));
  const ul = expanded.match(/^( *)([-*+])\s+(.*)$/);
  if (ul) {
    let text = ul[3];
    let task = null;
    const ck = text.match(/^\[([ xX])\]\s+(.*)$/);
    if (ck) {
      task = ck[1] !== ' ';
      text = ck[2];
    }
    return { tag: 'ul', indent: ul[1].length, text, task };
  }
  const ol = expanded.match(/^( *)(\d{1,9})[.)]\s+(.*)$/);
  if (ol) {
    return { tag: 'ol', indent: ol[1].length, start: Number(ol[2]), text: ol[3], task: null };
  }
  return null;
}

function isBlockStart(lines, idx, opts) {
  const ln = lines[idx];
  if (!ln.trim()) return true;
  if (isFenceOpen(ln)) return true;
  if (/^ {0,3}#{1,6}\s+/.test(ln)) return true;
  if (/^ {0,3}&gt;/.test(ln)) return true;
  if (isHr(ln)) return true;
  if (matchListItem(ln)) return true;
  if (opts && typeof opts.arquivo === 'function' && ONLY_MARKERS_RE.test(ln)) return true;
  if (idx + 1 < lines.length && ln.includes('|') && parseTableSeparator(lines[idx + 1])) return true;
  return false;
}

function renderBlocks(lines, opts, depth) {
  const out = [];
  let i = 0;

  while (i < lines.length) {
    const ln = lines[i];

    // Linha em branco
    if (!ln.trim()) { i++; continue; }

    // 1) Bloco de código cercado (``` ou ~~~), robusto com bloco aberto no streaming
    const fence = isFenceOpen(ln);
    if (fence) {
      i++;
      const codeLines = [];
      while (i < lines.length && !isFenceClose(lines[i], fence)) {
        codeLines.push(lines[i]);
        i++;
      }
      if (i < lines.length && isFenceClose(lines[i], fence)) i++;
      const langLbl = fence.lang || '';
      out.push(
        `<div class="md-code-wrap">` +
          `<div class="md-code-head">` +
            `<span class="md-code-lang">${langLbl}</span>` +
            `<button type="button" class="md-code-copy" data-act="mdcopy" aria-label="Copiar código">Copiar</button>` +
          `</div>` +
          `<pre class="md-pre"><code>${codeLines.join('\n')}</code></pre>` +
        `</div>`
      );
      continue;
    }

    // 2) Linha(s) contendo somente marcadores [[arquivo:id]]
    if (opts && typeof opts.arquivo === 'function' && ONLY_MARKERS_RE.test(ln)) {
      const ids = [];
      while (i < lines.length) {
        if (ONLY_MARKERS_RE.test(lines[i])) {
          ids.push(...extractMarkerIds(lines[i]));
          i++;
        } else if (!lines[i].trim() && i + 1 < lines.length && ONLY_MARKERS_RE.test(lines[i + 1])) {
          i++;
        } else {
          break;
        }
      }
      out.push(renderMarkerSequence(ids, opts));
      continue;
    }

    // 3) Títulos # a ######
    const hm = ln.match(/^ {0,3}(#{1,6})\s+(.*?)(?:\s+#+)?\s*$/);
    if (hm) {
      const lvl = hm[1].length;
      out.push(`<h${lvl} class="md-h md-h${lvl}">${formatInline(hm[2], opts)}</h${lvl}>`);
      i++;
      continue;
    }

    // 4) Tabela GFM (linha com | seguida de separador :--- :---: ---:)
    if (ln.includes('|') && i + 1 < lines.length) {
      const aligns = parseTableSeparator(lines[i + 1]);
      if (aligns) {
        const headers = splitTableRow(ln);
        const cols = Math.max(aligns.length, headers.length);
        i += 2;
        const rows = [];
        while (i < lines.length) {
          const rl = lines[i];
          if (!rl.trim() || !rl.includes('|')) break;
          if (isFenceOpen(rl) || /^ {0,3}#{1,6}\s+/.test(rl) || /^ {0,3}&gt;/.test(rl)) break;
          rows.push(splitTableRow(rl));
          i++;
        }
        const ths = [];
        for (let c = 0; c < cols; c++) {
          const al = aligns[c] ? ` style="text-align:${aligns[c]}"` : '';
          ths.push(`<th${al}>${formatInline(headers[c] || '', opts)}</th>`);
        }
        const trs = rows.map(r => {
          const tds = [];
          for (let c = 0; c < cols; c++) {
            const al = aligns[c] ? ` style="text-align:${aligns[c]}"` : '';
            tds.push(`<td${al}>${formatInline(r[c] || '', opts)}</td>`);
          }
          return `<tr>${tds.join('')}</tr>`;
        }).join('');
        out.push(`<div class="md-tbl-wrap"><table class="md-tbl"><thead><tr>${ths.join('')}</tr></thead>${trs ? `<tbody>${trs}</tbody>` : ''}</table></div>`);
        continue;
      }
    }

    // 5) Linha horizontal --- / *** / ___
    if (isHr(ln)) {
      out.push('<hr class="md-hr">');
      i++;
      continue;
    }

    // 6) Citação >
    if (/^ {0,3}&gt;/.test(ln)) {
      const qLines = [];
      while (i < lines.length && /^ {0,3}&gt;/.test(lines[i])) {
        qLines.push(lines[i].replace(/^ {0,3}&gt; ?/, ''));
        i++;
      }
      const inner = depth < 6
        ? renderBlocks(qLines, opts, depth + 1)
        : `<p class="md-p">${qLines.map(l => formatInline(l, opts)).join('<br>')}</p>`;
      out.push(`<blockquote class="md-bq">${inner}</blockquote>`);
      continue;
    }

    // 7) Listas (- * + e numeradas) com aninhamento por indentação (2+ espaços) e checklists
    const firstItem = matchListItem(ln);
    if (firstItem) {
      const stack = [];
      const openList = (tag, indent, start) => {
        const cls = tag === 'ul' ? 'md-ul' : 'md-ol';
        const st = tag === 'ol' && start && start !== 1 ? ` start="${start}"` : '';
        out.push(`<${tag} class="${cls}"${st}>`);
        stack.push({ tag, indent, liOpen: false });
      };
      const closeTop = () => {
        const top = stack.pop();
        if (!top) return;
        if (top.liOpen) out.push('</li>');
        out.push(`</${top.tag}>`);
      };

      while (i < lines.length) {
        const cur = lines[i];
        if (!cur.trim()) {
          // permite uma linha em branco dentro da lista se a próxima continuar a lista
          if (i + 1 < lines.length && matchListItem(lines[i + 1])) { i++; continue; }
          break;
        }
        const item = matchListItem(cur);
        if (!item) {
          // continuação indentada do item atual
          const exp = cur.replace(/^\t+/, t => '  '.repeat(t.length));
          const lead = (exp.match(/^ */) || [''])[0].length;
          if (stack.length && stack[stack.length - 1].liOpen && lead >= stack[stack.length - 1].indent + 2 && !isFenceOpen(cur)) {
            out.push('<br>' + formatInline(cur.trim(), opts));
            i++;
            continue;
          }
          break;
        }

        if (!stack.length) {
          openList(item.tag, item.indent, item.start);
        } else {
          let top = stack[stack.length - 1];
          if (item.indent >= top.indent + 2) {
            // aninha dentro do <li> atual
            openList(item.tag, item.indent, item.start);
          } else {
            while (stack.length > 1 && item.indent < stack[stack.length - 1].indent) {
              closeTop();
            }
            top = stack[stack.length - 1];
            if (item.tag !== top.tag) {
              closeTop();
              openList(item.tag, item.indent, item.start);
            } else if (top.liOpen) {
              out.push('</li>');
              top.liOpen = false;
            }
          }
        }

        const top = stack[stack.length - 1];
        if (item.task !== null) {
          const chk = item.task ? ' checked' : '';
          const lbl = item.task ? 'Concluído' : 'Pendente';
          out.push(`<li class="md-task"><input type="checkbox" class="md-ck" disabled${chk} aria-label="${lbl}"><span class="md-task-t">${formatInline(item.text, opts)}</span>`);
        } else {
          out.push(`<li>${formatInline(item.text, opts)}`);
        }
        top.liOpen = true;
        i++;
      }

      while (stack.length) closeTop();
      continue;
    }

    // 8) Parágrafo (agrupa linhas seguidas até linha em branco ou início de outro bloco)
    const pLines = [];
    while (i < lines.length) {
      if (pLines.length > 0 && isBlockStart(lines, i, opts)) break;
      pLines.push(lines[i]);
      i++;
    }
    const pHtml = pLines.map(l => formatInline(l.replace(/  $/, ''), opts)).join('<br>');
    out.push(`<p class="md-p">${pHtml}</p>`);
  }

  return out.join('');
}

export function renderMarkdown(texto, opts = {}) {
  const clean = semTitulo(texto).replace(/[\x00\x01]/g, '').replace(/\r\n?/g, '\n');
  if (!clean) return '';
  const escaped = esc(clean);
  const lines = escaped.split('\n');
  return renderBlocks(lines, opts, 0);
}

// Renderização simples para mensagens do dono: quebras de linha, URLs clicáveis e cartões de arquivo.
export function renderPlainWithFiles(texto, opts = {}) {
  const clean = String(texto ?? '').replace(/[\x00\x01]/g, '').replace(/\r\n?/g, '\n');
  if (!clean) return '';
  const escaped = esc(clean);
  const lines = escaped.split('\n');
  const out = [];
  let i = 0;

  const fmtPlainLine = line => {
    const tokens = [];
    const hold = html => `\x01P${tokens.push(html) - 1}\x01`;
    let s = line;
    if (opts && typeof opts.arquivo === 'function') {
      ARQ_MARKER_RE.lastIndex = 0;
      s = s.replace(ARQ_MARKER_RE, (_, id) => hold(String(opts.arquivo(id) || '')));
    }
    s = s.replace(/(?:https?:\/\/|mailto:)[^\s<>"'\x01]+/gi, rawUrl => {
      const [url, trail] = splitAutoLinkTrail(rawUrl);
      if (!isSafeUrl(url)) return rawUrl;
      const label = url.startsWith('mailto:') ? url.slice(7) : url;
      return hold(`<a class="md-link" href="${url}" target="_blank" rel="noopener noreferrer">${label}</a>`) + trail;
    });
    return s.replace(/\x01P(\d+)\x01/g, (_, k) => tokens[+k] ?? '');
  };

  while (i < lines.length) {
    const ln = lines[i];
    if (opts && typeof opts.arquivo === 'function' && ONLY_MARKERS_RE.test(ln)) {
      const ids = [];
      while (i < lines.length) {
        if (ONLY_MARKERS_RE.test(lines[i])) {
          ids.push(...extractMarkerIds(lines[i]));
          i++;
        } else if (!lines[i].trim() && i + 1 < lines.length && ONLY_MARKERS_RE.test(lines[i + 1])) {
          i++;
        } else {
          break;
        }
      }
      out.push(renderMarkerSequence(ids, opts));
      continue;
    }
    if (!ln.trim()) {
      if (out.length && out[out.length - 1] !== '<div class="hm-sp"></div>') out.push('<div class="hm-sp"></div>');
      i++;
      continue;
    }
    out.push(`<div class="hm-ln">${fmtPlainLine(ln)}</div>`);
    i++;
  }
  return out.join('');
}
