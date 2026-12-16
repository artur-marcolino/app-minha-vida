// Gaveta lateral (redesenho limpo): abrir, Voltar, Esc, navegar sem entrada fantasma e foco de volta.
// Execute após npm run build, com Edge descartável em 9333 e python -m http.server 8799 --bind 127.0.0.1 --directory dist.
import { strict as assert } from 'node:assert';
import { connect } from './cdp.mjs';

const c = await connect();
const { js, click, key, send, sleep } = c;
const ok = m => console.log('OK', m);
try {
  await c.size(390, 844, true, 2);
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

  assert.equal(await js(`!!document.querySelector('.tabbar:not([hidden])')&&getComputedStyle(document.querySelector('.tabbar')).display!=='none'`), false, 'barra de abas ainda visível');
  ok('sem barra de abas no celular');

  const h0 = await js('history.length');
  await click('[data-act=menu]'); await sleep(400);
  assert(await js(`!!document.querySelector('#layer .gav')`), 'gaveta não abriu');
  assert(await js('!!(history.state && history.state.mvLayer)') || await js('history.length') === h0 + 1, 'gaveta sem entrada no histórico');
  const larg = await js(`document.querySelector('#layer .gav').getBoundingClientRect().width`);
  assert(larg <= 320 && larg >= 280, 'largura da gaveta ' + larg);
  ok('abre como camada (+1 no histórico), largura ' + larg);

  const areas = await js(`[...document.querySelectorAll('#layer .gav [data-act=go]')].map(b=>b.dataset.r)`);
  for (const r of ['hoje', 'hermes', 'agenda', 'tarefas', 'notas', 'financas', 'habitos', 'estudos', 'zzz']) assert(areas.includes(r), 'falta área ' + r);
  for (const a of ['cmdk', 'import']) assert(await js(`!!document.querySelector('#layer .gav [data-act=${a}]')`), 'falta ação ' + a);
  ok('9 áreas e ferramentas presentes');

  await js('history.back()'); await sleep(500);
  assert(await js(`!document.querySelector('#layer .gav') && location.hash==='#hoje'`), 'Voltar não fechou a gaveta');
  ok('Voltar fecha e mantém a rota');

  // A Hoje tem o próprio botão de menu no celular; usa o que está visível.
  await js(`[...document.querySelectorAll('[data-act=menu]')].find(b=>b.offsetWidth).focus()`);
  await js(`[...document.querySelectorAll('[data-act=menu]')].find(b=>b.offsetWidth).click()`); await sleep(400);
  await key('Escape'); await sleep(400);
  assert(await js(`!document.querySelector('#layer .gav')`), 'Esc não fechou');
  assert.equal(await js(`document.activeElement?.dataset?.act`), 'menu', 'foco não voltou ao botão de menu');
  ok('Esc fecha e devolve o foco');

  await click('[data-act=menu]'); await sleep(400);
  await click('#layer .gav [data-act=go][data-r=tarefas]'); await sleep(700);
  assert(await js(`location.hash==='#tarefas' && !document.querySelector('#layer .gav') && !(history.state&&history.state.mvLayer)`), 'navegação deixou camada');
  await js('history.back()'); await sleep(600);
  assert.equal(await js('location.hash'), '#hoje', 'Voltar depois de navegar não voltou para Hoje');
  ok('navega sem entrada fantasma');

  await js(`location.hash='hermes'`); await sleep(600);
  assert(await js(`(()=>{const b=document.querySelector('[data-act=fab]');return !b||b.hidden||getComputedStyle(b).display==='none'})()`), '+ visível no Hermes');
  await js(`location.hash='tarefas'`); await sleep(600);
  assert(await js(`(()=>{const b=document.querySelector('[data-act=fab]');return !!b&&!b.hidden&&/tarefa/i.test(b.getAttribute('aria-label')||'')})()`), '+ sem rótulo de tarefa');
  ok('+ contextual (some no Hermes, rotulado em Tarefas)');

  await c.size(1366, 860, false, 1); await sleep(800);
  assert(await js(`(()=>{const s=document.querySelector('.side');return !!s&&s.getBoundingClientRect().width>=240&&getComputedStyle(s).display!=='none'})()`), 'sem barra lateral fixa no desktop');
  ok('barra lateral fixa a 1366');

  assert.deepEqual(c.logs.filter(l => l.startsWith('EXC')), []);
  console.log('OK: gaveta');
} finally { c.close(); }
