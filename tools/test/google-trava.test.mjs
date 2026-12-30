// A trava da prova no Google de verdade (tools/prova/google-trava.mjs), aqui contra o Google de mentira: nada fora da agenda de teste passa.
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { criarGoogle } from '../../ferramentas/google-falso.mjs';
import { fetchTravado, trava } from '../prova/google-trava.mjs';

const TESTE = 'c_0123456789abcdef0123456789abcdef@group.calendar.google.com', OUTRA = 'c_ffffffffffffffffffffffffffffffff@group.calendar.google.com', AGORA = Date.parse('2026-12-27T03:00:00Z');
const V3 = 'https://www.googleapis.com/calendar/v3', E = id => `${V3}/calendars/${encodeURIComponent(id)}/events`;
const bom = { id: 'mvteste1', summary: 'Aula inventada', start: { dateTime: '2027-03-01T10:00:00', timeZone: 'America/Sao_Paulo' }, end: { dateTime: '2027-03-01T11:00:00', timeZone: 'America/Sao_Paulo' }, reminders: { useDefault: false, overrides: [] } };

test('só aceita o id de uma agenda criada para o teste', () => {
  for (const id of ['primary', '', undefined, null, 'eu@gmail.com', 'eu@exemplo.com.br', 'pt.brazilian#holiday@group.v.calendar.google.com', '@group.calendar.google.com', TESTE + '/x', ' ' + TESTE, TESTE.toUpperCase()]) assert.throws(() => trava(id, AGORA), /TRAVA/, String(id));
  assert.equal(typeof trava(TESTE, AGORA), 'function');
});

test('recusa a principal, qualquer outra agenda e tudo o que não seja evento da agenda de teste', () => {
  const c = trava(TESTE, AGORA), corpo = JSON.stringify(bom), passa = [['GET', E(TESTE) + '?maxResults=1'], ['GET', E(TESTE) + '/mvteste1'], ['GET', E(TESTE) + '/mvteste1/instances?showDeleted=true'], ['POST', E(TESTE), corpo], ['PATCH', E(TESTE) + '/mvteste1_20270301T130000Z', '{"summary":"x"}'], ['DELETE', E(TESTE) + '/mvteste1?sendUpdates=none']];
  for (const x of passa) c(...x);
  const outras = ['primary', OUTRA, 'eu@gmail.com', TESTE + 'x', 'x' + TESTE, TESTE.replace('c_0', 'c_1')];
  for (const id of outras) for (const [m, b] of [['GET'], ['POST', corpo], ['PATCH', '{"summary":"x"}'], ['DELETE']]) assert.throws(() => c(m, E(id) + (m === 'PATCH' || m === 'DELETE' ? '/mvteste1' : ''), b), /TRAVA/, `${m} ${id}`);
  for (const u of [`${V3}/users/me/calendarList`, `${V3}/calendars`, `${V3}/calendars/${encodeURIComponent(TESTE)}`, `${V3}/calendars/${encodeURIComponent(TESTE)}/clear`, `${V3}/calendars/${encodeURIComponent(TESTE)}/acl`, `${E(TESTE)}/../../primary/events`, `${E(TESTE)}/..%2f..%2fprimary%2fevents`, `${E(TESTE)}/quickAdd/x`, E(TESTE).replace('https:', 'http:'), E(TESTE).replace('www.googleapis.com', 'www.googleapis.com.exemplo.com'), E(TESTE).replace('https://', 'https://a:b@'),
    `${V3}/calendars/${TESTE}/events`]) for (const m of ['GET', 'POST', 'DELETE']) assert.throws(() => c(m, u, m === 'POST' ? corpo : undefined), /TRAVA/, `${m} ${u}`);
  for (const [m, u, b] of [['POST', E(TESTE) + '/mvteste1/move?destination=primary'], ['POST', E(TESTE) + '/import', corpo], ['POST', E(TESTE) + '/watch', corpo], ['DELETE', E(TESTE)], ['PATCH', E(TESTE), '{}'], ['PUT', E(TESTE) + '/mvteste1', corpo], ['DELETE', E(TESTE) + '/mvteste1/instances'], ['DELETE', E(TESTE) + '/mvteste1?sendUpdates=all'], ['POST', E(TESTE) + '?conferenceDataVersion=1', corpo], ['POST', E(TESTE) + '?sendNotifications=true', corpo]]) assert.throws(() => c(m, u, b), /TRAVA/, `${m} ${u}`);
  for (const ruim of [{ attendees: [{ email: 'x@exemplo.com' }] }, { conferenceData: {} }, { organizer: {} }, { status: 'cancelled' }, { attachments: [] }, { description: 'https://meet.google.com/abc' }, { reminders: { useDefault: false, overrides: [{ method: 'email', minutes: 5 }] } }, { start: { date: '2027-01-20' } }, { start: { dateTime: '2026-12-27T10:00:00' } }, { start: { date: 'x' } }, { start: undefined }]) assert.throws(() => c('POST', E(TESTE), JSON.stringify({ ...bom, ...ruim })), /TRAVA/, JSON.stringify(ruim));
  for (const b of [undefined, '', '[]', 'null', '{']) assert.throws(() => c('POST', E(TESTE), b), /TRAVA/);
});

test('de ponta a ponta: o que é recusado nem sai, e a principal fica intacta', async () => {
  const google = criarGoogle({ agendas: [{ id: 'eu@exemplo', primary: true, accessRole: 'owner' }, { id: TESTE, summary: 'Teste Minha Vida', accessRole: 'owner' }, { id: OUTRA, accessRole: 'owner' }] }); let saiu = 0, usou = 0;
  google.lista('primary').push({ ...bom, id: 'daprincipal' }); const antes = JSON.stringify(google.lista('primary'));
  const f = fetchTravado({ id: TESTE, agora: AGORA, chave: async () => { usou++; return 'segredo-de-teste'; }, real: (u, o) => { saiu++; assert.equal(o.headers.authorization, 'Bearer segredo-de-teste'); return google.atender(new URL(u), o); } });
  assert.equal((await f(E(TESTE), { method: 'POST', body: JSON.stringify(bom) })).status, 200); assert.deepEqual([saiu, usou], [1, 1]);
  for (const [m, id] of [['POST', 'primary'], ['DELETE', 'primary'], ['GET', 'primary'], ['POST', OUTRA], ['PATCH', 'eu@exemplo']]) await assert.rejects(f(E(id) + (m === 'POST' || m === 'GET' ? '' : '/daprincipal'), { method: m, body: m === 'GET' || m === 'DELETE' ? undefined : JSON.stringify(bom) }), e => /TRAVA/.test(e.message) && !/segredo/.test(e.stack));
  assert.deepEqual([saiu, usou], [1, 1], 'nenhum pedido recusado chegou a sair, nem pegou a credencial'); assert.equal(JSON.stringify(google.lista('primary')), antes); assert.equal(google.lista(OUTRA).length, 0); assert.equal(google.lista(TESTE).length, 1);
});
