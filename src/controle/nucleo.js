// Controle · ler, mudar, histórico com autoria, desfazer e o pedido da Rami. Sem rotas aqui (rotas.js).
//
// Quem mudou:  dono = pela sessão dele · rami = pedido dela, com o OK dele (ou "muda e conta") · fora = apareceu diferente sem passar por aqui (terminal, outro programa)
// O Hermes não diz quem mexeu nem quando vale. Por isso o servidor guarda a última foto do que está gravado (kv controle_visto) e compara a cada leitura.
import { HttpError } from '../http.js';
import { lerCatalogo, opcoesDe, tocarFila, validarPref } from '../hermes.js';
import { ehDeAgente, nomeDoPedido, SEM_PRAZO } from '../muito-alto.js';
import { guardarRecado } from '../rami.js';
import { AJUSTES, CHAVES_DOS_AJUSTES, DO_AJUSTE, VALE, conferir, emPalavras, igual, opcoes } from './catalogo.js';
import { AVANCADAS } from './chaves.js';
import { valeDaChave } from './vale.js';
import { guardarApp, guardarKv, lerApp, lerKv, pausa, reinicio } from './estado.js';

const str = (v, n) => String(v ?? '').slice(0, n);
export const mao = (env, m, c, b, prazo) => { if (!env.mao) throw new HttpError(503, 'controle_off', 'O Controle ainda não foi ligado neste computador.'); return env.mao(m, c, b, prazo); };
export class Confirme extends HttpError { constructor(perigo) { super(409, 'confirme', perigo[0]); this.extra = { perigo: { titulo: perigo[0], texto: perigo[1], botao: perigo[2] } }; } }

/* ---------- retrato: tudo o que está valendo agora ---------- */
const guardados = new WeakMap(); // por servidor: esquema do Hermes (muda só com a versão) e a última leitura
const ESQUEMA_TTL = 6 * 3600e3;
/** Lê o config.yaml pela mão. Se o arquivo não mudou desde a última vez, devolve o que já tinha. */
async function lerHermes(env, comEsquema = false) {
  const g = guardados.get(env) || {}; guardados.set(env, g);
  const mudou = env.hermesMudou?.() || 0, esquema = comEsquema && !(g.esquema && Date.now() - g.esquemaEm < ESQUEMA_TTL);
  if (g.lido && mudou && g.mudou === mudou && !esquema) return g.lido;
  const o = await mao(env, 'GET', '/config?' + new URLSearchParams({ chaves: chavesLidas(env).join(','), ...(comEsquema ? { esquema: '1' } : {}) }));
  if (comEsquema) { g.esquema = o.valores; g.esquemaEm = Date.now(); }
  g.lido = o; g.mudou = mudou;
  return o;
}
export const esquecer = env => { const g = guardados.get(env); if (g) g.lido = null; };
const chavesLidas = env => [...CHAVES_DOS_AJUSTES, ...(guardados.get(env)?.avancadas || [])];

/** O esquema inteiro do Hermes, já lido por abrir(env, { esquema: true }). */
export const esquemaDe = async env => { if (!guardados.get(env)?.esquema) await lerHermes(env, true); return guardados.get(env).esquema; };
const gravados = o => ({ v: o.foto, fer: o.ferramentas });
const PASSA = /^(onboarding|telemetry|platform_toolsets)\b/; // o próprio Hermes escreve aqui; as ferramentas são comparadas pela lista delas

export async function abrir(env, { esquema = false, atualizar = false } = {}) {
  const cat = await lerCatalogo(env, atualizar), app = await lerApp(env), pref = await lerPreferencias(env, cat);
  let hermes = null, erro = null; const vez = gravacoes(env).vez;
  try { hermes = await lerHermes(env, esquema); } catch (e) { erro = e; }
  const c = k => hermes?.valores[k]?.v;
  const valor = x => x.origem === 'app' ? app(x.id) : x.origem === 'pref' ? pref[x.pref[0]][x.pref[1]] : !hermes ? null : x.origem === 'ferramenta' ? hermes.ferramentas.includes(x.ferramenta) : x.ler(c);
  const r = { cat, pref, hermes, erro, valor };
  if (hermes) await notarFora(env, r, vez);
  return r;
}
async function lerPreferencias(env, cat) {
  const o = await lerKv(env, 'hermes_pref');
  try { return validarPref(o || {}, cat); } catch { return validarPref({}, cat); }
}
/** Opções de um ajuste. As das preferências do chat vêm de onde a 1.7.0 já lê, para as duas telas oferecerem o mesmo. */
export function opcoesDoAjuste(x, r) {
  if (x.origem !== 'pref') return opcoes(x, r.cat);
  const o = opcoesDe(r.cat), l = x.pref[0] === 'rami' ? (x.pref[1] === 'modelo' ? o.rami.modelos : o.rami.modelos.find(m => m.id === r.pref.rami.modelo)?.raciocinio || []) : x.pref[1] === 'modelo' ? o.claude.modelos : o.claude.modelos.find(m => m.id === r.pref.claude.modelo)?.raciocinio || o.claude.esforcos;
  return l.map(m => ({ v: m.id, nome: m.nome, nota: m.nota || '', ...(m.atual ? { atual: m.atual } : {}) }));
}
const palavras = (x, v, r) => (x.origem === 'pref' ? opcoesDoAjuste(x, r).find(o => o.v === v)?.nome || String(v) : emPalavras(x, v, r.cat));

