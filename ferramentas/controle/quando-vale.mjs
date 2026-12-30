// Quando cada chave passa a valer, medido com um Hermes de verdade na bancada. Para cada chave há uma sonda: um jeito de ver, de fora, se o valor novo já manda.
// A sonda roda primeiro com o valor velho (e tem de dizer "não"), a chave muda pelo comando oficial, e a sonda roda de novo nesta ordem, até dizer "sim":
//   H  no meio de uma resposta que já estava em andamento      M  na mensagem seguinte da mesma conversa
//   C  só numa conversa nova                                   R  só depois de reiniciar o Hermes
//   node ferramentas/controle/quando-vale.mjs [chave ...]      escreve ~/Android/bancada-controle/quando-vale.json
import { execFile } from 'node:child_process';
import { cpSync, existsSync, mkdirSync, readFileSync, readdirSync, rmSync, writeFileSync } from 'node:fs';
import { join } from 'node:path';
import { fileURLToPath } from 'node:url';
import { promisify } from 'node:util';
import { CASA, CHAVE, HERMES, PASTA, UNIDADE, ate, dorme, ligar, modelo, resultado } from './bancada.mjs';

const roda = promisify(execFile), so = process.argv.slice(2), SAIDA = join(PASTA, 'quando-vale.json'), AREA = join(PASTA, 'area'); rmSync(AREA, { recursive: true, force: true }); mkdirSync(AREA, { recursive: true });
const hermes = (...a) => roda('hermes', a, { env: { ...process.env, HERMES_HOME: CASA } }).then(r => r.stdout, e => { throw new Error(a.slice(0, 3).join(' ') + ': ' + (e.stderr || e.message).slice(0, 200)); });
const por = async pares => { for (const [k, v] of pares) { if (k.startsWith('fer.')) await hermes('tools', v ? 'enable' : 'disable', k.slice(4), '--platform', 'api_server'); else await hermes('config', 'set', '--', k, typeof v === 'string' ? v : JSON.stringify(v)); } };
const api = async (p, b, m = b ? 'POST' : 'GET') => { const r = await fetch(HERMES + p, { method: m, headers: { authorization: 'Bearer ' + CHAVE, 'content-type': 'application/json' }, body: b && JSON.stringify(b) }); return r.json().catch(() => ({})); };
const sessao = async () => (await api('/api/sessions', {})).session.id, fim = s => ['completed', 'failed', 'cancelled', 'expired'].includes(s?.status);

