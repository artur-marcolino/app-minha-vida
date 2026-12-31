// Testes funcionais do servidor Web Push da PWA Estela (src/push.js + src/worker.js + migrations/0010_push.sql)
// rodando contra SQLite real em memória (node:sqlite) e criptografia WebPush real (@block65/webcrypto-web-push).
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { DatabaseSync } from 'node:sqlite';
import worker from '../../src/worker.js';
import {
  VAPID_SUBJECT,
  PUSH_TTL,
  MAX_SUBS,
  MAX_PUSHES_POR_CRON,
  MAX_ATTEMPTS,
  provedorPermitido,
  processarPushPendentes,
  cronEstela,
  rondaEstela,
  PASSO_RONDA,
  FIM_RONDA,
} from '../../src/push.js';
import { textoDoAviso, tituloDoAviso, lerAvisos, dadosDoPedido } from '../../src/avisos.js';

const sql01 = readFileSync(new URL('../../migrations/0001_init.sql', import.meta.url), 'utf8');
const sql04 = readFileSync(new URL('../../migrations/0004_hermes.sql', import.meta.url), 'utf8');
const sql10 = readFileSync(new URL('../../migrations/0010_push.sql', import.meta.url), 'utf8');
const sql11 = readFileSync(new URL('../../migrations/0011_permissoes.sql', import.meta.url), 'utf8');
const sql12 = readFileSync(new URL('../../migrations/0012_escolha.sql', import.meta.url), 'utf8');
const sql16 = readFileSync(new URL('../../migrations/0016_trabalhos.sql', import.meta.url), 'utf8');
const sql17 = readFileSync(new URL('../../migrations/0017_trabalhos_aviso.sql', import.meta.url), 'utf8');
const sql18 = readFileSync(new URL('../../migrations/0018_rami_una.sql', import.meta.url), 'utf8');

const sql19 = readFileSync(new URL('../../migrations/0019_noticias.sql', import.meta.url), 'utf8');

const sql20 = readFileSync(new URL('../../migrations/0020_avisos.sql', import.meta.url), 'utf8');
const sql22 = readFileSync(new URL('../../migrations/0022_avisos_app.sql', import.meta.url), 'utf8');
const sql32 = readFileSync(new URL('../../migrations/0032_oficina.sql', import.meta.url), 'utf8');
const sql33 = readFileSync(new URL('../../migrations/0033_crivo.sql', import.meta.url), 'utf8');

const ORIGIN = 'https://app.test';
const enc = new TextEncoder();

function makeD1() {
  const db = new DatabaseSync(':memory:');
  db.exec(sql01);
  db.exec(sql04);
  // Colunas adicionadas em migrações intermediárias (0008/0009) usadas por hermes.js e pelo índice 0010
  db.exec('ALTER TABLE hermes_runs ADD COLUMN texto TEXT');
  db.exec('ALTER TABLE hermes_runs ADD COLUMN status TEXT');
  db.exec('ALTER TABLE hermes_runs ADD COLUMN fim INTEGER');
  db.exec('ALTER TABLE hermes_runs ADD COLUMN modelo TEXT');
  db.exec('ALTER TABLE hermes_runs ADD COLUMN uso TEXT');
  db.exec(sql10);
  db.exec(sql11);
  db.exec(sql12);
  db.exec(sql16);
  db.exec(sql17);
  db.exec(sql18);
  db.exec(sql19);
  db.exec(sql20);
  db.exec(sql22);
  db.exec(sql32); // o aviso de pedido deixa de fora o agente da oficina
  db.exec(sql33);
  // nos testes a resposta já veio: sem isto o aviso esperaria PRAZO_SAIDA
  db.exec("CREATE TRIGGER saida_padrao AFTER INSERT ON hermes_runs WHEN NEW.saida IS NULL BEGIN UPDATE hermes_runs SET saida = 'Resposta **pronta**.' WHERE run_id = NEW.run_id; END");

  const prepare = sql => {
    let args = [];
    const stmt = {
      bind(...a) { args = a; return stmt; },
      async first() { return db.prepare(sql).get(...args) ?? null; },
      async all() { return { results: db.prepare(sql).all(...args) }; },
      async run() {
        const r = db.prepare(sql).run(...args);
        return { meta: { changes: Number(r.changes) || 0 } };
      },
      _execSync() {
        const s = db.prepare(sql);
        if (/^\s*SELECT\b|\bRETURNING\b/i.test(sql)) return { results: s.all(...args) };
        const r = s.run(...args);
        return { meta: { changes: Number(r.changes) || 0 } };
      },
    };
    return stmt;
  };

  return {
    raw: db,
    prepare,
    async batch(list) {
      db.exec('BEGIN');
      try {
        const out = list.map(s => s._execSync());
        db.exec('COMMIT');
        return out;
      } catch (e) {
        db.exec('ROLLBACK');
        throw e;
      }
    },
  };
}

function b64url(bytes) {
  let s = '';
  for (let i = 0; i < bytes.length; i++) s += String.fromCharCode(bytes[i]);
  return btoa(s).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
}

async function sha256Hex(s) {
  const h = new Uint8Array(await crypto.subtle.digest('SHA-256', enc.encode(s)));
  return [...h].map(b => b.toString(16).padStart(2, '0')).join('');
}

async function criarSessao(DB, token = 'sessao-dono-1', expires = Date.now() + 864e5 * 180) {
  const hash = await sha256Hex(token);
  DB.raw.prepare('INSERT INTO sessions (hash, created, expires, ua) VALUES (?, ?, ?, ?)').run(hash, Date.now(), expires, 'test-ua');
  return { token, hash };
}

async function gerarVapid() {
  const kp = await crypto.subtle.generateKey({ name: 'ECDSA', namedCurve: 'P-256' }, true, ['sign', 'verify']);
  const rawPub = new Uint8Array(await crypto.subtle.exportKey('raw', kp.publicKey));
  const jwkPriv = await crypto.subtle.exportKey('jwk', kp.privateKey);
  return { publicKey: b64url(rawPub), privateKey: jwkPriv.d };
}

async function gerarInscricao(endpoint = 'https://fcm.googleapis.com/fcm/send/aparelho-1') {
  const kp = await crypto.subtle.generateKey({ name: 'ECDH', namedCurve: 'P-256' }, true, ['deriveBits']);
  const rawPub = new Uint8Array(await crypto.subtle.exportKey('raw', kp.publicKey));
  const auth = crypto.getRandomValues(new Uint8Array(16));
  return {
    json: {
      endpoint,
      expirationTime: null,
      keys: { p256dh: b64url(rawPub), auth: b64url(auth) },
    },
    privateKey: kp.privateKey,
    publicKeyBytes: rawPub,
    authBytes: auth,
  };
}

