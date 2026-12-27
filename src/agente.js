// Minha Vida · ferramentas do Hermes para ler e mudar os dados do app.
// Só o computador do dono chega aqui: todas as rotas exigem o segredo AGENT_TOKEN (ver agenteRoute em hermes.js).
//
//   GET    /api/agente/resumo?dia=AAAA-MM-DD            resumo do dia (tarefas, compromissos, hábitos, contas, gastos do mês)
//   GET    /api/agente/dados/:mod?q=&de=&ate=&limite=&id=  lista itens (tasks, notes, events, habits, bills, tx, lembretes)
//   POST   /api/agente/dados/:mod                       cria um item
//   PATCH  /api/agente/dados/:mod/:id                   muda campos de um item
//   DELETE /api/agente/dados/:mod/:id                   apaga um item
//   POST   /api/agente/dados/habits/:id/marcar          {dia?, valor?, desmarcar?}
//   POST   /api/agente/dados/bills/:id/pago             {mes?, pago?}
//   GET    /api/agente/agenda?de=&ate=                  Google Agenda (se conectada)
//   POST   /api/agente/agenda                           cria evento {titulo, inicio, fim?, dia_inteiro?, descricao?, local?, agenda?, repete?, aviso?}
//   *      /api/agente/vr...                            o VR (src/vr.js)
//   GET    /api/agente/historico                        últimas mudanças feitas pelo Hermes
//   POST   /api/agente/desfazer/:n                      desfaz uma mudança do histórico
//
// Toda mudança passa por casDoc (compare-and-swap no rev): o app de cada aparelho recebe a versão nova
// e junta com o que tiver de local, como faz com a sincronização do banco. Cada mudança fica em agente_log
// com o antes e o depois, para o app mostrar e para poder desfazer.
import { HttpError } from './http.js';
import { casDoc, readDoc } from './store.js';
import { CATS } from './shared/categorias.ts';
import { vrRoute } from './vr.js';
import { ocorrencias } from './shared/compromissos.ts';
import { contasFixas, moraEmBills, mudarPreco, somaMes, venceNoMes } from './shared/contas.ts';

const TZ = 'America/Sao_Paulo';
const MODS = ['tasks', 'notes', 'events', 'habits', 'bills', 'tx', 'lembretes'];
const NOMES = { tasks: 'tarefa', notes: 'nota', events: 'compromisso', habits: 'hábito', bills: 'conta fixa', tx: 'lançamento', lembretes: 'lembrete', vr: 'gasto no VR' };
const DATA = /^\d{4}-\d{2}-\d{2}$/, MES = /^\d{4}-\d{2}$/, HORA = /^([01]\d|2[0-3]):[0-5]\d$/;
const ID = /^[A-Za-z0-9_.:-]{1,80}$/;
const LOG_MAX = 500;
const NATUREZA = { varia: 'v', eventual: 'e', fora: 'x' };

const str = (v, max) => String(v ?? '').slice(0, max);
const json = (o, status = 200) => new Response(JSON.stringify(o), { status, headers: { 'content-type': 'application/json; charset=utf-8', 'cache-control': 'no-store' } });
const uid = () => Date.now().toString(36) + Math.random().toString(36).slice(2, 8);
export function hoje(d = new Date()) {
  return new Intl.DateTimeFormat('en-CA', { timeZone: TZ, year: 'numeric', month: '2-digit', day: '2-digit' }).format(d);
}
const somaDias = (dia, n) => new Date(Date.parse(dia + 'T12:00:00Z') + n * 864e5).toISOString().slice(0, 10);
const bool = v => v === true || v === 1 || v === '1' || v === 'true';
function data(v, campo, obrig = false) {
  if (v == null || v === '') { if (obrig) throw new HttpError(400, 'bad_request', `Falta ${campo} (AAAA-MM-DD).`); return ''; }
  if (!DATA.test(String(v)) || !Number.isFinite(Date.parse(v + 'T12:00:00Z'))) throw new HttpError(400, 'bad_request', `${campo} inválida: use AAAA-MM-DD.`);
  return String(v);
}
function valor(v) {
  const n = Math.round(Number(String(v).replace(',', '.')) * 100) / 100;
  if (!Number.isFinite(n) || n <= 0 || n > 1e9) throw new HttpError(400, 'bad_request', 'Valor inválido: use um número positivo.');
  return n;
}
function categoria(v, padrao) {
  if (v == null || v === '') { if (padrao) return padrao; throw new HttpError(400, 'bad_request', 'Falta a categoria.'); }
  const c = CATS.find(x => x.toLowerCase() === String(v).trim().toLowerCase());
  if (!c) throw new HttpError(400, 'bad_request', 'Categoria inválida. Use uma de: ' + CATS.join(', ') + '.');
  return c;
}

