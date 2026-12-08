// Testes do núcleo FSRS-5 compartilhado (src/shared/fsrs-opt.ts): gradiente analítico, split e otimização Adam.
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { FW, fEval, fGrad, fLoss, fOptSync, pSplit } from '../../src/shared/fsrs-opt.ts';

// Histórico sintético determinístico com 20 cards e várias revisões cada
function synthHistory(nCards = 40) {
  const gList = [], tList = [], st = [0];
  let m = 0;
  for (let i = 0; i < nCards; i++) {
    // 1ª resposta (novo) + 1 revisão no mesmo dia + 8 revisões em dias seguintes
    const seq = [
      [3, 0],
      [3, 0],
      [3, 2],
      [i % 4 === 0 ? 1 : 3, 5],
      [3, 3],
      [4, 9],
      [i % 5 === 0 ? 1 : 2, 18],
      [3, 12],
      [3, 28],
      [i % 3 === 0 ? 1 : 3, 45],
    ];
    for (let k = 0; k < seq.length; k++) {
      gList.push(seq[k][0]);
      tList.push(seq[k][1]);
      if (k > 0 && seq[k][1] >= 1) m++;
    }
    st.push(gList.length);
  }
  return {
    G: new Uint8Array(gList),
    T: new Float64Array(tList),
    St: new Uint32Array(st),
    ns: nCards,
    m,
  };
}

test('fGrad bate com a derivada numérica (diferenças finitas) nos 19 pesos do FSRS-5', () => {
  const P = synthHistory(12);
  const { loss, g } = fGrad(FW, P);
  assert.ok(Number.isFinite(loss) && loss > 0);
  const eps = 1e-6;
  for (let i = 0; i < 19; i++) {
    const wp = FW.slice(); wp[i] += eps;
    const wm = FW.slice(); wm[i] -= eps;
    const num = (fLoss(wp, P) - fLoss(wm, P)) / (2 * eps);
    assert.ok(Math.abs(g[i] - num) < 1e-4, `peso ${i}: analítico=${g[i]} numérico=${num}`);
  }
});

test('pSplit separa 80% treino e 20% teste sem perder revisões', () => {
  const P = synthHistory(25);
  const { tr, te } = pSplit(P);
  assert.equal(tr.ns, 20);
  assert.equal(te.ns, 5);
  assert.equal(tr.m + te.m, P.m);
});

test('fOptSync reduz a perda no histórico sintético e devolve 19 pesos válidos', () => {
  const P = synthHistory(50);
  const e0 = fEval(FW, P);
  const w = fOptSync(P);
  assert.equal(w.length, 19);
  assert.ok(w.every(v => Number.isFinite(v)));
  const e1 = fEval(w, P);
  assert.ok(e1.loss < e0.loss, `esperava perda menor (${e1.loss} < ${e0.loss})`);
});
