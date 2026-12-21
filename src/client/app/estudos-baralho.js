// Minha Vida · estudos-baralho (Vidro 2).
import { $, addDays, esc, norm, pl, uid, ymd } from './base.js';
import { GCOL, ic, S, ui } from './identidade.js';
import { fdy } from './banco.js';
import { save } from './armazenamento.js';
import { buzz, route } from './ajudantes.js';
import { hHas, hPick } from './habitos.js';
import { czN, ddiff, deckOf, dLbl, dOpt, dstart, fR, MINMS, mins, mLbl, nCards, plain, RETS, SCOL, sday, trunc, TTS, TYL } from './estudos-fsrs.js';
import { hAdd, hHist, hRm } from './estudos-historico.js';
import { allIds, sCnt, sLog, sQueue, sStates, sStk } from './estudos-fila.js';
import { sNext, sOpen, SQ, sRender } from './estudos-sessao.js';
import { render } from './zzz.js';
import { closeLayer, goHash, sheet, toast } from './dialogos.js';

const IC_CHEV_R = '<svg class="est-svg est-svg-16 est-chev" viewBox="0 0 24 24" aria-hidden="true"><path d="M9.5 6.5L15 12l-5.5 5.5"/></svg>';
const IC_BACK = '<svg class="est-svg" viewBox="0 0 24 24" aria-hidden="true"><path d="M15 6l-6 6 6 6"/></svg>';
const IC_MORE = '<svg class="est-svg" viewBox="0 0 24 24" aria-hidden="true"><circle cx="6" cy="12" r="1.4" fill="currentColor" stroke="none"/><circle cx="12" cy="12" r="1.4" fill="currentColor" stroke="none"/><circle cx="18" cy="12" r="1.4" fill="currentColor" stroke="none"/></svg>';
const IC_SEARCH = '<svg class="est-svg est-svg-16" viewBox="0 0 24 24" aria-hidden="true"><circle cx="11" cy="11" r="6.5"/><path d="M16 16l4 4"/></svg>';
const IC_PLUS = '<svg class="est-svg est-svg-18" viewBox="0 0 24 24" aria-hidden="true"><path d="M12 5v14M5 12h14"/></svg>';
const IC_X = '<svg class="est-svg est-svg-16" viewBox="0 0 24 24" aria-hidden="true"><path d="M6.5 6.5l11 11M17.5 6.5l-11 11"/></svg>';

/* ---------- estado do cartão e próxima revisão do baralho ---------- */
function nState(n) {
  const cs = (n.c || []).filter(c => !c.susp);
  if (!cs.length) return ['suspenso', 'su'];
  const day = sday(), end = dstart(addDays(day, 1));
  if (cs.some(c => c.st === 1 || c.st === 3)) return ['aprendendo', 'lr'];
  const rv = cs.filter(c => c.st === 2);
  if (rv.length) {
    const d = Math.min(...rv.map(c => c.due));
    if (d < end) return ['revisar hoje', 'rv'];
    const k = ddiff(day, sday(d));
    return [k === 1 ? 'amanhã' : k < 45 ? `em ${k} dias` : fdy(sday(d)), 'ok'];
  }
  return ['novo', 'nw'];
}

function deckNextReviewText(deckId, notes, q) {
  const cards = [];
  for (const n of notes) for (const c of n.c || []) cards.push(c);
  if (!cards.length) return 'Nenhum cartão ainda';
  if (q.tot > 0) return 'Próxima revisão hoje';
  const active = cards.filter(c => !c.susp);
  if (!active.length) return 'Todos os cartões suspensos';
  const day = sday(), end = dstart(addDays(day, 1));
  let hasLaterToday = false;
  let minFuture = Infinity;
  let hasWaitingNew = false;
  for (const c of active) {
    if (c.bur && c.bur >= day) {
      minFuture = Math.min(minFuture, end);
      continue;
    }
    const st = c.st || 0;
    if (!st) {
      hasWaitingNew = true;
    } else if (st === 1 || st === 3) {
      if (c.due < end) hasLaterToday = true;
      else minFuture = Math.min(minFuture, c.due);
    } else if (st === 2) {
      if (c.due < end) minFuture = Math.min(minFuture, end);
      else minFuture = Math.min(minFuture, c.due);
    }
  }
  if (hasLaterToday) return 'Próxima revisão mais tarde hoje';
  if (hasWaitingNew) minFuture = Math.min(minFuture, end);
  if (!Number.isFinite(minFuture)) return 'Em dia';
  const k = ddiff(day, sday(minFuture));
  if (k <= 0) return 'Próxima revisão hoje';
  if (k === 1) return 'Próxima revisão amanhã';
  if (k < 45) return `Próxima revisão em ${k} dias`;
  return `Próxima revisão em ${fdy(sday(minFuture))}`;
}

