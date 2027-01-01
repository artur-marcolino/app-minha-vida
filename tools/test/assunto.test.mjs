// O assunto de cada resposta e a lista da Mesa do computador. Servidor de verdade; Hermes e carteiro de mentira.
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { INSTRUCAO_ASSUNTO, assuntoDe, lerAssunto, resultadoCurto, semMarcas, vocabulario } from '../../src/assunto.js';
import { textoDoAviso } from '../../src/avisos.js';
import { cena } from './controle-cena.mjs';

async function casa(t) {
  const c = await cena(t); c.env.CARTEIRO = async () => ({ texto: '#0 99', uso: {} });
  const api = async (m, p, b) => { const r = await c.api(m, '/hermes' + p, b); return { s: r.status, ...r.j }; };
  return { c, api, ver: async tela => { const r = await api('GET', `/mesa?tela=${tela}&marca=&v=2`); assert.equal(r.s, 200, JSON.stringify(r).slice(0, 300)); return r; },
    async conversa(titulo) { const id = await c.conversa(titulo); await api('PATCH', '/conversas/' + id, { titulo }); return id; },
    async fala(conv, texto, resposta) { const r = await api('POST', `/conversas/${conv}/enviar`, { texto }); assert.equal(r.s, 202); Object.assign(c.h.runs.get(r.run_id), { status: 'completed', output: resposta }); await api('GET', '/execucoes/' + r.run_id); return r.run_id; },
    vira: (run, texto) => c.db.prepare('UPDATE hermes_runs SET texto = ? WHERE run_id = ?').run(texto, run) };
}
const instrucoes = (q, run) => q.c.h.runs.get(run).corpo.instructions;

