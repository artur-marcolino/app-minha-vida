// Controle · o que as telas fazem além de mudar ajuste: agendadas, memória, skills, textos, conexões e cópia. Só com a sessão do dono (rotas.js).
// Cada ação vira uma linha no histórico. A que tem volta guarda em "volta" como desfazer: { faz, ... }.
import { HttpError } from '../http.js';
import { corpo, hfetch } from '../hermes.js';
import { semSegredos } from '../historico.js';
import * as N from './nucleo.js';

const str = (v, n) => String(v ?? '').slice(0, n), ruim = m => { throw new HttpError(400, 'bad_request', m); };
const corta = (t, n = 60) => { const s = t.replace(/\s+/g, ' ').trim(); return s.length > n ? s.slice(0, n - 1).trimEnd() + '…' : s; };
const texto = (v, n, oque) => { if (typeof v !== 'string' || !v.trim() || v.length > n) ruim(`${oque}: vazio ou grande demais.`); return v.trim(); };
const nota = (env, h) => N.anotar(env, { quem: 'dono', vale: 'H', ...h });
export const TIPOS = new Set(['agendada', 'memoria', 'skill', 'texto', 'conexao']);

/* ---------- agendadas: a porta /api/jobs do próprio Hermes ---------- */
async function jobs(env, m, p, b) {
  let r; try { r = await hfetch(env, '/api/jobs' + p, { method: m, ...(b ? { body: JSON.stringify(b), headers: { 'content-type': 'application/json' } } : {}) }, 15000); } catch { throw new HttpError(503, 'hermes_off', 'A Rami está desligada. Nada mudou.'); }
  const j = await r.json().catch(() => ({}));
  if (r.status === 404) throw new HttpError(404, 'not_found', 'Essa agendada não existe mais.');
  if (!r.ok) throw new HttpError(r.status === 400 ? 400 : 502, 'hermes_recusou', /blocked|injection|threat/i.test(String(j.error)) ? 'O Hermes barrou o texto do pedido.' : 'O Hermes não aceitou a agendada.');
  return j.job || j;
}
const HORA = /^([01]\d|2[0-3]):[0-5]\d$/;
/** dias (0 = domingo) e hora viram a regra do relógio. */
export function regraDe(dias, hora) {
  if (!Array.isArray(dias) || !dias.length || dias.some(d => !Number.isInteger(d) || d < 0 || d > 6) || !HORA.test(hora)) ruim('Diga os dias e a hora.');
  const d = [...new Set(dias)].sort((a, b) => a - b), [h, m] = hora.split(':').map(Number);
  return `${m} ${h} * * ${d.length === 7 ? '*' : d.join(',')}`;
}
const DIA = ['domingo', 'segunda', 'terça', 'quarta', 'quinta', 'sexta', 'sábado'], CURTO = ['dom', 'seg', 'ter', 'qua', 'qui', 'sex', 'sáb'];
export function emPalavras(regra) {
  const m = String(regra || '').match(/^(\d{1,2}) (\d{1,2}) \* \* (\*|[\d,]+)$/); if (!m) return String(regra || '');
  const d = m[3] === '*' ? [0, 1, 2, 3, 4, 5, 6] : m[3].split(',').map(x => Number(x) % 7).sort((a, b) => a - b), s = d.join();
  return `${d.length === 7 ? 'todo dia' : s === '1,2,3,4,5' ? 'dia útil' : s === '0,6' ? 'fim de semana' : d.length === 1 ? DIA[d[0]] : d.map(x => CURTO[x]).join(', ')}, ${+m[2]}h${+m[1] ? m[1].padStart(2, '0') : ''}`;
}
const guardavel = j => ({ name: j.name || 'Sem nome', prompt: j.prompt || '', schedule: j.schedule?.expr || j.schedule_display || '', deliver: j.deliver || 'local', ...(j.skills?.length ? { skills: j.skills } : {}) });
const umJob = async (env, id) => jobs(env, 'GET', '/' + id);
async function criar(env, b) {
  const nome = texto(b.nome, 200, 'Nome'), pedido = texto(b.pedido, 5000, 'Pedido'), schedule = regraDe(b.dias, b.hora);
  const j = await jobs(env, 'POST', '', { name: nome, prompt: pedido, schedule, deliver: 'local' });
  return { id: j.id, n: await nota(env, { tipo: 'agendada', nome: 'Agendada ' + nome, para_txt: emPalavras(schedule), volta: { faz: 'apagar', id: j.id } }) };
}
async function editar(env, id, b) {
  const era = await umJob(env, id), m = {};
  if (b.nome != null) m.name = texto(b.nome, 200, 'Nome'); if (b.pedido != null) m.prompt = texto(b.pedido, 5000, 'Pedido'); if (b.dias || b.hora) m.schedule = regraDe(b.dias, b.hora);
  for (const [k, v] of Object.entries(guardavel(era))) if (m[k] === v) delete m[k];
  if (!Object.keys(m).length) return { mudou: false };
  await jobs(env, 'PATCH', '/' + id, m);
  const g = guardavel(era), volta = Object.fromEntries(Object.keys(m).map(k => [k, g[k]]));
  return { mudou: true, n: await nota(env, { tipo: 'agendada', nome: 'Agendada ' + (m.name || g.name), de_txt: m.schedule ? emPalavras(g.schedule) : '', para_txt: m.schedule ? emPalavras(m.schedule) : m.prompt ? 'pedido novo' : 'nome novo', volta: { faz: 'editar', id, com: volta } }) };
}
async function ligar(env, id, sim, voltaDe) {
  const j = await umJob(env, id); await jobs(env, 'POST', `/${id}/${sim ? 'resume' : 'pause'}`);
  return { ligada: sim, n: await nota(env, { tipo: 'agendada', nome: 'Agendada ' + (j.name || ''), de_txt: sim ? 'pausada' : 'ligada', para_txt: sim ? 'ligada' : 'pausada', voltaDe, ...(voltaDe ? {} : { volta: { faz: 'ligar', id, sim: !sim } }) }) };
}
async function apagar(env, id, voltaDe) {
  const j = await umJob(env, id); await jobs(env, 'DELETE', '/' + id);
  return { n: await nota(env, { tipo: 'agendada', nome: 'Agendada ' + (j.name || ''), para_txt: 'apagada', voltaDe, ...(voltaDe ? {} : { volta: { faz: 'criar', job: guardavel(j), ligada: j.enabled !== false, velho: id } }) }) };
}

