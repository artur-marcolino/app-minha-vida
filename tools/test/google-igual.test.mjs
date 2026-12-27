// O Google de mentira contra o que o Google de verdade respondeu ao mesmo roteiro, gravado numa agenda criada só para isso (nomes inventados).
// Se falhar depois de mexer em google-falso.mjs, ele deixou de imitar; depois de mexer em src/agenda.js, o resultado para o dono mudou.
// Para gravar de novo: tools/prova/google-de-verdade.mjs comparar, com MV_GRAVAR.
import test from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { criarGoogle } from '../../ferramentas/google-falso.mjs';
import { fotografar } from '../prova/google-roteiro.mjs';

test('o Google de mentira faz o que o de verdade fez, passo a passo', async t => {
  const v = JSON.parse(readFileSync(new URL('./dados/google-de-verdade.json', import.meta.url), 'utf8')), id = 'c_0123456789abcdef0123456789abcdef@group.calendar.google.com'; let falta = 0;
  const G = criarGoogle({ agendas: [{ id, summary: 'Teste', accessRole: 'owner', defaultReminders: [] }] }), g = { atender: async (u, o = {}) => { const r = await G.atender(new URL(u), o); if ((o.method || 'GET') !== 'GET' && falta > 0 && --falta === 0) throw new TypeError('a resposta se perdeu'); return r; } };
  const m = await fotografar(t, { g, agenda: id, perder: n => { falta = n; } }); assert.equal(m.length, v.passos.length); assert.ok(m.length > 90);
  m.forEach((x, i) => { const y = v.passos[i]; assert.deepEqual({ nome: x.nome, r: x.r, foto: [...x.foto].sort() }, { nome: y.nome, r: y.r, foto: y.foto.map(n => v.linhas[n]).sort() }, x.nome); });
});
