// Tela que pergunta ao servidor em laço espera pelo Ritmo, que fica devagar sem ninguém mexendo (docs/nativo/LIMITE.md). Com delay no lugar dele, a janela esquecida volta a gastar o limite do dia.
import test from 'node:test'; import assert from 'node:assert/strict'; import { globSync, readFileSync } from 'node:fs';
const RAIZ = new URL('../../', import.meta.url).pathname, LACO = /while \(true\) \{[^\n]*?\bdelay\((\d[\d_]*)\)[^\n]*/g, PERGUNTA = /\bcs\.(?!mv\b)|\bhttp\.|\best\.rede\b|\bporta\./;
const furos = t => [...t.matchAll(LACO)].filter(m => Number(m[1].replaceAll('_', '')) < 30_000 && PERGUNTA.test(m[0].slice(0, m[0].indexOf('} }') + 1 || undefined))).map(m => m[0].slice(0, 120));
test('na conversa, na Mesa e no Quadro, nenhum laço que pergunta ao servidor foge do Ritmo', () => {
  const fs = ['mesa', 'chat', 'pc', 'quadro'].flatMap(p => globSync(`android/novo/src/comum/kotlin/app/minhavida/novo/${p}/*.kt`, { cwd: RAIZ })); assert.ok(fs.length > 30);
  assert.deepEqual(fs.flatMap(f => furos(readFileSync(RAIZ + f, 'utf8')).map(x => `${f.split('/').at(-1)}: ${x}`)), []);
});
test('e o defeito de 31/12/2026 seria pego', () => assert.equal(furos('LaunchedEffect(x) { while (true) { delay(1500); val n = cs.porta.conferir(lev) ?: continue } }').length, 1));
