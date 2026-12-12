// Minha Vida · Hermes (agente de IA no computador do dono e painel de uso dos planos).
import { MV } from '../api.js';
import { $, esc, pad } from './base.js';
import { empty, ic } from './identidade.js';
import { gRefresh } from './google.js';
import { connect } from './armazenamento.js';
import { buzz, ph, route } from './ajudantes.js';
import { V } from './telas.js';
import { render } from './zzz.js';
import { closeLayer, sheet, toast } from './dialogos.js';
import { renderMarkdown, renderPlainWithFiles } from './markdown.js';
import {
  fileIconKind, fileTypeLabel, fileUrl, fmtBytes, hmCloseViewer, hmOpenViewer, hmSetViewerMdOpts,
  hmSvg, hmViewerCopy, hmViewerIsOpen, hmViewerRetry, hmViewerSetTab, hmViewerShare,
  hmViewerToggleWrap, hmViewerToggleZoom, initViewerListeners, isDisplayImage, MAX_ANEXOS,
  MAX_ARQUIVO, prepareUploadFile, renderViewerDOM, uploadFileXHR,
} from './hermes-arquivos.js';

export {
  hmCloseViewer, hmViewerCopy, hmViewerIsOpen, hmViewerRetry, hmViewerSetTab,
  hmViewerShare, hmViewerToggleWrap, hmViewerToggleZoom,
};

const USO_KEY = 'mv.hermes.uso';
const RUNS_KEY = 'mv.hermes.runs';
const CONV_KEY = 'mv.hermes.conv';
const POLL_MS = 60000;

const ATALHOS = [
  'Resumo do meu dia',
  'Planeje minha semana',
  'Analise meus gastos do mês',
  'O que tenho de atrasado?',
];

const FERRAMENTAS = {
  terminal: { nome: 'terminal', fazendo: 'Usando terminal' },
  bash: { nome: 'terminal', fazendo: 'Usando terminal' },
  shell: { nome: 'terminal', fazendo: 'Usando terminal' },
  read_file: { nome: 'leitura de arquivo', fazendo: 'Lendo arquivo' },
  write_file: { nome: 'escrita de arquivo', fazendo: 'Escrevendo arquivo' },
  edit_file: { nome: 'edição de arquivo', fazendo: 'Editando arquivo' },
  patch: { nome: 'edição de arquivo', fazendo: 'Editando arquivo' },
  search_files: { nome: 'busca em arquivos', fazendo: 'Buscando em arquivos' },
  list_files: { nome: 'arquivos', fazendo: 'Listando arquivos' },
  browser_exec: { nome: 'navegador', fazendo: 'Usando navegador' },
  browser_navigate: { nome: 'navegador', fazendo: 'Abrindo página no navegador' },
  browser_snapshot: { nome: 'navegador', fazendo: 'Lendo página no navegador' },
  browser_click: { nome: 'navegador', fazendo: 'Interagindo no navegador' },
  web_search: { nome: 'pesquisa', fazendo: 'Pesquisando na web' },
  web_extract: { nome: 'leitura de página', fazendo: 'Lendo página' },
  fetch: { nome: 'web', fazendo: 'Consultando endereço' },
  memory: { nome: 'memória', fazendo: 'Consultando memória' },
  execute_code: { nome: 'código', fazendo: 'Executando código' },
  delegate_task: { nome: 'subagente', fazendo: 'Delegando tarefa' },
  schedule_cronjob: { nome: 'agendamento', fazendo: 'Agendando tarefa' },
  vision_analyze: { nome: 'imagem', fazendo: 'Analisando imagem' },
};

const ACAO_TXT = {
  criar: 'Criou',
  editar: 'Editou',
  apagar: 'Apagou',
  marcar: 'Marcou',
  desmarcar: 'Desmarcou',
  pagar: 'Pagou',
  despagar: 'Desmarcou pagamento de',
  desfazer: 'Desfez alteração em',
};

const MOD_COR = {
  tasks: 'crimson',
  notes: 'lav',
  events: 'azure',
  gcal: 'azure',
  habits: 'cyan',
  bills: 'gold',
  tx: 'gold',
};

const hm = {
  status: null,
  statusLoading: false,
  statusErr: '',
  lastStatusAt: 0,
  bgTried: false,
  pollTimer: null,

  convs: [],
  convsLoaded: false,
  convsLoading: false,
  convsErr: '',

  convId: null,
  convLoading: false,
  convErr: '',
  msgsByConv: {},
  draftByConv: {},
  filesByConv: {},
  filesCheckedAt: {},
  filesLoading: {},
  filesLastReqAt: {},
  filesTimer: {},
  unknownSeenAt: {},
  pendingAtts: [],
  runs: {}, // { [convId]: { runId, es, desde, inicio, msg, stopping, lastId, tentativas, timer } }
  resuming: {}, // conversas com retomada em andamento (evita duas bolhas para a mesma resposta)
  sending: false,
};

const isMobile = () => matchMedia('(max-width: 760px)').matches || matchMedia('(pointer: coarse)').matches;

/* ---------- chamadas ao servidor ---------- */
async function hmReq(method, path, body) {
  let r;
  try {
    const opts = { method, credentials: 'same-origin' };
    if (body !== undefined) {
      opts.headers = { 'content-type': 'application/json' };
      opts.body = JSON.stringify(body);
    }
    r = await fetch(path, opts);
  } catch {
    const e = new Error('Sem conexão com a internet.');
    e.code = 'offline';
    throw e;
  }
  let j = null;
  try { j = await r.json(); } catch {}
  if (!r.ok) {
    const msg = (j && j.error && j.error.message) || `Erro ao falar com o servidor (${r.status}).`;
    const e = new Error(msg);
    e.code = (j && j.error && j.error.code) || ('http_' + r.status);
    e.status = r.status;
    throw e;
  }
  return j || {};
}

/* ---------- cache local de uso e execuções em andamento ---------- */
function readCachedUso() {
  try {
    const v = JSON.parse(localStorage.getItem(USO_KEY) || 'null');
    if (v && typeof v === 'object') return v;
  } catch {}
  return null;
}

function saveCachedUso(data) {
  hm.status = data;
  try { localStorage.setItem(USO_KEY, JSON.stringify(data)); } catch {}
}

function readStoredRuns() {
  try {
    const v = JSON.parse(sessionStorage.getItem(RUNS_KEY) || '{}');
    return v && typeof v === 'object' ? v : {};
  } catch { return {}; }
}

function setStoredRun(convId, runId, desde, inicio) {
  try {
    const all = readStoredRuns();
    if (runId) all[convId] = { run_id: runId, desde: desde || Date.now(), inicio: inicio || '' };
    else delete all[convId];
    sessionStorage.setItem(RUNS_KEY, JSON.stringify(all));
  } catch {}
}

function saveOpenConv(id) {
  try {
    if (id) sessionStorage.setItem(CONV_KEY, id);
    else sessionStorage.removeItem(CONV_KEY);
  } catch {}
}

function readOpenConv() {
  try { return sessionStorage.getItem(CONV_KEY) || null; } catch { return null; }
}

/* ---------- formatação de tempo, uso e ferramentas ---------- */
function fmtPct(v) {
  const n = Math.max(0, Math.min(100, Number(v) || 0));
  return Number.isInteger(n) ? `${n}%` : `${n.toFixed(1).replace('.', ',')}%`;
}

function barLevel(v) {
  const n = Number(v) || 0;
  if (n > 85) return 'high';
  if (n > 60) return 'warn';
  return 'ok';
}

function fmtRenova(iso) {
  if (!iso) return '';
  const t = Date.parse(iso);
  if (!Number.isFinite(t)) return '';
  const now = Date.now();
  const diff = t - now;
  if (diff <= 0) return 'Renova em breve';
  const dt = new Date(t);
  const hj = new Date(now);
  if (dt.getFullYear() === hj.getFullYear() && dt.getMonth() === hj.getMonth() && dt.getDate() === hj.getDate()) {
    return `Renova às ${pad(dt.getHours())}:${pad(dt.getMinutes())}`;
  }
  const totMin = Math.max(1, Math.round(diff / 60000));
  const d = Math.floor(totMin / 1440);
  const h = Math.floor((totMin % 1440) / 60);
  const m = totMin % 60;
  if (d > 0) return h > 0 ? `Renova em ${d} d ${h} h` : `Renova em ${d} d`;
  if (h > 0) return m > 0 ? `Renova em ${h} h ${m} min` : `Renova em ${h} h`;
  return `Renova em ${m} min`;
}

function fmtAtualizado(iso) {
  const t = Date.parse(iso);
  if (!Number.isFinite(t)) return { txt: '', stale: false };
  const min = Math.max(0, Math.floor((Date.now() - t) / 60000));
  const stale = min > 30;
  if (min < 1) return { txt: 'Atualizado agora', stale: false };
  if (min < 60) return { txt: `Atualizado há ${min} min`, stale };
  const h = Math.floor(min / 60);
  const rm = min % 60;
  if (h < 24) return { txt: `Atualizado há ${h} h${rm ? ` ${rm} min` : ''}`, stale };
  const d = Math.floor(h / 24);
  return { txt: `Atualizado há ${d} d`, stale };
}

function fmtMsgHora(ms) {
  if (!ms) return '';
  const d = new Date(ms);
  if (isNaN(d.getTime())) return '';
  const hj = new Date();
  const hhmm = `${pad(d.getHours())}:${pad(d.getMinutes())}`;
  if (d.getFullYear() === hj.getFullYear() && d.getMonth() === hj.getMonth() && d.getDate() === hj.getDate()) return hhmm;
  return `${pad(d.getDate())}/${pad(d.getMonth() + 1)} ${hhmm}`;
}

function fmtConvTempo(ms) {
  if (!ms) return '';
  const d = new Date(ms);
  if (isNaN(d.getTime())) return '';
  const hj = new Date();
  if (d.getFullYear() === hj.getFullYear() && d.getMonth() === hj.getMonth() && d.getDate() === hj.getDate()) {
    return `${pad(d.getHours())}:${pad(d.getMinutes())}`;
  }
  return `${pad(d.getDate())}/${pad(d.getMonth() + 1)}`;
}

function toolLabel(name) {
  const k = String(name || '').trim();
  return (FERRAMENTAS[k] && FERRAMENTAS[k].nome) || k;
}

function toolDoing(name) {
  const k = String(name || '').trim();
  return ((FERRAMENTAS[k] && FERRAMENTAS[k].fazendo) || `Usando ${k || 'ferramenta'}`) + '…';
}

