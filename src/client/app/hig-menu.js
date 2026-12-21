// Estela · HIG menu de toque longo (item 1) e reordenação local por grupo em Tarefas/Hábitos (item 15).
// Ordem local fica só em localStorage deste aparelho; nunca altera os arrays salvos (S.tasks / S.habits).
// Nunca exclui direto: abre a edição existente e foca o controle de exclusão para confirmação segura.

import { $, brl, esc, fdate, rel, today, ym } from './base.js';
import { ic, ngOf, S, ui } from './identidade.js';
import { G } from './google.js';
import { save } from './armazenamento.js';
import { buzz, icExtra } from './ajudantes.js';
import { closeLayer, doneTask, isLayerOpen, openForm, payBill, sheet, toast } from './dialogos.js';
import { hDone, habAct, openHabit, openHabitForm } from './habitos.js';
import { openNote } from './comandos.js';
import { deckOf, plain, trunc } from './estudos-fsrs.js';
import { cAct, openCardForm, openDeckMenu } from './estudos-baralho.js';
import { sOpen } from './estudos-sessao.js';
import { render } from './zzz.js';
import { ACOES } from './acoes.js';

/* ---------- 1. Ordem local por grupo (só neste aparelho, sem tocar S.tasks/S.habits) ---------- */
const ORDEM_KEYS = {
  tasks: 'mv.hig.ordem.tasks',
  habits: 'mv.hig.ordem.habits',
};

let modoMover = null; // { mod: 'tasks'|'habits', group: string, label: string }

function lerMapaOrdem(mod) {
  const k = ORDEM_KEYS[mod];
  if (!k) return {};
  try {
    const r = JSON.parse(localStorage.getItem(k) || '{}');
    return r && typeof r === 'object' ? r : {};
  } catch {
    return {};
  }
}

function gravarMapaOrdem(mod, mapa) {
  const k = ORDEM_KEYS[mod];
  if (!k) return;
  try {
    localStorage.setItem(k, JSON.stringify(mapa));
  } catch { }
}

export function ordenarLocal(mod, groupKey, list) {
  if (!Array.isArray(list) || list.length <= 1) return list ? list.slice() : [];
  const mapa = lerMapaOrdem(mod);
  const ids = Array.isArray(mapa[groupKey]) ? mapa[groupKey] : null;
  if (!ids || !ids.length) return list.slice();
  const pos = new Map();
  ids.forEach((id, i) => { if (typeof id === 'string') pos.set(id, i); });
  return list
    .map((item, origIdx) => ({ item, origIdx, p: pos.has(item.id) ? pos.get(item.id) : 1e9 + origIdx }))
    .sort((a, b) => a.p - b.p || a.origIdx - b.origIdx)
    .map(x => x.item);
}

export function definirOrdemGrupo(mod, groupKey, ids) {
  const mapa = lerMapaOrdem(mod);
  mapa[groupKey] = ids.filter(x => typeof x === 'string');
  gravarMapaOrdem(mod, mapa);
}

export function moverNoGrupo(mod, groupKey, idsAtuais, id, delta) {
  const arr = idsAtuais.slice();
  const idx = arr.indexOf(id);
  if (idx < 0) return false;
  let alvo = idx;
  if (delta === 'top') alvo = 0;
  else alvo = Math.max(0, Math.min(arr.length - 1, idx + Number(delta)));
  if (alvo === idx) return false;
  const [it] = arr.splice(idx, 1);
  arr.splice(alvo, 0, it);
  definirOrdemGrupo(mod, groupKey, arr);
  buzz(buzz.sel);
  render();
  return true;
}

export function estaEmModoMover(mod, groupKey) {
  if (!modoMover) return false;
  if (mod && modoMover.mod !== mod) return false;
  if (groupKey != null && modoMover.group !== groupKey) return false;
  return true;
}

export function ativarModoMover(mod, groupKey, label = '') {
  modoMover = { mod, group: groupKey, label };
  buzz(buzz.sel);
  render();
}

export function sairModoMover() {
  if (!modoMover) return;
  modoMover = null;
  render();
}

