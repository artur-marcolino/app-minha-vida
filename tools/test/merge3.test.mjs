// Testes do merge de 3 vias da ponte (src/client/api.js). Roda com: npm test
// O trecho entre os marcadores <merge3> e </merge3> de src/client/api.js é lido e avaliado isolado.
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';

const src = readFileSync(new URL('../../src/client/api.js', import.meta.url), 'utf8');
const m = src.match(/\/\/ <merge3>[^\n]*\n([\s\S]*?)\/\/ <\/merge3>/);
if (!m) throw new Error('marcadores <merge3> não encontrados em src/client/api.js');
const merge3 = new Function(m[1] + '\nreturn merge3;')();
const doc = items => ({ items, at: 1 });

test('lado só mudou aqui: vale o daqui; só lá: vale o de lá', () => {
  const b = doc([{ id: 'a', t: 1 }]);
  assert.deepEqual(merge3(b, doc([{ id: 'a', t: 2 }]), b), doc([{ id: 'a', t: 2 }]));
  assert.deepEqual(merge3(b, b, doc([{ id: 'a', t: 3 }])), doc([{ id: 'a', t: 3 }]));
});

test('itens criados nos dois lados são juntados; apagado aqui continua apagado', () => {
  const b = doc([{ id: 'a' }, { id: 'x' }]);
  const mine = doc([{ id: 'a' }, { id: 'm' }]);           // apagou x, criou m
  const theirs = doc([{ id: 'a' }, { id: 'x' }, { id: 't' }]); // criou t
  const out = merge3(b, mine, theirs, null, { mod: 'tasks' });
  assert.deepEqual(out.items.map(x => x.id).sort(), ['a', 'm', 't']);
});

test('sk (níveis de habilidade) junta posição por posição, sem virar conjunto', () => {
  const b = doc([{ id: 'ag:1', sk: [1, 1, 1, 1, 1] }]);
  const mine = doc([{ id: 'ag:1', sk: [5, 1, 1, 1, 1] }]);
  const theirs = doc([{ id: 'ag:1', sk: [1, 1, 3, 1, 1] }]);
  const out = merge3(b, mine, theirs, null, { mod: 'zzz' });
  assert.deepEqual(out.items[0].sk, [5, 1, 3, 1, 1]);
});

test('pesos do FSRS (w) valem inteiros: nunca mudam de tamanho', () => {
  const w0 = Array.from({ length: 19 }, (_, i) => i / 10);
  const wm = w0.map(x => x + 0.01), wt = w0.map(x => x + 0.02);
  const out = merge3(doc([{ id: '_w', w: w0 }]), doc([{ id: '_w', w: wm }]), doc([{ id: '_w', w: wt }]), null, { mod: 'hist' });
  assert.equal(out.items[0].w.length, 19);
  assert.deepEqual(out.items[0].w, wm);
});

test('revlog: estudar em dois aparelhos no mesmo dia soma botões e contadores', () => {
  const b = doc([{ id: '2026-12-07|d1', d: '2026-12-07', k: 'd1', n: 3, a: [1, 0, 2, 0], t: 1000 }]);
  const mine = doc([{ id: '2026-12-07|d1', d: '2026-12-07', k: 'd1', n: 5, a: [1, 1, 3, 0], t: 1600 }]);
  const theirs = doc([{ id: '2026-12-07|d1', d: '2026-12-07', k: 'd1', n: 4, a: [2, 0, 2, 0], t: 1300 }]);
  const it = merge3(b, mine, theirs, null, { mod: 'revlog' }).items[0];
  assert.equal(it.n, 6);
  assert.deepEqual(it.a, [2, 1, 3, 0]);
  assert.equal(it.t, 1900);
  assert.equal(it.n, it.a.reduce((s, x) => s + x, 0));
});

test('revlog sem base conhecida: contador usa o maior (não soma duas vezes)', () => {
  const mine = doc([{ id: 'd|k', n: 12, a: [2, 2, 8, 0] }]);
  const theirs = doc([{ id: 'd|k', n: 10, a: [2, 2, 6, 0] }]);
  const it = merge3(undefined, mine, theirs, null, { mod: 'revlog', nb: true }).items[0];
  assert.equal(it.n, 12);
  assert.deepEqual(it.a, [2, 2, 8, 0]);
});

test('n de hábito (vezes por semana) não soma: é configuração, vale o daqui', () => {
  const out = merge3(doc([{ id: 'h', n: 3 }]), doc([{ id: 'h', n: 4 }]), doc([{ id: 'h', n: 5 }]), null, { mod: 'habits' });
  assert.equal(out.items[0].n, 4);
});

test('conjuntos (h do histórico, skip do banco, tags, days) juntam adições e remoções', () => {
  const b = doc([{ id: 'c.0', h: ['aaaaaa3'] }]);
  const out = merge3(b, doc([{ id: 'c.0', h: ['aaaaaa3', 'bbbbbb4'] }]), doc([{ id: 'c.0', h: ['aaaaaa3', 'cccccc2'] }]), null, { mod: 'hist' });
  assert.deepEqual(out.items[0].h.sort(), ['aaaaaa3', 'bbbbbb4', 'cccccc2']);
  const sk = merge3({ skip: ['p:1', 'p:2'] }, { skip: ['p:1'] }, { skip: ['p:1', 'p:2', 'p:3'] }, null, { mod: 'bank' });
  assert.deepEqual(sk.skip.sort(), ['p:1', 'p:3']);
});

test('sem base (merge de emergência): nada do outro aparelho some', () => {
  const mine = doc([{ id: 'a', t: 'meu' }]);
  const theirs = doc([{ id: 'a', t: 'deles' }, { id: 'b' }]);
  const out = merge3(undefined, mine, theirs, null, { mod: 'tasks', nb: true });
  assert.deepEqual(out.items.map(x => x.id).sort(), ['a', 'b']);
  assert.equal(out.items.find(x => x.id === 'a').t, 'meu');
});

test('lista vazia aqui e itens lá: os itens de lá ficam (criados lá)', () => {
  const out = merge3(doc([]), doc([]), doc([{ id: 'n1' }]), null, { mod: 'notes' });
  assert.deepEqual(out.items, [{ id: 'n1' }]);
});

test('igualdade ignora a ordem das chaves e trata chave undefined como ausente', () => {
  const b = doc([{ id: 'a', t: 1, n: 'x' }]);
  // lá só mudou a ordem das chaves e ganhou uma chave undefined: não conta como mudança, vale a edição daqui
  const theirs = doc([{ n: 'x', id: 'a', t: 1, z: undefined }]);
  assert.deepEqual(merge3(b, doc([{ id: 'a', t: 2, n: 'x' }]), theirs).items[0].t, 2);
  // null não é ausência: lá mudou n para null e aqui ninguém mexeu em n, então vale o de lá
  const out = merge3(doc([{ id: 'a', n: 'x', t: 1 }]), doc([{ id: 'a', n: 'x', t: 2 }]), doc([{ id: 'a', n: null, t: 1 }]), null, { mod: 'tasks' });
  assert.equal(out.items[0].n, null);
  assert.equal(out.items[0].t, 2);
});
