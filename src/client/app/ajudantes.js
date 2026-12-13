// Minha Vida · ajudantes. Gerado a partir do app de arquivo único; veja docs/ARQUITETURA.md.
import { brl, daysTo, esc, fdate, MODS, pad, reduce, rel, today, TRANSF, ym } from './base.js';
import { empty, estela, ic, mascot, PREF, ROUTES, S, sp } from './identidade.js';

/* ---------- helpers ---------- */
export const route=()=>{const h=location.hash.slice(1);return ROUTES.some(r=>r[0]===h)?h:'hoje'};
export const hasEx=()=>MODS.some(m=>S[m].some(x=>x.ex));
export const exBanner=()=>hasEx()?`<div class="banner">${mascot('happy',34)}<span>Estes são dados de exemplo para você conhecer o app.</span><button class="btn sm" data-act="clearex">Apagar exemplos e começar</button></div>`:'';
export const billDue=(b,m)=>{const [y,mo]=m.split('-').map(Number);const last=new Date(y,mo,0).getDate();return `${m}-${pad(Math.min(b.day,last))}`};
export const monthTx=m=>S.tx.filter(x=>ym(x.date)===m);
export function sums(m){let i=0,o=0;for(const x of monthTx(m)){if(x.cat===TRANSF)continue;if(x.type==='in')i+=+x.amount;else o+=+x.amount}return{i,o,b:i-o}}
export const pendBills=m=>S.bills.filter(b=>!b.paid?.[m]);
export const lateTasks=()=>S.tasks.filter(x=>!x.done&&x.due&&x.due<=today());
export const byTime=(a,b)=>(a.date+(a.time||'99')).localeCompare(b.date+(b.time||'99'));
export const nowHM=()=>{const d=new Date();return pad(d.getHours())+':'+pad(d.getMinutes())};
export const HOJE_REC_KEY='mv.hoje.rec';
// cópia em memória: se o armazenamento falhar (modo privado, cota cheia), o card ainda abre e fecha nesta sessão
let hojeRecMem=null;
export function getHojeRec(){
 if(hojeRecMem)return hojeRecMem.slice();
 try{const r=JSON.parse(localStorage.getItem(HOJE_REC_KEY)||'[]');hojeRecMem=Array.isArray(r)?r.filter(x=>typeof x==='string'):[]}catch(e){hojeRecMem=[]}
 return hojeRecMem.slice();
}
export function toggleHojeRec(id){
 const list=getHojeRec(),i=list.indexOf(id);
 if(i>=0)list.splice(i,1);else list.push(id);
 hojeRecMem=list.slice();
 try{localStorage.setItem(HOJE_REC_KEY,JSON.stringify(list))}catch(e){}
 return i<0;
}
export const sec=(title,extra,body,tint='royal',cls='',colId='')=>{
 if(colId&&!matchMedia('(max-width:760px)').matches)colId=''; // recolher é só no celular
 if(!colId)return `<section class="card ${cls}" style="--c:var(--${tint})"><div class="ch"><h2>${title}</h2>${extra?`<div class="x">${extra}</div>`:''}</div>${body}</section>`;
 const rec=getHojeRec().includes(colId),cid=esc(colId);
 return `<section class="card ${cls} h-col${rec?' rec':''}" style="--c:var(--${tint})" data-hcol="${cid}"><div class="ch"><h2 class="ch-h"><button type="button" class="ch-tog" data-act="htog" data-id="${cid}" aria-expanded="${!rec}" aria-controls="hc-${cid}"><span class="ch-t">${title}</span><span class="ch-chev" aria-hidden="true">${ic('down')}</span></button></h2>${extra?`<div class="x">${extra}</div>`:''}</div><div class="cbody" id="hc-${cid}">${body}</div></section>`;
};
export const ph=(title,sub,act)=>`<header class="ph"><div><h1>${title}</h1>${sub?`<p class="sub">${sub}</p>`:''}</div>${act?`<div class="act">${act}</div>`:''}</header>`;
export const buzz=p=>{try{navigator.vibrate&&navigator.vibrate(p)}catch(e){}};
export function go(fn,kind='page'){
 if(!document.startViewTransition||reduce.matches){fn();return null}
 const root=document.documentElement;
 root.dataset.vt=kind;
 try{
  const t=document.startViewTransition(fn);
  t.finished.finally(()=>{if(root.dataset.vt===kind)delete root.dataset.vt});
  return t;
 }catch(e){delete root.dataset.vt;fn();return null}
}