const IC_GRIP = '<svg viewBox="0 0 24 24" aria-hidden="true"><circle cx="9" cy="6.5" r="1.4" fill="currentColor" stroke="none"/><circle cx="15" cy="6.5" r="1.4" fill="currentColor" stroke="none"/><circle cx="9" cy="12" r="1.4" fill="currentColor" stroke="none"/><circle cx="15" cy="12" r="1.4" fill="currentColor" stroke="none"/><circle cx="9" cy="17.5" r="1.4" fill="currentColor" stroke="none"/><circle cx="15" cy="17.5" r="1.4" fill="currentColor" stroke="none"/></svg>';
const IC_UP = '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M6.5 14.5L12 9l5.5 5.5"/></svg>';
const IC_DN = '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M6.5 9.5L12 15l5.5-5.5"/></svg>';

export function moverBarraHTML(mod, groupKey, label) {
  if (!estaEmModoMover(mod, groupKey)) return '';
  return `<div class="hig-mover-bar" role="region" aria-label="Reordenando ${esc(label)}">
    <span class="hig-mover-txt">Reordenando <b>${esc(label)}</b> · arraste pela alça ou use as setas</span>
    <button type="button" class="btn sm pri hig-mover-ok" data-act="higmovfim">Concluir</button>
  </div>`;
}

export function moverControlesHTML(mod, groupKey, id, idx, total, nome) {
  if (!estaEmModoMover(mod, groupKey)) return '';
  return `<div class="hig-mv-ctrls" data-hig-mv="${esc(mod)}" data-hig-g="${esc(groupKey)}" data-hig-id="${esc(id)}">
    <button type="button" class="hig-mv-btn" data-act="higmvstep" data-mod="${esc(mod)}" data-g="${esc(groupKey)}" data-id="${esc(id)}" data-d="-1"${idx <= 0 ? ' disabled' : ''} aria-label="Mover ${esc(nome)} para cima">${IC_UP}</button>
    <button type="button" class="hig-mv-btn" data-act="higmvstep" data-mod="${esc(mod)}" data-g="${esc(groupKey)}" data-id="${esc(id)}" data-d="1"${idx >= total - 1 ? ' disabled' : ''} aria-label="Mover ${esc(nome)} para baixo">${IC_DN}</button>
    <span class="hig-drag-handle" role="button" tabindex="0" aria-label="Arrastar para reordenar ${esc(nome)}" data-hig-handle="1">${IC_GRIP}</span>
  </div>`;
}

/* ---------- 2. Arrasto pela alça (touch-action:none só em .hig-drag-handle) ---------- */
let dragSt = null;

function limparDrag() {
  if (!dragSt) return;
  const { itemEl, linha, listEl } = dragSt;
  if (itemEl) itemEl.classList.remove('hig-dragging');
  if (linha && linha.isConnected) linha.remove();
  if (listEl) listEl.classList.remove('hig-drag-ativo');
  dragSt = null;
}

function iniciarDragHandle(e, handle) {
  const ctrls = handle.closest('.hig-mv-ctrls');
  const listEl = handle.closest('[data-hig-group]');
  if (!ctrls || !listEl) return;
  const mod = ctrls.dataset.higMv;
  const groupKey = ctrls.dataset.higG;
  const id = ctrls.dataset.higId;
  const rows = [...listEl.querySelectorAll(':scope > [data-hig-item]')];
  const itemEl = handle.closest('[data-hig-item]');
  if (!itemEl || rows.length <= 1) return;

  e.preventDefault();
  e.stopPropagation();

  const linha = document.createElement('div');
  linha.className = 'hig-drop-line';
  linha.setAttribute('aria-hidden', 'true');

  listEl.classList.add('hig-drag-ativo');
  itemEl.classList.add('hig-dragging');
  try { handle.setPointerCapture(e.pointerId); } catch { }
  buzz(buzz.sel);

  dragSt = {
    pointerId: e.pointerId,
    mod,
    groupKey,
    id,
    listEl,
    itemEl,
    rows,
    linha,
    targetIdx: rows.indexOf(itemEl),
  };
}

