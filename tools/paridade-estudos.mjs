// Gera os casos de paridade de Estudos rodando o JavaScript original (FSRS, fila, sessão, ajuste, texto, digitação, importação, números).
//   node tools/paridade-estudos.mjs
import { mkdirSync, writeFileSync } from 'node:fs';
import { identidade, fsrs, historico, fila, sessao, estat, importar, opt } from './paridade-estudos-carregar.mjs';

const { S, ui } = identidade;
const DIR = new URL('../android/nucleo/src/test/resources/paridade/', import.meta.url);
mkdirSync(DIR, { recursive: true });
const gravar = (nome, casos) => { const t = JSON.stringify(casos); writeFileSync(new URL('estudos-' + nome + '.json', DIR), t); console.log(nome, casos.length, Math.round(t.length / 1024) + ' KB'); };
const copia = x => JSON.parse(JSON.stringify(x));

// acaso com semente: um gerador escolhe os casos; outro, zerado em cada caso, faz o papel do Math.random (o teste em Kotlin usa o mesmo)
const mulberry = s => () => { s |= 0; s = s + 0x6D2B79F5 | 0; let t = Math.imul(s ^ s >>> 15, 1 | s); t = t + Math.imul(t ^ t >>> 7, 61 | t) ^ t; return ((t ^ t >>> 14) >>> 0) / 4294967296; };
const r = mulberry(98), n = k => Math.floor(r() * k), um = a => a[n(a.length)];
const semear = s => { Math.random = mulberry(s); };
let agora = 0; Date.now = () => agora;
const fuso = tz => { process.env.TZ = tz; new Date().getTimezoneOffset(); };
const FUSOS = ['America/Sao_Paulo', 'America/Sao_Paulo', 'America/New_York', 'UTC', 'Asia/Tokyo'];
const DIA = 864e5, MIN = 6e4;
const PESOS = [null, null, null, opt.FW.map((x, i) => Math.round(x * (0.7 + ((i * 7) % 6) / 10) * 1e4) / 1e4)];
const usarPesos = w => { S.hist = S.hist.filter(x => x.id !== '_w'); if (w) S.hist.unshift({ id: '_w', w, at: 1, n: 1, e0: 0, e1: 0 }); };

/* ---------- agendamento: sequências de respostas ---------- */
const OPTS = () => { const o = {}; if (r() < .4) o.st = um(['1 10', '1', '', '5 30 120', '1 10 1440', '20 5']); if (r() < .4) o.rs = um(['10', '', '5 20', '1440', '3 30 60']); if (r() < .4) o.ret = um([.8, .85, .93, .95, .97, .5, .999]); if (r() < .2) o.max = um([1, 7, 30, 365]); return o; };
{
  const casos = [];
  for (let i = 0; i < 420; i++) {
    const tz = um(FUSOS); fuso(tz); S.hist = []; const w = um(PESOS); usarPesos(w);
    const op = OPTS(), o = fsrs.dOpt({ opt: op }), semente = 1000 + i; semear(semente);
    let c = { o: 0, st: 0, due: 0 }; agora = Date.UTC(2026, n(12), 1 + n(28), n(24), n(60), n(60), n(1000)); const passos = [];
    for (let k = 0, q = 4 + n(9); k < q; k++) {
      const g = r() < .22 ? 1 : um([2, 3, 3, 3, 4]), prev = fsrs.sPrev(c, agora, o);
      c = fsrs.sched(c, g, agora, o, true); passos.push({ g, t: agora, prev, c: copia(c) });
      const x = r(); // na hora, adiantado, atrasado ou no mesmo dia
      agora = c.st === 2 ? (x < .15 ? agora + n(6 * 36e5) : Math.max(agora + 1000, x < .7 ? c.due + n(20 * 36e5) : x < .85 ? c.due - n(Math.min(5, c.ivl) * DIA) : c.due + n(60 * DIA))) : Math.max(agora + 1000, x < .8 ? c.due + n(9e5) : c.due + n(3 * DIA));
    }
    casos.push({ tz, opt: op, ...(w ? { w } : {}), semente, passos });
  }
  gravar('agenda', casos);
}

