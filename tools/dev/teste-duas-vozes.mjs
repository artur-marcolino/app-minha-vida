// Rami e Hermes na mesma conversa, cada um com o seu modelo (servidor local + Hermes de verdade; navegador sem janela na 9333).
// Quem responde se confere em ~/.hermes: a execução traz o modelo, e o prefixo run_rami_ diz de que perfil ela é.
// Uso: node tools/dev/teste-duas-vozes.mjs
import { connect } from './cdp.mjs';
const BASE = process.env.ESTELA_BASE || 'http://127.0.0.1:8787';
let fails = 0;
const ok = (cond, msg) => { console.log((cond ? 'OK   ' : 'FALHA') + ' ' + msg); if (!cond) fails++; return cond; };
const c = await connect(9333);
const esperar = async (expr, ms = 60000) => { const t0 = Date.now(); while (Date.now() - t0 < ms) { if (await c.js(expr).catch(() => false)) return true; await c.sleep(150); } return false; };
const api = (m, p, b) => c.js(`fetch(${JSON.stringify('/api/hermes/' + p)},{method:'${m}',headers:{'content-type':'application/json'}${b ? `,body:JSON.stringify(${JSON.stringify(b)})` : ''}}).then(r=>r.json())`);
const pref = async () => (await api('GET', 'preferencias')).preferencias;
const parado = `!document.querySelector('.hm-msg.live')`;
const digitar = async t => { await c.js(`document.querySelector('#hm-input').focus()`); await c.type(t); await c.click('[data-act="hmsend"]'); };
const voz = v => c.click(`[data-act="hmcom"][data-v="${v}"]`);
const texto = sel => c.js(`document.querySelector(${JSON.stringify(sel)})?.textContent||''`);
const escolher = async (id, quem, modelo) => {
  await c.click('#' + id); await c.sleep(400);
  if (!await c.js(`!!document.querySelector('[data-prov="${quem}"][data-val="${modelo}"]')`)) { await c.click('[data-act="hmmodelosmais"]'); await c.sleep(300); }
  await c.click(`[data-act="hmsetpref"][data-prov="${quem}"][data-field="modelo"][data-val="${modelo}"]`); await c.sleep(700);
  await c.click('.hm-models-pe [data-act="close"]'); await c.sleep(600);
};
const falas = () => c.js(`[...document.querySelectorAll('#hm-msgs .hm-msg.bot')].map(e=>[e.classList.contains('de-hermes')?'hermes':'rami',(e.querySelector('.hm-mtxt')?.textContent||'').trim()])`);
const larguras = `(()=>{const f=[];if(document.documentElement.scrollWidth>innerWidth)f.push('pagina');for(const e of document.querySelectorAll('.hm-quem button,.hm-quem .hm-mc-tx>span,.hm-barra-acoes>*,.hm-aba,.hm-aba span')){const r=e.getBoundingClientRect();if(!r.width)continue;if(e.scrollWidth>e.clientWidth+1&&getComputedStyle(e).display!=='inline')f.push('corte '+e.className+' '+e.textContent.trim());if(r.right>innerWidth+1||r.left<0)f.push('fora '+e.className);if(e.matches('.hm-aba')&&e.scrollHeight>e.clientHeight+1)f.push('baixo '+e.className);}return f})()`;

