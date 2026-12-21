/* Minha Vida · ponte entre o app e o seu servidor.
   Dá ao app os dados da conta (conta().db) e as ferramentas do servidor (conta().tools: Google Agenda),
   falando com /api. Também cuida da tela de login, da fila offline e do service worker. */
import { merge3 } from '../shared/merge3.ts';
import { SGS, FOCUS, focusPath, parseBcbToday } from '../shared/taxas.ts';
import { ramiAsc } from './app/k98-asc.js';

const ME = 'mv.me', QUEUE = 'mv.queue', WCACHE = 'mv.wcache.', BASE = 'mv.base', REJ = 'mv.rej.';
let me = null, gated = false, inflight = 0;
try { me = JSON.parse(localStorage.getItem(ME) || 'null'); } catch (e) { }

function err(code, message, status, data) { const e = new Error(message); e.code = code; e.status = status; e.data = data; return e; }

async function req(method, path, body, opt) {
  let r;
  try {
    r = await fetch(path, {
      method, credentials: 'same-origin', keepalive: !!(opt && opt.keepalive),
      headers: Object.assign(body != null ? { 'content-type': 'application/json' } : {}, opt && opt.headers),
      body: body != null ? (typeof body === 'string' ? body : JSON.stringify(body)) : undefined,
    });
  } catch (e) { throw err('offline', 'Sem conexão com a internet.'); }
  let j = null; try { j = await r.json(); } catch (e) { }
  if (!r.ok) {
    if (r.status === 401) gate();
    throw err((j && j.error && j.error.code) || 'http_' + r.status, (j && j.error && j.error.message) || 'Erro ' + r.status, r.status, j);
  }
  return j || {};
}

/* ---------- quem está logado ---------- */
const ready = (async () => {
  try {
    const m = await req('GET', '/api/me');
    me = m; try { localStorage.setItem(ME, JSON.stringify(m)); } catch (e) { }
    return m;
  } catch (e) {
    if (e.status === 401) { me = null; try { localStorage.removeItem(ME); } catch (x) { } return null; }
    return me; // sem internet: segue com o que este aparelho lembra
  }
})();

/* ---------- dados (fila offline: o último estado de cada módulo espera a internet voltar) ----------
   Cada módulo tem um número de versão. Ao gravar, o app diz em qual versão se baseou; se outro aparelho
   (ou a sincronização do banco no servidor) gravou antes, o servidor recusa e devolve o que está lá.
   Aí o app junta as duas coisas (o que você mudou aqui + o que mudou lá) e grava de novo. */
// Avisa o app quando o armazenamento deste aparelho lotou (o que não foi para a conta pode se perder ao fechar).
const storageFull = what => { try { dispatchEvent(new CustomEvent('mv:storage', { detail: { what } })); } catch (x) { } };

/* ---------- armazenamento deste aparelho: IndexedDB ----------
   Os dados grandes (o app inteiro, a fila offline, as bases do merge e os saves recusados) ficam no IndexedDB:
   sem o limite de ~5 MB do localStorage e sem travar a tela a cada gravação. Tudo é lido para a memória ao abrir
   (MVStore.ready); depois get() é imediato e set() grava em segundo plano, juntando gravações seguidas.
   Na primeira vez, o que estava no localStorage é copiado para cá e apagado de lá.
   Sem IndexedDB (navegador antigo, modo privado restrito), continua no localStorage. */
