// Minha Vida · servidor (Cloudflare Worker)
// Serve o app (pasta public/) e uma API pequena:
//   /auth/*            login com Google (a primeira conta que entra vira a dona do app; outras são recusadas;
//                      com o segredo OWNER_EMAIL, só esse e-mail pode virar dono). Sair é POST (/auth/logout, /auth/logout-all)
//   /api/me            quem está logado e o que está conectado
//   /api/docs[/:mod]   seus dados (tarefas, notas, finanças...) no banco D1
//   /api/tool/gcal/*   Google Agenda da 1.7.0 e da web (só a principal)
//   /api/agenda/*      Agenda do app novo: várias agendas, repetição, aviso (src/agenda.js)
//   /api/notas/*       imagem dentro da nota e a proposta da Rami (src/notas.js)
//   /api/bank/sync     Open Finance pela Pluggy (somente leitura): busca, categoriza e grava no D1
//   /api/rates         CDI, Selic, IPCA e projeções do mercado (Banco Central), para a previsão dos investimentos
//   /api/local/*       chat simples com um modelo no Ollama do computador (src/local.js)
//   /api/hermes/*      conversa com o Hermes, o agente no computador do dono (src/hermes.js)
//   /api/controle/*    ajustes do Hermes e do app: ver, mudar, histórico, pausa e reinício (src/controle)
//   /api/agente/*      o computador do dono manda dados ao servidor (segredo AGENT_TOKEN), ex.: uso dos planos de IA
//   /hooks/pluggy/...  aviso da Pluggy de que tem dado novo (o endereço tem um segredo)
// E sozinho, a cada 4 horas (cron), sincroniza o banco.
import { ditadoRoute } from './ditado.js';
import { vozRoute } from './voz.js';
import { HttpError } from './http.js';
import { pcfg, syncBank, rates } from './bank.js';
import { zzzConfigured, syncZzz, importZzzGacha, syncZzzChronicleGacha, refreshZzzNote } from './zzz.js';
import { SERVER_MODS } from './shared/mods.ts';
import { isSplitMod, putDoc, readDocsDelta } from './store.js';
import { hermesRoute, agenteRoute, hermesConfigured } from './hermes.js';
import { localRoute } from './local.js';
import { agenda } from './agenda.js';
import { notasRoute } from './notas.js';
import { pushRoute, rondaEstela, processarPushPendentes } from './push.js';
import { controleRoute, lerSaude } from './controle/rotas.js';
import { rondaControle } from './controle/nucleo.js';

// Gatilho de cron só do ZZZ (wrangler.jsonc): roda numa execução separada da do banco, com orçamento próprio de subrequests
const ZZZ_CRON = '47 */4 * * *';
// Gatilho de cron só da Estela (acompanhar execuções + enviar Web Push)
const ESTELA_CRON = '* * * * *';

// calendar.events lê e muda os compromissos de todas as agendas; calendarlist.readonly só diz quais agendas existem (nome e cor)
const SCOPES = 'openid email profile https://www.googleapis.com/auth/calendar.events https://www.googleapis.com/auth/calendar.calendarlist.readonly';
const TZ = 'America/Sao_Paulo';
const MODS = SERVER_MODS;
const SESSION_DAYS = 180;
const APP_ENTRAR = 'app.minhavida:/entrar'; // endereço que abre o app Android depois do login
const APPS_ENTRAR = new Map([['novo', 'app.minhavida.novo:/entrar']]); // o app novo, instalado ao lado: diz quem é em ?app=
const DESAFIO = /^[A-Za-z0-9_-]{43}$/;     // SHA-256 em base64url
const PORTA_APP = /^(?:10[2-9]\d|1[1-9]\d\d|[2-9]\d{3}|[1-5]\d{4}|6[0-4]\d{3})$/; // app de computador: a volta é em 127.0.0.1:<porta> (RFC 8252)
const EXT_TIMEOUT = 15000; // nenhuma chamada a serviço externo segura a execução mais que isso
const DAY = 864e5;