// Decifra um corpo RFC 8291 (aes128gcm) para provar criptografia real e auditar o payload exato
async function decifrarAes128Gcm(bodyBytes, sub) {
  const u8 = bodyBytes instanceof Uint8Array ? bodyBytes : new Uint8Array(bodyBytes);
  const salt = u8.slice(0, 16);
  const idLen = u8[20];
  assert.equal(idLen, 65, 'chave efêmera do servidor deve ter 65 bytes (P-256 descomprimida)');
  const serverPubBytes = u8.slice(21, 21 + idLen);
  const ciphertext = u8.slice(21 + idLen);

  const serverPub = await crypto.subtle.importKey('raw', serverPubBytes, { name: 'ECDH', namedCurve: 'P-256' }, false, []);
  const shared = await crypto.subtle.deriveBits({ name: 'ECDH', public: serverPub }, sub.privateKey, 256);

  const keyInfo = new Uint8Array([...enc.encode('WebPush: info\0'), ...sub.publicKeyBytes, ...serverPubBytes]);
  const sharedKey = await crypto.subtle.importKey('raw', shared, 'HKDF', false, ['deriveBits']);
  const ikm = await crypto.subtle.deriveBits({ name: 'HKDF', hash: 'SHA-256', salt: sub.authBytes, info: keyInfo }, sharedKey, 256);

  const ikmKey = await crypto.subtle.importKey('raw', ikm, 'HKDF', false, ['deriveBits']);
  const cekBytes = await crypto.subtle.deriveBits({ name: 'HKDF', hash: 'SHA-256', salt, info: enc.encode('Content-Encoding: aes128gcm\0') }, ikmKey, 128);
  const nonceBytes = await crypto.subtle.deriveBits({ name: 'HKDF', hash: 'SHA-256', salt, info: enc.encode('Content-Encoding: nonce\0') }, ikmKey, 96);

  const cek = await crypto.subtle.importKey('raw', cekBytes, { name: 'AES-GCM', length: 128 }, false, ['decrypt']);
  const plainPadded = new Uint8Array(await crypto.subtle.decrypt({ name: 'AES-GCM', iv: nonceBytes }, cek, ciphertext));

  let end = plainPadded.length;
  while (end > 0 && plainPadded[end - 1] === 0) end--;
  assert.equal(plainPadded[end - 1], 0x02, 'delimitador final RFC 8188 deve ser 0x02');
  return new TextDecoder().decode(plainPadded.slice(0, end - 1));
}

function decodificarJwtPayload(authHeader) {
  const m = String(authHeader || '').match(/^vapid t=([^,]+),\s*k=(.+)$/);
  assert.ok(m, 'cabeçalho Authorization deve seguir o esquema vapid (RFC 8292)');
  const seg = m[1].split('.')[1].replace(/-/g, '+').replace(/_/g, '/');
  const padded = seg + '='.repeat((4 - (seg.length % 4)) % 4);
  return { payload: JSON.parse(atob(padded)), key: m[2] };
}

function reqPush(method, { token, origin = ORIGIN, body, headers = {} } = {}) {
  const h = new Headers(headers);
  if (token) h.set('cookie', 'mv_s=' + token);
  if (origin !== null) h.set('origin', origin);
  if (body !== undefined && !h.has('content-type')) h.set('content-type', 'application/json');
  return new Request(ORIGIN + '/api/hermes/push', {
    method,
    headers: h,
    body: body === undefined ? undefined : (typeof body === 'string' ? body : JSON.stringify(body)),
  });
}

function inserirConversaERun(DB, { convId = 'conv_estela_01', title = 'Assunto secreto do dono', runId = 'run_aaaaaaaaaaaa01', texto = 'Senha e plano confidencial', status = 'completed', created, fim }) {
  const now = Date.now();
  const c = created ?? now;
  const f = fim === undefined ? now : fim;
  DB.raw.prepare('INSERT OR REPLACE INTO hermes_conv (id, title, created, updated) VALUES (?, ?, ?, ?)').run(convId, title, c, c);
  DB.raw.prepare('INSERT OR REPLACE INTO hermes_runs (run_id, conv_id, created, texto, status, fim) VALUES (?, ?, ?, ?, ?, ?)').run(runId, convId, c, texto, status, f);
}

/* ---------- 1. Contratos HTTP, autenticação, sameOrigin e provedores ---------- */
test('GET/PUT/DELETE /api/hermes/push: autenticação, sameOrigin, contratos e provedores conhecidos', async () => {
  const DB = makeD1();
  const vapid = await gerarVapid();
  const sess = await criarSessao(DB, 'tok-contratos');
  const env = { DB, VAPID_PUBLIC_KEY: vapid.publicKey, VAPID_PRIVATE_KEY: vapid.privateKey };

  // Sem login -> 401
  assert.equal((await worker.fetch(reqPush('GET', { origin: null }), env, {})).status, 401);
  // Sem mesma origem em PUT/DELETE -> 403
  assert.equal((await worker.fetch(reqPush('PUT', { token: sess.token, origin: 'https://evil.example', body: {} }), env, {})).status, 403);
  assert.equal((await worker.fetch(reqPush('DELETE', { token: sess.token, origin: null, body: {} }), env, {})).status, 403);

  // GET autenticado devolve apenas a chave pública (nunca a privada)
  const rGet = await worker.fetch(reqPush('GET', { token: sess.token, origin: null }), env, {});
  assert.equal(rGet.status, 200);
  const jGet = await rGet.json();
  assert.deepEqual(jGet, { chave: vapid.publicKey });
  assert.ok(!JSON.stringify(jGet).includes(vapid.privateKey));

  // GET sem chave configurada -> { chave: null }
  const rSemChave = await worker.fetch(reqPush('GET', { token: sess.token, origin: null }), { DB }, {});
  assert.equal(rSemChave.status, 200);
  assert.deepEqual(await rSemChave.json(), { chave: null });

  // PUT aceita PushSubscription.toJSON() direto para FCM, Mozilla, Apple e Windows
  const endpoints = [
    'https://fcm.googleapis.com/fcm/send/abc123',
    'https://updates.push.services.mozilla.com/wpush/v2/def456',
    'https://web.push.apple.com/Qghi789',
    'https://wns2-bl2p.notify.windows.com/w/?token=BQYAA123',
  ];
  for (const ep of endpoints) {
    const sub = await gerarInscricao(ep);
    const rPut = await worker.fetch(reqPush('PUT', { token: sess.token, body: sub.json }), env, {});
    assert.equal(rPut.status, 200);
    assert.deepEqual(await rPut.json(), { ok: true });
  }
  const rows = DB.raw.prepare('SELECT session_hash FROM push_subs').all();
  assert.equal(rows.length, 4);
  assert.ok(rows.every(r => r.session_hash === sess.hash));

  // DELETE remove pelo endpoint e é idempotente
  const rDel1 = await worker.fetch(reqPush('DELETE', { token: sess.token, body: { endpoint: endpoints[0] } }), env, {});
  assert.equal(rDel1.status, 200);
  assert.deepEqual(await rDel1.json(), { ok: true });
  assert.equal(DB.raw.prepare('SELECT COUNT(*) AS n FROM push_subs').get().n, 3);

  const rDel2 = await worker.fetch(reqPush('DELETE', { token: sess.token, body: { endpoint: endpoints[0] } }), env, {});
  assert.equal(rDel2.status, 200);
  assert.deepEqual(await rDel2.json(), { ok: true });

  // Método não suportado -> 405
  assert.equal((await worker.fetch(reqPush('POST', { token: sess.token, body: {} }), env, {})).status, 405);
});

