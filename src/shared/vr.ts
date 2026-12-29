// Minha Vida · as contas do VR, para a Rami e para o aviso no celular. O núcleo do app tem a mesma conta (Vr.kt); as duas são
// comparadas com os mesmos casos do protótipo (tools/paridade-prototipo.mjs).
//
// Módulo "vr": { items: [...] }. O item de id "ajustes" guarda { valor, recarga, acumula, inicio, datas?, saldoEm? }; os outros são os registros,
// { id, dia, desc, valor, acerto?, desdeDia?, origem }. recarga = 1 a 31, ou "util" (último dia útil do mês); ausente = ele ainda não disse: não há
// ciclo nem ritmo. datas = { "2026-12": "2026-12-30" }: a recarga de dezembro caiu nesse dia, e a regra continua. saldoEm = quando ele conferiu o saldo.
import { somaMes } from './contas.ts';
import { ultimoDiaUtil } from './diasuteis.ts';

export interface Registro { id: string; dia: string; desc: string; valor: number; acerto?: boolean | number; desdeDia?: string; origem?: string; [k: string]: unknown }
export interface AjustesVr { valor: number; recarga: number | 'util'; acumula: boolean; inicio: string; datas: Record<string, string>; saldoEm: string }
export interface Ciclo { mes: string; de: string; ate: string; credito: number; gasto: number; saldo: number; fim: string | null; reg: Registro[] }
type Item = Record<string, unknown>;

export const VR_VALOR = 1800;
const DIA = 864e5;
const ms = (d: string) => Date.parse(d + 'T00:00:00Z');
export const dias = (a: string, b: string): number => Math.round((ms(b) - ms(a)) / DIA);
export const somaDias = (d: string, n: number): string => new Date(ms(d) + n * DIA).toISOString().slice(0, 10);
const cent = (v: number) => Math.round(v * 100) / 100;
const soma = (l: number[]) => l.reduce((s, v) => s + v, 0);
const quantil = (s: number[], p: number) => { const h = (s.length - 1) * p, i = Math.floor(h); return s[i] + (h - i) * ((s[i + 1] ?? s[i]) - s[i]); };
const sorteio = (s: number) => () => { s |= 0; s = s + 0x6D2B79F5 | 0; let t = Math.imul(s ^ s >>> 15, 1 | s); t = t + Math.imul(t ^ t >>> 7, 61 | t) ^ t; return ((t ^ t >>> 14) >>> 0) / 4294967296; };
/** Dia do mês que não existe (31 em fevereiro) cai no último. */
export const recargaEm = (m: string, dia: number): string => `${m}-${String(Math.min(dia, new Date(Date.UTC(+m.slice(0, 4), +m.slice(5), 0)).getUTCDate())).padStart(2, '0')}`;

export const registrosVr = (items: readonly Item[]): Registro[] =>
  (items.filter(x => x && x.id !== 'ajustes' && /^\d{4}-\d\d-\d\d$/.test(String(x.dia)) && Number.isFinite(x.valor)) as Registro[]).sort((a, b) => a.dia < b.dia ? -1 : a.dia > b.dia ? 1 : 0);
export function ajustesVr(items: readonly Item[], hoje: string): AjustesVr {
  const a = items.find(x => x?.id === 'ajustes') || {}, r = Number(a.recarga), v = Number(a.valor);
  return { valor: v > 0 ? v : VR_VALOR, recarga: a.recarga === 'util' ? 'util' : Number.isInteger(r) && r >= 1 && r <= 31 ? r : 0, acumula: a.acumula !== false, inicio: String(a.inicio || registrosVr(items)[0]?.dia || hoje),
    datas: a.datas && typeof a.datas === 'object' ? a.datas as Record<string, string> : {}, saldoEm: String(a.saldoEm || '') };
}

