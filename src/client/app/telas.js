// Minha Vida · telas. Gerado a partir do app de arquivo único; veja docs/ARQUITETURA.md.
import { MV } from '../api.js';
import { addDays, brl, daysTo, esc, fdate, HIDE, MES, norm, parse, pl, rel, SEM, today, TRANSF, ym, ymd } from './base.js';
import { gdot, ic, ngOf, ngSorted, S, ui } from './identidade.js';
import { allEv, G, gBar, gWatch } from './google.js';
import { B } from './banco.js';
import { bankCard, cardBillsSec, invSec } from './investimentos.js';
import { billDue, billRow, byTime, evList, exBanner, fmtShortDate, icExtra, monthTx, nowHM, pendBills, sec, sums, taskRow, txRow, untilHM, up1 } from './ajudantes.js';
import { hToday } from './habitos.js';
import { sToday } from './estudos-pagina.js';
import { zTodayCard } from './zzz.js';
import { hmTodayCard } from './hermes.js';

/* ---------- views ---------- */
export const V={};

// o que este arquivo executa ao abrir o app, na ordem original (chamado pelo main.js)
export function __init_telas() {
 V.hoje=()=>{
  const t=today(),d=parse(t),m=ym(t),s=sums(m),h=new Date().getHours();
  const evs=allEv().filter(e=>e.date===t).sort(byTime);
  const tks=S.tasks.filter(x=>x.due&&x.due<=t&&(!x.done||x.due===t)).sort((a,b)=>a.done-b.done||a.prio-b.prio);
  const open=tks.filter(x=>!x.done),late=open.filter(x=>x.due<t),doneN=tks.length-open.length;
  const bills=S.bills.filter(b=>!b.paid?.[m]&&daysTo(billDue(b,m))<=7).sort((a,b)=>a.day-b.day);
  const pin=S.notes.find(n=>n.pinned);
  const next=allEv().filter(e=>e.date>t&&e.date<=addDays(t,7)).sort(byTime).slice(0,3);
  const n=nowHM(),up=evs.find(e=>e.time&&e.time>=n);
  const greet=h<5?'Boa noite':h<12?'Bom dia':h<18?'Boa tarde':'Boa noite';
  const rawName=String((MV&&MV.me&&MV.me()?.name)||'').trim();
  const firstName=rawName?rawName.split(/\s+/)[0]:'';
  const greetTxt=firstName?`${greet}, ${firstName}`:greet;
  const dateTxt=`${up1(SEM[d.getDay()])}, ${d.getDate()} de ${MES[d.getMonth()]}`;
  const progTxt=tks.length?` · ${doneN} de ${tks.length} ${pl(tks.length,'tarefa')}`:'';
  const bank=B.acc.filter(a=>a.tipo==='conta'&&a.saldo!=null).reduce((a,b)=>a+b.saldo,0);

  const nowAct=up?(up.g&&!up.pend&&!up.ok?`data-act="gview" data-id="${esc(up.id)}"`:up.pend||up.ok?'':`data-act="edit" data-mod="events" data-id="${esc(up.id)}"`):'',nowTag=nowAct?'button type="button"':'div';
  const upSub=up?[esc((up.loc||up.note||'').slice(0,70)),up.g?'Google':''].filter(Boolean).join(' · '):'';
  const upRel=up?untilHM(up.time):'';
  const nowUp=up?`<${nowTag} class="hj-next-row"${nowAct?' '+nowAct:''}><span class="hj-next-time">${esc(up.time)}</span><span class="hj-next-txt grow"><span class="hj-next-ttl">${esc(up.title)}</span>${upSub?`<span class="hj-next-sub">${upSub}</span>`:''}</span>${upRel?`<span class="hj-next-in">${esc(upRel)}</span>`:''}</${nowAct?'button':'div'}>`:'';
  const nowLate=late.length?`<a class="hj-next-late" href="#tarefas" data-act="tlate"><span class="hj-next-txt grow"><span class="hj-late-k">Atrasada${late.length>1?` · ${late.length} tarefas`:''}</span><span class="hj-next-ttl">${esc(late[0].title)}${late.length>1?` e +${late.length-1}`:''}</span></span><span class="hj-late-when">${rel(late[0].due)}</span></a>`:'';
  const nowBlock=(nowUp||nowLate)?`<section class="hj-next" aria-label="A seguir"><div class="hj-next-h">A seguir</div>${nowUp}${nowLate}</section>`:'';

  const agendaBody=`${G.st==='ask'?gBar():''}${evList(evs,'Nada marcado para hoje.',{clean:true})}${next.length?`<h3 class="limpo-sec-h hj-sub-h">Próximos dias</h3><div class="limpo-list">${next.map(e=>`<div class="row hj-next-day"><span class="hj-nd-when">${rel(e.date)}${e.time?' · '+e.time:''}</span><button type="button" class="link grow" ${e.g&&!e.pend&&!e.ok?`data-act="gview" data-id="${esc(e.id)}"`:e.pend||e.ok?'':`data-act="edit" data-mod="events" data-id="${e.id}"`}><span class="ttl">${esc(e.title)}</span>${e.g?'<span class="meta"> · Google</span>':''}</button></div>`).join('')}</div>`:''}`;

  const moneyBody=`<div class="hj-figs"><div class="hj-fig"><span class="hj-fk">Saldo do mês</span><span class="hj-fv${!HIDE&&s.b<0?' neg':''}">${brl(s.b)}</span></div><div class="hj-fig"><span class="hj-fk">${B.acc.length?'Nas suas contas':'Gastos'}</span><span class="hj-fv">${brl(B.acc.length?bank:s.o)}</span></div></div>${bills.length?`<h3 class="limpo-sec-h hj-sub-h">Contas a vencer</h3><div class="limpo-list">${bills.map(b=>billRow(b,m)).join('')}</div>`:'<p class="limpo-empty">Nenhuma conta nos próximos 7 dias.</p>'}`;

  const pinPrev=pin?pin.body.trim().replace(/\s+/g,' ').slice(0,180):'';

  return `<div class="wrap hoje-wrap limpo-tela limpo-hoje">
  <header class="hj-head">
   <h1>${esc(greetTxt)}</h1>
   <p class="hj-meta">${dateTxt}${progTxt}</p>
  </header>
  <div class="hj-layout">
   <div class="hj-main">
    ${nowBlock}
    <section class="hj-sec h-tk" aria-label="Para hoje">
     <div class="hj-sec-h"><h2>Para hoje</h2>${open.length?`<span class="hj-sec-cnt">${open.length} ${pl(open.length,'aberta')}</span>`:''}</div>
     ${tks.length?`<div class="limpo-list">${tks.map(x=>taskRow(x,{hideToday:true})).join('')}</div>`:'<p class="limpo-empty">Nada pendente para hoje.</p>'}
     <form class="qa hj-qa" data-form="quicktask"><input type="text" id="qt-hoje" placeholder="Nova tarefa" aria-label="Nova tarefa para hoje"><button type="submit" class="hj-qa-btn" aria-label="Adicionar tarefa">${ic('plus')}</button></form>
     <p class="meta qt-hint" data-qthint="qt-hoje" aria-live="polite" hidden></p>
    </section>
   </div>
   <div class="hj-side">
    ${sec('Agenda de hoje',`<button type="button" class="hj-act" data-act="new" data-mod="events">${ic('plus')}Compromisso</button>`,agendaBody,'azure','h-ag')}
    ${sec('Hábitos',`<a class="hj-act" href="#habitos">Ver todos</a>`,hToday(true),'cyan','h-hb','hb')}
    ${sec(`Contas e dinheiro`, `<a class="hj-act" href="#financas">Abrir</a>`,moneyBody,'gold','h-dn','dn')}
    ${pin?sec('Nota fixada','',`<button type="button" class="link hj-pin" data-act="opennote" data-id="${pin.id}"><span class="ttl">${esc(pin.title||'Sem título')}</span>${pinPrev?`<span class="hj-pin-body">${esc(pinPrev)}</span>`:''}</button>`,'lav','h-nt','nt'):''}
    ${S.decks.length?sec('Estudos',`<a class="hj-act" href="#estudos">Abrir</a>`,sToday(),'mint','h-es','es'):''}
    ${hmTodayCard()}
    ${zTodayCard()}
   </div>
  </div>
  ${exBanner()}
  </div>`;
 };

 V.agenda=()=>{
  const t=today(),sel=ui.sel,m=ui.cal,[y,mo]=m.split('-').map(Number);
  const first=new Date(y,mo-1,1),start=addDays(ymd(first),-first.getDay());
  const daysInMonth=new Date(y,mo,0).getDate(),nCells=Math.ceil((first.getDay()+daysInMonth)/7)*7;
  const cells=Array.from({length:nCells},(_,i)=>addDays(start,i));
  const bdays={};S.bills.forEach(b=>{bdays[billDue(b,m)]=1});
  gWatch();

  const evAll=allEv();
  const ws=addDays(sel,-parse(sel).getDay());
  const week=Array.from({length:7},(_,i)=>addDays(ws,i));
  const wds=['D','S','T','Q','Q','S','S'];
  const hasAny=c=>{
   const cm=ym(c);
   return evAll.some(e=>e.date===c)||S.tasks.some(x=>x.due===c&&!x.done)||S.bills.some(b=>billDue(b,cm)===c);
  };

  const evs=evAll.filter(e=>e.date===sel).sort(byTime);
  const tks=S.tasks.filter(x=>x.due===sel);
  const bl=S.bills.filter(b=>billDue(b,ym(sel))===sel);

  const upEvs=evAll.filter(e=>e.date>sel&&e.date<=addDays(sel,7)).sort(byTime);
  const upGroups=[];
  for(const e of upEvs){
   let g=upGroups[upGroups.length-1];
   if(!g||g.date!==e.date)upGroups.push(g={date:e.date,items:[]});
   g.items.push(e);
  }
  const tmr=addDays(t,1);
  const upHtml=upGroups.length?`<div class="ag-upcoming">${upGroups.map(g=>{
   const lbl=g.date===tmr?'Amanhã':`${up1(SEM[parse(g.date).getDay()])}, ${fdate(g.date)}`;
   return `<section class="ag-up-sec"><h2 class="limpo-sec-h">${lbl}</h2>${evList(g.items,'',{clean:true})}</section>`;
  }).join('')}</div>`:'';

  const selDate=parse(sel),isDesk=matchMedia('(min-width:1100px)').matches;
  const selLbl=sel===tmr?`Amanhã, ${fdate(sel)}`:sel===addDays(t,-1)?`Ontem, ${fdate(sel)}`:`${up1(SEM[selDate.getDay()])}, ${fdate(sel)}`;
  const selHead=sel===t?'':`<h2 class="limpo-sec-h ag-day-h">${selLbl}</h2>`;

  return `<div class="wrap limpo-tela limpo-agenda">
   <header class="ag-head">
    <div class="ag-head-top">
     <h1>Agenda</h1>
     <div class="ag-head-acts">
      ${sel!==t?'<button type="button" class="hj-act" data-act="caltoday">Hoje</button>':''}
      <button type="button" class="limpo-act-btn dk" data-act="new" data-mod="events" data-d="${sel}">${ic('plus')}Compromisso</button>
     </div>
    </div>
   </header>
   <div class="ag-grid">
    <nav class="ag-wk" aria-label="Semana">${week.map((c,i)=>`<button type="button" class="day ag-wday${c===t?' today':''}${c===sel?' sel':''}" data-act="sel" data-d="${c}" aria-label="${up1(SEM[i])}, ${fdate(c)}"${c===sel?' aria-current="date"':''}><span class="ag-wd">${wds[i]}</span><span class="ag-wn">${parse(c).getDate()}</span><span class="ag-wdot${hasAny(c)?' on':''}" aria-hidden="true"></span></button>`).join('')}</nav>
    <details class="ag-mes"${ym(sel)!==m||isDesk?' open':''}>
     <summary class="ag-mes-tog"><span>${up1(MES[mo-1])} de ${y}</span>${ic('down')}</summary>
     <section class="calcard ag-cal-box" aria-label="Calendário do mês">
      <div class="ag-cal-nav">
       <div class="monthnav">
        <button type="button" class="fn-ic-btn sm" data-act="cal" data-n="-1" aria-label="Mês anterior">${ic('left')}</button>
        <b>${up1(MES[mo-1])} ${y}</b>
        <button type="button" class="fn-ic-btn sm" data-act="cal" data-n="1" aria-label="Próximo mês">${ic('right')}</button>
       </div>
       <button type="button" class="hj-act" data-act="caltoday">Hoje</button>
      </div>
      <div class="cal">${wds.map(w=>`<div class="wd">${w}</div>`).join('')}
      ${cells.map(c=>{const ne=S.events.filter(e=>e.date===c).length,ng=G.ev.filter(e=>e.date===c).length+G.pend.filter(e=>e.date===c).length,nt=S.tasks.filter(x=>x.due===c&&!x.done).length;return `<button type="button" class="day${ym(c)!==m?' out':''}${c===t?' today':''}${c===sel?' sel':''}" data-act="sel" data-d="${c}" aria-label="${fdate(c)}"${c===sel?' aria-current="date"':''}><span class="num">${parse(c).getDate()}</span><span class="dots">${'<i></i>'.repeat(Math.min(ne,4))}${'<i class="gg"></i>'.repeat(Math.min(ng,4))}${'<i class="tk"></i>'.repeat(Math.min(nt,3))}${bdays[c]&&ym(c)===m?'<i class="bl"></i>':''}</span></button>`}).join('')}</div>
      <div class="legend"><span><i class="lg-ev"></i>compromisso</span>${G.st==='ok'||G.st==='stale'?'<span><i class="lg-gg"></i>Google Agenda</span>':''}<span><i class="lg-tk"></i>tarefa</span><span><i class="lg-bl"></i>conta</span></div>
     </section>
    </details>
    <div class="tpanel ag-body">
     ${gBar()}
     <section class="daypanel" aria-label="Dia selecionado">
      ${selHead}
      ${evList(evs,sel===t?'Nada marcado para hoje.':'Dia livre.',{showNow:sel===t,clean:true})}
      ${tks.length?`<h3 class="limpo-sec-h">Tarefas</h3><div class="limpo-list">${tks.map(x=>taskRow(x,{hideToday:sel===t})).join('')}</div>`:''}
      ${bl.length?`<h3 class="limpo-sec-h">Contas</h3><div class="limpo-list">${bl.map(b=>billRow(b,ym(sel))).join('')}</div>`:''}
      <button type="button" class="ag-add" data-act="new" data-mod="events" data-d="${sel}">${ic('plus')}Marcar neste dia</button>
     </section>
     ${upHtml}
    </div>
   </div>
  </div>`;
 };

 V.tarefas=()=>{
  const f=ui.tf,t=today();
  let list=S.tasks.filter(x=>f==='done'?x.done:f==='hoje'?!x.done&&x.due&&x.due<=t:!x.done);
  list.sort((a,b)=>(a.due||'9999').localeCompare(b.due||'9999')||a.prio-b.prio);
  const groups=f==='done'
   ?[['Feitas',list]]
   :[['Atrasadas',list.filter(x=>x.due&&x.due<t)],['Hoje',list.filter(x=>x.due===t)],['Próximos dias',list.filter(x=>x.due>t)],['Sem data',list.filter(x=>!x.due)]];
  const pend=S.tasks.filter(x=>!x.done).length,dn=S.tasks.length-pend;
  let tkSt=0;
  const body=groups.filter(g=>g[1].length).map(([n,l])=>`<section class="tk-grp-sec"><h3 class="limpo-sec-h${n==='Atrasadas'?' late':''}">${n}</h3><div class="limpo-list">${l.map(x=>taskRow(x,{hideToday:n==='Hoje',st:tkSt<8?tkSt++:-1})).join('')}</div></section>`).join('');
  const emptyTk=f==='done'?'Nenhuma tarefa concluída ainda.':f==='hoje'?'Tudo tranquilo para hoje.':'Nada pendente por aqui.';
  return `<div class="wrap limpo-tela limpo-tarefas">
   <header class="limpo-head">
    <h1>Tarefas</h1>
    <p class="limpo-sub">${pend} ${pl(pend,'pendente')} · ${dn} ${pl(dn,'feita')}</p>
   </header>
   <div class="tk-filters" role="group" aria-label="Filtro">${[['pend','Pendentes'],['hoje','Para hoje'],['done','Feitas']].map(([k,l])=>`<button type="button" class="limpo-pill" data-act="tf" data-f="${k}" aria-pressed="${f===k}">${l}</button>`).join('')}</div>
   <div class="tpanel tk-panel">
    <div class="tk-qa-box">
     <form class="qa tk-qa" data-form="quicktask"><input type="text" id="qt-main" placeholder="Nova tarefa" aria-label="Nova tarefa"><button type="submit" class="tk-qa-btn" aria-label="Adicionar tarefa">${ic('plus')}</button></form>
    </div>
    <p class="meta qt-hint" data-qthint="qt-main" aria-live="polite" hidden></p>
    ${body||`<p class="limpo-empty limpo-empty-lg">${emptyTk}</p>`}
    ${f==='done'&&list.length?'<button type="button" class="limpo-text-btn danger mt-3" data-act="cleardone">Apagar concluídas</button>':''}
    <p class="meta swipe-hint"${matchMedia('(pointer:coarse),(hover:none)').matches?'':' hidden'}>Deslize uma tarefa para a direita para concluir ou para a esquerda para excluir.</p>
   </div>
  </div>`;
 };

 V.notas=()=>{
  const G=ngSorted(),cnt=id=>S.notes.filter(n=>id==='none'?!ngOf(n):n.grp===id).length,none=G.length?cnt('none'):0;
  if((ui.ng!=='all'&&ui.ng!=='none'&&!S.ngroups.some(g=>g.id===ui.ng))||(ui.ng==='none'&&!none))ui.ng='all';
  const q=norm(ui.q),g=S.ngroups.find(x=>x.id===ui.ng)||null,inG=n=>ui.ng==='all'||(ui.ng==='none'?!ngOf(n):n.grp===ui.ng);
  const list=S.notes.filter(n=>inG(n)&&(!q||norm(n.title+' '+n.body).includes(q))).sort((a,b)=>(b.pinned?1:0)-(a.pinned?1:0)||b.updated-a.updated);
  const cur=S.notes.find(n=>n.id===ui.note),cg=ngOf(cur);
  const chip=(id,label,n,c)=>`<button type="button" class="chip" data-act="ng" data-id="${id}" aria-pressed="${ui.ng===id}">${c?gdot(c):''}${label} <span class="n">${n}</span></button>`;
  const chips=`<div class="ngroups" role="group" aria-label="Grupos de notas">${chip('all','Todas',S.notes.length)}${G.map(x=>chip(x.id,esc(x.name),cnt(x.id),x.color)).join('')}${none?chip('none','Sem grupo',none):''}<button type="button" class="chip add" data-act="ngnew">${ic('plus')}Grupo</button></div>`;
  const head=g?`<div class="nghead">${gdot(g.color)}<b>${esc(g.name)}</b><button type="button" class="hj-act" data-act="ngedit" data-id="${g.id}">Editar grupo</button></div>`:'';
  const item=n=>{
   const x=ui.ng==='all'?ngOf(n):null;
   const prev=n.body.trim().replace(/\s+/g,' ').slice(0,160);
   const dt=fmtShortDate(n.updated);
   return `<button type="button" class="nitem" data-act="opennote" data-id="${n.id}" aria-current="${n.id===ui.note}"><span class="ttl">${n.pinned?`<span class="nt-pin-mark" aria-hidden="true">${icExtra('pin')}</span>`:''}${esc(n.title||'Sem título')}</span><span class="nt-prev fl">${esc(prev||'Sem texto')}</span><span class="nt-meta">${x?gdot(x.color)+esc(x.name)+' · ':''}${dt}</span></button>`;
  };
  const nada=q?'<p class="limpo-empty limpo-empty-lg">Nenhuma nota encontrada.</p>':g?`<div class="nt-empty-msg"><p class="limpo-empty">Nenhuma nota em ${esc(g.name)} ainda.</p><button type="button" class="hj-act" data-act="newnote">${ic('plus')}Nota neste grupo</button></div>`:'<p class="limpo-empty limpo-empty-lg">Um lugar calmo para suas ideias.</p>';
  const sel=cur?`<span class="gsel">${gdot(cg?cg.color:'ink3')}<select id="ngsel" aria-label="Grupo da nota"><option value="">Sem grupo</option>${G.map(x=>`<option value="${x.id}"${cur.grp===x.id?' selected':''}>${esc(x.name)}</option>`).join('')}<option value="__new">+ Novo grupo…</option></select></span>`:'';
  return `<div class="wrap limpo-tela limpo-notas">
   <header class="ph limpo-ph">
    <div><h1>Notas</h1><p class="sub">${S.notes.length} ${pl(S.notes.length,'nota')}${G.length?` · ${G.length} ${pl(G.length,'grupo')}`:''}</p></div>
    <div class="act"><button type="button" class="limpo-act-btn dk" data-act="newnote">${ic('plus')}Nota</button></div>
   </header>
   <div class="notes${cur?' open':''}">
    <div class="nlist">
     <div class="nt-search">${ic('search')}<input type="search" id="nq" placeholder="Buscar nas notas" value="${esc(ui.q)}" aria-label="Buscar nas notas"></div>
     <div id="nres" class="part">${chips}${head}${list.length?`<div class="limpo-list nt-items">${list.map(item).join('')}</div>`:nada}</div>
    </div>
    <section class="editor nt-editor">${cur?`<div class="etools">
      <button type="button" class="nt-ic-btn back" data-act="closenote" aria-label="Voltar para notas">${ic('left')}</button>
      <span class="nt-saved">Salvo</span>
      <button type="button" class="nt-ic-btn${cur.pinned?' on':''}" data-act="pin" aria-label="${cur.pinned?'Desafixar':'Fixar no Hoje'}" title="${cur.pinned?'Desafixar':'Fixar no Hoje'}">${icExtra('pin')}</button>
      <button type="button" class="nt-ic-btn" data-act="copynote" aria-label="Copiar nota" title="Copiar">${icExtra('copy')}</button>
      <button type="button" class="nt-ic-btn danger" data-act="delnote" aria-label="Excluir nota" title="Excluir">${ic('trash')}</button>
     </div>
     <div class="nt-ed-meta">${sel}<span class="nt-ed-sep" aria-hidden="true">·</span><span class="nt-ed-date">${fmtShortDate(cur.updated)}</span></div>
     <input class="title" type="text" id="ntitle" value="${esc(cur.title)}" placeholder="Título" aria-label="Título da nota">
     <textarea id="nbody" placeholder="Escreva aqui..." aria-label="Texto da nota">${esc(cur.body)}</textarea>`
     :`<div class="nt-empty-ed"><p class="limpo-empty">Escolha uma nota ou comece uma nova.</p><button type="button" class="hj-act nt-empty-btn" data-act="newnote">${ic('plus')}Nova nota</button></div>`}</section>
   </div>
  </div>`;
 };

 V.financas=()=>{
  const m=ui.fin,[y,mo]=m.split('-').map(Number),s=sums(m),txs=monthTx(m).sort((a,b)=>b.date.localeCompare(a.date));
  const cat={};txs.filter(x=>x.type==='out'&&x.cat!==TRANSF).forEach(x=>cat[x.cat]=(cat[x.cat]||0)+ +x.amount);
  const cats=Object.entries(cat).sort((a,b)=>b[1]-a[1]),max=cats[0]?.[1]||1;
  const pend=pendBills(m),pendSum=pend.reduce((a,b)=>a+ +b.amount,0);
  const livre=s.b-pendSum;
  const shown=ui.txAll?txs:txs.slice(0,12);
  const t=today();
  const byDay=[];
  for(const x of shown){
   let g=byDay[byDay.length-1];
   if(!g||g.date!==x.date)byDay.push(g={date:x.date,items:[]});
   g.items.push(x);
  }
  const dayLbl=iso=>{const r=rel(iso);return r==='hoje'?'Hoje':r==='ontem'?'Ontem':fdate(iso)};
  const totBar=Math.max(s.i,s.o+pendSum,1);
  const pOut=HIDE?0:Math.min(100,s.o/totBar*100);
  const pPend=HIDE?0:Math.min(100-pOut,pendSum/totBar*100);
  const pFree=HIDE?0:livre>0?Math.max(0,100-pOut-pPend):0;
  const curY=parse(t).getFullYear();

  let txSt=0;
  return `<div class="wrap limpo-tela limpo-financas${HIDE?' is-hidden':''}">
   <header class="fn-top">
    <h1>Finanças</h1>
    <div class="fn-top-acts">
     <button type="button" class="fn-ic-btn" data-act="hidev" aria-pressed="${HIDE}" aria-label="${HIDE?'Mostrar valores':'Ocultar valores'}" title="${HIDE?'Mostrar valores':'Ocultar valores'}">${ic(HIDE?'eyeoff':'eye')}</button>
     <button type="button" class="fn-ic-btn" data-act="import" aria-label="Importar extrato" title="Importar extrato">${ic('imp')}</button>
     <button type="button" class="limpo-act-btn dk" data-act="new" data-mod="tx">${ic('plus')}Lançamento</button>
    </div>
   </header>
   <div class="tpanel fn-panel">
    <section class="fn-hero" aria-label="Resumo do mês">
     <div class="fn-mnav">
      <button type="button" class="fn-ic-btn sm" data-act="fin" data-n="-1" aria-label="Mês anterior">${ic('left')}</button>
      <span class="fn-mname">${up1(MES[mo-1])}${y!==curY?' '+y:''}</span>
      <button type="button" class="fn-ic-btn sm" data-act="fin" data-n="1" aria-label="Próximo mês">${ic('right')}</button>
     </div>
     <div class="fn-big${!HIDE&&livre<0?' neg':''}${HIDE?' is-hidden':''}">${brl(livre)}</div>
     <p class="fn-big-sub">livres depois das contas${HIDE?' · valores ocultos':''}</p>
     <div class="fn-bar${HIDE?' is-hidden':''}" aria-hidden="true"><span class="fn-b-out" style="width:${pOut.toFixed(1)}%"></span><span class="fn-b-pend" style="width:${pPend.toFixed(1)}%"></span><span class="fn-b-free" style="width:${pFree.toFixed(1)}%"></span></div>
     <div class="fn-tri">
      <div class="fn-stat"><span class="fn-k">Entrou</span><span class="fn-v">${brl(s.i)}</span></div>
      <div class="fn-stat"><span class="fn-k">Gastos</span><span class="fn-v">${brl(s.o)}</span></div>
      <div class="fn-stat"><span class="fn-k">Contas</span><span class="fn-v">${brl(pendSum)}</span></div>
     </div>
    </section>
    <div class="fn-layout">
     <div class="fn-col-main">
      <section class="fn-sec" aria-label="Lançamentos">
       <div class="hj-sec-h"><h2>Últimos lançamentos</h2>${txs.length?`<span class="hj-sec-cnt">${txs.length}</span>`:''}</div>
       ${byDay.length?byDay.map(g=>`<div class="fn-day"><h3 class="fn-day-h">${dayLbl(g.date)}</h3><div class="limpo-list">${g.items.map(x=>txRow(x,{grouped:true,st:txSt<8?txSt++:-1})).join('')}</div></div>`).join(''):'<p class="limpo-empty limpo-empty-lg">Nenhum lançamento neste mês.</p>'}
       ${txs.length>shown.length?`<button type="button" class="limpo-text-btn" data-act="txall">Ver tudo (${txs.length})</button>`:''}
       ${txs.some(x=>x.cat===TRANSF)?'<p class="meta fn-note">Transferências (fatura, aplicações, entre contas suas) não entram como gasto nem receita.</p>':''}
      </section>
     </div>
     <div class="fn-col-side">
      <section class="fn-sec" aria-label="Contas a pagar">
       <div class="hj-sec-h"><h2>Contas a pagar</h2><button type="button" class="hj-act" data-act="new" data-mod="bills">${ic('plus')}Conta</button></div>
       ${S.bills.length?`<div class="limpo-list">${S.bills.slice().sort((a,b)=>a.day-b.day).map(b=>billRow(b,m)).join('')}</div><p class="meta fn-note">Marcar como paga lança o gasto no mês.</p>`:'<p class="limpo-empty">Nenhuma conta fixa cadastrada.</p>'}
      </section>
      ${cats.length?`<section class="fn-sec" aria-label="Para onde foi o dinheiro"><div class="hj-sec-h"><h2>Para onde foi</h2></div><div class="bars fn-bars">${cats.map(([c,v])=>`<div class="bar"><span class="fn-cat-nm">${esc(c)}</span><span class="fn-cat-tr"><i style="width:${HIDE?0:(v/max*100).toFixed(1)}%"></i></span><span class="money">${brl(v)}</span></div>`).join('')}</div></section>`:''}
      ${bankCard()}
      ${cardBillsSec()}
      ${invSec()}
     </div>
    </div>
   </div>
  </div>`;
 };
}
