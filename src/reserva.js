// Reserva para quando a cota do Claude acaba (ajuste app.reserva, desligado de fábrica). Duas regras:
// 1. Agente de código fechado, marcado por quem o criou, passa para o GPT pelo programa pedir-fora: só leitura, em cópia, com a trava de dados pessoais. A troca aparece na conversa.
// 2. Conversa com a Rami nunca troca sozinha: o app diz que a cota acabou, quando volta, e pergunta. A reserva do próprio Hermes (fallback_providers) fica desligada porque trocaria também a conversa.
const LINHA = { reserva: /^[ \t]*reserva:[ \t]*gpt[ \t]*$/im, projeto: /^[ \t]*projeto:([^\n]*)$/im, teste: /^[ \t]*teste:([^\n]*)$/im }; // vale a primeira de cada; vazia = não marcado
const DO_KIT = /^[ \t]*(?:kit:[^\n]*|abra\b[^\n]*\bkit-(?:codigo|dados|design)\b[^\n]*)$/gim; // só vale para agente do Hermes: o GPT não tem as skills

/** O erro é a cota do Claude esgotada (e não um erro qualquer, nem a cota do próprio GPT)? */
export const ehCota = erro => /\b(?:hit|reached) your\b[^\n]{0,40}\blimit\b|\b(?:session|weekly|usage|plan|5-hour) limit (?:reached|exceeded)/i.test(String(erro || '')) && !/codex|gpt|openai/i.test(String(erro));
/** O Claude diz "resets 3:45pm" ou "resets Jan 5, 3pm"; o plugin do Hermes, "resets 2026-12-30T18:31:00Z". Aqui vira "15h45", "5/1, 15h" e "30/12, 15h31". Sem hora legível, devolve ''. */
const emSP = ms => new Date(ms - 3 * 3600e3).toISOString(); // São Paulo não tem mais horário de verão
const MESES = ['jan', 'feb', 'mar', 'apr', 'may', 'jun', 'jul', 'aug', 'sep', 'oct', 'nov', 'dec'];
export const quandoVolta = erro => (String(erro || '').match(/\bresets?\s+(?:at\s+)?([^·|()\n]{2,40}?)(?:\s*[()]|\s*[·|\n.]|$)/i)?.[1] || '').trim()
  .replace(/^\d{4}-\d\d-\d\dT\d\d:\d\d(?::\d\d)?Z$/, x => { const d = emSP(Date.parse(x)); return `${+d.slice(8, 10)}/${+d.slice(5, 7)}, ${+d.slice(11, 13)}h${d.slice(14, 16)}`; })
  .replace(/\b(\d{1,2})(?::(\d\d))?\s*([ap])m\b/i, (_, h, m, p) => `${h % 12 + (/p/i.test(p) ? 12 : 0)}h${m || ''}`).replace(/\b([a-z]{3})[a-z]*\.? (\d{1,2})\b/i, (x, m, d) => (MESES.includes(m.toLowerCase()) ? `${d}/${MESES.indexOf(m.toLowerCase()) + 1}` : x));
/** Uma marca por janela da cota: o aviso da conversa sai uma vez em cada uma. Só a hora = a próxima vez que o relógio marca essa hora; sem hora nenhuma, de 3 em 3 horas. */
export function marcaDaJanela(erro, agora = Date.now()) {
  const v = quandoVolta(erro), h = v.match(/^(\d+)h(\d*)$/);
  if (!h) return v || String(Math.floor(agora / (3 * 3600e3)));
  const ja = emSP(agora).slice(11, 16) > `${h[1].padStart(2, '0')}:${h[2] || '00'}`;
  const d = emSP(agora + (ja ? 864e5 : 0)); return `${+d.slice(8, 10)}/${+d.slice(5, 7)}, ${v}`; // igual ao que sai das frases com data
}

/** O pedido do agente diz que pode ir para fora? Precisa das três linhas; faltou uma, fica no Claude. */
export function pedidoDeFora(pedido) {
  const t = String(pedido || ''), projeto = t.match(LINHA.projeto)?.[1].trim(), teste = t.match(LINHA.teste)?.[1].trim();
  if (!LINHA.reserva.test(t) || !/^\/.{2,200}$/.test(projeto || '') || !/^.{4,300}$/.test(teste || '') || projeto.includes('..')) return null;
  const texto = Object.values(LINHA).reduce((x, r) => x.replace(r, ''), t).replace(DO_KIT, '').replace(/\n{3,}/g, '\n\n').trim();
  return texto.length >= 15 ? { projeto, teste, texto } : null;
}

const volta = erro => { const q = quandoVolta(erro); return q ? ` Ela volta: ${q}.` : ''; };
export const recadoDaTroca = (t, erro) => `A cota do Claude acabou.${volta(erro)} O agente "${t.titulo}" continua no GPT, que recebeu só o pedido e o código dele, nada seu. A mudança fica separada até o Claude conferir.`;
export const recadoSemTroca = (erro, ligada, marcado) => `A cota do Claude acabou.${volta(erro)} Este agente parou onde estava e nada se perdeu${!ligada ? '' : marcado ? '; tentei passá-lo ao GPT e não consegui' : '; ele não foi marcado para continuar no GPT'}. Quando ela voltar, peça para continuar.`;
/** Desligada, só diz o que houve; ligada, também pergunta. Trocar é sempre ele, escolhendo o modelo. */
export const recadoDaConversa = (erro, ligada) => !ligada ? `A cota do Claude acabou e eu parei.${volta(erro)} Me chame de novo quando ela voltar.` : `A cota do Claude acabou e eu parei.${volta(erro)} Não troco sozinha. Quer continuar esta conversa no GPT? Ele receberia a conversa inteira e o que sei de você. Se quiser, escolha um GPT no modelo desta conversa e mande de novo; se não, me chame quando a cota voltar.`;

/**
 * Põe o agente no GPT. Várias telas e o relógio chamam isto ao mesmo tempo: a vez é reservada no banco antes de começar, e só quem mudou a linha começa e avisa.
 * Devolve true se o agente está (ou já estava) com o GPT; false se não coube (desligada, não marcado, programa ausente).
 */
export async function trocar(env, t, erro, { ligada, recado }) {
  const p = ligada && env.fora && pedidoDeFora(t.pedido);
  if (!p) return false;
  const id = env.fora.preparar(p), dele = "WHERE conv_id = ? AND estado = 'rodando' AND run_id = ?"; // pedido igual: correção que chegou agora há pouco faz a próxima ronda ler de novo
  if (!(await env.DB.prepare('UPDATE hermes_trabalhos SET run_id = ? ' + dele + ' AND pedido = ?').bind(id, t.conv_id, t.run_id, t.pedido).run()).meta.changes) { env.fora.largar(id); return true; }
  if (!await env.fora.comecar(id, p)) return true; // ficou anotado que não começou: a próxima ronda fecha o agente com o motivo
  if (await env.DB.prepare('SELECT 1 AS n FROM hermes_trabalhos ' + dele).bind(t.conv_id, id).first()) await recado({ id: 'reserva:' + id, conv: t.pai, tipo: 'reserva', texto: recadoDaTroca(t, erro) });
  else env.fora.responder(`/v1/runs/${id}/stop`); // o dono parou o agente enquanto o GPT começava
  return true;
}