/* ---------- mudou por fora? ---------- */
// Enquanto o app grava, o arquivo já tem o valor novo e o histórico ainda não: quem lê nesse meio não pode achar que veio de fora.
// vez anda no começo e no fim de cada gravação; a leitura que a atravessou deixa a comparação para a próxima.
const emGravacao = new WeakMap(), gravacoes = env => { let g = emGravacao.get(env); if (!g) emGravacao.set(env, g = { vez: 0, abertas: 0 }); return g; };
async function gravando(env, f) { const g = gravacoes(env); g.abertas++; g.vez++; try { return await f(); } finally { g.abertas--; g.vez++; } }
async function notarFora(env, r, vez) {
  const g = gravacoes(env); if (g.abertas || g.vez !== vez) return;
  const agora = gravados(r.hermes), visto = await lerKv(env, 'controle_visto');
  if (visto && igual(visto, agora)) return;
  await guardarKv(env, 'controle_visto', agora);
  if (!visto) return; // primeira vez: não há com o que comparar
  const chaves = new Set([...Object.keys(visto.v), ...Object.keys(agora.v)].filter(k => !PASSA.test(k) && !igual(visto.v[k], agora.v[k])));
  const antes = k => (k in visto.v ? visto.v[k] : r.hermes.valores[k]?.padrao), ajustes = new Set(), cru = l => l.map(k => [k, k in visto.v ? visto.v[k] : null]);
  for (const k of chaves) {
    const id = DO_AJUSTE.get(k);
    if (!id) { await anotar(env, { tipo: 'chave', ajuste: k, nome: k, de: visto.v[k] ?? null, para: agora.v[k] ?? null, de_txt: curto(antes(k)), para_txt: curto(k in agora.v ? agora.v[k] : r.hermes.valores[k]?.padrao), quem: 'fora', vale: valeDaChave(k), volta: cru([k]) }); continue; }
    ajustes.add(id);
  }
  for (const id of ajustes) {
    const x = AJUSTES.get(id), de = x.ler(antes), para = r.valor(x);
    if (!igual(de, para)) await anotar(env, { ajuste: id, nome: x.nome, de, para, de_txt: palavras(x, de, r), para_txt: palavras(x, para, r), quem: 'fora', vale: x.vale, volta: cru(x.chaves) });
  }
  for (const x of AJUSTES.values()) if (x.origem === 'ferramenta') {
    const de = visto.fer.includes(x.ferramenta), para = agora.fer.includes(x.ferramenta);
    if (de !== para) await anotar(env, { ajuste: x.id, nome: x.nome, de, para, de_txt: palavras(x, de, r), para_txt: palavras(x, para, r), quem: 'fora', vale: x.vale });
  }
}
const curto = v => (v === undefined || v === null ? 'padrão' : v === true ? 'ligado' : v === false ? 'desligado' : str(typeof v === 'string' ? v : JSON.stringify(v), 120));

/* ---------- histórico ---------- */
const MAX_HIST = 2000, JUNTA = 4000;
export async function anotar(env, h) {
  const em = Date.now(), vale = h.vale || 'H';
  const r = await env.DB.prepare('INSERT INTO controle_hist (em, tipo, ajuste, nome, de, para, de_txt, para_txt, quem, conv, porque, vale, valeu, volta_de, pedido, volta) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) RETURNING n')
    .bind(em, h.tipo || 'ajuste', h.ajuste || null, h.nome, h.de === undefined ? null : JSON.stringify(h.de), h.para === undefined ? null : JSON.stringify(h.para), str(h.de_txt, 600), str(h.para_txt, 600), h.quem, h.conv || null, h.porque ? str(h.porque, 400) : null, vale, vale === 'H' ? em : null, h.voltaDe || null, h.pedido || null, h.volta ? JSON.stringify(h.volta) : null).first();
  await env.DB.prepare('DELETE FROM controle_hist WHERE n <= ?').bind((r?.n || 0) - MAX_HIST).run();
  return r?.n;
}
const lerJson = t => { try { return t == null ? null : JSON.parse(t); } catch { return null; } };
export const linha = h => ({ n: h.n, em: h.em, tipo: h.tipo, ajuste: h.ajuste, nome: h.nome, de: h.de_txt || '', para: h.para_txt || '', quem: h.quem, conversa: h.conv || null, porque: h.porque || '', vale: h.vale, vale_texto: VALE[h.vale], valeu: h.valeu, espera: h.valeu == null && h.desfeita == null && h.vale !== '?', desfeita: h.desfeita, volta: h.volta_de, desfaz: !h.desfeita && !h.volta_de && !!(h.ajuste || (h.volta && ['agendada', 'memoria', 'skill', 'texto', 'conexao'].includes(h.tipo))) });

