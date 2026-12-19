// Só rótulos conhecidos chegam à interface. Nunca mostramos argumentos ou saídas.
const atividades = [
  [/minha_vida\.py["']?\s+agenda-criar\b/i, 'Agendando compromisso', 'Agendou o compromisso'],
  [/minha_vida\.py["']?\s+agenda\b/i, 'Consultando a agenda', 'Consultou a agenda'],
  [/arquivo transcrever\b/i, 'Transcrevendo áudio', 'Transcreveu o áudio'],
  [/arquivo enviar\b/i, 'Enviando arquivo', 'Enviou o arquivo'],
  [/arquivo baixar\b/i, 'Abrindo anexo', 'Abriu o anexo'],
  [/\blistar tasks\b/i, 'Conferindo tarefas', 'Conferiu as tarefas'],
  [/\blistar notes\b/i, 'Lendo notas', 'Leu as notas'],
  [/\blistar (tx|bills)\b/i, 'Conferindo finanças', 'Conferiu as finanças'],
  [/\bcriar tasks\b/i, 'Criando tarefa', 'Criou uma tarefa'],
  [/\bcriar notes\b/i, 'Salvando nota', 'Salvou uma nota'],
  [/\b(?:npm (?:run )?test|pytest|node --test)\b/, 'Testando alterações', 'Testou as alterações'],
  [/\bnpm run build\b/, 'Preparando o app', 'Preparou o app'],
  [/\bgit (status|diff|log)\b/, 'Conferindo mudanças', 'Conferiu as mudanças'],
  [/\bff(?:mpeg|probe)\b/, 'Analisando mídia', 'Analisou a mídia'],
];
export function atividade(tool, previa) {
  if (!['terminal','bash','shell','execute_code'].includes(tool)) return '';
  return atividades.find(([re]) => re.test(String(previa || '')))?.[1] || '';
}
export function atividadeFeita(rotulo) {
  return atividades.find(([, nome]) => nome === rotulo)?.[2];
}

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

// No Chrome Android, manter a janela e o papel de parede inteiros atrás do teclado.
// Só os três campos da Estela assumem a área do teclado; formulários usam o navegador.
export function instalarTeclado(sincronizar) {
  const vk = navigator.virtualKeyboard;
  if (!vk || !('overlaysContent' in vk)) return;
  const raiz = document.documentElement;
  const celular = matchMedia('(max-width:760px)');
  let ativo = false, encerramento;
  const aplicar = () => {
    if (!ativo) return;
    const rect = vk.boundingRect;
    const h = rect.height && rect.bottom >= innerHeight - 2 ? Math.max(0, innerHeight - rect.top) : 0;
    raiz.style.setProperty('--hm-teclado', `${h}px`);
    raiz.classList.toggle('hm-teclado', h > 0);
    sincronizar();
    if (!h && !document.activeElement?.matches('#hm-input,#hj-input')) foco();
  };
  const foco = () => {
    clearTimeout(encerramento);
    const usar = celular.matches && document.activeElement?.matches('#hm-input,#hj-input');
    if (!!usar === ativo) return;
    try { vk.overlaysContent = !!usar; } catch { return; }
    ativo = !!usar && vk.overlaysContent;
    raiz.classList.toggle('hm-sobreposto', ativo);
    if (ativo) aplicar();
    else {
      raiz.classList.remove('hm-teclado');
      raiz.style.removeProperty('--hm-teclado');
      sincronizar();
    }
  };
  document.addEventListener('focusin', foco, true);
  document.addEventListener('focusout', () => {
    // Não devolver o controle da janela no meio da descida do teclado.
    clearTimeout(encerramento);
    encerramento = setTimeout(foco, vk.boundingRect.height ? 350 : 0);
  }, true);
  celular.addEventListener('change', foco);
  vk.addEventListener('geometrychange', aplicar);
  window.addEventListener('pageshow', foco);
  window.addEventListener('hashchange', foco);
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
