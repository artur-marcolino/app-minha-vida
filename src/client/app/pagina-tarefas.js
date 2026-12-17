// Estela · página Tarefas (vidro).
import { $, daysTo, esc, fdate, parse, SEM, today } from './base.js';
import { ic, S, ui } from './identidade.js';
import { ckBox } from './ajudantes.js';
import { save } from './armazenamento.js';
import { closeLayer, openForm, sheet, toast } from './dialogos.js';
import { render } from './zzz.js';
import { ACOES } from './acoes.js';
import { estaEmModoMover, moverBarraHTML, moverControlesHTML, ordenarLocal } from './hig-menu.js';

const IC_FLAG = '<svg class="trf-flag-svg" viewBox="0 0 24 24" aria-hidden="true"><path d="M6 20V4.5M6 5h10.5l-2.2 4 2.2 4H6"/></svg>';
const IC_MAIS = '<svg class="trf-ic" viewBox="0 0 24 24" aria-hidden="true"><circle cx="6" cy="12" r="1.4" fill="currentColor" stroke="none"/><circle cx="12" cy="12" r="1.4" fill="currentColor" stroke="none"/><circle cx="18" cy="12" r="1.4" fill="currentColor" stroke="none"/></svg>';

function trfRow(t, opts = {}) {
  const td = today();
  const late = !!(t.due && t.due < td && !t.done);
  const alta = t.prio == 1 && !t.done;
  const st = opts.st == null ? '' : opts.st >= 0 && opts.st < 8 ? ` data-st="${opts.st}"` : ' data-st="off"';

  let sinalHtml = '';
  let srPrio = '';
  if (t.done) {
    if (!opts.hideDoneDate && t.doneAt && t.doneAt !== td) {
      const dt = daysTo(t.doneAt);
      const q = dt === -1 ? 'ontem' : fdate(t.doneAt);
      sinalHtml = `<span class="trf-sinal num">${esc(q)}</span>`;
    }
  } else if (late) {
    const d = Math.max(1, -daysTo(t.due));
    const q = d === 1 ? 'ontem' : `${d} dias`;
    sinalHtml = `<span class="trf-sinal atraso num">${esc(q)}</span>`;
    if (alta) srPrio = '<span class="sr-only">, prioridade alta</span>';
  } else if (t.due && t.due > td) {
    const dt = daysTo(t.due);
    let q;
    if (dt === 1) q = 'amanhã';
    else {
      const d = parse(t.due);
      q = dt <= 6 ? `${SEM[d.getDay()].slice(0, 3)}, ${d.getDate()}` : d.toLocaleDateString('pt-BR', { day: 'numeric', month: 'short', ...(d.getFullYear() !== new Date().getFullYear() ? { year: 'numeric' } : {}) }).replace('.', '');
    }
    sinalHtml = `<span class="trf-sinal num">${esc(q)}</span>`;
    if (alta) srPrio = '<span class="sr-only">, prioridade alta</span>';
  } else if (alta) {
    sinalHtml = `<span class="trf-flag" role="img" aria-label="Prioridade alta">${IC_FLAG}</span>`;
  }

  const ckLabel = `${t.done ? 'Desmarcar' : 'Concluir'} ${t.title}`;
  const mvHtml = opts.groupKey ? moverControlesHTML('tasks', opts.groupKey, t.id, opts.idx ?? 0, opts.total ?? 0, t.title) : '';
  const emMover = !!(opts.groupKey && estaEmModoMover('tasks', opts.groupKey));
  return `<div class="sw trf-li${emMover ? ' is-mover' : ''}" data-sw="task" data-id="${esc(t.id)}" data-hig-item="${esc(t.id)}"${st}><div class="row row-task trf-row${t.done ? ' done' : ''}${late ? ' is-late' : ''}">${ckBox({ act: 'tdone', id: t.id, checked: t.done, label: ckLabel })}<button type="button" class="link grow task-main trf-main" data-act="edit" data-mod="tasks" data-id="${esc(t.id)}"><span class="ttl trf-row-ttl">${esc(t.title)}</span>${srPrio}${sinalHtml}</button>${mvHtml}</div></div>`;
}

