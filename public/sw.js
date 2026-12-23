// Minha Vida · service worker: o app abre mesmo sem internet. Dados e login sempre vão direto ao servidor.
const V = 'mv-v75';
// JS e CSS do app, com hash no nome: o build (vite.config.js) preenche a lista e acrescenta um hash à versão
const ASSETS = [];
// Fontes próprias (Newsreader e Instrument Sans): sem elas o app offline cairia na fonte do sistema
const FONTS = ['/fonts/InstrumentSans-normal-latin.woff2', '/fonts/Newsreader-normal-latin.woff2', '/fonts/Newsreader-italico-latin.woff2'];
// Ícone novo = nome de arquivo novo: estes ficam guardados no aparelho e o Chrome só troca o ícone instalado se o endereço mudar.
const AVISO = { selo: '/icons/rami-selo-96.png', pronta: '/icons/rami-pronta-192.png', falhou: '/icons/rami-falhou-192.png' };
const SHELL = ['/', '/manifest.webmanifest', '/icons/rami-192.png', '/icons/rami-512.png', ...Object.values(AVISO), ...FONTS, ...ASSETS];
// Imagens (retratos do ZZZ, ícones) não mudam de uma versão para outra: ficam num cache próprio, que sobrevive às publicações.
const IMG = 'mv-img-1';
// Parâmetros de fluxo de autenticação na raiz passam direto para a rede;
// outros (como /?atalho=1 ou /?erro=acesso, lido por api.js na URL) usam o shell em cache.
const AUTH_QUERY = new Set(['code', 'state', 'auth', 'oauth', 'token', 'id_token', 'access_token', 'login', 'logout', 'session']);

function hasAuthQuery(url) {
  for (const k of url.searchParams.keys()) if (AUTH_QUERY.has(k.toLowerCase())) return true;
  return false;
}

self.addEventListener('install', e => {
  e.waitUntil(caches.open(V).then(c => c.addAll(SHELL)).then(() => self.skipWaiting()));
});
self.addEventListener('activate', e => {
  e.waitUntil(caches.keys().then(ks => Promise.all(ks.filter(k => k !== V && k !== IMG).map(k => caches.delete(k)))).then(() => self.clients.claim()));
});

// Cache primeiro (sem rede em hit): navegação na raiz usa o shell da versão V.
// Em miss, faz fallback para a rede sem gravar o HTML no cache V, para não misturar
// HTML de outra versão com os assets desta versão (o shell só é gravado no install).
async function shell(req) {
  const c = await caches.open(V), hit = await c.match('/');
  if (hit) return hit;
  return fetch(req);
}

// Cache primeiro (sem rede em hit): assets locais com hash do build no cache da versão V.
async function asset(e, req) {
  const c = await caches.open(V), hit = await c.match(req);
  if (hit) return hit;
  const r = await fetch(req);
  const ct = (r.headers && r.headers.get && r.headers.get('content-type')) || '';
  if (r.ok && r.status === 200 && !/text\/html/i.test(ct)) e.waitUntil(c.put(req, r.clone()).catch(() => { }));
  return r;
}

// Rede primeiro (4 s); se a rede demorar ou cair, serve o que está guardado. A resposta da rede que chegar depois
// ainda atualiza o cache (e.waitUntil segura o service worker vivo até gravar).
async function fresh(e, req, store = true) {
  const c = await caches.open(V);
  let save = Promise.resolve();
  const net = fetch(req).then(r => {
    if (store && r.ok && r.status === 200) save = c.put(req, r.clone()).catch(() => { });
    return r;
  });
  e.waitUntil(net.then(() => save, () => { }));
  let t;
  try {
    return await Promise.race([net, new Promise((_, rej) => { t = setTimeout(() => rej(new Error('lento')), 4000); })]);
  } catch (err) {
    const hit = await c.match(req);
    if (hit) return hit;
    return net; // nada guardado: espera a rede mesmo
  } finally {
    clearTimeout(t);
  }
}

// Cache primeiro: imagens e ícones. Na falta, busca e guarda no cache próprio (sobrevive às publicações).
async function img(e, req) {
  const c = await caches.open(IMG), hit = await c.match(req);
  if (hit) return hit;
  const vHit = await (await caches.open(V)).match(req);
  if (vHit) return vHit;
  const r = await fetch(req);
  if (r.ok && r.status === 200) e.waitUntil(c.put(req, r.clone()).catch(() => { }));
  return r;
}

// Fontes do Google: serve do cache quando existir e atualiza em segundo plano; em miss, busca na rede.
async function font(e, req) {
  const c = await caches.open(V), hit = await c.match(req);
  let save = Promise.resolve();
  const net = fetch(req).then(r => {
    if ((r.ok && r.status === 200) || r.type === 'opaque') save = c.put(req, r.clone()).catch(() => { });
    return r;
  });
  e.waitUntil(net.then(() => save, () => { }));
  if (hit) return hit;
  return net;
}