/** Uma mensagem direto na API do Hermes (sem o app no meio: quem se mede é o Hermes). durante: roda com a resposta em andamento. */
async function mandar(sess, { passos = [], apoio, corpo = {}, espera = 0, prazo = 60e3 }, durante) {
  await modelo('/zerar', {}); const t0 = Date.now(); let mudou = 0;
  // no meio: uma ferramenta qualquer, depois uma pausa de 6 s em que a chave muda, e só então a sonda
  await modelo('/roteiro', { apoio, passos: durante ? [{ ferramenta: 'terminal', args: { command: 'true' } }, { demora: 6000, ...passos[0] }, ...passos.slice(1)] : passos });
  const { run_id } = await api('/v1/runs', { input: 'sonda', session_id: sess, ...corpo }); if (!run_id) return { visto: [], principais: [], status: 'nao aceito' };
  if (durante) { await ate(async () => (await modelo('/visto')).length >= 2, 20e3); await durante(); mudou = Date.now(); if (mudou - t0 > 7500) console.log('    (a mudança demorou, a medida do meio pode não valer)'); }
  let s, controles = []; await ate(async () => { s = await api('/v1/runs/' + run_id); return fim(s) || s.status === 'waiting_for_approval'; }, prazo);
  if (s.status === 'waiting_for_approval') { controles = s.pending_controls || []; const k = controles[0]; const e = await ate(async () => { const x = await api('/v1/runs/' + run_id); return x.status !== 'waiting_for_approval' && x; }, espera || 1); if (!e && k) await api(`/v1/runs/${run_id}/approval`, { request_id: k.prompt_id, execution_generation: k.execution_generation ?? s.execution_generation, choice: 'deny' }); else if (e) controles.sozinho = true; s = await ate(async () => { const x = await api('/v1/runs/' + run_id); return fim(x) && x; }, 20e3) || s; }
  else if (espera) await dorme(espera);
  if (!fim(s)) await api(`/v1/runs/${run_id}/stop`, {});
  const visto = await modelo('/visto?inteiro=1'), principais = visto.filter(v => v.corpo.tools?.length), apoios = visto.filter(v => !v.corpo.tools?.length);
  const r = { visto, principais, apoios, ultimo: principais.at(-1)?.corpo || {}, sistema: String(principais.at(-1)?.corpo.messages[0]?.content || ''), lido: resultado(visto), status: s?.status, saida: String(s?.output ?? ''), pediu: controles.length > 0, sozinho: !!controles.sozinho, durou: Date.now() - t0 };
  const ms = r.ultimo.messages || [], ini = ms.findLastIndex(m => m.role === 'user'); r.desta = ms.slice(ini + 1); // só o que esta resposta fez: o histórico da conversa traz as sondas de antes
  r.tem = f => (r.ultimo.tools || []).some(t => t.function.name === f); return r;
}
/** Uma tarefa agendada, rodada agora. Cada execução já é uma conversa nova. */
async function agendada({ passos, apoio, espera = 0 }) {
  await modelo('/zerar', {}); await modelo('/roteiro', { passos, apoio });
  const j = (await api('/api/jobs', { name: 'sonda', schedule: '0 0 1 1 *', prompt: 'sonda da bancada' })).job; await api(`/api/jobs/${j.id}/run`, {});
  await ate(async () => { const x = (await api('/api/jobs/' + j.id)).job; return x?.last_run_at; }, 90e3); await dorme(espera + 500);
  const visto = await modelo('/visto?inteiro=1'); await api('/api/jobs/' + j.id, undefined, 'DELETE'); const principais = visto.filter(v => v.corpo.tools?.length);
  return { visto, principais, ultimo: principais.at(-1)?.corpo || {}, lido: resultado(visto), sistema: String(principais.at(-1)?.corpo.messages[0]?.content || '') };
}

