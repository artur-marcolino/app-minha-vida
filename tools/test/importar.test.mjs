// Leitura de extrato (CSV/OFX): valores em formatos brasileiros e americanos, e campos com aspas.
// As funções moram em src/client/app/dialogos.js; o teste as extrai pelo começo da linha (sem o export).
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';

const L = readFileSync(new URL('../../src/client/app/dialogos.js', import.meta.url), 'utf8').split('\n').map(l => l.replace(/^export /, ''));
const ini = L.findIndex(l => l.startsWith('const num=(v,ofx)=>'));
let fim = ini; while (fim < L.length && !L[fim].includes('return neg?')) fim++;
assert.ok(ini >= 0 && fim < L.length, 'num() não encontrado em dialogos.js');
const num = new Function(L.slice(ini, fim + 1).join('\n') + '; return num;')();
const linhaCSV = L.find(l => l.startsWith('function splitCSV('));
assert.ok(linhaCSV, 'splitCSV() não encontrado em dialogos.js');
const splitCSV = new Function(linhaCSV + '; return splitCSV;')();

test('num: vírgula e ponto juntos, o último é o decimal', () => {
  assert.equal(num('1.234,56'), 1234.56);
  assert.equal(num('1,234.56'), 1234.56);
  assert.equal(num('R$ 1.234,56'), 1234.56);
  assert.equal(num('1 234,5'), 1234.5);
});

test('num: só vírgula é decimal, a não ser que se repita', () => {
  assert.equal(num('-12,5'), -12.5);
  assert.equal(num('0,99'), 0.99);
  assert.equal(num('1,234,567'), 1234567);
});

test('num: só ponto é decimal, menos em grupos de milhar (fora do OFX)', () => {
  assert.equal(num('12.5'), 12.5);
  assert.equal(num('1.234'), 1234);
  assert.equal(num('1.234.567'), 1234567);
  assert.equal(num('-1.234', 1), -1.23);
  assert.equal(num('-1234.56', 1), -1234.56);
});

test('num: negativos contábeis e lixo', () => {
  assert.equal(num('(30,00)'), -30);
  assert.equal(num('30,00-'), -30);
  assert.equal(num('-R$ 5,00'), -5);
  assert.equal(num(''), 0);
  assert.equal(num('abc'), 0);
  assert.equal(num(null), 0);
});

test('splitCSV: separador dentro de aspas e aspas escapadas', () => {
  assert.deepEqual(splitCSV('a;"b;c";"diz ""oi""";d', ';'), ['a', 'b;c', 'diz "oi"', 'd']);
  assert.deepEqual(splitCSV(' x , y ,', ','), ['x', 'y', '']);
});
