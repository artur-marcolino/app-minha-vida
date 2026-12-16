// Avisos de "resposta pronta" no app de verdade (wrangler dev 8787 + Edge 9333):
//  1. o aviso mostra o nome da conversa; dois avisos da mesma conversa viram um só;
//  2. aviso da conversa que já está aberta na tela some sozinho;
//  3. abrir a conversa (toque na lista) apaga o aviso dela e deixa o das outras.
// Cria duas conversas de teste e apaga no fim.
import { connect } from './cdp.mjs';

const BASE = 'http://127.0.0.1:8787';
let fails = 0;
const ok = (cond, msg) => { console.log((cond ? 'OK   ' : 'FALHA') + ' ' + msg); if (!cond) fails++; };
const esperar = async (c, expr, ms = 15000) => { const t0 = Date.now(); while (Date.now() - t0 < ms) { if (await c.js(expr).catch(() => false)) return true; await c.sleep(300); } return false; };

const c = await connect(9333);
const pg = (await (await fetch('http://127.0.0.1:9333/json/list')).json()).find(t => t.type === 'page');
const ws = new WebSocket(pg.webSocketDebuggerUrl);
await new Promise(r => { ws.onopen = r; });
let regId = null;
ws.onmessage = e => {
  const m = JSON.parse(e.data);
  if (m.method === 'ServiceWorker.workerRegistrationUpdated') {
    for (const r of m.params.registrations) if (r.scopeURL === BASE + '/' && !r.isDeleted) regId = r.registrationId;
  }
};
ws.send(JSON.stringify({ id: 1, method: 'ServiceWorker.enable' }));
let wsId = 10;
const entregar = data => ws.send(JSON.stringify({ id: ++wsId, method: 'ServiceWorker.deliverPushMessage', params: { origin: BASE, registrationId: regId, data: JSON.stringify(data) } }));
const avisos = () => c.js(`navigator.serviceWorker.ready.then(r => r.getNotifications()).then(ns => ns.filter(n => n.tag.startsWith('estela-')).map(n => ({ tag: n.tag, title: n.title, body: n.body, conv: n.data && n.data.conversa, silent: n.silent })))`);
const api = (m, p, body) => c.js(`fetch(${JSON.stringify(p)}, { method: '${m}', headers: { 'content-type': 'application/json' }${body ? ', body: ' + JSON.stringify(JSON.stringify(body)) : ''} }).then(r => r.json())`);

const criadas = [];
try {
  await c.size(390, 844, true, 2);
  await c.send('Browser.grantPermissions', { origin: BASE, permissions: ['notifications'] });
  await c.go(`${BASE}/auth/dev`);
  await c.sleep(1000);
  await c.go(`${BASE}/?r=${Date.now()}#hermes`);
  await esperar(c, `!!document.querySelector('[data-act="hmnew"]')`);
  await c.js(`navigator.serviceWorker.register('/sw.js').then(r => r.update()).then(() => navigator.serviceWorker.ready).then(() => true)`);
  await esperar(c, 'true', 1500);
  for (let i = 0; i < 20 && !regId; i++) await c.sleep(250);
  ok(!!regId, 'service worker registrado');

  const A = await api('POST', '/api/hermes/conversas', { titulo: 'Teste aviso A' });
  const B = await api('POST', '/api/hermes/conversas', { titulo: 'Teste aviso B — conversa com nome bem comprido para cortar no aviso do celular' });
  const idA = (A.conversa || A).id, idB = (B.conversa || B).id;
  criadas.push(idA, idB);
  ok(!!idA && !!idB, 'duas conversas de teste criadas');
  // limpa avisos que tenham sobrado de outros testes
  await c.js(`navigator.serviceWorker.ready.then(r => r.getNotifications()).then(ns => ns.forEach(n => n.close()))`);

  // abre A na tela
  await c.go(`${BASE}/?conversa=${idA}#hermes`);
  ok(await esperar(c, `document.querySelector('.hm-shell.open') !== null`), 'conversa A aberta pelo link do aviso (?conversa=)');

  // aviso de B (outra conversa): fica, com o nome de B
  entregar({ conversa: idB, run: 'run_testeaviso0001', titulo: 'Teste aviso B — conversa com nome bem comprido para cortar no aviso do celular' });
  await c.sleep(900);
  entregar({ conversa: idB, run: 'run_testeaviso0002', titulo: 'Teste aviso B — conversa com nome bem comprido para cortar no aviso do celular' });
  await c.sleep(1200);
  let l = await avisos();
  const deB = l.filter(n => n.conv === idB);
  ok(deB.length === 1, `duas respostas de B viram um aviso só (${deB.length})`);
  ok(deB[0] && deB[0].title.startsWith('Teste aviso B') && [...deB[0].title].length <= 60, `título do aviso é o nome da conversa: "${deB[0] && deB[0].title}"`);
  ok(deB[0] && deB[0].tag === "estela-conv-" + idB, "tag por conversa");
  ok(deB[0] && deB[0].silent === false, "aviso de outra conversa toca normalmente (não silencioso)");

  // aviso de A (a conversa na tela): some sozinho
  entregar({ conversa: idA, run: 'run_testeaviso0003', titulo: 'Teste aviso A' });
  await c.sleep(1500);
  l = await avisos();
  ok(!l.some(n => n.conv === idA), 'aviso da conversa aberta na tela some sozinho');
  ok(l.some(n => n.conv === idB), 'aviso de B continua');

  // volta para a lista e abre B tocando nela
  await c.js(`history.back()`);
  await c.sleep(800);
  const sel = `[data-act="hmopen"][data-id="${idB}"]`;
  const temItem = await esperar(c, `!!document.querySelector('${sel}')`, 8000);
  if (temItem) await c.click(sel); else await c.go(`${BASE}/?conversa=${idB}#hermes`);
  await c.sleep(1500);
  l = await avisos();
  ok(!l.some(n => n.conv === idB), `abrir a conversa B apaga o aviso dela${temItem ? '' : ' (aberta pelo link)'}`);

  // aviso antigo (tag por run, versão anterior) também some ao abrir a conversa
  await c.js(`navigator.serviceWorker.ready.then(r => r.showNotification('Estela', { tag: 'estela-run-run_antigo00001', data: { conversa: '${idA}', run: 'run_antigo00001' } }))`);
  await c.go(`${BASE}/?conversa=${idA}#hermes`);
  await c.sleep(2000);
  l = await avisos();
  ok(!l.some(n => n.conv === idA), 'aviso antigo (por run) da conversa também some ao abrir');
} finally {
  for (const id of criadas) if (id) await api('DELETE', '/api/hermes/conversas/' + id).catch(() => {});
  await c.js(`navigator.serviceWorker.ready.then(r => r.getNotifications()).then(ns => ns.forEach(n => n.close()))`).catch(() => {});
  await c.send('Browser.resetPermissions').catch(() => {});
  ws.close();
  c.close();
}
console.log(fails ? `\n${fails} falha(s)` : '\ntudo certo');
process.exit(fails ? 1 : 0);
