// Agenda do app novo (src/agenda.js) contra o Google de mentira: várias agendas, repetição, aviso, local e pedidos repetidos.
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { criarGoogle, inicios } from '../../ferramentas/google-falso.mjs';
import { cai, deRegra, mais, paraRegra } from '../../src/shared/repeticao.ts';
import { montar } from './servidor-de-teste.mjs';

const AGENDAS = [
  { id: 'eu@exemplo', summary: 'eu@exemplo', primary: true, accessRole: 'owner', backgroundColor: '#9fe1e7', defaultReminders: [{ method: 'popup', minutes: 30 }, { method: 'email', minutes: 60 }] },
  { id: 'trab@group', summary: 'Trabalho', accessRole: 'writer', backgroundColor: '#4285f4', defaultReminders: [] },
  { id: 'pt.brazilian#holiday@group.v.calendar.google.com', summary: 'Feriados no Brasil', accessRole: 'reader', backgroundColor: '#0b8043' },
];
let op = 0; const nOp = () => 'op-teste-' + ++op;
async function abrir(t, mais) {
  const google = criarGoogle({ agendas: structuredClone(AGENDAS), ...mais }), s = await montar(t, { google });
  const a = async (acao, corpo) => (await s.api('POST', '/agenda/' + acao, corpo)), ver = async (de, ate, agendas = ['primary', 'trab@group']) => (await a('eventos', { de, ate, agendas })).j.eventos;
  const fazer = async (acao, corpo) => { const r = await a(acao, { op: nOp(), agenda: 'primary', ...corpo }); assert.equal(r.status, 200, JSON.stringify(r.j)); return r.j; };
  const curto = async (de, ate) => (await ver(de, ate)).map(e => `${e.dia}${e.hora ? ' ' + e.hora + '-' + e.fim : ''} ${e.titulo}`);
  return { s, google, a, ver, fazer, curto };
}

test('a regra vai e volta, e cai nos mesmos dias que o Google de mentira', () => {
  const casos = [['2027-01-11', { f: 'dia' }], ['2027-01-11', { f: 'dia', cada: 3 }], ['2027-01-11', { f: 'semana', dias: [1, 5] }], ['2027-01-10', { f: 'semana', dias: [0, 3], cada: 2 }], ['2027-01-13', { f: 'semana', dias: [0, 3, 6], cada: 2, ate: '2027-04-01' }],
    ['2027-01-31', { f: 'mes' }], ['2027-01-15', { f: 'mes', cada: 2 }], ['2028-02-29', { f: 'ano' }], ['2027-01-11', { f: 'ano' }], ['2027-01-12', { f: 'semana', dias: [2], ate: '2027-02-02' }]];
  for (const [ini, r] of casos) for (const hora of ['', '22:30']) {
    const regra = paraRegra(r, !hora), ev = { recurrence: [regra], start: hora ? { dateTime: `${ini}T${hora}:00-03:00` } : { date: ini } };
    assert.deepEqual(deRegra([regra], ini), r, regra);
    const google = inicios(ev, Date.parse('2031-02-01')).map(t => new Date(t - (hora ? 3 * 36e5 : 0)).toISOString().slice(0, 10)), nosso = []; for (let d = ini; d < '2031-01-01'; d = mais(d, 1)) if (cai(r, d, ini)) nosso.push(d);
    assert.deepEqual(nosso, google.filter(d => d < '2031-01-01'), `${ini} ${regra}`); assert.ok(nosso.length > 0);
  }
  for (const x of ['RRULE:FREQ=MONTHLY;BYDAY=2TU', 'RRULE:FREQ=WEEKLY;INTERVAL=2;BYDAY=SU,MO', 'RRULE:FREQ=HOURLY', 'RRULE:FREQ=MONTHLY;BYMONTHDAY=3']) assert.equal(deRegra([x], '2027-01-11').f, 'outra', x);
  assert.deepEqual(deRegra(['RRULE:FREQ=WEEKLY;BYDAY=MO;COUNT=5', 'EXDATE:20270118T130000Z'], '2027-01-11'), { f: 'semana', dias: [1], vezes: 5 });
  assert.equal(deRegra(undefined, '2027-01-11'), null);
});

test('as agendas da conta, com cor e quem escreve; sem a permissão nova, só a principal e o pedido', async t => {
  const { s, google } = await abrir(t);
  const r = (await s.api('GET', '/agenda/agendas')).j;
  assert.equal(r.falta_permissao, false);
  assert.deepEqual(r.agendas.map(a => [a.id, a.principal, a.escreve, a.cor, a.avisos, !!a.feriados]), [['primary', true, true, '#9fe1e7', [30], false], ['trab@group', false, true, '#4285f4', [], false], [AGENDAS[2].id, false, false, '#0b8043', [], true]]);
  google.escopos = ['calendar.events'];
  const f = (await s.api('GET', '/agenda/agendas')).j;
  assert.deepEqual([f.falta_permissao, f.agendas.map(a => a.id)], [true, ['primary']]);
  assert.equal((await s.api('POST', '/agenda/eventos', { de: '2027-01-01', ate: '2027-01-31' })).status, 200, 'sem a permissão nova os compromissos continuam');
});