export default {
  async fetch(req, env, ctx) {
    const url = new URL(req.url);
    try {
      if (url.pathname.startsWith('/auth/')) return await auth(req, env, url);
      if (url.pathname.startsWith('/api/')) return await api(req, env, url, ctx);
      if (url.pathname.startsWith('/hooks/')) return await hook(req, env, url, ctx);
      return env.ASSETS.fetch(req);
    } catch (e) {
      if (e instanceof HttpError) return json({ error: { code: e.code, message: e.message, ...e.extra } }, e.status);
      console.error('erro', e && e.stack || e);
      return json({ error: { code: 'server_error', message: 'Erro no servidor. Tente de novo.' } }, 500);
    }
  },
  async scheduled(event, env, ctx) {
    if (event.cron === ESTELA_CRON) {
      ctx.waitUntil(rondaEstela(env).then(r => console.log('estela (agendado)', JSON.stringify(r)), e => console.error('estela (agendado)', e && (e.code || e.name) || 'erro')));
      ctx.waitUntil(rondaControle(env, () => lerSaude(env)).catch(e => console.error('controle (agendado)', e && (e.code || e.name) || 'erro')));
      return;
    }
    if (event.cron === ZZZ_CRON) {
      if (zzzConfigured(env)) ctx.waitUntil(syncZzz(env, { reason: 'cron' }).then(r => console.log('zzz (agendado)', JSON.stringify(r)), e => console.error('zzz (agendado)', e.message)));
      return;
    }
    ctx.waitUntil(syncBank(env, { reason: 'cron' }).then(r => console.log('banco (agendado)', JSON.stringify({ ...r, added: r.added?.length || 0 })), e => console.error('banco (agendado)', e.message)));
  },
};

/* ---------- aviso da Pluggy ---------- */
async function hook(req, env, url, ctx) {
  const m = url.pathname.match(/^\/hooks\/pluggy\/([A-Za-z0-9_-]{20,200})$/);
  const a = enc.encode(m ? m[1] : ''), b = enc.encode(env.HOOK_SECRET || '');
  if (!m || req.method !== 'POST' || !env.HOOK_SECRET || a.byteLength !== b.byteLength || !crypto.subtle.timingSafeEqual(a, b)) throw new HttpError(404, 'not_found', 'Página não encontrada.');
  if (Number(req.headers.get('content-length')) > 64 * 1024) throw new HttpError(413, 'too_large', 'Aviso grande demais.');
  const ev = await req.json().catch(() => ({})) || {};
  let items = [];
  try { items = pcfg(env).items; } catch { /* banco não configurado */ }
  if (ev.itemId && items.includes(ev.itemId)) {
    ctx.waitUntil(syncBank(env, { reason: 'webhook:' + str(ev.event, 40) }).then(r => console.log('banco (aviso)', ev.event, JSON.stringify({ ...r, added: r.added?.length || 0 })), e => console.error('banco (aviso)', e.message)));
  }
  return json({ ok: true });
}

/* ---------- helpers ---------- */
const enc = new TextEncoder();
const b64url = bytes => btoa(String.fromCharCode(...bytes)).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
const rand = n => b64url(crypto.getRandomValues(new Uint8Array(n)));
async function sha(s) { const h = new Uint8Array(await crypto.subtle.digest('SHA-256', enc.encode(s))); return [...h].map(b => b.toString(16).padStart(2, '0')).join(''); }
const SEC_HEADERS = [['x-content-type-options', 'nosniff'], ['referrer-policy', 'same-origin'], ['x-frame-options', 'DENY'], ['strict-transport-security', 'max-age=31536000; includeSubDomains']];
function json(obj, status = 200, headers = []) {
  const h = new Headers([['content-type', 'application/json; charset=utf-8'], ['cache-control', 'no-store'], ...SEC_HEADERS, ...headers]);
  return new Response(JSON.stringify(obj), { status, headers: h });
}
function cookies(req) {
  const out = {};
  for (const part of (req.headers.get('cookie') || '').split(';')) {
    const i = part.indexOf('=');
    if (i <= 0) continue;
    try { out[part.slice(0, i).trim()] = decodeURIComponent(part.slice(i + 1).trim()); } catch { /* cookie malformado (de outra ferramenta no domínio): ignora só ele */ }
  }
  return out;
}
const cookie = (name, value, maxAge, path = '/') => `${name}=${encodeURIComponent(value)}; Path=${path}; Max-Age=${maxAge}; HttpOnly; Secure; SameSite=Lax`;
function redirect(to, setCookies = []) {
  const h = new Headers([['Location', to], ['cache-control', 'no-store'], ...SEC_HEADERS]);
  for (const c of setCookies) h.append('Set-Cookie', c);
  return new Response(null, { status: 302, headers: h });
}
function jwtPayload(t) {
  try {
    const p = String(t).split('.')[1].replace(/-/g, '+').replace(/_/g, '/');
    return JSON.parse(new TextDecoder().decode(Uint8Array.from(atob(p), c => c.charCodeAt(0))));
  } catch { return {}; }
}
const str = (v, max) => String(v ?? '').slice(0, max);

