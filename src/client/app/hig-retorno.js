// Estela · HIG retorno, preferências locais (texto, contraste, vibração), título que encolhe,
// "Salvando…" honesto em formulários e restauração suave de rota/rolagem.
// Roda sem backend novo; tudo fica em localStorage/sessionStorage deste aparelho.

const PREFS_KEY = 'mv.hig.prefs';
const STATE_KEY = 'mv.hig.estado';
const ESCALAS = [85, 100, 115, 130, 150, 175, 200];
const ROTAS_VALIDAS = new Set(['hoje', 'hermes', 'agenda', 'tarefas', 'notas', 'financas', 'habitos', 'estudos', 'zzz']);
const CONTRASTES = new Set(['auto', 'alto']);

let prefs = { escala: 100, vibrar: true, contraste: 'auto' };
let gravandoFn = null;
let jaRestaurou = false;
let scrollSaveT = 0;

function lerPrefs() {
  try {
    const raw = JSON.parse(localStorage.getItem(PREFS_KEY) || 'null');
    if (raw && typeof raw === 'object') {
      const escNum = Number(raw.escala);
      prefs.escala = Number.isFinite(escNum) ? Math.max(85, Math.min(200, Math.round(escNum))) : 100;
      prefs.vibrar = raw.vibrar !== false;
      prefs.contraste = CONTRASTES.has(raw.contraste) ? raw.contraste : 'auto';
    }
  } catch { }
  return prefs;
}

function gravarPrefs() {
  try {
    localStorage.setItem(PREFS_KEY, JSON.stringify(prefs));
  } catch { }
}

export function getHigPrefs() {
  return { ...prefs };
}

export function higVibrarAtivo() {
  if (!prefs.vibrar) return false;
  if (typeof gravandoFn === 'function') {
    try { if (gravandoFn()) return false; } catch { }
  }
  if (typeof document !== 'undefined' && document.getElementById('hm-rec')) return false;
  return true;
}

export function registrarGravando(fn) {
  gravandoFn = typeof fn === 'function' ? fn : null;
}

export function aplicarHigPrefs() {
  if (typeof document === 'undefined') return;
  const raiz = document.documentElement;
  const fator = Math.max(0.85, Math.min(2, (Number(prefs.escala) || 100) / 100));
  raiz.style.setProperty('--hig-escala', fator.toFixed(2));
  raiz.dataset.escala = String(prefs.escala);
  raiz.classList.toggle('hig-texto-grande', prefs.escala >= 130);
  raiz.classList.toggle('hig-texto-xg', prefs.escala >= 165);
  if (prefs.contraste === 'alto') raiz.dataset.contraste = 'alto';
  else delete raiz.dataset.contraste;
  sincronizarControlesPrefs();
}

export function setHigEscala(valor) {
  const n = Math.max(85, Math.min(200, Math.round(Number(valor) || 100)));
  prefs.escala = n;
  gravarPrefs();
  aplicarHigPrefs();
  return n;
}

export function setHigVibrar(ativo) {
  prefs.vibrar = !!ativo;
  gravarPrefs();
  sincronizarControlesPrefs();
  return prefs.vibrar;
}

export function setHigContraste(modo) {
  prefs.contraste = CONTRASTES.has(modo) ? modo : 'auto';
  gravarPrefs();
  aplicarHigPrefs();
  return prefs.contraste;
}

function sincronizarControlesPrefs() {
  if (typeof document === 'undefined') return;
  const valEl = document.getElementById('hig-escala-val');
  if (valEl) valEl.textContent = `${prefs.escala}%`;
  const rng = document.getElementById('hig-escala-rng');
  if (rng && String(rng.value) !== String(prefs.escala)) rng.value = String(prefs.escala);
  document.querySelectorAll('[data-hig-escala]').forEach(b => {
    b.setAttribute('aria-pressed', String(Number(b.dataset.higEscala) === prefs.escala));
  });
  document.querySelectorAll('[data-hig-contraste]').forEach(b => {
    b.setAttribute('aria-pressed', String(b.dataset.higContraste === prefs.contraste));
  });
  const vib = document.getElementById('hig-vibrar-sw');
  if (vib) vib.checked = !!prefs.vibrar;
}

