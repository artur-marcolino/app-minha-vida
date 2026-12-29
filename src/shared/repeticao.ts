// Minha Vida · repetição de compromisso: o que o app guarda, o que o Google entende (RRULE) e em que dias cai.
// O núcleo do app tem a mesma conta de dias (Repeticao.kt). Dias como texto AAAA-MM-DD, contas em UTC; horário de Brasília = UTC−3, sem horário de verão.

export interface Repete {
  f: 'dia' | 'semana' | 'mes' | 'ano' | 'outra'; // outra = regra que o app não sabe mudar; texto traz a original
  dias?: number[];  // semana: 0 domingo ... 6 sábado
  cada?: number;    // de quantas em quantas
  ate?: string;     // último dia
  vezes?: number;   // ou quantas vezes ao todo
  texto?: string;
}

const DIA = 864e5, ms = (d: string) => Date.parse(d + 'T00:00:00Z');
export const mais = (d: string, n: number): string => new Date(ms(d) + n * DIA).toISOString().slice(0, 10);
export const entre = (a: string, b: string): number => Math.round((ms(b) - ms(a)) / DIA);
export const dow = (d: string): number => new Date(ms(d)).getUTCDay();
export const domingo = (d: string): string => mais(d, -dow(d));
const BY = ['SU', 'MO', 'TU', 'WE', 'TH', 'FR', 'SA'], FREQ = { dia: 'DAILY', semana: 'WEEKLY', mes: 'MONTHLY', ano: 'YEARLY' } as const;

/** O dia d é um dos dias da repetição que começou em ini? Mês sem o dia 31 pula, como no Google. vezes não entra aqui: só o Google conta. */
export function cai(r: Repete, d: string, ini: string): boolean {
  if (d < ini || (r.ate && d > r.ate)) return false;
  const c = Math.max(1, r.cada || 1), n = entre(ini, d);
  if (r.f === 'dia') return n % c === 0;
  if (r.f === 'semana') return (r.dias?.length ? r.dias : [dow(ini)]).includes(dow(d)) && Math.floor(entre(domingo(ini), d) / 7) % c === 0;
  const meses = (Number(d.slice(0, 4)) - Number(ini.slice(0, 4))) * 12 + Number(d.slice(5, 7)) - Number(ini.slice(5, 7));
  if (r.f === 'mes') return d.slice(8) === ini.slice(8) && meses % c === 0;
  if (r.f === 'ano') return d.slice(5) === ini.slice(5) && (meses / 12) % c === 0;
  return n === 0;
}

const compacta = (d: string) => d.replace(/-/g, '');
/** O fim do dia d, para UNTIL: com hora, em UTC (23h59 daqui); dia inteiro, só a data. */
export const until = (d: string, diaInteiro: boolean): string => diaInteiro ? compacta(d) : compacta(mais(d, 1)) + 'T025959Z';

export function paraRegra(r: Repete, diaInteiro: boolean): string {
  if (r.f === 'outra') return r.texto || '';
  const p = ['FREQ=' + FREQ[r.f]], c = Math.max(1, Math.floor(r.cada || 1));
  if (c > 1) p.push('INTERVAL=' + c);
  if (r.f === 'semana' && r.dias?.length) p.push('BYDAY=' + [...new Set(r.dias)].sort().map(n => BY[n]).join(','));
  if (r.f === 'semana' && c > 1) p.push('WKST=SU'); // a semana começa no domingo, como o app mostra
  if (r.ate) p.push('UNTIL=' + until(r.ate, diaInteiro)); else if (r.vezes) p.push('COUNT=' + r.vezes);
  return 'RRULE:' + p.join(';');
}

/** recurrence do Google -> Repete. ini = primeiro dia da série. null = não repete. */
export function deRegra(linhas: readonly string[] | undefined, ini: string): Repete | null {
  const regras = (linhas || []).filter(l => /^RRULE:/i.test(l)); if (!regras.length) return null;
  const outra: Repete = { f: 'outra', texto: regras[0] };
  if (regras.length > 1 || (linhas || []).some(l => /^RDATE/i.test(l))) return outra;
  const k = Object.fromEntries(regras[0].slice(6).toUpperCase().split(';').filter(Boolean).map(p => p.split('=') as [string, string]));
  const f = (Object.keys(FREQ) as (keyof typeof FREQ)[]).find(x => FREQ[x] === k.FREQ);
  if (!f || Object.keys(k).some(x => !['FREQ', 'INTERVAL', 'BYDAY', 'BYMONTHDAY', 'BYMONTH', 'UNTIL', 'COUNT', 'WKST'].includes(x))) return outra;
  const r: Repete = { f }, dias = k.BYDAY ? k.BYDAY.split(',').map(d => BY.indexOf(d)) : null;
  if (dias && (f !== 'semana' || dias.includes(-1))) return outra; // "a segunda terça do mês", dias úteis em outra frequência
  if (k.BYMONTHDAY && (f === 'dia' || f === 'semana' || Number(k.BYMONTHDAY) !== Number(ini.slice(8)))) return outra;
  if (k.BYMONTH && (f !== 'ano' || Number(k.BYMONTH) !== Number(ini.slice(5, 7)))) return outra;
  if (dias) r.dias = dias.sort();
  if (Number(k.INTERVAL) > 1) { if (f === 'semana' && k.WKST !== 'SU' && dias && dias.includes(0) && dias.length > 1) return outra; r.cada = Number(k.INTERVAL); } // com a semana começando na segunda, o domingo cairia na outra quinzena
  if (k.UNTIL) { const u = k.UNTIL, d = `${u.slice(0, 4)}-${u.slice(4, 6)}-${u.slice(6, 8)}`; r.ate = u.length > 8 && Number(u.slice(9, 11)) < 3 ? mais(d, -1) : d; }
  if (k.COUNT) r.vezes = Number(k.COUNT);
  return r;
}
