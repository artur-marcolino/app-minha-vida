// Limpeza das conversas de agentes: DIAS depois do fim, a conversa sai do Hermes. O app continua com título, pedido e resultado.
// Só sai o que passa por TODAS as travas de porqueFica. Na dúvida, fica. Quem apaga é a rota do Hermes, que leva junto os ajudantes; aqui não se escreve no banco dele nem no do painel.
// Só conversa de agente sai: arquivo, código, skill e lição ficam. Desliga-se pelo ajuste app.limpeza, em "nunca".
//   node servidor/limpeza.mjs [--em 2027-01-04T10:00]     ensaio: diz quem sairia e por que os outros ficam. Só lê.
import { DatabaseSync } from 'node:sqlite';
import { appendFileSync, realpathSync } from 'node:fs';
import { homedir } from 'node:os';
import { join } from 'node:path';
import { pathToFileURL } from 'node:url';
import { alguemFala, hfetch } from '../src/hermes.js';
import { semSegredos } from '../src/historico.js';
import { guardarKv, lerKv, limpezaLigada, seguraAgentes } from '../src/controle/estado.js';

export const DIAS = 7, COMECA = Date.parse('2027-01-04T10:00:00-03:00'), POR_RODADA = 4, INTERVALO = 10 * 60e3, RESPIRO = 15e3, CERTEZA = 5 * 60e3; // a medição de economia da semana fecha na segunda, às 9h
const DIA = 864e5, HORA = 36e5, PAINEL_VELHO = 3 * HORA, CENTAVO = .001, DE_NOVO = 6 * HORA;
// respiro: apagar uma conversa grande segura a gravação do Hermes por 2 a 8 segundos (medido numa cópia); entre uma e outra, as respostas em andamento passam
const MEDICAO = 'ordem'; // o conserto que está sendo medido (consertos.json do painel): enquanto o veredito é "medindo", nada sai
const local = t => new Intl.DateTimeFormat('sv-SE', { timeZone: 'America/Sao_Paulo', dateStyle: 'short', timeStyle: 'medium' }).format(t).replace(' ', 'T'); // como o painel escreve as horas
const igual = (a, b, folga = 0) => Math.abs((a || 0) - (b || 0)) <= folga;

const AGENTES = `SELECT t.conv_id AS id, t.titulo, t.resultado, t.estado, t.fim, t.aviso, t.retomar, t.pai, t.limpando, c.updated,
  (SELECT COUNT(*) FROM hermes_runs r WHERE r.conv_id = t.conv_id AND r.fim IS NULL) AS abertas, (SELECT MAX(MAX(r.created, COALESCE(r.fim, 0))) FROM hermes_runs r WHERE r.conv_id = t.conv_id) AS corrida,
  EXISTS (SELECT 1 FROM hermes_trabalhos x WHERE x.pai = t.conv_id) OR EXISTS (SELECT 1 FROM kv WHERE k = 'oficina_conversa' AND instr(v, t.conv_id)) AS dele,
  EXISTS (SELECT 1 FROM oficina_preparos p LEFT JOIN oficina_propostas o ON o.id = p.proposta WHERE p.agente = t.conv_id AND NOT (COALESCE(p.encerrado <= ?1, 0) OR (COALESCE(o.aplicada <= ?1, 0) AND (o.medido IS NOT NULL OR o.desfeita IS NOT NULL)))) AS oficina
  FROM hermes_trabalhos t JOIN hermes_conv c ON c.id = t.conv_id WHERE t.limpo IS NULL AND (?2 = '' OR t.conv_id = ?2) ORDER BY t.fim`;
const ARVORE = `WITH RECURSIVE f(id) AS (SELECT ?1 UNION SELECT s.id FROM sessions s JOIN f ON s.parent_session_id = f.id OR json_extract(CASE WHEN json_valid(s.model_config) THEN s.model_config END, '$._delegate_from') = f.id)
  SELECT s.*, json_extract(CASE WHEN json_valid(s.model_config) THEN s.model_config END, '$._delegate_from') AS de, (SELECT MAX(timestamp) FROM messages m WHERE m.session_id = s.id) AS falou FROM sessions s JOIN f ON f.id = s.id`;
const CONTAS = [['entrada', 'input_tokens'], ['saida', 'output_tokens'], ['cache_lido', 'cache_read_tokens'], ['cache_escrito', 'cache_write_tokens'], ['chamadas_ia', 'api_call_count'], ['chamadas', 'tool_call_count']];