/* ---------- um conjunto de baralhos, cards e histórico ao acaso ---------- */
const TX = ['casa', 'to run', 'maçã', 'O {{c1::coração}} tem {{c2::quatro::número}} cavidades', '**negrito**'];
const H = (t, g) => Math.max(0, Math.floor(t / 1000) - 1704067200).toString(36).padStart(6, '0') + g;
function mundo(nd, nn) {
  const dia = fsrs.sday(agora), fim = fsrs.dstart(dia) + DIA; S.decks = []; S.cards = []; S.revlog = []; S.hist = [];
  for (let i = 0; i < nd; i++) {
    const op = OPTS(); if (r() < .5) op.nw = um([0, 1, 3, 5, 20]); if (r() < .4) op.rv = um([0, 2, 5]); if (r() < .3) op.bury = 0; if (r() < .25) op.ord = 'rnd';
    const d = { id: 'd' + i, name: 'B' + i, opt: op, cr: 1 }; if (r() < .5) d.td = { d: r() < .7 ? dia : '2020-01-01', n: n(4), r: n(4), xn: um([0, 0, 10]) }; S.decks.push(d);
  }
  for (let i = 0; i < nn; i++) {
    const t = um(['b', 'b', 'r', 'r', 'y', 'c']), nt = fsrs.nCards({ id: 'n' + i, deck: r() < .04 ? 'fora' : 'd' + n(nd), t, f: t === 'c' ? TX[3] : um(TX), b: um(TX), tags: [], cr: r() < .8 ? agora - n(1e9) : 5 });
    // passo além dos que o baralho tem (o dono encurtou os passos): Difícil dá prazo NaN no app web e o card some; no Kotlin usa o último passo
    const passos = Math.min(3, Math.max(1, fsrs.mins(fsrs.dOpt(S.decks.find(d => d.id === nt.deck)).st).length));
    nt.c = nt.c.map(c => {
      const x = r(); let z = c;
      if (x > .4) { const st = x < .55 ? 1 : x < .62 ? 3 : 2, last = agora - (st === 2 ? n(40) * DIA : n(6e6)), s = Math.round((.2 + r() * 40) * 1e4) / 1e4, ivl = 1 + n(50); z = { ...c, st, s, d: Math.round((1 + r() * 9) * 1e4) / 1e4, reps: 1 + n(20), lap: um([0, 1, 7, 11]), last, fr: last - 5e8, lg: 3, step: st === 2 ? 0 : n(passos), due: st === 2 ? fim + (n(12) - 7) * DIA - DIA : agora + n(4e6) - 1e6, ...(st === 2 ? { ivl } : {}) }; if (r() < .1) z.leech = 1; }
      if (r() < .05) z = { ...z, susp: 1 }; if (r() < .08) z = { ...z, bur: r() < .5 ? dia : '2020-01-01' };
      if ((z.reps || 0) > 0 && r() < .6) S.hist.push({ id: nt.id + '.' + c.o, h: Array.from({ length: z.reps }, (_, k) => H(z.last - (z.reps - 1 - k) * 1.3e8, 1 + n(4))), ...(r() < .2 ? { p: 1 } : {}) });
      return z;
    });
    S.cards.push(nt);
  }
  for (const d of S.decks) if (r() < .4) S.revlog.push({ id: dia + '|' + d.id, d: dia, k: d.id, n: 5, a: [1, 1, 2, 1], t: 9000, nw: 1, rv: 3, rok: 2, ry: 2, ryok: 1 });
}
const estado = () => copia({ decks: S.decks, cards: S.cards, revlog: S.revlog, hist: S.hist });
const refs = l => l.map(([a, c]) => a.id + '.' + c.o);

/* ---------- fila do dia ---------- */
{
  const casos = [];
  for (let i = 0; i < 160; i++) {
    const tz = um(FUSOS); fuso(tz); agora = Date.UTC(2026, n(12), 1 + n(28), n(24), n(60)); mundo(1 + n(3), 3 + n(22));
    const ids = r() < .7 ? fila.allIds() : ['d0'], ad = um([0, 0, 0, 3, 7]), semente = 5000 + i; semear(semente);
    const q = fila.sQueue(ids, ad), cnt = (semear(semente), fila.sCnt(ids));
    casos.push({ tz, agora, ids, ad, semente, ...estado(), hist: undefined, r: { L: refs(q.L), R: refs(q.R), N: refs(q.N), M: refs(fila.sMix(q.R, q.N)) }, cnt, st: fila.sStates(S.cards) });
  }
  gravar('fila', casos);
}

