// Controle · /api/controle/* (só com a sessão do dono; quem confere é api(), em worker.js) e /api/agente/controle/* (o token da Rami: lê os ajustes e pede).
// Contrato das respostas: docs/nativo/DADOS-CONTROLE.md
import { HttpError } from '../http.js';
import { corpo, hfetch } from '../hermes.js';
import { semSegredos } from '../historico.js';
import { AJUSTES, AREAS, VALE, emPalavras, igual } from './catalogo.js';
import * as N from './nucleo.js';
import { leitura } from './leituras.js';
import { acoes, desfazerAcao } from './acoes.js';
import { lerApp, pausa } from './estado.js';

const str = (v, n) => String(v ?? '').slice(0, n);
export const lerSaude = async env => { try { const r = await hfetch(env, '/health/detailed', {}, 5000); return r.ok ? await r.json() : null; } catch { return null; } };

/** Nenhuma resposta do Controle sai com um valor de senha deste servidor, venha de onde vier. A mão já faz o mesmo com as senhas do computador inteiro. */
function responder(env, obj, status = 200) {
  let t = JSON.stringify(obj);
  for (const [k, v] of Object.entries(env)) if (typeof v === 'string' && v.length >= 8 && /(KEY|TOKEN|SECRET|PASS|PRIVATE)/.test(k) && t.includes(v)) t = t.split(v).join('•••');
  return new Response(t, { status, headers: { 'content-type': 'application/json; charset=utf-8', 'cache-control': 'no-store', 'x-content-type-options': 'nosniff' } });
}

/** Um ajuste como a tela recebe. */
export function ficha(x, r, espera) {
  const v = r.valor(x), o = N.opcoesDoAjuste(x, r), e = espera?.[x.id], padrao = x.padrao, txt = y => (y == null ? null : x.origem === 'pref' ? o.find(p => p.v === y)?.nome || String(y) : emPalavras(x, y, r.cat));
  return { id: x.id, area: x.area, nome: x.nome, descr: x.descr, tipo: x.tipo, valor: v, texto: txt(v), padrao, padrao_texto: txt(padrao), no_padrao: v != null && igual(v, padrao), vale: x.vale, vale_texto: VALE[x.vale], risco: x.risco, tecnico: x.tecnico, origem: x.origem,
    ...(o ? { opcoes: o } : {}), ...(x.tipo === 'num' ? { min: x.min, max: x.max, passo: x.passo, unidade: x.unidade } : {}), ...(x.prontas ? { prontas: x.prontas } : {}), ...(x.nota ? { nota: x.nota } : {}), ...(x.fixo ? { fixo: x.fixo } : {}), ...(x.perigo ? { confirma: true } : {}),
    ...(e ? { espera: { de: e.de, de_texto: e.de_texto, em: e.em, vale: e.vale, vale_texto: e.vale_texto } } : {}) };
}
export async function fichas(env, r, area) {
  const espera = await N.esperando(env, r);
  return [...AJUSTES.values()].filter(x => !area || x.area === area).map(x => ficha(x, r, espera));
}
const historico = async (env, { antes = 0, quem = '', busca = '', limite = 60 } = {}) => {
  await N.marcarValeu(env);
  const { results } = await env.DB.prepare("SELECT * FROM controle_hist WHERE (?1 = 0 OR n < ?1) AND (?2 = '' OR quem = ?2) AND (?3 = '' OR lower(nome || ' ' || COALESCE(de_txt, '') || ' ' || COALESCE(para_txt, '') || ' ' || COALESCE(porque, '') || ' ' || COALESCE(ajuste, '')) LIKE '%' || ?3 || '%') ORDER BY n DESC LIMIT ?4").bind(antes, quem, busca.toLowerCase(), limite + 1).all();
  const l = results || [];
  return { mudancas: l.slice(0, limite).map(N.linha), mais: l.length > limite };
};

