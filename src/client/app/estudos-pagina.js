// Minha Vida · estudos-pagina. Gerado a partir do app de arquivo único; veja docs/ARQUITETURA.md.
import { $, addDays, esc, fdate, pl } from './base.js';
import { ic, mascot, S, ui } from './identidade.js';
import { fdy } from './banco.js';
import { lineChart, lk } from './investimentos.js';
import { ph, ring, route, sec } from './ajudantes.js';
import { V } from './telas.js';
import { heatTip, hpc, hSvg, hxl } from './habitos.js';
import { ddiff, dIcon, DOPT, dstart, SCOL, sday, SGR } from './estudos-fsrs.js';
import { allIds, bindTips, sBars, sCnt, sDone, sHeat, sLog, sPerDay, sSec, sStates, sStk, sStreak } from './estudos-fila.js';
import { SRET, sStats } from './estudos-estatisticas.js';
import { sBrowse } from './estudos-baralho.js';

/* ---------- página ---------- */
/* (vai para __init_estudos_pagina) */
export function drawStudy(){
 bindTips($('#main'));const sc=$('.heatsc');if(sc)sc.scrollLeft=sc.scrollWidth;heatTip();
 const c=$('#sret');
 if(c&&SRET){const mn=Math.min(SRET.goal,...SRET.pts.map(p=>p.v)),lo=Math.max(0,Math.floor((mn-.05)*10)/10);
  lineChart(c,SRET.pts,{label:'Acertos nas revisões ao longo do tempo',get:p=>p.v,fmt:hpc,tick:hpc,lo,hi:1,step:1-lo>.5?.2:.1,xl:hxl,ref:{v:SRET.goal,label:'meta '+hpc(SRET.goal),start:1},tip:p=>`<b>${lk}${hpc(p.v)} de acertos</b><span>${esc(p.l)}</span><span>lembrou de ${p.ok} em ${p.n} ${pl(p.n,'revisão','revisões')}</span>`})}
}
let stRT;/* (vai para __init_estudos_pagina) */
function sEmpty(){
 return `<section class="card hnew snew" style="--c:var(--mint)"><div class="ch"><h2>Aprenda uma vez, lembre por anos</h2></div>
 <p class="sub" style="margin:0 10px">Cada card tem uma pergunta e uma resposta. O app mostra o card de novo logo antes de você esquecer: primeiro em minutos, depois em dias, depois em meses. É a repetição espaçada, o método do Anki.</p>
 <ul class="htips"><li><span><b>Crie um baralho</b> para cada assunto: inglês, concurso, faculdade.</span></li><li><span><b>Adicione cards</b> ou importe uma lista no formato <code>pergunta ; resposta</code>.</span></li><li><span><b>Estude um pouco todo dia.</b> O app mostra só o que está vencendo, e você responde se lembrou.</span></li></ul>
 <div class="btns" style="margin:0 10px"><button type="button" class="btn pri" data-act="sdeck">${ic('plus')}Criar baralho</button><button type="button" class="btn" data-act="simp">${ic('imp')}Importar cards</button><button type="button" class="btn" data-act="sexample">Experimentar um baralho de exemplo</button></div></section>`;
}
export function sToday(){
 const q=sCnt(allIds()),done=sDone();
 if(!S.cards.length)return `<div class="stoday ok">${mascot('happy',44)}<span>Seus baralhos ainda não têm cards.</span></div><button type="button" class="btn sm" data-act="scard" style="margin:8px 10px 0">${ic('plus')}Adicionar cards</button>`;
 if(!q.tot){const day=sday(),a=dstart(addDays(day,1)),b=dstart(addDays(day,2));let tm=0;for(const n of S.cards)for(const c of n.c||[])if(!c.susp&&c.st===2&&c.due>=a&&c.due<b)tm++;
  return `<div class="stoday ok">${mascot('proud',44)}<span>${done?`${done} ${pl(done,'card revisado','cards revisados')} hoje. Tudo em dia!`:'Nada para revisar agora.'}${tm?` Amanhã: ${tm} ${pl(tm,'card')}.`:''}</span></div>`}
 return `<div class="stoday"><div class="sbig">${SCOL.map(([k,c,l])=>`<span style="--c:var(--${c})"><b>${q[k]}</b>${l.toLowerCase()}</span>`).join('')}</div><p class="meta">${q.tot} ${pl(q.tot,'card')} para hoje, uns ${Math.max(1,Math.ceil(q.tot*sSec()/60))} min${done?` · ${done} já ${pl(done,'revisado','revisados')}`:''}.</p><button type="button" class="btn pri" data-act="sstudy" data-k="all">Estudar agora</button></div>`;
}



