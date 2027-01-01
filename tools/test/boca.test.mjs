// Boca rápida (src/boca.js): o Sonnet fica com o papo leve, e só com ele. Servidor de verdade, Hermes e Sonnet de mentira.
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { cena } from './controle-cena.mjs';
import * as boca from '../../src/boca.js';

const dorme = ms => new Promise(r => setTimeout(r, ms));
let casas = 0;
async function casa(t) {
  const c = await cena(t, {}, { desde: 5000 + ++casas * 100 }), conv = await c.conversa('Voz'), ditos = [], s = { diz: 'Oi! Tô aqui.', demora: 0, falha: false, cortadas: 0 };
  c.env.BOCA = async (p, { corta } = {}) => { ditos.push(p.blocos.join('')); const olhar = /Diga só uma frase de duas a quatro palavras/.test(p.blocos.join('')); await new Promise((ok, nao) => { const r = setTimeout(ok, s.demora); corta?.addEventListener('abort', () => { clearTimeout(r); s.cortadas++; nao(new Error('largada')); }); }); if (s.falha) throw new Error('fora'); return { texto: olhar ? s.olhar ?? 'Deixa eu ver isso.' : s.diz, uso: { usd: 0.001 } }; };
  const api = async (m, p, b) => { const r = await c.api(m, '/hermes' + p, b); return { s: r.status, ...r.j, cru: r.b.toString() }; };
  const q = { c, conv, api, ditos, s, fala: (texto, mais = {}) => api('POST', `/conversas/${conv}/enviar`, { texto, voz: true, boca: true, modoDaConversa: true, ...mais }), cedo: (texto, mais = {}) => api('POST', `/conversas/${conv}/rascunho`, { texto, boca: true, modoDaConversa: true, ...mais }),
    tela: async () => (await api('GET', `/conversas/${conv}/mensagens`)).mensagens.map(m => (m.quem ? m.quem + ': ' : '') + m.texto), opus: () => [...c.h.runs.values()].filter(r => r.session_id === conv), input: () => q.opus().at(-1)?.corpo.input,
    grava(run, resposta, pergunta) { const r = c.h.runs.get(run), l = ((c.h.linhas ??= {})[conv] ??= []), n = l.length, tt = Date.now() / 1000; l.push({ id: n + 1, role: 'user', content: pergunta || r.corpo.input, timestamp: tt }); if (resposta) l.push({ id: n + 2, role: 'assistant', content: resposta, timestamp: tt + 0.001 }); if (r) r.status = 'completed'; },
    linhas: () => c.db.prepare('SELECT * FROM boca_falas ORDER BY em').all(), async eventos(run) { const r = await api('GET', `/execucoes/${run}/eventos`); return r.cru; } };
  return q;
}

