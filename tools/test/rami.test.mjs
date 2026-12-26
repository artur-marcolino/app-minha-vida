// Rami e trabalhos: rota de cada execução, históricos juntos e a fila com dois ao mesmo tempo (SQLite de verdade).
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync, readdirSync } from 'node:fs';
import { DatabaseSync } from 'node:sqlite';
import { caminhoHermes, juntarHistoricos, instrucoesRami, quandoAgora, pedidoDoTrabalho, guardarTrabalho, tocarTrabalhos, trabalhosDaConversa, resumoDaOutra, historicoParaEnvio, detalheDoTrabalho, linhaDoTrabalho } from '../../src/rami.js';
import { juntarTurnos } from '../../src/client/app/hermes-pensamento.js';
import { limparMensagens } from '../../src/historico.js';
import { hermesRoute, acompanharEstela, tocarFila } from '../../src/hermes.js';

const pasta = new URL('../../migrations/', import.meta.url);
function banco() {
  const db = new DatabaseSync(':memory:');
  for (const f of readdirSync(pasta).filter(f => f.endsWith('.sql')).sort()) db.exec(readFileSync(new URL(f, pasta), 'utf8'));
  const prepare = sql => { let a = []; const s = {
    bind(...x) { a = x; return s; }, async first() { return db.prepare(sql).get(...a) ?? null; }, async all() { return { results: db.prepare(sql).all(...a) }; },
    async run() { return { meta: { changes: Number(db.prepare(sql).run(...a).changes) } }; } }; return s; };
  return { raw: db, prepare, async batch(l) { const o = []; for (const s of l) o.push(await s.run()); return o; } };
}

test('execução da Rami vai para o perfil dela, com a chave dela', () => {
  const env = { HERMES_KEY: 'h', RAMI_KEY: 'r' };
  assert.deepEqual(caminhoHermes(env, '/v1/runs/run_rami_abc123/events'), { path: '/p/rami/v1/runs/run_abc123/events', chave: 'r' });
  assert.deepEqual(caminhoHermes(env, '/v1/runs/run_abc123/stop'), { path: '/v1/runs/run_abc123/stop', chave: 'h' });
  assert.deepEqual(caminhoHermes(env, '/v1/runs', 'rami'), { path: '/p/rami/v1/runs', chave: 'r' });
});

test('históricos juntos: ordem do tempo e mensagem repassada aparece uma vez', () => {
  const rami = [
    { id: 1, role: 'user', content: 'oi', timestamp: 10 }, { id: 2, role: 'assistant', content: 'Oi!', timestamp: 11 },
    { id: 3, role: 'user', content: 'e agora?', timestamp: 20 },
  ];
  const hermes = [{ id: 1, role: 'user', content: 'e agora?', timestamp: 36 }, { id: 2, role: 'assistant', content: 'Sou o Hermes.', timestamp: 40 }];
  assert.deepEqual(juntarHistoricos(hermes, rami).map(m => m.id), ['r1', 'r2', 1, 2]);
  assert.equal(juntarHistoricos([], rami).length, 3);
  assert.equal(juntarHistoricos(hermes, []), hermes);
});

test('a Rami sabe que dia é hoje em São Paulo, mesmo de madrugada em UTC', () => {
  const t = quandoAgora(Date.parse('2026-12-23T01:30:00Z')); // 22/12, 22:30 em São Paulo
  assert.match(t, /22:30/);
  assert.match(t, /hoje, terça-feira = 2026-12-22/);
  assert.match(t, /sexta-feira = 2026-12-25/);
  const i = instrucoesRami('api_1', { trabalhos: [linhaDoTrabalho({ titulo: 'X', estado: 'fila' })] });
  assert.match(i, /ID desta conversa: api_1/);
  assert.match(i, /"X" \(na fila\)/);
});

test('cartão de trabalho sai do resultado embrulhado da ferramenta', () => {
  const m = limparMensagens([
    { id: 1, role: 'assistant', content: '', tool_calls: [{ id: 't', function: { name: 'mcp__app__passar_ao_hermes', arguments: '{"titulo":"A"}' } }], timestamp: 1 },
    { id: 2, role: 'tool', tool_call_id: 't', timestamp: 2, content: '<untrusted_tool_result source="mcp__app__passar_ao_hermes">\nAviso.\n\n{"result": "{\\"ok\\": true, \\"trabalho\\": \\"api_9\\", \\"titulo\\": \\"A\\"}"}\n</untrusted_tool_result>' },
  ]);
  assert.deepEqual(m[0].chamadas[0].trabalho, { id: 'api_9', titulo: 'A' });
});

