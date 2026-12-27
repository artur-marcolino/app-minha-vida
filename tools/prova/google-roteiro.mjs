// O roteiro da Agenda, passo a passo, para rodar igual no Google de mentira e no de verdade (google-de-verdade.mjs). Nomes inventados, sem convidados,
// de março a julho de 2027. Avisos desligados, fora os passos do próprio aviso.
import { montar } from '../test/servidor-de-teste.mjs';

const V3 = 'https://www.googleapis.com/calendar/v3';
export const limpo = x => String(x).replace(/[\w.+-]+@(?!group\.calendar)[\w.-]+/g, m => /@\d{4}-/.test(m) ? m : '(e-mail)');
/** Roda o roteiro contra um Google (g.atender) e devolve, por passo, a resposta e o que ficou na agenda, sem nada que mude de uma vez para outra. */
export async function fotografar(t, { g, agenda, perder, ponto = () => {} }) {
  const s = await montar(t, { google: g }), p = 'mvt' + Date.now().toString(32), fotos = [], sem = x => limpo(JSON.stringify(x)).replaceAll(p, '');
  const cru = async (m, c, b) => { const r = await g.atender(`${V3}/calendars/${encodeURIComponent(agenda)}/events${c}`, { method: m, ...(b ? { body: JSON.stringify(b) } : {}) }); return { status: r.status, j: r.status === 204 ? null : await r.json() }; };
  await roteiro({ a: (acao, c) => s.api('POST', '/agenda/' + acao, c), cru, perder, agenda, p, anotar: (nome, r, l) => {
    const foto = typeof l === 'string' ? [l] : l.map(e => sem({ d: `${e.dia} ${e.hora}-${e.fim} a ${e.diaFim}`, t: e.titulo, nota: e.nota, local: e.local, avisos: e.avisos, id: e.id, serie: e.serie, original: e.original, repete: e.repete, organizo: e.organizo, convidados: e.convidados, organizador: e.organizador }));
    fotos.push({ nome, r: sem(r), foto }); ponto();
  } });
  return fotos;
}

