// Minha Vida · estudos-sessao (Vidro 2 · revisão em modo foco).
import { $, addDays, esc, norm, pl } from './base.js';
import { ic, S } from './identidade.js';
import { px } from './k98-icones.js';
import { flushSaves, save } from './armazenamento.js';
import { buzz } from './ajudantes.js';
import { CZ, czR, deckOf, dOpt, dstart, fmt, MINMS, mLbl, plain, sched, sday, SGR, sPrev } from './estudos-fsrs.js';
import { hAdd, hRm, hTrim } from './estudos-historico.js';
import { allIds, sMix, sQueue } from './estudos-fila.js';
import { sWr, sWrToggle } from './estudos-estatisticas.js';
import { openCardForm, sInfo } from './estudos-baralho.js';
import { render } from './zzz.js';
import { closeLayer, popHist, pushHist, sheet, syncChromeInert, toast } from './dialogos.js';
import { ACOES } from './acoes.js';

const IC_X = '<svg class="est-svg" viewBox="0 0 24 24" aria-hidden="true"><path d="M6.5 6.5l11 11M17.5 6.5l-11 11"/></svg>';
const IC_MORE = '<svg class="est-svg" viewBox="0 0 24 24" aria-hidden="true"><circle cx="6" cy="12" r="1.4" fill="currentColor" stroke="none"/><circle cx="12" cy="12" r="1.4" fill="currentColor" stroke="none"/><circle cx="18" cy="12" r="1.4" fill="currentColor" stroke="none"/></svg>';

/* ---------- sessão de estudo ---------- */
export let SQ = null;
export function sOpen(k, ahead) {
  const ids = k === 'all' ? allIds() : [k], q = sQueue(ids, ahead);
  if (!q.L.length && !q.R.length && !q.N.length) {
    toast(ahead ? 'Nenhuma revisão para adiantar nesses dias.' : 'Nada para estudar agora. Volte mais tarde ou use “Estudar mais”.');
    return;
  }
  const dk = k === 'all' ? null : S.decks.find(d => d.id === k);
  closeLayer();
  SQ = { k, ids, title: dk ? dk.name : 'Todos os baralhos', L: q.L, M: sMix(q.R, q.N), cur: null, shown: false, t0: 0, done: 0, ok: 0, ms: 0, undo: [], typed: '' };
  let el = $('#study');
  if (!el) { el = document.createElement('div'); el.id = 'study'; document.body.appendChild(el); }
  document.documentElement.classList.add('studying');
  syncChromeInert();
  /* o voltar do celular fecha o estudo em vez de sair da página (reaproveita entrada de folha se veio de uma) */
  pushHist({ study: 1 }, true);
  sNext();
}
const sLive = x => { const n = S.cards.includes(x[0]) ? x[0] : null; return n && (n.c || []).includes(x[1]) && !x[1].susp && !(x[1].bur && x[1].bur >= sday()); };
export function sNext() {
  if (!SQ) return;
  const now = Date.now(); SQ.L = SQ.L.filter(sLive); SQ.M = SQ.M.filter(sLive); SQ.L.sort((a, b) => a[1].due - b[1].due);
  let x = null;
  if (SQ.L.length && SQ.L[0][1].due <= now) x = SQ.L.shift();
  else if (SQ.M.length) x = SQ.M.shift();
  else if (SQ.L.length && (SQ.force || SQ.L[0][1].due <= now + 20 * MINMS)) x = SQ.L.shift();
  SQ.cur = x; SQ.shown = false; SQ.t0 = now; SQ.typed = ''; SQ.tv = null;
  sRender();
  if (x && sSide(x) === 'q' && dOpt(deckOf(x[0])).tta) setTimeout(() => sSay(), 250);
  if (!x && SQ.done) { buzz([10, 40, 10]); }
}
const sSide = x => x[0].t === 'r' && x[1].o === 1 ? 'a' : 'q';
function sQA(n, c) {
  if (n.t === 'c') return [czR(n.f, c.o, 0), czR(n.f, c.o, 1) + (n.b ? `<div class="sx">${fmt(n.b)}</div>` : '')];
  const rv = n.t === 'r' && c.o === 1; return [fmt(rv ? n.b : n.f), fmt(rv ? n.f : n.b)];
}

