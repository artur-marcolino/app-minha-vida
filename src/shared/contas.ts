// Minha Vida · onde cada conta fixa mora e o que muda nela. O núcleo do app tem a mesma regra (FinancasGastos.kt).
// Só a conta mensal sem fim fica em "bills": a 1.7.0 e a web mostram tudo o que está lá como conta a pagar deste mês.
// A anual, a cancelada e a parcelada ficam em "fixos".

export interface Conta {
  id: string;
  name?: string;
  amount?: number | string;
  day?: number;
  cat?: string;
  paid?: Record<string, unknown>;
  cada?: string;   // 'ano'; ausente = todo mês
  quando?: number; // mês da cobrança anual, 1 a 12
  desde?: string;  // primeiro e último mês cobrado, AAAA-MM
  ate?: string;
  parcelas?: number;
  hist?: Record<string, number>; // preço nos meses em que foi outro
  chaves?: Record<string, number>; // descrições do banco que são desta conta
  [k: string]: unknown;
}

export const moraEmBills = (c: Conta): boolean => c.cada !== 'ano' && !c.ate && !(Number(c.parcelas) > 0);

export function somaMes(m: string, n: number): string {
  const t = Number(m.slice(0, 4)) * 12 + Number(m.slice(5, 7)) - 1 + n;
  return `${Math.floor(t / 12)}-${String((t % 12) + 1).padStart(2, '0')}`;
}

/** Todas as contas, de onde estiverem; a que aparece nos dois lugares vale uma vez, a de fixos. */
export function contasFixas(bills: readonly Conta[], fixos: readonly Conta[]): Conta[] {
  const la = new Set(fixos.map(c => c.id));
  return [...bills.filter(c => !la.has(c.id)), ...fixos];
}

export function venceNoMes(c: Conta, m: string): boolean {
  if ((c.ate && m > c.ate) || (c.desde && m < c.desde)) return false;
  return c.cada !== 'ano' || !c.quando || Number(m.slice(5, 7)) === c.quando;
}

/** Preço novo a partir de mes. Os meses que já passaram, desde inicio, guardam o preço velho. */
export function mudarPreco(c: Conta, novo: number, mes: string, inicio: string): Conta {
  const velho = Number(c.amount);
  if (velho === novo) return c;
  const hist: Record<string, number> = { ...(c.hist || {}) };
  if (c.cada !== 'ano') for (let m = c.desde || inicio; m < mes; m = somaMes(m, 1)) hist[m] ??= velho;
  return { ...c, amount: novo, ...(Object.keys(hist).length ? { hist } : {}) };
}
