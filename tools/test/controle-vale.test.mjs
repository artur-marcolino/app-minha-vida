// Controle, parte 5: a tela não promete mais do que foi medido na bancada (src/controle/vale.js).
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { AJUSTES } from '../../src/controle/catalogo.js';
import { MEDIDO } from '../../src/controle/vale.js';

// O nome da sonda, quando não é a primeira chave do ajuste.
const SONDA = { 'security.website_blocklist': 'security.website_blocklist', 'tool_loop_guardrails.enabled': 'tool_loop_guardrails.warnings_enabled' };
test('todo ajuste do Hermes que muda pelo app diz quando vale conforme a medida; sem medida, diz que não sabe', () => {
  let medidos = 0; const sem = [];
  for (const x of AJUSTES.values()) {
    if (x.fixo || x.origem === 'app' || x.origem === 'pref') continue; // os do app: controle.test.mjs e controle-pausa.test.mjs
    const k = SONDA[x.id] || (x.origem === 'ferramenta' ? (MEDIDO[x.id] ? x.id : 'fer.web') : x.chaves.find(c => MEDIDO[c]) || x.id), m = MEDIDO[k];
    if (!m) { sem.push(x.id); assert.equal(x.vale, '?', x.id + ' promete "' + x.vale + '" sem medida'); continue; }
    assert.equal(x.vale, m[0], x.id); medidos++;
  }
  assert.ok(medidos >= 50, String(medidos)); assert.deepEqual(sem.sort(), ['browser.profile', 'delegation.child_timeout_seconds']);
});
test('a tabela só tem momentos conhecidos, com o dia em que foi medida', () => { for (const [k, [v, dia]] of Object.entries(MEDIDO)) { assert.match(v, /^[HMCR]$/, k); assert.match(dia, /^202[67]-\d\d-\d\d$/, k); } });
