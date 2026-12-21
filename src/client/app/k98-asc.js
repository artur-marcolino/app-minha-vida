// KŌBŌ 98 · retrato da Rami em texto (componente .asc, docs/redesign/REDESIGN.md).
// O desenho vem de dois arquivos do dono, nada dele fica no código:
//   src/client/k98/rami_100.txt  100 × 44 letras (celular e telas estreitas)
//   src/client/k98/rami_160.txt  160 × 70 letras (o mesmo retrato com mais detalhe, para o PC)
// Para trocar o retrato, troque os arquivos mantendo o nome e o tamanho.
// O texto é sempre 10px/12px (6 × 12 px por letra). O tamanho na tela vem de --s (transform: scale), nunca do font-size.
// A versão de 160 colunas ocupa a mesma caixa da de 100 (escala × 0,625); o CSS mostra uma ou outra (.asc.hd, base.css).
// Escalas do redesign: 1,05 no Hoje (PC), 0,52 no Hoje (celular), 0,9 na entrada (PC), 0,57 na entrada (celular).
import RAMI_100 from '../k98/rami_100.txt?raw';
import RAMI_160 from '../k98/rami_160.txt?raw';
// sem dependências do app: a tela de entrada (api.js) também usa este módulo
const esc = s => String(s).replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' })[c]);
const limpo = t => String(t).replace(/\r\n?/g, '\n').replace(/\n+$/, '');

const T100 = limpo(RAMI_100), T160 = limpo(RAMI_160);

// escala: número (--s); null deixa a escala para o CSS (ex.: uma por largura de tela).
// cls: classes extras (ex.: 'fluid' para encolher em telas médias, 'hd' para usar o retrato de 160 colunas no PC).
// rotulo: nome acessível.
export function ramiAsc(escala = 1, cls = '', rotulo = 'Retrato da Rami') {
  const s = escala === null ? '' : ` style="--s:${Number.isFinite(+escala) ? +escala : 1}"`;
  const hd = /(^|\s)hd(\s|$)/.test(cls) ? `<pre class="a160" aria-hidden="true">${esc(T160)}</pre>` : '';
  return `<div class="asc${cls ? ' ' + cls : ''}"${s} role="img" aria-label="${esc(rotulo)}"><pre class="a100" aria-hidden="true">${esc(T100)}</pre>${hd}</div>`;
}