/* ---------- tokens do Google cifrados no banco ----------
   Com o segredo TOKEN_ENC_KEY (qualquer texto longo e aleatório), o access e o refresh token vão para o D1
   cifrados com AES-256-GCM (chave = SHA-256 do segredo). Sem o segredo, ficam como antes (texto puro).
   Tokens antigos em texto puro são cifrados na próxima vez que forem lidos. */
const ENC = 'enc1:';
const b64 = u8 => btoa(String.fromCharCode(...u8));
const unb64 = s => Uint8Array.from(atob(s), c => c.charCodeAt(0));
let encKeyFor = null, encKeyP = null;
function tokenKey(env) {
  if (!env.TOKEN_ENC_KEY) return null;
  if (encKeyFor !== env.TOKEN_ENC_KEY) {
    encKeyFor = env.TOKEN_ENC_KEY;
    encKeyP = crypto.subtle.digest('SHA-256', enc.encode(env.TOKEN_ENC_KEY)).then(raw => crypto.subtle.importKey('raw', raw, 'AES-GCM', false, ['encrypt', 'decrypt']));
  }
  return encKeyP;
}
export async function sealToken(env, v) {
  if (v == null || v === '') return v ?? null;
  const k = await tokenKey(env);
  if (!k) return v;
  const iv = crypto.getRandomValues(new Uint8Array(12));
  const ct = new Uint8Array(await crypto.subtle.encrypt({ name: 'AES-GCM', iv }, k, enc.encode(String(v))));
  return ENC + b64(iv) + ':' + b64(ct);
}
export async function openToken(env, v) {
  if (typeof v !== 'string' || !v.startsWith(ENC)) return v;
  const k = await tokenKey(env);
  if (!k) throw new HttpError(403, 'needs_reauth', 'A chave dos tokens (TOKEN_ENC_KEY) não está no servidor. Conecte a agenda de novo.');
  const [iv, ct] = v.slice(ENC.length).split(':');
  try { return new TextDecoder().decode(await crypto.subtle.decrypt({ name: 'AES-GCM', iv: unb64(iv) }, k, unb64(ct))); }
  catch { throw new HttpError(403, 'needs_reauth', 'Não consegui ler o token da agenda (a chave mudou?). Conecte a agenda de novo.'); }
}
const isLocal = url => url.hostname === 'localhost' || url.hostname === '127.0.0.1';

