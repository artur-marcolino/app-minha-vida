// Controle, partes 1 e 2: o endereço único de ajuste, o histórico com autoria, desfazer e o pedido da Rami, pela porta de verdade do servidor.
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { cena } from './controle-cena.mjs';
import { AJUSTES, CHAVES_DOS_AJUSTES } from '../../src/controle/catalogo.js';
import { AVANCADAS, permitida } from '../../src/controle/chaves.js';

/* ---------- parte 1 ---------- */
test('só a sessão do dono entra: sem cookie, com o token da Rami ou vindo de outro site, nada', async t => {
  const c = await cena(t), rotas = [['GET', ''], ['GET', '/historico'], ['PUT', '/ajuste/approvals.mode', { valor: 'yolo', confirmado: true }], ['POST', '/pausa', { ligar: true }], ['POST', '/reinicio', { quando: 'agora', confirmado: true }], ['POST', '/pedidos/aj_0000000000000000', { resposta: 'sim' }]];
  for (const [m, p, b] of rotas) {
    assert.equal((await c.ctl(m, p, b, { cookie: '' })).status, 401, m + p);
    assert.equal((await c.ctl(m, p, b, { cookie: '', authorization: 'Bearer token-do-agente-de-teste' })).status, 401, 'token ' + m + p);
    if (m !== 'GET') assert.equal((await c.ctl(m, p, b, { origin: 'https://outro.site' })).status, 403, 'origem ' + m + p);
  }
  assert.equal(c.h.cfg.size, 0); assert.equal(c.h.pausa, null);
  assert.equal((await c.ctl('GET', '')).status, 200);
});

test('ler um ajuste: valor, padrão, opções, quando vale e risco, tudo em palavras', async t => {
  const c = await cena(t), { j } = await c.ctl('GET', '');
  assert.equal(j.ajustes.length, AJUSTES.size); assert.equal(j.areas.length, 9);
  const a = Object.fromEntries(j.ajustes.map(x => [x.id, x]));
  assert.deepEqual([a['approvals.timeout'].valor, a['approvals.timeout'].texto, a['approvals.timeout'].min, a['approvals.timeout'].max], [5, '5 minutos', 1, 60]);
  assert.deepEqual([a['approvals.mode'].valor, a['approvals.mode'].no_padrao, a['approvals.mode'].vale_texto, a['approvals.mode'].confirma], ['smart', true, 'na hora', true]);
  assert.deepEqual(a['approvals.mode'].opcoes.map(o => o.v), ['smart', 'manual', 'yolo']);
  assert.deepEqual([a['app.max_agentes'].valor, a['controle.rami'].valor, a['conversa.modo'].valor], [3, 'pede', 'smart']);
  assert.equal(a['model.default'].valor, 'claude-opus-5-6');
  assert.ok(a.fallback_providers.fixo && a['copia.fora'].fixo, 'o que já foi decidido em 26/12 aparece sem deixar mudar');
  for (const x of j.ajustes) { assert.ok(x.nome && x.descr && x.vale_texto && x.risco, x.id); if (x.tipo === 'op') assert.ok(x.opcoes.length, x.id); }
});