function openMaisSheet() {
  const td = today();
  const temAtraso = S.tasks.some(x => !x.done && x.due && x.due < td);
  const temFeitas = S.tasks.some(x => x.done);
  const itens = [
    `<button type="button" class="trf-sheet-it" data-act="trfnova">${ic('plus')}<span>Nova tarefa</span></button>`,
    temAtraso ? `<button type="button" class="trf-sheet-it" data-act="trfhoje">${ic('agenda')}<span>Trazer atrasadas para hoje</span></button>` : '',
    temFeitas ? `<button type="button" class="trf-sheet-it" data-act="trfconc">${ic('tarefas')}<span>${ui.tkFeitas ? 'Ocultar concluídas' : 'Mostrar concluídas'}</span></button>` : '',
    temFeitas ? `<button type="button" class="trf-sheet-it danger" data-act="trflimpar">${ic('trash')}<span>Limpar concluídas</span></button>` : '',
    `<button type="button" class="trf-sheet-it" data-act="cmdk">${ic('search')}<span>Buscar ou criar</span></button>`,
    `<button type="button" class="trf-sheet-it" data-act="menu">${ic('menu')}<span>Menu principal</span></button>`
  ].filter(Boolean).join('');

  $('#layer').innerHTML = sheet(`
    <h2>Opções</h2>
    <div class="trf-sheet-list" role="group" aria-label="Opções de tarefas">${itens}</div>
  `, 'Opções de tarefas', 'div', '', 'trf-mais-dlg');
}

ACOES.trfmais = () => { openMaisSheet(); };
ACOES.trfnova = () => { openForm('tasks'); };
ACOES.trfhoje = () => {
  const td = today();
  const late = S.tasks.filter(x => !x.done && x.due && x.due < td);
  closeLayer();
  if (!late.length) return;
  const old = S.tasks.map(x => ({ ...x }));
  late.forEach(x => { x.due = td; });
  save('tasks');
  render();
  toast('Trazidas para hoje', () => {
    S.tasks = old;
    save('tasks');
    render();
  });
};
ACOES.trfconc = () => {
  ui.tkFeitas = !ui.tkFeitas;
  closeLayer();
  render();
};
ACOES.trflimpar = () => {
  const old = S.tasks.slice();
  closeLayer();
  if (!old.some(x => x.done)) return;
  S.tasks = S.tasks.filter(x => !x.done);
  save('tasks');
  render();
  toast('Concluídas apagadas', () => {
    S.tasks = old;
    save('tasks');
    render();
  });
};

