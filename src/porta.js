// Minha Vida · a porta única: a fala entra sem dizer de qual conversa é, o carteiro escolhe (src/carteiro.js), e "Trocar" conserta.
// O contrato com a voz, as mãos e as telas: docs/nativo/PORTA.md.
//
// Por baixo nada se mistura: cada assunto continua sendo uma conversa do Hermes, com o histórico e a permissão dela. A porta não muda o modo de conversa nenhuma.
// Nenhuma fala se perde: ela é gravada antes de qualquer espera, o mesmo id duas vezes é uma fala só, e sem carteiro vale o jeito de sempre (a conversa da tela, ou uma nova).
// Trocar não repete ação. O Hermes não sabe tirar uma troca de uma conversa e pôr em outra, então quem muda é a tela: a fala e a resposta ficam guardadas em porta_levadas, somem de
// uma e aparecem na outra, e a próxima mensagem de cada uma conta à Rami o que mudou (porta_avisos). Só responde de novo quem ainda não tinha usado ferramenta nenhuma.
import { HttpError } from './http.js';
import { CORTE, JANELA, lerResposta, montarPedido } from './carteiro.js';
import { MARCA_APP, semEstado } from './historico.js';
import { lerApp } from './controle/estado.js';
import { destinoDaMesa, lerMesa } from './pecas.js';

const ID_FALA = /^[A-Za-z0-9_-]{8,80}$/, NOVO = 'novo', PRAZO = 4500, VALE_OLHADA = 60e3, GUARDA = 7 * 864e5, MAX_GUARDADO = 400e3;
const DE_AGENTE = 'IN (SELECT conv_id FROM hermes_trabalhos)', ORDEM_MODO = { manual: 0, smart: 1, yolo: 2 };
const str = (v, n) => String(v ?? '').slice(0, n), limpo = t => String(t ?? '').replace(/\s+/g, ' ').trim(), json = (v, d) => { try { return JSON.parse(v) ?? d; } catch { return d; } };
const erro = (status, codigo, texto) => new HttpError(status, codigo, texto);
export const portaLigada = async env => !!env.CARTEIRO && (await lerApp(env))('app.porta') === true;

/** O que fica guardado de uma resposta para o carteiro ler: o começo e o fim, que é onde está a pergunta que ela deixou. */
export const trechoDaResposta = t => { const x = limpo(semEstado(t)); return x.length > 425 ? `${x.slice(0, 160)} ... ${x.slice(-260)}` : x; };

/* ---------- decidir ---------- */
/** Os assuntos abertos, com as últimas trocas, e a última fala dele. Só o banco do app: nenhum histórico é lido. O que ele já trocou de lugar conta no lugar novo. */
export async function abertos(env, agora) {
  const { results } = await env.DB.prepare(`SELECT r.run_id, COALESCE(p.conv, r.conv_id) AS conv, r.created, r.fim, substr(r.texto, 1, 1200) AS texto, COALESCE(r.trecho, r.saida, '') AS saida, c.title, c.rowid AS n
    FROM hermes_runs r LEFT JOIN porta_falas p ON p.run_id = r.run_id AND p.estado = 'levada' JOIN hermes_conv c ON c.id = COALESCE(p.conv, r.conv_id)
    WHERE r.created > ?1 AND c.id NOT ${DE_AGENTE} AND r.run_id NOT IN (SELECT run_id FROM porta_levadas WHERE para IS NULL) ORDER BY r.created`).bind(agora - JANELA - 864e5).all();
  const por = new Map(), oficina = env.oficina?.conversa(); let anterior = null;
  for (const r of results || []) {
    if (r.conv === oficina) continue; // lá cada mensagem pode ser um sim: só entra por ela mesma
    const a = por.get(r.conv) || { id: r.conv, n: r.n, titulo: r.title, ultima: 0, trocas: [] }; por.set(r.conv, a);
    if (!String(r.texto || '').startsWith(MARCA_APP)) { a.trocas.push({ de: 'ele', texto: r.texto }); anterior = { texto: r.texto, id: r.conv, em: r.created }; }
    if (r.saida) a.trocas.push({ de: 'rami', texto: r.saida });
    a.ultima = Math.max(a.ultima, r.created, r.fim || 0);
  }
  const l = [...por.values()].filter(a => a.ultima > agora - JANELA && a.trocas.length);
  return { l, anterior, marca: `${(results || []).at(-1)?.run_id}:${l.length}` };
}

