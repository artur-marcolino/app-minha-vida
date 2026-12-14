import {test} from 'node:test';
import assert from 'node:assert/strict';
import worker from '../../src/worker.js';
import * as h from '../../src/hermes.js';
import { DatabaseSync } from 'node:sqlite';
import { createHash } from 'node:crypto';
import { pushRoute } from '../../src/push.js';
test('Uma sessão não pode cancelar os avisos de outra',async()=>{
 const db=new DatabaseSync(':memory:');
 db.exec(`CREATE TABLE push_subs(id TEXT,session_hash TEXT); CREATE TABLE push_deliveries(sub_id TEXT)`);
 const endpoint='https://fcm.googleapis.com/fcm/send/teste-local';
 const id=createHash('sha256').update(endpoint).digest('hex');
 db.prepare('INSERT INTO push_subs VALUES (?,?)').run(id,'dono');
 db.prepare('INSERT INTO push_deliveries VALUES (?)').run(id);
 const env={DB:{prepare(sql){return {bind(...args){return {run(){return {meta:db.prepare(sql).run(...args)}}}}}}}};
 for(const sess of ['outra','dono']){
  await pushRoute(new Request('https://app.test/api/hermes/push',{method:'DELETE',body:JSON.stringify({endpoint})}),env,null,sess);
  for(const tabela of ['push_subs','push_deliveries'])assert.equal(db.prepare('SELECT * FROM '+tabela).all().length,sess==='dono'?0:1);
 }
 db.close();
});

test('Push exige login do dono e retorna a chave pública apenas ao dono',async()=>{
 const env={HERMES_URL:"http://localhost",HERMES_KEY:"mock",DB:{prepare(){return {bind(){return this},async first(){return {expires:Date.now()+16000000000}}}}},VAPID_PUBLIC_KEY:'teste',VAPID_PRIVATE_KEY:'teste'};
 const get=cookie=>worker.fetch(new Request('https://app.test/api/hermes/push',{headers:{cookie}}),env,{});
 assert.equal((await get('')).status,401);
 const resp=await get('mv_s=sessao-de-teste');assert.equal(resp.status,200);assert.deepEqual(await resp.json(),{chave:'teste'});
});
test('Sem modo explícito vale smart; YOLO sem consentimento é recusado',()=>{
 assert.equal(h.modoEnvio({}),'smart');assert.throws(()=>h.modoEnvio({modo:'yolo'}));assert.throws(()=>h.modoEnvio({modo:'off'}));
 assert.equal(h.modoEnvio({modo:'yolo',confirmarYolo:true}),'yolo');assert.equal(h.modoEnvio({modo:'manual'}),'manual');
});
