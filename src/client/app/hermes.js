// Minha Vida · Hermes (agente de IA no computador do dono e painel de uso dos planos).
import { vozSuportada, gravando, iniciarGravacao, pararGravacao, gravacaoHTML, leituraSuportada, lendo, lerTexto, pararLeitura, lerAuto, setLerAuto } from './hermes-voz.js';
import { juntarTurnos, fmtCusto, fmtTokens, linhaDoTempo, resumoPassos, ultimoPensamento } from './hermes-pensamento.js';
import { MV } from '../api.js';
import { $, daysTo, esc, pad, pl, reduce, SEM, today, ym } from './base.js';
import { ic, marca, S } from './identidade.js';
import { allEv, gRefresh } from './google.js';
import { connect } from './armazenamento.js';
import { billDue, buzz, byTime, getHojeRec, nowHM, route, untilHM, up1 } from './ajudantes.js';
import { allIds, sCnt } from './estudos-fila.js';
import estelaAvatar from '../estela/estela-avatar.webp';
import { V } from './telas.js';
import { render } from './zzz.js';
import { closeLayer, popSub, pushSub, scrollFormErr, sheet, syncChromeInert, toast } from './dialogos.js';
import { renderMarkdown, renderPlainWithFiles } from './markdown.js';
import {
  fileIconKind, fileTypeLabel, fileUrl, fmtBytes, hmCloseViewer, hmOpenViewer, hmSetViewerMdOpts,
  hmSvg, hmViewerCopy, hmViewerIsOpen, hmViewerRetry, hmViewerSetTab, hmViewerShare,
  hmViewerToggleWrap, hmViewerToggleZoom, initViewerListeners, isDisplayImage, MAX_ANEXOS,
  MAX_ARQUIVO, prepareUploadFile, renderViewerDOM, uploadFileXHR,
} from './hermes-arquivos.js';
import {
  abrirConfirmacaoEnvioManual, consumirYoloConversa, getModoConversa, initEstelaControles,
  informarTela, isValidConvId, limparAvisosDaTela, limparConversaControles, limparRunModo, marcarRunModo, modoFaixaHTML,
  notificarConversaConcluida, permissaoBotaoHTML, prepararModoParaEnvio, temAlvoPendente,
} from './estela-controles.js';

export {
  hmCloseViewer, hmViewerCopy, hmViewerIsOpen, hmViewerRetry, hmViewerSetTab,
  hmViewerShare, hmViewerToggleWrap, hmViewerToggleZoom,
};

const USO_KEY = 'mv.hermes.uso';
const USO_OPEN_KEY = 'mv.hermes.usoAberto';
const PREF_KEY = 'mv.hermes.pref';
const RUNS_KEY = 'mv.hermes.runs';
const CONV_KEY = 'mv.hermes.conv';
const POLL_MS = 60000;

const DEFAULT_PREF = {
  claude: { modelo: 'padrao', esforco: 'padrao' },
  gemini: { modelo: 'auto', esforco: 'high' },
  papeis: { planejar: 'auto', revisar: 'auto' },
};

// espelho de OPCOES em src/hermes.js (usado até o servidor responder)
const MODELOS_CHAT = [
  { id: 'claude-opus-5-5', nome: 'Claude Opus 5.5', nota: 'O mais capaz', prov: 'anthropic', grupo: 'Claude' },
  { id: 'claude-sonnet-5-5', nome: 'Claude Sonnet 5.5', nota: 'Rápido e bom no dia a dia', prov: 'anthropic', grupo: 'Claude' },
  { id: 'claude-haiku-5-5', nome: 'Claude Haiku 5.5', nota: 'O mais rápido e econômico', prov: 'anthropic', grupo: 'Claude' },
  { id: 'gpt-6.3-astra', nome: 'GPT-6.3 Astra', nota: 'O mais capaz da OpenAI', prov: 'openai-codex', grupo: 'GPT' },
  { id: 'gpt-6.2-sol', nome: 'GPT-6.2 Sol', nota: 'Equilibrado', prov: 'openai-codex', grupo: 'GPT' },
  { id: 'gpt-6.1-terra', nome: 'GPT-6.1 Terra', nota: 'Rápido', prov: 'openai-codex', grupo: 'GPT' },
  { id: 'gpt-6-luna', nome: 'GPT-6 Luna', nota: 'O mais rápido e econômico', prov: 'openai-codex', grupo: 'GPT' },
];

const DEFAULT_OPCOES = {
  claude: {
    modelos: [
      { id: 'padrao', nome: 'Padrão do computador' },
      ...MODELOS_CHAT,
    ],
    esforcos: [
      { id: 'padrao', nome: 'Padrão' },
      { id: 'low', nome: 'Baixo' },
      { id: 'medium', nome: 'Médio' },
      { id: 'high', nome: 'Alto' },
      { id: 'xhigh', nome: 'Muito alto' },
      { id: 'max', nome: 'Máximo', so: 'anthropic' },
    ],
  },
  gemini: {
    modelos: [
      { id: 'auto', nome: 'Automático', nota: 'O Hermes escolhe' },
      { id: 'neon', nome: 'Gemini 4 Neon', nota: 'Equilibrado, bom para código' },
      { id: 'carbon', nome: 'Gemini 4 Carbon', nota: 'Mais leve' },
      { id: 'hydrogen', nome: 'Gemini 4 Hydrogen', nota: 'O mais forte' },
    ],
    esforcos: [
      { id: 'low', nome: 'Baixo' },
      { id: 'medium', nome: 'Médio' },
      { id: 'high', nome: 'Alto' },
      { id: 'xhigh', nome: 'Muito alto' },
    ],
  },
  papeis: {
    funcoes: [
      { id: 'planejar', nome: 'Planejar', nota: 'Entende o pedido e monta o plano' },
      { id: 'revisar', nome: 'Revisar', nota: 'Confere o que o Gemini construiu' },
    ],
    modelos: [{ id: 'auto', nome: 'Automático' }, ...MODELOS_CHAT.map(({ id, nome, grupo }) => ({ id, nome, grupo }))],
  },
};
const normalizePrefPadrao = () => ({ claude: { ...DEFAULT_PREF.claude }, gemini: { ...DEFAULT_PREF.gemini }, papeis: { ...DEFAULT_PREF.papeis } });
const opcoesOk = o => !!(o && o.claude && o.gemini && o.papeis);

const ATALHOS = [
  'Resumo do meu dia',
  'Planeje minha semana',
  'Analise meus gastos do mês',
  'O que tenho de atrasado?',
];

const FERRAMENTAS = {
  terminal: { nome: 'terminal', fazendo: 'Usando terminal', feito: 'Rodou um comando' },
  bash: { nome: 'terminal', fazendo: 'Usando terminal', feito: 'Rodou um comando' },
  shell: { nome: 'terminal', fazendo: 'Usando terminal', feito: 'Rodou um comando' },
  read_file: { nome: 'leitura de arquivo', fazendo: 'Lendo arquivo', feito: 'Leu um arquivo' },
  write_file: { nome: 'escrita de arquivo', fazendo: 'Escrevendo arquivo', feito: 'Escreveu um arquivo' },
  edit_file: { nome: 'edição de arquivo', fazendo: 'Editando arquivo', feito: 'Editou um arquivo' },
  patch: { nome: 'edição de arquivo', fazendo: 'Editando arquivo', feito: 'Editou um arquivo' },
  search_files: { nome: 'busca em arquivos', fazendo: 'Buscando em arquivos', feito: 'Buscou em arquivos' },
  list_files: { nome: 'arquivos', fazendo: 'Listando arquivos', feito: 'Listou arquivos' },
  browser_exec: { nome: 'navegador', fazendo: 'Usando navegador', feito: 'Usou o navegador' },
  browser_navigate: { nome: 'navegador', fazendo: 'Abrindo página no navegador', feito: 'Abriu uma página' },
  browser_snapshot: { nome: 'navegador', fazendo: 'Lendo página no navegador', feito: 'Leu uma página' },
  browser_click: { nome: 'navegador', fazendo: 'Interagindo no navegador', feito: 'Interagiu no navegador' },
  web_search: { nome: 'pesquisa', fazendo: 'Pesquisando na web', feito: 'Pesquisou na web' },
  web_extract: { nome: 'leitura de página', fazendo: 'Lendo página', feito: 'Leu uma página' },
  fetch: { nome: 'web', fazendo: 'Consultando endereço', feito: 'Consultou um endereço' },
  memory: { nome: 'memória', fazendo: 'Consultando memória', feito: 'Consultou a memória' },
  execute_code: { nome: 'código', fazendo: 'Executando código', feito: 'Executou código' },
  delegate_task: { nome: 'subagente', fazendo: 'Delegando tarefa', feito: 'Delegou uma tarefa' },
  schedule_cronjob: { nome: 'agendamento', fazendo: 'Agendando tarefa', feito: 'Agendou uma tarefa' },
  vision_analyze: { nome: 'imagem', fazendo: 'Analisando imagem', feito: 'Analisou uma imagem' },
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
  usoAberto: false,
  bgAt: 0,
  pollTimer: null,

  pref: normalizePrefPadrao(),
  opcoes: DEFAULT_OPCOES,
  prefLoaded: false,
  prefLoading: false,
  prefSeq: 0,
  prefSavedTimer: null,

  convs: [],
  convsLoaded: false,
  convsLoading: false,
  convsPromise: null,
  convsErr: '',

  convId: null,
  openingTargetConv: null,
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
  fila: {}, // { [convId]: [{ run_id, texto, criado, cancelando }] } mensagens esperando o Hermes terminar a atual
  vozEnviada: {}, // conversas cuja última mensagem foi de voz (lê a resposta em voz alta ao terminar)
  custoTotal: {}, // { [convId]: US$ } custo de referência na API da conversa inteira
  audioDur: {}, // { [fileId]: segundos } duração conhecida de cada áudio
  sending: false,
  unreadBelow: false,
  atBottom: true,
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

function readUsoOpen() {
  try { return localStorage.getItem(USO_OPEN_KEY) === '1'; } catch { return false; }
}

function normalizePref(p) {
  const src = p && typeof p === 'object' ? p : {};
  return {
    claude: {
      modelo: (src.claude && src.claude.modelo) || DEFAULT_PREF.claude.modelo,
      esforco: (src.claude && src.claude.esforco) || DEFAULT_PREF.claude.esforco,
    },
    gemini: {
      modelo: (src.gemini && src.gemini.modelo) || DEFAULT_PREF.gemini.modelo,
      esforco: (src.gemini && src.gemini.esforco) || DEFAULT_PREF.gemini.esforco,
    },
    papeis: {
      planejar: (src.papeis && src.papeis.planejar) || DEFAULT_PREF.papeis.planejar,
      revisar: (src.papeis && src.papeis.revisar) || DEFAULT_PREF.papeis.revisar,
    },
  };
}

function readCachedPref() {
  try {
    const raw = JSON.parse(localStorage.getItem(PREF_KEY) || 'null');
    if (!raw || typeof raw !== 'object') return;
    if (raw.preferencias) hm.pref = normalizePref(raw.preferencias);
    else if (raw.claude || raw.gemini) hm.pref = normalizePref(raw);
    if (opcoesOk(raw.opcoes)) hm.opcoes = raw.opcoes;
  } catch {}
}

function saveCachedPref() {
  try {
    localStorage.setItem(PREF_KEY, JSON.stringify({ preferencias: hm.pref, opcoes: hm.opcoes }));
  } catch {}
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
    if (id) localStorage.setItem(CONV_KEY, id);
    else localStorage.removeItem(CONV_KEY);
  } catch {}
}

