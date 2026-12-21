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
import { ACOES } from './acoes.js';

/* ---------- command palette (Ctrl/⌘ K) ---------- */
const BUSCA_REC_KEY = 'mv.busca.rec';
const BUSCA_ESCOPOS = [
  ['tudo', 'Tudo'],
  ['tarefas', 'Tarefas'],
  ['notas', 'Notas'],
  ['financas', 'Finanças'],
];
export let ck = { items: [], i: 0, scope: 'tudo', q: '' };

function lerRecentes() {
  try {
    const r = JSON.parse(localStorage.getItem(BUSCA_REC_KEY) || '[]');
    return Array.isArray(r) ? r.filter(x => typeof x === 'string' && x.trim()).slice(0, 8) : [];
  } catch {
    return [];
  }
}

function salvarRecentes(lista) {
  try {
    localStorage.setItem(BUSCA_REC_KEY, JSON.stringify(lista.slice(0, 8)));
  } catch { }
}

function registrarBuscaRecente(q) {
  const txt = String(q || '').trim().replace(/\s+/g, ' ').slice(0, 60);
  if (txt.length < 2) return;
  // Nunca salva valores monetários nas buscas recentes
  if (/^(?:r\$)?\s*[\d.,]+$/i.test(txt)) return;
  const atual = lerRecentes().filter(x => norm(x) !== norm(txt));
  atual.unshift(txt);
  salvarRecentes(atual.slice(0, 8));
}

function removerBuscaRecente(txt) {
  const next = lerRecentes().filter(x => x !== txt);
  salvarRecentes(next);
}

