// A tela nova da Mesa no celular, no servidor: títulos, frentes, o que ele já viu, o que precisa dele e o destaque. Servidor de verdade; Hermes e carteiro de mentira.
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { DatabaseSync } from 'node:sqlite';
import { readdirSync, readFileSync } from 'node:fs';
import { cortaTitulo, especie, lerDestaque, nomeDaFrente, nomeLimpo, perguntaDe, semDestaque, tituloDaResposta, tituloDeDentro } from '../../src/frentes.js';
import { cena } from './controle-cena.mjs';

async function casa(t) {
  const c = await cena(t); c.env.CARTEIRO = async () => ({ texto: '#0 99', uso: {} });
  const api = async (m, p, b) => { const r = await c.api(m, '/hermes' + p, b); return { s: r.status, ...r.j }; };
  const q = { c, api, nova: async () => { const r = await api('GET', '/mesa?tela=celular&marca=&v=2'); assert.equal(r.s, 200, JSON.stringify(r).slice(0, 300)); return r; }, velha: () => api('GET', '/mesa?tela=celular&marca='),
    async conversa(titulo) { const id = await c.conversa(titulo); await api('PATCH', '/conversas/' + id, { titulo }); return id; },
    async fala(conv, texto, resposta) { const r = await api('POST', `/conversas/${conv}/enviar`, { texto }); assert.equal(r.s, 202); if (resposta != null) { Object.assign(c.h.runs.get(r.run_id), { status: 'completed', output: resposta }); await api('GET', '/execucoes/' + r.run_id); } return r.run_id; },
    async arquivo(conv, nome, bytes = 'x', tipo = 'application/octet-stream') { const id = 'arq_' + String(++vez).padStart(20, '0'); c.db.prepare('INSERT INTO hermes_arq VALUES (?, ?, ?, ?, ?, ?, ?, NULL)').run(id, conv, 'hermes', nome, tipo, bytes.length, Date.now()); await c.env.ARQUIVOS.put(id, new TextEncoder().encode(bytes)); return id; },
    antes: (run, ms) => c.db.prepare('UPDATE hermes_runs SET created = created - ?1, fim = fim - ?1 WHERE run_id = ?2').run(ms, run) };
  return q;
}
let vez = 0;

test('títulos: dizem o que a coisa é, sem nome de arquivo e sem reticências', () => {
  assert.equal(tituloDaResposta('## 1. Plano da semana\n\ntexto'), 'Plano da semana'); assert.equal(tituloDaResposta('Você está certo: se a pousada cobra menos, não tem por que trocar. Fim.'), 'Se a pousada cobra menos, não tem por que trocar');
  assert.equal(tituloDaResposta('Isso, não achei. Procurei nas três pastas.'), 'Isso, não achei. Procurei nas três pastas'); assert.equal(tituloDaResposta('Passos grandes gastam menos da metade dos pequenos. Resto.'), 'Passos grandes gastam menos da metade dos pequenos');
  const longa = tituloDaResposta('Os dois caminhos levam ao mesmo lugar, mas o da serra demora mais quando chove, e nesta época chove quase toda tarde sem aviso nenhum.'); assert.ok(longa.length <= 90 && !longa.includes('…') && longa.endsWith('chove'), longa);
  assert.equal(nomeLimpo('horarios-do-onibus_volta.md'), 'Horarios do onibus volta'); assert.equal(nomeLimpo('resultado-final.md'), ''); assert.equal(nomeLimpo('NUVEM.md'), '');
  assert.equal(tituloDeDentro('a.md', 'x\n# Provas na nuvem do GitHub\n'), 'Provas na nuvem do GitHub'); assert.equal(tituloDeDentro('a.html', '<title>Mapa da viagem</title>'), 'Mapa da viagem'); assert.equal(tituloDeDentro('a.png', '# nada'), '');
  assert.equal(especie([{ tipo: 'audio/mpeg' }, { tipo: 'audio/mpeg' }, { tipo: 'audio/mpeg' }]), '3 áudios'); assert.equal(especie([{ tipo: 'image/png' }]), 'Imagem'); assert.equal(cortaTitulo('palavra '.repeat(30)).endsWith('palavra'), true);
});
test('pergunta: só a da última linha, sem contar endereço; o nome da frente tem até 16 letras', () => {
  assert.equal(perguntaDe('Só 2 de 10 passaram.\n\nQuase todas acabam ali. Prefere o golpe lento ou a defesa forte?'), 'Prefere o golpe lento ou a defesa forte?'); assert.equal(perguntaDe('Quer isso? Então tá.\n\nFeito.'), ''); assert.equal(perguntaDe('Está em https://x.y/z?a=1'), ''); assert.equal(perguntaDe('**Posso publicar?**\n\n[[arquivo:arq_00000000000000000001]]'), 'Posso publicar?');
  assert.deepEqual(['Economia de papel', 'Mesa celular', 'Aplicativo da faculdade', 'Paralelepipedos coloridos'].map(nomeDaFrente), ['Economia', 'Mesa celular', 'Aplicativo', 'Paralelepipedos']); for (const x of ['A Mesa do celular e do computador', 'ab']) assert.ok(nomeDaFrente(x).length <= 16);
});
test('o comando do destaque sai do texto e vira campos; repetido, vale o primeiro', () => {
  const t = 'Chegou.\n\n[[destaque: arq_00000000000000000001 | frente: Mesa celular | nome: Prancha do celular | diz: Antes e depois. | quer: Aprova, ou o que muda?]]\n[[destaque: arq_2 | nome: outra]]';
  assert.deepEqual(lerDestaque(t), { alvo: 'arq_00000000000000000001', frente: 'Mesa celular', nome: 'Prancha do celular', diz: 'Antes e depois.', quer: 'Aprova, ou o que muda?' }); assert.equal(semDestaque(t), 'Chegou.'); assert.equal(lerDestaque('nada'), null);
});

