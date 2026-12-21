// Movimento do app (Fase 2): entradas com direção, toque que afunda e confirmação que pula.
// Tudo por Web Animations no conteúdo novo, sem View Transitions: nada de foto da tela antiga
// sobreposta, nenhum toque bloqueado durante a animação, e qualquer animação nova termina a anterior.
// Respeita "reduzir animações" do sistema e não anima com o teclado aberto.
// Vidro: um ancestral com opacity < 1 vira a raiz do desfoque (o vidro fica "chapado" até o fim),
// então opacidade só em blocos sem vidro dentro; os outros só se movem.

const reduz = matchMedia('(prefers-reduced-motion: reduce)');
const MOLA = 'cubic-bezier(.22,1,.36,1)'; // saída rápida e pouso macio, parecido com a mola do iOS
const ativas = new Set();
let seq = 0; // conta as entradas animadas: quem já animou por outro caminho não anima de novo
let fabAnim = null;

const VIDRO = '.hj-atalho, .hm-barra, .hm-comp, .tb-btn, .trf-tb-btn, .fin-tb-btn, .fin-seg, .es-tema-seg, .tk-qa, .zzz-tabs, .hm-faixa, .glass';
// KŌBŌ 98: as entradas e toques agora são animações CSS em degraus (styles/k98). As curvas suaves daqui ficam desligadas.
const quieto = () => true;
const visivel = el => { const b = el.getBoundingClientRect(); return b.width > 0 && b.height > 0 && b.bottom > 0 && b.top < innerHeight; };
const temVidro = el => el.matches(VIDRO) || !!el.querySelector(VIDRO);

function parar() { for (const a of ativas) { try { a.finish(); } catch (e) { } } ativas.clear(); }
function anima(el, quadros, op) {
  try {
    const a = el.animate(quadros, { fill: 'backwards', ...op });
    ativas.add(a);
    const fim = () => ativas.delete(a);
    a.finished.then(fim, fim);
    return a;
  } catch (e) { return null; }
}
// entra deslocado; esmaece junto só se não houver vidro dentro
function entra(el, desloc, op) {
  const q = temVidro(el)
    ? [{ transform: desloc }, { transform: 'none' }]
    : [{ opacity: 0, transform: desloc }, { opacity: 1, transform: 'none' }];
  return anima(el, q, op);
}

// Blocos da página que entram em cascata: desce enquanto houver um único filho e pega os filhos visíveis.
function blocos(raiz, max = 7) {
  let el = raiz;
  for (let i = 0; i < 4 && el; i++) {
    const f = [...el.children].filter(x => x.offsetParent !== null);
    if (f.length !== 1) break;
    el = f[0];
  }
  if (!el) return [];
  return [...el.children].filter(x => !x.matches('.ag-fab,.fin-fab,.trf-fab,[data-act=fab],script,style') && visivel(x)).slice(0, max);
}

function fab() {
  return [...document.querySelectorAll('#main [data-act=fab], .tb-add')].find(x => !x.hidden && visivel(x) && getComputedStyle(x).display !== 'none') || null;
}
function entrarFab(atraso = 90) {
  const f = fab(); if (!f || quieto()) return;
  if (fabAnim && fabAnim.playState === 'running' && fabAnim.effect && fabAnim.effect.target === f) return;
  fabAnim = anima(f, [{ opacity: 0, scale: '.6' }, { opacity: 1, scale: '1' }], { duration: 320, delay: atraso, easing: MOLA });
}

/**
 * Anima a tela que acabou de ser desenhada.
 * rota: troca de área (Hoje, Agenda...): os blocos sobem de leve, em cascata.
 * push: abre uma sub-tela (nota, conversa, aba do ZZZ): vem da direita.
 * pop: volta de uma sub-tela: vem da esquerda.
 * dia: troca de dia na Agenda: só a lista do dia.
 * suave: só um esmaecer curto.
 * painel=true (abas internas): em push/pop move só o .tpanel/.daypanel quando existe.
 */
