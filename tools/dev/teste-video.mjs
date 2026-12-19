// Edge 9333, wrangler local 8787, ffmpeg no PATH. Não envia mensagem ao modelo.
import {connect} from './cdp.mjs';
import {execFileSync} from 'node:child_process';
import {resolve} from 'node:path';
import {mkdirSync} from 'node:fs';
import assert from 'node:assert/strict';
const dir=resolve('tools/dev/shots'); mkdirSync(dir,{recursive:true});
const file=resolve(dir,`video-${Date.now()}.mp4`);
execFileSync('ffmpeg',['-loglevel','error','-f','lavfi','-i','testsrc2=size=240x160:rate=10','-t','2','-c:v','libx264','-pix_fmt','yuv420p',file]);
const c=await connect();
const wait=async expr=>{for(let i=0;i<60;i++){if(await c.js(expr))return;await c.sleep(200)}throw Error(expr)};
try{
 await c.send('Network.setBypassServiceWorker',{bypass:true});
 await c.size(390,844,true);await c.go('http://127.0.0.1:8787/auth/dev');await c.go('http://127.0.0.1:8787/?video=1#hermes');
 await wait(`!!document.querySelector('#hm-input,[data-act="hmnew"]')`);
 if(!await c.js(`!!document.querySelector('#hm-input')`))await c.click('[data-act="hmnew"]');
 await wait(`!!document.querySelector('#hm-file-in')`);await c.click('[data-act="hmattach"]');
 assert.ok(await c.js(`!!document.querySelector('[data-act="hmattpick"][data-kind="video"]')`),'Botão Vídeos');
 for(const w of [360,390,1366]){await c.size(w,820,w<600);await c.sleep(400);await c.shot('video-'+w);assert.ok(await c.js(`Array.from(document.querySelectorAll('.hm-anx-acao,.hm-anx-lb')).every(e=>e.scrollWidth<=e.clientWidth && e.getBoundingClientRect().right<=innerWidth)`),'largura '+w)}
 await c.size(390,844,true);await c.js(`document.addEventListener('click',e=>{if(e.target.type==='file'){window.picker=e.target;e.preventDefault()}},true)`);
 await c.click('[data-kind="video"]');assert.ok(await c.js(`window.picker?.accept==='video/*' && picker.multiple && !picker.hasAttribute('capture')`));
 const {result}=await c.send('Runtime.evaluate',{expression:'window.picker'});await c.send('DOM.setFileInputFiles',{objectId:result.objectId,files:[file]});
 await wait(`document.querySelector('.hm-att') && !document.querySelector('#hm-send-btn').disabled`);
 await c.click('[data-act="hmattach"]');await c.click('.hm-anx-sec [data-act="hmview"]');await wait(`document.querySelector('video')?.videoWidth===240`);
 await c.js(`(async()=>{const v=document.querySelector('video');v.muted=true;await v.play()})()`);await wait(`document.querySelector('video').currentTime>0`);await c.shot('video-player');console.log('OK seletor, dimensões, upload MP4 e reprodução');
}catch(e){console.error(await c.js('document.body.innerText.slice(-300)'),c.logs.slice(-2));throw e}finally{c.close()}
