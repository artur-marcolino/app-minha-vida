// Minha Vida · investimentos. Gerado a partir do app de arquivo único; veja docs/ARQUITETURA.md.
import { MV } from '../api.js';
import { $, addDays, brl, esc, fdate, HIDE, MES, norm, pl, rel, today } from './base.js';
import { ic, ui } from './identidade.js';
import { daysBetween } from './google.js';
import { B, bankTotals, fdy, nextDue, Pb, relTime, up1 } from './banco.js';
import { route, sec } from './ajudantes.js';
import { render } from './zzz.js';
import { sheet } from './dialogos.js';

/* ---------- investimentos: imposto (IR e IOF) e previsão ----------
   IR regressivo sobre o rendimento: até 180 dias 22,5%; até 360, 20%; até 720, 17,5%; depois, 15%.
   IOF só nos primeiros 30 dias (tabela regressiva), cobrado antes do IR. A previsão usa o CDI de hoje ou a mediana
   do Boletim Focus para a Selic no fim de cada ano (CDI ≈ Selic − 0,10). Dias úteis aproximados (252 por ano). */
const IOFT=[96,93,90,86,83,80,76,73,70,66,63,60,56,53,50,46,43,40,36,33,30,26,23,20,16,13,10,6,3];
const irRate=d=>d<=180?.225:d<=360?.2:d<=720?.175:.15;
const iofRate=d=>d>=30?0:IOFT[Math.max(1,d)-1]/100;
const pct1=v=>(v*100).toLocaleString('pt-BR',{maximumFractionDigits:1})+'%';
const pct2=v=>(v*100).toLocaleString('pt-BR',{minimumFractionDigits:2,maximumFractionDigits:2})+'%';
export let RATES=null,invMode='hoje',ratesP=null;
/* (vai para __init_investimentos) */
function loadRates(){
 if(ratesP||!(window.MV&&MV.rates)||(RATES&&Date.now()-(RATES.em||0)<12*36e5))return;
 ratesP=MV.rates().then(r=>{if(!r||!(r.cdi>0))return;RATES=r;try{localStorage.setItem('minhavida.rates',JSON.stringify(r))}catch(e){}
  if(route()==='financas')render();invRefresh()}).catch(()=>{}).finally(()=>{ratesP=null});
}
function rateAt(kind,d){ // taxa anual (%) esperada na data d
 if(kind==='ipca'){const f=invMode==='focus'&&RATES.focus&&RATES.focus.ipca&&RATES.focus.ipca.anos;if(!f||!Object.keys(f).length)return RATES.ipca;const ys=Object.keys(f).sort(),y=d.slice(0,4);return f[y]!=null?f[y]:f[y<ys[0]?ys[0]:ys[ys.length-1]]}
 const t=today(),pts=[[t,RATES.cdi]],f=invMode==='focus'&&RATES.focus&&RATES.focus.selic&&RATES.focus.selic.anos;
 if(f)Object.keys(f).sort().forEach(y=>{const e=y+'-12-31';if(e>t)pts.push([e,f[y]-.1])});
 if(d<=pts[0][0])return pts[0][1];
 for(let i=1;i<pts.length;i++)if(d<=pts[i][0]){const[a,va]=pts[i-1],[b,vb]=pts[i];return va+(vb-va)*daysBetween(a,d)/Math.max(1,daysBetween(a,b))}
 return pts[pts.length-1][1];
}
const IDX_CDI=/^(CDI|DI|SELIC)$/;
const invEst=x=>!(IDX_CDI.test(x.idx||'')||x.idx==='IPCA'||x.fixa!=null);
function yearRate(x,d){ // rendimento anual (fração) do investimento na data d
 const c=rateAt('cdi',d)/100;
 if(x.idx==='IPCA')return (1+rateAt('ipca',d)/100)*(1+(x.fixa||0)/100)-1;
 if(IDX_CDI.test(x.idx||'')){if(x.pct==null&&x.fixa!=null)return (1+c)*(1+x.fixa/100)-1;return Math.pow(1+(Math.pow(1+c,1/252)-1)*(x.pct??100)/100,252)-1}
 if(x.fixa!=null)return x.fixa/100; // prefixado
 return c; // fundos e outros sem taxa informada: estimativa a 100% do CDI
}
function invNow(x){const d=x.em||today(),held=x.compra?daysBetween(x.compra,d):null,bruto=x.bruto??x.valor;
 return{d,bruto,iof:x.iof||0,ir:x.ir||0,liq:x.valor,irp:x.isento?0:held!=null?irRate(held):null,held,g:x.aplicado!=null?bruto-x.aplicado:null}}
