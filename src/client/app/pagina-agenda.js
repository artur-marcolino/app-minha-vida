// Estela · página Agenda (vidro). Telas Dia e Mês com dados reais e folha de opções.
import { $, addDays, esc, fdate, MES, pad, parse, SEM, today, ym } from './base.js';
import { S, ui } from './identidade.js';
import { allEv, connectGoogle, G, gRefresh, gWatch, tools } from './google.js';
import { billDue, billRow, byTime, go, nowHM, taskRow, up1 } from './ajudantes.js';
import { closeLayer, sheet, toast } from './dialogos.js';
import { diasSemana, faltaHM, gradeMes, importantes, porDia } from './agenda-regras.js';
import { ACOES } from './acoes.js';
import { render } from './zzz.js';

const WDS = ['D', 'S', 'T', 'Q', 'Q', 'S', 'S'];

const agSvg = (body, cls = 'ag-ic') =>
  `<svg class="${cls}" viewBox="0 0 24 24" aria-hidden="true">${body}</svg>`;

const IC = {
  mais: '<circle cx="6" cy="12" r="1.4" fill="currentColor" stroke="none"/><circle cx="12" cy="12" r="1.4" fill="currentColor" stroke="none"/><circle cx="18" cy="12" r="1.4" fill="currentColor" stroke="none"/>',
  down: '<path d="M6.5 9.5L12 15l5.5-5.5"/>',
  up: '<path d="M6.5 14.5L12 9l5.5 5.5"/>',
  left: '<path d="M14.5 6.5L9 12l5.5 5.5"/>',
  right: '<path d="M9.5 6.5L15 12l-5.5 5.5"/>',
  plus: '<path d="M12 5v14M5 12h14"/>',
  cal: '<rect x="3.5" y="5" width="17" height="15.5" rx="3"/><path d="M8 3v4M16 3v4M3.5 10h17"/>',
  sync: '<path d="M20 11a8 8 0 0 0-14.5-4.5L4 8M4 13a8 8 0 0 0 14.5 4.5L20 16"/><path d="M4 4v4h4M20 20v-4h-4"/>',
  lista: '<path d="M4 7h16M4 12h16M4 17h10"/>',
};

function evActAttrs(e) {
  if (e.pend || e.ok) return '';
  if (e.g) return `data-act="gview" data-id="${esc(e.id)}"`;
  return `data-act="edit" data-mod="events" data-id="${esc(e.id)}"`;
}

function evResumo(e) {
  if (e.pend) return 'Google · salvando…';
  const raw = (e.loc || e.note || '').trim().replace(/\s+/g, ' ');
  return raw ? raw.slice(0, 90) : '';
}

function googleStatusTexto() {
  const at = G.at ? new Date(G.at).toLocaleTimeString('pt-BR', { hour: '2-digit', minute: '2-digit' }) : '';
  if (G.st === 'ok') return at ? `Conectado · ${at}` : 'Conectado';
  if (G.st === 'load') return 'Carregando…';
  if (G.st === 'ask') return 'Não conectado';
  if (G.st === 'stale') return at ? `Sem atualizar desde ${at}` : 'Sem atualizar';
  if (G.st === 'err') return 'Erro ao atualizar';
  return 'Indisponível';
}