/* ---------- 2. Validação, allowlist HTTPS, limites e proteção em repouso ---------- */
test('Validação estrita: allowlist HTTPS, chaves inválidas, corpo grande, limite de aparelhos e cifra em repouso', async () => {
  const DB = makeD1();
  const sess = await criarSessao(DB, 'tok-validacao');
  const env = { DB, TOKEN_ENC_KEY: 'segredo-local-apenas-para-teste-unitario' };
  const valida = await gerarInscricao();

  // Allowlist de provedores
  assert.equal(provedorPermitido('fcm.googleapis.com'), true);
  assert.equal(provedorPermitido('updates.push.services.mozilla.com'), true);
  assert.equal(provedorPermitido('web.push.apple.com'), true);
  assert.equal(provedorPermitido('db5p.notify.windows.com'), true);
  assert.equal(provedorPermitido('fcm.googleapis.com.evil.com'), false);
  assert.equal(provedorPermitido('evil-fcm.googleapis.com'), false);
  assert.equal(provedorPermitido('localhost'), false);
  assert.equal(provedorPermitido('127.0.0.1'), false);
  assert.equal(provedorPermitido('notify.windows.com'), false);

  const ruins = [
    { ...valida.json, endpoint: 'http://fcm.googleapis.com/fcm/send/1' },
    { ...valida.json, endpoint: 'https://evil.example/push/1' },
    { ...valida.json, endpoint: 'https://127.0.0.1/push/1' },
    { ...valida.json, endpoint: 'https://user:pass@fcm.googleapis.com/fcm/send/1' },
    { ...valida.json, endpoint: 'https://fcm.googleapis.com:8443/fcm/send/1' },
    { ...valida.json, endpoint: 'https://fcm.googleapis.com/' },
    { ...valida.json, keys: { p256dh: 'curta', auth: valida.json.keys.auth } },
    { ...valida.json, keys: { p256dh: valida.json.keys.p256dh, auth: 'curta' } },
    { ...valida.json, expirationTime: Date.now() - 1000 },
    { ...valida.json, expirationTime: 'amanha' },
  ];
  for (const body of ruins) {
    const r = await worker.fetch(reqPush('PUT', { token: sess.token, body }), env, {});
    assert.equal(r.status, 400, 'deveria rejeitar payload inválido: ' + JSON.stringify(body.endpoint || body.expirationTime));
  }

  // Corpo maior que 4 KB -> 413
  const grande = JSON.stringify({ ...valida.json, extra: 'x'.repeat(5000) });
  const r413 = await worker.fetch(reqPush('PUT', { token: sess.token, body: grande }), env, {});
  assert.equal(r413.status, 413);

  // Com TOKEN_ENC_KEY, endpoint/p256dh/auth ficam cifrados (enc1:) no banco
  const rOk = await worker.fetch(reqPush('PUT', { token: sess.token, body: valida.json }), env, {});
  assert.equal(rOk.status, 200);
  const salvo = DB.raw.prepare('SELECT endpoint, p256dh, auth FROM push_subs').get();
  assert.ok(salvo.endpoint.startsWith('enc1:'));
  assert.ok(salvo.p256dh.startsWith('enc1:'));
  assert.ok(salvo.auth.startsWith('enc1:'));
  assert.ok(!salvo.endpoint.includes('fcm.googleapis.com'));

  // Limite de MAX_SUBS aparelhos ativos (o 1º já existe; preenche até MAX_SUBS e rejeita o próximo com 429)
  for (let i = 2; i <= MAX_SUBS; i++) {
    const s = await gerarInscricao('https://fcm.googleapis.com/fcm/send/dev-' + i);
    const r = await worker.fetch(reqPush('PUT', { token: sess.token, body: s.json }), env, {});
    assert.equal(r.status, 200);
  }
  const extra = await gerarInscricao('https://fcm.googleapis.com/fcm/send/dev-extra');
  assert.equal((await worker.fetch(reqPush('PUT', { token: sess.token, body: extra.json }), env, {})).status, 429);
  // Atualizar um aparelho já cadastrado continua funcionando mesmo no limite
  assert.equal((await worker.fetch(reqPush('PUT', { token: sess.token, body: valida.json }), env, {})).status, 200);
});

/* ---------- 2b. regressão: o fetch do Workers recusa redirect:'error' (aviso nunca saía) ---------- */
test('envio usa só opções que o fetch do Workers aceita e trata redirecionamento como falha', async () => {
  const DB = makeD1();
  const vapid = await gerarVapid();
  const sess = await criarSessao(DB, 'tok-workers-fetch');
  const env = { DB, VAPID_PUBLIC_KEY: vapid.publicKey, VAPID_PRIVATE_KEY: vapid.privateKey };
  const sub = await gerarInscricao('https://fcm.googleapis.com/fcm/send/aparelho-workers');
  assert.equal((await worker.fetch(reqPush('PUT', { token: sess.token, body: sub.json }), env, {})).status, 200);
  const agora = Date.now() + 5000;
  inserirConversaERun(DB, { convId: 'conv_wk_123', title: 'x', runId: 'run_wk000000001', texto: 'x', status: 'completed', created: agora - 2000, fim: agora });
  inserirConversaERun(DB, { convId: 'conv_wk_456', title: 'x', runId: 'run_wk000000002', texto: 'x', status: 'completed', created: agora - 1500, fim: agora });

  // Igual ao runtime real: sem a flag fetch_redirect_error, redirect:'error' lança TypeError.
  const fetchWorkers = async (_url, init) => {
    if (init && init.redirect !== undefined && !['follow', 'manual'].includes(init.redirect)) {
      throw new TypeError('Invalid redirect value. Use "follow" or "manual".');
    }
    return new Response(null, { status: init.redirect === 'manual' && _url === sub.json.endpoint && fetchWorkers.redirecionar ? 302 : 201 });
  };

  const r = await cronEstela(env, { now: agora + 1000, acompanhar: async () => 0, limite: 1, fetch: fetchWorkers });
  assert.equal(r.enviadas, 1, 'aviso não saiu: ' + JSON.stringify(r));
  assert.equal(r.falhas, 0);

  // Um 3xx (o redirect não é seguido) conta como falha definitiva, sem retentativa.
  fetchWorkers.redirecionar = true;
  const r2 = await cronEstela(env, { now: agora + 2000, acompanhar: async () => 0, limite: 1, fetch: fetchWorkers });
  assert.equal(r2.enviadas, 0);
  assert.equal(r2.falhas, 1);
});