function cmdGroups(q, scope = 'tudo') {
  const nq = norm(q.trim());
  const base = [['tasks', 'Nova tarefa', 'plus'], ['events', 'Novo compromisso', 'plus'], ['tx', 'Novo lançamento', 'plus'], ['bills', 'Nova conta fixa', 'plus'], ['habits', 'Novo hábito', 'plus']].map(([m, t, i]) => ({ t, i, run: () => openForm(m) }));
  base.push({ t: 'Nova nota', i: 'notas', run: newNote }, { t: 'Novo card de estudo', i: 'estudos', run: () => openCardForm() }, { t: 'Estudar agora', i: 'estudos', sub: 'Estudos', run: () => { closeLayer(); sOpen('all'); } }, { t: 'Estatísticas de estudo', i: 'trend', sub: 'Estudos', run: () => { ui.est = 'stats'; if (route() !== 'estudos') goHash('estudos'); else { closeLayer(); render(); } } }, { t: 'Importar cards', i: 'imp', sub: 'Estudos', run: () => sImport() }, { t: 'Equipes e Farm (ZZZ)', i: 'zzz', sub: 'ZZZ', run: () => { zUi.tab = 'equipes'; if (route() !== 'zzz') goHash('zzz'); else { closeLayer(); render(); } } }, { t: 'Sincronizar HoYoLAB (ZZZ)', i: 'sync', sub: 'ZZZ', run: () => { if (route() !== 'zzz') goHash('zzz'); else closeLayer(); zSyncNow(); } });
  if (ZD.st === 'idle') zInit();
  if ((MV.me() || {}).bank) base.push({ t: 'Sincronizar banco', i: 'sync', run: () => { closeLayer(); pSync(true); } });
  base.push({ t: 'Importar extrato', i: 'imp', run: importDlg }, { t: 'Rami e ajustes', i: 'ajustes', sub: 'Conta e dados', run: prefsDlg }, { t: 'Backup dos dados', i: 'bk', run: backupDlg });
  const nav = ROUTES.map(([k, l]) => ({ t: 'Ir para ' + l, i: k, sub: 'Área', run: () => goHash(k) }));
  const all = [...base, ...nav];

  if (!nq) {
    if (scope === 'tarefas') {
      const pends = S.tasks.filter(t => !t.done).slice(0, 6).map(t => ({ t: t.title, i: 'tarefas', sub: t.due ? rel(t.due) : 'Sem prazo', run: () => openForm('tasks', t.id) }));
      return [
        { title: 'Tarefas pendentes', items: pends },
        { title: 'Ações', items: [{ t: 'Nova tarefa', i: 'plus', run: () => openForm('tasks') }, { t: 'Ir para Tarefas', i: 'tarefas', sub: 'Área', run: () => goHash('tarefas') }] },
      ].filter(g => g.items.length);
    }
    if (scope === 'notas') {
      const nts = S.notes.slice(0, 6).map(n => ({ t: n.title || 'Sem título', i: 'notas', sub: (ngOf(n) || {}).name || 'Nota', run: () => openNote(n.id) }));
      return [
        { title: 'Notas recentes', items: nts },
        { title: 'Ações', items: [{ t: 'Nova nota', i: 'plus', run: newNote }, { t: 'Ir para Notas', i: 'notas', sub: 'Área', run: () => goHash('notas') }] },
      ].filter(g => g.items.length);
    }
    if (scope === 'financas') {
      const txs = S.tx.slice().sort((a, b) => (b.date || '').localeCompare(a.date || '')).slice(0, 5).map(x => ({ t: x.desc, i: 'financas', sub: brl(x.amount) + ' · ' + fdate(x.date), run: () => openForm('tx', x.id) }));
      return [
        { title: 'Lançamentos recentes', items: txs },
        { title: 'Ações', items: [{ t: 'Novo lançamento', i: 'plus', run: () => openForm('tx') }, { t: 'Nova conta fixa', i: 'plus', run: () => openForm('bills') }, { t: 'Ir para Finanças', i: 'financas', sub: 'Área', run: () => goHash('financas') }] },
      ].filter(g => g.items.length);
    }
    return [
      { title: 'Ações rápidas', items: base.slice(0, 7) },
      { title: 'Áreas', items: nav },
      { title: 'Mais ferramentas', items: base.slice(7) },
    ].filter(g => g.items.length);
  }

  const groups = [];
  const lim = scope === 'tudo' ? 4 : 10;

  if (scope === 'tudo' || scope === 'tarefas') {
    const items = S.tasks.filter(t => norm(t.title).includes(nq)).slice(0, lim).map(t => ({
      t: t.title, i: 'tarefas', sub: t.done ? 'Concluída' : (t.due ? rel(t.due) : 'Tarefa'), saveQ: true, run: () => openForm('tasks', t.id),
    }));
    if (items.length) groups.push({ title: 'Tarefas', items });
  }
  if (scope === 'tudo' || scope === 'notas') {
    const items = S.notes.filter(n => norm((n.title || '') + ' ' + (n.body || '')).includes(nq)).slice(0, lim).map(n => ({
      t: n.title || 'Sem título', i: 'notas', sub: (ngOf(n) || {}).name || 'Nota', saveQ: true, run: () => openNote(n.id),
    }));
    if (items.length) groups.push({ title: 'Notas', items });
  }
  if (scope === 'tudo') {
    const items = allEv().filter(e => !e.pend && norm(e.title).includes(nq)).slice(0, 4).map(e => ({
      t: e.title, i: 'agenda', sub: fdate(e.date) + (e.time ? ' · ' + e.time : ''), saveQ: true,
      run: () => { ui.sel = e.date; ui.cal = ym(e.date); if (route() !== 'agenda') goHash('agenda'); else { closeLayer(); go(render); } },
    }));
    if (items.length) groups.push({ title: 'Agenda', items });
  }
  if (scope === 'tudo' || scope === 'financas') {
    const txHits = S.tx.filter(x => norm((x.desc || '') + ' ' + (x.cat || '')).includes(nq)).slice(0, lim).map(x => ({
      t: x.desc, i: 'financas', sub: brl(x.amount) + ' · ' + fdate(x.date), saveQ: true, run: () => openForm('tx', x.id),
    }));
    const billHits = S.bills.filter(b => norm((b.name || '') + ' ' + (b.cat || '')).includes(nq)).slice(0, 4).map(b => ({
      t: b.name, i: 'bill', sub: 'Conta fixa · ' + brl(b.amount), saveQ: true, run: () => openForm('bills', b.id),
    }));
    const finItems = [...txHits, ...billHits];
    if (finItems.length) groups.push({ title: 'Finanças', items: finItems });
  }
  if (scope === 'tudo') {
    const cardHits = S.cards.filter(n => norm(plain(n.f) + ' ' + plain(n.b)).includes(nq)).slice(0, 3).map(n => ({
      t: trunc(plain(n.f), 70), i: 'estudos', sub: 'Card · ' + ((deckOf(n) || {}).name || ''), saveQ: true, run: () => openCardForm(n.id),
    }));
    if (cardHits.length) groups.push({ title: 'Estudos', items: cardHits });
    const zHits = (ZD.dados?.agentes || []).filter(a => norm(a.nome + ' ' + a.en).includes(nq)).slice(0, 4).map(a => ({
      t: a.nome, i: 'zzz', sub: `Agente ${a.rank} · ${ZD.dados.elementos[a.el]?.nome || ''}`, saveQ: true,
      run: () => { zUi.tab = 'agentes'; if (route() !== 'zzz') goHash('zzz'); else { closeLayer(); render(); } setTimeout(() => zOpenAg(a.id), 40); },
    }));
    if (zHits.length) groups.push({ title: 'ZZZ', items: zHits });
    const cmds = all.filter(x => norm(x.t).includes(nq)).slice(0, 5);
    if (cmds.length) groups.push({ title: 'Comandos e áreas', items: cmds });
  }

  const raw = q.trim(), p = parseQuickTask(raw, today()), subP = [];
  if (p.due) subP.push(rel(p.due));
  if (p.prio === 1) subP.push('alta'); else if (p.prio === 3) subP.push('baixa');
  const create = {
    t: `Criar tarefa “${p.title}”`, i: 'plus', sub: subP.length ? 'Nova tarefa · ' + subP.join(' · ') : 'Nova tarefa',
    run: () => { S.tasks.push({ id: uid(), title: p.title, due: p.due, prio: p.prio, done: false }); save('tasks'); closeLayer(); render(); toast(p.due ? `Tarefa criada (${rel(p.due)})` : 'Tarefa criada', null, null, { ms: 2400, clearOnNav: true }); },
  };
  groups.push({ title: 'Criar agora', items: [create] });
  return groups;
}