export function vTarefas() {
  const t = today();
  const pend = S.tasks
    .filter(x => !x.done)
    .sort((a, b) => (a.due || '9999').localeCompare(b.due || '9999') || a.prio - b.prio);

  const groups = [
    ['atrasadas', 'Atrasadas', pend.filter(x => x.due && x.due < t), true],
    ['hoje', 'Hoje', pend.filter(x => x.due === t), false],
    ['proximos', 'Próximos dias', pend.filter(x => x.due && x.due > t), false],
    ['semdata', 'Sem data', pend.filter(x => !x.due), false]
  ];

  const feitas = S.tasks
    .filter(x => x.done)
    .sort((a, b) => {
      if (a.doneAt && b.doneAt) return b.doneAt.localeCompare(a.doneAt);
      if (a.doneAt) return -1;
      if (b.doneAt) return 1;
      return 0;
    });
  const feitasHoje = feitas.filter(x => x.doneAt === t);
  const feitasAnt = feitas.filter(x => x.doneAt !== t);
  const concTitulo = feitasHoje.length ? 'Concluídas hoje' : 'Concluídas';

  let tkSt = 0;
  const body = groups
    .filter(([, , l]) => l.length)
    .map(([gKey, n, l, isLate]) => {
      const ord = ['hoje', 'semdata'].includes(gKey) ? ordenarLocal('tasks', gKey, l) : l;
      return `
      <section class="trf-sec${isLate ? ' is-late' : ''}" aria-label="${esc(n)}">
        <div class="trf-sec-cab">
          <h2 class="trf-sec-ttl${isLate ? ' atraso' : ''}">${esc(n)}</h2>
          ${isLate ? '<button type="button" class="trf-sec-acao" data-act="tkhoje">Trazer para hoje</button>' : ''}
        </div>
        ${moverBarraHTML('tasks', gKey, n)}
        <div class="trf-list" data-hig-group="${esc(gKey)}" data-hig-group-label="${esc(n)}">${ord.map((x, idx) => trfRow(x, { st: tkSt < 8 ? tkSt++ : -1, groupKey: gKey, idx, total: ord.length })).join('')}</div>
      </section>`;
    })
    .join('');

  let concHtml = '';
  if (feitas.length) {
    if (ui.tkFeitas) {
      const hojeHtml = feitasHoje.length
        ? `<div class="trf-list">${feitasHoje.map(x => trfRow(x, { hideDoneDate: true })).join('')}</div>`
        : '';
      const antHtml = feitasAnt.length
        ? `${feitasHoje.length ? '<h3 class="trf-sub-ttl">Anteriores</h3>' : ''}<div class="trf-list">${feitasAnt.map(x => trfRow(x)).join('')}</div>`
        : '';
      concHtml = `
        <section class="trf-sec trf-conc-sec" aria-label="${esc(concTitulo)}">
          <div class="trf-sec-cab">
            <button type="button" class="trf-conc-btn" data-act="tkfeitas" aria-expanded="true">
              <span>${esc(concTitulo)}</span>
              ${ic('down', 'trf-conc-chev')}
            </button>
            <button type="button" class="trf-sec-acao" data-act="cleardone">Limpar</button>
          </div>
          ${hojeHtml}${antHtml}
        </section>`;
    } else {
      concHtml = `
        <div class="trf-conc-bar">
          <button type="button" class="trf-conc-btn" data-act="tkfeitas" aria-expanded="false">
            <span>${esc(concTitulo)}</span>
            ${ic('down', 'trf-conc-chev')}
          </button>
        </div>`;
    }
  }

  return `<div class="wrap pg-tarefas">
    <header class="trf-topo">
      <h1 class="trf-ttl">Tarefas</h1>
      <div class="trf-top-acoes">
        <button type="button" class="trf-tb-btn trf-tb-busca" data-act="cmdk" aria-label="Buscar tarefas" title="Buscar tarefas">${ic('search', 'trf-ic')}</button>
        <button type="button" class="trf-tb-btn" data-act="trfmais" aria-label="Mais opções" title="Mais opções">${IC_MAIS}</button>
      </div>
    </header>
    <div class="trf-qa-wrap">
      <form class="qa tk-qa trf-qa" data-form="quicktask">
        <button type="submit" class="trf-qa-ic" aria-label="Adicionar tarefa">${ic('plus', 'trf-ic-18')}</button>
        <input type="text" id="qt-main" class="trf-qa-in" placeholder="Adicionar tarefa" aria-label="Adicionar tarefa" enterkeyhint="done" autocomplete="off">
        <span class="trf-qa-dica" aria-hidden="true">ex.: sexta</span>
      </form>
      <div class="qt-hint tk-pilulas trf-pilulas" data-qthint="qt-main" aria-live="polite" hidden></div>
    </div>
    <div class="trf-corpo">
      ${body || `<div class="hig-empty"><p class="hig-empty-ttl">Nada pendente</p><p class="hig-empty-sub">Aproveite o respiro ou anote o próximo passo para não esquecer.</p><button type="button" class="btn pri hig-empty-cta" data-act="new" data-mod="tasks">${ic('plus')}<span>Nova tarefa</span></button></div>`}
      ${concHtml}
    </div>
    <button type="button" class="trf-fab" data-act="fab" aria-label="Nova tarefa" title="Nova tarefa">${ic('plus', 'trf-fab-ic')}</button>
  </div>`;
}