/* ---------- as sondas ---------- */
const F = (ferramenta, args) => ({ ferramenta, args }), T = command => F('terminal', { command }), ok = { texto: 'ok' }, NADA = [T('true'), ok], PERIGO = 'chmod -R 777 ' + AREA, SEGREDO = 'sk-proj-' + 'Zx81Qw'.repeat(8);
const S = [], s = (k, x) => S.push({ k, muda: [[k, x.v]], ...x });
writeFileSync(join(AREA, 'chave.txt'), 'api_key: ' + SEGREDO + '\n'); writeFileSync(join(AREA, 'ponto.png'), Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==', 'base64'));
mkdirSync(join(CASA, 'memories'), { recursive: true }); writeFileSync(join(CASA, 'memories', 'MEMORY.md'), 'marca-da-memoria-de-teste'); mkdirSync(join(CASA, 'skills', 'marca-da-skill'), { recursive: true }); writeFileSync(join(CASA, 'skills', 'marca-da-skill', 'SKILL.md'), '---\nname: marca-da-skill\ndescription: "Use when testing."\n---\n\ncorpo\n');
const pendentes = a => { try { return readdirSync(join(CASA, 'pending', a)).length; } catch { return 0; } }, unico = () => Math.random().toString(36).slice(2, 10), log = () => { try { return (readFileSync(join(CASA, 'logs', 'agent.log'), 'utf8').match(/ DEBUG /g) || []).length; } catch { return 0; } };
const contador = f => { let antes = 0; return { antes: () => { antes = f(); }, subiu: () => f() > antes }; };

s('model.default', { v: 'falso-2', passos: NADA, viu: r => r.ultimo.model === 'falso-2' });
s('agent.reasoning_effort', { v: 'high', passos: NADA, viu: r => r.ultimo.reasoning_effort === 'high' });
s('delegation.model', { v: 'falso-2', passos: [F('delegate_task', { tasks: [{ goal: 'diga ok' }] }), ok, ok, ok], espera: 4000, viu: r => r.principais.some(p => p.corpo.model === 'falso-2') });
s('auxiliary.title_generation.model', { v: 'falso-3', soNova: 'o título só nasce na primeira mensagem', passos: [ok], espera: 2500, viu: r => r.apoios.some(p => p.corpo.model === 'falso-3') });
s('auxiliary.vision.model', { v: 'falso-3', passos: [F('vision_analyze', { image_url: join(AREA, 'ponto.png'), question: 'o que é' }), ok], viu: r => r.apoios.some(p => p.corpo.model === 'falso-3') });
s('auxiliary.approval.model', { v: 'falso-3', passos: [T(PERIGO), ok], apoio: 'APPROVE', viu: r => r.apoios.some(p => p.corpo.model === 'falso-3') });
s('auxiliary.compression.model', { v: 'falso-3', base: [['compression.protect_last_n', 2], ['compression.protect_first_n', 1]], enche: 150000, passos: [ok], viu: r => r.apoios.some(p => p.corpo.model === 'falso-3') });
s('compression.enabled', { v: false, base: [['compression.protect_last_n', 2], ['compression.protect_first_n', 1]], enche: 150000, passos: [ok], viu: r => !r.apoios.some(p => /summar|compact/i.test(JSON.stringify(p.corpo.messages))) });
s('compression.threshold', { v: 0.9, base: [['compression.protect_last_n', 2], ['compression.protect_first_n', 1]], enche: 155000, passos: [ok], viu: r => !r.apoios.some(p => /summar|compact/i.test(JSON.stringify(p.corpo.messages))) });
// a pausa: a conversa fica parada (para) e a mensagem seguinte tem de pedir a nota ao motor
cpSync(fileURLToPath(new URL('../../servidor/fala-guardada', import.meta.url)), join(CASA, 'plugins', 'fala-guardada'), { recursive: true });
const PARADA = { enche: 60000, para: 5000, passos: [ok], apoio: 'nota da bancada '.repeat(20), viu: r => r.apoios.some(p => /guardada ao pé da letra/.test(JSON.stringify(p.corpo.messages))) };
s('compression.idle_compact_after_seconds', { v: 3, base: [['context.engine', 'fala-guardada']], ...PARADA });
s('context.engine', { v: 'fala-guardada', base: [['compression.idle_compact_after_seconds', 3]], ...PARADA });
s('approvals.mode', { v: 'manual', passos: [T(PERIGO), ok], apoio: 'APPROVE', viu: r => r.pediu });
s('command_allowlist', { v: [PERIGO], base: [['approvals.mode', 'manual']], passos: [T(PERIGO), ok], viu: r => !r.pediu && /exit_code": 0/.test(r.lido) });
s('approvals.deny', { v: ['*marca-proibida*'], passos: [T('echo marca-proibida'), ok], viu: r => /den(y|ied)|block/i.test(r.lido) });
s('approvals.timeout', { v: 4, base: [['approvals.mode', 'manual']], passos: [T(PERIGO), ok], espera: 9000, viu: r => r.sozinho });
s('approvals.cron_mode', { v: 'approve', cron: true, passos: [T(PERIGO), ok], viu: r => /exit_code": 0/.test(r.lido) });
s('cron.allow_agent_scheduling', { v: true, cron: true, passos: NADA, viu: r => /cronjob_manage/.test(JSON.stringify(r.ultimo.tools || []) + r.sistema) });
s('security.redact_secrets', { v: false, passos: [T('cat ' + join(AREA, 'chave.txt')), ok], viu: r => r.lido.includes(SEGREDO) });
s('security.website_blocklist', { muda: [['security.website_blocklist.domains', ['example.com']], ['security.website_blocklist.enabled', true]], passos: [F('vision_analyze', { image_url: 'https://example.com/a.png', question: 'o que é' }), ok], viu: r => /Blocked by website policy/i.test(r.lido), guarda: 31e3 });
s('fer.web', { v: false, passos: NADA, viu: r => r.principais.length > 0 && !r.tem('web_search') });
s('fer.terminal', { v: false, passos: NADA, viu: r => r.principais.length > 0 && !r.tem('terminal') });
s('web.backend', { v: 'searxng', passos: [F('web_search', { query: 'sonda' }), ok], viu: r => /searxng/i.test(r.lido) });
s('terminal.timeout', { v: 2, passos: [T('sleep 5; echo inteiro'), ok], viu: r => !/inteiro/.test(r.lido) && r.lido !== '' });
s('skills.write_approval', { v: true, conta: contador(() => pendentes('skills')), passos: () => [F('skill_manage', { operations: [{ name: 'sonda-' + unico(), action: 'create', content: '---\nname: sonda\ndescription: "Use when testing the bench."\n---\n\n# Sonda\n\nCorpo da skill de teste.\n' }] }), ok], viu: (r, x) => x.conta.subiu() });
s('skills.disabled', { v: ['marca-da-skill'], passos: NADA, viu: r => r.principais.length > 0 && !r.sistema.includes('marca-da-skill') });
s('memory.memory_enabled', { muda: [['memory.memory_enabled', false], ['memory.user_profile_enabled', false]], passos: NADA, viu: r => r.principais.length > 0 && !r.sistema.includes('marca-da-memoria') });
s('memory.write_approval', { v: true, conta: contador(() => pendentes('memory')), passos: () => [F('memory', { target: 'memory', operations: [{ action: 'add', content: 'sonda ' + unico() }] }), ok], viu: (r, x) => x.conta.subiu() });
s('memory.memory_char_limit', { v: 4400, passos: NADA, viu: r => /4,400 chars/.test(r.sistema) });
s('delegation.max_concurrent_children', { v: 1, passos: [F('delegate_task', { tasks: [{ goal: 'diga um' }, { goal: 'diga dois' }] }), ok, ok, ok, ok], espera: 2500, viu: r => /max_concurrent_children|too many|at most|limit/i.test(r.lido) && !r.principais.some(p => /diga dois/.test(JSON.stringify(p.corpo.messages.filter(m => m.role !== 'assistant')))) });
s('delegation.max_spawn_depth', { v: 2, passos: [F('delegate_task', { tasks: [{ goal: 'diga um' }] }), ok, ok, ok], espera: 3500, viu: r => r.principais.some(p => /diga um/.test(JSON.stringify(p.corpo.messages.filter(m => m.role === 'user' || m.role === 'system'))) && p.corpo.tools.some(t => t.function.name === 'delegate_task')) });
// só conta o ajudante sem dar sinal nenhum: esperar o modelo não conta. Por isso ele trava dentro de uma ferramenta
s('delegation.child_timeout_seconds', { v: 30, base: [['approvals.mode', 'off']], passos: [F('delegate_task', { tasks: [{ goal: 'demore-muito' }] }), { so: 'demore-muito', ...F('execute_code', { code: 'import time; time.sleep(50); print("tarde")' }) }, ok], conta: contador(() => { try { return (readFileSync(join(CASA, 'logs', 'agent.log'), 'utf8').match(/subagent[^\n]*(?:timed out|timeout)/gi) || []).length + readdirSync(join(CASA, 'logs')).filter(f => /subagent-timeout/.test(f)).length; } catch { return 0; } }), espera: 42000, prazo: 80e3, viu: (r, x) => x.conta.subiu() });
s('agent.max_turns', { v: 3, passos: [T('echo 1'), T('echo 2'), T('echo 3'), T('echo 4'), T('echo 5'), T('echo 6'), ok], viu: r => r.principais.length > 0 && r.desta.filter(m => m.role === 'tool').length < 6 });
s('agent.gateway_timeout', { v: 8, passos: [{ demora: 25000, texto: 'cheguei' }], prazo: 40e3, viu: r => !/cheguei/.test(r.saida) });
s('checkpoints.enabled', { v: true, conta: contador(() => { try { return readdirSync(join(CASA, 'checkpoints'), { recursive: true }).length; } catch { return 0; } }), passos: () => { const d = join(AREA, 'p' + unico()); mkdirSync(d); writeFileSync(join(d, 'a.txt'), 'antes'); return [F('read_file', { path: join(d, 'a.txt') }), F('write_file', { path: join(d, 'a.txt'), content: 'depois' }), ok]; }, viu: (r, x) => x.conta.subiu() });
s('tool_loop_guardrails.warnings_enabled', { v: false, passos: Array.from({ length: 6 }, () => F('read_file', { path: '/nao/existe/mesmo.txt' })).concat(ok), viu: r => r.principais.length > 3 && !/loop|repeated|same (?:tool|call|argument)|identical/i.test(JSON.stringify(r.desta.filter(m => m.role === 'tool'))) });
s('logging.level', { v: 'DEBUG', conta: contador(log), passos: NADA, espera: 500, viu: (r, x) => x.conta.subiu() });

/* ---------- a medida ---------- */
const c = await ligar({ porta: 8799, unidade: UNIDADE }), tabela = existsSync(SAIDA) ? JSON.parse(readFileSync(SAIDA, 'utf8')) : {};
const reiniciar = async () => { await c.ctl('POST', '/reinicio', { quando: 'agora', confirmado: true }); const f = await ate(async () => { const x = (await c.ctl('GET', '/reinicio')).j.reinicio; return ['voltou', 'falhou'].includes(x.fase) && x; }, 180e3); if (f?.fase !== 'voltou') throw new Error('a bancada não voltou'); };
const passosDe = x => (typeof x.passos === 'function' ? x.passos() : x.passos);
async function sondar(x, sess, durante) {
  if (x.cron) { x.conta?.antes(); const r = await agendada({ ...x, passos: passosDe(x) }); return { r, viu: x.viu(r, x) }; }
  if (x.enche && !durante) await mandar(sess, { passos: [T('true'), T('true'), { texto: 'cheio', tokens: x.enche }] }); // deixa a conversa cheia para o resumo ter motivo
  if (x.para && !durante) await dorme(x.para);
  x.conta?.antes(); const passos = passosDe(x), r = await mandar(sess, { ...x, passos: x.enche && durante ? [{ ...T('true'), tokens: x.enche }, T('true'), ok] : passos }, durante); return { r, viu: x.viu(r, x) };
}
async function medir(x) {
  const arquivo = join(CASA, 'config.yaml'), original = readFileSync(arquivo, 'utf8'), voltar = () => writeFileSync(arquivo, original); // volta o arquivo inteiro, igual
  if (x.base) await por(x.base);
  try {
    const velha = await sessao(), antes = await sondar(x, velha); if (antes.viu) return { vale: '?', porque: 'a sonda já dizia sim com o valor velho', lido: antes.r.lido.slice(0, 200) };
    if (x.cron) { await por(x.muda); if ((await sondar(x)).viu) return { vale: 'H', como: 'na próxima vez que uma agendada roda' }; await reiniciar(); return (await sondar(x)).viu ? { vale: 'R' } : { vale: '?', porque: 'nem depois de reiniciar' }; }
    if (!x.soNova) { const meio = await sessao(); await mandar(meio, { passos: [ok] }); const m = await sondar(x, meio, () => por(x.muda)); if (m.viu) return { vale: 'H' }; x.meio = m.r.status; if ((await sondar(x, velha)).viu) return { vale: 'M' };
      if (x.guarda) { await dorme(x.guarda); if ((await sondar(x, velha)).viu) return { vale: 'H', como: `em até ${Math.floor(x.guarda / 1000)} s: o Hermes guarda a lista esse tempo` }; } }
    else await por(x.muda);
    const n = await sondar(x, await sessao()); if (n.viu) return { vale: 'C', ...(x.soNova ? { como: x.soNova } : {}) };
    await reiniciar(); const d = await sondar(x, velha); if (d.viu) return { vale: 'R' }; if ((await sondar(x, await sessao())).viu) return { vale: 'R', como: 'e só em conversa nova' };
    x.reiniciou = true; return { vale: '?', porque: 'nenhum efeito visto, nem depois de reiniciar', lido: d.r.lido.slice(0, 300), status: d.r.status };
  } finally { await voltar(); }
}
let ruins = 0; const partida = join(PASTA, 'config-de-partida.yaml'); if (existsSync(partida)) writeFileSync(join(CASA, 'config.yaml'), readFileSync(partida)); else writeFileSync(partida, readFileSync(join(CASA, 'config.yaml'))); // medida interrompida não deixa valor de teste para trás
try {
  for (const x of S.filter(y => !so.length || so.includes(y.k))) {
    const t = Date.now(); let o; try { o = await medir(x); } catch (e) { o = { vale: '?', porque: 'a sonda falhou: ' + e.message }; }
    if (o.vale === 'R') await reiniciar(); // o valor velho também só volta reiniciando
    tabela[x.k] = { ...o, em: new Date().toISOString().slice(0, 10) }; writeFileSync(SAIDA, JSON.stringify(tabela, null, 1)); if (o.vale === '?') ruins++;
    console.log(x.k.padEnd(42), o.vale, `${Math.round((Date.now() - t) / 1000)} s`, o.como || o.porque || '', o.lido ? JSON.stringify(o.lido) : '');
  }
} finally { await c.fechar(); }
console.log(`medidas ${S.length} sondas, ${ruins} sem resposta`);
