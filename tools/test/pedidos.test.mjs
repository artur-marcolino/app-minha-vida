// A conta dos pedidos que passam pela Cloudflare (servidor/pedidos.mjs) e o aviso antes do limite, no servidor de verdade com relógio e pasta de teste.
import { test, before, after } from 'node:test';
import assert from 'node:assert/strict';
import { mkdtempSync, mkdirSync, readFileSync, rmSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { montar } from '../../servidor/index.mjs';
import { ligarPedidos, quemPede, resumo, rotaDe } from '../../servidor/pedidos.mjs';

let raiz, app, base;
before(async () => {
  raiz = mkdtempSync(join(tmpdir(), 'mv-ped-')); mkdirSync(join(raiz, 'dist')); writeFileSync(join(raiz, 'dist/index.html'), 'oi');
  app = await montar({ dados: join(raiz, 'dados'), dist: join(raiz, 'dist'), origem: 'https://exemplo.test', segredos: { DEV_LOGIN: '1', AGENT_TOKEN: 'token-do-agente-de-teste', MV_FORA: 'nao' } });
  base = await new Promise(r => app.servidor.listen(0, '127.0.0.1', () => r(`http://127.0.0.1:${app.servidor.address().port}`)));
});
after(async () => { await app.fechar(1000); rmSync(raiz, { recursive: true, force: true }); });

test('só conta o que veio pela porta de entrada; o que fala direto com o notebook não gasta', async () => {
  const antes = app.env.pedidos.total;
  await fetch(base + '/saude'); await fetch(base + '/api/me');
  assert.equal(app.env.pedidos.total, antes);
  for (let i = 0; i < 3; i++) await fetch(base + '/api/me', { headers: { 'x-mv-porta': '1', 'user-agent': 'minha-vida/2.5.8 (windows)' } });
  await fetch(base + '/saude', { headers: { 'x-mv-porta': '1' } });
  assert.equal(app.env.pedidos.total, antes + 4);
});
test('a rota perde ids e nomes de arquivo; o aparelho sai do nome do programa', () => {
  assert.equal(rotaDe('/api/hermes/conversas/api_1798664461_e015fc17/execucoes?desde=3'), '/api/hermes/conversas/:id/execucoes');
  assert.equal(rotaDe('/assets/index-Ab12.js'), '/assets/:arquivo'); assert.equal(rotaDe('/'), '/'); assert.equal(rotaDe('/Fulano%20de%20Tal/x'), '/:id/x');
  assert.deepEqual(['minha-vida/2.5.8 (celular)', 'minha-vida/2.5.8 (linux)', 'okhttp/5.5.1', 'hermes-minha-vida/1', 'Mozilla/5.0 x', undefined].map(quemPede), ['celular', 'linux', 'app antigo', 'agentes', 'navegador', 'outro']);
});

function conta(nome, { hora = '2026-12-31T15:00:00Z', limite = 100 } = {}) {
  let t = Date.parse(hora); const env = { DB: app.env.DB }, dados = join(raiz, nome);
  const p = ligarPedidos(env, { MV_LIMITE_PEDIDOS: String(limite) }, { dados, relogio: () => t });
  return { p, dados, vai: h => { t = Date.parse(h); }, pede: n => { for (let i = 0; i < n; i++) p.contar({ method: 'GET', url: '/api/me', headers: {} }); } };
}
const avisos = async () => (await app.env.DB.prepare("SELECT id, texto, ate FROM avisos_app WHERE id LIKE 'limite-%' ORDER BY id").all()).results;
const limpa = () => app.env.DB.prepare('DELETE FROM avisos_app').run();

test('avisa aos 70% e aos 90%, uma vez cada, com a hora em que acaba', async () => {
  await limpa(); const c = conta('a', { hora: '2026-12-31T15:30:00Z' });
  c.pede(69); await c.p.tocar(); assert.deepEqual(await avisos(), []);
  c.pede(1); await c.p.tocar(); await c.p.tocar();
  let l = await avisos(); assert.deepEqual(l.map(x => x.id), ['limite-2026-12-31-70']);
  assert.match(l[0].texto, /70%.*perto das 13h08/); assert.equal(l[0].ate, Date.parse('2027-01-01T00:00:00Z')); // 70 em 90 min; faltam 30, ou 38 min e meio depois das 12h30
  c.pede(20); await c.p.tocar(); assert.deepEqual((await avisos()).map(x => x.id), ['limite-2026-12-31-70', 'limite-2026-12-31-90']);
});
test('de madrugada espera as 7h; na virada do dia a conta recomeça', async () => {
  await limpa(); const c = conta('b', { hora: '2026-12-31T06:00:00Z' }); // 3h daqui
  c.pede(80); await c.p.tocar(); assert.deepEqual(await avisos(), []);
  c.vai('2026-12-31T10:00:00Z'); await c.p.tocar(); assert.equal((await avisos()).length, 1);
  c.vai('2027-01-01T00:00:30Z'); await c.p.tocar(); assert.equal(c.p.total, 0); c.pede(2); assert.equal(c.p.total, 2);
  assert.equal(resumo(JSON.parse(readFileSync(join(c.dados, 'pedidos/2026-12-31.json'), 'utf8'))).total, 80);
});
test('o servidor que reinicia continua a conta de onde estava', async () => {
  const c = conta('c'); c.pede(12); await c.p.tocar();
  const d = conta('c'); assert.equal(d.p.total, 12); d.pede(1); assert.equal(d.p.total, 13);
});
test('o agendador guarda a conta a cada minuto', async () => {
  await fetch(base + '/api/me', { headers: { 'x-mv-porta': '1' } });
  await app.rodarAgendado('* * * * *'); await app.esperar();
  const f = join(raiz, 'dados/pedidos', new Date().toISOString().slice(0, 10) + '.json');
  assert.equal(resumo(JSON.parse(readFileSync(f, 'utf8'))).total, app.env.pedidos.total);
});
