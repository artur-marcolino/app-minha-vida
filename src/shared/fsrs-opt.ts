// Minha Vida · núcleo matemático e otimizador do FSRS-5 em TypeScript estrito.
// Sem acesso ao DOM: roda tanto no navegador quanto no Web Worker (src/client/app/fsrs-worker.ts) e nos testes.

export const FW: readonly number[] = [
  0.40255, 1.18385, 3.173, 15.69105, 7.1949, 0.5345, 1.4604, 0.0046,
  1.54575, 0.1192, 1.01925, 1.9395, 0.11, 0.29605, 2.2698, 0.2315,
  2.9898, 0.51655, 0.6621,
];

export const FDEC = -0.5;
export const FFAC = 19 / 81;
export const HMIN = 300;

// Limites e espalhamento típico de cada peso entre usuários (para não fugir muito do padrão com poucos dados).
const WLO: readonly number[] = [0.01, 0.01, 0.01, 0.01, 1, 0.001, 0.001, 0.001, 0, 0, 0.001, 0.001, 0.001, 0.001, 0, 0, 1, 0, 0];
const WHI: readonly number[] = [100, 100, 100, 100, 10, 4, 4, 0.75, 4.5, 0.8, 3.5, 5, 0.25, 0.9, 4, 1, 6, 2, 2];
const WSD: readonly number[] = [6.43, 9.66, 17.58, 27.85, 0.57, 0.28, 0.6, 0.12, 0.39, 0.18, 0.33, 0.3, 0.09, 0.16, 0.57, 0.25, 1.03, 0.31, 0.32];

export interface PackedHistory {
  G: Uint8Array;
  T: Float64Array;
  St: Uint32Array;
  ns: number;
  m: number;
}

export interface EvalResult {
  loss: number;
  rmse: number;
  n: number;
}

export const fR = (t: number, s: number): number => Math.pow(1 + (FFAC * t) / s, FDEC);
export const fI = (s: number, r: number): number => (s / FFAC) * (Math.pow(r, 1 / FDEC) - 1);
export const fCl = (d: number): number => Math.min(10, Math.max(1, d));
export const fD0 = (g: number, w: readonly number[] = FW): number => w[4] - Math.exp(w[5] * (g - 1)) + 1;
export const fDn = (d: number, g: number, w: readonly number[] = FW): number =>
  fCl(w[7] * fD0(4, w) + (1 - w[7]) * (d - (w[6] * (g - 3) * (10 - d)) / 9));
export const fSr = (d: number, s: number, r: number, g: number, w: readonly number[] = FW): number =>
  s * (Math.exp(w[8]) * (11 - d) * Math.pow(s, -w[9]) * (Math.exp(w[10] * (1 - r)) - 1) * (g === 2 ? w[15] : 1) * (g === 4 ? w[16] : 1) + 1);
export const fSf = (d: number, s: number, r: number, w: readonly number[] = FW): number =>
  Math.min(s, w[11] * Math.pow(d, -w[12]) * (Math.pow(s + 1, w[13]) - 1) * Math.exp(w[14] * (1 - r)));
export const fSs = (s: number, g: number, w: readonly number[] = FW): number =>
  s * Math.exp(w[17] * (g - 3 + w[18]));

// Perda média (entropia cruzada) da previsão de lembrar nas revisões com 1 dia ou mais de intervalo.
export function fLoss(
  w: readonly number[],
  P: PackedHistory,
  each?: (r: number, y: number) => void,
): number {
  const { G, T, St, ns } = P;
  const d4 = w[7] * fD0(4, w);
  const e8 = Math.exp(w[8]);
  let L = 0;
  let m = 0;
  for (let i = 0; i < ns; i++) {
    const a = St[i], b = St[i + 1];
    let g = G[a];
    let s = Math.min(36500, Math.max(0.1, w[g - 1]));
    let d = fCl(fD0(g, w));
    for (let k = a + 1; k < b; k++) {
      g = G[k];
      const el = T[k];
      if (el < 1) {
        s = s * Math.exp(w[17] * (g - 3 + w[18]));
      } else {
        const r = Math.pow(1 + (FFAC * el) / s, FDEC);
        const rc = r < 1e-4 ? 1e-4 : r > 0.9999 ? 0.9999 : r;
        L -= g > 1 ? Math.log(rc) : Math.log(1 - rc);
        m++;
        if (each) each(r, g > 1 ? 1 : 0);
        s = g === 1
          ? Math.min(s, w[11] * Math.pow(d, -w[12]) * (Math.pow(s + 1, w[13]) - 1) * Math.exp(w[14] * (1 - r)))
          : s * (e8 * (11 - d) * Math.pow(s, -w[9]) * (Math.exp(w[10] * (1 - r)) - 1) * (g === 2 ? w[15] : 1) * (g === 4 ? w[16] : 1) + 1);
      }
      d = fCl(d4 + (1 - w[7]) * (d - (w[6] * (g - 3) * (10 - d)) / 9));
      s = Math.min(36500, Math.max(0.05, s));
    }
  }
  return m ? L / m : 0;
}

