// Gera ~4 meses de estudo simulado (2 baralhos) com estados de card, revlog diário e histórico de cada resposta.
// Saída: tools/dev/simdata.json (fora do git). Usado por teste-estudos.mjs.
const fs = require('fs');
const FW = [0.40255, 1.18385, 3.173, 15.69105, 7.1949, 0.5345, 1.4604, 0.0046, 1.54575, 0.1192, 1.01925, 1.9395, 0.11, 0.29605, 2.2698, 0.2315, 2.9898, 0.51655, 0.6621];
const FDEC = -.5, FFAC = 19 / 81, H0 = 1704067200;
const fR = (t, s) => Math.pow(1 + FFAC * t / s, FDEC), fCl = d => Math.min(10, Math.max(1, d));
const fD0 = (g, w) => w[4] - Math.exp(w[5] * (g - 1)) + 1, fDn = (d, g, w) => fCl(w[7] * fD0(4, w) + (1 - w[7]) * (d - w[6] * (g - 3) * (10 - d) / 9));
const fSr = (d, s, r, g, w) => s * (Math.exp(w[8]) * (11 - d) * Math.pow(s, -w[9]) * (Math.exp(w[10] * (1 - r)) - 1) * (g === 2 ? w[15] : 1) * (g === 4 ? w[16] : 1) + 1);
const fSf = (d, s, r, w) => Math.min(s, w[11] * Math.pow(d, -w[12]) * (Math.pow(s + 1, w[13]) - 1) * Math.exp(w[14] * (1 - r)));
const fSs = (s, g, w) => s * Math.exp(w[17] * (g - 3 + w[18]));
const pad = n => String(n).padStart(2, '0'), ymd = d => `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
const sday = ts => ymd(new Date(ts - 4 * 36e5));
const enc = (ts, g) => Math.max(0, Math.floor(ts / 1000) - H0).toString(36).padStart(6, '0') + g;
let seed = 11; const rnd = () => (seed = (seed * 16807) % 2147483647) / 2147483647;
const WT = FW.slice(); Object.assign(WT, { 0: .2, 1: .7, 2: 2.2, 3: 7.5, 8: 1.25, 9: .16, 10: 1.15, 11: 1.5, 15: .45, 16: 2.4, 17: .7, 18: .45 });
const init = (g, w) => ({ s: Math.max(.1, w[g - 1]), d: fCl(fD0(g, w)) });
const upd = (m, g, el, w) => { if (el < 1) return { s: Math.min(36500, Math.max(.05, fSs(m.s, g, w))), d: fDn(m.d, g, w) }; const r = fR(el, m.s); return { s: Math.min(36500, Math.max(.05, g === 1 ? fSf(m.d, m.s, r, w) : fSr(m.d, m.s, r, g, w))), d: fDn(m.d, g, w) }; };
const now = Date.now(), DAYS = 120, today0 = new Date(); today0.setHours(4, 0, 0, 0);
const dayStart = k => today0.getTime() - (DAYS - k) * 864e5; // k = 0..DAYS (DAYS = hoje)
const decks = [{ id: 'dkA', name: 'Inglês simulado', icon: 'idioma', color: 'azure', desc: '', opt: {}, cr: now }, { id: 'dkB', name: 'Anatomia simulada', icon: 'livro', color: 'gold', desc: '', opt: { ret: .9 }, cr: now }];
const cards = [], hist = [], log = new Map();
const L = (ts, dk) => { const d = sday(ts), id = d + '|' + dk; let e = log.get(id); if (!e) { e = { id, d, k: dk, n: 0, a: [0, 0, 0, 0], t: 0, nw: 0, rv: 0, rok: 0, ry: 0, ryok: 0 }; log.set(id, e) } return e; };
const NC = 900;
for (let i = 0; i < NC; i++) {
  const dk = i % 3 === 0 ? 'dkB' : 'dkA', hard = dk === 'dkB';
  const nid = 'sim' + i.toString(36), introDay = Math.floor(i / (NC / (DAYS - 5)));
  const note = { id: nid, deck: dk, t: i % 7 === 0 ? 'y' : 'b', f: (dk === 'dkA' ? 'Palavra ' : 'Estrutura ') + (i + 1), b: 'Resposta ' + (i + 1), tags: ['sim'], cr: now - (DAYS - introDay) * 864e5 + i };
  if (introDay >= DAYS - 2) { note.c = [{ o: 0, st: 0, due: 0 }]; cards.push(note); continue; }
  const h = [], W = hard ? WT.map((x, j) => j === 8 ? x - .25 : x) : WT;
  let day = introDay, ts = dayStart(day) + (3 + rnd() * 17) * 36e5;
  const g0 = (x => x < .2 ? 1 : x < .3 ? 2 : x < .9 ? 3 : 4)(rnd());
  let mt = init(g0, W), ma = init(g0, FW), reps = 1, lap = 0, fr = ts, last = ts;
  h.push(enc(ts, g0)); { const e = L(ts, dk); e.n++; e.a[g0 - 1]++; e.nw++; e.t += 4000 + rnd() * 9000; }
  const extra = g => { ts += 6e5; mt = upd(mt, 3, 0, W); ma = upd(ma, 3, 0, FW); h.push(enc(ts, 3)); reps++; last = ts; const e = L(ts, dk); e.n++; e.a[2]++; e.t += 3000 + rnd() * 6000; };
  if (g0 <= 2) extra();
  let lastDay = day, ivl = Math.max(1, Math.round(ma.s));
  while (true) {
    ivl = Math.max(1, Math.round(ma.s)); day = lastDay + ivl; if (day > DAYS) break;
    ts = dayStart(day) + (3 + rnd() * 17) * 36e5; if (ts > now) break;
    const el = day - lastDay, ok = rnd() < fR(el, mt.s), g = ok ? (x => x < .15 ? 2 : x < .9 ? 3 : 4)(rnd()) : 1;
    const e = L(ts, dk); e.n++; e.a[g - 1]++; e.rv++; if (g > 1) e.rok++; if (ivl < 21) { e.ry++; if (g > 1) e.ryok++; } e.t += 4000 + rnd() * 11000;
    mt = upd(mt, g, el, W); ma = upd(ma, g, el, FW); h.push(enc(ts, g)); reps++; last = ts;
    if (g === 1) { lap++; extra(); }
    lastDay = day;
  }
  ivl = Math.max(1, Math.round(ma.s));
  const due = dayStart(lastDay + ivl);
  note.c = [{ o: 0, st: 2, due, ivl, s: Math.round(ma.s * 1e4) / 1e4, d: Math.round(ma.d * 1e4) / 1e4, reps, lap, last, fr, step: 0, lg: 3, ...(lap >= 8 ? { leech: 1 } : {}) }];
  cards.push(note); hist.push({ id: nid + '.0', h });
}
const revlog = [...log.values()].map(e => ({ ...e, t: Math.round(e.t) }));
fs.writeFileSync(__dirname + '/simdata.json', JSON.stringify({ decks, cards, revlog, hist }));
console.log('cards', cards.length, 'revlog', revlog.length, 'hist entradas', hist.reduce((s, x) => s + x.h.length, 0), 'bytes', JSON.stringify(hist).length);
