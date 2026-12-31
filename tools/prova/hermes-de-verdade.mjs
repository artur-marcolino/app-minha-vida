// A mensagem repetida com o HERMES DE VERDADE, no perfil descartável ramiteste: ele aceita, a confirmação se perde no caminho, e o aparelho repete. Tem de haver uma execução, uma fala e uma resposta.
//   node --no-warnings tools/prova/hermes-de-verdade.mjs [pasta do servidor]      a pasta padrão é esta; com a de uma versão antiga, vê-se a duplicada
// Servidor do app numa pasta que some no fim, em outra porta. Nada passa pela conta, pelas conversas nem pelo perfil da Rami. Gasta duas respostas curtas do plano.
import http from 'node:http';
import { mkdtempSync, readFileSync, rmSync } from 'node:fs';
import { homedir } from 'node:os';
import { join, resolve } from 'node:path';
import { DatabaseSync } from 'node:sqlite';
const PASTA = resolve(process.argv[2] || new URL('../..', import.meta.url).pathname), PERFIL = join(homedir(), '.hermes/profiles/ramiteste'), H = 'http://127.0.0.1:8642/p/ramiteste';
const chave = readFileSync(join(PERFIL, '.env'), 'utf8').match(/^API_SERVER_KEY=["']?([^"'\n]+)/m)[1], T = mkdtempSync(join(homedir(), '.hermes/cache/scratch/hermes-de-verdade-'));
const { montar } = await import(PASTA + '/servidor/index.mjs'); let perfil = '', perder = 0, ruins = 0, bons = 0; const aceites = [];
const prova = (t, ok, x = '') => { console.log((ok ? 'ok     ' : 'FALHA  ') + t + (ok ? '' : ': ' + JSON.stringify(x))); ok ? bons++ : ruins++; };
// no meio do caminho: manda tudo para o perfil de teste, com a chave dele, e perde a confirmação quando pedirem
const meio = http.createServer(async (q, r) => {
  const b = []; for await (const x of q) b.push(x); const url = q.url.replace(/^\/p\/[^/]+/, ''), cab = { ...q.headers, authorization: 'Bearer ' + chave }; for (const h of ['host', 'connection', 'content-length', 'transfer-encoding']) delete cab[h];
  // o app lê o histórico nos dois perfis (o dela e o do Hermes) e junta; aqui os dois são um só, e sem isto cada fala apareceria duas vezes
  const de = q.url.startsWith('/p/') ? 'dela' : 'hermes'; if (q.method === 'POST' && url === '/v1/runs') perfil = de; if (perfil && q.method === 'GET' && url.startsWith('/api/sessions') && de !== perfil) { r.writeHead(404, { 'content-type': 'application/json' }); return r.end('{}'); }
  try {
    const x = await fetch(H + url, { method: q.method, headers: cab, body: ['GET', 'HEAD'].includes(q.method) ? undefined : Buffer.concat(b) });
    if (q.method === 'POST' && /^\/v1\/runs$/.test(url)) { const j = await x.clone().json().catch(() => ({})); aceites.push({ s: x.status, run: j.run_id, chave: !!cab['idempotency-key'] }); if (perder > 0) { perder--; return q.socket.destroy(); } }
    r.writeHead(x.status, { 'content-type': x.headers.get('content-type') || 'application/json' }); if (x.body) for await (const p of x.body) r.write(p); r.end();
  } catch { r.destroy(); }
}); await new Promise(ok => meio.listen(0, '127.0.0.1', ok));
const app = await montar({ dados: T, dist: PASTA + '/dist', segredos: { DEV_LOGIN: '1', AGENT_TOKEN: 'agente-da-prova-1234567890', HERMES_URL: `http://127.0.0.1:${meio.address().port}`, HERMES_KEY: chave, RAMI_KEY: chave, RAMI_DONO: '1', RAMI_UNA: '1', MV_HERMES_CASA: T + '/sem-hermes', MV_CONTROLE_SOQUETE: T + '/x', MV_COPIAS: T + '/y' }, versao: 'prova' });
await new Promise(ok => app.servidor.listen(0, '127.0.0.1', ok)); const base = `http://127.0.0.1:${app.servidor.address().port}`;
const cookie = (await fetch(base + '/auth/dev', { redirect: 'manual' })).headers.get('set-cookie').split(';')[0];
const api = async (m, p, c) => { const r = await fetch(base + '/api/hermes' + p, { method: m, headers: { cookie, origin: base, ...(c ? { 'content-type': 'application/json' } : {}) }, body: c && JSON.stringify(c) }); return { s: r.status, ...(await r.json().catch(() => ({}))) }; };
const falas = p => { const d = new DatabaseSync(join(PERFIL, 'state.db'), { readOnly: true }); try { return d.prepare("SELECT session_id, role FROM messages WHERE role = 'user' AND content LIKE ?").all(`%${p}%`); } finally { d.close(); } };
const dorme = ms => new Promise(ok => setTimeout(ok, ms)), acabar = async run => { for (let i = 0; i < 90; i++) { const r = await api('GET', '/execucoes/' + run); if (!['started', 'queued', 'running', 'pending'].includes(r.status)) return r; await dorme(1000); } return { status: 'demorou' }; };
try {
  const p = 'zebra' + Date.now().toString(36), id = 'f_prova' + p, conv = (await api('POST', '/conversas', { titulo: 'Prova', envio: id })).id; prova('a conversa nasceu', !!conv);
  const m = { texto: `Isto é um teste automático. Não use ferramentas. Responda só com a palavra ${p}.`, id, modoDaConversa: true };
  perder = 1; const a = await api('POST', `/conversas/${conv}/enviar`, m); prova('a confirmação se perdeu: o aparelho recebe erro, e o Hermes já aceitou', a.s >= 500 && aceites.length === 1 && !!aceites[0].run, [a.s, aceites]);
  await dorme(1500); const b = await api('POST', `/conversas/${conv}/enviar`, m); prova('repetida, o servidor confirma', b.s === 202 && !!b.run_id, b); prova('o Hermes devolve a mesma execução', new Set(aceites.map(x => x.run)).size === 1, aceites);
  const f = await acabar(b.run_id); prova('a resposta chega: ' + f.status, f.status === 'completed' && String(f.output || f.texto || JSON.stringify(f)).includes(p), f); await dorme(4000);
  const c = await api('POST', `/conversas/${conv}/enviar`, m); await dorme(6000); prova('repetida depois de respondida: a mesma, sem outro pedido', c.run_id === b.run_id && new Set(aceites.map(x => x.run)).size === 1, [c.s, aceites]);
  prova('no banco do Hermes, a fala está uma vez só', falas(p).length === 1, falas(p).length); const h = await api('GET', `/conversas/${conv}/mensagens`), l = h.mensagens || h.messages || [];
  prova('e na conversa: uma fala e uma resposta', l.filter(x => x.papel === 'dono').length === 1 && l.filter(x => x.papel !== 'dono' && String(x.texto).includes(p)).length === 1, l.map(x => x.papel));
} finally {
  for (const x of new Set(app.env.DB.cru.prepare('SELECT id FROM hermes_conv').all().map(x => x.id))) { const r = await fetch(`${H}/api/sessions/${x}`, { method: 'DELETE', headers: { authorization: 'Bearer ' + chave } }).catch(() => null); console.log('sessão de teste apagada:', r?.status); }
  await app.fechar(1000).catch(() => 0); meio.close(); rmSync(T, { recursive: true, force: true });
}
console.log(`${bons} certos, ${ruins} falha(s)`); process.exit(ruins ? 1 : 0);
