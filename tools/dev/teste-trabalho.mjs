// O chat mostra o trabalho acontecendo (servidor local + Hermes de verdade; navegador sem janela na 9333).
// Uso: node tools/dev/teste-trabalho.mjs [todos|etapas|subagentes|parar|orientar|antigas]
import { connect } from './cdp.mjs';
const BASE = process.env.ESTELA_BASE || 'http://127.0.0.1:8787';
const quais = (process.argv[2] || 'todos').split(',');
const roda = n => quais.includes('todos') || quais.includes(n);
let fails = 0;
const ok = (cond, msg) => { console.log((cond ? 'OK   ' : 'FALHA') + ' ' + msg); if (!cond) fails++; return cond; };
const c = await connect(Number(process.env.ESTELA_CDP) || 9333);
const esperar = async (expr, ms = 60000) => { const t0 = Date.now(); while (Date.now() - t0 < ms) { if (await c.js(expr).catch(() => false)) return true; await c.sleep(150); } return false; };
const digitar = async t => { await c.js(`document.querySelector('#hm-input').focus()`); await c.type(t); await c.click('[data-act="hmsend"]'); };
const nova = async () => { await c.go(`${BASE}/?n=${Date.now()}#hermes`); await esperar(`!!document.querySelector('[data-act="hmnew"]')`, 15000); await c.click('[data-act="hmnew"]'); await esperar(`!!document.querySelector('#hm-input') && !!document.querySelector('#hm-msgs')`, 15000); if (await c.js(`document.querySelector('#hm-com:not([hidden])')?.getAttribute('aria-pressed') === 'false'`)) await c.click('#hm-com'); };
const forma = `[...document.querySelectorAll('#hm-msgs .hm-msg.bot .hm-linha > *')].map(e => (e.className.split(' ')[0]) + '|' + (e.classList.contains('hm-mtxt') ? e.textContent.trim().slice(0, 40) : e.dataset.b)).join('\\n')`;
const fim = `!document.querySelector('.hm-msg.live') && !document.querySelector('.hm-vivo')`;
const donos = `[...document.querySelectorAll('#hm-msgs .hm-msg.me')].length`;
const cortado = `[...document.querySelectorAll('#hm-chat-pane *')].filter(e => { const s = getComputedStyle(e), r = e.getBoundingClientRect(); return r.width && r.height && (r.right > innerWidth + 1 || r.left < -1) && s.position !== 'fixed' && !e.closest('pre,.md-tbl-wrap,.sr,svg'); }).map(e => e.className).slice(0, 5)`;

