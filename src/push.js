// Minha Vida · servidor Web Push da PWA Estela (src/push.js)
//
// Rotas (todas exigem sessão válida do dono; PUT e DELETE exigem mesma origem em api() de src/worker.js):
//   GET    /api/hermes/push   devolve { chave: env.VAPID_PUBLIC_KEY || null }
//   PUT    /api/hermes/push   salva/atualiza PushSubscription.toJSON() vinculada à sessions.hash -> { ok: true }
//   DELETE /api/hermes/push   remove inscrição por { endpoint } -> { ok: true }
//
// Cron (* * * * *):
//   1. Chama acompanharEstela(env) de ./hermes.js (quando disponível) para atualizar execuções em andamento.
//   2. Processa hermes_runs com status = 'completed' (inclusive finalizadas pelo cliente),
//      ignorando histórico anterior à inscrição e sessões expiradas/deslogadas (JOIN em sessions).
//      Agente não avisa por conta própria: o que notifica é a mensagem da Rami contando o fim dele (src/rami.js, darNoticias).
//      Se ela não conseguir escrever, vale a mensagem de reserva do servidor (hermes_recados).
//   3. Controla entregas por (run_id, sub_id) em push_deliveries com claim atômico, retentativa limitada,
//      remoção automática de inscrições inválidas (404/410) e teto de subrequests por execução.
//
// Privacidade:
//   - O texto da mensagem, o nome da conversa e o pedido de aprovação vão só dentro do payload criptografado de ponta a ponta
//     (aes128gcm / RFC 8291): o Google entrega sem conseguir ler. Limpo, cortado e sem segredos em src/avisos.js.
//     { conversa, run, titulo, texto } | { conversa, titulo, pedido: { id, run, quem, motivo, comando } } | { fora: id do pedido }
//   - Os logs registram apenas contadores/códigos genéricos, nunca textos, endpoints ou chaves.
import { buildPushPayload } from '@block65/webcrypto-web-push';
import { HttpError } from './http.js';
import * as hermes from './hermes.js';
import { conferirAvisos } from './avisos-app.js';
import { rondaNotas } from './notas.js';
import { SQL_MENSAGENS, SQL_PEDIDOS, PRAZO_SAIDA, pedidoDe, textoDoAviso, tituloDoAviso } from './avisos.js';

export const VAPID_SUBJECT = 'https://minha-vida.minha-vida-app.workers.dev';
export const PUSH_TTL = 1800; // 30 minutos em segundos
export const PUSH_TTL_NOTICIA = 86400; // celular desligado ou sem rede: a notícia de um agente ainda chega em até um dia
export const MAX_SUBS = 20;
export const MAX_PUSHES_POR_CRON = 20;
export const MAX_ATTEMPTS = 3;

const MAX_BODY = 4096;
const MAX_ENDPOINT = 2048;
const CLAIM_TTL = 90_000;          // 90 s para recuperar claim abandonado
const JANELA_PUSH = 60 * 60 * 1000; // notifica execuções concluídas na última 1 hora
const RETENCAO_ENTREGAS = 7 * 864e5;
const PUSH_TIMEOUT = 8000;
const RETRY_DELAYS = [60_000, 180_000, 600_000];
// O Google às vezes responde 410 ("inscrição expirada") para o endereço que acabou de criar. Tirar o aparelho da lista por isso o deixaria sem aviso nenhum até o dono abrir o app de novo.
const RECEM = 2 * 60_000, RETRY_RECEM = [10_000, 30_000];
const HOST_RE = /^[a-z0-9-]+(\.[a-z0-9-]+)+$/;
const MAX_CONTEUDO = 3000; // o serviço de push recusa acima de 4096 bytes já cifrados

const enc = new TextEncoder();
const SEC_HEADERS = [
  ['x-content-type-options', 'nosniff'],
  ['referrer-policy', 'same-origin'],
  ['x-frame-options', 'DENY'],
  ['strict-transport-security', 'max-age=31536000; includeSubDomains'],
];