const BIG = ['minhavida', QUEUE, BASE, REJ];
const MVStore = (() => {
  const mem = new Map(), dirty = new Set();
  let db = null, timer = null, writing = Promise.resolve();
  const lsGet = k => { try { const v = localStorage.getItem(k); return v == null ? null : JSON.parse(v); } catch (e) { return null; } };
  const open = () => new Promise((res, rej) => {
    const r = indexedDB.open('minhavida', 1);
    r.onupgradeneeded = () => r.result.createObjectStore('kv');
    r.onsuccess = () => res(r.result); r.onerror = () => rej(r.error); r.onblocked = () => rej(new Error('bloqueado'));
  });
  const run = (mode, fn) => new Promise((res, rej) => {
    const t = db.transaction('kv', mode), out = fn(t.objectStore('kv'));
    t.oncomplete = () => res(out); t.onerror = t.onabort = () => rej(t.error);
  });
  async function writeNow() {
    clearTimeout(timer); timer = null;
    const ks = [...dirty]; dirty.clear();
    if (!ks.length) return writing;
    if (!db) {
      for (const k of ks) { try { if (mem.has(k)) localStorage.setItem(k, JSON.stringify(mem.get(k))); else localStorage.removeItem(k); } catch (e) { storageFull(k); } }
      return writing;
    }
    writing = writing.then(() => run('readwrite', st => { for (const k of ks) mem.has(k) ? st.put(mem.get(k), k) : st.delete(k); }))
      .catch(() => { for (const k of ks) dirty.add(k); storageFull(ks[0]); });
    return writing;
  }
  const ready = (async () => {
    try {
      if (!self.indexedDB) throw new Error('sem IndexedDB');
      db = await open();
      const got = await run('readonly', st => { const out = {}; for (const k of BIG) { const r = st.get(k); r.onsuccess = () => { if (r.result !== undefined) out[k] = r.result; }; } return out; });
      let moved = false;
      for (const k of BIG) {
        if (k in got) mem.set(k, got[k]);
        else { const v = lsGet(k); if (v != null) { mem.set(k, v); dirty.add(k); moved = true; } } // veio do localStorage: migra
      }
      if (moved) { await writeNow(); if (!dirty.size) for (const k of BIG) try { localStorage.removeItem(k); } catch (e) { } }
    } catch (e) {
      db = null;
      for (const k of BIG) { const v = lsGet(k); if (v != null) mem.set(k, v); }
    }
  })();
  addEventListener('pagehide', () => { writeNow(); });
  document.addEventListener('visibilitychange', () => { if (document.visibilityState === 'hidden') writeNow(); });
  return {
    ready,
    get: k => mem.has(k) ? mem.get(k) : null,
    // ms: quanto esperar juntando gravações (padrão 250 ms; 0 = assim que possível)
    set(k, v, ms) { mem.set(k, v); dirty.add(k); if (!timer) timer = setTimeout(writeNow, ms == null ? 250 : ms); },
    remove(k) { mem.delete(k); dirty.add(k); if (!timer) timer = setTimeout(writeNow, 0); },
    flush: writeNow,
    async clear() { mem.clear(); dirty.clear(); clearTimeout(timer); timer = null; try { if (db) await run('readwrite', st => { st.clear(); }); } catch (e) { } },
  };
})();
window.MVStore = MVStore;

let queue = {}, bases = {}, rejected = {};
const storeReady = MVStore.ready.then(() => {
  queue = MVStore.get(QUEUE) || {};
  bases = MVStore.get(BASE) || {};
  rejected = MVStore.get(REJ) || {};
});
const saveQueue = () => MVStore.set(QUEUE, queue, 0);
const saveRejected = () => MVStore.set(REJ, rejected, 0);
const seq = {};
// Guarda a versão de cada módulo e o conteúdo em que ela se baseia (para juntar as mudanças num conflito).
function setBase(mod, rev, body) {
  bases[mod] = { rev, body: body != null && body.length < 8000000 ? body : null };
  MVStore.set(BASE, bases);
}

// merge3 compartilhado vem de src/shared/merge3.ts (TypeScript estrito).