/** { opcoes: [id | 'novo'], levar: bool, certeza, novo } ou null se o carteiro não respondeu. */
export async function decidir(env, texto, { l, anterior }, agora) {
  if (!l.length) return { opcoes: [NOVO], levar: true, certeza: 1, novo: 1, ms: 0 };
  const p = montarPedido(l, texto, { anterior, agora }), t0 = Date.now();
  let r, s;
  try { s = await env.CARTEIRO({ sistema: p.sistema, blocos: p.blocos, guardar: p.guardar }, PRAZO); r = lerResposta(s.texto, p.de); } catch (e) { return { falhou: str(e?.code || e?.message, 60), ms: Date.now() - t0 }; }
  const ms = Date.now() - t0, uso = s.uso;
  if (!r) return { falhou: 'resposta que não dá para ler', ms, uso };
  const um = r.id || NOVO, certo = r.certeza >= CORTE.levar && (!r.id || r.novo < CORTE.novo);
  const dois = r.id && r.novo >= CORTE.novo ? NOVO : r.segundo || (r.id ? NOVO : l.find(a => a.id === anterior?.id)?.id || l.at(-1).id);
  return { opcoes: [um, dois], levar: certo, certeza: r.certeza, novo: r.novo, ms, uso };
}

// A decisão adiantada, enquanto ele ainda escreve ou fala. Vale só para o mesmo texto e se nada andou desde então. Uma por vez: quem chega no meio fica no lugar da que esperava.
const memorias = new WeakMap();
const memoria = env => { let m = memorias.get(env.DB); if (!m) memorias.set(env.DB, m = { olhadas: new Map(), indo: new Map(), olhando: false, espera: null, vez: Promise.resolve() }); return m; };
const chaveDaOlhada = (texto, marca) => limpo(texto) + '\n' + marca;
async function olhar(env, texto) {
  const m = memoria(env), agora = Date.now(), a = await abertos(env, agora), k = chaveDaOlhada(texto, a.marca);
  for (const [x, o] of m.olhadas) if (agora - o.em > VALE_OLHADA) m.olhadas.delete(x);
  if (!m.olhadas.has(k)) { const o = { em: agora, marca: a.marca, texto: limpo(texto), d: decidir(env, texto, a, agora) }; o.d.then(d => { o.pronta = d; }, () => m.olhadas.delete(k)); m.olhadas.set(k, o); }
  return { d: await m.olhadas.get(k).d, k };
}
/**
 * Ele mandou logo depois de escrever o fim: serve a olhada de um pedaço, se a fala só acrescenta a ele, o pedaço é quase tudo e a certeza é muito alta.
 * Provado em 144 falas de verdade cortadas em 70%: o pedaço acertou 141, as mesmas do texto inteiro, sempre com o mesmo destino (docs/nativo/PORTA.md).
 */
async function olhadaQueServe(env, texto) {
  const m = memoria(env), x = limpo(texto), l = [...m.olhadas.values()].filter(o => o.pronta && !o.pronta.falhou && x.startsWith(o.texto) && o.texto.length >= .7 * x.length && Date.now() - o.em < VALE_OLHADA && o.pronta.certeza >= .9 && o.pronta.novo < .05 && o.pronta.opcoes[0] !== NOVO); if (!l.length) return null;
  const { marca } = await abertos(env, Date.now()), o = l.findLast(o => o.marca === marca); return o ? { d: { ...o.pronta, adiantada: true, uso: undefined }, k: chaveDaOlhada(o.texto, marca) } : null;
}
function adiantar(env, texto) {
  const m = memoria(env); m.espera = texto; if (m.olhando) return;
  m.olhando = true;
  // o que cada olhada gastou entra no registro também, mesmo sem virar envio
  (async () => { while (m.espera != null) { const t = m.espera; m.espera = null; const o = await olhar(env, t).catch(() => null); m.ultima = { texto: t, d: o?.d || null }; if (o) { anotar(env, { o: 'olhou', ms: o.d.ms, uso: o.d.uso }); o.d.contado = true; } } })().finally(() => { m.olhando = false; });
}