test('resumo da outra: só falas, da mais antiga para a mais nova, com teto', () => {
  const r = resumoDaOutra([{ papel: 'dono', texto: 'oi' }, { papel: 'hermes', texto: 'fala' }, { papel: 'sistema', texto: 'x' }], 'Hermes');
  assert.match(r, /Dono: oi\nHermes: fala$/);
  assert.equal(resumoDaOutra([], 'Rami'), '');
});

function cena() {
  const DB = banco(), env = { DB };
  const runs = {}, avisos = [], parados = [];
  DB.raw.exec("INSERT INTO hermes_conv (id, title, created, updated) VALUES ('conversa1', 'x', 1, 1), ('conversa2', 'x', 1, 1)");
  let n = 0;
  const acoes = {
    estado: async r => runs[r] || { fim: false, status: 'running' },
    continuar: async () => ({ abertas: [], run_id: null }),
    comecar: async t => `run_${t.conv_id}_${++n}`,
    avisar: async t => { avisos.push([t.pai, t.titulo, t.estado]); return 'run_noticia_' + avisos.length; },
    parar: async r => { parados.push(r); },
  };
  const novo = (id, pai = 'conversa1', at = Date.now()) => guardarTrabalho(env, id, pai, pedidoDoTrabalho({ titulo: id, objetivo: 'faça', nivel: 'simples' }), at);
  const estados = async pai => Object.fromEntries((await trabalhosDaConversa(env, pai || 'conversa1')).map(t => [t.conv_id, t.estado]));
  const run = id => DB.raw.prepare('SELECT run_id FROM hermes_trabalhos WHERE conv_id = ?').get(id).run_id;
  return { env, acoes, runs, avisos, parados, novo, estados, run, tocar: () => tocarTrabalhos(env, acoes) };
}

test('fila: dois rodam juntos, o terceiro espera, e parar um não mexe no outro', async () => {
  const c = cena();
  await c.novo('trab_a', 'conversa1', 1); await c.novo('trab_b', 'conversa2', 2); await c.novo('trab_c', 'conversa1', 3);
  await c.tocar();
  assert.deepEqual(await c.estados(), { trab_a: 'rodando', trab_c: 'fila' });
  assert.deepEqual(await c.estados('conversa2'), { trab_b: 'rodando' });
  c.env.DB.raw.exec("UPDATE hermes_trabalhos SET estado = 'parado' WHERE conv_id = 'trab_a'");
  await c.tocar();
  assert.deepEqual(await c.estados(), { trab_a: 'parado', trab_c: 'rodando' });
  assert.deepEqual(await c.estados('conversa2'), { trab_b: 'rodando' });
  assert.deepEqual(c.avisos, []);
});

test('fila: cada resultado volta para a conversa certa, com um aviso só', async () => {
  const c = cena();
  await c.novo('trab_a', 'conversa1', 1); await c.novo('trab_b', 'conversa2', 2);
  await c.tocar();
  c.runs[c.run('trab_a')] = { fim: true, status: 'completed', saida: 'feito A' };
  c.runs[c.run('trab_b')] = { fim: true, status: 'failed', erro: 'token=abcdef123456' };
  await Promise.all([c.tocar(), c.tocar(), c.tocar()]);
  assert.deepEqual(c.avisos.sort(), [['conversa1', 'trab_a', 'pronto'], ['conversa2', 'trab_b', 'falhou']]);
  assert.equal((await trabalhosDaConversa(c.env, 'conversa1'))[0].resultado, 'feito A');
  assert.equal((await trabalhosDaConversa(c.env, 'conversa2'))[0].resultado, 'token=***');
});

