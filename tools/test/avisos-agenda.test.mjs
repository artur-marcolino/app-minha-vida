// Lembretes e compromissos "só no app": os dias são os do protótipo, o aviso sai na hora, e a Rami cria e marca.
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { criarGoogle } from '../../ferramentas/google-falso.mjs';
import { hoje } from '../../src/agente.js';
import { conferirAvisos } from '../../src/avisos-app.js';
import { ocorrencias } from '../../src/shared/compromissos.ts';
import { mais } from '../../src/shared/repeticao.ts';
import { montar } from './servidor-de-teste.mjs';

const as = (d, h) => Date.parse(`${d}T${h}:00-03:00`), D = '2027-01-12';

test('os dias da repetição e as exceções são os do protótipo', () => {
  const troca = x => x === null ? { fora: 1 } : Object.fromEntries(Object.entries(x).map(([k, v]) => [{ t: 'title', h: 'time', f: 'fim', d: 'date' }[k], v]));
  let n = 0;
  for (const [i, c] of JSON.parse(readFileSync(new URL('../../android/nucleo/src/test/resources/paridade/proto-agenda.json', import.meta.url), 'utf8')).entries()) {
    const evs = c.evs.map(e => ({ id: e.id, title: e.t, date: e.d, time: e.h || '', fim: e.f || '', ...(e.df ? { diaFim: e.df } : {}), ...(e.rep ? { repete: e.rep } : {}), ...(e.exc ? { exc: Object.fromEntries(Object.entries(e.exc).map(([k, x]) => [k, troca(x)])) } : {}) }));
    for (const x of c.dias) { n += x.l.length; assert.deepEqual(evs.flatMap(e => ocorrencias(e, x.d, x.d)).map(e => [e.id, e.original || '', e.title, e.time, e.fim]).sort(), x.l.map(l => l.slice(0, 5)).sort(), `caso ${i} em ${x.d}`); }
  }
  assert.ok(n > 250, String(n));
});

test('lembrete avisa na hora, uma vez; mudou a hora, avisa de novo; feito ou nascido depois, não', async t => {
  const s = await montar(t), n = () => s.db.prepare('SELECT id, texto, abrir FROM avisos_app ORDER BY em, id').all().map(x => ({ ...x }));
  const l = { id: 'l1', title: 'Levar o exame', date: D, time: '09:00', criado: as(D, '07:00') };
  await s.por('lembretes', { items: [l, { ...l, id: 'l2', done: 1 }, { ...l, id: 'l3', time: undefined }, { ...l, id: 'l4', criado: as(D, '09:30') }], at: 1 });
  await conferirAvisos(s.env, as(D, '08:59')); assert.deepEqual(n(), []);
  await conferirAvisos(s.env, as(D, '09:00')); await conferirAvisos(s.env, as(D, '09:01'));
  assert.deepEqual(n(), [{ id: `lem-l1-${D}T09:00`, texto: 'Levar o exame', abrir: 'dia:' + D }]);
  await s.por('lembretes', { items: [{ ...l, time: '11:00' }], at: 2 }); await conferirAvisos(s.env, as(D, '11:20')); assert.equal(n().length, 2);
  await s.por('lembretes', { items: [{ ...l, id: 'l9', time: '08:00', criado: 1 }], at: 3 }); await conferirAvisos(s.env, as(D, '21:00')); assert.equal(n().length, 2, '13 horas depois já não adianta');
});