function invTax(x,d,bruto){
 const held=x.compra?daysBetween(x.compra,d):null;
 if(x.aplicado!=null){const g=Math.max(0,bruto-x.aplicado),iof=x.isento||held==null?0:g*iofRate(held),irp=x.isento?0:irRate(held??721),ir=(g-iof)*irp;return{d,bruto,g,iof,ir,irp,liq:bruto-iof-ir,held}}
 // sem o valor aplicado (alguns fundos): parte do líquido de hoje e desconta 15% do que render daqui pra frente
 const base=x.bruto??x.valor,irp=x.isento?0:.15,ir=(x.ir||0)+Math.max(0,bruto-base)*irp;return{d,bruto,g:null,iof:x.iof||0,ir,irp,liq:bruto-(x.iof||0)-ir,held};
}
function invSeries(x,dates){ // dates em ordem, todas a partir da data da posição
 const base=x.bruto??x.valor;let f=1,cur=x.em||today();const out=[];
 for(const d of dates){
  while(cur<d){const n=Math.min(31,daysBetween(cur,d)),nx=addDays(cur,n);f*=Math.pow(1+yearRate(x,addDays(cur,n>>1)),n/365.25);cur=nx}
  out.push(invTax(x,d,base*f));
 }
 return out;
}
const invAtDate=(x,d)=>{const t0=x.em||today();if(x.venc&&d>x.venc)d=x.venc;return d<=t0?invNow(x):invSeries(x,[d])[0]};
function invData(x){
 if(!RATES)return null;
 const t0=x.em||today(),end=x.venc&&x.venc>t0?x.venc:addDays(t0,730),set=new Set(),add=d=>{if(d>t0&&d<=end)set.add(d)};
 const h0=x.compra?daysBetween(x.compra,t0):999;
 if(h0<30)for(let i=1;i<=30-h0;i+=2)add(addDays(t0,i));
 for(let d=addDays(t0,14);d<end;d=addDays(d,14))add(d);
 const bounds=x.compra&&!x.isento&&x.aplicado!=null?[[181,.2],[361,.175],[721,.15]].map(([n,p])=>({d:addDays(x.compra,n),p})).filter(b=>b.d>t0&&b.d<=end):[];
 bounds.forEach(b=>{add(addDays(b.d,-1));add(b.d)});add(end);
 const ds=[...set].sort(),now=invNow(x),pts=[now,...invSeries(x,ds)],at=d=>pts.find(p=>p.d===d);
 const ms=[{lb:'Hoje',...now}];
 bounds.forEach(b=>ms.push({lb:'IR cai para '+pct1(b.p),...at(b.d)}));
 const y1=addDays(today(),365);
 if(y1<end&&!bounds.some(b=>Math.abs(daysBetween(b.d,y1))<25))ms.push({lb:'Em 1 ano',...invAtDate(x,y1)});
 ms.push({lb:x.venc?'No vencimento':'Em 2 anos',...at(end)});
 ms.sort((a,b)=>a.d.localeCompare(b.d));
 return{pts,end,bounds,ms};
}
function portData(){
 if(!RATES||!B.inv.length)return null;
 const t=today(),last=B.inv.reduce((m,x)=>x.venc&&x.venc>m?x.venc:m,'');
 const end=last&&last>t?(daysBetween(t,last)>1826?addDays(t,1826):last):addDays(t,730),ds=[];
 for(let d=addDays(t,15);d<end;d=addDays(d,15))ds.push(d);
 ds.push(end);B.inv.forEach(x=>{if(x.venc&&x.venc>t&&x.venc<end)ds.push(x.venc)});
 const dates=[...new Set(ds)].sort();
 const per=B.inv.map(x=>{const t0=x.em||t,e=x.venc&&x.venc>t0?x.venc:null;return invSeries(x,dates.map(d=>e&&d>e?e:d<t0?t0:d))});
 const sum=k=>B.inv.reduce((a,x)=>a+(k==='liq'?x.valor:(x.bruto??x.valor)),0);
 const now={d:t,liq:sum('liq'),bruto:sum('bruto')};now.ir=now.bruto-now.liq;
 const pts=[now,...dates.map((d,i)=>{const liq=per.reduce((a,s)=>a+s[i].liq,0),bruto=per.reduce((a,s)=>a+s[i].bruto,0);return{d,liq,bruto,ir:bruto-liq}})];
 return{pts,end,dates};
}
/* gráfico de linha (um valor ao longo do tempo), com linha que segue o dedo/mouse e as setas do teclado */
const BRL0=new Intl.NumberFormat('pt-BR',{style:'currency',currency:'BRL',maximumFractionDigits:0});
const tickMoney=v=>HIDE?'•••':Math.abs(v)>=1e4?'R$ '+(v/1e3).toLocaleString('pt-BR',{maximumFractionDigits:1})+' mil':BRL0.format(v);
const niceStep=x=>{const p=Math.pow(10,Math.floor(Math.log10(x||1))),m=x/p;return (m<1.5?1:m<3?2:m<7?5:10)*p};
export function lineChart(el,pts,opt){
 const W=Math.max(260,Math.round(el.clientWidth)),H=W<480?200:230,L=14,R=W<480?56:66,T=18,Bm=26;
 const t0=Date.parse(pts[0].d),t1=Date.parse(pts[pts.length-1].d),span=Math.max(1,t1-t0);
 const G=opt.get||(p=>p.liq),FM=opt.fmt||brl,TK=opt.tick||tickMoney;let lo,hi,st;
 if(opt.lo!=null){lo=opt.lo;hi=opt.hi;st=opt.step||niceStep((hi-lo)/3)}else{const vs=pts.map(G).concat(opt.ref?[opt.ref.v]:[]);lo=Math.min(...vs);hi=Math.max(...vs);const pad=(hi-lo)*.1||hi*.02||1;lo-=pad;hi+=pad;st=niceStep((hi-lo)/3);lo=Math.floor(lo/st)*st;hi=Math.ceil(hi/st)*st}
 const X=d=>L+(Date.parse(d)-t0)/span*(W-L-R),Y=v=>T+(hi-v)/(hi-lo)*(H-T-Bm),f1=n=>n.toFixed(1);
 let s='';
 for(let v=lo;v<=hi+st/2;v+=st)s+=`<line class="cg" x1="${L}" x2="${W-R}" y1="${f1(Y(v))}" y2="${f1(Y(v))}"/><text class="cy cy-r" x="${W-R+8}" y="${f1(Y(v)+4)}">${TK(v)}</text>`;
 const n=W<480?3:4;
 for(let i=0;i<=n;i++){const d=new Date(t0+span*i/n),x=L+(W-L-R)*i/n;s+=`<text class="cxl" x="${f1(x)}" y="${H-6}" text-anchor="${i===0?'start':i===n?'end':'middle'}">${opt.xl?opt.xl(d):MES[d.getUTCMonth()].slice(0,3)+' '+String(d.getUTCFullYear()).slice(2)}</text>`}
 if(opt.ref)s+=`<line class="cref" x1="${L}" x2="${W-R}" y1="${f1(Y(opt.ref.v))}" y2="${f1(Y(opt.ref.v))}"/><text class="cl" x="${opt.ref.start?L+6:W-R-4}" y="${f1(Y(opt.ref.v)+(opt.ref.start?-6:14))}" text-anchor="${opt.ref.start?'start':'end'}">${opt.ref.label}</text>`;
 const line=pts.map((p,i)=>(i?'L':'M')+f1(X(p.d))+' '+f1(Y(G(p)))).join('');
 s+=`<path class="carea" d="${line}L${f1(X(pts[pts.length-1].d))} ${f1(Y(lo))}L${f1(X(pts[0].d))} ${f1(Y(lo))}Z"/><path class="cline" d="${line}"/>`;
 const e=pts[pts.length-1],xe=X(e.d);
 for(const m of opt.marks||[]){const p=pts.find(q=>q.d===m.d);if(!p)continue;const x=X(p.d),y=Y(G(p)),dx=xe-x,lo2=dx<120;s+=(dx>9?`<circle class="cm" cx="${f1(x)}" cy="${f1(y)}" r="4"/>`:'')+`${m.icon?`<svg class="hsvg cli" x="${f1((lo2?Math.min(x,W-R-22):x)-8)}" y="${f1(lo2?y+7:y-26)}" width="16" height="16" viewBox="0 0 24 24"><title>${m.label}</title>${m.icon}</svg>`:`<text class="cl" x="${f1(lo2?Math.min(x,W-R-22):x)}" y="${f1(lo2?y+20:y-11)}" text-anchor="middle">${m.label}</text>`}`}
 s+=`<circle class="cm" cx="${f1(X(e.d))}" cy="${f1(Y(G(e)))}" r="4"/><text class="cv" x="${f1(X(e.d)-8)}" y="${f1(Y(G(e))-11)}">${FM(G(e))}</text>`;
 s+=`<line class="cx" x1="0" x2="0" y1="${T}" y2="${H-Bm}"/><circle class="cdot" r="5" cx="0" cy="0"/><rect x="${L}" y="0" width="${W-L-R}" height="${H}" fill="transparent"/>`;
 const isMoney=opt.fmt==null||opt.fmt===brl;
 const ariaLbl=(HIDE&&isMoney)?'Gráfico de evolução (valores ocultos)':opt.label;
 const conclHtml=opt.concl?`<p class="hig-chart-concl">${esc(opt.concl)}</p>`:'';
 el.innerHTML=`${conclHtml}<div class="hig-chart-box"><svg width="${W}" height="${H}" viewBox="0 0 ${W} ${H}" tabindex="0" role="img" aria-label="${esc(ariaLbl)}">${s}</svg><div class="ctip" role="status" aria-live="polite" hidden></div></div>`;
 const svg=el.querySelector('svg'),tip=el.querySelector('.ctip'),cx=svg.querySelector('.cx'),cd=svg.querySelector('.cdot');let k=-1;
 const show=i=>{k=i;const p=pts[i],x=X(p.d),y=Y(G(p));cx.setAttribute('x1',x);cx.setAttribute('x2',x);cd.setAttribute('cx',x);cd.setAttribute('cy',y);svg.classList.add('on');
  tip.innerHTML=opt.tip(p);tip.hidden=false;const tw=tip.offsetWidth,th=tip.offsetHeight;tip.style.left=Math.min(W-tw,Math.max(0,x-tw/2))+'px';tip.style.top=(y-th-14<0?y+14:y-th-14)+'px'};
 const hide=()=>{k=-1;svg.classList.remove('on');tip.hidden=true};
 const near=px=>{let b=0,bd=1e9;pts.forEach((p,i)=>{const dd=Math.abs(X(p.d)-px);if(dd<bd){bd=dd;b=i}});return b};
 const mv=ev=>{const r=svg.getBoundingClientRect();show(near(ev.clientX-r.left))};
 svg.addEventListener('pointermove',mv);svg.addEventListener('pointerdown',mv);svg.addEventListener('pointerleave',hide);
 svg.addEventListener('focus',()=>show(pts.length-1));svg.addEventListener('blur',hide);
 svg.addEventListener('keydown',ev=>{if(ev.key!=='ArrowRight'&&ev.key!=='ArrowLeft')return;ev.preventDefault();ev.stopPropagation();show(Math.max(0,Math.min(pts.length-1,(k<0?pts.length-1:k)+(ev.key==='ArrowRight'?1:-1))))});
}
export const lk='<i class="lk"></i>';
const invTip=p=>`<b>${lk}${brl(p.liq)} líquido</b><span>${p.d===today()?'hoje':fdy(p.d)}</span><span>bruto ${brl(p.bruto)}${p.irp!=null?' · IR '+pct1(p.irp):''}${p.iof>0.005?' + IOF':''}</span>`;
const modeBox=()=>{
 if(!RATES)return `<p class="meta">${window.MV&&MV.rates?'Buscando o CDI no Banco Central…':'A previsão precisa do app instalado (ele busca o CDI no Banco Central).'}</p>`;
 const fs=RATES.focus&&RATES.focus.selic,anos=fs&&Object.entries(fs.anos).sort().filter(([y])=>y>=today().slice(0,4)).slice(0,3);
 const txt=invMode==='focus'&&anos&&anos.length?`Boletim Focus de ${fdy(fs.data)}: Selic de ${anos.map(([y,v])=>pct2(v/100)+' no fim de '+y).join(', ')}.`:`CDI de ${pct2(RATES.cdi/100)} ao ano (Banco Central${RATES.cdiEm?', '+fdy(RATES.cdiEm):''}), mantido até o fim.`;
 return `<div class="seg" role="group" aria-label="Previsão com"><button type="button" data-act="invmode" data-v="hoje" aria-pressed="${invMode==='hoje'}">CDI de hoje</button><button type="button" data-act="invmode" data-v="focus" aria-pressed="${invMode==='focus'}" ${fs?'':'disabled'}>Projeção do mercado</button></div><p class="meta tight">${txt}</p>`;
};
const msRow=m=>`<div class="row"><div class="grow"><span class="ttl">${m.lb}</span><div class="meta">${m.lb==='Hoje'?(m.d===today()?'hoje':'posição de '+fdy(m.d)):fdy(m.d)}${m.irp!=null?' · IR '+pct1(m.irp):''}${m.iof>0.005?' + IOF '+brl(m.iof):''}</div></div><div class="rt"><span class="money">${brl(m.liq)}</span><span class="meta">bruto ${brl(m.bruto)}</span></div></div>`;
function invBody(x){
 const now=invNow(x),D=invData(x),t=today();
 const chips=[x.sub||x.tipo,x.taxa,x.isento?'Isento de IR':'',x.liq?(x.liq<=t?'Liquidez diária':'Resgate a partir de '+fdy(x.liq)):'',/^(CDB|LCI|LCA|LC|RDB|LIG)$/.test(x.sub)?'Garantia do FGC':''].filter(Boolean);
 const info=[x.emissor&&!norm(x.nome).includes(norm(x.emissor))?esc(x.emissor):'',x.compra?`aplicado em ${fdy(x.compra)} (há ${daysBetween(x.compra,t)} dias)`:'',x.venc?`vence em ${fdy(x.venc)} (daqui a ${daysBetween(t,x.venc)} dias)`:''].filter(Boolean).join(' · ');
 const tax=now.ir+now.iof;
 let h=`<h2>${esc(x.nome)}</h2><div class="chips">${chips.map(c=>`<span class="chip">${esc(c)}</span>`).join('')}</div>${info?`<p class="meta tight">${info}</p>`:''}
 <div class="figs sm">${x.aplicado!=null?`<div class="fig"><div class="k">Aplicado</div><div class="v">${brl(x.aplicado)}</div></div>`:''}<div class="fig"><div class="k">Bruto hoje</div><div class="v">${brl(now.bruto)}</div></div><div class="fig"><div class="k">IR${now.iof>0.005?' + IOF':''}${now.irp!=null?' ('+pct1(now.irp)+')':''}</div><div class="v">−${brl(tax)}</div></div><div class="fig"><div class="k">Líquido hoje</div><div class="v">${brl(now.liq)}</div></div></div>`;
 if(now.g!=null)h+=`<p class="meta tight">Rendeu ${brl(now.liq-x.aplicado)} líquido até agora (${pct2((now.liq-x.aplicado)/x.aplicado)}).${now.iof>0.005?' Nos primeiros 30 dias o IOF come boa parte do rendimento; depois ele zera.':''}</p>`;
 h+=`<h3 class="sh">Previsão</h3>`+modeBox();
 if(D){
  const e=D.ms[D.ms.length-1],nb=D.bounds[0];
  h+=`<div class="chart"></div>`;
  if(x.aplicado!=null){const gl=e.liq-x.aplicado,days=Math.max(1,e.held??daysBetween(x.compra||t,e.d)),aa=Math.pow(e.liq/x.aplicado,365.25/days)-1;
   h+=`<p class="meta m0">${x.venc?'No vencimento':'Em 2 anos'} (${fdy(e.d)}): <b class="hl">${brl(e.liq)}</b> líquido, ${brl(gl)} a mais do que você aplicou (${pct2(gl/x.aplicado)}; ${pct2(aa)} ao ano, já sem IR).</p>`}
  h+=`<div class="rows">${D.ms.map(msRow).join('')}</div>`;
  if(nb)h+=`<p class="meta tip">Se resgatar antes de ${fdy(nb.d)}, o IR é de ${pct1(irRate(daysBetween(x.compra,addDays(nb.d,-1))))} sobre o rendimento. A partir desse dia cai para ${pct1(nb.p)}${D.bounds.length>1?`, e continua caindo até 15% depois de 2 anos`:''}.</p>`;
  h+=`<p class="meta small">Previsão, não garantia. ${invEst(x)?'Este investimento não informa a taxa: a conta supõe 100% do CDI. ':''}Considera o IR pela tabela regressiva${x.aplicado!=null?' e o IOF dos primeiros 30 dias':''}, com dias úteis aproximados. Os valores de hoje vêm da corretora pela Pluggy.</p>`;
 }
 return h;
}
function portBody(){
 const D=portData(),t=today(),L=B.inv,now=L.reduce((a,x)=>a+x.valor,0);
 let h=`<h2>Previsão da carteira</h2><p class="meta tight">${L.length} ${pl(L.length,'investimento')} · valores líquidos, já descontado o IR</p>`+modeBox();
 if(D){
  const y1={liq:L.reduce((a,x)=>a+invAtDate(x,addDays(t,365)).liq,0)},e=D.pts[D.pts.length-1];
  h+=`<div class="figs sm"><div class="fig"><div class="k">Hoje</div><div class="v">${brl(now)}</div></div><div class="fig"><div class="k">Em 1 ano</div><div class="v">${brl(y1.liq)}</div></div><div class="fig"><div class="k">Em ${fdy(e.d)}</div><div class="v">${brl(e.liq)}</div></div></div><div class="chart"></div>`;
 }
 h+=`<div class="rows">${L.map(x=>{const v=RATES?invAtDate(x,x.venc||addDays(t,730)):null;return `<button type="button" class="row ibtn" data-act="inv" data-id="${esc(x.id)}"><div class="grow"><span class="ttl">${esc(x.nome)}</span><div class="meta">${esc([x.taxa,x.venc?'vence '+fdy(x.venc):''].filter(Boolean).join(' · '))}</div></div><div class="rt"><span class="money">${brl(x.valor)}</span>${v?`<span class="meta">${x.venc?'no vencimento':'em 2 anos'} ${brl(v.liq)}</span>`:''}</div></button>`}).join('')}</div>`;
 h+=`<p class="meta small">Previsão, não garantia. Depois que um investimento vence, a conta considera o dinheiro parado (sem reinvestir). Toque num investimento para ver o detalhe.</p>`;
 return h;
}
export function openInv(id){
 loadRates();
 if(id!=='*'&&!B.inv.some(v=>v.id===id))return;
 const nm=id==='*'?'Previsão da carteira':(B.inv.find(v=>v.id===id)||{}).nome;
 $('#layer').innerHTML=sheet(`<div class="invd" data-inv="${esc(id)}">${id==='*'?portBody():invBody(B.inv.find(v=>v.id===id))}</div>`,nm,'div','','wide');
 requestAnimationFrame(drawInv);
}
export function invRefresh(){const el=$('.invd');if(!el)return;const id=el.dataset.inv,x=B.inv.find(v=>v.id===id);if(id!=='*'&&!x)return;el.innerHTML=id==='*'?portBody():invBody(x);drawInv()}
function drawInv(){
 const el=$('.invd'),c=el&&el.querySelector('.chart');if(!c)return;
 const id=el.dataset.inv;
 if(id==='*'){const D=portData();if(D)lineChart(c,D.pts,{label:'Valor líquido previsto da carteira até '+fdy(D.end),tip:p=>`<b>${lk}${brl(p.liq)} líquido</b><span>${p.d===today()?'hoje':fdy(p.d)}</span><span>bruto ${brl(p.bruto)} · IR ${brl(p.ir)}</span>`});return}
 const x=B.inv.find(v=>v.id===id),D=x&&invData(x);if(!D)return;
 lineChart(c,D.pts,{label:'Valor líquido previsto de '+x.nome+' até '+fdy(D.end),ref:x.aplicado!=null?{v:x.aplicado,label:'aplicado'}:null,marks:D.bounds.map(b=>({d:b.d,label:'IR '+pct1(b.p)})),tip:invTip});
}
let invRT;/* (vai para __init_investimentos) */
export function invSec(){
 const L=B.inv;if(!L.length)return '';
 loadRates();
 const tot=L.reduce((a,x)=>a+(+x.valor||0),0),ap=L.filter(x=>x.aplicado!=null),gan=ap.reduce((a,x)=>a+x.valor-x.aplicado,0),sh=ui.invAll?L:L.slice(0,6);
 const y1=RATES?L.reduce((a,x)=>a+invAtDate(x,addDays(today(),365)).liq,0):null;
 const figs=`<div class="figs pat sm"><div class="fig"><div class="k">Líquido hoje</div><div class="v">${brl(tot)}</div></div>${ap.length?`<div class="fig"><div class="k">Já rendeu</div><div class="v${!HIDE&&gan<0?' neg':''}">${HIDE?brl(0):(gan<0?'−':'+')+brl(Math.abs(gan))}</div></div>`:''}${y1!=null?`<div class="fig"><div class="k">Em 1 ano</div><div class="v">${brl(y1)}</div></div>`:''}</div>`;
 const rows=sh.map(x=>{const g=x.aplicado!=null?x.valor-x.aplicado:null;const meta=[x.sub||x.tipo,x.taxa,x.emissor&&!norm(x.nome).includes(norm(x.emissor))?x.emissor:'',x.venc?'vence '+fdy(x.venc):''].filter(Boolean).join(' · ');
  return `<button type="button" class="row ibtn fn-row-in" data-act="inv" data-id="${esc(x.id)}"><div class="grow"><span class="ttl">${esc(x.nome)}</span><div class="meta">${esc(meta)}</div></div><div class="rt"><span class="money">${brl(x.valor)}</span>${g!=null&&Math.abs(g)>=0.01?`<span class="meta${!HIDE&&g<0?' neg':''}">${HIDE?brl(0):(g<0?'−':'+')+brl(Math.abs(g))}</span>`:''}</div></button>`}).join('');
 return sec('Investimentos',`<button type="button" class="hj-act" data-act="inv" data-id="*">${ic('trend')}Previsão</button>`,figs+`<div class="limpo-list">${rows}</div>`+(L.length>sh.length?`<button type="button" class="limpo-text-btn" data-act="invall">Mostrar todos (${L.length})</button>`:'')+'<p class="meta fn-note">Valores líquidos, já sem IR e IOF. Toque num investimento para ver imposto, liquidez e previsão.</p>','gold','fn-sec');
}
export function cardBillsSec(){
 const cards=B.acc.filter(a=>a.tipo==='cartao');if(!cards.length)return '';
 const t=today();
 const body=cards.map(c=>{
  const hist=B.bills.filter(b=>b.contaId===c.id).slice(0,ui.billAll?12:4);
  const fe=nextDue(c.fechamento),ve=nextDue(c.vencimento),when=[fe?'fecha '+rel(fe):'',ve?'vence '+rel(ve):''].filter(Boolean).join(' · ');
  const open=c.saldo!=null?`<div class="row fn-row-in"><div class="grow"><span class="ttl">Fatura aberta</span><div class="meta">${when||'em andamento'} · atual</div></div><span class="money">${brl(c.saldo)}</span></div>`:'';
  return (cards.length>1?`<p class="meta fn-sub-h">${esc(c.nome)}${c.final?' · final '+esc(c.final):''}</p>`:'')+`<div class="limpo-list">${open}${hist.map(b=>{
   const paid=b.total>0&&b.pago>=b.total-0.01,st=paid?'paga':b.venc>=t?`vence ${rel(b.venc)}`:'';
   const sub=[`${b.venc>=t?'vence':'venceu'} ${fdate(b.venc)}`,b.minimo&&!paid?'mínimo '+brl(b.minimo):'',st].filter(Boolean).join(' · ');
   return `<div class="row fn-row-in"><div class="grow"><span class="ttl">${up1(MES[+b.venc.slice(5,7)-1])}${b.venc.slice(0,4)!==t.slice(0,4)?' '+b.venc.slice(0,4):''}</span><div class="meta">${sub}</div></div><span class="money${paid?' paid':''}">${brl(b.total)}</span></div>`}).join('')}</div>`;
 }).join('');
 const more=!ui.billAll&&cards.some(c=>B.bills.filter(b=>b.contaId===c.id).length>4)?'<button type="button" class="limpo-text-btn" data-act="billall">Ver faturas antigas</button>':'';
 return sec('Faturas do cartão','',body+more,'gold','fn-sec');
}
export function bankCard(){
 const bad=B.con.filter(c=>c.status&&!/^(UPDATED|UPDATING)$/.test(c.status));
 const accs=B.acc.map(a=>`<div class="acc"><div class="acc-l"><div class="k">${ic(a.tipo==='cartao'?'card':'bank')}<span>${esc(a.nome)}${a.final?' · final '+esc(a.final):''}</span></div><div class="meta">${a.tipo==='cartao'?'Fatura atual'+(nextDue(a.vencimento)?' · vence '+rel(nextDue(a.vencimento)):'')+(a.disponivel!=null?' · disponível '+brl(a.disponivel):''):'Saldo em conta'}</div></div><div class="v${!HIDE&&a.tipo==='conta'&&a.saldo<0?' neg':''}">${a.saldo!=null?brl(a.saldo):'—'}</div></div>`).join('');
 const btn=(MV.me()||{}).bank?`<button type="button" class="hj-act" data-act="psync" ${Pb.st==='sync'?'disabled':''}>${ic('sync')}${Pb.st==='sync'?'Sincronizando…':'Sincronizar'}</button>`:'';
 const info=Pb.st==='err'?`<span class="warn">${esc(Pb.msg)}</span>`:B.err?`<span class="warn">A última busca no banco falhou: ${esc(B.err)}</span>`:B.at?(()=>{const pAt=Math.max(0,...B.con.map(c=>Date.parse(c.atualizadoEm)||0));const r=relTime(pAt);return B.v===2&&pAt?`Atualiza sozinho. Dados do banco atualizados ${/^\d/.test(r)?'em '+r:r}, pela Pluggy (Open Finance).`:`Sincronizado ${relTime(B.at)} pela Pluggy (Open Finance)`})():'Conecte seu banco pela Pluggy: os lançamentos e o saldo entram sozinhos.';
 const t=bankTotals(),inv=B.inv.length>0;
 const figs=B.acc.length?`<div class="figs pat"><div class="fig"><div class="k">Patrimônio</div><div class="v${!HIDE&&t.p<0?' neg':''}">${brl(t.p)}</div></div><div class="fig"><div class="k">Em conta</div><div class="v">${brl(t.c)}</div></div>${inv?`<div class="fig"><div class="k">Investido</div><div class="v">${brl(t.i)}</div></div>`:''}${t.k?`<div class="fig"><div class="k">Fatura do cartão</div><div class="v">${HIDE?brl(0):'−'+brl(t.k)}</div></div>`:''}</div>`:'';
 return sec('Banco',btn,`${figs}${accs?`<div class="bank" style="--n:${Math.max(3,Math.min(4,B.acc.length))}">${accs}</div>`:''}${bad.map(c=>`<p class="meta warn mb-2">A conexão ${esc(c.banco||'do banco')} precisa ser renovada na Pluggy${c.erro?': '+esc(c.erro):''}.</p>`).join('')}<p class="meta fn-note">${info}</p>`,'gold','fspan fn-sec');
}
export function bankAlertsHtml(){
 const msgs=[];
 if(Pb.st==='err')msgs.push(Pb.msg||'Não consegui falar com o servidor da Pluggy agora.');
 else if(B.err)msgs.push(`A última busca no banco falhou: ${B.err}`);
 for(const c of B.con){
  if(c.status&&!/^(UPDATED|UPDATING)$/.test(c.status)){
   msgs.push(`A conexão ${c.banco||'do banco'} precisa ser renovada na Pluggy${c.erro?': '+c.erro:''}.`);
  }
 }
 if(!msgs.length)return '';
 return `<div class="fn-avisos" role="status">${msgs.map(m=>`<p class="fn-aviso">${esc(m)}</p>`).join('')}</div>`;
}
export function cardDueItems(){
 const cards=B.acc.filter(a=>a.tipo==='cartao'&&a.saldo!=null);
 return cards.map(a=>({
  kind:'card',
  due:nextDue(a.vencimento),
  card:a,
  label:cards.length>1?`Fatura · ${a.nome}`:'Fatura do cartão'
 }));
}
export function patrimonioSec(){
 if(!B.acc.length&&!B.inv.length)return '';
 if(B.inv.length)loadRates();
 const tot=bankTotals(),open=!!ui.finPat;
 let body='';
 if(open){
  const isErr=Pb.st==='err'||!!B.err;
  const infoTxt=Pb.st==='err'
   ?(Pb.msg||'Não consegui falar com o servidor da Pluggy agora.')
   :B.err
    ?`A última busca no banco falhou: ${B.err}`
    :B.at
     ?(()=>{
        const pAt=Math.max(0,...B.con.map(c=>Date.parse(c.atualizadoEm)||0));
        const r=relTime(pAt);
        return B.v===2&&pAt
         ?`Banco atualizado ${/^\d/.test(r)?'em '+r:r}`
         :`Banco sincronizado ${relTime(B.at)}`;
       })()
     :'Conecte seu banco pela Pluggy para o saldo entrar sozinho.';
  const bad=B.con.filter(c=>c.status&&!/^(UPDATED|UPDATING)$/.test(c.status));
  const badHtml=bad.map(c=>`<p class="fn-pat-meta is-err">${esc(`A conexão ${c.banco||'do banco'} precisa ser renovada na Pluggy${c.erro?': '+c.erro:''}.`)}</p>`).join('');
  const contas=B.acc.filter(a=>a.tipo!=='cartao').map(a=>`<div class="fn-row"><span class="fn-ic-slot" aria-hidden="true">${ic('bank')}</span><span class="fn-ttl">${esc(a.nome)}${a.final?' · '+esc(a.final):''}</span><span class="fn-val fn-num${!HIDE&&a.saldo!=null&&a.saldo<0?' neg':''}">${a.saldo!=null?brl(a.saldo):'—'}</span></div>`).join('');
  const cartoes=B.acc.filter(a=>a.tipo==='cartao').map(a=>{
   const val=a.saldo==null?'—':HIDE?brl(a.saldo):(+a.saldo>0?`− ${brl(a.saldo)}`:brl(a.saldo));
   return `<div class="fn-row"><span class="fn-ic-slot" aria-hidden="true">${ic('card')}</span><span class="fn-ttl">Fatura atual · ${esc(a.nome)}</span><span class="fn-val fn-num">${val}</span></div>`;
  }).join('');
  const invs=B.inv.map(x=>`<button type="button" class="fn-row fn-inv-row" data-act="inv" data-id="${esc(x.id)}"><span class="fn-ic-slot" aria-hidden="true">${ic('trend')}</span><span class="fn-ttl">${esc(x.nome)}</span><span class="fn-val fn-num">${brl(x.valor)}</span></button>`).join('');
  const itemsHtml=contas+cartoes+invs;
  const prevBtn=B.inv.length?`<button type="button" class="fn-acao-row" data-act="inv" data-id="*">${ic('trend')}<span>Previsão da carteira</span></button>`:'';
  const syncBtn=(MV.me()||{}).bank?`<button type="button" class="fn-acao-row" data-act="psync"${Pb.st==='sync'?' disabled':''}>${ic('sync')}<span>${Pb.st==='sync'?'Sincronizando…':'Sincronizar'}</span></button>`:'';
  body=`<p class="fn-pat-meta${isErr?' is-err':''}">${esc(infoTxt)}</p>${badHtml}${itemsHtml?`<div class="fn-lista fn-pat-lista">${itemsHtml}</div>`:''}${prevBtn}${syncBtn}`;
 }
 return `<section class="fn-sec" aria-label="Patrimônio"><div class="fn-sec-cab"><span class="fn-sec-ic prata" aria-hidden="true">${ic('bank')}</span><h2 class="fn-sec-rot">Patrimônio</h2></div><div class="fn-grupo fn-pat-grupo"><button type="button" class="fn-pat-cab" data-act="finpat" aria-expanded="${open?'true':'false'}"><span class="fn-pat-ttl">Total</span><span class="fn-pat-val fn-num${!HIDE&&tot.p<0?' neg':''}">${brl(tot.p)}</span>${ic('down')}</button>${body}</div></section>`;
}