self.addEventListener('fetch', e => {
  const req = e.request, url = new URL(req.url);
  if (req.method !== 'GET') return;
  if (url.origin === location.origin) {
    if (/^\/(api|auth|hooks)(\/|$)/.test(url.pathname)) return;
    if (req.mode === 'navigate') {
      if (url.pathname === '/') {
        if (hasAuthQuery(url)) return;
        e.respondWith(shell(req));
        return;
      }
      e.respondWith(fresh(e, req));
      return;
    }
    if (url.pathname.startsWith('/zzz/img/') || url.pathname.startsWith('/icons/') || url.pathname.startsWith('/fonts/') || url.pathname.startsWith('/estela-arte/')) { e.respondWith(img(e, req)); return; }
    // nome com hash: o conteúdo nunca muda, então o que está guardado vale (sem buscar na rede em hit)
    if (url.pathname.startsWith('/assets/')) { e.respondWith(asset(e, req)); return; }
    // raiz fora de navegação não sobrescreve o shell versionado em V
    e.respondWith(fresh(e, req, url.pathname !== '/'));
    return;
  }
  if (/^fonts\.(googleapis|gstatic)\.com$/.test(url.hostname)) e.respondWith(font(e, req));
});

// Avisos push da Rami: um aviso por conversa (o mais novo substitui o anterior), com o nome da conversa.
// O app fecha o aviso quando a conversa é aberta (estela-controles.js → limparAvisosConversa).
const ID_CONVERSA = /^[A-Za-z0-9_-]{6,80}$/;
const ID_RUN = /^run_[A-Za-z0-9]{8,64}$/;
const validConv = v => typeof v === 'string' && ID_CONVERSA.test(v);
const validRun = v => typeof v === 'string' && ID_RUN.test(v);
const tituloAviso = v => {
  if (typeof v !== 'string') return '';
  const s = v.replace(/[\u0000-\u001f\u007f-\u009f]+/g, ' ').replace(/\s+/g, ' ').trim();
  const cps = [...s];
  return cps.length > 60 ? cps.slice(0, 59).join('').trimEnd() + '…' : s;
};
const janelasDoApp = async () => {
  const lista = await self.clients.matchAll({ type: 'window', includeUncontrolled: true });
  return lista.filter(c => {
    try {
      const u = new URL(c.url);
      return u.origin === self.location.origin && u.pathname === '/';
    } catch {
      return false;
    }
  });
};

// O app informa qual conversa está na tela (estela-controles.js → informarTela). Se o SW reiniciar, perde a
// informação e o aviso volta a tocar normalmente, que é o lado seguro.
const telaPorJanela = new Map();
self.addEventListener('message', e => {
  const d = e.data;
  if (!d || d.type !== 'estela:tela' || !e.source || !e.source.id) return;
  if (d.conversa && validConv(d.conversa)) telaPorJanela.set(e.source.id, d.conversa);
  else telaPorJanela.delete(e.source.id);
});

self.addEventListener('push', e => {
  let payload = null;
  if (e.data) {
    try { payload = e.data.json(); } catch { payload = null; }
  }
  const conversa = payload && validConv(payload.conversa) ? payload.conversa : null;
  const run = payload && validRun(payload.run) ? payload.run : null;
  const titulo = payload ? tituloAviso(payload.titulo) : '';
  // trabalho do Hermes que terminou ou falhou: aviso próprio, que uma resposta nova da conversa não substitui
  const t = payload && payload.trabalho && validConv(payload.trabalho.id) ? payload.trabalho : null;
  const falhou = !!t && t.estado === 'falhou';
  const tag = t ? 'estela-trab-' + t.id : conversa ? 'estela-conv-' + conversa : 'estela-aviso';
  e.waitUntil((async () => {
    let janelas = [];
    try { janelas = await janelasDoApp(); } catch {}
    // com essa conversa aberta na tela o aviso chega sem som e o app o fecha em seguida
    const conversaNaTela = !!conversa && janelas.some(c => c.visibilityState === 'visible' && telaPorJanela.get(c.id) === conversa);
    await self.registration.showNotification(t ? `${falhou ? 'Trabalho falhou' : 'Trabalho pronto'}: ${titulo || 'sem nome'}` : titulo || 'Rami', {
      body: t ? (falhou ? 'Toque para ver o que aconteceu.' : 'Toque para ver o resultado.') : titulo ? 'Resposta pronta. Toque para abrir.' : 'Uma resposta ficou pronta.',
      icon: falhou ? AVISO.falhou : AVISO.pronta,
      badge: AVISO.selo, // o Android usa só a transparência: imagem sem fundo vazado vira um quadrado
      tag,
      renotify: !conversaNaTela,
      silent: conversaNaTela,
      data: { conversa, run, titulo },
    });
    // se essa conversa já estiver aberta na tela, o app fecha o aviso na hora
    for (const c of janelas) {
      try { c.postMessage({ type: 'estela:aviso-mostrado', conversa }); } catch {}
    }
  })());
});

self.addEventListener('notificationclick', e => {
  e.notification.close();
  const d = e.notification && e.notification.data && typeof e.notification.data === 'object' ? e.notification.data : {};
  const conversa = validConv(d.conversa) ? d.conversa : null;
  const run = validRun(d.run) ? d.run : null;
  const destino = conversa ? '/?conversa=' + encodeURIComponent(conversa) + '#hermes' : '/#hermes';

  e.waitUntil((async () => {
    const mesmas = await janelasDoApp();
    const alvo = mesmas.find(c => c.focused) || mesmas.find(c => c.visibilityState === 'visible') || mesmas[0] || null;
    if (alvo) {
      try { if ('focus' in alvo) await alvo.focus(); } catch {}
      try {
        alvo.postMessage({ type: 'estela:abrir-conversa', conversa, run });
        return;
      } catch {}
    }
    if (self.clients.openWindow) {
      await self.clients.openWindow(destino);
    }
  })());
});
