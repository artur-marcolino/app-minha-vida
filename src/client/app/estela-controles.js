// Estela · permissões locais por conversa, avisos push do aparelho, deep-link e aviso interno.
import '../styles/legado/estela-controles.css';
import { MV } from '../api.js';
import { $, esc } from './base.js';
import { buzz, route } from './ajudantes.js';
import { ic, marca } from './identidade.js';
import { closeLayer, isLayerOpen, sheet, toast } from './dialogos.js';

export const ID_CONVERSA = /^[A-Za-z0-9_-]{6,80}$/;
export const ID_RUN = /^run_[A-Za-z0-9]{8,64}$/;
export const isValidConvId = id => typeof id === 'string' && ID_CONVERSA.test(id);
export const isValidRunId = id => typeof id === 'string' && ID_RUN.test(id);

const ALVO_CONV_KEY = 'mv.hermes.alvoConv';
const ALVO_TTL_MS = 15 * 60 * 1000;
const PUSH_TIMEOUT_MS = 12000;
const SW_TIMEOUT_MS = 9000;
const INAPP_TTL_MS = 10000;

const MODOS = {
  smart: {
    id: 'smart',
    nome: 'Inteligente',
    curto: 'Inteligente',
    tag: 'Padrão',
    desc: 'Avalia o risco das ações e pode pedir sua aprovação antes de executar algo sensível.',
  },
  manual: {
    id: 'manual',
    nome: 'Perguntar',
    curto: 'Perguntar',
    tag: '',
    desc: 'Você confirma o envio. A Rami deve pedir seu aval antes de fazer mudanças.',
    nota: 'É uma instrução para a Rami, não um bloqueio técnico.',
  },
  yolo: {
    id: 'yolo',
    nome: 'YOLO',
    curto: 'YOLO',
    tag: 'Só próxima resposta',
    desc: 'Aprova automaticamente pedidos de ferramentas desta resposta, mesmo com o app fechado.',
    nota: 'Não retira bloqueios do servidor nem confirmações obrigatórias para exclusões e finanças.',
  },
};

const DRAFT_CID = '__entrada__';

const SVG = {
  smart: '<path d="M12 3.5l7 3v5.4c0 4.4-3 7.6-7 8.6-4-1-7-4.2-7-8.6V6.5z"/><path d="M9.2 12.2l2 2 3.8-4.2"/>',
  manual: '<path d="M12 3.5l7 3v5.4c0 4.4-3 7.6-7 8.6-4-1-7-4.2-7-8.6V6.5z"/><path d="M12 8.8v3.6M12 15.6h.01"/>',
  yolo: '<path d="M13 2.5L5.5 13h5.8L11 21.5 18.5 11h-5.8z"/>',
  yoloShield: '<path d="M12 3.5l7 2.8v5.4c0 4.6-3 7.7-7 9.3-4-1.6-7-4.7-7-9.3V6.3z"/><path d="M12.8 8.2L9.8 12.6h2.6l-.8 3.6 3-4.4h-2.6z"/>',
  warn: '<path d="M12 4L3.5 19h17z"/><path d="M12 10v4.2M12 17h.01"/>',
};
export const ecSvg = k => `<svg viewBox="0 0 24 24" aria-hidden="true">${SVG[k] || SVG.smart}</svg>`;

/* ---------- estado local (somente em memória; YOLO nunca persiste nem herda) ---------- */
const modoPorConv = new Map();
const yoloConfirmadoPorConv = new Set();
const runModoPorConv = new Map(); // convId -> { runId, modo }

let host = {
  getConvId: () => null,
  getActiveRun: () => null,
  openConv: async () => {},
  preserveDraft: () => {},
  getConvTitle: () => '',
  patchModelChip: () => {},
  una: () => false,
  pedir: async () => {},
};
// Uma Rami só: o modo mora no servidor, vale para a conversa e os agentes dela, e fica até mudar.
const UNA_DESC = {
  smart: { desc: 'Apagar, publicar ou mexer em lançamento já registrado pede o seu OK.', nota: '', tag: 'Padrão' },
  manual: { desc: 'Qualquer mudança pede o seu OK.', nota: '', tag: '' },
  yolo: { desc: 'Ninguém pede nada, nem os agentes, até você desligar.', nota: '', tag: 'Até desligar' },
};
const modoInfo = id => (host.una() ? { ...MODOS[id], ...UNA_DESC[id] } : MODOS[id]);
export function sincronizarModo(cid, modo) {
  if (!cid || !host.una() || !MODOS[modo] || getModoConversa(cid) === modo) return;
  yoloConfirmadoPorConv.delete(cid);
  if (modo === 'smart') modoPorConv.delete(cid); else modoPorConv.set(cid, modo);
  if (modo === 'yolo') yoloConfirmadoPorConv.add(cid);
  patchControlesComposerDOM();
  patchPermSheetDOM();
}
async function gravarModo(cid, modo, antes) {
  if (!host.una() || cid === DRAFT_CID) return; // conversa nova: vai junto da primeira mensagem
  try { await host.pedir('PUT', '/api/hermes/conversas/' + encodeURIComponent(cid) + '/modo', { modo, ...(modo === 'yolo' ? { confirmarYolo: true } : {}) }); }
  catch (e) { sincronizarModo(cid, antes); toast((e && e.message) || 'Não consegui mudar a permissão.'); }
}
const activeCid = () => host.getConvId() || DRAFT_CID;

let yoloPendenteConfirmacao = false;
let pendingManualSend = null;
let alvoPendenteMem = null;
let swListenerBound = false;
let inAppTimer = 0;
const avisosRecentes = new Map();

function estadoLocalPushSync() {
  if (isIos() && !isStandalone()) return 'ios_instalar';
  if (!hasPushSupport()) return 'sem_suporte';
  if (Notification.permission === 'denied') return 'negado';
  return pushState.ativo && Notification.permission === 'granted' ? 'ativo' : 'inativo';
}

const pushState = {
  status: 'inativo', // ativo | inativo | negado | ios_instalar | sem_suporte | nao_configurado | ativando | desativando
  ativo: false,
  busy: false,
  endpoint: '',
  chave: null,
  chaveCarregada: false,
  erro: '',
  syncSeq: 0,
};

/* ---------- utilitários de ambiente e rede com timeout ---------- */
const isIos = () => /iPhone|iPad|iPod/.test(navigator.userAgent || '') || (navigator.platform === 'MacIntel' && (navigator.maxTouchPoints || 0) > 1);
const isStandalone = () => (typeof matchMedia === 'function' && matchMedia('(display-mode: standalone)').matches) || navigator.standalone === true;
const hasPushSupport = () => typeof window !== 'undefined'
  && window.isSecureContext !== false
  && 'serviceWorker' in navigator
  && 'PushManager' in window
  && 'Notification' in window;

