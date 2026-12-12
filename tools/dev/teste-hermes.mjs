// Teste ponta a ponta da aba Hermes (servidor local 127.0.0.1:8787 com DEV_LOGIN=1 e HERMES_URL apontando para o
// Hermes de verdade no computador; Edge sem janela na 9333). Capturas em tools/dev/shots/hermes-*.jpg.
// Durante a resposta, uma tarefa é criada pela rota do agente (como o Hermes faria) para conferir o cartão de mudança
// e a tarefa aparecendo na aba Tarefas.
import { connect } from './cdp.mjs';
import { readFileSync } from 'node:fs';

const BASE = 'http://127.0.0.1:8787';
const TOKEN = (readFileSync(new URL('../../.dev.vars', import.meta.url), 'utf8').match(/^AGENT_TOKEN=(.+)$/m) || [])[1]?.trim();
let fails = 0;
const ok = (cond, msg) => { console.log((cond ? 'OK   ' : 'FALHA') + ' ' + msg); if (!cond) fails++; };
const esperar = async (c, expr, ms = 60000) => { const t0 = Date.now(); while (Date.now() - t0 < ms) { if (await c.js(expr).catch(() => false)) return true; await c.sleep(400); } return false; };

const c = await connect(9333);
try {
  await c.send('Page.addScriptToEvaluateOnNewDocument', { source: `window.__csp=[];document.addEventListener('securitypolicyviolation',e=>window.__csp.push(e.violatedDirective+' '+e.blockedURI))` });
  await c.size(1280, 900, false, 1);
  await c.go(`${BASE}/auth/dev`);
  await c.sleep(1500);

  // 1. aba Hermes: status e uso dos planos
  await c.go(`${BASE}/?h=1#hermes`);
  ok(await esperar(c, `!!document.querySelector('.hm-bar-f') || /Ainda sem leitura/.test(document.body.innerText)`, 15000), 'Painel de uso dos planos aparece');
  ok(await esperar(c, `/Online/.test(document.body.innerText)`, 15000), 'Hermes aparece como online');
  const pcts = await c.js(`[...document.querySelectorAll('#main')].map(e=>e.innerText.match(/\\d+(,\\d)?%/g)||[]).flat().length`);
  ok(pcts >= 2, `Percentuais visíveis no painel (${pcts})`);
  await c.shot('hermes-1-desktop');

  // 2. nova conversa e envio
  await c.click('[data-act="hmnew"]');
  ok(await esperar(c, `!!document.querySelector('#hm-input')`, 15000), 'Conversa nova aberta com campo de texto');
  await c.js(`(()=>{const i=document.querySelector('#hm-input');i.focus();return 1})()`);
  await c.type('Responda só com o número, sem usar ferramentas: quanto é 6 vezes 7? Antes de responder, espere uns segundos pensando.');
  const desde = Date.now();
  await c.click('[data-act="hmsend"]');
  // enquanto o Hermes responde, uma mudança pelo caminho do agente
  const r = await fetch(`${BASE}/api/agente/dados/tasks`, { method: 'POST', headers: { authorization: 'Bearer ' + TOKEN, 'content-type': 'application/json' }, body: JSON.stringify({ titulo: 'Tarefa criada pelo teste do Hermes', prioridade: 2 }) });
  ok(r.status === 201, 'Tarefa criada pela rota do agente durante a resposta');
  ok(await esperar(c, `/\\b42\\b/.test([...document.querySelectorAll('.hm-msg, .hm-bubble, [class*="hm-"]')].map(e=>e.innerText).join(' '))`, 90000), 'Resposta "42" chegou ao vivo');
  ok(await esperar(c, `/Tarefa criada pelo teste do Hermes/.test(document.body.innerText)`, 20000), 'Cartão de mudança mostra a tarefa criada');
  await c.sleep(800);
  await c.shot('hermes-2-conversa');

  // 3. a tarefa aparece na aba Tarefas (dados recarregados do servidor)
  await c.js(`location.hash='#tarefas'`);
  ok(await esperar(c, `/Tarefa criada pelo teste do Hermes/.test(document.querySelector('#main').innerText)`, 15000), 'Tarefa nova aparece na aba Tarefas');

  // 4. histórico depois de recarregar
  await c.go(`${BASE}/?h=2#hermes`);
  await esperar(c, `!!document.querySelector('[data-act="hmopen"]')`, 15000);
  await c.click('[data-act="hmopen"]');
  ok(await esperar(c, `/6 vezes 7/.test(document.body.innerText) && /\\b42\\b/.test(document.body.innerText)`, 15000), 'Histórico da conversa volta depois de recarregar');

  // 5. celular 390 px: Hoje com o cartão de planos, e a conversa
  await c.size(390, 844, true, 2);
  await c.go(`${BASE}/?h=3#hoje`);
  ok(await esperar(c, `/Planos de IA/.test(document.body.innerText)`, 15000), 'Cartão "Planos de IA" na tela Hoje');
  await c.shot('hermes-3-hoje-celular');
  await c.go(`${BASE}/?h=4#hermes`);
  await c.sleep(2500);
  await c.shot('hermes-4-lista-celular');
  await esperar(c, `!!document.querySelector('[data-act="hmopen"]')`, 15000);
  await c.click('[data-act="hmopen"]');
  await c.sleep(1500);
  await c.shot('hermes-5-conversa-celular');
  const over = await c.js(`document.documentElement.scrollWidth > innerWidth + 1`);
  ok(!over, 'Sem rolagem horizontal no celular');

  const csp = await c.js(`window.__csp`);
  ok(!csp.length, 'Nenhuma violação de CSP ' + (csp.length ? JSON.stringify(csp) : ''));
  const errs = c.logs.filter(l => !/favicon|net::ERR_ABORTED/.test(l));
  ok(!errs.length, 'Sem erros no console ' + (errs.length ? JSON.stringify(errs.slice(0, 5)) : ''));
} catch (e) {
  console.error('ERRO', e.message); fails++;
} finally {
  c.close();
}
console.log(fails ? `\n${fails} falha(s).` : '\ntudo certo.');
process.exit(fails ? 1 : 0);