const antes = [];
try {
  await c.send('Page.addScriptToEvaluateOnNewDocument', { source: `window.__csp=[];document.addEventListener('securitypolicyviolation',e=>window.__csp.push(e.violatedDirective+' '+e.blockedURI));window.__envios=[];const f0=fetch;window.fetch=async(u,o)=>{const r=await f0(u,o);if(String(u).endsWith('/enviar'))r.clone().json().then(j=>window.__envios.push({para:JSON.parse(o.body).para,...j}));return r}` });
  await c.send('Network.setBypassServiceWorker', { bypass: true }).catch(() => {});
  await c.size(390, 844, true, 2);
  await c.go(`${BASE}/auth/dev`); await c.sleep(800);
  await api('PUT', 'preferencias', { rami: { modelo: 'padrao' }, claude: { modelo: 'padrao', esforco: 'padrao' } });
  await c.js(`localStorage.removeItem('mv.hermes.com')`);
  await c.go(`${BASE}/?n=${Date.now()}#hermes`);
  await esperar(`!!document.querySelector('#hm-model-rami')&&!!document.querySelector('[data-act="hmnew"]')`, 15000);
  await c.click('[data-act="hmnew"]'); await esperar(`!!document.querySelector('#hm-msgs')`, 15000); await c.sleep(500);
  ok(await esperar(`/Sonnet/.test(document.querySelector('#hm-model-rami').textContent)&&/Opus/.test(document.querySelector('#hm-model-chip').textContent)`, 15000), `Os dois modelos à vista: ${await texto('#hm-model-rami')} | ${await texto('#hm-model-chip')}`);

  await escolher('hm-model-rami', 'rami', 'claude-haiku-5-5');
  await escolher('hm-model-chip', 'claude', 'claude-sonnet-5-6');
  const p = await pref();
  ok(p.rami.modelo === 'claude-haiku-5-5' && p.claude.modelo === 'claude-sonnet-5-6', 'As duas escolhas salvas no servidor, sem uma mexer na outra');
  ok(/Haiku/.test(await texto('#hm-model-rami')) && /Sonnet/.test(await texto('#hm-model-chip')), 'Os botões mostram as escolhas');

  await digitar('Responda só com a palavra: MANGA');
  ok(await esperar(`${parado}&&/MANGA/.test(document.querySelector('.hm-msg.bot .hm-mtxt')?.textContent||'')`), 'Rami respondeu');
  await c.js(`document.querySelector('#hm-input').focus()`);
  await voz('hermes');
  ok(await c.js(`document.querySelector('#hm-input').placeholder==='Fale com o Hermes'`), 'A caixa diz com quem se fala');
  await digitar('Responda só com a palavra: UVA');
  ok(await esperar(`${parado}&&/UVA/.test([...document.querySelectorAll('.hm-msg.bot')].at(-1).textContent)`), 'Hermes respondeu na mesma conversa');
  await c.sleep(800);
  await voz('rami');
  await digitar('Sem ferramentas: que palavra o Hermes acabou de responder? Só a palavra.');
  ok(await esperar(`${parado}&&document.querySelectorAll('.hm-msg.bot').length===3`), 'De volta à Rami');
  await c.sleep(1200);
  const f = await falas();
  ok(JSON.stringify(f.map(x => x[0])) === '["rami","hermes","rami"]', 'Cada fala com o nome certo: ' + JSON.stringify(f));
  antes.push(...await c.js('window.__envios'));
  ok(antes.map(e => /^run_rami_/.test(e.run_id) ? 'rami' : 'hermes').join() === 'rami,hermes,rami', 'Cada mensagem foi para o perfil certo');
  const custo = [];
  for (const e of antes) custo.push((await api('GET', 'execucoes/' + e.run_id)).custo?.modelo);
  ok(custo.join() === 'claude-haiku-5-5,claude-sonnet-5-6,claude-haiku-5-5', 'Modelo registrado em cada execução: ' + custo.join(', '));
  await c.shot('vozes-390');

  // fechar e abrir o app: a voz e os modelos continuam
  await voz('hermes');
  await c.go(`${BASE}/?r=${Date.now()}#hermes`);
  ok(await esperar(`document.querySelector('[data-act="hmcom"][data-v="hermes"]')?.getAttribute('aria-pressed')==='true'&&/Haiku/.test(document.querySelector('#hm-model-rami').textContent)&&document.querySelectorAll('.hm-msg.bot').length===3`, 15000), 'Reabrir mantém a conversa, a voz e os dois modelos');

  // o Hermes trabalha e a Rami responde no meio
  await digitar('Rode no terminal "sleep 14; echo PRONTO" e depois responda só: TERMINEI');
  await esperar(`!!document.querySelector('.hm-etapa')`, 40000);
  await voz('rami');
  await digitar('Quanto é 12 vezes 12? Só o número.');
  ok(await esperar(`/está respondendo/i.test(document.querySelector('.hm-fila-h')?.textContent||'')`, 8000), 'A faixa diz que a Rami está respondendo');
  ok(await esperar(`!!document.querySelector('.hm-msg.live')&&[...document.querySelectorAll('.hm-msg.bot:not(.de-hermes)')].some(e=>/144/.test(e.textContent))`, 12000), 'A resposta da Rami entra com o Hermes ainda trabalhando');
  await c.shot('vozes-390-paralelo');
  ok(await esperar(`${parado}&&[...document.querySelectorAll('.hm-msg.de-hermes')].some(e=>/TERMINEI/.test(e.querySelector('.hm-mtxt')?.textContent||''))`, 60000), 'O Hermes termina normalmente');
  await c.sleep(1500);
  const fim = await falas(), meus = await c.js(`document.querySelectorAll('#hm-msgs .hm-msg.me').length`);
  ok(meus === 5 && fim.length === 5 && !await c.js(`!!document.querySelector('.hm-fila')`), `Nada repetido nem perdido: ${meus} perguntas, ${JSON.stringify(fim)}`);

  // mesma voz ocupada: aí sim a mensagem espera na fila
  await voz('hermes'); await c.js(`localStorage.setItem('mv.hermes.noMeio','depois')`);
  await digitar('Rode no terminal "sleep 8" e responda só: PRIMEIRA');
  await esperar(`!!document.querySelector('.hm-msg.live .hm-etapa')`, 40000);
  await digitar('Responda só: SEGUNDA');
  ok(await esperar(`/^na fila/i.test(document.querySelector('.hm-fila-h')?.textContent||'')`, 8000), 'Mesma voz ocupada: vai para a fila');
  ok(await esperar(`${parado}&&/SEGUNDA/.test([...document.querySelectorAll('.hm-msg.bot')].at(-1).querySelector('.hm-mtxt')?.textContent||'')`, 60000), 'E é respondida em seguida');
  await c.js(`localStorage.removeItem('mv.hermes.noMeio')`); await voz('rami'); await c.sleep(800);

  for (const [w, h] of [[360, 640], [390, 844], [1366, 860]]) {
    await c.size(w, h, w < 1000, w < 1000 ? 2 : 1); await c.sleep(500);
    ok(!(await c.js(larguras)).length, `Conversa sem corte em ${w}: ` + JSON.stringify(await c.js(larguras)));
    if (w < 1000) ok(await c.js(`[...document.querySelectorAll('.hm-quem button')].every(b=>b.getBoundingClientRect().height>=44)`), 'Alvos de 44 px');
    await c.shot('vozes-conversa-' + w);
    for (const id of ['hm-model-rami', 'hm-model-chip']) {
      await c.click('#' + id); await c.sleep(500);
      ok(!(await c.js(larguras)).length, `Folha ${id} sem corte em ${w}: ` + JSON.stringify(await c.js(larguras)));
      await c.shot(`vozes-folha-${id}-${w}`);
      await c.key('Escape'); await c.sleep(500);
    }
  }
  ok(!(await c.js('window.__csp')).length, 'Sem violação de CSP');
  ok(!c.logs.length, 'Sem erro no console: ' + JSON.stringify(c.logs.slice(0, 5)));
} catch (e) { fails++; console.log('ERRO', e.message); await c.shot('vozes-erro'); }
console.log('execuções', JSON.stringify(antes.map(e => e.run_id)));
await api('PUT', 'preferencias', { rami: { modelo: 'padrao' }, claude: { modelo: 'padrao', esforco: 'padrao' } }).catch(() => {});
c.close();
console.log(fails ? `${fails} falha(s)` : 'tudo certo');
process.exit(fails ? 1 : 0);