// keepalive deixa o envio terminar mesmo com a aba fechando, mas o navegador soma todos os que estão no ar
// e recusa passar de 64 KiB no total: conta os bytes de verdade (UTF-8) e só usa enquanto couber
let kaUsed = 0;
async function put(mod, body) {
  inflight++;
  const bytes = new Blob([body]).size, ka = kaUsed + bytes < 60000;
  if (ka) kaUsed += bytes;
  try {
    const bs = bases[mod];
    const j = await req('PUT', '/api/docs/' + mod, body, { keepalive: ka, headers: bs && bs.rev != null ? { 'x-base-rev': String(bs.rev) } : {} });
    if (j.rev != null) setBase(mod, j.rev, body);
    if (rejected[mod]) { delete rejected[mod]; saveRejected(); } // salvou: o aviso some
  } finally { inflight--; if (ka) kaUsed -= bytes; }
}
let flushing = null;
function flush() {
  if (!flushing) flushing = (async () => {
    await storeReady;
    let mods;
    const tries = {};
    while ((mods = Object.keys(queue)).length) {
      for (const mod of mods) {
        const body = queue[mod];
        if (body == null) continue;
        try { await put(mod, body); }
        catch (e) {
          if (e.code === 'conflict' && e.data && (tries[mod] = (tries[mod] || 0) + 1) <= 5) {
            const theirs = e.data.doc, bs = bases[mod], latest = queue[mod] || body;
            let merged;
            try {
              const mine = JSON.parse(latest);
              // sem a base: junta os dois lados (nada do outro aparelho se perde; algo apagado lá pode voltar)
              merged = bs && bs.body != null ? merge3(JSON.parse(bs.body), mine, theirs, null, { mod }) : merge3(undefined, mine, theirs, null, { mod, nb: true });
            } catch (x) { merged = null; }
            setBase(mod, e.data.rev || 0, theirs == null ? null : JSON.stringify(theirs));
            if (merged && typeof merged === 'object') {
              queue[mod] = JSON.stringify(merged); saveQueue();
              try { dispatchEvent(new CustomEvent('mv:merged', { detail: { mod, data: merged } })); } catch (x) { }
            }
            continue;
          }
          if (e.code === 'offline' || e.status >= 500 || e.status === 401 || e.code === 'conflict') throw e;
          // o servidor recusou de vez (dado inválido/grande demais): não adianta insistir, mas o app avisa
          // e guarda o que não foi salvo, para não sumir na próxima leitura da conta
          if (queue[mod] === body) {
            rejected[mod] = { body, at: Date.now(), code: e.code || '', message: e.message || '' };
            saveRejected();
            try { dispatchEvent(new CustomEvent('mv:rejected', { detail: { mod, code: e.code, message: e.message } })); } catch (x) { }
          }
        }
        if (queue[mod] === body) { delete queue[mod]; saveQueue(); }
      }
    }
    dispatchEvent(new Event('mv:synced'));
  })().finally(() => { flushing = null; });
  return flushing;
}
addEventListener('online', () => { flush().catch(() => { }); });

let docsP = null, docsAt = 0;
function docs() {
  if (!docsP || Date.now() - docsAt > 2000) {
    docsAt = Date.now();
    docsP = (async () => {
      await flush();
      const before = Object.assign({}, seq);
      // conta ao servidor a versão que este aparelho já tem de cada módulo: o que não mudou não vem de novo
      const have = {};
      for (const mod of Object.keys(bases)) { const b = bases[mod]; if (b && b.body != null && b.rev != null && !(mod in queue)) have[mod] = b.rev; }
      let j = await req('GET', '/api/docs', null, { headers: { 'x-have': JSON.stringify(have) } });
      let d = j.docs || {}, revs = j.revs || {};
      let miss = false;
      for (const mod of j.same || []) {
        const b = bases[mod];
        try { if (b && b.body != null && b.rev === revs[mod]) d[mod] = JSON.parse(b.body); else miss = true; } catch (e) { miss = true; }
      }
      if (miss) { j = await req('GET', '/api/docs'); d = j.docs || {}; revs = j.revs || {}; } // a cópia guardada sumiu: pede tudo
      // guarda a versão de cada módulo que veio agora e não mudou neste aparelho enquanto lia
      for (const mod of Object.keys(revs)) if (mod in (j.docs || {}) && !(mod in queue) && (seq[mod] || 0) === (before[mod] || 0)) setBase(mod, revs[mod], JSON.stringify(d[mod]));
      return d;
    })();
    docsP.catch(() => { docsP = null; });
  }
  return docsP;
}

