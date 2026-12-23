// Linha do tempo da resposta: histórico e fluxo ao vivo têm de montar os mesmos blocos.
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { limparMensagens } from '../../src/historico.js';
import { aplicarEvento, blocosDeMensagem, fundir, agrupar, resumoGrupo, nomeDaEtapa, fazendoAgora, textoDosBlocos, entregarSub, subsAbertos } from '../../src/client/app/hermes-blocos.js';
import { juntarTurnos } from '../../src/client/app/hermes-pensamento.js';
const real = JSON.parse(readFileSync(new URL('./dados/hermes-real.json', import.meta.url)));
const vivo = evs => { const b = []; for (const e of evs) aplicarEvento(b, e.event, e); return b; };
const gravado = linhas => limparMensagens(linhas.filter(x => x.role !== 'user')).reduce((b, m) => blocosDeMensagem(b, m), []);
const forma = b => b.map(x => x.t + ':' + (x.t === 'texto' ? x.texto.trim().slice(0, 12) : x.id));

test('texto e etapas ficam na ordem em que aconteceram', () => {
  const b = vivo(real.ferramentas.eventos);
  assert.equal(b[0].t, 'texto');
  assert.equal(b.at(-1).t, 'texto');
  assert.equal(b.filter(x => x.t === 'texto').length, 2);
  assert.ok(b.slice(1, -1).every(x => x.t === 'etapa' && x.fim));
});

test('duas ferramentas iguais ao mesmo tempo: cada fim fecha a sua, pelo id', () => {
  const b = [];
  const ev = (e, id, x = {}) => aplicarEvento(b, e, { tool: 'read_file', tool_call_id: id, timestamp: 100, ...x });
  ev('tool.started', 'a', { preview: 'a.js' }); ev('tool.started', 'b', { preview: 'b.js' });
  ev('tool.completed', 'b', { timestamp: 105, error: true });
  assert.equal(b[0].fim, 0);
  assert.equal(b[1].erro, true);
  assert.equal(fazendoAgora(b), 'Lendo a.js');
});

test('ferramenta que falhou aparece como erro, ao vivo e no histórico', () => {
  for (const b of [vivo(real.ferramentas.eventos), gravado(real.ferramentas.historico)]) {
    const e = b.filter(x => x.t === 'etapa' && x.erro);
    assert.equal(e.length, 1);
    assert.match(e[0].previa, /pasta-que-nao-existe/);
  }
});

test('fechar e reabrir em qualquer ponto chega à mesma tela', () => {
  const { eventos, historico } = real.ferramentas;
  const final = forma(gravado(historico));
  for (let corte = 0; corte <= eventos.length; corte += 3) {
    const t = eventos[Math.min(corte, eventos.length - 1)].timestamp;
    const h = gravado(historico.filter(m => m.timestamp <= t));
    // reaberto: o fluxo pode vir desde o começo ou só a partir dali
    for (const evs of [eventos, eventos.slice(corte)]) {
      const b = fundir(gravado(historico), fundir(h, vivo(evs)));
      assert.deepEqual(forma(b), final, 'corte ' + corte);
    }
  }
});

test('meio do trabalho: o que ainda não foi gravado fica no fim, sem repetir', () => {
  const { eventos, historico } = real.ferramentas;
  const b = fundir(gravado(historico.slice(0, 3)), vivo(eventos.slice(0, 8)));
  assert.deepEqual(b.map(x => x.t).slice(0, 2), ['texto', 'tarefas']);
  assert.equal(new Set(b.map(x => x.id || x.texto)).size, b.length);
  assert.equal(b.filter(x => x.t === 'texto').length, 1);
});

test('pedido de aprovação fica no ponto em que surgiu', () => {
  const v = [{ t: 'texto', texto: 'Vou apagar.' }, { t: 'etapa', id: 'x', tool: 'terminal', previa: 'rm', ini: 1, fim: 0 }, { t: 'aprovar', id: 'p1' }];
  const h = [{ t: 'texto', texto: 'Vou apagar.' }, { t: 'etapa', id: 'x', tool: 'terminal', previa: 'rm', ini: 1, fim: 2 }, { t: 'texto', texto: 'Feito.' }];
  assert.deepEqual(fundir(h, v).map(x => x.t), ['texto', 'etapa', 'aprovar', 'texto']);
});