/** a(acao, corpo) = POST /api/agenda/<acao>; cru(metodo, caminho, corpo) = direto no Google, pela trava; perder(n) = as próximas n escritas perdem a resposta. */
export async function roteiro({ a, cru, perder, agenda, p, anotar }) {
  let n = 0; const id = x => p + x, op = () => `${p}op${++n}aa`, SP = 'America/Sao_Paulo';
  const ver = async (de, ate) => { const r = await a('eventos', { de, ate, agendas: [agenda] }); if (r.status !== 200 || r.j.falhas.length) throw new Error('não listou: ' + JSON.stringify(r.j)); return r.j.eventos; };
  const um = async dia => { const l = await ver(dia, dia); if (l.length !== 1) throw new Error(`${dia}: ${l.length} compromissos`); return l[0]; };
  const fazer = async (acao, corpo) => { const r = await a(acao, { op: op(), agenda, ...(acao === 'criar' ? { avisos: [] } : {}), ...corpo }); return r.status === 200 ? 'ok' : `${r.status} ${r.j?.error?.code}: ${r.j?.error?.message}`; };
  const limpar = async s => { await fazer('apagar', { id: s, serie: s, original: '', alcance: 'todos' }); };
  /** Faz e fotografa. Um passo que falha não derruba os outros. */
  const passo = async (nome, de, ate, f) => { let r; try { r = await f(); } catch (e) { r = 'ERRO ' + e.message; } anotar(nome, r, await ver(de, ate).catch(e => 'ERRO ' + e.message)); };

  /* ---------- um compromisso só ---------- */
  const D = ['2027-03-01', '2027-03-04'];
  await passo('criar com local e nota', ...D, () => fazer('criar', { id: id('um'), titulo: 'Dentista inventado', nota: 'Levar exame & ficha\nsegunda linha: ção', local: 'Rua das Acácias, 12', dia: '2027-03-02', hora: '14:30', fim: '15:10' }));
  await passo('mudar só o texto', ...D, async () => fazer('mudar', { ...await um('2027-03-02'), campos: { titulo: 'Dentista novo' } }));
  await passo('tirar o local e a nota', ...D, async () => fazer('mudar', { ...await um('2027-03-02'), campos: { local: '', nota: '' } }));
  for (const [t, avisos] of [['10 e 60 minutos', [10, 60]], ['na hora', [0]], ['o padrão da agenda', null], ['cinco', [5, 10, 15, 30, 40320]], ['nenhum', []]]) await passo('aviso: ' + t, ...D, async () => fazer('mudar', { ...await um('2027-03-02'), campos: { avisos } }));
  await passo('vira dia inteiro, de 2 a 3', ...D, async () => fazer('mudar', { ...await um('2027-03-02'), campos: { dia: '2027-03-02', hora: '', fim: '', diaFim: '2027-03-03' } }));
  await passo('volta a ter hora', ...D, async () => fazer('mudar', { ...await um('2027-03-02'), campos: { dia: '2027-03-03', hora: '08:00', fim: '09:00', diaFim: '2027-03-03' } }));
  await passo('apagar', ...D, async () => fazer('apagar', await um('2027-03-03')));
  await passo('apagar de novo', ...D, () => fazer('apagar', { id: id('um') }));
  await passo('mudar o que já foi apagado', ...D, () => fazer('mudar', { id: id('um'), campos: { titulo: 'Fantasma' } }));
  await passo('mudar o dia do que já foi apagado', ...D, () => fazer('mudar', { id: id('um'), campos: { dia: '2027-03-02', hora: '10:00', fim: '11:00' } }));
  await passo('criar com um id já usado e apagado', ...D, () => fazer('criar', { id: id('um'), titulo: 'De novo', dia: '2027-03-02', hora: '10:00' }));
  await passo('ocorrência apagada: mudar', '2027-03-20', '2027-04-02', async () => { await fazer('criar', { id: id('some'), titulo: 'Some', dia: '2027-03-22', hora: '10:00', repete: { f: 'semana', vezes: 2 } }); const e = await um('2027-03-29'); await fazer('apagar', e); return fazer('mudar', { ...e, campos: { titulo: 'Fantasma' } }); });
  await limpar(id('some'));
  await passo('mudar o que nunca existiu', ...D, () => fazer('mudar', { id: id('nada'), campos: { titulo: 'x' } }));

  /* ---------- a noite daqui já é o dia seguinte em UTC ---------- */
  const N = ['2027-03-08', '2027-03-31'];
  await passo('21:30 às 23:30', ...N, () => fazer('criar', { id: id('noite'), titulo: 'Cinema', dia: '2027-03-10', hora: '21:30', fim: '23:30' }));
  await passo('passa da meia-noite', ...N, () => fazer('criar', { id: id('virada'), titulo: 'Plantão', dia: '2027-03-11', hora: '23:00', fim: '01:00', diaFim: '2027-03-12' }));
  await passo('série às 22:30 até o dia 24', ...N, () => fazer('criar', { id: id('tarde'), titulo: 'Leitura', dia: '2027-03-09', hora: '22:30', fim: '23:15', repete: { f: 'semana', dias: [2, 3], ate: '2027-03-24' } }));
  await passo('dia inteiro todo dia até o dia 14', ...N, () => fazer('criar', { id: id('dias'), titulo: 'Regar', dia: '2027-03-12', repete: { f: 'dia', ate: '2027-03-14' } }));
  await passo('os próximos, às 23:30', ...N, async () => fazer('mudar', { ...(await ver('2027-03-16', '2027-03-16'))[0], alcance: 'seguintes', novo: id('tarde2'), campos: { dia: '2027-03-16', hora: '23:30', fim: '23:50' } }));
  await passo('só um dia de noite, apagado', ...N, async () => fazer('apagar', (await ver('2027-03-17', '2027-03-17'))[0]));
  await passo('todos de volta para as 22:00', ...N, async () => fazer('mudar', { ...(await ver('2027-03-23', '2027-03-23'))[0], alcance: 'todos', campos: { dia: '2027-03-23', hora: '22:00', fim: '22:45' } }));
  for (const x of ['noite', 'virada']) await fazer('apagar', { id: id(x) }); for (const x of ['tarde', 'tarde2', 'dias']) await limpar(id(x));

  /* ---------- este, os próximos e todos ---------- */
  const S = ['2027-04-05', '2027-05-14'];
  await passo('série segunda e sexta', ...S, () => fazer('criar', { id: id('serie'), titulo: 'Reunião', dia: '2027-04-05', hora: '10:00', fim: '11:00', local: 'Sala 1', repete: { f: 'semana', dias: [1, 5] } }));
  await passo('este: outro dia e hora', ...S, async () => fazer('mudar', { ...await um('2027-04-09'), campos: { dia: '2027-04-10', hora: '09:00', fim: '09:30' } }));
  await passo('este: só o local', ...S, async () => fazer('mudar', { ...await um('2027-04-12'), campos: { local: 'Sala 9' } }));
  await passo('este: só o aviso', ...S, async () => fazer('mudar', { ...await um('2027-05-07'), campos: { avisos: [20] } }));
  await passo('este: apagar', ...S, async () => fazer('apagar', await um('2027-04-16')));
  await passo('este: apagar de novo', ...S, () => fazer('apagar', { id: id('serie') + '_20270416T130000Z', serie: id('serie'), original: '2027-04-16T10:00' }));
  await passo('este: vira dia inteiro', ...S, async () => fazer('mudar', { ...await um('2027-04-30'), campos: { dia: '2027-04-30', hora: '', fim: '', diaFim: '2027-04-30' } }));
  await passo('todos: o título', ...S, async () => fazer('mudar', { ...await um('2027-04-19'), alcance: 'todos', campos: { titulo: 'Reunião geral' } }));
  await passo('todos: o aviso', ...S, async () => fazer('mudar', { ...await um('2027-04-19'), alcance: 'todos', campos: { avisos: [5] } }));
  await passo('todos: o aviso padrão', ...S, async () => fazer('mudar', { ...await um('2027-04-19'), alcance: 'todos', campos: { avisos: null } }));
  await passo('este: sem aviso', ...S, async () => fazer('mudar', { ...await um('2027-04-26'), campos: { avisos: [] } }));
  await passo('todos: a hora', ...S, async () => fazer('mudar', { ...await um('2027-04-19'), alcance: 'todos', campos: { dia: '2027-04-19', hora: '16:00', fim: '17:00' } }));
  await passo('todos: segunda vira terça', ...S, async () => fazer('mudar', { ...await um('2027-04-19'), alcance: 'todos', campos: { dia: '2027-04-20', hora: '16:00', fim: '17:00' } }));
  await passo('os próximos: título e hora, a partir de 27', ...S, async () => fazer('mudar', { ...await um('2027-04-27'), alcance: 'seguintes', novo: id('serie2'), campos: { titulo: 'Reunião nova', dia: '2027-04-27', hora: '08:00', fim: '08:30' } }));
  await passo('os próximos: aviso e depois padrão, a partir de 30/4', ...S, async () => { await fazer('mudar', { ...await um('2027-04-30'), alcance: 'seguintes', novo: id('serie4'), campos: { avisos: [25] } }); return fazer('mudar', { ...await um('2027-05-04'), alcance: 'seguintes', novo: id('serie5'), campos: { avisos: null } }); });
  await passo('os próximos: só o local, a partir de 4/5', ...S, async () => fazer('mudar', { ...await um('2027-05-04'), alcance: 'seguintes', novo: id('serie3'), campos: { local: 'Sala 3' } }));
  await passo('apagar os próximos, a partir de 11/5', ...S, async () => fazer('apagar', { ...await um('2027-05-11'), alcance: 'seguintes' }));
  await passo('apagar todos da última', ...S, async () => fazer('apagar', { ...await um('2027-05-04'), alcance: 'todos' }));
  await passo('apagar todos da primeira', ...S, async () => fazer('apagar', { ...await um('2027-04-20'), alcance: 'todos' }));
  for (const x of ['serie', 'serie2', 'serie3', 'serie4', 'serie5']) await limpar(id(x));

  await passo('seis vezes', ...S, () => fazer('criar', { id: id('conta'), titulo: 'Curso', dia: '2027-04-05', hora: '08:00', fim: '09:00', repete: { f: 'semana', vezes: 6 } }));
  await passo('a quinta apagada', ...S, async () => fazer('apagar', await um('2027-05-03')));
  await passo('os próximos não recomeçam a conta', ...S, async () => fazer('mudar', { ...await um('2027-04-19'), alcance: 'seguintes', novo: id('conta2'), campos: { dia: '2027-04-19', hora: '18:00', fim: '19:00' } }));
  await passo('todos: outro dia da semana', ...S, async () => fazer('mudar', { ...await um('2027-04-26'), alcance: 'todos', campos: { dia: '2027-04-27', hora: '07:00', fim: '08:00' } }));
  await passo('os próximos de novo, depois do dia pulado', ...S, async () => fazer('mudar', { ...await um('2027-05-11'), alcance: 'seguintes', novo: id('conta3'), campos: { titulo: 'Curso B' } }));
  for (const x of ['conta', 'conta2', 'conta3']) await limpar(id(x));

  await passo('natação', ...S, () => fazer('criar', { id: id('fret'), titulo: 'Natação', dia: '2027-04-05', hora: '07:20', repete: { f: 'semana', dias: [1, 2, 5], ate: '2027-04-23' } }));
  await passo('natação: dois dias mexidos', ...S, async () => { await fazer('mudar', { ...await um('2027-04-13'), campos: { dia: '2027-04-13', hora: '09:00', fim: '10:00' } }); return fazer('mudar', { ...await um('2027-04-23'), campos: { local: 'Outra praça' } }); });
  await passo('natação: os próximos, o título', ...S, async () => fazer('mudar', { ...await um('2027-04-09'), alcance: 'seguintes', novo: id('fret2'), campos: { titulo: 'Ônibus' } }));
  await passo('natação: os próximos, segunda vira quarta', ...S, async () => fazer('mudar', { ...await um('2027-04-12'), alcance: 'seguintes', novo: id('fret3'), campos: { dia: '2027-04-14', hora: '08:00', fim: '09:00' } }));
  for (const x of ['fret', 'fret2', 'fret3']) await limpar(id(x));

  /* ---------- mês, ano, quinzena, deixar e passar a repetir ---------- */
  const M = ['2027-03-01', '2027-07-31'];
  await passo('todo dia 31, dia inteiro, até julho', ...M, () => fazer('criar', { id: id('mes'), titulo: 'Aluguel', dia: '2027-03-31', repete: { f: 'mes', ate: '2027-07-31' } }));
  await passo('todos para o dia 30', ...M, async () => fazer('mudar', { ...await um('2027-05-31'), alcance: 'todos', campos: { dia: '2027-05-30', hora: '', diaFim: '2027-05-30' } }));
  await passo('todos ganham hora', ...M, async () => fazer('mudar', { ...await um('2027-05-30'), alcance: 'todos', campos: { dia: '2027-05-30', hora: '23:30', fim: '23:50' } }));
  await passo('todos voltam a dia inteiro', ...M, async () => fazer('mudar', { ...await um('2027-05-30'), alcance: 'todos', campos: { dia: '2027-05-30', hora: '', diaFim: '2027-05-30' } }));
  await passo('os próximos param de repetir', ...M, async () => fazer('mudar', { ...await um('2027-06-30'), alcance: 'seguintes', novo: id('mes2'), campos: { repete: null, titulo: 'Último' } }));
  await passo('passa a repetir 3 dias', ...M, async () => fazer('mudar', { ...await um('2027-06-30'), campos: { repete: { f: 'dia', vezes: 3 } } }));
  await passo('todos param de repetir', ...M, async () => fazer('mudar', { ...await um('2027-04-30'), alcance: 'todos', campos: { repete: null } }));
  for (const x of ['mes', 'mes2']) await limpar(id(x));
  await passo('quinzenal, domingo e quarta', ...M, () => fazer('criar', { id: id('quinsen'), titulo: 'Feira', dia: '2027-03-07', hora: '09:00', repete: { f: 'semana', dias: [0, 3], cada: 2, ate: '2027-05-10' } }));
  await passo('começa num dia fora da regra', ...M, () => fazer('criar', { id: id('fora'), titulo: 'Ginástica', dia: '2027-06-02', hora: '06:00', repete: { f: 'semana', dias: [1], ate: '2027-06-30' } }));
  await passo('todos: regra nova', ...M, async () => fazer('mudar', { ...await um('2027-06-14'), alcance: 'todos', campos: { repete: { f: 'semana', dias: [1, 4], ate: '2027-06-20' } } }));
  for (const x of ['quinsen', 'fora']) await limpar(id(x));

  /* ---------- a série que o aparelho criou sem rede: ele ainda não conhece o id da ocorrência ---------- */
  await passo('serie@original com hora', ...S, async () => { await fazer('criar', { id: id('semid'), titulo: 'Aula', dia: '2027-04-05', hora: '22:00', fim: '23:10', repete: { f: 'semana', ate: '2027-05-03' } }); return fazer('mudar', { id: id('semid') + '@2027-04-12T22:00', serie: id('semid'), original: '2027-04-12T22:00', campos: { local: 'Sala 9' } }); });
  await passo('serie@original, apagar', ...S, () => fazer('apagar', { id: id('semid') + '@2027-04-19T22:00', serie: id('semid'), original: '2027-04-19T22:00' }));
  await passo('serie@original, dia inteiro', ...S, async () => { await fazer('criar', { id: id('semid2'), titulo: 'Rega', dia: '2027-04-06', repete: { f: 'semana', ate: '2027-05-03' } }); return fazer('mudar', { id: id('semid2') + '@2027-04-13', serie: id('semid2'), original: '2027-04-13', campos: { titulo: 'Rega dupla' } }); });
  await passo('serie@original que não existe', ...S, () => fazer('mudar', { id: id('semid2') + '@2027-04-14', serie: id('semid2'), original: '2027-04-14', campos: { titulo: 'x' } }));
  for (const x of ['semid', 'semid2']) await limpar(id(x));

  /* ---------- a rede cai depois que o Google já fez, e o aparelho manda de novo ---------- */
  const F = ['2027-06-01', '2027-07-09'];
  /** Perde a resposta da k-ésima escrita e repete o mesmo pedido até dar certo, como a fila do aparelho. */
  const repetir = async (acao, corpo, k = 1) => { const c = { op: op(), agenda, ...(acao === 'criar' ? { avisos: [] } : {}), ...corpo }, s = []; perder(k); for (let i = 0; i < 4; i++) { const r = await a(acao, c); s.push(r.status === 200 ? 'ok' : `${r.status} ${r.j?.error?.code}`); if (r.status !== 502) break; } perder(0); return s.join(', '); };
  await passo('queda: criar', ...F, () => repetir('criar', { id: id('q1'), titulo: 'Queda', dia: '2027-06-01', hora: '10:00' }));
  await passo('queda: mudar', ...F, async () => repetir('mudar', { ...await um('2027-06-01'), campos: { dia: '2027-06-02', hora: '11:00', fim: '12:00', titulo: 'Queda 2' } }));
  await passo('queda: apagar', ...F, async () => repetir('apagar', await um('2027-06-02')));
  await passo('queda: criar série', ...F, () => repetir('criar', { id: id('q2'), titulo: 'Série', dia: '2027-06-01', hora: '22:10', fim: '23:00', repete: { f: 'semana' } }));
  await passo('queda: este', ...F, async () => repetir('mudar', { ...await um('2027-06-08'), campos: { dia: '2027-06-09', hora: '08:00', fim: '09:00' } }));
  for (const [k, dia] of [[1, '2027-06-15'], [2, '2027-06-22'], [3, '2027-06-29']]) await passo(`queda: os próximos, na escrita ${k}`, ...F, async () => { await fazer('mudar', { ...await um('2027-07-06'), campos: { local: 'Só aqui ' + k } }); return repetir('mudar', { ...await um(dia), alcance: 'seguintes', novo: id('q3' + 'abc'[k - 1]), campos: { titulo: 'Próximos ' + k } }, k); });
  await passo('queda: todos, com o dia', ...F, async () => repetir('mudar', { ...await um('2027-07-06'), alcance: 'todos', campos: { dia: '2027-07-07', hora: '20:00', fim: '20:30' } }));
  await passo('queda: apagar os próximos', ...F, async () => repetir('apagar', { ...await um('2027-07-07'), alcance: 'seguintes' }));
  await passo('queda: apagar todos', ...F, async () => repetir('apagar', { ...await um('2027-06-01'), alcance: 'todos' }));
  for (const x of ['q1', 'q2', 'q3a', 'q3b', 'q3c']) await limpar(id(x));

  /* ---------- o que nasceu fora do app: outro fuso, regra que o app não escreve, dia pulado ---------- */
  const de = (dt, timeZone) => ({ dateTime: dt, timeZone }), off = { reminders: { useDefault: false, overrides: [] } }, novo = async b => { const r = await cru('POST', '', { ...off, ...b }); return r.status === 200 ? 'ok' : `${r.status} ${r.j?.error?.message}`; };
  await passo('de fora: Nova York, com o relógio de verão no meio', ...N, () => novo({ id: id('nova'), summary: 'Chamada de fora', start: de('2027-03-09T09:00:00', 'America/New_York'), end: de('2027-03-09T10:00:00', 'America/New_York'), recurrence: ['RRULE:FREQ=WEEKLY;COUNT=4'] }));
  await passo('de fora: Nova York, este', ...N, async () => fazer('mudar', { ...await um('2027-03-16'), campos: { titulo: 'Chamada mudada' } }));
  await passo('de fora: Nova York, todos, o título', ...N, async () => fazer('mudar', { ...await um('2027-03-23'), alcance: 'todos', campos: { titulo: 'Chamada nova' } }));
  await passo('de fora: Nova York, apagar os próximos', ...N, async () => fazer('apagar', { ...await um('2027-03-30'), alcance: 'seguintes' }));
  await passo('de fora: Nova York, os próximos, o local', ...N, async () => fazer('mudar', { ...await um('2027-03-23'), alcance: 'seguintes', novo: id('nova2'), campos: { local: 'Sala azul' } }));
  await passo('de fora: Nova York, todos, a hora', ...N, async () => fazer('mudar', { ...await um('2027-03-16'), alcance: 'todos', campos: { dia: '2027-03-16', hora: '15:00', fim: '16:00' } }));
  for (const x of ['nova', 'nova2']) await limpar(id(x));
  await passo('de fora: Nova York, os próximos, com um dia apagado, um pulado e um mudado', '2027-03-08', '2027-04-30', async () => { await novo({ id: id('novb'), summary: 'Outra de fora', start: de('2027-03-09T09:00:00', 'America/New_York'), end: de('2027-03-09T10:00:00', 'America/New_York'), recurrence: ['RRULE:FREQ=WEEKLY;COUNT=7', 'EXDATE;TZID=America/New_York:20270406T090000'] }); await fazer('apagar', await um('2027-03-30')); await fazer('mudar', { ...await um('2027-04-13'), campos: { dia: '2027-04-14', hora: '18:00', fim: '19:00' } }); return fazer('mudar', { ...await um('2027-03-23'), alcance: 'seguintes', novo: id('novc'), campos: { titulo: 'Nome novo' } }); });
  for (const x of ['novb', 'novc']) await limpar(id(x));
  await passo('de fora: Tóquio, que aqui é a noite da véspera', ...N, () => novo({ id: id('toq'), summary: 'Aula de longe', start: de('2027-03-10T09:00:00', 'Asia/Tokyo'), end: de('2027-03-10T10:00:00', 'Asia/Tokyo'), recurrence: ['RRULE:FREQ=WEEKLY;BYDAY=WE;UNTIL=20270324T145959Z'] }));
  await passo('de fora: Tóquio, todos, o local', ...N, async () => fazer('mudar', { ...await um('2027-03-16'), alcance: 'todos', campos: { local: 'Lá' } }));
  await passo('de fora: Tóquio, todos, a hora: recusa', ...N, async () => fazer('mudar', { ...await um('2027-03-16'), alcance: 'todos', campos: { dia: '2027-03-16', hora: '20:00', fim: '21:00' } }));
  await passo('de fora: Tóquio, um dia apagado e outro mudado', ...N, async () => { await fazer('mudar', { ...await um('2027-03-23'), campos: { local: 'Só aqui' } }); return fazer('apagar', await um('2027-03-09')); });
  await passo('de fora: Tóquio, os próximos, o título', ...N, async () => fazer('mudar', { ...await um('2027-03-16'), alcance: 'seguintes', novo: id('toq2'), campos: { titulo: 'Aula de perto' } }));
  await passo('de fora: Tóquio, os próximos, regra nova', ...N, async () => fazer('mudar', { ...await um('2027-03-23'), alcance: 'seguintes', novo: id('toq3'), campos: { repete: { f: 'dia', vezes: 3 } } }));
  for (const x of ['toq', 'toq2', 'toq3']) await limpar(id(x));
  await passo('de fora: segunda terça do mês', ...M, () => novo({ id: id('terca'), summary: 'Conselho', start: de('2027-03-09T19:00:00', SP), end: de('2027-03-09T20:00:00', SP), recurrence: ['RRULE:FREQ=MONTHLY;BYDAY=2TU;COUNT=5'] }));
  await passo('de fora: segunda terça, todos, a hora', ...M, async () => fazer('mudar', { ...await um('2027-04-13'), alcance: 'todos', campos: { dia: '2027-04-13', hora: '18:00', fim: '19:00' } }));
  await passo('de fora: segunda terça, os próximos, o título', ...M, async () => fazer('mudar', { ...await um('2027-05-11'), alcance: 'seguintes', novo: id('terca2'), campos: { titulo: 'Conselho novo' } }));
  for (const x of ['terca', 'terca2']) await limpar(id(x));
  await passo('de fora: dias pulados (EXDATE) em UTC', ...N, () => novo({ id: id('pula'), summary: 'Coral', start: de('2027-03-08T22:00:00', SP), end: de('2027-03-08T23:00:00', SP), recurrence: ['RRULE:FREQ=DAILY;UNTIL=20270316T025959Z', 'EXDATE:20270311T010000Z,20270313T010000Z'] }));
  await passo('de fora: dias pulados, todos, a hora', ...N, async () => fazer('mudar', { ...await um('2027-03-09'), alcance: 'todos', campos: { dia: '2027-03-09', hora: '20:00', fim: '21:00' } }));
  await limpar(id('pula'));
  await passo('de fora: o fim na hora exata da última vez, todos, mais tarde', ...N, async () => { await novo({ id: id('fim'), summary: 'Importada', start: de('2027-03-08T10:00:00', SP), end: de('2027-03-08T11:00:00', SP), recurrence: ['RRULE:FREQ=WEEKLY;BYDAY=MO;UNTIL=20270322T130000Z'] }); return fazer('mudar', { ...await um('2027-03-15'), alcance: 'todos', campos: { dia: '2027-03-15', hora: '15:00', fim: '16:00' } }); });
  await limpar(id('fim'));

  /* ---------- direto no Google, sem o servidor no meio: as manias dele que o servidor conserta, e que o de mentira precisa ter ---------- */
  const pop = (...m) => ({ useDefault: false, overrides: m.map(minutes => ({ method: 'popup', minutes })) }), hs = (d, a, b) => ({ start: de(`${d}T${a}:00`, SP), end: de(`${d}T${b}:00`, SP) });
  const patch = async (c, b) => { const r = await cru('PATCH', '/' + c, b); return `${r.status} ${r.j?.status || ''}`; }, oc = (x, d, h = '13') => `${id(x)}_202704${d}T${h}0000Z`;
  const mexida = async x => { await cru('POST', '', { id: id(x), summary: 'Mexida', location: 'L1', ...hs('2027-04-05', '10:00', '11:00'), reminders: pop(5), recurrence: ['RRULE:FREQ=WEEKLY;COUNT=5'] });
    await patch(oc(x, '12'), { summary: 'Só dela', location: 'L2', description: 'própria', reminders: pop(20) }); await patch(oc(x, '19'), { ...hs('2027-04-20', '15:00', '15:30'), reminders: pop(30) }); await cru('DELETE', '/' + oc(x, '26')); };
  await passo('direto: três dias mexidos', ...S, async () => { await mexida('crua'); return 'ok'; });
  await passo('direto: série, o local', ...S, () => patch(id('crua'), { location: 'L3' }));
  await passo('direto: série, dura mais', ...S, () => patch(id('crua'), { end: de('2027-04-05T11:30:00', SP) }));
  await passo('direto: série, aviso padrão', ...S, () => patch(id('crua'), { reminders: { useDefault: true, overrides: [] } }));
  await passo('direto: aviso próprio com a série no padrão', ...S, async () => { await patch(oc('crua', '12'), { reminders: pop(20), description: 'de novo' }); return patch(id('crua'), { summary: 'Outro nome' }); });
  await passo('direto: série com nota', ...S, async () => { await patch(id('crua'), { description: 'da série' }); await patch(oc('crua', '12'), { description: 'própria' }); return patch(id('crua'), { location: 'L4' }); });
  await passo('direto: série, só o corte', ...S, async () => { await patch(id('crua'), { description: '' }); await patch(oc('crua', '12'), { description: 'mais uma', reminders: pop(40) }); return patch(id('crua'), { recurrence: ['RRULE:FREQ=WEEKLY;UNTIL=20270425T025959Z'] }); });
  await passo('direto: série, a hora', ...S, () => patch(id('crua'), hs('2027-04-05', '16:00', '17:00')));
  await passo('direto: apagada, mudar', ...S, async () => { await cru('DELETE', '/' + id('crua')); return patch(id('crua'), { summary: 'Fantasma' }); });
  await passo('direto: apagada, volta', ...S, () => patch(id('crua'), { status: 'confirmed' }));
  await passo('direto: aviso padrão com avisos antigos', ...S, async () => { await cru('POST', '', { id: id('crub'), summary: 'Aviso', ...hs('2027-04-06', '10:00', '11:00'), reminders: pop(10) }); return patch(id('crub'), { reminders: { useDefault: true } }); });
  await passo('direto: data por cima da hora', ...S, () => patch(id('crub'), { start: { date: '2027-04-06' }, end: { date: '2027-04-07' } }));
  await passo('direto: dia inteiro com aviso padrão, depois com hora', ...S, async () => { const x = []; x.push(await patch(id('crub'), { start: { date: '2027-04-06', dateTime: null, timeZone: null }, end: { date: '2027-04-07', dateTime: null, timeZone: null }, reminders: { useDefault: true, overrides: [] } })); const h = hs('2027-04-06', '10:00', '11:00'); x.push(await patch(id('crub'), { start: { ...h.start, date: null }, end: { ...h.end, date: null } })); return x.join(', '); });
  for (const x of ['crua', 'crub']) await limpar(id(x));
}
