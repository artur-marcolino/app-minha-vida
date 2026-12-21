// KŌBŌ 98 · foto da tela de entrada (sem conta): node tools/dev/k98/boot.mjs <prefixo> [larguras] [espera-ms]
import { connect } from '../cdp.mjs';
const pre = process.argv[2] || 'boot';
const larguras = (process.argv[3] || '390,1440').split(',').map(Number);
const espera = +(process.argv[4] || 5200);
const PORTA = +(process.env.K98_PORTA || 8799), CDP = +(process.env.K98_CDP || 9333);
const c = await connect(CDP);
try {
  await c.send('Network.enable');
  await c.send('Network.setBypassServiceWorker', { bypass: true });
  await c.send('Emulation.setEmulatedMedia', { features: [{ name: 'prefers-reduced-motion', value: 'no-preference' }] });
  await c.send('Page.addScriptToEvaluateOnNewDocument', { source: `
    if (location.origin === 'http://127.0.0.1:${PORTA}') {
      try { localStorage.clear(); } catch {}
      const original = window.fetch.bind(window);
      window.fetch = async (req, opts) => {
        const path = new URL(req.url || req, location.href).pathname;
        if (path.startsWith('/api/')) return Response.json({ erro: 'login' }, { status: 401 });
        return original(req, opts);
      };
    }` });
  for (const w of larguras) {
    await c.size(w, w >= 1000 ? 900 : 844, w < 1000, w < 1000 ? 2 : 1);
    await c.go(`http://127.0.0.1:${PORTA}/?erro=acesso`);
    await c.sleep(espera);
    await c.shot(`${pre}-${w}`);
    console.log(w, await c.js(`JSON.stringify({gate:!!document.querySelector('.k-boot'),rolagem:document.querySelector('.k-boot')?.scrollHeight>innerHeight,asc:document.querySelector('.k-boot .asc')?.getBoundingClientRect().width})`));
  }
} finally { c.close(); }
