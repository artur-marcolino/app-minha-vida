// Minha Vida · estudos-pagina (Vidro 2).
import { $, addDays, esc, pl } from './base.js';
import { ic, S, ui } from './identidade.js';
import { lineChart, lk } from './investimentos.js';
import { go, route } from './ajudantes.js';
import { V } from './telas.js';
import { heatTip, hpc, hxl } from './habitos.js';
import { dstart, sday } from './estudos-fsrs.js';
import { allIds, bindTips, sCnt, sDone, sSec } from './estudos-fila.js';
import { SRET, sStats } from './estudos-estatisticas.js';
import { openDeckMenu, sBrowse, sDeckView } from './estudos-baralho.js';
import { SQ } from './estudos-sessao.js';
import { closeLayer, isLayerOpen, popHist, pushHist, sheet } from './dialogos.js';
import { render, renderPart } from './zzz.js';
import { ACOES } from './acoes.js';

const IC_MORE = '<svg class="est-svg" viewBox="0 0 24 24" aria-hidden="true"><circle cx="6" cy="12" r="1.4" fill="currentColor" stroke="none"/><circle cx="12" cy="12" r="1.4" fill="currentColor" stroke="none"/><circle cx="18" cy="12" r="1.4" fill="currentColor" stroke="none"/></svg>';
const IC_PLUS = '<svg class="est-svg est-svg-18" viewBox="0 0 24 24" aria-hidden="true"><path d="M12 5v14M5 12h14"/></svg>';
const IC_BACK = '<svg class="est-svg" viewBox="0 0 24 24" aria-hidden="true"><path d="M15 6l-6 6 6 6"/></svg>';

/* ---------- gráficos da sub-tela de estatísticas ---------- */
export function drawStudy() {
  bindTips($('#main'));
  const sc = $('.heatsc');
  if (sc) sc.scrollLeft = sc.scrollWidth;
  heatTip();
  const c = $('#sret');
  if (c && SRET) {
    const mn = Math.min(SRET.goal, ...SRET.pts.map(p => p.v));
    const lo = Math.max(0, Math.floor((mn - .05) * 10) / 10);
    lineChart(c, SRET.pts, {
      label: 'Acertos nas revisões ao longo do tempo',
      get: p => p.v,
      fmt: hpc,
      tick: hpc,
      lo,
      hi: 1,
      step: 1 - lo > .5 ? .2 : .1,
      xl: hxl,
      ref: { v: SRET.goal, label: 'meta ' + hpc(SRET.goal), start: 1 },
      tip: p => `<b>${lk}${hpc(p.v)} de acertos</b><span>${esc(p.l)}</span><span>lembrou de ${p.ok} em ${p.n} ${pl(p.n, 'revisão', 'revisões')}</span>`
    });
  }
}

export function sToday() {
  const q = sCnt(allIds()), done = sDone();
  if (!S.cards.length) return `<div class="stoday ok"><span>Seus baralhos ainda não têm cartões.</span></div><button type="button" class="btn sm mt-2" data-act="scard">${ic('plus')}Adicionar cartões</button>`;
  if (!q.tot) {
    const day = sday(), a = dstart(addDays(day, 1)), b = dstart(addDays(day, 2));
    let tm = 0;
    for (const n of S.cards) for (const c of n.c || []) if (!c.susp && c.st === 2 && c.due >= a && c.due < b) tm++;
    return `<div class="stoday ok"><span>${done ? `${done} ${pl(done, 'cartão revisado', 'cartões revisados')} hoje. Tudo em dia.` : 'Nada para revisar agora.'}${tm ? ` Amanhã: ${tm} ${pl(tm, 'cartão', 'cartões')}.` : ''}</span></div>`;
  }
  return `<div class="stoday"><p class="meta">${q.tot} ${pl(q.tot, 'cartão', 'cartões')} para hoje, uns ${Math.max(1, Math.ceil(q.tot * sSec() / 60))} min${done ? ` · ${done} já ${pl(done, 'revisado', 'revisados')}` : ''}.</p><button type="button" class="btn est-outline" data-act="sstudy" data-k="all">Revisar agora</button></div>`;
}