test('cria com local, aviso e agenda; ver traz tudo; o mesmo pedido duas vezes cria um só', async t => {
  const { a, ver, google } = await abrir(t);
  const c = { op: 'op-igual-1', id: 'mvabc12', agenda: 'trab@group', titulo: 'Dentista', nota: 'Levar exame', local: 'Rua X, 1', dia: '2027-01-12', hora: '14:30', fim: '', avisos: [10, 60] };
  assert.equal((await a('criar', c)).status, 200); assert.equal((await a('criar', c)).j.repetido, true);
  assert.equal((await a('criar', { ...c, op: 'op-outro-1' })).status, 200, 'a resposta se perdeu e o aparelho mandou de novo');
  const l = await ver('2027-01-12', '2027-01-12'); assert.equal(l.length, 1);
  assert.deepEqual(l[0], { id: 'mvabc12', agenda: 'trab@group', titulo: 'Dentista', nota: 'Levar exame', local: 'Rua X, 1', link: '', video: '', dia: '2027-01-12', hora: '14:30', fim: '15:30', diaFim: '2027-01-12', organizo: true, convidados: 0, avisos: [10, 60] });
  await a('criar', { op: nOp(), id: 'mvdias1', agenda: 'primary', titulo: 'Viagem', dia: '2027-01-20', diaFim: '2027-01-23' });
  const v = (await ver('2027-01-22', '2027-01-22'))[0]; assert.deepEqual([v.dia, v.hora, v.diaFim, v.avisos], ['2027-01-20', '', '2027-01-23', []], 'dia inteiro não guarda "padrão" no Google: volta sem aviso');
  for (const ruim of [{ dia: '2027-13-01' }, { dia: '' }, { hora: '25:00' }, { hora: '10:00', fim: '09:00' }, { id: 'ZZZ' }, { avisos: [-1] }, { repete: { f: 'hora' } }, { op: 'x' }]) assert.equal((await a('criar', { ...c, op: nOp(), id: 'mvruim1', ...ruim })).status, 400, JSON.stringify(ruim));
  assert.equal((await a('criar', { ...c, op: nOp(), id: 'mvferia', agenda: AGENDAS[2].id })).j.error.code, 'tool_error');
  assert.equal(google.lista(AGENDAS[2].id).length, 0);
});

test('repetição: só este, os próximos e todos, na hora e no dia', async t => {
  const { fazer, ver, curto, google } = await abrir(t);
  await fazer('criar', { id: 'mvserie', titulo: 'Reunião', dia: '2027-01-11', hora: '10:00', fim: '11:00', repete: { f: 'semana', dias: [1, 5] }, local: 'Sala 1' });
  let l = await ver('2027-01-11', '2027-01-29');
  assert.deepEqual(l.map(e => e.dia), ['2027-01-11', '2027-01-15', '2027-01-18', '2027-01-22', '2027-01-25', '2027-01-29']);
  assert.deepEqual([l[1].serie, l[1].original, l[1].repete], ['mvserie', '2027-01-15T10:00', { f: 'semana', dias: [1, 5] }]);
  // só este: outro dia e outra hora; o resto fica
  await fazer('mudar', { ...l[1], campos: { dia: '2027-01-16', hora: '09:00', fim: '09:30' } });
  await fazer('apagar', l[3]);
  assert.deepEqual(await curto('2027-01-11', '2027-01-29'), ['2027-01-11 10:00-11:00 Reunião', '2027-01-16 09:00-09:30 Reunião', '2027-01-18 10:00-11:00 Reunião', '2027-01-25 10:00-11:00 Reunião', '2027-01-29 10:00-11:00 Reunião']);
  // os próximos, a partir de 25: segunda vira terça, sexta fica; o passado não muda
  const s25 = (await ver('2027-01-25', '2027-01-25'))[0];
  await fazer('mudar', { ...s25, alcance: 'seguintes', novo: 'mvserie2', campos: { titulo: 'Reunião nova', dia: '2027-01-26', hora: '15:00', fim: '15:45' } });
  assert.deepEqual(await curto('2027-01-18', '2027-02-05'), ['2027-01-18 10:00-11:00 Reunião', '2027-01-26 15:00-15:45 Reunião nova', '2027-01-29 15:00-15:45 Reunião nova', '2027-02-02 15:00-15:45 Reunião nova', '2027-02-05 15:00-15:45 Reunião nova']);
  l = await ver('2027-01-29', '2027-01-29'); assert.deepEqual([l[0].serie, l[0].local], ['mvserie2', 'Sala 1']);
  // todos da série nova: a partir de outra ocorrência, muda hora, aviso e nada de título
  await fazer('mudar', { ...l[0], alcance: 'todos', campos: { dia: '2027-01-29', hora: '16:00', fim: '17:00', avisos: [5] } });
  assert.deepEqual(await curto('2027-01-25', '2027-02-02'), ['2027-01-26 16:00-17:00 Reunião nova', '2027-01-29 16:00-17:00 Reunião nova', '2027-02-02 16:00-17:00 Reunião nova']);
  assert.deepEqual((await ver('2027-02-02', '2027-02-02'))[0].avisos, [5]);
  // apagar os próximos e depois todos
  await fazer('apagar', { ...(await ver('2027-02-02', '2027-02-02'))[0], alcance: 'seguintes' });
  assert.deepEqual((await ver('2027-02-01', '2027-03-30')).length, 0); assert.equal((await ver('2027-01-26', '2027-01-29')).length, 2);
  await fazer('apagar', { ...(await ver('2027-01-29', '2027-01-29'))[0], alcance: 'todos' });
  assert.deepEqual(await curto('2027-01-20', '2027-03-30'), []); assert.equal((await curto('2027-01-01', '2027-01-20')).length, 3);
  assert.ok(google.pedidos.every(p => !/undefined/.test(p)));
});

