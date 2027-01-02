// Rascunho da conversa por voz: a fala segue para a Rami numa pausa curta, antes de o fim estar confirmado, para a resposta já vir a caminho.
// Nada do que ela faz antes da confirmação tem efeito: a ação espera em /api/agente/permissao (o plugin do Hermes pergunta ali antes de cada ferramenta), e o som, no app.
//   POST /api/hermes/conversas/:id/rascunho    {texto, ouviu?, mesa?} como /enviar, mas fica aberto; em PRAZO sem confirmação, é largado
//   POST /api/hermes/execucoes/:run/firmar     {id?} ele terminou mesmo; id = o nome da mensagem (src/envios.js). 410: já foi largado, e nada aconteceu; mande de novo
//   POST /api/hermes/execucoes/:run/largar     ele continuou a frase: a resposta para e a troca some da tela. 409 ja_agiu: ela já fez alguma coisa, então a resposta segue
// Vale também para uma fala já confirmada, enquanto ela só pensou. Some da tela pelo mesmo caminho do Trocar (porta_levadas sem destino): o Hermes não sabe apagar uma troca, então a próxima
// mensagem avisa a Rami que aquilo era o começo desta. Fica só na memória: dura segundos.
import { HttpError } from './http.js';

const PRAZO = 6000, GUARDA = 120_000, COMECO = 10 * 60e3;
/** O plugin espera 2 s pela resposta. */
const ESPERA_ACAO = 1700;
const vivos = new Map(), comecos = new Map(); // run -> rascunho; conversa -> o começo que foi largado

/** Só numa conversa parada: com outra resposta no meio, a fala vira orientação ou entra na fila, e isso já é efeito. */
export async function cabe(env, conv) {
  return !await env.DB.prepare('SELECT 1 AS n FROM hermes_runs WHERE conv_id = ? AND fim IS NULL LIMIT 1').bind(conv).first();
}
export function abrir(env, h, { run, conv, titulo = null }) {
  const r = { run, conv, titulo, estado: 'aberto', soltar: null }; r.decidido = new Promise(ok => { r.soltar = ok; });
  r.prazo = setTimeout(() => largar(env, h, run).catch(e => console.error('rascunho (prazo)', e && (e.code || e.name))), abrir.prazo); r.prazo.unref?.();
  vivos.set(run, r); return r;
}
/** Outra fala entrou na conversa: o começo que foi largado antes dela não segura mais nada. */
export function novaFala(conv) { for (const [k, x] of vivos) if (x.conv === conv && x.estado === 'largado') vivos.delete(k); }
abrir.prazo = PRAZO; // os testes encurtam
/** Execução que ele ainda não confirmou: nenhuma tela mostra. */
export const aberto = run => vivos.get(run)?.estado === 'aberto';
/** Antes de cada ferramenta: enquanto a fala não está confirmada, espera. Devolve true se a ação não pode sair sozinha. */
export async function segurar(conv) {
  const r = [...vivos.values()].find(x => x.conv === conv && x.estado !== 'firme'); if (!r) return false;
  if (r.estado === 'largado') return true;
  await Promise.race([r.decidido, new Promise(ok => { setTimeout(ok, ESPERA_ACAO).unref?.(); })]);
  return r.estado !== 'firme';
}
export function firmar(run) {
  const r = vivos.get(run); if (!r || r.estado === 'largado') throw new HttpError(410, 'rascunho_largado', 'Esse começo de fala já foi largado.');
  if (r.estado === 'aberto') { r.estado = 'firme'; clearTimeout(r.prazo); r.soltar(); setTimeout(() => vivos.delete(run), GUARDA).unref?.(); }
  return { run_id: run };
}
const largada = env => run => env.DB.prepare('DELETE FROM porta_levadas WHERE run_id = ? AND para IS NULL').bind(run).run();
export async function largar(env, h, run) {
  const e = await env.DB.prepare('SELECT run_id, conv_id, created, texto FROM hermes_runs WHERE run_id = ?').bind(run).first();
  if (!e) throw new HttpError(404, 'not_found', 'Execução não encontrada.');
  const r = vivos.get(run), firme = r?.estado !== 'aberto'; // sem registro: mensagem comum
  if (r?.estado === 'largado') return { largado: true };
  const agiu = () => new HttpError(409, 'ja_agiu', 'Ela já começou a fazer o que você pediu.');
  if (firme && await h.usou(env, run, false, true)) throw agiu(); // olha de novo depois de parar
  const l = r || { run, conv: e.conv_id }; l.estado = 'largado'; clearTimeout(l.prazo); vivos.set(run, l); l.soltar?.();
  await env.DB.prepare('INSERT INTO porta_levadas (run_id, fala, de, para, desde, texto, em) VALUES (?, ?, ?, NULL, ?, ?, ?) ON CONFLICT(run_id) DO UPDATE SET para = NULL').bind(run, 'rascunho', e.conv_id, e.created, e.texto, Date.now()).run();
  try { await h.parar(env, run); }
  catch (x) { await largada(env)(run); vivos.delete(run); throw x; }
  // entre olhar e parar ela pode ter começado algo: aí a troca volta à tela, e nada é pedido duas vezes
  if (firme && await h.usou(env, run, true)) { await largada(env)(run); vivos.delete(run); throw agiu(); }
  await h.largou?.(env, run);
  comecos.set(e.conv_id, { texto: String(e.texto || ''), em: Date.now() });
  if (l.titulo != null) await env.DB.prepare('UPDATE hermes_conv SET title = ? WHERE id = ? AND title <> ?').bind(l.titulo, e.conv_id, l.titulo).run();
  setTimeout(() => vivos.delete(run), GUARDA).unref?.();
  return { largado: true };
}
/** Uma mensagem de verdade chegou com um rascunho ainda aberto (a confirmação se perdeu, ou ele escreveu de outro aparelho): o rascunho sai do caminho antes. */
export async function darLugar(env, h, conv) { for (const x of [...vivos.values()]) if (x.conv === conv && x.estado === 'aberto') await largar(env, h, x.run).catch(e => console.error('rascunho (lugar)', e && (e.code || e.name))); }
/** O que a Rami precisa saber junto da próxima fala; dito uma vez. */
export function contarComeco(conv) {
  const x = comecos.get(conv); comecos.delete(conv);
  return x && Date.now() - x.em < COMECO ? `A mensagem anterior a esta, «${x.texto.replace(/\s+/g, ' ').slice(0, 300)}», era o começo desta fala, mandado antes de ele terminar. Ignore-a: vale só a de agora, que está inteira.` : '';
}
