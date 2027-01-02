// Testes dos arquivos das conversas com o Hermes (src/arquivos.js) com D1, KV e Hermes falsos. Roda com: npm test
import { test } from 'node:test';
import assert from 'node:assert/strict';
import worker from '../../src/worker.js';
import { limparNome, tipoDe } from '../../src/arquivos.js';
import { instrucoes } from '../../src/hermes.js';

function fakeDb() {
  const t = { sessions: new Map(), conv: new Map(), runs: new Map(), arq: new Map() };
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
          if (s.startsWith('SELECT id FROM hermes_conv WHERE id')) return t.conv.get(a[0]) || null;
          if (s.startsWith('SELECT COUNT(*) AS n FROM hermes_runs')) return { n: 0 };
          if (s.startsWith('SELECT COUNT(*) AS n FROM hermes_arq')) return { n: [...t.arq.values()].filter(r => r.criado > a[0]).length };
          if (s.startsWith('SELECT COALESCE(SUM(tamanho)')) return { t: [...t.arq.values()].reduce((x, r) => x + r.tamanho, 0) };
          if (s.startsWith('SELECT id, conv_id, origem, nome, tipo, tamanho, criado FROM hermes_arq WHERE id')) return t.arq.get(a[0]) || null;
          return null;
        },
        async all() {
          if (s.includes('FROM hermes_arq WHERE conv_id = ?')) return { results: [...t.arq.values()].filter(r => r.conv_id === a[0]) };
          if (s.includes('FROM hermes_arq WHERE conv_id NOT IN')) return { results: [...t.arq.values()].filter(r => !t.conv.has(r.conv_id)) };
          return { results: [] };
        },
        async run() {
          if (s.startsWith('INSERT INTO hermes_conv')) t.conv.set(a[0], { id: a[0], title: a[1], created: a[2], updated: a[3] });
          else if (s.startsWith('UPDATE hermes_conv SET title = ?, updated = ?')) Object.assign(t.conv.get(a[2]), { title: a[0], updated: a[1] });
          else if (s.startsWith('UPDATE hermes_conv SET updated')) t.conv.get(a[1]).updated = a[0];
          else if (s.startsWith('INSERT INTO hermes_runs')) t.runs.set(a[0], { run_id: a[0], conv_id: a[1], created: a[2], texto: a[3] });
          else if (s.startsWith('DELETE FROM hermes_conv WHERE id = ?')) t.conv.delete(a[0]);
          else if (s.startsWith('INSERT INTO hermes_arq')) t.arq.set(a[0], { id: a[0], conv_id: a[1], origem: a[2], nome: a[3], tipo: a[4], tamanho: a[5], criado: a[6] });
          else if (s.startsWith('DELETE FROM hermes_arq WHERE id = ?')) t.arq.delete(a[0]);
          else if (s.startsWith('UPDATE hermes_arq SET transcricao')) t.arq.get(a[1]).transcricao = a[0];
          else if (s.startsWith('UPDATE hermes_conv SET title = ? WHERE id = ? AND title')) { const cv = t.conv.get(a[1]); if (cv && cv.title === 'Mensagem de voz') cv.title = a[0]; }
          return { meta: { changes: 1 } };
        },
      };
    },
  };
}

function fakeKv() {
  const m = new Map();
  return {
    m,
    async put(k, v) { m.set(k, new Uint8Array(v)); },
    async get(k, type) { const v = m.get(k); if (!v) return null; return type === 'stream' ? new Blob([v]).stream() : v; },
    async delete(k) { m.delete(k); },
  };
}

function fakeHermes() {
  const calls = [];
  return {
    calls,
    async fetch(u, init = {}) {
      const p = new URL(u).pathname, m = init.method || 'GET';
      calls.push({ p, m, body: init.body ? JSON.parse(init.body) : null });
      const j = (o, s = 200) => new Response(JSON.stringify(o), { status: s, headers: { 'content-type': 'application/json' } });
      if (p === '/api/sessions' && m === 'POST') return j({ session: { id: 'api_123_abcdef' } }, 201);
      if (p === '/v1/runs' && m === 'POST') return j({ run_id: 'run_0123456789abcdef', status: 'started' }, 202);
      if (p.endsWith('/messages')) return j({ data: [{ id: 1, role: 'assistant', content: 'Segue: [[arquivo:arq_aaaaaaaaaaaaaaaaaaaa]]' }] });
      if (m === 'DELETE') return j({ ok: true });
      return j({}, 404);
    },
  };
}