function abrirFolhaMais() {
  const layer = $('#layer');
  if (!layer) return;
  const mesOpen = !!ui.agMes;
  const gRow = G.st === 'off' ? '' : `
    <div class="ag-sh-grupo">
      <button type="button" class="ag-sh-linha" data-act="${G.st === 'ask' ? 'gask' : 'agdgsync'}">
        <span class="ag-sh-esq">
          <span class="ag-marca-g" aria-hidden="true">G</span>
          <span class="ag-sh-rotulo">${G.st === 'ask' ? 'Conectar Google Agenda' : 'Atualizar Google Agenda'}</span>
        </span>
        <span class="ag-sh-dir">
          <span class="ag-sh-val">${esc(googleStatusTexto())}</span>
          ${agSvg(IC.right, 'ag-ic ag-ic-14 ag-sh-chev')}
        </span>
      </button>
    </div>`;

  layer.innerHTML = sheet(`
    <h2 class="ag-sh-titulo">Agenda</h2>
    <div class="ag-sh-grupo">
      <button type="button" class="ag-sh-linha" data-act="agdtogmes">
        <span class="ag-sh-esq">
          <span class="ag-sh-ic">${agSvg(IC.cal, 'ag-ic ag-ic-18')}</span>
          <span class="ag-sh-rotulo">${mesOpen ? 'Ver semana e dia' : 'Ver calendário do mês'}</span>
        </span>
        <span class="ag-sh-dir">${agSvg(IC.right, 'ag-ic ag-ic-14 ag-sh-chev')}</span>
      </button>
      <button type="button" class="ag-sh-linha" data-act="agdmesano">
        <span class="ag-sh-esq">
          <span class="ag-sh-ic">${agSvg(IC.cal, 'ag-ic ag-ic-18')}</span>
          <span class="ag-sh-rotulo">Escolher mês e ano</span>
        </span>
        <span class="ag-sh-dir">${agSvg(IC.right, 'ag-ic ag-ic-14 ag-sh-chev')}</span>
      </button>
      <button type="button" class="ag-sh-linha" data-act="agdprox">
        <span class="ag-sh-esq">
          <span class="ag-sh-ic">${agSvg(IC.lista, 'ag-ic ag-ic-18')}</span>
          <span class="ag-sh-rotulo">Próximas duas semanas</span>
        </span>
        <span class="ag-sh-dir">${agSvg(IC.right, 'ag-ic ag-ic-14 ag-sh-chev')}</span>
      </button>
    </div>
    ${gRow}
  `, 'Opções da agenda', 'div', '', 'ag-sheet ag-sheet-mais');
}

function abrirFolhaProximas() {
  const layer = $('#layer');
  if (!layer) return;
  const t = today();
  const tmr = addDays(t, 1);
  const imp = importantes(allEv(), t, 14);
  const grupos = porDia(imp);

  const rowHtml = e => {
    const act = evActAttrs(e);
    const det = [];
    if (e.ate) {
      const ad = parse(e.ate);
      det.push(ym(e.ate) !== ym(e.date)
        ? `até ${SEM[ad.getDay()].slice(0, 3)}, ${fdate(e.ate)}`
        : `até ${SEM[ad.getDay()].slice(0, 3)}, ${ad.getDate()}`);
    }
    const loc = evResumo(e);
    if (loc) det.push(loc);
    const detTxt = det.join(' · ');
    const open = act
      ? `<button type="button" class="ag-prox-item${e.pend ? ' pend' : ''}" ${act}>`
      : `<div class="ag-prox-item is-static${e.pend ? ' pend' : ''}">`;
    const close = act ? '</button>' : '</div>';
    return `${open}
      <span class="ag-prox-hora${e.time ? ' num' : ' dia-todo'}">${e.time ? esc(e.time) : 'Dia todo'}</span>
      <span class="ag-prox-info">
        <span class="ag-prox-ttl">${esc(e.title)}</span>
        ${detTxt ? `<span class="ag-prox-loc">${esc(detTxt)}</span>` : ''}
      </span>
      ${e.g ? '<span class="ag-marca-g" role="img" aria-label="Google Agenda">G</span>' : ''}
    ${close}`;
  };

  const corpo = grupos.length
    ? grupos.map(g => {
      const gd = parse(g.date);
      const lbl = g.date === tmr
        ? 'Amanhã'
        : `${up1(SEM[gd.getDay()].slice(0, 3))}, ${fdate(g.date)}`;
      return `<section class="ag-prox-dia">
        <h3 class="ag-prox-dia-cab">${esc(lbl)}</h3>
        <div class="ag-prox-lista">${g.items.map(rowHtml).join('')}</div>
      </section>`;
    }).join('')
    : '<p class="ag-vazio-txt">Nenhum compromisso importante nas próximas duas semanas.</p>';

  layer.innerHTML = sheet(`
    <h2 class="ag-sh-titulo">Próximas duas semanas</h2>
    <div class="ag-prox-corpo">${corpo}</div>
    <p class="ag-prox-nota">Rotina (o que se repete) fica só na semana e no dia.</p>
  `, 'Próximas duas semanas', 'div', '', 'ag-sheet ag-sheet-prox');
}

