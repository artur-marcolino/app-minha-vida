// Testes do contrato de escopo de permissão por envio (smart, manual, yolo) e reconciliação (acompanharEstela)
// usando SQLite real (node:sqlite), a migração 0011_permissoes.sql real e um Hermes simulado.
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { DatabaseSync } from 'node:sqlite';
import worker from '../../src/worker.js';
import { HttpError } from '../../src/http.js';
import { modoEnvio, instrucoes, acompanharEstela, execucoesAbertas } from '../../src/hermes.js';

const sql0011 = readFileSync(new URL('../../migrations/0011_permissoes.sql', import.meta.url), 'utf8');
const sql0012 = readFileSync(new URL('../../migrations/0012_escolha.sql', import.meta.url), 'utf8');
const ORIGIN = 'https://app.test';

function deferred() {
  let resolve, reject;
  const promise = new Promise((res, rej) => { resolve = res; reject = rej; });
  return { promise, resolve, reject };
}

// Adaptador mínimo de node:sqlite para a interface D1, aplicando o esquema base + migrações 0011 e 0012 reais.
function makeD1() {
  const db = new DatabaseSync(':memory:');
  db.exec(`
    CREATE TABLE sessions (hash TEXT PRIMARY KEY, created INTEGER NOT NULL, expires INTEGER NOT NULL, ua TEXT);
    CREATE TABLE kv (k TEXT PRIMARY KEY, v TEXT NOT NULL, at INTEGER NOT NULL);
    CREATE TABLE hermes_conv (id TEXT PRIMARY KEY, title TEXT NOT NULL, created INTEGER NOT NULL, updated INTEGER NOT NULL);
    CREATE TABLE hermes_runs (
      run_id  TEXT PRIMARY KEY,
      conv_id TEXT NOT NULL,
      created INTEGER NOT NULL,
      texto   TEXT NOT NULL DEFAULT '',
      status  TEXT NOT NULL DEFAULT 'started',
      fim     INTEGER,
      uso     TEXT,
      modelo  TEXT
    );
  `);
  db.exec(sql0011);
  db.exec(sql0012);

  return {
    raw: db,
    prepare(sql) {
      let args = [];
      const stmt = {
        bind(...a) { args = a; return stmt; },
        async first() { return db.prepare(sql).get(...args) ?? null; },
        async all() { return { results: db.prepare(sql).all(...args) }; },
        async run() {
          const r = db.prepare(sql).run(...args);
          return { meta: { changes: Number(r.changes) || 0 } };
        },
      };
      return stmt;
    },
  };
}

// Hermes simulado com suporte a estado por execução, controles pendentes, geração e injeção de falhas.
function makeHermes() {
  const calls = [];
  const runs = new Map();
  const overrides = new Map(); // runId -> fn(method, path, body) => Response | Promise<Response>
  let seq = 0;
  let convSeq = 0;
  const j = (o, status = 200) => new Response(JSON.stringify(o), { status, headers: { 'content-type': 'application/json' } });

  return {
    calls,
    runs,
    overrides,
    async fetch(u, init = {}) {
      const url = new URL(u);
      const p = url.pathname;
      const m = init.method || 'GET';
      const body = init.body ? JSON.parse(init.body) : null;
      calls.push({ p, m, body });

      if (p === '/api/sessions' && m === 'POST') {
        const id = 'api_conv_' + String(++convSeq).padStart(4, '0');
        return j({ session: { id } }, 201);
      }
      if (p === '/v1/runs' && m === 'POST') {
        const id = 'run_0123456789ab' + String(++seq).padStart(4, '0');
        runs.set(id, {
          run_id: id,
          session_id: body.session_id,
          status: 'running',
          execution_generation: 1,
          pending_controls: [],
        });
        return j({ run_id: id, status: 'started' }, 202);
      }

      const rm = p.match(/^\/v1\/runs\/([^/]+)(\/approval|\/stop)?$/);
      if (rm) {
        const id = rm[1];
        const sub = rm[2] || '';
        const ov = overrides.get(id);
        if (ov) {
          const res = await ov(m, sub, body, runs.get(id));
          if (res) return res;
        }
        const st = runs.get(id);
        if (!st) return j({}, 404);
        if (!sub && m === 'GET') return j(st);
        if (sub === '/stop' && m === 'POST') {
          st.status = 'cancelled';
          st.pending_controls = [];
          return j({ ok: true });
        }
        if (sub === '/approval' && m === 'POST') {
          if (!body || typeof body.request_id !== 'string' || !Number.isInteger(body.execution_generation) || (body.choice !== 'once' && body.choice !== 'deny')) {
            return j({ error: { code: 'invalid_params' } }, 400);
          }
          const pend = Array.isArray(st.pending_controls) ? st.pending_controls : [];
          const idx = pend.findIndex(x => x && x.kind === 'approval' && x.prompt_id === body.request_id && (x.execution_generation ?? st.execution_generation) === body.execution_generation);
          if (idx < 0) return j({ error: { code: 'approval_not_pending' } }, 409);
          pend.splice(idx, 1);
          if (!pend.length) st.status = 'running';
          return j({ ok: true });
        }
      }
      return j({}, 404);
    },
  };
}

async function setup() {
  const DB = makeD1();
  const HERMES = makeHermes();
  const token = 'sessao-permissoes';
  const hash = [...new Uint8Array(await crypto.subtle.digest('SHA-256', new TextEncoder().encode(token)))]
    .map(b => b.toString(16).padStart(2, '0')).join('');
  DB.raw.prepare('INSERT INTO sessions (hash, created, expires, ua) VALUES (?, ?, ?, ?)')
    .run(hash, Date.now(), Date.now() + 864e5 * 30, 'test');

  const env = { DB, HERMES, HERMES_KEY: 'chave-teste' };
  const go = (path, init = {}) => {
    const h = new Headers(init.headers || {});
    h.set('cookie', 'mv_s=' + token);
    if (init.method && init.method !== 'GET') h.set('origin', ORIGIN);
    return worker.fetch(new Request(ORIGIN + path, { ...init, headers: h }), env, { waitUntil() {} });
  };
  const novaConv = async () => (await (await go('/api/hermes/conversas', { method: 'POST', body: '{}' })).json()).id;
  return { env, DB, HERMES, go, novaConv };
}

test('modoEnvio valida padrão smart, manual, yolo só com confirmarYolo===true e recusa inválidos com HttpError 400', () => {
  assert.equal(modoEnvio(), 'smart');
  assert.equal(modoEnvio(null), 'smart');
  assert.equal(modoEnvio({}), 'smart');
  assert.equal(modoEnvio({ modo: 'smart' }), 'smart');
  assert.equal(modoEnvio({ modo: 'manual' }), 'manual');
  assert.equal(modoEnvio({ modo: 'yolo', confirmarYolo: true }), 'yolo');

  for (const ruim of [
    { modo: 'yolo' },
    { modo: 'yolo', confirmarYolo: false },
    { modo: 'yolo', confirmarYolo: 'true' },
    { modo: 'yolo', confirmarYolo: 1 },
    { modo: 'off' },
    { modo: 'always' },
    { modo: '' },
    { modo: 'YOLO', confirmarYolo: true },
  ]) {
    assert.throws(() => modoEnvio(ruim), e => e instanceof HttpError && e.status === 400);
  }
});

