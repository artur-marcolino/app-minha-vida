/* Minha Vida · ponte entre o app e o seu servidor.
   Oferece ao app a mesma interface que ele usava dentro do Claude (window.claude.use('db'|'user'|'mcp')),
   mas falando com /api. Também cuida da tela de login, da fila offline e do service worker. */
(() => {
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
    bases[mod] = { rev, body: body != null && body.length < 1900000 ? body : null };
    MVStore.set(BASE, bases);
  }

  // <merge3> (os testes em tools/test leem este trecho; mantenha os marcadores)
  const isObj = v => v !== null && typeof v === 'object' && !Array.isArray(v);
  // Igualdade estrutural que para na primeira diferença e não monta strings (antes serializava a árvore inteira
  // a cada nó do merge). Como no JSON: undefined, NaN e Infinity valem null, e chave undefined é chave ausente.
  const prim = v => v === undefined || (typeof v === 'number' && !Number.isFinite(v)) ? null : v;
  const own = Object.prototype.hasOwnProperty;
  const same = (a, b) => {
    if (a === b) return true;
    if (Array.isArray(a) || Array.isArray(b)) {
      if (!Array.isArray(a) || !Array.isArray(b) || a.length !== b.length) return false;
      for (let i = 0; i < a.length; i++) if (!same(a[i], b[i])) return false;
      return true;
    }
    if (isObj(a) || isObj(b)) {
      if (!isObj(a) || !isObj(b)) return false;
      let n = 0;
      for (const k in a) { if (!own.call(a, k) || a[k] === undefined) continue; n++; if (!same(a[k], b[k])) return false; }
      for (const k in b) if (own.call(b, k) && b[k] !== undefined) n--;
      return n === 0;
    }
    return prim(a) === prim(b);
  };
  const idOf = x => isObj(x) && (typeof x.id === 'string' || typeof x.id === 'number') ? String(x.id) : null;
  // Listas simples que são conjuntos (a ordem não importa, sem repetição): respostas do estudo, lançamentos
  // ignorados, etiquetas, dias da semana. Qualquer outra lista de valores é posicional e não vira conjunto.
  const SET_KEYS = new Set(['h', 'skip', 'tags', 'days']);
  // Contadores do resumo diário do estudo: estudar em dois aparelhos no mesmo dia soma os dois.
  const COUNTERS = new Set(['n', 't', 'nw', 'rv', 'rok', 'ry', 'ryok']);
  const isNum = v => typeof v === 'number' && isFinite(v);
  // b = como estava quando este aparelho leu; m = como está aqui; t = como está no servidor.
  // cx = { mod, nb }: módulo e "sem base" (não se sabe como estava; aí contador usa o maior, não a soma).
  function merge3(b, m, t, key, cx) {
    cx = cx || {};
    if (same(m, b)) return t;
    if (same(t, b) || same(m, t)) return m;
    if (cx.mod === 'revlog' && COUNTERS.has(key) && isNum(m) && isNum(t) && (b === undefined || isNum(b))) {
      return cx.nb ? Math.max(m, t) : (b || 0) + (m - (b || 0)) + (t - (b || 0));
    }
    if (isObj(m) && isObj(t)) {
      const bb = isObj(b) ? b : {}, out = {};
      for (const k of new Set([...Object.keys(t), ...Object.keys(m)])) { const v = merge3(bb[k], m[k], t[k], k, cx); if (v !== undefined) out[k] = v; }
      return out;
    }
    if (Array.isArray(m) && Array.isArray(t)) {
      const bb = Array.isArray(b) ? b : [];
      if (m.concat(t).every(x => idOf(x) != null)) { // listas de itens (tarefas, lançamentos...): junta item por item
        const B = new Map(bb.map(x => [idOf(x), x])), M = new Map(m.map(x => [idOf(x), x])), T = new Map(t.map(x => [idOf(x), x])), out = [];
        for (const x of t) {
          const id = idOf(x);
          if (M.has(id)) out.push(merge3(B.get(id), M.get(id), x, null, cx));
          else if (!B.has(id)) out.push(x); // criado lá
          // apagado aqui: continua apagado
        }
        for (const x of m) {
          const id = idOf(x);
          if (T.has(id)) continue;
          if (!B.has(id) || !same(x, B.get(id))) out.push(x); // criado aqui, ou apagado lá mas editado aqui
        }
        return out;
      }
      const prim = x => x === null || typeof x !== 'object';
      if (m.concat(t).every(prim)) {
        if (SET_KEYS.has(key)) { // conjuntos: junta adições e remoções
          const k = x => JSON.stringify(x), bs = new Set(bb.map(k)), ms = new Set(m.map(k)), ts = new Set(t.map(k));
          const out = t.filter(x => !(bs.has(k(x)) && !ms.has(k(x))));
          for (const x of m) if (!bs.has(k(x)) && !ts.has(k(x))) out.push(x);
          return out;
        }
        // vetores de tamanho fixo: botões do estudo (a) somam; níveis de habilidade (sk) juntam posição por posição
        const sz = m.length === t.length && (!Array.isArray(b) || b.length === m.length);
        if (sz && key === 'a' && cx.mod === 'revlog' && m.concat(t).every(isNum)) {
          return m.map((v, i) => cx.nb ? Math.max(v, t[i]) : (isNum(bb[i]) ? bb[i] : 0) + (v - (isNum(bb[i]) ? bb[i] : 0)) + (t[i] - (isNum(bb[i]) ? bb[i] : 0)));
        }
        if (sz && key === 'sk' && Array.isArray(b)) return m.map((v, i) => same(v, bb[i]) ? t[i] : v);
        // outros (pesos do FSRS, agentes de uma equipe...): valem inteiros, os deste aparelho
      }
    }
    return m; // os dois mudaram a mesma coisa: vale o deste aparelho
  }
  // </merge3>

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

  /* ---------- Google Agenda e banco ---------- */
  const SERVERS = { 'Google Calendar': 'gcal', 'host:pluggy': 'bank' };
  async function callTool(server, tool, args) {
    const s = SERVERS[server];
    if (!s) throw err('server_not_connected', 'Serviço desconhecido.');
    const j = await req('POST', '/api/tool/' + s + '/' + tool, args || {});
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

  const mcp = { callTool, watchTool, invalidate };
  const user = { async id() { const m = await ready; return m ? 'dona' : null; } };

  window.claude = {
    async use(what) {
      const m = await ready;
      await storeReady;
      if (!m) return null;
      if (what === 'db') return db;
      if (what === 'user') return user;
      if (what === 'mcp') return mcp;
      return null;
    },
  };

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

  const SGS = s => `https://api.bcb.gov.br/dados/serie/bcdata.sgs.${s}/dados/ultimos/1?formato=json`;
  const FOCUS = ind => `https://olinda.bcb.gov.br/olinda/servico/Expectativas/versao/v1/odata/ExpectativasMercadoAnuais?$top=12&$filter=Indicador%20eq%20'${ind}'%20and%20baseCalculo%20eq%200&$orderby=Data%20desc&$format=json&$select=Data,DataReferencia,Mediana`;
  async function getJ(u) {
    const r = await fetch(u, { signal: AbortSignal.timeout ? AbortSignal.timeout(8000) : undefined });
    if (!r.ok) throw new Error('Banco Central: ' + r.status);
    return r.json();
  }
  const brNum = v => Number(String(v).replace(',', '.'));
  const brDate = s => { const m = String(s).match(/^(\d{2})\/(\d{2})\/(\d{4})$/); return m ? `${m[3]}-${m[2]}-${m[1]}` : ''; };
  function focusPath(j) {
    const v = (j && j.value) || [];
    if (!v.length) return null;
    const d = v[0].Data, anos = {};
    for (const x of v) if (x.Data === d && Number.isFinite(x.Mediana)) anos[x.DataReferencia] = x.Mediana;
    return { data: d, anos };
  }
  async function ratesDirect(base) {
    let out = base && !base.velho ? { ...base } : null;
    if (!out) {
      try {
        const [c, s, i] = await Promise.all([getJ(SGS(4389)), getJ(SGS(432)), getJ(SGS(13522))]);
        out = { cdi: brNum(c[0].valor), cdiEm: brDate(c[0].data), selic: brNum(s[0].valor), ipca: brNum(i[0].valor), ipcaEm: brDate(i[0].data), focus: (base && base.focus) || {} };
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

  if ('serviceWorker' in navigator) addEventListener('load', () => { navigator.serviceWorker.register('/sw.js').catch(() => { }); });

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
    if (document.querySelector('#layer .ov')) { setTimeout(showInstall, 4000); return; } // não atrapalha um formulário aberto
    const iosMode = !installEvt;
    const el = document.createElement('div');
    el.className = 'mv-inst glass';
    el.setAttribute('role', 'dialog'); el.setAttribute('aria-label', 'Instalar o app');
    el.innerHTML = `<style>
.mv-inst{position:fixed;z-index:35;left:12px;right:12px;bottom:calc(152px + env(safe-area-inset-bottom));display:grid;grid-template-columns:auto minmax(0,1fr);gap:12px;align-items:center;padding:14px;border-radius:22px;color:#e9edfb;animation:mvin .45s cubic-bezier(.2,1.25,.3,1) both}
.mv-inst img{border-radius:12px;box-shadow:0 4px 14px rgb(0 0 0/.35)}
.mv-inst .tx{display:flex;flex-direction:column;gap:2px;font-size:13.5px;line-height:1.4;color:#aab6ec}
.mv-inst .tx>b{color:#fff;font-size:15px}
.mv-inst .bt{grid-column:1/-1;display:flex;gap:8px;justify-content:flex-end}
.mv-inst.out{animation:mvout .25s ease both}
@keyframes mvin{from{opacity:0;transform:translateY(16px) scale(.97)}}
@keyframes mvout{to{opacity:0;transform:translateY(12px)}}
@media (min-width:761px){.mv-inst{left:auto;right:24px;bottom:24px;width:380px}}
@media (prefers-reduced-motion:reduce){.mv-inst,.mv-inst.out{animation:none}}
</style>
<img src="/icons/icon-192.png" width="46" height="46" alt="">
<div class="tx"><b>Instale o Minha Vida</b><span>${iosMode ? 'Toque em <b>Compartilhar</b> e depois em <b>Adicionar à Tela de Início</b>.' : 'Ganha um ícone na tela inicial e abre em tela cheia, até sem internet.'}</span></div>
<div class="bt"><button type="button" class="btn sm" data-i="no">${iosMode ? 'Entendi' : 'Agora não'}</button>${iosMode ? '' : '<button type="button" class="btn pri sm" data-i="ok">Instalar</button>'}</div>`;
    el.addEventListener('click', async e => {
      const b = e.target.closest('[data-i]');
      if (!b) return;
      if (b.dataset.i === 'no') { hideInstall(true); return; }
      hideInstall(false);
      if ((await MV.install()) === false) try { localStorage.setItem(DISMISS, String(Date.now())); } catch (x) { }
    });
    document.body.appendChild(el);
    instEl = el;
  }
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

  function gate() {
    if (gated) return; gated = true;
    const el = document.createElement('div');
    el.className = 'gate';
    el.innerHTML = `<style>
.gate{position:fixed;inset:0;z-index:9999;display:grid;place-items:center;padding:24px;background:radial-gradient(120% 80% at 50% 0%,#1a2a78 0%,#0b1233 46%,#070b1d 100%);color:#e9edfb;font:15px/1.5 Inter,system-ui,sans-serif;animation:gin .5s cubic-bezier(.2,.8,.2,1)}
@keyframes gin{from{opacity:0}}
.gate .card{width:min(400px,100%);text-align:center}
.gate .logo{width:112px;height:112px;margin:0 auto 18px;filter:drop-shadow(0 10px 30px rgba(90,108,255,.45))}
.gate h1{font-size:30px;line-height:1.15;margin:0 0 8px;letter-spacing:-.02em;font-weight:720}
.gate p{margin:0 0 26px;color:#aab6ec}
.gate .g{display:flex;align-items:center;justify-content:center;gap:12px;width:100%;height:52px;border:0;border-radius:14px;background:#fff;color:#1f1f1f;font:600 16px Inter,system-ui,sans-serif;cursor:pointer;box-shadow:0 8px 24px rgba(0,0,0,.35);transition:transform .15s}
.gate .g:active{transform:scale(.97)}
.gate .g:focus-visible{outline:3px solid #e4c07a;outline-offset:3px}
.gate .er{margin:0 0 16px;padding:10px 12px;border-radius:12px;background:rgba(255,90,110,.14);color:#ffb3bd;font-size:14px}
.gate small{display:block;margin-top:18px;color:#7f8cc4;font-size:12.5px;line-height:1.5}
.gate a{color:#c9d6ff}
</style>
<div class="card" role="main">
 <svg class="logo" viewBox="0 0 32 32" aria-hidden="true"><use href="#spk" x="2" y="5" width="20" height="20" color="#e9edfb"/><use href="#spk" x="20" y="3" width="9" height="9" color="#7fb2ff"/><use href="#spk" x="21" y="17" width="7" height="7" color="#e4c07a"/></svg>
 <h1>Minha Vida</h1>
 <p>Agenda, tarefas, notas, finanças e hábitos num lugar só, no computador e no celular.</p>
 ${erro ? `<div class="er" role="alert">${erro}</div>` : ''}
 <button class="g" type="button" id="glogin"><svg width="20" height="20" viewBox="0 0 48 48" aria-hidden="true"><path fill="#EA4335" d="M24 9.5c3.5 0 6.6 1.2 9.1 3.6l6.8-6.8C35.8 2.4 30.3 0 24 0 14.6 0 6.6 5.4 2.7 13.2l7.9 6.2C12.5 13.6 17.8 9.5 24 9.5z"/><path fill="#4285F4" d="M46.5 24.5c0-1.6-.1-3.1-.4-4.5H24v9h12.7c-.6 2.9-2.2 5.4-4.7 7.1l7.6 5.9c4.4-4.1 6.9-10.1 6.9-17.5z"/><path fill="#FBBC05" d="M10.6 28.6c-.5-1.4-.8-3-.8-4.6s.3-3.2.8-4.6l-7.9-6.2C1 16.6 0 20.2 0 24s1 7.4 2.7 10.8l7.9-6.2z"/><path fill="#34A853" d="M24 48c6.5 0 11.9-2.1 15.9-5.8l-7.6-5.9c-2.1 1.4-4.9 2.3-8.3 2.3-6.2 0-11.5-4.1-13.4-9.8l-7.9 6.2C6.6 42.6 14.6 48 24 48z"/></svg>Entrar com o Google</button>
 <small>Ao entrar, você permite que o app veja e altere os eventos da sua agenda Google. Seus dados ficam no seu próprio servidor. <a href="/privacidade">Privacidade</a></small>
</div>`;
    document.body.appendChild(el);
    el.querySelector('#glogin').addEventListener('click', () => { location.href = '/auth/login'; });
    el.querySelector('#glogin').focus();
  }
  ready.then(m => { if (!m) gate(); });
})();
