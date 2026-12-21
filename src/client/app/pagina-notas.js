// Estela · página Notas (vidro). Lista com pílulas de grupos, Fixadas e seções por data; editor em tela cheia; folhas de opções e grupo.
import { $, addDays, esc, MES, norm, pad, parse, today } from './base.js';
import { ngOf, ngSorted, S, setNG, ui } from './identidade.js';
import { save } from './armazenamento.js';
import { go } from './ajudantes.js';
import { descartarNotasVazias, ngDlg } from './comandos.js';
import { closeLayer, popSub, remove, sheet, toast } from './dialogos.js';
import { render, renderPart } from './zzz.js';
import { ACOES } from './acoes.js';
import { px } from './k98-icones.js';

const CORES_VALIDAS = new Set(['cyan', 'azure', 'lav', 'royal', 'gold', 'crimson']);
const SEM_CURTO = ['Dom', 'Seg', 'Ter', 'Qua', 'Qui', 'Sex', 'Sáb'];

const IC = {
  search: '<circle cx="11" cy="11" r="6.5"/><path d="M16 16l4 4"/>',
  pin: '<path d="M14.5 4.5l5 5-2 2-1.5-.5-3.5 3.5.5 3-1.5 1.5-3-3-4 4 4-4-3-3 1.5-1.5 3 .5 3.5-3.5-.5-1.5z"/>',
  plus: '<path d="M12 5v14M5 12h14"/>',
  back: '<path d="M15 6l-6 6 6 6"/>',
  down: '<path d="M6.5 9.5L12 15l5.5-5.5"/>',
  more: '<circle cx="6" cy="12" r="1.4" fill="currentColor" stroke="none"/><circle cx="12" cy="12" r="1.4" fill="currentColor" stroke="none"/><circle cx="18" cy="12" r="1.4" fill="currentColor" stroke="none"/>',
  ul: '<path d="M9 6.5h11M9 12h11M9 17.5h11"/><circle cx="4.8" cy="6.5" r="1.2" fill="currentColor" stroke="none"/><circle cx="4.8" cy="12" r="1.2" fill="currentColor" stroke="none"/><circle cx="4.8" cy="17.5" r="1.2" fill="currentColor" stroke="none"/>',
  ck: '<circle cx="6.5" cy="8.5" r="3"/><path d="M5.4 8.6l.8.8 1.6-1.7M12.5 8.5h7.5"/><circle cx="6.5" cy="16" r="3"/><path d="M12.5 16h7.5"/>',
  x: '<path d="M6 6l12 12M18 6L6 18"/>',
  copy: '<rect x="9" y="9" width="11" height="11" rx="2"/><path d="M5 15H4a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2h9a2 2 0 0 1 2 2v1"/>',
  folder: '<path d="M3.5 7.5a2 2 0 0 1 2-2h4l2 2h7a2 2 0 0 1 2 2v7.5a2 2 0 0 1-2 2h-13a2 2 0 0 1-2-2z"/>',
  edit: '<path d="M4 20h4l10.5-10.5a2.8 2.8 0 0 0-4-4L4 16z"/><path d="M13.5 6.5l4 4"/>',
  share: '<path d="M12 4v11M8 8l4-4 4 4M5 14.5V19a1.5 1.5 0 0 0 1.5 1.5h11A1.5 1.5 0 0 0 19 19v-4.5"/>',
  trash: '<path d="M5 7h14M9 7V4.5h6V7M6.5 7l1 13h9l1-13M10 11v5.5M14 11v5.5"/>',
  check: '<path d="M5.5 12.5l4.2 4.2 8.8-9"/>',
};

let buscaAberta = false;

const ntsIc = (k, cls = '') =>
  `<svg class="nts-svg${cls ? ' ' + cls : ''}" viewBox="0 0 24 24" aria-hidden="true">${IC[k] || ''}</svg>`;

const corGrupo = c => (CORES_VALIDAS.has(c) ? c : 'cyan');

