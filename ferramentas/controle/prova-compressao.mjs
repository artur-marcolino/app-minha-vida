// Compressão automática ponta a ponta: o Hermes de verdade da bancada, com o motor fala-guardada e "resumir quando ele para", e o servidor do app na frente.
// O que o dono vê antes e depois de comprimir tem de ser igual, e nada interno pode virar balão. Modelo de mentira: não gasta plano.
//   MV_TOKENS=reais node ferramentas/controle/modelo-falso.mjs 8791 &      MV_BANCADA=<pasta> node ferramentas/controle/prova-compressao.mjs [--cena]
// Liga pelo Controle, como ele faz; depois troca só os tempos de espera (62 e 20 minutos) por segundos, na pasta da bancada.
//   --cena     só prepara a conversa e fica no ar, para ferramentas/roteiros/novo_compressao.py (celular) e novo_compressao.pc.sh (computador)
import { DatabaseSync } from 'node:sqlite'; import { cpSync, readFileSync, rmSync, writeFileSync } from 'node:fs'; import { join } from 'node:path'; import { fileURLToPath } from 'node:url'; 
import { ligar, conversa, modelo, ate, dorme, placar, UNIDADE, CASA } from './bancada.mjs';

export const PAUSA = 27e3, INTERNO = 'ANOTACAO-INTERNA-7731', AGULHA = 'jacaranda-4419', NOTA = `${INTERNO} o relatório de teste ficou em /tmp/relatorio-inventado.md; a lista tinha 900 linhas; nada ficou por fazer. `.repeat(4);
const arquivo = join(CASA, 'config.yaml'), gravado = () => { const t = readFileSync(arquivo, 'utf8'); return [t.match(/^ +idle_compact_after_seconds: *(\S+)/m)?.[1], t.match(/^ +engine: *(\S+)/m)?.[1]].join(' '); };
export async function ligarPausa(c, p) {
  const para = join(CASA, 'plugins', 'fala-guardada'); rmSync(para, { recursive: true, force: true }); cpSync(fileURLToPath(new URL('../../servidor/fala-guardada', import.meta.url)), para, { recursive: true }); const m = join(para, '__init__.py'); writeFileSync(m, readFileSync(m, 'utf8').replace(/^PARADA = 20 \* 60 /m, 'PARADA = 20 ')); // o Hermes já ligado usa o que carregou primeiro: motor mudou, religue a bancada
  await c.ctl('PUT', '/ajuste/compressao.pausa', { valor: 'nunca' }); let r = await c.ctl('PUT', '/ajuste/compressao.pausa', { valor: 'fala' }), sem = r.status; if (sem === 409) r = await c.ctl('PUT', '/ajuste/compressao.pausa', { valor: 'fala', confirmado: true }); p.certo(sem === 409 && r.status === 200 && gravado() === '3720 fala-guardada', 'o ajuste do Controle pede confirmação e liga as duas chaves', gravado() + JSON.stringify(r.j).slice(0, 300));
  writeFileSync(arquivo, readFileSync(arquivo, 'utf8').replace(/^( +idle_compact_after_seconds:) *3720/m, '$1 25'));
}
const ler = async (c, conv) => (await c.api('GET', `/hermes/conversas/${conv}/mensagens`)).j;
// o id de quem foi recopiado pode mudar; o que aparece, não
const visto = m => m.map(({ papel, texto, meio, em, ferramentas, chamadas, pensamento, noticia, sub }) => ({ papel, texto, meio, em, ferramentas, chamadas: chamadas?.map(x => ({ ...x })), pensamento, noticia, sub }));
export const linhas = conv => { const b = new DatabaseSync(join(CASA, 'state.db'), { readOnly: true }); try { return b.prepare('SELECT id, role, active, compacted, _compressed_summary AS nota, display_kind, content, timestamp FROM messages WHERE session_id = ? ORDER BY id').all(conv); } finally { b.close(); } };

