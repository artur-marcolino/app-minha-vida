// Minha Vida · zzz. Gerado a partir do app de arquivo único; veja docs/ARQUITETURA.md.
import { MV } from '../api.js';
import { $, addDays, daysTo, esc, norm, pad, pl, reduce, rel, today, uid, ym } from './base.js';
import { empty, estelaAvatarUrl, ic, ROUTES, S, TABS } from './identidade.js';
import { relTime } from './banco.js';
import { connect, save } from './armazenamento.js';
import { billDue, buzz, lateTasks, ph, route, sec } from './ajudantes.js';
import { V } from './telas.js';
import { drawHab } from './habitos.js';
import { drawStudy } from './estudos-pagina.js';
import { dl } from './estudos-baralho.js';
import { gavetaToolsHTML, sheet, syncChromeInert, syncFab, toast } from './dialogos.js';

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
  if(route()==='zzz'||route()==='hoje')render();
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
function zImg(path,nome,cls,elCol,rkCol){
 const init=esc(zInitials(nome));
 const st=`--ec:${elCol||'#f28c38'};--rk:${rkCol||'#aab6ec'}`;
 if(!path)return `<div class="zzz-av ${cls||''}" style="${st}"><span>${init}</span></div>`;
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
     ${it?.icone?`<img src="/zzz/img/${esc(it.icone)}" alt="">`:''}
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
     <div class="zzz-dsteps">${d.steps.map(st=>`<div class="zzz-dstep">${st.icone?`<img src="/zzz/img/${esc(st.icone)}" alt="">`:''}<span class="zzz-dstep-t">${esc(st.titulo)} <span class="meta">(${st.runs}×)</span></span><span class="b">${st.bat?st.bat+' bat.':'grátis'}</span></div>`).join('')}</div>
    </div>`}).join('')}</div>${plan.days.length>showDays.length?`<button type="button" class="btn sm mt-3" data-act="zmorefarm">Ver todos os ${plan.days.length} dias</button>`:''}`
    :empty('Tudo pronto: esta equipe já atingiu todas as metas escolhidas.','proud')}
   </section>
   <section class="card fspan" style="--c:var(--amber)">
    <div class="ch zzz-ch-stack"><h2>Onde obter cada material que falta</h2><div class="x"><span class="meta">Toque num agente para ajustar o nível atual</span></div></div>
    <div class="zzz-ag-pills">${ags.map(a=>`<button type="button" class="btn sm" data-act="zag" data-id="${a.id}">${esc(a.nome)} · Nv. ${zAgRec(a.id)?.lv||1}</button>`).join('')}</div>
    ${Object.keys(plan.byGroup).length?Object.entries(plan.byGroup).map(([grp,list])=>`<div class="zzz-fgrp">
     <h4>${esc(grp)} <span class="cnt">· ${list.length}</span></h4>
     <div class="zzz-mats">${list.map(t=>`<div class="zzz-mat" title="${esc(t.local+(t.dica?' — '+t.dica:''))}">
      ${t.icone?`<img src="/zzz/img/${esc(t.icone)}" alt="">`:''}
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
/* Mantém a bateria e as diárias em dia: lê só as notas da HoYoLAB (1 chamada) ao abrir o hub ou a tela Hoje */
let zNoteTry=0;
export function zAutoNote(force){
 if(!window.MV||!MV.zzzNote||zUi.syncing||zUi.noteBusy)return;
 const c=zCfg();if(!c.syncAt)return;
 const now=Date.now();
 if(!force&&(now-(c.syncNote?.at||0)<10*60e3||now-zNoteTry<5*60e3))return;
 zNoteTry=now;zUi.noteBusy=true;if(force)render();
 MV.zzzNote().then(()=>connect()).catch(e=>{if(force)toast(e?.message||'Não consegui ler a bateria na HoYoLAB.')}).finally(()=>{zUi.noteBusy=false;if(route()==='zzz'||route()==='hoje')render()});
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
function zSinaisView(){
 const cfg=zCfg(),g=cfg.gacha||{poly:0,tapes:0,pity:0,guar:false,interKnotPass:false,alvo:''};
 const poly=Math.max(0,Number(g.poly)||0),tapes=Math.max(0,Number(g.tapes)||0),pity=Math.max(0,Math.min(89,Number(g.pity)||0));
 const mono=Math.max(0,Number(g.mono)||0),stdTapes=Math.max(0,Number(g.stdTapes)||0),boopon=Math.max(0,Number(g.boopon)||0);
 const pullsNow=Math.floor((poly+mono)/160)+tapes;
 const toSoft=Math.max(0,74-pity),toHard=Math.max(0,90-pity),toGuar=g.guar?toHard:toHard+90;
 const sync=!!g.syncAt,now=Date.now(),banners=zBanners(),evs=(zCal()?.eventos||[]).filter(e=>Date.parse(e.fim)>now).sort((a,b)=>Date.parse(a.ini)-Date.parse(b.ini));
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
  prevHtml=`<div class="zzz-ikbar mt-3 mb-0">
   <div class="grow">
    <b>Objetivo: ${esc(alvoB.titulo)}</b> <span class="meta">(${esc(alvoB.fase)} · ${daysLeft} ${pl(daysLeft,'dia')} até o fim)</span>
    <div class="meta mt-1">Com 60 Policromos/dia das diárias${memDays?` + 90/dia da Inter-Knot Membership (${memDays} ${pl(memDays,'dia')})`:''}${evPoly?` + ${zFmtInt(evPoly)} de eventos ainda por pegar`:''}, você acumula ~<b>+${extraPulls} tiros</b> → total previsto: <b>${totalEnd} tiros</b>.</div>
    <div class="zzz-status-row mt-2">
     <span class="zzz-badge ${okHard?'cap':'below'}">${okHard?'Chega ao pity de 90 até o fim':'Faltam '+Math.max(0,toHard-totalEnd)+' tiros p/ pity 90'}</span>
     <span class="zzz-badge ${okGuar?'cap':'below'}">${okGuar?'Garantido até o fim':'Faltam '+Math.max(0,toGuar-totalEnd)+' tiros p/ garantido'}</span>
    </div>
   </div>
  </div>`;
 }
 const wish=(Array.isArray(cfg.wish)?cfg.wish:[]).slice().sort((a,b)=>(a.prio||2)-(b.prio||2));
 const PRIO_LBL={1:'Alta',2:'Média',3:'Baixa'};
 const pulls=Array.isArray(cfg.pulls)?cfg.pulls:[];
 const chs=[[2001,'Exclusivo'],[3001,'Motor'],[1001,'Estável'],[5001,'Bangboo']];
 const chName=tp=>(chs.find(x=>x[0]===Number(tp))||[0,'Outro'])[1];
 const flt=zUi.pullFlt||(pulls.some(p=>p.rk==='S')?'S':'ag');
 const shownPulls=pulls.filter(p=>{
  if(flt==='S')return p.rk==='S';
  if(flt==='ag')return !!ZD.agMap[p.itemId]||/avatar|agent|personag/i.test(p.itemType||'');
  if(flt==='SA')return p.rk==='S'||p.rk==='A';
  return true;
 }).slice(0,80);
 return `<div class="fgrid">
  <section class="card fspan" style="--c:var(--amber)">
   <div class="ch zzz-ch-stack"><h2>Planejador de tiros (Signal Search)</h2><div class="x">
    ${g.syncAt?`<span class="zzz-badge cap">HoYoLAB · ${relTime(g.syncAt)}</span>`:''}
    <button type="button" class="btn sm pri" data-act="zgachasync" ${zUi.gachaBusy?'disabled':''}>${ic('sync')}${zUi.gachaBusy?'Puxando…':'Puxar da HoYoLAB'}</button>
   </div></div>
   <div class="zzz-kpis zzz-pull-kpis zzz-kpi-surface">
    <div class="zzz-kpi zzz-kpi-hi"><div class="k">Tiros disponíveis</div><div class="v zzz-v-hi">${pullsNow}</div><div class="meta">${zFmtInt(poly)} Policromos${mono?' + '+zFmtInt(mono)+' Mono':''} · ${tapes} Fitas</div></div>
    <div class="zzz-kpi"><div class="k">Pity Agente</div><div class="v">${pity}<span class="of">/ 90</span></div><div class="hbar zzz-pbar" style="--c:var(--amber)"><i style="width:${Math.min(100,Math.round(pity/90*100))}%"></i></div><div class="meta">Falta ${toHard} (soft: ${toSoft})</div></div>
    ${g.pityW!=null?`<div class="zzz-kpi"><div class="k">Pity Motor</div><div class="v">${g.pityW}<span class="of">/ 80</span></div><div class="hbar zzz-pbar" style="--c:var(--azure)"><i style="width:${Math.min(100,Math.round((Number(g.pityW)||0)/80*100))}%"></i></div><div class="meta">Falta ${Math.max(0,80-(Number(g.pityW)||0))}</div></div>`:`<div class="zzz-kpi"><div class="k">Falta p/ pity 90</div><div class="v">${toHard}</div></div>`}
    <div class="zzz-kpi"><div class="k">${g.guar?'Garantido (100%)':'Pior caso (50/50)'}</div><div class="v">${toGuar}</div><div class="meta">${g.guar?'Próximo S é do banner':'Se perder o 50/50'}</div></div>
    ${stdTapes||boopon?`<div class="zzz-kpi"><div class="k">Outras fitas</div><div class="v zzz-v-sm">${stdTapes} Est. · ${boopon} Boopon</div></div>`:''}
   </div>
   ${sync?`<div class="zzz-gacha-box">
    <div class="zzz-status-row">
     <span class="zzz-badge ${g.guar?'cap':''}">${g.guar?'Próximo S garantido':'Próximo S no 50/50'}</span>
     ${g.guarW!=null?`<span class="zzz-badge ${g.guarW?'cap':''}">${g.guarW?'Próximo motor S garantido':'Motor S no 75/25'}</span>`:''}
     <span class="zzz-badge ${g.interKnotPass?'cap':''}">${g.interKnotPass?'Inter-Knot Membership ativa'+(memDate?' até '+memDate:''):'Sem Inter-Knot Membership'}</span>
    </div>
    <label class="zzz-field">Banner objetivo<select id="z-alvo"><option value="">— Banner em andamento —</option>${banners.map(b=>`<option value="${esc(b.id)}"${g.alvo===b.id?' selected':''}>${esc(b.fase)} · ${esc(b.titulo)}</option>`).join('')}</select></label>
    <p class="meta m0">Policromos, fitas, pity, garantia e Membership vêm da sua conta a cada sincronização. Só o banner objetivo é escolha sua.</p>
   </div>`:`<form data-form="zgacha" class="zzz-gacha-box">
    <div class="two">
     <label>Polychromes<input type="number" name="poly" min="0" max="999999" value="${poly}"></label>
     <label>Encrypted Master Tapes<input type="number" name="tapes" min="0" max="9999" value="${tapes}"></label>
    </div>
    <div class="two">
     <label>Pity atual (0–89)<input type="number" name="pity" min="0" max="89" value="${pity}"></label>
     <label>Banner objetivo<select name="alvo"><option value="">— Escolher banner —</option>${banners.map(b=>`<option value="${esc(b.id)}"${g.alvo===b.id?' selected':''}>${esc(b.fase)} · ${esc(b.titulo)}</option>`).join('')}</select></label>
    </div>
    <div class="zzz-gacha-foot">
     <label class="inl"><input type="checkbox" class="ck" name="guar" ${g.guar?'checked':''} style="--c:var(--amber)"> Próximo S é garantido</label>
     <label class="inl"><input type="checkbox" class="ck" name="pass" ${g.interKnotPass?'checked':''} style="--c:var(--amber)"> Inter-Knot Membership (+90/dia)</label>
     <button type="submit" class="btn sm ml-a">Salvar ajustes manuais</button>
    </div>
   </form>`}
   ${prevHtml}
  </section>
  ${evs.length?`<section class="card fspan" style="--c:var(--amber)">
   <div class="ch zzz-ch-stack"><h2>Eventos com Policromos</h2><div class="x"><span class="zzz-badge below">${zFmtInt(evs.reduce((s,e)=>s+Math.max(0,(e.mono||0)-(e.got||0)),0))} ainda por pegar</span></div></div>
   <div class="zzz-ev-list">${evs.map(e=>{const ini=Date.parse(e.ini),fim=Date.parse(e.fim),on=now>=ini,got=Number(e.got)||0,tot=Number(e.mono)||0,falta=Math.max(0,tot-got),ep=tot>0?Math.min(100,Math.round(got/tot*100)):0;return `<div class="zzz-ev-row${falta===0?' done':''}">
    <div class="zzz-ev-main">
     <div class="zzz-ev-top"><span class="ttl">${esc(e.nome)}</span><span class="zzz-cd" data-zcd="${esc(on?e.fim:e.ini)}" data-zmode="${on?'ativo':'breve'}">${on?'Termina em '+zFmtCd(fim-now):'Começa em '+zFmtCd(ini-now)}</span></div>
     <div class="zzz-ev-meta"><span>${zFmtInt(got)} / ${zFmtInt(tot)} Policromos</span>${falta?`<span class="zzz-ev-rem">+${zFmtInt(falta)} restantes</span>`:'<span class="zzz-ev-ok">tudo pego</span>'}</div>
     ${tot>0?`<div class="hbar zzz-evbar" style="--c:${falta?'var(--amber)':'var(--mint)'}"><i style="width:${ep}%"></i></div>`:''}
    </div>
   </div>`}).join('')}</div>
  </section>`:''}
  <section class="card fspan" style="--c:var(--amber)">
   <div class="ch zzz-ch-stack"><h2>Histórico de personagens e sinais recebidos</h2><div class="x">
    <span class="meta">${pulls.length} puxadas salvas${zUi.gachaAuto?' · lendo a HoYoLAB…':cfg.pullsAt?' · lido '+relTime(cfg.pullsAt):''}</span>
    <button type="button" class="btn sm" data-act="zgachasync" ${zUi.gachaBusy?'disabled':''}>${ic('sync')}${zUi.gachaBusy?'Sincronizando…':'Atualizar histórico'}</button>
   </div></div>
   ${pulls.length?`<div class="zzz-kpis zzz-kpis-4 mb-3">${chs.map(([tp,lb])=>{const arr=pulls.filter(p=>Number(p.tp)===tp),sCnt=arr.filter(p=>p.rk==='S').length,idx=arr.findIndex(p=>p.rk==='S'),pt=idx<0?arr.length:idx;return `<div class="zzz-kpi"><div class="k">${lb}</div><div class="v zzz-v-sm">${arr.length}<span class="of">${sCnt} S · pity ${pt}</span></div></div>`}).join('')}</div>
   <div class="zzz-subtabs mb-3">${[['S','Rank S ('+pulls.filter(p=>p.rk==='S').length+')'],['ag','Agentes'],['SA','Rank S e A'],['all','Todos']].map(([k,l])=>`<button type="button" data-act="zpullflt" data-v="${k}" aria-pressed="${flt===k}">${l}</button>`).join('')}</div>
   ${shownPulls.length?`<div class="zzz-mats">${shownPulls.map(p=>{
    const ag=ZD.agMap[p.itemId],wp=ZD.wpMap[p.itemId],bb=ZD.bbMap[p.itemId];
    const icPath=ag?.icone||wp?.icone||bb?.icone||'';
    const nome=ag?.nome||wp?.nome||bb?.nome||p.nm;
    const rkCol=ZRK_COL[p.rk]||'#aab6ec';
    return `<div class="zzz-mat${p.rk==='S'?' rk-s':''}">
     ${icPath?`<img class="cover" src="/zzz/img/${esc(icPath)}" alt="">`:`<span class="zzz-rk" style="--rk:${rkCol}">${p.rk}</span>`}
     <div class="zzz-mat-info"><div class="zzz-mat-nm"><b>${esc(nome)}</b></div>
      <div class="meta">${chName(p.tp)}${p.tm?' · '+esc(p.tm.slice(0,16)):''}</div></div>
     <span class="zzz-rk" style="--rk:${rkCol}">${p.rk}</span>
    </div>`;
   }).join('')}</div>`:empty('Nenhuma puxada nesse filtro por enquanto.','sleepy')}`
   :'<p class="meta mb-2">Toque em <b>Atualizar histórico</b> acima para trazer suas puxadas direto da HoYoLAB, sem precisar de link.</p>'}
   <details class="mt-3"><summary class="meta ptr">Importar por link manual (authkey) — opcional</summary>
    <form data-form="zgachaimp" class="qa mt-2">
     <input type="text" name="url" placeholder="https://public-operation-nap-sg.hoyoverse.com/...authkey=..." aria-label="Link do histórico de sinais" required>
     <button type="submit" class="btn sm" ${zUi.gachaBusy?'disabled':''}>Importar link</button>
    </form>
   </details>
  </section>
  <section class="card fspan" style="--c:var(--amber)">
   <div class="ch"><h2>Lista de desejos</h2><div class="x"><button type="button" class="btn sm" data-act="zwishadd">${ic('plus')}Adicionar</button></div></div>
   ${wish.length?`<div class="zzz-wish-list">${wish.map(w=>{
    const item=w.tipo==='wp'?ZD.wpMap[w.itemId]:ZD.agMap[w.itemId];
    if(!item)return '';
    const owned=w.tipo==='wp'?zWpRec(w.itemId)?.owned:zAgRec(w.itemId)?.owned;
    const col=w.tipo==='wp'?ZRK_COL[item.rank]:ZEL_COL[item.el];
    return `<div class="zzz-wish-row">
     ${zImg(item.icone,item.nome,'sm',col,ZRK_COL[item.rank])}
     <div class="zzz-wish-info"><button type="button" class="link" data-act="${w.tipo==='wp'?'zwp':'zag'}" data-id="${item.id}"><span class="ttl">${esc(item.nome)}</span></button>
      <div class="meta">${w.tipo==='wp'?'Motor':'Agente'} ${item.rank}${w.nota?' · '+esc(w.nota):''}</div></div>
     <div class="zzz-wish-act"><span class="chip ${w.prio===1?'late':w.prio===2?'due':''}">${PRIO_LBL[w.prio||2]}</span>
     ${owned?'<span class="chip ok">Já possuo</span>':''}
     <button type="button" class="btn sm icon danger" data-act="zwishdel" data-id="${esc(w.id)}" aria-label="Remover">${ic('x')}</button></div>
    </div>`;
   }).join('')}</div>`:empty('Guarde aqui os agentes e motores que você quer puxar, com a prioridade de cada um.')}
  </section>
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
function zFmtFullShort(ms,now=Date.now()){
 if(ms<=now+1000)return 'bateria cheia';
 const d=new Date(ms),t=new Date(now);
 const sameDay=d.getFullYear()===t.getFullYear()&&d.getMonth()===t.getMonth()&&d.getDate()===t.getDate();
 const hm=pad(d.getHours())+':'+pad(d.getMinutes());
 return (sameDay?'cheia às ':'cheia amanhã às ')+hm;
}
const zShortStep=s=>String(s||'').replace(/^Simulação HIA:\s*/i,'').replace(/^Desafio de Especialista:\s*/i,'').replace(/^Caça Notória \((?:grátis|extra)\):\s*/i,'').replace(/\s*—\s*conferir nome no jogo/i,'');
const zBackSvg='<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M19 12H5M11 6l-6 6 6 6"/></svg>';
function zBatRing(pct){
 const C=163.36,dash=(Math.min(100,Math.max(0,pct))/100*C).toFixed(1);
 return `<svg viewBox="0 0 64 64" class="zzz-ring" width="64" height="64" aria-hidden="true"><circle cx="32" cy="32" r="26" class="zzz-rt"/><circle cx="32" cy="32" r="26" class="zzz-rp" stroke-dasharray="${dash} ${C}"/></svg>`;
}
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
function zVisao(){
 const cfg=zCfg(),cap=zCapInfo(cfg.interKnot),now=Date.now(),bat=zBatteryState(now),rs=zResetTimes(now);
 const pct=Math.min(100,Math.round(bat.cur/bat.max*100));
 const wkKey=String(rs.weeklyAt);
 const nhDone=cfg.nhWk===wkKey?Math.min(3,Math.max(0,Number(cfg.nhDone)||0)):0;
 const hl=bat.src==='hoyolab',n=bat.note||{};
 const VHS={SaleStateNo:['Locadora fechada: abra hoje',0],SaleStateDoing:['Locadora aberta',1],SaleStateDone:['Locadora: receita para coletar',0]};
 const daily=hl?[
  n.vitMax?[`Atividade diária ${n.vit||0}/${n.vitMax}`,(n.vit||0)>=n.vitMax]:null,
  n.cardSign?[n.cardSign==='CardSignDone'?'Raspadinha feita':'Raspadinha pendente',n.cardSign==='CardSignDone']:null,
  VHS[n.vhs]||null,
  n.bounty?[`Comissões ${n.bounty.cur}/${n.bounty.max}`,n.bounty.cur>=n.bounty.max]:null,
  n.weekly?[`Semanal ${n.weekly.cur}/${n.weekly.max}`,n.weekly.cur>=n.weekly.max]:null,
 ].filter(Boolean):[];
 const vitCur=hl&&n.vitMax?Number(n.vit)||0:null,vitMax=hl&&n.vitMax?Number(n.vitMax)||400:400;
 const vitPct=vitCur!=null?Math.min(100,Math.round(vitCur/vitMax*100)):0;
 const owned=zOwnedAgs(),atCap=owned.filter(r=>(r.lv||1)>=cap.nivelMax),below=owned.filter(r=>(r.lv||1)<cap.nivelMax);
 const wOwned=zOwnedWps(),bbOwned=zOwnedBbs(),teams=zTeams();
 const tm=teams[0]||null;
 // Agente em destaque no Plano de hoje: prioriza agente da 1ª equipe abaixo do teto, depois possuído abaixo do teto, depois catálogo
 const tmAgs=tm?(tm.ags||[]).map(id=>ZD.agMap[id]).filter(Boolean):[];
 const featAg=tmAgs.find(a=>(zAgRec(a.id)?.lv||1)<cap.nivelMax)||tmAgs[0]||(below[0]&&ZD.agMap[below[0].aid])||(owned[0]&&ZD.agMap[owned[0].aid])||ZD.agMap[1601]||ZD.dados.agentes[0];
 const featRec=featAg?zAgRec(featAg.id):null;
 const featLv=featRec?.lv||1;
 const planMats=tm?zTeamMats(tm):(featAg?zNeedForAgent(featAg,featRec||{owned:false,lv:featLv,promo:zPromoForLv(featLv-1),core:0,sk:[1,1,1,1,1]},{lv:cap.nivelMax,sk:11,core:6,wlv:cap.nivelMax}):{});
 const plan=zBuildFarmPlan(planMats),d1=plan.days[0]||null;
 const planSteps=d1?d1.steps.slice(0,4):[];
 const planBat=d1?d1.usada:0;
 const featMeta=featLv<cap.nivelMax?`nível ${featLv} → ${cap.nivelMax}${planBat?` · usa ${planBat} de bateria`:''}`:(planBat?`nível ${featLv} · usa ${planBat} de bateria`:`nível ${featLv} · no teto`);
 const batBox=`<section class="zzz-bat-surface" aria-label="Bateria">
  <div class="zzz-bat-row">
   <div class="zzz-bat-copy">
    <div class="zzz-k-lbl">Bateria</div>
    <div class="zzz-bat-num"><b>${bat.cur}</b><span class="meta">/ ${bat.max}</span></div>
    <div class="zzz-bat-st${bat.fullInMs<=1000?' full':''}">${esc(zFmtFullShort(bat.fullAt,now))}</div>
   </div>
   ${zBatRing(pct)}
  </div>
  ${hl?`<div class="zzz-bat-foot"><span class="meta">HoYoLAB · ${relTime(n.at||cfg.syncAt)}</span><button type="button" class="btn sm zzz-bat-btn" data-act="znote" ${zUi.noteBusy?'disabled':''}>${ic('sync')}${zUi.noteBusy?'Lendo…':'Atualizar bateria'}</button></div>`
  :`<div class="zzz-bat-man">
   <button type="button" class="btn sm" data-act="zbatadd" data-v="-40">−40</button>
   <button type="button" class="btn sm" data-act="zbatadd" data-v="-60">−60</button>
   <button type="button" class="btn sm" data-act="zbatadd" data-v="60">+60 Café</button>
   <input type="number" id="z-bat" class="zzz-bat-in" min="0" max="240" value="${bat.cur}" aria-label="Bateria atual">
  </div>`}
 </section>`;
 const dailySec=`<section class="zzz-sec" aria-label="Diárias">
  <div class="zzz-daily-top"><span class="zzz-sec-title">Diárias</span><span class="meta">${vitCur!=null?`${vitCur} de ${vitMax}`:`${nhDone} de 3 semanal`}</span></div>
  <div class="zzz-thin-bar"><i style="width:${vitCur!=null?vitPct:Math.round(nhDone/3*100)}%"></i></div>
  ${daily.length?`<div class="zzz-daily-list">${daily.map(([t,ok])=>`<span class="zzz-badge zzz-daily-pill ${ok?'cap':'below'}"><i class="zzz-pdot"></i>${esc(t)}</span>`).join('')}</div>`:''}
 </section>`;
 const planSec=`<section class="zzz-sec" aria-label="Plano de hoje">
  <h2 class="zzz-h2">Plano de hoje</h2>
  ${featAg?`<button type="button" class="zzz-plan-ag" data-act="zag" data-id="${featAg.id}">
   ${zImg(featAg.icone,featAg.nome,'round',ZEL_COL[featAg.el],ZRK_COL[featAg.rank])}
   <div class="zzz-plan-info"><div class="zzz-plan-nm">${esc(featAg.nome)}</div><div class="meta">${esc(featMeta)}</div></div>
   <span class="zzz-plan-chev" aria-hidden="true">${ic('right')}</span>
  </button>`:''}
  ${planSteps.length?`<div class="zzz-plan-list">${planSteps.map(st=>`<div class="zzz-plan-row"><span class="zzz-plan-step">${esc(zShortStep(st.titulo))}</span><span class="zzz-plan-cost">${st.bat?st.bat:'grátis'}</span></div>`).join('')}</div>`:'<p class="meta m0">Metas atuais concluídas.</p>'}
  ${tm?`<button type="button" class="btn pri zzz-cta" data-act="zsendfarm" data-id="${esc(tm.id)}" data-days="1">Enviar para Tarefas</button>`
  :`<button type="button" class="btn pri zzz-cta" data-act="ztmnew">Montar equipe para Tarefas</button>`}
 </section>`;
 const acctSec=`<section class="zzz-sec" aria-label="Conta e resets">
  <div class="zzz-acct-line">
   <div><div class="zzz-sec-title">${esc(cap.patente)}</div><div class="meta">Teto de agente Nv. ${cap.nivelMax}${cfg.syncAt?' · HoYoLAB '+relTime(cfg.syncAt):''}</div></div>
   ${cfg.ikAt?`<span class="zzz-badge cap">IK ${cfg.interKnot} · da conta</span>`:`<label class="zzz-ik-in"><span>Inter-Knot</span><input type="number" id="z-ik" min="1" max="60" value="${cfg.interKnot||50}" aria-label="Nível Inter-Knot"></label>`}
  </div>
  <div class="zzz-meta-grid">
   <div><span class="meta">Meus agentes</span><b>${owned.length}/${ZD.dados.agentes.length}</b></div>
   <div><span class="meta">No teto do IK</span><b>${atCap.length}/${owned.length}</b></div>
   <div><span class="meta">Meus motores</span><b>${wOwned.length}</b></div>
   ${bbOwned.length?`<div><span class="meta">Meus Bangboos</span><b>${bbOwned.length}/${(ZD.dados.bangboos||[]).length}</b></div>`:''}
   <div><span class="meta">Equipes</span><b>${teams.length}</b></div>
  </div>
  <div class="zzz-resets">
   <div class="fig zzz-reset"><div class="k">Reset diário</div><div class="v" data-zcd="${new Date(rs.dailyAt).toISOString()}" data-zmode="reset">${zFmtCd(rs.dailyAt-now)}</div></div>
   <div class="fig zzz-reset"><div class="k">Reset semanal / Caça Notória</div><div class="v" data-zcd="${new Date(rs.weeklyAt).toISOString()}" data-zmode="reset">${zFmtCd(rs.weeklyAt-now)}</div></div>
   <div class="fig zzz-reset"><div class="k">Shiyu Defense</div><div class="v" data-zcd="${new Date(rs.shiyuAt).toISOString()}" data-zmode="reset">${zFmtCd(rs.shiyuAt-now)}</div></div>
   <div class="fig zzz-reset"><div class="k">Deadly Assault</div><div class="v" data-zcd="${new Date(rs.deadlyAt).toISOString()}" data-zmode="reset">${zFmtCd(rs.deadlyAt-now)}</div></div>
  </div>
  <div class="zzz-nh-bar">
   <span class="meta">Caça Notória grátis desta semana: <b>${nhDone} / 3</b></span>
   <div class="zzz-nh-btns">
    ${[1,2,3].map(x=>`<button type="button" class="btn sm${nhDone>=x?' on':''}" data-act="znh" data-n="${x}" data-wk="${wkKey}">${x}ª</button>`).join('')}
    ${nhDone>0?`<button type="button" class="btn sm" data-act="znh" data-n="0" data-wk="${wkKey}">Zerar</button>`:''}
   </div>
  </div>
 </section>`;
 const belowHtml=below.length?`<section class="zzz-sec" aria-label="Agentes abaixo do teto"><div class="zzz-sec-head"><h2 class="zzz-h2">Abaixo do teto</h2><span class="meta">${below.length}</span></div><div class="zzz-grid">${below.slice(0,6).map(r=>{const a=ZD.agMap[r.aid];if(!a)return '';return zAgCard(a,r,cap)}).join('')}</div>${below.length>6?`<button type="button" class="btn sm mt-3" data-act="ztab" data-v="agentes">Ver todos os ${below.length} agentes</button>`:''}</section>`:'';
 return `
 ${cfg.syncErr?`<div class="banner no-print mb-3"><span><b>HoYoLAB:</b> ${esc(cfg.syncErr)} Você pode continuar editando seus agentes manualmente.</span></div>`:''}
 <div class="zzz-visao">
  ${batBox}
  ${dailySec}
  ${planSec}
  ${acctSec}
  <section class="zzz-sec" aria-label="Banners"><div class="zzz-sec-head"><h2 class="zzz-h2">Banner atual e próximos</h2><span class="meta">${zCal()?.banners?.length?'Calendário da HoYoLAB':'v'+esc(ZD.dados.versao)}</span></div>${zRenderBanners(false)}</section>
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
 const elCol=ZEL_COL[a.el]||'#f28c38',rkCol=ZRK_COL[a.rank]||'#aab6ec';
 const elNm=ZD.dados.elementos[a.el]?.nome||'',espNm=ZD.dados.especialidades[a.esp]?.nome||'',facNm=ZD.dados.faccoes[a.fac]?.nome||'';
 const wps=ZD.dados.motores.slice().sort((x,y)=>(x.esp===a.esp?0:1)-(y.esp===a.esp?0:1)||({S:0,A:1,B:2}[x.rank]-{S:0,A:1,B:2}[y.rank])||x.nome.localeCompare(y.nome,'pt-BR'));
 const curLv=rec.lv||1,atCap=rec.owned&&curLv>=cap.nivelMax,lvPct=Math.min(100,Math.round(curLv/Math.max(1,cap.nivelMax)*100));
 // Agente lido da conta: nível, habilidades, núcleo, motor e discos em uso vêm da HoYoLAB; aqui só as metas de discos
 const hl=rec.src==='hoyolab'&&rec.owned,ro=hl?' disabled':'';
 const matsCap=zNeedForAgent(a,rec,{lv:cap.nivelMax,sk:11,core:6,wlv:cap.nivelMax});
 const agPlan=zBuildFarmPlan(matsCap),bat=zBatteryState(Date.now());
 const planTasks=agPlan.tasks.filter(t=>t.farmavel&&t.runs>0).sort((x,y)=>x.prio-y.prio||y.batTotal-x.batTotal).slice(0,5);
 const d1Bat=agPlan.days[0]?.usada||0;
 const matEntries=Object.entries(matsCap).sort((x,y)=>Number(x[0])-Number(y[0]));
 const tm=zTeams().find(t=>(t.ags||[]).includes(a.id))||null;
 const tmMates=tm?(tm.ags||[]).map(id=>ZD.agMap[id]).filter(Boolean):[];
 const heroPath=a.retrato||a.icone;
 const init=esc(zInitials(a.nome));
 const wpCur=rec.wid?ZD.wpMap[rec.wid]:null;
 const metaTags=[
  `Rank ${a.rank}`,
  a.elEsp||elNm,
  espNm
 ].filter(Boolean).join(' · ');
 $('#layer').innerHTML=sheet(`
  <div class="zag-hero">
   <div class="zag-media">${heroPath?`<img class="zag-portrait" src="/zzz/img/${esc(heroPath)}" alt="${esc(a.nome)}" data-zinit="${init}">`:`<span>${init}</span>`}</div>
   <div class="zag-grad" aria-hidden="true"></div>
   <button type="button" class="zag-back" data-act="close" aria-label="Voltar">${zBackSvg}</button>
   <div class="zag-hero-txt">
    <h2 class="zag-name">${esc(a.nome)}</h2>
    <p class="zag-sub">${esc(metaTags)}${facNm?' · '+esc(facNm):''}</p>
   </div>
  </div>
  <div class="zag-body">
   <section class="zag-lv-sec" aria-label="Progresso de nível">
    <div class="zag-lv-head"><span class="zag-lv-cur">Nível ${curLv}</span><span class="meta">meta ${cap.nivelMax}</span></div>
    <div class="zag-lv-bar"><i style="width:${lvPct}%"></i><span class="zag-lv-dot" aria-hidden="true"></span></div>
   </section>
   <section class="zag-sec" aria-label="Materiais para evoluir">
    <h3 class="zag-h3">${atCap?'Evolução concluída':'Para chegar ao '+cap.nivelMax}</h3>
    ${planTasks.length?`<div class="zag-plan-list">${planTasks.map(t=>`<div class="zag-plan-row"><span class="zag-plan-nm">${esc(zShortStep(t.titulo))}</span><span class="meta zag-plan-q">${t.runs} ${pl(t.runs,'carta','cartas')}${t.batTotal?' · '+t.batTotal:' · grátis'}</span></div>`).join('')}</div>
     <p class="meta m0">${d1Bat?`Usa ${d1Bat} de ${bat.cur} de bateria hoje`:`Total estimado: ${zFmtInt(agPlan.totalBat)} de bateria`}</p>`
    :`<p class="meta m0">${rec.owned?'Agente já está no teto do seu Inter-Knot.':'Marque este agente na edição abaixo para acompanhar o progresso.'}</p>`}
   </section>
   ${tmMates.length?`<section class="zag-sec" aria-label="Equipe">
    <h3 class="zag-h3">Equipe · ${esc(tm.nome)}</h3>
    <div class="zag-team">${tmMates.map(m=>`<button type="button" class="zag-mate${m.id===a.id?' cur':''}" data-act="zag" data-id="${m.id}">${zImg(m.icone,m.nome,'round',ZEL_COL[m.el],ZRK_COL[m.rank])}<span>${esc(m.nome)}</span></button>`).join('')}</div>
   </section>`:''}
   ${wpCur||a.motorSig&&ZD.wpMap[a.motorSig]?`<section class="zag-sec" aria-label="Equipamento">
    <h3 class="zag-h3">Equipamento</h3>
    <div class="zag-plan-list">
     ${wpCur?`<div class="zag-plan-row"><span class="zag-plan-nm">${esc(wpCur.nome)}</span><span class="meta zag-plan-q">Nv. ${rec.wlv||1} · Ref. ${rec.wref||1}</span></div>`:''}
     ${!wpCur&&a.motorSig&&ZD.wpMap[a.motorSig]?`<div class="zag-plan-row"><span class="zag-plan-nm">Assinatura: ${esc(ZD.wpMap[a.motorSig].nome)}</span><span class="meta zag-plan-q">Motor ${ZD.wpMap[a.motorSig].rank}</span></div>`:''}
     ${rec.owned?`<div class="zag-plan-row"><span class="zag-plan-nm">Núcleo e Mindscape</span><span class="meta zag-plan-q">Core ${ZCORE[rec.core||0]} · M${rec.mind||0}</span></div>`:''}
    </div>
   </section>`:''}
   ${tm?`<button type="button" class="btn pri zzz-cta" data-act="zsendfarm" data-id="${esc(tm.id)}" data-days="1">Enviar plano para Tarefas</button>`
   :`<button type="submit" class="btn pri zzz-cta">Salvar agente</button>`}
   <details class="zag-edit"><summary>Editar níveis, motor e discos</summary>
    <div class="zag-edit-body">
     ${hl?`<input type="hidden" name="owned" value="1"><p class="meta m0"><span class="zzz-badge cap mr-1">Da conta</span>Nível, mindscape, habilidades, núcleo, motor e discos em uso vêm da HoYoLAB${rec.detAt?' (lidos '+relTime(rec.detAt)+')':''}. Aqui você escolhe só as metas de discos.</p>`
     :`<label class="inl"><input type="checkbox" class="ck" name="owned" ${rec.owned?'checked':''} style="--c:var(--c-ouro)"> <span>Possuo este agente na minha conta</span></label>`}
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
     ${rec.owned&&matEntries.length?`<details><summary>Todos os materiais até Nv. ${cap.nivelMax}</summary><div class="zzz-mats mt-2">${matEntries.map(([id,q])=>{const it=ZD.dados.materiais[id],f=zFarmOf(id);return `<div class="zzz-mat" title="${esc(f?f.nome+': '+f.dica:'')}">${it?.icone?`<img src="/zzz/img/${esc(it.icone)}" alt="">`:''}<div class="zzz-mat-info"><div class="zzz-mat-nm">${esc(it?.nome||id)}</div>${f?`<div class="meta">${esc(f.modo)}</div>`:''}</div><span class="q">${zFmtInt(q)}</span></div>`}).join('')}</div></details>`:''}
     <div class="btns zag-edit-btns">${hl?'':`<button type="button" class="btn sm" data-act="zcapfill" data-cap="${cap.nivelMax}">Colocar no teto (Nv. ${cap.nivelMax})</button>`}<span class="sp"></span><button type="submit" class="btn">Salvar agente</button></div>
    </div>
   </details>
  </div>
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
   <details><summary>Materiais totais para evoluir do Nv. 1 ao 60</summary><div class="zzz-mats mt-2">${mats60.map(([id,q])=>{const it=ZD.dados.materiais[id];return `<div class="zzz-mat">${it?.icone?`<img src="/zzz/img/${esc(it.icone)}" alt="">`:''}<div class="zzz-mat-nm grow">${esc(it?.nome||id)}</div><span class="q">${zFmtInt(q)}</span></div>`}).join('')}</div></details>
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
  const lead=isEs?`<span class="nv-av" aria-hidden="true"><img src="${estelaAvatarUrl}" alt="" width="24" height="24" decoding="async"></span>`:ic(k);
  return `<button class="nv${isEs?' nv-estela':''}" type="button" data-act="${k==='mais'?'more':'go'}" data-r="${k}" ${cur?'aria-current="page"':''}>${lead}<span class="lb">${R[1]}</span>${badge[k]?`<span class="n">${badge[k]}</span>`:''}</button>`;
 }).join('');
}
const DOCK_TABS=['hoje','agenda','hermes','tarefas','mais'];
function syncEstelaNav(r){
 const nav=$('#estela-nav');if(!nav)return;
 if(!nav.dataset.ready){
  nav.dataset.ready='1';
  nav.innerHTML=`<span class="es-nav-ind" aria-hidden="true"></span>
   <a class="es-ni" href="#hoje" data-r="hoje">${ic('hoje')}<span class="lb">Hoje</span></a>
   <a class="es-ni" href="#agenda" data-r="agenda">${ic('agenda')}<span class="lb">Agenda</span></a>
   <a class="es-ni es-ni-estela" href="#hermes" data-r="hermes"><span class="es-nav-av" aria-hidden="true"><img src="${estelaAvatarUrl}" alt="" width="30" height="30" decoding="async"></span><span class="lb">Estela</span></a>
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
let lastRoute='',lastZTab='';
export function render(){
 const r=route(),routeChanged=r!==lastRoute,zTabChanged=r==='zzz'&&zUi.tab!==lastZTab;
 lastRoute=r;if(r==='zzz')lastZTab=zUi.tab;
 zIdx=null;
 const R=ROUTES.find(x=>x[0]===r)||ROUTES[0];
 document.title=R[0]==='hermes'?'Estela':`${R[1]} · Estela`;
 const sn=$('#snav');if(sn)sn.innerHTML=navHTML(ROUTES.map(x=>x[0]),false);
 const st=$('#stools');if(st)st.innerHTML=gavetaToolsHTML(true);
 syncEstelaNav(r);
 const keep=document.activeElement&&['nq','ntitle','nbody','cq','z-aq','z-wq','hm-input'].includes(document.activeElement.id)?document.activeElement.id:null;
 $('#main').innerHTML=V[r]();
 if(routeChanged){
  const w=$('#main > .wrap');
  if(w){w.dataset.enter='page';setTimeout(()=>{if(w.isConnected)delete w.dataset.enter},520)}
 }else if(document.documentElement.dataset.vt==='day'){
  const dp=$('#main .daypanel');
  if(dp){dp.dataset.enter='list';setTimeout(()=>{if(dp.isConnected)delete dp.dataset.enter},380)}
 }
 if(r==='zzz'){
  requestAnimationFrame(()=>{
   if(routeChanged||zTabChanged){
    const curTab=$('.zzz-tabs button[aria-pressed="true"]');
    if(curTab&&curTab.scrollIntoView)try{curTab.scrollIntoView({behavior:reduce&&reduce.matches?'auto':'smooth',inline:'center',block:'nearest'})}catch(e){}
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
 if(keep&&$('#'+keep))$('#'+keep).focus();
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

// o que este arquivo executa ao abrir o app, na ordem original (chamado pelo main.js)
export function __init_zzz() {
 document.addEventListener('error',e=>{const t=e.target;if(!t||t.tagName!=='IMG'||t.dataset.zinit==null)return;const p=t.parentNode;t.remove();if(p)p.textContent=t.dataset.zinit},true);
 document.addEventListener('visibilitychange',()=>{if(document.hidden)clearInterval(zTick);else if(route()==='zzz')zStartTick()});
 addEventListener('resize',()=>{if(route()==='zzz')syncZTabsFade()});
 V.zzz=()=>{
  if(ZD.st==='idle')zInit();
  if(ZD.st==='load')return `<div class="wrap zzz-page">${ph('Zenless Zone Zero (ZZZ)','Carregando catálogo e regras…')}<p class="meta">Carregando dados do ZZZ…</p></div>`;
  if(ZD.st==='err')return `<div class="wrap zzz-page">${ph('Zenless Zone Zero (ZZZ)','Erro ao carregar')}<p class="meta">${esc(ZD.err)}</p><button type="button" class="btn mt-2" data-act="zreload">Tentar novamente</button></div>`;
  zAutoNote();zAutoGacha();
  const cfg=zCfg(),cap=zCapInfo(cfg.interKnot);
  const tabs=[['visao','Visão geral'],['agentes','Agentes'],['motores','Motores'],['equipes','Equipes e Farm'],['sinais','Sinais e Desejos'],['relatorio','Relatório']];
  const body=zUi.tab==='agentes'?zAgentesView():zUi.tab==='motores'?zMotoresView():zUi.tab==='equipes'?zEquipesView():zUi.tab==='sinais'?zSinaisView():zUi.tab==='relatorio'?zRelatorioView():zVisao();
  const zSub=cfg.syncAt?`Sincronizado ${relTime(cfg.syncAt)} · Inter-Knot ${cfg.interKnot||50}`:`Versão ${esc(ZD.dados.versao)} · Inter-Knot ${cfg.interKnot||50} (teto Nv. ${cap.nivelMax})`;
  return `<div class="wrap zzz-page">${ph('Zenless Zone Zero (ZZZ)',zSub,`<button type="button" class="btn icon zzz-sync-btn no-print" data-act="zsync" aria-label="Sincronizar HoYoLAB" title="Sincronizar HoYoLAB" ${zUi.syncing?'disabled':''}>${ic('sync')}</button>`)}
   <div class="zzz-tabs-wrap"><div class="zzz-tabs" role="tablist">${tabs.map(([k,l])=>{const on=zUi.tab===k;return `<button type="button" data-act="ztab" data-v="${k}" aria-pressed="${on}">${on?'<span class="ztab-pill"></span>':''}<span>${l}</span></button>`}).join('')}</div></div>
   <div class="tpanel zzz-panel">${body}</div>
  </div>`;
 };
}