function json(obj, status = 200) {
  const h = new Headers([['content-type', 'application/json; charset=utf-8'], ['cache-control', 'no-store'], ...SEC_HEADERS]);
  return new Response(JSON.stringify(obj), { status, headers: h });
}

async function sha256Hex(s) {
  const h = new Uint8Array(await crypto.subtle.digest('SHA-256', enc.encode(s)));
  return [...h].map(b => b.toString(16).padStart(2, '0')).join('');
}

function b64(u8) {
  let s = '';
  for (let i = 0; i < u8.length; i++) s += String.fromCharCode(u8[i]);
  return btoa(s);
}

function b64url(u8) {
  return b64(u8).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
}

function unb64(s) {
  return Uint8Array.from(atob(s), c => c.charCodeAt(0));
}

function decodificarBase64(s) {
  if (typeof s !== 'string' || !s || s.length > 200) return null;
  if (!/^[A-Za-z0-9+/_-]+={0,2}$/.test(s)) return null;
  const norm = s.replace(/-/g, '+').replace(/_/g, '/');
  const rem = norm.length % 4;
  if (rem === 1) return null;
  const padded = rem ? norm + '='.repeat(4 - rem) : norm;
  try {
    return unb64(padded);
  } catch {
    return null;
  }
}

/* ---------- proteção em repouso (AES-256-GCM com TOKEN_ENC_KEY, mesmo formato de worker.js) ---------- */
const ENC = 'enc1:';
let encKeyFor = null;
let encKeyP = null;

function tokenKey(env) {
  if (!env || !env.TOKEN_ENC_KEY) return null;
  if (encKeyFor !== env.TOKEN_ENC_KEY) {
    encKeyFor = env.TOKEN_ENC_KEY;
    encKeyP = crypto.subtle.digest('SHA-256', enc.encode(env.TOKEN_ENC_KEY))
      .then(raw => crypto.subtle.importKey('raw', raw, 'AES-GCM', false, ['encrypt', 'decrypt']));
  }
  return encKeyP;
}

async function selar(env, v) {
  if (v == null || v === '') return v ?? null;
  const k = await tokenKey(env);
  if (!k) return v;
  const iv = crypto.getRandomValues(new Uint8Array(12));
  const ct = new Uint8Array(await crypto.subtle.encrypt({ name: 'AES-GCM', iv }, k, enc.encode(String(v))));
  return ENC + b64(iv) + ':' + b64(ct);
}

async function abrir(env, v) {
  if (typeof v !== 'string' || !v.startsWith(ENC)) return v;
  const k = await tokenKey(env);
  if (!k) return null;
  const parts = v.slice(ENC.length).split(':');
  if (parts.length !== 2) return null;
  try {
    return new TextDecoder().decode(await crypto.subtle.decrypt({ name: 'AES-GCM', iv: unb64(parts[0]) }, k, unb64(parts[1])));
  } catch {
    return null;
  }
}

/* ---------- validação de provedores e inscrições ---------- */
export function provedorPermitido(hostname) {
  const h = String(hostname || '').toLowerCase();
  if (!h || h.length > 253 || !HOST_RE.test(h)) return false;
  if (h === 'fcm.googleapis.com') return true;
  if (h === 'updates.push.services.mozilla.com' || h.endsWith('.push.services.mozilla.com')) return true;
  if (h === 'web.push.apple.com' || h.endsWith('.push.apple.com')) return true;
  if (h.endsWith('.notify.windows.com')) return true;
  return false;
}

