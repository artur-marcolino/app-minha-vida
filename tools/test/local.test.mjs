// Chat local (src/local.js): rotas, limite de histórico e gravação da resposta em fluxo.
import test from 'node:test';
import assert from 'node:assert/strict';
import { localRoute, montarMensagens, tituloDe } from '../../src/local.js';

function fakeDB() {
  const rows = new Map();
  const prepare = sql => {
    const st = { args: [], bind(...a) { st.args = a; return st; } };
    st.first = async () => {
      if (/SELECT .* FROM local_conv WHERE id = \?/.test(sql)) return rows.get(st.args[0]) || null;
      throw new Error('SQL sem fake: ' + sql);
    };
    st.all = async () => {
      if (/FROM local_conv ORDER BY atualizada DESC/.test(sql)) return { results: [...rows.values()].sort((a, b) => b.atualizada - a.atualizada).map(({ id, titulo, modelo, atualizada }) => ({ id, titulo, modelo, atualizada })) };
      throw new Error('SQL sem fake: ' + sql);
    };
    st.run = async () => {
      const a = st.args;
      if (/^INSERT INTO local_conv/.test(sql)) rows.set(a[0], { id: a[0], titulo: a[1], modelo: a[2], criada: a[3], atualizada: a[4], msgs: a[5] });
      else if (/^UPDATE local_conv SET msgs = \?, titulo = \?, modelo = \?, atualizada = \? WHERE id = \?/.test(sql)) Object.assign(rows.get(a[4]), { msgs: a[0], titulo: a[1], modelo: a[2], atualizada: a[3] });
      else if (/^UPDATE local_conv SET msgs = \?, atualizada = \? WHERE id = \?/.test(sql)) Object.assign(rows.get(a[2]), { msgs: a[0], atualizada: a[1] });
      else if (/^UPDATE local_conv SET modelo = \?, titulo = \? WHERE id = \?/.test(sql)) Object.assign(rows.get(a[2]), { modelo: a[0], titulo: a[1] });
      else if (/^DELETE FROM local_conv WHERE id = \?/.test(sql)) rows.delete(a[0]);
      else throw new Error('SQL sem fake: ' + sql);
      return {};
    };
    return st;
  };
  return { prepare, rows };
}

function fakeOllama(pedidos) {
  return {
    async fetch(url, init) {
      const u = new URL(url);
      pedidos.push({ path: u.pathname, body: init.body ? JSON.parse(init.body) : null });
      if (u.pathname === '/api/tags') return new Response(JSON.stringify({ models: [{ name: 'dolphin3:8b' }] }));
      if (u.pathname === '/api/chat') {
        const linhas = [{ message: { content: 'Olá' } }, { message: { content: ', tudo bem?' } }, { done: true, eval_count: 4, eval_duration: 1e9 }];
        return new Response(linhas.map(l => JSON.stringify(l)).join('\n') + '\n');
      }
      return new Response('{}', { status: 404 });
    },
  };
}

const req = (method, path, body) => new Request('https://x' + path, { method, body: body ? JSON.stringify(body) : undefined });
const call = (env, method, path, body, ctx) => localRoute(req(method, path, body), env, new URL('https://x' + path), ctx);

test('status lista só os modelos permitidos e marca os instalados', async () => {
  const env = { DB: fakeDB(), OLLAMA: fakeOllama([]) };
  const s = await (await call(env, 'GET', '/api/local/status')).json();
  assert.equal(s.online, true);
  assert.deepEqual(s.modelos.map(m => [m.id, m.instalado]), [['dolphin3:8b', true], ['llama3.2:3b', false]]);
});

test('status offline quando o Ollama não responde', async () => {
  const env = { DB: fakeDB(), OLLAMA: { fetch: async () => { throw new Error('down'); } } };
  const s = await (await call(env, 'GET', '/api/local/status')).json();
  assert.equal(s.online, false);
});

test('conversa: criar, enviar em fluxo, gravar resposta, trocar modelo e apagar', async () => {
  const pedidos = [];
  const env = { DB: fakeDB(), OLLAMA: fakeOllama(pedidos) };
  const c = (await (await call(env, 'POST', '/api/local/conversas', { modelo: 'qualquer:70b' })).json()).conversa;
  assert.match(c.id, /^lc_[a-z0-9]{12}$/);
  assert.equal(c.modelo, 'dolphin3:8b', 'modelo fora da lista cai no padrão');

  const esperas = [];
  const r = await call(env, 'POST', `/api/local/conversas/${c.id}/enviar`, { texto: 'Oi, modelo' }, { waitUntil: p => esperas.push(p) });
  const linhas = (await r.text()).trim().split('\n').map(l => JSON.parse(l));
  assert.equal(linhas[0].titulo, 'Oi, modelo');
  assert.equal(linhas.filter(l => l.t).map(l => l.t).join(''), 'Olá, tudo bem?');
  assert.equal(linhas.at(-1).fim, true);
  await Promise.all(esperas);

  const chat = pedidos.find(p => p.path === '/api/chat').body;
  assert.equal(chat.model, 'dolphin3:8b');
  assert.equal(chat.messages[0].role, 'system');
  assert.deepEqual(chat.messages.slice(1), [{ role: 'user', content: 'Oi, modelo' }]);

  const lida = (await (await call(env, 'GET', `/api/local/conversas/${c.id}`)).json()).conversa;
  assert.deepEqual(lida.msgs.map(m => [m.papel, m.texto]), [['eu', 'Oi, modelo'], ['modelo', 'Olá, tudo bem?']]);

  await call(env, 'PATCH', `/api/local/conversas/${c.id}`, { modelo: 'llama3.2:3b' });
  assert.equal(env.DB.rows.get(c.id).modelo, 'llama3.2:3b');

  const lista = (await (await call(env, 'GET', '/api/local/conversas')).json()).conversas;
  assert.equal(lista.length, 1);
  await call(env, 'DELETE', `/api/local/conversas/${c.id}`);
  assert.equal(env.DB.rows.size, 0);
});

test('mensagem vazia e id inválido são recusados', async () => {
  const env = { DB: fakeDB(), OLLAMA: fakeOllama([]) };
  const c = (await (await call(env, 'POST', '/api/local/conversas', {})).json()).conversa;
  await assert.rejects(call(env, 'POST', `/api/local/conversas/${c.id}/enviar`, { texto: '   ' }), /Escreva/);
  await assert.rejects(call(env, 'GET', '/api/local/conversas/../../api/pull'), /não encontrada|Rota/);
});

test('histórico corta as mensagens mais antigas para caber na janela', () => {
  const msgs = Array.from({ length: 40 }, (_, i) => ({ papel: i % 2 ? 'modelo' : 'eu', texto: String(i).padEnd(500, '.') }));
  const out = montarMensagens(msgs);
  assert.equal(out[0].role, 'system');
  const total = out.slice(1).reduce((n, m) => n + m.content.length, 0);
  assert.ok(total <= 9000, 'cabe no limite');
  assert.ok(out.at(-1).content.startsWith('39'), 'a mais nova sempre vai');
});

test('título curto a partir da primeira mensagem', () => {
  assert.equal(tituloDe('  oi   tudo  '), 'oi tudo');
  assert.equal([...tituloDe('a'.repeat(100))].length, 48);
});
