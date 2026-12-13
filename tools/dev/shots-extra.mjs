// Capturas extras: página do agente ZZZ, sessão de estudo e nota aberta (dist estático 8799, sem login).
import { connect } from './cdp.mjs';
const c = await connect();
const { js, send, sleep } = c;
const pre = process.argv[2] || 'extra';
await c.size(390, 844, true, 2);
await send('Network.enable');
await send('Network.setBypassServiceWorker', { bypass: true });
await send('Emulation.setEmulatedMedia', { features: [{ name: 'prefers-reduced-motion', value: 'reduce' }] });
await send('Page.addScriptToEvaluateOnNewDocument', { source: `if (location.origin === 'http://127.0.0.1:8799') { const o = window.fetch.bind(window); window.fetch = async (r, x) => { const p = new URL(r.url || r, location.href).pathname; if (p === '/api/me') return Response.json({ email: 'demo@example.invalid', name: 'Teste' }); if (p.startsWith('/api/')) return Response.json({}, { status: 404 }); return o(r, x); }; }` });
await c.go('http://127.0.0.1:8799/?teste=ux#zzz');
await send('Page.reload', { ignoreCache: true });
await sleep(1800);
const ag = await js(`(()=>{const b=document.querySelector('[data-act="zag"]');if(!b)return false;b.click();return true})()`);
await sleep(1500);
console.log('agente', ag);
if (ag) { await c.shot(`${pre}-agente`); await js('history.back()'); await sleep(600); }
await js(`location.hash='estudos'`); await sleep(800);
const ex = await js(`(()=>{const b=[...document.querySelectorAll('button')].find(b=>/exemplo/i.test(b.textContent));if(!b)return false;b.click();return true})()`);
await sleep(1200);
console.log('exemplo', ex);
await c.shot(`${pre}-estudos-baralho`);
const st = await js(`(()=>{const b=[...document.querySelectorAll('button')].find(b=>/^\\s*Estudar/i.test(b.textContent));if(!b)return false;b.click();return true})()`);
await sleep(1200);
console.log('estudar', st);
if (st) {
  await c.shot(`${pre}-estudo-pergunta`);
  await js(`(()=>{const b=[...document.querySelectorAll('button')].find(b=>/Mostrar|resposta/i.test(b.textContent));b&&b.click()})()`); await sleep(700);
  await c.shot(`${pre}-estudo-resposta`);
  await js('history.back()'); await sleep(600);
}
await js(`location.hash='notas'`); await sleep(800);
await js(`document.querySelector('[data-act="note"],[data-act="nopen"],.nrow,.nt-row')?.click()`); await sleep(1000);
await c.shot(`${pre}-nota`);
console.log('logs', JSON.stringify(c.logs.slice(0, 6)));
c.close();
