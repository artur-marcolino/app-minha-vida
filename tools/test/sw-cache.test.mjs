// Testes reais do service worker (public/sw.js) em sandbox vm. Roda com: npm test
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import vm from 'node:vm';

const ORIGIN = 'https://minha-vida.test';
const SW_URL = new URL('../../public/sw.js', import.meta.url);
const RAW_SW = readFileSync(SW_URL, 'utf8');
const BASE_V = (RAW_SW.match(/const V = '([^']+)';/) || [])[1];

const keyOf = req => new URL(typeof req === 'string' ? req : req.url, ORIGIN).href;

// Objeto compatível com FetchEvent.request sem chamar `new Request(..., { mode: 'navigate' })`,
// que a especificação Fetch/Undici recusa construir em JS de usuário.
function makeReq(path, { method = 'GET', mode = 'cors' } = {}) {
  return { url: new URL(path, ORIGIN).href, method, mode };
}

function htmlRes(body, status = 200) {
  return new Response(body, { status, headers: { 'content-type': 'text/html; charset=utf-8' } });
}

function jsRes(body, status = 200) {
  return new Response(body, { status, headers: { 'content-type': 'application/javascript; charset=utf-8' } });
}

function cssRes(body, status = 200) {
  return new Response(body, { status, headers: { 'content-type': 'text/css; charset=utf-8' } });
}

function opaqueRes() {
  return {
    ok: false,
    status: 0,
    type: 'opaque',
    headers: new Headers(),
    clone() { return opaqueRes(); },
    async text() { return ''; },
  };
}

async function raceTimeout(promise, ms = 150) {
  let t;
  try {
    return await Promise.race([
      promise,
      new Promise((_, rej) => { t = setTimeout(() => rej(new Error(`excedeu ${ms} ms (travou na rede)`)), ms); }),
    ]);
  } finally {
    clearTimeout(t);
  }
}

function createCacheStorage(getFetch, backing = new Map()) {
  return {
    backing,
    async open(name) {
      if (!backing.has(name)) backing.set(name, new Map());
      const map = backing.get(name);
      return {
        async match(req) {
          const hit = map.get(keyOf(req));
          return hit ? hit.clone() : undefined;
        },
        async put(req, res) {
          map.set(keyOf(req), res.clone());
        },
        async addAll(urls) {
          // Igual à Cache API: só grava se todos os itens responderem ok
          const fetched = [];
          for (const u of urls) {
            const k = keyOf(u);
            const r = await getFetch()(k);
            if (!r || !r.ok) throw new TypeError(`addAll falhou em ${u}: ${r ? r.status : 'sem resposta'}`);
            fetched.push([k, r.clone()]);
          }
          for (const [k, r] of fetched) map.set(k, r);
        },
      };
    },
    async keys() { return [...backing.keys()]; },
    async delete(name) { return backing.delete(name); },
  };
}