/* ---------- login com Google ---------- */
async function auth(req, env, url) {
  const p = url.pathname, redirectUri = url.origin + '/auth/callback';

  if (p === '/auth/login') {
    if (!env.GOOGLE_CLIENT_ID || !env.GOOGLE_CLIENT_SECRET) throw new HttpError(500, 'not_configured', 'O login com Google ainda não foi configurado no servidor.');
    const state = rand(24), verifier = rand(48);
    const challenge = b64url(new Uint8Array(await crypto.subtle.digest('SHA-256', enc.encode(verifier))));
    const q = new URLSearchParams({
      client_id: env.GOOGLE_CLIENT_ID, redirect_uri: redirectUri, response_type: 'code', scope: SCOPES,
      access_type: 'offline', prompt: 'consent', include_granted_scopes: 'true', state,
      code_challenge: challenge, code_challenge_method: 'S256',
    });
    // Login pedido pelo app instalado: guarda o desafio dele até a volta do Google (sem ele, apaga um desafio velho).
    const desafio = url.searchParams.get('desafio');
    if (desafio != null && !DESAFIO.test(desafio)) throw new HttpError(400, 'bad_request', 'Pedido de login inválido.');
    const porta = url.searchParams.get('porta');
    if (porta != null && (!desafio || !PORTA_APP.test(porta))) throw new HttpError(400, 'bad_request', 'Pedido de login inválido.');
    const app = url.searchParams.get('app');
    if (app != null && (!desafio || porta != null || !APPS_ENTRAR.has(app))) throw new HttpError(400, 'bad_request', 'Pedido de login inválido.');
    const volta = porta || app;
    return redirect('https://accounts.google.com/o/oauth2/v2/auth?' + q, [cookie('mv_oa', state + '.' + verifier, 600, '/auth'), cookie('mv_app', desafio ? desafio + (volta ? '.' + volta : '') : '', desafio ? 600 : 0, '/auth')]);
  }

  // O app troca o código de uso único pela sessão. Só quem criou o desafio tem o verificador (PKCE).
  if (p === '/auth/app/trocar' && req.method === 'POST') {
    if (Number(req.headers.get('content-length')) > 2048) throw new HttpError(413, 'too_large', 'Pedido grande demais.');
    const b = await req.json().catch(() => ({})) || {};
    const codigo = str(b.codigo, 200), verificador = str(b.verificador, 200);
    const guardado = codigo ? await env.DB.prepare('DELETE FROM kv WHERE k = ? RETURNING v, at').bind('app_login:' + await sha(codigo)).first() : null;
    const desafio = b64url(new Uint8Array(await crypto.subtle.digest('SHA-256', enc.encode(verificador))));
    if (!guardado || guardado.at < Date.now() || guardado.v !== desafio) throw new HttpError(401, 'unauthorized', 'O login venceu. Tente entrar de novo.');
    const s = await criarSessao(env, req);
    return json({ sessao: s, dias: SESSION_DAYS });
  }

  if (p === '/auth/callback') {
    const clear = cookie('mv_oa', '', 0, '/auth');
    const [desafio, volta] = (cookies(req).mv_app || '').split('.'); // volta: a porta do computador ou o nome do app
    if (DESAFIO.test(desafio)) return await voltarAoApp(await concluirGoogle(req, env, url, redirectUri), env, desafio, clear, PORTA_APP.test(volta || '') ? `http://127.0.0.1:${volta}/entrar` : APPS_ENTRAR.get(volta) || APP_ENTRAR);
    return await concluirGoogle(req, env, url, redirectUri);
  }

  if (p === '/auth/logout' || p === '/auth/logout-all') {
    // GET (um link ou redirecionamento de outro site) não desloga: só volta para o app
    if (req.method !== 'POST') return redirect('/');
    sameOrigin(req, url);
    const s = cookies(req).mv_s;
    if (s) {
      const hash = await sha(s);
      if (p === '/auth/logout-all') {
        // só quem tem uma sessão válida pode encerrar todas
        const ok = await env.DB.prepare('SELECT 1 FROM sessions WHERE hash = ? AND expires > ?').bind(hash, Date.now()).first();
        if (ok) await env.DB.prepare('DELETE FROM sessions').run();
      } else await env.DB.prepare('DELETE FROM sessions WHERE hash = ?').bind(hash).run();
    }
    return json({ ok: true }, 200, [['Set-Cookie', cookie('mv_s', '', 0)]]);
  }

  // Só no computador, para testar sem Google (precisa de DEV_LOGIN=1 no .dev.vars, que não vai para a nuvem).
  if (p === '/auth/dev' && env.DEV_LOGIN === '1' && isLocal(url)) {
    const owner = await env.DB.prepare('SELECT email FROM owner WHERE id = 1').first();
    if (!owner) await env.DB.prepare('INSERT INTO owner (id, email, name, created) VALUES (1, ?, ?, ?)').bind('teste@local', 'Teste', Date.now()).run();
    return redirect('/', [await newSession(env, req)]);
  }

  throw new HttpError(404, 'not_found', 'Página não encontrada.');
}

// Volta do Google: confere tudo e abre a sessão. Devolve sempre um redirecionamento (com ?erro= quando falha).
async function concluirGoogle(req, env, url, redirectUri) {
  const clear = cookie('mv_oa', '', 0, '/auth');
  if (url.searchParams.get('error')) return redirect('/?erro=cancelado', [clear]);
  const [state, verifier] = (cookies(req).mv_oa || '').split('.');
  if (!state || state !== url.searchParams.get('state')) return redirect('/?erro=sessao', [clear]);
  const tok = await googleToken(env, { grant_type: 'authorization_code', code: url.searchParams.get('code') || '', redirect_uri: redirectUri, code_verifier: verifier });
  // O id_token veio direto do Google por HTTPS em troca do código (com o nosso segredo), então não precisa
  // conferir a assinatura; mas confere se foi emitido para este app, por quem, se não venceu e se o e-mail é verificado.
  const id = jwtPayload(tok.id_token);
  const issOk = id.iss === 'https://accounts.google.com' || id.iss === 'accounts.google.com';
  const audOk = Array.isArray(id.aud) ? id.aud.includes(env.GOOGLE_CLIENT_ID) : id.aud === env.GOOGLE_CLIENT_ID;
  if (!issOk || !audOk || !(Number(id.exp) > Date.now() / 1000 - 60)) return redirect('/?erro=sessao', [clear]);
  if (!id.email || id.email_verified !== true) return redirect('/?erro=conta', [clear]);
  const email = String(id.email).toLowerCase();
  let owner = await env.DB.prepare('SELECT email FROM owner WHERE id = 1').first();
  if (!owner) {
    // instalação nova: com OWNER_EMAIL definido, ninguém além desse e-mail vira dono (evita alguém chegar antes)
    if (env.OWNER_EMAIL && String(env.OWNER_EMAIL).trim().toLowerCase() !== email) return redirect('/?erro=acesso', [clear]);
    await env.DB.prepare('INSERT INTO owner (id, email, name, created) VALUES (1, ?, ?, ?)').bind(email, str(id.name, 120), Date.now()).run();
    owner = { email };
  }
  if (owner.email !== email) return redirect('/?erro=acesso', [clear]);
  const cal = String(tok.scope || '').includes('calendar.events') ? String(tok.scope).includes('calendar.calendarlist.readonly') ? 2 : 1 : 0; // 2 = também a lista de agendas
  await env.DB.prepare('UPDATE owner SET name = ?, access_token = ?, access_exp = ?, refresh_token = COALESCE(?, refresh_token), calendar = ? WHERE id = 1')
    .bind(str(id.name, 120), await sealToken(env, tok.access_token || null), Date.now() + ((tok.expires_in || 3600) - 120) * 1000, await sealToken(env, tok.refresh_token || null), cal).run();
  return redirect('/', [clear, await newSession(env, req)]);
}