// Bloco de controles para a folha Aparência e ajustes (aplicação imediata, sem rascunho pendente).
export function higAjustesHTML() {
  const escCur = prefs.escala;
  const atalhos = [
    [85, 'Menor'],
    [100, 'Padrão'],
    [130, 'Grande'],
    [175, 'Muito grande'],
    [200, 'Máximo'],
  ];
  return `
  <div class="es-tema-row hig-pref-bloco">
    <div class="hig-pref-topo">
      <span class="es-tema-lbl" id="hig-escala-lbl">Tamanho do texto</span>
      <span class="hig-pref-val num" id="hig-escala-val">${escCur}%</span>
    </div>
    <input type="range" id="hig-escala-rng" class="hig-range" min="85" max="200" step="5" value="${escCur}" aria-labelledby="hig-escala-lbl" aria-valuetext="${escCur} por cento">
    <div class="chips hig-escala-chips" role="group" aria-label="Atalhos de tamanho do texto">
      ${atalhos.map(([v, rot]) => `<button type="button" class="chip" data-hig-escala="${v}" aria-pressed="${escCur === v}">${rot}</button>`).join('')}
    </div>
    <p class="hig-pref-dica">Ajusta a leitura das listas, formulários e conversa mantendo a barra de navegação estável.</p>
  </div>
  <div class="es-tema-row hig-pref-bloco">
    <span class="es-tema-lbl" id="hig-contraste-lbl">Contraste</span>
    <div class="es-tema-seg" role="group" aria-labelledby="hig-contraste-lbl">
      <button type="button" class="es-tema-btn" data-hig-contraste="auto" aria-pressed="${prefs.contraste === 'auto'}">Padrão</button>
      <button type="button" class="es-tema-btn" data-hig-contraste="alto" aria-pressed="${prefs.contraste === 'alto'}">Alto contraste</button>
    </div>
  </div>
  <div class="hig-pref-switch-wrap">
    <label class="inl hig-pref-sw-row" for="hig-vibrar-sw">
      <span class="hig-pref-sw-txt">
        <span class="es-tema-lbl">Retorno tátil (vibração)</span>
        <span class="hig-pref-dica">Pulsos curtos ao concluir, avisar ou errar. Fica mudo durante gravação de voz.</span>
      </span>
      <input type="checkbox" id="hig-vibrar-sw" class="ck" data-hig-vibrar="1"${prefs.vibrar ? ' checked' : ''}>
    </label>
  </div>`;
}

/* ---------- Título grande que encolhe ao rolar #main (item 7) ---------- */
function syncTituloCompacto() {
  const raiz = document.documentElement;
  const main = document.getElementById('main');
  if (!main) return;
  const y = main.scrollTop || 0;
  const compacto = y > 28;
  if (raiz.classList.contains('ph-min') !== compacto) {
    raiz.classList.toggle('ph-min', compacto);
  }
}

