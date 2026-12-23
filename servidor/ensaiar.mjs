// Ensaio: roda o servidor sobre uma CÓPIA dos dados reais e chama cada rota de leitura, sem sair do notebook.
// Nada é mandado a Google, Pluggy ou HoYoLAB, e o Hermes só recebe leituras.
//   node servidor/ensaiar.mjs <pasta com a cópia>
import http from 'node:http';
import { readFileSync } from 'node:fs';
import { montar, lerEnv } from './index.mjs';

const pasta = process.argv[2];
if (!pasta || /minha-vida\/dados\/?$/.test(pasta)) throw new Error('passe uma pasta de cópia, nunca a de produção');
const dev = lerEnv(readFileSync(new URL('../.dev.vars', import.meta.url), 'utf8'));
// Filtro na frente do Hermes de verdade: só GET passa. Abrir uma conversa pode querer tocar a fila de trabalhos.
const barrados = [];
const filtro = http.createServer(async (q, r) => {
  if (q.method !== 'GET') { barrados.push(q.method + ' ' + q.url.replace(/api_[a-z0-9_]+|run_[a-z0-9_]+/g, '<id>')); r.writeHead(503); return r.end('{}'); }
  try {
    const x = await fetch(dev.HERMES_URL.replace(/\/$/, '') + q.url, { headers: { authorization: q.headers.authorization || '' } });
    r.writeHead(x.status, { 'content-type': x.headers.get('content-type') || 'application/json' });
    r.end(Buffer.from(await x.arrayBuffer()));
  } catch { r.writeHead(502); r.end('{}'); }
});
await new Promise(r => filtro.listen(0, '127.0.0.1', r));
const app = await montar({ dados: pasta, segredos: { ...dev, HERMES_URL: `http://127.0.0.1:${filtro.address().port}`, DEV_LOGIN: '1' } });
await new Promise(r => app.servidor.listen(0, '127.0.0.1', r));
const base = `http://127.0.0.1:${app.servidor.address().port}`;
const c = (await fetch(base + '/auth/dev', { redirect: 'manual' })).headers.get('set-cookie').split(';')[0];
const db = app.env.DB.cru;
let ruins = 0;
const ver = async (rota, conferir) => {
  const t = performance.now();
  const r = await fetch(base + rota, { headers: { cookie: c } });
  const j = await r.json().catch(() => null);
  const ms = Math.round(performance.now() - t);
  let ok = r.status === 200;
  try { ok &&= conferir ? !!conferir(j) : true; } catch { ok = false; }
  if (!ok) ruins++;
  console.log(ok ? 'ok   ' : 'FALHA', String(ms).padStart(5) + ' ms', r.status, rota.replace(/api_[a-z0-9_]+|arq_[a-z0-9]+/g, '<id>'), ok ? '' : JSON.stringify(j?.error || Object.keys(j || {})));
  return j;
};
const n = t => db.prepare(`SELECT count(*) n FROM ${t}`).get().n;
await ver('/api/me', j => j.email);
await ver('/api/docs', j => Object.keys(j.docs).length === n('docs') && j.docs.tx.items.length === n('tx_items'));
const lista = await ver('/api/hermes/conversas', j => j.conversas.length > 0);
await ver('/api/hermes/status');
await ver('/api/hermes/preferencias');
await ver('/api/hermes/alteracoes');
await ver('/api/hermes/orquestra');
await ver('/api/hermes/push');
await ver('/api/local/conversas');
const comArq = db.prepare('SELECT conv_id FROM hermes_arq GROUP BY conv_id ORDER BY count(*) DESC LIMIT 1').get();
if (comArq) await ver(`/api/hermes/conversas/${comArq.conv_id}/arquivos`, j => j.arquivos.length > 0);
for (const k of (lista?.conversas || []).slice(0, 3)) {
  await ver(`/api/hermes/conversas/${k.id}/mensagens`);
  await ver(`/api/hermes/conversas/${k.id}/execucoes`);
}
let bytes = 0, iguais = 0;
const arqs = db.prepare('SELECT id, tamanho FROM hermes_arq').all();
for (const a of arqs) {
  const r = await fetch(`${base}/api/hermes/arquivos/${a.id}`, { headers: { cookie: c } });
  const b = await r.arrayBuffer();
  if (r.ok && b.byteLength === a.tamanho) { iguais++; bytes += b.byteLength; }
}
console.log(iguais === arqs.length ? 'ok   ' : 'FALTA', `anexos ${iguais}/${arqs.length}, ${(bytes / 1e6).toFixed(1)} MB`);
await app.fechar(3000);
if (barrados.length) console.log('barrado (não chegou ao Hermes):', [...new Set(barrados)].join(', '));
console.log(ruins ? `${ruins} rota(s) com falha` : 'todas as rotas responderam');
process.exit(ruins ? 1 : 0);
