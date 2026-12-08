// Minha Vida · regras de categorização financeira e pareamento de transferências.
// Fonte única compartilhada entre o servidor (src/bank.js) e o navegador (src/client/app/base.js, dialogos.js).

const DAY = 864e5;

export const TRANSF = 'Transferências';

export const CATS = [
  'Moradia', 'Mercado', 'Restaurantes', 'Transporte', 'Saúde', 'Lazer',
  'Compras', 'Educação', 'Assinaturas', 'Contas', 'Salário', 'Freelance',
  'Bônus e 13º', TRANSF, 'Outros',
] as const;

export type Categoria = (typeof CATS)[number];
export type RegexRule = readonly [RegExp, string];

export interface TxLike {
  id?: string;
  imp?: string;
  type: 'in' | 'out' | string;
  desc?: string;
  amount: number | string;
  cat?: string;
  date?: string;
  bank?: string;
  pcat?: string;
  mcc?: number | string;
  man?: number | boolean;
}

// Prioridade no servidor: o que você ensinou (corrigiu um lançamento parecido) > salário da XP > suas regras fixas >
// código da Pluggy > tipo de estabelecimento do cartão (MCC) > palavras na descrição > Outros.
export const PFIX: readonly RegexRule[] = [
  [/pagamento (de )?fatura|pgto\.? fatura|pag\.? fatura|aplica[cç][aã]o|resgate|mesma titularidade|entre contas|conta investimento|\bcdb\b|\blci\b|\blca\b|tesouro direto|compra de t[ií]tulo/i, TRANSF],
  [/keeta|99food|nutricar|rold[aã]o|ifood/i, 'Mercado'],
];