/* ---------- validação por módulo ----------
   aplicar(mod, campos, atual) devolve o item novo (criar quando atual == null). Só campos conhecidos entram. */
function aplicar(mod, c, atual, doc) {
  const it = atual ? { ...atual } : { id: uid() };
  const tem = k => Object.prototype.hasOwnProperty.call(c, k);
  if (mod === 'tasks') {
    if (!atual || tem('titulo')) { it.title = str(c.titulo, 300).trim(); if (!it.title) throw new HttpError(400, 'bad_request', 'Falta o título da tarefa.'); }
    if (!atual || tem('prazo')) it.due = data(c.prazo, 'prazo');
    if (!atual || tem('prioridade')) { const p = Number(c.prioridade ?? 2); if (![1, 2, 3].includes(p)) throw new HttpError(400, 'bad_request', 'Prioridade: 1 alta, 2 média, 3 baixa.'); it.prio = p; }
    if (!atual || tem('feita')) it.done = bool(c.feita);
  } else if (mod === 'notes') {
    if (!atual || tem('titulo')) it.title = str(c.titulo, 200).trim();
    if (!atual || tem('texto')) it.body = str(c.texto, 20000);
    if (!it.title && !it.body) throw new HttpError(400, 'bad_request', 'A nota precisa de título ou texto.');
    if (!atual || tem('fixada')) it.pinned = bool(c.fixada);
    if (tem('grupo')) {
      const g = (doc && Array.isArray(doc.groups) ? doc.groups : []).find(x => x.id === c.grupo || String(x.name).toLowerCase() === String(c.grupo).toLowerCase());
      if (c.grupo && !g) throw new HttpError(400, 'bad_request', 'Grupo de notas não encontrado.');
      if (g) it.grp = g.id; else delete it.grp;
    }
    it.updated = Date.now();
  } else if (mod === 'events') {
    if (!atual || tem('titulo')) { it.title = str(c.titulo, 300).trim(); if (!it.title) throw new HttpError(400, 'bad_request', 'Falta o título do compromisso.'); }
    if (!atual || tem('dia')) it.date = data(c.dia, 'dia', true);
    if (!atual || tem('hora')) { const h = str(c.hora, 5); if (h && !HORA.test(h)) throw new HttpError(400, 'bad_request', 'Hora inválida: use HH:MM.'); it.time = h; }
    if (!atual || tem('nota')) it.note = str(c.nota, 4000);
  } else if (mod === 'lembretes') {
    if (!atual || tem('titulo')) { it.title = str(c.titulo, 300).trim(); if (!it.title) throw new HttpError(400, 'bad_request', 'Falta o título do lembrete.'); }
    if (!atual || tem('dia')) it.date = data(c.dia, 'dia') || hoje();
    if (!atual || tem('hora')) { const h = str(c.hora, 5); if (h && !HORA.test(h)) throw new HttpError(400, 'bad_request', 'Hora inválida: use HH:MM.'); if (h) it.time = h; else delete it.time; }
    if (!atual) it.criado = Date.now();
    if (tem('feito')) { if (bool(c.feito)) it.done = Date.now(); else delete it.done; }
  } else if (mod === 'habits') {
    if (!atual || tem('nome')) { it.name = str(c.nome, 120).trim(); if (!it.name) throw new HttpError(400, 'bad_request', 'Falta o nome do hábito.'); }
    if (!atual) { it.log = {}; it.freq = 'd'; it.start = hoje(); }
    if (tem('meta')) { const g = Number(c.meta); if (c.meta == null || c.meta === '') delete it.goal; else if (Number.isFinite(g) && g > 0 && g < 1e5) it.goal = g; else throw new HttpError(400, 'bad_request', 'Meta inválida.'); }
    if (tem('unidade')) it.unit = str(c.unidade, 30);
    if (tem('periodo')) { if (!['m', 't', 'n', ''].includes(c.periodo)) throw new HttpError(400, 'bad_request', 'Período: m, t ou n.'); if (c.periodo) it.part = c.periodo; else delete it.part; }
    if (tem('arquivado')) it.arch = bool(c.arquivado);
  } else if (mod === 'bills') {
    if (!atual || tem('nome')) { it.name = str(c.nome, 120).trim(); if (!it.name) throw new HttpError(400, 'bad_request', 'Falta o nome da conta.'); }
    if (!atual) it.amount = valor(c.valor); else if (tem('valor')) Object.assign(it, mudarPreco(it, valor(c.valor), hoje().slice(0, 7), somaMes(hoje().slice(0, 7), -12)));
    if (!atual || tem('dia')) { const d = Number(c.dia); if (!Number.isInteger(d) || d < 1 || d > 31) throw new HttpError(400, 'bad_request', 'Dia de vencimento: 1 a 31.'); it.day = d; }
    if (!atual || tem('categoria')) it.cat = categoria(c.categoria, 'Contas');
    if (!atual) it.paid = {};
    if (tem('cada')) { if (!['mes', 'ano'].includes(c.cada)) throw new HttpError(400, 'bad_request', 'cada: mes ou ano.'); if (c.cada === 'ano') it.cada = 'ano'; else { delete it.cada; delete it.quando; } }
    if (tem('quando')) { const q = Number(c.quando); if (!Number.isInteger(q) || q < 1 || q > 12) throw new HttpError(400, 'bad_request', 'quando: o mês da cobrança anual, de 1 a 12.'); it.quando = q; }
    if (tem('parcelas')) {
      const n = Number(c.parcelas), de = String(c.primeira || it.desde || hoje().slice(0, 7));
      if (!Number.isInteger(n) || n < 2 || n > 99 || !MES.test(de)) throw new HttpError(400, 'bad_request', 'parcelas: 2 a 99; primeira: o mês da primeira, AAAA-MM.');
      it.parcelas = n; it.desde = de; it.ate = somaMes(de, n - 1);
    }
    if (tem('cancelada')) { if (bool(c.cancelada)) it.ate = somaMes(hoje().slice(0, 7), -1); else if (it.parcelas) it.ate = somaMes(it.desde, it.parcelas - 1); else delete it.ate; }
  } else if (mod === 'tx') {
    if (atual && atual.imp && Object.keys(c).some(k => !['categoria', 'natureza', 'so_este'].includes(k))) throw new HttpError(400, 'bad_request', 'Lançamento que veio do banco: só a categoria e a natureza podem mudar.');
    if (!atual || tem('tipo')) { const t = c.tipo === 'entrada' || c.tipo === 'in' ? 'in' : c.tipo === 'saida' || c.tipo === 'saída' || c.tipo === 'out' ? 'out' : null; if (!t) throw new HttpError(400, 'bad_request', 'Tipo: entrada ou saida.'); it.type = t; }
    if (!atual || tem('descricao')) { it.desc = str(c.descricao, 200).trim(); if (!it.desc) throw new HttpError(400, 'bad_request', 'Falta a descrição.'); }
    if (!atual || tem('valor')) it.amount = valor(c.valor);
    if (!atual || tem('categoria')) { it.cat = categoria(c.categoria, 'Outros'); if (atual) it.man = 1; }
    if (!atual || tem('dia')) it.date = data(c.dia, 'dia', true);
    if (tem('natureza')) { // vale para os parecidos, a não ser que venha so_este
      const n = NATUREZA[String(c.natureza).toLowerCase()];
      if (!n) throw new HttpError(400, 'bad_request', 'natureza: varia (se repete), eventual (foi uma vez) ou fora (não é gasto).');
      it.nat = n; it.natem = Date.now(); if (bool(c.so_este)) it.natso = 1; else delete it.natso;
    }
  }
  return it;
}