/* ---------- folha de opções ('…') da página Estudos ---------- */
function openEstMaisSheet() {
  const hasDecks = S.decks.length > 0;
  const hasCards = S.cards.length > 0;
  const itens = [
    `<button type="button" class="est-opt-it" data-act="simp">${ic('imp', 'est-svg est-svg-18')}<span>Importar cartões</span></button>`,
    hasDecks ? `<button type="button" class="est-opt-it" data-act="esttab" data-v="cards">${ic('estudos', 'est-svg est-svg-18')}<span>Todos os cartões</span></button>` : '',
    hasDecks ? `<button type="button" class="est-opt-it" data-act="esttab" data-v="stats">${ic('trend', 'est-svg est-svg-18')}<span>Estatísticas e FSRS</span></button>` : '',
    hasCards ? `<button type="button" class="est-opt-it" data-act="smore" data-k="all">${ic('bolt', 'est-svg est-svg-18')}<span>Estudar mais</span></button>` : '',
    hasDecks ? `<button type="button" class="est-opt-it" data-act="scard">${ic('plus', 'est-svg est-svg-18')}<span>Adicionar cartão</span></button>` : '',
    `<button type="button" class="est-opt-it" data-act="sdeck">${ic('plus', 'est-svg est-svg-18')}<span>Novo baralho</span></button>`,
    !hasDecks ? `<button type="button" class="est-opt-it" data-act="sexample">${ic('estudos', 'est-svg est-svg-18')}<span>Baralho de exemplo</span></button>` : ''
  ].filter(Boolean).join('');

  $('#layer').innerHTML = sheet(`
    <h2>Mais opções</h2>
    <div class="est-opt-lista" role="menu">${itens}</div>
  `, 'Mais opções de Estudos', 'div', '', 'est-dlg est-opt-dlg');
}

// Só as sub-telas abertas por aqui têm entrada própria no histórico; as abertas por outros caminhos
// (paleta de comandos, ações antigas) não podem ser desfeitas pelo popstate de um closeLayer.
let subPorHist = false;

function enterSubView(fn) {
  subPorHist = true;
  const fromLayer = isLayerOpen();
  if (fromLayer) closeLayer(false, true);
  if (!(history.state && history.state.estSub)) pushHist({ estSub: 1 }, true);
  fn();
  go(() => {
    render();
    const m = $('#main');
    if (m) m.scrollTop = 0;
  }, 'soft');
}

/* ---------- ações da página Estudos (prefixo est) ---------- */
ACOES.estmais = () => { openEstMaisSheet(); };

ACOES.estbar = b => {
  const id = b.dataset.id;
  if (!id || !S.decks.some(d => d.id === id)) return;
  enterSubView(() => {
    ui.est = 'deck';
    ui.estDeck = id;
    ui.cq = '';
    ui.cn = 100;
  });
};

ACOES.estbarmais = b => {
  const id = b.dataset.id || ui.estDeck;
  if (id) openDeckMenu(id);
};

ACOES.esttab = b => {
  const v = b.dataset.v;
  if (v !== 'cards' && v !== 'stats') return;
  enterSubView(() => {
    ui.est = v;
    if (v === 'cards') {
      ui.cdk = '';
      ui.cf = 'all';
      ui.cq = '';
      ui.cn = 100;
    }
  });
};

ACOES.estvoltar = () => {
  subPorHist = false;
  ui.est = 'hub';
  ui.estDeck = '';
  ui.cq = '';
  popHist('estSub');
  go(render, 'soft');
};

ACOES.estbuscax = () => {
  ui.cq = '';
  ui.cn = 100;
  const inp = $('#cq');
  if (inp) {
    inp.value = '';
    renderPart(['#cres', '#ccnt']);
    inp.focus();
  } else {
    render();
  }
};