test('compromisso só no app avisa antes, também na repetição e no dia mudado', async t => {
  const s = await montar(t), n = () => s.db.prepare("SELECT id, texto FROM avisos_app WHERE id LIKE 'ev-%' ORDER BY em, id").all().map(x => ({ ...x }));
  await s.por('events', { items: [{ id: 'a', title: 'Academia', date: '2027-01-04', time: '18:30', local: 'Rua 1', avisos: [30, 1440], repete: { f: 'semana', dias: [1, 2] }, exc: { '2027-01-18': { fora: 1 }, '2027-01-19': { time: '07:00' } } }, { id: 'b', title: 'Velho', date: D, time: '18:30' }], at: 1 });
  await conferirAvisos(s.env, as(D, '17:59')); assert.deepEqual(n(), []);
  await conferirAvisos(s.env, as(D, '18:00')); await conferirAvisos(s.env, as(D, '18:02')); assert.deepEqual(n(), [{ id: `ev-a-${D}T18:30-30`, texto: 'Às 18h30, Rua 1' }]);
  await conferirAvisos(s.env, as('2027-01-18', '18:00')); assert.equal(n().length, 1, 'dia tirado da repetição'); await conferirAvisos(s.env, as('2027-01-19', '18:00')); assert.equal(n().length, 1);
  await conferirAvisos(s.env, as('2027-01-19', '06:31')); assert.equal(n().at(-1).id, 'ev-a-2027-01-19T07:00-30');
  await conferirAvisos(s.env, as('2027-01-24', '18:30')); assert.deepEqual(n().at(-1), { id: 'ev-a-2027-01-25T18:30-1440', texto: 'Segunda, 25 de janeiro, às 18h30, Rua 1' });
});

test('a Rami cria lembrete e compromisso em qualquer agenda, vê todas menos as escondidas, e desfaz', async t => {
  const google = criarGoogle({ agendas: [{ id: 'eu@x', summary: 'Eu', primary: true, accessRole: 'owner' }, { id: 'trab', summary: 'Trabalho', accessRole: 'owner' }, { id: 'fer', summary: 'Feriados', accessRole: 'reader' }] }), s = await montar(t, { google }), H = hoje();
  const l = await s.agente('POST', '/dados/lembretes', { titulo: 'Comprar pilha' }); assert.deepEqual([l.status, l.j.item.dia, l.j.item.hora, l.j.item.feito], [201, H, '', false]);
  assert.equal((await s.agente('PATCH', '/dados/lembretes/' + l.j.item.id, { feito: true, hora: '10:00' })).j.item.feito, true); assert.equal((await s.agente('GET', '/resumo')).j.lembretes.length, 0);
  const c = await s.agente('POST', '/agenda', { titulo: 'Aula', inicio: H + 'T19:00', local: 'Sala 1', agenda: 'trabalho', aviso: 15, repete: { f: 'semana' } }); assert.deepEqual([c.status, c.j.agenda], [201, 'Trabalho'], JSON.stringify(c.j));
  await s.agente('POST', '/agenda', { titulo: 'Viagem', inicio: H, fim: mais(H, 2), dia_inteiro: true });
  let v = (await s.agente('GET', '/agenda?ate=' + mais(H, 8))).j.eventos; assert.deepEqual(v.map(e => [e.titulo, e.agenda, e.inicio, e.fim]), [['Viagem', 'Eu', H, mais(H, 2)], ['Aula', 'Trabalho', H + 'T19:00:00-03:00', H + 'T20:00:00-03:00'], ['Aula', 'Trabalho', mais(H, 7) + 'T19:00:00-03:00', mais(H, 7) + 'T20:00:00-03:00']]);
  assert.equal((await s.agente('POST', '/desfazer/' + c.j.n)).status, 200);
  assert.deepEqual((await s.agente('GET', '/agenda')).j.eventos.map(e => e.titulo), ['Viagem']);
  await s.por('ajustes', { items: [{ id: 'agenda', ocultas: { primary: 1 }, padrao: 'trab' }], at: 1 }); assert.equal((await s.agente('GET', '/agenda')).j.eventos.length, 0);
  assert.equal((await s.agente('POST', '/agenda', { titulo: 'X', inicio: H + 'T10:00' })).j.agenda, 'Trabalho');
  const f = await s.agente('POST', '/agenda', { titulo: 'X', inicio: H, agenda: 'Feriados' }); assert.equal(f.status, 400); assert.match(f.j.error.message, /Eu, Trabalho/);
});
