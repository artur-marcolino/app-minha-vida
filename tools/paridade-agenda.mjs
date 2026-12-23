// Casos da Agenda e da Busca gerados pelo JavaScript original, para os testes do Kotlin (AgendaRegrasTest, BuscaRegrasTest).
//   node tools/paridade-agenda.mjs
import { mkdirSync, writeFileSync } from 'node:fs';
import { diasSemana, faltaHM, gradeMes, importantes, rotinas } from '../src/client/app/agenda-regras.js';
import { addDays, norm } from '../src/client/app/base.js';

const DIR = new URL('../android/nucleo/src/test/resources/paridade/', import.meta.url);
mkdirSync(DIR, { recursive: true });
const gravar = (nome, casos) => { writeFileSync(new URL(nome + '.json', DIR), JSON.stringify(casos)); console.log(nome, casos.length); };

// acaso com semente: o mesmo arquivo sai igual em qualquer máquina
let s = 20261222;
const r = () => { s |= 0; s = s + 0x6D2B79F5 | 0; let t = Math.imul(s ^ s >>> 15, 1 | s); t = t + Math.imul(t ^ t >>> 7, 61 | t) ^ t; return ((t ^ t >>> 14) >>> 0) / 4294967296; };
const n = k => Math.floor(r() * k), um = a => a[n(a.length)];

const TIT = ['Academia', 'academia', 'Reunião', 'REUNIAO', 'Prova', 'Dentista', 'Viagem', 'Aniversário da Ana', 'Médico', ''];
const agenda = [];
for (let i = 0; i < 120; i++) {
  const hoje = um(['2026-12-22', '2027-01-31', '2028-02-28']), evs = [];
  for (let k = n(14); k--;) {
    const d = addDays(hoje, n(75) - 35), title = um(TIT), tipo = n(3);
    if (tipo === 0) evs.push({ id: 'l' + k, title, date: d, time: um(['', '07:00', '19:30']) });
    else if (tipo === 1) evs.push({ id: 'g:t' + k, gid: 't' + k, g: 1, title, date: d, time: um(['08:00', '14:15']), end: '20:00', allDay: false, sdate: d, edate: d });
    else { const fim = addDays(d, 1 + n(5)); for (let x = d; x < fim; x = addDays(x, 1)) evs.push({ id: `g:a${k}:${x}`, gid: 'a' + k, g: 1, title, date: x, time: '', end: '', allDay: true, sdate: d, edate: fim }); }
  }
  for (const dias of [7, 14]) agenda.push({ hoje, dias, evs: evs.map(e => ({ ...e, ultimo: e.edate ? (e.allDay ? addDays(e.edate, -1) : e.edate) : '' })), rot: [...rotinas(evs, hoje)].sort(), imp: importantes(evs, hoje, dias).map(e => [e.id, e.ate]) });
}
gravar('agenda', agenda);

const HM = ['00:00', '07:05', '09:59', '10:00', '12:30', '16:00', '23:59'];
gravar('agenda-falta', HM.flatMap(a => HM.map(b => ({ a, b, r: faltaHM(a, b) }))));
gravar('agenda-grade', [2024, 2026, 2027, 2028].flatMap(y => Array.from({ length: 12 }, (_, i) => { const d = `${y}-${String(i + 1).padStart(2, '0')}-17`; return { m: d.slice(0, 7), d, grade: gradeMes(y, i + 1), sem: diasSemana(d) }; })));

const TXT = ['Lista do mercado', 'Pão de açúcar', 'AÇÃO às 7h', 'Comprar café e pão', 'Reunião com a Conceição', 'e\u0301poca', 'Naïve Müller', 'R$ 38,90 Uber', 'Ñandú', ''];
const QS = ['mercado', 'pao', 'PÃO', 'acucar', 'ção', 'cafe e pao', 'uber', 'epoca', 'muller', 'nandu', 'x', 'do'];
gravar('busca', TXT.flatMap(t => QS.map(q => ({ t, q, n: norm(t), r: norm(t).includes(norm(q.trim())) }))));
