// Minha Vida · o Quadro dos agentes: ideias guardadas, ordem da fila, desfazer e o que sai do quadro (só com RAMI_UNA).
//
// Soltar um cartão na Fila põe um agente para trabalhar. Para um gesto sem querer não gastar nada, quem entra pelo quadro fica seguro
// por ESPERA_DESFAZER: a fila (andarFila, em rami.js) pula quem está seguro, e o app mostra "Desfazer" por um pouco menos que isso.
// Cada ação guarda em hermes_trabalhos.antes como a linha estava, e /voltar põe de volta exatamente aquilo.
import { HttpError } from './http.js';
import { semSegredos } from './historico.js';
import { SEM_PEDIDO } from './muito-alto.js';
import { guardarTrabalho, pedidoDoTrabalho, sentido } from './rami.js';
import { oficioDe } from './robo.js';

export const ESPERA_DESFAZER = 8000; // o app oferece o desfazer por 6 s: sobra para a rede
const TARDE = 60e3; // o desfazer de um começo que chega depois ainda vale por um minuto: para o agente
const ID_IDEIA = /^[A-Za-z0-9_-]{1,80}$/, MAX_IDEIAS = 200;
const str = (v, n) => String(v ?? '').slice(0, n), json = v => { try { return JSON.parse(v); } catch { return null; } };
const GUARDADAS = ['estado', 'criado', 'inicio', 'fim', 'resultado', 'run_id', 'retomar', 'pedido', 'aviso', 'aviso_run', 'aviso_em', 'aviso_vezes', 'ordem', 'fora'];
const foto = t => Object.fromEntries(GUARDADAS.map(k => [k, t[k] ?? null]));
const recusa = (texto, codigo = 'agente_ocupado') => new HttpError(409, codigo, texto);

/** Título de um pedido escrito em uma frase, como o elenco aprovado corta. */
export function tituloDaIdeia(texto) {
  const l = [...String(texto).replace(/\s+/g, ' ').trim()], t = l.length > 52 ? l.slice(0, 50).join('').trim() + '…' : l.join('');
  return t.charAt(0).toUpperCase() + t.slice(1);
}

const fichaDaIdeia = i => ({ id: i.id, titulo: i.titulo, texto: i.texto, porque: i.porque || '', de: i.de, criada: i.criada, oficio: i.oficio || oficioDe(i.titulo, i.texto) });
export async function listarIdeias(env) {
  const { results } = await env.DB.prepare('SELECT * FROM quadro_ideias WHERE fora IS NULL AND comecou IS NULL ORDER BY criada DESC, id LIMIT ?').bind(MAX_IDEIAS).all();
  return (results || []).map(fichaDaIdeia);
}
const umaIdeia = async (env, id) => {
  const i = ID_IDEIA.test(id) && await env.DB.prepare('SELECT * FROM quadro_ideias WHERE id = ?').bind(id).first();
  if (!i) throw new HttpError(404, 'not_found', 'Ideia não encontrada.');
  return i;
};

/** Guarda uma ideia. O mesmo id de novo não muda nada: é o aparelho repetindo o envio. */
export async function guardarIdeia(env, { id, titulo, texto, porque, de = 'dono', conversa = null, peso = null }, agora = Date.now()) {
  texto = str(texto, 12000).trim();
  if (!ID_IDEIA.test(String(id || ''))) throw new HttpError(400, 'bad_request', 'Ideia inválida.');
  if (!texto) throw new HttpError(400, 'bad_request', 'Escreva a ideia.');
  titulo = tituloDaIdeia(titulo || texto);
  await env.DB.prepare('INSERT INTO quadro_ideias (id, titulo, texto, porque, de, conversa, oficio, peso, criada) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?) ON CONFLICT(id) DO NOTHING')
    .bind(id, titulo, texto, str(porque, 400).trim(), de, conversa, oficioDe(titulo, texto), peso, agora).run();
  return umaIdeia(env, id);
}
export async function descartarIdeia(env, id, volta = false) {
  await umaIdeia(env, id);
  await env.DB.prepare('UPDATE quadro_ideias SET fora = ? WHERE id = ?').bind(volta ? null : Date.now(), id).run();
}