/* ---------- quando recarrega. m = o mês em que a regra cai, AAAA-MM ---------- */
export const recargaDaRegra = (V: AjustesVr, m: string): string => V.recarga === 'util' ? ultimoDiaUtil(m) : recargaEm(m, V.recarga);
// Até 15 dias antes (o de dezembro costuma sair antes do Natal) e até 8 depois: entre duas recargas há 24 dias ou mais, então as corrigidas nunca trocam de ordem.
const perto = (V: AjustesVr, m: string, d: string) => { const k = dias(recargaDaRegra(V, m), d); return k >= -15 && k <= 8; };
/** O dia de verdade: o que ele corrigiu, ou o da regra. */
export const recargaReal = (V: AjustesVr, m: string): string => { const d = V.datas[m]; return typeof d === 'string' && /^\d{4}-\d\d-\d\d$/.test(d) && perto(V, m, d) ? d : recargaDaRegra(V, m); };
/** De qual recarga ele fala quando diz "caiu dia 30": o mês da regra, ou null se nenhuma cai perto desse dia. */
export const mesDaRecarga = (V: AjustesVr, dia: string): string | null => [-1, 0, 1].map(n => somaMes(dia.slice(0, 7), n)).find(m => perto(V, m, dia)) ?? null;
/** O mês que a recarga paga, que dá nome ao ciclo: a que cai na segunda metade do mês é do mês seguinte. A de 30/11 é o VR de dezembro. */
export const mesDoVr = (V: AjustesVr, m: string): string => V.recarga === 'util' || V.recarga > 15 ? somaMes(m, 1) : m;

/** Como está o VR hoje; null enquanto não se sabe o dia da recarga. */
export function vale(items: readonly Item[], hoje: string, { n = 600, semente = 11 } = {}) {
  const V = ajustesVr(items, hoje), h = hoje, reg = registrosVr(items), m = h.slice(0, 7);
  if (!V.recarga) return null;
  let atual = somaMes(m, 1); while (recargaReal(V, atual) > h) atual = somaMes(atual, -1); // a do dia 1º pode ter caído em 31
  const ate = recargaReal(V, somaMes(atual, 1));
  // a cada recarga: a sobra que veio + o valor do mês. Saldo abaixo de zero não passa adiante: a comida já saiu do salário
  const ciclos: Ciclo[] = []; let vem = 0;
  for (let q = atual, k = 0; k < 24; k++, q = somaMes(q, -1)) { const a = recargaReal(V, q); ciclos.unshift({ mes: mesDoVr(V, q), de: a, ate: '', credito: 0, gasto: 0, saldo: 0, fim: null, reg: [] }); if (a <= V.inicio) break; }
  for (const [i, c] of ciclos.entries()) {
    c.ate = ciclos[i + 1]?.de ?? ate; c.credito = cent(V.valor + (V.acumula ? vem : 0)); c.reg = reg.filter(x => x.dia >= c.de && x.dia < c.ate);
    c.gasto = cent(soma(c.reg.map(x => x.valor))); c.saldo = cent(c.credito - c.gasto); vem = Math.max(0, c.saldo);
    let s = c.credito; for (const x of c.reg) { s = cent(s - x.valor); if (s <= .005) { c.fim = x.dia; break; } }
  }
  const c = ciclos[ciclos.length - 1], porDia: Record<string, number> = {};
  for (const x of reg) porDia[x.dia] = (porDia[x.dia] || 0) + x.valor;
  // o que entrou por acerto de saldo se espalha pelos dias sem registro que ele cobre
  for (const x of reg) if (x.acerto && x.desdeDia && x.valor > 0) {
    const k = Math.max(1, dias(x.desdeDia, x.dia)); porDia[x.dia] -= x.valor;
    for (let i = 0; i < k; i++) { const d = somaDias(x.dia, -i); porDia[d] = (porDia[d] || 0) + x.valor / k; }
  }
  // os últimos 21 dias em que havia saldo. Dia zerado conta; 4 dias seguidos ou mais sem registro são falta de dado e ficam fora
  const bolsa: number[] = [];
  for (const q of [...ciclos].reverse()) {
    const ult = q.fim ?? (q === c ? (porDia[h] ? h : somaDias(h, -1)) : somaDias(q.ate, -1)); let nada: number[] = [];
    for (let d = ult; d >= q.de && d >= V.inicio && bolsa.length < 21; d = somaDias(d, -1)) { if (porDia[d]) { if (nada.length < 4) bolsa.push(...nada); nada = []; bolsa.push(porDia[d]); } else nada.push(0); }
    if (nada.length && nada.length < 4) bolsa.push(...nada);
  }
  bolsa.length = Math.min(bolsa.length, 21);
  const faltam = Math.max(1, dias(h, ate)), ritmo = bolsa.length ? soma(bolsa) / bolsa.length : 0, saldo = c.saldo, parado = reg.length ? dias(reg[reg.length - 1].dia, h) : null;
  let fim: number[] | null = null, chance = 1, sobra = saldo;
  if (saldo > 0 && ritmo > 0) {
    const r = sorteio(semente), f: number[] = [], so: number[] = [];
    for (let i = 0; i < n; i++) { let s = saldo, d = 0; while (d < 120) { s -= bolsa[Math.floor(r() * bolsa.length)]; d++; if (s <= 0) break; if (d === faltam) so.push(s); } f.push(d); if (d <= faltam && s <= 0) so.push(0); }
    f.sort((a, b) => a - b); so.sort((a, b) => a - b); fim = [.1, .5, .9].map(p => Math.round(quantil(f, p))); chance = f.filter(d => d >= faltam).length / n; sobra = quantil(so, .5);
  }
  const passados = dias(c.de, h), estado = !reg.length ? 'vazio' : saldo <= .005 ? 'acabou' : parado! >= 4 ? 'parado' : passados <= 2 ? 'comeco' : chance < .5 ? 'acima' : 'ritmo';
  // ele começou a registrar no meio de um ciclo e nunca disse o saldo do aplicativo: a conta supõe que aquele ciclo começou cheio
  const pedirSaldo = !V.saldoEm && ciclos[0].de < V.inicio && !reg.some(x => x.acerto);
  return { mes: c.mes, pedirSaldo, de: c.de, ate, total: dias(c.de, ate), passados, faltam, credito: c.credito, veio: cent(c.credito - V.valor), gasto: c.gasto, saldo, reg: c.reg, porDia: Math.max(0, saldo) / faltam, ritmo, amostra: bolsa.length, fim, chance, sobra, acabou: c.fim, estado, parado,
    vrMes: cent(soma(reg.filter(x => x.dia.slice(0, 7) === m).map(x => x.valor))), ciclos };
}
export type Vale = NonNullable<ReturnType<typeof vale>>;

