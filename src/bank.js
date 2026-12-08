// Minha Vida · banco no servidor.
// Busca na Pluggy (somente leitura: contas, lançamentos, faturas e investimentos), categoriza
// e grava nos seus dados (docs 'tx' e 'bank'). Roda quando você pede, a cada poucas horas
// (agendado) e quando a Pluggy avisa que tem novidade.
import { HttpError } from './http.js';

const DAY = 864e5;
export const TRANSF = 'Transferências';
const EXT_TIMEOUT = 15000; // nenhuma chamada à Pluggy segura a execução mais que isso

/* ---------- Pluggy ---------- */
let pkey = null, pkeyAt = 0;
export function pcfg(env) {
  const c = { id: env.PLUGGY_CLIENT_ID, secret: env.PLUGGY_CLIENT_SECRET, items: String(env.PLUGGY_ITEM_IDS || '').split(/[,\s]+/).filter(Boolean), api: (env.PLUGGY_API || 'https://api.pluggy.ai').replace(/\/$/, '') };
  if (!c.id || !c.secret || !c.items.length) throw new HttpError(400, 'not_configured', 'O banco ainda não foi configurado no servidor.');
  return c;
}
// As chamadas vão em paralelo: quem chega enquanto a chave está sendo pedida espera o mesmo pedido
let pkeyP = null;
function chave(c) {
  if (pkey && Date.now() - pkeyAt <= 90 * 60e3) return pkey;
  if (!pkeyP) pkeyP = (async () => {
    const r = await fetch(c.api + '/auth', { method: 'POST', headers: { 'content-type': 'application/json' }, body: JSON.stringify({ clientId: c.id, clientSecret: c.secret }), signal: AbortSignal.timeout(EXT_TIMEOUT) });
    if (!r.ok) throw new HttpError(502, 'tool_error', r.status === 401 || r.status === 403 ? 'A Pluggy recusou as credenciais do servidor.' : `A Pluggy respondeu ${r.status} ao entrar.`);
    pkey = (await r.json()).apiKey; pkeyAt = Date.now();
    return pkey;
  })().finally(() => { pkeyP = null; });
  return pkeyP;
}
async function pluggy(path, c, retried) {
  const k = await chave(c);
  const r = await fetch(c.api + path, { headers: { 'X-API-KEY': k }, signal: AbortSignal.timeout(EXT_TIMEOUT) });
  if (r.status === 401 && !retried) { if (pkey === k) pkey = null; return pluggy(path, c, true); }
  if (r.status === 404) throw new HttpError(502, 'tool_error', 'A Pluggy não achou ' + path.split('?')[0] + '. Confira os ids das conexões.');
  if (!r.ok) throw new HttpError(502, 'tool_error', `A Pluggy respondeu ${r.status} em ${path.split('?')[0]}.`);
  return r.json();
}
const num = v => (typeof v === 'number' && isFinite(v) ? v : null);
const str = (v, max) => String(v ?? '').slice(0, max);
const day = d => d.toISOString().slice(0, 10);
const addDays = (s, n) => day(new Date(Date.parse(s + 'T12:00:00Z') + n * DAY));
// Dia no horário de Brasília (sem horário de verão desde 2019: sempre UTC−3). Conta simples, sem Intl, para gastar pouco processamento.
function localDay(iso) {
  const s = String(iso || '');
  if (!/T/.test(s) || /T00:00:00(\.0+)?Z$/.test(s)) return s.slice(0, 10);
  const t = Date.parse(s);
  return isNaN(t) ? s.slice(0, 10) : new Date(t - 3 * 3600e3).toISOString().slice(0, 10);
}
const isoDay = v => (/^\d{4}-\d{2}-\d{2}/.test(String(v || '')) ? String(v).slice(0, 10) : '');
const uid = () => Date.now().toString(36) + Math.random().toString(36).slice(2, 7);

// Estado de cada conexão na Pluggy. A "marca" muda quando a Pluggy buscou dados novos no banco (ou deu erro).
async function itens(c) {
  return Promise.all(c.items.map(async itemId => ({ itemId, item: await pluggy('/items/' + encodeURIComponent(itemId), c) })));
}
const marca = item => [item.lastUpdatedAt || '', item.status || '', item.error?.code || ''].join('|');