/* ---------- resposta digitada: confere com tolerância ----------
   e: exata (só ignora maiúsculas, como no Anki); n: normal (acento, pontuação, alternativas e erros pequenos);
   f: flexível (também ordem das palavras, artigos e alternativas com "ou"). A nota sugerida é só uma sugestão. */
const tyN = s => norm(s).replace(/['’`´]/g, '').replace(/[^\p{L}\p{N}]+/gu, ' ').trim();
const TYSTOP = new Set('o a os as um uma uns umas the an to el la los las un una le les une'.split(' '));
const tyS = s => { const r = s.split(' ').filter(w => !TYSTOP.has(w)).join(' '); return r || s; };
function tyDist(a, b, max) {
  if (Math.abs(a.length - b.length) > max) return max + 1;
  a = a.slice(0, 200); b = b.slice(0, 200); const m = a.length, n = b.length; let p2 = null, p = Array.from({ length: n + 1 }, (_, j) => j);
  for (let i = 1; i <= m; i++) {
    const c = [i]; let lo = i;
    for (let j = 1; j <= n; j++) { let v = Math.min(p[j] + 1, c[j - 1] + 1, p[j - 1] + (a[i - 1] === b[j - 1] ? 0 : 1)); if (i > 1 && j > 1 && a[i - 1] === b[j - 2] && a[i - 2] === b[j - 1]) v = Math.min(v, p2[j - 2] + 1); c[j] = v; if (v < lo) lo = v; }
    if (lo > max) return max + 1; p2 = p; p = c;
  }
  return p[n];
}
function tyW(a, b, f) {
  if (a === b) return true; if (/\d/.test(a + b)) return false;
  const n = b.length;
  if (n <= 4) return a.length === n && tyDist(a, b, 1) === 1 && [...a].sort().join('') === [...b].sort().join('');
  const k = n <= 7 ? 1 : n <= 11 ? 2 : Math.round(n * (f ? .22 : .18)); return tyDist(a, b, k) <= k;
}
function tyNear(t, e, f) {
  if (!t || !e) return false; if (t === e || t.replace(/ /g, '') === e.replace(/ /g, '')) return true;
  const T = t.split(' '), E = e.split(' '); return T.length === E.length && E.every((w, i) => tyW(T[i], w, f));
}
function tyAlts(raw, f) {
  const E = raw.trim().replace(/\s+/g, ' '), out = [E];
  const add = s => { s = String(s).trim().replace(/\s+/g, ' ').replace(/^[\s,;/.]+|[\s,;/.]+$/g, ''); if (s && tyN(s).length >= 2 && !out.includes(s)) out.push(s); };
  const lines = raw.split('\n').map(x => x.trim()).filter(Boolean); if (lines.length > 1) add(lines[0]);
  for (const base of out.slice()) {
    add(base.replace(/\s*\([^)]*\)\s*/g, ' '));
    const parts = base.split(/\s*;\s*|,\s+/); if (parts.length > 1) parts.forEach(x => { add(x); add(x.replace(/\s*\([^)]*\)\s*/g, ' ')); });
    const sl = base.split(/\s*\/\s*/); if (sl.length > 1 && sl.every(x => !/\d/.test(x) && (x.match(/\p{L}/gu) || []).length >= 2)) sl.forEach(add);
    if (f) { const ou = base.split(/\s+(?:ou|or)\s+/i); if (ou.length > 1) ou.forEach(add); }
  }
  for (const a of out.slice()) if (/^to\s+\S/i.test(a)) add(a.replace(/^to\s+/i, ''));
  return out;
}
function tyJudge(typed, raw, mode) {
  const T = String(typed || '').trim().replace(/\s+/g, ' '), E = String(raw || '').trim().replace(/\s+/g, ' ');
  if (!T) return { k: 'empty', alt: E, sug: 1 };
  if (T.toLowerCase() === E.toLowerCase()) return { k: 'ok', alt: E, sug: 3 };
  if (mode === 'e') return { k: 'no', alt: E, sug: 1 };
  const f = mode === 'f', alts = tyAlts(String(raw || ''), f), tn = tyN(T);
  for (const a of alts) { const an = tyN(a); if (an && (an === tn || an.replace(/ /g, '') === tn.replace(/ /g, ''))) return { k: 'ok2', alt: a, sug: 3, why: tyN(E) === an ? 'acc' : 'alt' }; }
  if (f) for (const a of alts) { const x = tyS(tyN(a)), y = tyS(tn), srt = s => s.split(' ').sort().join(' '); if (x && (x === y || srt(x) === srt(y))) return { k: 'ok2', alt: a, sug: 3, why: 'ord' }; }
  let best = E, bd = 1e9;
  for (const a of alts) { const an = tyN(a); if (tyNear(tn, an, f) || (f && tyNear(tyS(tn), tyS(an), f))) return { k: 'typo', alt: a, sug: 3 }; const d = tyDist(tn, an, 80); if (d < bd) { bd = d; best = a; } }
  return { k: 'no', alt: best, sug: 1 };
}
function tyDiff(T, E, lbl) {
  const a = [...T.slice(0, 300)], b = [...E.slice(0, 300)], m = a.length, k = b.length, D = Array.from({ length: m + 1 }, () => new Uint16Array(k + 1));
  for (let i = m - 1; i >= 0; i--) for (let j = k - 1; j >= 0; j--) D[i][j] = a[i].toLowerCase() === b[j].toLowerCase() ? D[i + 1][j + 1] + 1 : Math.max(D[i + 1][j], D[i][j + 1]);
  let i = 0, j = 0, top = '', bot = '';
  while (i < m || j < k) {
    if (i < m && j < k && a[i].toLowerCase() === b[j].toLowerCase()) { top += `<span class="ok">${esc(a[i])}</span>`; bot += `<span class="ok">${esc(b[j])}</span>`; i++; j++; }
    else if (j < k && (i >= m || D[i][j + 1] >= D[i + 1][j])) { bot += `<span class="miss">${esc(b[j])}</span>`; j++; }
    else { top += `<span class="bad">${esc(a[i])}</span>`; i++; }
  }
  return `<div class="tyl">Você digitou</div><div class="est-rev-resposta">${top}</div><div class="tyl">${lbl}</div><div class="est-rev-resposta">${bot}</div>`;
}
function tyCmp(typed, exp, v) {
  const T = String(typed || '').trim().replace(/\s+/g, ' '), E = String(exp || '').trim().replace(/\s+/g, ' ');
  v = v || tyJudge(T, exp, 'n');
  if (v.k === 'empty') return `<div class="tyc"><span class="tyl">Você não digitou nada. A resposta:</span><div class="est-rev-resposta">${esc(E)}</div></div>`;
  if (v.k === 'ok') return `<div class="tyc"><div class="tyok">${ic('tarefas')}<span>${esc(E)}</span></div></div>`;
  const full = v.alt !== E ? `<div class="tyl">Resposta completa</div><div class="tyf">${esc(E)}</div>` : '';
  if (v.k === 'ok2') return `<div class="tyc"><div class="tyok">${ic('tarefas')}<span>${esc(T)}</span></div><p class="tyv">${v.why === 'alt' ? 'Certo: é uma das respostas aceitas.' : v.why === 'ord' ? 'Certo: só mudou a ordem ou os artigos.' : 'Certo: só mudou acento, maiúscula ou pontuação.'}</p>${v.why === 'acc' ? `<div class="tyl">Escrita certa</div><div class="tyf">${esc(v.alt)}</div>` : ''}${full}</div>`;
  if (v.k === 'typo') return `<div class="tyc"><p class="tyv q">Quase! Parece só um erro de digitação, então conta como certo.</p>${tyDiff(T, v.alt, v.alt === E ? 'Resposta certa' : 'Resposta aceita')}${full}</div>`;
  return `<div class="tyc"><p class="tyv no">Não bateu com a resposta.</p>${tyDiff(T, v.alt, v.alt === E ? 'Resposta certa' : 'Resposta mais parecida')}${full}</div>`;
}