/* ---------- memória, skills e textos ---------- */
const ONDE = { voce: 'O que ela sabe de você', trabalho: 'O que ela sabe do trabalho' };
async function memoria(env, b, extra = {}) {
  if (!ONDE[b.onde]) ruim('Anotação inválida.');
  const novo = b.acao === 'tirar' ? null : texto(b.texto, 2000, 'Anotação').replaceAll('§', ' '), era = b.acao === 'por' ? null : texto(b.era, 8000, 'Anotação');
  const r = await N.mao(env, 'POST', '/memoria', { onde: b.onde, acao: b.acao, texto: novo, era });
  const volta = { por: { faz: 'memoria', b: { onde: b.onde, acao: 'tirar', era: novo } }, tirar: { faz: 'memoria', b: { onde: b.onde, acao: 'por', texto: era } }, trocar: { faz: 'memoria', b: { onde: b.onde, acao: 'trocar', era: novo, texto: era } } }[b.acao];
  return { itens: r.itens.map(semSegredos), n: await nota(env, { tipo: 'memoria', nome: ONDE[b.onde], de_txt: era ? corta(semSegredos(era)) : '', para_txt: novo ? corta(semSegredos(novo)) : 'esquecida', vale: 'C', ...(extra.voltaDe ? {} : { volta }), ...extra }) };
}
const linhas = t => new Set(t.split('\n').map(x => x.trim()).filter(Boolean));
async function escrever(env, { tipo, nome, texto: t, era }, extra = {}) {
  const novo = texto(t, 60000, 'Texto');
  if (novo.includes('•••')) ruim('Há uma parte escondida (•••) neste texto. Mude essa skill no computador, para não apagar o que está tapado.');
  const r = await N.mao(env, 'POST', tipo === 'texto' ? '/jeito' : '/skill', { ...(tipo === 'texto' ? {} : { nome }), texto: novo, ...(era != null ? { era: String(era) } : {}) });
  const a = linhas(r.antes), d = linhas(novo), q = [...d].filter(x => !a.has(x)).length;
  return { n: await nota(env, { tipo, nome: tipo === 'texto' ? 'Jeito de ser' : 'Skill ' + nome, para_txt: q ? `${q} ${q === 1 ? 'linha nova' : 'linhas novas'}` : 'texto mais curto', vale: 'C', ...(extra.voltaDe ? {} : { volta: { faz: 'escrever', tipo, nome, texto: r.antes } }), ...extra }) };
}