export function validarEndpoint(raw, { exigirProvedor = true } = {}) {
  if (typeof raw !== 'string') throw new HttpError(400, 'bad_request', 'Endpoint de push inválido.');
  const s = raw.trim();
  if (!s || s.length > MAX_ENDPOINT || /[\u0000-\u0020\u007f]/.test(s)) {
    throw new HttpError(400, 'bad_request', 'Endpoint de push inválido.');
  }
  let u;
  try {
    u = new URL(s);
  } catch {
    throw new HttpError(400, 'bad_request', 'Endpoint de push inválido.');
  }
  if (u.protocol !== 'https:' || u.username || u.password || u.port) {
    throw new HttpError(400, 'bad_request', 'O endpoint de push precisa usar HTTPS padrão.');
  }
  if (!u.pathname || u.pathname === '/') {
    throw new HttpError(400, 'bad_request', 'Endpoint de push incompleto.');
  }
  if (exigirProvedor && !provedorPermitido(u.hostname)) {
    throw new HttpError(400, 'bad_request', 'Provedor de push não permitido.');
  }
  return u.href;
}

async function lerJson(req, max = MAX_BODY) {
  const cl = Number(req.headers.get('content-length'));
  if (Number.isFinite(cl) && cl > max) throw new HttpError(413, 'too_large', 'Dados grandes demais.');
  const text = await req.text();
  if (enc.encode(text).byteLength > max) throw new HttpError(413, 'too_large', 'Dados grandes demais.');
  if (!text.trim()) throw new HttpError(400, 'bad_request', 'Dados ausentes.');
  let obj;
  try {
    obj = JSON.parse(text);
  } catch {
    throw new HttpError(400, 'bad_request', 'JSON inválido.');
  }
  if (!obj || typeof obj !== 'object' || Array.isArray(obj)) {
    throw new HttpError(400, 'bad_request', 'Dados inválidos.');
  }
  return obj;
}

async function validarInscricao(body, now) {
  const endpoint = validarEndpoint(body.endpoint, { exigirProvedor: true });
  const keys = body.keys;
  if (!keys || typeof keys !== 'object' || Array.isArray(keys)) {
    throw new HttpError(400, 'bad_request', 'Chaves de push ausentes.');
  }
  const p256dhBytes = decodificarBase64(keys.p256dh);
  if (!p256dhBytes || p256dhBytes.byteLength !== 65 || p256dhBytes[0] !== 0x04) {
    throw new HttpError(400, 'bad_request', 'Chave p256dh inválida.');
  }
  try {
    await crypto.subtle.importKey('raw', p256dhBytes, { name: 'ECDH', namedCurve: 'P-256' }, false, []);
  } catch {
    throw new HttpError(400, 'bad_request', 'Chave p256dh inválida.');
  }
  const authBytes = decodificarBase64(keys.auth);
  if (!authBytes || authBytes.byteLength !== 16) {
    throw new HttpError(400, 'bad_request', 'Chave auth inválida.');
  }
  let expirationTime = null;
  if (body.expirationTime !== undefined && body.expirationTime !== null) {
    if (typeof body.expirationTime !== 'number' || !Number.isFinite(body.expirationTime)) {
      throw new HttpError(400, 'bad_request', 'Expiração da inscrição inválida.');
    }
    const exp = Math.floor(body.expirationTime);
    if (exp <= now || exp > now + 10 * 365 * 864e5) {
      throw new HttpError(400, 'bad_request', 'Expiração da inscrição inválida.');
    }
    expirationTime = exp;
  }
  return {
    endpoint,
    p256dh: b64url(p256dhBytes),
    auth: b64url(authBytes),
    expirationTime,
  };
}

export function pushConfigured(env) {
  return !!(
    env
    && typeof env.VAPID_PUBLIC_KEY === 'string' && env.VAPID_PUBLIC_KEY.trim()
    && typeof env.VAPID_PRIVATE_KEY === 'string' && env.VAPID_PRIVATE_KEY.trim()
  );
}