const SLBL = ['Errei', 'Difícil', 'Bom', 'Fácil'];
const SCLS = ['errei', 'dificil', 'bom', 'facil'];

export function sRender() {
  const el = $('#study'); if (!el || !SQ) return;
  if (!SQ.cur) { el.innerHTML = sDoneHTML(); return; }
  const [n, c] = SQ.cur, dk = deckOf(n) || {}, o = dOpt(dk), [q, a] = sQA(n, c), st = c.st || 0, ty = n.t === 'y', wr = !ty && sWr(), mine = !ty && String(SQ.typed || '').trim();
  const cnt = { nw: SQ.M.filter(x => !x[1].st).length, lr: SQ.L.length, rv: SQ.M.filter(x => x[1].st === 2).length }, cur = st === 0 ? 'nw' : st === 2 ? 'rv' : 'lr'; cnt[cur]++;
  const tot = SQ.done + cnt.nw + cnt.lr + cnt.rv, step = Math.min(tot, SQ.done + 1), pct = tot ? SQ.done / tot * 100 : 0, pv = SQ.shown ? sPrev(c, Date.now(), o) : null;

  const versoHtml = SQ.shown ? `
    <div class="est-rev-div" aria-hidden="true"></div>
    <div class="est-rev-verso">
      ${ty
        ? tyCmp(SQ.typed, plain(n.b), SQ.tv)
        : `${mine ? `<div class="est-rev-escrito"><span class="tag bl">Você escreveu</span><p class="est-rev-escrito-txt">${esc(mine)}</p></div>` : ''}<span class="est-rev-verso-rotulo">Resposta</span><div class="est-rev-resposta sa">${a}</div>`}
    </div>` : '';

  const virou = !!SQ.virou; SQ.virou = 0;
  const wrOn = !!sWr();
  const rodapeHtml = SQ.shown
    ? `<div class="est-rev-notas sans" role="group" aria-label="Avaliar resposta">${SGR.map((_, i) => `<button type="button" class="sgb est-nota-btn ${SCLS[i]}${SQ.tv && SQ.tv.sug === i + 1 ? ' sug' : ''}" data-act="sans" data-g="${i + 1}" aria-label="${SLBL[i]}, volta em ${pv[i]}${SQ.tv && SQ.tv.sug === i + 1 ? ', sugerido' : ''}"><span class="kbd" aria-hidden="true">${i + 1}</span><span class="est-nota-lb lb">${SLBL[i]}</span><span class="est-nota-iv iv num">${pv[i]}</span></button>`).join('')}</div>`
    : `<button type="button" class="est-btn-mostrar sshow" data-act="sshow">Mostrar resposta</button>`;
  const utilHtml = `<div class="est-rev-utils">
      <button type="button" class="btn" data-act="sundo"${SQ.undo.length ? '' : ' disabled'} aria-label="Desfazer a última resposta" title="Desfazer (Z)">${px('left', 16)}<span>Desfazer</span></button>
      <button type="button" class="btn${wrOn ? ' on' : ''}" data-act="estwr" aria-pressed="${wrOn}" title="Escrever a resposta antes de ver (W)"><span>Escrever</span></button>
      ${o.tts && 'speechSynthesis' in window ? `<button type="button" class="btn sq" data-act="estsay" aria-label="Ouvir o cartão" title="Ouvir (R)">${px('voice', 16)}</button>` : ''}
      <button type="button" class="btn sq" data-act="smenu" aria-label="Ações do cartão" title="Ações do cartão">${IC_MORE}</button>
      <span class="grow"></span>
      <button type="button" class="btn" data-act="sclose">Fechar</button>
    </div>`;

  el.innerHTML = `<div class="stdy est-rev" role="dialog" aria-modal="true" aria-label="Revisão · ${esc(SQ.title)}" tabindex="-1">
    <section class="win est-sess">
      <div class="bar"><span>SESSAO.FSRS · estudando</span><button type="button" class="wb" data-act="sclose" aria-label="Fechar revisão" title="Fechar (Esc)"></button></div>
      <div class="bd est-sess-bd">
        <header class="est-rev-topo">
          <span class="est-rev-cont" aria-hidden="true">${String(step).padStart(2, '0')}/${tot}</span>
          <div class="pbar est-rev-prog" role="progressbar" aria-label="Progresso da revisão" aria-valuenow="${Math.round(pct)}" aria-valuemin="0" aria-valuemax="100" aria-valuetext="Cartão ${step} de ${tot}">
            <span class="est-rev-prog-fill" style="width:${pct.toFixed(1)}%"></span>
          </div>
          <span class="est-rev-chips" aria-hidden="true"><span class="tag bl">${cnt.nw}</span><span class="tag am">${cnt.lr}</span><span class="tag">${cnt.rv}</span></span>
        </header>
        <div class="est-rev-corpo sbody" aria-label="Cartão em revisão">
          <article class="sface est-rev-card${SQ.shown ? ' on' : ''}${virou ? ' is-virando' : ''}">
            <p class="est-rev-baralho"><span class="tag">${esc(dk.name || SQ.title)} · ${['novo', 'aprendendo', 'revisão', 'reaprendendo'][st] || 'novo'}${n.fl ? ' · marcado' : ''}</span></p>
            <div class="est-rev-frente sq">${q}</div>
            ${(ty || wr) && !SQ.shown ? `<input type="text" id="sty" class="sty est-rev-input fld" placeholder="${ty ? 'Digite a resposta' : 'Escreva a sua resposta'}" autocomplete="off" autocapitalize="off" spellcheck="false" aria-label="Sua resposta" enterkeyhint="done">` : ''}
            ${versoHtml}
          </article>
        </div>
        <footer class="est-rev-rodape sfoot">
          ${SQ.shown ? '<p class="est-rev-legenda">Você escolhe a nota. Cada botão mostra quando o card volta.</p>' : ''}
          ${rodapeHtml}
          ${utilHtml}
        </footer>
      </div>
    </section>
  </div>`;

  if ((ty || wr) && !SQ.shown) setTimeout(() => { const i = $('#sty'); i && i.focus(); }, 30);
  else { const s = el.querySelector('.stdy'); s && s.focus({ preventScroll: true }); }
}