/* ---------- sessão inteira: responder, desfazer, adiar, suspender ---------- */
{
  const casos = []; let resp = 0;
  while (casos.length < 170) {
    const tz = um(FUSOS); fuso(tz); agora = Date.UTC(2026, n(12), 1 + n(28), n(24), n(60), n(60)); mundo(1 + n(3), 4 + n(14)); if (r() < .3) usarPesos(PESOS[3]);
    const antes = estado(), ini = agora, k = r() < .7 ? 'all' : 'd0', ad = um([0, 0, 0, 0, 3]), semente = 9000 + casos.length; semear(semente);
    sessao.sOpen(k, ad); if (!sessao.SQ) continue;
    const foto = () => { const q = sessao.SQ; return [q.cur ? q.cur[0].id + '.' + q.cur[1].o : '', q.L.length, q.M.length, q.done, q.ok, q.ms]; };
    const passos = [{ a: 'abrir', t: ini, v: foto() }];
    for (let i = 0, q = 8 + n(35); i < q; i++) {
      agora += 1500 + n(40000); if (r() < .03) agora += n(9 * 36e5); const p = { t: agora }; let x = r();
      // desfazer com o mesmo card já de volta à tela duplica o card na fila do app web (defeito corrigido no Kotlin): fica fora da comparação
      const u = sessao.SQ.undo.at(-1), cu = sessao.SQ.cur; if (cu && x < .1 && u && u.nid === cu[0].id && u.o === cu[1].o) x = .5;
      if (!sessao.SQ.cur) { if (x < .4 && sessao.SQ.undo.length) { p.a = 'desfazer'; sessao.sUndo(); } else if (sessao.SQ.L.length) { p.a = 'forcar'; sessao.SQ.force = true; sessao.sNext(); } else break; }
      else if (x < .1) { p.a = 'desfazer'; sessao.sUndo(); }
      else if (x < .14) { p.a = 'adiar'; sessao.sAct('sbury'); }
      else if (x < .18) { p.a = 'suspender'; sessao.sAct('ssusp'); }
      else { p.a = 'responder'; p.g = r() < .25 ? 1 : um([2, 3, 3, 4]); sessao.sShow(); sessao.sAns(p.g); resp++; }
      p.v = foto(); passos.push(p);
    }
    const fim = estado(); sessao.sClose(true);
    casos.push({ tz, k, ad, semente, antes, passos, fim });
  }
  gravar('sessao', casos); console.log('  respostas', resp);
}

/* ---------- ajuste do FSRS (Adam) ---------- */
{
  const casos = [], W = PESOS[3];
  for (let i = 0; i < 6; i++) {
    fuso('America/Sao_Paulo'); agora = Date.UTC(2026, 11, 22, 15); S.hist = []; S.cards = []; S.decks = [{ id: 'd0', name: 'x' }];
    const seq = 40 + 25 * i;
    for (let c = 0; c < seq; c++) {
      let t = Date.UTC(2026, 0, 1 + n(60), 8 + n(14)), s = 1 + r() * 4; const h = [], q = 3 + n(12);
      for (let k = 0; k < q; k++) { const g = r() < .15 + i * .02 ? 1 : um([2, 3, 3, 3, 4]); if (r() < .03 && k) h.push(H(t, 0)); h.push(H(t, g)); if (r() < .15) { t += 6e5; h.push(H(t, 3)); } s = g === 1 ? 1 : Math.min(60, s * (1.4 + r())); t += Math.max(1, Math.round(s * (.6 + r()))) * DIA + n(5e7) - 25e6; }
      const it = { id: 'n' + c + '.0', h, ...(r() < .06 ? { p: 1 } : {}) }; S.hist.push(it);
      const seg = historico.hSegs(it), u = seg[seg.length - 1]; S.cards.push({ id: 'n' + c, deck: 'd0', t: 'b', f: 'f', b: 'b', c: [{ o: 0, st: 2, s: 3, d: 5, reps: u.r.length + (r() < .1 ? 1 : 0), due: agora }] });
    }
    const hist = copia(S.hist), cards = copia(S.cards), P = historico.hPack(null), sp = opt.pSplit(P), w = opt.fOptSync(sp.tr), g0 = opt.fGrad(opt.FW, P), g1 = opt.fGrad(W, P);
    semear(77 + i); const cap = historico.hPack(null, Math.floor(P.m / 2)); historico.hRecalc(w);
    const pac = p => ({ G: [...p.G], T: [...p.T], St: [...p.St], ns: p.ns, m: p.m });
    casos.push({ hist, cards, P: pac(P), tr: pac(sp.tr), te: pac(sp.te), semente: 77 + i, cap: { m: cap.m, ns: cap.ns, T: [...cap.T] }, W, g0: { l: g0.loss, g: [...g0.g] }, g1: { l: g1.loss, g: [...g1.g] }, w, e0: opt.fEval(opt.FW, sp.te), e1: opt.fEval(w, sp.te), rec: S.cards.map(x => [x.c[0].s, x.c[0].d]) });
  }
  gravar('ajuste', casos);
}