test('migração 0011 define coluna modo TEXT NOT NULL DEFAULT smart em hermes_runs', () => {
  const DB = makeD1();
  DB.raw.prepare('INSERT INTO hermes_runs (run_id, conv_id, created) VALUES (?, ?, ?)')
    .run('run_legado00000001', 'api_conv_0001', Date.now());
  const row = DB.raw.prepare('SELECT modo FROM hermes_runs WHERE run_id = ?').get('run_legado00000001');
  assert.equal(row.modo, 'smart');
});

test('smart: envio padrão grava modo smart, preserva identidade Estela e contratos técnicos e não autoaprova', async () => {
  const { env, DB, HERMES, go, novaConv } = await setup();
  const cid = await novaConv();

  const resp = await go('/api/hermes/conversas/' + cid + '/enviar', {
    method: 'POST',
    body: JSON.stringify({ texto: 'Resuma minhas tarefas' }),
  });
  assert.equal(resp.status, 202);
  const j = await resp.json();
  assert.equal(j.modo, 'smart');
  assert.equal(DB.raw.prepare('SELECT modo FROM hermes_runs WHERE run_id = ?').get(j.run_id).modo, 'smart');

  const postRun = HERMES.calls.find(c => c.p === '/v1/runs' && c.m === 'POST');
  assert.ok(postRun.body.instructions.includes('Estela'));
  assert.ok(postRun.body.instructions.includes('minha-vida-app'));
  assert.ok(postRun.body.instructions.includes('minha_vida.py'));
  assert.ok(postRun.body.instructions.includes('[[arquivo:arq_...]]'));
  assert.ok(postRun.body.instructions.includes('Antes de apagar qualquer coisa'));
  assert.ok(!postRun.body.instructions.includes('MANUAL'));
  assert.ok(!postRun.body.instructions.includes('YOLO'));
  // Nunca altera perfil do Hermes
  assert.ok(!HERMES.calls.some(c => c.p.includes('profile') || c.p.includes('config')));

  // Mesmo com approval pendente válido, modo smart nunca autoaprova
  const st = HERMES.runs.get(j.run_id);
  st.status = 'waiting_for_approval';
  st.execution_generation = 2;
  st.pending_controls = [{ kind: 'approval', prompt_id: 'apr_smart_1', execution_generation: 2, choices: ['once', 'deny'] }];

  const res = await acompanharEstela(env);
  assert.equal(res.aprovados, 0);
  assert.ok(!HERMES.calls.some(c => c.p.endsWith('/approval')));
  assert.equal(DB.raw.prepare('SELECT status FROM hermes_runs WHERE run_id = ?').get(j.run_id).status, 'waiting_for_approval');
});

test('manual: envia instrução de plano e confirmação explícita sem atrapalhar leituras e não autoaprova', async () => {
  const { env, DB, HERMES, go, novaConv } = await setup();
  const cid = await novaConv();

  const resp = await go('/api/hermes/conversas/' + cid + '/enviar', {
    method: 'POST',
    body: JSON.stringify({ texto: 'Organize minhas notas', modo: 'manual' }),
  });
  assert.equal(resp.status, 202);
  const j = await resp.json();
  assert.equal(j.modo, 'manual');
  assert.equal(DB.raw.prepare('SELECT modo FROM hermes_runs WHERE run_id = ?').get(j.run_id).modo, 'manual');

  const inst = HERMES.calls.find(c => c.p === '/v1/runs').body.instructions;
  assert.match(inst, /MANUAL/);
  assert.match(inst, /Leituras/);
  assert.match(inst, /plano/i);
  assert.match(inst, /"sim"/);
  assert.match(inst, /consentimento explícito/i);

  const st = HERMES.runs.get(j.run_id);
  st.status = 'waiting_for_approval';
  st.execution_generation = 3;
  st.pending_controls = [{ kind: 'approval', prompt_id: 'apr_man_1', execution_generation: 3, choices: ['once', 'deny'] }];

  const res = await acompanharEstela(env);
  assert.equal(res.aprovados, 0);
  assert.ok(!HERMES.calls.some(c => c.p.endsWith('/approval')));
  assert.equal(DB.raw.prepare('SELECT status FROM hermes_runs WHERE run_id = ?').get(j.run_id).status, 'waiting_for_approval');
});

test('yolo sem consentimento e modo inválido são recusados em /enviar antes de chamar o Hermes', async () => {
  const { DB, HERMES, go, novaConv } = await setup();
  const cid = await novaConv();
  const antes = HERMES.calls.length;

  const r1 = await go('/api/hermes/conversas/' + cid + '/enviar', {
    method: 'POST',
    body: JSON.stringify({ texto: 'Rode tudo', modo: 'yolo' }),
  });
  assert.equal(r1.status, 400);

  const r2 = await go('/api/hermes/conversas/' + cid + '/enviar', {
    method: 'POST',
    body: JSON.stringify({ texto: 'Rode tudo', modo: 'yolo', confirmarYolo: false }),
  });
  assert.equal(r2.status, 400);

  const r3 = await go('/api/hermes/conversas/' + cid + '/enviar', {
    method: 'POST',
    body: JSON.stringify({ texto: 'Rode tudo', modo: 'off' }),
  });
  assert.equal(r3.status, 400);

  assert.equal(HERMES.calls.length, antes);
  assert.equal(DB.raw.prepare('SELECT COUNT(*) AS n FROM hermes_runs').get().n, 0);
});

test('yolo autorizado autoaprova somente o próprio run (choice once com geração exata) e nunca fora do run', async () => {
  const { env, DB, HERMES, go, novaConv } = await setup();
  const cid = await novaConv();

  // Run 1: YOLO autorizado
  const rYolo = await go('/api/hermes/conversas/' + cid + '/enviar', {
    method: 'POST',
    body: JSON.stringify({ texto: 'Execute os testes', modo: 'yolo', confirmarYolo: true }),
  });
  assert.equal(rYolo.status, 202);
  const y = await rYolo.json();
  assert.equal(y.modo, 'yolo');

  const instYolo = HERMES.calls.find(c => c.p === '/v1/runs').body.instructions;
  assert.match(instYolo, /YOLO/);
  assert.match(instYolo, /somente para este envio|apenas para esta execução/i);
  assert.match(instYolo, /nunca altera permissões globais/i);
  assert.match(instYolo, /Antes de apagar qualquer coisa/);
  assert.match(instYolo, /editar lançamentos e contas/);

  // Run 2 na MESMA conversa: modo padrão (smart) — NÃO deve ser autoaprovado
  const rSmart = await go('/api/hermes/conversas/' + cid + '/enviar', {
    method: 'POST',
    body: JSON.stringify({ texto: 'Outra tarefa na mesma conversa' }),
  });
  const sm = await rSmart.json();
  assert.equal(sm.modo, 'smart');

  // Run 3: YOLO órfão (conversa não existe em hermes_conv) — NÃO deve ser autoaprovado
  const orfaoId = 'run_orfao0000000001';
  DB.raw.prepare('INSERT INTO hermes_runs (run_id, conv_id, created, texto, status, modo) VALUES (?, ?, ?, ?, ?, ?)')
    .run(orfaoId, 'api_conv_inexistente', Date.now(), 'orfao', 'started', 'yolo');
  HERMES.runs.set(orfaoId, {
    run_id: orfaoId,
    session_id: 'api_conv_inexistente',
    status: 'waiting_for_approval',
    execution_generation: 2,
    pending_controls: [{ kind: 'approval', prompt_id: 'apr_orfao', execution_generation: 2, choices: ['once', 'deny'] }],
  });

  // Coloca Run 1 (yolo) e Run 2 (smart) esperando aprovação
  Object.assign(HERMES.runs.get(y.run_id), {
    status: 'waiting_for_approval',
    execution_generation: 4,
    pending_controls: [{ kind: 'approval', prompt_id: 'apr_yolo_1', execution_generation: 4, choices: ['once', 'deny'] }],
  });
  Object.assign(HERMES.runs.get(sm.run_id), {
    status: 'waiting_for_approval',
    execution_generation: 2,
    pending_controls: [{ kind: 'approval', prompt_id: 'apr_smart_2', execution_generation: 2, choices: ['once', 'deny'] }],
  });

  const res = await acompanharEstela(env);
  assert.equal(res.aprovados, 1);

  const aprovs = HERMES.calls.filter(c => c.p.endsWith('/approval'));
  assert.equal(aprovs.length, 1);
  assert.equal(aprovs[0].p, '/v1/runs/' + y.run_id + '/approval');
  assert.deepEqual(aprovs[0].body, { request_id: 'apr_yolo_1', execution_generation: 4, choice: 'once' });
  assert.equal(DB.raw.prepare('SELECT status FROM hermes_runs WHERE run_id = ?').get(y.run_id).status, 'running');
  assert.equal(DB.raw.prepare('SELECT status FROM hermes_runs WHERE run_id = ?').get(sm.run_id).status, 'waiting_for_approval');
});