function sDoneHTML() {
  const now = Date.now(), nx = SQ.L.length ? Math.min(...SQ.L.map(x => x[1].due)) : 0, acc = SQ.done ? Math.round(SQ.ok / SQ.done * 100) : 0, mn = Math.max(1, Math.round(SQ.ms / 6e4));
  const day = sday(), a = dstart(addDays(day, 1)), b = dstart(addDays(day, 2)); let tm = 0;
  for (const n of S.cards) { if (!SQ.ids.includes(n.deck)) continue; for (const c of n.c || []) if (!c.susp && c.st === 2 && c.due >= a && c.due < b) tm++; }
  const resumo = SQ.done ? `${SQ.done} ${pl(SQ.done, 'resposta')} · ${acc}% de acertos · ${mn} min` : '';
  const prox = `${nx ? `${SQ.L.length} ${pl(SQ.L.length, 'cartão em aprendizado volta', 'cartões em aprendizado voltam')} em ${mLbl(Math.max(0, (nx - now) / MINMS))}. ` : ''}${tm ? `Amanhã: ${tm} ${pl(tm, 'revisão', 'revisões')}.` : 'Amanhã tem pouco ou nada para revisar.'}`;

  return `<div class="stdy est-rev" role="dialog" aria-modal="true" aria-label="Revisão concluída" tabindex="-1">
    <section class="win est-sess">
      <div class="bar"><span>SESSAO.FSRS · fim</span><button type="button" class="wb" data-act="sclose" aria-label="Fechar revisão"></button></div>
      <div class="bd est-sess-bd">
        <header class="est-rev-topo">
          <div class="pbar est-rev-prog" role="progressbar" aria-label="Revisão concluída" aria-valuenow="100" aria-valuemin="0" aria-valuemax="100">
            <span class="est-rev-prog-fill" style="width:100%"></span>
          </div>
          ${SQ.undo.length ? `<button type="button" class="btn" data-act="sundo" aria-label="Desfazer a última resposta" title="Desfazer (Z)">${px('left', 16)}<span>Desfazer</span></button>` : ''}
        </header>
        <div class="est-rev-corpo sbody">
          <article class="sface est-rev-card est-rev-fim">
            <p class="est-rev-baralho"><span class="tag">${esc(SQ.title)}</span></p>
            <div class="est-rev-fim-meio">
              <h2 class="est-rev-fim-ttl">${SQ.done ? 'Por agora é só.' : 'Nada para revisar agora.'}</h2>
              ${resumo ? `<p class="est-rev-fim-res num">${esc(resumo)}</p>` : ''}
              <p class="est-rev-fim-sub">${esc(prox)}</p>
            </div>
          </article>
        </div>
        <footer class="est-rev-rodape est-rev-rodape-fim sfoot">
          <div class="est-rev-fim-acoes">
            ${nx ? `<button type="button" class="btn" data-act="sagain">Estudar os que faltam</button>` : ''}
            <button type="button" class="btn" data-act="smore" data-k="${esc(SQ.k)}">Estudar mais</button>
            <button type="button" class="btn pri" data-act="sclose">Fechar</button>
          </div>
        </footer>
      </div>
    </section>
  </div>`;
}