test('papo leve: o Sonnet responde, o Opus não é chamado, e a troca aparece com o nome de quem falou', async t => {
  const q = await casa(t), r = await q.fala('Oi, bom dia'); assert.equal(r.s, 202, r.cru); assert.match(r.run_id, /^run_boca/); assert.equal(r.quem, 'sonnet');
  const e = await q.eventos(r.run_id); assert.match(e, /message\.delta[^]*Tô aqui[^]*run\.completed/); assert.equal(q.opus().length, 0); assert.deepEqual(await q.tela(), ['Oi, bom dia', 'sonnet: Oi! Tô aqui.']);
  const s = await q.api('GET', `/execucoes/${r.run_id}`); assert.equal(s.status, 'completed'); assert.equal(s.saida, 'Oi! Tô aqui.');
});
test('a fala séria vai inteira e literal ao Opus, com o "vou olhar" do Sonnet no mesmo fluxo', async t => {
  const q = await casa(t), fala = 'Deixa o cardápio mais caprichado, tá? Do jeito que você achar melhor, com calma e sem pressa'; const r = await q.fala(fala); assert.match(r.run_id, /^run_teste/); assert.equal(r.quem, 'opus'); assert.ok(q.input().startsWith(fala + '\n\n[[app:estado]]'), 'palavra por palavra');
  assert.match(q.input(), /não anuncie de novo/); await dorme(30); q.c.h.runs.get(r.run_id).eventos = [{ event: 'message.delta', delta: 'Pronto.' }, { event: 'run.completed', output: 'Pronto.' }];
  const e = await q.eventos(r.run_id); assert.match(e, /boca\.frase[^]*Deixa eu ver isso[^]*message\.delta/); q.grava(r.run_id, 'Pronto.'); assert.deepEqual(await q.tela(), [fala, 'opus: Pronto.']);
});
test('"vou olhar" que promete, traz número ou demora não é dito', async t => {
  for (const ruim of ['Já anotei aqui.', 'Faltam 3 coisas.', 'OPUS', 'NADA', 'Nada.', 'Peraí que eu vou pensar com carinho nisso.']) { const q = await casa(t); q.s.olhar = ruim; const r = await q.fala('Resume as pendências do projeto'); await dorme(30); q.c.h.runs.get(r.run_id).eventos = [{ event: 'run.completed', output: 'x' }]; assert.doesNotMatch(await q.eventos(r.run_id), /boca\.frase/, ruim); }
});
test('chave desligada, mensagem escrita ou servidor sem a boca: tudo no Opus, como sempre', async t => {
  const q = await casa(t); let r = await q.fala('Oi', { boca: undefined }); assert.match(r.run_id, /^run_teste/); assert.doesNotMatch(q.input(), /não anuncie de novo/); assert.equal(r.quem, undefined); q.grava(r.run_id, 'Oi!');
  r = await q.fala('Oi', { voz: undefined }); assert.match(r.run_id, /^run_teste/); q.grava(r.run_id, 'Oi!'); delete q.c.env.BOCA; r = await q.fala('Oi'); assert.match(r.run_id, /^run_teste/); assert.equal(q.ditos.length, 0); assert.equal(q.linhas().length, 0);
});
test('o Sonnet falhou, demorou, recusou, prometeu ou inventou número: o Opus responde, no mesmo fluxo', async t => {
  const antes = boca.tempos.espera; boca.tempos.espera = 150; t.after(() => { boca.tempos.espera = antes; });
  for (const [nome, muda] of [['falhou', { falha: true }], ['demorou', { demora: 400 }], ['recusou', { diz: 'OPUS' }], ['prometeu', { diz: 'Beleza, já anotei aqui.' }], ['inventou', { diz: 'Oi! Faltam 7 tarefas.' }]]) {
    const q = await casa(t); Object.assign(q.s, muda); q.c.h.aoCriar = null; const r = await q.fala('Oi aí'); assert.match(r.run_id, /^run_boca/); for (let i = 0; i < 40 && !q.opus().length; i++) await dorme(20);
    assert.equal(q.opus().length, 1, nome); assert.ok(q.input().startsWith('Oi aí\n'), nome); const real = q.opus()[0]; real.eventos = [{ event: 'message.delta', delta: 'Oi, sumido!' }, { event: 'run.completed', output: 'Oi, sumido!' }];
    const e = await q.eventos(r.run_id); assert.match(e, /boca\.passou[^]*Oi, sumido!/, nome); assert.deepEqual((await q.api('GET', `/conversas/${q.conv}/execucoes`)).execucoes.map(x => x.run_id), [r.run_id], 'o app continua vendo o nome que conhece'); q.grava(real.run_id, 'Oi, sumido!'); assert.deepEqual(await q.tela(), ['Oi aí', 'opus: Oi, sumido!'], nome);
  }
});
test('uma Rami só: o Opus fica sabendo, uma vez, do que foi dito pelo Sonnet, por voz ou por escrito', async t => {
  const q = await casa(t); await q.eventos((await q.fala('Oi, bom dia')).run_id); let r = await q.fala('Cria uma tarefa de comprar café', { voz: undefined, boca: undefined }); assert.match(q.input(), /Ele: «Oi, bom dia» Você: «Oi! Tô aqui\.»/); q.grava(r.run_id, 'Criei.');
  r = await q.fala('Cria outra, de pão, para amanhã'); assert.doesNotMatch(q.input(), /Oi, bom dia/, 'dito uma vez'); q.grava(r.run_id, 'Criei outra.'); q.s.diz = 'Tamo junto.'; await q.eventos((await q.fala('Valeu!')).run_id);
  assert.match(q.ditos.at(-1), /RAMI: Criei outra\./, 'e o Sonnet lê o que o Opus disse'); assert.deepEqual(await q.tela(), ['Oi, bom dia', 'sonnet: Oi! Tô aqui.', 'Cria uma tarefa de comprar café', 'Criei.', 'Cria outra, de pão, para amanhã', 'opus: Criei outra.', 'Valeu!', 'sonnet: Tamo junto.']);
});
test('resposta adiantada do Sonnet: largada, não grava, não aparece e não entra na memória; confirmada, vira conversa', async t => {
  const q = await casa(t), a = await q.cedo('Oi aí'); assert.match(a.run_id, /^run_boca/); await dorme(30); assert.equal(q.linhas().length, 0, 'sem confirmação, nada gravado'); assert.deepEqual(await q.tela(), []);
  assert.equal((await q.api('POST', `/execucoes/${a.run_id}/largar`)).largado, true); assert.equal((await q.api('POST', `/execucoes/${a.run_id}/firmar`, { id: 'f_' + 'a'.repeat(32) })).s, 410); assert.equal(q.linhas().length, 0);
  const b = await q.cedo('Oi, bom dia'); assert.equal((await q.api('POST', `/execucoes/${b.run_id}/firmar`, { id: 'f_' + 'b'.repeat(32) })).s, 200); await q.eventos(b.run_id); assert.deepEqual(await q.tela(), ['Oi, bom dia', 'sonnet: Oi! Tô aqui.']);
  await q.fala('Cria uma tarefa de comprar pão'); assert.doesNotMatch(q.input(), /Oi aí/, 'o que foi largado não chega ao Opus'); assert.match(q.input(), /Oi, bom dia/);
});
test('resposta adiantada que passou ao Opus continua presa até ele confirmar', async t => {
  const q = await casa(t); q.s.diz = 'OPUS'; const a = await q.cedo('Oi aí'); await dorme(60); assert.equal(q.opus().length, 1); assert.deepEqual((await q.api('GET', `/conversas/${q.conv}/execucoes`)).execucoes, [], 'nenhuma tela mostra');
  await q.api('POST', `/execucoes/${a.run_id}/largar`); assert.equal(q.opus()[0].status, 'cancelled'); assert.equal(q.linhas().length, 0);
});
test('o começo largado de uma fala séria devolve ao Opus seguinte o que ele ainda não sabia', async t => {
  const q = await casa(t); await q.eventos((await q.fala('Oi, bom dia')).run_id); const a = await q.cedo('Me lembra de comprar café'); assert.match(q.input(), /Oi, bom dia/); await q.api('POST', `/execucoes/${a.run_id}/largar`);
  await q.fala('Me lembra de comprar café e pão amanhã cedo'); assert.match(q.input(), /Oi, bom dia/); assert.equal(q.linhas().filter(x => x.tipo === 'olhar').length, 1, 'só a que valeu');
});