/* ---------- texto do card ---------- */
{
  const T = ['simples', '**a** e *b* e `c`', '*a*b', 'a*b*', '2 * 3 * 4', '**x *y* z**', 'linha 1\nlinha 2', '***tudo***', '<b>&"\'', 'O {{c1::coração}} tem {{c2::quatro::quantas?}} cavidades', '{{c1::**forte**}} e {{c1::outra}}', '{{c3::a\nb}} {{c12::z::}}', '{{c0::nada}} {{c100::nada}}', 'I {{c1::have been}} working here {{c2::since}} 2020.', 'á *é* í', '**não fecha', '``', '`a*b*c`', '', '  espaços   muitos  ', '{{c1::a}}{{c1::b::dica}}', 'x{{c2::to seeing::to + verbo}}', '*Actually* = na verdade (não é “atualmente”, que é *currently*).', '**Na verdade**, eu\n*x*', '**{{c1::y}}** *{{c2::w}}*', 'a_*b*_', '*a* *b*', '**a\nb**', '*a\nb*'];
  gravar('texto', T.map(t => ({ t, fmt: fsrs.fmt(t), q1: fsrs.czR(t, 1, 0), a1: fsrs.czR(t, 1, 1), q2: fsrs.czR(t, 2, 0), n: fsrs.czN(t), p: fsrs.plain(t), c: fsrs.trunc(t, 12), nc: fsrs.nCards({ t: 'c', f: t, c: [{ o: 2, st: 2, due: 5 }] }).c.map(x => [x.o, x.st]) })));
  gravar('rotulos', [{ d: [.4, 1, 1.5, 2.5, 13, 29.4, 29.6, 30, 45, 60.8, 61, 100, 364, 365, 500, 730, 3650, 36500].map(v => [v, fsrs.dLbl(v)]), m: [.2, 1, 1.5, 5.5, 10, 59.4, 59.9, 60, 90, 600, 1439, 1440, 4000, 60000].map(v => [v, fsrs.mLbl(v)]), mins: ['1 10', '', '1,10;30', 'a 5', '0 -3 7', '10081 10080', '1 2 3 4 5 6 7 8 9', '1.5 2'].map(v => [v, fsrs.mins(v)]) }]);
}