/** O que esperava um acontecimento passa a valer: mensagem nova, agente novo, conversa nova ou Hermes ligado de novo. */
export async function marcarValeu(env) {
  const { results } = await env.DB.prepare('SELECT n, em, vale, ajuste FROM controle_hist WHERE valeu IS NULL ORDER BY n').all();
  if (!results?.length) return;
  const ligado = env.hermesLigado?.()?.desde || 0, sql = { M: 'SELECT MIN(created) AS q FROM hermes_runs WHERE created > ?', C: 'SELECT MIN(created) AS q FROM hermes_conv WHERE created > ?', A: 'SELECT MIN(inicio) AS q FROM hermes_trabalhos WHERE inicio > ?' };
  for (const h of results) {
    // reiniciar põe tudo em dia, inclusive o que valeria antes disso
    const q = Math.min(...[ligado > h.em ? ligado : null, sql[h.vale] ? (await env.DB.prepare(sql[h.vale]).bind(h.em).first())?.q : null].filter(Boolean));
    if (Number.isFinite(q)) await env.DB.prepare('UPDATE controle_hist SET valeu = ? WHERE n = ?').bind(q, h.n).run();
  }
}
/** Ajustes mudados que ainda não valem: { id: { de, vale, em } }. Voltar ao valor de antes tira da espera. */
export async function esperando(env, r) {
  await marcarValeu(env);
  const { results } = await env.DB.prepare("SELECT * FROM controle_hist WHERE valeu IS NULL AND vale <> '?' AND ajuste IS NOT NULL ORDER BY n").all(), por = {};
  for (const h of results || []) por[h.ajuste] ??= { de: lerJson(h.de), de_texto: h.de_txt, vale: h.vale, vale_texto: VALE[h.vale], em: h.em, nome: h.nome };
  for (const [id, p] of Object.entries(por)) { const x = AJUSTES.get(id); if (x && igual(r.valor(x), p.de)) { delete por[id]; await env.DB.prepare('UPDATE controle_hist SET valeu = em WHERE ajuste = ? AND valeu IS NULL').bind(id).run(); } }
  return por;
}

/* ---------- mudar ---------- */
/** Um ajuste, ou uma chave do Avançado com a mesma forma de um ajuste. */
export async function achar(env, id) {
  const x = AJUSTES.get(id); if (x) return x;
  if (DO_AJUSTE.has(id)) return AJUSTES.get(DO_AJUSTE.get(id));
  if (!AVANCADAS.has(id)) throw new HttpError(404, 'chave_proibida', 'Esse ajuste não existe ou só muda no terminal.');
  await lerHermes(env, true);
  const g = guardados.get(env), e = g.esquema[id]; if (!g.avancadas?.has(id)) { (g.avancadas ??= new Set()).add(id); g.lido = null; } // daqui em diante a leitura curta traz esta também
  if (!e) throw new HttpError(404, 'chave_proibida', 'O Hermes instalado não tem essa chave.');
  const tipo = { boolean: 'lig', number: 'num', select: 'op' }[e.tipo] || 'op';
  return { id, nome: id, tecnico: id, chave: true, origem: 'hermes', chaves: [id], tipo, vale: valeDaChave(id), padrao: e.padrao, min: -1e12, max: 1e12, passo: 0, opcoes: () => (e.opcoes || []).map(v => ({ v, nome: String(v) || 'automático', nota: '' })), ler: c => c(id), gravar: v => [[id, v]], inteiro: Number.isInteger(e.padrao) };
}
function conferirTudo(x, v, r) {
  if (x.chave && x.tipo === 'num') {
    if (typeof v !== 'number' || !Number.isFinite(v)) throw new HttpError(400, 'valor_invalido', `${x.nome}: precisa ser um número.`);
    if (x.inteiro && !Number.isInteger(v)) throw new HttpError(400, 'valor_invalido', `${x.nome}: precisa ser um número inteiro.`);
    if (x.padrao >= 0 && v < 0) throw new HttpError(400, 'valor_invalido', `${x.nome}: não aceita número negativo.`);
    return v;
  }
  return conferir(x.origem === 'pref' ? { ...x, opcoes: () => opcoesDoAjuste(x, r) } : x, v, r.cat);
}