test('mudar grava no Hermes a chave certa, já convertida, e devolve o ajuste novo', async t => {
  const c = await cena(t);
  const r = await c.por('approvals.timeout', 12);
  assert.deepEqual([r.status, r.j.mudou, r.j.ajuste.valor, r.j.ajuste.texto], [200, true, 12, '12 minutos']);
  assert.equal(c.h.cfg.get('approvals.timeout'), 720);
  await c.por('curator.interval_hours', '30'); assert.deepEqual([c.h.cfg.get('curator.enabled'), c.h.cfg.get('curator.interval_hours')], [true, 720]);
  await c.por('curator.interval_hours', 'nunca'); assert.equal(c.h.cfg.get('curator.enabled'), false); assert.equal(await c.valor('curator.interval_hours'), 'nunca');
  await c.por('delegation.model', 'claude-sonnet-5-6'); assert.match(c.h.cfg.get('delegation.model'), /sonnet-5-6/); assert.match(c.h.cfg.get('delegation.provider'), /^claude-subscription/); assert.equal(await c.valor('delegation.model'), 'claude-sonnet-5-6');
  await c.por('auxiliary.vision.model', 'main'); assert.equal(await c.valor('auxiliary.vision.model'), 'main');
  await c.por('fer.browser', true); assert.ok(c.h.fer.has('browser')); assert.equal(await c.valor('fer.browser'), true);
  await c.ctl('PUT', '/ajuste/delegation.model', { padrao: true }); assert.equal(await c.valor('delegation.model'), ''); assert.equal(c.h.cfg.has('delegation.provider'), false);
  assert.equal((await c.por('approvals.timeout', 12)).j.mudou, false, 'igual ao de agora não vira mudança');
});

test('valor sem sentido, chave desconhecida ou proibida: recusa e não toca no Hermes', async t => {
  const c = await cena(t);
  for (const [id, v] of [['approvals.timeout', 0], ['approvals.timeout', 61], ['approvals.timeout', '5'], ['approvals.timeout', 1.5], ['approvals.timeout', NaN], ['approvals.mode', 'off'], ['approvals.mode', null], ['terminal.timeout', 45], ['compression.enabled', 'sim'], ['approvals.deny', 'rm'], ['approvals.deny', ['a\nb']], ['approvals.deny', ['*']], ['command_allowlist', ['']], ['security.website_blocklist', ['não é site']], ['app.max_agentes', 13]])
    assert.deepEqual([(await c.por(id, v, { confirmado: true })).status, id], [400, id], id + ' ' + JSON.stringify(v));
  for (const id of ['mcp_servers.x.command', 'model.base_url', 'model.api_key', 'platforms.api_server.port', 'hooks.x', 'approvals.modex', 'custom_providers', 'terminal.docker_image']) assert.equal((await c.por(id, 'x', { confirmado: true })).status, 404, id);
  for (const id of ['fallback_providers', 'hooks', 'webhooks', 'memory.provider', 'copia.fora', 'agent.service_tier']) assert.equal((await c.por(id, true, { confirmado: true })).j.error.code, 'fixo', id);
  assert.equal((await c.ctl('PUT', '/ajuste/approvals.mode', {})).status, 400);
  assert.equal(c.h.cfg.size, 0); assert.equal((await c.hist()).length, 0);
});

test('o perigoso só passa com confirmado: true, e a recusa traz a consequência escrita', async t => {
  const c = await cena(t);
  for (const [id, v] of [['approvals.mode', 'yolo'], ['conversa.modo', 'yolo'], ['approvals.cron_mode', true], ['security.redact_secrets', false], ['fer.terminal', false], ['fer.file', false], ['fer.computer_use', true], ['sessions.auto_prune', '90'], ['command_allowlist', ['git push']], ['regras.sempre', ['apagar', 'publicar']], ['controle.rami', 'conta']]) {
    const antes = await c.valor(id), r = await c.por(id, v);
    assert.deepEqual([r.status, r.j.error.code], [409, 'confirme'], id); assert.ok(r.j.error.perigo.titulo && r.j.error.perigo.texto && r.j.error.perigo.botao, id);
    assert.deepEqual(await c.valor(id), antes, id);
    for (const quase of ['true', 1]) assert.equal((await c.por(id, v, { confirmado: quase })).status, 409, id);
    assert.equal((await c.por(id, v, { confirmado: true })).status, 200, id); assert.deepEqual(await c.valor(id), v, id);
  }
  assert.equal(c.h.cfg.get('approvals.mode'), 'off');
  assert.equal((await c.por('approvals.mode', 'manual')).status, 200, 'apertar a regra não pede confirmação');
  assert.equal((await c.por('approvals.deny', ['mkfs*'])).status, 200); assert.equal((await c.por('approvals.deny', [])).status, 409, 'tirar um bloqueio pede');
});

