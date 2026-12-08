// Minha Vida · estudos-historico. Gerado a partir do app de arquivo único; veja docs/ARQUITETURA.md.
import { pad, ymd } from './base.js';
import { S } from './identidade.js';
import { fdy } from './banco.js';
import { save } from './armazenamento.js';
import { ddiff, fCl, fD0, fDn, fR, fSf, fSr, fSs, FW, sday, SGR, shuf } from './estudos-fsrs.js';
import { fEval, fOptFallback, HMIN } from '../../shared/fsrs-opt.ts';

export { fEval, HMIN };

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
/* Otimização do FSRS (Adam em 200 iterações): roda num Web Worker (fsrs-worker.ts) para nunca travar a interface.
   Se o ambiente não suportar Web Worker, cai no cálculo assíncrono em fatias (fOptFallback). */
export function fOpt(P, prog) {
  if (typeof Worker === 'undefined') return fOptFallback(P, prog);
  return new Promise((resolve, reject) => {
    let worker;
    try {
      worker = new Worker(new URL('./fsrs-worker.ts', import.meta.url), { type: 'module' });
    } catch {
      fOptFallback(P, prog).then(resolve, reject);
      return;
    }
    worker.onmessage = e => {
      const m = e.data || {};
      if (m.type === 'progress') { if (prog) prog(m.p); return; }
      worker.terminate();
      if (m.type === 'done') resolve(m.w);
      else reject(new Error(m.message || 'Erro ao ajustar os pesos do FSRS'));
    };
    worker.onerror = () => {
      worker.terminate();
      // Se o worker falhar ao carregar, tenta o fallback antes de desistir
      fOptFallback(P, prog).then(resolve, reject);
    };
    worker.postMessage({ P });
  });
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