/**
 * Muda um ajuste. Devolve { mudou, n, valor, texto }. Perigoso sem confirmado = erro "confirme", com a consequência escrita.
 * de: o valor que a tela mostrava; se já é outro, para em vez de passar por cima.
 */
export async function mudar(env, id, valor, { quem = 'dono', conv, porque, confirmado = false, voltaDe, volta, pedido, de, padrao = false } = {}) {
  const x = await achar(env, id);
  if (x.fixo) throw new HttpError(409, 'fixo', x.fixo);
  const r = await abrir(env);
  if (r.erro && x.origem !== 'app' && x.origem !== 'pref') throw r.erro;
  const v = volta ? valor : conferirTudo(x, padrao ? x.padrao : valor, r), era = r.valor(x), texto = palavras(x, v, r);
  if (de !== undefined && !igual(de, era)) throw new HttpError(409, 'mudou_antes', `${x.nome} já tinha mudado para ${palavras(x, era, r)}. Olhe de novo antes de mudar.`);
  if (igual(v, era)) return { mudou: false, valor: v, texto };
  const perigo = x.perigo?.(v, era); if (perigo && !confirmado) throw new Confirme(perigo);

  return gravando(env, async () => {
    let cru = null;
    if (x.origem === 'app') await guardarApp(env, x.id, v);
    else if (x.origem === 'pref') await guardarKv(env, 'hermes_pref', validarPref({ ...r.pref, [x.pref[0]]: { ...r.pref[x.pref[0]], [x.pref[1]]: v } }, r.cat));
    else {
      if (x.origem === 'ferramenta') { await mao(env, 'POST', '/ferramenta', { nome: x.ferramenta, ligar: v }); esquecer(env); }
      else {
        const o = await mao(env, 'POST', '/config', { mudancas: volta || x.gravar(v, r.cat), chaves: chavesLidas(env) }), g = guardados.get(env);
        cru = Object.entries(o.antes || {}).map(([k, a]) => [k, a.gravado ? a.v : null]); g.lido = o.lido || null; g.mudou = env.hermesMudou?.() || 0;
      }
      await guardarKv(env, 'controle_visto', gravados(await lerHermes(env))); // a foto já com a nossa mudança: ela não aparece como "fora do app"
    }
    // toques seguidos no contador viram uma linha só
    const ult = x.tipo === 'num' && !voltaDe && !pedido ? await env.DB.prepare('SELECT * FROM controle_hist ORDER BY n DESC LIMIT 1').first() : null;
    if (ult && ult.ajuste === x.id && ult.quem === quem && !ult.volta_de && !ult.desfeita && Date.now() - ult.em < JUNTA) {
      if (igual(lerJson(ult.de), v)) await env.DB.prepare('DELETE FROM controle_hist WHERE n = ?').bind(ult.n).run();
      else await env.DB.prepare('UPDATE controle_hist SET para = ?, para_txt = ?, em = ?, valeu = CASE WHEN valeu IS NULL THEN NULL ELSE ? END WHERE n = ?').bind(JSON.stringify(v), texto, Date.now(), Date.now(), ult.n).run();
      return { mudou: true, n: ult.n, valor: v, texto };
    }
    const n = await anotar(env, { tipo: x.chave ? 'chave' : 'ajuste', ajuste: x.id, nome: x.nome, de: era, para: v, de_txt: palavras(x, era, r), para_txt: texto, quem, conv, porque, vale: x.vale, voltaDe, pedido, volta: cru });
    return { mudou: true, n, valor: v, texto };
  });
}

