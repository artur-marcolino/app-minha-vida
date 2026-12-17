// Minha Vida · ajudantes. Gerado a partir do app de arquivo único; veja docs/ARQUITETURA.md.
import { brl, daysTo, esc, fdate, MES, MODS, pad, parse, reduce, rel, SEM, today, TRANSF, ym } from './base.js';
import { empty, estela, ic, mascot, PREF, ROUTES, S, sp } from './identidade.js';
import { mvEntrada } from './movimento.js';
import { higVibrarAtivo } from './hig-retorno.js';

/* ---------- ícones extras lineares (traço 1.6, 24x24) ---------- */
const P_EXTRA={
 pin:'<g transform="rotate(45 12 12)"><path d="M12 16v5.5M9 10.2V5.5a1 1 0 0 1 1-1h4a1 1 0 0 1 1 1v4.7a2 2 0 0 0 .6 1.4l1.2 1.2a.9.9 0 0 1-.6 1.5H7.8a.9.9 0 0 1-.6-1.5l1.2-1.2a2 2 0 0 0 .6-1.4z"/></g>',
 copy:'<rect x="9" y="9" width="11" height="11" rx="2"/><path d="M5 15H4a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2h9a2 2 0 0 1 2 2v1"/>',
};
export const icExtra=(k,c='')=>`<svg viewBox="0 0 24 24" class="${c}" aria-hidden="true">${P_EXTRA[k]||''}</svg>`;
export const up1=s=>s?s[0].toUpperCase()+s.slice(1):'';
export function untilHM(hm){
 if(!hm||!hm.includes(':'))return '';
 const [h,m]=hm.split(':').map(Number),now=new Date(),diff=(h*60+m)-(now.getHours()*60+now.getMinutes());
 if(diff<=1)return 'agora';
 if(diff<60)return `em ${diff} min`;
 const hrs=Math.round(diff/60);
 return `em ${hrs} h`;
}
export function fmtShortDate(ts){
 const d=new Date(ts);
 if(!Number.isFinite(d.getTime()))return '';
 const iso=`${d.getFullYear()}-${pad(d.getMonth()+1)}-${pad(d.getDate())}`;
 const t=today();
 if(iso===t)return 'Hoje';
 const r=rel(iso);
 if(r==='ontem')return 'Ontem';
 const yr=d.getFullYear()!==parse(t).getFullYear()?` ${d.getFullYear()}`:'';
 return `${d.getDate()} de ${MES[d.getMonth()].slice(0,3)}${yr}`;
}
export function ckBox({act,id,checked,label,extra=''}){
 return `<label class="ck-wrap"><input type="checkbox" class="ck" data-act="${act}" data-id="${esc(id)}"${extra}${checked?' checked':''} aria-label="${esc(label)}"><span class="ck-ui" aria-hidden="true"><svg viewBox="0 0 22 22"><circle class="ck-ring" cx="11" cy="11" r="9.8"/><path class="ck-tick" d="M6.6 11.4l2.9 2.9 5.9-6.2"/></svg></span></label>`;
}

/* ---------- helpers ---------- */
export const route=()=>{const h=location.hash.slice(1);return ROUTES.some(r=>r[0]===h)?h:'hoje'};
export const hasEx=()=>MODS.some(m=>S[m].some(x=>x.ex));
export const exBanner=()=>hasEx()?`<div class="banner limpo-banner"><span>Estes são dados de exemplo para você conhecer o app.</span><button type="button" class="btn sm" data-act="clearex">Apagar exemplos</button></div>`:'';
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
export const buzz=p=>{try{if(!higVibrarAtivo())return;navigator.vibrate&&navigator.vibrate(p)}catch(e){}};
buzz.ok=[12,60,12];
buzz.aviso=[20,80,20];
buzz.erro=[15,40,15,40,15,40,15];
buzz.sel=8;
let activeVt=null,vtSeq=0;
export function go(fn,kind='page'){
 // Sem View Transitions: a foto da tela antiga ficava por cima da nova (texto sobreposto no Voltar da nota e do ZZZ)
 // e bloqueava toques. O movimento agora é do conteúdo novo, em movimento.js.
 const root=document.documentElement;
 ++vtSeq;activeVt=null;
 root.dataset.vt=kind;
 delete root.dataset.mvok;
 try{fn()}finally{delete root.dataset.vt}
 // o render já animou (troca de área ou aba do ZZZ com a direção certa)
 if(root.dataset.mvok){delete root.dataset.mvok;return null}
 if(kind==='tab-r')mvEntrada('push',true);
 else if(kind==='tab-l')mvEntrada('pop',true);
 else if(kind==='soft')mvEntrada('suave');
 return null;
}

