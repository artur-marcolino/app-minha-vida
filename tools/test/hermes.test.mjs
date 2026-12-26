// Testes da ponte com o Hermes (src/hermes.js) com D1 e Hermes falsos. Roda com: npm test
import { test } from 'node:test';
import assert from 'node:assert/strict';
import worker from '../../src/worker.js';
import { montarCatalogo, CATALOGO_RESERVA } from '../../src/modelos.js';
import { validarUso, limparMensagens, validarPref, modeloAgy, aplicarPref, custoUSD, anexarCustos, opcoesDe, PRECOS } from '../../src/hermes.js';

/* ---------- D1 falso em memória (só o SQL que a ponte usa) ---------- */
function fakeDb() {
  const t = { sessions: new Map([['ok', { expires: Date.now() + 864e5 * 100 }]]), conv: new Map(), runs: new Map(), kv: new Map() };
  const sha = s => s; // o teste injeta o hash direto (ver cookie abaixo)
  return {
    t,
    prepare(sql) {
      let a = [];
      const s = sql.replace(/\s+/g, ' ').trim();
      return {
        bind(...x) { a = x; return this; },
        async first() {
          if (s.startsWith('SELECT expires FROM sessions')) return t.sessions.get(a[0]) || null;
          if (s.startsWith('SELECT id, title, created, updated FROM hermes_conv WHERE id')) return t.conv.get(a[0]) || null;
          if (s.startsWith('SELECT run_id, conv_id FROM hermes_runs')) return t.runs.get(a[0]) || null;
          if (s.startsWith('SELECT continuou FROM hermes_conv')) return t.conv.get(a[0]) || null;
          if (s.startsWith('SELECT run_id FROM hermes_runs WHERE conv_id = ? AND created >=')) return [...t.runs.values()].find(r => r.conv_id === a[0] && r.created >= a[1]) || null;
          if (s.startsWith('SELECT run_id FROM hermes_runs WHERE conv_id = ? AND fim IS NULL')) return [...t.runs.values()].find(r => r.conv_id === a[0] && r.fim == null) || null;
          if (s.startsWith('SELECT COUNT(*) AS n FROM hermes_runs')) return { n: [...t.runs.values()].filter(r => r.created > a[0]).length };
          if (s.startsWith("SELECT v, at FROM kv WHERE k = 'hermes_uso'")) return t.kv.get('hermes_uso') || null;
          if (s.startsWith("SELECT v, at FROM kv WHERE k = 'hermes_modelos'")) return t.kv.get('hermes_modelos') || null;
          if (s.startsWith("SELECT v FROM kv WHERE k = 'hermes_pref'")) return t.kv.get('hermes_pref') || null;
          if (s.startsWith('SELECT modelo FROM hermes_runs WHERE run_id')) return t.runs.get(a[0]) || null;
          if (s.startsWith('SELECT created, texto FROM hermes_runs WHERE run_id')) return t.runs.get(a[0]) || null;
          if (s.startsWith('SELECT fim, escolha_claim, escolha_ate FROM hermes_runs WHERE run_id')) {
            const row = t.runs.get(a[0]);
            return row && row.conv_id === a[1]
              ? { fim: row.fim ?? null, escolha_claim: row.escolha_claim ?? null, escolha_ate: row.escolha_ate ?? null }
              : null;
          }
          if (s.includes('FROM hermes_runs r LEFT JOIN hermes_conv c')) {
            const row = t.runs.get(a[0]);
            if (!row || row.conv_id !== a[1]) return null;
            return {
              ...row,
              fim: row.fim ?? null,
              escolha_claim: row.escolha_claim ?? null,
              escolha_ate: row.escolha_ate ?? null,
              conv_existente: t.conv.has(row.conv_id) ? row.conv_id : null,
            };
          }
          return null;
        },
        async all() {
          if (s.startsWith('SELECT id, title, created, updated, (SELECT pai')) return { results: [...t.conv.values()].sort((x, y) => y.updated - x.updated) };
          if (s.includes('FROM hermes_runs r LEFT JOIN hermes_conv c')) {
            return {
              results: [...t.runs.values()]
                .filter(r => r.fim == null && r.created > a[0])
                .sort((x, y) => x.created - y.created)
                .slice(0, a[1])
                .map(r => ({ ...r, conv_existente: t.conv.has(r.conv_id) ? r.conv_id : null })),
            };
          }
          if (s.includes('FROM hermes_runs WHERE conv_id = ? AND fim IS NULL')) return { results: [...t.runs.values()].filter(r => r.conv_id === a[0] && !r.fim && r.created > a[1]).sort((x, y) => x.created - y.created) };
          if (s.includes('FROM hermes_runs WHERE fim IS NULL')) return { results: [...t.runs.values()].filter(r => !r.fim && r.created > a[0]) };
          if (s.startsWith('SELECT run_id FROM hermes_runs WHERE conv_id = ? AND uso IS NULL')) return { results: [...t.runs.values()].filter(r => r.conv_id === a[0] && r.uso == null && r.created > a[1]).sort((x, y) => x.created - y.created) };
          if (s.startsWith('SELECT texto, uso, modelo FROM hermes_runs')) return { results: [...t.runs.values()].filter(r => r.conv_id === a[0] && r.uso != null).sort((x, y) => x.created - y.created) };
          return { results: [] };
        },
        async run() {
          if (s.startsWith('INSERT INTO hermes_conv')) t.conv.set(a[0], { id: a[0], title: a[1], created: a[2], updated: a[3] });
          else if (s.startsWith('UPDATE hermes_conv SET title = ?, updated = ?')) Object.assign(t.conv.get(a[2]), { title: a[0], updated: a[1] });
          else if (s.startsWith('UPDATE hermes_conv SET title = ?')) t.conv.get(a[1]).title = a[0];
          else if (s.startsWith('UPDATE hermes_conv SET updated')) t.conv.get(a[1]).updated = a[0];
          else if (s.startsWith('UPDATE hermes_conv SET continuou')) { const c = t.conv.get(a[1]); if (!c || (c.continuou ?? null) !== a[2]) return { meta: { changes: 0 } }; c.continuou = a[0]; }
          else if (s.startsWith('INSERT INTO hermes_runs')) t.runs.set(a[0], { run_id: a[0], conv_id: a[1], created: a[2], texto: a[3], status: a[4], modelo: a[5] ?? null, modo: a[6] ?? 'smart', fim: null, escolha_claim: null, escolha_ate: null });
          else if (s.startsWith('UPDATE hermes_runs SET uso = ?')) { const row = t.runs.get(a[1]); if (row && (!s.includes('uso IS NULL') || row.uso == null)) row.uso = a[0]; }
          else if (s.startsWith('UPDATE hermes_runs SET status = ?, fim')) { const row = t.runs.get(a[2]); if (row && row.fim == null) Object.assign(row, { status: a[0], fim: a[1] }); }
          else if (s.startsWith('UPDATE hermes_runs SET status = ? WHERE')) { const row = t.runs.get(a[1]); if (row && (!s.includes('fim IS NULL') || row.fim == null)) row.status = a[0]; }
          else if (s.startsWith('UPDATE hermes_runs SET escolha_claim = NULL, escolha_ate = NULL')) {
            const row = t.runs.get(a[0]);
            if (row && row.escolha_claim === a[1]) {
              row.escolha_claim = null;
              row.escolha_ate = null;
              return { meta: { changes: 1 } };
            }
            return { meta: { changes: 0 } };
          }
          else if (s.startsWith('UPDATE hermes_runs SET escolha_claim = ?, escolha_ate = ?')) {
            const isCron = s.includes("AND modo = 'yolo'");
            const isDeny = s.includes("modo = CASE WHEN modo = 'yolo' THEN 'smart' ELSE modo END");
            const [chave, ate, runId, convId] = a;
            const agora = isCron ? a[6] : a[4];
            const row = t.runs.get(runId);
            const convOk = !s.includes('EXISTS (SELECT 1 FROM hermes_conv') || t.conv.has(convId);
            const livre = row && (row.escolha_claim == null || row.escolha_ate == null || row.escolha_ate <= agora);
            const yoloOk = !isCron || (row && row.modo === 'yolo' && row.created > 0 && row.created >= a[4] && row.created <= a[5]);
            if (row && row.conv_id === convId && row.fim == null && convOk && livre && yoloOk) {
              row.escolha_claim = chave;
              row.escolha_ate = ate;
              if (isDeny && row.modo === 'yolo') row.modo = 'smart';
              return { meta: { changes: 1 } };
            }
            return { meta: { changes: 0 } };
          }
          else if (s.startsWith("UPDATE hermes_runs SET modo = 'smart'")) {
            const row = t.runs.get(a[0]);
            if (row && row.modo === 'yolo' && row.fim == null) { row.modo = 'smart'; return { meta: { changes: 1 } }; }
            return { meta: { changes: 0 } };
          }
          else if (s.startsWith('DELETE FROM hermes_runs WHERE conv_id')) { for (const [k, v] of t.runs) if (v.conv_id === a[0]) t.runs.delete(k); }
          else if (s.startsWith('DELETE FROM hermes_conv WHERE id = ?')) t.conv.delete(a[0]);
          else if (s.startsWith('INSERT INTO kv')) t.kv.set(s.match(/'(hermes_\w+)'/)[1], { v: a[0], at: a[1] });
          return { meta: { changes: 1 } };
        },
      };
    },
    sha,
  };
}