// A mesma perda com o gradiente exato (derivada de cada peso), voltando pela sequência de cada card.
export function fGrad(w: readonly number[], P: PackedHistory): { loss: number; g: Float64Array } {
  const { G, T, St, ns } = P;
  const gw = new Float64Array(19);
  const e8 = Math.exp(w[8]);
  const e5 = Math.exp(3 * w[5]);
  const d4 = w[7] * (w[4] - e5 + 1);
  let mx = 1;
  for (let i = 0; i < ns; i++) mx = Math.max(mx, St[i + 1] - St[i]);
  const s_ = new Float64Array(mx);
  const d_ = new Float64Array(mx);
  const r_ = new Float64Array(mx);
  const q_ = new Float64Array(mx);
  const f_ = new Uint8Array(mx);
  let L = 0;
  let m = 0;
  for (let i = 0; i < ns; i++) {
    const a = St[i], b = St[i + 1], n = b - a, g0 = G[a], w0 = w[g0 - 1];
    let s = Math.min(36500, Math.max(0.1, w0));
    const u0 = w[4] - Math.exp(w[5] * (g0 - 1)) + 1;
    let d = fCl(u0);
    for (let j = 1; j < n; j++) {
      const k = a + j, g = G[k], el = T[k];
      s_[j] = s;
      d_[j] = d;
      let fl: number;
      let sn: number;
      if (el < 1) {
        fl = 1;
        sn = s * Math.exp(w[17] * (g - 3 + w[18]));
      } else {
        fl = 2;
        const r = Math.pow(1 + (FFAC * el) / s, FDEC);
        const rc = r < 1e-4 ? 1e-4 : r > 0.9999 ? 0.9999 : r;
        r_[j] = r;
        L -= g > 1 ? Math.log(rc) : Math.log(1 - rc);
        m++;
        if (g === 1) {
          const sf = w[11] * Math.pow(d, -w[12]) * (Math.pow(s + 1, w[13]) - 1) * Math.exp(w[14] * (1 - r));
          q_[j] = sf;
          if (sf < s) sn = sf;
          else { sn = s; fl |= 16; }
        } else {
          const Q = e8 * (11 - d) * Math.pow(s, -w[9]) * (Math.exp(w[10] * (1 - r)) - 1) * (g === 2 ? w[15] : g === 4 ? w[16] : 1);
          q_[j] = Q;
          sn = s * (Q + 1);
        }
      }
      const u = d4 + (1 - w[7]) * (d - (w[6] * (g - 3) * (10 - d)) / 9);
      if (u < 1 || u > 10) fl |= 8;
      d = fCl(u);
      if (sn < 0.05 || sn > 36500) fl |= 4;
      s = Math.min(36500, Math.max(0.05, sn));
      f_[j] = fl;
    }
    let Sb = 0;
    let Db = 0;
    for (let j = n - 1; j >= 1; j--) {
      const k = a + j, g = G[k], el = T[k], fl = f_[j], sp = s_[j], dp = d_[j];
      const S1 = fl & 4 ? 0 : Sb;
      const U = fl & 8 ? 0 : Db;
      const du_dd = (1 - w[7]) * (1 + (w[6] * (g - 3)) / 9);
      gw[7] += U * ((w[4] - e5 + 1) - (dp - (w[6] * (g - 3) * (10 - dp)) / 9));
      gw[6] += U * (1 - w[7]) * (-(g - 3) * (10 - dp) / 9);
      gw[4] += U * w[7];
      gw[5] += U * w[7] * (-3 * e5);
      let Sin = 0;
      let Din = U * du_dd;
      if (fl & 1) {
        const E = Math.exp(w[17] * (g - 3 + w[18]));
        Sin = S1 * E;
        gw[17] += S1 * sp * E * (g - 3 + w[18]);
        gw[18] += S1 * sp * E * w[17];
      } else {
        const r = r_[j], y = g > 1 ? 1 : 0, cl = r < 1e-4 || r > 0.9999;
        let Rb = cl ? 0 : (y ? -1 / r : 1 / (1 - r));
        const base = 1 + (FFAC * el) / sp;
        const dr_ds = FDEC * Math.pow(base, FDEC - 1) * (-FFAC * el / (sp * sp));
        if (g === 1) {
          if (fl & 16) Sin = S1;
          else {
            const sf = q_[j], A = Math.pow(dp, -w[12]), C = Math.exp(w[14] * (1 - r)), p13 = Math.pow(sp + 1, w[13]);
            gw[11] += S1 * A * (p13 - 1) * C;
            gw[12] += S1 * sf * (-Math.log(dp));
            gw[13] += S1 * w[11] * A * C * p13 * Math.log(sp + 1);
            gw[14] += S1 * sf * (1 - r);
            Din += S1 * sf * (-w[12] / dp);
            Sin = S1 * w[11] * A * C * w[13] * Math.pow(sp + 1, w[13] - 1);
            Rb += S1 * sf * (-w[14]);
          }
        } else {
          const Q = q_[j], hg = g === 2 ? w[15] : g === 4 ? w[16] : 1;
          const e10 = Math.exp(w[10] * (1 - r));
          const K1 = e8 * (11 - dp) * Math.pow(sp, -w[9]);
          const K0 = K1 * hg;
          gw[8] += S1 * sp * Q;
          gw[9] += S1 * sp * Q * (-Math.log(sp));
          gw[10] += S1 * sp * K0 * e10 * (1 - r);
          if (g === 2) gw[15] += S1 * sp * K1 * (e10 - 1);
          else if (g === 4) gw[16] += S1 * sp * K1 * (e10 - 1);
          Din += S1 * sp * (-Q / (11 - dp));
          Sin = S1 * (Q + 1 - w[9] * Q);
          Rb += S1 * sp * K0 * e10 * (-w[10]);
        }
        Sin += Rb * dr_ds;
      }
      Sb = Sin;
      Db = Din;
    }
    if (w0 >= 0.1 && w0 <= 36500) gw[g0 - 1] += Sb;
    if (u0 >= 1 && u0 <= 10) {
      gw[4] += Db;
      gw[5] += Db * (-(g0 - 1) * Math.exp(w[5] * (g0 - 1)));
    }
  }
  if (m) for (let i = 0; i < 19; i++) gw[i] /= m;
  return { loss: m ? L / m : 0, g: gw };
}