function moverDragHandle(e) {
  if (!dragSt || e.pointerId !== dragSt.pointerId) return;
  e.preventDefault();
  const { rows, listEl, linha } = dragSt;
  const y = e.clientY;
  let alvo = rows.length;
  for (let i = 0; i < rows.length; i++) {
    const r = rows[i].getBoundingClientRect();
    if (y < r.top + r.height / 2) {
      alvo = i;
      break;
    }
  }
  dragSt.targetIdx = alvo;
  if (alvo >= rows.length) {
    listEl.appendChild(linha);
  } else {
    listEl.insertBefore(linha, rows[alvo]);
  }
}

function finalizarDragHandle(e, cancelado = false) {
  if (!dragSt || (e && e.pointerId != null && e.pointerId !== dragSt.pointerId)) return;
  const st = dragSt;
  limparDrag();
  if (cancelado) return;
  const ids = st.rows.map(r => r.dataset.higItem).filter(Boolean);
  const oldIdx = ids.indexOf(st.id);
  if (oldIdx < 0) return;
  let nextIdx = st.targetIdx;
  if (nextIdx > oldIdx) nextIdx--;
  nextIdx = Math.max(0, Math.min(ids.length - 1, nextIdx));
  if (nextIdx === oldIdx) return;
  const [it] = ids.splice(oldIdx, 1);
  ids.splice(nextIdx, 0, it);
  definirOrdemGrupo(st.mod, st.groupKey, ids);
  buzz(buzz.ok);
  render();
}

/* ---------- 3. Exclusão segura via edição existente (nunca exclui direto) ---------- */
function focarExclusaoExistente() {
  setTimeout(() => {
    const dlg = $('#layer .dlg');
    if (!dlg) return;
    const delBtn = dlg.querySelector('[data-act="del"], [data-act="hdel"], [data-act="gdel"], [data-act="cdel"], [data-act="sdeckdel"], [data-act="ntsdel"]');
    if (delBtn) {
      delBtn.classList.add('hig-del-foco');
      try { delBtn.scrollIntoView({ block: 'center', behavior: 'smooth' }); } catch { }
      try { delBtn.focus({ preventScroll: true }); } catch { }
    }
  }, 70);
}

/* ---------- 4. Identificação do item alvo no toque longo ---------- */
const EXCLUIR_LP_SEL = [
  'input', 'textarea', 'select', 'option', '[contenteditable]',
  '.ck', '.ck-wrap', '[data-act="tdone"]', '[data-act="bpay"]',
  '.hab-alvo', '.hab-contagem-btn', '.hab-g-cel',
  '.chart svg', '.hig-chart svg',
  '.tb-add', '.ag-fab', '.trf-fab', '.fin-fab', '.nts-fab',
  '.hig-drag-handle', '.hig-mv-btn', '.hig-mover-bar',
  '#layer', '.sw.drag',
].join(',');

const ALVO_LP_SEL = [
  '.trf-main[data-act="edit"][data-mod="tasks"]',
  '.task-main[data-act="edit"][data-mod="tasks"]',
  '.sw[data-sw="task"]',
  '.fin-vencer-btn[data-act="edit"][data-mod="bills"]',
  '.bill-main[data-act="edit"][data-mod="bills"]',
  '.sw[data-sw="bill"]',
  '.fin-tx-item[data-act="edit"][data-mod="tx"]',
  '.tx-main[data-act="edit"][data-mod="tx"]',
  '.sw[data-sw="tx"]',
  '.nts-row[data-act="opennote"]',
  '.nitem[data-act="opennote"]',
  '.hab-nome-btn[data-act="hopen"]',
  '.hab-g-nome[data-act="hopen"]',
  '.hcard[data-act="hopen"]',
  '.hab-row',
  '.ag-tl-btn[data-act="edit"][data-mod="events"]',
  '.ag-tl-btn[data-act="gview"]',
  '.ag-diatodo-btn[data-act="edit"][data-mod="events"]',
  '.ag-diatodo-btn[data-act="gview"]',
  '.ag-mes-ev-btn[data-act="edit"][data-mod="events"]',
  '.ag-mes-ev-btn[data-act="gview"]',
  '.tl button[data-act="edit"][data-mod="events"]',
  '.tl button[data-act="gview"]',
  '.est-baralho-btn[data-act="estbar"]',
  '.est-cartao-row[data-act="cedit"]',
].join(',');