test('vencimento: YOLO com mais de 2 horas volta ao fluxo normal sem autoaprovar, mantendo aprovação manual', async () => {
  const { env, DB, HERMES, go, novaConv } = await setup();
  const cid = await novaConv();

  const y = await (await go('/api/hermes/conversas/' + cid + '/enviar', {
    method: 'POST',
    body: JSON.stringify({ texto: 'Tarefa longa', modo: 'yolo', confirmarYolo: true }),
  })).json();

  // Envelhece a criação para 2h + 1 min atrás (ainda dentro de JANELA_ABERTA de 12h, mas fora de 2h do YOLO)
  DB.raw.prepare('UPDATE hermes_runs SET created = ? WHERE run_id = ?')
    .run(Date.now() - (2 * 3600e3 + 60e3), y.run_id);

  Object.assign(HERMES.runs.get(y.run_id), {
    status: 'waiting_for_approval',
    execution_generation: 6,
    pending_controls: [{ kind: 'approval', prompt_id: 'apr_vencido', execution_generation: 6, choices: ['once', 'deny'] }],
  });

  const res = await acompanharEstela(env);
  assert.equal(res.aprovados, 0);
  assert.ok(!HERMES.calls.some(c => c.p.endsWith('/approval')));
  assert.equal(DB.raw.prepare('SELECT status FROM hermes_runs WHERE run_id = ?').get(y.run_id).status, 'waiting_for_approval');

  // Dono ainda consegue aprovar manualmente no fluxo normal
  const manual = await go('/api/hermes/execucoes/' + y.run_id + '/aprovacao', {
    method: 'POST',
    body: JSON.stringify({ escolha: 'once', request_id: 'apr_vencido' }),
  });
  assert.equal(manual.status, 200);
});

test('falha fechado: troca de run, conversa divergente, geração inválida, sem fallback antigo, outros kinds e meras mensagens', async () => {
  const { env, HERMES, go, novaConv } = await setup();
  const cid = await novaConv();
  const criarYolo = async txt => (await (await go('/api/hermes/conversas/' + cid + '/enviar', {
    method: 'POST',
    body: JSON.stringify({ texto: txt, modo: 'yolo', confirmarYolo: true }),
  })).json()).run_id;

  const rTroca = await criarYolo('troca de run');
  const rSessao = await criarYolo('sessao errada');
  const rLegado = await criarYolo('sem pending_controls');
  const rOutroKind = await criarYolo('outro kind');
  const rMensagem = await criarYolo('mera mensagem');
  const rGeracao = await criarYolo('geracao divergente');
  const rSemOnce = await criarYolo('sem choice once');

  // 1) Troca de run: Hermes responde outro run_id
  HERMES.runs.set(rTroca, {
    run_id: 'run_outro0000000099',
    session_id: cid,
    status: 'waiting_for_approval',
    execution_generation: 2,
    pending_controls: [{ kind: 'approval', prompt_id: 'p_troca', execution_generation: 2 }],
  });
  // 2) Conversa divergente
  HERMES.runs.set(rSessao, {
    run_id: rSessao,
    session_id: 'api_conv_outra',
    status: 'waiting_for_approval',
    execution_generation: 2,
    pending_controls: [{ kind: 'approval', prompt_id: 'p_sessao', execution_generation: 2 }],
  });
  // 3) Formato antigo sem pending_controls (sem fallback antigo)
  HERMES.runs.set(rLegado, {
    run_id: rLegado,
    session_id: cid,
    status: 'waiting_for_approval',
  });
  // 4) Outros kinds (question / message)
  HERMES.runs.set(rOutroKind, {
    run_id: rOutroKind,
    session_id: cid,
    status: 'waiting_for_approval',
    execution_generation: 3,
    pending_controls: [
      { kind: 'question', prompt_id: 'q_1', execution_generation: 3 },
      { kind: 'message', prompt_id: 'm_1', execution_generation: 3 },
    ],
  });
  // 5) Mera mensagem / status que não é waiting_for_approval
  HERMES.runs.set(rMensagem, {
    run_id: rMensagem,
    session_id: cid,
    status: 'running',
    execution_generation: 2,
    pending_controls: [{ kind: 'approval', prompt_id: 'p_msg', execution_generation: 2 }],
  });
  // 6) Geração divergente entre controle e execução
  HERMES.runs.set(rGeracao, {
    run_id: rGeracao,
    session_id: cid,
    status: 'waiting_for_approval',
    execution_generation: 5,
    pending_controls: [{ kind: 'approval', prompt_id: 'p_ger', execution_generation: 4 }],
  });
  // 7) Choices não inclui once
  HERMES.runs.set(rSemOnce, {
    run_id: rSemOnce,
    session_id: cid,
    status: 'waiting_for_approval',
    execution_generation: 2,
    pending_controls: [{ kind: 'approval', prompt_id: 'p_deny_only', execution_generation: 2, choices: ['deny'] }],
  });

  const nPostRunsAntes = HERMES.calls.filter(c => c.p === '/v1/runs' && c.m === 'POST').length;
  const res = await acompanharEstela(env);

  assert.equal(res.aprovados, 0);
  assert.equal(HERMES.calls.filter(c => c.p.endsWith('/approval')).length, 0);
  // Nunca respondeu a meras mensagens criando novo run
  assert.equal(HERMES.calls.filter(c => c.p === '/v1/runs' && c.m === 'POST').length, nPostRunsAntes);
});