export function sShow() {
  if (!SQ || !SQ.cur || SQ.shown) return;
  const i = $('#sty'); if (i) SQ.typed = i.value;
  SQ.shown = true; SQ.virou = 1;
  SQ.tv = SQ.cur[0].t === 'y' ? tyJudge(SQ.typed, plain(SQ.cur[0].b), dOpt(deckOf(SQ.cur[0])).tol) : null;
  sRender();
  if (sSide(SQ.cur) === 'a' && dOpt(deckOf(SQ.cur[0])).tta) setTimeout(() => sSay(), 200);
}

export function sAns(g) {
  if (!SQ || !SQ.cur || !SQ.shown || !(g >= 1 && g <= 4)) return;
  const [n, c] = SQ.cur, now = Date.now(), dk = deckOf(n); if (!dk) { sNext(); return; }
  const o = dOpt(dk), before = JSON.stringify(c), st = c.st || 0, ivl0 = c.ivl || 0, ms = Math.min(60000, Math.max(0, now - SQ.t0)), day = sday(now), lid = day + '|' + dk.id;
  let e = S.revlog.find(x => x.id === lid);
  const u = { nid: n.id, o: c.o, before, dk: dk.id, td: dk.td ? JSON.stringify(dk.td) : null, lid, log: e ? JSON.stringify(e) : null, sib: [], rm: [], g, ms, hx: hAdd(n, c, g, now) };
  Object.assign(c, sched(c, g, now, o, true));
  if (!dk.td || dk.td.d !== day) dk.td = { d: day, n: 0, r: 0, xn: 0 };
  if (st === 0) dk.td.n++; else if (st === 2) dk.td.r++;
  if (o.bury && (st === 0 || st === 2)) for (const s of n.c) {
    if (s === c || s.st === 1 || s.st === 3 || (s.bur && s.bur >= day)) continue;
    u.sib.push([s.o, s.bur || null]); s.bur = day;
    const keep = []; for (const x of SQ.M) { if (x[1] === s) u.rm.push(x); else keep.push(x); } SQ.M = keep;
  }
  if (!e) { e = { id: lid, d: day, k: dk.id, n: 0, a: [0, 0, 0, 0], t: 0, nw: 0, rv: 0, rok: 0, ry: 0, ryok: 0 }; S.revlog.push(e); }
  e.n++; e.a[g - 1]++; e.t += ms; if (st === 0) e.nw++; if (st === 2) { e.rv++; if (g > 1) e.rok++; if (ivl0 < 21) { e.ry++; if (g > 1) e.ryok++; } }
  if ((c.st === 1 || c.st === 3) && c.due < dstart(addDays(day, 1))) SQ.L.push([n, c]);
  SQ.done++; if (g > 1) SQ.ok++; SQ.ms += ms; SQ.undo.push(u); if (SQ.undo.length > 40) SQ.undo.shift();
  save('cards', 5000); save('decks', 5000); save('revlog', 5000); save('hist', 5000); buzz(g === 1 ? [8, 30, 8] : 6);
  if (g === 1 && c.leech && st === 2) setTimeout(() => toast(`Esse cartão já foi esquecido ${c.lap} vezes. Vale reescrever de um jeito mais simples ou dividir em dois.`, null, 'worried'), 300);
  sNext();
}

