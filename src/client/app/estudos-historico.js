// Minha Vida · estudos-historico. Gerado a partir do app de arquivo único; veja docs/ARQUITETURA.md.
import { pad, ymd } from './base.js';
import { S } from './identidade.js';
import { fdy } from './banco.js';
import { save } from './armazenamento.js';
import { ddiff, fCl, fD0, FDEC, fDn, FFAC, fR, fSf, fSr, fSs, FW, sday, SGR, shuf } from './estudos-fsrs.js';

/* ---------- histórico de cada resposta e ajuste do FSRS ao seu jeito ----------
   S.hist tem um item por card: {id:'nota.o', h:['tttttt3',...]}. Cada resposta são 7 letras: o momento (segundos desde
   2024, base 36) e a nota (1 Errei, 2 Difícil, 3 Bom, 4 Fácil; 0 = o card recomeçou do zero). p:1 marca card que já tinha
   revisões antes de o app guardar o histórico: esse trecho não serve para o ajuste. O item '_w' guarda os pesos ajustados. */
const H0=1704067200;
const hEnc=(ts,g)=>Math.max(0,Math.floor(ts/1000)-H0).toString(36).padStart(6,'0')+g;
export const hTs=e=>(parseInt(e.slice(0,6),36)+H0)*1000;
export const hOk=e=>typeof e==='string'&&e.length===7;
export function hAdd(n,c,g,ts){
 const id=n.id+'.'+c.o;let it=S.hist.find(x=>x.id===id),nu=false;
 if(!it){it={id,h:[]};if((c.reps||0)>0)it.p=1;S.hist.push(it);nu=true}
 if(!Array.isArray(it.h))it.h=[];
 const e=hEnc(ts,g);it.h.push(e);return {id,e,nu};
}
export function hRm(x){
 if(!x)return;const i=S.hist.findIndex(y=>y.id===x.id);if(i<0)return;
 const it=S.hist[i],j=(it.h||[]).lastIndexOf(x.e);if(j>=0)it.h.splice(j,1);if(x.nu&&!it.h.length)S.hist.splice(i,1);
}
const rhItem=(n,c)=>S.hist.find(x=>x.id===n.id+'.'+c.o)||null;
/* trechos de um card: cada um começa num card novo; ok=false no primeiro se o card já tinha revisões antes */
function hSegs(it){
 const E=(it.h||[]).filter(hOk).slice().sort(),out=[];let cur={ok:!it.p,r:[]};
 for(const e of E){const g=+e[6];if(g===0){if(cur.r.length)out.push(cur);cur={ok:true,r:[]};continue}if(g>=1&&g<=4)cur.r.push([g,hTs(e)])}
 if(cur.r.length)out.push(cur);
 return out;
}
/* pesos em uso: os ajustados ao seu histórico, se houver */
export function wNow(){const x=S.hist.find(i=>i&&i.id==='_w');return x&&Array.isArray(x.w)&&x.w.length===19&&x.w.every(v=>Number.isFinite(v))?x.w:FW}
export const wInfo=()=>{const x=S.hist.find(i=>i&&i.id==='_w');return x&&Array.isArray(x.w)&&x.w.length===19?x:null};

/* junta as sequências completas num formato compacto: nota e dias desde a resposta anterior (0 = mesmo dia de estudo) */
export var hVer=0,hCnt=null;
export function hCount(){if(!hCnt||hCnt.src!==S.hist||hCnt.v!==hVer)hCnt={src:S.hist,v:hVer,m:hPack(null).m};return hCnt.m}
export function hPack(keep,cap){
 let seqs=[];
 for(const it of S.hist){
  if(!it||typeof it.id!=='string'||it.id[0]==='_'||(keep&&!keep(it)))continue;
  for(const sg of hSegs(it))if(sg.ok&&sg.r.length>1){const r=[];let pd=null;for(const [g,ts] of sg.r){const d=sday(ts);r.push([g,pd?ddiff(pd,d):0]);pd=d}seqs.push(r)}
 }
 let m=0;const cnt=r=>r.reduce((s,x,i)=>s+(i&&x[1]>=1?1:0),0);for(const r of seqs)m+=cnt(r);
 if(cap&&m>cap){shuf(seqs);let k=0,i=0;for(;i<seqs.length&&k<cap;i++)k+=cnt(seqs[i]);seqs=seqs.slice(0,i);m=k}
 let n=0;for(const r of seqs)n+=r.length;
 const G=new Uint8Array(n),T=new Float64Array(n),St=new Uint32Array(seqs.length+1);let k=0;
 seqs.forEach((r,i)=>{St[i]=k;for(const [g,el] of r){G[k]=g;T[k]=el;k++}});St[seqs.length]=k;
 return {G,T,St,ns:seqs.length,m};
}
/* perda média (entropia cruzada) da previsão de lembrar nas revisões com 1 dia ou mais de intervalo.
   Segue exatamente as contas de sched(), para que o ajuste valha para o agendamento. */
