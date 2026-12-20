// Chat local: página própria (local.html), separada da Estela. Fala só com /api/local/* do Worker,
// que leva ao Ollama no computador do dono. Sem ferramentas, sem memória, sem dados do app.
import '../app/estela-tema.js';

const $app = document.getElementById('app');
const RASCUNHO = 'mv.local.rascunho.';
const st = { status: null, convs: null, conv: null, erro: '', enviando: null, menu: false };

const esc = s => String(s ?? '').replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
const IC = {
  voltar: '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M15 5l-7 7 7 7"/></svg>',
  nova: '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M12 20h9"/><path d="M16.5 3.5a2.1 2.1 0 013 3L7 19l-4 1 1-4z"/></svg>',
  mais: '<svg viewBox="0 0 24 24" aria-hidden="true"><circle cx="5" cy="12" r="1.2"/><circle cx="12" cy="12" r="1.2"/><circle cx="19" cy="12" r="1.2"/></svg>',
  enviar: '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M12 19V5"/><path d="M5 12l7-7 7 7"/></svg>',
  parar: '<svg viewBox="0 0 24 24" aria-hidden="true"><rect x="5" y="5" width="14" height="14" rx="3"/></svg>',
};

async function api(path, init = {}) {
  const r = await fetch('/api/local' + path, { credentials: 'same-origin', ...init, headers: { 'content-type': 'application/json', ...(init.headers || {}) } });
  if (r.status === 401) { location.href = '/'; throw new Error('Entre no app de novo.'); }
  if (!r.ok) { const b = await r.json().catch(() => ({})); throw new Error((b.error && b.error.message) || 'Não deu certo. Tente de novo.'); }
  return r;
}
const nomeModelo = id => (st.status && st.status.modelos.find(m => m.id === id) || {}).nome || id || '';

function quando(ts) {
  const d = new Date(ts), hoje = new Date();
  const dias = Math.round((new Date(hoje.toDateString()) - new Date(d.toDateString())) / 864e5);
  if (dias === 0) return d.toLocaleTimeString('pt-BR', { hour: '2-digit', minute: '2-digit' });
  if (dias === 1) return 'ontem';
  if (dias < 7) return d.toLocaleDateString('pt-BR', { weekday: 'short' }).replace('.', '');
  return d.toLocaleDateString('pt-BR', { day: 'numeric', month: 'short' }).replace('.', '');
}

// Markdown mínimo e seguro: escapa tudo e só depois aplica código, negrito, itálico e parágrafos.
function md(texto) {
  const partes = String(texto).split(/```/);
  return partes.map((p, i) => {
    if (i % 2) return `<pre><code>${esc(p.replace(/^[a-z0-9]*\n/i, ''))}</code></pre>`;
    return esc(p).split(/\n{2,}/).filter(x => x.trim()).map(par => '<p>' + par
      .replace(/`([^`\n]+)`/g, '<code>$1</code>')
      .replace(/\*\*([^*\n]+)\*\*/g, '<strong>$1</strong>')
      .replace(/(^|[\s(])\*([^*\n]+)\*/g, '$1<em>$2</em>')
      .replace(/\n/g, '<br>') + '</p>').join('');
  }).join('');
}

/* ---------- telas ---------- */
function topo(esq, titulo, sub, dir, subOff) {
  return `<header class="lc-top">${esq}<div class="lc-ttl"><h1>${esc(titulo)}</h1>${sub ? `<p class="${subOff ? 'off' : ''}">${esc(sub)}</p>` : ''}</div>${dir}</header>`;
}
function linhaStatus() {
  if (!st.status) return ['', false];
  if (!st.status.online) return ['Computador fora do ar', true];
  return ['', false];
}