/* ---------- tela 3 · detalhe do baralho ---------- */
export function sDeckView(id) {
  const d = S.decks.find(x => x.id === id);
  if (!d) return '';
  const notes = S.cards.filter(n => n.deck === d.id);
  const q = sCnt([d.id]);
  const rawQ = String(ui.cq || '');
  const nq = norm(rawQ).trim();
  const L = notes
    .filter(n => !nq || norm(plain(n.f) + ' ' + plain(n.b) + ' ' + (n.tags || []).join(' ')).includes(nq))
    .sort((a, b) => (b.cr || 0) - (a.cr || 0));
  const lim = ui.cn || 100;
  const proxTxt = deckNextReviewText(d.id, notes, q);
  const hasCards = notes.length > 0;
  const rows = L.slice(0, lim).map(n => `
    <li class="est-cartao-li">
      <button type="button" class="est-cartao-row" data-act="cedit" data-id="${esc(n.id)}">
        <span class="est-cartao-frente">${esc(trunc(plain(n.f), 140) || 'Sem frente')}</span>
        ${IC_CHEV_R}
      </button>
    </li>`).join('');

  const listHtml = rows
    ? `<ul class="est-cartoes-lista" aria-label="Cartões de ${esc(d.name)}">${rows}</ul>${L.length > lim ? `<button type="button" class="btn est-mais-btn" data-act="cmore">Mostrar mais</button>` : ''}`
    : `<p class="est-vazio">${nq ? 'Nenhum cartão encontrado.' : 'Nenhum cartão neste baralho ainda.'}</p>`;

  return `
    <header class="est-topbar-sub">
      <button type="button" class="btn sq" data-act="estvoltar" aria-label="Voltar para Estudos">${IC_BACK}</button>
      <h1 class="est-topo-ttl">${esc(d.name)}</h1>
      <button type="button" class="btn sq" data-act="estbarmais" data-id="${esc(d.id)}" aria-label="Mais opções do baralho">${IC_MORE}</button>
    </header>
    <div class="est-bar-sub-linha">
      <p class="est-bar-proxima">${esc(proxTxt)}</p>
      ${hasCards ? (q.tot
        ? `<button type="button" class="btn" data-act="sstudy" data-k="${esc(d.id)}">Revisar</button>`
        : `<button type="button" class="btn" data-act="smore" data-k="${esc(d.id)}">Estudar mais</button>`) : ''}
    </div>
    <div class="est-bar-busca-wrap">
      <div class="est-bar-busca" role="search" aria-label="Buscar cartões em ${esc(d.name)}">
        <span class="est-bar-busca-ic" aria-hidden="true">${IC_SEARCH}</span>
        <input type="search" id="cq" class="est-bar-busca-in" value="${esc(rawQ)}" placeholder="Buscar em ${esc(d.name)}" aria-label="Buscar em ${esc(d.name)}" autocomplete="off">
        <button type="button" class="est-bar-busca-x" data-act="estbuscax" aria-label="Limpar busca">${IC_X}</button>
      </div>
    </div>
    <span id="ccnt" class="sr-only" aria-live="polite">${L.length} ${pl(L.length, 'cartão', 'cartões')}</span>
    <section class="win est-cards-win" aria-label="Cartões de ${esc(d.name)}">
      <div class="bar"><span>CARDS.DIR · ${esc(d.name)}</span><span class="wb" aria-hidden="true"></span></div>
      <div id="cres" class="bd part est-bar-corpo">${listHtml}</div>
    </section>
    <footer class="est-bar-rodape">
      <button type="button" class="btn pri" data-act="scard" data-deck="${esc(d.id)}">
        ${IC_PLUS}
        <span>Adicionar cartão</span>
      </button>
    </footer>`;
}

export function openDeckMenu(id) {
  const d = S.decks.find(x => x.id === id);
  if (!d) return;
  const hasCards = S.cards.some(n => n.deck === d.id);
  const items = [
    `<button type="button" class="est-opt-it" data-act="simp" data-deck="${esc(d.id)}">${ic('imp', 'est-svg est-svg-18')}<span>Importar cartões</span></button>`,
    hasCards ? `<button type="button" class="est-opt-it" data-act="sexport" data-id="${esc(d.id)}">${ic('bk', 'est-svg est-svg-18')}<span>Exportar baralho</span></button>` : '',
    hasCards ? `<button type="button" class="est-opt-it" data-act="smore" data-k="${esc(d.id)}">${ic('trend', 'est-svg est-svg-18')}<span>Estudar mais</span></button>` : '',
    `<button type="button" class="est-opt-it" data-act="sdeckv" data-id="${esc(d.id)}">${ic('info', 'est-svg est-svg-18')}<span>Resumo do baralho</span></button>`,
    `<button type="button" class="est-opt-it" data-act="sdeckopt" data-id="${esc(d.id)}">${ic('ajustes', 'est-svg est-svg-18')}<span>Opções e limites FSRS</span></button>`,
    `<button type="button" class="est-opt-it is-danger" data-act="sdeckdel" data-id="${esc(d.id)}">${ic('trash', 'est-svg est-svg-18')}<span>Excluir baralho</span></button>`
  ].filter(Boolean).join('');
  $('#layer').innerHTML = sheet(`
    <h2>${esc(d.name)}</h2>
    <div class="est-opt-lista" role="menu">${items}</div>
  `, `Opções de ${d.name}`, 'div', '', 'est-dlg est-opt-dlg');
}