const dotHtml = (c, aria = '') =>
  `<i class="nts-ponto nts-ponto-${corGrupo(c)}"${aria ? ` role="img" aria-label="${esc(aria)}"` : ' aria-hidden="true"'}></i>`;

function notaDataInfo(ts) {
  const d = new Date(ts);
  if (!Number.isFinite(d.getTime())) return null;
  return {
    d,
    iso: `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`,
    hm: `${pad(d.getHours())}:${pad(d.getMinutes())}`,
  };
}

// Mesma semana da Agenda (começa no domingo), para "Esta semana" ter um critério só no app.
function weekStartIso(td) {
  const d = parse(td);
  return addDays(td, -d.getDay());
}

function fmtDataLista(ts, sec, td, wkStart, curYear) {
  const info = notaDataInfo(ts);
  if (!info) return '';
  const { d, iso, hm } = info;
  if (sec === 'hoje') return hm;
  if (sec === 'semana') return SEM_CURTO[d.getDay()];
  if (sec === 'fixadas') {
    if (iso >= td) return 'Hoje';
    if (iso >= wkStart) return SEM_CURTO[d.getDay()];
  }
  const yr = d.getFullYear() !== curYear ? ` ${d.getFullYear()}` : '';
  return `${d.getDate()} ${MES[d.getMonth()].slice(0, 3)}${yr}`;
}

function fmtDataEditor(ts, curYear) {
  const info = notaDataInfo(ts);
  if (!info) return '';
  const { d, hm } = info;
  const yr = d.getFullYear() !== curYear ? ` ${d.getFullYear()}` : '';
  return `${d.getDate()} ${MES[d.getMonth()].slice(0, 3)}${yr}, ${hm}`;
}

function notaPreview(body) {
  return String(body || '').trim().replace(/\s+/g, ' ').slice(0, 160);
}

// Nome do arquivo na barra da nota: maiúsculas, espaços viram hífen, terminado em .TXT.
const nomeArquivoNota = t => (String(t || '').trim().toUpperCase().replace(/\s/g, '-') || 'SEM-TITULO') + '.TXT';

function notaAtual() {
  return ui.note ? S.notes.find(n => n.id === ui.note) || null : null;
}

/* ---------- ações da página Notas (prefixo nts) ---------- */
ACOES.ntsbusca = () => {
  const box = $('.pg-notas .nts-busca');
  const inp = $('#nq');
  const btn = $('.pg-notas [data-act="ntsbusca"]');
  if (!box || !inp) return;
  if (buscaAberta && !ui.q) {
    buscaAberta = false;
    box.classList.remove('is-open');
    if (btn) btn.setAttribute('aria-expanded', 'false');
    if (document.activeElement === inp) inp.blur();
    return;
  }
  buscaAberta = true;
  box.classList.add('is-open');
  if (btn) btn.setAttribute('aria-expanded', 'true');
  inp.focus();
};

ACOES.ntsbuscax = () => {
  const inp = $('#nq');
  const box = $('.pg-notas .nts-busca');
  const btn = $('.pg-notas [data-act="ntsbusca"]');
  ui.q = '';
  buscaAberta = false;
  if (inp) {
    inp.value = '';
    if (document.activeElement === inp) inp.blur();
  }
  if (box) box.classList.remove('is-open');
  if (btn) btn.setAttribute('aria-expanded', 'false');
  renderPart(['#nres']);
};

ACOES.ntspronto = () => {
  const n = notaAtual();
  if (n) save('notes');
  const active = document.activeElement;
  if (active && (active.id === 'ntitle' || active.id === 'nbody')) active.blur();
  if (matchMedia('(max-width:760px)').matches) {
    ui.note = null;
    popSub('note');
    go(render, 'soft');
    return;
  }
  const st = $('#nts-salvo');
  if (st) st.textContent = 'Salvo';
};