test('o app pergunta antes de mexer no que o Opus faz', async t => {
  const q = await casa(t); await q.fala('Me conta o que falta na reforma da cozinha'); const ve = async texto => (await q.api('POST', `/conversas/${q.conv}/acena`, { texto })).acena;
  for (const f of ['Legal, tá vendo? Já delegou para alguém?', 'E aí, como é que anda?', 'Ah, deve ser isso', 'Conta o que falta na reforma da cozinha']) assert.equal(await ve(f), true, f); for (const f of ['E também as do aplicativo', 'Não, só as de hoje', 'Cancela']) assert.equal(await ve(f), false, f); assert.equal(q.opus().length, 1);
});

test('a Mesa aberta sem nada apontado não manda tudo ao Opus; com uma peça apontada, sim', async t => {
  const q = await casa(t); assert.match((await q.fala('Oi, bom dia', { mesa: { apontadas: [], gestos: [] } })).run_id, /^run_boca/); assert.match((await q.fala('Oi, bom dia', { mesa: { apontadas: ['pc_abcd1'] } })).run_id, /^run_teste/);
});
test('"tá fazendo?" que se repete na rede, com nome, não fala duas vezes nem chega ao Opus', async t => {
  const q = await casa(t), r = await q.fala('Me conta o que falta na reforma da cozinha'), c = { texto: 'E aí, tá fazendo?', voz: true, boca: true, id: 'f_' + 'c'.repeat(32) };
  const a = await q.api('POST', `/execucoes/${r.run_id}/orientar`, c), b = await q.api('POST', `/execucoes/${r.run_id}/orientar`, c); assert.ok(a.boca); assert.equal(b.repetida, true); assert.equal(b.boca, undefined); assert.equal(q.linhas().filter(x => x.tipo === 'andamento').length, 1); assert.deepEqual(q.opus()[0].meio, []);
});