/** Os três bancos, só para leitura: o do app, o do Hermes e o do painel. */
function bancos({ app, hermes, painel }) {
  const abertos = [], abre = p => { const d = new DatabaseSync(p, { readOnly: true }); abertos.push(d); d.exec('PRAGMA busy_timeout = 5000'); return d; };
  const q = d => { const g = new Map(); return (sql, ...a) => { if (!g.has(sql)) g.set(sql, d.prepare(sql)); return g.get(sql).all(...a); }; };
  try { return { app: q(typeof app === 'string' ? abre(app) : app), hermes: q(abre(hermes)), painel: q(abre(painel)), fechar: () => abertos.forEach(d => d.close()) }; } catch (e) { abertos.forEach(d => d.close()); throw e; }
}

/** O que vale para todos: o painel está vivo, sabe guardar o que sai do Hermes, e a medição de economia fechou. '' = pode. */
function porqueNinguem(b, agora) {
  const velho = q => !q || Date.parse(q + '-03:00') < agora - PAINEL_VELHO, fontes = new Map(b.painel('SELECT id, lida_em, erro FROM saude_da_fonte').map(f => [f.id, f]));
  for (const f of ['aplicativo', 'hermes', 'tokens', 'git_do_app']) if (velho(fontes.get(f)?.lida_em) || fontes.get(f).erro) return `o painel está sem ler "${f}" há mais de 3 horas, ou leu com erro`;
  // sem esta marca, o painel refaz a tela das modificações só com o que o Hermes ainda tem, e os números do agente apagado sumiriam
  if (velho(b.painel("SELECT MAX(quando) AS q FROM amostra WHERE nome = 'agentes_fora_do_hermes'")[0]?.q)) return 'o painel instalado ainda não sabe guardar os números de um agente que saiu do Hermes';
  const v = b.painel("SELECT veredito FROM conserto_medido WHERE conserto_id = ? AND lado = 'depois'", MEDICAO)[0]?.veredito;
  return !v || v === 'medindo' ? 'a medição de economia ainda não fechou' : '';
}

/** O painel guardou os números deste agente e dos ajudantes dele? '' = guardou tudo, igual ao que o Hermes tem. */
function faltaNoPainel(b, a, arvore) {
  const p = b.painel('SELECT estado, terminou FROM agente WHERE id = ?', a.id)[0]; if (!p || p.estado !== a.estado || p.terminou !== local(a.fim)) return 'o painel não tem este agente como ele terminou';
  for (const s of arvore) {
    const x = b.painel('SELECT * FROM sessao WHERE id = ?', s.id)[0], custo = s.estimated_cost_usd || 0; if (!x) return 'o painel não tem os números desta conversa';
    if (CONTAS.some(([n, h]) => !igual(x[n], s[h])) || !igual(x.custo, custo, 1e-6)) return 'os números do painel não batem com os do Hermes';
    if (custo) {
      const k = b.painel('SELECT custo FROM conta_fechada WHERE sessao_id = ?', s.id)[0], g = b.painel("SELECT SUM(us) AS us FROM gasto WHERE sessao_id = ? AND fase <> 'apoio' AND parte <> 'perfil antigo'", s.id)[0].us;
      if (!k || !igual(k.custo, custo, 1e-6) || !igual(g, custo, CENTAVO)) return 'o painel não repartiu o gasto desta conversa';
    }
    for (const u of b.hermes("SELECT task, SUM(COALESCE(estimated_cost_usd, 0)) AS us FROM session_model_usage WHERE session_id = ? AND task <> '' GROUP BY 1", s.id))
      if (!igual(b.painel("SELECT SUM(us) AS us FROM gasto WHERE sessao_id = ? AND fase = 'apoio' AND parte = ?", s.id, u.task)[0].us, u.us, CENTAVO)) return 'o painel não tem o gasto de apoio desta conversa';
  }
  return '';
}