export async function controleRoute(req, env, url) {
  const m = req.method, p = url.pathname.replace('/api/controle', '') || '/', q = url.searchParams, json = (o, s) => responder(env, o, s);
  if (p === '/' && m === 'GET') {
    const r = await N.abrir(env, { atualizar: true });
    return json({ areas: AREAS.map(([id, nome]) => ({ id, nome })), ajustes: await fichas(env, r), hermes: r.erro ? { ok: false, codigo: r.erro.code, motivo: r.erro.message } : { ok: true }, pedidos: await N.pedidosAbertos(env), pausa: pausa(env), reinicio: await N.andarReinicio(env, () => lerSaude(env)), historico: (await historico(env, { limite: 6 })).mudancas });
  }
  let x = p.match(/^\/ajuste\/([A-Za-z0-9_.-]{1,120})$/);
  if (x && m === 'GET') { const a = await N.achar(env, x[1]), r = await N.abrir(env); return json({ ajuste: ficha(a, r, await N.esperando(env, r)) }); }
  if (x && m === 'PUT') {
    const b = await corpo(req, 64 * 1024);
    if (b.padrao !== true && !('valor' in b)) throw new HttpError(400, 'bad_request', 'Diga o valor novo, ou padrao: true.');
    const o = await N.mudar(env, x[1], b.valor, { quem: 'dono', confirmado: b.confirmado === true, padrao: b.padrao === true, porque: b.porque ? str(b.porque, 400) : undefined, ...('de' in b ? { de: b.de } : {}) });
    const a = await N.achar(env, x[1]), r = await N.abrir(env);
    return json({ mudou: o.mudou, n: o.n || null, ajuste: ficha(a, r, await N.esperando(env, r)) });
  }
  if (p === '/historico' && m === 'GET') return json(await historico(env, { antes: Number(q.get('antes')) || 0, quem: ['dono', 'rami', 'fora'].includes(q.get('quem')) ? q.get('quem') : '', busca: str(q.get('busca'), 80).trim(), limite: Math.min(200, Math.max(1, Number(q.get('limite')) || 60)) }));
  x = p.match(/^\/historico\/(\d{1,12})\/desfazer$/);
  if (x && m === 'POST') { const sim = (await corpo(req, 4096)).confirmado === true; return json(await desfazerAcao(env, Number(x[1]), sim) || await N.desfazer(env, Number(x[1]), { confirmado: sim })); }
  if (p === '/pedidos' && m === 'GET') return json({ pedidos: await N.pedidosAbertos(env, str(q.get('conversa'), 80)) });
  x = p.match(/^\/pedidos\/(aj_[a-f0-9]{16})$/);
  if (x && m === 'POST') return json(await N.responder(env, x[1], (await corpo(req, 4096)).resposta));
  if (p === '/pausa' && m === 'POST') { const b = await corpo(req, 4096); if (typeof b.ligar !== 'boolean') throw new HttpError(400, 'bad_request', 'Diga ligar: true ou false.'); return json(await N.pausar(env, b.ligar, { motivo: str(b.motivo, 200) })); }
  if (p === '/reinicio') {
    if (m === 'GET') return json({ reinicio: await N.andarReinicio(env, () => lerSaude(env)) });
    if (m === 'POST') { const b = await corpo(req, 4096); return json({ reinicio: await N.pedirReinicio(env, { quando: b.quando, confirmado: b.confirmado === true }, await lerSaude(env)) }, 202); }
    if (m === 'DELETE') return json({ reinicio: await N.desistirReinicio(env) });
  }
  if (p === '/testar' && m === 'POST') return json(await N.mao(env, 'POST', '/testar', { comando: str((await corpo(req, 16 * 1024)).comando, 2000) }));
  { const o = await acoes(req, env, p, q); if (o) return json(o); }
  if (m === 'GET') { const o = await leitura(env, p, q, { fichas, lerSaude }); if (o) return json(o); }
  throw new HttpError(404, 'not_found', 'Rota desconhecida.');
}

/** O lado da Rami. Aqui não existe rota que aplique, confirme, responda pedido, pause ou reinicie. */
export async function controleAgente(req, env, url) {
  const p = url.pathname.replace('/api/agente/controle', '');
  if (p === '/ajustes' && req.method === 'GET') {
    const r = await N.abrir(env), busca = str(url.searchParams.get('q'), 80).toLowerCase();
    return responder(env, { regra: (await lerApp(env))('controle.rami'), ajustes: (await fichas(env, r)).filter(a => !busca || `${a.id} ${a.nome} ${a.descr} ${a.tecnico}`.toLowerCase().includes(busca)).map(a => ({ id: a.id, nome: a.nome, valor: a.valor, texto: a.texto, padrao: a.padrao_texto, vale: a.vale_texto, risco: a.risco, ...(a.opcoes ? { aceita: a.opcoes.map(o => o.v) } : a.tipo === 'num' ? { aceita: `${a.min} a ${a.max}, de ${a.passo} em ${a.passo}` } : {}), ...(a.fixo ? { fixo: a.fixo } : {}) })) });
  }
  if (p === '/pedir' && req.method === 'POST') { const b = await corpo(req, 16 * 1024); return responder(env, await N.pedir(env, { ajuste: str(b.ajuste, 120), valor: b.valor, porque: semSegredos(str(b.porque, 400)), sessao: str(b.sessao, 80), previa: b.previa === true })); }
  x: { const r = p.match(/^\/pedidos\/(aj_[a-f0-9]{16})$/); if (!r || req.method !== 'GET') break x; const d = await env.DB.prepare('SELECT * FROM controle_pedidos WHERE id = ?').bind(r[1]).first(); if (d) return responder(env, { pedido: N.fichaDoPedido(d) }); }
  throw new HttpError(404, 'not_found', 'Rota desconhecida.');
}