export function __set_invMode(v) { return (invMode = v); }

const INV_PERIODS = {
 '1m': { days: 30, label: 'em 1 mês' },
 '6m': { days: 180, label: 'em 6 meses' },
 '1a': { days: 365, label: 'em 1 ano' },
};

function invUpdatedText() {
 const pAt = Math.max(0, ...B.con.map(c => Date.parse(c.atualizadoEm) || 0)) || B.at || 0;
 if (!pAt) return '';
 const d = new Date(pAt);
 const now = new Date();
 const sameDay = d.getFullYear() === now.getFullYear() && d.getMonth() === now.getMonth() && d.getDate() === now.getDate();
 if (sameDay) {
  const hm = d.toLocaleTimeString('pt-BR', { hour: '2-digit', minute: '2-digit' });
  return `atualizado às ${hm}`;
 }
 const r = relTime(pAt);
 return `atualizado ${/^\d/.test(r) ? 'em ' + r : r}`;
}

export function invSparkData(period = '6m') {
 const L = B.inv;
 const cfg = INV_PERIODS[period] || INV_PERIODS['6m'];
 const tot = L.reduce((a, x) => a + (+x.valor || 0), 0);
 const updatedTxt = invUpdatedText();
 if (!L.length) {
  return { tot: 0, endV: 0, deltaVal: null, deltaPct: null, periodLabel: cfg.label, isProj: false, pts: [], updatedTxt, hasBank: !!(MV.me() || {}).bank, syncing: Pb.st === 'sync' };
 }
 loadRates();
 const t = today();
 if (RATES) {
  const steps = 12;
  const dates = [];
  for (let i = 1; i <= steps; i++) {
   const dd = addDays(t, Math.round((cfg.days * i) / steps));
   if (!dates.length || dates[dates.length - 1] !== dd) dates.push(dd);
  }
  const per = L.map(x => {
   const t0 = x.em || t;
   const e = x.venc && x.venc > t0 ? x.venc : null;
   return invSeries(x, dates.map(d => (e && d > e ? e : d < t0 ? t0 : d)));
  });
  const pts = [
   { d: t, v: tot },
   ...dates.map((d, i) => ({ d, v: per.reduce((a, s) => a + s[i].liq, 0) })),
  ];
  const endV = pts[pts.length - 1].v;
  const deltaVal = endV - tot;
  const deltaPct = tot > 0 ? (deltaVal / tot) * 100 : null;
  return { tot, endV, deltaVal, deltaPct, periodLabel: cfg.label, isProj: true, pts, updatedTxt, hasBank: !!(MV.me() || {}).bank, syncing: Pb.st === 'sync' };
 }
 const ap = L.filter(x => x.aplicado != null && +x.aplicado > 0);
 const apSum = ap.reduce((a, x) => a + (+x.aplicado || 0), 0);
 const gan = ap.reduce((a, x) => a + ((+x.valor || 0) - (+x.aplicado || 0)), 0);
 const deltaVal = ap.length ? gan : null;
 const deltaPct = ap.length && apSum > 0 ? (gan / apSum) * 100 : null;
 return { tot, endV: tot, deltaVal, deltaPct, periodLabel: 'desde a aplicação', isProj: false, pts: [], updatedTxt, hasBank: !!(MV.me() || {}).bank, syncing: Pb.st === 'sync' };
}

