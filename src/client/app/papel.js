// Papel de parede (aparência): uma imagem atrás de todo o app, com o vidro na frente (como no iPhone).
// Opções: nenhum, a arte da Eldreda (vem com o app) ou uma imagem do dono.
// A imagem do dono fica só neste aparelho (IndexedDB), reduzida para no máximo 1600 px e JPEG, e nunca vai para o servidor.
import { esc } from './base.js';

const DB = 'estela-papel', LOJA = 'papel', CHAVE = 'atual', PREF = 'mv.papel';
const ELDREDA = '/estela-arte/eldreda-fundo.webp';
const NIVEIS = [['pouco', 'Pouco'], ['medio', 'Médio'], ['muito', 'Muito']];
let urlAtual = null, urlMeu = null;

function pref() {
  let p = {};
  try { p = JSON.parse(localStorage.getItem(PREF) || '{}') || {}; } catch (e) { p = {}; }
  // versão anterior: { on: true } era sempre a imagem do dono
  if (!p.fonte) p.fonte = p.on ? 'proprio' : 'nenhum';
  return p;
}
function salvarPref(p) { try { localStorage.setItem(PREF, JSON.stringify({ ...p, on: p.fonte !== 'nenhum' })); } catch (e) { } }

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
async function desfocada(chave, origem) {
  const pronta = await op('readonly', s => s.get(chave + '-desfoque')).catch(() => null);
  if (pronta) return pronta;
  const orig = await origem(); if (!orig) return null;
  const bmp = await createImageBitmap(orig);
  const k = Math.min(1, 900 / Math.max(bmp.width, bmp.height));
  const b = await paraJpeg(bmp, Math.round(bmp.width * k), Math.round(bmp.height * k), 14);
  await op('readwrite', s => s.put(b, chave + '-desfoque')).catch(() => { });
  return b;
}
const eldredaBlob = async () => { const r = await fetch(ELDREDA); if (!r.ok) throw new Error('sem arte'); return r.blob(); };

function usarUrl(url, objeto) {
  const raiz = document.documentElement;
  if (urlAtual) { URL.revokeObjectURL(urlAtual); urlAtual = null; }
  if (objeto) urlAtual = url;
  raiz.style.setProperty('--mv-papel', `url("${url}")`);
  raiz.classList.add('tem-papel');
}
async function previaMinha() {
  const b = await ler();
  if (urlMeu) { URL.revokeObjectURL(urlMeu); urlMeu = null; }
  if (b) { urlMeu = URL.createObjectURL(b); document.documentElement.style.setProperty('--mv-papel-meu', `url("${urlMeu}")`); }
  else document.documentElement.style.removeProperty('--mv-papel-meu');
  return !!b;
}

export async function aplicarPapel() {
  const p = pref(), raiz = document.documentElement;
  raiz.dataset.papelNivel = NIVEIS.some(n => n[0] === p.escuro) ? p.escuro : 'medio';
  raiz.dataset.papelFonte = p.fonte;
  if (p.fonte === 'eldreda') {
    if (p.desfoque) {
      const b = await desfocada('eldreda', eldredaBlob).catch(() => null);
      if (b) { usarUrl(URL.createObjectURL(b), true); return true; }
    }
    usarUrl(ELDREDA, false);
    return true;
  }
  if (p.fonte === 'proprio') {
    const b = p.desfoque ? (await desfocada(CHAVE, ler).catch(() => null)) || await ler() : await ler();
    if (b) { usarUrl(URL.createObjectURL(b), true); return true; }
  }
  if (urlAtual) { URL.revokeObjectURL(urlAtual); urlAtual = null; }
  raiz.classList.remove('tem-papel'); raiz.style.removeProperty('--mv-papel');
  raiz.dataset.papelFonte = 'nenhum';
  return false;
}

let temMinha = false;
export function papelControlesHTML() {
  return ''; // KŌBŌ 98: sem papel de parede
}
export function papelControlesAntigoHTML() {
  const p = pref(), ativo = document.documentElement.classList.contains('tem-papel') ? p.fonte : 'nenhum';
  const esc2 = p.escuro || 'medio';
  const opcao = (v, rot, cls) => `<button type="button" class="mv-papel-op" data-papel-fonte="${v}" aria-pressed="${ativo === v}"><span class="mv-papel-mini ${cls}" aria-hidden="true"></span><span class="mv-papel-rot">${esc(rot)}</span></button>`;
  return `<div class="mv-papel" id="mv-papel">
  <div class="mv-papel-txt"><b>Papel de parede</b><p class="meta mt-1">A imagem fica atrás do app inteiro, com o vidro na frente.</p></div>
  <div class="mv-papel-ops" role="group" aria-label="Papel de parede">
   ${opcao('nenhum', 'Nenhum', 'nenhum')}
   ${opcao('eldreda', 'Eldreda', 'eldreda')}
   ${temMinha ? opcao('proprio', 'Sua imagem', 'meu') : `<label class="mv-papel-op" for="mpapel"><span class="mv-papel-mini mais" aria-hidden="true"><svg viewBox="0 0 24 24" width="22" height="22"><path d="M12 5v14M5 12h14"/></svg></span><span class="mv-papel-rot">Sua imagem</span></label>`}
  </div>
  <input type="file" id="mpapel" class="sr-only" accept="image/png,image/jpeg,image/webp">
  ${temMinha ? `<div class="btns"><label class="btn sm" for="mpapel">Escolher outra imagem</label><button type="button" class="btn sm" data-papel="remover">Apagar a minha</button></div>` : ''}
  ${ativo !== 'nenhum' ? `<div class="es-tema-row"><span class="es-tema-lbl" id="mv-papel-esc">Escurecer</span><div class="es-tema-seg" role="group" aria-labelledby="mv-papel-esc">${NIVEIS.map(([v, l]) => `<button type="button" class="es-tema-btn" data-papel-escuro="${v}" aria-pressed="${esc2 === v}">${esc(l)}</button>`).join('')}</div></div>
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
    salvarPref({ ...pref(), fonte: 'proprio' });
    temMinha = await previaMinha();
    await aplicarPapel();
    redesenhar();
  } catch (err) { aviso('Não consegui usar essa imagem. Tente outra (JPG, PNG ou WebP).'); }
  finally { inp.value = ''; }
});
document.addEventListener('click', async e => {
  const b = e.target && e.target.closest && e.target.closest('#mv-papel [data-papel], #mv-papel [data-papel-fonte], #mv-papel [data-papel-escuro], #mv-papel [data-papel-desfoque]');
  if (!b) return;
  const p = pref();
  if (b.dataset.papel === 'remover') {
    await apagar(); temMinha = await previaMinha();
    salvarPref({ ...p, fonte: p.fonte === 'proprio' ? 'nenhum' : p.fonte });
  } else if (b.dataset.papelFonte) salvarPref({ ...p, fonte: b.dataset.papelFonte });
  else if (b.dataset.papelEscuro) salvarPref({ ...p, escuro: b.dataset.papelEscuro });
  else if (b.dataset.papelDesfoque) salvarPref({ ...p, desfoque: b.dataset.papelDesfoque === '1' });
  await aplicarPapel();
  redesenhar();
});

// KŌBŌ 98: sem papel de parede (tema único sobre o fundo pontilhado). A imagem guardada continua no aparelho.
document.documentElement.classList.remove('tem-papel');