function telaLista() {
  const [sub, off] = linhaStatus();
  const corpo = st.erro && !st.convs ? `<p class="lc-vazio lc-erro">${esc(st.erro)}</p>`
    : !st.convs ? `<p class="lc-vazio">Carregando…</p>`
    : !st.convs.length ? `<div class="lc-vazio">Nenhuma conversa ainda.<br><button type="button" class="lc-nova" data-a="nova">Nova conversa</button></div>`
    : `<ul>${st.convs.map(c => `<li><button type="button" class="lc-row" data-a="abrir" data-id="${esc(c.id)}"><span class="lc-row-nome">${esc(c.titulo)}</span><span class="lc-row-quando">${esc(quando(c.atualizada))}</span></button></li>`).join('')}</ul>`;
  $app.innerHTML = topo(
    `<button type="button" class="lc-ico" data-a="sair" aria-label="Voltar para a Estela">${IC.voltar}</button>`,
    'Chat local', sub,
    `<button type="button" class="lc-ico" data-a="nova" aria-label="Nova conversa">${IC.nova}</button>`, off)
    + `<main class="lc-lista">${corpo}</main>`;
}

function msgHTML(m) {
  if (m.papel === 'eu') return `<div class="lc-msg eu">${esc(m.texto)}</div>`;
  return `<div class="lc-msg modelo">${md(m.texto)}</div>`;
}
function vivoHTML() {
  const e = st.enviando;
  if (!e) return '';
  if (e.erro) return `<div class="lc-msg modelo">${e.texto ? md(e.texto) : ''}<p class="lc-erro">${esc(e.erro)}</p></div>`;
  if (!e.texto) return `<div class="lc-msg modelo lc-espera" id="lc-vivo"><span class="lc-estrelas" aria-hidden="true"><i></i><i></i><i></i></span><span>${e.carregando ? 'Acordando o modelo…' : 'Pensando…'}</span></div>`;
  return `<div class="lc-msg modelo lc-cursor" id="lc-vivo">${md(e.texto)}</div>`;
}

function telaConversa() {
  const c = st.conv;
  const [sub, off] = linhaStatus();
  const msgs = c.msgs.length || st.enviando ? c.msgs.map(msgHTML).join('') + vivoHTML()
    : `<div class="lc-boas"><strong>${esc(nomeModelo(c.modelo))}</strong>Roda no seu computador. Sem ferramentas e sem memória: só conversa.</div>`;
  const rasc = localStorage.getItem(RASCUNHO + c.id) || '';
  const ativo = !!(st.enviando && !st.enviando.erro && !st.enviando.fim);
  $app.innerHTML = topo(
    `<button type="button" class="lc-ico" data-a="lista" aria-label="Conversas">${IC.voltar}</button>`,
    c.titulo === 'Nova conversa' ? nomeModelo(c.modelo) : c.titulo, sub || (c.titulo === 'Nova conversa' ? '' : nomeModelo(c.modelo)),
    `<button type="button" class="lc-ico" data-a="menu" aria-label="Opções da conversa">${IC.mais}</button>`, off)
    + `<main class="lc-msgs" id="lc-msgs">${msgs}</main>
    <form class="lc-comp" id="lc-comp">
      <textarea id="lc-txt" rows="1" placeholder="Mensagem" aria-label="Mensagem" enterkeyhint="send">${esc(rasc)}</textarea>
      ${ativo
        ? `<button type="button" class="lc-enviar parar" data-a="parar" aria-label="Parar">${IC.parar}</button>`
        : `<button type="submit" class="lc-enviar" id="lc-env" aria-label="Enviar"${rasc.trim() ? '' : ' disabled'}>${IC.enviar}</button>`}
    </form>` + (st.menu ? menuHTML() : '');
  ajustarAltura();
  fim(true);
}

function menuHTML() {
  const c = st.conv;
  const mods = (st.status ? st.status.modelos : []).map(m =>
    `<button type="button" class="lc-op" role="menuitemradio" aria-checked="${m.id === c.modelo}" data-a="modelo" data-m="${esc(m.id)}"${m.instalado === false ? ' disabled' : ''}>${esc(m.nome)}<span class="lc-op-sub">${m.id.includes('8b') ? 'melhor, mais lento' : 'mais rápido'}</span></button>`).join('');
  return `<div class="lc-veu" data-a="fechar"></div>
    <div class="lc-folha" role="menu" aria-label="Opções da conversa">
      <h2>Modelo</h2>${mods}
      <div class="lc-sep"></div>
      <button type="button" class="lc-op perigo" data-a="apagar">Apagar conversa</button>
    </div>`;
}

