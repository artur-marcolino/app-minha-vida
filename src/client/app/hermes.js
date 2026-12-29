// Minha Vida · Hermes (agente de IA no computador do dono e painel de uso dos planos).
import '../styles/legado/chat-fixes.css';
import { vozSuportada, gravando, iniciarGravacao, pararGravacao, gravacaoHTML, leituraSuportada, lendo, lerTexto, pararLeitura, lerAuto, setLerAuto } from './hermes-voz.js';
import { juntarTurnos, fmtCusto, fmtTokens, resumoPassos } from './hermes-pensamento.js';
import { aplicarEvento, blocosDeMensagem, fundir, fazendoAgora, subsAbertos, textoDosBlocos } from './hermes-blocos.js';
import { linhaHTML, atualizarLinha, detalheClicado, mostrarTodas, trabalhos, trabalhoHTML } from './hermes-linha.js';
import { ajustarTeclado, enviarBolha, instalarTeclado } from './hermes-movimento.js';
import { MV } from '../api.js';
import { $, daysTo, esc, norm, pad, pl, reduce, SEM, today, ym } from './base.js';
import { ic, marca, S } from './identidade.js';
import { allEv, gRefresh } from './google.js';
import { connect } from './armazenamento.js';
import { billDue, buzz, byTime, getHojeRec, nowHM, route, untilHM, up1 } from './ajudantes.js';
import { allIds, sCnt } from './estudos-fila.js';
import estelaAvatar from '../estela/estela-avatar.webp';
import { rami } from './k98-rami.js';
import { px } from './k98-icones.js';
import { V } from './telas.js';
import { render } from './zzz.js';
import { closeLayer, goHash, isLayerOpen, pushHistTela, scrollFormErr, sheet, syncChromeInert, toast } from './dialogos.js';
import { renderMarkdown, renderPlainWithFiles, semTitulo } from './markdown.js';
import {
  fileIconKind, fileTypeLabel, fileUrl, fmtBytes, hmCloseViewer, hmOpenViewer, hmSetViewerMdOpts,
  hmSvg, hmViewerCopy, hmViewerIsOpen, hmViewerRetry, hmViewerSetTab, hmViewerShare,
  hmViewerToggleWrap, hmViewerToggleZoom, initViewerListeners, isDisplayImage, MAX_ANEXOS,
  MAX_ARQUIVO, prepareUploadFile, renderViewerDOM, uploadFileXHR,
} from './hermes-arquivos.js';
import {
  abrirConfirmacaoEnvioManual, avisosSecaoHTML, consumirYoloConversa, ecSvg, getModoConversa,
  informarTela, initEstelaControles, isValidConvId, limparAvisosDaTela, limparConversaControles, limparModoEntrada, limparRunModo,
  marcarRunModo, modoFaixaHTML, notificarConversaConcluida, permissaoSecaoHTML, prepararModoParaEnvio,
  prepararPushParaFolha, resetYoloPendente, runEmYolo, temAlvoPendente, transferirModoEntrada, sincronizarModo,
} from './estela-controles.js';
import { idadeDoUso, janela5h, maiorUso5h, telaPlanosHTML } from './planos.js';
import { ACOES } from './acoes.js';

export {
  hmCloseViewer, hmViewerCopy, hmViewerIsOpen, hmViewerRetry, hmViewerSetTab,
  hmViewerShare, hmViewerToggleWrap, hmViewerToggleZoom,
};

const USO_KEY = 'mv.hermes.uso';
const USO_OPEN_KEY = 'mv.hermes.usoAberto';
const PREF_KEY = 'mv.hermes.pref';
const RUNS_KEY = 'mv.hermes.runs';
const CONV_KEY = 'mv.hermes.conv';
const COM_KEY = 'mv.hermes.com';
const DRAFT_ENT_KEY = 'mv.hermes.rascunhoEntrada';
const POLL_MS = 60000;
// o mesmo corte do CSS do KŌBŌ 98: acima de 760 px a lista de conversas fica sempre ao lado
const DESKTOP_MQ = () => matchMedia('(min-width: 761px)');

const DEFAULT_PREF = {
  rami: { modelo: 'padrao', esforco: 'none' },
  claude: { modelo: 'padrao', esforco: 'padrao' },
  gemini: { modelo: 'auto', esforco: 'high' },
  papeis: { planejar: 'auto', revisar: 'auto' },
};

// usado só até o servidor mandar a lista de verdade, que vem do computador (src/modelos.js)
const MODELOS_CHAT = [
  { id: 'claude-opus-5-6', nome: 'Claude Opus 5.6', nota: 'Forte para o dia a dia', prov: 'anthropic', grupo: 'Claude', principal: true },
];