/* ---------- 3. WebPush real criptografado, privacidade e redirect: 'manual' ---------- */
test('WebPush criptografado real: payload {conversa,run,titulo,texto}, TTL 30min, subject correto, redirect:manual, e o texto só vai cifrado', async () => {
  const DB = makeD1();
  const vapid = await gerarVapid();
  const sess = await criarSessao(DB, 'tok-privacidade');
  const env = {
    DB,
    VAPID_PUBLIC_KEY: vapid.publicKey,
    VAPID_PRIVATE_KEY: vapid.privateKey,
    TOKEN_ENC_KEY: 'chave-cifra-teste-privacidade',
  };

  const sub = await gerarInscricao('https://fcm.googleapis.com/fcm/send/aparelho-privado');
  assert.equal((await worker.fetch(reqPush('PUT', { token: sess.token, body: sub.json }), env, {})).status, 200);

  const agora = Date.now() + 5000;
  const segredoDono = 'CPF-999-CONTEUDO-CONFIDENCIAL-DO-DONO';
  const tituloSecreto = 'TITULO-PRIVADO-MEDICO';
  inserirConversaERun(DB, {
    convId: 'conv_priv_123',
    title: tituloSecreto,
    runId: 'run_priv00000001',
    texto: segredoDono,
    status: 'completed',
    created: agora - 2000,
    fim: agora,
  });

  const chamadas = [];
  const logs = [];
  const origLog = console.log;
  const origErr = console.error;
  console.log = (...a) => logs.push(a.join(' '));
  console.error = (...a) => logs.push(a.join(' '));
  try {
    const r = await cronEstela(env, {
      now: agora + 1000,
      acompanhar: async () => 0,
      fetch: async (url, init) => {
        chamadas.push({ url, init });
        return new Response(null, { status: 201 });
      },
    });
    assert.equal(r.enviadas, 1);
    assert.equal(r.falhas, 0);
  } finally {
    console.log = origLog;
    console.error = origErr;
  }

  assert.equal(chamadas.length, 1);
  const { url, init } = chamadas[0];
  assert.equal(url, sub.json.endpoint);
  assert.equal(init.method, 'post');
  assert.equal(init.redirect, 'manual');
  assert.equal(init.headers.ttl, String(PUSH_TTL));
  assert.equal(init.headers['content-encoding'], 'aes128gcm');

  // VAPID RFC 8292: subject, aud e chave pública
  const jwt = decodificarJwtPayload(init.headers.authorization);
  assert.equal(jwt.key, vapid.publicKey);
  assert.equal(jwt.payload.sub, VAPID_SUBJECT);
  assert.equal(jwt.payload.aud, 'https://fcm.googleapis.com');

  // Corpo bruto está cifrado (não contém nem run_id nem texto do dono em claro)
  const bruto = new TextDecoder().decode(init.body);
  assert.ok(!bruto.includes(segredoDono));
  assert.ok(!bruto.includes(tituloSecreto));
  assert.ok(!bruto.includes('run_priv00000001'));

  // Decifra RFC 8291: o aparelho recebe a resposta da Rami já limpa, nunca o que o dono escreveu
  assert.ok(!bruto.includes('pronta'));
  const decifrado = JSON.parse(await decifrarAes128Gcm(init.body, sub));
  assert.deepEqual(decifrado, { conversa: 'conv_priv_123', run: 'run_priv00000001', titulo: tituloSecreto, texto: 'Resposta pronta.' });
  assert.ok(!JSON.stringify(decifrado).includes(segredoDono));

  // Logs não vazam conteúdo do dono, endpoint nem chaves
  const todoLog = logs.join('\n');
  assert.ok(!todoLog.includes(segredoDono));
  assert.ok(!todoLog.includes(tituloSecreto));
  assert.ok(!todoLog.includes(sub.json.endpoint));
  assert.ok(!todoLog.includes(vapid.privateKey));
});

/* ---------- 4. Não notificar histórico anterior à inscrição, nem sessões expiradas/deslogadas ---------- */
test('Ignora histórico anterior à inscrição, status não completed e sessões expiradas ou deslogadas', async () => {
  const DB = makeD1();
  const vapid = await gerarVapid();
  const t0 = Date.UTC(2026, 11, 13, 15, 20, 0);
  const env = { DB, VAPID_PUBLIC_KEY: vapid.publicKey, VAPID_PRIVATE_KEY: vapid.privateKey };

  const sAtiva = await criarSessao(DB, 'sess-ativa', t0 + 864e5);
  const sExpirada = await criarSessao(DB, 'sess-expirada', t0 - 1000);
  const sDeslogada = await criarSessao(DB, 'sess-deslogada', t0 + 864e5);

  const subAtiva = await gerarInscricao('https://fcm.googleapis.com/fcm/send/ativa');
  const subExpirada = await gerarInscricao('https://updates.push.services.mozilla.com/wpush/v2/expirada');
  const subDeslogada = await gerarInscricao('https://web.push.apple.com/Qdeslogada');

  // Insere diretamente com created controlado = t0
  for (const [sub, hash] of [[subAtiva, sAtiva.hash], [subExpirada, sExpirada.hash], [subDeslogada, sDeslogada.hash]]) {
    DB.raw.prepare(
      'INSERT INTO push_subs (id, session_hash, endpoint, p256dh, auth, expiration_time, created, updated) VALUES (?, ?, ?, ?, ?, NULL, ?, ?)'
    ).run(await sha256Hex(sub.json.endpoint), hash, sub.json.endpoint, sub.json.keys.p256dh, sub.json.keys.auth, t0, t0);
  }
  // Simula logout de sDeslogada
  DB.raw.prepare('DELETE FROM sessions WHERE hash = ?').run(sDeslogada.hash);

  // 1) Run histórico finalizado ANTES da inscrição -> ignorar
  inserirConversaERun(DB, { convId: 'conv_hist', runId: 'run_hist00000001', status: 'completed', created: t0 - 10_000, fim: t0 - 5000 });
  // 2) Run com erro / rodando -> ignorar
  inserirConversaERun(DB, { convId: 'conv_err', runId: 'run_fail00000001', status: 'failed', created: t0 + 100, fim: t0 + 200 });
  inserirConversaERun(DB, { convId: 'conv_run', runId: 'run_open00000001', status: 'running', created: t0 + 100, fim: null });
  // 3) Run iniciado antes, mas concluído DEPOIS da inscrição -> notificar apenas a sessão ativa!
  inserirConversaERun(DB, { convId: 'conv_ok', runId: 'run_done00000001', status: 'completed', created: t0 - 2000, fim: t0 + 500 });

  const destinos = [];
  const r = await processarPushPendentes(env, {
    now: t0 + 1000,
    fetch: async url => {
      destinos.push(url);
      return new Response(null, { status: 201 });
    },
  });

  assert.equal(r.enviadas, 1);
  assert.deepEqual(destinos, [subAtiva.json.endpoint]);

  // Faxina remove as duas inscrições de sessões inválidas (expirada e deslogada)
  await processarPushPendentes(env, { now: t0 + 2000, limpar: true, fetch: async () => new Response(null, { status: 201 }) });
  assert.equal(DB.raw.prepare('SELECT COUNT(*) AS n FROM push_subs').get().n, 1);
});