/** Desfaz uma linha do histórico. Só a última de cada ajuste: desfazer uma antiga apagaria, calado, o que veio depois. */
export async function desfazer(env, n, { confirmado = false, quem = 'dono' } = {}) {
  const h = await env.DB.prepare('SELECT * FROM controle_hist WHERE n = ?').bind(n).first();
  if (!h) throw new HttpError(404, 'not_found', 'Essa mudança não está mais no histórico.');
  if (h.desfeita) throw new HttpError(409, 'ja_desfeita', 'Essa mudança já foi desfeita.');
  if (!h.ajuste) throw new HttpError(409, 'sem_volta', 'Isso não se desfaz por aqui.');
  if (await env.DB.prepare('SELECT 1 AS x FROM controle_hist WHERE ajuste = ? AND n > ? AND desfeita IS NULL').bind(h.ajuste, n).first()) throw new HttpError(409, 'ha_mais_nova', `${h.nome} mudou de novo depois desta. Desfaça a mais nova primeiro.`);
  const r = await mudar(env, h.ajuste, lerJson(h.de), { quem, confirmado, voltaDe: h.n, de: lerJson(h.para), volta: lerJson(h.volta) || undefined, padrao: !h.volta && h.tipo === 'chave' && h.de === 'null' });
  await env.DB.prepare('UPDATE controle_hist SET desfeita = ? WHERE n = ?').bind(Date.now(), h.n).run();
  return r;
}

/** Ele mudou o modelo ou o raciocínio pela tela que a 1.7.0 já tem (PUT /api/hermes/preferencias): entra no mesmo histórico. */
export async function anotarPreferencias(env, antes, depois, cat) {
  const r = { cat, pref: depois };
  for (const x of AJUSTES.values()) if (x.origem === 'pref') {
    const [a, b] = [antes, depois].map(p => p[x.pref[0]][x.pref[1]]);
    if (!igual(a, b)) await anotar(env, { ajuste: x.id, nome: x.nome, de: a, para: b, de_txt: palavras(x, a, { cat, pref: antes }), para_txt: palavras(x, b, r), quem: 'dono', vale: x.vale });
  }
}

/* ---------- o pedido da Rami ----------
   O token dela (AGENT_TOKEN) só cria pedido. Aplicar exige a sessão do dono: pela tela Controle, ou pelo cartão de aprovação que a 1.7.0 já mostra
   (respostaDoCartao, chamada por hermes.js). O plugin fecha o atalho do terminal. Vale também em YOLO: quem é regulado não solta a própria regra. */
const PEDIDO_ATE = 24 * 3600e3, CARTAO_ATE = 10 * 60e3;
export const fichaDoPedido = p => ({ id: p.id, em: p.em, conversa: p.conv, ajuste: p.ajuste, nome: ehDeAgente(p) ? nomeDoPedido(p) : AJUSTES.get(p.ajuste)?.nome || p.ajuste, de: p.de_txt, para: p.para_txt, porque: p.porque || '', estado: p.estado, respondido: p.respondido, perigo: lerPerigo(p) });
function lerPerigo(p) { const x = AJUSTES.get(p.ajuste), d = x?.perigo?.(lerJson(p.para), lerJson(p.de)); return d ? { titulo: d[0], texto: d[1], botao: d[2] } : null; }
export const vencerPedidos = env => env.DB.prepare("UPDATE controle_pedidos SET estado = 'vencido', respondido = ?1 WHERE estado = 'aberto' AND em < ?2 AND " + SEM_PRAZO).bind(Date.now(), Date.now() - PEDIDO_ATE).run();