// Forma de saída: os mesmos campos em português que a entrada aceita, mais o id.
export function mostrar(mod, it, completo = false) {
  if (!it) return null;
  if (mod === 'tasks') return { id: it.id, titulo: it.title, prazo: it.due || '', prioridade: it.prio || 2, feita: !!it.done };
  if (mod === 'notes') { const b = String(it.body || ''); return { id: it.id, titulo: it.title || '', texto: completo || b.length <= 600 ? b : b.slice(0, 600) + '…', fixada: !!it.pinned, grupo: it.grp || null, atualizada: it.updated || null }; }
  if (mod === 'events') return { id: it.id, titulo: it.title, dia: it.date, hora: it.time || '', nota: it.note || '' };
  if (mod === 'lembretes') return { id: it.id, titulo: it.title, dia: it.date, hora: it.time || '', feito: !!it.done };
  if (mod === 'habits') { const dia = hoje(); return { id: it.id, nome: it.name, meta: it.goal || null, unidade: it.unit || '', periodo: it.part || '', arquivado: !!it.arch, hoje: it.log ? it.log[dia] ?? null : null, ultimos7: Array.from({ length: 7 }, (_, i) => somaDias(dia, -i)).filter(d => it.log && it.log[d]).length }; }
  if (mod === 'bills') return { id: it.id, nome: it.name, valor: it.amount, dia: it.day, categoria: it.cat, pagas: Object.keys(it.paid || {}).filter(k => it.paid[k]).sort().slice(-6),
    ...(it.cada === 'ano' ? { cada: 'ano', quando: it.quando || null } : {}), ...(it.parcelas ? { parcelas: it.parcelas, primeira: it.desde, ultima: it.ate } : it.ate ? { cancelada: true, ultimo_mes: it.ate } : {}), ...(it.hist ? { precos_antigos: it.hist } : {}) };
  if (mod === 'tx') return { id: it.id, tipo: it.type === 'in' ? 'entrada' : 'saida', descricao: it.desc, valor: it.amount, categoria: it.cat, dia: it.date, banco: it.bank || null, do_banco: !!it.imp, ...(it.nat ? { natureza: Object.keys(NATUREZA).find(k => NATUREZA[k] === it.nat) || it.nat } : {}) };
  return it;
}