export function mvEntrada(tipo = 'rota', painel = false) {
  if (quieto()) return;
  const w = document.querySelector('#main > .wrap') || document.querySelector('#main > *');
  if (!w) return;
  parar(); seq++;
  if (tipo === 'dia') {
    const p = document.querySelector('#main .daypanel');
    if (!p) return;
    const itens = blocos(p, 6);
    (itens.length ? itens : [p]).forEach((el, i) => entra(el, 'translateY(8px)', { duration: 300, delay: i * 26, easing: MOLA }));
    return;
  }
  if (tipo === 'suave') {
    blocos(w, 8).forEach(el => entra(el, 'translateY(4px)', { duration: 220, easing: 'ease-out' }));
    return;
  }
  if (tipo === 'push' || tipo === 'pop') {
    const dx = tipo === 'push' ? 36 : -36;
    const alvo = painel ? (document.querySelector('#main .tpanel') || document.querySelector('#main .daypanel')) : null;
    if (alvo) { entra(alvo, `translateX(${dx}px)`, { duration: 320, easing: MOLA }); return; }
    // a tela inteira desliza (só transform); os blocos sem vidro aparecem junto
    anima(w, [{ transform: `translateX(${dx}px)` }, { transform: 'none' }], { duration: 340, easing: MOLA });
    blocos(w, 8).forEach(el => { if (!temVidro(el)) anima(el, [{ opacity: 0 }, { opacity: 1 }], { duration: 220, easing: 'ease-out' }); });
    return;
  }
  // No celular evite redimensionar painéis translúcidos a cada quadro.
  const movel = matchMedia('(max-width:760px)').matches;
  blocos(w, movel ? 4 : 7).forEach((el, i) => entra(el, movel ? 'translateY(7px)' : 'translateY(12px) scale(.985)', { duration: movel ? 260 : 420, delay: i * (movel ? 12 : 32), easing: MOLA }));
  entrarFab(movel ? 40 : 140);
}

/* ---------- sub-telas abertas por toque e Voltar ---------- */
const PUSH = new Set(['opennote', 'newnote', 'finvisao', 'hmopen', 'hmtela', 'hmhist', 'sdeck', 'hopen', 'zag', 'zwp', 'estmais']);
const ehVolta = a => /voltar$|back$/.test(a);
const assinatura = () => {
  const w = document.querySelector('#main > .wrap') || document.querySelector('#main');
  if (!w) return '';
  const cls = [...w.querySelectorAll('*')].slice(0, 30).map(e => typeof e.className === 'string' ? e.className : '').join('.');
  return location.hash + '|' + cls;
};
function depois(fn) { requestAnimationFrame(() => requestAnimationFrame(fn)); }

document.addEventListener('click', e => {
  const b = e.target && e.target.closest && e.target.closest('[data-act]');
  if (!b || !b.closest('#main')) return;
  const a = b.dataset.act;
  // finvisao de volta para o Mês é um "voltar"
  const tipo = ehVolta(a) ? 'pop' : PUSH.has(a) ? (a === 'finvisao' && b.dataset.v === 'mes' ? 'pop' : 'push') : null;
  if (!tipo) return;
  const antes = assinatura(), s0 = seq;
  depois(() => { if (seq === s0 && assinatura() !== antes) mvEntrada(tipo); });
}, true);

let hashAtual = location.hash;
addEventListener('popstate', () => {
  const antes = assinatura(), hashAntes = hashAtual, s0 = seq;
  depois(() => {
    // troca de área no Voltar já é animada pelo render da rota; aqui só as sub-telas que ninguém animou
    if (location.hash.split('/')[0] !== hashAntes.split('/')[0]) return;
    if (seq === s0 && assinatura() !== antes) mvEntrada('pop');
  });
}, true);
addEventListener('hashchange', () => { hashAtual = location.hash; });

/* ---------- confirmação que pula (check de tarefa, hábito, conta paga) ---------- */
const PULA = new Set(['tdone', 'hmarcar', 'bpay', 'zzdia', 'hdia', 'tog', 'hpasso']);
function seletorDe(b) {
  let s = `[data-act="${b.dataset.act}"]`;
  for (const [k, v] of Object.entries(b.dataset)) if (k !== 'act') s += `[data-${k.replace(/[A-Z]/g, m => '-' + m.toLowerCase())}="${CSS.escape(v)}"]`;
  return s;
}
document.addEventListener('click', e => {
  const b = e.target && e.target.closest && e.target.closest('[data-act]');
  if (!b || !PULA.has(b.dataset.act) || quieto()) return;
  const sel = seletorDe(b);
  depois(() => {
    const el = document.querySelector(sel); if (!el) return;
    const alvo = el.querySelector('svg, .tk-chk, .hb-chk, i') || el;
    anima(alvo, [{ scale: '1' }, { scale: '.8', offset: .3 }, { scale: '1.14', offset: .65 }, { scale: '1' }], { duration: 380, easing: 'ease-out' });
  });
}, true);

