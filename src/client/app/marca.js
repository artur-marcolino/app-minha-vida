import { rami } from './k98-rami.js';
// Estela · Tríade da Alvorada (três estrelas facetadas em coroa sobre arco de horizonte) e luz ambiente do Hoje.
// Paths preenchidos sem contorno em viewBox 0 0 100 100; ordem do array: esquerda, centro, direita.
export const ESTRELAS = [
  'M 19 46 Q 20 52 22 56 L 24 58 Q 28 60 34 61 Q 28 62 24 64 L 22 66 Q 20 70 19 76 Q 18 70 16 66 L 14 64 Q 10 62 4 61 Q 10 60 14 58 L 16 56 Q 18 52 19 46 Z',
  'M 50 11 Q 52 23 55 29 L 59 33 Q 65 36 77 38 Q 65 40 59 43 L 55 47 Q 52 53 50 65 Q 48 53 45 47 L 41 43 Q 35 40 23 38 Q 35 36 41 33 L 45 29 Q 48 23 50 11 Z',
  'M 81 46 Q 82 52 84 56 L 86 58 Q 90 60 96 61 Q 90 62 86 64 L 84 66 Q 82 70 81 76 Q 80 70 78 66 L 76 64 Q 72 62 66 61 Q 72 60 76 58 L 78 56 Q 80 52 81 46 Z',
];

export const ARCO = 'M 4 95 C 26 67 74 67 96 95 C 70 77 30 77 4 95 Z';

export const TRACO_ESTELA = [...ESTRELAS, ARCO].join(' ');

// Em 16–20 px, engrossar os dois brilhos menores evita que se tornem pontos.
export const COMPACTA = [
  'M 19 43 Q 22 53 27 56 L 37 61 L 27 66 Q 22 69 19 79 Q 16 69 11 66 L 1 61 L 11 56 Q 16 53 19 43 Z',
  ESTRELAS[1],
  'M 81 43 Q 84 53 89 56 L 99 61 L 89 66 Q 84 69 81 79 Q 78 69 73 66 L 63 61 L 73 56 Q 78 53 81 43 Z',
].join(' ');

// KŌBŌ 98: a marca do app passa a ser a Rami em pixel art.
export function marca(sz = 20) {
  return rami('neutra', sz, 'marca-rami');
}
export function marcaAntiga(sz = 20) {
  const d = sz < 24 ? COMPACTA : TRACO_ESTELA;
  return `<svg class="marca-est" viewBox="0 0 100 100" width="${sz}" height="${sz}" aria-hidden="true" focusable="false"><path d="${d}" fill="currentColor"/></svg>`;
}

// Arco suave de horizonte para a luz ambiente da alvorada no Hoje (sem competir como segunda logo).
const ARCO_LUZ = 'M 8 128 C 68 50 144 20 228 16 L 228 42 C 152 44 82 68 8 128 Z';

export function luzEstela() {
  return `<svg class="es-luz-arco" viewBox="0 0 220 140" preserveAspectRatio="xMaxYMid slice" aria-hidden="true" focusable="false"><path d="${ARCO_LUZ}" fill="currentColor"/></svg>`;
}