/* ---------- histórico das mudanças ---------- */
async function registrar(env, mod, itemId, acao, antes, depois) {
  const r = await env.DB.prepare('INSERT INTO agente_log (at, mod, item_id, acao, antes, depois) VALUES (?, ?, ?, ?, ?, ?) RETURNING n')
    .bind(Date.now(), mod, String(itemId), acao, antes ? JSON.stringify(antes) : null, depois ? JSON.stringify(depois) : null).first();
  await env.DB.prepare('DELETE FROM agente_log WHERE n <= (SELECT MAX(n) FROM agente_log) - ?').bind(LOG_MAX).run();
  return r ? r.n : null;
}

export function resumoMudanca(row) {
  const parse = s => { try { return s ? JSON.parse(s) : null; } catch { return null; } };
  const antes = parse(row.antes), depois = parse(row.depois);
  const it = depois || antes || {};
  const titulo = it.title || it.name || it.desc || (row.mod === 'vr' ? 'Ajustes do VR' : '');
  return { n: row.n, em: row.at, modulo: row.mod, tipo: NOMES[row.mod] || row.mod, acao: row.acao, item: row.item_id, titulo: str(titulo, 120), desfeita: !!row.desfeito };
}

export async function ultimasMudancas(env, desde = 0, limite = 30) {
  const { results } = await env.DB.prepare('SELECT n, at, mod, item_id, acao, antes, depois, desfeito FROM agente_log WHERE at > ? ORDER BY n DESC LIMIT ?').bind(Number(desde) || 0, Math.min(100, limite)).all();
  return (results || []).map(resumoMudanca);
}

/* ---------- gravação ---------- */
async function mudar(env, mod, fn) {
  let saida = null;
  const r = await casDoc(env, mod, cur => {
    const doc = cur && typeof cur === 'object' ? { ...cur, items: Array.isArray(cur.items) ? [...cur.items] : [] } : { items: [] };
    saida = fn(doc);
    if (!saida) return null;
    doc.at = Date.now();
    return doc;
  });
  if (!r.changed || !saida) return saida;
  saida.n = await registrar(env, mod, saida.id, saida.acao, saida.antes, saida.depois);
  return saida;
}

async function itens(env, mod) {
  const r = await readDoc(env, mod);
  const doc = r && r.doc && typeof r.doc === 'object' ? r.doc : { items: [] };
  const l = (Array.isArray(doc.items) ? doc.items : []).filter(x => x && !x.ex);
  return { doc, lista: mod === 'bills' ? contasFixas(l, (await itens(env, 'fixos')).lista) : l };
}

