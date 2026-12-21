// Estela · página Finanças (vidro). Telas Mês e Investimentos, folhas de opções e categorias.
import { MV } from '../api.js';
import { $, brl, daysTo, esc, HIDE, MES, parse, rel, today, TRANSF, ym } from './base.js';
import { ic, S, ui } from './identidade.js';
import { px } from './k98-icones.js';
import { B, bankTotals, nextDue, Pb, pSync, relTime } from './banco.js';
import {
  bankAlertsHtml,
  cardDueItems,
  invListItems,
  invSparkData,
  openCardBillsSheet,
  openInv,
  openPatrimonioSheet,
} from './investimentos.js';
import { billDue, ckBox, go, hasEx, monthTx, pendBills, route, sums, up1 } from './ajudantes.js';
import { closeLayer, importDlg, openForm, popHist, pushHist, sheet } from './dialogos.js';
import { render } from './zzz.js';
import { ACOES } from './acoes.js';

let finView = 'mes';
let finInvPer = '6m';

const finSvg = (body, cls = 'fin-ic') =>
  `<svg class="${cls}" viewBox="0 0 24 24" aria-hidden="true">${body}</svg>`;

const IC_PIZZA = finSvg('<path d="M12 3.5a8.5 8.5 0 1 0 8.5 8.5H12z"/><path d="M15 3.8A8.5 8.5 0 0 1 20.2 9H15z"/>');

const CAT_PATHS = {
  Mercado: '<path d="M5.5 9.5h13l-1.2 9a2 2 0 0 1-2 1.7H8.7a2 2 0 0 1-2-1.7l-1.2-9z"/><path d="M9 9.5V7.5a3 3 0 0 1 6 0v2"/>',
  Restaurantes: '<path d="M5 10h11v4.5a4.5 4.5 0 0 1-4.5 4.5h-2A4.5 4.5 0 0 1 5 14.5V10z"/><path d="M16 11h2a2 2 0 0 1 0 4h-2"/><path d="M8.5 6.5v1.5M12.5 5.5v2.5"/>',
  Transporte: '<rect x="5" y="4.5" width="14" height="13" rx="3"/><path d="M5 11.5h14M8.5 14.5h.01M15.5 14.5h.01M8 17.5l-1.5 2M16 17.5l1.5 2"/>',
  'Saúde': '<path d="M12 5v14M5 12h14"/>',
  Moradia: '<path d="M4.5 10.5L12 4.5l7.5 6V19a1.5 1.5 0 0 1-1.5 1.5H6A1.5 1.5 0 0 1 4.5 19z"/>',
  'Educação': '<path d="M12 6.5c-1.8-1.3-4.3-1.8-7-1.8v11.8c2.7 0 5.2.5 7 1.8 1.8-1.3 4.3-1.8 7-1.8V4.7c-2.7 0-5.2.5-7 1.8z"/><path d="M12 6.5v11.8"/>',
  Lazer: '<circle cx="12" cy="12" r="8"/><path d="M10 9.5l5 2.5-5 2.5z"/>',
  Compras: '<path d="M4 11V6a2 2 0 0 1 2-2h5l8 8-6 6-9-7z"/><circle cx="8.5" cy="8.5" r="1.2" fill="currentColor" stroke="none"/>',
  Assinaturas: '<path d="M19 11a7 7 0 0 0-12.5-4.2L5 8.5M5 13a7 7 0 0 0 12.5 4.2L19 15.5"/><path d="M5 5v3.5h3.5M19 19v-3.5h-3.5"/>',
  Contas: '<path d="M6.5 4h11v16l-2.5-1.6L12 20l-3-1.6L6.5 20z"/><path d="M9.5 9h5M9.5 13h3.5"/>',
  'Salário': '<rect x="3.5" y="6.5" width="17" height="11" rx="2.5"/><circle cx="12" cy="12" r="2.4"/>',
  Freelance: '<path d="M12 6.5c-1.8-1.3-4.3-1.8-7-1.8v11.8c2.7 0 5.2.5 7 1.8 1.8-1.3 4.3-1.8 7-1.8V4.7c-2.7 0-5.2.5-7 1.8z"/><path d="M12 6.5v11.8"/>',
  'Bônus e 13º': '<path d="M12 4.5l2.1 5.4 5.4 2.1-5.4 2.1L12 19.5l-2.1-5.4-5.4-2.1 5.4-2.1z"/>',
  [TRANSF]: '<path d="M7 9h11l-3-3M17 15H6l3 3"/>',
  Outros: '<circle cx="6.5" cy="12" r="1.4" fill="currentColor" stroke="none"/><circle cx="12" cy="12" r="1.4" fill="currentColor" stroke="none"/><circle cx="17.5" cy="12" r="1.4" fill="currentColor" stroke="none"/>',
};

function catIcon(cat) {
  return finSvg(CAT_PATHS[cat] || CAT_PATHS.Outros, 'fin-ic fin-ic-18');
}

function fmtPct1(v) {
  const abs = Math.abs(v).toLocaleString('pt-BR', { minimumFractionDigits: 1, maximumFractionDigits: 1 });
  return `${v < 0 ? '−' : '+'}${abs}%`;
}

