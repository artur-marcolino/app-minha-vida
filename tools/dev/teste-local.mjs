// Teste ponta a ponta do chat local (local.html) com o Ollama de verdade: servidor local 127.0.0.1:8787 com
// DEV_LOGIN=1 e OLLAMA_URL no .dev.vars; Edge sem janela na 9333 (ESTELA_CDP muda). Capturas em tools/dev/shots/local-*.jpg.
// Usa o modelo pequeno (llama3.2:3b) para ser rápido; apaga a conversa no fim.
import { connect } from './cdp.mjs';

const BASE = process.env.ESTELA_BASE || 'http://127.0.0.1:8787';
let fails = 0;
const ok = (cond, msg) => { console.log((cond ? 'OK   ' : 'FALHA') + ' ' + msg); if (!cond) fails++; };
const esperar = async (c, expr, ms = 60000) => { const t0 = Date.now(); while (Date.now() - t0 < ms) { if (await c.js(expr).catch(() => false)) return true; await c.sleep(300); } return false; };

const c = await connect(Number(process.env.ESTELA_CDP || 9333));
try {
  await c.send('Page.addScriptToEvaluateOnNewDocument', { source: `window.__csp=[];document.addEventListener('securitypolicyviolation',e=>window.__csp.push(e.violatedDirective+' '+e.blockedURI))` });
  await c.go(`${BASE}/auth/dev`);
  await c.sleep(1200);
  await c.size(390, 844, true, 2);
  if (process.env.ESCURO) await c.send('Emulation.setEmulatedMedia', { features: [{ name: 'prefers-color-scheme', value: 'dark' }] });

  // atalho na lista de conversas da Estela
  await c.go(`${BASE}/?t=${Date.now()}#hermes`);
  await esperar(c, `!!document.querySelector('[data-act="hmhist"], .hm-local-link')`, 15000);
  const link = await c.js(`(()=>{const a=document.querySelector('.hm-local-link');return a?a.getAttribute('href'):''})()`);
  ok(link === '/local.html', 'Atalho "Chat local" existe na lista de conversas da Estela');

  await c.go(`${BASE}/local.html`);
  ok(await esperar(c, `/Chat local/.test(document.body.innerText)`, 10000), 'Página do chat local abre');
  ok(await esperar(c, `!/fora do ar/.test(document.body.innerText) && !/Carregando/.test(document.body.innerText)`, 10000), 'Computador aparece online');
  await c.shot('local-1-lista');

  await c.click('[data-a="nova"]');
  ok(await esperar(c, `!!document.querySelector('#lc-txt')`, 10000), 'Conversa nova abre com campo de texto');
  const id = await c.js(`location.hash.slice(3)`);
  // troca para o modelo pequeno pelo menu
  await c.click('[data-a="menu"]');
  ok(await esperar(c, `document.querySelectorAll('[data-a="modelo"]').length===2`, 5000), 'Menu mostra os dois modelos');
  await c.shot('local-2-menu');
  await c.click('[data-a="modelo"][data-m="llama3.2:3b"]');
  ok(await esperar(c, `/Llama 3B/.test(document.querySelector('.lc-top').innerText)`, 5000), 'Modelo trocado para Llama 3B');

  await c.js(`document.querySelector('#lc-txt').focus()`);
  await c.type('Diga só "oi, tudo certo" e mais nada.');
  ok(await c.js(`!document.querySelector('#lc-env').disabled`), 'Botão enviar habilita com texto');
  await c.click('#lc-env');
  ok(await esperar(c, `!!document.querySelector('.lc-estrelas') || !!document.querySelector('.lc-cursor')`, 8000), 'Mostra que está pensando');
  ok(await esperar(c, `!!document.querySelector('.lc-cursor')`, 120000), 'Texto chega em fluxo');
  await c.shot('local-3-fluxo');
  ok(await esperar(c, `!document.querySelector('#lc-vivo') && document.querySelectorAll('.lc-msg.modelo').length===1`, 180000), 'Resposta termina');
  const resp = await c.js(`document.querySelector('.lc-msg.modelo').innerText`);
  ok(/oi/i.test(resp), `Resposta faz sentido: "${resp.slice(0, 60)}"`);
  await c.shot('local-4-resposta');

  // a resposta ficou gravada no servidor
  await c.sleep(800);
  const salvo = await c.js(`fetch('/api/local/conversas/${id}').then(r=>r.json()).then(b=>b.conversa.msgs.length)`);
  ok(salvo === 2, `Servidor gravou pergunta e resposta (${salvo})`);

  // recarregar a página mantém a conversa
  await c.go(`${BASE}/local.html?t=${Date.now()}#c=${id}`);
  ok(await esperar(c, `document.querySelectorAll('.lc-msg').length===2`, 10000), 'Recarregar mantém a conversa');
  const overflow = await c.js(`[...document.querySelectorAll('body *')].filter(e=>e.scrollWidth>e.clientWidth+1 && getComputedStyle(e).overflowX!=='auto' && !['PRE','CODE','TEXTAREA','H1'].includes(e.tagName)).map(e=>e.className).slice(0,5)`);
  ok(!overflow.length, 'Nada cortado na largura 390 ' + JSON.stringify(overflow));

  // apagar
  await c.send('Page.addScriptToEvaluateOnNewDocument', { source: `window.confirm=()=>true` });
  await c.js(`window.confirm=()=>true`);
  await c.click('[data-a="menu"]');
  await c.click('[data-a="apagar"]');
  ok(await esperar(c, `!document.querySelector('#lc-txt')`, 5000), 'Apagar volta para a lista');
  const existe = await c.js(`fetch('/api/local/conversas/${id}').then(r=>r.status)`);
  ok(existe === 404, 'Conversa apagada no servidor');
  const csp = await c.js(`window.__csp`);
  ok(!csp.length, 'Sem violação de CSP ' + JSON.stringify(csp));
} finally {
  await c.send('Emulation.clearDeviceMetricsOverride').catch(() => { });
  c.close && c.close();
}
console.log(fails ? `${fails} falha(s)` : 'tudo certo');
process.exit(fails ? 1 : 0);