/** O saldo do aplicativo do VR manda: a diferença entra como um registro. null quando já batia. */
export function acerto(v: Vale, saldoDoApp: number, hoje: string): Omit<Registro, 'id'> | null {
  const d = cent(v.saldo - saldoDoApp);
  if (Math.abs(d) < .01) return null;
  const ultimo = v.reg.length ? v.reg[v.reg.length - 1].dia : v.de;
  return { dia: hoje, desc: d > 0 ? 'Não registrado' : 'Ajuste a favor', valor: d, acerto: true, desdeDia: ultimo < hoje ? ultimo : somaDias(hoje, -1) };
}

const nome1 = (s: unknown) => String(s ?? '').toLowerCase().normalize('NFD').replace(/[^a-z ]/g, '').split(' ')[0];
/** A comida que o banco já trouxe com o mesmo dia e valor. Valor redondo coincide à toa: aí o nome também tem de bater. */
export function jaNoBanco(tx: readonly Item[], r: { dia: string; valor: number; desc: string }): Item | null {
  return tx.find(t => t && t.imp && t.type !== 'in' && (t.cat === 'Mercado' || t.cat === 'Restaurantes') && t.date === r.dia && Math.abs(Number(t.amount) - r.valor) < .005
    && (r.valor % 1 > .001 || r.desc === 'Comida' || nome1(t.desc) === nome1(r.desc))) || null;
}
