// Prova das ações do Controle contra um Hermes de verdade, na bancada: o que o app faz aparece nos arquivos do Hermes, e a volta deixa como estava.
//   node ferramentas/controle/prova-acoes.mjs
import { existsSync, mkdirSync, readFileSync, readdirSync, writeFileSync } from 'node:fs';
import { join } from 'node:path';
import { CASA, ate, ligar, placar } from './bancada.mjs';

const p = placar('ações'), c = await ligar(), le = f => { try { return readFileSync(join(CASA, f), 'utf8'); } catch { return ''; } }, jobs = () => JSON.parse(le('cron/jobs.json') || '{"jobs":[]}').jobs, volta = async (n, o = {}) => (await c.ctl('POST', `/historico/${n}/desfazer`, o)).status === 200;
try {
  // agendada
  const a = await c.ctl('POST', '/agendadas', { nome: 'Prova', pedido: 'Diga oi.', dias: [1, 3], hora: '08:30' }), j = () => jobs().find(x => x.id === a.j.id);
  p.certo(a.status === 200 && j()?.schedule?.expr === '30 8 * * 1,3', 'agendada nasce no Hermes', JSON.stringify(a.j));
  await c.ctl('PATCH', '/agendadas/' + a.j.id, { dias: [0], hora: '23:00' }); p.certo(j()?.schedule?.expr === '0 23 * * 0', 'agendada muda de hora');
  const l = await c.ctl('POST', `/agendadas/${a.j.id}/ligar`, { ligar: false }); p.certo(j()?.enabled === false, 'pausa'); p.certo(await volta(l.j.n) && j()?.enabled === true, 'e volta');
  await c.ctl('POST', `/agendadas/${a.j.id}/rodar`, {}); const v = await ate(async () => { const r = (await c.ctl('GET', `/agendadas/${a.j.id}/vezes`)).j?.vezes; return r?.length && r; }, 100e3); p.certo(v?.[0]?.contou, 'roda na hora e conta o resultado', JSON.stringify(v)); if (v) console.log('  contou:', v[0].contou);
  const x = await c.ctl('DELETE', '/agendadas/' + a.j.id); p.certo(!j(), 'apaga'); p.certo(await volta(x.j.n) && jobs().some(y => y.name === 'Prova' && y.schedule.expr === '0 23 * * 0'), 'e a volta traz igual');
  for (const y of jobs().filter(y => y.name === 'Prova')) await c.ctl('DELETE', '/agendadas/' + y.id);
  // memória
  const m0 = le('memories/USER.md'), m = await c.ctl('POST', '/memoria', { onde: 'voce', acao: 'por', texto: 'Prova: viaja de ônibus.' }); p.certo(m.status === 200 && le('memories/USER.md').includes('Prova: viaja de ônibus.'), 'anotação entra no arquivo', JSON.stringify(m.j));
  const t = await c.ctl('POST', '/memoria', { onde: 'voce', acao: 'trocar', era: 'Prova: viaja de ônibus.', texto: 'Prova: viaja de trem.' }); p.certo(le('memories/USER.md').includes('de trem') && !le('memories/USER.md').includes('de ônibus'), 'corrige');
  p.certo(await volta(t.j.n) && le('memories/USER.md').includes('de ônibus'), 'a correção volta'); p.certo(await volta(m.j.n) && le('memories/USER.md').trim() === m0.trim(), 'e a anotação sai');
  p.certo((await c.ctl('POST', '/memoria', { onde: 'voce', acao: 'tirar', era: 'nunca existiu' })).status === 409, 'a que não existe é recusada');
  p.certo((await c.ctl('POST', '/memoria', { onde: 'voce', acao: 'por', texto: 'x'.repeat(1900) })).status === 409, 'cheia: recusa com o motivo');
  // pedido dela para lembrar
  mkdirSync(join(CASA, 'pending', 'memory'), { recursive: true }); const ped = (id, content) => writeFileSync(join(CASA, 'pending', 'memory', id + '.json'), JSON.stringify({ id, subsystem: 'memory', action: 'batch', summary: 's', origin: 'assistant_tool', created_at: Date.now() / 1000, payload: { action: 'batch', target: 'user', operations: [{ action: 'add', content }] } }));
  ped('aa00bb01', 'Prova: prefere café.'); ped('aa00bb02', 'Prova: não guardar.');
  p.certo((await c.ctl('POST', '/memoria/pedidos/memory/aa00bb01', { resposta: 'sim' })).status === 200 && le('memories/USER.md').includes('prefere café'), 'pode lembrar: entra'); await c.ctl('POST', '/memoria/pedidos/memory/aa00bb02', { resposta: 'nao' });
  p.certo(!le('memories/USER.md').includes('não guardar') && !existsSync(join(CASA, 'pending/memory/aa00bb02.json')) && !existsSync(join(CASA, 'pending/memory/aa00bb01.json')), 'não: some da fila sem entrar'); await c.ctl('POST', '/memoria', { onde: 'voce', acao: 'tirar', era: 'Prova: prefere café.' });
  // skill e jeito de ser
  const nome = 'marca-da-skill', f = 'skills/' + (readdirSync(join(CASA, 'skills'), { recursive: true }).find(y => String(y).endsWith(nome + '/SKILL.md'))), s0 = le(f), corpo = (await c.ctl('GET', '/skills/' + nome)).j.skill.texto;
  const s = await c.ctl('PUT', '/skills/' + nome, { texto: corpo + '\n- Linha da prova.', era: corpo }); p.certo(s.status === 200 && le(f).includes('Linha da prova') && le(f).startsWith('---\n'), 'skill muda e guarda o cabeçalho', JSON.stringify(s.j)); p.certo(await volta(s.j.n) && le(f).trim() === s0.trim(), 'e volta à versão anterior');
  p.certo((await c.ctl('PUT', '/skills/' + nome, { texto: 'x', era: 'outra coisa' })).status === 409, 'mudou no meio: não passa por cima');
  const o0 = le('SOUL.md'), o = await c.ctl('PUT', '/memoria/jeito', { texto: 'Fala em frases curtas.' }); p.certo(o.status === 200 && le('SOUL.md').includes('frases curtas'), 'jeito de ser muda', JSON.stringify(o.j)); p.certo(await volta(o.j.n) && le('SOUL.md').trim() === o0.trim(), 'e volta');
  // conexão
  const g = await c.ctl('POST', '/conexoes', { grupo: 'complementos', nome: 'google', ligar: false }), tem = async () => (await c.ctl('GET', '/conexoes')).j.conexoes.complementos.find(y => y.nome === 'google')?.ligado; p.certo(g.status === 200 && await tem() === false, 'complemento desliga', JSON.stringify(g.j)); p.certo(await volta(g.j.n) && await tem() === true, 'e liga de novo');
  p.certo((await c.ctl('PUT', '/conexoes/chave', { nome: 'API_SERVER_KEY', valor: 'nova-chave-qualquer' })).status === 400, 'a chave da porta do app não se troca por aqui');
  writeFileSync(join(CASA, '.env'), le('.env').trimEnd() + '\nPROVA_API_KEY=velha-12345678\n', { mode: 0o600 }); const k = await c.ctl('PUT', '/conexoes/chave', { nome: 'PROVA_API_KEY', valor: 'nova-abcdefgh-9876' });
  p.certo(k.status === 200 && le('.env').includes('nova-abcdefgh-9876') && !JSON.stringify(k.j).includes('nova-abcdefgh') && !JSON.stringify((await c.ctl('GET', '/historico')).j).includes('nova-abcdefgh'), 'chave nova entra e não volta em resposta nenhuma', JSON.stringify(k.j)); writeFileSync(join(CASA, '.env'), le('.env').split('\n').filter(y => !y.startsWith('PROVA_API_KEY')).join('\n'), { mode: 0o600 });
  p.certo((await c.ctl('POST', '/copia', {})).status === 409, 'a cópia não roda na bancada');
} finally { await c.fechar(); }
p.fim(); process.exit();
