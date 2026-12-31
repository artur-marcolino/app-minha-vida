// A limpeza das conversas de agentes (servidor/limpeza.mjs) contra o servidor de verdade, com um Hermes e um painel de mentira, em arquivos que somem no fim.
// Cada trava é tentada de verdade. O Hermes real, com uma cópia do banco dele, está em ferramentas/prova-limpeza.mjs.
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { existsSync, mkdtempSync, readFileSync, rmSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { DatabaseSync } from 'node:sqlite';
import { COMECA, INTERVALO, POR_RODADA } from '../../servidor/limpeza.mjs';
import { cena } from './controle-cena.mjs';

const DIA = 864e5, HOJE = COMECA + DIA, local = t => new Intl.DateTimeFormat('sv-SE', { timeZone: 'America/Sao_Paulo', dateStyle: 'short', timeStyle: 'medium' }).format(t).replace(' ', 'T');
async function casa(t, { agora = HOJE } = {}) {
  const d = mkdtempSync(join(tmpdir(), 'limpeza-')); t.after(() => rmSync(d, { recursive: true, force: true }));
  const H = new DatabaseSync(join(d, 'state.db')), P = new DatabaseSync(join(d, 'painel.sqlite'));
  H.exec(`CREATE TABLE sessions (id TEXT PRIMARY KEY, source TEXT, model_config TEXT, parent_session_id TEXT, started_at REAL, ended_at REAL, last_activity_at REAL, pinned INTEGER DEFAULT 0, message_count INTEGER DEFAULT 2, tool_call_count INTEGER DEFAULT 3, input_tokens INTEGER DEFAULT 10, output_tokens INTEGER DEFAULT 20, cache_read_tokens INTEGER DEFAULT 30, cache_write_tokens INTEGER DEFAULT 40, api_call_count INTEGER DEFAULT 5, estimated_cost_usd REAL DEFAULT 1.5);
    CREATE TABLE messages (id INTEGER PRIMARY KEY, session_id TEXT, role TEXT, content TEXT, timestamp REAL); CREATE TABLE session_admissions (target_session_id TEXT, status TEXT); CREATE TABLE session_model_usage (session_id TEXT, task TEXT, estimated_cost_usd REAL)`);
  P.exec(`CREATE TABLE saude_da_fonte (id TEXT PRIMARY KEY, lida_em TEXT, erro TEXT); CREATE TABLE amostra (quando TEXT, nome TEXT, valor REAL); CREATE TABLE conserto_medido (conserto_id TEXT, lado TEXT, veredito TEXT); CREATE TABLE agente (id TEXT PRIMARY KEY, estado TEXT, terminou TEXT);
    CREATE TABLE sessao (id TEXT PRIMARY KEY, entrada, saida, cache_lido, cache_escrito, custo, chamadas_ia, chamadas); CREATE TABLE conta_fechada (sessao_id TEXT PRIMARY KEY, custo REAL); CREATE TABLE gasto (sessao_id TEXT, fase TEXT, parte TEXT, us REAL)`);
  for (const f of ['aplicativo', 'hermes', 'tokens', 'git_do_app']) P.prepare('INSERT INTO saude_da_fonte VALUES (?, ?, NULL)').run(f, local(agora - 36e5)); P.prepare("INSERT INTO amostra VALUES (?, 'agentes_fora_do_hermes', 0)").run(local(agora - 36e5)); P.exec("INSERT INTO conserto_medido VALUES ('ordem', 'depois', 'funcionou')");
  const c = await cena(t, { MV_HERMES_BANCO: join(d, 'state.db'), MV_PAINEL_BANCO: join(d, 'painel.sqlite') }); let relogio = agora; c.env.relogio = () => relogio; c.env.respiroDaLimpeza = 5; const apagadas = [], como = { apaga: null }, antes = c.env.HERMES.fetch;
  c.env.HERMES.fetch = async (u, o = {}) => {
    const id = new URL(u).pathname.match(/^\/api\/sessions\/([^/]+)$/)?.[1]; if (!id) return antes(u, o); const ha = H.prepare('SELECT 1 FROM sessions WHERE id = ?').get(id);
    if (o.method !== 'DELETE') return Response.json({}, { status: ha ? 200 : 404 }); await como.meio?.(id); if (como.apaga) return como.apaga(id); if (!ha) return Response.json({}, { status: 404 });
    apagadas.push(id); for (const f of H.prepare('SELECT id FROM sessions WHERE id = ?1 OR parent_session_id = ?1').all(id)) { H.prepare('DELETE FROM messages WHERE session_id = ?').run(f.id); H.prepare('DELETE FROM sessions WHERE id = ?').run(f.id); } return Response.json({ deleted: true });
  };
  const sessao = (id, fim, o = {}) => { const x = { source: 'api_server', pai: null, de: null, ...o };
    H.prepare('INSERT INTO sessions (id, source, model_config, parent_session_id, started_at, ended_at, last_activity_at) VALUES (?, ?, ?, ?, ?, ?, ?)').run(id, x.source, JSON.stringify(x.de ? { _delegate_from: x.de } : {}), x.pai, (fim - 36e5) / 1000, x.source === 'subagent' ? fim / 1000 : null, fim / 1000);
    H.prepare("INSERT INTO messages (session_id, role, content, timestamp) VALUES (?1, 'user', 'faça', ?2), (?1, 'assistant', 'Fiz tudo de ' || ?1, ?2)").run(id, fim / 1000); H.prepare("INSERT INTO session_model_usage VALUES (?, 'title', .01)").run(id);
    P.prepare('INSERT INTO sessao VALUES (?, 10, 20, 30, 40, 1.5, 5, 3)').run(id); P.prepare('INSERT INTO conta_fechada VALUES (?, 1.5)').run(id); P.prepare("INSERT INTO gasto VALUES (?1, 'reler', 'x', 1.5), (?1, 'apoio', 'title', .01)").run(id); };
  const conversa = (id, em, titulo = id) => { c.db.prepare('INSERT INTO hermes_conv (id, title, created, updated) VALUES (?, ?, ?, ?)').run(id, titulo, em, em); };
  conversa('conversa_dele', 1000, 'A conversa dele'); sessao('conversa_dele', 1e12);
  const agente = (id, dias = 8, o = {}) => { const fim = agora - dias * DIA, x = { estado: 'pronto', aviso: 'dado', resultado: 'Resultado de ' + id, ...o }; conversa(id, fim); sessao(id, fim);
    c.db.prepare('INSERT INTO hermes_trabalhos (conv_id, pai, titulo, pedido, estado, criado, inicio, fim, resultado, aviso, modelo) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)').run(id, 'conversa_dele', 'Agente ' + id, 'Pedido de ' + id, x.estado, fim - 36e5, fim - 36e5, ['fila', 'rodando'].includes(x.estado) ? null : fim, x.resultado, x.aviso, 'claude-opus-5-6'); P.prepare('INSERT INTO agente VALUES (?, ?, ?)').run(id, x.estado, local(fim)); return id; };
  const linha = id => c.db.prepare('SELECT * FROM hermes_trabalhos WHERE conv_id = ?').get(id), fica = id => { const { geral, lista } = c.env.limpeza.examinar({ so: id }); return geral || lista[0]?.fica; };
  return { c, d, H, P, como, apagadas, sessao, conversa, agente, linha, fica, ha: id => !!H.prepare('SELECT 1 FROM sessions WHERE id = ?').get(id), vai: ms => { relogio += ms; }, tocar: () => c.env.limpeza.tocar(), sql: q => c.db.exec(q) };
}

test('sai a conversa; ficam título, pedido, resultado, arquivo dele e a conversa de origem; quem sabe disso é a tela, a Rami e o registro', async t => {
  const f = await casa(t), id = f.agente('agente_velho'); f.sessao('ajudante_1', HOJE - 8 * DIA, { source: 'subagent', pai: id, de: id });
  f.c.db.prepare("INSERT INTO hermes_arq (id, conv_id, nome, tipo, tamanho, origem, criado) VALUES ('arq_do_agente', 'conversa_dele', 'g.png', 'image/png', 1, 'hermes', 1), ('arq_no_agente', ?, 'h.png', 'image/png', 1, 'hermes', 1)").run(id);
  assert.equal(await f.tocar(), 1); assert.deepEqual([f.ha(id), f.ha('ajudante_1'), f.ha('conversa_dele')], [false, false, true]); assert.equal(f.linha(id).limpo, HOJE); assert.equal(f.linha(id).limpando, null);
  const a = (await f.c.agente('GET', '/trabalhos/' + id)).j.agente; assert.deepEqual([a.titulo, a.pedido, a.limpo], ['Agente ' + id, 'Pedido de ' + id, HOJE]); assert.match(a.resultado, /^Resultado de agente_velho\n\nA conversa deste agente foi limpa em 05\/01\/2027, 7 dias depois do fim\. Ficaram o pedido e o resultado\.$/);
  const m = (await f.c.api('GET', `/hermes/conversas/${id}/mensagens`)).j; assert.deepEqual(m.mensagens.map(x => [x.papel, x.texto.slice(0, 27)]), [['dono', 'Pedido de agente_velho'], ['hermes', 'Resultado de agente_velho'], ['sistema', 'A conversa deste agente foi']]); assert.equal(m.conversa.pai, 'conversa_dele');
  const l = (await f.c.api('GET', '/hermes/agentes')).j.agentes.find(x => x.id === id); assert.equal(l.resultado, 'Resultado de ' + id); assert.equal(l.limpo, HOJE);
  await f.c.api('POST', '/hermes/conversas', { titulo: 'Nova' }); assert.equal(f.c.db.prepare('SELECT COUNT(*) AS n FROM hermes_arq').get().n, 2); // a faxina de arquivos sem conversa não leva nada
  const r = JSON.parse(readFileSync(join(f.c.pasta, 'limpeza.jsonl'), 'utf8')); assert.deepEqual([r.id, r.titulo, r.ajudantes, r.mensagens, r.custo], [id, 'Agente ' + id, ['ajudante_1'], 4, 3]);
  // falar com ele de novo: resposta clara, nada vai ao Hermes, nada muda
  const n = f.c.h.runs.size; for (const r of [await f.c.agente('POST', `/trabalhos/${id}/corrigir`, { texto: 'mais' }), await f.c.agente('POST', `/trabalhos/${id}/corrigir`, { texto: 'mais', modelo: 'opus' }), await f.c.agente('POST', `/trabalhos/${id}/corrigir`, { texto: 'mais', raciocinio: 'muito-alto', porque: 'motivo bom' }), await f.c.api('POST', `/hermes/agentes/${id}/corrigir`, { texto: 'mais' }), await f.c.api('POST', `/hermes/conversas/${id}/enviar`, { texto: 'oi', modoDaConversa: true })]) { assert.equal(r.status, 409); assert.match(r.j.error.message, /foi limpa em 05\/01\/2027.*é preciso abrir outro agente/); }
  assert.equal(f.c.h.runs.size, n); assert.deepEqual([f.linha(id).estado, f.linha(id).nivel, f.c.db.prepare('SELECT COUNT(*) AS n FROM controle_pedidos').get().n], ['pronto', 'dificil', 0]); assert.deepEqual((await f.c.api('GET', `/hermes/conversas/${id}/subagentes`)).j, { abertas: [], run_id: null });
  assert.equal(await f.tocar(), 0); f.vai(INTERVALO); assert.equal(await f.tocar(), 0); assert.deepEqual(f.apagadas, [id]);
});

test('a conversa dele nunca sai, nem velha, nem posta à força na lista de agentes, nem ligada a um agente', async t => {
  const f = await casa(t); f.agente('agente_1', 3); assert.equal(await f.tocar(), 0); assert.equal(f.fica('conversa_dele'), undefined); // não está em hermes_trabalhos: nem entra na conta
  // o pior caso: alguém registra a conversa dele como se fosse um agente que terminou há um mês
  f.c.db.prepare("INSERT INTO hermes_trabalhos (conv_id, pai, titulo, pedido, estado, criado, fim, aviso) VALUES ('conversa_dele', 'x', 'dele', 'p', 'pronto', 1, 2, 'dado')").run(); f.P.prepare("INSERT INTO agente VALUES ('conversa_dele', 'pronto', ?)").run(local(2)); f.vai(INTERVALO);
  assert.match(f.fica('conversa_dele'), /é uma conversa do dono/); assert.equal(await f.tocar(), 0);
  f.sql("DELETE FROM hermes_trabalhos WHERE conv_id = 'conversa_dele'");
  f.conversa('oficina_x', 5); f.sessao('oficina_x', 1e12); f.sql("INSERT INTO kv (k, v, at) VALUES ('oficina_conversa', 'oficina_x', 1)"); f.c.db.prepare("INSERT INTO hermes_trabalhos (conv_id, pai, titulo, pedido, estado, criado, fim) VALUES ('oficina_x', 'y', 'o', 'p', 'pronto', 1, 2)").run(); f.P.prepare("INSERT INTO agente VALUES ('oficina_x', 'pronto', ?)").run(local(2)); assert.match(f.fica('oficina_x'), /é uma conversa do dono/);
  // uma conversa dele pendurada na sessão do agente (bifurcada) segura o agente
  const id = f.agente('agente_2'); f.sessao('outra_dele', 1e12, { pai: id }); f.conversa('outra_dele', 9); assert.match(f.fica(id), /não é de ajudante/);
  f.H.exec("UPDATE sessions SET source = 'subagent', ended_at = 1, model_config = json_object('_delegate_from', 'agente_2') WHERE id = 'outra_dele'"); assert.match(f.fica(id), /não é de ajudante/); // mesmo vestida de ajudante
  f.vai(INTERVALO); assert.equal(await f.tocar(), 0); assert.deepEqual(f.apagadas, []);
});

test('cada motivo para ficar', async t => {
  const f = await casa(t), casos = [
    [/menos de 7 dias/, 6.99, {}], [/ainda trabalha/, 9, { estado: 'fila', aviso: null }], [/ainda trabalha/, 9, { estado: 'rodando', aviso: null }],
    ...['pendente', 'enviando', 'escrevendo', 'coisa nova'].map(aviso => [/notícia dele/, 9, { aviso }]),
    [/menos de 7 dias/, 9, {}, id => f.c.db.prepare('UPDATE hermes_conv SET updated = ? WHERE id = ?').run(HOJE - DIA, id)], // ele escreveu ali depois
    [/menos de 7 dias/, 9, {}, id => f.c.db.prepare("INSERT INTO hermes_runs (run_id, conv_id, created, fim) VALUES ('run_a1', ?, ?, ?)").run(id, HOJE - 2 * DIA, HOJE - 2 * DIA)],
    [/esperando o OK/, 9, {}, id => f.c.db.prepare("INSERT INTO hermes_runs (run_id, conv_id, created, status) VALUES ('run_a2', ?, 5, 'waiting_for_approval')").run(id)],
    [/correção esperando/, 9, {}, id => f.c.db.prepare("UPDATE hermes_trabalhos SET retomar = 'x' WHERE conv_id = ?").run(id)],
    [/já não está no Hermes/, 9, {}, id => f.H.prepare('DELETE FROM sessions WHERE id = ?').run(id)], [/não parece a de um agente/, 9, {}, id => f.H.prepare("UPDATE sessions SET source = 'local' WHERE id = ?").run(id)], [/não parece a de um agente/, 9, {}, id => f.H.prepare('UPDATE sessions SET pinned = 1 WHERE id = ?').run(id)],
    [/menos de 7 dias/, 9, {}, id => f.H.prepare("INSERT INTO messages (session_id, role, content, timestamp) VALUES (?, 'user', 'x', ?)").run(id, (HOJE - DIA) / 1000)],
    [/ajudante dele ainda não encerrou/, 9, {}, id => { f.sessao('aj_' + id, HOJE - 9 * DIA, { source: 'subagent', pai: id, de: id }); f.H.prepare('UPDATE sessions SET ended_at = NULL WHERE id = ?').run('aj_' + id); }],
    [/menos de 7 dias/, 9, {}, id => f.sessao('aj_' + id, HOJE - DIA, { source: 'subagent', pai: id, de: id })], [/não é de ajudante/, 9, {}, id => f.sessao('aj_' + id, HOJE - 9 * DIA, { source: 'subagent', pai: id })],
    [/trabalho aberto/, 9, {}, id => f.H.prepare("INSERT INTO session_admissions VALUES (?, 'unknown')").run(id)],
    [/não tem este agente/, 9, {}, id => f.P.prepare('DELETE FROM agente WHERE id = ?').run(id)], [/não tem este agente/, 9, {}, id => f.P.prepare("UPDATE agente SET terminou = '2026-12-01T00:00:00' WHERE id = ?").run(id)],
    [/não tem os números/, 9, {}, id => f.P.prepare('DELETE FROM sessao WHERE id = ?').run(id)], [/não tem os números/, 9, {}, id => { f.sessao('aj_' + id, HOJE - 9 * DIA, { source: 'subagent', pai: id, de: id }); f.P.prepare('DELETE FROM sessao WHERE id = ?').run('aj_' + id); }],
    [/não batem/, 9, {}, id => f.P.prepare('UPDATE sessao SET saida = 19 WHERE id = ?').run(id)], [/não batem/, 9, {}, id => f.P.prepare('UPDATE sessao SET custo = 1.4 WHERE id = ?').run(id)],
    [/não repartiu/, 9, {}, id => f.P.prepare('DELETE FROM conta_fechada WHERE sessao_id = ?').run(id)], [/não repartiu/, 9, {}, id => f.P.prepare("DELETE FROM gasto WHERE sessao_id = ? AND fase = 'reler'").run(id)], [/gasto de apoio/, 9, {}, id => f.P.prepare("DELETE FROM gasto WHERE sessao_id = ? AND fase = 'apoio'").run(id)],
  ];
  for (const [i, [motivo, dias, o, mexe]] of casos.entries()) { const id = f.agente('caso_' + i, dias, o); mexe?.(id); assert.match(f.fica(id), motivo, `caso ${i}`); }
  for (const { name } of f.c.db.prepare("SELECT name FROM sqlite_master WHERE type = 'trigger' AND tbl_name LIKE 'oficina%'").all()) f.sql(`DROP TRIGGER ${name}`); // as travas da oficina têm o teste delas: aqui só interessa o estado
  f.sql('PRAGMA foreign_keys = OFF');
  const enche = (tab, por) => { const l = f.c.db.prepare(`PRAGMA table_info(${tab})`).all().filter(c => c.name in por || ((c.notnull || c.pk) && c.dflt_value == null)); f.c.db.prepare(`INSERT INTO ${tab} (${l.map(c => c.name).join()}) VALUES (${l.map(() => '?').join()})`).run(...l.map(c => por[c.name] ?? (c.type === 'INTEGER' ? 1 : c.type === 'REAL' ? .5 : '[]'))); };
  enche('oficina_propostas', { id: 'p', rodada: 'r', modo: 'noite', classe: 'ok' }); const of = f.agente('da_oficina'); enche('oficina_preparos', { crivo: 'c', proposta: 'p', agente: of, fim: 5 });
  assert.match(f.fica(of), /oficina noturna/); f.sql('UPDATE oficina_propostas SET aplicada = 5'); assert.match(f.fica(of), /oficina noturna/); f.sql('UPDATE oficina_propostas SET medido = 6'); assert.equal(f.fica(of), ''); f.sql('UPDATE oficina_propostas SET aplicada = NULL, medido = NULL'); f.c.db.prepare('UPDATE oficina_preparos SET encerrado = ?').run(HOJE - DIA); assert.match(f.fica(of), /oficina noturna/); f.c.db.prepare('UPDATE oficina_preparos SET encerrado = ?').run(HOJE - 8 * DIA); assert.equal(f.fica(of), '');
  assert.equal(await f.tocar(), 1); assert.deepEqual(f.apagadas, [of]);
});

test('só começa na data, desliga no ajuste, e para enquanto o painel não guarda ou a medição não fecha', async t => {
  const cedo = await casa(t, { agora: COMECA - 6e4 }); cedo.agente('agente_1', 30); assert.equal(cedo.fica('agente_1'), ''); assert.equal(await cedo.tocar(), 0); cedo.vai(6e4); assert.equal(await cedo.tocar(), 1);
  const f = await casa(t); f.agente('agente_1', 30); const nada = async m => { f.vai(INTERVALO); assert.equal(await f.tocar(), 0, m); };
  assert.equal((await f.c.por('app.limpeza', 'nunca')).status, 200); await nada('desligada'); assert.equal((await f.c.por('app.limpeza', '7')).status, 409); assert.equal((await f.c.por('app.limpeza', '7', { confirmado: true })).status, 200);
  f.c.h.pausa = { em: 1 }; await nada('tudo pausado'); f.c.h.pausa = null;
  f.P.exec("UPDATE conserto_medido SET veredito = 'medindo'"); assert.match(f.fica('agente_1'), /ainda não fechou/); await nada('medindo'); f.P.exec("UPDATE conserto_medido SET veredito = 'nao_da_para_dizer'");
  f.P.exec("DELETE FROM amostra"); assert.match(f.fica('agente_1'), /ainda não sabe guardar/); await nada('painel antigo'); f.P.prepare("INSERT INTO amostra VALUES (?, 'agentes_fora_do_hermes', 0)").run(local(HOJE));
  f.P.exec("UPDATE saude_da_fonte SET erro = 'x' WHERE id = 'tokens'"); assert.match(f.fica('agente_1'), /"tokens"/); await nada('fonte com erro'); f.P.prepare("UPDATE saude_da_fonte SET erro = NULL, lida_em = ? WHERE id = 'tokens'").run(local(HOJE - DIA)); await nada('painel parado'); f.P.prepare('UPDATE saude_da_fonte SET lida_em = ?').run(local(HOJE));
  f.vai(INTERVALO); assert.equal(await f.tocar(), 1);
});

test('poucas por rodada, da mais antiga para a mais nova, e nunca duas rodadas juntas', async t => {
  const f = await casa(t); for (let i = 1; i <= POR_RODADA + 2; i++) f.agente('agente_' + i, 20 - i); const [x, y] = await Promise.all([f.tocar(), f.tocar()]); assert.deepEqual([x, y].sort(), [0, POR_RODADA]); assert.deepEqual(f.apagadas, ['agente_1', 'agente_2', 'agente_3', 'agente_4']);
  f.vai(60e3); assert.equal(await f.tocar(), 0); f.vai(INTERVALO); assert.equal(await f.tocar(), 2);
});

test('o Hermes recusou, caiu ou não respondeu: nada se perde, e a próxima rodada acerta', async t => {
  const f = await casa(t); f.agente('agente_1'); f.como.apaga = () => Response.json({}, { status: 409 }); assert.equal(await f.tocar(), 0); assert.deepEqual([f.linha('agente_1').limpo, f.linha('agente_1').limpando, f.ha('agente_1')], [null, null, true]);
  f.como.apaga = null; f.vai(INTERVALO); assert.equal(await f.tocar(), 0); f.vai(6 * 36e5); f.P.prepare('UPDATE saude_da_fonte SET lida_em = ?').run(local(HOJE + 6 * 36e5)); f.P.prepare('UPDATE amostra SET quando = ?').run(local(HOJE + 6 * 36e5)); // recusado, só tenta de novo depois de 6 horas
  f.como.apaga = id => { f.H.prepare('DELETE FROM sessions WHERE id = ?').run(id); throw new Error('caiu depois de apagar'); }; f.vai(INTERVALO); assert.equal(await f.tocar(), 0); assert.equal(f.linha('agente_1').limpo, null); assert.ok(f.linha('agente_1').limpando);
  assert.match((await f.c.agente('POST', '/trabalhos/agente_1/corrigir', { texto: 'x' })).j.error.message, /está sendo limpa agora/);
  f.como.apaga = null; f.vai(INTERVALO); await f.tocar(); assert.ok(f.linha('agente_1').limpo); assert.equal(f.linha('agente_1').limpando, null);
  f.agente('agente_2'); f.como.apaga = () => { throw new Error('caiu antes'); }; f.vai(INTERVALO); await f.tocar(); assert.ok(f.linha('agente_2').limpando); f.como.apaga = null; f.vai(INTERVALO); await f.tocar(); assert.equal(f.ha('agente_2'), false); assert.ok(f.linha('agente_2').limpo); // ainda estava lá: solta e apaga na mesma rodada
});

test('retomado recomeça a conta; correção que chega no meio do pedido de apagar é recusada, e não perdida em silêncio', async t => {
  const f = await casa(t), id = f.agente('agente_1'); assert.equal((await f.c.agente('POST', `/trabalhos/${id}/corrigir`, { texto: 'volta' })).status, 200); assert.match(f.fica(id), /ainda trabalha/); assert.equal(await f.tocar(), 0); assert.ok(f.ha(id));
  f.agente('agente_2'); let r; f.como.meio = async () => { r = await f.c.agente('POST', '/trabalhos/agente_2/corrigir', { texto: 'volta' }); }; f.vai(INTERVALO); assert.equal(await f.tocar(), 1); assert.equal(r.status, 409); assert.match(r.j.error.message, /está sendo limpa agora/); assert.equal(f.linha('agente_2').estado, 'pronto');
});

test('quem foi parado sem resultado, ou teve o resultado cortado, fica com a última fala dele', async t => {
  const f = await casa(t), longo = 'Começo do resultado. '.repeat(600), a = f.agente('parado', 9, { estado: 'parado', aviso: null, resultado: null }), b = f.agente('cortado', 9, { resultado: longo.slice(0, 6000) });
  f.H.prepare("UPDATE messages SET content = ? WHERE session_id = 'cortado' AND role = 'assistant'").run(longo); assert.equal(await f.tocar(), 2);
  assert.equal(f.linha(a).resultado, 'Foi parado antes de terminar. A última coisa que ele escreveu:\n\nFiz tudo de parado'); assert.equal(f.linha(b).resultado, longo.trim()); assert.equal(f.linha(a).estado, 'parado');
  assert.ok(existsSync(join(f.c.pasta, 'limpeza.jsonl')));
});

test('ele escreve, ou a Rami corrige, enquanto a limpeza passa: a conversa fica, e a mensagem chega', async t => {
  const f = await casa(t), H = f.c.env.HERMES, antes = H.fetch; f.agente('agente_1'); f.agente('agente_2'); let vezes = 0;
  const noMeio = async pedido => { let tocou = 0; H.fetch = async (u, o = {}) => { if (o.method !== 'DELETE' && !tocou++) { f.vai(INTERVALO); vezes += await f.tocar(); } return antes(u, o); }; const r = await pedido(); H.fetch = antes; assert.ok(tocou, 'a limpeza passou no meio'); return r; };
  f.sql("UPDATE hermes_trabalhos SET limpando = NULL, fim = fim + 0"); const so = id => f.c.db.prepare("UPDATE hermes_trabalhos SET aviso = CASE WHEN conv_id = ? THEN 'dado' ELSE 'pendente' END").run(id);
  so('agente_1'); assert.equal((await noMeio(() => f.c.api('POST', '/hermes/conversas/agente_1/enviar', { texto: 'oi', modoDaConversa: true }))).status, 202); assert.ok(f.ha('agente_1'));
  so('agente_2'); assert.equal((await noMeio(() => f.c.agente('POST', '/trabalhos/agente_2/corrigir', { texto: 'volta' }))).status, 200); assert.ok(f.ha('agente_2')); assert.equal(vezes, 0); assert.deepEqual(f.apagadas, []);
  so('agente_1'); f.vai(INTERVALO); assert.match(f.fica('agente_1'), /menos de 7 dias|resposta aberta/); // quem ele chamou recomeça a conta
});

test('erro do Hermes depois de apagar: a marca fica, a rodada seguinte descobre, registra e a tela diz', async t => {
  const f = await casa(t); f.agente('agente_1'); f.como.apaga = id => { f.H.prepare('DELETE FROM sessions WHERE id = ?').run(id); return Response.json({}, { status: 500 }); };
  assert.equal(await f.tocar(), 0); assert.ok(f.linha('agente_1').limpando); f.vai(6e4); await f.tocar(); assert.ok(f.linha('agente_1').limpo); assert.equal(f.linha('agente_1').limpando, null);
  assert.match(readFileSync(join(f.c.pasta, 'limpeza.jsonl'), 'utf8'), /"id":"agente_1".*já não estava no Hermes/); assert.equal((await f.c.agente('POST', '/trabalhos/agente_1/corrigir', { texto: 'x' })).status, 409);
  // erro antes de apagar: solta, e não insiste antes de 6 horas
  f.agente('agente_2'); let n = 0; f.como.apaga = () => { n++; return Response.json({}, { status: 500 }); }; f.vai(INTERVALO); await f.tocar(); for (let i = 0; i < 5; i++) { f.vai(INTERVALO); await f.tocar(); } assert.equal(n, 1); assert.equal(f.linha('agente_2').limpando, null); assert.ok(f.ha('agente_2'));
});

test('desligar vale na hora, também no meio da rodada, e não prende um agente que ficou marcado', async t => {
  const f = await casa(t); for (let i = 1; i <= 4; i++) f.agente('agente_' + i, 20 - i); f.como.meio = async () => { f.como.meio = null; await f.c.por('app.limpeza', 'nunca'); };
  assert.equal(await f.tocar(), 1); assert.deepEqual(f.apagadas, ['agente_1']); f.vai(INTERVALO); assert.equal(await f.tocar(), 0);
  f.c.db.prepare('UPDATE hermes_trabalhos SET limpando = 5 WHERE conv_id = ?').run('agente_2'); f.vai(6e4); await f.tocar(); assert.equal(f.linha('agente_2').limpando, null); assert.equal((await f.c.agente('POST', '/trabalhos/agente_2/corrigir', { texto: 'volta' })).status, 200);
});

test('o pedido de apagar que ainda anda no Hermes: a marca não sai antes de 5 minutos, e ninguém retoma o agente nesse meio-tempo', async t => {
  const f = await casa(t); f.agente('agente_1'); let termina; f.como.apaga = id => { termina = () => f.H.prepare('DELETE FROM sessions WHERE id = ?').run(id); throw new Error('a conexão caiu, o Hermes não'); };
  await f.tocar(); f.vai(5e3); await f.tocar(); f.vai(6e4); await f.tocar(); assert.ok(f.linha('agente_1').limpando); assert.equal((await f.c.agente('POST', '/trabalhos/agente_1/corrigir', { texto: 'x' })).status, 409);
  termina(); f.vai(6e4); await f.tocar(); assert.ok(f.linha('agente_1').limpo); assert.equal(f.linha('agente_1').limpando, null);
});

test('servidor desligando: a rodada não começa outra conversa', async t => {
  const f = await casa(t); for (let i = 1; i <= 3; i++) f.agente('agente_' + i, 20 - i); f.como.meio = async () => { f.c.env.limpeza.parada = true; }; assert.equal(await f.tocar(), 1); assert.deepEqual(f.apagadas, ['agente_1']);
});