ACOES.agdmais = () => abrirFolhaMais();

ACOES.agdtogmes = () => {
  ui.agMes = !ui.agMes;
  ui.agAnos = false;
  if (ui.agMes) ui.cal = ym(ui.sel || today());
  closeLayer();
  go(render, 'day');
};

ACOES.agdmesano = () => {
  ui.agMes = true;
  ui.agAnos = true;
  if (!ui.cal) ui.cal = ym(ui.sel || today());
  closeLayer();
  render();
};

ACOES.agdcalanos = () => {
  ui.agAnos = false;
  render();
};

ACOES.agdprox = () => abrirFolhaProximas();

ACOES.agdgsync = () => {
  closeLayer();
  if (tools) {
    gRefresh();
    toast('Atualizando Google Agenda…', null, null, { clearOnNav: true, ms: 2600 });
  } else {
    connectGoogle();
  }
};

function renderGoogleLinha() {
  const gAt = G.at ? new Date(G.at).toLocaleTimeString('pt-BR', { hour: '2-digit', minute: '2-digit' }) : '';
  if (G.st === 'err' || G.st === 'stale') {
    const msg = G.msg || 'Não consegui atualizar o Google Agenda agora. Verifique sua conexão e tente novamente.';
    const txt = G.st === 'stale' && gAt
      ? `Google Agenda sem atualizar desde ${gAt}.`
      : 'Não foi possível atualizar o Google Agenda. Tente novamente.';
    return `<div class="ag-g-aviso is-err" role="status"><span class="ag-g-txt" title="${esc(msg)}">${esc(txt)}</span><button type="button" class="ag-g-btn" data-act="gretry">Atualizar</button></div>`;
  }
  if (G.st === 'ask') {
    const msg = G.msg || 'Conecte sua agenda do Google para ver e criar eventos aqui.';
    return `<div class="ag-g-aviso is-ask" role="status"><span class="ag-g-txt">${esc(msg)}</span><button type="button" class="ag-g-btn" data-act="gask">Conectar</button></div>`;
  }
  if (G.st === 'load') {
    return '<div class="ag-g-aviso is-load" role="status" aria-busy="true"><span class="ag-g-txt">Atualizando Google Agenda…</span><span class="hig-skel hig-skel-bar" aria-hidden="true"></span></div>';
  }
  if (G.st === 'ok' && gAt) {
    return `<div class="ag-g-aviso is-ok" role="status"><span class="ag-g-txt num">Atualizado às ${esc(gAt)}</span><button type="button" class="ag-g-btn" data-act="gretry" aria-label="Atualizar Google Agenda">Atualizar</button></div>`;
  }
  return '';
}