function fLoss(w,P,each){
 const {G,T,St,ns}=P,d4=w[7]*fD0(4,w),e8=Math.exp(w[8]);let L=0,m=0;
 for(let i=0;i<ns;i++){
  const a=St[i],b=St[i+1];let g=G[a],s=Math.min(36500,Math.max(.1,w[g-1])),d=fCl(fD0(g,w));
  for(let k=a+1;k<b;k++){
   g=G[k];const el=T[k];
   if(el<1)s=s*Math.exp(w[17]*(g-3+w[18]));
   else{
    const r=Math.pow(1+FFAC*el/s,FDEC),rc=r<1e-4?1e-4:r>.9999?.9999:r;
    L-=g>1?Math.log(rc):Math.log(1-rc);m++;if(each)each(r,g>1?1:0);
    s=g===1?Math.min(s,w[11]*Math.pow(d,-w[12])*(Math.pow(s+1,w[13])-1)*Math.exp(w[14]*(1-r))):s*(e8*(11-d)*Math.pow(s,-w[9])*(Math.exp(w[10]*(1-r))-1)*(g===2?w[15]:1)*(g===4?w[16]:1)+1);
   }
   d=fCl(d4+(1-w[7])*(d-w[6]*(g-3)*(10-d)/9));
   s=Math.min(36500,Math.max(.05,s));
  }
 }
 return m?L/m:0;
}
/* a mesma perda com o gradiente exato (derivada de cada peso), voltando pela sequência de cada card */
function fGrad(w,P){
 const {G,T,St,ns}=P,gw=new Float64Array(19),e8=Math.exp(w[8]),e5=Math.exp(3*w[5]),d4=w[7]*(w[4]-e5+1);
 let mx=1;for(let i=0;i<ns;i++)mx=Math.max(mx,St[i+1]-St[i]);
 const s_=new Float64Array(mx),d_=new Float64Array(mx),r_=new Float64Array(mx),q_=new Float64Array(mx),f_=new Uint8Array(mx);
 let L=0,m=0;
 for(let i=0;i<ns;i++){
  const a=St[i],b=St[i+1],n=b-a,g0=G[a],w0=w[g0-1];let s=Math.min(36500,Math.max(.1,w0)),u0=w[4]-Math.exp(w[5]*(g0-1))+1,d=fCl(u0);
  /* ida: guarda o estado antes de cada resposta. f: 1 mesmo dia, 2 revisão; +4 s cortado no limite; +8 d cortado; +16 esqueceu e caiu no limite min(s) */
  for(let j=1;j<n;j++){
   const k=a+j,g=G[k],el=T[k];s_[j]=s;d_[j]=d;let fl,sn;
   if(el<1){fl=1;sn=s*Math.exp(w[17]*(g-3+w[18]))}
   else{fl=2;const r=Math.pow(1+FFAC*el/s,FDEC),rc=r<1e-4?1e-4:r>.9999?.9999:r;r_[j]=r;L-=g>1?Math.log(rc):Math.log(1-rc);m++;
    if(g===1){const sf=w[11]*Math.pow(d,-w[12])*(Math.pow(s+1,w[13])-1)*Math.exp(w[14]*(1-r));q_[j]=sf;if(sf<s)sn=sf;else{sn=s;fl|=16}}
    else{const Q=e8*(11-d)*Math.pow(s,-w[9])*(Math.exp(w[10]*(1-r))-1)*(g===2?w[15]:g===4?w[16]:1);q_[j]=Q;sn=s*(Q+1)}}
   const u=d4+(1-w[7])*(d-w[6]*(g-3)*(10-d)/9);if(u<1||u>10)fl|=8;d=fCl(u);
   if(sn<.05||sn>36500)fl|=4;s=Math.min(36500,Math.max(.05,sn));f_[j]=fl;
  }
  /* volta: Sb e Db são as derivadas da perda em relação a s e d depois da resposta j */
  let Sb=0,Db=0;
  for(let j=n-1;j>=1;j--){
   const k=a+j,g=G[k],el=T[k],fl=f_[j],sp=s_[j],dp=d_[j];
   const S1=fl&4?0:Sb,U=fl&8?0:Db;
   const du_dd=(1-w[7])*(1+w[6]*(g-3)/9);
   gw[7]+=U*((w[4]-e5+1)-(dp-w[6]*(g-3)*(10-dp)/9));gw[6]+=U*(1-w[7])*(-(g-3)*(10-dp)/9);gw[4]+=U*w[7];gw[5]+=U*w[7]*(-3*e5);
   let Sin=0,Din=U*du_dd;
   if(fl&1){const E=Math.exp(w[17]*(g-3+w[18]));Sin=S1*E;gw[17]+=S1*sp*E*(g-3+w[18]);gw[18]+=S1*sp*E*w[17]}
   else{
    const r=r_[j],y=g>1?1:0,cl=r<1e-4||r>.9999;let Rb=cl?0:(y?-1/r:1/(1-r));
    const base=1+FFAC*el/sp,dr_ds=FDEC*Math.pow(base,FDEC-1)*(-FFAC*el/(sp*sp));
    if(g===1){
     if(fl&16)Sin=S1;
     else{const sf=q_[j],A=Math.pow(dp,-w[12]),C=Math.exp(w[14]*(1-r)),p13=Math.pow(sp+1,w[13]);
      gw[11]+=S1*A*(p13-1)*C;gw[12]+=S1*sf*(-Math.log(dp));gw[13]+=S1*w[11]*A*C*p13*Math.log(sp+1);gw[14]+=S1*sf*(1-r);
      Din+=S1*sf*(-w[12]/dp);Sin=S1*w[11]*A*C*w[13]*Math.pow(sp+1,w[13]-1);Rb+=S1*sf*(-w[14])}
    }else{
     const Q=q_[j],hg=g===2?w[15]:g===4?w[16]:1,e10=Math.exp(w[10]*(1-r)),K1=e8*(11-dp)*Math.pow(sp,-w[9]),K0=K1*hg;
     gw[8]+=S1*sp*Q;gw[9]+=S1*sp*Q*(-Math.log(sp));gw[10]+=S1*sp*K0*e10*(1-r);if(g===2)gw[15]+=S1*sp*K1*(e10-1);else if(g===4)gw[16]+=S1*sp*K1*(e10-1);
     Din+=S1*sp*(-Q/(11-dp));Sin=S1*(Q+1-w[9]*Q);Rb+=S1*sp*K0*e10*(-w[10]);
    }
    Sin+=Rb*dr_ds;
   }
   Sb=Sin;Db=Din;
  }
  if(w0>=.1&&w0<=36500)gw[g0-1]+=Sb;
  if(u0>=1&&u0<=10){gw[4]+=Db;gw[5]+=Db*(-(g0-1)*Math.exp(w[5]*(g0-1)))}
 }
 if(m)for(let i=0;i<19;i++)gw[i]/=m;
 return {loss:m?L/m:0,g:gw};
}
/* erro de previsão: agrupa as previsões em faixas e compara com o quanto você acertou de fato (como o RMSE do FSRS) */
export function fEval(w,P){
 const B=Array.from({length:20},()=>[0,0,0]);
 const loss=fLoss(w,P,(r,y)=>{const b=B[Math.min(19,Math.floor(r*20))];b[0]+=r;b[1]+=y;b[2]++});
 let se=0,n=0;for(const [p,y,c] of B)if(c){se+=c*((p-y)/c)**2;n+=c}
 return {loss,rmse:n?Math.sqrt(se/n):0,n};
}
/* limites e espalhamento típico de cada peso entre usuários (para não fugir muito do padrão com poucos dados) */
const WLO=[.01,.01,.01,.01,1,.001,.001,.001,0,0,.001,.001,.001,.001,0,0,1,0,0];
const WHI=[100,100,100,100,10,4,4,.75,4.5,.8,3.5,5,.25,.9,4,1,6,2,2];
const WSD=[6.43,9.66,17.58,27.85,.57,.28,.6,.12,.39,.18,.33,.3,.09,.16,.57,.25,1.03,.31,.32];
export const HMIN=300;
/* Adam em unidades de "desvios do padrão" (cada peso anda na sua escala); a penalidade puxa para o padrão com poucos dados */
export async function fOpt(P,prog){
 const K=19,N=Math.max(1,P.m),z=new Float64Array(K),mo=new Float64Array(K),v=new Float64Array(K),T=200,lr0=.08;
 const zlo=WLO.map((x,i)=>(x-FW[i])/WSD[i]),zhi=WHI.map((x,i)=>(x-FW[i])/WSD[i]);
 const wOf=z=>FW.map((x,i)=>Math.min(WHI[i],Math.max(WLO[i],x+z[i]*WSD[i])));
 let t0=Date.now();
 for(let t=1;t<=T;t++){
  const R=fGrad(wOf(z),P),gr=new Float64Array(K);
  for(let i=0;i<K;i++)gr[i]=R.g[i]*WSD[i]+2*z[i]/N;
  const lr=lr0*(.08+.92*.5*(1+Math.cos(Math.PI*t/T)));
  for(let i=0;i<K;i++){mo[i]=.9*mo[i]+.1*gr[i];v[i]=.999*v[i]+.001*gr[i]*gr[i];z[i]-=lr*(mo[i]/(1-Math.pow(.9,t)))/(Math.sqrt(v[i]/(1-Math.pow(.999,t)))+1e-8);z[i]=Math.min(zhi[i],Math.max(zlo[i],z[i]))}
  if(Date.now()-t0>40){if(prog)prog(t/T);await new Promise(r=>setTimeout(r,0));t0=Date.now()}
 }
 return wOf(z).map(x=>Math.round(x*1e4)/1e4);
}
/* refaz estabilidade e dificuldade dos cards com histórico completo usando os pesos w (não mexe nas datas); devolve [card, s antigo, d antigo] */
export function hRecalc(w){
 const ch=[];const byId=new Map();for(const it of S.hist)if(it&&typeof it.id==='string'&&it.id[0]!=='_')byId.set(it.id,it);
 for(const n of S.cards)for(const c of n.c||[]){
  const it=byId.get(n.id+'.'+c.o);if(!it||!c.st)continue;
  const sg=hSegs(it),last=sg[sg.length-1];if(!last||!last.ok||last.r.length!==(c.reps||0))continue;
  let s=0,d=0,pd=null;
  for(const [g,ts] of last.r){const dd=sday(ts),el=pd?ddiff(pd,dd):0;
   if(!pd){s=Math.max(.1,w[g-1]);d=fCl(fD0(g,w))}
   else if(el<1){s=fSs(s,g,w);d=fDn(d,g,w)}
   else{const r=fR(el,s),s0=s;s=g===1?fSf(d,s0,r,w):fSr(d,s0,r,g,w);d=fDn(d,g,w)}
   s=Math.min(36500,Math.max(.05,s));pd=dd}
  if(s&&d){ch.push([c,c.s,c.d]);c.s=Math.round(s*1e4)/1e4;c.d=Math.round(d*1e4)/1e4}
 }
 return ch;
}
/* o histórico divide o mesmo limite de tamanho dos outros dados: se crescer demais, sai o mais antigo */
export function hTrim(){
 let j=JSON.stringify(S.hist).length;if(j<1.5e6)return;
 const live=new Set(S.cards.map(n=>n.id)),lv=x=>live.has(String(x.id).split('.')[0])?1:0,lt=x=>(x.h||[]).filter(hOk).sort().pop()||'';
 const L=S.hist.filter(x=>x&&String(x.id)[0]!=='_').sort((a,b)=>lv(a)-lv(b)||(lt(a)<lt(b)?-1:1)),drop=new Set();
 for(const x of L){if(j<1.3e6)break;drop.add(x);j-=JSON.stringify(x).length+1}
 S.hist=S.hist.filter(x=>!drop.has(x));save('hist');
}
/* respostas guardadas de um card, para os detalhes */
export function hHist(n,c){
 const it=rhItem(n,c);if(!it)return '';
 const E=(it.h||[]).filter(hOk).sort().reverse(),na=E.filter(e=>e[6]!=='0').length;if(!E.length)return '';
 return `<details class="shist"><summary>Respostas guardadas (${na})</summary>${E.slice(0,40).map(e=>{const g=+e[6],dt=new Date(hTs(e));return `<div class="prow"><span>${fdy(ymd(dt))}, ${pad(dt.getHours())}:${pad(dt.getMinutes())}</span><span${g?` style="color:var(--${SGR[g-1][1]})"`:''}>${g?SGR[g-1][0]:'Recomeçou do zero'}</span></div>`}).join('')}${it.p?'<p class="meta small">As respostas de antes de o app guardar o histórico não aparecem aqui.</p>':''}</details>`;
}



export function __set_hVer(v) { return (hVer = v); }

// o que este arquivo executa ao abrir o app, na ordem original (chamado pelo main.js)
export function __init_estudos_historico() {

}