/* ---------- navegador de todos os cartões ---------- */
const CFL = [['all', 'Todos'], ['new', 'Novos'], ['lrn', 'Aprendendo'], ['due', 'Para hoje'], ['flag', 'Marcados'], ['susp', 'Suspensos'], ['leech', 'Difíceis']];
export function sBrowse() {
  const rawQ = String(ui.cq || '');
  const q = norm(rawQ).trim();
  const dk = S.decks.some(d => d.id === ui.cdk) ? ui.cdk : '';
  const f = ui.cf || 'all';
  const day = sday(), end = dstart(addDays(day, 1));
  const has = (n, fn) => (n.c || []).some(fn);
  let L = S.cards.filter(n => (!dk || n.deck === dk) && (!q || norm(plain(n.f) + ' ' + plain(n.b) + ' ' + (n.tags || []).join(' ')).includes(q)));
  if (f === 'new') L = L.filter(n => has(n, c => !c.susp && !c.st));
  else if (f === 'lrn') L = L.filter(n => has(n, c => !c.susp && (c.st === 1 || c.st === 3)));
  else if (f === 'due') L = L.filter(n => has(n, c => !c.susp && c.st && c.due < end));
  else if (f === 'flag') L = L.filter(n => n.fl);
  else if (f === 'susp') L = L.filter(n => has(n, c => c.susp));
  else if (f === 'leech') L = L.filter(n => has(n, c => c.leech));
  L.sort((a, b) => (b.cr || 0) - (a.cr || 0));
  const lim = ui.cn || 100;
  const rows = L.slice(0, lim).map(n => {
    const d = deckOf(n) || {}, s = nState(n), k = (n.c || []).length;
    const subParts = [d.name || '', s[0], k > 1 ? `${TYL[n.t] || 'Básico'} · ${k}` : (n.t && n.t !== 'b' ? TYL[n.t] : ''), n.fl ? 'marcado' : ''].filter(Boolean);
    return `<li class="est-cartao-li"><button type="button" class="crow est-cartao-row est-cartao-row-det" data-act="cedit" data-id="${esc(n.id)}"><span class="est-cartao-txt"><span class="est-cartao-frente">${esc(trunc(plain(n.f), 120) || 'Sem frente')}</span><span class="est-cartao-sub">${esc(subParts.join(' · '))}</span></span>${IC_CHEV_R}</button></li>`;
  }).join('');

  return `
    <div class="est-browse-ctrl">
      <div class="est-bar-busca" role="search" aria-label="Buscar em todos os cartões">
        <span class="est-bar-busca-ic" aria-hidden="true">${IC_SEARCH}</span>
        <input type="search" id="cq" class="est-bar-busca-in" value="${esc(rawQ)}" placeholder="Buscar nos cartões e etiquetas" aria-label="Buscar nos cartões" autocomplete="off">
        <button type="button" class="est-bar-busca-x" data-act="estbuscax" aria-label="Limpar busca">${IC_X}</button>
      </div>
      ${S.decks.length > 1 ? `<select id="cdk" class="est-sel" aria-label="Baralho"><option value="">Todos os baralhos</option>${S.decks.slice().sort((a, b) => a.name.localeCompare(b.name, 'pt-BR', { sensitivity: 'base' })).map(d => `<option value="${esc(d.id)}"${d.id === dk ? ' selected' : ''}>${esc(d.name)}</option>`).join('')}</select>` : ''}
    </div>
    <span id="ccnt" class="sr-only" aria-live="polite">${L.length} ${pl(L.length, 'cartão', 'cartões')}</span>
    <div id="cres" class="part est-bar-corpo">
      <div class="est-filtros" role="group" aria-label="Filtrar cartões">${CFL.map(([v, l]) => `<button type="button" class="chip${f === v ? ' on' : ''}" data-act="cflt" data-v="${v}" aria-pressed="${f === v}">${l}</button>`).join('')}</div>
      ${rows ? `<ul class="est-cartoes-lista">${rows}</ul>` : `<p class="est-vazio">${q || f !== 'all' ? 'Nenhum cartão combina com esse filtro.' : 'Nenhum cartão por aqui ainda.'}</p>`}
      ${L.length > lim ? `<button type="button" class="btn est-mais-btn" data-act="cmore">Mostrar mais</button>` : ''}
    </div>`;
}

/* ---------- baralho: resumo (folha), opções, excluir ---------- */
export function openDeck(id) {
  const d = S.decks.find(x => x.id === id);
  if (!d) return;
  const q = sCnt([id]), notes = S.cards.filter(n => n.deck === id), st = sStates(notes), nc = st.nw + st.lr + st.yg + st.mt + st.su, lg = sLog(30, id), r = lg.rv ? Math.round(lg.rok / lg.rv * 100) : null, o = dOpt(d);
  $('#layer').innerHTML = sheet(`<div class="hdet sdk est-sdk">
    <div class="est-sdk-head">
      <h2>${esc(d.name)}</h2>
      <p class="est-sdk-meta num">${notes.length} ${pl(notes.length, 'nota')} · ${nc} ${pl(nc, 'cartão', 'cartões')} · ${o.nw} novos/dia${o.tts ? ` · voz ${esc((TTS.find(t => t[0] === o.tts) || ['', o.tts])[1])}` : ''}</p>
    </div>
    ${d.desc ? `<p class="meta m0 pre-line">${esc(d.desc)}</p>` : ''}
    <div class="figs sm">${SCOL.map(([k, , l]) => `<div class="fig"><div class="k">${l}</div><div class="v num">${q[k]}</div></div>`).join('')}<div class="fig"><div class="k">Acertos 30 dias</div><div class="v num">${r == null ? '—' : r + '%'}</div></div></div>
    ${sStk(st)}
    <button type="button" class="btn pri lg sgo" data-act="sstudy" data-k="${esc(id)}" ${q.tot ? '' : 'disabled'}>${q.tot ? 'Revisar agora' : 'Tudo em dia neste baralho'}</button>
    <div class="est-opt-lista">
      <button type="button" class="est-opt-it" data-act="scard" data-deck="${esc(id)}">${ic('plus', 'est-svg est-svg-18')}<span>Adicionar cartões</span></button>
      <button type="button" class="est-opt-it" data-act="scards" data-id="${esc(id)}">${ic('search', 'est-svg est-svg-18')}<span>Ver cartões</span></button>
      <button type="button" class="est-opt-it" data-act="smore" data-k="${esc(id)}">${ic('trend', 'est-svg est-svg-18')}<span>Estudar mais</span></button>
      <button type="button" class="est-opt-it" data-act="simp" data-deck="${esc(id)}">${ic('imp', 'est-svg est-svg-18')}<span>Importar</span></button>
      <button type="button" class="est-opt-it" data-act="sdeckopt" data-id="${esc(id)}">${ic('ajustes', 'est-svg est-svg-18')}<span>Opções e limites FSRS</span></button>
      <button type="button" class="est-opt-it" data-act="sexport" data-id="${esc(id)}">${ic('bk', 'est-svg est-svg-18')}<span>Exportar</span></button>
    </div>
  </div>`, d.name, 'div', '', 'wide est-dlg est-deck-dlg');
}