function fmtToolsLine(list) {
  if (!Array.isArray(list) || !list.length) return '';
  const uniq = [];
  for (const raw of list) {
    const lbl = toolLabel(raw);
    if (lbl && !uniq.includes(lbl)) uniq.push(lbl);
  }
  return uniq.length ? `Usou: ${uniq.join(', ')}` : '';
}

function fmtMudanca(m) {
  const verbo = ACAO_TXT[m.acao] || (m.acao ? m.acao[0].toUpperCase() + m.acao.slice(1) : 'Alterou');
  const tipo = m.modulo === 'gcal' ? 'evento na agenda' : (m.tipo || m.modulo || 'item');
  const titulo = m.titulo ? `: ${m.titulo}` : '';
  const desf = m.desfeita ? ' (desfeita)' : '';
  return `${verbo} ${tipo}${titulo}${desf}`;
}

/* ---------- arquivos da conversa, cartões e anexos ---------- */
function setConvFiles(cid, arr) {
  if (!cid) return;
  const map = {};
  for (const a of Array.isArray(arr) ? arr : []) {
    if (a && a.id) map[a.id] = a;
  }
  hm.filesByConv[cid] = map;
  hm.filesCheckedAt[cid] = Date.now();
}

function addConvFile(cid, meta) {
  if (!cid || !meta || !meta.id) return;
  if (!hm.filesByConv[cid]) hm.filesByConv[cid] = {};
  hm.filesByConv[cid][meta.id] = meta;
}

function getConvFile(cid, id) {
  return (cid && hm.filesByConv[cid] && hm.filesByConv[cid][id]) || null;
}

function findAnyFile(id) {
  const cur = getConvFile(hm.convId, id);
  if (cur) return cur;
  for (const map of Object.values(hm.filesByConv)) {
    if (map && map[id]) return map[id];
  }
  return null;
}

function convFilesList(cid) {
  const map = (cid && hm.filesByConv[cid]) || {};
  return Object.values(map).sort((a, b) => (b.criado || 0) - (a.criado || 0));
}

function updateFilesBadgeDOM() {
  const btn = $('.hm-files-btn');
  if (!btn || !hm.convId) return;
  const n = convFilesList(hm.convId).length;
  let b = btn.querySelector('.hm-fbadge');
  if (n > 0) {
    if (!b) {
      b = document.createElement('span');
      b.className = 'hm-fbadge';
      btn.appendChild(b);
    }
    b.textContent = n > 99 ? '99+' : String(n);
  } else if (b) {
    b.remove();
  }
}

function patchMsgsOnlyDOM(cid) {
  if (route() !== 'hermes' || hm.convId !== cid) return;
  const box = $('#hm-msgs');
  if (!box) return;
  const msgs = hm.msgsByConv[cid] || [];
  if (!msgs.length) return;
  const near = box.scrollHeight - box.scrollTop - box.clientHeight < 130;
  const prevTop = box.scrollTop;
  box.innerHTML = msgs.map(m => msgBubbleHTML(m, cid)).join('');
  if (near) scrollMsgsBottom(true);
  else box.scrollTop = prevTop;
  updateFilesBadgeDOM();
}

export async function hmLoadFiles(cid, force = false) {
  if (!cid) return;
  if (hm.filesLoading[cid]) return;
  const now = Date.now();
  const elapsed = now - (hm.filesLastReqAt[cid] || 0);
  if (!force && elapsed < 3000) {
    if (!hm.filesTimer[cid]) {
      hm.filesTimer[cid] = setTimeout(() => {
        delete hm.filesTimer[cid];
        hmLoadFiles(cid, false);
      }, 3000 - elapsed);
    }
    return;
  }
  if (hm.filesTimer[cid]) {
    clearTimeout(hm.filesTimer[cid]);
    delete hm.filesTimer[cid];
  }
  hm.filesLoading[cid] = true;
  hm.filesLastReqAt[cid] = Date.now();
  try {
    const r = await hmReq('GET', '/api/hermes/conversas/' + encodeURIComponent(cid) + '/arquivos');
    setConvFiles(cid, r.arquivos || []);
  } catch {
    hm.filesCheckedAt[cid] = Date.now();
  } finally {
    hm.filesLoading[cid] = false;
    patchMsgsOnlyDOM(cid);
    const fl = $('#hm-files-list');
    if (fl && fl.dataset.cid === cid) fl.innerHTML = filesSheetListHTML(cid);
  }
}

function hmScheduleFilesReload(cid) {
  if (!cid || hm.filesLoading[cid] || hm.filesTimer[cid]) return;
  const elapsed = Date.now() - (hm.filesLastReqAt[cid] || 0);
  const wait = elapsed >= 3000 ? 150 : 3000 - elapsed;
  hm.filesTimer[cid] = setTimeout(() => {
    delete hm.filesTimer[cid];
    hmLoadFiles(cid, false);
  }, wait);
}

function fileCardHTML(cid, id) {
  const f = getConvFile(cid, id);
  if (!f) {
    const key = `${cid || ''}:${id}`;
    if (!hm.unknownSeenAt[key]) hm.unknownSeenAt[key] = Date.now();
    const checked = hm.filesCheckedAt[cid] || 0;
    if (checked >= hm.unknownSeenAt[key] && !hm.filesLoading[cid]) {
      return `<div class="hm-fcard hm-fmiss" aria-label="Arquivo indisponível">
        <span class="hm-fic">${hmSvg('file')}</span>
        <span class="hm-finfo">
          <span class="hm-fname">Arquivo indisponível</span>
          <span class="hm-fmeta">Não encontrado</span>
        </span>
      </div>`;
    }
    hmScheduleFilesReload(cid);
    return `<div class="hm-fcard hm-fload" aria-label="Carregando arquivo">
      <span class="hm-pulse"></span>
      <span class="hm-finfo">
        <span class="hm-fname">Carregando arquivo…</span>
      </span>
    </div>`;
  }
  if (isDisplayImage(f.tipo)) {
    return `<button type="button" class="hm-fimg" data-act="hmview" data-id="${esc(f.id)}" aria-label="Abrir imagem ${esc(f.nome)}">
      <img src="${fileUrl(f.id)}" loading="lazy" alt="${esc(f.nome)}">
    </button>`;
  }
  const kind = fileIconKind(f.tipo, f.nome);
  return `<button type="button" class="hm-fcard" data-act="hmview" data-id="${esc(f.id)}" aria-label="Abrir arquivo ${esc(f.nome)}">
    <span class="hm-fic hm-ic-${esc(kind)}">${hmSvg(kind)}</span>
    <span class="hm-finfo">
      <span class="hm-fname" title="${esc(f.nome)}">${esc(f.nome)}</span>
      <span class="hm-fmeta">${esc(fileTypeLabel(f.tipo, f.nome))} · ${esc(fmtBytes(f.tamanho))}</span>
    </span>
  </button>`;
}

function mdOptsFor(cid) {
  return {
    arquivo: id => fileCardHTML(cid, id),
    isImage: id => {
      const f = getConvFile(cid, id);
      return !!(f && isDisplayImage(f.tipo));
    },
  };
}

export async function hmViewFile(id) {
  if (!id) return;
  if ($('#layer').innerHTML) closeLayer();
  let meta = findAnyFile(id);
  if (!meta && hm.convId) {
    await hmLoadFiles(hm.convId, true);
    meta = findAnyFile(id);
  }
  if (!meta) {
    meta = { id, nome: 'Arquivo indisponível', tipo: 'application/octet-stream', tamanho: 0, origem: 'hermes', criado: 0, missing: true };
  }
  hmOpenViewer(meta);
}

function filesSheetListHTML(cid) {
  const list = convFilesList(cid);
  if (!list.length) {
    return `<p class="meta hm-flist-empty">Nenhum arquivo nesta conversa ainda.</p>`;
  }
  return list.map(f => {
    const img = isDisplayImage(f.tipo);
    const kind = fileIconKind(f.tipo, f.nome);
    const quem = f.origem === 'dono' ? 'Você' : 'Hermes';
    const hora = f.criado ? ` · ${fmtMsgHora(f.criado)}` : '';
    return `<button type="button" class="hm-flist-item" data-act="hmview" data-id="${esc(f.id)}">
      ${img
        ? `<span class="hm-flist-th"><img src="${fileUrl(f.id)}" loading="lazy" alt=""></span>`
        : `<span class="hm-fic hm-ic-${esc(kind)}">${hmSvg(kind)}</span>`}
      <span class="hm-finfo">
        <span class="hm-fname">${esc(f.nome)}</span>
        <span class="hm-fmeta">${esc(quem)} · ${esc(fileTypeLabel(f.tipo, f.nome))} · ${esc(fmtBytes(f.tamanho))}${esc(hora)}</span>
      </span>
    </button>`;
  }).join('');
}

export function hmOpenFilesSheet() {
  const cid = hm.convId;
  if (!cid) return;
  const c = convById(cid);
  $('#layer').innerHTML = sheet(`
    <h2>Arquivos da conversa</h2>
    ${c && c.titulo ? `<p class="meta" style="margin:-6px 0 0">${esc(c.titulo)}</p>` : ''}
    <div id="hm-files-list" class="hm-flist" data-cid="${esc(cid)}">${filesSheetListHTML(cid)}</div>
    <div class="btns"><span class="sp"></span><button type="button" class="btn pri" data-act="close">Fechar</button></div>
  `, 'Arquivos da conversa');
  hmLoadFiles(cid, true);
}

export function hmCopyCode(btn) {
  const code = btn && btn.closest('.md-code-wrap') && btn.closest('.md-code-wrap').querySelector('code');
  if (!code) return;
  const txt = code.textContent || '';
  if (!navigator.clipboard || !navigator.clipboard.writeText) {
    toast('Não foi possível copiar neste navegador.');
    return;
  }
  navigator.clipboard.writeText(txt).then(() => {
    toast('Copiado');
    if (btn.isConnected) {
      btn.textContent = 'Copiado';
      setTimeout(() => { if (btn.isConnected) btn.textContent = 'Copiar'; }, 1800);
    }
  }).catch(() => toast('Não foi possível copiar.'));
}

/* ---------- anexos pendentes no compositor ---------- */
function clearPendingAtts() {
  for (const a of hm.pendingAtts) {
    if (a.abort) a.abort();
    if (a.previewUrl) try { URL.revokeObjectURL(a.previewUrl); } catch {}
  }
  hm.pendingAtts = [];
}

