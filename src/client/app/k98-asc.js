// KŌBŌ 98 · retrato da Rami em texto (componente .asc, docs/redesign/REDESIGN.md).
// O desenho vem de src/client/k98/rami_100.txt (100 × 44 letras). O dono troca esse arquivo quando quiser:
// mesmo nome, mesmo tamanho; nada do desenho fica no código.
// O texto é sempre 10px/12px (6 × 12 px por letra). O tamanho na tela vem de --s (transform: scale), nunca do font-size.
// Escalas do redesign: 1,05 no Hoje (PC), 0,52 no Hoje (celular), 0,9 na entrada (PC), 0,57 na entrada (celular).
import RAMI_TXT from '../k98/rami_100.txt?raw';
import { esc } from './base.js';

const TEXTO = String(RAMI_TXT).replace(/\r\n?/g, '\n').replace(/\n+$/, '');

// escala: número (--s). cls: classes extras (ex.: 'fluid' para encolher em telas médias). rotulo: nome acessível.
export function ramiAsc(escala = 1, cls = '', rotulo = 'Retrato da Rami') {
  const s = Number.isFinite(+escala) ? +escala : 1;
  return `<div class="asc${cls ? ' ' + cls : ''}" style="--s:${s}" role="img" aria-label="${esc(rotulo)}"><pre aria-hidden="true">${esc(TEXTO)}</pre></div>`;
}