export function sUndo() {
  const u = SQ && SQ.undo.pop(); if (!u) return;
  const n = S.cards.find(x => x.id === u.nid), c = n && (n.c || []).find(x => x.o === u.o); if (!c) { sRender(); return; }
  for (const k of Object.keys(c)) delete c[k]; Object.assign(c, JSON.parse(u.before));
  const dk = S.decks.find(d => d.id === u.dk); if (dk) { if (u.td) dk.td = JSON.parse(u.td); else delete dk.td; }
  hRm(u.hx);
  const i = S.revlog.findIndex(x => x.id === u.lid); if (u.log) { const e = JSON.parse(u.log); if (i >= 0) S.revlog[i] = e; else S.revlog.push(e); } else if (i >= 0) S.revlog.splice(i, 1);
  for (const [o, b] of u.sib) { const s = n.c.find(x => x.o === o); if (s) { if (b) s.bur = b; else delete s.bur; } }
  SQ.M.unshift(...u.rm); SQ.L = SQ.L.filter(x => x[1] !== c);
  if (SQ.cur) { const cc = SQ.cur[1]; if (cc.st === 1 || cc.st === 3) SQ.L.push(SQ.cur); else SQ.M.unshift(SQ.cur); }
  SQ.done = Math.max(0, SQ.done - 1); if (u.g > 1) SQ.ok = Math.max(0, SQ.ok - 1); SQ.ms = Math.max(0, SQ.ms - u.ms);
  SQ.cur = [n, c]; SQ.shown = false; SQ.t0 = Date.now(); SQ.typed = ''; SQ.tv = null;
  save('cards', 5000); save('decks', 5000); save('revlog', 5000); save('hist', 5000); sRender(); toast('Resposta desfeita');
}