test('os próximos: dia apagado continua apagado, "10 vezes" não recomeça, e o primeiro dia vale por todos', async t => {
  const { fazer, ver } = await abrir(t), dias = async (de, ate) => (await ver(de, ate)).map(e => e.dia.slice(5));
  await fazer('criar', { id: 'mvcont1', titulo: 'Curso', dia: '2027-03-01', hora: '08:00', fim: '09:00', repete: { f: 'semana', vezes: 6 } });
  let l = await ver('2027-03-01', '2027-06-30'); assert.equal(l.length, 6);
  await fazer('apagar', l[4]); // 29/3
  await fazer('mudar', { ...l[2], alcance: 'seguintes', novo: 'mvcont2', campos: { dia: '2027-03-15', hora: '18:00', fim: '19:00' } });
  l = await ver('2027-03-01', '2027-06-30');
  assert.deepEqual(l.map(e => e.dia + ' ' + e.hora), ['2027-03-01 08:00', '2027-03-08 08:00', '2027-03-15 18:00', '2027-03-22 18:00', '2027-04-05 18:00']);
  await fazer('mudar', { ...l[2], alcance: 'seguintes', novo: 'mvcont3', campos: { titulo: 'Curso B' } });
  assert.deepEqual((await ver('2027-03-15', '2027-06-30')).map(e => [e.serie, e.titulo]), Array(3).fill(['mvcont2', 'Curso B']));
  // o dia apagado continua apagado mesmo mudando a série inteira de hora e de dia da semana
  await fazer('mudar', { ...(await ver('2027-03-22', '2027-03-22'))[0], alcance: 'todos', campos: { dia: '2027-03-23', hora: '07:00', fim: '08:00' } });
  assert.deepEqual(await dias('2027-03-15', '2027-06-30'), ['03-16', '03-23', '04-06']);
});

test('o dia que ele tinha mudado sozinho não se perde quando a série muda, e nenhum dia do meio some', async t => {
  const { fazer, ver } = await abrir(t), v = async (de, ate) => (await ver(de, ate)).map(e => `${e.dia.slice(5)} ${e.hora} ${e.titulo} ${e.local}`.trim());
  await fazer('criar', { id: 'mvecc01', titulo: 'Natação', dia: '2027-01-04', hora: '07:20', repete: { f: 'semana', dias: [1, 2, 5] } });
  const l = await ver('2027-01-04', '2027-01-22');
  await fazer('mudar', { ...l[4], campos: { dia: '2027-01-12', hora: '09:00', fim: '10:00' } }); await fazer('mudar', { ...l[8], campos: { local: 'Outra praça' } }); // 12 e 22
  await fazer('mudar', { ...l[2], alcance: 'seguintes', novo: 'mvecc02', campos: { titulo: 'Ônibus' } });
  assert.deepEqual(await v('2027-01-04', '2027-01-22'), ['01-04 07:20 Natação', '01-05 07:20 Natação', '01-08 07:20 Ônibus', '01-11 07:20 Ônibus', '01-12 09:00 Ônibus', '01-15 07:20 Ônibus', '01-18 07:20 Ônibus', '01-19 07:20 Ônibus', '01-22 07:20 Ônibus Outra praça']);
  await fazer('mudar', { ...(await ver('2027-01-11', '2027-01-11'))[0], alcance: 'seguintes', novo: 'mvecc03', campos: { dia: '2027-01-13', hora: '08:00', fim: '09:00' } }); // segunda vai para quarta
  assert.deepEqual(await v('2027-01-08', '2027-01-22'), ['01-08 07:20 Ônibus', '01-12 08:00 Ônibus', '01-13 08:00 Ônibus', '01-15 08:00 Ônibus', '01-19 08:00 Ônibus', '01-20 08:00 Ônibus', '01-22 08:00 Ônibus Outra praça']);
  await fazer('mudar', { ...(await ver('2027-01-13', '2027-01-13'))[0], alcance: 'todos', campos: { local: 'Terminal' } });
  assert.deepEqual((await ver('2027-01-12', '2027-01-22')).map(e => e.local), Array(6).fill('Terminal'));
});