/* ---------- conexões ---------- */
async function conexao(env, b, extra = {}) {
  if (b.nome === 'minha-vida-permissao' && b.ligar === false && !b.confirmado) throw new N.Confirme(['Sem ele, ninguém pergunta antes.', 'Apagar, publicar e mexer em dinheiro deixariam de pedir o seu OK.', 'Desligar mesmo assim']);
  const nome = str(b.nome, 120), r = await N.mao(env, 'POST', '/conexao', { grupo: b.grupo, nome, ligar: b.ligar === true });
  if (r.antes === r.depois) return { mudou: false };
  return { mudou: true, n: await nota(env, { tipo: 'conexao', nome, de_txt: r.antes ? 'ligado' : 'desligado', para_txt: r.depois ? 'ligado' : 'desligado', vale: '?', ...(extra.voltaDe ? {} : { volta: { faz: 'conexao', b: { grupo: b.grupo, nome, ligar: r.antes } } }), ...extra }) };
}

/** Desfaz uma linha que não é de ajuste. null = não é daqui (nucleo.desfazer cuida). */
export async function desfazerAcao(env, n, confirmado) {
  const h = await env.DB.prepare('SELECT * FROM controle_hist WHERE n = ?').bind(n).first(); if (!h || !TIPOS.has(h.tipo)) return null;
  if (h.desfeita) throw new HttpError(409, 'ja_desfeita', 'Essa mudança já foi desfeita.');
  let v = null; try { v = JSON.parse(h.volta); } catch { /* sem volta */ } if (!v) throw new HttpError(409, 'sem_volta', 'Isso não se desfaz por aqui.');
  const e = { voltaDe: n }; let r = {};
  if (v.faz === 'apagar') r = await apagar(env, v.id, n);
  else if (v.faz === 'ligar') r = await ligar(env, v.id, v.sim, n);
  else if (v.faz === 'editar') { await jobs(env, 'PATCH', '/' + v.id, v.com); r = { n: await nota(env, { tipo: 'agendada', nome: h.nome, de_txt: h.para_txt, para_txt: h.de_txt || 'como era', ...e }) }; }
  else if (v.faz === 'criar') {
    const j = await jobs(env, 'POST', '', { ...v.job, ...(v.ligada ? {} : { paused: true }) }); r = { id: j.id, n: await nota(env, { tipo: 'agendada', nome: h.nome, para_txt: 'de volta', ...e }) };
    // as linhas antigas falavam do número de antes: passam a falar do novo, para continuarem com volta
    const { results } = await env.DB.prepare("SELECT n, volta FROM controle_hist WHERE tipo = 'agendada' AND volta IS NOT NULL").all();
    for (const x of results || []) { const y = JSON.parse(x.volta); if (y.id === v.velho) await env.DB.prepare('UPDATE controle_hist SET volta = ? WHERE n = ?').bind(JSON.stringify({ ...y, id: j.id }), x.n).run(); }
  }
  else if (v.faz === 'memoria') r = await memoria(env, v.b, e);
  else if (v.faz === 'escrever') r = await escrever(env, v, e);
  else if (v.faz === 'conexao') r = await conexao(env, { ...v.b, confirmado }, e);
  await env.DB.prepare('UPDATE controle_hist SET desfeita = ? WHERE n = ?').bind(Date.now(), n).run();
  return { mudou: true, n: r.n, ...(r.id ? { id: r.id } : {}) };
}

