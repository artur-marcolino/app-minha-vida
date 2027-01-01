// Controle · o que o resto do servidor precisa saber antes de começar um trabalho: ajustes do app, pausa e reinício. Sem dependência de hermes.js.
import { AJUSTES, REGRAS } from './catalogo.js';
import { HttpError } from '../http.js';

/* ---------- ajustes guardados no banco do app ---------- */
export async function lerApp(env) {
  let o = {};
  try { o = JSON.parse((await env.DB.prepare("SELECT v FROM kv WHERE k = 'controle_app'").first())?.v || '{}') || {}; } catch { /* guardado estragado: vale o padrão */ }
  return id => (o[id] === undefined ? AJUSTES.get(id).padrao : o[id]);
}
export async function guardarApp(env, id, v) {
  const o = JSON.parse((await env.DB.prepare("SELECT v FROM kv WHERE k = 'controle_app'").first())?.v || '{}');
  o[id] = v;
  await guardarKv(env, 'controle_app', o);
}
export const lerKv = async (env, k) => { try { return JSON.parse((await env.DB.prepare('SELECT v FROM kv WHERE k = ?').bind(k).first())?.v || 'null'); } catch { return null; } };
export const guardarKv = (env, k, v) => env.DB.prepare('INSERT INTO kv (k, v, at) VALUES (?, ?, ?) ON CONFLICT(k) DO UPDATE SET v = excluded.v, at = excluded.at').bind(k, JSON.stringify(v), Date.now()).run();

export const limiteAgentes = async env => (await lerApp(env))('app.max_agentes');
export const reservaLigada = async env => (await lerApp(env))('app.reserva') === 'gpt';
export const limpezaLigada = async env => (await lerApp(env))('app.limpeza') === '7';
export const vozLeve = async env => (await lerApp(env))('app.voz_leve') === true;
export const modoDeNascenca = async env => (await lerApp(env))('conversa.modo');
/** O que o plugin de permissão faz valer dentro do Hermes: as regras prontas ligadas, os comandos que ele escreveu e como fica o ajuste. */
export async function regrasDoPlugin(env) {
  const app = await lerApp(env), l = app('regras.sempre'), prontas = REGRAS.map(r => r[0]);
  return { regras: prontas.filter(r => l.includes(r)), comandos: l.filter(x => !prontas.includes(x)), ajustes: app('controle.rami') };
}

/* ---------- pausa e reinício ----------
   A pausa é a do Hermes (o arquivo ESTOP): vale para as agendadas e os outros canais, e aqui para as conversas do app, venha ela do app ou do terminal.
   Segura o que é novo. Quem já trabalha termina, com a continuação dos ajudantes e a notícia do fim. */
export const pausa = env => { try { return env.hermesPausa?.() || null; } catch { return null; } };
export const reinicio = env => lerKv(env, 'controle_reinicio');
const REINICIANDO_ATE = 6 * 60e3; // depois disto, um reinício que se perdeu não segura mais nada
export const reiniciando = r => r?.fase === 'reiniciando' && Date.now() - r.comecou < REINICIANDO_ATE;
/** Antes de uma mensagem do dono virar resposta. */
export async function podeComecar(env) {
  if (reiniciando(await reinicio(env))) throw new HttpError(503, 'reiniciando', 'O Hermes está reiniciando. Leva perto de 1 minuto; a mensagem não saiu.');
  if (pausa(env)) throw new HttpError(409, 'pausado', 'Está tudo pausado. Solte a pausa em Controle, Saúde do sistema, e mande de novo.');
}
/** Por que um agente novo não começa agora, ou '' se pode. */
export async function seguraAgentes(env) {
  if (pausa(env)) return 'está tudo pausado';
  const r = await reinicio(env);
  return r?.fase === 'esperando' || reiniciando(r) ? 'o Hermes vai reiniciar' : '';
}
