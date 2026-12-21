// Estela · página Agenda (vidro). Telas Dia e Mês com dados reais e folha de opções.
import { $, addDays, esc, fdate, MES, pad, parse, SEM, today, ym } from './base.js';
import { S, ui } from './identidade.js';
import { allEv, connectGoogle, G, gRefresh, gWatch, tools } from './google.js';
import { billDue, billRow, byTime, go, nowHM, taskRow, up1 } from './ajudantes.js';
import { closeLayer, sheet, toast } from './dialogos.js';
import { diasSemana, faltaHM, gradeMes, importantes, porDia } from './agenda-regras.js';
import { ACOES } from './acoes.js';
import { render } from './zzz.js';
import { px } from './k98-icones.js';

const WDS = ['D', 'S', 'T', 'Q', 'Q', 'S', 'S'];

// Ícones em pixel (px) da casca KŌBŌ 98. Cada entrada é [nome, classe extra de giro].
const agSvg = ([nome, giro = ''], cls = 'ag-ic') =>
  px(nome, 16, [cls, giro].filter(Boolean).join(' '));

const IC = {
  mais: ['dots'],
  down: ['left', 'px-baixo'],
  up: ['left', 'px-baixo ag-gira-cima'],
  left: ['left'],
  right: ['left', 'px-dir'],
  plus: ['plus'],
  cal: ['cal'],
  sync: ['sync'],
  lista: ['note'],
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

// Etiqueta da origem do compromisso: GOOGLE ou LOCAL (KŌBŌ 98: .tag).
const agTag = e => `<span class="tag ag-tag">${e.g ? 'GOOGLE' : 'LOCAL'}</span>`;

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

// Uma linha de compromisso da lista "próximos". Com inline=true (PROXIMOS.TXT na tela) mostra a data e nenhum detalhe.
function renderProxRow(e, inline = false) {
  const act = evActAttrs(e);
  const det = [];
  if (!inline && e.ate) {
    const ad = parse(e.ate);
    det.push(ym(e.ate) !== ym(e.date)
      ? `até ${SEM[ad.getDay()].slice(0, 3)}, ${fdate(e.ate)}`
      : `até ${SEM[ad.getDay()].slice(0, 3)}, ${ad.getDate()}`);
  }
  const loc = inline ? '' : evResumo(e);
  if (loc) det.push(loc);
  const detTxt = det.join(' · ');
  const dd = parse(e.date);
  const dt = `${SEM[dd.getDay()].slice(0, 3)} ${dd.getDate()}`;
  const open = act
    ? `<button type="button" class="ag-prox-item${e.pend ? ' pend' : ''}" ${act}>`
    : `<div class="ag-prox-item is-static${e.pend ? ' pend' : ''}">`;
  const close = act ? '</button>' : '</div>';
  return `${open}
      ${inline ? `<span class="ag-prox-dt num">${esc(dt)}</span>` : ''}
      <span class="ag-prox-hora${e.time ? ' num' : ' dia-todo'}">${e.time ? esc(e.time) : 'Dia todo'}</span>
      <span class="ag-prox-info">
        <span class="ag-prox-ttl">${esc(e.title)}</span>
        ${detTxt ? `<span class="ag-prox-loc">${esc(detTxt)}</span>` : ''}
      </span>
      ${agTag(e)}
    ${close}`;
}

function abrirFolhaProximas() {
  const layer = $('#layer');
  if (!layer) return;
  const t = today();
  const tmr = addDays(t, 1);
  const imp = importantes(allEv(), t, 14);
  const grupos = porDia(imp);

  const corpo = grupos.length
    ? grupos.map(g => {
      const gd = parse(g.date);
      const lbl = g.date === tmr
        ? 'Amanhã'
        : `${up1(SEM[gd.getDay()].slice(0, 3))}, ${fdate(g.date)}`;
      return `<section class="ag-prox-dia">
        <h3 class="ag-prox-dia-cab">${esc(lbl)}</h3>
        <div class="ag-prox-lista">${g.items.map(e => renderProxRow(e)).join('')}</div>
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
    return `<div class="ag-g-aviso is-err" role="status"><span class="ag-g-txt" title="${esc(msg)}">${esc(txt)}</span><button type="button" class="ag-g-btn" data-act="gretry">${agSvg(IC.sync, 'ag-ic ag-ic-16')}<span>Atualizar</span></button></div>`;
  }
  if (G.st === 'ask') {
    const msg = G.msg || 'Conecte sua agenda do Google para ver e criar eventos aqui.';
    return `<div class="ag-g-aviso is-ask" role="status"><span class="ag-g-txt">${esc(msg)}</span><button type="button" class="ag-g-btn" data-act="gask">Conectar</button></div>`;
  }
  if (G.st === 'load') {
    return '<div class="ag-g-aviso is-load" role="status" aria-busy="true"><span class="ag-g-txt">Atualizando Google Agenda…</span><span class="hig-skel hig-skel-bar" aria-hidden="true"></span></div>';
  }
  if (G.st === 'ok' && gAt) {
    return `<div class="ag-g-aviso is-ok" role="status"><span class="ag-g-txt num">Google Agenda · atualizado às ${esc(gAt)}</span><button type="button" class="ag-g-btn" data-act="gretry" aria-label="Atualizar Google Agenda">${agSvg(IC.sync, 'ag-ic ag-ic-16')}<span>Atualizar</span></button></div>`;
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
    ${agTag(e)}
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
          ${agTag(e)}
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
    ${agTag(e)}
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
  const onToday = sel === t && (!mesOpen || ym(sel) === m);

  // A janela AGENDA.CAL mostra sempre a grade do mês; na visão de semana, a semana do dia fica marcada.
  const week = diasSemana(sel);
  const cells = gradeMes(y, mo);

  const markDays = new Set();
  for (const e of evAll) if (e && e.date) markDays.add(e.date);
  for (const x of S.tasks) if (x && !x.done && x.due) markDays.add(x.due);
  const seenYm = new Set();
  for (const c of cells) {
    const cm = ym(c);
    if (seenYm.has(cm)) continue;
    seenYm.add(cm);
    for (const b of S.bills) if (!(b.paid && b.paid[cm])) markDays.add(billDue(b, cm));
  }

  // títulos dos compromissos por dia (na grade do computador; no celular só o ponto)
  const porData = new Map();
  for (const e of [...evAll].filter(x => x && x.date).sort(byTime)) {
    if (!porData.has(e.date)) porData.set(e.date, []);
    porData.get(e.date).push(e);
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
  const diaTitulo = `${SEM[selDate.getDay()].slice(0, 3).toUpperCase()}·${pad(dayNum)}·${MES[selDate.getMonth()].slice(0, 3).toUpperCase()}.DIA`;

  const mesBarraHtml = `<div class="ag-mes-barra">
    <div class="ag-mes-nav${mesOpen ? '' : ' is-wk'}">
      <button type="button" class="btn sq ag-seta" data-act="${mesOpen ? 'cal' : 'wk'}" data-n="-1" aria-label="${mesOpen ? 'Mês anterior' : 'Semana anterior'}">${agSvg(IC.left, 'ag-ic ag-ic-16')}</button>
      <button type="button" class="ag-mes-gatilho" data-act="agmes" aria-expanded="${mesOpen ? 'true' : 'false'}" aria-label="${mesOpen ? `Voltar para visão do dia, ${up1(MES[mo - 1])} de ${y}` : `Abrir calendário do mês, ${up1(MES[mo - 1])} de ${y}`}">
        <span class="ag-mes-nome">${up1(MES[mo - 1])} <span class="ag-mes-ano num">${y}</span></span>
        ${agSvg(mesOpen ? IC.up : IC.down, 'ag-ic ag-ic-16 ag-mes-chev')}
      </button>
      <button type="button" class="btn ag-pilula-alvo${onToday ? '' : ' destaque'}" data-act="caltoday" aria-label="${onToday ? 'Ir para hoje' : 'Voltar para hoje'}">Hoje</button>
      <button type="button" class="btn sq ag-seta" data-act="${mesOpen ? 'cal' : 'wk'}" data-n="1" aria-label="${mesOpen ? 'Próximo mês' : 'Próxima semana'}">${agSvg(IC.right, 'ag-ic ag-ic-16')}</button>
    </div>
  </div>`;

  const fabHtml = `<button type="button" class="ag-fab" data-act="fab" aria-label="Novo compromisso">
    ${agSvg(IC.plus, 'ag-ic ag-ic-24')}
  </button>`;

  const pickerHtml = mesOpen && ui.agAnos ? renderPicker(y, m, t) : '';
  const gradeHtml = `<section class="ag-mes-grade-sec" aria-label="Calendário de ${MES[mo - 1]} de ${y}">
    <div class="ag-mes-sem-cab" aria-hidden="true">${WDS.map(w => `<span>${w}</span>`).join('')}</div>
    <div class="ag-mes-grade num">
      ${cells.map(c => {
        const cd = parse(c);
        const fora = ym(c) !== m;
        const hasDot = markDays.has(c);
        const naSemana = !mesOpen && week.includes(c);
        const tits = porData.get(c) || [];
        const titHtml = tits.length
          ? `<span class="ag-cel-tits">${tits.slice(0, 2).map(e => `<span class="ag-cel-tit">${esc(e.title)}</span>`).join('')}${tits.length > 2 ? `<span class="ag-cel-mais">+${tits.length - 2}</span>` : ''}</span>`
          : '';
        return `<button type="button" class="day ag-mes-cel${fora ? ' out fora' : ''}${c === t ? ' today hoje' : ''}${c === sel ? ' sel' : ''}${naSemana ? ' is-sem' : ''}" data-act="sel" data-d="${c}" aria-label="${up1(SEM[cd.getDay()])}, ${fdate(c)}${c === t ? ', hoje' : ''}${c === sel ? ', selecionado' : ''}"${c === sel ? ' aria-current="date"' : ''}>
          <span class="ag-mes-cel-num num">${cd.getDate()}</span>
          ${titHtml}
          <span class="ag-dia-ponto${hasDot ? '' : ' vazio'}" aria-hidden="true"></span>
        </button>`;
      }).join('')}
    </div>
  </section>`;

  const calWin = `<section class="win ag-cal-win" aria-label="Calendário">
    <div class="bar"><span>AGENDA.CAL</span><span class="ag-bar-dir"><button type="button" class="ag-topo-btn" data-act="agdmais" aria-label="Mais opções">${agSvg(IC.mais, 'ag-ic ag-ic-16')}</button><span class="wb" aria-hidden="true"></span></span></div>
    <div class="bd ag-cal-bd">
      ${mesBarraHtml}
      ${pickerHtml}
      ${gradeHtml}
      <div class="ag-cal-rod">
        <span class="ag-leg"><i class="ag-leg-q" aria-hidden="true"></i>hoje</span>
        ${gAvisoHtml}
      </div>
    </div>
  </section>`;

  const diaCabHtml = sel === t
    ? `Hoje · ${wdName}, <span class="num">${dayNum}</span> de ${monName}`
    : `${up1(wdName)}, <span class="num">${dayNum}</span> de ${monName}${yrSuffix}`;

  // lista do dia, visão de semana: dia todo (seção própria), tarefas e contas, linha do tempo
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
  const semanaHtml = `${diaTodoHtml}${extrasHtml}${tlHtml}`;

  // lista do dia, visão de mês: a mesma lista em linhas simples
  const evsMes = [...evAllDay, ...evTimed];
  const mesEvsHtml = evsMes.length
    ? `<ul class="ag-mes-evs">${evsMes.map(renderMesEvItem).join('')}</ul>`
    : '';
  const extrasMesHtml = extrasHtml;
  const vazioMesHtml = !evsMes.length && !tks.length && !bl.length
    ? `<div class="hig-empty"><p class="ag-vazio-txt hig-empty-ttl">${sel === t ? 'Nada marcado para hoje' : 'Dia livre'}</p><button type="button" class="btn sm pri hig-empty-cta" data-act="new" data-mod="events" data-d="${esc(sel)}">${agSvg(IC.plus, 'ag-ic ag-ic-18')}<span>Novo compromisso</span></button></div>`
    : '';
  const mesDiaHtml = `<h2 class="ag-sr ag-mes-dia-cab">${diaCabHtml}</h2>${mesEvsHtml}${extrasMesHtml}${vazioMesHtml}`;

  const temDia = evAllDay.length || evTimed.length || tks.length || bl.length;
  const novoHtml = temDia
    ? `<button type="button" class="btn pri ag-novo" data-act="new" data-mod="events" data-d="${esc(sel)}">${agSvg(IC.plus, 'ag-ic ag-ic-16')}<span>Novo compromisso</span></button>`
    : '';

  const diaWin = `<section class="win daypanel ag-dia-win ${mesOpen ? 'ag-mes-lista-corpo' : 'ag-corpo'}" aria-label="Compromissos de ${wdName}, ${dayNum} de ${monName}">
    <div class="bar"><span>${diaTitulo}</span><span class="wb" aria-hidden="true"></span></div>
    <div class="bd ag-dia-bd">
      ${mesOpen ? mesDiaHtml : `<h2 class="ag-sr">${diaCabHtml}</h2>${semanaHtml}`}
      ${novoHtml}
    </div>
  </section>`;

  const proxLista = importantes(evAll, t, 7);
  const proxHtml = proxLista.length
    ? `<ul class="ag-prox-lista">${proxLista.map(e => `<li>${renderProxRow(e, true)}</li>`).join('')}</ul>`
    : '<p class="ag-vazio-txt">Nenhum compromisso importante nos próximos dias.</p>';
  const proxWin = `<section class="win ag-prox-win" aria-label="Próximos compromissos">
    <div class="bar"><span>PROXIMOS.TXT</span><span class="wb" aria-hidden="true"></span></div>
    <div class="bd ag-prox-bd">${proxHtml}</div>
  </section>`;

  return `<div class="wrap limpo-tela limpo-agenda pg-agenda ag-k" data-visao="${mesOpen ? 'mes' : 'dia'}">
    <h1 class="ag-sr">Agenda</h1>
    <div class="ag-k-grid">
      ${calWin}
      <div class="ag-k-dir">
        ${diaWin}
        ${proxWin}
      </div>
    </div>
    ${fabHtml}
  </div>`;
}
