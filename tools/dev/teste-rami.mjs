// Rami e trabalhos em paralelo (servidor local + Hermes de verdade; navegador sem janela na 9333).
// Uso: node tools/dev/teste-rami.mjs [todos|evento|paralelo|falha]
import { connect } from './cdp.mjs';
const BASE = process.env.ESTELA_BASE || 'http://127.0.0.1:8787';
const quais = (process.argv[2] || 'todos').split(',');
const roda = n => quais.includes('todos') || quais.includes(n);
let fails = 0;
const ok = (cond, msg) => { console.log((cond ? 'OK   ' : 'FALHA') + ' ' + msg); if (!cond) fails++; return cond; };
const c = await connect(9333);
const esperar = async (expr, ms = 60000) => { const t0 = Date.now(); while (Date.now() - t0 < ms) { if (await c.js(expr).catch(() => false)) return Date.now() - t0 || 1; await c.sleep(100); } return 0; };
const digitar = async t => { await c.js(`document.querySelector('#hm-input').focus()`); await c.type(t); await c.click('[data-act="hmsend"]'); };
const nova = async () => { await c.go(`${BASE}/?n=${Date.now()}#hermes`); await esperar(`!!document.querySelector('[data-act="hmnew"]') && !!document.querySelector('[data-act="hmcom"]')`, 15000); await c.click('[data-act="hmnew"]'); await esperar(`!!document.querySelector('#hm-msgs')`, 15000); await c.sleep(400); };
const bots = `[...document.querySelectorAll('#hm-msgs .hm-msg.bot .hm-mtxt')].map(e => e.innerText).join('\n')`.replace("'\n'", "'\\n'");
const parado = `!document.querySelector('.hm-msg.live')`;
const api = (m, p, b) => c.js(`fetch(${JSON.stringify(p)},{method:'${m}',headers:{'content-type':'application/json'}${b ? `,body:JSON.stringify(${JSON.stringify(b)})` : ''}}).then(r=>r.json())`);
const conv = () => c.js(`localStorage.getItem('mv.hermes.conv')`);
const jobs = async () => (await api('GET', `/api/hermes/conversas/${await conv()}/trabalhos`)).trabalhos;