test('fila: subagentes ainda abertos seguram o trabalho, e a continuação vira a execução dele', async () => {
  const c = cena();
  await c.novo('trab_a');
  await c.tocar();
  c.runs[c.run('trab_a')] = { fim: true, status: 'completed', saida: 'deleguei' };
  c.acoes.continuar = async () => ({ abertas: ['deleg_1'], run_id: null });
  await c.tocar();
  assert.equal((await c.estados()).trab_a, 'rodando');
  c.acoes.continuar = async () => ({ abertas: [], run_id: 'run_continuacao1' });
  await c.tocar();
  assert.equal(c.run('trab_a'), 'run_continuacao1');
  assert.equal(c.avisos.length, 0);
});

test('fila: quem olhou a execução antiga não fecha o trabalho que recomeçou no meio', async () => {
  const c = cena(); await c.novo('trab_a'); await c.tocar();
  // enquanto esta passada pergunta pela execução velha, outra fecha o trabalho e o dono manda continuar
  c.acoes.estado = async () => { c.env.DB.raw.exec("UPDATE hermes_trabalhos SET run_id = NULL WHERE conv_id = 'trab_a'"); return { fim: true, status: 'completed', saida: 'velho' }; };
  await c.tocar();
  assert.deepEqual([(await c.estados()).trab_a, c.avisos.length], ['rodando', 0]);
});

test('Rami desligada ou recusando: a mensagem chega ao Hermes', async () => {
  for (const chave of ['', 'r']) {
    const DB = banco(), vistos = [];
    DB.raw.exec("INSERT INTO hermes_conv (id, title, created, updated) VALUES ('conversa1', 'x', 1, 1)");
    const env = { DB, HERMES_KEY: 'h', RAMI_KEY: chave, HERMES: { fetch: async u => {
      const p = new URL(u).pathname; vistos.push(p);
      if (p.startsWith('/p/rami/')) return new Response('{}', { status: 503 });
      return Response.json(p === '/v1/runs' ? { run_id: 'run_hermes0001' } : {});
    } } };
    const req = new Request('https://x/api/hermes/conversas/conversa1/enviar', { method: 'POST', body: JSON.stringify({ texto: 'oi', para: 'rami' }) });
    const r = await hermesRoute(req, env, new URL(req.url));
    assert.equal(r.status, 202);
    assert.equal((await r.json()).com, 'hermes');
    assert.equal(vistos.some(p => p.startsWith('/p/rami/')), !!chave);
  }
});

test('conversa sem histórico neste computador continua na lista e abre com um aviso', async () => {
  const DB = banco();
  DB.raw.exec("INSERT INTO hermes_conv (id, title, created, updated) VALUES ('conversa1', 'antiga', 1, 1)");
  const env = { DB, HERMES_KEY: 'h', RAMI_KEY: 'r', HERMES: { fetch: async () => new Response('{}', { status: 404 }) } };
  const u = new URL('https://x/api/hermes/conversas/conversa1/mensagens');
  const r = await hermesRoute(new Request(u), env, u);
  assert.equal(r.status, 200);
  const j = await r.json();
  assert.match(j.mensagens[0].texto, /não está neste computador/);
  assert.equal(DB.raw.prepare('SELECT COUNT(*) AS n FROM hermes_conv').get().n, 1);
});

test('desfazer um evento criado no Google Agenda apaga o evento lá', async () => {
  const { agenteDados } = await import('../../src/agente.js');
  const DB = banco(), apagados = [];
  DB.raw.exec("INSERT INTO agente_log (n, at, mod, item_id, acao) VALUES (7, 1, 'gcal', 'ev1', 'criar')");
  const u = new URL('https://x/api/agente/desfazer/7');
  const r = await agenteDados(new Request(u, { method: 'POST' }), { DB }, u, { gcalTool: async (_, t, a) => { apagados.push([t, a.eventId]); } });
  assert.equal(r.status, 200);
  assert.deepEqual(apagados, [['delete_event', 'ev1']]);
  assert.equal(DB.raw.prepare('SELECT desfeito FROM agente_log WHERE n = 7').get().desfeito, 1);
});

