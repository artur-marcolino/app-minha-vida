// KŌBŌ 98 · ícones em pixel (grade 16 × 16) de src/client/k98/icones.json.
// px(nome, tamanho, classe): SVG com fill-rule evenodd e crispEdges. Use tamanhos múltiplos de 16 (16, 32) ou 18/20/24 nas abas.
import ICONES from '../k98/icones.json';

export const PX_NOMES = Object.keys(ICONES);

export function px(nome, tam = 16, cls = '', extra = '') {
  const caminhos = ICONES[nome];
  if (!caminhos) return '';
  const d = caminhos.map(p => `<path fill-rule="evenodd" d="${p}"/>`).join('');
  const t = tam ? ` width="${tam}" height="${tam}"` : '';
  return `<svg class="px${cls ? ' ' + cls : ''}"${t} viewBox="0 0 16 16" fill="currentColor" shape-rendering="crispEdges" aria-hidden="true" focusable="false"${extra}>${d}</svg>`;
}

// Nomes do ic() antigo (identidade.js) → ícone em pixel equivalente. Os que não estão aqui continuam com o traço antigo.
// Setas para a direita e para baixo usam o 'left' girado (classe px-dir / px-baixo).
export const IC_PARA_PX = {
  hoje: 'home', agenda: 'cal', tarefas: 'check', notas: 'note', financas: 'coin', habitos: 'bars', estudos: 'cards', zzz: 'pad',
  search: 'search', plus: 'plus', menu: 'menu', x: 'x', left: 'left', right: ['left', 'px-dir'], down: ['left', 'px-baixo'],
  eye: 'eye', eyeoff: ['eye', 'px-off'], sync: 'sync', trash: 'trash', bolt: 'bolt', imp: 'import', logout: 'exit',
  ajustes: 'tune', bk: 'disk', mais: 'dots', grade: 'dots', bill: 'note', card: 'coin', bank: 'coin', trend: 'bars',
};

export function pxDeIc(k, c = '') {
  const m = IC_PARA_PX[k];
  if (!m) return '';
  const [nome, giro] = Array.isArray(m) ? m : [m, ''];
  return px(nome, 0, ['ic-px', giro, c].filter(Boolean).join(' '));
}