export async function contas(c, prontos) {
  const out = [], conexoes = [], todos = prontos || await itens(c);
  const accs = await Promise.all(todos.map(({ itemId }) => pluggy('/accounts?itemId=' + encodeURIComponent(itemId), c)));
  for (const [i, { item }] of todos.entries()) {
    const conector = item.connector?.name || '';
    const banco = /meu ?pluggy/i.test(conector) ? '' : conector;
    conexoes.push({ banco: str(banco || conector, 40), status: item.status || '', erro: str(item.error?.message, 160), atualizadoEm: item.lastUpdatedAt || null, proxima: item.nextAutoSyncAt || null });
    const acc = accs[i];
    for (const a of acc.results || []) {
      out.push({
        id: a.id, banco: str(banco, 40),
        nome: str(a.marketingName || a.name || a.subtype || 'Conta', 60),
        tipo: a.type === 'CREDIT' ? 'cartao' : 'conta',
        final: String(a.number || '').replace(/\D/g, '').slice(-4),
        saldo: num(a.balance),
        limite: num(a.creditData?.creditLimit),
        disponivel: num(a.creditData?.availableCreditLimit),
        vencimento: isoDay(a.creditData?.balanceDueDate),
        fechamento: isoDay(a.creditData?.balanceCloseDate),
      });
    }
  }
  const vistos = {};
  for (const a of out) { const k = a.nome + '|' + a.final; vistos[k] = (vistos[k] || 0) + 1; if (vistos[k] > 1) a.nome += ` (${vistos[k]})`; }
  return { conexoes, contas: out };
}

async function lancamentos(c, lista, desde, ate) {
  // contas em paralelo (cada uma pagina em sequência): o tempo total vira o da conta mais lenta, não a soma
  const porConta = await Promise.all(lista.map(async conta => {
    const out = [];
    let after = '';
    for (let page = 0; page < 25; page++) {
      const r = await pluggy(`/v2/transactions?accountId=${encodeURIComponent(conta.id)}&dateFrom=${desde}&dateTo=${ate}` + (after ? '&after=' + encodeURIComponent(after) : ''), c);
      for (const t of r.results || []) {
        if (t.status && t.status !== 'POSTED') continue;
        const v = Math.abs(Number(t.amountInAccountCurrency ?? t.amount) || 0);
        if (!v || !t.id) continue;
        const cc = t.creditCardMetadata || {};
        const parc = cc.totalInstallments > 1 ? ` (${cc.installmentNumber}/${cc.totalInstallments})` : '';
        let desc = String(t.description || t.descriptionRaw || 'Sem descrição').trim();
        const pd = t.paymentData, quem = t.type === 'DEBIT' ? pd?.receiver?.name : pd?.payer?.name;
        if (quem && /^pix|^ted|^transfer/i.test(desc) && !desc.toLowerCase().includes(String(quem).toLowerCase())) desc += ' · ' + quem;
        const f = {
          imp: 'p:' + t.id, type: t.type === 'DEBIT' ? 'out' : 'in', amount: v, date: localDay(t.date),
          desc: (desc.replace(/\s+/g, ' ').slice(0, Math.max(0, 80 - parc.length)).trim() + parc).slice(0, 80), bank: str(conta.nome, 40), pcat: String(t.categoryId || ''),
        };
        if (Number(cc.payeeMCC) > 0) f.mcc = Number(cc.payeeMCC);
        if (/^\d{4}-\d{2}-\d{2}$/.test(f.date)) out.push(f);
      }
      const nx = r.next;
      if (!nx) break;
      if (/^(https?:|\/)/.test(nx)) { try { after = new URL(nx, c.api).searchParams.get('after') || ''; } catch { after = ''; } }
      else after = String(nx);
      if (!after) break;
    }
    return out;
  }));
  return porConta.flat();
}