/* ---------- duas vozes, cada uma com o seu modelo ---------- */
const ASSINATURA = 'claude-subscription-directsdk-experimental';
const conta = (model, models) => ({ model, providers: [{ slug: ASSINATURA, authenticated: true, models }] });
function duasVozes() {
  const DB = banco(), envios = [], linhas = { rami: [], hermes: [], antigas: [] };
  DB.raw.exec("INSERT INTO hermes_conv (id, title, created, updated) VALUES ('conversa1', 'x', 1, 1)");
  const listas = { rami: conta('claude-sonnet-5-6[1m]', ['claude-sonnet-5-6[1m]', 'claude-haiku-5-5[1m]']), hermes: conta('claude-opus-5-6[1m]', ['claude-opus-5-6[1m]', 'claude-sonnet-5-6[1m]', 'claude-haiku-5-5[1m]']) };
  const env = { DB, HERMES_KEY: 'h', RAMI_KEY: 'r', HERMES: { fetch: async (u, o = {}) => {
    const cru = new URL(u).pathname, voz = cru.startsWith('/p/rami/') ? 'rami' : 'hermes', p = cru.replace(/^\/p\/rami/, '');
    assert.equal(new Headers(o.headers).get('authorization'), voz === 'rami' ? 'Bearer r' : 'Bearer h');
    if (p === '/api/model/options') return Response.json(listas[voz]);
    if (p === '/v1/runs') { envios.push({ voz, ...JSON.parse(o.body) }); return Response.json({ run_id: `run_teste${String(envios.length).padStart(4, '0')}` }); }
    if (p.endsWith('/messages')) return Response.json({ data: voz === 'rami' && !p.includes('_rami/') ? linhas.antigas : linhas[voz] });
    return Response.json({});
  } } };
  const api = async (m, p, b) => {
    const req = new Request('https://x/api/hermes/' + p, { method: m, ...(b ? { body: JSON.stringify(b) } : {}) });
    return (await hermesRoute(req, env, new URL(req.url))).json();
  };
  return { env, DB, envios, linhas, listas, api, falar: async para => { await api('POST', 'conversas/conversa1/enviar', { texto: 'oi', para }); return envios.at(-1); } };
}

test('cada voz usa o modelo que o dono escolheu para ela, e uma escolha não mexe na outra', async () => {
  const c = duasVozes();
  const { opcoes, preferencias } = await c.api('GET', 'preferencias');
  assert.deepEqual(preferencias.rami, { modelo: 'padrao', esforco: 'none' });
  assert.equal(opcoes.rami.modelos[0].raciocinio, undefined); // com duas vozes o esforço da Rami é o do perfil
  assert.equal(opcoes.rami.modelos[0].atual, 'Claude Sonnet 5.6');
  assert.equal(opcoes.claude.modelos[0].atual, 'Claude Opus 5.6');
  // sem escolha: cada perfil usa o seu padrão
  assert.equal((await c.falar('rami')).model, undefined);
  assert.equal((await c.falar('hermes')).model, undefined);
  await c.api('PUT', 'preferencias', { rami: { modelo: 'claude-haiku-5-5' } });
  const j = await c.api('PUT', 'preferencias', { claude: { modelo: 'claude-sonnet-5-6', esforco: 'low' } });
  assert.deepEqual([j.preferencias.rami.modelo, j.preferencias.claude.modelo], ['claude-haiku-5-5', 'claude-sonnet-5-6']);
  const r = await c.falar('rami'), h = await c.falar('hermes');
  assert.deepEqual([r.voz, r.model, r.provider, r.model_options], ['rami', 'claude-haiku-5-5[1m]', ASSINATURA, undefined]);
  assert.deepEqual([h.voz, h.model, h.provider, h.model_options], ['hermes', 'claude-sonnet-5-6[1m]', ASSINATURA, { reasoning: { effort: 'low' } }]);
  assert.match(h.instructions, /você é o Hermes/);
  assert.deepEqual([r.session_id, h.session_id], ['conversa1_rami', 'conversa1']); // sessões separadas: respondem ao mesmo tempo
  const modelos = c.DB.raw.prepare('SELECT modelo FROM hermes_runs ORDER BY rowid').all().map(x => x.modelo);
  assert.deepEqual(modelos, ['claude-sonnet-5-6', null, 'claude-haiku-5-5[1m]', 'claude-sonnet-5-6[1m]']);
});