test('se o valor mudou depois que a tela abriu, para em vez de passar por cima', async t => {
  const c = await cena(t); await c.por('approvals.timeout', 10);
  const r = await c.por('approvals.timeout', 20, { de: 5 });
  assert.deepEqual([r.status, r.j.error.code], [409, 'mudou_antes']); assert.equal(await c.valor('approvals.timeout'), 10);
  assert.equal((await c.por('approvals.timeout', 20, { de: 10 })).status, 200);
});

test('chaves do Avançado: tipo conferido, e só as da lista', async t => {
  const c = await cena(t);
  assert.equal((await c.por('web.cache_enabled', false)).j.ajuste.valor, false); assert.equal((await c.por('web.cache_enabled', 'false')).status, 400);
  assert.equal((await c.por('tool_output.max_lines', 100)).j.ajuste.valor, 100); for (const v of [-1, 1.5, '100']) assert.equal((await c.por('tool_output.max_lines', v)).status, 400);
  for (const k of [...AVANCADAS]) assert.doesNotMatch(k, /(api_key|token$|secret|password|url|command$|host$|port$|allowlist|deny$|webhook)/i, k);
  for (const k of CHAVES_DOS_AJUSTES) assert.equal(permitida(k), !AJUSTES.get([...AJUSTES.values()].find(x => x.chaves.includes(k)).id).fixo, k);
  assert.equal(permitida('approvals.deny; rm -rf /'), false); assert.equal(permitida(null), false);
});

test('Hermes desligado: os ajustes do app continuam mudando, os do Hermes dizem por quê', async t => {
  const c = await cena(t); c.h.falhar = Object.assign(new Error('O programa que muda os ajustes não respondeu.'), { status: 503, code: 'controle_off' });
  const { HttpError } = await import('../../src/http.js'); c.h.falhar = new HttpError(503, 'controle_off', 'O programa que muda os ajustes não respondeu.');
  const r = await c.ctl('GET', ''); assert.equal(r.status, 200); assert.equal(r.j.hermes.ok, false); assert.equal(r.j.ajustes.find(x => x.id === 'approvals.mode').valor, null);
  assert.equal((await c.por('app.max_agentes', 5)).status, 200); assert.equal((await c.por('approvals.timeout', 9)).status, 503);
  assert.deepEqual((await c.hist()).map(h => h.ajuste), ['app.max_agentes']);
});

test('os ajustes de modelo são os mesmos das preferências que a 1.7.0 já usa', async t => {
  const c = await cena(t);
  await c.por('agentes.raciocinio', 'low');
  assert.equal((await c.api('GET', '/hermes/preferencias')).j.preferencias.claude.esforco, 'low');
  await c.api('PUT', '/hermes/preferencias', { rami: { esforco: 'high' } });
  assert.equal(await c.valor('rami.raciocinio'), 'high');
  assert.deepEqual((await c.hist()).map(h => [h.ajuste, h.quem]), [['rami.raciocinio', 'dono'], ['agentes.raciocinio', 'dono']], 'o que ele muda pela 1.7.0 também entra no histórico');
});

/* ---------- parte 2 ---------- */
test('histórico: quem, de quanto para quanto, e desfazer devolve o valor e risca a linha', async t => {
  const c = await cena(t);
  await c.por('approvals.mode', 'manual', { porque: 'quero ver tudo' });
  const [h] = await c.hist();
  assert.deepEqual([h.nome, h.de, h.para, h.quem, h.porque, h.vale, h.espera], ['Terminal e outras entradas', 'Inteligente', 'Perguntar', 'dono', 'quero ver tudo', 'H', false]);
  const d = await c.ctl('POST', `/historico/${h.n}/desfazer`, {}); assert.equal(d.status, 200);
  assert.equal(await c.valor('approvals.mode'), 'smart');
  const l = await c.hist(); assert.equal(l.length, 2); assert.equal(l[0].volta, h.n); assert.ok(l[1].desfeita);
  assert.equal((await c.ctl('POST', `/historico/${h.n}/desfazer`, {})).j.error.code, 'ja_desfeita');
  assert.equal((await c.ctl('POST', '/historico/9999/desfazer', {})).status, 404);
});