function loadSw({ assets = null, versionSuffix = null, backing = new Map(), fetchImpl } = {}) {
  let code = RAW_SW;
  let version = BASE_V;
  if (assets) {
    code = code.replace('const ASSETS = [];', () => `const ASSETS = ${JSON.stringify(assets)};`);
  }
  if (versionSuffix) {
    version = `${BASE_V}-${versionSuffix}`;
    code = code.replace(/const V = '([^']+)';/, (_, v) => `const V = '${v}-${versionSuffix}';`);
  }

  const listeners = new Map();
  const fetchCalls = [];
  let currentFetch = fetchImpl || (async () => { throw new Error('rede não configurada'); });
  const wrappedFetch = req => {
    fetchCalls.push(keyOf(req));
    return currentFetch(req);
  };

  const caches = createCacheStorage(() => wrappedFetch, backing);
  let skipWaitingCalls = 0;
  let claimCalls = 0;
  let clientNavigateCalls = 0;

  const sandbox = {
    URL,
    Headers,
    Response,
    setTimeout,
    clearTimeout,
    location: { origin: ORIGIN, href: `${ORIGIN}/sw.js` },
    caches,
    fetch: wrappedFetch,
    addEventListener(type, fn) {
      if (!listeners.has(type)) listeners.set(type, []);
      listeners.get(type).push(fn);
    },
    skipWaiting() {
      skipWaitingCalls++;
      return Promise.resolve();
    },
    clients: {
      claim() {
        claimCalls++;
        return Promise.resolve();
      },
      async matchAll() {
        return [{
          navigate() {
            clientNavigateCalls++;
            return Promise.resolve(null);
          },
        }];
      },
    },
  };
  sandbox.self = sandbox;

  const ctx = vm.createContext(sandbox);
  new vm.Script(code, { filename: 'public/sw.js' }).runInContext(ctx);

  async function dispatchLifecycle(type) {
    const waited = [];
    const ev = { waitUntil(p) { waited.push(Promise.resolve(p)); } };
    for (const fn of listeners.get(type) || []) fn(ev);
    await Promise.all(waited);
  }

  function dispatchFetch(path, opts = {}) {
    const req = makeReq(path, opts);
    const waited = [];
    let intercepted = false;
    let response = null;
    const ev = {
      request: req,
      respondWith(p) {
        intercepted = true;
        response = Promise.resolve(p);
      },
      waitUntil(p) {
        waited.push(Promise.resolve(p));
      },
    };
    for (const fn of listeners.get('fetch') || []) fn(ev);
    return {
      intercepted,
      response,
      waitUntil: () => Promise.all(waited),
    };
  }

  return {
    version,
    caches,
    backing,
    fetchCalls,
    setFetch(fn) { currentFetch = fn; },
    dispatchLifecycle,
    dispatchFetch,
    stats: () => ({ skipWaitingCalls, claimCalls, clientNavigateCalls }),
  };
}

test('public/sw.js preserva formato esperado pelo Vite e pelo check.mjs', () => {
  assert.match(RAW_SW, /const V = 'mv-v\d+';/);
  assert.ok(RAW_SW.includes('const ASSETS = [];'), 'const ASSETS = []; precisa existir para o Vite');
  assert.doesNotThrow(() => new vm.Script(RAW_SW, { filename: 'public/sw.js' }));
});

test('navegação na raiz /?atalho=1 com rede pendente serve / do cache V sem chamar fetch', async () => {
  const sw = loadSw({
    fetchImpl: () => new Promise(() => { }), // rede pendente para sempre
  });
  const c = await sw.caches.open(sw.version);
  await c.put('/', htmlRes('<html>shell-v1</html>'));

  for (const path of ['/', '/?atalho=1']) {
    const ev = sw.dispatchFetch(path, { mode: 'navigate' });
    assert.equal(ev.intercepted, true);
    const res = await raceTimeout(ev.response, 150);
    assert.equal(res.status, 200);
    assert.equal(await res.text(), '<html>shell-v1</html>');
  }
  assert.deepEqual(sw.fetchCalls, []);
});

test('erro de login via URL (/?erro=acesso) usa shell em cache sem redirecionar e sem gravar chave extra', async () => {
  const sw = loadSw({
    fetchImpl: () => new Promise(() => { }),
  });
  const c = await sw.caches.open(sw.version);
  await c.put('/', htmlRes('<html>shell-login</html>'));

  const ev = sw.dispatchFetch('/?erro=acesso', { mode: 'navigate' });
  assert.equal(ev.intercepted, true);
  const res = await raceTimeout(ev.response, 150);
  // 200 sem redirecionamento mantém ?erro=acesso em location.search para o api.js exibir o aviso
  assert.equal(res.status, 200);
  assert.equal(res.headers.get('location'), null);
  assert.equal(await res.text(), '<html>shell-login</html>');
  assert.deepEqual(sw.fetchCalls, []);
  assert.equal(await c.match('/?erro=acesso'), undefined);
});