function setFinView(next, fromSheet = false) {
  const v = next === 'inv' ? 'inv' : 'mes';
  if (v === finView) {
    if (fromSheet) closeLayer();
    return;
  }
  finView = v;
  if (v === 'inv') {
    if (fromSheet) {
      pushHist({ finView: 'inv' }, true);
      closeLayer(false, true);
    } else if (!(history.state && history.state.finView === 'inv')) {
      pushHist({ finView: 'inv' });
    }
    go(render, 'tab-r');
  } else {
    if (fromSheet) closeLayer();
    if (history.state && history.state.finView === 'inv') {
      popHist('finView', 'inv');
    }
    go(render, 'tab-l');
  }
}

addEventListener('popstate', () => {
  if (route() !== 'financas') return;
  const wantInv = !!(history.state && history.state.finView === 'inv');
  const next = wantInv ? 'inv' : 'mes';
  if (next !== finView) {
    finView = next;
    go(render, next === 'inv' ? 'tab-r' : 'tab-l');
  }
});

addEventListener('hashchange', () => {
  if (route() !== 'financas' && finView !== 'mes') finView = 'mes';
});

function monthCategories(m) {
  const txs = monthTx(m);
  const cat = {};
  txs.filter(x => x.type === 'out' && x.cat !== TRANSF).forEach(x => {
    cat[x.cat || 'Outros'] = (cat[x.cat || 'Outros'] || 0) + (+x.amount || 0);
  });
  return Object.entries(cat).sort((a, b) => b[1] - a[1]);
}

function niceRoundMax(v) {
  if (v <= 0) return 100;
  const p = Math.pow(10, Math.floor(Math.log10(v)));
  const m = v / p;
  const step = m <= 1 ? 1 : m <= 2 ? 2 : m <= 5 ? 5 : 10;
  return step * p;
}

function fmtTickBRL(v) {
  if (v === 0) return 'R$ 0';
  if (v >= 1000) return 'R$ ' + (v / 1000).toLocaleString('pt-BR', { maximumFractionDigits: 1 }) + ' mil';
  return 'R$ ' + Math.round(v).toLocaleString('pt-BR');
}

function finGastosChartHTML(m) {
  const cats = monthCategories(m);
  if (!cats.length) return '';
  if (HIDE) {
    return `<div class="hig-chart hig-chart-oculto" role="region" aria-label="Gráfico de gastos do mês com valores ocultos">
      <p class="hig-chart-concl">Valores ocultos</p>
      <p class="hig-chart-priv">Mostre os valores no botão de olho no topo para ver o gráfico de gastos por categoria.</p>
    </div>`;
  }
  const top = cats.slice(0, 6);
  const tot = cats.reduce((a, [, v]) => a + v, 0);
  const maxVal = niceRoundMax(Math.max(...top.map(([, v]) => v), 1));
  const [leadCat, leadVal] = top[0];
  const leadPct = tot > 0 ? Math.round((leadVal / tot) * 100) : 0;
  const concl = top.length === 1
    ? `Todos os gastos do mês foram em ${leadCat} (${brl(leadVal)}).`
    : `${leadCat} lidera os gastos do mês com ${leadPct}% (${brl(leadVal)}).`;

  const W = 320, H = 172, L = 8, R = 64, T = 16, B = 32;
  const plotW = W - L - R, plotH = H - T - B;
  const ticks = [0, maxVal / 2, maxVal];
  const yOf = v => T + plotH - (v / maxVal) * plotH;
  const n = top.length;
  const slot = plotW / n;
  const bw = Math.min(34, Math.max(16, slot * 0.54));

  const grid = ticks.map(tk => {
    const y = yOf(tk).toFixed(1);
    return `<line class="hig-cg" x1="${L}" x2="${W - R}" y1="${y}" y2="${y}"/>
      <text class="hig-cy num" x="${W - R + 6}" y="${(yOf(tk) + 4).toFixed(1)}">${esc(fmtTickBRL(tk))}</text>`;
  }).join('');

  const bars = top.map(([cat, val], i) => {
    const cx = L + slot * i + slot / 2;
    const x = cx - bw / 2;
    const y = yOf(val);
    const bh = Math.max(2, T + plotH - y);
    const pct = tot > 0 ? Math.round((val / tot) * 100) : 0;
    const shortCat = cat.length > 8 ? cat.slice(0, 7) + '…' : cat;
    return `<g class="hig-bar-g${i === 0 ? ' is-top' : ''}" data-idx="${i}" data-lbl="${esc(cat)}" data-val="${esc(brl(val))}" data-pct="${pct}%">
      <rect class="hig-bar" x="${x.toFixed(1)}" y="${y.toFixed(1)}" width="${bw.toFixed(1)}" height="${bh.toFixed(1)}" rx="6" ry="6"/>
      ${i === 0 ? `<circle class="hig-bar-mark" cx="${cx.toFixed(1)}" cy="${Math.max(8, y - 7).toFixed(1)}" r="3"/>` : ''}
      <text class="hig-cx-lbl" x="${cx.toFixed(1)}" y="${H - 10}" text-anchor="middle">${esc(shortCat)}</text>
    </g>`;
  }).join('');

  const tableRows = top.map(([cat, val], i) => {
    const pct = tot > 0 ? Math.round((val / tot) * 100) : 0;
    return `<tr><td>${esc(cat)}${i === 0 ? ' (maior)' : ''}</td><td class="num">${esc(brl(val))}</td><td class="num">${pct}%</td></tr>`;
  }).join('');

  return `<div class="hig-chart" data-hig-barchart="1">
    <p class="hig-chart-concl">${esc(concl)}</p>
    <div class="hig-chart-readout num" role="status" aria-live="polite">Toque ou arraste nas barras para ler cada categoria</div>
    <svg class="hig-bar-svg" viewBox="0 0 ${W} ${H}" tabindex="0" role="img" aria-label="Gastos por categoria no mês. ${esc(concl)} Use setas esquerda e direita para inspecionar cada barra.">
      ${grid}
      ${bars}
    </svg>
    <details class="hig-chart-tbl-det">
      <summary>Ver valores em tabela</summary>
      <table class="hig-chart-tbl">
        <thead><tr><th>Categoria</th><th>Valor</th><th>Parte</th></tr></thead>
        <tbody>${tableRows}</tbody>
      </table>
    </details>
  </div>`;
}