export function sSay() {
  if (!SQ || !SQ.cur || !('speechSynthesis' in window)) return;
  const [n, c] = SQ.cur, o = dOpt(deckOf(n)); if (!o.tts) return;
  if (sSide(SQ.cur) === 'a' && !SQ.shown) return;
  const txt = n.t === 'c' && !SQ.shown ? String(n.f).replace(CZ, (m, k, a) => +k === c.o ? ' … ' : a) : n.f;
  try { speechSynthesis.cancel(); const v = new SpeechSynthesisUtterance(plain(txt).slice(0, 500)); v.lang = o.tts; const vo = speechSynthesis.getVoices().find(x => x.lang.replace('_', '-').toLowerCase().startsWith(o.tts.toLowerCase())); if (vo) v.voice = vo; v.rate = .95; speechSynthesis.speak(v); } catch (e) {}
}

export function sMenu() {
  if (!SQ || !SQ.cur) return;
  const [n] = SQ.cur, o = dOpt(deckOf(n)), ty = n.t === 'y', wr = !ty && sWr();
  const canSay = !!o.tts && 'speechSynthesis' in window && (sSide(SQ.cur) === 'q' || SQ.shown);
  const rows = [
    `<button type="button" class="est-opt-it" data-act="estundo"${SQ.undo.length ? '' : ' disabled'}>${ic('undo', 'est-svg est-svg-18')}<span class="est-opt-tx">Desfazer última resposta</span><kbd>Z</kbd></button>`,
    o.tts && 'speechSynthesis' in window ? `<button type="button" class="est-opt-it" data-act="estsay"${canSay ? '' : ' disabled'}>${ic('sound', 'est-svg est-svg-18')}<span class="est-opt-tx">Ouvir</span><kbd>R</kbd></button>` : '',
    `<button type="button" class="est-opt-it" data-act="estwr"${ty ? ' disabled' : ''}>${ic('kbd', 'est-svg est-svg-18')}<span class="est-opt-tx">Escrever resposta</span><span class="est-opt-sub">${ty ? 'Neste cartão' : wr ? 'Ligado' : 'Desligado'}</span><kbd>W</kbd></button>`,
    `<button type="button" class="est-opt-it" data-act="sedit">${ic('edit', 'est-svg est-svg-18')}<span class="est-opt-tx">Editar cartão</span><kbd>E</kbd></button>`,
    `<button type="button" class="est-opt-it" data-act="sflag">${ic('hoje', 'est-svg est-svg-18')}<span class="est-opt-tx">${n.fl ? 'Desmarcar' : 'Marcar para rever depois'}</span><kbd>*</kbd></button>`,
    `<button type="button" class="est-opt-it" data-act="sbury">${ic('left', 'est-svg est-svg-18')}<span class="est-opt-tx">Deixar para amanhã</span><kbd>-</kbd></button>`,
    `<button type="button" class="est-opt-it" data-act="ssusp">${ic('eyeoff', 'est-svg est-svg-18')}<span class="est-opt-tx">Suspender</span><kbd>@</kbd></button>`,
    `<button type="button" class="est-opt-it" data-act="sinfo">${ic('info', 'est-svg est-svg-18')}<span class="est-opt-tx">Detalhes do cartão</span><kbd>I</kbd></button>`,
    `<button type="button" class="est-opt-it is-danger" data-act="sdel">${ic('trash', 'est-svg est-svg-18')}<span class="est-opt-tx">Excluir cartão</span></button>`
  ].filter(Boolean).join('');

  $('#layer').innerHTML = sheet(`<h2>Ações do cartão</h2><div class="est-opt-lista" role="menu">${rows}</div>`, 'Ações do cartão', 'div', '', 'est-dlg est-opt-dlg');
}