test('a Rami só oferece o que o perfil dela tem; o que saiu da conta volta ao padrão', async () => {
  const c = duasVozes();
  const { opcoes } = await c.api('GET', 'preferencias');
  assert.ok(!opcoes.rami.modelos.some(m => m.id === 'claude-opus-5-6') && opcoes.claude.modelos.some(m => m.id === 'claude-opus-5-6'));
  assert.match(JSON.stringify(await c.api('PUT', 'preferencias', { rami: { modelo: 'claude-opus-5-6' } }).catch(e => e.message)), /inválido/);
  await c.api('PUT', 'preferencias', { rami: { modelo: 'claude-haiku-5-5' } });
  c.listas.rami = conta('claude-sonnet-5-6[1m]', ['claude-sonnet-5-6[1m]']);
  c.DB.raw.exec("UPDATE kv SET at = 0 WHERE k = 'hermes_modelos'");
  assert.equal((await c.api('GET', 'preferencias')).preferencias.rami.modelo, 'padrao');
});

test('trabalho simples vai de Sonnet, a menos que o dono tenha escolhido o modelo do Hermes', async () => {
  const { tocarFila } = await import('../../src/hermes.js');
  const c = duasVozes();
  await c.api('GET', 'preferencias');
  const novo = id => guardarTrabalho(c.env, id, 'conversa1', pedidoDoTrabalho({ titulo: id, objetivo: 'faça', nivel: 'simples' }));
  await novo('trab_a'); await tocarFila(c.env);
  assert.deepEqual([c.envios.at(-1).voz, c.envios.at(-1).model], ['hermes', 'claude-sonnet-5-6[1m]']);
  await c.api('PUT', 'preferencias', { claude: { modelo: 'claude-haiku-5-5' } });
  await novo('trab_b'); await tocarFila(c.env);
  assert.equal(c.envios.at(-1).model, 'claude-haiku-5-5[1m]');
});

test('no histórico cada fala diz de quem é, e Rami e Hermes seguidos não se juntam', async () => {
  const c = duasVozes();
  c.linhas.hermes = [{ id: 1, role: 'user', content: 'oi', timestamp: 10 }, { id: 2, role: 'assistant', content: 'Sou o Hermes.', timestamp: 11 }];
  c.linhas.rami = [{ id: 1, role: 'user', content: '[[app]] aviso', timestamp: 12 }, { id: 2, role: 'assistant', content: 'Sou a Rami.', timestamp: 13 }];
  const { mensagens } = await c.api('GET', 'conversas/conversa1/mensagens');
  assert.deepEqual(mensagens.map(m => m.com), ['hermes', 'hermes', 'rami']);
  assert.deepEqual(juntarTurnos(mensagens).map(m => m.texto), ['oi', 'Sou o Hermes.', 'Sou a Rami.']);
});

test('o que a Rami disse antes de ter sessão própria continua na tela e na memória dela', async () => {
  const c = duasVozes();
  c.linhas.antigas = [{ id: 1, role: 'user', content: 'meu gato é o Tofu', timestamp: 5 }, { id: 2, role: 'assistant', content: 'Anotado, Tofu.', timestamp: 6 }];
  c.linhas.rami = [{ id: 7, role: 'user', content: 'e agora?', timestamp: 9 }];
  const { mensagens } = await c.api('GET', 'conversas/conversa1/mensagens');
  assert.deepEqual(mensagens.map(m => [m.com, m.texto]), [['rami', 'meu gato é o Tofu'], ['rami', 'Anotado, Tofu.'], ['rami', 'e agora?']]);
  assert.match((await c.falar('rami')).instructions, /Dono: meu gato é o Tofu\nRami: Anotado, Tofu\./);
});

test('conversa em que a Rami usou o id do Hermes: ele recebe o próprio histórico, e só nela', async () => {
  const c = duasVozes();
  c.linhas.hermes = [
    { id: 1, role: 'user', content: 'monte a VM', timestamp: 5 }, { id: 2, role: 'assistant', content: 'Vou montar.', tool_calls: [], timestamp: 6 },
    { id: 3, role: 'tool', content: 'saída', timestamp: 7 }, { id: 4, role: 'assistant', content: 'Dois agentes trabalhando.', timestamp: 8 }];
  assert.equal((await c.falar('hermes')).conversation_history, undefined); // conversa nova: o Hermes usa o histórico dele
  c.linhas.antigas = [{ id: 1, role: 'user', content: 'meu gato é o Tofu', timestamp: 1 }];
  assert.equal((await c.falar('rami')).conversation_history, undefined);
  const h = await c.falar('hermes');
  assert.deepEqual(h.conversation_history, [{ role: 'user', content: 'monte a VM' }, { role: 'assistant', content: 'Vou montar.\n\nDois agentes trabalhando.' }]);
  assert.match(h.instructions, /meu gato é o Tofu/); // o que foi dito à Rami segue como contexto
  const teto = historicoParaEnvio([{ role: 'user', content: 'a'.repeat(50) }, { role: 'assistant', content: 'b'.repeat(50) }, { role: 'user', content: 'novo' }], 60);
  assert.deepEqual(teto.map(m => m.role), ['assistant', 'user']); // corta as mais antigas
});