function renderPicker(y, m, t) {
  return `<section class="ag-picker" aria-label="Escolher mês e ano">
    <div class="ag-pk-ano">
      <button type="button" class="ag-pk-seta" data-act="calano" data-n="-1" aria-label="Ano anterior">${agSvg(IC.left, 'ag-ic ag-ic-18')}</button>
      <span class="ag-pk-y num">${y}</span>
      <button type="button" class="ag-pk-seta" data-act="calano" data-n="1" aria-label="Próximo ano">${agSvg(IC.right, 'ag-ic ag-ic-18')}</button>
    </div>
    <div class="ag-pk-meses">${MES.map((nm, i) => {
      const mm = `${y}-${pad(i + 1)}`;
      const isCur = mm === m;
      const isNowM = mm === ym(t);
      return `<button type="button" class="ag-pk-m${isCur ? ' is-cur' : ''}${isNowM ? ' is-now' : ''}" data-act="calmes" data-m="${mm}" aria-label="${up1(nm)} de ${y}"${isCur ? ' aria-current="true"' : ''}>${up1(nm.slice(0, 3))}</button>`;
    }).join('')}</div>
    <button type="button" class="ag-pk-fechar" data-act="agdcalanos">Fechar</button>
  </section>`;
}

function renderDiaTodoItem(e) {
  const act = evActAttrs(e);
  const open = act
    ? `<button type="button" class="ag-diatodo-btn${e.pend ? ' pend' : ''}" ${act}>`
    : `<div class="ag-diatodo-btn is-static${e.pend ? ' pend' : ''}">`;
  const close = act ? '</button>' : '</div>';
  return `<li class="ag-diatodo-item">${open}
    <span class="ag-diatodo-traco" aria-hidden="true"></span>
    <span class="ag-diatodo-ttl">${esc(e.title)}</span>
    ${e.pend ? '<span class="ag-pend-txt">salvando…</span>' : ''}
    ${e.g ? '<span class="ag-marca-g" role="img" aria-label="Google Agenda">G</span>' : ''}
  ${close}</li>`;
}

function renderTimeline(evTimed, sel, t) {
  const now = nowHM();
  const isToday = sel === t;
  const emCurso = e => !!(e.time && e.end && e.time <= now && now < e.end);
  const nx = isToday ? evTimed.find(e => e.time && (e.time >= now || emCurso(e))) : null;
  const agoraLi = `<li class="ag-tl-agora" aria-label="Agora, ${now}">
    <span class="ag-tl-agora-hora num">${now}</span>
    <span class="ag-tl-agora-ponto-wrap" aria-hidden="true"><span class="ag-tl-agora-ponto"></span></span>
    <span class="ag-tl-agora-linha" aria-hidden="true"></span>
  </li>`;

  const renderItem = e => {
    const isPast = sel < t || (isToday && e.time < now && !emCurso(e));
    const isNext = e === nx;
    const emTxt = isNext ? (emCurso(e) ? 'agora' : faltaHM(e.time, now)) : '';
    const locTxt = evResumo(e);
    const act = evActAttrs(e);
    const open = act
      ? `<button type="button" class="ag-tl-btn" ${act}>`
      : '<div class="ag-tl-btn is-static">';
    const close = act ? '</button>' : '</div>';
    return `<li class="ag-tl-item${isPast ? ' passado' : ''}${isNext ? ' proximo' : ''}${e.pend ? ' pend' : ''}">${open}
      <span class="ag-tl-hora num">${esc(e.time)}</span>
      <span class="ag-tl-trilho" aria-hidden="true"><span class="ag-tl-no"></span></span>
      <span class="ag-tl-cont">
        <span class="ag-tl-cab">
          <span class="ag-tl-ttl">${esc(e.title)}</span>
          ${emTxt ? `<span class="ag-tl-em num">${esc(emTxt)}</span>` : ''}
          ${e.g ? '<span class="ag-marca-g" role="img" aria-label="Google Agenda">G</span>' : ''}
        </span>
        ${locTxt ? `<span class="ag-tl-local">${esc(locTxt)}</span>` : ''}
      </span>
    ${close}</li>`;
  };

  const rows = [];
  let placed = false;
  for (const e of evTimed) {
    if (isToday && !placed && e.time >= now) {
      rows.push(agoraLi);
      placed = true;
    }
    rows.push(renderItem(e));
  }
  if (isToday && !placed) rows.push(agoraLi);

  return `<section class="ag-tl-secao" aria-label="Linha do tempo do dia">
    <ol class="ag-tl-lista">${rows.join('')}</ol>
  </section>`;
}

