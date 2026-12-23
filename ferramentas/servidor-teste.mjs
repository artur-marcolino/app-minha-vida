// Servidor do app com dados de demonstração, para testar o app Android no emulador. Nada aqui toca em dados, contas ou no Hermes de verdade.
//   node ferramentas/servidor-teste.mjs [porta] [pasta]      porta 8790; a pasta é recriada a cada vez
// Controles para os testes: POST /teste/{zerar|google-fora|google-ok|cair?ms=N}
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
let googleFora = false, eventos = [];
const novoGoogle = () => { const t = today(); eventos = [
  { id: 'gaula', status: 'confirmed', summary: 'Aula de Inferência', location: 'IME, sala 5', start: { dateTime: `${t}T19:00:00-03:00` }, end: { dateTime: `${t}T21:00:00-03:00` }, organizer: { self: true } },
  { id: 'gferias', status: 'confirmed', summary: 'Viagem', start: { date: addDays(t, 3) }, end: { date: addDays(t, 6) }, organizer: { self: true } },
  { id: 'greuniao', status: 'confirmed', summary: 'Reunião de planejamento', description: 'Pauta:<br>1. metas', hangoutLink: 'https://meet.google.com/abc', start: { dateTime: `${addDays(t, 1)}T10:00:00-03:00` }, end: { dateTime: `${addDays(t, 1)}T11:00:00-03:00` }, organizer: { self: false }, attendees: [{ self: true }, {}, {}] },
]; };
const real = globalThis.fetch;
globalThis.fetch = async (u, o = {}) => {
  const url = new URL(typeof u === 'string' || u instanceof URL ? u : u.url);
  if (url.hostname === '127.0.0.1') return real(u, o);
  if (url.hostname === 'www.googleapis.com' && url.pathname.includes('/calendar/')) {
    if (googleFora) return Response.json({ error: { message: 'fora' } }, { status: 503 });
    const id = decodeURIComponent(url.pathname.split('/events/')[1] || ''), m = o.method || 'GET', b = o.body ? JSON.parse(o.body) : {};
    const limpo = x => Object.fromEntries(Object.entries(x).filter(([, v]) => v != null));
    if (m === 'GET') return Response.json({ items: eventos });
    if (m === 'POST') { const e = { id: 'g' + Date.now().toString(36), status: 'confirmed', organizer: { self: true }, ...b }; if (e.start.dateTime) { e.start.dateTime += '-03:00'; e.end.dateTime += '-03:00'; } eventos.push(e); return Response.json(e); }
    const e = eventos.find(x => x.id === id); if (!e) return Response.json({ error: { message: 'Not Found' } }, { status: 404 });
    if (m === 'DELETE') { eventos = eventos.filter(x => x !== e); return new Response(null, { status: 204 }); }
    for (const [k, v] of Object.entries(b)) e[k] = k === 'start' || k === 'end' ? limpo(v) : v;
    for (const k of ['start', 'end']) if (e[k].dateTime && !/-03:00$/.test(e[k].dateTime)) e[k].dateTime += '-03:00';
    return Response.json(e);
  }
  return new Response('{}', { status: 503 }); // nenhum serviço de verdade é chamado
};

const app = await montar({ dados: pasta, segredos: { DEV_LOGIN: '1', GOOGLE_CLIENT_ID: 'x', GOOGLE_CLIENT_SECRET: 'x', AGENT_TOKEN: 'agente-de-teste-1234567890' } });
const db = app.env.DB.cru;
let hermesFalso = null;
try { hermesFalso = await (await import('./hermes-falso.mjs')).ligar(); Object.assign(app.env, hermesFalso.env); } catch (e) { if (e.code !== 'ERR_MODULE_NOT_FOUND') throw e; }

function semear() {
  for (const t of ['docs', 'tx_items', 'card_items', 'hist_items', 'hermes_conv', 'hermes_runs', 'hermes_arq', 'hermes_trabalhos', 'agente_log']) db.exec(`DELETE FROM ${t}`);
  db.exec("DELETE FROM kv; INSERT OR REPLACE INTO owner (id, email, name, created, access_token, access_exp, refresh_token, calendar) VALUES (1, 'teste@local', 'Artur Teste', 1, 'x', 9999999999999, 'x', 1)");
  const s = samples();
  for (const [mod, items] of Object.entries(s)) {
    if (!Array.isArray(items)) continue;
    db.prepare('INSERT INTO docs (mod, data, at, rev) VALUES (?, ?, ?, 1)').run(mod, JSON.stringify({ items, ...(mod === 'notes' && s.ngroups ? { groups: s.ngroups } : {}), at: Date.now() }), Date.now());
  }
  novoGoogle(); googleFora = false; hermesFalso?.zerar?.(app);
}
semear();

let cairAte = 0;
const atender = app.servidor.listeners('request')[0];
app.servidor.removeAllListeners('request');
app.servidor.on('request', (q, r) => {
  if (q.method === 'POST' && q.url.startsWith('/teste/')) {
    const u = new URL(q.url, 'http://x');
    if (u.pathname === '/teste/zerar') semear();
    else if (u.pathname === '/teste/google-fora') googleFora = true;
    else if (u.pathname === '/teste/google-ok') googleFora = false;
    else if (u.pathname === '/teste/cair') cairAte = Date.now() + Number(u.searchParams.get('ms') || 5000);
    else { r.writeHead(404); return r.end(); }
    r.writeHead(200); return r.end('ok');
  }
  if (Date.now() < cairAte) return q.socket.destroy(); // rede caída
  atender(q, r);
});
app.servidor.listen(porta, '127.0.0.1', () => console.log(`teste em http://127.0.0.1:${porta}, dados em ${pasta}`));
for (const s of ['SIGTERM', 'SIGINT']) process.on(s, async () => { await app.fechar(500); hermesFalso?.fechar?.(); if (!process.argv[3]) rmSync(pasta, { recursive: true, force: true }); process.exit(0); });