const INV_TIPO = { FIXED_INCOME: 'Renda fixa', MUTUAL_FUND: 'Fundo', EQUITY: 'Ações', ETF: 'ETF', SECURITY: 'Previdência', COE: 'COE', OTHER: 'Outro' };
const INV_SUB = { CDB: 'CDB', LCI: 'LCI', LCA: 'LCA', CRI: 'CRI', CRA: 'CRA', DEBENTURES: 'Debênture', TREASURY: 'Tesouro', LIG: 'LIG', LF: 'LF', INVESTMENT_FUND: 'Fundo', STOCK_FUND: 'Fundo de ações', MULTIMARKET_FUND: 'Multimercado', FIXED_INCOME_FUND: 'Fundo de renda fixa', REAL_ESTATE_FUND: 'FII', STOCK: 'Ação', ETF: 'ETF', BDR: 'BDR', RETIREMENT: 'Previdência' };
const br = n => String(Math.round(n * 100) / 100).replace('.', ',');
function taxa(x) {
  const t = String(x.rateType || '').toUpperCase(), r = num(x.rate), f = num(x.fixedAnnualRate);
  if (t && f) return `${t} + ${br(f)}% a.a.`;
  if (t && r) return `${br(r)}% do ${t}`;
  if (f) return `${br(f)}% a.a.`;
  return '';
}
async function investimentos(c) {
  const porItem = await Promise.all(c.items.map(async itemId => {
    const out = [];
    for (let page = 1; page <= 5; page++) {
      const r = await pluggy(`/investments?itemId=${encodeURIComponent(itemId)}&page=${page}`, c);
      for (const x of r.results || []) {
        if (x.status && x.status !== 'ACTIVE') continue;
        const valor = num(x.balance) ?? num(x.amount);
        if (valor == null) continue;
        out.push({
          id: x.id, nome: str(x.name, 80), tipo: INV_TIPO[x.type] || 'Outro', sub: INV_SUB[x.subtype] || '',
          emissor: str(x.issuer || x.institution?.name, 60), valor, bruto: num(x.amount), aplicado: num(x.amountOriginal), ir: num(x.taxes),
          taxa: taxa(x), venc: isoDay(x.dueDate), compra: isoDay(x.purchaseDate) || isoDay(x.issueDate), em: isoDay(x.date),
          // para o detalhe e a previsão: índice (CDI, IPCA...), % do índice, taxa fixa, IOF de hoje, isenção, liquidez e rentabilidade passada
          idx: str(x.rateType, 12).toUpperCase(), pct: num(x.rate), fixa: num(x.fixedAnnualRate), iof: num(x.taxes2), isento: x.taxExempt === true,
          liq: isoDay(x.gracePeriodDate), r12: num(x.lastTwelveMonthsRate), r1: num(x.lastMonthRate), qtd: num(x.quantity), cota: num(x.value),
        });
      }
      if (!r.totalPages || page >= r.totalPages) break;
    }
    return out;
  }));
  return porItem.flat().sort((a, b) => b.valor - a.valor);
}
async function faturas(c, cartoes) {
  const out = [], rs = await Promise.all(cartoes.map(conta => pluggy('/bills?accountId=' + encodeURIComponent(conta.id), c)));
  for (const [i, conta] of cartoes.entries()) {
    const r = rs[i];
    const deste = [];
    for (const b of r.results || []) {
      const pays = Array.isArray(b.payments) ? b.payments : [];
      const f = { id: b.id, contaId: conta.id, conta: conta.nome, venc: isoDay(b.dueDate), fech: isoDay(b.billClosingDate), total: num(b.totalAmount), minimo: num(b.minimumPaymentAmount), pago: Math.round(pays.reduce((s, p) => s + (Number(p.amount ?? p.value) || 0), 0) * 100) / 100 };
      if (f.venc && f.total != null) deste.push(f);
    }
    out.push(...deste.sort((a, b) => b.venc.localeCompare(a.venc)).slice(0, 13));
  }
  return out.sort((a, b) => b.venc.localeCompare(a.venc));
}