function pendingAttsHTML() {
  if (!hm.pendingAtts.length) return '';
  return hm.pendingAtts.map(a => {
    const up = a.status === 'prep' || a.status === 'up';
    const err = a.status === 'err';
    const kind = fileIconKind(a.tipo, a.nome);
    const sub = err
      ? a.error || 'Erro ao enviar'
      : up
        ? (a.status === 'prep' ? 'Preparando…' : `Enviando ${a.progress}%`)
        : fmtBytes(a.tamanho);
    return `<div class="hm-att${err ? ' err' : ''}${up ? ' up' : ''}" data-lid="${esc(a.localId)}">
      ${a.previewUrl
        ? `<img class="hm-att-th" src="${esc(a.previewUrl)}" alt="">`
        : `<span class="hm-att-ic hm-ic-${esc(kind)}">${hmSvg(kind)}</span>`}
      <span class="hm-att-info">
        <span class="hm-att-nm" title="${esc(a.nome)}">${esc(a.nome)}</span>
        <span class="hm-att-sub">${esc(sub)}</span>
      </span>
      <button type="button" class="hm-att-x" data-act="hmattdel" data-lid="${esc(a.localId)}" aria-label="Remover anexo ${esc(a.nome)}">${hmSvg('x')}</button>
      ${up ? `<i class="hm-att-prog" style="width:${Math.max(4, a.progress || 0)}%"></i>` : ''}
    </div>`;
  }).join('');
}

function updateSendBtnState() {
  const btn = $('#hm-send-btn');
  const hint = $('#hm-att-hint');
  const inp = $('#hm-input');
  const uploading = hm.pendingAtts.some(a => a.status === 'prep' || a.status === 'up');
  const hasReady = hm.pendingAtts.some(a => a.status === 'ready' && a.fileId);
  const txt = inp ? inp.value.trim() : (hm.draftByConv[hm.convId] || '').trim();
  if (hint) hint.hidden = !uploading;
  if (!btn) return;
  btn.disabled = hm.sending || uploading || (!txt && !hasReady);
  if (uploading) {
    btn.title = 'Enviando anexos…';
    btn.setAttribute('aria-label', 'Enviando anexos…');
    const sp = btn.querySelector('span');
    if (sp) sp.textContent = 'Enviando…';
  } else {
    btn.removeAttribute('title');
    btn.setAttribute('aria-label', 'Enviar mensagem');
    const sp = btn.querySelector('span');
    if (sp) sp.textContent = 'Enviar';
  }
}

function patchComposerAttsDOM() {
  const bar = $('#hm-att-bar');
  if (bar) {
    bar.innerHTML = pendingAttsHTML();
    bar.hidden = !hm.pendingAtts.length;
  }
  updateSendBtnState();
}

function patchChipProgressDOM(chip) {
  const escId = typeof CSS !== 'undefined' && CSS.escape ? CSS.escape(chip.localId) : chip.localId;
  const el = document.querySelector(`.hm-att[data-lid="${escId}"]`);
  if (!el) return;
  const sub = el.querySelector('.hm-att-sub');
  if (sub) sub.textContent = `Enviando ${chip.progress}%`;
  const prog = el.querySelector('.hm-att-prog');
  if (prog) prog.style.width = `${Math.max(4, chip.progress)}%`;
}

export async function hmTriggerAttach() {
  if (!hm.convId) {
    const created = await hmNewConv();
    if (!created) return;
  }
  const inp = $('#hm-file-in');
  if (inp) inp.click();
}

async function uploadChip(chip, rawFile) {
  const prep = await prepareUploadFile(rawFile);
  if (!hm.pendingAtts.includes(chip)) return;
  chip.nome = prep.nome;
  chip.tipo = prep.tipo;
  chip.tamanho = prep.blob.size;
  if (!prep.blob.size) {
    chip.status = 'err';
    chip.error = 'Arquivo vazio.';
    patchComposerAttsDOM();
    return;
  }
  if (prep.blob.size > MAX_ARQUIVO) {
    chip.status = 'err';
    chip.error = 'Grande demais (máx. 20 MB)';
    patchComposerAttsDOM();
    return;
  }
  chip.status = 'up';
  chip.progress = 2;
  patchComposerAttsDOM();
  const req = uploadFileXHR(chip.convId, prep.blob, chip.nome, chip.tipo, pct => {
    chip.progress = pct;
    patchChipProgressDOM(chip);
  });
  chip.abort = req.abort;
  try {
    const meta = await req.promise;
    if (!hm.pendingAtts.includes(chip)) return;
    chip.abort = null;
    chip.status = 'ready';
    chip.progress = 100;
    chip.fileId = meta.id;
    chip.meta = meta;
    chip.nome = meta.nome;
    chip.tipo = meta.tipo;
    chip.tamanho = meta.tamanho;
    addConvFile(chip.convId, meta);
    patchComposerAttsDOM();
    updateFilesBadgeDOM();
  } catch (e) {
    if (e && e.aborted) return;
    if (!hm.pendingAtts.includes(chip)) return;
    chip.abort = null;
    chip.status = 'err';
    chip.error = (e && e.message) || 'Falha ao enviar.';
    patchComposerAttsDOM();
  }
}

export async function hmAddFiles(fileList) {
  let files = Array.from(fileList || []).filter(Boolean);
  if (!files.length) return;
  let cid = hm.convId;
  if (!cid) {
    const created = await hmNewConv();
    if (!created) return;
    cid = created.id;
  }
  if (hm.runs[cid]) {
    toast('Aguarde a resposta atual terminar para anexar arquivos.');
    return;
  }
  const avail = MAX_ANEXOS - hm.pendingAtts.length;
  if (avail <= 0) {
    toast(`Máximo de ${MAX_ANEXOS} anexos por mensagem.`);
    return;
  }
  if (files.length > avail) {
    toast(`Máximo de ${MAX_ANEXOS} anexos por mensagem.`);
    files = files.slice(0, avail);
  }

  let added = false;
  for (const file of files) {
    const origType = (file.type || 'application/octet-stream').toLowerCase();
    const resizable = origType === 'image/jpeg' || origType === 'image/png' || origType === 'image/webp';
    const nome = file.name || (origType.startsWith('image/') ? `imagem-${pad(new Date().getHours())}${pad(new Date().getMinutes())}${pad(new Date().getSeconds())}.png` : 'arquivo');
    if (!file.size) {
      toast(`Arquivo vazio: ${nome}`);
      continue;
    }
    if (!resizable && file.size > MAX_ARQUIVO) {
      toast(`Arquivo grande demais (máximo 20 MB): ${nome}`);
      continue;
    }
    const localId = 'att-' + Date.now().toString(36) + '-' + Math.random().toString(36).slice(2, 6);
    const previewUrl = isDisplayImage(origType) ? URL.createObjectURL(file) : '';
    const chip = {
      localId,
      convId: cid,
      nome,
      tipo: origType,
      tamanho: file.size,
      previewUrl,
      status: 'prep',
      progress: 0,
      error: '',
      fileId: null,
      meta: null,
      abort: null,
    };
    hm.pendingAtts.push(chip);
    added = true;
    uploadChip(chip, file);
  }
  if (added) {
    // esconde os atalhos iniciais se já temos anexo
    const chips = $('.hm-chips');
    if (chips) chips.remove();
    patchComposerAttsDOM();
  }
}

export function hmRemoveAtt(localId) {
  const idx = hm.pendingAtts.findIndex(a => a.localId === localId);
  if (idx < 0) return;
  const [chip] = hm.pendingAtts.splice(idx, 1);
  if (chip.abort) chip.abort();
  if (chip.previewUrl) try { URL.revokeObjectURL(chip.previewUrl); } catch {}
  if (chip.fileId) {
    if (hm.filesByConv[chip.convId]) delete hm.filesByConv[chip.convId][chip.fileId];
    hmReq('DELETE', '/api/hermes/arquivos/' + encodeURIComponent(chip.fileId)).catch(() => {});
    updateFilesBadgeDOM();
  }
  patchComposerAttsDOM();
}

/* ---------- status e uso dos planos ---------- */
function statusBadgeHTML() {
  if (hm.statusErr && !hm.status) {
    return `<span class="hm-st off"><i class="hm-dot"></i><span>Sem conexão</span></span>`;
  }
  if (!hm.status) {
    return `<span class="hm-st off"><i class="hm-dot"></i><span>${hm.statusLoading ? 'Verificando…' : 'Sem leitura'}</span></span>`;
  }
  if (hm.status.configurado === false) {
    return `<span class="hm-st off"><i class="hm-dot"></i><span>Hermes não configurado</span></span>`;
  }
  if (hm.status.online) {
    const lat = hm.status.latencia != null ? ` title="Latência: ${esc(hm.status.latencia)} ms"` : '';
    return `<span class="hm-st on"${lat}><i class="hm-dot"></i><span>Online</span></span>`;
  }
  return `<span class="hm-st off"><i class="hm-dot"></i><span>Offline (o computador pode estar desligado)</span></span>`;
}

function usoBodyHTML() {
  const st = hm.status;
  const uso = st && st.uso;
  if (!uso) {
    return `<p class="meta hm-uempty">${hm.statusLoading && !st ? 'Buscando leitura de uso…' : 'Ainda sem leitura de uso'}</p>`;
  }
  const planos = Array.isArray(uso.planos) ? uso.planos : [];
  if (!planos.length) {
    return `<p class="meta hm-uempty">Ainda sem leitura de uso</p>`;
  }
  const upd = fmtAtualizado(uso.coletado);
  return `
    <div class="hm-planos">
      ${planos.map(p => {
        const janelas = Array.isArray(p.janelas) ? p.janelas : [];
        return `<div class="hm-plano">
          <div class="hm-pnome">${esc(p.nome || p.id || 'Plano')}</div>
          ${p.erro
            ? `<p class="hm-perro">${esc(p.erro)}</p>`
            : janelas.length
              ? `<div class="hm-wins">${janelas.map(j => {
                  const pct = Math.max(0, Math.min(100, Number(j.usado) || 0));
                  const lv = barLevel(pct);
                  const ren = fmtRenova(j.renova);
                  return `<div class="hm-win">
                    <div class="hm-whead">
                      <span class="hm-wnome">${esc(j.nome || j.id || 'Janela')}</span>
                      <span class="hm-wpct hm-lv-${lv}">${fmtPct(pct)}</span>
                    </div>
                    <div class="hm-bar" role="progressbar" aria-valuenow="${Math.round(pct)}" aria-valuemin="0" aria-valuemax="100" aria-label="${esc((p.nome || 'Plano') + ' · ' + (j.nome || 'uso'))}">
                      <i class="hm-bar-f hm-lv-${lv}" style="width:${pct}%"></i>
                    </div>
                    ${ren ? `<div class="hm-wren">${esc(ren)}</div>` : ''}
                  </div>`;
                }).join('')}</div>`
              : `<p class="meta hm-uempty">Sem janelas registradas.</p>`}
        </div>`;
      }).join('')}
    </div>
    <div class="hm-ufoot">
      ${upd.txt ? `<span class="hm-uupd${upd.stale ? ' stale' : ''}">${esc(upd.txt)}${upd.stale ? ' · leitura antiga' : ''}</span>` : ''}
      ${hm.statusErr ? `<span class="hm-uwarn">${esc(hm.statusErr)}</span>` : ''}
    </div>`;
}