export function invListItems(period = '6m') {
 const t = today();
 return B.inv.map(x => {
  const baseTipo = x.sub || x.tipo || 'Investimento';
  const detalhe = x.taxa
   || (x.isento ? 'isento de IR' : '')
   || (x.liq && x.liq <= t ? 'liquidez diária' : '')
   || (x.emissor && !norm(x.nome).includes(norm(x.emissor)) ? x.emissor : '')
   || (x.venc ? 'vence ' + fdy(x.venc) : '');
  const subTxt = [baseTipo, detalhe].filter(Boolean).join(' · ');
  let varPct = null;
  // A variação acompanha o período escolhido; sem dado daquele período, não mostra número.
  if (period === '1m' && x.r1 != null) varPct = +x.r1;
  else if (period === '1a' && x.r12 != null) varPct = +x.r12;
  else if (period === '6m' && x.r6 != null) varPct = +x.r6;
  return { id: x.id, nome: x.nome, subTxt, valor: +x.valor || 0, varPct };
 });
}

export function openPatrimonioSheet() {
 if (B.inv.length) loadRates();
 const tot = bankTotals();
 const isErr = Pb.st === 'err' || !!B.err;
 const infoTxt = Pb.st === 'err'
  ? (Pb.msg || 'Não consegui falar com o servidor da Pluggy agora.')
  : B.err
   ? `A última busca no banco falhou: ${B.err}`
   : B.at
    ? (() => {
       const pAt = Math.max(0, ...B.con.map(c => Date.parse(c.atualizadoEm) || 0));
       const r = relTime(pAt);
       return B.v === 2 && pAt
        ? `Banco atualizado ${/^\d/.test(r) ? 'em ' + r : r}`
        : `Banco sincronizado ${relTime(B.at)}`;
      })()
    : 'Conecte seu banco pela Pluggy para o saldo entrar sozinho.';
 const bad = B.con.filter(c => c.status && !/^(UPDATED|UPDATING)$/.test(c.status));
 const badHtml = bad.map(c => `<p class="fin-sh-aviso">${esc(`A conexão ${c.banco || 'do banco'} precisa ser renovada na Pluggy${c.erro ? ': ' + c.erro : ''}.`)}</p>`).join('');
 const contas = B.acc.filter(a => a.tipo !== 'cartao').map(a => `
  <li class="fin-sh-row">
   <span class="fin-sh-ic" aria-hidden="true">${ic('bank')}</span>
   <span class="fin-sh-info"><span class="fin-sh-nome">${esc(a.nome)}${a.final ? ' · ' + esc(a.final) : ''}</span><span class="fin-sh-sub">Saldo em conta</span></span>
   <span class="fin-sh-val num${!HIDE && a.saldo != null && a.saldo < 0 ? ' neg' : ''}">${a.saldo != null ? brl(a.saldo) : '—'}</span>
  </li>`).join('');
 const cartoes = B.acc.filter(a => a.tipo === 'cartao').map(a => {
  const val = a.saldo == null ? '—' : HIDE ? brl(a.saldo) : (+a.saldo > 0 ? `− ${brl(a.saldo)}` : brl(a.saldo));
  const subParts = ['Fatura atual', nextDue(a.vencimento) ? 'vence ' + rel(nextDue(a.vencimento)) : '', a.disponivel != null && !HIDE ? 'disponível ' + brl(a.disponivel) : ''].filter(Boolean);
  return `
  <li class="fin-sh-row">
   <span class="fin-sh-ic" aria-hidden="true">${ic('card')}</span>
   <span class="fin-sh-info"><span class="fin-sh-nome">${esc(a.nome)}${a.final ? ' · ' + esc(a.final) : ''}</span><span class="fin-sh-sub">${esc(subParts.join(' · '))}</span></span>
   <span class="fin-sh-val num">${val}</span>
  </li>`;
 }).join('');
 const invs = B.inv.length
  ? `<li class="fin-sh-row"><span class="fin-sh-ic" aria-hidden="true">${ic('trend')}</span><span class="fin-sh-info"><span class="fin-sh-nome">Investimentos</span><span class="fin-sh-sub">Líquido em carteira</span></span><span class="fin-sh-val num">${brl(tot.i)}</span></li>`
  : '';
 const syncBtn = (MV.me() || {}).bank
  ? `<button type="button" class="fin-sh-btn" data-act="finsync"${Pb.st === 'sync' ? ' disabled' : ''}>${ic('sync')}<span>${Pb.st === 'sync' ? 'Sincronizando…' : 'Sincronizar banco'}</span></button>`
  : '';
 const body = `
  <h2 class="fin-sh-ttl">Patrimônio e contas</h2>
  <div class="fin-sh-hero">
   <span class="fin-sh-hero-k">Patrimônio líquido</span>
   <p class="fin-sh-hero-v num${!HIDE && tot.p < 0 ? ' neg' : ''}">${brl(tot.p)}</p>
   <p class="fin-sh-meta${isErr ? ' is-err' : ''}">${esc(infoTxt)}</p>
  </div>
  ${badHtml}
  ${(contas || cartoes || invs) ? `<ul class="fin-sh-lista">${contas}${cartoes}${invs}</ul>` : '<p class="fin-sh-vazio">Nenhuma conta bancária conectada.</p>'}
  ${syncBtn ? `<div class="fin-sh-acoes">${syncBtn}</div>` : ''}`;
 $('#layer').innerHTML = sheet(body, 'Patrimônio e contas', 'div', '', 'fin-sheet fin-sheet-pat');
}