/* ---------- Hermes falso (o binding VPC) ---------- */
const ASSINATURA = 'claude-subscription-directsdk-experimental';
const MODELOS_HERMES = {
  model: 'claude-opus-5-6[1m]', provider: ASSINATURA,
  providers: [
    { slug: 'nous', authenticated: true, models: ['nous/welcome'] },
    { slug: 'anthropic', authenticated: true, models: ['claude-opus-4-20250514'] },
    { slug: ASSINATURA, authenticated: true, models: ['claude-sonnet-5-5[1m]', 'claude-haiku-4-5-20251001', 'claude-opus-5-5[1m]', 'claude-opus-5-6[1m]', 'claude-fable-5-2[1m]', 'claude-fable-5'] },
    { slug: 'openai-codex', authenticated: true, models: ['gpt-6.2-sol', 'gpt-6.3-astra'] },
  ],
};
function fakeHermes({ offline = false } = {}) {
  const calls = [];
  const runStatus = {};
  const modelos = { atual: MODELOS_HERMES };
  const runPend = {}; // run_id -> pending_controls (Hermes com session authority)
  let n = 0;
  const api = {
    calls, runStatus, runPend, modelos, mensagens: null,
    async fetch(u, init = {}) {
      const url = new URL(u), p = url.pathname, m = init.method || 'GET';
      calls.push({ p, m, auth: new Headers(init.headers).get('authorization'), body: init.body ? JSON.parse(init.body) : null, lastId: new Headers(init.headers).get('last-event-id') });
      if (offline) throw new TypeError('connection refused');
      const j = (o, s = 200) => new Response(JSON.stringify(o), { status: s, headers: { 'content-type': 'application/json' } });
      if (p === '/api/model/options') return j(modelos.atual);
      if (p === '/health') return j({ status: 'ok' });
      if (p === '/api/sessions' && m === 'POST') return j({ session: { id: 'api_123_abcdef' } }, 201);
      if (p === '/v1/runs' && m === 'POST') { const id = 'run_0123456789abcd' + String(n++).padStart(2, '0'); runStatus[id] = n === 1 ? 'running' : 'queued'; return j({ run_id: id, status: 'started' }, 202); }
      const rs = p.match(/^\/v1\/runs\/(run_[a-z0-9]+)$/);
      if (rs && m === 'GET') return runStatus[rs[1]] ? j({ run_id: rs[1], status: runStatus[rs[1]], ...(runStatus[rs[1]] === 'completed' ? { usage: { input_tokens: 41000, output_tokens: 200, cache_read_tokens: 30000 } } : {}), ...(runPend[rs[1]] ? { pending_controls: runPend[rs[1]], execution_generation: 2 } : {}) }) : j({}, 404);
      if (p.endsWith('/messages') && api.mensagens) return j({ data: api.mensagens });
      if (p.endsWith('/steer')) return runStatus[p.split('/')[3]] === 'running' ? j({ accepted: true }) : j({ error: { code: 'run_not_steerable' } }, 409);
      if (p.endsWith('/messages')) return j({ data: [
        { id: 1, role: 'user', content: 'oi' },
        { id: 2, role: 'assistant', content: '', reasoning: 'segredo interno', tool_calls: [{ function: { name: 'terminal', arguments: '{"command":"cat senha.txt"}' } }] },
        { id: 3, role: 'tool', content: 'conteúdo do arquivo' },
        { id: 4, role: 'assistant', content: 'Olá!', reasoning: 'pensando' },
      ] });
      if (p.endsWith('/events')) return new Response('id: 0\ndata: {"event":"message.delta","delta":"Olá"}\n\n', { headers: { 'content-type': 'text/event-stream' } });
      if (p.endsWith('/approval')) {
        const id = p.split('/')[3];
        if (runPend[id]) {
          const b = JSON.parse(init.body);
          if (Object.keys(b).sort().join() !== 'choice,execution_generation,request_id') return j({ error: { code: 'invalid_params' } }, 400);
          if (!runPend[id].some(x => x.prompt_id === b.request_id)) return j({ error: { code: 'approval_not_pending' } }, 409);
        }
        return j({ ok: true });
      }
      if (p.endsWith('/stop')) return j({ ok: true });
      return j({}, 404);
    },
  };
  return api;
}

