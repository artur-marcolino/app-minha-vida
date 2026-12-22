// Reprodução: resposta duplicada / erro que some. Envia uma mensagem que demora (com ferramentas), recarrega a página
// no meio, alterna de aba algumas vezes e simula voltar do segundo plano. No fim, a tela tem de bater com o servidor:
// mesmo número de respostas do Hermes, nenhum texto repetido, nenhuma bolha "ao vivo" sobrando, nenhum erro.
import { connect, falarComHermes } from './cdp.mjs';

const BASE = 'http://127.0.0.1:8787';
let fails = 0;
const ok = (cond, msg) => { console.log((cond ? 'OK   ' : 'FALHA') + ' ' + msg); if (!cond) fails++; };
const esperar = async (c, expr, ms = 60000) => { const t0 = Date.now(); while (Date.now() - t0 < ms) { if (await c.js(expr).catch(() => false)) return true; await c.sleep(400); } return false; };

const c = await connect(9333);
try {
  await c.size(390, 844, true, 2);
  await c.go(`${BASE}/auth/dev`);
  await c.sleep(1200);
  await c.go(`${BASE}/?r=${Date.now()}#hermes`);
  await esperar(c, `!!document.querySelector('[data-act="hmnew"]')`, 15000);
  await c.click('[data-act="hmnew"]');
  await esperar(c, `!!document.querySelector('#hm-input')`, 15000);
  await falarComHermes(c);
  await c.js(`document.querySelector('#hm-input').focus()`);
  await c.type('Teste técnico. Primeiro escreva uma frase curta dizendo que vai esperar. Depois rode no terminal o comando `sleep 6` duas vezes, uma de cada vez. No fim responda exatamente: FIM-DO-TESTE');
  await c.click('[data-act="hmsend"]');
  await esperar(c, `!!document.querySelector('.hm-msg.bot.live')`, 15000);
  await c.sleep(3500);
  // volta do segundo plano no celular: a página é recarregada no meio da resposta
  await c.go(`${BASE}/?r=${Date.now()}#hermes`);
  await c.sleep(300);
  // troca de aba e volta, e a página "volta a ficar visível", várias vezes seguidas
  for (let i = 0; i < 3; i++) {
    await c.js(`location.hash='#hoje'`); await c.sleep(150);
    await c.js(`location.hash='#hermes'`); await c.sleep(150);
    await c.js(`document.dispatchEvent(new Event('visibilitychange'))`);
  }
  ok(await esperar(c, `/FIM-DO-TESTE/.test(document.querySelector('#hm-msgs')?.innerText||'') && !document.querySelector('.hm-msg.bot.live')`, 150000), 'Resposta terminou na tela');
  await c.sleep(2500);
  console.log('bolhas:', JSON.stringify(await c.js(`[...document.querySelectorAll('#hm-msgs .hm-msg')].map(m => m.className + ' ' + m.dataset.mid + ' | ' + m.innerText.slice(0, 60))`)));
  const tela = await c.js(`[...document.querySelectorAll('#hm-msgs .hm-msg')].map(m => ({ bot: m.classList.contains('bot'), live: m.classList.contains('live'), t: (m.querySelector('.hm-mtxt')?.innerText || '').trim(), erro: m.querySelector('.hm-merr')?.innerText || '' }))`);
  const conv = await c.js(`fetch('/api/hermes/conversas').then(r=>r.json()).then(j=>j.conversas[0].id)`);
  const srv = await c.js(`fetch('/api/hermes/conversas/${conv}/mensagens').then(r=>r.json())`);
  const srvBot = srv.mensagens.filter(m => m.papel === 'hermes' && m.texto.trim()).map(m => m.texto.trim());
  const telaBot = tela.filter(m => m.bot && m.t).map(m => m.t);
  console.log('servidor:', JSON.stringify(srvBot).slice(0, 400));
  console.log('tela    :', JSON.stringify(telaBot).slice(0, 400));
  const fim = (telaBot.join('\n').match(/FIM-DO-TESTE/g) || []).length;
  ok(fim === 1, `"FIM-DO-TESTE" aparece uma vez só na tela (${fim})`);
  ok(!tela.some(m => m.live), 'Nenhuma bolha ao vivo sobrando');
  ok(!tela.some(m => m.erro), 'Nenhum erro na tela ' + JSON.stringify(tela.filter(m => m.erro).map(m => m.erro)));
  const norm = s => s.replace(/\s+/g, ' ').trim();
  ok(norm(telaBot.join(' ')) === norm(srvBot.join(' ')) || norm(telaBot.join(' ')).length <= norm(srvBot.join(' ')).length + 5, 'Texto da tela não tem nada além do que está no servidor');
  // recarregar de novo dá o mesmo resultado
  await c.go(`${BASE}/?r=${Date.now()}#hermes`);
  await esperar(c, `/FIM-DO-TESTE/.test(document.querySelector('#hm-msgs')?.innerText||'')`, 15000);
  await c.sleep(2000);
  const fim2 = await c.js(`[...document.querySelectorAll('#hm-msgs .hm-msg.bot')].map(m=>m.innerText).join(' ').split('FIM-DO-TESTE').length - 1`);
  ok(fim2 === 1, 'Depois de recarregar, continua uma vez só (' + fim2 + ')');
  if (fim2 !== 1) console.log('tela depois de recarregar:', JSON.stringify(await c.js(`[...document.querySelectorAll('#hm-msgs .hm-msg')].map(m => m.className + ' | ' + m.innerText.slice(0, 80))`)));

  // 2. internet cai no meio da resposta e volta: nada de erro, sem repetir texto
  await c.click('[data-act="hmnew"]');
  await esperar(c, `!!document.querySelector('#hm-input') && !document.querySelector('#hm-msgs .hm-msg')`, 15000);
  await falarComHermes(c);
  await c.js(`document.querySelector('#hm-input').focus()`);
  await c.type('Teste técnico 2. Escreva uma frase curta, depois rode no terminal `sleep 8` e no fim responda exatamente: FIM-DOIS');
  await c.click('[data-act="hmsend"]');
  await esperar(c, `!!document.querySelector('.hm-msg.bot.live')`, 15000);
  await c.sleep(2500);
  await c.send('Network.enable');
  await c.send('Network.emulateNetworkConditions', { offline: true, latency: 0, downloadThroughput: -1, uploadThroughput: -1 });
  await c.sleep(7000);
  const durante = await c.js(`({ err: !!document.querySelector('.hm-merr'), reconn: !!document.querySelector('.hm-reconn') })`);
  console.log('sem internet:', JSON.stringify(durante));
  ok(!durante.err, 'Sem internet não vira erro');
  await c.send('Network.emulateNetworkConditions', { offline: false, latency: 0, downloadThroughput: -1, uploadThroughput: -1 });
  await c.js(`dispatchEvent(new Event('online'))`);
  ok(await esperar(c, `/FIM-DOIS/.test([...document.querySelectorAll('#hm-msgs .hm-msg.bot')].map(m=>m.innerText).join(' ')) && !document.querySelector('.hm-msg.bot.live')`, 120000), 'Depois que a internet volta, a resposta termina');
  await c.sleep(2000);
  const n2 = await c.js(`[...document.querySelectorAll('#hm-msgs .hm-msg.bot')].map(m=>m.innerText).join(' ').split('FIM-DOIS').length - 1`);
  ok(n2 === 1, 'FIM-DOIS uma vez só (' + n2 + ')');
  ok(!(await c.js(`!!document.querySelector('.hm-merr')`)), 'Nenhum erro na tela no fim');
  ok(await c.js(`document.querySelectorAll('#hm-msgs .hm-msg.bot').length === 1`), 'Uma bolha de resposta só');

  if (c.logs.length) console.log('logs:', c.logs.slice(0, 6));
} catch (e) { fails++; console.log('ERRO', e.message); }
c.close();
console.log(fails ? `\n${fails} falha(s)` : '\ntudo certo');
process.exit(fails ? 1 : 0);