test('dia inteiro, mensal, anual e deixar de repetir; passar a repetir', async t => {
  const { fazer, ver, curto } = await abrir(t);
  await fazer('criar', { id: 'mvmes12', titulo: 'Aluguel', dia: '2027-01-31', repete: { f: 'mes', ate: '2027-05-31' } });
  let l = await ver('2027-01-01', '2027-12-31'); assert.deepEqual(l.map(e => e.dia), ['2027-01-31', '2027-03-31', '2027-05-31']);
  await fazer('mudar', { ...l[1], alcance: 'todos', campos: { dia: '2027-03-30', hora: '', diaFim: '2027-03-30' } });
  assert.deepEqual((await ver('2027-01-01', '2027-12-31')).map(e => e.dia), ['2027-01-30', '2027-03-30', '2027-04-30', '2027-05-30']);
  l = await ver('2027-04-30', '2027-04-30');
  await fazer('mudar', { ...l[0], alcance: 'seguintes', novo: 'mvmes22', campos: { repete: null, titulo: 'Último' } });
  assert.deepEqual(await curto('2027-01-01', '2027-12-31'), ['2027-01-30 Aluguel', '2027-03-30 Aluguel', '2027-04-30 Último']);
  l = await ver('2027-04-30', '2027-04-30'); assert.equal(l[0].serie, undefined);
  await fazer('mudar', { ...l[0], campos: { repete: { f: 'dia', vezes: 3 } } });
  assert.equal((await ver('2027-04-01', '2027-12-31')).length, 3);
  // de dia inteiro para com hora, a série toda, com o fim da repetição no formato certo
  await fazer('mudar', { ...(await ver('2027-01-30', '2027-01-30'))[0], alcance: 'todos', campos: { dia: '2027-01-30', hora: '23:30', fim: '23:50' } });
  assert.deepEqual((await curto('2027-01-01', '2027-04-29')), ['2027-01-30 23:30-23:50 Aluguel', '2027-03-30 23:30-23:50 Aluguel']);
});

test('trocar de agenda, série criada sem rede (id ainda desconhecido) e e-mails de aviso que ficam', async t => {
  const { fazer, ver, google, a } = await abrir(t);
  await fazer('criar', { id: 'mvtroca', titulo: 'Almoço', dia: '2027-01-12', hora: '12:00', avisos: [15] });
  google.lista('primary')[0].reminders.overrides.push({ method: 'email', minutes: 120 });
  const e = (await ver('2027-01-12', '2027-01-12'))[0], troca = { ...e, op: 'op-troca-1', para: 'trab@group', campos: { avisos: [5] } };
  assert.equal((await a('mudar', troca)).status, 200);
  assert.deepEqual((await ver('2027-01-12', '2027-01-12')).map(x => [x.agenda, x.avisos]), [['trab@group', [5]]]);
  assert.deepEqual(google.lista('trab@group')[0].reminders.overrides, [{ method: 'popup', minutes: 5 }, { method: 'email', minutes: 120 }]);
  assert.equal((await a('mudar', { ...troca, op: nOp() })).status, 200, 'a troca que já aconteceu não falha na repetição');
  await fazer('criar', { id: 'mvsemid', titulo: 'Aula', dia: '2027-01-11', hora: '19:00', fim: '20:40', repete: { f: 'semana' } });
  await fazer('mudar', { id: 'mvsemid@2027-01-18T19:00', serie: 'mvsemid', original: '2027-01-18T19:00', campos: { local: 'Sala 9' } });
  assert.deepEqual((await ver('2027-01-11', '2027-01-25')).filter(x => x.serie).map(x => x.local), ['', 'Sala 9', '']);
});

