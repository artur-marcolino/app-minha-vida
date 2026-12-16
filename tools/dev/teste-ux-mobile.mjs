// Regressões da interface. Execute após npm run build, com Edge descartável em 9333
// e python -m http.server 8799 --bind 127.0.0.1 --directory dist. Não usa o Worker.
import { strict as assert } from 'node:assert';
import { existsSync } from 'node:fs';
import { connect } from './cdp.mjs';

const c = await connect();
const { js, click, key, send, sleep } = c;
const rota = async nome => { await js(`location.hash='${nome}'`); await sleep(500); };
try {
  await c.size(360, 640, true, 1);
  await send('Network.enable');
  await send('Network.setBypassServiceWorker', { bypass: true });
  await send('Network.setCacheDisabled', { cacheDisabled: true });
  await send('Emulation.setEmulatedMedia', { features: [{ name: 'prefers-reduced-motion', value: 'reduce' }] });
  await send('Page.addScriptToEvaluateOnNewDocument', { source: `
    if (location.origin === 'http://127.0.0.1:8799') {
      const original = window.fetch.bind(window);
      window.fetch = async (req, opts) => {
        const path = new URL(req.url || req, location.href).pathname;
        if (path === '/api/me') return Response.json({email:'demo@example.invalid',name:'Teste'});
        if (path.startsWith('/api/')) return Response.json({}, {status:404});
        return original(req,opts);
      };
    }` });
  await c.go('http://127.0.0.1:8799/?teste=ux#hoje');
  await send('Page.reload', { ignoreCache: true });
  await sleep(1400);
  const script = await js(`new URL(document.querySelector('script[type=module]').src).pathname`);
  assert(existsSync(new URL('../../dist' + script, import.meta.url)), 'Build antigo no navegador');
  await click('[data-act=menu]');
  await click('#layer [data-act=cmdk]');
  assert.equal(await js('document.activeElement.id'), 'ckq');
  await c.type('mercado');
  assert.match(await js(`document.querySelector('.ckit').innerText`), /Lista do mercado/);
  await key('Enter'); await sleep(700);
  assert.equal(await js(`document.querySelector('#ntitle')?.value`), 'Lista do mercado');
  await js('history.back()'); await sleep(600);
  assert(await js(`location.hash==='#notas' && !document.querySelector('.notes.open')`));
  await click('.nitem[data-act=opennote]');
  assert.equal(await js(`document.querySelector('#ntitle')?.style.viewTransitionName`),'','a nota não retém uma transição');
  await js('history.back()'); await sleep(600);
  await rota('habitos');
  assert.equal(await js(`document.querySelectorAll('.hab-page [data-act=hdia]').length`),7,'sete datas antes da grade');
  assert.equal(await js(`document.querySelectorAll('.wkg .cell').length`),0,'não repetir a lista do dia');
  await click('[data-act=hmodo][data-v="7d"]');
  const celulas = await js(`Array.from(document.querySelectorAll('.wkg .cell'), e => e.offsetWidth)`);
  assert(celulas.length >= 7 && Math.min(...celulas) >= 32, `Semana desalinhada: ${celulas}`);
  await rota('agenda');
  await click('.day:not(.out):not(.today)');
  await click('[data-act=fab]');
  assert(await js(`document.querySelector('#f-date').value === document.querySelector('.day.sel').dataset.d`));
  await key('Escape'); await sleep(400);
  // A Hoje virou atalhos + barra da Estela; o compromisso novo de hoje nasce na Agenda, no dia de hoje.
  await rota('agenda');
  await click('.day.today');
  await click('[data-act=fab]');
  assert(await js(`document.querySelector('#f-date').value === new Date().toLocaleDateString('sv-SE')`));
  await js(`document.querySelector('#f-title').value='rascunho'`);
  await key('k', 2);
  assert.equal(await js(`document.querySelector('#f-title')?.value`), 'rascunho');
  await key('Escape'); await sleep(400);
  // O vidro fica ao vivo. Um snapshot de página pode interceptar o próximo toque.
  await send('Emulation.setEmulatedMedia', { features: [{ name: 'prefers-reduced-motion', value: 'no-preference' }] });
  await rota('hoje');
  await js(`document.querySelector('#main').scrollTop=500`);
  for (const aba of ['agenda','tarefas','hoje','agenda','tarefas']) {
    const xy = await js(`(()=>{const r=document.querySelector('#estela-nav [data-r=${aba}]').getBoundingClientRect();return {x:r.x+r.width/2,y:r.y+r.height/2}})()`);
    await send('Input.dispatchTouchEvent', { type:'touchStart', touchPoints:[xy] });
    await send('Input.dispatchTouchEvent', { type:'touchEnd', touchPoints:[] });
    await sleep(55);
  }
  await sleep(500);
  const atual = () => js(`({hash:location.hash, aba:document.querySelector('#estela-nav [aria-current=page]')?.dataset.r, top:document.querySelector('#main').scrollTop})`);
  assert.deepEqual(await atual(), {hash:'#tarefas',aba:'tarefas',top:0});
  await js('history.back()'); await sleep(480);
  assert.deepEqual(await atual(), {hash:'#agenda',aba:'agenda',top:0});
  await js('history.forward()'); await sleep(480);
  assert.deepEqual(await atual(), {hash:'#tarefas',aba:'tarefas',top:0});
  console.log('OK: toques rápidos com movimento, voltar e avançar');
  assert.deepEqual(c.logs.filter(l => l.startsWith('EXC')), []);
  console.log('OK: busca, notas, voltar, hábitos, data do compromisso e rascunho');
} finally { c.close(); }