/** Uma conta fixa mora em bills ou em fixos (shared/contas.ts). fn recebe como ela está e devolve como fica; null apaga. Grava no lugar certo antes de tirar do outro. */
async function mudarConta(env, id, acao, fn) {
  const ler = async mod => ((await readDoc(env, mod))?.doc?.items || []).find(x => x && String(x.id) === id) || null;
  const antes = await ler('fixos') || await ler('bills'); let depois = fn(antes);
  if (antes === depois || (antes && depois && JSON.stringify(antes) === JSON.stringify(depois))) return null;
  const tirar = mod => casDoc(env, mod, cur => cur?.items?.some(x => String(x?.id) === id) ? { ...cur, items: cur.items.filter(x => String(x?.id) !== id), at: Date.now() } : null);
  if (depois) {
    const casa = moraEmBills(depois) ? 'bills' : 'fixos';
    await casDoc(env, casa, cur => {
      const l = Array.isArray(cur?.items) ? cur.items : [], i = l.findIndex(x => String(x?.id) === id);
      if (i >= 0 && antes && JSON.stringify(l[i]) !== JSON.stringify(antes)) { const de_novo = fn(l[i]); if (de_novo && moraEmBills(de_novo) === moraEmBills(depois)) depois = de_novo; } // o app mexeu nela agora
      return { ...(cur || {}), items: i < 0 ? [...l, depois] : l.map((x, k) => k === i ? depois : x), at: Date.now() };
    });
    await tirar(casa === 'bills' ? 'fixos' : 'bills');
  } else { await tirar('bills'); await tirar('fixos'); }
  return { id, acao, antes, depois, n: await registrar(env, 'bills', id, acao, antes, depois) };
}

function corpoJson(req) {
  return req.text().then(t => {
    if (t.length > 64 * 1024) throw new HttpError(413, 'too_large', 'Grande demais.');
    try { const o = t ? JSON.parse(t) : {}; if (o && typeof o === 'object' && !Array.isArray(o)) return o; } catch { /* cai abaixo */ }
    throw new HttpError(400, 'bad_request', 'JSON inválido.');
  });
}

/* ---------- resumo do dia ---------- */
async function resumo(env, dia) {
  const [t, e, h, b, x, l] = await Promise.all(['tasks', 'events', 'habits', 'bills', 'tx', 'lembretes'].map(m => itens(env, m)));
  const semana = somaDias(dia, 7), mes = dia.slice(0, 7);
  const abertas = t.lista.filter(i => !i.done);
  const ativos = h.lista.filter(i => !i.arch);
  const doMes = x.lista.filter(i => String(i.date || '').startsWith(mes) && i.cat !== 'Transferências');
  const porCat = {};
  for (const i of doMes) if (i.type === 'out') porCat[i.cat || 'Outros'] = Math.round(((porCat[i.cat || 'Outros'] || 0) + Number(i.amount || 0)) * 100) / 100;
  const soma = tipo => Math.round(doMes.filter(i => i.type === tipo).reduce((s, i) => s + Number(i.amount || 0), 0) * 100) / 100;
  return {
    dia,
    tarefas: {
      atrasadas: abertas.filter(i => i.due && i.due < dia).map(i => mostrar('tasks', i)),
      hoje: abertas.filter(i => i.due === dia).map(i => mostrar('tasks', i)),
      proximos_7_dias: abertas.filter(i => i.due > dia && i.due <= semana).map(i => mostrar('tasks', i)),
      sem_prazo: abertas.filter(i => !i.due).length,
    },
    lembretes: l.lista.filter(i => !i.done && i.date <= semana).sort((a, b) => (a.date + (a.time || '')).localeCompare(b.date + (b.time || ''))).map(i => mostrar('lembretes', i)),
    compromissos_do_app: e.lista.flatMap(i => ocorrencias(i, dia, semana)).sort((a, b) => (a.date + a.time).localeCompare(b.date + b.time)).map(i => mostrar('events', i)),
    habitos: ativos.map(i => mostrar('habits', i)),
    contas_fixas_do_mes: b.lista.filter(i => venceNoMes(i, mes)).map(i => ({ ...mostrar('bills', i), paga_neste_mes: !!(i.paid && i.paid[mes]), vence: `${mes}-${String(Math.min(i.day || 1, 28)).padStart(2, '0')}` })),
    financas_do_mes: { mes, entradas: soma('in'), saidas: soma('out'), gastos_por_categoria: porCat },
    obs: 'Eventos do Google Agenda: use GET /api/agente/agenda.',
  };
}

