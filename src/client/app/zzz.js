// Minha Vida · zzz. Gerado a partir do app de arquivo único; veja docs/ARQUITETURA.md.
import { MV } from '../api.js';
import { $, addDays, daysTo, esc, norm, pad, pl, reduce, rel, today, uid, ym } from './base.js';
import { empty, ic, marca, ROUTES, S, TABS } from './identidade.js';
import { relTime } from './banco.js';
import { connect, save } from './armazenamento.js';
import { billDue, buzz, go, lateTasks, route, sec } from './ajudantes.js';
import { mvEntrada } from './movimento.js';
import { V } from './telas.js';
import { drawHab } from './habitos.js';
import { drawStudy } from './estudos-pagina.js';
import { dl } from './estudos-baralho.js';
import { closeLayer, gavetaToolsHTML, popHist, pushHist, sheet, syncChromeInert, syncFab, toast } from './dialogos.js';
import { ACOES } from './acoes.js';
import { syncCasca } from './k98-casca.js';

/* ---------- Zenless Zone Zero (ZZZ) ---------- */
const ZEL_COL={200:'#d9ad5c',201:'#ff6b4a',202:'#62d6e8',203:'#6e85ff',204:'#56dcab',205:'#c57bff',300:'#f5d878'};
const ZRK_COL={S:'#f2a83b',A:'#b87aff',B:'#6aa8ff'};
const ZCORE=['—','A','B','C','D','E','F'];
const ZSK_NM=['Básico','Esquiva','Assistência','Especial','Cadeia'];
export let ZD={st:'idle',dados:null,regras:null,banners:[],farm:null,obt:{},agMap:{},wpMap:{},bbMap:{},dsMap:{},err:''};
export let zUi={tab:'visao',q:'',own:'all',rk:'',el:'',esp:'',wq:'',wown:'all',wrk:'',wesp:'',wcat:'',teamSel:'',goalMode:'cap',farmDays:7,syncing:false,pullFlt:''};
let zTick=null;