ACOES.ntsmais = () => {
  const n = notaAtual();
  if (!n) return;
  const cg = ngOf(n);
  const canShare = typeof navigator !== 'undefined' && typeof navigator.share === 'function';
  const body = `
    <h2>${esc(n.title || 'Opções da nota')}</h2>
    <div class="nts-opt-lista" role="menu">
      <button type="button" class="nts-opt-it" role="menuitem" data-act="ntspin">
        <span class="nts-opt-ic${n.pinned ? ' is-on' : ''}">${ntsIc('pin', 'nts-svg-18')}</span>
        <span class="nts-opt-tx">${n.pinned ? 'Desafixar nota' : 'Fixar no topo'}</span>
      </button>
      <button type="button" class="nts-opt-it" role="menuitem" data-act="ntsmover">
        <span class="nts-opt-ic">${ntsIc('folder', 'nts-svg-18')}</span>
        <span class="nts-opt-tx">Mover de grupo</span>
        <span class="nts-opt-sub">${cg ? `${dotHtml(cg.color)}${esc(cg.name)}` : 'Sem grupo'}</span>
      </button>
      ${cg ? `<button type="button" class="nts-opt-it" role="menuitem" data-act="ngedit" data-id="${esc(cg.id)}">
        <span class="nts-opt-ic">${ntsIc('edit', 'nts-svg-18')}</span>
        <span class="nts-opt-tx">Editar grupo ${esc(cg.name)}</span>
      </button>` : ''}
      <button type="button" class="nts-opt-it" role="menuitem" data-act="ntscopy">
        <span class="nts-opt-ic">${ntsIc('copy', 'nts-svg-18')}</span>
        <span class="nts-opt-tx">Copiar texto</span>
      </button>
      ${canShare ? `<button type="button" class="nts-opt-it" role="menuitem" data-act="ntsshare">
        <span class="nts-opt-ic">${ntsIc('share', 'nts-svg-18')}</span>
        <span class="nts-opt-tx">Compartilhar</span>
      </button>` : ''}
      <button type="button" class="nts-opt-it is-danger" role="menuitem" data-act="ntsdel">
        <span class="nts-opt-ic">${ntsIc('trash', 'nts-svg-18')}</span>
        <span class="nts-opt-tx">Apagar nota</span>
      </button>
    </div>`;
  $('#layer').innerHTML = sheet(body, 'Opções da nota', 'div', '', 'nts-opt-dlg');
};

ACOES.ntspin = () => {
  const n = notaAtual();
  if (!n) return;
  n.pinned = !n.pinned;
  save('notes');
  closeLayer();
  render();
  toast(n.pinned ? 'Fixada no topo' : 'Nota desafixada');
};

ACOES.ntsmover = () => {
  const n = notaAtual();
  if (!n) return;
  const G = ngSorted();
  const curId = n.grp || '';
  const body = `
    <h2>Mover de grupo</h2>
    <div class="nts-opt-lista" role="radiogroup" aria-label="Escolher grupo da nota">
      <button type="button" class="nts-opt-it${!curId ? ' is-sel' : ''}" role="radio" aria-checked="${!curId}" data-act="ntssetgrp" data-id="">
        <span class="nts-opt-ic"><i class="nts-ponto nts-ponto-neutro" aria-hidden="true"></i></span>
        <span class="nts-opt-tx">Sem grupo</span>
        ${!curId ? `<span class="nts-opt-ck">${ntsIc('check', 'nts-svg-16')}</span>` : ''}
      </button>
      ${G.map(g => {
        const sel = curId === g.id;
        return `<button type="button" class="nts-opt-it${sel ? ' is-sel' : ''}" role="radio" aria-checked="${sel}" data-act="ntssetgrp" data-id="${esc(g.id)}">
          <span class="nts-opt-ic">${dotHtml(g.color)}</span>
          <span class="nts-opt-tx">${esc(g.name)}</span>
          ${sel ? `<span class="nts-opt-ck">${ntsIc('check', 'nts-svg-16')}</span>` : ''}
        </button>`;
      }).join('')}
      <button type="button" class="nts-opt-it nts-opt-add" data-act="ntsngnew">
        <span class="nts-opt-ic">${ntsIc('plus', 'nts-svg-18')}</span>
        <span class="nts-opt-tx">Novo grupo</span>
      </button>
    </div>`;
  $('#layer').innerHTML = sheet(body, 'Mover de grupo', 'div', '', 'nts-opt-dlg');
};

