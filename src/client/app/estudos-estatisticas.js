// Minha Vida · estudos-estatisticas. Gerado a partir do app de arquivo único; veja docs/ARQUITETURA.md.
import { $, addDays, esc, fdate, MES, pl, ym, ymd } from './base.js';
import { mascot, S, sp, ui } from './identidade.js';
import { fdy } from './banco.js';
import { save } from './armazenamento.js';
import { route, sec } from './ajudantes.js';
import { wkStart } from './habitos.js';
import { ddiff, DOPT, dOpt, dstart, fnum, fR, FW, plain, sday, SGR, trunc } from './estudos-fsrs.js';
import { fEval, fOpt, hCount, HMIN, hOk, hPack, hRecalc, hTs, wInfo } from './estudos-historico.js';
import { sBars, sPerDay, sStreak } from './estudos-fila.js';
import { SQ, sRender } from './estudos-sessao.js';
import { render } from './zzz.js';
import { toast } from './dialogos.js';

/* ---------- estatísticas de estudo ---------- */
const SPER=[['7','7 dias'],['30','30 dias'],['90','3 meses'],['365','1 ano'],['0','Tudo']];
const SLR=[['azure','Novos'],['crimson','Aprendendo'],['mint','Revisões']];
function sAgg(from,k,to){
 const o={n:0,t:0,a:[0,0,0,0],nw:0,rv:0,rok:0,ry:0,ryok:0,days:new Map()};
 for(const e of S.revlog){
  if(e.d<from||e.d>=to||(k&&e.k!==k))continue;
  for(const f of ['n','t','nw','rv','rok','ry','ryok'])o[f]+=e[f]||0;(e.a||[]).forEach((v,i)=>{o.a[i]+=v||0});
  const x=o.days.get(e.d)||{n:0,nw:0,rv:0,rok:0};x.n+=e.n||0;x.nw+=e.nw||0;x.rv+=e.rv||0;x.rok+=e.rok||0;o.days.set(e.d,x);
 }
 return o;
}
/* faixas do gráfico: por dia até um mês, por semana até um ano, por mês depois disso */
function sBk(from,to){
 const span=ddiff(from,to)+1,B=[];
 if(span<=31)for(let d=from;d<=to;d=addDays(d,1))B.push({a:d,b:d,l:d===to?'Hoje':fdy(d),u:'d'});
 else if(span<=400)for(let w=wkStart(from);w<=to;w=addDays(w,7)){const b=addDays(w,6);B.push({a:w<from?from:w,b:b>to?to:b,l:'Semana de '+fdy(w<from?from:w),u:'w'})}
 else{let m=ym(from);while(m<=ym(to)){const a=m+'-01',e=ymd(new Date(+m.slice(0,4),+m.slice(5,7),0));B.push({a:a<from?from:a,b:e>to?to:e,l:MES[+m.slice(5,7)-1]+' de '+m.slice(0,4),u:'m'});m=ym(addDays(e,1))}}
 return B;
}
const sPct=v=>v==null?'—':Math.round(v*100)+'%';
const sTime=ms=>{const m=Math.round(ms/6e4);return ms<6e4?'<1 min':m<60?m+' min':Math.floor(m/60)+' h'+(m%60?' '+m%60+' min':'')};
function sStack(rows,lbl,aria){
 const mx=Math.max(1,...rows.map(r=>r.v[0]+r.v[1]+r.v[2]));
 return `<div class="sbars"><span class="sbmax" aria-hidden="true">${mx}</span><div class="sbg stk" role="img" aria-label="${esc(aria)}">${rows.map(r=>{const tot=r.v[0]+r.v[1]+r.v[2];return `<i class="${tot?'':'z'}" data-t="${esc(r.t)}">${r.v.map((x,j)=>x?`<span style="--h:${(x/mx*100).toFixed(2)}%;--c:var(--${SLR[j][0]})"></span>`:'').join('')}</i>`}).join('')}</div><div class="sbx" aria-hidden="true">${lbl.map(l=>`<span>${l}</span>`).join('')}</div><div class="htip" hidden></div></div>`;
}
const stRows=(L,tot)=>`<div class="wdl sans30">${L.map(([l,v,c])=>`<div class="wdr" style="--c:var(--${c||'mint'})"><span class="k">${l}</span><span class="hbar"><i style="width:${tot?(v/tot*100).toFixed(1):0}%"></i></span><b>${v} <span class="of">${tot?Math.round(v/tot*100):0}%</span></b></div>`).join('')}</div>`;
export let SRET=null;
const sRing=(p,l)=>{const C=2*Math.PI*26;return `<div class="ring" role="img" aria-label="${p==null?'Sem respostas':Math.round(p*100)+'% '+l}"><svg viewBox="0 0 64 64" width="72" height="72"><circle cx="32" cy="32" r="26" class="rt"/><circle cx="32" cy="32" r="26" class="rp" stroke-dasharray="${((p||0)*C).toFixed(1)} ${C.toFixed(1)}"/><path d="${sp(32,32,10)}" class="rs${p!=null&&p>=.9?' full':''}"/></svg><span><b>${p==null?'—':Math.round(p*100)+'%'}</b> ${l}</span></div>`};
export function sStats(){
 const per=SPER.some(p=>p[0]===String(ui.ssp))?String(ui.ssp):'30',k=S.decks.some(d=>d.id===ui.ssd)?ui.ssd:'',dk=k?S.decks.find(d=>d.id===k):null;
 const t=sday(),first=S.revlog.reduce((m,e)=>(!k||e.k===k)&&e.d<m?e.d:m,t);
 const from=per==='0'?first:addDays(t,-(+per-1)),span=ddiff(from,t)+1,end=addDays(t,1);
 const A=sAgg(from,k,end),Pv=per==='0'?null:sAgg(addDays(from,-span),k,from);
 const ret=A.rv?A.rok/A.rv:null,pret=Pv&&Pv.rv>=10?Pv.rok/Pv.rv:null,all=A.n?(A.n-A.a[0])/A.n:null;
 const rets=[...new Set((dk?[dk]:S.decks).map(d=>dOpt(d).ret))],goal=rets.length===1?rets[0]:DOPT.ret;
 const sd=[...A.days.values()].filter(x=>x.n).length,pd=sPerDay(),streak=sStreak(pd);
 let best=0,run=0;for(let d=[...pd.keys()].sort()[0]||t;d<=t;d=addDays(d,1)){if(pd.get(d)){run++;best=Math.max(best,run)}else run=0}
 const flt=`<div class="sflt"><div class="seg" role="group" aria-label="Período">${SPER.map(([v,l])=>`<button type="button" data-act="ssp" data-v="${v}" aria-pressed="${per===v}">${l}</button>`).join('')}</div>${S.decks.length>1?`<select id="ssd" aria-label="Baralho"><option value="">Todos os baralhos</option>${S.decks.slice().sort((a,b)=>a.name.localeCompare(b.name,'pt-BR',{sensitivity:'base'})).map(d=>`<option value="${d.id}"${d.id===k?' selected':''}>${esc(d.name)}</option>`).join('')}</select>`:''}</div>`;
 const dlt=pret!=null&&ret!=null?Math.round((ret-pret)*100):null;
 let say;
 if(!A.n)say=per==='0'?'Ainda não há respostas. Estude um pouco e os números aparecem aqui.':'Nenhuma resposta neste período.';
 else if(ret==null)say=`Você respondeu ${A.n} ${pl(A.n,'vez','vezes')} e acertou ${sPct(all)}. A taxa de acertos nas revisões aparece quando os cards começarem a voltar depois de alguns dias.`;
 else{const g=Math.round(goal*100),d=ret-goal;say=`Você lembrou de ${sPct(ret)} dos cards que voltaram para revisão. `+(d>=.04?`Acima da meta de ${g}%: os cards estão fáceis para você. Se quiser estudar menos vezes, diminua os acertos desejados nas opções do baralho.`:d>=-.02?`Dentro da meta de ${g}%. É assim que o app equilibra lembrar bem e revisar pouco.`:d>=-.08?`Um pouco abaixo da meta de ${g}%. É comum no começo; se continuar, vale simplificar os cards que você mais erra.`:`Bem abaixo da meta de ${g}%. Veja os cards mais difíceis aqui embaixo e tente dividi-los ou reescrevê-los.`)}
 const kpi=`<section class="card fspan hsum ssum sst" style="--c:var(--mint)">${sRing(ret??all,ret!=null?'de acertos nas revisões':'de acertos')}
  <div class="figs"><div class="fig"><div class="k">Acertos em tudo</div><div class="v">${sPct(all)}</div></div><div class="fig"><div class="k">Respostas</div><div class="v">${A.n}</div></div><div class="fig"><div class="k">Tempo estudando</div><div class="v">${A.n?sTime(A.t):'—'}</div></div>
  <div class="fig"><div class="k">Por card</div><div class="v">${A.n?Math.round(A.t/A.n/1000)+' s':'—'}</div></div><div class="fig"><div class="k">Cards novos</div><div class="v">${A.nw}</div></div><div class="fig"><div class="k">Dias estudados</div><div class="v">${sd}<span class="of"> de ${span}</span></div></div><div class="fig"><div class="k">Comparado a antes</div><div class="v">${pret==null?'—':`<span class="sdl ${dlt>0?'up':dlt<0?'dn':''}">${dlt>0?'+':''}${dlt} p.p.</span>`}</div></div><div class="fig"><div class="k">Sequência</div><div class="v">${streak}<span class="of"> · recorde ${best}</span></div></div></div>
  <p class="hins">${mascot(ret==null||ret>=goal-.02?'happy':'worried',40)}<span>${esc(say)}</span></p></section>`;
 /* ao longo do tempo */
 const B=sBk(from,t),agg=B.map(b=>{const o={n:0,nw:0,rv:0,rok:0};for(let d=b.a;d<=b.b;d=addDays(d,1)){const x=A.days.get(d);if(x){o.n+=x.n;o.nw+=x.nw;o.rv+=x.rv;o.rok+=x.rok}}return o});
 const pts=B.map((b,i)=>({d:b.a,l:b.l,v:agg[i].rv?agg[i].rok/agg[i].rv:null,n:agg[i].rv,ok:agg[i].rok})).filter(p=>p.v!=null);
 const unit=B[0]&&B[0].u==='d'?'dia':B[0]&&B[0].u==='w'?'semana':'mês';
 SRET=pts.length>1?{pts,goal}:null;
 const line=SRET?`<div class="chart hchart" id="sret" style="--c:var(--mint)"></div><p class="meta small">Cada ponto é ${unit==='semana'?'uma semana':'um '+unit}: a parte das revisões em que você lembrou (não apertou Errei). A linha tracejada é a meta.</p>`:`<p class="meta">${pts.length===1?`Por enquanto só há ${unit==='semana'?'uma semana':'um '+unit} com revisões (${sPct(pts[0].v)}). O gráfico aparece quando houver mais.`:'Aparece quando os cards começarem a voltar para revisão.'}</p>`;
 const lbl=B.length<3?[B.length?(B[B.length-1].u==='d'?'hoje':B[B.length-1].u==='w'?'esta semana':'este mês'):'']:[B[0].u==='m'?MES[+B[0].a.slice(5,7)-1].slice(0,3):fdate(B[0].a),B.length>2?(B[Math.floor(B.length/2)].u==='m'?MES[+B[Math.floor(B.length/2)].a.slice(5,7)-1].slice(0,3):fdate(B[Math.floor(B.length/2)].a)):'',B[B.length-1].u==='d'?'hoje':B[B.length-1].u==='w'?'esta semana':'este mês'];
 const bars=sStack(B.map((b,i)=>{const o=agg[i],lr=Math.max(0,o.n-o.nw-o.rv);return {v:[o.nw,lr,o.rv],t:`${b.l}: ${o.n} ${pl(o.n,'resposta')}${o.n?` (${o.nw} ${pl(o.nw,'novo','novos')}, ${lr} aprendendo, ${o.rv} ${pl(o.rv,'revisão','revisões')}${o.rv?`, ${sPct(o.rok/o.rv)} de acertos`:''})`:''}`}}),lbl,`Respostas por ${unit}`)+`<div class="sleg">${SLR.map(([c,l],j)=>`<span><i style="--k:var(--${c})"></i>${l}<b>${j===0?A.nw:j===1?Math.max(0,A.n-A.nw-A.rv):A.rv}</b></span>`).join('')}</div>`;
 const tot=A.a.reduce((a,b)=>a+b,0);
 const ans=tot?stRows(SGR.map(([l,c],i)=>[l,A.a[i],c]),tot)+`<p class="meta small">Errei em ${sPct(A.a[0]/tot)} das respostas, contando cards novos e em aprendizado. Difícil conta como acerto.</p>`:'<p class="meta">Sem respostas neste período.</p>';
 /* por baralho */
 let decks='';
 if(!k&&S.decks.length>1){
  const L=S.decks.map(d=>{const o=sAgg(from,d.id,end);return {d,o,r:o.rv?o.rok/o.rv:null}}).filter(x=>x.o.n).sort((a,b)=>b.o.n-a.o.n);
  decks=L.length?`<div class="sdkl">${L.map(({d,o,r})=>`<div class="sdkr" style="--c:var(--${d.color||'mint'})"><span class="dkt"><span class="ttl">${esc(d.name)}</span><span class="meta">${o.n} ${pl(o.n,'resposta')} · ${sTime(o.t)}</span></span><span class="hbar"><i style="width:${r==null?0:(r*100).toFixed(1)}%"></i><em style="left:${(dOpt(d).ret*100).toFixed(1)}%" title="meta"></em></span><b>${r==null?'—':sPct(r)}</b></div>`).join('')}</div><p class="meta small">Acertos nas revisões de cada baralho. O risquinho é a meta dele.</p>`:'<p class="meta">Sem respostas neste período.</p>';
 }
 const yg=A.ry?A.ryok/A.ry:null,mt=A.rv-A.ry?(A.rok-A.ryok)/(A.rv-A.ry):null;
 /* situação atual dos cards (não depende do período) */
 const notes=S.cards.filter(n=>!k||n.deck===k),IV=[[1,1,'1 dia'],[2,2,'2 dias'],[3,6,'3 a 6 dias'],[7,13,'1 a 2 semanas'],[14,29,'2 a 4 semanas'],[30,89,'1 a 3 meses'],[90,179,'3 a 6 meses'],[180,364,'6 meses a 1 ano'],[365,1e9,'mais de 1 ano']],iv=IV.map(()=>0),df=Array(10).fill(0);
 let rs=0,rn=0;const hard=[];
 for(const n of notes)for(const c of n.c||[]){
  if(c.susp||!c.st)continue;
  if(c.d)df[Math.min(9,Math.floor((c.d-1)/9*10))]++;
  if(c.st===2){const x=c.ivl||1;iv[IV.findIndex(([a,b])=>x>=a&&x<=b)]++;if(c.s&&c.last){rs+=fR(Math.max(0,ddiff(sday(c.last),t)),c.s);rn++}}
  if((c.lap||0)>0||(c.d||0)>=8.5)hard.push([n,c]);
 }
 const ivt=iv.reduce((a,b)=>a+b,0),dft=df.reduce((a,b)=>a+b,0);
 hard.sort((a,b)=>(b[1].lap||0)-(a[1].lap||0)||(b[1].d||0)-(a[1].d||0));
 const hardH=hard.length?`<div class="clist">${hard.slice(0,8).map(([n,c])=>`<button type="button" class="crow" data-act="cedit" data-id="${n.id}"><span class="cft"><span class="ttl">${esc(trunc(plain(n.t==='r'&&c.o===1?n.b:n.f)))}</span><span class="meta">${esc(trunc(plain(n.t==='r'&&c.o===1?n.f:n.b)))||'&nbsp;'}</span></span><span class="cside"><span class="chip">${c.lap?`esquecido ${c.lap} ${pl(c.lap,'vez','vezes')}`:'sem esquecer'}</span><span class="cst lr">dificuldade ${Math.round((c.d-1)/9*100)}%</span></span></button>`).join('')}</div><p class="meta small">Os que você mais esquece. Reescrever de um jeito mais simples, dividir em dois ou acrescentar um exemplo costuma resolver.</p>`:'<p class="meta">Nenhum card difícil por enquanto.</p>';
 /* horário: vem do histórico de cada resposta */
 const hr=Array.from({length:24},()=>[0,0,0]);let hn=0,h1=null;const deckOfId=new Map(S.cards.map(n=>[n.id,n.deck])),ts0=dstart(from);
 for(const it of S.hist){
  if(!it||typeof it.id!=='string'||it.id[0]==='_')continue;
  if(k&&deckOfId.get(it.id.split('.')[0])!==k)continue;
  const E=(it.h||[]).filter(hOk).sort();let pdd=null;
  for(const e of E){const g=+e[6],ts=hTs(e),dd=sday(ts);if(!g){pdd=null;continue}if(!h1||ts<h1)h1=ts;
   if(ts>=ts0){const x=hr[new Date(ts).getHours()];x[0]++;hn++;if(pdd&&pdd<dd){x[1]++;if(g>1)x[2]++}}pdd=dd}
 }
 let hour;
 if(hn<20)hour=`<p class="meta">${h1?`O app guarda o horário de cada resposta desde ${fdy(ymd(new Date(h1)))}. Com mais algumas respostas, este gráfico mostra em que horas você estuda e quando acerta mais.`:'A partir de agora o app guarda o horário de cada resposta. Com algumas respostas, este gráfico mostra em que horas você estuda e quando acerta mais.'}</p>`;
 else{
  let bw=null;for(let h=0;h<24;h+=3){let n=0,ok=0;for(let j=h;j<h+3;j++){n+=hr[j][1];ok+=hr[j][2]}if(n>=15&&(!bw||ok/n>bw.r))bw={h,r:ok/n,n}}
  hour=sBars(hr.map(x=>x[0]),hr.map((x,h)=>`${h}h: ${x[0]} ${pl(x[0],'resposta')}${x[1]?` · ${sPct(x[2]/x[1])} de acertos em ${x[1]} ${pl(x[1],'revisão','revisões')}`:''}`),['0h','6h','12h','18h','23h'],'Respostas por hora do dia',new Date().getHours())+(bw?`<p class="meta small">Você acerta mais entre ${bw.h}h e ${bw.h+3}h (${sPct(bw.r)} das revisões).</p>`:'<p class="meta small">Toque numa barra para ver os acertos naquela hora.</p>');
 }
 const half=[
  sec(`Respostas por ${unit}`,`<span class="cnt">${A.n}</span>`,bars,'mint'),
  sec('Botões',`<span class="cnt">${tot}</span>`,ans,'mint'),
  sec('Intervalos',`<span class="cnt">${ivt}</span>`,ivt?sBars(iv,IV.map(([a,b,l],i)=>`${l[0].toUpperCase()+l.slice(1)}: ${iv[i]} ${pl(iv[i],'card')} (${Math.round(iv[i]/ivt*100)}%)`),['1 dia','1 a 3 meses','1 ano ou mais'],'Cards em revisão por intervalo',-1)+'<p class="meta small">Em quanto tempo cada card em revisão volta. Toque numa barra para ver a faixa.</p>':'<p class="meta">Nenhum card em revisão ainda.</p>','azure'),
  sec('Dificuldade',`<span class="cnt">${dft}</span>`,dft?sBars(df,df.map((v,i)=>`Dificuldade ${i*10} a ${i*10+10}%: ${v} ${pl(v,'card')}`),['fácil','','difícil'],'Cards por faixa de dificuldade',-1)+'<p class="meta small">Calculada pelo FSRS a cada resposta: sobe com Errei e Difícil, desce com Fácil. Cards mais difíceis voltam mais cedo.</p>':'<p class="meta">Aparece depois das primeiras respostas.</p>','gold'),
  decks?sec('Por baralho','',decks,'mint'):'',
  sec('Jovens e maduros','',`<div class="figs sm"><div class="fig"><div class="k">Cards jovens</div><div class="v">${sPct(yg)}</div></div><div class="fig"><div class="k">Cards maduros</div><div class="v">${sPct(mt)}</div></div><div class="fig"><div class="k">Memória agora</div><div class="v">${rn?sPct(rs/rn):'—'}</div></div></div><p class="meta small">Acertos nas revisões dos cards jovens (voltam em menos de 21 dias) e maduros (21 dias ou mais). Memória agora: a chance média, pelo FSRS, de você lembrar hoje de um card em revisão.</p>`,'mint')].filter(Boolean);
 /* número ímpar de caixas pela metade: a última ocupa a linha toda */
 if(half.length%2)half[half.length-1]=half[half.length-1].replace('<section class="card ','<section class="card fspan ');
 return `${flt}<div class="fgrid hub">${kpi}
 ${sec('Acertos ao longo do tempo',`<span class="cnt">meta ${Math.round(goal*100)}%</span>`,line,'mint','fspan')}
 ${half.join('')}
 ${sec('Horário','',hour,'azure','fspan')}
 ${sec('Cards mais difíceis',`<span class="cnt">${hard.length}</span>`,hardH,'crimson','fspan')}
 ${sOptHTML()}
 </div>`;
}
/* ---------- ajuste do algoritmo (FSRS) ao seu histórico ---------- */
function sOptHTML(){
 const inf=wInfo(),m=hCount(),run=ui.sopt!=null,ep=x=>fnum(x*100)+'%';
 let body;
 if(run)body=`<p class="meta" style="margin:0">Analisando ${m} ${pl(m,'revisão','revisões')}…</p><span class="hbar big sopb"><i id="soptb" style="width:${Math.round(ui.sopt*100)}%"></i></span>`;
 else if(inf)body=`<p style="margin:0">Os intervalos já seguem o seu ritmo: pesos ajustados em ${fdy(ymd(new Date(inf.at)))} com ${inf.n} ${pl(inf.n,'revisão','revisões')}.</p><div class="figs sm"><div class="fig"><div class="k">Erro com o padrão</div><div class="v">${ep(inf.e0)}</div></div><div class="fig"><div class="k">Erro ajustado</div><div class="v" style="color:var(--mint)">${ep(inf.e1)}</div></div><div class="fig"><div class="k">Revisões agora</div><div class="v">${m}</div></div></div>
  <p class="meta small">Erro de previsão: a diferença entre a chance de lembrar que o app calculou e o quanto você acertou de fato. Vale ajustar de novo a cada mês ou depois de muitas revisões novas.</p><div class="btns"><button type="button" class="btn" data-act="soptreset">Voltar ao padrão</button><button type="button" class="btn pri" data-act="sopt"${m<HMIN?' disabled':''}>Ajustar de novo</button></div>`;
 else body=`<p style="margin:0">Hoje o app usa os pesos padrão do FSRS, calculados com as revisões de milhões de pessoas. Com o seu histórico, ele aprende o seu ritmo: quanto você esquece de verdade entre uma revisão e outra, e ajusta os intervalos a isso.</p>
  <div class="sopm"><span class="hbar big"><i style="width:${Math.min(100,m/HMIN*100).toFixed(1)}%"></i></span><span class="meta">${m<HMIN?`${m} de ${HMIN} revisões`:`${m} revisões guardadas`}</span></div>
  <p class="meta small">${m<HMIN?`Faltam ${HMIN-m} ${pl(HMIN-m,'revisão','revisões')}: respostas a cards que voltaram depois de 1 dia ou mais, contadas a partir de quando o app começou a guardar cada resposta.`:'Pronto para ajustar. Com mil revisões ou mais o ajuste fica ainda melhor.'}</p><div class="btns"><button type="button" class="btn pri" data-act="sopt"${m<HMIN?' disabled':''}>Ajustar ao meu histórico</button></div>`;
 return sec('Ajuste ao seu jeito',inf?'<span class="cnt">ajustado</span>':'<span class="cnt">padrão</span>',`<div class="sopt">${body}</div>`,'royal','fspan');
}
/* Separa as sequências (uma por card) em treino e teste: 1 em cada 5 fica de fora, para medir o ajuste em revisões
   que ele não viu (com poucas centenas de revisões, medir no próprio treino premiaria pesos decorados). */