/**
 * A ideia vira agente, na fila e seguro. Se ela já teve um agente (começou e foi desfeita, ou voltou da fila), é o mesmo: mesmo robô, mesma conversa.
 * @param {{sessao:()=>Promise<string>, limite:()=>Promise<void>}} acoes  sessao cria a do Hermes e devolve o id
 */
export async function comecarIdeia(env, id, acoes, agora = Date.now()) {
  const i = await umaIdeia(env, id);
  if (i.comecou) { if (i.agente) return i.agente; throw recusa('Essa ideia está começando agora.'); }
  await acoes.limite();
  // dois toques, ou o aparelho repetindo o envio: só um cria
  const vez = await env.DB.prepare('UPDATE quadro_ideias SET comecou = ?, fora = NULL WHERE id = ? AND comecou IS NULL').bind(agora, id).run();
  if (!vez.meta.changes) { const outro = await umaIdeia(env, id); if (outro.agente) return outro.agente; throw recusa('Essa ideia está começando agora.'); }
  try {
    const velho = i.agente && await env.DB.prepare('SELECT * FROM hermes_trabalhos WHERE conv_id = ?').bind(i.agente).first();
    const antes = { ideia: { id } }, limpo = velho && (velho.limpo || velho.limpando); // a conversa dele saiu do Hermes (servidor/limpeza.mjs): nasce outro, com o pedido inteiro
    if (velho && !limpo) {
      if (velho.estado === 'fila' || velho.estado === 'rodando') return velho.conv_id;
      antes.linha = foto(velho);
      await env.DB.prepare(`UPDATE hermes_trabalhos SET estado = 'fila', fim = NULL, fora = NULL, aviso = NULL, run_id = NULL, ordem = ?1, espera_ate = ?2, antes = ?3 WHERE conv_id = ?4 AND estado NOT IN ('fila', 'rodando') AND limpo IS NULL AND limpando IS NULL`)
        .bind(agora, agora + ESPERA_DESFAZER, JSON.stringify(antes), velho.conv_id).run();
      return velho.conv_id;
    }
    const conv = i.conversa && await env.DB.prepare('SELECT id FROM hermes_conv WHERE id = ?').bind(i.conversa).first();
    const agente = await acoes.sessao();
    await guardarTrabalho(env, agente, conv ? conv.id : '', { ...pedidoDoTrabalho({ titulo: i.titulo, objetivo: limpo && !i.texto.includes(velho.pedido) ? velho.pedido + '\n\n' + i.texto : i.texto, peso: i.peso }), titulo: i.titulo }, agora);
    await env.DB.batch([
      env.DB.prepare('UPDATE hermes_trabalhos SET espera_ate = ?, antes = ?, oficio = ? WHERE conv_id = ?').bind(agora + ESPERA_DESFAZER, JSON.stringify(antes), i.oficio, agente),
      env.DB.prepare('UPDATE quadro_ideias SET agente = ? WHERE id = ?').bind(agente, id),
    ]);
    return agente;
  } catch (e) { await env.DB.prepare('UPDATE quadro_ideias SET comecou = NULL WHERE id = ?').bind(id).run(); throw e; }
}

/** Da fila para as Ideias, com o pedido inteiro. Quem já tinha trabalhado continua na mesma conversa quando recomeçar. */
export async function guardarNasIdeias(env, t, agora = Date.now()) {
  if (t.estado !== 'fila') throw recusa('Só quem está na fila volta para as Ideias.');
  if (await env.DB.prepare('SELECT 1 AS n FROM oficina_preparos WHERE agente = ?').bind(t.conv_id).first()) throw recusa('Este agente é da oficina noturna: dá para parar, não para guardar.');
  const era = await env.DB.prepare('SELECT * FROM quadro_ideias WHERE agente = ? ORDER BY comecou DESC LIMIT 1').bind(t.conv_id).first(), id = era?.id || 'i_' + t.conv_id;
  const r = await env.DB.prepare("UPDATE hermes_trabalhos SET estado = 'parado', fim = ?1, fora = ?1, espera_ate = NULL, antes = ?2 WHERE conv_id = ?3 AND estado = 'fila'")
    .bind(agora, JSON.stringify({ linha: foto(t), guardada: { id, nova: !era, comecou: era?.comecou ?? null } }), t.conv_id).run();
  if (!r.meta.changes) throw recusa('Ele acabou de começar.');
  if (era) await env.DB.prepare('UPDATE quadro_ideias SET comecou = NULL, fora = NULL WHERE id = ?').bind(id).run();
  else await env.DB.prepare("INSERT INTO quadro_ideias (id, titulo, texto, de, conversa, oficio, peso, agente, criada) VALUES (?, ?, ?, 'dono', ?, ?, ?, ?, ?) ON CONFLICT(id) DO UPDATE SET comecou = NULL, fora = NULL, texto = excluded.texto")
    .bind(id, t.titulo, t.retomar || t.pedido, t.pai || null, t.oficio || oficioDe(t.titulo, t.pedido), t.peso, t.conv_id, agora).run();
  return id;
}