function bindBarCharts(root = document) {
  root.querySelectorAll('[data-hig-barchart="1"]:not([data-bound="1"])').forEach(box => {
    box.dataset.bound = '1';
    const svg = box.querySelector('svg.hig-bar-svg');
    const out = box.querySelector('.hig-chart-readout');
    const groups = [...box.querySelectorAll('.hig-bar-g')];
    if (!svg || !out || !groups.length) return;
    let cur = -1;
    const show = idx => {
      cur = Math.max(0, Math.min(groups.length - 1, idx));
      groups.forEach((g, i) => g.classList.toggle('is-active', i === cur));
      const g = groups[cur];
      out.textContent = `${g.dataset.lbl}: ${g.dataset.val}${g.dataset.pct ? ' · ' + g.dataset.pct : ''}`;
    };
    const clear = () => {
      cur = -1;
      groups.forEach(g => g.classList.remove('is-active'));
      out.textContent = 'Toque ou arraste nas barras para ler cada categoria';
    };
    const fromX = clientX => {
      const r = svg.getBoundingClientRect();
      if (!r.width) return 0;
      const frac = Math.max(0, Math.min(0.999, (clientX - r.left) / (r.width * 0.78)));
      return Math.floor(frac * groups.length);
    };
    svg.addEventListener('pointerdown', e => show(fromX(e.clientX)));
    svg.addEventListener('pointermove', e => { if (e.buttons || e.pointerType === 'mouse') show(fromX(e.clientX)); });
    svg.addEventListener('pointerleave', e => { if (e.pointerType === 'mouse') clear(); });
    svg.addEventListener('focus', () => show(cur < 0 ? 0 : cur));
    svg.addEventListener('blur', clear);
    svg.addEventListener('keydown', e => {
      if (e.key !== 'ArrowLeft' && e.key !== 'ArrowRight') return;
      e.preventDefault();
      e.stopPropagation();
      const next = cur < 0 ? 0 : (cur + (e.key === 'ArrowRight' ? 1 : -1) + groups.length) % groups.length;
      show(next);
    });
  });
}

function openCatsSheet() {
  const m = ui.fin;
  const [y, mo] = m.split('-').map(Number);
  const cats = monthCategories(m);
  const maxV = Math.max(...cats.map(([, v]) => v), 1);
  const tot = cats.reduce((a, [, v]) => a + v, 0);
  const chartHtml = finGastosChartHTML(m);
  const rows = cats.length
    ? `<ul class="fin-cat-lista">${cats.map(([c, v]) => {
        const pct = HIDE ? 0 : (v / maxV) * 100;
        return `<li class="fin-cat-row">
          <span class="fin-cat-ic" aria-hidden="true">${catIcon(c)}</span>
          <span class="fin-cat-mid">
            <span class="fin-cat-topo">
              <span class="fin-cat-nome">${esc(c)}</span>
              <span class="fin-cat-val num">${brl(v)}</span>
            </span>
            <span class="fin-cat-trilho" aria-hidden="true"><span class="fin-cat-fill" style="--p:${pct.toFixed(1)}%"></span></span>
          </span>
        </li>`;
      }).join('')}</ul>`
    : '<p class="fin-sh-vazio">Nenhuma saída registrada neste mês.</p>';
  const mesRot = `${up1(MES[mo - 1])} de ${y}`;
  const body = `
    <h2 class="fin-sh-ttl">Gastos por categoria</h2>
    <p class="fin-sh-meta">${esc(mesRot)}${cats.length && !HIDE ? ` · total ${brl(tot)}` : ''}</p>
    ${chartHtml}
    ${rows}`;
  $('#layer').innerHTML = sheet(body, 'Gastos por categoria', 'div', '', 'fin-sheet fin-sheet-cats');
  requestAnimationFrame(() => bindBarCharts($('#layer')));
}