ACOES.ntssetgrp = b => {
  const n = notaAtual();
  if (!n) return;
  const gid = b.dataset.id || '';
  const g = gid ? S.ngroups.find(x => x.id === gid) || null : null;
  if (g) n.grp = g.id;
  else delete n.grp;
  if (ui.ng !== 'all') setNG(g ? g.id : 'none');
  save('notes');
  closeLayer();
  render();
  toast(g ? 'Movida para ' + g.name : 'Nota sem grupo');
};

ACOES.ntsngnew = () => {
  const n = notaAtual();
  ngDlg(null, n ? n.id : '');
};

ACOES.ntscopy = () => {
  const n = notaAtual();
  if (!n) return;
  closeLayer();
  const txt = (n.title ? n.title + '\n\n' : '') + (n.body || '');
  if (!navigator.clipboard) return toast('Não foi possível copiar');
  navigator.clipboard.writeText(txt).then(
    () => toast('Nota copiada'),
    () => toast('Não foi possível copiar')
  );
};

ACOES.ntsshare = () => {
  const n = notaAtual();
  if (!n) return;
  closeLayer();
  if (typeof navigator !== 'undefined' && typeof navigator.share === 'function') {
    navigator.share({ title: n.title || 'Nota', text: n.body || '' }).catch(err => {
      if (err && err.name !== 'AbortError') toast('Não foi possível compartilhar');
    });
  }
};

ACOES.ntsdel = () => {
  const n = notaAtual();
  if (!n) return;
  const nid = n.id;
  closeLayer();
  ui.note = null;
  popSub('note');
  remove('notes', nid);
};

