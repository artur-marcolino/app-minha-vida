// Histórico do Hermes -> tela do chat, com linhas reais gravadas em tools/test/dados/hermes-real.json.
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { limparMensagens, lerDelegacao, autorDaMensagem, delegacoesAbertas, semSegredos, comEstado, semEstado } from '../../src/historico.js';
import { historicoParaEnvio } from '../../src/rami.js';
import { semMarcadorTitulo } from '../../src/hermes.js';
import { textoDoAviso } from '../../src/avisos.js';
const real = JSON.parse(readFileSync(new URL('./dados/hermes-real.json', import.meta.url)));

test('mensagem do dono vinda pela API continua do dono, mesmo com display_kind', () => {
  const m = limparMensagens(real.ferramentas.historico);
  assert.equal(real.ferramentas.historico[0].display_kind, 'internal_notification');
  assert.equal(m[0].papel, 'dono');
  assert.equal(m.filter(x => x.papel === 'dono').length, 1);
});

test('resultado de subagente nunca vira mensagem do dono', () => {
  const m = limparMensagens(real.subagentes.historico);
  assert.equal(m.filter(x => x.papel === 'dono').length, 1);
  const fim = m.find(x => x.papel === 'sistema');
  assert.equal(fim.sub.resultados.length, 2);
  assert.deepEqual(fim.sub.resultados.map(r => r.ok), [true, true]);
  assert.match(fim.sub.resultados[1].texto, /^A capital da França é Paris\.$/);
  assert.equal(fim.sub.resultados[0].ms, 1630);
  const envio = m.flatMap(x => x.chamadas || []).find(c => c.nome === 'delegate_task');
  assert.equal(envio.sub.id, fim.sub.id);
  assert.equal(envio.sub.metas.length, 2);
  assert.deepEqual(delegacoesAbertas(m), []);
  assert.deepEqual(delegacoesAbertas(m.slice(0, -1)), [fim.sub.id]);
});

test('cada chamada leva o próprio resultado, e a que falhou fica marcada', () => {
  const c = limparMensagens(real.ferramentas.historico).flatMap(x => x.chamadas || []);
  const ls = c.find(x => x.nome === 'terminal' && /pasta-que-nao-existe/.test(x.comando));
  assert.equal(ls.erro, true);
  assert.match(ls.saida, /Arquivo ou diretório inexistente/);
  const date = c.find(x => x.comando === 'date');
  assert.equal(date.erro, undefined);
  assert.match(date.saida, /dez 2026/);
  assert.equal(c.find(x => x.nome === 'read_file').previa, 'hostname');
});

test('a lista de tarefas sai de dentro de tool_call com os estados', () => {
  const c = limparMensagens(real.ferramentas.historico).flatMap(x => x.chamadas || []).filter(x => x.nome === 'todo_list');
  assert.equal(c.length, 2);
  assert.equal(c[0].tarefas[0].estado, 'in_progress');
  assert.ok(c[1].tarefas.every(t => t.estado === 'completed'));
});

test('autor: tipos da máquina, texto parecido escrito pelo dono e mensagens ocultas', () => {
  assert.equal(autorDaMensagem({ role: 'user', content: '[SYSTEM] algo', display_kind: 'internal_notification' }), 'sistema');
  assert.equal(autorDaMensagem({ role: 'user', content: '[SYSTEM] o que é isso?' }), 'dono');
  assert.equal(autorDaMensagem({ role: 'user', content: 'x', display_kind: 'hidden' }), 'oculta');
  assert.equal(autorDaMensagem({ role: 'user', content: 'oi', display_kind: 'tipo_novo' }), 'dono');
  assert.deepEqual(limparMensagens([{ id: 1, role: 'user', content: '[[app]] continue' }]), []);
});

test('delegação com falha e texto sem o formato esperado', () => {
  const d = lerDelegacao('[ASYNC DELEGATION BATCH COMPLETE — deleg_ab12]\n\n--- ✗ TASK 1/1: Ler (o) site  (status=failed, api_calls=2, 61.5s) ---\nTempo esgotado');
  assert.deepEqual(d.resultados[0], { n: 1, meta: 'Ler (o) site', ok: false, estado: 'failed', ms: 61500, texto: 'Tempo esgotado' });
  assert.equal(lerDelegacao('[ASYNC DELEGATION COMPLETE — deleg_z]\nPronto').resultados[0].texto, 'Pronto');
});

test('segredos não chegam à tela', () => {
  for (const s of ['Authorization: Bearer abcdefghijklmnop123', 'API_KEY=supersecreta99', 'ghp_abcdefghijklmnopqrstuv', 'https://u:senha123@host/x']) {
    assert.ok(!/abcdefghijklmnop|supersecreta99|senha123/.test(semSegredos(s)), s);
  }
});

test('bloco de estado do app (hora, agentes): sai da tela, do aviso e do histórico reenviado, e o texto volta exatamente como ele escreveu', () => {
  const texto = 'Lista:\n\n- arroz  e  feijão\n\n[[app:estado]]\nisto eu mesmo escrevi\n[[/app:estado]]\nfim', com = comEstado(texto, 'Hora desta mensagem: 23:46.');
  const ler = (content, role = 'user') => limparMensagens([{ id: 1, role, content, timestamp: 1 }]).map(m => m.texto);
  assert.notEqual(com, texto); assert.deepEqual(ler(com), [texto]); assert.deepEqual(ler(texto), [texto]);
  assert.deepEqual(ler(comEstado('um', 'x') + '\n\n' + comEstado('dois', 'y')), ['um\n\ndois']); // o Hermes às vezes guarda duas mensagens como uma só
  assert.deepEqual(historicoParaEnvio([{ role: 'user', content: comEstado('oi', 'x') }, { role: 'assistant', content: 'olá' }]), [{ role: 'user', content: 'oi' }, { role: 'assistant', content: 'olá' }]);
  for (const x of ['[[app:estado]]', '[[/app:estado]]', '[[[app:estado]]', '[[[/app:estado]]]', 'a\n[[/app:estado]]\nb']) assert.equal(semEstado(comEstado('oi', x)), 'oi', x); // nome de agente com o marcador dentro
  assert.equal(comEstado('oi', ''), 'oi');
  // a Rami copiou o bloco na resposta: nem o balão nem a notificação mostram
  const eco = comEstado('Pronto.', 'x'); assert.equal(semMarcadorTitulo(eco + '\n[[titulo: Teste]]'), 'Pronto.'); assert.equal(textoDoAviso(eco), 'Pronto.');
});

test('notas da compressão que viraram mensagem dele (motor de 30/12) não aparecem; o que ele escreve sobre elas, sim', () => {
  const ler = content => limparMensagens([{ id: 1, role: 'user', content, timestamp: 1 }, { id: 2, role: 'assistant', content: 'oi', timestamp: 2 }]).map(m => m.texto);
  const notas = '[ANOTAÇÕES DO TRABALHO ATÉ AQUI]\n# Anotações\n- fato\n[FIM DAS ANOTAÇÕES]\n\n[O TRABALHO DE CADA RESPOSTA, EM UMA LINHA POR PASSO]\nResposta 1\n- terminal x => y\n[FIM]';
  assert.deepEqual(ler(notas), ['oi']); assert.deepEqual(ler('\n\n' + notas + '\n'), ['oi']);
  for (const t of ['[ANOTAÇÕES DO TRABALHO ATÉ AQUI]\nque texto é esse?', 'olha: ' + notas, notas + '\n\nisso apareceu para mim']) assert.deepEqual(ler(t), [t, 'oi']);
});