/** O que guardar antes de retomar pelo quadro (corrigirAgente): a linha como está. */
export const fotoParaVoltar = t => JSON.stringify({ linha: foto(t) });

/**
 * Desfaz a última ação do quadro neste agente. Quem ainda não começou volta exatamente ao que era. Um começo de ideia cujo desfazer
 * chegou tarde para o agente e devolve a ideia; retomar que já começou não se desfaz, porque o resultado de antes já foi trocado.
 */
export async function voltarAgente(env, t, parar, agora = Date.now()) {
  const a = json(t.antes), ideia = await env.DB.prepare('SELECT * FROM quadro_ideias WHERE agente = ? AND comecou > ?').bind(t.conv_id, agora - TARDE).first();
  if (a && (a.guardada ? t.estado === 'parado' : t.estado === 'fila')) {
    const l = a.linha || { ...foto(t), estado: 'parado', fim: agora, fora: agora };
    const r = await env.DB.prepare(`UPDATE hermes_trabalhos SET ${GUARDADAS.map(k => k + ' = ?').join(', ')}, espera_ate = NULL, antes = NULL WHERE conv_id = ? AND estado = ?`).bind(...GUARDADAS.map(k => l[k]), t.conv_id, t.estado).run();
    if (r.meta.changes) {
      if (a.ideia) await env.DB.prepare('UPDATE quadro_ideias SET comecou = NULL WHERE id = ?').bind(a.ideia.id).run();
      if (a.guardada?.nova) await env.DB.prepare('DELETE FROM quadro_ideias WHERE id = ? AND comecou IS NULL').bind(a.guardada.id).run();
      else if (a.guardada) await env.DB.prepare('UPDATE quadro_ideias SET comecou = ? WHERE id = ?').bind(a.guardada.comecou, a.guardada.id).run();
      return;
    }
  }
  if (!ideia) throw recusa(t.estado === 'rodando' ? 'Ele já tinha começado.' : 'Não há o que desfazer.', 'ja_comecou');
  await parar();
  await env.DB.batch([
    env.DB.prepare('UPDATE hermes_trabalhos SET fora = ?, antes = NULL, espera_ate = NULL, aviso = NULL WHERE conv_id = ?').bind(agora, t.conv_id),
    env.DB.prepare('UPDATE quadro_ideias SET comecou = NULL WHERE id = ?').bind(ideia.id),
  ]);
}

/** Tirar do quadro só marca: a conversa, o resultado e o robô continuam. */
export async function tirarDoQuadro(env, t, volta) {
  const r = await env.DB.prepare("UPDATE hermes_trabalhos SET fora = ? WHERE conv_id = ? AND estado NOT IN ('fila', 'rodando')").bind(volta ? null : Date.now(), t.conv_id).run();
  if (!r.meta.changes) throw recusa('Quem está trabalhando ou na fila não sai do quadro.');
}

/** A ordem da fila é a prioridade. `ids` é a lista que a tela tinha: quem já saiu da fila é ignorado, e quem ela não conhecia fica atrás. */
export async function ordenarFila(env, ids) {
  const { results } = await env.DB.prepare(`SELECT conv_id, ${sentido} AS k FROM hermes_trabalhos WHERE estado = 'fila' ORDER BY k, criado`).all();
  const fila = results || [], tem = new Set(fila.map(x => x.conv_id)), quero = [...new Set((Array.isArray(ids) ? ids : []).map(String))].filter(x => tem.has(x));
  const nova = [...quero, ...fila.map(x => x.conv_id).filter(x => !quero.includes(x))];
  // os lugares são os mesmos de antes, trocados de dono: quem chegar depois continua entrando no fim
  let ultimo = -Infinity; const lugares = fila.map(x => (ultimo = Math.max(x.k, ultimo + .01)));
  if (nova.length) await env.DB.batch(nova.map((id, i) => env.DB.prepare("UPDATE hermes_trabalhos SET ordem = ? WHERE conv_id = ? AND estado = 'fila'").bind(lugares[i], id)));
}

