// Estela · HIG proteção de rascunho em folhas editáveis (item 2).
// Guarda os valores iniciais reais (inclusive campos sem name e chips aria-pressed),
// intercepta somente saídas manuais (X, fundo, Escape, Voltar, arrasto) e exibe
// confirmação embutida na própria folha (Salvar / Descartar / Continuar editando)
// sem abrir segunda camada e sem bloquear o closeLayer() programático pós-save/exclusão.

import { buzz } from './ajudantes.js';
import { closeLayer, pushHist, registerCloseGuard } from './dialogos.js';

const snapshots = new WeakMap();
const lastFocused = new WeakMap();

const IGNORAR_SEL = '.gav, .cmdk, .ctx, .zag-page, [data-no-draft="1"], [aria-label="Rami e ajustes"]';

function ehFormEditavel(dlg) {
  if (!dlg || dlg.tagName !== 'FORM') return false;
  if (dlg.matches(IGNORAR_SEL)) return false;
  // Apenas formulários reais que possuem campos editáveis não-somente-leitura
  const campos = dlg.querySelectorAll('input:not([type="hidden"]):not([disabled]), textarea:not([disabled]), select:not([disabled])');
  return campos.length > 0;
}

function capturarEstado(form) {
  const partes = [];
  const campos = form.querySelectorAll('input, textarea, select');
  campos.forEach((el, idx) => {
    if (el.disabled) return;
    const tag = el.tagName;
    const type = (el.type || '').toLowerCase();
    const chave = el.id || el.name || `${tag}:${idx}`;
    if (type === 'checkbox' || type === 'radio') {
      partes.push(`${chave}=${el.checked ? '1' : '0'}:${el.value}`);
    } else if (type === 'file') {
      const names = el.files ? [...el.files].map(f => `${f.name}:${f.size}`).join(',') : '';
      partes.push(`${chave}=file:${names}`);
    } else if (tag === 'SELECT' && el.multiple) {
      const vals = [...el.selectedOptions].map(o => o.value).join(',');
      partes.push(`${chave}=${vals}`);
    } else {
      partes.push(`${chave}=${el.value}`);
    }
  });
  // Chips e botões de estado sem name (ex.: prazo rápido, categorias sugeridas)
  const chips = form.querySelectorAll('[aria-pressed]');
  chips.forEach((el, idx) => {
    const k = el.id || `${el.dataset.act || 'chip'}:${el.dataset.v || idx}`;
    partes.push(`p:${k}=${el.getAttribute('aria-pressed')}`);
  });
  return partes.join('\u001f');
}

function registrarForm(form) {
  if (!ehFormEditavel(form) || snapshots.has(form)) return;
  // Captura logo após montagem inicial da folha
  snapshots.set(form, capturarEstado(form));
}

function estaSujo(form) {
  if (!ehFormEditavel(form)) return false;
  if (!snapshots.has(form)) return false;
  return capturarEstado(form) !== snapshots.get(form);
}

function fecharPromptEmbutido(form, restaurarFoco = true) {
  const ov = form && form.querySelector('.hig-rasc-ov');
  if (ov) {
    ov.remove();
    for (const child of form.querySelectorAll(':scope > [data-hig-pausa]')) {
      child.inert = false; delete child.dataset.higPausa;
    }
  }
  if (restaurarFoco && form) {
    const prev = lastFocused.get(form);
    if (prev && prev.isConnected && !prev.disabled) {
      try { prev.focus({ preventScroll: true }); } catch { }
    } else {
      try { form.focus({ preventScroll: true }); } catch { }
    }
  }
}

