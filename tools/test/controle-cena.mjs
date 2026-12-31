// Um Hermes e uma mão de mentira, na memória, para os testes do Controle. A mão de verdade tem o teste dela (controle-mao.test.mjs) e a prova na bancada.
import { montar } from './controle-servidor.mjs';
import { CHAVES_DOS_AJUSTES } from '../../src/controle/catalogo.js';

const PADRAO = { 'approvals.mode': 'smart', 'approvals.timeout': 300, 'approvals.deny': [], 'approvals.cron_mode': 'deny', 'delegation.max_concurrent_children': 10, 'delegation.max_spawn_depth': 1, 'delegation.child_timeout_seconds': 0, 'compression.enabled': true, 'compression.threshold': 0.5,
  'agent.gateway_timeout': 1800, 'agent.max_turns': 'unlimited', 'terminal.timeout': 180, 'terminal.backend': 'local', 'security.redact_secrets': true, 'logging.level': 'INFO', 'memory.memory_enabled': true, 'memory.memory_char_limit': 2200, 'curator.enabled': true, 'curator.interval_hours': 168, 'sessions.auto_prune': false, 'sessions.retention_days': 90,
  'tool_loop_guardrails.warnings_enabled': true, 'cron.catch_up_missed': true, 'browser.use_real_profile': false, 'command_allowlist': [], 'fallback_providers': [], 'model.default': 'claude-opus-5-6[1m]', 'web.cache_enabled': true, 'tool_output.max_lines': 2000 };
const TIPO = { 'web.cache_enabled': 'boolean', 'tool_output.max_lines': 'number' };

