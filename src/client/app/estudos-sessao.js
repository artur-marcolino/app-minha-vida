// Minha Vida · estudos-sessao. Gerado a partir do app de arquivo único; veja docs/ARQUITETURA.md.
import { $, addDays, esc, norm, pl } from './base.js';
import { ic, mascot, S, sp } from './identidade.js';
import { flushSaves, save } from './armazenamento.js';
import { buzz } from './ajudantes.js';
import { CZ, czR, deckOf, dOpt, dstart, fmt, MINMS, mLbl, plain, sched, SCOL, sday, SGR, sPrev } from './estudos-fsrs.js';
import { hAdd, hRm, hTrim } from './estudos-historico.js';
import { allIds, sMix, sQueue } from './estudos-fila.js';
import { sWr } from './estudos-estatisticas.js';
import { openCardForm, sInfo } from './estudos-baralho.js';
import { render } from './zzz.js';
import { burst, closeLayer, safeBack, sheet, toast } from './dialogos.js';

/* ---------- sessão de estudo ---------- */
export let SQ=null;
export function sOpen(k,ahead){
 const ids=k==='all'?allIds():[k],q=sQueue(ids,ahead);
 if(!q.L.length&&!q.R.length&&!q.N.length){toast(ahead?'Nenhuma revisão para adiantar nesses dias.':'Nada para estudar agora. Volte mais tarde ou use “Estudar mais”.');return}
 const dk=k==='all'?null:S.decks.find(d=>d.id===k);
 closeLayer();
 SQ={k,ids,title:dk?dk.name:'Todos os baralhos',L:q.L,M:sMix(q.R,q.N),cur:null,shown:false,t0:0,done:0,ok:0,ms:0,undo:[],typed:''};
 let el=$('#study');if(!el){el=document.createElement('div');el.id='study';document.body.appendChild(el)}
 document.documentElement.classList.add('studying');
 /* o voltar do celular fecha o estudo em vez de sair da página (reaproveita entrada de folha se veio de uma) */
 if(history.state&&history.state.mvLayer)try{history.replaceState({study:1},'')}catch(e){}
 else if(!(history.state&&history.state.study))try{history.pushState({study:1},'')}catch(e){}
 sNext();
}
const sLive=x=>{const n=S.cards.includes(x[0])?x[0]:null;return n&&(n.c||[]).includes(x[1])&&!x[1].susp&&!(x[1].bur&&x[1].bur>=sday())};
export function sNext(){
 if(!SQ)return;
 const now=Date.now();SQ.L=SQ.L.filter(sLive);SQ.M=SQ.M.filter(sLive);SQ.L.sort((a,b)=>a[1].due-b[1].due);
 let x=null;
 if(SQ.L.length&&SQ.L[0][1].due<=now)x=SQ.L.shift();
 else if(SQ.M.length)x=SQ.M.shift();
 else if(SQ.L.length&&(SQ.force||SQ.L[0][1].due<=now+20*MINMS))x=SQ.L.shift();
 SQ.cur=x;SQ.shown=false;SQ.t0=now;SQ.typed='';SQ.tv=null;
 sRender();
 if(x&&sSide(x)==='q'&&dOpt(deckOf(x[0])).tta)setTimeout(()=>sSay(),250);
 if(!x&&SQ.done){setTimeout(()=>{const m=$('.sfin .estela,.sfin .mimg');burst(m,'#56dcab',14)},120);buzz([10,40,10])}
}
const sSide=x=>x[0].t==='r'&&x[1].o===1?'a':'q';
function sQA(n,c){
 if(n.t==='c')return [czR(n.f,c.o,0),czR(n.f,c.o,1)+(n.b?`<div class="sx">${fmt(n.b)}</div>`:'')];
 const rv=n.t==='r'&&c.o===1;return [fmt(rv?n.b:n.f),fmt(rv?n.f:n.b)];
}
/* ---------- resposta digitada: confere com tolerância ----------
   e: exata (só ignora maiúsculas, como no Anki); n: normal (acento, pontuação, alternativas e erros pequenos);
   f: flexível (também ordem das palavras, artigos e alternativas com "ou"). A nota sugerida é só uma sugestão. */
