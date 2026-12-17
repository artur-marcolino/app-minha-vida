// Hoje → Modelo → Uso dos planos: a leitura antiga deve ser atualizada na tela Planos.
// Execute após npm run build, com Edge descartável em 9333 e python -m http.server 8799 --bind 127.0.0.1 --directory dist.
import { strict as assert } from 'node:assert';
import { connect } from './cdp.mjs';

const c = await connect();
const { js, send, sleep } = c;
const agora = Date.now();
const plano = (usado, coletado) => ({
  coletado: new Date(coletado).toISOString(),
  planos: [{ id: 'claude', nome: 'Claude (Hermes)', janelas: [{ id: '5h', nome: 'Sessão (5 h)', usado, renova: new Date(agora + 3 * 36e5).toISOString() }] }],
});
const antigo = { online: true, uso: plano(74, agora - 864e5) };
const novo = { online: true, uso: plano(3.5, agora - 6e4) };
try {
  await c.size(390, 844, true, 2);
  await send('Network.enable');
  await send('Network.setBypassServiceWorker', { bypass: true });
  await send('Network.setCacheDisabled', { cacheDisabled: true });
  await send('Page.addScriptToEvaluateOnNewDocument', { source: `
    if (location.origin === 'http://127.0.0.1:8799') {
      if (!sessionStorage.getItem('semeado')) {
        localStorage.setItem('mv.hermes.uso', ${JSON.stringify(JSON.stringify(antigo))});
        sessionStorage.setItem('semeado', '1');
      }
      window.__statusPedidos = 0;
      const original = window.fetch.bind(window);
      window.fetch = async (req, opts) => {
        const path = new URL(req.url || req, location.href).pathname;
        if (path === '/api/me') return Response.json({ email: 'demo@example.invalid', name: 'Teste' });
        if (path === '/api/hermes/status') { window.__statusPedidos++; return Response.json(${JSON.stringify(novo)}); }
        if (path.startsWith('/api/')) return Response.json({}, { status: 404 });
        return original(req, opts);
      };
    }` });
  await c.go('http://127.0.0.1:8799/?teste=ux&u=' + agora + '#hoje');
  await sleep(1800);
  await js(`document.querySelector('[data-act=hmmodelos]').click()`); await sleep(500);
  assert.equal(await js('window.__statusPedidos'), 1, 'uma consulta ao abrir Modelo');
  await js(`document.querySelector('#layer [data-act=hmplanosgo]').click()`); await sleep(2200);
  const texto = await js(`document.querySelector('#main').innerText`);
  const pedidos = await js('window.__statusPedidos');
  assert(pedidos >= 1 && pedidos <= 2, 'mais de uma consulta por tela: ' + pedidos);
  assert(texto.includes('5h ' + Math.round(novo.uso.planos[0].janelas[0].usado) + '%') && !/74%/.test(texto), 'Planos ficou com a leitura antiga: ' + JSON.stringify(texto));
  console.log('OK: Planos troca a leitura antiga pela nova');
  await sleep(3000);
  assert.equal(await js('window.__statusPedidos'), pedidos, 'pedidos de status repetidos (laço)');
  console.log('OK: no máximo uma consulta por tela, sem laço');
  assert.deepEqual(c.logs.filter(l => l.startsWith('EXC')), [], 'exceções na página');
} finally {
  c.close();
}