/* ---------- rotas HTTP (/api/hermes/push) ---------- */
export async function pushRoute(req, env, _url, sessHash) {
  const m = req.method;

  if (m === 'GET') {
    const chave = typeof env.VAPID_PUBLIC_KEY === 'string' && env.VAPID_PUBLIC_KEY.trim()
      ? env.VAPID_PUBLIC_KEY.trim()
      : null;
    return json({ chave });
  }

  if (m === 'PUT') {
    if (!sessHash || typeof sessHash !== 'string') {
      throw new HttpError(401, 'unauthorized', 'Entre de novo na sua conta.');
    }
    const now = Date.now();
    const body = await lerJson(req);
    const sub = await validarInscricao(body, now);
    const id = await sha256Hex(sub.endpoint);

    const existe = await env.DB.prepare('SELECT 1 FROM push_subs WHERE id = ?').bind(id).first();
    if (!existe) {
      await env.DB.prepare(
        `DELETE FROM push_subs
         WHERE session_hash NOT IN (SELECT hash FROM sessions WHERE expires > ?)
            OR (expiration_time IS NOT NULL AND expiration_time <= ?)`
      ).bind(now, now).run();
      const tot = await env.DB.prepare('SELECT COUNT(*) AS n FROM push_subs').first();
      if (((tot && tot.n) || 0) >= MAX_SUBS) {
        throw new HttpError(429, 'too_many_subscriptions', 'Limite de aparelhos com notificação atingido.');
      }
    }

    const epEnc = await selar(env, sub.endpoint);
    const p256Enc = await selar(env, sub.p256dh);
    const authEnc = await selar(env, sub.auth);

    await env.DB.prepare(
      `INSERT INTO push_subs (id, session_hash, endpoint, p256dh, auth, expiration_time, created, updated, versao)
       VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
       ON CONFLICT(id) DO UPDATE SET
         session_hash = excluded.session_hash,
         endpoint = excluded.endpoint,
         p256dh = excluded.p256dh,
         auth = excluded.auth,
         expiration_time = excluded.expiration_time,
         created = CASE WHEN push_subs.session_hash = excluded.session_hash THEN push_subs.created ELSE excluded.created END,
         updated = excluded.updated,
         versao = excluded.versao`
    ).bind(id, sessHash, epEnc, p256Enc, authEnc, sub.expirationTime, now, now, [2, 3].includes(body.versao) ? body.versao : 1).run();

    return json({ ok: true });
  }

  if (m === 'DELETE') {
    if (!sessHash || typeof sessHash !== 'string') {
      throw new HttpError(401, 'unauthorized', 'Entre de novo na sua conta.');
    }
    const body = await lerJson(req);
    const endpoint = validarEndpoint(body.endpoint, { exigirProvedor: false });
    const id = await sha256Hex(endpoint);
    const remocao = await env.DB.prepare('DELETE FROM push_subs WHERE id = ? AND session_hash = ?').bind(id, sessHash).run();
    if (remocao.meta?.changes) await env.DB.prepare('DELETE FROM push_deliveries WHERE sub_id = ? AND NOT EXISTS (SELECT 1 FROM push_subs WHERE id = ?)').bind(id, id).run();
    return json({ ok: true });
  }

  throw new HttpError(405, 'method_not_allowed', 'Método não permitido.');
}

/* ---------- controle de entregas e envio Web Push ---------- */
async function limparAntigos(db, now) {
  await db.prepare(
    `DELETE FROM push_subs
     WHERE session_hash NOT IN (SELECT hash FROM sessions WHERE expires > ?)
        OR (expiration_time IS NOT NULL AND expiration_time <= ?)`
  ).bind(now, now).run();
  await db.prepare(
    `DELETE FROM push_deliveries
     WHERE updated < ?
        OR sub_id NOT IN (SELECT id FROM push_subs)`
  ).bind(now - RETENCAO_ENTREGAS).run();
  await db.prepare('DELETE FROM avisos_app WHERE em < ?').bind(now - 60 * 864e5).run(); // mais que um ciclo do VR: não avisa de novo
}