/** Uma conversa inventada com tudo o que o chat sabe mostrar. */
export async function encher(c, p, voltas = 8) {
  const faz = (o, conv) => conversa(c, { ...o, conv, modo: conv ? undefined : 'yolo' });
  let r = await faz({ texto: 'Oi! Vamos montar um relatório de teste sobre as árvores da rua?', passos: [{ texto: 'Vamos. Me diga por onde começo.' }] }); const conv = r.conv;
  await faz({ texto: `Guarda este código para mim: ${AGULHA}. É o da árvore da esquina.`, passos: [{ texto: `Guardado: ${AGULHA}, a da esquina.`, pensa: 'Ele quer que eu lembre do código da esquina.' }] }, conv);
  // anexo dele
  const f = new Uint8Array(1200).fill(65), a = await c.app.worker.fetch(new Request(`http://127.0.0.1/api/hermes/conversas/${conv}/arquivos`, { method: 'POST', headers: { origin: 'http://127.0.0.1', cookie: c.cookie, 'content-type': 'text/plain', 'x-nome': 'planta.txt' }, body: f }), c.app.env, c.app.ctx), arq = await a.json();
  p.certo(a.status < 300 && arq.id, 'anexo guardado', a.status);
  await modelo('/zerar', {}); await modelo('/roteiro', { passos: [{ texto: 'Vi a planta. Está em ordem.' }] });
  let e = await c.api('POST', `/hermes/conversas/${conv}/enviar`, { texto: 'Olha esta planta.', anexos: [arq.id], modoDaConversa: true }); await fim(c, e.j.run_id);
  // voz
  await modelo('/roteiro', { passos: [{ texto: 'Ouvi. Sigo com as contas.' }] }); e = await c.api('POST', `/hermes/conversas/${conv}/enviar`, { texto: 'essa eu estou falando em voz alta', voz: true, modoDaConversa: true }); await fim(c, e.j.run_id);
  // trabalho com ferramentas, que é o que incha
  for (let k = 0; k < voltas; k++) await faz({ texto: `Etapa ${k + 1}: conte as folhas do lote ${k + 1}.`, passos: [{ ferramenta: 'terminal', args: { command: `seq ${k * 10000 + 100001} ${k * 10000 + 103600}` } }, { ferramenta: 'terminal', args: { command: `echo lote-${k + 1}-pronto; seq ${k * 10000 + 200001} ${k * 10000 + 203600}` } }, { texto: `Lote ${k + 1}: contei ${900 + k} folhas.` }] }, conv);
  return { conv, arq: arq.id };
}
export const fim = (c, run) => ate(async () => { const s = (await c.api('GET', '/hermes/execucoes/' + run)).j; return ['completed', 'failed', 'cancelled'].includes(s?.status) && s; }, 120e3);