export function openCardBillsSheet() {
 const cards = B.acc.filter(a => a.tipo === 'cartao');
 const t = today();
 const body = cards.length ? cards.map(c => {
  const hist = B.bills.filter(b => b.contaId === c.id).slice(0, 12);
  const fe = nextDue(c.fechamento);
  const ve = nextDue(c.vencimento);
  const when = [fe ? 'fecha ' + rel(fe) : '', ve ? 'vence ' + rel(ve) : ''].filter(Boolean).join(' · ');
  const openRow = c.saldo != null
   ? `<li class="fin-sh-row"><span class="fin-sh-info"><span class="fin-sh-nome">Fatura aberta</span><span class="fin-sh-sub">${esc(when || 'em andamento')} · atual</span></span><span class="fin-sh-val num">${brl(c.saldo)}</span></li>`
   : '';
  const histRows = hist.map(b => {
   const paid = b.total > 0 && b.pago >= b.total - 0.01;
   const st = paid ? 'paga' : b.venc >= t ? `vence ${rel(b.venc)}` : '';
   const sub = [`${b.venc >= t ? 'vence' : 'venceu'} ${fdate(b.venc)}`, b.minimo && !paid ? 'mínimo ' + brl(b.minimo) : '', st].filter(Boolean).join(' · ');
   const mesLbl = `${up1(MES[+b.venc.slice(5, 7) - 1])}${b.venc.slice(0, 4) !== t.slice(0, 4) ? ' ' + b.venc.slice(0, 4) : ''}`;
   return `<li class="fin-sh-row"><span class="fin-sh-info"><span class="fin-sh-nome">${esc(mesLbl)}</span><span class="fin-sh-sub">${esc(sub)}</span></span><span class="fin-sh-val num${paid ? ' paid' : ''}">${brl(b.total)}</span></li>`;
  }).join('');
  return `${cards.length > 1 ? `<h3 class="fin-sh-subh">${esc(c.nome)}${c.final ? ' · final ' + esc(c.final) : ''}</h3>` : ''}<ul class="fin-sh-lista">${openRow}${histRows}</ul>`;
 }).join('') : '<p class="fin-sh-vazio">Nenhum cartão conectado.</p>';
 $('#layer').innerHTML = sheet(`<h2 class="fin-sh-ttl">Faturas do cartão</h2>${body}`, 'Faturas do cartão', 'div', '', 'fin-sheet fin-sheet-faturas');
}

// o que este arquivo executa ao abrir o app, na ordem original (chamado pelo main.js)
export function __init_investimentos() {
 try{RATES=JSON.parse(localStorage.getItem('minhavida.rates')||'null');invMode=localStorage.getItem('minhavida.invmode')==='focus'?'focus':'hoje'}catch(e){}
 addEventListener('resize',()=>{clearTimeout(invRT);invRT=setTimeout(drawInv,150)});
}