test('a Rami responde no meio do trabalho do Hermes: a resposta dele não se parte', () => {
  const h = (o, em) => ({ papel: 'hermes', com: 'hermes', texto: '', ferramentas: [], em, ...o }), r = o => ({ com: 'rami', ferramentas: [], ...o });
  const l = juntarTurnos([
    { id: 1, papel: 'dono', com: 'hermes', texto: 'rode', em: 1000 }, h({ id: 2, ferramentas: ['terminal'], chamadas: [{ id: 'c', nome: 'terminal', fim: 15000 }] }, 2000),
    r({ id: 'r1', papel: 'dono', texto: '12x12?', em: 5000 }), r({ id: 'r2', papel: 'hermes', texto: '144', em: 6000 }), h({ id: 3, texto: 'Terminei.' }, 16000),
    r({ id: 'r3', papel: 'hermes', texto: 'Aviso.', em: 17000 }),
  ]);
  assert.deepEqual(l.map(m => [m.com, m.texto]), [['hermes', 'rode'], ['rami', '12x12?'], ['rami', '144'], ['hermes', 'Terminei.'], ['rami', 'Aviso.']]);
  assert.deepEqual([l[3].blocos.map(b => b.t), l[3].duracao, l[2].duracao], [['etapa', 'texto'], 15000, 1000]);
});

/* ---------- o dono fica sabendo: etapas quando pergunta, notícia quando termina ---------- */
test('com o app fechado, o cron fecha a execução da Rami (o Hermes responde com o id sem "rami" e a sessão dela)', async () => {
  for (const sessao of ['conversa1_rami', 'conversa1']) { // conversa1: execuções de antes da mv-v69
    const DB = banco();
    DB.raw.exec("INSERT INTO hermes_conv (id, title, created, updated) VALUES ('conversa1', 'x', 1, 1)");
    DB.raw.prepare("INSERT INTO hermes_runs (run_id, conv_id, created, texto, status, modo) VALUES ('run_rami_abcdef0123', 'conversa1', ?, 'oi', 'started', 'smart')").run(Date.now() - 5000);
    const env = { DB, HERMES_KEY: 'h', RAMI_KEY: 'r', HERMES: { fetch: async u => {
      assert.equal(new URL(u).pathname, '/p/rami/v1/runs/run_abcdef0123');
      return Response.json({ run_id: 'run_abcdef0123', session_id: sessao, status: 'completed', output: 'Oi!' });
    } } };
    const r = await acompanharEstela(env);
    assert.deepEqual([r.finalizados, r.erros], [1, 0]);
    assert.equal(DB.raw.prepare('SELECT status FROM hermes_runs').get().status, 'completed');
  }
});

test('execução de outra conversa continua recusada pelo cron', async () => {
  const DB = banco();
  DB.raw.exec("INSERT INTO hermes_conv (id, title, created, updated) VALUES ('conversa1', 'x', 1, 1)");
  DB.raw.prepare("INSERT INTO hermes_runs (run_id, conv_id, created, texto, status, modo) VALUES ('run_rami_abcdef0123', 'conversa1', ?, 'oi', 'started', 'smart')").run(Date.now());
  const env = { DB, HERMES_KEY: 'h', RAMI_KEY: 'r', HERMES: { fetch: async () => Response.json({ run_id: 'run_abcdef0123', session_id: 'outra1_rami', status: 'completed' }) } };
  assert.equal((await acompanharEstela(env)).erros, 1);
  assert.equal(DB.raw.prepare('SELECT fim FROM hermes_runs').get().fim, null);
});