try {
  await c.send('Page.addScriptToEvaluateOnNewDocument', { source: `window.__csp=[];document.addEventListener('securitypolicyviolation',e=>window.__csp.push(e.violatedDirective+' '+e.blockedURI))` });
  await c.send('Network.setBypassServiceWorker', { bypass: true }).catch(() => {});
  await c.size(390, 844, true, 2);
  await c.go(`${BASE}/auth/dev`); await c.sleep(800);

  if (roda('evento')) {
    await nova();
    await digitar('oi, tudo bem?');
    const t = await esperar(`${bots}.trim().length > 0`, 15000);
    ok(t && t < 3000, `Primeira palavra na tela em ${t} ms`);
    await esperar(parado, 15000);
    await digitar('Marca dentista sexta às três');
    ok(await esperar(`${parado} && /dentista/i.test(${bots})`, 30000), 'Rami responde: ' + JSON.stringify((await c.js(bots)).slice(-160)));
    ok(!(await jobs()).length, 'Sem acionar o Hermes');
    await c.shot('rami-390-evento');
  }

  if (roda('paralelo')) {
    await nova();
    await digitar('Dois trabalhos separados pro Hermes, os dois simples. 1) no terminal rode "sleep 45; echo AZUL" e me diga a palavra. 2) no terminal rode "sleep 14; echo VERDE" e me diga a palavra.');
    ok(await esperar(`document.querySelectorAll('.hm-trabalho').length === 2`, 40000), 'Dois cartões');
    ok(await esperar(`[...document.querySelectorAll('.hm-trabalho .hm-sub-e')].filter(e => /TRABALHANDO/.test(e.innerText)).length === 2`, 20000), 'Os dois avançam juntos');
    ok(await esperar(parado, 20000), 'A Rami já está livre');
    ok(await esperar(`[...document.querySelectorAll('.hm-trabalho-p')].some(e => /Rodando/.test(e.innerText))`, 25000), 'Cartão mostra a etapa atual: ' + JSON.stringify(await c.js(`[...document.querySelectorAll('.hm-trabalho-p')].map(e=>e.innerText)`)));
    await digitar('enquanto isso: quanto é 12 vezes 12?');
    ok(await esperar(`/144/.test(${bots})`, 15000), 'A Rami responde outra coisa enquanto eles rodam');
    ok((await jobs()).some(j => j.estado === 'rodando'), 'Ainda há trabalho rodando');
    await c.shot('rami-390-paralelo');
    // para o primeiro (AZUL) e o outro segue
    await c.js(`[...document.querySelectorAll('.hm-trabalho')][0].querySelector('[data-act="hmtrabparar"]').click()`);
    ok(await esperar(`/PARADO/.test(document.querySelectorAll('.hm-trabalho .hm-sub-e')[0].innerText)`, 8000), 'O primeiro para');
    ok(await esperar(`/PRONTO/.test(document.querySelectorAll('.hm-trabalho .hm-sub-e')[1].innerText)`, 60000), 'O segundo termina sem ser afetado');
    ok(await esperar(`${parado} && [...document.querySelectorAll('.hm-msg.bot')].at(-1).innerText.match(/VERDE|pronto|termin|acab/i)`, 30000), 'A Rami avisa: ' + JSON.stringify((await c.js(bots)).slice(-200)));
    const est = await jobs();
    ok(est[0].estado === 'parado' && est[1].estado === 'pronto' && /VERDE/.test(est[1].resultado), 'Resultado certo no trabalho certo');
    ok(await c.js(`document.querySelectorAll('#hm-msgs .hm-msg.me').length`) === 2, 'Nenhum aviso aparece como mensagem do dono');
    await c.js(`[...document.querySelectorAll('.hm-trabalho')][1].querySelector('[data-act="hmtrababrir"]').click()`);
    ok(await esperar(`/VERDE/.test(document.querySelector('#hm-msgs')?.innerText||'') && !!document.querySelector('.hm-etapa') && !document.querySelector('.hm-trabalho')`, 15000), 'Ver execução abre o trabalho completo');
    await c.shot('rami-390-execucao');
    await c.js(`history.back()`);
    ok(await esperar(`document.querySelectorAll('.hm-trabalho').length === 2`, 15000), 'Voltar cai na conversa de origem');
    for (const [w, h] of [[360, 640], [1366, 860]]) { await c.size(w, h, w < 1000, w < 1000 ? 2 : 1); await c.sleep(500); await c.shot(`rami-${w}-paralelo`); }
    await c.size(390, 844, true, 2);
  }

  if (roda('direto')) {
    await nova();
    await c.click('[data-act="hmcom"][data-v="hermes"]');
    await digitar('Responda só: SOU-O-HERMES');
    ok(await esperar(`/SOU-O-HERMES/.test(${bots})`, 30000), 'Botão fala direto com o Hermes');
    ok(await c.js(`document.querySelector('[data-act="hmcom"][data-v="hermes"]').getAttribute('aria-pressed')`) === 'true', 'A escolha continua marcada');
    await c.sleep(1500); await c.click('[data-act="hmcom"][data-v="rami"]');
    await digitar('qual foi a última coisa que o Hermes me disse?');
    ok(await esperar(`${parado} && (${bots}.match(/SOU-O-HERMES/g)||[]).length >= 2`, 30000), 'A Rami sabe o que o Hermes disse');
  }
  if (roda('caida')) {
    await nova();
    await digitar('Responda só: CHEGUEI');
    ok(await esperar(`/CHEGUEI/.test(${bots})`, 45000), 'Com a Rami desligada, o Hermes responde');
    await c.sleep(1500);
    ok(await c.js(`document.querySelectorAll('#hm-msgs .hm-msg.me').length`) === 1, 'A mensagem aparece uma vez só');
  }
  ok(!(await c.js('window.__csp')).length, 'Sem violação de CSP');
  ok(!c.logs.length, 'Sem erro no console: ' + JSON.stringify(c.logs.slice(0, 5)));
} finally { c.close(); }
console.log(fails ? `${fails} falha(s)` : 'tudo certo');
process.exit(fails ? 1 : 0);
