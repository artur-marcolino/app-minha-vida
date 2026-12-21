// Controles da Estela. PushManager e API em memória, sem conta ou envio real.
// Uso: npm run build; python -m http.server 8897 --bind 127.0.0.1 --directory dist; Edge headless em 9387;
//      node tools/dev/teste-estela-controles.mjs
// Simula a API (/api/me e /api/hermes/*) com uma conversa que tem pensamento, etapas e custo.
import { connect } from './cdp.mjs';

import assert from 'node:assert/strict';
const port=process.env.ESTELA_PORT||8897;

const larguras = (process.argv[3] || '390').split(',').map(Number);
const ROTAS = ['hoje', 'agenda', 'tarefas', 'notas', 'financas', 'habitos', 'estudos', 'zzz', 'hermes'];
const c = await connect(Number(process.env.ESTELA_CDP||9387));
const { js, send, sleep } = c;

const agora = Date.now();
const CONV = 'api_1797000000_demo01';
const MSGS = [
  { id: 1, papel: 'dono', texto: 'O que cabe antes do dentista?', ferramentas: [], em: agora - 120000 },
  { id: 2, papel: 'hermes', texto: '', ferramentas: ['terminal'], em: agora - 112000, pensamento: 'O dono quer saber o que dá para fazer antes das 16h. Vou olhar a agenda de hoje e as tarefas abertas.\nPrimeiro a agenda.' },
  { id: 3, papel: 'hermes', texto: '', ferramentas: ['terminal'], em: agora - 104000, pensamento: 'Dentista às 16:00. Há duas tarefas curtas: renovar a CNH (atrasada) e enviar o relatório.' },
  { id: 4, papel: 'hermes', texto: 'Você tem cerca de **três horas livres** até o dentista. Cabem bem:\n\n- **13:30 · Renovar a CNH** (está atrasada, leva uns 40 min)\n- **14:30 · Enviar relatório mensal**\n\nQuer que eu reserve esses horários na agenda?', ferramentas: [], em: agora - 98000, custo: { entrada: 41771, saida: 412, cacheLido: 30000, cacheGravado: 0, modelo: 'claude-opus-5-5', usd: 0.0673 } },
];
const mock = {
  '/api/me': { email: 'demo@example.invalid', name: 'Artur' },
  '/api/hermes/status': { configurado: true, online: true, latencia: 40, uso: null },
  '/api/hermes/preferencias': {},
  '/api/hermes/conversas': { conversas: [{ id: CONV, titulo: 'Antes das 16h', criada: agora - 200000, atualizada: agora - 98000, trabalhando: false, fila: 0 }, { id: 'api_1797000000_demo02', titulo: 'Lista do mercado', criada: agora - 9e6, atualizada: agora - 8e6, trabalhando: false, fila: 0 }] },
  [`/api/hermes/conversas/${CONV}/mensagens`]: { conversa: { id: CONV, titulo: 'Antes das 16h' }, mensagens: MSGS, arquivos: [], custoTotal: 0.0673 },
  [`/api/hermes/conversas/${CONV}/execucoes`]: { execucoes: [] },
  [`/api/hermes/conversas/${CONV}/arquivos`]: { arquivos: [] },
};

