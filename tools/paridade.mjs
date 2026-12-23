// Gera casos rodando o JavaScript original; os testes do Kotlin (android/nucleo) têm de dar o mesmo resultado.
//   node tools/paridade.mjs
import { mkdirSync, writeFileSync } from 'node:fs';
import { merge3, same } from '../src/shared/merge3.ts';
import { parseQuickTask } from '../src/client/app/quickparse.js';

const DIR = new URL('../android/nucleo/src/test/resources/paridade/', import.meta.url);
mkdirSync(DIR, { recursive: true });
const gravar = (nome, casos) => { writeFileSync(new URL(nome + '.json', DIR), JSON.stringify(casos)); console.log(nome, casos.length); };

// acaso com semente: o mesmo arquivo sai igual em qualquer máquina
let s = 20261222;
const r = () => { s |= 0; s = s + 0x6D2B79F5 | 0; let t = Math.imul(s ^ s >>> 15, 1 | s); t = t + Math.imul(t ^ t >>> 7, 61 | t) ^ t; return ((t ^ t >>> 14) >>> 0) / 4294967296; };
const n = k => Math.floor(r() * k), um = a => a[n(a.length)], copia = x => x === undefined ? undefined : JSON.parse(JSON.stringify(x));

const VAL = [0, 1, 2, 1.5, -3, '', 'a', 'ção', '1', true, false, null];
const dias = ['2026-12-20', '2026-12-21', '2026-12-22'];
const item = (mod, id) => ({
  tasks: () => ({ id, title: um(['x', 'y', 'z']), due: um(['', ...dias]), prio: 1 + n(3), done: r() < .5 }),
  habits: () => ({ id, name: um(['h', 'k']), log: Object.fromEntries(dias.filter(() => r() < .5).map(d => [d, um([true, 1, 2])])), days: [0, 1, 2, 3].filter(() => r() < .5) }),
  revlog: () => ({ id, d: um(dias), n: n(9), a: [n(4), n(4), n(4), n(4)], t: n(900), nw: n(4), rv: n(4), rok: n(4), ry: n(4), ryok: n(4) }),
  hist: () => ({ id, h: ['aa1', 'bb2', 'cc3', 'dd4'].filter(() => r() < .5) }),
  zzz: () => ({ id, sk: [1, 2, 3, 4, 5].map(() => 1 + n(12)), ags: [1, 2, 3].filter(() => r() < .6), wid: um([null, 1, 2]), inv: { 10: n(5), 7: n(5) } }),
  notes: () => ({ id, title: um(['n1', 'n2']), body: um(['a', 'b', '']), tags: ['p', 'q', 'r'].filter(() => r() < .5), x: um(VAL) }),
}[mod]());
const mexer = (mod, d) => {
  const o = copia(d);
  for (let i = n(4); i--;) {
    const k = n(5);
    if (k === 0 && o.items.length) o.items.splice(n(o.items.length), 1);
    else if (k === 1) o.items.splice(n(o.items.length + 1), 0, item(mod, 'n' + n(6)));
    else if (o.items.length) {
      const x = um(o.items), novo = item(mod, x.id), c = um(Object.keys(novo).filter(q => q !== 'id'));
      if (r() < .12) delete x[c]; else x[c] = novo[c];
    }
  }
  const v = new Set(); o.items = o.items.filter(x => !v.has(x.id) && v.add(x.id));
  if (r() < .5) o.at = n(100);
  return o;
};
const casos = [];
for (const mod of ['tasks', 'habits', 'revlog', 'hist', 'zzz', 'notes']) for (let i = 0; i < 400; i++) {
  const b = { items: Array.from({ length: n(5) }, (_, j) => item(mod, 'i' + j)), at: 1 }, m = mexer(mod, b), t = mexer(mod, b), nb = r() < .2;
  casos.push({ mod, nb, ...(nb ? {} : { b }), m, t, r: merge3(nb ? undefined : copia(b), copia(m), copia(t), null, { mod, ...(nb ? { nb } : {}) }) });
}
gravar('merge', casos);

const iguais = [];
for (const a of [...VAL, [], {}, [1], [1, 2], { a: 1 }, { a: null }, { a: 1, b: [1, { c: 2 }] }]) for (const b of [...VAL, [], {}, [1.0], [2, 1], { a: 1.0 }, { b: null }, { b: [1, { c: 2 }], a: 1 }]) iguais.push({ a, b, r: same(a, b) });
gravar('igual', iguais);

const FRASES = ['Pagar luz amanhã', 'dentista sexta', 'sexta levar bolo', 'segunda via do boleto', 'ver a quinta temporada', 'reunião na terça-feira às 14h', 'reunião terça feira 9:30', 'ligar até hoje !alta', 'comprar pão !!', 'comprar pão!!', 'uau!!!', 'x !1', 'x !3', 'x !baixa y', '1/2 kg de carne', 'pagar até 1/2', 'prova 15/3', 'prova 15/03/2028', 'prova 31/02', 'prova 29/2', 'entregar dia 5', 'entregar dia 31', 'no dia 30 mercado', 'dia 12:30', 'em 3 dias revisar', 'em 1 dia', 'semana que vem academia', 'médico na próxima semana', 'sexta da semana que vem cinema', 'segunda-feira da próxima semana', 'depois de amanhã feira', 'até depois de amanhã', 'amanhã', 'hoje', '  espaços   demais  sábado ', 'SÁBADO', 'domingo', 'Ação às 7h05 amanha', 'reunião 25h', 'v2.1 dia 3/4', 'é 3/4 de xícara', 'em 3/4 prova', '', '   ', '!alta', 'e\u0301 amanha\u0303', 'comprar 2/12/2026', 'pagar 0/5', 'dia 0', 'jogo 32/1', 'até sexta', 'até sexta relatório', 'na segunda via', 'Prova P1 dia 10 !alta 8h'];
gravar('rapida', ['2026-12-22', '2026-01-31', '2028-02-28', '2027-02-01', '2026-06-13'].flatMap(h => FRASES.map(t => ({ t, h, r: parseQuickTask(t, h) }))));
