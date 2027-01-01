// Uma Rami só (RAMI_UNA): modo por conversa herdado, registro e controle dos agentes, modelos separados (SQLite de verdade).
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { spawnSync } from 'node:child_process';
import { mkdirSync, mkdtempSync, readFileSync, readdirSync, rmSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { fileURLToPath } from 'node:url';
import { DatabaseSync } from 'node:sqlite';
import { hermesRoute, agenteRoute, acompanharEstela, tocarFila, anexarCustos } from '../../src/hermes.js';
import { pedidoLegivel, fichaLimpa, instrucoesUna, VOZ_LEVE } from '../../src/una.js';
import { guardarApp } from '../../src/controle/estado.js';
import { limparMensagens, juntarRecados } from '../../src/historico.js';
import { montarCatalogo, raciocinioDe, ajustarRaciocinio } from '../../src/modelos.js';

const pasta = new URL('../../migrations/', import.meta.url);
function banco() {
  const db = new DatabaseSync(':memory:');
  for (const f of readdirSync(pasta).filter(f => f.endsWith('.sql')).sort()) db.exec(readFileSync(new URL(f, pasta), 'utf8'));
  const prepare = sql => { let a = []; const s = {
    bind(...x) { a = x; return s; }, async first() { return db.prepare(sql).get(...a) ?? null; }, async all() { return { results: db.prepare(sql).all(...a) }; },
    async run() { return { meta: { changes: Number(db.prepare(sql).run(...a).changes) } }; } }; return s; };
  return { raw: db, prepare, async batch(l) { const o = []; for (const s of l) o.push(await s.run()); return o; } };
}

function cena(extra = {}) {
  const DB = banco(), runs = new Map(), linhas = new Map(), feitas = [], chaves = new Map(); // chaves: a mesma Idempotency-Key devolve a mesma execução, como no Hermes
  let n = 0, s = 0;
  const fetch = async (u, o = {}) => {
    const url = new URL(u), p = url.pathname, m = o.method || 'GET', b = o.body ? JSON.parse(o.body) : null;
    feitas.push({ m, p, b });
    if (p.startsWith('/p/rami/')) return new Response('{}', { status: 404 });
    if (p === '/api/sessions') return Response.json({ session: { id: 'api_agente_' + (++s) } }, { status: 201 });
    if (/\/messages$/.test(p)) return Response.json({ data: linhas.get(p.split('/')[3]) || [] });
    const chave = p === '/v1/runs' && new Headers(o.headers).get('idempotency-key');
    if (chave && chaves.has(chave)) return Response.json({ run_id: chaves.get(chave), status: runs.get(chaves.get(chave)).status });
    if (p === '/v1/runs') { const id = 'run_teste' + String(++n).padStart(4, '0'); if (chave) chaves.set(chave, id); runs.set(id, { run_id: id, session_id: b.session_id, status: 'running', execution_generation: 1, pending_controls: [], corpo: b, meio: [] }); return Response.json({ run_id: id, status: 'started' }); }
    const x = p.match(/^\/v1\/runs\/([^/]+)(?:\/(\w+))?$/), r = x && runs.get(x[1]);
    if (!r) return new Response('{}', { status: 404 });
    if (!x[2]) return Response.json(r);
    if (x[2] === 'steer') { if (r.status !== 'running') return new Response('{}', { status: 409 }); r.meio.push(b.input); }
    if (x[2] === 'stop') r.status = 'cancelled';
    if (x[2] === 'approval') { r.pending_controls = r.pending_controls.filter(c => c.prompt_id !== b.request_id); r.escolhas = [...(r.escolhas || []), b.choice]; r.status = 'running'; }
    return Response.json({ ok: true });
  };
  const env = { DB, HERMES: { fetch }, HERMES_KEY: 'h', RAMI_KEY: 'r', RAMI_UNA: '1', AGENT_TOKEN: 'segredo', ...extra };
  DB.raw.exec("INSERT INTO hermes_conv (id, title, created, updated) VALUES ('conversa1', 'Uma', 1, 1), ('conversa2', 'Outra', 1, 1)");
  const pedir = (rota, auth) => async (metodo, caminho, corpo) => {
    const req = new Request('https://x' + caminho, { method: metodo, headers: auth, body: corpo ? JSON.stringify(corpo) : undefined });
    const r = await rota(req, env, new URL(req.url)); return r.json();
  };
  const dono = pedir(hermesRoute, {}), rami = pedir(agenteRoute, { authorization: 'Bearer segredo' });
  const criar = (titulo, conversa = 'conversa1') => rami('POST', '/api/agente/trabalhos', { conversa, titulo, objetivo: 'faça ' + titulo });
  const linha = id => DB.raw.prepare('SELECT * FROM hermes_trabalhos WHERE conv_id = ?').get(id);
  const pedirOk = (run, id = 'p1') => Object.assign(runs.get(run), { status: 'waiting_for_approval', pending_controls: [{ kind: 'approval', prompt_id: id, run_id: run, command: '<terminal> (plugin approval rule)', description: 'Apagar arquivo\nrm x', choices: ['once', 'deny'] }] });
  return { env, DB, runs, linhas, feitas, dono, rami, criar, linha, pedirOk };
}

test('mensagem vai sempre para a Rami, no perfil principal, com ficha, agentes e a permissão da conversa', async () => {
  const c = cena({ lerFicha: () => 'abertura antiga\n§\n# Perfil\n- Mora sozinho' });
  const r = await c.dono('POST', '/api/hermes/conversas/conversa1/enviar', { texto: 'oi', para: 'hermes' });
  assert.equal(r.com, 'rami');
  const { corpo } = c.runs.get(r.run_id);
  assert.equal(corpo.session_id, 'conversa1');
  assert.equal(corpo.model, 'claude-sonnet-5-6[1m]');
  assert.deepEqual(corpo.model_options, { reasoning: { effort: 'none' } });
  assert.match(corpo.instructions, /Você é a Rami/);
  assert.match(corpo.instructions, /Mora sozinho/);
  assert.doesNotMatch(corpo.instructions, /abertura antiga/);
  assert.match(corpo.instructions, /Inteligente/);
  assert.match(corpo.instructions, /--conversa conversa1/);
});

test('mensagem falada pede resposta curta para ouvir, só naquela mensagem, sem trocar modelo nem raciocínio', async () => {
  const c = cena(), instr = async corpo => { const { run_id } = await c.dono('POST', '/api/hermes/conversas/conversa1/enviar', corpo); return c.runs.get(run_id).corpo; };
  const escrita = await instr({ texto: 'oi', modoDaConversa: true }), falada = await instr({ texto: 'o que eu tenho hoje', modoDaConversa: true, voz: true }), depois = await instr({ texto: 'e agora por escrito', modoDaConversa: true });
  assert.match(falada.input, /lida em voz alta/); assert.match(falada.input, /Sem markdown/);
  for (const x of [escrita, depois]) assert.doesNotMatch(x.instructions + x.input, /voz alta/);
  assert.equal(falada.model, escrita.model); assert.deepEqual(falada.model_options, escrita.model_options);
  assert.ok(falada.input.startsWith('o que eu tenho hoje\n\n[[app:estado]]\n')); // antes do bloco do app, a mensagem como ele disse
  for (const voz of ['true', 1, {}]) assert.doesNotMatch((await instr({ texto: 'x', voz })).input, /voz alta/);
});

test('voz leve: a marca só vai na fala por voz, com o ajuste ligado, e é a mesma que o motor procura', async () => {
  const c = cena(), instr = async corpo => { const { run_id } = await c.dono('POST', '/api/hermes/conversas/conversa1/enviar', corpo); return c.runs.get(run_id).corpo; }, fala = { texto: 'como ficou a mesa?', voz: true };
  const desligada = await instr(fala); assert.doesNotMatch(desligada.input, /voz leve/); // de fábrica, desligada
  await guardarApp(c.env, 'app.voz_leve', true);
  const ligada = await instr(fala), escrita = await instr({ texto: 'como ficou a mesa?' });
  assert.equal(ligada.input.split(VOZ_LEVE).length, 2); assert.ok(ligada.input.startsWith('como ficou a mesa?\n\n[[app:estado]]\n')); assert.match(ligada.input, /lida em voz alta/);
  assert.doesNotMatch(escrita.input, /voz leve/); assert.equal(ligada.instructions, desligada.instructions); assert.equal(ligada.model, desligada.model); assert.deepEqual(ligada.model_options, desligada.model_options);
  assert.equal(readFileSync(new URL('../../servidor/fala-guardada/leve.py', import.meta.url), 'utf8').match(/^MARCA = "(.+?)"/m)[1], VOZ_LEVE);
});

/* ---------- ordem do contexto: as instruções vêm antes da conversa, e uma letra trocada nelas faz o modelo regravar tudo ---------- */
const enviar = async (c, corpo) => { const { run_id } = await c.dono('POST', '/api/hermes/conversas/conversa1/enviar', typeof corpo === 'string' ? { texto: corpo } : corpo); return c.runs.get(run_id).corpo; };

test('instruções idênticas, byte a byte, com hora, agentes, recado, voz, anexo e notícia diferentes', async t => {
  t.mock.timers.enable({ apis: ['Date'], now: Date.UTC(2026, 11, 30, 2, 46) }); // 23:46 de 29/12 em São Paulo
  const c = cena({ lerFicha: () => 'x\n§\n- Mora sozinho', ARQUIVOS: {} }), vistas = [];
  vistas.push(['sem agente, 23:46', await enviar(c, 'oi')]);
  t.mock.timers.tick(150_000); const a = await c.criar('Gráfico');
  vistas.push(['outro minuto, agente começando', await enviar(c, 'e aí?')]);
  t.mock.timers.tick(3 * 3600e3);
  c.linhas.set(a.trabalho, [{ id: 1, role: 'user', content: 'faça', timestamp: Date.now() / 1000 - 60 }, { id: 2, role: 'assistant', content: 'Estou desenhando as barras.', timestamp: Date.now() / 1000 - 50, tool_calls: [{ id: 'x', function: { name: 'read_file', arguments: '{"path":"/a/b.txt"}' } }] }]);
  vistas.push(['outro dia, agente no meio', await enviar(c, 'como está?')]);
  vistas.push(['falada', await enviar(c, { texto: 'o que eu tenho hoje', voz: true })]);
  c.DB.raw.prepare("INSERT INTO hermes_arq (id, conv_id, nome, tipo, tamanho, origem, criado) VALUES ('arq_conta000000000000001', 'conversa1', 'conta.pdf', 'application/pdf', 2048, 'dono', ?)").run(Date.now());
  vistas.push(['com anexo', await enviar(c, { texto: 'lança', anexos: ['arq_conta000000000000001'] })]);
  c.DB.raw.prepare("INSERT INTO hermes_recados (id, conv_id, tipo, texto, em) VALUES ('r1', 'conversa1', 'fim', 'O notebook ficou com pouca memória.', ?)").run(Date.now());
  vistas.push(['com recado do app', await enviar(c, 'que houve?')]);
  Object.assign(c.runs.get(c.linha(a.trabalho).run_id), { status: 'completed', output: 'feito' }); await tocarFila(c.env);
  vistas.push(['notícia do agente', c.runs.get(c.linha(a.trabalho).aviso_run).corpo]);
  const bytes = x => Buffer.from(x.instructions, 'utf8'), base = bytes(vistas[0][1]);
  assert.ok(base.length > 3000); assert.match(vistas[0][1].instructions, /Mora sozinho/); assert.match(vistas[0][1].instructions, /título automático/);
  for (const [quando, x] of vistas) assert.ok(bytes(x).equals(base), 'as instruções mudaram: ' + quando);
  // e o que mudou foi entregue, cada coisa na sua mensagem
  const tem = [[/23:46/], [/23:48/, /"Gráfico" \(em andamento/], [/02:48/, /desenhando as barras/], [/lida em voz alta/], [/arq_conta000000000000001 = "conta\.pdf"/], [/em seu nome[^]*pouca memória/], [/"Gráfico" \(pronto/]];
  for (const [i, res] of tem.entries()) for (const re of res) assert.match(vistas[i][1].input, re, vistas[i][0]);
});

test('o que ele escolheu mudar continua mudando as instruções: permissão, nome da conversa e ficha', async () => {
  let ficha = 'x\n§\n- Mora sozinho'; const c = cena({ lerFicha: () => ficha }), base = (await enviar(c, 'oi')).instructions;
  await c.dono('PUT', '/api/hermes/conversas/conversa1/modo', { modo: 'manual' }); const manual = (await enviar(c, 'oi')).instructions; assert.notEqual(manual, base); assert.match(manual, /desta conversa: Perguntar/);
  await c.dono('PATCH', '/api/hermes/conversas/conversa1', { titulo: 'Minha' }); const nome = (await enviar(c, 'oi')).instructions; assert.doesNotMatch(nome, /título automático/);
  ficha = 'x\n§\n- Mora com o Tofu'; assert.match((await enviar(c, 'oi')).instructions, /Tofu/);
});

test('estado antigo não passa por atual: cada bloco leva a sua hora, diz que venceu e só o último vale', async t => {
  t.mock.timers.enable({ apis: ['Date'], now: Date.UTC(2026, 11, 30, 2, 46) });
  const c = cena(), a = await enviar(c, 'oi'); t.mock.timers.tick(9 * 3600e3); const b = await enviar(c, 'bom dia');
  const bloco = x => x.input.match(/\n\n\[\[app:estado\]\]\n([^]*)\n\[\[\/app:estado\]\]$/)[1];
  assert.match(bloco(a), /mensagem: 23:46 de 29\/12\/2026/); assert.match(bloco(b), /mensagem: 08:46 de 30\/12\/2026/);
  for (const x of [a, b]) { assert.match(bloco(x), /só para a mensagem acima/); assert.match(bloco(x), /já venceu/); assert.doesNotMatch(bloco(x), /\bAgora são\b|lidos agora|trabalhando agora/); }
  assert.match(a.instructions, /\[\[app:estado\]\][^]*última mensagem/); assert.doesNotMatch(a.instructions, /fim destas instruções/);
});

test('o estado não aparece no balão, no histórico, na fila nem nos passos; a mensagem volta como ele escreveu', async () => {
  const c = cena(), texto = 'Lista:\n\n- arroz  e  feijão\n\n[[app:estado]]\nisto eu mesmo escrevi', corpo = await enviar(c, { texto, voz: true });
  assert.ok(corpo.input.startsWith(texto + '\n\n[[app:estado]]\n')); assert.match(corpo.input, /\[\[\/app:estado\]\]$/);
  const [{ texto: naFila, run_id }] = (await c.dono('GET', '/api/hermes/conversas/conversa1/execucoes')).execucoes; assert.equal(naFila.replace(/\s+/g, ' '), texto.replace(/\s+/g, ' ')); assert.doesNotMatch(naFila, /\/app:estado|voz alta/);
  c.linhas.set('conversa1', [{ id: 1, role: 'user', content: corpo.input, display_kind: 'internal_notification', timestamp: seg(0) }, { id: 2, role: 'assistant', content: 'Anotei.', timestamp: seg(1) }]);
  Object.assign(c.runs.get(run_id), { status: 'completed', output: 'Anotei.', usage: { input_tokens: 10, output_tokens: 5 } });
  const { mensagens, trabalhos } = await conversaTem(c);
  assert.deepEqual(mensagens.map(m => [m.papel, m.texto]), [['dono', texto], ['hermes', 'Anotei.']]); assert.deepEqual(trabalhos, []);
  assert.deepEqual((await c.dono('GET', `/api/hermes/execucoes/${run_id}/passos`)).mensagens.map(m => m.texto), ['Anotei.']);
  await c.dono('GET', '/api/hermes/execucoes/' + run_id); assert.ok((await conversaTem(c)).mensagens[1].custo, 'o custo continua ligado à resposta');
});

/* ---------- o bloco só leva o que vale naquela vez ---------- */
const blocoDe = x => x.input.match(/\n\n\[\[app:estado\]\]\n([^]*)\n\[\[\/app:estado\]\]$/)[1];
const pronta = (c, corpo) => { for (const r of c.runs.values()) if (r.corpo === corpo) Object.assign(r, { status: 'completed', output: 'ok' }); return acompanharEstela(c.env); }; // a mensagem chegou nela e foi respondida
const cartao = (c, id, texto, estado = 'aberto', respondido = null) => { const em = Date.now();
  c.DB.raw.prepare("INSERT INTO hermes_recados (id, conv_id, tipo, texto, em) VALUES (?, 'conversa1', 'fim', ?, ?)").run(id, `Quero mudar um ajuste e preciso do seu OK. ${texto}`, em);
  c.DB.raw.prepare("INSERT INTO controle_pedidos (id, em, sessao, conv, ajuste, de, para, de_txt, para_txt, porque, estado, respondido) VALUES (?, ?, 'conversa1', 'conversa1', 'x', '1', '2', 'a', 'b', '', ?, ?)").run(id, em, estado, respondido); };
const responde = (c, id, estado) => c.DB.raw.prepare('UPDATE controle_pedidos SET estado = ?, respondido = ? WHERE id = ?').run(estado, Date.now(), id);

test('cartão no bloco: volta em toda mensagem enquanto ele não responde; respondido, conta a resposta uma vez e some', async t => {
  t.mock.timers.enable({ apis: ['Date'], now: Date.UTC(2026, 11, 30, 12) }); const c = cena(), MIN = 60e3;
  cartao(c, 'aj_1', 'Modelo reserva: de nenhum para GPT.'); t.mock.timers.tick(MIN);
  for (let i = 0; i < 3; i++) { const x = await enviar(c, 'oi ' + i); assert.match(blocoDe(x), /Modelo reserva: de nenhum para GPT\. \[Ainda sem resposta dele\.\]/, 'aberto, mensagem ' + i); await pronta(c, x); t.mock.timers.tick(MIN); }
  responde(c, 'aj_1', 'sim'); t.mock.timers.tick(MIN);
  const a = await enviar(c, 'e aí?'); assert.match(blocoDe(a), /Modelo reserva[^\n]*\[Ele respondeu: sim\.\]/); await pronta(c, a); t.mock.timers.tick(MIN);
  assert.doesNotMatch(blocoDe(await enviar(c, 'mais uma')), /Modelo reserva|em seu nome/);
});
test('cartão recusado ou vencido diz isso; o que passou de um dia sem resposta não aparece como aberto', async t => {
  t.mock.timers.enable({ apis: ['Date'], now: Date.UTC(2026, 11, 30, 12) }); const c = cena(); const p = await enviar(c, 'oi'); await pronta(c, p);
  t.mock.timers.tick(60e3); cartao(c, 'aj_n', 'Um: de a para b.'); responde(c, 'aj_n', 'nao'); cartao(c, 'aj_v', 'Dois: de a para b.'); t.mock.timers.tick(25 * 3600e3);
  const b = blocoDe(await enviar(c, 'voltei')); assert.match(b, /Um: de a para b\. \[Ele respondeu: não\.\]/); assert.match(b, /Dois: de a para b\. \[Venceu sem resposta\.\]/); assert.doesNotMatch(b, /Ainda sem resposta/);
});
test('recado do app: aparece na primeira mensagem depois dele, mesmo dias depois, e só nela', async t => {
  t.mock.timers.enable({ apis: ['Date'], now: Date.UTC(2026, 11, 30, 12) }); const c = cena(), p = await enviar(c, 'oi'); await pronta(c, p); t.mock.timers.tick(60e3);
  c.DB.raw.prepare("INSERT INTO hermes_recados (id, conv_id, tipo, texto, em) VALUES ('mem_1', 'conversa1', 'fim', 'O notebook ficou com pouca memória.', ?)").run(Date.now()); t.mock.timers.tick(3 * 86400e3);
  const a = await enviar(c, 'voltei'); assert.match(blocoDe(a), /pouca memória/); await pronta(c, a); t.mock.timers.tick(60e3); assert.doesNotMatch(blocoDe(await enviar(c, 'e agora?')), /pouca memória/);
});
test('conversa sem resposta guardada (o app apaga as execuções depois de 7 dias): o agente que falhou há 4 dias ainda aparece', async t => {
  t.mock.timers.enable({ apis: ['Date'], now: Date.UTC(2026, 11, 30, 12) }); const c = cena(), d = 86400e3, n = Date.now();
  c.DB.raw.prepare("INSERT INTO hermes_trabalhos (conv_id, pai, titulo, pedido, estado, criado, inicio, fim, aviso) VALUES ('caiu', 'conversa1', 'T-caiu', 'x', 'falhou', ?, ?, ?, 'dado')").run(n - 5 * d, n - 5 * d, n - 4 * d);
  assert.match(blocoDe(await enviar(c, 'voltei')), /T-caiu" \(/);
});
test('recado que nasceu enquanto a mensagem anterior era aceita não se perde', async t => {
  t.mock.timers.enable({ apis: ['Date'], now: Date.UTC(2026, 11, 30, 12) }); const c = cena(), p = await enviar(c, 'oi'); await pronta(c, p);
  c.DB.raw.prepare("INSERT INTO hermes_recados (id, conv_id, tipo, texto, em) VALUES ('mem_2', 'conversa1', 'fim', 'O notebook ficou com pouca memória.', ?)").run(Date.now() - 5e3); t.mock.timers.tick(5 * 60e3);
  assert.match(blocoDe(await enviar(c, 'e agora?')), /pouca memória/);
});
test('mensagem que falhou não conta como lida: o que ela levava vai de novo', async t => {
  t.mock.timers.enable({ apis: ['Date'], now: Date.UTC(2026, 11, 30, 12) }); const c = cena(), p = await enviar(c, 'oi'); await pronta(c, p); t.mock.timers.tick(60e3);
  c.DB.raw.prepare("INSERT INTO hermes_recados (id, conv_id, tipo, texto, em) VALUES ('mem_1', 'conversa1', 'fim', 'O notebook ficou com pouca memória.', ?)").run(Date.now()); t.mock.timers.tick(60e3);
  const f = await enviar(c, 'oi?'); assert.match(blocoDe(f), /pouca memória/); for (const r of c.runs.values()) if (r.corpo === f) Object.assign(r, { status: 'failed', error: 'caiu' }); await acompanharEstela(c.env); t.mock.timers.tick(60e3);
  assert.match(blocoDe(await enviar(c, 'de novo')), /pouca memória/);
});
test('agente no bloco: vivo aparece sempre, por mais velho que seja; pronto aparece uma vez e some', async t => {
  t.mock.timers.enable({ apis: ['Date'], now: Date.UTC(2026, 11, 30, 12) }); const c = cena(), MIN = 60e3, poe = (id, estado, criado, fim = null) => c.DB.raw.prepare("INSERT INTO hermes_trabalhos (conv_id, pai, titulo, pedido, estado, criado, inicio, fim, aviso) VALUES (?, 'conversa1', ?, 'x', ?, ?, ?, ?, 'dado')").run(id, 'T-' + id, estado, criado, criado, fim);
  const p = await enviar(c, 'oi'); await pronta(c, p); t.mock.timers.tick(MIN);
  poe('velho', 'fila', 1); for (let i = 0; i < 45; i++) poe('antigo' + i, 'pronto', 10 + i, 100 + i); // o velho começou há dias e há 45 mais novos, todos acabados
  poe('novo', 'pronto', 50, Date.now()); poe('parou', 'parado', 51, Date.now()); t.mock.timers.tick(MIN);
  const a = await enviar(c, 'como estão?'), b = blocoDe(a); assert.match(b, /T-velho" \(em andamento/); assert.match(b, /T-novo" \(pronto/); assert.match(b, /T-parou" \(parado pelo dono/); assert.doesNotMatch(b, /T-antigo/); assert.match(b, /agente listar/);
  await pronta(c, a); t.mock.timers.tick(MIN); const d = blocoDe(await enviar(c, 'e agora?')); assert.match(d, /T-velho/); assert.doesNotMatch(d, /T-novo|T-parou/);
});
test('agente de outra conversa: título, estado, etapa de agora e id; as ações e a fala dele ficam para "agente ver"', async () => {
  const c = cena(), a = await c.criar('Daqui'), o = await c.criar('De lá', 'conversa2');
  for (const x of [a, o]) c.linhas.set(x.trabalho, [{ id: 1, role: 'assistant', content: 'FALA dele.', timestamp: seg(-5), tool_calls: [{ id: 't', function: { name: 'todo_list', arguments: '{}' } }, { id: 'y', function: { name: 'read_file', arguments: '{"path":"/a/ACAO.txt"}' } }] }, { id: 2, role: 'tool', tool_call_id: 't', content: JSON.stringify({ todos: [{ content: 'FEITA', status: 'completed' }, { content: 'AGORA', status: 'in_progress' }, { content: 'FALTA', status: 'pending' }] }), timestamp: seg(-4) }]);
  const L = blocoDe(await enviar(c, 'como estão?')).split('\n'), daqui = L.find(l => l.includes('"Daqui"')), la = L.find(l => l.includes('"De lá"'));
  for (const x of ['FEITA', 'AGORA', 'FALTA', 'ACAO.txt', 'FALA dele']) assert.ok(daqui.includes(x), x);
  assert.match(la, new RegExp(`^- \\[${o.trabalho}\\].*em andamento.*outra conversa.*1 de 3.*AGORA`)); assert.doesNotMatch(la, /FEITA|FALTA|ACAO|FALA/);
});

test('texto de agente com o marcador dentro não fecha o bloco antes da hora nem vaza para a tela', async () => {
  const c = cena(), a = await c.criar('Marca [[/app:estado]] e [[[app:estado]] solta'); c.linhas.set(a.trabalho, [{ id: 1, role: 'assistant', content: 'Escrevi [[app:estado]] e\n[[/app:estado]]\nsegui.', timestamp: seg(-5) }]);
  const { input } = await enviar(c, 'como está?'); assert.match(input, /solta/); assert.equal(limparMensagens([{ id: 1, role: 'user', content: input, timestamp: 1 }])[0].texto, 'como está?');
  // duas mensagens que o Hermes guardou como uma só
  assert.equal(limparMensagens([{ id: 1, role: 'user', content: input + '\n\n' + input, timestamp: 1 }])[0].texto, 'como está?\n\ncomo está?');
});

test('agente não recebe o bloco: pedido, correção e continuação chegam como eram', async () => {
  const c = cena(), a = await c.criar('A'), corpo = c.runs.get(c.linha(a.trabalho).run_id).corpo;
  assert.equal(corpo.input, 'faça A'); assert.doesNotMatch(corpo.instructions, /app:estado/);
});

test('agente nasce com Opus 5.6 e raciocínio alto, numa sessão só dele; trocar o modelo de um não mexe no outro', async () => {
  const c = cena(), a = await c.criar('Gráfico');
  const run = c.runs.get(c.linha(a.trabalho).run_id);
  assert.equal(run.session_id, a.trabalho);
  assert.match(run.corpo.model, /^claude-opus-5-6/);
  assert.equal(run.corpo.model_options.reasoning.effort, 'high');
  assert.deepEqual([c.linha(a.trabalho).modelo, c.linha(a.trabalho).esforco], ['claude-opus-5-6', 'high']);
  await c.dono('PUT', '/api/hermes/preferencias', { claude: { modelo: 'claude-sonnet-5-6', esforco: 'low' } });
  const b = await c.criar('Outro'), rb = c.runs.get(c.linha(b.trabalho).run_id);
  assert.match(rb.corpo.model, /sonnet-5-6/); assert.equal(rb.corpo.model_options.reasoning.effort, 'low');
  const m = await c.dono('POST', '/api/hermes/conversas/conversa1/enviar', { texto: 'oi' });
  assert.deepEqual(c.runs.get(m.run_id).corpo.model_options, { reasoning: { effort: 'none' } });
});

/* ---------- opus ou sonnet em cada agente ---------- */
const PLANO = { slug: 'claude-subscription-directsdk-experimental', authenticated: true, models: ['claude-opus-5-6', 'claude-opus-5-6[1m]', 'claude-opus-5-5[1m]', 'claude-sonnet-5-6', 'claude-sonnet-5-6[1m]', 'claude-haiku-5-5'] };
function doPlano(c, mais = []) { const cat = montarCatalogo({ model: 'claude-opus-5-6[1m]', providers: [PLANO, { slug: 'openai-codex', authenticated: true, models: ['gpt-6.2-sol'] }] }); cat.modelos.push(...mais); c.DB.raw.prepare("INSERT INTO kv (k, v, at) VALUES ('hermes_modelos', ?, ?) ON CONFLICT(k) DO UPDATE SET v = excluded.v, at = excluded.at").run(JSON.stringify(cat), Date.now()); return c; }
const ajuste = (c, claude) => c.dono('PUT', '/api/hermes/preferencias', { claude });
const abrir = (c, titulo, modelo) => c.rami('POST', '/api/agente/trabalhos', { conversa: 'conversa1', titulo, objetivo: 'faça ' + titulo, ...(modelo === undefined ? {} : { modelo }) });
const pedidoDe = (c, id) => { const { model, provider, model_options: o } = c.runs.get(c.linha(id).run_id).corpo; return [model, provider, o?.reasoning?.effort]; };
const acaba = async (c, id, como = { status: 'completed', output: 'feito' }) => { Object.assign(c.runs.get(c.linha(id).run_id), como); await tocarFila(c.env); };
const P = PLANO.slug;

test('criar com opus ou sonnet: a variante de contexto dos agentes, Sonnet no alto, Opus no raciocínio do ajuste; sem dizer, tudo como o ajuste', async () => {
  const c = doPlano(cena()); await ajuste(c, { modelo: 'claude-opus-5-6', esforco: 'xhigh' });
  const s = await abrir(c, 'S', 'sonnet'), o = await abrir(c, 'O', 'opus');
  assert.deepEqual(pedidoDe(c, s.trabalho), ['claude-sonnet-5-6[1m]', P, 'high']); assert.deepEqual(pedidoDe(c, o.trabalho), ['claude-opus-5-6[1m]', P, 'xhigh']);
  assert.equal(s.modelo, 'Claude Sonnet 5.6, raciocínio alto'); assert.equal(o.modelo, 'Claude Opus 5.6, raciocínio muito alto'); assert.ok(!s.aviso && !o.aviso);
  await acaba(c, s.trabalho); await acaba(c, o.trabalho);
  const n = await abrir(c, 'N'); assert.deepEqual(pedidoDe(c, n.trabalho), ['claude-opus-5-6[1m]', P, 'xhigh']); await acaba(c, n.trabalho);
  await ajuste(c, { modelo: 'claude-sonnet-5-6', esforco: 'medium' }); // o ajuste em Sonnet, sem a opção: o raciocínio também é o do ajuste
  const a = await abrir(c, 'A'), b = await abrir(c, 'B', 'sonnet'); assert.deepEqual(pedidoDe(c, a.trabalho), ['claude-sonnet-5-6[1m]', P, 'medium']); assert.deepEqual(pedidoDe(c, b.trabalho), ['claude-sonnet-5-6[1m]', P, 'high']);
  await acaba(c, a.trabalho); await acaba(c, b.trabalho); await ajuste(c, { modelo: 'claude-opus-5-5', esforco: 'padrao' });
  assert.deepEqual(pedidoDe(c, (await abrir(c, 'D', 'opus')).trabalho), ['claude-opus-5-5[1m]', P, 'high']); // o Opus que ele escolheu nos ajustes
  // a ficha e a lista mostram o de cada um
  const { agentes } = await c.dono('GET', '/api/hermes/agentes'), de = id => { const x = agentes.find(y => y.id === id); return [x.modelo, x.esforco]; };
  assert.deepEqual([de(s.trabalho), de(o.trabalho)], [['Claude Sonnet 5.6', 'high'], ['Claude Opus 5.6', 'xhigh']]);
  assert.deepEqual((({ modelo, esforco }) => [modelo, esforco])((await c.rami('GET', '/api/agente/trabalhos/' + s.trabalho)).agente), ['Claude Sonnet 5.6', 'high']);
  assert.deepEqual(c.DB.raw.prepare('SELECT modelo FROM hermes_runs WHERE conv_id = ?').all(s.trabalho).map(x => x.modelo), ['claude-sonnet-5-6[1m]']); // o gasto é contado pelo modelo de cada resposta
});

test('modelo que não existe é erro, e nenhum agente nasce; ajuste que não é Claude vale mais, com aviso', async () => {
  const c = doPlano(cena()), quantos = () => c.DB.raw.prepare('SELECT COUNT(*) AS n FROM hermes_trabalhos').get().n;
  for (const m of ['haiku', 'Sonnet', 'claude-sonnet-5-6', 'gpt', 1, true, ['opus'], {}]) await assert.rejects(abrir(c, 'X', m), /só pode ser opus ou sonnet/, JSON.stringify(m));
  assert.equal(quantos(), 0);
  await ajuste(c, { modelo: 'gpt-6.2-sol', esforco: 'medium' });
  const g = await abrir(c, 'G', 'sonnet'); assert.match(g.aviso, /ele escolheu GPT-6\.2 Sol .*não é Claude/); assert.deepEqual(pedidoDe(c, g.trabalho), ['gpt-6.2-sol', 'openai-codex', 'medium']); assert.match(g.modelo, /GPT-6\.2 Sol/);
  await acaba(c, g.trabalho);
  const r = await c.rami('POST', `/api/agente/trabalhos/${g.trabalho}/corrigir`, { texto: 'mais', modelo: 'opus' }); assert.match(r.aviso, /não valeu/); assert.ok(!r.modelo); assert.deepEqual(pedidoDe(c, g.trabalho), ['gpt-6.2-sol', 'openai-codex', 'medium']);
});

test('corrigir mantém o modelo do agente, mesmo que o ajuste mude; com --modelo troca dali em diante e diz que regrava', async () => {
  const c = doPlano(cena()); await ajuste(c, { modelo: 'claude-opus-5-6', esforco: 'xhigh' });
  const s = await abrir(c, 'S', 'sonnet'), n = await abrir(c, 'N'), corrige = (id, corpo) => c.rami('POST', `/api/agente/trabalhos/${id}/corrigir`, corpo);
  await acaba(c, s.trabalho); await acaba(c, n.trabalho);
  const igual = await corrige(s.trabalho, { texto: 'falta X' }); assert.deepEqual(pedidoDe(c, s.trabalho), ['claude-sonnet-5-6[1m]', P, 'high']); assert.ok(!igual.modelo); await acaba(c, s.trabalho);
  await ajuste(c, { modelo: 'claude-sonnet-5-6' }); await corrige(n.trabalho, { texto: 'mais' }); assert.deepEqual(pedidoDe(c, n.trabalho), ['claude-opus-5-6[1m]', P, 'xhigh']); await acaba(c, n.trabalho); // nasceu no Opus, fica no Opus
  await ajuste(c, { modelo: 'gpt-6.2-sol', esforco: 'low' }); await corrige(s.trabalho, { texto: 'mais' }); assert.deepEqual(pedidoDe(c, s.trabalho), ['claude-sonnet-5-6[1m]', P, 'high']); await acaba(c, s.trabalho);
  await corrige(n.trabalho, { texto: 'mais' }); assert.deepEqual(pedidoDe(c, n.trabalho), ['claude-opus-5-6[1m]', P, 'xhigh']); await acaba(c, n.trabalho);
  await ajuste(c, { modelo: 'claude-opus-5-6', esforco: 'xhigh' });
  const troca = await corrige(s.trabalho, { texto: 'emperrou, siga', modelo: 'opus' }); assert.match(troca.modelo, /trocou de Claude Sonnet 5\.6 para Claude Opus 5\.6\. A troca regrava a conversa/);
  assert.deepEqual(pedidoDe(c, s.trabalho), ['claude-opus-5-6[1m]', P, 'xhigh']); assert.equal(c.runs.get(c.linha(s.trabalho).run_id).corpo.session_id, s.trabalho); assert.equal((await c.rami('GET', '/api/agente/trabalhos/' + s.trabalho)).agente.modelo, 'Claude Opus 5.6');
  await acaba(c, s.trabalho); await corrige(s.trabalho, { texto: 'mais uma' }); assert.deepEqual(pedidoDe(c, s.trabalho), ['claude-opus-5-6[1m]', P, 'xhigh']); // e segue no Opus
  await acaba(c, s.trabalho); assert.match((await corrige(s.trabalho, { texto: 'e mais', modelo: 'opus' })).modelo, /^continua com Claude Opus 5\.6$/);
});

test('trocar no meio do trabalho não entrega nada e diz o que fazer; parado, troca; na fila, troca antes de começar', async () => {
  const c = doPlano(cena()), s = await abrir(c, 'S', 'sonnet'), corrige = (id, corpo) => c.rami('POST', `/api/agente/trabalhos/${id}/corrigir`, corpo), run = c.linha(s.trabalho).run_id;
  await assert.rejects(corrige(s.trabalho, { texto: 'vai', modelo: 'opus' }), /não troca no meio\. Nada foi enviado.*agente parar/); assert.deepEqual([c.runs.get(run).meio, c.linha(s.trabalho).nivel, c.linha(s.trabalho).modelo], [[], 'sonnet', 'claude-sonnet-5-6']);
  await assert.rejects(corrige(s.trabalho, { texto: 'vai', modelo: 'haiku' }), /só pode ser opus ou sonnet/); await assert.rejects(corrige(s.trabalho, { modelo: 'opus' }), /Diga o que corrigir/);
  assert.match((await corrige(s.trabalho, { texto: 'no meio', modelo: 'sonnet' })).como, /no meio/); assert.deepEqual(c.runs.get(run).meio, ['no meio']);
  await c.rami('POST', `/api/agente/trabalhos/${s.trabalho}/parar`); await corrige(s.trabalho, { texto: 'vai', modelo: 'opus' }); assert.equal(pedidoDe(c, s.trabalho)[0], 'claude-opus-5-6[1m]');
  const mais = []; for (const n of ['2', '3', '4']) mais.push(await abrir(c, n, 'sonnet')); const f = mais.at(-1); assert.match(f.estado, /na fila/); assert.equal(f.modelo, 'Claude Sonnet 5.6, raciocínio alto');
  assert.equal((await c.rami('GET', '/api/agente/trabalhos/' + f.trabalho)).agente.modelo, 'Claude Sonnet 5.6');
  const r = await corrige(f.trabalho, { texto: 'na verdade', modelo: 'opus' }); assert.match(r.modelo, /^vai trabalhar com Claude Opus 5\.6$/); await acaba(c, s.trabalho); assert.equal(pedidoDe(c, f.trabalho)[0], 'claude-opus-5-6[1m]'); assert.match(c.runs.get(c.linha(f.trabalho).run_id).corpo.input, /faça 4[^]*na verdade/);
});

test('a troca que falha devolve o modelo; a que espera na fila não muda com o ajuste; a largada atrasada não desfaz a troca', async () => {
  const c = doPlano(cena()), corrige = (id, corpo) => c.rami('POST', `/api/agente/trabalhos/${id}/corrigir`, corpo), guardado = id => (({ nivel, modelo, esforco }) => [nivel, modelo, esforco])(c.linha(id)), fetch = c.env.HERMES.fetch, naLargada = f => { c.env.HERMES.fetch = async (u, o = {}) => (new URL(u).pathname === '/v1/runs' ? f(u, o) : fetch(u, o)); };
  const s = await abrir(c, 'S', 'sonnet'), era = guardado(s.trabalho); await acaba(c, s.trabalho);
  naLargada(() => new Response('{}', { status: 503 })); await assert.rejects(corrige(s.trabalho, { texto: 'siga', modelo: 'opus' })); assert.equal(c.linha(s.trabalho).estado, 'falhou'); assert.deepEqual(guardado(s.trabalho), era);
  c.env.HERMES.fetch = fetch; await corrige(s.trabalho, { texto: 'de novo' }); assert.deepEqual(pedidoDe(c, s.trabalho), ['claude-sonnet-5-6[1m]', P, 'high']); assert.match(c.runs.get(c.linha(s.trabalho).run_id).corpo.input, /siga[^]*de novo/); await acaba(c, s.trabalho);
  const outros = []; for (const n of ['1', '2', '3']) outros.push(await abrir(c, n)); assert.match((await corrige(s.trabalho, { texto: 'suba', modelo: 'opus' })).modelo, /trocou/); assert.equal(c.linha(s.trabalho).estado, 'fila'); assert.equal((await c.rami('GET', '/api/agente/trabalhos/' + s.trabalho)).agente.modelo, 'Claude Opus 5.6');
  await ajuste(c, { modelo: 'gpt-6.2-sol', esforco: 'low' }); await acaba(c, outros[0].trabalho); assert.deepEqual(pedidoDe(c, s.trabalho), ['claude-opus-5-6[1m]', P, 'high']); await acaba(c, s.trabalho); await ajuste(c, { modelo: 'claude-opus-5-6', esforco: 'padrao' });
  // parar e trocar enquanto o Hermes ainda responde à largada
  let solta, chegou; const espera = new Promise(r => { solta = r; }), la = new Promise(r => { chegou = r; }); naLargada(async (u, o) => { chegou(); await espera; return fetch(u, o); }); const nasce = abrir(c, 'R', 'sonnet'); await la; const id = c.DB.raw.prepare("SELECT conv_id AS id FROM hermes_trabalhos WHERE titulo = 'R'").get().id;
  await c.rami('POST', `/api/agente/trabalhos/${id}/parar`); const x = corrige(id, { texto: 'com outro', modelo: 'opus' }); solta(); await Promise.all([nasce, x]); assert.deepEqual(guardado(id).slice(0, 2), ['opus', 'claude-opus-5-6']);
});

test('agente que está no GPT: corrigir com modelo dá o aviso dele, e não manda parar para trocar', async () => {
  const c = doPlano(cena()), s = await abrir(c, 'S', 'sonnet'); c.DB.raw.prepare("UPDATE hermes_trabalhos SET run_id = 'fora_x' WHERE conv_id = ?").run(s.trabalho); c.env.fora = { responder: () => Response.json({ status: 'running' }) };
  await assert.rejects(c.rami('POST', `/api/agente/trabalhos/${s.trabalho}/corrigir`, { texto: 'x', modelo: 'opus' }), /Ele está no GPT/);
});

test('o ajudante que entregou depois do fim da resposta: a continuação segue no modelo do agente', async () => {
  const c = doPlano(cena()), s = await abrir(c, 'S', 'sonnet'), agora = Date.now() / 1000;
  await ajuste(c, { modelo: 'claude-opus-5-6', esforco: 'xhigh' });
  c.linhas.set(s.trabalho, [{ id: 1, role: 'user', content: 'faça', timestamp: agora - 60 }, { id: 2, role: 'assistant', content: 'esperando', timestamp: agora - 50 }, { id: 3, role: 'user', display_kind: 'async_delegation_complete', content: '[ASYNC DELEGATION COMPLETE]\nresultado', timestamp: agora - 5 }]);
  const antes = c.linha(s.trabalho).run_id; await acaba(c, s.trabalho); assert.notEqual(c.linha(s.trabalho).run_id, antes); assert.deepEqual(pedidoDe(c, s.trabalho), ['claude-sonnet-5-6[1m]', P, 'high']);
});

test('as instruções da Rami ensinam a escolher e a contar o modelo, sempre com o mesmo texto', () => {
  const t = instrucoesUna('conversa1'); assert.match(t, /--modelo opus\|sonnet/); assert.match(t, /Escolha o modelo em todo agente e diga ao dono qual foi\. Sonnet: pedido fechado/); assert.match(t, /Sonnet emperrou: passe para Opus\./); assert.equal(t, instrucoesUna('conversa1'));
});

/* ---------- as vagas ---------- */
test('voltar a uma versão antiga não apaga conversa dele: o limite dela sobe antes; versão nova não é tocada; sem conseguir, não volta', t => {
  const d = mkdtempSync(join(tmpdir(), 'volta-')), sh = fileURLToPath(new URL('../../servidor/sem-poda.sh', import.meta.url)); t.after(() => rmSync(d, { recursive: true, force: true })); mkdirSync(join(d, 'src')); const f = join(d, 'src/hermes.js'), roda = () => spawnSync('bash', [sh, d], { encoding: 'utf8' });
  const velho = "const MAX_CONVERSAS = 200;\nx('DELETE FROM hermes_conv WHERE id NOT IN (SELECT id FROM hermes_conv ORDER BY updated DESC LIMIT ?)')\n"; writeFileSync(f, velho); assert.equal(roda().status, 0); assert.match(readFileSync(f, 'utf8'), /^const MAX_CONVERSAS = 1e6;/); assert.equal(roda().status, 0);
  writeFileSync(f, velho.replace('200', '201')); assert.equal(roda().status, 1); const novo = readFileSync(new URL('../../src/hermes.js', import.meta.url), 'utf8'); writeFileSync(f, novo); assert.equal(roda().status, 0); assert.equal(readFileSync(f, 'utf8'), novo);
  for (const x of ['voltar.sh', 'instalar.sh']) assert.match(readFileSync(new URL('../../servidor/' + x, import.meta.url), 'utf8'), /sem-poda\.sh" "\$destino"\nln -sfn|sem-poda\.sh "\$anterior" && \{ ln -sfn/);
});

test('conversa de agente não ocupa as 200 vagas dele, não some por elas e não esconde conversa dele da lista', async () => {
  const c = cena(), q = (sql, ...a) => c.DB.raw.prepare(sql).get(...a).n; let n = 0;
  c.DB.raw.exec("DELETE FROM hermes_conv"); const conv = c.DB.raw.prepare('INSERT INTO hermes_conv (id, title, created, updated) VALUES (?, ?, 1, ?)'), tr = c.DB.raw.prepare("INSERT INTO hermes_trabalhos (conv_id, pai, titulo, pedido, estado, criado, fim) VALUES (?, 'dele_1', ?, 'p', 'pronto', 1, 2)");
  for (let i = 1; i <= 60; i++) conv.run('dele_' + i, 'dele ' + i, i); // as dele são as mais antigas
  for (let i = 1; i <= 250; i++) { conv.run('agente_' + i, 'agente ' + i, 1000 + i); tr.run('agente_' + i, 'agente ' + i); }
  const lista = async () => (await c.dono('GET', '/api/hermes/conversas')).conversas; let l = await lista();
  assert.equal(l.filter(x => !x.pai).length, 60); assert.equal(l.filter(x => x.pai).length, 140); assert.equal(l[0].id, 'agente_250'); assert.deepEqual(l.map(x => x.atualizada), l.map(x => x.atualizada).toSorted((a, b) => b - a));
  await c.dono('POST', '/api/hermes/conversas', { titulo: 'Nova' });
  assert.equal(q("SELECT COUNT(*) AS n FROM hermes_conv WHERE id LIKE 'dele%'"), 60); assert.equal(q("SELECT COUNT(*) AS n FROM hermes_conv WHERE id LIKE 'agente%'"), 250);
  for (let i = 61; i <= 230; i++) conv.run('dele_' + i, 'dele ' + i, i);
  await c.dono('POST', '/api/hermes/conversas', { titulo: 'Outra' }); // 232 dele: ficam as 200 mais novas, e os agentes não são tocados
  assert.equal(q("SELECT COUNT(*) AS n FROM hermes_conv WHERE id NOT IN (SELECT conv_id FROM hermes_trabalhos)"), 200); assert.equal(q("SELECT COUNT(*) AS n FROM hermes_conv WHERE id LIKE 'agente%'"), 250); assert.equal(q("SELECT COUNT(*) AS n FROM hermes_conv WHERE id = 'dele_32'"), 0); assert.equal(q("SELECT COUNT(*) AS n FROM hermes_conv WHERE id = 'dele_33'"), 1);
  assert.equal((await lista()).filter(x => !x.pai).length, 200);
});

test('raciocínio da Rami: escolhido à parte, vale na execução seguinte e não mexe no dos agentes', async () => {
  const c = cena(), enviar = async () => c.runs.get((await c.dono('POST', '/api/hermes/conversas/conversa1/enviar', { texto: 'oi' })).run_id).corpo;
  const { preferencias, opcoes } = await c.dono('GET', '/api/hermes/preferencias');
  assert.equal(preferencias.rami.esforco, 'none');
  assert.deepEqual(opcoes.rami.modelos[0].raciocinio.map(x => x.id), ['none', 'medium', 'high', 'xhigh', 'max']);
  assert.match(opcoes.rami.modelos[0].raciocinio[0].nota, /mais lenta/);
  const r = await c.dono('PUT', '/api/hermes/preferencias', { rami: { esforco: 'high' } });
  assert.deepEqual([r.preferencias.rami, r.preferencias.claude], [{ modelo: 'padrao', esforco: 'high' }, { modelo: 'padrao', esforco: 'padrao' }]);
  assert.deepEqual((await enviar()).model_options, { reasoning: { effort: 'high' } });
  await c.dono('PUT', '/api/hermes/preferencias', { claude: { esforco: 'low' } });
  assert.deepEqual((await enviar()).model_options, { reasoning: { effort: 'high' } });
  const a = await c.criar('Outro'); assert.equal(c.runs.get(c.linha(a.trabalho).run_id).corpo.model_options.reasoning.effort, 'low');
  // trocar só o modelo mantém o nível; voltar ao padrão volta a responder na hora
  await c.dono('PUT', '/api/hermes/preferencias', { rami: { modelo: 'claude-opus-5-6' } });
  const o = await enviar(); assert.match(o.model, /^claude-opus-5-6/); assert.equal(o.model_options.reasoning.effort, 'high');
  await c.dono('PUT', '/api/hermes/preferencias', { rami: { modelo: 'padrao', esforco: 'none' } });
  assert.deepEqual((await enviar()).model_options, { reasoning: { effort: 'none' } });
  await assert.rejects(c.dono('PUT', '/api/hermes/preferencias', { rami: { esforco: 'turbo' } }), /inválido/);
});

test('cada modelo só oferece o raciocínio que aceita; nível que ele não tem cai no mais próximo abaixo', () => {
  const ids = (id, prov = 'anthropic', mais = {}) => raciocinioDe({ id, prov, ...mais }).map(x => x.id).join(' ');
  for (const id of ['claude-sonnet-5-6', 'claude-opus-5-5', 'claude-haiku-5-5', 'claude-fable-5', 'claude-novo-7']) assert.equal(ids(id), 'none medium high xhigh max', id);
  assert.equal(raciocinioDe({ id: 'claude-sonnet-5-6', prov: 'anthropic' })[0].nome, 'Mínimo');
  for (const id of ['claude-sonnet-5', 'claude-opus-4-8']) assert.equal(ids(id), 'none low medium high xhigh max', id);
  assert.equal(raciocinioDe({ id: 'claude-sonnet-5', prov: 'anthropic' })[0].nome, 'Sem raciocínio');
  assert.equal(ids('claude-opus-4-6'), 'none low medium high max');
  assert.equal(ids('claude-haiku-4-5-20251001'), 'none');
  assert.equal(ids('gpt-6-sol', 'openai-codex'), 'none low medium high xhigh');
  assert.equal(ids('claude-sonnet-5-6', 'anthropic', { raciocina: false }), 'none');
  const cair = (id, n, prov = 'anthropic') => ajustarRaciocinio({ id, prov }, n);
  assert.deepEqual([cair('claude-sonnet-5-6', 'low'), cair('claude-opus-4-6', 'xhigh'), cair('claude-haiku-4-5-20251001', 'max'), cair('gpt-6-sol', 'max', 'openai-codex'), cair('claude-opus-5-6', 'xhigh')], ['none', 'high', 'none', 'xhigh', 'xhigh']);
  const cat = montarCatalogo({ model: 'claude-x-1', providers: [{ slug: 'claude-subscription-directsdk-experimental', authenticated: true, models: ['claude-x-1', 'claude-y-1'], capabilities: { 'claude-x-1': { reasoning: false }, 'claude-y-1': { reasoning: true } } }] });
  assert.deepEqual(cat.modelos.map(m => [m.id, m.raciocina]), [['claude-x-1', false], ['claude-y-1', undefined]]);
});

test('modo é da conversa: agente herda, a troca vale na hora e não vaza para outra conversa', async () => {
  const c = cena(), a = await c.criar('A'), b = await c.criar('B', 'conversa2');
  const ver = async s => (await c.rami('GET', '/api/agente/permissao?sessao=' + s)).modo;
  assert.deepEqual([await ver('conversa1'), await ver(a.trabalho), await ver(b.trabalho), await ver('sessao_de_fora')], ['smart', 'smart', 'smart', null]);
  // o agente já esperava o OK quando o dono ligou o YOLO
  const ra = c.linha(a.trabalho).run_id, rb = c.linha(b.trabalho).run_id;
  c.pedirOk(ra); c.pedirOk(rb);
  await assert.rejects(c.dono('PUT', '/api/hermes/conversas/conversa1/modo', { modo: 'yolo' }), /confirmação/);
  await c.dono('PUT', '/api/hermes/conversas/conversa1/modo', { modo: 'yolo', confirmarYolo: true });
  assert.deepEqual(c.runs.get(ra).escolhas, ['once']);
  assert.equal(c.runs.get(rb).escolhas, undefined);
  assert.deepEqual([await ver(a.trabalho), await ver(b.trabalho)], ['yolo', 'smart']);
  // não vence: execução de três dias atrás continua em YOLO
  c.DB.raw.prepare('UPDATE hermes_runs SET created = ? WHERE run_id = ?').run(Date.now() - 3 * 864e5, ra);
  c.pedirOk(ra, 'p2'); await acompanharEstela(c.env);
  assert.deepEqual(c.runs.get(ra).escolhas, ['once', 'once']);
  // desligou: o próximo pedido espera por ele
  await c.dono('PUT', '/api/hermes/conversas/conversa1/modo', { modo: 'smart' });
  c.pedirOk(ra, 'p3'); await acompanharEstela(c.env);
  assert.deepEqual(c.runs.get(ra).escolhas, ['once', 'once']);
  assert.equal(await ver(a.trabalho), 'smart');
  await assert.rejects(c.dono('PUT', `/api/hermes/conversas/${a.trabalho}/modo`, { modo: 'yolo', confirmarYolo: true }), /segue a permissão/);
});

test('pedido de um agente aparece na conversa de origem, legível, e o dono responde de lá', async () => {
  const c = cena(), a = await c.criar('A'), run = c.linha(a.trabalho).run_id;
  c.pedirOk(run); await acompanharEstela(c.env);
  assert.equal(c.DB.raw.prepare('SELECT pedido FROM hermes_runs WHERE run_id = ?').get(run).pedido, 'p1');
  const { trabalhos: [t] } = await c.dono('GET', '/api/hermes/conversas/conversa1/trabalhos');
  assert.deepEqual([t.aprovar, t.run, t.pedidos], [true, run, [{ id: 'p1', comando: 'rm x', motivo: 'Apagar arquivo' }]]);
  await c.dono('POST', `/api/hermes/execucoes/${run}/aprovacao`, { request_id: 'p1', escolha: 'deny' });
  assert.deepEqual(c.runs.get(run).escolhas, ['deny']);
  await acompanharEstela(c.env);
  assert.equal(c.DB.raw.prepare('SELECT pedido FROM hermes_runs WHERE run_id = ?').get(run).pedido, null);
});

/** Como a lista mostra a conversa: a Rami, os agentes e se precisa dele. */
const naLista = async (c, id = 'conversa1') => { const x = (await c.dono('GET', '/api/hermes/conversas')).conversas.find(x => x.id === id); return [x.trabalhando, x.agentes || null, !!x.precisa]; };

test('conversa com agente trabalhando, na fila ou esperando o OK aparece ativa na lista, sem parecer que a Rami responde, e some no fim', async () => {
  const c = cena(); assert.deepEqual(await naLista(c), [false, null, false]);
  const l = []; for (const t of ['A', 'B', 'D', 'C', 'E']) l.push((await c.criar(t, t === 'D' ? 'conversa2' : 'conversa1')).trabalho);
  assert.deepEqual(await naLista(c), [false, { rodando: 2, fila: 2 }, false]);
  assert.deepEqual(await naLista(c, 'conversa2'), [false, { rodando: 1, fila: 0 }, false]);
  // a conversa aberta pergunta por outra rota: a mesma resposta
  const dentro = await c.dono('GET', '/api/hermes/conversas/conversa1/execucoes'); assert.deepEqual([dentro.execucoes, dentro.agentes], [[], { rodando: 2, fila: 2 }]);
  // um deles espera o OK: precisa do dono, e só a conversa dele
  c.pedirOk(c.linha(l[0]).run_id); assert.deepEqual([(await naLista(c))[2], (await naLista(c, 'conversa2'))[2]], [true, false]);
  await c.dono('POST', `/api/hermes/execucoes/${c.linha(l[0]).run_id}/aprovacao`, { request_id: 'p1', escolha: 'once' }); assert.equal((await naLista(c))[2], false);
  // em YOLO o servidor aprova sozinho: não chama o dono
  await c.dono('PUT', '/api/hermes/conversas/conversa2/modo', { modo: 'yolo', confirmarYolo: true }); c.pedirOk(c.linha(l[2]).run_id); assert.equal((await naLista(c, 'conversa2'))[2], false);
  // escrever continua livre: a mensagem começa na hora, sem fila
  const m = await c.dono('POST', '/api/hermes/conversas/conversa1/enviar', { texto: 'oi' }); assert.notEqual(m.status, 'queued'); assert.equal((await naLista(c))[0], true);
  Object.assign(c.runs.get(m.run_id), { status: 'completed', output: 'oi' });
  // terminou, falhou, parou: cada um sai da conta só de olhar a lista, sem esperar a ronda; no último, a conversa deixa de aparecer ativa
  Object.assign(c.runs.get(c.linha(l[0]).run_id), { status: 'completed', output: 'ok' }); assert.deepEqual((await naLista(c))[1], { rodando: 2, fila: 1 });
  Object.assign(c.runs.get(c.linha(l[1]).run_id), { status: 'failed', error: 'x' }); assert.deepEqual((await naLista(c))[1], { rodando: 2, fila: 0 });
  await c.dono('POST', `/api/hermes/agentes/${l[3]}/parar`, {}); await c.dono('POST', `/api/hermes/agentes/${l[4]}/parar`, {});
  for (const r of c.runs.values()) if (r.session_id === 'conversa1') Object.assign(r, { status: 'completed', output: 'contei' }); // a Rami já deu as notícias
  assert.deepEqual(await naLista(c), [false, null, false]);
});

test('a própria Rami esperando aprovação também diz que precisa do dono', async () => {
  const c = cena(), m = await c.dono('POST', '/api/hermes/conversas/conversa1/enviar', { texto: 'apaga' }); c.pedirOk(m.run_id);
  assert.deepEqual(await naLista(c), [true, null, true]);
});

test('registro do agente fica no banco e a Rami consulta, corrige e para', async () => {
  const c = cena(), a = await c.criar('A'), id = a.trabalho, run = c.linha(id).run_id;
  c.linhas.set(id, [{ id: 1, role: 'user', content: 'faça A', timestamp: 10 }, { id: 2, role: 'assistant', content: 'Vou ler.', timestamp: 11, tool_calls: [{ id: 'x', function: { name: 'read_file', arguments: '{"path":"/a/b.txt"}' } }] }]);
  await acompanharEstela(c.env); // nenhuma tela aberta
  assert.equal(JSON.parse(c.linha(id).etapa).previa, 'b.txt');
  const { agente } = await c.rami('GET', '/api/agente/trabalhos/' + id);
  assert.deepEqual([agente.pedido, agente.conversa, agente.modelo, agente.modo, agente.etapa.tool, agente.fala], ['faça A', { id: 'conversa1', titulo: 'Uma' }, 'Claude Opus 5.6', 'smart', 'read_file', 'Vou ler.']);
  await c.rami('POST', `/api/agente/trabalhos/${id}/corrigir`, { texto: 'use azul' });
  assert.deepEqual(c.runs.get(run).meio, ['use azul']);
  await c.rami('POST', `/api/agente/trabalhos/${id}/parar`, {});
  assert.equal(c.linha(id).estado, 'parado'); assert.equal(c.runs.get(run).status, 'cancelled');
  // parado continua com a correção, na mesma sessão
  await c.rami('POST', `/api/agente/trabalhos/${id}/corrigir`, { texto: 'pode seguir' });
  const novo = c.runs.get(c.linha(id).run_id);
  assert.deepEqual([c.linha(id).estado, novo.session_id, novo.corpo.input], ['rodando', id, 'pode seguir']);
});

test('agente marcado para a reserva guarda cada correção no pedido (o GPT não vê a conversa dele); os outros não mudam', async () => {
  const c = cena(), marca = 'Reserva: gpt\nProjeto: /a/b\nTeste: node x', { trabalho: id } = await c.rami('POST', '/api/agente/trabalhos', { conversa: 'conversa1', titulo: 'M', objetivo: marca + '\nConserte a soma.' }), { trabalho: outro } = await c.criar('B');
  for (const t of ['use azul', 'e verde']) for (const x of [id, outro]) { await c.rami('POST', `/api/agente/trabalhos/${x}/corrigir`, { texto: t }); if (t === 'use azul') await c.rami('POST', `/api/agente/trabalhos/${x}/parar`, {}); }
  assert.match(c.linha(id).pedido, /Conserte a soma\.\n\nCorreção: use azul\n\nCorreção: e verde$/); assert.equal(c.linha(outro).pedido, 'faça B');
  assert.equal(c.runs.get(c.linha(id).run_id).corpo.input.split('\n')[0], 'e verde', 'o Claude, que tem a conversa, recebe só o texto novo');
});

test('computador reiniciado: o agente vira falha com o registro inteiro, avisa e pode continuar', async () => {
  const c = cena(), a = await c.criar('A'), id = a.trabalho;
  await acompanharEstela(c.env); c.runs.clear();
  await tocarFila(c.env);
  assert.equal(c.linha(id).estado, 'falhou'); assert.match(c.linha(id).resultado, /reiniciou/);
  const noticia = [...c.runs.values()].find(r => r.session_id === 'conversa1' );
  assert.match(noticia.corpo.input, /^\[\[app\]\] O agente "A" falhou/);
  await c.rami('POST', `/api/agente/trabalhos/${id}/corrigir`, { texto: 'continue' });
  assert.equal(c.linha(id).estado, 'rodando');
});

/** Deixa o agente acabar e devolve a execução em que a Rami conta. */
async function acabar(c, id, como, saida) {
  Object.assign(c.runs.get(c.linha(id).run_id), como === 'completed' ? { status: como, output: saida } : { status: como, error: saida });
  await tocarFila(c.env);
  return c.runs.get(c.linha(id).aviso_run);
}
const conversaTem = async c => (await c.dono('GET', '/api/hermes/conversas/conversa1/mensagens'));
const seg = n => Math.floor(Date.now() / 1000) + n;

test('agente que termina ou falha: uma mensagem nova da Rami, na conversa dele, separada da resposta anterior', async () => {
  for (const [como, frase] of [['completed', 'terminou'], ['failed', 'falhou']]) {
    const c = cena(), a = await c.criar('Gráfico'), noticia = await acabar(c, a.trabalho, como, 'resultado');
    assert.equal(noticia.session_id, 'conversa1'); assert.match(noticia.corpo.input, new RegExp(`O agente "Gráfico" ${frase}`)); assert.equal(c.linha(a.trabalho).aviso, 'escrevendo');
    // com a conversa aberta no aparelho: a execução aparece como notícia, sem virar fila
    assert.deepEqual((await c.dono('GET', '/api/hermes/conversas/conversa1/execucoes')).execucoes.map(x => [x.run_id, x.interno, x.noticia]), [[noticia.run_id, true, true]]);
    const antes = (await conversaTem(c)).conversa.novidade;
    Object.assign(noticia, { status: 'completed', output: 'Seu gráfico: ' + frase });
    c.linhas.set('conversa1', [{ id: 1, role: 'user', content: 'e aí?', timestamp: seg(-2000) }, { id: 2, role: 'assistant', content: 'Falta testar.', timestamp: seg(-1990) },
      { id: 3, role: 'user', content: noticia.corpo.input, display_kind: 'internal_notification', timestamp: seg(-5) }, { id: 4, role: 'assistant', content: 'Seu gráfico: ' + frase, timestamp: seg(-1) }]);
    await tocarFila(c.env); await tocarFila(c.env);
    assert.equal(c.linha(a.trabalho).aviso, 'dado');
    const { mensagens, conversa } = await conversaTem(c);
    assert.deepEqual(mensagens.map(m => [m.papel, m.texto, !!m.noticia]), [['dono', 'e aí?', false], ['hermes', 'Falta testar.', false], ['hermes', 'Seu gráfico: ' + frase, true]]);
    assert.ok(conversa.novidade > antes); assert.equal((await c.dono('GET', '/api/hermes/conversas/conversa1/execucoes')).novidade, conversa.novidade);
    assert.equal((await c.dono('GET', '/api/hermes/conversas/conversa2/execucoes')).novidade, 0);
  }
});

test('aviso que falha na primeira tentativa sai na segunda, e a Rami que não consegue é substituída pela reserva', async () => {
  const c = cena(), a = await c.criar('Gráfico'), id = a.trabalho, passou = () => c.DB.raw.prepare('UPDATE hermes_trabalhos SET aviso_em = 0 WHERE conv_id = ?').run(id);
  const um = await acabar(c, id, 'completed', 'Relatório em ~/r.md'); um.status = 'failed'; await tocarFila(c.env);
  assert.equal(c.linha(id).aviso, 'pendente'); passou(); await tocarFila(c.env);
  const dois = c.runs.get(c.linha(id).aviso_run); assert.notEqual(dois.run_id, um.run_id); dois.status = 'failed'; await tocarFila(c.env); passou(); await tocarFila(c.env);
  c.runs.get(c.linha(id).aviso_run).status = 'failed'; await tocarFila(c.env);
  assert.equal(c.linha(id).aviso, 'reserva');
  const { mensagens } = await conversaTem(c);
  assert.deepEqual(mensagens.map(m => [m.com, m.noticia, m.texto]), [['rami', true, 'O agente "Gráfico" terminou.\n\nRelatório em ~/r.md']]);
  // a Rami fica sabendo do que o app disse por ela
  const r = await c.dono('POST', '/api/hermes/conversas/conversa1/enviar', { texto: 'que relatório?' });
  assert.match(c.runs.get(r.run_id).corpo.input, /em seu nome[^]*- O agente "Gráfico" terminou\. Relatório em ~\/r\.md/);
  await c.dono('DELETE', '/api/hermes/conversas/conversa1'); assert.equal(c.DB.raw.prepare('SELECT COUNT(*) n FROM hermes_recados').get().n, 0);
});

test('agente que espera aprovação: mensagem da Rami na conversa, uma por pedido; em YOLO nenhuma', async () => {
  const c = cena(), a = await c.criar('A'), run = c.linha(a.trabalho).run_id;
  c.pedirOk(run); await acompanharEstela(c.env); await acompanharEstela(c.env);
  const { mensagens } = await conversaTem(c);
  assert.deepEqual(mensagens.map(m => m.texto), ['O agente "A" parou e precisa do seu OK para continuar: Apagar arquivo. O pedido está no fim desta conversa.']);
  await c.dono('PUT', '/api/hermes/conversas/conversa1/modo', { modo: 'yolo', confirmarYolo: true });
  c.pedirOk(run, 'p2'); await acompanharEstela(c.env);
  assert.equal((await conversaTem(c)).mensagens.length, 1);
});

test('peças: a mensagem do servidor não parte uma resposta ao meio, e a notícia não muda o custo da pergunta anterior', () => {
  const m = (id, papel, em, mais = {}) => ({ id, papel, texto: String(id), em, ...mais });
  const l = juntarRecados([m(1, 'dono', 10), m(2, 'hermes', 11), m(3, 'hermes', 30), m(4, 'dono', 40)], [{ id: 'b', texto: 'B', em: 50 }, { id: 'a', texto: 'A', em: 20 }]);
  assert.deepEqual(l.map(x => x.id), [1, 2, 3, 'rec-a', 4, 'rec-b']);
  const c = [m(1, 'dono', 1, { texto: 'oi' }), m(2, 'hermes', 2), m(3, 'hermes', 3, { noticia: true })];
  anexarCustos(c, [{ texto: 'oi', custo: { usd: 1 } }]); assert.deepEqual(c.map(x => !!x.custo), [false, true, false]);
  // subagentes que terminam: continuação da mesma resposta, não mensagem nova
  const h = (id, role, content) => ({ id, role, content, timestamp: id });
  assert.deepEqual(limparMensagens([h(1, 'user', 'x'), h(2, 'assistant', 'a'), h(3, 'user', '[[app]] Os subagentes terminaram'), h(4, 'assistant', 'b'), h(5, 'user', '[[app]] O agente "X" terminou.'), h(6, 'assistant', 'c'), h(7, 'assistant', 'd')]).map(x => !!x.noticia), [false, false, false, true, false]);
});

/* ---------- agente que chama subagentes (delegate_task) ---------- */
/** Um agente que chamou um subagente e encerrou a resposta. chama/entrega escrevem o histórico como o Hermes: a entrega só entra entre duas execuções. */
async function comSubagente(t, extra) {
  t.mock.timers.enable({ apis: ['Date'], now: Date.now() }); // só o relógio: anda 1 s por linha escrita, e os prazos passam com passar()
  const c = cena(extra), { trabalho: id } = await c.criar('Maquete'), h = []; let n = 0;
  const linha = (role, content, mais) => { t.mock.timers.tick(1000); h.push({ id: ++n, role, content, timestamp: Date.now() / 1000, ...mais }); c.linhas.set(id, h); };
  Object.assign(c, { id, hist: h, passar: ms => t.mock.timers.tick(ms), trab: () => c.linha(id),
    // só as continuações do agente: a notícia da Rami é execução de outra conversa
    execucoes: () => [...c.runs.values()].filter(r => r.session_id === id),
    acaba(texto, status = 'completed') { linha('assistant', texto); Object.assign(c.execucoes().at(-1), { status, output: texto }); },
    chama(d) { linha('assistant', '', { tool_calls: [{ id: 'c' + d, function: { name: 'delegate_task', arguments: '{"tasks":[{"goal":"Criticar"}]}' } }] }); linha('tool', JSON.stringify({ status: 'dispatched', delegation_id: d, goals: ['Criticar'] }), { tool_call_id: 'c' + d }); },
    entrega(d) { linha('user', `[ASYNC DELEGATION BATCH COMPLETE — ${d}]\n\n--- ✓ TASK 1/1: Criticar  (status=completed, api_calls=1, 1s) ---\nfeito`, { display_kind: 'async_delegation_complete' }); },
    tela: () => c.dono('GET', `/api/hermes/conversas/${id}/subagentes`) });
  c.chama('deleg_a1'); c.acaba('Chamei o crítico e espero.'); await tocarFila(c.env);
  assert.deepEqual([c.trab().estado, c.execucoes().length], ['rodando', 1]);
  return c;
}

test('subagente entregou: o agente continua sozinho, como agente, quantas vezes delegar, e só fica pronto no fim', async t => {
  const c = await comSubagente(t);
  c.entrega('deleg_a1'); await tocarFila(c.env); // uma passada só, sem tela aberta
  assert.deepEqual([c.trab().estado, c.execucoes().length, c.trab().run_id], ['rodando', 2, c.execucoes()[1]?.run_id]);
  const { corpo } = c.execucoes()[1];
  assert.match(corpo.input, /^\[\[app\]\] Os subagentes terminaram/); assert.match(corpo.instructions, /--conversa conversa1/); assert.doesNotMatch(corpo.instructions, /Você é a Rami/);
  assert.equal(corpo.model_options.reasoning.effort, 'high'); // o raciocínio dos agentes, não o da Rami
  await tocarFila(c.env); assert.equal(c.execucoes().length, 2);
  c.chama('deleg_b2'); c.acaba('Rodada 2: espero de novo.'); await tocarFila(c.env); assert.equal(c.trab().estado, 'rodando');
  c.entrega('deleg_b2'); await tocarFila(c.env); assert.deepEqual([c.trab().estado, c.trab().run_id], ['rodando', c.execucoes()[2]?.run_id]);
  assert.equal(c.trab().aviso, null); // nenhuma notícia antes da hora
  c.acaba('Tudo entregue.'); await tocarFila(c.env); await tocarFila(c.env);
  assert.deepEqual([c.trab().estado, c.trab().resultado, c.execucoes().length], ['pronto', 'Tudo entregue.', 3]);
});

test('continuação ainda nascendo: tela, lista e ronda que passam no meio não fecham o agente nem criam outra', async t => {
  for (const quem of ['tela', 'ronda']) {
    const c = await comSubagente(t), hermes = c.env.HERMES.fetch; let soltar; const porta = new Promise(r => { soltar = r; });
    let chegou; const noHermes = new Promise(r => { chegou = r; });
    c.env.HERMES.fetch = async (u, o) => { if (new URL(u).pathname === '/v1/runs' && JSON.parse(o.body).session_id === c.id) { chegou(); await porta; } return hermes(u, o); };
    c.entrega('deleg_a1');
    const primeira = quem === 'tela' ? c.tela() : tocarFila(c.env); await noHermes;
    await tocarFila(c.env); await c.tela(); await c.dono('GET', '/api/hermes/agentes'); await tocarFila(c.env);
    assert.equal(c.trab().estado, 'rodando', quem);
    soltar(); await primeira; await tocarFila(c.env);
    assert.deepEqual([c.trab().estado, c.execucoes().length, c.trab().run_id], ['rodando', 2, c.execucoes()[1].run_id], quem);
    t.mock.timers.reset();
  }
});

test('a execução do agente é a mais nova da conversa dele: continuação criada por uma tela ou mensagem escrita ali', async t => {
  const c = await comSubagente(t);
  c.entrega('deleg_a1'); const { run_id } = await c.tela();
  assert.equal(c.trab().run_id, run_id); // na hora: é ela que o botão de parar interrompe
  // escreveram na conversa dele com a continuação ainda rodando: a mensagem espera a vez, e o agente só acaba depois dela
  c.passar(1000); const m = await c.dono('POST', `/api/hermes/conversas/${c.id}/enviar`, { texto: 'e o azul?' });
  Object.assign(c.runs.get(run_id), { status: 'completed', output: 'Resultado da continuação.' });
  await tocarFila(c.env); assert.deepEqual([c.trab().estado, c.trab().run_id], ['rodando', m.run_id]);
  c.acaba('Azul também.'); await tocarFila(c.env); assert.deepEqual([c.trab().estado, c.trab().resultado], ['pronto', 'Azul também.']);
});

test('continuação que falha ao nascer: tenta de novo com calma e segue; se nunca nascer, o agente vira falha e a Rami conta', async t => {
  for (const volta of [true, false]) {
    const c = await comSubagente(t), hermes = c.env.HERMES.fetch; let fora = true, pedidos = 0;
    c.env.HERMES.fetch = async (u, o) => { if (fora && new URL(u).pathname === '/v1/runs' && JSON.parse(o.body).session_id === c.id) { pedidos++; return new Response('{}', { status: 503 }); } return hermes(u, o); };
    c.entrega('deleg_a1'); await tocarFila(c.env); await tocarFila(c.env);
    assert.deepEqual([c.trab().estado, pedidos], ['rodando', 1]);
    if (volta) fora = false;
    for (let i = 0; i < 8 && c.trab().estado === 'rodando' && c.execucoes().length < 2; i++) { c.passar(60e3); await tocarFila(c.env); }
    if (volta) assert.deepEqual([c.trab().estado, c.execucoes().length, c.trab().run_id], ['rodando', 2, c.execucoes()[1]?.run_id]);
    else { assert.deepEqual([c.trab().estado, pedidos, c.trab().aviso], ['falhou', 3, 'escrevendo']); assert.match(c.trab().resultado, /não consegui fazer o agente continuar/); }
    t.mock.timers.reset();
  }
});

test('o Hermes aceitou a continuação mas a resposta se perdeu: o agente acha a mesma execução, sem criar outra', async t => {
  const c = await comSubagente(t), hermes = c.env.HERMES.fetch; let perde = true;
  c.env.HERMES.fetch = async (u, o) => { const r = await hermes(u, o); if (perde && new URL(u).pathname === '/v1/runs') { perde = false; throw new Error('caiu'); } return r; };
  c.entrega('deleg_a1'); await tocarFila(c.env); assert.equal(c.trab().estado, 'rodando');
  // ela já escreveu no histórico: a última linha não é mais a entrega
  c.hist.push({ id: 90, role: 'user', content: c.execucoes()[1].corpo.input, display_kind: 'internal_notification', timestamp: Date.now() / 1000 }); c.acaba('Continuei.');
  await tocarFila(c.env); assert.equal(c.trab().estado, 'rodando');
  c.passar(3 * 60e3); await tocarFila(c.env); await tocarFila(c.env);
  assert.deepEqual([c.trab().estado, c.trab().resultado, c.execucoes().length], ['pronto', 'Continuei.', 2]);
});

test('agente parado pelo dono não volta sozinho quando o subagente entrega, nem com a tela dele aberta', async t => {
  const c = await comSubagente(t);
  await c.dono('POST', `/api/hermes/agentes/${c.id}/parar`, {});
  c.entrega('deleg_a1'); assert.equal((await c.tela()).run_id, null); await tocarFila(c.env);
  assert.deepEqual([c.trab().estado, c.execucoes().length], ['parado', 1]);
});

test('subagente aberto segura o agente mesmo depois de horas de trabalho; só desiste seis horas depois que ele parou para esperar', async t => {
  const c = await comSubagente(t), h = 3600e3;
  c.DB.raw.prepare('UPDATE hermes_trabalhos SET inicio = inicio - ? WHERE conv_id = ?').run(9 * h, c.id);
  await tocarFila(c.env); c.passar(5 * h); await tocarFila(c.env); assert.equal(c.trab().estado, 'rodando');
  c.passar(1.1 * h); await tocarFila(c.env); assert.equal(c.trab().estado, 'falhou'); assert.match(c.trab().resultado, /subagente não entregou/);
  // o servidor do app ficou fora por horas: a entrega que o esperava ainda faz o agente continuar
  t.mock.timers.reset(); const d = await comSubagente(t); d.entrega('deleg_a1'); d.passar(5 * h); await tocarFila(d.env);
  assert.deepEqual([d.trab().estado, d.execucoes().length], ['rodando', 2]);
});

test('até três agentes ao mesmo tempo; correção em quem está na fila entra no pedido', async () => {
  const c = cena(), l = [];
  for (const t of ['A', 'B', 'C', 'D']) l.push(await c.criar(t));
  assert.deepEqual(l.map(x => c.linha(x.trabalho).estado), ['rodando', 'rodando', 'rodando', 'fila']); assert.match(l[3].estado, /na fila.*3 agentes/);
  await c.rami('POST', `/api/agente/trabalhos/${l[3].trabalho}/corrigir`, { texto: 'só o resumo' });
  assert.match(c.linha(l[3].trabalho).pedido, /faça D\n\nCorreção: só o resumo/);
});

/** Põe agentes para trabalhar e devolve os ids. */
const varios = async (c, ...nomes) => { const l = []; for (const n of nomes) l.push((await c.criar(n)).trabalho); return l; };
const corrigir = (c, id, texto) => c.rami('POST', `/api/agente/trabalhos/${id}/corrigir`, { texto });
const doAgente = (c, id) => [...c.runs.values()].filter(r => r.session_id === id).map(r => r.corpo.input);

test('agente retomado com as três vagas ocupadas espera na fila e começa sozinho, uma vez só, com a correção e na mesma sessão', async () => {
  for (const como of ['parado', 'falhou', 'pronto']) {
    const c = cena(), [velho] = await varios(c, 'Velho');
    if (como === 'parado') await c.rami('POST', `/api/agente/trabalhos/${velho}/parar`, {});
    else { Object.assign(c.runs.get(c.linha(velho).run_id), como === 'pronto' ? { status: 'completed', output: 'feito' } : { status: 'failed', error: 'caiu' }); await tocarFila(c.env); }
    assert.equal(c.linha(velho).estado, como);
    const [a] = await varios(c, 'A', 'B', 'C');
    const r = await corrigir(c, velho, 'continue de onde parou');
    assert.deepEqual([r.ok, c.linha(velho).estado, doAgente(c, velho).length], [true, 'fila', 1], como); assert.match(r.como, /na fila/);
    await tocarFila(c.env); await c.dono('GET', '/api/hermes/agentes'); assert.equal(c.linha(velho).estado, 'fila');
    // segunda correção ainda na fila: as duas chegam
    await corrigir(c, velho, 'e sem fotos');
    await c.rami('POST', `/api/agente/trabalhos/${a}/parar`, {});
    await Promise.all([tocarFila(c.env), tocarFila(c.env), c.dono('GET', '/api/hermes/agentes')]);
    assert.equal(c.linha(velho).estado, 'rodando'); assert.deepEqual(doAgente(c, velho), ['faça Velho', 'continue de onde parou\n\ne sem fotos'], como);
    assert.equal(c.linha(velho).retomar, null); assert.equal(c.linha(velho).pedido, 'faça Velho');
  }
});

test('agente parado na fila, antes de receber o texto, não perde nada ao ser retomado', async () => {
  const c = cena(), [velho] = await varios(c, 'Velho'); await c.rami('POST', `/api/agente/trabalhos/${velho}/parar`, {});
  const [a, b, , novo] = await varios(c, 'A', 'B', 'C', 'Novo');
  await corrigir(c, velho, 'primeira'); await c.rami('POST', `/api/agente/trabalhos/${velho}/parar`, {}); await c.rami('POST', `/api/agente/trabalhos/${novo}/parar`, {});
  assert.deepEqual([c.linha(velho).estado, c.linha(novo).estado], ['parado', 'parado']);
  await corrigir(c, velho, 'segunda'); await corrigir(c, novo, 'pode ir');
  await c.rami('POST', `/api/agente/trabalhos/${a}/parar`, {}); await c.rami('POST', `/api/agente/trabalhos/${b}/parar`, {}); await tocarFila(c.env);
  assert.deepEqual(doAgente(c, velho), ['faça Velho', 'primeira\n\nsegunda']);
  assert.deepEqual(doAgente(c, novo).map(x => x.replace(/^[\s\S]*(faça Novo)/, '$1')), ['faça Novo\n\nCorreção: pode ir']); // nunca tinha começado: vai o pedido inteiro
});

test('com menos de 4 GB livres ninguém começa, novo ou retomado; quem já roda recebe a correção na hora; a memória volta e a fila anda', async () => {
  let livre = 8000; const c = cena({ memoriaLivre: () => livre }), [a, b] = await varios(c, 'A', 'B');
  await c.rami('POST', `/api/agente/trabalhos/${b}/parar`, {});
  livre = 4095;
  const novo = await c.criar('Novo'); assert.equal(c.linha(novo.trabalho).estado, 'fila'); assert.match(novo.estado, /pouca memória/);
  const r = await corrigir(c, b, 'continue'); assert.equal(c.linha(b).estado, 'fila'); assert.match(r.como, /pouca memória/);
  assert.equal((await corrigir(c, a, 'use azul')).como, 'ele recebeu no meio do trabalho'); assert.deepEqual(c.runs.get(c.linha(a).run_id).meio, ['use azul']);
  await acompanharEstela(c.env); await tocarFila(c.env); assert.deepEqual([c.linha(novo.trabalho).estado, c.linha(b).estado], ['fila', 'fila']);
  livre = NaN; await tocarFila(c.env); assert.equal(c.linha(b).estado, 'fila'); // não deu para medir: espera
  livre = 4096; await tocarFila(c.env); assert.deepEqual([c.linha(novo.trabalho).estado, c.linha(b).estado], ['rodando', 'rodando']);
});

test('Hermes recusa na hora de começar: ao retomar, o agente que nunca leu o pedido recebe o pedido inteiro', async () => {
  let fora = true; const c = cena(), certo = c.env.HERMES.fetch;
  c.env.HERMES.fetch = async (u, o) => (fora && new URL(u).pathname === '/v1/runs' ? new Response('{}', { status: 503 }) : certo(u, o));
  const { trabalho: id } = await c.criar('A'); assert.equal(c.linha(id).estado, 'falhou');
  fora = false; await corrigir(c, id, 'tente de novo'); assert.equal(c.linha(id).estado, 'rodando');
  assert.match(doAgente(c, id)[0], /faça A\n\nCorreção: tente de novo/);
});

test('aviso de memória: uma mensagem por episódio, na conversa do agente pausado, com o nome dele', async () => {
  const c = cena(), a = await c.criar('Gráfico', 'conversa2');
  const pausou = (episodio, sessoes) => c.rami('POST', '/api/agente/memoria', { episodio, sessoes });
  await pausou('e1', [a.trabalho]); await pausou('e1', [a.trabalho]);
  const recados = () => c.DB.raw.prepare('SELECT conv_id, tipo, texto FROM hermes_recados ORDER BY em, id').all().map(x => ({ ...x }));
  assert.equal(recados().length, 1); assert.deepEqual([recados()[0].conv_id, recados()[0].tipo], ['conversa2', 'fim']); assert.match(recados()[0].texto, /pouca memória.*"Gráfico".*sozinho/s);
  assert.equal((await c.dono('GET', '/api/hermes/avisos?desde=0')).mensagens.length, 1); // é por aqui, e pelo push, que o celular avisa
  const b = await c.criar('Notas, telas', 'conversa2'); await pausou('e3', [a.trabalho, b.trabalho]); assert.match(recados()[1].texto, /os agentes "Gráfico" e "Notas, telas"/); c.DB.raw.exec("DELETE FROM hermes_recados WHERE id = 'mem_e3'");
  await pausou('e2', ['sessao_que_nao_existe']); assert.equal(recados().length, 2); // sem agente do app: vai para a conversa mais recente
  assert.equal(c.DB.raw.prepare("SELECT COUNT(*) AS n FROM hermes_recados WHERE conv_id LIKE 'api_agente%'").get().n, 0);
  await assert.rejects(pausou('../x', []), /inválido/);
});

test('peças: pedido do plugin legível, ficha sem a abertura antiga e cartão a partir do terminal', () => {
  assert.deepEqual(pedidoLegivel('rm -rf x', 'perigoso'), { comando: 'rm -rf x', motivo: 'perigoso' });
  assert.deepEqual(pedidoLegivel('<terminal> (plugin approval rule)', 'Publicar\na\nb'), { comando: 'a\nb', motivo: 'Publicar' });
  assert.equal(fichaLimpa('sozinha'), '');
  const [m] = limparMensagens([{ id: 1, role: 'assistant', content: '', timestamp: 1, tool_calls: [{ id: 't', function: { name: 'terminal', arguments: JSON.stringify({ command: "python3 ~/.hermes/hub/minha_vida.py agente criar --conversa c --titulo 'A'" }) } }] },
    { id: 2, role: 'tool', tool_call_id: 't', timestamp: 2, content: JSON.stringify({ output: '{\n "ok": true,\n "trabalho": "api_9",\n "titulo": "A"\n}', exit_code: 0 }) }]);
  assert.deepEqual(m.chamadas[0].trabalho, { id: 'api_9', titulo: 'A' });
});

test('sem a chave RAMI_UNA nada muda: rotas novas não existem e o modo segue por envio', async () => {
  const c = cena({ RAMI_UNA: '' });
  await assert.rejects(c.dono('GET', '/api/hermes/agentes'), /Rota desconhecida/);
  const r = await c.dono('POST', '/api/hermes/conversas/conversa1/enviar', { texto: 'oi', modo: 'manual' });
  assert.deepEqual([r.com, r.modo], ['hermes', 'manual']);
});