async function claimEntrega(db, runId, subId, now) {
  const ins = await db.prepare(
    `INSERT INTO push_deliveries (run_id, sub_id, status, attempts, claimed_at, next_try, updated)
     SELECT ?, ?, 'claiming', 1, ?, 0, ? WHERE EXISTS (SELECT 1 FROM push_subs WHERE id = ?)
     ON CONFLICT(run_id, sub_id) DO NOTHING`
  ).bind(runId, subId, now, now, subId).run(); // o aparelho pode ter saído da lista desde que ela foi lida
  if (ins.meta && ins.meta.changes > 0) return { claimed: true, attempt: 1 };

  const upd = await db.prepare(
    `UPDATE push_deliveries
     SET status = 'claiming', attempts = attempts + 1, claimed_at = ?, updated = ?
     WHERE run_id = ? AND sub_id = ? AND attempts < ?
       AND ((status = 'retry' AND next_try <= ?) OR (status = 'claiming' AND claimed_at < ?))
     RETURNING attempts`
  ).bind(now, now, runId, subId, MAX_ATTEMPTS, now, now - CLAIM_TTL).first();
  if (upd && upd.attempts) return { claimed: true, attempt: Number(upd.attempts) };
  return { claimed: false, attempt: 0 };
}

async function marcarFalhaRetentavel(db, runId, subId, now, nextTry, lastStatus) {
  await db.prepare(
    `UPDATE push_deliveries
     SET status = CASE WHEN attempts >= ? THEN 'dead' ELSE 'retry' END,
         next_try = CASE WHEN attempts >= ? THEN 0 ELSE ? END,
         last_status = ?,
         updated = ?
     WHERE run_id = ? AND sub_id = ? AND status = 'claiming' AND claimed_at = ?`
  ).bind(MAX_ATTEMPTS, MAX_ATTEMPTS, nextTry, lastStatus, now, runId, subId, now).run();
}

async function marcarMorta(db, runId, subId, now, lastStatus) {
  await db.prepare(
    `UPDATE push_deliveries
     SET status = 'dead', next_try = 0, last_status = ?, updated = ?
     WHERE run_id = ? AND sub_id = ? AND status = 'claiming' AND claimed_at = ?`
  ).bind(lastStatus, now, runId, subId, now).run();
}

function retryAfterMs(resp, attempt) {
  const raw = resp && resp.headers && resp.headers.get('retry-after');
  if (raw && /^\d+$/.test(raw.trim())) {
    const sec = Number(raw.trim());
    if (Number.isFinite(sec) && sec > 0) return Math.min(600_000, Math.max(60_000, sec * 1000));
  }
  return RETRY_DELAYS[Math.min(Math.max(0, attempt - 1), RETRY_DELAYS.length - 1)];
}

/** O que vai cifrado para o aparelho. "topic" faz a retirada de um pedido tomar o lugar do pedido que ainda não chegou. */
async function conteudo(item) {
  if (item.doapp) return { aviso: { id: item.doapp, titulo: item.titulo, texto: item.texto, abrir: item.abrir } }; // sem "conversa": quem não entende não mostra nada
  if (item.fora) return { fora: item.fora }; // sem "conversa": quem não entende isto não mostra nada
  const titulo = tituloDoAviso(item.titulo);
  if (item.pedido) {
    const pedido = pedidoDe({ ...item, run_id: item.run });
    // versão 1 do aparelho: sem botões, só "Precisa do seu OK"
    return caber({ conversa: item.conv_id, titulo: item.versao >= 2 ? titulo : pedido.quem || titulo, pedido, ...(item.versao >= 2 ? {} : { trabalho: { id: item.run, estado: 'aprovar' } }) }, d => { d.pedido.comando = menor(d.pedido.comando); });
  }
  return caber({ conversa: item.conv_id, run: item.run, titulo, texto: textoDoAviso(item.saida) }, d => { d.texto = menor(d.texto); });
}
const menor = t => { const l = [...String(t || '')]; return l.slice(0, Math.floor(l.length * .8)).join('').trimEnd() + '…'; };
function caber(d, encolher) {
  for (let i = 0; i < 20 && enc.encode(JSON.stringify(d)).byteLength > MAX_CONTEUDO; i++) encolher(d);
  return d;
}

