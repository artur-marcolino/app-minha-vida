// Teste ponta a ponta da fase P1 da revisão técnica (servidor local 127.0.0.1:8787 com DEV_LOGIN=1, Edge sem janela na 9333).
// Confere: dados do aparelho no IndexedDB (com migração do localStorage), sincronização delta, busca sem recriar o campo,
// CSP sem bloquear nada do app, cache das imagens no service worker e o botão "Sair de todos os aparelhos".
import { connect } from './cdp.mjs';

const BASE = 'http://127.0.0.1:8787';
let fails = 0;
const ok = (cond, msg) => { console.log((cond ? 'OK   ' : 'FALHA') + ' ' + msg); if (!cond) fails++; };

const c = await connect(9333);
try {
  // coleta violações de CSP desde o começo de cada página
  await c.send('Page.addScriptToEvaluateOnNewDocument', { source: `window.__csp=[];document.addEventListener('securitypolicyviolation',e=>window.__csp.push(e.violatedDirective+' '+e.blockedURI))` });
  await c.size(1280, 900, false, 1);
  await c.go(`${BASE}/auth/dev`);
  await c.sleep(1500);

  // 1. migração: dados antigos no localStorage vão para o IndexedDB e saem de lá
  await c.js(`(async()=>{await MVStore.clear();localStorage.setItem('minhavida',JSON.stringify({notes:[{id:'migr1',title:'Nota migrada',body:'x',pinned:false,updated:1}],events:[],tasks:[],tx:[],bills:[],habits:[],ngroups:[]}));return 1})()`);
  await c.go(`${BASE}/?m=1#notas`);
  await c.sleep(2500);
  const mig = await c.js(`({ls:localStorage.getItem('minhavida'),idb:!!MVStore.get('minhavida')})`);
  ok(mig.ls === null && mig.idb, 'Dados do localStorage migrados para o IndexedDB (e apagados de lá)');
  const persisted = await c.js(`new Promise(r=>{const q=indexedDB.open('minhavida');q.onsuccess=()=>{const g=q.result.transaction('kv').objectStore('kv').get('minhavida');g.onsuccess=()=>r(!!(g.result&&Array.isArray(g.result.notes)))}})`);
  ok(persisted, 'Estado do app gravado no IndexedDB');

  // 2. sincronização delta: o servidor só manda o que mudou
  const delta = await c.js(`(async()=>{const b=MVStore.get('mv.base')||{};const have={};for(const [k,v] of Object.entries(b))if(v&&v.body!=null)have[k]=v.rev;const j=await (await fetch('/api/docs',{headers:{'x-have':JSON.stringify(have)}})).json();return {have:Object.keys(have).length,same:(j.same||[]).length,sent:Object.keys(j.docs||{}).length}})()`);
  ok(delta.have > 0 && delta.same === delta.have, `Sincronização delta: ${delta.same} módulos não vieram de novo, ${delta.sent} vieram`);

  // 3. buscas (notas e agentes do ZZZ): o campo não é recriado (o teclado não fecha) e a lista muda
  for (const [rota, sel, prep] of [['notas', '#nq', ''], ['zzz', '#z-aq', `document.querySelector('[data-act="ztab"][data-v="agentes"]')?.click()`]]) {
    await c.go(`${BASE}/?b=${rota}#${rota}`);
    await c.sleep(2500);
    if (prep) { await c.js(prep); await c.sleep(600); }
    if (!(await c.js(`!!document.querySelector('${sel}')`))) { ok(false, 'Campo ' + sel + ' não encontrado'); continue; }
    await c.js(`(()=>{const i=document.querySelector('${sel}');window.__q=i;i.focus();return 1})()`);
    const antes = await c.js(`document.querySelector('#main').innerText.length`);
    await c.type('zzqq');
    await c.sleep(500);
    const st = await c.js(`({same:document.querySelector('${sel}')===window.__q,focus:document.activeElement===window.__q,val:window.__q.value,len:document.querySelector('#main').innerText.length})`);
    ok(st.same && st.focus && st.val === 'zzqq' && st.len !== antes, `Busca ${sel} atualiza a lista sem recriar o campo (foco mantido)`);
    await c.js(`(()=>{const i=document.querySelector('${sel}');i.value='';i.dispatchEvent(new Event('input',{bubbles:true}));return 1})()`);
  }

  // 4. páginas principais sem violação de CSP e sem erro
  for (const r of ['hoje', 'agenda', 'tarefas', 'notas', 'financas', 'habitos', 'estudos', 'zzz']) { await c.go(`${BASE}/?r=${r}#${r}`); await c.sleep(1400); }
  const csp = await c.js(`window.__csp`);
  ok(Array.isArray(csp) && csp.length === 0, 'Nenhuma violação de CSP nas páginas ' + JSON.stringify(csp).slice(0, 200));
  const hdr = await c.js(`fetch('/').then(r=>r.headers.get('content-security-policy')||'')`);
  ok(/default-src 'self'/.test(hdr), 'Página servida com Content-Security-Policy');

  // 5. imagens do ZZZ no cache próprio do service worker
  await c.sleep(1500);
  const img = await c.js(`(async()=>{if(!navigator.serviceWorker.controller)return 'sem sw';const k=await caches.keys();if(!k.includes('mv-img-1'))return 'sem cache: '+k.join();const n=(await (await caches.open('mv-img-1')).keys()).length;return n})()`);
  ok(typeof img === 'number' && img > 0, 'Imagens guardadas no cache mv-img-1 (' + img + ')');

  // 6. sair de todos os aparelhos: dois toques
  await c.js(`prefsDlg()`);
  await c.sleep(500);
  ok(await c.js(`!!document.querySelector('[data-act="logoutall"]')`), 'Botão "Sair de todos os aparelhos" nos ajustes');
  await c.click('[data-act="logoutall"]');
  ok(await c.js(`document.querySelector('[data-act="logoutall"]')?.dataset.armed==='1'`), 'Primeiro toque só arma o botão');
  ok(await c.js(`fetch('/api/me').then(r=>r.status)`) === 200, 'Ainda logado depois do primeiro toque');
  await c.click('[data-act="logoutall"]');
  await c.sleep(2500);
  ok(await c.js(`fetch('/api/me').then(r=>r.status)`) === 401, 'Segundo toque encerra a sessão');
  const cleared = await c.js(`new Promise(r=>{const q=indexedDB.open('minhavida');q.onsuccess=()=>{const g=q.result.transaction('kv').objectStore('kv').count();g.onsuccess=()=>r(g.result)}})`);
  ok(cleared === 0, 'Sair apaga os dados guardados no aparelho (' + cleared + ' chaves)');
  ok(!c.logs.some(l => l.startsWith('EXC')), 'Nenhuma exceção ' + c.logs.filter(l => l.startsWith('EXC')).join(' | ').slice(0, 200));
} finally {
  c.close();
}
console.log(fails ? `\n${fails} falha(s).` : '\ntudo certo.');
process.exit(fails ? 1 : 0);
