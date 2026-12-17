// Teste da versão de demonstração: dist estático (sem Worker), Edge headless.
// Uso: python3 -m http.server 8811 --bind 127.0.0.1 --directory dist; Edge em 9334; node tools/dev/teste-demo.mjs [origem]
import { connect } from './cdp.mjs';

const ORIGEM = process.argv[2] || 'http://127.0.0.1:8811';
const PORTA = Number(process.env.EDGE_PORT || 9334);
const ROTAS = ['hoje', 'agenda', 'tarefas', 'notas', 'financas', 'habitos', 'estudos', 'zzz', 'hermes'];
const c = await connect(PORTA);
const { js, send, sleep } = c;
const out = [];
const ok = (nome, cond, extra = '') => { out.push(`${cond ? 'OK  ' : 'FALHA'} ${nome}${extra ? ' · ' + extra : ''}`); };

try {
  await send('Network.enable');
  await c.go('about:blank');
  await send('Network.setBypassServiceWorker', { bypass: true });
  await send('Storage.clearDataForOrigin', { origin: ORIGEM, storageTypes: 'all' });
  await c.size(390, 844, true, 2);
  await c.go(ORIGEM + '/#hoje');
  await sleep(2500);
  const login = await js(`!!document.querySelector('#gate, .gate, [data-act="login"]') && !!(document.querySelector('#gate, .gate')||{}).offsetParent`);
  ok('sem tela de login', !login);
  for (const r of ROTAS) {
    await js(`location.hash='${r}'`); await sleep(900);
    const txt = await js(`(document.querySelector('main')||document.body).innerText.slice(0,4000)`);
    ok('abre ' + r, txt.length > 20, txt.replace(/\s+/g, ' ').slice(0, 90));
    await c.shot('demo-390-' + r);
  }
  // dados de exemplo chegaram ao "servidor" do navegador
  await sleep(1500);
  const docs = await js(`Object.keys((JSON.parse(localStorage.getItem('demo.srv')||'{}').docs)||{}).join(',')`);
  ok('dados salvos no aparelho', /tasks/.test(docs), docs);

  // conversa com a Estela
  await js(`location.hash='hermes'`); await sleep(1200);
  const temLista = await js(`document.querySelectorAll('[data-act="hmopen"]').length`);
  ok('lista de conversas', temLista >= 2, String(temLista));
  await js(`document.querySelector('[data-act="hmopen"]').click()`); await sleep(1500);
  await c.shot('demo-390-conversa');
  const conversaTxt = await js(`document.querySelector('#hm-msgs')?.innerText||''`);
  ok('conversa antiga abre', /dentista|presente/i.test(conversaTxt));
  // nova conversa
  const nova = await js(`(()=>{const b=document.querySelector('[data-act="hmnew"]');if(!b)return false;b.click();return true})()`);
  await sleep(1200);
  ok('nova conversa', nova);
  await js(`(()=>{const t=document.querySelector('#hm-input');t.focus();t.value='Como está meu dia hoje?';t.dispatchEvent(new Event('input',{bubbles:true}))})()`);
  await sleep(300);
  await js(`document.querySelector('#hm-send-btn').click()`);
  await sleep(2000);
  await c.shot('demo-390-trabalhando');
  await sleep(9000);
  await c.shot('demo-390-resposta');
  const resp = await js(`document.querySelector('#hm-msgs')?.innerText||''`);
  ok('Estela responde', /Seu dia hoje[^]*Dentista/.test(resp), resp.replace(/\s+/g, ' ').slice(-160));
  // recarrega: a resposta continua lá
  await send('Page.reload', {}); await sleep(3000);
  await js(`location.hash='hermes'`); await sleep(1500);
  const lista2 = await js(`[...document.querySelectorAll('[data-act="hmopen"]')].map(b=>b.innerText.replace(/\\s+/g,' ').slice(0,40)).join(' | ')`);
  ok('conversa nova persiste', /meu dia/i.test(lista2), lista2);
  // tarefa marcada persiste após recarregar
  await js(`location.hash='tarefas'`); await sleep(900);
  const marcou = await js(`(()=>{const b=document.querySelector('[data-act="tdone"],[data-act="task-check"],.task-check,[data-testid="task-check"]');if(!b)return 'sem botão';b.click();return 'ok'})()`);
  await sleep(2500);
  ok('marca tarefa', marcou === 'ok', marcou);
  await send('Page.reload', {}); await sleep(3000);
  await js(`location.hash='tarefas'`); await sleep(1200);
  const feitas = await js(`JSON.stringify((JSON.parse(localStorage.getItem('demo.srv')).docs.tasks.items||[]).filter(t=>t.done).map(t=>t.title))`);
  ok('tarefa feita persiste', JSON.parse(feitas).length >= 2, feitas);
  await c.shot('demo-390-tarefas-depois');
  ok('sem erros no console', !c.logs.some(l => /^EXC/.test(l)), JSON.stringify(c.logs.slice(0, 6)));
} finally {
  console.log(out.join('\n'));
  c.close();
}