test('recusa e parada pelo cliente: dono pode negar ou parar YOLO, e pedido manual vencido não confunde com novo', async () => {
  const { env, DB, HERMES, go, novaConv } = await setup();
  const cid = await novaConv();

  // Caso A: dono nega manualmente um pedido em run YOLO -> nega no Hermes e revoga YOLO neste run
  const r1 = (await (await go('/api/hermes/conversas/' + cid + '/enviar', {
    method: 'POST',
    body: JSON.stringify({ texto: 'Primeira', modo: 'yolo', confirmarYolo: true }),
  })).json()).run_id;

  Object.assign(HERMES.runs.get(r1), {
    status: 'waiting_for_approval',
    execution_generation: 3,
    pending_controls: [{ kind: 'approval', prompt_id: 'apr_novo', execution_generation: 3, choices: ['once', 'deny'] }],
  });

  // Pedido manual vencido (apr_antigo) NÃO pode aprovar nem negar o pedido novo (apr_novo)
  const nAntes = HERMES.calls.length;
  const stale = await go('/api/hermes/execucoes/' + r1 + '/aprovacao', {
    method: 'POST',
    body: JSON.stringify({ escolha: 'once', request_id: 'apr_antigo' }),
  });
  assert.equal(stale.status, 409);
  assert.ok(!HERMES.calls.slice(nAntes).some(c => c.p.endsWith('/approval')));

  // Agora o dono nega o pedido real apr_novo
  const deny = await go('/api/hermes/execucoes/' + r1 + '/aprovacao', {
    method: 'POST',
    body: JSON.stringify({ escolha: 'deny', request_id: 'apr_novo' }),
  });
  assert.equal(deny.status, 200);
  assert.deepEqual(HERMES.calls.at(-1).body, { request_id: 'apr_novo', execution_generation: 3, choice: 'deny' });
  assert.equal(DB.raw.prepare('SELECT modo FROM hermes_runs WHERE run_id = ?').get(r1).modo, 'smart');

  // Se surgir outro pedido no mesmo run depois da recusa, acompanharEstela NÃO autoaprova
  Object.assign(HERMES.runs.get(r1), {
    status: 'waiting_for_approval',
    execution_generation: 4,
    pending_controls: [{ kind: 'approval', prompt_id: 'apr_depois', execution_generation: 4, choices: ['once', 'deny'] }],
  });
  const nAprovAntes = HERMES.calls.filter(c => c.p.endsWith('/approval')).length;
  const resDepois = await acompanharEstela(env);
  assert.equal(resDepois.aprovados, 0);
  assert.equal(HERMES.calls.filter(c => c.p.endsWith('/approval')).length, nAprovAntes);

  // Caso B: dono para um run YOLO -> /stop no Hermes, fim gravado no D1, cron não consulta nem aprova
  const r2 = (await (await go('/api/hermes/conversas/' + cid + '/enviar', {
    method: 'POST',
    body: JSON.stringify({ texto: 'Segunda', modo: 'yolo', confirmarYolo: true }),
  })).json()).run_id;
  const parar = await go('/api/hermes/execucoes/' + r2 + '/parar', { method: 'POST', body: '{}' });
  assert.equal(parar.status, 200);
  const row2 = DB.raw.prepare('SELECT status, fim FROM hermes_runs WHERE run_id = ?').get(r2);
  assert.equal(row2.status, 'cancelled');
  assert.ok(row2.fim > 0);
});

test('falhas, conclusão (completed + custo + notificações), corrida WHERE fim IS NULL, limite de 10 runs e ocioso sem subrequests', async () => {
  const { env, DB, HERMES, go, novaConv } = await setup();

  // 1) Sem runs abertos: zero chamadas ao Hermes
  const vazio = await acompanharEstela(env);
  assert.equal(vazio.verificados, 0);
  assert.equal(HERMES.calls.length, 0);

  const cid = await novaConv();

  // 2) Run 1 falha com erro de rede, Run 2 recebe 409 no /approval, Run 3 conclui com uso, Run 4 some (404)
  const criar = async (texto, extra = {}) => (await (await go('/api/hermes/conversas/' + cid + '/enviar', {
    method: 'POST',
    body: JSON.stringify({ texto, ...extra }),
  })).json()).run_id;

  const rErro = await criar('vai falhar rede');
  const r409 = await criar('409 no approval', { modo: 'yolo', confirmarYolo: true });
  const rDone = await criar('vai concluir');
  const r404 = await criar('sumiu');

  HERMES.overrides.set(rErro, () => { throw new TypeError('network timeout'); });
  Object.assign(HERMES.runs.get(r409), {
    status: 'waiting_for_approval',
    execution_generation: 2,
    pending_controls: [{ kind: 'approval', prompt_id: 'apr_race', execution_generation: 2, choices: ['once', 'deny'] }],
  });
  HERMES.overrides.set(r409, (m, sub) => {
    if (sub === '/approval' && m === 'POST') {
      return new Response(JSON.stringify({ error: { code: 'approval_not_pending' } }), { status: 409, headers: { 'content-type': 'application/json' } });
    }
    return null;
  });
  Object.assign(HERMES.runs.get(rDone), {
    status: 'completed',
    usage: { input_tokens: 50000, output_tokens: 400, cache_read_tokens: 20000 },
  });
  HERMES.runs.delete(r404);

  const res = await acompanharEstela(env);
  assert.equal(res.erros, 1);
  assert.equal(res.aprovados, 0);
  assert.equal(res.finalizados, 2);
  assert.equal(res.concluidos.length, 1);
  assert.equal(res.concluidos[0].run_id, rDone);
  assert.equal(res.concluidos[0].conv_id, cid);

  // Confere persistência de status, fim e uso (preserva custo)
  const rowDone = DB.raw.prepare('SELECT status, fim, uso FROM hermes_runs WHERE run_id = ?').get(rDone);
  assert.equal(rowDone.status, 'completed');
  assert.ok(rowDone.fim > 0);
  assert.ok(rowDone.uso.includes('50000'));

  const row404 = DB.raw.prepare('SELECT status, fim FROM hermes_runs WHERE run_id = ?').get(r404);
  assert.equal(row404.status, 'expired');
  assert.ok(row404.fim > 0);

  // 3) Proteção WHERE fim IS NULL contra corrida: simulação de fim gravado durante o GET
  const rCorrida = await criar('corrida');
  const fimPrevio = Date.now() - 500;
  HERMES.overrides.set(rCorrida, (m, sub) => {
    if (!sub && m === 'GET') {
      // Outro processo finalizou o run antes do retorno do GET
      DB.raw.prepare('UPDATE hermes_runs SET status = ?, fim = ? WHERE run_id = ?')
        .run('completed', fimPrevio, rCorrida);
      return new Response(JSON.stringify({ run_id: rCorrida, session_id: cid, status: 'running' }), {
        status: 200,
        headers: { 'content-type': 'application/json' },
      });
    }
    return null;
  });
  await acompanharEstela(env);
  const rowCorrida = DB.raw.prepare('SELECT status, fim FROM hermes_runs WHERE run_id = ?').get(rCorrida);
  assert.equal(rowCorrida.status, 'completed');
  assert.equal(rowCorrida.fim, fimPrevio);

  // 4) Limite de 10 runs por execução do cron
  DB.raw.prepare('DELETE FROM hermes_runs').run();
  const agora = Date.now();
  for (let i = 1; i <= 12; i++) {
    const id = 'run_lote00000000' + String(i).padStart(2, '0');
    DB.raw.prepare('INSERT INTO hermes_runs (run_id, conv_id, created, texto, status, modo) VALUES (?, ?, ?, ?, ?, ?)')
      .run(id, cid, agora + i, 't' + i, 'running', 'smart');
    HERMES.runs.set(id, { run_id: id, session_id: cid, status: 'running' });
  }
  const callsAntes = HERMES.calls.length;
  const resLote = await acompanharEstela(env);
  assert.equal(resLote.verificados, 10);
  assert.equal(HERMES.calls.length - callsAntes, 10);

  // execucoesAbertas continua expondo o modo para retomada
  const abertas = await execucoesAbertas(env, cid);
  assert.equal(abertas.length, 12);
  assert.equal(abertas[0].modo, 'smart');
});