const ORIGIN = 'https://app.test';
function setup(opts) {
  const DB = fakeDb(), HERMES = fakeHermes(opts);
  const env = { DB, HERMES, HERMES_KEY: 'chave-do-hermes', AGENT_TOKEN: 'token-do-agente-bem-comprido' };
  const go = (path, init = {}, cookie = true) => {
    const h = new Headers(init.headers || {});
    // o worker guarda o SHA-256 do cookie; aqui a sessão falsa é procurada pelo hash
    if (cookie) h.set('cookie', 'mv_s=sessao-de-teste');
    if (init.method && init.method !== 'GET') h.set('origin', ORIGIN);
    return worker.fetch(new Request(ORIGIN + path, { ...init, headers: h }), env, { waitUntil() { } });
  };
  return { env, DB, HERMES, go };
}
// hash do cookie "sessao-de-teste", como o worker calcula
async function hashSessao(DB) {
  const h = new Uint8Array(await crypto.subtle.digest('SHA-256', new TextEncoder().encode('sessao-de-teste')));
  DB.t.sessions.set([...h].map(b => b.toString(16).padStart(2, '0')).join(''), { expires: Date.now() + 864e5 * 100 });
}

test('sem sessão, nada da ponte responde', async () => {
  const { go } = setup();
  const r = await go('/api/hermes/status', {}, false);
  assert.equal(r.status, 401);
});

test('POST de outro site é recusado', async () => {
  const { env } = setup();
  const r = await worker.fetch(new Request(ORIGIN + '/api/hermes/conversas', { method: 'POST', headers: { origin: 'https://mal.example', cookie: 'mv_s=x' }, body: '{}' }), env, {});
  assert.equal(r.status, 403);
});

test('status: online e a chave vai só para o Hermes', async () => {
  const { go, DB, HERMES } = setup();
  await hashSessao(DB);
  const r = await go('/api/hermes/status');
  const j = await r.json();
  assert.equal(r.status, 200);
  assert.equal(j.online, true);
  assert.equal(HERMES.calls[0].auth, 'Bearer chave-do-hermes');
  assert.ok(!JSON.stringify(j).includes('chave-do-hermes'));
});

test('status: computador desligado aparece como offline, sem erro', async () => {
  const { go, DB } = setup({ offline: true });
  await hashSessao(DB);
  const j = await (await go('/api/hermes/status')).json();
  assert.equal(j.online, false);
});

test('mensagem longa: preserva o fim no envio e na retomada; rejeita excesso sem cortar', async () => {
  const { go, DB, HERMES } = setup();
  await hashSessao(DB);
  const c = await (await go('/api/hermes/conversas', { method: 'POST', body: '{}' })).json();
  const enviar = texto => go('/api/hermes/conversas/' + c.id + '/enviar', { method: 'POST', body: JSON.stringify({ texto }) });
  const longo = 'ação '.repeat(12500) + 'fim';
  assert.equal((await enviar(longo)).status, 202);
  assert.equal(HERMES.calls.find(x => x.p === '/v1/runs').body.input, longo);
  const { execucoes } = await (await go('/api/hermes/conversas/' + c.id + '/execucoes')).json();
  assert.equal(execucoes[0].texto, longo);
  assert.equal((await enviar(' '.repeat(10) + 'x'.repeat(100001))).status, 413);
});

test('criar conversa, mandar mensagem, acompanhar e aprovar', async () => {
  const { go, DB, HERMES } = setup();
  await hashSessao(DB);
  const c = await (await go('/api/hermes/conversas', { method: 'POST', body: '{}' })).json();
  assert.equal(c.id, 'api_123_abcdef');
  // o Hermes exige título único: a conversa é criada sem título lá (o título fica só no app)
  assert.deepEqual(HERMES.calls.find(x => x.p === '/api/sessions').body, {});
  const e = await go('/api/hermes/conversas/' + c.id + '/enviar', { method: 'POST', body: JSON.stringify({ texto: 'Resuma meu dia' }) });
  assert.equal(e.status, 202);
  const { run_id, modo } = await e.json();
  assert.equal(modo, 'smart');
  assert.equal(DB.t.runs.get(run_id).modo, 'smart');
  assert.equal(DB.t.conv.get(c.id).title, 'Resuma meu dia');
  const ev = await go('/api/hermes/execucoes/' + run_id + '/eventos', { headers: { 'last-event-id': '3' } });
  assert.equal(ev.headers.get('content-type'), 'text/event-stream; charset=utf-8');
  assert.match(await ev.text(), /message\.delta/);
  assert.equal(HERMES.calls.at(-1).lastId, '3');
  const ap = await go('/api/hermes/execucoes/' + run_id + '/aprovacao', { method: 'POST', body: JSON.stringify({ escolha: 'once', request_id: 'r1' }) });
  assert.equal(ap.status, 200);
  assert.deepEqual(HERMES.calls.at(-1).body, { choice: 'once', request_id: 'r1' });
});