const db = {
  collection() {
    return {
      doc(mod) {
        return {
          async get() { const d = await docs(); return { exists: Object.prototype.hasOwnProperty.call(d, mod), data: () => d[mod] }; },
          async set(obj) {
            await storeReady;
            const body = JSON.stringify(obj);
            seq[mod] = (seq[mod] || 0) + 1;
            queue[mod] = body; saveQueue();
            await flush();
          },
        };
      },
    };
  },
};

/* ---------- Google Agenda (o banco o servidor busca sozinho: MV.bankSync) ---------- */
async function callTool(server, tool, args) {
  if (server !== 'gcal') throw err('tool_error', 'Serviço desconhecido.');
  const j = await req('POST', '/api/tool/' + server + '/' + tool, args || {});
  return { payload: j, cache: { storedAt: Date.now() } };
}
const watchers = new Set();
function watchTool(server, tool, args, cb, opts) {
  const key = WCACHE + server + '|' + tool, sig = JSON.stringify(args || {});
  const w = { server, tool, live: true, at: 0 };
  w.run = async () => {
    if (!w.live) return;
    try {
      const r = await callTool(server, tool, args);
      w.at = Date.now();
      try { localStorage.setItem(key, JSON.stringify({ sig, r })); } catch (e) { }
      if (w.live) cb({ type: 'data', result: r });
    } catch (e) { if (w.live) cb({ type: 'error', error: e }); }
  };
  try { const c = JSON.parse(localStorage.getItem(key) || 'null'); if (c && c.sig === sig && c.r) setTimeout(() => w.live && cb({ type: 'data', result: c.r }), 0); } catch (e) { }
  w.run();
  w.timer = setInterval(() => { if (document.visibilityState === 'visible') w.run(); }, (opts && opts.refetchInterval) || 300000);
  watchers.add(w);
  return () => { w.live = false; clearInterval(w.timer); watchers.delete(w); };
}
async function invalidate(server, tool) {
  await Promise.all([...watchers].filter(w => w.server === server && (!tool || w.tool === tool)).map(w => w.run()));
}
const freshen = () => { for (const w of watchers) if (Date.now() - w.at > 60000) w.run(); };
document.addEventListener('visibilitychange', () => { if (document.visibilityState === 'visible') freshen(); });
addEventListener('online', freshen);

const tools = { callTool, watchTool, invalidate };

// O que o app usa da conta: os documentos (db) e as ferramentas do servidor (tools). null sem login.
export async function conta() {
  const m = await ready;
  await storeReady;
  return m ? { db, tools } : null;
}

/* ---------- instalar como app ---------- */
let installEvt = null;
addEventListener('beforeinstallprompt', e => { e.preventDefault(); installEvt = e; });
addEventListener('appinstalled', () => { installEvt = null; });
const standalone = () => matchMedia('(display-mode: standalone)').matches || navigator.standalone === true;
const ios = () => /iPhone|iPad|iPod/.test(navigator.userAgent) || (navigator.platform === 'MacIntel' && navigator.maxTouchPoints > 1);