// Login que começou no app instalado: em vez da sessão, o navegador leva ao app um código que vale uma vez, por 2 minutos.
async function voltarAoApp(r, env, desafio, clear, destino) {
  const fim = new URL(r.headers.get('Location'), 'https://x'), limpa = [clear, cookie('mv_app', '', 0, '/auth')];
  const erro = fim.searchParams.get('erro');
  if (erro) return redirect(destino + '?erro=' + encodeURIComponent(erro), limpa);
  const codigo = rand(32), now = Date.now();
  await env.DB.batch([
    env.DB.prepare("DELETE FROM kv WHERE k LIKE 'app_login:%' AND at < ?").bind(now),
    env.DB.prepare('INSERT INTO kv (k, v, at) VALUES (?, ?, ?)').bind('app_login:' + await sha(codigo), desafio, now + 120e3),
  ]);
  return redirect(destino + '?codigo=' + codigo, limpa);
}

async function newSession(env, req) { return cookie('mv_s', await criarSessao(env, req), SESSION_DAYS * 86400); }

async function criarSessao(env, req) {
  const s = rand(32), now = Date.now();
  await env.DB.prepare('INSERT INTO sessions (hash, created, expires, ua) VALUES (?, ?, ?, ?)')
    .bind(await sha(s), now, now + SESSION_DAYS * DAY, str(req.headers.get('user-agent'), 200)).run();
  await env.DB.prepare('DELETE FROM sessions WHERE expires < ?').bind(now).run();
  return s;
}

async function session(req, env) {
  const s = cookies(req).mv_s;
  if (!s) return null;
  const hash = await sha(s);
  const row = await env.DB.prepare('SELECT expires FROM sessions WHERE hash = ?').bind(hash).first();
  if (!row || row.expires < Date.now()) return null;
  if (row.expires - Date.now() < (SESSION_DAYS - 30) * DAY) {
    await env.DB.prepare('UPDATE sessions SET expires = ? WHERE hash = ?').bind(Date.now() + SESSION_DAYS * DAY, hash).run();
    return { hash, renew: cookie('mv_s', s, SESSION_DAYS * 86400) }; // sem isso o navegador apagaria o cookie no prazo original
  }
  return { hash };
}

/* ---------- API ---------- */
// Pedido que muda algo só vale se vier da própria página do app. Navegadores mandam Origin em todo POST/PUT;
// sem Origin, aceita só se Sec-Fetch-Site disser que é da mesma origem. Nenhum dos dois: recusa.
function sameOrigin(req, url) {
  const o = req.headers.get('origin'), site = req.headers.get('sec-fetch-site');
  if (o ? o === url.origin : site === 'same-origin') return;
  throw new HttpError(403, 'forbidden', 'Origem não permitida.');
}

async function api(req, env, url, ctx) {
  // O computador do dono (Hermes) fala com o servidor com o segredo AGENT_TOKEN, sem sessão de navegador
  if (url.pathname.startsWith('/api/agente/')) return await agenteRoute(req, env, url, { gcalTool, agendaNova });
  if (req.method !== 'GET' && req.method !== 'HEAD') sameOrigin(req, url);
  const sess = await session(req, env);
  if (!sess) throw new HttpError(401, 'unauthorized', 'Entre de novo na sua conta.');
  const res = await apiRoute(req, env, url, sess.hash, ctx);
  if (sess.renew) res.headers.append('Set-Cookie', sess.renew);
  return res;
}

