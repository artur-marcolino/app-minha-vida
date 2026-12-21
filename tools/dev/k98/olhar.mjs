// KŌBŌ 98 · inspeção rápida: node tools/dev/k98/olhar.mjs <largura> <rota> "<expressão JS>"
// Usa o mesmo servidor/Edge do fotos.mjs (K98_PORTA, K98_CDP) e os dados de exemplo (?teste=ux).
import { connect } from '../cdp.mjs';
const [w = '390', rota = 'hoje', expr = 'document.title'] = process.argv.slice(2);
const PORTA = +(process.env.K98_PORTA || 8799), CDP = +(process.env.K98_CDP || 9333);
const c = await connect(CDP);
try {
  const W = +w;
  await c.size(W, W >= 1000 ? 900 : 844, W < 1000, W < 1000 ? 2 : 1);
  await c.send('Network.enable');
  await c.send('Network.setBypassServiceWorker', { bypass: true });
  await c.send('Network.setCacheDisabled', { cacheDisabled: true });
  await c.go(`http://127.0.0.1:${PORTA}/?teste=ux#${rota}`);
  await c.js(`navigator.serviceWorker?.getRegistrations().then(rs=>rs.forEach(r=>r.unregister()))`);
  await c.send('Page.reload', { ignoreCache: true });
  await c.sleep(1500);
  const r = await c.js(`(async()=>{try{return JSON.stringify(await (${expr}),null,1)}catch(e){return 'ERRO '+e.message}})()`);
  console.log(r);
} finally { c.close(); }