test('navegação na raiz com query de autenticação não é interceptada pelo SW', async () => {
  const sw = loadSw({
    fetchImpl: () => new Promise(() => { }),
  });
  const c = await sw.caches.open(sw.version);
  await c.put('/', htmlRes('<html>shell-v1</html>'));

  for (const path of ['/?code=abc&state=123', '/?auth=1', '/?token=xyz', '/?login=1']) {
    const ev = sw.dispatchFetch(path, { mode: 'navigate' });
    assert.equal(ev.intercepted, false, `${path} não deve ser interceptado`);
  }
  assert.deepEqual(sw.fetchCalls, []);
});

test('miss na navegação da raiz cai na rede e não contamina o cache do shell V com HTML de outra versão ou erro', async () => {
  const sw = loadSw({
    assets: ['/assets/index-v1.js'],
    versionSuffix: '11111111',
    fetchImpl: async () => htmlRes('<html>shell-v2 /assets/index-v2.js</html>'),
  });

  // Miss com 200 de versão diferente: entrega ao navegador, mas não grava em V
  const evV2 = sw.dispatchFetch('/?atalho=1', { mode: 'navigate' });
  assert.equal(evV2.intercepted, true);
  const resV2 = await evV2.response;
  await evV2.waitUntil();
  assert.equal(resV2.status, 200);
  assert.equal(await resV2.text(), '<html>shell-v2 /assets/index-v2.js</html>');
  assert.equal(sw.fetchCalls.length, 1);

  const c = await sw.caches.open(sw.version);
  assert.equal(await c.match('/'), undefined);
  assert.equal(await c.match('/?atalho=1'), undefined);

  // Miss com erro 500: devolve 500 e não grava no cache
  sw.setFetch(async () => htmlRes('erro interno', 500));
  const evErr = sw.dispatchFetch('/', { mode: 'navigate' });
  const resErr = await evErr.response;
  await evErr.waitUntil();
  assert.equal(resErr.status, 500);
  assert.equal(await c.match('/'), undefined);

  // Mesmo num GET não-navegação em '/', o cache V já populado com v1 não é sobrescrito por v2
  await c.put('/', htmlRes('<html>shell-v1</html>'));
  sw.setFetch(async () => htmlRes('<html>shell-v2</html>'));
  const evSub = sw.dispatchFetch('/', { mode: 'same-origin' });
  const resSub = await evSub.response;
  await evSub.waitUntil();
  assert.equal(await resSub.text(), '<html>shell-v2</html>');
  const cachedAfter = await c.match('/');
  assert.equal(await cachedAfter.text(), '<html>shell-v1</html>');
});

test('assets locais com hash (/assets/*) em hit no cache V não disparam fetch mesmo com rede pendente', async () => {
  const sw = loadSw({
    fetchImpl: () => new Promise(() => { }), // rede pendente
  });
  const c = await sw.caches.open(sw.version);
  await c.put('/assets/index-a1b2c3d4.js', jsRes('console.log("ok")'));
  await c.put('/assets/index-e5f6a7b8.css', cssRes('body{color:#fff}'));

  const evJs = sw.dispatchFetch('/assets/index-a1b2c3d4.js', { mode: 'cors' });
  assert.equal(evJs.intercepted, true);
  const resJs = await raceTimeout(evJs.response, 150);
  assert.equal(await resJs.text(), 'console.log("ok")');

  const evCss = sw.dispatchFetch('/assets/index-e5f6a7b8.css', { mode: 'no-cors' });
  assert.equal(evCss.intercepted, true);
  const resCss = await raceTimeout(evCss.response, 150);
  assert.equal(await resCss.text(), 'body{color:#fff}');

  assert.deepEqual(sw.fetchCalls, []);
});