test('aprovação no Hermes com session authority usa prompt_id e execution_generation da execução', async () => {
  const { go, DB, HERMES } = setup();
  await hashSessao(DB);
  const c = await (await go('/api/hermes/conversas', { method: 'POST', body: '{}' })).json();
  const { run_id } = await (await go('/api/hermes/conversas/' + c.id + '/enviar', { method: 'POST', body: JSON.stringify({ texto: 'oi' }) })).json();
  HERMES.runPend[run_id] = [{ kind: 'approval', prompt_id: 'p_abc', execution_generation: 2, command: 'rm x', choices: ['once', 'deny'] }];
  // pedido vencido (id real diferente do pendente atual): não confunde com o pedido novo
  const n0 = HERMES.calls.length;
  const old = await go('/api/hermes/execucoes/' + run_id + '/aprovacao', { method: 'POST', body: JSON.stringify({ escolha: 'once', request_id: 'p_antigo' }) });
  assert.equal(old.status, 409);
  assert.ok(!HERMES.calls.slice(n0).some(x => x.p.endsWith('/approval')));
  // o app pode ter um id provisório (req-0, quando o SSE não mandou id): o servidor usa o único pedido pendente
  const ap = await go('/api/hermes/execucoes/' + run_id + '/aprovacao', { method: 'POST', body: JSON.stringify({ escolha: 'once', request_id: 'req-0' }) });
  assert.equal(ap.status, 200);
  assert.deepEqual(HERMES.calls.at(-1).body, { request_id: 'p_abc', execution_generation: 2, choice: 'once' });
  // pedido que já expirou: 409 com mensagem clara, sem chamar /approval
  HERMES.runPend[run_id] = [];
  const n = HERMES.calls.length;
  const ex = await go('/api/hermes/execucoes/' + run_id + '/aprovacao', { method: 'POST', body: JSON.stringify({ escolha: 'deny', request_id: 'p_abc' }) });
  assert.equal(ex.status, 409);
  assert.match((await ex.json()).error.message, /expirou/);
  assert.ok(!HERMES.calls.slice(n).some(x => x.p.endsWith('/approval')));
});

test('aprovação "sempre" não é aceita pelo app', async () => {
  const { go, DB } = setup();
  await hashSessao(DB);
  DB.t.runs.set('run_0123456789abcdef', { run_id: 'run_0123456789abcdef', conv_id: 'api_123_abcdef', created: Date.now() });
  const r = await go('/api/hermes/execucoes/run_0123456789abcdef/aprovacao', { method: 'POST', body: JSON.stringify({ escolha: 'always' }) });
  assert.equal(r.status, 400);
});

test('só conversas e execuções criadas pelo app são acessíveis', async () => {
  const { go, DB } = setup();
  await hashSessao(DB);
  assert.equal((await go('/api/hermes/conversas/local-sessao-do-terminal/mensagens')).status, 404);
  assert.equal((await go('/api/hermes/execucoes/run_aaaaaaaaaaaaaaaa/eventos')).status, 404);
  assert.equal((await go('/api/hermes/conversas/..%2F..%2Fapi/mensagens')).status, 400);
});

test('limite de mensagens por minuto', async () => {
  const { go, DB } = setup();
  await hashSessao(DB);
  DB.t.conv.set('api_123_abcdef', { id: 'api_123_abcdef', title: 'x', created: 1, updated: 1 });
  for (let i = 0; i < 12; i++) DB.t.runs.set('run_x' + i, { conv_id: 'api_123_abcdef', created: Date.now() });
  const r = await go('/api/hermes/conversas/api_123_abcdef/enviar', { method: 'POST', body: JSON.stringify({ texto: 'oi' }) });
  assert.equal(r.status, 429);
});

test('histórico mostra pensamento, comando e começo do resultado, sem segredos', () => {
  const m = limparMensagens([
    { id: 1, role: 'user', content: 'oi' },
    { id: 2, role: 'assistant', content: '', reasoning: 'Vou olhar a agenda primeiro.', tool_calls: [{ id: 'c1', function: { name: 'terminal', arguments: '{"command":"cat config"}' } }] },
    { id: 3, role: 'tool', tool_call_id: 'c1', content: '{"output":"token=abc123def456","exit_code":0}' },
    { id: 4, role: 'assistant', content: 'Olá!' },
    { id: 5, role: 'assistant', content: '', reasoning_content: 'só pensei' },
  ]);
  assert.equal(m.length, 4);
  assert.deepEqual(m[1].ferramentas, ['terminal']);
  assert.equal(m[1].pensamento, 'Vou olhar a agenda primeiro.');
  assert.equal(m[1].chamadas[0].comando, 'cat config');
  assert.equal(m[1].chamadas[0].saida, 'token=***');
  assert.equal(m[2].pensamento, undefined);
  assert.equal(m[3].pensamento, 'só pensei');
});

