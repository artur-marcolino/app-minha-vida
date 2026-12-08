// Minha Vida · banco no servidor.
// Busca na Pluggy (somente leitura: contas, lançamentos, faturas e investimentos), categoriza
// e grava nos seus dados (docs 'tx' e 'bank'). Roda quando você pede, a cada poucas horas
// (agendado) e quando a Pluggy avisa que tem novidade.
import { HttpError } from './http.js';
import { casDoc } from './store.js';
import { TRANSF, descKey, categorize, learnRules, pairTransfers } from './shared/categorias.ts';
import { SGS, FOCUS, focusPath, parseBcbToday } from './shared/taxas.ts';

export { TRANSF, descKey, categorize, pairTransfers, casDoc };

const DAY = 864e5;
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

/* ---------- categorias e pareamento de transferências ----------
   Regras unificadas em src/shared/categorias.ts (usadas também pelo cliente). */

/* ---------- gravar com segurança: casDoc vem de src/store.js (suporta tabelas próprias para tx/cards/hist) ---------- */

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
   para a Selic e o IPCA no fim de cada ano. Tudo público, sem login. URLs e parsers vêm de src/shared/taxas.ts. */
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
    return parseBcbToday(cdi, selic, ipca);
  } catch (e) {
    console.warn('taxas', e.message, '(usando a BrasilAPI)');
    const b = await getJson('https://brasilapi.com.br/api/taxas/v1');
    const g = n => Number(((Array.isArray(b) ? b : []).find(x => x && x.nome === n) || {}).valor);
    return { cdi: g('CDI'), cdiEm: '', selic: g('Selic'), ipca: g('IPCA'), ipcaEm: '', fonte: 'BrasilAPI' };
  }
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
