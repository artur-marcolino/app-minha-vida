// KŌBŌ 98 · retrato da Rami em texto (componente .asc, docs/redesign/REDESIGN.md).
// O desenho vem de src/client/k98/rami_100.txt (100 × 44 letras). O dono troca esse arquivo quando quiser:
// mesmo nome, mesmo tamanho; nada do desenho fica no código.
// O texto é sempre 10px/12px (6 × 12 px por letra). O tamanho na tela vem de --s (transform: scale), nunca do font-size.
// Escalas do redesign: 1,05 no Hoje (PC), 0,52 no Hoje (celular), 0,9 na entrada (PC), 0,57 na entrada (celular).
import RAMI_TXT from '../k98/rami_100.txt?raw';
// sem dependências do app: a tela de entrada (api.js) também usa este módulo
const esc = s => String(s).replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' })[c]);

const TEXTO = String(RAMI_TXT).replace(/\r\n?/g, '\n').replace(/\n+$/, '');

// escala: número (--s); null deixa a escala para o CSS (ex.: uma por largura de tela).
// cls: classes extras (ex.: 'fluid' para encolher em telas médias). rotulo: nome acessível.
export function ramiAsc(escala = 1, cls = '', rotulo = 'Retrato da Rami') {
  const s = escala === null ? '' : ` style="--s:${Number.isFinite(+escala) ? +escala : 1}"`;
  return `<div class="asc${cls ? ' ' + cls : ''}"${s} role="img" aria-label="${esc(rotulo)}"><pre aria-hidden="true">${esc(TEXTO)}</pre></div>`;
}