/* ---------- render principal (Tela 1 · Estudos + Tela 3 · Baralho + sub-telas) ---------- */
let stRT;

function sEmptyBody() {
  return `
    <section class="est-hero" aria-label="Começar estudos">
      <button type="button" class="est-btn-revisar" data-act="sdeck">Criar primeiro baralho</button>
      <p class="est-hero-sub">Cartões de pergunta e resposta que voltam na hora certa</p>
    </section>
    <div class="est-vazio-acoes">
      <button type="button" class="est-acao-texto" data-act="sexample">${ic('estudos', 'est-svg est-svg-18')}<span>Criar baralho de exemplo</span></button>
      <button type="button" class="est-acao-texto" data-act="simp">${ic('imp', 'est-svg est-svg-18')}<span>Importar lista</span></button>
    </div>`;
}

function renderHub() {
  const hasDecks = S.decks.length > 0;
  if (!hasDecks) {
    return `<div class="wrap est-page pg-estudos">
      <header class="est-topbar">
        <h1 class="est-topo-ttl">Estudos</h1>
        <button type="button" class="est-tb-btn" data-act="estmais" aria-label="Mais opções">${IC_MORE}</button>
      </header>
      <div class="est-corpo">${sEmptyBody()}</div>
    </div>`;
  }

  const ids = allIds();
  const q = sCnt(ids);
  const hasCards = S.cards.length > 0;
  const est = Math.max(1, Math.ceil(q.tot * sSec() / 60));

  let heroHtml;
  if (!hasCards) {
    heroHtml = `
      <section class="est-hero" aria-label="Adicionar cartões">
        <button type="button" class="est-btn-revisar" data-act="scard">Adicionar cartão</button>
        <p class="est-hero-sub">Adicione cartões ou importe uma lista para começar</p>
      </section>`;
  } else if (q.tot > 0) {
    heroHtml = `
      <section class="est-hero" aria-label="Revisão do dia">
        <button type="button" class="est-btn-revisar" data-act="sstudy" data-k="all">Revisar agora</button>
        <p class="est-hero-sub num">Cerca de ${est} ${pl(est, 'minuto', 'minutos')}</p>
      </section>`;
  } else {
    const day = sday(), a = dstart(addDays(day, 1)), b = dstart(addDays(day, 2));
    let hasTomorrow = false;
    for (const n of S.cards) {
      for (const c of n.c || []) {
        if (!c.susp && c.st === 2 && c.due >= a && c.due < b) { hasTomorrow = true; break; }
      }
      if (hasTomorrow) break;
    }
    heroHtml = `
      <section class="est-hero is-em-dia" aria-label="Revisão do dia">
        <button type="button" class="est-btn-revisar is-sec" data-act="smore" data-k="all">Estudar mais</button>
        <p class="est-hero-sub">${hasTomorrow ? 'Tudo em dia · próxima revisão amanhã' : 'Tudo em dia por hoje'}</p>
      </section>`;
  }

  const sorted = S.decks.slice().sort((a, b) => a.name.localeCompare(b.name, 'pt-BR', { sensitivity: 'base' }));
  const pendentes = [];
  const emDia = [];
  for (const d of sorted) {
    const c = sCnt([d.id]);
    if (c.tot > 0) pendentes.push(d);
    else emDia.push(d);
  }

  const pendHtml = pendentes.length ? `
    <ul class="est-baralhos-lista" aria-label="Baralhos com revisão pendente">
      ${pendentes.map(d => `
        <li class="dkr est-baralho-row">
          <button type="button" class="est-baralho-btn" data-act="estbar" data-id="${esc(d.id)}">
            <span class="est-baralho-nome">${esc(d.name)}</span>
            <span class="est-ponto-pendente" aria-label="Revisão pendente"></span>
          </button>
        </li>`).join('')}
    </ul>` : '';

  const emDiaHtml = emDia.length ? `
    <section class="est-em-dia-sec${pendentes.length ? '' : ' is-solo'}" aria-label="Baralhos em dia">
      <h2 class="est-secao-rotulo">Em dia</h2>
      <ul class="est-baralhos-lista">
        ${emDia.map(d => `
          <li class="dkr est-baralho-row em-dia">
            <button type="button" class="est-baralho-btn" data-act="estbar" data-id="${esc(d.id)}">
              <span class="est-baralho-nome">${esc(d.name)}</span>
            </button>
          </li>`).join('')}
      </ul>
    </section>` : '';

  return `<div class="wrap est-page pg-estudos">
    <header class="est-topbar">
      <h1 class="est-topo-ttl">Estudos</h1>
      <button type="button" class="est-tb-btn" data-act="estmais" aria-label="Mais opções">${IC_MORE}</button>
    </header>
    <div class="est-corpo">
      ${heroHtml}
      ${pendHtml}
      ${emDiaHtml}
      <button type="button" class="est-acao-texto" data-act="sdeck">
        ${IC_PLUS}
        <span>Novo baralho</span>
      </button>
    </div>
  </div>`;
}