export function taskRow(t,opts={}){
 const st=opts.st==null?'':opts.st>=0&&opts.st<8?` data-st="${opts.st}"`:' data-st="off"';
 if(opts.tk){
  const td=today(),late=!!(t.due&&t.due<td&&!t.done),alta=t.prio==1&&!t.done;
  let quando='';
  if(t.done){
   if(t.doneAt){const dt=daysTo(t.doneAt);quando=dt===0?'hoje':dt===-1?'ontem':fdate(t.doneAt)}
  }else if(late){
   const d=Math.max(1,-daysTo(t.due));
   quando=d===1?'ontem':`${d} dias`;
  }else if(t.due&&t.due>td){
   const dt=daysTo(t.due);
   if(dt===1)quando='amanhã';
   else{const d=parse(t.due);quando=`${SEM[d.getDay()].slice(0,3)}, ${d.getDate()}`}
  }
  const srPrio=alta?'<span class="sr-only">, prioridade alta</span>':'';
  const qHtml=quando?`<span class="tk-quando${late?' rubi':''}">${esc(quando)}</span>`:'';
  return `<div class="sw" data-sw="task" data-id="${esc(t.id)}"${st}><div class="row row-task${t.done?' done':''}${alta?' tk-alta':''}">${ckBox({act:'tdone',id:t.id,checked:t.done,label:`Concluir ${t.title}`})}<button type="button" class="link grow task-main" data-act="edit" data-mod="tasks" data-id="${esc(t.id)}"><span class="ttl">${esc(t.title)}</span>${srPrio}${qHtml}</button></div></div>`;
 }
 const late=t.due&&t.due<today()&&!t.done;
 const prio=t.prio==1&&!t.done?'<span class="prio-dot" title="Prioridade alta" role="img" aria-label="Prioridade alta"></span>':'';
 const hideDue=opts.hideToday&&t.due===today()&&!late;
 const due=t.due&&!hideDue?`<span class="tk-due${late?' late':''}">${late?'atrasada · ':''}${rel(t.due)}</span>`:'';
 return `<div class="sw" data-sw="task" data-id="${t.id}"${st}><div class="row row-task${t.done?' done':''}">${ckBox({act:'tdone',id:t.id,checked:t.done,label:`Concluir ${t.title}`})}<button type="button" class="link grow task-main" data-act="edit" data-mod="tasks" data-id="${t.id}"><span class="ttl">${esc(t.title)}</span>${prio||due?`<span class="task-meta">${prio}${due}</span>`:''}</button></div></div>`;
}
export function billRow(b,m){
 const due=billDue(b,m),paid=!!b.paid?.[m],dt=daysTo(due);
 const st=paid?'paga':dt<0?`atrasada ${-dt}d`:dt===0?'vence hoje':`vence ${rel(due)}`;
 const stCls=paid?' paid':dt<=0?' late':'';
 return `<div class="sw" data-sw="bill" data-id="${b.id}" data-m="${m}"><div class="row row-bill${paid?' done':''}">${ckBox({act:'bpay',id:b.id,checked:paid,label:`Marcar ${b.name} como paga`,extra:` data-m="${esc(m)}"`})}<button type="button" class="link grow bill-main" data-act="edit" data-mod="bills" data-id="${b.id}"><span class="bill-info"><span class="ttl">${esc(b.name)}</span><span class="meta bill-sub">dia ${b.day} · <span class="bl-st${stCls}">${st}</span></span></span><span class="money${paid?' paid':''}">${brl(b.amount)}</span></button></div></div>`;
}
export function txRow(x,opts={}){
 const tf=x.cat===TRANSF;
 const sub=opts.grouped?`${esc(x.cat)}${x.bank?' · '+esc(x.bank):''}`:`${fdate(x.date)} · ${esc(x.cat)}${x.bank?' · '+esc(x.bank):''}`;
 const mCls=tf?'tf':x.type==='in'?'tx-in':'tx-out';
 const sign=tf?'↔':x.type==='in'?'+':'−';
 const st=opts.st==null?'':opts.st>=0&&opts.st<8?` data-st="${opts.st}"`:' data-st="off"';
 return `<div class="sw" data-sw="tx" data-id="${x.id}"${st}><div class="row row-tx"><button type="button" class="link grow tx-main" data-act="edit" data-mod="tx" data-id="${x.id}"><span class="ttl">${esc(x.desc)}</span><span class="meta">${sub}</span></button><span class="money ${mCls}">${sign} ${brl(x.amount)}</span></div></div>`;
}
export function evList(list,emptyTxt='Nada marcado.',opts={}){
 const t=today(),n=nowHM();
 const nowLi=`<li class="tl-now" aria-label="Agora, ${n}"><span class="tl-now-dot" aria-hidden="true"></span><span class="tl-now-txt">Agora · ${n}</span><span class="tl-now-line" aria-hidden="true"></span></li>`;
 if(!list.length){
  const msg=opts.clean?`<p class="limpo-empty">${esc(emptyTxt)}</p>`:empty(emptyTxt,'sleepy');
  return opts.showNow?`<ol class="tl">${nowLi}</ol>${msg}`:msg;
 }
 const nx=list.find(e=>e.date===t&&e.time&&e.time>=n);
 const item=e=>{
  const info=esc((e.loc||e.note||'').slice(0,90));
  const metaTxt=e.g?[info,'Google'].filter(Boolean).join(' · '):info;
  const metaHtml=metaTxt?`<div class="meta">${metaTxt}</div>`:'';
  const body=e.g&&!e.pend&&!e.ok
   ?`<button type="button" class="link" data-act="gview" data-id="${esc(e.id)}"><span class="ttl">${esc(e.title)}</span>${metaHtml}</button>`
   :e.pend||e.ok
    ?`<div class="tl-static"><span class="ttl">${esc(e.title)}</span><div class="meta">Google</div></div>`
    :`<button type="button" class="link" data-act="edit" data-mod="events" data-id="${e.id}"><span class="ttl">${esc(e.title)}</span>${metaHtml}</button>`;
  return `<li class="${e.pend?'pend':''}"><span class="t${e.time?'':' ad'}${e===nx?' now':''}">${e.time||'dia todo'}</span>${body}</li>`;
 };
 if(!opts.showNow)return `<ol class="tl">${list.map(item).join('')}</ol>`;
 const rows=[];let placed=false;
 for(const e of list){
  if(!placed&&e.time&&e.time>=n){rows.push(nowLi);placed=true}
  rows.push(item(e));
 }
 if(!placed)rows.push(nowLi);
 return `<ol class="tl">${rows.join('')}</ol>`;
}
export function ring(d,t,w='tarefas',fem=1){
 const p=t?d/t:0,C=2*Math.PI*26;
 return `<div class="ring" role="img" aria-label="${t?`${d} de ${t} ${w} de hoje ${fem?'feitas':'feitos'}`:`Sem ${w} para hoje`}"><svg viewBox="0 0 64 64" width="72" height="72"><circle cx="32" cy="32" r="26" class="rt"/><circle cx="32" cy="32" r="26" class="rp" stroke-dasharray="${(p*C).toFixed(1)} ${C.toFixed(1)}"/><path d="${sp(32,32,10)}" class="rs ${t&&p>=1?'full':''}"/></svg><span>${t?`<b>${d} de ${t}</b> ${w}`:`Sem ${w} hoje`}</span></div>`;
}
export const heroPic=mood=>PREF.img?`<img src="${esc(PREF.img)}" alt="Sua mascote">`:estela(mood,112);



// o que este arquivo executa ao abrir o app, na ordem original (chamado pelo main.js)
export function __init_ajudantes() {

}