test('instrucoes preserva contratos técnicos e identifica Estela em todos os modos', () => {
  for (const modo of ['smart', 'manual', 'yolo']) {
    const txt = instrucoes('api_conv_0001', [], '', modo);
    assert.ok(txt.includes('Estela'));
    assert.ok(txt.includes('minha-vida-app'));
    assert.ok(txt.includes('minha_vida.py'));
    assert.ok(txt.includes('Antes de apagar qualquer coisa'));
    assert.ok(txt.includes('api_conv_0001'));
  }
});

test('migração 0012 adiciona colunas escolha_claim e escolha_ate nulas por padrão em hermes_runs', () => {
  const DB = makeD1();
  DB.raw.prepare('INSERT INTO hermes_runs (run_id, conv_id, created) VALUES (?, ?, ?)')
    .run('run_legado00000002', 'api_conv_0001', Date.now());
  const row = DB.raw.prepare('SELECT modo, escolha_claim, escolha_ate FROM hermes_runs WHERE run_id = ?').get('run_legado00000002');
  assert.equal(row.modo, 'smart');
  assert.equal(row.escolha_claim, null);
  assert.equal(row.escolha_ate, null);
});

test('corrida P1 (promises bloqueadas): negação do dono ganha primeiro, desarma antes do gateway, barra cron e mantém desarmado em falha', async () => {
  const { env, DB, HERMES, go, novaConv } = await setup();
  const cid = await novaConv();

  // Caso 1: negação do dono entra no gateway e fica bloqueada enquanto cron YOLO tenta rodar
  const r1 = (await (await go('/api/hermes/conversas/' + cid + '/enviar', {
    method: 'POST',
    body: JSON.stringify({ texto: 'Ação sensível', modo: 'yolo', confirmarYolo: true }),
  })).json()).run_id;
  Object.assign(HERMES.runs.get(r1), {
    status: 'waiting_for_approval',
    execution_generation: 2,
    pending_controls: [{ kind: 'approval', prompt_id: 'apr_deny_first', execution_generation: 2, choices: ['once', 'deny'] }],
  });

  const donoNoGet = deferred();
  const liberarGet = deferred();
  let getsR1 = 0;
  HERMES.overrides.set(r1, async (m, sub) => {
    if (!sub && m === 'GET' && ++getsR1 === 1) {
      donoNoGet.resolve();
      await liberarGet.promise;
    }
    return null;
  });

  const denyP = go('/api/hermes/execucoes/' + r1 + '/aprovacao', {
    method: 'POST',
    body: JSON.stringify({ escolha: 'deny', request_id: 'apr_deny_first' }),
  });
  await donoNoGet.promise;

  // Antes mesmo de o gateway responder, modo já foi desarmado no mesmo UPDATE que tomou o claim
  const durante = DB.raw.prepare('SELECT modo, escolha_claim, escolha_ate FROM hermes_runs WHERE run_id = ?').get(r1);
  assert.equal(durante.modo, 'smart');
  assert.equal(typeof durante.escolha_claim, 'string');
  assert.ok(durante.escolha_claim.length > 0);
  assert.ok(durante.escolha_ate > Date.now() + 15000, 'expiração de recuperação deve superar timeout do hfetch');

  // Cron YOLO rodando concorrentemente não aprova
  const resCron = await acompanharEstela(env);
  assert.equal(resCron.aprovados, 0);
  assert.equal(HERMES.calls.filter(c => c.p === '/v1/runs/' + r1 + '/approval').length, 0);

  liberarGet.resolve();
  const respDeny = await denyP;
  assert.equal(respDeny.status, 200);
  const aprovR1 = HERMES.calls.filter(c => c.p === '/v1/runs/' + r1 + '/approval');
  assert.equal(aprovR1.length, 1);
  assert.deepEqual(aprovR1[0].body, { request_id: 'apr_deny_first', execution_generation: 2, choice: 'deny' });

  const depois = DB.raw.prepare('SELECT modo, escolha_claim, escolha_ate FROM hermes_runs WHERE run_id = ?').get(r1);
  assert.equal(depois.modo, 'smart');
  assert.equal(depois.escolha_claim, null);
  assert.equal(depois.escolha_ate, null);

  // Caso 2: falha no gateway durante negação do dono libera o claim em finally, mas mantém YOLO desarmado
  const r2 = (await (await go('/api/hermes/conversas/' + cid + '/enviar', {
    method: 'POST',
    body: JSON.stringify({ texto: 'Falha no gateway', modo: 'yolo', confirmarYolo: true }),
  })).json()).run_id;
  Object.assign(HERMES.runs.get(r2), {
    status: 'waiting_for_approval',
    execution_generation: 2,
    pending_controls: [{ kind: 'approval', prompt_id: 'apr_deny_fail', execution_generation: 2, choices: ['once', 'deny'] }],
  });

  let falharPrimeira = true;
  let modoAntesDoErro = null;
  HERMES.overrides.set(r2, (m, sub) => {
    if (!sub && m === 'GET' && falharPrimeira) {
      falharPrimeira = false;
      modoAntesDoErro = DB.raw.prepare('SELECT modo FROM hermes_runs WHERE run_id = ?').get(r2).modo;
      throw new TypeError('gateway timeout');
    }
    return null;
  });

  const respFail = await go('/api/hermes/execucoes/' + r2 + '/aprovacao', {
    method: 'POST',
    body: JSON.stringify({ escolha: 'deny', request_id: 'apr_deny_fail' }),
  });
  assert.equal(respFail.status, 503);
  assert.equal(modoAntesDoErro, 'smart');

  const rowFail = DB.raw.prepare('SELECT modo, escolha_claim, escolha_ate FROM hermes_runs WHERE run_id = ?').get(r2);
  assert.equal(rowFail.modo, 'smart');
  assert.equal(rowFail.escolha_claim, null);
  assert.equal(rowFail.escolha_ate, null);

  // Cron posterior continua sem autoaprovar porque modo permaneceu desarmado
  const resPos = await acompanharEstela(env);
  assert.equal(resPos.aprovados, 0);
  assert.equal(HERMES.calls.filter(c => c.p === '/v1/runs/' + r2 + '/approval').length, 0);
});