export function sAct(a) {
  if (!SQ || !SQ.cur) return;
  const [n, c] = SQ.cur, day = sday();
  if (a === 'sedit') { openCardForm(n.id); return; }
  if (a === 'sinfo') { sInfo(n.id, c.o); return; }
  closeLayer();
  if (a === 'sflag') { n.fl = n.fl ? 0 : 1; if (!n.fl) delete n.fl; save('cards', 5000); sRender(); toast(n.fl ? 'Cartão marcado. Veja depois em Todos os cartões › Marcados.' : 'Marca tirada'); return; }
  if (a === 'sbury') { const old = n.c.map(x => x.bur); n.c.forEach(x => { x.bur = day; }); save('cards', 5000); const cur = SQ.cur; sNext(); toast('Volta amanhã', () => { n.c.forEach((x, i) => { if (old[i]) x.bur = old[i]; else delete x.bur; }); save('cards'); if (SQ) { if (SQ.cur) SQ.M.unshift(SQ.cur); SQ.cur = cur; SQ.shown = false; sRender(); } }); return; }
  if (a === 'ssusp') { c.susp = 1; save('cards', 5000); const cur = SQ.cur; sNext(); toast('Cartão suspenso. Para trazer de volta: Todos os cartões › Suspensos.', () => { delete c.susp; save('cards'); if (SQ) { if (SQ.cur) SQ.M.unshift(SQ.cur); SQ.cur = cur; SQ.shown = false; sRender(); } }); return; }
  if (a === 'sdel') { const i = S.cards.indexOf(n); if (i < 0) return; S.cards.splice(i, 1); save('cards', 5000); const cur = SQ.cur; sNext(); toast('Cartão excluído', () => { S.cards.splice(i, 0, n); save('cards'); if (SQ) { if (SQ.cur) SQ.M.unshift(SQ.cur); SQ.cur = cur; SQ.shown = false; sRender(); } }); return; }
}

export function sClose(pop) {
  if (!SQ) return;
  try { speechSynthesis.cancel(); } catch (e) {}
  if (!pop) popHist('study');
  SQ = null; const el = $('#study'); if (el) el.innerHTML = ''; document.documentElement.classList.remove('studying'); syncChromeInert(); try { hTrim(); } catch (e) {} flushSaves(); render();
}

export function sRemap() {
  if (!SQ) return;
  const f = x => { const n = S.cards.find(y => y.id === x[0].id), c = n && (n.c || []).find(y => y.o === x[1].o); return c ? [n, c] : null; };
  SQ.L = SQ.L.map(f).filter(Boolean); SQ.M = SQ.M.map(f).filter(Boolean); SQ.undo = [];
  if (SQ.cur) { SQ.cur = f(SQ.cur); if (!SQ.cur) { sNext(); return; } }
  sRender();
}

/* ---------- ações do menu de revisão (prefixo est) ---------- */
ACOES.estundo = () => { closeLayer(); sUndo(); };
ACOES.estsay = () => { closeLayer(); sSay(); };
ACOES.estwr = () => { closeLayer(); sWrToggle(); };

// o que este arquivo executa ao abrir o app, na ordem original (chamado pelo main.js)
export function __init_estudos_sessao() {

}
