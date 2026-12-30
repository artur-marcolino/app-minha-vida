// Imagem dentro da nota e a proposta da Rami (src/notas.js), com o servidor de verdade e o Hermes de mentira.
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { existsSync, mkdtempSync, readdirSync, rmSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { ligar } from '../../ferramentas/hermes-falso.mjs';
import { copiar } from '../../servidor/copia.mjs';
import { aplicarMudancas, lerResposta, limparImagens, rondaNotas, tipoDaImagem } from '../../src/notas.js';
import { montar } from './servidor-de-teste.mjs';

const DIA = 864e5, id = n => 'img_' + String(n).padStart(20, '0'), foto = (n = 300) => { const b = new Uint8Array(n).fill(7); b.set([0xff, 0xd8, 0xff, 0xe0]); return b; };
const nota = (body, mais) => ({ id: 'nota01', title: 'Paraty', body, pinned: false, updated: 5, ...mais });
async function comRami(t) {
  const log = console.log; console.log = () => {}; const h = await ligar(); console.log = log; h.demorar(10); t.after(() => h.fechar());
  const s = await montar(t, { segredos: h.env });
  const pedir = async (pid, corpo, pedido, mais) => { const r = await s.api('POST', '/notas/pedir', { id: pid, nota: 'nota01', titulo: 'Paraty', corpo, pedido, ...mais }); assert.ok(r.status < 300, JSON.stringify(r.j)); for (let i = 0; i < 100; i++) { const x = (await s.api('GET', '/notas/pedir/' + pid)).j; if (x.estado !== 'pensando') return x; await new Promise(k => setTimeout(k, 30)); } throw new Error('não respondeu'); };
  return { h, s, pedir };
}

test('as mudanças por linha mexem só no que dizem', () => {
  const c = 'a\nb\nc\nd';
  assert.equal(aplicarMudancas(c, []), c);
  assert.equal(aplicarMudancas(c, [{ de: 2, ate: 3, linhas: ['x'] }]), 'a\nx\nd'); assert.equal(aplicarMudancas(c, [{ de: 2, linhas: [] }]), 'a\nc\nd');
  assert.equal(aplicarMudancas(c, [{ depois: 0, linhas: ['1', '2'] }, { depois: 4, linhas: ['5'] }]), '1\n2\na\nb\nc\nd\n5');
  assert.equal(aplicarMudancas(c, [{ depois: 1, linhas: ['1'] }, { depois: 1, linhas: ['2\n3'] }, { de: 2, ate: 2, linhas: ['B'] }]), 'a\n1\n2\n3\nB\nc\nd', 'no mesmo lugar, na ordem em que vieram');
  assert.equal(aplicarMudancas('', [{ depois: 0, linhas: ['novo'] }]), 'novo');
  for (const ruim of [[{ de: 0, linhas: [] }], [{ de: 5, linhas: [] }], [{ depois: 5, linhas: [] }], [{ de: 1.5, linhas: [] }], [{ de: 2, ate: 1, linhas: [] }], [{ de: 1 }], [{ de: 1, ate: 3, linhas: [] }, { de: 3, linhas: [] }], [{ de: 1, ate: 3, linhas: [] }, { depois: 2, linhas: ['x'] }], 'x', null]) assert.throws(() => aplicarMudancas(c, ruim), JSON.stringify(ruim));
  const p = { corpo: c, titulo: 'T' };
  assert.deepEqual(lerResposta('```json\n{"diz":"Mais 1","mudancas":[{"depois":4,"linhas":["e"]}]}\n```', p), { diz: 'Mais 1', mudou: true, corpo: c + '\ne', titulo: undefined });
  assert.equal(lerResposta('{"diz":"São 4.","mudancas":[],"titulo":"T"}', p).mudou, false);
  for (const s of ['Claro!', '', null, '{"diz":"x","mudancas":[{"de":9,"linhas":[]}]}', '{quebrado']) assert.equal(lerResposta(s, p), null, String(s));
});

test('imagem: vai e volta igual, não duplica, só imagem de verdade e só para ele', async t => {
  const s = await montar(t), f = foto();
  assert.equal((await s.api('PUT', '/notas/imagens/' + id(1), f)).status, 201); assert.equal((await s.api('PUT', '/notas/imagens/' + id(1), f)).j.repetido, true);
  assert.equal((await s.api('PUT', '/notas/imagens/' + id(1), foto(400))).status, 409);
  const v = await s.api('GET', '/notas/imagens/' + id(1)); assert.deepEqual([v.status, v.h.get('content-type'), v.b.equals(Buffer.from(f)), v.h.get('x-content-type-options')], [200, 'image/jpeg', true, 'nosniff']);
  assert.equal((await s.agente('GET', '/imagens/' + id(1))).b.length, 300, 'a Rami também vê');
  assert.equal((await s.api('GET', '/notas/imagens/' + id(9))).status, 404); assert.equal((await s.api('GET', '/notas/imagens/..%2F..%2Fbanco.sqlite')).status, 404);
  assert.equal((await s.api('PUT', '/notas/imagens/arq_1', f)).status, 400);
  const sem = await s.app.worker.fetch(new Request('http://127.0.0.1/api/notas/imagens/' + id(1)), s.env, s.app.ctx); assert.equal(sem.status, 401, 'sem entrar, não vê');
  for (const x of ['<svg xmlns="http://www.w3.org/2000/svg"/>', '<html>', 'GIF', '']) assert.equal((await s.api('PUT', '/notas/imagens/' + id(2), new TextEncoder().encode(x))).status, 415, x);
  assert.deepEqual([[0x89, 0x50, 0x4e, 0x47], [...'RIFF0000WEBP'].map(c => c.charCodeAt(0)), [...'GIF89a'].map(c => c.charCodeAt(0)), [0, 0, 0, 0, ...[...'ftypavif'].map(c => c.charCodeAt(0))]].map(b => tipoDaImagem(new Uint8Array(b))), ['image/png', 'image/webp', 'image/gif', 'image/avif']);
  assert.equal((await s.api('PUT', '/notas/imagens/' + id(3), foto(20 * 1024 * 1024 + 1))).status, 413);
});

test('a cópia de segurança leva a imagem, e a que ninguém usa só some depois de 30 dias', async t => {
  const s = await montar(t), destino = mkdtempSync(join(tmpdir(), 'mv-copia-')), agora = Date.now(), tem = n => !!s.db.prepare('SELECT 1 FROM nota_img WHERE id = ?').get(id(n)) && existsSync(join(s.pasta, 'arquivos', id(n)));
  t.after(() => rmSync(destino, { recursive: true, force: true }));
  for (const n of [1, 2, 3]) await s.api('PUT', '/notas/imagens/' + id(n), foto(300 + n));
  await s.por('notes', { items: [nota(`olha\n![Foto](imagem:${id(1)}?800x600)`)], groups: [], at: 1 }); await s.por('propostas', { items: [{ id: 'p1', nota: 'nota01', base: '', corpo: `![Foto](imagem:${id(2)})`, criado: agora }], at: 1 });
  const c = copiar(s.pasta, destino); assert.deepEqual([c.anexos, c.novos, c.faltam], [3, 3, []]); assert.equal(readdirSync(join(destino, 'app-arquivos')).length, 3);
  await rondaNotas(s.env, agora); assert.ok(tem(3)); await limparImagens(s.env, agora + 29 * DIA); assert.ok(tem(3));
  // apagou a nota, e desfez uma semana depois: a foto não some
  await s.por('notes', { items: [], groups: [], at: 2 }); await limparImagens(s.env, agora + 29 * DIA); await s.por('notes', { items: [nota(`![Foto](imagem:${id(1)})`)], groups: [], at: 3 }); await limparImagens(s.env, agora + 36 * DIA);
  assert.deepEqual([tem(1), tem(2), tem(3)], [true, true, false]); await limparImagens(s.env, agora + 90 * DIA); assert.ok(tem(1));
});

test('pedir à Rami: vira proposta, a nota não muda, e a nova toma o lugar da anterior', async t => {
  const { h, s, pedir } = await comRami(t), corpo = `Ir na quinta.\n## Levar\n- [x] Capa\n- [ ] Tênis\n![Foto](imagem:${id(1)}?800x600)\nFim.`;
  await s.por('notes', { items: [nota(corpo, { futuro: 1 })], groups: [], at: 1 });
  assert.deepEqual(await pedir('pedido1', corpo, 'põe pilha e boné'), { estado: 'pronta', diz: 'Mais 2', proposta: true });
  const [p] = (await s.doc('propostas')).items;
  assert.deepEqual({ ...p, criado: 0 }, { id: 'pedido1', nota: 'nota01', base: corpo, corpo: corpo.replace('Tênis\n', 'Tênis\n- [ ] Pilha\n- [ ] Bone\n'), diz: 'Mais 2', pedido: 'põe pilha e boné', criado: 0 });
  assert.equal((await s.doc('notes')).items[0].body, corpo, 'só vira texto quando ele aceita');
  assert.deepEqual(await pedir('pedido1', corpo, 'põe pilha e boné'), { estado: 'pronta', diz: 'Mais 2', proposta: true }, 'mandar de novo não pede outra vez'); assert.equal(h.estado().length, 1);
  await pedir('pedido2', corpo, 'tira capa com cerca'); await pedir('pedido3', corpo, 'tira capa'); const l = (await s.doc('propostas')).items; assert.deepEqual([l.length, l[0].id, l[0].corpo.includes('Capa')], [1, 'pedido3', false]);
  assert.deepEqual(await pedir('pedido4', corpo, 'mude o título para Paraty 2027'), { estado: 'pronta', diz: 'Título novo', proposta: true }); assert.equal((await s.doc('propostas')).items[0].titulo, 'Paraty 2027');
  assert.deepEqual(await pedir('pedido5', corpo, 'quantas linhas tem?'), { estado: 'pronta', diz: 'São 6 linhas.', proposta: false }); assert.equal((await s.doc('propostas')).items[0].id, 'pedido4', 'pergunta não apaga a proposta aberta');
  assert.equal((await pedir('pedido6', '', 'põe leite')).proposta, true); assert.equal((await s.doc('propostas')).items[0].corpo, '- [ ] Leite');
});

test('quando não dá certo, diz por quê e nada muda; app fechado, a ronda termina; desistir para', async t => {
  const { h, s, pedir } = await comRami(t);
  for (const [i, x] of ['falhar', 'enrolar', 'aprovar'].entries()) { const r = await pedir('ruim00' + i, 'a', x); assert.equal(r.estado, 'falhou', x); assert.ok(r.motivo); }
  assert.equal(await s.doc('propostas'), undefined);
  for (const c of [{}, { id: 'abc', nota: 'nota01', pedido: 'x' }, { id: 'valido1', nota: 'nota01', pedido: ' ' }, { id: 'valido1', nota: '../x/../y', pedido: 'x' }]) assert.equal((await s.api('POST', '/notas/pedir', c)).status, 400);
  assert.equal((await s.api('POST', '/notas/pedir', { id: 'grande1', nota: 'nota01', corpo: 'x'.repeat(100_001), pedido: 'x' })).status, 413);
  await s.api('POST', '/notas/pedir', { id: 'fechou1', nota: 'nota01', corpo: 'a', pedido: 'põe leite' }); await new Promise(k => setTimeout(k, 400)); await rondaNotas(s.env); assert.equal((await s.doc('propostas')).items[0].id, 'fechou1');
  h.demorar(60_000); await s.api('POST', '/notas/pedir', { id: 'longo01', nota: 'nota01', corpo: 'a', pedido: 'põe café' }); await s.api('DELETE', '/notas/pedir/longo01'); await new Promise(k => setTimeout(k, 150));
  assert.equal(h.estado().at(-1).status, 'cancelled'); assert.equal((await s.api('GET', '/notas/pedir/longo01')).status, 404);
  await s.api('POST', '/notas/pedir', { id: 'longo02', nota: 'nota01', corpo: 'a', pedido: 'põe café' }); await rondaNotas(s.env, Date.now() + 200e3); assert.match((await s.api('GET', '/notas/pedir/longo02')).j.motivo, /demorou/);
  await rondaNotas(s.env, Date.now() + 2 * DIA); assert.equal(s.db.prepare("SELECT count(*) n FROM kv WHERE k LIKE 'nota_pedido%'").get().n, 0);
});

test('sem o Hermes, o pedido diz na hora e pode ser repetido', async t => {
  const s = await montar(t), c = { id: 'pedido1', nota: 'nota01', corpo: 'a', pedido: 'põe leite' };
  for (let i = 0; i < 2; i++) assert.deepEqual([(await s.api('POST', '/notas/pedir', c)).j.error.code], ['hermes_off']);
});

test('pela conversa, a Rami propõe em vez de gravar', async t => {
  const s = await montar(t), corpo = `a\n![Foto](imagem:${id(1)})`; await s.por('notes', { items: [nota(corpo)], groups: [], at: 1 });
  const r = await s.agente('POST', '/propostas', { nota: 'nota01', texto: 'a\r\nb', resumo: 'Entra b' }); assert.equal(r.status, 201); assert.match(r.j.aviso, /uma imagem sai/);
  const [p] = (await s.doc('propostas')).items; assert.deepEqual([p.base, p.corpo, p.diz, p.titulo], [corpo, 'a\nb', 'Entra b', undefined]); assert.equal((await s.doc('notes')).items[0].body, corpo);
  assert.equal((await s.agente('POST', '/propostas', { nota: 'nota01', titulo: 'Novo', resumo: 'Título' })).status, 201); assert.deepEqual((await s.doc('propostas')).items.map(x => [x.titulo, x.corpo]), [['Novo', corpo]]);
  for (const [x, st] of [[{ nota: 'nao' }, 404], [{ nota: 'nota01', resumo: 'x' }, 400], [{ nota: 'nota01', texto: corpo, resumo: 'x' }, 400], [{ nota: 'nota01', texto: 'x' }, 400]]) assert.equal((await s.agente('POST', '/propostas', { texto: undefined, ...x })).status, st, JSON.stringify(x));
  assert.equal((await s.api('POST', '/agente/propostas', { nota: 'nota01', texto: 'x', resumo: 'x' })).status, 401, 'só com o token dela');
});