async function apiRoute(req, env, url, sessHash, ctx) {
  const m = req.method;
  const p = url.pathname;

  if (p === '/api/me' && m === 'GET') {
    const o = await env.DB.prepare('SELECT email, name, calendar, refresh_token IS NOT NULL AS rt FROM owner WHERE id = 1').first();
    return json({ email: o?.email || '', name: o?.name || '', calendar: !!(o && o.calendar && o.rt), agendas: !!(o && o.calendar === 2 && o.rt), bank: !!(env.PLUGGY_CLIENT_ID && env.PLUGGY_CLIENT_SECRET && env.PLUGGY_ITEM_IDS), zzz: zzzConfigured(env), hermes: hermesConfigured(env) });
  }

  if (p === '/api/hermes/push') return await pushRoute(req, env, url, sessHash);
  if (p.startsWith('/api/hermes/')) {
    const r = await hermesRoute(req, env, url);
    // pedido respondido num aparelho: o aviso dele some dos outros na hora
    if (m === 'POST' && p.endsWith('/aprovacao')) ctx?.waitUntil?.(processarPushPendentes(env).catch(e => console.error('push (aprovação)', e && (e.code || e.name) || 'erro')));
    return r;
  }
  if (p === '/api/controle' || p.startsWith('/api/controle/')) return await controleRoute(req, env, url);
  if (p.startsWith('/api/local/')) return await localRoute(req, env, url, ctx);
  if (p.startsWith('/api/ditado/')) return await ditadoRoute(req, env, url);
  if (p === '/api/voz' || p.startsWith('/api/voz/')) return await vozRoute(req, env, url);

  if (p === '/api/docs' && m === 'GET') {
    // x-have: {"mod": rev} do que o aparelho já tem guardado. Módulo na mesma versão não vem de novo (vai em "same").
    let have = {};
    try { have = JSON.parse(req.headers.get('x-have') || '{}') || {}; } catch { have = {}; }
    return json(await readDocsDelta(env, have));
  }

  const d = p.match(/^\/api\/docs\/([a-z]+)$/);
  if (d && m === 'PUT') {
    const mod = d[1];
    if (!MODS.has(mod)) throw new HttpError(400, 'bad_request', 'Módulo desconhecido.');
    // Módulos em tabelas próprias (tx, cards, hist) gravam item por linha, sem o teto de 2 MB do D1 por coluna.
    const MAXB = isSplitMod(mod) ? 8_000_000 : 1_900_000;
    if (Number(req.headers.get('content-length')) > MAXB) throw new HttpError(413, 'too_large', 'Dados grandes demais para salvar de uma vez.');
    const body = await req.text();
    if (enc.encode(body).byteLength > MAXB) throw new HttpError(413, 'too_large', 'Dados grandes demais para salvar de uma vez.');
    let obj; try { obj = JSON.parse(body); } catch { throw new HttpError(400, 'bad_request', 'Dados inválidos.'); }
    if (!obj || typeof obj !== 'object' || Array.isArray(obj)) throw new HttpError(400, 'bad_request', 'Dados inválidos.');
    const res = await putDoc(env, mod, obj, body, req.headers.get('x-base-rev'));
    if (res.conflict) {
      return json({ error: { code: 'conflict', message: 'Estes dados mudaram em outro lugar.' }, doc: res.doc, rev: res.rev }, 409);
    }
    return json({ ok: true, at: res.at, rev: res.rev });
  }

  // Apps: versão publicada e o arquivo de instalação, do Android ou do Windows (só existe no servidor do notebook)
  if (p === '/api/app/versao' && m === 'GET') {
    const para = ['windows', 'novo'].find(x => x === url.searchParams.get('para')); // a resposta diz para quem é: o app confere
    const v = await (para === 'windows' ? env.APLICATIVO?.versaoWindows() : env.APLICATIVO?.versao(para === 'novo'));
    if (!v) throw new HttpError(404, 'not_found', 'Nenhuma versão do app publicada.');
    return json({ codigo: v.codigo, nome: v.nome, tamanho: v.tamanho, sha256: v.sha256, ...(para ? { para } : {}) });
  }
  if (p === '/api/app/instalador' && m === 'GET') {
    const a = await env.APLICATIVO?.instalador();
    if (!a) throw new HttpError(404, 'not_found', 'Nenhum instalador para Windows publicado.');
    return new Response(a.corpo, { headers: [['content-type', 'application/x-msi'], ['content-length', String(a.tamanho)], ['content-disposition', `attachment; filename="${a.nome}"`], ['cache-control', 'no-store'], ...SEC_HEADERS] });
  }
  if (p === '/api/app/apk' && m === 'GET') {
    const a = await env.APLICATIVO?.apk(url.searchParams.get('para') === 'novo');
    if (!a) throw new HttpError(404, 'not_found', 'Nenhuma versão do app publicada.');
    return new Response(a.corpo, { headers: [['content-type', 'application/vnd.android.package-archive'], ['content-length', String(a.tamanho)], ['content-disposition', `attachment; filename="${a.nome}"`], ['cache-control', 'no-store'], ...SEC_HEADERS] });
  }

  if (p === '/api/rates' && m === 'GET') return json(await rates(env));

  if (p === '/api/bank/sync' && m === 'POST') {
    const r = await syncBank(env, { reason: 'manual' });
    return json({ ok: true, added: r.added || [], skipped: !!r.skipped, busy: !!r.busy, at: r.at || Date.now() });
  }

  if (p === '/api/zzz/sync' && m === 'POST') {
    const r = await syncZzz(env, { reason: 'manual' });
    return json(r);
  }

  if (p === '/api/zzz/note' && m === 'POST') {
    const r = await refreshZzzNote(env);
    return json(r);
  }

  if (p === '/api/zzz/gacha' && m === 'POST') {
    const body = await req.json().catch(() => ({})) || {};
    const r = await importZzzGacha(env, body.url);
    return json(r);
  }

  if (p === '/api/zzz/gacha-sync' && m === 'POST') {
    const r = await syncZzzChronicleGacha(env);
    return json(r);
  }

  const t = p.match(/^\/api\/tool\/gcal\/([a-z_]+)$/);
  if (t && m === 'POST') {
    const args = await req.json().catch(() => ({})) || {};
    return json(await gcalTool(env, t[1], args));
  }

  if (p.startsWith('/api/notas/')) return await notasRoute(req, env, url);

  const ag = p.match(/^\/api\/agenda\/([a-z]+)$/);
  if (ag && (m === 'POST' || (m === 'GET' && ag[1] === 'agendas'))) return json(await agendaNova(env, ag[1], m === 'POST' ? await req.json().catch(() => ({})) || {} : {}));

  throw new HttpError(404, 'not_found', 'Rota desconhecida.');
}