window.MV = {
  ready,
  me: () => me,
  busy: () => inflight > 0 || Object.keys(queue).length > 0 || !!flushing,
  canInstall: () => !standalone() && (!!installEvt || ios()),
  async install() {
    if (installEvt) { installEvt.prompt(); const c = await installEvt.userChoice.catch(() => null); installEvt = null; return c && c.outcome === 'accepted'; }
    return 'ios';
  },
  // Sair: o servidor só encerra a sessão por POST da própria página (um link de outro site não desloga ninguém).
  // all = true encerra também os outros aparelhos conectados.
  async logout(all) {
    try { await fetch(all ? '/auth/logout-all' : '/auth/logout', { method: 'POST', credentials: 'same-origin' }); } catch (e) { }
    try { Object.keys(localStorage).filter(k => /^(minhavida|mv\.)/.test(k)).forEach(k => localStorage.removeItem(k)); } catch (e) { }
    await MVStore.clear();
    location.href = '/';
  },
  // o que o servidor recusou de vez (grande demais, inválido), guardado neste aparelho para não se perder
  rejected: () => Object.assign({}, rejected),
  dropRejected(mod) { delete rejected[mod]; saveRejected(); },
  login: () => { location.href = '/auth/login'; },
  // limpa o cache curto de /api/docs para forçar leitura fresca após mudanças feitas no servidor (ex.: Hermes)
  invalidateDocs() { docsP = null; docsAt = 0; },
  // pede ao servidor para buscar o banco agora (ele também faz isso sozinho a cada 4 horas)
  async bankSync() {
    await flush().catch(() => { });
    const j = await req('POST', '/api/bank/sync', {});
    docsP = null; docsAt = 0;
    return j;
  },
  async zzzSync() {
    await flush().catch(() => { });
    const j = await req('POST', '/api/zzz/sync', {});
    docsP = null; docsAt = 0;
    return j;
  },
  // só as notas (bateria, diárias, Membership): leve, para manter a bateria em dia sem a sincronização completa
  async zzzNote() {
    const j = await req('POST', '/api/zzz/note', {});
    docsP = null; docsAt = 0;
    return j;
  },
  async zzzGacha(url) {
    await flush().catch(() => { });
    const j = await req('POST', '/api/zzz/gacha', { url });
    docsP = null; docsAt = 0;
    return j;
  },
  async zzzGachaSync() {
    await flush().catch(() => { });
    const j = await req('POST', '/api/zzz/gacha-sync', {});
    docsP = null; docsAt = 0;
    return j;
  },
  // CDI, Selic, IPCA e o Boletim Focus (Banco Central), para a previsão dos investimentos.
  // Primeiro pelo servidor; o que faltar (o BC às vezes recusa a nuvem), o navegador busca direto.
  async rates() {
    let r = null;
    try { r = await req('GET', '/api/rates'); } catch (e) { if (e.code === 'offline') throw e; }
    const ok = r && r.cdi > 0;
    if (ok && !r.velho && r.focus && r.focus.selic && r.focus.ipca) return r;
    try { return await ratesDirect(ok ? r : null); } catch (e) { if (ok) return r; throw e; }
  },
};

async function getJ(u) {
  const r = await fetch(u, { signal: AbortSignal.timeout ? AbortSignal.timeout(8000) : undefined });
  if (!r.ok) throw new Error('Banco Central: ' + r.status);
  return r.json();
}
async function ratesDirect(base) {
  let out = base && !base.velho ? { ...base } : null;
  if (!out) {
    try {
      const [c, s, i] = await Promise.all([getJ(SGS(4389)), getJ(SGS(432)), getJ(SGS(13522))]);
      out = { ...parseBcbToday(c, s, i), focus: (base && base.focus) || {} };
    } catch (e) { if (!base) throw e; out = { ...base }; }
  }
  const f = out.focus || {};
  if (!f.selic || !f.ipca) {
    const [fs, fi] = await Promise.all([f.selic ? null : getJ(FOCUS('Selic')).catch(() => null), f.ipca ? null : getJ(FOCUS('IPCA')).catch(() => null)]);
    out.focus = { selic: f.selic || focusPath(fs), ipca: f.ipca || focusPath(fi) };
  }
  if (!(out.cdi > 0 && out.cdi < 100)) throw new Error('CDI fora do esperado');
  out.em = Date.now(); delete out.velho;
  return out;
}

// Atualização: o shell sai do cache, então a versão nova só entra quando o SW novo assume. Ao voltar para o app
// (PWA retomado não dispara 'load'), pede ao navegador que confira o sw.js. Quando o SW novo assume, recarrega
// se o app acabou de abrir; senão, recarrega na próxima vez que o app ficar em segundo plano e voltar.
if ('serviceWorker' in navigator) {
  const sw = navigator.serviceWorker, abriuEm = Date.now();
  const tinhaControle = !!sw.controller;
  let pendente = false, recarregou = false;
  const recarregar = () => { if (!recarregou) { recarregou = true; location.reload(); } };
  addEventListener('load', () => { sw.register('/sw.js').catch(() => { }); });
  sw.addEventListener('controllerchange', () => {
    if (!tinhaControle) return; // primeira instalação: nada a trocar
    if (Date.now() - abriuEm < 15000 || document.hidden) recarregar();
    else pendente = true;
  });
  document.addEventListener('visibilitychange', () => {
    if (document.hidden) { if (pendente) recarregar(); return; }
    sw.getRegistration().then(r => r && r.update()).catch(() => { });
  });
}