/** pasta e desde: outro servidor sobre os dados de um já fechado, com o Hermes numerando de onde parou. */
export async function cena(t, extra = {}, { pasta, desde = 0 } = {}) {
  const c = await montar(t, { pasta, segredos: { RAMI_UNA: '1', HERMES_KEY: 'chave-do-hermes-de-teste', ...extra } });
  const cfg = new Map(), fer = new Set(['web', 'terminal', 'file', 'memory']), pedidos = [], runs = new Map();
  let mudou = 1, n = desde;
  const h = { cfg, fer, pedidos, runs, falhar: null, pausa: null, saude: { status: 'ok', version: '1.0.8', active_agents: 0, readiness: { checks: {} } }, ligado: { pid: 1, desde: 1 }, reinicio: { fase: 'nenhum' }, lidas: 0,
    porFora(k, v) { if (v === undefined) cfg.delete(k); else cfg.set(k, v); mudou++; }, mexeu() { mudou++; } };
  Object.assign(c.env, {
    hermesMudou: () => mudou, hermesPausa: () => h.pausa, hermesLigado: () => h.ligado, copias: () => [], memoriaLivre: () => h.memoria ?? 9000, vezDoPesado: () => null,
    async mao(m, caminho, corpo) {
      const u = new URL('http://x' + caminho), rota = m + ' ' + u.pathname; pedidos.push({ rota, corpo });
      if (h.falhar) throw h.falhar;
      if (rota === 'GET /config') {
        h.lidas++;
        const chaves = [...new Set([...(u.searchParams.get('chaves') || '').split(','), ...(u.searchParams.get('esquema') ? Object.keys(PADRAO) : [])])].filter(Boolean);
        return structuredClone({ valores: Object.fromEntries(chaves.map(k => [k, { v: cfg.has(k) ? cfg.get(k) : PADRAO[k] ?? null, padrao: PADRAO[k] ?? null, gravado: cfg.has(k), ...(TIPO[k] ? { tipo: TIPO[k] } : {}) }])), foto: Object.fromEntries(cfg), ferramentas: [...fer] });
      }
      if (rota === 'POST /config') { const antes = Object.fromEntries(corpo.mudancas.map(([k]) => [k, { v: cfg.get(k) ?? null, gravado: cfg.has(k) }])); for (const [k, v] of corpo.mudancas) if (v === null) cfg.delete(k); else cfg.set(k, v); mudou++; return { antes }; }
      if (rota === 'POST /ferramenta') { if (corpo.ligar) fer.add(corpo.nome); else fer.delete(corpo.nome); mudou++; return {}; }
      if (rota === 'POST /pausa') { h.pausa = { em: Date.now(), motivo: corpo.motivo }; return { pausado: true }; }
      if (rota === 'POST /retomar') { h.pausa = null; return { pausado: false }; }
      if (rota === 'POST /reiniciar') { h.reinicio = { fase: 'reiniciando', agora: corpo.agora }; return h.reinicio; }
      if (rota === 'GET /reinicio') return h.reinicio;
      return h.mao?.(rota, u, corpo) ?? {};
    },
    HERMES: { async fetch(u, o = {}) {
      const url = new URL(u), p = url.pathname, b = o.body ? JSON.parse(o.body) : null;
      if (h.forado) throw new Error('fora do ar');
      if (p === '/health/detailed') return h.saude ? Response.json(h.saude) : new Response('{}', { status: 503 });
      if (p === '/api/sessions') return Response.json({ session: { id: 'api_teste_' + (++n) } }, { status: 201 });
      if (p === '/api/jobs' && o.method !== 'POST') return Response.json({ jobs: h.jobs || [] });
      if (p.startsWith('/api/jobs')) {
        const l = h.jobs ??= [], [, , , id, faz] = p.split('/'), regra = s => ({ kind: 'cron', expr: s });
        if (!id) { const { schedule, paused, ...r } = b, j = { ...r, id: 'job' + (++n), schedule: regra(schedule), enabled: !paused }; l.push(j); return Response.json({ job: j }); }
        const j = l.find(x => x.id === id); if (!j) return Response.json({ error: 'Job not found' }, { status: 404 });
        if (o.method === 'DELETE') { l.splice(l.indexOf(j), 1); return Response.json({ ok: true }); }
        if (o.method === 'PATCH') Object.assign(j, b, b.schedule ? { schedule: regra(b.schedule) } : {});
        if (faz === 'pause' || faz === 'resume') j.enabled = faz === 'resume'; if (faz === 'run') j.rodou = (j.rodou || 0) + 1;
        return Response.json({ job: j });
      }
      if (/\/messages$/.test(p)) return Response.json({ data: h.linhas?.[p.split('/')[3]] || [] });
      if (p === '/v1/runs' && h.semRun) return Response.json({ error: 'fora' }, { status: 503 });
      if (p === '/v1/runs') { // como o de verdade (api_server_run_idempotency.py): a mesma chave com o mesmo corpo é a mesma execução; com outro corpo, recusa
        const k = new Headers(o.headers).get('idempotency-key'), ja = k && (h.chaves ??= new Map()).get(k);
        if (ja && ja.corpo !== o.body) return Response.json({ error: { code: 'idempotency_key_conflict' } }, { status: 409 });
        const id = ja?.id || 'run_teste' + String(++n).padStart(4, '0');
        if (!ja) { if (k) h.chaves.set(k, { id, corpo: o.body }); runs.set(id, { run_id: id, session_id: b.session_id, status: 'running', execution_generation: 1, pending_controls: [], corpo: b, meio: [] }); }
        if (h.engolir > 0) { h.engolir--; throw new Error('a resposta se perdeu'); } // aceitou, e o aceite não voltou
        return Response.json({ run_id: id, status: runs.get(id).status === 'running' ? 'started' : runs.get(id).status });
      }
      const x = p.match(/^\/v1\/runs\/([^/]+)(?:\/([\w-]+))?$/), r = x && runs.get(x[1]);
      if (!r) return new Response('{}', { status: 404 });
      if (!x[2]) return Response.json(r);
      if (x[2] === 'events') return h.semEventos ? new Response('', { status: 404 }) : new Response((r.eventos || []).map(e => `data: ${JSON.stringify(e)}\n\n`).join(''));
      if (x[2] === 'steer') { if (r.status !== 'running') return Response.json({ error: { code: 'run_not_steerable' } }, { status: 409 }); r.meio.push(b.input); if (h.engolir > 0) { h.engolir--; throw new Error('a resposta se perdeu'); } }
      if (x[2] === 'stop') { h.aoParar?.(r); if (r.status !== 'completed') r.status = 'cancelled'; } if (x[2] === 'resolve-unknown') r.baixa = b;
      if (x[2] === 'approval') { h.aoResponder?.(b); r.pending_controls = []; r.status = 'running'; r.escolha = b.choice; }
      return Response.json({ ok: true });
    } },
  });
  const ctl = (m, p, b, cab) => c.api(m, '/controle' + p, b, cab), por = (id, valor, o = {}) => ctl('PUT', '/ajuste/' + id, { valor, ...o });
  const hist = async (q = '') => (await ctl('GET', '/historico' + q)).j.mudancas;
  const pedir = (ajuste, valor, o = {}) => c.agente('POST', '/controle/pedir', { ajuste, valor, porque: 'teste', ...o });
  const conversa = async (titulo = 'Uma') => (await c.api('POST', '/hermes/conversas', { titulo })).j.id;
  return { ...c, h, ctl, por, hist, pedir, conversa, valor: async id => (await ctl('GET', '/ajuste/' + id)).j.ajuste.valor };
}
export { CHAVES_DOS_AJUSTES, PADRAO };