export function openDeckForm(id) {
  const d = id ? S.decks.find(x => x.id === id) : { name: '', color: 'azure', icon: '', desc: '', opt: {} };
  if (!d) return;
  const o = dOpt(d), col = GCOL.some(c => c[0] === d.color) ? d.color : 'azure';
  const rd = (n, v, cur, l) => `<label><input type="radio" name="${n}" value="${v}"${String(cur) === String(v) ? ' checked' : ''}>${l}</label>`;
  $('#layer').innerHTML = sheet(`<h2>${id ? 'Opções do baralho' : 'Novo baralho'}</h2>
  <label for="f-name">Nome<input id="f-name" name="name" type="text" value="${esc(d.name)}" required maxlength="60" autocomplete="off" placeholder="Ex.: Anatomia, Inglês, Concurso"></label>
  <label for="f-ddesc">Descrição (opcional)<textarea id="f-ddesc" name="desc" rows="2" maxlength="400">${esc(d.desc || '')}</textarea></label>
  <details><summary>Ícone e cor</summary><div>${hPick(d.name, d.icon, col, 'livro')}</div></details>
  <details${id ? ' open' : ''}><summary>Limites por dia</summary><div><div class="hrow2"><label for="f-nw">Cartões novos por dia<input id="f-nw" name="nw" type="number" min="0" max="9999" inputmode="numeric" value="${o.nw}"></label><label for="f-rv">Revisões por dia (máximo)<input id="f-rv" name="rv" type="number" min="0" max="99999" inputmode="numeric" value="${o.rv}"></label></div><p class="meta m0">Cada cartão novo volta algumas vezes nas semanas seguintes. Com 20 novos por dia, espere umas 100 a 200 revisões diárias depois de um mês.</p></div></details>
  <details><summary>Memória e passos (FSRS)</summary><div>
   <label for="f-ret">Acertos desejados<select id="f-ret" name="ret">${RETS.map(v => `<option value="${v}"${Math.abs(v - o.ret) < .001 ? ' selected' : ''}>${Math.round(v * 100)}%${v === .9 ? ' (recomendado)' : ''}</option>`).join('')}</select></label>
   <p class="meta tight">A chance de você lembrar de um cartão quando ele volta. Mais alto deixa as revisões mais frequentes.</p>
   <div class="hrow2"><label for="f-st">Passos para aprender (min)<input id="f-st" name="st" type="text" value="${esc(o.st)}" placeholder="1 10" autocomplete="off"></label><label for="f-rs">Passos depois de errar (min)<input id="f-rs" name="rs" type="text" value="${esc(o.rs)}" placeholder="10" autocomplete="off"></label></div>
   <label for="f-max">Intervalo máximo (dias)<input id="f-max" name="max" type="number" min="1" max="36500" inputmode="numeric" value="${o.max}"></label>
   <fieldset><legend>Ordem dos cartões novos</legend><div class="seg">${rd('ord', 'add', o.ord, 'Na ordem em que criei')}${rd('ord', 'rnd', o.ord, 'Aleatória')}</div></fieldset>
   <label class="chk"><input type="checkbox" name="bury"${o.bury ? ' checked' : ''}>Separar cartões da mesma nota (o par de ida e volta não cai no mesmo dia)</label>
  </div></details>
  <details${o.tol !== 'n' ? ' open' : ''}><summary>Cartões de digitar</summary><div><fieldset><legend>Como conferir a resposta digitada</legend><div class="seg">${rd('tol', 'e', o.tol, 'Exata')}${rd('tol', 'n', o.tol, 'Normal')}${rd('tol', 'f', o.tol, 'Flexível')}</div></fieldset>
   <ul class="tolx"><li><b>Exata:</b> só ignora maiúsculas, como no Anki.</li><li><b>Normal</b> (recomendado): aceita também sem acento ou pontuação, erros pequenos de digitação e respostas alternativas separadas por / ; ou vírgula no verso.</li><li><b>Flexível:</b> além disso, aceita outra ordem das palavras, sem artigos, e alternativas com “ou”.</li></ul>
   <p class="meta m0">O app só sugere a nota: você sempre escolhe o botão. Datas e números precisam estar exatos.</p></div></details>
  <details${o.tts ? ' open' : ''}><summary>Voz</summary><div><label for="f-tts">Ler a frente dos cartões em voz alta<select id="f-tts" name="tts"><option value="">Desligado</option>${TTS.map(([v, l]) => `<option value="${v}"${o.tts === v ? ' selected' : ''}>${l}</option>`).join('')}</select></label><label class="chk"><input type="checkbox" name="tta"${o.tta ? ' checked' : ''}>Ler sozinho quando o cartão aparece</label><p class="meta m0">Usa a voz do seu aparelho. Bom para idiomas: escreva a palavra na frente.</p></div></details>
  <div class="btns">${id ? `<button type="button" class="btn danger" data-act="sdeckdel" data-id="${esc(id)}">Excluir baralho</button>` : ''}<span class="sp"></span><button type="button" class="btn" data-act="close">Cancelar</button><button class="btn pri">${id ? 'Salvar' : 'Criar'}</button></div>`, id ? 'Opções do baralho' : 'Novo baralho', 'form', `data-form="deck" data-id="${esc(id || '')}"`, 'est-dlg est-form-dlg');
  setTimeout(() => { const el = $('#f-name'); el && !id && matchMedia('(pointer:fine)').matches && el.focus(); }, 40);
}