/* ---------- aviso "instale o app" (some quando instalado; "Agora não" esconde por 14 dias) ---------- */
const DISMISS = 'mv.instnao';
let instEl = null;
const dismissed = () => { try { return Date.now() - (+localStorage.getItem(DISMISS) || 0) < 14 * 864e5; } catch (e) { return false; } };
function hideInstall(save) {
  if (save) try { localStorage.setItem(DISMISS, String(Date.now())); } catch (e) { }
  if (!instEl) return;
  const el = instEl; instEl = null;
  el.classList.add('out'); setTimeout(() => el.remove(), 260);
}
function showInstall() {
  if (instEl || gated || !me || standalone() || dismissed() || !(installEvt || ios())) return;
  const iosMode = !installEvt;
  const el = document.createElement('div');
  el.className = 'mv-inst glass';
  el.setAttribute('role', 'region'); el.setAttribute('aria-label', 'Instalar o app');
  el.innerHTML = `<img src="/icons/icon-192.png" width="46" height="46" alt="">
<div class="tx"><b>Instale a Rami</b><span>${iosMode ? 'Toque em <b>Compartilhar</b> e depois em <b>Adicionar à Tela de Início</b>.' : 'Ganha um ícone na tela inicial e abre em tela cheia, até sem internet.'}</span></div>
<div class="bt"><button type="button" class="btn sm" data-i="no">${iosMode ? 'Entendi' : 'Agora não'}</button>${iosMode ? '' : '<button type="button" class="btn pri sm" data-i="ok">Instalar</button>'}</div>`;
  el.addEventListener('click', async e => {
    const b = e.target.closest('[data-i]');
    if (!b) return;
    if (b.dataset.i === 'no') { hideInstall(true); return; }
    hideInstall(false);
    if ((await MV.install()) === false) try { localStorage.setItem(DISMISS, String(Date.now())); } catch (x) { }
  });
  instEl = el;
  placeInstall();
}
/* O convite é um card dentro da tela Hoje (antes flutuava fixo e cobria o conteúdo de todas as telas).
   Cada render troca o #main inteiro; o observador recoloca o card no fim de Hoje, sem deslocar os compromissos. */
const isHoje = () => !location.hash || location.hash === '#hoje';
function placeInstall() {
  if (!instEl) return;
  const w = document.querySelector('#main > .wrap');
  if (!isHoje() || !w) { instEl.remove(); return; }
  if (instEl.parentNode === w) return;
  // Não insira um convite atrasado enquanto o dono está lendo a página.
  if (w.parentElement.scrollTop > 0) return;
  instEl.style.gridColumn = '1 / -1';
  w.append(instEl);
}
const watchMain = () => {
  const m = document.getElementById('main');
  if (m) new MutationObserver(placeInstall).observe(m, { childList: true });
};
if (document.readyState === 'loading') addEventListener('DOMContentLoaded', watchMain); else watchMain();
addEventListener('beforeinstallprompt', () => setTimeout(showInstall, 2500));
addEventListener('appinstalled', () => hideInstall(false));
ready.then(m => { if (m) setTimeout(showInstall, 2500); });

/* ---------- tela de login ---------- */
const ERROS = {
  acesso: 'Esta conta Google não tem acesso. Entre com a conta dona do app.',
  cancelado: 'O login foi cancelado.',
  sessao: 'O login demorou demais. Tente de novo.',
  conta: 'Não consegui confirmar o e-mail dessa conta Google.',
};
const q = new URLSearchParams(location.search), erro = ERROS[q.get('erro')] || '';
if (q.has('erro')) history.replaceState(null, '', location.pathname + location.hash);