test('a Rami não atendeu na hora da notícia: tenta de novo até conseguir, sem repetir', async () => {
  const c = cena();
  await c.novo('trab_a'); await c.tocar();
  c.runs[c.run('trab_a')] = { fim: true, status: 'completed', saida: 'feito' };
  const boa = c.acoes.avisar;
  c.acoes.avisar = async () => { throw new Error('fora do ar'); };
  await c.tocar();
  const aviso = () => c.env.DB.raw.prepare('SELECT aviso FROM hermes_trabalhos').get().aviso;
  assert.deepEqual([(await c.estados()).trab_a, aviso()], ['pronto', 'pendente']);
  c.acoes.avisar = boa;
  await tocarTrabalhos(c.env, c.acoes, Date.now() + 10e3); // cedo demais: não insiste em cima
  assert.equal(c.avisos.length, 0);
  await Promise.all([1, 2, 3].map(() => tocarTrabalhos(c.env, c.acoes, Date.now() + 60e3)));
  await tocarTrabalhos(c.env, c.acoes, Date.now() + 200e3);
  assert.deepEqual([c.avisos.length, aviso()], [1, 'escrevendo']); // começou, mas só vale depois de escrita
  c.runs.run_noticia_1 = { fim: true, status: 'completed', saida: 'Ficou pronto.' };
  await tocarTrabalhos(c.env, c.acoes, Date.now() + 210e3);
  assert.deepEqual([c.avisos.length, aviso()], [1, 'dado']);
  assert.equal(c.env.DB.raw.prepare('SELECT COUNT(*) n FROM hermes_recados').get().n, 0);
});

test('notícia que começou e falhou, ou saiu vazia, é tentada de novo; na terceira vez o servidor escreve, uma vez só', async () => {
  const c = cena(), db = c.env.DB.raw, t0 = Date.now(), linha = () => db.prepare('SELECT aviso, aviso_vezes AS v FROM hermes_trabalhos').get();
  await c.novo('trab_a'); await c.tocar();
  c.runs[c.run('trab_a')] = { fim: true, status: 'failed', erro: 'O site pediu login' };
  const passa = s => tocarTrabalhos(c.env, c.acoes, t0 + s * 1000);
  await passa(1);
  db.prepare("INSERT INTO hermes_runs (run_id, conv_id, created, status, fim) VALUES ('run_noticia_1', 'conversa1', 1, 'completed', 2)").run();
  c.runs.run_noticia_1 = { fim: true, status: 'completed', saida: '  ' }; await passa(9);
  assert.equal(db.prepare('SELECT status FROM hermes_runs').get().status, 'failed'); // vazia não notifica
  assert.deepEqual({ ...linha() }, { aviso: 'pendente', v: 1 });
  await passa(60); c.runs.run_noticia_2 = { fim: true, status: 'failed' }; await passa(68);
  await passa(120); assert.equal(c.avisos.length, 3); c.runs.run_noticia_3 = { fim: true, status: 'expired' };
  await Promise.all([passa(128), passa(128), passa(128)]); await passa(300);
  assert.equal(linha().aviso, 'reserva'); assert.equal(c.avisos.length, 3);
  const r = db.prepare('SELECT * FROM hermes_recados').all();
  assert.equal(r.length, 1); assert.match(r[0].texto, /O agente "trab_a" parou antes de terminar\.\n\nO site pediu login/); assert.equal(r[0].conv_id, 'conversa1');
});

test('notícia que nunca acaba de ser escrita é parada e o servidor escreve; com o Hermes fora do ar também', async () => {
  for (const fora of [false, true]) {
    const c = cena(), t0 = Date.now(), passa = s => tocarTrabalhos(c.env, c.acoes, t0 + s * 1000);
    await c.novo('trab_a'); await c.tocar(); c.runs[c.run('trab_a')] = { fim: true, status: 'completed', saida: 'Feito.' };
    await passa(1); if (fora) c.acoes.estado = async () => { throw new Error('fora'); };
    await passa(500); assert.equal(c.env.DB.raw.prepare('SELECT COUNT(*) n FROM hermes_recados').get().n, 0);
    await passa(602); await passa(700);
    assert.deepEqual([c.parados, c.env.DB.raw.prepare('SELECT texto FROM hermes_recados').all().map(x => x.texto)], [['run_noticia_1'], ['O agente "trab_a" terminou.\n\nFeito.']]);
  }
});

