// Testes das regras do banco no servidor (src/bank.js). Roda com: npm test
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { pairTransfers, TRANSF } from '../../src/bank.js';

const tx = (id, type, amount, date, bank, desc = 'PIX') => ({ id, imp: 'p:' + id, type, amount, date, bank, desc, cat: 'Outros' });

test('transferência entre contas próprias vira Transferências', () => {
  const items = [tx('o1', 'out', 200, '2026-12-01', 'Nubank'), tx('i1', 'in', 200, '2026-12-01', 'XP')];
  pairTransfers(items);
  assert.equal(items[0].cat, TRANSF);
  assert.equal(items[1].cat, TRANSF);
});

test('dois PIX iguais: cada saída casa com uma entrada só', () => {
  const items = [
    tx('o1', 'out', 200, '2026-12-01', 'Nubank'),
    tx('i1', 'in', 200, '2026-12-01', 'XP'),
    tx('i2', 'in', 200, '2026-12-01', 'XP'), // segunda entrada sem saída correspondente: é receita, não transferência
  ];
  pairTransfers(items);
  assert.equal(items.filter(x => x.cat === TRANSF).length, 2);
  assert.equal(items[2].cat, 'Outros');
});

test('duas saídas e duas entradas iguais: dois pares', () => {
  const items = [
    tx('o1', 'out', 50, '2026-12-01', 'Nubank'), tx('o2', 'out', 50, '2026-12-02', 'Nubank'),
    tx('i1', 'in', 50, '2026-12-01', 'XP'), tx('i2', 'in', 50, '2026-12-02', 'XP'),
  ];
  pairTransfers(items);
  assert.ok(items.every(x => x.cat === TRANSF));
});

test('prefere a saída de data mais próxima', () => {
  const items = [tx('o1', 'out', 80, '2026-12-01', 'Nubank'), tx('o2', 'out', 80, '2026-12-02', 'Nubank'), tx('i1', 'in', 80, '2026-12-02', 'XP')];
  pairTransfers(items);
  assert.equal(items[1].cat, TRANSF);
  assert.equal(items[0].cat, 'Outros');
});

test('mesma conta, valor diferente ou mais de 1 dia: não é transferência', () => {
  const items = [
    tx('o1', 'out', 10, '2026-12-01', 'Nubank'), tx('i1', 'in', 10, '2026-12-01', 'Nubank'),
    tx('o2', 'out', 11, '2026-12-01', 'Nubank'), tx('i2', 'in', 12, '2026-12-01', 'XP'),
    tx('o3', 'out', 30, '2026-12-01', 'Nubank'), tx('i3', 'in', 30, '2026-12-04', 'XP'),
  ];
  pairTransfers(items);
  assert.ok(items.every(x => x.cat === 'Outros'));
});

test('lançamento editado à mão (man) não é tocado', () => {
  const items = [tx('o1', 'out', 200, '2026-12-01', 'Nubank'), { ...tx('i1', 'in', 200, '2026-12-01', 'XP'), man: 1, cat: 'Freelance' }];
  pairTransfers(items);
  assert.equal(items[1].cat, 'Freelance');
  assert.equal(items[0].cat, 'Outros');
});