/* ---------- toque que afunda ---------- */
// Botões pequenos afundam (escala); linhas largas afundam pouco e clareiam.
// Espera 60 ms parado antes de afundar, para a linha não piscar quando o dedo começa a rolar.
const TOCAVEL = 'button, a[href], [role=button], label.btn, [data-act], summary';
const VIDRO_TOQUE = '.tb-btn:not(.tb-add), .hm-tb-ico, .trf-tb-btn, .fin-tb-btn, .ag-topo-btn, .es-ni';
let pressionado = null, candidato = null, timer = 0, desde = 0, x0 = 0, y0 = 0;
function afundar() {
  timer = 0; const el = candidato; candidato = null; if (!el || !el.isConnected) return;
  pressionado = el; desde = performance.now();
  // vidro líquido (navegação) cresce e acende ao toque, como no iOS; o resto afunda
  if (el.matches(VIDRO_TOQUE)) el.classList.add('mv-cresce');
  else el.classList.add(el.getBoundingClientRect().width > 200 ? 'mv-afunda-linha' : 'mv-afunda');
}
function soltar(toque) {
  if (timer) {
    clearTimeout(timer); timer = 0;
    // toque rápido (soltou antes dos 60 ms): ainda mostra o afundar, só que curto
    if (toque === true && candidato) afundar(); else candidato = null;
  }
  const el = pressionado; if (!el) return;
  pressionado = null;
  const resto = Math.max(0, 90 - (performance.now() - desde));
  setTimeout(() => {
    el.classList.remove('mv-afunda', 'mv-afunda-linha', 'mv-cresce'); el.classList.add('mv-solta');
    setTimeout(() => el.classList.remove('mv-solta'), 380);
  }, resto);
}
// KŌBŌ 98: o toque já tem resposta seca no CSS (:active em degraus, styles/k98). O "afunda e volta com mola"
// do visual antigo (classes mv-afunda, mv-afunda-linha, mv-cresce e mv-solta) fica desligado.
const TOQUE_ANTIGO = false;
document.addEventListener('pointerdown', e => {
  if (!TOQUE_ANTIGO || e.button !== 0 || reduz.matches) return;
  const el = e.target && e.target.closest && e.target.closest(TOCAVEL);
  if (!el || el.disabled || el.matches('input, textarea, select, [contenteditable], .ov') || el.closest('[contenteditable=true]')) return;
  const w = el.getBoundingClientRect().width;
  if (w > innerWidth * 0.92 && !el.matches('.btn')) return; // áreas inteiras não afundam
  if (timer) clearTimeout(timer);
  candidato = el; x0 = e.clientX; y0 = e.clientY;
  timer = setTimeout(afundar, 60);
}, { passive: true });
document.addEventListener('pointerup', () => soltar(true), { passive: true });
for (const ev of ['pointercancel', 'dragstart']) document.addEventListener(ev, () => soltar(false), { passive: true });
addEventListener('scroll', () => { if (timer || pressionado) soltar(false); }, { passive: true, capture: true });
document.addEventListener('pointermove', e => { if ((timer || pressionado) && Math.hypot(e.clientX - x0, e.clientY - y0) > 8) soltar(false); }, { passive: true });

/* ---------- botão de criar volta com mola depois que uma folha fecha ---------- */
const camada = document.getElementById('layer');
if (camada) {
  let tinha = false;
  new MutationObserver(() => {
    const tem = !!camada.firstElementChild;
    if (tinha && !tem) entrarFab(40);
    tinha = tem;
  }).observe(camada, { childList: true });
}

/* ---------- conversa: altura da barra de escrever flutuante ---------- */
// As mensagens passam por baixo da barra; o espaço no fim da lista acompanha a altura real dela
// (anexos, aprovação pendente, fila e teclado mudam a altura).
let rodapeVisto = null;
const medidor = typeof ResizeObserver === 'function' ? new ResizeObserver(ents => {
  for (const e of ents) {
    const chat = e.target.closest('.hm-chat');
    if (chat) chat.style.setProperty('--mv-rodape-h', Math.ceil(e.target.getBoundingClientRect().height) + 'px');
  }
}) : null;
function vigiarRodape() {
  const r = document.querySelector('#main .hm-chat > .hm-conv-rodape');
  if (r === rodapeVisto || !medidor) return;
  if (rodapeVisto) medidor.unobserve(rodapeVisto);
  rodapeVisto = r;
  if (r) medidor.observe(r);
}
const principal = document.getElementById('main');
if (principal) new MutationObserver(() => vigiarRodape()).observe(principal, { childList: true, subtree: true });