export async function pedir(env, { ajuste, valor, porque, sessao, previa = false }) {
  const x = await achar(env, String(ajuste || '')), regra = (await lerApp(env))('controle.rami');
  if (x.soDono) throw new HttpError(403, 'so_ele', 'Essa regra só ele muda, na tela Controle.');
  if (regra === 'nunca') throw new HttpError(403, 'so_ele', 'Ele decidiu que só ele muda ajuste. Diga o que mudaria e por quê; quem mexe é ele, na tela Controle.');
  if (x.fixo) throw new HttpError(409, 'fixo', x.fixo);
  const r = await abrir(env); if (r.erro && x.origem !== 'app' && x.origem !== 'pref') throw r.erro;
  const v = conferirTudo(x, valor, r), era = r.valor(x);
  if (igual(v, era)) return { estado: 'igual', diz: `${x.nome} já está em ${palavras(x, era, r)}.` };
  const conv = sessao ? (await env.DB.prepare('SELECT COALESCE((SELECT pai FROM hermes_trabalhos WHERE conv_id = ?1), (SELECT id FROM hermes_conv WHERE id = ?1)) AS c').bind(str(sessao, 80)).first())?.c || null : null;
  const livre = regra === 'conta' && x.area !== 'permissoes' && !x.chave && !x.perigo?.(v, era) && !(x.id === 'agentes.raciocinio' && ['xhigh', 'max'].includes(v)); // Muito alto só com o OK dele (30/12/2026), também quando ela "muda e conta"
  if (livre && !previa) { const m = await mudar(env, x.id, v, { quem: 'rami', conv, porque }); return { estado: 'mudou', n: m.n, diz: `${x.nome}: de ${palavras(x, era, r)} para ${m.texto}. Vale ${VALE[x.vale]}. Conte a ele e diga que dá para desfazer no Controle.` }; }
  if (livre) return { estado: 'livre' };
  await vencerPedidos(env);
  const igualAberto = await env.DB.prepare("SELECT * FROM controle_pedidos WHERE ajuste = ? AND para = ? AND (conv IS ? OR estado = 'indo') AND (estado = 'aberto' OR (estado IN ('indo', 'nao') AND respondido > ?)) ORDER BY em DESC LIMIT 1").bind(x.id, JSON.stringify(v), conv, Date.now() - CARTAO_ATE).first();
  if (igualAberto?.estado === 'indo' && !previa) return aplicar(env, igualAberto);
  if (igualAberto?.estado === 'nao') return { estado: 'nao', pedido: igualAberto.id, diz: 'Ele disse não. Não tente por outro caminho.' };
  const p = igualAberto || { id: 'aj_' + crypto.randomUUID().replace(/-/g, '').slice(0, 16), em: Date.now(), sessao: str(sessao, 80) || null, conv, ajuste: x.id, de: JSON.stringify(era), para: JSON.stringify(v), de_txt: palavras(x, era, r), para_txt: palavras(x, v, r), porque: str(porque, 400), estado: 'aberto' };
  if (!igualAberto) await env.DB.prepare("INSERT INTO controle_pedidos (id, em, sessao, conv, ajuste, de, para, de_txt, para_txt, porque, estado) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'aberto')").bind(p.id, p.em, p.sessao, conv, x.id, p.de, p.para, p.de_txt, p.para_txt, p.porque).run();
  const frase = `${x.nome}: de ${p.de_txt} para ${p.para_txt}`;
  if (previa) { const d = x.perigo?.(v, era); return { estado: 'pede', pedido: p.id, frase: [frase, p.porque && 'Motivo: ' + p.porque.replace(/\s+/g, ' '), d && `Atenção: ${d[0]} ${d[1]}`].filter(Boolean).join('\n') }; }
  if (conv) await guardarRecado(env, { id: p.id, conv, tipo: 'fim', texto: `Quero mudar um ajuste e preciso do seu OK. ${frase}.${p.porque ? ` Motivo: ${p.porque.replace(/\.$/, '')}.` : ''} Você responde em Controle.` });
  return { estado: 'esperando', pedido: p.id, diz: `Pedi a ele: ${frase}. Nada mudou ainda; ele responde na tela Controle. Não peça de novo nem tente por outro caminho.` };
}
async function aplicar(env, p) {
  const vez = await env.DB.prepare("UPDATE controle_pedidos SET estado = 'sim', respondido = ? WHERE id = ? AND estado IN ('aberto', 'indo')").bind(Date.now(), p.id).run();
  if (!vez.meta.changes) throw new HttpError(409, 'ja_respondido', 'Esse pedido já foi respondido.');
  try {
    // quem confirmou foi ele, vendo o antes, o depois e a consequência; se o valor de hoje já é outro, o que ele leu não vale mais
    const m = await mudar(env, p.ajuste, lerJson(p.para), { quem: 'rami', conv: p.conv, porque: p.porque, confirmado: true, pedido: p.id, de: lerJson(p.de) });
    if (m.n) await env.DB.prepare('UPDATE controle_pedidos SET hist = ? WHERE id = ?').bind(m.n, p.id).run();
    const x = await achar(env, p.ajuste);
    return { estado: 'mudou', pedido: p.id, n: m.n || null, diz: `Ele deixou. ${x.nome}: ${p.para_txt}. Vale ${VALE[x.vale]}.` };
  } catch (e) { await env.DB.prepare("UPDATE controle_pedidos SET estado = ? WHERE id = ?").bind(e.code === 'mudou_antes' ? 'vencido' : 'aberto', p.id).run(); throw e; }
}
/**
 * O cartão de aprovação que a 1.7.0 já mostra, quando é de um ajuste. Só o plugin escreve "Mudar um ajuste" na primeira linha, e o pedido tem de ser desta
 * mesma conversa. O sim deixa o pedido em "indo": quando o comando dela roda, pedir() aplica. Vem da sessão do dono; o YOLO, que aprova sozinho, não passa aqui.
 */