/** As rotas de fazer. Devolve o corpo da resposta, ou null se a rota não é daqui. */
export async function acoes(req, env, p, q) {
  const m = req.method, b = async (n = 16 * 1024) => corpo(req, n); let x;
  if (p === '/agendadas' && m === 'POST') return criar(env, await b());
  if ((x = p.match(/^\/agendadas\/([A-Za-z0-9_-]{1,80})(?:\/(ligar|rodar|vezes))?$/))) {
    const [, id, oque] = x;
    if (oque === 'vezes' && m === 'GET') { const r = await N.mao(env, 'GET', '/vezes?' + new URLSearchParams({ id })); return { vezes: r.vezes.map(v => ({ ...v, contou: semSegredos(v.contou), texto: semSegredos(v.texto) })) }; }
    if (oque === 'ligar' && m === 'POST') { const { ligar: sim } = await b(); if (typeof sim !== 'boolean') ruim('Diga ligar: true ou false.'); return ligar(env, id, sim); }
    if (oque === 'rodar' && m === 'POST') { const j = await umJob(env, id); await jobs(env, 'POST', `/${id}/run`); await nota(env, { tipo: 'agendada', nome: 'Agendada ' + (j.name || ''), para_txt: 'rodou agora, a seu pedido' }); return { rodando: true }; }
    if (!oque && m === 'PATCH') return editar(env, id, await b());
    if (!oque && m === 'DELETE') return apagar(env, id);
  }
  if (p === '/memoria' && m === 'POST') { const o = await b(); if (!['por', 'trocar', 'tirar'].includes(o.acao)) ruim('Diga por, trocar ou tirar.'); return memoria(env, o); }
  if (p === '/memoria/jeito' && m === 'PUT') return escrever(env, { ...await b(1e5), tipo: 'texto' });
  if ((x = p.match(/^\/memoria\/pedidos\/(memory|skills)\/([\w-]{1,80})$/)) && m === 'POST') {
    const { resposta } = await b(); if (!['sim', 'nao'].includes(resposta)) ruim('Responda sim ou nao.');
    await N.mao(env, 'POST', '/pedido', { area: x[1], id: x[2], sim: resposta === 'sim' });
    if (resposta === 'sim') await nota(env, { tipo: x[1] === 'memory' ? 'memoria' : 'skill', nome: x[1] === 'memory' ? 'Memória' : 'Skills', para_txt: 'mudança que ela pediu', quem: 'rami', vale: 'C' });
    return { estado: resposta };
  }
  if ((x = p.match(/^\/skills\/([\w:.-]{1,120})$/)) && m === 'PUT') return escrever(env, { ...await b(1e5), tipo: 'skill', nome: x[1] });
  if ((x = p.match(/^\/skills\/([\w:.-]{1,120})\/fixar$/)) && m === 'POST') return N.mao(env, 'POST', '/fixar', { nome: x[1], fixar: (await b()).fixar === true });
  if (p === '/conexoes' && m === 'POST') return conexao(env, await b());
  if (p === '/conexoes/chave' && m === 'PUT') { const o = await b(), nome = str(o.nome, 120); await N.mao(env, 'POST', '/chave', { nome, valor: str(o.valor, 700).trim() }); return { n: await nota(env, { tipo: 'conexao', nome: 'Chave ' + nome, para_txt: 'trocada', vale: '?' }) }; }
  if (p === '/copia' && m === 'POST') { const r = await N.mao(env, 'POST', '/copiar', {}); await nota(env, { tipo: 'copia', nome: 'Cópia de segurança', para_txt: 'pedida' }); return r; }
  if (p === '/copia' && m === 'GET') return N.mao(env, 'GET', '/copia');
  if (p === '/seguranca' && m === 'GET') return N.mao(env, 'GET', '/seguranca', undefined, 160e3);
  return null;
}
