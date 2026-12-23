// Casos de Finanças rodando o JavaScript original; os testes do Kotlin (FinancasTest) têm de dar o mesmo resultado.
//   TZ=America/Sao_Paulo node tools/paridade-financas.mjs
// Boa parte das funções não é exportada: o arquivo original é lido e rodado inteiro, com os imports trocados por estes.
import { readFileSync, writeFileSync } from 'node:fs';
import * as cat from '../src/shared/categorias.ts';

const DIR = new URL('../android/nucleo/src/test/resources/paridade/', import.meta.url);
const gravar = (nome, casos) => { writeFileSync(new URL(nome + '.json', DIR), JSON.stringify(casos)); console.log(nome, casos.length); };
let s = 20261222;
const r = () => { s |= 0; s = s + 0x6D2B79F5 | 0; let t = Math.imul(s ^ s >>> 15, 1 | s); t = t + Math.imul(t ^ t >>> 7, 61 | t) ^ t; return ((t ^ t >>> 14) >>> 0) / 4294967296; };
const n = k => Math.floor(r() * k), um = a => a[n(a.length)], copia = x => JSON.parse(JSON.stringify(x));

const nada = () => {}, el = () => ({ textContent: '', dataset: {} });
let HOJE = '2026-12-22';
const pad = x => String(x).padStart(2, '0'), ymd = d => `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
const parse = t => { const [y, m, d] = String(t).split('-').map(Number); return new Date(y, (m || 1) - 1, d || 1); };
const BRL = new Intl.NumberFormat('pt-BR', { style: 'currency', currency: 'BRL' });
const MES = ['janeiro', 'fevereiro', 'março', 'abril', 'maio', 'junho', 'julho', 'agosto', 'setembro', 'outubro', 'novembro', 'dezembro'];
const fdate = t => { const d = parse(t); return `${d.getDate()} ${MES[d.getMonth()].slice(0, 3)}`; };
let idn = 0;
const comum = {
  ...cat, pad, ymd, parse, MES, fdate, esc: x => x, HIDE: false, brl: v => BRL.format(+v || 0), ym: t => String(t).slice(0, 7), today: () => HOJE,
  addDays: (t, k) => { const d = parse(t); d.setDate(d.getDate() + k); return ymd(d); }, daysBetween: (a, b) => Math.round((parse(b) - parse(a)) / 864e5),
  norm: t => String(t || '').toLowerCase().normalize('NFD').replace(/[\u0300-\u036f]/g, ''), uid: () => 'u' + ++idn, rel: fdate, pl: nada, ic: nada, ui: {}, sec: nada, sheet: nada, route: nada,
  window: { addEventListener: nada }, addEventListener: nada, document: { querySelectorAll: () => [] }, $: el, buzz: Object.assign(nada, {}), burst: nada, softRender: nada, toast: nada, setTimeout: nada, save: nada, render: nada, MV: { me: () => ({}) }, reduce: {}, ACOES: {}, B: {}, S: {}, backend: null, localStorage: { setItem: nada, getItem: () => null },
};
function original(arquivo, nomes, extra = {}, depois = '') {
  const t = readFileSync(new URL('../src/client/app/' + arquivo, import.meta.url), 'utf8').replace(/^import [\s\S]*?from '[^']*';$/gm, '').replace(/^export \{[^}]*\};$/gm, '').replace(/^export /gm, '');
  const fora = Object.fromEntries(Object.entries({ ...comum, ...extra }).filter(([k]) => !new RegExp(`^(?:async )?(?:const|let|function) ${k.replace('$', '\\$')}\\b`, 'm').test(t) && !new RegExp(`^const [^\\n]*[,{ ]${k.replace('$', '\\$')}[ =,}]`, 'm').test(t)));
  return new Function(...Object.keys(fora), `${t}\n${depois}\nreturn {${nomes.join(',')}};`)(...Object.values(fora));
}

/* ---------- dinheiro, num e valor digitado ---------- */
const S = {}, B = { skip: [] };
let arquivoLido = null; const tela = { '#impf': { files: [{ arrayBuffer: async () => arquivoLido }] }, '#impprev': el(), '#impgo': el(), '#impcard': { checked: false } };
const aj = original('ajudantes.js', ['billDue', 'sums'], { S });
const dl = original('dialogos.js', ['num', 'parseMoneyInput', 'parseDate', 'splitCSV', 'payBill', 'learnCat', 'txTopCats', 'previewImport', 'pegar'], { S, B, billDue: aj.billDue, $: q => tela[q] }, 'const pegar=()=>imp;');
const bc = original('banco.js', ['pSkip', 'nextDue', 'bankTotals', 'relTime', 'bankFrom', 'por'], { S }, 'const por=b=>{B=b};');
const pg = original('pagina-financas.js', ['monthCategories'], { monthTx: m => S.tx.filter(x => String(x.date).slice(0, 7) === m) });

const VALORES = ['', ' ', '0', '0,00', '0.000,00', '00', '45,90', '45.90', '45,9', '1.234', '1.234,56', '1234.56', '1,234.56', '1,234', '1,234,567', '1.234.567', '1.234.567,8', '12.34.56', '-30,00', '(30,00)', '30,00-', '- 30,00', '−30,00', '(-30,00)', 'R$ 1.234,56', 'R$\u00a01.234,56', '-R$ 10', 'R$-10,5', '+12,3', '.5', ',5', '5.', '5,', '0,01', '0,1', '0.05', '1e3', '1,2e2', 'abc', '12abc', '1.005', '1,005', '2,675', '0,005', '-0,005', '-1,005', '1.0050', '9.999.999,99', '123456789,12', '0001,50', '1.23', '1.2345', '12.345', '-1.234', '-1234.567', '()', '-', ',', '.', '1 234,56', '1\u202f234,56', '(1.234,56)-', '10,555', '10,545', '٣', '１２', '0,010', '000,10', '100.000', '1.000,5', '1000,555'];
for (let i = 0; i < 1500; i++) { const c = (n(2) ? n(100) : n(3e6)) + ''; let v = um([c, c + ',' + n(10), c + ',' + pad(n(100)), c + '.' + pad(n(100)), c.replace(/\B(?=(\d{3})+$)/g, '.'), c.replace(/\B(?=(\d{3})+$)/g, '.') + ',' + pad(n(100)), c.replace(/\B(?=(\d{3})+$)/g, ',') + '.' + pad(n(100)), c + ',' + pad(n(100)) + n(10)]); VALORES.push(um(['', '', '', '-', 'R$ ', ' ', '(']) + v + um(['', '', '', '-', ' ', ')'])); }
gravar('fin-num', VALORES.map(v => ({ v, a: dl.num(v) + 0, o: dl.num(v, 1) + 0, d: (x => ({ ok: x.ok, v: x.value ?? null, e: x.err ?? '' }))(dl.parseMoneyInput(v)), c: dl.parseMoneyInput(v, 'bills').err ?? '' })));
const DIN = [0, 1, -1, .1 + .2, 1.005, 2.675, 1.115, .125, -.125, .995, 999.995, 1234.5, -1234567.891, 1e6, 12345678.9, 0.005, -0.015, 1e9, 4.35, 8.165]; for (let i = 0; i < 500; i++) DIN.push((r() - .3) * 10 ** n(8), n(1e6) / 1000);
gravar('fin-dinheiro', DIN.map(v => ({ v, r: BRL.format(v), p1: (v * 100).toLocaleString('pt-BR', { maximumFractionDigits: 1, useGrouping: false }) + '%', p2: (v * 100).toLocaleString('pt-BR', { minimumFractionDigits: 2, maximumFractionDigits: 2, useGrouping: false }) + '%' })));

/* ---------- categorias ---------- */
const DESC = ['Uber *TRIP', 'UBER', 'IFOOD *REST', 'Pagamento de fatura', 'PGTO FATURA', 'Pag. Fatura', 'APLICAÇÃO CDB', 'aplicacao', 'RESGATE', 'cdb', 'xcdb', 'écdb', 'CDBé', 'lci 90', 'Tesouro Direto', 'COMPRA DE TÍTULO', 'ROLDÃO', '99 pop', '99food', '99', 'Posto Shell', 'METRÔ SP', 'Bar do Zé', 'barbearia', 'Zé bar', 'ébar', 'bar_1', 'MERCADO LIVRE', 'mercadolivre', 'Mercado Pago', 'ASSAÍ', 'PÃO DE AÇÚCAR', 'pao de a', 'Netflix.com', 'MAX.COM', 'maxxcom', 'FARMÁCIA', 'Clínica', 'aluguel', 'CONDOMÍNIO', 'Luz', 'água', 'ÁGUA', 'Tim celular', 'time', 'oi fibra', 'net claro', 'GÁS', 'IOF', 'biofito', 'iof compra', 'Salário', 'SALARIO', 'proventos', 'Escola', 'Livraria', 'Cinema', 'Showroom', 'Hotel', '', 'Pix enviado', 'Compra (3/12) Loja X', 'Compra (4/12) Loja X', 'loja-x 123', 'Ação & cia', 'ÇÃO', '123'];
gravar('fin-categoria', DESC.flatMap(d => ['in', 'out'].map(t => ({ d, t, r: cat.autoCat(d, t), k: cat.descKey(d) }))));

/* ---------- lançamentos e contas ---------- */
const HOJES = ['2026-12-22', '2026-02-28', '2028-02-29', '2027-01-01', '2026-03-31'];
const dia = () => comum.addDays(HOJE, n(150) - 100), dinh = () => um([n(1e5) / 100, n(500), n(1e5) / 100, String(n(1e4) / 100)]);
const lanc = i => { const x = { id: 't' + i, type: um(['in', 'out', 'out']), desc: um(DESC), amount: dinh(), cat: um([...cat.CATS, cat.TRANSF, 'Mercado', 'Mercado', '', 'Velha']), date: dia() }; const k = n(5); if (k < 2) x.imp = 'p:' + i; else if (k === 2) x.imp = um(['f:', 'k:']) + i; if (x.imp && r() < .25) x.man = 1; if (r() < .2) x.ex = 1; if (r() < .3) x.bill = um(['b0', 'b1', 'b0@2026-12', 'b1@2026-12', 'b01@2026-12', 'b1@' + HOJE.slice(0, 7)]); return x; };
const conta = i => { const b = { id: 'b' + i, name: um(['Luz', 'Aluguel']), amount: dinh(), day: 1 + n(31), cat: um(['Contas', 'Moradia']), extra: 'fica' }; if (r() < .8) b.paid = Object.fromEntries(['2026-11', '2026-12', '2027-02'].filter(() => r() < .4).map(m => [m, true])); if (r() < .3) b.ex = 1; return b; };
const casos = [], pagar = [], editar = [], freq = [];
for (let i = 0; i < 120; i++) {
  HOJE = um(HOJES);
  const tx = Array.from({ length: n(25) }, (_, j) => lanc(j)), bills = [conta(0), conta(1)], m = um([HOJE.slice(0, 7), HOJE.slice(0, 7), '2026-02', '2027-02', '2028-02', '2026-11']);
  S.tx = copia(tx); S.bills = copia(bills);
  casos.push({ m, tx, somas: aj.sums(m), cats: pg.monthCategories(m), venc: bills.map(b => aj.billDue(b, m)), bills });
  const on = r() < .5, id = um(['b0', 'b1']); idn = 0; dl.payBill(id, m, on);
  pagar.push({ h: HOJE, m, id, on, tx, bills, r: copia({ tx: S.tx, bills: S.bills }) });
  freq.push({ h: HOJE, tx, i: (S.tx = copia(tx), dl.txTopCats('in')), o: dl.txTopCats('out') });
  if (tx.length) {
    // o trecho de "submit" do eventos.js: Object.assign, tira ex, man e learnCat
    const alvo = um(tx).id, d = r() < .6 ? { cat: um(cat.CATS) } : { cat: um(cat.CATS), desc: um(DESC), amount: 12.5, type: 'out', date: HOJE };
    S.tx = copia(tx); const it = S.tx.find(x => x.id === alvo), oc = it.cat; Object.assign(it, d); delete it.ex; if (it.imp) { it.man = 1; if (d.cat && d.cat !== oc) dl.learnCat(it); }
    editar.push({ id: alvo, d, tx, r: copia(S.tx) });
  }
}
gravar('fin-mes', casos); gravar('fin-pagar', pagar); gravar('fin-editar', editar); gravar('fin-frequentes', freq);

/* ---------- extrato ---------- */
const bytes = (t, latin) => latin ? Uint8Array.from(t, c => c.charCodeAt(0)).buffer : new TextEncoder().encode(t).buffer;
const ofx = l => 'OFXHEADER:100\r\n<OFX><BANKTRANLIST>' + l.map(x => `<STMTTRN>\r\n<TRNTYPE>X\r\n<DTPOSTED>${x[0]}\r\n<TRNAMT>${x[1]}\r\n${x[3] === null ? '' : `<FITID>${x[3]}\r\n`}${x[2]}\r\n</STMTTRN>`).join('\n') + '</OFX>';
const ARQ = [
  [ofx([['20261219120000[-3:BRT]', '-45.90', '<MEMO>Uber  *TRIP', 'A1'], ['20261220', '1234.56', '<NAME>Salário', 'A2'], ['2026-12-21', '-10,5', '<NAME>Loja<MEMO>Mercado do Zé', null], ['20261221', '0.00', '<MEMO>zero', 'A3'], ['', '5', '<MEMO>sem data', 'A4'], ['20261221', '1.234', '<MEMO>', 'A5']])],
  ['<ofx><stmttrn><dtposted>20261201<trnamt>-7.1<memo>minúsculo</stmttrn>'],
  ['Data;Valor;Identificador;Descrição\n19/12/2026;-45,90;abc-1;Compra no débito - Mercado\n20/12/2026;1.234,56;abc-2;Transferência recebida\n\n21/12/26;"-1.000,00";;Pix\n'],
  ['date,title,amount\n2026-12-01,Uber,45.90\n2026-12-02,"Loja ""X"", filial",1200\n2026-12-03,Estorno,-30.00\n'],
  ['date,title,amount\r\n2026-12-01,Uber,45.90\r\n'], ['\ufeffData,Valor,Histórico\n1/2/2026,"1.234,5",Aluguel\n'],
  ['nome,preço\na,1\n'], ['Data,Valor\n'], [''], ['Data Lançamento;Histórico;Valor\n19/12/2026;Pix;-10\n'], ['Data;Valor\n19/12/2026;-10\n19/12/2026;-10\n19-12-2026;(5,00)\n19.12.2026;5,00-\n2026-12-19;R$ 7\n'],
  ['Data;Valor;Estabelecimento;id\n19/12/2026;10;' + 'x'.repeat(100) + '  y\n19/12/2026;10\n19/12/2026\n'], ['Data;Valor;Descrição\n19/12/2026;-1234567,89;Farmácia\tcentral\u00a0 2\n19/12/2026;-0,1;água\n', true],
];
const extratos = [];
for (const [t, latin] of ARQ) for (const card of [false, true]) for (const tem of [[], ['f:A1', 'f:abc-2', 'k:2026-12-19|-10|Sem descrição', 'k:2026-12-01|-45.9|Uber']]) {
  S.tx = tem.map((imp, i) => ({ id: 'x' + i, imp })); arquivoLido = bytes(t, latin); tela['#impcard'].checked = card; tela['#impprev'] = el();
  await dl.previewImport();
  extratos.push({ b: Buffer.from(arquivoLido).toString('base64'), card, tem, semColuna: /Não reconheci/.test(tela['#impprev'].textContent), r: dl.pegar().rows.length && !/Não reconheci/.test(tela['#impprev'].textContent) ? dl.pegar().rows : [] });
}
gravar('fin-extrato', extratos);

/* ---------- banco ---------- */
const banco = [];
for (let i = 0; i < 200; i++) {
  HOJE = um(HOJES);
  const b = { items: Array.from({ length: n(4) }, (_, j) => ({ id: 'a' + j, tipo: um(['conta', 'cartao']), saldo: um([null, n(1e6) / 100 - 2000, n(1e5) / 100]) })), inv: Array.from({ length: n(3) }, () => ({ valor: n(1e7) / 100 })), skip: ['p:1', 'p:2', 'p:3'].filter(() => r() < .6) };
  const venc = um(['', '2026-01-31', '2025-11-30', '2024-02-29', '2027-05-05', '2026-12-22', '2020-01-10', 'x', HOJE]), chaves = [um(['p:1', 'p:9', 'f:1']), um(['p:2', 'p:8', ''])], on = r() < .5;
  bc.por(bc.bankFrom(copia(b))); const tot = bc.bankTotals(); let sk; bc.pSkip(chaves, on); sk = [...original('banco.js', ['le'], {}, `B=bankFrom(${JSON.stringify(b)});pSkip(${JSON.stringify(chaves)},${on});const le=()=>B.skip;`).le()];
  banco.push({ h: HOJE, b, venc, prox: bc.nextDue(venc), tot, chaves, on, skip: sk });
}
gravar('fin-banco', banco);

/* ---------- investimentos ---------- */
const FOCUS = { selic: { data: '2026-12-18', anos: { 2026: 14.75, 2027: 12.25, 2028: 10.5, 2029: 10 } }, ipca: { data: '2026-12-18', anos: { 2026: 4.4, 2027: 4.1, 2028: 3.8 } } };
const TAXAS = [{ cdi: 14.9, cdiEm: '2026-12-21', selic: 15, ipca: 4.46, focus: FOCUS }, { cdi: 10.4, cdiEm: '', selic: null, ipca: null, focus: { selic: null, ipca: null } }, { cdi: 13.15, selic: 13.25, ipca: 5, focus: { selic: FOCUS.selic, ipca: null } }];
const inv = i => {
  const v = 100 + n(5e6) / 100, ap = r() < .8 ? Math.round(v * (.7 + r() * .35) * 100) / 100 : null, ix = um(['CDI', 'DI', 'SELIC', 'IPCA', 'PRE', '', 'CDI', 'IPCA']);
  return { id: 'i' + i, nome: um(['CDB Banco X', 'Fundo Y', 'Tesouro IPCA+']), tipo: 'Renda fixa', sub: um(['CDB', 'LCI', 'Tesouro', '']), emissor: um(['Banco X', '', 'Outro']), valor: v, bruto: r() < .8 ? Math.round(v * 1.02 * 100) / 100 : null, aplicado: ap, ir: um([null, 0, 12.34]), iof: um([null, 0, 0, 3.21]), taxa: um(['', '110% do CDI']), idx: ix, pct: um([null, 100, 110, 92.5]), fixa: um([null, null, 6.2, 12.5]), isento: r() < .2,
    venc: um(['', comum.addDays(HOJE, n(3000) - 100), comum.addDays(HOJE, 1 + n(900))]), compra: um(['', comum.addDays(HOJE, -n(900)), comum.addDays(HOJE, -n(29)), HOJE]), em: um(['', HOJE, comum.addDays(HOJE, -n(6))]), liq: um(['', HOJE, comum.addDays(HOJE, 40)]) };
};
const invs = [];
for (let i = 0; i < 80; i++) {
  HOJE = um(HOJES);
  const t = um(TAXAS), foco = r() < .5, l = Array.from({ length: 1 + n(4) }, (_, j) => inv(j));
  const o = original('investimentos.js', ['invNow', 'invData', 'portData', 'invSparkData', 'invAtDate', 'yearRate'], { B: { inv: l, con: [], acc: [], at: 0 }, Pb: {}, relTime: () => '', fdy: fdate }, `RATES=${JSON.stringify(t)};invMode='${foco ? 'focus' : 'hoje'}';`);
  const p = q => [q.d, q.liq, q.bruto, q.ir, q.iof ?? 0, q.irp ?? null, q.g ?? null, q.held ?? null], um1 = l[0], D = o.invData(um1), P = o.portData();
  invs.push({ h: HOJE, t, foco, l, agora: p(o.invNow(um1)), pts: D.pts.filter((_, j) => j % 5 === 0).map(p), npts: D.pts.length, fim: D.end, quedas: D.bounds.map(b => [b.d, b.p]), ms: D.ms.map(m => [m.lb, ...p(m)]), cart: P.pts.map(q => [q.d, q.liq, q.bruto, q.ir]), ano: o.invAtDate(um1, comum.addDays(HOJE, 365)).liq, evo: Object.fromEntries(['1m', '6m', '1a'].map(k => [k, o.invSparkData(k).pts.map(q => [q.d, q.v])])) });
}
gravar('fin-investimentos', invs);
