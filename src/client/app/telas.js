// Minha Vida · telas. Gerado a partir do app de arquivo único; veja docs/ARQUITETURA.md.
import { addDays, brl, daysTo, esc, fdate, HIDE, MES, norm, parse, pl, rel, SEM, today, TRANSF, ym, ymd } from './base.js';
import { empty, gdot, ic, ngOf, ngSorted, S, ui } from './identidade.js';
import { allEv, G, gBar, gWatch } from './google.js';
import { B } from './banco.js';
import { bankCard, cardBillsSec, invSec } from './investimentos.js';
import { billDue, billRow, byTime, evList, exBanner, heroPic, monthTx, nowHM, pendBills, ph, ring, sec, sums, taskRow, txRow } from './ajudantes.js';
import { hToday } from './habitos.js';
import { sToday } from './estudos-pagina.js';
import { zTodayCard } from './zzz.js';
import { hmTodayCard } from './hermes.js';

/* ---------- views ---------- */
export const V={};
/* (vai para __init_telas) */
/* (vai para __init_telas) */
/* (vai para __init_telas) */
/* (vai para __init_telas) */
/* (vai para __init_telas) */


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
  const mood=late.length?'worried':tks.length&&!open.length?'proud':(h>=22||h<5)?'sleepy':'happy';
  const greet=h<5?'Boa noite':h<12?'Bom dia':h<18?'Boa tarde':'Boa noite';
  let say;
  if(late.length)say=`${late.length} ${pl(late.length,'tarefa atrasada','tarefas atrasadas')}. Que tal resolver uma agora?`;
  else if(tks.length&&!open.length)say='Tudo feito por hoje. Brilhou!';
  else if(evs.length||open.length)say=[evs.length?`${evs.length} ${pl(evs.length,'compromisso')}`:'',open.length?`${open.length} ${pl(open.length,'tarefa')}`:''].filter(Boolean).join(' e ')+' hoje.'+(up?` Próximo: ${up.title} às ${up.time}.`:'');
  else say='Dia livre. Bom para adiantar algo ou descansar.';
  const bank=B.acc.filter(a=>a.tipo==='conta'&&a.saldo!=null).reduce((a,b)=>a+b.saldo,0);
  const nowAct=up?(up.g&&!up.pend&&!up.ok?`data-act="gview" data-id="${esc(up.id)}"`:up.pend||up.ok?'':`data-act="edit" data-mod="events" data-id="${esc(up.id)}"`):'',nowTag=nowAct?'button type="button"':'div';
  const nowUp=up?`<${nowTag} class="h-now-item" ${nowAct}><span class="t now">${esc(up.time)}</span><span class="h-now-txt grow"><span class="h-now-k">Próximo</span><span class="ttl">${esc(up.title)}${up.g?'<span class="gtag">Google</span>':''}</span></span></${nowAct?'button':'div'}>`:'';
  const nowLate=late.length?`<a class="h-now-item late" href="#tarefas" data-act="tlate"><span class="chip late">${late.length} ${pl(late.length,'atrasada')}</span><span class="h-now-txt grow"><span class="h-now-k">Em atraso</span><span class="ttl">${esc(late[0].title)}${late.length>1?` e +${late.length-1}`:''}</span></span></a>`:'';
  const nowBlock=(nowUp||nowLate)?`<section class="card h-now" style="--c:var(--${up?'azure':'crimson'})" aria-label="Agora e próximo"><div class="h-now-list">${nowUp}${nowLate}</div></section>`:'';
  return `<div class="wrap hoje-wrap">${exBanner()}
  <section class="hero"><div class="hm">${heroPic(mood)}</div><div><p class="hi">${greet}</p><h1>${SEM[d.getDay()][0].toUpperCase()+SEM[d.getDay()].slice(1)}, ${d.getDate()} de ${MES[d.getMonth()]}</h1><p class="say">${esc(say)}</p></div>${ring(doneN,tks.length)}</section>
  ${nowBlock}
  <div class="dgrid${pin?' pin':''}${S.decks.length?' es':''}">
   ${hmTodayCard()}
   ${sec('Agenda de hoje',`<button class="btn sm" data-act="new" data-mod="events">${ic('plus')}Compromisso</button>`,`${G.st==='ask'?gBar():''}${evList(evs,'Nada marcado para hoje.')}${next.length?`<h3>Próximos dias</h3>${next.map(e=>`<div class="row"><span class="chip">${rel(e.date)}${e.time?' · '+e.time:''}</span><button class="link grow" ${e.g&&!e.pend&&!e.ok?`data-act="gview" data-id="${esc(e.id)}"`:e.pend||e.ok?'':`data-act="edit" data-mod="events" data-id="${e.id}"`}><span class="ttl">${esc(e.title)}</span>${e.g?'<span class="gtag">Google</span>':''}</button></div>`).join('')}`:''}`,'azure','h-ag')}
   ${sec('Hábitos',`<a class="btn sm" href="#habitos">Ver todos</a>`,hToday(true),'cyan','h-hb','hb')}
   ${sec('Tarefas de hoje',open.length?`<span class="cnt">${open.length}</span>`:'',`${tks.length?tks.map(taskRow).join(''):empty('Nada pendente para hoje.','proud')}<form class="qa" data-form="quicktask"><input type="text" id="qt-hoje" placeholder="Nova tarefa" aria-label="Nova tarefa para hoje"><button class="btn icon" aria-label="Adicionar tarefa">${ic('plus')}</button></form><p class="meta qt-hint" data-qthint="qt-hoje" aria-live="polite" hidden></p>`,'crimson','h-tk')}
   ${sec(`Dinheiro em ${MES[d.getMonth()]}`,`<a class="btn sm" href="#financas">Abrir</a>`,`<div class="figs"><div class="fig"><div class="k">Saldo do mês</div><div class="v ${s.b<0?'neg':'in'}">${brl(s.b)}</div></div><div class="fig"><div class="k">${B.acc.length?'Nas suas contas':'Gastos'}</div><div class="v">${brl(B.acc.length?bank:s.o)}</div></div></div>${bills.length?`<h3>Contas a vencer</h3>${bills.map(b=>billRow(b,m)).join('')}`:'<p class="meta mt-2">Nenhuma conta nos próximos 7 dias.</p>'}`,'gold','h-dn','dn')}
   ${S.decks.length?sec('Estudos',`<a class="btn sm" href="#estudos">Abrir</a>`,sToday(),'mint','h-es','es'):''}
   ${pin?sec('Nota fixada','',`<button class="link pin-note" data-act="opennote" data-id="${pin.id}"><span class="ttl">${esc(pin.title||'Sem título')}</span><div class="meta pre-line mt-1">${esc(pin.body.slice(0,220))}</div></button>`,'lav','h-nt','nt'):''}
   ${zTodayCard()}
  </div></div>`;
 };
 V.agenda=()=>{
  const [y,mo]=ui.cal.split('-').map(Number),first=new Date(y,mo-1,1),start=addDays(ymd(first),-first.getDay());
  const daysInMonth=new Date(y,mo,0).getDate(),nCells=Math.ceil((first.getDay()+daysInMonth)/7)*7;
  const cells=Array.from({length:nCells},(_,i)=>addDays(start,i));
  const m=ui.cal,bdays={};S.bills.forEach(b=>{bdays[billDue(b,m)]=1});
  gWatch();
  const sel=ui.sel,evs=allEv().filter(e=>e.date===sel).sort(byTime),tks=S.tasks.filter(x=>x.due===sel),bl=S.bills.filter(b=>billDue(b,ym(sel))===sel);
  return `<div class="wrap">${ph('Agenda','',`<div class="monthnav"><button class="btn sm icon" data-act="cal" data-n="-1" aria-label="Mês anterior">${ic('left')}</button><b>${MES[mo-1]} ${y}</b><button class="btn sm icon" data-act="cal" data-n="1" aria-label="Próximo mês">${ic('right')}</button></div><button class="btn sm" data-act="caltoday">Hoje</button><button class="btn pri dk" data-act="new" data-mod="events" data-d="${sel}">${ic('plus')}Compromisso</button>`)}
  ${gBar()}<div class="cols eq tpanel"><section class="card calcard" style="--c:var(--azure)"><div class="cal">${['D','S','T','Q','Q','S','S'].map(w=>`<div class="wd">${w}</div>`).join('')}
  ${cells.map(c=>{const ne=S.events.filter(e=>e.date===c).length,ng=G.ev.filter(e=>e.date===c).length+G.pend.filter(e=>e.date===c).length,nt=S.tasks.filter(x=>x.due===c&&!x.done).length;return `<button class="day${ym(c)!==m?' out':''}${c===today()?' today':''}${c===sel?' sel':''}" data-act="sel" data-d="${c}" aria-label="${fdate(c)}" ${c===sel?'aria-current="date"':''}><span class="num">${parse(c).getDate()}</span><span class="dots">${'<i></i>'.repeat(Math.min(ne,4))}${'<i class="gg"></i>'.repeat(Math.min(ng,4))}${'<i class="tk"></i>'.repeat(Math.min(nt,3))}${bdays[c]&&ym(c)===m?'<i class="bl"></i>':''}</span></button>`}).join('')}</div>
  <div class="legend"><span><i class="lg-ev"></i>compromisso</span>${G.st==='ok'||G.st==='stale'?'<span><i class="lg-gg"></i>Google Agenda</span>':''}<span><i class="lg-tk"></i>tarefa</span><span><i class="lg-bl"></i>conta</span></div></section>
  ${sec(sel===today()?'Hoje':SEM[parse(sel).getDay()][0].toUpperCase()+SEM[parse(sel).getDay()].slice(1)+', '+fdate(sel),'',`${evList(evs)}${tks.length?`<h3>Tarefas</h3>${tks.map(taskRow).join('')}`:''}${bl.length?`<h3>Contas</h3>${bl.map(b=>billRow(b,ym(sel))).join('')}`:''}<button class="btn mt-3 full" data-act="new" data-mod="events" data-d="${sel}">${ic('plus')}Marcar neste dia</button>`,'azure','daypanel')}</div></div>`;
 };
 V.tarefas=()=>{
  const f=ui.tf,t=today();
  let list=S.tasks.filter(x=>f==='done'?x.done:f==='hoje'?!x.done&&x.due&&x.due<=t:!x.done);
  list.sort((a,b)=>(a.due||'9999').localeCompare(b.due||'9999')||a.prio-b.prio);
  const groups=f==='done'?[['Concluídas',list]]:[['Atrasadas',list.filter(x=>x.due&&x.due<t)],['Hoje',list.filter(x=>x.due===t)],['Próximas',list.filter(x=>x.due>t)],['Sem prazo',list.filter(x=>!x.due)]];
  const pend=S.tasks.filter(x=>!x.done).length,dn=S.tasks.length-pend;
  return `<div class="wrap">${ph('Tarefas',`${pend} ${pl(pend,'pendente')} · ${dn} ${pl(dn,'concluída')}`,`<div class="seg" role="group" aria-label="Filtro">${[['pend','Pendentes'],['hoje','Para hoje'],['done','Concluídas']].map(([k,l])=>`<button data-act="tf" data-f="${k}" aria-pressed="${f===k}">${f===k?'<span class="seg-pill"></span>':''}<span>${l}</span></button>`).join('')}</div>`)}
  <section class="card tpanel" style="--c:var(--crimson)"><form class="qa qa-top" data-form="quicktask"><input type="text" id="qt-main" placeholder="Nova tarefa" aria-label="Nova tarefa"><button class="btn pri">Adicionar</button></form><p class="meta qt-hint" data-qthint="qt-main" aria-live="polite" hidden></p>
  ${groups.filter(g=>g[1].length).map(([n,l])=>`<h3 class="${n==='Atrasadas'?'late':''}">${n} · ${l.length}</h3>${l.map(taskRow).join('')}`).join('')||empty(f==='done'?'Nenhuma tarefa concluída ainda.':'Nada pendente. Aproveite o céu limpo.','proud')}
  ${f==='done'&&list.length?'<button class="btn sm danger mt-3" data-act="cleardone">Apagar concluídas</button>':''}
  <p class="meta hint-pad mo swipe-hint"${matchMedia('(pointer:coarse),(hover:none)').matches?'':' hidden'}>No celular, deslize uma tarefa para a direita para concluir e para a esquerda para excluir.</p></section></div>`;
 };
 V.notas=()=>{
  const G=ngSorted(),cnt=id=>S.notes.filter(n=>id==='none'?!ngOf(n):n.grp===id).length,none=G.length?cnt('none'):0;
  if((ui.ng!=='all'&&ui.ng!=='none'&&!S.ngroups.some(g=>g.id===ui.ng))||(ui.ng==='none'&&!none))ui.ng='all';
  const q=norm(ui.q),g=S.ngroups.find(x=>x.id===ui.ng)||null,inG=n=>ui.ng==='all'||(ui.ng==='none'?!ngOf(n):n.grp===ui.ng);
  const list=S.notes.filter(n=>inG(n)&&(!q||norm(n.title+' '+n.body).includes(q))).sort((a,b)=>(b.pinned?1:0)-(a.pinned?1:0)||b.updated-a.updated);
  const cur=S.notes.find(n=>n.id===ui.note),cg=ngOf(cur);
  const chip=(id,label,n,c)=>`<button type="button" class="chip" data-act="ng" data-id="${id}" aria-pressed="${ui.ng===id}">${c?gdot(c):''}${label} <span class="n">${n}</span></button>`;
  const chips=`<div class="ngroups" role="group" aria-label="Grupos de notas">${chip('all','Todas',S.notes.length)}${G.map(x=>chip(x.id,esc(x.name),cnt(x.id),x.color)).join('')}${none?chip('none','Sem grupo',none):''}<button type="button" class="chip add" data-act="ngnew">${ic('plus')}Grupo</button></div>`;
  const head=g?`<div class="nghead">${gdot(g.color)}<b>${esc(g.name)}</b><button type="button" class="btn sm" data-act="ngedit" data-id="${g.id}">Editar grupo</button></div>`:'';
  const item=n=>{const x=ui.ng==='all'?ngOf(n):null;return `<button class="nitem" data-act="opennote" data-id="${n.id}" aria-current="${n.id===ui.note}"><span class="ttl">${n.pinned?'★ ':''}${esc(n.title||'Sem título')}</span><span class="meta">${x?gdot(x.color)+esc(x.name)+' · ':''}<span class="fl">${esc(n.body.split('\n')[0]||'Vazia')}</span></span></button>`};
  const nada=q?empty('Nenhuma nota encontrada.','sleepy'):g?empty(`Nenhuma nota em ${esc(g.name)} ainda.`,'sleepy')+`<button type="button" class="btn sm" data-act="newnote">${ic('plus')}Nota neste grupo</button>`:empty('Nenhuma nota ainda.','sleepy');
  const sel=cur?`<span class="gsel">${gdot(cg?cg.color:'ink3')}<select id="ngsel" aria-label="Grupo da nota"><option value="">Sem grupo</option>${G.map(x=>`<option value="${x.id}"${cur.grp===x.id?' selected':''}>${esc(x.name)}</option>`).join('')}<option value="__new">+ Novo grupo…</option></select></span>`:'';
  return `<div class="wrap">${ph('Notas',`${S.notes.length} ${pl(S.notes.length,'nota')}${G.length?` · ${G.length} ${pl(G.length,'grupo')}`:''} · salvam sozinhas enquanto você escreve`,`<button class="btn pri dk" data-act="newnote">${ic('plus')}Nota</button>`)}
  <div class="notes ${cur?'open':''}"><div class="nlist"><input type="search" id="nq" placeholder="Buscar nas notas" value="${esc(ui.q)}" aria-label="Buscar nas notas"><div id="nres" class="part">${chips}${head}
  ${list.map(item).join('')||nada}</div></div>
  <section class="card editor" style="--c:var(--lav)">${cur?`<div class="etools"><button class="btn sm back" data-act="closenote">${ic('left')}Notas</button>${sel}<button class="btn sm" data-act="pin">${cur.pinned?'Desafixar':'<span>Fixar<span class="dk"> no Hoje</span></span>'}</button><button class="btn sm" data-act="copynote">Copiar</button><button class="btn sm danger ml-a" data-act="delnote">Excluir</button></div>
  <input class="title" type="text" id="ntitle" value="${esc(cur.title)}" placeholder="Título" aria-label="Título da nota"><textarea id="nbody" placeholder="Escreva aqui..." aria-label="Texto da nota">${esc(cur.body)}</textarea><span class="meta">Editada ${new Date(cur.updated).toLocaleString('pt-BR',{dateStyle:'short',timeStyle:'short'})}</span>`:empty('Escolha uma nota ou crie uma nova.')}</section></div></div>`;
 };
 V.financas=()=>{
  const m=ui.fin,[y,mo]=m.split('-').map(Number),s=sums(m),txs=monthTx(m).sort((a,b)=>b.date.localeCompare(a.date));
  const cat={};txs.filter(x=>x.type==='out'&&x.cat!==TRANSF).forEach(x=>cat[x.cat]=(cat[x.cat]||0)+ +x.amount);
  const cats=Object.entries(cat).sort((a,b)=>b[1]-a[1]),max=cats[0]?.[1]||1;
  const pend=pendBills(m),pendSum=pend.reduce((a,b)=>a+ +b.amount,0);
  const shown=ui.txAll?txs:txs.slice(0,12);
  return `<div class="wrap">${ph('Finanças','',`<div class="monthnav"><button class="btn sm icon" data-act="fin" data-n="-1" aria-label="Mês anterior">${ic('left')}</button><b>${MES[mo-1]} ${y}</b><button class="btn sm icon" data-act="fin" data-n="1" aria-label="Próximo mês">${ic('right')}</button></div><button class="btn sm icon" data-act="hidev" aria-pressed="${HIDE}" aria-label="${HIDE?'Mostrar valores':'Ocultar valores'}" title="${HIDE?'Mostrar valores':'Ocultar valores'}">${ic(HIDE?'eyeoff':'eye')}</button><button class="btn sm dk" data-act="import">${ic('imp')}Importar extrato</button><button class="btn pri dk" data-act="new" data-mod="tx">${ic('plus')}Lançamento</button>`)}
  <div class="fgrid tpanel"><section class="card fspan" style="--c:var(--gold)"><div class="figs">
   <div class="fig"><div class="k">Receitas</div><div class="v in">${brl(s.i)}</div></div><div class="fig"><div class="k">Gastos</div><div class="v">${brl(s.o)}</div></div>
   <div class="fig"><div class="k">Saldo</div><div class="v ${s.b<0?'neg':'in'}">${brl(s.b)}</div></div><div class="fig"><div class="k">Contas a pagar</div><div class="v">${brl(pendSum)}</div></div>
   <div class="fig"><div class="k">Saldo após contas</div><div class="v ${s.b-pendSum<0?'neg':''}">${brl(s.b-pendSum)}</div></div></div></section>
  ${bankCard()}
  ${(()=>{const a=cardBillsSec(),b=invSec();return a&&b?a+b:a||b?`<div class="fspan">${a||b}</div>`:''})()}
  ${sec('Lançamentos',`<span class="cnt">${txs.length}</span>`,`${txs.length?shown.map(txRow).join(''):empty('Nenhum lançamento neste mês.','sleepy')}${txs.length>shown.length?`<button class="btn sm mt-2 mx-pad" data-act="txall">Mostrar todos (${txs.length})</button>`:''}${txs.some(x=>x.cat===TRANSF)?'<p class="meta hint-pad">↔ Transferências (fatura do cartão, aplicações, entre contas suas) não contam como gasto nem receita.</p>':''}`,'gold')}
  <div class="fstack">${sec('Contas fixas',`<button class="btn sm" data-act="new" data-mod="bills">${ic('plus')}Conta</button>`,`${S.bills.length?S.bills.slice().sort((a,b)=>a.day-b.day).map(b=>billRow(b,m)).join(''):empty('Cadastre aluguel, luz, internet e marque quando pagar.')}<p class="meta hint-pad">Marcar como paga lança o gasto no mês.</p>`,'gold')}
  ${sec('Para onde foi o dinheiro','',cats.length?`<div class="bars">${cats.map(([c,v])=>`<div class="bar"><span>${esc(c)}</span><i style="width:${(v/max*100).toFixed(1)}%"></i><span class="money">${brl(v)}</span></div>`).join('')}</div>`:empty('Sem gastos neste mês.','proud'),'gold')}</div></div></div>`;
 };
}