function withTimeout(promise, ms, msg = 'A operação demorou demais. Tente novamente.') {
  let t;
  const timer = new Promise((_, rej) => {
    t = setTimeout(() => {
      const e = new Error(msg);
      e.code = 'timeout';
      rej(e);
    }, ms);
  });
  return Promise.race([promise, timer]).finally(() => clearTimeout(t));
}

async function pushReq(method, body, timeoutMs = PUSH_TIMEOUT_MS) {
  if (typeof navigator !== 'undefined' && navigator.onLine === false) {
    const e = new Error('Sem conexão com a internet. Tente novamente quando voltar online.');
    e.code = 'offline';
    throw e;
  }
  const ctrl = typeof AbortController !== 'undefined' ? new AbortController() : null;
  const timer = ctrl ? setTimeout(() => ctrl.abort(), timeoutMs) : 0;
  let r;
  try {
    const opts = { method, credentials: 'same-origin' };
    if (ctrl) opts.signal = ctrl.signal;
    if (body !== undefined) {
      opts.headers = { 'content-type': 'application/json' };
      opts.body = JSON.stringify(body);
    }
    r = await fetch('/api/hermes/push', opts);
  } catch (err) {
    if (err && err.name === 'AbortError') {
      const e = new Error('O servidor demorou demais para responder. Tente novamente.');
      e.code = 'timeout';
      throw e;
    }
    const e = new Error('Sem conexão com a internet.');
    e.code = 'offline';
    throw e;
  } finally {
    if (timer) clearTimeout(timer);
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

function base64UrlToUint8Array(base64url) {
  const s = String(base64url || '').trim();
  if (!/^[A-Za-z0-9_-]{16,256}$/.test(s)) {
    const e = new Error('Chave de notificação inválida recebida do servidor.');
    e.code = 'invalid_key';
    throw e;
  }
  const pad = '='.repeat((4 - (s.length % 4)) % 4);
  const b64 = (s + pad).replace(/-/g, '+').replace(/_/g, '/');
  const bin = atob(b64);
  const out = new Uint8Array(bin.length);
  for (let i = 0; i < bin.length; i++) out[i] = bin.charCodeAt(i);
  return out;
}

function pedirPermissaoNotificacao() {
  if (typeof Notification === 'undefined' || typeof Notification.requestPermission !== 'function') {
    return Promise.resolve('denied');
  }
  try {
    const p = Notification.requestPermission();
    if (p && typeof p.then === 'function') return p;
  } catch {
    // fallback para assinatura antiga por callback
  }
  return new Promise(resolve => {
    try { Notification.requestPermission(resolve); } catch { resolve('denied'); }
  });
}

async function getSwRegistration(timeoutMs = SW_TIMEOUT_MS, allowRegister = true) {
  if (!('serviceWorker' in navigator)) {
    const e = new Error('Service Worker indisponível neste navegador.');
    e.code = 'sem_suporte';
    throw e;
  }
  let reg = await withTimeout(navigator.serviceWorker.getRegistration(), timeoutMs, 'Demorou demais para consultar o serviço de avisos.');
  if (reg && reg.active && reg.pushManager) return reg;
  if (!reg && allowRegister) {
    reg = await withTimeout(navigator.serviceWorker.register('/sw.js'), timeoutMs, 'Demorou demais para registrar o serviço de avisos.');
  }
  if (reg && reg.pushManager && !navigator.serviceWorker.ready) return reg;
  const ready = await withTimeout(navigator.serviceWorker.ready, timeoutMs, 'Demorou demais para ativar o serviço de avisos.');
  return ready || reg;
}

function sameAppKey(sub, expectedBytes) {
  const k = sub && sub.options && sub.options.applicationServerKey;
  if (!k) return true;
  const a = new Uint8Array(k);
  if (a.length !== expectedBytes.length) return false;
  for (let i = 0; i < a.length; i++) if (a[i] !== expectedBytes[i]) return false;
  return true;
}

function fmtPushErr(e) {
  if (!e) return 'Não consegui atualizar os avisos neste aparelho.';
  if (e.code === 'offline') return 'Sem conexão com a internet. Tente novamente quando voltar online.';
  if (e.code === 'timeout') return e.message || 'A operação demorou demais. Tente novamente.';
  if (e.name === 'NotAllowedError') return 'Permissão de notificações bloqueada neste navegador.';
  return e.message || 'Não consegui atualizar os avisos neste aparelho.';
}

/* ---------- modos locais por conversa ---------- */
export function getModoConversa(cid) {
  const key = cid || DRAFT_CID;
  const m = modoPorConv.get(key) || 'smart';
  if (m === 'yolo' && !yoloConfirmadoPorConv.has(key)) return 'smart';
  return m === 'manual' || m === 'yolo' ? m : 'smart';
}

export function transferirModoEntrada(newCid) {
  if (!newCid) return;
  const m = modoPorConv.get(DRAFT_CID);
  const conf = yoloConfirmadoPorConv.has(DRAFT_CID);
  modoPorConv.delete(DRAFT_CID);
  yoloConfirmadoPorConv.delete(DRAFT_CID);
  if (m === 'manual') {
    modoPorConv.set(newCid, 'manual');
  } else if (m === 'yolo' && conf) {
    modoPorConv.set(newCid, 'yolo');
    yoloConfirmadoPorConv.add(newCid);
  }
}

export function limparModoEntrada(opts = {}) {
  yoloConfirmadoPorConv.delete(DRAFT_CID);
  if (opts.manterManual && modoPorConv.get(DRAFT_CID) === 'manual') return;
  modoPorConv.delete(DRAFT_CID);
}

export function runEmYolo(cid, activeRun) {
  if (!cid) return false;
  if (activeRun && activeRun.msg && activeRun.msg.modo === 'yolo') return true;
  const info = runModoPorConv.get(cid);
  if (!info || info.modo !== 'yolo') return false;
  if (!activeRun) return false;
  return !info.runId || !activeRun.runId || info.runId === activeRun.runId;
}

export function prepararModoParaEnvio(cid) {
  const m = getModoConversa(cid);
  if (m === 'yolo' && cid && yoloConfirmadoPorConv.has(cid)) {
    return { modo: 'yolo', confirmarYolo: true };
  }
  if (m === 'manual') return { modo: 'manual' };
  return { modo: 'smart' };
}

export function consumirYoloConversa(cid) {
  if (!cid || host.una()) return;
  const eraYolo = modoPorConv.get(cid) === 'yolo' || yoloConfirmadoPorConv.has(cid);
  if (modoPorConv.get(cid) === 'yolo') modoPorConv.delete(cid);
  yoloConfirmadoPorConv.delete(cid);
  if (eraYolo) {
    patchControlesComposerDOM();
    patchPermSheetDOM();
  }
}

export function marcarRunModo(cid, runId, modo) {
  if (!cid || !runId) return;
  if (modo === 'yolo') runModoPorConv.set(cid, { runId, modo: 'yolo' });
  else if (runModoPorConv.has(cid) && runModoPorConv.get(cid).runId === runId) runModoPorConv.delete(cid);
  patchControlesComposerDOM();
  patchPermSheetDOM();
}

export function limparRunModo(cid, runId) {
  if (!cid) return;
  const cur = runModoPorConv.get(cid);
  if (!cur) return;
  if (!runId || cur.runId === runId) {
    runModoPorConv.delete(cid);
    patchControlesComposerDOM();
    patchPermSheetDOM();
  }
}

export function limparConversaControles(cid) {
  if (!cid) return;
  modoPorConv.delete(cid);
  yoloConfirmadoPorConv.delete(cid);
  runModoPorConv.delete(cid);
}

/* ---------- HTML do botão compacto (#hm-permissao) e da faixa YOLO ---------- */
export function permissaoBotaoHTML(cid, activeRun) {
  const modo = getModoConversa(cid);
  const liveYolo = runEmYolo(cid, activeRun);
  const visual = liveYolo ? 'yolo' : modo;
  const info = MODOS[modo] || MODOS.smart;
  const lbl = liveYolo ? 'YOLO' : info.curto;
  const estadoTxt = liveYolo
    ? 'YOLO em uso nesta resposta'
    : modo === 'yolo'
      ? host.una() ? 'YOLO ligado nesta conversa' : 'YOLO armado só para a próxima resposta'
      : modo === 'manual'
        ? 'Perguntar antes de alterar e antes de enviar'
        : 'Inteligente (padrão)';
  const avisoTxt = pushState.ativo ? ' · Avisos ativos' : '';
  return `<button type="button" id="hm-permissao" class="ec-perm-btn ec-m-${visual}${liveYolo ? ' is-live' : ''}" data-act="hmperm" aria-haspopup="dialog" aria-label="Permissões e avisos: ${esc(estadoTxt + avisoTxt)}" title="Permissões e avisos">
    ${ecSvg(visual)}
    <span class="ec-perm-lbl">${esc(lbl)}</span>
    ${liveYolo ? '<span class="ec-perm-live" aria-hidden="true"></span>' : pushState.ativo ? '<span class="ec-perm-dot" aria-hidden="true"></span>' : ''}
  </button>`;
}

export function modoFaixaHTML(cid, activeRun) {
  const key = cid || DRAFT_CID;
  const modo = getModoConversa(key);
  const liveYolo = cid ? runEmYolo(cid, activeRun) : false;
  if (modo === 'yolo') {
    return `<div class="hm-yolo-faixa" role="status" aria-live="polite">
      <span class="ln wa grow">${host.una() ? '[YOLO] ligado nesta conversa e nos agentes dela.' : '[YOLO] no próximo envio. Depois, volta para Inteligente.'}</span>
      <button type="button" class="tag am hm-yolo-off" data-act="hmyoloff" aria-label="Desativar modo YOLO">desativar</button>
    </div>`;
  }
  if (liveYolo) {
    return `<div class="hm-yolo-faixa is-live" role="status" aria-live="polite">
      <span class="ln wa grow">[YOLO] em uso nesta resposta. Aprovações automáticas.</span>
    </div>`;
  }
  return '';
}

export function patchControlesComposerDOM() {
  const r = route();
  if (r !== 'hermes') {
    if (r === 'hoje' && typeof host.patchModelChip === 'function') host.patchModelChip();
    return;
  }
  const cid = host.getConvId();
  const run = cid ? host.getActiveRun(cid) : null;
  const btn = $('#hm-permissao');
  if (btn && cid) {
    const tmp = document.createElement('div');
    tmp.innerHTML = permissaoBotaoHTML(cid, run);
    if (tmp.firstElementChild) btn.replaceWith(tmp.firstElementChild);
  }
  const slot = $('#hm-modo-slot');
  if (slot) slot.innerHTML = modoFaixaHTML(cid, run);
  if (typeof host.patchModelChip === 'function') host.patchModelChip();
}

/* ---------- folha "Permissões e avisos" ---------- */
function estadoPushTexto() {
  switch (pushState.status) {
    case 'verificando':
      return { sub: 'Verificando neste aparelho…', subCls: '', help: 'O aviso pode mostrar o título da conversa, mas não o texto da resposta.', dis: true };
    case 'ativando':
      return { sub: 'Ativando neste aparelho…', subCls: '', help: 'Aguardando confirmação do navegador e do servidor.', dis: true };
    case 'desativando':
      return { sub: 'Desativando neste aparelho…', subCls: '', help: 'Removendo a inscrição deste aparelho.', dis: true };
    case 'ativo':
      return { sub: 'Ativo neste aparelho', subCls: 'ok', help: 'Quando a resposta fica pronta, o aviso pode mostrar o título da conversa. Toque para abrir.', dis: false };
    case 'negado':
      return { sub: 'Bloqueado no navegador', subCls: 'err', help: 'A permissão de notificações foi negada. Libere este site nas configurações do navegador ou do aparelho e reabra esta folha.', dis: true };
    case 'ios_instalar':
      return { sub: 'Precisa estar na Tela de Início', subCls: 'err', help: 'No iPhone ou iPad, toque em Compartilhar e depois em “Adicionar à Tela de Início”, e abra a Rami pelo ícone instalado para ativar avisos.', dis: true };
    case 'sem_suporte':
      return { sub: 'Indisponível neste navegador', subCls: 'err', help: 'Este navegador não oferece suporte a notificações push em segundo plano.', dis: true };
    case 'nao_configurado':
      return { sub: 'Indisponível no servidor', subCls: 'err', help: 'As notificações push ainda não foram configuradas no servidor.', dis: true };
    default:
      return { sub: 'Desativado neste aparelho', subCls: '', help: 'A permissão só é pedida quando você ativar. O título da conversa pode aparecer na tela bloqueada.', dis: false };
  }
}

function permSheetBodyHTML() {
  const cid = host.getConvId();
  const run = cid ? host.getActiveRun(cid) : null;
  const modo = getModoConversa(cid);
  const liveYolo = runEmYolo(cid, run);
  const pInfo = estadoPushTexto();
  const modoAtualTxt = liveYolo
    ? 'Em uso: YOLO'
    : modo === 'yolo'
      ? host.una() ? 'YOLO ligado' : 'Próxima resposta: YOLO'
      : `Modo atual: ${(MODOS[modo] || MODOS.smart).nome}`;
  const stateCls = (liveYolo || modo === 'yolo') ? ' is-yolo' : modo === 'manual' ? ' is-manual' : '';

  const opcoes = ['smart', 'manual', 'yolo'].map(id => {
    const m = modoInfo(id);
    const on = modo === id;
    const pend = id === 'yolo' && yoloPendenteConfirmacao && !on;
    return `<button type="button" class="ec-mode${id === 'yolo' ? ' is-yolo-opt' : ''}${pend ? ' is-pending' : ''}" role="radio" aria-checked="${on ? 'true' : 'false'}" data-act="hmsetmodo" data-val="${id}">
      <span class="ec-mode-radio" aria-hidden="true"></span>
      <span class="ec-mode-tx">
        <span class="ec-mode-top">
          <span class="ec-mode-nm">${esc(m.nome)}</span>
          ${m.tag ? `<span class="ec-mode-tag${id === 'yolo' ? ' caution' : ''}">${esc(m.tag)}</span>` : ''}
        </span>
        <span class="ec-mode-desc">${esc(m.desc)}</span>
        ${m.nota ? `<span class="ec-mode-note">${esc(m.nota)}</span>` : ''}
      </span>
    </button>`;
  }).join('');

  return `
    <div class="ec-sheet-head">
      <h2>Permissões e avisos</h2>
      <span class="ec-sheet-state${stateCls}" role="status">${esc(modoAtualTxt)}</span>
    </div>

    <section class="ec-sec" aria-labelledby="ec-sec-modo">
      <h3 id="ec-sec-modo" class="ec-sec-h">Modo desta conversa</h3>
      <p class="ec-sec-sub">${host.una() ? 'Vale na hora, também para os agentes desta conversa, até você mudar.' : 'A escolha vale nesta conversa até recarregar o app.'}</p>
      ${liveYolo ? `<div class="ec-yolo-live-box" role="status">
        <span class="ec-yolo-bar-ic" aria-hidden="true">${ecSvg('yolo')}</span>
        <span>A resposta em andamento está rodando em <b>YOLO</b>. Você pode interrompê-la a qualquer momento pelo botão Parar ou negar pedidos que aparecerem.</span>
      </div>` : ''}
      <div class="ec-modes" role="radiogroup" aria-label="Modo de permissão desta conversa">
        ${opcoes}
      </div>
      ${yoloPendenteConfirmacao && modo !== 'yolo' ? `<div id="ec-yolo-box" class="ec-yolo-confirm" role="region" aria-labelledby="ec-yolo-h">
        <p id="ec-yolo-h" class="ec-yolo-confirm-h">${ecSvg('warn')}<span>Confirmar risco do modo YOLO?</span></p>
        <ul class="ec-yolo-list">
          ${host.una() ? '<li>A Rami e os agentes desta conversa vão apagar, publicar e mudar o que for preciso <b>sem perguntar</b>, até você desligar.</li>' : '<li>Vale <b>somente para a próxima resposta</b> desta conversa e volta para Inteligente assim que enviar.</li>'}
          <li>Após o envio, fechar o app não interrompe as aprovações.</li>
          <li>Pode executar comandos e alterar arquivos sem perguntar. </li>
          ${host.una() ? '' : '<li>Não retira bloqueios do servidor nem confirmações obrigatórias para exclusões e finanças.</li>'}
          <li>Você pode parar a execução. Ações já autorizadas não são desfeitas.</li>
        </ul>
        <div class="ec-yolo-acts">
          <button type="button" class="btn sm" data-act="hmyolocancel">Cancelar</button>
          <button type="button" id="ec-yolo-confirm" class="btn sm ec-yolo-go" data-act="hmyoloconfirm">Confirmar YOLO</button>
        </div>
      </div>` : ''}
      ${modo === 'yolo' ? `<div class="ec-yolo-live-box" role="status">
        <span class="ec-yolo-bar-ic" aria-hidden="true">${ecSvg('yolo')}</span>
        <span>${host.una() ? 'YOLO ligado nesta conversa.' : 'YOLO confirmado para a próxima mensagem desta conversa.'} <button type="button" class="btn sm mt-2" data-act="hmyoloff">Voltar para Inteligente</button></span>
      </div>` : ''}
    </section>

    <section class="ec-sec" aria-labelledby="ec-sec-avisos">
      <h3 id="ec-sec-avisos" class="ec-sec-h">Avisos neste aparelho</h3>
      <div class="ec-push-card">
        <button type="button" id="hm-avisos" class="hm-switch ec-push-sw" role="switch" aria-checked="${pushState.ativo ? 'true' : 'false'}" data-act="hmavisos"${pInfo.dis || pushState.busy ? ' disabled' : ''}>
          <span class="ec-push-txt">
            <span class="ec-push-title">Notificações quando a Rami responder</span>
            <span class="ec-push-sub${pInfo.subCls ? ' ' + pInfo.subCls : ''}">${esc(pInfo.sub)}</span>
          </span>
          <span class="hm-switch-k" aria-hidden="true"></span>
        </button>
        <p class="ec-push-help">${esc(pInfo.help)}</p>
        ${pushState.erro ? `<p id="ec-push-msg" class="ec-push-err" role="alert">${esc(pushState.erro)}</p>` : ''}
      </div>
    </section>

    <div class="btns"><span class="sp"></span><button type="button" class="btn pri" data-act="close">Fechar</button></div>`;
}

// Bloco "Permissão" de MODELO.CFG: três linhas com a caixa à direita e a descrição da marcada embaixo.
export function permissaoSecaoHTML() {
  const cid = activeCid();
  const realCid = host.getConvId();
  const run = realCid ? host.getActiveRun(realCid) : null;
  const modo = getModoConversa(cid);
  const liveYolo = realCid ? runEmYolo(realCid, run) : false;
  const ativoInfo = MODOS[modo] || MODOS.smart;
  const desc = ativoInfo.id === 'smart'
    ? `Inteligente ${ativoInfo.desc.charAt(0).toLowerCase()}${ativoInfo.desc.slice(1)}`
    : `${ativoInfo.nome}: ${ativoInfo.desc}${ativoInfo.nota ? ' ' + ativoInfo.nota : ''}`;

  const itens = [
    { id: 'smart', etq: 'padrão', etqCls: 'bl' },
    { id: 'manual', etq: '', etqCls: '' },
    { id: 'yolo', etq: 'só a próxima resposta', etqCls: 'am' },
  ].map(it => {
    const m = MODOS[it.id];
    const on = modo === it.id;
    const pend = it.id === 'yolo' && yoloPendenteConfirmacao && !on;
    return `<button type="button" class="row hm-row hm-perm-op${on ? ' on' : ''}${pend ? ' is-pending' : ''}" role="radio" aria-checked="${on ? 'true' : 'false'}" data-act="hmsetmodo" data-val="${it.id}">
      <span class="rowx grow hm-row-etq">
        <span class="t1">${esc(m.nome)}</span>
        ${it.etq ? `<span class="tag ${it.etqCls}">${esc(it.etq)}</span>` : ''}
      </span>
      <span class="chk hm-chk" aria-hidden="true"></span>
    </button>`;
  }).join('');

  return `
    <h3 class="sec">Permissão</h3>
    ${liveYolo ? '<p class="hm-yolo-nota" role="status">A resposta em andamento está rodando em <b>YOLO</b>. Você pode interrompê-la pelo botão Parar.</p>' : ''}
    <div class="col hm-perm-ops" role="radiogroup" aria-label="Nível de permissão">
      ${itens}
    </div>
    <p class="mut hm-perm-desc">${esc(desc)}</p>
    ${yoloPendenteConfirmacao && modo !== 'yolo' ? `<div id="ec-yolo-box" class="hm-yolo-box" role="region" aria-labelledby="ec-yolo-h">
      <p id="ec-yolo-h" class="dg hm-yolo-ttl">Confirmar o risco do modo YOLO?</p>
      <ul class="hm-yolo-lista">
        <li>Vale <b>somente para a próxima resposta</b> desta conversa e volta para Inteligente assim que enviar.</li>
        <li>Após o envio, fechar o app não interrompe as aprovações.</li>
        <li>Pode executar comandos e alterar arquivos sem perguntar. A verificação ocorre a cada minuto, por até 2 h.</li>
        <li>Não retira bloqueios do servidor nem confirmações obrigatórias para exclusões e finanças.</li>
        <li>Você pode parar a execução. Ações já autorizadas não são desfeitas.</li>
      </ul>
      <div class="rowx hm-yolo-btns">
        <span class="grow"></span>
        <button type="button" class="btn" data-act="hmyolocancel">Cancelar</button>
        <button type="button" id="ec-yolo-confirm" class="btn hm-yolo-ok" data-act="hmyoloconfirm">Confirmar YOLO</button>
      </div>
    </div>` : ''}
    ${modo === 'yolo' ? `<div class="rowx hm-yolo-nota hm-yolo-armado" role="status">
      <span class="grow">YOLO confirmado para a próxima mensagem.</span>
      <button type="button" class="btn" data-act="hmyoloff">Voltar para Inteligente</button>
    </div>` : ''}`;
}

// Bloco "Avisos" da RAMI.CFG: a linha com a caixa, a etiqueta do estado neste aparelho e a ajuda.
export function avisosSecaoHTML() {
  const pInfo = estadoPushTexto();
  return `<button type="button" id="hm-avisos" class="row hm-row hm-row-topo" role="switch" aria-checked="${pushState.ativo ? 'true' : 'false'}" data-act="hmavisos"${pInfo.dis || pushState.busy ? ' disabled' : ''}>
      <span class="col grow hm-row-tx">
        <span>Avisos no celular</span>
        <span class="hm-row-etq"><span class="tag${pInfo.subCls === 'ok' ? ' bl' : pInfo.subCls === 'err' ? ' am' : ''}">${esc(pInfo.sub)}</span></span>
        <span class="mut hm-ajuda">${esc(pInfo.help)}</span>
      </span>
      <span class="chk hm-chk" aria-hidden="true"></span>
    </button>
    ${pushState.erro ? `<p id="ec-push-msg" class="hm-aviso-erro" role="alert">${esc(pushState.erro)}</p>` : ''}`;
}

export function prepararPushParaFolha() {
  pushState.erro = '';
  if (!pushState.busy) {
    const st = estadoLocalPushSync();
    if (st !== 'ativo') pushState.ativo = false;
    if (st !== 'inativo' || pushState.status !== 'nao_configurado') pushState.status = st;
  }
  sincronizarEstadoPush(true);
}

export function resetYoloPendente() {
  yoloPendenteConfirmacao = false;
}

function patchPermSheetDOM() {
  const body = $('#ec-sheet-body');
  if (body) {
    const ativo = body.contains(document.activeElement) ? document.activeElement : null;
    body.innerHTML = permSheetBodyHTML();
    if (ativo) {
      const novo = [...body.querySelectorAll('button')].find(b => b.dataset.act === ativo.dataset.act && b.dataset.val === ativo.dataset.val);
      novo?.focus({ preventScroll: true });
    }
  }
  const modPerm = $('#hm-models-perm');
  if (modPerm) {
    const ativo = modPerm.contains(document.activeElement) ? document.activeElement : null;
    modPerm.innerHTML = permissaoSecaoHTML();
    if (ativo) {
      const novo = [...modPerm.querySelectorAll('button')].find(b => b.dataset.act === ativo.dataset.act && b.dataset.val === ativo.dataset.val);
      novo?.focus({ preventScroll: true });
    }
  }
  const ajAvisos = $('#hm-ajustes-avisos');
  if (ajAvisos) {
    const ativo = ajAvisos.contains(document.activeElement) ? document.activeElement : null;
    ajAvisos.innerHTML = avisosSecaoHTML();
    if (ativo && ativo.id === 'hm-avisos') {
      const novo = $('#hm-avisos');
      novo?.focus({ preventScroll: true });
    }
  }
}

export function hmOpenPermSheet() {
  yoloPendenteConfirmacao = false;
  pushState.erro = '';
  if (!pushState.busy) {
    const st = estadoLocalPushSync();
    if (st !== 'ativo') pushState.ativo = false;
    if (st !== 'inativo' || pushState.status !== 'nao_configurado') pushState.status = st;
  }
  $('#layer').innerHTML = sheet(`<div id="ec-sheet-body" class="ec-sheet-body">${permSheetBodyHTML()}</div>`, 'Permissões e avisos', 'div', '', 'ec-sheet');
  sincronizarEstadoPush(true);
}

export function hmSetModo(val) {
  const cid = activeCid(), antes = getModoConversa(cid);
  if (val === 'smart' || val === 'manual') {
    if (antes !== val) gravarModo(cid, val, antes);
    yoloPendenteConfirmacao = false;
    yoloConfirmadoPorConv.delete(cid);
    if (val === 'smart') modoPorConv.delete(cid);
    else modoPorConv.set(cid, 'manual');
    buzz(5);
    patchPermSheetDOM();
    patchControlesComposerDOM();
    return;
  }
  if (val === 'yolo') {
    if (getModoConversa(cid) === 'yolo') return;
    yoloPendenteConfirmacao = true;
    buzz(5);
    patchPermSheetDOM();
    requestAnimationFrame(() => {
      const box = $('#ec-yolo-box');
      if (box) try { box.scrollIntoView({ block: 'nearest' }); } catch {}
      const btn = $('#ec-yolo-confirm');
      if (btn) try { btn.focus({ preventScroll: true }); } catch {}
    });
  }
}

export function hmConfirmarYolo() {
  const cid = activeCid();
  if (!yoloPendenteConfirmacao) return;
  yoloPendenteConfirmacao = false;
  gravarModo(cid, 'yolo', getModoConversa(cid));
  modoPorConv.set(cid, 'yolo');
  yoloConfirmadoPorConv.add(cid);
  buzz(8);
  patchPermSheetDOM();
  patchControlesComposerDOM();
}

export function hmCancelarYolo() {
  yoloPendenteConfirmacao = false;
  patchPermSheetDOM();
}

export function hmDesativarYolo() {
  const cid = activeCid();
  yoloPendenteConfirmacao = false;
  if (host.una()) { sincronizarModo(cid, 'smart'); gravarModo(cid, 'smart', 'yolo'); } else consumirYoloConversa(cid);
  buzz(5);
}

/* ---------- confirmação de envio no modo Perguntar (sem perder rascunho/anexos) ---------- */
export function abrirConfirmacaoEnvioManual({ texto, anexos = [], extraIds = [], onConfirm }) {
  pendingManualSend = { onConfirm };
  const totalAnexos = anexos.length + extraIds.length;
  const nomesAnexos = anexos.map(a => a && a.nome).filter(Boolean);
  const resumoAnexos = totalAnexos
    ? (nomesAnexos.length
        ? `${totalAnexos} ${totalAnexos === 1 ? 'anexo' : 'anexos'}: ${nomesAnexos.slice(0, 3).join(', ')}${nomesAnexos.length > 3 ? '…' : ''}`
        : `${totalAnexos} ${totalAnexos === 1 ? 'anexo' : 'anexos'}`)
    : '';
  const trecho = texto.length > 420 ? texto.slice(0, 420) + '…' : texto;

  $('#layer').innerHTML = sheet(`
    <div class="ec-sheet-head">
      <h2>Confirmar envio</h2>
      <span class="ec-sheet-state is-manual">Modo Perguntar</span>
    </div>
    <div class="ec-send-prev">
      ${trecho ? `<p class="ec-send-txt">${esc(trecho)}</p>` : ''}
      ${resumoAnexos ? `<div class="ec-send-atts">${esc(resumoAnexos)}</div>` : ''}
    </div>
    <p class="ec-send-note">A Rami receberá instrução para apresentar um plano e pedir sua confirmação antes de alterar algo (não é bloqueio técnico). Se voltar, seu rascunho e anexos continuam intactos.</p>
    <div class="btns">
      <span class="sp"></span>
      <button type="button" class="btn" data-act="hmconfcancel">Voltar e editar</button>
      <button type="button" id="ec-send-go" class="btn pri" data-act="hmconfsend">Enviar agora</button>
    </div>
  `, 'Confirmar envio da mensagem', 'div', '', 'ec-send-dlg');
  requestAnimationFrame(() => {
    const goBtn = $('#ec-send-go');
    if (goBtn) try { goBtn.focus({ preventScroll: true }); } catch {}
  });
}

export function hmConfirmarEnvioManual() {
  const pend = pendingManualSend;
  pendingManualSend = null;
  closeLayer();
  if (pend && typeof pend.onConfirm === 'function') pend.onConfirm();
}

export function hmCancelarEnvioManual() {
  pendingManualSend = null;
  closeLayer();
  requestAnimationFrame(() => {
    const inp = $('#hm-input');
    if (inp) try { inp.focus(); } catch {}
  });
}

/* ---------- notificações push do aparelho (#hm-avisos) ---------- */
export async function sincronizarEstadoPush(consultarServidor = false) {
  if (pushState.busy) return;
  const seq = ++pushState.syncSeq;

  if (isIos() && !isStandalone()) {
    pushState.ativo = false;
    pushState.status = 'ios_instalar';
    patchPermSheetDOM();
    patchControlesComposerDOM();
    return;
  }
  if (!hasPushSupport()) {
    pushState.ativo = false;
    pushState.status = 'sem_suporte';
    patchPermSheetDOM();
    patchControlesComposerDOM();
    return;
  }
  if (Notification.permission === 'denied') {
    pushState.ativo = false;
    pushState.status = 'negado';
    patchPermSheetDOM();
    patchControlesComposerDOM();
    return;
  }

  let sub = null;
  try {
    const reg = await withTimeout(navigator.serviceWorker.getRegistration(), 4000);
    if (reg && reg.pushManager) {
      sub = await withTimeout(reg.pushManager.getSubscription(), 4000);
    }
  } catch {
    sub = null;
  }
  if (seq !== pushState.syncSeq || pushState.busy) return;

  if (sub && Notification.permission === 'granted') {
    pushState.ativo = true;
    pushState.endpoint = sub.endpoint || '';
    pushState.status = 'ativo';
  } else {
    pushState.ativo = false;
    pushState.endpoint = '';
    pushState.status = 'inativo';
  }
  patchPermSheetDOM();
  patchControlesComposerDOM();

  if (consultarServidor && (typeof navigator === 'undefined' || navigator.onLine !== false)) {
    try {
      const r = await pushReq('GET', undefined, 8000);
      if (seq !== pushState.syncSeq || pushState.busy) return;
      const chave = (r && typeof r.chave === 'string' && r.chave.trim()) ? r.chave.trim() : null;
      pushState.chave = chave;
      pushState.chaveCarregada = true;
      if (!chave && !pushState.ativo) {
        pushState.status = 'nao_configurado';
        patchPermSheetDOM();
      }
    } catch {
      // offline ou timeout durante leitura silenciosa: mantém estado local e trata ao clicar
    }
  }
}

export async function hmToggleAvisos() {
  if (pushState.busy) return;
  pushState.erro = '';

  if (isIos() && !isStandalone()) {
    pushState.ativo = false;
    pushState.status = 'ios_instalar';
    patchPermSheetDOM();
    return;
  }
  if (!hasPushSupport()) {
    pushState.ativo = false;
    pushState.status = 'sem_suporte';
    patchPermSheetDOM();
    return;
  }
  if (typeof navigator !== 'undefined' && navigator.onLine === false) {
    pushState.erro = 'Sem conexão com a internet. Tente novamente quando voltar online.';
    patchPermSheetDOM();
    toast(pushState.erro);
    return;
  }

  // DESATIVAR (desinscrição)
  if (pushState.ativo) {
    pushState.busy = true;
    pushState.status = 'desativando';
    patchPermSheetDOM();
    try {
      const reg = await getSwRegistration(SW_TIMEOUT_MS, false);
      const sub = reg && reg.pushManager
        ? await withTimeout(reg.pushManager.getSubscription(), SW_TIMEOUT_MS, 'Demorou demais para ler a inscrição deste aparelho.')
        : null;
      const endpoint = (sub && sub.endpoint) || pushState.endpoint || '';
      if (endpoint) {
        try {
          await pushReq('DELETE', { endpoint });
        } catch (e) {
          if (e.status !== 404) throw e;
        }
      }
      if (sub) {
        await withTimeout(sub.unsubscribe(), SW_TIMEOUT_MS, 'Demorou demais para desativar os avisos neste aparelho.');
      }
      pushState.ativo = false;
      pushState.endpoint = '';
      pushState.status = 'inativo';
      pushState.erro = '';
      buzz(5);
      toast('Avisos desativados neste aparelho.');
    } catch (e) {
      pushState.erro = fmtPushErr(e);
      pushState.status = pushState.ativo ? 'ativo' : 'inativo';
      toast(pushState.erro);
    } finally {
      pushState.busy = false;
      patchPermSheetDOM();
      patchControlesComposerDOM();
    }
    return;
  }

  // ATIVAR (gesto explícito -> Notification.requestPermission -> PushManager -> PUT)
  if (Notification.permission === 'denied') {
    pushState.status = 'negado';
    pushState.ativo = false;
    patchPermSheetDOM();
    return;
  }
  if (pushState.chaveCarregada && !pushState.chave) {
    pushState.status = 'nao_configurado';
    pushState.erro = 'Os avisos push ainda não foram configurados no servidor.';
    patchPermSheetDOM();
    return;
  }

  pushState.busy = true;
  pushState.status = 'ativando';
  patchPermSheetDOM();

  // chama Notification.requestPermission diretamente no gesto do clique (requisito Safari/iOS)
  let permPromise = null;
  if (Notification.permission === 'default') {
    permPromise = pedirPermissaoNotificacao();
  }

  let subCriada = null;
  try {
    const perm = permPromise ? await permPromise : Notification.permission;
    if (perm === 'denied') {
      pushState.ativo = false;
      pushState.status = 'negado';
      pushState.erro = '';
      return;
    }
    if (perm !== 'granted') {
      pushState.ativo = false;
      pushState.status = 'inativo';
      pushState.erro = 'Permissão não concedida. Toque novamente se quiser ativar.';
      return;
    }

    const cfg = await pushReq('GET');
    const chave = (cfg && typeof cfg.chave === 'string' && cfg.chave.trim()) ? cfg.chave.trim() : null;
    pushState.chave = chave;
    pushState.chaveCarregada = true;
    if (!chave) {
      pushState.ativo = false;
      pushState.status = 'nao_configurado';
      pushState.erro = 'Os avisos push ainda não foram configurados no servidor.';
      return;
    }

    const appServerKey = base64UrlToUint8Array(chave);
    const reg = await getSwRegistration(SW_TIMEOUT_MS, true);
    if (!reg || !reg.pushManager) {
      pushState.ativo = false;
      pushState.status = 'sem_suporte';
      pushState.erro = 'Gerenciador de notificações push indisponível neste navegador.';
      return;
    }

    let sub = await withTimeout(reg.pushManager.getSubscription(), SW_TIMEOUT_MS, 'Demorou demais para verificar a inscrição.');
    if (sub && !sameAppKey(sub, appServerKey)) {
      if (sub.endpoint) await pushReq('DELETE', { endpoint: sub.endpoint }).catch(() => {});
      await sub.unsubscribe().catch(() => {});
      sub = null;
    }
    if (!sub) {
      try {
        sub = await withTimeout(
          reg.pushManager.subscribe({ userVisibleOnly: true, applicationServerKey: appServerKey }),
          PUSH_TIMEOUT_MS,
          'Demorou demais para ativar as notificações neste aparelho.',
        );
        subCriada = sub;
      } catch (err) {
        // chave antiga salva no navegador: remove e tenta assinar de novo uma vez
        if (err && err.name === 'InvalidStateError') {
          const antiga = await reg.pushManager.getSubscription().catch(() => null);
          if (antiga) {
            if (antiga.endpoint) await pushReq('DELETE', { endpoint: antiga.endpoint }).catch(() => {});
            await antiga.unsubscribe().catch(() => {});
          }
          sub = await withTimeout(
            reg.pushManager.subscribe({ userVisibleOnly: true, applicationServerKey: appServerKey }),
            PUSH_TIMEOUT_MS,
            'Demorou demais para ativar as notificações neste aparelho.',
          );
          subCriada = sub;
        } else {
          throw err;
        }
      }
    }

    const jsonSub = typeof sub.toJSON === 'function' ? sub.toJSON() : null;
    if (!jsonSub || !jsonSub.endpoint) {
      throw new Error('O navegador não devolveu uma inscrição de notificação válida.');
    }

    const putRes = await pushReq('PUT', { ...jsonSub, versao: 2 });
    if (putRes?.ok !== true) {
      throw new Error('O servidor não confirmou o cadastro dos avisos.');
    }
    subCriada = null; // persistida no servidor
    pushState.ativo = true;
    pushState.endpoint = jsonSub.endpoint;
    pushState.status = 'ativo';
    pushState.erro = '';
    buzz(6);
    toast('Avisos ativados neste aparelho.');
  } catch (e) {
    if (subCriada) {
      await subCriada.unsubscribe().catch(() => {});
    }
    pushState.ativo = false;
    pushState.status = Notification.permission === 'denied' ? 'negado' : 'inativo';
    pushState.erro = fmtPushErr(e);
    toast(pushState.erro);
  } finally {
    pushState.busy = false;
    patchPermSheetDOM();
    patchControlesComposerDOM();
  }
}

/* ---------- deep-link (/?conversa=...#hermes), partida fria após login e SW postMessage ---------- */
function salvarAlvo(cid) {
  if (!isValidConvId(cid)) return;
  alvoPendenteMem = cid;
  try {
    sessionStorage.setItem(ALVO_CONV_KEY, JSON.stringify({ cid, ts: Date.now() }));
  } catch {}
}

function lerAlvo() {
  if (alvoPendenteMem && isValidConvId(alvoPendenteMem)) return alvoPendenteMem;
  try {
    const raw = JSON.parse(sessionStorage.getItem(ALVO_CONV_KEY) || 'null');
    if (raw && isValidConvId(raw.cid) && Date.now() - Number(raw.ts || 0) < ALVO_TTL_MS) {
      alvoPendenteMem = raw.cid;
      return raw.cid;
    }
    sessionStorage.removeItem(ALVO_CONV_KEY);
  } catch {}
  return null;
}

function limparAlvo() {
  alvoPendenteMem = null;
  try { sessionStorage.removeItem(ALVO_CONV_KEY); } catch {}
}

export function temAlvoPendente() {
  return !!lerAlvo();
}

function capturarAlvoDaUrl() {
  try {
    const params = new URLSearchParams(location.search);
    const cid = params.get('conversa');
    if (!cid) return;
    if (isValidConvId(cid)) salvarAlvo(cid);
    params.delete('conversa');
    const qs = params.toString();
    const hash = location.hash || (isValidConvId(cid) ? '#hermes' : '');
    history.replaceState(null, '', location.pathname + (qs ? '?' + qs : '') + hash);
  } catch {}
}

async function abrirConversaAlvo(cid) {
  if (!isValidConvId(cid)) return;
  hmFecharAvisoInterno();
  host.preserveDraft();
  if (isLayerOpen() || ($('#layer') && $('#layer').innerHTML)) closeLayer();
  if (route() !== 'hermes') {
    location.hash = 'hermes';
  }
  await host.openConv(cid);
}

async function processarAlvoPendente() {
  const cid = lerAlvo();
  if (!cid) return;
  limparAlvo();
  await abrirConversaAlvo(cid);
}

/* ---------- avisos do sistema: some o aviso da conversa assim que ela é aberta ---------- */
// Fecha os avisos push desta conversa (inclusive os antigos, com tag por run). Sem conversa: só os genéricos.
export async function limparAvisosConversa(cid) {
  if (cid != null && !isValidConvId(cid)) return 0;
  if (!('serviceWorker' in navigator)) return 0;
  try {
    const reg = await navigator.serviceWorker.getRegistration();
    if (!reg || typeof reg.getNotifications !== 'function') return 0;
    const avisos = await reg.getNotifications();
    let n = 0;
    for (const a of avisos) {
      const tag = String(a.tag || '');
      if (!tag.startsWith('estela-')) continue;
      const conv = a.data && typeof a.data === 'object' ? a.data.conversa : null;
      if (cid ? conv === cid || tag === 'estela-conv-' + cid : !conv) { a.close(); n++; }
    }
    return n;
  } catch {
    return 0;
  }
}

// A conversa aberta está de fato na tela (app visível, aba Estela, conversa selecionada)?
function conversaNaTela(cid) {
  return !!cid && !document.hidden && route() === 'hermes' && host.getConvId() === cid;
}

// Conta ao service worker qual conversa está na tela, para o aviso dela chegar sem som (e ser fechado aqui).
export function informarTela() {
  try {
    const sw = 'serviceWorker' in navigator && navigator.serviceWorker.controller;
    if (!sw) return;
    const cid = host.getConvId();
    sw.postMessage({ type: 'estela:tela', conversa: conversaNaTela(cid) ? cid : null });
  } catch {}
}

export function limparAvisosDaTela() {
  informarTela();
  if (document.hidden || route() !== 'hermes') return;
  const cid = host.getConvId();
  if (cid) limparAvisosConversa(cid);
  limparAvisosConversa(null);
}

/* ---------- aviso interno quando outra conversa termina ---------- */
export function hmFecharAvisoInterno() {
  clearTimeout(inAppTimer);
  inAppTimer = 0;
  const el = $('#ec-inapp-aviso');
  if (el) el.remove();
}

export function hmAbrirConversaAviso(cid) {
  if (!isValidConvId(cid)) { hmFecharAvisoInterno(); return; }
  abrirConversaAlvo(cid);
}

export function notificarConversaConcluida({ convId, runId = '', titulo = '', erro = false }) {
  if (!isValidConvId(convId)) return;
  const chave = isValidRunId(runId) ? 'r:' + runId : 'c:' + convId;
  const agora = Date.now();
  for (const [k, ts] of avisosRecentes) {
    if (agora - ts > 12000) avisosRecentes.delete(k);
  }
  if (avisosRecentes.has(chave) || avisosRecentes.has('c:' + convId)) return;
  avisosRecentes.set(chave, agora);
  avisosRecentes.set('c:' + convId, agora);

  hmFecharAvisoInterno();
  const nome = String(titulo || host.getConvTitle(convId) || 'Outra conversa').trim();
  const el = document.createElement('div');
  el.id = 'ec-inapp-aviso';
  el.className = 'ec-inapp' + (erro ? ' is-err' : '');
  el.setAttribute('role', 'status');
  el.setAttribute('aria-live', 'polite');
  el.innerHTML = `
    <span class="ec-inapp-ic" aria-hidden="true">${erro ? ecSvg('warn') : marca(15)}</span>
    <span class="ec-inapp-tx">
      <b>${erro ? 'Uma resposta falhou' : 'Resposta pronta'}</b>
      <span>${esc(nome)}</span>
    </span>
    <button type="button" class="btn sm pri ec-inapp-open" data-act="ecopenconv" data-id="${esc(convId)}">Abrir</button>
    <button type="button" class="ec-inapp-x" data-act="eccloseaviso" aria-label="Fechar aviso">${ic('x')}</button>
  `;
  document.body.appendChild(el);
  buzz(6);
  inAppTimer = setTimeout(hmFecharAvisoInterno, INAPP_TTL_MS);
}

/* ---------- inicialização ---------- */
export function initEstelaControles(callbacks) {
  host = { ...host, ...(callbacks || {}) };
  capturarAlvoDaUrl();
  addEventListener('hashchange', informarTela);
  addEventListener('pagehide', informarTela);

  if (!swListenerBound && 'serviceWorker' in navigator) {
    swListenerBound = true;
    navigator.serviceWorker.addEventListener('message', e => {
      const d = e && e.data;
      if (d && d.type === 'estela:aviso-mostrado') {
        if (d.conversa ? conversaNaTela(d.conversa) : (!document.hidden && route() === 'hermes')) limparAvisosConversa(d.conversa || null);
        if (d.conversa && conversaNaTela(d.conversa)) host.chegou?.(d.conversa);
        return;
      }
      if (!d || d.type !== 'estela:abrir-conversa') return;
      if (d.conversa != null && !isValidConvId(d.conversa)) return;
      if (d.run != null && !isValidRunId(d.run)) return;
      if (d.conversa) {
        abrirConversaAlvo(d.conversa);
      } else {
        host.preserveDraft();
        if (route() !== 'hermes') location.hash = 'hermes';
      }
    });
  }

  document.addEventListener('visibilitychange', () => {
    informarTela();
    if (!document.hidden && ($('#ec-sheet-body') || $('#hm-ajustes-avisos'))) {
      sincronizarEstadoPush(true);
    }
  });



  // partida fria: só consome o alvo depois do login confirmado (se não logado, preserva em sessionStorage)
  if (MV && MV.ready) {
    MV.ready.then(m => {
      if (!m) return;
      processarAlvoPendente();
      // Reassocia a inscrição existente à sessão após novo login; nunca pede permissão sozinho.
      sincronizarEstadoPush(false).then(async () => {
        if (!pushState.ativo || pushState.busy || navigator.onLine === false) return;
        const reg = await navigator.serviceWorker.getRegistration();
        const sub = await reg?.pushManager?.getSubscription();
        if (!sub || pushState.busy || sub.endpoint !== pushState.endpoint) return;
        await pushReq('PUT', { ...sub.toJSON(), versao: 2 });
      }).catch(() => {
        if (pushState.ativo && !pushState.busy) {
          pushState.erro = 'Não consegui confirmar os avisos no servidor. Desative e ative novamente se o problema continuar.';
          patchPermSheetDOM();
        }
      });
    });
  }
}
