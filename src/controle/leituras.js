// Controle · o que as telas leem: uma rota por assunto. Só leitura. Cada parte que não respondeu vem como null e entra em "faltou", para a tela mostrar o resto.
import { HttpError } from '../http.js';
import { hfetch, listarAgentes, lerCatalogo } from '../hermes.js';
import { semSegredos } from '../historico.js';
import { cabeAgente, porqueNaFila } from '../una.js';
import { AJUSTES, DO_AJUSTE, VALE } from './catalogo.js';
import { AVANCADAS } from './chaves.js';
import { limiteAgentes, pausa, regrasDoPlugin, seguraAgentes } from './estado.js';
import * as N from './nucleo.js';
import { valeDaChave } from './vale.js';

const str = (v, n) => String(v ?? '').slice(0, n);
const ms = t => { const x = Date.parse(t); return Number.isFinite(x) ? x : null; };
/** Junta partes que podem falhar cada uma por si. */
async function partes(o) {
  const nomes = Object.keys(o), r = await Promise.allSettled(Object.values(o)), saida = {}, faltou = [];
  r.forEach((x, i) => { if (x.status === 'fulfilled') saida[nomes[i]] = x.value; else { saida[nomes[i]] = null; faltou.push({ parte: nomes[i], motivo: x.reason instanceof HttpError ? x.reason.message : 'Não respondeu.' }); if (!(x.reason instanceof HttpError)) console.error('controle (leitura)', nomes[i], x.reason?.name); } });
  return faltou.length ? { ...saida, faltou } : saida;
}

/* ---------- agentes ---------- */
// O passo em palavras: a ferramenta que ele está usando agora.
const FAZENDO = { terminal: 'Rodando um comando', execute_code: 'Rodando código', read_file: 'Lendo um arquivo', write_file: 'Escrevendo um arquivo', patch: 'Editando um arquivo', search_files: 'Procurando nos arquivos', web_search: 'Pesquisando na internet', web_extract: 'Lendo uma página', browser_exec: 'Usando o navegador', vision_analyze: 'Olhando uma imagem',
  delegate_task: 'Trabalhando com ajudantes', todo_list: 'Organizando os passos', memory: 'Guardando na memória', skill_view: 'Lendo uma skill', skills_list: 'Olhando as skills', skill_manage: 'Escrevendo uma skill', session_search: 'Procurando em conversas', process_manage: 'Esperando um processo', cronjob_manage: 'Mexendo nas agendadas', image_generate: 'Criando uma imagem' };
export function passoDe(a) {
  if (a.estado === 'fila') return a.espera || 'Na fila';
  if (a.estado !== 'rodando') return '';
  if (a.aprovar) return 'Esperando o seu OK';
  const t = a.etapa?.tool; if (!t) return 'Começando';
  if (a.etapa.fim) return 'Pensando no próximo passo'; // a última ação já acabou
  const nome = FAZENDO[t] || 'Usando ' + str(t, 40).replaceAll('_', ' ');
  return a.etapa.previa ? `${nome}: ${str(semSegredos(a.etapa.previa), 80)}` : nome;
}
async function agentes(env) {
  const l = await listarAgentes(env), limite = await limiteAgentes(env), porque = await porqueNaFila(env), segura = await seguraAgentes(env);
  return { limite, trabalhando: l.filter(a => a.estado === 'rodando').length, cabe: cabeAgente(env) && !segura, segura, memoria_livre: env.memoriaLivre?.() ?? null,
    // eventos: o fluxo que o app já usa no chat. Traz o começo e o fim de cada ação na hora em que acontece; esta leitura é o ponto de partida
    agentes: l.map(a => { const x = a.estado === 'fila' ? { ...a, espera: porque } : a; return { ...x, passo: passoDe(x), ...(a.run ? { eventos: `/api/hermes/execucoes/${a.run}/eventos` } : {}) }; }) };
}

