// Barra de abas que encolhe ao rolar para baixo e volta ao rolar para cima (como o tabBarMinimizeBehavior do iOS 26).
// Só no celular. Todas as abas continuam tocáveis; só os nomes somem enquanto ela está compacta.
const celular = matchMedia('(max-width: 760px)');
const raiz = document.documentElement;
let ultimo = 0, acumulado = 0, mini = false;

function posicao(alvo) {
  if (!alvo || alvo === document || alvo === document.documentElement || alvo === document.body) return scrollY || document.documentElement.scrollTop || 0;
  return alvo.scrollTop || 0;
}
function definir(v) {
  if (v === mini) return;
  mini = v;
  raiz.classList.toggle('nav-mini', v);
}
addEventListener('scroll', e => {
  const alvo = e.target;
  // só a rolagem da página (janela ou #main), não listas internas, folhas ou a conversa
  if (alvo !== document && alvo !== document.documentElement && !(alvo && alvo.id === 'main')) return;
  if (!celular.matches || document.querySelector('#layer .ov')) { definir(false); return; }
  const y = posicao(alvo);
  const d = y - ultimo; ultimo = y;
  if (y < 40) { acumulado = 0; definir(false); return; }
  acumulado = (Math.sign(d) === Math.sign(acumulado)) ? acumulado + d : d;
  if (acumulado > 28) definir(true);
  else if (acumulado < -16) definir(false);
}, { passive: true, capture: true });
// trocar de página ou abrir algo sempre mostra a barra inteira
addEventListener('hashchange', () => { ultimo = 0; acumulado = 0; definir(false); });
if (celular.addEventListener) celular.addEventListener('change', () => definir(false));