function resolverAlvo(target) {
  if (!target || !target.closest) return null;
  if (target.closest(EXCLUIR_LP_SEL)) return null;
  const el = target.closest(ALVO_LP_SEL);
  if (!el) return null;

  // Tarefa
  if (el.matches('.trf-main, .task-main, .sw[data-sw="task"]')) {
    const id = el.dataset.id;
    const item = S.tasks.find(x => x.id === id);
    if (!item) return null;
    const groupEl = el.closest('[data-hig-group]');
    return {
      kind: 'task',
      id,
      item,
      groupKey: groupEl ? groupEl.dataset.higGroup : '',
      groupLabel: groupEl ? (groupEl.dataset.higGroupLabel || '') : '',
      groupIds: groupEl ? [...groupEl.querySelectorAll(':scope > [data-hig-item]')].map(x => x.dataset.higItem) : [],
      rowEl: el.closest('.sw') || el,
    };
  }
  // Conta fixa
  if (el.matches('.fin-vencer-btn, .bill-main, .sw[data-sw="bill"]')) {
    const id = el.dataset.id;
    const item = S.bills.find(x => x.id === id);
    if (!item) return null;
    const ck = (el.closest('li, .sw') || el).querySelector('[data-act="bpay"]');
    const mes = (ck && ck.dataset.m) || el.dataset.m || ui.fin || ym(today());
    return { kind: 'bill', id, item, mes, rowEl: el };
  }
  // Lançamento
  if (el.matches('.fin-tx-item, .tx-main, .sw[data-sw="tx"]')) {
    const id = el.dataset.id;
    const item = S.tx.find(x => x.id === id);
    if (!item) return null;
    return { kind: 'tx', id, item, rowEl: el };
  }
  // Nota
  if (el.matches('.nts-row, .nitem')) {
    const id = el.dataset.id;
    const item = S.notes.find(x => x.id === id);
    if (!item) return null;
    return { kind: 'note', id, item, rowEl: el };
  }
  // Hábito
  if (el.matches('.hab-nome-btn, .hab-g-nome, .hcard, .hab-row')) {
    const btn = el.matches('.hab-row') ? el.querySelector('[data-act="hopen"]') : el;
    const id = btn && btn.dataset.id;
    const item = S.habits.find(x => x.id === id);
    if (!item) return null;
    const groupEl = el.closest('[data-hig-group]');
    return {
      kind: 'habit',
      id,
      item,
      groupKey: groupEl ? groupEl.dataset.higGroup : '',
      groupLabel: groupEl ? (groupEl.dataset.higGroupLabel || '') : '',
      groupIds: groupEl ? [...groupEl.querySelectorAll(':scope > [data-hig-item]')].map(x => x.dataset.higItem) : [],
      rowEl: el,
    };
  }
  // Evento local ou Google
  if (el.matches('[data-act="edit"][data-mod="events"]')) {
    const id = el.dataset.id;
    const item = S.events.find(x => x.id === id);
    if (!item) return null;
    return { kind: 'event', id, item, rowEl: el };
  }
  if (el.matches('[data-act="gview"]')) {
    const id = el.dataset.id;
    const item = G.ev.find(x => x.id === id);
    if (!item) return null;
    return { kind: 'gevent', id, item, btnEl: el, rowEl: el };
  }
  // Baralho Estudos
  if (el.matches('.est-baralho-btn[data-act="estbar"]')) {
    const id = el.dataset.id;
    const item = S.decks.find(x => x.id === id);
    if (!item) return null;
    return { kind: 'deck', id, item, rowEl: el };
  }
  // Cartão Estudos
  if (el.matches('.est-cartao-row[data-act="cedit"]')) {
    const id = el.dataset.id;
    const item = S.cards.find(x => x.id === id);
    if (!item) return null;
    return { kind: 'card', id, item, rowEl: el };
  }
  return null;
}

/* ---------- 5. Montagem do menu de contexto (até 3 grupos, prévia escapada, role=menu) ---------- */
let ctxAcoes = [];

