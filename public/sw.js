// Minha Vida · service worker: o app abre mesmo sem internet. Dados e login sempre vão direto ao servidor.
const V = 'mv-v16';
const SHELL = ['/', '/api.js', '/manifest.webmanifest', '/icons/icon-192.png', '/icons/icon-512.png'];

self.addEventListener('install', e => {
  e.waitUntil(caches.open(V).then(c => c.addAll(SHELL)).then(() => self.skipWaiting()));
});
self.addEventListener('activate', e => {
  e.waitUntil(caches.keys().then(ks => Promise.all(ks.filter(k => k !== V).map(k => caches.delete(k)))).then(() => self.clients.claim()));
});

async function fresh(req, key) {
  const c = await caches.open(V);
  try {
    const net = await Promise.race([fetch(req), new Promise((_, rej) => setTimeout(() => rej(new Error('lento')), 4000))]);
    if (net.ok) c.put(key || req, net.clone());
    return net;
  } catch (e) {
    const hit = await c.match(key || req);
    if (hit) return hit;
    throw e;
  }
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
    if (req.mode === 'navigate') { e.respondWith(fresh(req, url.pathname === '/' ? '/' : undefined)); return; }
    e.respondWith(fresh(req));
    return;
  }
  if (/fonts\.(googleapis|gstatic)\.com$/.test(url.hostname)) e.respondWith(cached(req));
});