/* ---------- agendadas ---------- */
async function doHermes(env) {
  const r = await hfetch(env, '/api/jobs?include_disabled=true', {}, 8000); if (!r.ok) throw new HttpError(502, 'hermes_error', 'O Hermes não mostrou as agendadas.');
  const l = (await r.json()).jobs || [];
  return l.map(j => ({ id: str(j.id, 80), nome: str(semSegredos(j.name || 'Sem nome'), 120), pedido: str(semSegredos(j.prompt || ''), 4000), quando: str(j.schedule_display || j.schedule?.display || j.schedule?.expr || '', 120), regra: j.schedule?.expr ? str(j.schedule.expr, 80) : null, ligada: j.enabled !== false && j.state !== 'paused', estado: str(j.state || '', 30),
    proxima: ms(j.next_run_at), ultima: ms(j.last_run_at), deu_certo: j.last_status == null ? null : j.last_status === 'ok' || j.last_status === 'success', erro: j.last_error ? str(semSegredos(j.last_error), 300) : '', modelo: str(j.model || '', 80), entrega: str(typeof j.deliver === 'string' ? j.deliver : '', 60) }));
}
// Os relógios do próprio notebook (systemd): aparecem, mas não se mudam por aqui.
const RELOGIOS = { 'minha-vida-backup': 'Cópia de segurança', 'minha-vida-madrugada': 'Testes da madrugada', 'minha-vida-ficha': 'Ficha dele para a Rami', 'minha-vida-uso': 'Leitura do uso dos planos', 'minha-vida-vigia': 'Vigia do servidor', 'minha-vida-guarda-obra': 'Guarda da obra' };
const relogios = async env => (await N.mao(env, 'GET', '/relogios')).relogios.map(x => ({ ...x, titulo: RELOGIOS[x.nome] || x.nome.replace(/^minha-vida-/, '').replaceAll('-', ' ') }));

/* ---------- saúde ---------- */
export function resumoDaSaude(s, env) {
  const l = env.hermesLigado?.() || null;
  if (!s) return { no_ar: false, desde: l?.desde || null };
  const c = s.readiness?.checks || {}, fila = c.background_queues || {};
  return { no_ar: true, versao: str(s.version, 20), pid: l?.pid ?? null, desde: l?.desde || null, estado: str(s.gateway_state || s.status, 40), respondendo: Math.max(Number(s.active_agents) || 0, Number(fila.active_api_runs) || 0), ajudantes: Number(fila.active_delegations) || 0,
    canais: Object.entries(s.platforms || {}).map(([nome, p]) => ({ nome: str(nome, 40), estado: str(p?.state || '', 40) })), conferidos: Object.entries(c).map(([nome, x]) => ({ nome: str(nome, 60), ok: x?.status === 'ok' })), disco: c.disk?.free_bytes ? { livre: Number(c.disk.free_bytes), usado_pct: Number(c.disk.used_percent) } : null };
}
async function saude(env, lerSaude) {
  const s = await lerSaude(env), r = await N.abrir(env), espera = await N.esperando(env, r), copias = env.copias?.() || [], cru = env.DB.cru;
  return { hermes: resumoDaSaude(s, env), pausa: pausa(env), reinicio: await N.andarReinicio(env, async () => s), trabalhando: await N.trabalhando(env, s),
    espera_reiniciar: Object.entries(espera).filter(([, e]) => e.vale === 'R').map(([id, e]) => ({ ajuste: id, nome: e.nome, de: e.de_texto, em: e.em })), memoria_livre: env.memoriaLivre?.() ?? null, memoria_total: env.memoriaTotal?.() ?? null,
    copias: { ultima: copias[0]?.em || null, atrasada: !copias[0] || Date.now() - copias[0].em > 36 * 3600e3, quantas: copias.length, bytes: copias.reduce((a, x) => a + x.tamanho, 0), lista: copias.slice(0, 10) }, banco_do_app: cru ? Number(cru.prepare('SELECT page_count * page_size AS n FROM pragma_page_count(), pragma_page_size()').get().n) : null };
}

/* ---------- avançado ---------- */
async function avancado(env, q) {
  const r = await N.abrir(env, { esquema: true }); if (r.erro) throw r.erro;
  const busca = str(q.get('q'), 80).toLowerCase(), so = q.get('so'), l = [], grupos = {}, esquema = await N.esquemaDe(env);
  for (const [k, o] of Object.entries(esquema)) {
    const agora = r.hermes.valores[k] || o, id = DO_AJUSTE.get(k), x = id && AJUSTES.get(id), senha = !!o.senha, muda = !x?.fixo && (!!id || AVANCADAS.has(k)) && !senha, mudada = !!agora.gravado && (senha || JSON.stringify(agora.v) !== JSON.stringify(agora.padrao)), g = o.grupo || k.split('.')[0];
    grupos[g] = (grupos[g] || 0) + 1;
    if ((so === 'mudadas' && !mudada) || (so === 'editaveis' && !muda) || (busca && !k.toLowerCase().includes(busca) && !x?.nome.toLowerCase().includes(busca))) continue;
    const vale = x?.vale || valeDaChave(k);
    l.push({ chave: k, grupo: g, tipo: senha ? 'senha' : o.tipo || 'texto', valor: agora.v, ...(senha ? {} : { padrao: agora.padrao }), mudada, muda, vale, vale_texto: VALE[vale], ...(o.opcoes ? { opcoes: o.opcoes } : {}), ...(id ? { ajuste: id } : {}) });
  }
  return { total: Object.keys(esquema).length, grupos: Object.entries(grupos).map(([id, n]) => ({ id, n })), chaves: l };
}