export function sDeckSave(f) {
  const fd = new FormData(f), g = k => String(fd.get(k) ?? '').trim(), name = g('name').replace(/\s+/g, ' ').slice(0, 60);
  if (!name) { toast('Dê um nome ao baralho'); const el = f.querySelector('#f-name'); el && el.focus(); return; }
  const id = f.dataset.id; let d = id ? S.decks.find(x => x.id === id) : null;
  if (S.decks.some(x => x !== d && norm(x.name) === norm(name))) { toast('Já existe um baralho com esse nome'); return; }
  const num = (k, lo, hi, def) => { const v = parseInt(g(k)); return isNaN(v) ? def : Math.max(lo, Math.min(hi, v)); };
  const opt = { nw: num('nw', 0, 9999, 20), rv: num('rv', 0, 99999, 200), ret: RETS.includes(+g('ret')) ? +g('ret') : .9, st: mins(g('st')).join(' '), rs: mins(g('rs')).join(' '), max: num('max', 1, 36500, 36500), ord: g('ord') === 'rnd' ? 'rnd' : 'add', bury: fd.get('bury') ? 1 : 0, tts: TTS.some(t => t[0] === g('tts')) ? g('tts') : '', tta: fd.get('tta') ? 1 : 0, tol: ['e', 'n', 'f'].includes(g('tol')) ? g('tol') : 'n' };
  const icon = hHas(g('icon')) ? g('icon') : '', color = GCOL.some(c => c[0] === g('color')) ? g('color') : 'azure', desc = g('desc').slice(0, 400);
  if (d) Object.assign(d, { name, icon, color, desc, opt }); else { d = { id: uid(), name, icon, color, desc, opt, cr: Date.now() }; S.decks.push(d); }
  save('decks');
  if (route() !== 'estudos') goHash('estudos'); else { closeLayer(); render(); }
  toast(id ? 'Baralho salvo' : `Baralho “${name}” criado. Agora é só adicionar cartões.`);
}

export function sDeckDel(id) {
  const i = S.decks.findIndex(d => d.id === id); if (i < 0) return;
  const d = S.decks[i], ns = S.cards.filter(n => n.deck === id);
  S.decks.splice(i, 1); S.cards = S.cards.filter(n => n.deck !== id); save('decks'); save('cards'); closeLayer();
  if (ui.cdk === id) ui.cdk = '';
  if (ui.estDeck === id) { ui.estDeck = ''; if (ui.est === 'deck') ui.est = 'hub'; }
  render(); buzz(12);
  toast(`Baralho excluído${ns.length ? ` com ${ns.length} ${pl(ns.length, 'nota')}` : ''}`, () => { S.decks.splice(i, 0, d); S.cards.push(...ns); save('decks'); save('cards'); render(); });
}

export function sMore(k) {
  const ids = k === 'all' ? allIds() : [k], a3 = sQueue(ids, 3).R.length, a7 = sQueue(ids, 7).R.length;
  let left = 0; const day = sday();
  for (const n of S.cards) { if (!ids.includes(n.deck)) continue; for (const c of n.c || []) if (!c.susp && !c.st && !(c.bur && c.bur >= day)) left++; }
  const q = sCnt(ids); left = Math.max(0, left - q.nw);
  $('#layer').innerHTML = sheet(`<h2>Estudar mais</h2><p class="meta m0">Para hoje, quando você quer adiantar. Os limites dos outros dias continuam iguais.</p>
  <div class="est-opt-lista">${[['n10', 'plus', 'Mais 10 cartões novos hoje', left], ['n20', 'plus', 'Mais 20 cartões novos hoje', left], ['a3', 'trend', 'Adiantar revisões dos próximos 3 dias', a3], ['a7', 'trend', 'Adiantar revisões da próxima semana', a7]].map(([x, i, l, n]) => `<button class="est-opt-it" type="button" data-act="smorex" data-k="${esc(k)}" data-x="${x}" ${n ? '' : 'disabled'}>${ic(i, 'est-svg est-svg-18')}<span class="est-opt-tx">${l}</span><span class="est-opt-sub num">${n}</span></button>`).join('')}</div>
  <p class="meta m0">Revisar antes da hora conta, mas o intervalo cresce menos.</p><div class="btns"><span class="sp"></span><button type="button" class="btn" data-act="close">Fechar</button></div>`, 'Estudar mais', 'div', '', 'est-dlg est-opt-dlg');
}

export function sMoreGo(k, x) {
  const ids = k === 'all' ? allIds() : [k], day = sday();
  if (x === 'n10' || x === 'n20') {
    for (const id of ids) { const d = S.decks.find(y => y.id === id); if (!d) continue; if (!d.td || d.td.d !== day) d.td = { d: day, n: 0, r: 0, xn: 0 }; d.td.xn = (d.td.xn || 0) + (x === 'n10' ? 10 : 20); }
    save('decks'); sOpen(k);
  } else sOpen(k, x === 'a3' ? 3 : 7);
}

