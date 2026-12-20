// Minha Vida · eventos. Gerado a partir do app de arquivo único; veja docs/ARQUITETURA.md.
import { MV } from '../api.js';
import { __set_HIDE, $, addDays, CORE, esc, HIDE, MODS, norm, pad, parse, pl, reduce, rel, SEM, today, uid, ym, ymd } from './base.js';
import { __set_S, cleanS, fixNG, GCOL, PREF, prefSave, S, setNG, ui } from './identidade.js';
import { connectGoogle, daysBetween, G, gCreate, gErr, gRefresh, GS, tools } from './google.js';
import { pSync } from './banco.js';
import { __set_invMode, invMode, invRefresh, openInv } from './investimentos.js';
import { connect, save } from './armazenamento.js';
import { buzz, go, route, toggleHojeRec } from './ajudantes.js';
import { habAct, habQtyInput, habSaveQty, hDone, hFind, hGoal, hHas, hPv, hRaw, hRefresh, hSet, HTPL, hTpl, openHabit, openHabitForm } from './habitos.js';
import { sOptReset, sOptRun, sWr, sWrToggle } from './estudos-estatisticas.js';
import { cAct, czWrap, dl, openCardForm, openDeck, openDeckForm, sCardSave, sDeckDel, sDeckSave, sExample, sExport, sInfo, sMore, sMoreGo } from './estudos-baralho.js';
import { sAct, sAns, sClose, sMenu, sNext, sOpen, SQ, sSay, sShow, sUndo } from './estudos-sessao.js';
import { __set_impT, impT, sImpFile, sImpGo, sImport, sImpPv, STPL } from './estudos-importar.js';
import { render, renderPart, zAgRec, zAutoNote, zBatteryState, zCfg, ZD, zExportCSV, zGachaSyncNow, zInit, zOpenAg, zOpenInvDlg, zOpenTeamForm, zOpenWishDlg, zOpenWp, zPromoForLv, zSendFarmTasks, zSyncNow, zTeams, zUi, zWpRec } from './zzz.js';
import { hmAddFiles, hmAnexarDaHoje, hmAttachPick, hmAtualizarChipHoje, hmAudioSeek, hmAudioToggle, hmBackToList, hmCloseViewer, hmCopyCode, hmCopyMsg, hmDeleteConv, hmEnviarDaHoje, hmFetchStatus, hmInputChange, hmIrPlanosDaFolha, hmIrTela, hmKeyDown, hmLoadConvs, hmNewConv, hmOpenAjustesSheet, hmOpenConv, hmOpenConvMenu, hmOpenCusto, hmOpenDeleteConfirm, hmOpenFilesSheet, hmOpenModelsSheet, hmOpenMsgMenu, hmOpenRename, hmRemoveAtt, hmRespondApproval, hmRetryConv, hmSaveRename, hmScrollToBottom, hmSend, hmSetLinhaDia, hmSetModelsPage, hmSetPref, hmSetRascunhoEntrada, hmStop, hmToggleMaisModelos, hmTogglePensou, hmToggleUso, hmTriggerAttach, hmViewerCopy, hmViewerIsOpen, hmViewerRetry, hmViewerSetTab, hmViewerShare, hmViewerToggleWrap, hmViewerToggleZoom, hmViewFile, hmVoltarTela, hmVozDaHoje, hmRepetir, hmGravar, hmGravEnviar, hmGravCancelar, hmOuvir, hmToggleLerAuto, hmCancelarFila } from './hermes.js';
import { hjSyncBarra } from './telas.js';
import { hmAbrirConversaAviso, hmCancelarEnvioManual, hmCancelarYolo, hmConfirmarEnvioManual, hmConfirmarYolo, hmDesativarYolo, hmFecharAvisoInterno, hmOpenPermSheet, hmSetModo, hmToggleAvisos } from './estela-controles.js';
import { autoCat, backupDlg, closeLayer, DEF, doneTask, gavetaMenu, goHash, imp, importDlg, isLayerOpen, learnCat, moreMenu, newMenu, openForm, parseMoneyInput, payBill, popSub, prefsDlg, previewImport, remove, runFab, scrollFormErr, sheet, shrink, toast, tryCloseLayer, txCatChips } from './dialogos.js';
import { ck, ckRender, ckRun, cmdk, newNote, ngDlg, openNote } from './comandos.js';
import { parseQuickTask } from './quickparse.js';
import { ACOES } from './acoes.js';

function fmtQuickDue(iso){
 const d=parse(iso),ddmm=`${pad(d.getDate())}/${pad(d.getMonth()+1)}${iso.slice(0,4)!==today().slice(0,4)?'/'+iso.slice(0,4):''}`;
 const r=rel(iso);
 if(r==='hoje'||r==='amanhã')return `${r}, ${ddmm}`;
 return `${SEM[d.getDay()]}, ${ddmm}`;
}
function renderQuickPills(hint,p){
 hint.replaceChildren();
 if(!p.due&&!p.hora&&p.prio===2){hint.hidden=true;return}
 const ns='http://www.w3.org/2000/svg';
 if(p.due){
  const pil=document.createElement('span');
  pil.className='tk-pil';
  const svg=document.createElementNS(ns,'svg');
  svg.setAttribute('viewBox','0 0 24 24');
  svg.setAttribute('aria-hidden','true');
  const r=document.createElementNS(ns,'rect');
  r.setAttribute('x','3.5');r.setAttribute('y','5');r.setAttribute('width','17');r.setAttribute('height','15.5');r.setAttribute('rx','3');
  const pt=document.createElementNS(ns,'path');
  pt.setAttribute('d','M8 3v4M16 3v4M3.5 10h17');
  svg.append(r,pt);
  const txt=document.createElement('span');
  txt.textContent=fmtQuickDue(p.due);
  pil.append(svg,txt);
  hint.append(pil);
 }
 if(p.hora){
  const pil=document.createElement('span');
  pil.className='tk-pil';
  pil.textContent=`${p.hora} no título`;
  hint.append(pil);
 }
 if(p.prio!==2){
  const pil=document.createElement('span');
  pil.className=p.prio===1?'tk-pil rubi':'tk-pil';
  pil.textContent=p.prio===1?'prioridade alta':'prioridade baixa';
  hint.append(pil);
 }
 hint.hidden=false;
}
function syncTxCatChips(val){
 document.querySelectorAll('[data-act=txcat]').forEach(c=>c.setAttribute('aria-pressed',c.dataset.v===val));
}
function resetItemValidity(f){
 if(!f||f.dataset.form!=='item')return;
 for(const c of f.elements)if(c.setCustomValidity)c.setCustomValidity('');
}
function clearFieldErr(el){
 if(!el||!el.form||el.form.dataset.form!=='item')return;
 if(el.setCustomValidity)el.setCustomValidity('');
 if(!el.hasAttribute('aria-invalid'))return;
 el.removeAttribute('aria-invalid');
 el.removeAttribute('aria-describedby');
 const er=el.form.querySelector('#f-err');
 if(er&&(er.dataset.for===el.id||!el.form.querySelector('[aria-invalid="true"]'))){
  er.textContent='';
  delete er.dataset.for;
 }
}
function itemFieldErrMsg(el,mod){
 if(el.name==='amount')return parseMoneyInput(el.value,mod).err;
 if(el.validity&&el.validity.valueMissing){
  if(el.name==='desc')return 'Informe uma descrição.';
  if(el.name==='title')return 'Informe um título.';
  if(el.name==='name')return 'Informe um nome.';
  return 'Preencha este campo.';
 }
 if(el.name==='day')return 'Informe um dia entre 1 e 31.';
 return el.validationMessage||'Confira os campos destacados.';
}
function revealDayPanel(){
 if(route()!=='agenda'||!matchMedia('(max-width:980px)').matches)return;
 const main=$('#main'),dp=main&&main.querySelector('.daypanel, .ag-dia');
 if(!main||!dp)return;
 const mr=main.getBoundingClientRect(),dr=dp.getBoundingClientRect();
 const visBot=mr.bottom-12;
 const visTop=mr.top+8;
 const panelH=dr.bottom-dr.top,visH=visBot-visTop;
 let delta=0;
 if(panelH<=visH){
  if(dr.top>=visTop&&dr.bottom<=visBot)return;
  delta=dr.top<visTop?dr.top-visTop:dr.bottom-visBot;
 }else{
  const ch=dp.querySelector('.ag-dia-h, .ch');
  let first=ch&&ch.nextElementSibling;
  if(first&&first.matches('.tl'))first=first.firstElementChild||first;
  else if(first&&first.tagName==='H3'&&first.nextElementSibling)first=first.nextElementSibling;
  const headBot=ch?ch.getBoundingClientRect().bottom:dr.top+44;
  const targetBot=Math.min(dr.bottom,Math.max(headBot+48,first?Math.min(first.getBoundingClientRect().bottom,dr.top+220):dr.top+140));
  if(dr.top>=visTop&&targetBot<=visBot)return;
  if(dr.top<visTop)delta=dr.top-visTop;
  else if(targetBot>visBot)delta=Math.min(targetBot-visBot+16,Math.max(0,dr.top-visTop));
 }
 if(Math.abs(delta)<2)return;
 main.scrollBy({top:delta,behavior:reduce.matches?'auto':'smooth'});
}
function revealDayAfter(vt){
 const run=()=>requestAnimationFrame(revealDayPanel);
 if(vt&&vt.finished)vt.finished.finally(run);
 else run();
}