test('desfazer uma mudança antiga não apaga, calado, a que veio depois', async t => {
  const c = await cena(t); await c.por('approvals.mode', 'manual'); await c.por('approvals.mode', 'yolo', { confirmado: true });
  const [b, a] = await c.hist();
  assert.equal((await c.ctl('POST', `/historico/${a.n}/desfazer`, {})).j.error.code, 'ha_mais_nova');
  assert.equal((await c.ctl('POST', `/historico/${b.n}/desfazer`, {})).status, 200); assert.equal(await c.valor('approvals.mode'), 'manual');
  // desfazer para um valor perigoso também confirma
  await c.por('approvals.mode', 'yolo', { confirmado: true }); await c.por('approvals.mode', 'smart'); const [z] = await c.hist();
  assert.equal((await c.ctl('POST', `/historico/${z.n}/desfazer`, {})).j.error.code, 'confirme'); assert.equal(await c.valor('approvals.mode'), 'smart');
  assert.equal((await c.ctl('POST', `/historico/${z.n}/desfazer`, { confirmado: true })).status, 200); assert.equal(await c.valor('approvals.mode'), 'yolo');
});

test('toques seguidos no contador viram uma linha; voltar ao começo não deixa nenhuma', async t => {
  const c = await cena(t); for (const v of [6, 7, 8]) await c.por('approvals.timeout', v);
  let l = await c.hist(); assert.deepEqual([l.length, l[0].de, l[0].para], [1, '5 minutos', '8 minutos']);
  for (const v of [7, 6, 5]) await c.por('approvals.timeout', v);
  assert.equal((await c.hist()).length, 0);
});

test('ler enquanto uma mudança do app é gravada não cria uma linha "fora do app"', async t => {
  const c = await cena(t), mao = c.env.mao, espera = ms => new Promise(r => setTimeout(r, ms)); await c.ctl('GET', '');
  // a gravação já está no arquivo, mas a mão ainda não respondeu; e uma leitura velha que chega depois dela
  c.env.mao = async (m, p, b) => { const r = await mao(m, p, b); if (m === 'POST' && (p === '/config' || p === '/ferramenta')) await espera(60); if (m === 'GET' && p.startsWith('/config')) await espera(25); return r; };
  for (const [id, v] of [['approvals.timeout', 9], ['fer.web', false], ['approvals.timeout', 12]]) { const muda = c.por(id, v), le = []; for (let i = 0; i < 12; i++) { le.push(c.ctl('GET', '/ajuste/' + id)); await espera(10); } assert.equal((await muda).status, 200); await Promise.all(le); }
  await espera(80); await c.ctl('GET', ''); const l = await c.hist(); assert.deepEqual([...new Set(l.map(h => h.quem))], ['dono'], JSON.stringify(l.map(h => [h.nome, h.de, h.para, h.quem])));
  c.h.porFora('approvals.timeout', 1800); await c.ctl('GET', ''); assert.equal((await c.hist())[0].quem, 'fora', 'o que é de fora continua aparecendo');
});