/* ---------- categorias ---------- */
// Prioridade: o que você ensinou (corrigiu um lançamento parecido) > salário da XP > suas regras fixas >
// código da Pluggy > tipo de estabelecimento do cartão (MCC) > palavras na descrição > Outros.
const PFIX = [[/pagamento (de )?fatura|pgto\.? fatura|pag\.? fatura|aplica[cç][aã]o|resgate|mesma titularidade|entre contas|conta investimento|\bcdb\b|\blci\b|\blca\b|tesouro direto|compra de t[ií]tulo/i, TRANSF], [/keeta|99food|nutricar|rold[aã]o|ifood/i, 'Mercado']];
const AUTO = [
  [/uber|99app|99 |cabify|posto|combust|ipiranga|shell|estaciona|metr[oô]|bilhete/i, 'Transporte'],
  [/restaurante|lanchonete|pizzaria|hamburg|burger|sushi|cafeteria|coffee|sorveteria|\bbar\b/i, 'Restaurantes'],
  [/aliexpress|amazon|shopee|mercado ?livre|magalu|magazine luiza|americanas|zara|inditex|renner|riachuelo|shein|kabum|decathlon|centauro|netshoes/i, 'Compras'],
  [/ifood|rappi|mercado|supermerc|carrefour|assa[ií]|atacad|padaria|hortifr|p[aã]o de a/i, 'Mercado'],
  [/netflix|spotify|prime|disney|hbo|max\.com|youtube|apple\.com|google one|deezer|globoplay|claude|openai|chatgpt/i, 'Assinaturas'],
  [/farm[aá]c|drog|hospital|cl[ií]nica|laborat|unimed|amil|dentist/i, 'Saúde'],
  [/aluguel|condom[ií]nio|iptu|imobili/i, 'Moradia'],
  [/luz|energia|enel|cemig|copel|sabesp|[aá]gua|internet|vivo|claro|tim |oi |net |g[aá]s|\biof\b|tarifa|anuidade/i, 'Contas'],
  [/sal[aá]rio|folha|pagto sal|proventos/i, 'Salário'],
  [/escola|faculdade|universidade|curso|udemy|alura|livraria/i, 'Educação'],
  [/cinema|show|ingresso|steam|playstation|viagem|hotel|airbnb/i, 'Lazer'],
];
// código de categoria da Pluggy (prefixo) -> categoria do app; null = genérico, decide pelas outras regras
const PCAT = [
  ['0101', 'Salário'], ['0102', 'Salário'], ['0103', 'Freelance'], ['01', null],
  ['02', 'Contas'], ['0306', null], ['03', TRANSF], ['04', TRANSF], ['0510', TRANSF], ['05', null], ['06', 'Contas'],
  ['07010003', 'Assinaturas'], ['0701', 'Contas'], ['0702', 'Educação'], ['0703', 'Saúde'], ['0704', 'Lazer'], ['07', null],
  ['0806', 'Educação'], ['0809', null], ['08', 'Compras'], ['0901', 'Lazer'], ['09', 'Assinaturas'], ['10', 'Mercado'], ['11', 'Restaurantes'],
  ['12', 'Lazer'], ['13', 'Outros'], ['14', 'Lazer'], ['15', 'Contas'], ['16', 'Contas'],
  ['1701', 'Moradia'], ['1702', 'Contas'], ['1703', 'Compras'], ['17', 'Moradia'], ['18', 'Saúde'], ['19', 'Transporte'], ['20', 'Contas'], ['21', 'Lazer'], ['99', null],
];
const MCC = new Map(Object.entries({
  Transporte: [4111, 4112, 4121, 4131, 4784, 4789, 5172, 5541, 5542, 5983, 7511, 7512, 7523, 7531, 7538, 7542, 7549],
  Mercado: [5300, 5411, 5422, 5441, 5451, 5462, 5499],
  Restaurantes: [5811, 5812, 5813, 5814],
  Assinaturas: [4899, 5734, 5815, 5816, 5817, 5818, 7372, 7375],
  Compras: [5045, 5065, 5094, 5137, 5139, 5200, 5251, 5261, 5310, 5311, 5331, 5399, 5611, 5621, 5631, 5641, 5651, 5655, 5661, 5681, 5691, 5697, 5699, 5712, 5719, 5722, 5732, 5733, 5735, 5932, 5941, 5945, 5947, 5948, 5964, 5965, 5969, 5977, 5992, 5993, 5994, 5995, 5999],
  'Saúde': [5047, 5122, 5912, 5975, 5976, 7997, 8011, 8021, 8031, 8041, 8042, 8043, 8049, 8050, 8062, 8071, 8099],
  'Educação': [5942, 5943, 8211, 8220, 8241, 8244, 8249, 8299, 8351],
  Lazer: [4411, 4511, 4722, 7011, 7012, 7032, 7033, 7829, 7832, 7841, 7911, 7922, 7929, 7932, 7933, 7941, 7991, 7992, 7993, 7994, 7996, 7998, 7999],
  Contas: [4812, 4814, 4816, 4821, 4900, 6300, 9222, 9311, 9399],
}).flatMap(([cat, codes]) => codes.map(c => [c, cat])));