function montarContexto(alvo) {
  const td = today();
  ctxAcoes = [];
  const add = (label, icon, run, opts = {}) => {
    const idx = ctxAcoes.length;
    ctxAcoes.push(run);
    return { idx, label, icon, danger: !!opts.danger, disabled: !!opts.disabled };
  };

  let titulo = '';
  let sub = '';
  const grupos = [];

  if (alvo.kind === 'task') {
    const t = alvo.item;
    titulo = t.title || 'Tarefa';
    sub = t.done ? 'Concluída' : t.due ? `Prazo: ${rel(t.due)}` : 'Sem prazo';
    const g1 = [
      add(t.done ? 'Reabrir tarefa' : 'Concluir tarefa', 'tarefas', () => {
        closeLayer();
        doneTask(t.id, !t.done, alvo.rowEl && alvo.rowEl.querySelector('.ck'));
      }),
    ];
    if (!t.done && t.due !== td) {
      g1.push(add('Trazer para hoje', 'agenda', () => {
        closeLayer();
        const prevDue = t.due;
        t.due = td;
        save('tasks');
        render();
        buzz(buzz.ok);
        toast('Tarefa trazida para hoje', () => {
          if (!S.tasks.includes(t) || t.due !== td) { toast('O prazo mudou. Confira a tarefa.'); return; }
          t.due = prevDue;
          save('tasks');
          render();
        });
      }));
    }
    grupos.push(g1);

    const g2 = [
      add('Editar tarefa', 'edit', () => {
        openForm('tasks', t.id);
      }),
    ];
    if (['hoje', 'semdata'].includes(alvo.groupKey) && alvo.groupIds.length > 1) {
      const i = alvo.groupIds.indexOf(t.id);
      if (i > 0) {
        g2.push(add('Mover para cima', 'left', () => {
          closeLayer();
          moverNoGrupo('tasks', alvo.groupKey, alvo.groupIds, t.id, -1);
        }));
      }
      if (i >= 0 && i < alvo.groupIds.length - 1) {
        g2.push(add('Mover para baixo', 'down', () => {
          closeLayer();
          moverNoGrupo('tasks', alvo.groupKey, alvo.groupIds, t.id, 1);
        }));
      }
      g2.push(add('Reordenar grupo…', 'menu', () => {
        closeLayer();
        ativarModoMover('tasks', alvo.groupKey, alvo.groupLabel || 'grupo');
      }));
    }
    grupos.push(g2);

    grupos.push([
      add('Excluir…', 'trash', () => {
        openForm('tasks', t.id);
        focarExclusaoExistente();
      }, { danger: true }),
    ]);
  } else if (alvo.kind === 'bill') {
    const b = alvo.item;
    const paid = !!(b.paid && b.paid[alvo.mes]);
    titulo = b.name || 'Conta fixa';
    sub = `${brl(b.amount)} · dia ${b.day}${paid ? ' · paga' : ''}`;
    grupos.push([
      add(paid ? 'Desmarcar pagamento' : 'Marcar como paga', 'tarefas', () => {
        closeLayer();
        payBill(b.id, alvo.mes, !paid, alvo.rowEl);
      }),
    ]);
    grupos.push([
      add('Editar conta fixa', 'edit', () => openForm('bills', b.id)),
    ]);
    grupos.push([
      add('Excluir…', 'trash', () => {
        openForm('bills', b.id);
        focarExclusaoExistente();
      }, { danger: true }),
    ]);
  } else if (alvo.kind === 'tx') {
    const x = alvo.item;
    titulo = x.desc || 'Lançamento';
    sub = `${brl(x.amount)} · ${fdate(x.date)}${x.cat ? ' · ' + x.cat : ''}`;
    grupos.push([
      add('Editar lançamento', 'edit', () => openForm('tx', x.id)),
    ]);
    grupos.push([
      add('Excluir…', 'trash', () => {
        openForm('tx', x.id);
        focarExclusaoExistente();
      }, { danger: true }),
    ]);
  } else if (alvo.kind === 'note') {
    const n = alvo.item;
    const grp = ngOf(n);
    titulo = n.title || 'Sem título';
    sub = grp ? `Nota · ${grp.name}` : 'Nota';
    grupos.push([
      add('Abrir nota', 'notas', () => {
        openNote(n.id);
      }),
      add(n.pinned ? 'Desafixar nota' : 'Fixar no topo', 'pin', () => {
        closeLayer();
        n.pinned = !n.pinned;
        save('notes');
        render();
        buzz(buzz.sel);
        toast(n.pinned ? 'Fixada no topo' : 'Nota desafixada');
      }),
      add('Copiar texto', 'copy', () => {
        closeLayer();
        const txt = (n.title ? n.title + '\n\n' : '') + (n.body || '');
        navigator.clipboard?.writeText(txt).then(() => toast('Nota copiada'), () => toast('Não foi possível copiar'));
      }),
    ]);
    grupos.push([
      add('Excluir…', 'trash', () => {
        openNote(n.id);
        const opcoes = () => {
          if (ui.note !== n.id || isLayerOpen()) return;
          if (matchMedia('(max-width:760px)').matches && history.state?.mvBack !== 'note') return;
          ACOES.ntsmais?.();
          focarExclusaoExistente();
        };
        if (history.state?.mvLayer) {
          const ac = new AbortController();
          addEventListener('popstate', () => requestAnimationFrame(opcoes), { once: true, signal: ac.signal });
          setTimeout(() => ac.abort(), 1200);
        } else requestAnimationFrame(opcoes);
      }, { danger: true }),
    ]);
  } else if (alvo.kind === 'habit') {
    const h = alvo.item;
    const d = ui.hDia || td;
    const done = hDone(h, d);
    titulo = h.name || 'Hábito';
    sub = done ? 'Feito no dia selecionado' : 'Pendente no dia selecionado';
    grupos.push([
      add(done ? 'Desmarcar dia' : 'Marcar como feito', 'tarefas', () => {
        closeLayer();
        if (S.habits.includes(h) && hDone(h, d) === done) habAct('hmarcar', { dataset: { id: h.id, d } });
        else toast('O registro mudou. Confira o dia antes de ajustar.');
      }),
      add('Ver detalhes e histórico', 'trend', () => openHabit(h.id)),
    ]);
    const g2 = [
      add('Editar hábito', 'edit', () => openHabitForm(h.id)),
    ];
    if (alvo.groupKey && alvo.groupIds.length > 1) {
      const i = alvo.groupIds.indexOf(h.id);
      if (i > 0) {
        g2.push(add('Mover para cima', 'left', () => {
          closeLayer();
          moverNoGrupo('habits', alvo.groupKey, alvo.groupIds, h.id, -1);
        }));
      }
      if (i >= 0 && i < alvo.groupIds.length - 1) {
        g2.push(add('Mover para baixo', 'down', () => {
          closeLayer();
          moverNoGrupo('habits', alvo.groupKey, alvo.groupIds, h.id, 1);
        }));
      }
      g2.push(add('Reordenar grupo…', 'menu', () => {
        closeLayer();
        ativarModoMover('habits', alvo.groupKey, alvo.groupLabel || 'hábitos');
      }));
    }
    grupos.push(g2);
    grupos.push([
      add('Excluir…', 'trash', () => {
        openHabitForm(h.id);
        focarExclusaoExistente();
      }, { danger: true }),
    ]);
  } else if (alvo.kind === 'event') {
    const ev = alvo.item;
    titulo = ev.title || 'Compromisso';
    sub = `${fdate(ev.date)}${ev.time ? ' · ' + ev.time : ' · dia todo'}`;
    grupos.push([
      add('Editar compromisso', 'edit', () => openForm('events', ev.id)),
    ]);
    grupos.push([
      add('Excluir…', 'trash', () => {
        openForm('events', ev.id);
        focarExclusaoExistente();
      }, { danger: true }),
    ]);
  } else if (alvo.kind === 'gevent') {
    const ev = alvo.item;
    titulo = ev.title || 'Evento do Google';
    sub = `${fdate(ev.date)}${ev.time ? ' · ' + ev.time : ' · dia todo'} · Google Agenda`;
    grupos.push([
      add(ev.canEdit ? 'Editar no Google Agenda' : 'Ver evento', 'agenda', () => {
        closeLayer();
        setTimeout(() => { if (alvo.btnEl && alvo.btnEl.isConnected) alvo.btnEl.click(); }, 30);
      }),
    ]);
    if (ev.canEdit) {
      grupos.push([
        add('Excluir…', 'trash', () => {
          closeLayer();
          setTimeout(() => {
            if (alvo.btnEl && alvo.btnEl.isConnected) alvo.btnEl.click();
            focarExclusaoExistente();
          }, 30);
        }, { danger: true }),
      ]);
    }
  } else if (alvo.kind === 'deck') {
    const d = alvo.item;
    titulo = d.name || 'Baralho';
    sub = 'Baralho de estudos';
    grupos.push([
      add('Revisar baralho', 'estudos', () => {
        closeLayer();
        sOpen(d.id);
      }),
      add('Adicionar cartão', 'plus', () => openCardForm(null, { deck: d.id })),
    ]);
    grupos.push([
      add('Opções do baralho', 'ajustes', () => openDeckMenu(d.id)),
    ]);
    grupos.push([
      add('Excluir…', 'trash', () => {
        openDeckMenu(d.id);
        focarExclusaoExistente();
      }, { danger: true }),
    ]);
  } else if (alvo.kind === 'card') {
    const n = alvo.item;
    const dk = deckOf(n);
    titulo = trunc(plain(n.f), 80) || 'Cartão de estudo';
    sub = dk ? `Cartão · ${dk.name}` : 'Cartão';
    grupos.push([
      add('Editar cartão', 'edit', () => openCardForm(n.id)),
      add(n.fl ? 'Desmarcar cartão' : 'Marcar cartão', 'bolt', () => {
        closeLayer();
        cAct('cflag', n.id);
      }),
    ]);
    grupos.push([
      add('Excluir…', 'trash', () => {
        openCardForm(n.id);
        focarExclusaoExistente();
      }, { danger: true }),
    ]);
  }

  const renderIcon = name => (name === 'pin' || name === 'copy' ? icExtra(name) : ic(name));
  const gruposHtml = grupos.filter(g => g.length).map(g => `
    <div class="hig-ctx-grp" role="group">
      ${g.map(a => `<button type="button" class="hig-ctx-it mi${a.danger ? ' is-danger' : ''}" role="menuitem" data-act="higctx" data-i="${a.idx}"${a.disabled ? ' disabled' : ''}>
        <span class="hig-ctx-ic" aria-hidden="true">${renderIcon(a.icon)}</span>
        <span class="hig-ctx-tx">${esc(a.label)}</span>
      </button>`).join('')}
    </div>`).join('');

  $('#layer').innerHTML = sheet(`
    <div class="hig-ctx-prev" aria-hidden="false">
      <p class="hig-ctx-ttl">${esc(titulo)}</p>
      ${sub ? `<p class="hig-ctx-sub num">${esc(sub)}</p>` : ''}
    </div>
    <div class="hig-ctx-menu" role="menu" aria-label="Ações para ${esc(titulo)}">
      ${gruposHtml}
    </div>
  `, `Opções para ${titulo}`, 'div', 'data-no-draft="1"', 'ctx');

  requestAnimationFrame(() => {
    const first = $('#layer .dlg.ctx [role="menuitem"]:not([disabled])');
    if (first) try { first.focus({ preventScroll: true }); } catch { }
  });
}