test('corrida P1 (promises bloqueadas): aprovação explícita (once) do dono ganha primeiro e impede autoaprovação duplicada do cron', async () => {
  const { env, DB, HERMES, go, novaConv } = await setup();
  const cid = await novaConv();

  const r1 = (await (await go('/api/hermes/conversas/' + cid + '/enviar', {
    method: 'POST',
    body: JSON.stringify({ texto: 'Aprovar manual no yolo', modo: 'yolo', confirmarYolo: true }),
  })).json()).run_id;
  Object.assign(HERMES.runs.get(r1), {
    status: 'waiting_for_approval',
    execution_generation: 2,
    pending_controls: [{ kind: 'approval', prompt_id: 'apr_once_first', execution_generation: 2, choices: ['once', 'deny'] }],
  });

  const donoNoApproval = deferred();
  const liberarApproval = deferred();
  HERMES.overrides.set(r1, async (m, sub) => {
    if (sub === '/approval' && m === 'POST') {
      donoNoApproval.resolve();
      await liberarApproval.promise;
    }
    return null;
  });

  const onceP = go('/api/hermes/execucoes/' + r1 + '/aprovacao', {
    method: 'POST',
    body: JSON.stringify({ escolha: 'once', request_id: 'apr_once_first' }),
  });
  await donoNoApproval.promise;

  // Cron vê waiting_for_approval no GET, mas falha ao tomar o claim enquanto o dono está em curso
  const resCron = await acompanharEstela(env);
  assert.equal(resCron.aprovados, 0);
  assert.equal(HERMES.calls.filter(c => c.p === '/v1/runs/' + r1 + '/approval').length, 1);

  liberarApproval.resolve();
  const respOnce = await onceP;
  assert.equal(respOnce.status, 200);

  const row = DB.raw.prepare('SELECT modo, escolha_claim, escolha_ate FROM hermes_runs WHERE run_id = ?').get(r1);
  assert.equal(row.modo, 'yolo');
  assert.equal(row.escolha_claim, null);
  assert.equal(row.escolha_ate, null);
});

test('corrida P1 (promises bloqueadas): cron YOLO ganha primeiro -> dono recebe 409 honesto e negação desarma próximos pedidos', async () => {
  const { env, DB, HERMES, go, novaConv } = await setup();
  const cid = await novaConv();

  const r1 = (await (await go('/api/hermes/conversas/' + cid + '/enviar', {
    method: 'POST',
    body: JSON.stringify({ texto: 'Cron primeiro', modo: 'yolo', confirmarYolo: true }),
  })).json()).run_id;
  Object.assign(HERMES.runs.get(r1), {
    status: 'waiting_for_approval',
    execution_generation: 3,
    pending_controls: [{ kind: 'approval', prompt_id: 'apr_cron_1', execution_generation: 3, choices: ['once', 'deny'] }],
  });

  const cronNoApproval = deferred();
  const liberarCron = deferred();
  HERMES.overrides.set(r1, async (m, sub) => {
    if (sub === '/approval' && m === 'POST') {
      cronNoApproval.resolve();
      await liberarCron.promise;
    }
    return null;
  });

  const cronP = acompanharEstela(env);
  await cronNoApproval.promise;

  const claimCron = DB.raw.prepare('SELECT modo, escolha_claim, escolha_ate FROM hermes_runs WHERE run_id = ?').get(r1);
  assert.equal(claimCron.modo, 'yolo');
  assert.ok(claimCron.escolha_claim);
  assert.ok(claimCron.escolha_ate > Date.now() + 15000);

  const callsAntes = HERMES.calls.length;

  // Aprovação explícita concorrente recebe 409 honesto sem chamar gateway e sem desarmar modo
  const rOnce = await go('/api/hermes/execucoes/' + r1 + '/aprovacao', {
    method: 'POST',
    body: JSON.stringify({ escolha: 'once', request_id: 'apr_cron_1' }),
  });
  assert.equal(rOnce.status, 409);
  assert.equal(HERMES.calls.length, callsAntes);
  assert.equal(DB.raw.prepare('SELECT modo FROM hermes_runs WHERE run_id = ?').get(r1).modo, 'yolo');

  // Negação concorrente recebe 409 honesto (não garante desfazer pedido já em curso), desarma próximos pedidos e preserva o claim do cron
  const rDeny = await go('/api/hermes/execucoes/' + r1 + '/aprovacao', {
    method: 'POST',
    body: JSON.stringify({ escolha: 'deny', request_id: 'apr_cron_1' }),
  });
  assert.equal(rDeny.status, 409);
  const errDeny = await rDeny.json();
  assert.equal(errDeny.error.code, 'approval_in_progress');
  assert.match(errDeny.error.message, /desativado/i);
  assert.match(errDeny.error.message, /não é possível/i);
  assert.equal(HERMES.calls.length, callsAntes);

  const posDeny = DB.raw.prepare('SELECT modo, escolha_claim FROM hermes_runs WHERE run_id = ?').get(r1);
  assert.equal(posDeny.modo, 'smart');
  assert.equal(posDeny.escolha_claim, claimCron.escolha_claim);

  liberarCron.resolve();
  const resCron = await cronP;
  assert.equal(resCron.aprovados, 1);

  const finalRow = DB.raw.prepare('SELECT modo, escolha_claim, escolha_ate FROM hermes_runs WHERE run_id = ?').get(r1);
  assert.equal(finalRow.modo, 'smart');
  assert.equal(finalRow.escolha_claim, null);
  assert.equal(finalRow.escolha_ate, null);

  // Próximo pedido na mesma execução NÃO é mais autoaprovado
  Object.assign(HERMES.runs.get(r1), {
    status: 'waiting_for_approval',
    execution_generation: 4,
    pending_controls: [{ kind: 'approval', prompt_id: 'apr_cron_2', execution_generation: 4, choices: ['once', 'deny'] }],
  });
  HERMES.overrides.delete(r1);
  const resProximo = await acompanharEstela(env);
  assert.equal(resProximo.aprovados, 0);
  assert.equal(HERMES.calls.filter(c => c.p === '/v1/runs/' + r1 + '/approval').length, 1);
});

