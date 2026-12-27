// Controle, o que as telas fazem além de ajuste (src/controle/acoes.js): cada ação chega ao Hermes, entra no histórico e se desfaz. O Hermes é de mentira; com o de verdade é ferramentas/controle/prova-acoes.mjs.
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { cena } from './controle-cena.mjs';
import { emPalavras, regraDe } from '../../src/controle/acoes.js';

const NOVA = { nome: 'Contas da semana', pedido: 'Avise o que vence até domingo.', dias: [1], hora: '08:00' };
const comMao = c => { const v = { voce: ['Não come camarão.'], trabalho: [] }, s = { viagens: 'Ônibus primeiro.' }, con = { google: true, 'minha-vida-permissao': true };
  c.h.mao = (rota, u, b) => {
    if (rota === 'POST /memoria') { const l = v[b.onde]; if (b.acao !== 'por') { const i = l.indexOf(b.era); if (i < 0) throw Object.assign(new Error('mudou'), { status: 409 }); if (b.acao === 'tirar') l.splice(i, 1); else l[i] = b.texto; } else l.push(b.texto); return { itens: [...l] }; }
    if (rota === 'POST /skill') { const antes = s[b.nome]; s[b.nome] = b.texto; return { antes }; }
    if (rota === 'POST /conexao') { const antes = con[b.nome]; con[b.nome] = b.ligar; return { antes, depois: b.ligar }; }
  }; return { v, s, con }; };

test('dias e hora viram a regra do relógio, e a regra volta em palavras', () => {
  assert.equal(regraDe([1], '08:00'), '0 8 * * 1'); assert.equal(regraDe([6, 0, 0], '23:30'), '30 23 * * 0,6'); assert.equal(regraDe([0, 1, 2, 3, 4, 5, 6], '00:05'), '5 0 * * *');
  assert.deepEqual(['0 8 * * 1', '30 23 * * 0,6', '0 9 * * *', '5 7 * * 1,2,3,4,5', '0 9 * * 1,3', '*/5 * * * *'].map(emPalavras), ['segunda, 8h', 'fim de semana, 23h30', 'todo dia, 9h', 'dia útil, 7h05', 'seg, qua, 9h', '*/5 * * * *']);
  for (const [d, h] of [[[], '08:00'], [[7], '08:00'], [[1], '24:00'], [[1], '8h'], ['1', '08:00'], [[1.5], '08:00']]) assert.throws(() => regraDe(d, h), e => e.status === 400);
});

test('agendada: criar, mudar, pausar, rodar e apagar, cada uma com volta', async t => {
  const c = await cena(t), { j } = await c.ctl('POST', '/agendadas', NOVA), job = () => c.h.jobs.find(x => x.name.startsWith('Contas'));
  assert.deepEqual([job().prompt, job().schedule.expr, job().deliver], [NOVA.pedido, '0 8 * * 1', 'local']);
  const m = await c.ctl('PATCH', '/agendadas/' + j.id, { dias: [5], hora: '18:30', pedido: NOVA.pedido }); assert.equal(job().schedule.expr, '30 18 * * 5');
  assert.deepEqual((await c.hist())[0].de + ' > ' + (await c.hist())[0].para, 'segunda, 8h > sexta, 18h30'); assert.equal((await c.ctl('PATCH', '/agendadas/' + j.id, { dias: [5], hora: '18:30' })).j.mudou, false, 'igual não vira linha');
  await c.ctl('POST', `/historico/${m.j.n}/desfazer`, {}); assert.equal(job().schedule.expr, '0 8 * * 1');
  const p = await c.ctl('POST', `/agendadas/${j.id}/ligar`, { ligar: false }); assert.equal(job().enabled, false); await c.ctl('POST', `/historico/${p.j.n}/desfazer`, {}); assert.equal(job().enabled, true);
  await c.ctl('POST', `/agendadas/${j.id}/rodar`, {}); assert.equal(job().rodou, 1); assert.equal((await c.hist())[0].desfaz, false, 'rodar não tem volta');
  const a = await c.ctl('DELETE', '/agendadas/' + j.id); assert.equal(job(), undefined); await c.ctl('POST', `/historico/${a.j.n}/desfazer`, {}); assert.deepEqual([job().prompt, job().schedule.expr, job().enabled], [NOVA.pedido, '0 8 * * 1', true]);
  assert.equal((await c.ctl('POST', `/historico/${j.n}/desfazer`, {})).status, 200, 'depois de apagar e voltar, desfazer o nascimento ainda acha a certa'); assert.equal(job(), undefined);
  assert.equal((await c.ctl('POST', `/historico/${j.n}/desfazer`, {})).status, 409); assert.equal((await c.ctl('DELETE', '/agendadas/nao_existe')).status, 404);
});