/** O que a olhada achou, para a caixa dizer antes de ele mandar. Vazio: não deu tempo, ou ele já escreveu outra coisa. */
async function paraOnde(env, texto) {
  const m = memoria(env); for (const ate = Date.now() + PRAZO; Date.now() < ate && m.ultima?.texto !== texto; await new Promise(r => setTimeout(r, 60))) if (!m.olhando || m.espera != null && m.espera !== texto) { if (m.ultima?.texto !== texto) return {}; }
  const d = m.ultima?.texto === texto ? m.ultima.d : null; if (!d?.levar) return {};
  const id = d.opcoes[0]; if (id === NOVO) return { para: { id: NOVO, titulo: 'Assunto novo' } }; const c = await env.DB.prepare('SELECT title FROM hermes_conv WHERE id = ?').bind(id).first(); return c ? { para: { id, titulo: c.title } } : {};
}

/* ---------- destinos ---------- */
async function destino(env, id) {
  if (id === NOVO) return { id: NOVO, titulo: 'Assunto novo' };
  const c = typeof id === 'string' && await env.DB.prepare(`SELECT id, title, modo FROM hermes_conv WHERE id = ? AND id NOT ${DE_AGENTE}`).bind(id).first();
  if (!c || c.id === env.oficina?.conversa()) throw erro(400, 'bad_request', 'Escolha um assunto da lista.');
  return { id: c.id, titulo: c.title, modo: c.modo || 'smart' };
}
const lerFala = (env, id) => env.DB.prepare('SELECT * FROM porta_falas WHERE id = ?').bind(id).first();
async function ficha(env, id) {
  const f = await lerFala(env, id), c = f.conv && await destino(env, f.conv).catch(() => null), mostra = f.estado === 'espera' ? 'espera' : f.estado === 'duvida' ? 'duvida' : 'levada';
  const opcoes = (await Promise.all(json(f.opcoes, []).map(o => destino(env, o).catch(() => null)))).filter(Boolean).map(({ id, titulo }) => ({ id, titulo }));
  return { fala: f.id, estado: mostra, texto: f.texto, em: f.em, conversa: c ? { ...c, nova: !!f.nova } : null, run_id: f.run_id, opcoes, por: f.por, ...(f.vai_para ? { vai_para: (await destino(env, f.vai_para).catch(() => null)) } : {}) };
}
const anotar = (env, o) => { try { env.portaLog?.({ em: new Date().toISOString(), ...o }); } catch { /* o registro não pode derrubar uma fala */ } };

/* ---------- entrar ---------- */
/** Põe a fala na conversa escolhida e começa a resposta. Repetir depois de uma queda usa a mesma conversa e a mesma chave: o Hermes devolve a execução que já tinha aceitado. */
async function entregar(env, h, f, para, por, chave = 'porta_' + f.id) {
  let conv = f.estado === 'indo' && f.conv ? f.conv : para, nova = f.nova;
  // aceita há mais tempo do que o Hermes lembra da chave, e o aceite não voltou: quem sabe é o histórico
  if (f.estado === 'indo' && conv !== NOVO && Date.now() - f.em > h.vale && await h.jaEsta(env, conv, f.texto, f.em)) { await env.DB.prepare("UPDATE porta_falas SET estado = 'levada' WHERE id = ?").bind(f.id).run(); return ficha(env, f.id); }
  if (conv === NOVO) { conv = await h.nova(env); nova = 1; }
  await env.DB.prepare("UPDATE porta_falas SET estado = 'indo', conv = ?, nova = ?, por = ? WHERE id = ?").bind(conv, nova ? 1 : 0, por, f.id).run();
  const r = await h.enviar(env, conv, { texto: f.texto, voz: !!f.voz, chave, mesa: json(f.mesa, null) });
  await env.DB.prepare("UPDATE porta_falas SET estado = 'levada', run_id = ? WHERE id = ?").bind(r.run_id, f.id).run();
  return ficha(env, f.id);
}