/* ---------- Google Agenda ---------- */
const agendaNova = (env, acao, a) => agenda(env, (...x) => gapi(env, ...x), acao, a); // o app novo (src/agenda.js); o resto daqui é da 1.7.0 e da web
async function googleToken(env, params) {
  const r = await fetch('https://oauth2.googleapis.com/token', {
    method: 'POST', headers: { 'content-type': 'application/x-www-form-urlencoded' }, signal: AbortSignal.timeout(EXT_TIMEOUT),
    body: new URLSearchParams({ client_id: env.GOOGLE_CLIENT_ID, client_secret: env.GOOGLE_CLIENT_SECRET, ...params }),
  });
  const j = await r.json().catch(() => ({}));
  if (!r.ok) throw new HttpError(502, j.error === 'invalid_grant' ? 'invalid_grant' : 'google_error', 'O Google recusou: ' + (j.error_description || j.error || r.status));
  return j;
}

async function gAccess(env) {
  const o = await env.DB.prepare('SELECT refresh_token, access_token, access_exp, calendar FROM owner WHERE id = 1').first();
  if (!o || !o.refresh_token || !o.calendar) throw new HttpError(403, 'needs_reauth', 'Conecte sua agenda do Google.');
  const refresh = await openToken(env, o.refresh_token);
  // token antigo em texto puro e chave configurada: cifra agora
  if (env.TOKEN_ENC_KEY && !String(o.refresh_token).startsWith(ENC)) await env.DB.prepare('UPDATE owner SET refresh_token = ? WHERE id = 1').bind(await sealToken(env, refresh)).run();
  if (o.access_token && o.access_exp > Date.now()) return await openToken(env, o.access_token);
  let tok;
  try { tok = await googleToken(env, { grant_type: 'refresh_token', refresh_token: refresh }); }
  catch (e) {
    if (e.code === 'invalid_grant') {
      await env.DB.prepare('UPDATE owner SET refresh_token = NULL, access_token = NULL WHERE id = 1').run();
      throw new HttpError(403, 'needs_reauth', 'O Google desconectou sua agenda. Conecte de novo.');
    }
    throw e;
  }
  await env.DB.prepare('UPDATE owner SET access_token = ?, access_exp = ? WHERE id = 1').bind(await sealToken(env, tok.access_token), Date.now() + ((tok.expires_in || 3600) - 120) * 1000).run();
  return tok.access_token;
}