function renderMesEvItem(e) {
  const act = evActAttrs(e);
  const locTxt = evResumo(e);
  const open = act
    ? `<button type="button" class="ag-mes-ev-btn${e.pend ? ' pend' : ''}" ${act}>`
    : `<div class="ag-mes-ev-btn is-static${e.pend ? ' pend' : ''}">`;
  const close = act ? '</button>' : '</div>';
  return `<li class="ag-mes-ev-item">${open}
    <span class="ag-mes-ev-hora${e.time ? ' num' : ' dia-todo'}">${e.time ? esc(e.time) : 'Dia todo'}</span>
    <span class="ag-mes-ev-info">
      <span class="ag-mes-ev-ttl">${esc(e.title)}</span>
      ${locTxt ? `<span class="ag-mes-ev-loc">${esc(locTxt)}</span>` : ''}
    </span>
    ${e.g ? '<span class="ag-marca-g" role="img" aria-label="Google Agenda">G</span>' : ''}
  ${close}</li>`;
}

function renderSemHoraExtras(tks, bl, sel, t) {
  if (!tks.length && !bl.length) return '';
  const rotulo = tks.length && bl.length ? 'Tarefas e contas' : tks.length ? 'Tarefas' : 'Contas';
  return `<section class="ag-semhora-sec" aria-label="${rotulo}">
    <h2 class="ag-sec-rotulo">${rotulo}</h2>
    <div class="ag-semhora-lista">
      ${tks.map(x => taskRow(x, { hideToday: sel === t })).join('')}
      ${bl.map(b => billRow(b, ym(sel))).join('')}
    </div>
  </section>`;
}