test('a marca sai do texto, da notificação e do que se guarda; o assunto vem limpo', () => {
  const t = 'Pronto.\n\n[[titulo: Jogo]]\n[[assunto: "Dificuldade do chefe da segunda fase."]]\n[[destaque: arq_1 | nome: x]]';
  assert.equal(semMarcas(t), 'Pronto.'); assert.equal(lerAssunto(t), 'Dificuldade do chefe da segunda fase'); assert.doesNotMatch(textoDoAviso(t), /\[\[|assunto|destaque/);
  for (const x of ['', 'nada', '[[assunto: ]]', '[[assunto: ...]]', '[[assunto: isso]]']) assert.equal(lerAssunto(x), '', x);
  const longo = lerAssunto(`[[assunto: ${'palavra '.repeat(20)}]]`); assert.ok(longo.length <= 80 && longo.endsWith('palavra'));
  assert.match(INSTRUCAO_ASSUNTO, /\[\[assunto: \.\.\.\]\]/);
});
test('a regra aprovada: trabalho, o que ela escreveu, pergunta inteira, trabalho citado, conversa', () => {
  const vocab = vocabulario(['Economia de energia', 'Prova de amostragem']), a = o => assuntoDe({ vocab, ...o });
  assert.equal(a({ eu: '[[app]] O agente "Progresso: medir a leitura repetida" terminou. Resultado', dela: 'Outra coisa aqui' }), 'Medir a leitura repetida');
  assert.equal(a({ eu: 'O que cai na prova de amostragem?', dela: 'Matéria da prova de amostragem' }), 'Matéria da prova de amostragem');
  assert.equal(a({ eu: 'Oi, o que cai na prova de amostragem?' }), 'O que cai na prova de amostragem?');
  assert.equal(a({ eu: 'O que cai no jantar de sábado?' }), '', 'pergunta sem palavra conhecida não diz de que se trata');
  assert.equal(a({ eu: 'E isso muda os tokens?' }), ''); assert.equal(a({ eu: 'Não chegou notificação' }), '');
  assert.equal(a({ eu: 'Pode', antes: 'Medir a leitura repetida', resposta: 'A leitura caiu pela metade.' }), 'Medir a leitura repetida'); assert.equal(a({ eu: 'Pode', antes: 'Medir a leitura repetida', resposta: 'Marquei o dentista.' }), '');
});
test('igual ao código da maquete em 24 casos', () => {
  const f = new Function(readFileSync(new URL('./dados/assunto-da-maquete.js', import.meta.url), 'utf8') + ';return ASSUNTO')(), nomes = ['Economia de energia', 'Prova de amostragem', 'Viagem a Paraty'], v1 = f.vocab(nomes), v2 = vocabulario(nomes);
  const eus = ['Quanto a economia de energia rendeu ontem?', 'Pode', 'Ei, me explica a prova de amostragem?', 'E a viagem?', '[[app]] O agente "Roteiro" falhou. x', 'Beleza, quanto tempo leva a viagem até Paraty? Quero saber.', 'O que é isso da prova?', 'Vai ter prova na sexta ou não vai ter, né?'];
  for (const eu of eus) for (const antes of ['', 'Contar tokens por conversa', 'Reservar pousada']) { const m = f(eu, antes || null, 'CONVERSA', v1, 'A pousada aceita gato.'), s = assuntoDe({ eu, antes, vocab: v2, resposta: 'A pousada aceita gato.' }); assert.equal(s || 'CONVERSA', m.t, eu + ' / ' + antes); }
});
test('a linha do resultado para numa pausa, nunca onde o sentido mudaria', () => {
  assert.equal(resultadoCurto('Pronto: a planilha ficou com três abas. Resto.'), 'A planilha ficou com três abas');
  assert.equal(resultadoCurto('A leitura repetida caiu pela metade, com a medida feita três vezes em cada conversa. Fim.'), 'A leitura repetida caiu pela metade');
  for (const x of ['A bateria terminou de manhã, só que travou sem encerrar o último dos testes.', 'O sofá cabe na parede da sala, mas só sem o módulo da ponta e com a tomada livre.', 'Dá para mudar a data da passagem, se você ligar antes das oito da manhã de sexta.', 'Não dá para trocar a passagem agora, porque a loja já fechou o sistema de vendas.']) assert.equal(resultadoCurto(x), x.replace(/\.$/, ''), 'inteira: ' + x);
  assert.equal(resultadoCurto('## Semana\n\n| a | b |\n|---|---|'), 'Semana'); assert.equal(resultadoCurto(''), '');
});

test('a instrução só vai depois que uma tela nova abriu, e a mesma até o fim', async t => {
  const q = await casa(t), a = await q.conversa('Jogo'); const r0 = await q.fala(a, 'oi', 'Certo.'); assert.ok(instrucoes(q, r0).length > 200); assert.doesNotMatch(instrucoes(q, r0), /\[\[(assunto|destaque)/, 'o app de antes mostraria a marca');
  await q.ver('bancada'); const r1 = await q.fala(a, 'e agora?', 'Certo.'), r2 = await q.fala(a, 'e depois?', 'Certo.'); assert.equal(instrucoes(q, r1).split('[[assunto: ...]]').length, 2); assert.match(instrucoes(q, r1), /\[\[destaque: /); assert.equal(instrucoes(q, r2), instrucoes(q, r1), 'igual de uma mensagem para a outra: fica no cache');
});
test('gravado junto da resposta, sem a marca em lugar nenhum', async t => {
  const q = await casa(t), a = await q.conversa('Jogo'); const r = await q.fala(a, 'x', 'O chefe cai em dez golpes.\n\n[[titulo: Jogo]]\n[[assunto: Dificuldade do chefe]]');
  const g = q.c.db.prepare('SELECT * FROM mesa_respostas WHERE run_id = ?').get(r); assert.equal(g.assunto, 'Dificuldade do chefe'); assert.equal(g.texto, 'O chefe cai em dez golpes.');
  const f = (await q.ver('bancada')).falas[0]; assert.deepEqual([f.assunto, f.curto, f.ao_todo, f.resposta], ['Dificuldade do chefe', 'O chefe cai em dez golpes', 1, 'O chefe cai em dez golpes.']);
  const linha = q.c.db.prepare('SELECT saida, trecho FROM hermes_runs WHERE run_id = ?').get(r); assert.doesNotMatch(JSON.stringify(linha), /assunto/);
});
test('o que é de antes ganha o assunto na primeira leitura, uma vez só; sem regra que sirva, vale o nome da conversa', async t => {
  const q = await casa(t), a = await q.conversa('Prova de amostragem'), r = await q.fala(a, 'O que cai na prova de amostragem?', 'Os capítulos 3 a 6.'), r2 = await q.fala(a, 'Pode', 'Feito e conferido.');
  q.c.db.exec('DELETE FROM mesa_respostas'); let f = (await q.ver('bancada')).falas; assert.equal(f.find(x => x.run === r).assunto, 'O que cai na prova de amostragem?'); assert.equal(f.find(x => x.run === r2).assunto, '');
  q.c.db.exec("UPDATE mesa_respostas SET assunto = 'gravado' WHERE run_id = '" + r + "'"); f = (await q.ver('bancada')).falas; assert.equal(f.find(x => x.run === r).assunto, 'gravado');
});
test('por conversa: as sete últimas, as quarenta mais novas e quantas são; a notícia do trabalho entra sem a fala do app', async t => {
  const q = await casa(t), a = await q.conversa('Cheia'), b = await q.conversa('Outra'); let n; for (let i = 0; i < 12; i++) await q.fala(b, 'p' + i, 'Velha ' + i + '.'); q.c.db.exec('UPDATE hermes_runs SET created = created - 7200000, fim = fim - 7200000');
  for (let i = 0; i < 45; i++) n = await q.fala(a, 'q' + i, 'Resposta número ' + i + '.'); q.vira(n, '[[app]] O agente "Medir os golpes" terminou. Resultado dele: x'); q.c.db.prepare('UPDATE mesa_respostas SET assunto = NULL WHERE run_id = ?').run(n);
  const p = await q.ver('bancada'), daB = p.falas.filter(f => f.conversa.id === b), daA = p.falas.filter(f => f.conversa.id === a); assert.equal(daB.length, 7); assert.equal(daB[0].ao_todo, 12); assert.equal(daA.length, 40); assert.equal(daA[0].ao_todo, 45);
  const u = p.falas.at(-1); assert.deepEqual([u.run, u.assunto, u.texto, u.noticia], [n, 'Medir os golpes', '', true]);
  const cel = await q.ver('leitura'); assert.equal(cel.falas.length, 40); assert.equal(cel.falas.some(f => f.run === n), false, 'no celular ela continua em Agentes'); assert.equal(cel.falas.some(f => 'assunto' in f || 'ao_todo' in f || 'curto' in f), false, 'o celular recebe o de sempre');
});