/** Por que ainda não começou, em poucas palavras, para o cartão. `ctx` é o mesmo para a lista inteira (contextoDaFila). */
export function motivoNaFila(t, ctx, agora = Date.now()) {
  if (t.espera_ate > agora) return 'Começa em instantes';
  if (ctx.esperamOk.has(t.conv_id)) return 'Espera seu OK em Controle';
  if (ctx.segura) return ctx.segura === 'está tudo pausado' ? 'Está tudo pausado' : 'Espera o Hermes reiniciar';
  if (t.peso === 'pesado') {
    const i = ctx.pesados.findIndex(x => x.conv_id === t.conv_id);
    if (i > 0) return `Depois de “${ctx.pesados[i - 1].titulo}”`;
    if (ctx.vez) return `Espera “${ctx.vez.titulo}”`;
  }
  if (!ctx.cabe) return 'Espera memória livre no notebook';
  return ctx.rodando >= ctx.limite ? `Já há ${ctx.rodando} trabalhando` : 'Começa já';
}
export async function contextoDaFila(env, { limite, segura, cabe }) {
  const { results } = await env.DB.prepare(`SELECT conv_id, titulo, estado, peso, NOT (${SEM_PEDIDO}) AS ok FROM hermes_trabalhos WHERE estado IN ('fila', 'rodando') ORDER BY ${sentido}, criado`).all(), l = results || [];
  return { limite, segura, cabe, rodando: l.filter(x => x.estado === 'rodando').length, vez: l.find(x => x.estado === 'rodando' && x.peso === 'pesado') || null, pesados: l.filter(x => x.estado === 'fila' && x.peso === 'pesado' && !x.ok), esperamOk: new Set(l.filter(x => x.ok).map(x => x.conv_id)) };
}

/* ---------- ajudantes ---------- */
const primeiraFrase = t => { const s = String(t || '').replace(/\s+/g, ' ').trim(), m = s.match(/^(.{12,}?)[.:;](\s|$)/); return semSegredos(m ? m[1] : s).slice(0, 120); };
/**
 * Junta o que o histórico mostra agora com o que já estava guardado: a leitura é das últimas linhas, então o pedido de ajuda ou a
 * resposta podem já ter ficado para trás. Delegação nova, com as antigas encerradas, começa outra leva.
 */
export function juntarAjudantes(guardado, msgs) {
  let l = (json(guardado) || []).filter(x => x && x.d);
  const leva = (d, metas) => { if (!l.some(x => x.d === d)) { if (l.every(x => x.estado !== 'trabalhando')) l = []; metas.forEach((m, i) => l.push({ d, n: i + 1, meta: primeiraFrase(m), estado: 'trabalhando' })); } };
  const volta = (d, rs) => { leva(d, rs.map(r => r.meta)); for (const r of rs) { const x = l.find(y => y.d === d && y.n === r.n); if (x) Object.assign(x, { estado: r.ok ? 'pronto' : 'falhou', fala: semSegredos(String(r.texto || '')).trim().slice(0, 600) }); } };
  for (const m of msgs) {
    for (const c of m.chamadas || []) if (c.sub) { const d = c.sub.id || c.id; if (c.sub.id || c.sub.resultados) { leva(d, c.sub.metas); if (c.sub.resultados) volta(d, c.sub.resultados); } }
    if (m.sub?.id) volta(m.sub.id, m.sub.resultados);
  }
  return l;
}
export const fichaDosAjudantes = (l, vivo) => l.map((x, i) => ({ id: String(i + 1), meta: x.meta, estado: !vivo && x.estado === 'trabalhando' ? 'parado' : x.estado, ...(x.fala ? { fala: x.fala } : {}) }));
