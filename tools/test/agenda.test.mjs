// Testes das regras da Agenda (src/client/app/agenda-regras.js). Roda com: npm test
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { rotinas, importantes, porDia } from '../../src/client/app/agenda-regras.js';

const HOJE = '2026-12-15';
const ev = (title, date, extra = {}) => ({ id: title + date, title, date, time: '', ...extra });

test('rotina: mesmo título em duas datas perto de hoje', () => {
  const evs = [ev('Academia', '2026-12-15'), ev('Academia', '2026-12-17'), ev('Dentista', '2026-12-16')];
  assert.deepEqual([...rotinas(evs, HOJE)], ['academia']);
});

test('título igual ignora acento e caixa', () => {
  const evs = [ev('Reunião semanal', '2026-12-08'), ev('reuniao SEMANAL', '2026-12-22')];
  assert.ok(rotinas(evs, HOJE).has('reuniao semanal'));
});

test('evento de vários dias do Google não vira rotina e aparece uma vez', () => {
  const base = { gid: 'x', allDay: true, sdate: '2026-12-20', edate: '2026-12-23' };
  const evs = ['2026-12-20', '2026-12-21', '2026-12-22'].map(d => ev('Congresso', d, { ...base, id: 'g:x:' + d }));
  const r = importantes(evs, HOJE);
  assert.equal(r.length, 1);
  assert.equal(r[0].date, '2026-12-20');
  assert.equal(r[0].ate, '2026-12-22');
});

test('importantes: só de amanhã até 14 dias, sem rotina, em ordem', () => {
  const evs = [
    ev('Hoje mesmo', HOJE),
    ev('Academia', '2026-12-16', { time: '07:00' }), ev('Academia', '2026-12-18', { time: '07:00' }),
    ev('Jantar com a família', '2026-12-17', { time: '20:00' }),
    ev('Aniversário da Ana', '2026-12-21'),
    ev('Prova', '2026-12-29'),
    ev('Longe demais', '2026-12-30'),
  ];
  assert.deepEqual(importantes(evs, HOJE).map(e => e.title), ['Jantar com a família', 'Aniversário da Ana', 'Prova']);
});

test('porDia agrupa datas consecutivas', () => {
  const g = porDia([ev('a', '2026-12-16'), ev('b', '2026-12-16'), ev('c', '2026-12-18')]);
  assert.deepEqual(g.map(x => [x.date, x.items.length]), [['2026-12-16', 2], ['2026-12-18', 1]]);
});
