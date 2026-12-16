// Minha Vida · comandos. Gerado a partir do app de arquivo único; veja docs/ARQUITETURA.md.
import { MV } from '../api.js';
import { $, brl, esc, fdate, norm, pl, rel, today, uid, ym } from './base.js';
import { GCOL, ic, ngOf, ROUTES, S, ui } from './identidade.js';
import { allEv } from './google.js';
import { pSync } from './banco.js';
import { save } from './armazenamento.js';
import { go, route } from './ajudantes.js';
import { deckOf, plain, trunc } from './estudos-fsrs.js';
import { openCardForm } from './estudos-baralho.js';
import { sOpen, SQ } from './estudos-sessao.js';
import { sImport } from './estudos-importar.js';
import { render, ZD, zInit, zOpenAg, zSyncNow, zUi } from './zzz.js';
import { backupDlg, closeLayer, goHash, importDlg, isLayerOpen, openForm, prefsDlg, pushSub, sheet, toast } from './dialogos.js';
import { parseQuickTask } from './quickparse.js';

/* ---------- command palette (Ctrl/⌘ K) ---------- */
export let ck={items:[],i:0};
function cmdItems(q){
 const nq=norm(q.trim());
 const base=[['tasks','Nova tarefa','plus'],['events','Novo compromisso','plus'],['tx','Novo lançamento','plus'],['bills','Nova conta fixa','plus'],['habits','Novo hábito','plus']].map(([m,t,i])=>({t,i,run:()=>openForm(m)}));
 base.push({t:'Nova nota',i:'notas',run:newNote},{t:'Novo card de estudo',i:'estudos',run:()=>openCardForm()},{t:'Estudar agora',i:'estudos',sub:'Estudos',run:()=>{closeLayer();sOpen('all')}},{t:'Estatísticas de estudo',i:'trend',sub:'Estudos',run:()=>{ui.est='stats';if(route()!=='estudos')goHash('estudos');else{closeLayer();render()}}},{t:'Importar cards',i:'imp',sub:'Estudos',run:()=>sImport()},{t:'Equipes e Farm (ZZZ)',i:'zzz',sub:'ZZZ',run:()=>{zUi.tab='equipes';if(route()!=='zzz')goHash('zzz');else{closeLayer();render()}}},{t:'Sincronizar HoYoLAB (ZZZ)',i:'sync',sub:'ZZZ',run:()=>{if(route()!=='zzz')goHash('zzz');else closeLayer();zSyncNow()}});
 if(ZD.st==='idle')zInit();
 if((MV.me()||{}).bank)base.push({t:'Sincronizar banco',i:'sync',run:()=>{closeLayer();pSync(true)}});
 base.push({t:'Importar extrato',i:'imp',run:importDlg},{t:'Aparência e ajustes',i:'ajustes',sub:'Tema e conta',run:prefsDlg},{t:'Backup dos dados',i:'bk',run:backupDlg});
 const nav=ROUTES.map(([k,l])=>({t:'Ir para '+l,i:k,sub:'Área',run:()=>goHash(k)}));
 let all=[...base,...nav];
 if(!nq)return all;
 const hits=[...S.tasks.filter(t=>norm(t.title).includes(nq)).slice(0,4).map(t=>({t:t.title,i:'tarefas',sub:t.done?'Tarefa feita':'Tarefa',run:()=>openForm('tasks',t.id)})),
  ...S.notes.filter(n=>norm(n.title+' '+n.body).includes(nq)).slice(0,4).map(n=>({t:n.title||'Sem título',i:'notas',sub:(ngOf(n)||{}).name||'Nota',run:()=>openNote(n.id)})),
  ...allEv().filter(e=>!e.pend&&norm(e.title).includes(nq)).slice(0,4).map(e=>({t:e.title,i:'agenda',sub:fdate(e.date)+(e.time?' · '+e.time:''),run:()=>{ui.sel=e.date;ui.cal=ym(e.date);if(route()!=='agenda')goHash('agenda');else{closeLayer();go(render)}}})),
  ...S.tx.filter(x=>norm(x.desc).includes(nq)).slice(0,3).map(x=>({t:x.desc,i:'financas',sub:brl(x.amount)+' · '+fdate(x.date),run:()=>openForm('tx',x.id)})),
  ...S.cards.filter(n=>norm(plain(n.f)+' '+plain(n.b)).includes(nq)).slice(0,3).map(n=>({t:trunc(plain(n.f),70),i:'estudos',sub:'Card · '+((deckOf(n)||{}).name||''),run:()=>openCardForm(n.id)})),
  ...(ZD.dados?.agentes||[]).filter(a=>norm(a.nome+' '+a.en).includes(nq)).slice(0,5).map(a=>({t:a.nome,i:'zzz',sub:`Agente ${a.rank} · ${ZD.dados.elementos[a.el]?.nome||''}`,run:()=>{zUi.tab='agentes';if(route()!=='zzz')goHash('zzz');else{closeLayer();render()}setTimeout(()=>zOpenAg(a.id),40)}}))];
 const cmds=all.filter(x=>norm(x.t).includes(nq));
 const raw=q.trim(),p=parseQuickTask(raw,today()),subP=[];
 if(p.due)subP.push(rel(p.due));
 if(p.prio===1)subP.push('alta');else if(p.prio===3)subP.push('baixa');
 const create={t:`Criar tarefa “${p.title}”`,i:'plus',sub:subP.length?'Nova tarefa · '+subP.join(' · '):'Nova tarefa',run:()=>{S.tasks.push({id:uid(),title:p.title,due:p.due,prio:p.prio,done:false});save('tasks');closeLayer();render();toast(p.due?`Tarefa criada (${rel(p.due)})`:'Tarefa criada',null,null,{ms:2400,clearOnNav:true})}};
 return [...hits,...cmds].slice(0,13).concat(create);
}
export function cmdk(){
 if(SQ)return;
 if(isLayerOpen()&&$('#layer form'))return;
 $('#layer').innerHTML=`<div class="ov top" data-act="close"><div class="dlg glass cmdk" role="dialog" aria-modal="true" aria-label="Buscar ou criar" tabindex="-1"><button type="button" class="dlg-x" aria-label="Fechar" data-act="close">${ic('x')}</button><div class="ckin">${ic('search')}<input type="text" id="ckq" placeholder="Buscar ou criar…" autocomplete="off" aria-label="Buscar ou criar" role="combobox" aria-controls="cklist" aria-expanded="true"></div><div class="cklist" id="cklist" role="listbox"></div><div class="ckfoot">↑ ↓ para escolher · Enter para abrir · Esc para fechar</div></div></div>`;
 ck.i=0;ckRender('');
 const inp=$('#ckq');if(inp)inp.focus();
 setTimeout(()=>{const q=$('#ckq');if(q&&document.activeElement!==q)q.focus()},20);
}
export function ckRender(q){ck.items=cmdItems(q);if(ck.i>=ck.items.length)ck.i=0;$('#cklist').innerHTML=ck.items.map((x,i)=>`<button type="button" class="ckit" role="option" data-act="ckrun" data-i="${i}" aria-selected="${i===ck.i}">${ic(x.i)}<span>${esc(x.t)}</span>${x.sub?`<small>${esc(x.sub)}</small>`:''}</button>`).join('')||'<p class="meta pad-sm">Nada encontrado.</p>'}
export function ckRun(i){const x=ck.items[i];if(x)x.run()}
// Notas criadas neste aparelho que ainda não receberam texto. Ao sair do editor sem escrever nada,
// elas somem em vez de virar "Sem título" na lista. Só as criadas aqui: nunca apaga rascunho de outro aparelho.
const notasNovas=new Set();
export function descartarNotasVazias(){
 if(!notasNovas.size)return false;
 const antes=S.notes.length;
 const ficam=S.notes.filter(n=>{
  if(!notasNovas.has(n.id))return true;
  if((n.title||'').trim()||(n.body||'').trim()){notasNovas.delete(n.id);return true}
  if(n.id===ui.note)return true;
  notasNovas.delete(n.id);return false;
 });
 if(ficam.length===antes)return false;
 S.notes.splice(0,antes,...ficam);save('notes');return true;
}
export function newNote(){descartarNotasVazias();const wasOpen=!!ui.note;const n={id:uid(),title:'',body:'',pinned:false,updated:Date.now()};notasNovas.add(n.id);if(route()==='notas'&&S.ngroups.some(g=>g.id===ui.ng))n.grp=ui.ng;S.notes.unshift(n);ui.note=n.id;ui.q='';save('notes');if(route()!=='notas'){subAfterNav();goHash('notas')}else{closeLayer();if(!wasOpen)pushSub('note');go(render)}setTimeout(()=>$('#ntitle')&&$('#ntitle').focus(),60)}
const NG_CORES=[
 ['cyan','Gelo'],
 ['azure','Cobalto'],
 ['lav','Lavanda'],
 ['royal','Ametista'],
 ['gold','Dourado'],
 ['crimson','Coral']
];
const ngSafeCol=c=>NG_CORES.some(x=>x[0]===c)?c:'cyan';
const NG_CK_SVG='<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M5.5 12.5l4.2 4.2 8.8-9"/></svg>';
export function ngDlg(gid,noteId){
 const g=gid?S.ngroups.find(x=>x.id===gid):null;if(gid&&!g)return;
 // Cor fora da paleta nova (ex.: verde antigo) é preservada até o dono escolher outra.
 const col=g?g.color:NG_CORES[S.ngroups.length%NG_CORES.length][0];
 const corAntiga=g&&!NG_CORES.some(x=>x[0]===g.color)?`<input type="hidden" name="color" value="${esc(String(g.color||''))}">`:'';
 const title=g?'Editar grupo':'Novo grupo';
 $('#layer').innerHTML=sheet(`<h2>${title}</h2>
 <div class="nts-campo-bloco">
  <label class="nts-campo-rot" for="ng-name">Nome</label>
  <div class="nts-campo-caixa">
   <i class="nts-ponto nts-ponto-${col}" id="nts-ng-dot" aria-hidden="true"></i>
   <input type="text" id="ng-name" name="name" maxlength="40" value="${esc(g?g.name:'')}" placeholder="Ex.: Faculdade, Pessoal, Ideias" autocomplete="off">
  </div>
 </div>
 ${corAntiga}<fieldset class="nts-campo-bloco"><legend class="nts-campo-rot">Cor</legend><div class="gcols nts-cores-grade">${NG_CORES.map(([c,l])=>`<label class="gcol nts-cor-alvo" title="${l}"><input type="radio" name="color" value="${c}"${c===col?' checked':''} aria-label="${l}"><span class="nts-cor-bola nts-cor-${c}" aria-hidden="true">${NG_CK_SVG}</span></label>`).join('')}</div></fieldset>
 ${g?'<p class="nts-folha-nota">Se você apagar o grupo, as notas continuam salvas sem grupo.</p>':noteId?'<p class="nts-folha-nota">A nota aberta vai para este grupo.</p>':''}
 <div class="nts-folha-acoes">${g?`<button type="button" class="nts-btn-folha nts-btn-apagar" data-act="ngdel" data-id="${esc(g.id)}">Apagar grupo</button>`:'<button type="button" class="nts-btn-folha nts-btn-cancelar" data-act="close">Cancelar</button>'}<button type="submit" class="nts-btn-folha nts-btn-salvar">${g?'Salvar':'Criar grupo'}</button></div>`,title,'form',`data-form="ng" data-id="${g?esc(g.id):''}" data-note="${esc(noteId||'')}"`,'nts-ng-dlg');
 const form=$('#layer form[data-form="ng"]');
 if(form){
  form.addEventListener('change',ev=>{
   if(ev.target&&ev.target.name==='color'){
    const dot=form.querySelector('#nts-ng-dot');
    if(dot)dot.className='nts-ponto nts-ponto-'+ngSafeCol(ev.target.value);
   }
  });
 }
 setTimeout(()=>{const el=$('#ng-name');el&&matchMedia('(pointer:fine)').matches&&el.focus()},40);
}
/* Vindo de outra aba: depois da troca de aba (e da folha terminar de sair), empilha a entrada da nota aberta,
   para o Voltar do celular levar à lista de notas e não à aba anterior. */
function subAfterNav(){addEventListener('hashchange',()=>setTimeout(()=>{if(route()==='notas'&&ui.note)pushSub('note')},260),{once:true})}
export function openNote(id,src){
 if(route()!=='notas'){ui.note=id;subAfterNav();if(isLayerOpen()||$('#layer').innerHTML)goHash('notas');else location.hash='notas';return}
 if(isLayerOpen()||$('#layer').innerHTML)closeLayer();
 const wasOpen=!!ui.note;
 ui.note=id;
 if(!wasOpen)pushSub('note');
 // A abertura é síncrona: nenhum snapshot precisa reter o título da nota.
 go(()=>{
  if(matchMedia('(max-width:760px)').matches&&document.activeElement===$('#nq'))$('#nq').blur();
  render();
  if(matchMedia('(max-width:760px)').matches){const m=$('#main');if(m)m.scrollTop=0}
 });
}



// o que este arquivo executa ao abrir o app, na ordem original (chamado pelo main.js)
export function __init_comandos() {

}