test('trabalho que nem começou também vira notícia, e o parado pelo dono não', async () => {
  const c = cena();
  c.acoes.comecar = async () => { throw new Error('O Hermes não aceitou.'); };
  await c.novo('trab_a'); await c.tocar();
  assert.deepEqual(c.avisos, [['conversa1', 'trab_a', 'falhou']]);
  const d = cena();
  await d.novo('trab_b'); await d.tocar();
  d.runs[d.run('trab_b')] = { fim: true, status: 'cancelled' };
  await d.tocar();
  assert.deepEqual([d.avisos.length, d.env.DB.raw.prepare('SELECT aviso FROM hermes_trabalhos').get().aviso], [0, null]);
});

test('etapas de um trabalho: lista, ações, última fala, sem segredo e com teto', () => {
  const h = (id, o) => ({ id, role: 'assistant', content: '', timestamp: id, ...o });
  const chama = (id, name, a) => ({ tool_calls: [{ id, function: { name, arguments: JSON.stringify(a) } }] });
  const msgs = limparMensagens([
    h(1, chama('a', 'todo_list', {})),
    { id: 2, role: 'tool', tool_call_id: 'a', timestamp: 2, content: JSON.stringify({ todos: [{ content: 'Achar a causa', status: 'completed' }, { content: 'Corrigir', status: 'in_progress' }, { content: 'Testar', status: 'pending' }] }) },
    h(3, { content: 'Achei a causa. ' + 'x'.repeat(900) }),
    h(4, chama('b', 'terminal', { command: 'npm test --token=abcdef123456' })),
  ]);
  const agora = 300e3;
  const l = linhaDoTrabalho({ conv_id: 't1', titulo: 'Avisos', estado: 'rodando', inicio: 0, aprovar: true }, detalheDoTrabalho(msgs), agora);
  assert.match(l, /"Avisos" \(em andamento há 5 min\)/);
  assert.match(l, /1 de 3/);
  assert.match(l, /feito: Achar a causa; agora: Corrigir; falta: Testar/);
  assert.match(l, /terminal: npm test --token=\*\*\*/);
  assert.match(l, /Achei a causa/);
  assert.match(l, /aprovação/);
  assert.ok(!l.includes('abcdef123456') && l.length < 2000);
});

test('pergunta à Rami no meio do trabalho: as etapas lidas na hora vão junto; se ele acabou de terminar, a notícia vai antes', async () => {
  const c = duasVozes();
  await guardarTrabalho(c.env, 'trab_a', 'conversa1', pedidoDoTrabalho({ titulo: 'Arrumar o chat', objetivo: 'faça', nivel: 'simples' }));
  await guardarTrabalho(c.env, 'trab_b', 'conversa2', pedidoDoTrabalho({ titulo: 'De outra conversa', objetivo: 'faça', nivel: 'simples' }));
  let status = 'running';
  const antes = c.env.HERMES.fetch;
  c.env.HERMES.fetch = async (u, o) => (/^\/v1\/runs\/run_teste/.test(new URL(u).pathname) ? Response.json({ status, output: 'Chat arrumado.' }) : antes(u, o));
  c.linhas.hermes = [{ id: 1, role: 'assistant', content: 'Estou trocando o seletor.', timestamp: Date.now() / 1000 }];
  await tocarFila(c.env);
  const p = await c.falar('rami');
  assert.match(p.instructions, /"Arrumar o chat" \(em andamento/);
  assert.match(p.instructions, /Estou trocando o seletor\./);
  assert.match(p.instructions, /"De outra conversa" \(em andamento.*outra conversa/);
  status = 'completed';
  const n = c.envios.length;
  await c.falar('rami');
  const novos = c.envios.slice(n).filter(e => e.session_id === 'conversa1_rami');
  assert.match(novos[0].input, /^\[\[app\]\] O trabalho "Arrumar o chat" terminou/);
  assert.equal(novos[1].input, 'oi');
  assert.match(novos[1].instructions, /"Arrumar o chat" \(pronto/);
  assert.equal(novos.length, 2);
});
