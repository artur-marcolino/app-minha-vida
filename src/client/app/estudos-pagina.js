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
 return `<section class="card est-empty">
 <h2 class="est-empty-t">Comece seu primeiro baralho</h2>
 <p class="meta m0">Cards de pergunta e resposta que voltam logo antes de você esquecer.</p>
 <div class="snew-acts">
  <button type="button" class="btn est-outline" data-act="sdeck">${ic('plus')}Criar baralho</button>
  <button type="button" class="btn" data-act="sexample">${ic('estudos')}Baralho de exemplo</button>
  <button type="button" class="btn" data-act="simp">${ic('imp')}Importar lista</button>
 </div>
 <ul class="snew-pts">
  <li><b>Um por assunto</b><span>Inglês, concurso ou faculdade</span></li>
  <li><b>Importe fácil</b><span>Aceita <code>pergunta ; resposta</code></span></li>
  <li><b>Ritmo diário</b><span>Revise só o que vence hoje</span></li>
 </ul>
</section>`;
}
export function sToday(){
 const q=sCnt(allIds()),done=sDone();
 if(!S.cards.length)return `<div class="stoday ok"><span>Seus baralhos ainda não têm cards.</span></div><button type="button" class="btn sm mt-2" data-act="scard">${ic('plus')}Adicionar cards</button>`;
 if(!q.tot){const day=sday(),a=dstart(addDays(day,1)),b=dstart(addDays(day,2));let tm=0;for(const n of S.cards)for(const c of n.c||[])if(!c.susp&&c.st===2&&c.due>=a&&c.due<b)tm++;
  return `<div class="stoday ok"><span>${done?`${done} ${pl(done,'card revisado','cards revisados')} hoje. Tudo em dia.`:'Nada para revisar agora.'}${tm?` Amanhã: ${tm} ${pl(tm,'card')}.`:''}</span></div>`}
 return `<div class="stoday"><p class="meta">${q.tot} ${pl(q.tot,'card')} para hoje, uns ${Math.max(1,Math.ceil(q.tot*sSec()/60))} min${done?` · ${done} já ${pl(done,'revisado','revisados')}`:''}.</p><button type="button" class="btn est-outline" data-act="sstudy" data-k="all">Estudar agora</button></div>`;
}



