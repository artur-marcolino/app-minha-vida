// Minha Vida · gestos. Gerado a partir do app de arquivo único; veja docs/ARQUITETURA.md.
import { $ } from './base.js';
import { S } from './identidade.js';
import { buzz, go } from './ajudantes.js';
import { sClose, SQ } from './estudos-sessao.js';
import { render } from './zzz.js';
import { closeLayer, doneTask, payBill, remove } from './dialogos.js';

/* ---------- swipe actions (touch) and sheet drag ---------- */
let sw=null,drag=null;
/* (vai para __init_gestos) */
/* (vai para __init_gestos) */
function swEnd(){
 if(drag){const {d,dy}=drag;drag=null;d.style.transition='';if(dy>90)closeLayer();else d.style.transform='';return}
 if(!sw)return;const s=sw;sw=null;if(!s.on)return;
 s.host.dataset.swiped=Date.now();
 s.row.style.transition='transform .45s var(--spring)';s.row.style.transform='';
 setTimeout(()=>{s.bg&&s.bg.remove();s.host.classList.remove('drag')},420);
 if(!s.arm)return;
 const k=s.host.dataset.sw,id=s.host.dataset.id;
 if(k==='task'){if(s.arm===1){const t=S.tasks.find(x=>x.id===id);if(t)doneTask(id,!t.done,s.host.querySelector('.ck'))}else setTimeout(()=>remove('tasks',id),120)}
 else if(k==='tx'&&s.arm===-1)setTimeout(()=>remove('tx',id),120);
 else if(k==='bill'&&s.arm===1){const c=s.host.querySelector('.ck');payBill(id,s.host.dataset.m,!c.checked,c)}
}
/* (vai para __init_gestos) *//* (vai para __init_gestos) */
/* (vai para __init_gestos) */
/* (vai para __init_gestos) */
/* (vai para __init_gestos) */



// o que este arquivo executa ao abrir o app, na ordem original (chamado pelo main.js)
export function __init_gestos() {
 document.addEventListener('pointerdown',e=>{
  if(e.pointerType!=='touch')return;
  const g=e.target.closest('.grab');
  if(g){const d=g.closest('.dlg');drag={d,y:e.clientY,dy:0};d.style.transition='none';return}
  const host=e.target.closest('.sw');if(!host)return;
  sw={host,row:host.querySelector('.row'),x:e.clientX,y:e.clientY,dx:0,on:false,dead:false,arm:0,bg:null};
 },{passive:true});
 document.addEventListener('pointermove',e=>{
  if(drag){drag.dy=Math.max(0,e.clientY-drag.y);drag.d.style.transform=`translateY(${drag.dy}px)`;return}
  if(!sw||sw.dead)return;
  const dx=e.clientX-sw.x,dy=e.clientY-sw.y,k=sw.host.dataset.sw;
  if(!sw.on){if(Math.abs(dy)>10&&Math.abs(dy)>Math.abs(dx)){sw.dead=true;return}if(Math.abs(dx)<12)return;sw.on=true;sw.host.classList.add('drag');
   const R=k==='task'?(sw.row.classList.contains('done')?'Reabrir':'Concluir'):k==='bill'?(sw.host.querySelector('.ck').checked?'Desmarcar':'Paga'):'',L=k==='bill'?'':'Excluir';
   sw.bg=document.createElement('div');sw.bg.className='swbg';sw.bg.innerHTML=`<span>${R}</span><span>${L}</span>`;sw.host.prepend(sw.bg);sw.row.style.transition='none'}
  let x=dx;const canR=k!=='tx',canL=k!=='bill';
  if((x>0&&!canR)||(x<0&&!canL))x=x*.15;
  sw.dx=x;sw.row.style.transform=`translateX(${x}px)`;
  const arm=x>84&&canR?1:x<-84&&canL?-1:0;
  if(arm!==sw.arm){sw.arm=arm;if(arm)buzz(9);sw.bg.className='swbg'+(arm===1?' on-r':arm===-1?' on-l':'')}
 },{passive:true});
 document.addEventListener('pointerup',swEnd);
 document.addEventListener('pointercancel',swEnd);
 document.addEventListener('click',e=>{const h=e.target.closest('.sw');if(h&&h.dataset.swiped&&Date.now()-h.dataset.swiped<450){e.preventDefault();e.stopPropagation()}},true);
 addEventListener('hashchange',()=>{if(SQ)sClose(true);go(()=>{render();$('#main').scrollTop=0},'page')});
 addEventListener('popstate',()=>{if(SQ)sClose(true)});
}