/* ---------- 6. Listeners de toque longo, clique direito e teclado do menu ---------- */
let lpState = null;
let skipClickUntil = 0;

function cancelarLP() {
  if (!lpState) return;
  clearTimeout(lpState.timer);
  lpState = null;
}

function abrirMenu(alvo) {
  skipClickUntil = Date.now() + 650;
  buzz(buzz.sel);
  montarContexto(alvo);
}

ACOES.higctx = b => {
  const fn = ctxAcoes[Number(b.dataset.i)];
  if (typeof fn === 'function') fn();
};

ACOES.higmovfim = () => sairModoMover();

ACOES.higmvstep = b => {
  const mod = b.dataset.mod;
  const g = b.dataset.g;
  const id = b.dataset.id;
  const d = Number(b.dataset.d);
  const groupEl = b.closest('[data-hig-group]');
  if (!groupEl) return;
  const ids = [...groupEl.querySelectorAll(':scope > [data-hig-item]')].map(x => x.dataset.higItem).filter(Boolean);
  moverNoGrupo(mod, g, ids, id, d);
  // Restaura foco no botão após render
  requestAnimationFrame(() => {
    const again = document.querySelector(`[data-act="higmvstep"][data-id="${CSS.escape(id)}"][data-d="${d}"]`);
    if (again && !again.disabled) try { again.focus({ preventScroll: true }); } catch { }
  });
};