function recentesHTML(q) {
  if (q.trim()) return '';
  const recs = lerRecentes();
  if (!recs.length) return '';
  return `<div class="ck-rec" role="region" aria-label="Buscas recentes">
    <div class="ck-rec-h">
      <span>Recentes</span>
      <button type="button" class="ck-rec-clr" data-act="ckrecclear">Limpar</button>
    </div>
    <div class="ck-rec-list">
      ${recs.map(r => `<span class="ck-rec-chip"><button type="button" class="ck-rec-go" data-act="ckrecgo" data-q="${esc(r)}">${esc(r)}</button><button type="button" class="ck-rec-x" data-act="ckrecdel" data-q="${esc(r)}" aria-label="Remover ${esc(r)} das recentes">${ic('x')}</button></span>`).join('')}
    </div>
  </div>`;
}

export function cmdk() {
  if (SQ) return;
  if (isLayerOpen() && $('#layer form')) return;
  ck.scope = 'tudo';
  ck.q = '';
  const escoposHtml = `<div class="seg ck-seg" role="group" aria-label="Escopo da busca">${BUSCA_ESCOPOS.map(([v, l]) => `<button type="button" data-act="ckscope" data-v="${v}" aria-pressed="${v === ck.scope}">${l}</button>`).join('')}</div>`;
  $('#layer').innerHTML = `<div class="ov top" data-act="close"><div class="dlg glass win cmdk" role="dialog" aria-modal="true" aria-label="Buscar ou criar" tabindex="-1"><h2 class="bar"><span class="bar-nome">BUSCAR.EXE · buscar ou criar</span><button type="button" class="wb dlg-x" aria-label="Fechar" data-act="close">${ic('x')}</button></h2><div class="ckin"><span class="ck-prompt" aria-hidden="true">C:\\HUB&gt;</span><input type="search" id="ckq" placeholder="Buscar ou criar…" enterkeyhint="search" autocomplete="off" aria-label="Buscar ou criar" role="combobox" aria-controls="cklist" aria-expanded="true"></div>${escoposHtml}<div id="ckrec"></div><div class="cklist" id="cklist" role="listbox"></div><div class="ckfoot">↑ ↓ para escolher · Enter para abrir · Esc para fechar</div></div></div>`;
  ck.i = 0;
  ckRender('');
  const inp = $('#ckq'); if (inp) inp.focus();
  setTimeout(() => { const q = $('#ckq'); if (q && document.activeElement !== q) q.focus(); }, 20);
}