export const descKey = d => String(d || '').toLowerCase().normalize('NFD').replace(/[̀-ͯ]/g, '').replace(/\(\d+\/\d+\)/g, '').replace(/[^a-z]+/g, '');
function pIncome(desc, type, amount) {
  if (type !== 'in' || !/xp investimentos/i.test(desc || '')) return null;
  const v = +amount;
  if (v >= 3500) return 'Salário';
  if (v >= 500) return 'Bônus e 13º';
  return null;
}
function pluggyCat(id) {
  id = String(id || '');
  if (!id) return undefined;
  for (const [p, c] of PCAT) if (id.startsWith(p)) return c;
  return undefined;
}
export function categorize(x, rules) {
  const k = descKey(x.desc);
  if (k && rules && rules[k]) return rules[k];
  const inc = pIncome(x.desc, x.type, x.amount);
  if (inc) return inc;
  for (const [r, c] of PFIX) if (r.test(x.desc || '')) return c;
  const p = pluggyCat(x.pcat);
  if (p) return p;
  const m = MCC.get(Number(x.mcc));
  if (m) return m;
  for (const [r, c] of AUTO) if (r.test(x.desc || '')) return c;
  return 'Outros';
}
// O que você corrigiu vira regra para os lançamentos parecidos (o mais recente vale).
function learnRules(items) {
  const rules = {};
  for (const x of items.filter(x => x.man && x.cat && x.imp && x.imp.startsWith('p:')).sort((a, b) => String(a.date).localeCompare(String(b.date)))) {
    const k = descKey(x.desc);
    if (k) rules[k] = x.cat;
  }
  return rules;
}
// Transferência entre suas próprias contas: mesmo valor, sai de uma e entra noutra, até 1 dia de diferença.
// Cada saída casa com uma entrada só (dois PIX iguais no mesmo dia não viram um par duplo); prefere a de data mais próxima.
export function pairTransfers(items) {
  let n = 0;
  const bk = items.filter(x => x.imp && x.imp.startsWith('p:') && !x.man);
  const outs = bk.filter(x => x.type === 'out');
  const used = new Set();
  const dd = (a, b) => Math.round((Date.parse(b) - Date.parse(a)) / DAY);
  for (const i of bk.filter(x => x.type === 'in' && !pIncome(x.desc, x.type, x.amount))) {
    let o = null, best = 9;
    for (const y of outs) {
      if (used.has(y) || !y.bank || !i.bank || y.bank === i.bank || Math.abs(+y.amount - +i.amount) >= 0.005) continue;
      const d = Math.abs(dd(y.date, i.date));
      if (d <= 1 && d < best) { o = y; best = d; }
    }
    if (o) { used.add(o); if (i.cat !== TRANSF) { i.cat = TRANSF; n++; } if (o.cat !== TRANSF) { o.cat = TRANSF; n++; } }
  }
  return n;
}