/* ---------- rotas ---------- */
export async function agenteDados(req, env, url, extras = {}) {
  const m = req.method, p = url.pathname, q = url.searchParams;

  if (p === '/api/agente/resumo' && m === 'GET') return json(await resumo(env, data(q.get('dia'), 'dia') || hoje()));

  if (p === '/api/agente/historico' && m === 'GET') return json({ mudancas: await ultimasMudancas(env, 0, Number(q.get('limite')) || 30) });

  let r = p.match(/^\/api\/agente\/desfazer\/(\d{1,12})$/);
  if (r && m === 'POST') {
    const row = await env.DB.prepare('SELECT n, mod, item_id, acao, antes, depois, desfeito FROM agente_log WHERE n = ?').bind(Number(r[1])).first();
    if (!row) throw new HttpError(404, 'not_found', 'Mudança não encontrada.');
    // Evento do Google não está nos documentos do app: desfazer é apagar lá o que o agente criou. Vale tentar mesmo
    // se já constar como desfeito, porque versões antigas marcavam sem apagar.
    if (row.mod === 'gcal') {
      const onde = JSON.parse(row.depois || '{}').agenda; // sem agenda guardada, é de antes de haver várias: a principal
      if (row.acao !== 'criar' || !(onde ? extras.agendaNova : extras.gcalTool)) throw new HttpError(409, 'conflict', 'Essa mudança não pode ser desfeita por aqui.');
      try { await (onde ? extras.agendaNova(env, 'apagar', { op: 'desfazer-' + row.n, agenda: onde, id: row.item_id }) : extras.gcalTool(env, 'delete_event', { eventId: row.item_id })); }
      catch (e) { if (row.desfeito) throw new HttpError(409, 'conflict', 'Essa mudança já foi desfeita.'); throw e; }
      await env.DB.prepare('UPDATE agente_log SET desfeito = 1 WHERE n = ?').bind(row.n).run();
      return json({ ok: true, n: row.n });
    }
    if (row.desfeito) throw new HttpError(409, 'conflict', 'Essa mudança já foi desfeita.');
    const antes = row.antes ? JSON.parse(row.antes) : null;
    const s = row.mod === 'bills' ? await mudarConta(env, row.item_id, 'desfazer', () => antes) : await mudar(env, row.mod, doc => {
      const i = doc.items.findIndex(x => x && String(x.id) === row.item_id);
      const atual = i >= 0 ? doc.items[i] : null;
      if (antes) { if (i >= 0) doc.items[i] = antes; else doc.items.push(antes); }
      else if (i >= 0) doc.items.splice(i, 1);
      else return null;
      return { id: row.item_id, acao: 'desfazer', antes: atual, depois: antes };
    });
    await env.DB.prepare('UPDATE agente_log SET desfeito = 1 WHERE n = ?').bind(row.n).run();
    return json({ ok: true, n: s && s.n });
  }

  if (p === '/api/agente/vr' || p.startsWith('/api/agente/vr/')) return vrRoute(req, env, url, { mudar, corpoJson, uid, hoje });

  if (p === '/api/agente/agenda') {
    if (!extras.agendaNova) throw new HttpError(501, 'not_configured', 'Agenda indisponível.');
    const { agendas } = await extras.agendaNova(env, 'agendas'), nome = Object.fromEntries(agendas.map(a => [a.id, a.nome]));
    const aj = (await itens(env, 'ajustes')).lista.find(x => x.id === 'agenda') || {};
    if (m === 'GET') {
      const de = data(q.get('de'), 'de') || hoje(), ate = data(q.get('ate'), 'ate') || somaDias(de, 7);
      const j = await extras.agendaNova(env, 'eventos', { de, ate, agendas: agendas.map(a => a.id).filter(id => !aj.ocultas?.[id]) });
      const iso = (d, h) => h ? `${d}T${h}:00-03:00` : d;
      return json({ eventos: j.eventos.map(e => ({ id: e.id, titulo: e.titulo, inicio: iso(e.dia, e.hora), fim: iso(e.diaFim, e.fim), local: e.local, agenda: nome[e.agenda] || '', ...(e.repete ? { repete: true } : {}), ...(e.organizo ? {} : { organizador: e.organizador }) })), ...(j.falhas.length ? { agendas_que_falharam: j.falhas.map(f => nome[f.agenda]) } : {}) });
    }
    if (m === 'POST') {
      const c = await corpoJson(req), titulo = str(c.titulo, 300).trim(), ini = String(c.inicio || ''), fim = String(c.fim || ''), inteiro = bool(c.dia_inteiro) || ini.length === 10;
      if (!titulo || !ini) throw new HttpError(400, 'bad_request', 'Falta titulo e inicio (AAAA-MM-DDTHH:MM, ou AAAA-MM-DD com dia_inteiro).');
      const alvo = c.agenda ? agendas.find(a => a.escreve && (a.id === c.agenda || a.nome.toLowerCase() === String(c.agenda).trim().toLowerCase())) : agendas.find(a => a.escreve && a.id === aj.padrao) || agendas.find(a => a.principal);
      if (!alvo) throw new HttpError(400, 'bad_request', 'Agenda não encontrada. Use uma de: ' + agendas.filter(a => a.escreve).map(a => a.nome).join(', ') + '.');
      const id = 'mv' + Array.from(crypto.getRandomValues(new Uint8Array(20)), b => (b & 31).toString(32)).join(''), dia = ini.slice(0, 10);
      // no jeito antigo, o fim de um dia inteiro era o dia seguinte; aqui é o último dia, e quem mandar só a data vale como está
      await extras.agendaNova(env, 'criar', { op: 'rami-' + id, id, agenda: alvo.id, titulo, dia, hora: inteiro ? '' : ini.slice(11, 16), fim: inteiro ? '' : fim.slice(11, 16), diaFim: fim ? (inteiro && fim.length > 10 && fim.slice(0, 10) > dia ? somaDias(fim.slice(0, 10), -1) : fim.slice(0, 10)) : dia,
        ...(c.descricao ? { nota: str(c.descricao, 8000) } : {}), ...(c.local ? { local: str(c.local, 500) } : {}), ...(c.repete ? { repete: c.repete } : {}), ...(c.aviso != null ? { avisos: (Array.isArray(c.aviso) ? c.aviso : [c.aviso]).map(Number) } : {}) });
      const n = await registrar(env, 'gcal', id, 'criar', null, { title: titulo, date: dia, agenda: alvo.id });
      return json({ ok: true, id, agenda: alvo.nome, n }, 201);
    }
  }

  r = p.match(/^\/api\/agente\/dados\/([a-z]+)(?:\/([^/]+))?(?:\/(marcar|pago))?$/);
  if (!r) throw new HttpError(404, 'not_found', 'Rota desconhecida.');
  const [, mod, id, acao] = r;
  if (!MODS.includes(mod)) throw new HttpError(400, 'bad_request', 'Módulo inválido. Use: ' + MODS.join(', ') + '.');
  if (id && !ID.test(id)) throw new HttpError(400, 'bad_request', 'Id inválido.');

  if (m === 'GET' && !id) {
    const { doc, lista } = await itens(env, mod);
    const quer = q.get('id');
    if (quer) { const it = lista.find(i => String(i.id) === quer); if (!it) throw new HttpError(404, 'not_found', 'Item não encontrado.'); return json({ item: mostrar(mod, it, true) }); }
    const busca = (q.get('q') || '').toLowerCase(), de = data(q.get('de'), 'de'), ate = data(q.get('ate'), 'ate');
    const limite = Math.min(500, Math.max(1, Number(q.get('limite')) || 100));
    let l = lista;
    if (busca) l = l.filter(i => JSON.stringify([i.title, i.name, i.desc, i.body, i.note, i.cat]).toLowerCase().includes(busca));
    if (de || ate) l = l.filter(i => { const d = i.date || i.due || ''; return d && (!de || d >= de) && (!ate || d <= ate); });
    if (mod === 'tx' || mod === 'events' || mod === 'lembretes') l = [...l].sort((a, b) => String(b.date).localeCompare(String(a.date)));
    if (mod === 'notes') l = [...l].sort((a, b) => (b.pinned - a.pinned) || ((b.updated || 0) - (a.updated || 0)));
    const extra = mod === 'notes' ? { grupos: (doc.groups || []).map(g => ({ id: g.id, nome: g.name })) } : mod === 'tx' || mod === 'bills' ? { categorias: CATS } : {};
    return json({ total: l.length, itens: l.slice(0, limite).map(i => mostrar(mod, i)), ...extra });
  }

  if (m === 'POST' && !id) {
    const c = await corpoJson(req);
    let doc0 = null;
    if (mod === 'bills') { const novo = aplicar(mod, c, null), s = await mudarConta(env, novo.id, 'criar', () => novo); return json({ ok: true, item: mostrar(mod, s.depois), n: s.n }, 201); }
    if (mod === 'notes') doc0 = (await itens(env, 'notes')).doc;
    const s = await mudar(env, mod, doc => {
      const novo = aplicar(mod, c, null, doc0 || doc);
      doc.items.push(novo);
      return { id: novo.id, acao: 'criar', antes: null, depois: novo };
    });
    return json({ ok: true, item: mostrar(mod, s.depois), n: s.n }, 201);
  }

  if (!id) throw new HttpError(405, 'bad_request', 'Método não aceito.');

  if (m === 'POST' && acao === 'marcar' && mod === 'habits') {
    const c = await corpoJson(req);
    const dia = data(c.dia, 'dia') || hoje();
    const s = await mudar(env, mod, doc => {
      const i = doc.items.findIndex(x => x && String(x.id) === id);
      if (i < 0) throw new HttpError(404, 'not_found', 'Hábito não encontrado.');
      const antes = doc.items[i], it = { ...antes, log: { ...(antes.log || {}) } };
      if (bool(c.desmarcar)) delete it.log[dia];
      else if (c.valor != null && c.valor !== '') { const v = Number(c.valor); if (!Number.isFinite(v) || v <= 0) throw new HttpError(400, 'bad_request', 'Quantidade inválida.'); it.log[dia] = v; }
      else it.log[dia] = true;
      doc.items[i] = it;
      return { id, acao: bool(c.desmarcar) ? 'desmarcar' : 'marcar', antes, depois: it };
    });
    return json({ ok: true, item: mostrar(mod, s.depois), n: s.n });
  }

  if (m === 'POST' && acao === 'pago' && mod === 'bills') {
    const c = await corpoJson(req);
    const mes = c.mes ? String(c.mes) : hoje().slice(0, 7);
    if (!MES.test(mes)) throw new HttpError(400, 'bad_request', 'Mês inválido: use AAAA-MM.');
    const pago = c.pago == null ? true : bool(c.pago);
    const s = await mudarConta(env, id, pago ? 'pagar' : 'despagar', antes => {
      if (!antes) throw new HttpError(404, 'not_found', 'Conta não encontrada.');
      const it = { ...antes, paid: { ...(antes.paid || {}) } };
      if (pago) it.paid[mes] = true; else delete it.paid[mes];
      return it;
    });
    return json({ ok: true, item: mostrar(mod, s ? s.depois : (await itens(env, mod)).lista.find(x => String(x.id) === id)), n: s && s.n });
  }

  if (acao) throw new HttpError(404, 'not_found', 'Rota desconhecida.');

  if (m === 'PATCH') {
    const c = await corpoJson(req);
    let doc0 = null;
    if (mod === 'notes') doc0 = (await itens(env, 'notes')).doc;
    const s = mod === 'bills' ? await mudarConta(env, id, 'editar', antes => { if (!antes) throw new HttpError(404, 'not_found', 'Conta não encontrada.'); return aplicar(mod, c, antes); }) : await mudar(env, mod, doc => {
      const i = doc.items.findIndex(x => x && String(x.id) === id);
      if (i < 0) throw new HttpError(404, 'not_found', `${NOMES[mod]} não encontrado(a).`);
      const antes = doc.items[i], it = aplicar(mod, c, antes, doc0 || doc);
      if (JSON.stringify(it) === JSON.stringify(antes)) return null;
      doc.items[i] = it;
      return { id, acao: 'editar', antes, depois: it };
    });
    return json({ ok: true, mudou: !!s, item: s ? mostrar(mod, s.depois) : null, n: s && s.n });
  }

  if (m === 'DELETE') {
    const s = mod === 'bills' ? await mudarConta(env, id, 'apagar', antes => { if (!antes) throw new HttpError(404, 'not_found', 'Conta não encontrada.'); return null; }) : await mudar(env, mod, doc => {
      const i = doc.items.findIndex(x => x && String(x.id) === id);
      if (i < 0) throw new HttpError(404, 'not_found', `${NOMES[mod]} não encontrado(a).`);
      if (mod === 'tx' && doc.items[i].imp) throw new HttpError(400, 'bad_request', 'Lançamento que veio do banco não pode ser apagado por aqui: apague pelo app (assim ele não volta na próxima sincronização).');
      const [antes] = doc.items.splice(i, 1);
      return { id, acao: 'apagar', antes, depois: null };
    });
    return json({ ok: true, n: s.n });
  }

  throw new HttpError(405, 'bad_request', 'Método não aceito.');
}
