// KŌBŌ 98 · quais regras pegam num elemento: node tools/dev/k98/regras.mjs <largura> <rota> "<seletor>" [propriedade]
import { connect } from '../cdp.mjs';
const [w = '1440', rota = 'hoje', sel = 'body', prop = ''] = process.argv.slice(2);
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
  await c.send('DOM.enable'); await c.send('CSS.enable');
  const { root } = await c.send('DOM.getDocument', { depth: -1 });
  const { nodeId } = await c.send('DOM.querySelector', { nodeId: root.nodeId, selector: sel });
  if (!nodeId) { console.log('não achei', sel); process.exit(0); }
  const m = await c.send('CSS.getMatchedStylesForNode', { nodeId });
  const linhas = [];
  if (m.inlineStyle) for (const p of m.inlineStyle.cssProperties) if (!prop || p.name === prop) linhas.push(['inline', p.name, p.value]);
  for (const r of m.matchedCSSRules || []) {
    const layer = (r.rule.layers || []).map(l => l.text).join('/');
    for (const p of r.rule.style.cssProperties) if ((!prop || p.name === prop) && p.value) linhas.push([r.rule.selectorList.text.slice(0, 90), layer || '-', p.name + ': ' + p.value + (p.important ? ' !important' : '')]);
  }
  for (const l of linhas) console.log(l.join(' | '));
} finally { c.close(); }