test('recusa é uma coisa, Google fora do ar é outra; uma agenda que falha não esconde as outras', async t => {
  const { a, google, s, fazer } = await abrir(t);
  await fazer('criar', { id: 'mvfica1', titulo: 'Fica', dia: '2027-01-12' });
  google.lista('primary').push({ id: 'conv1', status: 'confirmed', summary: 'Do outro', organizer: { self: false, displayName: 'Bia' }, attendees: [{ self: true }, { email: 'b@x' }], start: { dateTime: '2027-01-12T14:00:00Z' }, end: { dateTime: '2027-01-12T15:00:00Z' } });
  const [, c] = (await a('eventos', { de: '2027-01-12', ate: '2027-01-12' })).j.eventos;
  assert.deepEqual([c.organizo, c.organizador, c.convidados, c.hora, c.fim], [false, 'Bia', 1, '11:00', '12:00']);
  assert.equal((await a('mudar', { op: nOp(), ...c, campos: { titulo: 'x' } })).j.error.code, 'tool_error');
  assert.deepEqual((await a('eventos', { de: '2027-01-12', ate: '2027-01-12', agendas: ['primary', 'nao@existe'] })).j.falhas, [{ agenda: 'nao@existe', codigo: 'tool_error' }]);
  google.fora = true;
  const r = await a('apagar', { op: 'op-fora-1', agenda: 'primary', id: 'mvfica1' }); assert.deepEqual([r.status, r.j.error.code], [502, 'google_fora']);
  assert.equal((await a('eventos', { de: '2027-01-12', ate: '2027-01-12' })).status, 502);
  google.fora = false;
  assert.equal((await a('apagar', { op: 'op-fora-1', agenda: 'primary', id: 'mvfica1' })).status, 200); assert.equal((await a('apagar', { op: nOp(), agenda: 'primary', id: 'mvfica1' })).status, 200, 'apagar o que já não existe não é erro');
  // se o corte da série velha é recusado, a nova não fica em dobro
  await fazer('criar', { id: 'mvdupla', titulo: 'S', dia: '2027-02-01', hora: '10:00', repete: { f: 'semana' } });
  google.lento = async (m, u) => { if (m === 'PATCH' && u.pathname.endsWith('/mvdupla')) google.agendas[0].accessRole = 'reader'; else google.agendas[0].accessRole = 'owner'; };
  assert.equal((await a('mudar', { op: nOp(), agenda: 'primary', id: 'x', serie: 'mvdupla', original: '2027-02-08T10:00', alcance: 'seguintes', novo: 'mvdupl2', campos: { titulo: 'N' } })).status, 400);
  google.lento = null; google.agendas[0].accessRole = 'owner';
  assert.deepEqual((await a('eventos', { de: '2027-02-01', ate: '2027-02-15' })).j.eventos.map(e => e.titulo), ['S', 'S', 'S']);
  s.db.exec('UPDATE owner SET refresh_token = NULL'); assert.equal((await a('eventos', { de: '2027-01-12', ate: '2027-01-12' })).j.error.code, 'needs_reauth');
});

test('as rotas da 1.7.0 continuam iguais: só a principal, mesmo formato', async t => {
  const { s, google, fazer } = await abrir(t);
  await fazer('criar', { id: 'mvvelho', titulo: 'Semanal', dia: '2027-01-11', hora: '10:00', repete: { f: 'semana' } }); await fazer('criar', { id: 'mvtrab1', agenda: 'trab@group', titulo: 'Outra', dia: '2027-01-11' });
  const v = (await s.api('POST', '/tool/gcal/list_events', { startTime: '2027-01-11T00:00:00', endTime: '2027-01-19T00:00:00' })).j.events;
  assert.deepEqual(v.map(e => [e.summary, e.recurringEventId, e.start.dateTime]), [['Semanal', 'mvvelho', '2027-01-11T10:00:00-03:00'], ['Semanal', 'mvvelho', '2027-01-18T10:00:00-03:00']]);
  assert.equal((await s.api('POST', '/tool/gcal/update_event', { eventId: v[1].id, summary: 'Só este' })).status, 200);
  const { id } = (await s.api('POST', '/tool/gcal/create_event', { summary: 'Velho', startTime: '2027-01-12T09:00:00', endTime: '2027-01-12T10:00:00' })).j;
  assert.equal((await s.api('POST', '/tool/gcal/delete_event', { eventId: id })).status, 200);
  assert.deepEqual((await s.api('POST', '/tool/gcal/list_events', { startTime: '2027-01-11T00:00:00', endTime: '2027-01-19T00:00:00' })).j.events.map(e => e.summary), ['Semanal', 'Só este']);
  assert.ok(google.pedidos.length > 5);
});

/* ---------- o que só o Google de verdade mostrou (tools/prova/google-de-verdade.mjs) ---------- */
test('o aviso volta ao padrão da agenda, num compromisso, na série toda e nos próximos', async t => {
  const { fazer, ver } = await abrir(t), avisos = async () => (await ver('2027-03-01', '2027-03-31')).map(e => e.avisos);
  await fazer('criar', { id: 'mvavis1', titulo: 'Um', dia: '2027-03-02', hora: '10:00', avisos: [10, 60] }); await fazer('mudar', { ...(await ver('2027-03-02', '2027-03-02'))[0], campos: { avisos: null } }); assert.deepEqual(await avisos(), [null]);
  await fazer('apagar', { id: 'mvavis1' }); await fazer('criar', { id: 'mvavis2', titulo: 'S', dia: '2027-03-03', hora: '10:00', avisos: [10], repete: { f: 'semana', ate: '2027-03-24' } });
  const l = await ver('2027-03-01', '2027-03-31'); await fazer('mudar', { ...l[2], alcance: 'seguintes', novo: 'mvavis3', campos: { avisos: null } }); assert.deepEqual(await avisos(), [[10], [10], null, null]);
  await fazer('mudar', { ...l[0], alcance: 'todos', campos: { avisos: null } }); assert.deepEqual(await avisos(), [null, null, null, null]);
});

