#!/usr/bin/env node
// Minha Vida · servidor local da Pluggy (somente leitura).
// Fala MCP por stdin/stdout com o app do Claude no seu PC e busca seus dados na API da Pluggy.
// Ele so faz leituras: entra na Pluggy (POST /auth) e consulta itens, contas e transacoes (GET).
// Nunca move dinheiro, nunca altera nada na Pluggy nem no banco.
//
// Credenciais: preencha o arquivo config.env nesta mesma pasta (veja LEIA-ME.txt).

import { readFileSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';
import { createInterface } from 'node:readline';

const HERE = dirname(fileURLToPath(import.meta.url));

function loadEnv() {
  const env = {};
  try {
    for (const line of readFileSync(join(HERE, 'config.env'), 'utf8').split(/\r?\n/)) {
      const m = line.match(/^\s*([A-Z_]+)\s*=\s*(.*?)\s*$/);
      if (m && !line.trim().startsWith('#')) env[m[1]] = m[2].replace(/^["']|["']$/g, '');
    }
  } catch { /* sem arquivo: usa so as variaveis de ambiente */ }
  const get = k => process.env[k] || env[k] || '';
  return {
    id: get('PLUGGY_CLIENT_ID'),
    secret: get('PLUGGY_CLIENT_SECRET'),
    items: get('PLUGGY_ITEM_IDS').split(/[,\s]+/).filter(Boolean),
    api: (get('PLUGGY_API') || 'https://api.pluggy.ai').replace(/\/$/, ''),
  };
}

class UserError extends Error {}

let key = null, keyAt = 0;
async function pluggy(path, cfg, opts = {}) {
  if (!cfg.id || !cfg.secret) throw new UserError('Faltam PLUGGY_CLIENT_ID e PLUGGY_CLIENT_SECRET no config.env.');
  if (!key || Date.now() - keyAt > 90 * 60e3) {
    const r = await fetch(cfg.api + '/auth', {
      method: 'POST', headers: { 'content-type': 'application/json' },
      body: JSON.stringify({ clientId: cfg.id, clientSecret: cfg.secret }),
    });
    if (!r.ok) throw new UserError(r.status === 401 || r.status === 403 ? 'A Pluggy recusou o client id/secret do config.env.' : `A Pluggy respondeu ${r.status} ao entrar.`);
    key = (await r.json()).apiKey; keyAt = Date.now();
  }
  const r = await fetch(cfg.api + path, { headers: { 'X-API-KEY': key } });
  if (r.status === 401 && !opts.retried) { key = null; return pluggy(path, cfg, { retried: true }); }
  if (r.status === 404) throw new UserError('A Pluggy nao achou ' + path.split('?')[0] + '. Confira os ids em PLUGGY_ITEM_IDS.');
  if (!r.ok) throw new UserError(`A Pluggy respondeu ${r.status} em ${path.split('?')[0]}.`);
  return r.json();
}

const n = v => (typeof v === 'number' && isFinite(v) ? v : null);

async function contas(cfg) {
  if (!cfg.items.length) throw new UserError('Coloque o id da sua conexao (item) da XP em PLUGGY_ITEM_IDS no config.env.');
  const out = [], conexoes = [];
  for (const itemId of cfg.items) {
    const item = await pluggy('/items/' + encodeURIComponent(itemId), cfg);
    const conector = item.connector?.name || '';
    const banco = /meu ?pluggy/i.test(conector) ? '' : conector;
    conexoes.push({ itemId, banco: banco || conector, status: item.status || '', atualizadoEm: item.lastUpdatedAt || item.updatedAt || null, erro: item.error?.message || null });
    const acc = await pluggy('/accounts?itemId=' + encodeURIComponent(itemId), cfg);
    for (const a of acc.results || []) {
      out.push({
        id: a.id, itemId, banco,
        nome: a.marketingName || a.name || a.subtype || 'Conta',
        tipo: a.type === 'CREDIT' ? 'cartao' : 'conta',
        subtipo: a.subtype || '',
        final: String(a.number || '').replace(/\D/g, '').slice(-4),
        saldo: n(a.balance),
        moeda: a.currencyCode || 'BRL',
        limite: n(a.creditData?.creditLimit),
        disponivel: n(a.creditData?.availableCreditLimit),
        vencimento: a.creditData?.balanceDueDate ? String(a.creditData.balanceDueDate).slice(0, 10) : null,
        fechamento: a.creditData?.balanceCloseDate ? String(a.creditData.balanceCloseDate).slice(0, 10) : null,
      });
    }
  }
  const vistos = {};
  for (const a of out) { const k = a.nome + '|' + a.final; vistos[k] = (vistos[k] || 0) + 1; if (vistos[k] > 1) a.nome += ` (${vistos[k]})`; }
  return { conexoes, contas: out, em: new Date().toISOString() };
}

const day = d => d.toISOString().slice(0, 10);
// Datas vem em UTC. Meia-noite UTC exata = data sem horario (fica como esta); o resto vira o dia em Brasilia.
const BR = new Intl.DateTimeFormat('en-CA', { timeZone: 'America/Sao_Paulo', year: 'numeric', month: '2-digit', day: '2-digit' });
function localDay(iso) {
  const s = String(iso || '');
  if (!/T/.test(s) || /T00:00:00(\.0+)?Z$/.test(s)) return s.slice(0, 10);
  const d = new Date(s);
  return isNaN(d) ? s.slice(0, 10) : BR.format(d);
}
async function transacoes(cfg, args) {
  const hoje = new Date();
  const re = /^\d{4}-\d{2}-\d{2}$/;
  let desde = re.test(args?.desde || '') ? args.desde : day(new Date(hoje - 30 * 864e5));
  const ate = re.test(args?.ate || '') ? args.ate : day(hoje);
  const min = day(new Date(hoje - 366 * 864e5));
  if (desde < min) desde = min;
  const { contas: lista } = await contas(cfg);
  const out = [];
  for (const c of lista) {
    let after = '';
    for (let page = 0; page < 50; page++) {
      const r = await pluggy(`/v2/transactions?accountId=${encodeURIComponent(c.id)}&dateFrom=${desde}&dateTo=${ate}` + (after ? '&after=' + encodeURIComponent(after) : ''), cfg);
      for (const t of r.results || []) {
        if (t.status && t.status !== 'POSTED') continue; // pendentes mudam de id quando compensam
        const v = Math.abs(Number(t.amountInAccountCurrency ?? t.amount) || 0);
        if (!v) continue;
        const cc = t.creditCardMetadata;
        const parc = cc?.totalInstallments > 1 ? ` (${cc.installmentNumber}/${cc.totalInstallments})` : '';
        let desc = String(t.description || t.descriptionRaw || 'Sem descricao').trim();
        const pd = t.paymentData, quem = t.type === 'DEBIT' ? pd?.receiver?.name : pd?.payer?.name;
        if (quem && /^pix|^ted|^transfer/i.test(desc) && !desc.toLowerCase().includes(String(quem).toLowerCase())) desc += ' · ' + quem;
        out.push({
          id: t.id, contaId: c.id, conta: c.nome, tipoConta: c.tipo,
          data: localDay(t.date),
          descricao: desc.slice(0, 100) + parc,
          valor: t.type === 'DEBIT' ? -v : v,
          categoria: t.category || '',
        });
      }
      const nx = r.next;
      if (!nx) break;
      if (/^(https?:|\/)/.test(nx)) { try { after = new URL(nx, cfg.api).searchParams.get('after') || ''; } catch { after = ''; } }
      else after = String(nx);
      if (!after) break;
    }
  }
  return { desde, ate, transacoes: out };
}

const TOOLS = [
  { name: 'contas', description: 'Lista as contas e cartoes das suas conexoes da Pluggy, com saldo, limite e vencimento. Somente leitura.',
    inputSchema: { type: 'object', properties: {}, additionalProperties: false },
    annotations: { readOnlyHint: true, openWorldHint: true } },
  { name: 'transacoes', description: 'Lista as transacoes compensadas das suas contas e cartoes da Pluggy num periodo (padrao: ultimos 30 dias, maximo 1 ano). Somente leitura.',
    inputSchema: { type: 'object', properties: { desde: { type: 'string', description: 'AAAA-MM-DD' }, ate: { type: 'string', description: 'AAAA-MM-DD' } }, additionalProperties: false },
    annotations: { readOnlyHint: true, openWorldHint: true } },
];

const send = msg => process.stdout.write(JSON.stringify(msg) + '\n');

async function handle(msg) {
  const { id, method, params } = msg;
  if (id === undefined) return; // notificacoes
  try {
    if (method === 'initialize') return send({ jsonrpc: '2.0', id, result: {
      protocolVersion: params?.protocolVersion || '2025-06-18',
      capabilities: { tools: {} },
      serverInfo: { name: 'pluggy', title: 'Pluggy (Minha Vida)', version: '1.0.0' } } });
    if (method === 'ping') return send({ jsonrpc: '2.0', id, result: {} });
    if (method === 'tools/list') return send({ jsonrpc: '2.0', id, result: { tools: TOOLS } });
    if (method === 'tools/call') {
      const cfg = loadEnv();
      try {
        const data = params?.name === 'contas' ? await contas(cfg)
          : params?.name === 'transacoes' ? await transacoes(cfg, params.arguments)
          : null;
        if (!data) return send({ jsonrpc: '2.0', id, error: { code: -32602, message: 'Ferramenta desconhecida: ' + params?.name } });
        return send({ jsonrpc: '2.0', id, result: { content: [{ type: 'text', text: JSON.stringify(data) }], structuredContent: data } });
      } catch (e) {
        const text = e instanceof UserError ? e.message : 'Nao consegui falar com a Pluggy: ' + (e?.message || e);
        return send({ jsonrpc: '2.0', id, result: { content: [{ type: 'text', text }], isError: true } });
      }
    }
    send({ jsonrpc: '2.0', id, error: { code: -32601, message: 'Metodo nao suportado: ' + method } });
  } catch (e) {
    send({ jsonrpc: '2.0', id, error: { code: -32603, message: String(e?.message || e) } });
  }
}

createInterface({ input: process.stdin }).on('line', line => {
  if (!line.trim()) return;
  let msg; try { msg = JSON.parse(line); } catch { return; }
  handle(msg);
});
