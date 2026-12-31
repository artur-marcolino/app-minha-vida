// O placar da caixa única, a partir do registro que fica só no notebook (dados/porta.jsonl): acerto, dúvidas, tempo e gasto do carteiro. Só lê.
//   node servidor/carteiro/placar.mjs [registro] [desde AAAA-MM-DD]
// Cada "Trocar" de uma fala que o carteiro levou conta como erro, uma vez por fala. Quem ele não corrige conta como acerto: por isso o número é um teto.
import { readFileSync, realpathSync } from 'node:fs';
import { homedir } from 'node:os';
import { join } from 'node:path';
import { pathToFileURL } from 'node:url';

const meio = (l, q = .5) => (l.length ? [...l].sort((a, b) => a - b)[Math.min(l.length - 1, Math.floor(l.length * q))] : null);
/** Faixa de 95% (Wilson) para k de n. */
export function faixa(k, n, z = 1.96) { if (!n) return [0, 1]; const p = k / n, c = p + z * z / (2 * n), m = z * Math.sqrt(p * (1 - p) / n + z * z / (4 * n * n)), d = 1 + z * z / n; return [(c - m) / d, (c + m) / d]; }

export function placar(linhas) {
  const falas = new Map(), gasto = { olhadas: 0, usd: 0 };
  for (const x of linhas) {
    if (x.uso?.usd) gasto.usd += x.uso.usd; if (x.o === 'olhou') { gasto.olhadas++; continue; }
    const f = falas.get(x.fala) || { trocas: 0 }; falas.set(x.fala, f);
    if (x.o === 'trocou') { if (x.por === 'carteiro') f.trocas++; } else if (x.o === 'escolheu') f.escolha = x.estava; else Object.assign(f, x);
  }
  const l = [...falas.values()].filter(f => f.o), levadas = l.filter(f => f.o === 'levou'), certas = levadas.filter(f => !f.trocas).length, duvidas = l.filter(f => f.o === 'duvida'), sem = l.filter(f => f.o === 'sem_carteiro'), ms = l.map(f => f.ms);
  const [baixo, alto] = faixa(certas, levadas.length);
  return { falas: l.length, levadas: levadas.length, certas, acerto: levadas.length ? certas / levadas.length : null, baixo, alto, duvidas: duvidas.length, entre_as_duas: duvidas.filter(f => f.escolha >= 0).length, respondidas: duvidas.filter(f => f.escolha != null).length, sem_carteiro: sem.length,
    adiantadas: l.filter(f => f.adiantada || f.ms < 150).length, espera_mediana: meio(ms), espera_p90: meio(ms, .9), ...gasto, usd_por_fala: l.length ? gasto.usd / l.length : null,
    parar: levadas.length >= 100 && certas / levadas.length < .85 };
}

if (process.argv[1] && import.meta.url === pathToFileURL(realpathSync(process.argv[1])).href) {
  const [arq = join(homedir(), 'servidor/minha-vida/dados/porta.jsonl'), desde = ''] = process.argv.slice(2), p = x => (x == null ? '-' : (100 * x).toFixed(1).replace('.', ',') + '%');
  let t; try { t = readFileSync(arq, 'utf8'); } catch { console.log('Ainda não há registro.'); process.exit(0); }
  const r = placar(t.split('\n').filter(Boolean).flatMap(l => { try { const x = JSON.parse(l); return x.em >= desde ? [x] : []; } catch { return []; } }));
  console.log(`falas pela caixa: ${r.falas}; levou direto: ${r.levadas}; perguntou: ${r.duvidas}; sem carteiro: ${r.sem_carteiro}`);
  console.log(`acerto quando leva: ${p(r.acerto)} (faixa de ${p(r.baixo)} a ${p(r.alto)}); na dúvida, a certa estava entre as duas em ${r.entre_as_duas} de ${r.respondidas}`);
  console.log(`espera pelo carteiro: mediana ${r.espera_mediana} ms, 9 em 10 até ${r.espera_p90} ms; já decidida ao enviar: ${r.adiantadas}`);
  console.log(`gasto do carteiro, em dólar de referência: ${r.usd.toFixed(2)} (${(r.usd_por_fala ?? 0).toFixed(4)} por fala, ${r.olhadas} olhadas)`);
  if (r.parar) console.log('ABAIXO DE 85% EM 100 FALAS OU MAIS: a regra combinada manda parar e rever.');
}