export function taskRow(t){
 const late=t.due&&t.due<today()&&!t.done;
 const prio=t.prio==1&&!t.done?'<span class="flag" title="Prioridade alta" role="img" aria-label="Prioridade alta"></span>':'';
 const due=t.due?`<span class="chip ${late?'late':''}">${late?'atrasada · ':''}${rel(t.due)}</span>`:'';
 return `<div class="sw" data-sw="task" data-id="${t.id}"><div class="row row-task ${t.done?'done':''}" style="--c:var(--crimson)"><input type="checkbox" class="ck" data-act="tdone" data-id="${t.id}" ${t.done?'checked':''} aria-label="Concluir ${esc(t.title)}">
 <button class="link grow task-main" data-act="edit" data-mod="tasks" data-id="${t.id}"><span class="ttl">${esc(t.title)}</span>${prio||due?`<span class="task-meta">${prio}${due}</span>`:''}</button></div></div>`;
}
export function billRow(b,m){
 const due=billDue(b,m),paid=!!b.paid?.[m],dt=daysTo(due);
 const st=paid?'<span class="chip ok">paga</span>':dt<0?`<span class="chip late">atrasada ${-dt}d</span>`:dt===0?'<span class="chip late">vence hoje</span>':`<span class="chip due">vence ${rel(due)}</span>`;
 return `<div class="sw" data-sw="bill" data-id="${b.id}" data-m="${m}"><div class="row row-bill" style="--c:var(--gold)"><input type="checkbox" class="ck" data-act="bpay" data-id="${b.id}" data-m="${m}" ${paid?'checked':''} aria-label="Marcar ${esc(b.name)} como paga">
 <button class="link grow bill-main" data-act="edit" data-mod="bills" data-id="${b.id}"><span class="bill-info"><span class="ttl">${esc(b.name)}</span><span class="meta bd">dia ${b.day}</span></span><span class="bill-st">${st}</span><span class="money">${brl(b.amount)}</span></button></div></div>`;
}
export function txRow(x){
 const tf=x.cat===TRANSF;
 return `<div class="sw" data-sw="tx" data-id="${x.id}"><div class="row row-tx"><span class="chip dk">${fdate(x.date)}</span><button class="link grow tx-main" data-act="edit" data-mod="tx" data-id="${x.id}"><span class="ttl">${esc(x.desc)}</span><span class="meta"><span class="mo">${fdate(x.date)} · </span>${esc(x.cat)}${x.bank?' · '+esc(x.bank):''}</span></button><span class="money ${tf?'tf':x.type==='in'?'in':''}">${tf?'↔':x.type==='in'?'+':'−'} ${brl(x.amount)}</span></div></div>`;
}
export function evList(list,emptyTxt='Nada marcado.'){
 if(!list.length)return empty(emptyTxt,'sleepy');
 const t=today(),n=nowHM(),nx=list.find(e=>e.date===t&&e.time&&e.time>=n);
 return `<ol class="tl">${list.map(e=>`<li class="${e.pend?'pend':''}"><span class="t ${e.time?'':'ad'} ${e===nx?'now':''}">${e.time||'dia todo'}</span>${e.g&&!e.pend&&!e.ok?`<button class="link" data-act="gview" data-id="${esc(e.id)}"><span class="ttl">${esc(e.title)}</span><span class="gtag">Google</span>${e.loc||e.note?`<div class="meta">${esc((e.loc||e.note).slice(0,90))}</div>`:''}</button>`:e.pend||e.ok?`<div><span class="ttl">${esc(e.title)}</span><span class="gtag">Google</span></div>`:`<button class="link" data-act="edit" data-mod="events" data-id="${e.id}"><span class="ttl">${esc(e.title)}</span>${e.note?`<div class="meta">${esc(e.note)}</div>`:''}</button>`}</li>`).join('')}</ol>`;
}
export function ring(d,t,w='tarefas',fem=1){
 const p=t?d/t:0,C=2*Math.PI*26;
 return `<div class="ring" role="img" aria-label="${t?`${d} de ${t} ${w} de hoje ${fem?'feitas':'feitos'}`:`Sem ${w} para hoje`}"><svg viewBox="0 0 64 64" width="72" height="72"><circle cx="32" cy="32" r="26" class="rt"/><circle cx="32" cy="32" r="26" class="rp" stroke-dasharray="${(p*C).toFixed(1)} ${C.toFixed(1)}"/><path d="${sp(32,32,10)}" class="rs ${t&&p>=1?'full':''}"/></svg><span>${t?`<b>${d} de ${t}</b> ${w}`:`Sem ${w} hoje`}</span></div>`;
}
export const heroPic=mood=>PREF.img?`<img src="${esc(PREF.img)}" alt="Sua mascote">`:estela(mood,112);



// o que este arquivo executa ao abrir o app, na ordem original (chamado pelo main.js)
export function __init_ajudantes() {

}