test('dois subagentes: dois cartões, preenchidos quando o resultado chega, sem mensagem do dono', () => {
  const m = limparMensagens(real.subagentes.historico);
  const antes = juntarTurnos(m.slice(0, -1));
  assert.equal(subsAbertos(antes[1].blocos).length, 2);
  const t = juntarTurnos(m);
  assert.deepEqual(t.map(x => x.papel), ['dono', 'hermes']);
  const s = t[1].blocos.filter(x => x.t === 'sub');
  assert.equal(s.length, 2);
  assert.ok(s.every(x => x.fim && x.ok));
  assert.match(s[1].texto, /Paris/);
  assert.equal(new Set(s.map(x => x.id)).size, 2);
});

test('resultado que chega depois de outra mensagem do dono preenche o cartão antigo', () => {
  const m = limparMensagens(real.subagentes.historico);
  const t = juntarTurnos([...m.slice(0, -1), { id: 'z', papel: 'dono', texto: 'e aí?', em: m.at(-1).em - 5 }, m.at(-1)]);
  assert.deepEqual(t.map(x => x.papel), ['dono', 'hermes', 'dono']);
  assert.equal(subsAbertos(t[1].blocos).length, 0);
});

test('orientação no meio do trabalho não divide a resposta', () => {
  const t = juntarTurnos(limparMensagens([
    { id: 1, role: 'user', content: 'faça', timestamp: 1 },
    { id: 2, role: 'assistant', content: 'Começando.', timestamp: 2 },
    { id: 3, role: 'user', display_kind: 'steer', content: '[OUT-OF-BAND USER MESSAGE — a direct message from the user, delivered once]\nEm maiúsculas.\n[/OUT-OF-BAND USER MESSAGE]', timestamp: 3 },
    { id: 4, role: 'assistant', content: 'PRONTO', timestamp: 4 },
  ]));
  assert.equal(t.length, 2);
  assert.deepEqual(t[1].blocos.map(x => x.t), ['texto', 'voce', 'texto']);
  assert.equal(t[1].blocos[1].texto, 'Em maiúsculas.');
  assert.equal(t[1].texto, 'Começando.\n\nPRONTO');
});

test('grupos recolhidos, nomes em português e estado atual', () => {
  const g = agrupar(gravado(real.ferramentas.historico));
  const grupo = g.find(x => x.t === 'grupo');
  assert.match(resumoGrupo(grupo.itens), /^5 etapas, 4 s, 1 falhou$/);
  assert.deepEqual(nomeDaEtapa({ tool: 'read_file', previa: 'hermes.js', fim: 0 }), { nome: 'Lendo', detalhe: 'hermes.js' });
  assert.equal(nomeDaEtapa({ tool: 'terminal', previa: 'npm test', fim: 9 }).nome, 'Rodou os testes');
  assert.deepEqual(nomeDaEtapa({ tool: 'terminal', previa: 'x', comando: "python3 ~/.hermes/hub/minha_vida.py agente criar --objetivo 'rode npm test'", fim: 9 }), { nome: 'Chamou um agente', detalhe: '' });
  assert.equal(nomeDaEtapa({ tool: 'mcp__codegraph__codegraph_explore', previa: 'x', fim: 0 }).nome, 'Consultando o mapa do código');
  assert.equal(fazendoAgora([]), 'Pensando');
  assert.equal(textoDosBlocos([{ t: 'texto', texto: 'a ' }, { t: 'etapa' }, { t: 'texto', texto: 'b' }]), 'a\n\nb');
  const b = [];
  assert.equal(entregarSub(b, { id: 'd', resultados: [{ n: 1, ok: false, estado: 'failed', texto: 'x', ms: 0 }] }, 50), false);
  assert.equal(b[0].ok, false);
});