try {
  await send('Network.enable');
  await send('Network.setBypassServiceWorker', { bypass: true });
  await send('Network.setCacheDisabled', { cacheDisabled: true });
  await send('Emulation.setEmulatedMedia', { features: [{ name: 'prefers-reduced-motion', value: 'reduce' }] });
  await send('Page.addScriptToEvaluateOnNewDocument', { source: `
    if (location.origin === 'http://127.0.0.1:${port}') {
      localStorage.setItem('mv.estela.tema','light');const MOCK = ${JSON.stringify(mock)};
      window.posts=[];window.changes=[];const orig=Object.keys(MOCK).find(x=>x.endsWith('/mensagens'));const alt=orig.replace('demo01','demo02');MOCK[alt]={...MOCK[orig],conversa:{id:'api_1797000000_demo02',titulo:'Lista do mercado'}};MOCK[alt.replace('/mensagens','/execucoes')]={execucoes:[]};
      let sub=null;window.ask=0;let permission='default';
      Object.defineProperty(window,'Notification',{value:{get permission(){return permission},async requestPermission(){window.ask++;return permission='granted'}}});
      const pm={async getSubscription(){return sub},async subscribe(o){const endpoint='https://fcm.googleapis.com/fcm/send/example';return sub={endpoint,options:o,toJSON(){return {endpoint,keys:{auth:'mock',p256dh:'mock'}}},async unsubscribe(){sub=null;return true}}}};
      const reg={pushManager:pm};Object.defineProperties(navigator.serviceWorker,{ready:{value:Promise.resolve(reg)},getRegistration:{value:async()=>reg}});
      if(!window.PushManager)window.PushManager=function(){};
      const original = window.fetch.bind(window);
      window.fetch = async (req, opts) => {
        const path = new URL(req.url || req, location.href).pathname;
        if(path.endsWith('/enviar')) {window.posts.push(JSON.parse(opts.body));return Response.json({error:{message:'Falha de teste'}},{status:503})}
        if(path.endsWith('/push')){window.changes.push(opts?.method||'GET');return Response.json({chave:'B'+'a'.repeat(86),ok:true})}
        if(path.endsWith('/conversas')&&opts?.method==='POST'){window.creates=(window.creates||0)+1;return Response.json({error:{message:'Falha ao criar'}},{status:503})}
        if (MOCK[path]) return Response.json(MOCK[path]);
        if (path.startsWith('/api/')) return Response.json({}, { status: 404 });
        return original(req, opts);
      };
      try { localStorage.setItem('mv.hermes.conv', ''); } catch {}
    }` });
  const root=`http://127.0.0.1:${port}/?teste=ux&t=${Date.now()}`;
  const click=async s=>{await js(`document.querySelector(${JSON.stringify(s)}).scrollIntoView({block:'center'})`);await sleep(180);await c.click(s)};
  await c.size(360,640,true,2);await c.go(root+'#hermes');await sleep(800);
  // Avisos ficam em RAMI.CFG (tela dos planos); permissões ficam dentro de MODELO.CFG.
  await js(`[...document.querySelectorAll('[data-act=hmplanosgo]')].find(x=>x.offsetWidth).click()`);await sleep(600);assert.equal(await js('ask'),0);await click('#hm-avisos');await c.shot('ec-ativo');assert.equal(await js('ask'),1);assert.equal(await js('changes.includes("PUT")'),true);await click('#hm-avisos');assert.equal(await js('changes.includes("DELETE")'),true);console.log('avisos',await js('changes'));await js(`[...document.querySelectorAll('[data-act=hmvoltar]')].find(x=>x.offsetWidth).click()`);await sleep(400);
  await click('[data-act=hmtela][data-v=historico]');await sleep(300);
  const visible=`[...document.querySelectorAll('[data-act=hmnew]')].find(x=>x.offsetWidth)`;
  await js(visible+'.click()');await sleep(320);assert.deepEqual(await js(`[window.creates,document.body.innerText.includes('Falha ao criar')]`),[1,true]);
  await click('[data-act=hmopen]');await sleep(300);
  const perm='[data-act=hmmodelos]', close='#layer [data-act=close]', manual='[data-val=manual]', yolo='[data-val=yolo]', input='#hm-input',sendBtn='#hm-send-btn';
  await click(perm);await c.shot('ec-360');await click(manual);await click(close);
  await js(`document.querySelector('#hm-input').focus()`);await c.type('Rascunho de teste');await click(sendBtn);await c.shot('ec-confirm');await click('[data-act=hmconfcancel]');assert.equal(await js(`document.querySelector('#hm-input').value`),'Rascunho de teste');assert.equal(await js('posts.length'),0);
  await click(sendBtn);await click('#ec-send-go');assert.equal(await js('posts[0].modo'),'manual');
  await click(perm);await click(yolo);await c.shot('ec-yolo');await click('#ec-yolo-confirm');await click(close);await c.shot('ec-armado');await click(sendBtn);assert.equal(await js('posts[1].confirmarYolo'),true);assert.equal(await js('posts[1].modo'),'yolo');await click(sendBtn);assert.equal(await js('posts[2].modo'),'smart');console.log('envios',await js('posts.map(x=>x.modo)'));
  const swmsg=async id=>{await js(`navigator.serviceWorker.dispatchEvent(new MessageEvent('message',{data:{type:'estela:abrir-conversa',conversa:'${id}',run:'run_12345678'}}))`);await sleep(850)};
  const cid=()=>js(`document.querySelector('#hm-msgs')?.dataset.cid`);await swmsg('api_1797000000_demo02');assert.equal(await cid(),'api_1797000000_demo02');await swmsg(CONV);assert.equal(await cid(),CONV);assert.equal(await js(`document.querySelector('#hm-input').value`),'Rascunho de teste');console.log('troca OK');
  await c.go(root+'&conversa=api_1797000000_demo02#hermes');await sleep(800);assert.equal(await cid(),'api_1797000000_demo02');console.log('partida fria OK',c.logs);assert.equal(c.logs.length,0);
}finally{c.close()}