ACOES.ntsfmt = b => {
  const ta = $('#nbody');
  if (!ta) return;
  const fmt = b.dataset.fmt;
  const v = ta.value;
  const pos = typeof ta.selectionStart === 'number' ? ta.selectionStart : v.length;
  const lineStart = pos === 0 ? 0 : v.lastIndexOf('\n', pos - 1) + 1;
  const nextNl = v.indexOf('\n', lineStart);
  const lineEnd = nextNl < 0 ? v.length : nextNl;
  const line = v.slice(lineStart, lineEnd);

  let nextLine = line;
  if (fmt === 'h') {
    if (line.startsWith('## ')) nextLine = line.slice(3);
    else nextLine = '## ' + line.replace(/^(?:- \[[ xX]\] |- )/, '');
  } else if (fmt === 'ul') {
    if (/^- (?!\[[ xX]\] )/.test(line)) nextLine = line.slice(2);
    else nextLine = '- ' + line.replace(/^(?:## |- \[[ xX]\] )/, '');
  } else if (fmt === 'ck') {
    if (line.startsWith('- [ ] ')) nextLine = '- [x] ' + line.slice(6);
    else if (/^- \[[xX]\] /.test(line)) nextLine = line.slice(6);
    else nextLine = '- [ ] ' + line.replace(/^(?:## |- )/, '');
  } else {
    return;
  }

  const delta = nextLine.length - line.length;
  ta.value = v.slice(0, lineStart) + nextLine + v.slice(lineEnd);
  const newPos = Math.max(lineStart, pos + delta);
  ta.focus();
  try { ta.setSelectionRange(newPos, newPos); } catch (err) {}
  ta.dispatchEvent(new Event('input', { bubbles: true }));
};

ACOES.ntskbd = () => {
  const active = document.activeElement;
  if (active && typeof active.blur === 'function') active.blur();
};

/* ---------- render da página Notas ---------- */
let ultimaRotaNotas = '';
// Busca vazia não fica aberta quando o dono sai de Notas e volta.
addEventListener('hashchange', () => {
  const r = location.hash.replace('#', '').split('/')[0];
  if (ultimaRotaNotas === 'notas' && r !== 'notas' && !ui.q) buscaAberta = false;
  ultimaRotaNotas = r;
});
// Os botões de formatação não tiram o foco do texto (no Android o teclado fechava e reabria).
document.addEventListener('pointerdown', e => {
  if (e.target.closest && e.target.closest('.pg-notas [data-act=ntsfmt]')) e.preventDefault();
});
// Só visual: o nome do arquivo na barra da nota acompanha o título enquanto o dono digita.
document.addEventListener('input', e => {
  if (e.target && e.target.id === 'ntitle') {
    const arq = document.querySelector('.pg-notas .nts-arq');
    if (arq) arq.textContent = nomeArquivoNota(e.target.value);
  }
});

export function vNotas() {
  ultimaRotaNotas = 'notas';
  descartarNotasVazias();

  const G = ngSorted();
  const hasNone = G.length > 0 && S.notes.some(n => !ngOf(n));
  if ((ui.ng !== 'all' && ui.ng !== 'none' && !S.ngroups.some(g => g.id === ui.ng)) || (ui.ng === 'none' && !hasNone)) {
    ui.ng = 'all';
  }

  const q = norm(ui.q);
  const activeGrp = S.ngroups.find(x => x.id === ui.ng) || null;
  const inGrp = n => ui.ng === 'all' || (ui.ng === 'none' ? !ngOf(n) : n.grp === ui.ng);
  const list = S.notes
    .filter(n => inGrp(n) && (!q || norm((n.title || '') + ' ' + (n.body || '')).includes(q)))
    .sort((a, b) => (b.pinned ? 1 : 0) - (a.pinned ? 1 : 0) || (b.updated || 0) - (a.updated || 0));

  const cur = notaAtual();
  const cg = ngOf(cur);
  const td = today();
  const tdDate = parse(td);
  const curYear = tdDate.getFullYear();
  const wkStart = weekStartIso(td);
  // Chips de grupo (sem contadores numéricos)
  const pill = (id, label, color) => {
    const ativo = ui.ng === id;
    return `<button type="button" class="chip nts-grp-alvo${ativo ? ' on' : ''}" data-act="ng" data-id="${esc(id)}" aria-pressed="${ativo}">${color ? dotHtml(color) : ''}<span>${label}</span></button>`;
  };
  const gruposHtml = `<div class="nts-grupos" role="group" aria-label="Grupos de notas">${pill('all', 'Todas')}${G.map(x => pill(x.id, esc(x.name), x.color)).join('')}${hasNone ? pill('none', 'Sem grupo') : ''}<button type="button" class="chip nts-grp-add" data-act="ngnew" aria-label="Novo grupo">${px('plus', 12)}<span>Grupo</span></button></div>`;

  // Agrupamento em Fixadas, Hoje, Esta semana, Antes
  const secFixadas = [];
  const secHoje = [];
  const secSemana = [];
  const secAntes = [];
  for (const n of list) {
    if (n.pinned) {
      secFixadas.push(n);
      continue;
    }
    const info = notaDataInfo(n.updated);
    if (info && info.iso >= td) secHoje.push(n);
    else if (info && info.iso >= wkStart) secSemana.push(n);
    else secAntes.push(n);
  }

  const renderRow = (n, secKey) => {
    const grp = ngOf(n);
    const prev = notaPreview(n.body);
    const dia = fmtDataLista(n.updated, secKey, td, wkStart, curYear);
    const sel = n.id === ui.note;
    return `<li class="nts-li"><button type="button" class="row nitem nts-row${sel ? ' sel' : ''}" data-act="opennote" data-id="${esc(n.id)}" aria-current="${sel}"><span class="nts-row-top"><span class="ttl nts-row-ttl">${esc(n.title || 'Sem título')}</span><span class="nts-row-dia num">${esc(dia)}</span></span><span class="nts-row-bot"><span class="fl nts-row-prev">${esc(prev || 'Sem texto')}</span>${grp ? dotHtml(grp.color, 'Grupo ' + grp.name) : ''}</span></button></li>`;
  };

  const renderSec = (titulo, key, items, comPin = false) => {
    if (!items.length) return '';
    return `<section class="nts-sec" aria-label="${esc(titulo)}"><h2 class="sec nts-sec-ttl">${comPin ? px('pin', 12) : ''}${esc(titulo)}</h2><ul class="nts-lista">${items.map(n => renderRow(n, key)).join('')}</ul></section>`;
  };

  const grpBar = activeGrp
    ? `<div class="nts-grp-bar"><span class="nts-grp-bar-nm">${dotHtml(activeGrp.color)}<span>${esc(activeGrp.name)}</span></span><button type="button" class="btn nts-grp-edit" data-act="ngedit" data-id="${esc(activeGrp.id)}">Editar grupo</button></div>`
    : '';

  const secoesHtml = list.length
    ? [
        renderSec('Fixadas', 'fixadas', secFixadas, true),
        renderSec('Hoje', 'hoje', secHoje),
        renderSec('Esta semana', 'semana', secSemana),
        renderSec('Antes', 'antes', secAntes),
      ].join('')
    : q
      ? `<div class="hig-empty"><p class="hig-empty-ttl">Nenhuma nota encontrada</p><p class="hig-empty-sub">Tente outro termo ou limpe a busca para ver todas as notas.</p><button type="button" class="btn hig-empty-cta" data-act="ntsbuscax">Limpar busca</button></div>`
      : activeGrp
        ? `<div class="nts-empty-box hig-empty"><p class="hig-empty-ttl">Nenhuma nota em ${esc(activeGrp.name)}</p><p class="hig-empty-sub">Comece uma nota já organizada neste grupo.</p><button type="button" class="btn pri hig-empty-cta" data-act="newnote">${px('plus', 16)}<span>Nota neste grupo</span></button></div>`
        : `<div class="hig-empty"><p class="hig-empty-ttl">Um lugar calmo para suas ideias</p><p class="hig-empty-sub">Anote lembretes, listas ou rascunhos rápidos aqui.</p><button type="button" class="btn pri hig-empty-cta" data-act="newnote">${px('plus', 16)}<span>Nova nota</span></button></div>`;

  // Editor da nota aberta (tela cheia no celular, janela da direita no PC)
  let arquivo = 'NOTA.TXT';
  let editorHtml = '';
  if (cur) {
    arquivo = nomeArquivoNota(cur.title);
    const edData = fmtDataEditor(cur.updated, curYear);
    const grpSel = `<span class="nts-ed-grp-alvo"><span class="nts-ed-grp-pil">${cg ? dotHtml(cg.color) : '<i class="nts-ponto nts-ponto-neutro" aria-hidden="true"></i>'}<span class="nts-ed-grp-nm">${cg ? esc(cg.name) : 'Sem grupo'}</span>${px('left', 12, 'px-baixo')}</span><select id="ngsel" class="nts-ed-grp-sel" aria-label="Grupo da nota"><option value="">Sem grupo</option>${G.map(x => `<option value="${esc(x.id)}"${cur.grp === x.id ? ' selected' : ''}>${esc(x.name)}</option>`).join('')}<option value="__new">+ Novo grupo…</option></select></span>`;

    editorHtml = `
      <div class="bar"><span class="nts-arq">${esc(arquivo)}</span><span class="wb" aria-hidden="true"></span></div>
      <div class="bd nts-ed-bd">
        <i class="grab nts-grab" aria-hidden="true"></i>
        <header class="nts-ed-topo">
          <button type="button" class="btn sq nts-ico-btn" data-act="closenote" aria-label="Voltar para notas">${px('left', 16)}</button>
          ${grpSel}
          <span class="nts-ed-esp" aria-hidden="true"></span>
          <button type="button" class="btn sq${cur.pinned ? ' on' : ''}" data-act="ntspin" aria-label="${cur.pinned ? 'Desafixar nota' : 'Fixar nota'}" aria-pressed="${!!cur.pinned}">${px('pin', 16)}</button>
          <button type="button" class="btn sq" data-act="ntsdel" aria-label="Apagar nota">${px('trash', 16)}</button>
          <button type="button" class="btn sq" data-act="ntsmais" aria-label="Mais opções">${px('dots', 16)}</button>
          <button type="button" class="btn pri" data-act="ntspronto" aria-label="Concluir edição">Pronto</button>
        </header>
        <div class="nts-ed-corpo">
          <div class="nts-ed-meta num"><span>${esc(edData)}${edData ? ' · ' : ''}<span id="nts-salvo">Salvo</span></span></div>
          <input class="title nts-ed-ttl" type="text" id="ntitle" value="${esc(cur.title)}" placeholder="Título" aria-label="Título da nota" autocomplete="off">
          <textarea id="nbody" class="nts-ed-body" placeholder="Escreva aqui..." aria-label="Texto da nota">${esc(cur.body)}</textarea>
        </div>
        <div class="nts-fmt-barra" role="toolbar" aria-label="Formatação do texto">
          <div class="nts-fmt-grupo">
            <button type="button" class="btn sq nts-fmt-btn" data-act="ntsfmt" data-fmt="h" aria-label="Subtítulo" title="Subtítulo">Aa</button>
            <button type="button" class="btn sq nts-fmt-btn" data-act="ntsfmt" data-fmt="ul" aria-label="Lista com marcadores" title="Lista com marcadores">${px('menu', 16)}</button>
            <button type="button" class="btn sq nts-fmt-btn" data-act="ntsfmt" data-fmt="ck" aria-label="Lista de checagem" title="Lista de checagem">${px('check', 16)}</button>
          </div>
          <button type="button" class="btn sq nts-fmt-btn nts-fmt-kbd" data-act="ntskbd" aria-label="Ocultar teclado" title="Ocultar teclado">${px('left', 16, 'px-baixo')}</button>
        </div>
      </div>
      <div class="status nts-ed-status"><span class="sq10" aria-hidden="true"></span><span>Salvo enquanto você digita</span></div>`;
  } else {
    editorHtml = `
      <div class="bar"><span class="nts-arq">${esc(arquivo)}</span><span class="wb" aria-hidden="true"></span></div>
      <div class="bd nts-empty-ed">
        <p class="nts-empty">Escolha uma nota ou comece uma nova.</p>
        <button type="button" class="btn pri nts-empty-cta" data-act="newnote">${px('plus', 16)}<span>Nova nota</span></button>
      </div>`;
  }

  return `<div class="wrap pg-notas">
    <div class="notes${cur ? ' open' : ''}">
      <section class="win nlist nts-col-lista" aria-label="Lista de notas">
        <div class="bar"><h1 class="nts-ttl">NOTAS.DIR</h1><span class="wb" aria-hidden="true"></span></div>
        <div class="bd nts-lista-bd">
          <div class="nts-topo-busca">
            <div class="nts-busca">
              <span class="nts-busca-ic" aria-hidden="true">${px('search', 16)}</span>
              <input type="search" class="fld" id="nq" value="${esc(ui.q)}" placeholder="Buscar nas notas" aria-label="Buscar nas notas" enterkeyhint="search" autocomplete="off">
              <button type="button" class="nts-busca-x" data-act="ntsbuscax" aria-label="Limpar busca">${px('x', 12)}</button>
            </div>
            <button type="button" class="btn pri nts-desk-new" data-act="newnote">${px('plus', 16)}<span>Nova</span></button>
          </div>
          ${gruposHtml}
          <div id="nres" class="part nts-corpo scroll">${grpBar}${secoesHtml}</div>
        </div>
      </section>
      <section class="win editor nts-editor" aria-label="Editor de nota">${editorHtml}</section>
    </div>
    <button type="button" class="nts-fab" data-act="newnote" aria-label="Nova nota">${px('plus', 24)}</button>
  </div>`;
}