export function sExport(id) {
  const d = S.decks.find(x => x.id === id); if (!d) return;
  const q = v => /[\t\n"]/.test(v) ? '"' + v.replace(/"/g, '""') + '"' : v;
  const rows = S.cards.filter(n => n.deck === id).map(n => [n.f, n.b || '', (n.tags || []).join(' ')].map(q).join('\t'));
  dl('#separator:tab\n#html:false\n#tags column:3\n' + rows.join('\n') + '\n', (d.name.replace(/[\\/:*?"<>|]+/g, ' ').trim() || 'baralho') + '.txt');
  closeLayer();
  toast(`${rows.length} ${pl(rows.length, 'nota exportada', 'notas exportadas')}. O arquivo abre no Anki também.`);
}

export function dl(txt, name) { const a = document.createElement('a'); a.href = URL.createObjectURL(new Blob([txt], { type: 'text/plain;charset=utf-8' })); a.download = name; document.body.appendChild(a); a.click(); setTimeout(() => { URL.revokeObjectURL(a.href); a.remove(); }, 800); }

export function sExample() {
  const d = { id: uid(), name: 'Exemplo: inglês do dia a dia', icon: 'idioma', color: 'azure', desc: 'Um baralho para conhecer os tipos de cartão. Pode apagar quando quiser.', opt: { tts: 'en-US' }, cr: Date.now() };
  const N = [['r', 'to look forward to', 'estar ansioso por (algo bom)'], ['r', 'to figure out', 'descobrir, entender'], ['r', 'to run out of', 'ficar sem (acabar o estoque de)'], ['r', 'to get along with', 'dar-se bem com'], ['r', 'to give up', 'desistir'], ['r', 'to catch up', 'colocar em dia; alcançar'],
    ['b', 'I miss you.', 'Estou com saudade de você.'], ['b', 'Actually, I was just leaving.', '**Na verdade**, eu já estava saindo.\n*Actually* = na verdade (não é “atualmente”, que é *currently*).'],
    ['y', 'Past tense of *go*', 'went'], ['y', 'Past tense of *buy*', 'bought'], ['y', 'Past participle of *write*', 'written'],
    ['c', 'I {{c1::have been}} working here {{c2::since}} 2020.', 'Present perfect continuous; *since* + o ponto em que começou.'], ['c', 'She is good {{c1::at}} math.', 'Depois de *good* e *bad* vem *at*.'], ['c', 'We are looking forward {{c1::to seeing::to + verbo}} you.', 'Depois de *look forward to* o verbo vem com -ing.']];
  const now = Date.now(); S.decks.push(d); N.forEach(([t, f, b], i) => S.cards.push(nCards({ id: uid(), deck: d.id, t, f, b, tags: ['exemplo'], cr: now + i })));
  save('decks'); save('cards'); ui.est = 'hub'; render(); toast('Baralho de exemplo criado. Toque em Revisar agora para experimentar.');
}

/* ---------- adicionar e editar cartões ---------- */
export function openCardForm(nid, op = {}) {
  if (!S.decks.length) { openDeckForm(); toast('Crie um baralho primeiro'); return; }
  const n = nid ? S.cards.find(x => x.id === nid) : null; if (nid && !n) return;
  const ds = S.decks.slice().sort((a, b) => a.name.localeCompare(b.name, 'pt-BR', { sensitivity: 'base' }));
  const dk = n ? n.deck : [op.deck, ui.est === 'deck' ? ui.estDeck : '', ui.ldeck, route() === 'estudos' ? ui.cdk : ''].find(x => x && S.decks.some(d => d.id === x)) || ds[0].id;
  const t = n ? n.t || 'b' : ['b', 'r', 'y', 'c'].includes(op.t) ? op.t : ui.lt || 'b';
  if (!n) ui.cadd = 0;
  const rd = (v, l) => `<label><input type="radio" name="t" value="${v}"${t === v ? ' checked' : ''}>${l}</label>`;
  const cs = n ? n.c || [] : [], allS = cs.length && cs.every(c => c.susp);
  const info = n ? `<div class="cinfo"><span class="cst ${nState(n)[1]}">${nState(n)[0]}</span><span class="meta num">${cs.length} ${pl(cs.length, 'cartão', 'cartões')} · ${cs.reduce((s, c) => s + (c.reps || 0), 0)} ${pl(cs.reduce((s, c) => s + (c.reps || 0), 0), 'revisão', 'revisões')}</span><span class="sp"></span><button type="button" class="btn sm" data-act="cflag" data-id="${esc(n.id)}">${ic('hoje')}${n.fl ? 'Desmarcar' : 'Marcar'}</button><button type="button" class="btn sm" data-act="csusp" data-id="${esc(n.id)}">${allS ? 'Retomar' : 'Suspender'}</button><button type="button" class="btn sm" data-act="cforget" data-id="${esc(n.id)}">Recomeçar</button><button type="button" class="btn sm" data-act="cinfo" data-id="${esc(n.id)}">Detalhes</button></div>` : '';
  $('#layer').innerHTML = sheet(`<h2>${n ? 'Editar cartão' : 'Adicionar cartões'}</h2>
  <div class="hrow2"><label for="f-deck">Baralho<select id="f-deck" name="deck">${ds.map(d => `<option value="${esc(d.id)}"${d.id === dk ? ' selected' : ''}>${esc(d.name)}</option>`).join('')}</select></label><label for="f-tags">Etiquetas (opcional)<input id="f-tags" name="tags" type="text" value="${esc((n && n.tags || op.tags || []).join(' '))}" placeholder="verbos unidade-3" autocomplete="off"></label></div>
  <fieldset><legend>Tipo</legend><div class="seg cseg">${rd('b', 'Básico')}${rd('r', 'Ida e volta')}${rd('y', 'Digitar')}${rd('c', 'Omissão')}</div><p class="cty"><span class="hb">Você vê a frente e tenta lembrar o verso.</span><span class="hr">Vira dois cartões: frente → verso e verso → frente. Ótimo para vocabulário.</span><span class="hy">Você digita a resposta. Acento, maiúscula e erros pequenos de digitação são aceitos; para aceitar mais de uma resposta, separe com / ou ; no verso.</span><span class="hc">Esconda partes do texto: cada {{c1::…}} vira um cartão. Selecione a palavra e toque em Omitir.</span></p></fieldset>
  <label for="f-front"><span><span class="lf-n">Frente</span><span class="lf-c">Texto com as partes escondidas</span></span><textarea id="f-front" name="f" rows="3" maxlength="4000" placeholder="Ex.: Qual nervo inerva o músculo deltoide?">${esc(n ? n.f : '')}</textarea></label>
  <div class="czbar"><button type="button" class="btn sm" data-act="czwrap">[…] Omitir a seleção</button><button type="button" class="btn sm" data-act="czwrap" data-same="1">Mesma omissão</button><span class="meta">Ctrl+Shift+C</span></div>
  <label for="f-back"><span><span class="lb-n">Verso</span><span class="lb-y">Resposta (o que você vai digitar)</span><span class="lb-c">Extra, aparece na resposta (opcional)</span></span><textarea id="f-back" name="b" rows="3" maxlength="4000" placeholder="Ex.: Nervo axilar (C5–C6)">${esc(n ? n.b || '' : '')}</textarea></label>
  <p class="meta tight">Use **negrito** e *itálico* para destacar. ${n ? '' : 'Ctrl+Enter adiciona e já abre o próximo.'}</p>
  ${info}
  <div class="btns">${n ? `<button type="button" class="btn danger" data-act="cdel" data-id="${esc(n.id)}">Excluir</button>` : '<span class="cadd" aria-live="polite"></span>'}<span class="sp"></span><button type="button" class="btn" data-act="close">${n ? 'Cancelar' : 'Fechar'}</button><button class="btn pri">${n ? 'Salvar' : 'Adicionar'}</button></div>`, n ? 'Editar cartão' : 'Adicionar cartões', 'form', `data-form="card" data-id="${esc(n ? n.id : '')}"`, 'est-dlg est-form-dlg');
  setTimeout(() => { const el = $('#f-front'); el && matchMedia('(pointer:fine)').matches && el.focus(); }, 40);
}

export function czWrap(same) {
  const ta = $('#f-front'); if (!ta) return;
  const r = $('form[data-form=card] input[name=t][value=c]'); if (r && !r.checked) { r.checked = true; }
  const ns = czN(ta.value), k = same ? (ns.length ? ns[ns.length - 1] : 1) : (ns.length ? ns[ns.length - 1] + 1 : 1);
  const a = ta.selectionStart, b = ta.selectionEnd, sel = ta.value.slice(a, b), ins = `{{c${k}::${sel}}}`;
  ta.setRangeText(ins, a, b, 'end'); if (!sel) ta.setSelectionRange(a + ins.length - 2, a + ins.length - 2); ta.focus();
}

export function sCardSave(f) {
  const fd = new FormData(f), t = ['b', 'r', 'y', 'c'].includes(fd.get('t')) ? fd.get('t') : 'b', fr = String(fd.get('f') || '').trim(), bk = String(fd.get('b') || '').trim();
  const deck = S.decks.some(d => d.id === fd.get('deck')) ? fd.get('deck') : S.decks[0].id;
  const tags = [...new Set(String(fd.get('tags') || '').split(/[\s,]+/).map(x => x.replace(/^#/, '').slice(0, 30)).filter(Boolean))].slice(0, 12);
  if (!fr) { toast(t === 'c' ? 'Escreva o texto e esconda uma parte' : 'Escreva a frente do cartão'); f.querySelector('#f-front').focus(); return; }
  if (t === 'c' && !czN(fr).length) { toast('Selecione a palavra a esconder e toque em “Omitir a seleção”'); f.querySelector('#f-front').focus(); return; }
  if (t !== 'c' && !bk) { toast(t === 'y' ? 'Escreva a resposta que você vai digitar' : 'Escreva o verso do cartão'); f.querySelector('#f-back').focus(); return; }
  const id = f.dataset.id;
  if (id) {
    const n = S.cards.find(x => x.id === id); if (!n) return;
    Object.assign(n, { t, f: fr, b: bk, deck, tags, md: Date.now() }); nCards(n); save('cards', 1500); closeLayer();
    if (SQ) { if (SQ.cur && SQ.cur[0] === n && !n.c.includes(SQ.cur[1])) sNext(); else sRender(); } else render();
    toast('Cartão salvo'); return;
  }
  const dup = S.cards.some(x => x.deck === deck && norm(plain(x.f)) === norm(plain(fr)));
  const n = nCards({ id: uid(), deck, t, f: fr, b: bk, tags, cr: Date.now() });
  S.cards.push(n); ui.ldeck = deck; ui.lt = t; save('cards', 1500);
  f.querySelector('#f-front').value = ''; f.querySelector('#f-back').value = ''; f.querySelector('#f-front').focus();
  ui.cadd = (ui.cadd || 0) + 1; const k = f.querySelector('.cadd'); if (k) k.textContent = `${ui.cadd} ${pl(ui.cadd, 'cartão adicionado', 'cartões adicionados')}`;
  if (!SQ) render(); buzz(6);
  toast(dup ? 'Adicionado. Já havia um cartão com essa frente neste baralho.' : `Cartão adicionado${n.c.length > 1 ? ` (${n.c.length} cartões)` : ''}`, () => { S.cards = S.cards.filter(x => x !== n); save('cards'); ui.cadd = Math.max(0, (ui.cadd || 1) - 1); const kk = $('.cadd'); if (kk) kk.textContent = ui.cadd ? `${ui.cadd} ${pl(ui.cadd, 'cartão adicionado', 'cartões adicionados')}` : ''; if (!SQ) render(); });
}

export function cAct(a, id) {
  const n = S.cards.find(x => x.id === id); if (!n) return;
  const old = JSON.stringify(n), back = () => { const o = JSON.parse(old), i = S.cards.indexOf(n); if (i >= 0) { for (const k of Object.keys(n)) delete n[k]; Object.assign(n, o); } save('cards'); SQ ? sRender() : render(); };
  if (a === 'cflag') { n.fl = n.fl ? 0 : 1; if (!n.fl) delete n.fl; save('cards'); toast(n.fl ? 'Cartão marcado' : 'Marca tirada', back); }
  else if (a === 'csusp') { const all = (n.c || []).every(c => c.susp); for (const c of n.c || []) { if (all) delete c.susp; else c.susp = 1; } save('cards'); toast(all ? 'Cartão de volta aos estudos' : 'Cartão suspenso: não aparece até você retomar', back); }
  else if (a === 'cforget') { const now = Date.now(), hx = (n.c || []).filter(c => c.reps || c.st).map(c => hAdd(n, c, 0, now)); n.c = (n.c || []).map(c => ({ o: c.o, st: 0, due: 0 })); save('cards'); if (hx.length) save('hist'); toast('O cartão voltou a ser novo', () => { hx.reverse().forEach(hRm); if (hx.length) save('hist'); back(); }); }
  else if (a === 'cdel') { const i = S.cards.indexOf(n); S.cards.splice(i, 1); save('cards'); buzz(12); toast('Cartão excluído', () => { S.cards.splice(i, 0, n); save('cards'); SQ ? sRender() : render(); }); }
  closeLayer();
  if (SQ) { if (SQ.cur && SQ.cur[0] === n && (a !== 'cflag')) sNext(); else sRender(); } else render();
}

export function sInfo(nid, o) {
  const n = S.cards.find(x => x.id === nid); if (!n) return;
  const cs = o != null ? (n.c || []).filter(c => c.o === o) : n.c || [], d = deckOf(n), now = Date.now(), dt = ts => ts ? fdy(ymd(new Date(ts))) : '—';
  const rows = c => {
    const st = c.st || 0, el = c.last ? Math.max(0, ddiff(sday(c.last), sday(now))) : 0;
    return [['Situação', c.susp ? 'suspenso' : ['novo', 'aprendendo', 'em revisão', 'reaprendendo'][st]], ['Próxima vez', !st ? 'quando chegar a vez dele' : st === 2 ? `${fdy(sday(c.due))} (${(() => { const k = ddiff(sday(now), sday(c.due)); return k <= 0 ? 'hoje' : k === 1 ? 'amanhã' : 'em ' + k + ' dias'; })()})` : c.due <= now ? 'agora' : 'em ' + mLbl((c.due - now) / MINMS)],
      ['Intervalo', st === 2 ? dLbl(c.ivl || 1) : '—'], ['Estabilidade', c.s ? `${dLbl(c.s)} (tempo até a chance de lembrar cair para 90%)` : '—'], ['Dificuldade', c.d ? Math.round((c.d - 1) / 9 * 100) + '%' : '—'], ['Chance de lembrar agora', c.s && st ? Math.round(fR(el, c.s) * 100) + '%' : '—'], ['Revisões', c.reps || 0], ['Esquecimentos', c.lap || 0], ['Primeira revisão', dt(c.fr)], ['Última revisão', dt(c.last)]];
  };
  $('#layer').innerHTML = sheet(`<h2>Detalhes do cartão</h2><div class="pinfo"><div class="prow"><span>Baralho</span><span>${esc(d ? d.name : '—')}</span></div><div class="prow"><span>Tipo</span><span>${TYL[n.t] || 'Básico'}</span></div><div class="prow"><span>Criado em</span><span>${dt(n.cr)}</span></div></div>
  ${cs.map(c => `${cs.length > 1 || n.c.length > 1 ? `<h3 class="sh">${n.t === 'c' ? 'Omissão ' + c.o : n.t === 'r' ? (c.o ? 'Verso → frente' : 'Frente → verso') : 'Cartão'}</h3>` : ''}<div class="pinfo">${rows(c).map(([k, v]) => `<div class="prow"><span>${k}</span><span class="num">${esc(String(v))}</span></div>`).join('')}</div>${hHist(n, c)}`).join('')}
  <div class="btns"><span class="sp"></span><button type="button" class="btn pri" data-act="close">Fechar</button></div>`, 'Detalhes do cartão', 'div', '', 'sinfo est-dlg');
}

// o que este arquivo executa ao abrir o app, na ordem original (chamado pelo main.js)
export function __init_estudos_baralho() {

}
