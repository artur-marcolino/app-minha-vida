// Movimento do chat: envio da mensagem, texto que chega aos poucos e teclado do celular.
const reduzir = matchMedia('(prefers-reduced-motion: reduce)');
const curva = 'cubic-bezier(.2,.75,.25,1)';
export function enviarBolha(id, origem) {
  const alvo = document.querySelector(`.hm-msg[data-mid="${CSS.escape(id)}"] .hm-bubble`);
  if (!alvo || !origem || reduzir.matches) return;
  const fim = alvo.getBoundingClientRect();
  const dy = Math.max(0, origem.bottom - fim.bottom);
  const dx = (origem.left - fim.left) * .45;
  alvo.dataset.enviando = '1';
  const anim = alvo.animate([{ transform:`translate(${dx}px,${dy}px) scale(.94)`, opacity:.25 },
    { transform:'none', opacity:1 }], {duration:250, easing:curva});
  anim.onfinish = anim.oncancel = () => { delete anim.effect.target.dataset.enviando; };
}

// Anima apenas o sufixo novo, sem dividir o Markdown nem reapagar o texto anterior.
export function revelarTexto(el, anterior) {
  if (!el || reduzir.matches || !el.textContent.startsWith(anterior)) return;
  const walker = document.createTreeWalker(el, NodeFilter.SHOW_TEXT);
  let n = anterior.length;
  for (let no = walker.nextNode(); no; no = walker.nextNode()) {
    if (n >= no.length) { n -= no.length; continue; }
    const novo = n ? no.splitText(n) : no;
    const faixa = document.createElement('span');
    novo.replaceWith(faixa);
    faixa.append(novo);
    faixa.animate([{opacity:.25},{opacity:1}], {duration:165, easing:'ease-out'});
    walker.currentNode = novo;
    n = 0;
  }
}

// No Chrome Android, o teclado passa por cima da janela (ela não é redimensionada) e a casca reserva a altura dele:
// --hm-teclado vira o padding de .app em styles/k98/casca.css. Só os campos da Rami usam isso; formulários ficam com o navegador.
export function instalarTeclado(sincronizar) {
  const vk = navigator.virtualKeyboard;
  if (!vk || !('overlaysContent' in vk)) return;
  const raiz = document.documentElement;
  const celular = matchMedia('(max-width:760px)');
  let ativo = false, encerramento;
  const aplicar = () => {
    if (!ativo) return;
    // O retângulo pode terminar antes do fim da janela (barra de gestos do Android). Só o teclado flutuante, no meio da
    // tela, não reserva espaço. Se a janela também encolheu, a conta dá zero e não desconta duas vezes.
    const rect = vk.boundingRect;
    const h = rect.height && rect.bottom >= innerHeight - 80 ? Math.max(0, Math.round(innerHeight - rect.top)) : 0;
    raiz.style.setProperty('--hm-teclado', `${h}px`);
    raiz.classList.toggle('hm-teclado', h > 0);
    sincronizar();
    if (h) mostrarCampo();
    if (!h && !document.activeElement?.matches('#hm-input,#hj-input')) foco();
  };
  const foco = () => {
    clearTimeout(encerramento);
    const usar = celular.matches && document.activeElement?.matches('#hm-input,#hj-input');
    if (!!usar === ativo) return;
    try { vk.overlaysContent = !!usar; } catch { return; }
    ativo = !!usar && vk.overlaysContent;
    if (ativo) aplicar();
    else {
      raiz.classList.remove('hm-teclado');
      raiz.style.removeProperty('--hm-teclado');
      sincronizar();
    }
  };
  // Ao entrar no campo, reservar já. Ao sair, esperar o teclado descer: tocar em Enviar tira o foco antes do click, e
  // se a caixa descesse nesse instante o toque cairia fora do botão e a mensagem não sairia.
  const mudou = () => {
    clearTimeout(encerramento);
    if (document.activeElement?.matches('#hm-input,#hj-input')) foco();
    else encerramento = setTimeout(foco, vk.boundingRect.height ? 350 : 0);
  };
  document.addEventListener('focusin', mudou, true);
  document.addEventListener('focusout', mudou, true);
  celular.addEventListener('change', foco);
  vk.addEventListener('geometrychange', aplicar);
  window.addEventListener('resize', aplicar);
  window.addEventListener('pageshow', foco);
  window.addEventListener('hashchange', foco);
}

// No Hoje o campo fica no meio de uma página que rola: com o teclado aberto, trazer a caixa inteira para a parte livre.
export function mostrarCampo() {
  const campo = document.activeElement;
  if (campo?.id === 'hj-input') campo.closest('.hj-rodape')?.scrollIntoView({ block: 'nearest' });
}

// Chrome pode redimensionar o layout ou apenas a área visível. Compensar só a diferença.
let altura = innerHeight, largura = innerWidth, ultima = 0;
const movimentos = new WeakMap();
export function ajustarTeclado(noFim, ultimaRolagem) {
  const painel = document.getElementById('hm-chat-pane');
  const barra = painel?.querySelector('.hm-foot');
  const vv = window.visualViewport;
  if (!barra || (vv && vv.scale !== 1)) return;
  const h = Math.round(vv ? vv.height + vv.offsetTop : innerHeight);
  const delta = altura - h;
  const agora = performance.now();
  const salto = Math.abs(delta) > 100 && largura === innerWidth && innerWidth <= 760;
  altura = h; largura = innerWidth;
  const corte = Math.max(0, innerHeight - h);
  painel.style.maxHeight = corte ? `calc(100% - ${corte}px)` : '';
  if (!delta) return;
  const caixa = painel.querySelector('#hm-msgs');
  // Uma conversa curta não se move ao encolher a tela. Animar só o que rolou.
  const max = caixa ? Math.max(0, caixa.scrollHeight - caixa.clientHeight) : 0;
  const rolagem = noFim && caixa ? max - ultimaRolagem : 0;
  for (const [el, distancia] of [[barra,delta],[caixa?.parentElement,rolagem]]) {
    if (!el) continue;
    const anterior = movimentos.get(el);
    const emCurso = anterior?.playState === 'running';
    const restante = emCurso ? parseFloat(getComputedStyle(el).translate.split(' ')[1]) || 0 : 0;
    anterior?.cancel();
    // A faixa de sugestões pode ajustar a altura no meio da subida. Continuar da posição visível.
    // Se o Android já fornece vários passos pequenos, acompanhar sem uma segunda animação.
    if (!reduzir.matches && distancia && (emCurso || (salto && agora - ultima > 75))) {
      const de = distancia + restante;
      const duration = Math.min(240, Math.max(80, Math.abs(de) * .75));
      movimentos.set(el, el.animate([{translate:`0 ${de}px`},{translate:'0 0'}],
        {duration, easing:'cubic-bezier(.22,.61,.35,1)'}));
    }
  }
  ultima = agora;
}