const DEFAULT_OPCOES = {
  rami: { modelos: [{ id: 'padrao', nome: 'Padrão da Rami' }] },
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
const normalizePrefPadrao = () => ({ rami: { ...DEFAULT_PREF.rami }, claude: { ...DEFAULT_PREF.claude }, gemini: { ...DEFAULT_PREF.gemini }, papeis: { ...DEFAULT_PREF.papeis } });
const opcoesOk = o => !!(o && o.claude && o.gemini && o.papeis);

// Sugestões acima do prompt (etiquetas ciano): o toque escreve a frase no campo; quem envia é o dono.
const SUGESTOES = [
  { rotulo: 'Resumo do dia', texto: 'Resumo do meu dia' },
  { rotulo: 'O que vence esta semana?', curto: 'O que vence?', texto: 'O que vence esta semana?' },
  { rotulo: 'Criar tarefa', texto: 'Crie uma tarefa: ' },
  { rotulo: 'Estudar agora', texto: 'O que devo estudar agora?', soPc: true },
];

const FERRAMENTAS = {
  terminal: { nome: 'computador' },
  skill_view: { nome: 'guia' },
  browser_cdp: { nome: 'página' },
  read_file: { nome: 'leitura de arquivo' },
  write_file: { nome: 'escrita de arquivo' },
  edit_file: { nome: 'edição de arquivo' },
  patch: { nome: 'edição de arquivo' },
  search_files: { nome: 'busca em arquivos' },
  list_files: { nome: 'arquivos' },
  browser_exec: { nome: 'navegador' },
  browser_navigate: { nome: 'navegador' },
  browser_snapshot: { nome: 'navegador' },
  browser_click: { nome: 'navegador' },
  web_search: { nome: 'pesquisa' },
  web_extract: { nome: 'leitura de página' },
  fetch: { nome: 'web' },
  memory: { nome: 'memória' },
  execute_code: { nome: 'análise' },
  delegate_task: { nome: 'subagente' },
  schedule_cronjob: { nome: 'agendamento' },
  vision_analyze: { nome: 'imagem' },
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
  com: {}, // { [convId ou '']: 'rami' | 'hermes' } quem responde a próxima mensagem
  vigiasVoz: new Set(), // execuções da outra voz, fora do ao vivo (vigiarOutraVoz)
  trabConvs: [], // conversas dos trabalhos: abrem pelo cartão, não aparecem na lista
  vigiaTrab: {}, // { [convId]: temporizador }
  novidade: {}, // { [convId]: hora da última mensagem que esta tela já leu do servidor }
  vigias: {}, // { [convId]: temporizador } subagentes que continuam depois da resposta
  vozEnviada: {}, // execuções iniciadas por voz (lê a resposta em voz alta ao terminar)
  custoTotal: {}, // { [convId]: US$ } custo de referência na API da conversa inteira
  audioDur: {}, // { [fileId]: segundos } duração conhecida de cada áudio
  sending: false,
  unreadBelow: false,
  atBottom: true,

  tela: 'entrada', // 'entrada' | 'conversa' | 'historico' | 'planos'
  telaPilha: [],
  histBusca: '',
  histScroll: 0,
  modelsExpanded: false,
  modelsPage: 'main',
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
  const antes = temRami();
  hm.status = data;
  patchBarraDOM();
  if (temRami() !== antes) patchModelChipDOM();
  try { localStorage.setItem(USO_KEY, JSON.stringify(data)); } catch {}
}

function readUsoOpen() {
  try { return localStorage.getItem(USO_OPEN_KEY) === '1'; } catch { return false; }
}

function normalizePref(p) {
  const src = p && typeof p === 'object' ? p : {};
  return {
    rami: {
      modelo: (src.rami && src.rami.modelo) || DEFAULT_PREF.rami.modelo,
      esforco: (src.rami && src.rami.esforco) || DEFAULT_PREF.rami.esforco,
    },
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

function ferramenta(name) {
  const k = String(name || '').trim();
  return ['bash','shell'].includes(k) ? FERRAMENTAS.terminal : FERRAMENTAS[k];
}
function toolLabel(name) { return ferramenta(name)?.nome || 'apoio'; }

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
  return semTitulo(texto || '')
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

function lastBotMsgId(msgs) {
  for (let i = msgs.length - 1; i >= 0; i--) {
    if (msgs[i].papel !== 'dono' && !msgs[i].live) return msgs[i].id;
  }
  return null;
}

// A primeira linha do terminal (linha de sistema) vem junto das mensagens, para sobreviver aos redesenhos da caixa.
const sisLinhaHTML = () => `<span class="ln sy hm-sysline" id="hm-sysline">${linhaSistemaHTML()}</span>`;

function renderMsgsListHTML(msgs, cid) {
  const lastId = lastBotMsgId(msgs);
  return sisLinhaHTML() + msgs.map(m => msgBubbleHTML(m, cid, m.id === lastId)).join('');
}

function patchMsgsOnlyDOM(cid) {
  if (route() !== 'hermes' || hm.convId !== cid) return;
  const box = $('#hm-msgs');
  if (!box) return;
  const msgs = hm.msgsByConv[cid] || [];
  if (!msgs.length) return;
  const near = estaNoFim(box);
  const prevTop = box.scrollTop;
  box.innerHTML = renderMsgsListHTML(msgs, cid);
  if (near) scrollMsgsBottom(true);
  else {
    box.scrollTop = prevTop;
    hm.atBottom = estaNoFim(box);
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
  onda: '<path d="M5.5 10v4M8.75 7v10M12 4.5v15M15.25 7.5v9M18.5 10v4"/>',
  balao: '<path d="M20 11.5a7.5 7.5 0 0 1-7.5 7.5c-1.3 0-2.5-.3-3.6-.9L4.5 19.5l1.4-4.2A7.5 7.5 0 1 1 20 11.5z"/>',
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
    const quem = f.origem === 'dono' ? 'Você' : 'Rami';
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
    if (btn && btn.closest && btn.closest('#layer')) {
      closeLayer();
      return;
    }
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

// Voz gravada e ainda não enviada: fica guardada por conversa, para não se perder ao trocar de tela ou fechar o app.
const VOZES_KEY = 'mv.hermes.vozes';
function lerVozesPendentes() { try { const o = JSON.parse(localStorage.getItem(VOZES_KEY) || '{}'); return o && typeof o === 'object' && !Array.isArray(o) ? o : {}; } catch { return {}; } }
function mudarVozes(cid, fn) {
  const todas = lerVozesPendentes();
  const lista = fn(Array.isArray(todas[cid]) ? todas[cid] : []);
  if (lista.length) todas[cid] = lista; else delete todas[cid];
  try { localStorage.setItem(VOZES_KEY, JSON.stringify(todas)); } catch { }
}
const guardarVozPendente = a => mudarVozes(a.convId, l => [...l.filter(v => v.id !== a.fileId), { id: a.fileId, nome: a.nome, tipo: a.tipo, tamanho: a.tamanho, dur: a.dur || 0, meta: a.meta }]);
const esquecerVozPendente = (cid, id) => mudarVozes(cid, l => l.filter(v => v.id !== id));
function restaurarVozes(cid) {
  const lista = lerVozesPendentes()[cid];
  if (!Array.isArray(lista)) return;
  for (const v of lista) {
    if (!v || !v.id || hm.pendingAtts.some(a => a.fileId === v.id)) continue;
    if (v.dur) hm.audioDur[v.id] = v.dur;
    hm.pendingAtts.push({ localId: 'att-' + v.id, convId: cid, nome: v.nome, tipo: v.tipo, tamanho: v.tamanho, previewUrl: '', status: 'ready', progress: 100, error: '', fileId: v.id, meta: v.meta || null, abort: null, voz: true, dur: v.dur || 0 });
  }
}

// Voz esperando o envio: dá para ouvir, descartar ou escrever junto antes de mandar
function vozPendenteHTML(a) {
  const dur = esc(fmtAudioSec(a.dur));
  const x = `<button type="button" class="hm-att-x" data-act="hmattdel" data-lid="${esc(a.localId)}" aria-label="Descartar áudio" title="Descartar áudio">${hmSvg('x')}</button>`;
  if (a.status !== 'ready') {
    return `<div class="hm-att hm-att-voz${a.status === 'err' ? ' err' : ' up'}" data-lid="${esc(a.localId)}">
      <span class="hm-att-ic">${px('voice', 16)}</span>
      <span class="hm-att-info"><span class="hm-att-nm">Áudio ${dur}</span><span class="hm-att-sub">${a.status === 'err' ? esc(a.error || 'Erro ao enviar') : a.status === 'prep' ? 'Preparando…' : `Enviando ${a.progress}%`}</span></span>
      ${x}${a.status === 'err' ? '' : `<i class="hm-att-prog" style="width:${Math.max(4, a.progress || 0)}%"></i>`}
    </div>`;
  }
  const fid = esc(a.fileId);
  return `<div class="hm-att hm-att-voz" data-lid="${esc(a.localId)}">
    <div class="hm-aud">
      <audio class="hm-aud-el" preload="metadata" hidden src="${fileUrl(a.fileId)}" data-fid="${fid}"></audio>
      <button type="button" class="hm-aud-btn" data-act="hmaudio" data-fid="${fid}" aria-label="Tocar áudio"><span class="hm-aud-circle" aria-hidden="true">${vozSvg('play')}</span></button>
      <div class="hm-aud-wave" role="slider" tabindex="0" data-act="hmaudioseek" data-fid="${fid}" aria-label="Progresso do áudio" aria-valuemin="0" aria-valuemax="100" aria-valuenow="0">${audioWaveBars(a.fileId).map(h => `<i class="hm-aud-bar" style="height:${h}px"></i>`).join('')}</div>
      <span class="hm-aud-t">${dur}</span>
    </div>
    ${x}
  </div>`;
}

function pendingAttsHTML() {
  if (!hm.pendingAtts.length) return '';
  return hm.pendingAtts.map(a => {
    if (a.voz) return vozPendenteHTML(a);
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

// Ícone em pixel do botão rosa da barra de escrita: voz, enviar ou parar.
const icPrim = k => k === 'onda' ? px('voice', 16) : px('left', 16, 'px-cima');

function updateSendBtnState() {
  const btn = $('#hm-send-btn');
  const mic = $('#hm-mic-btn');
  const hint = $('#hm-att-hint');
  const inp = $('#hm-input');
  const uploading = hm.pendingAtts.some(a => a.status === 'prep' || a.status === 'up');
  const hasReady = hm.pendingAtts.some(a => a.status === 'ready' && a.fileId);
  const txt = inp ? inp.value.trim() : (hm.convId ? (hm.draftByConv[hm.convId] || '') : hmRascunhoEntrada()).trim();
  const run = hm.convId ? hm.runs[hm.convId] : null;
  const hasContent = !!(txt || hasReady || uploading);
  const showVoice = !hasContent && vozSuportada();
  if (hint) {
    hint.hidden = !uploading;
    hint.textContent = hm.pendingAtts.some(a => ['up','prep'].includes(a.status) && a.tipo?.startsWith('audio/')) ? 'Preparando o áudio…' : 'Enviando…';
  }
  if (mic) {
    mic.hidden = !hasContent || !vozSuportada();
    mic.disabled = uploading || hm.sending;
  }
  if (!btn) return;
  const circ = btn.querySelector('.hm-send-circle');
  delete btn.dataset.run;
  if (showVoice) {
    btn.classList.add('is-voice');
    btn.dataset.act = 'hmgravar';
    btn.disabled = hm.sending;
    btn.title = 'Gravar áudio';
    btn.setAttribute('aria-label', 'Gravar áudio');
    if (circ) circ.innerHTML = icPrim('onda');
    return;
  }
  btn.classList.remove('is-voice');
  btn.dataset.act = 'hmsend';
  btn.disabled = hm.sending || uploading || (!txt && !hasReady);
  if (circ) circ.innerHTML = icPrim('arrowup');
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
  const cid = hm.convId;
  const recent = cid ? convFilesList(cid).slice(0, 5) : [];
  $('#layer').innerHTML = sheet(`
    <h2 class="hm-att-dlg-h">Anexar</h2>
    <div class="hm-anx-grade" role="group" aria-label="Fontes de anexo">
      <button type="button" class="hm-anx-acao" data-act="hmattpick" data-kind="cam">
        <span class="hm-anx-ic" aria-hidden="true">${vozSvg('camera')}</span>
        <span class="hm-anx-lb">Câmera</span>
      </button>
      <button type="button" class="hm-anx-acao" data-act="hmattpick" data-kind="img">
        <span class="hm-anx-ic" aria-hidden="true">${hmSvg('img')}</span>
        <span class="hm-anx-lb">Fotos</span>
      </button>
      <button type="button" class="hm-anx-acao" data-act="hmattpick" data-kind="video">
        <span class="hm-anx-ic" aria-hidden="true">${hmSvg('video')}</span>
        <span class="hm-anx-lb">Vídeos</span>
      </button>
      <button type="button" class="hm-anx-acao" data-act="hmattpick" data-kind="file">
        <span class="hm-anx-ic" aria-hidden="true">${hmSvg('doc')}</span>
        <span class="hm-anx-lb">Arquivo</span>
      </button>
    </div>
    ${recent.length ? `<div class="hm-anx-sec">
      <h3 class="hm-sec-rotulo">Nesta conversa</h3>
      <ul class="hm-arq-lista">
        ${recent.map(f => {
          const img = isDisplayImage(f.tipo);
          const kind = fileIconKind(f.tipo, f.nome);
          return `<li class="hm-arq-li">
            <button type="button" class="hm-arq-item" data-act="hmview" data-id="${esc(f.id)}" aria-label="Abrir ${esc(f.nome)}">
              ${img
                ? `<span class="hm-arq-ic hm-arq-th"><img src="${fileUrl(f.id)}" loading="lazy" alt=""></span>`
                : `<span class="hm-arq-ic" aria-hidden="true">${hmSvg(kind)}</span>`}
              <span class="hm-arq-nome" title="${esc(f.nome)}">${esc(f.nome)}</span>
              <span class="hm-arq-tam num">${esc(fmtBytes(f.tamanho))}</span>
            </button>
          </li>`;
        }).join('')}
      </ul>
    </div>` : ''}
    <p class="hm-att-lim">Até ${MAX_ANEXOS} arquivos, 20 MB cada</p>
  `, 'Anexar', 'div', '', 'hm-att-dlg hm-folha-anexar');
}

export function hmAttachPick(kind) {
  const id = ['cam', 'img', 'video'].includes(kind) ? `#hm-file-${kind}` : '#hm-file-in';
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
    if (chip.voz) {
      if (chip.dur) hm.audioDur[chip.fileId] = chip.dur;
      guardarVozPendente(chip);
    }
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

export async function hmAddFiles(fileList, voz = null) {
  let files = Array.from(fileList || []).filter(Boolean);
  if (!files.length) return;
  let cid = hm.convId;
  if (!cid) {
    const created = await hmNewConv({ fromEntrada: true, levarRascunho: true });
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
      ...(voz ? { voz: true, dur: voz.dur } : {}),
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
    if (chip.voz) esquecerVozPendente(chip.convId, chip.fileId);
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
  const tag = (cls, txt, dica = '') => `<span class="tag${cls ? ' ' + cls : ''} hm-conn-tag"${dica ? ` title="${esc(dica)}"` : ''}>${esc(txt)}</span>`;
  if (hm.statusErr && !hm.status) return tag('am', 'Sem conexão', hm.statusErr);
  if (!hm.status) return tag('', hm.statusLoading ? 'Verificando…' : 'Sem leitura');
  if (hm.status.configurado === false) return tag('am', 'Não configurada', 'Rami não configurada');
  if (hm.status.online) return tag('bl', 'Online', hm.status.latencia != null ? `Latência: ${hm.status.latencia} ms` : '');
  return tag('am', 'Offline', 'Offline (o computador pode estar desligado)');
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
  if (uso && uso.coletado) {
    const upd = fmtAtualizado(uso.coletado);
    const txt = upd.txt.replace(/^Atualizado\s+/, '');
    if (txt) parts.push(`<span>${esc(txt)}${upd.stale ? ' · leitura antiga' : ''}</span>`);
  }
  if (st && st.configurado !== false && !st.online) parts.push('<span>o computador pode estar desligado</span>');
  if (hm.statusErr) parts.push(`<span class="hm-conn-erro">${esc(hm.statusErr)}</span>`);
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

// Redesenha a tela dos planos sem perder a rolagem.
function patchPlanosPaneDOM() {
  const pane = $('#hm-chat-pane');
  if (!pane || route() !== 'hermes' || hm.tela !== 'planos') return;
  const topo = pane.querySelector('.hm-planos-rolo')?.scrollTop || 0;
  pane.innerHTML = chatPaneHTML();
  const rolo = pane.querySelector('.hm-planos-rolo');
  if (rolo && topo) rolo.scrollTop = topo;
}

function patchUsoDOM(usoMudou = false, planosLoadingChanged = false) {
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
  if (usoMudou) {
    patchPlanoChipDOM();
    const nav = $('.hm-planos-nav');
    if (nav) nav.innerHTML = planosNavItemHTML();
  }
  if (usoMudou || planosLoadingChanged) patchPlanosPaneDOM();
}

// Linhas "Modelo e permissão" da RAMI.CFG, uma por voz: abrem MODELO.CFG. A permissão só vale para o Hermes.
function cfgModeloLinhaHTML(quem) {
  const p = modelChipParts(quem);
  return `<span class="grow t1">${quem === 'rami' ? 'Rami' : 'Hermes'} · ${esc(p.mod)}${p.esf ? ` · ${esc(p.esf)}` : ''}</span>${quem === 'rami' ? '' : `<span class="tag${p.perm === 'yolo' ? ' am' : ''}">${esc(p.permNome)}</span>`}${setaDir()}`;
}

// RAMI.CFG · ajustes da conversa: modelo e permissão, voz, avisos e conexão.
function ramiCfgHTML() {
  const lendoAuto = lerAuto();
  return `<section class="win hm-cfg" id="hm-cfg" aria-label="Ajustes da conversa">
    <div class="bar"><span class="t1">RAMI.CFG · ajustes da conversa</span><span class="wb" aria-hidden="true"></span></div>
    <div class="bd hm-cfg-bd">
      <h3 class="sec">Modelo e permissão</h3>
      ${temRami() ? `<button type="button" class="row hm-row" id="hm-cfg-rami" data-act="hmmodelos" data-quem="rami" aria-haspopup="dialog">${cfgModeloLinhaHTML('rami')}</button>` : ''}
      <button type="button" class="row hm-row" id="hm-cfg-modelo" data-act="hmmodelos" data-quem="claude" aria-haspopup="dialog">${cfgModeloLinhaHTML('claude')}</button>
      <h3 class="sec">Voz</h3>
      <button type="button" id="hm-lerauto" class="row hm-row hm-row-topo" role="switch" aria-checked="${lendoAuto ? 'true' : 'false'}" data-act="hmlerauto">
        <span class="col grow hm-row-tx"><span>Ler respostas em voz alta</span><span class="mut hm-ajuda">Quando você mandar áudio, a Rami lê a resposta usando a voz do aparelho.</span></span>
        <span class="chk hm-chk" aria-hidden="true"></span>
      </button>
      <h3 class="sec">Avisos</h3>
      <div id="hm-ajustes-avisos">${avisosSecaoHTML()}</div>
      <h3 class="sec">Conexão</h3>
      <div class="rowx hm-cfg-conn">
        <span id="hm-status-badge" class="hm-conn-st">${statusBadgeHTML()}</span>
        <span id="hm-uso-meta" class="mut hm-conn-meta">${usoMetaHTML()}</span>
        <span class="grow"></span>
        <button type="button" id="hm-refresh-btn" class="btn" data-act="hmstatus" aria-label="Atualizar conexão e uso dos planos"${hm.statusLoading ? ' disabled' : ''}>${px('sync', 16)}<span>${hm.statusLoading ? 'Atualizando…' : 'Atualizar'}</span></button>
      </div>
    </div>
  </section>`;
}

// O atalho antigo de "Ajustes" leva à tela dos planos, onde mora a RAMI.CFG.
export function hmOpenAjustesSheet() {
  prepararPushParaFolha();
  if (isLayerOpen()) closeLayer();
  if (hm.tela !== 'planos') hmIrTela('planos');
  requestAnimationFrame(() => {
    const cfg = $('#hm-cfg');
    if (cfg) try { cfg.scrollIntoView({ block: 'nearest' }); } catch {}
  });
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
function shortChatModelName(id, fullName) {
  if (id === 'padrao') return 'Padrão';
  if (id === 'auto') return 'Auto';
  const raw = String(fullName || id || '').trim();
  const semMarca = raw
    .replace(/^Claude\s+/i, '')
    .replace(/^GPT-\d+(?:\.\d+)?\s+/i, '')
    .replace(/^Gemini\s+\d+\s+/i, '');
  return semMarca || raw;
}

// Cada voz tem o seu modelo: 'rami' ou 'claude' (nome antigo da preferência do Hermes).
const modelosDe = quem => ((hm.opcoes && hm.opcoes[quem]) || DEFAULT_OPCOES[quem]).modelos;
// O raciocínio que o modelo escolhido para a Rami aceita, do mais rápido ao mais lento. Vazio com as duas vozes: ali é o do perfil dela.
const raciocinioDaRami = modelo => modelosDe('rami').find(m => m.id === modelo)?.raciocinio || [];
const prefDeQuemResponde = () => (falaCom(route() === 'hoje' ? null : hm.convId) === 'rami' ? 'rami' : 'claude');

function modelChipParts(quem = prefDeQuemResponde()) {
  const c = { esforco: 'padrao', ...((hm.pref && hm.pref[quem]) || DEFAULT_PREF[quem]) };
  const modelos = modelosDe(quem);
  const mObj = modelos.find(x => x.id === c.modelo);
  const esforcos = quem === 'rami' ? raciocinioDaRami(c.modelo) : mObj?.raciocinio || (hm.opcoes && hm.opcoes.claude && hm.opcoes.claude.esforcos) || DEFAULT_OPCOES.claude.esforcos;
  const eObj = esforcos.find(x => x.id === c.esforco);
  const eDef = c.esforco === 'padrao' || c.esforco === 'none';
  const mod = c.modelo === 'padrao' && mObj?.atual ? shortChatModelName('', mObj.atual) : shortChatModelName(c.modelo, mObj && mObj.nome);
  const esf = eDef ? '' : ((eObj && eObj.nome) || c.esforco);
  const cid = route() === 'hoje' ? null : hm.convId;
  const modo = getModoConversa(cid);
  const liveYolo = cid ? runEmYolo(cid, hm.runs[cid]) : false;
  const permVisual = (liveYolo || modo === 'yolo') ? 'yolo' : (modo === 'manual' ? 'manual' : '');
  const modoDesc = permVisual === 'yolo'
    ? ', permissão YOLO'
    : permVisual === 'manual'
      ? ', permissão Perguntar'
      : '';
  const esfDesc = esf ? `, esforço ${esf}` : '';
  const ariaLabel = `Modelo ${quem === 'rami' ? 'da Rami' : 'do Hermes'}: ${mod}${esfDesc}${modoDesc}`;
  const perm = permVisual || 'smart';
  const permNome = perm === 'yolo' ? 'YOLO' : perm === 'manual' ? 'Perguntar' : 'Inteligente';
  return { mod, esf, permVisual, ariaLabel, perm, permNome, yoloAoVivo: liveYolo };
}

// Esforço abreviado para o botão do modelo no celular: "Muito alto" → "M. alto".
const esforcoCurto = e => String(e || '').replace(/^Muito\s+/i, 'M. ');
const setaBaixo = () => px('left', 12, 'px-baixo');
const setaDir = () => px('left', 12, 'px-dir');

// Barra de escrita: modelo e, se escolhido, o esforço (no PC ao lado, "· MUITO ALTO"; no celular embaixo, "M. ALTO").
function chipModeloBarraHTML(p) {
  return `<span class="hm-mc-tx"><span class="hm-mc-mod">${esc(p.mod)}</span>${p.esf
    ? `<span class="hm-mc-esf so-pc"> · ${esc(p.esf)}</span><span class="hm-mc-esf so-cel">${esc(esforcoCurto(p.esf))}</span>`
    : ''}</span>${setaBaixo()}`;
}
// Com quem o dono fala e o modelo de cada um, sempre os dois à vista: o nome troca quem responde, o modelo abre a lista.
// Sem a Rami (desligada, ou na conversa de um trabalho) sobra o modelo do Hermes.
const VOZES = [
  { v: 'rami', nome: 'Rami', com: 'a Rami', de: 'da Rami', pref: 'rami', id: 'hm-model-rami' },
  { v: 'hermes', nome: 'Hermes', com: 'o Hermes', de: 'do Hermes', pref: 'claude', id: 'hm-model-chip' },
];
const podeTrocarVoz = cid => temRami() && !umaRami() && !hm.trabConvs.some(c => c.id === cid);
const convite = cid => 'Fale com ' + (temRami() && falaCom(cid) === 'hermes' ? umaRami() ? 'o agente' : 'o Hermes' : 'a Rami');
function quemHTML(cid) {
  const troca = podeTrocarVoz(cid), com = falaCom(cid);
  return `<div id="hm-quem" class="hm-quem${troca ? '' : ' so-modelo'}" role="group" aria-label="Quem responde e com qual modelo">
    ${VOZES.filter(x => troca || x.v === (umaRami() ? com : 'hermes')).map(x => {
      const p = modelChipParts(x.pref), on = com === x.v;
      return `<div class="hm-quem-ag is-${x.v}${on ? ' on' : ''}">
        ${troca ? `<button type="button" class="hm-quem-nm" data-act="hmcom" data-v="${x.v}" aria-pressed="${on}" aria-label="Falar com ${x.com}">${x.nome}</button>` : ''}
        <button type="button" id="${x.id}" class="hm-quem-md hm-mchip" data-act="hmmodelos" data-quem="${x.pref}" aria-haspopup="dialog" aria-label="${esc(rotuloModelo(x, p))}">${chipModeloBarraHTML(p)}</button>
      </div>`;
    }).join('')}
  </div>`;
}
const rotuloModelo = (x, p) => `Modelo ${x.de}: ${p.mod}${p.esf ? `, esforço ${p.esf}` : ''}`;
// Barra de escrita: botão da permissão (cadeado + nome; no celular, só o cadeado).
function chipPermBarraHTML(p = modelChipParts()) {
  return `${px('lock', 16)}<span class="hm-pc-tx so-pc">${esc(p.permNome)}</span>`;
}
// Maior uso da janela de 5 horas entre os planos (o "40% do plano" da barra e do cabeçalho).
function usoPlanoPct() {
  const v = maiorUso5h(hm.status && hm.status.uso);
  return v == null || !Number.isFinite(Number(v)) ? null : Math.round(Math.max(0, Math.min(100, Number(v))));
}
function chipPlanoBarraHTML() {
  const pct = usoPlanoPct();
  const idade = pct == null ? '' : idadeDoUso(hm.status && hm.status.uso);
  return `<span>${pct == null ? 'Planos' : `${pct}% do plano${idade ? ` (${idade})` : ''}`}</span>${setaDir()}`;
}
function fmtDataSistema(d = new Date()) {
  return `${DIAS_SEM[d.getDay()].replace('.', '')} ${pad(d.getDate())}/${pad(d.getMonth() + 1)} ${pad(d.getHours())}:${pad(d.getMinutes())}`;
}
// Primeira linha do terminal: no PC mostra modelo, esforço e permissão; no celular, o uso do plano.
function linhaSistemaHTML() {
  const p = modelChipParts();
  const pct = usoPlanoPct();
  const data = fmtDataSistema();
  return `<span class="so-pc">KŌBŌ-98 · RAMI.SYS v1.0 · ${esc(data)} · ${esc(p.mod.toUpperCase())}${p.esf ? ` · esforço ${esc(p.esf.toUpperCase())}` : ''} · permissão ${esc(p.permNome.toUpperCase())}</span><span class="so-cel">RAMI.SYS v1.0 · ${esc(data)}${pct == null ? '' : ` · plano ${pct}%`}</span>`;
}

function modelChipInnerHTML(opts = {}) {
  const p = modelChipParts();
  const permTxt = opts.mostrarModo && p.permVisual ? (p.permVisual === 'yolo' ? 'YOLO' : 'Perguntar') : '';
  return `<span class="hm-barra-chip${p.permVisual ? ` is-${p.permVisual}` : ''}">
    ${p.permVisual ? `<span class="hm-chip-perm is-${p.permVisual}" aria-hidden="true">${ecSvg(p.permVisual)}${permTxt ? `<span class="hm-chip-perm-lb">${esc(permTxt)}</span>` : ''}</span>` : ''}
    <span class="hm-chip-mod hm-mchip-lbl">${esc(p.mod)}</span>
    ${p.esf ? `<span class="hm-chip-esf">${esc(p.esf)}</span>` : ''}
    <span class="hm-chip-chev hm-mchip-chev" aria-hidden="true">${hmSvg('down')}</span>
  </span>`;
}

function patchModelChipDOM() {
  const p = modelChipParts();
  const hj = $('#hj-model-chip');
  if (hj) {
    hj.innerHTML = modelChipInnerHTML({ mostrarModo: true });
    hj.setAttribute('aria-label', p.ariaLabel);
  }
  for (const x of VOZES) {
    const chip = $('#' + x.id);
    if (!chip) continue;
    const q = modelChipParts(x.pref);
    chip.innerHTML = chipModeloBarraHTML(q);
    chip.setAttribute('aria-label', rotuloModelo(x, q));
  }
  const perm = $('#hm-perm-chip');
  if (perm) {
    perm.innerHTML = chipPermBarraHTML(p);
    perm.className = `btn hm-pchip is-${p.perm}`;
    perm.setAttribute('aria-label', `Permissão: ${p.permNome}`);
  }
  patchPlanoChipDOM();
  const sis = $('#hm-sysline');
  if (sis) sis.innerHTML = linhaSistemaHTML();
  for (const [id, quem] of [['hm-cfg-rami', 'rami'], ['hm-cfg-modelo', 'claude']]) {
    const cfg = $('#' + id);
    if (cfg) cfg.innerHTML = cfgModeloLinhaHTML(quem);
  }
}

// O uso do plano aparece na barra de escrita (PC) e no cabeçalho rosa (celular).
function patchPlanoChipDOM() {
  const pct = usoPlanoPct();
  const b = $('#hm-plano-chip');
  if (b) b.innerHTML = chipPlanoBarraHTML();
  for (const el of document.querySelectorAll('.hm-cab-pct')) {
    el.hidden = pct == null;
    el.setAttribute('aria-label', pct == null ? 'Uso dos planos' : `Uso dos planos: ${pct}%`);
    const tx = el.querySelector('span');
    if (tx) tx.textContent = pct == null ? '' : `${pct}%`;
  }
  const sis = $('#hm-sysline');
  if (sis) sis.innerHTML = linhaSistemaHTML();
}

export function hmChipModeloRotulo() {
  if (!hm.prefLoaded && !hm.prefLoading) hmLoadPrefs();
  const p = modelChipParts();
  return { html: modelChipInnerHTML({ mostrarModo: true }), ariaLabel: p.ariaLabel, mod: p.mod, esf: p.esf };
}

export function hmAtualizarChipHoje() {
  patchModelChipDOM();
}

function salvarRascunho(cid, texto) {
  const valor = String(texto ?? '');
  hm.draftByConv[cid || '__entrada'] = valor;
  const chave = cid ? 'mv.hermes.rascunho.' + cid : DRAFT_ENT_KEY;
  try {
    if (valor) localStorage.setItem(chave, valor);
    else localStorage.removeItem(chave);
    if (!cid) sessionStorage.removeItem(DRAFT_ENT_KEY);
  } catch { /* mantém em memória se o armazenamento estiver indisponível */ }
}

function lerRascunho(cid) {
  const id = cid || '__entrada';
  if (!Object.hasOwn(hm.draftByConv, id)) {
    try {
      const salvo = localStorage.getItem(cid ? 'mv.hermes.rascunho.' + cid : DRAFT_ENT_KEY);
      if (!cid && salvo == null) salvarRascunho(null, sessionStorage.getItem(DRAFT_ENT_KEY));
      else hm.draftByConv[id] = salvo || '';
    } catch {}
  }
  return hm.draftByConv[id] || '';
}

/** A Rami já respondeu, mas a sessão segue: "1 agente trabalhando", "1 agente espera o seu OK", ou vazio. Quem ocupa a conversa continua sendo só a Rami. */
function agentesNaConversa(c) {
  const a = c?.agentes; if (!a) return '';
  const n = c.precisa ? 1 : a.rodando || a.fila, ag = n === 1 ? '1 agente' : `${n} agentes`;
  return c.precisa ? 'Um agente espera o seu OK' : a.rodando ? ag + ' trabalhando' : ag + ' na fila';
}
/** A marca da conversa nas listas: âmbar, alguém espera o dono; azul cheio, a Rami; contorno, só agentes. */
function marcaConversa(c) {
  if (c.precisa) return '<span class="tag am hm-and">precisa de você</span>';
  if (hm.runs[c.id] || c.trabalhando) return '<span class="tag bl live hm-and">em andamento</span>';
  const t = agentesNaConversa(c), n = c.agentes ? c.agentes.rodando || c.agentes.fila : 0;
  return t ? `<span class="tag hm-and" title="${esc(t)}" aria-label="${esc(t)}">${c.agentes.rodando ? (n === 1 ? '1 agente' : `${n} agentes`) : 'na fila'}</span>` : '';
}

export function hmRascunhoEntrada() { return lerRascunho(null); }
// KŌBŌ 98 · doca da Rami no PC (k98-casca.js): só lê o que já está em memória, sem mudar a conversa aberta.
export function hmDocaResumo(n = 6) {
  const cid = hm.convId || (hm.convs[0] && hm.convs[0].id) || null;
  const conv = cid ? convById(cid) : null;
  const msgs = (cid && Array.isArray(hm.msgsByConv[cid])) ? hm.msgsByConv[cid] : [];
  return {
    convId: cid,
    titulo: conv ? String(conv.titulo || '') : '',
    trabalhando: !!((conv && conv.trabalhando) || (cid && hm.runs[cid])),
    agentes: agentesNaConversa(conv),
    online: hm.status ? hm.status.online !== false : null,
    convs: hm.convs.slice(0, 4).map(c => ({ id: c.id, titulo: String(c.titulo || 'Conversa') })),
    msgs: msgs.filter(m => m && (m.papel === 'dono' || m.papel === 'hermes') && String(m.texto || '').trim()).slice(-n).map(m => ({ papel: m.papel, texto: String(m.texto || '') })),
  };
}
export function hmDocaCarregar() {
  if (!hm.convsLoaded && !hm.convsLoading) hmLoadConvs(true).catch(() => {});
}
export function hmSetRascunhoEntrada(txt) { salvarRascunho(null, txt); }

let hjNavegando = false;

export function hmEnviarDaHoje(texto) {
  const raw = String(texto ?? '');
  if (!raw.trim() || hm.sending || hjNavegando) return;
  hm.convId = null;
  hm.tela = 'entrada';
  hmSetRascunhoEntrada(raw);
  const enviar = () => hmSend(raw, undefined, { daHoje: true });
  if (route() === 'hermes') {
    enviar();
    return;
  }
  hjNavegando = true;
  const btn = $('#hj-send-btn');
  if (btn) btn.disabled = true;
  let fired = false;
  const once = () => {
    if (fired) return;
    fired = true;
    setTimeout(() => {
      hjNavegando = false;
      enviar();
    }, 0);
  };
  addEventListener('hashchange', once, { once: true });
  location.hash = 'hermes';
}

export function hmVozDaHoje() {
  if (hjNavegando) return;
  hm.convId = null;
  hm.tela = 'entrada';
  if (route() !== 'hermes') {
    hjNavegando = true;
    addEventListener('hashchange', () => { hjNavegando = false; }, { once: true });
    location.hash = 'hermes';
  }
  return hmGravar();
}

export function hmAnexarDaHoje() {
  if (hjNavegando) return;
  hm.convId = null;
  hm.tela = 'entrada';
  const abrir = () => hmTriggerAttach();
  if (route() === 'hermes') {
    abrir();
    return;
  }
  hjNavegando = true;
  let fired = false;
  const once = () => {
    if (fired) return;
    fired = true;
    setTimeout(() => {
      hjNavegando = false;
      abrir();
    }, 0);
  };
  addEventListener('hashchange', once, { once: true });
  location.hash = 'hermes';
}

function usoPlanosResumo5h() {
  const uso = hm.status && hm.status.uso;
  const planos = (uso && Array.isArray(uso.planos))
    ? uso.planos.filter(p => p && typeof p === 'object' && !Array.isArray(p))
    : [];
  const pegar5h = p => {
    if (!p || p.erro) return null;
    const j5 = janela5h(p.janelas);
    if (!j5 || !Number.isFinite(Number(j5.usado))) return null;
    return Math.max(0, Math.min(100, Number(j5.usado)));
  };
  const achar = re => planos.find(p => re.test(String(p.nome || p.id || '')) && !/antigravity/i.test(String(p.nome || '')));
  const cl = achar(/^claude/i);
  const gp = achar(/^(chatgpt|gpt|openai|codex)/i);
  const gm = planos.find(p => /^gemini/i.test(String(p.nome || p.id || '')));
  const vals = [pegar5h(cl), pegar5h(gp), pegar5h(gm)];
  const maxPct = maiorUso5h(uso);
  const bars = vals.map(v => {
    const n = v == null ? 0 : Math.max(0, Math.min(10, Math.round(v / 10)));
    return n;
  });
  return { maxPct, bars };
}

// Linha de modelo de MODELO.CFG: nome, nota (só no PC) e a caixa marcada à direita.
function modelRadioRowHTML(m, on, quem) {
  return `<button type="button" class="row hm-row hm-modelo${on ? ' on' : ''}" role="radio" aria-checked="${on ? 'true' : 'false'}" data-act="hmsetpref" data-prov="${quem}" data-field="modelo" data-val="${esc(m.id)}">
    <span class="col grow hm-row-tx">
      <span class="t1">${esc(m.nome)}</span>
      ${m.nota ? `<span class="mut hm-row-nota${m.id === 'padrao' ? ' fica' : ''}">${esc(m.nota)}</span>` : ''}
    </span>
    <span class="chk hm-chk" aria-hidden="true"></span>
  </button>`;
}

// MODELO.CFG: uma aba para a Rami (modelo e raciocínio) e outra para o Hermes (modelo, esforço e permissão), mais o atalho para o
// uso dos planos. O rodapé (Salvo + Concluir) fica na folha.
function modelsBodyHTML() {
  const op = opcoesOk(hm.opcoes) ? hm.opcoes : DEFAULT_OPCOES;
  const quem = hm.modelsQuem === 'rami' && temRami() ? 'rami' : 'claude';
  const cl = (hm.pref && hm.pref[quem]) || DEFAULT_PREF[quem];
  const clMods = modelosDe(quem);
  const clAtual = clMods.find(m => m.id === cl.modelo);
  const clEsfs = clAtual?.raciocinio || op.claude.esforcos;
  const clProv = (clAtual && clAtual.prov) || 'anthropic';
  const visiveis = hm.modelsExpanded
    ? clMods
    : clMods.filter(m => m.principal || m.id === 'padrao' || m.id === cl.modelo);
  const semGrupo = visiveis.filter(m => !m.grupo);
  const grupos = [];
  for (const m of visiveis) {
    if (!m.grupo) continue;
    let g = grupos.find(x => x.nome === m.grupo);
    if (!g) grupos.push(g = { nome: m.grupo, itens: [] });
    g.itens.push(m);
  }
  const validEsfs = clEsfs.filter(e => !e.so || e.so === clProv);
  const guardados = clMods.filter(m => !visiveis.includes(m)).map(m => String(m.nome || m.id).replace(/^Claude\s+/, '')).join(', ');

  return `
    ${temRami() ? `<div class="hm-abas" role="group" aria-label="De quem é o modelo">
      ${VOZES.map(x => `<button type="button" class="chip hm-aba is-${x.v}${quem === x.pref ? ' on' : ''}" data-act="hmmodelosde" data-quem="${x.pref}" aria-pressed="${quem === x.pref}"><span>${umaRami() && x.v === 'hermes' ? 'Agentes' : x.nome}</span><span class="hm-aba-md">${esc(modelChipParts(x.pref).mod)}</span></button>`).join('')}
    </div>` : ''}
    <h3 class="sec" id="hm-ms-claude">Modelo ${quem === 'rami' ? 'da Rami' : umaRami() ? 'dos agentes' : 'do Hermes'}</h3>
    <div class="col hm-modelos" role="radiogroup" aria-labelledby="hm-ms-claude">
      ${grupos.map(g => `<span class="dg mut hm-grp" aria-hidden="true">${esc(g.nome)}</span>
      ${g.itens.map(m => modelRadioRowHTML(m, cl.modelo === m.id, quem)).join('')}`).join('')}
      ${semGrupo.length ? `${grupos.length ? '<span class="dg mut hm-grp" aria-hidden="true">Outros</span>' : ''}${semGrupo.map(m => modelRadioRowHTML(m, cl.modelo === m.id, quem)).join('')}` : ''}
      <button type="button" class="row hm-row hm-mais" data-act="hmmodelosmais" aria-expanded="${hm.modelsExpanded ? 'true' : 'false'}">
        <span class="col grow hm-row-tx">
          <span class="t1">${hm.modelsExpanded ? 'Menos modelos' : 'Mais modelos'}</span>
          ${!hm.modelsExpanded && guardados ? `<span class="mut hm-row-nota">${esc(guardados)}</span>` : ''}
        </span>
        ${hm.modelsExpanded ? setaBaixo() : setaDir()}
      </button>
    </div>

    ${quem === 'rami' ? raciocinioRamiHTML(cl) : `<h3 class="sec" id="hm-ms-esf">Esforço${clProv === 'openai-codex' ? '<span class="mut hm-sec-nota">GPT vai até Muito alto</span>' : ''}</h3>
    <div class="hm-esf-chips" data-n="${validEsfs.length}" role="radiogroup" aria-labelledby="hm-ms-esf">
      ${validEsfs.map(e => {
        const on = cl.esforco === e.id;
        return `<button type="button" class="chip hm-esf-chip${on ? ' on' : ''}" role="radio" aria-checked="${on ? 'true' : 'false'}" data-act="hmsetpref" data-prov="claude" data-field="esforco" data-val="${esc(e.id)}">${esc(e.nome)}</button>`;
      }).join('')}
    </div>

    <section id="hm-models-perm" class="col hm-perm" aria-label="Permissão">
      ${permissaoSecaoHTML()}
    </section>`}

    <div class="hm-planos-nav">${planosNavItemHTML()}</div>`;
}

function raciocinioRamiHTML(pref) {
  const op = raciocinioDaRami(pref.modelo);
  if (!op.length) return '';
  const nota = (op.find(e => e.id === pref.esforco) || op[0]).nota;
  return `<h3 class="sec" id="hm-ms-rac">Raciocínio</h3>
    <div class="hm-esf-chips" data-n="${op.length}" role="radiogroup" aria-labelledby="hm-ms-rac">
      ${op.map(e => `<button type="button" class="chip hm-esf-chip${pref.esforco === e.id ? ' on' : ''}" role="radio" aria-checked="${pref.esforco === e.id}" data-act="hmsetpref" data-prov="rami" data-field="esforco" data-val="${esc(e.id)}">${esc(e.nome)}</button>`).join('')}
    </div>
    ${nota ? `<p class="mut hm-row-nota fica">${esc(nota)}</p>` : ''}`;
}

function patchModelsSheetDOM() {
  const body = $('#hm-models-body');
  if (body) body.innerHTML = modelsBodyHTML();
}

ACOES.hmmodelosde = b => {
  hm.modelsQuem = b.dataset.quem;
  hm.modelsExpanded = false;
  patchModelsSheetDOM();
  $(`.hm-aba[data-quem="${hm.modelsQuem}"]`)?.focus({ preventScroll: true });
};

export function hmToggleMaisModelos() {
  hm.modelsExpanded = !hm.modelsExpanded;
  patchModelsSheetDOM();
}

// "Trabalhos grandes" saiu da interface: a folha tem uma página só. Mantido para o atalho antigo não quebrar.
export function hmSetModelsPage() {
  hm.modelsPage = 'main';
  patchModelsSheetDOM();
}

export function hmIrPlanosDaFolha() {
  // A folha de Modelo também abre pela Hoje: Planos vive na rota da Estela.
  if (route() !== 'hermes') {
    hm.convId = null;
    hm.tela = 'entrada';
    hm.telaPilha = [];
    addEventListener('hashchange', () => setTimeout(() => hmIrTela('planos'), 0), { once: true });
    if (isLayerOpen() || ($('#layer') && $('#layer').innerHTML)) goHash('hermes');
    else location.hash = 'hermes';
    return;
  }
  if (hm.tela === 'planos') { closeLayer(); return; }
  hmIrTela('planos');
}

function flashPrefSaved() {
  const el = $('#hm-pref-saved');
  if (!el) return;
  const pe = el.closest('.hm-models-pe');
  if (!pe) return;
  pe.classList.remove('salvou');
  void pe.offsetWidth;
  pe.classList.add('salvou');
  clearTimeout(hm.prefSavedTimer);
  hm.prefSavedTimer = setTimeout(() => { if (pe.isConnected) pe.classList.remove('salvou'); }, 1200);
}

export async function hmLoadPrefs(force = false) {
  if (hm.prefLoading) return;
  if (hm.prefLoaded && !force) return;
  hm.prefLoading = true;
  const seq = hm.prefSeq, antes = JSON.stringify([hm.pref, hm.opcoes]);
  try {
    const r = await hmReq('GET', '/api/hermes/preferencias');
    // uma escolha feita enquanto a lista carregava vale mais que a resposta antiga
    if (r && r.preferencias && seq === hm.prefSeq) hm.pref = normalizePref(r.preferencias);
    if (r && opcoesOk(r.opcoes)) hm.opcoes = r.opcoes;
    hm.prefLoaded = true;
    if (JSON.stringify([hm.pref, hm.opcoes]) === antes) return;
    saveCachedPref();
    patchModelChipDOM();
    patchModelsSheetDOM();
  } catch {
    // mantém o cache local ou o padrão quando offline
  } finally {
    hm.prefLoading = false;
  }
}

// Linha "Uso dos planos" de MODELO.CFG: barrinha com o maior uso de 5 horas, a porcentagem e a seta para PLANOS.DAT.
function planosNavItemHTML() {
  const pct = usoPlanoPct();
  return `<button type="button" class="row hm-row hm-planos-lk" data-act="hmplanosgo" aria-label="Uso dos planos${pct == null ? '' : `: ${pct}%`}">
    <span class="grow t1">Uso dos planos</span>
    <span class="pbar hm-pbar-mini" aria-hidden="true"><span class="fill${pct != null && pct >= 90 ? ' am' : ''}" style="width:${pct == null ? 0 : pct}%"></span></span>
    <span class="dg hm-planos-pct">${pct == null ? '—' : `${pct}%`}</span>
    ${setaDir()}
  </button>`;
}

// MODELO.CFG abre pelo botão do modelo de cada voz ou pelo da permissão (foco = 'perm' rola até a permissão).
// Sem `quem` (Hoje, doca), abre em quem vai responder.
export function hmOpenModelsSheet(foco = '', quem = '') {
  hm.modelsPage = 'main';
  hm.modelsQuem = foco === 'perm' ? 'claude' : quem || prefDeQuemResponde();
  hm.modelsExpanded = false;
  resetYoloPendente();
  $('#layer').innerHTML = sheet(`
    <div id="hm-models-body" class="hm-mcfg-bd">${modelsBodyHTML()}</div>
    <div class="status hm-models-pe"><span class="sq10 hm-salvo-sq" aria-hidden="true"></span><span class="grow" id="hm-pref-saved" role="status" aria-live="polite">Salvo</span><button type="button" class="btn pri" data-act="close">Concluir</button></div>
  `, 'Modelo, esforço e permissão', 'div', '', 'hm-mcfg', 'MODELO.CFG');
  hmLoadPrefs(true); // sempre: modelo novo na conta aparece aqui
  if (foco === 'perm') requestAnimationFrame(() => {
    const alvo = $('#hm-models-perm');
    if (alvo) try { alvo.scrollIntoView({ block: 'start' }); } catch {}
  });
  // Aberta pela Hoje, a Rami ainda pode não ter lido o uso: busca e atualiza só a linha
  // "Uso dos planos", sem redesenhar a folha (isso perderia a rolagem e o foco).
  hmFetchStatus({ silent: true }).then(() => {
    const nav = $('#hm-models-body .hm-planos-nav');
    if (!nav) return;
    const novo = planosNavItemHTML();
    const tmp = document.createElement('div');
    tmp.innerHTML = novo;
    if (nav.firstElementChild && tmp.firstElementChild && !nav.firstElementChild.isEqualNode(tmp.firstElementChild)) nav.innerHTML = novo;
  }).catch(() => {});
}

export async function hmSetPref(prov, field, val) {
  if (!val) return;
  if (prov === 'papeis') {
    if (field !== 'planejar' && field !== 'revisar') return;
  } else if (!(field === 'modelo' && ['rami', 'claude', 'gemini'].includes(prov)) && !(field === 'esforco' && ['rami', 'claude', 'gemini'].includes(prov))) return;
  if (prov === 'claude') {
    const mods = (opcoesOk(hm.opcoes) ? hm.opcoes : DEFAULT_OPCOES).claude.modelos;
    const id = field === 'modelo' ? val : hm.pref.claude.modelo;
    const m = mods.find(x => x.id === id);
    const gpt = !!(m && m.prov === 'openai-codex');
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

  const prev = { rami: { ...hm.pref.rami }, claude: { ...hm.pref.claude }, gemini: { ...hm.pref.gemini }, papeis: { ...hm.pref.papeis } };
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
  const antes = JSON.stringify(hm.status);
  const estavaSemPlanos = !(hm.status && hm.status.uso && Array.isArray(hm.status.uso.planos) && hm.status.uso.planos.length);
  hm.statusLoading = true;
  if (!opts.silent) hm.statusErr = '';
  if (route() === 'hermes') patchUsoDOM(false, estavaSemPlanos);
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
    const mudou = JSON.stringify(hm.status) !== antes;
    if (route() === 'hermes') patchUsoDOM(mudou, estavaSemPlanos);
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
    body = `<a class="hm-today-link" href="#hermes" aria-label="Planos de IA: ${esc(linhaTxt)}. Abrir Rami">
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
    body = `<a class="hm-today-link" href="#hermes" aria-label="Abrir Rami e ver uso dos planos de IA">
      <p class="meta hm-today-empty">${hm.statusLoading ? 'Verificando uso dos planos…' : 'Ainda sem dados de uso · Abrir Rami'}</p>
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
  return hm.convs.find(c => c.id === id) || hm.trabConvs.find(c => c.id === id) || null;
}

function patchSideDOM() {
  const el = $('#hm-clist');
  if (el) el.innerHTML = convListHTML();
  const rec = $('#hm-rec-section');
  if (rec) rec.innerHTML = recentesHTML();
  const chr = $('#hm-chr');
  if (chr) chr.innerHTML = ramiChrHTML();
}

// Janela RAMI.CHR (lista, PC): só o estado atual da Rami, com a expressão do bichinho e o status que o app já tem.
function ramiChrHTML() {
  const rodando = !!(hm.convId && hm.runs[hm.convId]);
  const st = hm.status;
  let expr = 'neutra', rotulo = 'ONLINE', sub = 'Pronta para a conversa.';
  if (rodando) {
    expr = 'pensando'; rotulo = 'PENSANDO'; sub = 'Pensando na resposta.';
  } else if (hm.statusErr || (st && (st.configurado === false || st.online === false))) {
    expr = 'confusa'; rotulo = 'FORA DO AR'; sub = 'O computador pode estar desligado.';
  } else if (!st) {
    expr = 'dormindo'; rotulo = 'VERIFICANDO'; sub = 'Conferindo a conexão.';
  }
  return `<div class="hm-chr-cena">${rami(expr, 96, '', 'Rami, ' + rotulo.toLowerCase())}</div>
    <p class="hm-chr-nm"><span>RAMI</span> · ${rotulo}</p>
    <p class="hm-chr-sub">${sub}</p>`;
}

function syncWrapState() {
  const wrap = $('.hm-wrap');
  const sub = hm.tela !== 'entrada';
  if (wrap) {
    wrap.dataset.tela = hm.tela;
    wrap.dataset.sub = sub ? '1' : '0';
  }
  const shell = $('#hm-shell');
  if (shell) {
    shell.classList.toggle('open', sub);
    shell.dataset.tela = hm.tela;
  }
  syncChromeInert();
}

function saveHistScroll() {
  const box = $('#hm-clist');
  if (box && (hm.tela === 'historico' || DESKTOP_MQ().matches)) hm.histScroll = box.scrollTop;
}

function restoreHistScroll() {
  const box = $('#hm-clist');
  if (box && hm.histScroll > 0) box.scrollTop = hm.histScroll;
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
let ultimaRolagem = 0;

// A barra lateral e o painel de uso podem mudar o espaço do chat mesmo
// depois do resize da janela. Acompanhe a caixa real, não só a viewport.
let observedBox = null;
const boxObserver = typeof ResizeObserver === 'undefined' ? null : new ResizeObserver(entries => {
  for (const { target } of entries) {
    if (target !== observedBox || !target.isConnected) continue;
    if (target.clientWidth !== lastBoxW) scheduleHmLayoutSync();
    else if (target.clientHeight !== lastBoxH) {
      // Acompanhar a barra antes da pintura, sem deslocar quem lê o histórico.
      if (hm.atBottom) target.scrollTop = target.scrollHeight;
      syncBoxMetrics(target);
      updateScrollBtnDOM();
    }
  }
});

function syncBoxMetrics(box) {
  if (boxObserver && observedBox !== box) {
    boxObserver.disconnect();
    observedBox = box;
    if (box) boxObserver.observe(box);
  }
  ultimaRolagem = box?.scrollTop || 0;
  if (!box) { lastBoxW = 0; lastBoxH = 0; return; }
  lastBoxW = box.clientWidth;
  lastBoxH = box.clientHeight;
}

function syncHmViewportLayout() {
  hmLayoutRaf = 0;
  if (route() !== 'hermes') return;
  ajustarTeclado(hm.atBottom, ultimaRolagem);
  const inp = $('#hm-input');
  if (inp && inp.clientWidth !== Number(inp.dataset.largura)) hmResizeInput(inp);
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

// Ao carregar, retomar ou concluir, não desmontar o campo focado nem a área de rolagem.
function atualizarConversa(wrap, box, html) {
  const molde = document.createElement('template');
  molde.innerHTML = html;
  const novo = molde.content;
  const mensagens = novo.querySelector('#hm-msgs');
  if (!mensagens) { wrap.replaceChildren(novo); return; }
  const anteriores = Array.from(box.children);
  const atuais = Array.from(mensagens.children);
  for (let i = 0; i < atuais.length; i++) {
    if (!anteriores[i]) box.append(atuais[i]);
    else if (!anteriores[i].isEqualNode(atuais[i])) anteriores[i].replaceWith(atuais[i]);
  }
  for (const sobra of anteriores.slice(atuais.length)) sobra.remove();
  const campo = wrap.querySelector('#hm-input');
  const outro = novo.querySelector('#hm-input');
  const trocar = seletor => {
    const alvo = wrap.querySelector(seletor);
    const conteudo = novo.querySelector(seletor);
    if (alvo && conteudo && !alvo.isEqualNode(conteudo)) alvo.replaceWith(conteudo);
  };
  trocar('.hm-chead');
  if (!campo || !outro) { trocar('.hm-foot'); return; }
  if (campo.value !== outro.value) campo.value = outro.value;
  for (const sel of ['#hm-fila-slot', '#hm-modo-slot', '#hm-att-bar', '.hm-barra-acoes']) trocar(sel);
  patchVivoDOM(hm.convId);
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
  const wasNear = sameConv && estaNoFim(prevBox);

  const envio = wrap.querySelector('.hm-msg.me .hm-bubble[data-enviando]');
  const midEnvio = envio?.closest('.hm-msg').dataset.mid;
  if (sameConv && hm.tela === 'conversa') atualizarConversa(wrap, prevBox, chatPaneHTML());
  else wrap.innerHTML = chatPaneHTML();
  if (midEnvio && sameConv) {
    const alvo = wrap.querySelector(`.hm-msg.me[data-mid="${CSS.escape(midEnvio)}"] .hm-bubble`);
    if (alvo && alvo !== envio) alvo.replaceWith(envio);
  }
  syncWrapState();
  const inp = $('#hm-input');
  if (inp) {
    hmResizeInput(inp);
    if (activeId === 'hm-input' && !opts.blur) {
      inp.focus({ preventScroll: true });
      if (selStart != null && selEnd != null) {
        try { inp.setSelectionRange(selStart, selEnd); } catch {}
      }
    }
  }
  if (opts.scroll || wasNear || !sameConv) {
    // Já no lugar certo no mesmo quadro, sem passar pelo topo.
    grudarNoFim();
  } else if (prevTop != null) {
    const newBox = $('#hm-msgs');
    if (newBox) {
      newBox.scrollTop = prevTop;
      hm.atBottom = estaNoFim(newBox);
      syncBoxMetrics(newBox);
    }
    updateScrollBtnDOM();
  }
}

function estaNoFim(box) {
  return box.scrollHeight - box.scrollTop - box.clientHeight <= 2;
}

// Sem laço de reposicionamento: qualquer gesto para cima interrompe o acompanhamento.
function grudarNoFim() {
  const box = $('#hm-msgs');
  if (!box) return;
  box.scrollTop = box.scrollHeight;
  hm.unreadBelow = false;
  hm.atBottom = true;
  syncBoxMetrics(box);
  updateScrollBtnDOM();
}

function scrollMsgsBottom(force) {
  const box = $('#hm-msgs');
  if (!box) return;
  const near = estaNoFim(box);
  if (force || near) {
    grudarNoFim();
  } else {
    updateScrollBtnDOM();
  }
}

function patchLiveBubbleDOM(cid, msg) {
  if (route() !== 'hermes' || hm.convId !== cid) return;
  const el = document.querySelector(`.hm-msg[data-mid="${CSS.escape(msg.id)}"]`);
  if (!el) { patchChatDOM(); return; }
  const box = $('#hm-msgs');
  const near = !box || estaNoFim(box);
  el.classList.toggle('live', !!msg.live);
  if (msg.live) {
    el.setAttribute('aria-live', 'polite');
    el.setAttribute('aria-busy', 'true');
  } else {
    el.removeAttribute('aria-busy');
  }
  const linha = el.querySelector('.hm-linha');
  // Cada bloco é trocado sozinho: o texto que já está na tela não pisca e o detalhe aberto continua aberto.
  if (msg.live && linha) atualizarLinha(linha, msg, mdOptsFor(cid));
  else el.innerHTML = msgBubbleInnerHTML(msg, cid, msg.id === lastBotMsgId(hm.msgsByConv[cid] || []));
  patchVivoDOM(cid);
  if (near) scrollMsgsBottom(true);
  else {
    if (msg.live && msg.texto) hm.unreadBelow = true;
    updateScrollBtnDOM();
  }
}

function preserveCurrentDraft() {
  const inp = $('#hm-input');
  if (!inp) return;
  if (hm.sending && !inp.value) return;
  if (hm.convId) salvarRascunho(hm.convId, inp.value);
  else hmSetRascunhoEntrada(inp.value);
}

// App fechado com uma conversa aberta: volta para ela se a Rami ainda trabalha ou se faz pouco tempo.
const VOLTA_DIRETO = 30 * 60e3;
function retomarConversaAberta() {
  const c = convById(readOpenConv());
  if (!c || hm.convId || hm.openingTargetConv || hm.sending || hm.tela !== 'entrada' || route() !== 'hermes' || temRascunho(null)) return;
  if (c.trabalhando || Date.now() - (c.atualizada || 0) < VOLTA_DIRETO) setTimeout(() => { if (!hm.convId && !hm.sending) hmOpenConv(c.id, true); }, 0);
}

export async function hmLoadConvs(silent) {
  if (hm.convsLoading && hm.convsPromise) return hm.convsPromise;
  hm.convsLoading = true;
  if (!silent) hm.convsErr = '';
  if (route() === 'hermes') patchSideDOM();
  const prevWorking = new Map(hm.convs.filter(c => c && c.trabalhando).map(c => [c.id, c.titulo || '']));
  const primeiraVez = !hm.convsLoaded;
  hm.convsPromise = (async () => {
    try {
      const r = await hmReq('GET', '/api/hermes/conversas');
      const todas = Array.isArray(r.conversas) ? r.conversas : [];
      hm.convs = todas.filter(c => !c.pai);
      hm.trabConvs = todas.filter(c => c.pai);
      hm.convsLoaded = true;
      hm.convsErr = '';
      // aviso interno se uma conversa que estava trabalhando terminou fora da tela atual
      for (const [prevId, prevTitulo] of prevWorking) {
        const cur = convById(prevId);
        if (cur && !cur.trabalhando && !hm.runs[prevId] && (route() !== 'hermes' || hm.convId !== prevId)) {
          notificarConversaConcluida({ convId: prevId, titulo: cur.titulo || prevTitulo });
        }
      }
      if (hm.convId && !convById(hm.convId)) {
        clearPendingAtts();
        hmCloseViewer();
        hm.convId = null;
        if (hm.tela === 'conversa') hm.tela = 'entrada';
        saveOpenConv(null);
      }
      if (primeiraVez) retomarConversaAberta();
    } catch (e) {
      hm.convsErr = e.message || 'Não consegui carregar as conversas.';
    } finally {
      hm.convsLoading = false;
      hm.convsPromise = null;
      if (route() === 'hermes') { patchSideDOM(); if (hm.convId) patchVivoDOM(hm.convId); }
    }
  })();
  return hm.convsPromise;
}

let hmSess = 'hs-' + Date.now().toString(36) + '-' + Math.random().toString(36).slice(2, 7);
function novaHmSess() {
  hmSess = 'hs-' + Date.now().toString(36) + '-' + Math.random().toString(36).slice(2, 7);
}
export function hmEstadoSessaoAtual(st) {
  return !!(st && st.mvBack === 'hermes' && st.hmSess && st.hmSess === hmSess);
}
export function hmTemPilha() {
  return hm.telaPilha.length > 0;
}
export function hmTelaDifereState(st) {
  if (!st || st.mvBack !== 'hermes') return false;
  const stTela = st.hmTela || (hmHasOpenConv() ? 'conversa' : 'entrada');
  if (hm.tela !== stTela) return true;
  if (stTela === 'conversa' && st.hmConv && st.hmConv !== hm.convId) return true;
  return false;
}

function pushTelaHist(tela, extra = {}) {
  const st = { mvBack: 'hermes', hmTela: tela, hmSess, ...extra };
  if (isLayerOpen() || ($('#layer') && $('#layer').innerHTML)) {
    closeLayer(false, true);
  }
  pushHistTela(st, true);
}

export function hmTelaAtual() {
  return hm.tela;
}

export function hmHasSubTela() {
  return hm.tela !== 'entrada';
}

export function hmIrTela(tela, id = null) {
  const valid = ['entrada', 'conversa', 'historico', 'planos'];
  if (!valid.includes(tela)) return;
  if (tela === 'conversa') {
    if (id) hmOpenConv(id);
    return;
  }
  if (tela === 'historico' && DESKTOP_MQ().matches) {
    const q = $('#hm-hist-q');
    if (q) try { q.focus(); } catch {}
    return;
  }
  if (tela === hm.tela) return;
  cancelarVoz();
  if (hm.tela === 'conversa' && hm.convId) preserveCurrentDraft();
  if (hm.tela === 'historico') saveHistScroll();

  if (tela === 'entrada') {
    clearPendingAtts();
    pararLeitura();
    hm.telaPilha = [];
    hm.convId = null;
    hm.tela = 'entrada';
    saveOpenConv(null);
  } else {
    hm.telaPilha.push({ tela: hm.tela, convId: hm.convId });
    hm.tela = tela;
    if (tela === 'historico') hm.convId = null;
    pushTelaHist(tela);
  }

  if (tela === 'planos') hmFetchStatus({ silent: true });

  if (route() === 'hermes') {
    syncWrapState();
    patchSideDOM();
    patchChatDOM({ blur: true });
    if (tela === 'historico') requestAnimationFrame(restoreHistScroll);
  }
}

function applyPopTela(targetSt = null) {
  cancelarVoz();
  if (hm.tela === 'conversa') {
    if (hm.convId) preserveCurrentDraft();
    clearPendingAtts();
    hmCloseViewer();
    hm.unreadBelow = false;
  }
  if (hm.tela === 'historico') saveHistScroll();

  const prev = hm.telaPilha.pop() || null;
  if (targetSt && targetSt.mvBack === 'hermes' && targetSt.hmTela) {
    hm.tela = targetSt.hmTela;
    hm.convId = targetSt.hmTela === 'conversa' ? (targetSt.hmConv || (prev && prev.convId) || null) : null;
  } else if (prev) {
    hm.tela = prev.tela || 'entrada';
    hm.convId = prev.tela === 'conversa' ? (prev.convId || null) : null;
  } else {
    hm.tela = 'entrada';
    hm.convId = null;
  }
  if (hm.tela === 'entrada') {
    hm.telaPilha = [];
    hm.convId = null;
  }
  saveOpenConv(hm.convId);
  if (route() === 'hermes') {
    syncWrapState();
    patchSideDOM();
    patchChatDOM({ blur: hm.tela !== 'conversa', scroll: hm.tela === 'conversa' });
    if (hm.tela === 'historico') requestAnimationFrame(restoreHistScroll);
    if (hm.tela === 'conversa' && hm.convId) {
      const cid = hm.convId;
      hmLoadMessages(cid, { quiet: !!hm.msgsByConv[cid] }).then(() => hmCheckResume(cid));
    }
  }
  // conta ao service worker qual conversa ficou na tela (o aviso dela chega sem som)
  informarTela();
}

export function hmVoltarTela(fromPop = false) {
  if (!fromPop && hmEstadoSessaoAtual(history.state)) {
    try { history.back(); return; } catch {}
  }
  applyPopTela(null);
}

// Aba Rami tocada de dentro dela: volta ao começo. Recua no histórico o que as telas de dentro empilharam,
// para o Voltar do Android não ficar com passos que não fazem nada.
export function hmIrInicio() {
  const n = hm.telaPilha.length;
  if (hm.tela === 'entrada') return;
  if (n && hmEstadoSessaoAtual(history.state)) {
    hm.telaPilha.length = 1;
    history.go(-n);
  } else hmIrTela('entrada');
}

export function hmSyncPopState(st) {
  applyPopTela(st);
}

export async function hmNewConv(opts = {}) {
  if (!opts.pedidoVoz) cancelarVoz();
  const fromEntrada = !!(opts && opts.fromEntrada);
  let entradaDraft = '';
  if (fromEntrada) {
    if (opts.levarRascunho) {
      const inp = $('#hm-input');
      entradaDraft = inp && !hm.convId ? inp.value : hmRascunhoEntrada();
    }
  } else {
    preserveCurrentDraft();
  }
  if (hm.tela === 'historico') saveHistScroll();
  try {
    const c = await hmReq('POST', '/api/hermes/conversas', {});
    if (opts.pedidoVoz && opts.pedidoVoz !== pedidoVoz) return null;
    const item = { id: c.id, titulo: c.titulo || 'Nova conversa', criada: c.criada || Date.now(), atualizada: c.atualizada || Date.now() };
    const prevTela = hm.tela;
    if (!fromEntrada) clearPendingAtts();
    hmCloseViewer();
    hm.convs = [item, ...hm.convs.filter(x => x.id !== item.id)];
    hm.msgsByConv[item.id] = [];
    hm.filesByConv[item.id] = {};
    hm.filesCheckedAt[item.id] = Date.now();
    hm.convId = item.id;
    hm.tela = 'conversa';
    hm.convErr = '';
    hm.unreadBelow = false;
    if (fromEntrada) {
      transferirModoEntrada(item.id);
      if (opts.levarRascunho) {
        const curInp = $('#hm-input');
        const atual = curInp && prevTela === 'entrada' ? curInp.value : entradaDraft;
        if (atual) salvarRascunho(item.id, atual);
        hmSetRascunhoEntrada('');
      }
    } else {
      limparModoEntrada();
    }
    saveOpenConv(item.id);
    buzz(5);
    if (route() === 'hermes') {
      if (prevTela !== 'conversa') {
        hm.telaPilha.push({ tela: prevTela, convId: null });
        pushTelaHist('conversa', { hmConv: item.id });
      } else if (history.state && history.state.mvBack === 'hermes') {
        try { history.replaceState({ ...history.state, hmTela: 'conversa', hmConv: item.id, hmSess }, '', location.href); } catch {}
      }
      syncWrapState();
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
  if (hm.tela === 'historico') saveHistScroll();
  const prevTela = hm.tela;
  const sameConv = hm.convId === id && prevTela === 'conversa';
  if (!sameConv) {
    pararLeitura();
    cancelarVoz();
    clearPendingAtts();
    hmCloseViewer();
    limparModoEntrada();
  }
  hm.convId = id;
  hm.tela = 'conversa';
  hm.convErr = '';
  hm.unreadBelow = false;
  saveOpenConv(id);
  limparAvisosDaTela();
  if (route() === 'hermes') {
    if (prevTela !== 'conversa') {
      hm.telaPilha.push({ tela: prevTela, convId: null });
      pushTelaHist('conversa', { hmConv: id });
    } else if (history.state && history.state.mvBack === 'hermes') {
      try { history.replaceState({ ...history.state, hmTela: 'conversa', hmConv: id, hmSess }, '', location.href); } catch {}
    }
    syncWrapState();
    patchSideDOM();

  }
  await hmLoadMessages(id, sameConv ? { quiet: true } : {});
  await hmCheckResume(id);
  if (!keepOpen && !isMobile() && route() === 'hermes') {
    const inp = $('#hm-input');
    if (inp) inp.focus();
  }
}

export function hmHasOpenConv() {
  return !!hm.convId && hm.tela === 'conversa';
}

export function hmBackToList(pop = false) {
  if (!pop && hmEstadoSessaoAtual(history.state)) {
    try { history.back(); return; } catch {}
  }
  applyPopTela(null);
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
    if (list[i].papel !== 'dono' || list[i].meio) continue;
    if (!alvo || inicioDe(list[i].texto).startsWith(alvo) || alvo.startsWith(inicioDe(list[i].texto))) return list.slice(0, i + 1);
    return list;
  }
  return list;
}

// O histórico até a mensagem que começou a execução ao vivo; o resto é ela que mostra. O que foi dito com a outra voz
// enquanto isso (Rami e Hermes respondem ao mesmo tempo) não é da execução: fica.
const daOutraVoz = (m, com) => !!(com && m.com && m.com !== com);
function antesDaExecucao(list, run) {
  const dela = list.filter(m => !daOutraVoz(m, run.com));
  const antes = new Set(run.interno ? dela.filter(m => !m.em || m.em < run.desde - 500) : semRespostaAtual(dela, run.inicio));
  return list.filter(m => antes.has(m) || daOutraVoz(m, run.com));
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
      ...m,
      id: m.id != null ? String(m.id) : `m-${idx}-${m.em || 0}`,
      papel: m.papel === 'dono' || m.papel === 'sistema' ? m.papel : 'hermes',
      texto: typeof m.texto === 'string' ? m.texto : '',
      ferramentas: Array.isArray(m.ferramentas) ? m.ferramentas : [],
      em: m.em || null,
      custo: m.custo && typeof m.custo.usd === 'number' ? m.custo : null,
    }));
    // preserva a bolha ao vivo caso já exista uma resposta rodando para esta conversa
    if (activeRun && activeRun.msg) list = antesDaExecucao(list, activeRun);
    list = juntarTurnos(list);
    if (activeRun && activeRun.msg) list.push(activeRun.msg);
    hm.msgsByConv[id] = list;
    hm.custoTotal[id] = typeof r.custoTotal === 'number' ? r.custoTotal : 0;
    hm.novidade[id] = r.conversa?.novidade || 0;
    setConvFiles(id, r.arquivos || []);
    for (const t of r.trabalhos || []) trabalhos.set(t.id, t);
    if (r.conversa?.modo) sincronizarModo(id, r.conversa.modo);
    if (r.conversa?.com && !hm.com[id]) hm.com[id] = r.conversa.com;
    if (r.conversa && r.conversa.titulo) {
      const c = convById(id);
      if (c) c.titulo = r.conversa.titulo;
      else {
        const nova = { id, titulo: r.conversa.titulo || 'Nova conversa', criada: Date.now(), atualizada: Date.now() };
        if (r.conversa.pai) hm.trabConvs.unshift({ ...nova, pai: r.conversa.pai }); else hm.convs = [nova, ...hm.convs];
      }
    }
    hm.convErr = '';
  } catch (e) {
    if (e.status === 404) {
      // a conversa sumiu (apagada no computador): tira da lista e volta para ela
      hm.convs = (hm.convs || []).filter(c => c.id !== id);
      delete hm.msgsByConv[id];
      delete hm.filesByConv[id];
      if (hm.convId === id) { clearPendingAtts(); hmCloseViewer(); hm.convId = null; hm.tela = 'entrada'; hm.telaPilha = []; saveOpenConv(null); }
      toast(e.message || 'Esta conversa não existe mais.');
      if (route() === 'hermes') render();
      return;
    }
    if (!opts.quiet) hm.convErr = e.message || 'Não consegui carregar as mensagens desta conversa.';
  } finally {
    hm.convLoading = false;
    if (route() === 'hermes' && hm.convId === id) {
      patchSideDOM();
      patchChatDOM();
    }
    vigiarSubagentes(id);
    vigiarTrabalhos(id);
  }
}

// Trabalhos passados ao Hermes: enquanto algum anda, atualiza os cartões; quando um termina, busca o aviso da Rami.
const trabalhosVivos = cid => (hm.msgsByConv[cid] || []).flatMap(m => m.blocos || []).filter(b => b.t === 'trabalho' && ['', 'fila', 'rodando'].includes(trabalhos.get(b.trab)?.estado || ''));
function vigiarTrabalhos(cid) {
  if (hm.vigiaTrab[cid] || !trabalhosVivos(cid).length) return;
  hm.vigiaTrab[cid] = setTimeout(async () => {
    delete hm.vigiaTrab[cid];
    if (document.hidden || hm.convId !== cid) return; // volta a olhar quando a conversa reabrir
    const antes = trabalhosVivos(cid);
    try {
      const r = await hmReq('GET', '/api/hermes/conversas/' + encodeURIComponent(cid) + '/trabalhos');
      for (const t of r.trabalhos || []) trabalhos.set(t.id, t);
      patchTrabalhosDOM(cid);
      // quem conta é a Rami, com uma mensagem aqui mesmo; com a conversa na tela a notificação chega sem som, então o app vibra
      const fim = antes.map(b => trabalhos.get(b.trab)).filter(t => t && (t.estado === 'pronto' || t.estado === 'falhou'));
      if (fim.length) buzz(fim.some(t => t.estado === 'falhou') ? buzz.erro : buzz.ok);
      if (trabalhosVivos(cid).length < antes.length) await hmCheckResume(cid);
    } catch { /* sem conexão: tenta de novo */ }
    vigiarTrabalhos(cid);
  }, 2500);
}
function patchTrabalhosDOM(cid) {
  if (route() !== 'hermes' || hm.convId !== cid) return;
  for (const b of (hm.msgsByConv[cid] || []).flatMap(m => m.blocos || [])) {
    const el = b.t === 'trabalho' && document.querySelector(`#hm-msgs [data-b="${CSS.escape(b.id)}"]`);
    if (!el) continue;
    const novo = document.createElement('template');
    novo.innerHTML = trabalhoHTML(b, mdOptsFor(cid)).trim();
    const n = novo.content.firstElementChild;
    if (el.desenhoTrab === n.outerHTML) continue;
    n.desenhoTrab = n.outerHTML;
    const foco = el.contains(document.activeElement) ? document.activeElement.dataset.act : null;
    el.replaceWith(n);
    if (foco) n.querySelector(`[data-act="${foco}"]`)?.focus({ preventScroll: true });
  }
}
ACOES.hmtrababrir = b => {
  const id = b.dataset.id;
  // voltar tem de cair na conversa de onde o trabalho saiu
  preserveCurrentDraft();
  hm.telaPilha.push({ tela: 'conversa', convId: hm.convId });
  pushTelaHist('conversa', { hmConv: id });
  hmOpenConv(id, true);
};
ACOES.hmtrabparar = async b => {
  b.disabled = true;
  const cid = hm.convId;
  try {
    await hmReq('POST', '/api/hermes/trabalhos/' + encodeURIComponent(b.dataset.id) + '/parar');
    const t = trabalhos.get(b.dataset.id);
    if (t) Object.assign(t, { estado: 'parado', fim: Date.now(), aprovar: false });
    patchTrabalhosDOM(cid);
  } catch (e) { b.disabled = false; toast(e.message || 'Não consegui parar o trabalho.'); }
};

// Quem responde: a Rami (rápida) ou o Hermes direto. Trabalho aberto pelo cartão é sempre do Hermes.
const umaRami = () => !!(hm.status && hm.status.una);
const temRami = () => !!(hm.status && hm.status.rami);
const falaCom = cid => (!temRami() || hm.trabConvs.some(c => c.id === cid) ? 'hermes' : umaRami() ? 'rami' : hm.com[cid || ''] || 'rami');
// A escolha fica guardada no aparelho por conversa: sem ela, o servidor diz com quem foi a última mensagem (e um anexo,
// que sempre vai ao Hermes, trocaria a voz sozinho ao reabrir o app).
function guardarVoz(cid, v) {
  hm.com[cid || ''] = v;
  try {
    const { [cid || '']: _, ...resto } = lerVozes();
    localStorage.setItem(COM_KEY, JSON.stringify(Object.fromEntries([...Object.entries(resto).slice(-99), [cid || '', v]])));
  } catch { /* sem armazenamento, vale até fechar o app */ }
}
function lerVozes() {
  try {
    const o = JSON.parse(localStorage.getItem(COM_KEY) || '{}');
    return Object.fromEntries(Object.entries(o && typeof o === 'object' ? o : {}).filter(([, v]) => v === 'rami' || v === 'hermes'));
  } catch { return {}; }
}
ACOES.hmcom = b => {
  const cid = hm.convId;
  if (!VOZES.some(x => x.v === b.dataset.v) || falaCom(cid) === b.dataset.v) return;
  guardarVoz(cid, b.dataset.v);
  patchBarraDOM();
  patchModelChipDOM();
  patchVivoDOM(cid);
  buzz(5);
};
function patchBarraDOM() {
  const el = $('.hm-barra-acoes');
  if (!el) return;
  const com = falaCom(hm.convId), quem = $('#hm-quem');
  el.classList.toggle('com-rami', com === 'rami');
  // também na primeira abertura: o status chega depois do desenho e diz que quem responde é a Rami
  if (quem && (quem.classList.contains('so-modelo') === podeTrocarVoz(hm.convId) || !quem.querySelector('.is-' + com))) quem.outerHTML = quemHTML(hm.convId);
  else for (const b of document.querySelectorAll('#hm-quem .hm-quem-nm')) {
    const on = b.dataset.v === com;
    b.setAttribute('aria-pressed', String(on));
    b.parentElement.classList.toggle('on', on);
  }
  const inp = $('#hm-input');
  if (inp) { inp.placeholder = convite(hm.convId); inp.setAttribute('aria-label', inp.placeholder); }
}

// Subagentes continuam depois que a resposta termina, e o fluxo ao vivo já fechou: pergunta ao servidor até todos
// entregarem. O servidor então continua a resposta sozinho, e ela volta a ser acompanhada ao vivo.
const SUB_PRAZO = 3 * 3600e3;
const subsDaConversa = cid => (hm.msgsByConv[cid] || []).flatMap(m => subsAbertos(m.blocos)).filter(b => Date.now() - b.ini < SUB_PRAZO);
function vigiarSubagentes(cid) {
  if (hm.vigias[cid] || hm.runs[cid]) return;
  const lista = hm.msgsByConv[cid] || [];
  const ult = lista[lista.length - 1];
  const entregou = ult?.blocos?.length && ult.blocos[ult.blocos.length - 1].t === 'sub';
  if (!subsDaConversa(cid).length && !entregou) return;
  hm.vigias[cid] = setTimeout(async () => {
    delete hm.vigias[cid];
    if (document.hidden || hm.convId !== cid || hm.runs[cid]) return; // volta a olhar quando a conversa reabrir
    const antes = new Set(subsDaConversa(cid).map(b => b.deleg));
    try {
      const r = await hmReq('GET', '/api/hermes/conversas/' + encodeURIComponent(cid) + '/subagentes');
      if (r.run_id) { await hmLoadMessages(cid, { quiet: true }); hmCheckResume(cid); return; }
      if (antes.size > (r.abertas || []).length) { await hmLoadMessages(cid, { quiet: true }); return; }
      if (!antes.size) return; // já entregue e já continuado (ou o dono parou)
    } catch { /* sem conexão: tenta de novo */ }
    vigiarSubagentes(cid);
  }, 3500);
}

export function hmOpenConvMenu(id) {
  const c = convById(id || hm.convId);
  if (!c) return;
  const filesCount = convFilesList(c.id).length;
  const titulo = c.titulo || 'Nova conversa';
  $('#layer').innerHTML = sheet(`
    <p class="hm-menu-ttl t1">${esc(titulo)}</p>
    <div class="col hm-menu">
      <button type="button" class="mi" data-act="hmrename" data-id="${esc(c.id)}">${px('note', 16)}<span>Renomear</span></button>
      <button type="button" class="mi" data-act="hmfiles">${px('disk', 16)}<span>Arquivos da conversa</span>${filesCount ? `<span class="tag hm-menu-cnt">${filesCount}</span>` : ''}</button>
      <button type="button" class="mi hm-mi-apagar" data-act="hmdel" data-id="${esc(c.id)}">${px('trash', 16)}<span>Apagar conversa</span></button>
    </div>
    ${hm.custoTotal[c.id] ? `<p class="meta hm-custo-total">Esta conversa custaria ${esc(fmtCusto(hm.custoTotal[c.id]).replace('≈ ', '~'))} pela API. É referência: o que respondeu pelo plano não é cobrado; o que respondeu pela PagoPorUso sai do seu crédito.</p>` : ''}
    <details class="es-segredo">
      <summary><span class="es-segredo-ic" aria-hidden="true">${marca(16)}</span><span class="es-segredo-nm">Rami</span><span class="es-segredo-chev" aria-hidden="true">${setaBaixo()}</span></summary>
      <div class="es-segredo-body">
        <img class="es-segredo-img" src="${estelaAvatar}" width="120" height="120" alt="Retrato da Rami" loading="lazy" decoding="async">
      </div>
    </details>
  `, 'Opções da conversa', 'div', '', 'ctx hm-conv-menu', 'CONVERSA.MNU');
  ancorarMenuConversa(c.id);
}

// No PC o menu abre colado na linha da conversa (CONVERSAS.LOG), como um menu de contexto; no celular é a folha de sempre.
function ancorarMenuConversa(id) {
  if (!matchMedia('(min-width:761px)').matches) return;
  const dlg = document.querySelector('#layer .dlg.hm-conv-menu');
  const botao = [...document.querySelectorAll('.hm-hist-opcoes')].find(b => b.dataset.id === id && b.getClientRects().length);
  if (!dlg || !botao) return;
  const r = botao.getBoundingClientRect();
  dlg.classList.add('ancorado');
  const alt = dlg.offsetHeight || 0;
  const cabeEmbaixo = r.bottom + 2 + alt <= innerHeight - 56;
  dlg.style.top = Math.max(8, Math.round(cabeEmbaixo ? r.bottom + 2 : r.top - alt - 2)) + 'px';
  dlg.style.right = Math.max(8, Math.round(innerWidth - r.right)) + 'px';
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
    salvarRascunho(id, '');
    mudarVozes(id, () => []);
    delete hm.draftByConv[id];
    delete hm.filesByConv[id];
    delete hm.filesCheckedAt[id];
    if (hm.convId === id) {
      clearPendingAtts();
      hmCloseViewer();
      const inp = $('#hm-input');
      if (inp) inp.value = '';
      hm.convId = null;
      saveOpenConv(null);
      if (hm.tela === 'conversa') {
        hmVoltarTela(false);
        toast('Conversa apagada');
        return;
      }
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
  // a notícia de um agente não saiu: o servidor tenta de novo ou escreve no lugar dela. Não é erro do dono, nem há o que repetir
  if (botMsg.noticia && (opts.erro || opts.aviso) && !textoDosBlocos(botMsg.blocos).trim()) opts = { recarregar: true };
  const run = hm.runs[cid];
  const finishedRunId = run ? run.runId : '';
  const eraVoz = !!hm.vozEnviada[finishedRunId];
  delete hm.vozEnviada[finishedRunId];
  const desde = run ? run.desde : Date.now();
  closeRun(cid, true);
  botMsg.live = false;
  for (const a of botMsg.approvals) if (a.estado === 'pendente') a.estado = 'fechado';

  botMsg.reconectando = false;
  if (opts.output && !botMsg.texto.trim()) { botMsg.texto = opts.output; botMsg.blocos.push({ t: 'texto', texto: opts.output }); }
  for (const b of botMsg.blocos) if (b.t === 'etapa' && !b.fim) b.fim = Date.now();
  if (opts.erro) botMsg.erro = opts.erro;
  if (opts.aviso) botMsg.aviso = opts.aviso;
  if (opts.podeRepetir) botMsg.podeRepetir = true;
  const cv = convById(cid);
  if (cv) cv.trabalhando = false;
  if ((opts.completed || opts.erro) && (route() !== 'hermes' || hm.convId !== cid)) {
    notificarConversaConcluida({ convId: cid, runId: finishedRunId, titulo: (cv && cv.titulo) || '', erro: !!opts.erro });
  }
  if (route() === 'hermes') { patchSideDOM(); if (hm.convId === cid) patchChatDOM(); }
  if (!(opts.completed || opts.recarregar)) setTimeout(() => hmCheckResume(cid), 800);
  if (opts.completed || opts.recarregar) {
    hmLoadFiles(cid, true);
    // a tela fica igual ao que o Hermes gravou (sem sobras da transmissão ao vivo)
    (async () => {
      await hmLoadMessages(cid, { quiet: true });
      const list = hm.msgsByConv[cid] || [];
      const last = [...list].reverse().find(m => m.papel === 'hermes' && !daOutraVoz(m, botMsg.com)) || botMsg;
      if (opts.completed) hmAfterCompleted(cid, desde, last);
      // a próxima da fila já começou no Hermes: passa a acompanhar
      hmCheckResume(cid);
      if (opts.completed && eraVoz) {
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
function hmConnectRun(cid, runId, desde, botMsg, inicio, interno = false) {
  const atual = hm.runs[cid];
  if (atual && atual.runId === runId && !atual.fechado) return; // já acompanhando esta resposta
  closeRun(cid, false);
  const run = { runId, com: runId.startsWith('run_rami_') ? 'rami' : 'hermes', es: null, desde, inicio: inicio || '', interno, msg: botMsg, stopping: false, lastId: null, tentativas: 0, timer: null, fechado: false };
  hm.runs[cid] = run;
  const vivo = () => hm.runs[cid] === run && !run.fechado;
  const marcarReconectando = on => {
    if (botMsg.reconectando === on) return;
    botMsg.reconectando = on;
    patchLiveBubbleDOM(cid, botMsg);
  };

  const handle = (rawEv, forcedName, deNovo) => {
    if (!vivo()) return;
    if (!rawEv || !rawEv.data) return;
    if (rawEv.lastEventId) {
      const n = Number(rawEv.lastEventId);
      if (Number.isFinite(n)) {
        if (!deNovo && run.lastId != null && n <= run.lastId) return; // evento repetido numa reconexão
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

    if (['message.delta', 'message.interim', 'reasoning.available', 'tool.started', 'tool.completed', 'tool.failed'].includes(ev)) {
      const mudou = aplicarEvento(botMsg.blocos, ev, d);
      if (ev.startsWith('tool.')) {
        const tool = String(d.tool || d.name || '').trim();
        if (tool && !botMsg.ferramentas.includes(tool)) botMsg.ferramentas.push(tool);
        if (ev !== 'tool.started' && hm.vozEnviada[runId]) hmLoadFiles(cid);
        detalhar(400);
      }
      if (!mudou) return;
      botMsg.texto = textoDosBlocos(botMsg.blocos);
      // o texto chega aos pedaços: no máximo um desenho por quadro
      if (ev !== 'message.delta') patchLiveBubbleDOM(cid, botMsg);
      else if (!run.quadro) run.quadro = requestAnimationFrame(() => {
        run.quadro = 0;
        if (vivo()) patchLiveBubbleDOM(cid, botMsg);
      });
      return;
    }
    if (['approval.resolved', 'approval.expired', 'approval.responded'].includes(ev)) {
      const id = String(d.request_id ?? d.prompt_id ?? d.id ?? '');
      const pedido = botMsg.approvals.find(a => a.id === id && a.estado === 'pendente');
      if (pedido) {
        pedido.estado = d.choice === 'deny' ? 'negado' : d.choice ? 'aprovado' : 'fechado';
        patchLiveBubbleDOM(cid, botMsg);
      }
      return;
    }
    if (ev === 'approval.request') {
      const id = String(d.request_id ?? d.prompt_id ?? d.id ?? ('req-' + botMsg.approvals.length));
      novoPedido(cid, botMsg, runId, { id, comando: d.command || d.cmd, motivo: d.description || d.desc });
      return;
    }
    if (ev === 'run.completed') {
      finishRun(cid, botMsg, { completed: true, output: typeof d.output === 'string' ? d.output : '' });
      return;
    }
    if (ev === 'run.failed') {
      // a Rami falhou antes de dizer algo: o Hermes assume
      if (run.com === 'rami' && !interno && !textoDosBlocos(botMsg.blocos)) {
        run.stopping = true;
        repassar(cid, run).then(ok => { if (!ok && vivo()) { run.com = 'hermes'; run.stopping = false; handle(rawEv, forcedName, true); } });
        return;
      }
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

  // Resultado das ferramentas, lista de tarefas, subagentes e raciocínio não vêm no fluxo: o Hermes grava no histórico.
  // Uma busca por rajada de eventos, nunca duas ao mesmo tempo.
  let buscaT = null, buscando = false;
  const detalhar = atraso => {
    if (buscaT || !vivo()) return;
    buscaT = setTimeout(async () => {
      buscaT = null;
      if (!vivo()) return;
      if (buscando) { detalhar(600); return; }
      buscando = true;
      try {
        const r = await hmReq('GET', '/api/hermes/execucoes/' + encodeURIComponent(runId) + '/passos');
        if (!vivo()) return;
        const gravados = (r.mensagens || []).reduce((b, m) => blocosDeMensagem(b, m), []);
        botMsg.blocos = fundir(gravados, botMsg.blocos);
        botMsg.texto = textoDosBlocos(botMsg.blocos);
        patchLiveBubbleDOM(cid, botMsg);
      } catch { /* o detalhe chega na próxima etapa ou no fim */ }
      finally { buscando = false; }
    }, atraso);
  };
  run.detalhar = detalhar;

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
    for (const name of ['message.delta', 'message.interim', 'reasoning.available', 'tool.started', 'tool.completed', 'tool.failed', 'approval.request', 'approval.resolved', 'approval.expired', 'approval.responded', 'run.completed', 'run.failed', 'run.cancelled', 'run.interrupted']) {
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
  if (run.com === 'rami' && !interno) repassarSeDemorar(cid, run);
  // reaberto no meio: o que já aconteceu vem do histórico, mesmo que o fluxo não repita desde o começo
  if (Date.now() - desde > 3000) detalhar(0);
}

// A Rami tem 15 segundos para dizer a primeira palavra; depois disso a mensagem vai ao Hermes.
const PRAZO_RAMI = 15e3;
function repassarSeDemorar(cid, run) {
  setTimeout(() => { if (hm.runs[cid] === run && !run.fechado && !run.msg.blocos.length && !run.stopping) repassar(cid, run); }, Math.max(0, PRAZO_RAMI - (Date.now() - run.desde)));
}
async function repassar(cid, run) {
  try {
    const r = await hmReq('POST', '/api/hermes/execucoes/' + encodeURIComponent(run.runId) + '/repassar');
    if (hm.runs[cid] !== run) return true;
    const botMsg = novaBolhaAoVivo(r.run_id);
    botMsg.desde = run.desde;
    hm.msgsByConv[cid] = [...(hm.msgsByConv[cid] || []).filter(m => m !== run.msg), botMsg];
    setStoredRun(cid, r.run_id, run.desde, run.inicio);
    hmConnectRun(cid, r.run_id, Date.now(), botMsg, run.inicio);
    if (route() === 'hermes' && hm.convId === cid) patchChatDOM();
    toast('A Rami não respondeu. Mandei para o Hermes.');
    return true;
  } catch { return false; } // já respondida, ou sem conexão: segue como estava
}

function novoPedido(cid, botMsg, runId, { id, comando, motivo }) {
  if (botMsg.approvals.some(a => a.id === id)) return;
  const pedido = { t: 'aprovar', id, run_id: runId, comando: String(comando || ''), motivo: String(motivo || ''), estado: 'pendente', busy: false, err: '' };
  botMsg.approvals.push(pedido);
  botMsg.blocos.push(pedido);
  buzz(10);
  patchLiveBubbleDOM(cid, botMsg);
  if (hm.convId === cid && route() === 'hermes') scrollMsgsBottom(true);
}

// Pergunta ao servidor o que está rodando e o que está na fila nesta conversa. Funciona depois de fechar e abrir
// o app (o estado fica no servidor), e também é chamada quando uma resposta termina, para seguir com a próxima.
async function hmCheckResume(cid) {
  if (!cid || hm.resuming[cid]) return;
  hm.resuming[cid] = true;
  try {
    const r = await hmReq('GET', '/api/hermes/conversas/' + encodeURIComponent(cid) + '/execucoes');
    const lista = Array.isArray(r.execucoes) ? r.execucoes : [];
    const andando = lista.filter(x => x.status !== 'queued');
    const ativa = andando.find(x => x.run_id === hm.runs[cid]?.runId) || andando[0];
    const paralela = x => x.status !== 'queued' && vozDaExecucao(x.run_id) !== vozDaExecucao(ativa.run_id);
    const locais = hm.fila[cid] || [];
    hm.fila[cid] = lista.filter(x => x !== ativa && (x.status === 'queued' || paralela(x)) && !x.interno).map(x => {
      const l = locais.find(y => y.run_id === x.run_id);
      return { run_id: x.run_id, texto: (l && l.texto) || x.texto, criado: x.criado, cancelando: !!(l && l.cancelando), modo: x.modo ?? l?.modo };
    });
    for (const x of hm.fila[cid]) vigiarOutraVoz(cid, x.run_id);
    const c = convById(cid);
    if (c) { c.trabalhando = !!ativa || !!hm.runs[cid]; c.fila = hm.fila[cid].length; c.agentes = r.agentes; c.precisa = r.precisa; patchVivoDOM(cid); }
    const novaAtiva = ativa && hm.runs[cid]?.runId !== ativa.run_id;
    if (novaAtiva) {
      const localItem = locais.find(y => y.run_id === ativa.run_id) || {};
      const textoLocal = localItem.texto || '';
      const textoDono = textoLocal || ativa.texto || '';
      const botMsg = novaBolhaAoVivo(ativa.run_id);
      if ((ativa.modo ?? localItem.modo) === 'yolo') {
        botMsg.modo = 'yolo';
        marcarRunModo(cid, ativa.run_id, 'yolo');
      }
      botMsg.desde = ativa.criado || Date.now();
      const interno = !!ativa.interno;
      botMsg.noticia = !!ativa.noticia;
      let msgs = (hm.msgsByConv[cid] || []).filter(m => !m.live);
      if (!interno) msgs = antesDaExecucao(msgs, { com: botMsg.com, inicio: textoDono });
      // a mensagem que estava na fila ainda pode não estar no histórico do Hermes: mostra até ele gravar
      const ultDono = [...msgs].reverse().find(m => m.papel === 'dono' && !daOutraVoz(m, botMsg.com));
      const alvo = inicioDe(textoDono);
      if (textoDono && !(ultDono && (inicioDe(ultDono.texto).startsWith(alvo) || alvo.startsWith(inicioDe(ultDono.texto)))) ) {
        msgs = [...msgs, { id: 'u-' + ativa.run_id, papel: 'dono', com: botMsg.com, texto: textoDono, ferramentas: [], em: ativa.criado || Date.now() }];
      }
      hm.msgsByConv[cid] = [...msgs, botMsg];
      hmConnectRun(cid, ativa.run_id, ativa.criado || Date.now(), botMsg, textoDono, interno);
    }
    // chegou mensagem que esta tela não acompanhou (a Rami contando o fim de um agente, outro aparelho): lê de novo
    if (!ativa && !hm.runs[cid] && (r.novidade || 0) > (hm.novidade[cid] || 0) && hm.msgsByConv[cid]) await hmLoadMessages(cid, { quiet: true });
    // pedido de aprovação feito enquanto o app estava fechado
    if (ativa?.status === 'waiting_for_approval') atualizarPedidos(cid, hm.runs[cid]);
    if (route() === 'hermes') {
      patchSideDOM();
      if (hm.convId === cid && (novaAtiva || locais.length || hm.fila[cid].length)) patchChatDOM();
    }
  } catch {
    // sem conexão: tenta de novo quando o app voltar a ficar visível
  } finally {
    delete hm.resuming[cid];
  }
}

// Mensagem para a voz que está livre enquanto a outra trabalha: responde na hora, mas a tela só acompanha uma execução
// ao vivo. Esta fica na faixa até terminar e então entra na conversa, sem mexer na que está ao vivo.
const outraVozLivre = (cid, runId) => !!hm.runs[cid] && vozDaExecucao(runId) !== hm.runs[cid].msg.com;
function vigiarOutraVoz(cid, runId) {
  if (hm.vigiasVoz.has(runId) || !outraVozLivre(cid, runId)) return;
  hm.vigiasVoz.add(runId);
  const naFaixa = () => (hm.fila[cid] || []).some(x => x.run_id === runId);
  const olhar = async () => {
    // saiu da faixa, ou a outra terminou e hmCheckResume assume daqui
    if (!naFaixa() || !outraVozLivre(cid, runId)) { hm.vigiasVoz.delete(runId); return; }
    if (!document.hidden && hm.convId === cid) try {
      const s = await hmReq('GET', '/api/hermes/execucoes/' + encodeURIComponent(runId));
      if (/^(completed|failed|cancell?ed|interrupted|expired|error)$/i.test(s.status || '')) {
        hm.vigiasVoz.delete(runId);
        if (!naFaixa()) return;
        await hmLoadMessages(cid, { quiet: true });
        hm.fila[cid] = (hm.fila[cid] || []).filter(x => x.run_id !== runId);
        if (/^failed$/i.test(s.status)) toast('A resposta falhou. Mande de novo.');
        if (route() === 'hermes' && hm.convId === cid) { patchFilaDOM(); scrollMsgsBottom(); }
        return;
      }
    } catch { /* sem conexão: tenta de novo */ }
    setTimeout(olhar, 1500);
  };
  setTimeout(olhar, 1000);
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
      if (t) salvarRascunho(cid, t);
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
    <div class="hm-fila-h">${fila.every(x => outraVozLivre(cid, x.run_id)) ? `${vozDaExecucao(fila[0].run_id) === 'rami' ? 'A Rami' : 'O Hermes'} está respondendo` : fila.length === 1 ? 'Na fila' : `Na fila · ${fila.length}`}</div>
    ${fila.map((x, i) => {
      const anexos = (String(x.texto).match(/\[\[arquivo:arq_[a-z0-9]{20}\]\]/g) || []).length;
      const t = String(x.texto || '').replace(/\[\[arquivo:arq_[a-z0-9]{20}\]\]/g, '').replace(/\s+/g, ' ').trim();
      const rot = t || (anexos ? (anexos === 1 ? 'Anexo ou mensagem de voz' : `${anexos} anexos`) : 'Mensagem');
      return `<div class="hm-fila-i${x.cancelando ? ' off' : ''}" role="listitem">
        <span class="hm-fila-n" aria-hidden="true">${i + 1}</span>
        <span class="hm-fila-t" title="${esc(rot)}">${esc(rot)}${t && anexos ? ` <span class="meta">+ ${anexos} anexo${anexos > 1 ? 's' : ''}</span>` : ''}</span>
        <button type="button" class="hm-fila-x" data-act="hmfilax" data-run="${esc(x.run_id)}" aria-label="Tirar da fila"${x.cancelando ? ' disabled' : ''}>${px('x', 16)}</button>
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

// Faixa fixa acima da caixa de mensagem: o que está rodando, há quanto tempo e o botão de parar, sempre à vista.
function vivoHTML(cid) {
  const run = cid && hm.runs[cid];
  const subs = cid ? subsDaConversa(cid) : [];
  if (!run && !subs.length) { // só agentes: a caixa de escrever continua livre
    const c = cid && convById(cid), t = agentesNaConversa(c);
    return t ? `<div class="hm-vivo so-agentes${c.precisa ? ' espera' : ''}">${px('bolt', 16)}<span class="hm-vivo-tx"><span class="hm-vivo-ag" role="status">${esc(t)}</span></span></div>` : '';
  }
  const m = run?.msg;
  const espera = !!m?.approvals.some(a => a.estado === 'pendente');
  const agora = !run ? (subs.length === 1 ? 'Um subagente trabalhando' : `${subs.length} subagentes trabalhando`)
    : run.stopping ? 'Parando' : m.reconectando ? 'Reconectando' : espera ? 'Esperando você aprovar'
    : hm.vozEnviada[run.runId] && !m.blocos.length ? 'Ouvindo o áudio' : fazendoAgora(m.blocos);
  const desde = run ? Number(m.desde) || Date.now() : Math.min(...subs.map(b => b.ini));
  const quando = run && !run.stopping && run.com === falaCom(cid) && temRascunho(cid) ? `<div class="hm-quando" role="group" aria-label="Quando enviar">
      <span class="hm-quando-r">Enviar</span>
      ${[['agora', 'Agora', `Orienta o que ${run.com === 'rami' ? 'a Rami' : 'o Hermes'} está fazendo`], ['depois', 'Na fila', 'Espera esta resposta terminar']].map(([v, r, dica]) => `<button type="button" class="btn${envioNoMeio() === v ? ' on' : ''}" data-act="hmquando" data-v="${v}" aria-pressed="${envioNoMeio() === v}" title="${dica}">${r}</button>`).join('')}
    </div>` : '';
  return `<div class="hm-vivo${espera ? ' espera' : ''}">
    ${rami(espera ? 'neutra' : 'pensando', 32, 'hm-vivo-rami')}
    <span class="hm-vivo-tx"><span class="hm-vivo-ag" role="status">${esc(agora)}</span>${m?.modo === 'yolo' ? ' <span class="ec-live-yolo">YOLO</span>' : ''}</span>
    <span class="hm-vivo-t" data-hm-desde="${desde}">${fmtDur(Date.now() - desde)}</span>
    ${run ? `<button type="button" class="btn hm-vivo-parar" data-act="hmstop" data-run="${esc(run.runId)}"${run.stopping ? ' disabled' : ''}>${run.stopping ? 'Parando' : 'Parar'}</button>` : ''}
  </div>${quando}`;
}
const temRascunho = cid => !!($('#hm-input')?.value ?? (cid ? hm.draftByConv[cid] : hmRascunhoEntrada()) ?? '').trim();
const envioNoMeio = () => { try { return localStorage.getItem('mv.hermes.noMeio') === 'depois' ? 'depois' : 'agora'; } catch { return 'agora'; } };
ACOES.hmquando = b => { try { localStorage.setItem('mv.hermes.noMeio', b.dataset.v); } catch {} patchVivoDOM(hm.convId); $('#hm-input')?.focus(); };
function patchVivoDOM(cid) {
  const el = $('#hm-vivo-slot');
  if (!el || cid !== hm.convId) return;
  const novo = document.createElement('template');
  novo.innerHTML = vivoHTML(cid);
  const velho = el.firstElementChild, faixa = novo.content.firstElementChild;
  // só o texto muda a cada etapa: trocar a faixa inteira roubaria o foco do botão de parar
  if (velho && faixa && velho.className === faixa.className && el.children.length === novo.content.children.length && el.children.length === 1
    && velho.querySelector('.hm-vivo-parar')?.outerHTML === faixa.querySelector('.hm-vivo-parar')?.outerHTML) {
    const a = velho.querySelector('.hm-vivo-tx'), b = faixa.querySelector('.hm-vivo-tx');
    if (a.innerHTML !== b.innerHTML) a.innerHTML = b.innerHTML;
    const t = velho.querySelector('.hm-vivo-t'); if (t) t.dataset.hmDesde = faixa.querySelector('.hm-vivo-t').dataset.hmDesde;
    return;
  }
  el.replaceChildren(novo.content);
}

// Sem a Rami não há duas vozes: a resposta fica sem dono e sai como sempre saiu.
const vozDaExecucao = runId => (String(runId).startsWith('run_rami_') ? 'rami' : temRami() ? 'hermes' : undefined);
function novaBolhaAoVivo(runId) {
  return {
    id: 'run-' + runId,
    papel: 'hermes',
    com: vozDaExecucao(runId),
    texto: '',
    ferramentas: [],
    em: Date.now(),
    live: true,

    approvals: [],
    mudancas: [],
    erro: '',
    aviso: '',
    reconectando: false,
    blocos: [],
    passos: [],
    desde: Date.now(),
  };
}

/* ---------- voz ---------- */
function atualizarBotoesOuvir() {
  document.querySelectorAll('.hm-ouvir[data-act="hmouvir"]').forEach(b => {
    const on = lendo(b.dataset.mid);
    b.classList.toggle('on', on);
    b.textContent = on ? 'parar' : 'ouvir';
    b.setAttribute('aria-label', on ? 'Parar leitura' : 'Ouvir resposta');
    b.title = on ? 'Parar leitura' : 'Ouvir resposta';
  });
}

export function hmOuvir(mid) {
  pararAudioAtual();
  const list = (hm.convId && hm.msgsByConv[hm.convId]) || [];
  const msg = list.find(m => String(m.id) === String(mid));
  if (!msg) return;
  if ($('#layer')?.querySelector('.hm-msg-menu')) closeLayer();
  lerTexto(msg.id, msg.texto, atualizarBotoesOuvir);
}

let pedidoVoz = null;
function cancelarVoz() {
  pedidoVoz = null;
  pararGravacao(true);
}

export async function hmGravar() {
  if (gravando() || pedidoVoz || document.hidden) return;
  const pedido = pedidoVoz = {};
  try {
    if (!hm.convId) {
      const created = await hmNewConv({ fromEntrada: true, levarRascunho: true, pedidoVoz: pedido });
      if (!created || pedidoVoz !== pedido) return;
    }
    const cid = hm.convId;
    if (route() !== 'hermes' || hm.tela !== 'conversa') return;
    await iniciarGravacao((file, dur) => { if (file) hmGuardarVoz(cid, file, dur); }, () => {
      if (route() === 'hermes' && hm.convId === cid && hm.tela === 'conversa') patchChatDOM();
    });
  } finally {
    if (pedidoVoz === pedido) pedidoVoz = null;
  }
}
export function hmGravEnviar() { pararGravacao(false); }
export function hmGravCancelar() { cancelarVoz(); }

// O áudio fica na barra de escrita, como anexo: só vai quando o dono tocar em Enviar.
async function hmGuardarVoz(cid, file, dur) {
  if (hm.convId === cid) await hmAddFiles([file], { dur });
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
  const raw = overrideText != null ? String(overrideText) : (inp ? inp.value : (cid ? (hm.draftByConv[cid] || '') : hmRascunhoEntrada()));
  const texto = raw.trim();
  const daEntrada = !cid;
  if (texto.length > 100_000) { toast('A mensagem ultrapassa 100 mil caracteres.'); return; }
  const uploading = overrideText == null && hm.pendingAtts.some(a => a.status === 'prep' || a.status === 'up');
  if (uploading) {
    toast('Aguarde os anexos terminarem de enviar.');
    return;
  }
  const readyAtts = overrideText == null ? hm.pendingAtts.filter(a => a.status === 'ready' && a.fileId) : [];
  const extraIds = Array.isArray(overrideAnexos) ? overrideAnexos : [];
  const vozes = readyAtts.filter(a => a.voz);
  if (!texto && !readyAtts.length && !extraIds.length) return;

  if (getModoConversa(cid) === 'manual' && !(opts && opts.confirmadoManual)) {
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
  const origemEnvio = inp?.getBoundingClientRect();
  if (opts && typeof opts.onConfirmed === 'function') opts.onConfirmed();

  hm.sending = true;
  updateSendBtnState();
  try {
    if (!cid) {
      // Só descartar o texto da Hoje/Entrada depois do aceite do envio.
      if (texto) hmSetRascunhoEntrada(raw);
      const created = await hmNewConv({ fromEntrada: true });
      if (!created) {
        if (texto && hmRascunhoEntrada() === raw) {
          hmSetRascunhoEntrada(raw);
          const curInp = $('#hm-input');
          if ((overrideText == null || (opts && opts.daHoje)) && curInp && hm.tela === 'entrada' && !hm.convId) {
            curInp.value = raw;
            hmResizeInput(curInp);
          }
        }
        return;
      }
      cid = created.id;
      if (hm.com['']) { guardarVoz(cid, hm.com['']); guardarVoz(null, ''); delete hm.com['']; }
    }
    const modoEnvio = prepararModoParaEnvio(cid);
    if (modoEnvio.modo === 'yolo') consumirYoloConversa(cid);
    // com uma resposta em andamento, a mensagem vai para a fila do Hermes (ele responde quando terminar a atual)
    const ocupado = !!hm.runs[cid] || (hm.fila[cid] || []).length > 0;
    const desde = Date.now();
    const andando = hm.runs[cid];
    const para = (readyAtts.length || extraIds.length) && !umaRami() ? 'hermes' : falaCom(cid);
    if (andando && !andando.stopping && andando.com === para && texto && !readyAtts.length && !extraIds.length && envioNoMeio() === 'agora') {
      try {
        await hmReq('POST', '/api/hermes/execucoes/' + encodeURIComponent(andando.runId) + '/orientar', { texto });
        andando.msg.blocos.push({ t: 'voce', texto });
        if (overrideText == null || lerRascunho(cid) === raw) { salvarRascunho(cid, ''); if (inp) { inp.value = ''; hmResizeInput(inp); } }
        patchLiveBubbleDOM(cid, andando.msg);
        if (hm.convId === cid) scrollMsgsBottom(true);
        buzz(5);
        return;
      } catch (e) {
        if (e.code !== 'nao_orientavel') { toast(e.message || 'Não consegui enviar a mensagem.'); return; }
        // terminou nesse instante: segue como mensagem normal, na fila
      }
    }
    // Repetir uma mensagem anterior não deve consumir outro rascunho.
    if (overrideText == null || daEntrada || lerRascunho(cid) === raw) {
      hm.draftByConv[cid] = '';
      if (inp) { inp.value = ''; hmResizeInput(inp); }
    }

    const readyIds = [...extraIds, ...readyAtts.map(a => a.fileId)];
    for (const a of readyAtts) {
      if (a.meta) addConvFile(cid, a.meta);
    }
    // tira os chips prontos da barra (mantém previewUrl caso precise restaurar se o envio falhar)
    const sentSet = new Set(readyAtts);
    const prevPending = hm.pendingAtts;
    hm.pendingAtts = hm.pendingAtts.filter(a => !sentSet.has(a));
    pararAudioAtual();
    for (const a of vozes) esquecerVozPendente(cid, a.fileId);

    const displayText = [texto, readyIds.map(id => `[[arquivo:${id}]]`).join('\n')].filter(Boolean).join('\n\n');
    const list = hm.msgsByConv[cid] = hm.msgsByConv[cid] || [];
    const userMsg = { id: 'u-' + desde, papel: 'dono', com: temRami() ? para : undefined, texto: displayText, ferramentas: [], em: desde };
    if (!ocupado) list.push(userMsg);
    if (route() === 'hermes' && hm.convId === cid) patchChatDOM({ scroll: true });
    if (!ocupado && hm.convId === cid) enviarBolha(userMsg.id, origemEnvio);

    const payload = readyIds.length ? { texto, anexos: readyIds, ...modoEnvio } : { texto, para, ...modoEnvio };
    let r;
    try {
      r = await hmReq('POST', '/api/hermes/conversas/' + encodeURIComponent(cid) + '/enviar', payload);
      if (!r?.run_id) throw new Error('O Hermes não devolveu o identificador da execução.');
    } catch (e) {
      // desfaz a mensagem otimista e devolve texto e anexos para não perder nada
      hm.msgsByConv[cid] = list.filter(m => m !== userMsg);
      if (!hm.draftByConv[cid] && texto) salvarRascunho(cid, raw);
      for (const a of vozes) guardarVozPendente(a);
      if (hm.convId === cid) hm.pendingAtts = prevPending;
      if (route() === 'hermes' && hm.convId === cid) patchChatDOM();
      toast(e.message || 'Não consegui enviar a mensagem.');
      return;
    }

    // envio confirmado: libera os ObjectURLs dos anexos enviados
    for (const a of readyAtts) {
      if (a.previewUrl) try { URL.revokeObjectURL(a.previewUrl); } catch {}
    }

    const runId = r.run_id;
    if (!hm.draftByConv[cid]) salvarRascunho(cid, '');
    if (daEntrada && hmRascunhoEntrada() === raw) hmSetRascunhoEntrada('');
    if (vozes.length) hm.vozEnviada[runId] = true;
    if (ocupado) {
      (hm.fila[cid] = hm.fila[cid] || []).push({ run_id: runId, texto: displayText, criado: desde, cancelando: false, modo: modoEnvio.modo });
      vigiarOutraVoz(cid, runId);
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
      if (hm.convId === cid) patchChatDOM();
    }
  } finally {
    hm.sending = false;
    updateSendBtnState();
  }
}

const stoppingRuns = new Set();

export async function hmStop(runId) {
  const cid = hm.convId;
  const convRun = cid ? hm.runs[cid] : null;
  const target = runId || (convRun && convRun.runId);
  if (!target) return;

  const run = (convRun && convRun.runId === target)
    ? convRun
    : Object.values(hm.runs).find(r => r && r.runId === target) || null;
  if (stoppingRuns.has(target) || (run && run.stopping)) return;
  stoppingRuns.add(target);
  if (run) {
    run.stopping = true;
    if (route() === 'hermes' && hm.tela === 'conversa') patchChatDOM();
  }
  try {
    await hmReq('POST', '/api/hermes/execucoes/' + encodeURIComponent(target) + '/parar', {});
  } catch (e) {
    if (run) {
      run.stopping = false;
      if (route() === 'hermes' && hm.tela === 'conversa') patchChatDOM();
    }
    toast(e.message || 'Não consegui interromper a execução.');
  } finally {
    stoppingRuns.delete(target);
  }
}

// Reconcilia pedidos respondidos em outro dispositivo ou expirados sem evento SSE.
async function atualizarPedidos(cid, run) {
  if (!run?.msg || run.consultandoPedidos) return;
  run.consultandoPedidos = true;
  try {
    const estado = await hmReq('GET', '/api/hermes/execucoes/' + encodeURIComponent(run.runId));
    if (hm.runs[cid] !== run || !estado?.status) return;
    const aguardando = estado.status === 'waiting_for_approval';
    const abertos = aguardando && Array.isArray(estado.controles) ? estado.controles : [];
    let mudou = false;
    for (const p of run.msg.approvals) {
      if (p.busy || p.estado !== 'pendente') continue;
      if (aguardando && (!Array.isArray(estado.pedidos) || estado.pedidos.includes(p.id)
        || (/^req-\d+$/.test(p.id) && estado.pedidos.length))) continue;
      p.estado = 'fechado';
      mudou = true;
    }
    if (mudou) patchLiveBubbleDOM(cid, run.msg);
    const provisorio = run.msg.approvals.some(p => p.estado === 'pendente' && /^req-\d+$/.test(p.id));
    if (!provisorio) for (const c of abertos) novoPedido(cid, run.msg, run.runId, c);
  } catch { /* falha de rede não implica decisão */ }
  finally { run.consultandoPedidos = false; }
}

export async function hmRespondApproval(runId, reqId, escolha) {
  const cid = hm.convId;
  const targetMsg = ((cid && hm.msgsByConv[cid]) || []).find(m => m.approvals?.some(a => a.run_id === runId && a.id === reqId));
  const appr = targetMsg?.approvals.find(a => a.run_id === runId && a.id === reqId);
  if (!appr || appr.busy || appr.estado !== 'pendente') return;
  appr.busy = true;
  appr.err = '';
  patchLiveBubbleDOM(cid, targetMsg);
  try {
    await hmReq('POST', '/api/hermes/execucoes/' + encodeURIComponent(runId) + '/aprovacao', {
      request_id: reqId,
      escolha,
    });
    appr.estado = escolha === 'once' ? 'aprovado' : 'negado';
    appr.busy = false;
    buzz(6);
  } catch (e) {
    appr.busy = false;
    if (e.code === 'approval_not_pending') appr.estado = 'fechado';
    appr.err = e.message || 'Não consegui enviar sua resposta.';
    toast(appr.err);
  }
  patchLiveBubbleDOM(cid, targetMsg);
}

export function hmInputChange(el) {
  if (!el) return;
  const tinha = !!$('.hm-quando');
  if (hm.convId) salvarRascunho(hm.convId, el.value);
  else hmSetRascunhoEntrada(el.value);
  hmResizeInput(el);
  const box = $('#hm-msgs');
  if (box) {
    if (hm.atBottom) box.scrollTop = box.scrollHeight;
    syncBoxMetrics(box);
    updateScrollBtnDOM();
  }
  if (hm.convId && hm.runs[hm.convId] && tinha !== temRascunho(hm.convId)) patchVivoDOM(hm.convId);
  updateSendBtnState();
}

export function hmResizeInput(el) {
  if (!el || !el.isConnected || el.clientWidth === 0) return;
  const prevScroll = el.scrollTop;
  el.dataset.largura = String(el.clientWidth);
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

  return { horaAgora, saudacao, firstName, proxEv, openTasks, late, contasProx, dueCards, fraseHTML };
}

function recentesHTML() {
  if (!hm.convs.length) return '';
  const top3 = [...hm.convs.slice(0, 3), ...hm.convs.slice(3).filter(marcaConversa).slice(0, 3)]; // a que ficou para trás e ainda trabalha não pode parecer parada
  return `
    <div class="hm-rec-cab">
      <h2 class="hm-rec-ttl-sec">[Conversas recentes]</h2>
      <button type="button" class="tag cy hm-ver-todas" data-act="hmtela" data-v="historico">ver todas</button>
    </div>
    <ul class="hm-lista-limpa">
      ${top3.map(c => {
        const marca = marcaConversa(c);
        return `<li class="hm-rec-li">
          <button type="button" class="hm-rec-item" data-act="hmopen" data-id="${esc(c.id)}">
            <span class="hm-rec-ic" aria-hidden="true">&gt;</span>
            <span class="hm-rec-ttl">${esc(c.titulo || 'Nova conversa')}</span>
            ${marca || `<span class="hm-rec-hora num">${esc(fmtConvTempo(c.atualizada || c.criada))}</span>`}
          </button>
        </li>`;
      }).join('')}
    </ul>`;
}

function fmtHistTempo(ms, grupo) {
  if (!ms) return '';
  const d = new Date(ms);
  if (isNaN(d.getTime())) return '';
  if (grupo === 'hoje' && Date.now() - d.getTime() < 60000) return 'agora';
  if (grupo === 'hoje' || grupo === 'ontem') {
    return `${pad(d.getHours())}:${pad(d.getMinutes())}`;
  }
  if (grupo === 'semana') {
    return DIAS_SEM[d.getDay()].replace('.', '');
  }
  const hj = new Date();
  const ddmm = `${pad(d.getDate())}/${pad(d.getMonth() + 1)}`;
  return d.getFullYear() === hj.getFullYear() ? ddmm : `${ddmm}/${String(d.getFullYear()).slice(-2)}`;
}

function groupConvs(list, query) {
  const q = norm(query || '').trim();
  const filtered = q ? list.filter(c => norm(c.titulo || 'Nova conversa').includes(q)) : list;
  const now = new Date();
  const startHoje = new Date(now.getFullYear(), now.getMonth(), now.getDate()).getTime();
  const startOntem = startHoje - 86400000;
  const startSemana = startHoje - 6 * 86400000;
  const groups = [
    { key: 'hoje', label: 'Hoje', items: [] },
    { key: 'ontem', label: 'Ontem', items: [] },
    { key: 'semana', label: 'Esta semana', items: [] },
    { key: 'antigas', label: 'Mais antigas', items: [] },
  ];
  for (const c of filtered) {
    const ts = Number(c.atualizada || c.criada) || 0;
    if (ts >= startHoje) groups[0].items.push(c);
    else if (ts >= startOntem) groups[1].items.push(c);
    else if (ts >= startSemana) groups[2].items.push(c);
    else groups[3].items.push(c);
  }
  return groups.filter(g => g.items.length > 0);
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
      <p class="es-cempty-txt">Nenhuma conversa ainda. Comece uma para falar com a Rami.</p>
      <button type="button" class="btn pri sm" data-act="hmnew" aria-label="Nova conversa">${ic('plus')}Nova conversa</button>
    </div>`;
  }
  const groups = groupConvs(hm.convs, hm.histBusca);
  if (!groups.length) {
    return `<p class="meta hm-cmsg">Nenhuma conversa encontrada para “${esc(hm.histBusca.trim())}”.</p>`;
  }
  return groups.map(g => `
    <section class="hm-hist-grupo" aria-label="${esc(g.label)}">
      <h3 class="sec hm-hist-grupo-ttl">${esc(g.label)}</h3>
      <ul class="hm-hist-lista">
        ${g.items.map(c => {
          const active = c.id === hm.convId && hm.tela === 'conversa';
          const marca = marcaConversa(c);
          const titulo = c.titulo || 'Nova conversa';
          return `<li class="hm-hist-item${active ? ' ativo' : ''}">
            <button type="button" class="hm-hist-open" data-act="hmopen" data-id="${esc(c.id)}" aria-current="${active ? 'true' : 'false'}">
              <span class="hm-hist-nome">${esc(titulo)}</span>
              ${marca || `<span class="hm-hist-meta num">${esc(fmtHistTempo(c.atualizada || c.criada, g.key))}</span>`}
            </button>
            <button type="button" class="hm-hist-opcoes" data-act="hmmenu" data-id="${esc(c.id)}" aria-haspopup="dialog" aria-label="Opções de ${esc(titulo)}">${px('dots', 16)}</button>
          </li>`;
        }).join('')}
      </ul>
    </section>`).join('');
}

function mudancasHTML(list) {
  if (!Array.isArray(list) || !list.length) return '';
  return `<div class="hm-mods" aria-label="Alterações feitas pela Rami">
    ${list.map(m => {
      const cor = MOD_COR[m.modulo] || 'violet';
      return `<div class="hm-mod" style="--c:var(--${cor})"><i class="hm-mod-dot"></i><span>${esc(fmtMudanca(m))}</span></div>`;
    }).join('')}
  </div>`;
}

ACOES.hmdet = b => detalheClicado(b);
ACOES.hmmaisetapas = b => {
  mostrarTodas(b.dataset.k);
  const run = hm.runs[hm.convId];
  if (run) patchLiveBubbleDOM(hm.convId, run.msg);
};

// Encontra a pergunta do dono imediatamente anterior a uma resposta da Estela (texto puro, sem marcadores de arquivo).
function perguntaAnteriorDaResposta(cid, mid) {
  const msgs = (cid && hm.msgsByConv[cid]) || [];
  const idx = msgs.findIndex(x => String(x.id) === String(mid));
  if (idx <= 0) return '';
  for (let i = idx - 1; i >= 0; i--) {
    if (msgs[i] && msgs[i].papel === 'dono') {
      return stripFileMarkers(msgs[i].texto || '').trim();
    }
  }
  return '';
}

// Prepara o texto da pergunta no campo de envio SEM enviar automaticamente e SEM sobrescrever texto já digitado.
function prepararRascunhoPergunta(mid, modo) {
  const cid = hm.convId;
  if (!cid) return;
  const pergunta = perguntaAnteriorDaResposta(cid, mid);
  if ($('#layer')?.querySelector('.hm-msg-menu')) closeLayer();
  if (!pergunta) {
    toast('Não encontrei o texto da pergunta anterior para carregar.');
    return;
  }
  const inp = $('#hm-input');
  const atual = String(inp ? inp.value : (hm.draftByConv[cid] || '')).trim();
  if (atual && atual !== pergunta) {
    toast('Já existe texto digitado no campo. Limpe ou envie antes de carregar outra pergunta.');
    if (inp) try { inp.focus(); } catch { }
    return;
  }
  salvarRascunho(cid, pergunta);
  if (inp) {
    inp.value = pergunta;
    hmResizeInput(inp);
    try {
      inp.focus();
      if (typeof inp.setSelectionRange === 'function') {
        inp.setSelectionRange(pergunta.length, pergunta.length);
      }
    } catch { }
  }
  updateSendBtnState();
  buzz(buzz.sel);
  toast(modo === 'editar'
    ? 'Pergunta carregada no campo para editar. Revise antes de enviar.'
    : 'Pergunta carregada para tentar de novo. Revise antes de enviar.');
}

ACOES.hmeditarperg = b => prepararRascunhoPergunta(b.dataset.mid, 'editar');
ACOES.hmrepetirresp = b => prepararRascunhoPergunta(b.dataset.mid, 'repetir');

export function hmOpenMsgMenu(mid) {
  const cid = hm.convId;
  const m = (hm.msgsByConv[cid] || []).find(x => String(x.id) === String(mid));
  if (!m) return;
  const hasCopy = !!stripFileMarkers(m.texto);
  const hasPerg = !!perguntaAnteriorDaResposta(cid, m.id);
  const hora = m.em ? fmtMsgHora(m.em) : '';
  const custo = m.custo ? fmtCusto(m.custo.usd) : '';
  const toolsMeta = fmtToolsMeta(m.ferramentas);
  const reading = lendo(m.id);
  $('#layer').innerHTML = sheet(`
    <div class="hm-msg-menu">
      <div class="hm-msg-menu-info">
        ${hora ? `<span class="hm-msg-menu-meta num">Respondido às ${esc(hora)}</span>` : '<span class="hm-msg-menu-meta">Opções da resposta</span>'}
        ${toolsMeta ? `<span class="hm-msg-menu-sub">${esc(toolsMeta.text)}</span>` : ''}
      </div>
      <div class="menu">
        ${hasCopy ? `<button type="button" class="nv" data-act="hmcopymsg" data-mid="${esc(m.id)}">${hmSvg('copy')}<span class="lb">Copiar resposta</span></button>` : ''}
        ${hasPerg ? `<button type="button" class="nv" data-act="hmeditarperg" data-mid="${esc(m.id)}">${ic('edit')}<span class="lb">Editar pergunta</span></button>` : ''}
        ${hasPerg ? `<button type="button" class="nv" data-act="hmrepetirresp" data-mid="${esc(m.id)}">${ic('sync')}<span class="lb">Tentar de novo</span></button>` : ''}
        ${hasCopy && leituraSuportada() ? `<button type="button" class="nv" data-act="hmouvir" data-mid="${esc(m.id)}">${vozSvg(reading ? 'parar' : 'som')}<span class="lb">${reading ? 'Parar leitura' : 'Ouvir resposta'}</span></button>` : ''}
        ${custo ? `<button type="button" class="nv" data-act="hmcusto" data-mid="${esc(m.id)}">${ic('info')}<span class="lb">Custo estimado</span><span class="meta hm-menu-cnt num">${esc(custo)}</span></button>` : ''}
      </div>
    </div>
  `, 'Opções da resposta', 'div', '', 'hm-msg-menu-dlg');
}

export function hmOpenCusto(mid) {
  const cid = hm.convId;
  const m = (hm.msgsByConv[cid] || []).find(x => String(x.id) === String(mid));
  if (!m || !m.custo) return;
  const c = m.custo;
  const total = hm.custoTotal[cid] || 0;
  const linha = (rot, val) => `<div class="hm-custo-l"><span>${rot}</span><b>${val}</b></div>`;
  $('#layer').innerHTML = sheet(`
    <h2>${c.pago ? 'Quanto custou' : 'Custo de referência'}</h2>
    <p class="hm-custo-big">${esc(fmtCusto(c.usd))}</p>
    <div class="hm-custo-tab">
      ${linha('Modelo', esc(c.modelo || ''))}
      ${linha('Entrada', esc(fmtTokens(c.entrada)) + ' tokens')}
      ${c.cacheLido ? linha('Cache lido', esc(fmtTokens(c.cacheLido)) + ' tokens') : ''}
      ${c.cacheGravado ? linha('Cache gravado', esc(fmtTokens(c.cacheGravado)) + ' tokens') : ''}
      ${linha('Saída', esc(fmtTokens(c.saida)) + ' tokens')}
      ${total ? linha('Total desta conversa', esc(fmtCusto(total))) : ''}
    </div>
    <p class="meta">${c.pago ? 'Estimativa pelo preço da PagoPorUso no dia. Sai do seu crédito lá.' : 'Quanto esta resposta custaria pagando a API do provedor, pelo preço de tabela. Não é cobrança: você usa o seu plano.'}</p>
    <div class="btns"><span class="sp"></span><button type="button" class="btn" data-act="close">Fechar</button></div>
  `, 'Custo de referência na API');
}

function msgBubbleInnerHTML(m, cid, isLastBot = false) {
  const me = m.papel === 'dono';
  const live = !!m.live;
  const opts = mdOptsFor(cid || hm.convId);
  const body = me
    ? (m.texto ? `<div class="hm-mtxt">${renderPlainWithFiles(m.texto, opts)}</div>` : '')
    : `<div class="hm-linha">${linhaHTML(m, opts)}</div>`;
  const hasCopy = !me && !live && !!stripFileMarkers(m.texto);
  const hasPerg = !me && !live && !m.noticia && !!perguntaAnteriorDaResposta(cid || hm.convId, m.id);
  const hasPensou = !me && !live && !!(m.passos && m.passos.length);
  const hasMenu = !me && !live && (hasCopy || hasPerg || m.em || m.custo || (m.ferramentas && m.ferramentas.length));
  // "Trabalhou por 12 s · 2 etapas" vira a linha de sistema [TRABALHOU 12 S · 2 ETAPAS]
  const trabalhou = hasPensou || (!me && !live && m.duracao > 0)
    ? `[${resumoPassos(m.passos, m.duracao, m.blocos).replace(' por ', ' ')}]`
    : m.noticia && !live && m.em ? `[${new Date(m.em).toLocaleTimeString('pt-BR', { hour: '2-digit', minute: '2-digit' })}]` : '';
  const etq = (act, txt, rotulo, extra = '') => `<button type="button" class="tag cy hm-etq${extra}" data-act="${act}" data-mid="${esc(m.id)}" aria-label="${rotulo}" title="${rotulo}">${txt}</button>`;
  const ouvindo = lendo(m.id);
  const botFoot = !me && !live && (hasPensou || hasMenu)
    ? `<div class="hm-resp-foot">
        <div class="hm-trab-ln">
          ${trabalhou ? `<span class="hm-trab num">${esc(trabalhou)}</span>` : ''}
          ${isLastBot && hasCopy && leituraSuportada() ? etq('hmouvir', ouvindo ? 'parar' : 'ouvir', ouvindo ? 'Parar leitura' : 'Ouvir resposta', ` hm-ouvir${ouvindo ? ' on' : ''}`) : ''}
          ${isLastBot && hasCopy ? etq('hmcopymsg', 'copiar', 'Copiar resposta') : ''}
          ${isLastBot && hasPerg ? etq('hmrepetirresp', 'refazer', 'Carregar a pergunta para tentar de novo') : ''}
          ${hasMenu ? etq('hmmsgmenu', 'mais', 'Mais opções da resposta') : ''}
        </div>
      </div>`
    : '';
  return `<div class="hm-bubble">
      ${body}
      ${live && m.reconectando ? `<div class="hm-reconn" role="status"><span class="hm-pulse"></span><span>Conexão instável. Reconectando…</span></div>` : ''}
      ${m.aviso ? `<div class="hm-maviso">${esc(m.aviso)}</div>` : ''}
      ${m.erro ? `<div class="hm-merr" role="alert"><span>${esc(m.erro)}</span>${m.podeRepetir ? `<button type="button" class="btn sm" data-act="hmrepetir">Tentar de novo</button>` : ''}</div>` : ''}
      ${botFoot}
    </div>
    ${mudancasHTML(m.mudancas)}`;
}

function msgBubbleHTML(m, cid, isLastBot = false) {
  const me = m.papel === 'dono';
  const live = !!m.live;
  const liveAttrs = live ? ' aria-live="polite" aria-busy="true"' : '';
  return `<article class="hm-msg ${me ? 'me' : 'bot'}${!me && m.com === 'hermes' ? ' de-hermes' : ''}${live ? ' live' : ''}" data-mid="${esc(m.id)}"${liveAttrs}>
    ${msgBubbleInnerHTML(m, cid, isLastBot)}
  </article>`;
}

function barraChatHTML(cid) {
  if (cid) restaurarVozes(cid);
  const run = cid ? hm.runs[cid] : null;
  const draft = lerRascunho(cid);
  const uploading = hm.pendingAtts.some(a => a.status === 'prep' || a.status === 'up');
  const hasReady = hm.pendingAtts.some(a => a.status === 'ready' && a.fileId);
  const hasContent = !!(draft.trim() || hasReady || uploading);
  const showVoice = !hasContent && vozSuportada();
  const sendDisabled = showVoice ? hm.sending : (hm.sending || uploading || (!draft.trim() && !hasReady));
  const chip = modelChipParts();
  const primAct = showVoice ? 'hmgravar' : 'hmsend';
  const primIcon = showVoice ? 'onda' : 'arrowup';
  const primAria = showVoice ? 'Gravar áudio' : uploading ? 'Enviando anexos…' : 'Enviar mensagem';

  const sugestoes = SUGESTOES.map((g, i) => `<button type="button" class="tag cy hm-sug-i${g.soPc ? ' hm-so-pc' : ''}" data-act="hmsug" data-i="${i}">${g.curto ? `<span class="so-pc">${esc(g.rotulo)}</span><span class="so-cel">${esc(g.curto)}</span>` : esc(g.rotulo)}</button>`).join('');

  return `
    <input type="file" id="hm-file-in" multiple hidden>
    <input type="file" id="hm-file-cam" accept="image/*" capture="environment" hidden>
    <input type="file" id="hm-file-img" accept="image/*" multiple hidden>
    <input type="file" id="hm-file-video" accept="video/*" multiple hidden>
    <div id="hm-vivo-slot">${vivoHTML(cid)}</div>
    <div id="hm-fila-slot">${cid ? filaHTML(cid) : ''}</div>
    <div id="hm-modo-slot">${modoFaixaHTML(cid, run)}</div>
    ${gravando() ? gravacaoHTML(vozSvg) : `<div class="hm-barra hm-comp hm-composer" role="group" aria-label="Nova mensagem">
      <div class="hm-sug" role="group" aria-label="Sugestões">${sugestoes}</div>
      <div id="hm-att-bar" class="hm-att-bar"${hm.pendingAtts.length ? '' : ' hidden'}>${pendingAttsHTML()}</div>
      <div class="hm-cmd">
        <label class="vt hm-prompt" for="hm-input" aria-hidden="true">C:\\HUB&gt;</label>
        <textarea id="hm-input" class="hm-input" rows="1" placeholder="${convite(cid)}" aria-label="${convite(cid)}" enterkeyhint="${isMobile() ? 'enter' : 'send'}">${esc(draft)}</textarea>
      </div>
      <div class="status hm-barra-acoes${falaCom(cid) === 'rami' ? ' com-rami' : ''}">
        <button type="button" class="btn sq hm-abtn" data-act="hmattach" aria-label="Anexar arquivo" title="Anexar arquivo">${px('plus', 16)}</button>
        ${quemHTML(cid)}
        <button type="button" id="hm-perm-chip" class="btn hm-pchip is-${chip.perm}" data-act="hmmodelos" data-foco="perm" aria-haspopup="dialog" aria-label="Permissão: ${esc(chip.permNome)}">${chipPermBarraHTML(chip)}</button>
        <span id="hm-att-hint" class="hm-att-hint"${uploading ? '' : ' hidden'}>Enviando…</span>
        <span class="grow"></span>
        <button type="button" id="hm-plano-chip" class="btn hm-plchip" data-act="hmplanosgo" aria-label="Uso dos planos">${chipPlanoBarraHTML()}</button>
        ${vozSuportada() ? `<button type="button" id="hm-mic-btn" class="btn sq hm-mic" data-act="hmgravar" aria-label="Falar por voz" title="Falar por voz"${hasContent ? '' : ' hidden'}${uploading || hm.sending ? ' disabled' : ''}>${px('voice', 16)}</button>` : ''}
        <button type="button" id="hm-send-btn" class="btn sq rm hm-sbtn hm-send${showVoice ? ' is-voice' : ''}" data-act="${primAct}" aria-label="${esc(primAria)}"${uploading ? ' title="Enviando anexos…"' : ''}${sendDisabled ? ' disabled' : ''}><span class="hm-send-circle" aria-hidden="true">${icPrim(primIcon)}</span></button>
      </div>
    </div>`}`;
}

// Etiqueta de sugestão: escreve a frase no campo e põe o cursor no fim; não envia sozinha nem apaga o que já foi digitado.
ACOES.hmsug = b => {
  const g = SUGESTOES[Number(b.dataset.i)];
  const inp = $('#hm-input');
  if (!g || !inp) return;
  if (inp.value.trim()) { try { inp.focus(); } catch {} return; }
  inp.value = g.texto;
  inp.dispatchEvent(new Event('input', { bubbles: true }));
  try { inp.focus(); inp.setSelectionRange(g.texto.length, g.texto.length); } catch {}
  buzz(5);
};

// Barra rosa da Rami. PC: nome da janela e o quadradinho; celular: voltar (nas telas de dentro), uso do plano,
// lista de conversas e busca. A casca esconde a barra dela nesta área no celular (rami.css), então esta é a única.
function cabecalhoRamiHTML({ titulo = 'conversa', dica = '', voltar = '', lista = true, pct = true, cls = '' } = {}) {
  const p = usoPlanoPct();
  return `<header class="hm-cab bar rami${cls ? ' ' + cls : ''}">
    ${voltar ? `<button type="button" class="mbtn hm-cab-voltar" data-act="${voltar}" aria-label="Voltar">${px('left', 20)}</button>` : ''}
    <h1 class="hm-ctitle"${dica ? ` title="${esc(dica)}"` : ''}>${esc(titulo)}</h1>
    ${pct ? `<button type="button" class="mbtn hm-cab-pct" data-act="hmplanosgo" aria-label="${p == null ? 'Uso dos planos' : `Uso dos planos: ${p}%`}"${p == null ? ' hidden' : ''}><span class="dg">${p == null ? '' : `${p}%`}</span></button>` : ''}
    ${lista ? `<button type="button" class="mbtn hm-cab-lista" data-act="hmtela" data-v="historico" aria-label="Conversas">${px('menu', 20)}</button>` : ''}
    <button type="button" class="mbtn hm-cab-busca" data-act="cmdk" aria-label="Buscar ou criar">${px('search', 20)}</button>
    <span class="wb hm-cab-wb" aria-hidden="true"></span>
  </header>`;
}

function entradaPaneHTML() {
  const ctx = estelaContexto();
  const saudHTML = ctx.firstName
    ? `${esc(ctx.saudacao)}, ${esc(ctx.firstName)}.`
    : `${esc(ctx.saudacao)}.`;
  return `
    <div class="hm-drop-ov" aria-hidden="true"><span>Solte os arquivos para anexar</span></div>
    <div class="hm-entrada">
      ${cabecalhoRamiHTML({ cls: 'hm-ent-head' })}
      <div class="hm-ent-scroll">
        ${sisLinhaHTML()}
        <div class="hm-faixa">
          <p class="hm-saudacao">${saudHTML} Em que posso ajudar?</p>
        </div>
        <section id="hm-rec-section" class="hm-ent-rec" aria-label="Conversas recentes">${recentesHTML()}</section>
      </div>
      <footer class="hm-foot hm-ent-rodape">
        ${barraChatHTML(null)}
      </footer>
    </div>`;
}

function chatPaneHTML() {
  // Planos: PLANOS.DAT e RAMI.CFG, lado a lado no PC e uma embaixo da outra no celular.
  if (hm.tela === 'planos') {
    const corpo = telaPlanosHTML({ uso: hm.status && hm.status.uso, status: hm.status, carregando: hm.statusLoading });
    return `${cabecalhoRamiHTML({ titulo: 'planos', voltar: 'hmvoltar', lista: false, pct: false, cls: 'hm-chead hm-cab-sub' })}
      <div class="hm-planos-host"><div class="hm-planos-rolo">${corpo}${ramiCfgHTML()}</div></div>`;
  }
  const c = hm.convId ? convById(hm.convId) : null;
  if (!c || hm.tela !== 'conversa') {
    return entradaPaneHTML();
  }
  const msgs = hm.msgsByConv[c.id] || [];
  const titulo = c.titulo || 'Nova conversa';

  return `
    <div class="hm-drop-ov" aria-hidden="true"><span>Solte os arquivos para anexar</span></div>
    ${cabecalhoRamiHTML({ titulo, dica: titulo, cls: 'hm-chead' })}
    <div class="hm-msgs-wrap">
      <div id="hm-msgs" class="hm-msgs" data-cid="${esc(c.id)}">
        ${hm.convLoading && !msgs.length
          ? `${sisLinhaHTML()}<p class="meta hm-cmsg">Carregando mensagens…</p>`
          : hm.convErr && !msgs.length
            ? `${sisLinhaHTML()}<div class="hm-cerr"><p class="meta">${esc(hm.convErr)}</p><button type="button" class="btn sm" data-act="hmretryconv">Tentar novamente</button></div>`
            : msgs.length
              ? renderMsgsListHTML(msgs, c.id)
              : `${sisLinhaHTML()}<div class="hm-welcome hm-conv-vazia"><p class="hm-conv-vazia-txt">Comece a conversar com a Rami.</p></div>`}
      </div>
      <button type="button" id="hm-scroll-btn" class="hm-scroll-btn" data-act="hmscrollbot" aria-label="Ir para a mensagem mais recente" title="Ir para a mensagem mais recente" hidden>
        ${px('left', 16, 'px-baixo')}
        <span class="hm-scroll-dot" aria-hidden="true"${hm.unreadBelow ? '' : ' hidden'}></span>
      </button>
    </div>
    <footer class="hm-foot hm-conv-rodape">
      ${barraChatHTML(c.id)}
    </footer>`;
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
  hm.com = lerVozes();
  initViewerListeners();
  hmSetViewerMdOpts(() => mdOptsFor(hm.convId));
  initEstelaControles({
    getConvId: () => hm.convId,
    chegou: cid => { if (cid === hm.convId && !hm.runs[cid]) hmCheckResume(cid); },
    getActiveRun: cid => (cid && hm.runs[cid]) || null,
    preserveDraft: preserveCurrentDraft,
    getConvTitle: cid => (convById(cid) || {}).titulo || '',
    patchModelChip: patchModelChipDOM,
    una: umaRami,
    pedir: hmReq,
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
    const anterior = $('#hm-msgs');
    const manterTopo = anterior && anterior.dataset.cid === hm.convId && !estaNoFim(anterior)
      ? anterior.scrollTop : null;
    hmFetchStatus({ silent: true });
    hmStartPoll();
    if (!hm.prefLoaded && !hm.prefLoading) hmLoadPrefs();
    if (!hm.convsLoaded && !hm.convsLoading) hmLoadConvs(true);
    else if (hm.convId && !hm.runs[hm.convId]) hmCheckResume(hm.convId);

    requestAnimationFrame(() => {
      const inp = $('#hm-input');
      if (inp) hmResizeInput(inp);
      const caixa = $('#hm-msgs');
      if (caixa && caixa !== anterior) {
        if (manterTopo != null && caixa.dataset.cid === anterior.dataset.cid) {
          caixa.scrollTop = manterTopo;
          hm.atBottom = estaNoFim(caixa);
          syncBoxMetrics(caixa);
        } else grudarNoFim();
      }
      if (hm.tela === 'historico') restoreHistScroll();
      updateScrollBtnDOM();
      syncWrapState();
      if (hmViewerIsOpen()) renderViewerDOM(false);
    });

    const sub = hm.tela !== 'entrada';
    return `<div class="wrap hm-wrap${hmViewerIsOpen() ? ' viewing' : ''}" data-tela="${esc(hm.tela)}" data-sub="${sub ? '1' : '0'}">
      <div id="hm-shell" class="hm-shell${sub ? ' open' : ''}${hmViewerIsOpen() ? ' viewing' : ''}" data-tela="${esc(hm.tela)}">
        <aside class="hm-side" aria-label="Histórico de conversas">
          ${cabecalhoRamiHTML({ titulo: 'conversas', voltar: 'hmvoltar', lista: false, pct: false, cls: 'hm-cab-sub hm-cab-so-cel' })}
          <div class="hm-side-rolo">
            <section class="win hm-log">
              <header class="hm-hist-head bar"><h2 class="hm-hist-ttl">CONVERSAS.LOG</h2><span class="wb" aria-hidden="true"></span></header>
              <div class="hm-log-bd">
                <button type="button" class="btn pri hm-side-novo" data-act="hmnew" aria-label="Nova conversa">${px('plus', 16)}<span>Nova conversa</span></button>
                <input type="search" id="hm-hist-q" class="fld hm-busca-in" placeholder="Buscar pelo título" aria-label="Buscar pelo título" value="${esc(hm.histBusca)}" autocomplete="off">
                <a class="hm-local-link" href="/local.html">${px('pad', 16)}<span class="grow t1">Chat local</span><span class="mut hm-local-sub">no computador</span></a>
                <div id="hm-clist" class="hm-clist">${convListHTML()}</div>
              </div>
            </section>
            <section class="win hm-chr" aria-label="Estado da Rami">
              <div class="bar rami"><span>RAMI.CHR · estado</span><span class="wb" aria-hidden="true"></span></div>
              <div id="hm-chr" class="bd hm-chr-bd">${ramiChrHTML()}</div>
            </section>
          </div>
        </aside>
        <section id="hm-chat-pane" class="hm-chat" aria-label="Rami">
          ${chatPaneHTML()}
        </section>
        <section id="hm-viewer-pane" class="card hm-viewer" style="--c:var(--violet)" tabindex="-1" hidden></section>
      </div>
    </div>`;
  };

  // busca no histórico (no cliente, sem acento/caixa)
  document.addEventListener('input', e => {
    if (e.target && e.target.id === 'hm-hist-q') {
      hm.histBusca = e.target.value;
      const el = $('#hm-clist');
      if (el) el.innerHTML = convListHTML();
    }
  });

  // acompanha rolagem da lista de mensagens e do histórico
  document.addEventListener('scroll', e => {
    if (!e.target) return;
    if (e.target.id === 'hm-clist') {
      hm.histScroll = e.target.scrollTop;
      return;
    }
    if (e.target.id === 'hm-msgs') {
      const box = e.target;
      const sameSize = lastBoxW > 0 && box.clientWidth === lastBoxW && box.clientHeight === lastBoxH;
      if (sameSize || lastBoxW === 0) {
        hm.atBottom = estaNoFim(box);
        syncBoxMetrics(box);
      }
      updateScrollBtnDOM();
    }
  }, true);

  instalarTeclado(syncChromeInert);
  // Não deixar o teclado fechar e deslocar o botão entre pointerdown e click.
  document.addEventListener('pointerdown', e => {
    if (e.button === 0 && document.activeElement?.matches('#hm-input,#hj-input') &&
        e.target.closest('button[data-act="hmgravar"],button[data-act="hjvoz"],button[data-act="hmcom"]')) e.preventDefault();
  }, true);
  document.addEventListener('load', e => {
    if (hm.atBottom && e.target.closest?.('#hm-msgs')) grudarNoFim();
  }, true);
  // A viewport já mudou no resize. Esperar outro quadro exibe a posição final antes da inicial.
  const viewportMudou = () => {
    if (route() !== 'hermes') return;
    if (hmLayoutRaf) cancelAnimationFrame(hmLayoutRaf);
    syncHmViewportLayout();
  };
  addEventListener('resize', viewportMudou);
  window.visualViewport?.addEventListener('resize', viewportMudou);
  window.visualViewport?.addEventListener('scroll', viewportMudou);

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
      cancelarVoz();
      if (hmViewerIsOpen()) hmCloseViewer(true);
      clearPendingAtts();
      // trocar de rota pelo menu leva sempre para a Entrada ao voltar a #hermes
      novaHmSess();
      hm.tela = 'entrada';
      hm.telaPilha = [];
      hm.convId = null;
      saveOpenConv(null);
      limparModoEntrada({ manterManual: route() === 'hoje' });
    }
  });
  // a conversa aberta se atualiza sozinha: o que chega sem esta tela ter pedido não vem por nenhum fluxo ao vivo
  setInterval(() => { if (!document.hidden && route() === 'hermes' && hm.convId && !hm.runs[hm.convId] && !hm.sending) hmCheckResume(hm.convId); }, 8000);
  document.addEventListener('visibilitychange', () => {
    if (document.hidden) {
      hmStopPoll();
      cancelarVoz();
    } else if (route() === 'hermes') {
      hmFetchStatus({ silent: true, force: true });
      hmStartPoll();
      voltouAoApp();
    }
  });
  addEventListener('pagehide', cancelarVoz);
  // celular: app volta do segundo plano sem recarregar a página
  addEventListener('pageshow', e => { if (e.persisted && route() === 'hermes') voltouAoApp(); });
  // enquanto alguma conversa estiver trabalhando ou com fila, atualiza a lista (e a conversa aberta) de tempos em tempos
  setInterval(() => {
    if (document.hidden || route() !== 'hermes') return;
    const algo = hm.convs.some(c => c.trabalhando || c.fila || c.agentes) || Object.keys(hm.runs).length || Object.values(hm.fila).some(f => f.length);
    if (!algo) return;
    if (hm.convId) atualizarPedidos(hm.convId, hm.runs[hm.convId]);
    hmLoadConvs(true);
    if (hm.convId && !hm.runs[hm.convId] && ((convById(hm.convId) || {}).trabalhando || (hm.fila[hm.convId] || []).length)) hmCheckResume(hm.convId);
  }, 15000);
  addEventListener('online', () => { for (const r of Object.values(hm.runs)) if (r.retomar) r.retomar(); });

  // na primeira abertura, quando /api/me terminar, some o aviso da conversa que já está na tela
  if (MV.ready) MV.ready.then(m => { if (m && route() === 'hermes') limparAvisosDaTela(); });
}
