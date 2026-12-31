// A fila dos agentes por peso: vários leves juntos, um pesado por vez, ninguém começa com pouca memória e ninguém fica preso.
// Quem garante a vez dentro do notebook, com programas de verdade, é o vigia: tools/test/memoria_vigia_test.py (parte "vez").
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { execFile } from 'node:child_process';
import { mkdtempSync, rmSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { fileURLToPath } from 'node:url';
import { tocarFila } from '../../src/hermes.js';
import { INSTRUCAO_AGENTE, instrucoesUna } from '../../src/una.js';
import { cena } from './controle-cena.mjs';

const PY = fileURLToPath(new URL('../../servidor/rami/minha_vida.py', import.meta.url));

async function fila(t, c, conv) {
  c ??= await cena(t); conv ??= await c.conversa(); assert.equal((await c.por('app.max_agentes', 6)).status, 200); // seis vagas, neste servidor de mentira
  const criar = async (titulo, peso) => (await c.agente('POST', '/trabalhos', { conversa: conv, titulo, objetivo: 'faça ' + titulo, ...(peso ? { peso } : {}) })).j;
  const linha = titulo => c.db.prepare('SELECT * FROM hermes_trabalhos WHERE titulo = ?').get(titulo);
  const quem = estado => c.db.prepare('SELECT titulo FROM hermes_trabalhos WHERE estado = ? ORDER BY criado, titulo').all(estado).map(x => x.titulo);
  const anda = () => tocarFila(c.env);
  const acaba = async (titulo, como = { status: 'completed', output: 'feito' }) => { Object.assign(c.h.runs.get(linha(titulo).run_id), como); await anda(); };
  const inicios = titulo => [...c.h.runs.values()].filter(r => r.session_id === linha(titulo).conv_id).length;
  // a ordem de chegada é por milissegundo: aqui cada um chega depois do outro
  let relogio = 0; const chega = async (titulo, peso) => { const r = await criar(titulo, peso); c.db.prepare('UPDATE hermes_trabalhos SET criado = criado + ? WHERE titulo = ?').run(++relogio, titulo); return r; };
  return { c, conv, criar: chega, linha, quem, anda, acaba, inicios };
}

test('seis leves trabalham juntos; o sétimo espera e diz por quê', async t => {
  const f = await fila(t); for (const n of ['A', 'B', 'C', 'D', 'E', 'F']) assert.equal((await f.criar(n)).estado, 'em andamento', n);
  assert.match((await f.criar('G')).estado, /^na fila porque já há 6 agentes trabalhando; começa sozinho/); assert.equal(f.quem('rodando').length, 6);
  await f.acaba('C'); assert.deepEqual([f.linha('G').estado, f.quem('rodando').length], ['rodando', 6]);
});

test('segundo pesado espera o primeiro acabar, com vaga e memória sobrando, e a fila diz de quem é a vez', async t => {
  const f = await fila(t); assert.equal((await f.criar('Emulador', 'pesado')).estado, 'em andamento');
  assert.match((await f.criar('Vídeo', 'pesado')).estado, /^na fila porque só cabe um trabalho pesado por vez, e agora é a vez de "Emulador"; começa sozinho/);
  await f.anda(); await f.anda(); assert.deepEqual(f.quem('rodando'), ['Emulador']);
  await f.acaba('Emulador'); assert.deepEqual([f.quem('rodando'), f.inicios('Vídeo')], [['Vídeo'], 1]);
});

test('o leve passa na frente do pesado que espera, e o pesado não é esquecido: a primeira vez livre é dele', async t => {
  const f = await fila(t); await f.criar('P1', 'pesado'); await f.criar('P2', 'pesado');
  for (const n of ['L1', 'L2', 'L3', 'L4', 'L5']) assert.equal((await f.criar(n)).estado, 'em andamento', n);
  for (const n of ['L6', 'L7', 'L8']) await f.criar(n); // cheio: 1 pesado e 5 leves
  assert.deepEqual([f.quem('rodando').length, f.quem('fila')], [6, ['P2', 'L6', 'L7', 'L8']]);
  await f.acaba('L1'); assert.deepEqual([f.linha('L6').estado, f.linha('P2').estado], ['rodando', 'fila'], 'a vez do pesado ainda está ocupada: entra o leve');
  await f.acaba('P1'); assert.deepEqual([f.linha('P2').estado, f.linha('L7').estado], ['rodando', 'fila'], 'abriu a vez: o pesado, que chegou antes, entra na frente dos leves novos');
  await f.acaba('L2'); assert.equal(f.linha('L7').estado, 'rodando');
});

test('com menos de 4 GB livres ninguém começa, leve, pesado ou retomado; a memória volta e cada um entra na sua regra', async t => {
  const f = await fila(t); await f.criar('Velho', 'pesado'); await f.acaba('Velho'); f.c.h.memoria = 4095;
  assert.match((await f.criar('Leve')).estado, /pouca memória livre/); assert.match((await f.criar('Pesado', 'pesado')).estado, /pouca memória livre/);
  await new Promise(r => setTimeout(r, 20)); // a hora do Pesado foi empurrada 3 ms acima: numa máquina rápida o Velho, retomado em seguida, ficava com hora menor que a dele
  assert.match((await f.c.agente('POST', `/trabalhos/${f.linha('Velho').conv_id}/corrigir`, { texto: 'continue' })).j.como, /pouca memória livre/);
  await f.anda(); assert.deepEqual([f.quem('rodando'), f.quem('fila').length], [[], 3]);
  f.c.h.memoria = 4096; await f.anda(); assert.deepEqual([f.linha('Leve').estado, f.linha('Pesado').estado, f.linha('Velho').estado], ['rodando', 'rodando', 'fila'], 'o retomado continua pesado e espera a vez');
  await f.acaba('Pesado'); assert.deepEqual([f.linha('Velho').estado, f.inicios('Velho')], ['rodando', 2]);
});

test('quem segura a vez morre: falhou, sumiu num reinício do Hermes ou caiu com o notebook. O próximo pesado começa', async t => {
  for (const [como, morre] of [['falhou', { status: 'failed', error: 'caiu' }], ['parado', { status: 'cancelled' }]]) {
    const f = await fila(t); await f.criar('P1', 'pesado'); await f.criar('P2', 'pesado'); await f.acaba('P1', morre); assert.deepEqual([f.linha('P1').estado, f.linha('P2').estado], [como, 'rodando']);
  }
  const s = await fila(t); await s.criar('P1', 'pesado'); await s.criar('P2', 'pesado'); s.c.h.runs.delete(s.linha('P1').run_id); await s.anda(); assert.deepEqual([s.linha('P1').estado, s.linha('P2').estado], ['falhou', 'rodando']);
  // o notebook caiu no meio: o Hermes volta sem saber da execução ("unknown") e nunca a encerra sozinho
  const f = await fila(t), min = 60e3; await f.criar('P1', 'pesado'); await f.criar('P2', 'pesado'); const run = f.linha('P1').run_id;
  Object.assign(f.c.h.runs.get(run), { status: 'unknown', admission_id: 'adm1', execution_generation: 7 });
  f.c.h.ligado = { pid: 2, desde: Date.now() - 5 * min }; await f.anda(); assert.equal(f.linha('P1').estado, 'rodando', 'nos primeiros minutos a guarda da obra ainda pode levantar o agente');
  f.c.h.ligado = { pid: 2, desde: Date.now() - 16 * min }; await f.anda();
  assert.deepEqual([f.linha('P1').estado, f.linha('P2').estado], ['falhou', 'rodando']); assert.match(f.linha('P1').resultado, /reiniciou no meio/);
  assert.deepEqual(f.c.h.runs.get(run).baixa, { admission_id: 'adm1', execution_generation: 7 }, 'dá baixa na execução perdida, senão o agente retomado nunca anda');
});

test('o servidor reinicia com gente trabalhando e gente na fila: nada se perde, nada começa duas vezes, a vez continua com quem estava', async t => {
  const f = await fila(t); await f.criar('P1', 'pesado'); await f.criar('P2', 'pesado'); await f.criar('P3', 'pesado'); f.c.h.memoria = 1000; await f.criar('L1');
  // o primeiro servidor morre sem se despedir (ninguém mais fala com ele); o segundo abre os mesmos dados
  const c = await cena(t, {}, { pasta: f.c.pasta, desde: 100 }); for (const [k, r] of f.c.h.runs) c.h.runs.set(k, r); c.h.memoria = 1000; const g = await fila(t, c, f.conv);
  await g.anda(); assert.deepEqual([g.quem('rodando'), g.quem('fila')], [['P1'], ['P2', 'P3', 'L1']]);
  c.h.memoria = 9000; await Promise.all([g.anda(), g.anda(), g.anda()]); assert.deepEqual([g.quem('rodando'), g.quem('fila')], [['P1', 'L1'], ['P2', 'P3']]);
  await g.acaba('P1'); await g.acaba('P2'); assert.deepEqual([g.quem('rodando'), ['P1', 'P2', 'P3', 'L1'].map(g.inicios)], [['P3', 'L1'], [1, 1, 1, 1]]);
});

test('várias telas e o relógio mexem na fila ao mesmo tempo: dois pesados nunca começam juntos', async t => {
  const f = await fila(t); f.c.h.memoria = 1000; for (const n of ['P1', 'P2', 'P3', 'P4']) await f.criar(n, 'pesado'); await f.criar('L1');
  f.c.h.memoria = 9000; await Promise.all(Array.from({ length: 8 }, f.anda)); assert.deepEqual(f.quem('rodando'), ['P1', 'L1']);
});

test('na lista: quem espera diz o motivo dele, e o leve que abriu algo pesado no meio diz que espera a vez', async t => {
  const f = await fila(t); await f.criar('Dono', 'pesado'); await f.criar('Outro', 'pesado'); await f.criar('Leve'); await f.criar('Quieto'); f.c.h.memoria = 1000; await f.criar('Novo');
  f.c.env.vezDoPesado = () => ({ dono: f.linha('Dono').conv_id, esperando: { [f.linha('Leve').conv_id]: Date.now() - 90e3 } });
  const l = Object.fromEntries((await f.c.ctl('GET', '/agentes')).j.ao_vivo.agentes.map(a => [a.titulo, a]));
  assert.match(l.Outro.passo, /^Na fila porque só cabe um trabalho pesado por vez, e agora é a vez de "Dono"/); assert.match(l.Novo.passo, /^Na fila porque o notebook está com pouca memória livre/);
  assert.equal(l.Leve.passo, 'Pausado até chegar a vez dele: só um trabalho pesado roda por vez, e agora é a vez de "Dono". Continua sozinho'); assert.equal(l.Quieto.passo, 'Começando');
  assert.deepEqual(['Dono', 'Outro', 'Leve'].map(n => l[n].peso), ['pesado', 'pesado', 'leve']);
  const ver = (await f.c.agente('GET', '/trabalhos/' + f.linha('Leve').conv_id)).j.agente; assert.match(ver.espera, /vez de "Dono"/);
  // a Rami lê o mesmo antes de responder ao dono
  await f.c.api('POST', `/hermes/conversas/${f.conv}/enviar`, { texto: 'como está?' }); const i = [...f.c.h.runs.values()].findLast(r => r.session_id === f.conv).corpo.input;
  assert.match(i, /"Outro" \(na fila\)\. Na fila porque só cabe um trabalho pesado/); assert.match(i, /"Leve" \(em andamento[^)]*\)\. Pausado até chegar a vez dele/);
  // a vez com quem não é agente (a bateria da madrugada, a própria Rami): sem inventar nome
  f.c.env.vezDoPesado = () => ({ dono: 'minha-vida-madrugada.service', esperando: { [f.linha('Leve').conv_id]: 1 } }); assert.match((await f.c.agente('GET', '/trabalhos/' + f.linha('Leve').conv_id)).j.agente.espera, /^pausado até chegar a vez dele: só um trabalho pesado roda por vez\. Continua sozinho$/);
});