test('custo equivalente na API: preço por modelo, cache mais barato, padrão do computador', () => {
  const c = custoUSD('claude-opus-5-5', { input_tokens: 41771, output_tokens: 201 });
  assert.equal(c.modelo, 'claude-opus-5-5');
  assert.equal(c.usd, Math.round((41771 * 4 + 201 * 20) / 1e6 * 10000) / 10000);
  const cache = custoUSD('claude-opus-5-5', { input_tokens: 41771, output_tokens: 201, cache_read_tokens: 40000 });
  assert.ok(cache.usd < c.usd / 3);
  assert.equal(custoUSD(null, { input_tokens: 1e6, output_tokens: 0 }).modelo, 'claude-opus-5-6');
  assert.equal(custoUSD(null, { input_tokens: 1e6, output_tokens: 0 }).usd, 4);
  assert.equal(custoUSD('claude-opus-5-5', {}), null);
  assert.equal(custoUSD('claude-opus-5-5', null), null);
  const f = custoUSD('claude-fable-5-2', { input_tokens: 1e6, output_tokens: 1e6 });
  assert.equal(f.modelo, 'claude-fable-5-2');
  assert.equal(f.usd, 48);
});

test('histórico compactado: recupera a conversa inteira na ordem do Hermes, inclusive antes do cursor', async () => {
  const { go, DB, HERMES } = setup();
  await hashSessao(DB);
  const id = 'api_123_abcdef';
  DB.t.conv.set(id, { id, title: 'x', created: 1, updated: 1 });
  const cursor = 'pagina+/=2';
  const recente = { id: 20, role: 'user', content: 'e agora?' };
  HERMES.fetch = async u => {
    const q = new URL(u).searchParams;
    if (q.get('include_compacted') !== 'true') return Response.json({ data: [recente] });
    if (!q.has('before_cursor')) return Response.json({ data: [recente], pagination: { has_more: true, next_cursor: cursor } });
    assert.equal(q.get('before_cursor'), cursor);
    return Response.json({ data: [
      { id: 19, role: 'user', content: 'início' }, { role: 'session_meta', content: 'interno' },
      { role: 'tool', content: 'privado' }, { id: 2, role: 'assistant', content: 'resposta' },
    ], pagination: { has_more: false } });
  };
  const r = await go('/api/hermes/conversas/' + id + '/mensagens');
  assert.equal(r.status, 200);
  assert.deepEqual((await r.json()).mensagens.map(m => m.texto), ['início', 'resposta', 'e agora?']);
});

test('custo vai para a última resposta do turno certo', () => {
  const msgs = [
    { papel: 'dono', texto: 'oi' }, { papel: 'hermes', texto: 'passo' }, { papel: 'hermes', texto: 'Olá!' },
    { papel: 'dono', texto: 'e  agora?\n[[arquivo:arq_x]]' }, { papel: 'hermes', texto: 'Feito.' },
  ];
  const total = anexarCustos(msgs, [{ texto: 'oi', custo: { usd: 0.1 } }, { texto: 'e agora? [[arquivo:arq_x]]', custo: { usd: 0.25 } }, { texto: 'sumiu', custo: { usd: 0.05 } }]);
  assert.equal(msgs[1].custo, undefined);
  assert.equal(msgs[2].custo.usd, 0.1);
  assert.equal(msgs[4].custo.usd, 0.25);
  assert.equal(total, 0.4);
});

test('conversa guarda o uso ao terminar e devolve o custo no histórico; passos trazem o pensamento', async () => {
  const { go, DB, HERMES: H } = setup();
  await hashSessao(DB);
  DB.t.conv.set('api_123_abcdef', { id: 'api_123_abcdef', title: 'x', created: 1, updated: 1 });
  const e = await (await go('/api/hermes/conversas/api_123_abcdef/enviar', { method: 'POST', body: JSON.stringify({ texto: 'oi' }) })).json();
  H.runStatus[e.run_id] = 'completed';
  const j = await (await go('/api/hermes/conversas/api_123_abcdef/mensagens')).json();
  assert.ok(DB.t.runs.get(e.run_id).uso.includes('41000'));
  const resp = j.mensagens.filter(x => x.papel === 'hermes').at(-1);
  assert.equal(resp.texto, 'Olá!');
  assert.equal(resp.pensamento, 'pensando');
  assert.ok(resp.custo && resp.custo.usd > 0 && resp.custo.modelo === 'claude-opus-5-6');
  assert.equal(j.custoTotal, resp.custo.usd);
  const st = await (await go('/api/hermes/execucoes/' + e.run_id)).json();
  assert.equal(st.custo.usd, resp.custo.usd);
  const p = await (await go('/api/hermes/execucoes/' + e.run_id + '/passos')).json();
  assert.ok(Array.isArray(p.mensagens));
});

test('uso: só com o token do agente, e o app lê depois', async () => {
  const { env, go, DB } = setup();
  await hashSessao(DB);
  const post = (auth, body) => worker.fetch(new Request(ORIGIN + '/api/agente/uso', { method: 'POST', headers: auth ? { authorization: 'Bearer ' + auth } : {}, body: JSON.stringify(body) }), env, {});
  const uso = { coletado: '2026-12-12T17:00:00Z', planos: [{ id: 'claude', nome: 'Claude', janelas: [{ id: '5h', nome: 'Sessão', usado: 8, renova: '2026-12-12T21:50:00Z' }] }] };
  assert.equal((await post(null, uso)).status, 401);
  assert.equal((await post('errado', uso)).status, 401);
  assert.equal((await post('token-do-agente-bem-comprido', uso)).status, 200);
  const j = await (await go('/api/hermes/status')).json();
  assert.equal(j.uso.planos[0].janelas[0].usado, 8);
});

test('uso: valida e limita os valores', () => {
  const u = validarUso({ planos: [{ id: 'g<script>', nome: 'Gemini', janelas: [{ id: 'semana', nome: 'Semana', usado: 150, renova: 'lixo' }] }] });
  assert.equal(u.planos[0].id, 'gscript');
  assert.equal(u.planos[0].janelas[0].usado, 100);
  assert.equal(u.planos[0].janelas[0].renova, null);
  assert.throws(() => validarUso({ planos: [{ janelas: [{ usado: 'x' }] }] }));
});