function patchUsoDOM() {
  const badge = $('#hm-status-badge');
  if (badge) badge.innerHTML = statusBadgeHTML();
  const slot = $('#hm-uso-slot');
  if (slot) slot.innerHTML = usoBodyHTML();
  const btn = $('#hm-refresh-btn');
  if (btn) btn.disabled = hm.statusLoading;
}

export async function hmFetchStatus(opts = {}) {
  if (hm.statusLoading) return hm.status;
  if (!opts.force && hm.lastStatusAt && Date.now() - hm.lastStatusAt < 5000) return hm.status;
  hm.statusLoading = true;
  if (!opts.silent) hm.statusErr = '';
  if (route() === 'hermes') patchUsoDOM();
  try {
    const data = await hmReq('GET', '/api/hermes/status');
    hm.statusErr = '';
    hm.lastStatusAt = Date.now();
    saveCachedUso(data);
  } catch (e) {
    hm.statusErr = e.message || 'Não consegui verificar o status do Hermes.';
    if (!opts.silent && route() === 'hermes' && e.code === 'offline') toast(hm.statusErr);
  } finally {
    hm.statusLoading = false;
    if (route() === 'hermes') patchUsoDOM();
    else if (route() === 'hoje') {
      const card = $('#hm-today-card');
      if (card) {
        const tmp = document.createElement('div');
        tmp.innerHTML = hmTodayCard();
        if (tmp.firstElementChild) card.replaceWith(tmp.firstElementChild);
      }
    }
  }
  return hm.status;
}

function hmStopPoll() {
  if (hm.pollTimer) {
    clearInterval(hm.pollTimer);
    hm.pollTimer = null;
  }
}

function hmStartPoll() {
  hmStopPoll();
  if (route() !== 'hermes' || document.hidden) return;
  hm.pollTimer = setInterval(() => {
    if (route() !== 'hermes' || document.hidden) { hmStopPoll(); return; }
    hmFetchStatus({ silent: true, force: true });
  }, POLL_MS);
}

/* ---------- cartão da tela Hoje ---------- */
export function hmTodayCard() {
  const me = MV.me();
  if (me && me.hermes === false) return '';
  if (!hm.status && !hm.bgTried) {
    hm.bgTried = true;
    setTimeout(() => { hmFetchStatus({ silent: true }); }, 0);
  }
  const uso = hm.status && hm.status.uso;
  const planos = uso && Array.isArray(uso.planos) ? uso.planos : [];
  let body = '';
  if (planos.length) {
    const upd = fmtAtualizado(uso.coletado);
    const resumo = planos.map(p => {
      if (p.erro) return { nome: p.nome || p.id, erro: true, max: null };
      const js = Array.isArray(p.janelas) ? p.janelas : [];
      const max = js.length ? Math.max(...js.map(j => Number(j.usado) || 0)) : null;
      return { nome: p.nome || p.id, erro: false, max };
    });
    const linhaTxt = resumo.map(x => `${x.nome} ${x.erro ? 'erro' : x.max == null ? '—' : fmtPct(x.max)}`).join(' · ');
    body = `<a class="hm-today-link" href="#hermes" aria-label="Planos de IA: ${esc(linhaTxt)}. Abrir Hermes">
      <div class="hm-today-rows">
        ${resumo.map(x => {
          const lv = x.max == null ? 'ok' : barLevel(x.max);
          return `<div class="hm-today-row">
            <span class="hm-today-nm">${esc(x.nome)}</span>
            ${x.erro
              ? `<span class="hm-today-err">Erro na leitura</span>`
              : x.max == null
                ? `<span class="meta">—</span>`
                : `<span class="hm-today-bar"><i class="hm-bar-f hm-lv-${lv}" style="width:${Math.max(0, Math.min(100, x.max))}%"></i></span><b class="hm-today-pct hm-lv-${lv}">${fmtPct(x.max)}</b>`}
          </div>`;
        }).join('')}
      </div>
      ${upd.txt ? `<div class="hm-today-foot${upd.stale ? ' stale' : ''}">${esc(upd.txt)}</div>` : ''}
    </a>`;
  } else {
    body = `<a class="hm-today-link" href="#hermes" aria-label="Abrir Hermes e ver uso dos planos de IA">
      <p class="meta hm-today-empty">${hm.statusLoading ? 'Verificando uso dos planos…' : 'Ainda sem leitura de uso · toque para abrir o Hermes'}</p>
    </a>`;
  }
  return `<section id="hm-today-card" class="card hm-today" style="--c:var(--violet)">
    <div class="ch"><h2>Planos de IA</h2><div class="x"><a class="btn sm" href="#hermes">Abrir</a></div></div>
    ${body}
  </section>`;
}

/* ---------- conversas ---------- */
function convById(id) {
  return hm.convs.find(c => c.id === id) || null;
}

function patchSideDOM() {
  const el = $('#hm-clist');
  if (el) el.innerHTML = convListHTML();
}

function patchChatDOM(opts = {}) {
  const wrap = $('#hm-chat-pane');
  if (!wrap) {
    if (route() === 'hermes') render();
    return;
  }
  const activeId = document.activeElement && document.activeElement.id;
  const selStart = activeId === 'hm-input' ? document.activeElement.selectionStart : null;
  const selEnd = activeId === 'hm-input' ? document.activeElement.selectionEnd : null;
  wrap.innerHTML = chatPaneHTML();
  const shell = $('#hm-shell');
  if (shell) shell.classList.toggle('open', !!hm.convId);
  if (opts.scroll) scrollMsgsBottom(true);
  const inp = $('#hm-input');
  if (inp) {
    hmResizeInput(inp);
    if (activeId === 'hm-input' && !opts.blur) {
      inp.focus();
      if (selStart != null && selEnd != null) {
        try { inp.setSelectionRange(selStart, selEnd); } catch {}
      }
    }
  }
}

function scrollMsgsBottom(force) {
  const box = $('#hm-msgs');
  if (!box) return;
  const near = box.scrollHeight - box.scrollTop - box.clientHeight < 130;
  if (force || near) {
    requestAnimationFrame(() => {
      if (box.isConnected) box.scrollTop = box.scrollHeight;
    });
  }
}