/* ---------- 5. Deduplicação, claim atômico concorrente, retentativa limitada, 410/404 e teto ---------- */
test('Dedup, claim atômico sob concorrência, retentativa limitada, remoção 410/404 e teto por cron', async () => {
  const DB = makeD1();
  const vapid = await gerarVapid();
  const t0 = Date.UTC(2026, 11, 13, 16, 15, 0);
  const env = { DB, VAPID_PUBLIC_KEY: vapid.publicKey, VAPID_PRIVATE_KEY: vapid.privateKey };
  const sess = await criarSessao(DB, 'sess-dedup', t0 + 864e5);

  const subOk = await gerarInscricao('https://fcm.googleapis.com/fcm/send/ok-concorrente');
  const subGone = await gerarInscricao('https://wns2-bl2p.notify.windows.com/w/?token=gone410');
  for (const sub of [subOk, subGone]) {
    DB.raw.prepare(
      'INSERT INTO push_subs (id, session_hash, endpoint, p256dh, auth, expiration_time, created, updated) VALUES (?, ?, ?, ?, ?, NULL, ?, ?)'
    ).run(await sha256Hex(sub.json.endpoint), sess.hash, sub.json.endpoint, sub.json.keys.p256dh, sub.json.keys.auth, t0 - 864e5, t0 - 864e5); // antigo: o recém-registrado tem outra regra (5b)
  }
  inserirConversaERun(DB, { convId: 'conv_d1', runId: 'run_dedup0000001', status: 'completed', created: t0, fim: t0 + 100 });

  // Concorrência: duas execuções paralelas sobre o mesmo run; subOk recebe só 1x, subGone (410) é removida
  let enviosOk = 0;
  let enviosGone = 0;
  const fetchConcorrente = async url => {
    await new Promise(res => setTimeout(res, 15));
    if (url === subGone.json.endpoint) { enviosGone++; return new Response(null, { status: 410 }); }
    enviosOk++;
    return new Response(null, { status: 201 });
  };
  const [a, b] = await Promise.all([
    processarPushPendentes(env, { now: t0 + 200, fetch: fetchConcorrente }),
    processarPushPendentes(env, { now: t0 + 200, fetch: fetchConcorrente }),
  ]);
  assert.equal(enviosOk, 1, 'claim atômico garante entrega única mesmo em concorrência');
  assert.equal(enviosGone, 1);
  assert.equal(a.enviadas + b.enviadas, 1);
  assert.equal(a.removidas + b.removidas, 1);
  assert.equal(DB.raw.prepare('SELECT COUNT(*) AS n FROM push_subs').get().n, 1, 'inscrição 410 removida');

  // Nova execução: subOk já recebeu run_dedup0000001 -> 0 envios (dedup)
  const rDup = await processarPushPendentes(env, { now: t0 + 500, fetch: async () => { enviosOk++; return new Response(null, { status: 201 }); } });
  assert.equal(rDup.enviadas, 0);
  assert.equal(enviosOk, 1);

  // Retentativa limitada: 503 falha até MAX_ATTEMPTS (3), respeitando backoff, e depois vira dead
  inserirConversaERun(DB, { convId: 'conv_ret', runId: 'run_retry0000001', status: 'completed', created: t0 + 1000, fim: t0 + 1000 });
  let tentativas = 0;
  const fail503 = async () => { tentativas++; return new Response(null, { status: 503 }); };

  await processarPushPendentes(env, { now: t0 + 1100, fetch: fail503 });
  assert.equal(tentativas, 1);
  // Antes do backoff (30 s depois) não tenta de novo
  await processarPushPendentes(env, { now: t0 + 31_100, fetch: fail503 });
  assert.equal(tentativas, 1);
  // Após 1º backoff (+60 s) -> tentativa 2
  await processarPushPendentes(env, { now: t0 + 62_000, fetch: fail503 });
  assert.equal(tentativas, 2);
  // Após 2º backoff (+180 s) -> tentativa 3 -> vira dead
  await processarPushPendentes(env, { now: t0 + 250_000, fetch: fail503 });
  assert.equal(tentativas, MAX_ATTEMPTS);
  const stDead = DB.raw.prepare("SELECT status, attempts FROM push_deliveries WHERE run_id = 'run_retry0000001'").get();
  assert.equal(stDead.status, 'dead');
  assert.equal(stDead.attempts, MAX_ATTEMPTS);
  // Nunca mais tenta depois de dead
  await processarPushPendentes(env, { now: t0 + 999_000, fetch: fail503 });
  assert.equal(tentativas, MAX_ATTEMPTS);

  // 404 também remove a inscrição e evita subrequests repetidos para o mesmo aparelho no lote
  const sub404 = await gerarInscricao('https://updates.push.services.mozilla.com/wpush/v2/notfound404');
  DB.raw.prepare(
    'INSERT INTO push_subs (id, session_hash, endpoint, p256dh, auth, expiration_time, created, updated) VALUES (?, ?, ?, ?, ?, NULL, ?, ?)'
  ).run(await sha256Hex(sub404.json.endpoint), sess.hash, sub404.json.endpoint, sub404.json.keys.p256dh, sub404.json.keys.auth, t0 + 900_000, t0 + 900_000);
  inserirConversaERun(DB, { convId: 'conv_404', runId: 'run_404a00000001', status: 'completed', created: t0 + 1_100_100, fim: t0 + 1_100_100 });
  inserirConversaERun(DB, { convId: 'conv_404', runId: 'run_404b00000002', status: 'completed', created: t0 + 1_100_200, fim: t0 + 1_100_200 });
  let hits404 = 0;
  const r404 = await processarPushPendentes(env, {
    now: t0 + 1_101_000,
    fetch: async url => {
      if (url === sub404.json.endpoint) { hits404++; return new Response(null, { status: 404 }); }
      return new Response(null, { status: 201 });
    },
  });
  assert.equal(hits404, 1, 'após 404 no 1º run, pula o 2º run do mesmo aparelho sem gastar subrequest');
  assert.equal(r404.removidas, 1);

  // Teto de MAX_PUSHES_POR_CRON (20) por execução
  const tLote = t0 + 1_500_000;
  for (let i = 0; i < MAX_PUSHES_POR_CRON + 5; i++) {
    inserirConversaERun(DB, {
      convId: 'conv_lote',
      runId: 'run_lote000000' + String(i).padStart(2, '0'),
      status: 'completed',
      created: tLote + i,
      fim: tLote + i,
    });
  }
  let hitsLote = 0;
  const rLote = await processarPushPendentes(env, {
    now: tLote + 1000,
    fetch: async () => { hitsLote++; return new Response(null, { status: 201 }); },
  });
  assert.equal(hitsLote, MAX_PUSHES_POR_CRON);
  assert.equal(rLote.enviadas, MAX_PUSHES_POR_CRON);
});

/* ---------- 5b. O Google às vezes nega o endereço que acabou de criar (visto em 28/12/2026: 410 dez segundos depois do registro) ---------- */
test('aparelho recém-registrado que o Google nega não sai da lista: a mensagem chega na nova tentativa; o antigo continua saindo', async () => {
  const DB = makeD1(), vapid = await gerarVapid(), t0 = Date.UTC(2026, 11, 28, 10, 38, 0);
  const env = { DB, VAPID_PUBLIC_KEY: vapid.publicKey, VAPID_PRIVATE_KEY: vapid.privateKey }, sess = await criarSessao(DB, 'sess-recem', t0 + 864e5);
  const por = async (nome, criado) => { const s = await gerarInscricao('https://fcm.googleapis.com/fcm/send/' + nome); DB.raw.prepare('INSERT INTO push_subs (id, session_hash, endpoint, p256dh, auth, expiration_time, created, updated) VALUES (?, ?, ?, ?, ?, NULL, ?, ?)').run(await sha256Hex(s.json.endpoint), sess.hash, s.json.endpoint, s.json.keys.p256dh, s.json.keys.auth, criado, criado); };
  const lista = () => DB.raw.prepare('SELECT endpoint FROM push_subs ORDER BY endpoint').all().map(x => x.endpoint.split('/').pop());
  await por('antigo', t0 - 864e5); await por('novo', t0);
  inserirConversaERun(DB, { convId: 'conv_recem', runId: 'run_recem0000001', status: 'completed', created: t0 + 1000, fim: t0 + 9000 });
  let nega = true; const foi = [], google = async url => { const n = url.split('/').pop(); foi.push(n); return new Response(null, { status: nega ? 410 : 201 }); };
  await processarPushPendentes(env, { now: t0 + 10_000, fetch: google });
  assert.deepEqual([foi.sort(), lista()], [['antigo', 'novo'], ['novo']]);
  // o Google passa a reconhecer o endereço: a mesma mensagem chega, uma vez só
  nega = false; foi.length = 0;
  for (const s of [12, 18, 26, 34, 42]) await processarPushPendentes(env, { now: t0 + s * 1000, fetch: google });
  assert.deepEqual(foi, ['novo']);
  // passou o começo e o Google ainda nega: aí o endereço morreu mesmo
  nega = true; inserirConversaERun(DB, { convId: 'conv_recem', runId: 'run_recem0000002', status: 'completed', created: t0 + 400_000, fim: t0 + 400_000 });
  await processarPushPendentes(env, { now: t0 + 401_000, fetch: google }); assert.deepEqual(lista(), []);
});

