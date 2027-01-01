// Minha Vida · a mensagem que ele mandou tem nome. O aparelho a guarda e repete até o servidor responder; aqui a repetida é reconhecida, e a Rami responde uma vez só.
// O caso difícil é o do meio: o Hermes pode ter aceitado e o aceite não ter voltado. Aí ninguém diz "não chegou": repete-se o mesmo pedido, com a mesma chave e o mesmo corpo, e o Hermes
// devolve a execução que já tinha. A chave dele vale 24 h; depois disso, quem responde é o histórico da conversa.
import { HttpError } from './http.js';
import { semEstado } from './historico.js';
import { umaPorVez } from './porta.js';

const ID = /^[A-Za-z0-9_-]{8,80}$/, GUARDA = 90 * 864e5;
export const CHAVE_VALE = 20 * 3600e3;
const limpo = t => String(t ?? '').replace(/\s+/g, ' ').trim();
const ler = (env, id) => env.DB.prepare('SELECT * FROM envios WHERE id = ?').bind(id).first();
const marcar = (env, id, { estado, conv = null, run = null, meio = 0 }) => env.DB.prepare('INSERT INTO envios (id, em, estado, conv, run_id, meio) VALUES (?1, ?2, ?3, ?4, ?5, ?6) ON CONFLICT(id) DO UPDATE SET estado = ?3, conv = COALESCE(?4, conv), run_id = ?5, meio = ?6').bind(id, Date.now(), estado, conv, run, meio).run();
const conferirId = id => { if (typeof id !== 'string' || !ID.test(id)) throw new HttpError(400, 'bad_request', 'Mensagem sem identificação válida.'); return id; };
const incerta = () => new HttpError(409, 'incerta', 'Ainda não sei se a Rami recebeu esta mensagem. Confiro quando a resposta de agora acabar.');
/** A caixa única guarda as dela em outro lugar (porta_falas); a mesma mensagem pode voltar por aqui. */
const naPorta = async (env, id) => { const f = await env.DB.prepare('SELECT conv, run_id, estado FROM porta_falas WHERE id = ?').bind(id).first(); return f && { estado: f.estado === 'indo' || f.estado === 'decidindo' ? 'indo' : 'recebida', conv: f.conv, run_id: f.run_id, porta: true }; };
const situacao = async (env, id) => await naPorta(env, id) || await ler(env, id) || { estado: 'nao', conv: null, run_id: null };
const ficha = x => ({ estado: x.estado === 'novo' ? 'nao' : x.estado, conversa: x.conv || null, run_id: x.run_id || null });

/** A mensagem já está no histórico da conversa? linhas: como o Hermes as guarda. meio: só as que entraram no meio de uma resposta. */
export const noHistorico = (linhas, texto, desde, meio = false) => { const alvo = limpo(texto); return !!alvo && linhas.some(x => x?.role === 'user' && (x.display_kind === 'steer') === meio && x.timestamp * 1000 >= desde - 5000 && (meio ? limpo(x.content).includes(alvo) : limpo(semEstado(x.content)) === alvo)); };

async function repetida(env, x) {
  const r = x.run_id && await env.DB.prepare('SELECT status, modo FROM hermes_runs WHERE run_id = ?').bind(x.run_id).first();
  return { run_id: x.run_id || '', status: r?.status || 'desconhecido', modo: r?.modo || 'smart', com: 'rami', conversa: x.conv, repetida: true };
}

/**
 * Entrega uma mensagem com nome. h.entregar(chave) manda de verdade; h.linhas() lê o histórico; h.estado(run) diz se a execução acabou.
 * Uma recusa antes de o Hermes entrar na história devolve o nome ao começo: não chegou, e pode ir de novo.
 */
export function entregarUmaVez(env, id, conv, texto, h) {
  return umaPorVez(env, conferirId(id), async () => {
    const x = await situacao(env, id);
    if (x.estado === 'recebida') return repetida(env, x);
    if (x.estado === 'desistiu') throw new HttpError(409, 'desistiu', 'Você tirou esta mensagem antes de ela sair.');
    if (x.porta) throw incerta(); // a caixa única ainda a leva
    if (x.estado === 'indo' && x.meio) { if (await entrouNoMeio(env, x, texto, h)) { await marcar(env, id, { ...x, run: x.run_id, estado: 'recebida' }); return repetida(env, x); } }
    else if (x.estado === 'indo' && Date.now() - x.em > CHAVE_VALE && noHistorico(await h.linhas(), texto, x.em)) { await marcar(env, id, { conv, estado: 'recebida' }); return repetida(env, { ...x, conv }); }
    const chave = 'envio_' + id; await marcar(env, id, { conv, estado: 'indo' });
    try { const r = await h.entregar(chave); await marcar(env, id, { conv, run: r.run_id, estado: 'recebida' }); return r; }
    catch (e) { if (!await env.DB.prepare('SELECT 1 AS n FROM hermes_pedidos WHERE chave = ?').bind(chave).first()) await marcar(env, id, { conv, estado: 'novo' }); throw e; }
  });
}