/* ---------- Estado de rota e rolagem (item 16) ---------- */
function rotaAtualHash() {
  const h = (location.hash || '').replace(/^#/, '').split('/')[0];
  return ROTAS_VALIDAS.has(h) ? h : 'hoje';
}

function salvarEstadoSessao() {
  const main = document.getElementById('main');
  if (!main) return;
  const rota = rotaAtualHash();
  let mapa = {};
  try {
    const prev = JSON.parse(sessionStorage.getItem(STATE_KEY) || 'null');
    if (prev && typeof prev === 'object' && prev.scroll && typeof prev.scroll === 'object') {
      mapa = prev.scroll;
    }
  } catch { }
  mapa[rota] = Math.max(0, Math.round(main.scrollTop || 0));
  try {
    sessionStorage.setItem(STATE_KEY, JSON.stringify({
      rota,
      scroll: mapa,
      at: Date.now(),
    }));
  } catch { }
}

function temLinkProfundoOuAviso() {
  const sp = new URLSearchParams(location.search || '');
  if (sp.get('conv') || sp.get('conversa') || sp.get('estela') || sp.get('rota')) return true;
  if (location.hash && location.hash !== '#' && location.hash !== '#hoje') return true;
  try {
    const alvo = sessionStorage.getItem('mv.hermes.alvoConv');
    if (alvo) return true;
  } catch { }
  return false;
}

export function restaurarPosicaoInicial() {
  if (jaRestaurou) return;
  jaRestaurou = true;
  let st = null;
  try {
    st = JSON.parse(sessionStorage.getItem(STATE_KEY) || 'null');
  } catch { st = null; }
  if (!st || typeof st !== 'object') return;
  // Expira após 12h para não surpreender ao abrir no dia seguinte
  if (st.at && Date.now() - st.at > 12 * 3600 * 1000) return;

  const deepLink = temLinkProfundoOuAviso();
  if (!deepLink && st.rota && ROTAS_VALIDAS.has(st.rota) && st.rota !== 'hoje' && !location.hash) {
    try {
      history.replaceState(null, '', '#' + st.rota);
      dispatchEvent(new Event('hashchange'));
    } catch { }
  }
  const alvoRota = rotaAtualHash();
  const y = Number(st.scroll && st.scroll[alvoRota]);
  if (Number.isFinite(y) && y > 0) {
    const main = document.getElementById('main');
    if (!main || st.rota !== alvoRota || location.search.includes('conversa=')) return;
    const ac = new AbortController();
    const encerrar = () => ac.abort();
    for (const ev of ['pointerdown', 'wheel', 'keydown', 'hashchange']) {
      addEventListener(ev, encerrar, { once: true, passive: true, signal: ac.signal });
    }
    const fim = performance.now() + 2000;
    const tentar = () => {
      if (ac.signal.aborted || alvoRota !== rotaAtualHash()) return encerrar();
      const max = main.scrollHeight - main.clientHeight;
      if (max < y && performance.now() < fim) { setTimeout(tentar, 90); return; }
      main.scrollTop = Math.max(0, Math.min(y, max));
      syncTituloCompacto();
      encerrar();
    };
    requestAnimationFrame(tentar);
  }
}

/* ---------- "Salvando…" honesto no botão principal durante submit (item 8) ---------- */
function ligarFeedbackSubmit() {
  document.addEventListener('submit', e => {
    const form = e.target;
    if (!(form instanceof HTMLFormElement) || !form.closest('#layer')) return;
    const btn = form.querySelector('.btn.pri[type="submit"], .btn.pri:not([type])');
    if (!btn || btn.disabled) return;
    // O próprio fluxo assíncrono controla disabled e o rótulo. Não substitua SVGs.
    if (form.dataset.form === 'gedit') return;
    btn.classList.add('is-saving');
    btn.setAttribute('aria-busy', 'true');
    requestAnimationFrame(() => {
      if (!btn.isConnected) return;
      const fim = () => {
        btn.classList.remove('is-saving');
        btn.removeAttribute('aria-busy');
      };
      if (!btn.disabled) return fim();
      const obs = new MutationObserver(() => {
        if (!btn.disabled) { obs.disconnect(); fim(); }
      });
      obs.observe(btn, { attributes: true, attributeFilter: ['disabled'] });
    });
  }, true);
}

/* ---------- Inicialização ---------- */
lerPrefs();
aplicarHigPrefs();

function iniciar() {
  aplicarHigPrefs();
  ligarFeedbackSubmit();

  const main = document.getElementById('main');
  if (main) {
    main.addEventListener('scroll', () => {
      syncTituloCompacto();
      clearTimeout(scrollSaveT);
      scrollSaveT = setTimeout(salvarEstadoSessao, 180);
    }, { passive: true });
    // Observa o primeiro render real do conteúdo em #main para restaurar aba/rolagem
    const obs = new MutationObserver(() => {
      if (main.firstElementChild) {
        obs.disconnect();
        restaurarPosicaoInicial();
      }
    });
    if (main.firstElementChild) restaurarPosicaoInicial();
    else obs.observe(main, { childList: true });
  }

  addEventListener('hashchange', () => {
    document.documentElement.classList.remove('ph-min');
    setTimeout(syncTituloCompacto, 40);
  });

  addEventListener('pagehide', salvarEstadoSessao);
  document.addEventListener('visibilitychange', () => {
    if (document.visibilityState === 'hidden') salvarEstadoSessao();
  });

  addEventListener('storage', e => {
    if (e.key === PREFS_KEY) {
      lerPrefs();
      aplicarHigPrefs();
    }
  });

  // Delegação de eventos dos controles de preferências HIG (aplicação imediata)
  document.addEventListener('input', e => {
    if (e.target && e.target.id === 'hig-escala-rng') {
      setHigEscala(e.target.value);
    }
  });
  document.addEventListener('change', e => {
    if (e.target && e.target.id === 'hig-vibrar-sw') {
      setHigVibrar(e.target.checked);
    }
  });
  document.addEventListener('click', e => {
    const bEsc = e.target && e.target.closest && e.target.closest('[data-hig-escala]');
    if (bEsc) {
      setHigEscala(bEsc.dataset.higEscala);
      return;
    }
    const bCon = e.target && e.target.closest && e.target.closest('[data-hig-contraste]');
    if (bCon) {
      setHigContraste(bCon.dataset.higContraste);
    }
  });
}

if (typeof document !== 'undefined') {
  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', iniciar, { once: true });
  } else {
    iniciar();
  }
}