/* ---------- 6. Cron * * * * *: chama acompanharEstela antes e não interfere nos outros crons ---------- */
test('Cron * * * * *: executa acompanharEstela antes do push, tolera falha dele e não interfere nos crons de banco/ZZZ', async () => {
  const DB = makeD1();
  const vapid = await gerarVapid();
  const t0 = Date.UTC(2026, 11, 13, 18, 10, 0);
  const env = { DB, VAPID_PUBLIC_KEY: vapid.publicKey, VAPID_PRIVATE_KEY: vapid.privateKey };
  const sess = await criarSessao(DB, 'sess-cron', t0 + 864e5);
  const sub = await gerarInscricao('https://fcm.googleapis.com/fcm/send/cron-dev');
  DB.raw.prepare(
    'INSERT INTO push_subs (id, session_hash, endpoint, p256dh, auth, expiration_time, created, updated) VALUES (?, ?, ?, ?, ?, NULL, ?, ?)'
  ).run(await sha256Hex(sub.json.endpoint), sess.hash, sub.json.endpoint, sub.json.keys.p256dh, sub.json.keys.auth, t0, t0);

  // Run 1 ainda rodando (vai concluir durante acompanharEstela); Run 2 já finalizado via cliente
  inserirConversaERun(DB, { convId: 'conv_c1', runId: 'run_cron00000001', status: 'running', created: t0 + 100, fim: null });
  inserirConversaERun(DB, { convId: 'conv_c2', runId: 'run_cli000000002', status: 'completed', created: t0 + 200, fim: t0 + 300 });

  const ordem = [];
  const r1 = await cronEstela(env, {
    now: t0 + 1000,
    acompanhar: async () => {
      ordem.push('acompanhar');
      DB.raw.prepare("UPDATE hermes_runs SET status = 'completed', fim = ? WHERE run_id = 'run_cron00000001'").run(t0 + 500);
      return 1;
    },
    fetch: async () => {
      ordem.push('push');
      return new Response(null, { status: 201 });
    },
  });
  assert.equal(r1.acompanhadas, 1);
  assert.equal(r1.enviadas, 2);
  assert.deepEqual(ordem, ['acompanhar', 'push', 'push']);

  // Mesmo se acompanharEstela falhar (computador offline), runs já completed via cliente ainda são notificados
  inserirConversaERun(DB, { convId: 'conv_c3', runId: 'run_cli000000003', status: 'completed', created: t0 + 2000, fim: t0 + 2100 });
  const origErr = console.error;
  console.error = () => {};
  let r2;
  try {
    r2 = await cronEstela(env, {
      now: t0 + 3000,
      acompanhar: async () => { throw new Error('hermes offline'); },
      fetch: async () => new Response(null, { status: 201 }),
    });
  } finally {
    console.error = origErr;
  }
  assert.equal(r2.enviadas, 1);

  // Integração com worker.scheduled: '* * * * *' dispara push; '47 */4 * * *' (ZZZ sem config) não dispara push
  const nowReal = Date.now();
  DB.raw.prepare('UPDATE push_subs SET created = ?').run(nowReal - 10_000);
  DB.raw.prepare('UPDATE sessions SET expires = ?').run(nowReal + 864e5);
  inserirConversaERun(DB, { convId: 'conv_sched', runId: 'run_sched0000001', status: 'completed', created: nowReal - 5000, fim: nowReal - 1000 });

  let chamadasFetch = 0;
  const origFetch = globalThis.fetch;
  const origLog = console.log;
  globalThis.fetch = async url => {
    if (url === sub.json.endpoint) chamadasFetch++;
    return new Response(null, { status: 201 });
  };
  console.log = () => {};
  try {
    // Cron do ZZZ (sem credenciais ZZZ): não deve tocar nos pushes da Estela
    const pendZzz = [];
    await worker.scheduled({ cron: '47 */4 * * *' }, env, { waitUntil: p => pendZzz.push(p) });
    await Promise.all(pendZzz);
    assert.equal(chamadasFetch, 0);

    // Cron da Estela ('* * * * *'): deve entregar o push pendente
    const pendEstela = [];
    await worker.scheduled({ cron: '* * * * *' }, env, { waitUntil: p => pendEstela.push(p) });
    await Promise.all(pendEstela);
    assert.equal(chamadasFetch, 1);
  } finally {
    globalThis.fetch = origFetch;
    console.log = origLog;
  }
});

test('texto do aviso: sem markdown nem marcadores, cortado em palavra inteira, sem segredos', () => {
  assert.equal(tituloDoAviso('  Plano\nde   estudos\u0007 '), 'Plano de estudos');
  assert.equal(tituloDoAviso(null), '');
  const t = tituloDoAviso('á'.repeat(80)); assert.deepEqual([[...t].length, t.endsWith('…')], [40, true]);
  assert.equal(textoDoAviso('## Pronto\n\nO **app** saiu, veja `~/a_b_c.md` e [o site](https://x.com/a_b).\n\n- [x] um\n* dois *mesmo*\n\n[[arquivo:arq_abc123]]\n[[titulo: Avisos do app]]'),
    'Pronto\nO app saiu, veja ~/a_b_c.md e o site.\n• um\n• dois mesmo');
  assert.equal(textoDoAviso('| a | b |\n|---|---|\n| 1 | 2 |\n\n```js\nx = 2*3*4;\n```'), 'a · b\n1 · 2\nx = 2*3*4;');
  assert.equal(textoDoAviso('[[arquivo:arq_a1]]\n[[arquivo:arq_b2]]\n[[titulo: X]]'), 'Mandei 2 arquivos.');
  const l = textoDoAviso('palavra '.repeat(300)); assert.ok([...l].length <= 600 && l.endsWith('palavra…'));
  assert.ok(!textoDoAviso('a chave é sk-ant-api03-ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789').includes('ABCDEFGHIJKLMNOP'));
  assert.ok(!dadosDoPedido({ motivo: 'x', comando: 'y'.repeat(900) }).includes('y'.repeat(501)));
});

test('aviso de texto grande cabe no limite do serviço de push; resposta sem texto ainda espera, e depois sai sem ele', async () => {
  const DB = makeD1(), vapid = await gerarVapid(), sess = await criarSessao(DB, 'tok-grande');
  DB.raw.exec('DROP TRIGGER saida_padrao');
  const env = { DB, VAPID_PUBLIC_KEY: vapid.publicKey, VAPID_PRIVATE_KEY: vapid.privateKey };
  const sub = await gerarInscricao('https://fcm.googleapis.com/fcm/send/celular-do-dono');
  await worker.fetch(reqPush('PUT', { token: sess.token, body: { ...sub.json, versao: 2 } }), env, {});
  const t = Date.now() + 5000, saidas = [], fetch = async (_u, i) => { assert.ok(i.body.byteLength <= 4096, String(i.body.byteLength)); saidas.push(JSON.parse(await decifrarAes128Gcm(i.body, sub))); return new Response(null, { status: 201 }); };
  DB.raw.exec("INSERT INTO hermes_conv (id, title, created, updated) VALUES ('conversa1', 'Papo', 1, 1)");
  DB.raw.prepare("INSERT INTO hermes_runs (run_id, conv_id, created, texto, status, fim, saida) VALUES ('run_grande01', 'conversa1', 1, 'x', 'completed', ?1, ?2), ('run_tardia01', 'conversa1', 1, 'x', 'completed', ?1, NULL)").run(t, '😀"\\'.repeat(700));
  await processarPushPendentes(env, { now: t + 1000, fetch }); assert.deepEqual(saidas.map(s => s.run), ['run_grande01']);
  await processarPushPendentes(env, { now: t + 59000, fetch }); assert.equal(saidas.length, 1);
  await processarPushPendentes(env, { now: t + 61000, fetch }); assert.deepEqual([saidas[1].run, saidas[1].texto], ['run_tardia01', '']);
});

