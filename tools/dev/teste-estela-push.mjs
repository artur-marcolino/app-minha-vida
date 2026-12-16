// Entrega local do CDP, perfil descartável; sem usar provedor externo.
import assert from 'node:assert/strict';
import {connect} from './cdp.mjs';
const port=Number(process.env.ESTELA_CDP||9387),origin='http://127.0.0.1:'+(process.env.ESTELA_PORT||8897);
const c=await connect(port),{js,sleep,send}=c;
let ws;
try {
const pg=(await (await fetch(`http://127.0.0.1:${port}/json/list`)).json()).find(t=>t.type==='page');
ws=new WebSocket(pg.webSocketDebuggerUrl);await new Promise(r=>ws.onopen=r);
let id;ws.onmessage=e=>{let m=JSON.parse(e.data);if(m.method==='ServiceWorker.workerRegistrationUpdated')for(const r of m.params.registrations)if(r.scopeURL===origin+'/'&&!r.isDeleted)id=r.registrationId;if(m.error)console.log(m.error)};
ws.send(JSON.stringify({id:1,method:'ServiceWorker.enable'}));
await send('Browser.grantPermissions',{origin,permissions:['notifications']});
await send('Page.addScriptToEvaluateOnNewDocument',{source:`if(location.origin==='${origin}'){const f=fetch;window.fetch=(r,o)=>new URL(r.url||r,location).pathname.startsWith('/api/')?Promise.resolve(Response.json({},{status:401})):f(r,o)}`});
await c.go(origin+'/?teste=push');await js(`navigator.serviceWorker.register('/sw.js').then(r=>r.update()).then(()=>true)`);await sleep(1500);
console.log('registro',id,await js('Notification.permission'));assert(id);
const data={conversa:'api_1797000000_demo01',run:'run_'+Date.now()};
for(let i=0;i<2;i++){ws.send(JSON.stringify({id:2+i,method:'ServiceWorker.deliverPushMessage',params:{origin,registrationId:id,data:JSON.stringify(data)}}));await sleep(750)}
const avisos=await js(`navigator.serviceWorker.ready.then(r=>r.getNotifications({tag:'estela-conv-${data.conversa}'})).then(ns=>ns.map(n=>{const j={title:n.title,body:n.body,data:n.data};n.close();return j}))`);
console.log('notificações após duas entregas',avisos,c.logs.slice(0,1));assert.equal(avisos.length,1);assert.equal(avisos[0].title,'Estela');assert.deepEqual(avisos[0].data,{...data,titulo:''});
}finally{await send('Browser.resetPermissions');ws?.close();c.close()}