ACOES.higmover = b => {
  const mod = b.dataset.mod;
  const g = b.dataset.g;
  const label = b.dataset.lbl || '';
  closeLayer();
  if (estaEmModoMover(mod, g)) sairModoMover();
  else ativarModoMover(mod, g, label);
};

function iniciar() {
  document.addEventListener('pointerdown', e => {
    skipClickUntil = 0; // Um novo toque é intencional, inclusive dentro do menu.
    // Alça de arraste no modo Mover tem prioridade exclusiva
    const handle = e.target && e.target.closest && e.target.closest('[data-hig-handle="1"]');
    if (handle) {
      iniciarDragHandle(e, handle);
      return;
    }
    if (e.pointerType === 'mouse' && e.button !== 0) return;
    if (!e.isPrimary || isLayerOpen() || modoMover) return;
    const alvo = resolverAlvo(e.target);
    if (!alvo) return;

    cancelarLP();
    const st = {
      id: e.pointerId,
      x: e.clientX,
      y: e.clientY,
      alvo,
      timer: 0,
    };
    st.timer = setTimeout(() => {
      if (lpState !== st) return;
      lpState = null;
      if (isLayerOpen() || document.querySelector('.sw.drag')) return;
      abrirMenu(st.alvo);
    }, 460);
    lpState = st;
  }, { passive: false });

  document.addEventListener('pointermove', e => {
    if (dragSt) {
      moverDragHandle(e);
      return;
    }
    if (!lpState || e.pointerId !== lpState.id) return;
    if (Math.hypot(e.clientX - lpState.x, e.clientY - lpState.y) > 8) {
      cancelarLP();
    }
  }, { passive: false });

  document.addEventListener('pointerup', e => {
    if (dragSt) finalizarDragHandle(e, false);
    if (lpState && e.pointerId === lpState.id) cancelarLP();
  }, { passive: true });

  document.addEventListener('pointercancel', e => {
    if (dragSt) finalizarDragHandle(e, true);
    if (lpState && e.pointerId === lpState.id) cancelarLP();
  }, { passive: true });

  addEventListener('scroll', cancelarLP, { passive: true, capture: true });
  for (const ev of ['hashchange', 'popstate', 'blur']) {
    addEventListener(ev, () => {
      cancelarLP();
      limparDrag();
      if (ev === 'hashchange' && modoMover) modoMover = null;
    });
  }

  // Clique direito (desktop) ou contextmenu em linhas elegíveis; nunca bloqueia inputs/textareas
  document.addEventListener('contextmenu', e => {
    const t = e.target;
    if (t && t.closest && t.closest('input, textarea, select, [contenteditable]')) return;
    if (Date.now() < skipClickUntil) { e.preventDefault(); return; }
    if (isLayerOpen() || modoMover) return;
    const alvo = resolverAlvo(t);
    if (!alvo) return;
    e.preventDefault();
    cancelarLP();
    if (Date.now() < skipClickUntil) return;
    abrirMenu(alvo);
  });

  // Suprime clique fantasma após toque longo
  document.addEventListener('click', e => {
    // Ao soltar o dedo, o Chrome pode redirecionar o clique para a própria folha.
    if (Date.now() < skipClickUntil && e.detail !== 0) {
      skipClickUntil = 0;
      e.preventDefault();
      e.stopPropagation();
    }
  }, true);

  // Teclado: setas dentro do menu role="menu" e Escape para sair do modo Mover
  document.addEventListener('keydown', e => {
    if (e.key === 'Escape' && modoMover && !isLayerOpen()) {
      e.preventDefault();
      sairModoMover();
      return;
    }
    const menu = $('#layer .dlg.ctx .hig-ctx-menu');
    if (!menu) return;
    if (e.key === 'ArrowDown' || e.key === 'ArrowUp') {
      const items = [...menu.querySelectorAll('[role="menuitem"]:not([disabled])')];
      if (!items.length) return;
      e.preventDefault();
      const idx = items.indexOf(document.activeElement);
      const next = (idx + (e.key === 'ArrowDown' ? 1 : -1) + items.length) % items.length;
      items[next].focus();
    }
  });
}

if (typeof document !== 'undefined') {
  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', iniciar, { once: true });
  } else {
    iniciar();
  }
}
