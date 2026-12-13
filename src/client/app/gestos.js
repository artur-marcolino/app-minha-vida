// Minha Vida · gestos. Gerado a partir do app de arquivo único; veja docs/ARQUITETURA.md.
import { $ } from './base.js';
import { S, ui } from './identidade.js';
import { buzz, go, route } from './ajudantes.js';
import { sClose, SQ } from './estudos-sessao.js';
import { render } from './zzz.js';
import { hmBackToList, hmHasOpenConv, hmViewerIsOpen } from './hermes.js';
import { closeLayer, consumeIgnorePop, doneTask, isLayerOpen, payBill, remove } from './dialogos.js';

/* ---------- swipe actions (touch) and sheet drag ---------- */
let sw=null,drag=null;
const TOP_SEL='.grab,.dlg>h2,.dlg>.hm-mdlg-head,.hdet>.hdh,.invd>h2:first-child,.zzz-dhead';
const NO_KB=new Set(['checkbox','radio','button','submit','reset','file','range','color','hidden','image']);
const isTextField=el=>!!el&&(el.tagName==='TEXTAREA'||el.isContentEditable||(el.tagName==='INPUT'&&!NO_KB.has((el.type||'text').toLowerCase())));
// Confere se o conteúdo rolável até a folha está no topo (scrollTop === 0)
function atTopScroll(el,stopAt){
 let cur=el;
 while(cur&&cur!==stopAt){if(cur.scrollTop>0)return false;cur=cur.parentElement}
 return (stopAt.scrollTop||0)<=0;
}
function swEnd(){
 if(drag){const {d,dy,on}=drag;drag=null;d.style.transition='';if(on&&dy>90)closeLayer();else if(on)d.style.transform='';return}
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
  const d=e.target.closest('.dlg');
  if(d){
   if(d.classList.contains('out')||e.target.closest('.dlg-x,.chart svg'))return;
   const fromGrab=!!e.target.closest('.grab');
   const inTop=fromGrab||!!e.target.closest(TOP_SEL);
   if(inTop||atTopScroll(e.target,d)){
    drag={d,x:e.clientX,y:e.clientY,dy:0,on:fromGrab,dead:false,inTop};
    if(fromGrab)d.style.transition='none';
   }
   return;
  }
  const host=e.target.closest('.sw');if(!host)return;
  sw={host,row:host.querySelector('.row'),x:e.clientX,y:e.clientY,dx:0,on:false,dead:false,arm:0,bg:null};
 },{passive:true});
 // impede scroll/pull-to-refresh do navegador ao puxar a folha para baixo
 document.addEventListener('touchmove',e=>{
  if(!drag||drag.dead)return;
  if(e.touches.length>1){drag.dead=true;drag.d.style.transition='';drag.d.style.transform='';return}
  if(drag.on){e.preventDefault();return}
  const t=e.touches[0],dx=t.clientX-drag.x,dy=t.clientY-drag.y;
  if(!drag.inTop&&!atTopScroll(e.target,drag.d)){drag.dead=true;return}
  if(dy>4&&dy>Math.abs(dx))e.preventDefault();
 },{passive:false});
 document.addEventListener('pointermove',e=>{
  if(drag){
   if(drag.dead)return;
   const dx=e.clientX-drag.x,dy=e.clientY-drag.y;
   if(!drag.on){
    if(!drag.inTop&&drag.d.scrollTop>0){drag.dead=true;return}
    if(dy<-6||Math.abs(dx)>Math.abs(dy)+6){drag.dead=true;return}
    if(dy<8)return;
    drag.on=true;drag.y=e.clientY;drag.d.style.transition='none';
   }
   drag.dy=Math.max(0,e.clientY-drag.y);
   drag.d.style.transform=`translateY(${drag.dy}px)`;
   return;
  }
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

 // detecta teclado virtual aberto (suporta resizes-visual e interactive-widget=resizes-content)
 let baseH=window.innerHeight,baseW=window.innerWidth;
 const syncKb=()=>{
  const vv=window.visualViewport,h=vv?vv.height:window.innerHeight;
  const focused=isTextField(document.activeElement);
  if(Math.abs(window.innerWidth-baseW)>50||(!focused&&window.innerHeight>0)){
   baseW=window.innerWidth;baseH=Math.max(window.innerHeight,h);
  }else if(window.innerHeight>baseH){baseH=window.innerHeight}
  const shrunk=(window.innerHeight-h>150)||(baseH-h>150);
  document.documentElement.classList.toggle('kb-open',focused&&shrunk);
 };
 if(window.visualViewport)window.visualViewport.addEventListener('resize',syncKb);
 addEventListener('resize',syncKb);
 document.addEventListener('focusin',()=>setTimeout(syncKb,60));
 document.addEventListener('focusout',()=>setTimeout(syncKb,60));

 addEventListener('hashchange',()=>{if(isLayerOpen())closeLayer(true);if(SQ)sClose(true);go(()=>{render();$('#main').scrollTop=0},'page')});
 // botão/gesto Voltar: fecha folha, estudo ou tela interna mobile antes de trocar de aba
 addEventListener('popstate',()=>{
  if(consumeIgnorePop())return;
  if(isLayerOpen()){closeLayer(true);return}
  if(hmViewerIsOpen())return;
  if(SQ&&!(history.state&&history.state.study)){sClose(true);return}
  if(matchMedia('(max-width:760px)').matches){
   if(route()==='notas'&&ui.note&&!(history.state&&history.state.mvBack==='note')){ui.note=null;go(render,'soft');return}
   if(route()==='hermes'&&hmHasOpenConv()&&!(history.state&&history.state.mvBack==='hermes')){hmBackToList(true);return}
  }
 });
}