async function prova() {
  const p = placar('compressão'), c = await ligar({ porta: 8799, unidade: UNIDADE });
  try {
    await ligarPausa(c, p);
    const { conv, arq } = await encher(c, p);
    // um agente termina no meio da pausa: a notícia dele é uma mensagem da Rami
    await modelo('/zerar', {}); await modelo('/roteiro', { passos: [{ so: 'Conte até três', texto: 'Contei: um, dois, três.' }, { so: 'terminou', texto: 'O contador acabou: deu três.' }] });
    const ag = await c.agente('POST', '/trabalhos', { conversa: conv, titulo: 'Contador', objetivo: 'Conte até três e encerre.' }); p.certo(ag.status === 201, 'agente criado', JSON.stringify(ag.j));
    p.certo(await ate(async () => { await c.api('GET', '/hermes/conversas'); return (await ler(c, conv)).mensagens.some(m => /deu três/.test(m.texto)); }, 90e3), 'a notícia do agente chegou antes');
    const antes = await ler(c, conv), nAntes = linhas(conv).length; p.certo(antes.mensagens.some(m => /código da esquina/.test(m.pensamento || '')), 'o raciocínio dela aparece antes'); p.certo(antes.mensagens.length > 25, 'a conversa ficou longa', antes.mensagens.length);

    await dorme(PAUSA); // ele parou
    await modelo('/zerar', {}); await modelo('/roteiro', { apoio: NOTA, apoioDemora: 9000, passos: [{ texto: 'Estou aqui. Paramos no lote 8.' }, { texto: 'E o da esquina é o jacarandá.' }] });
    const v = (await c.api('POST', `/hermes/conversas/${conv}/enviar`, { texto: 'voltei, onde paramos?', modoDaConversa: true })).j;
    await dorme(3500); // a compressão está escrevendo a nota
    const meio = await ler(c, conv); p.certo(!linhas(conv).some(l => l.nota), 'a nota ainda está sendo escrita');
    p.certo(JSON.stringify(visto(meio.mensagens).slice(0, antes.mensagens.length)) === JSON.stringify(visto(antes.mensagens)), 'no meio da compressão a tela mostra tudo');
    const or = await c.api('POST', `/hermes/execucoes/${v.run_id}/orientar`, { texto: 'e qual era a árvore da esquina?' });
    let fila = null; if (or.status !== 200) fila = (await c.api('POST', `/hermes/conversas/${conv}/enviar`, { texto: 'e qual era a árvore da esquina?', modoDaConversa: true })).j;
    p.certo(or.status === 200 || fila?.run_id, 'mensagem no meio da compressão foi aceita', JSON.stringify([or.status, or.j]));
    console.log('  no meio da compressão a mensagem', or.status === 200 ? 'entrou como orientação' : 'foi para a fila');
    p.certo((await fim(c, v.run_id))?.status === 'completed', 'a resposta saiu'); if (fila) p.certo((await fim(c, fila.run_id))?.status === 'completed', 'a da fila também');

    const L = linhas(conv), notas = L.filter(l => l.nota && l.active); p.certo(notas.length > 0 && L.some(l => l.compacted), 'comprimiu de verdade', JSON.stringify({ antes: nAntes, agora: L.length, notas: notas.length }));
    console.log(`  no banco do Hermes: ${nAntes} linhas antes; agora ${L.filter(l => l.active).length} vivas, ${L.filter(l => l.compacted).length} guardadas, ${notas.length} internas`);
    const depois = await ler(c, conv), D = visto(depois.mensagens), A = visto(antes.mensagens), dif = A.findIndex((x, i) => JSON.stringify(x) !== JSON.stringify(D[i]));
    p.certo(dif < 0, 'o histórico de antes aparece igual, na mesma ordem', dif >= 0 && JSON.stringify([A[dif], D[dif]]).slice(0, 700));
    const novas = depois.mensagens.slice(antes.mensagens.length).map(m => m.papel + ': ' + m.texto); p.certo(novas.filter(t => t === 'dono: voltei, onde paramos?').length === 1 && novas.filter(t => /esquina\?$/.test(t)).length === 1, 'as duas mensagens novas aparecem uma vez cada', JSON.stringify(novas));
    const tudo = JSON.stringify(depois); p.certo(!/ANOTACAO-INTERNA|CONTEXT COMPACTION|ANOTAÇÕES DO TRABALHO|\(segue\)|sem resposta escrita|app:estado/.test(tudo) && !depois.mensagens.some(m => m.texto.trim() === 'Certo.'), 'nenhum texto interno na tela', (tudo.match(/.{60}(ANOTACAO-INTERNA|CONTEXT COMPACTION|ANOTAÇÕES DO TRABALHO|\(segue\)|sem resposta escrita|app:estado).{60}/) || [''])[0]);
    p.certo(depois.arquivos?.some(x => x.id === arq) && tudo.includes(`[[arquivo:${arq}]]`), 'o anexo continua na conversa');
    p.certo(depois.mensagens.some(m => m.noticia && /deu três/.test(m.texto)), 'a notícia do agente continua sendo notícia');
    const pediu = (await modelo('/visto?inteiro=1')).filter(x => (x.corpo.tools || []).length), lido = JSON.stringify(pediu[0]?.corpo.messages || []);
    p.certo(lido.includes(INTERNO) && lido.includes(AGULHA) && lido.includes('essa eu estou falando em voz alta') && !lido.includes('110900'), 'o modelo leu a fala inteira e a nota, sem as listas do trabalho', lido.length);
    console.log(`  o modelo leu ${Math.round(lido.length / 1000)} mil letras`);

    // outro agente termina depois da compressão, e a busca acha o que saiu da memória
    await modelo('/zerar', {}); await modelo('/roteiro', { passos: [{ so: 'Conte até cinco', texto: 'Contei até cinco.' }, { so: 'terminou', texto: 'O segundo contador acabou: deu cinco.' }] });
    await c.agente('POST', '/trabalhos', { conversa: conv, titulo: 'Contador 2', objetivo: 'Conte até cinco e encerre.' });
    const not = await ate(async () => { await c.api('GET', '/hermes/conversas'); const m = (await ler(c, conv)).mensagens; return m.some(x => x.noticia && /deu cinco/.test(x.texto)) && m; }, 90e3); p.certo(not, 'agente que termina depois também dá notícia');
    const s = await conversa(c, { conv, texto: 'procura o lote 5', passos: [{ ferramenta: 'session_search', args: { query: '"lote-5-pronto"', session_id: conv } }, { texto: 'Achei o lote 5.' }] }), achou = JSON.stringify(s.visto.flatMap(x => x.corpo.messages).findLast(m => m.role === 'tool')?.content || '');
    p.certo(/lote-5-pronto/.test(achou) && /match/.test(achou), 'a busca acha o que foi resumido', achou.slice(0, 400));

    // segunda pausa: comprime de novo por cima, e a tela segue inteira
    for (let k = 0; k < 5; k++) await conversa(c, { conv, texto: `Mais um lote: ${k + 20}.`, passos: [{ ferramenta: 'terminal', args: { command: `seq ${k * 10000 + 300000} ${k * 10000 + 307000}` } }, { texto: `Feito o ${k + 20}.` }] });
    const a2 = visto((await ler(c, conv)).mensagens); await dorme(PAUSA); await modelo('/zerar', {}); await modelo('/roteiro', { apoio: NOTA.replaceAll('7731', '7732'), passos: [{ texto: 'Voltei também.' }] });
    const w = (await c.api('POST', `/hermes/conversas/${conv}/enviar`, { texto: 'segunda volta', modoDaConversa: true })).j; await fim(c, w.run_id); const d2 = visto((await ler(c, conv)).mensagens);
    p.certo(linhas(conv).some(l => l.active && l.nota && /ANOTACAO-INTERNA-7732/.test(l.content) && /ANOTACAO-INTERNA-7731/.test(l.content)), 'a segunda compressão guardou as notas da primeira');
    const k2 = a2.findIndex((x, i) => JSON.stringify(x) !== JSON.stringify(d2[i])); p.certo(k2 < 0 && !/ANOTACAO-INTERNA|CONTEXT COMPACTION/.test(JSON.stringify(d2)), 'depois da segunda compressão, a tela continua igual', k2 >= 0 && JSON.stringify([a2[k2], d2[k2]]).slice(0, 500));
    p.certo(d2.filter(m => m.texto === `Guarda este código para mim: ${AGULHA}. É o da árvore da esquina.`).length === 1, 'a primeira fala dele segue ao pé da letra, uma vez');
    // encheu no meio de um trabalho: quem resume é o Hermes, e a tela também não muda
    const internas = () => linhas(conv).filter(l => l.nota).length, a3 = visto((await ler(c, conv)).mensagens), n3 = internas();
    const g = await conversa(c, { conv, texto: 'agora um trabalho comprido', passos: [{ ferramenta: 'terminal', args: { command: 'echo passo-um' } }, { ferramenta: 'terminal', args: { command: 'echo passo-dois' }, tokens: 600000 }, { ferramenta: 'terminal', args: { command: 'echo passo-tres' } }, { texto: 'Terminei o comprido.' }] });
    p.certo(g.fim?.status === 'completed' && internas() > n3, 'cheio no meio do trabalho: resumiu e terminou', JSON.stringify([g.fim?.status, n3, internas()]));
    const d3 = visto((await ler(c, conv)).mensagens), k3 = a3.findIndex((x, i) => JSON.stringify(x) !== JSON.stringify(d3[i])), fim3 = JSON.stringify(d3.slice(a3.length));
    p.certo(k3 < 0 && ['passo-um', 'passo-dois', 'passo-tres', 'Terminei o comprido'].every(x => fim3.includes(x)) && !/ANOTACAO-INTERNA|CONTEXT COMPACTION/.test(JSON.stringify(d3)), 'e a tela mostra os três passos e tudo o que veio antes', k3 >= 0 ? JSON.stringify([a3[k3], d3[k3]]).slice(0, 600) : fim3.slice(0, 900));
    // pausa em que não dá para guardar a fala: a última resposta foi interrompida. Nada se resume e nada se perde
    const registro = x => readFileSync(join(CASA, 'logs', 'agent.log'), 'utf8').split(x).length - 1, encheu = async de => { for (let k = 0; k < 6; k++) await conversa(c, { conv, texto: `Mais contas: ${de + k}.`, passos: [{ ferramenta: 'terminal', args: { command: `seq ${(de + k) * 10000 + 500000} ${(de + k) * 10000 + 507000}` } }, { texto: `Certo o ${de + k}.` }] }); };
    await encheu(0); await modelo('/zerar', {}); await modelo('/roteiro', { passos: [{ ferramenta: 'terminal', args: { command: 'sleep 60' } }] });
    const p6 = (await c.api('POST', `/hermes/conversas/${conv}/enviar`, { texto: 'faz uma coisa demorada', modoDaConversa: true })).j; await dorme(4000); await c.api('POST', `/hermes/execucoes/${p6.run_id}/parar`, {}); await fim(c, p6.run_id);
    const r6 = registro('a conversa fica como está'), a6 = visto((await ler(c, conv)).mensagens), n6 = internas(); await dorme(PAUSA); await modelo('/zerar', {}); await modelo('/roteiro', { apoio: NOTA, passos: [{ texto: 'Voltei do que foi parado.' }] });
    const v6 = (await c.api('POST', `/hermes/conversas/${conv}/enviar`, { texto: 'e aí?', modoDaConversa: true })).j; await fim(c, v6.run_id); const d6 = visto((await ler(c, conv)).mensagens); p.certo(registro('a conversa fica como está') === r6 + 1 && internas() === n6 && JSON.stringify(d6.slice(0, a6.length)) === JSON.stringify(a6) && d6.some(m => m.texto === 'Voltei do que foi parado.'), 'pausa depois de uma resposta interrompida: não resume, não perde, responde', JSON.stringify([registro('a conversa fica como está') - r6, n6, internas(), d6.slice(-3)]).slice(0, 600));
    // a volta: desligar pelo Controle para de comprimir já na mensagem seguinte
    const off = await c.ctl('PUT', '/ajuste/compressao.pausa', { valor: 'nunca' }); p.certo(off.status === 200 && gravado() === '0 compressor', 'o Controle desliga as duas', gravado());
    const r4 = registro('Idle compaction'); await encheu(10);
    const n4 = internas(); await dorme(PAUSA); await conversa(c, { conv, texto: 'voltei com tudo desligado', passos: [{ texto: 'Oi!' }] }); p.certo(internas() === n4 && registro('Idle compaction') === r4, 'desligado, não comprime mais');
    const d4 = visto((await ler(c, conv)).mensagens); p.certo(d4.some(m => m.texto === 'Oi!') && !/ANOTACAO-INTERNA|CONTEXT COMPACTION/.test(JSON.stringify(d4)) && JSON.stringify(d4.slice(0, a3.length)) === JSON.stringify(a3), 'desligado, o que já foi comprimido continua inteiro na tela');
    await c.api('DELETE', '/hermes/conversas/' + conv); for (const s of [ag.j?.trabalho]) if (s) await c.api('DELETE', '/hermes/conversas/' + s);
  } finally { await modelo('/zerar', {}).catch(() => {}); await c.fechar(); }
  p.fim(); process.exit(process.exitCode);
}
/** Para olhar na tela: deixa no ar (8799) uma conversa grande, com tudo, e a pausa ligada. Quem toca é roteiros/novo_compressao.py ou novo_compressao.pc.sh; Ctrl C apaga tudo. */
async function cena() {
  const p = placar('cena'), c = await ligar({ porta: 8799, unidade: UNIDADE }); await ligarPausa(c, p); const { conv } = await encher(c, p); await c.api('PATCH', '/hermes/conversas/' + conv, { titulo: 'Árvores da rua' });
  await modelo('/zerar', {}); await modelo('/roteiro', { passos: [{ so: 'Conte até três', texto: 'Contei: um, dois, três.' }, { so: 'terminou', texto: 'O contador acabou: deu três.' }] });
  await c.agente('POST', '/trabalhos', { conversa: conv, titulo: 'Contador', objetivo: 'Conte até três e encerre.' }); await ate(async () => { await c.api('GET', '/hermes/conversas'); return (await ler(c, conv)).mensagens.some(m => /deu três/.test(m.texto)); }, 90e3);
  for (const s of ['SIGINT', 'SIGTERM']) process.on(s, async () => { for (const x of (await c.api('GET', '/hermes/conversas')).j.conversas) await c.api('DELETE', '/hermes/conversas/' + x.id); await modelo('/zerar', {}); await c.fechar(); process.exit(0); });
  p.fim(); console.log('conversa ' + conv);
}
if (process.argv[1]?.endsWith('prova-compressao.mjs')) await (process.argv.includes('--cena') ? cena() : prova());