test('mudar o que foi apagado em outro lugar é recusado, em vez de se perder calado', async t => {
  const { a, ver, fazer, google } = await abrir(t); await fazer('criar', { id: 'mvsumiu', titulo: 'Um', dia: '2027-03-02', hora: '10:00' }); await fazer('criar', { id: 'mvsumi2', titulo: 'S', dia: '2027-03-03', hora: '10:00', repete: { f: 'semana' } });
  const l = await ver('2027-03-01', '2027-03-20'); for (const e of l.slice(0, 2)) { await fazer('apagar', e); const r = await a('mudar', { op: nOp(), ...e, campos: { titulo: 'Volta' } }); assert.deepEqual([r.status, r.j.error.code], [404, 'not_found'], e.id); assert.match(r.j.error.message, /apagado em outro lugar/); }
  assert.deepEqual((await ver('2027-03-01', '2027-03-20')).map(e => e.dia + e.titulo), ['2027-03-10S', '2027-03-17S']); assert.ok(google.pedidos.length);
});

/** Nasceu em outro programa: vai pela porta do Google de mentira, para voltar no formato em que o Google devolve. */
const deFora = async (google, id, timeZone, dia, a, b, recurrence) => { const r = await google.atender(new URL('https://www.googleapis.com/calendar/v3/calendars/primary/events'), { method: 'POST', body: JSON.stringify({ id, summary: 'De fora', reminders: { useDefault: false }, start: { dateTime: `${dia}T${a}:00`, timeZone }, end: { dateTime: `${dia}T${b}:00`, timeZone }, recurrence }) }); assert.equal(r.status, 200); };
test('série de Nova York: a hora daqui anda com o horário de verão de lá, e mudar os próximos não a tira do lugar', async t => {
  const { fazer, curto, ver, google } = await abrir(t), M = ['2027-03-01', '2027-04-30']; await deFora(google, 'novaior', 'America/New_York', '2027-03-09', '09:00', '10:00', ['RRULE:FREQ=WEEKLY;COUNT=5']);
  const era = ['2027-03-09 11:00-12:00', '2027-03-16 10:00-11:00', '2027-03-23 10:00-11:00', '2027-03-30 10:00-11:00', '2027-04-06 10:00-11:00'].map(x => x + ' De fora'); assert.deepEqual(await curto(...M), era);
  await fazer('apagar', (await ver('2027-03-30', '2027-03-30'))[0]); await fazer('mudar', { ...(await ver('2027-04-06', '2027-04-06'))[0], campos: { local: 'Só aqui' } });
  await fazer('mudar', { ...(await ver('2027-03-23', '2027-03-23'))[0], alcance: 'seguintes', novo: 'mvnova2', campos: { titulo: 'Outro nome' } });
  assert.deepEqual(await curto(...M), [era[0], era[1], '2027-03-23 10:00-11:00 Outro nome', '2027-04-06 10:00-11:00 Outro nome']); assert.deepEqual((await ver(...M)).map(e => e.local), ['', '', '', 'Só aqui']);
  assert.equal(google.lista('primary').find(e => e.id === 'mvnova2').start.timeZone, 'America/New_York', 'continua valendo no fuso em que nasceu');
  await fazer('mudar', { ...(await ver('2027-03-23', '2027-03-23'))[0], alcance: 'todos', campos: { dia: '2027-03-24', hora: '15:00', fim: '16:30' } }); assert.deepEqual((await curto('2027-03-20', '2027-04-30')), ['2027-03-24 15:00-16:30 Outro nome', '2027-04-07 15:00-16:30 Outro nome']);
  // regra nova a partir de um dia: vale a hora que ele vê nesse dia
  await fazer('mudar', { ...(await ver('2027-03-16', '2027-03-16'))[0], alcance: 'seguintes', novo: 'mvnova3', campos: { repete: { f: 'dia', vezes: 2 } } }); assert.deepEqual(await curto('2027-03-10', '2027-03-20'), ['2027-03-16 10:00-11:00 De fora', '2027-03-17 10:00-11:00 De fora']);
});

