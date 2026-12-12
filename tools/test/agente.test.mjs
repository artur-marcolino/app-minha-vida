// Testes das ferramentas do Hermes para os dados do app (src/agente.js). Roda com: npm test
import { test } from 'node:test';
import assert from 'node:assert/strict';
import worker from '../../src/worker.js';
import { hoje } from '../../src/agente.js';

// D1 falso: docs inteiros (sem tabelas de itens) + agente_log
function fakeDb(docs = {}) {
  const t = { docs: new Map(Object.entries(docs).map(([k, v]) => [k, { data: JSON.stringify(v), rev: 1, at: 1 }])), log: [], n: 0 };
  return {
    t,
    prepare(sql) {
      let a = [];
      const s = sql.replace(/\s+/g, ' ').trim();
      return {
        bind(...x) { a = x; return this; },
        async first() {
          if (s.startsWith('SELECT data, rev FROM docs WHERE mod')) { const d = t.docs.get(a[0]); return d ? { data: d.data, rev: d.rev } : null; }
          if (s.startsWith('SELECT name FROM sqlite_master')) return null;
          if (s.startsWith('INSERT INTO agente_log')) { const row = { n: ++t.n, at: a[0], mod: a[1], item_id: a[2], acao: a[3], antes: a[4], depois: a[5], desfeito: 0 }; t.log.push(row); return { n: row.n }; }
          if (s.startsWith('SELECT n, mod, item_id')) return t.log.find(r => r.n === a[0]) || null;
          return null;
        },
        async all() {
          if (s.startsWith('SELECT n, at, mod, item_id')) return { results: t.log.filter(r => r.at > a[0]).sort((x, y) => y.n - x.n).slice(0, a[1]) };
          return { results: [] };
        },
        async run() {
          if (s.startsWith('UPDATE docs SET data = ?, at = ?, rev = rev + 1 WHERE mod = ? AND rev = ?')) {
            const d = t.docs.get(a[2]); if (!d || d.rev !== a[3]) return { meta: { changes: 0 } };
            Object.assign(d, { data: a[0], at: a[1], rev: d.rev + 1 }); return { meta: { changes: 1 } };
          }
          if (s.startsWith('INSERT INTO docs')) { if (t.docs.has(a[0])) return { meta: { changes: 0 } }; t.docs.set(a[0], { data: a[1], at: a[2], rev: 1 }); return { meta: { changes: 1 } }; }
          if (s.startsWith('UPDATE agente_log SET desfeito')) { t.log.find(r => r.n === a[0]).desfeito = 1; }
          return { meta: { changes: 1 } };
        },
      };
    },
  };
}

const TOKEN = 'token-do-agente-bem-comprido';
function setup(docs) {
  const DB = fakeDb(docs);
  const env = { DB, AGENT_TOKEN: TOKEN };
  const go = (method, path, body) => worker.fetch(new Request('https://app.test/api/agente' + path, {
    method, headers: { authorization: 'Bearer ' + TOKEN, 'content-type': 'application/json' }, body: body ? JSON.stringify(body) : undefined,
  }), env, {}).then(async r => ({ status: r.status, j: await r.json() }));
  const doc = mod => JSON.parse(DB.t.docs.get(mod).data);
  return { DB, go, doc };
}

test('sem o token, nada responde', async () => {
  const { DB } = setup();
  const r = await worker.fetch(new Request('https://app.test/api/agente/resumo'), { DB, AGENT_TOKEN: TOKEN }, {});
  assert.equal(r.status, 401);
});

test('cria tarefa, conclui e desfaz', async () => {
  const { go, doc, DB } = setup({ tasks: { items: [], at: 1 } });
  const c = await go('POST', '/dados/tasks', { titulo: 'Pagar boleto', prazo: '2026-12-15', prioridade: 1 });
  assert.equal(c.status, 201);
  const id = c.j.item.id;
  assert.deepEqual(doc('tasks').items[0], { id, title: 'Pagar boleto', due: '2026-12-15', prio: 1, done: false });
  assert.equal(DB.t.docs.get('tasks').rev, 2); // o app de cada aparelho vê a versão nova
  const e = await go('PATCH', '/dados/tasks/' + id, { feita: true });
  assert.equal(e.j.item.feita, true);
  const d = await go('POST', '/desfazer/' + e.j.n);
  assert.equal(d.status, 200);
  assert.equal(doc('tasks').items[0].done, false);
  assert.equal((await go('POST', '/desfazer/' + e.j.n)).status, 409);
});