test('o que muda fora do app aparece como "fora", uma vez só, e a mudança pelo app não', async t => {
  const c = await cena(t); await c.ctl('GET', '');
  await c.por('approvals.mode', 'manual');
  c.h.porFora('approvals.timeout', 600); c.h.porFora('delegation.inherit', 'x'); c.h.fer.add('browser'); c.h.mexeu();
  await c.ctl('GET', ''); await c.ctl('GET', '');
  const l = await c.hist('?quem=fora');
  assert.deepEqual(l.map(x => [x.ajuste, x.tipo, x.de, x.para]).sort(), [['approvals.timeout', 'ajuste', '5 minutos', '10 minutos'], ['delegation.inherit', 'chave', 'padrão', 'x'], ['fer.browser', 'ajuste', 'desligado', 'ligado']]);
  assert.equal((await c.hist('?quem=dono')).length, 1);
  // o que mudou fora também se desfaz por aqui, quando a chave é permitida
  assert.equal((await c.ctl('POST', `/historico/${l.find(x => x.ajuste === 'approvals.timeout').n}/desfazer`, {})).status, 200); assert.equal(await c.valor('approvals.timeout'), 5);
  assert.equal((await c.ctl('POST', `/historico/${l.find(x => x.tipo === 'chave').n}/desfazer`, {})).status, 404, 'chave que o app não muda, o app não desfaz');
});

test('a ronda de cada minuto nota a mudança de fora sem ninguém com a tela aberta', async t => {
  const c = await cena(t, { HERMES_KEY: '' }), ronda = async () => { await c.app.rodarAgendado('* * * * *'); await c.app.esperar(); };
  await ronda(); c.h.porFora('approvals.mode', 'off'); await ronda();
  assert.deepEqual((await c.hist()).map(x => [x.ajuste, x.para, x.quem]), [['approvals.mode', 'YOLO', 'fora']]);
  const antes = c.h.lidas; await ronda(); await ronda(); assert.equal(c.h.lidas, antes, 'arquivo parado: a ronda não relê');
});

test('espera valer: some quando chega a mensagem, o agente ou o reinício, e também se ele volta atrás', async t => {
  const c = await cena(t), conv = await c.conversa(), espera = async id => (await c.ctl('GET', '/ajuste/' + id)).j.ajuste.espera;
  await new Promise(r => setTimeout(r, 5));
  await c.por('rami.raciocinio', 'high'); await c.por('logging.level', 'DEBUG'); await c.por('app.max_agentes', 2);
  assert.equal((await espera('rami.raciocinio')).vale, 'M'); assert.equal((await espera('logging.level')).de_texto, 'normal'); assert.equal(await espera('app.max_agentes'), undefined);
  await new Promise(r => setTimeout(r, 5));
  assert.equal((await c.api('POST', `/hermes/conversas/${conv}/enviar`, { texto: 'oi', modoDaConversa: true })).status, 202);
  assert.equal(await espera('rami.raciocinio'), undefined); assert.ok(await espera('logging.level'));
  await c.por('logging.level', 'INFO'); assert.equal(await espera('logging.level'), undefined, 'voltou ao que era: nada espera');
  await c.por('logging.level', 'DEBUG'); c.h.ligado = { pid: 2, desde: Date.now() + 10 }; assert.equal(await espera('logging.level'), undefined);
});

test('desfazer devolve o que estava no arquivo, mesmo um valor que a tela não oferece', async t => {
  const c = await cena(t); c.h.porFora('model.default', 'modelo-de-outra-casa'); c.h.porFora('model.provider', 'custom'); await c.ctl('GET', '');
  await c.por('model.default', 'claude-sonnet-5-6'); assert.match(c.h.cfg.get('model.provider'), /^claude/);
  const [h] = await c.hist(); assert.equal((await c.ctl('POST', `/historico/${h.n}/desfazer`, {})).status, 200);
  assert.deepEqual([c.h.cfg.get('model.default'), c.h.cfg.get('model.provider')], ['modelo-de-outra-casa', 'custom']);
  await c.por('approvals.timeout', 9); const [z] = await c.hist(); await c.ctl('POST', `/historico/${z.n}/desfazer`, {}); assert.equal(c.h.cfg.has('approvals.timeout'), false, 'não estava escrito: volta a não estar');
});

