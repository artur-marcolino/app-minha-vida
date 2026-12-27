// Servidor do app com dados de demonstração, para testar o app Android no emulador. Nada aqui toca em dados, contas ou no Hermes de verdade.
// (única saída para a internet: o aviso de POST /teste/avisar, que vai pelo Google ao emulador).
//   node ferramentas/servidor-teste.mjs [porta] [pasta]      porta 8790; a pasta é recriada a cada vez
// Controles para os testes: POST /teste/{noticias?falhar=N (a Rami não consegue contar o fim dos próximos N)|avisos?v=1 (as notificações saem de verdade, pelo Google, para o emulador)|decisoes|zerar|google-fora|google-ok|cair?ms=N|agentes|hermes|uso?cena=bom,cheio,renovou,vazio,erro}
import http from 'node:http';
import { mkdtempSync, rmSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { montar } from '../servidor/index.mjs';

globalThis.localStorage ??= { getItem: () => null, setItem() {}, removeItem() {} };
globalThis.matchMedia ??= () => ({ matches: false });
const { samples } = await import('../src/client/app/exemplo.js');
const { addDays, today } = await import('../src/client/app/base.js');

const porta = Number(process.argv[2] || 8790);
const pasta = process.argv[3] || mkdtempSync(join(tmpdir(), 'mv-teste-'));

/* ---------- Google Agenda simulado ---------- */
let googleFora = false, eventos = [], avisosDeVerdade = false; // o aviso só sai para o emulador, e só em /teste/avisar
const novoGoogle = () => { const t = today(); eventos = [
  { id: 'gaula', status: 'confirmed', summary: 'Aula de Inferência', location: 'IME, sala 5', start: { dateTime: `${t}T19:00:00-03:00` }, end: { dateTime: `${t}T21:00:00-03:00` }, organizer: { self: true } },
  { id: 'gferias', status: 'confirmed', summary: 'Viagem', start: { date: addDays(t, 3) }, end: { date: addDays(t, 6) }, organizer: { self: true } },
  { id: 'greuniao', status: 'confirmed', summary: 'Reunião de planejamento', description: 'Pauta:<br>1. metas', hangoutLink: 'https://meet.google.com/abc', start: { dateTime: `${addDays(t, 1)}T10:00:00-03:00` }, end: { dateTime: `${addDays(t, 1)}T11:00:00-03:00` }, organizer: { self: false }, attendees: [{ self: true }, {}, {}] },
  { id: 'gsem', status: 'confirmed', summary: 'Orientação semanal com o grupo de estatística aplicada do departamento', description: '<b>Levar</b> notas<br>e café', htmlLink: 'https://calendar.google.com/x', recurringEventId: 'gs', start: { dateTime: `${addDays(t, 4)}T21:00:00-03:00` }, end: { dateTime: `${addDays(t, 4)}T22:00:00-03:00` }, organizer: { self: true }, attendees: [{ self: true }, {}, {}] },
  { id: 'glonge', status: 'confirmed', summary: 'Congresso longe', start: { date: addDays(t, 150) }, end: { date: addDays(t, 152) }, organizer: { self: true } },
]; };
const pedidos = []; // o que o Google recebeu, para POST /teste/google
const real = globalThis.fetch;
let inventado = null; // a saúde e as agendadas do Hermes, para o Controle (controle/hermes-inventado.mjs)
globalThis.fetch = async (u, o = {}) => {
  const url = new URL(typeof u === 'string' || u instanceof URL ? u : u.url);
  { const r = inventado && app.env.HERMES_URL && url.href.startsWith(app.env.HERMES_URL) && inventado(url, o); if (r) return r; }
  if (url.hostname === '127.0.0.1' || (avisosDeVerdade && url.hostname === 'fcm.googleapis.com')) return real(u, o);
  if (url.hostname === 'www.googleapis.com' && url.pathname.includes('/calendar/')) {
    pedidos.push((o.method || 'GET') + ' ' + url.pathname.split('/events')[1] + ' ' + ['sendUpdates', 'timeMin', 'timeMax'].map(k => url.searchParams.get(k)).filter(Boolean).join(' ') + ' ' + (o.body || ''));
    if (googleFora) return Response.json({ error: { message: 'fora' } }, { status: 503 });
    const id = decodeURIComponent(url.pathname.split('/events/')[1] || ''), m = o.method || 'GET', b = o.body ? JSON.parse(o.body) : {};
    const limpo = x => Object.fromEntries(Object.entries(x).filter(([, v]) => v != null));
    if (m === 'GET') return Response.json({ items: eventos.filter(e => { const i = (e.start.dateTime || e.start.date).slice(0, 10), f = (e.end.dateTime || e.end.date).slice(0, 10); return f >= url.searchParams.get('timeMin').slice(0, 10) && i < url.searchParams.get('timeMax').slice(0, 10); }) });
    if (m === 'POST') { const e = { id: 'g' + Date.now().toString(36), status: 'confirmed', organizer: { self: true }, ...b }; if (e.start.dateTime) { e.start.dateTime += '-03:00'; e.end.dateTime += '-03:00'; } eventos.push(e); return Response.json(e); }
    const e = eventos.find(x => x.id === id); if (!e) return Response.json({ error: { message: 'Not Found' } }, { status: 404 });
    if (m === 'DELETE') { eventos = eventos.filter(x => x !== e); return new Response(null, { status: 204 }); }
    for (const [k, v] of Object.entries(b)) e[k] = k === 'start' || k === 'end' ? limpo(v) : v;
    for (const k of ['start', 'end']) if (e[k].dateTime && !/-03:00$/.test(e[k].dateTime)) e[k].dateTime += '-03:00';
    return Response.json(e);
  }
  // a conta que "entrou" pelo Google de mentira (ver /auth/login embaixo)
  if (url.hostname === 'oauth2.googleapis.com') return Response.json({ access_token: 'x', refresh_token: 'x', expires_in: 3600, scope: 'openid https://www.googleapis.com/auth/calendar.events',
    id_token: 'x.' + Buffer.from(JSON.stringify({ iss: 'https://accounts.google.com', aud: 'x', exp: Date.now() / 1000 + 600, email: 'teste@local', email_verified: true, name: 'Artur Teste' })).toString('base64url') + '.x' });
  return new Response('{}', { status: 503 }); // nenhum serviço de verdade é chamado
};

const par = await crypto.subtle.generateKey({ name: 'ECDSA', namedCurve: 'P-256' }, true, ['sign', 'verify']);
const VAPID_PUBLIC_KEY = Buffer.from(await crypto.subtle.exportKey('raw', par.publicKey)).toString('base64url'), VAPID_PRIVATE_KEY = (await crypto.subtle.exportKey('jwk', par.privateKey)).d;
const { processarPushPendentes } = await import('../src/push.js');

const app = await montar({ dados: pasta, segredos: { DEV_LOGIN: '1', VAPID_PUBLIC_KEY, VAPID_PRIVATE_KEY, GOOGLE_CLIENT_ID: 'x', GOOGLE_CLIENT_SECRET: 'x', AGENT_TOKEN: 'agente-de-teste-1234567890' } });
const db = app.env.DB.cru;
let hermesFalso = null;
try { hermesFalso = await (await import('./hermes-falso.mjs')).ligar(); Object.assign(app.env, hermesFalso.env); } catch (e) { if (e.code !== 'ERR_MODULE_NOT_FOUND') throw e; }
inventado = (await import('./controle/hermes-inventado.mjs')).ligarInventado(app.env); // o Controle lê, grava e desfaz, sem Hermes
app.env.memoriaLivre = () => 9000; app.env.memoriaTotal = () => 16000; // igual em todo computador: no Windows não há /proc/meminfo, e sem medida nenhum agente começa

// O reconhecedor de voz de mentira: "ouve" uma palavra a cada meio segundo de som, qualquer som, e firma de 4 em 4. MV_DITADO=porta usa o de verdade (servidor/ditado/motor.py).
const FALA = 'um dois três quatro cinco seis sete oito nove dez onze doze treze catorze quinze dezesseis dezessete dezoito dezenove vinte'.split(' ');
const ditado = { sessoes: new Map(), firmadas: 0, falhar: 0, pedidos: 0, som: 0, apagadas: 0 };
if (process.env.MV_DITADO) app.env.DITADO = (c, o) => real(`http://127.0.0.1:${process.env.MV_DITADO}${c}`, o);
else app.env.DITADO = async (caminho, o) => {
  const u = new URL(caminho, 'http://x'), id = u.pathname.slice(3);
  if (o.method === 'DELETE') { ditado.apagadas++; ditado.sessoes.delete(id); return Response.json({ ok: true }); }
  ditado.pedidos++; if (ditado.falhar > 0) { ditado.falhar--; return new Response('fora', { status: 500 }); }
  const de = Number(u.searchParams.get('de')), n = o.body.byteLength / 2, s = ditado.sessoes.get(id) || (de === 0 && { desde: ditado.firmadas, tem: 0 });
  if (!s || de > s.tem) return Response.json({ erro: 'perdida' }, { status: 409 });
  ditado.som += Math.max(0, de + n - s.tem); s.tem = Math.max(s.tem, de + n); ditado.sessoes.set(id, s); await new Promise(r => setTimeout(r, 120));
  const p = Array.from({ length: Math.floor(s.tem / 8000) }, (_, i) => FALA[(s.desde + i) % FALA.length]), fim = u.searchParams.get('fim') === '1', f = fim ? p.length : p.length - p.length % 4; ditado.firmadas = fim ? 0 : s.desde + f;
  const firmes = []; for (let i = 0; i < f; i += 4) firmes.push(p.slice(i, Math.min(f, i + 4)).join(' '));
  return Response.json({ tem: s.tem, base: fim ? s.tem : f * 8000, firmes, parcial: p.slice(f).join(' ') });
};

function semear() {
  for (const t of ['docs', 'tx_items', 'card_items', 'hist_items', 'hermes_conv', 'hermes_runs', 'hermes_arq', 'hermes_trabalhos', 'hermes_recados', 'agente_log']) db.exec(`DELETE FROM ${t}`);
  db.exec("DELETE FROM kv; INSERT OR REPLACE INTO owner (id, email, name, created, access_token, access_exp, refresh_token, calendar) VALUES (1, 'teste@local', 'Artur Teste', 1, 'x', 9999999999999, 'x', 1)");
  const s = samples();
  for (const [mod, items] of Object.entries(s)) {
    if (!Array.isArray(items)) continue;
    db.prepare('INSERT INTO docs (mod, data, at, rev) VALUES (?, ?, ?, 1)').run(mod, JSON.stringify({ items, ...(mod === 'notes' && s.ngroups ? { groups: s.ngroups } : {}), at: Date.now() }), Date.now());
  }
  novoGoogle(); googleFora = false; hermesFalso?.zerar?.(app);
}
semear();
// o mesmo trabalho da ronda da produção: descobre pedidos de aprovação, fecha agentes, faz a Rami contar e notifica
const { cronEstela } = await import('../src/push.js'), { noticiasAbertas } = await import('../src/hermes.js');
const ronda = () => cronEstela(app.env).catch(e => console.error('ronda', e.message));
setInterval(ronda, 1500).unref(); // na produção, de 8 em 8 s: aqui ninguém precisa esperar

let cairAte = 0, recusados = 0;
const atender = app.servidor.listeners('request')[0];
app.servidor.removeAllListeners('request');
app.servidor.on('request', async (q, r) => {
  // POST /teste/avisar?conversa=ID&titulo=T[&trabalho=pronto|falhou]: uma resposta pronta vira notificação de verdade no aparelho registrado
  if (q.method === 'POST' && q.url.startsWith('/teste/avisar')) {
    const u = new URL(q.url, 'http://x').searchParams, id = u.get('conversa') || 'api_teste_aviso', agora = Date.now();
    db.prepare('INSERT INTO hermes_conv (id, title, created, updated) VALUES (?, ?, ?, ?) ON CONFLICT(id) DO UPDATE SET title = excluded.title').run(id, u.get('titulo') || 'Teste', agora, agora);
    db.prepare("INSERT INTO hermes_runs (run_id, conv_id, created, status, fim) VALUES (?, ?, ?, 'completed', ?)").run('run_' + agora.toString(16).padStart(12, '0'), id, agora, agora);
    avisosDeVerdade = true;
    try { r.writeHead(200, { 'content-type': 'application/json' }); r.end(JSON.stringify({ aparelhos: db.prepare('SELECT count(*) n FROM push_subs').get().n, ...await processarPushPendentes(app.env), entregas: db.prepare('SELECT status, last_status FROM push_deliveries').all() })); } finally { avisosDeVerdade = false; }
    return;
  }
  if (q.method === 'POST' && q.url.startsWith('/teste/')) {
    const u = new URL(q.url, 'http://x');
    if (u.pathname === '/teste/zerar') semear();
    else if (u.pathname === '/teste/decisoes') { r.writeHead(200, { 'content-type': 'text/plain' }); return r.end(hermesFalso.decisoes.join(' ')); } // aprovações que chegaram ao Hermes de mentira, na ordem
    else if (u.pathname === '/teste/ditado') { // ?falhar=N recusa os próximos N; ?esquecer=1 como se tivesse reiniciado; ?zerar=1. Devolve o que ouviu
      if (u.searchParams.get('falhar')) ditado.falhar = Number(u.searchParams.get('falhar')); if (u.searchParams.get('esquecer')) ditado.sessoes.clear();
      if (u.searchParams.get('zerar')) { ditado.sessoes.clear(); Object.assign(ditado, { firmadas: 0, falhar: 0, pedidos: 0, som: 0, apagadas: 0 }); }
      r.writeHead(200, { 'content-type': 'application/json' }); return r.end(JSON.stringify({ ...ditado, sessoes: ditado.sessoes.size }));
    }
    else if (u.pathname === '/teste/noticias') hermesFalso.noticias(Number(u.searchParams.get('falhar') || 0));
    else if (u.pathname === '/teste/demora') hermesFalso.demorar(Number(u.searchParams.get('ms') || 700)); // quanto a Rami de mentira pensa antes de falar
    else if (u.pathname === '/teste/avisos') avisosDeVerdade = u.searchParams.get('v') === '1';
    else if (u.pathname === '/teste/google-fora') googleFora = true;
    else if (u.pathname === '/teste/google-ok') googleFora = false;
    else if (u.pathname === '/teste/cair') { recusados = 0; cairAte = Date.now() + Number(u.searchParams.get('ms') || 5000); if (cairAte > Date.now()) setTimeout(() => app.servidor.closeAllConnections(), 60); } // a resposta ao vivo, já aberta, cai junto
    else if (u.pathname === '/teste/google') { r.writeHead(200); return r.end(JSON.stringify({ eventos, pedidos: pedidos.splice(0) })); }
    else if (u.pathname === '/teste/agentes') { r.writeHead(200, { 'content-type': 'application/json' }); return r.end(JSON.stringify(await hermesFalso.agentes(app))); }
    else if (u.pathname === '/teste/hermes') { r.writeHead(200, { 'content-type': 'application/json' }); return r.end(JSON.stringify(hermesFalso.estado())); } // o que o Hermes de mentira recebeu e como está
    else if (u.pathname === '/teste/recusados') { r.writeHead(200, { 'content-type': 'application/json' }); return r.end(String(recusados)); } // pedidos que bateram na porta desde o último cair
    else if (u.pathname === '/teste/apressar') hermesFalso.apressar(); // o que está sendo escrito agora termina logo
    else if (u.pathname === '/teste/parar') hermesFalso.parar(); // quem ainda trabalha ou espera um OK para já
    else if (u.pathname === '/teste/ronda') await ronda(); // agora, sem esperar a próxima
    else if (u.pathname === '/teste/sossego') { // livre: ninguém trabalhando, nada na fila e nenhuma notícia por contar
      const e = { vivos: hermesFalso.estado().filter(x => !/^(completed|failed|cancelled)$/.test(x.status)).length, trabalhos: db.prepare("SELECT count(*) n FROM hermes_trabalhos WHERE estado IN ('rodando', 'fila')").get().n, noticias: Number(await noticiasAbertas(app.env)) || 0 };
      r.writeHead(200, { 'content-type': 'application/json' }); return r.end(JSON.stringify({ ...e, livre: !e.vivos && !e.trabalhos && !e.noticias }));
    }
    else if (u.pathname === '/teste/uso') hermesFalso.uso(app, u.searchParams.get('cena') || 'bom');
    else if (u.pathname === '/teste/agenda') db.exec('UPDATE owner SET calendar = ' + (u.searchParams.get('v') === '1' ? 1 : 0));
    else { r.writeHead(404); return r.end(); }
    r.writeHead(200); return r.end('ok');
  }
  if (Date.now() < cairAte) { recusados++; return q.socket.destroy(); } // rede caída
  // no lugar da página do Google, volta direto com o código: prova o caminho inteiro do login, menos o Google
  if (q.url.startsWith('/auth/login')) { const w = r.writeHead.bind(r); r.writeHead = (s, h) => { const n = Object.keys(h).find(k => k.toLowerCase() === 'location'); if (s === 302 && n) { const g = new URL(h[n]); h[n] = g.searchParams.get('redirect_uri') + '?code=c&state=' + g.searchParams.get('state'); } return w(s, h); }; }
  atender(q, r);
});
app.servidor.listen(porta, '127.0.0.1', () => console.log(`teste em http://127.0.0.1:${porta}, dados em ${pasta}`));
for (const s of ['SIGTERM', 'SIGINT']) process.on(s, async () => { await app.fechar(500); hermesFalso?.fechar?.(); if (!process.argv[3]) rmSync(pasta, { recursive: true, force: true }); process.exit(0); });
