// Papel de parede (aparência): uma imagem do dono atrás de todo o app, com o vidro na frente.
// Fica só neste aparelho (IndexedDB), reduzida para no máximo 1600 px e JPEG, e nunca vai para o servidor.
import { esc } from './base.js';

const DB = 'estela-papel', LOJA = 'papel', CHAVE = 'atual', PREF = 'mv.papel';
const NIVEIS = [['pouco', 'Pouco'], ['medio', 'Médio'], ['muito', 'Muito']];
let urlAtual = null;

function pref() { try { return JSON.parse(localStorage.getItem(PREF) || '{}') || {}; } catch (e) { return {}; } }
function salvarPref(p) { try { localStorage.setItem(PREF, JSON.stringify(p)); } catch (e) { } }

function abrir() {
  return new Promise((res, rej) => {
    const r = indexedDB.open(DB, 1);
    r.onupgradeneeded = () => r.result.createObjectStore(LOJA);
    r.onsuccess = () => res(r.result);
    r.onerror = () => rej(r.error);
  });
}
async function op(modo, fn) {
  const db = await abrir();
  try {
    return await new Promise((res, rej) => {
      const t = db.transaction(LOJA, modo); const req = fn(t.objectStore(LOJA));
      t.oncomplete = () => res(req && req.result); t.onerror = () => rej(t.error); t.onabort = () => rej(t.error);
    });
  } finally { db.close(); }
}
const ler = () => op('readonly', s => s.get(CHAVE)).catch(() => null);
const apagar = () => op('readwrite', s => { s.delete(CHAVE + '-desfoque'); return s.delete(CHAVE); }).catch(() => { });

// Reduz a foto: o fundo não precisa de mais que a tela, e arquivo menor abre mais rápido.
async function preparar(arquivo) {
  // lê só o tamanho antes; a decodificação já sai reduzida (foto de 50 MP não estoura a memória)
  const url = URL.createObjectURL(arquivo);
  let w, h;
  try {
    const im = new Image(); im.src = url;
    await new Promise((res, rej) => { im.onload = res; im.onerror = rej; });
    w = im.naturalWidth; h = im.naturalHeight;
  } finally { URL.revokeObjectURL(url); }
  if (!w || !h) throw new Error('sem tamanho');
  const MAX = 1600, k = Math.min(1, MAX / Math.max(w, h));
  const bmp = await createImageBitmap(arquivo, { resizeWidth: Math.max(1, Math.round(w * k)), resizeHeight: Math.max(1, Math.round(h * k)), resizeQuality: 'high' });
  return paraJpeg(bmp, bmp.width, bmp.height);
}
function paraJpeg(fonte, w, h, desfoque = 0) {
  const cv = document.createElement('canvas');
  cv.width = w; cv.height = h;
  const ctx = cv.getContext('2d');
  if (desfoque) { ctx.filter = `blur(${desfoque}px)`; ctx.drawImage(fonte, -desfoque * 2, -desfoque * 2, w + desfoque * 4, h + desfoque * 4); }
  else ctx.drawImage(fonte, 0, 0, w, h);
  if (fonte.close) fonte.close();
  return new Promise((res, rej) => cv.toBlob(b => b ? res(b) : rej(new Error('sem imagem')), 'image/jpeg', 0.86));
}
// Versão desfocada feita uma vez no canvas (menor, 900 px): no CSS o filter custaria a cada quadro.
async function desfocada() {
  const pronta = await op('readonly', s => s.get(CHAVE + '-desfoque')).catch(() => null);
  if (pronta) return pronta;
  const orig = await ler(); if (!orig) return null;
  const bmp = await createImageBitmap(orig);
  const k = Math.min(1, 900 / Math.max(bmp.width, bmp.height));
  const b = await paraJpeg(bmp, Math.round(bmp.width * k), Math.round(bmp.height * k), 14);
  await op('readwrite', s => s.put(b, CHAVE + '-desfoque')).catch(() => { });
  return b;
}

