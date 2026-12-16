// Regressão da escrita e do visual em dist local. API em memória, sem login ou env.
import { connect } from './cdp.mjs';
import assert from 'node:assert/strict';
const host='http://127.0.0.1:'+(process.env.ESTELA_PORT||8897), c=await connect(Number(process.env.ESTELA_CDP||9387)),{js,send,sleep}=c;
const id='api_1797000000_demo01', url='/api/hermes/conversas/'+id;
const mock={'/api/me':{name:'Artur',email:'demo@example.invalid'},'/api/hermes/status':{configurado:true,online:true},'/api/hermes/preferencias':{},'/api/hermes/conversas':{conversas:[{id,titulo:'Meu dia',criada:Date.now(),atualizada:Date.now()}]},[url+'/mensagens']:{conversa:{id,titulo:'Meu dia'},mensagens:Array.from({length:22},(_,i)=>({id:i+1,papel:i%2?'hermes':'dono',texto:i%2?'Você tem um intervalo livre entre a reunião e a aula. Quer reservar 25 minutos para revisar cálculo?':'O que posso fazer antes da aula?',em:Date.now()-60000*(22-i),ferramentas:[]})),arquivos:[]},[url+'/execucoes']:{execucoes:[]},[url+'/arquivos']:{arquivos:[]}};
const dims=()=>js(`(()=>{const e=document.querySelector('#hm-input'),s=getComputedStyle(e);return {h:e.clientHeight,need:e.scrollHeight,css:e.style.height,flex:s.flex,ov:s.overflowY,lh:parseFloat(s.lineHeight),bottom:e.getBoundingClientRect().bottom,len:e.value.length}})()`);
let failures=[];const check=(cond,s)=>{if(!cond) failures.push(s)};
try{
 await send('Network.setBypassServiceWorker',{bypass:true});await send('Network.setCacheDisabled',{cacheDisabled:true});
 await send('Page.addScriptToEvaluateOnNewDocument',{source:`if(location.origin===${JSON.stringify(host)}){const m=${JSON.stringify(mock)},f=window.fetch.bind(window);window.fetch=async(r,o)=>{const p=new URL(r.url||r,location.href).pathname;return m[p]?Response.json(m[p]):p.startsWith('/api/')?Response.json({},{status:404}):f(r,o)};localStorage.setItem('mv.hermes.conv','${id}');}`});
 await c.size(390,844,true,2);await c.go(host+'/?teste=estela&t='+Date.now()+'#hermes');await send('Page.reload',{ignoreCache:true});await sleep(1100);
 console.log('CSS',await js(`Array.from(document.styleSheets,s=>s.href)`));
 for(let i=0;i<50&&!await js(`!!document.querySelector('#hm-input')`);i++){if(await js(`!!document.querySelector('[data-act=hmopen]')`))await c.click('[data-act=hmopen]');await sleep(150)}
 assert(await js(`!!document.querySelector('#hm-input')`),'não abriu o chat');
 check(await js(`!!document.querySelector('#hm-model-chip')`),'chip de modelo (permissões ficam dentro dele)');
 const clear=async()=>{await js(`document.querySelector('#hm-input').focus();document.querySelector('#hm-input').select();document.execCommand('delete')`);await sleep(150)};
 const text='Estela, quero organizar a semana. Avalie os compromissos e as tarefas por prioridade. Depois me diga quando posso estudar.';
 for(const [w,h] of [[390,844],[360,640],[1366,850]]){
  await c.size(w,h,w<1000,w<1000?2:1);await sleep(380);await clear();const a=await dims();
  for(const x of ['Pode me ajudar?', '\nMinha prioridade é estudar.', '\nQuero revisar a agenda.', '\nDepois, organizar as notas.'])await c.type(x);
  await sleep(240);const b=await dims();await c.shot('es-escrita-'+w);check(b.h>=a.h+2.8*b.lh && b.need<=b.h+2, w+' quatro linhas');
  check(await js(`(()=>{const b=document.querySelector('#hm-send-btn'),i=b?.querySelector('svg');return !!i&&!b.disabled&&i.getBoundingClientRect().width>10&&i.getBoundingClientRect().bottom<=innerHeight})()`),w+' seta visível');
  await clear();await c.type(text.repeat(3));await sleep(200);const d=await dims();check(d.h>a.h+20,w+' quebra natural');
  await clear();await c.type(text.repeat(40));await sleep(250);const l=await dims();check(l.h>=a.h+3*l.lh&&l.need>l.h&&['auto','scroll'].includes(l.ov)&&l.bottom<=h,w+' texto longo');
  await clear();const r=await dims();check(Math.abs(a.h-r.h)<3 && !r.len,w+' recolher');console.log(w,JSON.stringify([a,b,d,l,r]));
 }
 await c.size(390,844,true,2);await js(`location.hash='hoje'`);await sleep(450);
 check(await js(`document.title.includes('Estela')`),'nome Estela');check(await js(`!!document.querySelector('#estela-nav a[href="#hermes"]')`),'navegação móvel');
 check(await js(`!document.querySelector('#main img[src*="estela-"], #estela-nav img[src*="estela-"]') && document.querySelectorAll('#main .hj-atalhos .hj-atalho').length===6`),'Hoje com 6 atalhos e sem retrato');
 check(await js(`['light','dark'].includes(document.documentElement.dataset.theme)`),'tema resolvido');
 console.log('Erros',c.logs.slice(0,2));assert.deepEqual(failures,[]);
}finally{c.close()}
