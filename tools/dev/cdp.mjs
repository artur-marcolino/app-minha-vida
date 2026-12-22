// Driver mínimo do DevTools Protocol para o Edge sem janela (headless). Veja docs/OPERACAO.md, seção Testes.
import { writeFileSync, mkdirSync } from 'node:fs';
export async function connect(port = 9333) {
  let list;
  for (let i = 0; i < 40; i++) { try { list = await (await fetch(`http://127.0.0.1:${port}/json/list`)).json(); if (list.find(t => t.type === 'page')) break; } catch {} await new Promise(r => setTimeout(r, 250)); }
  const pg = list.find(t => t.type === 'page');
  const ws = new WebSocket(pg.webSocketDebuggerUrl);
  await new Promise(r => ws.onopen = r);
  let id = 0; const pend = new Map(); const logs = [];
  ws.onmessage = e => { const m = JSON.parse(e.data); if (m.id && pend.has(m.id)) { const p = pend.get(m.id); pend.delete(m.id); m.error ? p.rej(new Error(JSON.stringify(m.error))) : p.res(m.result); }
    else if (m.method === 'Runtime.exceptionThrown') logs.push('EXC ' + (m.params.exceptionDetails.exception?.description || m.params.exceptionDetails.text));
    else if (m.method === 'Runtime.consoleAPICalled' && ['error', 'warning'].includes(m.params.type)) logs.push(m.params.type + ' ' + m.params.args.map(a => a.value ?? a.description).join(' ')); };
  const send = (method, params = {}) => new Promise((res, rej) => { const i = ++id; pend.set(i, { res, rej }); ws.send(JSON.stringify({ id: i, method, params })); });
  await send('Runtime.enable'); await send('Page.enable');
  const sleep = ms => new Promise(r => setTimeout(r, ms));
  const api = {
    send, logs, sleep,
    async size(w, h, mobile = false, dpr = 1) { await send('Emulation.setDeviceMetricsOverride', { width: w, height: h, deviceScaleFactor: dpr, mobile }); await send('Emulation.setTouchEmulationEnabled', { enabled: mobile, maxTouchPoints: mobile ? 5 : 1 }); },
    async go(url) { await send('Page.navigate', { url }); await sleep(1800); },
    async js(expr) { const r = await send('Runtime.evaluate', { expression: expr, awaitPromise: true, returnByValue: true }); if (r.exceptionDetails) throw new Error(r.exceptionDetails.exception?.description || r.exceptionDetails.text); return r.result.value; },
    async shot(name, full = false) { const p = {}; if (full) { const m = await send('Page.getLayoutMetrics'); } const r = await send('Page.captureScreenshot', { format: 'jpeg', quality: 80, ...p }); mkdirSync(new URL('./shots/', import.meta.url), { recursive: true }); writeFileSync(new URL('./shots/' + name + '.jpg', import.meta.url), Buffer.from(r.data, 'base64')); },
    async click(sel) { await api.js(`(()=>{const e=document.querySelector(${JSON.stringify(sel)});if(!e)throw new Error('no '+${JSON.stringify(sel)});e.click()})()`); await sleep(500); },
    async tapXY(x, y) { await send('Input.dispatchTouchEvent', { type: 'touchStart', touchPoints: [{ x, y }] }); await send('Input.dispatchTouchEvent', { type: 'touchEnd', touchPoints: [] }); await sleep(400); },
    async swipe(x, y, dx, dy = 0, steps = 10) { await send('Input.dispatchTouchEvent', { type: 'touchStart', touchPoints: [{ x, y }] }); for (let i = 1; i <= steps; i++) { await send('Input.dispatchTouchEvent', { type: 'touchMove', touchPoints: [{ x: x + dx * i / steps, y: y + dy * i / steps }] }); await sleep(16); } await send('Input.dispatchTouchEvent', { type: 'touchEnd', touchPoints: [] }); await sleep(600); },
    async key(key, mods = 0) { const code = key.length === 1 ? 'Key' + key.toUpperCase() : key; await send('Input.dispatchKeyEvent', { type: 'keyDown', key, code, modifiers: mods, windowsVirtualKeyCode: key.length === 1 ? key.toUpperCase().charCodeAt(0) : ({ Escape: 27, Enter: 13, ArrowDown: 40, ArrowUp: 38 })[key] }); await send('Input.dispatchKeyEvent', { type: 'keyUp', key, code, modifiers: mods }); await sleep(300); },
    async type(text) { await send('Input.insertText', { text }); await sleep(200); },
    close() { ws.close(); },
  };
  return api;
}

// Escolhe o Hermes na conversa aberta e para o teste se não conseguir. As ferramentas da Rami gravam no app de produção,
// mesmo com o servidor local: pedido de teste com ações nunca pode cair nela por engano.
export async function falarComHermes(c) {
  const b = `document.querySelector('[data-act="hmcom"][data-v="hermes"]')`;
  for (let i = 0; i < 60 && !await c.js(`!!${b}`); i++) await c.sleep(150);
  await c.js(`${b}?.click()`); await c.sleep(200);
  if (!await c.js(`${b}?.getAttribute('aria-pressed') === 'true'`)) throw new Error('O Hermes não ficou selecionado; teste interrompido para não mexer nos dados do dono.');
}
