// Vite local na porta 15782 e Edge com perfil descartável em 19582. Sem Worker/login.
import { connect } from './cdp.mjs';
import assert from 'node:assert/strict';
const c = await connect(19582);
const { js, sleep, send } = c;
const origem = 'http://127.0.0.1:15782';
function conferir(nome, ok, detalhe) {
  console.log(nome, ok ? 'OK' : 'FALHOU', detalhe ?? '');
  if (!ok) process.exitCode = 1;
}
try {
  await c.size(360, 640, true);
  await send('Network.enable');
  await send('Network.setCacheDisabled', { cacheDisabled: true });
  await send('Network.setBypassServiceWorker', { bypass: true });
  await send('Page.addScriptToEvaluateOnNewDocument', { source: `
    if (location.origin === '${origem}') {
      window.calls = [];
      const original = window.fetch.bind(window);
      window.fetch = async (req, opts) => {
        const path = new URL(req.url || req, location.href).pathname;
        if (!path.startsWith('/api/')) return original(req, opts);
        if (path === '/api/me') return Response.json({email:'qa@example.invalid', calendar:true});
        if (path.startsWith('/api/tool/')) calls.push([path,JSON.parse(opts.body)]);
        return Response.json({events:[],id:'teste'});
      };
    }` });
  await c.go(origem + '/?qa=' + Date.now() + '#tarefas');
  await js(`(async()=>{
    const modulo = nome => import(performance.getEntriesByType('resource').find(e=>new URL(e.name).pathname==='/app/'+nome+'.js').name);
    window.app = await modulo('identidade');
    window.g = await modulo('google');
    window.base = await modulo('base');
    window.draw = (await modulo('zzz')).render;
    window.q = s=>document.querySelector(s);
    await g.connectGoogle(); await g.gRefresh();
  })()`);
  const erro = await js(`g.gCreate({title:'Teste',date:base.today(),time:'09:30'}).then(()=>'',e=>e.message)`);
  conferir('A1 lista e cria', await js(`calls.some(([p])=>p==='/api/tool/gcal/list_events') && calls.some(([p,d])=>p==='/api/tool/gcal/create_event' && d.summary==='Teste' && d.startTime.endsWith('T09:30:00'))`), erro);
  await js(`app.S.tasks=[{id:'qa',title:'Teste',due:base.today(),prio:2,done:false}];draw();
    q('[data-act=tdone]').focus(); q('[data-act=tdone]').click()`);
  await sleep(650);
  conferir('U2 move e celebra com Desfazer', await js(`app.S.tasks[0].done && !q('[data-act=tdone]') && !!q('.toast button') && q('.toast').innerText.includes('Tudo feito')`));
  conferir('U2 reabre', await js(`q('.toast button')?.click();!app.S.tasks[0].done && !app.S.tasks[0].doneAt`));
  await sleep(300);
  await js(`q('#qt-main').value='Pagar boleto amanhã 10h'; q('#qt-main').dispatchEvent(new Event('input',{bubbles:true}))`);
  conferir('U3 prévia', await js(`q('[data-qthint]').textContent.includes('10h no título')`));
  if (process.argv.includes('--fotos')) {
    for (const w of [360,390,1366]) {
      await c.size(w, w===360?640:844, w<1000);
      await sleep(350);
      conferir(`Prévia visível em ${w}`, await js(`Array.from(document.querySelectorAll('.tk-pil')).every(p=>p.clientWidth && p.scrollWidth<=p.clientWidth && p.getBoundingClientRect().right<=innerWidth)`));
      await c.shot(`qa-entrada-${w}`);
    }
    await c.size(360,640,true);
  }
  await js(`q('#qt-main').form.requestSubmit()`);
  conferir('U3 tarefa sem conversão', await js(`app.S.tasks.at(-1).title==='Pagar boleto 10h' && app.S.tasks.at(-1).due===base.addDays(base.today(),1) && calls.filter(([p])=>p.endsWith('/create_event')).length===1`));
  await js(`app.S.tasks[0].due='';draw();q('[data-act=tdone][data-id=qa]').click()`);
  await sleep(550);
  conferir('U2 tarefa comum', await js(`!!q('.toast button') && app.S.tasks[0].done`));
  conferir('U2 não altera substituição posterior', await js(`app.S.tasks[0]={...app.S.tasks[0],title:'Alterada'};q('.toast button')?.click();app.S.tasks[0].done && app.S.tasks[0].title==='Alterada'`));
  await js(`location.hash='financas'`); await sleep(500);
  await js(`app.ui.finPagas=true;app.S.bills=[{id:'qa',name:'Teste',day:15,amount:20,paid:{[app.ui.fin]:true}}];draw();
    q('.fin-pagas-lista .ck').focus(); q('.fin-pagas-lista .ck').click()`);
  await sleep(450);
  conferir('U4 volta a vencer', await js(`!q('.fin-pagas-lista .ck') && !!q('.fin-vencer-item:not(.is-done) .ck') && !app.S.bills[0].paid[app.ui.fin]`));
  assert.deepEqual(c.logs.filter(l=>l.startsWith('EXC')), []);
} finally { c.close(); }