test('preferências: padrão, salvar e valer na próxima mensagem', async () => {
  const { go, DB, HERMES } = setup();
  await hashSessao(DB);
  let j = await (await go('/api/hermes/preferencias')).json();
  assert.deepEqual(j.preferencias, { rami: { modelo: 'padrao', esforco: 'none' }, claude: { modelo: 'padrao', esforco: 'padrao' }, gemini: { modelo: 'auto', esforco: 'high' }, papeis: { planejar: 'auto', revisar: 'auto' } });
  assert.ok(j.opcoes.claude.modelos.some(m => m.prov === 'openai-codex') && j.opcoes.papeis.funcoes.length === 2);
  assert.ok(j.opcoes.claude.modelos.length >= 3 && j.opcoes.gemini.modelos.length >= 3);
  // padrão: nada de modelo na execução
  const c = await (await go('/api/hermes/conversas', { method: 'POST', body: '{}' })).json();
  await go('/api/hermes/conversas/' + c.id + '/enviar', { method: 'POST', body: JSON.stringify({ texto: 'oi' }) });
  let run = HERMES.calls.filter(x => x.p === '/v1/runs').at(-1).body;
  assert.equal(run.model, undefined);
  assert.equal(run.model_options, undefined);
  // salva só o Claude; o Gemini continua
  let r = await go('/api/hermes/preferencias', { method: 'PUT', body: JSON.stringify({ claude: { modelo: 'claude-sonnet-5-5', esforco: 'low' } }) });
  assert.equal(r.status, 200);
  r = await go('/api/hermes/preferencias', { method: 'PUT', body: JSON.stringify({ gemini: { modelo: 'hydrogen', esforco: 'xhigh' } }) });
  j = await r.json();
  assert.deepEqual(j.preferencias, { rami: { modelo: 'padrao', esforco: 'none' }, claude: { modelo: 'claude-sonnet-5-5', esforco: 'low' }, gemini: { modelo: 'hydrogen', esforco: 'xhigh' }, papeis: { planejar: 'auto', revisar: 'auto' } });
  DB.t.runs.clear();
  await go('/api/hermes/conversas/' + c.id + '/enviar', { method: 'POST', body: JSON.stringify({ texto: 'de novo' }) });
  run = HERMES.calls.filter(x => x.p === '/v1/runs').at(-1).body;
  assert.equal(run.model, 'claude-sonnet-5-5[1m]');
  assert.equal(run.provider, 'claude-subscription-directsdk-experimental');
  assert.deepEqual(run.model_options, { reasoning: { effort: 'low' } });
  assert.doesNotMatch(run.instructions, /fluxo-multimodelo|Planejar:|Revisar:|Construir:|--model gemini/);
  assert.doesNotMatch(run.instructions, /modelo da conversa|planejar, executar e revisar/);
  // GPT respondendo no chat + papéis: "Máximo" vira "Muito alto"; os outros campos continuam
  r = await go('/api/hermes/preferencias', { method: 'PUT', body: JSON.stringify({ claude: { modelo: 'gpt-6.3-astra', esforco: 'max' }, papeis: { revisar: 'gpt-6.2-sol' } }) });
  j = await r.json();
  assert.deepEqual(j.preferencias.claude, { modelo: 'gpt-6.3-astra', esforco: 'xhigh' });
  assert.deepEqual(j.preferencias.papeis, { planejar: 'auto', revisar: 'gpt-6.2-sol' });
  assert.equal(j.preferencias.gemini.modelo, 'hydrogen');
  r = await go('/api/hermes/preferencias', { method: 'PUT', body: JSON.stringify({ papeis: { planejar: 'claude-opus-5-5' } }) });
  assert.deepEqual((await r.json()).preferencias.papeis, { planejar: 'claude-opus-5-5', revisar: 'gpt-6.2-sol' });
  DB.t.runs.clear();
  await go('/api/hermes/conversas/' + c.id + '/enviar', { method: 'POST', body: JSON.stringify({ texto: 'e agora' }) });
  run = HERMES.calls.filter(x => x.p === '/v1/runs').at(-1).body;
  assert.equal(run.model, 'gpt-6.3-astra');
  assert.equal(run.provider, 'openai-codex');
  assert.deepEqual(run.model_options, { reasoning: { effort: 'xhigh' } });
  assert.doesNotMatch(run.instructions, /fluxo-multimodelo|Planejar:|Revisar:|Construir:|--model gemini/);
  assert.doesNotMatch(run.instructions, /modelo da conversa|planejar, executar e revisar/);
});

test('Claude vai sempre pela assinatura, nunca pela chave de API', () => {
  const claudes = opcoesDe(CATALOGO_RESERVA).claude.modelos.filter(m => m.grupo === 'Claude');
  assert.ok(claudes.some(m => m.id === 'claude-opus-5-6'));
  for (const m of claudes) {
    const { corpo } = aplicarPref(validarPref({ claude: { modelo: m.id } }));
    assert.equal(corpo.model, m.id);
    assert.equal(corpo.provider, 'claude-subscription-directsdk-experimental');
    assert.ok(PRECOS[m.id], m.id);
  }
});

test('catálogo: nomes, ordem, principais e só provedores de plano', () => {
  const cat = montarCatalogo(MODELOS_HERMES);
  assert.equal(cat.padrao, 'claude-opus-5-6');
  assert.deepEqual(cat.modelos.filter(m => m.principal).map(m => m.nome), ['Claude Fable 5.2', 'Claude Opus 5.6', 'Claude Sonnet 5.5', 'Claude Haiku 4.5', 'GPT-6.3 Astra', 'GPT-6.2 Sol']);
  assert.deepEqual(cat.modelos.filter(m => !m.principal).map(m => m.nome), ['Claude Fable 5', 'Claude Opus 5.5']);
  assert.ok(!cat.modelos.some(m => /nous|20250514/.test(m.id)));
  assert.equal(cat.modelos.find(m => m.id === 'claude-opus-5-6').rota, 'claude-opus-5-6[1m]');
  assert.equal(montarCatalogo({ providers: [] }), null);
  assert.equal(montarCatalogo({ error: 'x' }), null);
});