function pSplit(P){
 const pick=test=>{const idx=[];for(let i=0;i<P.ns;i++)if((i%5===4)===test)idx.push(i);let n=0;for(const i of idx)n+=P.St[i+1]-P.St[i];
  const G=new Uint8Array(n),T=new Float64Array(n),St=new Uint32Array(idx.length+1);let k=0,m=0;
  idx.forEach((i,j)=>{St[j]=k;for(let x=P.St[i];x<P.St[i+1];x++){G[k]=P.G[x];T[k]=P.T[x];if(x>P.St[i]&&P.T[x]>=1)m++;k++}});St[idx.length]=k;
  return {G,T,St,ns:idx.length,m}};
 return {tr:pick(false),te:pick(true)};
}
export async function sOptRun(){
 if(ui.sopt!=null)return;
 const P=hPack(null,15000);if(P.m<HMIN){toast(`Ainda faltam ${HMIN-P.m} revisões para o ajuste`);return}
 ui.sopt=0;render();
 let w;
 const sp=pSplit(P),hold=sp.te.m>=60,tr=hold?sp.tr:P,te=hold?sp.te:P;
 try{w=await fOpt(tr,p=>{ui.sopt=p;const b=$('#soptb');if(b)b.style.width=Math.round(p*100)+'%'})}catch(e){ui.sopt=null;render();toast('Não consegui fazer o ajuste agora');return}
 ui.sopt=null;
 const e0=fEval(FW,te),e1=fEval(w,te),ep=x=>fnum(x*100)+'%'; // comparado nas revisões de teste
 if(!(e1.loss<e0.loss-1e-4)){render();toast('Os pesos padrão já preveem bem a sua memória. Nada mudou.');return}
 const i=S.hist.findIndex(x=>x&&x.id==='_w'),old=i>=0?S.hist[i]:null,it={id:'_w',w,at:Date.now(),n:P.m,e0:Math.round(e0.rmse*1e4)/1e4,e1:Math.round(e1.rmse*1e4)/1e4};
 if(i>=0)S.hist[i]=it;else S.hist.unshift(it);
 const ch=hRecalc(w);save('hist');if(ch.length)save('cards');
 if(route()==='estudos')render();
 toast(`Pronto: o erro de previsão caiu de ${ep(e0.rmse)} para ${ep(e1.rmse)}. Os próximos intervalos já seguem o seu ritmo.`,()=>sOptUndo(old,ch));
}
function sOptUndo(old,ch){
 const i=S.hist.findIndex(x=>x&&x.id==='_w');if(old){if(i>=0)S.hist[i]=old;else S.hist.unshift(old)}else if(i>=0)S.hist.splice(i,1);
 for(const [c,s,d] of ch){c.s=s;c.d=d}
 save('hist');if(ch.length)save('cards');if(route()==='estudos')render();
}
export function sOptReset(){
 const i=S.hist.findIndex(x=>x&&x.id==='_w');if(i<0)return;
 const old=S.hist[i];S.hist.splice(i,1);const ch=hRecalc(FW);save('hist');if(ch.length)save('cards');render();
 toast('De volta aos pesos padrão',()=>sOptUndo(old,ch));
}
/* escrever a resposta antes de ver (vale neste aparelho; no celular nem sempre dá vontade de digitar) */
export const sWr=()=>{try{return localStorage.getItem('mv.swr')==='1'}catch(e){return false}};
export function sWrToggle(){
 const on=!sWr();try{localStorage.setItem('mv.swr',on?'1':'0')}catch(e){}
 if(SQ&&!SQ.shown){const i=$('#sty');SQ.typed=i?i.value:''}
 sRender();toast(on?'Escrever a resposta: ligado neste aparelho. Você continua escolhendo a nota.':'Escrever a resposta: desligado');
}



// o que este arquivo executa ao abrir o app, na ordem original (chamado pelo main.js)
export function __init_estudos_estatisticas() {

}
