// Minha Vida · estudos-fila. Gerado a partir do app de arquivo único; veja docs/ARQUITETURA.md.
import { addDays, esc, MES, parse, pl } from './base.js';
import { S } from './identidade.js';
import { fdy } from './banco.js';
import { wkStart } from './habitos.js';
import { dOpt, dstart, sday, shuf } from './estudos-fsrs.js';

/* ---------- fila do dia (limites por baralho, como no Anki) ---------- */
export function sQueue(ids,ahead){
 const now=Date.now(),day=sday(now),end=dstart(addDays(day,1)),lim=ahead?dstart(addDays(day,ahead+1)):0,L=[],R=[],N=[];
 for(const k of ids){
  const dk=S.decks.find(x=>x.id===k);if(!dk)continue;
  const o=dOpt(dk),td=dk.td&&dk.td.d===day?dk.td:{},rv=[],nw=[],seen=new Set();
  for(const n of S.cards){if(n.deck!==k)continue;
   for(const c of n.c||[]){
    if(c.susp||(c.bur&&c.bur>=day))continue;
    const st=c.st||0;
    if(st===1||st===3){if(!ahead&&c.due<end){L.push([n,c]);seen.add(n.id)}}
    else if(st===2){if(ahead?(c.due>=end&&c.due<lim):c.due<end)rv.push([n,c])}
    else if(!ahead)nw.push([n,c]);
   }}
  rv.sort((a,b)=>a[1].due-b[1].due);
  if(o.ord==='rnd')shuf(nw);else nw.sort((a,b)=>(a[0].cr||0)-(b[0].cr||0)||a[1].o-b[1].o);
  const one=x=>{if(!o.bury)return true;if(seen.has(x[0].id))return false;seen.add(x[0].id);return true};
  R.push(...rv.filter(one).slice(0,ahead?60:Math.max(0,o.rv-(td.r||0))));
  N.push(...nw.filter(one).slice(0,Math.max(0,o.nw+(td.xn||0)-(td.n||0))));
 }
 return {L,R,N};
}
export const sCnt=ids=>{const q=sQueue(ids);return {nw:q.N.length,lr:q.L.length,rv:q.R.length,tot:q.N.length+q.L.length+q.R.length}};
export const allIds=()=>S.decks.map(d=>d.id);
export function sMix(R,N){const M=[];let i=0,j=0;while(i<R.length||j<N.length){if(j<N.length&&(i>=R.length||j/N.length<i/R.length))M.push(N[j++]);else M.push(R[i++])}return M}