async function entrar(env, h, b) {
  const t0 = Date.now(), id = String(b.id || ''), texto = String(b.texto ?? '').trim();
  if (!ID_FALA.test(id)) throw erro(400, 'bad_request', 'Fala inválida.');
  if (!texto) throw erro(400, 'bad_request', 'Mensagem vazia.');
  if (texto.length > h.max) throw erro(413, 'too_large', 'A mensagem ultrapassa 100 mil caracteres.');
  await h.pode(env); const mesa = lerMesa(b.mesa);
  await env.DB.prepare("INSERT INTO porta_falas (id, em, texto, voz, aberta, mesa, estado) VALUES (?, ?, ?, ?, ?, ?, 'decidindo') ON CONFLICT(id) DO NOTHING").bind(id, t0, texto, b.voz === true ? 1 : 0, str(b.aberta, 80) || null, mesa && JSON.stringify(mesa)).run();
  const f = await lerFala(env, id);
  if (f.estado === 'indo') return entregar(env, h, f, f.conv, f.por);
  if (f.estado !== 'decidindo') return ficha(env, id);
  // uma fala depois da outra: a segunda precisa saber para onde foi a primeira
  const m = memoria(env), vez = m.vez; let solta; m.vez = new Promise(r => { solta = r; }); await vez;
  try {
    // ele apontou uma peça: o assunto é o dela, e não há o que adivinhar nem o que gastar
    const da = await destinoDaMesa(env, json(f.mesa, null)), certo = da && await destino(env, da).catch(() => null);
    if (certo) { m.olhadas.clear(); anotar(env, { fala: id, o: 'peca', para: certo.id, aparelho: str(b.aparelho, 12), voz: b.voz === true, tamanho: texto.length, ms: Date.now() - t0 }); return await entregar(env, h, f, certo.id, 'peca'); }
    const { d, k } = await olhadaQueServe(env, texto) || await olhar(env, texto); m.olhadas.clear();
    const ms = Date.now() - t0, base = { fala: id, adiantada: d.adiantada || undefined, aparelho: str(b.aparelho, 12), voz: b.voz === true, tamanho: texto.length, ms, ms_carteiro: d.ms, uso: d.contado ? undefined : d.uso };
    if (d.falhou) {
      const aberta = f.aberta && await destino(env, f.aberta).catch(() => null);
      anotar(env, { ...base, o: 'sem_carteiro', motivo: d.falhou, para: aberta?.id || NOVO });
      return await entregar(env, h, f, aberta?.id || NOVO, 'reserva');
    }
    await env.DB.prepare('UPDATE porta_falas SET opcoes = ? WHERE id = ?').bind(JSON.stringify(d.opcoes), id).run();
    anotar(env, { ...base, o: d.levar ? 'levou' : 'duvida', para: d.opcoes[0], segundo: d.opcoes[1] || null, certeza: d.certeza, novo: d.novo });
    if (d.levar) return await entregar(env, h, f, d.opcoes[0], 'carteiro');
    await env.DB.prepare("UPDATE porta_falas SET estado = 'duvida' WHERE id = ?").bind(id).run();
    return ficha(env, id);
  } finally { solta(); }
}

