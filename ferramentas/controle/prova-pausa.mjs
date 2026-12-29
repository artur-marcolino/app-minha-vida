// Prova da pausa e do reinício com um Hermes de verdade, na bancada: o arquivo de pausa, as conversas do app, os agentes e o serviço voltando com outro processo.
// Confere também que o Hermes DELE ficou intocado: mesmo processo antes e depois, e sem pausa.
//   node ferramentas/controle/prova-pausa.mjs
import { execFileSync } from 'node:child_process';
import { existsSync, readFileSync } from 'node:fs';
import { homedir } from 'node:os';
import { join } from 'node:path';
import { CASA, UNIDADE, ate, conversa, dorme, ligar, modelo, placar } from './bancada.mjs';

const p = placar('pausa e reinício'), pid = pasta => { try { return JSON.parse(readFileSync(join(pasta, 'gateway.pid'), 'utf8')).pid; } catch { return null; } }, dele = join(homedir(), '.hermes');
const real = () => execFileSync('systemctl', ['--user', 'show', 'hermes-gateway', '-p', 'MainPID', '-p', 'NRestarts'], { encoding: 'utf8' }) + existsSync(join(dele, 'ESTOP')), antes = real();
if (CASA === dele || UNIDADE === 'hermes-gateway') throw new Error('isto não é a bancada');
const c = await ligar({ porta: 8799, unidade: UNIDADE }), fase = async () => (await c.ctl('GET', '/reinicio')).j.reinicio;
try {
  await c.ctl('POST', '/pausa', { ligar: true }); p.certo(existsSync(join(CASA, 'ESTOP')), 'a pausa é a do Hermes');
  let r = await conversa(c, {}); p.certo(r.erro?.code === 'pausado', 'conversa do app fica segura', JSON.stringify(r));
  // sem a trava do nosso servidor, o Hermes responderia mesmo pausado: é por isso que ela existe
  const guarda = c.app.env.hermesPausa; c.app.env.hermesPausa = () => null; r = await conversa(c, {}); console.log('nota: pausado, o Hermes sozinho', r.fim?.status === 'completed' ? 'responde assim mesmo às conversas do app' : 'também segura', r.fim?.status || r.status); c.app.env.hermesPausa = guarda;
  await c.ctl('POST', '/pausa', { ligar: false }); p.certo(!existsSync(join(CASA, 'ESTOP')), 'soltou'); r = await conversa(c, {}); p.certo(r.fim?.status === 'completed', 'solto, responde');
  // quando todos terminarem: uma resposta de 12 s em andamento segura o reinício e chega inteira
  let velho = pid(CASA); r = await conversa(c, { passos: [{ demora: 12000 }, { texto: 'cheguei inteira' }], esperar: false }); await dorme(1500);
  const q = (await c.ctl('POST', '/reinicio', { quando: 'livre' })).j.reinicio; p.certo(q.fase === 'esperando' && !q.faltam.livre, 'espera quem está respondendo', JSON.stringify(q));
  await dorme(3000); p.certo((await fase()).fase === 'esperando' && pid(CASA) === velho, 'continua esperando'); const f = await ate(async () => { const s = await r.estado(); return s.status === 'completed' && s; }); p.certo(f?.saida === 'cheguei inteira', 'a resposta chegou inteira', JSON.stringify(f));
  let t0 = Date.now(), vistas = new Set(), fim = await ate(async () => { const x = await fase(); vistas.add(x.fase); return ['voltou', 'falhou'].includes(x.fase) && x; }, 180e3);
  p.certo(fim?.fase === 'voltou' && pid(CASA) !== velho && vistas.has('reiniciando'), 'reiniciou sozinho e voltou com outro processo', JSON.stringify([fim, [...vistas]])); console.log(`nota: reinício calmo voltou em ${fim?.seg} s (${Math.round((Date.now() - t0) / 1000)} s vistos daqui)`);
  r = await conversa(c, {}); p.certo(r.fim?.status === 'completed', 'depois de voltar, responde');
  // agora: corta, com confirmação
  velho = pid(CASA); r = await conversa(c, { passos: [{ demora: 90000 }, { texto: 'nunca' }], esperar: false }); await dorme(1500);
  const n = await c.ctl('POST', '/reinicio', { quando: 'agora' }); p.certo(n.j.error?.code === 'confirme' && pid(CASA) === velho, 'agora pede confirmação', JSON.stringify(n.j));
  await c.ctl('POST', '/reinicio', { quando: 'agora', confirmado: true }); fim = await ate(async () => { const x = await fase(); return ['voltou', 'falhou'].includes(x.fase) && x; }, 180e3);
  p.certo(fim?.fase === 'voltou' && pid(CASA) !== velho, 'agora: voltou com outro processo', JSON.stringify(fim)); console.log(`nota: reinício imediato voltou em ${fim?.seg} s`);
  await modelo('/zerar', {}); r = await conversa(c, {}); p.certo(r.fim?.status === 'completed', 'e responde de novo', JSON.stringify(r.fim)); p.certo((await c.ctl('GET', '/historico')).j.mudancas.filter(h => h.tipo === 'reinicio').length === 2, 'os dois estão no histórico');
} finally { await c.fechar(); }
p.certo(real() === antes, 'o Hermes dele: mesmo processo, sem reinício e sem pausa'); p.fim();
