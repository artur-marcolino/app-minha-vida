// Minha Vida · estudos-pagina (Vidro 2).
import { $, addDays, esc, pl, ymd } from './base.js';
import { ic, S, ui } from './identidade.js';
import { px } from './k98-icones.js';
import { fdy } from './banco.js';
import { lineChart, lk } from './investimentos.js';
import { go, route } from './ajudantes.js';
import { V } from './telas.js';
import { heatTip, hpc, hxl } from './habitos.js';
import { dOpt, dstart, sday } from './estudos-fsrs.js';
import { allIds, bindTips, sCnt, sDone, sSec, sStates } from './estudos-fila.js';
import { hCount, HMIN, wInfo } from './estudos-historico.js';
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
    <section class="win est-hero" aria-label="Começar estudos">
      <div class="bar"><span>ESTUDOS.FSRS · vazio</span><span class="wb" aria-hidden="true"></span></div>
      <div class="bd">
        <p class="meta m0">Cartões de pergunta e resposta que voltam na hora certa.</p>
        <button type="button" class="btn pri lg est-estudar" data-act="sdeck">Criar primeiro baralho</button>
        <div class="est-acoes-baralhos">
          <button type="button" class="btn" data-act="sexample">${px('cards', 16)}<span>Criar baralho de exemplo</span></button>
          <button type="button" class="btn" data-act="simp">${px('import', 16)}<span>Importar lista</span></button>
        </div>
      </div>
    </section>`;
}

/* abas de Estudos (Visão geral, Cards, Estatísticas) e o menu "…" no fim da faixa */
function tabsEst(v) {
  const aba = (id, rotulo, act) => v === id
    ? `<button type="button" class="tab on" aria-current="page">${rotulo}</button>`
    : `<button type="button" class="tab" data-act="${act}"${act === 'esttab' ? ` data-v="${id}"` : ''}>${rotulo}</button>`;
  return `<div class="tabbar est-tabs" role="group" aria-label="Seções de Estudos">
    ${aba('hub', 'Visão geral', 'estvoltar')}
    ${aba('cards', 'Cards', 'esttab')}
    ${aba('stats', 'Estatísticas', 'esttab')}
    <button type="button" class="btn sq est-tb-mais" data-act="estmais" aria-label="Mais opções">${IC_MORE}</button>
  </div>`;
}

function renderHub() {
  const hasDecks = S.decks.length > 0;
  if (!hasDecks) {
    return `<div class="wrap est-page pg-estudos">
      <h1 class="sr-only">Estudos</h1>
      ${tabsEst('hub')}
      <div class="est-corpo">${sEmptyBody()}</div>
    </div>`;
  }

  const ids = allIds();
  const q = sCnt(ids);
  const hasCards = S.cards.length > 0;
  const est = Math.max(1, Math.ceil(q.tot * sSec() / 60));

  /* HOJE.FSRS: o que cai para hoje, em três números e um botão grande */
  const numeros = `<div class="est-stats3">
      <div class="stat"><b>${q.nw}</b><span>Novos</span></div>
      <div class="stat"><b>${q.lr}</b><span>Aprendendo</span></div>
      <div class="stat"><b>${q.rv}</b><span>Revisões</span></div>
    </div>`;
  let hojeBody, hojeStatus = '';
  if (!hasCards) {
    hojeBody = `<p class="meta m0">Adicione cartões ou importe uma lista para começar.</p>
      <button type="button" class="btn pri lg est-estudar" data-act="scard">Adicionar cartão</button>`;
  } else if (q.tot > 0) {
    hojeBody = `${numeros}
      <button type="button" class="btn pri lg est-estudar" data-act="sstudy" data-k="all">${px('cards', 16)}<span>Estudar agora · ${q.tot} ${pl(q.tot, 'cartão', 'cartões')}</span></button>`;
    hojeStatus = `<div class="status"><span>Cerca de ${est} min</span><span class="grow"></span><span>O dia de estudo vira às 4h</span></div>`;
  } else {
    const day = sday(), a = dstart(addDays(day, 1)), b = dstart(addDays(day, 2));
    let hasTomorrow = false;
    for (const n of S.cards) {
      for (const c of n.c || []) {
        if (!c.susp && c.st === 2 && c.due >= a && c.due < b) { hasTomorrow = true; break; }
      }
      if (hasTomorrow) break;
    }
    hojeBody = `${numeros}
      <p class="meta m0">${hasTomorrow ? 'Tudo em dia · próxima revisão amanhã' : 'Tudo em dia por hoje'}</p>
      <button type="button" class="btn lg est-estudar" data-act="smore" data-k="all">Estudar mais</button>`;
  }

  /* AJUSTE.FSRS: quantas revisões faltam para o ajuste ao seu ritmo, e a retenção desejada */
  const m = hCount(), inf = wInfo(), run = ui.sopt != null;
  let ajBody;
  if (run) {
    ajBody = `<p class="meta m0">Analisando ${m} ${pl(m, 'revisão', 'revisões')}…</p>
      <div class="pbar"><span class="est-prog" id="soptb" style="width:${Math.round(ui.sopt * 100)}%"></span></div>`;
  } else if (inf) {
    ajBody = `<p class="m0">Os intervalos já seguem o seu ritmo: pesos ajustados em ${fdy(ymd(new Date(inf.at)))} com ${inf.n} ${pl(inf.n, 'revisão', 'revisões')}.</p>
      <div class="est-btns"><button type="button" class="btn" data-act="soptreset">Voltar ao padrão</button><button type="button" class="btn pri" data-act="sopt"${m < HMIN ? ' disabled' : ''}>Ajustar de novo</button></div>`;
  } else {
    ajBody = `<div class="est-ajuste-topo"><span class="knum">${Math.min(m, HMIN)}/${HMIN}</span><span class="est-ajuste-tit">Ajuste ao seu jeito</span></div>
      <div class="pbar"><span class="est-prog" style="width:${Math.min(100, m / HMIN * 100).toFixed(1)}%"></span></div>
      <p class="m0">Com ${HMIN} revisões completas, o app ajusta os pesos do FSRS ao seu ritmo. O treino roda à parte e não trava a tela.</p>
      <div class="est-btns"><button type="button" class="btn pri" data-act="sopt"${m < HMIN ? ' disabled' : ''}>Ajustar agora</button>${m < HMIN ? `<span class="meta">faltam ${HMIN - m} ${pl(HMIN - m, 'revisão', 'revisões')}</span>` : ''}</div>`;
  }
  const rets = [...new Set(S.decks.map(d => dOpt(d).ret))];
  const retTxt = rets.length === 1 ? `${Math.round(rets[0] * 100)}%` : 'diferente em cada baralho';

  /* BARALHOS.DIR: os com revisão pendente primeiro; cada um com as contagens de hoje e o progresso */
  const sorted = S.decks.slice().sort((a, b) => a.name.localeCompare(b.name, 'pt-BR', { sensitivity: 'base' }));
  const linhas = sorted.map(d => {
    const c = sCnt([d.id]), st = sStates(S.cards.filter(n => n.deck === d.id));
    const nc = st.nw + st.lr + st.yg + st.mt + st.su, pr = nc ? (st.yg + st.mt) / nc : 0, em = c.tot === 0;
    const tag = (n, cls, lbl) => `<span class="tag ${cls}${n ? '' : ' zero'}" title="${lbl}: ${n}">${n}</span>`;
    return { em, html: `<li class="dkr est-baralho-row${em ? ' em-dia' : ''}">
        <button type="button" class="est-baralho-btn" data-act="estbar" data-id="${esc(d.id)}">
          <span class="est-baralho-linha">
            <span class="est-baralho-nome">${esc(d.name)}</span>
            ${em ? '<span class="tag">Em dia</span>' : `<span class="est-baralho-tags">${tag(c.nw, 'bl', 'Novos hoje')}${tag(c.lr, 'am', 'Aprendendo')}${tag(c.rv, '', 'Revisões hoje')}</span>`}
          </span>
          <span class="est-baralho-meta">${nc} ${pl(nc, 'cartão', 'cartões')} · retenção desejada ${Math.round(dOpt(d).ret * 100)}%</span>
          <span class="pbar" role="img" aria-label="${Math.round(pr * 100)}% dos cartões já em revisão"><span class="est-prog" style="width:${(pr * 100).toFixed(1)}%"></span></span>
        </button>
      </li>` };
  });
  linhas.sort((a, b) => a.em - b.em);

  return `<div class="wrap est-page pg-estudos">
    <h1 class="sr-only">Estudos</h1>
    ${tabsEst('hub')}
    <div class="est-grade">
      <section class="win est-hoje" aria-label="Hoje">
        <div class="bar"><span>HOJE.FSRS · para hoje</span><span class="wb" aria-hidden="true"></span></div>
        <div class="bd">${hojeBody}</div>
        ${hojeStatus}
      </section>
      <section class="win est-ajuste" aria-label="Ajuste do FSRS">
        <div class="bar"><span>AJUSTE.FSRS</span><span class="wb" aria-hidden="true"></span></div>
        <div class="bd">
          ${ajBody}
          <p class="meta">Acertos desejados: <b>${retTxt}</b>. Mude em cada baralho, em Opções.</p>
        </div>
      </section>
      <section class="win est-baralhos" aria-label="Baralhos">
        <div class="bar"><span>BARALHOS.DIR</span><span class="wb" aria-hidden="true"></span></div>
        <div class="bd est-lista-bd">
          <ul class="est-baralhos-lista">${linhas.map(x => x.html).join('')}</ul>
        </div>
        <div class="est-acoes-baralhos">
          <button type="button" class="btn" data-act="sdeck">${px('plus', 16)}<span>Novo baralho</span></button>
          <button type="button" class="btn" data-act="simp">${px('import', 16)}<span>Importar cards</span></button>
        </div>
      </section>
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
        ${tabsEst('cards')}
        <section class="win est-cards-win" aria-label="Todos os cartões">
          <div class="bar"><span>CARDS.DIR</span><span class="wb" aria-hidden="true"></span></div>
          <div class="bd tpanel est-cards-panel">${sBrowse()}</div>
        </section>
        <footer class="est-bar-rodape">
          <button type="button" class="btn pri" data-act="scard">
            ${IC_PLUS}
            <span>Adicionar cartão</span>
          </button>
        </footer>
      </div>`;
    }

    if (ui.est === 'stats') {
      return `<div class="wrap est-page pg-estudos is-sub is-stats">
        ${tabsEst('stats')}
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