test('claim duplicado (crons concorrentes), falha libera em finally, e expiração + liberação só com mesma chave', async () => {
  const { env, DB, HERMES, go, novaConv } = await setup();
  const cid = await novaConv();

  // 1) Dois crons YOLO concorrentes no mesmo run: só um adquire claim e envia /approval
  const rDup = (await (await go('/api/hermes/conversas/' + cid + '/enviar', {
    method: 'POST',
    body: JSON.stringify({ texto: 'Dup cron', modo: 'yolo', confirmarYolo: true }),
  })).json()).run_id;
  Object.assign(HERMES.runs.get(rDup), {
    status: 'waiting_for_approval',
    execution_generation: 2,
    pending_controls: [{ kind: 'approval', prompt_id: 'apr_dup', execution_generation: 2, choices: ['once', 'deny'] }],
  });

  const entrouDup = deferred();
  const liberarDup = deferred();
  HERMES.overrides.set(rDup, async (m, sub) => {
    if (sub === '/approval' && m === 'POST') {
      entrouDup.resolve();
      await liberarDup.promise;
    }
    return null;
  });

  const cronA = acompanharEstela(env);
  await entrouDup.promise;
  const cronB = await acompanharEstela(env);
  assert.equal(cronB.aprovados, 0);

  liberarDup.resolve();
  const resA = await cronA;
  assert.equal(resA.aprovados, 1);
  assert.equal(HERMES.calls.filter(c => c.p === '/v1/runs/' + rDup + '/approval').length, 1);
  assert.equal(DB.raw.prepare('SELECT escolha_claim FROM hermes_runs WHERE run_id = ?').get(rDup).escolha_claim, null);
  DB.raw.prepare('UPDATE hermes_runs SET fim = ? WHERE run_id = ?').run(Date.now(), rDup);

  // 2) Falha de rede no /approval do cron libera o claim em finally
  const rFail = (await (await go('/api/hermes/conversas/' + cid + '/enviar', {
    method: 'POST',
    body: JSON.stringify({ texto: 'Falha cron', modo: 'yolo', confirmarYolo: true }),
  })).json()).run_id;
  Object.assign(HERMES.runs.get(rFail), {
    status: 'waiting_for_approval',
    execution_generation: 2,
    pending_controls: [{ kind: 'approval', prompt_id: 'apr_fail', execution_generation: 2, choices: ['once', 'deny'] }],
  });
  HERMES.overrides.set(rFail, (m, sub) => {
    if (sub === '/approval' && m === 'POST') throw new TypeError('connection reset');
    return null;
  });
  const resFail = await acompanharEstela(env);
  assert.equal(resFail.aprovados, 0);
  assert.equal(resFail.erros, 1);
  const rowFail = DB.raw.prepare('SELECT escolha_claim, escolha_ate FROM hermes_runs WHERE run_id = ?').get(rFail);
  assert.equal(rowFail.escolha_claim, null);
  assert.equal(rowFail.escolha_ate, null);
  DB.raw.prepare('UPDATE hermes_runs SET fim = ? WHERE run_id = ?').run(Date.now(), rFail);

  // 3) Expiração de claim abandonado + finally do antigo detentor só libera se mesma chave
  const rExp = (await (await go('/api/hermes/conversas/' + cid + '/enviar', {
    method: 'POST',
    body: JSON.stringify({ texto: 'Expiração', modo: 'yolo', confirmarYolo: true }),
  })).json()).run_id;
  Object.assign(HERMES.runs.get(rExp), {
    status: 'waiting_for_approval',
    execution_generation: 2,
    pending_controls: [{ kind: 'approval', prompt_id: 'apr_exp', execution_generation: 2, choices: ['once', 'deny'] }],
  });

  const cronPausado = deferred();
  const liberarCron1 = deferred();
  const donoPausado = deferred();
  const liberarDono = deferred();
  let getN = 0;
  HERMES.overrides.set(rExp, async (m, sub) => {
    if (!sub && m === 'GET') {
      getN++;
      if (getN === 2) { // GET pós-claim do cron 1
        cronPausado.resolve();
        await liberarCron1.promise;
      } else if (getN === 3) { // GET do dono após assumir claim expirado
        donoPausado.resolve();
        await liberarDono.promise;
      }
    }
    return null;
  });

  const cron1P = acompanharEstela(env);
  await cronPausado.promise;
  const chave1 = DB.raw.prepare('SELECT escolha_claim FROM hermes_runs WHERE run_id = ?').get(rExp).escolha_claim;
  assert.ok(chave1);

  // Simula expiração do claim do cron 1
  DB.raw.prepare('UPDATE hermes_runs SET escolha_ate = ? WHERE run_id = ?').run(Date.now() - 1000, rExp);

  // Dono recupera o claim com uma nova chave única
  const donoP = go('/api/hermes/execucoes/' + rExp + '/aprovacao', {
    method: 'POST',
    body: JSON.stringify({ escolha: 'once', request_id: 'apr_exp' }),
  });
  await donoPausado.promise;
  const chave2 = DB.raw.prepare('SELECT escolha_claim FROM hermes_runs WHERE run_id = ?').get(rExp).escolha_claim;
  assert.ok(chave2 && chave2 !== chave1);

  // Cron 1 acorda: vê que perdeu o claim, não envia /approval e seu finally NÃO apaga chave2
  liberarCron1.resolve();
  const resCron1 = await cron1P;
  assert.equal(resCron1.aprovados, 0);
  assert.equal(HERMES.calls.filter(c => c.p === '/v1/runs/' + rExp + '/approval').length, 0);
  assert.equal(DB.raw.prepare('SELECT escolha_claim FROM hermes_runs WHERE run_id = ?').get(rExp).escolha_claim, chave2);

  // Dono conclui com sucesso e libera chave2
  liberarDono.resolve();
  assert.equal((await donoP).status, 200);
  assert.equal(HERMES.calls.filter(c => c.p === '/v1/runs/' + rExp + '/approval').length, 1);
  const fimExp = DB.raw.prepare('SELECT escolha_claim, escolha_ate FROM hermes_runs WHERE run_id = ?').get(rExp);
  assert.equal(fimExp.escolha_claim, null);
  assert.equal(fimExp.escolha_ate, null);
});