export async function antesDoCartao(env, alvo, conv, escolha) {
  const m = /^<[^>]+> \(plugin approval rule\)$/.test(String(alvo?.command || '').trim()) && String(alvo.description || '').match(/^Mudar um ajuste\n[\s\S]*\npedido (aj_[a-f0-9]{16})$/);
  if (!m) return null;
  const r = await env.DB.prepare("UPDATE controle_pedidos SET estado = ?1, respondido = ?2 WHERE id = ?3 AND sessao = ?4 AND estado = 'aberto'").bind(escolha === 'once' ? 'indo' : 'nao', Date.now(), m[1], conv).run();
  return r.meta.changes ? { voltar: () => env.DB.prepare("UPDATE controle_pedidos SET estado = 'aberto', respondido = NULL WHERE id = ? AND estado IN ('indo', 'nao')").bind(m[1]).run() } : null;
}
/** A resposta do dono, pela tela Controle. */
export async function responder(env, id, resposta) {
  if (resposta !== 'sim' && resposta !== 'nao') throw new HttpError(400, 'bad_request', 'Responda sim ou nao.');
  await vencerPedidos(env);
  const p = await env.DB.prepare('SELECT * FROM controle_pedidos WHERE id = ?').bind(id).first();
  if (!p) throw new HttpError(404, 'not_found', 'Pedido não encontrado.');
  if (p.estado !== 'aberto' && p.estado !== 'indo') throw new HttpError(409, 'ja_respondido', p.estado === 'vencido' ? 'Esse pedido venceu.' : 'Esse pedido já foi respondido.');
  if (ehDeAgente(p)) { // o raciocínio de um agente só (src/muito-alto.js): a resposta é o próprio pedido, e a fila anda na hora
    const r = await env.DB.prepare("UPDATE controle_pedidos SET estado = ?, respondido = ? WHERE id = ? AND estado = 'aberto'").bind(resposta, Date.now(), id).run(); if (!r.meta.changes) throw new HttpError(409, 'ja_respondido', 'Esse pedido já foi respondido.');
    await tocarFila(env).catch(e => console.error('agentes (fila)', e && (e.code || e.name))); return { estado: resposta === 'sim' ? 'mudou' : 'nao', pedido: id };
  }
  if (resposta === 'sim') return aplicar(env, p);
  await env.DB.prepare("UPDATE controle_pedidos SET estado = 'nao', respondido = ? WHERE id = ? AND estado IN ('aberto', 'indo')").bind(Date.now(), id).run();
  return { estado: 'nao', pedido: id };
}
export async function pedidosAbertos(env, conv = '') {
  await vencerPedidos(env);
  const { results } = await env.DB.prepare("SELECT * FROM controle_pedidos WHERE estado = 'aberto' AND (?1 = '' OR conv = ?1) ORDER BY em").bind(conv).all();
  return (results || []).map(fichaDoPedido);
}

/* ---------- pausa e reinício ---------- */
export async function pausar(env, ligar, { quem = 'dono', motivo = '' } = {}) {
  if (!!pausa(env) === ligar) return { pausado: ligar, mudou: false };
  await mao(env, 'POST', ligar ? '/pausa' : '/retomar', ligar ? { motivo: motivo || 'Pausado pelo app Minha Vida' } : {});
  await guardarKv(env, 'controle_pausa', ligar);
  const n = await anotar(env, { tipo: 'pausa', nome: ligar ? 'Tudo pausado' : 'Pausa solta', para_txt: ligar ? 'nada novo começa' : 'tudo voltou a andar', quem });
  return { pausado: ligar, mudou: true, n };
}
async function notarPausa(env) {
  const agora = !!pausa(env), antes = await lerKv(env, 'controle_pausa');
  if (antes === agora || (antes === null && !agora)) return;
  await guardarKv(env, 'controle_pausa', agora);
  await anotar(env, { tipo: 'pausa', nome: agora ? 'Tudo pausado' : 'Pausa solta', para_txt: agora ? 'nada novo começa' : 'tudo voltou a andar', quem: 'fora' });
}

