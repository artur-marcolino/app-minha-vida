// Minha Vida · dia útil no Brasil, sem internet: segunda a sexta, fora feriado nacional. O núcleo tem a mesma conta (DiasUteis.kt).
// Carnaval (segunda e terça) e Corpus Christi entram, como no calendário dos bancos; a Quarta-feira de Cinzas é dia útil, e 31/12 também.
const DIA = 864e5, txt = (ms: number) => new Date(ms).toISOString().slice(0, 10);

/** Domingo de Páscoa no calendário gregoriano (Meeus). */
export function pascoa(ano: number): string {
  const a = ano % 19, b = Math.floor(ano / 100), c = ano % 100, d = Math.floor(b / 4), e = b % 4, g = Math.floor((8 * b + 13) / 25);
  const h = (19 * a + b - d - g + 15) % 30, i = Math.floor(c / 4), k = c % 4, l = (32 + 2 * e + 2 * i - h - k) % 7, m = Math.floor((a + 11 * h + 22 * l) / 451), n = h + l - 7 * m + 114;
  return txt(Date.UTC(ano, Math.floor(n / 31) - 1, n % 31 + 1));
}
const FIXOS = ['01-01', '04-21', '05-01', '09-07', '10-12', '11-02', '11-15', '12-25'];
const guardados = new Map<number, string[]>();
/** Em ordem. 20/11 só é nacional desde 2024 (Lei 14.759). */
export function feriadosNacionais(ano: number): string[] {
  let l = guardados.get(ano);
  if (!l) {
    const p = Date.parse(pascoa(ano) + 'T00:00:00Z');
    l = [...FIXOS, ...(ano >= 2024 ? ['11-20'] : [])].map(x => `${ano}-${x}`).concat([-48, -47, -2, 60].map(n => txt(p + n * DIA))).sort();
    guardados.set(ano, l);
  }
  return l;
}
export function ehDiaUtil(d: string): boolean {
  const w = new Date(d + 'T00:00:00Z').getUTCDay();
  return w > 0 && w < 6 && !feriadosNacionais(+d.slice(0, 4)).includes(d);
}
/** m = AAAA-MM */
export function ultimoDiaUtil(m: string): string {
  let t = Date.UTC(+m.slice(0, 4), +m.slice(5), 0);
  while (!ehDiaUtil(txt(t))) t -= DIA;
  return txt(t);
}
