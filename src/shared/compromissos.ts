// Minha Vida · os compromissos "só no app" (módulo "events"), com o que o app novo soma dentro do item: fim, diaFim, local, avisos, repete e exc.
// exc = { "2027-01-18": { fora: 1 } ou { title?, date?, time?, fim?, ... } }: o que aquele dia da repetição tem de diferente.
// O núcleo do app faz a mesma conta (Compromissos.kt).
import { cai, entre, mais, type Repete } from './repeticao.ts';

export interface Local { id: string; title: string; date: string; time?: string; note?: string; fim?: string; diaFim?: string; local?: string; avisos?: number[]; repete?: Repete; exc?: Record<string, Partial<Local> & { fora?: number }>; [k: string]: unknown }
/** original = o dia da repetição de onde esta veio. */
export interface Ocorrencia extends Local { original?: string }

/** Cada vez que o compromisso acontece entre de e ate (dias, os dois incluídos), do mais cedo ao mais tarde. */
export function ocorrencias(e: Local, de: string, ate: string): Ocorrencia[] {
  const dura = e.diaFim && e.diaFim > e.date ? entre(e.date, e.diaFim) : 0, fimDe = (o: Ocorrencia) => o.diaFim && o.diaFim > o.date ? o.diaFim : o.date;
  if (!e.repete) return e.date <= ate && fimDe(e) >= de ? [e] : [];
  const l: Ocorrencia[] = [], exc = e.exc || {}, inicio = e.date > mais(de, -dura) ? e.date : mais(de, -dura);
  for (let d = inicio; d <= ate; d = mais(d, 1)) if (!exc[d] && cai(e.repete, d, e.date)) l.push({ ...e, date: d, ...(dura ? { diaFim: mais(d, dura) } : {}), original: d });
  for (const [o, x] of Object.entries(exc)) {
    if (x.fora || !cai(e.repete, o, e.date)) continue;
    const v: Ocorrencia = { ...e, date: o, ...(dura ? { diaFim: mais(o, dura) } : {}), ...x, original: o }; if (v.date <= ate && fimDe(v) >= de) l.push(v);
  }
  return l.sort((a, b) => a.date.localeCompare(b.date) || (a.time || '').localeCompare(b.time || ''));
}