/** Quem o reinício cortaria agora: as respostas e os agentes do app, mais o que o próprio Hermes diz que está fazendo (agendadas, terminal). */
export async function trabalhando(env, saude) {
  const { results } = await env.DB.prepare("SELECT titulo FROM hermes_trabalhos WHERE estado = 'rodando'").all();
  const r = await env.DB.prepare('SELECT COUNT(*) AS n FROM hermes_runs WHERE fim IS NULL AND created > ? AND conv_id NOT IN (SELECT conv_id FROM hermes_trabalhos)').bind(Date.now() - 864e5).first();
  const f = saude?.readiness?.checks?.background_queues || {}, hermes = Math.max(Number(saude?.active_agents) || 0, Number(f.active_api_runs) || 0) + (Number(f.active_delegations) || 0);
  return { agentes: (results || []).map(t => t.titulo), respostas: r?.n || 0, hermes, livre: !results?.length && !r?.n && !hermes };
}
export async function pedirReinicio(env, { quando, confirmado = false, quem = 'dono' }, saude) {
  if (quando !== 'livre' && quando !== 'agora') throw new HttpError(400, 'bad_request', 'Quando: livre ou agora.');
  const r = await reinicio(env); if (r && ['esperando', 'reiniciando'].includes(r.fase) && !(r.fase === 'esperando' && quando === 'agora')) return r;
  const quemEsta = await trabalhando(env, saude);
  if (quando === 'agora' && !quemEsta.livre && !confirmado) throw new Confirme(['Isso corta quem está trabalhando.', quemEsta.agentes.length ? `Param no meio: ${quemEsta.agentes.join(', ')}. O que já fizeram fica guardado, e dá para continuar depois.` : 'Uma resposta está sendo escrita e para no meio.', 'Reiniciar agora']);
  await guardarKv(env, 'controle_reinicio', { fase: 'esperando', modo: quando, pediu: Date.now(), quem });
  return andarReinicio(env, async () => saude);
}
export async function desistirReinicio(env) {
  const r = await reinicio(env);
  if (r?.fase === 'reiniciando') throw new HttpError(409, 'tarde', 'Já está reiniciando.');
  await guardarKv(env, 'controle_reinicio', null);
  return { fase: 'nenhum' };
}
/** Um passo do reinício. Chamada pela tela enquanto ele olha e pela ronda de cada minuto. lerSaude devolve /health/detailed, ou null com o Hermes fora do ar. */
export async function andarReinicio(env, lerSaude) {
  const r = await reinicio(env); if (!r || !['esperando', 'reiniciando'].includes(r.fase)) return r || { fase: 'nenhum' };
  const passa = async novo => { // só um dos que olham ao mesmo tempo anda
    const vez = await env.DB.prepare("UPDATE kv SET v = ?, at = ? WHERE k = 'controle_reinicio' AND v = ?").bind(JSON.stringify(novo), Date.now(), JSON.stringify(r)).run();
    return vez.meta.changes ? novo : reinicio(env);
  };
  if (r.fase === 'esperando') {
    if (r.modo === 'livre') {
      const s = await lerSaude(), q = await trabalhando(env, s);
      // A conta do Hermes fica guardada em arquivo e pode ser velha. Se só ela segura, uma vez por minuto quem responde é ele: o reinício manso se recusa quando há trabalho de verdade (fase "ocupado").
      const soEle = q.hermes && !q.agentes.length && !q.respostas && Date.now() - Math.max(r.pediu, r.tentou || 0) > 60e3;
      if (!s || !(q.livre || soEle)) return { ...r, faltam: q };
    }
    const novo = { ...r, fase: 'reiniciando', comecou: Date.now(), tentou: Date.now() }, agora = await passa(novo);
    if (agora !== novo) return agora;
    try { await mao(env, 'POST', '/reiniciar', { agora: r.modo === 'agora' }); } catch (e) { await guardarKv(env, 'controle_reinicio', { ...novo, fase: 'falhou', fim: Date.now(), porque: e.message }); }
    return reinicio(env);
  }
  const m = await mao(env, 'GET', '/reinicio').catch(() => null), durou = Date.now() - r.comecou;
  if (m?.fase === 'ocupado') return passa({ ...r, fase: 'esperando', comecou: undefined });
  const ligado = env.hermesLigado?.()?.desde || 0;
  if ((m?.fase === 'voltou' || ligado > r.comecou) && await lerSaude()) {
    const fim = Date.now(), seg = Math.max(1, Math.round((fim - r.comecou) / 1000)), novo = { ...r, fase: 'voltou', fim, seg }, eu = await passa(novo);
    if (eu === novo) { await anotar(env, { tipo: 'reinicio', nome: 'Hermes reiniciado', para_txt: `voltou em ${seg} s`, quem: r.quem }); await marcarValeu(env); }
    return eu;
  }
  if (m?.fase === 'falhou' || durou > 5 * 60e3) return passa({ ...r, fase: 'falhou', fim: Date.now(), porque: 'O Hermes não voltou a responder.' });
  return { ...r, durou: Math.round(durou / 1000) };
}

/** Uma vez por minuto, sem ninguém olhando: nota o que mudou por fora, anda o reinício pedido e vence o que ficou sem resposta. */
export async function rondaControle(env, lerSaude) {
  if (!env.mao) return;
  await vencerPedidos(env); await notarPausa(env); await andarReinicio(env, lerSaude);
  const g = guardados.get(env), mudou = env.hermesMudou?.() || 0;
  if (mudou && g?.mudou !== mudou) await abrir(env); // só lê o arquivo quando ele mudou
  await marcarValeu(env);
}