function render() { st.conv ? telaConversa() : telaLista(); }

function fim(forcar) {
  const box = document.getElementById('lc-msgs');
  if (!box) return;
  if (forcar || box.scrollHeight - box.scrollTop - box.clientHeight < 120) box.scrollTop = box.scrollHeight;
}
function ajustarAltura() {
  const t = document.getElementById('lc-txt');
  if (!t) return;
  t.style.height = 'auto';
  t.style.height = Math.min(t.scrollHeight, 216) + 'px';
}

/* ---------- dados ---------- */
async function carregarStatus() {
  try { st.status = await (await api('/status')).json(); } catch { st.status = { online: false, modelos: [] }; }
  if (!st.enviando) render();
}
async function carregarLista() {
  try { st.convs = (await (await api('/conversas')).json()).conversas; st.erro = ''; } catch (e) { st.erro = e.message; }
  if (!st.conv) render();
}
async function abrir(id) {
  try {
    st.conv = (await (await api('/conversas/' + encodeURIComponent(id))).json()).conversa;
    st.enviando = null; st.menu = false;
    render();
    const t = document.getElementById('lc-txt');
    if (t && matchMedia('(pointer:fine)').matches) t.focus();
  } catch (e) { st.conv = null; st.erro = e.message; history.replaceState(null, '', '#'); render(); }
}
async function nova() {
  try {
    const modelo = (st.status && st.status.padrao) || undefined;
    const c = (await (await api('/conversas', { method: 'POST', body: JSON.stringify({ modelo }) })).json()).conversa;
    st.convs = [c, ...(st.convs || [])];
    history.pushState(null, '', '#c=' + c.id);
    st.conv = c; st.enviando = null; st.menu = false;
    render();
    document.getElementById('lc-txt')?.focus();
  } catch (e) { alert(e.message); }
}

async function enviar() {
  const t = document.getElementById('lc-txt');
  const texto = t ? t.value.trim() : '';
  if (!texto || !st.conv || (st.enviando && !st.enviando.erro && !st.enviando.fim)) return;
  const c = st.conv;
  const ctrl = new AbortController();
  const anterior = c.msgs;
  c.msgs = [...c.msgs, { papel: 'eu', texto, em: Date.now() }];
  st.enviando = { texto: '', ctrl, carregando: false };
  localStorage.removeItem(RASCUNHO + c.id);
  render();
  const lentoT = setTimeout(() => { if (st.enviando && !st.enviando.texto && !st.enviando.erro) { st.enviando.carregando = true; atualizarVivo(); } }, 4000);
  try {
    const r = await api('/conversas/' + c.id + '/enviar', { method: 'POST', body: JSON.stringify({ texto, modelo: c.modelo }), signal: ctrl.signal });
    const rd = r.body.getReader(), dec = new TextDecoder();
    let buf = '';
    for (;;) {
      const { value, done } = await rd.read();
      if (done) break;
      buf += dec.decode(value, { stream: true });
      let i;
      while ((i = buf.indexOf('\n')) >= 0) {
        const linha = buf.slice(0, i); buf = buf.slice(i + 1);
        if (!linha.trim()) continue;
        let o; try { o = JSON.parse(linha); } catch { continue; }
        if (o.titulo && st.conv === c) { c.titulo = o.titulo; }
        if (o.t) { st.enviando.carregando = false; st.enviando.texto += o.t; atualizarVivo(); }
        if (o.erro) throw new Error(o.erro);
        if (o.fim) st.enviando.stats = o;
      }
    }
    if (!st.enviando.texto) throw new Error('O modelo não respondeu.');
    c.msgs.push({ papel: 'modelo', texto: st.enviando.texto, em: Date.now() });
    st.enviando = null;
  } catch (e) {
    if (e.name === 'AbortError') {
      if (st.enviando && st.enviando.texto) c.msgs.push({ papel: 'modelo', texto: st.enviando.texto, em: Date.now() });
      st.enviando = null;
    } else {
      if (!st.enviando || !st.enviando.texto) { c.msgs = anterior; localStorage.setItem(RASCUNHO + c.id, texto); }
      st.enviando = { ...(st.enviando || {}), erro: e.message || 'Não deu certo.' };
    }
  } finally { clearTimeout(lentoT); }
  if (st.conv === c) render();
  const item = st.convs && st.convs.find(x => x.id === c.id);
  if (item) { item.titulo = c.titulo; item.atualizada = Date.now(); }
}