test('série de Tóquio, que aqui cai na véspera: texto e apagar funcionam; dia e hora só no Google, e nada estraga', async t => {
  const { a, fazer, curto, ver, google } = await abrir(t), M = ['2027-03-01', '2027-04-30']; await deFora(google, 'toquio', 'Asia/Tokyo', '2027-03-10', '09:00', '10:00', ['RRULE:FREQ=WEEKLY;BYDAY=WE;UNTIL=20270407T145959Z', 'EXDATE;TZID=Asia/Tokyo:20270331T090000']);
  const dias = async () => (await ver(...M)).map(e => `${e.dia.slice(5)} ${e.hora} ${e.titulo}`); assert.deepEqual(await dias(), ['03-09 21:00 De fora', '03-16 21:00 De fora', '03-23 21:00 De fora', '04-06 21:00 De fora']); const l = await ver(...M); assert.equal(l[0].repete.f, 'outra');
  await fazer('mudar', { ...l[1], alcance: 'seguintes', novo: 'mvtoq12', campos: { titulo: 'De perto' } }); assert.deepEqual(await dias(), ['03-09 21:00 De fora', '03-16 21:00 De perto', '03-23 21:00 De perto', '04-06 21:00 De perto']);
  const e = (await ver('2027-03-23', '2027-03-23'))[0]; for (const alcance of ['todos', 'seguintes']) { const r = await a('mudar', { op: nOp(), ...e, alcance, novo: 'mvtoq13', campos: { dia: '2027-03-23', hora: '20:00', fim: '21:00' } }); assert.equal(r.status, 400); assert.match(r.j.error.message, /outro fuso/); }
  assert.equal((await dias()).length, 4); await fazer('mudar', { ...e, campos: { dia: '2027-03-23', hora: '20:00', fim: '21:00' } }); assert.equal((await dias())[2], '03-23 20:00 De perto', 'só este dia, pode');
  await fazer('mudar', { ...(await ver('2027-03-16', '2027-03-16'))[0], alcance: 'todos', campos: { repete: { f: 'semana', dias: [2], ate: '2027-03-30' } } }); assert.deepEqual(await curto('2027-03-15', '2027-04-30'), ['2027-03-16 21:00-22:00 De perto', '2027-03-23 20:00-21:00 De perto'], 'regra nova vale no horário daqui; o dia pulado (30) e o mudado sozinho (23) ficam');
  assert.deepEqual((await ver('2027-03-16', '2027-03-16'))[0].repete, { f: 'semana', dias: [2], ate: '2027-03-30' });
});

test('"6 vezes" com um dia pulado não ganha uma vez a mais, e a última não some quando a hora anda', async t => {
  const { fazer, ver, google } = await abrir(t), dias = async () => (await ver('2027-03-01', '2027-07-30')).map(e => `${e.dia.slice(5)} ${e.hora}`);
  await fazer('criar', { id: 'mvseis1', titulo: 'Curso', dia: '2027-03-01', hora: '08:00', repete: { f: 'semana', vezes: 6 } }); await fazer('apagar', (await ver('2027-03-08', '2027-03-08'))[0]);
  await fazer('mudar', { ...(await ver('2027-03-01', '2027-03-01'))[0], alcance: 'todos', campos: { dia: '2027-03-02', hora: '09:00', fim: '10:00' } }); assert.deepEqual(await dias(), ['03-02', '03-16', '03-23', '03-30', '04-06'].map(d => d + ' 09:00'));
  await fazer('mudar', { ...(await ver('2027-03-23', '2027-03-23'))[0], alcance: 'seguintes', novo: 'mvseis2', campos: { titulo: 'Curso B' } }); assert.deepEqual(await dias(), ['03-02', '03-16', '03-23', '03-30', '04-06'].map(d => d + ' 09:00'));
  await fazer('apagar', { id: 'mvseis1', serie: 'mvseis1', original: '', alcance: 'todos' }); await fazer('apagar', { id: 'mvseis2', serie: 'mvseis2', original: '', alcance: 'todos' });
  await deFora(google, 'nahora', 'America/Sao_Paulo', '2027-05-03', '10:00', '11:00', ['RRULE:FREQ=WEEKLY;BYDAY=MO;UNTIL=20270517T130000Z']); // outros programas escrevem o fim na hora exata da última vez
  await fazer('mudar', { ...(await ver('2027-05-10', '2027-05-10'))[0], alcance: 'todos', campos: { dia: '2027-05-10', hora: '15:00', fim: '16:00' } }); assert.deepEqual(await dias(), ['05-03 15:00', '05-10 15:00', '05-17 15:00']);
});

