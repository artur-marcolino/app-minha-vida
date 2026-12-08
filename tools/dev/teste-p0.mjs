// Teste ponta a ponta das correções P0 da revisão técnica (servidor local 127.0.0.1:8787 com DEV_LOGIN=1, Edge sem janela na 9333).
// Mexe só no banco LOCAL: substitui baralhos, contas fixas e lançamentos de teste. Veja docs/OPERACAO.md, seção Testes.
import { connect } from './cdp.mjs';

const BASE = 'http://127.0.0.1:8787';
let fails = 0;
const ok = (cond, msg) => { console.log((cond ? 'OK   ' : 'FALHA') + ' ' + msg); if (!cond) fails++; };

const c = await connect(9333);
const put = (mod, doc) => c.js(`fetch('/api/docs/${mod}',{method:'PUT',headers:{'content-type':'application/json'},body:${JSON.stringify(JSON.stringify(doc))}}).then(r=>r.status)`);
const docs = () => c.js(`fetch('/api/docs',{cache:'no-store'}).then(r=>r.json()).then(j=>j.docs)`);
try {
  await c.size(1280, 900, false, 1);
  await c.go(`${BASE}/auth/dev`);
  await c.sleep(800);

  // dados de teste: baralho com nome e id maliciosos, conta fixa paga em dois meses
  const evil = 'x" onmouseover="window.__p0=1';
  ok(await put('decks', { items: [{ id: 'd1', name: evil, color: 'mint', opt: {} }, { id: 'bad" onclick="window.__p0=2', name: 'B', color: 'red;}body{display:none' }], at: Date.now() }) === 200, 'PUT da própria página aceito');
  await put('bills', { items: [{ id: 'b1', name: 'Luz', amount: 100, day: 10, cat: 'Contas', paid: { '2026-11': true, '2026-12': true } }], at: Date.now() });
  await put('tx', { items: [{ id: 't1', type: 'out', desc: 'Luz', amount: 100, cat: 'Contas', date: '2026-11-10', bill: 'b1@2026-11' }, { id: 't2', type: 'out', desc: 'Luz', amount: 100, cat: 'Contas', date: '2026-12-10', bill: 'b1@2026-12' }, { id: 't3', type: 'out', desc: 'Pão', amount: 9, cat: 'Mercado', date: '2026-12-05' }], at: Date.now() });

  await c.go(`${BASE}/?recarga=1#estudos`); // endereço diferente: recarrega a página e o app lê os dados de teste
  await c.sleep(2500);
  ok(!c.logs.some(l => l.startsWith('EXC')), 'App abre sem erro ' + (c.logs.filter(l => l.startsWith('EXC')).join(' | ').slice(0, 200)));
  ok(await c.js(`document.querySelectorAll('[onclick],[onmouseover],[onerror]').length`) === 0, 'Nenhum atributo de evento injetado na página');
  ok(await c.js(`!!document.querySelector('[data-id="bad__onclick__window.__p0_2"]')`), 'Id malicioso do baralho foi limpo');
  ok(await c.js(`[...document.querySelectorAll('.dkr')].every(e=>!/display/.test(e.getAttribute('style')))`), 'Cor fora da paleta não entra no style');

  await c.js(`openDeck('d1')`);
  await c.sleep(500);
  const lab = await c.js(`document.querySelector('#layer [role=dialog]')?.getAttribute('aria-label')`);
  ok(lab === evil, 'Rótulo do diálogo escapado (aria-label igual ao nome, sem quebrar o atributo)');
  ok(await c.js(`!document.querySelector('#layer [onmouseover]') && window.__p0===undefined`), 'Nome do baralho não injeta evento');
  await c.js(`closeLayer()`);

  // apagar conta fixa leva os lançamentos dela junto; Desfazer devolve
  ok(await c.js(`!!document.querySelector('[data-id="d1"]')`), 'Baralho de teste carregado da conta');
  await c.js(`remove('bills','b1')`);
  await c.sleep(1800);
  let d = await docs();
  ok(d.bills.items.length === 0 && d.tx.items.map(x => x.id).join() === 't3', 'Apagar conta fixa remove os lançamentos gerados por ela (' + d.tx.items.map(x => x.id).join() + ')');
  await c.js(`document.querySelector('.toast [data-act], .toast button')?.click()`);
  await c.sleep(1800);
  d = await docs();
  ok(d.bills.items.length === 1 && d.tx.items.length === 3, 'Desfazer devolve a conta e os lançamentos');

  // imagem quebrada do ZZZ vira iniciais sem onerror inline
  const ini = await c.js(`new Promise(r=>{const w=document.createElement('div');w.innerHTML='<div class="zzz-av"><img src="/zzz/img/nao-existe.webp" data-zinit="AB"></div>';document.body.appendChild(w);setTimeout(()=>{const t=w.textContent;w.remove();r(t)},1500)})`);
  ok(ini === 'AB', 'Imagem quebrada vira as iniciais (' + ini + ')');

  // servidor recusa de vez (grande demais): aviso + cópia guardada no aparelho
  await c.js(`window.claude.use('db').then(db=>db.collection('x').doc('events').set({items:[{id:'e1',title:'x'.repeat(1950000)}],at:Date.now()})).catch(()=>{})`);
  await c.sleep(2500);
  const rej = await c.js(`({ls:!!localStorage.getItem('mv.rej.events'),toast:document.querySelector('.toast')?.innerText||'',mv:Object.keys(MV.rejected())})`);
  ok(rej.ls && rej.mv.includes('events') && /Não consegui salvar os compromissos/.test(rej.toast), 'Save recusado avisa e fica guardado (' + rej.toast.slice(0, 80) + ')');
  await c.js(`window.claude.use('db').then(db=>db.collection('x').doc('events').set({items:[],at:Date.now()}))`);
  await c.sleep(1500);
  ok(await c.js(`!localStorage.getItem('mv.rej.events') && !Object.keys(MV.rejected()).length`), 'Save seguinte que deu certo limpa o aviso');

  // sair: POST, encerra a sessão no servidor
  await c.js(`MV.logout()`);
  await c.sleep(2500);
  const me = await c.js(`fetch('/api/me').then(r=>r.status)`);
  ok(me === 401, 'Sair encerra a sessão (/api/me = ' + me + ')');
  ok(await c.js(`location.pathname`) === '/', 'Sair volta para o início');
  ok(!c.logs.some(l => l.startsWith('EXC')), 'Nenhuma exceção no roteiro');
} finally {
  c.close();
}
console.log(fails ? `\n${fails} falha(s).` : '\ntudo certo.');
process.exit(fails ? 1 : 0);