test('assets locais com hash em miss fazem fallback para rede, gravam 200 válido e nunca gravam erro nem HTML', async () => {
  const sw = loadSw({
    fetchImpl: async req => {
      const u = keyOf(req);
      if (u.endsWith('/assets/app-1234abcd.js')) return jsRes('export const ok = 1;');
      if (u.endsWith('/assets/falha-404.js')) return new Response('não encontrado', { status: 404 });
      if (u.endsWith('/assets/falha-500.js')) return new Response('erro', { status: 500 });
      if (u.endsWith('/assets/parcial-206.js')) return new Response('parte', { status: 206 });
      if (u.endsWith('/assets/html-inesperado.js')) return htmlRes('<html>fallback</html>', 200);
      return new Response('ok', { status: 200 });
    },
  });

  // Miss com 200 válido: busca na rede e grava em V
  const evOk = sw.dispatchFetch('/assets/app-1234abcd.js');
  const resOk = await evOk.response;
  await evOk.waitUntil();
  assert.equal(resOk.status, 200);
  assert.equal(await resOk.text(), 'export const ok = 1;');
  assert.equal(sw.fetchCalls.length, 1);

  // Segunda abertura: hit em V, zero fetch mesmo com rede travada
  sw.setFetch(() => new Promise(() => { }));
  const evHit = sw.dispatchFetch('/assets/app-1234abcd.js');
  const resHit = await raceTimeout(evHit.response, 150);
  assert.equal(await resHit.text(), 'export const ok = 1;');
  assert.equal(sw.fetchCalls.length, 1);

  // Erros (404, 500), 206 e 200 text/html não são gravados no cache V
  sw.setFetch(async req => {
    const u = keyOf(req);
    if (u.endsWith('/assets/falha-404.js')) return new Response('não encontrado', { status: 404 });
    if (u.endsWith('/assets/falha-500.js')) return new Response('erro', { status: 500 });
    if (u.endsWith('/assets/parcial-206.js')) return new Response('parte', { status: 206 });
    return htmlRes('<html>fallback</html>', 200);
  });

  const c = await sw.caches.open(sw.version);
  for (const [path, expectedStatus] of [
    ['/assets/falha-404.js', 404],
    ['/assets/falha-500.js', 500],
    ['/assets/parcial-206.js', 206],
    ['/assets/html-inesperado.js', 200],
  ]) {
    const ev = sw.dispatchFetch(path);
    const res = await ev.response;
    await ev.waitUntil();
    assert.equal(res.status, expectedStatus);
    assert.equal(await c.match(path), undefined, `${path} não pode ser gravado em cache`);
  }
});

test('rotas /api/, /auth/, /hooks/ e requisições não-GET nunca são interceptadas', () => {
  const sw = loadSw({ fetchImpl: () => new Promise(() => { }) });
  const cases = [
    ['/api/me', { method: 'GET', mode: 'cors' }],
    ['/api/docs', { method: 'GET', mode: 'cors' }],
    ['/api/docs/tasks', { method: 'PUT', mode: 'cors' }],
    ['/auth/login', { method: 'GET', mode: 'navigate' }],
    ['/auth/callback?code=1&state=2', { method: 'GET', mode: 'navigate' }],
    ['/auth/dev', { method: 'GET', mode: 'navigate' }],
    ['/auth/logout', { method: 'POST', mode: 'cors' }],
    ['/hooks/pluggy/segredo', { method: 'POST', mode: 'cors' }],
    ['/', { method: 'POST', mode: 'cors' }],
  ];
  for (const [path, opts] of cases) {
    const ev = sw.dispatchFetch(path, opts);
    assert.equal(ev.intercepted, false, `${opts.method} ${path} não deve ser interceptado`);
  }
  assert.deepEqual(sw.fetchCalls, []);
});