/* ---------- a Rami pede antes ---------- */
test('o token da Rami não muda ajuste: só cria pedido, e nada muda até ele responder', async t => {
  const c = await cena(t), conv = await c.conversa();
  const r = await c.pedir('delegation.max_concurrent_children', 4, { sessao: conv, porque: 'para gastar menos' });
  assert.equal(r.j.estado, 'esperando'); assert.equal(await c.valor('delegation.max_concurrent_children'), 10); assert.equal((await c.hist()).length, 0);
  const [p] = (await c.ctl('GET', '/pedidos')).j.pedidos;
  assert.deepEqual([p.nome, p.de, p.para, p.porque, p.conversa], ['Ajudantes de cada agente', '10 ajudantes', '4 ajudantes', 'para gastar menos', conv]);
  // pedir de novo não enche a tela, e a mensagem na conversa sai uma vez
  await c.pedir('delegation.max_concurrent_children', 4, { sessao: conv }); assert.equal((await c.ctl('GET', '/pedidos')).j.pedidos.length, 1);
  assert.equal(c.db.prepare('SELECT COUNT(*) AS n FROM hermes_recados WHERE conv_id = ?').get(conv).n, 1);
  // nenhuma rota do lado dela aplica, responde, pausa ou reinicia
  for (const [m, x, b] of [['POST', '/controle/pedidos/' + p.id, { resposta: 'sim' }], ['PUT', '/controle/ajuste/approvals.mode', { valor: 'manual' }], ['POST', '/controle/pausa', { ligar: true }], ['POST', '/controle/reinicio', { quando: 'agora' }]]) assert.equal((await c.agente(m, x, b)).status, 404, x);
  const s = await c.ctl('POST', '/pedidos/' + p.id, { resposta: 'sim' }); assert.equal(s.j.estado, 'mudou');
  assert.equal(await c.valor('delegation.max_concurrent_children'), 4); const [h] = await c.hist(); assert.deepEqual([h.quem, h.conversa, h.porque], ['rami', conv, 'para gastar menos']);
  assert.equal((await c.ctl('POST', '/pedidos/' + p.id, { resposta: 'sim' })).j.error.code, 'ja_respondido');
});

/** O cartão como o Hermes manda: o plugin escreveu a mensagem e o pedido já existe no servidor. */
async function cartao(c, conv, ajuste, valor, muda = {}) {
  const run = (await c.api('POST', `/hermes/conversas/${conv}/enviar`, { texto: 'troca isso', modoDaConversa: true })).j.run_id, p = (await c.pedir(ajuste, valor, { sessao: conv, previa: true })).j;
  Object.assign(c.h.runs.get(run), { status: 'waiting_for_approval', pending_controls: [{ kind: 'approval', prompt_id: 'p1', run_id: run, execution_generation: 1, command: '<terminal> (plugin approval rule)', description: `Mudar um ajuste\n${p.frase}\npedido ${p.pedido}`, ...muda }] });
  return { run, p, responder: escolha => c.api('POST', `/hermes/execucoes/${run}/aprovacao`, { escolha, request_id: 'p1' }) };
}
test('no cartão da 1.7.0: o sim dele vale para o comando dela, e o cartão mostra o antes e o depois, sem código', async t => {
  const c = await cena(t), conv = await c.conversa(), k = await cartao(c, conv, 'delegation.max_concurrent_children', 4);
  assert.equal(k.p.estado, 'pede'); assert.equal(c.db.prepare('SELECT COUNT(*) AS n FROM hermes_recados').get().n, 0, 'o cartão já é o aviso');
  const [x] = (await c.api('GET', '/hermes/execucoes/' + k.run)).j.controles; assert.equal(x.motivo, 'Mudar um ajuste'); assert.equal(x.comando, 'Ajudantes de cada agente: de 10 ajudantes para 4 ajudantes\nMotivo: teste');
  // o Hermes solta o comando no instante em que recebe o OK: o pedido já tem de estar marcado
  let estado; c.h.aoResponder = () => { estado = c.db.prepare('SELECT estado FROM controle_pedidos').get().estado; };
  assert.equal((await k.responder('once')).status, 200); assert.equal(estado, 'indo'); assert.equal(await c.valor('delegation.max_concurrent_children'), 10, 'o sim sozinho não muda: quem muda é o comando');
  assert.equal((await c.pedir('delegation.max_concurrent_children', 5, { sessao: conv })).j.estado, 'esperando', 'o sim é para aquele valor, não para outro');
  assert.equal((await c.pedir('delegation.max_concurrent_children', 4, { sessao: 'subagente-dela' })).j.estado, 'mudou'); assert.equal(await c.valor('delegation.max_concurrent_children'), 4);
});