test('validação: campos errados são recusados com mensagem clara', async () => {
  const { go } = setup({ tasks: { items: [], at: 1 }, tx: { items: [], at: 1 } });
  assert.equal((await go('POST', '/dados/tasks', { prazo: '2026-12-15' })).status, 400);
  assert.equal((await go('POST', '/dados/tasks', { titulo: 'x', prazo: '15/12/2026' })).status, 400);
  const r = await go('POST', '/dados/tx', { tipo: 'saida', descricao: 'Pizza', valor: '45,90', categoria: 'restaurantes', dia: '2026-12-12' });
  assert.equal(r.status, 201);
  assert.equal(r.j.item.valor, 45.9);
  assert.equal(r.j.item.categoria, 'Restaurantes');
  assert.equal((await go('POST', '/dados/tx', { tipo: 'saida', descricao: 'x', valor: -3, dia: '2026-12-12' })).status, 400);
  assert.equal((await go('POST', '/dados/tx', { tipo: 'saida', descricao: 'x', valor: 3, categoria: 'Inventada', dia: '2026-12-12' })).status, 400);
  assert.equal((await go('GET', '/dados/owner')).status, 400);
});

test('lançamento do banco: só muda categoria e não pode ser apagado', async () => {
  const { go, doc } = setup({ tx: { items: [{ id: 'b1', type: 'out', desc: 'IFOOD', amount: 30, cat: 'Outros', date: '2026-12-01', imp: 'p:abc' }], at: 1 } });
  assert.equal((await go('PATCH', '/dados/tx/b1', { valor: 1 })).status, 400);
  const ok = await go('PATCH', '/dados/tx/b1', { categoria: 'Restaurantes' });
  assert.equal(ok.status, 200);
  assert.equal(doc('tx').items[0].man, 1);
  assert.equal((await go('DELETE', '/dados/tx/b1')).status, 400);
});

test('marca hábito e conta fixa paga', async () => {
  const { go, doc } = setup({ habits: { items: [{ id: 'h1', name: 'Água', log: {}, goal: 8, unit: 'copos' }], at: 1 }, bills: { items: [{ id: 'c1', name: 'Luz', amount: 120, day: 10, cat: 'Contas', paid: {} }], at: 1 } });
  const h = await go('POST', '/dados/habits/h1/marcar', { valor: 3 });
  assert.equal(h.j.item.hoje, 3);
  assert.equal(doc('habits').items[0].log[hoje()], 3);
  const b = await go('POST', '/dados/bills/c1/pago', { mes: '2026-12' });
  assert.equal(doc('bills').items[0].paid['2026-12'], true);
  assert.equal(b.status, 200);
});

test('apaga nota e o histórico guarda o antes', async () => {
  const { go, doc } = setup({ notes: { items: [{ id: 'n1', title: 'Ideias', body: 'texto', pinned: false, updated: 1 }], groups: [], at: 1 } });
  const r = await go('DELETE', '/dados/notes/n1');
  assert.equal(r.status, 200);
  assert.equal(doc('notes').items.length, 0);
  const h = await go('GET', '/historico');
  assert.equal(h.j.mudancas[0].acao, 'apagar');
  assert.equal(h.j.mudancas[0].titulo, 'Ideias');
  await go('POST', '/desfazer/' + r.j.n);
  assert.equal(doc('notes').items[0].title, 'Ideias');
});

test('resumo do dia separa atrasadas, hoje e próximas, e soma os gastos do mês', async () => {
  const d = hoje(), mes = d.slice(0, 7);
  const { go } = setup({
    tasks: { items: [{ id: 'a', title: 'velha', due: '2000-01-01', prio: 2, done: false }, { id: 'b', title: 'hoje', due: d, prio: 1, done: false }, { id: 'c', title: 'feita', due: d, done: true }, { id: 'x', title: 'exemplo', due: d, ex: 1 }], at: 1 },
    tx: { items: [{ id: 't1', type: 'out', amount: 10, cat: 'Mercado', date: mes + '-01' }, { id: 't2', type: 'out', amount: 99, cat: 'Transferências', date: mes + '-01' }, { id: 't3', type: 'in', amount: 50, cat: 'Salário', date: mes + '-02' }], at: 1 },
  });
  const r = await go('GET', '/resumo');
  assert.equal(r.j.tarefas.atrasadas.length, 1);
  assert.deepEqual(r.j.tarefas.hoje.map(t => t.titulo), ['hoje']);
  assert.deepEqual(r.j.financas_do_mes, { mes, entradas: 50, saidas: 10, gastos_por_categoria: { Mercado: 10 } });
});
