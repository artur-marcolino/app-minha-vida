// Raciocínio "Muito alto" para um agente só. Decisão do dono em 30/12/2026: Alto sempre; Muito alto só em tarefa específica, com motivo e o OK dele. Vale também em YOLO.
// Quem abre ou corrige o agente (a Rami, outro programa com o token dela) só cria o pedido. Ele vira o cartão que o Controle já mostra (tabela controle_pedidos), e só a sessão do dono o responde
// (responder, em src/controle/nucleo.js). Aberto: o agente espera na fila. Sim: trabalha no Muito alto até o fim. Não: começa no Alto. O estado mora só no pedido: não há outro lugar para mexer.
import { HttpError } from './http.js';

const AJUSTE = 'agente.raciocinio:', DE_NOVO = 10 * 60e3;
const tem = (dono, estado) => `EXISTS (SELECT 1 FROM controle_pedidos q WHERE q.ajuste = '${AJUSTE}' || ${dono}.conv_id AND q.estado = '${estado}')`;
/** Para a fila: este agente não espera resposta dele. */
export const SEM_PEDIDO = `NOT ${tem('hermes_trabalhos', 'aberto')}`;
/** Para a largada: o que ele respondeu. */
export const RESPOSTA = `${tem('hermes_trabalhos', 'sim')} AS muito_alto, ${tem('hermes_trabalhos', 'nao')} AS so_alto`;
export const ehDeAgente = p => String(p.ajuste).startsWith(AJUSTE);
export const nomeDoPedido = p => { let t = ''; try { t = JSON.parse(p.para).titulo; } catch { } return `Raciocínio do agente "${t || 'sem título'}"`; };
export const SEM_PRAZO = `ajuste NOT LIKE '${AJUSTE}%'`; // este pedido não vence: o agente está esperando por ele

/** O --raciocinio: '' (não disse) ou muito-alto, com motivo. */
export function lerRaciocinio(b) {
  if (b.raciocinio == null || b.raciocinio === '') return '';
  if (b.raciocinio !== 'muito-alto') throw new HttpError(400, 'bad_request', 'O raciocínio de um agente só pode ser muito-alto. Sem dizer nada, é o de sempre.');
  const porque = String(b.porque ?? '').replace(/\s+/g, ' ').trim().slice(0, 400); if (porque.length < 5) throw new HttpError(400, 'bad_request', 'Muito alto pede um motivo: --porque "por que esta tarefa precisa". É o que o dono lê antes de decidir.');
  return porque;
}
export const situacao = async (env, id) => await env.DB.prepare('SELECT * FROM controle_pedidos WHERE ajuste = ? ORDER BY em DESC, rowid DESC LIMIT 1').bind(AJUSTE + id).first();
export const esperaDele = async (env, id) => (await situacao(env, id))?.estado === 'aberto';
/** Cria o pedido, antes de o agente entrar na fila. Devolve { id } se é novo, ou { ja: 'sim' | 'aberto' | 'nao' }. */
export async function pedir(env, { id, pai, titulo, porque }) {
  const antes = await situacao(env, id); if (antes?.estado === 'sim' || antes?.estado === 'aberto') return { ja: antes.estado }; if (antes?.estado === 'nao' && Date.now() - antes.respondido < DE_NOVO) return { ja: 'nao' };
  const aj = 'aj_' + crypto.randomUUID().replace(/-/g, '').slice(0, 16);
  await env.DB.prepare("INSERT INTO controle_pedidos (id, em, sessao, conv, ajuste, de, para, de_txt, para_txt, porque, estado) VALUES (?1, ?2, ?3, ?3, ?4, 'null', ?5, 'Alto', 'Muito alto', ?6, 'aberto')").bind(aj, Date.now(), pai, AJUSTE + id, JSON.stringify({ titulo }), porque).run();
  return { id: aj };
}
/** O agente parou, ou o pedido não chegou a valer: o cartão sai da tela. */
export const largar = (env, id) => env.DB.prepare("UPDATE controle_pedidos SET estado = 'vencido', respondido = ? WHERE ajuste = ? AND estado = 'aberto'").bind(Date.now(), AJUSTE + id).run();
export const recadoDoPedido = (aj, { pai, titulo, porque }) => ({ id: aj, conv: pai, tipo: 'fim', texto: `Quero que o agente "${titulo}" pense no Muito alto e preciso do seu OK. Motivo: ${porque.replace(/\.$/, '')}. Ele não começa enquanto você não responde; se você recusar, ele começa no Alto. Você responde em Controle.` });
export const DIZ = { novo: 'Pedi a ele o Muito alto, com o motivo. O agente espera a resposta, que ele dá em Controle; se recusar, começa no Alto. Conte isso a ele, não peça de novo nem tente por outro caminho.', sim: 'Ele já liberou o Muito alto para este agente.', aberto: 'O pedido do Muito alto já está com ele, em Controle, e o agente espera.', nao: 'Ele já disse não ao Muito alto neste agente. Ele segue no Alto.' };