test('automático exige s.session_id===r.conv_id e s.run_id===r.run_id e falha fechado em troca de sessão, perda de pending_controls ou conversa removida pós-claim', async () => {
  const { env, DB, HERMES, go, novaConv } = await setup();
  const cid = await novaConv();
  const j = o => new Response(JSON.stringify(o), { status: 200, headers: { 'content-type': 'application/json' } });
  const criarYolo = async txt => (await (await go('/api/hermes/conversas/' + cid + '/enviar', {
    method: 'POST',
    body: JSON.stringify({ texto: txt, modo: 'yolo', confirmarYolo: true }),
  })).json()).run_id;

  // 1) s.session_id ausente (undefined) no automático -> falha fechado
  const rSemSess = await criarYolo('sem session_id');
  HERMES.runs.set(rSemSess, {
    run_id: rSemSess,
    status: 'waiting_for_approval',
    execution_generation: 2,
    pending_controls: [{ kind: 'approval', prompt_id: 'apr_ss', execution_generation: 2, choices: ['once', 'deny'] }],
  });
  let res = await acompanharEstela(env);
  assert.equal(res.aprovados, 0);
  assert.equal(HERMES.calls.filter(c => c.p === '/v1/runs/' + rSemSess + '/approval').length, 0);
  DB.raw.prepare('UPDATE hermes_runs SET fim = ? WHERE run_id = ?').run(Date.now(), rSemSess);

  // 2) Troca de sessão entre o 1º GET e a reconferência pós-claim -> falha fechado e libera claim
  const rTroca = await criarYolo('troca pós-claim');
  Object.assign(HERMES.runs.get(rTroca), {
    status: 'waiting_for_approval',
    execution_generation: 2,
    pending_controls: [{ kind: 'approval', prompt_id: 'apr_troca', execution_generation: 2, choices: ['once', 'deny'] }],
  });
  let getsTroca = 0;
  HERMES.overrides.set(rTroca, (m, sub) => {
    if (!sub && m === 'GET' && ++getsTroca === 2) {
      return j({
        run_id: rTroca,
        session_id: 'api_conv_intrusa',
        status: 'waiting_for_approval',
        execution_generation: 2,
        pending_controls: [{ kind: 'approval', prompt_id: 'apr_troca', execution_generation: 2, choices: ['once', 'deny'] }],
      });
    }
    return null;
  });
  res = await acompanharEstela(env);
  assert.equal(res.aprovados, 0);
  assert.equal(res.erros, 1);
  assert.equal(HERMES.calls.filter(c => c.p === '/v1/runs/' + rTroca + '/approval').length, 0);
  assert.equal(DB.raw.prepare('SELECT escolha_claim FROM hermes_runs WHERE run_id = ?').get(rTroca).escolha_claim, null);
  DB.raw.prepare('UPDATE hermes_runs SET fim = ? WHERE run_id = ?').run(Date.now(), rTroca);

  // 3) pending_controls desaparece na reconferência pós-claim -> não aprova e libera claim
  const rSumiu = await criarYolo('pending sumiu');
  Object.assign(HERMES.runs.get(rSumiu), {
    status: 'waiting_for_approval',
    execution_generation: 2,
    pending_controls: [{ kind: 'approval', prompt_id: 'apr_sumiu', execution_generation: 2, choices: ['once', 'deny'] }],
  });
  let getsSumiu = 0;
  HERMES.overrides.set(rSumiu, (m, sub) => {
    if (!sub && m === 'GET' && ++getsSumiu === 2) {
      return j({ run_id: rSumiu, session_id: cid, status: 'running', execution_generation: 2, pending_controls: [] });
    }
    return null;
  });
  res = await acompanharEstela(env);
  assert.equal(res.aprovados, 0);
  assert.equal(HERMES.calls.filter(c => c.p === '/v1/runs/' + rSumiu + '/approval').length, 0);
  assert.equal(DB.raw.prepare('SELECT status, escolha_claim FROM hermes_runs WHERE run_id = ?').get(rSumiu).status, 'running');
  assert.equal(DB.raw.prepare('SELECT escolha_claim FROM hermes_runs WHERE run_id = ?').get(rSumiu).escolha_claim, null);
  DB.raw.prepare('UPDATE hermes_runs SET fim = ? WHERE run_id = ?').run(Date.now(), rSumiu);

  // 4) Vínculo com a conversa removido após o claim e antes do POST /approval -> falha fechado
  const cidTemp = await novaConv();
  const rSemConv = (await (await go('/api/hermes/conversas/' + cidTemp + '/enviar', {
    method: 'POST',
    body: JSON.stringify({ texto: 'conv removida', modo: 'yolo', confirmarYolo: true }),
  })).json()).run_id;
  Object.assign(HERMES.runs.get(rSemConv), {
    status: 'waiting_for_approval',
    execution_generation: 2,
    pending_controls: [{ kind: 'approval', prompt_id: 'apr_conv', execution_generation: 2, choices: ['once', 'deny'] }],
  });
  let getsConv = 0;
  HERMES.overrides.set(rSemConv, (m, sub) => {
    if (!sub && m === 'GET' && ++getsConv === 2) {
      DB.raw.prepare('DELETE FROM hermes_conv WHERE id = ?').run(cidTemp);
    }
    return null;
  });
  res = await acompanharEstela(env);
  assert.equal(res.aprovados, 0);
  assert.equal(HERMES.calls.filter(c => c.p === '/v1/runs/' + rSemConv + '/approval').length, 0);
  assert.equal(DB.raw.prepare('SELECT escolha_claim FROM hermes_runs WHERE run_id = ?').get(rSemConv).escolha_claim, null);
});

test('parar desarma YOLO antes de enviar /stop, mantém desarmado se /stop falhar e continua enviando /stop com claim ativo', async () => {
  const { env, DB, HERMES, go, novaConv } = await setup();
  const cid = await novaConv();

  // Caso 1: /stop falha com erro de rede, mas YOLO já foi desarmado antes e permanece smart
  const r1 = (await (await go('/api/hermes/conversas/' + cid + '/enviar', {
    method: 'POST',
    body: JSON.stringify({ texto: 'Parar com falha', modo: 'yolo', confirmarYolo: true }),
  })).json()).run_id;
  let modoNoStop = null;
  HERMES.overrides.set(r1, (m, sub) => {
    if (sub === '/stop' && m === 'POST') {
      modoNoStop = DB.raw.prepare('SELECT modo FROM hermes_runs WHERE run_id = ?').get(r1).modo;
      throw new TypeError('gateway offline');
    }
    return null;
  });

  const p1 = await go('/api/hermes/execucoes/' + r1 + '/parar', { method: 'POST', body: '{}' });
  assert.equal(p1.status, 503);
  assert.equal(modoNoStop, 'smart');
  assert.equal(DB.raw.prepare('SELECT modo, fim FROM hermes_runs WHERE run_id = ?').get(r1).modo, 'smart');

  Object.assign(HERMES.runs.get(r1), {
    status: 'waiting_for_approval',
    execution_generation: 2,
    pending_controls: [{ kind: 'approval', prompt_id: 'apr_pos_parar', execution_generation: 2, choices: ['once', 'deny'] }],
  });
  const resCron = await acompanharEstela(env);
  assert.equal(resCron.aprovados, 0);
  assert.equal(HERMES.calls.filter(c => c.p === '/v1/runs/' + r1 + '/approval').length, 0);

  // Caso 2: mesmo com claim ativo do cron, /parar desarma e continua enviando /stop
  const r2 = (await (await go('/api/hermes/conversas/' + cid + '/enviar', {
    method: 'POST',
    body: JSON.stringify({ texto: 'Parar com claim', modo: 'yolo', confirmarYolo: true }),
  })).json()).run_id;
  DB.raw.prepare("UPDATE hermes_runs SET escolha_claim = 'cron:em-curso', escolha_ate = ? WHERE run_id = ?")
    .run(Date.now() + 30000, r2);

  const p2 = await go('/api/hermes/execucoes/' + r2 + '/parar', { method: 'POST', body: '{}' });
  assert.equal(p2.status, 200);
  assert.ok(HERMES.calls.some(c => c.p === '/v1/runs/' + r2 + '/stop' && c.m === 'POST'));
  const row2 = DB.raw.prepare('SELECT modo, status, fim FROM hermes_runs WHERE run_id = ?').get(r2);
  assert.equal(row2.modo, 'smart');
  assert.equal(row2.status, 'cancelled');
  assert.ok(row2.fim > 0);
});

test('execucoesAbertas devolve modo smart quando YOLO está expirado e yolo quando vigente', async () => {
  const { env, DB, go, novaConv } = await setup();
  const cid = await novaConv();

  const rVigente = (await (await go('/api/hermes/conversas/' + cid + '/enviar', {
    method: 'POST',
    body: JSON.stringify({ texto: 'Recente', modo: 'yolo', confirmarYolo: true }),
  })).json()).run_id;
  const rExpirado = (await (await go('/api/hermes/conversas/' + cid + '/enviar', {
    method: 'POST',
    body: JSON.stringify({ texto: 'Expirado', modo: 'yolo', confirmarYolo: true }),
  })).json()).run_id;

  DB.raw.prepare('UPDATE hermes_runs SET created = ? WHERE run_id = ?')
    .run(Date.now() - (2 * 3600e3 + 60e3), rExpirado);

  const abertas = await execucoesAbertas(env, cid);
  assert.equal(abertas.find(x => x.run_id === rVigente).modo, 'yolo');
  assert.equal(abertas.find(x => x.run_id === rExpirado).modo, 'smart');

  const httpEx = (await (await go('/api/hermes/conversas/' + cid + '/execucoes')).json()).execucoes;
  assert.equal(httpEx.find(x => x.run_id === rVigente).modo, 'yolo');
  assert.equal(httpEx.find(x => x.run_id === rExpirado).modo, 'smart');
});
