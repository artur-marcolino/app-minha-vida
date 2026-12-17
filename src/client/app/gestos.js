// Minha Vida · gestos. Gerado a partir do app de arquivo único; veja docs/ARQUITETURA.md.
import { $ } from './base.js';
import { S, ui } from './identidade.js';
import { buzz, go, route } from './ajudantes.js';
import { sClose, SQ } from './estudos-sessao.js';
import { render } from './zzz.js';
import { hmBackToList, hmCloseViewer, hmEstadoSessaoAtual, hmHasOpenConv, hmHasSubTela, hmSyncPopState, hmTelaAtual, hmTelaDifereState, hmTemPilha, hmViewerIsOpen } from './hermes.js';
import { closeLayer, consumeExpectedBack, doneTask, isLayerOpen, newMenu, reconcileOrphan, remove, resetReconcile, syncChromeInert, tryCloseLayer } from './dialogos.js';

/* ---------- swipe actions (touch) and sheet drag ---------- */
let sw=null,drag=null,gavDrag=null,gavSwiped=0;
// Agenda: deslizar na faixa da semana (ou no mês aberto) troca de semana/mês pelas mesmas setas do cabeçalho
const AG_SWIPE_SEL='.limpo-agenda :is(.ag-wk, .ag-mes-grade)';
let agSw=null,agSwiped=0;
const TOP_SEL='.grab,.dlg>h2,.dlg>.hm-mdlg-head,.hdet>.hdh,.invd>h2:first-child,.zzz-dhead';
const INTERACTIVE_SEL='input,textarea,select,option,[contenteditable],button,a,label,summary,audio,video,.seg,.chips,.hm-mopts,.hm-ef-seg,.hdays,.hicons,.gcols,.chart svg,[role=button],[role=radio],[role=switch],[role=checkbox],[role=slider],[role=option]';
const NO_KB=new Set(['checkbox','radio','button','submit','reset','file','range','color','hidden','image']);
const isTextField=el=>!!el&&(el.tagName==='TEXTAREA'||el.isContentEditable||(el.tagName==='INPUT'&&!NO_KB.has((el.type||'text').toLowerCase())));
const isMobileSub=()=>matchMedia('(max-width:760px)').matches;
const isSubOpen=kind=>(kind==='note'&&isMobileSub()&&route()==='notas'&&!!ui.note)||(kind==='hermes'&&route()==='hermes'&&(hmHasOpenConv()||hmHasSubTela()));
const isStateLive=st=>{
 if(!st)return true;
 if(st.mvLayer)return isLayerOpen();
 if(st.hmViewer)return hmViewerIsOpen();
 if(st.study)return !!SQ;
 if(st.mvBack==='hermes')return isSubOpen('hermes')&&hmEstadoSessaoAtual(st);
 if(st.mvBack)return isSubOpen(st.mvBack);
 return true;
};
// Confere se o conteúdo rolável até a folha está no topo (scrollTop === 0)
function atTopScroll(el,stopAt){
 let cur=el;
 while(cur&&cur!==stopAt){if(cur.scrollTop>0)return false;cur=cur.parentElement}
 return (stopAt.scrollTop||0)<=0;
}
function swEnd(e){
 const cancel=!!(e&&e.type==='pointercancel');
 if(gavDrag){
  if(e&&e.pointerId!=null&&gavDrag.id!=null&&e.pointerId!==gavDrag.id)return;
  const {d,dx,on,dead}=gavDrag;
  gavDrag=null;
  d.style.transition='';
  if(on)gavSwiped=Date.now();
  if(!cancel&&!dead&&on&&dx<-70)closeLayer();
  else d.style.transform='';
  return;
 }
 if(drag){
  if(e&&e.pointerId!=null&&drag.id!=null&&e.pointerId!==drag.id)return;
  const {d,dy,on,dead}=drag;
  drag=null;
  d.style.transition='';
  if(!cancel&&!dead&&on&&dy>90){
   if(!tryCloseLayer())d.style.transform='';
  }
  else d.style.transform='';
  return;
 }
 if(!sw)return;
 if(e&&e.pointerId!=null&&sw.id!=null&&e.pointerId!==sw.id)return;
 const s=sw;sw=null;if(!s.on)return;
 if(!cancel)s.host.dataset.swiped=Date.now();
 s.row.style.transition='transform .45s var(--spring)';s.row.style.transform='';
 setTimeout(()=>{s.bg&&s.bg.remove();s.host.classList.remove('drag')},420);
 if(cancel||s.dead||!s.arm)return;
 const k=s.host.dataset.sw,id=s.host.dataset.id;
 if(k==='task'){if(s.arm===1){const t=S.tasks.find(x=>x.id===id);if(t)doneTask(id,!t.done,s.host.querySelector('.ck'))}else setTimeout(()=>remove('tasks',id),120)}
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
   if(d.classList.contains('out')||d.closest('.ov')?.dataset.closing||e.target.closest('.dlg-x'))return;
   // A gaveta lateral não usa arrasto vertical de folha; deslizar para a esquerda fecha
   if(d.classList.contains('gav')){
    gavDrag={d,id:e.pointerId,x:e.clientX,y:e.clientY,dx:0,on:false,dead:false};
    return;
   }
   const fromGrab=!!e.target.closest('.grab');
   if(!fromGrab&&e.target.closest(INTERACTIVE_SEL))return;
   const inTop=fromGrab||!!e.target.closest(TOP_SEL);
   if(inTop||atTopScroll(e.target,d)){
    drag={d,id:e.pointerId,x:e.clientX,y:e.clientY,dy:0,on:fromGrab,dead:false,inTop};
    if(fromGrab)d.style.transition='none';
   }
   return;
  }
  if(e.target.closest('.hig-drag-handle,.hig-mv-ctrls'))return;
  const host=e.target.closest('.sw[data-sw="task"]');if(!host)return;
  sw={host,id:e.pointerId,row:host.querySelector('.row'),x:e.clientX,y:e.clientY,dx:0,on:false,dead:false,arm:0,bg:null};
 },{passive:true});
 // impede scroll/pull-to-refresh do navegador ao puxar a folha para baixo ou a gaveta para a esquerda
 document.addEventListener('touchmove',e=>{
  if(gavDrag&&!gavDrag.dead){
   if(e.touches.length>1){gavDrag.dead=true;gavDrag.d.style.transition='';gavDrag.d.style.transform='';return}
   if(gavDrag.on)e.preventDefault();
   return;
  }
  if(!drag||drag.dead)return;
  if(e.touches.length>1){drag.dead=true;drag.d.style.transition='';drag.d.style.transform='';return}
  if(drag.on){e.preventDefault();return}
  const t=e.touches[0],dx=t.clientX-drag.x,dy=t.clientY-drag.y;
  if(!drag.inTop&&!atTopScroll(e.target,drag.d)){drag.dead=true;return}
  if(dy>4&&dy>Math.abs(dx))e.preventDefault();
 },{passive:false});
 document.addEventListener('pointermove',e=>{
  if(gavDrag){
   if(gavDrag.dead||e.pointerId!==gavDrag.id)return;
   const dx=e.clientX-gavDrag.x,dy=e.clientY-gavDrag.y;
   if(!gavDrag.on){
    if(dx>6||(Math.abs(dy)>8&&Math.abs(dy)>=Math.abs(dx))){gavDrag.dead=true;return}
    if(dx>-10)return;
    gavDrag.on=true;gavDrag.x=e.clientX;gavDrag.d.style.transition='none';
   }
   gavDrag.dx=Math.min(0,e.clientX-gavDrag.x);
   gavDrag.d.style.transform=`translateX(${gavDrag.dx}px)`;
   return;
  }
  if(drag){
   if(drag.dead||e.pointerId!==drag.id)return;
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
  if(!sw||sw.dead||e.pointerId!==sw.id)return;
  const dx=e.clientX-sw.x,dy=e.clientY-sw.y;
  if(!sw.on){if(Math.abs(dy)>10&&Math.abs(dy)>Math.abs(dx)){sw.dead=true;return}if(Math.abs(dx)<12)return;sw.on=true;sw.host.classList.add('drag');
   const R=sw.row.classList.contains('done')?'Reabrir':'Concluir';
   sw.bg=document.createElement('div');sw.bg.className='swbg';sw.bg.innerHTML=`<span>${R}</span><span>Excluir</span>`;sw.host.prepend(sw.bg);sw.row.style.transition='none'}
  sw.dx=dx;sw.row.style.transform=`translateX(${dx}px)`;
  const arm=dx>84?1:dx<-84?-1:0;
  if(arm!==sw.arm){sw.arm=arm;if(arm)buzz(9);sw.bg.className='swbg'+(arm===1?' on-r':arm===-1?' on-l':'')}
 },{passive:true});
 document.addEventListener('pointerup',swEnd);
 document.addEventListener('pointercancel',swEnd);
 document.addEventListener('pointerdown',e=>{
  if(e.pointerType!=='touch'||!e.isPrimary)return;
  const el=e.target.closest(AG_SWIPE_SEL);if(!el)return;
  agSw={el,id:e.pointerId,x:e.clientX,y:e.clientY,dx:0,on:false,dead:false};
 },{passive:true});
 document.addEventListener('pointermove',e=>{
  if(!agSw||agSw.dead||e.pointerId!==agSw.id)return;
  const dx=e.clientX-agSw.x,dy=e.clientY-agSw.y;
  if(!agSw.on){
   if(Math.abs(dy)>10&&Math.abs(dy)>Math.abs(dx)){agSw.dead=true;return}
   if(Math.abs(dx)<12)return;
   agSw.on=true;agSw.el.style.transition='none';
  }
  agSw.dx=dx;agSw.el.style.transform=`translateX(${Math.round(dx*.35)}px)`;
 },{passive:true});
 const agEnd=e=>{
  if(!agSw||(e.pointerId!=null&&e.pointerId!==agSw.id))return;
  const s=agSw;agSw=null;
  s.el.style.transition='';s.el.style.transform='';
  if(!s.on)return;
  agSwiped=Date.now();
  if(e.type==='pointercancel'||s.dead||Math.abs(s.dx)<56)return;
  const b=document.querySelector(`.limpo-agenda .ag-seta[data-n="${s.dx<0?1:-1}"]`);
  if(b){buzz(6);b.click()}
 };
 document.addEventListener('pointerup',agEnd);
 document.addEventListener('pointercancel',agEnd);
 document.addEventListener('click',e=>{
  if(agSwiped&&Date.now()-agSwiped<400&&e.target.closest(AG_SWIPE_SEL)){agSwiped=0;e.preventDefault();e.stopPropagation();return}
  if(gavSwiped&&Date.now()-gavSwiped<350&&e.target.closest('.gav')){gavSwiped=0;e.preventDefault();e.stopPropagation();return}
  const h=e.target.closest('.sw');if(h&&h.dataset.swiped&&Date.now()-h.dataset.swiped<450){e.preventDefault();e.stopPropagation()}
 },true);

 // Botão criar (+): toque longo (~450 ms) ou clique direito sempre abre o menu Criar completo, sem disparar o toque curto
 const fabEl=$('.tb-add')||$('.fab');
 let fabLP=null,fabSkipUntil=0;
 const clearFabLP=()=>{if(fabLP){clearTimeout(fabLP.t);fabLP=null}};
 if(fabEl){
  fabEl.addEventListener('pointerdown',e=>{
   if(e.pointerType==='mouse'&&e.button!==0)return;
   if(!e.isPrimary||fabLP)return; // segundo dedo não reinicia o gesto do primeiro
   fabSkipUntil=0;
   const st={id:e.pointerId,x:e.clientX,y:e.clientY,fired:false,t:0};
   st.t=setTimeout(()=>{
    if(fabLP!==st||isLayerOpen())return;
    st.fired=true;fabSkipUntil=Date.now()+700;
    buzz(14);newMenu();
   },450);
   fabLP=st;
  },{passive:true});
  document.addEventListener('pointermove',e=>{
   if(!fabLP||fabLP.fired||e.pointerId!==fabLP.id)return;
   // arrastou o dedo: não é toque longo nem toque curto (o click que vier ao soltar é ignorado)
   if(Math.hypot(e.clientX-fabLP.x,e.clientY-fabLP.y)>10){fabSkipUntil=Date.now()+700;clearFabLP()}
  },{passive:true});
  const endFabLP=e=>{
   if(!fabLP||e.pointerId!==fabLP.id)return;
   if(fabLP.fired)fabSkipUntil=Date.now()+500;
   clearFabLP();
  };
  document.addEventListener('pointerup',endFabLP);
  document.addEventListener('pointercancel',endFabLP);
  // navegar (Voltar, troca de aba) ou sair da janela cancela um toque longo pendente
  for(const ev of ['hashchange','popstate','blur'])addEventListener(ev,clearFabLP);
  fabEl.addEventListener('contextmenu',e=>{
   e.preventDefault();
   const already=(fabLP&&fabLP.fired)||Date.now()<fabSkipUntil;
   if(fabLP){clearTimeout(fabLP.t);fabLP.fired=true}
   if(already)return;
   fabSkipUntil=Date.now()+700;
   buzz(14);newMenu();
  });
  fabEl.addEventListener('click',e=>{
   if(Date.now()<fabSkipUntil){fabSkipUntil=0;e.preventDefault();e.stopPropagation()}
  },true);
 }

 // FAB: some ao rolar para baixo e volta ao rolar para cima (só no celular <=760px)
 const mainEl=$('#main');
 let fabY=0,fabDown=0,fabUp=0,fabRaf=0;
 const setFabHide=hide=>{
  const root=document.documentElement;
  if(root.classList.contains('fab-hide')===hide)return;
  root.classList.toggle('fab-hide',hide);
  syncChromeInert();
 };
 const resetFabScroll=()=>{fabY=mainEl?mainEl.scrollTop:0;fabDown=0;fabUp=0;setFabHide(false)};
 if(mainEl){
  mainEl.addEventListener('scroll',()=>{
   if(fabRaf)return;
   fabRaf=requestAnimationFrame(()=>{
    fabRaf=0;
    if(!matchMedia('(max-width:760px)').matches){
     setFabHide(false);fabY=mainEl.scrollTop;fabDown=0;fabUp=0;return;
    }
    const y=Math.max(0,mainEl.scrollTop);
    const maxS=Math.max(0,mainEl.scrollHeight-mainEl.clientHeight);
    const dy=y-fabY;fabY=y;
    if(y<40||maxS<=40||(maxS-y)<40){fabDown=0;fabUp=0;setFabHide(false);return}
    if(dy>0){fabDown+=dy;fabUp=0;if(fabDown>24)setFabHide(true)}
    else if(dy<0){fabUp+=-dy;fabDown=0;if(fabUp>12)setFabHide(false)}
   });
  },{passive:true});
 }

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
  if(!matchMedia('(max-width:760px)').matches)document.documentElement.classList.remove('fab-hide');
  syncChromeInert();
 };
 if(window.visualViewport)window.visualViewport.addEventListener('resize',syncKb);
 addEventListener('resize',syncKb);
 document.addEventListener('focusin',()=>setTimeout(syncKb,60));
 document.addEventListener('focusout',()=>setTimeout(syncKb,60));

 addEventListener('hashchange',()=>{if(isLayerOpen())closeLayer(true);if(SQ)sClose(true);go(()=>{render();$('#main').scrollTop=0;resetFabScroll()},'page')});
 // botão/gesto Voltar e Avançar: fecha folha, visualizador, estudo ou tela interna mobile e limpa entradas fantasmas
 addEventListener('popstate',()=>{
  if(consumeExpectedBack(isStateLive)){
   if(!isStateLive(history.state))reconcileOrphan();
   else resetReconcile();
   return;
  }
  resetReconcile();
  const st=history.state;
  if(isLayerOpen()&&!(st&&st.mvLayer)){tryCloseLayer(true);return}
  if(hmViewerIsOpen()&&!(st&&st.hmViewer)){hmCloseViewer(true);return}
  if(SQ&&!(st&&st.study)){sClose(true);return}
  if(isMobileSub()){
   if(route()==='notas'&&ui.note&&!(st&&st.mvBack==='note')){ui.note=null;go(render,'soft');return}
  }
  if(route()==='hermes'){
   const isHmSt=!!(st&&st.mvBack==='hermes');
   if(isHmSt&&(!hmEstadoSessaoAtual(st)||(hmTelaAtual()==='entrada'&&!hmTemPilha()))){
    reconcileOrphan();return;
   }
   const stTela=isHmSt?(st.hmTela||(hmHasOpenConv()?'conversa':'entrada')):'entrada';
   if(hmTelaAtual()!==stTela||(hmHasOpenConv()&&stTela!=='conversa')||hmTelaDifereState(st)){hmSyncPopState(st);return}
  }
  if(!isStateLive(st))reconcileOrphan();
 });
}