const ORIGIN = 'https://app.test';
const TOKEN = 'token-do-agente-bem-comprido';
async function setup() {
  const DB = fakeDb(), ARQUIVOS = fakeKv(), HERMES = fakeHermes();
  const h = new Uint8Array(await crypto.subtle.digest('SHA-256', new TextEncoder().encode('sessao-de-teste')));
  DB.t.sessions.set([...h].map(b => b.toString(16).padStart(2, '0')).join(''), { expires: Date.now() + 864e5 });
  const env = { DB, ARQUIVOS, HERMES, HERMES_KEY: 'k', AGENT_TOKEN: TOKEN };
  const go = (path, init = {}) => {
    const hh = new Headers(init.headers || {});
    hh.set('cookie', 'mv_s=sessao-de-teste');
    if (init.method && init.method !== 'GET') hh.set('origin', ORIGIN);
    return worker.fetch(new Request(ORIGIN + path, { ...init, headers: hh }), env, { waitUntil() { } });
  };
  const agente = (path, init = {}) => {
    const hh = new Headers(init.headers || {});
    hh.set('authorization', 'Bearer ' + TOKEN);
    return worker.fetch(new Request(ORIGIN + path, { ...init, headers: hh }), env, { waitUntil() { } });
  };
  const c = await (await go('/api/hermes/conversas', { method: 'POST', body: '{}' })).json();
  return { env, DB, ARQUIVOS, HERMES, go, agente, conv: c.id };
}

const sobe = (go, conv, nome, conteudo, tipo = 'application/octet-stream') =>
  go(`/api/hermes/conversas/${conv}/arquivos`, { method: 'POST', headers: { 'content-type': tipo, 'x-nome': encodeURIComponent(nome) }, body: conteudo });

test('nome e tipo do arquivo são limpos', () => {
  assert.equal(limparNome('../../etc/passwd'), 'etc passwd');
  assert.equal(limparNome('  relatório final.md '), 'relatório final.md');
  assert.equal(limparNome(''), 'arquivo');
  assert.ok(limparNome('a'.repeat(300) + '.pdf').endsWith('.pdf'));
  assert.equal(tipoDe('foto.JPG', 'text/html'), 'image/jpeg');
  assert.equal(tipoDe('semext', 'image/png'), 'image/png');
  assert.equal(tipoDe('x.exe', 'application/x-msdownload'), 'application/octet-stream');
});

test('dono anexa foto, manda mensagem e o Hermes recebe marcador e instruções', async () => {
  const { go, HERMES, conv, agente } = await setup();
  const r = await sobe(go, conv, 'Foto da conta.jpg', new Uint8Array([0xff, 0xd8, 0xff, 1, 2, 3]), 'image/jpeg');
  assert.equal(r.status, 201);
  const a = await r.json();
  assert.match(a.id, /^arq_[a-z0-9]{20}$/);
  assert.equal(a.tipo, 'image/jpeg');
  assert.equal(a.origem, 'dono');
  const e = await go(`/api/hermes/conversas/${conv}/enviar`, { method: 'POST', body: JSON.stringify({ texto: 'Lança essa conta', anexos: [a.id] }) });
  assert.equal(e.status, 202);
  const run = HERMES.calls.find(x => x.p === '/v1/runs').body;
  assert.equal(run.input, `Lança essa conta\n\n[[arquivo:${a.id}]]`);
  assert.ok(run.instructions.includes(a.id) && run.instructions.includes('Foto da conta.jpg') && run.instructions.includes(conv));
  // o computador baixa o anexo com o token
  const d = await agente('/api/agente/arquivos/' + a.id);
  assert.equal(d.status, 200);
  assert.equal(decodeURIComponent(d.headers.get('x-nome')), 'Foto da conta.jpg');
  assert.deepEqual([...new Uint8Array(await d.arrayBuffer())], [0xff, 0xd8, 0xff, 1, 2, 3]);
});

test('espaço: recusa no total de 900 MB ou com menos de 50 GB livres no disco, com a mesma mensagem, e volta a aceitar', async () => {
  const { env, go, agente, conv, DB, ARQUIVOS } = await setup(), MB = 1024 ** 2, GB = 1024 ** 3, n = () => ARQUIVOS.m.size, tenta = async () => { const r = await sobe(go, conv, 'a.txt', 'x'.repeat(100)), j = await r.json(); return [r.status, j.error?.code, j.error?.message]; };
  const cheio = [507, 'sem_espaco', 'O espaço dos arquivos está cheio. Apague arquivos ou conversas antigas.'];
  DB.t.arq.set('velho', { id: 'velho', conv_id: conv, tamanho: 900 * MB - 100, criado: 1 }); assert.equal((await tenta())[0], 201, 'até o último byte cabe'); const era = n(); assert.deepEqual(await tenta(), cheio); assert.equal(n(), era, 'nada foi gravado');
  DB.t.arq.delete('velho'); assert.equal((await tenta())[0], 201); env.discoLivre = async () => 50 * GB - 1; assert.deepEqual(await tenta(), cheio); assert.equal((await agente(`/api/agente/arquivos?conversa=${conv}&nome=r.md`, { method: 'POST', body: 'x' })).status, 507, 'o da Rami também');
  env.discoLivre = async () => 50 * GB; assert.equal((await tenta())[0], 201); env.discoLivre = async () => undefined; assert.equal((await tenta())[0], 201, 'sem saber quanto há, não barra');
});