export function zInit(force){
 if(ZD.st==='ok'&&!force)return Promise.resolve(ZD);
 if(ZD.st==='load'&&!force)return ZD._p;
 ZD.st='load';ZD.err='';
 ZD._p=Promise.all([
  fetch('/zzz/dados.json').then(r=>{if(!r.ok)throw new Error('dados.json');return r.json()}),
  fetch('/zzz/regras.json').then(r=>{if(!r.ok)throw new Error('regras.json');return r.json()}),
  fetch('/zzz/banners.json').then(r=>r.ok?r.json():[]).catch(()=>[]),
  fetch('/zzz/farm.json').then(r=>r.ok?r.json():null).catch(()=>null),
  fetch('/zzz/motores-obtencao.json').then(r=>r.ok?r.json():{}).catch(()=>({}))
 ]).then(([dados,regras,banners,farm,obt])=>{
  ZD.dados=dados;ZD.regras=regras;ZD.banners=Array.isArray(banners)?banners:[];ZD.farm=farm;ZD.obt=obt||{};
  ZD.agMap=Object.fromEntries((dados.agentes||[]).map(a=>[a.id,a]));
  ZD.wpMap=Object.fromEntries((dados.motores||[]).map(w=>[w.id,w]));
  ZD.bbMap=Object.fromEntries((dados.bangboos||[]).map(b=>[b.id,b]));
  ZD.dsMap=Object.fromEntries((dados.discos||[]).map(d=>[d.id,d]));
  ZD.st='ok';
  if(route()==='zzz')render();
  return ZD;
 }).catch(e=>{ZD.st='err';ZD.err='Não consegui carregar os dados do ZZZ ('+(e&&e.message||'')+').';if(route()==='zzz')render();return ZD});
 return ZD._p;
}
export function zCfg(create){
 let c=S.zzz.find(x=>x.id==='cfg');
 if(!c&&create){c={id:'cfg',interKnot:50,uid:'',bat:180,batAt:Date.now(),cafe:true,syncAt:0,syncErr:'',gacha:{poly:0,tapes:0,pity:0,guar:false,pityW:0,guarW:false,alvo:''},wish:[],inv:{},pulls:[]};S.zzz.push(c)}
 return c||{id:'cfg',interKnot:50,uid:'',bat:180,batAt:Date.now(),cafe:true,syncAt:0,syncErr:'',gacha:{poly:0,tapes:0,pity:0,guar:false,pityW:0,guarW:false,alvo:''},wish:[],inv:{},pulls:[]};
}
// Índice dos itens do ZZZ por id. Refeito quando a lista muda (outra lista, outro tamanho) ou a cada render/save.
export var zIdx=null;
function zIx(){if(!zIdx||zIdx.src!==S.zzz||zIdx.n!==S.zzz.length)zIdx={src:S.zzz,n:S.zzz.length,m:new Map(S.zzz.map(x=>[x.id,x]))};return zIdx.m}
export function zAgRec(aid){return zIx().get('ag:'+aid)||null}
export function zWpRec(wid){return zIx().get('wp:'+wid)||null}
export function zTeams(){return S.zzz.filter(x=>x.tipo==='tm')}
function zOwnedAgs(){return S.zzz.filter(x=>x.tipo==='ag'&&x.owned)}
function zOwnedWps(){return S.zzz.filter(x=>x.tipo==='wp'&&x.owned)}
function zBbRec(bid){return zIx().get('bb:'+bid)||null}
function zOwnedBbs(){return S.zzz.filter(x=>x.tipo==='bb'&&x.owned)}
/* Calendário lido da conta na HoYoLAB (banners, eventos com Policromos, temporadas) */
function zCal(){return S.zzz.find(x=>x.id==='cal')||null}
function zItemName(id){return ZD.agMap[id]?.nome||ZD.wpMap[id]?.nome||zCal()?.nomes?.[id]||('#'+id)}
/* Banners: os da conta (gacha_calendar) quando já sincronizou; senão o banners.json do catálogo */
function zBanners(){
 const c=zCal();
 if(!c||!Array.isArray(c.banners)||!c.banners.length)return ZD.banners;
 const notas={};for(const b of ZD.banners||[])for(const id of b.agentesS||[])if(b.nota)notas[id]=b.nota;
 return c.banners.map(b=>{
  const sid=(b.agentesS||[])[0],ag=ZD.agMap[sid];
  const sig=ag?.motorSig&&(b.wS||[]).includes(ag.motorSig)?[ag.motorSig]:(b.motoresS||[]);
  return {...b,titulo:ag?.nome||b.titulo||zItemName(sid),motoresS:sig,nota:notas[sid]||''};
 });
}
const zSynced=()=>!!zCfg().syncAt;
function zCapInfo(ik){
 const n=Math.max(1,Math.min(60,parseInt(ik)||1));
 const list=ZD.regras?.tetoNivelInterKnot||[{minIk:1,maxIk:19,nivelMax:20,patente:'Proxy Novato'},{minIk:20,maxIk:29,nivelMax:30,patente:'Proxy Certificado'},{minIk:30,maxIk:39,nivelMax:40,patente:'Proxy Sênior'},{minIk:40,maxIk:49,nivelMax:50,patente:'Proxy Mestre'},{minIk:50,maxIk:60,nivelMax:60,patente:'Proxy Lendário'}];
 return list.find(t=>n>=t.minIk&&n<=t.maxIk)||list[list.length-1];
}
export const zPromoForLv=lv=>lv>=50?5:lv>=40?4:lv>=30?3:lv>=20?2:lv>=10?1:0;
const zInitials=nm=>String(nm||'?').trim().split(/\s+/).slice(0,2).map(p=>p[0]).join('').toUpperCase()||'?';
const zFmtInt=n=>Math.round(Number(n)||0).toLocaleString('pt-BR');
const Z_BROKEN_IC_RE=/^it\/(?:110011|1105(?:0[1-9]|1[0-7]))\.webp$/;
const zIsBrokenIcon=p=>!p||Z_BROKEN_IC_RE.test(String(p));
const Z_IC={
 sync:'<path d="M19.2 12a7.2 7.2 0 1 1-2.1-5.1"/><path d="M19.2 4.8v4.3h-4.3"/>',
 more:'<circle cx="6" cy="12" r="1.4" fill="currentColor" stroke="none"/><circle cx="12" cy="12" r="1.4" fill="currentColor" stroke="none"/><circle cx="18" cy="12" r="1.4" fill="currentColor" stroke="none"/>',
 back:'<path d="M15 6l-6 6 6 6"/>',
 right:'<path d="M9.5 6.5L15 12l-5.5 5.5"/>',
 check:'<path d="M3.5 8.5l3 3 6-6.5"/>',
 plus:'<path d="M12 5v14M5 12h14"/>',
 x:'<path d="M6 6l12 12M18 6L6 18"/>',
 cafe:'<path class="ic-preench" d="M6.5 13h14v7.5a5.5 5.5 0 0 1-5.5 5.5H12a5.5 5.5 0 0 1-5.5-5.5V13z"/><path d="M20.5 14.5h2.5a3 3 0 0 1 0 6h-2.5"/><path d="M11 6.5c0 1.8 1.5 1.8 1.5 3.5M15.5 5.5c0 1.8 1.5 1.8 1.5 3.5"/>',
 locadora:'<rect class="ic-preench" x="4" y="8.5" width="24" height="15" rx="3"/><circle cx="11" cy="16" r="2.75"/><circle cx="21" cy="16" r="2.75"/><path d="M11 18.75h10M8.5 12h15"/>',
 raspadinha:'<path class="ic-preench" d="M5 10.5a2 2 0 0 1 2-2h18a2 2 0 0 1 2 2v3a2.5 2.5 0 0 0 0 5v3a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2v-3a2.5 2.5 0 0 0 0-5v-3z"/><path d="M11 18.5l2.5-5 2.8 4.2 2.4-3.7 2.3 4.5"/>',
 sinal:'<path class="ic-preench" d="M16 4.5l2.8 7.8 7.7 2.7-7.7 2.8-2.8 7.7-2.8-7.7-7.7-2.8 7.7-2.7z"/><path d="M24.5 7.5v3M23 9h3"/>',
 reset:'<path class="ic-preench" d="M16 6.5a9.5 9.5 0 1 1-8.4 5.1"/><path d="M7 7.5v4.5h4.5"/><path d="M16 11.5v5l3.5 2"/>',
 sk0:'<path class="ic-preench" d="M23.5 7.5L13 18l-2.5 2.5L9 23l2.5-1.5L14 19 24.5 8.5z"/><path d="M10.5 16.5l5 5M7.5 24.5l3-3"/>',
 sk1:'<path d="M6.5 12h9M5.5 16.5h12M8 21h7"/><path class="ic-preench" d="M18 9.5l7.5 6.5-7.5 6.5v-4.5h-2.5v-4H18z"/>',
 sk2:'<path class="ic-preench" d="M16 6.5l8.5 3.5v6.2c0 5-3.4 8.2-8.5 9.8-5.1-1.6-8.5-4.8-8.5-9.8V10z"/><path d="M13 15.5h6M16 12.5v6"/>',
 sk3:'<path class="ic-preench" d="M16 5.5l3 7.5 7.5 3-7.5 3-3 7.5-3-7.5-7.5-3 7.5-3z"/>',
 sk4:'<rect class="ic-preench" x="6.5" y="11.5" width="11.5" height="9" rx="4.5"/><rect class="ic-preench" x="14" y="11.5" width="11.5" height="9" rx="4.5"/>',
 nucleo:'<path class="ic-preench" d="M16 5l9 6.2v9.6L16 27l-9-6.2v-9.6z"/><circle cx="16" cy="16" r="3.4"/>',
 dados:'<path class="ic-preench" d="M16 5.5l9 5.2v10.6l-9 5.2-9-5.2V10.7z"/><path d="M16 5.5v10.5m0 0l9-5.3M16 16l-9-5.3M16 16v10.5"/>',
 disco:'<circle class="ic-preench" cx="16" cy="16" r="10"/><circle cx="16" cy="16" r="3.2"/><path d="M16 6v3.5M16 22.5V26"/>',
 motor:'<circle class="ic-preench" cx="16" cy="16" r="9.5"/><path d="M9.5 12.5c3.5-2.5 9.5-2.5 13 0M9.5 19.5c3.5 2.5 9.5 2.5 13 0"/><circle cx="16" cy="16" r="2.6"/>',
 mat:'<path class="ic-preench" d="M16 6l8.5 5v10L16 26l-8.5-5V11z"/><path d="M12.5 16h7M16 12.5v7"/>',
 starS:'<path d="M12 2.5l2.9 6 6.6.9-4.8 4.6 1.2 6.5L12 17.4 6.1 20.5l1.2-6.5-4.8-4.6 6.6-.9z"/>',
};
const zSvg=(k,cls='zzz-ic-svg',vb='0 0 24 24')=>`<svg class="${cls}" viewBox="${vb}" aria-hidden="true">${Z_IC[k]||''}</svg>`;
function zMatIconHtml(path,alt,fallback){
 if(!zIsBrokenIcon(path))return `<img src="/zzz/img/${esc(path)}" alt="${esc(alt||'')}" loading="lazy">`;
 const p=String(path||'');
 const k=fallback||(/^it\/110011\.webp$/.test(p)?'nucleo':/^it\/1105/.test(p)?'dados':'mat');
 return zSvg(k,'zzz-ic-jogo zzz-ic-jogo-26','0 0 32 32');
}
function zItemTile(path,alt,sz='44',fallback){
 return `<span class="zzz-item-tile zzz-item-tile-${sz}">${zMatIconHtml(path,alt,fallback)}</span>`;
}
function zAgentPhoto(ag,sz='44'){
 const nome=ag?.nome||'?';
 const init=esc(zInitials(nome));
 const rkCls=ag?.rank==='S'?' rank-s':'';
 if(!ag?.icone)return `<span class="zzz-ag-foto zzz-ag-foto-${sz}${rkCls}"><span class="zzz-ag-init">${init}</span></span>`;
 return `<span class="zzz-ag-foto zzz-ag-foto-${sz}${rkCls}"><img src="/zzz/img/${esc(ag.icone)}" alt="${esc(nome)}" loading="lazy" data-zinit="${init}"></span>`;
}
function zImg(path,nome,cls,elCol,rkCol){
 const init=esc(zInitials(nome));
 const st=`--ec:${elCol||'#80cbeb'};--rk:${rkCol||'#aab6ec'}`;
 if(!path||zIsBrokenIcon(path))return `<div class="zzz-av ${cls||''}" style="${st}"><span>${init}</span></div>`;
 return `<div class="zzz-av ${cls||''}" style="${st}"><img src="/zzz/img/${esc(path)}" alt="${esc(nome)}" loading="lazy" data-zinit="${init}"></div>`;
}
/* (vai para __init_zzz) */
function zFmtCd(ms){
 if(ms<=0)return 'Encerrado';
 const s=Math.floor(ms/1000),d=Math.floor(s/86400),h=Math.floor((s%86400)/3600),m=Math.floor((s%3600)/60),sec2=s%60;
 return d>0?`${d}d ${pad(h)}h ${pad(m)}m`:`${pad(h)}h ${pad(m)}m ${pad(sec2)}s`;
}
function zBannerStatus(b,now){
 const ini=Date.parse(b.inicio),fim=Date.parse(b.fim);
 if(now>=ini&&now<fim)return {st:'ativo',ms:fim-now,lbl:'Termina em '+zFmtCd(fim-now)};
 if(now<ini)return {st:'breve',ms:ini-now,lbl:'Começa em '+zFmtCd(ini-now)};
 return {st:'fim',ms:0,lbl:'Encerrado'};
}
function zFarmOf(matId){
 const id=Number(matId),F=ZD.farm;if(!F)return null;
 const r=(F.porFaixaId||[]).find(x=>x.exato===id||(x.min!=null&&id>=x.min&&id<=x.max));
 const src=r&&F.fontes?F.fontes[r.fonte]:null;
 if(!src)return null;
 return {...src,key:r.fonte,chefe:F.chefes?.[String(id)]||''};
}
/* Calcula materiais faltantes para 1 agente (e seu motor equipado) até os alvos informados */
function zNeedForAgent(ag,rec,target){
 const mats={};
 const add=(id,q)=>{const n=Math.ceil(Number(q)||0);if(n>0)mats[String(id)]=(mats[String(id)]||0)+n};
 const curLv=rec?.lv||1,curPr=rec?.promo??zPromoForLv(curLv),curCore=rec?.core||0,curSk=Array.isArray(rec?.sk)?rec.sk:[1,1,1,1,1];
 const tgtLv=Math.max(curLv,Math.min(60,target.lv||60));
 const tgtPr=Math.max(curPr,zPromoForLv(tgtLv-1));
 const tgtCore=Math.max(curCore,Math.min(6,target.core??6));
 const tgtSk=Math.max(1,Math.min(12,target.sk??11));
 // EXP de agente (em Senior Investigator Logs 300003 = 3000 EXP) + Denny (0.2 Denny por EXP é regra do ZZZ: 180k Denny para 900k EXP)
 const expArr=ZD.dados?.expAgente||[];
 let needExp=0;
 for(let lv=curLv;lv<tgtLv;lv++)needExp+=Number(expArr[lv-1])||0;
 if(needExp>0){add('300003',Math.ceil(needExp/3000));add('10',Math.round(needExp*0.2))}
 // Promoção do agente
 for(let p=curPr;p<tgtPr;p++){const m=ag.promocao?.[p];if(m)for(const[k,v]of Object.entries(m))add(k,v)}
 // Habilidades (5 habilidades)
 for(let i=0;i<5;i++){
  const from=Math.max(1,curSk[i]||1);
  for(let lv=from;lv<tgtSk;lv++){const m=ag.skillCustos?.[lv-1];if(m)for(const[k,v]of Object.entries(m))add(k,v)}
 }
 // Core Skill (A=1..F=6)
 for(let c=curCore;c<tgtCore;c++){const m=ag.core?.[c];if(m)for(const[k,v]of Object.entries(m))add(k,v)}
 // Motor equipado
 if(rec?.wid&&ZD.wpMap[rec.wid]){
  const wp=ZD.wpMap[rec.wid],wCur=rec.wlv||1,wTgt=Math.max(wCur,Math.min(60,target.wlv||tgtLv));
  const wPrCur=zPromoForLv(wCur-1),wPrTgt=zPromoForLv(wTgt-1);
  const wExpArr=ZD.dados?.expMotor?.[wp.rank]||[];
  let wExp=0;for(let lv=wCur;lv<wTgt;lv++)wExp+=Number(wExpArr[lv-1])||0;
  if(wExp>0){add('301003',Math.ceil(wExp/3000));add('10',Math.round(wExp*0.2))}
  for(let p=wPrCur;p<wPrTgt;p++){const m=wp.promocao?.[p];if(m)for(const[k,v]of Object.entries(m))add(k,v)}
 }
 return mats;
}
function zFmtDateBR(iso){
 const t=Date.parse(iso);if(isNaN(t))return '';
 return new Date(t).toLocaleDateString('pt-BR',{day:'2-digit',month:'2-digit',year:'numeric',hour:'2-digit',minute:'2-digit'});
}
function zBannerCard(b,s,alvoId){
 const ags=(b.agentesS||[]).map(id=>ZD.agMap[id]||{id,nome:zItemName(id),rank:'S',el:0,esp:0,icone:''});
 const wps=(b.motoresS||[]).map(id=>ZD.wpMap[id]).filter(Boolean);
 const extras=[...(b.agentesA||[]).map(id=>zItemName(id)),...(b.motoresA||[]).map(id=>zItemName(id))];
 const want=alvoId===b.id;
 return `<div class="zzz-bcard${s.st==='breve'?' next':''}${want?' want':''}">
  <div class="zzz-bhead">
   <div class="zzz-btitle"><b>${esc(b.titulo)}</b><div class="meta">${esc(b.fase)} · v${esc(b.versao||'3.4')} · ${s.st==='breve'?'Início: '+zFmtDateBR(b.inicio):'Fim: '+zFmtDateBR(b.fim)}</div></div>
   <div class="zzz-bact"><span class="zzz-cd" data-zcd="${esc(s.st==='breve'?b.inicio:b.fim)}" data-zmode="${s.st}">${esc(s.lbl)}</span>
   <button type="button" class="btn sm${want?' z-want-on':''}" data-act="zbwant" data-id="${esc(b.id)}" aria-pressed="${want}">${want?'No objetivo':'Quero'}</button></div>
  </div>
  <div class="zzz-bfeat">
   ${ags.map(a=>`<button type="button" class="zzz-bitem" data-act="zag" data-id="${a.id}">${zImg(a.icone,a.nome,'sm',ZEL_COL[a.el],ZRK_COL[a.rank])}<div class="zzz-binfo"><div class="zzz-nm">${esc(a.nome)}</div><div class="zzz-sub"><span class="zzz-dot" style="--ec:${ZEL_COL[a.el]}"></span>${esc(ZD.dados.elementos[a.el]?.nome||'')} · ${esc(ZD.dados.especialidades[a.esp]?.nome||'')}</div></div></button>`).join('')}
   ${wps.map(w=>`<button type="button" class="zzz-bitem" data-act="zwp" data-id="${w.id}">${zImg(w.icone,w.nome,'sm','#f2a83b',ZRK_COL[w.rank])}<div class="zzz-binfo"><div class="zzz-nm">${esc(w.nome)}</div><div class="zzz-sub">Motor ${w.rank} · ${esc(ZD.dados.especialidades[w.esp]?.nome||'')}</div></div></button>`).join('')}
  </div>
  ${extras.length?`<div class="zzz-bfoot"><span class="zzz-bfoot-k">Rank A em destaque:</span> ${esc(extras.join(', '))}</div>`:''}
  ${b.nota?`<p class="meta zzz-bnote">${esc(b.nota)}</p>`:''}
 </div>`;
}
function zRenderBanners(onlyActive){
 const now=Date.now(),list=zBanners().map(b=>({b,s:zBannerStatus(b,now)})),alvo=zCfg().gacha?.alvo||'';
 const active=list.filter(x=>x.s.st==='ativo');
 const next=list.filter(x=>x.s.st==='breve');
 if(onlyActive)return active.length?`<div class="zzz-ban">${active.map(x=>zBannerCard(x.b,x.s,alvo)).join('')}</div>`:empty('Nenhum banner ativo cadastrado para hoje.','sleepy');
 let h='';
 if(active.length)h+=`<h3 class="mt-0">Em andamento</h3><div class="zzz-ban">${active.map(x=>zBannerCard(x.b,x.s,alvo)).join('')}</div>`;
 if(next.length)h+=`<h3 class="mt-3">Próxima fase</h3><div class="zzz-ban">${next.map(x=>zBannerCard(x.b,x.s,alvo)).join('')}</div>`;
 return h||empty(zCal()?.banners?.length?'Nenhum banner ativo ou anunciado agora.':'Nenhum banner cadastrado em banners.json para esta data.','sleepy');
}
/* (vai para __init_zzz) */
function zStartTick(){
 clearInterval(zTick);
 if(route()!=='zzz'||document.hidden)return;
 zTick=setInterval(()=>{
  if(route()!=='zzz'){clearInterval(zTick);return}
  const now=Date.now();
  document.querySelectorAll('[data-zcd]').forEach(el=>{
   const ms=Date.parse(el.dataset.zcd)-now,mode=el.dataset.zmode;
   if(mode==='reset'){el.textContent=ms<=0?'Agora':zFmtCd(ms);return}
   el.textContent=ms<=0?(mode==='breve'?'Em andamento':'Encerrado'):(mode==='breve'?'Começa em ':'Termina em ')+zFmtCd(ms);
  });
 },1000);
}
/* Calcula runs, custo de bateria e rotina diária para um mapa de materiais {matId: qty} */
function zBuildFarmPlan(rawMats,opts){
 const cfg=zCfg(),inv=cfg.inv||{},dailyBat=(opts?.cafe??cfg.cafe!==false)?300:240;
 const nhUsed=cfg.nhWk===String(zResetTimes(Date.now()).weeklyAt)?Math.min(3,Math.max(0,Number(cfg.nhDone)||0)):0; // grátis já usadas nesta semana
 const need={};
 for(const[id,q]of Object.entries(rawMats)){
  const have=Math.max(0,Number(inv[id])||0);
  const rem=Math.max(0,Math.ceil(q)-have);
  if(rem>0)need[id]=rem;
 }
 const tasks=[],byGroup={};
 const addTask=(t)=>{tasks.push(t);(byGroup[t.grupo]=byGroup[t.grupo]||[]).push(t)};
 for(const[id,qty]of Object.entries(need)){
  const it=ZD.dados.materiais[id],f=zFarmOf(id);
  const nome=it?.nome||('Item '+id),ic2=it?.icone||'';
  if(!f){addTask({id:'m:'+id,matId:id,titulo:nome,grupo:'Outros',modo:'Outros',local:'Verificar no jogo',dica:'',icone:ic2,qty,runs:1,batPorRun:0,batTotal:0,prio:5,farmavel:false});continue}
  if(f.farmavel===false){addTask({id:'m:'+id,matId:id,titulo:nome,grupo:'Itens especiais (não farmáveis)',modo:f.modo,local:f.local,dica:f.dica,icone:ic2,qty,runs:0,batPorRun:0,batTotal:0,prio:9,farmavel:false});continue}
  if(f.key==='notorious_hunt'){
   const runs=qty,free=Math.min(runs,f.gratisPorSemana||3),extra=Math.max(0,runs-free),chefe=f.chefe?` · ${f.chefe}`:'';
   if(free>0)addTask({id:'nhf:'+id,matId:id,titulo:`Caça Notória (grátis): ${nome}${chefe}`,grupo:'Caça Notória (Chefe Semanal)',modo:'Notorious Hunt (grátis)',local:f.local,dica:f.dica,icone:ic2,qty:free,runs:free,batPorRun:0,batTotal:0,prio:1,farmavel:true,freeWeekly:true});
   if(extra>0)addTask({id:'nhe:'+id,matId:id,titulo:`Caça Notória (extra): ${nome}${chefe}`,grupo:'Caça Notória (Chefe Semanal)',modo:'Pursuit to the Depths',local:f.local,dica:'Além das 3 grátis semanais: custa 60 bateria ou aguarde o reset de segunda-feira.',icone:ic2,qty:extra,runs:extra,batPorRun:f.bateriaExtra||60,batTotal:extra*(f.bateriaExtra||60),prio:2,farmavel:true});
   continue;
  }
  if(f.key==='expert_challenge'){
   const runs=Math.ceil(qty/(f.rendimento||5)),bpr=f.bateria||40;
   addTask({id:'ec:'+id,matId:id,titulo:`Desafio de Especialista: ${nome.replace(/^Higher Dimensional Data:\s*/i,'')}`,grupo:'Desafio de Especialista (Núcleo)',modo:f.modo,local:f.local,dica:f.dica,icone:ic2,qty,runs,batPorRun:bpr,batTotal:runs*bpr,prio:2,farmavel:true});
   continue;
  }
  if(f.key==='denny'){
   const runs=Math.ceil(qty/(f.rendimento||25000)),bpr=f.bateria||20;
   addTask({id:'dn:'+id,matId:id,titulo:'Simulação HIA: Denny',grupo:'Simulação de Combate (HIA)',modo:f.modo,local:f.local,dica:f.dica,icone:ic2,qty,runs,batPorRun:bpr,batTotal:runs*bpr,prio:4,farmavel:true});
   continue;
  }
  if(f.key==='exp_agente'||f.key==='exp_motor'){
   const expUnit=ZD.regras?.expPorItem?.[id]||3000;
   const runs=Math.ceil((qty*expUnit)/(f.rendimento||7500)),bpr=f.bateria||20;
   addTask({id:'ex:'+id,matId:id,titulo:f.key==='exp_agente'?'Simulação HIA: EXP de Agente':'Simulação HIA: EXP de Motor',grupo:'Simulação de Combate (HIA)',modo:f.modo,local:f.local,dica:f.dica,icone:ic2,qty,runs,batPorRun:bpr,batTotal:runs*bpr,prio:4,farmavel:true});
   continue;
  }
  const tier=String(it?.rank||2),rend=f.rendimentoPorTier?.[tier]||2;
  const runs=Math.max(1,Math.ceil(qty/rend)),bpr=f.bateria||20;
  const grp=f.key==='selo_promocao'?'Promoção de Agente (HIA)':f.key==='chip_habilidade'?'Habilidades de Agente (HIA)':'Modificação de Motor (HIA)';
  addTask({id:'hi:'+id,matId:id,titulo:`Simulação HIA: ${nome}`,grupo:grp,modo:f.modo,local:f.local,dica:f.dica,icone:ic2,qty,runs,batPorRun:bpr,batTotal:runs*bpr,prio:3,farmavel:true});
 }
 const queue=tasks.filter(t=>t.farmavel&&t.runs>0).sort((a,b)=>a.prio-b.prio||b.batTotal-a.batTotal).map(t=>({...t,rem:t.runs}));
 const days=[];let safety=0;
 while(queue.some(t=>t.rem>0)&&safety<90){
  safety++;let left=dailyBat;const steps=[];
  let nhLeft=days.length%7===0?(days.length===0?3-nhUsed:3):0; // 3 grátis por semana, somando todos os chefes
  for(const t of queue){
   if(t.rem<=0||t.batPorRun>0||nhLeft<=0)continue;
   const take=Math.min(t.rem,nhLeft);nhLeft-=take;t.rem-=take;steps.push({titulo:t.titulo,icone:t.icone,runs:take,bat:0,modo:t.modo});
  }
  let progress=true;
  while(left>=20&&progress){
   progress=false;
   for(const t of queue){
    if(t.rem<=0||t.batPorRun<=0||t.batPorRun>left)continue;
    const can=Math.min(t.rem,Math.floor(left/t.batPorRun));
    if(can>0){
     t.rem-=can;const spent=can*t.batPorRun;left-=spent;progress=true;
     const ex=steps.find(s=>s.titulo===t.titulo);
     if(ex){ex.runs+=can;ex.bat+=spent}else steps.push({titulo:t.titulo,icone:t.icone,runs:can,bat:spent,modo:t.modo});
    }
   }
  }
  if(!steps.length)break;
  days.push({dia:days.length+1,data:addDays(today(),days.length),usada:dailyBat-left,max:dailyBat,steps});
 }
 const totalBat=tasks.reduce((s,t)=>s+t.batTotal,0);
 return {need,tasks,byGroup,days,totalBat,dailyBat};
}
function zTeamMats(tm){
 const cfg=zCfg(),cap=zCapInfo(cfg.interKnot);
 const alvos=tm.alvos||{lv:cap.nivelMax,sk:11,core:6,wlv:cap.nivelMax};
 const sum={};
 for(const aid of (tm.ags||[])){
  const a=ZD.agMap[aid];if(!a)continue;
  const rec=zAgRec(aid)||{owned:false,lv:1,promo:0,mind:0,sk:[1,1,1,1,1],core:0,wid:a.motorSig||0,wlv:1,wref:1};
  const m=zNeedForAgent(a,rec,alvos);
  for(const[k,v]of Object.entries(m))sum[k]=(sum[k]||0)+v;
 }
 return sum;
}
export function zOpenTeamForm(tid){
 const tm=tid?zTeams().find(x=>x.id===tid):null;
 const cfg=zCfg(),cap=zCapInfo(cfg.interKnot);
 const ags=tm?.ags||[0,0,0],alvos=tm?.alvos||{lv:cap.nivelMax,sk:11,core:6,wlv:cap.nivelMax};
 const agOpts=ZD.dados.agentes.slice().sort((a,b)=>(zAgRec(b.id)?.owned?1:0)-(zAgRec(a.id)?.owned?1:0)||(zAgRec(b.id)?.lv||0)-(zAgRec(a.id)?.lv||0)||a.nome.localeCompare(b.nome,'pt-BR'));
 const bbs=(ZD.dados.bangboos||[]).slice().sort((a,b)=>(zBbRec(b.id)?.owned?1:0)-(zBbRec(a.id)?.owned?1:0)||a.nome.localeCompare(b.nome,'pt-BR'));
 $('#layer').innerHTML=sheet(`
  <h2>${tm?'Editar equipe':'Nova equipe'}</h2>
  <label>Nome da equipe<input type="text" name="nome" maxlength="50" required value="${esc(tm?.nome||'')}" placeholder="Ex.: Time Fogo — Alvorada" autocomplete="off"></label>
  <div class="zzz-fsec">
   <b>Agentes da equipe (até 3)</b>
   ${zSynced()?'<p class="meta m0">★ marca o que já está na sua conta (lido da HoYoLAB), com o nível atual.</p>':''}
   ${[0,1,2].map(i=>`<label>Agente ${i+1}<select name="ag${i}"><option value="0">— Vazio —</option>${agOpts.map(a=>{const r=zAgRec(a.id),own=r?.owned;return `<option value="${a.id}"${Number(ags[i])===a.id?' selected':''}>${own?'★ ':''}[${a.rank}] ${esc(a.nome)}${own?' · Nv. '+(r.lv||1):''} · ${esc(ZD.dados.elementos[a.el]?.nome||'')} · ${esc(ZD.dados.especialidades[a.esp]?.nome||'')}</option>`}).join('')}</select></label>`).join('')}
   <label>Bangboo (opcional)<select name="bb"><option value="0">— Sem Bangboo —</option>${bbs.map(b=>{const r=zBbRec(b.id);return `<option value="${b.id}"${Number(tm?.bb)===b.id?' selected':''}>${r?.owned?'★ ':''}[${b.rank}] ${esc(b.nome)}${r?.owned?' · Nv. '+(r.lv||1)+(r.star?' · '+r.star+' '+pl(r.star,'estrela'):''):''}</option>`}).join('')}</select></label>
  </div>
  <div class="zzz-fsec">
   <b>Metas de evolução para a rotina de farm</b>
   <div class="two">
    <label>Nível alvo dos agentes<input type="number" name="alv" min="1" max="60" value="${alvos.lv||cap.nivelMax}"></label>
    <label>Nível alvo das habilidades<input type="number" name="ask" min="1" max="12" value="${alvos.sk||11}"></label>
   </div>
   <div class="two">
    <label>Núcleo alvo (Core)<select name="acore">${ZCORE.map((l,i)=>`<option value="${i}"${(alvos.core??6)===i?' selected':''}>${i===0?'Não subir':l+' ('+i+')'}</option>`).join('')}</select></label>
    <label>Nível alvo dos motores<input type="number" name="awlv" min="1" max="60" value="${alvos.wlv||cap.nivelMax}"></label>
   </div>
  </div>
  <div class="btns">${tm?`<button type="button" class="btn danger" data-act="ztmdel" data-id="${esc(tm.id)}">Excluir equipe</button>`:''}<span class="sp"></span><button type="button" class="btn" data-act="close">Cancelar</button><button type="submit" class="btn pri">${tm?'Salvar equipe':'Criar equipe'}</button></div>
 `,tm?'Editar equipe':'Nova equipe','form',`data-form="ztm" data-id="${esc(tm?.id||'')}"`,'wide');
}
export function zSendFarmTasks(tm,maxDays){
 const plan=zBuildFarmPlan(zTeamMats(tm));
 const days=plan.days.slice(0,maxDays);
 if(!days.length){toast('Nenhum item farmável pendente para esta equipe.');return}
 const added=[],have=new Set(S.tasks.filter(x=>!x.done).map(x=>x.title+'|'+x.due));
 for(const d of days){
  for(const st of d.steps){
   const title=`[ZZZ · ${tm.nome}] ${st.titulo} (${st.runs}×${st.bat?' · '+st.bat+' bat.':' · grátis'})`;
   const key=title+'|'+d.data;
   if(have.has(key))continue;
   have.add(key);
   const tk={id:uid(),title,due:d.data,prio:2,done:false};
   S.tasks.push(tk);added.push(tk);
  }
 }
 if(!added.length){toast('Essas tarefas de farm já estão na sua lista de Tarefas.');return}
 save('tasks');render();buzz(6);
 toast(`${added.length} ${pl(added.length,'tarefa de farm criada','tarefas de farm criadas')} em Tarefas`,()=>{
  const ids=new Set(added.map(x=>x.id));
  S.tasks=S.tasks.filter(x=>!ids.has(x.id));
  save('tasks');render();
 });
}
export function zOpenInvDlg(teamId){
 const cfg=zCfg(),inv=cfg.inv||{};
 const tm=teamId?zTeams().find(x=>x.id===teamId):null;
 const focusMats=tm?zTeamMats(tm):{};
 const focusIds=Object.keys(focusMats);
 const allIds=Object.keys(ZD.dados.materiais).sort((a,b)=>{
  const fa=focusIds.includes(a)?0:1,fb=focusIds.includes(b)?0:1;
  if(fa!==fb)return fa-fb;
  return Number(a)-Number(b);
 });
 const showIds=focusIds.length?allIds.filter(id=>focusIds.includes(id)||Number(inv[id])>0||['10','300003','301003','100941'].includes(id)):allIds.slice(0,40);
 $('#layer').innerHTML=sheet(`
  <h2>Inventário de materiais</h2>
  <p class="meta m0">Informe quanto você já tem de cada material. A rotina de farm desconta automaticamente essas quantidades.${tm?' Mostrando primeiro os materiais usados por <b>'+esc(tm.nome)+'</b>.':''}</p>
  <div class="zzz-inv-list">
   ${showIds.map(id=>{
    const it=ZD.dados.materiais[id],need=focusMats[id]||0,have=Number(inv[id])||0;
    return `<div class="zzz-mat">
     <span class="zzz-mat-ic">${zMatIconHtml(it?.icone,it?.nome||id)}</span>
     <div class="zzz-mat-info"><div class="zzz-mat-nm">${esc(it?.nome||id)}</div>
     ${need?`<div class="meta">Time precisa: ${zFmtInt(need)}</div>`:''}</div>
     <input type="number" class="zzz-inv-qty" name="m_${id}" min="0" max="99999999" value="${have}" aria-label="${esc(it?.nome||id)}">
    </div>`;
   }).join('')}
  </div>
  <div class="btns"><button type="button" class="btn sm danger" data-act="zinvclear">Zerar inventário</button><span class="sp"></span><button type="button" class="btn" data-act="close">Cancelar</button><button type="submit" class="btn pri">Salvar inventário</button></div>
 `,'Inventário de materiais','form','data-form="zinv"','wide');
}
function zCheckAdditional(ag,squad){
 const c=ag?.adicional;
 if(!c)return {active:false,unknown:true,texto:''};
 const others=(squad||[]).filter(x=>x&&x.id!==ag.id);
 const hit=others.some(o=>(c.sameEl&&o.el===ag.el)||(c.sameFac&&o.fac===ag.fac)||(c.esps?.length&&c.esps.includes(o.esp))||(c.els?.length&&c.els.includes(o.el)));
 return {active:hit,unknown:!c.sameEl&&!c.sameFac&&!(c.esps?.length)&&!(c.els?.length),texto:c.texto||''};
}
function zEquipesView(){
 const teams=zTeams(),cfg=zCfg(),cap=zCapInfo(cfg.interKnot);
 if(!zUi.teamSel&&teams.length)zUi.teamSel=teams[0].id;
 const sel=teams.find(t=>t.id===zUi.teamSel)||teams[0]||null;
 const tcards=teams.length?`<div class="zzz-tlist">${teams.map(tm=>{
  const ags=(tm.ags||[]).map(id=>ZD.agMap[id]).filter(Boolean);
  const bb=tm.bb?ZD.bbMap[tm.bb]:null;
  const alv=tm.alvos||{lv:cap.nivelMax,sk:11,core:6,wlv:cap.nivelMax};
  return `<div class="zzz-tcard${sel&&sel.id===tm.id?' sel':''}" data-act="ztmsel" data-id="${esc(tm.id)}">
   <div class="zzz-thead"><b class="zzz-tnm">${esc(tm.nome)}</b>${tm.src==='hoyolab'?'<span class="zzz-badge obt">HoYoLAB</span>':''}<button type="button" class="btn sm" data-act="ztmedit" data-id="${esc(tm.id)}">Editar</button></div>
   <div class="zzz-tslots">${ags.map(a=>{const rec=zAgRec(a.id),sy=zCheckAdditional(a,ags);return `<div class="zzz-tslot">${zImg(a.icone,a.nome,'sm',ZEL_COL[a.el],ZRK_COL[a.rank])}<div class="zzz-tslot-txt"><div class="zzz-nm">${esc(a.nome)}</div><div class="zzz-tslot-sub"><span>${rec?.owned?'Nv. '+(rec.lv||1):'Planejado'}</span>${!sy.unknown?`<span class="zzz-syn-dot ${sy.active?'on':'off'}">${sy.active?'Ativa':'Inativa'}</span>`:''}</div></div></div>`}).join('')||'<span class="meta">Sem agentes</span>'}</div>
   <div class="zzz-tmeta">${bb?`<span class="zzz-tbb">${bb.icone?`<img src="/zzz/img/${esc(bb.icone)}" alt="${esc(bb.nome)}">`:''}<b>${esc(bb.nome)}</b></span>`:''}<span class="zzz-tgoal">Meta: Nv. ${alv.lv} · Hab. ${alv.sk} · Núcleo ${ZCORE[alv.core??6]}</span></div>
  </div>`}).join('')}</div>`:'';
 let detail='';
 if(sel){
  const mats=zTeamMats(sel),plan=zBuildFarmPlan(mats);
  const showDays=plan.days.slice(0,zUi.farmDays||7),cafeOn=cfg.cafe!==false;
  const ags=(sel.ags||[]).map(id=>ZD.agMap[id]).filter(Boolean);
  const bb=sel.bb?ZD.bbMap[sel.bb]:null;
  const allSyn=ags.length>0&&ags.every(a=>zCheckAdditional(a,ags).active);
  const synHtml=`<section class="card fspan" style="--c:var(--amber)">
   <div class="ch zzz-ch-stack"><h2>Sinergia da equipe e Bangboo</h2><div class="x">${allSyn?'<span class="zzz-badge cap">Todas as habilidades adicionais ativas</span>':'<span class="zzz-badge below">Confira as habilidades inativas</span>'}</div></div>
   <div class="zzz-syn-list">
    ${ags.map(a=>{const sy=zCheckAdditional(a,ags);return `<div class="zzz-syn-row">
     ${zImg(a.icone,a.nome,'sm',ZEL_COL[a.el],ZRK_COL[a.rank])}
     <div class="zzz-syn-txt"><div class="zzz-syn-top"><span class="ttl">${esc(a.nome)}</span>${sy.unknown?'<span class="zzz-badge">Verificar</span>':`<span class="zzz-badge ${sy.active?'cap':'below'}">${sy.active?'Ativa':'Inativa'}</span>`}</div><div class="meta">${esc(sy.texto||'Condição não identificada')}</div></div>
    </div>`}).join('')}
    ${bb?`<div class="zzz-syn-row zzz-syn-bb">
     ${zImg(bb.icone,bb.nome,'sm','#f2a83b',ZRK_COL[bb.rank])}
     <div class="zzz-syn-txt"><div class="zzz-syn-top"><span class="ttl">Bangboo: ${esc(bb.nome)}</span><span class="zzz-rk" style="--rk:${ZRK_COL[bb.rank]}">${bb.rank}</span></div>${bb.desc?`<div class="meta">${esc(bb.desc)}</div>`:''}</div>
    </div>`:''}
   </div>
  </section>`;
  detail=`
  <div class="fgrid">
   ${synHtml}
   <section class="card fspan" style="--c:var(--amber)">
    <div class="ch zzz-ch-stack"><h2>Rotina de farm · ${esc(sel.nome)}</h2></div>
    <div class="zzz-farm-acts">
     <button type="button" class="btn sm pri" data-act="zsendfarm" data-id="${esc(sel.id)}" data-days="1">${ic('tarefas')}Enviar hoje p/ Tarefas</button>
     <button type="button" class="btn sm" data-act="zsendfarm" data-id="${esc(sel.id)}" data-days="7">Enviar 7 dias</button>
     <button type="button" class="btn sm" data-act="zinv" data-id="${esc(sel.id)}">Meu inventário${Object.values(cfg.inv||{}).filter(v=>v>0).length?' ('+Object.values(cfg.inv||{}).filter(v=>v>0).length+')':''}</button>
     <button type="button" class="btn sm" data-act="zcafe" aria-pressed="${cafeOn}">${cafeOn?'Com café (300/dia)':'Só natural (240/dia)'}</button>
    </div>
    <div class="zzz-kpis zzz-kpis-4 zzz-kpi-surface mb-3">
     <div class="zzz-kpi"><div class="k">Bateria total</div><div class="v">${zFmtInt(plan.totalBat)}</div></div>
     <div class="zzz-kpi"><div class="k">Dias estimados</div><div class="v">${plan.days.length}<span class="of">dias (${plan.dailyBat}/dia)</span></div></div>
     <div class="zzz-kpi"><div class="k">Materiais faltantes</div><div class="v">${Object.keys(plan.need).length}</div></div>
     <div class="zzz-kpi"><div class="k">Agentes no time</div><div class="v">${ags.length}</div></div>
    </div>
    ${showDays.length?`<div class="zzz-days">${showDays.map(d=>{const dp=Math.min(100,Math.round(d.usada/d.max*100));return `<div class="zzz-day">
     <div class="zzz-dayh"><b>Dia ${d.dia} · ${d.dia===1?'Hoje':rel(d.data)}</b><span class="zzz-badge">${d.usada}/${d.max} bat.</span></div>
     <div class="hbar zzz-daybar" style="--c:var(--amber)"><i style="width:${dp}%"></i></div>
     <div class="zzz-dsteps">${d.steps.map(st=>`<div class="zzz-dstep"><span class="zzz-mat-ic sm">${zMatIconHtml(st.icone,st.titulo)}</span><span class="zzz-dstep-t">${esc(st.titulo)} <span class="meta">(${st.runs}×)</span></span><span class="b">${st.bat?st.bat+' bat.':'grátis'}</span></div>`).join('')}</div>
    </div>`}).join('')}</div>${plan.days.length>showDays.length?`<button type="button" class="btn sm mt-3" data-act="zmorefarm">Ver todos os ${plan.days.length} dias</button>`:''}`
    :empty('Tudo pronto: esta equipe já atingiu todas as metas escolhidas.','proud')}
   </section>
   <section class="card fspan" style="--c:var(--amber)">
    <div class="ch zzz-ch-stack"><h2>Onde obter cada material que falta</h2><div class="x"><span class="meta">Toque num agente para ajustar o nível atual</span></div></div>
    <div class="zzz-ag-pills">${ags.map(a=>`<button type="button" class="btn sm" data-act="zag" data-id="${a.id}">${esc(a.nome)} · Nv. ${zAgRec(a.id)?.lv||1}</button>`).join('')}</div>
    ${Object.keys(plan.byGroup).length?Object.entries(plan.byGroup).map(([grp,list])=>`<div class="zzz-fgrp">
     <h4>${esc(grp)} <span class="cnt">· ${list.length}</span></h4>
     <div class="zzz-mats">${list.map(t=>`<div class="zzz-mat" title="${esc(t.local+(t.dica?' — '+t.dica:''))}">
      <span class="zzz-mat-ic">${zMatIconHtml(t.icone,ZD.dados.materiais[t.matId]?.nome||t.titulo)}</span>
      <div class="zzz-mat-info"><div class="zzz-mat-nm">${esc(ZD.dados.materiais[t.matId]?.nome||t.titulo)}</div>
      <div class="meta">${esc(t.local)}${t.runs?` · ~${t.runs}× (${t.batTotal?t.batTotal+' bat.':'grátis'})`:''}</div></div>
      <span class="q">${zFmtInt(t.qty)}</span>
     </div>`).join('')}</div>
    </div>`).join(''):empty('Nenhum material pendente para as metas desta equipe.','proud')}
   </section>
  </div>`;
 }
 return `<div class="zzz-eq-top">
  <div class="zzz-note-box"><p class="meta">A HoYoLAB não mostra os times salvos dentro do jogo, então eles não têm como vir sozinhos. O que vem da conta: os times que você usar no Shiyu Defense e no Deadly Assault (temporada atual ou anterior), além do nível de cada agente e Bangboo que você tem, marcados com ★ ao montar um time aqui.</p></div>
  <button type="button" class="btn${teams.length?'':' pri'}" data-act="ztmnew">${ic('plus')}Nova equipe</button>
 </div>
 ${teams.length?tcards+detail:sec('Suas equipes','',empty('Monte sua primeira equipe com até 3 agentes para calcular os materiais que faltam e o roteiro de farm do dia.'),'amber')}`;
}
function zReportRows(){
 const cfg=zCfg(),cap=zCapInfo(cfg.interKnot);
 return zOwnedAgs().map(r=>{
  const a=ZD.agMap[r.aid];if(!a)return null;
  const wp=r.wid?ZD.wpMap[r.wid]:null,sk=Array.isArray(r.sk)?r.sk:[1,1,1,1,1];
  const lv=r.lv||1,atCap=lv>=cap.nivelMax;
  const d4=r.d4?ZD.dsMap[r.d4]?.nome:'';const d2=r.d2?ZD.dsMap[r.d2]?.nome:'';
  return {a,r,lv,atCap,cap:cap.nivelMax,el:a.elEsp||ZD.dados.elementos[a.el]?.nome||'',esp:ZD.dados.especialidades[a.esp]?.nome||'',fac:ZD.dados.faccoes[a.fac]?.nome||'',skStr:sk.join('/'),core:ZCORE[r.core||0],wpNome:wp?wp.nome:'—',wpLv:wp?(r.wlv||1):'',wpRef:wp?(r.wref||1):'',discos:[d4?'4× '+d4:'',d2?'2× '+d2:''].filter(Boolean).join(' + ')};
 }).filter(Boolean).sort((x,y)=>(y.lv-x.lv)||(x.a.rank===y.a.rank?x.a.nome.localeCompare(y.a.nome,'pt-BR'):x.a.rank==='S'?-1:1));
}
export function zExportCSV(){
 const rows=zReportRows();
 if(!rows.length){toast('Marque seus agentes na aba Agentes antes de exportar.');return}
 const q=v=>'"'+String(v??'').replace(/"/g,'""')+'"';
 const head=['Agente','Rank','Atributo','Especialidade','Facção','Nível','Teto Inter-Knot','No Teto','Promoção','Mindscape','Núcleo','Habilidades (B/E/A/S/C)','Motor Equipado','Nível Motor','Refinamento','Discos'];
 const lines=[head.map(q).join(';')];
 for(const x of rows){
  lines.push([x.a.nome,x.a.rank,x.el,x.esp,x.fac,x.lv,x.cap,x.atCap?'Sim':'Não',x.r.promo??zPromoForLv(x.lv-1),'M'+(x.r.mind||0),x.core,x.skStr,x.wpNome,x.wpLv,x.wpRef,x.discos].map(q).join(';'));
 }
 dl('\uFEFF'+lines.join('\r\n'),`zzz-relatorio-${today()}.csv`);
 toast('Relatório CSV baixado');
}
function zRelatorioView(){
 const cfg=zCfg(),cap=zCapInfo(cfg.interKnot),rows=zReportRows();
 const atCap=rows.filter(x=>x.atCap).length,sCnt=rows.filter(x=>x.a.rank==='S').length;
 const avgLv=rows.length?(rows.reduce((s,x)=>s+x.lv,0)/rows.length).toFixed(1):'0';
 return `<div class="fgrid">
  <section class="card fspan" style="--c:var(--amber)">
   <div class="ch zzz-ch-stack"><h2>Relatório da conta ZZZ</h2><div class="x no-print">
    <button type="button" class="btn sm" data-act="zcsv">${ic('imp')}Baixar CSV</button>
    <button type="button" class="btn sm pri" data-act="zprint">${ic('print')}Imprimir / PDF</button>
   </div></div>
   <p class="meta mb-3">Gerado em ${new Date().toLocaleDateString('pt-BR')} · Versão ${esc(ZD.dados.versao)} · Inter-Knot ${cfg.interKnot||50} (${esc(cap.patente)} · teto Nv. ${cap.nivelMax})</p>
   <div class="zzz-kpis zzz-kpis-4 zzz-kpi-surface mb-4">
    <div class="zzz-kpi"><div class="k">Agentes possuídos</div><div class="v">${rows.length}</div></div>
    <div class="zzz-kpi"><div class="k">Agentes S</div><div class="v">${sCnt}</div></div>
    <div class="zzz-kpi"><div class="k">No teto do IK</div><div class="v in">${atCap}<span class="of">/ ${rows.length}</span></div></div>
    <div class="zzz-kpi"><div class="k">Nível médio</div><div class="v">${avgLv}</div></div>
   </div>
   ${rows.length?`<div class="zzz-twrap"><table class="zzz-tbl"><thead><tr>
    <th>Agente</th><th>Rank</th><th>Atributo / Esp.</th><th>Nível</th><th>Status IK</th><th>Mind.</th><th>Núcleo</th><th>Habilidades</th><th>Motor</th><th>Discos</th>
   </tr></thead><tbody>${rows.map(x=>`<tr>
    <td><div class="agcell">${zImg(x.a.icone,x.a.nome,'sm',ZEL_COL[x.a.el],ZRK_COL[x.a.rank])}<b>${esc(x.a.nome)}</b></div></td>
    <td><span class="zzz-rk" style="--rk:${ZRK_COL[x.a.rank]}">${x.a.rank}</span></td>
    <td>${esc(x.el)} · ${esc(x.esp)}</td>
    <td><b>Nv. ${x.lv}</b> <span class="meta">P${x.r.promo??zPromoForLv(x.lv-1)}</span></td>
    <td><span class="zzz-badge ${x.atCap?'cap':'below'}">${x.atCap?'No teto':'Falta p/ '+x.cap}</span></td>
    <td>M${x.r.mind||0}</td>
    <td>${x.core}</td>
    <td>${esc(x.skStr)}</td>
    <td>${esc(x.wpNome)}${x.wpLv?` <span class="meta">Nv.${x.wpLv} R${x.wpRef}</span>`:''}</td>
    <td>${x.discos?`${esc(x.discos)} <span class="zzz-badge ${x.r.dst==='pronto'?'cap':''}">${x.r.dst==='pronto'?'pronto':'em and.'}</span>`:'—'}</td>
   </tr>`).join('')}</tbody></table></div>`
   :empty('Nenhum agente na sua conta ainda. Marque os que você tem na aba Agentes para montar o relatório.')}
  </section>
 </div>`;
}
export async function zSyncNow(){
 if(!window.MV||!MV.zzzSync){toast('A sincronização com a HoYoLAB só funciona com o app conectado ao servidor.');return}
 if(zUi.syncing)return;
 zUi.syncing=true;render();
 try{
  const r=await MV.zzzSync();
  if(!r.skipped&&!r.busy&&MV.zzzGachaSync&&((r.pullsPend||0)>0||(r.pullsTotal||0)<40)){
   try{await MV.zzzGachaSync()}catch(x){}
  }
  await connect();
  zUi.syncing=false;render();
  if(r.skipped)toast('Sincronizado há menos de 30 s. Dados já estão recentes.');
  else if(r.busy)toast('Já há uma sincronização em andamento.');
  else{
   const pts=[`${r.agents||0} agentes`];
   if(r.interKnot)pts.push('IK '+r.interKnot);
   if(r.bangboos)pts.push(r.bangboos+' Bangboos');
   if(r.teams)pts.push(r.teams+' '+pl(r.teams,'equipe'));
   if(r.gachaCur)pts.push('policromos e pity');
   if(r.banners)pts.push(r.banners+' banners');
   if(r.pullsAdded)pts.push('+'+r.pullsAdded+' puxadas');
   toast('HoYoLAB sincronizada: '+pts.join(' · '));
  }
 }catch(e){
  zUi.syncing=false;
  const c=zCfg(true);c.syncErr=e?.message||'Não consegui sincronizar com a HoYoLAB.';c.syncErrAt=Date.now();
  save('zzz');render();
  toast(c.syncErr);
 }
}
/* Mantém a bateria e as diárias em dia: lê só as notas da HoYoLAB (1 chamada) ao abrir o hub */
let zNoteTry=0;
export function zAutoNote(force){
 if(!window.MV||!MV.zzzNote||zUi.syncing||zUi.noteBusy)return;
 const c=zCfg();if(!c.syncAt)return;
 const now=Date.now();
 if(!force&&(now-(c.syncNote?.at||0)<10*60e3||now-zNoteTry<5*60e3))return;
 zNoteTry=now;zUi.noteBusy=true;if(force)render();
 MV.zzzNote().then(()=>connect()).catch(e=>{if(force)toast(e?.message||'Não consegui ler a bateria na HoYoLAB.')}).finally(()=>{zUi.noteBusy=false;if(route()==='zzz')render()});
}
/* Histórico de sinais, moedas e pity em dia: ao abrir o hub, lê a HoYoLAB se a última leitura passou de 15 min */
let zGachaTry=0;
function zAutoGacha(){
 if(!window.MV||!MV.zzzGachaSync||zUi.syncing||zUi.gachaBusy)return;
 const c=zCfg();if(!c.syncAt)return;
 const now=Date.now(),last=Math.max(Number(c.pullsAt)||0,Number(c.gacha?.syncAt)||0);
 if(now-last<15*60e3||now-zGachaTry<5*60e3)return;
 zGachaTry=now;zUi.gachaAuto=true;
 MV.zzzGachaSync().then(r=>connect().then(()=>{if(r&&r.added)toast(`Histórico de sinais: +${r.added} ${pl(r.added,'puxada nova','puxadas novas')}`)})).catch(()=>{}).finally(()=>{zUi.gachaAuto=false;if(route()==='zzz')render()});
}
export async function zGachaSyncNow(){
 if(!window.MV||!MV.zzzGachaSync){toast('A sincronização precisa do app conectado ao servidor.');return}
 if(zUi.gachaBusy)return;
 zUi.gachaBusy=true;render();
 try{
  const r=await MV.zzzGachaSync();
  await connect();
  zUi.gachaBusy=false;render();
  toast(r.skipped?'Histórico lido agora há pouco.':`HoYoLAB: ${r.added} puxadas novas (total: ${r.total})${r.gachaCur?' · moedas e pity atualizados':''}${r.pend?' · toque de novo para buscar o resto':''}`);
 }catch(e){
  zUi.gachaBusy=false;render();
  toast(e?.message||'Não consegui puxar moedas e histórico da HoYoLAB.');
 }
}
function zComputePullPity(pulls){
 const byCh=new Map(),res=new Map();
 for(const p of pulls){
  const k=Number(p.tp)||0;
  let arr=byCh.get(k);
  if(!arr){arr=[];byCh.set(k,arr)}
  arr.push(p);
 }
 for(const arr of byCh.values()){
  let cnt=0,seenS=false;
  for(let i=arr.length-1;i>=0;i--){
   cnt++;
   if(arr[i].rk==='S'){
    res.set(arr[i],seenS||cnt>1?`${cnt}º`:'S');
    cnt=0;seenS=true;
   }
  }
 }
 return res;
}
function zPityRing(cur,max){
 // Sem dado (conta sem sincronização), o anel fica vazio com travessão em vez de um 0 que parece real.
 const semDado=cur==null;
 const C=219.9,n=Math.max(0,Number(cur)||0),m=Math.max(1,Number(max)||90);
 const dash=(Math.min(1,n/m)*C).toFixed(1);
 return `<div class="zzz-pity-anel-wrap">
  <svg class="zzz-pity-anel-svg" viewBox="0 0 84 84" aria-hidden="true">
   <circle class="zzz-anel-trilho" cx="42" cy="42" r="35" fill="none" stroke-width="5.5"/>
   <circle class="zzz-anel-arco" cx="42" cy="42" r="35" fill="none" stroke-width="5.5" stroke-linecap="round" stroke-dasharray="${dash} ${C}" transform="rotate(-90 42 42)"/>
  </svg>
  <span class="zzz-pity-centro num"><span class="zzz-pity-cur">${semDado?'—':n}</span><span class="zzz-pity-max">/${m}</span></span>
 </div>`;
}
function zSinaisView(){
 const cfg=zCfg(),g=cfg.gacha||{poly:0,tapes:0,pity:0,guar:false,interKnotPass:false,alvo:''};
 const poly=Math.max(0,Number(g.poly)||0),tapes=Math.max(0,Number(g.tapes)||0),pity=Math.max(0,Math.min(89,Number(g.pity)||0));
 const pityW=g.pityW==null?null:Math.max(0,Math.min(79,Number(g.pityW)||0));
 const mono=Math.max(0,Number(g.mono)||0),stdTapes=Math.max(0,Number(g.stdTapes)||0),boopon=Math.max(0,Number(g.boopon)||0);
 const pullsNow=Math.floor((poly+mono)/160)+tapes;
 const toSoft=Math.max(0,74-pity),toHard=Math.max(0,90-pity),toGuar=g.guar?toHard:toHard+90;
 const sync=!!g.syncAt,now=Date.now(),banners=zBanners(),evs=(zCal()?.eventos||[]).filter(e=>Date.parse(e.fim)>now).sort((a,b)=>Date.parse(a.ini)-Date.parse(b.ini));
 const evsRem=evs.reduce((s,e)=>s+Math.max(0,(e.mono||0)-(e.got||0)),0);
 const memDate=g.memberAte?new Date(g.memberAte).toLocaleDateString('pt-BR',{day:'2-digit',month:'2-digit'}):'';
 const alvoB=banners.find(b=>b.id===g.alvo)||banners.find(b=>zBannerStatus(b,now).st==='ativo')||null;
 let prevHtml='';
 if(alvoB){
  const fimMs=Date.parse(alvoB.fim),daysLeft=Math.max(0,Math.ceil((fimMs-now)/864e5));
  // 60/dia das diárias + 90/dia enquanto a Inter-Knot Membership durar + o que ainda falta pegar nos eventos que abrem antes do fim
  const memDays=g.interKnotPass?(g.memberAte?Math.max(0,Math.min(daysLeft,Math.floor((g.memberAte-now)/864e5))):daysLeft):0;
  const evPoly=evs.filter(e=>Date.parse(e.ini)<fimMs).reduce((s,e)=>s+Math.max(0,(e.mono||0)-(e.got||0)),0);
  const extraPulls=Math.floor((daysLeft*60+memDays*90+evPoly)/160);
  const totalEnd=pullsNow+extraPulls;
  const okHard=totalEnd>=toHard,okGuar=totalEnd>=toGuar;
  prevHtml=`<div class="zzz-ikbar zzz-tile-vidro">
   <div class="grow">
    <div class="zzz-prev-head"><b>Objetivo: ${esc(alvoB.titulo)}</b> <span class="meta">(${esc(alvoB.fase)} · ${daysLeft} ${pl(daysLeft,'dia')} até o fim)</span></div>
    <div class="meta mt-1">Com 60 Policromos/dia das diárias${memDays?` + 90/dia da Inter-Knot Membership (${memDays} ${pl(memDays,'dia')})`:''}${evPoly?` + ${zFmtInt(evPoly)} de eventos ainda por pegar`:''}, você acumula ~<b>+${extraPulls} tiros</b> → total previsto: <b>${totalEnd} tiros</b>.</div>
    <div class="zzz-status-row mt-2">
     <span class="zzz-badge ${okHard?'cap':'below'}">${okHard?'Chega ao pity de 90 até o fim':'Faltam '+Math.max(0,toHard-totalEnd)+' tiros p/ pity 90'}</span>
     <span class="zzz-badge ${okGuar?'cap':'below'}">${okGuar?'Garantido até o fim':'Faltam '+Math.max(0,toGuar-totalEnd)+' tiros p/ garantido'}</span>
    </div>
   </div>
  </div>`;
 }
 const wish=(Array.isArray(cfg.wish)?cfg.wish:[]).slice().sort((a,b)=>(a.prio||2)-(b.prio||2));
 const pulls=Array.isArray(cfg.pulls)?cfg.pulls:[];
 const pullPityMap=zComputePullPity(pulls);
 const chs=[[2001,'Exclusivo'],[3001,'Motor'],[1001,'Estável'],[5001,'Bangboo']];
 const chName=tp=>(chs.find(x=>x[0]===Number(tp))||[0,'Outro'])[1];
 const flt=zUi.pullFlt||(pulls.some(p=>p.rk==='S')?'S':'all');
 const shownPulls=pulls.filter(p=>{
  if(flt==='S')return p.rk==='S';
  if(flt==='ag')return !!ZD.agMap[p.itemId]||/avatar|agent|personag/i.test(p.itemType||'');
  if(flt==='SA')return p.rk==='S'||p.rk==='A';
  return true;
 }).slice(0,60);
 return `<div class="zzz-reg-corpo">
  <section class="zzz-pity-grade" aria-label="Contagem de pity">
   <button type="button" class="zzz-pity-tile zzz-tile-vidro" data-act="zzpityinfo" data-k="ag" aria-label="Pity de Agente ${pity} de 90">
    ${zPityRing(pity,90)}
    <span class="zzz-pity-rotulo">Agente</span>
   </button>
   <button type="button" class="zzz-pity-tile zzz-tile-vidro" data-act="zzpityinfo" data-k="wp" aria-label="Pity de Motor ${pityW==null?'sem dado':pityW+' de 80'}">
    ${zPityRing(pityW,80)}
    <span class="zzz-pity-rotulo">Motor</span>
   </button>
  </section>

  <section class="zzz-tiros-box zzz-tile-vidro" aria-label="Tiros e planejamento">
   <div class="zzz-tiros-linha">
    <div class="zzz-tiros-it"><span class="zzz-tiros-k">Tiros</span><b class="zzz-tiros-v num">${pullsNow}</b><span class="zzz-tiros-sub num">${zFmtInt(poly)} Poli.${mono?' + '+zFmtInt(mono)+' Mono':''} · ${tapes} Fitas</span></div>
    <div class="zzz-tiros-it"><span class="zzz-tiros-k">Pity 90</span><b class="zzz-tiros-v num">${toHard}</b><span class="zzz-tiros-sub num">soft: ${toSoft}</span></div>
    <div class="zzz-tiros-it"><span class="zzz-tiros-k">${g.guar?'Garantido':'50/50'}</span><b class="zzz-tiros-v num">${toGuar}</b><span class="zzz-tiros-sub">${g.guar?'100% banner':'pior caso'}</span></div>
   </div>
   ${stdTapes||boopon?`<div class="zzz-tiros-extra num">Outras fitas: ${stdTapes} Est. · ${boopon} Boopon</div>`:''}
   ${sync?`<div class="zzz-gacha-box">
    <div class="zzz-status-row">
     <span class="zzz-badge ${g.guar?'cap':''}">${g.guar?'Próximo S garantido':'Próximo S no 50/50'}</span>
     ${g.guarW!=null?`<span class="zzz-badge ${g.guarW?'cap':''}">${g.guarW?'Próximo motor S garantido':'Motor S no 75/25'}</span>`:''}
     <span class="zzz-badge ${g.interKnotPass?'cap':''}">${g.interKnotPass?'Inter-Knot Membership ativa'+(memDate?' até '+memDate:''):'Sem Inter-Knot Membership'}</span>
    </div>
    <label class="zzz-field">Banner objetivo<select id="z-alvo"><option value="">— Banner em andamento —</option>${banners.map(b=>`<option value="${esc(b.id)}"${g.alvo===b.id?' selected':''}>${esc(b.fase)} · ${esc(b.titulo)}</option>`).join('')}</select></label>
   </div>`:`<form data-form="zgacha" class="zzz-gacha-box">
    <div class="two">
     <label>Polychromes<input type="number" name="poly" min="0" max="999999" value="${poly}"></label>
     <label>Encrypted Master Tapes<input type="number" name="tapes" min="0" max="9999" value="${tapes}"></label>
    </div>
    <div class="two">
     <label>Pity atual (0–89)<input type="number" id="zg-pity" name="pity" min="0" max="89" value="${pity}"></label>
     <label>Banner objetivo<select name="alvo"><option value="">— Escolher banner —</option>${banners.map(b=>`<option value="${esc(b.id)}"${g.alvo===b.id?' selected':''}>${esc(b.fase)} · ${esc(b.titulo)}</option>`).join('')}</select></label>
    </div>
    <div class="zzz-gacha-foot">
     <label class="inl"><input type="checkbox" class="ck" name="guar" ${g.guar?'checked':''}> Próximo S garantido</label>
     <label class="inl"><input type="checkbox" class="ck" name="pass" ${g.interKnotPass?'checked':''}> Inter-Knot Membership</label>
     <button type="submit" class="btn sm ml-a">Salvar</button>
    </div>
   </form>`}
  </section>
  ${prevHtml}

  <section id="zzz-desejos-sec" aria-label="Lista de desejos">
   <div class="zzz-secao-cab">
    <h2 class="zzz-secao-rotulo">Desejos</h2>
    <button type="button" class="zzz-secao-link" data-act="zwishadd"><span>Adicionar</span>${zSvg('plus','zzz-ic-svg zzz-ic-svg-14')}</button>
   </div>
   ${wish.length?`<div class="zzz-recomp-grade" role="group" aria-label="Agentes e motores desejados">${wish.map(w=>{
    const item=w.tipo==='wp'?ZD.wpMap[w.itemId]:ZD.agMap[w.itemId];
    if(!item)return '';
    const owned=w.tipo==='wp'?zWpRec(w.itemId)?.owned:zAgRec(w.itemId)?.owned;
    const sub=(w.tipo==='wp'?'Motor':'Agente')+(owned?' · Possuo':'')+(w.nota?' · '+w.nota:'');
    return `<div class="zzz-recomp-tile zzz-tile-vidro zzz-wish-card">
     <button type="button" class="zzz-recomp-main" data-act="${w.tipo==='wp'?'zwp':'zag'}" data-id="${item.id}" aria-label="${esc(item.nome)}, ${esc(sub)}">
      ${w.tipo==='wp'?zItemTile(item.icone,item.nome,'44','motor'):zAgentPhoto(item,'44')}
      <span class="zzz-recomp-txt">
       <span class="zzz-desejo-nome">${esc(item.nome)}</span>
       <span class="zzz-recomp-nome">${esc(sub)}</span>
      </span>
     </button>
     <button type="button" class="zzz-wish-del" data-act="zwishdel" data-id="${esc(w.id)}" aria-label="Remover ${esc(item.nome)}">${zSvg('x','zzz-ic-svg zzz-ic-svg-14')}</button>
    </div>`;
   }).join('')}</div>`:`<p class="zzz-vazio-txt">Nenhum desejo salvo ainda.</p>`}
  </section>

  ${evs.length?`<section aria-label="Recompensas">
   <div class="zzz-secao-cab">
    <h2 class="zzz-secao-rotulo">Eventos com Policromos</h2>
    <span class="zzz-secao-meta num">+${zFmtInt(evsRem)} restantes</span>
   </div>
   <div class="zzz-recomp-grade" role="group" aria-label="Recompensas disponíveis">${evs.map((e,idx)=>{
    const ini=Date.parse(e.ini),fim=Date.parse(e.fim),on=now>=ini,got=Number(e.got)||0,tot=Number(e.mono)||0,falta=Math.max(0,tot-got);
    const icPath='it/100941.webp';
    return `<div class="zzz-recomp-tile zzz-tile-vidro${falta===0?' done':''}">
     ${zItemTile(icPath,e.nome,'44')}
     <span class="zzz-recomp-txt">
      <span class="zzz-recomp-val num">${falta?'+'+zFmtInt(falta):'Concluído'}</span>
      <span class="zzz-recomp-nome">${esc(e.nome)}</span>
      <span class="zzz-ev-cd num" data-zcd="${esc(on?e.fim:e.ini)}" data-zmode="${on?'ativo':'breve'}">${on?'Termina em '+zFmtCd(fim-now):'Começa em '+zFmtCd(ini-now)}</span>
     </span>
    </div>`;
   }).join('')}</div>
  </section>`:''}

  <section aria-label="Histórico de sinais">
   <div class="zzz-secao-cab">
    <h2 class="zzz-secao-rotulo">Histórico</h2>
    <div class="zzz-flt-grupo" role="group" aria-label="Filtro do histórico">
     ${[['S','Rank S'],['ag','Agentes'],['all','Todos']].map(([k,l])=>`<button type="button" class="zzz-flt-alvo" data-act="zpullflt" data-v="${k}" aria-pressed="${flt===k}"><span class="zzz-flt-op${flt===k?' ativo':''}">${l}</span></button>`).join('')}
    </div>
   </div>
   ${pulls.length?(shownPulls.length?`<ul class="zzz-lista">${shownPulls.map(p=>{
    const ag=ZD.agMap[p.itemId],wp=ZD.wpMap[p.itemId],bb=ZD.bbMap[p.itemId];
    const icPath=ag?.icone||wp?.icone||bb?.icone||'';
    const nome=ag?.nome||wp?.nome||bb?.nome||p.nm;
    const isS=p.rk==='S';
    const actAttr=ag?` data-act="zag" data-id="${ag.id}"`:wp?` data-act="zwp" data-id="${wp.id}"`:'';
    const tag=actAttr?'button':'div';
    const avHtml=ag?zAgentPhoto(ag,'42'):icPath?zItemTile(icPath,nome,'42',wp?'motor':'mat'):`<span class="zzz-ag-foto zzz-ag-foto-42${isS?' rank-s':''}"><span class="zzz-ag-init">${esc(p.rk)}</span></span>`;
    const tiro=pullPityMap.get(p)||p.rk;
    return `<li class="zzz-hist-li"><${tag}${tag==='button'?' type="button"':''} class="zzz-hist-linha"${actAttr}>
     <span class="zzz-hist-av">${avHtml}${isS?`<span class="zzz-selo-rank-s" aria-label="Rank S"><svg viewBox="0 0 24 24" aria-hidden="true">${Z_IC.starS}</svg></span>`:''}</span>
     <span class="zzz-hist-mid"><span class="zzz-linha-ttl">${esc(nome)}</span><span class="zzz-hist-sub">${esc(chName(p.tp))}${p.tm?' · '+esc(p.tm.slice(0,10)):''}</span></span>
     <span class="zzz-hist-tiro num">${esc(tiro)}</span>
    </${tag}></li>`;
   }).join('')}</ul>`:'<p class="zzz-vazio-txt">Nenhuma puxada nesse filtro.</p>')
   :'<p class="zzz-vazio-txt">Toque em Puxar HoYoLAB abaixo para trazer suas puxadas e pity direto da conta.</p>'}
   <details class="zzz-det-box mt-3"><summary>Importar por link manual (authkey) — opcional</summary>
    <form data-form="zgachaimp" class="qa mt-2">
     <input type="text" name="url" placeholder="https://public-operation-nap-sg.hoyoverse.com/...authkey=..." aria-label="Link do histórico de sinais" required>
     <button type="submit" class="btn sm" ${zUi.gachaBusy?'disabled':''}>Importar</button>
    </form>
   </details>
  </section>

  <div class="zzz-rodape-inline">
   <button type="button" class="zzz-btn-primario" data-act="zgachasync" ${zUi.gachaBusy?'disabled':''}>${zUi.gachaBusy?'Puxando…':'Puxar HoYoLAB'}</button>
  </div>
 </div>`;
}
export function zOpenWishDlg(){
 const ags=ZD.dados.agentes.slice().sort((a,b)=>a.nome.localeCompare(b.nome,'pt-BR'));
 const wps=ZD.dados.motores.slice().sort((a,b)=>a.nome.localeCompare(b.nome,'pt-BR'));
 $('#layer').innerHTML=sheet(`
  <h2>Adicionar à lista de desejos</h2>
  <label>Agente ou Motor<select name="alvo" required>
   <optgroup label="Agentes">${ags.map(a=>`<option value="ag:${a.id}">[${a.rank}] ${esc(a.nome)}</option>`).join('')}</optgroup>
   <optgroup label="Motores">${wps.map(w=>`<option value="wp:${w.id}">[${w.rank}] ${esc(w.nome)}</option>`).join('')}</optgroup>
  </select></label>
  <fieldset><legend>Prioridade</legend><div class="seg"><label><input type="radio" name="prio" value="1" checked>Alta</label><label><input type="radio" name="prio" value="2">Média</label><label><input type="radio" name="prio" value="3">Baixa</label></div></fieldset>
  <label>Observação (opcional)<input type="text" name="nota" maxlength="60" placeholder="Ex.: M0 + assinatura, reprise…"></label>
  <div class="btns"><span class="sp"></span><button type="button" class="btn" data-act="close">Cancelar</button><button type="submit" class="btn pri">Adicionar</button></div>
 `,'Lista de desejos','form','data-form="zwish"');
}
export function zBatteryState(now=Date.now()){
 const cfg=zCfg(),reg=ZD.regras?.bateria||{maximo:240,recargaMinutos:6};
 const max=reg.maximo||240,secPer=(reg.recargaMinutos||6)*60;
 let cur=Number(cfg.bat)||0,baseAt=Number(cfg.batAt)||now,src='manual';
 if(cfg.syncNote&&cfg.syncNote.at>=baseAt){
  src='hoyolab';
  const elapsed=Math.max(0,Math.floor((now-cfg.syncNote.at)/1000));
  const remSec=Math.max(0,(Number(cfg.syncNote.restoreSec)||0)-elapsed);
  const fullInMs=remSec*1000;
  cur=remSec<=0?max:Math.max(0,max-Math.ceil(remSec/secPer));
  return {cur,max,fullAt:now+fullInMs,fullInMs,src,note:cfg.syncNote};
 }
 const gained=Math.floor(Math.max(0,now-baseAt)/(secPer*1000));
 cur=Math.min(max,Math.max(0,cur+gained));
 const remPts=Math.max(0,max-cur);
 const remMs=remPts<=0?0:remPts*secPer*1000-((Math.max(0,now-baseAt))%(secPer*1000));
 return {cur,max,fullAt:now+remMs,fullInMs:remMs,src,note:cfg.syncNote||null};
}
function zResetTimes(now=Date.now()){
 const R=ZD.regras?.reset||{utcOffsetHoras:-5,diarioHoraServidor:4,semanalDiaSemana:1,semanalHoraServidor:4,shiyuReferenciaIso:'2026-12-04T04:00:00-05:00',shiyuCicloDias:14,deadlyAssaultReferenciaIso:'2026-12-11T04:00:00-05:00',deadlyAssaultCicloDias:14};
 const offMs=(R.utcOffsetHoras??-5)*3600e3;
 // Trabalha em relógio deslocado para o fuso do servidor em UTC
 const srv=new Date(now+offMs);
 const dNext=new Date(Date.UTC(srv.getUTCFullYear(),srv.getUTCMonth(),srv.getUTCDate(),R.diarioHoraServidor??4,0,0));
 if(dNext.getTime()<=srv.getTime())dNext.setUTCDate(dNext.getUTCDate()+1);
 const dailyAt=dNext.getTime()-offMs;
 // Próxima segunda 04:00 do servidor
 const wd=srv.getUTCDay(),targetWd=R.semanalDiaSemana??1;
 let addD=(targetWd-wd+7)%7;
 const wNext=new Date(Date.UTC(srv.getUTCFullYear(),srv.getUTCMonth(),srv.getUTCDate()+addD,R.semanalHoraServidor??4,0,0));
 if(wNext.getTime()<=srv.getTime())wNext.setUTCDate(wNext.getUTCDate()+7);
 const weeklyAt=wNext.getTime()-offMs;
 const cycleNext=(refIso,days)=>{
  const ref=Date.parse(refIso),step=(days||14)*864e5;
  if(isNaN(ref))return weeklyAt;
  // próxima virada depois de agora (a referência pode estar no futuro: aí ela mesma é a próxima)
  return ref+(Math.floor((now-ref)/step)+1)*step;
 };
 // Fim real da temporada lido da conta (index da HoYoLAB); a regra de ciclo fica só como reserva
 const T=zCal()?.temporadas||{},fimOf=k=>{const t=Date.parse(T[k]?.fim||'');return t>now?t:0};
 const shiyuSync=fimOf('shiyu'),daSync=fimOf('da');
 return {
  dailyAt,
  weeklyAt,
  shiyuAt:shiyuSync||cycleNext(R.shiyuReferenciaIso,R.shiyuCicloDias),
  deadlyAt:daSync||cycleNext(R.deadlyAssaultReferenciaIso,R.deadlyAssaultCicloDias),
  seasonSync:!!(shiyuSync||daSync),
 };
}
function zFmtFullAt(ms,now=Date.now()){
 if(ms<=now+1000)return 'Bateria cheia!';
 const d=new Date(ms),t=new Date(now);
 const sameDay=d.getFullYear()===t.getFullYear()&&d.getMonth()===t.getMonth()&&d.getDate()===t.getDate();
 const hm=pad(d.getHours())+':'+pad(d.getMinutes());
 return (sameDay?'Enche hoje às ':'Enche amanhã às ')+hm+' ('+zFmtCd(ms-now)+')';
}
const zShortStep=s=>String(s||'').replace(/^Simulação HIA:\s*/i,'').replace(/^Desafio de Especialista:\s*/i,'').replace(/^Caça Notória \((?:grátis|extra)\):\s*/i,'').replace(/\s*—\s*conferir nome no jogo/i,'');
export function zTodayCard(){
 if(ZD.st==='idle'&&S.zzz.length&&!zTodayCard.q){zTodayCard.q=1;(window.requestIdleCallback||(f=>setTimeout(f,300)))(()=>{zTodayCard.q=0;if(ZD.st==='idle')zInit()},{timeout:2500})}
 zAutoNote();
 const now=Date.now(),bat=zBatteryState(now);
 const active=ZD.st==='ok'?zBanners().map(b=>({b,s:zBannerStatus(b,now)})).filter(x=>x.s.st==='ativo').sort((a,b)=>a.s.ms-b.s.ms):[];
 const soon=active[0]||null;
 const teams=zTeams(),tm=teams[0]||null;
 let farmTxt='Crie uma equipe no Hub ZZZ para ver a rotina de farm do dia.';
 if(tm&&ZD.st==='ok'){
  const plan=zBuildFarmPlan(zTeamMats(tm)),d1=plan.days[0];
  if(d1&&d1.steps.length)farmTxt=`${tm.nome}: ${d1.steps.slice(0,2).map(st=>`${st.titulo} (${st.runs}×)`).join(' · ')}`;
  else farmTxt=`${tm.nome}: metas já atingidas!`;
 }else{
  const ztk=S.tasks.find(x=>!x.done&&/^\[ZZZ/.test(x.title));
  if(ztk)farmTxt=ztk.title;
 }
 return sec('Zenless Zone Zero',`<a class="btn sm" href="#zzz">Abrir hub</a>`,`
  <div class="figs sm">
   <div class="fig"><div class="k">Bateria</div><div class="v">${bat.cur}<span class="of">/ ${bat.max}</span></div><div class="meta">${esc(zFmtFullAt(bat.fullAt,now))}</div></div>
   <div class="fig"><div class="k">Banner acabando</div><div class="v zzz-v-sm c-amber">${soon?esc(soon.b.titulo):'—'}</div><div class="meta">${soon?esc(soon.s.lbl):(ZD.st==='load'?'Carregando…':'Nenhum banner ativo')}</div></div>
   <div class="fig"><div class="k">Farm do dia</div><div class="meta c-ink mt-1">${esc(farmTxt)}</div></div>
  </div>
 `,'amber','h-zzz','zzz');
}
function zFmtFullClock(ms,now=Date.now()){
 if(ms<=now+1000)return 'cheia agora';
 const d=new Date(ms),t=new Date(now);
 const sameDay=d.getFullYear()===t.getFullYear()&&d.getMonth()===t.getMonth()&&d.getDate()===t.getDate();
 const hm=pad(d.getHours())+':'+pad(d.getMinutes());
 return (sameDay?'cheia ':'cheia amanhã ')+hm;
}
function zHeroBatRing(pct,cur,max){
 const C=307.9,dash=(Math.min(100,Math.max(0,pct))/100*C).toFixed(1);
 return `<div class="zzz-bat-anel-wrap">
  <svg class="zzz-bat-anel-svg" viewBox="0 0 112 112" aria-hidden="true">
   <circle class="zzz-anel-trilho" cx="56" cy="56" r="49" fill="none" stroke-width="6"/>
   <circle class="zzz-anel-arco" cx="56" cy="56" r="49" fill="none" stroke-width="6" stroke-linecap="round" stroke-dasharray="${dash} ${C}" transform="rotate(-90 56 56)"/>
  </svg>
  <div class="zzz-bat-anel-miolo">
   <img class="zzz-bat-anel-img" src="/zzz/img/it/501.webp" alt="Carga de Bateria">
   <div class="zzz-bat-num-linha num"><span class="zzz-bat-atual">${cur}</span><span class="zzz-bat-max">/${max}</span></div>
  </div>
 </div>`;
}
function zDailyLocal(create){
 const c=zCfg(create),td=today();
 if(!c.dailyHoje||c.dailyHoje.dt!==td){
  const fresh={dt:td,cafe:false,vhs:false,scratch:false};
  if(create)c.dailyHoje=fresh;
  return fresh;
 }
 return c.dailyHoje;
}
function zTabsBarHtml(){
 const tabs=[['visao','Início'],['agentes','Agentes'],['motores','Motores'],['equipes','Equipes'],['sinais','Registro'],['relatorio','Relatório']];
 return `<div class="zzz-tabs-wrap"><div class="zzz-tabs" role="tablist" aria-label="Seções do ZZZ">${tabs.map(([k,l])=>{const on=zUi.tab===k||(k==='sinais'&&zUi.tab==='banners');return `<button type="button" data-act="ztab" data-v="${k}" aria-pressed="${on}"><span>${l}</span></button>`}).join('')}</div></div>`;
}
function zVisao(){
 const cfg=zCfg(),cap=zCapInfo(cfg.interKnot),now=Date.now(),bat=zBatteryState(now),rs=zResetTimes(now);
 const pct=Math.min(100,Math.round(bat.cur/bat.max*100));
 const wkKey=String(rs.weeklyAt);
 const nhDone=cfg.nhWk===wkKey?Math.min(3,Math.max(0,Number(cfg.nhDone)||0)):0;
 const hl=bat.src==='hoyolab',n=bat.note||{};
 const locDay=zDailyLocal(false);
 const VHS={SaleStateNo:['Locadora fechada: abra hoje',0],SaleStateDoing:['Locadora aberta',1],SaleStateDone:['Locadora: receita para coletar',0]};
 const daily=hl?[
  n.vitMax?[`Atividade diária ${n.vit||0}/${n.vitMax}`,(n.vit||0)>=n.vitMax]:null,
  n.cardSign?[n.cardSign==='CardSignDone'?'Raspadinha feita':'Raspadinha pendente',n.cardSign==='CardSignDone']:null,
  VHS[n.vhs]||null,
  n.bounty?[`Comissões ${n.bounty.cur}/${n.bounty.max}`,n.bounty.cur>=n.bounty.max]:null,
  n.weekly?[`Semanal ${n.weekly.cur}/${n.weekly.max}`,n.weekly.cur>=n.weekly.max]:null,
 ].filter(Boolean):[];
 const cafeDone=!!locDay.cafe;
 const vhsDone=hl&&n.vhs?n.vhs==='SaleStateDoing':!!locDay.vhs;
 const scratchDone=hl&&n.cardSign?n.cardSign==='CardSignDone':!!locDay.scratch;
 const owned=zOwnedAgs(),atCap=owned.filter(r=>(r.lv||1)>=cap.nivelMax),below=owned.filter(r=>(r.lv||1)<cap.nivelMax);
 const wOwned=zOwnedWps(),bbOwned=zOwnedBbs(),teams=zTeams();
 const tm=teams[0]||null;
 // Agente em destaque no Plano: prioriza agente da 1ª equipe abaixo do teto, depois possuído abaixo do teto, depois catálogo
 const tmAgs=tm?(tm.ags||[]).map(id=>ZD.agMap[id]).filter(Boolean):[];
 const featAg=tmAgs.find(a=>(zAgRec(a.id)?.lv||1)<cap.nivelMax)||tmAgs[0]||(below[0]&&ZD.agMap[below[0].aid])||(owned[0]&&ZD.agMap[owned[0].aid])||ZD.agMap[1601]||ZD.dados.agentes[0];
 const featRec=featAg?zAgRec(featAg.id):null;
 const featLv=featRec?.lv||1;
 const featPct=Math.min(100,Math.max(4,Math.round(featLv/Math.max(1,cap.nivelMax)*100)));
 const wish=(Array.isArray(cfg.wish)?cfg.wish:[]).slice().sort((a,b)=>(a.prio||2)-(b.prio||2));
 const wishAg=wish.map(w=>w.tipo==='ag'?ZD.agMap[w.itemId]:null).find(Boolean)||zBanners().map(b=>ZD.agMap[(b.agentesS||[])[0]]).find(Boolean)||null;
 const hojeTile=(k,lbl,icKey,done)=>`<button type="button" class="zzz-hoje-tile zzz-tile-vidro${done?' feito':''}" data-act="zzdia" data-k="${k}" aria-pressed="${done}" aria-label="${esc(lbl)}, ${done?'feita':'pendente'}">
  <span class="zzz-hoje-estado${done?' feito':''}" aria-hidden="true">${done?zSvg('check','zzz-check-svg','0 0 16 16'):''}</span>
  ${zSvg(icKey,'zzz-ic-jogo zzz-ic-jogo-32','0 0 32 32')}
  <span class="zzz-tile-lb">${esc(lbl)}</span>
 </button>`;
 const heroHtml=`<section class="zzz-hero" aria-label="Bateria atual">
  <div class="zzz-bat-bloco">
   ${zHeroBatRing(pct,bat.cur,bat.max)}
   <div class="zzz-bat-info">
    <span class="zzz-bat-sub">Bateria</span>
    <p class="zzz-bat-cheia num">${esc(zFmtFullClock(bat.fullAt,now))}</p>
    ${hl?`<button type="button" class="zzz-hero-sync" data-act="znote" ${zUi.noteBusy?'disabled':''}>${zSvg('sync','zzz-ic-svg zzz-ic-svg-14')}<span>${zUi.noteBusy?'Lendo…':'Atualizar'}</span></button>`:''}
   </div>
  </div>
 </section>`;
 const hojeSec=`<section aria-label="Hoje">
  <div class="zzz-secao-cab"><h2 class="zzz-secao-rotulo">Hoje</h2></div>
  <div class="zzz-hoje-grade" role="group" aria-label="Rotina diária do jogo">
   ${hojeTile('cafe','Café','cafe',cafeDone)}
   ${hojeTile('vhs','Locadora','locadora',vhsDone)}
   ${hojeTile('scratch','Raspadinha','raspadinha',scratchDone)}
  </div>
 </section>`;
 const planoSec=`<section aria-label="Plano">
  <div class="zzz-secao-cab">
   <h2 class="zzz-secao-rotulo">Plano</h2>
   <button type="button" class="zzz-secao-link" data-act="ztab" data-v="equipes" aria-label="Abrir equipes"><span>Equipes</span>${zSvg('right','zzz-ic-svg zzz-ic-svg-14')}</button>
  </div>
  ${featAg?`<button type="button" class="zzz-plano-card zzz-tile-vidro" data-act="zag" data-id="${featAg.id}" aria-label="Abrir agente ${esc(featAg.nome)}">
   ${zAgentPhoto(featAg,'48')}
   <div class="zzz-plano-info">
    <div class="zzz-plano-topo">
     <span class="zzz-plano-nome">${esc(featAg.nome)}</span>
     <span class="zzz-plano-nv num">Nv. ${featLv}/${cap.nivelMax}</span>
    </div>
    <div class="zzz-trilho" aria-hidden="true"><span class="zzz-trilho-fill" style="width:${featPct}%"></span></div>
   </div>
   ${zSvg('right','zzz-ic-svg zzz-ic-svg-16 zzz-chev-suave')}
  </button>`:''}
  ${tm?`<button type="button" class="zzz-btn-primario zzz-btn-primario-gap" data-act="zsendfarm" data-id="${esc(tm.id)}" data-days="1">Enviar para Tarefas</button>`
  :`<button type="button" class="zzz-btn-primario zzz-btn-primario-gap" data-act="ztmnew">Montar equipe para Tarefas</button>`}
 </section>`;
 const atalhosSec=`<section aria-label="Atalhos">
  <div class="zzz-secao-cab"><h2 class="zzz-secao-rotulo">Atalhos</h2></div>
  <div class="zzz-atalhos-grade" role="group" aria-label="Áreas do jogo">
   <button type="button" class="zzz-atalho-tile zzz-tile-vidro" ${featAg?`data-act="zag" data-id="${featAg.id}"`:'data-act="ztab" data-v="agentes"'}>
    ${featAg?zAgentPhoto(featAg,'44'):`<span class="zzz-atalho-ic-slot" aria-hidden="true">${zSvg('nucleo','zzz-ic-jogo zzz-ic-jogo-28','0 0 32 32')}</span>`}
    <span class="zzz-atalho-lb">Agente</span>
   </button>
   <button type="button" class="zzz-atalho-tile zzz-tile-vidro" data-act="ztab" data-v="sinais">
    <span class="zzz-atalho-ic-slot" aria-hidden="true">${zSvg('sinal','zzz-ic-jogo zzz-ic-jogo-28','0 0 32 32')}</span>
    <span class="zzz-atalho-lb">Registro</span>
   </button>
   <button type="button" class="zzz-atalho-tile zzz-tile-vidro" data-act="zzresets">
    <span class="zzz-atalho-ic-slot" aria-hidden="true">${zSvg('reset','zzz-ic-jogo zzz-ic-jogo-28','0 0 32 32')}</span>
    <span class="zzz-atalho-lb">Resets</span>
   </button>
   <button type="button" class="zzz-atalho-tile zzz-tile-vidro" data-act="zzdesejos">
    ${wishAg?zAgentPhoto(wishAg,'44'):`<span class="zzz-atalho-ic-slot" aria-hidden="true">${zSvg('sinal','zzz-ic-jogo zzz-ic-jogo-28','0 0 32 32')}</span>`}
    <span class="zzz-atalho-lb">Desejos</span>
   </button>
  </div>
 </section>`;
 const acctSec=`<section id="zzz-resets-sec" class="zzz-sec" aria-label="Conta e resets">
  <div class="zzz-secao-cab">
   <h2 class="zzz-secao-rotulo">Resets e conta</h2>
   ${cfg.ikAt?`<span class="zzz-badge cap">IK ${cfg.interKnot} · da conta</span>`:`<label class="zzz-ik-in"><span>Inter-Knot</span><input type="number" id="z-ik" min="1" max="60" value="${cfg.interKnot||50}" aria-label="Nível Inter-Knot"></label>`}
  </div>
  <p class="zzz-acct-sub">${esc(cap.patente)} · Teto de agente Nv. ${cap.nivelMax}${cfg.syncAt?' · HoYoLAB '+relTime(cfg.syncAt):''}</p>
  ${!hl?`<div class="zzz-bat-man zzz-tile-vidro">
   <button type="button" class="btn sm" data-act="zbatadd" data-v="-40">−40</button>
   <button type="button" class="btn sm" data-act="zbatadd" data-v="-60">−60</button>
   <button type="button" class="btn sm" data-act="zbatadd" data-v="60">+60 Café</button>
   <input type="number" id="z-bat" class="zzz-bat-in" min="0" max="240" value="${bat.cur}" aria-label="Bateria atual">
  </div>`:''}
  ${daily.length?`<div class="zzz-daily-list">${daily.map(([t,ok])=>`<span class="zzz-badge zzz-daily-pill ${ok?'cap':'below'}"><i class="zzz-pdot"></i>${esc(t)}</span>`).join('')}</div>`:''}
  <div class="zzz-resets">
   <div class="fig zzz-reset zzz-tile-vidro"><div class="k">Reset diário</div><div class="v num" data-zcd="${new Date(rs.dailyAt).toISOString()}" data-zmode="reset">${zFmtCd(rs.dailyAt-now)}</div></div>
   <div class="fig zzz-reset zzz-tile-vidro"><div class="k">Reset semanal / Caça Notória</div><div class="v num" data-zcd="${new Date(rs.weeklyAt).toISOString()}" data-zmode="reset">${zFmtCd(rs.weeklyAt-now)}</div></div>
   <div class="fig zzz-reset zzz-tile-vidro"><div class="k">Shiyu Defense</div><div class="v num" data-zcd="${new Date(rs.shiyuAt).toISOString()}" data-zmode="reset">${zFmtCd(rs.shiyuAt-now)}</div></div>
   <div class="fig zzz-reset zzz-tile-vidro"><div class="k">Deadly Assault</div><div class="v num" data-zcd="${new Date(rs.deadlyAt).toISOString()}" data-zmode="reset">${zFmtCd(rs.deadlyAt-now)}</div></div>
  </div>
  <div class="zzz-nh-bar zzz-tile-vidro">
   <span class="meta">Caça Notória grátis desta semana: <b class="num">${nhDone} / 3</b></span>
   <div class="zzz-nh-btns">
    ${[1,2,3].map(x=>`<button type="button" class="btn sm${nhDone>=x?' on':''}" data-act="znh" data-n="${x}" data-wk="${wkKey}">${x}ª</button>`).join('')}
    ${nhDone>0?`<button type="button" class="btn sm" data-act="znh" data-n="0" data-wk="${wkKey}">Zerar</button>`:''}
   </div>
  </div>
  <div class="zzz-meta-grid zzz-tile-vidro">
   <div><span class="meta">Meus agentes</span><b class="num">${owned.length}/${ZD.dados.agentes.length}</b></div>
   <div><span class="meta">No teto do IK</span><b class="num">${atCap.length}/${owned.length}</b></div>
   <div><span class="meta">Meus motores</span><b class="num">${wOwned.length}</b></div>
   ${bbOwned.length?`<div><span class="meta">Meus Bangboos</span><b class="num">${bbOwned.length}/${(ZD.dados.bangboos||[]).length}</b></div>`:''}
   <div><span class="meta">Equipes</span><b class="num">${teams.length}</b></div>
  </div>
 </section>`;
 const belowHtml=below.length?`<section class="zzz-sec" aria-label="Agentes abaixo do teto"><div class="zzz-secao-cab"><h2 class="zzz-secao-rotulo">Abaixo do teto</h2><button type="button" class="zzz-secao-link" data-act="ztab" data-v="agentes"><span>Ver todos</span>${zSvg('right','zzz-ic-svg zzz-ic-svg-14')}</button></div><div class="zzz-grid">${below.slice(0,6).map(r=>{const a=ZD.agMap[r.aid];if(!a)return '';return zAgCard(a,r,cap)}).join('')}</div></section>`:'';
 return `${cfg.syncErr?`<div class="banner no-print zzz-err-banner"><span><b>HoYoLAB:</b> ${esc(cfg.syncErr)} Você pode continuar editando seus agentes manualmente.</span></div>`:''}
 ${heroHtml}
 <div class="zzz-corpo">
  ${hojeSec}
  ${planoSec}
  ${atalhosSec}
  ${zTabsBarHtml()}
  ${acctSec}
  <section class="zzz-sec" aria-label="Banners"><div class="zzz-secao-cab"><h2 class="zzz-secao-rotulo">Banner atual e próximos</h2><span class="zzz-secao-meta">${zCal()?.banners?.length?'Calendário da HoYoLAB':'v'+esc(ZD.dados.versao)}</span></div>${zRenderBanners(false)}</section>
  ${belowHtml}
 </div>`;
}
function zAgCard(a,rec,cap){
 const own=!!(rec&&rec.owned),lv=rec?.lv||1,atCap=own&&lv>=cap.nivelMax;
 const elCol=ZEL_COL[a.el]||'#f28c38',rkCol=ZRK_COL[a.rank]||'#aab6ec';
 const elNm=ZD.dados.elementos[a.el]?.nome||'',espNm=ZD.dados.especialidades[a.esp]?.nome||'';
 const wp=rec?.wid?ZD.wpMap[rec.wid]:null;
 return `<button type="button" class="zzz-card${own?' owned':''}" style="--ec:${elCol};--rk:${rkCol}" data-act="zag" data-id="${a.id}">
  <div class="zzz-top">${zImg(a.icone,a.nome,'',elCol,rkCol)}<div class="zzz-head-txt">
   <div class="zzz-nm-row"><span class="zzz-rk" style="--rk:${rkCol}">${a.rank}</span><span class="zzz-nm">${esc(a.nome)}</span></div>
   <div class="zzz-sub"><span class="zzz-dot" style="--ec:${elCol}"></span><span>${esc(a.elEsp||elNm)} · ${esc(espNm)}</span></div>
  </div></div>
  ${own?`<div class="zzz-ag-stat"><span class="zzz-lv">Nv. ${lv}</span><span class="zzz-badge ${atCap?'cap':'below'}">${atCap?'No teto IK':'Falta p/ '+cap.nivelMax}</span></div>
  <div class="zzz-tags">
   <span class="zzz-badge">M${rec.mind||0}</span><span class="zzz-badge">Núcleo ${ZCORE[rec.core||0]}</span>${rec.d4||rec.d2?`<span class="zzz-badge ${rec.dst==='pronto'?'cap':''}">Discos ${rec.dst==='pronto'?'prontos':'em andamento'}</span>`:''}${wp?`<span class="zzz-badge zzz-wp-tag" title="${esc(wp.nome)}">${esc(wp.nome.slice(0,18))}${wp.nome.length>18?'…':''}</span>`:''}
  </div>`:'<div class="zzz-tags"><span class="zzz-badge zzz-muted-tag">Não possuo</span></div>'}
 </button>`;
}
function zAgentesView(){
 const cfg=zCfg(),cap=zCapInfo(cfg.interKnot),q=norm(zUi.q);
 const els=Object.entries(ZD.dados.elementos),esps=Object.entries(ZD.dados.especialidades);
 const list=ZD.dados.agentes.filter(a=>{
  const rec=zAgRec(a.id),own=!!(rec&&rec.owned);
  if(zUi.own==='yes'&&!own)return false;
  if(zUi.own==='no'&&own)return false;
  if(zUi.own==='below'&&(!own||(rec.lv||1)>=cap.nivelMax))return false;
  if(zUi.rk&&a.rank!==zUi.rk)return false;
  if(zUi.el&&String(a.el)!==zUi.el)return false;
  if(zUi.esp&&String(a.esp)!==zUi.esp)return false;
  if(q&&!norm(a.nome+' '+a.en+' '+(ZD.dados.faccoes[a.fac]?.nome||'')).includes(q))return false;
  return true;
 }).sort((a,b)=>{
  const oa=zAgRec(a.id)?.owned?1:0,ob=zAgRec(b.id)?.owned?1:0;
  if(oa!==ob)return ob-oa;
  if(a.rank!==b.rank)return a.rank==='S'?-1:1;
  return a.nome.localeCompare(b.nome,'pt-BR');
 });
 return `<div class="zzz-flt">
  <input type="search" id="z-aq" value="${esc(zUi.q)}" placeholder="Buscar agente ou facção…" aria-label="Buscar agente">
  <div class="zzz-flt-sel">
   <select id="z-aown" aria-label="Filtro de posse"><option value="all"${zUi.own==='all'?' selected':''}>Todos (${ZD.dados.agentes.length})</option><option value="yes"${zUi.own==='yes'?' selected':''}>Meus agentes (${zOwnedAgs().length})</option><option value="below"${zUi.own==='below'?' selected':''}>Abaixo do teto IK</option><option value="no"${zUi.own==='no'?' selected':''}>Não possuo</option></select>
   <select id="z-ark" aria-label="Raridade"><option value="">Rank</option><option value="S"${zUi.rk==='S'?' selected':''}>Rank S</option><option value="A"${zUi.rk==='A'?' selected':''}>Rank A</option></select>
   <select id="z-ael" aria-label="Atributo"><option value="">Atributo</option>${els.map(([id,e])=>`<option value="${id}"${zUi.el===id?' selected':''}>${esc(e.nome)}</option>`).join('')}</select>
   <select id="z-aesp" aria-label="Especialidade"><option value="">Especialidade</option>${esps.map(([id,e])=>`<option value="${id}"${zUi.esp===id?' selected':''}>${esc(e.nome)}</option>`).join('')}</select>
  </div>
 </div>
 <div id="zares" class="part"><p class="meta mb-2">Mostrando ${list.length} agentes · teto atual para Inter-Knot ${cfg.interKnot||50}: <b>Nv. ${cap.nivelMax}</b>. Toque em um agente para editar nível, habilidades, núcleo e motor.</p>
 ${list.length?`<div class="zzz-grid">${list.map(a=>zAgCard(a,zAgRec(a.id),cap)).join('')}</div>`:empty('Nenhum agente combina com esses filtros.','sleepy')}</div>`;
}
function zMotoresView(){
 const q=norm(zUi.wq),esps=Object.entries(ZD.dados.especialidades);
 const cats=[...new Set(Object.values(ZD.obt).map(o=>o.cat).filter(Boolean))].sort();
 const list=ZD.dados.motores.filter(w=>{
  const rec=zWpRec(w.id),own=!!(rec&&rec.owned),obt=ZD.obt[w.id];
  if(zUi.wown==='yes'&&!own)return false;
  if(zUi.wown==='no'&&own)return false;
  if(zUi.wrk&&w.rank!==zUi.wrk)return false;
  if(zUi.wesp&&String(w.esp)!==zUi.wesp)return false;
  if(zUi.wcat&&(!obt||obt.cat!==zUi.wcat))return false;
  if(q&&!norm(w.nome+' '+w.en+' '+(obt?.texto||'')).includes(q))return false;
  return true;
 }).sort((a,b)=>{
  const oa=zWpRec(a.id)?.owned?1:0,ob=zWpRec(b.id)?.owned?1:0;
  if(oa!==ob)return ob-oa;
  const ord={S:0,A:1,B:2};
  if(ord[a.rank]!==ord[b.rank])return ord[a.rank]-ord[b.rank];
  return a.nome.localeCompare(b.nome,'pt-BR');
 });
 return `<div class="zzz-flt">
  <input type="search" id="z-wq" value="${esc(zUi.wq)}" placeholder="Buscar motor ou forma de obtenção…" aria-label="Buscar motor">
  <div class="zzz-flt-sel">
   <select id="z-wown" aria-label="Filtro de posse"><option value="all"${zUi.wown==='all'?' selected':''}>Todos (${ZD.dados.motores.length})</option><option value="yes"${zUi.wown==='yes'?' selected':''}>Meus motores (${zOwnedWps().length})</option><option value="no"${zUi.wown==='no'?' selected':''}>Não possuo</option></select>
   <select id="z-wrk" aria-label="Raridade"><option value="">Rank</option><option value="S"${zUi.wrk==='S'?' selected':''}>Rank S</option><option value="A"${zUi.wrk==='A'?' selected':''}>Rank A</option><option value="B"${zUi.wrk==='B'?' selected':''}>Rank B</option></select>
   <select id="z-wesp" aria-label="Especialidade"><option value="">Especialidade</option>${esps.map(([id,e])=>`<option value="${id}"${zUi.wesp===id?' selected':''}>${esc(e.nome)}</option>`).join('')}</select>
   <select id="z-wcat" aria-label="Como obter"><option value="">Obtenção</option>${cats.map(c=>`<option value="${esc(c)}"${zUi.wcat===c?' selected':''}>${esc(c)}</option>`).join('')}</select>
  </div>
 </div>
 <div id="zwres" class="part"><p class="meta mb-2">Mostrando ${list.length} motores (W-Engines). Toque para ver a passiva, forma de obtenção e cadastrar nível/refinamento.</p>
 ${list.length?`<div class="zzz-grid">${list.map(w=>{
  const rec=zWpRec(w.id),own=!!(rec&&rec.owned),obt=ZD.obt[w.id],rkCol=ZRK_COL[w.rank]||'#aab6ec';
  return `<button type="button" class="zzz-card${own?' owned':''}" style="--ec:${rkCol};--rk:${rkCol}" data-act="zwp" data-id="${w.id}">
   <div class="zzz-top">${zImg(w.icone,w.nome,'',rkCol,rkCol)}<div class="zzz-head-txt">
    <div class="zzz-nm-row"><span class="zzz-rk" style="--rk:${rkCol}">${w.rank}</span><span class="zzz-nm">${esc(w.nome)}</span></div>
    <div class="zzz-sub">${esc(ZD.dados.especialidades[w.esp]?.nome||'')} · ATQ ${w.atk||'—'} · ${esc(w.sub||'')}</div>
   </div></div>
   <div class="zzz-tags">
    ${own?`<span class="zzz-badge cap">Nv. ${rec.lv||1}</span><span class="zzz-badge">Ref. ${rec.ref||1}</span>${rec.obt>1?`<span class="zzz-badge">${rec.obt} cópias</span>`:''}`:''}
    ${obt?`<span class="zzz-badge obt">${esc(obt.cat)}</span>`:''}
   </div>
  </button>`}).join('')}</div>`:empty('Nenhum motor combina com esses filtros.','sleepy')}</div>`;
}
export function zOpenAg(aid){
 const a=ZD.agMap[aid];if(!a)return;
 const cfg=zCfg(),cap=zCapInfo(cfg.interKnot),rec=zAgRec(aid)||{owned:false,lv:1,promo:0,mind:0,sk:[1,1,1,1,1],core:0,wid:0,wlv:1,wref:1};
 const wps=ZD.dados.motores.slice().sort((x,y)=>(x.esp===a.esp?0:1)-(y.esp===a.esp?0:1)||({S:0,A:1,B:2}[x.rank]-{S:0,A:1,B:2}[y.rank])||x.nome.localeCompare(y.nome,'pt-BR'));
 const curLv=rec.lv||1,atCap=rec.owned&&curLv>=cap.nivelMax,lvPct=Math.min(100,Math.max(4,Math.round(curLv/Math.max(1,cap.nivelMax)*100)));
 // Agente lido da conta: nível, habilidades, núcleo, motor e discos em uso vêm da HoYoLAB; aqui só as metas de discos
 const hl=rec.src==='hoyolab'&&rec.owned,ro=hl?' disabled':'';
 const matsCap=zNeedForAgent(a,rec,{lv:cap.nivelMax,sk:11,core:6,wlv:cap.nivelMax});
 const agPlan=zBuildFarmPlan(matsCap);
 const planTasks=agPlan.tasks.filter(t=>t.farmavel&&t.runs>0).sort((x,y)=>x.prio-y.prio||y.batTotal-x.batTotal).slice(0,5);
 const matEntries=Object.entries(matsCap).sort((x,y)=>Number(x[0])-Number(y[0]));
 const tm=zTeams().find(t=>(t.ags||[]).includes(a.id))||null;
 const tmMates=tm?(tm.ags||[]).map(id=>ZD.agMap[id]).filter(Boolean):[];
 const heroPath=a.retrato||a.icone;
 const init=esc(zInitials(a.nome));
 const wpCur=rec.wid?ZD.wpMap[rec.wid]:null;
 const wpShow=wpCur||(a.motorSig?ZD.wpMap[a.motorSig]:null);
 const d4Obj=rec.d4?ZD.dsMap[rec.d4]:null,d2Obj=rec.d2?ZD.dsMap[rec.d2]:null;
 const discIconPath=d4Obj?.icone||d2Obj?.icone||'';
 const discLbl=d4Obj&&d2Obj?'4 + 2':d4Obj?'4×':d2Obj?'2×':'—';
 const coreMatId=Object.keys(a.core?.[3]||a.core?.[5]||{}).find(k=>k!=='10'&&/^1100/.test(k));
 const coreMatPath=coreMatId?ZD.dados.materiais[coreMatId]?.icone:'';
 const skArr=Array.isArray(rec.sk)?rec.sk:[1,1,1,1,1];
 $('#layer').innerHTML=sheet(`
  <header class="zzz-topbar-sub">
   <button type="button" class="zzz-tb-ico" data-act="close" aria-label="Voltar">${zSvg('back')}</button>
   <span class="zzz-sub-ttl">Agente</span>
   <button type="button" class="zzz-tb-ico zzz-tb-ico-suave" data-act="zzagedit" aria-label="Editar, equipe e mais opções">${zSvg('more')}</button>
  </header>
  <div class="zzz-sub-corpo">
   <section class="zzz-ag-cab" aria-label="${esc(a.nome)}">
    <div class="zzz-ag-cab-info">
     <div class="zzz-ag-nome-row">
      <h2 class="zzz-ag-nome">${esc(a.nome)}</h2>
      <span class="zzz-tag-rank${a.rank==='S'?' is-s':''}">Rank ${a.rank}</span>
     </div>
     <div class="zzz-ag-nv-bloco">
      <div class="zzz-ag-nv-row num">
       <span class="zzz-ag-nv-cur">Nv. ${curLv}</span>
       <span class="zzz-ag-nv-alvo">${cap.nivelMax}</span>
      </div>
      <div class="zzz-trilho" aria-hidden="true"><span class="zzz-trilho-fill" style="width:${lvPct}%"></span></div>
     </div>
    </div>
    <div class="zzz-ag-retrato-palco">
     ${heroPath?`<img class="zzz-ag-retrato-corpo" src="/zzz/img/${esc(heroPath)}" alt="Retrato de ${esc(a.nome)}" data-zinit="${init}">`:`<span class="zzz-ag-retrato-init">${init}</span>`}
    </div>
   </section>

   <section aria-label="Habilidades">
    <div class="zzz-secao-cab"><h3 class="zzz-secao-rotulo">Habilidades</h3></div>
    <div class="zzz-hab-grade" role="group" aria-label="Níveis das cinco habilidades">
     ${ZSK_NM.map((nm,i)=>`<button type="button" class="zzz-hab-tile zzz-tile-vidro" data-act="zzagedit" aria-label="${esc(nm)} nível ${skArr[i]||1}">
      ${zSvg('sk'+i,'zzz-ic-jogo zzz-ic-jogo-28','0 0 32 32')}
      <span class="zzz-hab-nv num">${skArr[i]||1}</span>
     </button>`).join('')}
    </div>
   </section>

   <section aria-label="Equipamento">
    <div class="zzz-secao-cab"><h3 class="zzz-secao-rotulo">Equipamento</h3></div>
    <div class="zzz-equip-grade" role="group" aria-label="Motor, discos e núcleo">
     <button type="button" class="zzz-equip-tile zzz-tile-vidro" ${wpCur?`data-act="zwp" data-id="${wpCur.id}"`:'data-act="zzagedit"'} aria-label="Motor ${esc(wpShow?.nome||'nenhum')}">
      ${zItemTile(wpShow?.icone||'',wpShow?.nome||'Motor','48','motor')}
      <span class="zzz-equip-k">Motor</span>
      <span class="zzz-equip-v num">${wpCur?`Nv. ${rec.wlv||1} · R${rec.wref||1}`:'—'}</span>
     </button>
     <button type="button" class="zzz-equip-tile zzz-tile-vidro" data-act="zzagedit" aria-label="Discos ${esc(discLbl)}">
      ${zItemTile(discIconPath,d4Obj?.nome||d2Obj?.nome||'Discos','48','disco')}
      <span class="zzz-equip-k">Discos</span>
      <span class="zzz-equip-v num">${discLbl}</span>
     </button>
     <button type="button" class="zzz-equip-tile zzz-tile-vidro" data-act="zzagedit" aria-label="Núcleo ${ZCORE[rec.core||0]} Mindscape ${rec.mind||0}">
      ${zItemTile(coreMatPath,'Material de Núcleo','48','nucleo')}
      <span class="zzz-equip-k">Núcleo</span>
      <span class="zzz-equip-v num">${ZCORE[rec.core||0]} · M${rec.mind||0}</span>
     </button>
    </div>
   </section>

   <section aria-label="Para chegar ao ${cap.nivelMax}">
    <div class="zzz-secao-cab">
     <h3 class="zzz-secao-rotulo">${atCap?'Evolução concluída':'Para chegar ao '+cap.nivelMax}</h3>
     <button type="button" class="zzz-secao-link" data-act="zinv" data-id="${tm?esc(tm.id):''}"><span>Inventário</span>${zSvg('right','zzz-ic-svg zzz-ic-svg-14')}</button>
    </div>
    ${planTasks.length?`<ul class="zzz-lista">${planTasks.map(t=>`<li class="zzz-linha-compacta">
     ${zItemTile(t.icone,t.titulo,'44')}
     <span class="zzz-linha-ttl">${esc(zShortStep(t.titulo))}</span>
     <span class="zzz-custo-bat num">${t.batTotal?`<img class="zzz-bat-mini" src="/zzz/img/it/501.webp" alt=""><span>${t.batTotal}</span>`:'<span>grátis</span>'}</span>
    </li>`).join('')}</ul>`:`<p class="zzz-vazio-txt">${rec.owned?'Agente já está no teto do seu Inter-Knot.':'Marque este agente na edição abaixo para acompanhar o progresso.'}</p>`}
   </section>

   ${tmMates.length?`<section aria-label="Equipe">
    <div class="zzz-secao-cab"><h3 class="zzz-secao-rotulo">Equipe · ${esc(tm.nome)}</h3></div>
    <div class="zag-team">${tmMates.map(m=>`<button type="button" class="zag-mate${m.id===a.id?' cur':''}" data-act="zag" data-id="${m.id}">${zAgentPhoto(m,'42')}<span>${esc(m.nome)}</span></button>`).join('')}</div>
   </section>`:''}

   <details class="zag-edit" id="zzz-ag-edit"><summary>Editar níveis, motor e discos</summary>
    <div class="zag-edit-body">
     ${hl?`<input type="hidden" name="owned" value="1"><p class="meta m0"><span class="zzz-badge cap mr-1">Da conta</span>Nível, mindscape, habilidades, núcleo, motor e discos em uso vêm da HoYoLAB${rec.detAt?' (lidos '+relTime(rec.detAt)+')':''}. Aqui você escolhe só as metas de discos.</p>`
     :`<label class="inl"><input type="checkbox" class="ck" name="owned" ${rec.owned?'checked':''}> <span>Possuo este agente na minha conta</span></label>`}
     <div class="two">
      <label>Nível do agente (1–60)<input type="number" name="lv" id="za-lv" min="1" max="60" value="${rec.lv||1}"${ro}></label>
      <label>Promoção (0–5)<input type="number" name="promo" id="za-pr" min="0" max="5" value="${rec.promo??zPromoForLv((rec.lv||1)-1)}"${ro}></label>
     </div>
     <div class="two">
      <label>Mindscape (0–6)<input type="number" name="mind" min="0" max="6" value="${rec.mind||0}"${ro}></label>
      <label>Habilidade do Núcleo (Core)<select name="core"${ro}>${ZCORE.map((l,i)=>`<option value="${i}"${(rec.core||0)===i?' selected':''}>${i===0?'Não liberado':l+' (nível '+i+')'}</option>`).join('')}</select></label>
     </div>
     <div><div class="meta mb-1">Níveis das habilidades (1–12)</div>
     <div class="zzz-sgrid">${ZSK_NM.map((nm,i)=>`<label>${nm}<input type="number" name="sk${i}" min="1" max="12" value="${rec.sk?.[i]||1}"${ro}></label>`).join('')}</div></div>
     <div class="zzz-fsec">
      <b>Motor equipado (W-Engine)</b>
      <label>Motor<select name="wid"${ro}><option value="0">Nenhum motor equipado</option>${wps.map(w=>`<option value="${w.id}"${Number(rec.wid)===w.id?' selected':''}>${w.esp===a.esp?'★ ':''}[${w.rank}] ${esc(w.nome)} (${esc(ZD.dados.especialidades[w.esp]?.nome||'')})</option>`).join('')}</select></label>
      <div class="two">
       <label>Nível do motor (1–60)<input type="number" name="wlv" min="1" max="60" value="${rec.wlv||1}"${ro}></label>
       <label>Refinamento (1–5)<input type="number" name="wref" min="1" max="5" value="${rec.wref||1}"${ro}></label>
      </div>
     </div>
     <div class="zzz-fsec">
      <div class="zzz-disc-head"><b>Discos (Drive Discs · 4 + 2)</b>
       <div class="seg w-auto"><label><input type="radio" name="dst" value="andamento"${rec.dst!=='pronto'?' checked':''}>Em andamento</label><label><input type="radio" name="dst" value="pronto"${rec.dst==='pronto'?' checked':''}>Pronto</label></div>
      </div>
      ${(()=>{const ds=ZD.dados.discos||[],opt=sel=>`<option value="0">— Nenhum —</option>`+ds.map(d=>`<option value="${d.id}"${Number(sel)===d.id?' selected':''}>${esc(d.nome)}</option>`).join('');
       const curIcons=[rec.d4,rec.d2].map(id=>ZD.dsMap[id]).filter(Boolean);
       return `${curIcons.length?`<div class="zzz-disc-cur">${curIcons.map((d,idx)=>`<div class="zzz-mat sm">${d.icone?`<img src="/zzz/img/${esc(d.icone)}" alt="">`:''}<span><b>${idx===0?'4×':'2×'}</b> ${esc(d.nome)}</span></div>`).join('')}</div>`:''}
       <div class="two"><label>Em uso · 4 peças<select name="d4"${ro}>${opt(rec.d4)}</select></label><label>Em uso · 2 peças<select name="d2"${ro}>${opt(rec.d2)}</select></label></div>
       <div class="two"><label>Objetivo · 4 peças<select name="d4g">${opt(rec.d4g)}</select></label><label>Objetivo · 2 peças<select name="d2g">${opt(rec.d2g)}</select></label></div>`})()}
     </div>
     ${rec.owned&&matEntries.length?`<details><summary>Todos os materiais até Nv. ${cap.nivelMax}</summary><div class="zzz-mats mt-2">${matEntries.map(([id,q])=>{const it=ZD.dados.materiais[id],f=zFarmOf(id);return `<div class="zzz-mat" title="${esc(f?f.nome+': '+f.dica:'')}"><span class="zzz-mat-ic">${zMatIconHtml(it?.icone,it?.nome||id)}</span><div class="zzz-mat-info"><div class="zzz-mat-nm">${esc(it?.nome||id)}</div>${f?`<div class="meta">${esc(f.modo)}</div>`:''}</div><span class="q">${zFmtInt(q)}</span></div>`}).join('')}</div></details>`:''}
     <div class="btns zag-edit-btns">${hl?'':`<button type="button" class="btn sm" data-act="zcapfill" data-cap="${cap.nivelMax}">Colocar no teto (Nv. ${cap.nivelMax})</button>`}<span class="sp"></span><button type="submit" class="btn pri">Salvar agente</button></div>
    </div>
   </details>
  </div>
  <footer class="zzz-rodape-unico">
   ${tm?`<button type="button" class="zzz-btn-primario" data-act="zsendfarm" data-id="${esc(tm.id)}" data-days="1">Enviar para Tarefas</button>`
   :agPlan.days.length?`<button type="button" class="zzz-btn-primario" data-act="zzagfarm" data-id="${a.id}">Enviar para Tarefas</button>`
   :`<button type="submit" class="zzz-btn-primario">Salvar agente</button>`}
  </footer>
 `,esc(a.nome),'form',`data-form="zag" data-id="${a.id}"`,'zag-page');
}
export function zOpenWp(wid){
 const w=ZD.wpMap[wid];if(!w)return;
 const rec=zWpRec(wid)||{owned:false,lv:1,ref:1,qty:1},obt=ZD.obt[wid],rkCol=ZRK_COL[w.rank]||'#aab6ec';
 const espNm=ZD.dados.especialidades[w.esp]?.nome||'';
 const mats60=(()=>{const m={};for(const st of w.promocao||[])for(const[k,v]of Object.entries(st))m[k]=(m[k]||0)+v;const totE=(ZD.dados.expMotor?.[w.rank]||[]).reduce((s,v)=>s+v,0);if(totE){m['301003']=Math.ceil(totE/3000);m['10']=(m['10']||0)+Math.round(totE*0.2)}return Object.entries(m)})();
 $('#layer').innerHTML=sheet(`
  <div class="zzz-dhead">
   ${zImg(w.icone,w.nome,'',rkCol,rkCol)}
   <div class="zzz-dinfo">
    <div class="zzz-dtitle"><span class="zzz-rk" style="--rk:${rkCol}">${w.rank}</span><h2>${esc(w.nome)}</h2></div>
    <div class="zzz-sub mt-1">${esc(espNm)} · ATQ máx. ${w.atk||'—'} · Sub: ${esc(w.sub||'—')}</div>
   </div>
  </div>
  <div class="zzz-fsec">
   <div><b>Como obter</b><p class="meta mt-1">${obt?`<span class="zzz-badge obt mr-1">${esc(obt.cat)}</span>${esc(obt.texto)}${obt.detalhe?' — '+esc(obt.detalhe):''}`:'Consulte a Busca de Sinal ou a Oficina Box Galaxy.'}</p></div>
   ${w.passiva?`<div><b>Passiva: ${esc(w.passiva.nome)}</b><p class="meta mt-1">${esc(w.passiva.desc)}</p></div>`:''}
  </div>
  <div class="zzz-fsec">
   ${(()=>{const eq=zOwnedAgs().filter(r=>Number(r.wid)===w.id&&r.src==='hoyolab').map(r=>ZD.agMap[r.aid]?.nome).filter(Boolean);const pts=[];if(rec.obt)pts.push(`obtido ${rec.obt}× na Busca de Sinal`);if(eq.length)pts.push('equipado em '+eq.join(', '));return pts.length?`<p class="meta m0"><span class="zzz-badge cap mr-1">Da conta</span>${esc(pts.join(' · '))}. Nível e refinamento só vêm da HoYoLAB quando o motor está equipado.</p>`:''})()}
   <label class="inl"><input type="checkbox" class="ck" name="owned" ${rec.owned?'checked':''} style="--c:var(--c-ouro)"> <b>Possuo este motor</b></label>
   <div class="two">
    <label>Nível (1–60)<input type="number" name="lv" min="1" max="60" value="${rec.lv||1}"></label>
    <label>Refinamento (1–5)<input type="number" name="ref" min="1" max="5" value="${rec.ref||1}"></label>
   </div>
   <label>Quantidade no inventário<input type="number" name="qty" min="1" max="20" value="${rec.qty||1}"></label>
   <details><summary>Materiais totais para evoluir do Nv. 1 ao 60</summary><div class="zzz-mats mt-2">${mats60.map(([id,q])=>{const it=ZD.dados.materiais[id];return `<div class="zzz-mat"><span class="zzz-mat-ic">${zMatIconHtml(it?.icone,it?.nome||id)}</span><div class="zzz-mat-nm grow">${esc(it?.nome||id)}</div><span class="q">${zFmtInt(q)}</span></div>`}).join('')}</div></details>
  </div>
  <div class="btns"><span class="sp"></span><button type="button" class="btn" data-act="close">Cancelar</button><button type="submit" class="btn pri">Salvar motor</button></div>
 `,esc(w.nome),'form',`data-form="zwp" data-id="${w.id}"`,'wide');
}
/* (vai para __init_zzz) */

export function navHTML(keys,mobile){
 const r=route(),act=mobile&&!TABS.includes(r)?'mais':r;
 const badge={tarefas:lateTasks().filter(x=>x.due<today()).length,financas:S.bills.filter(b=>!b.paid?.[ym(today())]&&daysTo(billDue(b,ym(today())))<0).length};
 return keys.map(k=>{
  const R=ROUTES.find(x=>x[0]===k)||['mais','Mais','silver'];
  const cur=k===act,isEs=k==='hermes';
  const lead=isEs?`<span class="nv-marca" aria-hidden="true">${marca(18)}</span>`:ic(k);
  return `<button class="nv${isEs?' nv-estela':''}" type="button" data-act="${k==='mais'?'more':'go'}" data-r="${k}" ${cur?'aria-current="page"':''}>${lead}<span class="lb">${R[1]}</span>${badge[k]?`<span class="n">${badge[k]}</span>`:''}</button>`;
 }).join('');
}
const DOCK_TABS=['hoje','agenda','hermes','tarefas','mais'];
// KŌBŌ 98: a casca nova (k98-casca.js) monta as abas, os ícones, a doca e a barra de tarefas.
function syncEstelaNav(r){syncCasca(r)}
function syncEstelaNavAntigo(r){
 const nav=$('#estela-nav');if(!nav)return;
 if(!nav.dataset.ready){
  nav.dataset.ready='1';
  nav.innerHTML=`<span class="es-nav-ind" aria-hidden="true"></span>
   <a class="es-ni" href="#hoje" data-r="hoje">${ic('hoje')}<span class="lb">Hoje</span></a>
   <a class="es-ni" href="#agenda" data-r="agenda">${ic('agenda')}<span class="lb">Agenda</span></a>
   <a class="es-ni es-ni-estela" href="#hermes" data-r="hermes"><span class="es-nav-marca" aria-hidden="true">${marca(27)}</span><span class="lb">Rami</span></a>
   <a class="es-ni" href="#tarefas" data-r="tarefas">${ic('tarefas')}<span class="es-ni-dot" aria-hidden="true" hidden></span><span class="lb">Tarefas</span></a>
   <button class="es-ni" type="button" data-act="menu" data-r="mais">${ic('grade')}<span class="lb">Mais</span></button>`;
  nav.addEventListener('click',e=>{
   const a=e.target.closest('a.es-ni');
   if(a&&a.getAttribute('aria-current')==='page'){
    const m=$('#main');if(m)m.scrollTo({top:0,behavior:reduce&&reduce.matches?'auto':'smooth'});
   }
  });
 }
 const act=DOCK_TABS.includes(r)?r:'mais';
 const idx=DOCK_TABS.indexOf(act);
 nav.style.setProperty('--es-nav-i',String(idx>=0?idx:0));
 const late=lateTasks().filter(x=>x.due<today()).length;
 const dot=nav.querySelector('.es-ni-dot');
 if(dot)dot.hidden=!late;
 for(const el of nav.querySelectorAll('.es-ni')){
  if(el.dataset.r===act)el.setAttribute('aria-current','page');
  else el.removeAttribute('aria-current');
 }
}
function syncZTabsFade(){
 const wrap=$('.zzz-tabs-wrap'),sc=wrap&&wrap.querySelector('.zzz-tabs');
 if(!wrap||!sc)return;
 const update=()=>{
  const max=sc.scrollWidth-sc.clientWidth;
  wrap.dataset.sl=sc.scrollLeft>4?'1':'0';
  wrap.dataset.sr=max-sc.scrollLeft>4?'1':'0';
 };
 if(!sc.dataset.fadeBound){sc.dataset.fadeBound='1';sc.addEventListener('scroll',update,{passive:true})}
 update();
}
// KŌBŌ 98: a área nova entra em degraus (styles/k98/base.css, .k-entra); some sozinha no fim.
function k98Entrada(){const m=$('#main');if(!m)return;m.classList.remove('k-entra');void m.offsetWidth;m.classList.add('k-entra');setTimeout(()=>m.classList.remove('k-entra'),900)}
let lastRoute='',lastZTab='';
let zTabHist=false;
addEventListener('popstate',()=>{
 if(route()!=='zzz'||!zTabHist||(history.state&&history.state.zTab))return;
 zTabHist=false;
 if(zUi.tab!=='visao'){zUi.tab='visao';go(render,'tab-l')}
});
export function render(){
 const r=route(),routeChanged=r!==lastRoute,zTabChanged=r==='zzz'&&zUi.tab!==lastZTab;
 lastRoute=r;if(r==='zzz')lastZTab=zUi.tab;
 // Sub-telas do ZZZ (Agentes, Motores, Registro...) ganham entrada no histórico: o Voltar do Android volta ao início do ZZZ.
 if(zTabChanged){
  const st=history.state;
  if(zUi.tab!=='visao'&&!(st&&st.zTab)){pushHist({zTab:1});zTabHist=true}
  else if(zUi.tab==='visao'&&st&&st.zTab){zTabHist=false;popHist('zTab')}
 }
 zIdx=null;
 const R=ROUTES.find(x=>x[0]===r)||ROUTES[0];
 document.title=R[0]==='hermes'?'Rami':`${R[1]} · Rami`;
 const sn=$('#snav');if(sn)sn.innerHTML=navHTML(ROUTES.map(x=>x[0]),false);
 const st=$('#stools');if(st)st.innerHTML=gavetaToolsHTML(true);
 syncEstelaNav(r);
 const actEl=document.activeElement;
 if(!routeChanged&&r==='hoje'&&actEl&&actEl.id==='hj-input'&&actEl.isConnected){
  syncFab(r);
  syncChromeInert();
  if(!actEl.dataset.hjPend){
   actEl.dataset.hjPend='1';
   actEl.addEventListener('blur',e=>{
    delete actEl.dataset.hjPend;
    if(e.relatedTarget&&e.relatedTarget.closest&&e.relatedTarget.closest('.hj-rodape'))return;
    setTimeout(()=>{if(route()==='hoje'&&document.activeElement?.id!=='hj-input')render()},180);
   },{once:true});
  }
  return;
 }
 const keep=actEl&&['nq','ntitle','nbody','cq','z-aq','z-wq','hm-input','hj-input'].includes(actEl.id)?actEl.id:null;
 const keepSel=keep&&typeof actEl.selectionStart==='number'?[actEl.selectionStart,actEl.selectionEnd]:null;
 $('#main').innerHTML=V[r]();
 // movimento (movimento.js): área nova entra em cascata; aba do ZZZ entra com direção; dia novo só na lista
 const raiz=document.documentElement;
 if(routeChanged){mvEntrada('rota');raiz.dataset.mvok='1';k98Entrada()}
 else if(zTabChanged){mvEntrada(zUi.tab==='visao'?'pop':'push');raiz.dataset.mvok='1'}
 else if(raiz.dataset.vt==='day')mvEntrada('dia');
 if(r==='zzz'){
  requestAnimationFrame(()=>{
   if(routeChanged||zTabChanged){
    const sc=$('.zzz-tabs'),curTab=sc&&sc.querySelector('button[aria-pressed="true"]');
    if(sc&&curTab){
     const target=Math.max(0,curTab.offsetLeft-(sc.clientWidth-curTab.clientWidth)/2);
     try{sc.scrollTo({left:target,behavior:reduce&&reduce.matches?'auto':'smooth'})}catch(e){}
    }
   }
   syncZTabsFade();
  });
 }
 if(r==='habitos')requestAnimationFrame(drawHab);
 if(r==='estudos')requestAnimationFrame(drawStudy);
 if(r==='zzz')zStartTick();else clearInterval(zTick);
 if(routeChanged)document.documentElement.classList.remove('fab-hide');
 syncFab(r);
 syncChromeInert();
 if(keep&&$('#'+keep)){const el=$('#'+keep);el.focus();if(keepSel&&typeof el.setSelectionRange==='function'){try{el.setSelectionRange(keepSel[0],keepSel[1])}catch(e){}}}
}

/* Atualiza só pedaços da tela (o resultado de uma busca), sem recriar o campo onde se está digitando:
   o teclado do celular não fecha, a composição de acentos não se perde e a tela não pisca. */
export function renderPart(sels){
 const tmp=document.createElement('div');tmp.innerHTML=V[route()]();
 const pairs=sels.map(s=>[$('#main').querySelector(s),tmp.querySelector(s)]);
 if(pairs.some(([a,b])=>!a||!b)){render();return}
 for(const [a,b] of pairs)a.replaceWith(b);
}



export function __set_zIdx(v) { return (zIdx = v); }

function zOpenMoreSheet(){
 const cfg=zCfg(),hl=zBatteryState(Date.now()).src==='hoyolab';
 const navItems=[
  ['visao','Início'],
  ['agentes','Agentes'],
  ['motores','Motores'],
  ['equipes','Equipes e Farm'],
  ['sinais','Registro (Sinais)'],
  ['banners','Banners'],
  ['relatorio','Relatório'],
 ];
 $('#layer').innerHTML=sheet(`
  <h2>ZZZ</h2>
  <div class="zzz-sh-grupo" role="group" aria-label="Áreas do ZZZ">
   ${navItems.map(([k,l])=>`<button type="button" class="zzz-sh-linha${zUi.tab===k?' ativo':''}" data-act="zzgo" data-v="${k}"><span>${esc(l)}</span>${zSvg('right','zzz-ic-svg zzz-ic-svg-14 zzz-chev-suave')}</button>`).join('')}
  </div>
  <div class="zzz-sh-grupo" role="group" aria-label="Ações rápidas">
   <button type="button" class="zzz-sh-linha" data-act="zzmenuact" data-k="sync"><span>Sincronizar HoYoLAB</span>${zSvg('sync','zzz-ic-svg zzz-ic-svg-16 zzz-chev-suave')}</button>
   ${hl?`<button type="button" class="zzz-sh-linha" data-act="zzmenuact" data-k="note"><span>Atualizar bateria e diárias</span>${zSvg('sync','zzz-ic-svg zzz-ic-svg-16 zzz-chev-suave')}</button>`:''}
   <button type="button" class="zzz-sh-linha" data-act="zzmenuact" data-k="inv"><span>Inventário de materiais</span>${zSvg('right','zzz-ic-svg zzz-ic-svg-14 zzz-chev-suave')}</button>
   <button type="button" class="zzz-sh-linha" data-act="zzmenuact" data-k="tmnew"><span>Nova equipe</span>${zSvg('plus','zzz-ic-svg zzz-ic-svg-16 zzz-chev-suave')}</button>
   <button type="button" class="zzz-sh-linha" data-act="zzmenuact" data-k="wish"><span>Adicionar à lista de desejos</span>${zSvg('plus','zzz-ic-svg zzz-ic-svg-16 zzz-chev-suave')}</button>
   <button type="button" class="zzz-sh-linha" data-act="zzmenuact" data-k="csv"><span>Baixar relatório CSV</span>${zSvg('right','zzz-ic-svg zzz-ic-svg-14 zzz-chev-suave')}</button>
   <button type="button" class="zzz-sh-linha" data-act="zzmenuact" data-k="print"><span>Imprimir / PDF</span>${zSvg('right','zzz-ic-svg zzz-ic-svg-14 zzz-chev-suave')}</button>
  </div>
  ${cfg.syncAt?`<p class="meta m0">HoYoLAB sincronizada ${relTime(cfg.syncAt)} · Inter-Knot ${cfg.interKnot||50}</p>`:''}
 `,'Opções do ZZZ','div','','zzz-mais-dlg');
}
function zSendAgentFarmTasks(a){
 const cfg=zCfg(),cap=zCapInfo(cfg.interKnot),rec=zAgRec(a.id)||{owned:false,lv:1,promo:0,mind:0,sk:[1,1,1,1,1],core:0,wid:0,wlv:1,wref:1};
 const plan=zBuildFarmPlan(zNeedForAgent(a,rec,{lv:cap.nivelMax,sk:11,core:6,wlv:cap.nivelMax}));
 const d=plan.days[0];
 if(!d||!d.steps.length){toast('Nenhum item farmável pendente para este agente.');return}
 const added=[],have=new Set(S.tasks.filter(x=>!x.done).map(x=>x.title+'|'+x.due));
 for(const st of d.steps){
  const title=`[ZZZ · ${a.nome}] ${st.titulo} (${st.runs}×${st.bat?' · '+st.bat+' bat.':' · grátis'})`;
  const key=title+'|'+d.data;
  if(have.has(key))continue;
  have.add(key);
  const tk={id:uid(),title,due:d.data,prio:2,done:false};
  S.tasks.push(tk);added.push(tk);
 }
 if(!added.length){toast('Essas tarefas de farm já estão na sua lista de Tarefas.');return}
 save('tasks');render();buzz(6);
 toast(`${added.length} ${pl(added.length,'tarefa de farm criada','tarefas de farm criadas')} em Tarefas`,()=>{
  const ids=new Set(added.map(x=>x.id));
  S.tasks=S.tasks.filter(x=>!ids.has(x.id));
  save('tasks');render();
 });
}
function zRegisterActions(){
 ACOES.zzmais=()=>{zOpenMoreSheet()};
 ACOES.zzgo=b=>{
  const v=b.dataset.v||'visao';
  closeLayer();
  if(zUi.tab!==v){zUi.tab=v;go(render,'soft')}
 };
 ACOES.zzregban=()=>{
  if(zUi.tab==='banners')return;
  zUi.tab='banners';
  go(render,'soft');
 };
 ACOES.zzdia=b=>{
  const k=b.dataset.k;
  const bat=zBatteryState(Date.now()),hl=bat.src==='hoyolab',n=bat.note||{};
  if(k==='vhs'&&hl&&n.vhs){
   zAutoNote(true);
   toast(n.vhs==='SaleStateDoing'?'Locadora aberta (HoYoLAB)':n.vhs==='SaleStateDone'?'Locadora: receita para coletar':'Locadora fechada — atualizando da HoYoLAB…');
   return;
  }
  if(k==='scratch'&&hl&&n.cardSign){
   zAutoNote(true);
   toast(n.cardSign==='CardSignDone'?'Raspadinha feita (HoYoLAB)':'Raspadinha pendente — atualizando da HoYoLAB…');
   return;
  }
  const d=zDailyLocal(true);
  d[k]=!d[k];
  save('zzz');render();buzz(5);
 };
 ACOES.zzresets=()=>{
  const goScroll=()=>{const el=$('#zzz-resets-sec');if(el)el.scrollIntoView({behavior:reduce&&reduce.matches?'auto':'smooth',block:'start'})};
  if(zUi.tab!=='visao'){zUi.tab='visao';render();requestAnimationFrame(goScroll)}
  else goScroll();
 };
 ACOES.zzdesejos=()=>{
  const goScroll=()=>{const el=$('#zzz-desejos-sec');if(el)el.scrollIntoView({behavior:reduce&&reduce.matches?'auto':'smooth',block:'start'})};
  if(zUi.tab!=='sinais'){zUi.tab='sinais';render();requestAnimationFrame(goScroll)}
  else goScroll();
 };
 ACOES.zzagedit=()=>{
  const det=$('#zzz-ag-edit');
  if(!det)return;
  det.open=true;
  det.scrollIntoView({behavior:reduce&&reduce.matches?'auto':'smooth',block:'start'});
 };
 ACOES.zzagfarm=b=>{
  const a=ZD.agMap[+b.dataset.id];
  if(a)zSendAgentFarmTasks(a);
 };
 ACOES.zzpityinfo=b=>{
  const g=zCfg().gacha||{};
  if(!g.syncAt){const inp=$('#zg-pity');if(inp){inp.focus();return}}
  const isWp=b.dataset.k==='wp';
  const cur=isWp?(Number(g.pityW)||0):(Number(g.pity)||0);
  const max=isWp?80:90,rem=Math.max(0,max-cur);
  const guar=isWp?(g.guarW?'garantido':'75/25'):(g.guar?'garantido':'50/50');
  toast(`${isWp?'Motor':'Agente'}: ${cur}/${max} · faltam ${rem} (${guar})`);
 };
 ACOES.zzmenuact=b=>{
  const k=b.dataset.k;
  if(k==='inv'){zOpenInvDlg(zUi.teamSel||'');return}
  if(k==='tmnew'){zOpenTeamForm(null);return}
  if(k==='wish'){zOpenWishDlg();return}
  closeLayer();
  if(k==='sync')zSyncNow();
  else if(k==='note')zAutoNote(true);
  else if(k==='csv')zExportCSV();
  else if(k==='print'){if(zUi.tab!=='relatorio'){zUi.tab='relatorio';render()}setTimeout(()=>window.print(),80)}
 };
}

// o que este arquivo executa ao abrir o app, na ordem original (chamado pelo main.js)
export function __init_zzz() {
 zRegisterActions();
 document.addEventListener('error',e=>{const t=e.target;if(!t||t.tagName!=='IMG'||t.dataset.zinit==null)return;const p=t.parentNode;t.remove();if(p)p.textContent=t.dataset.zinit},true);
 document.addEventListener('visibilitychange',()=>{if(document.hidden)clearInterval(zTick);else if(route()==='zzz')zStartTick()});
 addEventListener('resize',()=>{if(route()==='zzz')syncZTabsFade()});
 V.zzz=()=>{
  if(ZD.st==='idle')zInit();
  if(ZD.st==='load')return `<div class="wrap zzz-page pg-zzz"><header class="zzz-topbar-raiz"><h1 class="zzz-top-ttl"><span class="sr-only">Zenless Zone Zero (</span>ZZZ<span class="sr-only">)</span></h1></header><p class="zzz-vazio-txt zzz-load-msg">Carregando catálogo e regras…</p></div>`;
  if(ZD.st==='err')return `<div class="wrap zzz-page pg-zzz"><header class="zzz-topbar-raiz"><h1 class="zzz-top-ttl"><span class="sr-only">Zenless Zone Zero (</span>ZZZ<span class="sr-only">)</span></h1></header><div class="zzz-corpo"><p class="zzz-vazio-txt">${esc(ZD.err)}</p><button type="button" class="zzz-btn-primario" data-act="zreload">Tentar novamente</button></div></div>`;
  zAutoNote();zAutoGacha();
  const tab=zUi.tab||'visao';
  const isReg=tab==='sinais'||tab==='banners'||tab==='relatorio';
  if(tab==='visao'){
   return `<div class="wrap zzz-page pg-zzz" data-ztab="visao">
    <header class="zzz-topbar-raiz">
     <h1 class="zzz-top-ttl"><span class="sr-only">Zenless Zone Zero (</span>ZZZ<span class="sr-only">)</span></h1>
     <div class="zzz-top-acoes">
      <button type="button" class="zzz-tb-btn no-print${zUi.syncing?' is-busy':''}" data-act="zsync" aria-label="Atualizar da HoYoLAB" title="Sincronizar HoYoLAB" ${zUi.syncing?'disabled':''}>${zSvg('sync')}</button>
      <button type="button" class="zzz-tb-btn no-print" data-act="zzmais" aria-label="Mais opções do ZZZ" title="Mais opções">${zSvg('more')}</button>
     </div>
    </header>
    ${zVisao()}
   </div>`;
  }
  const subTitle=isReg?'Registro':tab==='agentes'?'Agentes':tab==='motores'?'Motores':'Equipes';
  const regSeg=isReg?`<div class="zzz-seg-ctrl" role="tablist" aria-label="Visões do registro">
   <button type="button" class="zzz-seg-op${tab==='sinais'?' ativo':''}" data-act="ztab" data-v="sinais" role="tab" aria-selected="${tab==='sinais'}">Sinais</button>
   <button type="button" class="zzz-seg-op${tab==='banners'?' ativo':''}" data-act="zzregban" role="tab" aria-selected="${tab==='banners'}">Banners</button>
   <button type="button" class="zzz-seg-op${tab==='relatorio'?' ativo':''}" data-act="ztab" data-v="relatorio" role="tab" aria-selected="${tab==='relatorio'}">Relatório</button>
  </div>`:'';
  const body=tab==='agentes'?zAgentesView()
   :tab==='motores'?zMotoresView()
   :tab==='equipes'?zEquipesView()
   :tab==='sinais'?zSinaisView()
   :tab==='banners'?`<div class="zzz-reg-corpo"><section aria-label="Banners">${zRenderBanners(false)}</section></div>`
   :zRelatorioView();
  return `<div class="wrap zzz-page pg-zzz is-sub" data-ztab="${esc(tab)}">
   <header class="zzz-topbar-sub">
    <button type="button" class="zzz-tb-ico" data-act="ztab" data-v="visao" aria-label="Voltar">${zSvg('back')}</button>
    <h1 class="zzz-sub-ttl">${esc(subTitle)}</h1>
    <button type="button" class="zzz-tb-ico zzz-tb-ico-suave no-print" data-act="zzmais" aria-label="Exportar CSV e mais opções">${zSvg('more')}</button>
   </header>
   <div class="zzz-sub-shell">
    ${regSeg}
    ${zTabsBarHtml()}
    <div class="tpanel zzz-panel">${body}</div>
   </div>
  </div>`;
 };
}