/* ---------- trocar ---------- */
const chamadas = l => l.filter(x => x?.role === 'assistant').flatMap(x => (Array.isArray(x.tool_calls) ? x.tool_calls : json(x.tool_calls, []) || []));
const nomeDaChamada = c => { const a = json(c?.function?.arguments, {}); return `${str(c?.function?.name, 60)}: ${limpo(JSON.stringify(a)).slice(0, 220)}`; };
/** A fala e a resposta dela dentro do histórico: da mensagem que começou a execução até a próxima mensagem. */
export function pedacoDaExecucao(linhas, run) {
  const todo = limpo(semEstado(run?.texto)), alvo = todo.slice(0, 120), desde = (run?.created ?? run?.desde ?? 0) - 5000;
  const i = alvo ? linhas.findIndex(x => x?.role === 'user' && x.display_kind !== 'steer' && x.timestamp * 1000 >= desde && (run.fala === 'rascunho' ? limpo(semEstado(x.content)) === todo : limpo(semEstado(x.content)).startsWith(alvo))) : -1; // o começo de uma fala é igual ao começo dela inteira: só vale se for ele mesmo
  if (i < 0) return null;
  let f = i + 1; while (f < linhas.length && !(linhas[f]?.role === 'user' && linhas[f].display_kind !== 'steer')) f++;
  return [i, f];
}
function paraGuardar(l) { // cabe tudo, ou saem os resultados de ferramenta, do maior para o menor; a fala e a resposta nunca saem
  l = l.map(x => (x.role === 'user' ? { ...x, content: semEstado(x.content) } : x)); let n = JSON.stringify(l).length;
  for (const x of l.filter(x => x.role === 'tool').sort((a, b) => String(b.content).length - String(a.content).length)) { if (n < MAX_GUARDADO) break; n -= String(x.content).length; x.content = '{"output":"(saída grande, ficou na conversa de origem)"}'; }
  return l;
}

async function avisar(env, run, conv, texto) {
  await env.DB.prepare('INSERT INTO porta_avisos (run_id, conv, texto, em, dito) VALUES (?, ?, ?, ?, NULL) ON CONFLICT(run_id, conv) DO UPDATE SET texto = excluded.texto, em = excluded.em, dito = NULL').bind(run, conv, texto, Date.now()).run();
}
const citar = (t, n) => JSON.stringify(str(limpo(t), n));

/** Leva a fala e a resposta pronta para `para`. Nada roda de novo. */
async function mover(env, h, f, run, para) {
  const antes = await env.DB.prepare('SELECT * FROM porta_levadas WHERE run_id = ?').bind(run.run_id).first(), casa = antes?.de || run.conv_id;
  let linhas = antes && json(antes.linhas, []);
  if (!linhas) { const l = await h.linhas(env, casa), p = pedacoDaExecucao(l, run); if (!p) throw erro(409, 'sem_historico', 'Não achei essa resposta no histórico para levar. Ela continua onde está.'); linhas = paraGuardar(l.slice(...p)); }
  const feito = chamadas(linhas).map(nomeDaChamada), resposta = linhas.filter(x => x.role === 'assistant' && limpo(x.content)).map(x => limpo(x.content)).join('\n'), agora = Date.now();
  // os agentes que nasceram desta fala dão a notícia no assunto certo, menos se lá a permissão for maior: levar uma fala não aumenta permissão de ninguém
  const modo = async c => ORDEM_MODO[(await env.DB.prepare('SELECT modo FROM hermes_conv WHERE id = ?').bind(c).first())?.modo || 'smart'] ?? 1, cabe = await modo(para) <= await modo(f.conv);
  await env.DB.batch([
    para === casa ? env.DB.prepare('DELETE FROM porta_levadas WHERE run_id = ?').bind(run.run_id)
      : env.DB.prepare('INSERT INTO porta_levadas (run_id, fala, de, para, desde, texto, linhas, em) VALUES (?, ?, ?, ?, ?, ?, ?, ?) ON CONFLICT(run_id) DO UPDATE SET para = excluded.para, em = excluded.em').bind(run.run_id, f.id, casa, para, run.created, run.texto, JSON.stringify(linhas), agora),
    ...(cabe ? [env.DB.prepare('UPDATE hermes_trabalhos SET pai = ?1 WHERE pai = ?2 AND criado BETWEEN ?3 AND ?4').bind(para, f.conv, run.created, run.fim || agora)] : []),
    env.DB.prepare("UPDATE porta_falas SET conv = ?, estado = 'levada', nova = 0, vai_para = NULL WHERE id = ?").bind(para, f.id),
    env.DB.prepare('UPDATE hermes_conv SET updated = ? WHERE id = ?').bind(agora, para),
    env.DB.prepare('DELETE FROM porta_avisos WHERE run_id = ? AND dito IS NULL').bind(run.run_id), // o que ninguém chegou a ler não vale mais
  ]);
  const sabe = async c => c === casa || !!await env.DB.prepare('SELECT 1 AS n FROM porta_avisos WHERE run_id = ? AND conv = ?').bind(run.run_id, c).first();
  const acoes = feito.length ? ` O que já foi feito nessa resposta está feito, não repita: ${feito.slice(0, 20).join(' | ')}.` : '';
  if (await sabe(f.conv)) await avisar(env, run.run_id, f.conv, `Ele levou embora desta conversa, para outro assunto, a fala ${citar(f.texto, 200)} e a resposta dela. Não use as duas aqui.${acoes}`);
  if (await sabe(para)) await avisar(env, run.run_id, para, `Ele trouxe de volta para esta conversa a fala ${citar(f.texto, 200)} e a resposta dela: voltam a valer aqui.${acoes}`);
  else await avisar(env, run.run_id, para, `Ele trouxe para esta conversa uma fala que tinha caído em outro assunto. Ela e a resposta já aparecem na tela daqui, mas não estão no seu histórico. Ele disse: ${citar(f.texto, 1500)}. Você respondeu: ${citar(resposta, 4000)}.${acoes}`);
}

