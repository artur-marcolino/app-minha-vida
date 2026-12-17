// Testes da orquestração (src/orquestra.js) e do título automático das conversas (src/hermes.js).
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { validarOrquestra, montarOrquestra } from '../../src/orquestra.js';
import { tituloDoTexto, semMarcadorTitulo, limparMensagens } from '../../src/hermes.js';
import { semTitulo } from '../../src/client/app/markdown.js';

const H = 3600e3;
const agora = Date.UTC(2026, 11, 17, 14, 0, 0);

test('validarOrquestra descarta o que não presta e limita textos', () => {
  const d = validarOrquestra({ coletado: agora, sessoes: [
    { id: 'hz_1', agente: 'opus', inicio: agora - H, fim: agora - H / 2, papel: 'revisar', titulo: 'Revisão · app', passos: 12 },
    { id: 'x', agente: 'hacker', inicio: agora },
    { id: '', agente: 'opus', inicio: agora },
    { id: 'ag_2', agente: 'gemini', inicio: 'ontem' },
    { id: 'ag_3', agente: 'gemini', inicio: agora, ativo: true, papel: 'apagar tudo', titulo: 'a'.repeat(500) },
  ] });
  assert.equal(d.sessoes.length, 2);
  assert.equal(d.sessoes[1].papel, 'consultar');
  assert.equal(d.sessoes[1].titulo.length, 80);
  assert.throws(() => validarOrquestra({}), /Formato/);
});

test('montarOrquestra liga a revisão do Opus à conversa em que começou', () => {
  const hub = { recebido: agora - 30e3, coletado: agora - 30e3, sessoes: [
    { id: 'hz_r', agente: 'opus', papel: 'revisar', titulo: 'Revisão · app', inicio: agora - 10 * 60e3, fim: null, ativo: true },
    { id: 'ag_v', agente: 'gemini', papel: 'construir', titulo: 'Construção zzz · app', inicio: agora - 5 * H, fim: agora - 4.5 * H, ativo: false },
  ] };
  const runs = [{ run_id: 'run_a', conv_id: 'api_1', created: agora - 20 * 60e3, fim: null, status: 'running' }];
  const o = montarOrquestra({ hub, runs, titulos: { api_1: 'Redesenho do app' }, agora });
  const est = o.agentes.find(a => a.id === 'estela');
  const opus = o.agentes.find(a => a.id === 'opus');
  assert.equal(est.estado, 'trabalhando');
  assert.equal(opus.estado, 'trabalhando');
  assert.equal(opus.rotulo, 'Revisando');
  assert.equal(o.agentes.find(a => a.id === 'gemini').estado, 'livre');
  const t = o.trabalhos[0];
  assert.equal(t.titulo, 'Redesenho do app');
  assert.equal(t.estado, 'andamento');
  assert.equal(t.conversa_id, 'api_1');
  assert.deepEqual(t.etapas.map(e => [e.nome, e.agente, e.estado]), [['Revisar', 'opus', 'agora'], ['Responder', 'estela', 'futuro']]);
  assert.match(t.detalhe, /Revisando com Opus/);
  // a construção antiga do Gemini não cabe em nenhuma conversa: vira trabalho próprio concluído
  const g = o.trabalhos.find(x => x.agente === 'gemini');
  assert.equal(g.estado, 'concluido');
  assert.equal(o.linha.length, 3);
  assert.equal(o.computador, 'online');
});

