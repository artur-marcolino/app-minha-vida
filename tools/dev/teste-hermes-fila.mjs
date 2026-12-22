// "Trabalhando", etapas e fila (servidor local + Hermes de verdade; Edge sem janela na 9333).
// Manda uma tarefa longa, mais duas mensagens que entram na fila, tira uma da fila, "fecha o app" (limpa a sessão e
// abre de novo) e confere que tudo volta: conversa aberta, bloco Trabalhando com etapas, fila. No fim a segunda
// mensagem é respondida sozinha, sem nada repetido e sem a que foi tirada da fila.
import { connect, falarComHermes } from './cdp.mjs';
const BASE = 'http://127.0.0.1:8787';
let fails = 0;
const ok = (cond, msg) => { console.log((cond ? 'OK   ' : 'FALHA') + ' ' + msg); if (!cond) fails++; };
const esperar = async (c, expr, ms = 60000) => { const t0 = Date.now(); while (Date.now() - t0 < ms) { if (await c.js(expr).catch(() => false)) return true; await c.sleep(400); } return false; };
const bots = `[...document.querySelectorAll('#hm-msgs .hm-msg.bot')].map(m=>m.innerText).join(' ')`;
const conta = (c, s) => c.js(`(${bots}).split(${JSON.stringify(s)}).length - 1`);
const digitar = async (c, t) => { await c.js(`document.querySelector('#hm-input').focus()`); await c.type(t); await c.click('[data-act="hmsend"]'); await c.sleep(800); };

const c = await connect(9333);
try {
  await c.send('Page.addScriptToEvaluateOnNewDocument', { source: `window.__csp=[];document.addEventListener('securitypolicyviolation',e=>window.__csp.push(e.violatedDirective+' '+e.blockedURI))` });
  await c.size(390, 844, true, 2);
  await c.go(`${BASE}/auth/dev`); await c.sleep(1000);
  await c.go(`${BASE}/?f=${Date.now()}#hermes`);
  await esperar(c, `!!document.querySelector('[data-act="hmnew"]')`, 15000);
  await c.click('[data-act="hmnew"]');
  await esperar(c, `!!document.querySelector('#hm-input')`, 15000);
  await falarComHermes(c);
  await digitar(c, 'Teste de fila. Rode no terminal `sleep 9`, depois rode de novo `sleep 9`, e no fim responda exatamente: PRIMEIRA-OK');
  ok(await esperar(c, `!!document.querySelector('.hm-work .hm-work-t')`, 15000), 'Bloco "Trabalhando" com cronômetro');
  ok(await esperar(c, `document.querySelectorAll('.hm-work .hm-step').length >= 1`, 40000), 'Etapas aparecem ao vivo');
  const t1 = await c.js(`document.querySelector('.hm-work-t').innerText`); await c.sleep(2100);
  ok(t1 !== await c.js(`document.querySelector('.hm-work-t').innerText`), 'Cronômetro anda');
  await digitar(c, 'Responda exatamente: SEGUNDA-OK');
  await digitar(c, 'Responda exatamente: TERCEIRA-NAO');
  ok(await esperar(c, `document.querySelectorAll('.hm-fila-i').length === 2`, 10000), 'Duas mensagens na fila');
  await c.shot('fila-1-trabalhando');
  await c.js(`document.querySelectorAll('[data-act="hmfilax"]')[1].click()`);
  ok(await esperar(c, `document.querySelectorAll('.hm-fila-i').length === 1`, 10000), 'Tirar da fila funciona');
  // "fecha o app": sessão do navegador apagada e página aberta de novo
  await c.js(`sessionStorage.clear()`);
  await c.go(`${BASE}/?f2=${Date.now()}#hermes`);
  ok(await esperar(c, `!!document.querySelector('.hm-work')`, 20000), 'Depois de fechar e abrir, a conversa volta trabalhando');
  ok(await esperar(c, `document.querySelectorAll('.hm-work .hm-step').length >= 1`, 20000), 'Etapas voltam');
  ok(await esperar(c, `document.querySelectorAll('.hm-fila-i').length === 1`, 20000), 'Fila volta (1 mensagem)');
  ok(await esperar(c, `[...document.querySelectorAll('.hm-step.ok .hm-step-d')].some(e => e.innerText !== '0:00')`, 30000), 'Etapas refeitas mantêm a duração real');
  // app em segundo plano com a conexão caída, depois volta
  await c.send('Network.enable');
  await c.send('Network.emulateNetworkConditions', { offline: true, latency: 0, downloadThroughput: -1, uploadThroughput: -1 });
  await c.sleep(4000);
  await c.send('Network.emulateNetworkConditions', { offline: false, latency: 0, downloadThroughput: -1, uploadThroughput: -1 });
  await c.js(`document.dispatchEvent(new Event('visibilitychange'))`);
  ok(await esperar(c, `!!document.querySelector('.hm-work') && !document.querySelector('.hm-merr')`, 10000), 'Depois de voltar do segundo plano continua trabalhando, sem erro');
  await c.shot('fila-2-reaberto');
  await c.js(`document.querySelector('[data-act="hmback"]')?.click()`); await c.sleep(600);
  ok(await esperar(c, `/Trabalhando/.test(document.querySelector('#hm-clist').innerText)`, 8000), 'Lista mostra "Trabalhando": ' + JSON.stringify(await c.js(`(document.querySelector('.hm-cwork')||{}).innerText`)));
  await c.shot('fila-3-lista');
  await c.js(`document.querySelector('#hm-clist [data-act="hmopen"]').click()`); await c.sleep(1500);
  ok(await esperar(c, `/PRIMEIRA-OK/.test(${bots})`, 120000), 'Primeira resposta chega');
  ok(await esperar(c, `/SEGUNDA-OK/.test(${bots}) && !document.querySelector('.hm-msg.bot.live')`, 120000), 'Segunda (da fila) é respondida sozinha');
  ok(await esperar(c, `document.querySelectorAll('.hm-fila-i').length === 0`, 10000), 'Fila vazia no fim');
  await c.sleep(2500);
  ok(await conta(c, 'PRIMEIRA-OK') === 1 && await conta(c, 'SEGUNDA-OK') === 1, 'Nada repetido');
  ok(!(await c.js(`/TERCEIRA-NAO/.test(document.querySelector('#hm-msgs').innerText)`)), 'A tirada da fila não foi respondida');
  ok(await c.js(`/Responda exatamente: SEGUNDA-OK/.test([...document.querySelectorAll('#hm-msgs .hm-msg.me')].map(m=>m.innerText).join(' '))`), 'Mensagem da fila aparece como do dono');
  await c.shot('fila-4-fim');
  ok(!(await c.js('window.__csp')).length, 'Sem violações de CSP');
  ok(!c.logs.filter(l => l.startsWith('EXC')).length, 'Sem exceções JS ' + JSON.stringify(c.logs.slice(0, 3)));
} catch (e) { fails++; console.log('ERRO', e.message); }
c.close();
console.log(fails ? `\n${fails} falha(s)` : '\ntudo certo');
process.exit(fails ? 1 : 0);