/** O texto de antes da última mudança que ainda vale. */
async function antesDaSkill(env, nome) {
  const r = await env.DB.prepare("SELECT volta FROM controle_hist WHERE tipo = 'skill' AND nome = ? AND desfeita IS NULL AND volta IS NOT NULL ORDER BY n DESC LIMIT 1").bind('Skill ' + nome).first();
  try { return JSON.parse(r?.volta || 'null')?.texto ?? null; } catch { return null; }
}

export async function leitura(env, p, q, { fichas, lerSaude }) {
  const area = async a => fichas(env, await N.abrir(env, { atualizar: a === 'modelos' }), a);
  if (p === '/modelos') return partes({ ajustes: area('modelos'), uso: N.mao(env, 'GET', '/uso').then(u => ({ dias: u.dias, modelos: u.modelos })), catalogo: lerCatalogo(env).then(c => c.modelos.map(m => ({ id: m.id, nome: m.nome, nota: m.nota || '', de: m.prov }))) });
  if (p === '/permissoes') return partes({ ajustes: area('permissoes'), pedidos: N.pedidosAbertos(env), valendo: regrasDoPlugin(env) });
  if (p === '/ferramentas') return partes({ ajustes: area('ferramentas'), uso: N.mao(env, 'GET', '/uso').then(u => ({ dias: u.dias, grupos: u.grupos })) });
  if (p === '/skills') return partes({ ajustes: area('skills'), skills: N.mao(env, 'GET', '/skills').then(o => o.skills) });
  if (p.startsWith('/skills/')) { const nome = decodeURIComponent(p.slice(8)); if (!/^[\w:.-]{1,120}$/.test(nome)) throw new HttpError(400, 'bad_request', 'Skill inválida.'); const o = await N.mao(env, 'GET', '/skill?' + new URLSearchParams({ nome })), antes = await antesDaSkill(env, nome); return { skill: { ...o, texto: semSegredos(o.texto), ...(antes != null && antes !== o.texto ? { antes: semSegredos(antes) } : {}) } }; }
  if (p === '/memoria') return partes({ ajustes: area('memoria'), memoria: N.mao(env, 'GET', '/memoria') });
  if (p === '/conexoes') return partes({ conexoes: N.mao(env, 'GET', '/conexoes') });
  if (p === '/agendadas') return partes({ ajustes: area('agendadas'), agendadas: doHermes(env), relogios: relogios(env) });
  if (p === '/agentes') return partes({ ajustes: area('agentes'), ao_vivo: agentes(env) });
  if (p === '/saude') return partes({ ajustes: area('saude'), saude: saude(env, lerSaude), uso: N.mao(env, 'GET', '/uso').then(u => ({ dias: u.dias, modelos: u.modelos, grupos: u.grupos, conversas: u.conversas, bytes: u.bytes })) });
  if (p === '/versao') return N.mao(env, 'GET', '/versao').then(v => ({ versao: v.versao, nova: v.nova }));
  if (p === '/diagnostico') { const o = await N.mao(env, 'GET', '/diagnostico', undefined, 120e3); return { ok: o.ok, texto: semSegredos(o.texto) }; }
  if (p === '/registros') { const o = await N.mao(env, 'GET', '/registros?' + new URLSearchParams({ qual: str(q.get('qual') || 'agente', 20), linhas: String(Math.min(500, Math.max(1, Number(q.get('linhas')) || 100))), nivel: str(q.get('nivel'), 10), busca: str(q.get('busca'), 80) })); return { linhas: o.linhas.map(semSegredos), bytes: o.bytes }; }
  if (p === '/avancado') return partes({ ajustes: area('avancado'), chaves: avancado(env, q) });
  return null;
}