// o que este arquivo executa ao abrir o app, na ordem original (chamado pelo main.js)
export function __init_estudos_pagina() {
 V.estudos=()=>{
  const hasDecks=S.decks.length>0;
  const ids=allIds(),q=hasDecks?sCnt(ids):{nw:0,lr:0,rv:0,tot:0},done=hasDecks?sDone():0;
  const btn=`<button class="btn dk" data-act="simp">${ic('imp')}Importar</button><button class="btn dk" data-act="sdeck">${ic('plus')}Baralho</button><button class="btn dk est-outline" data-act="scard">${ic('plus')}Card</button>`;
  const sub=!hasDecks?'Repetição espaçada para lembrar na hora certa.'
   :q.tot?`${q.tot} ${pl(q.tot,'card')} para revisar hoje · ~${Math.max(1,Math.ceil(q.tot*sSec()/60))} min`
   :done?`Tudo revisado hoje · ${done} ${pl(done,'card')}`
   :`${S.decks.length} ${pl(S.decks.length,'baralho')} · nada pendente agora`;
  const head=ph('Estudos',sub,hasDecks?btn:'');
  if(!hasDecks)return `<div class="wrap est-page">${head}${sEmpty()}</div>`;
  const tabs=`<div class="seg stabs" role="group" aria-label="Ver">${[['hub','Visão geral'],['cards',`Cards<span class="of">${S.cards.length}</span>`],['stats','Estatísticas']].map(([v,l])=>{const on=(ui.est||'hub')===v;return `<button type="button" data-act="stab" data-v="${v}" aria-pressed="${on}">${on?'<span class="seg-pill"></span>':''}<span>${l}</span></button>`}).join('')}</div>`;
  if(ui.est==='cards')return `<div class="wrap est-page">${head}${tabs}<div class="tpanel est-cards-panel">${sBrowse()}</div></div>`;
  if(ui.est==='stats')return `<div class="wrap est-page">${head}${tabs}<div class="tpanel est-stats-panel">${sStats()}</div></div>`;
  const pd=sPerDay(),streak=sStreak(pd),l30=sLog(30),ret=l30.rv?Math.round(l30.rok/l30.rv*100):null;
  const est=Math.max(1,Math.ceil(q.tot*sSec()/60));
  const metaParts=[];
  if(done)metaParts.push(`${done} ${pl(done,'revisado','revisados')} hoje`);
  if(streak)metaParts.push(`sequência de ${streak} ${pl(streak,'dia')}`);
  if(ret!=null)metaParts.push(`${ret}% de acertos`);
  const heroTitle=!S.cards.length?'Nenhum card ainda'
   :q.tot?`${q.tot} para revisar`
   :'Tudo em dia';
  const heroSub=!S.cards.length?'Adicione cards ou importe uma lista para começar.'
   :q.tot?`Cerca de ${est} min${metaParts.length?' · '+metaParts.join(' · '):''}`
   :(metaParts.length?metaParts.join(' · '):'Os próximos cards voltam quando for a hora.');
  const heroAct=!S.cards.length?`<button type="button" class="btn est-outline" data-act="scard">${ic('plus')}Adicionar cards</button>`
   :q.tot?`<button type="button" class="btn est-outline est-go" data-act="sstudy" data-k="all">Estudar</button>`
   :`<button type="button" class="btn est-outline" data-act="smore" data-k="all">Estudar mais</button>`;
  const sum=`<section class="est-hero">
   <div class="est-hero-txt"><div class="est-hero-n">${esc(heroTitle)}</div><p class="meta m0">${esc(heroSub)}</p></div>
   ${heroAct}
  </section>`;
  const decks=S.decks.slice().sort((a,b)=>a.name.localeCompare(b.name,'pt-BR',{sensitivity:'base'})).map(d=>{
   const c=sCnt([d.id]),nn=S.cards.filter(n=>n.deck===d.id),nc=nn.reduce((s,n)=>s+(n.c||[]).length,0);
   const dkMeta=!nc?'Sem cards ainda':c.tot?`${c.tot} para revisar · ${nc} ${pl(nc,'card')}`:`Em dia · ${nc} ${pl(nc,'card')}`;
   return `<div class="dkr"><button type="button" class="dkm" data-act="sdeckv" data-id="${d.id}"><span class="dkt"><span class="ttl">${esc(d.name)}</span><span class="meta">${dkMeta}</span></span></button>
   ${nc?`<button type="button" class="btn est-dk-btn" data-act="sstudy" data-k="${d.id}" ${c.tot?'':'disabled'}>Estudar</button>`:`<button type="button" class="btn est-dk-btn" data-act="scard" data-deck="${d.id}">${ic('plus')}Cards</button>`}</div>`}).join('');
  return `<div class="wrap est-page">${head}${tabs}<div class="tpanel est-hub">${sum}
   <section class="est-sec" aria-label="Baralhos"><h2 class="est-h2">Baralhos</h2><div class="dks">${decks}</div></section>
   <div class="est-foot-acts">
    <button type="button" class="btn" data-act="sdeck">${ic('plus')}Novo baralho</button>
    <button type="button" class="btn" data-act="simp">${ic('imp')}Importar</button>
    <button type="button" class="btn" data-act="stab" data-v="stats">${ic('trend')}Estatísticas</button>
   </div>
  </div></div>`;
 };
 addEventListener('resize',()=>{clearTimeout(stRT);stRT=setTimeout(()=>{if(route()==='estudos'&&ui.est==='stats'&&$('#sret'))drawStudy()},150)});
}