export async function processarPushPendentes(env, opts = {}) {
  const res = { enviadas: 0, falhas: 0, removidas: 0, puladas: 0 };
  if (!env || !env.DB || !pushConfigured(env)) return res;

  const now = typeof opts.now === 'number' ? opts.now : Date.now();
  const fetchFn = opts.fetch || globalThis.fetch;
  const limite = Math.min(MAX_PUSHES_POR_CRON, Math.max(1, Number(opts.limite) || MAX_PUSHES_POR_CRON));
  const janelaDesde = now - JANELA_PUSH;
  const claimExpiradoAntes = now - CLAIM_TTL;

  if (opts.limpar || new Date(now).getUTCMinutes() === 0) {
    await limparAntigos(env.DB, now);
  }

  // aparelho com sessão viva, e entrega ainda não feita (ou que pode ser tentada de novo)
  const APARELHO = 'p.id AS sub_id, p.created AS sub_criado, p.endpoint, p.p256dh, p.auth, p.expiration_time, p.versao';
  const PARA = 'INNER JOIN sessions s ON s.hash = p.session_hash AND s.expires > ?1';
  const FALTA = `(p.expiration_time IS NULL OR p.expiration_time > ?1)
       AND (d.run_id IS NULL OR (d.status = 'retry' AND d.attempts < ?2 AND d.next_try <= ?1) OR (d.status = 'claiming' AND d.claimed_at < ?3 AND d.attempts < ?2))`;
  const base = [now, MAX_ATTEMPTS, claimExpiradoAntes];
  const ler = async (sql, ...mais) => (await env.DB.prepare(sql).bind(...base, ...mais).all()).results || [];

  const mensagens = await ler(
    `SELECT r.run_id AS chave, r.*, c.title AS titulo, ${APARELHO}
     FROM (${SQL_MENSAGENS}) r
     LEFT JOIN hermes_conv c ON c.id = r.conv_id
     INNER JOIN push_subs p ON COALESCE(r.fim, r.created) >= p.created
     ${PARA}
     LEFT JOIN push_deliveries d ON d.run_id = r.run_id AND d.sub_id = p.id
     WHERE COALESCE(r.fim, r.created) >= ?4 AND (r.saida IS NOT NULL OR r.fim < ?5) AND ${FALTA}
     ORDER BY COALESCE(r.fim, r.created) ASC, p.updated DESC LIMIT ?6`, janelaDesde, now - PRAZO_SAIDA, limite);
  // um aviso por pedido, na conversa de origem
  const pedidos = await ler(
    `SELECT 'ok_' || r.pedido AS chave, r.*, c.title AS titulo, ${APARELHO}
     FROM (${SQL_PEDIDOS}) r
     LEFT JOIN hermes_conv c ON c.id = r.conv_id
     CROSS JOIN push_subs p
     ${PARA}
     LEFT JOIN push_deliveries d ON d.run_id = 'ok_' || r.pedido AND d.sub_id = p.id
     WHERE ${FALTA} ORDER BY r.created LIMIT ?4`, limite);
  // pedido que já não está aberto (respondido em outro lugar, vencido, agente parado): o aviso sai de onde apareceu
  const fora = await ler(
    `SELECT 'fora_' || substr(o.run_id, 4) AS chave, substr(o.run_id, 4) AS fora, ${APARELHO}
     FROM push_deliveries o
     INNER JOIN push_subs p ON p.id = o.sub_id AND p.versao >= 2
     ${PARA}
     LEFT JOIN push_deliveries d ON d.run_id = 'fora_' || substr(o.run_id, 4) AND d.sub_id = p.id
     WHERE o.run_id LIKE 'ok\\_%' ESCAPE '\\' AND o.status = 'sent' AND o.updated > ?4
       AND substr(o.run_id, 4) NOT IN (SELECT pedido FROM (${SQL_PEDIDOS})) AND ${FALTA}
     LIMIT ?5`, now - 864e5, limite);

  // avisos do próprio app (src/avisos-app.js): só o app novo entende
  const doApp = await ler(
    `SELECT 'app_' || a.id AS chave, a.id AS doapp, a.titulo, a.texto, a.abrir, ${APARELHO}
     FROM avisos_app a
     INNER JOIN push_subs p ON p.versao >= 3 AND p.created <= a.em
     ${PARA}
     LEFT JOIN push_deliveries d ON d.run_id = 'app_' || a.id AND d.sub_id = p.id
     WHERE a.ate > ?1 AND ${FALTA} ORDER BY a.em LIMIT ?4`, limite);

  const itens = [...pedidos, ...fora, ...doApp, ...mensagens].slice(0, limite).map(i => ({ ...i, run_id: i.chave, run: i.run_id }));
  if (!itens.length) return res;

  const vapid = {
    subject: VAPID_SUBJECT,
    publicKey: env.VAPID_PUBLIC_KEY.trim(),
    privateKey: env.VAPID_PRIVATE_KEY.trim(),
  };
  const removidosAgora = new Set();

  for (const item of itens) {
    if (removidosAgora.has(item.sub_id)) {
      res.puladas++;
      continue;
    }

    const claim = await claimEntrega(env.DB, item.run_id, item.sub_id, now);
    if (!claim.claimed) {
      res.puladas++;
      continue;
    }

    const endpoint = await abrir(env, item.endpoint);
    const p256dh = await abrir(env, item.p256dh);
    const auth = await abrir(env, item.auth);
    let epSeguro = null;
    try {
      if (endpoint && p256dh && auth) epSeguro = validarEndpoint(endpoint, { exigirProvedor: true });
    } catch {
      epSeguro = null;
    }
    if (!epSeguro) {
      await marcarMorta(env.DB, item.run_id, item.sub_id, now, 0);
      res.falhas++;
      continue;
    }

    let payload;
    try {
      payload = await buildPushPayload(
        {
          data: await conteudo(item),
          // urgência alta: com a normal, o Android em repouso segura o aviso até a próxima janela de manutenção
          options: { ttl: item.noticia || item.pedido || item.fora || item.doapp ? PUSH_TTL_NOTICIA : PUSH_TTL, urgency: 'high', ...(item.pedido || item.fora ? { topic: (await sha256Hex(item.pedido || item.fora)).slice(0, 32) } : {}) },
        },
        {
          endpoint: epSeguro,
          expirationTime: item.expiration_time ?? null,
          keys: { p256dh, auth },
        },
        vapid,
      );
    } catch {
      await marcarMorta(env.DB, item.run_id, item.sub_id, now, 0);
      res.falhas++;
      continue;
    }

    let resp = null;
    try {
      // O fetch do Workers só aceita 'follow' e 'manual' (redirect:'error' lança TypeError sem uma flag de
      // compatibilidade, e o aviso nunca saía). Com 'manual' um 3xx volta como resposta e cai em marcarMorta.
      resp = await fetchFn(epSeguro, {
        ...payload,
        redirect: 'manual',
        signal: AbortSignal.timeout(PUSH_TIMEOUT),
      });
    } catch {
      const espera = RETRY_DELAYS[Math.min(Math.max(0, claim.attempt - 1), RETRY_DELAYS.length - 1)];
      await marcarFalhaRetentavel(env.DB, item.run_id, item.sub_id, now, now + espera, 0);
      res.falhas++;
      continue;
    }

    if (resp && resp.body && typeof resp.body.cancel === 'function') {
      await resp.body.cancel().catch(() => {});
    }

    const st = resp ? Number(resp.status) : 0;
    if (st >= 200 && st < 300) {
      await env.DB.prepare(
        `UPDATE push_deliveries
         SET status = 'sent', next_try = 0, last_status = ?, updated = ?
         WHERE run_id = ? AND sub_id = ? AND status = 'claiming' AND claimed_at = ?`
      ).bind(st, now, item.run_id, item.sub_id, now).run();
      res.enviadas++;
    } else if ((st === 404 || st === 410) && now - item.sub_criado < RECEM) {
      await marcarFalhaRetentavel(env.DB, item.run_id, item.sub_id, now, now + RETRY_RECEM[Math.min(claim.attempt, RETRY_RECEM.length) - 1], st);
      res.falhas++;
    } else if (st === 404 || st === 410) {
      removidosAgora.add(item.sub_id);
      await env.DB.prepare('DELETE FROM push_subs WHERE id = ?').bind(item.sub_id).run();
      await env.DB.prepare('DELETE FROM push_deliveries WHERE sub_id = ?').bind(item.sub_id).run();
      res.removidas++;
    } else if (st === 408 || st === 429 || st >= 500 || st === 0) {
      const espera = retryAfterMs(resp, claim.attempt);
      await marcarFalhaRetentavel(env.DB, item.run_id, item.sub_id, now, now + espera, st);
      res.falhas++;
    } else {
      await marcarMorta(env.DB, item.run_id, item.sub_id, now, st);
      res.falhas++;
    }
  }

  return res;
}