function openMaisSheet() {
  const hasBank = !!(MV.me() || {}).bank;
  const hasPat = B.acc.length > 0 || B.inv.length > 0;
  const hasCards = B.acc.some(a => a.tipo === 'cartao');
  const hasCats = monthCategories(ui.fin).length > 0;
  const itens = [
    `<button type="button" class="fin-sh-it" data-act="finconta">${ic('bill')}<span>Nova conta fixa</span></button>`,
    `<button type="button" class="fin-sh-it" data-act="finvisao" data-v="inv" data-sheet="1">${ic('trend')}<span>Investimentos</span></button>`,
    hasCats ? `<button type="button" class="fin-sh-it" data-act="fincats">${IC_PIZZA}<span>Gastos por categoria</span></button>` : '',
    hasPat ? `<button type="button" class="fin-sh-it" data-act="finbanco">${ic('bank')}<span>Patrimônio e contas</span></button>` : '',
    hasCards ? `<button type="button" class="fin-sh-it" data-act="finfaturas">${ic('card')}<span>Faturas do cartão</span></button>` : '',
    `<button type="button" class="fin-sh-it" data-act="finimp">${ic('imp')}<span>Importar extrato</span></button>`,
    hasBank ? `<button type="button" class="fin-sh-it" data-act="finsync"${Pb.st === 'sync' ? ' disabled' : ''}>${ic('sync')}<span>${Pb.st === 'sync' ? 'Sincronizando banco…' : 'Sincronizar banco'}</span></button>` : '',
    `<button type="button" class="fin-sh-it" data-act="menu">${ic('menu')}<span>Menu principal</span></button>`,
  ].filter(Boolean).join('');

  $('#layer').innerHTML = sheet(
    `<h2 class="fin-sh-ttl">Finanças</h2><div class="fin-sh-list" role="group" aria-label="Opções de finanças">${itens}</div>`,
    'Opções de finanças',
    'div',
    '',
    'fin-sheet fin-sheet-mais'
  );
}

function openInvMaisSheet() {
  const hasBank = !!(MV.me() || {}).bank;
  const hasPat = B.acc.length > 0 || B.inv.length > 0;
  const hasCards = B.acc.some(a => a.tipo === 'cartao');
  const itens = [
    B.inv.length ? `<button type="button" class="fin-sh-it" data-act="finprev">${ic('trend')}<span>Previsão da carteira</span></button>` : '',
    hasPat ? `<button type="button" class="fin-sh-it" data-act="finbanco">${ic('bank')}<span>Patrimônio e contas</span></button>` : '',
    hasCards ? `<button type="button" class="fin-sh-it" data-act="finfaturas">${ic('card')}<span>Faturas do cartão</span></button>` : '',
    hasBank ? `<button type="button" class="fin-sh-it" data-act="finsync"${Pb.st === 'sync' ? ' disabled' : ''}>${ic('sync')}<span>${Pb.st === 'sync' ? 'Sincronizando banco…' : 'Sincronizar banco'}</span></button>` : '',
    `<button type="button" class="fin-sh-it" data-act="menu">${ic('menu')}<span>Menu principal</span></button>`,
  ].filter(Boolean).join('');

  $('#layer').innerHTML = sheet(
    `<h2 class="fin-sh-ttl">Investimentos</h2><div class="fin-sh-list" role="group" aria-label="Opções de investimentos">${itens}</div>`,
    'Opções de investimentos',
    'div',
    '',
    'fin-sheet fin-sheet-mais'
  );
}

ACOES.finmais = () => openMaisSheet();
ACOES.fininvmais = () => openInvMaisSheet();
ACOES.finvisao = b => setFinView(b.dataset.v, b.dataset.sheet === '1');
ACOES.fininvper = b => {
  const v = b.dataset.v;
  if (!['1m', '6m', '1a'].includes(v) || v === finInvPer) return;
  finInvPer = v;
  render();
};
ACOES.finconta = () => openForm('bills');
ACOES.finimp = () => importDlg();
ACOES.fincats = () => openCatsSheet();
ACOES.finbanco = () => openPatrimonioSheet();
ACOES.finfaturas = () => openCardBillsSheet();
ACOES.finprev = () => openInv('*');
ACOES.finsync = () => {
  closeLayer();
  pSync(true);
};

function buildSparkSvg(pts, ariaLabel) {
  const W = 350;
  const base = 72;
  if (HIDE || !pts || pts.length < 2) {
    const y = 44;
    return `<svg class="fin-spark-svg is-muted" viewBox="0 0 ${W} 76" preserveAspectRatio="none" role="img" aria-label="${esc(ariaLabel)}">
      <line class="fin-spark-base" x1="0" y1="${base}" x2="${W}" y2="${base}"/>
      <path class="fin-spark-line" d="M 2 ${y} L 344 ${y}"/>
      <circle class="fin-spark-dot" cx="344" cy="${y}" r="3.2"/>
    </svg>`;
  }
  const vs = pts.map(p => p.v);
  const lo = Math.min(...vs);
  const hi = Math.max(...vs);
  const span = hi - lo;
  const x0 = 2;
  const x1 = 344;
  const topY = 10;
  const botY = 62;
  const coords = pts.map((p, i) => {
    const x = x0 + ((x1 - x0) * i) / (pts.length - 1);
    const y = span < 0.01 ? 40 : topY + ((hi - p.v) / span) * (botY - topY);
    return [x, y];
  });
  let d = `M ${coords[0][0].toFixed(1)} ${coords[0][1].toFixed(1)}`;
  for (let i = 1; i < coords.length; i++) {
    const [px, py] = coords[i - 1];
    const [cx, cy] = coords[i];
    const mx = ((px + cx) / 2).toFixed(1);
    const my = ((py + cy) / 2).toFixed(1);
    if (i === 1) {
      d += ` L ${mx} ${my}`;
    } else {
      d += ` Q ${px.toFixed(1)} ${py.toFixed(1)}, ${mx} ${my}`;
    }
  }
  const last = coords[coords.length - 1];
  d += ` L ${last[0].toFixed(1)} ${last[1].toFixed(1)}`;
  const area = `${d} L ${last[0].toFixed(1)} ${base} L ${coords[0][0].toFixed(1)} ${base} Z`;
  return `<svg class="fin-spark-svg" viewBox="0 0 ${W} 76" preserveAspectRatio="none" role="img" aria-label="${esc(ariaLabel)}">
    <defs>
      <linearGradient id="fin-inv-spark-grad" x1="0%" y1="0%" x2="0%" y2="100%">
        <stop offset="0%" class="fin-spark-stop-a"/>
        <stop offset="100%" class="fin-spark-stop-b"/>
      </linearGradient>
    </defs>
    <line class="fin-spark-base" x1="0" y1="${base}" x2="${W}" y2="${base}"/>
    <path class="fin-spark-area" d="${area}"/>
    <path class="fin-spark-line" d="${d}"/>
    <circle class="fin-spark-dot" cx="${last[0].toFixed(1)}" cy="${last[1].toFixed(1)}" r="3.2"/>
  </svg>`;
}