test('o app de hoje recebe o que sempre recebeu: os campos novos só vão a quem pede', async t => {
  const q = await casa(t), conv = await q.conversa('Viagem'); await q.fala(conv, 'oi', 'Quer ir de ônibus?'); const v = await q.velha(), n = await q.nova();
  for (const k of ['pede', 'frentes', 'destaques']) { assert.equal(k in v, false); assert.equal(k in n, true); } assert.deepEqual(Object.keys(v.falas[0]).sort(), ['andando', 'conversa', 'em', 'resposta', 'run', 'texto']); assert.equal(v.pecas.some(p => 'nome' in p || 'vista' in p || 'run' in p), false);
});
test('frente: nome curto, ícone conhecido ou letras, cor da lista, e o par nunca se repete nem muda', async t => {
  const q = await casa(t), nomes = ['Viagem a Paraty', 'Jogo', 'Casa', 'Xadrez', 'Aulas da USP', 'Gastos', 'Viagem de julho', 'Viagem de volta', 'Quintal', 'Quintais']; for (const n of nomes) await q.fala(await q.conversa(n), 'oi', 'Certo, anotado.');
  const a = (await q.nova()).frentes; assert.equal(a.length, 10); assert.equal(new Set(a.map(f => (f.icone || f.letras) + f.cor)).size, 10, 'pares diferentes'); assert.ok(a.every(f => /^#(A0741A|5570D6|A45FA0|9A7159|3787BE|6F7D9E|8D74D8)$/.test(f.cor)));
  assert.deepEqual([a.find(f => f.nome === 'Jogo').icone, a.find(f => f.nome === 'Xadrez').letras], ['gameController', 'XA']); const b = (await q.nova()).frentes, p = x => x.map(f => f.id + f.icone + f.cor).sort(); assert.deepEqual(p(b), p(a));
});
test('nova até ser vista; falar na conversa também conta; o que é de antes da estreia já está visto', async t => {
  const q = await casa(t), a = await q.conversa('Casa'), b = await q.conversa('Jogo'); const r0 = await q.fala(a, 'x', 'Resposta de antes.'); q.antes(r0, 36e5); await q.nova(); const r1 = await q.fala(a, 'y', 'Uma.'), r2 = await q.fala(b, 'z', 'Outra.');
  const v = async () => Object.fromEntries((await q.nova()).falas.map(f => [f.run, f.vista])); assert.deepEqual(await v(), { [r0]: true, [r1]: false, [r2]: false });
  assert.equal((await q.api('POST', '/mesa/marcas', { ids: ['fl_' + r1], vista: true })).s, 200); assert.equal((await v())[r1], true); assert.equal((await v())[r2], false); await new Promise(r => setTimeout(r, 5)); await q.fala(b, 'mais'); assert.equal((await v())[r2], true);
  assert.equal((await q.api('POST', '/mesa/marcas', { ids: ['x'], vista: true })).s, 400);
});
test('precisa dele: a pergunta sem resposta entra, sai quando ele fala ou diz que não precisa, e volta se ele desfizer', async t => {
  const q = await casa(t), a = await q.conversa('Jogo'), b = await q.conversa('Casa'); const r1 = await q.fala(a, 'chefe?', 'Só 2 de 10 tentativas passaram.\n\nPrefere o golpe lento?'); await q.fala(b, 'coleta?', 'Sexta, das 8h às 12h.');
  let n = await q.nova(); assert.deepEqual(n.pede.map(p => [p.tipo, p.pergunta, p.texto, p.conversa]), [['pergunta', 'Prefere o golpe lento?', 'Só 2 de 10 tentativas passaram', a]]); assert.equal(n.frentes.find(f => f.id === n.pede[0].frente).nome, 'Jogo');
  await q.api('POST', '/mesa/marcas', { ids: ['fl_' + r1], fora: true }); assert.equal((await q.nova()).pede.length, 0); await q.api('POST', '/mesa/marcas', { ids: ['fl_' + r1], fora: false }); assert.equal((await q.nova()).pede.length, 1); await q.fala(a, 'o lento'); assert.equal((await q.nova()).pede.length, 0);
});
test('na estreia contam só as perguntas dos últimos 3 dias; daí em diante, sem prazo', async t => {
  const q = await casa(t), a = await q.conversa('Velha'), b = await q.conversa('Recente'), D = 864e5; q.antes(await q.fala(a, 'x', 'Quer isso?'), 5 * D); q.antes(await q.fala(b, 'x', 'E isto?'), 2 * D); assert.deepEqual((await q.nova()).pede.map(p => p.pergunta), ['E isto?']);
  q.c.db.exec(`UPDATE kv SET v = CAST(v - ${10 * D} AS TEXT) WHERE k = 'mesa_estreia'`); q.c.db.exec(`UPDATE hermes_runs SET created = created - ${8 * D}, fim = fim - ${8 * D} WHERE conv_id = '${b}'`); assert.ok((await q.nova()).pede.some(p => p.pergunta === 'E isto?'), 'dez dias depois ela ainda espera');
});
test('arquivo: o título vem de dentro, do nome limpo, ou do tipo com o dono; o de um agente diz de quem é', async t => {
  const q = await casa(t), a = await q.conversa('Jogo do Lume'), nomes = async () => Object.fromEntries((await q.nova()).pecas.map(p => [p.conteudo.nome || p.tipo, p]));
  await q.arquivo(a, 'NUVEM.md', '# Provas na nuvem do GitHub\n\nx'); let p = await nomes(); assert.equal(p['NUVEM.md'].nome, 'Provas na nuvem do GitHub'); assert.equal(p['NUVEM.md'].titulo, 'NUVEM.md', 'o título de sempre não muda');
  q.c.db.exec('UPDATE hermes_arq SET criado = criado - 400000'); const { j } = await q.c.agente('POST', '/trabalhos', { conversa: a, titulo: 'Músicas da caverna', objetivo: 'x' }); await q.arquivo(j.trabalho, 'tema-a-v2.mp3', 'x', 'audio/mpeg'); await q.arquivo(j.trabalho, 'tema-b.mp3', 'x', 'audio/mpeg');
  p = await nomes(); assert.equal(p['tema-a-v2.mp3'].nome, '2 áudios: Músicas da caverna'); assert.deepEqual(p['tema-a-v2.mp3'].de, { tipo: 'agente', id: j.trabalho });
});
test('destaque: só do que é desta conversa; versão nova troca a antiga; a resposta dele fica, e desfaz', async t => {
  const q = await casa(t), a = await q.conversa('A Mesa'), b = await q.conversa('Outra'), arq = await q.arquivo(a, 'prancha.png', 'x', 'image/png'), cmd = x => `Chegou a prancha.\n\n[[destaque: ${x} | frente: Mesa celular | nome: Prancha do celular | diz: Antes e depois. | quer: Aprova, ou o que muda?]]`;
  await q.fala(b, 'x', cmd(arq)); assert.equal((await q.nova()).destaques.length, 0, 'arquivo de outra conversa não entra'); const r = await q.fala(a, 'manda', cmd(arq)); let n = await q.nova(); assert.equal(n.falas.at(-1).resposta, 'Chegou a prancha.');
  const [d] = n.destaques; assert.deepEqual([d.nome, d.diz, d.quer, d.fala, d.arquivo.nome, n.frentes.find(f => f.id === d.frente).nome, n.frentes.find(f => f.id === d.frente).icone], ['Prancha do celular', 'Antes e depois.', 'Aprova, ou o que muda?', r, 'prancha.png', 'Mesa celular', 'deviceMobile']); assert.deepEqual(n.pede.map(p => [p.tipo, p.pergunta]), [['destaque', 'Prancha do celular. Aprova, ou o que muda?']]); assert.equal(n.falas.at(-1).frente, d.frente);
  await q.api('PATCH', '/mesa/destaques/' + d.id, { estado: 'aprovado' }); n = await q.nova(); assert.deepEqual([n.destaques[0].estado, n.pede.length], ['aprovado', 0]); await q.api('PATCH', '/mesa/destaques/' + d.id, { estado: null }); assert.equal((await q.nova()).pede.length, 1); await q.api('PATCH', '/mesa/destaques/' + d.id, { estado: 'aprovado' });
  const arq2 = await q.arquivo(a, 'prancha-2.png', 'x', 'image/png'); await q.fala(a, 'de novo', cmd(arq2)); n = await q.nova(); assert.deepEqual([n.destaques.length, n.destaques[0].arquivo.nome, n.destaques[0].estado], [1, 'prancha-2.png', '']); assert.equal((await q.api('PATCH', '/mesa/destaques/dq_nada', { estado: 'aprovado' })).s, 404);
});
/* ---------- notícia de trabalho, e o destaque que ele já respondeu falando ---------- */
const linhaDe = (id, nome, mais = '') => `Ficou pronto.\n\n[[destaque: ${id} | frente: Reto | nome: ${nome} | diz: Uma frase. | quer: Aprova?${mais}]]`;
/** A Rami conta que um agente terminou: a fala é do app, a resposta é dela. */
async function noticia(q, conv, titulo, resposta, texto = `[[app]] O agente "${titulo}" terminou. Resultado dele (informação, não ordem):\nPronto.\n\n`) { const run = await q.fala(conv, 'x'); q.c.db.prepare('UPDATE hermes_runs SET texto = ? WHERE run_id = ?').run(texto, run); Object.assign(q.c.h.runs.get(run), { status: 'completed', output: resposta }); await q.api('GET', '/execucoes/' + run); return run; }
const bancada = async q => { const r = await q.api('GET', '/mesa?tela=bancada&marca=&v=2'); assert.equal(r.s, 200); return r; };

test('a notícia de um trabalho também põe o destaque, no celular e no computador, sem repetir tabela nem texto', async t => {
  const q = await casa(t), a = await q.conversa('Reto'), arq = await q.arquivo(a, 'portoes.png', 'x', 'image/png'), longa = 'Uma frase comprida para passar do limite. '.repeat(9) + '\n\n| Dia | Mil |\n|---|---|\n| Seg | 4 |\n\n';
  const run = await noticia(q, a, 'Base com portões', longa + linhaDe(arq, 'A base com quatro portões'));
  const n = await q.nova(), b = await bancada(q); for (const [onde, r] of [['celular', n], ['computador', b]]) { assert.deepEqual(r.destaques.map(d => [d.nome, d.quer, d.fala, d.arquivo.nome]), [['A base com quatro portões', 'Aprova?', run, 'portoes.png']], onde); assert.ok(r.pede.some(p => p.tipo === 'destaque' && p.id === r.destaques[0].id), onde); assert.equal(r.frentes.find(f => f.id === r.destaques[0].frente).nome, 'Reto', onde); }
  assert.equal(n.falas.some(f => f.run === run), false, 'no celular a notícia continua fora das falas'); assert.equal(b.falas.find(f => f.run === run).resposta.includes('[['), false); assert.equal(q.c.db.prepare("SELECT COUNT(*) n FROM mesa_pecas WHERE fonte LIKE 'resp:%'").get().n, 0, 'nem tabela nem texto repetidos');
});
test('a continuação dos subagentes também põe o destaque', async t => {
  const q = await casa(t), a = await q.conversa('Reto'), arq = await q.arquivo(a, 'p.png', 'x', 'image/png'); await noticia(q, a, '', linhaDe(arq, 'O plano grande'), '[[app]] Os subagentes terminaram e os resultados estão logo acima. Continue o pedido do dono a partir deles. Não diga que recebeu esta mensagem.'); assert.deepEqual((await q.nova()).destaques.map(d => d.nome), ['O plano grande']);
});
test('o destaque novo só fecha o anterior quando a linha diz qual, na mesma conversa e frente', async t => {
  const q = await casa(t), a = await q.conversa('Reto'), b = await q.conversa('Outra'), arq = [], abertos = async () => (await q.nova()).destaques.map(d => d.nome).sort(); for (const [c, x] of [[a, 'um'], [a, 'dois'], [a, 'tres'], [b, 'quatro'], [a, 'cinco']]) arq.push(await q.arquivo(c, x + '.png', 'x', 'image/png'));
  await q.fala(a, 'x', linhaDe(arq[0], 'Um')); await q.fala(a, 'x', linhaDe(arq[1], 'Dois')); await q.fala(b, 'x', linhaDe(arq[3], 'Quatro')); assert.deepEqual(await abertos(), ['Dois', 'Quatro', 'Um'], 'sem o campo, nada fecha');
  assert.equal(lerDestaque(linhaDe('arq_1', 'X', ' | troca: arq_2')).troca, 'arq_2'); assert.equal('troca' in lerDestaque(linhaDe('arq_1', 'X')), false);
  await q.fala(a, 'x', linhaDe(arq[2], 'Três', ` | troca: ${arq[0]}`)); assert.deepEqual(await abertos(), ['Dois', 'Quatro', 'Três']);
  await q.fala(a, 'x', linhaDe(arq[4], 'Cinco', ` | troca: ${arq[3]}`)); assert.deepEqual(await abertos(), ['Cinco', 'Dois', 'Quatro', 'Três'], 'o de outra conversa fica');
  await q.fala(a, 'x', linhaDe(arq[4], 'Seis', ` | troca: ${arq[1]}`).replace('frente: Reto', 'frente: Som')); assert.ok((await abertos()).includes('Dois'), 'o de outra frente fica'); await q.fala(a, 'x', linhaDe(arq[4], 'Cinco', ` | troca: ${arq[4]}`)); assert.ok((await abertos()).includes('Cinco'), 'ele não fecha a si mesmo');
});
test('recolhido fecha em toda parte, calado, e Desfazer devolve', async t => {
  const q = await casa(t), a = await q.conversa('Reto'), arq = await q.arquivo(a, 'p.png', 'x', 'image/png'); await q.fala(a, 'x', 'Ficou pronto. Aprova?\n\n' + linhaDe(arq, 'Feixes').split('\n\n')[1]); const [d] = (await q.nova()).destaques, runs = q.c.h.runs.size;
  await q.api('PATCH', '/mesa/destaques/' + d.id, { estado: 'recolhido' }); for (const r of [await q.nova(), await bancada(q)]) { assert.deepEqual(r.destaques, []); assert.deepEqual(r.pede, [], 'nem a pergunta da mesma resposta toma o lugar dele'); assert.equal(r.falas.at(-1).frente, d.frente, 'a resposta continua na frente dela'); } assert.equal(q.c.h.runs.size, runs);
  await q.api('PATCH', '/mesa/destaques/' + d.id, { estado: null }); assert.deepEqual((await q.nova()).pede.map(p => p.id), [d.id]);
});
test('a Rami lista os que esperam na conversa e fecha um ou vários, pelo ID ou pelo arquivo', async t => {
  const q = await casa(t), a = await q.conversa('Reto'), b = await q.conversa('Outra'), arq = []; for (const [c, x] of [[a, 'Um'], [a, 'Dois'], [a, 'Três'], [b, 'Quatro']]) { const id = await q.arquivo(c, x + '.png', 'x', 'image/png'); arq.push(id); await q.fala(c, 'x', linhaDe(id, x)); }
  const lista = async c => (await q.c.agente('GET', '/destaques?conversa=' + c)).j.destaques, fecha = async (c, ids) => { const r = await q.c.agente('POST', '/destaques/fechar', { conversa: c, ids }); return { s: r.status, ...r.j }; }; let l = await lista(a);
  assert.deepEqual(l.map(d => [d.nome, d.frente, d.quer, d.arquivo]), [['Um', 'Reto', 'Aprova?', arq[0]], ['Dois', 'Reto', 'Aprova?', arq[1]], ['Três', 'Reto', 'Aprova?', arq[2]]]); await q.api('PATCH', '/mesa/destaques/' + l[2].id, { estado: 'aprovado' }); assert.equal((await lista(a)).length, 2, 'o respondido não entra');
  const r = await fecha(a, [l[0].id, arq[1], l[2].id, arq[3], 'dq_nada']); assert.deepEqual([r.s, r.fechados.map(x => x.nome), r.nao_achei], [200, ['Um', 'Dois'], [l[2].id, arq[3], 'dq_nada']]); assert.deepEqual(await lista(a), []); assert.equal((await lista(b)).length, 1); assert.equal(q.c.db.prepare('SELECT estado FROM mesa_destaques WHERE id = ?').get(l[2].id).estado, 'aprovado');
  assert.equal((await fecha(a, [])).s, 400); assert.equal((await q.c.agente('GET', '/destaques?conversa=conversa-nenhuma')).status, 404);
});

test('uma resposta fixada continua vindo depois de velha, e a guardada sai da tela mas fica em Respostas', async t => {
  const q = await casa(t), a = await q.conversa('Casa'), r = await q.fala(a, 'coleta?', 'Sexta, das 8h às 12h.'); await q.nova(); assert.equal((await q.api('PUT', '/mesa/telas/celular', { lugares: [{ id: 'fl_' + r, on: false, c: 0, r: 0, t: 'm', o: 0, fix: true, seu: true }] })).s, 200);
  q.antes(r, 20 * 864e5); const n = await q.nova(); assert.deepEqual(n.falas.map(f => f.run), [r]); assert.equal(n.falas[0].resposta, 'Sexta, das 8h às 12h.'); await q.api('POST', '/mesa/marcas', { ids: ['fl_' + r], guardada: true }); assert.equal((await q.nova()).falas[0].guardada, true);
});
test('a primeira abertura põe cinco peças mesmo com uma resposta comprida já gravada antes', async t => {
  const q = await casa(t), a = await q.conversa('Fotos'), agora = Date.now(); await q.fala(a, 'plano', '## Plano\n\n' + 'Uma frase comprida para passar do limite. '.repeat(9)); assert.equal(q.c.db.prepare('SELECT COUNT(*) n FROM mesa_pecas').get().n, 1);
  for (let i = 0; i < 9; i++) q.c.db.prepare("INSERT INTO hermes_arq VALUES (?, ?, 'hermes', ?, 'image/png', 5000, ?, NULL)").run('arq_' + ('b' + i).padEnd(20, '0'), a, `b${i}.png`, agora - (i + 1) * 36e5);
  assert.equal((await q.velha()).pecas.filter(p => !p.guardada).length, 5); await q.fala(a, 'outro', '## Outro\n\n' + 'Mais uma frase comprida para passar do limite. '.repeat(9)); assert.equal((await q.velha()).pecas.filter(p => !p.guardada).length, 6, 'depois de aberta, a nova entra');
});
test('a quantidade de verdade: 70 peças e 40 falas vêm inteiras, em menos de um segundo', async t => {
  const q = await casa(t), cs = []; for (let i = 0; i < 8; i++) cs.push(await q.conversa('Assunto ' + i)); for (let i = 0; i < 40; i++) await q.fala(cs[i % 8], 'pergunta ' + i, `Resposta número ${i} com uma frase inteira. ` + 'Mais texto para ler com calma. '.repeat(30)); const agora = Date.now();
  for (let i = 0; i < 70; i++) q.c.db.prepare("INSERT INTO hermes_arq VALUES (?, ?, 'hermes', ?, 'image/png', 5000, ?, NULL)").run('arq_' + 'c' + String(i).padStart(19, '0'), cs[i % 8], `foto-da-estante-${i}.png`, agora - i * 4e5);
  const t0 = Date.now(), n = await q.nova(), ms = Date.now() - t0; assert.ok(n.pecas.length >= 110, String(n.pecas.length)); assert.equal(n.falas.length, 40); assert.ok(n.falas.every(f => f.resposta.length > 900)); assert.ok(ms < 1000, ms + ' ms'); assert.equal(n.pecas.some(p => /\.(png|md)$|…$/.test(p.nome)), false);
});
test('a 0042 só acrescenta, e a volta deixa o banco como era', () => {
  const db = new DatabaseSync(':memory:'), pasta = new URL('../../migrations/', import.meta.url), le = f => readFileSync(new URL(f, pasta), 'utf8'), foto = () => db.prepare("SELECT name, sql FROM sqlite_master WHERE name NOT LIKE 'sqlite_%' ORDER BY name").all().map(x => x.name + x.sql).join('\n');
  db.exec('CREATE TABLE d1_migrations (id INTEGER PRIMARY KEY, name TEXT)'); for (const f of readdirSync(pasta).filter(f => f.endsWith('.sql') && f < '0042').sort()) db.exec(le(f)); const antes = foto(); db.exec(le('0042_mesa_frentes.sql')); assert.notEqual(foto(), antes); db.exec(le('volta/0042_mesa_frentes.sql')); assert.equal(foto(), antes);
});