const gcal = (env, method, path, body, query) => gapi(env, method, '/calendars/primary/events' + path, body, query);
async function gapi(env, method, caminho, body, query, retried) {
  const token = await gAccess(env);
  const u = new URL('https://www.googleapis.com/calendar/v3' + caminho);
  for (const [k, v] of Object.entries(query || {})) if (v != null && v !== '') u.searchParams.set(k, v);
  const r = await fetch(u, { method, headers: { authorization: 'Bearer ' + token, ...(body ? { 'content-type': 'application/json' } : {}) }, body: body ? JSON.stringify(body) : undefined, signal: AbortSignal.timeout(EXT_TIMEOUT) });
  if (r.status === 204) return {};
  const j = await r.json().catch(() => ({}));
  if (r.status === 401) {
    await env.DB.prepare('UPDATE owner SET access_token = NULL WHERE id = 1').run();
    if (!retried) return gapi(env, method, caminho, body, query, true); // o refresh token pode estar bom: tenta 1 vez com um access novo
    throw new HttpError(403, 'needs_reauth', 'O Google pediu para conectar a agenda de novo.');
  }
  if (r.status === 403 && /insufficient|scope/i.test(JSON.stringify(j))) throw new HttpError(403, 'needs_reauth', 'Falta permissão para a agenda. Conecte de novo e marque a agenda.');
  if (!r.ok) throw Object.assign(new HttpError(400, 'tool_error', str(j.error?.message || ('O Google respondeu ' + r.status), 200)), { google: r.status });
  return j;
}

const LOCAL_DT = /^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}(:\d{2})?$/;
const rfc = s => { if (!LOCAL_DT.test(String(s || ''))) throw new HttpError(400, 'bad_request', 'Data inválida.'); return s.slice(0, 16) + ':00-03:00'; };
const evId = s => { s = String(s || ''); if (!/^[A-Za-z0-9_\-@.]{1,1024}$/.test(s)) throw new HttpError(400, 'bad_request', 'Evento inválido.'); return '/' + encodeURIComponent(s); };
const sendUpdates = lvl => lvl === 'ALL' ? 'all' : lvl === 'NONE' ? 'none' : undefined;

async function gcalTool(env, tool, a) {
  if (tool === 'list_events') {
    const items = []; let pageToken;
    for (let i = 0; i < 5; i++) {
      const j = await gcal(env, 'GET', '', null, { timeMin: rfc(a.startTime), timeMax: rfc(a.endTime), singleEvents: 'true', orderBy: 'startTime', maxResults: '250', timeZone: TZ, pageToken });
      items.push(...(j.items || []));
      pageToken = j.nextPageToken;
      if (!pageToken) break;
    }
    return {
      events: items.map(e => ({
        id: e.id, status: e.status, summary: e.summary, description: e.description, location: e.location, htmlLink: e.htmlLink,
        start: e.start, end: e.end, organizer: e.organizer ? { self: !!e.organizer.self } : undefined,
        attendees: (e.attendees || []).map(x => ({ self: !!x.self, resource: !!x.resource })),
        recurringEventId: e.recurringEventId,
        conferenceUrl: e.hangoutLink || e.conferenceData?.entryPoints?.find(x => x.entryPointType === 'video')?.uri,
      })),
    };
  }
  const when = (ev, allDay) => {
    if (a.startTime == null) return;
    rfc(a.startTime); rfc(a.endTime);
    if (allDay) { ev.start = { date: a.startTime.slice(0, 10), dateTime: null, timeZone: null }; ev.end = { date: a.endTime.slice(0, 10), dateTime: null, timeZone: null }; }
    else { ev.start = { dateTime: a.startTime.slice(0, 16) + ':00', timeZone: TZ, date: null }; ev.end = { dateTime: a.endTime.slice(0, 16) + ':00', timeZone: TZ, date: null }; }
  };
  if (tool === 'create_event') {
    const ev = { summary: str(a.summary, 300) || '(sem título)' };
    if (a.description) ev.description = str(a.description, 8000);
    when(ev, !!a.allDay);
    if (!ev.start) throw new HttpError(400, 'bad_request', 'Falta a data.');
    for (const k of ['start', 'end']) for (const f of Object.keys(ev[k])) if (ev[k][f] === null) delete ev[k][f];
    const j = await gcal(env, 'POST', '', ev);
    return { id: j.id };
  }
  if (tool === 'update_event') {
    const ev = {};
    if (a.summary != null) ev.summary = str(a.summary, 300);
    if (a.location != null) ev.location = str(a.location, 500);
    if (a.description != null) ev.description = str(a.description, 8000);
    when(ev, !!a.allDay);
    const j = await gcal(env, 'PATCH', evId(a.eventId), ev, { sendUpdates: sendUpdates(a.notificationLevel) });
    return { id: j.id };
  }
  if (tool === 'delete_event') {
    await gcal(env, 'DELETE', evId(a.eventId), null, { sendUpdates: sendUpdates(a.notificationLevel) });
    return { ok: true };
  }
  throw new HttpError(404, 'not_found', 'Ferramenta desconhecida.');
}