test('cartão negado, cartão de outra coisa e aprovação automática do YOLO: nada muda', async t => {
  const c = await cena(t), conv = await c.conversa(); let k = await cartao(c, conv, 'app.max_agentes', 1); await k.responder('deny');
  assert.equal((await c.pedir('app.max_agentes', 1, { sessao: conv })).j.estado, 'nao');
  // um comando que se faz passar por pedido de ajuste: a primeira linha quem escreve é o plugin
  k = await cartao(c, conv, 'app.max_agentes', 2); const { pedido } = k.p;
  for (const muda of [{ description: 'Apagar\nrm x # Mudar um ajuste\npedido ' + pedido }, { command: 'rm x', description: `Mudar um ajuste\nx\npedido ${pedido}` }]) { Object.assign(c.h.runs.get(k.run), { status: 'waiting_for_approval', pending_controls: [{ kind: 'approval', prompt_id: 'p1', run_id: k.run, execution_generation: 1, command: '<terminal> (plugin approval rule)', ...muda }] }); await k.responder('once'); assert.equal((await c.pedir('app.max_agentes', 2, { sessao: conv })).j.estado, 'esperando'); }
  // o servidor aprova sozinho em YOLO: o comando roda, mas ninguém disse sim
  k = await cartao(c, conv, 'app.max_agentes', 4); assert.equal((await c.api('PUT', `/hermes/conversas/${conv}/modo`, { modo: 'yolo', confirmarYolo: true })).status, 200);
  assert.equal(c.h.runs.get(k.run).escolha, 'once', 'a conferência só vale se o YOLO aprovou'); assert.equal((await c.pedir('app.max_agentes', 4, { sessao: conv })).j.estado, 'esperando');
  assert.equal(await c.valor('app.max_agentes'), 3); assert.equal(c.db.prepare("SELECT COUNT(*) AS n FROM hermes_recados WHERE id = ?").get(k.p.pedido).n, 1, 'em YOLO o aviso vai como mensagem');
});

test('o plugin recebe as regras dele junto com o modo da conversa', async t => {
  const c = await cena(t), conv = await c.conversa(), regras = async () => (await c.agente('GET', '/permissao?sessao=' + conv)).j;
  assert.deepEqual(await regras(), { modo: 'smart', regras: ['apagar', 'publicar', 'dinheiro'], comandos: [], ajustes: 'pede' });
  await c.por('regras.sempre', ['apagar', 'npm test*'], { confirmado: true }); assert.deepEqual(await regras(), { modo: 'smart', regras: ['apagar'], comandos: ['npm test*'], ajustes: 'pede' });
});

test('ele disse não: nada muda, e insistir logo depois recebe o mesmo não', async t => {
  const c = await cena(t), { j } = await c.pedir('approvals.mode', 'yolo');
  await c.ctl('POST', '/pedidos/' + j.pedido, { resposta: 'nao' }); assert.equal(await c.valor('approvals.mode'), 'smart');
  const de_novo = await c.pedir('approvals.mode', 'yolo'); assert.equal(de_novo.j.estado, 'nao'); assert.equal((await c.ctl('GET', '/pedidos')).j.pedidos.length, 0);
});

