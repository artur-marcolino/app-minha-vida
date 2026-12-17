// Estela · orquestração: o que cada IA está fazendo (a Constelação do app).
//
// Duas fontes, nenhuma inventada:
//  1. As execuções do chat do app (D1 hermes_runs): é a Estela trabalhando numa conversa.
//  2. O computador (hub/orquestra.py, a cada minuto) manda o que roda lá fora do chat:
//     sessões "hermes -z" (Claude Opus, GPT) e conversas do Antigravity (Gemini, agy).
// Uma sessão do computador que começou durante uma execução do chat vira etapa daquele trabalho
// (a Estela delegou); as outras aparecem como trabalhos próprios.
//
//   POST /api/agente/orquestra   (token do agente) o computador manda as sessões
//   GET  /api/hermes/orquestra   (sessão do dono)  { atualizado, agentes, trabalhos, linha }
import { HttpError } from './http.js';

const AGENTES = ['opus', 'astra', 'gemini'];
const EQUIPE = {
  estela: { nome: 'Estela', papel: 'Coordena' },
  opus: { nome: 'Opus 5.5', papel: 'Planeja e revisa', plano: 'claude' },
  astra: { nome: 'Astra', papel: 'Decide', plano: 'gpt' },
  gemini: { nome: 'Gemini 4 Neon', papel: 'Constrói', plano: 'gemini' },
};
const PAPEIS = new Set(['revisar', 'planejar', 'construir', 'consultar']);
const ETAPA = { revisar: 'Revisar', planejar: 'Planejar', construir: 'Construir', consultar: 'Consultar' };
const VERBO = { revisar: 'Revisando', planejar: 'Planejando', construir: 'Construindo', consultar: 'Consultando' };
const JANELA = 48 * 3600e3;
const HUB_VELHO = 10 * 60e3; // sem notícia do computador há 10 min: nada dele conta como "agora"
const MAX_SESSOES = 80;
const MAX_TRABALHOS = 40;
const TERMINAIS = new Set(['completed', 'failed', 'cancelled', 'canceled', 'interrupted', 'expired', 'error']);

const str = (v, max) => String(v ?? '').replace(/[\u0000-\u001f]/g, ' ').trim().slice(0, max);
const ms = v => {
  const n = typeof v === 'number' ? v : Date.parse(v);
  return Number.isFinite(n) && n > 1e12 && n < 4e12 ? Math.round(n) : null;
};

/* ---------- o que o computador manda ---------- */
export function validarOrquestra(o) {
  if (!o || typeof o !== 'object' || !Array.isArray(o.sessoes)) throw new HttpError(400, 'bad_request', 'Formato inválido.');
  const sessoes = [];
  for (const s of o.sessoes.slice(0, MAX_SESSOES)) {
    if (!s || typeof s !== 'object') continue;
    const id = str(s.id, 80).replace(/[^A-Za-z0-9_.:-]/g, '');
    const agente = AGENTES.includes(s.agente) ? s.agente : null;
    const inicio = ms(s.inicio);
    if (!id || !agente || !inicio) continue;
    const fim = s.fim == null ? null : ms(s.fim);
    sessoes.push({
      id, agente, inicio,
      fim: fim && fim >= inicio ? fim : null,
      ativo: s.ativo === true,
      papel: PAPEIS.has(s.papel) ? s.papel : 'consultar',
      titulo: str(s.titulo, 80),
      projeto: str(s.projeto, 60),
      modelo: str(s.modelo, 60),
      passos: Number.isFinite(Number(s.passos)) ? Math.max(0, Math.min(9999, Math.floor(Number(s.passos)))) : undefined,
    });
  }
  return { coletado: ms(o.coletado) || Date.now(), sessoes };
}

