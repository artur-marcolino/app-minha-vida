// O lado do Hermes que o Controle usa, inventado e só na memória, para o servidor de demonstração (ferramentas/servidor-teste.mjs): no Windows do GitHub não há Hermes,
// e o Controle precisa ler, gravar e desfazer do mesmo jeito. As rotas são as de servidor/controle/mao.mjs; quem prova contra o Hermes de verdade é a bancada (prova*.mjs).
// Tudo aqui é inventado: nenhum texto, nome ou valor é de alguém.
import { AJUSTES } from '../../src/controle/catalogo.js';
import { HttpError } from '../../src/http.js';

const HORA = 3600e3, DIA = 24 * HORA;
const FALTAM = { 'model.default': 'claude-opus-5-6[1m]', 'approvals.mode': 'smart', 'approvals.cron_mode': 'deny', 'curator.enabled': true, 'agent.max_turns': 'unlimited', 'fallback_providers': [], 'terminal.backend': 'local', 'sessions.auto_prune': false, 'sessions.retention_days': 90, 'command_allowlist': [], 'approvals.deny': [],
  'web.cache_enabled': true, 'tool_output.max_lines': 2000, 'display.compact': false, 'agent.max_retries': 3, 'browser.inactivity_timeout': 120 };

/** Liga em env o lado do Hermes que falta e devolve quem responde a saúde e as agendadas: (url, opções) => Response, ou null se a rota não é dele. */
export function ligarInventado(env) {
  const padrao = { ...FALTAM }, t0 = Date.now();
  for (const x of AJUSTES.values()) if (x.origem !== 'app' && x.origem !== 'pref' && x.origem !== 'ferramenta' && !x.fixo && !(x.chaves[0] in padrao)) try { for (const [k, v] of x.gravar(x.padrao, { modelos: [] })) if (v !== null) padrao[k] ??= v; } catch { /* sem padrão: fica vazio */ }
  const cfg = new Map(), fer = new Set([...AJUSTES.values()].filter(x => x.origem === 'ferramenta' && x.padrao).map(x => x.ferramenta)); let mudou = 1, pausa = null, reinicio = { fase: 'nenhum' }, n = 0, copia = { fase: 'nenhuma' };
  const mem = { voce: ['Gosta de receber primeiro a conclusão.', 'Está montando um aquário pequeno.'], trabalho: ['A cópia diária roda às 4h.', 'As planilhas ficam na pasta Documentos.'] };
  const skills = new Map([['receitas', ['Quando ele pedir uma receita.', 'Pergunte quantas pessoas vão comer.\n\n## Como responder\nIngredientes primeiro, passos numerados depois.', 'sua', 6]], ['plantas', ['Quando ele perguntar de rega ou de vaso.', 'Diga a luz, a água e o vaso, nessa ordem.', 'sua', 2]], ['pdf', ['Quando for ler, juntar ou preencher PDF.', 'Leia antes de mudar.', 'fabrica', 3]]].map(([k, [d, t, de, v]]) => [k, { d, t, de, v, fixa: false, mudou: t0 - 3 * DIA }]));
  const conexoes = { contas: [{ nome: 'claude', estado: 'configurado' }], chaves: [{ nome: 'EXA_API_KEY', estado: 'faltando' }], programas: [{ nome: 'exemplo-de-programa', ligado: true }], complementos: [{ nome: 'minha-vida-permissao', ligado: true }], canais: [] };
  const jobs = [{ id: 'job1', name: 'Regar as plantas', prompt: 'Lembre de regar as plantas da sala.', schedule: { kind: 'cron', expr: '0 9 * * 6' }, enabled: true, next_run_at: new Date(t0 + 2 * DIA).toISOString(), last_run_at: new Date(t0 - 5 * DIA).toISOString(), last_status: 'ok' }];
  const jeito = { t: 'Fala em frases curtas. Diz o que fez e o que falta.' }, letras = l => l.join('\n§\n').length, recusa = (s, c, m) => new HttpError(s, c, m);
  const faz = {
    'GET /config': (q) => { const ks = [...new Set([...(q.get('chaves') || '').split(','), ...(q.get('esquema') ? Object.keys(padrao) : [])])].filter(Boolean), tipo = v => ({ boolean: 'boolean', number: 'number' })[typeof v];
      return { valores: Object.fromEntries(ks.map(k => [k, { v: cfg.has(k) ? cfg.get(k) : padrao[k] ?? null, padrao: padrao[k] ?? null, gravado: cfg.has(k), ...(tipo(padrao[k]) ? { tipo: tipo(padrao[k]) } : {}) }])), foto: Object.fromEntries(cfg), ferramentas: [...fer] }; },
    'POST /config': (_, b) => { const antes = Object.fromEntries(b.mudancas.map(([k]) => [k, { v: cfg.get(k) ?? null, gravado: cfg.has(k) }])); for (const [k, v] of b.mudancas) if (v === null) cfg.delete(k); else cfg.set(k, v); mudou++; return { antes }; },
    'POST /ferramenta': (_, b) => { if (b.ligar) fer.add(b.nome); else fer.delete(b.nome); mudou++; return {}; },
    'POST /pausa': (_, b) => { pausa = { em: Date.now(), motivo: b?.motivo || '' }; return { pausado: true }; }, 'POST /retomar': () => { pausa = null; return { pausado: false }; },
    'POST /reiniciar': () => (reinicio = { fase: 'reiniciando', em: Date.now() }), 'GET /reinicio': () => (reinicio.fase === 'reiniciando' && Date.now() - reinicio.em > 8e3 ? (reinicio = { ...reinicio, fase: 'voltou', fim: Date.now() }) : reinicio), // as fases são as de servidor/controle/mao.mjs
    'GET /uso': () => ({ dias: 7, grupos: { web: 12, terminal: 30, file: 21, memory: 2 }, ferramentas: {}, modelos: [{ modelo: 'claude-opus-5-6', conversas: 5, tokens: 700000 }, { modelo: 'claude-sonnet-5-6', conversas: 9, tokens: 240000 }], conversas: 14, bytes: 52e6 }),
    'GET /skills': () => ({ skills: [...skills].map(([nome, s]) => ({ nome, descricao: s.d, grupo: null, ligada: !(cfg.get('skills.disabled') || []).includes(nome), de: s.de, vezes: s.v, uso: new Date(t0 - DIA).toISOString(), fixa: s.fixa, mudou: s.mudou })) }),
    'GET /skill': q => { const s = skills.get(q.get('nome')); if (!s) throw recusa(404, 'not_found', 'Essa skill não existe mais.'); return { nome: q.get('nome'), texto: s.t, arquivos: [], mudou: s.mudou }; },
    'POST /skill': (_, b) => { const s = skills.get(b.nome); s.t = b.texto; s.mudou = Date.now(); return {}; }, 'POST /fixar': (_, b) => { skills.get(b.nome).fixa = b.fixar; return { fixa: b.fixar }; }, 'POST /jeito': (_, b) => { jeito.t = b.texto; return {}; },
    'GET /memoria': () => ({ ...Object.fromEntries(Object.entries(mem).map(([k, l]) => [k, { itens: l, letras: letras(l), limite: k === 'voce' ? 1375 : 2200, mudou: t0 - DIA }])), textos: [{ titulo: 'Jeito de ser', texto: jeito.t, mudou: t0 - DIA }], pedidos: [] }),
    'POST /memoria': (_, b) => { const l = mem[b.onde], i = l.indexOf(b.era); if (b.acao !== 'por' && i < 0) throw recusa(409, 'hermes_recusou', 'Essa anotação já mudou. Abra de novo.'); if (b.acao === 'por') l.push(b.texto); else if (b.acao === 'tirar') l.splice(i, 1); else l[i] = b.texto; return { itens: l }; },
    'GET /conexoes': () => conexoes, 'POST /conexao': (_, b) => { const x = [...conexoes.programas, ...conexoes.complementos].find(y => y.nome === b.nome); x.ligado = b.ligar; return {}; }, 'POST /chave': (_, b) => { conexoes.chaves.find(x => x.nome === b.nome).estado = 'configurado'; return {}; },
    'GET /relogios': () => ({ relogios: [{ nome: 'minha-vida-backup', proximo: t0 + 15 * HORA, ultimo: t0 - 9 * HORA }] }), 'GET /vezes': () => ({ vezes: [{ em: t0 - 5 * DIA, contou: 'lembrete enviado', texto: 'Lembrete enviado.' }] }),
    'GET /versao': () => ({ versao: '1.0.8', nova: null }), 'GET /diagnostico': () => ({ ok: true, texto: '◆ Configuration\n  ✓ config.yaml' }), 'GET /seguranca': () => ({ em: Date.now(), resultado: { total_components_scanned: 10, finding_count: 0, findings: [] } }),
    'GET /registros': () => ({ linhas: ['2026-01-02 10:00:00,000 INFO gateway: exemplo de registro'], bytes: 2048 }), 'POST /copiar': () => (copia = { fase: 'pronta', em: Date.now() }), 'GET /copia': () => copia, 'POST /pedido': () => ({}),
    'POST /testar': (_, b) => ({ comando: b.comando, resultado: { verdict: /rm |mkfs/.test(b.comando) ? 'ask-approval' : 'allow', rule: null, detail: '' } }),
  };
  Object.assign(env, { hermesMudou: () => mudou, hermesPausa: () => pausa, hermesLigado: () => ({ pid: 1, desde: t0 - 3 * DIA }), copias: () => [{ em: t0 - 7 * HORA, tamanho: 252706816 }],
    async mao(m, caminho, corpo) { const u = new URL('http://x' + caminho), f = faz[m + ' ' + u.pathname]; if (!f) throw recusa(404, 'not_found', 'Rota desconhecida.'); return structuredClone(f(u.searchParams, corpo)); } });
  // só a saúde e as agendadas: o resto do Hermes de mentira continua em hermes-falso.mjs
  const json = (o, s = 200) => Response.json(o, { status: s }), regra = s => ({ kind: 'cron', expr: s });
  return (u, o = {}) => {
    const p = new URL(u).pathname, m = o.method || 'GET', b = o.body && p.startsWith('/api/jobs') ? JSON.parse(o.body) : null;
    if (p === '/health/detailed') return json({ status: 'ok', version: '1.0.8', active_agents: 0, readiness: { checks: { config: { status: 'ok' }, disk: { status: 'ok', free_bytes: 5e11, used_percent: 20 } } } });
    if (!p.startsWith('/api/jobs')) return null;
    const [, , , id, oque] = p.split('/'); if (!id) { if (m === 'GET') return json({ jobs }); const { schedule, paused, ...r } = b, j = { ...r, id: 'novo' + (++n), schedule: regra(schedule), enabled: !paused }; jobs.push(j); return json({ job: j }); }
    const i = jobs.findIndex(x => x.id === id), j = jobs[i]; if (!j) return json({ error: 'Job not found' }, 404);
    if (m === 'DELETE') { jobs.splice(i, 1); return json({ ok: true }); } if (m === 'PATCH') Object.assign(j, b, b.schedule ? { schedule: regra(b.schedule) } : {}); if (oque === 'pause' || oque === 'resume') j.enabled = oque === 'resume';
    return json({ job: j });
  };
}