test('memória: anotar, corrigir e esquecer, com volta; a que mudou no meio não é tocada', async t => {
  const c = await cena(t), { v } = comMao(c);
  const p = await c.ctl('POST', '/memoria', { onde: 'voce', acao: 'por', texto: 'Viaja § de ônibus.' }); assert.deepEqual(v.voce, ['Não come camarão.', 'Viaja   de ônibus.'], 'o separador do arquivo não entra no texto');
  const q = await c.ctl('POST', '/memoria', { onde: 'voce', acao: 'trocar', era: 'Não come camarão.', texto: 'Não come frutos do mar.' }); await c.ctl('POST', `/historico/${q.j.n}/desfazer`, {}); assert.equal(v.voce[0], 'Não come camarão.');
  const r = await c.ctl('POST', '/memoria', { onde: 'voce', acao: 'tirar', era: 'Não come camarão.' }); assert.equal(v.voce.length, 1); await c.ctl('POST', `/historico/${r.j.n}/desfazer`, {}); assert.ok(v.voce.includes('Não come camarão.'));
  await c.ctl('POST', `/historico/${p.j.n}/desfazer`, {}); assert.deepEqual(v.voce, ['Não come camarão.']);
  assert.notEqual((await c.ctl('POST', '/memoria', { onde: 'voce', acao: 'tirar', era: 'outra' })).status, 200); assert.deepEqual(v.voce, ['Não come camarão.']); assert.equal((await c.ctl('POST', '/memoria', { onde: 'x', acao: 'por', texto: 'a' })).status, 400);
});

test('skill: o texto muda, volta, e parte escondida nunca é gravada por cima', async t => {
  const c = await cena(t), { s } = comMao(c), r = await c.ctl('PUT', '/skills/viagens', { texto: 'Ônibus primeiro.\nVeja o tempo.', era: 'Ônibus primeiro.' });
  assert.equal(s.viagens, 'Ônibus primeiro.\nVeja o tempo.'); assert.equal((await c.hist())[0].para, '1 linha nova');
  assert.equal((await c.ctl('GET', '/skills/viagens')).j.skill.antes, 'Ônibus primeiro.', 'a tela mostra o que mudou'); await c.ctl('POST', `/historico/${r.j.n}/desfazer`, {}); assert.equal(s.viagens, 'Ônibus primeiro.'); assert.equal((await c.ctl('GET', '/skills/viagens')).j.skill.antes, undefined);
  assert.equal((await c.ctl('PUT', '/skills/viagens', { texto: 'senha •••' })).status, 400); assert.equal(s.viagens, 'Ônibus primeiro.');
});

test('conexão: desligar quem pergunta antes pede confirmação', async t => {
  const c = await cena(t), { con } = comMao(c), b = { grupo: 'complementos', nome: 'minha-vida-permissao', ligar: false }, r = await c.ctl('POST', '/conexoes', b);
  assert.deepEqual([r.status, r.j.error.code, con['minha-vida-permissao']], [409, 'confirme', true]); await c.ctl('POST', '/conexoes', { ...b, confirmado: true }); assert.equal(con['minha-vida-permissao'], false);
  const g = await c.ctl('POST', '/conexoes', { ...b, nome: 'google' }); assert.equal(con.google, false); await c.ctl('POST', `/historico/${g.j.n}/desfazer`, {}); assert.equal(con.google, true);
});

test('nada disso abre sem a sessão dele, nem com o token da Rami', async t => {
  const c = await cena(t); comMao(c);
  for (const [m, p] of [['POST', '/agendadas'], ['DELETE', '/agendadas/x'], ['POST', '/memoria'], ['PUT', '/skills/viagens'], ['PUT', '/memoria/jeito'], ['POST', '/conexoes'], ['PUT', '/conexoes/chave'], ['POST', '/copia']]) for (const cab of [{ cookie: '' }, { cookie: '', authorization: 'Bearer token-do-agente-de-teste' }, { origin: 'https://outro.site' }]) assert.ok([401, 403].includes((await c.ctl(m, p, {}, cab)).status), m + p);
  assert.equal(c.h.pedidos.filter(x => !x.rota.startsWith('GET')).length, 0); assert.equal(c.h.jobs, undefined);
});