export async function receberOrquestra(req, env) {
  if (Number(req.headers.get('content-length')) > 64 * 1024) throw new HttpError(413, 'too_large', 'Grande demais.');
  const body = await req.text();
  if (body.length > 64 * 1024) throw new HttpError(413, 'too_large', 'Grande demais.');
  let o; try { o = JSON.parse(body); } catch { throw new HttpError(400, 'bad_request', 'JSON inválido.'); }
  const dados = validarOrquestra(o);
  await env.DB.prepare("INSERT INTO kv (k, v, at) VALUES ('hermes_orq', ?, ?) ON CONFLICT(k) DO UPDATE SET v = excluded.v, at = excluded.at")
    .bind(JSON.stringify(dados), Date.now()).run();
  return { ok: true, sessoes: dados.sessoes.length };
}

/* ---------- montagem (função pura, testada) ----------
   hub: { coletado, sessoes, recebido } | null
   runs: [{ run_id, conv_id, created, fim, status, texto }]  (últimas 48 h)
   titulos: { conv_id: título } */
export function montarOrquestra({ hub, runs = [], titulos = {}, agora = Date.now() }) {
  const hubVivo = !!(hub && hub.recebido && agora - hub.recebido < HUB_VELHO);
  const sessoes = (hub && Array.isArray(hub.sessoes) ? hub.sessoes : []).map(s => {
    const ativo = hubVivo && s.ativo && !s.fim;
    // sessão que o computador não fechou mas já não está ativa: termina na última notícia
    const fim = s.fim || (ativo ? null : Math.max(s.inicio, Math.min(agora, (hub && hub.coletado) || agora)));
    return { ...s, ativo, fim };
  }).filter(s => agora - s.inicio < JANELA);

  const execs = runs.filter(r => r && r.run_id && agora - r.created < JANELA).map(r => {
    const st = String(r.status || '').toLowerCase();
    const terminou = !!r.fim || TERMINAIS.has(st);
    const estado = terminou ? 'concluido' : st === 'queued' ? 'fila' : st === 'waiting_for_approval' ? 'precisa' : 'andamento';
    return { ...r, st, estado, fimEf: r.fim || (terminou ? r.created : null) };
  });

  // cada sessão do computador pertence à execução do chat em que começou (a mais recente que a cobre)
  const dono = new Map();
  for (const s of sessoes) {
    let melhor = null;
    for (const e of execs) {
      if (e.estado === 'fila') continue;
      const fimE = e.fimEf || agora;
      if (s.inicio >= e.created - 5000 && s.inicio <= fimE + 5000 && (!melhor || e.created > melhor.created)) melhor = e;
    }
    if (melhor) dono.set(s.id, melhor.run_id);
  }

  const trabalhos = [];
  for (const e of execs) {
    const minhas = sessoes.filter(s => dono.get(s.id) === e.run_id).sort((a, b) => a.inicio - b.inicio);
    const etapas = minhas.map(s => ({
      nome: ETAPA[s.papel] || 'Consultar',
      agente: s.agente,
      estado: s.ativo ? 'agora' : 'feito',
      inicio: s.inicio,
      ...(s.fim ? { fim: s.fim } : {}),
    }));
    const delegando = minhas.some(s => s.ativo);
    if (e.estado === 'precisa') etapas.push({ nome: 'Sua aprovação', agente: 'Você', estado: 'agora' });
    etapas.push({
      nome: 'Responder', agente: 'estela',
      estado: e.estado === 'concluido' ? 'feito' : e.estado === 'andamento' && !delegando ? 'agora' : 'futuro',
      ...(e.estado === 'concluido' && e.fimEf ? { fim: e.fimEf } : {}),
    });
    // a Estela já respondeu, mas o que ela delegou (ex.: o Gemini construindo em segundo plano) continua
    const estado = e.estado === 'concluido' && delegando ? 'andamento' : e.estado;
    const t = {
      id: e.run_id,
      titulo: titulos[e.conv_id] || 'Conversa',
      agente: 'estela',
      estado,
      inicio: e.created,
      conversa_id: e.conv_id,
      run_id: e.run_id,
    };
    if (e.fimEf && estado === 'concluido') t.fim = e.fimEf;
    if (etapas.length > 1) t.etapas = etapas;
    if (e.estado === 'concluido' && /failed|error/.test(e.st)) t.detalhe = 'Terminou com erro';
    else if (e.estado === 'concluido' && /cancel|interrupt|expired/.test(e.st)) t.detalhe = 'Interrompido';
    else if (estado === 'andamento' && delegando) {
      const s = minhas.find(x => x.ativo);
      t.detalhe = `${VERBO[s.papel] || 'Trabalhando'} com ${EQUIPE[s.agente].nome}`;
    }
    trabalhos.push(t);
  }
  for (const s of sessoes) {
    if (dono.has(s.id)) continue;
    const t = {
      id: 'h_' + s.id,
      titulo: s.titulo || ETAPA[s.papel] || 'Trabalho',
      agente: s.agente,
      estado: s.ativo ? 'andamento' : 'concluido',
      inicio: s.inicio,
    };
    if (s.fim) t.fim = s.fim;
    const det = [s.projeto, s.passos ? `${s.passos} passos` : ''].filter(Boolean).join(' · ');
    if (det) t.detalhe = det;
    trabalhos.push(t);
  }
  const ordem = { precisa: 0, andamento: 1, fila: 2, concluido: 3 };
  trabalhos.sort((a, b) => (ordem[a.estado] - ordem[b.estado]) || ((b.fim || b.inicio) - (a.fim || a.inicio)));
  trabalhos.splice(MAX_TRABALHOS);

  const agentes = ['estela', ...AGENTES].map(id => {
    const base = { id, nome: EQUIPE[id].nome, papel: EQUIPE[id].papel, ...(EQUIPE[id].plano ? { plano: EQUIPE[id].plano } : {}) };
    if (id === 'estela') {
      const precisa = execs.some(e => e.estado === 'precisa');
      const trab = execs.some(e => e.estado === 'andamento');
      return { ...base, estado: precisa ? 'precisa' : trab ? 'trabalhando' : 'livre', rotulo: precisa ? 'Precisa de você' : trab ? 'Coordenando' : 'Livre' };
    }
    const ativa = sessoes.filter(s => s.agente === id && s.ativo).sort((a, b) => b.inicio - a.inicio)[0];
    return { ...base, estado: ativa ? 'trabalhando' : 'livre', rotulo: ativa ? (VERBO[ativa.papel] || 'Trabalhando') : 'Livre' };
  });

  const linha = [];
  for (const e of execs) {
    if (e.estado === 'fila') continue;
    linha.push({ agente: 'estela', inicio: e.created, fim: e.fimEf || agora, rotulo: str(titulos[e.conv_id] || 'Conversa', 40) });
  }
  for (const s of sessoes) linha.push({ agente: s.agente, inicio: s.inicio, fim: s.fim || agora, rotulo: ETAPA[s.papel] || 'Trabalho' });

  const atualizado = Math.max(hub && hub.recebido ? hub.recebido : 0, ...execs.map(e => e.fimEf || e.created), 0) || agora;
  return { atualizado, agentes, trabalhos, linha, computador: hubVivo ? 'online' : hub ? 'sem-noticia' : 'sem-dados' };
}

export async function lerOrquestra(env, agora = Date.now()) {
  const row = await env.DB.prepare("SELECT v, at FROM kv WHERE k = 'hermes_orq'").first().catch(() => null);
  let hub = null;
  if (row && row.v) { try { hub = { ...JSON.parse(row.v), recebido: row.at }; } catch { hub = null; } }
  const { results } = await env.DB.prepare(
    'SELECT r.run_id, r.conv_id, r.created, r.fim, r.status, c.title FROM hermes_runs r JOIN hermes_conv c ON c.id = r.conv_id WHERE r.created > ? ORDER BY r.created DESC LIMIT 60',
  ).bind(agora - JANELA).all();
  const runs = results || [];
  const titulos = {};
  for (const r of runs) if (r.title) titulos[r.conv_id] = r.title;
  return montarOrquestra({ hub, runs, titulos, agora });
}