test('o vigia pergunta quem ainda trabalha: só agente do app tem resposta', async t => {
  const f = await fila(t); await f.criar('A'); await f.criar('B'); await f.acaba('B'); const [a, b] = ['A', 'B'].map(n => f.linha(n).conv_id);
  assert.deepEqual((await f.c.agente('GET', `/memoria?sessoes=${a},${b},${f.conv},nada`)).j, { estados: { [a]: 'rodando', [b]: 'pronto' } }); assert.deepEqual((await f.c.agente('GET', '/memoria')).j, { estados: {} });
});

test('peso só tem dois valores, e quem não diz é leve', async t => {
  const f = await fila(t); await f.criar('A'); await f.criar('B', 'leve'); await f.criar('C', 'enorme'); await f.criar('D', 'pesado'); assert.deepEqual(['A', 'B', 'C', 'D'].map(n => f.linha(n).peso), [null, null, null, 'pesado']);
});

test('o comando da Rami leva o peso: --pesado em qualquer lugar da linha, e sem ele o agente é leve', async t => {
  const f = await fila(t), casa = mkdtempSync(join(tmpdir(), 'mv-h-')); t.after(() => rmSync(casa, { recursive: true, force: true }));
  const porta = await new Promise(r => f.c.app.servidor.listen(0, '127.0.0.1', () => r(f.c.app.servidor.address().port)));
  writeFileSync(join(casa, '.env'), `MINHA_VIDA_AGENT_TOKEN=token-do-agente-de-teste\nMINHA_VIDA_URL=http://127.0.0.1:${porta}\n`);
  const mv = (...a) => new Promise(r => execFile('python3', ['-I', PY, 'agente', 'criar', '--conversa', f.conv, ...a], { env: { ...process.env, HERMES_HOME: casa, MINHA_VIDA_URL: '' } }, (e, out) => r(JSON.parse(out))));
  assert.equal((await mv('--pesado', '--titulo', 'App', '--objetivo', 'compile')).estado, 'em andamento'); assert.match((await mv('--titulo', 'Vídeo', '--objetivo', 'grave', '--pesado')).estado, /agora é a vez de "App"/); assert.equal((await mv('--titulo', 'Texto', '--objetivo', 'leia')).estado, 'em andamento');
  assert.deepEqual(['App', 'Vídeo', 'Texto'].map(n => f.linha(n).peso), ['pesado', 'pesado', null]);
});

test('a orientação diz à Rami quando marcar pesado, e ao agente o que fazer quando o comando dele é pausado', () => {
  const i = instrucoesUna('c1'); assert.match(i, /agente criar --conversa c1 .*\[--pesado\]/); assert.match(i, /na dúvida, não marque/i);
  assert.match(INSTRUCAO_AGENTE, /um por vez/); assert.match(INSTRUCAO_AGENTE, /process_manage/); assert.match(INSTRUCAO_AGENTE, /não abra de novo/);
});