function readOpenConv() {
  try { return localStorage.getItem(CONV_KEY) || null; } catch { return null; }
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

const DIAS_SEM = ['dom.', 'seg.', 'ter.', 'qua.', 'qui.', 'sex.', 'sáb.'];
// Quando a janela de uso renova: hora (hoje), "amanhã 03:59" ou "dom. 03:59"
function fmtRenovaCurto(iso) {
  const t = Date.parse(iso || '');
  if (!Number.isFinite(t)) return '';
  const dt = new Date(t), hj = new Date();
  const hm_ = `${pad(dt.getHours())}:${pad(dt.getMinutes())}`;
  const dias = Math.round((new Date(dt.getFullYear(), dt.getMonth(), dt.getDate()) - new Date(hj.getFullYear(), hj.getMonth(), hj.getDate())) / 864e5);
  if (dias <= 0) return hm_;
  if (dias === 1) return `amanhã ${hm_}`;
  if (dias < 7) return `${DIAS_SEM[dt.getDay()]} ${hm_}`;
  return `${pad(dt.getDate())}/${pad(dt.getMonth() + 1)} ${hm_}`;
}
function fmtFalta(ms) {
  const totMin = Math.max(1, Math.round(ms / 60000));
  const d = Math.floor(totMin / 1440), h = Math.floor((totMin % 1440) / 60), m = totMin % 60;
  if (d > 0) return h > 0 ? `${d} d ${h} h` : `${d} d`;
  if (h > 0) return m > 0 ? `${h} h ${m} min` : `${h} h`;
  return `${m} min`;
}
// Linha completa: "Renova às 18:49 · em 1 h 50 min" / "Renova dom. 03:59 · em 1 d 11 h"
function fmtRenova(iso, usado) {
  const t = Date.parse(iso || '');
  if (!Number.isFinite(t)) return Number(usado) > 0 ? '' : 'Sem uso nesta janela';
  const diff = t - Date.now();
  const quando = fmtRenovaCurto(iso);
  if (diff <= 0) return `Renovou ${/^\d/.test(quando) ? 'às ' : ''}${quando}`;
  return `Renova ${/^\d/.test(quando) ? 'às ' : ''}${quando} · em ${fmtFalta(diff)}`;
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
  const now = Date.now();
  const diff = Math.max(0, now - d.getTime());
  const min = Math.floor(diff / 60000);
  if (min < 1) return 'agora';
  if (min < 60) return `há ${min} min`;
  const hj = new Date(now);
  if (d.getFullYear() === hj.getFullYear() && d.getMonth() === hj.getMonth() && d.getDate() === hj.getDate()) {
    return `${pad(d.getHours())}:${pad(d.getMinutes())}`;
  }
  const ontem = new Date(hj.getFullYear(), hj.getMonth(), hj.getDate() - 1);
  if (d.getFullYear() === ontem.getFullYear() && d.getMonth() === ontem.getMonth() && d.getDate() === ontem.getDate()) {
    return 'ontem';
  }
  const dias = Math.floor(diff / 86400000);
  if (dias < 7) return `há ${dias} d`;
  return `${pad(d.getDate())}/${pad(d.getMonth() + 1)}`;
}

function toolLabel(name) {
  const k = String(name || '').trim();
  return (FERRAMENTAS[k] && FERRAMENTAS[k].nome) || k;
}

// etapa concluída, no passado ("Rodou um comando"); ferramenta desconhecida: "Usou <nome>"
function toolDone(name) {
  const k = String(name || '').trim();
  return (FERRAMENTAS[k] && FERRAMENTAS[k].feito) || `Usou ${k || 'uma ferramenta'}`;
}

function toolDoing(name) {
  const k = String(name || '').trim();
  return ((FERRAMENTAS[k] && FERRAMENTAS[k].fazendo) || `Usando ${k || 'ferramenta'}`) + '…';
}

function fmtToolsMeta(list) {
  if (!Array.isArray(list) || !list.length) return null;
  const uniq = [];
  for (const raw of list) {
    const lbl = toolLabel(raw);
    if (lbl && !uniq.includes(lbl)) uniq.push(lbl);
  }
  if (!uniq.length) return null;
  const full = `Usou: ${uniq.join(', ')}`;
  if (uniq.length > 3 || full.length > 48) {
    return { text: `Usou ${uniq.length} ${uniq.length === 1 ? 'ferramenta' : 'ferramentas'}`, title: full };
  }
  return { text: full, title: '' };
}

function stripFileMarkers(texto) {
  return String(texto || '')
    .replace(/\[\[arquivo:arq_[a-z0-9]{20}\]\]/g, '')
    .replace(/\n{3,}/g, '\n\n')
    .trim();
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
  btn.hidden = n === 0;
  btn.setAttribute('aria-label', n ? `Arquivos da conversa (${n})` : 'Arquivos da conversa');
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
  else {
    box.scrollTop = prevTop;
    hm.atBottom = (box.scrollHeight - box.scrollTop - box.clientHeight) <= 48;
    syncBoxMetrics(box);
    updateScrollBtnDOM();
  }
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
  if (String(f.tipo).startsWith('audio/')) return audioCardHTML(cid, f);
  const kind = fileIconKind(f.tipo, f.nome);
  return `<button type="button" class="hm-fcard" data-act="hmview" data-id="${esc(f.id)}" aria-label="Abrir arquivo ${esc(f.nome)}">
    <span class="hm-fic hm-ic-${esc(kind)}">${hmSvg(kind)}</span>
    <span class="hm-finfo">
      <span class="hm-fname" title="${esc(f.nome)}">${esc(f.nome)}</span>
      <span class="hm-fmeta">${esc(fileTypeLabel(f.tipo, f.nome))} · ${esc(fmtBytes(f.tamanho))}</span>
    </span>
  </button>`;
}

const VOZ_SVG = {
  mic: '<rect x="9" y="3.5" width="6" height="11" rx="3"/><path d="M5.5 11.5a6.5 6.5 0 0 0 13 0M12 18v2.5"/>',
  som: '<path d="M4 9.5h3.5L12 5.5v13l-4.5-4H4z"/><path d="M15.5 9a4 4 0 0 1 0 6M18 6.5a7.5 7.5 0 0 1 0 11"/>',
  parar: '<rect x="6.5" y="6.5" width="11" height="11" rx="2"/>',
  compose: '<path d="M12 4.5H6a2 2 0 0 0-2 2v11.5a2 2 0 0 0 2 2h11.5a2 2 0 0 0 2-2V12"/><path d="M18.5 3.5a2.1 2.1 0 0 1 3 3L12 16l-4 1 1-4z"/>',
  arrowup: '<path d="M12 19V5M6.5 10.5L12 5l5.5 5.5"/>',
  stopsq: '<rect x="7" y="7" width="10" height="10" rx="2" fill="currentColor" stroke="none"/>',
  play: '<path d="M8.5 6.2L18 12l-9.5 5.8z" fill="currentColor" stroke="none"/>',
  pause: '<rect x="7" y="6" width="3.5" height="12" rx="1" fill="currentColor" stroke="none"/><rect x="13.5" y="6" width="3.5" height="12" rx="1" fill="currentColor" stroke="none"/>',
  camera: '<path d="M4 8.5a2 2 0 0 1 2-2h2.2l1.3-2h5l1.3 2H18a2 2 0 0 1 2 2v9a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2z"/><circle cx="12" cy="13" r="3.2"/>',
  arrowright: '<path d="M5 12h14M13 6l6 6-6 6"/>',
};
const vozSvg = n => n === 'send2' ? ic('send') : VOZ_SVG[n] ? `<svg viewBox="0 0 24 24" aria-hidden="true">${VOZ_SVG[n]}</svg>` : hmSvg(n);

function fmtAudioSec(sec) {
  if (!Number.isFinite(sec) || sec < 0) return '0:00';
  const s = Math.round(sec);
  return `${Math.floor(s / 60)}:${pad(s % 60)}`;
}

// 28 alturas estáveis (5..24 px) derivadas do id do arquivo
function audioWaveBars(id) {
  let h = 2166136261;
  const s = String(id || 'audio');
  for (let i = 0; i < s.length; i++) {
    h ^= s.charCodeAt(i);
    h = Math.imul(h, 16777619);
  }
  const bars = [];
  for (let i = 0; i < 28; i++) {
    h ^= h << 13; h ^= h >>> 17; h ^= h << 5;
    const env = Math.sin(((i + 0.5) / 28) * Math.PI);
    const raw = ((h >>> 0) % 100) / 100;
    bars.push(Math.round(5 + (raw * 0.68 + env * 0.32) * 19));
  }
  return bars;
}

function syncAudioCardDOM(audio) {
  if (!audio) return;
  const card = audio.closest('.hm-aud');
  if (!card) return;
  const fid = audio.dataset.fid || '';
  if (Number.isFinite(audio.duration) && audio.duration > 0) hm.audioDur[fid] = audio.duration;
  const dur = (Number.isFinite(audio.duration) && audio.duration > 0) ? audio.duration : (hm.audioDur[fid] || 0);
  const cur = Number.isFinite(audio.currentTime) ? audio.currentTime : 0;
  const playing = !audio.paused && !audio.ended;
  const ratio = dur > 0 ? Math.max(0, Math.min(1, cur / dur)) : 0;
  const pct = Math.round(ratio * 100);
  card.classList.toggle('playing', playing);
  const btn = card.querySelector('.hm-aud-btn');
  if (btn) {
    btn.setAttribute('aria-label', playing ? 'Pausar áudio' : 'Tocar áudio');
    const c = btn.querySelector('.hm-aud-circle');
    if (c) c.innerHTML = vozSvg(playing ? 'pause' : 'play');
  }
  const wave = card.querySelector('.hm-aud-wave');
  if (wave) {
    wave.setAttribute('aria-valuenow', String(pct));
    const bars = wave.querySelectorAll('.hm-aud-bar');
    const filled = ratio > 0 ? Math.max(1, Math.round(ratio * bars.length)) : 0;
    bars.forEach((b, idx) => b.classList.toggle('on', idx < filled));
  }
  const tm = card.querySelector('.hm-aud-t');
  if (tm) {
    const show = (playing || (cur > 0 && !audio.ended)) ? cur : dur;
    tm.textContent = show > 0 ? fmtAudioSec(show) : '0:00';
  }
}

function pararAudioAtual(exceto) {
  document.querySelectorAll('audio.hm-aud-el').forEach(a => {
    if (a !== exceto && !a.paused) {
      try { a.pause(); } catch {}
      syncAudioCardDOM(a);
    }
  });
}

export function hmAudioToggle(fid, btn) {
  const card = (btn && btn.closest('.hm-aud')) || document.querySelector(`.hm-voz[data-fid="${typeof CSS !== 'undefined' && CSS.escape ? CSS.escape(fid) : fid}"] .hm-aud`);
  const audio = card && card.querySelector('audio.hm-aud-el');
  if (!audio) return;
  if (audio.paused || audio.ended) {
    pararLeitura();
    pararAudioAtual(audio);
    if (audio.ended) audio.currentTime = 0;
    const p = audio.play();
    if (p && typeof p.catch === 'function') p.catch(() => {});
  } else {
    audio.pause();
  }
  syncAudioCardDOM(audio);
}

export function hmAudioSeek(fid, el, e) {
  const card = el && el.closest('.hm-aud');
  const audio = card && card.querySelector('audio.hm-aud-el');
  if (!audio || !el || !e) return;
  const rect = el.getBoundingClientRect();
  if (!rect.width) return;
  const ratio = Math.max(0, Math.min(1, (e.clientX - rect.left) / rect.width));
  const dur = (Number.isFinite(audio.duration) && audio.duration > 0) ? audio.duration : (hm.audioDur[fid] || 0);
  if (dur > 0) {
    audio.currentTime = ratio * dur;
    syncAudioCardDOM(audio);
  }
}

// Áudio (mensagem de voz ou arquivo de áudio): cápsula própria com forma de onda e transcrição embaixo
function audioCardHTML(cid, f) {
  const recente = Date.now() - (f.criado || 0) < 10 * 60000;
  const tr = f.transcricao
    ? `<p class="hm-voz-tr">${esc(f.transcricao)}</p>`
    : f.origem === 'dono' && recente && hm.runs[cid]
      ? `<p class="hm-voz-tr pend"><span class="hm-pulse"></span>Transcrevendo…</p>`
      : '';
  const bars = audioWaveBars(f.id);
  const dur = hm.audioDur[f.id] || 0;
  return `<div class="hm-voz" data-fid="${esc(f.id)}">
    <div class="hm-aud">
      <audio class="hm-aud-el" preload="metadata" hidden src="${fileUrl(f.id)}" data-fid="${esc(f.id)}" aria-label="${esc(f.nome)}"></audio>
      <button type="button" class="hm-aud-btn" data-act="hmaudio" data-fid="${esc(f.id)}" aria-label="Tocar áudio">
        <span class="hm-aud-circle" aria-hidden="true">${vozSvg('play')}</span>
      </button>
      <div class="hm-aud-wave" role="slider" tabindex="0" data-act="hmaudioseek" data-fid="${esc(f.id)}" aria-label="Progresso do áudio" aria-valuemin="0" aria-valuemax="100" aria-valuenow="0">
        ${bars.map(h => `<i class="hm-aud-bar" style="height:${h}px"></i>`).join('')}
      </div>
      <span class="hm-aud-t">${dur > 0 ? esc(fmtAudioSec(dur)) : '0:00'}</span>
    </div>
    ${tr}
  </div>`;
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
    const quem = f.origem === 'dono' ? 'Você' : 'Estela';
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
    ${c && c.titulo ? `<p class="meta tight">${esc(c.titulo)}</p>` : ''}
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

export function hmCopyMsg(mid, btn) {
  const list = (hm.convId && hm.msgsByConv[hm.convId]) || [];
  const msg = list.find(m => String(m.id) === String(mid));
  if (!msg) return;
  const clean = stripFileMarkers(msg.texto);
  if (!clean) return;
  if (!navigator.clipboard || !navigator.clipboard.writeText) {
    toast('Não foi possível copiar neste navegador.');
    return;
  }
  navigator.clipboard.writeText(clean).then(() => {
    toast('Copiado');
    if (btn && btn.isConnected) {
      btn.classList.add('ok');
      btn.innerHTML = hmSvg('check');
      setTimeout(() => {
        if (btn.isConnected) {
          btn.classList.remove('ok');
          btn.innerHTML = hmSvg('copy');
        }
      }, 1600);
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
  const run = hm.convId ? hm.runs[hm.convId] : null;
  const showStop = !!(run && !txt && !hasReady && !uploading);
  if (hint) hint.hidden = !uploading;
  if (!btn) return;
  const circ = btn.querySelector('.hm-send-circle');
  if (showStop) {
    btn.classList.add('is-stop');
    btn.dataset.act = 'hmstop';
    btn.dataset.run = run.runId;
    btn.disabled = !!run.stopping;
    btn.title = run.stopping ? 'Parando…' : 'Parar resposta';
    btn.setAttribute('aria-label', run.stopping ? 'Parando resposta' : 'Parar resposta');
    if (circ) circ.innerHTML = vozSvg('stopsq');
    return;
  }
  btn.classList.remove('is-stop');
  btn.dataset.act = 'hmsend';
  delete btn.dataset.run;
  btn.disabled = hm.sending || uploading || (!txt && !hasReady);
  if (circ) circ.innerHTML = vozSvg('arrowup');
  if (uploading) {
    btn.title = 'Enviando anexos…';
    btn.setAttribute('aria-label', 'Enviando anexos…');
  } else {
    btn.removeAttribute('title');
    btn.setAttribute('aria-label', 'Enviar mensagem');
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
  const cid = hm.convId;
  const recent = convFilesList(cid).slice(0, 4);
  $('#layer').innerHTML = sheet(`
    <h2 class="hm-att-dlg-h">Anexar</h2>
    <div class="hm-att-opts" role="group" aria-label="Escolher origem do anexo">
      <button type="button" class="hm-att-opt" data-act="hmattpick" data-kind="cam">
        <span class="hm-att-opt-c" aria-hidden="true">${vozSvg('camera')}</span>
        <span class="hm-att-opt-l">Câmera</span>
      </button>
      <button type="button" class="hm-att-opt" data-act="hmattpick" data-kind="img">
        <span class="hm-att-opt-c" aria-hidden="true">${hmSvg('img')}</span>
        <span class="hm-att-opt-l">Fotos</span>
      </button>
      <button type="button" class="hm-att-opt" data-act="hmattpick" data-kind="file">
        <span class="hm-att-opt-c" aria-hidden="true">${hmSvg('doc')}</span>
        <span class="hm-att-opt-l">Arquivo</span>
      </button>
    </div>
    ${recent.length ? `<div class="hm-att-rec">
      <div class="hm-att-rec-h">Arquivos desta conversa</div>
      <div class="hm-att-rec-grid">
        ${recent.map(f => {
          const img = isDisplayImage(f.tipo);
          const kind = fileIconKind(f.tipo, f.nome);
          return `<button type="button" class="hm-att-rec-th" data-act="hmview" data-id="${esc(f.id)}" aria-label="Abrir ${esc(f.nome)}" title="${esc(f.nome)}">
            ${img
              ? `<img src="${fileUrl(f.id)}" loading="lazy" alt="${esc(f.nome)}">`
              : `<span class="hm-att-rec-ic">${hmSvg(kind)}</span><span class="hm-att-rec-nm">${esc(fileTypeLabel(f.tipo, f.nome))}</span>`}
          </button>`;
        }).join('')}
      </div>
    </div>` : ''}
    <p class="hm-att-lim">Até ${MAX_ANEXOS} arquivos, 20 MB cada</p>
  `, 'Anexar', 'div', '', 'hm-att-dlg');
}

export function hmAttachPick(kind) {
  const id = kind === 'cam' ? '#hm-file-cam' : kind === 'img' ? '#hm-file-img' : '#hm-file-in';
  const inp = $(id) || $('#hm-file-in');
  if (inp) inp.click();
  if ($('#layer').innerHTML) closeLayer();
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
function shortPlanName(name) {
  const s = String(name || 'Plano').trim();
  // cota de Claude/GPT dentro do Antigravity: não é o Claude nem o ChatGPT do Hermes
  if (/antigravity/i.test(s) && !/^gemini/i.test(s)) return 'Claude AG';
  if (/^(chatgpt|gpt|openai|codex)\b/i.test(s)) return 'GPT';
  const m = s.match(/^(claude|gemini)\b/i);
  if (m) return m[1][0].toUpperCase() + m[1].slice(1).toLowerCase();
  return s.length > 10 ? s.split(/\s+/)[0].slice(0, 10) : s;
}

// Renovação bem curta para a faixa: "18:50" (hoje), "seg 04:00" (próximos dias), "19/12" (mais longe)
function fmtRenovaMini(iso) {
  const t = Date.parse(iso || '');
  if (!Number.isFinite(t) || t <= Date.now()) return '';
  const dt = new Date(t), hj = new Date();
  const hm_ = `${pad(dt.getHours())}:${pad(dt.getMinutes())}`;
  const dias = Math.round((new Date(dt.getFullYear(), dt.getMonth(), dt.getDate()) - new Date(hj.getFullYear(), hj.getMonth(), hj.getDate())) / 864e5);
  if (dias <= 0) return hm_;
  if (dias < 7) return `${DIAS_SEM[dt.getDay()].replace('.', '')} ${hm_}`;
  return `${pad(dt.getDate())}/${pad(dt.getMonth() + 1)}`;
}

function shortWindowLabel(j) {
  const s = `${j.id || ''} ${j.nome || ''}`.toLowerCase();
  if (/seman|week|7\s*d/.test(s)) return 'sem.';
  if (/5\s*h|sess[aã]o|session/.test(s)) return '5h';
  if (/dia|day|24\s*h|di[aá]ri/.test(s)) return 'dia';
  if (/m[eê]s|month|30\s*d/.test(s)) return 'mês';
  if (/hora|hour|1\s*h/.test(s)) return '1h';
  const n = String(j.nome || j.id || '').trim();
  return n.length > 6 ? n.slice(0, 5) + '.' : n;
}

function statusBadgeHTML() {
  if (hm.statusErr && !hm.status) {
    return `<span class="hm-st off" title="${esc(hm.statusErr)}"><i class="hm-dot"></i><span>Sem conexão</span></span>`;
  }
  if (!hm.status) {
    return `<span class="hm-st off"><i class="hm-dot"></i><span>${hm.statusLoading ? 'Verificando…' : 'Sem leitura'}</span></span>`;
  }
  if (hm.status.configurado === false) {
    return `<span class="hm-st off" title="Estela não configurada"><i class="hm-dot"></i><span>Não configurada</span></span>`;
  }
  if (hm.status.online) {
    const lat = hm.status.latencia != null ? ` title="Latência: ${esc(hm.status.latencia)} ms"` : '';
    return `<span class="hm-st on"${lat}><i class="hm-dot"></i><span>Online</span></span>`;
  }
  return `<span class="hm-st off" title="Offline (o computador pode estar desligado)"><i class="hm-dot"></i><span>Offline</span></span>`;
}

// "ChatGPT Plus (Hermes)" -> "Plus · Hermes"; "Gemini (Antigravity)" -> "Antigravity"
function subPlano(nome) {
  const s = String(nome || '');
  const origem = (s.match(/\(([^)]+)\)\s*$/) || [])[1] || '';
  if (/antigravity/i.test(s) && !/^gemini/i.test(s)) return 'Antigravity';
  const plano = s.replace(/\([^)]*\)\s*$/, '').trim().split(/\s+/).slice(1).join(' ');
  return [plano, origem].filter(Boolean).join(' · ');
}

function janelaTopo(js) {
  let top = js[0];
  for (const j of js) if ((Number(j.usado) || 0) > (Number(top.usado) || 0)) top = j;
  return top;
}

function usoMiniHTML() {
  const st = hm.status;
  const uso = st && st.uso;
  const planos = uso && Array.isArray(uso.planos) ? uso.planos : [];
  if (!planos.length) {
    return `<span class="hm-umini-empty">${hm.statusLoading && !st ? 'Verificando planos…' : 'Uso dos planos'}</span>`;
  }
  return `<span class="hm-ucs" style="grid-template-columns:repeat(${planos.length},minmax(0,1fr))">` + planos.map(p => {
    const nm = shortPlanName(p.nome || p.id);
    const full = p.nome || p.id || 'Plano';
    const js = Array.isArray(p.janelas) ? p.janelas : [];
    if (p.erro || !js.length) {
      return `<span class="hm-uc" title="${esc(full + (p.erro ? ': ' + p.erro : ''))}">
        <span class="hm-uc-nm">${esc(nm)}</span>
        <span class="hm-uc-pct ${p.erro ? 'err' : ''}">${p.erro ? 'erro' : '—'}</span>
        <span class="hm-uc-bar" aria-hidden="true"></span>
        <span class="hm-uc-ren">&nbsp;</span>
      </span>`;
    }
    const top = janelaTopo(js);
    const pct = Math.max(0, Math.min(100, Number(top.usado) || 0));
    const lv = barLevel(pct);
    const ren = fmtRenovaMini(top.renova);
    const tip = `${full} · ${top.nome || top.id}: ${fmtPct(pct)}${top.renova ? ' · ' + fmtRenova(top.renova, top.usado) : ''}`;
    return `<span class="hm-uc" title="${esc(tip)}">
      <span class="hm-uc-nm">${esc(nm)}</span>
      <span class="hm-uc-pct hm-lv-${lv}">${Math.round(pct)}%<small>${esc(shortWindowLabel(top).replace('.', ''))}</small></span>
      <span class="hm-uc-bar" aria-hidden="true"><i class="hm-bar-f hm-lv-${lv}" style="width:${pct}%"></i></span>
      <span class="hm-uc-ren">${ren ? esc(ren) : '&nbsp;'}</span>
    </span>`;
  }).join('') + '</span>';
}

function usoMetaHTML() {
  const st = hm.status;
  const uso = st && st.uso;
  const parts = [];
  if (st && st.configurado !== false && !st.online) {
    parts.push(`<span class="hm-uoff">Offline (o computador pode estar desligado)</span>`);
  }
  if (uso && uso.coletado) {
    const upd = fmtAtualizado(uso.coletado);
    if (upd.txt) parts.push(`<span class="hm-uupd${upd.stale ? ' stale' : ''}">${esc(upd.txt)}${upd.stale ? ' · leitura antiga' : ''}</span>`);
  }
  if (hm.statusErr) {
    parts.push(`<span class="hm-uwarn">${esc(hm.statusErr)}</span>`);
  }
  return parts.join('');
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
  return `<div class="hm-ut">
    ${planos.map(p => {
      const janelas = Array.isArray(p.janelas) ? p.janelas : [];
      return `<div class="hm-ut-row">
        <div class="hm-ut-nm" title="${esc(p.nome || p.id || 'Plano')}">${esc(shortPlanName(p.nome || p.id))}<small>${esc(subPlano(p.nome))}</small></div>
        ${p.erro
          ? `<div class="hm-ut-err">${esc(p.erro)}</div>`
          : janelas.length
            ? `<div class="hm-ut-ws">${janelas.map(j => {
                const pct = Math.max(0, Math.min(100, Number(j.usado) || 0));
                const lv = barLevel(pct);
                const t = Date.parse(j.renova || '');
                const falta = Number.isFinite(t) && t > Date.now() ? fmtFalta(t - Date.now()) : '';
                const quando = Number.isFinite(t) && t > Date.now() ? fmtRenovaCurto(j.renova) : '';
                return `<div class="hm-ut-w" title="${esc(fmtRenova(j.renova, j.usado))}">
                  <div class="hm-ut-wh"><span class="hm-ut-wl">${esc(shortWindowLabel(j))}</span><b class="hm-lv-${lv}">${fmtPct(pct)}</b></div>
                  <div class="hm-bar" role="progressbar" aria-valuenow="${Math.round(pct)}" aria-valuemin="0" aria-valuemax="100" aria-label="${esc((p.nome || 'Plano') + ' · ' + (j.nome || 'uso'))}"><i class="hm-bar-f hm-lv-${lv}" style="width:${pct}%"></i></div>
                  <div class="hm-ut-wr">${quando ? `<span>↻ ${esc(quando)}</span>${falta ? `<span class="f">em ${esc(falta)}</span>` : ''}` : `<span>${Number(j.usado) > 0 ? '&nbsp;' : 'sem uso'}</span>`}</div>
                </div>`;
              }).join('')}</div>`
            : `<div class="hm-ut-err meta">Sem janelas registradas.</div>`}
      </div>`;
    }).join('')}
  </div>`;
}

function patchUsoDOM() {
  const badge = $('#hm-status-badge');
  if (badge) badge.innerHTML = statusBadgeHTML();
  const mini = $('#hm-uso-mini');
  if (mini) mini.innerHTML = usoMiniHTML();
  const slot = $('#hm-uso-slot');
  if (slot) slot.innerHTML = usoBodyHTML();
  const meta = $('#hm-uso-meta');
  if (meta) meta.innerHTML = usoMetaHTML();
  const btn = $('#hm-refresh-btn');
  if (btn) {
    btn.disabled = hm.statusLoading;
    const sp = btn.querySelector('span');
    if (sp) sp.textContent = hm.statusLoading ? 'Atualizando…' : 'Atualizar';
  }
}

export function hmToggleUso() {
  hm.usoAberto = !hm.usoAberto;
  try { localStorage.setItem(USO_OPEN_KEY, hm.usoAberto ? '1' : '0'); } catch {}
  const card = $('#hm-uso-card');
  if (card) card.classList.toggle('open', hm.usoAberto);
  const btn = $('.hm-utoggle');
  if (btn) btn.setAttribute('aria-expanded', hm.usoAberto ? 'true' : 'false');
  const det = $('#hm-uso-det');
  if (det) det.hidden = !hm.usoAberto;
}

/* ---------- preferências de modelos e esforço ---------- */
function modelChipLabel() {
  const c = (hm.pref && hm.pref.claude) || DEFAULT_PREF.claude;
  const modelos = (hm.opcoes && hm.opcoes.claude && hm.opcoes.claude.modelos) || DEFAULT_OPCOES.claude.modelos;
  const esforcos = (hm.opcoes && hm.opcoes.claude && hm.opcoes.claude.esforcos) || DEFAULT_OPCOES.claude.esforcos;
  const mObj = modelos.find(x => x.id === c.modelo);
  const eObj = esforcos.find(x => x.id === c.esforco);
  const mDef = c.modelo === 'padrao';
  const eDef = c.esforco === 'padrao';
  if (mDef && eDef) return 'Padrão';
  const mNome = mDef ? 'Padrão' : ((mObj && mObj.nome) || c.modelo);
  const eNome = (eObj && eObj.nome) || c.esforco;
  if (eDef) return mNome;
  return `${mNome} · ${eNome}`;
}

function patchModelChipDOM() {
  const chip = $('#hm-model-chip');
  if (!chip) return;
  const lbl = modelChipLabel();
  const sp = chip.querySelector('.hm-mchip-lbl');
  if (sp) sp.textContent = lbl;
  chip.setAttribute('aria-label', `Escolher modelo e esforço: ${lbl}`);
}

function modelOptHTML(m, on, prov) {
  return `<button type="button" class="hm-mopt" role="radio" aria-checked="${on ? 'true' : 'false'}" data-act="hmsetpref" data-prov="${prov}" data-field="modelo" data-val="${esc(m.id)}">
            <span class="hm-mopt-dot" aria-hidden="true"></span>
            <span class="hm-mopt-txt">
              <span class="hm-mopt-nm">${esc(m.nome)}</span>
              ${m.nota ? `<span class="hm-mopt-nota">${esc(m.nota)}</span>` : ''}
            </span>
          </button>`;
}

// select de um papel (planejar/revisar), com os modelos agrupados por Claude e GPT
function papelSelectHTML(f, atual, modelos) {
  const grupos = [];
  for (const m of modelos) {
    if (!m.grupo) continue;
    let g = grupos.find(x => x.nome === m.grupo);
    if (!g) grupos.push(g = { nome: m.grupo, itens: [] });
    g.itens.push(m);
  }
  const opt = m => `<option value="${esc(m.id)}"${m.id === atual ? ' selected' : ''}>${esc(m.nome)}</option>`;
  const auto = modelos.find(m => m.id === 'auto');
  return `<label class="hm-papel">
          <span class="hm-papel-txt"><span class="hm-papel-nm">${esc(f.nome)}</span>${f.nota ? `<span class="hm-mopt-nota">${esc(f.nota)}</span>` : ''}</span>
          <select data-papel="${esc(f.id)}" aria-label="Modelo para ${esc(f.nome.toLowerCase())}">
            ${auto ? opt(auto) : ''}
            ${grupos.map(g => `<optgroup label="${esc(g.nome)}">${g.itens.map(opt).join('')}</optgroup>`).join('')}
          </select>
        </label>`;
}

function modelsBodyHTML() {
  const op = opcoesOk(hm.opcoes) ? hm.opcoes : DEFAULT_OPCOES;
  const cl = (hm.pref && hm.pref.claude) || DEFAULT_PREF.claude;
  const gm = (hm.pref && hm.pref.gemini) || DEFAULT_PREF.gemini;
  const pp = (hm.pref && hm.pref.papeis) || DEFAULT_PREF.papeis;
  const gmAuto = gm.modelo === 'auto';
  const gmCarbon = gm.modelo === 'carbon';
  const clMods = op.claude.modelos;
  const clEsfs = op.claude.esforcos;
  const gmMods = op.gemini.modelos;
  const gmEsfs = op.gemini.esforcos;
  const clAtual = clMods.find(m => m.id === cl.modelo);
  const clProv = (clAtual && clAtual.prov) || 'anthropic';
  const semGrupo = clMods.filter(m => !m.grupo);
  const grupos = [];
  for (const m of clMods) {
    if (!m.grupo) continue;
    let g = grupos.find(x => x.nome === m.grupo);
    if (!g) grupos.push(g = { nome: m.grupo, itens: [] });
    g.itens.push(m);
  }

  return `
    <section class="hm-msec" aria-labelledby="hm-ms-claude">
      <h3 id="hm-ms-claude" class="hm-msec-h">Quem responde aqui no chat</h3>
      <div class="hm-mopts" role="radiogroup" aria-label="Modelo do chat">
        ${semGrupo.map(m => modelOptHTML(m, cl.modelo === m.id, 'claude')).join('')}
        ${grupos.map(g => `<span class="hm-mgrp" aria-hidden="true">${esc(g.nome)}</span>
        ${g.itens.map(m => modelOptHTML(m, cl.modelo === m.id, 'claude')).join('')}`).join('')}
      </div>
      <div class="hm-ef-head">
        <span class="hm-ef-lbl">Esforço</span>
        ${clProv !== 'anthropic' ? `<span class="hm-ef-sub">GPT vai até Muito alto</span>` : ''}
      </div>
      <div class="hm-ef-seg hm-ef-6" role="radiogroup" aria-label="Esforço do modelo do chat">
        ${clEsfs.map(e => {
          const dis = !!(e.so && e.so !== clProv);
          const on = cl.esforco === e.id;
          return `<button type="button" class="hm-ef-btn" role="radio" aria-checked="${on ? 'true' : 'false'}" data-act="hmsetpref" data-prov="claude" data-field="esforco" data-val="${esc(e.id)}"${dis ? ' disabled' : ''}>${esc(e.nome)}</button>`;
        }).join('')}
      </div>
      <p class="meta hm-ef-help">Mais esforço pensa mais antes de responder: fica mais lento e gasta mais do plano.</p>
    </section>

    <section class="hm-msec" aria-labelledby="hm-ms-papeis">
      <h3 id="hm-ms-papeis" class="hm-msec-h">Papéis em trabalhos grandes</h3>
      <div class="hm-papeis">
        ${op.papeis.funcoes.map(f => papelSelectHTML(f, pp[f.id] || 'auto', op.papeis.modelos)).join('')}
        <div class="hm-papel hm-papel-fixo">
          <span class="hm-papel-txt"><span class="hm-papel-nm">Construir</span><span class="hm-mopt-nota">Sempre o Gemini, pelo Antigravity</span></span>
          <span class="hm-papel-val">Gemini</span>
        </div>
      </div>
      <p class="meta hm-ef-help">Automático segue o fluxo combinado: Claude planeja, Gemini constrói e GPT revisa.</p>
    </section>

    <section class="hm-msec" aria-labelledby="hm-ms-gemini">
      <h3 id="hm-ms-gemini" class="hm-msec-h">Gemini — modelo que constrói (Antigravity)</h3>
      <div class="hm-mopts" role="radiogroup" aria-label="Modelo do Gemini">
        ${gmMods.map(m => {
          const on = gm.modelo === m.id;
          return `<button type="button" class="hm-mopt" role="radio" aria-checked="${on ? 'true' : 'false'}" data-act="hmsetpref" data-prov="gemini" data-field="modelo" data-val="${esc(m.id)}">
            <span class="hm-mopt-dot" aria-hidden="true"></span>
            <span class="hm-mopt-txt">
              <span class="hm-mopt-nm">${esc(m.nome)}</span>
              ${m.nota ? `<span class="hm-mopt-nota">${esc(m.nota)}</span>` : ''}
            </span>
          </button>`;
        }).join('')}
      </div>
      <div class="hm-ef-head">
        <span class="hm-ef-lbl">Esforço</span>
        ${gmAuto ? `<span class="hm-ef-sub">O Hermes escolhe</span>` : ''}
      </div>
      <div class="hm-ef-seg hm-ef-4${gmAuto ? ' disabled' : ''}" role="radiogroup" aria-label="Esforço do Gemini">
        ${gmEsfs.map(e => {
          const dis = gmAuto || (gmCarbon && e.id === 'xhigh');
          const on = !gmAuto && (gmCarbon && gm.esforco === 'xhigh' ? e.id === 'high' : gm.esforco === e.id);
          return `<button type="button" class="hm-ef-btn" role="radio" aria-checked="${on ? 'true' : 'false'}" data-act="hmsetpref" data-prov="gemini" data-field="esforco" data-val="${esc(e.id)}"${dis ? ' disabled' : ''}>${esc(e.nome)}</button>`;
        }).join('')}
      </div>
    </section>

    <section class="hm-msec" aria-labelledby="hm-ms-voz">
      <h3 id="hm-ms-voz" class="hm-msec-h">Voz</h3>
      <button type="button" id="hm-lerauto" class="hm-switch" role="switch" aria-checked="${lerAuto() ? 'true' : 'false'}" data-act="hmlerauto">
        <span class="hm-switch-txt">Ler a resposta em voz alta quando eu mandar áudio</span>
        <span class="hm-switch-k" aria-hidden="true"></span>
      </button>
      <p class="meta hm-ef-help">A voz usada é a do seu aparelho. Em qualquer resposta dá para tocar no alto-falante para ouvir.</p>
    </section>`;
}

function patchModelsSheetDOM() {
  const body = $('#hm-models-body');
  if (body) body.innerHTML = modelsBodyHTML();
}

function flashPrefSaved() {
  const el = $('#hm-pref-saved');
  if (!el) return;
  el.hidden = false;
  clearTimeout(hm.prefSavedTimer);
  hm.prefSavedTimer = setTimeout(() => {
    if (el.isConnected) el.hidden = true;
  }, 2200);
}

export async function hmLoadPrefs(force = false) {
  if (hm.prefLoading) return;
  if (hm.prefLoaded && !force) return;
  hm.prefLoading = true;
  try {
    const r = await hmReq('GET', '/api/hermes/preferencias');
    if (r && r.preferencias) hm.pref = normalizePref(r.preferencias);
    if (r && opcoesOk(r.opcoes)) hm.opcoes = r.opcoes;
    hm.prefLoaded = true;
    saveCachedPref();
    patchModelChipDOM();
    patchModelsSheetDOM();
  } catch {
    // mantém o cache local ou o padrão quando offline
  } finally {
    hm.prefLoading = false;
  }
}

export function hmOpenModelsSheet() {
  $('#layer').innerHTML = sheet(`
    <div class="hm-mdlg-head">
      <h2>Modelos</h2>
      <span id="hm-pref-saved" class="hm-saved" role="status" aria-live="polite" hidden>Salvo</span>
    </div>
    <p class="meta hm-mdlg-note">A escolha vale para as próximas mensagens de todas as conversas.</p>
    <div id="hm-models-body" class="hm-models-body">${modelsBodyHTML()}</div>
    <div class="btns"><span class="sp"></span><button type="button" class="btn pri" data-act="close">Fechar</button></div>
  `, 'Modelos', 'div', '', 'hm-models-dlg');
  if (!hm.prefLoaded) hmLoadPrefs(true);
}

export async function hmSetPref(prov, field, val) {
  if (!val) return;
  if (prov === 'papeis') {
    if (field !== 'planejar' && field !== 'revisar') return;
  } else if ((prov !== 'claude' && prov !== 'gemini') || (field !== 'modelo' && field !== 'esforco')) return;
  if (prov === 'claude') {
    const mods = (opcoesOk(hm.opcoes) ? hm.opcoes : DEFAULT_OPCOES).claude.modelos;
    const id = field === 'modelo' ? val : hm.pref.claude.modelo;
    const m = mods.find(x => x.id === id);
    const gpt = !!(m && m.prov && m.prov !== 'anthropic');
    if (field === 'esforco' && gpt && val === 'max') return;
    if (field === 'modelo' && gpt && hm.pref.claude.esforco === 'max') {
      return hmSetPrefPatch('claude', { modelo: val, esforco: 'xhigh' });
    }
  }
  if (prov === 'gemini' && field === 'esforco') {
    if (hm.pref.gemini.modelo === 'auto') return;
    if (hm.pref.gemini.modelo === 'carbon' && val === 'xhigh') return;
  }
  const patch = { [field]: val };
  if (prov === 'gemini' && field === 'modelo' && val === 'carbon' && hm.pref.gemini.esforco === 'xhigh') {
    patch.esforco = 'high';
  }
  return hmSetPrefPatch(prov, patch);
}

async function hmSetPrefPatch(prov, patch) {
  const cur = hm.pref[prov] || {};
  if (Object.entries(patch).every(([k, v]) => cur[k] === v)) return;

  const prev = { claude: { ...hm.pref.claude }, gemini: { ...hm.pref.gemini }, papeis: { ...hm.pref.papeis } };
  hm.pref[prov] = { ...cur, ...patch };
  saveCachedPref();
  patchModelChipDOM();
  patchModelsSheetDOM();
  buzz(5);

  const seq = ++hm.prefSeq;
  try {
    const r = await hmReq('PUT', '/api/hermes/preferencias', { [prov]: patch });
    if (seq !== hm.prefSeq) return;
    if (r && r.preferencias) {
      hm.pref = normalizePref(r.preferencias);
      saveCachedPref();
      patchModelChipDOM();
      patchModelsSheetDOM();
    }
    flashPrefSaved();
  } catch (e) {
    if (seq !== hm.prefSeq) return;
    hm.pref = prev;
    saveCachedPref();
    patchModelChipDOM();
    patchModelsSheetDOM();
    toast(e.message || 'Não consegui salvar a preferência.');
  }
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
// A leitura guardada no aparelho só serve para desenhar logo; a tela Hoje busca a do servidor
// na primeira vez e de novo quando passa de POLL_MS (no máximo uma tentativa por POLL_MS, mesmo com erro).
function hmTodayRefresh() {
  if (hm.statusLoading) return;
  const t = Date.now();
  if (hm.lastStatusAt && t - hm.lastStatusAt < POLL_MS) return;
  if (hm.bgAt && t - hm.bgAt < POLL_MS) return;
  hm.bgAt = t;
  setTimeout(() => { hmFetchStatus({ silent: true }); }, 0);
}

export function hmTodayCard() {
  const me = MV.me();
  if (me && me.hermes === false) return '';
  hmTodayRefresh();
  const uso = hm.status && hm.status.uso;
  const planos = uso && Array.isArray(uso.planos) ? uso.planos : [];
  let body = '';
  if (planos.length) {
    const upd = fmtAtualizado(uso.coletado);
    const resumo = planos.map(p => {
      if (p.erro) return { nome: p.nome || p.id, erro: true, max: null };
      const js = Array.isArray(p.janelas) ? p.janelas : [];
      const max = js.length ? Math.max(...js.map(j => Number(j.usado) || 0)) : null;
      const top = js.find(j => (Number(j.usado) || 0) === max);
      const ren = top && Date.parse(top.renova || '') > Date.now() ? fmtRenova(top.renova, top.usado) : '';
      return { nome: p.nome || p.id, erro: false, max, ren };
    });
    const linhaTxt = resumo.map(x => `${x.nome} ${x.erro ? 'erro' : x.max == null ? '—' : fmtPct(x.max)}`).join(' · ');
    body = `<a class="hm-today-link" href="#hermes" aria-label="Planos de IA: ${esc(linhaTxt)}. Abrir Estela">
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
            ${x.ren ? `<span class="hm-today-ren">${esc(x.ren)}</span>` : ''}
          </div>`;
        }).join('')}
      </div>
      ${upd.txt ? `<div class="hm-today-foot${upd.stale ? ' stale' : ''}">${esc(upd.txt)}</div>` : ''}
    </a>`;
  } else {
    body = `<a class="hm-today-link" href="#hermes" aria-label="Abrir Estela e ver uso dos planos de IA">
      <p class="meta hm-today-empty">${hm.statusLoading ? 'Verificando uso dos planos…' : 'Ainda sem dados de uso · Abrir Estela'}</p>
    </a>`;
  }
  // recolher é só no celular (no computador o card fica sempre aberto e sem botão)
  if (!matchMedia('(max-width:760px)').matches) return `<section id="hm-today-card" class="card hm-today" style="--c:var(--violet)">
    <div class="ch"><h2>Planos de IA</h2><div class="x"><a class="btn sm" href="#hermes">Abrir</a></div></div>
    ${body}
  </section>`;
  const rec = getHojeRec().includes('hm');
  return `<section id="hm-today-card" class="card hm-today h-col${rec ? ' rec' : ''}" style="--c:var(--violet)" data-hcol="hm">
    <div class="ch"><h2 class="ch-h"><button type="button" class="ch-tog" data-act="htog" data-id="hm" aria-expanded="${!rec}" aria-controls="hc-hm"><span class="ch-t">Planos de IA</span><span class="ch-chev" aria-hidden="true">${ic('down')}</span></button></h2><div class="x"><a class="btn sm" href="#hermes">Abrir</a></div></div>
    <div class="cbody" id="hc-hm">${body}</div>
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

function updateScrollBtnDOM() {
  const box = $('#hm-msgs');
  const btn = $('#hm-scroll-btn');
  if (!box || !btn) return;
  const dist = box.scrollHeight - box.scrollTop - box.clientHeight;
  if (dist <= 80) hm.unreadBelow = false;
  btn.hidden = dist <= 200;
  const dot = btn.querySelector('.hm-scroll-dot');
  if (dot) dot.hidden = !hm.unreadBelow;
}

let hmLayoutRaf = 0;
let lastBoxW = 0;
let lastBoxH = 0;

// A barra lateral e o painel de uso podem mudar o espaço do chat mesmo
// depois do resize da janela. Acompanhe a caixa real, não só a viewport.
let observedBox = null;
const boxObserver = typeof ResizeObserver === 'undefined' ? null : new ResizeObserver(entries => {
  for (const { target } of entries) {
    if (target !== observedBox || !target.isConnected) continue;
    if (target.clientWidth !== lastBoxW || target.clientHeight !== lastBoxH) scheduleHmLayoutSync();
  }
});

function syncBoxMetrics(box) {
  if (boxObserver && observedBox !== box) {
    boxObserver.disconnect();
    observedBox = box;
    if (box) boxObserver.observe(box);
  }
  if (!box) { lastBoxW = 0; lastBoxH = 0; return; }
  lastBoxW = box.clientWidth;
  lastBoxH = box.clientHeight;
}

function syncHmViewportLayout() {
  hmLayoutRaf = 0;
  if (route() !== 'hermes') return;
  const inp = $('#hm-input');
  if (inp) hmResizeInput(inp);
  const box = $('#hm-msgs');
  if (box) {
    if (hm.atBottom) {
      box.scrollTop = box.scrollHeight;
      hm.unreadBelow = false;
    }
    syncBoxMetrics(box);
    updateScrollBtnDOM();
  }
}

function scheduleHmLayoutSync() {
  if (route() !== 'hermes' || hmLayoutRaf) return;
  hmLayoutRaf = requestAnimationFrame(syncHmViewportLayout);
}

export function hmScrollToBottom() {
  const box = $('#hm-msgs');
  if (!box) return;
  hm.unreadBelow = false;
  hm.atBottom = true;
  syncBoxMetrics(box);
  box.scrollTo({ top: box.scrollHeight, behavior: reduce && reduce.matches ? 'auto' : 'smooth' });
  const btn = $('#hm-scroll-btn');
  if (btn) btn.hidden = true;
  const dot = btn && btn.querySelector('.hm-scroll-dot');
  if (dot) dot.hidden = true;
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
  const prevBox = $('#hm-msgs');
  const sameConv = prevBox && prevBox.dataset.cid === String(hm.convId || '');
  const prevTop = sameConv ? prevBox.scrollTop : null;
  const wasNear = sameConv ? (prevBox.scrollHeight - prevBox.scrollTop - prevBox.clientHeight < 130) : false;

  wrap.innerHTML = chatPaneHTML();
  const shell = $('#hm-shell');
  if (shell) {
    shell.classList.toggle('open', !!hm.convId);
    syncChromeInert();
  }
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
  if (opts.scroll || wasNear) {
    // já no lugar certo no mesmo quadro (sem passar pelo topo) e segue no fim enquanto imagens e áudios carregam
    grudarNoFim();
  } else if (prevTop != null) {
    const newBox = $('#hm-msgs');
    if (newBox) {
      newBox.scrollTop = prevTop;
      hm.atBottom = (newBox.scrollHeight - newBox.scrollTop - newBox.clientHeight) <= 48;
      syncBoxMetrics(newBox);
    }
    updateScrollBtnDOM();
  } else {
    const newBox = $('#hm-msgs');
    if (newBox) {
      hm.atBottom = (newBox.scrollHeight - newBox.scrollTop - newBox.clientHeight) <= 48;
      syncBoxMetrics(newBox);
    }
    updateScrollBtnDOM();
  }
}

// Mantém a lista no fim por um instante depois de redesenhar: o conteúdo cresce (markdown, imagens, players)
// depois do primeiro quadro. Para se a pessoa rolar para cima.
let grudeTimer = 0;
function grudarNoFim() {
  const box = $('#hm-msgs');
  if (!box) return;
  box.scrollTop = box.scrollHeight;
  hm.unreadBelow = false;
  hm.atBottom = true;
  syncBoxMetrics(box);
  clearTimeout(grudeTimer);
  const ate = Date.now() + 900;
  let ultimo = box.scrollTop;
  const passo = () => {
    if (!box.isConnected) return;
    if (box.scrollTop < ultimo - 40) return; // a pessoa rolou para cima
    box.scrollTop = box.scrollHeight;
    ultimo = box.scrollTop;
    syncBoxMetrics(box);
    if (Date.now() < ate) grudeTimer = setTimeout(passo, 60);
    else updateScrollBtnDOM();
  };
  requestAnimationFrame(passo);
  updateScrollBtnDOM();
}

function scrollMsgsBottom(force) {
  const box = $('#hm-msgs');
  if (!box) return;
  const near = box.scrollHeight - box.scrollTop - box.clientHeight < 130;
  if (force || near) {
    grudarNoFim();
  } else {
    updateScrollBtnDOM();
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
  const curDet = el.querySelector('details.hm-pensou');
  if (curDet) msg.pensouAberto = curDet.open;
  el.innerHTML = msgBubbleInnerHTML(msg, cid);
  if (near) scrollMsgsBottom(true);
  else {
    if (msg.live && msg.texto) hm.unreadBelow = true;
    updateScrollBtnDOM();
  }
}

function preserveCurrentDraft() {
  const inp = $('#hm-input');
  if (hm.convId && inp) hm.draftByConv[hm.convId] = inp.value;
}

export async function hmLoadConvs(silent) {
  if (hm.convsLoading && hm.convsPromise) return hm.convsPromise;
  hm.convsLoading = true;
  if (!silent) hm.convsErr = '';
  if (route() === 'hermes') patchSideDOM();
  const prevWorking = new Map(hm.convs.filter(c => c && c.trabalhando).map(c => [c.id, c.titulo || '']));
  hm.convsPromise = (async () => {
    try {
      const r = await hmReq('GET', '/api/hermes/conversas');
      hm.convs = Array.isArray(r.conversas) ? r.conversas : [];
      hm.convsLoaded = true;
      hm.convsErr = '';
      // aviso interno se uma conversa que estava trabalhando terminou fora da tela atual
      for (const [prevId, prevTitulo] of prevWorking) {
        const cur = convById(prevId);
        if (cur && !cur.trabalhando && !hm.runs[prevId] && (route() !== 'hermes' || hm.convId !== prevId)) {
          notificarConversaConcluida({ convId: prevId, titulo: cur.titulo || prevTitulo });
        }
      }
      const saved = readOpenConv();
      const runningId = (hm.convs.find(c => c.trabalhando) || {}).id;
      if (hm.convId && !convById(hm.convId)) {
        clearPendingAtts();
        hmCloseViewer();
        hm.convId = null;
        saveOpenConv(null);
      }
      if (!hm.convId && !hm.openingTargetConv && !temAlvoPendente()) {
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
      hm.convsPromise = null;
      if (route() === 'hermes') patchSideDOM();
    }
  })();
  return hm.convsPromise;
}

export async function hmNewConv() {
  preserveCurrentDraft();
  try {
    const c = await hmReq('POST', '/api/hermes/conversas', {});
    const item = { id: c.id, titulo: c.titulo || 'Nova conversa', criada: c.criada || Date.now(), atualizada: c.atualizada || Date.now() };
    const wasOpen = !!hm.convId;
    clearPendingAtts();
    hmCloseViewer();
    hm.convs = [item, ...hm.convs.filter(x => x.id !== item.id)];
    hm.msgsByConv[item.id] = [];
    hm.filesByConv[item.id] = {};
    hm.filesCheckedAt[item.id] = Date.now();
    hm.convId = item.id;
    hm.convErr = '';
    hm.unreadBelow = false;
    saveOpenConv(item.id);
    buzz(5);
    if (route() === 'hermes') {
      if (!wasOpen) pushSub('hermes');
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
  preserveCurrentDraft();
  const wasOpen = !!hm.convId;
  const sameConv = hm.convId === id;
  if (!sameConv) {
    pararLeitura();
    if (gravando()) pararGravacao(true);
    clearPendingAtts();
    hmCloseViewer();
  }
  hm.convId = id;
  hm.convErr = '';
  hm.unreadBelow = false;
  saveOpenConv(id);
  limparAvisosDaTela();
  if (route() === 'hermes') {
    if (!wasOpen && !keepOpen) pushSub('hermes');
    patchSideDOM();
    if (!sameConv) patchChatDOM({ scroll: true });
  }
  await hmLoadMessages(id, sameConv ? { quiet: true } : {});
  await hmCheckResume(id);
  if (!keepOpen && !isMobile() && route() === 'hermes') {
    const inp = $('#hm-input');
    if (inp) inp.focus();
  }
}

export function hmHasOpenConv() {
  return !!hm.convId;
}

export function hmBackToList(pop = false) {
  preserveCurrentDraft();
  clearPendingAtts();
  hmCloseViewer();
  hm.convId = null;
  hm.unreadBelow = false;
  saveOpenConv(null);
  informarTela();
  if (!pop) popSub('hermes');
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
// juntarTurnos (turno = mensagens seguidas do Hermes, com passos, custo e duração) vem de hermes-pensamento.js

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
      pensamento: typeof m.pensamento === 'string' ? m.pensamento : '',
      custo: m.custo && typeof m.custo.usd === 'number' ? m.custo : null,
    }));
    // preserva a bolha ao vivo caso já exista uma resposta rodando para esta conversa
    if (activeRun && activeRun.msg) list = semRespostaAtual(list, activeRun.inicio);
    list = juntarTurnos(list);
    if (activeRun && activeRun.msg) list.push(activeRun.msg);
    hm.msgsByConv[id] = list;
    hm.custoTotal[id] = typeof r.custoTotal === 'number' ? r.custoTotal : 0;
    setConvFiles(id, r.arquivos || []);
    if (r.conversa && r.conversa.titulo) {
      const c = convById(id);
      if (c) c.titulo = r.conversa.titulo;
      else hm.convs = [{ id, titulo: r.conversa.titulo || 'Nova conversa', criada: Date.now(), atualizada: Date.now() }, ...hm.convs];
    }
    hm.convErr = '';
  } catch (e) {
    if (e.status === 404) {
      // a conversa sumiu (apagada no computador): tira da lista e volta para ela
      hm.convs = (hm.convs || []).filter(c => c.id !== id);
      delete hm.msgsByConv[id];
      delete hm.filesByConv[id];
      if (hm.convId === id) { clearPendingAtts(); hmCloseViewer(); hm.convId = null; saveOpenConv(null); popSub('hermes'); }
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

export function hmOpenConvMenu(id) {
  const c = convById(id || hm.convId);
  if (!c) return;
  const filesCount = convFilesList(c.id).length;
  $('#layer').innerHTML = sheet(`
    <h2>${esc(c.titulo || 'Nova conversa')}</h2>
    <div class="menu">
      <button type="button" class="nv" data-act="hmrename" data-id="${esc(c.id)}">${ic('edit')}<span class="lb">Renomear</span></button>
      <button type="button" class="nv" data-act="hmfiles">${hmSvg('files')}<span class="lb">Arquivos da conversa</span>${filesCount ? `<span class="meta hm-menu-cnt">${filesCount}</span>` : ''}</button>
      <button type="button" class="nv danger" data-act="hmdel" data-id="${esc(c.id)}">${hmSvg('trash')}<span class="lb">Apagar conversa</span></button>
    </div>
    ${hm.custoTotal[c.id] ? `<p class="meta hm-custo-total">Esta conversa custaria ${esc(fmtCusto(hm.custoTotal[c.id]).replace('≈ ', '~'))} pela API. É só referência: você usa o plano.</p>` : ''}
  `, 'Opções da conversa');
}

export function hmOpenDeleteConfirm(id) {
  const c = convById(id || hm.convId);
  if (!c) return;
  $('#layer').innerHTML = sheet(`
    <h2>Apagar conversa</h2>
    <p class="meta m0">Tem certeza que deseja apagar “${esc(c.titulo || 'Nova conversa')}”? As mensagens e os arquivos dela serão removidos.</p>
    <div class="btns">
      <span class="sp"></span>
      <button type="button" class="btn" data-act="close">Cancelar</button>
      <button type="button" class="btn danger hm-del-btn" data-act="hmdel" data-id="${esc(c.id)}" data-confirm="1">Apagar</button>
    </div>
  `, 'Confirmar exclusão da conversa');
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
  if (!titulo) { if (errEl) { errEl.textContent = 'Digite um título.'; scrollFormErr(errEl); } return; }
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
    if (errEl) { errEl.textContent = e.message || 'Não consegui renomear a conversa.'; scrollFormErr(errEl); }
  }
}

export async function hmDeleteConv(id) {
  if (!id) return;
  try {
    await hmReq('DELETE', '/api/hermes/conversas/' + encodeURIComponent(id));
    closeRun(id, true);
    limparConversaControles(id);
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
      if (!hm.convId) popSub('hermes');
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
    if (run.passosTimer) clearTimeout(run.passosTimer);
    run.fechado = true;
    delete hm.runs[cid];
    limparRunModo(cid, run.runId);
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
  const finishedRunId = run ? run.runId : '';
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
  const cv = convById(cid);
  if (cv) cv.trabalhando = false;
  if ((opts.completed || opts.erro) && (route() !== 'hermes' || hm.convId !== cid)) {
    notificarConversaConcluida({ convId: cid, runId: finishedRunId, titulo: (cv && cv.titulo) || '', erro: !!opts.erro });
  }
  if (route() === 'hermes') { patchSideDOM(); if (hm.convId === cid) patchChatDOM({ scroll: true }); }
  if (!(opts.completed || opts.recarregar)) setTimeout(() => hmCheckResume(cid), 800);
  if (opts.completed || opts.recarregar) {
    hmLoadFiles(cid, true);
    // a tela fica igual ao que o Hermes gravou (sem sobras da transmissão ao vivo)
    (async () => {
      await hmLoadMessages(cid, { quiet: true });
      const list = hm.msgsByConv[cid] || [];
      const last = [...list].reverse().find(m => m.papel === 'hermes') || botMsg;
      if (route() === 'hermes' && hm.convId === cid) patchChatDOM();
      if (opts.completed) hmAfterCompleted(cid, desde, last);
      // a próxima da fila já começou no Hermes: passa a acompanhar
      hmCheckResume(cid);
      if (opts.completed && hm.vozEnviada[cid]) {
        delete hm.vozEnviada[cid];
        hmLoadConvs(true).then(() => { if (route() === 'hermes' && hm.convId === cid) { patchSideDOM(); const tt = $('.hm-ctitle'); const cv = convById(cid); if (tt && cv) { tt.textContent = cv.titulo; tt.title = cv.titulo; } } });
        if (lerAuto() && !document.hidden && route() === 'hermes' && hm.convId === cid && last && last.papel === 'hermes') {
          lerTexto(last.id, last.texto, atualizarBotoesOuvir);
        }
      }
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
      const ts = Number(d.timestamp) > 0 ? Math.round(Number(d.timestamp) * 1000) : Date.now();
      for (const e of botMsg.etapas) if (!e.fim) e.fim = ts;
      botMsg.etapas.push({ tool: tool || 'ferramenta', prev: cut, ini: ts, fim: 0, erro: false });
      botMsg.statusTool = tool || 'ferramenta';
      botMsg.statusPreview = cut;
      // texto antes de uma ferramenta e texto depois dela ficam em parágrafos separados
      if (botMsg.texto && !/\n\n$/.test(botMsg.texto)) botMsg.texto = botMsg.texto.replace(/\s*$/, '') + '\n\n';
      patchLiveBubbleDOM(cid, botMsg);
      return;
    }
    if (ev === 'tool.completed' || ev === 'tool.failed') {
      const aberta = [...botMsg.etapas].reverse().find(e => !e.fim);
      if (aberta) { aberta.fim = Number(d.timestamp) > 0 ? Math.round(Number(d.timestamp) * 1000) : Date.now(); aberta.erro = ev === 'tool.failed'; }
      if (hm.vozEnviada[cid]) hmLoadFiles(cid);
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
  // ao voltar do segundo plano a conexão pode estar "pendurada" (parece aberta, mas não recebe nada):
  // forçar fecha e confere a situação no servidor, que reabre continuando do último evento
  run.retomar = forcar => {
    if (!vivo()) return;
    if (forcar) {
      try { run.es && run.es.close(); } catch {}
      if (run.timer) { clearTimeout(run.timer); run.timer = null; }
      verificar();
      return;
    }
    if (!run.timer && (!run.es || run.es.readyState === EventSource.CLOSED)) verificar();
  };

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

  // O fluxo ao vivo não traz o raciocínio do modelo: a cada 2,5 s pergunta ao servidor os passos já gravados
  // desta execução (pensamento + ferramentas). Pausa com o app em segundo plano; para quando a execução fecha.
  const sondarPassos = async () => {
    run.passosTimer = null;
    if (!vivo()) return;
    if (!document.hidden && !run.sondando) {
      run.sondando = true;
      try {
        const r = await hmReq('GET', '/api/hermes/execucoes/' + encodeURIComponent(runId) + '/passos');
        if (vivo() && Array.isArray(r.passos)) {
          const antes = JSON.stringify(botMsg.passos || []);
          botMsg.passos = r.passos;
          if (JSON.stringify(r.passos) !== antes) patchLiveBubbleDOM(cid, botMsg);
        }
      } catch { /* sem passos agora: tenta de novo na próxima */ }
      run.sondando = false;
    }
    if (vivo()) run.passosTimer = setTimeout(sondarPassos, 2500);
  };
  run.passosTimer = setTimeout(sondarPassos, 1200);
}

// Pergunta ao servidor o que está rodando e o que está na fila nesta conversa. Funciona depois de fechar e abrir
// o app (o estado fica no servidor), e também é chamada quando uma resposta termina, para seguir com a próxima.
async function hmCheckResume(cid) {
  if (!cid || hm.resuming[cid]) return;
  hm.resuming[cid] = true;
  try {
    const r = await hmReq('GET', '/api/hermes/conversas/' + encodeURIComponent(cid) + '/execucoes');
    const lista = Array.isArray(r.execucoes) ? r.execucoes : [];
    const ativa = lista.find(x => x.status !== 'queued');
    const locais = hm.fila[cid] || [];
    hm.fila[cid] = lista.filter(x => x !== ativa && x.status === 'queued').map(x => {
      const l = locais.find(y => y.run_id === x.run_id);
      return { run_id: x.run_id, texto: (l && l.texto) || x.texto, criado: x.criado, cancelando: !!(l && l.cancelando), modo: x.modo ?? l?.modo };
    });
    const c = convById(cid);
    if (c) { c.trabalhando = !!ativa || !!hm.runs[cid]; c.fila = hm.fila[cid].length; }
    if (ativa && !(hm.runs[cid] && hm.runs[cid].runId === ativa.run_id)) {
      const localItem = locais.find(y => y.run_id === ativa.run_id) || {};
      const textoLocal = localItem.texto || '';
      const textoDono = textoLocal || ativa.texto || '';
      const botMsg = novaBolhaAoVivo(ativa.run_id);
      if ((ativa.modo ?? localItem.modo) === 'yolo') {
        botMsg.modo = 'yolo';
        marcarRunModo(cid, ativa.run_id, 'yolo');
      }
      botMsg.desde = ativa.criado || Date.now();
      let msgs = semRespostaAtual(hm.msgsByConv[cid] || [], textoDono);
      // a mensagem que estava na fila ainda pode não estar no histórico do Hermes: mostra até ele gravar
      const ultDono = [...msgs].reverse().find(m => m.papel === 'dono');
      const alvo = inicioDe(textoDono);
      if (textoDono && !(ultDono && (inicioDe(ultDono.texto).startsWith(alvo) || alvo.startsWith(inicioDe(ultDono.texto)))) ) {
        msgs = [...msgs, { id: 'u-' + ativa.run_id, papel: 'dono', texto: textoDono, ferramentas: [], em: ativa.criado || Date.now() }];
      }
      hm.msgsByConv[cid] = [...msgs, botMsg];
      hmConnectRun(cid, ativa.run_id, ativa.criado || Date.now(), botMsg, textoDono);
    }
    if (route() === 'hermes') {
      patchSideDOM();
      if (hm.convId === cid) patchChatDOM({ scroll: true });
    }
  } catch {
    // sem conexão: tenta de novo quando o app voltar a ficar visível
  } finally {
    delete hm.resuming[cid];
  }
}

export async function hmCancelarFila(runId) {
  const cid = hm.convId;
  const item = (hm.fila[cid] || []).find(x => x.run_id === runId);
  if (!item || item.cancelando) return;
  item.cancelando = true;
  patchFilaDOM();
  try {
    await hmReq('POST', '/api/hermes/execucoes/' + encodeURIComponent(runId) + '/parar', {});
    hm.fila[cid] = (hm.fila[cid] || []).filter(x => x.run_id !== runId);
    if (!hm.draftByConv[cid]) {
      // devolve o texto para a caixa, para não perder o que foi escrito
      const t = String(item.texto || '').replace(/\[\[arquivo:arq_[a-z0-9]{20}\]\]/g, '').trim();
      if (t) hm.draftByConv[cid] = t;
    }
    toast('Mensagem tirada da fila.');
    if (route() === 'hermes' && hm.convId === cid) patchChatDOM();
    patchSideDOM();
  } catch (e) {
    item.cancelando = false;
    patchFilaDOM();
    toast(e.message || 'Não consegui tirar da fila.');
  }
}

function filaHTML(cid) {
  const fila = hm.fila[cid] || [];
  if (!fila.length) return '';
  return `<div class="hm-fila" role="list" aria-label="Mensagens na fila">
    <div class="hm-fila-h">${fila.length === 1 ? 'Na fila' : `Na fila · ${fila.length}`}</div>
    ${fila.map((x, i) => {
      const anexos = (String(x.texto).match(/\[\[arquivo:arq_[a-z0-9]{20}\]\]/g) || []).length;
      const t = String(x.texto || '').replace(/\[\[arquivo:arq_[a-z0-9]{20}\]\]/g, '').replace(/\s+/g, ' ').trim();
      const rot = t || (anexos ? (anexos === 1 ? 'Anexo ou mensagem de voz' : `${anexos} anexos`) : 'Mensagem');
      return `<div class="hm-fila-i${x.cancelando ? ' off' : ''}" role="listitem">
        <span class="hm-fila-n" aria-hidden="true">${i + 1}</span>
        <span class="hm-fila-t" title="${esc(rot)}">${esc(rot)}${t && anexos ? ` <span class="meta">+ ${anexos} anexo${anexos > 1 ? 's' : ''}</span>` : ''}</span>
        <button type="button" class="hm-fila-x" data-act="hmfilax" data-run="${esc(x.run_id)}" aria-label="Tirar da fila"${x.cancelando ? ' disabled' : ''}>${hmSvg('x')}</button>
      </div>`;
    }).join('')}
  </div>`;
}

function patchFilaDOM() {
  const el = $('#hm-fila-slot');
  if (el && hm.convId) el.innerHTML = filaHTML(hm.convId);
}

// cronômetro dos "Trabalhando" sem redesenhar as bolhas
function fmtDur(ms) {
  const s = Math.max(0, Math.floor(ms / 1000));
  return s < 3600 ? `${Math.floor(s / 60)}:${pad(s % 60)}` : `${Math.floor(s / 3600)} h ${pad(Math.floor(s % 3600 / 60))}`;
}
setInterval(() => {
  if (document.hidden) return;
  document.querySelectorAll('[data-hm-desde]').forEach(el => { el.textContent = fmtDur(Date.now() - Number(el.dataset.hmDesde)); });
}, 1000);

// Bloco "Trabalhando" de uma resposta ao vivo: tempo, etapas (ferramentas) e botão Parar
function trabalhoHTML(m) {
  const run = Object.values(hm.runs).find(r => r.msg === m);
  const etapas = m.etapas || [];
  const MAX = 6;
  const ocultas = Math.max(0, etapas.length - MAX);
  const agora = m.statusTool ? toolDoing(m.statusTool) : m.texto ? 'Escrevendo…' : etapas.length ? 'Trabalhando' : 'Pensando…';
  const pensando = ultimoPensamento(m.passos);
  return `<div class="hm-work" role="status" aria-live="polite">
    <div class="hm-work-h">
      <span class="hm-work-spin" aria-hidden="true"></span>
      <span class="hm-work-tt">${esc(agora)}</span>
      ${m.modo === 'yolo' ? '<span class="ec-live-yolo">YOLO</span>' : ''}
      <span class="hm-work-t" data-hm-desde="${Number(m.desde) || Date.now()}">${fmtDur(Date.now() - (Number(m.desde) || Date.now()))}</span>
      ${run ? `<button type="button" class="hm-work-stop" data-act="hmstop" data-run="${esc(run.runId)}" aria-label="${run.stopping ? 'Parando resposta' : 'Parar resposta'}" title="${run.stopping ? 'Parando…' : 'Parar'}"${run.stopping ? ' disabled' : ''}><span class="hm-stop-ring" aria-hidden="true">${vozSvg('stopsq')}</span></button>` : ''}
    </div>
    ${etapas.length ? `<ol class="hm-steps">
      ${ocultas ? `<li class="hm-step more">+ ${ocultas} etapa${ocultas > 1 ? 's' : ''} antes</li>` : ''}
      ${etapas.slice(-MAX).map(e => `<li class="hm-step ${e.fim ? (e.erro ? 'err' : 'ok') : 'run'}">
        <span class="hm-step-ic" aria-hidden="true">${e.fim ? (e.erro ? hmSvg('x') : hmSvg('check')) : ''}</span>
        <span class="hm-step-tx"><b>${esc(e.fim ? toolDone(e.tool) : toolDoing(e.tool).replace(/…$/, ""))}</b>${e.prev ? `<span class="hm-step-pv">${esc(e.prev)}</span>` : ''}</span>
        ${e.fim ? `<span class="hm-step-d">${esc(fmtDur(e.fim - e.ini))}</span>` : ''}
      </li>`).join('')}
    </ol>` : ''}
    ${pensando ? `<p class="hm-work-pens">${esc(pensando)}</p>` : ''}
    ${(m.passos || []).some(p => p.pensamento) ? `<details class="hm-pensou vivo"${m.pensouAberto ? ' open' : ''}><summary class="hm-pensou-s" data-act="hmpensou" data-mid="${esc(m.id)}"><span class="hm-pensou-tx">Ver pensamento e etapas</span><span class="hm-pensou-chev" aria-hidden="true">${ic('right')}</span></summary>${passosListaHTML(linhaDoTempo(m.etapas, m.passos))}</details>` : ''}
  </div>`;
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
    etapas: [],
    passos: [],
    desde: Date.now(),
  };
}

/* ---------- voz ---------- */
function atualizarBotoesOuvir() {
  document.querySelectorAll('[data-act="hmouvir"]').forEach(b => {
    const on = lendo(b.dataset.mid);
    b.classList.toggle('on', on);
    b.innerHTML = vozSvg(on ? 'parar' : 'som');
    b.setAttribute('aria-label', on ? 'Parar leitura' : 'Ouvir resposta');
    b.title = on ? 'Parar leitura' : 'Ouvir resposta';
  });
}

export function hmOuvir(mid) {
  pararAudioAtual();
  const list = (hm.convId && hm.msgsByConv[hm.convId]) || [];
  const msg = list.find(m => String(m.id) === String(mid));
  if (!msg) return;
  lerTexto(msg.id, msg.texto, atualizarBotoesOuvir);
}

export async function hmGravar() {
  if (gravando()) return;
  if (!hm.convId) {
    const created = await hmNewConv();
    if (!created) return;
  }
  const cid = hm.convId;
  await iniciarGravacao(file => { if (file) hmEnviarVoz(cid, file); }, () => { if (route() === 'hermes') patchChatDOM({ scroll: true }); });
}
export function hmGravEnviar() { pararGravacao(false); }
export function hmGravCancelar() { pararGravacao(true); }

// Sobe o áudio como anexo e manda a mensagem assim que o envio terminar
async function hmEnviarVoz(cid, file) {
  if (hm.convId !== cid) return;
  await hmAddFiles([file]);
  const chip = [...hm.pendingAtts].reverse().find(a => a.nome === file.name || a.tipo === file.type);
  if (!chip) return;
  const t0 = Date.now();
  while ((chip.status === 'prep' || chip.status === 'up') && Date.now() - t0 < 120000) await new Promise(r => setTimeout(r, 200));
  if (chip.status !== 'ready' || hm.convId !== cid) return;
  hm.vozEnviada[cid] = true;
  hmSend();
}

export function hmToggleLerAuto() {
  setLerAuto(!lerAuto());
  const b = $('#hm-lerauto');
  if (b) b.setAttribute('aria-checked', lerAuto() ? 'true' : 'false');
  flashPrefSaved();
}

// Manda de novo a última mensagem do dono (depois de uma falha), com os mesmos anexos.
export function hmRepetir() {
  const cid = hm.convId;
  const list = (cid && hm.msgsByConv[cid]) || [];
  const ultima = [...list].reverse().find(m => m.papel === 'dono');
  if (!ultima) return;
  const anexos = [...ultima.texto.matchAll(/\[\[arquivo:(arq_[a-z0-9]{20})\]\]/g)].map(x => x[1]);
  const texto = ultima.texto.replace(/\[\[arquivo:arq_[a-z0-9]{20}\]\]/g, '').trim();
  // a bolha com erro sai apenas quando o envio for confirmado (preserva tudo se cancelar no modo Perguntar)
  hmSend(texto, anexos, {
    onConfirmed: () => {
      hm.msgsByConv[cid] = (hm.msgsByConv[cid] || []).filter(m => !(m.papel === 'hermes' && m.erro && m.podeRepetir));
    },
  });
}

export async function hmSend(overrideText, overrideAnexos, opts = {}) {
  pararLeitura();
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

  if (cid && getModoConversa(cid) === 'manual' && !(opts && opts.confirmadoManual)) {
    abrirConfirmacaoEnvioManual({
      cid,
      texto,
      anexos: readyAtts,
      extraIds,
      onConfirm: () => {
        if (hm.convId !== cid || getModoConversa(cid) !== 'manual' || (overrideText == null && $('#hm-input')?.value !== raw)) {
          toast('A conversa mudou. Confira a mensagem e envie novamente.');
          return;
        }
        hmSend(overrideText, overrideAnexos, { ...opts, confirmadoManual: true });
      },
    });
    return;
  }
  if (opts && typeof opts.onConfirmed === 'function') opts.onConfirmed();

  hm.sending = true;
  updateSendBtnState();
  try {
    if (!cid) {
      const created = await hmNewConv();
      if (!created) return;
      cid = created.id;
    }
    const modoEnvio = prepararModoParaEnvio(cid);
    if (modoEnvio.modo === 'yolo') consumirYoloConversa(cid);
    // com uma resposta em andamento, a mensagem vai para a fila do Hermes (ele responde quando terminar a atual)
    const ocupado = !!hm.runs[cid] || (hm.fila[cid] || []).length > 0;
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
    if (!ocupado) list.push(userMsg);
    if (route() === 'hermes' && hm.convId === cid) patchChatDOM({ scroll: true });

    const payload = readyIds.length ? { texto, anexos: readyIds, ...modoEnvio } : { texto, ...modoEnvio };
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
    if (ocupado) {
      (hm.fila[cid] = hm.fila[cid] || []).push({ run_id: runId, texto: displayText, criado: desde, cancelando: false, modo: modoEnvio.modo });
      const cv = convById(cid);
      if (cv) cv.fila = hm.fila[cid].length;
      buzz(5);
      if (route() === 'hermes') {
        patchSideDOM();
        if (hm.convId === cid) patchChatDOM();
      }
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
    botMsg.desde = desde;
    if (modoEnvio.modo === 'yolo') {
      botMsg.modo = 'yolo';
      marcarRunModo(cid, runId, 'yolo');
    }
    hm.msgsByConv[cid].push(botMsg);
    if (c) c.trabalhando = true;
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
  const box = $('#hm-msgs');
  if (box) {
    if (hm.atBottom) box.scrollTop = box.scrollHeight;
    syncBoxMetrics(box);
    updateScrollBtnDOM();
  }
  updateSendBtnState();
}

export function hmResizeInput(el) {
  if (!el || !el.isConnected || el.clientWidth === 0) return;
  const prevScroll = el.scrollTop;
  el.style.height = 'auto';
  el.style.overflowY = 'hidden';
  const cs = getComputedStyle(el);
  const lh = parseFloat(cs.lineHeight) || 22;
  const padY = (parseFloat(cs.paddingTop) || 0) + (parseFloat(cs.paddingBottom) || 0);
  const cssBorderY = (parseFloat(cs.borderTopWidth) || 0) + (parseFloat(cs.borderBottomWidth) || 0);
  const boxBorderY = Math.max(0, el.offsetHeight - el.clientHeight);
  const borderY = Math.max(Math.ceil(cssBorderY), boxBorderY);
  const maxH = Math.ceil(lh * 6 + padY + borderY);
  const needH = Math.ceil(el.scrollHeight + borderY);
  const h = Math.min(needH, maxH);
  el.style.height = h + 'px';
  const overflow = needH > maxH;
  el.style.overflowY = overflow ? 'auto' : 'hidden';
  if (overflow) el.scrollTop = prevScroll;
}

export function hmKeyDown(e) {
  if (e.key !== 'Enter' || e.shiftKey || e.isComposing || isMobile()) return;
  e.preventDefault();
  hmSend();
}

/* ---------- renderização dos blocos ---------- */
function estelaContexto() {
  const t = today();
  const d = new Date();
  const h = d.getHours();
  const n = nowHM();
  const diaCurto = up1(SEM[d.getDay()].slice(0, 3));
  const horaAgora = `${diaCurto} · ${n}`;

  const rawName = String((MV && MV.me && MV.me()?.name) || '').trim();
  const firstName = rawName ? rawName.split(/\s+/)[0] : '';
  const saudacao = h < 5 ? 'Boa noite' : h < 12 ? 'Bom dia' : h < 18 ? 'Boa tarde' : 'Boa noite';
  const nomePfx = firstName ? `${esc(firstName)}, ` : '';

  const evsHoje = allEv().filter(e => e.date === t).sort(byTime);
  const proxEv = evsHoje.find(e => e.time && e.time >= n) || null;
  const openTasks = S.tasks.filter(x => !x.done && x.due && x.due <= t).sort((a, b) => (a.due || '').localeCompare(b.due || '') || a.prio - b.prio);
  const late = openTasks.filter(x => x.due < t);
  const m = ym(t);
  const contasProx = S.bills.filter(b => !b.paid?.[m] && daysTo(billDue(b, m)) <= 3).sort((a, b) => a.day - b.day);
  const dueCards = S.decks.length ? sCnt(allIds()).tot : 0;

  let fraseHTML = '';
  if (proxEv) {
    const qdo = untilHM(proxEv.time);
    const emTxt = qdo === 'agora' ? 'agora' : qdo || `às ${proxEv.time}`;
    fraseHTML = `${nomePfx}<em>${esc(proxEv.title)}</em> começa ${esc(emTxt)}. Como posso ajudar antes?`;
  } else if (late.length) {
    fraseHTML = `${nomePfx}você tem <em>${late.length} ${pl(late.length, 'tarefa atrasada', 'tarefas atrasadas')}</em>. Quer priorizar o que resolver primeiro?`;
  } else if (openTasks.length) {
    fraseHTML = `${nomePfx}restam <em>${openTasks.length} ${pl(openTasks.length, 'tarefa', 'tarefas')}</em> para hoje. Quer organizar a ordem?`;
  } else if (dueCards > 0) {
    fraseHTML = `${nomePfx}você tem <em>${dueCards} ${pl(dueCards, 'card', 'cards')}</em> para revisar hoje. Em que posso ajudar?`;
  } else if (contasProx.length) {
    fraseHTML = `${nomePfx}há <em>${contasProx.length} ${pl(contasProx.length, 'conta vencendo', 'contas vencendo')}</em> em breve. Quer conferir o mês?`;
  } else {
    const periodo = h < 12 ? 'a manhã' : h < 18 ? 'a tarde' : 'a noite';
    fraseHTML = firstName
      ? `${esc(saudacao)}, <em>${esc(firstName)}</em>. Como posso acompanhar ${periodo}?`
      : `${esc(saudacao)}. Como posso ajudar hoje?`;
  }

  return { horaAgora, proxEv, openTasks, late, contasProx, dueCards, fraseHTML };
}

function estelaEntradaHTML(ctx, mode = 'landing') {
  if (mode === 'empty') {
    return `<div class="es-entry es-entry-empty">
      <div class="es-av-ring es-av-sm"><img class="es-av-img" src="${estelaAvatar}" width="76" height="76" alt="Estela"></div>
      <div class="es-brand-tag" aria-hidden="true">${marca(14)}<span>Estela</span></div>
      <p class="es-frase">${ctx.fraseHTML}</p>
    </div>`;
  }

  const secBtns = [];
  if (vozSuportada()) {
    secBtns.push(`<button type="button" class="es-sec-btn" data-act="hmgravar">${vozSvg('mic')}<span>Falar por voz</span></button>`);
  }
  if (ctx.proxEv && ctx.proxEv.meet) {
    secBtns.push(`<a class="es-sec-btn" href="${esc(ctx.proxEv.meet)}" target="_blank" rel="noopener">${hmSvg('external')}<span>Meet · ${esc(ctx.proxEv.time)}</span></a>`);
  } else if (ctx.dueCards > 0) {
    secBtns.push(`<button type="button" class="es-sec-btn" data-act="sstudy" data-k="all">${ic('estudos')}<span>Revisar (${ctx.dueCards})</span></button>`);
  } else if (ctx.openTasks.length > 0) {
    secBtns.push(`<a class="es-sec-btn" href="#tarefas">${ic('tarefas')}<span>Tarefas (${ctx.openTasks.length})</span></a>`);
  } else {
    secBtns.push(`<a class="es-sec-btn" href="#agenda">${ic('agenda')}<span>Agenda de hoje</span></a>`);
  }
  if (secBtns.length < 2) {
    secBtns.push(`<a class="es-sec-btn" href="#hoje">${ic('hoje')}<span>Ver Hoje</span></a>`);
  }

  const sugs = [];
  if (ctx.proxEv) {
    const p = `Prepare uma pauta curta para ${ctx.proxEv.title}`;
    sugs.push(`<button type="button" class="es-sug-row" data-act="hmchip" data-txt="${esc(p)}"><span class="es-sug-tx">${esc(p)}</span><span class="es-sug-arr" aria-hidden="true">${vozSvg('arrowright')}</span></button>`);
  }
  if (ctx.late.length) {
    const p = 'O que tenho de atrasado?';
    sugs.push(`<button type="button" class="es-sug-row" data-act="hmchip" data-txt="${esc(p)}"><span class="es-sug-tx">${esc(p)}</span><span class="es-sug-arr" aria-hidden="true">${vozSvg('arrowright')}</span></button>`);
  }
  if (ctx.dueCards > 0) {
    const lbl = `Abrir ${ctx.dueCards} ${pl(ctx.dueCards, 'card', 'cards')} de revisão`;
    sugs.push(`<button type="button" class="es-sug-row" data-act="sstudy" data-k="all"><span class="es-sug-tx">${esc(lbl)}</span><span class="es-sug-arr" aria-hidden="true">${vozSvg('arrowright')}</span></button>`);
  }
  for (const t of ATALHOS) {
    if (sugs.length >= 3) break;
    if (ctx.late.length && t === 'O que tenho de atrasado?') continue;
    sugs.push(`<button type="button" class="es-sug-row" data-act="hmchip" data-txt="${esc(t)}"><span class="es-sug-tx">${esc(t)}</span><span class="es-sug-arr" aria-hidden="true">${vozSvg('arrowright')}</span></button>`);
  }

  return `<div class="es-entry-in">
    <div class="es-av-ring"><img class="es-av-img" src="${estelaAvatar}" width="112" height="112" alt="Estela"></div>
    <p class="es-frase">${ctx.fraseHTML}</p>
    <div class="es-entry-acts">
      <button type="button" class="es-pri-btn" data-act="hmnew" aria-label="Nova conversa com a Estela">${ic('plus')}<span>Nova conversa</span></button>
      <div class="es-quick-row">${secBtns.slice(0, 2).join('')}</div>
    </div>
    <div class="es-sugs" role="group" aria-label="Sugestões para agora">
      <div class="es-sugs-h">Sugestões para agora</div>
      <div class="es-sugs-list">${sugs.join('')}</div>
    </div>
  </div>`;
}

function convListHTML() {
  if (hm.convsLoading && !hm.convsLoaded) {
    return `<p class="meta hm-cmsg">Carregando conversas…</p>`;
  }
  if (hm.convsErr && !hm.convs.length) {
    return `<div class="hm-cerr"><p class="meta">${esc(hm.convsErr)}</p><button type="button" class="btn sm" data-act="hmretryconvs">Tentar novamente</button></div>`;
  }
  if (!hm.convs.length) {
    return `<div class="hm-cempty">
      <p class="es-cempty-txt">Nenhuma conversa ainda. Comece uma para falar com a Estela.</p>
      <button type="button" class="btn pri sm" data-act="hmnew" aria-label="Nova conversa">${ic('plus')}Nova conversa</button>
    </div>`;
  }
  return hm.convs.map(c => {
    const active = c.id === hm.convId;
    const running = !!(hm.runs[c.id] || c.trabalhando);
    const nFila = (hm.fila[c.id] || []).length || c.fila || 0;
    return `<button type="button" class="hm-citem" data-act="hmopen" data-id="${esc(c.id)}" aria-current="${active ? 'true' : 'false'}">
      <span class="hm-ctop">
        <span class="hm-cttl">${esc(c.titulo || 'Nova conversa')}</span>
        ${running ? `<span class="hm-crun" aria-label="Em andamento"></span>` : ''}
      </span>
      <span class="meta hm-ctime">${running ? `<span class="hm-cwork">Trabalhando${nFila ? ` · ${nFila} na fila` : ''}</span>` : esc(fmtConvTempo(c.atualizada || c.criada))}</span>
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
      <div class="hm-appr-h">${ic('bolt')}<b>A Estela quer rodar um comando que precisa da sua aprovação</b></div>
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
  return `<div class="hm-mods" aria-label="Alterações feitas pela Estela">
    ${list.map(m => {
      const cor = MOD_COR[m.modulo] || 'violet';
      return `<div class="hm-mod" style="--c:var(--${cor})"><i class="hm-mod-dot"></i><span>${esc(fmtMudanca(m))}</span></div>`;
    }).join('')}
  </div>`;
}

// Pensamento e etapas de uma resposta pronta: recolhido por padrão, como "Pensou por 42 s · 5 etapas".
// O pensamento é texto puro (nunca markdown), com as quebras de linha preservadas.
function passosListaHTML(itens) {
  return `<ol class="hm-passos">${itens.map(i => i.tipo === 'pensamento'
    ? `<li class="hm-passo pens"><span class="hm-passo-ic" aria-hidden="true"></span><p class="hm-passo-p">${esc(i.texto)}</p></li>`
    : `<li class="hm-passo ferr ${i.fim ? (i.erro ? 'err' : 'ok') : 'run'}"><span class="hm-passo-ic" aria-hidden="true">${i.fim ? (i.erro ? hmSvg('x') : hmSvg('check')) : ''}</span><span class="hm-passo-f">${esc(i.fim ? toolDone(i.tool) : toolDoing(i.tool))}</span>${i.prev ? `<span class="hm-passo-pv">${esc(i.prev)}</span>` : ''}${i.fim && i.ini && i.fim - i.ini >= 1000 ? `<span class="hm-passo-d">${esc(fmtDur(i.fim - i.ini))}</span>` : ''}</li>`).join('')}</ol>`;
}
function pensouHTML(m) {
  if (m.papel === 'dono' || !m.passos || !m.passos.length) return '';
  const itens = linhaDoTempo([], m.passos);
  if (!itens.length) return '';
  return `<details class="hm-pensou"${m.pensouAberto ? ' open' : ''}><summary class="hm-pensou-s" data-act="hmpensou" data-mid="${esc(m.id)}"><span class="hm-pensou-tx">${esc(resumoPassos(m.passos, m.duracao))}</span><span class="hm-pensou-chev" aria-hidden="true">${ic('right')}</span></summary>${passosListaHTML(itens)}</details>`;
}

export function hmTogglePensou(mid, btn) {
  const cid = hm.convId;
  const m = (hm.msgsByConv[cid] || []).find(x => String(x.id) === String(mid));
  if (!m) return;
  const det = btn && btn.closest('details.hm-pensou');
  m.pensouAberto = det ? !det.open : !m.pensouAberto;
}

export function hmOpenCusto(mid) {
  const cid = hm.convId;
  const m = (hm.msgsByConv[cid] || []).find(x => String(x.id) === String(mid));
  if (!m || !m.custo) return;
  const c = m.custo;
  const total = hm.custoTotal[cid] || 0;
  const linha = (rot, val) => `<div class="hm-custo-l"><span>${rot}</span><b>${val}</b></div>`;
  $('#layer').innerHTML = sheet(`
    <h2>Custo de referência</h2>
    <p class="hm-custo-big">${esc(fmtCusto(c.usd))}</p>
    <div class="hm-custo-tab">
      ${linha('Modelo', esc(c.modelo || ''))}
      ${linha('Entrada', esc(fmtTokens(c.entrada)) + ' tokens')}
      ${c.cacheLido ? linha('Cache lido', esc(fmtTokens(c.cacheLido)) + ' tokens') : ''}
      ${c.cacheGravado ? linha('Cache gravado', esc(fmtTokens(c.cacheGravado)) + ' tokens') : ''}
      ${linha('Saída', esc(fmtTokens(c.saida)) + ' tokens')}
      ${total ? linha('Total desta conversa', esc(fmtCusto(total))) : ''}
    </div>
    <p class="meta">Quanto esta resposta custaria pagando a API do provedor, pelo preço de tabela. Não é cobrança: você usa o seu plano.</p>
    <div class="btns"><span class="sp"></span><button type="button" class="btn" data-act="close">Fechar</button></div>
  `, 'Custo de referência na API');
}

function msgBubbleInnerHTML(m, cid) {
  const me = m.papel === 'dono';
  const live = !!m.live;
  const toolsMeta = !me ? fmtToolsMeta(m.ferramentas) : null;
  const opts = mdOptsFor(cid || hm.convId);
  const rendered = m.texto
    ? (me ? renderPlainWithFiles(m.texto, opts) : renderMarkdown(m.texto, opts))
    : '';
  const body = rendered
    ? `<div class="hm-mtxt">${rendered}</div>`
    : '';
  const toolStatus = '';
  const hasCopy = !me && !live && !!stripFileMarkers(m.texto);
  const custo = !me && !live && m.custo ? fmtCusto(m.custo.usd) : '';
  const botFoot = !me && !live && (m.em || toolsMeta || hasCopy || custo)
    ? `<div class="hm-mact">
        ${m.em ? `<span class="hm-mtime">${esc(fmtMsgHora(m.em))}</span>` : ''}
        ${toolsMeta && !(m.passos && m.passos.length) ? `<span class="hm-tools"${toolsMeta.title ? ` title="${esc(toolsMeta.title)}"` : ''}>${esc(toolsMeta.text)}</span>` : ''}
        ${custo ? `<button type="button" class="hm-custo" data-act="hmcusto" data-mid="${esc(m.id)}" aria-label="Custo de referência na API: ${esc(custo)}. Ver detalhes">${esc(custo)}<span class="hm-custo-api"> na API</span></button>` : ''}
        ${hasCopy ? '<span class="hm-mact-sp" aria-hidden="true"></span>' : ''}
        ${hasCopy && leituraSuportada() ? `<button type="button" class="hm-copy-btn hm-ouvir${lendo(m.id) ? ' on' : ''}" data-act="hmouvir" data-mid="${esc(m.id)}" aria-label="${lendo(m.id) ? 'Parar leitura' : 'Ouvir resposta'}" title="${lendo(m.id) ? 'Parar leitura' : 'Ouvir resposta'}">${vozSvg(lendo(m.id) ? 'parar' : 'som')}</button>` : ''}
        ${hasCopy ? `<button type="button" class="hm-copy-btn" data-act="hmcopymsg" data-mid="${esc(m.id)}" aria-label="Copiar resposta" title="Copiar resposta">${hmSvg('copy')}</button>` : ''}
      </div>`
    : '';
  return `<div class="hm-bubble">
      ${!me ? `<div class="es-bot-tag" aria-hidden="true">${marca(14)}<span>Estela</span></div>` : ''}
      ${live ? trabalhoHTML(m) : pensouHTML(m)}
      ${body}
      ${toolStatus}
      ${approvalsHTML(m.approvals)}
      ${live && m.reconectando ? `<div class="hm-reconn" role="status"><span class="hm-pulse"></span><span>Conexão instável. Reconectando…</span></div>` : ''}
      ${m.aviso ? `<div class="hm-maviso">${esc(m.aviso)}</div>` : ''}
      ${m.erro ? `<div class="hm-merr" role="alert"><span>${esc(m.erro)}</span>${m.podeRepetir ? `<button type="button" class="btn sm" data-act="hmrepetir">Tentar de novo</button>` : ''}</div>` : ''}
      ${me && m.em ? `<div class="hm-mtime">${esc(fmtMsgHora(m.em))}</div>` : ''}
      ${botFoot}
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
    const ctx = estelaContexto();
    return `<div class="hm-drop-ov" aria-hidden="true"><span>Solte os arquivos para anexar</span></div>
    <div class="hm-empty-chat es-entry">
      ${estelaEntradaHTML(ctx, 'landing')}
    </div>`;
  }
  const msgs = hm.msgsByConv[c.id] || [];
  const run = hm.runs[c.id];
  const draft = hm.draftByConv[c.id] || '';
  const emptyConv = !hm.convLoading && !hm.convErr && !msgs.length && !run && !hm.pendingAtts.length;
  const uploading = hm.pendingAtts.some(a => a.status === 'prep' || a.status === 'up');
  const hasReady = hm.pendingAtts.some(a => a.status === 'ready' && a.fileId);
  const showStop = !!(run && !draft.trim() && !hasReady && !uploading);
  const sendDisabled = showStop ? !!run.stopping : (hm.sending || uploading || (!draft.trim() && !hasReady));

  const mLbl = modelChipLabel();

  return `
    <div class="hm-drop-ov" aria-hidden="true"><span>Solte os arquivos para anexar</span></div>
    <div class="hm-chead">
      <button type="button" class="btn sm icon back" data-act="hmback" aria-label="Voltar para a lista de conversas">${ic('left')}</button>
      <div class="hm-ctitle-w">
        <button type="button" class="hm-ctitle-btn" data-act="hmmenu" data-id="${esc(c.id)}" aria-label="Opções da conversa: ${esc(c.titulo || 'Nova conversa')}">
          <img class="es-chead-av" src="${estelaAvatar}" width="34" height="34" alt="" aria-hidden="true">
          <span class="es-chead-txt">
            <span class="hm-ctitle" title="${esc(c.titulo || 'Nova conversa')}">${esc(c.titulo || 'Nova conversa')}</span>
            <span class="es-chead-sub">Estela</span>
          </span>
          <span class="hm-ctitle-chev" aria-hidden="true">${hmSvg('down')}</span>
        </button>
      </div>
      <div class="hm-cacts">
        <button type="button" class="btn sm icon hm-new-btn" data-act="hmnew" aria-label="Nova conversa" title="Nova conversa">${vozSvg('compose')}</button>
      </div>
    </div>
    <div class="hm-msgs-wrap">
      <div id="hm-msgs" class="hm-msgs" data-cid="${esc(c.id)}">
        ${hm.convLoading && !msgs.length
          ? `<p class="meta hm-cmsg">Carregando mensagens…</p>`
          : hm.convErr && !msgs.length
            ? `<div class="hm-cerr"><p class="meta">${esc(hm.convErr)}</p><button type="button" class="btn sm" data-act="hmretryconv">Tentar novamente</button></div>`
            : msgs.length
              ? msgs.map(m => msgBubbleHTML(m, c.id)).join('')
              : `<div class="hm-welcome">${estelaEntradaHTML(estelaContexto(), 'empty')}</div>`}
      </div>
      <button type="button" id="hm-scroll-btn" class="hm-scroll-btn" data-act="hmscrollbot" aria-label="Ir para a mensagem mais recente" title="Ir para a mensagem mais recente" hidden>
        ${hmSvg('arrowdown')}
        <span class="hm-scroll-dot" aria-hidden="true"${hm.unreadBelow ? '' : ' hidden'}></span>
      </button>
    </div>
    <div class="hm-foot">
      <input type="file" id="hm-file-in" multiple hidden>
      <input type="file" id="hm-file-cam" accept="image/*" capture="environment" hidden>
      <input type="file" id="hm-file-img" accept="image/*" multiple hidden>
      ${emptyConv ? `<div class="hm-chips" role="group" aria-label="Atalhos rápidos">
        ${ATALHOS.map(t => `<button type="button" class="hm-chip" data-act="hmchip" data-txt="${esc(t)}">${esc(t)}</button>`).join('')}
      </div>` : ''}
      <div id="hm-fila-slot">${filaHTML(c.id)}</div>
      <div id="hm-modo-slot">${modoFaixaHTML(c.id, run)}</div>
      ${gravando() ? gravacaoHTML(vozSvg) : `<div class="hm-comp hm-composer">
        <div id="hm-att-bar" class="hm-att-bar"${hm.pendingAtts.length ? '' : ' hidden'}>${pendingAttsHTML()}</div>
        <textarea id="hm-input" class="hm-input" rows="1" placeholder="${msgs.length ? 'Mensagem para a Estela' : 'Pergunte à Estela'}" aria-label="Mensagem para a Estela">${esc(draft)}</textarea>
        <div class="hm-comp-row">
          <button type="button" class="btn icon hm-abtn" data-act="hmattach" aria-label="Anexar arquivo" title="Anexar arquivo">${ic('plus')}</button>
          <button type="button" id="hm-model-chip" class="hm-mchip" data-act="hmmodelos" aria-label="Escolher modelo e esforço: ${esc(mLbl)}">
            <span class="hm-mchip-lbl">${esc(mLbl)}</span>
            <span class="hm-mchip-chev" aria-hidden="true">${hmSvg('down')}</span>
          </button>
          ${permissaoBotaoHTML(c.id, run)}
          <span id="hm-att-hint" class="hm-att-hint"${uploading ? '' : ' hidden'}>Enviando…</span>
          <span class="hm-comp-sp" aria-hidden="true"></span>
          ${vozSuportada() ? `<button type="button" class="btn icon hm-mic" data-act="hmgravar" aria-label="Gravar mensagem de voz" title="Gravar mensagem de voz"${uploading || hm.sending ? ' disabled' : ''}>${vozSvg('mic')}</button>` : ''}
          <button type="button" id="hm-send-btn" class="btn pri hm-sbtn hm-send${showStop ? ' is-stop' : ''}" data-act="${showStop ? 'hmstop' : 'hmsend'}"${showStop ? ` data-run="${esc(run.runId)}"` : ''} aria-label="${showStop ? (run.stopping ? 'Parando resposta' : 'Parar resposta') : (uploading ? 'Enviando anexos…' : 'Enviar mensagem')}"${uploading ? ' title="Enviando anexos…"' : ''}${sendDisabled ? ' disabled' : ''}><span class="hm-send-circle" aria-hidden="true">${vozSvg(showStop ? 'stopsq' : 'arrowup')}</span></button>
        </div>
      </div>`}
    </div>`;
}

// O app voltou a ficar visível: reconecta as respostas ao vivo e confere com o servidor o que está rodando, o que
// está na fila e o que terminou enquanto estava fechado.
let ultimaVolta = 0;
function voltouAoApp() {
  if (Date.now() - ultimaVolta < 1500) return;
  ultimaVolta = Date.now();
  limparAvisosDaTela();
  for (const r of Object.values(hm.runs)) if (r.retomar) r.retomar(true);
  const cid = hm.convId;
  if (!cid) { hmLoadConvs(true); return; }
  if (!hm.runs[cid]) hmLoadMessages(cid, { quiet: true }).then(() => hmCheckResume(cid));
  else hmCheckResume(cid);
  hmLoadConvs(true);
}

/* ---------- inicialização ---------- */
export function __init_hermes() {
  hm.status = readCachedUso();
  hm.usoAberto = readUsoOpen();
  readCachedPref();
  initViewerListeners();
  hmSetViewerMdOpts(() => mdOptsFor(hm.convId));
  initEstelaControles({
    getConvId: () => hm.convId,
    getActiveRun: cid => (cid && hm.runs[cid]) || null,
    preserveDraft: preserveCurrentDraft,
    getConvTitle: cid => (convById(cid) || {}).titulo || '',
    openConv: async cid => {
      if (!isValidConvId(cid)) return;
      hm.openingTargetConv = cid;
      try {
        if (!hm.convsLoaded || !convById(cid)) await hmLoadConvs(true);
        await hmOpenConv(cid, true);
      } finally {
        hm.openingTargetConv = null;
      }
    },
  });

  V.hermes = () => {
    hmFetchStatus({ silent: true });
    hmStartPoll();
    if (!hm.prefLoaded && !hm.prefLoading) hmLoadPrefs();
    if (!hm.convsLoaded && !hm.convsLoading) hmLoadConvs(true);
    else if (hm.convId && !hm.runs[hm.convId]) hmCheckResume(hm.convId);

    requestAnimationFrame(() => {
      const inp = $('#hm-input');
      if (inp) hmResizeInput(inp);
      if (hm.convId) scrollMsgsBottom(true);
      updateScrollBtnDOM();
      if (hmViewerIsOpen()) renderViewerDOM(false);
    });

    const ctx = estelaContexto();
    return `<div class="wrap hm-wrap${hmViewerIsOpen() ? ' viewing' : ''}">
      <header class="es-hm-head">
        <div class="es-hm-brand">${marca(20)}<h1>Estela</h1></div>
        <div class="es-hm-head-r">
          <span class="es-hm-now"><i class="es-hm-dot" aria-hidden="true"></i>${esc(ctx.horaAgora)}</span>
          <button type="button" class="btn pri sm es-hm-new-dk" data-act="hmnew" aria-label="Nova conversa com a Estela">${ic('plus')}Nova conversa</button>
        </div>
      </header>
      <section class="es-entry es-entry-mob" aria-label="Estela">
        ${estelaEntradaHTML(ctx, 'landing')}
      </section>
      <section id="hm-uso-card" class="card hm-uso${hm.usoAberto ? ' open' : ''}" style="--c:var(--violet)" aria-label="Status e uso dos planos">
        <button type="button" class="hm-utoggle" data-act="hmusotoggle" aria-expanded="${hm.usoAberto ? 'true' : 'false'}" aria-controls="hm-uso-det" aria-label="Mostrar ou ocultar detalhes do uso dos planos">
          <span class="hm-ubar-main">
            <span id="hm-status-badge" class="hm-st-wrap">${statusBadgeHTML()}</span>
            <span id="hm-uso-mini" class="hm-umini">${usoMiniHTML()}</span>
          </span>
          <span class="hm-uchev" aria-hidden="true">${hmSvg('down')}</span>
        </button>
        <div id="hm-uso-det" class="hm-udet"${hm.usoAberto ? '' : ' hidden'}>
          <div id="hm-uso-slot">${usoBodyHTML()}</div>
          <div class="hm-udet-foot">
            <div id="hm-uso-meta" class="hm-umeta">${usoMetaHTML()}</div>
            <button type="button" id="hm-refresh-btn" class="btn sm" data-act="hmstatus" aria-label="Atualizar status e uso dos planos"${hm.statusLoading ? ' disabled' : ''}>${ic('sync')}<span>${hm.statusLoading ? 'Atualizando…' : 'Atualizar'}</span></button>
          </div>
        </div>
      </section>
      <div id="hm-shell" class="hm-shell${hm.convId ? ' open' : ''}${hmViewerIsOpen() ? ' viewing' : ''}">
        <aside class="card hm-side" style="--c:var(--violet)" aria-label="Conversas com a Estela">
          <div class="ch hm-side-h">
            <h2>Conversas</h2>
            <div class="x">
              <button type="button" class="btn sm pri" data-act="hmnew" aria-label="Nova conversa">${ic('plus')}Nova</button>
            </div>
          </div>
          <div id="hm-clist" class="hm-clist">${convListHTML()}</div>
        </aside>
        <section id="hm-chat-pane" class="card hm-chat" style="--c:var(--violet)" aria-label="Conversa com a Estela">
          ${chatPaneHTML()}
        </section>
        <section id="hm-viewer-pane" class="card hm-viewer" style="--c:var(--violet)" tabindex="-1" hidden></section>
      </div>
    </div>`;
  };

  // acompanha rolagem da lista de mensagens para mostrar/ocultar o botão "ir para o fim"
  document.addEventListener('scroll', e => {
    if (e.target && e.target.id === 'hm-msgs') {
      const box = e.target;
      const sameSize = lastBoxW > 0 && box.clientWidth === lastBoxW && box.clientHeight === lastBoxH;
      if (sameSize || lastBoxW === 0) {
        hm.atBottom = (box.scrollHeight - box.scrollTop - box.clientHeight) <= 48;
        syncBoxMetrics(box);
      }
      updateScrollBtnDOM();
    }
  }, true);

  // ao redimensionar a viewport, recalcula a altura do rascunho e mantém no fim quem já estava no fim
  addEventListener('resize', scheduleHmLayoutSync);
  if (window.visualViewport) window.visualViewport.addEventListener('resize', scheduleHmLayoutSync);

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

  // controle de áudio próprio: eventos de mídia em fase de captura (não borbulham) + teclado no slider
  const onAudioEv = e => {
    const t = e.target;
    if (!t || !t.classList || !t.classList.contains('hm-aud-el')) return;
    if (e.type === 'ended') {
      try { t.currentTime = 0; } catch {}
    }
    syncAudioCardDOM(t);
  };
  for (const ev of ['loadedmetadata', 'durationchange', 'timeupdate', 'play', 'pause', 'ended']) {
    document.addEventListener(ev, onAudioEv, true);
  }
  document.addEventListener('keydown', e => {
    const wave = e.target && e.target.closest && e.target.closest('.hm-aud-wave');
    if (!wave) return;
    const card = wave.closest('.hm-aud');
    const audio = card && card.querySelector('audio.hm-aud-el');
    if (!audio) return;
    if (e.key === ' ' || e.key === 'Enter') {
      e.preventDefault();
      hmAudioToggle(wave.dataset.fid || '', card.querySelector('.hm-aud-btn'));
      return;
    }
    if (e.key === 'ArrowLeft' || e.key === 'ArrowRight') {
      e.preventDefault();
      const dur = (Number.isFinite(audio.duration) && audio.duration > 0) ? audio.duration : (hm.audioDur[wave.dataset.fid || ''] || 0);
      if (dur > 0) {
        const step = Math.max(2, dur * 0.05);
        audio.currentTime = Math.max(0, Math.min(dur, (audio.currentTime || 0) + (e.key === 'ArrowRight' ? step : -step)));
        syncAudioCardDOM(audio);
      }
    }
  });

  // para o polling ao sair da aba ou quando a página fica escondida
  addEventListener('hashchange', () => {
    if (route() === 'hermes') {
      hmFetchStatus({ silent: true, force: true });
      hmStartPoll();
      limparAvisosDaTela();
    } else {
      syncBoxMetrics(null);
      hmStopPoll();
      pararLeitura();
      pararAudioAtual();
      if (gravando()) pararGravacao(true);
      if (hmViewerIsOpen()) hmCloseViewer(true);
    }
  });
  document.addEventListener('visibilitychange', () => {
    if (document.hidden) hmStopPoll();
    else if (route() === 'hermes') {
      hmFetchStatus({ silent: true, force: true });
      hmStartPoll();
      voltouAoApp();
    } else if (route() === 'hoje' && $('#hm-today-card')) hmTodayRefresh();
  });
  // celular: app volta do segundo plano sem recarregar a página
  addEventListener('pageshow', e => { if (e.persisted && route() === 'hermes') voltouAoApp(); });
  // enquanto alguma conversa estiver trabalhando ou com fila, atualiza a lista (e a conversa aberta) de tempos em tempos
  setInterval(() => {
    if (document.hidden || route() !== 'hermes') return;
    const algo = hm.convs.some(c => c.trabalhando || c.fila) || Object.keys(hm.runs).length || Object.values(hm.fila).some(f => f.length);
    if (!algo) return;
    hmLoadConvs(true);
    if (hm.convId && !hm.runs[hm.convId] && ((convById(hm.convId) || {}).trabalhando || (hm.fila[hm.convId] || []).length)) hmCheckResume(hm.convId);
  }, 15000);
  addEventListener('online', () => { for (const r of Object.values(hm.runs)) if (r.retomar) r.retomar(); });

  // quando /api/me terminar na primeira abertura, atualiza o cartão na tela Hoje se necessário
  if (MV.ready) {
    MV.ready.then(m => {
      if (m && route() === 'hermes') limparAvisosDaTela();
      if (route() !== 'hoje') return;
      if (m && m.hermes === false) {
        const card = $('#hm-today-card');
        if (card) card.remove();
      } else if (m && m.hermes !== false) hmTodayRefresh();
    });
  }
}
