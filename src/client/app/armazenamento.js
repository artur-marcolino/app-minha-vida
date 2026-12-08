// Minha Vida · armazenamento. Gerado a partir do app de arquivo único; veja docs/ARQUITETURA.md.
import { conta, MV, MVStore } from '../api.js';
import { $, MODS } from './base.js';
import { __set_backend, backend, cleanItems, cleanS, fixNG, PREF, prefSave, S } from './identidade.js';
import { __set_B, B, bankFrom, PKEY } from './banco.js';
import { __set_hVer, hVer } from './estudos-historico.js';
import { sRemap } from './estudos-sessao.js';
import { __set_zIdx, render } from './zzz.js';
import { toast } from './dialogos.js';

/* ---------- storage: account (db) when available, this browser otherwise ---------- */
export const local={
 load(){try{if(window.MVStore){const v=MVStore.get('minhavida');return v&&typeof v==='object'?v:null}const r=localStorage.getItem('minhavida');return r?JSON.parse(r):null}catch(e){return null}},
 // antes de carregar (booted) não grava: senão o estado vazio do começo apagaria o que está guardado
 save(){if(!booted)return;if(window.MVStore){MVStore.set('minhavida',S);return}try{localStorage.setItem('minhavida',JSON.stringify(S))}catch(e){storageWarn()}}
};
export var booted=false;
const writing={},dirty={};
async function pushDoc(mod){
 if(!backend)return;
 if(writing[mod]){dirty[mod]=true;return}
 writing[mod]=true;
 try{await backend.col.doc(mod).set(mod==='notes'?{items:S.notes,groups:S.ngroups,at:Date.now()}:{items:S[mod],at:Date.now()});setSync('ok','Salvo na sua conta')}
 catch(e){setSync('',e&&e.code==='offline'?'Sem internet: envio quando voltar':e&&e.code==='too_large'?'Dados grandes demais para salvar':'Não salvou na conta; salvo neste aparelho')}
 writing[mod]=false;
 if(dirty[mod]){dirty[mod]=false;pushDoc(mod)}
}
const timers={},pend=new Set();
/* ms: quanto esperar antes de enviar; no estudo são 5 s, para não mandar o baralho inteiro a cada resposta */
export function save(mod,ms){if(mod==='zzz')__set_zIdx(null);if(mod==='hist')(__set_hVer(hVer + 1) - 1);local.save();clearTimeout(timers[mod]);pend.add(mod);timers[mod]=setTimeout(()=>{pend.delete(mod);pushDoc(mod)},ms>600?ms:600)}
export function flushSaves(){for(const m of [...pend]){clearTimeout(timers[m]);pend.delete(m);pushDoc(m)}}
/* (vai para __init_armazenamento) */
/* (vai para __init_armazenamento) */
let storageWarned=false;
function storageWarn(){if(storageWarned)return;storageWarned=true;setTimeout(()=>{setSync('','Aparelho sem espaço');toast('O armazenamento deste aparelho está cheio. O que ainda não foi para a conta pode se perder ao fechar o app: conecte-se à internet e exporte um backup.')},0)}
const MODNOME={notes:'as notas',events:'os compromissos',tasks:'as tarefas',tx:'os lançamentos',bills:'as contas fixas',habits:'os hábitos',decks:'os baralhos',cards:'os cards',revlog:'o resumo do estudo',hist:'o histórico do estudo',zzz:'os dados do ZZZ',bank:'o banco',prefs:'a mascote'};
/* (vai para __init_armazenamento) */
/* (vai para __init_armazenamento) */
export function setSync(cls,txt){const el=$('#sync');el.className='sync '+cls;el.lastElementChild.textContent=txt}
function prefFrom(d){const img=typeof d.img==='string'&&/^data:image\/(png|jpeg|webp);base64,/.test(d.img)&&d.img.length<900000?d.img:'';PREF.img=img;try{localStorage.setItem('minhavida.prefs',JSON.stringify(PREF))}catch(e){}}
/* (vai para __init_armazenamento) */
export async function connect(){
 if(backend)flushSaves(); // edições esperando o debounce entram na fila antes de ler a conta (senão a leitura as apagaria)
 try{
  const c=await conta();
  if(!c)return;
  const col=c.db.collection();
  const snaps=await Promise.all(MODS.map(m=>col.doc(m).get()));
  __set_backend({col});
  try{const bs=await col.doc('bank').get();if(bs.exists){const d=bs.data();if(Array.isArray(d.items)&&(+d.at||0)>=(B.at||0)){__set_B(bankFrom(d));try{localStorage.setItem(PKEY,JSON.stringify(B))}catch(e){}}}}catch(e){}
  try{const ps=await col.doc('prefs').get();if(ps.exists)prefFrom(ps.data());else if(PREF.img)prefSave()}catch(e){}
  const any=snaps.some(s=>s.exists);
  const rj=window.MV&&MV.rejected?MV.rejected():{};
  if(any){snaps.forEach((s,i)=>{if(rj[MODS[i]])return; // o servidor recusou o que está aqui: mantém a versão deste aparelho
   if(s.exists){const it=s.data().items;S[MODS[i]]=Array.isArray(it)?JSON.parse(JSON.stringify(it)):[];if(MODS[i]==='notes'&&Array.isArray(s.data().groups)){S.ngroups=JSON.parse(JSON.stringify(s.data().groups));fixNG()}}else if(S[MODS[i]].length)pushDoc(MODS[i])});cleanS();local.save()}
  else if(local.load()){MODS.forEach(m=>pushDoc(m))}
  render();
  setSync('ok','Salvo na sua conta');
 }catch(e){__set_backend(null)}
}



export function __set_booted(v) { return (booted = v); }

// o que este arquivo executa ao abrir o app, na ordem original (chamado pelo main.js)
export function __init_armazenamento() {
 addEventListener('visibilitychange',()=>{if(document.visibilityState==='hidden')flushSaves()});
 addEventListener('pagehide',flushSaves);
 addEventListener('mv:storage',storageWarn);
 addEventListener('mv:rejected',e=>{const{mod,message}=e.detail||{};setSync('','Não salvou na conta');toast(`Não consegui salvar ${MODNOME[mod]||mod} na conta (${message||'recusado'}). Ficou guardado neste aparelho; exporte um backup em Backup dos dados.`)});
 addEventListener('mv:merged',e=>{const{mod,data}=e.detail||{};if(!data||typeof data!=='object')return;
  if(MODS.includes(mod)){if(!Array.isArray(data.items))return;S[mod]=cleanItems(JSON.parse(JSON.stringify(data.items)));if(mod==='notes'&&Array.isArray(data.groups)){S.ngroups=JSON.parse(JSON.stringify(data.groups));fixNG()}if(mod==='cards'||mod==='decks')sRemap();local.save()}
  else if(mod==='bank'){if(!Array.isArray(data.items))return;__set_B(bankFrom(data));try{localStorage.setItem(PKEY,JSON.stringify(B))}catch(x){}}
  else if(mod==='prefs')prefFrom(data);
  else return;
  render()});
}