test('mensagem só com anexo vale; anexo de outra conversa ou do Hermes não', async () => {
  const { go, agente, conv, DB } = await setup();
  const a = await (await sobe(go, conv, 'nota.md', '# oi')).json();
  const e = await go(`/api/hermes/conversas/${conv}/enviar`, { method: 'POST', body: JSON.stringify({ anexos: [a.id] }) });
  assert.equal(e.status, 202);
  assert.equal(DB.t.conv.get(conv).title, 'nota.md');
  const h = await (await agente(`/api/agente/arquivos?conversa=${conv}&nome=r.md`, { method: 'POST', body: 'x' })).json();
  const e2 = await go(`/api/hermes/conversas/${conv}/enviar`, { method: 'POST', body: JSON.stringify({ texto: 'oi', anexos: [h.id] }) });
  assert.equal(e2.status, 400);
  const e3 = await go(`/api/hermes/conversas/${conv}/enviar`, { method: 'POST', body: JSON.stringify({ texto: 'oi', anexos: ['arq_bbbbbbbbbbbbbbbbbbbb'] }) });
  assert.equal(e3.status, 404);
});

test('Hermes manda arquivo: vira marcador e aparece no histórico', async () => {
  const { go, agente, conv } = await setup();
  const r = await agente(`/api/agente/arquivos?conversa=${conv}&nome=${encodeURIComponent('Relatório.md')}`, { method: 'POST', headers: { 'content-type': 'text/markdown' }, body: '# Relatório\n\n- item' });
  assert.equal(r.status, 201);
  const a = await r.json();
  assert.equal(a.marcador, `[[arquivo:${a.id}]]`);
  assert.equal(a.origem, 'hermes');
  const h = await (await go(`/api/hermes/conversas/${conv}/mensagens`)).json();
  assert.equal(h.arquivos.length, 1);
  assert.equal(h.arquivos[0].nome, 'Relatório.md');
  const lst = await (await go(`/api/hermes/conversas/${conv}/arquivos`)).json();
  assert.equal(lst.arquivos[0].id, a.id);
});

test('conteúdo é servido sem poder rodar como página do app', async () => {
  const { go, conv } = await setup();
  const html = await (await sobe(go, conv, 'x.html', '<script>alert(1)</script>', 'text/html')).json();
  let r = await go('/api/hermes/arquivos/' + html.id);
  assert.equal(r.headers.get('content-type'), 'text/plain; charset=utf-8');
  assert.match(r.headers.get('content-security-policy'), /sandbox/);
  assert.equal(r.headers.get('x-content-type-options'), 'nosniff');
  const svg = await (await sobe(go, conv, 'x.svg', '<svg onload="alert(1)"/>')).json();
  r = await go('/api/hermes/arquivos/' + svg.id);
  assert.match(r.headers.get('content-security-policy'), /sandbox/);
  const bin = await (await sobe(go, conv, 'x.exe', 'MZ')).json();
  r = await go('/api/hermes/arquivos/' + bin.id);
  assert.equal(r.headers.get('content-type'), 'application/octet-stream');
  assert.match(r.headers.get('content-disposition'), /^attachment/);
  const img = await (await sobe(go, conv, 'ç ã.png', 'PNG')).json();
  r = await go('/api/hermes/arquivos/' + img.id);
  assert.equal(r.headers.get('content-type'), 'image/png');
  assert.match(r.headers.get('content-disposition'), /^inline; filename\*=UTF-8''%C3%A7%20%C3%A3\.png$/);
  r = await go('/api/hermes/arquivos/' + img.id + '?baixar=1');
  assert.match(r.headers.get('content-disposition'), /^attachment/);
});