/** Por que este agente fica, em palavras; '' = pode sair. Na volta, a.arvore = a sessão dele e as dos ajudantes. */
function porqueFica(b, a, corte) {
  if (!['pronto', 'falhou', 'parado'].includes(a.estado) || !a.fim) return 'ainda trabalha ou está na fila';
  if (a.fim > corte || Math.max(a.updated, a.corrida || 0) > corte) return 'terminou há menos de 7 dias';
  if (a.limpando) return 'o pedido de apagar já saiu e espera a resposta do Hermes';
  if (a.dele || a.pai === a.id) return 'é uma conversa do dono, e não de um agente';
  if (a.abertas) return 'tem resposta aberta ou esperando o OK dele';
  if (a.aviso && !['dado', 'reserva'].includes(a.aviso)) return 'a notícia dele ainda não foi dada';
  if (a.retomar != null) return 'tem uma correção esperando para ser entregue';
  if (a.oficina) return 'é da oficina noturna, e a ideia ainda está aberta';
  const l = b.hermes(ARVORE, a.id), eu = l.find(s => s.id === a.id); if (!eu) return 'a conversa já não está no Hermes';
  if (eu.parent_session_id || eu.source !== 'api_server' || eu.pinned) return 'a conversa no Hermes não parece a de um agente';
  for (const s of l) {
    if (s !== eu && (s.source !== 'subagent' || !s.de || b.app('SELECT 1 FROM hermes_conv WHERE id = ?', s.id).length)) return 'tem uma conversa ligada a ele que não é de ajudante';
    if (s !== eu && !s.ended_at) return 'um ajudante dele ainda não encerrou';
    if (Math.max(s.last_activity_at || 0, s.falou || 0, s.ended_at || 0) * 1000 > corte) return 'terminou há menos de 7 dias';
    if (b.hermes("SELECT 1 FROM session_admissions WHERE target_session_id = ? AND status <> 'terminal' LIMIT 1", s.id).length) return 'o Hermes ainda tem trabalho aberto nesta conversa';
  }
  a.arvore = l; return faltaNoPainel(b, a, l);
}

/** O ensaio: { geral, lista: [{ id, titulo, fim, fica }] }, do mais antigo ao mais novo. fica '' = sairia. geral = o que segura todo mundo agora. */
export function examinar(onde, { agora = Date.now(), so = '' } = {}) {
  const b = bancos(onde), corte = agora - DIAS * DIA;
  try { return { geral: porqueNinguem(b, agora), lista: b.app(AGENTES, corte, so).map(a => { const fica = porqueFica(b, a, corte); return { ...a, fica }; }) }; } finally { b.fechar(); }
}
/** O fim escrito por ele: quem foi parado não deixou resultado no app, e o resultado muito comprido foi guardado cortado. */
function finalDele(onde, a) {
  if (a.resultado && a.resultado.length < 6000) return null;
  const b = bancos(onde);
  try {
    const t = semSegredos(String(b.hermes("SELECT content FROM messages WHERE session_id = ? AND role = 'assistant' AND COALESCE(content, '') <> '' ORDER BY id DESC LIMIT 1", a.id)[0]?.content || '')).trim().slice(0, 20000);
    return a.resultado ? (t.startsWith(a.resultado.slice(0, 200)) && t.length > a.resultado.length ? t : null) : t ? 'Foi parado antes de terminar. A última coisa que ele escreveu:\n\n' + t : null;
  } finally { b.fechar(); }
}