test('o Google apaga a nota e o aviso que eram só de um dia a cada mudança na série: o servidor devolve, também se a rede cair no meio', async t => {
  const { a, fazer, ver, google } = await abrir(t), foto = async () => (await ver('2027-04-01', '2027-06-30')).map(e => `${e.dia.slice(5)} ${e.hora}-${e.fim} ${e.titulo}|${e.local}|${e.nota}|${e.avisos}`);
  const montarSerie = async s => { await fazer('criar', { id: s, titulo: 'Aula', dia: '2027-04-05', hora: '10:00', fim: '11:00', avisos: [5], repete: { f: 'semana', vezes: 6 } }); const l = await ver('2027-04-01', '2027-06-30');
    await fazer('mudar', { ...l[1], campos: { nota: 'levar livro', avisos: [30] } }); await fazer('mudar', { ...l[4], campos: { nota: 'prova', avisos: [], local: 'Auditório' } }); return ver('2027-04-01', '2027-06-30'); };
  const S = (t, ...x) => ['04-05', '04-12', '04-19', '04-26', '05-03', '05-10'].map((d, i) => `${d} 10:00-11:00 ${t[i] || t.at(-1)}|${i === 4 ? 'Auditório' : ''}|${i === 1 ? 'levar livro' : i === 4 ? 'prova' : ''}|${i === 1 ? 30 : i === 4 ? '' : 5}`).slice(...x);
  let n = 0; const limpar = async (...ids) => { for (const s of ids) await fazer('apagar', { id: s, serie: s, original: '', alcance: 'todos' }); };
  /** A k-ésima escrita chega ao Google, mas a resposta se perde; o aparelho manda o mesmo pedido de novo. */
  const comQueda = async (acao, corpo, k) => { let i = 0; google.depois = m => { if (m !== 'GET' && ++i === k) throw new TypeError('a resposta se perdeu'); }; const c = { op: nOp(), agenda: 'primary', ...corpo }; let r; for (let v = 0; v < 3; v++) { r = await a(acao, c); if (r.status !== 502) break; } google.depois = null; assert.equal(r.status, 200, JSON.stringify(r.j)); return i; };
  for (let k = 0; k < 7; k++) {
    const s = 'mvdev' + ++n, l = await montarSerie(s); assert.deepEqual(await foto(), S(['Aula']));
    const i = await comQueda('mudar', { ...l[2], alcance: 'todos', campos: { titulo: 'Curso' } }, k); assert.deepEqual(await foto(), S(['Curso']), `todos, queda na escrita ${k} de ${i}`);
    await comQueda('mudar', { ...l[3], alcance: 'seguintes', novo: s + 'b', campos: { titulo: 'Oficina' } }, k); assert.deepEqual(await foto(), S(['Curso', 'Curso', 'Curso', 'Oficina']), `os próximos, queda na escrita ${k}`);
    await comQueda('apagar', { ...l[2], alcance: 'seguintes' }, k); assert.deepEqual((await foto()).slice(0, 2), S(['Curso'], 0, 2), `apagar os próximos, queda na escrita ${k}`); assert.equal((await foto()).length, 5);
    await limpar(s, s + 'b');
  }
  // quinzenal que passa para a outra semana: repetir o pedido não pode andar duas vezes
  for (let k = 0; k < 3; k++) { const s = 'mvquin' + k; await fazer('criar', { id: s, titulo: 'Q', dia: '2027-04-05', hora: '10:00', repete: { f: 'semana', cada: 2, vezes: 3 } }); const l = await ver('2027-04-01', '2027-06-30'); await comQueda('mudar', { ...l[1], alcance: 'todos', campos: { dia: '2027-04-26', hora: '10:00', fim: '11:00' } }, k); assert.deepEqual((await foto()).map(x => x.slice(0, 5)), ['04-12', '04-26', '05-10'], 'queda ' + k); await limpar(s); }
});

test('todos com hora: vale também para o dia que tinha outra hora, mesmo quando só o fim muda', async t => {
  const { fazer, ver, curto } = await abrir(t); await fazer('criar', { id: 'mvfim01', titulo: 'S', dia: '2027-04-05', hora: '10:00', fim: '11:00', repete: { f: 'semana', vezes: 3 } }); const l = await ver('2027-04-01', '2027-04-30');
  await fazer('mudar', { ...l[1], campos: { dia: '2027-04-13', hora: '15:00', fim: '15:30' } }); await fazer('mudar', { ...l[0], alcance: 'todos', campos: { dia: '2027-04-05', hora: '10:00', fim: '11:30' } });
  assert.deepEqual(await curto('2027-04-01', '2027-04-30'), ['2027-04-05', '2027-04-12', '2027-04-19'].map(d => d + ' 10:00-11:30 S'));
});

test('dia inteiro no meio de uma série com o aviso padrão: ao ganhar hora com todos, volta a avisar', async t => {
  const { fazer, ver } = await abrir(t), avisos = async () => (await ver('2027-04-01', '2027-04-30')).map(e => `${e.dia.slice(8)} ${e.hora} ${e.avisos}`);
  await fazer('criar', { id: 'mvpad01', titulo: 'S', dia: '2027-04-05', hora: '10:00', fim: '11:00', repete: { f: 'semana', vezes: 3 } }); const l = await ver('2027-04-01', '2027-04-30');
  await fazer('mudar', { ...l[1], campos: { dia: '2027-04-12', hora: '', diaFim: '2027-04-12' } }); await fazer('mudar', { ...l[2], campos: { avisos: [] } }); assert.deepEqual(await avisos(), ['05 10:00 null', '12  ', '19 10:00 ']);
  await fazer('mudar', { ...l[0], alcance: 'todos', campos: { dia: '2027-04-05', hora: '16:00', fim: '17:00' } }); assert.deepEqual(await avisos(), ['05 16:00 null', '12 16:00 null', '19 16:00 '], 'o que ele deixou sem aviso continua sem');
});
