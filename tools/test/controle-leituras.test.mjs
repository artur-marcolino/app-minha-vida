// Controle, parte 3: o que as telas leem. O conteúdo certo com um Hermes de mentira; contra os valores reais de senha, ferramentas/controle/segredos.mjs.
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readdirSync, readFileSync } from 'node:fs';
import { cena } from './controle-cena.mjs';
import { passoDe } from '../../src/controle/leituras.js';

const ROTAS = ['', '/historico', '/pedidos', '/modelos', '/permissoes', '/ferramentas', '/skills', '/skills/arsenal', '/memoria', '/conexoes', '/agendadas', '/agentes', '/saude', '/versao', '/diagnostico', '/registros', '/avancado'];
const mao = rota => ({ 'GET /uso': { dias: 7, modelos: [{ modelo: 'claude-opus-5-6', conversas: 2, tokens: 10 }], grupos: { web: 5 } }, 'GET /skills': { skills: [{ nome: 'arsenal', ligada: true }] }, 'GET /skill': { nome: 'arsenal', texto: 'corpo', arquivos: [] }, 'GET /memoria': { trabalho: { itens: ['a'] }, voce: { itens: [] }, textos: [], pedidos: [] },
  'GET /conexoes': { contas: [], chaves: [{ nome: 'X_API_KEY', estado: 'configurado' }], programas: [], complementos: [], canais: [] }, 'GET /relogios': { relogios: [{ nome: 'minha-vida-backup', proximo: 5, ultimo: 1 }] }, 'GET /versao': { versao: '1.0.8', nova: null }, 'GET /diagnostico': { ok: true, texto: 'tudo certo' }, 'GET /registros': { linhas: ['linha'], bytes: 9 } })[rota];

test('todas as leituras respondem inteiras, e nenhuma fica em cache no caminho', async t => {
  const c = await cena(t); c.h.mao = mao;
  for (const r of ROTAS) { const o = await c.ctl('GET', r); assert.equal(o.status, 200, r); assert.equal(o.j.faltou, undefined, r + ' ' + JSON.stringify(o.j.faltou)); assert.equal(o.h.get('cache-control'), 'no-store', r); }
  assert.equal((await c.ctl('GET', '/inventada')).status, 404); assert.equal((await c.ctl('GET', '/skills/..%2F..%2F.env')).status, 400);
});

test('uma parte fora do ar não derruba a tela: vem null e diz o que faltou', async t => {
  const c = await cena(t); c.h.mao = mao; c.h.forado = true;
  const a = (await c.ctl('GET', '/agendadas')).j; assert.equal(a.agendadas, null); assert.equal(a.faltou[0].parte, 'agendadas'); assert.equal(a.relogios[0].titulo, 'Cópia de segurança'); assert.ok(a.ajustes.length);
  const s = (await c.ctl('GET', '/saude')).j; assert.equal(s.saude.hermes.no_ar, false); assert.equal(s.faltou, undefined);
});

test('senha deste servidor não sai nem se vier no meio de um texto do Hermes, e a do computador sai tapada', async t => {
  const SENHA = 'pluggy-segredo-9f8e7d6c', c = await cena(t, { PLUGGY_CLIENT_SECRET: SENHA }); c.h.mao = (rota, ...x) => (rota === 'GET /registros' ? { linhas: ['deu erro com ' + SENHA, 'Authorization: Bearer abcdefghijklmnop123456', 'chave-do-hermes-de-teste'], bytes: 1 } : mao(rota, ...x));
  c.h.jobs = [{ id: 'j1', name: 'x', prompt: 'use ' + SENHA + ' e sk-abcdefghijklmnop1234', enabled: true }];
  for (const r of [...ROTAS]) { const t = (await c.ctl('GET', r)).b.toString(); for (const s of [SENHA, 'abcdefghijklmnop123456', 'chave-do-hermes-de-teste', 'token-do-agente-de-teste', 'sk-abcdefghijklmnop1234']) assert.ok(!t.includes(s), r); }
  assert.match((await c.ctl('GET', '/registros')).j.linhas[0], /deu erro com •••/);
});