test('o pedido perigoso mostra a consequência; se o valor mudou no meio, o sim antigo não vale', async t => {
  const c = await cena(t), { j } = await c.pedir('approvals.mode', 'yolo');
  assert.match((await c.ctl('GET', '/pedidos')).j.pedidos[0].perigo.titulo, /nada mais pede OK/);
  await c.por('approvals.mode', 'manual');
  assert.equal((await c.ctl('POST', '/pedidos/' + j.pedido, { resposta: 'sim' })).j.error.code, 'mudou_antes'); assert.equal(await c.valor('approvals.mode'), 'manual');
  assert.equal((await c.ctl('GET', '/pedidos')).j.pedidos.length, 0);
});

test('"nunca" e "muda e conta": a escolha é dele, e ela não troca a própria regra', async t => {
  const c = await cena(t);
  assert.deepEqual([(await c.pedir('controle.rami', 'conta')).status, (await c.pedir('controle.rami', 'conta')).j.error.code], [403, 'so_ele']);
  await c.por('controle.rami', 'nunca'); assert.equal((await c.pedir('app.max_agentes', 2)).j.error.code, 'so_ele');
  await c.por('controle.rami', 'conta', { confirmado: true });
  const r = await c.pedir('app.max_agentes', 2); assert.equal(r.j.estado, 'mudou'); assert.equal(await c.valor('app.max_agentes'), 2); assert.equal((await c.hist())[0].quem, 'rami');
  for (const [id, v] of [['approvals.mode', 'manual'], ['approvals.deny', ['x*']], ['fer.terminal', false], ['sessions.auto_prune', '365']]) assert.equal((await c.pedir(id, v)).j.estado, 'esperando', id + ' continua pedindo');
});

test('o pedido vence em um dia, e o valor sem sentido nem vira pedido', async t => {
  const c = await cena(t), { j } = await c.pedir('app.max_agentes', 2);
  c.db.prepare('UPDATE controle_pedidos SET em = em - 86400001').run();
  assert.equal((await c.ctl('POST', '/pedidos/' + j.pedido, { resposta: 'sim' })).j.error.code, 'ja_respondido'); assert.equal(await c.valor('app.max_agentes'), 3);
  assert.equal((await c.por('app.max_agentes', 12)).status, 200, 'o dono pode ir até 12'); assert.equal((await c.por('app.max_agentes', 13)).status, 400); await c.por('app.max_agentes', 3);
  assert.equal((await c.pedir('app.max_agentes', 99)).status, 400); assert.equal((await c.pedir('model.api_key', 'x')).status, 404); assert.equal((await c.pedir('app.max_agentes', 3)).j.estado, 'igual');
});

test('o Claude a postos: ela pede, ele deixa, e vai número para a chave do plugin; só 0 e 240', async t => {
  const c = await cena(t), k = 'plugins.entries.claude-subscription-directsdk-experimental.settings.warm_next_seconds';
  assert.equal(await c.valor('warm_next_seconds'), 0); assert.ok(permitida(k)); assert.ok(!permitida(k.replace('warm_next_seconds', 'max_concurrent')) && !permitida('plugins.entries.outro.settings.warm_next_seconds'));
  const r = await c.pedir('warm_next_seconds', 240, { porque: 'a voz começa antes' }); assert.equal(r.j.estado, 'esperando'); assert.match(r.j.diz, /Claude a postos: .* para 240 segundos/); assert.equal(c.h.cfg.has(k), false, 'pedir não muda nada');
  assert.equal((await c.por('warm_next_seconds', 240)).j.ajuste.texto, '240 segundos'); assert.equal(c.h.cfg.get(k), 240); await c.por('warm_next_seconds', 0); assert.equal(c.h.cfg.get(k), 0);
  for (const v of [3600, 100, -1, true, 'x']) assert.equal((await c.por('warm_next_seconds', v)).status, 400, String(v));
});