/* ---------- gravar com segurança (sem apagar o que outro aparelho salvou ao mesmo tempo) ---------- */
export async function casDoc(env, mod, mutate) {
  for (let i = 0; i < 6; i++) {
    const row = await env.DB.prepare('SELECT data, rev FROM docs WHERE mod = ?').bind(mod).first();
    let cur = null;
    try { cur = row ? JSON.parse(row.data) : null; } catch { cur = null; }
    const next = mutate(cur && typeof cur === 'object' ? cur : null);
    if (!next) return { data: cur, rev: row ? row.rev : 0, changed: false };
    const body = JSON.stringify(next), now = Date.now();
    const r = row
      ? await env.DB.prepare('UPDATE docs SET data = ?, at = ?, rev = rev + 1 WHERE mod = ? AND rev = ?').bind(body, now, mod, row.rev).run()
      : await env.DB.prepare('INSERT INTO docs (mod, data, at, rev) VALUES (?, ?, ?, 1) ON CONFLICT(mod) DO NOTHING').bind(mod, body, now).run();
    if (r.meta.changes) return { data: next, rev: row ? row.rev + 1 : 1, changed: true };
  }
  throw new Error('Não consegui gravar ' + mod + ' (muitas edições ao mesmo tempo).');
}

/* ---------- sincronizar ---------- */
const GAP = { manual: 20e3, webhook: 60e3, cron: 10 * 60e3 };
export async function syncBank(env, { reason = 'cron' } = {}) {
  const c = pcfg(env);
  const now = Date.now(), kind = reason.split(':')[0];
  const { results: kv } = await env.DB.prepare("SELECT k, v, at FROM kv WHERE k IN ('sync', 'src')").all();
  const last = kv.find(r => r.k === 'sync'), src = kv.find(r => r.k === 'src')?.v || '';
  if (last && now - last.at < (GAP[kind] ?? GAP.cron)) return { ok: true, skipped: true, at: last.at, added: [] };
  const lockId = reason + '#' + crypto.randomUUID().slice(0, 8); // a trava tem dono: quem não é o dono não a solta
  const lock = await env.DB.prepare("INSERT INTO kv (k, v, at) VALUES ('lock', ?, ?) ON CONFLICT(k) DO UPDATE SET v = excluded.v, at = excluded.at WHERE kv.at < ?").bind(lockId, now, now - 120e3).run();
  if (!lock.meta.changes) return { ok: true, busy: true, added: [] };
  const done = (marks) => env.DB.batch([ // anota a sincronização e solta a trava numa ida só ao banco de dados
    env.DB.prepare("INSERT INTO kv (k, v, at) VALUES ('sync', ?, ?) ON CONFLICT(k) DO UPDATE SET v = excluded.v, at = excluded.at").bind(reason, Date.now()),
    ...(marks ? [env.DB.prepare("INSERT INTO kv (k, v, at) VALUES ('src', ?, ?) ON CONFLICT(k) DO UPDATE SET v = excluded.v, at = excluded.at").bind(marks, Date.now())] : []),
    env.DB.prepare("DELETE FROM kv WHERE k = 'lock' AND v = ?").bind(lockId),
  ]);
  let released = false;
  try {
    // 1) A Pluggy buscou algo novo no banco desde a última vez? Se não, não há o que buscar (ela atualiza mais ou menos 1 vez por dia).
    let infos;
    try { infos = await itens(c); }
    catch (e) { await casDoc(env, 'bank', cur => ({ ...(cur || {}), err: e.message, errAt: Date.now() })); throw e; }
    const marks = JSON.stringify({ v: 3, m: infos.map(x => x.itemId + '=' + marca(x.item)) }); // v muda quando o que guardamos muda: força uma busca completa
    if (marks === src) { await done(null); released = true; return { ok: true, unchanged: true, added: [], at: Date.now() }; }

    const bankRow = await env.DB.prepare("SELECT data FROM docs WHERE mod = 'bank'").first();
    let bank = {};
    try { bank = bankRow ? JSON.parse(bankRow.data) || {} : {}; } catch { bank = {}; }
    const full = bank.v !== 2; // primeira vez pelo servidor: busca 90 dias e reorganiza as categorias
    const hoje = new Date(), ate = day(new Date(+hoje + DAY));
    const desde = !full && /^\d{4}-\d{2}-\d{2}$/.test(bank.last || '') ? addDays(bank.last, -10) : day(new Date(+hoje - 90 * DAY));
    let conexoes, lista;
    try { ({ conexoes, contas: lista } = await contas(c, infos)); }
    catch (e) { await casDoc(env, 'bank', cur => ({ ...(cur || {}), err: e.message, errAt: Date.now() })); throw e; }
    let inv = Array.isArray(bank.inv) ? bank.inv : [], bills = Array.isArray(bank.bills) ? bank.bills : [];
    // lançamentos, investimentos e faturas não dependem uns dos outros: vão juntos (falha nos dois últimos mantém o que já tinha)
    const [fresh, inv2, bills2] = await Promise.all([
      lancamentos(c, lista, desde, ate),
      investimentos(c).catch(e => { console.warn('investimentos', e.message); return null; }),
      faturas(c, lista.filter(a => a.tipo === 'cartao')).catch(e => { console.warn('faturas', e.message); return null; }),
    ]);
    if (inv2) inv = inv2;
    if (bills2) bills = bills2;

    const byImp = new Map(fresh.map(f => [f.imp, f]));
    // o skip (lançamentos que você apagou) é relido agora: a Pluggy pode ter levado segundos, e algo apagado nesse meio-tempo não pode voltar
    try { const br = await env.DB.prepare("SELECT data FROM docs WHERE mod = 'bank'").first(); const b2 = br ? JSON.parse(br.data) : null; if (b2 && Array.isArray(b2.skip)) bank.skip = b2.skip; } catch { /* usa o que já tinha */ }
    let added = [];
    await casDoc(env, 'tx', cur => {
      const items = Array.isArray(cur?.items) ? cur.items : [];
      const skip = new Set(Array.isArray(bank.skip) ? bank.skip : []);
      const have = new Set(items.map(x => x.imp).filter(Boolean));
      const rules = learnRules(items);
      added = [];
      let chg = 0;
      const cats0 = items.map(x => x.cat);
      for (const x of items) {
        if (!x.imp || !x.imp.startsWith('p:')) continue;
        const f = byImp.get(x.imp);
        if (f) { if (x.pcat !== f.pcat) { x.pcat = f.pcat; chg++; } if (f.mcc && x.mcc !== f.mcc) { x.mcc = f.mcc; chg++; } }
        if (!x.man && x.pcat != null) x.cat = categorize(x, rules);
      }
      for (const f of fresh) {
        if (have.has(f.imp) || skip.has(f.imp)) continue;
        have.add(f.imp);
        const it = { id: uid(), type: f.type, desc: f.desc, amount: f.amount, cat: '', date: f.date, imp: f.imp, bank: f.bank, pcat: f.pcat };
        if (f.mcc) it.mcc = f.mcc;
        it.cat = categorize(it, rules);
        items.push(it);
        added.push(it.imp);
      }
      pairTransfers(items);
      for (let i = 0; i < cats0.length; i++) if (items[i].cat !== cats0[i]) chg++;
      if (!added.length && !chg) return null;
      return { ...(cur || {}), items, at: Date.now() };
    });
    await casDoc(env, 'bank', cur => ({
      ...(cur || {}),
      items: lista, con: conexoes, inv, bills, at: Date.now(), last: ate, v: 2, err: '', errAt: 0,
      skip: Array.isArray(cur?.skip) ? cur.skip : [],
    }));
    await done(marks); released = true;
    return { ok: true, added, at: Date.now(), full };
  } finally {
    if (!released) await env.DB.prepare("DELETE FROM kv WHERE k = 'lock' AND v = ?").bind(lockId).run();
  }
}