const tyN=s=>norm(s).replace(/['’`´]/g,'').replace(/[^\p{L}\p{N}]+/gu,' ').trim();
const TYSTOP=new Set('o a os as um uma uns umas the an to el la los las un una le les une'.split(' '));
const tyS=s=>{const r=s.split(' ').filter(w=>!TYSTOP.has(w)).join(' ');return r||s};
function tyDist(a,b,max){
 if(Math.abs(a.length-b.length)>max)return max+1;
 a=a.slice(0,200);b=b.slice(0,200);const m=a.length,n=b.length;let p2=null,p=Array.from({length:n+1},(_,j)=>j);
 for(let i=1;i<=m;i++){const c=[i];let lo=i;
  for(let j=1;j<=n;j++){let v=Math.min(p[j]+1,c[j-1]+1,p[j-1]+(a[i-1]===b[j-1]?0:1));if(i>1&&j>1&&a[i-1]===b[j-2]&&a[i-2]===b[j-1])v=Math.min(v,p2[j-2]+1);c[j]=v;if(v<lo)lo=v}
  if(lo>max)return max+1;p2=p;p=c}
 return p[n];
}
/* uma palavra com erro de digitação: palavras curtas só com duas letras invertidas; números têm de ser exatos */
function tyW(a,b,f){
 if(a===b)return true;if(/\d/.test(a+b))return false;
 const n=b.length;
 if(n<=4)return a.length===n&&tyDist(a,b,1)===1&&[...a].sort().join('')===[...b].sort().join('');
 const k=n<=7?1:n<=11?2:Math.round(n*(f?.22:.18));return tyDist(a,b,k)<=k;
}
function tyNear(t,e,f){
 if(!t||!e)return false;if(t===e||t.replace(/ /g,'')===e.replace(/ /g,''))return true;
 const T=t.split(' '),E=e.split(' ');return T.length===E.length&&E.every((w,i)=>tyW(T[i],w,f));
}
/* respostas aceitas: a inteira, sem o que está entre parênteses, a primeira linha, e as partes separadas por ; , / (e "ou" no flexível) */
function tyAlts(raw,f){
 const E=raw.trim().replace(/\s+/g,' '),out=[E];
 const add=s=>{s=String(s).trim().replace(/\s+/g,' ').replace(/^[\s,;/.]+|[\s,;/.]+$/g,'');if(s&&tyN(s).length>=2&&!out.includes(s))out.push(s)};
 const lines=raw.split('\n').map(x=>x.trim()).filter(Boolean);if(lines.length>1)add(lines[0]);
 for(const base of out.slice()){
  add(base.replace(/\s*\([^)]*\)\s*/g,' '));
  const parts=base.split(/\s*;\s*|,\s+/);if(parts.length>1)parts.forEach(x=>{add(x);add(x.replace(/\s*\([^)]*\)\s*/g,' '))});
  const sl=base.split(/\s*\/\s*/);if(sl.length>1&&sl.every(x=>!/\d/.test(x)&&(x.match(/\p{L}/gu)||[]).length>=2))sl.forEach(add);
  if(f){const ou=base.split(/\s+(?:ou|or)\s+/i);if(ou.length>1)ou.forEach(add)}
 }
 for(const a of out.slice())if(/^to\s+\S/i.test(a))add(a.replace(/^to\s+/i,''));
 return out;
}
function tyJudge(typed,raw,mode){
 const T=String(typed||'').trim().replace(/\s+/g,' '),E=String(raw||'').trim().replace(/\s+/g,' ');
 if(!T)return {k:'empty',alt:E,sug:1};
 if(T.toLowerCase()===E.toLowerCase())return {k:'ok',alt:E,sug:3};
 if(mode==='e')return {k:'no',alt:E,sug:1};
 const f=mode==='f',alts=tyAlts(String(raw||''),f),tn=tyN(T);
 for(const a of alts){const an=tyN(a);if(an&&(an===tn||an.replace(/ /g,'')===tn.replace(/ /g,'')))return {k:'ok2',alt:a,sug:3,why:tyN(E)===an?'acc':'alt'}}
 if(f)for(const a of alts){const x=tyS(tyN(a)),y=tyS(tn),srt=s=>s.split(' ').sort().join(' ');if(x&&(x===y||srt(x)===srt(y)))return {k:'ok2',alt:a,sug:3,why:'ord'}}
 let best=E,bd=1e9;
 for(const a of alts){const an=tyN(a);if(tyNear(tn,an,f)||(f&&tyNear(tyS(tn),tyS(an),f)))return {k:'typo',alt:a,sug:3};const d=tyDist(tn,an,80);if(d<bd){bd=d;best=a}}
 return {k:'no',alt:best,sug:1};
}
function tyDiff(T,E,lbl){
 const a=[...T.slice(0,300)],b=[...E.slice(0,300)],m=a.length,k=b.length,D=Array.from({length:m+1},()=>new Uint16Array(k+1));
 for(let i=m-1;i>=0;i--)for(let j=k-1;j>=0;j--)D[i][j]=a[i].toLowerCase()===b[j].toLowerCase()?D[i+1][j+1]+1:Math.max(D[i+1][j],D[i][j+1]);
 let i=0,j=0,top='',bot='';
 while(i<m||j<k){
  if(i<m&&j<k&&a[i].toLowerCase()===b[j].toLowerCase()){top+=`<span class="ok">${esc(a[i])}</span>`;bot+=`<span class="ok">${esc(b[j])}</span>`;i++;j++}
  else if(j<k&&(i>=m||D[i][j+1]>=D[i+1][j])){bot+=`<span class="miss">${esc(b[j])}</span>`;j++}
  else{top+=`<span class="bad">${esc(a[i])}</span>`;i++}
 }
 return `<div class="tyl">Você digitou</div><div>${top}</div><div class="tyl">${lbl}</div><div>${bot}</div>`;
}
function tyCmp(typed,exp,v){
 const T=String(typed||'').trim().replace(/\s+/g,' '),E=String(exp||'').trim().replace(/\s+/g,' ');
 v=v||tyJudge(T,exp,'n');
 if(v.k==='empty')return `<div class="tyc"><span class="tyl">Você não digitou nada. A resposta:</span><div>${esc(E)}</div></div>`;
 if(v.k==='ok')return `<div class="tyc"><div class="tyok">${ic('tarefas')}<span>${esc(E)}</span></div></div>`;
 const full=v.alt!==E?`<div class="tyl">Resposta completa</div><div class="tyf">${esc(E)}</div>`:'';
 if(v.k==='ok2')return `<div class="tyc"><div class="tyok">${ic('tarefas')}<span>${esc(T)}</span></div><p class="tyv">${v.why==='alt'?'Certo: é uma das respostas aceitas.':v.why==='ord'?'Certo: só mudou a ordem ou os artigos.':'Certo: só mudou acento, maiúscula ou pontuação.'}</p>${v.why==='acc'?`<div class="tyl">Escrita certa</div><div class="tyf">${esc(v.alt)}</div>`:''}${full}</div>`;
 if(v.k==='typo')return `<div class="tyc"><p class="tyv q">Quase! Parece só um erro de digitação, então conta como certo.</p>${tyDiff(T,v.alt,v.alt===E?'Resposta certa':'Resposta aceita')}${full}</div>`;
 return `<div class="tyc"><p class="tyv no">Não bateu com a resposta.</p>${tyDiff(T,v.alt,v.alt===E?'Resposta certa':'Resposta mais parecida')}${full}</div>`;
}
export function sRender(){
 const el=$('#study');if(!el||!SQ)return;
 if(!SQ.cur){el.innerHTML=sDoneHTML();return}
 const [n,c]=SQ.cur,dk=deckOf(n)||{},o=dOpt(dk),[q,a]=sQA(n,c),st=c.st||0,ty=n.t==='y',wr=!ty&&sWr(),mine=!ty&&String(SQ.typed||'').trim();
 const cnt={nw:SQ.M.filter(x=>!x[1].st).length,lr:SQ.L.length,rv:SQ.M.filter(x=>x[1].st===2).length},cur=st===0?'nw':st===2?'rv':'lr';cnt[cur]++;
 const tot=SQ.done+cnt.nw+cnt.lr+cnt.rv,pct=tot?SQ.done/tot*100:0,pv=SQ.shown?sPrev(c,Date.now(),o):null;
 const say=!!o.tts&&'speechSynthesis' in window&&(sSide(SQ.cur)==='q'||SQ.shown);
 el.innerHTML=`<div class="stdy" role="dialog" aria-modal="true" aria-label="Estudando ${esc(SQ.title)}" style="--c:var(--${dk.color||'mint'})" tabindex="-1">
 <header class="stop"><button type="button" class="btn icon" data-act="sclose" aria-label="Fechar o estudo" title="Fechar (Esc)">${ic('x')}</button>
  <div class="sttl"><b>${esc(SQ.title)}</b><span class="scnt" aria-label="${cnt.nw} novos, ${cnt.lr} aprendendo, ${cnt.rv} para revisar">${SCOL.map(([k,col,l])=>`<i class="${k===cur?'cur':''}" style="--c:var(--${col})" title="${l}">${cnt[k]}</i>`).join('')}</span></div>
  <div class="stools">${say?`<button type="button" class="btn icon" data-act="ssay" aria-label="Ouvir" title="Ouvir (R)">${ic('sound')}</button>`:''}<button type="button" class="btn icon swr" data-act="swr" aria-pressed="${ty||wr}" aria-label="Escrever a resposta antes de ver" title="${ty?'Este card é de digitar':'Escrever a resposta antes de ver (W)'}"${ty?' disabled':''}>${ic('kbd')}</button><button type="button" class="btn icon" data-act="sundo" aria-label="Desfazer a última resposta" title="Desfazer (Z)"${SQ.undo.length?'':' disabled'}>${ic('undo')}</button><button type="button" class="btn icon" data-act="smenu" aria-label="Mais ações do card" title="Mais ações">${ic('mais')}</button></div></header>
 <div class="sprog" aria-hidden="true"><i style="width:${pct.toFixed(1)}%"></i></div>
 <div class="sbody"><article class="sface${SQ.shown?' on':''}">${n.fl?`<span class="sflag">${ic('hoje')}Marcado</span>`:''}
  <div class="sq">${q}</div>
  ${(ty||wr)&&!SQ.shown?`<input type="text" id="sty" class="sty" placeholder="${ty?'Digite a resposta':'Escreva a sua resposta'}" autocomplete="off" autocapitalize="off" spellcheck="false" aria-label="Sua resposta" enterkeyhint="done">`:''}
  ${SQ.shown?`<div class="sdiv" aria-hidden="true"><svg viewBox="0 0 24 24"><path d="${sp(12,12,8)}"/></svg></div>${ty?tyCmp(SQ.typed,plain(n.b),SQ.tv):`${mine?`<div class="tyc tyme"><div class="tyl">Você escreveu</div><div>${esc(mine)}</div></div>`:''}<div class="sa">${a}</div>`}`:''}
 </article></div>
 <footer class="sfoot">${SQ.shown?`<div class="sans" role="group" aria-label="Quanto você lembrou?">${SGR.map(([l,col],i)=>`<button type="button" class="sgb${SQ.tv&&SQ.tv.sug===i+1?' sug':''}" style="--c:var(--${col})" data-act="sans" data-g="${i+1}" aria-label="${l}, volta em ${pv[i]}${SQ.tv&&SQ.tv.sug===i+1?', sugerido':''}"><span class="lb">${l}</span><span class="iv">${pv[i]}</span><kbd>${i+1}${(SQ.tv?SQ.tv.sug:3)===i+1?' · espaço':''}</kbd></button>`).join('')}</div>`:`<button type="button" class="btn pri sshow" data-act="sshow">Mostrar resposta<kbd>espaço</kbd></button>`}</footer></div>`;
 if((ty||wr)&&!SQ.shown)setTimeout(()=>{const i=$('#sty');i&&i.focus()},30);else{const s=el.querySelector('.stdy');s&&s.focus({preventScroll:true})}
}
function sDoneHTML(){
 const now=Date.now(),nx=SQ.L.length?Math.min(...SQ.L.map(x=>x[1].due)):0,acc=SQ.done?Math.round(SQ.ok/SQ.done*100):0,mn=Math.max(1,Math.round(SQ.ms/6e4));
 const day=sday(),a=dstart(addDays(day,1)),b=dstart(addDays(day,2));let tm=0;for(const n of S.cards){if(!SQ.ids.includes(n.deck))continue;for(const c of n.c||[])if(!c.susp&&c.st===2&&c.due>=a&&c.due<b)tm++}
 return `<div class="stdy" role="dialog" aria-modal="true" aria-label="Estudo concluído" style="--c:var(--mint)" tabindex="-1"><header class="stop"><button type="button" class="btn icon" data-act="sclose" aria-label="Fechar o estudo">${ic('x')}</button><div class="sttl"><b>${esc(SQ.title)}</b></div><div class="stools"><button type="button" class="btn icon" data-act="sundo" aria-label="Desfazer a última resposta" title="Desfazer (Z)"${SQ.undo.length?'':' disabled'}>${ic('undo')}</button></div></header><div class="sprog" aria-hidden="true"><i style="width:100%"></i></div>
 <div class="sbody"><div class="sfin">${mascot(SQ.done?'proud':'happy',96)}<h2>${SQ.done?'Parabéns! Por agora é só.':'Nada para estudar agora.'}</h2>
 ${SQ.done?`<div class="figs sm"><div class="fig"><div class="k">Respostas</div><div class="v">${SQ.done}</div></div><div class="fig"><div class="k">Acertos</div><div class="v">${acc}%</div></div><div class="fig"><div class="k">Tempo</div><div class="v">${mn} min</div></div></div>`:''}
 <p class="meta">${nx?`${SQ.L.length} ${pl(SQ.L.length,'card ainda em aprendizado volta','cards ainda em aprendizado voltam')} em ${mLbl(Math.max(0,(nx-now)/MINMS))}. `:''}${tm?`Amanhã: ${tm} ${pl(tm,'revisão','revisões')}.`:'Amanhã tem pouco ou nada para revisar.'}</p>
 <div class="btns">${nx?`<button type="button" class="btn" data-act="sagain">Estudar os que faltam agora</button>`:''}<button type="button" class="btn" data-act="smore" data-k="${SQ.k}">Estudar mais</button><button type="button" class="btn pri" data-act="sclose">Fechar</button></div></div></div></div>`;
}
export function sShow(){if(!SQ||!SQ.cur||SQ.shown)return;const i=$('#sty');if(i)SQ.typed=i.value;SQ.shown=true;SQ.tv=SQ.cur[0].t==='y'?tyJudge(SQ.typed,plain(SQ.cur[0].b),dOpt(deckOf(SQ.cur[0])).tol):null;sRender();if(sSide(SQ.cur)==='a'&&dOpt(deckOf(SQ.cur[0])).tta)setTimeout(()=>sSay(),200)}
export function sAns(g){
 if(!SQ||!SQ.cur||!SQ.shown||!(g>=1&&g<=4))return;
 const [n,c]=SQ.cur,now=Date.now(),dk=deckOf(n);if(!dk){sNext();return}
 const o=dOpt(dk),before=JSON.stringify(c),st=c.st||0,ivl0=c.ivl||0,ms=Math.min(60000,Math.max(0,now-SQ.t0)),day=sday(now),lid=day+'|'+dk.id;
 let e=S.revlog.find(x=>x.id===lid);
 const u={nid:n.id,o:c.o,before,dk:dk.id,td:dk.td?JSON.stringify(dk.td):null,lid,log:e?JSON.stringify(e):null,sib:[],rm:[],g,ms,hx:hAdd(n,c,g,now)};
 Object.assign(c,sched(c,g,now,o,true));
 if(!dk.td||dk.td.d!==day)dk.td={d:day,n:0,r:0,xn:0};
 if(st===0)dk.td.n++;else if(st===2)dk.td.r++;
 if(o.bury&&(st===0||st===2))for(const s of n.c){if(s===c||s.st===1||s.st===3||(s.bur&&s.bur>=day))continue;u.sib.push([s.o,s.bur||null]);s.bur=day;
  const keep=[];for(const x of SQ.M){if(x[1]===s)u.rm.push(x);else keep.push(x)}SQ.M=keep}
 if(!e){e={id:lid,d:day,k:dk.id,n:0,a:[0,0,0,0],t:0,nw:0,rv:0,rok:0,ry:0,ryok:0};S.revlog.push(e)}
 e.n++;e.a[g-1]++;e.t+=ms;if(st===0)e.nw++;if(st===2){e.rv++;if(g>1)e.rok++;if(ivl0<21){e.ry++;if(g>1)e.ryok++}}
 if((c.st===1||c.st===3)&&c.due<dstart(addDays(day,1)))SQ.L.push([n,c]);
 SQ.done++;if(g>1)SQ.ok++;SQ.ms+=ms;SQ.undo.push(u);if(SQ.undo.length>40)SQ.undo.shift();
 save('cards',5000);save('decks',5000);save('revlog',5000);save('hist',5000);buzz(g===1?[8,30,8]:6);
 if(g===1&&c.leech&&st===2)setTimeout(()=>toast(`Esse card já foi esquecido ${c.lap} vezes. Vale reescrever de um jeito mais simples ou dividir em dois.`,null,'worried'),300);
 sNext();
}
export function sUndo(){
 const u=SQ&&SQ.undo.pop();if(!u)return;
 const n=S.cards.find(x=>x.id===u.nid),c=n&&(n.c||[]).find(x=>x.o===u.o);if(!c){sRender();return}
 for(const k of Object.keys(c))delete c[k];Object.assign(c,JSON.parse(u.before));
 const dk=S.decks.find(d=>d.id===u.dk);if(dk){if(u.td)dk.td=JSON.parse(u.td);else delete dk.td}
 hRm(u.hx);
 const i=S.revlog.findIndex(x=>x.id===u.lid);if(u.log){const e=JSON.parse(u.log);if(i>=0)S.revlog[i]=e;else S.revlog.push(e)}else if(i>=0)S.revlog.splice(i,1);
 for(const [o,b] of u.sib){const s=n.c.find(x=>x.o===o);if(s){if(b)s.bur=b;else delete s.bur}}
 SQ.M.unshift(...u.rm);SQ.L=SQ.L.filter(x=>x[1]!==c);
 if(SQ.cur){const cc=SQ.cur[1];if(cc.st===1||cc.st===3)SQ.L.push(SQ.cur);else SQ.M.unshift(SQ.cur)}
 SQ.done=Math.max(0,SQ.done-1);if(u.g>1)SQ.ok=Math.max(0,SQ.ok-1);SQ.ms=Math.max(0,SQ.ms-u.ms);
 SQ.cur=[n,c];SQ.shown=false;SQ.t0=Date.now();SQ.typed='';SQ.tv=null;
 save('cards',5000);save('decks',5000);save('revlog',5000);save('hist',5000);sRender();toast('Resposta desfeita');
}
export function sSay(){
 if(!SQ||!SQ.cur||!('speechSynthesis' in window))return;
 const [n,c]=SQ.cur,o=dOpt(deckOf(n));if(!o.tts)return;
 if(sSide(SQ.cur)==='a'&&!SQ.shown)return;
 const txt=n.t==='c'&&!SQ.shown?String(n.f).replace(CZ,(m,k,a)=>+k===c.o?' … ':a):n.f;
 try{speechSynthesis.cancel();const v=new SpeechSynthesisUtterance(plain(txt).slice(0,500));v.lang=o.tts;const vo=speechSynthesis.getVoices().find(x=>x.lang.replace('_','-').toLowerCase().startsWith(o.tts.toLowerCase()));if(vo)v.voice=vo;v.rate=.95;speechSynthesis.speak(v)}catch(e){}
}
export function sMenu(){
 if(!SQ||!SQ.cur)return;const n=SQ.cur[0];
 $('#layer').innerHTML=sheet(`<h2>Este card</h2><div class="menu">${[['sedit','edit','Editar','E'],['sflag','hoje',n.fl?'Desmarcar':'Marcar para rever depois','*'],['sbury','left','Deixar para amanhã','-'],['ssusp','eyeoff','Suspender (não mostrar mais)','@'],['sinfo','info','Detalhes do card','I'],['sdel','x','Excluir card','']].map(([a,i,l,k])=>`<button class="nv" type="button" data-act="${a}">${ic(i)}<span class="lb">${l}</span>${k?`<kbd>${k}</kbd>`:''}</button>`).join('')}</div>`,'Ações do card');
}
export function sAct(a){
 if(!SQ||!SQ.cur)return;const [n,c]=SQ.cur,day=sday();
 if(a==='sedit'){openCardForm(n.id);return}
 if(a==='sinfo'){sInfo(n.id,c.o);return}
 closeLayer();
 if(a==='sflag'){n.fl=n.fl?0:1;if(!n.fl)delete n.fl;save('cards',5000);sRender();toast(n.fl?'Card marcado. Veja depois em Cards › Marcados.':'Marca tirada');return}
 if(a==='sbury'){const old=n.c.map(x=>x.bur);n.c.forEach(x=>{x.bur=day});save('cards',5000);const cur=SQ.cur;sNext();toast('Volta amanhã',()=>{n.c.forEach((x,i)=>{if(old[i])x.bur=old[i];else delete x.bur});save('cards');if(SQ){if(SQ.cur)SQ.M.unshift(SQ.cur);SQ.cur=cur;SQ.shown=false;sRender()}});return}
 if(a==='ssusp'){c.susp=1;save('cards',5000);const cur=SQ.cur;sNext();toast('Card suspenso. Para trazer de volta: Cards › Suspensos.',()=>{delete c.susp;save('cards');if(SQ){if(SQ.cur)SQ.M.unshift(SQ.cur);SQ.cur=cur;SQ.shown=false;sRender()}});return}
 if(a==='sdel'){const i=S.cards.indexOf(n);if(i<0)return;S.cards.splice(i,1);save('cards',5000);const cur=SQ.cur;sNext();toast('Card excluído',()=>{S.cards.splice(i,0,n);save('cards');if(SQ){if(SQ.cur)SQ.M.unshift(SQ.cur);SQ.cur=cur;SQ.shown=false;sRender()}});return}
}
export function sClose(pop){
 if(!SQ)return;try{speechSynthesis.cancel()}catch(e){}
 if(!pop&&history.state&&history.state.study)safeBack();
 SQ=null;const el=$('#study');if(el)el.innerHTML='';document.documentElement.classList.remove('studying');try{hTrim()}catch(e){}flushSaves();render();
}
export function sRemap(){
 if(!SQ)return;
 const f=x=>{const n=S.cards.find(y=>y.id===x[0].id),c=n&&(n.c||[]).find(y=>y.o===x[1].o);return c?[n,c]:null};
 SQ.L=SQ.L.map(f).filter(Boolean);SQ.M=SQ.M.map(f).filter(Boolean);SQ.undo=[];
 if(SQ.cur){SQ.cur=f(SQ.cur);if(!SQ.cur){sNext();return}}
 sRender();
}



// o que este arquivo executa ao abrir o app, na ordem original (chamado pelo main.js)
export function __init_estudos_sessao() {

}