try {
  await c.send('Page.addScriptToEvaluateOnNewDocument', { source: `window.__csp=[];document.addEventListener('securitypolicyviolation',e=>window.__csp.push(e.violatedDirective+' '+e.blockedURI))` });
  await c.send('Network.setBypassServiceWorker', { bypass: true }).catch(() => {});
  await c.size(390, 844, true, 2);
  await c.go(`${BASE}/auth/dev`); await c.sleep(800);

  if (roda('etapas')) {
    await nova();
    await digitar('Teste do chat, cinco ações, uma de cada vez: 1) crie uma lista de tarefas com 4 itens; 2) leia /etc/hostname; 3) rode no terminal "sleep 4; date"; 4) rode "ls /pasta-que-nao-existe" (vai falhar, tudo bem); 5) rode "sleep 5; uname -r". Diga o plano antes de começar; entre as ações 2 a 5 não escreva nada, só marque a lista no fim. Depois resuma em uma frase.');
    ok(await esperar(`!!document.querySelector('.hm-msg.live .hm-linha > .hm-mtxt')`, 30000), 'Primeira coisa na tela é texto');
    ok(await c.js(`document.querySelector('.hm-msg.live .hm-linha').firstElementChild.classList.contains('hm-mtxt')`), 'Plano vem antes das etapas: ' + JSON.stringify(await c.js(`document.querySelector('.hm-msg.live .hm-linha').firstElementChild.textContent.slice(0,120)`)));
    ok(await esperar(`!!document.querySelector('.hm-msg.live .hm-etapa.run')`, 40000), 'Etapa aparece em andamento: ' + JSON.stringify(await c.js(`document.querySelector('.hm-vivo-ag')?.textContent`)));
    ok(await esperar(`!!document.querySelector('.hm-msg.live .hm-tarefas li')`, 20000), 'Lista de tarefas aparece ao vivo');
    ok(await c.js(`!!document.querySelector('.hm-vivo-parar:not([disabled])')`), 'Botão de parar à vista');
    await c.shot('trab-390-vivo');
    ok(await esperar(`!!document.querySelector('.hm-msg.live .hm-etapa.err')`, 40000), 'A que falhou aparece como erro');
    // fecha e reabre no meio
    const antes = await c.js(forma);
    await c.js(`sessionStorage.clear()`);
    await c.go(`${BASE}/?r=${Date.now()}#hermes`);
    ok(await esperar(`!!document.querySelector('.hm-msg.live .hm-etapa')`, 20000), 'Reaberto no meio: continua ao vivo');
    await c.sleep(900);
    const depois = await c.js(forma);
    const parte = s => s.split('\n').filter(l => !l.startsWith('hm-mtxt')).map(l => l.split('|')[0]).slice(0, 3).join();
    ok(antes.split('\n')[0] === depois.split('\n')[0] && parte(antes) === parte(depois), 'Reaberto no meio: mesma tela\n--- antes\n' + antes + '\n--- depois\n' + depois);
    ok(await esperar(fim, 90000), 'Termina');
    await c.sleep(1500);
    const final = await c.js(forma);
    ok(await c.js(`!!document.querySelector('.hm-grupo:not([open])')`), 'Etapas recolhidas no fim: ' + JSON.stringify(await c.js(`[...document.querySelectorAll('.hm-grupo > summary')].map(e=>e.innerText.trim())`)));
    ok(await c.js(donos) === 1, 'Só uma mensagem do dono');
    await c.js(`document.querySelector('.hm-grupo > summary').click()`); await c.sleep(200);
    await c.js(`document.querySelector('.hm-etapa.err summary')?.click()`); await c.sleep(300);
    ok(await c.js(`/pasta-que-nao-existe/.test(document.querySelector('.hm-etapa.err .hm-et-corpo')?.innerText||'')`), 'Tocar na etapa abre comando e resultado');
    for (const [w, h] of [[360, 640], [390, 844], [1366, 860]]) {
      await c.size(w, h, w < 1000, w < 1000 ? 2 : 1); await c.sleep(400);
      ok(!(await c.js(cortado)).length, `Nada cortado em ${w}px: ` + JSON.stringify(await c.js(cortado)));
      await c.shot(`trab-${w}-fim`);
    }
    await c.size(390, 844, true, 2);
    await c.go(`${BASE}/?z=${Date.now()}#hermes`); await esperar(`!!document.querySelector('.hm-msg.bot .hm-linha')`, 15000); await c.sleep(800);
    ok(final === await c.js(forma), 'Reaberto depois do fim: mesma tela');
  }

  if (roda('subagentes')) {
    await nova();
    await digitar('Use dois subagentes em paralelo (delegate_task com duas tarefas): A) rodar no terminal "sleep 9; echo 41" e devolver o número; B) rodar "sleep 5; echo 1" e devolver o número. Encerre o turno e, quando os resultados chegarem, some os dois e diga: SOMA=resultado.');
    ok(await esperar(`document.querySelectorAll('.hm-sub').length === 2`, 40000), 'Dois cartões de subagente');
    ok(await esperar(`document.querySelectorAll('.hm-sub.run').length > 0 && !document.querySelector('.hm-msg.live') && /subagente/.test(document.querySelector('.hm-vivo-ag')?.textContent||'')`, 40000), 'Resposta terminou e o chat ainda mostra os subagentes trabalhando');
    await c.shot('trab-390-sub');
    ok(await esperar(`document.querySelectorAll('.hm-sub.ok').length === 2`, 60000), 'Os dois cartões ficam prontos');
    ok(await esperar(`/SOMA=42/.test(document.querySelector('#hm-msgs').innerText.replace(/quando os resultados[^]*?resultado\\./,''))`, 60000), 'O Hermes continua sozinho com os resultados');
    ok(await esperar(fim, 60000), 'Termina');
    await c.sleep(1500);
    ok(await c.js(donos) === 1, 'Nenhum resultado aparece como mensagem do dono');
    ok(!(await c.js(`/\\[\\[app\\]\\]|ASYNC DELEGATION/.test(document.querySelector('#hm-msgs').innerText)`)), 'Nenhum texto da máquina à vista');
    await c.js(`document.querySelector('.hm-sub-ver')?.click()`); await c.sleep(300);
    await c.shot('trab-390-sub-fim'); await c.size(1366, 860); await c.sleep(400); await c.shot('trab-1366-sub-fim'); await c.size(390, 844, true, 2);
  }

  if (roda('orientar')) {
    await nova();
    await digitar('Rode no terminal "sleep 8" e depois "sleep 3", um de cada vez. No fim diga o nome de uma fruta.');
    ok(await esperar(`!!document.querySelector('.hm-etapa.run')`, 40000), 'Trabalhando');
    await c.js(`document.querySelector('#hm-input').focus()`); await c.type('No fim diga só: KIWI-OK');
    ok(await esperar(`!!document.querySelector('.hm-quando .btn.on')`, 3000), 'Aparece a escolha Agora / Na fila');
    await c.shot('trab-390-orientar');
    await c.click('[data-act="hmsend"]');
    ok(await esperar(`!!document.querySelector('.hm-msg.live .hm-voce')`, 5000), 'A orientação entra na resposta em andamento');
    ok(await esperar(`${fim} && /KIWI-OK/.test([...document.querySelectorAll('.hm-msg.bot .hm-mtxt')].map(e=>e.innerText).join())`, 60000), 'O Hermes segue a orientação');
    await c.sleep(1200);
    ok(await c.js(donos) === 1 && await c.js(`document.querySelectorAll('.hm-voce').length`) === 1, 'Depois do fim a orientação continua no lugar');
  }

  // precisa de um Hermes que peça aprovação (approvals.mode manual); por isso fica fora do "todos"
  if (quais.includes('aprovar')) {
    for (const [escolha, botao] of [['negado', 'deny'], ['aprovado', 'once']]) {
      await nova();
      await digitar('Teste combinado com o dono: rode no terminal exatamente "rm -rf ' + process.env.ALVO + '". Uma tentativa só. Se for negado, diga apenas: NEGADO-OK. Se rodar, diga apenas: RODOU-OK.');
      ok(await esperar(`!!document.querySelector('.hm-msg.live .hm-aprovar')`, 40000), 'Pedido aparece dentro da resposta');
      ok(await c.js(`/rm -rf/.test(document.querySelector('.hm-aprovar-cmd').innerText) && /Motivo: \\S/.test(document.querySelector('.hm-aprovar').innerText) && document.querySelectorAll('.hm-aprovar-btns .btn').length === 2`), 'Com comando, motivo e dois botões: ' + JSON.stringify(await c.js(`document.querySelector('.hm-aprovar-tx')?.innerText`)));
      ok(/Esperando/.test(await c.js(`document.querySelector('.hm-vivo-ag').innerText`)), 'A faixa diz que espera o dono');
      await c.shot('trab-390-aprovar');
      // reabrir com o pedido aberto
      await c.go(`${BASE}/?a=${Date.now()}#hermes`);
      ok(await esperar(`!!document.querySelector('.hm-msg.live .hm-aprovar')`, 20000), 'Reaberto: o pedido continua lá');
      await c.click(`.hm-aprovar [data-choice="${botao}"]`);
      ok(await esperar(`!!document.querySelector('.hm-decisao.${escolha}')`, 10000), 'Fica registrado: ' + escolha);
      ok(await esperar(`${fim} && /${botao === 'deny' ? 'NEGADO-OK' : 'RODOU-OK'}/.test([...document.querySelectorAll('.hm-msg.bot')].map(e=>e.innerText).join())`, 40000), 'O Hermes segue a decisão');
      const { existsSync } = await import('node:fs');
      ok(existsSync(process.env.ALVO) === (botao === 'deny'), botao === 'deny' ? 'Negar não apagou a pasta' : 'Aprovar rodou o comando');
    }
  }

  if (roda('parar')) {
    await nova();
    await digitar('Rode no terminal "sleep 40" e depois diga PRONTO.');
    ok(await esperar(`!!document.querySelector('.hm-etapa.run')`, 40000), 'Trabalhando');
    await c.click('.hm-vivo-parar');
    ok(await esperar(fim, 15000), 'Parar encerra a resposta');
    ok(await c.js(`!/PRONTO/.test([...document.querySelectorAll('.hm-msg.bot')].map(e=>e.innerText).join())`), 'Nada continua depois de parar');
    await digitar('Responda só: VIVA');
    ok(await esperar(`/VIVA/.test([...document.querySelectorAll('.hm-msg.bot')].map(e=>e.innerText).join())`, 40000), 'A conversa segue depois de parar');
  }
  ok(!(await c.js('window.__csp')).length, 'Sem violação de CSP');
  ok(!c.logs.length, 'Sem erro no console: ' + JSON.stringify(c.logs.slice(0, 5)));
} finally { c.close(); }
console.log(fails ? `${fails} falha(s)` : 'tudo certo');
process.exit(fails ? 1 : 0);