async function trocar(env, h, f, pedido) {
  const presa = f.estado === 'indo' && await env.DB.prepare('SELECT run_id FROM porta_levadas WHERE fala = ? AND para IS NULL ORDER BY em DESC LIMIT 1').bind(f.id).first();
  if (presa) { // a troca parou a resposta e não chegou ao outro assunto (Hermes fora do ar): este toque termina o que faltou, para onde ele disser agora
    await h.pode(env); const { id } = await destino(env, pedido);
    return { ...await entregar(env, h, { ...f, conv: id === NOVO ? await h.nova(env, f.texto) : id, nova: id === NOVO }, id, 'ele', `troca_${f.id}_${presa.run_id}`), refeita: true };
  }
  if (f.estado !== 'levada' && f.estado !== 'espera') throw erro(409, 'sem_destino', 'Essa fala ainda não foi para lugar nenhum.');
  let para = (await destino(env, pedido)).id;
  if (para === f.conv) { await env.DB.prepare("UPDATE porta_falas SET estado = 'levada', vai_para = NULL WHERE id = ?").bind(f.id).run(); return { ...await ficha(env, f.id), refeita: false }; }
  const run = await env.DB.prepare('SELECT * FROM hermes_runs WHERE run_id = ?').bind(f.run_id).first();
  if (!run) throw erro(409, 'antiga', 'Essa fala é antiga demais para trocar de lugar.');
  const de = f.conv, por = f.por, criar = async () => { if (para === NOVO) para = await h.nova(env, f.texto); return para; };
  const conta = refeita => anotar(env, { fala: f.id, o: 'trocou', de, para: pedido, por, refeita, depois_ms: Date.now() - f.em });
  let s = await h.estado(env, run.run_id);
  if (!s.fim) {
    if (await h.usou(env, run.run_id)) { // já fez alguma coisa: termina, e só então muda
      await env.DB.prepare("UPDATE porta_falas SET estado = 'espera', vai_para = ? WHERE id = ?").bind(await criar(), f.id).run(); conta(false);
      return { ...await ficha(env, f.id), refeita: false };
    }
    await h.pode(env); // pausado, o outro assunto não poderia responder: melhor nem parar esta
    s = await h.parar(env, run.run_id);
    // entre olhar e parar ela pode ter começado algo, ou terminado: aí nada roda de novo
    if (s.status !== 'completed' && !await h.usou(env, run.run_id, true)) {
      await criar();
      await env.DB.batch([
        env.DB.prepare('INSERT INTO porta_levadas (run_id, fala, de, para, desde, texto, em) VALUES (?, ?, ?, NULL, ?, ?, ?) ON CONFLICT(run_id) DO UPDATE SET para = NULL').bind(run.run_id, f.id, run.conv_id, run.created, run.texto, Date.now()),
        env.DB.prepare("UPDATE porta_falas SET estado = 'indo', conv = ?, run_id = NULL, vai_para = NULL WHERE id = ?").bind(para, f.id),
      ]);
      await avisar(env, run.run_id, run.conv_id, `Ele levou embora desta conversa, para outro assunto, a fala ${citar(f.texto, 200)}, que você não chegou a responder. Não responda aqui.`);
      conta(true);
      return { ...await entregar(env, h, { ...f, conv: para, estado: 'indo', nova: pedido === NOVO }, para, 'ele', `troca_${f.id}_${run.run_id}`), refeita: true };
    }
  }
  await mover(env, h, f, await env.DB.prepare('SELECT * FROM hermes_runs WHERE run_id = ?').bind(run.run_id).first(), await criar()); conta(false);
  return { ...await ficha(env, f.id), refeita: false };
}

