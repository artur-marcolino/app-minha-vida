// Minha Vida · dialogos. Gerado a partir do app de arquivo único; veja docs/ARQUITETURA.md.
import { MV } from '../api.js';
import { AUTO, autoCat, descKey, PFIX } from '../../shared/categorias.ts';
import { $, addDays, brl, CATS, esc, pad, pl, reduce, today, TRANSF, uid, ym } from './base.js';

export { AUTO, autoCat, PFIX };
import { estela, ic, marca, mascot, PREF, ROUTES, S, ui } from './identidade.js';
import { G, tools } from './google.js';
import { B, pSkip, relTime } from './banco.js';
import { save } from './armazenamento.js';
import { billDue, buzz, hasEx, route } from './ajudantes.js';
import { openHabitForm } from './habitos.js';
import { openCardForm } from './estudos-baralho.js';
import { newNote } from './comandos.js';
import { navHTML, render } from './zzz.js';
import { temaControlesHTML } from './estela-tema.js';
import { papelControlesHTML } from './papel.js';
import { higAjustesHTML } from './hig-retorno.js';

/* ---------- dialogs and sheets ---------- */
// Janela (PC) ou folha (celular). A barra leva o nome em MAIÚSCULAS com extensão (NOVA-TAREFA.DLG).
// `barra` é HTML já pronto (quando o caller quer dois nomes, um por tamanho de tela). A barra é um h2 para o arraste da folha (gestos.js: .dlg>h2).
export const sheet=(inner,label,tag='div',attrs='',cls='',barra='')=>{
  const nome=barra||esc(String(label).toUpperCase().replace(/\s+/g,'-')+'.DLG');
  // amarela só para confirmar algo perigoso (o título da folha começa com apagar, excluir, sair, descartar ou confirmar)
  const alerta=/^\s*(apagar|excluir|sair|descartar|confirmar)\b/i.test(String(label))?' err':'';
  return `<div class="ov" data-act="close"><${tag} class="dlg glass win ${cls}" role="dialog" aria-modal="true" aria-label="${esc(label)}" tabindex="-1" ${attrs}><button type="button" class="grab" aria-label="Fechar" data-act="close"></button><h2 class="bar${alerta}"><span class="bar-nome">${nome}</span><button type="button" class="wb dlg-x" aria-label="Fechar" data-act="close">${ic('x')}</button></h2>${inner}</${tag}></div>`;
};
const FORMS={
  events:{t:'Compromisso',n:'NOVO COMPROMISSO',f:[['title','Título','text'],['date','Data','date'],['time','Hora (opcional)','time'],['note','Observação','textarea',null,1]]},
  tasks:{t:'Tarefa',n:'NOVA TAREFA',f:[['title','Tarefa','text'],['due','Prazo','due'],['prio','Prioridade','seg',[['1','Alta'],['2','Média'],['3','Baixa']],1]]},
  tx:{t:'Lançamento',n:'NOVO LANÇAMENTO',f:[['amount','Valor','txmoney'],['type','Tipo','seg',[['out','Gasto'],['in','Receita']]],['desc','Descrição','text'],['cat','Categoria','select',CATS.map(c=>[c,c]),1],['date','Data','date',null,1]]},
  bills:{t:'Conta fixa',n:'NOVA CONTA FIXA',f:[['name','Nome da conta','text'],['amount','Valor (R$)','money'],['day','Vence todo dia','number'],['cat','Categoria','select',CATS.map(c=>[c,c]),1]]},
 habits:{t:'Hábito',f:[['name','Hábito','text']]}
};
export const DEF={events:()=>({title:'',date:route()==='agenda'?(ui.sel||today()):today(),time:'',note:''}),tasks:()=>({title:'',due:'',prio:2,done:false}),tx:()=>({type:'out',desc:'',amount:'',cat:'Outros',date:today()}),bills:()=>({name:'',amount:'',day:10,cat:'Contas',paid:{}}),habits:()=>({name:'',log:{}})};
const TX_CAT_FALLBACK=['Mercado','Restaurantes','Transporte','Contas'];
const MONEY_PAT='\\s*(?:[1-9][0-9]{0,2}(?:\\.[0-9]{3})+(?:,[0-9]{1,2})?|0*[1-9][0-9]*(?:[.,][0-9]{1,2})?|0+[.,](?:[1-9][0-9]?|0[1-9]))\\s*';
const MONEY_TITLE='Digite um valor maior que zero, como 45,90, 1.234,56 ou 1234.56';
const MONEY_RE=/^(?:[1-9]\d{0,2}(?:\.\d{3})+(?:,\d{1,2})?|0*[1-9]\d*(?:[.,]\d{1,2})?|0+[.,](?:[1-9]\d?|0[1-9]))$/;
const MONEY_ZERO_RE=/^(?:0+(?:\.0{3})*(?:,0{1,2})?|0+(?:[.,]0{1,2})?)$/;
export function parseMoneyInput(raw,mod='tx'){
 const s=String(raw??'').trim();
 if(!s)return {ok:false,err:'Informe um valor maior que zero, como 45,90 ou 1.234,56.'};
 if(/^[-−(]|-$/.test(s))return {ok:false,err:mod==='tx'?'Digite um valor positivo. Use Gasto ou Receita para escolher o tipo.':'Digite um valor positivo maior que zero.'};
 if(MONEY_ZERO_RE.test(s))return {ok:false,err:'Informe um valor maior que zero.'};
 if(!MONEY_RE.test(s))return {ok:false,err:'Valor inválido. Use números como 45,90, 1.234,56 ou 1234.56.'};
 const n=num(s);
 if(!Number.isFinite(n)||n<=0)return {ok:false,err:'Informe um valor maior que zero.'};
 return {ok:true,value:n};
}
function txTopCats(type){
 const lim=addDays(today(),-60),cnt={};
 for(const x of S.tx){
  if(x.type!==type||!x.date||x.date<lim||!x.cat||x.cat===TRANSF||!CATS.includes(x.cat))continue;
  cnt[x.cat]=(cnt[x.cat]||0)+1;
 }
 const top=Object.entries(cnt).sort((a,b)=>b[1]-a[1]||a[0].localeCompare(b[0],'pt-BR')).map(x=>x[0]).slice(0,4);
 for(const c of TX_CAT_FALLBACK)if(top.length<4&&!top.includes(c))top.push(c);
 return top;
}
export function txCatChips(type,cur){
 return txTopCats(type==='in'?'in':'out').map(c=>`<button type="button" class="chip" data-act="txcat" data-v="${esc(c)}" aria-pressed="${cur===c}">${esc(c)}</button>`).join('');
}
function field([k,l,ty,opts],item,mod='',isLast=false){
 if(ty==='txmoney'){
  const val=item[k]!==''?String(item[k]).replace('.',','):'';
  return `<div class="tx-amt-wrap"><label for="f-${k}" class="tx-amt-lbl">${l}</label><div class="tx-amt-box"><span class="tx-amt-cur" aria-hidden="true">R$</span><input id="f-${k}" name="${k}" type="text" value="${esc(val)}" inputmode="decimal" enterkeyhint="next" placeholder="0,00" pattern="${MONEY_PAT}" title="${MONEY_TITLE}" autocomplete="off" required></div></div>`;
 }
 if(ty==='seg')return `<fieldset><legend>${l}</legend><div class="seg">${opts.map(([v,t])=>`<label><input type="radio" name="${k}" value="${v}" ${String(item[k])===v?'checked':''}>${t}</label>`).join('')}</div></fieldset>`;
 if(ty==='due'){const t=today(),cur=item.due||'';return `<fieldset><legend>${l}</legend><div class="chips">${[['Hoje',t],['Amanhã',addDays(t,1)],['Em 1 semana',addDays(t,7)],['Sem prazo','']].map(([tt,v])=>`<button type="button" class="chip" data-act="duechip" data-v="${v}" aria-pressed="${cur===v}">${tt}</button>`).join('')}<input type="date" id="f-due" name="due" value="${esc(cur)}" aria-label="Data do prazo"></div></fieldset>`}
 if(ty==='textarea')return `<label for="f-${k}">${l}<textarea id="f-${k}" name="${k}" rows="3">${esc(item[k])}</textarea></label>`;
 if(ty==='select')return `<label for="f-${k}">${l}<select id="f-${k}" name="${k}">${opts.map(([v,t])=>`<option value="${v}" ${String(item[k])===v?'selected':''}>${t}</option>`).join('')}</select></label>`;
 const eh=mod==='tx'?(k==='desc'?' enterkeyhint="next"':isLast?' enterkeyhint="done"':''):(isLast?' enterkeyhint="done"':' enterkeyhint="next"');
 const inp=`<label for="f-${k}">${l}<input id="f-${k}" name="${k}" type="${ty==='money'?'text':ty}" value="${esc(ty==='money'&&item[k]!==''?String(item[k]).replace('.',','):item[k])}" ${ty==='number'?'min="1" max="31" step="1" inputmode="numeric"':ty==='money'?`inputmode="decimal" placeholder="0,00" pattern="${MONEY_PAT}" title="${MONEY_TITLE}"`:''}${eh} ${['title','desc','name','amount'].includes(k)?'required':''} ${k==='title'||k==='name'||k==='desc'?'autocomplete="off"':''}></label>`;
 if(mod==='tx'&&k==='desc')return `${inp}<div class="chips txcats" id="tx-cats" role="group" aria-label="Categorias sugeridas">${txCatChips(item.type||'out',item.cat)}</div>`;
 return inp;
}
export function openForm(mod,id,preset,errMsg){
 if(mod==='habits')return openHabitForm(id,preset);
 if(mod==='cards')return openCardForm(id);
 const item=id?S[mod].find(x=>x.id===id):Object.assign(DEF[mod](),preset||{});
 if(!item)return;
 const F=FORMS[mod],main=F.f.filter(f=>!f[4]),adv=F.f.filter(f=>f[4]);
 const lastF=F.f[F.f.length-1];
 const g=mod==='events'&&!id&&tools&&G.st!=='off';
 $('#layer').innerHTML=sheet(`<h2>${id?'Editar':'Novo'}: ${F.t.toLowerCase()}</h2>
 ${main.map(f=>field(f,item,mod,f===lastF)).join('')}
 ${adv.length?`<details><summary>Mais opções</summary><div>${adv.map(f=>field(f,item,mod,f===lastF)).join('')}</div></details>`:''}
 ${g?`<label class="inl"><input type="checkbox" class="ck" id="f-google" ${preset&&preset.google===false?'':'checked'} style="--c:var(--azure)"> Salvar no Google Agenda</label>`:''}
 <p class="err" id="f-err" role="alert">${esc(errMsg||'')}</p>
 <div class="btns">${id?'<button type="button" class="btn danger" data-act="del">Excluir</button>':''}<span class="sp"></span><button type="button" class="btn" data-act="close">Cancelar</button><button type="submit" class="btn pri">Salvar</button></div>`,F.t,'form',`data-form="item" data-mod="${mod}" data-id="${id||''}" ${id?'':'data-new="1"'}`,'',esc((id?'EDITAR '+F.t:F.n).toUpperCase().replace(/\s+/g,'-')+'.DLG'));
 // Novo lançamento: foca o valor inclusive no celular para abrir o teclado numérico de imediato
 if(mod==='tx'&&!id){const amt=$('#f-amount');if(amt)try{amt.focus()}catch(e){}}
 setTimeout(()=>{
  if(mod==='tx'&&!id){const amt=$('#f-amount');if(amt&&document.activeElement!==amt)try{amt.focus()}catch(e){}return}
  const el=$('.dlg input:not([type=radio]):not([type=checkbox]),.dlg select');el&&matchMedia('(pointer:fine)').matches&&el.focus();
 },40);
}
/* ---------- pilha única de histórico, foco e inert nas camadas ---------- */
let layerOpen=false,prevFocus=null,backPending=false,pendingState=null,reconcileDepth=0;
const activeOv=()=>{const o=$('#layer')?.firstElementChild;return o&&o.classList.contains('ov')&&!o.dataset.closing?o:null};
export const isLayerOpen=()=>layerOpen||!!activeOv();
const isAppHistState=st=>!!(st&&(st.mvLayer||st.mvBack||st.study||st.hmViewer));
function sameState(a,b){
 if(!a||!b)return false;
 if(b.mvLayer)return !!a.mvLayer;
 if(b.study)return !!a.study;
 if(b.hmViewer)return !!a.hmViewer;
 if(b.mvBack)return a.mvBack===b.mvBack;
 return false;
}
// Volta 1 entrada no histórico esperando o popstate correspondente (sem timeout/contador)
export function safeBack(){
 if(backPending)return;
 if(history.length<=1){
  try{history.replaceState(null,'',location.href)}catch(e){}
  return;
 }
 backPending=true;
 try{history.back()}catch(e){backPending=false;pendingState=null}
}
// Empilha estado de histórico ou agenda para logo após o safeBack() pendente terminar
export function pushHist(state,reuseLayer=false){
 if(backPending){pendingState=state;return}
 const cur=history.state;
 if(sameState(cur,state))return;
 if(reuseLayer&&cur&&cur.mvLayer){
  try{history.replaceState(state,'',location.href)}catch(e){}
  return;
 }
 try{history.pushState(state,'',location.href)}catch(e){}
}
function sameTelaState(a,b){
 if(!a||!b)return false;
 if(a.mvBack!==b.mvBack)return false;
 return (a.hmTela||null)===(b.hmTela||null)&&(a.hmConv||null)===(b.hmConv||null)&&(a.hmSess||null)===(b.hmSess||null);
}
// Variante de pushHist para subtelas (compara hmTela/hmConv/hmSess respeitando backPending)
export function pushHistTela(state,reuseLayer=false){
 if(backPending){pendingState=state;return}
 const cur=history.state;
 if(sameTelaState(cur,state))return;
 if(reuseLayer&&cur&&cur.mvLayer){
  try{history.replaceState(state,'',location.href)}catch(e){}
  return;
 }
 try{history.pushState(state,'',location.href)}catch(e){}
}
// Remove estado do topo do histórico (ou cancela empilhamento ainda pendente)
export function popHist(key,val){
 const match=st=>!!st&&(val===undefined?!!st[key]:st[key]===val);
 if(match(pendingState)){pendingState=null;return}
 if(backPending)return;
 if(match(history.state))safeBack();
}
// Consome o popstate gerado por safeBack() e aplica eventual estado pendente
export function consumeExpectedBack(isStateLive){
 if(!backPending)return false;
 backPending=false;
 const next=pendingState;pendingState=null;
 if(next&&isStateLive(next)){
  try{history.pushState(next,'',location.href)}catch(e){}
 }
 return true;
}
// Recua silenciosamente se o popstate pousou em estado interno sem camada/tela correspondente aberta
export function reconcileOrphan(){
 if(reconcileDepth>=3||history.length<=1){
  reconcileDepth=0;
  try{history.replaceState(null,'',location.href)}catch(e){}
  return;
 }
 reconcileDepth++;
 // fora do próprio popstate: o Chrome pode ignorar history.back() chamado durante a travessia
 setTimeout(()=>{if(!backPending)safeBack()},0);
}
export function resetReconcile(){reconcileDepth=0}
// Empilha/desempilha telas internas no celular (editor de notas e conversa do Hermes)
export function pushSub(kind){
 if(!matchMedia('(max-width:760px)').matches||isLayerOpen())return;
 if(!backPending&&history.state&&(history.state.hmViewer||history.state.study))return;
 pushHist({mvBack:kind},true);
}
export function popSub(kind){popHist('mvBack',kind)}
// Troca de aba reaproveitando a entrada de camada aberta (sem deixar entrada fantasma no histórico)
export function goHash(r){
 const target='#'+String(r||'').replace(/^#/,'');
 if(location.hash===target){closeLayer();return}
 if(history.state&&history.state.mvLayer&&!backPending){
  closeLayer(false,true);
  try{history.replaceState(null,'',target)}catch(e){location.hash=target;return}
  dispatchEvent(new Event('hashchange'));return;
 }
 closeLayer();location.hash=target;
}
export function scrollFormErr(el){if(el&&el.textContent&&el.textContent.trim())try{el.scrollIntoView({block:'nearest'})}catch(e){}}
export function syncChromeInert(){
 const layerOn=isLayerOpen();
 for(const sel of ['#main','.side','.skip-link','#k-icons','#k-dock','#k-task','#k-mrami']){const el=$(sel);if(el)el.inert=layerOn}
 const mobile=matchMedia('(max-width:760px)').matches;
 const rootCl=document.documentElement.classList;
 const hideTop=layerOn||rootCl.contains('studying')||(mobile&&(
  !!$('.notes.open,.hm-shell.open,#hm-viewer-modal')
 ));
 const top=$('.topbar');
 if(top){
  top.inert=hideTop;
  for(const b of top.querySelectorAll('button,a')){
   if(hideTop)b.setAttribute('tabindex','-1');
   else b.removeAttribute('tabindex');
  }
 }
 const add=$('.tb-add');
 if(add){
  const hideAdd=hideTop||rootCl.contains('fab-off');
  add.inert=hideAdd;
  if(hideAdd)add.setAttribute('tabindex','-1');
  else add.removeAttribute('tabindex');
 }
 // as mesmas condições que escondem a barra em casca.css: visível e inerte ao mesmo tempo é botão que não responde
 const enav=$('#estela-nav');
 if(enav){
  const hideNav=layerOn||!mobile||rootCl.contains('studying')||rootCl.contains('kb-open')||rootCl.contains('hm-teclado')||!!$('.notes.open,#hm-viewer-modal');
  enav.inert=hideNav;
  enav.setAttribute('aria-hidden',String(hideNav));
  for(const b of enav.querySelectorAll('button,a')){
   if(hideNav)b.setAttribute('tabindex','-1');
   else b.removeAttribute('tabindex');
  }
 }
}
function onLayerOpen(o){
 const first=!layerOpen;layerOpen=true;
 if(first){
  prevFocus=document.activeElement instanceof HTMLElement?document.activeElement:null;
  syncChromeInert();
  pushHist({mvLayer:1});
 }
 const d=o.querySelector('.dlg');
 if(!d)return;
 if(!d.hasAttribute('tabindex'))d.setAttribute('tabindex','-1');
 if(!d.contains(document.activeElement))try{d.focus({preventScroll:true})}catch(e){}
 const er=d.querySelector('#f-err');
 if(er){
  const show=()=>scrollFormErr(er);
  if(er.textContent.trim())requestAnimationFrame(show);
  new MutationObserver(show).observe(er,{childList:true,characterData:true,subtree:true});
 }
}
function onLayerClose(fromPop,skipBack){
 if(!layerOpen)return;
 layerOpen=false;syncChromeInert();
 const back=prevFocus;prevFocus=null;
 if(back&&back.isConnected)try{back.focus({preventScroll:true})}catch(e){}
 if(!fromPop&&!skipBack){
  if(pendingState&&pendingState.mvLayer){pendingState=null}
  else queueMicrotask(()=>{if(!isLayerOpen())popHist('mvLayer')});
 }
}
// O segundo toque em Salvar pode cair na linha revelada pela saída da folha.
// Só protege a mesma posição, depois de fechar; não bloqueia teclado nem outra folha.
let ultimoEnvio=null;
window.addEventListener('click',e=>{
 if(!e.isTrusted||!e.detail)return;
 const agora=performance.now();
 const anterior=ultimoEnvio;
 ultimoEnvio=null;
 if(anterior&&anterior.fechou&&agora-anterior.t<600&&Math.hypot(e.clientX-anterior.x,e.clientY-anterior.y)<26&&!e.target.closest('.dlg')){
  e.preventDefault();e.stopImmediatePropagation();return;
 }
 const botao=e.target.closest('.dlg button');
 if(botao?.type==='submit')ultimoEnvio={x:e.clientX,y:e.clientY,t:agora,folha:botao.closest('.dlg')};
},true);
let closeGuardFn=null;
export function registerCloseGuard(fn){closeGuardFn=typeof fn==='function'?fn:null}
export function tryCloseLayer(fromPop=false,skipBack=false){
 if(closeGuardFn&&closeGuardFn({fromPop,skipBack})===false)return false;
 closeLayer(fromPop,skipBack);
 return true;
}
export function closeLayer(fromPop=false,skipBack=false){
 const L=$('#layer'),o=L.firstElementChild;
 if(!o||o.dataset.closing){if(layerOpen)onLayerClose(fromPop,skipBack);return}
 const d=o.querySelector('.dlg');
 if(d&&ultimoEnvio?.folha===d){ultimoEnvio.fechou=true;ultimoEnvio.folha=null}
 const folha=d&&!reduce.matches&&d.matches(':not(.gav):not(.cmdk)')&&matchMedia('(max-width:760px)').matches;
 // Captura inclusive o deslocamento de um arraste ou de uma entrada interrompida.
 const inicio=folha?getComputedStyle(d).transform:null;
 const fundo=folha?getComputedStyle(o).backgroundColor:null;
 o.dataset.closing='1';
 o.inert=true;
 o.style.pointerEvents='none';
 onLayerClose(fromPop,skipBack);
 const concluir=()=>{if(L.firstElementChild===o)L.innerHTML=''};
 if(reduce.matches||!d){concluir();return}
 if(folha){
  for(const el of [o,d])el.style.setProperty('animation','none','important');
  d.style.transition='none';
  const op={duration:80,easing:'steps(4,end)',fill:'both'};
  o.animate([{backgroundColor:fundo},{backgroundColor:'transparent'}],op);
  d.animate([{transform:inicio},{transform:'translateY(calc(100% + 32px))'}],op).finished.then(concluir,concluir);
 }else{
  d.classList.add('out');d.style.transform='';
  Promise.allSettled(d.getAnimations().map(a=>a.finished)).then(concluir);
 }
}
/* Você mudou a categoria de um lançamento do banco: os parecidos (mesma descrição) vão junto, e os próximos também
   (o servidor aprende com o que você corrigiu). */
export function learnCat(it){
 const k=descKey(it.desc);if(!k)return;
 const sim=S.tx.filter(x=>x!==it&&x.imp&&x.imp.startsWith('p:')&&!x.man&&x.cat!==it.cat&&descKey(x.desc)===k);
 if(!sim.length)return;
 const old=sim.map(x=>[x,x.cat]);sim.forEach(x=>{x.cat=it.cat});
 setTimeout(()=>toast(`Mudei também ${sim.length} ${pl(sim.length,'parecido')} para ${it.cat}. Os próximos virão assim.`,()=>{old.forEach(([x,c])=>{x.cat=c;x.man=1});save('tx');render()}),350);
}
let undoT;
export function toast(msg,undo,mood,opts){
 clearTimeout(undoT);const el=document.createElement('div');el.className='toast glass'+(mood?' m':'');el.setAttribute('role','status');
 if(!undo&&opts&&opts.clearOnNav){el.dataset.navclear='1';el.dataset.route=route()}
 el.innerHTML=`${mood?mascot(mood,40):''}<span class="tx"></span>${undo?'<button type="button">Desfazer</button>':''}`;el.querySelector('.tx').textContent=msg;
 document.querySelectorAll('.toast').forEach(t=>t.remove());document.body.appendChild(el);
 const bye=()=>{if(!el.isConnected)return;if(reduce.matches){el.remove();return}el.classList.add('out');setTimeout(()=>el.remove(),220)};
 if(undo)el.querySelector('button').onclick=()=>{undo();bye()};
 // toast com Desfazer fica no mínimo 6 s na tela
 const ms=undo?Math.max(6000,opts&&opts.ms||0):(opts&&opts.ms||(mood?3600:5000));
 undoT=setTimeout(bye,ms);
}
export function burst(el,color,n=10){
 if(reduce.matches||!el)return;
 const r=el.getBoundingClientRect(),x=r.left+r.width/2,y=r.top+r.height/2;
 for(let i=0;i<n;i++){const a=(i/n)*Math.PI*2+Math.random()*.5,d=26+Math.random()*30,s=document.createElement('span');s.className='spark';
  s.style.cssText=`left:${x}px;top:${y}px;--dx:${(Math.cos(a)*d).toFixed(1)}px;--dy:${(Math.sin(a)*d).toFixed(1)}px;--r:${(Math.random()*180).toFixed(0)}deg;--s:${(6+Math.random()*7).toFixed(1)}px;--c:${i%3===0?'#e4c07a':color}`;
  document.body.appendChild(s);setTimeout(()=>s.remove(),850)}
}
export function remove(mod,id){
 const i=S[mod].findIndex(x=>x.id===id);if(i<0)return;
 const [it]=S[mod].splice(i,1);
 let gone=[];
 if(mod==='bills'){const ofBill=x=>x.bill===id||String(x.bill||'').startsWith(id+'@');gone=S.tx.filter(ofBill);if(gone.length){S.tx=S.tx.filter(x=>!ofBill(x));save('tx')}}
 if(mod==='tx'&&it.imp)pSkip([it.imp],true);
 save(mod);render();buzz(buzz.aviso);toast('Item excluído',()=>{S[mod].splice(i,0,it);save(mod);if(gone.length){S.tx.push(...gone);save('tx')}if(mod==='tx'&&it.imp)pSkip([it.imp],false);render()});
}
/* Redesenho adiado (deixa a animação do check terminar). Se nesse meio-tempo o usuário começou a digitar num campo
   da página, espera ele sair do campo em vez de redesenhar por cima do que está escrevendo. */
let softT=null;
export function softRender(ms){
 clearTimeout(softT);
 softT=setTimeout(()=>{
  const a=document.activeElement;
  if(a?.matches('input:not([type=checkbox]),textarea,select')&&a.closest('#main')){
   a.addEventListener('blur',()=>softRender(0),{once:true});return;
  }
  render();
 },ms);
}
export function doneTask(id,on,el){
 const t=S.tasks.find(x=>x.id===id);if(!t)return;
 const was=S.tasks.filter(x=>x.due&&x.due<=today()&&!x.done).length;
 t.done=on;
 if(on)t.doneAt=today();else delete t.doneAt;
 save('tasks');
 const row=el&&el.closest('.row');if(row)row.classList.toggle('done',on);
 if(on){
  buzz(buzz.ok);burst(el,'#ff8a9a');
  const dia=t.doneAt,ultima=was===1&&t.due&&t.due<=dia;
  toast(ultima?'Tudo feito por hoje. Brilhou!':'Tarefa concluída',()=>{
   if(!S.tasks.includes(t)||!t.done||t.doneAt!==dia)return;
   t.done=false;delete t.doneAt;save('tasks');softRender(0);
  },ultima?'proud':null);
 }else buzz(buzz.sel);
 softRender(420);
}
export function payBill(id,m,on,el){
 const bl=S.bills.find(x=>x.id===id);if(!bl)return;bl.paid=Object.assign({},bl.paid);
 if(on){bl.paid[m]=true;S.tx.push({id:uid(),type:'out',desc:bl.name,amount:+bl.amount,cat:bl.cat,date:m===ym(today())?today():billDue(bl,m),bill:bl.id+'@'+m,ex:bl.ex});buzz(buzz.ok);burst(el,'#e4c07a',8)}
 else{delete bl.paid[m];S.tx=S.tx.filter(x=>x.bill!==bl.id+'@'+m)}
 save('bills');save('tx');softRender(on?300:0);
}
/* Valor de extrato: com ponto e vírgula, o último é o decimal (1.234,56 e 1,234.56); só vírgula é decimal (12,5 e 1,234),
   a não ser que se repita (1,234,567 é milhar); só ponto fica como está (OFX usa 1234.56), menos quando é claramente milhar
   (1.234 e 1.234.567: grupos de 3 dígitos), fora do OFX. Negativo contábil também vale: (30,00) e 30,00-. */
export const num=(v,ofx)=>{let t=String(v??'').trim().replace(/[R$\s ]/g,'');let neg=false;
 if(/^\(.*\)$/.test(t)){neg=true;t=t.slice(1,-1)}if(/-$/.test(t)){neg=true;t=t.slice(0,-1)}
 const lc=t.lastIndexOf(','),ld=t.lastIndexOf('.');
 if(lc>=0&&ld>=0)t=lc>ld?t.replace(/\./g,'').replace(',','.'):t.replace(/,/g,'');
 else if(lc>=0)t=(t.match(/,/g)||[]).length>1?t.replace(/,/g,''):t.replace(',','.');
 else if(!ofx&&/^-?\d{1,3}(\.\d{3})+$/.test(t))t=t.replace(/\./g,'');
 const n=Math.round((parseFloat(t)||0)*100)/100;return neg?-Math.abs(n):n};
// PFIX, AUTO e autoCat vêm de src/shared/categorias.ts (compartilhados com src/bank.js).
function parseDate(t){t=String(t).trim();let m=t.match(/^(\d{4})-?(\d{2})-?(\d{2})/);if(m)return `${m[1]}-${m[2]}-${m[3]}`;m=t.match(/^(\d{1,2})[\/.-](\d{1,2})[\/.-](\d{2,4})/);if(m){const y=m[3].length===2?'20'+m[3]:m[3];return `${y}-${pad(m[2])}-${pad(m[1])}`}return ''}
function parseOFX(txt){return txt.split(/<STMTTRN>/i).slice(1).map(b=>{const g=t=>{const m=b.match(new RegExp('<'+t+'>([^<\\r\\n]*)','i'));return m?m[1].trim():''};const a=num(g('TRNAMT'),1);return{date:parseDate(g('DTPOSTED')),amount:a,desc:g('MEMO')||g('NAME')||'Sem descrição',fit:g('FITID')}}).filter(r=>r.date&&r.amount)}
// campo entre aspas pode ter o separador e aspas escapadas ("" vira ")
function splitCSV(line,sep){const out=[];let cur='',q=false;for(let i=0;i<line.length;i++){const ch=line[i];if(ch==='"'){if(q&&line[i+1]==='"'){cur+='"';i++;continue}q=!q;continue}if(ch===sep&&!q){out.push(cur);cur='';continue}cur+=ch}out.push(cur);return out.map(x=>x.trim())}
function parseCSV(txt,cardMode){const lines=txt.split(/\r?\n/).filter(l=>l.trim());if(lines.length<2)return[];const sep=(lines[0].match(/;/g)||[]).length>(lines[0].match(/,/g)||[]).length?';':',';const h=splitCSV(lines[0],sep).map(x=>x.toLowerCase().normalize('NFD').replace(/[̀-ͯ]/g,''));const fi=re=>h.findIndex(x=>re.test(x));const di=fi(/^data|date/),vi=fi(/valor|amount|quantia|montante/),ti=fi(/descri|title|historico|estabelecimento|lancamento|memo/),ii=fi(/identificador|id$/);if(di<0||vi<0)return null;return lines.slice(1).map(l=>{const c=splitCSV(l,sep);let a=num(c[vi]);if(cardMode)a=-a;return{date:parseDate(c[di]),amount:a,desc:(ti>=0?c[ti]:'')||'Sem descrição',fit:ii>=0?c[ii]:''}}).filter(r=>r.date&&r.amount)}
export let imp={rows:[]};
// extrato salvo em outra codifica\u00E7\u00E3o (bancos antigos usam windows-1252): o UTF-8 deixa U+FFFD no lugar dos acentos.
// Regex com escape para o caractere n\u00E3o sair literal no build (o minificador desfaz '\uFFFD' em string, e o check
// recusa U+FFFD como acento corrompido)
async function readFile(f){const buf=await f.arrayBuffer();let t=new TextDecoder('utf-8').decode(buf);if(/\uFFFD/.test(t))t=new TextDecoder('windows-1252').decode(buf);return t}
export function importDlg(){
 imp={rows:[]};
 $('#layer').innerHTML=sheet(`<h2>Importar extrato do banco</h2>
 <p class="meta m0">No app ou site do seu banco, exporte o extrato em <b>OFX</b> (Money/Quicken) ou <b>CSV</b> e escolha o arquivo aqui. Lançamentos repetidos são ignorados.</p>
 <label for="impf">Arquivo do extrato<input type="file" id="impf" accept=".ofx,.csv,.txt,.qfx"></label>
 <label class="inl"><input type="checkbox" id="impcard" class="ck"> É fatura de cartão (valores positivos são gastos)</label>
 <div id="impprev" class="meta"></div>
 <div class="btns"><span class="sp"></span><button type="button" class="btn" data-act="close">Cancelar</button><button type="button" class="btn pri" data-act="impgo" id="impgo" disabled>Importar</button></div>`,'Importar extrato');
}
export async function previewImport(){
 const f=$('#impf')?.files?.[0],prev=$('#impprev'),go2=$('#impgo');if(!f)return;
 const txt=await readFile(f),card=$('#impcard').checked;
 let rows=/<OFX>|<STMTTRN>/i.test(txt)?parseOFX(txt):parseCSV(txt,card);
 if(rows===null){prev.textContent='Não reconheci as colunas. O CSV precisa ter colunas de data e valor.';go2.disabled=true;return}
 if(/<OFX>|<STMTTRN>/i.test(txt)&&card)rows=rows.map(r=>({...r,amount:-r.amount}));
 const have=new Set(S.tx.map(x=>x.imp).filter(Boolean));
 imp.rows=rows.map(r=>{const key=r.fit?'f:'+r.fit:`k:${r.date}|${r.amount}|${r.desc}`;const type=r.amount<0?'out':'in';return{key,type,amount:Math.abs(r.amount),desc:r.desc.replace(/\s+/g,' ').slice(0,80),date:r.date,cat:autoCat(r.desc,type),dup:have.has(key)}});
 const nw=imp.rows.filter(r=>!r.dup),o=nw.filter(r=>r.type==='out').reduce((a,r)=>a+r.amount,0),i=nw.filter(r=>r.type==='in').reduce((a,r)=>a+r.amount,0);
 prev.textContent=imp.rows.length?`${nw.length} novos lançamentos (${imp.rows.length-nw.length} já importados): ${brl(i)} em entradas e ${brl(o)} em saídas. As categorias são sugeridas e você pode editar depois.`:'Nenhum lançamento encontrado nesse arquivo.';
 go2.disabled=!nw.length;go2.textContent=nw.length?`Importar ${nw.length}`:'Importar';
}
export function backupDlg(){
 $('#layer').innerHTML=sheet(`<h2>Backup dos dados</h2>
 <p class="meta m0">Copie o texto para guardar uma cópia. Para restaurar, cole um backup e toque em Restaurar (substitui tudo).</p>
 <textarea id="bk" rows="8" aria-label="Dados em texto">${esc(JSON.stringify(S))}</textarea>
 <div class="btns"><button type="button" class="btn" data-act="bkcopy">Copiar</button><button type="button" class="btn danger" data-act="bkload">Restaurar</button><span class="sp"></span><button type="button" class="btn pri" data-act="close">Fechar</button></div>`,'Backup');
}
// Ação contextual do botão + (FAB) por aba; null esconde o FAB na aba.
export const FAB_ACOES={
 hoje:{label:'Criar novo',run:()=>newMenu()},
 tarefas:{label:'Nova tarefa',run:()=>openForm('tasks')},
 financas:{label:'Novo lançamento',run:()=>openForm('tx')},
 agenda:{label:'Novo compromisso',run:()=>openForm('events',null,{date:ui.sel||today()})},
 notas:{label:'Nova nota',run:()=>newNote()},
 habitos:{label:'Novo hábito',run:()=>openForm('habits')},
 estudos:{label:()=>S.decks.length?'Novo card':'Novo baralho',run:()=>openForm('cards')},
 hermes:null,
 zzz:null
};
export function syncFab(r=route()){
 const fab=$('.tb-add');if(!fab)return;
 const cfg=Object.hasOwn(FAB_ACOES,r)?FAB_ACOES[r]:FAB_ACOES.hoje;
 const off=!cfg;
 document.documentElement.classList.toggle('fab-off',off);
 fab.hidden=off;
 fab.inert=off;
 if(!off){
  const lbl=typeof cfg.label==='function'?cfg.label():cfg.label;
  fab.setAttribute('aria-label',lbl);
  fab.setAttribute('title',lbl);
 }else{
  fab.removeAttribute('title');
 }
}
export function runFab(){
 const r=route();
 const cfg=Object.hasOwn(FAB_ACOES,r)?FAB_ACOES[r]:FAB_ACOES.hoje;
 if(cfg&&cfg.run)cfg.run();
}
export function newMenu(){
 const T=[['tasks','Nova tarefa','tarefas'],['events','Novo compromisso','agenda'],['tx','Novo lançamento','financas'],['note','Nova nota','notas'],['habits','Novo hábito','habitos'],['bills','Nova conta fixa','bill'],['cards','Novo card de estudo','estudos']];
 $('#layer').innerHTML=sheet(`<div class="novo-lista">${T.map(([m,l,i])=>`<button type="button" class="mi" ${m==='note'?'data-act="newnote"':`data-act="new" data-mod="${m}"`}>${ic(i)}<span>${l}</span></button>`).join('')}</div>`,'Criar','div','','novo','NOVO.EXE');
}
export function gavetaToolsHTML(showKbd=false){
 const kbd=showKbd?`<kbd id="kbd">${/Mac|iPhone|iPad/.test(navigator.platform||navigator.userAgent)?'⌘K':'Ctrl K'}</kbd>`:'';
 return `<div class="gav-sec">Ferramentas</div>
 <div class="gav-tlist">
  <button class="nv tool" type="button" data-act="cmdk">${ic('search')}<span class="lb">${showKbd?'Buscar':'Buscar ou criar'}</span>${kbd}</button>
  <button class="nv tool" type="button" data-act="import">${ic('imp')}<span class="lb">Importar extrato</span></button>
  <button class="nv tool" type="button" data-act="backup">${ic('bk')}<span class="lb">Backup e exportar</span></button>
  <button class="nv tool" type="button" data-act="hmplanosgo">${ic('trend')}<span class="lb">Uso dos planos</span></button>
  <button class="nv tool" type="button" data-act="prefs">${ic('ajustes')}<span class="lb">Ajustes</span></button>
  ${MV.canInstall()?`<button class="nv tool" type="button" data-act="install">${ic('plus')}<span class="lb">Instalar app</span></button>`:''}
 </div>`;
}
export function gavetaMenu(){
 const syEl=$('#sync');
 const sy=syEl&&syEl.lastElementChild?syEl.lastElementChild.textContent:'';
 const syOk=!!(syEl&&syEl.classList.contains('ok'));
 $('#layer').innerHTML=sheet(`
  <div class="gav-head"><span class="marca-box" aria-hidden="true">${marca(20)}</span><span class="marca-txt">Rami</span></div>
  <button class="gav-hm" type="button" data-act="hmnewgo" aria-label="Nova conversa com a Rami">Nova conversa</button>
  <nav class="nav" aria-label="Áreas">${navHTML(ROUTES.map(x=>x[0]),false)}</nav>
  <div class="gav-tools">${gavetaToolsHTML(false)}</div>
  <div class="gav-foot"><div class="sync${syOk?' ok':''}"><i></i><span>${esc(sy)}</span></div></div>`,'Menu','div','','gav','<span class="so-pc">MENU.DIR</span><span class="so-cel">MAIS.DIR</span>');
}
export function moreMenu(){return gavetaMenu()}
export function prefsDlg(){
 const sy=$('#sync').lastElementChild.textContent,email=(MV.me()||{}).email||'';
 $('#layer').innerHTML=sheet(`<h2>Rami e ajustes</h2>
 <div class="mgroup"><div class="msec">Aparência</div>
  ${temaControlesHTML()}
  ${higAjustesHTML()}
  ${papelControlesHTML()}
  <div class="mp">${PREF.img?`<img src="${esc(PREF.img)}" alt="Sua imagem">`:estela('happy',96)}<div><b>${PREF.img?'Sua imagem':'Rami'}</b><p class="meta mt-1">${PREF.img?'Imagem personalizada salva só na sua conta.':'Você pode escolher uma imagem própria para usar como avatar pessoal; ela fica salva só na sua conta.'}</p>
  <div class="btns"><label class="btn sm" for="mimg">Escolher imagem</label><input type="file" id="mimg" class="sr-only" accept="image/png,image/jpeg,image/webp">${PREF.img?'<button type="button" class="btn sm" data-act="mreset">Voltar para a Rami</button>':''}</div></div></div>
 </div>
 <div class="mgroup"><div class="msec">Dados</div>
  <div class="pinfo">
   <div class="prow"><span>Sincronização</span><span>${esc(sy)}</span></div>
   <div class="prow"><span>Google Agenda</span><span>${G.st==='ok'?'conectado':G.st==='off'?'indisponível':G.st==='ask'?'<button type="button" class="btn sm" data-act="gask">Conectar</button>':'com aviso'}</span></div>
   <div class="prow"><span>Banco (Pluggy)</span><span>${B.at?'sincronizado '+relTime(B.at):'ainda não sincronizado'}</span></div>
  </div>
  <div class="menu">
   <button class="nv mrow" type="button" data-act="backup">${ic('bk')}<span class="mtxt"><span class="lb">Backup e exportar</span><span class="msub">Copiar ou restaurar seus dados</span></span></button>
   <button class="nv mrow" type="button" data-act="import">${ic('imp')}<span class="mtxt"><span class="lb">Importar extrato</span><span class="msub">Arquivos OFX ou CSV do banco</span></span></button>
   ${hasEx()?`<button class="nv mrow danger" type="button" data-act="clearex">${ic('trash')}<span class="mtxt"><span class="lb">Apagar exemplos</span><span class="msub">Remove os dados de demonstração</span></span></button>`:''}
  </div>
 </div>
 <div class="mgroup"><div class="msec">Conta</div>
  ${email?`<div class="pinfo"><div class="prow"><span>E-mail</span><span>${esc(email)}</span></div></div>`:''}
  <div class="menu">
   ${MV.canInstall()?`<button class="nv mrow" type="button" data-act="install">${ic('plus')}<span class="mtxt"><span class="lb">Instalar o app</span><span class="msub">Atalho na tela inicial</span></span></button>`:''}
   <button class="nv mrow" type="button" data-act="logout">${ic('logout')}<span class="mtxt"><span class="lb">Sair da conta</span><span class="msub">Encerra a sessão neste aparelho</span></span></button>
   <button class="nv mrow danger" type="button" data-act="logoutall" title="Encerra a sessão no computador, no celular e em qualquer outro aparelho">${ic('logout')}<span class="mtxt"><span class="lb">Sair de todos os aparelhos</span><span class="msub">Encerra a sessão em qualquer aparelho</span></span></button>
  </div>
 </div>
 <div class="btns"><span class="sp"></span><button type="button" class="btn pri" data-act="close">Fechar</button></div>`,'Rami e ajustes','div','','','AJUSTES.CFG');
}
export function shrink(f){return new Promise((res,rej)=>{const u=URL.createObjectURL(f),img=new Image();img.onload=()=>{const Z=320,c=document.createElement('canvas');c.width=Z;c.height=Z;const x=c.getContext('2d'),s=Math.max(Z/img.width,Z/img.height),w=img.width*s,h=img.height*s;x.drawImage(img,(Z-w)/2,h>Z?-(h-Z)*.06:(Z-h)/2,w,h);URL.revokeObjectURL(u);let d=c.toDataURL('image/webp',.84);if(!d.startsWith('data:image/webp'))d=c.toDataURL('image/png');res(d)};img.onerror=()=>{URL.revokeObjectURL(u);rej()};img.src=u})}



// o que este arquivo executa ao abrir o app, na ordem original (chamado pelo main.js)
export function __init_dialogos() {
 if(isAppHistState(history.state)){
  try{history.replaceState(null,'',location.href)}catch(e){}
 }
 // limpa confirmações simples marcadas com clearOnNav ao mudar de área, preservando avisos importantes e Desfazer
 addEventListener('hashchange',()=>{
  const cur=route();
  document.querySelectorAll('.toast[data-navclear="1"]').forEach(t=>{
   if(t.dataset.route!==cur){clearTimeout(undoT);t.remove()}
  });
 });
 const L=$('#layer');if(!L)return;
 // observa centralmente toda abertura/troca/fechamento de camada em #layer
 new MutationObserver(()=>{
  const o=activeOv();
  if(o)onLayerOpen(o);
  else if(layerOpen)onLayerClose(false,false);
 }).observe(L,{childList:true});
}