export const AUTO: readonly RegexRule[] = [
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

// Código de categoria da Pluggy (prefixo) -> categoria do app; null = genérico, decide pelas outras regras.
const PCAT: ReadonlyArray<readonly [string, string | null]> = [
  ['0101', 'Salário'], ['0102', 'Salário'], ['0103', 'Freelance'], ['01', null],
  ['02', 'Contas'], ['0306', null], ['03', TRANSF], ['04', TRANSF], ['0510', TRANSF], ['05', null], ['06', 'Contas'],
  ['07010003', 'Assinaturas'], ['0701', 'Contas'], ['0702', 'Educação'], ['0703', 'Saúde'], ['0704', 'Lazer'], ['07', null],
  ['0806', 'Educação'], ['0809', null], ['08', 'Compras'], ['0901', 'Lazer'], ['09', 'Assinaturas'], ['10', 'Mercado'], ['11', 'Restaurantes'],
  ['12', 'Lazer'], ['13', 'Outros'], ['14', 'Lazer'], ['15', 'Contas'], ['16', 'Contas'],
  ['1701', 'Moradia'], ['1702', 'Contas'], ['1703', 'Compras'], ['17', 'Moradia'], ['18', 'Saúde'], ['19', 'Transporte'], ['20', 'Contas'], ['21', 'Lazer'], ['99', null],
];

const MCC_GROUPS: Readonly<Record<string, readonly number[]>> = {
  Transporte: [4111, 4112, 4121, 4131, 4784, 4789, 5172, 5541, 5542, 5983, 7511, 7512, 7523, 7531, 7538, 7542, 7549],
  Mercado: [5300, 5411, 5422, 5441, 5451, 5462, 5499],
  Restaurantes: [5811, 5812, 5813, 5814],
  Assinaturas: [4899, 5734, 5815, 5816, 5817, 5818, 7372, 7375],
  Compras: [5045, 5065, 5094, 5137, 5139, 5200, 5251, 5261, 5310, 5311, 5331, 5399, 5611, 5621, 5631, 5641, 5651, 5655, 5661, 5681, 5691, 5697, 5699, 5712, 5719, 5722, 5732, 5733, 5735, 5932, 5941, 5945, 5947, 5948, 5964, 5965, 5969, 5977, 5992, 5993, 5994, 5995, 5999],
  Saúde: [5047, 5122, 5912, 5975, 5976, 7997, 8011, 8021, 8031, 8041, 8042, 8043, 8049, 8050, 8062, 8071, 8099],
  Educação: [5942, 5943, 8211, 8220, 8241, 8244, 8249, 8299, 8351],
  Lazer: [4411, 4511, 4722, 7011, 7012, 7032, 7033, 7829, 7832, 7841, 7911, 7922, 7929, 7932, 7933, 7941, 7991, 7992, 7993, 7994, 7996, 7998, 7999],
  Contas: [4812, 4814, 4816, 4821, 4900, 6300, 9222, 9311, 9399],
};

export const MCC: ReadonlyMap<number, string> = new Map(
  Object.entries(MCC_GROUPS).flatMap(([cat, codes]) => codes.map(c => [c, cat] as const)),
);

export const descKey = (d: unknown): string =>
  String(d || '')
    .toLowerCase()
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .replace(/\(\d+\/\d+\)/g, '')
    .replace(/[^a-z]+/g, '');

export function pIncome(desc: unknown, type: unknown, amount: unknown): string | null {
  if (type !== 'in' || !/xp investimentos/i.test(String(desc || ''))) return null;
  const v = Number(amount);
  if (v >= 3500) return 'Salário';
  if (v >= 500) return 'Bônus e 13º';
  return null;
}

export function pluggyCat(id: unknown): string | null | undefined {
  const s = String(id || '');
  if (!s) return undefined;
  for (const [p, c] of PCAT) if (s.startsWith(p)) return c;
  return undefined;
}

export function categorize(x: TxLike, rules?: Readonly<Record<string, string>>): string {
  const k = descKey(x.desc);
  if (k && rules && rules[k]) return rules[k];
  const inc = pIncome(x.desc, x.type, x.amount);
  if (inc) return inc;
  const d = x.desc || '';
  for (const [r, c] of PFIX) if (r.test(d)) return c;
  const p = pluggyCat(x.pcat);
  if (p) return p;
  const m = MCC.get(Number(x.mcc));
  if (m) return m;
  for (const [r, c] of AUTO) if (r.test(d)) return c;
  return 'Outros';
}

// Sugestão rápida no cliente (novo lançamento manual e importação OFX/CSV).
export function autoCat(desc: unknown, type?: string): string {
  const d = String(desc || '');
  for (const [r, c] of PFIX) if (r.test(d)) return c;
  for (const [r, c] of AUTO) if (r.test(d)) return c;
  return type === 'in' ? 'Freelance' : 'Outros';
}

// O que você corrigiu vira regra para os lançamentos parecidos (o mais recente vale).
export function learnRules(items: readonly TxLike[]): Record<string, string> {
  const rules: Record<string, string> = {};
  const learned = items
    .filter(x => x.man && x.cat && x.imp && x.imp.startsWith('p:'))
    .sort((a, b) => String(a.date || '').localeCompare(String(b.date || '')));
  for (const x of learned) {
    const k = descKey(x.desc);
    if (k && x.cat) rules[k] = x.cat;
  }
  return rules;
}

// Transferência entre suas próprias contas: mesmo valor, sai de uma e entra noutra, até 1 dia de diferença.
// Cada saída casa com uma entrada só (dois PIX iguais no mesmo dia não viram um par duplo); prefere a de data mais próxima.
export function pairTransfers(items: TxLike[]): number {
  let n = 0;
  const bk = items.filter(x => x.imp && x.imp.startsWith('p:') && !x.man);
  const outs = bk.filter(x => x.type === 'out');
  const used = new Set<TxLike>();
  const dd = (a: string, b: string) => Math.round((Date.parse(b) - Date.parse(a)) / DAY);
  for (const i of bk.filter(x => x.type === 'in' && !pIncome(x.desc, x.type, x.amount))) {
    let o: TxLike | null = null;
    let best = 9;
    for (const y of outs) {
      if (used.has(y) || !y.bank || !i.bank || y.bank === i.bank || Math.abs(+y.amount - +i.amount) >= 0.005) continue;
      if (!y.date || !i.date) continue;
      const d = Math.abs(dd(y.date, i.date));
      if (d <= 1 && d < best) { o = y; best = d; }
    }
    if (o) {
      used.add(o);
      if (i.cat !== TRANSF) { i.cat = TRANSF; n++; }
      if (o.cat !== TRANSF) { o.cat = TRANSF; n++; }
    }
  }
  return n;
}
