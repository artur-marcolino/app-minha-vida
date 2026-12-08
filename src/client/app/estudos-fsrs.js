// Minha Vida · estudos-fsrs. Gerado a partir do app de arquivo único; veja docs/ARQUITETURA.md.
import { addDays, esc, parse, ymd } from './base.js';
import { S } from './identidade.js';
import { hAuto, hHas } from './habitos.js';
import { wNow } from './estudos-historico.js';

/* ---------- estudos: cards com repetição espaçada ----------
   O agendamento segue o FSRS-5 (o algoritmo que o Anki recomenda hoje), com os pesos padrão (ou os ajustados ao seu histórico), os passos de
   aprendizado do Anki (1 e 10 min) e o dia de estudo virando às 4h. Cada nota (S.cards) gera 1 ou mais cards (n.c):
   st 0 novo, 1 aprendendo, 2 revisão, 3 reaprendendo; s estabilidade (dias), d dificuldade (1–10), due em ms. */
export const FW=[0.40255,1.18385,3.173,15.69105,7.1949,0.5345,1.4604,0.0046,1.54575,0.1192,1.01925,1.9395,0.11,0.29605,2.2698,0.2315,2.9898,0.51655,0.6621];
export const FDEC=-.5,FFAC=19/81,MINMS=6e4;
export const fR=(t,s)=>Math.pow(1+FFAC*t/s,FDEC);
const fI=(s,r)=>s/FFAC*(Math.pow(r,1/FDEC)-1);
export const fCl=d=>Math.min(10,Math.max(1,d));
export const fD0=(g,w=FW)=>w[4]-Math.exp(w[5]*(g-1))+1;
export const fDn=(d,g,w=FW)=>fCl(w[7]*fD0(4,w)+(1-w[7])*(d-w[6]*(g-3)*(10-d)/9));
export const fSr=(d,s,r,g,w=FW)=>s*(Math.exp(w[8])*(11-d)*Math.pow(s,-w[9])*(Math.exp(w[10]*(1-r))-1)*(g===2?w[15]:1)*(g===4?w[16]:1)+1);
export const fSf=(d,s,r,w=FW)=>Math.min(s,w[11]*Math.pow(d,-w[12])*(Math.pow(s+1,w[13])-1)*Math.exp(w[14]*(1-r)));
export const fSs=(s,g,w=FW)=>s*Math.exp(w[17]*(g-3+w[18]));
export const sday=(ts=Date.now())=>ymd(new Date(ts-4*36e5));
export const dstart=d=>{const x=parse(d);x.setHours(4,0,0,0);return x.getTime()};
export const ddiff=(a,b)=>Math.round((parse(b)-parse(a))/864e5);
export const DOPT={nw:20,rv:200,st:'1 10',rs:'10',ret:.9,max:36500,ord:'add',bury:1,tts:'',tta:0,tol:'n'};
export const dOpt=k=>Object.assign({},DOPT,(k&&k.opt)||{});
export const mins=s=>String(s||'').split(/[\s,;]+/).map(Number).filter(x=>x>0&&x<=10080).slice(0,8);
export const TTS=[['en-US','Inglês (EUA)'],['en-GB','Inglês (Reino Unido)'],['es-ES','Espanhol'],['fr-FR','Francês'],['de-DE','Alemão'],['it-IT','Italiano'],['pt-BR','Português'],['ja-JP','Japonês'],['ko-KR','Coreano'],['zh-CN','Chinês']];
export const TYL={b:'Básico',r:'Ida e volta',y:'Digitar',c:'Omissão'};
export const SCOL=[['nw','azure','Novos'],['lr','crimson','Aprendendo'],['rv','mint','Revisar']];
export const SGR=[['Errei','crimson'],['Difícil','gold'],['Bom','mint'],['Fácil','azure']];
export const RETS=[.8,.85,.9,.93,.95,.97];
export const fnum=(v,k=1)=>(Math.round(v*10**k)/10**k).toString().replace('.',',');
export const dLbl=d=>d<30?Math.round(d)+' d':d<365?fnum(d/30.4)+(d/30.4<2?' mês':' meses'):fnum(d/365)+(d/365<2?' ano':' anos');
export const mLbl=m=>m<1?'<1 min':m<60?Math.round(m)+' min':m<1440?fnum(m/60)+' h':dLbl(m/1440);
export const shuf=a=>{for(let i=a.length-1;i>0;i--){const j=Math.floor(Math.random()*(i+1));[a[i],a[j]]=[a[j],a[i]]}return a};
export const deckOf=n=>n&&S.decks.find(d=>d.id===n.deck)||null;
export const dIcon=d=>hHas(d.icon)?d.icon:hAuto(d.name)||'livro';
export const trunc=(s,n=90)=>{s=String(s||'').replace(/\s+/g,' ').trim();return s.length>n?s.slice(0,n-1)+'…':s};