// Atualiza só a bolha viva (sem refazer a tela, para não perder o teclado nem a rolagem).
let rafVivo = 0;
function atualizarVivo() {
  if (rafVivo) return;
  rafVivo = requestAnimationFrame(() => {
    rafVivo = 0;
    const el = document.getElementById('lc-vivo');
    if (!el || !st.enviando) return;
    const novo = document.createElement('div');
    novo.innerHTML = vivoHTML();
    el.replaceWith(novo.firstElementChild);
    fim(false);
  });
}

/* ---------- eventos ---------- */
document.addEventListener('click', async ev => {
  const b = ev.target.closest('[data-a]');
  if (!b) return;
  const a = b.dataset.a;
  if (a === 'sair') { location.href = '/#hermes'; return; }
  if (a === 'nova') return nova();
  if (a === 'abrir') { history.pushState(null, '', '#c=' + b.dataset.id); return abrir(b.dataset.id); }
  if (a === 'lista') { if (history.state === null && location.hash.startsWith('#c=') && history.length > 1) history.back(); else { history.replaceState(null, '', '#'); onHash(); } return; }
  if (a === 'menu') { st.menu = true; render(); return; }
  if (a === 'fechar') { st.menu = false; render(); return; }
  if (a === 'parar') { st.enviando && st.enviando.ctrl && st.enviando.ctrl.abort(); return; }
  if (a === 'modelo') {
    const m = b.dataset.m;
    st.conv.modelo = m; st.menu = false; render();
    api('/conversas/' + st.conv.id, { method: 'PATCH', body: JSON.stringify({ modelo: m }) }).catch(() => { });
    const item = st.convs && st.convs.find(x => x.id === st.conv.id); if (item) item.modelo = m;
    return;
  }
  if (a === 'apagar') {
    if (!confirm('Apagar esta conversa? Não dá para desfazer.')) return;
    const id = st.conv.id;
    try { await api('/conversas/' + id, { method: 'DELETE' }); } catch (e) { alert(e.message); return; }
    st.convs = (st.convs || []).filter(x => x.id !== id);
    localStorage.removeItem(RASCUNHO + id);
    st.conv = null; st.menu = false;
    history.replaceState(null, '', '#'); render();
  }
});

document.addEventListener('submit', ev => { ev.preventDefault(); enviar(); });
document.addEventListener('input', ev => {
  if (ev.target.id !== 'lc-txt' || !st.conv) return;
  const v = ev.target.value;
  if (v) localStorage.setItem(RASCUNHO + st.conv.id, v); else localStorage.removeItem(RASCUNHO + st.conv.id);
  const btn = document.getElementById('lc-env');
  if (btn) btn.disabled = !v.trim();
  ajustarAltura();
});
document.addEventListener('keydown', ev => {
  if (ev.key === 'Escape' && st.menu) { st.menu = false; render(); return; }
  if (ev.target.id === 'lc-txt' && ev.key === 'Enter' && !ev.shiftKey && matchMedia('(pointer:fine)').matches) { ev.preventDefault(); enviar(); }
});

function onHash() {
  const m = location.hash.match(/^#c=(lc_[a-z0-9]{12})$/);
  if (m) { if (!st.conv || st.conv.id !== m[1]) abrir(m[1]); return; }
  if (st.enviando && st.enviando.ctrl && !st.enviando.erro) st.enviando.ctrl.abort();
  st.conv = null; st.menu = false; st.enviando = null;
  render();
  carregarLista();
}
addEventListener('popstate', onHash);

render();
carregarStatus();
onHash();