// Erro de previsão: agrupa as previsões em faixas e compara com o quanto você acertou de fato (como o RMSE do FSRS).
export function fEval(w: readonly number[], P: PackedHistory): EvalResult {
  const B: Array<[number, number, number]> = Array.from({ length: 20 }, () => [0, 0, 0]);
  const loss = fLoss(w, P, (r, y) => {
    const b = B[Math.min(19, Math.floor(r * 20))];
    b[0] += r;
    b[1] += y;
    b[2]++;
  });
  let se = 0;
  let n = 0;
  for (const [p, y, c] of B) {
    if (c) {
      se += c * ((p - y) / c) ** 2;
      n += c;
    }
  }
  return { loss, rmse: n ? Math.sqrt(se / n) : 0, n };
}

// Adam síncrono (para rodar fora da thread principal, dentro do Web Worker, ou em testes).
export function fOptSync(P: PackedHistory, onProgress?: (p: number) => void): number[] {
  const K = 19, N = Math.max(1, P.m), T = 200, lr0 = 0.08;
  const z = new Float64Array(K), mo = new Float64Array(K), v = new Float64Array(K);
  const zlo = WLO.map((x, i) => (x - FW[i]) / WSD[i]);
  const zhi = WHI.map((x, i) => (x - FW[i]) / WSD[i]);
  const wOf = (zz: Float64Array): number[] =>
    FW.map((x, i) => Math.min(WHI[i], Math.max(WLO[i], x + zz[i] * WSD[i])));
  let t0 = Date.now();
  for (let t = 1; t <= T; t++) {
    const R = fGrad(wOf(z), P);
    const gr = new Float64Array(K);
    for (let i = 0; i < K; i++) gr[i] = R.g[i] * WSD[i] + (2 * z[i]) / N;
    const lr = lr0 * (0.08 + 0.92 * 0.5 * (1 + Math.cos((Math.PI * t) / T)));
    for (let i = 0; i < K; i++) {
      mo[i] = 0.9 * mo[i] + 0.1 * gr[i];
      v[i] = 0.999 * v[i] + 0.001 * gr[i] * gr[i];
      z[i] -= (lr * (mo[i] / (1 - Math.pow(0.9, t)))) / (Math.sqrt(v[i] / (1 - Math.pow(0.999, t))) + 1e-8);
      z[i] = Math.min(zhi[i], Math.max(zlo[i], z[i]));
    }
    if (onProgress && Date.now() - t0 > 40) {
      onProgress(t / T);
      t0 = Date.now();
    }
  }
  return wOf(z).map(x => Math.round(x * 1e4) / 1e4);
}