/* ---------- molduras KŌBŌ 98 (janelas, topo) ---------- */
const abasFin = ativa => `<div class="tabbar fin-tabs" role="tablist" aria-label="Visão de Finanças">
    <button type="button" class="tab${ativa === 'mes' ? ' on' : ''}" role="tab" aria-selected="${ativa === 'mes'}" data-act="finvisao" data-v="mes">Mês</button>
    <button type="button" class="tab${ativa === 'inv' ? ' on' : ''}" role="tab" aria-selected="${ativa === 'inv'}" data-act="finvisao" data-v="inv">Investimentos</button>
  </div>`;

const olhoFin = () => {
  const rot = HIDE ? 'Mostrar valores' : 'Ocultar valores';
  return `<button type="button" class="btn sq fin-tb-btn${HIDE ? ' on' : ''}" data-act="hidev" aria-pressed="${HIDE}" aria-label="${rot}" title="${rot}">${ic(HIDE ? 'eyeoff' : 'eye')}</button>`;
};

const topoFin = (ativa, mesHtml, maisAct, maisLbl) => `<header class="fin-topo">
    <h1 class="fin-ttl">Finanças</h1>
    ${abasFin(ativa)}
    ${mesHtml}
    <div class="fin-top-acoes">${olhoFin()}<button type="button" class="btn sq fin-tb-btn" data-act="${maisAct}" aria-label="${maisLbl}" title="${maisLbl}">${px('dots', 16)}</button></div>
  </header>`;

const mesSeletorFin = mesLbl => `<div class="fin-mes-seletor" role="group" aria-label="Mês selecionado">
    <button type="button" class="btn sq" data-act="fin" data-n="-1" aria-label="Mês anterior">${px('left', 16)}</button>
    <span class="dg fin-mes-nome">${esc(mesLbl)}</span>
    <button type="button" class="btn sq" data-act="fin" data-n="1" aria-label="Próximo mês">${px('left', 16, 'px-dir')}</button>
  </div>`;

const winFin = (titulo, corpo, { cls = '', rodape = '' } = {}) => `<section class="win${cls ? ' ' + cls : ''}" aria-label="${esc(titulo)}">
    <div class="bar"><span>${esc(titulo)}</span><span class="wb" aria-hidden="true"></span></div>
    <div class="bd">${corpo}</div>${rodape ? `
    <div class="status">${rodape}</div>` : ''}
  </section>`;