test('montarOrquestra: aprovação pendente pede o dono; computador calado não deixa nada "ativo"', () => {
  const hub = { recebido: agora - 30 * 60e3, coletado: agora - 30 * 60e3, sessoes: [
    { id: 'hz_x', agente: 'astra', papel: 'consultar', inicio: agora - 40 * 60e3, fim: null, ativo: true },
  ] };
  const runs = [{ run_id: 'run_b', conv_id: 'api_2', created: agora - 60e3, fim: null, status: 'waiting_for_approval' }];
  const o = montarOrquestra({ hub, runs, titulos: {}, agora });
  assert.equal(o.agentes.find(a => a.id === 'estela').estado, 'precisa');
  assert.equal(o.agentes.find(a => a.id === 'astra').estado, 'livre');
  assert.equal(o.trabalhos[0].estado, 'precisa');
  assert.ok(o.trabalhos[0].etapas.some(e => e.nome === 'Sua aprovação' && e.estado === 'agora'));
  assert.equal(o.computador, 'sem-noticia');
  const solta = o.trabalhos.find(x => x.agente === 'astra');
  assert.equal(solta.estado, 'concluido');
  assert.ok(solta.fim >= solta.inicio);
});

test('montarOrquestra: trabalho delegado continua depois que a Estela respondeu', () => {
  const hub = { recebido: agora - 20e3, coletado: agora - 20e3, sessoes: [
    { id: 'ag_bg', agente: 'gemini', papel: 'construir', titulo: 'Construção · Hábitos', inicio: agora - 9 * 60e3, fim: null, ativo: true },
  ] };
  const runs = [{ run_id: 'run_c', conv_id: 'api_3', created: agora - 10 * 60e3, fim: agora - 8 * 60e3, status: 'completed' }];
  const o = montarOrquestra({ hub, runs, titulos: { api_3: 'Página de Hábitos' }, agora });
  const t = o.trabalhos[0];
  assert.equal(t.estado, 'andamento');
  assert.equal(t.fim, undefined);
  assert.match(t.detalhe, /Construindo com Gemini/);
  assert.equal(o.agentes.find(a => a.id === 'estela').estado, 'livre');
  assert.equal(o.agentes.find(a => a.id === 'gemini').estado, 'trabalhando');
});

test('montarOrquestra sem nada: equipe livre, listas vazias', () => {
  const o = montarOrquestra({ hub: null, runs: [], agora });
  assert.equal(o.agentes.length, 4);
  assert.ok(o.agentes.every(a => a.estado === 'livre'));
  assert.deepEqual(o.trabalhos, []);
  assert.equal(o.computador, 'sem-dados');
});

test('título automático: lê o último marcador e limpa', () => {
  assert.equal(tituloDoTexto('Feito.\n\n[[titulo: Redesenho do app Estela]]'), 'Redesenho do app Estela');
  assert.equal(tituloDoTexto('[[titulo: velho]]\nmais\n[[Título: "Planos de IA."]]'), 'Planos de IA');
  assert.equal(tituloDoTexto('sem marcador'), null);
  assert.equal(tituloDoTexto('[[titulo:  ]]'), null);
  assert.ok(tituloDoTexto('[[titulo: ' + 'palavra '.repeat(20) + ']]').length <= 60);
  assert.equal(semMarcadorTitulo('Oi\n\n[[titulo: X]]\n'), 'Oi');
  assert.equal(semMarcadorTitulo('Ver [[arquivo:arq_aaaaaaaaaaaaaaaaaaaa]]'), 'Ver [[arquivo:arq_aaaaaaaaaaaaaaaaaaaa]]');
  const m = limparMensagens([{ id: 1, role: 'assistant', content: 'Resposta\n[[titulo: Tema]]' }, { id: 2, role: 'user', content: '[[titulo: do dono]]' }]);
  assert.equal(m[0].texto, 'Resposta');
  assert.equal(m[1].texto, '[[titulo: do dono]]');
});

test('tela esconde o marcador, inclusive incompleto durante a resposta', () => {
  assert.equal(semTitulo('Oi\n\n[[titulo: Ajustes do app]]'), 'Oi');
  assert.equal(semTitulo('Oi\n\n[[titu'), 'Oi');
  assert.equal(semTitulo('Oi [['), 'Oi');
  assert.equal(semTitulo('Ver [[arquivo:arq_aaaaaaaaaaaaaaaaaaaa]] ok'), 'Ver [[arquivo:arq_aaaaaaaaaaaaaaaaaaaa]] ok');
  assert.equal(semTitulo('a\n[[Título: X]]\nb'), 'a\n\nb');
});
