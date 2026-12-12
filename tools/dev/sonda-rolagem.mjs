// Sonda: rolagem do chat ao enviar (celular). Registra scrollTop/scrollHeight de #hm-msgs e da página a cada 100 ms.
import { connect } from './cdp.mjs';
const BASE = 'http://127.0.0.1:8787';
const c = await connect(9333);
const esperar = async (expr, ms = 60000) => { const t0 = Date.now(); while (Date.now() - t0 < ms) { if (await c.js(expr).catch(() => false)) return true; await c.sleep(300); } return false; };
await c.size(390, 844, true, 2);
await c.go(`${BASE}/auth/dev`); await c.sleep(800);
await c.go(`${BASE}/?p=${Date.now()}#hermes`);
await esperar(`!!document.querySelector('[data-act="hmnew"]')`, 15000);
await c.click('[data-act="hmnew"]');
await esperar(`!!document.querySelector('#hm-input')`);
const longo = 'Responda com uma lista numerada de 1 a 25, uma linha por número, cada linha com uma frase curta. Sem ferramentas.';
await c.js(`document.querySelector('#hm-input').focus()`); await c.type(longo); await c.click('[data-act="hmsend"]');
await esperar(`!document.querySelector('.hm-msg.bot.live') && document.querySelectorAll('#hm-msgs .hm-msg.bot').length===1`, 120000);
await c.sleep(1500);
await c.js(`window.__log=[];window.__t=setInterval(()=>{const b=document.querySelector('#hm-msgs');window.__log.push([Math.round(performance.now()),b?Math.round(b.scrollTop):-1,b?b.scrollHeight:-1,b?b.clientHeight:-1,Math.round(scrollY),document.scrollingElement.scrollHeight])},100)`);
await c.js(`document.querySelector('#hm-input').focus()`); await c.type('Agora responda só: OK-2'); await c.click('[data-act="hmsend"]');
await esperar(`/OK-2/.test([...document.querySelectorAll('#hm-msgs .hm-msg.bot')].map(m=>m.innerText).join(' ')) && !document.querySelector('.hm-msg.bot.live')`, 90000);
await c.sleep(2500);
const log = await c.js('clearInterval(window.__t);window.__log');
let prev = null;
for (const l of log) { const k = l.slice(1).join(','); if (k !== prev) console.log(l.join('\t')); prev = k; }
await c.shot('scroll-probe');
c.close();