function patchLiveBubbleDOM(cid, msg) {
  if (route() !== 'hermes' || hm.convId !== cid) return;
  const safeId = typeof CSS !== 'undefined' && CSS.escape ? CSS.escape(msg.id) : String(msg.id).replace(/"/g, '\\"');
  const el = document.querySelector(`.hm-msg[data-mid="${safeId}"]`);
  if (!el) { patchChatDOM({ scroll: true }); return; }
  const box = $('#hm-msgs');
  const near = !box || (box.scrollHeight - box.scrollTop - box.clientHeight < 130);
  el.classList.toggle('live', !!msg.live);
  if (msg.live) {
    el.setAttribute('aria-live', 'polite');
    el.setAttribute('aria-busy', 'true');
  } else {
    el.removeAttribute('aria-busy');
  }
  el.innerHTML = msgBubbleInnerHTML(msg, cid);
  if (near) scrollMsgsBottom(true);
}

export async function hmLoadConvs(silent) {
  if (hm.convsLoading) return;
  hm.convsLoading = true;
  if (!silent) hm.convsErr = '';
  if (route() === 'hermes') patchSideDOM();
  try {
    const r = await hmReq('GET', '/api/hermes/conversas');
    hm.convs = Array.isArray(r.conversas) ? r.conversas : [];
    hm.convsLoaded = true;
    hm.convsErr = '';
    const saved = readOpenConv();
    const storedRuns = readStoredRuns();
    const runningId = Object.keys(storedRuns).find(id => convById(id));
    if (hm.convId && !convById(hm.convId)) {
      clearPendingAtts();
      hmCloseViewer();
      hm.convId = null;
      saveOpenConv(null);
    }
    if (!hm.convId) {
      if (saved && convById(saved)) {
        hmOpenConv(saved, true);
      } else if (runningId) {
        hmOpenConv(runningId, true);
      } else if (!isMobile() && hm.convs.length) {
        hmOpenConv(hm.convs[0].id, true);
      }
    }
  } catch (e) {
    hm.convsErr = e.message || 'Não consegui carregar as conversas.';
  } finally {
    hm.convsLoading = false;
    if (route() === 'hermes') patchSideDOM();
  }
}

export async function hmNewConv() {
  try {
    const c = await hmReq('POST', '/api/hermes/conversas', {});
    const item = { id: c.id, titulo: c.titulo || 'Nova conversa', criada: c.criada || Date.now(), atualizada: c.atualizada || Date.now() };
    clearPendingAtts();
    hmCloseViewer();
    hm.convs = [item, ...hm.convs.filter(x => x.id !== item.id)];
    hm.msgsByConv[item.id] = [];
    hm.filesByConv[item.id] = {};
    hm.filesCheckedAt[item.id] = Date.now();
    hm.convId = item.id;
    hm.convErr = '';
    saveOpenConv(item.id);
    buzz(5);
    if (route() === 'hermes') {
      patchSideDOM();
      patchChatDOM({ scroll: true });
      const inp = $('#hm-input');
      if (inp && !isMobile()) inp.focus();
    }
    return item;
  } catch (e) {
    toast(e.message || 'Não consegui criar a conversa.');
    return null;
  }
}

export async function hmOpenConv(id, keepOpen) {
  if (!id) return;
  if (hm.convId !== id) {
    clearPendingAtts();
    hmCloseViewer();
  }
  hm.convId = id;
  hm.convErr = '';
  saveOpenConv(id);
  if (route() === 'hermes') {
    patchSideDOM();
    patchChatDOM({ scroll: true });
  }
  await hmLoadMessages(id);
  await hmCheckResume(id);
  if (!keepOpen && !isMobile() && route() === 'hermes') {
    const inp = $('#hm-input');
    if (inp) inp.focus();
  }
}

export function hmBackToList() {
  clearPendingAtts();
  hmCloseViewer();
  hm.convId = null;
  saveOpenConv(null);
  if (route() === 'hermes') {
    patchSideDOM();
    patchChatDOM({ blur: true });
  }
}

export function hmRetryConv() {
  if (hm.convId) hmLoadMessages(hm.convId);
}

/* ---------- histórico: como o servidor guarda x como a tela mostra ----------
   O Hermes grava uma mensagem por passo (texto, chamada de ferramenta, mais texto...). Na tela, cada resposta é
   uma bolha só: mensagens seguidas do Hermes são juntadas. */
function juntarTurnos(list) {
  const out = [];
  for (const m of list) {
    const prev = out[out.length - 1];
    if (prev && prev.papel === 'hermes' && m.papel === 'hermes' && !prev.live && !m.live) {
      prev.texto = [prev.texto.trim(), (m.texto || '').trim()].filter(Boolean).join('\n\n');
      for (const f of m.ferramentas || []) if (!prev.ferramentas.includes(f)) prev.ferramentas.push(f);
      prev.em = m.em || prev.em;
      prev.id = m.id;
    } else {
      out.push({ ...m, ferramentas: [...(m.ferramentas || [])] });
    }
  }
  return out;
}

// Enquanto uma resposta está ao vivo, a bolha ao vivo recebe os eventos desde o início e refaz tudo o que o Hermes
// já gravou desta resposta. Então o que vem depois da mensagem do dono que começou a resposta sai do histórico
// (senão aparece duas vezes). Se essa mensagem ainda não foi gravada, nada desta resposta foi: a lista fica igual.
function inicioDe(texto) {
  return String(texto || '').replace(/\s+/g, ' ').trim().slice(0, 60);
}
function semRespostaAtual(list, inicio) {
  const alvo = inicioDe(inicio);
  for (let i = list.length - 1; i >= 0; i--) {
    if (list[i].papel !== 'dono') continue;
    if (!alvo || inicioDe(list[i].texto).startsWith(alvo) || alvo.startsWith(inicioDe(list[i].texto))) return list.slice(0, i + 1);
    return list;
  }
  return list;
}

export async function hmLoadMessages(id, opts = {}) {
  if (!id) return;
  if (!opts.quiet) {
    hm.convLoading = true;
    hm.convErr = '';
    if (route() === 'hermes' && hm.convId === id) patchChatDOM();
  }
  try {
    const r = await hmReq('GET', '/api/hermes/conversas/' + encodeURIComponent(id) + '/mensagens');
    const fetched = Array.isArray(r.mensagens) ? r.mensagens : [];
    const activeRun = hm.runs[id];
    let list = fetched.map((m, idx) => ({
      id: m.id != null ? String(m.id) : `m-${idx}-${m.em || 0}`,
      papel: m.papel === 'dono' ? 'dono' : 'hermes',
      texto: typeof m.texto === 'string' ? m.texto : '',
      ferramentas: Array.isArray(m.ferramentas) ? m.ferramentas : [],
      em: m.em || null,
    }));
    // preserva a bolha ao vivo caso já exista uma resposta rodando para esta conversa
    if (activeRun && activeRun.msg) list = semRespostaAtual(list, activeRun.inicio);
    list = juntarTurnos(list);
    if (activeRun && activeRun.msg) list.push(activeRun.msg);
    hm.msgsByConv[id] = list;
    setConvFiles(id, r.arquivos || []);
    if (r.conversa && r.conversa.titulo) {
      const c = convById(id);
      if (c) c.titulo = r.conversa.titulo;
    }
    hm.convErr = '';
  } catch (e) {
    if (e.status === 404) {
      // a conversa sumiu (apagada no computador): tira da lista e volta para ela
      hm.convs = (hm.convs || []).filter(c => c.id !== id);
      delete hm.msgsByConv[id];
      delete hm.filesByConv[id];
      if (hm.convId === id) { clearPendingAtts(); hmCloseViewer(); hm.convId = null; saveOpenConv(null); }
      toast(e.message || 'Esta conversa não existe mais.');
      if (route() === 'hermes') render();
      return;
    }
    if (!opts.quiet) hm.convErr = e.message || 'Não consegui carregar as mensagens desta conversa.';
  } finally {
    hm.convLoading = false;
    if (route() === 'hermes' && hm.convId === id) {
      patchSideDOM();
      patchChatDOM({ scroll: true });
    }
  }
}

export function hmOpenRename(id) {
  const c = convById(id || hm.convId);
  if (!c) return;
  $('#layer').innerHTML = sheet(`
    <h2>Renomear conversa</h2>
    <label for="hm-rn">Título<input type="text" id="hm-rn" name="titulo" maxlength="80" required value="${esc(c.titulo || '')}" autocomplete="off"></label>
    <p class="err" id="hm-rn-err"></p>
    <div class="btns"><span class="sp"></span><button type="button" class="btn" data-act="close">Cancelar</button><button type="submit" class="btn pri">Salvar</button></div>
  `, 'Renomear conversa', 'form', `data-form="hmrename" data-id="${esc(c.id)}"`);
  setTimeout(() => {
    const el = $('#hm-rn');
    if (el) { el.focus(); el.select(); }
  }, 40);
}

export async function hmSaveRename(form) {
  const id = form.dataset.id;
  const titulo = String(new FormData(form).get('titulo') || '').trim().slice(0, 80);
  const errEl = form.querySelector('#hm-rn-err');
  const btn = form.querySelector('.btn.pri');
  if (!titulo) { if (errEl) errEl.textContent = 'Digite um título.'; return; }
  if (btn) { btn.disabled = true; btn.textContent = 'Salvando…'; }
  if (errEl) errEl.textContent = '';
  try {
    await hmReq('PATCH', '/api/hermes/conversas/' + encodeURIComponent(id), { titulo });
    const c = convById(id);
    if (c) c.titulo = titulo;
    closeLayer();
    if (route() === 'hermes') { patchSideDOM(); patchChatDOM(); }
    toast('Conversa renomeada');
  } catch (e) {
    if (btn) { btn.disabled = false; btn.textContent = 'Salvar'; }
    if (errEl) errEl.textContent = e.message || 'Não consegui renomear a conversa.';
  }
}

export async function hmDeleteConv(id) {
  if (!id) return;
  try {
    await hmReq('DELETE', '/api/hermes/conversas/' + encodeURIComponent(id));
    closeRun(id, true);
    hm.convs = hm.convs.filter(c => c.id !== id);
    delete hm.msgsByConv[id];
    delete hm.draftByConv[id];
    delete hm.filesByConv[id];
    delete hm.filesCheckedAt[id];
    if (hm.convId === id) {
      clearPendingAtts();
      hmCloseViewer();
      hm.convId = !isMobile() && hm.convs.length ? hm.convs[0].id : null;
      saveOpenConv(hm.convId);
      if (hm.convId) hmLoadMessages(hm.convId);
    }
    if (route() === 'hermes') { patchSideDOM(); patchChatDOM(); }
    toast('Conversa apagada');
  } catch (e) {
    toast(e.message || 'Não consegui apagar a conversa.');
  }
}

/* ---------- envio, EventSource, aprovações e alterações ---------- */
function closeRun(cid, clearStorage) {
  const run = hm.runs[cid];
  if (run) {
    try { run.es && run.es.close(); } catch {}
    if (run.timer) clearTimeout(run.timer);
    run.fechado = true;
    delete hm.runs[cid];
  }
  if (clearStorage) setStoredRun(cid, null);
}

async function hmAfterCompleted(cid, desde, botMsg) {
  try {
    const r = await hmReq('GET', '/api/hermes/alteracoes?desde=' + encodeURIComponent(String(desde || 0)));
    const mudancas = Array.isArray(r.mudancas) ? r.mudancas : [];
    if (mudancas.length) {
      botMsg.mudancas = mudancas;
      if (route() === 'hermes' && hm.convId === cid) patchLiveBubbleDOM(cid, botMsg);
      if (mudancas.some(m => m.modulo === 'gcal')) {
        try { gRefresh(); } catch {}
      }
      if (MV.invalidateDocs) MV.invalidateDocs();
      await connect();
    }
  } catch {
    // falha ao listar alterações não atrapalha a resposta já recebida
  }
}

function finishRun(cid, botMsg, opts = {}) {
  const run = hm.runs[cid];
  const desde = run ? run.desde : Date.now();
  closeRun(cid, true);
  botMsg.live = false;
  botMsg.statusTool = '';
  botMsg.statusPreview = '';
  botMsg.reconectando = false;
  if (opts.output && !botMsg.texto.trim()) botMsg.texto = opts.output;
  if (opts.erro) botMsg.erro = opts.erro;
  if (opts.aviso) botMsg.aviso = opts.aviso;
  if (opts.podeRepetir) botMsg.podeRepetir = true;
  if (route() === 'hermes' && hm.convId === cid) patchChatDOM({ scroll: true });
  if (opts.completed || opts.recarregar) {
    hmLoadFiles(cid, true);
    // a tela fica igual ao que o Hermes gravou (sem sobras da transmissão ao vivo)
    (async () => {
      await hmLoadMessages(cid, { quiet: true });
      const list = hm.msgsByConv[cid] || [];
      const last = [...list].reverse().find(m => m.papel === 'hermes') || botMsg;
      if (route() === 'hermes' && hm.convId === cid) patchChatDOM();
      if (opts.completed) hmAfterCompleted(cid, desde, last);
    })();
  }
}

// Acompanha uma resposta ao vivo. Se a conexão cair (celular em segundo plano, troca de rede, servidor
// reiniciando), reconecta sozinho continuando do último evento recebido (?desde=), sem repetir texto.
// Erro só aparece quando o Hermes disser que a execução falhou; conexão ruim vira "Reconectando…".
function hmConnectRun(cid, runId, desde, botMsg, inicio) {
  const atual = hm.runs[cid];
  if (atual && atual.runId === runId && !atual.fechado) return; // já acompanhando esta resposta
  closeRun(cid, false);
  const run = { runId, es: null, desde, inicio: inicio || '', msg: botMsg, stopping: false, lastId: null, tentativas: 0, timer: null, fechado: false };
  hm.runs[cid] = run;
  const vivo = () => hm.runs[cid] === run && !run.fechado;
  const marcarReconectando = on => {
    if (botMsg.reconectando === on) return;
    botMsg.reconectando = on;
    patchLiveBubbleDOM(cid, botMsg);
  };

  const handle = (rawEv, forcedName) => {
    if (!vivo()) return;
    if (!rawEv || !rawEv.data) return;
    if (rawEv.lastEventId) {
      const n = Number(rawEv.lastEventId);
      if (Number.isFinite(n)) {
        if (run.lastId != null && n <= run.lastId) return; // evento repetido numa reconexão
        run.lastId = n;
      }
    }
    run.tentativas = 0;
    if (botMsg.reconectando) marcarReconectando(false);
    let d;
    try { d = JSON.parse(rawEv.data); } catch { return; }
    if (!d || typeof d !== 'object') return;
    const ev = d.event || forcedName;
    if (!ev) return;

    if (ev === 'message.delta') {
      const delta = typeof d.delta === 'string' ? d.delta : (typeof d.text === 'string' ? d.text : '');
      if (delta) {
        botMsg.texto += delta;
        patchLiveBubbleDOM(cid, botMsg);
      }
      return;
    }
    if (ev === 'tool.started') {
      const tool = String(d.tool || d.name || '').trim();
      const prev = String(d.preview || '').trim().replace(/\s+/g, ' ');
      const cut = prev.length > 80 ? prev.slice(0, 80) + '…' : prev;
      if (tool && !botMsg.ferramentas.includes(tool)) botMsg.ferramentas.push(tool);
      botMsg.statusTool = tool || 'ferramenta';
      botMsg.statusPreview = cut;
      // texto antes de uma ferramenta e texto depois dela ficam em parágrafos separados
      if (botMsg.texto && !/\n\n$/.test(botMsg.texto)) botMsg.texto = botMsg.texto.replace(/\s*$/, '') + '\n\n';
      patchLiveBubbleDOM(cid, botMsg);
      return;
    }
    if (ev === 'tool.completed' || ev === 'tool.failed') {
      botMsg.statusTool = '';
      botMsg.statusPreview = '';
      patchLiveBubbleDOM(cid, botMsg);
      return;
    }
    if (ev === 'approval.request') {
      const reqId = String(d.request_id ?? d.id ?? ('req-' + botMsg.approvals.length));
      if (!botMsg.approvals.some(a => a.request_id === reqId)) {
        botMsg.approvals.push({
          request_id: reqId,
          run_id: runId,
          command: String(d.command || d.cmd || ''),
          description: String(d.description || d.desc || ''),
          state: 'pending',
          busy: false,
          err: '',
        });
        buzz(10);
        patchLiveBubbleDOM(cid, botMsg);
      }
      return;
    }
    if (ev === 'run.completed') {
      finishRun(cid, botMsg, { completed: true, output: typeof d.output === 'string' ? d.output : '' });
      return;
    }
    if (ev === 'run.failed') {
      finishRun(cid, botMsg, { erro: String(d.message || d.error || 'A execução falhou no Hermes.'), podeRepetir: true });
      return;
    }
    if (ev === 'run.cancelled') {
      finishRun(cid, botMsg, { aviso: 'Resposta interrompida.' });
      return;
    }
    if (ev === 'run.interrupted') {
      finishRun(cid, botMsg, { erro: String(d.message || 'O Hermes foi reiniciado no meio da resposta.'), podeRepetir: true });
    }
  };

  // Conexão caiu de vez: pergunta ao servidor como está a execução e decide.
  const verificar = async () => {
    run.timer = null;
    if (!vivo()) return;
    try {
      const st = await hmReq('GET', '/api/hermes/execucoes/' + encodeURIComponent(runId));
      if (!vivo()) return;
      const s = String(st.status || '').toLowerCase();
      if (s === 'completed' || s === 'done' || s === 'succeeded') {
        finishRun(cid, botMsg, { completed: true, output: typeof st.saida === 'string' ? st.saida : '' });
      } else if (s === 'failed' || s === 'error') {
        finishRun(cid, botMsg, { erro: 'A execução falhou no Hermes.', podeRepetir: true });
      } else if (s === 'cancelled' || s === 'canceled') {
        finishRun(cid, botMsg, { aviso: 'Resposta interrompida.' });
      } else if (s === 'interrupted') {
        finishRun(cid, botMsg, { erro: 'O Hermes foi reiniciado no meio da resposta.', podeRepetir: true });
      } else {
        abrir(); // ainda rodando: continua de onde parou
      }
    } catch (e) {
      if (!vivo()) return;
      if (e.status === 404) {
        // a execução não existe mais no Hermes (reiniciou ou expirou): mostra o que ficou gravado
        finishRun(cid, botMsg, { recarregar: true });
        return;
      }
      agendar();
    }
  };
  const agendar = () => {
    if (!vivo() || run.timer) return;
    run.tentativas++;
    marcarReconectando(true);
    if (document.hidden) return; // volta a tentar quando o app ficar visível (ver visibilitychange)
    const espera = Math.min(30000, 1000 * 2 ** Math.min(run.tentativas, 5));
    run.timer = setTimeout(verificar, espera);
  };
  run.retomar = () => { if (vivo() && !run.timer && (!run.es || run.es.readyState === EventSource.CLOSED)) verificar(); };

  const abrir = () => {
    if (!vivo()) return;
    try { run.es && run.es.close(); } catch {}
    const url = '/api/hermes/execucoes/' + encodeURIComponent(runId) + '/eventos' + (run.lastId != null ? '?desde=' + run.lastId : '');
    let es;
    try { es = new EventSource(url); } catch { agendar(); return; }
    run.es = es;
    es.onmessage = e => handle(e, null);
    for (const name of ['message.delta', 'tool.started', 'tool.completed', 'tool.failed', 'approval.request', 'run.completed', 'run.failed', 'run.cancelled', 'run.interrupted']) {
      es.addEventListener(name, e => handle(e, name));
    }
    es.onopen = () => { if (vivo() && botMsg.reconectando) marcarReconectando(false); };
    es.onerror = () => {
      if (!vivo() || run.es !== es) return;
      if (es.readyState !== EventSource.CLOSED) { marcarReconectando(true); return; } // o navegador tenta de novo sozinho
      es.close();
      agendar();
    };
  };
  abrir();
}

async function hmCheckResume(cid) {
  if (!cid || hm.runs[cid] || hm.resuming[cid]) return;
  const stored = readStoredRuns()[cid];
  if (!stored || !stored.run_id) return;
  hm.resuming[cid] = true;
  const runId = stored.run_id;
  const desde = stored.desde || Date.now();
  try {
    const st = await hmReq('GET', '/api/hermes/execucoes/' + encodeURIComponent(runId));
    if (hm.runs[cid]) return;
    const s = String(st.status || '').toLowerCase();
    if (s === 'completed' || s === 'done' || s === 'succeeded') {
      setStoredRun(cid, null);
      await hmLoadMessages(cid, { quiet: true });
      const list = hm.msgsByConv[cid] || [];
      const lastBot = [...list].reverse().find(m => m.papel === 'hermes');
      if (lastBot) hmAfterCompleted(cid, desde, lastBot);
      return;
    }
    if (s === 'failed' || s === 'error' || s === 'cancelled' || s === 'canceled' || s === 'interrupted') {
      setStoredRun(cid, null);
      await hmLoadMessages(cid, { quiet: true });
      return;
    }
    // ainda está rodando: uma bolha ao vivo só, que recebe tudo desde o início
    const botMsg = novaBolhaAoVivo(runId);
    hm.msgsByConv[cid] = [...semRespostaAtual(hm.msgsByConv[cid] || [], stored.inicio), botMsg];
    hmConnectRun(cid, runId, desde, botMsg, stored.inicio);
    if (route() === 'hermes' && hm.convId === cid) patchChatDOM({ scroll: true });
  } catch (e) {
    if (e.status === 404) setStoredRun(cid, null);
  } finally {
    delete hm.resuming[cid];
  }
}

function novaBolhaAoVivo(runId) {
  return {
    id: 'run-' + runId,
    papel: 'hermes',
    texto: '',
    ferramentas: [],
    em: Date.now(),
    live: true,
    statusTool: '',
    statusPreview: '',
    approvals: [],
    mudancas: [],
    erro: '',
    aviso: '',
    reconectando: false,
  };
}

// Manda de novo a última mensagem do dono (depois de uma falha), com os mesmos anexos.
export function hmRepetir() {
  const cid = hm.convId;
  const list = (cid && hm.msgsByConv[cid]) || [];
  const ultima = [...list].reverse().find(m => m.papel === 'dono');
  if (!ultima) return;
  const anexos = [...ultima.texto.matchAll(/\[\[arquivo:(arq_[a-z0-9]{20})\]\]/g)].map(x => x[1]);
  const texto = ultima.texto.replace(/\[\[arquivo:arq_[a-z0-9]{20}\]\]/g, '').trim();
  // a bolha com erro sai; a nova resposta entra no lugar
  hm.msgsByConv[cid] = list.filter(m => !(m.papel === 'hermes' && m.erro && m.podeRepetir));
  hmSend(texto, anexos);
}

export async function hmSend(overrideText, overrideAnexos) {
  if (hm.sending) return;
  let cid = hm.convId;
  const inp = $('#hm-input');
  const raw = overrideText != null ? String(overrideText) : (inp ? inp.value : (hm.draftByConv[cid] || ''));
  const texto = raw.trim();
  const uploading = overrideText == null && hm.pendingAtts.some(a => a.status === 'prep' || a.status === 'up');
  if (uploading) {
    toast('Aguarde os anexos terminarem de enviar.');
    return;
  }
  const readyAtts = overrideText == null ? hm.pendingAtts.filter(a => a.status === 'ready' && a.fileId) : [];
  const extraIds = Array.isArray(overrideAnexos) ? overrideAnexos : [];
  if (!texto && !readyAtts.length && !extraIds.length) return;

  hm.sending = true;
  updateSendBtnState();
  try {
    if (!cid) {
      const created = await hmNewConv();
      if (!created) return;
      cid = created.id;
    }
    if (hm.runs[cid]) {
      toast('Aguarde a resposta atual terminar ou toque em Parar.');
      return;
    }
    const desde = Date.now();
    hm.draftByConv[cid] = '';
    if (inp) { inp.value = ''; hmResizeInput(inp); }

    const readyIds = [...extraIds, ...readyAtts.map(a => a.fileId)];
    for (const a of readyAtts) {
      if (a.meta) addConvFile(cid, a.meta);
    }
    // tira os chips prontos da barra (mantém previewUrl caso precise restaurar se o envio falhar)
    const sentSet = new Set(readyAtts);
    const prevPending = hm.pendingAtts;
    hm.pendingAtts = hm.pendingAtts.filter(a => !sentSet.has(a));

    const displayText = [texto, readyIds.map(id => `[[arquivo:${id}]]`).join('\n')].filter(Boolean).join('\n\n');
    const list = hm.msgsByConv[cid] = hm.msgsByConv[cid] || [];
    const userMsg = { id: 'u-' + desde, papel: 'dono', texto: displayText, ferramentas: [], em: desde };
    list.push(userMsg);
    if (route() === 'hermes' && hm.convId === cid) patchChatDOM({ scroll: true });

    const payload = readyIds.length ? { texto, anexos: readyIds } : { texto };
    let r;
    try {
      r = await hmReq('POST', '/api/hermes/conversas/' + encodeURIComponent(cid) + '/enviar', payload);
    } catch (e) {
      // desfaz a mensagem otimista e devolve texto e anexos para não perder nada
      hm.msgsByConv[cid] = list.filter(m => m !== userMsg);
      if (!hm.draftByConv[cid] && texto) hm.draftByConv[cid] = texto;
      hm.pendingAtts = prevPending;
      if (route() === 'hermes' && hm.convId === cid) patchChatDOM();
      toast(e.message || 'Não consegui enviar a mensagem.');
      return;
    }

    // envio confirmado: libera os ObjectURLs dos anexos enviados
    for (const a of readyAtts) {
      if (a.previewUrl) try { URL.revokeObjectURL(a.previewUrl); } catch {}
    }

    const runId = r && r.run_id;
    if (!runId) {
      toast('O Hermes não devolveu o identificador da execução.');
      return;
    }

    // espelha a regra do servidor: primeira mensagem dá nome à conversa
    const c = convById(cid);
    if (c) {
      if (c.titulo === 'Nova conversa') {
        const base = texto || (readyAtts[0] && readyAtts[0].nome) || 'Nova conversa';
        c.titulo = base.replace(/\s+/g, ' ').slice(0, 60);
      }
      c.atualizada = Date.now();
      hm.convs = [c, ...hm.convs.filter(x => x.id !== c.id)];
    }

    const botMsg = novaBolhaAoVivo(runId);
    hm.msgsByConv[cid].push(botMsg);
    const inicio = inicioDe(displayText);
    setStoredRun(cid, runId, desde, inicio);
    hmConnectRun(cid, runId, desde, botMsg, inicio);
    if (route() === 'hermes') {
      patchSideDOM();
      if (hm.convId === cid) patchChatDOM({ scroll: true });
    }
  } finally {
    hm.sending = false;
    updateSendBtnState();
  }
}

export async function hmStop(runId) {
  const cid = hm.convId;
  const run = cid && hm.runs[cid];
  const target = runId || (run && run.runId);
  if (!target) return;
  if (run) {
    if (run.stopping) return;
    run.stopping = true;
    if (route() === 'hermes') patchChatDOM();
  }
  try {
    await hmReq('POST', '/api/hermes/execucoes/' + encodeURIComponent(target) + '/parar', {});
  } catch (e) {
    if (run) {
      run.stopping = false;
      if (route() === 'hermes') patchChatDOM();
    }
    toast(e.message || 'Não consegui interromper a execução.');
  }
}

export async function hmRespondApproval(runId, reqId, escolha) {
  const cid = hm.convId;
  const list = (cid && hm.msgsByConv[cid]) || [];
  let targetMsg = null;
  let appr = null;
  for (const m of list) {
    if (!Array.isArray(m.approvals)) continue;
    const found = m.approvals.find(a => a.run_id === runId && a.request_id === reqId);
    if (found) { targetMsg = m; appr = found; break; }
  }
  if (!appr || appr.busy || appr.state !== 'pending') return;
  appr.busy = true;
  appr.err = '';
  patchLiveBubbleDOM(cid, targetMsg);
  try {
    await hmReq('POST', '/api/hermes/execucoes/' + encodeURIComponent(runId) + '/aprovacao', {
      request_id: reqId,
      escolha,
    });
    appr.state = escolha === 'once' ? 'once' : 'deny';
    appr.busy = false;
    buzz(6);
    patchLiveBubbleDOM(cid, targetMsg);
  } catch (e) {
    appr.busy = false;
    appr.err = e.message || 'Não consegui enviar sua resposta.';
    patchLiveBubbleDOM(cid, targetMsg);
    toast(appr.err);
  }
}

export function hmInputChange(el) {
  if (!el) return;
  if (hm.convId) hm.draftByConv[hm.convId] = el.value;
  hmResizeInput(el);
  updateSendBtnState();
}

export function hmResizeInput(el) {
  if (!el) return;
  el.style.height = 'auto';
  const lh = parseFloat(getComputedStyle(el).lineHeight) || 22;
  const maxH = Math.round(lh * 6 + 18);
  const h = Math.min(el.scrollHeight, maxH);
  el.style.height = h + 'px';
  el.style.overflowY = el.scrollHeight > maxH ? 'auto' : 'hidden';
}

export function hmKeyDown(e) {
  if (e.key !== 'Enter' || e.shiftKey || e.isComposing || isMobile()) return;
  e.preventDefault();
  hmSend();
}

/* ---------- renderização dos blocos ---------- */
function convListHTML() {
  if (hm.convsLoading && !hm.convsLoaded) {
    return `<p class="meta hm-cmsg">Carregando conversas…</p>`;
  }
  if (hm.convsErr && !hm.convs.length) {
    return `<div class="hm-cerr"><p class="meta">${esc(hm.convsErr)}</p><button type="button" class="btn sm" data-act="hmretryconvs">Tentar novamente</button></div>`;
  }
  if (!hm.convs.length) {
    return `<div class="hm-cempty">${empty('Nenhuma conversa ainda. Toque em Nova conversa para começar.', 'happy')}</div>`;
  }
  const storedRuns = readStoredRuns();
  return hm.convs.map(c => {
    const active = c.id === hm.convId;
    const running = !!(hm.runs[c.id] || storedRuns[c.id]);
    return `<button type="button" class="hm-citem" data-act="hmopen" data-id="${esc(c.id)}" aria-current="${active ? 'true' : 'false'}">
      <span class="hm-ctop">
        <span class="hm-cttl">${esc(c.titulo || 'Nova conversa')}</span>
        ${running ? `<span class="hm-crun" aria-label="Em andamento"></span>` : ''}
      </span>
      <span class="meta hm-ctime">${esc(fmtConvTempo(c.atualizada || c.criada))}</span>
    </button>`;
  }).join('');
}

function approvalsHTML(list) {
  if (!Array.isArray(list) || !list.length) return '';
  return list.map(a => {
    const done = a.state !== 'pending';
    const dis = done || a.busy ? ' disabled' : '';
    const resTxt = a.state === 'once' ? 'Aprovado (só desta vez)' : a.state === 'deny' ? 'Negado' : '';
    return `<div class="hm-appr${done ? ' done' : ''}">
      <div class="hm-appr-h">${ic('bolt')}<b>O Hermes quer rodar um comando que precisa da sua aprovação</b></div>
      ${a.description ? `<p class="hm-appr-d">${esc(a.description)}</p>` : ''}
      ${a.command ? `<pre class="hm-appr-cmd"><code>${esc(a.command)}</code></pre>` : ''}
      <div class="hm-appr-btns">
        <button type="button" class="btn sm pri" data-act="hmappr" data-run="${esc(a.run_id)}" data-req="${esc(a.request_id)}" data-choice="once" aria-label="Aprovar comando só desta vez"${dis}>Aprovar só desta vez</button>
        <button type="button" class="btn sm danger" data-act="hmappr" data-run="${esc(a.run_id)}" data-req="${esc(a.request_id)}" data-choice="deny" aria-label="Negar comando"${dis}>Negar</button>
      </div>
      ${resTxt ? `<div class="hm-appr-res ${a.state === 'once' ? 'ok' : 'no'}">${esc(resTxt)}</div>` : ''}
      ${a.err ? `<p class="hm-merr">${esc(a.err)}</p>` : ''}
    </div>`;
  }).join('');
}

function mudancasHTML(list) {
  if (!Array.isArray(list) || !list.length) return '';
  return `<div class="hm-mods" aria-label="Alterações feitas pelo Hermes">
    ${list.map(m => {
      const cor = MOD_COR[m.modulo] || 'violet';
      return `<div class="hm-mod" style="--c:var(--${cor})"><i class="hm-mod-dot"></i><span>${esc(fmtMudanca(m))}</span></div>`;
    }).join('')}
  </div>`;
}

function msgBubbleInnerHTML(m, cid) {
  const live = !!m.live;
  const toolsLine = fmtToolsLine(m.ferramentas);
  const opts = mdOptsFor(cid || hm.convId);
  const rendered = m.texto
    ? (m.papel === 'dono' ? renderPlainWithFiles(m.texto, opts) : renderMarkdown(m.texto, opts))
    : '';
  const body = rendered
    ? `<div class="hm-mtxt">${rendered}</div>`
    : live
      ? `<div class="hm-thinking"><span class="hm-pulse"></span><span>${m.statusTool ? esc(toolDoing(m.statusTool)) : 'Pensando…'}</span></div>`
      : '';
  const toolStatus = live && m.statusTool && m.texto
    ? `<div class="hm-tstat" role="status" aria-live="polite"><span class="hm-pulse"></span><span>${esc(toolDoing(m.statusTool))}</span>${m.statusPreview ? `<span class="hm-tprev">${esc(m.statusPreview)}</span>` : ''}</div>`
    : live && m.statusTool && m.statusPreview
      ? `<div class="hm-tprev-only">${esc(m.statusPreview)}</div>`
      : '';
  return `<div class="hm-bubble">
      ${body}
      ${toolStatus}
      ${approvalsHTML(m.approvals)}
      ${live && m.reconectando ? `<div class="hm-reconn" role="status"><span class="hm-pulse"></span><span>Conexão instável. Reconectando…</span></div>` : ''}
      ${m.aviso ? `<div class="hm-maviso">${esc(m.aviso)}</div>` : ''}
      ${m.erro ? `<div class="hm-merr" role="alert"><span>${esc(m.erro)}</span>${m.podeRepetir ? `<button type="button" class="btn sm" data-act="hmrepetir">Tentar de novo</button>` : ''}</div>` : ''}
      ${!live && toolsLine ? `<div class="hm-tools">${esc(toolsLine)}</div>` : ''}
      ${m.em ? `<div class="hm-mtime">${esc(fmtMsgHora(m.em))}</div>` : ''}
    </div>
    ${mudancasHTML(m.mudancas)}`;
}

function msgBubbleHTML(m, cid) {
  const me = m.papel === 'dono';
  const live = !!m.live;
  const liveAttrs = live ? ' aria-live="polite" aria-busy="true"' : '';
  return `<article class="hm-msg ${me ? 'me' : 'bot'}${live ? ' live' : ''}" data-mid="${esc(m.id)}"${liveAttrs}>
    ${msgBubbleInnerHTML(m, cid)}
  </article>`;
}

function chatPaneHTML() {
  const c = hm.convId ? convById(hm.convId) : null;
  if (!c) {
    return `<div class="hm-drop-ov" aria-hidden="true"><span>Solte os arquivos para anexar</span></div>
    <div class="hm-empty-chat">
      ${empty('Escolha uma conversa à esquerda ou comece uma nova para falar com o Hermes.', 'happy')}
      <button type="button" class="btn pri" data-act="hmnew" aria-label="Nova conversa">${ic('plus')}Nova conversa</button>
    </div>`;
  }
  const msgs = hm.msgsByConv[c.id] || [];
  const run = hm.runs[c.id];
  const draft = hm.draftByConv[c.id] || '';
  const filesCount = convFilesList(c.id).length;
  const emptyConv = !hm.convLoading && !hm.convErr && !msgs.length && !run && !hm.pendingAtts.length;
  const uploading = hm.pendingAtts.some(a => a.status === 'prep' || a.status === 'up');
  const hasReady = hm.pendingAtts.some(a => a.status === 'ready' && a.fileId);
  const sendDisabled = hm.sending || uploading || (!draft.trim() && !hasReady);

  return `
    <div class="hm-drop-ov" aria-hidden="true"><span>Solte os arquivos para anexar</span></div>
    <div class="hm-chead">
      <button type="button" class="btn sm icon back" data-act="hmback" aria-label="Voltar para a lista de conversas">${ic('left')}</button>
      <div class="hm-ctitle-w">
        <b class="hm-ctitle">${esc(c.titulo || 'Nova conversa')}</b>
      </div>
      <div class="hm-cacts">
        <button type="button" class="btn sm icon hm-files-btn" data-act="hmfiles" aria-label="Arquivos da conversa" title="Arquivos da conversa">${hmSvg('files')}${filesCount ? `<span class="hm-fbadge">${filesCount > 99 ? '99+' : filesCount}</span>` : ''}</button>
        <button type="button" class="btn sm icon" data-act="hmrename" data-id="${esc(c.id)}" aria-label="Renomear conversa" title="Renomear conversa">${ic('edit')}</button>
        <button type="button" class="btn sm" data-act="hmdel" data-id="${esc(c.id)}" aria-label="Apagar conversa">Apagar</button>
      </div>
    </div>
    <div id="hm-msgs" class="hm-msgs">
      ${hm.convLoading && !msgs.length
        ? `<p class="meta hm-cmsg">Carregando mensagens…</p>`
        : hm.convErr && !msgs.length
          ? `<div class="hm-cerr"><p class="meta">${esc(hm.convErr)}</p><button type="button" class="btn sm" data-act="hmretryconv">Tentar novamente</button></div>`
          : msgs.length
            ? msgs.map(m => msgBubbleHTML(m, c.id)).join('')
            : `<div class="hm-welcome">${empty('Escreva uma mensagem ou escolha um atalho abaixo para começar.', 'happy')}</div>`}
    </div>
    <div class="hm-foot">
      ${emptyConv ? `<div class="hm-chips" role="group" aria-label="Atalhos rápidos">
        ${ATALHOS.map(t => `<button type="button" class="hm-chip" data-act="hmchip" data-txt="${esc(t)}">${esc(t)}</button>`).join('')}
      </div>` : ''}
      <div id="hm-att-bar" class="hm-att-bar"${hm.pendingAtts.length ? '' : ' hidden'}>${pendingAttsHTML()}</div>
      <div id="hm-att-hint" class="hm-att-hint"${uploading ? '' : ' hidden'}>Enviando anexos…</div>
      <div class="hm-comp">
        <input type="file" id="hm-file-in" multiple hidden>
        <button type="button" class="btn icon hm-abtn" data-act="hmattach" aria-label="Anexar arquivo" title="Anexar arquivo"${run ? ' disabled' : ''}>${hmSvg('clip')}</button>
        <textarea id="hm-input" class="hm-input" rows="1" placeholder="Fale com o Hermes…" aria-label="Mensagem para o Hermes">${esc(draft)}</textarea>
        ${run
          ? `<button type="button" class="btn danger hm-sbtn" data-act="hmstop" data-run="${esc(run.runId)}" aria-label="Parar resposta"${run.stopping ? ' disabled' : ''}>${ic('stop')}<span>${run.stopping ? 'Parando…' : 'Parar'}</span></button>`
          : `<button type="button" id="hm-send-btn" class="btn pri hm-sbtn hm-send" data-act="hmsend" aria-label="${uploading ? 'Enviando anexos…' : 'Enviar mensagem'}"${uploading ? ' title="Enviando anexos…"' : ''}${sendDisabled ? ' disabled' : ''}>${ic('send')}<span>${uploading ? 'Enviando…' : 'Enviar'}</span></button>`}
      </div>
    </div>`;
}

/* ---------- inicialização ---------- */
export function __init_hermes() {
  hm.status = readCachedUso();
  initViewerListeners();
  hmSetViewerMdOpts(() => mdOptsFor(hm.convId));

  V.hermes = () => {
    hmFetchStatus({ silent: true });
    hmStartPoll();
    if (!hm.convsLoaded && !hm.convsLoading) hmLoadConvs(true);
    else if (hm.convId && !hm.runs[hm.convId]) hmCheckResume(hm.convId);

    requestAnimationFrame(() => {
      const inp = $('#hm-input');
      if (inp) hmResizeInput(inp);
      if (hm.convId) scrollMsgsBottom(true);
      if (hmViewerIsOpen()) renderViewerDOM(false);
    });

    return `<div class="wrap hm-wrap${hmViewerIsOpen() ? ' viewing' : ''}">
      ${ph('Hermes', 'Seu agente de IA no computador', `<button type="button" class="btn pri sm" data-act="hmnew" aria-label="Nova conversa">${ic('plus')}Nova conversa</button>`)}
      <section class="card hm-uso" style="--c:var(--violet)">
        <div class="ch hm-uch">
          <h2>Uso dos planos</h2>
          <div id="hm-status-badge" class="hm-st-wrap">${statusBadgeHTML()}</div>
          <div class="x">
            <button type="button" id="hm-refresh-btn" class="btn sm icon" data-act="hmstatus" aria-label="Atualizar status e uso dos planos" title="Atualizar"${hm.statusLoading ? ' disabled' : ''}>${ic('sync')}</button>
          </div>
        </div>
        <div id="hm-uso-slot">${usoBodyHTML()}</div>
      </section>
      <div id="hm-shell" class="hm-shell${hm.convId ? ' open' : ''}${hmViewerIsOpen() ? ' viewing' : ''}">
        <aside class="card hm-side" style="--c:var(--violet)" aria-label="Conversas com o Hermes">
          <div class="ch hm-side-h">
            <h2>Conversas</h2>
            <div class="x">
              <button type="button" class="btn sm pri" data-act="hmnew" aria-label="Nova conversa">${ic('plus')}Nova</button>
            </div>
          </div>
          <div id="hm-clist" class="hm-clist">${convListHTML()}</div>
        </aside>
        <section id="hm-chat-pane" class="card hm-chat" style="--c:var(--violet)" aria-label="Conversa com o Hermes">
          ${chatPaneHTML()}
        </section>
        <section id="hm-viewer-pane" class="card hm-viewer" style="--c:var(--violet)" tabindex="-1" hidden></section>
      </div>
    </div>`;
  };

  // colar imagem ou arquivo direto na caixa de mensagem
  document.addEventListener('paste', e => {
    if (!e.target || e.target.id !== 'hm-input') return;
    const cd = e.clipboardData;
    if (!cd) return;
    const files = [];
    if (cd.items && cd.items.length) {
      for (const it of cd.items) {
        if (it.kind === 'file') {
          const f = it.getAsFile();
          if (f) files.push(f);
        }
      }
    } else if (cd.files && cd.files.length) {
      files.push(...cd.files);
    }
    if (files.length) {
      e.preventDefault();
      hmAddFiles(files);
    }
  });

  // arrastar e soltar arquivos sobre a área do chat no desktop
  const hasDraggedFiles = e => !!(e.dataTransfer && Array.from(e.dataTransfer.types || []).includes('Files'));
  document.addEventListener('dragover', e => {
    if (route() !== 'hermes' || !hasDraggedFiles(e)) return;
    const pane = e.target && e.target.closest && e.target.closest('#hm-chat-pane');
    if (!pane) return;
    e.preventDefault();
    e.dataTransfer.dropEffect = 'copy';
    pane.classList.add('hm-drop-on');
  });
  document.addEventListener('dragleave', e => {
    const pane = $('#hm-chat-pane');
    if (!pane || !pane.classList.contains('hm-drop-on')) return;
    if (!e.relatedTarget || !pane.contains(e.relatedTarget)) pane.classList.remove('hm-drop-on');
  });
  document.addEventListener('drop', e => {
    const pane = $('#hm-chat-pane');
    if (pane) pane.classList.remove('hm-drop-on');
    if (route() !== 'hermes' || !hasDraggedFiles(e)) return;
    const targetPane = e.target && e.target.closest && e.target.closest('#hm-chat-pane');
    if (!targetPane) return;
    e.preventDefault();
    if (e.dataTransfer.files && e.dataTransfer.files.length) {
      hmAddFiles(e.dataTransfer.files);
    }
  });

  // para o polling ao sair da aba ou quando a página fica escondida
  addEventListener('hashchange', () => {
    if (route() === 'hermes') {
      hmFetchStatus({ silent: true, force: true });
      hmStartPoll();
    } else {
      hmStopPoll();
      if (hmViewerIsOpen()) hmCloseViewer(true);
    }
  });
  document.addEventListener('visibilitychange', () => {
    if (document.hidden) hmStopPoll();
    else if (route() === 'hermes') {
      hmFetchStatus({ silent: true, force: true });
      hmStartPoll();
      if (hm.convId && !hm.runs[hm.convId]) hmCheckResume(hm.convId);
      for (const r of Object.values(hm.runs)) if (r.retomar) r.retomar();
    }
  });
  addEventListener('online', () => { for (const r of Object.values(hm.runs)) if (r.retomar) r.retomar(); });

  // quando /api/me terminar na primeira abertura, atualiza o cartão na tela Hoje se necessário
  if (MV.ready) {
    MV.ready.then(m => {
      if (route() !== 'hoje') return;
      if (m && m.hermes === false) {
        const card = $('#hm-today-card');
        if (card) card.remove();
      } else if (m && m.hermes !== false && !hm.status && !hm.bgTried) {
        hm.bgTried = true;
        hmFetchStatus({ silent: true });
      }
    });
  }
}
