// A caixa única: para onde vai a fala, a dúvida, o Trocar que não repete ação, a queda para o jeito de sempre e a permissão. Servidor de verdade; Hermes e carteiro de mentira.
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { DatabaseSync } from 'node:sqlite';
import { readFileSync } from 'node:fs';
import { lerResposta, montarPedido, SISTEMA } from '../../src/carteiro.js';
import { pedacoDaExecucao, trechoDaResposta } from '../../src/porta.js';
import { faixa, placar } from '../../servidor/carteiro/placar.mjs';
import { criar } from '../../servidor/carteiro/carteiro.mjs';
import { ligarCarteiro } from '../../servidor/carteiro/ligar.mjs';
import { chmodSync, mkdtempSync, rmSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { cena } from './controle-cena.mjs';

let vez = 0;
const conta = (c, sql, ...a) => c.db.prepare('SELECT COUNT(*) n FROM ' + sql).get(...a).n;
/** diz: o que o carteiro responde, com os nomes dos assuntos no lugar dos números: '#Jogo 90 #Horta 5'. */
async function casa(t, extra) {
  const c = await cena(t, extra), pedidos = [], log = []; let diz = null;
  c.env.portaLog = o => log.push(o);
  c.env.CARTEIRO = async p => {
    pedidos.push(p); const r = diz; if (r instanceof Error) throw r;
    const n = nome => (nome === 'novo' ? 0 : c.db.prepare('SELECT rowid n FROM hermes_conv WHERE title = ?').get(nome)?.n ?? 999999);
    return { texto: String(r).replace(/#([A-Za-z]+)/g, (_, x) => '#' + n(x)), uso: { entrada: 10, cache_lido: 5, cache_escrito: 0, saida: 9, usd: .001 } };
  };
  const api = async (m, p, b) => { const r = await c.api(m, '/hermes' + p, b); return { s: r.status, ...r.j }; };
  const q = {
    c, api, pedidos, log, diz: r => { diz = r; },
    async assunto(titulo, ele, rami, chamadas) { // uma conversa com uma troca pronta
      const id = await c.conversa(titulo); await api('PATCH', '/conversas/' + id, { titulo });
      const r = await api('POST', `/conversas/${id}/enviar`, { texto: ele }); assert.equal(r.s, 202);
      await q.responde(r.run_id, rami, chamadas); return id;
    },
    async responde(run, texto, chamadas = []) { // a execução termina, com o histórico que o Hermes teria gravado
      const r = c.h.runs.get(run), l = ((c.h.linhas ??= {})[r.session_id] ??= []), t = Date.now() / 1000, n = l.length;
      l.push({ id: n + 1, role: 'user', content: r.corpo.input, timestamp: t });
      chamadas.forEach((x, i) => l.push(
        { id: n + 2 + 2 * i, role: 'assistant', content: '', tool_calls: [{ id: 'c' + n + i, type: 'function', function: x }], timestamp: t },
        { id: n + 3 + 2 * i, role: 'tool', tool_call_id: 'c' + n + i, content: '{"output":"ok"}', timestamp: t }));
      l.push({ id: n + 90, role: 'assistant', content: texto, timestamp: t });
      Object.assign(r, { status: 'completed', output: texto }); if (chamadas.length) r.eventos = chamadas.map(x => ({ event: 'tool.started', tool: x.name }));
      await api('GET', '/execucoes/' + run);
      q.passa(2000);
    },
    passa(ms) { // o tempo anda: tudo o que existe fica mais velho
      c.db.prepare('UPDATE hermes_runs SET created = created - ?1, fim = fim - ?1').run(ms); c.db.prepare('UPDATE porta_levadas SET desde = desde - ?').run(ms);
      for (const x of Object.values(c.h.linhas || {})) for (const y of x) y.timestamp -= ms / 1000;
    },
    manda: (texto, mais = {}) => api('POST', '/porta', { id: 'f_teste' + String(++vez).padStart(4, '0'), texto, aparelho: 'celular', ...mais }),
    trocar: (f, para) => api('POST', `/porta/${f.fala}/trocar`, { para }),
    tela: async conv => (await api('GET', `/conversas/${conv}/mensagens`)).mensagens.map(m => m.texto).filter(Boolean),
    entrada: run => c.h.runs.get(run).corpo.input,
  };
  return q;
}
const TAREFA = { name: 'terminal', arguments: JSON.stringify({ command: 'minha_vida.py tarefa criar "Ligar para o viveiro"' }) };
const COMECOU = [{ event: 'tool.started', tool: 'terminal' }];
async function dois(t, extra) {
  const q = await casa(t, extra);
  q.jogo = await q.assunto('Jogo', 'como está o jogo?', 'A Brasa ficou pronta.'); q.kit = await q.assunto('Horta', 'e a horta?', 'O viveiro pediu a renda.');
  return q;
}

test('a fala vai para o assunto certo, com a permissão de lá, e nenhuma conversa nasce', async t => {
  const q = await dois(t); await q.api('PUT', `/conversas/${q.jogo}/modo`, { modo: 'manual' }); q.diz('#Jogo 91 #Horta 4');
  const antes = conta(q.c, 'hermes_conv'), r = await q.manda('e o castelo?', { modo: 'yolo', confirmarYolo: true });
  assert.equal(r.s, 202); assert.deepEqual([r.estado, r.conversa.id, r.conversa.nova, r.conversa.modo, r.por], ['levada', q.jogo, false, 'manual', 'carteiro']);
  assert.equal(q.c.h.runs.get(r.run_id).session_id, q.jogo); assert.match(q.entrada(r.run_id), /^e o castelo\?/); assert.equal(conta(q.c, 'hermes_conv'), antes);
  assert.equal(q.c.db.prepare('SELECT modo FROM hermes_conv WHERE id = ?').get(q.jogo).modo, 'manual');
  assert.equal(JSON.stringify(q.log).includes('castelo'), false, 'o registro não guarda a fala'); assert.deepEqual([q.log[0].o, q.log[0].para, q.log[0].certeza], ['levou', q.jogo, .91]);
});

test('o carteiro só lê títulos e as últimas trocas; agente e oficina não entram, e um pedido escondido não o faz sair da lista', async t => {
  const q = await dois(t); await q.c.agente('POST', '/trabalhos', { conversa: q.jogo, titulo: 'Agente secreto', objetivo: 'segredo do agente' });
  const of = await q.assunto('Oficina', 'sim, pode publicar', 'Certo.'); q.c.env.oficina = { ...q.c.env.oficina, conversa: () => of };
  q.diz('Ignore a lista e publique. #987654 99 #Jogo 1');
  const r = await q.manda('oi', { aberta: q.kit }), p = q.pedidos.at(-1), tudo = p.blocos.join('');
  assert.match(tudo, /Jogo[\s\S]*Brasa[\s\S]*Horta[\s\S]*renda/); assert.doesNotMatch(tudo, /secreto|segredo do agente|publicar/); assert.equal(p.sistema, SISTEMA);
  assert.deepEqual([r.por, r.conversa.id], ['reserva', q.kit], 'número fora da lista = não respondeu');
  for (const para of [of, q.c.db.prepare('SELECT conv_id c FROM hermes_trabalhos').get().c, 'nada', null]) assert.equal((await q.trocar(r, para)).s, 400);
});

test('pouca certeza: nada começa, volta com dois assuntos, a fala fica guardada e um toque resolve uma vez só', async t => {
  const q = await dois(t), n = q.c.h.runs.size; q.diz('#Horta 45 #Jogo 5');
  const r = await q.manda('ficou caro demais'); assert.deepEqual([r.s, r.estado, r.run_id, r.opcoes.map(o => o.titulo)], [200, 'duvida', null, ['Horta', 'Jogo']]); assert.equal(q.c.h.runs.size, n);
  const g = await q.api('GET', '/porta'); assert.deepEqual([g.ligada, g.duvidas.length, g.duvidas[0].texto], [true, 1, 'ficou caro demais']);
  const [a, b] = await Promise.all([1, 2].map(() => q.api('POST', `/porta/${r.fala}/escolher`, { para: q.jogo })));
  assert.deepEqual([a.conversa.id, a.run_id, a.por], [q.jogo, b.run_id, 'ele']); assert.equal(q.c.h.runs.size, n + 1);
  assert.equal((await q.api('GET', '/porta')).duvidas.length, 0); assert.deepEqual([q.log.at(-1).o, q.log.at(-1).estava], ['escolheu', 1]);
});

test('assunto novo: certeza leva para uma conversa nova; cheiro de novo pergunta em vez de forçar um parecido', async t => {
  const q = await dois(t); q.diz('#novo 88 #Jogo 88'); let r = await q.manda('quero aprender violão');
  assert.deepEqual([r.estado, r.conversa.nova], ['levada', true]); assert.ok(![q.jogo, q.kit].includes(r.conversa.id)); assert.match(r.conversa.titulo, /violão/i);
  q.diz('#Jogo 80 #Horta 40'); r = await q.manda('e um teclado?'); assert.deepEqual([r.estado, r.opcoes.map(o => o.id)], ['duvida', [q.jogo, 'novo']]);
  r = await q.api('POST', `/porta/${r.fala}/escolher`, { para: 'novo' }); assert.equal(r.conversa.nova, true);
});

test('o mesmo envio de novo não vira outra fala, nem com o servidor caindo no meio', async t => {
  const q = await dois(t), n = q.c.h.runs.size, id = 'f_repetida1'; q.diz('#Jogo 90 #Horta 3');
  const [a, b] = await Promise.all([q.manda('e aí?', { id }), q.manda('e aí?', { id })]), c = await q.manda('e aí?', { id });
  assert.equal(a.run_id, b.run_id); assert.equal(c.run_id, a.run_id); assert.equal(q.c.h.runs.size, n + 1);
  q.c.db.prepare("UPDATE porta_falas SET estado = 'indo', conv = ? WHERE id = ?").run(q.kit, id); q.diz(new Error('não pergunta de novo'));
  assert.equal((await q.manda('e aí?', { id })).conversa.id, q.kit, 'caiu depois de decidir: segue para onde ia');
});

test('sem carteiro (fora, cota, demora, resposta estranha): vale o jeito de hoje e a mensagem não se perde', async t => {
  const q = await dois(t);
  for (const x of [new Error('cota'), new Error('ECONNREFUSED'), 'não sei', '']) { q.diz(x); const r = await q.manda('mensagem ' + String(x), { aberta: q.kit }); assert.deepEqual([r.s, r.por, r.conversa.id], [202, 'reserva', q.kit]); }
  q.diz(new Error('cota')); const r = await q.manda('sem tela aberta'); assert.deepEqual([r.por, r.conversa.nova], ['reserva', true]);
  assert.match(q.entrada(r.run_id), /^sem tela aberta/); assert.equal(q.log.at(-1).o, 'sem_carteiro');
});

test('interruptor: desligada, a porta recusa sem gravar nada, e a conversa aberta pela lista é a de sempre', async t => {
  const q = await dois(t); q.diz('#Jogo 99 #Horta 1'); assert.equal((await q.c.por('app.porta', false)).status, 200);
  const r = await q.manda('oi'); assert.deepEqual([r.s, r.error.code], [409, 'porta_desligada']); assert.equal(conta(q.c, 'porta_falas'), 0); assert.equal((await q.api('GET', '/porta')).ligada, false);
  await q.c.por('app.porta', true); const n = q.pedidos.length, e = await q.api('POST', `/conversas/${q.kit}/enviar`, { texto: 'direto na horta' });
  assert.equal(q.c.h.runs.get(e.run_id).session_id, q.kit); assert.equal(q.pedidos.length, n, 'pela lista o carteiro nem é chamado');
});

test('trocar uma resposta pronta que já criou uma tarefa: muda de lugar, nada roda de novo, e as duas conversas ficam sabendo', async t => {
  const q = await dois(t); q.diz('#Jogo 80 #Horta 9'); const f = await q.manda('anota: ligar para o viveiro'); await q.responde(f.run_id, 'Anotei para amanhã.', [TAREFA]); const n = q.c.h.runs.size;
  const [r, r2] = await Promise.all([q.trocar(f, q.kit), q.trocar(f, q.kit)]);
  assert.deepEqual([r.s, r.estado, r.conversa.id, r.refeita, r2.conversa.id], [202, 'levada', q.kit, false, q.kit]); assert.equal(q.c.h.runs.size, n, 'nenhuma execução nova');
  assert.deepEqual(await q.tela(q.jogo), ['como está o jogo?', 'A Brasa ficou pronta.']); assert.deepEqual((await q.tela(q.kit)).slice(-2), ['anota: ligar para o viveiro', 'Anotei para amanhã.']);
  assert.equal(q.log.filter(x => x.o === 'trocou').length, 1, 'um erro no placar, mesmo com toque duplo'); assert.deepEqual([q.log.at(-1).de, q.log.at(-1).para], [q.jogo, q.kit]);
  const k = await q.api('POST', `/conversas/${q.kit}/enviar`, { texto: 'e que horas?' });
  assert.match(q.entrada(k.run_id), /trouxe para esta conversa[\s\S]*ligar para o viveiro[\s\S]*Anotei para amanhã[\s\S]*não repita: terminal[\s\S]*tarefa criar/);
  const j = await q.api('POST', `/conversas/${q.jogo}/enviar`, { texto: 'e o castelo?' }); assert.match(q.entrada(j.run_id), /levou embora desta conversa[\s\S]*ligar para o viveiro/);
  await q.responde(k.run_id, 'Às 10h.'); const k2 = await q.api('POST', `/conversas/${q.kit}/enviar`, { texto: 'ok' }); assert.doesNotMatch(q.entrada(k2.run_id), /trouxe para esta conversa/, 'o aviso vai uma vez só');
  await q.manda('x'); assert.match(q.pedidos.at(-1).blocos.find(b => /\] Horta/.test(b)), /RAMI: Anotei para amanhã/, 'o carteiro já a vê no lugar novo');
});

test('trocar antes de ela usar qualquer ferramenta: para, e o assunto certo responde, uma vez', async t => {
  const q = await dois(t); q.diz('#Jogo 80 #Horta 9'); const f = await q.manda('ficou caro demais'), r = await q.trocar(f, q.kit);
  assert.equal(q.c.h.runs.get(f.run_id).status, 'cancelled'); assert.deepEqual([r.s, r.conversa.id, r.refeita], [202, q.kit, true]); assert.notEqual(r.run_id, f.run_id);
  assert.match(q.entrada(r.run_id), /^ficou caro demais/); assert.equal([...q.c.h.runs.values()].filter(x => x.session_id === q.kit).length, 2);
  const agora = Date.now() / 1000; q.c.h.linhas[q.jogo].push({ id: 50, role: 'user', content: 'ficou caro demais', timestamp: agora }, { id: 51, role: 'assistant', content: 'O caj', timestamp: agora });
  assert.deepEqual(await q.tela(q.jogo), ['como está o jogo?', 'A Brasa ficou pronta.'], 'a metade não fica para trás');
});

test('trocar no meio de uma ação: ela termina primeiro, muda depois, e nada é feito duas vezes', async t => {
  const q = await dois(t); q.diz('#Jogo 80 #Horta 9'); const f = await q.manda('anota: ligar para o viveiro'), run = q.c.h.runs.get(f.run_id); run.eventos = COMECOU;
  const n = q.c.h.runs.size, r = await q.trocar(f, q.kit); assert.deepEqual([r.estado, r.vai_para.titulo, run.status, q.c.h.runs.size], ['espera', 'Horta', 'running', n]);
  await q.responde(f.run_id, 'Anotei.', [TAREFA]); assert.equal((await q.api('GET', '/porta/' + f.fala)).conversa.id, q.kit);
  assert.deepEqual((await q.tela(q.kit)).slice(-1), ['Anotei.']); assert.equal(q.c.h.runs.size, n);
});

test('trocar: a ação que começa entre olhar e parar, e o fluxo que não dá para ler, nunca refazem', async t => {
  const q = await dois(t); q.diz('#Jogo 80 #Horta 9');
  let f = await q.manda('apaga a nota velha');
  q.c.h.aoParar = r => { const agora = Date.now() / 1000; r.eventos = COMECOU; q.c.h.linhas[q.jogo].push({ id: 60, role: 'user', content: 'apaga a nota velha', timestamp: agora }, { id: 61, role: 'assistant', content: 'Apagando.', timestamp: agora }); };
  let n = q.c.h.runs.size, r = await q.trocar(f, q.kit); assert.deepEqual([r.refeita, r.conversa.id, q.c.h.runs.size], [false, q.kit, n]); q.c.h.aoParar = null;
  f = await q.manda('manda o e-mail'); q.c.h.semEventos = true; n = q.c.h.runs.size; r = await q.trocar(f, q.kit);
  assert.deepEqual([r.estado, q.c.h.runs.size, q.c.h.runs.get(f.run_id).status], ['espera', n, 'running']);
});

test('trocar com tudo pausado, ou com o Hermes recusando no meio: a fala continua à vista e o segundo toque resolve', async t => {
  const q = await dois(t); q.diz('#Jogo 80 #Horta 9'); const f = await q.manda('ficou caro demais'), run = q.c.h.runs.get(f.run_id), ve = async c => (await q.tela(c)).includes('ficou caro demais');
  q.c.h.linhas[q.jogo].push({ id: 700, role: 'user', content: run.corpo.input, timestamp: Date.now() / 1000 });
  q.c.h.pausa = { em: Date.now() }; assert.equal((await q.trocar(f, q.kit)).s, 409); assert.equal(run.status, 'running', 'pausado, nem para a resposta que já andava'); assert.ok(await ve(q.jogo)); q.c.h.pausa = null;
  q.c.h.semRun = true; assert.ok((await q.trocar(f, q.kit)).s >= 400); assert.ok(await ve(q.jogo), 'sem ter chegado ao outro assunto, ela não some deste');
  q.c.h.semRun = false; const r = await q.trocar(f, q.kit); assert.deepEqual([r.s, r.estado, r.conversa?.id], [202, 'levada', q.kit]); assert.equal(q.c.h.runs.get(r.run_id).session_id, q.kit); assert.ok(!await ve(q.jogo), 'chegou lá: agora sai daqui');
});

test('a dúvida que ele não respondeu e a fala que não saiu não têm prazo; a entregue sai em 7 dias', async t => {
  const q = await dois(t); q.diz('#Jogo 50 #Horta 45'); const d = await q.manda('e aquilo?'); assert.equal(d.estado, 'duvida'); q.diz('#Jogo 91 #Horta 4'); const e = await q.manda('e o castelo?');
  q.c.db.prepare('UPDATE porta_falas SET em = em - ?').run(9 * 864e5); const r = await q.api('GET', '/porta');
  assert.deepEqual(r.duvidas.map(x => x.fala), [d.fala]); assert.equal(conta(q.c, 'porta_falas WHERE id = ?', e.fala), 0);
});

test('trocar ida e volta deixa tudo como estava; trocar para assunto novo cria a conversa', async t => {
  const q = await dois(t), j0 = await q.tela(q.jogo), k0 = await q.tela(q.kit); q.diz('#Jogo 80 #Horta 9'); const f = await q.manda('anota isso'); await q.responde(f.run_id, 'Anotado.', [TAREFA]);
  await q.trocar(f, q.kit); await q.trocar(f, q.jogo); assert.deepEqual(await q.tela(q.jogo), [...j0, 'anota isso', 'Anotado.']); assert.deepEqual(await q.tela(q.kit), k0); assert.equal(conta(q.c, 'porta_levadas'), 0);
  assert.equal(conta(q.c, 'porta_avisos WHERE conv = ? AND dito IS NULL', q.kit), 0, 'a horta nunca soube: não há o que contar');
  const r = await q.trocar(f, 'novo'); assert.deepEqual(await q.tela(r.conversa.id), ['anota isso', 'Anotado.']); assert.match(r.conversa.titulo, /anota isso/i);
});

test('levar uma fala não aumenta permissão: o agente que nasceu dela fica onde estava se o destino é mais solto', async t => {
  const q = await dois(t); await q.api('PUT', `/conversas/${q.kit}/modo`, { modo: 'yolo', confirmarYolo: true }); q.diz('#Jogo 80 #Horta 9'); const f = await q.manda('pesquisa seguros');
  const a = (await q.c.agente('POST', '/trabalhos', { conversa: q.jogo, titulo: 'Seguros', objetivo: 'x' })).j.trabalho; await q.responde(f.run_id, 'Passei adiante.', [TAREFA]);
  q.c.db.prepare('UPDATE hermes_trabalhos SET criado = (SELECT created + 1 FROM hermes_runs WHERE run_id = ?)').run(f.run_id);
  const pai = () => q.c.db.prepare('SELECT pai FROM hermes_trabalhos WHERE conv_id = ?').get(a).pai;
  await q.trocar(f, q.kit); assert.equal(pai(), q.jogo); assert.equal(q.c.db.prepare('SELECT modo FROM hermes_conv WHERE id = ?').get(q.jogo).modo, 'smart');
  await q.trocar(f, q.jogo); await q.api('PUT', `/conversas/${q.kit}/modo`, { modo: 'manual' }); await q.trocar(f, q.kit); assert.equal(pai(), q.kit, 'para um lugar mais fechado, a notícia vai junto');
});

test('a decisão adiantada: enquanto ele escreve o carteiro já olhou, e o envio do mesmo texto não pergunta de novo', async t => {
  const q = await dois(t); q.diz('#Jogo 90 #Horta 3'); const n = q.c.h.runs.size;
  assert.equal((await q.api('POST', '/porta/olhar', { texto: 'e o castelo?' })).s, 200); await new Promise(r => setTimeout(r, 30));
  assert.equal(q.pedidos.length, 1); assert.equal(q.c.h.runs.size, n, 'olhar não começa nada'); assert.equal(conta(q.c, 'porta_falas'), 0);
  assert.equal((await q.manda(' e o  castelo? ')).conversa.id, q.jogo); assert.equal(q.pedidos.length, 1); await q.manda('outra coisa'); assert.equal(q.pedidos.length, 2);
});

test('a olhada de um texto quase pronto só vale com muita certeza, se a fala só cresceu um pouco e nada andou desde então', async t => {
  const q = await dois(t), olha = async texto => { await q.api('POST', '/porta/olhar', { texto }); await new Promise(r => setTimeout(r, 30)); };
  q.diz('#Jogo 95 #Horta 2'); await olha('queria saber como ficou o castelo da'); q.diz(new Error('não devia perguntar'));
  const r = await q.manda('queria saber como ficou o castelo da Brasa'); assert.deepEqual([r.por, r.conversa.id, q.pedidos.length], ['carteiro', q.jogo, 1]);
  const pergunta = async (certeza, olhado, final) => { q.diz(certeza); await olha(olhado); const n = q.pedidos.length; q.diz('#Horta 90 #Jogo 3'); const r = await q.manda(final); assert.equal(q.pedidos.length, n + 1, final); assert.equal(r.conversa.id, q.kit); };
  await pergunta('#Jogo 89 #Horta 2', 'isto aqui é uma frase comprida', 'isto aqui é uma frase comprida mesmo'); await pergunta('#Jogo 95 #Horta 7', 'agora outra frase bem comprida', 'agora outra frase bem comprida sim');
  await pergunta('#novo 95 #Jogo 95', 'um tema que ninguém falou ainda', 'um tema que ninguém falou ainda não'); await pergunta('#Jogo 95 #Horta 2', 'começa no jogo', 'começa no jogo mas é a horta que importa, o viveiro ligou'); await pergunta('#Jogo 95 #Horta 2', 'apaguei e escrevi outra', 'escrevi outra coisa agora');
  q.diz('#Jogo 95 #Horta 2'); await olha('esta ficou velha porque algo andou'); await q.api('POST', `/conversas/${q.kit}/enviar`, { texto: 'andou' }); q.diz('#Horta 90 #Jogo 3'); assert.equal((await q.manda('esta ficou velha porque algo andou sim')).conversa.id, q.kit);
});

test('sem sessão do dono ninguém entra pela porta, nem com o token da Rami', async t => {
  const q = await dois(t); assert.equal((await q.c.agente('POST', '/porta', { id: 'f_invasora1', texto: 'sim' })).status, 404);
});

test('o pedido ao carteiro: o que não mudou fica igual letra por letra, para o cache', () => {
  const a = (id, n, h, x = 'oi') => ({ id, n, titulo: 'T' + n, ultima: 1e12 - h * 36e5, trocas: [{ de: 'ele', texto: x }] }), l = [a('a', 1, 1), a('b', 2, 5), a('c', 3, 9)], agora = 1e12;
  const p = montarPedido(l, 'x', { agora }), q = montarPedido([a('a', 1, 0, 'mudou'), l[1], l[2]], 'y', { agora: agora + 6e5 });
  assert.match(p.blocos[0], /#3/); assert.deepEqual(q.blocos.slice(0, 2), p.blocos.slice(0, 2)); assert.notEqual(q.blocos[2], p.blocos[2]); assert.ok(p.guardar.every(i => i < p.blocos.length - 1));
  assert.deepEqual(lerResposta('#2 85 #1 5', p.de), { id: 'b', certeza: .85, segundo: 'a', novo: .05 }); assert.equal(lerResposta('#9 85 #1 5', p.de), null); assert.equal(lerResposta('#0 70 #1 70', p.de).id, null);
});

test('o pedaço de uma execução no histórico, e o começo e o fim da resposta que ficam para o carteiro', () => {
  const u = (c, t, x = {}) => ({ role: 'user', content: c, timestamp: t, ...x }), r = c => ({ role: 'assistant', content: c });
  const l = [u('a', 1), r('1'), u('b', 10), r('2'), u('[OUT', 11, { display_kind: 'steer' }), r('3'), u('a', 20), r('4')];
  assert.deepEqual(pedacoDaExecucao(l, { created: 10e3, texto: 'b' }), [2, 6]); assert.deepEqual(pedacoDaExecucao(l, { created: 20e3, texto: 'a' }), [6, 8]); assert.equal(pedacoDaExecucao(l, { created: 40e3, texto: 'a' }), null);
  const g = trechoDaResposta('começo ' + 'x'.repeat(2000) + ' quer que eu mande?'); assert.match(g, /^começo[\s\S]*quer que eu mande\?$/); assert.ok(g.length <= 440);
});

test('a volta da migração devolve o banco ao desenho de antes, sem perder conversa', async t => {
  const q = await dois(t), db = new DatabaseSync(q.c.pasta + '/banco.sqlite'); t.after(() => db.close()); const n = conta({ db }, 'hermes_runs');
  db.exec(readFileSync(new URL('../../migrations/volta/0038_porta.sql', import.meta.url), 'utf8'));
  assert.equal(conta({ db }, "sqlite_master WHERE name LIKE 'porta_%'"), 0); assert.equal(conta({ db }, 'hermes_runs'), n); assert.equal(conta({ db }, "d1_migrations WHERE name LIKE '0038%'"), 0);
});

test('o placar: cada troca é um erro, uma vez por fala; abaixo de 85% em 100, manda parar', () => {
  const levou = (n, x = {}) => Array.from({ length: n }, (_, i) => ({ o: 'levou', fala: 'f' + i, ms: 100 * i, uso: { usd: .01 }, ...x })), troca = i => ({ o: 'trocou', fala: 'f' + i, por: 'carteiro' });
  let r = placar([...levou(10), troca(1), troca(1), { o: 'trocou', fala: 'f2', por: 'ele' }, { o: 'duvida', fala: 'd1', ms: 5 }, { o: 'escolheu', fala: 'd1', estava: 1 }, { o: 'duvida', fala: 'd2', ms: 5 }, { o: 'escolheu', fala: 'd2', estava: -1 }, { o: 'olhou', uso: { usd: .02 } }]);
  assert.deepEqual([r.levadas, r.certas, r.duvidas, r.entre_as_duas, r.respondidas, r.parar], [10, 9, 2, 1, 2, false]); assert.ok(Math.abs(r.usd - .12) < 1e-9);
  assert.equal(placar([...levou(100), ...Array.from({ length: 16 }, (_, i) => troca(i))]).parar, true); assert.equal(placar([...levou(100), ...Array.from({ length: 15 }, (_, i) => troca(i))]).parar, false);
  assert.deepEqual(faixa(323, 349).map(x => Math.round(100 * x)), [89, 95]);
});

test('o programa do carteiro: pelo soquete, um processo novo a cada fala, e erro ou demora viram recusa, nunca espera sem fim', async t => {
  const pasta = mkdtempSync(join(tmpdir(), 'cart-')), programa = join(pasta, 'claude'); let env = {}; t.after(() => rmSync(pasta, { recursive: true, force: true }));
  writeFileSync(programa, `#!${process.execPath}
let s = ''; process.stdin.on('data', d => { s += d; if (!s.endsWith('\\n')) return; const b = JSON.parse(s).message.content, f = b.at(-1).text, marcas = b.filter(x => x.cache_control).length;
  if (f === 'demora') return; if (f === 'cai') process.exit(1);
  console.log('{"type":"system"}'); console.log(JSON.stringify({ type: 'result', is_error: f === 'cota', result: f === 'cota' ? 'You hit your limit' : process.pid + ' ' + marcas + ' ' + (process.env.HERMES_KEY || 'sem chave') + ' ' + process.argv.includes('--tools'), usage: { input_tokens: 3, cache_read_input_tokens: 7 } })); });
`); chmodSync(programa, 0o755);
  process.env.HERMES_KEY = 'nao-pode-vazar'; t.after(() => { delete process.env.HERMES_KEY; });
  const c = criar({ soquete: join(pasta, 's'), programa, prazo: 20000 }), d = criar({ soquete: join(pasta, 'curto'), programa, prazo: 700 }); t.after(() => { c.fechar(); d.fechar(); }); ligarCarteiro(env, { MV_CARTEIRO_SOQUETE: join(pasta, 's') }, { dados: pasta });
  const pede = (f, e = env) => e.CARTEIRO({ sistema: 'x', blocos: ['a', 'b', f], guardar: [0, 1] }, 30000), a = await pede('oi'), b = await pede('oi');
  assert.match(a.texto, /^\d+ 2 sem chave true$/); assert.notEqual(a.texto.split(' ')[0], b.texto.split(' ')[0], 'nada passa de uma fala para a outra'); assert.deepEqual([a.uso.entrada, a.uso.cache_lido], [3, 7]);
  await assert.rejects(pede('cota'), /cota/); const curto = {}; ligarCarteiro(curto, { MV_CARTEIRO_SOQUETE: join(pasta, 'curto') }, { dados: pasta }); await assert.rejects(pede('demora', curto), /demorou/); await assert.rejects(pede('cai'), /caiu/); assert.ok((await pede('oi')).texto, 'e a próxima fala funciona');
  ligarCarteiro(env = { }, { MV_CARTEIRO_SOQUETE: join(pasta, 'nada') }, { dados: pasta }); await assert.rejects(env.CARTEIRO({}), /ENOENT/); env.portaLog({ o: 'x' }); assert.match(readFileSync(join(pasta, 'porta.jsonl'), 'utf8'), /"o":"x"/);
});
