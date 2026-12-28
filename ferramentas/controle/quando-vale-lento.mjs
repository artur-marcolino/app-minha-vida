// As três chaves que só agem sozinhas, no relógio do Hermes: a faxina de conversas e a de skills (de hora em hora) e a agendada perdida (de minuto em minuto).
// Muda as chaves com o Hermes da bancada já ligado, NÃO reinicia e espera. Leva até 65 minutos; o resultado entra em quando-vale.json.
//   node ferramentas/controle/quando-vale-lento.mjs
import { execFileSync } from 'node:child_process';
import { readFileSync, writeFileSync } from 'node:fs';
import { join } from 'node:path';
import { DatabaseSync } from 'node:sqlite';
import { CASA, CHAVE, HERMES, PASTA, dorme } from './bancada.mjs';

const SAIDA = join(PASTA, 'quando-vale.json'), arquivo = join(CASA, 'config.yaml'), original = readFileSync(arquivo, 'utf8'), hermes = (...a) => execFileSync('hermes', a, { env: { ...process.env, HERMES_HOME: CASA }, encoding: 'utf8', stdio: ['ignore', 'pipe', 'ignore'] });
const api = async (p, b, m = b ? 'POST' : 'GET') => (await fetch(HERMES + p, { method: m, headers: { authorization: 'Bearer ' + CHAVE, 'content-type': 'application/json' }, body: b && JSON.stringify(b) })).json().catch(() => ({}));
const pid = () => JSON.parse(readFileSync(join(CASA, 'gateway.pid'), 'utf8')).pid, dono = pid(), t0 = Date.now(), min = () => Math.round((Date.now() - t0) / 60e3);
const guarda = (k, o) => { const t = JSON.parse(readFileSync(SAIDA, 'utf8')); t[k] = { ...o, em: new Date().toISOString().slice(0, 10) }; writeFileSync(SAIDA, JSON.stringify(t, null, 1)); console.log(k, JSON.stringify(o)); };
try {
  /* agendada perdida: com a chave ligada ela roda ao voltar; desligada, pula */
  const perdida = async nome => {
    const j = (await api('/api/jobs', { name: nome, schedule: '0 * * * *', prompt: 'sonda da bancada' })).job, f = join(CASA, 'cron', 'jobs.json'), o = JSON.parse(readFileSync(f, 'utf8')), l = o.jobs || o, x = l.find(y => y.id === j.id);
    x.next_run_at = new Date(Math.floor(Date.now() / 3600e3) * 3600e3 - 5 * 3600e3).toISOString(); // hora cheia: fora da regra o Hermes descarta
    writeFileSync(f, JSON.stringify(o)); let y; for (let i = 0; i < 30; i++) { await dorme(5000); y = (await api('/api/jobs/' + j.id)).job; if (y?.last_run_at || Date.parse(y?.next_run_at) > Date.now()) { await dorme(4000); y = (await api('/api/jobs/' + j.id)).job; break; } }
    await api('/api/jobs/' + j.id, undefined, 'DELETE'); return !!y?.last_run_at;
  };
  hermes('config', 'set', 'cron.catch_up_missed', 'true'); const ligada = await perdida('ligada'); hermes('config', 'set', 'cron.catch_up_missed', 'false'); const desligada = await perdida('desligada');
  guarda('cron.catch_up_missed', ligada && !desligada ? { vale: 'H', como: 'na próxima agendada perdida' } : { vale: '?', porque: `ligada rodou: ${ligada}; desligada rodou: ${desligada}` });

  if (process.argv[2] !== 'perdida') { // com "perdida", mede só a de cima, em 3 minutos
  /* faxinas: uma conversa encerrada há 200 dias e uma faxina de skills vencida há 10 dias */
  const db = new DatabaseSync(join(CASA, 'state.db'), { timeout: 5000 }), velho = Date.now() / 1000 - 200 * 86400, id = db.prepare('SELECT id FROM sessions WHERE message_count > 0 ORDER BY started_at LIMIT 1').get().id, estado = join(CASA, 'skills', '.curator_state');
  db.prepare("UPDATE sessions SET started_at = ?1, ended_at = ?1, last_activity_at = ?1, end_reason = 'user_exit' WHERE id = ?2").run(velho, id); db.prepare('UPDATE messages SET timestamp = ? WHERE session_id = ?').run(velho, id);
  const existe = () => !!db.prepare('SELECT 1 AS x FROM sessions WHERE id = ?').get(id), corrida = () => { try { return JSON.parse(readFileSync(estado, 'utf8')).last_run_at; } catch { return null; } };
  const plantada = new Date(Date.now() - 10 * 864e5).toISOString(); let o = {}; try { o = JSON.parse(readFileSync(estado, 'utf8')); } catch { /* ainda não rodou */ } writeFileSync(estado, JSON.stringify({ ...o, last_run_at: plantada }));
  hermes('config', 'set', 'curator.interval_hours', '720'); // com 30 dias ela não venceria; com 7, sim
  await dorme(2000); hermes('config', 'set', 'curator.interval_hours', '168'); hermes('config', 'set', 'sessions.retention_days', '90'); hermes('config', 'set', 'sessions.auto_prune', 'true');
  let c = false, s = false; while (min() < 68 && !(c && s)) { await dorme(15e3); if (!c && !existe()) { c = true; guarda('sessions.auto_prune', { vale: 'H', como: `na faxina de hora em hora (aqui, ${min()} min depois), sem reiniciar` }); } if (!s && corrida() !== plantada) { s = true; guarda('curator.interval_hours', { vale: 'H', como: `na ronda de hora em hora (aqui, ${min()} min depois)` }); } }
  if (!c) guarda('sessions.auto_prune', { vale: '?', porque: `não apagou em ${min()} min` }); if (!s) guarda('curator.interval_hours', { vale: '?', porque: `não rodou em ${min()} min` });
  }
  console.log('mesmo processo do começo ao fim:', pid() === dono);
} finally { writeFileSync(arquivo, original); }