test('agente que termina ou falha não notifica por conta própria: sai a mensagem da Rami, ou a de reserva, uma vez só', async () => {
  const DB = makeD1();
  const vapid = await gerarVapid();
  const sess = await criarSessao(DB, 'tok-trabalho');
  const env = { DB, VAPID_PUBLIC_KEY: vapid.publicKey, VAPID_PRIVATE_KEY: vapid.privateKey };
  const sub = await gerarInscricao('https://fcm.googleapis.com/fcm/send/celular-do-dono');
  await worker.fetch(reqPush('PUT', { token: sess.token, body: sub.json }), env, {});
  const agora = Date.now() + 5000;
  DB.raw.prepare('INSERT INTO hermes_conv (id, title, created, updated) VALUES (?, ?, 1, 1)').run('conversa1', 'Papo com a Rami');
  const run = (id, conv, texto) => DB.raw.prepare("INSERT INTO hermes_runs (run_id, conv_id, created, texto, status, fim) VALUES (?, ?, 1, ?, 'completed', ?)").run(id, conv, texto, agora);
  const novo = (id, estado, aviso, aviso_run = null) => {
    DB.raw.prepare('INSERT INTO hermes_trabalhos (conv_id, pai, titulo, pedido, estado, run_id, criado, inicio, fim, resultado, aviso, aviso_run) VALUES (?, ?, ?, ?, ?, ?, 1, 1, ?, ?, ?, ?)')
      .run(id, 'conversa1', 'Título ' + id, 'pedido confidencial', estado, 'run_' + id.replace(/_/g, '0'), agora, 'resultado confidencial', aviso, aviso_run);
    run('run_' + id.replace(/_/g, '0'), id, 'x');
    if (aviso_run) run(aviso_run, 'conversa1', `[[app]] O agente "Título ${id}" terminou.`);
  };
  novo('trab_bom', 'pronto', 'dado', 'run_noticia01');
  novo('trab_mau', 'falhou', 'escrevendo', 'run_noticia02'); // ainda não se sabe se saiu texto
  novo('trab_velho', 'pronto', null);
  novo('trab_parado', 'parado', null);
  run('run_noticia_velha', 'conversa1', '[[app]] O agente "Antigo" terminou.'); // de antes desta versão: não toca na publicação
  run('run_rami_resposta1', 'conversa1', 'oi');
  DB.raw.prepare("INSERT INTO hermes_recados (id, conv_id, tipo, texto, em) VALUES ('fim_x', 'conversa1', 'fim', 'O agente parou.', ?1), ('ok_p1', 'conversa1', 'ok', 'Precisa do OK.', ?1)").run(agora);
  const saidas = [];
  const envio = async (_u, init) => { saidas.push({ h: new Headers(init.headers), d: JSON.parse(await decifrarAes128Gcm(init.body, sub)) }); return new Response(null, { status: 201 }); };
  await processarPushPendentes(env, { now: agora + 1000, fetch: envio });
  assert.deepEqual(saidas.map(s => s.d.run).sort(), ['rec_fim_x', 'run_noticia01', 'run_rami_resposta1']);
  for (const s of saidas) {
    assert.deepEqual([s.d.conversa, s.d.titulo, s.d.trabalho], ['conversa1', 'Papo com a Rami', undefined]);
    assert.deepEqual([s.h.get('urgency'), s.h.get('ttl')], ['high', s.d.run === 'run_rami_resposta1' ? '1800' : '86400']);
  }
  assert.ok(!JSON.stringify(saidas).includes('confidencial'));
  assert.equal((await processarPushPendentes(env, { now: agora + 61000, fetch: envio })).enviadas, 0);
});

test('ronda: resposta que termina no meio do minuto é avisada na rodada seguinte, uma vez só, e para antes do próximo cron', async () => {
  const DB = makeD1();
  const vapid = await gerarVapid();
  let agora = Date.UTC(2026, 11, 22, 21, 10, 6);
  const t0 = agora;
  const env = { DB, VAPID_PUBLIC_KEY: vapid.publicKey, VAPID_PRIVATE_KEY: vapid.privateKey };
  const sess = await criarSessao(DB, 'sess-ronda', t0 + 864e5);
  const sub = await gerarInscricao('https://fcm.googleapis.com/fcm/send/ronda-dev');
  DB.raw.prepare('INSERT INTO push_subs (id, session_hash, endpoint, p256dh, auth, expiration_time, created, updated) VALUES (?, ?, ?, ?, ?, NULL, ?, ?)')
    .run(await sha256Hex(sub.json.endpoint), sess.hash, sub.json.endpoint, sub.json.keys.p256dh, sub.json.keys.auth, t0 - 1000, t0 - 1000);
  inserirConversaERun(DB, { convId: 'conv_ronda', runId: 'run_ronda0000001', status: 'running', created: t0 - 500, fim: null });
  const saidas = [];
  let fim = 0;
  const r = await rondaEstela(env, {
    relogio: () => agora,
    esperar: async ms => { agora += ms; },
    get now() { return agora; },
    acompanhar: async () => {
      if (fim || agora - t0 < 10_000) return { verificados: fim ? 0 : 1, finalizados: 0, erros: 0 };
      fim = agora;
      DB.raw.prepare("UPDATE hermes_runs SET status = 'completed', fim = ? WHERE run_id = 'run_ronda0000001'").run(fim);
      return { verificados: 1, finalizados: 1, erros: 0 };
    },
    fetch: async () => { saidas.push(agora); return new Response(null, { status: 201 }); },
  });
  assert.equal(saidas.length, 1);
  assert.ok(saidas[0] - t0 <= 10_000 + PASSO_RONDA, 'saiu em ' + (saidas[0] - t0));
  assert.equal(r.enviadas, 1);
  assert.ok(r.rodadas > 3 && agora - t0 <= FIM_RONDA);
});

test('ronda: com o computador fora do ar para na segunda rodada, e muitas execuções abertas respeitam o teto de pedidos', async () => {
  const DB = makeD1();
  const vapid = await gerarVapid();
  const env = { DB, VAPID_PUBLIC_KEY: vapid.publicKey, VAPID_PRIVATE_KEY: vapid.privateKey };
  let agora = Date.UTC(2026, 11, 22, 21, 10, 6);
  const base = { relogio: () => agora, esperar: async ms => { agora += ms; } };
  assert.equal((await rondaEstela(env, { ...base, acompanhar: async () => ({ verificados: 0, finalizados: 0, erros: 2 }) })).rodadas, 2);
  assert.equal((await rondaEstela(env, { ...base, acompanhar: async () => ({ verificados: 10, finalizados: 0, erros: 0 }) })).rodadas, 4);
});

