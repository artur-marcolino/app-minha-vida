// Bancada do Controle: o servidor do app de verdade, numa pasta que some, ligado a um Hermes de verdade numa pasta só dele. Nunca toca em ~/.hermes.
// Quem usa: prova.mjs (ajustes), segredos.mjs (nada escapa) e quando-vale.mjs (quando cada chave passa a valer).
//   MV_BANCADA   pasta da bancada (padrão ~/Android/bancada-controle). Dentro, casa/ é o HERMES_HOME. Ligar: ferramentas/controle/ligar-bancada.sh
import { createHash } from 'node:crypto';
import { existsSync, mkdtempSync, readFileSync, realpathSync, rmSync, writeFileSync } from 'node:fs';
import { homedir, tmpdir } from 'node:os';
import { join, resolve } from 'node:path';
import { montar } from '../../servidor/index.mjs';
import { abrirMao } from '../../servidor/controle/mao.mjs';
import { chaveDaMao } from '../../servidor/controle/chave.mjs';

export const PASTA = resolve(process.env.MV_BANCADA || join(homedir(), 'Android', 'bancada-controle')), CASA = join(PASTA, 'casa');
if (CASA === join(homedir(), '.hermes') || !existsSync(join(CASA, 'config.yaml'))) throw new Error('bancada não preparada: ferramentas/controle/ligar-bancada.sh');
export const doEnv = (f, n) => readFileSync(f, 'utf8').match(new RegExp(`^${n}=(.*)$`, 'm'))?.[1] || '';
export const HERMES = 'http://127.0.0.1:' + doEnv(join(CASA, '.env'), 'API_SERVER_PORT'), CHAVE = doEnv(join(CASA, '.env'), 'API_SERVER_KEY'), MODELO = 'http://127.0.0.1:8791';
const ORIGEM = 'http://127.0.0.1';
/** O nome que o Hermes dá ao serviço desta pasta. Nunca é o do Hermes dele, que não tem sufixo. */
export const UNIDADE = 'hermes-gateway-' + createHash('sha256').update(realpathSync(CASA)).digest('hex').slice(0, 8);