/* ---------- cron da Estela (* * * * *) ---------- */
export async function cronEstela(env, opts = {}) {
  const acompanhar = opts.acompanhar !== undefined ? opts.acompanhar : hermes.acompanharEstela;
  let acompanhadas = null;
  if (typeof acompanhar === 'function') {
    try {
      const r = await acompanhar(env);
      acompanhadas = typeof r === 'number' ? r : (r && typeof r.concluidas === 'number' ? r.concluidas : (r ? 1 : 0));
    } catch (e) {
      console.error('estela (acompanhar)', e && (e.code || e.name) || 'erro');
    }
  }
  if (hermes.hermesConfigured(env)) try { await hermes.tocarFila(env); } catch (e) { console.error('trabalhos (fila)', e && (e.code || e.name) || 'erro'); }
  await conferirAvisos(env, opts.now);
  await rondaNotas(env, opts.now).catch(e => console.error('notas (ronda)', e && (e.code || e.name) || 'erro'));
  const push = await processarPushPendentes(env, opts);
  return { acompanhadas, ...push };
}

// O cron só dispara uma vez por minuto, e o aviso saía até 1 minuto depois da resposta. Cada disparo fica de ronda e
// confere de novo a cada PASSO_RONDA, até pouco antes do próximo. Rodada sem novidade custa 2 consultas e 1 pedido por
// execução aberta; o teto de pedidos mantém a ronda dentro do limite de subpedidos do Workers.
export const PASSO_RONDA = 8000;
export const FIM_RONDA = 50_000;
const MAX_PEDIDOS_RONDA = 24;
export async function rondaEstela(env, opts = {}) {
  const relogio = opts.relogio || Date.now;
  const esperar = opts.esperar || (ms => new Promise(r => setTimeout(r, ms)));
  const acompanhar = opts.acompanhar || hermes.acompanharEstela;
  const inicio = relogio();
  const total = await cronEstela(env, opts);
  let rodadas = 1, pedidos = 0;
  if (!opts.acompanhar && !hermes.hermesConfigured(env)) return { ...total, rodadas }; // sem Hermes nada termina no meio do minuto
  while (relogio() - inicio + PASSO_RONDA <= FIM_RONDA && pedidos < MAX_PEDIDOS_RONDA) {
    await esperar(PASSO_RONDA);
    rodadas++;
    try {
      const r = await acompanhar(env);
      pedidos += (r && r.verificados || 0) + (r && r.erros || 0);
      // terminou alguma, ou a notícia de um agente ainda não saiu: a rodada completa também fecha o trabalho e puxa o próximo da fila
      const p = r && (r.finalizados || (!opts.acompanhar && await hermes.noticiasAbertas(env))) ? await cronEstela(env, { ...opts, acompanhar: null }) : await processarPushPendentes(env, opts);
      for (const k of ['enviadas', 'falhas', 'removidas', 'puladas']) total[k] += p[k];
      if (r && r.erros && !r.verificados) break; // computador fora do ar: fica para o próximo minuto
    } catch (e) {
      console.error('estela (ronda)', e && (e.code || e.name) || 'erro');
      break;
    }
  }
  return { ...total, rodadas };
}
