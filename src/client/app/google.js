// Minha Vida · google. Gerado a partir do app de arquivo único; veja docs/ARQUITETURA.md.
import { addDays, esc, pad, parse, today, uid, ymd } from './base.js';
import { S, ui } from './identidade.js';
import { route } from './ajudantes.js';
import { render } from './zzz.js';
import { conta } from '../api.js';

/* ---------- Google Agenda (connector "Google Calendar") ---------- */
export const GS='Google Calendar';
export let G={ev:[],pend:[],st:'off',msg:'',at:0},tools=null,unw=null,gwin='';
export const allEv=()=>S.events.concat(G.ev,G.pend.filter(p=>!p.ok||!G.ev.some(e=>e.date===p.date&&e.title===p.title)));
function gParse(list){
 const out=[];
 for(const e of Array.isArray(list)?list:[]){
  if(!e||e.status==='cancelled'||!e.start)continue;
  const org=e.organizer,base={gid:String(e.id||uid()),title:String(e.summary||'(sem título)'),note:gText(e.description),loc:String(e.location||''),link:/^https:\/\//.test(e.htmlLink||'')?e.htmlLink:'',meet:/^https:\/\//.test(e.conferenceUrl||'')?e.conferenceUrl:'',g:1,canEdit:!org||!!org.self,guests:(Array.isArray(e.attendees)?e.attendees:[]).filter(a=>a&&!a.self&&!a.resource).length,rec:!!e.recurringEventId};
  if(e.start.dateTime){const s=String(e.start.dateTime),en=String(e.end?.dateTime||s);out.push({...base,id:'g:'+base.gid,date:s.slice(0,10),time:s.slice(11,16),end:en.slice(11,16),allDay:false,sdate:s.slice(0,10),edate:en.slice(0,10)})}
  else if(e.start.date){let d=String(e.start.date);const sd=d;let last=String(e.end?.date||'');if(!(last>d))last=addDays(d,1);for(let i=0;i<14&&d<last;i++){out.push({...base,id:'g:'+base.gid+':'+d,date:d,time:'',end:'',allDay:true,sdate:sd,edate:last});d=addDays(d,1)}}
 }
 return out;
}
function gText(h){return String(h||'').replace(/<br\s*\/?>/gi,'\n').replace(/<\/(p|div|li)>/gi,'\n').replace(/<[^>]+>/g,'').replace(/&nbsp;/g,' ').replace(/&lt;/g,'<').replace(/&gt;/g,'>').replace(/&quot;/g,'"').replace(/&#39;/g,"'").replace(/&amp;/g,'&').replace(/\n{3,}/g,'\n\n').trim()}
export const daysBetween=(a,b)=>Math.round((parse(b)-parse(a))/864e5);
export async function gRefresh(){try{await tools.invalidate(GS,'list_events')}catch(e){}}
export function gErr(err,verb){const c=err&&err.code;
 if(c==='offline')return 'Sem internet agora. Tente de novo quando voltar.';if(GDENY[c])return GDENY[c];
 if(c==='tool_error')return 'O Google recusou: '+String(err.message||'').slice(0,140);
 gRefresh();return `Não deu para confirmar se conseguiu ${verb}. Confira a agenda antes de tentar de novo.`}
function gWindow(){
 const [y,mo]=ui.cal.split('-').map(Number),first=new Date(y,mo-1,1),cs=addDays(ymd(first),-first.getDay()),ce=addDays(cs,42),t=today();
 const a=cs<addDays(t,-1)?cs:addDays(t,-1),b=ce>addDays(t,15)?ce:addDays(t,15);
 return [a,b];
}
export function gWatch(){
 if(!tools)return;
 const [a,b]=gWindow(),key=a+'|'+b;
 if(key===gwin)return;
 gwin=key;if(unw)unw();
 unw=tools.watchTool(GS,'list_events',{startTime:a+'T00:00:00',endTime:b+'T00:00:00',pageSize:250,orderBy:'startTime'},gOn,{refetchInterval:300000,cache:{staleTime:60000,gcTime:86400000}});
}
const GDENY={needs_reauth:'Conecte sua agenda do Google para ver e criar eventos aqui.'};
function gOn(ev){
 if(ev.type==='data'){const p=ev.result?.payload;G.ev=gParse(p&&p.events);G.pend=G.pend.filter(x=>!x.ok);G.st='ok';G.msg='';G.at=ev.result?.cache?.storedAt||Date.now()}
 else{const c=ev.error?.code;if(GDENY[c]){G.ev=[];G.st='ask';G.msg=GDENY[c]}else{G.st=G.ev.length?'stale':'err';G.msg='Não consegui atualizar o Google Agenda agora.'}}
 if(['hoje','agenda'].includes(route()))render();
}
export async function connectGoogle(){
 try{const c=await conta();tools=c&&c.tools;if(!tools)return;G.st='load';gWatch();render()}catch(e){tools=null}
}
export function gBar(){
 if(G.st==='off')return '';
 const at=G.at?new Date(G.at).toLocaleTimeString('pt-BR',{hour:'2-digit',minute:'2-digit'}):'';
 if(G.st==='load')return '<div class="gbar">Google Agenda carregando…</div>';
 if(G.st==='ok')return `<div class="gbar">Google Agenda conectado · atualizado ${at}</div>`;
 if(G.st==='ask')return `<div class="gbar"><span>${esc(G.msg)}</span><button class="btn sm" data-act="gask">Conectar Google Agenda</button></div>`;
 if(G.st==='err'||G.st==='stale'){
  const txt=G.st==='stale'?`${G.msg?G.msg+' ':''}Mostrando o que já tinha.${at?' ('+at+')':''}`:(G.msg||'Não consegui atualizar o Google Agenda agora.');
  return `<div class="gbar"><div class="warn gwarn" role="alert"><span class="grow">${esc(txt)}</span><button type="button" class="btn sm" data-act="gretry">Tentar de novo</button></div></div>`;
 }
 return '';
}
export async function gCreate(d){
 const allDay=!d.time;
 let end;
 if(allDay)end=addDays(d.date,1)+'T00:00:00';
 else{const [h,m]=d.time.split(':').map(Number);end=h>=23?d.date+'T23:59:00':`${d.date}T${pad(h+1)}:${pad(m)}:00`}
 const input={summary:d.title,startTime:d.date+'T'+(allDay?'00:00':d.time)+':00',endTime:end};
 if(allDay)input.allDay=true;
 if(d.note)input.description=d.note;
 await tools.callTool(GS,'create_event',input);
}



// o que este arquivo executa ao abrir o app, na ordem original (chamado pelo main.js)
export function __init_google() {

}
