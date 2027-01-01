// Minha Vida · o que um aviso diz: a mensagem da Rami em texto corrido e o pedido de aprovação aberto.
// Uma fonte só para as notificações do celular e do navegador (src/push.js) e para os programas de computador, que perguntam
// por GET /api/hermes/avisos enquanto estão abertos. Nada sai daqui sem passar por semSegredos.
import { semSegredos, semEstado } from './historico.js';

export const MAX_TEXTO = 600;
export const MAX_TITULO = 40;
export const PRAZO_SAIDA = 60_000; // terminou e o texto não veio: depois disto notifica sem ele

const cortar = (t, max) => {
  const l = [...t];
  if (l.length <= max) return t;
  const c = l.slice(0, max - 1).join(''), i = Math.max(c.lastIndexOf(' '), c.lastIndexOf('\n'));
  return (i > max * .6 ? c.slice(0, i) : c).replace(/[\s,;:([-]+$/, '') + '…';
};

/** Markdown e marcadores virados texto que se lê numa notificação. Os parágrafos ficam: o Android mostra tudo ao expandir. */
export function textoDoAviso(md, max = MAX_TEXTO) {
  const bruto = semEstado(md);
  const arquivos = (bruto.match(/\[\[arquivo:[^\]\n]*\]\]/g) || []).length;
  let t = bruto.replace(/\r\n?/g, '\n')
    .replace(/\[\[\s*(?:t[íi]tulo|assunto|destaque|arquivo)\s*:[^\]\n]*\]\]/gi, '')
    .replace(/^[ \t]*(?:```|~~~)[^\n]*$/gm, '')
    .replace(/!\[([^\]]*)\]\([^)]*\)/g, '$1').replace(/\[([^\]]+)\]\([^)\s]*(?:\s+"[^"]*")?\)/g, '$1')
    .replace(/^[ \t]*\|?[ \t]*:?-{2,}:?[ \t]*(?:\|[ \t]*:?-{2,}:?[ \t]*)*\|?[ \t]*$/gm, '')
    .replace(/^[ \t]*\|(.*)\|[ \t]*$/gm, (_, l) => l.split('|').map(x => x.trim()).filter(Boolean).join(' · '))
    .replace(/^[ \t]*(?:-{3,}|\*{3,}|_{3,})[ \t]*$/gm, '')
    .replace(/^[ \t]*#{1,6}[ \t]+/gm, '').replace(/^[ \t]*>[ \t]?/gm, '')
    .replace(/^([ \t]*)[-*+][ \t]+\[[ xX]\][ \t]+/gm, '$1• ').replace(/^([ \t]*)[-*+][ \t]+/gm, '$1• ')
    .replace(/`+([^`\n]+)`+/g, '$1').replace(/(\*\*|__|~~)(?=\S)([^\n]*?\S)\1/g, '$2').replace(/(^|[^\w*])[*_](?=\S)([^*_\n]*?\S)[*_](?![\w*])/gm, '$1$2')
    .replace(/[\u0000-\u0009\u000b-\u001f\u007f-\u009f\u200b\u202a-\u202e\u2066-\u2069]+/g, ' ')
    .replace(/[ \t]+$/gm, '').replace(/\n{2,}/g, '\n').trim();
  if (!t && arquivos) t = arquivos === 1 ? 'Mandei um arquivo.' : `Mandei ${arquivos} arquivos.`;
  return cortar(semSegredos(t), max);
}

export function tituloDoAviso(t) {
  return cortar(String(t ?? '').replace(/[\u0000-\u001f\u007f-\u009f\u202a-\u202e\u2066-\u2069]+/g, ' ').replace(/\s+/g, ' ').trim(), MAX_TITULO);
}

/** O que fica guardado do pedido aberto: a notificação tem de dizer o que será feito, sem mostrar segredo. */
export const dadosDoPedido = c => JSON.stringify({ motivo: cortar(String(c?.motivo || '').replace(/\s+/g, ' ').trim(), 160), comando: cortar(String(c?.comando || '').trim(), 500) });
export function pedidoDe(r) {
  let d = {};
  try { d = JSON.parse(r.pedido_dados) || {}; } catch { }
  return { id: r.pedido, run: r.run_id, quem: r.agente ? tituloDoAviso(r.agente) : '', motivo: d.motivo || '', comando: d.comando || '' };
}

/** Execuções que terminaram e viram aviso. As de um agente não: quem conta é a Rami, e só depois de conferido que saiu texto (rami.js). O crivo dela na oficina noturna
 *  também não: ele é avisado pelo que ela decide mostrar (hermes_recados), de dia. */
export const SQL_MENSAGENS = `
  SELECT run_id, conv_id, created, fim, saida, (texto LIKE '[[app]] O agente "%' OR texto LIKE '[[app]] O trabalho "%') AS noticia
  FROM hermes_runs
  WHERE status = 'completed'
    AND conv_id NOT IN (SELECT conv_id FROM hermes_trabalhos)
    AND COALESCE(texto, '') NOT LIKE '[[app]] Oficina noturna%'
    AND ((COALESCE(texto, '') NOT LIKE '[[app]] O agente "%' AND COALESCE(texto, '') NOT LIKE '[[app]] O trabalho "%')
      OR run_id IN (SELECT aviso_run FROM hermes_trabalhos WHERE aviso IS NOT 'escrevendo' AND aviso_run IS NOT NULL))
  UNION ALL
  SELECT 'rec_' || id, conv_id, em, em, texto, 1 FROM hermes_recados WHERE tipo = 'fim'`; // o pedido de aprovação tem aviso próprio
/** Os agentes que a oficina noturna abriu, trabalhando agora para ela (ver DA_OFICINA, em rami.js). */
export const AGENTES_DA_OFICINA = "SELECT p.agente FROM oficina_preparos p JOIN oficina_propostas o ON o.id = p.proposta JOIN hermes_trabalhos w ON w.conv_id = p.agente WHERE w.estado = 'rodando' AND o.aplicada IS NULL";
export const SQL_PEDIDOS = `
  SELECT r.run_id, r.pedido, r.pedido_dados, r.created, COALESCE(t.pai, r.conv_id) AS conv_id, t.titulo AS agente
  FROM hermes_runs r LEFT JOIN hermes_trabalhos t ON t.conv_id = r.conv_id
  WHERE r.pedido IS NOT NULL AND r.fim IS NULL AND r.modo <> 'yolo' AND COALESCE(r.texto, '') NOT LIKE '[[app]] Oficina noturna%'
    AND r.conv_id NOT IN (${AGENTES_DA_OFICINA})`; // o que o agente da oficina pede é negado pela própria oficina (crivo.mjs)

/** Para o programa de computador: o que chegou depois de `desde` e os pedidos abertos agora. */
export async function lerAvisos(env, desde = 0, agora = Date.now()) {
  const de = Math.max(Number(desde) || 0, agora - 3600e3);
  const [m, p, a] = await Promise.all([
    env.DB.prepare(`SELECT r.*, c.title FROM (${SQL_MENSAGENS}) r JOIN hermes_conv c ON c.id = r.conv_id WHERE r.fim > ?1 AND (r.saida IS NOT NULL OR r.fim < ?2) ORDER BY r.fim DESC LIMIT 20`).bind(de, agora - PRAZO_SAIDA).all(),
    env.DB.prepare(`SELECT r.*, c.title FROM (${SQL_PEDIDOS}) r JOIN hermes_conv c ON c.id = r.conv_id ORDER BY r.created LIMIT 10`).all(),
    env.DB.prepare('SELECT id, em, titulo, texto, abrir FROM avisos_app WHERE em > ? AND em <= ? AND ate > ? ORDER BY em LIMIT 20').bind(de, agora, agora).all(),
  ]);
  return {
    agora,
    mensagens: (m.results || []).reverse().map(r => ({ id: r.run_id, conversa: r.conv_id, titulo: tituloDoAviso(r.title), texto: textoDoAviso(r.saida), em: r.fim })),
    pedidos: (p.results || []).map(r => ({ ...pedidoDe(r), conversa: r.conv_id, titulo: tituloDoAviso(r.title) })),
    avisos: a.results || [], // do próprio app (src/avisos-app.js); o programa antigo ignora
  };
}