test('pedido de aprovação avisa o celular uma vez por pedido, na conversa de origem; em YOLO não avisa', async () => {
  const DB = makeD1(), vapid = await gerarVapid(), sess = await criarSessao(DB, 'tok-pedido');
  const env = { DB, VAPID_PUBLIC_KEY: vapid.publicKey, VAPID_PRIVATE_KEY: vapid.privateKey };
  const sub = await gerarInscricao('https://fcm.googleapis.com/fcm/send/celular-do-dono');
  await worker.fetch(reqPush('PUT', { token: sess.token, body: sub.json }), env, {});
  const agora = Date.now();
  DB.raw.exec("INSERT INTO hermes_conv (id, title, created, updated) VALUES ('conversa1', 'Papo', 1, 1)");
  DB.raw.exec("INSERT INTO hermes_trabalhos (conv_id, pai, titulo, pedido, estado, run_id, criado, inicio) VALUES ('trab_x', 'conversa1', 'Publicar', 'p', 'rodando', 'run_x', 1, 1)");
  DB.raw.prepare("INSERT INTO hermes_runs (run_id, conv_id, created, texto, status, pedido, modo) VALUES ('run_x', 'trab_x', ?, 'x', 'waiting_for_approval', 'p1', 'smart'), ('run_y', 'conversa1', ?, 'x', 'waiting_for_approval', 'p2', 'yolo')").run(agora - 9e6, agora);
  const saidas = [], fetch = async (_u, i) => { saidas.push(JSON.parse(await decifrarAes128Gcm(i.body, sub))); return new Response(null, { status: 201 }); };
  await processarPushPendentes(env, { now: agora + 1000, fetch }); await processarPushPendentes(env, { now: agora + 9000, fetch });
  assert.deepEqual(saidas, [{ conversa: 'conversa1', titulo: 'Publicar', pedido: { id: 'p1', run: 'run_x', quem: 'Publicar', motivo: '', comando: '' }, trabalho: { id: 'run_x', estado: 'aprovar' } }]);
  DB.raw.exec("UPDATE hermes_runs SET pedido = 'p3' WHERE run_id = 'run_x'");
  await processarPushPendentes(env, { now: agora + 17000, fetch });
  assert.equal(saidas.length, 2); // aparelho da versão antiga não recebe a retirada
});

test('pedido com botões: diz o que será feito; respondido, vencido ou parado em qualquer lugar, o aviso sai dos aparelhos uma vez só', async () => {
  const DB = makeD1(), vapid = await gerarVapid(), sess = await criarSessao(DB, 'tok-pedido');
  const env = { DB, VAPID_PUBLIC_KEY: vapid.publicKey, VAPID_PRIVATE_KEY: vapid.privateKey };
  const subs = await Promise.all(['celular', 'computador'].map(n => gerarInscricao('https://fcm.googleapis.com/fcm/send/' + n)));
  for (const s of subs) await worker.fetch(reqPush('PUT', { token: sess.token, body: { ...s.json, versao: 2 } }), env, {});
  const agora = Date.now(), saidas = [];
  const fetch = async (u, i) => { const h = new Headers(i.headers); saidas.push({ d: JSON.parse(await decifrarAes128Gcm(i.body, subs.find(s => s.json.endpoint === u))), t: h.get('topic'), u: h.get('urgency') }); return new Response(null, { status: 201 }); };
  DB.raw.exec("INSERT INTO hermes_conv (id, title, created, updated) VALUES ('conversa1', 'Papo', 1, 1)");
  DB.raw.prepare("INSERT INTO hermes_runs (run_id, conv_id, created, texto, status, pedido, pedido_dados, modo) VALUES ('run_x', 'conversa1', ?, 'x', 'waiting_for_approval', 'p1', ?, 'smart')").run(agora, dadosDoPedido({ motivo: 'Apagar arquivo', comando: 'rm a.txt' }));
  assert.deepEqual((await lerAvisos(env, agora, agora)).pedidos, [{ id: 'p1', run: 'run_x', quem: '', motivo: 'Apagar arquivo', comando: 'rm a.txt', conversa: 'conversa1', titulo: 'Papo' }]);
  await processarPushPendentes(env, { now: agora + 1000, fetch }); await processarPushPendentes(env, { now: agora + 9000, fetch });
  assert.equal(saidas.length, 2);
  for (const s of saidas) assert.deepEqual([s.d, s.u], [{ conversa: 'conversa1', titulo: 'Papo', pedido: { id: 'p1', run: 'run_x', quem: '', motivo: 'Apagar arquivo', comando: 'rm a.txt' } }, 'high']);
  DB.raw.exec("UPDATE hermes_runs SET pedido = NULL");
  await processarPushPendentes(env, { now: agora + 17000, fetch }); await processarPushPendentes(env, { now: agora + 25000, fetch });
  assert.deepEqual(saidas.slice(2).map(s => s.d), [{ fora: 'p1' }, { fora: 'p1' }]);
  assert.equal(new Set(saidas.map(s => s.t)).size, 1); // mesmo assunto: a retirada substitui o pedido ainda não entregue
  assert.deepEqual((await lerAvisos(env, agora, agora)).pedidos, []);
});

test('avisos para o computador: só depois de "desde", com sessão, e a notícia só depois de conferida', async () => {
  const DB = makeD1(), sess = await criarSessao(DB, 'tok-pc'), agora = Date.now();
  DB.raw.exec("INSERT INTO hermes_conv (id, title, created, updated) VALUES ('conversa1', 'Papo', 1, 1)");
  DB.raw.prepare("INSERT INTO hermes_runs (run_id, conv_id, created, texto, status, fim, saida) VALUES ('run_a', 'conversa1', 1, 'x', 'completed', ?1, 'velha'), ('run_b', 'conversa1', 1, 'x', 'completed', ?2, '**nova**'), ('run_c', 'conversa1', 1, '[[app]] O agente \"G\" terminou.', 'completed', ?2, 'ainda não')").run(agora - 9000, agora - 1000);
  const pedir = cookie => worker.fetch(new Request(ORIGIN + '/api/hermes/avisos?desde=' + (agora - 5000), { headers: cookie ? { cookie } : {} }), { DB, HERMES_URL: 'http://h', HERMES_KEY: 'k' }, {});
  assert.equal((await pedir('')).status, 401);
  const r = await (await pedir('mv_s=' + sess.token)).json();
  assert.deepEqual(r.mensagens, [{ id: 'run_b', conversa: 'conversa1', titulo: 'Papo', texto: 'nova', em: agora - 1000 }]);
});

test('aviso do próprio app: só vai para quem entende (versão 3), uma vez, e vencido não vai', async () => {
  const DB = makeD1(), vapid = await gerarVapid(), sess = await criarSessao(DB, 'tok-app');
  const env = { DB, VAPID_PUBLIC_KEY: vapid.publicKey, VAPID_PRIVATE_KEY: vapid.privateKey };
  const subs = await Promise.all(['novo', 'velho'].map(n => gerarInscricao('https://fcm.googleapis.com/fcm/send/' + n)));
  await worker.fetch(reqPush('PUT', { token: sess.token, body: { ...subs[0].json, versao: 3 } }), env, {});
  await worker.fetch(reqPush('PUT', { token: sess.token, body: { ...subs[1].json, versao: 2 } }), env, {});
  const agora = Date.now(), saidas = [];
  const fetch = async (u, i) => { saidas.push([u.split('/').pop(), JSON.parse(await decifrarAes128Gcm(i.body, subs.find(s => s.json.endpoint === u)))]); return new Response(null, { status: 201 }); };
  const por = (id, ate) => DB.raw.prepare("INSERT INTO avisos_app (id, em, titulo, texto, abrir, ate) VALUES (?, ?, 'VR', 'Neste ritmo, acaba.', 'vr', ?)").run(id, agora, ate);
  por('vr-1', agora + 3600e3); por('vr-0', agora + 500);
  for (const k of [1000, 9000, 17000]) await processarPushPendentes(env, { now: agora + k, fetch });
  assert.deepEqual(saidas, [['novo', { aviso: { id: 'vr-1', titulo: 'VR', texto: 'Neste ritmo, acaba.', abrir: 'vr' } }]]);
});