export function vAgenda() {
  const t = today();
  const sel = ui.sel || t;
  const m = ui.cal || ym(sel);
  const [y, mo] = m.split('-').map(Number);
  const mesOpen = !!ui.agMes;
  gWatch();

  const evAll = allEv();
  const selDate = parse(sel);
  const [hy, hmo] = mesOpen ? [y, mo] : [selDate.getFullYear(), selDate.getMonth() + 1];
  const onToday = sel === t && (!mesOpen || ym(sel) === m);

  const week = diasSemana(sel);
  const cells = mesOpen ? gradeMes(y, mo) : [];
  const visDays = mesOpen ? cells : week;

  const markDays = new Set();
  for (const e of evAll) if (e && e.date) markDays.add(e.date);
  for (const x of S.tasks) if (x && !x.done && x.due) markDays.add(x.due);
  const seenYm = new Set();
  for (const c of visDays) {
    const cm = ym(c);
    if (seenYm.has(cm)) continue;
    seenYm.add(cm);
    for (const b of S.bills) if (!(b.paid && b.paid[cm])) markDays.add(billDue(b, cm));
  }

  const evs = evAll.filter(e => e.date === sel).sort(byTime);
  const evAllDay = evs.filter(e => !e.time);
  const evTimed = evs.filter(e => e.time);
  const tks = S.tasks.filter(x => x.due === sel);
  const bl = S.bills.filter(b => billDue(b, ym(sel)) === sel);

  const wdName = SEM[selDate.getDay()];
  const dayNum = selDate.getDate();
  const monName = MES[selDate.getMonth()];
  const yrSuffix = selDate.getFullYear() !== parse(t).getFullYear() ? ` de ${selDate.getFullYear()}` : '';
  const gAvisoHtml = renderGoogleLinha();

  const topoHtml = `<header class="ag-topo">
    <h1 class="ag-topo-titulo">Agenda</h1>
    <div class="ag-topo-acoes">
      <button type="button" class="ag-pilula-alvo" data-act="caltoday" aria-label="${onToday ? 'Ir para hoje' : 'Voltar para hoje'}">
        <span class="ag-pilula${onToday ? '' : ' destaque-gelo'}">Hoje</span>
      </button>
      <button type="button" class="ag-topo-btn" data-act="agdmais" aria-label="Mais opções">
        ${agSvg(IC.mais)}
      </button>
    </div>
  </header>`;

  const mesBarraHtml = `<div class="ag-mes-barra">
    <button type="button" class="ag-mes-gatilho" data-act="agmes" aria-expanded="${mesOpen ? 'true' : 'false'}" aria-label="${mesOpen ? `Voltar para visão do dia, ${up1(MES[hmo - 1])} de ${hy}` : `Abrir calendário do mês, ${up1(MES[hmo - 1])} de ${hy}`}">
      <span class="ag-mes-nome">${up1(MES[hmo - 1])} <span class="ag-mes-ano num">${hy}</span></span>
      ${agSvg(mesOpen ? IC.up : IC.down, 'ag-ic ag-ic-16 ag-mes-chev')}
    </button>
    <div class="ag-mes-nav${mesOpen ? '' : ' is-wk'}">
      <button type="button" class="ag-seta" data-act="${mesOpen ? 'cal' : 'wk'}" data-n="-1" aria-label="${mesOpen ? 'Mês anterior' : 'Semana anterior'}">${agSvg(IC.left, 'ag-ic ag-ic-18')}</button>
      <button type="button" class="ag-seta" data-act="${mesOpen ? 'cal' : 'wk'}" data-n="1" aria-label="${mesOpen ? 'Próximo mês' : 'Próxima semana'}">${agSvg(IC.right, 'ag-ic ag-ic-18')}</button>
    </div>
  </div>`;

  const fabHtml = `<button type="button" class="ag-fab" data-act="fab" aria-label="Novo compromisso">
    ${agSvg(IC.plus, 'ag-ic ag-ic-24')}
  </button>`;

  if (!mesOpen) {
    const wsNum = parse(week[0]).getDate();
    const weNum = parse(week[6]).getDate();
    const semanaHtml = `<nav class="ag-wk ag-semana-faixa" aria-label="Semana de ${wsNum} a ${weNum} de ${MES[hmo - 1]}">
      ${week.map((c, i) => {
        const cd = parse(c);
        const hasDot = markDays.has(c);
        return `<button type="button" class="day ag-sem-dia${c === t ? ' today hoje' : ''}${c === sel ? ' sel' : ''}" data-act="sel" data-d="${c}" aria-label="${up1(SEM[i])}, ${fdate(c)}${c === t ? ', hoje' : ''}"${c === sel ? ' aria-current="date"' : ''}>
          <span class="ag-sem-letra">${WDS[i]}</span>
          <span class="ag-sem-num num">${cd.getDate()}</span>
          <span class="ag-dia-ponto${hasDot ? '' : ' vazio'}" aria-hidden="true"></span>
        </button>`;
      }).join('')}
    </nav>`;

    const diaTodoHtml = evAllDay.length
      ? `<section class="ag-diatodo-sec" aria-label="Dia todo">
          <h2 class="ag-sec-rotulo">Dia todo</h2>
          <ul class="ag-diatodo-lista">${evAllDay.map(renderDiaTodoItem).join('')}</ul>
        </section>`
      : '';

    const extrasHtml = renderSemHoraExtras(tks, bl, sel, t);
    const hasSemHora = evAllDay.length > 0 || tks.length > 0 || bl.length > 0;
    const tlHtml = evTimed.length
      ? renderTimeline(evTimed, sel, t)
      : hasSemHora
        ? (sel === t ? '<p class="ag-vazio-sub">Sem compromissos com horário hoje.</p>' : '')
        : `<div class="ag-vazio hig-empty">
            <p class="ag-vazio-txt hig-empty-ttl">${sel === t ? 'Nada marcado para hoje' : 'Dia livre'}</p>
            <p class="hig-empty-sub">Adicione um compromisso para este dia quando precisar.</p>
            <button type="button" class="btn pri hig-empty-cta" data-act="new" data-mod="events" data-d="${esc(sel)}">${agSvg(IC.plus, 'ag-ic ag-ic-18')}<span>Novo compromisso</span></button>
          </div>`;

    return `<div class="wrap limpo-tela limpo-agenda pg-agenda" data-visao="dia">
      ${topoHtml}
      ${mesBarraHtml}
      ${semanaHtml}
      ${gAvisoHtml}
      <div class="daypanel ag-corpo" aria-label="Compromissos de ${wdName}, ${dayNum} de ${monName}">
        ${diaTodoHtml}
        ${extrasHtml}
        ${tlHtml}
      </div>
      ${fabHtml}
    </div>`;
  }

  const pickerHtml = ui.agAnos ? renderPicker(y, m, t) : '';
  const gradeHtml = `<section class="ag-mes-grade-sec" aria-label="Calendário de ${MES[mo - 1]} de ${y}">
    <div class="ag-mes-sem-cab" aria-hidden="true">${WDS.map(w => `<span>${w}</span>`).join('')}</div>
    <div class="ag-mes-grade num">
      ${cells.map(c => {
        const cd = parse(c);
        const fora = ym(c) !== m;
        const hasDot = markDays.has(c);
        return `<button type="button" class="day ag-mes-cel${fora ? ' out fora' : ''}${c === t ? ' today hoje' : ''}${c === sel ? ' sel' : ''}" data-act="sel" data-d="${c}" aria-label="${up1(SEM[cd.getDay()])}, ${fdate(c)}${c === t ? ', hoje' : ''}${c === sel ? ', selecionado' : ''}"${c === sel ? ' aria-current="date"' : ''}>
          <span class="ag-mes-cel-num num">${cd.getDate()}</span>
          <span class="ag-dia-ponto${hasDot ? '' : ' vazio'}" aria-hidden="true"></span>
        </button>`;
      }).join('')}
    </div>
  </section>`;

  const diaCabHtml = sel === t
    ? `Hoje · ${wdName}, <span class="num">${dayNum}</span> de ${monName}`
    : `${up1(wdName)}, <span class="num">${dayNum}</span> de ${monName}${yrSuffix}`;

  const evsMes = [...evAllDay, ...evTimed];
  const mesEvsHtml = evsMes.length
    ? `<ul class="ag-mes-evs">${evsMes.map(renderMesEvItem).join('')}</ul>`
    : '';
  const extrasMesHtml = renderSemHoraExtras(tks, bl, sel, t);
  const vazioMesHtml = !evsMes.length && !tks.length && !bl.length
    ? `<div class="hig-empty"><p class="ag-vazio-txt hig-empty-ttl">${sel === t ? 'Nada marcado para hoje' : 'Dia livre'}</p><button type="button" class="btn sm pri hig-empty-cta" data-act="new" data-mod="events" data-d="${esc(sel)}">${agSvg(IC.plus, 'ag-ic ag-ic-18')}<span>Novo compromisso</span></button></div>`
    : '';

  return `<div class="wrap limpo-tela limpo-agenda pg-agenda" data-visao="mes">
    ${topoHtml}
    <div class="ag-mes-layout">
      <div class="ag-mes-col">
        ${mesBarraHtml}
        ${pickerHtml}
        ${gradeHtml}
        ${gAvisoHtml}
      </div>
      <div class="daypanel ag-mes-lista-corpo" aria-label="Compromissos de ${wdName}, ${dayNum} de ${monName}">
        <h2 class="ag-mes-dia-cab">${diaCabHtml}</h2>
        ${mesEvsHtml}
        ${extrasMesHtml}
        ${vazioMesHtml}
      </div>
    </div>
    ${fabHtml}
  </div>`;
}