function abrirPromptEmbutido(form, { fromPop = false, skipBack = false } = {}) {
  if (form.querySelector('.hig-rasc-ov')) return;

  const cur = document.activeElement;
  if (cur instanceof HTMLElement && form.contains(cur)) {
    lastFocused.set(form, cur);
  }

  // No popstate a entrada mvLayer já saiu do histórico; recoloca uma entrada para manter a pilha íntegra.
  if (fromPop) {
    pushHist({ mvLayer: 1 });
  }

  const ov = document.createElement('div');
  ov.className = 'hig-rasc-ov';
  ov.setAttribute('role', 'alertdialog');
  ov.setAttribute('aria-modal', 'true');
  ov.setAttribute('aria-labelledby', 'hig-rasc-ttl');
  ov.setAttribute('aria-describedby', 'hig-rasc-desc');

  const card = document.createElement('div');
  card.className = 'hig-rasc-card';

  const ttl = document.createElement('h3');
  ttl.id = 'hig-rasc-ttl';
  ttl.className = 'hig-rasc-ttl';
  ttl.textContent = 'Alterações não salvas';

  const desc = document.createElement('p');
  desc.id = 'hig-rasc-desc';
  desc.className = 'hig-rasc-desc';
  desc.textContent = 'Você mudou este formulário. O que deseja fazer?';

  const acoes = document.createElement('div');
  acoes.className = 'hig-rasc-acoes';

  const btnSalvar = document.createElement('button');
  btnSalvar.type = 'button';
  btnSalvar.className = 'btn pri hig-rasc-btn';
  btnSalvar.textContent = 'Salvar';

  const btnDescartar = document.createElement('button');
  btnDescartar.type = 'button';
  btnDescartar.className = 'btn danger hig-rasc-btn';
  btnDescartar.textContent = 'Descartar';

  const btnCont = document.createElement('button');
  btnCont.type = 'button';
  btnCont.className = 'btn hig-rasc-btn';
  btnCont.textContent = 'Continuar editando';

  btnSalvar.addEventListener('click', ev => {
    ev.preventDefault();
    ev.stopPropagation();
    if (form.dataset.higSubmitting === '1') return;
    form.dataset.higSubmitting = '1';
    btnSalvar.disabled = true;
    fecharPromptEmbutido(form, false);
    try {
      if (typeof form.requestSubmit === 'function') form.requestSubmit();
      else form.dispatchEvent(new Event('submit', { bubbles: true, cancelable: true }));
    } finally {
      setTimeout(() => {
        if (form.isConnected) delete form.dataset.higSubmitting;
      }, 350);
    }
  });

  btnDescartar.addEventListener('click', ev => {
    ev.preventDefault();
    ev.stopPropagation();
    buzz(buzz.sel);
    fecharPromptEmbutido(form, false);
    // closeLayer programático nunca é interceptado; como fromPop já reempilhou mvLayer, fecha normalmente
    closeLayer(false, !!skipBack);
  });

  btnCont.addEventListener('click', ev => {
    ev.preventDefault();
    ev.stopPropagation();
    fecharPromptEmbutido(form, true);
  });

  ov.addEventListener('click', ev => {
    if (ev.target === ov) {
      ev.stopPropagation();
      fecharPromptEmbutido(form, true);
    }
  });

  acoes.append(btnSalvar, btnDescartar, btnCont);
  // Cabeçalho de confirmação (amarelo, como CONFIRMAR.DLG na prancha)
  const barra = document.createElement('div');
  barra.className = 'bar err';
  barra.innerHTML = '<span>CONFIRMAR.DLG</span>';
  card.append(barra, ttl, desc, acoes);
  ov.append(card);
  for (const child of form.children) {
    if (!child.inert) { child.inert = true; child.dataset.higPausa = '1'; }
  }
  ov.addEventListener('keydown', e => {
    if (e.key !== 'Tab') return;
    const btns = [btnSalvar, btnDescartar, btnCont];
    e.preventDefault(); e.stopPropagation();
    btns[(btns.indexOf(document.activeElement) + (e.shiftKey ? 2 : 1)) % 3].focus();
  });
  form.append(ov);

  buzz(buzz.aviso);
  requestAnimationFrame(() => {
    try { btnCont.focus({ preventScroll: true }); } catch { }
  });
}

function guardaFechamentoManual({ fromPop = false, skipBack = false } = {}) {
  const layer = document.getElementById('layer');
  if (!layer) return true;
  const ov = layer.firstElementChild;
  if (!ov || !ov.classList.contains('ov') || ov.dataset.closing) return true;
  const form = ov.querySelector(':scope > form.dlg');
  if (!form || !ehFormEditavel(form)) return true;

  // Se o alerta de rascunho já estiver visível, Escape ou Voltar volta para a edição sem descartar.
  if (form.querySelector('.hig-rasc-ov')) {
    if (fromPop) pushHist({ mvLayer: 1 });
    fecharPromptEmbutido(form, true);
    return false;
  }

  if (!estaSujo(form)) return true;

  abrirPromptEmbutido(form, { fromPop, skipBack });
  return false;
}

function varrerLayer(layer) {
  if (!layer) return;
  const form = layer.querySelector('.ov:not([data-closing]) > form.dlg');
  if (form) registrarForm(form);
}

function iniciar() {
  registerCloseGuard(guardaFechamentoManual);
  const layer = document.getElementById('layer');
  if (!layer) return;
  varrerLayer(layer);
  new MutationObserver(() => varrerLayer(layer)).observe(layer, { childList: true });
}

if (typeof document !== 'undefined') {
  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', iniciar, { once: true });
  } else {
    iniciar();
  }
}