// KŌBŌ 98 · a entrada (pranchas PcBoot e MBoot): o retrato da Rami desenha linha a linha, a barra carrega,
// o teste de memória digita e a janela ENTRAR.EXE aparece. Esc ou um toque fora da janela pula a animação.
// As linhas do teste dizem só o que é verdade nesta hora (sem conta ainda; rede de verdade).
function gate() {
  if (gated) return; gated = true;
  const el = document.createElement('div');
  el.className = 'gate k-boot';
  const online = navigator.onLine !== false;
  const linha = (txt, ms, cls = '') => `<span class="ln ${cls}"><span class="type" style="width:${txt.length}ch;--n:${txt.length};--t:${Math.max(160, txt.length * 9)}ms;--d:${ms}ms">${txt}</span></span>`;
  el.innerHTML = `<div class="k-boot-col" role="main">
 <div class="k-boot-topo vt">
  ${linha('rami@kobo98:~$ cat rami_100.ans', 150, 'sy')}
  <div class="k-boot-asc">${ramiAsc(null, 'k-boot-ret hd', 'Retrato da Rami em texto, desenhado linha por linha enquanto o app carrega')}</div>
  <div class="rowx k-boot-carga"><span class="ln ra">Carregando RAMI.SYS</span><div class="pbar grow"><div class="fill pk"></div></div><button type="button" class="ln sy k-boot-pula" data-boot="pula">[Esc] pula</button></div>
 </div>
 <div class="k-boot-baixo">
  <div class="col k-boot-log">
   <div class="rowx k-boot-marca"><h1 class="dg">KŌBŌ 98</h1><span class="dg" aria-hidden="true">工房</span></div>
   <div class="vt k-boot-linhas">
    ${linha('Memória base .... 640K    [ OK ]', 2784)}
    ${linha('Acervo .......... local   [ OK ]', 3084)}
    ${linha(online ? 'Rede ............ online   [ OK ]' : 'Rede ............ fora     [ -- ]', 3384, online ? '' : 'wa')}
    ${linha('Conta ........... aguarda  [ .. ]', 3684)}
    ${linha('RAMI&gt; Preciso que você entre.', 3984, 'ra')}
   </div>
  </div>
  <section class="win k-boot-win" aria-labelledby="k-boot-tt">
   <div class="bar"><span>ENTRAR.EXE</span><span class="wb" aria-hidden="true"></span></div>
   <div class="bd">
    <span class="col k-boot-txt"><h2 class="dg" id="k-boot-tt">Bem-vindo de volta.</h2><p>O hub é pessoal: só a conta dona entra.</p></span>
    ${erro ? `<div class="k-boot-erro" role="alert"><span class="tag am">ERRO</span><span>${erro}</span></div>` : ''}
    <button class="btn pri lg" type="button" id="glogin">Entrar com Google</button>
    <small class="mut">Ao entrar, o app passa a ver e alterar os eventos da sua agenda Google. Seus dados ficam no seu servidor. <a href="/privacidade">Privacidade</a></small>
   </div>
   <div class="status"><span class="sq10" aria-hidden="true"></span>${online ? 'Acesso só com a conta Google dona do app' : 'Sem internet: entre quando a rede voltar'}</div>
  </section>
 </div>
</div>`;
  document.body.appendChild(el);
  const pular = () => el.classList.add('k-pula');
  const tecla = e => { if (e.key === 'Escape') { pular(); removeEventListener('keydown', tecla); } };
  addEventListener('keydown', tecla);
  el.addEventListener('click', e => { if (!e.target.closest('.k-boot-win')) pular(); });
  el.querySelector('#glogin').addEventListener('click', () => { location.href = '/auth/login'; });
  el.querySelector('#glogin').focus({ preventScroll: true });
}
ready.then(m => { if (!m) gate(); });
export { MVStore };
export const MV = window.MV;