// o que este arquivo executa ao abrir o app, na ordem original (chamado pelo main.js)
export function __init_estudos_pagina() {
 V.estudos=()=>{
  const btn=`<button class="btn" data-act="simp">${ic('imp')}Importar</button><button class="btn" data-act="sdeck">${ic('plus')}Baralho</button><button class="btn pri dk" data-act="scard">${ic('plus')}Card</button>`;
  const head=ph('Estudos','Cards que voltam na hora certa para você lembrar por mais tempo.',btn);
  if(!S.decks.length)return `<div class="wrap">${head}${sEmpty()}</div>`;
  const tabs=`<div class="seg stabs" role="group" aria-label="Ver">${[['hub','Visão geral'],['cards',`Cards<span class="of">${S.cards.length}</span>`],['stats','Estatísticas']].map(([v,l])=>{const on=(ui.est||'hub')===v;return `<button type="button" data-act="stab" data-v="${v}" aria-pressed="${on}">${on?'<span class="seg-pill"></span>':''}<span>${l}</span></button>`}).join('')}</div>`;
  if(ui.est==='cards')return `<div class="wrap">${head}${tabs}<div class="fgrid hub tpanel">${sBrowse()}</div></div>`;
  if(ui.est==='stats')return `<div class="wrap">${head}${tabs}<div class="tpanel">${sStats()}</div></div>`;
  const ids=allIds(),q=sCnt(ids),done=sDone(),pd=sPerDay(),streak=sStreak(pd),l30=sLog(30),ret=l30.rv?Math.round(l30.rok/l30.rv*100):null;
  const est=Math.max(1,Math.ceil(q.tot*sSec()/60)),day=sday(),end=dstart(addDays(day,1));
  let mood='happy',say;
  if(!S.cards.length){say='Seus baralhos ainda não têm cards. Adicione alguns ou importe uma lista.'}
  else if(q.tot){say=`${q.tot} ${pl(q.tot,'card')} para hoje, uns ${est} min.${streak>1?` Sequência de ${streak} dias: continue!`:''}`}
  else{mood='proud';say=done?`Tudo revisado hoje (${done} ${pl(done,'card')}). A memória agradece.`:'Nada para revisar agora. Os próximos cards aparecem quando for a hora.'}
  const sum=`<section class="card fspan hsum ssum" style="--c:var(--mint)">${ring(done,done+q.tot,'cards',0)}
   <div class="figs"><div class="fig"><div class="k">Para hoje</div><div class="v sdn" title="novos · aprendendo · revisar">${SCOL.map(([k,c,l])=>`<i style="--c:var(--${c})" aria-label="${q[k]} ${l.toLowerCase()}">${q[k]}</i>`).join('')}</div></div><div class="fig"><div class="k">Revisados hoje</div><div class="v">${done}</div></div><div class="fig"><div class="k">Acertos 30 dias</div><div class="v">${ret==null?'—':ret+'%'}</div></div><div class="fig"><div class="k">Sequência</div><div class="v">${streak}<span class="of"> ${pl(streak,'dia')}</span></div></div></div>
   <p class="hins">${mascot(mood,40)}<span>${esc(say)}</span>${q.tot?`<button type="button" class="btn pri" data-act="sstudy" data-k="all">Estudar tudo</button>`:''}</p></section>`;
  const decks=S.decks.slice().sort((a,b)=>a.name.localeCompare(b.name,'pt-BR',{sensitivity:'base'})).map(d=>{
   const c=sCnt([d.id]),nn=S.cards.filter(n=>n.deck===d.id),nc=nn.reduce((s,n)=>s+(n.c||[]).length,0),lg=sLog(30,d.id),r=lg.rv?Math.round(lg.rok/lg.rv*100):null;
   return `<div class="dkr" style="--c:var(--${d.color||'mint'})"><button type="button" class="dkm" data-act="sdeckv" data-id="${d.id}"><span class="hico">${hSvg(dIcon(d))}</span><span class="dkt"><span class="ttl">${esc(d.name)}</span><span class="meta">${nc} ${pl(nc,'card')}${r!=null?` · acertos ${r}%`:''}</span></span></button>
   <span class="scnt" aria-label="${c.nw} novos, ${c.lr} aprendendo, ${c.rv} para revisar">${SCOL.map(([k,col])=>`<i class="${c[k]?'':'z'}" style="--c:var(--${col})">${c[k]}</i>`).join('')}</span>
   ${nc?`<button type="button" class="btn sm" data-act="sstudy" data-k="${d.id}" ${c.tot?'':'disabled'}>Estudar</button>`:`<button type="button" class="btn sm" data-act="scard" data-deck="${d.id}">${ic('plus')}Cards</button>`}</div>`}).join('');
  /* passado e futuro: revisões por dia nos últimos 30 dias e previsão dos próximos 30 */
  const past=[],ptip=[],plb=[];for(let i=29;i>=0;i--){const d=addDays(day,-i),v=pd.get(d)||0;past.push(v);ptip.push(`${i===0?'Hoje':i===1?'Ontem':fdy(d)}: ${v} ${pl(v,'card revisado','cards revisados')}`)}
  plb.push(fdate(addDays(day,-29)),fdate(addDays(day,-15)),'hoje');
  const fc=Array(30).fill(0);
  for(const n of S.cards)for(const c of n.c||[]){if(c.susp||!c.st)continue;let i;if(c.st===2)i=Math.max(0,ddiff(day,sday(c.due)));else i=c.due<end?0:Math.max(0,ddiff(day,sday(c.due)));if(i<30)fc[i]++}
  const ftip=fc.map((v,i)=>`${i===0?'Hoje':i===1?'Amanhã':fdy(addDays(day,i))}: ${v} ${pl(v,'card')}`);
  const fsum=fc.slice(1,8).reduce((a,b)=>a+b,0);
  const st=sStates(S.cards),tot30=l30.a.reduce((a,b)=>a+b,0);
  const ans=tot30?`<div class="wdl sans30">${SGR.map(([l,c],i)=>`<div class="wdr" style="--c:var(--${c})"><span class="k">${l}</span><span class="hbar"><i style="width:${(l30.a[i]/tot30*100).toFixed(1)}%"></i></span><b>${l30.a[i]} <span class="of">${Math.round(l30.a[i]/tot30*100)}%</span></b></div>`).join('')}</div>
   <div class="figs sm" style="margin-top:14px"><div class="fig"><div class="k">Acertos nas revisões</div><div class="v">${ret==null?'—':ret+'%'}</div></div><div class="fig"><div class="k">Cards jovens</div><div class="v">${l30.ry?Math.round(l30.ryok/l30.ry*100)+'%':'—'}</div></div><div class="fig"><div class="k">Cards maduros</div><div class="v">${l30.rv-l30.ry?Math.round((l30.rok-l30.ryok)/(l30.rv-l30.ry)*100)+'%':'—'}</div></div></div>
   <p class="meta small">O app mira em ${Math.round(DOPT.ret*100)}% de acertos (dá para mudar nas opções de cada baralho). Bem abaixo disso, vale criar cards mais simples.</p>`:'<p class="meta">Aparece depois das primeiras revisões.</p>';
  const [heat]=sHeat(pd);
  return `<div class="wrap">${head}${tabs}<div class="fgrid hub tpanel">${sum}
  ${sec('Baralhos',`<span class="cnt">${S.decks.length}</span>`,`<div class="dks">${decks}</div><p class="meta small">${SCOL.map(([k,c,l])=>`<span class="sk" style="--c:var(--${c})">${l}</span>`).join(' · ')}: o que cada baralho tem para hoje.</p>`,'mint','fspan')}
  ${sec('Revisões','<span class="cnt">últimos 30 dias</span>',sBars(past,ptip,plb,'Cards revisados por dia nos últimos 30 dias',29),'mint')}
  ${sec('Previsão','<span class="cnt">próximos 30 dias</span>',sBars(fc,ftip,['hoje',fdate(addDays(day,15)),fdate(addDays(day,29))],'Cards que vencem por dia nos próximos 30 dias',0)+`<p class="meta small">${fsum} ${pl(fsum,'card')} nos próximos 7 dias, fora hoje.</p>`,'azure')}
  ${sec('Seus cards',`<span class="cnt">${st.nw+st.lr+st.yg+st.mt+st.su}</span>`,sStk(st)+'<p class="meta small">Jovens voltam em menos de 21 dias; maduros, em 21 dias ou mais (já estão bem guardados).</p>','mint')}
  ${sec('Respostas','<span class="cnt">últimos 30 dias</span>',ans+'<button type="button" class="btn sm" data-act="stab" data-v="stats" style="margin-top:12px">'+ic('trend')+'Ver todas as estatísticas</button>','mint')}
  ${sec('Mapa do ano','',heat,'mint','fspan')}
  </div></div>`;
 };
 addEventListener('resize',()=>{clearTimeout(stRT);stRT=setTimeout(()=>{if(route()==='estudos'&&ui.est==='stats'&&$('#sret'))drawStudy()},150)});
}
