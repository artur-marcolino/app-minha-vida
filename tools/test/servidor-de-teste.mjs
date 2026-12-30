// O servidor de verdade (servidor/index.mjs) numa pasta que some no fim do teste, chamado sem abrir porta.
import { mkdtempSync, rmSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { montar as ligar } from '../../servidor/index.mjs';

const ORIGEM = 'http://127.0.0.1', TOKEN = 'token-do-agente-de-teste';
const log = console.log;

/** por/doc = pela porta do app; agente = pela porta da Rami; tudo devolve { status, j }. */
export async function montar(t, { dono = {}, segredos = {}, google } = {}) {
  if (google) { // só o Google de mentira (ferramentas/google-falso.mjs); nada sai para a internet
    const real = globalThis.fetch; t.after(() => { globalThis.fetch = real; }); dono = { calendar: 2, access_token: 'x', refresh_token: 'x', access_exp: 9999999999999, ...dono };
    globalThis.fetch = async (u, o) => { const url = new URL(u); if (url.hostname === '127.0.0.1') return real(u, o); if (url.hostname !== 'www.googleapis.com') throw new Error('sem internet no teste: ' + url.hostname); return google.atender(url, o); };
  }
  const pasta = mkdtempSync(join(tmpdir(), 'mv-t-'));
  console.log = () => {}; // a lista de migrações
  let app; try { app = await ligar({ dados: pasta, segredos: { DEV_LOGIN: '1', AGENT_TOKEN: TOKEN, GOOGLE_CLIENT_ID: 'x', GOOGLE_CLIENT_SECRET: 'x', ...segredos } }); } finally { console.log = log; }
  t.after(async () => { await app.fechar(500); rmSync(pasta, { recursive: true, force: true }); });
  const chamar = async (metodo, caminho, corpo, cab) => {
    const cru = corpo instanceof Uint8Array;
    const r = await app.worker.fetch(new Request(ORIGEM + caminho, { method: metodo, redirect: 'manual', headers: { origin: ORIGEM, ...(corpo === undefined || cru ? {} : { 'content-type': 'application/json' }), ...cab }, body: corpo === undefined ? undefined : cru ? corpo : JSON.stringify(corpo) }), app.env, app.ctx);
    const b = Buffer.from(await r.arrayBuffer()); let j = null; try { j = JSON.parse(b.toString()); } catch { /* não é JSON */ }
    return { status: r.status, j, b, h: r.headers };
  };
  const cookie = (await chamar('GET', '/auth/dev')).h.get('set-cookie').split(';')[0], db = app.env.DB.cru;
  if (Object.keys(dono).length) db.prepare(`UPDATE owner SET ${Object.keys(dono).map(k => k + ' = ?').join(', ')}`).run(...Object.values(dono));
  const api = (m, c, corpo, cab) => chamar(m, '/api' + c, corpo, { cookie, ...cab });
  return {
    app, env: app.env, db, api, pasta,
    agente: (m, c, corpo, cab) => chamar(m, '/api/agente' + c, corpo, { authorization: 'Bearer ' + TOKEN, ...cab }),
    async por(mod, doc, rev) { const r = await api('PUT', '/docs/' + mod, doc, rev == null ? {} : { 'if-match': `"${rev}"` }); if (r.status !== 200) throw new Error(mod + ' ' + r.status + ' ' + r.b); return r.j; },
    async doc(mod) { return (await api('GET', '/docs')).j.docs[mod]; },
  };
}