/* ---------- events ---------- */
/* (vai para __init_eventos) */
/* (vai para __init_eventos) */
/* (vai para __init_eventos) */
let nT;
/* (vai para __init_eventos) */
/* (vai para __init_eventos) */
/* (vai para __init_eventos) */
/* (vai para __init_eventos) */



// o que este arquivo executa ao abrir o app, na ordem original (chamado pelo main.js)
export function __init_eventos() {
 document.addEventListener('change',e=>{
  clearFieldErr(e.target);
  const id=e.target.id;
  if(id==='impf'||id==='impcard')return previewImport();
  if(e.target.dataset&&e.target.dataset.papel){hmSetPref('papeis',e.target.dataset.papel,e.target.value);return}
  if(id==='f-cat'){e.target.dataset.touched=1;syncTxCatChips(e.target.value);return}
  if(e.target.name==='type'&&e.target.closest('form[data-mod=tx]')){
   const f=e.target.form,c=$('#f-cat'),box=$('#tx-cats');
   if(f&&f.dataset.new&&c&&!c.dataset.touched)c.value=autoCat(($('#f-desc')||{}).value||'',e.target.value);
   if(box)box.innerHTML=txCatChips(e.target.value,c?c.value:'');
   return;
  }
  if((e.target.name==='icon'||e.target.name==='color')&&e.target.closest('[data-form=habit],[data-form=deck]')){hPv(e.target.closest('form'));return}
  if(id==='simpf'){sImpFile(e.target.files&&e.target.files[0]);e.target.value='';return}
  if(id==='simpd'||e.target.name==='simpm'){sImpPv();return}
  if(id==='cdk'){ui.cdk=e.target.value;ui.cn=100;render();return}
  if(id==='ssd'){ui.ssd=e.target.value;render();return}
  if(id==='z-ik'){const c=zCfg(true);c.interKnot=Math.max(1,Math.min(60,parseInt(e.target.value)||1));save('zzz');render();return}
  if(id==='z-alvo'){const c=zCfg(true);c.gacha=Object.assign({},c.gacha||{},{alvo:String(e.target.value||'')});save('zzz');render();toast(c.gacha.alvo?'Banner objetivo atualizado':'Usando o banner em andamento');return}
  if(id==='z-bat'){const c=zCfg(true);c.bat=Math.max(0,Math.min(240,parseInt(e.target.value)||0));c.batAt=Date.now();save('zzz');render();return}
  if(id==='z-aown'){zUi.own=e.target.value;render();return}
  if(id==='z-ark'){zUi.rk=e.target.value;render();return}
  if(id==='z-ael'){zUi.el=e.target.value;render();return}
  if(id==='z-aesp'){zUi.esp=e.target.value;render();return}
  if(id==='z-wown'){zUi.wown=e.target.value;render();return}
  if(id==='z-wrk'){zUi.wrk=e.target.value;render();return}
  if(id==='z-wesp'){zUi.wesp=e.target.value;render();return}
  if(id==='z-wcat'){zUi.wcat=e.target.value;render();return}
  if(id==='ngsel'){const n=S.notes.find(x=>x.id===ui.note);if(!n)return;const v=e.target.value;if(v==='__new'){e.target.value=n.grp||'';ngDlg(null,n.id);return}
   const g=S.ngroups.find(x=>x.id===v)||null;if(g)n.grp=g.id;else delete n.grp;if(ui.ng!=='all')setNG(g?g.id:'none');save('notes');render();toast(g?'Movida para '+g.name:'Nota sem grupo');return}
  if(id==='f-due')document.querySelectorAll('[data-act=duechip]').forEach(c=>c.setAttribute('aria-pressed',c.dataset.v===e.target.value));
  if(['hm-file-in','hm-file-cam','hm-file-img','hm-file-video'].includes(id)){hmAddFiles(e.target.files);e.target.value='';return}
  if(id==='mimg'){const f=e.target.files&&e.target.files[0];if(!f)return;if(f.size>15e6){toast('Imagem grande demais (máx. 15 MB)');return}shrink(f).then(d=>{PREF.img=d;prefSave();prefsDlg();render();toast('Mascote atualizada')}).catch(()=>toast('Não consegui abrir essa imagem'))}
 });
 document.addEventListener('invalid',e=>{
  const el=e.target,f=el&&el.form;
  if(!f||f.dataset.form!=='item')return;
  e.preventDefault();
  const msg=itemFieldErrMsg(el,f.dataset.mod);
  if(el.setCustomValidity)el.setCustomValidity(msg);
  el.setAttribute('aria-invalid','true');
  const first=f.querySelector(':invalid');
  if(el===first){
   el.setAttribute('aria-describedby','f-err');
   const er=f.querySelector('#f-err');
   if(er){er.dataset.for=el.id||'';er.textContent=msg;scrollFormErr(er)}
   buzz(buzz.erro);
   try{el.focus()}catch(err){}
  }else{
   el.removeAttribute('aria-describedby');
  }
 },true);
 document.addEventListener('click',e=>{
  const subBtn=e.target.closest('form[data-form="item"] button[type="submit"],form[data-form="item"] button:not([type])');
  if(subBtn&&subBtn.form)resetItemValidity(subBtn.form);
  const b=e.target.closest('[data-act]');if(!b)return;
  const a=b.dataset.act,id=b.dataset.id,mod=b.dataset.mod;
  if(route()==='hoje'&&$('#hj-model-chip')&&b.closest('#hm-models-body'))queueMicrotask(hmAtualizarChipHoje);
  if(Object.prototype.hasOwnProperty.call(ACOES,a))return ACOES[a](b,e);
  if(a==='skipmain'){
   e.preventDefault();
   const m=$('#main');
   if(m){
    if(!m.hasAttribute('tabindex'))m.setAttribute('tabindex','-1');
    try{m.focus()}catch(err){}
   }
   return;
  }
  if(a==='close'&&b.classList.contains('ov')&&e.target!==b)return;
  if(a==='go'){if($('#layer').innerHTML)goHash(b.dataset.r);else location.hash=b.dataset.r;return}
  if(a==='menu')return gavetaMenu();
  if(a==='more')return moreMenu();
  if(a==='hmnewgo'){
   const goNew=()=>hmNewConv();
   if(route()==='hermes'){
    if(isLayerOpen()||$('#layer').innerHTML)closeLayer();
    goNew();
   }else{
    let fired=false;
    const once=()=>{if(fired)return;fired=true;setTimeout(goNew,0)};
    addEventListener('hashchange',once,{once:true});
    if(isLayerOpen()||$('#layer').innerHTML)goHash('hermes');
    else location.hash='hermes';
   }
   return;
  }
  if(a==='fab')return runFab();
  if(a==='newmenu')return newMenu();
  if(a==='cmdk')return cmdk();
  if(a==='ckrun')return ckRun(+b.dataset.i);
  if(a==='prefs')return prefsDlg();
  if(a==='mreset'){PREF.img='';prefSave();prefsDlg();render();return}
  if(a==='new')return openForm(mod,null,b.dataset.d?{date:b.dataset.d}:null);
  if(a==='edit')return openForm(mod,id);
  if(a==='close')return tryCloseLayer();
  /* estudos */
  if(a==='stab'){const o=['hub','cards','stats'],i0=o.indexOf(ui.est||'hub'),i1=o.indexOf(b.dataset.v);ui.est=b.dataset.v;go(render,i1>=i0?'tab-r':'tab-l');return}
  if(a==='sstudy')return sOpen(b.dataset.k||'all');
  if(a==='sdeck')return openDeckForm();
  if(a==='sdeckv')return openDeck(id);
  if(a==='sdeckopt')return openDeckForm(id);
  if(a==='sdeckdel'){if(b.dataset.sure)sDeckDel(id);else{b.dataset.sure=1;b.textContent='Confirmar: apagar o baralho e os cards';buzz(8)}return}
  if(a==='scard')return openCardForm(null,{deck:b.dataset.deck});
  if(a==='scards'){ui.est='cards';ui.cdk=id||'';ui.cf='all';ui.cq='';ui.cn=100;if(route()!=='estudos')goHash('estudos');else{closeLayer();go(render)}return}
  if(a==='simp')return sImport(b.dataset.deck||'');
  if(a==='simptpl')return dl(STPL,'modelo-cards.txt');
  if(a==='simpgo')return sImpGo();
  if(a==='sexport')return sExport(id);
  if(a==='sexample')return sExample();
  if(a==='smore')return sMore(b.dataset.k||'all');
  if(a==='smorex')return sMoreGo(b.dataset.k,b.dataset.x);
  if(a==='sagain'){if(SQ){SQ.force=true;sNext()}return}
  if(a==='swr')return sWrToggle();
  if(a==='ssp'){ui.ssp=b.dataset.v;render();return}
  if(a==='sopt')return sOptRun();
  if(a==='soptreset')return sOptReset();
  if(a==='sclose')return sClose();
  if(a==='sshow')return sShow();
  if(a==='sans')return sAns(+b.dataset.g);
  if(a==='sundo')return sUndo();
  if(a==='ssay')return sSay();
  if(a==='smenu')return sMenu();
  if(a==='sedit'||a==='sflag'||a==='sbury'||a==='ssusp'||a==='sdel'||a==='sinfo')return sAct(a);
  if(a==='cedit')return openCardForm(id);
  if(a==='cflt'){ui.cf=b.dataset.v;ui.cn=100;render();return}
  if(a==='cmore'){ui.cn=(ui.cn||100)+200;render();return}
  if(a==='cflag'||a==='csusp'||a==='cforget')return cAct(a,id);
  if(a==='cinfo')return sInfo(id);
  if(a==='cdel'){if(b.dataset.sure)cAct('cdel',id);else{b.dataset.sure=1;b.textContent='Confirmar exclusão';buzz(8)}return}
  if(a==='czwrap')return czWrap(!!b.dataset.same);
  if(a==='duechip'){const inp=$('#f-due');if(inp)inp.value=b.dataset.v;document.querySelectorAll('[data-act=duechip]').forEach(c=>c.setAttribute('aria-pressed',c===b));buzz(5);return}
  if(a==='txcat'){const sel=$('#f-cat');if(sel){sel.value=b.dataset.v;sel.dataset.touched=1}syncTxCatChips(b.dataset.v);buzz(5);return}
  if(a==='htog'){if(!matchMedia('(max-width:760px)').matches)return;const rec=toggleHojeRec(id);const card=b.closest('.card');if(card)card.classList.toggle('rec',rec);b.setAttribute('aria-expanded',String(!rec));buzz(4);return}
  if(a==='del'){const f=b.closest('form');if(b.dataset.sure){closeLayer();remove(f.dataset.mod,f.dataset.id)}else{b.dataset.sure=1;b.textContent='Confirmar exclusão';buzz(buzz.aviso)}return}
  if(a==='tdone')return doneTask(id,b.checked,b);
  if(a==='bpay')return payBill(id,b.dataset.m,b.checked,b);
  if(a==='hmodo'||a==='hdia'||a==='hhoje'||a==='hmarcar'||a==='hpasso'||a==='hquant')return habAct(a,b);
  if(a==='hdo'||a==='hinc'||a==='hlog'){const h=S.habits.find(x=>x.id===id);if(!h)return;const d=a==='hlog'?b.dataset.d:today();if(!d||d>today())return;
   hSet(h,d,a==='hinc'?Math.max(0,Math.min(9999,hRaw(h,d)+ +b.dataset.v)):hDone(h,d)?0:(hGoal(h)||1),b);return}
  if(a==='hopen')return openHabit(id);
  if(a==='hmes'){const [y,m]=ui.hm.split('-').map(Number),n=ym(ymd(new Date(y,m-1+ +b.dataset.n,1)));if(n>ym(today()))return;ui.hm=n;hRefresh();return}
  if(a==='hedit')return openHabitForm(id,null,1);
  if(a==='harch'){const h=S.habits.find(x=>x.id===id);if(!h)return;const was=!!h.arch,flip=()=>{if(h.arch)delete h.arch;else h.arch=1;save('habits');render()};flip();closeLayer();buzz(6);toast(was?h.name+' voltou para a lista':h.name+' arquivado. O histórico fica guardado.',flip);return}
  if(a==='hdel'){if(b.dataset.sure){closeLayer();remove('habits',id)}else{b.dataset.sure=1;b.textContent='Confirmar exclusão';buzz(8)}return}
  if(a==='htpl')return hTpl(b.closest('form'),HTPL[+b.dataset.i]);
  if(a==='hnewt')return openHabitForm(null,HTPL[+b.dataset.i]);
  if(a==='harchs'){ui.harch=!ui.harch;render();return}
  if(a==='cal'||a==='fin'){const k=a==='cal'?'cal':'fin',n=+b.dataset.n,[y,m]=ui[k].split('-').map(Number);ui[k]=ym(ymd(new Date(y,m-1+n,1)));if(a==='fin')ui.txAll=false;go(render,n>=0?'tab-r':'tab-l');return}
  if(a==='caltoday'){ui.cal=ym(today());ui.sel=today();revealDayAfter(go(render,'day'));return}
  if(a==='sel'){ui.sel=b.dataset.d;if(ym(ui.sel)!==ui.cal)ui.cal=ym(ui.sel);revealDayAfter(go(render,'day'));return}
  if(a==='agmes'){ui.agMes=!ui.agMes;ui.agAnos=false;if(ui.agMes)ui.cal=ym(ui.sel);go(render,'day');return}
  if(a==='aganos'){ui.agAnos=!ui.agAnos;render();return}
  if(a==='calano'){const n=+b.dataset.n||0,[y,m]=ui.cal.split('-').map(Number);ui.cal=ym(ymd(new Date(y,m-1+12*n,1)));render();return}
  if(a==='calmes'){if(b.dataset.m)ui.cal=b.dataset.m;ui.agAnos=false;render();return}
  if(a==='wk'){const n=+b.dataset.n||0;ui.sel=addDays(ui.sel,7*n);ui.cal=ym(ui.sel);revealDayAfter(go(render,n>0?'tab-r':'tab-l'));return}
  if(a==='tlate'){return}
  if(a==='tf'){return}
  if(a==='tkhoje'){const td=today(),late=S.tasks.filter(x=>!x.done&&x.due&&x.due<td);if(!late.length)return;const old=S.tasks.map(x=>({...x}));late.forEach(x=>{x.due=td});save('tasks');render();toast('Trazidas para hoje',()=>{S.tasks=old;save('tasks');render()});return}
  if(a==='tkfeitas'){ui.tkFeitas=!ui.tkFeitas;render();return}
  if(a==='finpagas'){ui.finPagas=!ui.finPagas;render();return}
  if(a==='finpat'){ui.finPat=!ui.finPat;render();return}
  if(a==='txall'){ui.txAll=true;render();return}
  if(a==='invall'){ui.invAll=true;render();return}
  if(a==='billall'){ui.billAll=true;render();return}
  if(a==='hidev'){__set_HIDE(!HIDE);try{localStorage.setItem('minhavida.hide',HIDE?'1':'0')}catch(e){}render();invRefresh();toast(HIDE?'Valores ocultos':'Valores à mostra');return}
  if(a==='inv'){openInv(b.dataset.id);return}
  if(a==='invmode'){__set_invMode(b.dataset.v==='focus'?'focus':'hoje');try{localStorage.setItem('minhavida.invmode',invMode)}catch(e){}invRefresh();if(route()==='financas')render();return}
  if(a==='cleardone'){const old=S.tasks.slice();S.tasks=S.tasks.filter(x=>!x.done);save('tasks');render();toast('Concluídas apagadas',()=>{S.tasks=old;save('tasks');render()});return}
  if(a==='newnote')return newNote();
  if(a==='ng'){setNG(id||'all');go(render,'soft');return}
  if(a==='ngnew')return ngDlg(null);
  if(a==='ngedit')return ngDlg(id);
  if(a==='ngdel'){const g=S.ngroups.find(x=>x.id===id);if(!g)return;const ids=S.notes.filter(n=>n.grp===g.id).map(n=>n.id),was=ui.ng;
   S.ngroups=S.ngroups.filter(x=>x!==g);S.notes.forEach(n=>{if(n.grp===g.id)delete n.grp});if(ui.ng===g.id)setNG('all');save('notes');closeLayer();render();
   toast(`Grupo ${g.name} apagado${ids.length?'; as notas ficaram sem grupo':''}`,()=>{S.ngroups.push(g);S.notes.forEach(n=>{if(ids.includes(n.id))n.grp=g.id});setNG(was);save('notes');render()});return}
  if(a==='opennote')return openNote(id,b);
  if(a==='closenote'){ui.note=null;popSub('note');go(render,'soft');return}
  if(a==='pin'){const n=S.notes.find(x=>x.id===ui.note);n.pinned=!n.pinned;save('notes');render();if(n.pinned)toast('Fixada no Hoje');return}
  if(a==='delnote'){const nid=ui.note;ui.note=null;popSub('note');remove('notes',nid);return}
  if(a==='copynote'){const n=S.notes.find(x=>x.id===ui.note);navigator.clipboard?.writeText((n.title?n.title+'\n\n':'')+n.body).then(()=>toast('Nota copiada'),()=>toast('Não foi possível copiar'));return}
  if(a==='clearex'){closeLayer();const old=JSON.parse(JSON.stringify(S));MODS.forEach(m=>{S[m]=S[m].filter(x=>!x.ex);save(m)});render();toast('Exemplos apagados',()=>{__set_S(old);MODS.forEach(save);render()});return}
  if(a==='backup')return backupDlg();
  if(a==='gask'){MV.login();return}
  if(a==='gretry'){if(tools)gRefresh();else connectGoogle();return}
  if(a==='logout')return MV.logout();
  if(a==='logoutall'){const lb=b.querySelector('.lb')||b;if(b.dataset.armed){MV.logout(true);return}b.dataset.armed='1';const t=lb.textContent,wasDanger=b.classList.contains('danger');lb.textContent='Toque de novo para sair de todos';b.classList.add('danger');buzz(8);setTimeout(()=>{if(b.isConnected){delete b.dataset.armed;lb.textContent=t;if(!wasDanger)b.classList.remove('danger')}},4000);return}
  if(a==='install')return MV.install().then(r=>{if(r==='ios')toast('No iPhone: toque em Compartilhar e depois em “Adicionar à Tela de Início”.')});
  if(a==='gview'){const ev=G.ev.find(x=>x.id===id);if(!ev)return;
   const ro=ev.canEdit?'':'disabled';
   $('#layer').innerHTML=sheet(`<h2>${ev.canEdit?'Editar evento':'Evento'}<span class="gtag">Google</span></h2>
   ${ev.canEdit?'':'<p class="meta m0">Você foi convidado para este evento. Só quem organizou pode alterar.</p>'}
   <label for="g-title">Título<input type="text" id="g-title" name="title" value="${esc(ev.title)}" required ${ro}></label>
   <label for="g-date">Data${ev.allDay&&daysBetween(ev.sdate,ev.edate)>1?' de início':''}<input type="date" id="g-date" name="date" value="${esc(ev.sdate)}" required ${ro}></label>
   <div class="two"><label for="g-time">Início<input type="time" id="g-time" name="time" value="${esc(ev.time)}" ${ro}></label><label for="g-end">Fim<input type="time" id="g-end" name="end" value="${esc(ev.end)}" ${ro}></label></div>
   ${ev.canEdit?'<p class="meta tight">Sem horário, o evento fica como dia inteiro.</p>':''}
   <details ${ev.loc||ev.note?'open':''}><summary>Local e descrição</summary><div>
   <label for="g-loc">Local<input type="text" id="g-loc" name="loc" value="${esc(ev.loc)}" ${ro}></label>
   <label for="g-note">Descrição<textarea id="g-note" name="note" rows="4" ${ro}>${esc(ev.note)}</textarea></label></div></details>
   ${ev.canEdit&&ev.guests?`<label class="inl"><input type="checkbox" class="ck" id="g-notify" checked style="--c:var(--azure)"> Avisar ${ev.guests} ${pl(ev.guests,'convidado')} por e-mail</label>`:''}
   ${ev.rec&&ev.canEdit?'<p class="meta m0">Este evento se repete: a mudança vale só para este dia.</p>':''}
   <p class="err" id="g-err"></p>
   <div class="btns">${ev.canEdit?'<button type="button" class="btn danger" data-act="gdel">Excluir</button>':''}${ev.link?`<a class="btn" href="${esc(ev.link)}" target="_blank" rel="noopener">Abrir no Google</a>`:''}${ev.meet?`<a class="btn" href="${esc(ev.meet)}" target="_blank" rel="noopener">Entrar no Meet</a>`:''}<span class="sp"></span><button type="button" class="btn" data-act="close">${ev.canEdit?'Cancelar':'Fechar'}</button>${ev.canEdit?'<button class="btn pri">Salvar</button>':''}</div>`,'Evento do Google Agenda','form',`data-form="gedit" data-id="${esc(ev.id)}"`);
   return}
  if(a==='gdel'){const f=b.closest('form'),ev=G.ev.find(x=>x.id===f.dataset.id);if(!ev||b.disabled)return;
   if(!b.dataset.sure){b.dataset.sure=1;b.textContent='Confirmar exclusão';buzz(8);return}
   b.disabled=true;b.textContent='Excluindo…';
   const input={eventId:ev.gid};if(ev.guests)input.notificationLevel=$('#g-notify')?.checked?'ALL':'NONE';
   tools.callTool(GS,'delete_event',input).then(()=>{gRefresh();closeLayer();toast('Excluído do Google Agenda')}).catch(err=>{b.disabled=false;b.textContent='Excluir';delete b.dataset.sure;const ge=f.querySelector('#g-err');if(ge){ge.textContent=gErr(err,'excluir');scrollFormErr(ge)}});return}
  if(a==='psync')return pSync(true);
  /* zzz */
  if(a==='zreload'){zInit(true);return}
  if(a==='ztab'){const o=['visao','agentes','motores','equipes','sinais','relatorio'],i0=o.indexOf(zUi.tab||'visao'),i1=o.indexOf(b.dataset.v);if(zUi.tab===b.dataset.v)return;zUi.tab=b.dataset.v;go(render,i1>=i0?'tab-r':'tab-l');return}
  if(a==='zag'){zOpenAg(+id);return}
  if(a==='zwp'){zOpenWp(+id);return}
  if(a==='zcapfill'){const cap=+b.dataset.cap||60,lv=$('#za-lv'),pr=$('#za-pr');if(lv)lv.value=cap;if(pr)pr.value=zPromoForLv(cap-1);buzz(5);return}
  if(a==='ztmnew'){zOpenTeamForm(null);return}
  if(a==='ztmedit'){e.stopPropagation();zOpenTeamForm(id);return}
  if(a==='ztmsel'){zUi.teamSel=id;zUi.farmDays=7;render();return}
  if(a==='ztmdel'){if(!b.dataset.sure){b.dataset.sure=1;b.textContent='Confirmar exclusão';buzz(8);return}const i=S.zzz.findIndex(x=>x.id===id);if(i>=0){const [old]=S.zzz.splice(i,1);if(zUi.teamSel===id)zUi.teamSel='';save('zzz');closeLayer();render();toast('Equipe excluída',()=>{S.zzz.splice(i,0,old);zUi.teamSel=old.id;save('zzz');render()})}return}
  if(a==='zcafe'){const c=zCfg(true);c.cafe=c.cafe===false;save('zzz');render();return}
  if(a==='zmorefarm'){zUi.farmDays=90;render();return}
  if(a==='zsendfarm'){const tm=zTeams().find(x=>x.id===id);if(tm)zSendFarmTasks(tm,+b.dataset.days||1);return}
  if(a==='zcsv'){zExportCSV();return}
  if(a==='zprint'){if(zUi.tab!=='relatorio'){zUi.tab='relatorio';render()}setTimeout(()=>window.print(),80);return}
  if(a==='zsync'){zSyncNow();return}
  if(a==='zgachasync'){zGachaSyncNow();return}
  if(a==='znote'){zAutoNote(true);return}
  if(a==='zpullflt'){zUi.pullFlt=b.dataset.v;render();return}
  if(a==='zbwant'){const c=zCfg(true);c.gacha=c.gacha||{};c.gacha.alvo=c.gacha.alvo===id?'':id;save('zzz');render();toast(c.gacha.alvo?'Banner marcado como objetivo':'Objetivo de banner removido');return}
  if(a==='zwishadd'){zOpenWishDlg();return}
  if(a==='zwishdel'){const c=zCfg(true);c.wish=Array.isArray(c.wish)?c.wish:[];const i=c.wish.findIndex(x=>x.id===id);if(i>=0){const [old]=c.wish.splice(i,1);save('zzz');render();toast('Removido da lista de desejos',()=>{c.wish.splice(i,0,old);save('zzz');render()})}return}
  if(a==='zbatadd'){const c=zCfg(true),cur=zBatteryState().cur;c.bat=Math.max(0,Math.min(240,cur+(parseInt(b.dataset.v)||0)));c.batAt=Date.now();save('zzz');render();buzz(5);return}
  if(a==='znh'){const c=zCfg(true);c.nhWk=b.dataset.wk;c.nhDone=Math.max(0,Math.min(3,parseInt(b.dataset.n)||0));save('zzz');render();buzz(5);return}
  if(a==='zinv'){zOpenInvDlg(id);return}
  if(a==='zinvclear'){const c=zCfg(true),old=Object.assign({},c.inv||{});c.inv={};save('zzz');closeLayer();render();toast('Inventário zerado',()=>{c.inv=old;save('zzz');render()});return}
  /* hermes */
  if(a==='hmstatus'){hmFetchStatus({force:true});return}
  if(a==='hmusotoggle'){hmToggleUso();return}
  if(a==='hmnew'){hmNewConv();return}
  if(a==='hmopen'){hmOpenConv(id);return}
  if(a==='hmback'){hmBackToList();return}
  if(a==='hmmenu'){hmOpenConvMenu(id);return}
  if(a==='hmrename'){hmOpenRename(id);return}
  if(a==='hmdel'){if(b.dataset.confirm||b.dataset.armed){closeLayer();hmDeleteConv(id);return}hmOpenDeleteConfirm(id);return}
  if(a==='hmretryconv'){hmRetryConv();return}
  if(a==='hmretryconvs'){hmLoadConvs(false);return}
  if(a==='hmchip'){hmSend(b.dataset.txt);return}
  if(a==='hmsend'){hmSend();return}
  if(a==='hmstop'){hmStop(b.dataset.run);return}
  if(a==='hmrepetir'){hmRepetir();return}
  if(a==='hmgravar'){hmGravar();return}
  if(a==='hmfilax'){hmCancelarFila(b.dataset.run);return}
  if(a==='hmgravenviar'){hmGravEnviar();return}
  if(a==='hmgravcancel'){hmGravCancelar();return}
  if(a==='hmouvir'){hmOuvir(b.dataset.mid);return}
  if(a==='hmlerauto'){hmToggleLerAuto();return}
  if(a==='hmcopymsg'){hmCopyMsg(b.dataset.mid,b);return}
  if(a==='hmscrollbot'){hmScrollToBottom();return}
  if(a==='hmmodelos'){hmOpenModelsSheet();return}
  if(a==='hmsetpref'){hmSetPref(b.dataset.prov,b.dataset.field,b.dataset.val);return}
  if(a==='hmappr'){hmRespondApproval(b.dataset.run,b.dataset.req,b.dataset.choice);return}
  if(a==='mdcopy'){hmCopyCode(b);return}
  if(a==='hmview'){hmViewFile(id);return}
  if(a==='hmvclose'){hmCloseViewer();return}
  if(a==='hmvtab'){hmViewerSetTab(b.dataset.v);return}
  if(a==='hmvwrap'){hmViewerToggleWrap();return}
  if(a==='hmvcopy'){hmViewerCopy();return}
  if(a==='hmvshare'){hmViewerShare();return}
  if(a==='hmvzoom'){hmViewerToggleZoom();return}
  if(a==='hmvretry'){hmViewerRetry();return}
  if(a==='hmfiles'){hmOpenFilesSheet();return}
  if(a==='hmattach'){hmTriggerAttach();return}
  if(a==='hmattdel'){hmRemoveAtt(b.dataset.lid);return}
  if(a==='hmcusto'){hmOpenCusto(b.dataset.mid);return}
  if(a==='hmpensou'){hmTogglePensou(b.dataset.mid,b);return}
  if(a==='hmaudio'){hmAudioToggle(b.dataset.fid,b);return}
  if(a==='hmaudioseek'){hmAudioSeek(b.dataset.fid,b,e);return}
  if(a==='hmattpick'){hmAttachPick(b.dataset.kind);return}
  if(a==='hmperm'){hmOpenPermSheet();return}
  if(a==='hmsetmodo'){hmSetModo(b.dataset.val);return}
  if(a==='hmyoloconfirm'){hmConfirmarYolo();return}
  if(a==='hmyolocancel'){hmCancelarYolo();return}
  if(a==='hmyoloff'){hmDesativarYolo();return}
  if(a==='hmavisos'){hmToggleAvisos();return}
  if(a==='hmconfsend'){hmConfirmarEnvioManual();return}
  if(a==='hmconfcancel'){hmCancelarEnvioManual();return}
  if(a==='ecopenconv'){hmAbrirConversaAviso(id);return}
  if(a==='eccloseaviso'){hmFecharAvisoInterno();return}
  if(a==='hmtela'){hmIrTela(b.dataset.v,b.dataset.id);return}
  if(a==='hmvoltar'){hmVoltarTela();return}
  if(a==='hmlinhadia'){hmSetLinhaDia(b.dataset.v);return}
  if(a==='hmajustes'){hmOpenAjustesSheet();return}
  if(a==='hmmsgmenu'){hmOpenMsgMenu(b.dataset.mid);return}
  if(a==='hmmodelosmais'){hmToggleMaisModelos();return}
  if(a==='hmmodelospag'){hmSetModelsPage(b.dataset.v);return}
  if(a==='hmplanosgo'){hmIrPlanosDaFolha();return}
  /* hoje */
  if(a==='hjvoz'){hmVozDaHoje();return}
  if(a==='hjenviar'){const inp=$('#hj-input');hmEnviarDaHoje(inp?inp.value:'');return}
  if(a==='hjanexar'){hmAnexarDaHoje();return}
  if(a==='import')return importDlg();
  if(a==='impgo'){const add=imp.rows.filter(r=>!r.dup);S.tx.push(...add.map(r=>({id:uid(),type:r.type,desc:r.desc,amount:r.amount,cat:r.cat,date:r.date,imp:r.key})));save('tx');closeLayer();if(add[0])ui.fin=ym(add[0].date);render();toast(add.length+' lançamentos importados',()=>{const ks=new Set(add.map(r=>r.key));S.tx=S.tx.filter(x=>!ks.has(x.imp));save('tx');render()});return}
  if(a==='bkcopy'){navigator.clipboard?.writeText($('#bk').value).then(()=>toast('Backup copiado'),()=>{$('#bk').select();toast('Selecionado: use Ctrl+C')});return}
  if(a==='bkload'){try{const d=JSON.parse($('#bk').value);if(!CORE.every(m=>Array.isArray(d[m])))throw 0;const old=S;__set_S(Object.fromEntries(MODS.map(m=>[m,Array.isArray(d[m])?d[m]:[]])));S.ngroups=Array.isArray(d.ngroups)?d.ngroups:[];cleanS();fixNG();MODS.forEach(save);closeLayer();render();toast('Backup restaurado',()=>{__set_S(old);MODS.forEach(save);render()})}catch(err){toast('Esse texto não é um backup válido')}return}
 });
 document.addEventListener('submit',e=>{
  e.preventDefault();const f=e.target;
  if(f.dataset.form==='deck'){sDeckSave(f);return}
  if(f.dataset.form==='card'){sCardSave(f);return}
  if(f.dataset.form==='hmrename'){hmSaveRename(f);return}
  if(f.dataset.form==='zag'){
   const aid=+f.dataset.id,fd=new FormData(f),own=!!fd.get('owned');
   let rec=zAgRec(aid);
   if(!rec){rec={id:'ag:'+aid,tipo:'ag',aid};S.zzz.push(rec)}
   const num=(k,lo,hi,def)=>fd.has(k)?Math.max(lo,Math.min(hi,parseInt(fd.get(k))||lo)):def;
   const lv=num('lv',1,60,rec.lv||1);
   const promo=fd.has('promo')?Math.max(0,Math.min(5,parseInt(fd.get('promo'))||0)):(rec.promo??zPromoForLv(lv-1));
   const mind=fd.has('mind')?Math.max(0,Math.min(6,parseInt(fd.get('mind'))||0)):(rec.mind||0);
   const core=fd.has('core')?Math.max(0,Math.min(6,parseInt(fd.get('core'))||0)):(rec.core||0);
   const sk=fd.has('sk0')?[0,1,2,3,4].map(i=>Math.max(1,Math.min(12,parseInt(fd.get('sk'+i))||1))):(Array.isArray(rec.sk)?rec.sk:[1,1,1,1,1]);
   const wid=fd.has('wid')?(parseInt(fd.get('wid'))||0):(rec.wid||0);
   const wlv=num('wlv',1,60,rec.wlv||1);
   const wref=num('wref',1,5,rec.wref||1);
   const d4=fd.has('d4')?(parseInt(fd.get('d4'))||0):(rec.d4||0),d2=fd.has('d2')?(parseInt(fd.get('d2'))||0):(rec.d2||0),d4g=parseInt(fd.get('d4g'))||0,d2g=parseInt(fd.get('d2g'))||0;
   const dst=fd.get('dst')==='pronto'?'pronto':'andamento';
   Object.assign(rec,{owned:own,lv,promo,mind,core,sk,wid,wlv,wref,d4,d2,d4g,d2g,dst});
   if(own&&wid){let wr=zWpRec(wid);if(!wr){wr={id:'wp:'+wid,tipo:'wp',wid,owned:true,lv:wlv,ref:wref,qty:1};S.zzz.push(wr)}else{wr.owned=true;if(wlv>(wr.lv||0))wr.lv=wlv;if(wref>(wr.ref||0))wr.ref=wref}}
   save('zzz');closeLayer();render();toast((ZD.agMap[aid]?.nome||'Agente')+' salvo');return}
  if(f.dataset.form==='zwp'){
   const wid=+f.dataset.id,fd=new FormData(f),own=!!fd.get('owned');
   const lv=Math.max(1,Math.min(60,parseInt(fd.get('lv'))||1));
   const ref=Math.max(1,Math.min(5,parseInt(fd.get('ref'))||1));
   const qty=Math.max(1,Math.min(20,parseInt(fd.get('qty'))||1));
   let rec=zWpRec(wid);
   if(!rec){rec={id:'wp:'+wid,tipo:'wp',wid};S.zzz.push(rec)}
   Object.assign(rec,{owned:own,lv,ref,qty});
   save('zzz');closeLayer();render();toast((ZD.wpMap[wid]?.nome||'Motor')+' salvo');return}
  if(f.dataset.form==='ztm'){
   const fd=new FormData(f),tid=f.dataset.id,nome=String(fd.get('nome')||'').trim().slice(0,50);
   if(!nome){toast('Dê um nome à equipe');return}
   const ags=[0,1,2].map(i=>parseInt(fd.get('ag'+i))||0).filter((v,i,arr)=>v>0&&arr.indexOf(v)===i);
   if(!ags.length){toast('Escolha pelo menos 1 agente para a equipe');return}
   const bb=parseInt(fd.get('bb'))||0;
   const alvos={lv:Math.max(1,Math.min(60,parseInt(fd.get('alv'))||60)),sk:Math.max(1,Math.min(12,parseInt(fd.get('ask'))||11)),core:Math.max(0,Math.min(6,parseInt(fd.get('acore'))||6)),wlv:Math.max(1,Math.min(60,parseInt(fd.get('awlv'))||60))};
   let tm=tid?S.zzz.find(x=>x.id===tid):null;
   if(tm){Object.assign(tm,{nome,ags,bb,alvos})}else{tm={id:'tm:'+uid(),tipo:'tm',nome,ags,bb,alvos};S.zzz.push(tm)}
   zUi.teamSel=tm.id;zUi.farmDays=7;
   save('zzz');closeLayer();render();toast(tid?'Equipe atualizada':'Equipe '+nome+' criada');return}
  if(f.dataset.form==='zgacha'){
   const fd=new FormData(f),c=zCfg(true);
   c.gacha=Object.assign({},c.gacha,{poly:Math.max(0,parseInt(fd.get('poly'))||0),tapes:Math.max(0,parseInt(fd.get('tapes'))||0),pity:Math.max(0,Math.min(89,parseInt(fd.get('pity'))||0)),guar:!!fd.get('guar'),interKnotPass:!!fd.get('pass'),alvo:String(fd.get('alvo')||'')});
   save('zzz');render();toast('Planejador de tiros atualizado');return}
  if(f.dataset.form==='zwish'){
   const fd=new FormData(f),c=zCfg(true);c.wish=Array.isArray(c.wish)?c.wish:[];
   const [tipo,rawId]=String(fd.get('alvo')||'').split(':'),itemId=Number(rawId);
   if(!itemId)return;
   const prio=Math.max(1,Math.min(3,parseInt(fd.get('prio'))||2)),nota=String(fd.get('nota')||'').trim().slice(0,60);
   const ex=c.wish.find(x=>x.tipo===tipo&&x.itemId===itemId);
   if(ex){ex.prio=prio;ex.nota=nota}else c.wish.push({id:uid(),tipo,itemId,prio,nota});
   save('zzz');closeLayer();render();toast('Adicionado à lista de desejos');return}
  if(f.dataset.form==='zinv'){
   const fd=new FormData(f),c=zCfg(true);c.inv=Object.assign({},c.inv||{});
   for(const[k,v]of fd.entries()){if(!k.startsWith('m_'))continue;const id=k.slice(2),n=Math.max(0,parseInt(v)||0);if(n>0)c.inv[id]=n;else delete c.inv[id]}
   save('zzz');closeLayer();render();toast('Inventário salvo; rotina de farm recalculada');return}
  if(f.dataset.form==='zgachaimp'){
   const url=String(new FormData(f).get('url')||'').trim();
   if(!url)return;
   if(!window.MV||!MV.zzzGacha){toast('A importação de histórico precisa do app conectado ao servidor.');return}
   zUi.gachaBusy=true;render();
   MV.zzzGacha(url).then(async r=>{await connect();zUi.gachaBusy=false;render();toast(`${r.added} puxadas novas importadas (total: ${r.total})`)}).catch(err=>{zUi.gachaBusy=false;render();toast(err?.message||'Não consegui importar o histórico de sinais.')});
   return}
  if(f.dataset.form==='ng'){
   const d=Object.fromEntries(new FormData(f)),name=String(d.name||'').trim().replace(/\s+/g,' ').slice(0,40),color=GCOL.some(c=>c[0]===d.color)?d.color:'lav',gid=f.dataset.id;
   if(!name){toast('Dê um nome ao grupo');const el=f.querySelector('#ng-name');el&&el.focus();return}
   if(S.ngroups.some(x=>x.id!==gid&&norm(x.name)===norm(name))){toast('Já existe um grupo com esse nome');return}
   let g=gid?S.ngroups.find(x=>x.id===gid):null;
   if(g){g.name=name;g.color=color}else{g={id:uid(),name,color};S.ngroups.push(g)}
   const n=f.dataset.note?S.notes.find(x=>x.id===f.dataset.note):null;
   if(n){n.grp=g.id;if(ui.ng!=='all')setNG(g.id)}else if(!gid)setNG(g.id);
   save('notes');closeLayer();render();toast(gid?'Grupo salvo':n?'Nota movida para '+name:'Grupo '+name+' criado');return}
  if(f.dataset.form==='gedit'){
   const ev=G.ev.find(x=>x.id===f.dataset.id),d=Object.fromEntries(new FormData(f)),err=f.querySelector('#g-err'),btn=f.querySelector('.btn.pri');
   if(!ev||!tools||!btn||btn.disabled)return;
   const input={eventId:ev.gid},title=String(d.title||'').trim();
   if(title&&title!==ev.title)input.summary=title;
   if(d.loc!==ev.loc)input.location=d.loc;
   if(String(d.note).trim()!==ev.note)input.description=d.note;
   if(d.date!==ev.sdate||d.time!==ev.time||d.end!==ev.end){
    if(!d.time){const span=ev.allDay?Math.max(1,daysBetween(ev.sdate,ev.edate)):1;input.allDay=true;input.startTime=d.date+'T00:00:00';input.endTime=addDays(d.date,span)+'T00:00:00'}
    else{
     const ed=ev.allDay?d.date:addDays(ev.edate||ev.sdate,daysBetween(ev.sdate,d.date));let end=d.end;
     if(!end){const [h,m]=d.time.split(':').map(Number);end=h>=23?'23:59':pad(h+1)+':'+pad(m)}
     if(ed===d.date&&end<=d.time){err.textContent='O fim precisa ser depois do início.';scrollFormErr(err);return}
     input.startTime=`${d.date}T${d.time}:00`;input.endTime=`${ed}T${end}:00`;if(ev.allDay)input.allDay=false;
    }
   }
   if(Object.keys(input).length===1){closeLayer();return}
   if(ev.guests)input.notificationLevel=f.querySelector('#g-notify')?.checked?'ALL':'NONE';
   const original=[...btn.childNodes];btn.disabled=true;btn.setAttribute('aria-busy','true');btn.classList.add('is-saving');if(!btn.classList.contains('fi-ok'))btn.textContent='Salvando…';err.textContent='';
   tools.callTool(GS,'update_event',input).then(()=>{gRefresh();if(input.startTime){ui.sel=d.date;ui.cal=ym(d.date)}closeLayer();render();toast('Alterado no Google Agenda')}).catch(x=>{btn.disabled=false;btn.removeAttribute('aria-busy');btn.classList.remove('is-saving');btn.replaceChildren(...original);err.textContent=gErr(x,'salvar');scrollFormErr(err)});
   return;
  }
  if(f.dataset.form==='habqtd'){habSaveQty(f);return}
  if(f.dataset.form==='habit'){
   const fd=new FormData(f),g=k=>String(fd.get(k)||'').trim(),name=g('name').replace(/\s+/g,' ').slice(0,60);
   if(!name){toast('Dê um nome ao hábito');const el=f.querySelector('#f-name');el&&el.focus();return}
   const freq=['d','s','w'].includes(g('freq'))?g('freq'):'d',days=fd.getAll('days').map(Number).filter(n=>n>=0&&n<7).sort();
   if(freq==='s'&&!days.length){toast('Escolha pelo menos um dia da semana');return}
   const d={name,icon:hHas(g('icon'))?g('icon'):'',color:GCOL.some(c=>c[0]===g('color'))?g('color'):'cyan',freq,n:Math.max(1,Math.min(6,parseInt(g('n'))||3)),days:freq==='s'?days:[1,2,3,4,5],goal:Math.max(0,Math.min(9999,parseInt(g('goal'))||0)),unit:g('unit').slice(0,20),part:['m','t','n'].includes(g('part'))?g('part'):'',cue:g('cue').replace(/^depois de\s+/i,'').slice(0,120),why:g('why').slice(0,240)};
   const id=f.dataset.id;let h;
   if(id){h=S.habits.find(x=>x.id===id);if(!h)return;
    /* mudou a meta: o que já estava feito continua feito */
    if(hGoal(h)!==d.goal){const L=Object.assign({},h.log);for(const k in L)if(hDone(h,k))L[k]=true;h.log=L}
    Object.assign(h,d);delete h.ex}
   else{h=Object.assign({id:uid(),log:{},start:today()},d);S.habits.push(h)}
   save('habits');buzz(6);
   if(f.dataset.back){render();openHabit(h.id)}else{closeLayer();render()}
   toast(id?'Hábito salvo':name+' criado. Comece hoje, mesmo que seja pequeno.');
   return}
  if(f.dataset.form==='quicktask'){
   const inp=f.querySelector('input'),v=inp.value.trim();if(!v)return;
   const p=parseQuickTask(v,today()),due=p.due||(route()==='hoje'?today():'');
   S.tasks.push({id:uid(),title:p.title,due,prio:p.prio,done:false});
   save('tasks');buzz(6);const fid=inp.id;render();
   if(p.hora)toast(`Tarefa criada com ${p.hora} no título, sem alarme.`);
   else if(p.due)toast(`Tarefa para ${fmtQuickDue(p.due)}.`);
   $('#'+fid)&&$('#'+fid).focus();return;
  }
  if(f.dataset.form==='item'){
   const mod=f.dataset.mod,id=f.dataset.id,d=Object.fromEntries(new FormData(f));
   if('amount' in d){
    const res=parseMoneyInput(d.amount,mod);
    if(!res.ok){
     const amt=f.querySelector('#f-amount'),er=f.querySelector('#f-err');
     if(amt){
      amt.setCustomValidity(res.err);
      amt.setAttribute('aria-invalid','true');
      amt.setAttribute('aria-describedby','f-err');
      try{amt.focus()}catch(err){}
     }
     if(er){er.dataset.for=amt&&amt.id||'';er.textContent=res.err;scrollFormErr(er)}
     return;
    }
    d.amount=res.value;
   }
   if('day' in d)d.day=Math.max(1,Math.min(31,parseInt(d.day)||1));
   if('prio' in d)d.prio=+d.prio;
   const gbox=f.querySelector('#f-google');
   if(mod==='events'&&!id&&gbox&&gbox.checked&&tools){
    /* optimistic: the event shows at once, marked as saving, and comes back to the form if Google refuses */
    const pe={id:'pend:'+uid(),title:d.title,date:d.date,time:d.time||'',g:1,pend:1};
    G.pend.push(pe);ui.sel=d.date;ui.cal=ym(d.date);closeLayer();render();buzz(6);
    gCreate(d).then(()=>{pe.ok=1;pe.pend=0;render();gRefresh();toast('Salvo no Google Agenda')}).catch(err=>{
     G.pend=G.pend.filter(x=>x!==pe);render();const c=err&&err.code;
     openForm('events',null,d,gErr(err,'salvar')+(c==='tool_error'?'':' Ou desmarque a opção para salvar só no app.'))});
    return;
   }
   if(id){const it=S[mod].find(x=>x.id===id),oc=it.cat;Object.assign(it,d);delete it.ex;if(mod==='tx'&&it.imp){it.man=1;if(d.cat&&d.cat!==oc)learnCat(it)}}else S[mod].push(Object.assign(DEF[mod](),d,{id:uid()}));
   if(mod==='events'&&d.date){ui.sel=d.date;ui.cal=ym(d.date)}
   save(mod);closeLayer();render();buzz(6);
  }
 });
 document.addEventListener('input',e=>{
  clearFieldErr(e.target);
  const id=e.target.id;
  if(id==='ckq'){ck.i=0;ckRender(e.target.value);return}
  if(id==='h-qtd'){habQtyInput(e.target);return}
  if(id==='hisq'){hFind(e.target);return}
  if(id==='f-name'&&e.target.closest('[data-form=habit],[data-form=deck]')){hPv(e.target.closest('form'));return}
  if(id==='cq'){ui.cq=e.target.value;ui.cn=100;renderPart(['#cres','#ccnt']);return}
  if(id==='z-aq'||id==='z-wq'){const k=id==='z-aq'?'q':'wq';zUi[k]=e.target.value;renderPart([id==='z-aq'?'#zares':'#zwres']);return}
  if(id==='simpt'){clearTimeout(impT);__set_impT(setTimeout(sImpPv,250));return}
  if(id==='simpn'){e.target.dataset.touched=1;return}
  if(id==='qt-main'||id==='qt-hoje'){
   const hint=document.querySelector(`[data-qthint="${id}"]`);
   if(hint){
    const p=parseQuickTask(e.target.value,today());
    if(id==='qt-main'){renderQuickPills(hint,p)}
    else if(p.due){
     const pr=p.prio===1?' · prioridade alta':p.prio===3?' · prioridade baixa':'';
     hint.textContent=`Prazo: ${fmtQuickDue(p.due)}${pr}`;
     hint.hidden=false;
    }else{hint.textContent='';hint.hidden=true}
   }
   return;
  }
  if(id==='f-desc'){const f=e.target.form,c=$('#f-cat');if(f&&f.dataset.new&&c&&!c.dataset.touched){const ty=(f.querySelector('input[name=type]:checked')||{}).value||'out';c.value=autoCat(e.target.value,ty);syncTxCatChips(c.value)}return}
  if(id==='nq'){ui.q=e.target.value;renderPart(['#nres']);return}
  if(id==='hm-input'){hmInputChange(e.target);return}
  if(id==='hj-input'){hmSetRascunhoEntrada(e.target.value);hjSyncBarra(e.target);return}
  if(id==='ntitle'||id==='nbody'){const n=S.notes.find(x=>x.id===ui.note);if(!n)return;n[id==='ntitle'?'title':'body']=e.target.value;n.updated=Date.now();delete n.ex;clearTimeout(nT);nT=setTimeout(()=>save('notes'),400);
   const li=document.querySelector(`.nitem[data-id="${n.id}"]`);if(li){li.querySelector('.ttl').textContent=n.title||'Sem título';const fl=li.querySelector('.fl');if(fl)fl.textContent=String(n.body||'').trim().replace(/\s+/g,' ').slice(0,160)||'Sem texto'}}
 });
 document.addEventListener('keydown',e=>{
  if(e.target.id==='f-amount'&&e.key==='Enter'&&e.target.closest('form[data-mod=tx]')){e.preventDefault();const desc=$('#f-desc');desc&&desc.focus();return}
  if(e.key==='Enter'&&e.target&&e.target.form&&e.target.form.dataset.form==='item')resetItemValidity(e.target.form);
  if(e.target.id==='hm-input'){hmKeyDown(e);return}
  if(e.target.id==='hj-input'){
   const mobile=matchMedia('(max-width: 760px)').matches||matchMedia('(pointer: coarse)').matches;
   if(e.key==='Enter'&&!e.shiftKey&&!e.isComposing&&e.keyCode!==229&&!e.repeat&&!mobile){e.preventDefault();hmEnviarDaHoje(e.target.value)}
   return;
  }
  if(e.target.id!=='hisq'||e.key!=='Enter')return;
  e.preventDefault();
  const l=[...document.querySelectorAll('.hipk label')].find(x=>!x.hidden&&!x.closest('[hidden]'));
  if(l){const i=l.querySelector('input');i.checked=true;i.dispatchEvent(new Event('change',{bubbles:true}));l.scrollIntoView({block:'nearest'})}
 });
 document.addEventListener('toggle',e=>{
  if(e.target.id!=='hicd'||!e.target.open)return;
  const i=e.target.querySelector('.hipk input:checked');if(!i)return;
  const l=i.closest('label'),box=l.closest('.hipk');
  box.scrollTop+=l.getBoundingClientRect().top-box.getBoundingClientRect().top-34;
 },true);
 document.addEventListener('keydown',e=>{
  // prende o foco (Tab / Shift+Tab) dentro da folha aberta
  if(e.key==='Tab'){
   const dlg=$('#layer .dlg');
   if(dlg&&!dlg.classList.contains('out')){
    const list=[...dlg.querySelectorAll('a[href],button:not([disabled]),input:not([disabled]):not([type=hidden]),select:not([disabled]),textarea:not([disabled]),summary,[tabindex]:not([tabindex="-1"])')].filter(el=>el.offsetParent!==null&&getComputedStyle(el).visibility!=='hidden');
    if(!list.length){e.preventDefault();return}
    const first=list[0],last=list[list.length-1],cur=document.activeElement;
    if(e.shiftKey){if(cur===dlg||!dlg.contains(cur)||cur===first){e.preventDefault();last.focus()}}
    else{if(!dlg.contains(cur)||cur===last){e.preventDefault();first.focus()}}
    return;
   }
  }
  if(e.isComposing||e.keyCode===229)return;
  const active=document.activeElement;
  const typing=/^(INPUT|TEXTAREA|SELECT)$/.test(active?.tagName||'')||!!active?.isContentEditable;
  if((e.ctrlKey||e.metaKey)&&e.key.toLowerCase()==='k'){
   e.preventDefault();
   if(SQ||hmViewerIsOpen())return;
   if(isLayerOpen()){if($('#ckq'))$('#ckq').focus();return}
   if(active&&active.closest&&active.closest('.editor,form'))return;
   if(matchMedia('(max-width:760px)').matches&&$('.notes.open'))return;
   cmdk();return;
  }
  if($('#ckq')&&active===$('#ckq')){
   if(e.key==='ArrowDown'||e.key==='ArrowUp'){e.preventDefault();ck.i=(ck.i+(e.key==='ArrowDown'?1:-1)+ck.items.length)%Math.max(1,ck.items.length);document.querySelectorAll('.ckit').forEach((x,i)=>{x.setAttribute('aria-selected',i===ck.i);if(i===ck.i)x.scrollIntoView({block:'nearest'})});return}
   if(e.key==='Enter'){e.preventDefault();if(!e.repeat)ckRun(ck.i);return}
  }
  const cf=e.target.closest&&e.target.closest('form[data-form=card]');
  if(cf&&(e.ctrlKey||e.metaKey)){
   if(e.key==='Enter'){e.preventDefault();cf.requestSubmit();return}
   if(e.shiftKey&&e.key.toLowerCase()==='c'){e.preventDefault();czWrap(false);return}
  }
  if(e.key==='Escape'&&isLayerOpen()){tryCloseLayer();return}
  if(e.key==='Escape'&&hmViewerIsOpen()){e.preventDefault();hmCloseViewer();return}
  /* estudo: espaço mostra a resposta, 1–4 respondem (Errei, Difícil, Bom, Fácil), Z desfaz */
  if(SQ&&!$('#layer').innerHTML){
   if(e.target.id==='sty'){if(e.key==='Enter'){e.preventDefault();if(!e.repeat)sShow()}else if(e.key==='Escape'){e.preventDefault();if(!e.repeat)sClose()}return}
   if(e.ctrlKey||e.metaKey||e.altKey){if((e.ctrlKey||e.metaKey)&&e.key.toLowerCase()==='z'){e.preventDefault();sUndo()}return}
   if(typing)return;
   const k=e.key,onBtn=e.target.closest&&e.target.closest('#study button');
   if(k==='Escape'){e.preventDefault();if(!e.repeat)sClose();return}
   if(k===' '||k==='Enter'){
    if(onBtn)return;
    e.preventDefault();
    if(e.repeat||!SQ.cur)return;
    if(SQ.shown){
     const wr=SQ.cur[0].t!=='y'&&sWr();
     if(!wr)sAns(SQ.tv&&SQ.tv.sug||3);
    }else sShow();
    return;
   }
   if(/^[1-4]$/.test(k)){e.preventDefault();if(!e.repeat&&SQ.shown)sAns(+k);return}
   if(k==='z'||k==='Z'){sUndo();return}
   if(k==='w'||k==='W'){sWrToggle();return}
   if(!SQ.cur)return;
   if(k==='e'||k==='E'){e.preventDefault();openCardForm(SQ.cur[0].id);return}
   if(k==='*'){sAct('sflag');return}
   if(k==='-'){sAct('sbury');return}
   if(k==='@'){sAct('ssusp');return}
   if(k==='r'||k==='R'){sSay();return}
   if(k==='i'||k==='I'){sInfo(SQ.cur[0].id,SQ.cur[1].o);return}
   return;
  }
  if(!typing&&!$('#layer').innerHTML&&!e.ctrlKey&&!e.metaKey&&!e.altKey){
   if(e.key==='/'){e.preventDefault();cmdk()}
   else if(e.key==='n'){e.preventDefault();openForm('tasks')}
  }
 });
}