export async function aplicarPapel() {
  const p = pref(), raiz = document.documentElement;
  raiz.dataset.papelNivel = NIVEIS.some(n => n[0] === p.escuro) ? p.escuro : 'medio';
  const b = p.on ? (p.desfoque ? (await desfocada().catch(() => null)) || await ler() : await ler()) : null;
  if (urlAtual) { URL.revokeObjectURL(urlAtual); urlAtual = null; }
  if (!b) { raiz.classList.remove('tem-papel'); raiz.style.removeProperty('--mv-papel'); return false; }
  urlAtual = URL.createObjectURL(b);
  raiz.style.setProperty('--mv-papel', `url("${urlAtual}")`);
  raiz.classList.add('tem-papel');
  return true;
}

export function papelControlesHTML() {
  const p = pref(), tem = document.documentElement.classList.contains('tem-papel');
  const esc2 = p.escuro || 'medio';
  return `<div class="mv-papel" id="mv-papel">
  <div class="mv-papel-topo">
   <span class="mv-papel-prev${tem ? ' tem' : ''}" aria-hidden="true"></span>
   <div class="mv-papel-txt"><b>Papel de parede</b><p class="meta mt-1">${tem ? 'Sua imagem fica atrás do app, com o vidro na frente. Só neste aparelho.' : 'Escolha uma imagem para ficar atrás do app, com o vidro na frente.'}</p></div>
  </div>
  <div class="btns"><label class="btn sm" for="mpapel">${tem ? 'Trocar imagem' : 'Escolher imagem'}</label><input type="file" id="mpapel" class="sr-only" accept="image/png,image/jpeg,image/webp">${tem ? '<button type="button" class="btn sm" data-papel="remover">Remover</button>' : ''}</div>
  ${tem ? `<div class="es-tema-row"><span class="es-tema-lbl" id="mv-papel-esc">Escurecer</span><div class="es-tema-seg" role="group" aria-labelledby="mv-papel-esc">${NIVEIS.map(([v, l]) => `<button type="button" class="es-tema-btn" data-papel-escuro="${v}" aria-pressed="${esc2 === v}">${esc(l)}</button>`).join('')}</div></div>
  <div class="es-tema-row"><span class="es-tema-lbl" id="mv-papel-des">Desfocar</span><div class="es-tema-seg" role="group" aria-labelledby="mv-papel-des"><button type="button" class="es-tema-btn" data-papel-desfoque="0" aria-pressed="${!p.desfoque}">Não</button><button type="button" class="es-tema-btn" data-papel-desfoque="1" aria-pressed="${!!p.desfoque}">Sim</button></div></div>` : ''}
 </div>`;
}
function redesenhar() { const el = document.getElementById('mv-papel'); if (el) el.outerHTML = papelControlesHTML(); }
function aviso(msg) { const t = document.createElement('div'); t.className = 'toast glass'; t.setAttribute('role', 'status'); t.textContent = msg; document.body.appendChild(t); setTimeout(() => t.remove(), 3200); }

document.addEventListener('change', async e => {
  const inp = e.target;
  if (!inp || inp.id !== 'mpapel' || !inp.files || !inp.files[0]) return;
  try {
    const blob = await preparar(inp.files[0]);
    await op('readwrite', s => { s.delete(CHAVE + '-desfoque'); return s.put(blob, CHAVE); });
    salvarPref({ ...pref(), on: true });
    await aplicarPapel();
    redesenhar();
  } catch (err) { aviso('Não consegui usar essa imagem. Tente outra (JPG, PNG ou WebP).'); }
  finally { inp.value = ''; }
});
document.addEventListener('click', async e => {
  const b = e.target && e.target.closest && e.target.closest('#mv-papel [data-papel], #mv-papel [data-papel-escuro], #mv-papel [data-papel-desfoque]');
  if (!b) return;
  const p = pref();
  if (b.dataset.papel === 'remover') { await apagar(); salvarPref({ ...p, on: false }); }
  else if (b.dataset.papelEscuro) salvarPref({ ...p, escuro: b.dataset.papelEscuro });
  else if (b.dataset.papelDesfoque) salvarPref({ ...p, desfoque: b.dataset.papelDesfoque === '1' });
  await aplicarPapel();
  redesenhar();
});

aplicarPapel();