/* os defeitos vistos no teste de voz de 01/01/2027; as falas aqui são inventadas */
test('defeito 1: "tá fazendo? delegou pra alguém?" com o Opus trabalhando diz que ainda olha, e não abre outra pergunta', async t => {
  for (const via of ['enviar', 'orientar']) {
    const q = await casa(t), r = await q.fala('Me conta o que falta na reforma da cozinha e do quintal'); q.s.diz = 'Tô nisso ainda, calma.';
    const x = via === 'enviar' ? await q.fala('Legal, tá vendo? Já delegou para alguém?') : await q.api('POST', `/execucoes/${r.run_id}/orientar`, { texto: 'Legal, tá vendo? Já delegou para alguém?', voz: true, boca: true });
    assert.equal(x.boca?.texto, 'Tô nisso ainda, calma.', via); assert.equal(x.run_id, r.run_id); assert.equal(q.opus().length, 1, 'uma pergunta só'); assert.deepEqual(q.opus()[0].meio, [], 'o trabalho não foi tocado'); assert.equal(q.opus()[0].status, 'running');
    assert.match(q.ditos.at(-1), /Não anuncie de novo que vai olhar/);
  }
});
test('defeito 1: a mesma pergunta repetida também não abre outra; um pedido novo, sim', async t => {
  const q = await casa(t); await q.fala('Resume pra mim as pendências do jogo e do aplicativo'); q.s.falha = true;
  assert.equal((await q.fala('Resume as pendências do jogo e do aplicativo pra mim')).boca.texto, 'Ainda estou olhando isso.', 'sem o Sonnet, a frase é do programa'); assert.equal(q.opus().length, 1);
  const n = await q.fala('Cria uma tarefa de comprar pão'); assert.equal(n.boca, undefined); assert.equal(q.opus().length, 2);
});
test('defeito 3: o que ele não ouviu vai junto da próxima fala, e é retomado em uma frase', async t => {
  const q = await casa(t); await q.fala('Mas por que o mapa saiu tão rápido da outra vez?', { perdeu: 'Foi porque o mapa novo já estava pronto.' }); assert.match(q.input(), /não ouviu esta parte[^]*«Foi porque o mapa novo já estava pronto\.»[^]*retome em uma frase/);
  const p = await casa(t); p.s.diz = 'O mapa novo já estava pronto, foi isso.'; await p.eventos((await p.fala('Beleza', { perdeu: 'Foi porque o mapa novo já estava pronto.' })).run_id); assert.match(p.ditos.at(-1), /não ouviu isto[^]*«Foi porque o mapa novo já estava pronto\.»/);
});
test('defeito 4: comentário solto não vira pedido para o Opus', async t => {
  const q = await casa(t); q.grava('x', 'Naquele dia choveu, então a tinta pode não ter secado.', 'E a parede?'); q.s.diz = 'Mistério quase resolvido.';
  for (const f of ['Ah, deve ser isso', 'Ah, talvez seja isso então, legal', 'Não, tranquilo, é é saquei']) { const r = await q.fala(f); assert.match(r.run_id, /^run_boca/, f); await q.eventos(r.run_id); } assert.equal(q.opus().length, 0);
});
test('"passa para o Opus": a fala que o Sonnet respondeu vai inteira, e o erro fica anotado', async t => {
  const q = await casa(t); await q.eventos((await q.fala('Entendi, faz sentido')).run_id).catch(() => null); const l = q.linhas(); if (!l.length) { await q.eventos((await q.fala('Oi aí')).run_id); } const u = q.linhas().at(-1);
  await q.fala('Não, passa isso pro Ópus'); assert.ok(q.input().includes(`Fala dele, literal: «${u.fala}»`)); assert.equal(q.linhas().find(x => x.id === u.id).errou, 1);
});