test('avançado: chave de senha só diz se está configurada, e não muda por aqui', async t => {
  const c = await cena(t), m = c.env.mao; c.env.mao = async (...a) => { const o = await m(...a); if (a[1].startsWith('/config?') && a[1].includes('esquema')) o.valores['auxiliary.vision.api_key'] = { senha: true, v: 'configurado', gravado: true }; return o; };
  const l = (await c.ctl('GET', '/avancado')).j.chaves.chaves, por = Object.fromEntries(l.map(x => [x.chave, x]));
  assert.deepEqual(por['auxiliary.vision.api_key'], { chave: 'auxiliary.vision.api_key', grupo: 'auxiliary', tipo: 'senha', valor: 'configurado', mudada: true, muda: false, vale: '?', vale_texto: 'sem confirmação de quando' });
  assert.equal(por['web.cache_enabled'].muda, true); assert.equal(por['approvals.mode'].ajuste, 'approvals.mode'); assert.equal(por['fallback_providers'].muda, false);
  await c.por('approvals.mode', 'manual'); assert.deepEqual((await c.ctl('GET', '/avancado?so=mudadas')).j.chaves.chaves.map(x => x.chave).sort(), ['approvals.mode', 'auxiliary.vision.api_key']);
  assert.deepEqual((await c.ctl('GET', '/avancado?q=web.cache')).j.chaves.chaves.map(x => x.chave), ['web.cache_enabled']); assert.equal((await c.por('auxiliary.vision.api_key', 'x')).status, 404);
});

test('agentes ao vivo: o passo em palavras e o endereço do fluxo em tempo real', async t => {
  const c = await cena(t), conv = await c.conversa(), criar = titulo => c.agente('POST', '/trabalhos', { conversa: conv, titulo, objetivo: 'faça' });
  await c.por('app.max_agentes', 1); await criar('Um'); await criar('Dois');
  const run = c.db.prepare("SELECT conv_id, run_id FROM hermes_trabalhos WHERE titulo = 'Um'").get(), agora = Date.now() / 1000;
  c.h.linhas = { [run.conv_id]: [{ id: 1, role: 'user', content: 'faça', timestamp: agora }, { id: 2, role: 'assistant', content: '', timestamp: agora, tool_calls: [{ id: 'c1', function: { name: 'terminal', arguments: JSON.stringify({ command: 'npm test' }) } }] }] };
  const { ao_vivo: v } = (await c.ctl('GET', '/agentes')).j, um = v.agentes.find(a => a.titulo === 'Um'), dois = v.agentes.find(a => a.titulo === 'Dois');
  assert.deepEqual([v.limite, v.trabalhando], [1, 1]); assert.match(um.passo, /^Rodando um comando/); assert.equal(um.eventos, `/api/hermes/execucoes/${run.run_id}/eventos`); assert.match(dois.passo, /já há 1 agente trabalhando/); assert.equal(dois.eventos, undefined);
  assert.equal(passoDe({ estado: 'rodando', aprovar: true }), 'Esperando o seu OK'); assert.equal(passoDe({ estado: 'rodando' }), 'Começando'); assert.equal(passoDe({ estado: 'rodando', etapa: { tool: 'patch', fim: 5 } }), 'Pensando no próximo passo'); assert.equal(passoDe({ estado: 'pronto' }), '');
});

test('agendadas: horários em milissegundos, ligada ou não, e se a última deu certo', async t => {
  const c = await cena(t); c.h.mao = mao; c.h.jobs = [{ id: 'j1', name: 'Resumo', prompt: 'faça', schedule: { expr: '0 8 * * *', display: 'todo dia às 8h' }, enabled: true, state: 'scheduled', next_run_at: '2026-12-27T08:00:00-03:00', last_run_at: null, last_status: null }, { id: 'j2', enabled: false, state: 'paused', last_status: 'error', last_error: 'x' }];
  const [a, b] = (await c.ctl('GET', '/agendadas')).j.agendadas; assert.deepEqual([a.quando, a.regra, a.ligada, a.proxima, a.deu_certo], ['todo dia às 8h', '0 8 * * *', true, Date.parse('2026-12-27T11:00:00Z'), null]); assert.deepEqual([b.nome, b.ligada, b.deu_certo, b.erro], ['Sem nome', false, false, 'x']);
});

test('nenhum arquivo do Controle, de teste ou de bancada traz senha escrita', () => {
  const raiz = new URL('../../', import.meta.url), l = ['src/controle/', 'servidor/controle/', 'ferramentas/controle/', 'tools/test/', 'migrations/', 'docs/nativo/'].flatMap(d => readdirSync(new URL(d, raiz)).filter(f => /\.(m?js|py|sh|sql|md)$/.test(f)).map(f => d + f)).filter(f => /controle/i.test(f));
  assert.ok(l.length > 18, String(l.length)); for (const f of l) assert.ok(!/sk-ant-[\w-]{20}|ghp_\w{30}|AIza[\w-]{30}|ya29\.[\w-]{30}|xox[abp]-\d{6}|[A-Z_]*(KEY|TOKEN)=[a-f0-9]{32}/.test(readFileSync(new URL(f, raiz), 'utf8')), f);
});