test('privacidade e manifesto preservam rede-primeiro com fallback ao cache sem servir / nem cachear erro', async () => {
  const sw = loadSw({
    fetchImpl: async req => {
      const u = keyOf(req);
      if (u.endsWith('/privacidade')) return htmlRes('<html>privacidade-nova</html>');
      if (u.endsWith('/manifest.webmanifest')) return new Response('{"name":"Minha Vida v2"}', { status: 200 });
      return new Response('nao', { status: 404 });
    },
  });
  const c = await sw.caches.open(sw.version);
  await c.put('/', htmlRes('<html>app-root</html>'));
  await c.put('/privacidade', htmlRes('<html>privacidade-antiga</html>'));
  await c.put('/manifest.webmanifest', new Response('{"name":"Minha Vida v1"}', { status: 200 }));

  // Online: privacidade vai à rede, atualiza /privacidade e não mexe em /
  const evPriv = sw.dispatchFetch('/privacidade', { mode: 'navigate' });
  assert.equal(evPriv.intercepted, true);
  const resPriv = await evPriv.response;
  await evPriv.waitUntil();
  assert.equal(await resPriv.text(), '<html>privacidade-nova</html>');
  assert.equal(await (await c.match('/')).text(), '<html>app-root</html>');
  assert.equal(await (await c.match('/privacidade')).text(), '<html>privacidade-nova</html>');

  // Online com erro 500: não sobrescreve o cache de /privacidade
  sw.setFetch(async () => htmlRes('erro', 500));
  const evPrivErr = sw.dispatchFetch('/privacidade', { mode: 'navigate' });
  const resPrivErr = await evPrivErr.response;
  await evPrivErr.waitUntil();
  assert.equal(resPrivErr.status, 500);
  assert.equal(await (await c.match('/privacidade')).text(), '<html>privacidade-nova</html>');

  // Offline: /privacidade e /manifest.webmanifest caem no cache próprio (nunca no /)
  sw.setFetch(async () => { throw new TypeError('offline'); });
  const evPrivOff = sw.dispatchFetch('/privacidade', { mode: 'navigate' });
  assert.equal(await (await evPrivOff.response).text(), '<html>privacidade-nova</html>');
  await evPrivOff.waitUntil();

  const evManOff = sw.dispatchFetch('/manifest.webmanifest');
  assert.equal(await (await evManOff.response).text(), '{"name":"Minha Vida v1"}');
  await evManOff.waitUntil();
});

