// Mensagens de voz e leitura em voz alta (servidor local + Hermes de verdade; Edge sem janela na 9333 aberto com
// microfone falso: --use-fake-device-for-media-stream --use-fake-ui-for-media-stream --use-file-for-fake-audio-capture=<wav>).
// Grava uns segundos, envia, confere o player na bolha, a transcrição feita no computador, a resposta e a leitura automática.
// Também confere que a faixa de uso mostra quando os planos renovam.
// ATENÇÃO: o minha_vida.py do Hermes precisa falar com o servidor local durante o teste (MINHA_VIDA_URL no .env do Hermes).
import { connect } from './cdp.mjs';
const BASE = 'http://127.0.0.1:8787';
let fails = 0;
const ok = (cond, msg) => { console.log((cond ? 'OK   ' : 'FALHA') + ' ' + msg); if (!cond) fails++; };
const esperar = async (c, expr, ms = 60000) => { const t0 = Date.now(); while (Date.now() - t0 < ms) { if (await c.js(expr).catch(() => false)) return true; await c.sleep(400); } return false; };

const c = await connect(9333);
try {
  await c.send('Page.addScriptToEvaluateOnNewDocument', { source: `window.__csp=[];document.addEventListener('securitypolicyviolation',e=>window.__csp.push(e.violatedDirective+' '+e.blockedURI));
    window.__falas=[];try{const s=window.speechSynthesis;s.speak=u=>{window.__falas.push(u.text);setTimeout(()=>u.onend&&u.onend(),50)};s.cancel=()=>{}}catch(e){}` });
  await c.size(390, 844, true, 2);
  await c.go(`${BASE}/auth/dev`); await c.sleep(1000);
  await c.go(`${BASE}/?v=${Date.now()}#hermes`);
  await esperar(c, `!!document.querySelector('[data-act="hmnew"]')`, 15000);
  ok(await esperar(c, `/renova/.test(document.querySelector('#hm-uso-mini')?.innerText||'')`, 15000), 'Faixa de uso mostra quando renova: ' + JSON.stringify(await c.js(`(document.querySelector('#hm-uso-mini')||{}).innerText`)));
  await c.click('[data-act="hmnew"]');
  ok(await esperar(c, `!!document.querySelector('[data-act="hmgravar"]')`, 15000), 'Botão de microfone aparece');
  await c.click('[data-act="hmgravar"]');
  ok(await esperar(c, `!!document.querySelector('#hm-rec')`, 8000), 'Barra de gravação aparece');
  await c.sleep(4500);
  ok(await c.js(`/^0:0[3-6]$/.test(document.querySelector('#hm-rec-t').innerText)`), 'Cronômetro conta: ' + await c.js(`document.querySelector('#hm-rec-t').innerText`));
  await c.shot('voz-1-gravando');
  await c.click('[data-act="hmgravenviar"]');
  ok(await esperar(c, `!!document.querySelector('#hm-msgs .hm-msg.me audio')`, 20000), 'Bolha do dono com player de áudio');
  ok(await esperar(c, `!!document.querySelector('.hm-msg.bot.live')`, 20000), 'Hermes começou a responder');
  ok(await esperar(c, `/p[ãa]o/i.test(document.querySelector('#hm-msgs .hm-msg.me .hm-voz-tr:not(.pend)')?.innerText||'')`, 150000), 'Transcrição aparece embaixo do áudio: ' + JSON.stringify(await c.js(`document.querySelector('#hm-msgs .hm-msg.me .hm-voz-tr')?.innerText`)));
  ok(await esperar(c, `!document.querySelector('.hm-msg.bot.live') && document.querySelectorAll('#hm-msgs .hm-msg.bot').length===1`, 150000), 'Resposta terminou');
  await c.sleep(2500);
  ok(await esperar(c, `/p[ãa]o/i.test(document.querySelector('.hm-ctitle')?.innerText||'')`, 8000), 'Título da conversa vem do que foi dito: ' + JSON.stringify(await c.js(`document.querySelector('.hm-ctitle')?.innerText`)));
  const falas = await c.js('window.__falas');
  ok(falas.length > 0, 'Resposta lida em voz alta automaticamente (' + falas.length + ' trechos): ' + JSON.stringify(falas.join(' ').slice(0, 120)));
  ok(!falas.join(' ').includes('[[arquivo'), 'Leitura sem marcadores');
  ok(await c.js(`!!document.querySelector('[data-act="hmouvir"]')`), 'Botão Ouvir na resposta');
  await c.js('window.__falas=[]');
  await c.click('[data-act="hmouvir"]');
  ok((await c.js('window.__falas')).length > 0, 'Tocar em Ouvir lê de novo');
  await c.shot('voz-2-resposta');
  // gravar e cancelar não manda nada
  const antes = await c.js(`document.querySelectorAll('#hm-msgs .hm-msg').length`);
  await c.click('[data-act="hmgravar"]'); await c.sleep(1500);
  await c.click('[data-act="hmgravcancel"]'); await c.sleep(1500);
  ok(await c.js(`!document.querySelector('#hm-rec') && document.querySelectorAll('#hm-msgs .hm-msg').length === ${antes}`), 'Cancelar a gravação não envia nada');
  // recarregar: transcrição continua
  await c.go(`${BASE}/?v2=${Date.now()}#hermes`);
  ok(await esperar(c, `/p[ãa]o/i.test(document.querySelector('#hm-msgs .hm-voz-tr')?.innerText||'')`, 15000), 'Depois de recarregar a transcrição continua');
  ok(!(await c.js('window.__csp')).length, 'Sem violações de CSP ' + JSON.stringify(await c.js('window.__csp')));
  ok(!c.logs.filter(l => l.startsWith('EXC')).length, 'Sem exceções JS ' + JSON.stringify(c.logs.slice(0, 3)));
} catch (e) { fails++; console.log('ERRO', e.message); }
c.close();
console.log(fails ? `\n${fails} falha(s)` : '\ntudo certo');
process.exit(fails ? 1 : 0);