test('modelo lançado depois aparece sozinho, pode ser escolhido e some sem quebrar', async () => {
  const { go, DB, HERMES } = setup();
  await hashSessao(DB);
  const pega = async () => (await go('/api/hermes/preferencias')).json();
  const nomes = j => j.opcoes.claude.modelos.map(m => m.nome);
  const vencer = () => { DB.t.kv.get('hermes_modelos').at -= 11 * 60e3; };
  const lancar = f => { const m = structuredClone(MODELOS_HERMES); f(m.providers); HERMES.modelos.atual = m; };
  assert.ok(!nomes(await pega()).includes('Claude Opus 6'));
  lancar(p => { p[2].models.push('claude-opus-6[1m]'); p[3].authenticated = false; });
  assert.ok(!nomes(await pega()).includes('Claude Opus 6')); // dentro dos 10 min vale a lista guardada
  vencer();
  let j = await pega();
  assert.equal(j.opcoes.claude.modelos.find(m => m.nome === 'Claude Opus 6').principal, true);
  assert.equal(j.opcoes.claude.modelos.find(m => m.nome === 'Claude Opus 5.6').principal, false);
  assert.ok(!nomes(j).some(n => n.startsWith('GPT')));
  assert.equal((await go('/api/hermes/preferencias', { method: 'PUT', body: JSON.stringify({ claude: { modelo: 'claude-opus-6', esforco: 'high' } }) })).status, 200);
  const c = await (await go('/api/hermes/conversas', { method: 'POST', body: '{}' })).json();
  await go('/api/hermes/conversas/' + c.id + '/enviar', { method: 'POST', body: JSON.stringify({ texto: 'oi' }) });
  const run = HERMES.calls.filter(x => x.p === '/v1/runs').at(-1).body;
  assert.equal(run.model, 'claude-opus-6[1m]');
  assert.equal(run.provider, ASSINATURA);
  assert.equal(custoUSD(run.model, { input_tokens: 1e6, output_tokens: 0 }).usd, 4); // preço da família
  // Hermes sem resposta útil: a lista guardada continua
  HERMES.modelos.atual = { providers: [] }; vencer();
  assert.ok(nomes(await pega()).includes('Claude Opus 6'));
  // o modelo escolhido saiu da conta: volta ao padrão e mantém o esforço
  HERMES.modelos.atual = MODELOS_HERMES;
  assert.deepEqual((await pega()).preferencias.claude, { modelo: 'padrao', esforco: 'high' });
});

test('preferências: valores fora da lista são recusados', async () => {
  const { go, DB } = setup();
  await hashSessao(DB);
  assert.equal((await go('/api/hermes/preferencias', { method: 'PUT', body: JSON.stringify({ claude: { modelo: 'gpt-9' } }) })).status, 400);
  assert.equal((await go('/api/hermes/preferencias', { method: 'PUT', body: JSON.stringify({ gemini: { esforco: 'max' } }) })).status, 400);
  assert.throws(() => validarPref({ claude: { esforco: 'turbo' } }));
  assert.equal(modeloAgy({ modelo: 'carbon', esforco: 'xhigh' }), 'gemini-4-carbon-high');
  assert.equal(modeloAgy({ modelo: 'auto', esforco: 'high' }), null);
  assert.equal(aplicarPref(validarPref({})).linha, undefined);
  assert.equal((await go('/api/hermes/preferencias', { method: 'PUT', body: JSON.stringify({ papeis: { planejar: 'gemini' } }) })).status, 400);
  assert.equal((await go('/api/hermes/preferencias', { method: 'PUT', body: JSON.stringify({ papeis: { construir: 'gpt-6-luna' } }) })).status, 200);
});

test('fila: mensagens seguidas ficam na fila, o estado sobrevive e termina sozinho', async () => {
  const { go, DB, HERMES } = setup();
  await hashSessao(DB);
  const c = await (await go('/api/hermes/conversas', { method: 'POST', body: '{}' })).json();
  const a = await (await go('/api/hermes/conversas/' + c.id + '/enviar', { method: 'POST', body: JSON.stringify({ texto: 'Primeira tarefa longa' }) })).json();
  const b = await (await go('/api/hermes/conversas/' + c.id + '/enviar', { method: 'POST', body: JSON.stringify({ texto: 'Segunda,   na fila' }) })).json();
  let ex = (await (await go('/api/hermes/conversas/' + c.id + '/execucoes')).json()).execucoes;
  assert.deepEqual(ex.map(x => [x.run_id, x.status, x.texto]), [[a.run_id, 'running', 'Primeira tarefa longa'], [b.run_id, 'queued', 'Segunda, na fila']]);
  let lista = (await (await go('/api/hermes/conversas')).json()).conversas;
  assert.equal(lista[0].trabalhando, true);
  assert.equal(lista[0].fila, 1);
  // a primeira termina; a segunda começa
  HERMES.runStatus[a.run_id] = 'completed';
  HERMES.runStatus[b.run_id] = 'running';
  ex = (await (await go('/api/hermes/conversas/' + c.id + '/execucoes')).json()).execucoes;
  assert.deepEqual(ex.map(x => x.run_id), [b.run_id]);
  assert.ok(DB.t.runs.get(a.run_id).fim);
  // a segunda some do Hermes (reiniciou): sai das abertas
  delete HERMES.runStatus[b.run_id];
  lista = (await (await go('/api/hermes/conversas')).json()).conversas;
  assert.equal(lista[0].trabalhando, false);
  assert.equal(lista[0].fila, 0);
});

test('fila: computador desligado mantém o último estado conhecido', async () => {
  const { go, DB, env } = setup();
  await hashSessao(DB);
  const c = await (await go('/api/hermes/conversas', { method: 'POST', body: '{}' })).json();
  await go('/api/hermes/conversas/' + c.id + '/enviar', { method: 'POST', body: JSON.stringify({ texto: 'oi' }) });
  env.HERMES.fetch = async () => { throw new TypeError('offline'); };
  const ex = (await (await go('/api/hermes/conversas/' + c.id + '/execucoes')).json()).execucoes;
  assert.equal(ex.length, 1);
  assert.equal(ex[0].offline, true);
});

