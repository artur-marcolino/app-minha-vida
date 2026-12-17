// Folhas no padrão iOS 26 (barra superior com Cancelar em vidro e Concluído em amarelo). Ver vidro-hig.css.
// Roda só no celular (<= 760 px) no momento em que cada folha abre; não usa innerHTML nem style inline.

const NS_SVG = 'http://www.w3.org/2000/svg';
const CAMINHO_X = 'M6 6l12 12M18 6L6 18';
const CAMINHO_CHECK = 'M5 12.5l4.5 4.5L19 7.5';
const TEXTOS_OK = new Set([
  'salvar',
  'fechar',
  'concluir',
  'pronto',
  'ok',
  'criar',
  'criar equipe',
  'salvar equipe',
]);

const ehCelular = () => typeof matchMedia === 'function' && matchMedia('(max-width: 760px)').matches;

function criarSvg(d) {
  const svg = document.createElementNS(NS_SVG, 'svg');
  svg.setAttribute('viewBox', '0 0 24 24');
  svg.setAttribute('width', '24');
  svg.setAttribute('height', '24');
  svg.setAttribute('fill', 'none');
  svg.setAttribute('stroke', 'currentColor');
  svg.setAttribute('stroke-width', '2');
  svg.setAttribute('stroke-linecap', 'round');
  svg.setAttribute('stroke-linejoin', 'round');
  svg.setAttribute('aria-hidden', 'true');
  svg.setAttribute('focusable', 'false');
  const path = document.createElementNS(NS_SVG, 'path');
  path.setAttribute('d', d);
  svg.appendChild(path);
  return svg;
}

function tratarFolha(dlg) {
  if (!ehCelular()) return;
  if (!dlg || dlg.classList.contains('gav') || dlg.classList.contains('cmdk') || dlg.classList.contains('zag-page')) return;

  const jaTemBarra = [...dlg.children].some(el => el.classList.contains('fi-barra'));
  if (dlg.dataset.fi === '1' && jaTemBarra) return;

  const listaBtns = [...dlg.children].filter(el => el.classList.contains('btns'));
  const btns = listaBtns[listaBtns.length - 1];
  if (!btns) {
    dlg.dataset.fi = '1';
    return;
  }
  if (jaTemBarra) {
    dlg.dataset.fi = '1';
    return;
  }

  const filhosBtns = [...btns.children];
  const btnCancelar = filhosBtns.find(
    el => el.tagName === 'BUTTON' && el.classList.contains('btn') && !el.classList.contains('pri') && el.dataset.act === 'close'
  ) || null;
  const btnPrincipal = filhosBtns.find(
    el => el.classList.contains('btn') && el.classList.contains('pri')
  ) || null;

  if (!btnCancelar && !btnPrincipal) {
    dlg.dataset.fi = '1';
    return;
  }

  const barra = document.createElement('div');
  barra.className = 'fi-barra';

  const ini = document.createElement('div');
  ini.className = 'fi-ini';
  barra.appendChild(ini);

  const titulo = [...dlg.children].find(el => el.tagName === 'H2') || null;
  if (titulo) barra.appendChild(titulo);

  const fim = document.createElement('div');
  fim.className = 'fi-fim';
  barra.appendChild(fim);

  const grab = [...dlg.children].find(el => el.classList.contains('grab')) || null;
  if (grab) grab.after(barra);
  else dlg.prepend(barra);

  if (btnCancelar) {
    const txt = (btnCancelar.textContent || '').trim() || 'Cancelar';
    btnCancelar.setAttribute('aria-label', txt);
    btnCancelar.replaceChildren(criarSvg(CAMINHO_X));
    btnCancelar.classList.add('fi-x');
    ini.appendChild(btnCancelar);
  }

  if (btnPrincipal) {
    const txt = (btnPrincipal.textContent || '').trim();
    const viraCheck = TEXTOS_OK.has(txt.toLowerCase()) || (!btnCancelar && btnPrincipal.dataset.act === 'close');
    if (viraCheck) {
      btnPrincipal.setAttribute('aria-label', txt || 'Concluir');
      btnPrincipal.replaceChildren(criarSvg(CAMINHO_CHECK));
      btnPrincipal.classList.add('fi-ok');
    } else {
      btnPrincipal.classList.add('fi-acao');
    }
    fim.appendChild(btnPrincipal);
  }

  dlg.classList.add('fi-sem-x');

  const restantes = [...btns.children].filter(el => !el.classList.contains('sp'));
  if (restantes.length === 0) {
    btns.classList.add('fi-vazio');
  } else if (restantes.length === 1 && restantes[0].classList.contains('btn') && restantes[0].classList.contains('danger')) {
    restantes[0].classList.add('fi-excluir');
  }

  dlg.dataset.fi = '1';
}

function varrer(layer) {
  if (!ehCelular()) return;
  const folhas = layer.querySelectorAll('.ov > .dlg:not(.gav):not(.cmdk):not(.zag-page)');
  for (const dlg of folhas) tratarFolha(dlg);
}

function iniciar() {
  const layer = document.getElementById('layer');
  if (!layer) return;
  varrer(layer);
  new MutationObserver(() => varrer(layer)).observe(layer, { childList: true, subtree: true });
}

if (typeof document !== 'undefined') {
  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', iniciar, { once: true });
  } else {
    iniciar();
  }
}