/** As trocas que esperavam a resposta terminar. Chamada pela ronda e por quem abre a tela. */
export async function concluirTrocas(env, h) {
  const { results } = await env.DB.prepare("SELECT f.* FROM porta_falas f JOIN hermes_runs r ON r.run_id = f.run_id WHERE f.estado = 'espera'").all();
  for (const f of results || []) await umaPorVez(env, f.id, async () => {
    const x = await lerFala(env, f.id); if (x?.estado !== 'espera') return;
    if (!(await h.estado(env, x.run_id)).fim) return;
    await mover(env, h, x, await env.DB.prepare('SELECT * FROM hermes_runs WHERE run_id = ?').bind(x.run_id).first(), x.vai_para);
  }).catch(e => console.error('porta (troca)', e && (e.code || e.name)));
}

/** Dois toques no mesmo botão, ou o aparelho repetindo o envio: um depois do outro. */
export function umaPorVez(env, id, faz) {
  const { indo } = memoria(env), antes = indo.get(id) || Promise.resolve(), p = antes.catch(() => null).then(faz); indo.set(id, p);
  const tira = () => { if (indo.get(id) === p) indo.delete(id); }; p.then(tira, tira); return p;
}

/* ---------- o que o resto do servidor usa ---------- */
/** O histórico de uma conversa sem o que saiu dela e com o que chegou. `linhas` como o Hermes as guarda. */
export async function comTrocas(env, conv, linhas) {
  const { results } = await env.DB.prepare("SELECT * FROM porta_levadas l WHERE (de = ?1 OR para = ?1) AND NOT EXISTS (SELECT 1 FROM porta_falas f WHERE f.id = l.fala AND f.estado = 'indo') ORDER BY desde").bind(conv).all(); if (!results?.length) return linhas;
  let l = linhas;
  for (const x of results) if (x.de === conv) { const p = pedacoDaExecucao(l, x); if (p) l = [...l.slice(0, p[0]), ...l.slice(p[1])]; }
  for (const x of results) if (x.para === conv) {
    const novas = json(x.linhas, []).map(y => ({ ...y, id: `t${x.run_id.slice(-8)}-${y.id}` })), em = novas[0]?.timestamp || 0;
    let i = l.findIndex(y => y?.role === 'user' && y.display_kind !== 'steer' && y.timestamp > em); if (i < 0) i = l.length; // entre uma troca e outra, nunca no meio de uma
    l = [...l.slice(0, i), ...novas, ...l.slice(i)];
  }
  return l;
}
export const avisosDaPorta = async (env, conv) => (await env.DB.prepare('SELECT run_id, texto FROM porta_avisos WHERE conv = ? AND dito IS NULL ORDER BY em LIMIT 5').bind(conv).all()).results || [];
export const avisosDitos = async (env, conv, avisos, run) => { for (const a of avisos) await env.DB.prepare('UPDATE porta_avisos SET dito = ? WHERE run_id = ? AND conv = ? AND texto = ?').bind(run, a.run_id, conv, a.texto).run(); };
export const esquecerConversa = (env, conv) => env.DB.batch([env.DB.prepare('DELETE FROM porta_levadas WHERE para = ?').bind(conv), env.DB.prepare('DELETE FROM porta_avisos WHERE conv = ?').bind(conv), env.DB.prepare("DELETE FROM porta_falas WHERE conv = ? AND estado <> 'duvida'").bind(conv)]);
// só a que chegou à conversa: nas outras, esta é a única cópia do que ele disse
const limparVelhas = env => env.DB.prepare("DELETE FROM porta_falas WHERE em < ? AND estado = 'levada'").bind(Date.now() - GUARDA).run();