/* ---------- aba Investimentos ---------- */
function renderInvestimentos() {
  const spark = invSparkData(finInvPer);
  const items = invListItems(finInvPer);
  const avisos = bankAlertsHtml();

  let corpo = '';
  if (!items.length) {
    const syncBtn = spark.hasBank
      ? `<button type="button" class="btn pri" data-act="psync"${spark.syncing ? ' disabled' : ''}>${ic('sync')}<span>${spark.syncing ? 'Sincronizando…' : 'Sincronizar banco'}</span></button>`
      : '';
    const accBtn = B.acc.length
      ? `<button type="button" class="btn" data-act="finbanco">${ic('bank')}<span>Ver contas e patrimônio</span></button>`
      : '';
    corpo = `${avisos}
      ${winFin('INVESTIMENTOS.DAT', `<p class="fin-vazio-ttl">Nenhum investimento listado</p>
        <p class="fin-sub">Suas posições e previsões aparecem automaticamente quando o banco ou corretora está sincronizado pela Pluggy.</p>
        ${(syncBtn || accBtn) ? `<div class="fin-acoes">${syncBtn}${accBtn}</div>` : ''}`)}`;
  } else {
    let deltaHtml = '';
    if (HIDE) {
      deltaHtml = `<p class="fin-inv-delta"><span class="money">R$ •••••</span> <span class="fin-sub">${esc(spark.periodLabel)}</span></p>`;
    } else if (spark.deltaVal != null) {
      const neg = spark.deltaVal < 0;
      const sign = neg ? '−' : '+';
      const pctTxt = spark.deltaPct != null ? ` (${fmtPct1(spark.deltaPct)})` : '';
      const sufixo = spark.isProj ? `${spark.periodLabel} · previsão` : spark.periodLabel;
      deltaHtml = `<p class="fin-inv-delta"><span class="money">${sign} ${brl(Math.abs(spark.deltaVal))}${pctTxt}</span> <span class="fin-sub">${esc(sufixo)}</span></p>`;
    }

    const sparkLabel = HIDE
      ? `Evolução da carteira ${spark.periodLabel}`
      : spark.isProj
        ? `Evolução prevista da carteira ${spark.periodLabel}`
        : 'Evolução da carteira';

    const perBtns = [['1m', '1M'], ['6m', '6M'], ['1a', '1A']].map(([k, lb]) => {
      const on = finInvPer === k;
      return `<button type="button" class="chip${on ? ' on' : ''}" role="radio" aria-checked="${on ? 'true' : 'false'}" data-act="fininvper" data-v="${k}">${lb}</button>`;
    }).join('');

    const posRows = items.map(x => {
      const varHtml = x.varPct != null
        ? `<span class="money fin-pos-var">${fmtPct1(x.varPct)}</span>`
        : '';
      return `<li class="fin-pos-li">
        <button type="button" class="row fin-pos-item" data-act="inv" data-id="${esc(x.id)}">
          <span class="fin-pos-info">
            <span class="t1 b5 fin-pos-nome">${esc(x.nome)}</span>
            ${x.subTxt ? `<span class="t1 fin-sub">${esc(x.subTxt)}</span>` : ''}
          </span>
          <span class="fin-pos-nums">
            <span class="money fin-pos-val">${brl(x.valor)}</span>
            ${varHtml}
          </span>
        </button>
      </li>`;
    }).join('');

    const rodape = ['Valores líquidos de IR', spark.updatedTxt].filter(Boolean).join(' · ');

    const carteira = `<div class="fin-hero">
        <span class="fin-rot">Total investido</span>
        <span class="knum money">${brl(spark.tot)}</span>
        ${deltaHtml}
      </div>
      <div class="fin-spark-caixa">
        <button type="button" class="fin-spark-btn" data-act="inv" data-id="*" aria-label="Abrir previsão detalhada da carteira">
          ${buildSparkSvg(spark.pts, sparkLabel)}
        </button>
        <div class="fin-chips" role="radiogroup" aria-label="Período de evolução">${perBtns}</div>
      </div>`;

    corpo = `${avisos}
      <div class="fin-grade">
        ${winFin('PATRIMONIO.DAT · investimentos', carteira, { cls: 'fin-largo', rodape: esc(rodape) })}
        ${winFin('APLICACOES.CSV · posições', `<ul class="fin-pos-lista">${posRows}</ul>`, { cls: 'fin-largo', rodape: 'Toque numa aplicação para ver imposto, liquidez e previsão' })}
      </div>`;
  }

  return `<div class="wrap pg-financas${HIDE ? ' k-olho' : ''}" data-visao="inv">
    ${topoFin('inv', '', 'fininvmais', 'Mais opções de investimentos')}
    ${corpo}
  </div>`;
}

