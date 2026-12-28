// VR no servidor: a conta é a do protótipo, as rotas da Rami e o aviso no celular.
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { hoje } from '../../src/agente.js';
import { conferirAvisos } from '../../src/avisos-app.js';
import { lerAvisos } from '../../src/avisos.js';
import { feriadosNacionais, ultimoDiaUtil } from '../../src/shared/diasuteis.ts';
import { ajustesVr, dias, mesDaRecarga, somaDias, vale } from '../../src/shared/vr.ts';
import { DatabaseSync } from 'node:sqlite';
import { join } from 'node:path';
import { mkdtempSync, readdirSync, rmSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { copiar } from '../../servidor/copia.mjs';
import { montar } from './servidor-de-teste.mjs';

const HOJE = hoje();

test('a mesma conta do protótipo em 90 casos', () => {
  const casos = JSON.parse(readFileSync(new URL('../../android/nucleo/src/test/resources/paridade/proto-vr.json', import.meta.url), 'utf8'));
  assert.equal(casos.length, 90);
  for (const [i, { D, v: e }] of casos.entries()) {
    const { registros, ...aj } = D.vr, v = vale([{ id: 'ajustes', ...aj }, ...registros], D.hoje);
    const { fora, foraMes, ultimo, reg, ciclos, ...resto } = e; // comida do salário e o último dia: quem mostra é o app
    for (const [k, x] of Object.entries(resto)) typeof x === 'number' ? assert.ok(Math.abs(x - v[k]) < 1e-9 * Math.max(1, Math.abs(x)), `caso ${i} ${k}: ${x} ${v[k]}`) : assert.deepEqual(v[k], x, `caso ${i} ${k}`);
    assert.equal(v.reg.length, reg);
    assert.deepEqual(v.ciclos.map(c => [c.de, c.ate, c.credito, c.gasto, c.saldo, c.fim]), ciclos);
  }
});

test('a Rami registra, consulta, acerta, muda, apaga e desfaz', async t => {
  const s = await montar(t);
  let r = await s.agente('GET', '/vr');
  assert.equal(r.j.falta_dia_da_recarga, true); assert.equal(r.j.resta, undefined); assert.equal(r.j.valor_por_mes, 1800);
  r = await s.agente('POST', '/vr', { valor: '32,50', descricao: 'Almoço' });
  assert.equal(r.status, 201); assert.deepEqual([r.j.registro.valor, r.j.registro.dia, r.j.falta_dia_da_recarga], [32.5, HOJE, true]);
  r = await s.agente('PATCH', '/vr/ajustes', { dia_da_recarga: Number(HOJE.slice(8)) });
  assert.equal(r.j.resta, 1767.5); assert.equal(r.j.falta_dia_da_recarga, undefined); const ajuste = r.j.n;
  r = await s.agente('POST', '/vr/saldo', { saldo: 1500 });
  assert.equal(r.j.resta, 1500); assert.equal(r.j.registro.valor, 267.5); assert.equal(r.j.registro.acerto, true);
  assert.equal((await s.agente('POST', '/vr/saldo', { saldo: 1500 })).j.ja_batia, true);
  assert.equal((await s.agente('POST', '/desfazer/' + r.j.n)).status, 200);
  assert.equal((await s.agente('GET', '/vr')).j.resta, 1767.5);
  const id = (await s.agente('GET', '/vr')).j.registros[0].id;
  assert.equal((await s.agente('PATCH', '/vr/' + id, { valor: 40 })).j.resta, 1760);
  const d = await s.agente('DELETE', '/vr/' + id);
  assert.equal(d.j.resta, 1800); assert.equal((await s.agente('POST', '/desfazer/' + d.j.n)).status, 200);
  assert.equal((await s.agente('GET', '/vr')).j.resta, 1760);
  await s.agente('POST', '/desfazer/' + ajuste); assert.equal((await s.agente('GET', '/vr')).j.falta_dia_da_recarga, true);
  assert.equal((await s.agente('GET', '/historico')).j.mudancas.at(-1).tipo, 'gasto no VR');
  for (const [m, c, b] of [['POST', '/vr', {}], ['POST', '/vr', { valor: 0 }], ['POST', '/vr', { valor: 5, dia: somaDias(HOJE, 1) }], ['PATCH', '/vr/ajustes', { dia_da_recarga: 32 }], ['POST', '/vr/saldo', { saldo: -1 }], ['POST', '/vr/saldo', { saldo: 10 }]]) assert.equal((await s.agente(m, c, b)).status, 400, m + c + JSON.stringify(b));
  assert.equal((await s.agente('PATCH', '/vr/nada', { valor: 1 })).status, 404);
  assert.equal((await s.app.worker.fetch(new Request('http://127.0.0.1/api/agente/vr'), s.env, s.app.ctx)).status, 401);
});

test('campo que o app novo gravar sobrevive ao que a Rami muda; o banco repetido é avisado', async t => {
  const s = await montar(t);
  await s.por('vr', { items: [{ id: 'ajustes', valor: 1800, recarga: 5, acumula: true, inicio: '2026-01-01', futuro: 1 }, { id: 'r1', dia: HOJE, desc: 'Almoço', valor: 20.5, origem: 'app', futuro: { a: null } }], at: 1 });
  await s.por('tx', { items: [{ id: 'b', type: 'out', desc: 'CANTINA', amount: 32.9, cat: 'Restaurantes', date: HOJE, imp: 'p:1' }], at: 1 });
  await s.agente('PATCH', '/vr/r1', { descricao: 'Jantar' }); await s.agente('PATCH', '/vr/ajustes', { acumula: false });
  assert.deepEqual((await s.doc('vr')).items, [{ id: 'ajustes', valor: 1800, recarga: 5, acumula: false, inicio: '2026-01-01', futuro: 1 }, { id: 'r1', dia: HOJE, desc: 'Jantar', valor: 20.5, origem: 'app', futuro: { a: null } }]);
  // a cópia de segurança do servidor leva o VR
  const fim = mkdtempSync(join(tmpdir(), 'mv-c-')); t.after(() => rmSync(fim, { recursive: true, force: true })); copiar(s.pasta, fim);
  const arq = readdirSync(fim, { recursive: true }).find(f => f.startsWith('app-banco')), copia = new DatabaseSync(join(fim, arq), { readOnly: true });
  assert.equal(JSON.parse(copia.prepare("SELECT data FROM docs WHERE mod = 'vr'").get().data).items.length, 2); copia.close();
  assert.deepEqual((await s.agente('POST', '/vr', { valor: 32.9 })).j.o_banco_ja_trouxe, { descricao: 'CANTINA', valor: 32.9 });
});

test('o aviso sai uma vez por ciclo, só com amostra e de dia, e só para o app novo', async t => {
  const s = await montar(t), meioDia = Date.parse(HOJE + 'T15:00:00Z');
  const de = somaDias(HOJE, -12), recarga = Number(de.slice(8)), reg = (v, k = 12) => Array.from({ length: k }, (_, i) => ({ id: 'r' + i, dia: somaDias(de, i), desc: 'Almoço', valor: v }));
  const por = (v, mais = {}, k) => s.por('vr', { items: [{ id: 'ajustes', valor: 1800, recarga, acumula: true, inicio: de, ...mais }, ...reg(v, k)], at: 1 });
  const quantos = () => s.db.prepare('SELECT count(*) n FROM avisos_app').get().n;
  await por(20); await conferirAvisos(s.env, meioDia); assert.equal(quantos(), 0, 'no ritmo não avisa');
  await por(120, { recarga: undefined }); await conferirAvisos(s.env, meioDia); assert.equal(quantos(), 0, 'sem o dia da recarga não avisa');
  await por(120); await conferirAvisos(s.env, Date.parse(HOJE + 'T08:00:00Z')); assert.equal(quantos(), 0, 'às 5 da manhã não avisa');
  await conferirAvisos(s.env, meioDia); await conferirAvisos(s.env, meioDia + 60e3); assert.equal(quantos(), 1);
  await por(125); await conferirAvisos(s.env, meioDia + 120e3); assert.equal(quantos(), 1, 'uma vez por ciclo');
  const a = s.db.prepare('SELECT * FROM avisos_app').get();
  assert.match(a.texto, /^Neste ritmo, acaba .+ dias antes da recarga\. Restam R\$ 360,00/); assert.equal(a.abrir, 'vr');
  assert.deepEqual((await lerAvisos(s.env, 0, meioDia + 1000)).avisos.map(x => x.id), [a.id]);
  assert.ok(dias(de, HOJE) === 12);
});

test('último dia útil: os mesmos dias e contas que o núcleo confere', () => {
  const ler = n => JSON.parse(readFileSync(new URL(`../../android/nucleo/src/test/resources/paridade/${n}.json`, import.meta.url), 'utf8'));
  const certo = { '2026-11': '2026-11-30', '2026-12': '2026-12-31', '2027-01': '2027-01-29', '2022-12': '2022-12-30', '2017-02': '2017-02-24', '2028-02': '2028-02-25', '2018-03': '2018-03-29', '2024-03': '2024-03-28', '2029-03': '2029-03-29', '2018-05': '2018-05-30', '2029-05': '2029-05-30' };
  for (const [m, d] of Object.entries(certo)) assert.equal(ultimoDiaUtil(m), d);
  for (const c of ler('vr-dias')) { assert.deepEqual(feriadosNacionais(c.ano), c.feriados); assert.deepEqual(c.ultimos, c.ultimos.map(d => ultimoDiaUtil(d.slice(0, 7)))); }
  for (const c of ler('vr-util')) { const v = vale(c.vr, c.hoje); assert.deepEqual([v.mes, v.de, v.ate, v.saldo, v.pedirSaldo, v.ciclos.length], [c.v.mes, c.v.de, c.v.ate, c.v.saldo, c.v.pedirSaldo, c.v.ciclos.length]); assert.equal(mesDaRecarga(ajustesVr(c.vr, c.hoje), c.dito), c.mesDito); }
});

test('a Rami grava o último dia útil, corrige uma recarga só e desfaz', async t => {
  const s = await montar(t), mes = HOJE.slice(0, 7), regra = ultimoDiaUtil(mes), ajuste = async () => (await s.doc('vr')).items.find(x => x.id === 'ajustes');
  assert.equal((await s.agente('POST', '/vr/recarga', { dia: regra })).status, 400, 'sem regra não há o que corrigir');
  for (const x of ['ultimo-util', 'último dia útil', 'Último dia útil do mês', 'util']) { const r = await s.agente('PATCH', '/vr/ajustes', { dia_da_recarga: x }); assert.equal(r.status, 200, x); assert.equal(r.j.dia_da_recarga, 'último dia útil do mês'); }
  assert.equal((await ajuste()).recarga, 'util');
  const r = await s.agente('GET', '/vr'); assert.equal(r.j.falta_dia_da_recarga, undefined); assert.match(r.j.vr_de, /^[a-zç]+ de 20\d\d$/); assert.ok(r.j.caiu_em <= HOJE && HOJE < r.j.proxima_recarga);
  if (r.j.caiu_em < HOJE) assert.match(r.j.falta_o_saldo, /peça/); // começou hoje, no meio do ciclo
  const c = await s.agente('POST', '/vr/recarga', { dia: somaDias(regra, -1) }); assert.equal(c.status, 200); assert.equal(c.j.recarga_corrigida.dia, somaDias(regra, -1)); assert.deepEqual((await ajuste()).datas, { [mes]: somaDias(regra, -1) }); assert.equal((await ajuste()).recarga, 'util');
  assert.equal((await s.agente('POST', '/desfazer/' + c.j.n)).status, 200); assert.equal((await ajuste()).datas, undefined);
  await s.agente('POST', '/vr/recarga', { dia: somaDias(regra, -1) }); await s.agente('POST', '/vr/recarga', { dia: regra }); assert.equal((await ajuste()).datas, undefined, 'o dia da regra tira a correção');
  for (const dia of ['2027-02-30', 'x', '', '2027-01-12']) assert.equal((await s.agente('POST', '/vr/recarga', { dia })).status, 400, dia);
  assert.equal((await s.agente('PATCH', '/vr/ajustes', { dia_da_recarga: 'primeiro' })).status, 400);
  // o saldo que já batia também conta como conferido
  const resta = (await s.agente('GET', '/vr')).j.resta; assert.equal((await s.agente('POST', '/vr/saldo', { saldo: resta })).j.ja_batia, true); assert.equal((await s.agente('GET', '/vr')).j.falta_o_saldo, undefined);
  assert.equal((await s.agente('PATCH', '/vr/ajustes', { dia_da_recarga: 5 })).j.dia_da_recarga, 5, 'o dia fixo continua valendo');
});

test('corrigir a data da recarga não faz o aviso sair de novo', async t => {
  const s = await montar(t), agora = Date.parse('2026-12-15T15:00:00Z'), quantos = () => s.db.prepare('SELECT id FROM avisos_app').all().map(x => x.id);
  const reg = Array.from({ length: 14 }, (_, i) => ({ id: 'r' + i, dia: somaDias('2026-12-01', i), desc: 'Almoço', valor: 120 })), por = mais => s.por('vr', { items: [{ id: 'ajustes', valor: 1800, recarga: 'util', acumula: true, inicio: '2026-11-30', ...mais }, ...reg], at: 1 });
  await por({}); await conferirAvisos(s.env, agora); assert.deepEqual(quantos(), ['vr-2026-12']);
  await por({ datas: { '2026-11': '2026-11-27' } }); await conferirAvisos(s.env, agora + 60e3); assert.deepEqual(quantos(), ['vr-2026-12']);
});