test('imagens (/zzz/img/, /icons/) e fontes do Google funcionam em hit/miss sem cachear erro', async () => {
  const sw = loadSw({
    fetchImpl: async req => {
      const u = keyOf(req);
      if (u.endsWith('/zzz/img/miyabi.webp')) return new Response('img-bytes', { status: 200 });
      if (u.endsWith('/zzz/img/404.webp')) return new Response('nao', { status: 404 });
      if (u.startsWith('https://fonts.googleapis.com/')) return cssRes('@font-face{}');
      if (u.startsWith('https://fonts.gstatic.com/ok')) return opaqueRes();
      return new Response('erro', { status: 500 });
    },
  });

  // Imagem: miss busca e grava em mv-img-1
  const evImgMiss = sw.dispatchFetch('/zzz/img/miyabi.webp');
  assert.equal(await (await evImgMiss.response).text(), 'img-bytes');
  await evImgMiss.waitUntil();
  const imgCache = await sw.caches.open('mv-img-1');
  assert.equal(await (await imgCache.match('/zzz/img/miyabi.webp')).text(), 'img-bytes');

  // Imagem 404 não entra em mv-img-1
  const evImgErr = sw.dispatchFetch('/zzz/img/404.webp');
  assert.equal((await evImgErr.response).status, 404);
  await evImgErr.waitUntil();
  assert.equal(await imgCache.match('/zzz/img/404.webp'), undefined);

  // Ícone já pré-cacheado em V responde sem fetch mesmo com mv-img-1 vazio
  const vCache = await sw.caches.open(sw.version);
  await vCache.put('/icons/icon-192.png', new Response('png-192', { status: 200 }));
  const callsAntes = sw.fetchCalls.length;
  const evIcon = sw.dispatchFetch('/icons/icon-192.png');
  assert.equal(await (await evIcon.response).text(), 'png-192');
  assert.equal(sw.fetchCalls.length, callsAntes);

  // Imagem em hit em mv-img-1 responde sem fetch mesmo com rede pendente
  sw.setFetch(() => new Promise(() => { }));
  const evImgHit = sw.dispatchFetch('/zzz/img/miyabi.webp');
  assert.equal(await (await raceTimeout(evImgHit.response, 150)).text(), 'img-bytes');
  assert.equal(sw.fetchCalls.length, callsAntes);

  // Fontes do Google: miss grava 200 e opaque, não grava 500; domínio falso não é interceptado
  sw.setFetch(async req => {
    const u = keyOf(req);
    if (u.startsWith('https://fonts.googleapis.com/css2')) return cssRes('@font-face{font-family:Inter}');
    if (u.startsWith('https://fonts.gstatic.com/s/inter.woff2')) return opaqueRes();
    return new Response('erro', { status: 500 });
  });
  const evFontCss = sw.dispatchFetch('https://fonts.googleapis.com/css2?family=Inter');
  assert.equal(evFontCss.intercepted, true);
  assert.equal(await (await evFontCss.response).text(), '@font-face{font-family:Inter}');
  await evFontCss.waitUntil();
  assert.ok(await vCache.match('https://fonts.googleapis.com/css2?family=Inter'));

  const evFontBin = sw.dispatchFetch('https://fonts.gstatic.com/s/inter.woff2');
  assert.equal((await evFontBin.response).type, 'opaque');
  await evFontBin.waitUntil();
  assert.ok(await vCache.match('https://fonts.gstatic.com/s/inter.woff2'));

  const evFontErr = sw.dispatchFetch('https://fonts.gstatic.com/erro.woff2');
  assert.equal((await evFontErr.response).status, 500);
  await evFontErr.waitUntil();
  assert.equal(await vCache.match('https://fonts.gstatic.com/erro.woff2'), undefined);

  // Hit em fonte responde imediatamente mesmo se a revalidação em segundo plano ficar pendente
  sw.setFetch(() => new Promise(() => { }));
  const evFontHit = sw.dispatchFetch('https://fonts.googleapis.com/css2?family=Inter');
  assert.equal(await (await raceTimeout(evFontHit.response, 150)).text(), '@font-face{font-family:Inter}');

  // Host que apenas termina com fonts.googleapis.com não deve ser interceptado
  const evFake = sw.dispatchFetch('https://evilfonts.googleapis.com/css2');
  assert.equal(evFake.intercepted, false);
});

