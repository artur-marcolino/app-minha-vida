// VR com a regra do último dia útil: o servidor (src/shared) gera, o núcleo tem de dar igual (VrUtilTest.kt). Tudo inventado.
//   node tools/paridade-vr.mjs
// O protótipo só conhece o dia fixo (tools/paridade-prototipo.mjs); por isso estes casos saem daqui.
import { writeFileSync } from 'node:fs';
import { feriadosNacionais, ultimoDiaUtil } from '../src/shared/diasuteis.ts';
import { ajustesVr, mesDaRecarga, recargaDaRegra, recargaReal, somaDias, vale } from '../src/shared/vr.ts';

const DIR = new URL('../android/nucleo/src/test/resources/paridade/', import.meta.url);
const gravar = (nome, casos) => { writeFileSync(new URL(nome + '.json', DIR), JSON.stringify(casos)); console.log(nome, casos.length); };
let s = 20261227;
const r = () => { s |= 0; s = s + 0x6D2B79F5 | 0; let t = Math.imul(s ^ s >>> 15, 1 | s); t = t + Math.imul(t ^ t >>> 7, 61 | t) ^ t; return ((t ^ t >>> 14) >>> 0) / 4294967296; };
const n = k => Math.floor(r() * k), um = l => l[n(l.length)], cent = v => Math.round(v * 100) / 100;
const meses = ano => Array.from({ length: 12 }, (_, i) => `${ano}-${String(i + 1).padStart(2, '0')}`);

gravar('vr-dias', Array.from({ length: 121 }, (_, i) => ({ ano: 1990 + i, feriados: feriadosNacionais(1990 + i), ultimos: meses(1990 + i).map(ultimoDiaUtil) })));

gravar('vr-util', Array.from({ length: 160 }, (_, i) => {
  const recarga = i % 4 ? 'util' : um([1, 5, 15, 16, 28, 31]), so = { id: 'ajustes', valor: um([1800, 900]), recarga, acumula: r() < .7 }, V = ajustesVr([so], '');
  // metade dos dias cai na virada: a véspera, o dia e o dia seguinte da recarga
  let hoje = somaDias('2026-06-01', n(1500)); if (r() < .5) hoje = somaDias(recargaDaRegra(V, hoje.slice(0, 7)), n(3) - 1);
  const datas = {}; for (let k = -3; k <= 1; k++) if (r() < .3) { const m = somaDias(hoje.slice(0, 7) + '-15', k * 30).slice(0, 7); datas[m] = somaDias(recargaDaRegra(V, m), n(30) - 18); } // algumas longe demais: não valem
  const inicio = somaDias(hoje, -n(120)), freq = um([.05, .4, .8]), registros = [];
  for (let d = inicio, k = 0; d <= hoje; d = somaDias(d, 1)) if (r() < freq) registros.push({ id: 'v' + k++, dia: d, desc: um(['Almoço', 'Padaria']), valor: cent(4 + r() * 90) });
  if (i % 7 === 0) registros.push({ id: 'a', dia: hoje, desc: 'Não registrado', valor: cent(20 + r() * 300), acerto: true, desdeDia: somaDias(hoje, -3) });
  const vr = [{ ...so, inicio, ...(Object.keys(datas).length ? { datas } : {}), ...(i % 9 === 0 ? { saldoEm: hoje } : {}) }, ...registros], A = ajustesVr(vr, hoje), v = vale(vr, hoje), dito = somaDias(hoje, n(40) - 20);
  return { hoje, vr, v: { mes: v.mes, de: v.de, ate: v.ate, faltam: v.faltam, credito: v.credito, saldo: v.saldo, ritmo: v.ritmo, chance: v.chance, estado: v.estado, vrMes: v.vrMes, pedirSaldo: v.pedirSaldo, ciclos: v.ciclos.map(c => [c.mes, c.de, c.ate, c.credito, c.saldo]) },
    recargas: meses(+hoje.slice(0, 4)).map(m => recargaReal(A, m)), dito, mesDito: mesDaRecarga(A, dito) };
}));