export function ckRender(q) {
  ck.q = String(q ?? '');
  const groups = cmdGroups(ck.q, ck.scope || 'tudo');
  const flat = [];
  let html = '';
  for (const g of groups) {
    html += `<div class="ckgrp-h sec" role="presentation">${esc(g.title)}</div>`;
    for (const x of g.items) {
      const idx = flat.length;
      flat.push(x);
      html += `<button type="button" class="ckit mi" role="option" data-act="ckrun" data-i="${idx}" aria-selected="false">${ic(x.i)}<span>${esc(x.t)}</span>${x.sub ? `<small>${esc(x.sub)}</small>` : ''}</button>`;
    }
  }
  ck.items = flat;
  if (ck.i >= ck.items.length) ck.i = 0;
  const recBox = $('#ckrec');
  if (recBox) recBox.innerHTML = recentesHTML(ck.q);
  const listEl = $('#cklist');
  if (listEl) {
    listEl.innerHTML = html || '<p class="meta pad-sm">Nada encontrado neste escopo. Tente outro termo ou mude para Tudo.</p>';
    const sel = listEl.querySelector(`.ckit[data-i="${ck.i}"]`);
    if (sel) sel.setAttribute('aria-selected', 'true');
  }
}

export function ckRun(i) {
  const x = ck.items[i];
  if (!x) return;
  if (x.saveQ && ck.q.trim()) registrarBuscaRecente(ck.q);
  x.run();
}

ACOES.ckscope = b => {
  const v = b.dataset.v || 'tudo';
  ck.scope = v;
  ck.i = 0;
  document.querySelectorAll('.ck-seg [data-act="ckscope"]').forEach(el => {
    el.setAttribute('aria-pressed', String(el.dataset.v === v));
  });
  const inp = $('#ckq');
  ckRender(inp ? inp.value : ck.q);
  if (inp) try { inp.focus({ preventScroll: true }); } catch { }
};

ACOES.ckrecgo = b => {
  const q = b.dataset.q || '';
  const inp = $('#ckq');
  if (inp) {
    inp.value = q;
    try { inp.focus({ preventScroll: true }); } catch { }
  }
  ck.i = 0;
  ckRender(q);
};

ACOES.ckrecdel = b => {
  removerBuscaRecente(b.dataset.q || '');
  const inp = $('#ckq');
  ckRender(inp ? inp.value : '');
  if (inp) try { inp.focus({ preventScroll: true }); } catch { }
};

ACOES.ckrecclear = () => {
  salvarRecentes([]);
  const inp = $('#ckq');
  ckRender(inp ? inp.value : '');
  if (inp) try { inp.focus({ preventScroll: true }); } catch { }
};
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