/* texto do card: **negrito**, *itálico*, `código`; omissão {{c1::resposta::dica}} */
export const CZ=/\{\{c(\d+)::([\s\S]*?)(?:::([^}]*?))?\}\}/g,CZ1=/\{\{c\d+::/;
export const fmt=s=>esc(s).replace(/\*\*([^*\n][\s\S]*?)\*\*/g,'<b>$1</b>').replace(/(^|[^*\w])\*([^*\n]+)\*(?![*\w])/g,'$1<i>$2</i>').replace(/`([^`\n]+)`/g,'<code>$1</code>').replace(/\n/g,'<br>');
export const czR=(s,o,ans)=>fmt(s).replace(CZ,(m,k,a,h)=>+k===o?(ans?`<span class="cz on">${a}</span>`:`<span class="cz">[${h||'…'}]</span>`):a);
export const czN=s=>[...new Set([...String(s||'').matchAll(CZ)].map(m=>+m[1]))].filter(x=>x>0&&x<100).sort((a,b)=>a-b);
export const plain=s=>String(s||'').replace(CZ,(m,k,a)=>a).replace(/\*\*|`/g,'').replace(/(^|[^*\w])\*([^*\n]+)\*(?![*\w])/g,'$1$2');
export function nCards(n){
 const want=n.t==='c'?czN(n.f):n.t==='r'?[0,1]:[0];if(!want.length)want.push(1);
 const old=new Map((n.c||[]).map(c=>[c.o,c]));n.c=want.map(o=>old.get(o)||{o,st:0,due:0});return n;
}

/* ---------- agendamento ---------- */
function fFuzz(ivl){if(ivl<2.5)return Math.round(ivl);let d=1;for(const [a,b,f] of [[2.5,7,.15],[7,20,.1],[20,1e9,.05]])d+=f*Math.max(0,Math.min(ivl,b)-a);const lo=Math.max(2,Math.round(ivl-d)),hi=Math.round(ivl+d);return lo+Math.floor(Math.random()*(hi-lo+1))}
function sSucc(c,g,el,w){return el<1?fSs(c.s,g,w):fSr(c.d,c.s,fR(el,c.s),g,w)}
/* devolve como o card fica depois da resposta g (1 Errei, 2 Difícil, 3 Bom, 4 Fácil) */
export function sched(c,g,now,o,fz){
 const n=Object.assign({},c),st=c.st||0,day=sday(now),el=c.last?ddiff(sday(c.last),day):0;
 const steps=mins(o.st),rsteps=mins(o.rs),ret=Math.min(.99,Math.max(.7,+o.ret||.9)),max=Math.max(1,+o.max||36500);
 const w=wNow();n.reps=(c.reps||0)+1;n.last=now;n.lg=g;if(!c.fr)n.fr=now;
 if(!st||!c.s){n.s=Math.max(.1,w[g-1]);n.d=fCl(fD0(g,w))}
 else if(el<1){n.s=fSs(c.s,g,w);n.d=fDn(c.d,g,w)}
 else{const r=fR(el,c.s);n.s=g===1?fSf(c.d,c.s,r,w):fSr(c.d,c.s,r,g,w);n.d=fDn(c.d,g,w)}
 n.s=Math.min(36500,Math.max(.05,n.s));
 const ivlOf=s=>Math.min(max,Math.max(1,Math.round(fI(s,ret))));
 const grad=ivl=>{ivl=Math.min(max,Math.max(1,fz?fFuzz(ivl):ivl));n.st=2;n.step=0;n.ivl=ivl;n.due=dstart(addDays(day,ivl))};
 const learn=(stp,m)=>{n.st=st===2||st===3?3:1;n.step=stp;n.due=now+Math.round(m*MINMS)};
 if(st===0||st===1){
  const s0=st===0?0:(c.step||0);
  if(!steps.length)grad(ivlOf(n.s));
  else if(g===1)learn(0,steps[0]);
  else if(g===2)learn(s0,s0===0&&steps.length>1?(steps[0]+steps[1])/2:steps.length===1?Math.min(steps[0]*1.5,steps[0]+1440):steps[s0]);
  else if(g===3){const nx=s0+1;if(nx<steps.length)learn(nx,steps[nx]);else grad(ivlOf(n.s))}
  else grad(ivlOf(n.s));
 }else if(st===2){
  if(g===1){n.lap=(c.lap||0)+1;if(n.lap>=8&&(n.lap-8)%4===0)n.leech=1;if(rsteps.length)learn(0,rsteps[0]);else grad(ivlOf(n.s))}
  else{let h=ivlOf(sSucc(c,2,el,w)),gd=ivlOf(sSucc(c,3,el,w)),e=ivlOf(sSucc(c,4,el,w));h=Math.min(h,gd);gd=Math.max(gd,h+1);e=Math.max(e,gd+1);grad(g===2?h:g===3?gd:e)}
 }else{
  const s0=c.step||0,r0=rsteps[0]||10;
  if(g===1)learn(0,r0);
  else if(g===2)learn(s0,rsteps.length>1&&s0===0?(rsteps[0]+rsteps[1])/2:(rsteps[s0]||r0)*1.5);
  else if(g===3){const nx=s0+1;if(nx<rsteps.length)learn(nx,rsteps[nx]);else grad(ivlOf(n.s))}
  else grad(ivlOf(n.s)+1);
 }
 return n;
}
export const sPrev=(c,now,o)=>[1,2,3,4].map(g=>{const n=sched(c,g,now,o,false);return n.st===2?dLbl(n.ivl):mLbl((n.due-now)/MINMS)});



// o que este arquivo executa ao abrir o app, na ordem original (chamado pelo main.js)
export function __init_estudos_fsrs() {

}