test('sem sessão ou sem token, nada de arquivos', async () => {
  const { env, go, conv } = await setup();
  const a = await (await sobe(go, conv, 'a.txt', 'segredo')).json();
  let r = await worker.fetch(new Request(ORIGIN + '/api/hermes/arquivos/' + a.id), env, {});
  assert.equal(r.status, 401);
  r = await worker.fetch(new Request(ORIGIN + '/api/agente/arquivos/' + a.id, { headers: { authorization: 'Bearer errado' } }), env, {});
  assert.equal(r.status, 401);
  r = await worker.fetch(new Request(ORIGIN + `/api/hermes/conversas/${conv}/arquivos`, { method: 'POST', headers: { origin: 'https://mal.example', cookie: 'mv_s=sessao-de-teste' }, body: 'x' }), env, {});
  assert.equal(r.status, 403);
});

test('limites: arquivo vazio, grande demais, id inválido', async () => {
  const { go, conv } = await setup();
  assert.equal((await sobe(go, conv, 'v.txt', '')).status, 400);
  assert.equal((await sobe(go, conv, 'g.bin', new Uint8Array(20 * 1024 * 1024 + 1))).status, 413);
  assert.equal((await go('/api/hermes/arquivos/../../x')).status, 404);
  assert.equal((await go('/api/hermes/arquivos/arq_X')).status, 400);
});

test('apagar arquivo e apagar conversa limpam o KV', async () => {
  const { go, conv, ARQUIVOS, DB } = await setup();
  const a = await (await sobe(go, conv, 'a.txt', '1')).json();
  const b = await (await sobe(go, conv, 'b.txt', '2')).json();
  assert.equal((await go('/api/hermes/arquivos/' + a.id, { method: 'DELETE' })).status, 200);
  assert.ok(!ARQUIVOS.m.has(a.id) && ARQUIVOS.m.has(b.id));
  assert.equal((await go('/api/hermes/conversas/' + conv, { method: 'DELETE' })).status, 200);
  assert.equal(ARQUIVOS.m.size, 0);
  assert.equal(DB.t.arq.size, 0);
});

test('instruções explicam como mandar arquivo e listam anexos', () => {
  const s = instrucoes('api_1_ab', [{ id: 'arq_cccccccccccccccccccc', nome: 'a.pdf', tipo: 'application/pdf', tamanho: 2048 }]);
  assert.ok(s.includes('minha_vida.py arquivo enviar <caminho> --conversa api_1_ab'));
  assert.ok(s.includes('arq_cccccccccccccccccccc = "a.pdf" (application/pdf, 2 KB)'));
  assert.ok(!instrucoes('api_1_ab').includes('anexou'));
});

test('mensagem de voz: tipo de áudio, instruções para transcrever e transcrição no histórico', async () => {
  const { go, agente, conv, HERMES, DB } = await setup();
  const a = await (await sobe(go, conv, 'Áudio 17h05.webm', new Uint8Array([0x1a, 0x45, 0xdf, 0xa3]), 'audio/webm;codecs=opus')).json();
  assert.equal(a.tipo, 'audio/webm');
  assert.equal(tipoDe('voz.webm', 'video/webm'), 'video/webm');
  assert.equal(tipoDe('voz.mp4', 'audio/mp4'), 'audio/mp4');
  await go(`/api/hermes/conversas/${conv}/enviar`, { method: 'POST', body: JSON.stringify({ anexos: [a.id] }) });
  const run = HERMES.calls.find(x => x.p === '/v1/runs').body;
  assert.ok(run.instructions.includes(`arquivo transcrever <id>`) && run.instructions.includes(a.id));
  const r = await go('/api/hermes/arquivos/' + a.id);
  assert.equal(r.headers.get('content-type'), 'audio/webm');
  assert.equal(DB.t.conv.get(conv).title, 'Mensagem de voz');
  let t = await agente(`/api/agente/arquivos/${a.id}/transcricao`, { method: 'POST', body: JSON.stringify({ texto: '  Cria uma tarefa  ' }) });
  assert.equal(t.status, 200);
  assert.equal(DB.t.conv.get(conv).title, 'Cria uma tarefa');
  const lst = await (await go(`/api/hermes/conversas/${conv}/arquivos`)).json();
  assert.equal(lst.arquivos[0].transcricao, 'Cria uma tarefa');
  const md = await (await sobe(go, conv, 'a.md', '# x')).json();
  t = await agente(`/api/agente/arquivos/${md.id}/transcricao`, { method: 'POST', body: JSON.stringify({ texto: 'x' }) });
  assert.equal(t.status, 400);
  t = await go(`/api/agente/arquivos/${a.id}/transcricao`, { method: 'POST', body: JSON.stringify({ texto: 'x' }) });
  assert.equal(t.status, 401);
});