/* ---------- resposta digitada ---------- */
{
  const E = ['went', 'coração', 'descobrir, entender', 'colocar em dia; alcançar', 'ficar sem (acabar o estoque de)', 'to give up', 'cor / matiz', '1945', '12 de março', 'Nervo axilar (C5–C6)', 'o gato ou o cachorro', 'machado de assis', 'estar ansioso por (algo bom)', "don't", 'linha um\nlinha dois', 'km/h', 'sim', 'inconstitucionalmente', 'a', '', 'Pedro Álvares Cabral', 'colour or color'];
  const T = t => { const o = [t, t.toUpperCase(), '', t.normalize('NFD').replace(/[̀-ͯ]/g, ''), t + '!', t.split(' ').reverse().join(' '), t.slice(1), t.slice(0, -1), t.slice(0, 2) + t[3] + t[2] + t.slice(4), t.split(/[,;/(]/)[0], t.split(/[,;/]/).pop(), t.split(/ ou | or /)[0], t.replace(/^(to|o|a) /, ''), 'nada a ver', t.replace(/ /g, ''), 'x' + t, t.replace(/[aeiou]/, 'x')]; return [...new Set(o.map(x => x.replace(/undefined/g, '')))]; };
  const casos = []; for (const e of E) for (const t of T(e)) for (const m of ['e', 'n', 'f']) casos.push({ t, e, m, r: sessao.tyJudge(t, e, m) });
  gravar('digitar', casos);
}

/* ---------- importar ---------- */
{
  const A = [importar.STPL, 'a ; b\nc ; d ; x y', 'a | b\nc ; d', 'a\tb\tt1 t2\n"x ""y"" z"\tw', '#separator:tab\n#html:false\n#tags column:3\nf1\tb1\tt1 t2\n"com\nlinha"\t"b ""2"""\t\n', '#separator:;\n#tags column:1\nt;f;b', 'pergunta;resposta\n2+2;4', 'Frente , Verso\na, b', 'a - b\nc – d\ne = f', 'só frente\n{{c1::oi}} tudo\n# nota\n\n;vazio', 'x [sound:a.mp3] ; y', '\ufeffa ; b\r\nc ; d\r\n', '#separator:pipe\n1|2|3 #4,5', 'uma linha', '', '#comentário solto\na;b;#t1,t2', '#separator:comma\n"a, b",c\n"q', '"citado" ; b', 'a ; b ; c ; d'];
  gravar('importar', A.flatMap(t => [false, true].map(csv => ({ t, csv, r: importar.sParse(t, csv) }))));
}

/* ---------- números das estatísticas: os mesmos textos que o app web escreve ---------- */
{
  const casos = []; ui.sopt = null;
  for (let i = 0; i < 26; i++) {
    fuso('America/Sao_Paulo'); agora = Date.UTC(2026, um([0, 2, 6, 11]), 1 + n(28), n(24), 30); mundo(1 + n(3), 20 + n(60)); S.revlog = [];
    const dia = fsrs.sday(agora), DT = um([5, 40, 200, 500]), add = (d, k) => { const x = new Date(d + 'T12:00:00'); x.setDate(x.getDate() + k); return x.toISOString().slice(0, 10); };
    for (let k = 0; k < DT; k++) for (const d of S.decks) if (r() < .55) { const a = [n(6), n(4), n(14), n(4)], q = a[0] + a[1] + a[2] + a[3], nw = Math.min(q, n(6)), rv = Math.min(q - nw, n(20)), rok = Math.min(rv, Math.round(rv * (.7 + r() * .3))), ry = n(rv + 1), ryok = Math.min(ry, rok); S.revlog.push({ id: add(dia, -k) + '|' + d.id, d: add(dia, -k), k: d.id, n: q, a, t: q * (3000 + n(9000)), nw, rv, rok, ry, ryok }); }
    const per = um(['7', '30', '90', '365', '0']), dk = r() < .7 ? '' : 'd0'; ui.ssp = per; ui.ssd = dk;
    const html = estat.sStats(), limpo = s => s.replace(/<1 min/g, '&lt;1 min').replace(/<[^>]+>/g, '').replace(/&nbsp;/g, '').replace(/&quot;/g, '"').replace(/&#39;/g, "'").replace(/&lt;/g, '<').replace(/&amp;/g, '&').trim();
    const figs = [...html.matchAll(/<div class="fig"><div class="k">(.*?)<\/div><div class="v[^"]*">(.*?)<\/div><\/div>/g)].map(m => [limpo(m[1]), limpo(m[2])]);
    casos.push({ agora, per, dk, ...estado(), figs, dicas: [...html.matchAll(/data-t="([^"]*)"/g)].map(m => limpo(m[1])), fala: limpo(/<p class="hins">(.*?)<\/p>/.exec(html)[1]), pontos: estat.SRET ? estat.SRET.pts : null, dificeis: [...html.matchAll(/data-act="cedit" data-id="([^"]*)"/g)].map(m => m[1]), porBaralho: [...html.matchAll(/<div class="sdkr">(.*?)<\/b><\/div>/g)].map(m => limpo(m[1].replace(/<\/span>/g, ' '))) });
  }
  gravar('numeros', casos);
}