/* ---------- aba Mês ---------- */
export function vFinancas() {
  if (finView === 'inv') return renderInvestimentos();

  const m = ui.fin;
  const [y, mo] = m.split('-').map(Number);
  const s = sums(m);
  const txs = monthTx(m).sort((a, b) => b.date.localeCompare(a.date));
  const pend = pendBills(m);
  const paid = S.bills.filter(b => b.paid?.[m]).sort((a, b) => billDue(a, m).localeCompare(billDue(b, m)));
  const shown = ui.txAll ? txs : txs.slice(0, 8);

  const dueInfo = iso => {
    if (!iso) return { txt: '', late: false, soon: false };
    const dd = parse(iso);
    const dia = `Dia ${dd.getDate()}`;
    const dt = daysTo(iso);
    if (dt < 0) return { txt: `${dia} · atrasada`, late: true, soon: false };
    if (dt === 0) return { txt: `${dia} · hoje`, late: false, soon: true };
    if (dt === 1) return { txt: `${dia} · amanhã`, late: false, soon: true };
    return { txt: dia, late: false, soon: false };
  };

  const aPagar = [
    ...pend.map(b => ({ kind: 'bill', due: billDue(b, m), bill: b })),
    // A fatura do cartão é de hoje: só aparece no mês corrente e quando há o que pagar.
    ...(m === ym(today()) ? cardDueItems().filter(x => +x.card.saldo > 0) : []),
  ].sort((a, b) =>
    (a.due || '9999-99-99').localeCompare(b.due || '9999-99-99')
    || (a.kind === 'bill' ? -1 : 1) - (b.kind === 'bill' ? -1 : 1)
  );

  // dia de vencimento: etiqueta amarela quando vence logo (hoje, amanhã) ou já atrasou
  const diaHtml = dInfo => {
    if (!dInfo.txt) return '';
    return dInfo.late || dInfo.soon
      ? `<span class="tag am">${esc(dInfo.txt)}</span>`
      : `<span class="fin-vencer-dia">${esc(dInfo.txt)}</span>`;
  };

  const aPagarHtml = aPagar.length
    ? `<ul class="fin-lista">${aPagar.map(it => {
        const dInfo = dueInfo(it.due);
        if (it.kind === 'card') {
          return `<li class="row fin-vencer-item fin-vencer-card${dInfo.late ? ' atrasada' : ''}">
            <span class="fin-vencer-sp" aria-hidden="true"></span>
            <button type="button" class="fin-vencer-btn" data-act="finfaturas">
              <span class="fin-vencer-info"><span class="fin-vencer-nome">${esc(it.label)}</span>${diaHtml(dInfo)}</span>
              <span class="money fin-vencer-val">${brl(it.card.saldo)}</span>
            </button>
          </li>`;
        }
        const b = it.bill;
        return `<li class="row fin-vencer-item${dInfo.late ? ' atrasada' : ''}">
          ${ckBox({ act: 'bpay', id: b.id, checked: false, label: `Marcar ${b.name} como paga`, extra: ` data-m="${esc(m)}"` })}
          <button type="button" class="fin-vencer-btn" data-act="edit" data-mod="bills" data-id="${esc(b.id)}">
            <span class="fin-vencer-info"><span class="fin-vencer-nome">${esc(b.name)}</span>${diaHtml(dInfo)}</span>
            <span class="money fin-vencer-val">${brl(b.amount)}</span>
          </button>
        </li>`;
      }).join('')}</ul>`
    : `<p class="fin-vazio">Nenhuma conta a vencer neste mês.</p><button type="button" class="btn fin-acao" data-act="finconta">${px('plus', 16)}<span>Nova conta fixa</span></button>`;

  const pagasHtml = paid.length
    ? `<button type="button" class="fin-pagas-btn" data-act="finpagas" aria-expanded="${ui.finPagas ? 'true' : 'false'}">
        <span>Pagas</span>
        ${ic('down', 'fin-pagas-chev')}
      </button>${ui.finPagas ? `<ul class="fin-lista fin-pagas-lista">${paid.map(b => {
        const dd = parse(billDue(b, m));
        return `<li class="row fin-vencer-item is-done">
          ${ckBox({ act: 'bpay', id: b.id, checked: true, label: `Desmarcar ${b.name} como paga`, extra: ` data-m="${esc(m)}"` })}
          <button type="button" class="fin-vencer-btn" data-act="edit" data-mod="bills" data-id="${esc(b.id)}">
            <span class="fin-vencer-info"><span class="fin-vencer-nome">${esc(b.name)}</span><span class="fin-vencer-dia">Dia ${dd.getDate()} · paga</span></span>
            <span class="money fin-vencer-val">${brl(b.amount)}</span>
          </button>
        </li>`;
      }).join('')}</ul>` : ''}`
    : '';

  const linhasTx = shown.map(x => {
    const tf = x.cat === TRANSF;
    const isIn = !tf && x.type === 'in';
    const vTxt = HIDE ? brl(x.amount) : `${tf ? '↔' : isIn ? '+' : '−'} ${brl(x.amount)}`;
    const cat = x.cat || 'Outros';
    const conta = x.bank || 'manual';
    const dia = `${x.date.slice(8, 10)}/${x.date.slice(5, 7)}`;
    return `<tr>
        <td class="fin-c-data">${dia}</td>
        <td><button type="button" class="fin-tx-item${isIn ? ' entrada' : ''}${tf ? ' transf' : ''}" data-act="edit" data-mod="tx" data-id="${esc(x.id)}">
          <span class="fin-tx-desc">${esc(x.desc)}</span>
          <span class="fin-tx-sub">${esc(cat)} · ${esc(conta)}</span>
        </button></td>
        <td class="fin-c-cat"><span class="tag">${esc(cat)}</span></td>
        <td class="fin-c-conta">${esc(conta)}</td>
        <td class="fin-c-val"><span class="money">${vTxt}</span></td>
      </tr>`;
  }).join('');

  const txHtml = shown.length
    ? `<table class="tbl fin-tbl" aria-label="Lançamentos do mês">
        <thead><tr><th scope="col" class="fin-c-data">Data</th><th scope="col">Descrição</th><th scope="col" class="fin-c-cat">Categoria</th><th scope="col" class="fin-c-conta">Conta</th><th scope="col" class="fin-c-val">Valor</th></tr></thead>
        <tbody>${linhasTx}</tbody>
      </table>`
    : `<p class="fin-vazio">Nenhum lançamento neste mês.</p><button type="button" class="btn pri" data-act="new" data-mod="tx">${px('plus', 16)}<span>Novo lançamento</span></button>`;

  const cats = monthCategories(m);
  const catTot = cats.reduce((a, [, v]) => a + v, 0);
  const maxFlux = Math.max(s.i, s.o, 1);
  const wEnt = HIDE ? 0 : (s.i / maxFlux) * 100;
  const wSai = HIDE ? 0 : (s.o / maxFlux) * 100;
  const catHtml = cats.length
    ? cats.map(([c, v], i) => {
        const pct = catTot > 0 ? Math.round((v / catTot) * 100) : 0;
        return `<div class="fin-cat-row">
          <span class="fin-cat-nome">${esc(c)}</span>
          <div class="pbar fin-cat-barra" role="img" aria-label="${esc(c)}: ${pct}% dos gastos"><div class="fill" style="width:${HIDE ? 0 : pct}%;--d:${200 + i * 60}ms"></div></div>
          <span class="money fin-cat-pct">${pct}%</span>
          <span class="money fin-cat-val">${brl(v)}</span>
        </div>`;
      }).join('')
    : '<p class="fin-vazio">Nenhuma saída registrada neste mês.</p>';

  const resumoCorpo = `<div class="fin-res-topo">
      <div class="fin-saldo">
        <span class="fin-rot">Saldo do mês</span>
        <span class="knum money${!HIDE && s.b < 0 ? ' neg' : ''}">${brl(s.b)}</span>
      </div>
      <div class="fin-fluxo">
        <span class="fin-rot">Entradas <b class="money">${brl(s.i)}</b></span>
        <div class="pbar" role="img" aria-label="Entradas do mês"><div class="fill" style="width:${wEnt.toFixed(1)}%"></div></div>
      </div>
      <div class="fin-fluxo">
        <span class="fin-rot">Saídas <b class="money">${brl(s.o)}</b></span>
        <div class="pbar" role="img" aria-label="Saídas do mês"><div class="fill gy" style="width:${wSai.toFixed(1)}%"></div></div>
      </div>
    </div>
    <div class="sec">Gastos por categoria</div>
    <div class="fin-cats">${catHtml}</div>`;

  const resumoRodape = `<span>Transferências ficam fora dos totais</span>${hasEx() ? '<span class="tag fin-ex">Valores de exemplo</span>' : ''}`;

  // contas com banco ligado: saldo em conta, faturas e sincronizar
  let bancoWin = '';
  if (B.acc.length) {
    const tb = bankTotals();
    const bancoAt = Math.max(0, ...B.con.map(c => Date.parse(c.atualizadoEm) || 0)) || B.at || 0;
    const r = bancoAt ? relTime(bancoAt) : '';
    const info = Pb.st === 'err'
      ? (Pb.msg || 'Não consegui falar com o servidor da Pluggy agora.')
      : B.err
        ? `A última busca no banco falhou: ${B.err}`
        : bancoAt
          ? `Banco atualizado ${/^\d/.test(r) ? 'em ' + r : r}`
          : 'Conecte seu banco pela Pluggy para o saldo entrar sozinho.';
    const linhasBanco = B.acc.map(a => {
      if (a.tipo === 'cartao') {
        const ve = nextDue(a.vencimento);
        const val = a.saldo == null ? '—' : (+a.saldo > 0 ? '− ' : '') + brl(a.saldo);
        return `<li class="row fin-vencer-item">
          <span class="fin-vencer-sp" aria-hidden="true"></span>
          <span class="fin-vencer-info"><span class="fin-vencer-nome">Fatura atual · ${esc(a.nome)}${a.final ? ' · final ' + esc(a.final) : ''}</span><span class="fin-vencer-dia">${ve ? 'vence ' + esc(rel(ve)) : 'cartão'}</span></span>
          <span class="money fin-vencer-val">${val}</span>
        </li>`;
      }
      return `<li class="row fin-vencer-item">
        <span class="fin-vencer-sp" aria-hidden="true"></span>
        <span class="fin-vencer-info"><span class="fin-vencer-nome">${esc(a.nome)}${a.final ? ' · final ' + esc(a.final) : ''}</span><span class="fin-vencer-dia">Saldo em conta</span></span>
        <span class="money fin-vencer-val">${a.saldo != null ? brl(a.saldo) : '—'}</span>
      </li>`;
    }).join('');
    const bancoAcoes = [
      (MV.me() || {}).bank ? `<button type="button" class="btn pri" data-act="psync"${Pb.st === 'sync' ? ' disabled' : ''}>${ic('sync')}<span>${Pb.st === 'sync' ? 'Sincronizando…' : 'Sincronizar'}</span></button>` : '',
      B.acc.some(a => a.tipo === 'cartao') ? '<button type="button" class="btn" data-act="finfaturas">Faturas anteriores</button>' : '',
    ].join('');
    bancoWin = winFin('BANCO.DAT · Open Finance', `<div class="fin-hero">
        <span class="fin-rot">Patrimônio líquido</span>
        <span class="knum money${!HIDE && tb.p < 0 ? ' neg' : ''}">${brl(tb.p)}</span>
      </div>
      <ul class="fin-lista">${linhasBanco}</ul>
      ${bancoAcoes ? `<div class="fin-acoes">${bancoAcoes}</div>` : ''}`, { rodape: `<span>${esc(info)}</span>` });
  }

  const contasWin = winFin('CONTAS.FIX · contas fixas', `<div class="sec">A vencer</div>
      ${aPagarHtml}
      ${pagasHtml}`, {
    cls: B.acc.length ? '' : 'fin-largo',
    rodape: '<span>Marcar como paga cria o lançamento</span>',
  });

  const lancCorpo = `<div class="fin-lanc-topo">
      <button type="button" class="btn" data-act="finimp">${px('import', 16)}<span>Importar extrato</span></button>
    </div>
    ${txHtml}
    ${txs.length > shown.length ? '<div class="fin-lanc-mais"><button type="button" class="btn" data-act="txall">Ver todos</button></div>' : ''}`;

  const mesLbl = `${up1(MES[mo - 1])} ${y}`;

  return `<div class="wrap pg-financas${HIDE ? ' k-olho' : ''}" data-visao="mes">
    ${topoFin('mes', mesSeletorFin(mesLbl), 'finmais', 'Mais opções')}
    ${bankAlertsHtml()}
    <div class="fin-grade">
      ${winFin(`RESUMO.DAT · ${MES[mo - 1]}`, resumoCorpo, { cls: 'fin-largo', rodape: resumoRodape })}
      ${contasWin}
      ${bancoWin}
      ${winFin('LANCAMENTOS.CSV', lancCorpo, { cls: 'fin-largo' })}
    </div>
  </div>`;
}