// o que este arquivo executa ao abrir o app, na ordem original (chamado pelo main.js)
export function __init_estudos_pagina() {
  V.estudos = () => {
    const hasDecks = S.decks.length > 0;
    if (!hasDecks) {
      ui.est = 'hub';
      ui.estDeck = '';
      return renderHub();
    }

    if (ui.est === 'deck') {
      if (ui.estDeck && S.decks.some(d => d.id === ui.estDeck)) {
        return `<div class="wrap est-page pg-estudos is-deck">${sDeckView(ui.estDeck)}</div>`;
      }
      ui.est = 'hub';
      ui.estDeck = '';
    }

    if (ui.est === 'cards') {
      return `<div class="wrap est-page pg-estudos is-sub is-cards">
        <header class="est-topbar-sub">
          <button type="button" class="est-tb-ico" data-act="estvoltar" aria-label="Voltar para Estudos">${IC_BACK}</button>
          <h1 class="est-topo-ttl">Todos os cartões</h1>
          <button type="button" class="est-tb-btn" data-act="estmais" aria-label="Mais opções">${IC_MORE}</button>
        </header>
        <div class="tpanel est-cards-panel">${sBrowse()}</div>
        <footer class="est-bar-rodape">
          <button type="button" class="est-btn-adicionar" data-act="scard">
            ${IC_PLUS}
            <span>Adicionar cartão</span>
          </button>
        </footer>
      </div>`;
    }

    if (ui.est === 'stats') {
      return `<div class="wrap est-page pg-estudos is-sub is-stats">
        <header class="est-topbar-sub">
          <button type="button" class="est-tb-ico" data-act="estvoltar" aria-label="Voltar para Estudos">${IC_BACK}</button>
          <h1 class="est-topo-ttl">Estatísticas</h1>
          <button type="button" class="est-tb-btn" data-act="estmais" aria-label="Mais opções">${IC_MORE}</button>
        </header>
        <div class="tpanel est-stats-panel">${sStats()}</div>
      </div>`;
    }

    return renderHub();
  };

  addEventListener('popstate', () => {
    if (route() !== 'estudos') return;
    if (isLayerOpen() || SQ) return;
    if (subPorHist && ui.est && ui.est !== 'hub' && !(history.state && history.state.estSub)) {
      subPorHist = false;
      ui.est = 'hub';
      ui.estDeck = '';
      ui.cq = '';
      go(render, 'soft');
    }
  });

  addEventListener('resize', () => {
    clearTimeout(stRT);
    stRT = setTimeout(() => {
      if (route() === 'estudos' && ui.est === 'stats' && $('#sret')) drawStudy();
    }, 150);
  });
}