test('a regra: na dúvida, Opus', () => {
  const ela = 'Os três agentes terminaram. O jogo está no seu computador.';
  for (const f of ['Oi', 'Alô, bom dia', 'E aí, tudo bem?', 'Beleza', 'Valeu, entendi', 'Ah, deve ser isso', 'Pois é. Parece que tá indo bem', 'Hahaha boa', 'Tchau, até amanhã']) assert.equal(boca.ehLeve(f, { antes: ela }), 'leve', f);
  for (const f of ['', 'Não', 'É', 'Beleza, pode publicar', 'Oi, cria uma tarefa', 'Ah, não foi isso que eu pedi', 'Boa, manda ver', 'Valeu, agora apaga', 'Sim', 'Pode', 'Isso', 'Cancela', 'Para tudo', 'Entendi, mas por quê?', 'Ficou feio', 'Ficou bom', 'Acho que não', 'Provavelmente foi o servidor', 'Tá caro', 'Capricha no cardápio', 'Oi, quanto eu gastei?', 'Bom dia, o que tem hoje?', 'Legal, e o outro?', 'Beleza, tá fazendo?', 'Como é que tá?', 'Terminou?', 'Tô cansado', 'Tô triste hoje', 'Esquece', 'De novo', 'Passa para o Opus', 'Ok, segue', 'Show, continua', 'Certo, faz os dois', 'Testando a versão nova do jogo', 'Lembra disso']) assert.equal(boca.ehLeve(f, { antes: ela }), null, f);
});
test('a regra: depois de uma pergunta ou de um pedido de OK, "beleza" é decisão', () => {
  for (const a of ['Quer que eu publique agora?', 'Está pronto. Só falta o seu OK.', 'Posso apagar os antigos? São vinte.', 'Me diz se ficou bom.', 'Montei a proposta para você aprovar.', 'Pode escolher entre as duas.']) { for (const f of ['Beleza', 'Boa', 'Certo', 'Ok', 'Tá bom', 'Foi isso mesmo']) assert.equal(boca.ehLeve(f, { antes: a }), null, a + ' ' + f); assert.equal(boca.ehLeve('Alô?', { antes: a }), 'leve'); }
  assert.equal(boca.ehLeve('Beleza', { antes: null }), null, 'sem saber o que ela disse: Opus'); assert.equal(boca.ehLeve('Beleza', { antes: 'Certo.', apontou: true }), null, 'apontou algo na Mesa: Opus');
});
test('a resposta do Sonnet é conferida antes de ser dita', () => {
  for (const r of ['Oi! Tô aqui.', 'Que bom, seu exagerado.', 'Ai, que fofo. Quase acreditei.']) assert.ok(boca.serve(r), r);
  for (const r of ['', 'OPUS', 'Opus: vou olhar', 'Já anotei!', 'Vou criar uma tarefa.', 'Faltam 3 dias.', 'São quinze agentes.', 'Já está feito.', 'x'.repeat(500)]) assert.ok(!boca.serve(r), r); assert.ok(boca.serve('Eram 3 mapas.', 'O Claude fez 3 mapas.'), 'número que ela mesma tinha dito pode');
});