export function ligarLimpeza(env, s, { dados }) {
  const onde = { app: env.DB.cru, hermes: s.MV_HERMES_BANCO || join(homedir(), '.hermes/state.db'), painel: s.MV_PAINEL_BANCO || join(homedir(), 'servidor/qualidade/dados/qualidade.sqlite') };
  const relogio = () => env.relogio?.() ?? Date.now(), recusou = new Map(), faz = (sql, ...a) => env.DB.cru.prepare(sql).run(...a).changes; let andando = false, dito = '';
  const diz = t => { if (t !== dito) console.log('limpeza:', dito = t); };
  const feito = (id, agora) => faz('UPDATE hermes_trabalhos SET limpo = ?, limpando = NULL WHERE conv_id = ? AND limpando IS NOT NULL', agora, id), solta = id => faz('UPDATE hermes_trabalhos SET limpando = NULL WHERE conv_id = ? AND limpo IS NULL', id);
  const sessao = id => '/api/sessions/' + encodeURIComponent(id);

  const registrar = (agora, a, mais) => { try { appendFileSync(join(dados, 'limpeza.jsonl'), JSON.stringify({ em: new Date(agora).toISOString(), id: a.id, titulo: a.titulo, estado: a.estado, fim: new Date(a.fim).toISOString(), ...mais }) + '\n', { mode: 0o600 }); } catch (e) { console.error('limpeza (registro)', e.code || e.name); } };

  /** O servidor ou o Hermes caiu no meio de um pedido: pergunta ao Hermes se a conversa ainda está lá. Sem resposta clara, fica para a próxima vez. Roda também com a limpeza desligada: a marca não pode prender um agente inteiro. */
  async function acertar(agora) {
    for (const a of env.DB.cru.prepare('SELECT conv_id AS id, titulo, estado, fim, limpando FROM hermes_trabalhos WHERE limpando IS NOT NULL').all()) {
      const { id } = a;
      const r = await hfetch(env, sessao(id), {}, 15e3); await r.body?.cancel();
      if (r.status === 404) { feito(id, agora); registrar(agora, a, { conferido: 'já não estava no Hermes' }); } else if (r.ok && agora - a.limpando > CERTEZA) solta(id); // antes disso, o pedido antigo ainda pode estar andando no Hermes, e a conversa sumiria já solta
    }
  }
  async function limpar(id, agora) {
    // Olha de novo, só este, e marca no mesmo fôlego: nada do servidor roda no meio, e uma correção que chegar agora encontra a marca.
    const { geral, lista: [a] } = examinar(onde, { agora, so: id }); if (geral || !a || a.fica || alguemFala(id)) return false;
    const final = finalDele(onde, a);
    if (!faz('UPDATE hermes_trabalhos SET limpando = ?, resultado = COALESCE(?, resultado) WHERE conv_id = ? AND limpo IS NULL AND limpando IS NULL AND estado = ? AND fim = ?', agora, final, id, a.estado, a.fim)) return false;
    const r = await hfetch(env, sessao(id), { method: 'DELETE' }, 120e3); await r.body?.cancel(); // sem resposta: a marca fica, e acertar resolve
    if (!r.ok && r.status !== 404) { recusou.set(id, agora); if (r.status < 500) solta(id); console.log('limpeza: o Hermes não confirmou', id, r.status); return false; } // 5xx pode vir depois de ele já ter apagado: a marca fica, e acertar pergunta
    feito(id, agora);
    registrar(agora, a, { ajudantes: a.arvore.filter(x => x.id !== id).map(x => x.id), mensagens: a.arvore.reduce((n, x) => n + (x.message_count || 0), 0), custo: a.arvore.reduce((n, x) => n + (x.estimated_cost_usd || 0), 0) });
    return true;
  }
  /** A cada minuto. Trabalha de 10 em 10 minutos, até 4 agentes, um depois do outro. */
  async function tocar() {
    const agora = relogio(); if (andando || agora < COMECA) return 0; andando = true;
    try {
      await acertar(agora); const pode = async () => await limpezaLigada(env) && !await seguraAgentes(env);
      if (!await pode() || agora - (await lerKv(env, 'limpeza_em') || 0) < INTERVALO) return 0;
      await guardarKv(env, 'limpeza_em', agora);
      const { geral, lista } = examinar(onde, { agora }); if (geral) { diz('parada, porque ' + geral); return 0; }
      let n = 0; for (const a of lista) { if (n >= POR_RODADA) break; if (a.fica || agora - recusou.get(a.id) < DE_NOVO) continue; if (n) await new Promise(r => setTimeout(r, env.respiroDaLimpeza ?? RESPIRO)); if (env.limpeza.parada || !await pode()) break; if (await limpar(a.id, agora)) n++; }
      if (n) console.log(`limpeza: ${n} ${n === 1 ? 'conversa de agente apagada' : 'conversas de agentes apagadas'}, ${lista.filter(a => !a.fica).length - n} na vez`); return n;
    } catch (e) { diz('não rodou: ' + (e.code || e.name) + ' ' + e.message); return 0; } finally { andando = false; }
  }
  env.limpeza = { tocar, examinar: o => examinar(onde, { agora: relogio(), ...o }) };
}

if (process.argv[1] && import.meta.url === pathToFileURL(realpathSync(process.argv[1])).href) {
  const i = process.argv.indexOf('--em'), agora = i > 0 ? Date.parse(process.argv[i + 1] + (/[Z+]|-\d\d:\d\d$/.test(process.argv[i + 1]) ? '' : '-03:00')) : Date.now(), casa = homedir();
  const { geral, lista } = examinar({ app: process.env.MV_APP_BANCO || join(process.env.MV_DADOS || join(casa, 'servidor/minha-vida/dados'), 'banco.sqlite'), hermes: process.env.MV_HERMES_BANCO || join(casa, '.hermes/state.db'), painel: process.env.MV_PAINEL_BANCO || join(casa, 'servidor/qualidade/dados/qualidade.sqlite') }, { agora });
  const saem = lista.filter(a => !a.fica), por = {}; for (const a of lista) if (a.fica) por[a.fica] = (por[a.fica] || 0) + 1;
  console.log(`Ensaio para ${local(agora)}: nada foi apagado.${agora < COMECA ? ` A limpeza começa em ${local(COMECA)}.` : ''}${geral ? `\nNinguém sairia agora, porque ${geral}. Sem isso:` : ''}\nSairiam ${saem.length} de ${lista.length} agentes:`);
  for (const a of saem) console.log(`  ${local(a.fim).slice(0, 16)}  ${a.id}  ${a.titulo}${a.arvore.length > 1 ? `  (+${a.arvore.length - 1} ajudantes)` : ''}`);
  console.log('Ficariam:'); for (const [m, n] of Object.entries(por)) console.log(`  ${n}: ${m}`);
}
