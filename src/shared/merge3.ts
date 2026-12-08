// Minha Vida · merge de 3 vias para sincronização offline entre aparelhos.
// Compartilhado entre a ponte do navegador (src/client/api.js) e os testes de unidade.

export interface MergeContext {
  mod?: string;
  nb?: boolean;
}

type PlainObject = Record<string, unknown>;

const isObj = (v: unknown): v is PlainObject => v !== null && typeof v === 'object' && !Array.isArray(v);
const isNum = (v: unknown): v is number => typeof v === 'number' && Number.isFinite(v);
const isPrim = (v: unknown): boolean => v === null || typeof v !== 'object';

// Igualdade estrutural que para na primeira diferença e não monta strings.
// Como no JSON: undefined, NaN e Infinity valem null, e chave undefined é chave ausente.
const normPrim = (v: unknown): unknown =>
  v === undefined || (typeof v === 'number' && !Number.isFinite(v)) ? null : v;

const own = Object.prototype.hasOwnProperty;

export function same(a: unknown, b: unknown): boolean {
  if (a === b) return true;
  if (Array.isArray(a) || Array.isArray(b)) {
    if (!Array.isArray(a) || !Array.isArray(b) || a.length !== b.length) return false;
    for (let i = 0; i < a.length; i++) if (!same(a[i], b[i])) return false;
    return true;
  }
  if (isObj(a) || isObj(b)) {
    if (!isObj(a) || !isObj(b)) return false;
    let n = 0;
    for (const k in a) {
      if (!own.call(a, k) || a[k] === undefined) continue;
      n++;
      if (!same(a[k], b[k])) return false;
    }
    for (const k in b) if (own.call(b, k) && b[k] !== undefined) n--;
    return n === 0;
  }
  return normPrim(a) === normPrim(b);
}

const idOf = (x: unknown): string | null =>
  isObj(x) && (typeof x.id === 'string' || typeof x.id === 'number') ? String(x.id) : null;

// Listas simples que são conjuntos (a ordem não importa, sem repetição): respostas do estudo, lançamentos
// ignorados, etiquetas, dias da semana. Qualquer outra lista de valores é posicional e não vira conjunto.
const SET_KEYS: ReadonlySet<string> = new Set(['h', 'skip', 'tags', 'days']);

// Contadores do resumo diário do estudo: estudar em dois aparelhos no mesmo dia soma os dois.
const COUNTERS: ReadonlySet<string> = new Set(['n', 't', 'nw', 'rv', 'rok', 'ry', 'ryok']);

// b = como estava quando este aparelho leu; m = como está aqui; t = como está no servidor.
// cx = { mod, nb }: módulo e "sem base" (não se sabe como estava; aí contador usa o maior, não a soma).
export function merge3(
  b: unknown,
  m: unknown,
  t: unknown,
  key: string | null = null,
  cx: MergeContext = {},
): unknown {
  if (same(m, b)) return t;
  if (same(t, b) || same(m, t)) return m;
  if (cx.mod === 'revlog' && key != null && COUNTERS.has(key) && isNum(m) && isNum(t) && (b === undefined || isNum(b))) {
    const base = isNum(b) ? b : 0;
    return cx.nb ? Math.max(m, t) : base + (m - base) + (t - base);
  }
  if (isObj(m) && isObj(t)) {
    const bb: PlainObject = isObj(b) ? b : {};
    const out: PlainObject = {};
    for (const k of new Set([...Object.keys(t), ...Object.keys(m)])) {
      const v = merge3(bb[k], m[k], t[k], k, cx);
      if (v !== undefined) out[k] = v;
    }
    return out;
  }
  if (Array.isArray(m) && Array.isArray(t)) {
    const bb: unknown[] = Array.isArray(b) ? b : [];
    const both = m.concat(t);
    if (both.every(x => idOf(x) != null)) { // listas de itens (tarefas, lançamentos...): junta item por item
      const B = new Map<string, unknown>();
      for (const x of bb) { const id = idOf(x); if (id != null) B.set(id, x); }
      const M = new Map<string, unknown>();
      for (const x of m) { const id = idOf(x); if (id != null) M.set(id, x); }
      const T = new Map<string, unknown>();
      for (const x of t) { const id = idOf(x); if (id != null) T.set(id, x); }
      const out: unknown[] = [];
      for (const x of t) {
        const id = idOf(x)!;
        if (M.has(id)) out.push(merge3(B.get(id), M.get(id), x, null, cx));
        else if (!B.has(id)) out.push(x); // criado lá
        // apagado aqui: continua apagado
      }
      for (const x of m) {
        const id = idOf(x)!;
        if (T.has(id)) continue;
        if (!B.has(id) || !same(x, B.get(id))) out.push(x); // criado aqui, ou apagado lá mas editado aqui
      }
      return out;
    }
    if (both.every(isPrim)) {
      if (key != null && SET_KEYS.has(key)) { // conjuntos: junta adições e remoções
        const ser = (x: unknown) => JSON.stringify(x);
        const bs = new Set(bb.map(ser)), ms = new Set(m.map(ser)), ts = new Set(t.map(ser));
        const out = t.filter(x => !(bs.has(ser(x)) && !ms.has(ser(x))));
        for (const x of m) if (!bs.has(ser(x)) && !ts.has(ser(x))) out.push(x);
        return out;
      }
      // vetores de tamanho fixo: botões do estudo (a) somam; níveis de habilidade (sk) juntam posição por posição
      const sz = m.length === t.length && (!Array.isArray(b) || b.length === m.length);
      if (sz && key === 'a' && cx.mod === 'revlog' && both.every(isNum)) {
        return (m as number[]).map((v, i) => {
          const tv = (t as number[])[i];
          const bv = isNum(bb[i]) ? (bb[i] as number) : 0;
          return cx.nb ? Math.max(v, tv) : bv + (v - bv) + (tv - bv);
        });
      }
      if (sz && key === 'sk' && Array.isArray(b)) {
        return m.map((v, i) => (same(v, bb[i]) ? t[i] : v));
      }
      // outros (pesos do FSRS, agentes de uma equipe...): valem inteiros, os deste aparelho
    }
  }
  return m; // os dois mudaram a mesma coisa: vale o deste aparelho
}