test('fakeDb: aprovação serializa claim concorrente com 409, libera no finally e execucoesAbertas mantém o yolo antigo', async () => {
  const { go, DB, HERMES } = setup();
  await hashSessao(DB);
  const c = await (await go('/api/hermes/conversas', { method: 'POST', body: '{}' })).json();
  const { run_id } = await (await go('/api/hermes/conversas/' + c.id + '/enviar', {
    method: 'POST',
    body: JSON.stringify({ texto: 'tarefa', modo: 'yolo', confirmarYolo: true }),
  })).json();
  HERMES.runPend[run_id] = [{ kind: 'approval', prompt_id: 'p_1', execution_generation: 2, choices: ['once', 'deny'] }];

  // Bloqueia a primeira chamada de aprovação enquanto uma segunda concorrente chega
  let entrou;
  const noApproval = new Promise(res => { entrou = res; });
  let liberar;
  const pausa = new Promise(res => { liberar = res; });
  const origFetch = HERMES.fetch.bind(HERMES);
  HERMES.fetch = async (u, init) => {
    if (new URL(u).pathname.endsWith('/approval')) {
      entrou();
      await pausa;
    }
    return origFetch(u, init);
  };

  const p1 = go('/api/hermes/execucoes/' + run_id + '/aprovacao', { method: 'POST', body: JSON.stringify({ escolha: 'once', request_id: 'p_1' }) });
  await noApproval;
  assert.ok(DB.t.runs.get(run_id).escolha_claim);

  // Segunda decisão concorrente recebe 409 e, por ser deny, desarma YOLO para os próximos pedidos
  const p2 = await go('/api/hermes/execucoes/' + run_id + '/aprovacao', { method: 'POST', body: JSON.stringify({ escolha: 'deny', request_id: 'p_1' }) });
  assert.equal(p2.status, 409);
  assert.equal(DB.t.runs.get(run_id).modo, 'smart');

  liberar();
  assert.equal((await p1).status, 200);
  assert.equal(DB.t.runs.get(run_id).escolha_claim, null);
  assert.equal(DB.t.runs.get(run_id).escolha_ate, null);

  // YOLO não vence: a execução antiga continua em yolo em /execucoes
  DB.t.runs.get(run_id).modo = 'yolo';
  DB.t.runs.get(run_id).created = Date.now() - (2 * 3600e3 + 60e3);
  const ex = (await (await go('/api/hermes/conversas/' + c.id + '/execucoes')).json()).execucoes;
  assert.equal(ex.length, 1);
  assert.equal(ex[0].modo, 'yolo');
});

test('orientar: manda para a execução em andamento e avisa quando ela não aceita mais', async () => {
  const { go, DB, HERMES } = setup();
  await hashSessao(DB);
  const c = await (await go('/api/hermes/conversas', { method: 'POST', body: '{}' })).json();
  const { run_id } = await (await go('/api/hermes/conversas/' + c.id + '/enviar', { method: 'POST', body: JSON.stringify({ texto: 'oi' }) })).json();
  const orientar = texto => go('/api/hermes/execucoes/' + run_id + '/orientar', { method: 'POST', body: JSON.stringify({ texto }) });
  assert.equal((await orientar('em maiúsculas')).status, 200);
  assert.deepEqual(HERMES.calls.at(-1).body, { input: 'em maiúsculas' });
  assert.ok(HERMES.calls.at(-1).p.endsWith('/steer'));
  assert.equal((await orientar('  ')).status, 400);
  HERMES.runStatus[run_id] = 'completed';
  assert.equal((await orientar('tarde demais')).status, 409);
});

test('subagentes: espera todos e continua uma vez só, sem parecer mensagem do dono', async () => {
  const { go, DB, HERMES } = setup();
  await hashSessao(DB);
  const c = await (await go('/api/hermes/conversas', { method: 'POST', body: '{}' })).json();
  const agora = Date.now() / 1000;
  const envio = [
    { id: 1, role: 'user', content: 'delegue', timestamp: agora - 9 },
    { id: 2, role: 'assistant', content: '', tool_calls: [{ id: 't1', function: { name: 'delegate_task', arguments: '{"tasks":[{"goal":"A"}]}' } }], timestamp: agora - 8 },
    { id: 3, role: 'tool', tool_call_id: 't1', content: '{"status":"dispatched","delegation_id":"deleg_a1","goals":["A"]}', timestamp: agora - 7 },
    { id: 4, role: 'assistant', content: 'Deleguei.', timestamp: agora - 6 },
  ];
  HERMES.mensagens = envio;
  const ver = async () => (await go('/api/hermes/conversas/' + c.id + '/subagentes')).json();
  assert.deepEqual(await ver(), { abertas: ['deleg_a1'], run_id: null });
  HERMES.mensagens = [...envio, { id: 5, role: 'user', display_kind: 'async_delegation_complete', timestamp: agora - 5,
    content: '[ASYNC DELEGATION BATCH COMPLETE — deleg_a1]\n\n--- ✓ TASK 1/1: A  (status=completed, api_calls=1, 1s) ---\nfeito' }];
  const j = await ver();
  assert.match(j.run_id, /^run_/);
  assert.match(HERMES.calls.findLast(x => x.p === '/v1/runs').body.input, /^\[\[app\]\]/);
  const { execucoes } = await (await go('/api/hermes/conversas/' + c.id + '/execucoes')).json();
  assert.equal(execucoes[0].interno, true);
  assert.equal(execucoes[0].texto, '');
  HERMES.runStatus[j.run_id] = 'completed';
  await go('/api/hermes/conversas/' + c.id + '/execucoes');
  assert.equal((await ver()).run_id, null);
});