/** Com o Hermes da bancada. casa: outra pasta só para leitura (segredos.mjs lê a de verdade, sem escrever). */
export async function ligar({ casa = CASA, ambiente, unidade = '', segredos = {}, porta = 0 } = {}) {
  const pasta = mkdtempSync(join(tmpdir(), 'bancada-')), amb = ambiente || join(pasta, 'ambiente.env'), soquete = join(pasta, 's.sock');
  if (!ambiente) writeFileSync(amb, 'TOKEN_ENC_KEY=base-da-bancada-do-controle\n', { mode: 0o600 });
  const texto = readFileSync(amb, 'utf8'), log = console.log;
  const mao = abrirMao({ soquete, casa, ambiente: amb, hermes: join(homedir(), '.local', 'bin', 'hermes'), unidade, chave: chaveDaMao(texto) });
  await new Promise(r => mao.servidor.once('listening', r));
  console.log = () => {}; const app = await montar({ dados: join(pasta, 'dados'), segredos: { DEV_LOGIN: '1', GOOGLE_CLIENT_ID: 'x', GOOGLE_CLIENT_SECRET: 'x', RAMI_UNA: '1', AGENT_TOKEN: 'token-da-bancada-do-controle', HERMES_KEY: CHAVE, TOKEN_ENC_KEY: doEnv(amb, 'TOKEN_ENC_KEY').replace(/^"|"$/g, ''), ...segredos, MV_HERMES_CASA: casa, MV_CONTROLE_SOQUETE: soquete, MV_COPIAS: join(homedir(), 'backups') } }); console.log = log;
  const chamar = async (m, c, corpo, cab) => { const r = await app.worker.fetch(new Request(ORIGEM + c, { method: m, redirect: 'manual', headers: { origin: ORIGEM, ...cab }, body: corpo === undefined ? undefined : JSON.stringify(corpo) }), app.env, app.ctx), texto = await r.text(); let j = null; try { j = JSON.parse(texto); } catch { /* não é JSON */ } return { status: r.status, j, texto, h: r.headers }; };
  // A bancada não tem a assinatura do Claude: só o nome do provedor é trocado, no caminho. O modelo e o raciocínio chegam ao Hermes como o app mandou.
  app.env.HERMES = { fetch(u, o = {}) { const x = new URL(u); if (x.pathname === '/v1/runs' && o.body) { const b = JSON.parse(o.body); if (b.provider) b.provider = 'custom'; o = { ...o, body: JSON.stringify(b) }; } return fetch(HERMES + x.pathname + x.search, o); } };
  if (porta) await new Promise(r => app.servidor.listen(porta, '127.0.0.1', r)); // é por aqui que o plugin, dentro do Hermes, pergunta
  const cookie = (await chamar('GET', '/auth/dev')).h.get('set-cookie').split(';')[0];
  return { app, db: app.env.DB.cru, pasta, cookie, api: (m, c, b) => chamar(m, '/api' + c, b, { cookie }), ctl: (m, c, b) => chamar(m, '/api/controle' + c, b, { cookie }), agente: (m, c, b) => chamar(m, '/api/agente' + c, b, { authorization: 'Bearer token-da-bancada-do-controle' }),
    async fechar() { mao.fechar(); await app.fechar(1000); rmSync(pasta, { recursive: true, force: true }); } };
}
export const dorme = ms => new Promise(r => setTimeout(r, ms));
export async function ate(f, prazo = 60e3) { const fim = Date.now() + prazo; for (;;) { const r = await f(); if (r) return r; if (Date.now() > fim) return null; await dorme(200); } }
export const modelo = async (caminho, corpo) => (await fetch(MODELO + caminho, corpo ? { method: 'POST', body: JSON.stringify(corpo) } : {})).json();
/** Manda uma mensagem pelo app e espera a resposta. passos: o que o modelo de mentira faz (ver modelo-falso.mjs). Devolve a execução e os pedidos que o modelo recebeu. */
export async function conversa(c, { conv, texto = 'oi', passos = [], esperar = true, modo } = {}) {
  await modelo('/zerar', {}); await modelo('/roteiro', { passos });
  conv ??= (await c.api('POST', '/hermes/conversas', { titulo: 'Bancada' })).j.id; if (modo) await c.api('PUT', `/hermes/conversas/${conv}/modo`, { modo, confirmarYolo: true });
  const r = await c.api('POST', `/hermes/conversas/${conv}/enviar`, { texto, modoDaConversa: true }); if (r.status !== 202) return { conv, erro: r.j?.error, status: r.status };
  const estado = async () => (await c.api('GET', '/hermes/execucoes/' + r.j.run_id)).j;
  if (!esperar) return { conv, run: r.j.run_id, estado };
  const fim = await ate(async () => { const s = await estado(); return ['completed', 'failed', 'cancelled', 'waiting_for_approval'].includes(s.status) && s; });
  return { conv, run: r.j.run_id, estado, fim, visto: await modelo('/visto?inteiro=1') };
}
/** O resultado da última ferramenta, como o modelo leu. */
export const resultado = visto => String((visto || []).flatMap(v => v.corpo.messages || []).findLast(m => m.role === 'tool')?.content ?? '');
/** Conta o que passou e o que falhou, com o motivo; sai com erro se algo falhou ou se nada foi conferido. */
export function placar(nome) {
  let ok = 0; const ruins = [];
  return { certo(o, q, detalhe = '') { if (o) ok++; else { ruins.push(q); console.log('FALHA', q, detalhe); } return o; }, fim() { console.log(`${nome}: ${ok} certos, ${ruins.length} falhas`); process.exitCode = ruins.length || !ok ? 1 : 0; } };
}