// Fallback assíncrono na thread principal caso o navegador não suporte Web Worker.
export async function fOptFallback(P: PackedHistory, onProgress?: (p: number) => void): Promise<number[]> {
  const K = 19, N = Math.max(1, P.m), T = 200, lr0 = 0.08;
  const z = new Float64Array(K), mo = new Float64Array(K), v = new Float64Array(K);
  const zlo = WLO.map((x, i) => (x - FW[i]) / WSD[i]);
  const zhi = WHI.map((x, i) => (x - FW[i]) / WSD[i]);
  const wOf = (zz: Float64Array): number[] =>
    FW.map((x, i) => Math.min(WHI[i], Math.max(WLO[i], x + zz[i] * WSD[i])));
  let t0 = Date.now();
  for (let t = 1; t <= T; t++) {
    const R = fGrad(wOf(z), P);
    const gr = new Float64Array(K);
    for (let i = 0; i < K; i++) gr[i] = R.g[i] * WSD[i] + (2 * z[i]) / N;
    const lr = lr0 * (0.08 + 0.92 * 0.5 * (1 + Math.cos((Math.PI * t) / T)));
    for (let i = 0; i < K; i++) {
      mo[i] = 0.9 * mo[i] + 0.1 * gr[i];
      v[i] = 0.999 * v[i] + 0.001 * gr[i] * gr[i];
      z[i] -= (lr * (mo[i] / (1 - Math.pow(0.9, t)))) / (Math.sqrt(v[i] / (1 - Math.pow(0.999, t))) + 1e-8);
      z[i] = Math.min(zhi[i], Math.max(zlo[i], z[i]));
    }
    if (Date.now() - t0 > 40) {
      if (onProgress) onProgress(t / T);
      await new Promise(r => setTimeout(r, 0));
      t0 = Date.now();
    }
  }
  return wOf(z).map(x => Math.round(x * 1e4) / 1e4);
}

// Separa as sequências (uma por card) em treino (80%) e teste (20%).
export function pSplit(P: PackedHistory): { tr: PackedHistory; te: PackedHistory } {
  const pick = (test: boolean): PackedHistory => {
    const idx: number[] = [];
    for (let i = 0; i < P.ns; i++) if ((i % 5 === 4) === test) idx.push(i);
    let n = 0;
    for (const i of idx) n += P.St[i + 1] - P.St[i];
    const G = new Uint8Array(n), T = new Float64Array(n), St = new Uint32Array(idx.length + 1);
    let k = 0, m = 0;
    idx.forEach((i, j) => {
      St[j] = k;
      for (let x = P.St[i]; x < P.St[i + 1]; x++) {
        G[k] = P.G[x];
        T[k] = P.T[x];
        if (x > P.St[i] && P.T[x] >= 1) m++;
        k++;
      }
    });
    St[idx.length] = k;
    return { G, T, St, ns: idx.length, m };
  };
  return { tr: pick(false), te: pick(true) };
}