test('fluxo natural de atualização V1 -> V2 instala novo shell, apaga cache antigo, preserva mv-img-1 e não força reload', async () => {
  const backing = new Map();

  // --- Versão 1 ---
  const sw1 = loadSw({
    assets: ['/assets/index-v1.js', '/assets/index-v1.css'],
    versionSuffix: '11111111',
    backing,
    fetchImpl: async req => {
      const u = keyOf(req);
      if (u === `${ORIGIN}/`) return htmlRes('<html>v1</html>');
      if (u.endsWith('/manifest.webmanifest')) return new Response('{"v":1}', { status: 200 });
      if (u.endsWith('/icons/icon-192.png')) return new Response('i192', { status: 200 });
      if (u.endsWith('/icons/icon-512.png')) return new Response('i512', { status: 200 });
      if (u.includes('/fonts/') && u.endsWith('.woff2')) return new Response('font', { status: 200, headers: { 'content-type': 'font/woff2' } });
      if (u.endsWith('/assets/index-v1.js')) return jsRes('// v1');
      if (u.endsWith('/assets/index-v1.css')) return cssRes('/* v1 */');
      return new Response('nao', { status: 404 });
    },
  });

  await sw1.dispatchLifecycle('install');
  await sw1.dispatchLifecycle('activate');
  assert.equal(sw1.stats().skipWaitingCalls, 1);
  assert.equal(sw1.stats().claimCalls, 1);
  assert.equal(sw1.stats().clientNavigateCalls, 0);

  // Popula imagem persistente em mv-img-1
  const imgStore = await sw1.caches.open('mv-img-1');
  await imgStore.put('/zzz/img/agente.webp', new Response('retrato', { status: 200 }));

  // --- Tentativa falha da Versão 2 (rede cai durante install) não contamina V1 ---
  const sw2Falha = loadSw({
    assets: ['/assets/index-v2.js'],
    versionSuffix: '22222222',
    backing,
    fetchImpl: async req => {
      if (keyOf(req).endsWith('/assets/index-v2.js')) return new Response('erro', { status: 503 });
      return htmlRes('<html>v2</html>');
    },
  });
  await assert.rejects(() => sw2Falha.dispatchLifecycle('install'));
  assert.equal(sw2Falha.stats().skipWaitingCalls, 0);
  // V1 permanece intacta
  const v1Cache = await sw1.caches.open(sw1.version);
  assert.equal(await (await v1Cache.match('/')).text(), '<html>v1</html>');
  assert.equal(await (await v1Cache.match('/assets/index-v1.js')).text(), '// v1');

  // --- Instalação e ativação bem-sucedidas da Versão 2 ---
  const sw2 = loadSw({
    assets: ['/assets/index-v2.js', '/assets/index-v2.css'],
    versionSuffix: '22222222',
    backing,
    fetchImpl: async req => {
      const u = keyOf(req);
      if (u === `${ORIGIN}/`) return htmlRes('<html>v2</html>');
      if (u.endsWith('/manifest.webmanifest')) return new Response('{"v":2}', { status: 200 });
      if (u.endsWith('/icons/icon-192.png')) return new Response('i192', { status: 200 });
      if (u.endsWith('/icons/icon-512.png')) return new Response('i512', { status: 200 });
      if (u.includes('/fonts/') && u.endsWith('.woff2')) return new Response('font', { status: 200, headers: { 'content-type': 'font/woff2' } });
      if (u.endsWith('/assets/index-v2.js')) return jsRes('// v2');
      if (u.endsWith('/assets/index-v2.css')) return cssRes('/* v2 */');
      return new Response('nao', { status: 404 });
    },
  });

  await sw2.dispatchLifecycle('install');
  await sw2.dispatchLifecycle('activate');
  assert.equal(sw2.stats().skipWaitingCalls, 1);
  assert.equal(sw2.stats().claimCalls, 1);
  assert.equal(sw2.stats().clientNavigateCalls, 0);

  // Cache V1 foi removido; V2 e mv-img-1 sobreviveram
  const keys = (await sw2.caches.keys()).sort();
  assert.deepEqual(keys, ['mv-img-1', sw2.version].sort());
  assert.equal(await (await (await sw2.caches.open('mv-img-1')).match('/zzz/img/agente.webp')).text(), 'retrato');

  // Nova navegação sob V2 (mesmo com rede travada) serve HTML v2 e asset v2 sem chamar fetch
  sw2.fetchCalls.length = 0;
  sw2.setFetch(() => new Promise(() => { }));
  const evNav = sw2.dispatchFetch('/?atalho=1', { mode: 'navigate' });
  assert.equal(await (await raceTimeout(evNav.response, 150)).text(), '<html>v2</html>');
  const evAsset = sw2.dispatchFetch('/assets/index-v2.js');
  assert.equal(await (await raceTimeout(evAsset.response, 150)).text(), '// v2');
  assert.deepEqual(sw2.fetchCalls, []);
});
