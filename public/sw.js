// Minha Vida · service worker: o app abre mesmo sem internet. Dados e login sempre vão direto ao servidor.
const V = 'mv-v22';
// JS e CSS do app, com hash no nome: o build (vite.config.js) preenche a lista e acrescenta um hash à versão
const ASSETS = [];
const SHELL = ['/', '/manifest.webmanifest', '/icons/icon-192.png', '/icons/icon-512.png', ...ASSETS];
// Imagens (retratos do ZZZ, ícones) não mudam de uma versão para outra: ficam num cache próprio, que sobrevive às publicações.
const IMG = 'mv-img-1';

self.addEventListener('install', e => {
  e.waitUntil(caches.open(V).then(c => c.addAll(SHELL)).then(() => self.skipWaiting()));
});
self.addEventListener('activate', e => {
  e.waitUntil(caches.keys().then(ks => Promise.all(ks.filter(k => k !== V && k !== IMG).map(k => caches.delete(k)))).then(() => self.clients.claim()));
});

// Rede primeiro (4 s); se a rede demorar ou cair, serve o que está guardado. A resposta da rede que chegar depois
// ainda atualiza o cache (e.waitUntil segura o service worker vivo até gravar).
async function fresh(e, req, key) {
  const c = await caches.open(V);
  const net = fetch(req).then(r => { if (r.ok) e.waitUntil(c.put(key || req, r.clone())); return r; });
  e.waitUntil(net.catch(() => { }));
  try {
    return await Promise.race([net, new Promise((_, rej) => setTimeout(() => rej(new Error('lento')), 4000))]);
  } catch (err) {
    const hit = await c.match(key || req);
    if (hit) return hit;
    return net; // nada guardado: espera a rede mesmo
  }
}
// Cache primeiro: imagens e ícones. Na falta, busca e guarda.
async function img(e, req) {
  const c = await caches.open(IMG), hit = await c.match(req);
  if (hit) return hit;
  const r = await fetch(req);
  if (r.ok) e.waitUntil(c.put(req, r.clone()));
  return r;
}
async function cached(req) {
  const c = await caches.open(V), hit = await c.match(req);
  const net = fetch(req).then(r => { if (r.ok || r.type === 'opaque') c.put(req, r.clone()); return r; }).catch(() => hit);
  return hit || net;
}

self.addEventListener('fetch', e => {
  const req = e.request, url = new URL(req.url);
  if (req.method !== 'GET') return;
  if (url.origin === location.origin) {
    if (url.pathname.startsWith('/api/') || url.pathname.startsWith('/auth/')) return;
    if (req.mode === 'navigate') { e.respondWith(fresh(e, req, url.pathname === '/' ? '/' : undefined)); return; }
    if (url.pathname.startsWith('/zzz/img/') || url.pathname.startsWith('/icons/')) { e.respondWith(img(e, req)); return; }
    // nome com hash: o conteúdo nunca muda, então o que está guardado vale
    if (url.pathname.startsWith('/assets/')) { e.respondWith(cached(req)); return; }
    e.respondWith(fresh(e, req));
    return;
  }
  if (/fonts\.(googleapis|gstatic)\.com$/.test(url.hostname)) e.respondWith(cached(req));
});
