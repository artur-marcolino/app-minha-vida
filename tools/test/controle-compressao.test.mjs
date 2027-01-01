// "Resumir quando você para": um ajuste para as duas chaves do Hermes. Lê o que está valendo, grava o que ele entende e nunca liga a pausa com o resumo que não passou no teste.
import test from 'node:test';
import assert from 'node:assert/strict';
import { execFileSync } from 'node:child_process';
import { AJUSTES, CHAVES_DOS_AJUSTES, conferir, emPalavras } from '../../src/controle/catalogo.js';

const x = AJUSTES.get('compressao.pausa'), c = o => k => o[k], P = 'compression.idle_compact_after_seconds', M = 'context.engine';
test('compressão na pausa: as duas chaves andam juntas', () => {
  assert.equal(x.ler(c({})), 'nunca'); assert.equal(x.ler(c({ [P]: 0, [M]: 'compressor' })), 'nunca');
  for (const v of ['nunca', 'fala']) { const g = Object.fromEntries(x.gravar(v)); assert.deepEqual(Object.keys(g).sort(), [P, M].sort()); assert.equal(x.ler(c(g)), v); }
  assert.deepEqual(Object.fromEntries(x.gravar('fala')), { [P]: 3720, [M]: 'fala-guardada' }); assert.deepEqual(Object.fromEntries(x.gravar('nunca')), { [P]: 0, [M]: 'compressor' });
  assert.equal(x.gravar('fala')[0][0], M, 'ao ligar, o motor entra antes da pausa'); assert.equal(x.gravar('nunca')[0][0], P, 'ao desligar, a pausa sai antes do motor');
  for (const k of [P, M]) assert.ok(CHAVES_DOS_AJUSTES.includes(k));
});
test('ligar pede confirmação: nem com "a Rami muda e conta" ela liga sem o OK dele', () => {
  const [titulo, texto, botao] = x.perigo('fala'); assert.ok(titulo && botao); assert.match(texto, /1 a 2 minutos/); assert.ok(!x.perigo('nunca'), 'desligar não pergunta nada');
});
test('pausa ligada pelo terminal com outro motor não aparece como a nossa, e não dá para pedir', () => {
  assert.equal(x.ler(c({ [P]: 3720 })), 'outro'); assert.equal(x.ler(c({ [P]: 0, [M]: 'fala-guardada' })), 'outro', 'o motor sozinho ainda age quando a conversa enche: não é "nunca"'); assert.equal(emPalavras(x, 'outro', { modelos: [] }), 'outro');
  for (const v of ['outro', '', 3720, true]) assert.throws(() => conferir(x, v, { modelos: [] })); assert.equal(conferir(x, 'fala', { modelos: [] }), 'fala');
});
test('a visão leve da conversa por voz (servidor/fala-guardada/leve.py)', () => {
  const s = execFileSync('python3', ['-I', new URL('./voz_leve_test.py', import.meta.url).pathname], { encoding: 'utf8', stdio: ['ignore', 'pipe', 'ignore'] }); assert.match(s, /certas, 0 falhas/); assert.ok(+s.match(/(\d+) certas/)[1] >= 35, s);
});
test('o motor da compressão (servidor/fala-guardada)', () => {
  const s = execFileSync('python3', ['-I', new URL('./fala_guardada_test.py', import.meta.url).pathname], { encoding: 'utf8' }); assert.match(s, /certos \d+, falhas 0/); assert.ok(+s.match(/certos (\d+)/)[1] >= 35, s);
});