async function entrouNoMeio(env, x, texto, h) {
  if (noHistorico(await h.linhas(), texto, x.em, true)) return true;
  if (!(await h.estado(x.run_id)).fim) throw incerta(); // ela só aparece no histórico quando a Rami a lê
  return false;
}
/** A orientação. O Hermes não reconhece a repetida: na dúvida, quem diz é o histórico, e até lá ninguém manda de novo. */
export function orientarUmaVez(env, id, e, texto, h) {
  return umaPorVez(env, conferirId(id), async () => {
    const x = await situacao(env, id);
    if (x.estado === 'recebida') return { ok: true, repetida: true };
    if (x.estado === 'desistiu') throw new HttpError(409, 'desistiu', 'Você tirou esta mensagem antes de ela sair.');
    if (x.estado === 'indo') {
      if (!x.meio) throw incerta();
      if (!await entrouNoMeio(env, x, texto, h)) { await marcar(env, id, { estado: 'novo' }); throw new HttpError(409, 'nao_orientavel', 'Essa resposta não aceita mais orientação; a mensagem vai para a fila.'); }
    } else {
      await marcar(env, id, { conv: e.conv_id, run: e.run_id, meio: 1, estado: 'indo' });
      try { await h.entregar(); } catch (erro) { if (erro.status === 409) await marcar(env, id, { estado: 'novo' }); throw erro; }
    }
    await marcar(env, id, { conv: e.conv_id, run: e.run_id, meio: 1, estado: 'recebida' }); return { ok: true };
  });
}

/** A fala que já tinha ido como rascunho (src/rascunho.js) e ele confirmou: daqui em diante ela é uma mensagem com nome, recebida. firmar() lança se o rascunho não vale mais, e aí ela vai do jeito comum, com o mesmo nome. */
export function firmarUmaVez(env, id, conv, run, firmar) {
  return umaPorVez(env, conferirId(id), async () => {
    const x = await situacao(env, id); if (x.estado === 'recebida') return repetida(env, x);
    if (x.estado === 'desistiu') throw new HttpError(409, 'desistiu', 'Você tirou esta mensagem antes de ela sair.');
    const r = firmar(); await marcar(env, id, { conv, run, estado: 'recebida' }); return r;
  });
}

/** A conversa que nasce com a mensagem: repetir devolve a mesma, se ele não a apagou. */
export function conversaUmaVez(env, id, criar) {
  return umaPorVez(env, conferirId(id), async () => {
    const x = await ler(env, id), c = x?.conv && await env.DB.prepare('SELECT id, title, created, updated FROM hermes_conv WHERE id = ?').bind(x.conv).first();
    if (c) return { id: c.id, titulo: c.title, criada: c.created, atualizada: c.updated };
    const n = await criar(); await marcar(env, id, { conv: n.id, estado: 'novo' }); return n;
  });
}

/** GET /api/hermes/envios/:id e POST .../desistir. Devolve null se a rota não é daqui. */
export async function enviosRota(req, env, url) {
  const x = url.pathname.match(/^\/api\/hermes\/envios\/([^/]+)(\/desistir)?$/); if (!x) return null; const id = conferirId(x[1]);
  if (req.method === 'GET' && !x[2]) { await env.DB.prepare('DELETE FROM envios WHERE em < ?').bind(Date.now() - GUARDA).run(); return ficha(await situacao(env, id)); }
  if (req.method !== 'POST' || !x[2]) return null;
  return umaPorVez(env, id, async () => { const s = await situacao(env, id); if (s.estado === 'nao' || s.estado === 'novo') { await marcar(env, id, { estado: 'desistiu' }); return { ...ficha(s), estado: 'desistiu' }; } return ficha(s); });
}

/* ---------- o pedido ao Hermes ---------- */
/** Um pedido com chave: { run_id } se o Hermes já aceitou; senão { corpo }, o da primeira vez, que é o que ele reconhece. */
export async function pedidoComChave(env, chave, corpo) {
  await env.DB.prepare('DELETE FROM hermes_pedidos WHERE em < ?').bind(Date.now() - 7 * 864e5).run();
  await env.DB.prepare('INSERT INTO hermes_pedidos (chave, corpo, em) VALUES (?, ?, ?) ON CONFLICT(chave) DO NOTHING').bind(chave, corpo, Date.now()).run();
  return await env.DB.prepare('SELECT corpo, run_id FROM hermes_pedidos WHERE chave = ?').bind(chave).first() || { corpo };
}
export const pedidoAceito = (env, chave, run) => env.DB.prepare("UPDATE hermes_pedidos SET corpo = '', run_id = ? WHERE chave = ?").bind(run, chave).run();
/** Ele respondeu que não (e não que caiu no meio): da próxima vez o pedido é montado de novo, com o modelo e o estado de lá. */
export const pedidoRecusado = (env, chave, status) => (status >= 400 && status < 500 && status !== 409) || status === 503 ? env.DB.prepare('DELETE FROM hermes_pedidos WHERE chave = ?').bind(chave).run() : null;