/* ---------- números (revlog: um item por dia e baralho) ---------- */
export function sLog(days,k){
 const a=addDays(sday(),-(days-1)),o={n:0,t:0,a:[0,0,0,0],nw:0,rv:0,rok:0,ry:0,ryok:0};
 for(const e of S.revlog){if(e.d<a||(k&&e.k!==k))continue;o.n+=e.n||0;o.t+=e.t||0;o.nw+=e.nw||0;o.rv+=e.rv||0;o.rok+=e.rok||0;o.ry+=e.ry||0;o.ryok+=e.ryok||0;(e.a||[]).forEach((v,i)=>{o.a[i]+=v||0})}
 return o;
}
export const sDone=()=>{const d=sday();return S.revlog.reduce((s,e)=>s+(e.d===d?e.n||0:0),0)};
export const sPerDay=()=>{const m=new Map();for(const e of S.revlog)m.set(e.d,(m.get(e.d)||0)+(e.n||0));return m};
export function sStreak(m){let d=sday(),n=0;if(!m.get(d))d=addDays(d,-1);while(m.get(d)){n++;d=addDays(d,-1)}return n}
export const sSec=()=>{const o=sLog(30);return o.n>=10?Math.min(60,Math.max(3,o.t/o.n/1000)):9};
export function sStates(notes){const o={nw:0,lr:0,yg:0,mt:0,su:0};for(const n of notes)for(const c of n.c||[]){if(c.susp)o.su++;else{const st=c.st||0;if(!st)o.nw++;else if(st===2)c.ivl>=21?o.mt++:o.yg++;else o.lr++}}return o}
const SST=[['nw','Novos','var(--azure)'],['lr','Aprendendo','var(--crimson)'],['yg','Jovens','color-mix(in oklab,var(--mint) 50%,#16224d)'],['mt','Maduros','var(--mint)'],['su','Suspensos','rgb(233 237 251/.28)']];
export function sStk(st){
 const tot=SST.reduce((s,[k])=>s+st[k],0);if(!tot)return '<p class="meta">Nenhum card ainda.</p>';
 return `<div class="sstk" role="img" aria-label="${SST.filter(([k])=>st[k]).map(([k,l])=>`${st[k]} ${l.toLowerCase()}`).join(', ')}">${SST.filter(([k])=>st[k]).map(([k,l,c])=>`<i style="--k:${c};flex:${st[k]}" title="${l}: ${st[k]}"></i>`).join('')}</div><div class="sleg">${SST.map(([k,l,c])=>`<span><i style="--k:${c}"></i>${l}<b>${st[k]}</b></span>`).join('')}</div>`;
}
export function sBars(vals,tips,lbl,aria,hl){
 const mx=Math.max(1,...vals);
 return `<div class="sbars"><span class="sbmax" aria-hidden="true">${mx}</span><div class="sbg" role="img" aria-label="${esc(aria)}">${vals.map((v,i)=>`<i class="${v?'':'z'}${i===hl?' td':''}" style="--h:${(v/mx*100).toFixed(1)}%" data-t="${esc(tips[i])}"></i>`).join('')}</div><div class="sbx" aria-hidden="true">${lbl.map(l=>`<span>${l}</span>`).join('')}</div><div class="htip" hidden></div></div>`;
}
export function bindTips(root){
 (root||document).querySelectorAll('.sbars').forEach(box=>{
  if(box.dataset.tip)return;box.dataset.tip=1;const tip=box.querySelector('.htip');
  const show=e=>{const i=e.target.closest&&e.target.closest('i[data-t]');if(!i||!box.contains(i)){tip.hidden=true;return}tip.textContent=i.dataset.t;tip.hidden=false;
   const r=i.getBoundingClientRect(),b=box.getBoundingClientRect(),tw=tip.offsetWidth;tip.style.left=Math.max(0,Math.min(b.width-tw,r.left-b.left+r.width/2-tw/2))+'px';tip.style.top=Math.max(0,r.top-b.top-tip.offsetHeight+10)+'px'};
  box.addEventListener('pointerover',show);box.addEventListener('pointerdown',show);box.addEventListener('pointerleave',()=>{tip.hidden=true});
 });
}
export function sHeat(cnt){
 const t=sday(),w0=addDays(wkStart(t),-52*7),vals=[...cnt.values()].filter(v=>v>0).sort((a,b)=>a-b),top=Math.max(10,vals.length?vals[Math.floor((vals.length-1)*.9)]:10);
 let cells='',mos='',col=0,lastM=-1,act=0,tot=0;
 for(let w=w0;w<=t;w=addDays(w,7),col++){
  const m=parse(addDays(w,6)).getMonth();if(m!==lastM){if(col<51&&(lastM!==-1||parse(addDays(w,6)).getDate()<=7))mos+=`<span style="grid-column:${col+1}/span 3">${MES[m].slice(0,3)}</span>`;lastM=m}
  for(let i=0;i<7;i++){const d=addDays(w,i);if(d>t){cells+='<i class="fu"></i>';continue}
   const v=cnt.get(d)||0,q=v/top,l=!v?0:q<.25?1:q<.5?2:q<.85?3:4;if(v){act++;tot+=v}
   cells+=`<i class="l${l}${d===t?' td':''}" data-t="${fdy(d)}: ${v?`${v} ${pl(v,'card revisado','cards revisados')}`:'sem estudo'}"></i>`}
 }
 return [`<div class="heatw"><div class="heatsc"><div class="heat"><div class="hmo" aria-hidden="true">${mos}</div><div class="hwd" aria-hidden="true"><span></span><span>S</span><span></span><span>Q</span><span></span><span>S</span><span></span></div><div class="hgr" role="img" aria-label="Mapa do último ano: ${act} ${pl(act,'dia')} de estudo, ${tot} ${pl(tot,'card revisado','cards revisados')}">${cells}</div></div></div><div class="htip" hidden></div><div class="hleg"><span class="hls">${act} ${pl(act,'dia de estudo','dias de estudo')} · ${tot} ${pl(tot,'revisão','revisões')}</span><span aria-hidden="true" class="hlk">Menos<i class="l0"></i><i class="l1"></i><i class="l2"></i><i class="l3"></i><i class="l4"></i>Mais</span></div></div>`,act,tot];
}



// o que este arquivo executa ao abrir o app, na ordem original (chamado pelo main.js)
export function __init_estudos_fila() {

}