/** /api/hermes/porta*. h: o que mora em src/hermes.js (nova, enviar, estado, parar, usou, linhas, pode, corpo, max). Devolve null se a rota não é daqui. */
export async function portaRota(req, env, url, h) {
  const m = req.method, x = url.pathname.match(/^\/api\/hermes\/porta(?:\/([A-Za-z0-9_-]{5,80})(?:\/(escolher|trocar))?)?$/); if (!x) return null;
  const ligada = await portaLigada(env), [, id, acao] = x;
  if (!id && m === 'GET') {
    if (ligada) env.CARTEIRO.acordar?.();
    await limparVelhas(env); await concluirTrocas(env, h);
    const { results } = await env.DB.prepare("SELECT id FROM porta_falas WHERE estado = 'duvida' ORDER BY em LIMIT 20").all();
    return { ligada, duvidas: await Promise.all((results || []).map(r => ficha(env, r.id))) };
  }
  if (m === 'POST' && (!id || id === 'olhar') && !acao) {
    const b = await h.corpo(req), fora = erro(409, 'porta_desligada', 'A caixa única está desligada em Ajustes.');
    if (!ligada && (id || !ID_FALA.test(String(b.id || '')) || !await lerFala(env, b.id))) throw fora; // a que já entrou termina o caminho dela
    if (id) { const t = String(b.texto ?? '').trim(); if (t && t.length <= h.max) adiantar(env, t); return b.esperar === true && t ? { ok: true, ...await paraOnde(env, t) } : { ok: true }; }
    return umaPorVez(env, String(b.id), async () => {
      if (await env.DB.prepare("SELECT 1 AS n FROM envios WHERE id = ? AND estado = 'desistiu'").bind(String(b.id)).first()) throw erro(409, 'desistiu', 'Você tirou esta mensagem antes de ela sair.');
      return entrar(env, h, b);
    });
  }
  if (!id) return null;
  const achar = async () => { const f = await lerFala(env, id); if (!f) throw erro(404, 'not_found', 'Fala não encontrada.'); return f; };
  if (m === 'GET' && !acao) { await achar(); await concluirTrocas(env, h); return ficha(env, id); }
  if (m !== 'POST' || !acao) return null;
  // responder a uma dúvida e trocar valem mesmo com a caixa desligada: é o que ficou aberto
  const { para } = await h.corpo(req);
  return umaPorVez(env, id, async () => {
    const f = await achar(); if (acao === 'trocar') return trocar(env, h, f, para);
    if (f.estado === 'indo') return entregar(env, h, f, f.conv, f.por);
    if (f.estado !== 'duvida') return ficha(env, id); // o segundo toque
    const d = await destino(env, para); anotar(env, { fala: id, o: 'escolheu', para: d.id, estava: json(f.opcoes, []).indexOf(d.id), depois_ms: Date.now() - f.em });
    return entregar(env, h, f, d.id, 'ele');
  });
}
