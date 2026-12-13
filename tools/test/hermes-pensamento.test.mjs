import { test } from 'node:test';
import assert from 'node:assert/strict';
import { fmtCusto, fmtTokens, fmtDuracao, juntarTurnos, linhaDoTempo, resumoPassos, ultimoPensamento } from '../../src/client/app/hermes-pensamento.js';

test('custo: formato pt-BR, nunca US$ 0,00', () => {
  assert.equal(fmtCusto(0.1832), '≈ US$ 0,18');
  assert.equal(fmtCusto(1.5), '≈ US$ 1,50');
  assert.equal(fmtCusto(0.004), '< US$ 0,01');
  assert.equal(fmtCusto(0), '');
  assert.equal(fmtCusto(null), '');
  assert.equal(fmtCusto(NaN), '');
});

test('tokens e duração', () => {
  assert.equal(fmtTokens(980), '980');
  assert.equal(fmtTokens(41771), '41,8 mil');
  assert.equal(fmtTokens(1250000), '1,25 mi');
  assert.equal(fmtDuracao(800), '1 s');
  assert.equal(fmtDuracao(12000), '12 s');
  assert.equal(fmtDuracao(72000), '1 min 12 s');
  assert.equal(fmtDuracao(120000), '2 min');
  assert.equal(fmtDuracao(null), '');
});

test('turno: junta passos, texto, custo e duração desde a mensagem do dono', () => {
  const t = juntarTurnos([
    { id: '1', papel: 'dono', texto: 'oi', em: 1000 },
    { id: '2', papel: 'hermes', texto: '', ferramentas: ['terminal'], pensamento: 'Vou olhar.', em: 3000 },
    { id: '3', papel: 'hermes', texto: 'Parte 1', ferramentas: [], em: 5000 },
    { id: '4', papel: 'hermes', texto: 'Parte 2', ferramentas: ['terminal', 'read_file'], pensamento: 'Agora leio.', em: 13000, custo: { usd: 0.2 } },
    { id: '5', papel: 'dono', texto: 'valeu', em: 20000 },
    { id: '6', papel: 'hermes', texto: 'De nada', ferramentas: [], em: 22000 },
  ]);
  assert.equal(t.length, 4);
  const r = t[1];
  assert.equal(r.texto, 'Parte 1\n\nParte 2');
  assert.deepEqual(r.ferramentas, ['terminal', 'read_file']);
  assert.equal(r.passos.length, 2);
  assert.equal(r.passos[0].pensamento, 'Vou olhar.');
  assert.equal(r.custo.usd, 0.2);
  assert.equal(r.duracao, 12000);
  assert.equal(r.id, '4');
  assert.equal(t[3].passos.length, 0);
  assert.equal(t[3].duracao, 2000);
});

test('turno: bolha ao vivo não se mistura', () => {
  const t = juntarTurnos([{ papel: 'dono', texto: 'a', em: 1 }, { papel: 'hermes', texto: 'x', em: 2 }, { papel: 'hermes', texto: '', live: true, em: 3 }]);
  assert.equal(t.length, 3);
  assert.ok(t[2].live);
});

test('linha do tempo: pensamento antes da ferramenta; ferramentas da sondagem só sem fluxo', () => {
  const passos = [{ em: 100, pensamento: 'Penso', ferramentas: ['terminal'] }, { em: 300, pensamento: 'Depois', ferramentas: [] }];
  const comFluxo = linhaDoTempo([{ tool: 'terminal', ini: 100, fim: 200 }], passos);
  assert.deepEqual(comFluxo.map(i => i.tipo), ['pensamento', 'ferramenta', 'pensamento']);
  const semFluxo = linhaDoTempo([], passos);
  assert.deepEqual(semFluxo.map(i => i.tipo + ':' + (i.tool || i.texto)), ['pensamento:Penso', 'ferramenta:terminal', 'pensamento:Depois']);
});

test('resumo e último pensamento', () => {
  assert.equal(resumoPassos([{ pensamento: 'a', ferramentas: ['x', 'y'] }, { pensamento: '', ferramentas: ['z'] }], 42000), 'Pensou por 42 s · 3 etapas');
  assert.equal(resumoPassos([{ pensamento: '', ferramentas: ['x'] }], 5000), 'Trabalhou por 5 s · 1 etapa');
  assert.equal(resumoPassos([{ pensamento: 'a', ferramentas: [] }], null), 'Pensamento');
  assert.equal(ultimoPensamento([{ pensamento: 'primeiro' }, { pensamento: '  segundo\n  linha ' }, { pensamento: '' }]), 'segundo linha');
  assert.equal(ultimoPensamento([{ pensamento: 'x'.repeat(300) }], 10).length, 10);
});