/* ---------- taxas do Banco Central, para a previsão dos investimentos (guardadas por 12 horas) ----------
   CDI de hoje (série 4389), Selic meta (432), IPCA dos últimos 12 meses (13522) e a mediana do Boletim Focus
   para a Selic e o IPCA no fim de cada ano. Tudo público, sem login. */
const SGS = s => `https://api.bcb.gov.br/dados/serie/bcdata.sgs.${s}/dados/ultimos/1?formato=json`;
const FOCUS = ind => `https://olinda.bcb.gov.br/olinda/servico/Expectativas/versao/v1/odata/ExpectativasMercadoAnuais?$top=12&$filter=Indicador%20eq%20'${ind}'%20and%20baseCalculo%20eq%200&$orderby=Data%20desc&$format=json&$select=Data,DataReferencia,Mediana`;
async function getJson(u) {
  // sem User-Agent o firewall do Banco Central costuma recusar (403); um nome genérico basta
  const r = await fetch(u, { signal: AbortSignal.timeout(6000), headers: { accept: 'application/json', 'accept-language': 'pt-BR', 'user-agent': 'Mozilla/5.0 (compatible; rates-client/1.0)' } });
  if (!r.ok) throw new Error(new URL(u).host + ' respondeu ' + r.status);
  return r.json();
}
// CDI, Selic e IPCA: série do Banco Central; se ele recusar, a BrasilAPI (que repete os mesmos números do BC)
async function taxasHoje() {
  try {
    const [cdi, selic, ipca] = await Promise.all([getJson(SGS(4389)), getJson(SGS(432)), getJson(SGS(13522))]);
    return { cdi: brNum(cdi[0].valor), cdiEm: brDate(cdi[0].data), selic: brNum(selic[0].valor), ipca: brNum(ipca[0].valor), ipcaEm: brDate(ipca[0].data) };
  } catch (e) {
    console.warn('taxas', e.message, '(usando a BrasilAPI)');
    const b = await getJson('https://brasilapi.com.br/api/taxas/v1');
    const g = n => Number(((Array.isArray(b) ? b : []).find(x => x && x.nome === n) || {}).valor);
    return { cdi: g('CDI'), cdiEm: '', selic: g('Selic'), ipca: g('IPCA'), ipcaEm: '', fonte: 'BrasilAPI' };
  }
}
const brNum = v => Number(String(v).replace(',', '.'));
const brDate = s => { const m = String(s).match(/^(\d{2})\/(\d{2})\/(\d{4})$/); return m ? `${m[3]}-${m[2]}-${m[1]}` : ''; };
function focusPath(j) { // só a pesquisa mais recente: { data, anos: { '2027': 13, '2028': 11.25, ... } }
  const v = (j && j.value) || [];
  if (!v.length) return null;
  const d = v[0].Data, anos = {};
  for (const x of v) if (x.Data === d && Number.isFinite(x.Mediana)) anos[x.DataReferencia] = x.Mediana;
  return { data: d, anos };
}
export async function rates(env) {
  const row = await env.DB.prepare("SELECT v, at FROM kv WHERE k = 'rates'").first();
  let cur = null;
  try { cur = row ? JSON.parse(row.v) : null; } catch { cur = null; }
  if (cur && Date.now() - row.at < (cur.parcial ? 3600e3 : 12 * 3600e3)) return cur; // resultado incompleto vale só 1 h
  try {
    const fail = e => { console.warn('focus', e.message); return null; };
    const [hoje, fs, fi] = await Promise.all([taxasHoje(), getJson(FOCUS('Selic')).catch(fail), getJson(FOCUS('IPCA')).catch(fail)]);
    const out = { ...hoje, focus: { selic: focusPath(fs), ipca: focusPath(fi) }, em: Date.now() };
    if (!(out.cdi > 0 && out.cdi < 100)) throw new Error('CDI fora do esperado');
    // Selic e IPCA fora do plausível (a BrasilAPI às vezes vem sem eles): usa o último valor bom e marca como parcial
    for (const k of ['selic', 'ipca']) {
      if (Number.isFinite(out[k]) && out[k] > -5 && out[k] < 100) continue;
      out[k] = cur && Number.isFinite(cur[k]) ? cur[k] : null;
      out.parcial = true;
    }
    await env.DB.prepare("INSERT INTO kv (k, v, at) VALUES ('rates', ?, ?) ON CONFLICT(k) DO UPDATE SET v = excluded.v, at = excluded.at").bind(JSON.stringify(out), Date.now()).run();
    return out;
  } catch (e) {
    console.warn('taxas', e.message);
    if (cur) return { ...cur, velho: true };
    throw new HttpError(502, 'rates_error', 'Não consegui buscar o CDI no Banco Central agora.');
  }
}
