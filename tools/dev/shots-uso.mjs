// Capturas da faixa de uso dos planos (fechada e aberta) em 360, 390 e 1366 px, e se algum texto foi cortado.
import { connect } from './cdp.mjs';
const c = await connect(9333);
const medir = () => c.js(`(() => {
  const card = document.querySelector('#hm-uso-card');
  const cortados = [...document.querySelectorAll('.hm-uc *, .hm-ut-wr, .hm-ut-nm small, .hm-ut-wh')].filter(e => e.scrollWidth > e.clientWidth + 1).map(e => e.className + ': ' + e.textContent.trim());
  return { altura: Math.round(card.getBoundingClientRect().height), mini: [...document.querySelectorAll('.hm-uc')].map(e => e.textContent.replace(/\\s+/g, ' ').trim()), cortados };
})()`);
for (const [w, h, m, d, n] of [[360, 780, true, 2, 'm360'], [390, 844, true, 2, 'm390'], [1366, 860, false, 1, 'desk']]) {
  await c.size(w, h, m, d);
  await c.go('http://127.0.0.1:8787/auth/dev'); await c.sleep(600);
  await c.js(`localStorage.removeItem('mv.hermes.conv'); localStorage.setItem('mv.hermes.usoAberto', '0')`);
  await c.go('http://127.0.0.1:8787/?u=' + Date.now() + '#hermes'); await c.sleep(3000);
  await c.js(`document.querySelector('[data-act="hmback"]') && document.querySelector('[data-act="hmback"]').click()`); await c.sleep(500);
  console.log(n, 'fechado', JSON.stringify(await medir()));
  await c.shot('uso-' + n + '-fechado');
  await c.js(`document.querySelector('[data-act="hmusotoggle"]').click()`); await c.sleep(500);
  const a = await medir();
  console.log(n, 'aberto', a.altura, JSON.stringify(a.cortados));
  await c.shot('uso-' + n + '-aberto');
  await c.js(`document.querySelector('[data-act="hmusotoggle"]').click()`);
}
console.log('logs', c.logs.slice(0, 3));
c.close();
