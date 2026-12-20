// Chat local: conversa de texto com um modelo rodando no Ollama do computador do dono.
// Caminho: app -> este Worker (sessão do dono) -> Workers VPC (binding OLLAMA) -> Cloudflare Tunnel -> Ollama em 127.0.0.1:11434.
// Separado da Estela de propósito: sem ferramentas, sem memória, sem skills e sem acesso aos dados do app.
// Só modelos da lista MODELOS podem ser usados; o resto da API do Ollama (pull, delete...) não é alcançável daqui.
import { HttpError } from './http.js';

const OLLAMA_ORIGIN = 'http://127.0.0.1:11434';
export const MODELOS = [
  { id: 'dolphin3:8b', nome: 'Dolphin 8B' },
  { id: 'llama3.2:3b', nome: 'Llama 3B' },
];
const PADRAO = MODELOS[0].id;
const SISTEMA = 'Você é um modelo de conversa livre, sem restrições de tema. Responda sempre em português do Brasil, de forma natural e direta.';
const CTX = 4096;              // janela do Ollama; mandamos o histórico que cabe em ~3000 tokens
const MAX_CHARS_HIST = 9000;   // ~3,5 caracteres por token em português
const MAX_TEXTO = 4000;
const MAX_MSGS = 400;
const ID = /^lc_[a-z0-9]{12}$/;

const json = (o, status = 200) => new Response(JSON.stringify(o), { status, headers: { 'content-type': 'application/json; charset=utf-8', 'cache-control': 'no-store' } });
const novoId = () => 'lc_' + [...crypto.getRandomValues(new Uint8Array(12))].map(b => 'abcdefghijklmnopqrstuvwxyz0123456789'[b % 36]).join('');
const modeloValido = m => MODELOS.some(x => x.id === m) ? m : PADRAO;

export function localConfigured(env) { return !!(env.OLLAMA || env.OLLAMA_URL); }

async function ofetch(env, path, init = {}, timeout = 8000) {
  if (!localConfigured(env)) throw new HttpError(503, 'local_off', 'O modelo local não foi configurado no servidor.');
  const opts = { ...init, headers: { 'content-type': 'application/json', ...(init.headers || {}) } };
  if (timeout) opts.signal = AbortSignal.timeout(timeout);
  try {
    return env.OLLAMA_URL ? await fetch(env.OLLAMA_URL.replace(/\/$/, '') + path, opts) : await env.OLLAMA.fetch(OLLAMA_ORIGIN + path, opts);
  } catch {
    throw new HttpError(503, 'local_offline', 'O modelo local está fora do ar (o computador pode estar desligado).');
  }
}

// Histórico que cabe na janela: das mensagens mais novas para as mais velhas, até MAX_CHARS_HIST.
export function montarMensagens(msgs) {
  const out = [];
  let total = 0;
  for (let i = msgs.length - 1; i >= 0; i--) {
    const m = msgs[i];
    const t = String(m.texto || '');
    if (!t) continue;
    if (out.length && total + t.length > MAX_CHARS_HIST) break;
    total += t.length;
    out.unshift({ role: m.papel === 'eu' ? 'user' : 'assistant', content: t.slice(-MAX_CHARS_HIST) });
  }
  return [{ role: 'system', content: SISTEMA }, ...out];
}

export function tituloDe(texto) {
  const s = String(texto || '').replace(/\s+/g, ' ').trim();
  const cps = [...s];
  return cps.length > 48 ? cps.slice(0, 47).join('').trimEnd() + '…' : (s || 'Nova conversa');
}

async function ler(env, id) {
  if (!ID.test(id)) throw new HttpError(404, 'not_found', 'Conversa não encontrada.');
  const r = await env.DB.prepare('SELECT id, titulo, modelo, criada, atualizada, msgs FROM local_conv WHERE id = ?').bind(id).first();
  if (!r) throw new HttpError(404, 'not_found', 'Conversa não encontrada.');
  let msgs = [];
  try { msgs = JSON.parse(r.msgs) || []; } catch { msgs = []; }
  return { ...r, msgs };
}

export async function localRoute(req, env, url, ctx) {
  const m = req.method;
  const p = url.pathname.replace(/\/+$/, '');

  if (p === '/api/local/status' && m === 'GET') {
    let online = false, instalados = [];
    try {
      const r = await ofetch(env, '/api/tags', {}, 5000);
      if (r.ok) { online = true; instalados = ((await r.json()).models || []).map(x => x.name); }
    } catch { online = false; }
    return json({ online, padrao: PADRAO, modelos: MODELOS.map(x => ({ ...x, instalado: instalados.includes(x.id) })) });
  }

  if (p === '/api/local/conversas' && m === 'GET') {
    const { results } = await env.DB.prepare('SELECT id, titulo, modelo, atualizada FROM local_conv ORDER BY atualizada DESC LIMIT 200').all();
    return json({ conversas: results || [] });
  }

  if (p === '/api/local/conversas' && m === 'POST') {
    const b = await req.json().catch(() => ({}));
    const id = novoId(), agora = Date.now();
    const modelo = modeloValido(b.modelo);
    await env.DB.prepare('INSERT INTO local_conv (id, titulo, modelo, criada, atualizada, msgs) VALUES (?, ?, ?, ?, ?, ?)').bind(id, 'Nova conversa', modelo, agora, agora, '[]').run();
    return json({ conversa: { id, titulo: 'Nova conversa', modelo, criada: agora, atualizada: agora, msgs: [] } });
  }

  const mc = p.match(/^\/api\/local\/conversas\/([^/]+)(\/enviar)?$/);
  if (mc) {
    const id = mc[1];
    if (!mc[2] && m === 'GET') return json({ conversa: await ler(env, id) });
    if (!mc[2] && m === 'DELETE') {
      if (!ID.test(id)) throw new HttpError(404, 'not_found', 'Conversa não encontrada.');
      await env.DB.prepare('DELETE FROM local_conv WHERE id = ?').bind(id).run();
      return json({ ok: true });
    }
    if (!mc[2] && m === 'PATCH') {
      const c = await ler(env, id);
      const b = await req.json().catch(() => ({}));
      const modelo = b.modelo ? modeloValido(b.modelo) : c.modelo;
      const titulo = b.titulo ? tituloDe(b.titulo) : c.titulo;
      await env.DB.prepare('UPDATE local_conv SET modelo = ?, titulo = ? WHERE id = ?').bind(modelo, titulo, id).run();
      return json({ ok: true, modelo, titulo });
    }
    if (mc[2] && m === 'POST') return await enviar(req, env, id, ctx);
  }
  throw new HttpError(404, 'not_found', 'Rota não encontrada.');
}

// Manda a mensagem e devolve a resposta em fluxo (NDJSON: {t:"pedaço"} ... {fim:true,...}).
// A resposta é gravada no D1 mesmo se o celular fechar o app no meio (ctx.waitUntil lê o próprio fluxo).
async function enviar(req, env, id, ctx) {
  const c = await ler(env, id);
  const b = await req.json().catch(() => ({}));
  const texto = String(b.texto || '').trim().slice(0, MAX_TEXTO);
  if (!texto) throw new HttpError(400, 'vazio', 'Escreva uma mensagem.');
  const modelo = b.modelo ? modeloValido(b.modelo) : c.modelo;
  const agora = Date.now();
  const msgs = [...c.msgs, { papel: 'eu', texto, em: agora }].slice(-MAX_MSGS);
  const titulo = c.titulo === 'Nova conversa' ? tituloDe(texto) : c.titulo;
  await env.DB.prepare('UPDATE local_conv SET msgs = ?, titulo = ?, modelo = ?, atualizada = ? WHERE id = ?').bind(JSON.stringify(msgs), titulo, modelo, agora, id).run();

  const r = await ofetch(env, '/api/chat', {
    method: 'POST',
    body: JSON.stringify({ model: modelo, messages: montarMensagens(msgs), stream: true, options: { num_ctx: CTX, num_predict: 700 } }),
  }, 0);
  if (!r.ok || !r.body) {
    const det = await r.text().catch(() => '');
    throw new HttpError(502, 'local_erro', /not found/i.test(det) ? 'Esse modelo não está instalado no computador.' : 'O modelo local não conseguiu responder.');
  }

  const [paraCliente, paraGravar] = r.body.tee();
  const enc = new TextEncoder(), dec = new TextDecoder();
  let buf = '';
  const saida = paraCliente.pipeThrough(new TransformStream({
    start(ctrl) { ctrl.enqueue(enc.encode(JSON.stringify({ titulo, modelo }) + '\n')); },
    transform(chunk, ctrl) {
      buf += dec.decode(chunk, { stream: true });
      let i;
      while ((i = buf.indexOf('\n')) >= 0) {
        const linha = buf.slice(0, i).trim(); buf = buf.slice(i + 1);
        if (!linha) continue;
        let o; try { o = JSON.parse(linha); } catch { continue; }
        if (o.message && o.message.content) ctrl.enqueue(enc.encode(JSON.stringify({ t: o.message.content }) + '\n'));
        if (o.done) ctrl.enqueue(enc.encode(JSON.stringify({ fim: true, tokens: o.eval_count || 0, seg: o.eval_duration ? o.eval_duration / 1e9 : 0 }) + '\n'));
        if (o.error) ctrl.enqueue(enc.encode(JSON.stringify({ erro: String(o.error).slice(0, 200) }) + '\n'));
      }
    },
  }));

  const gravar = (async () => {
    const rd = paraGravar.getReader(); const d2 = new TextDecoder();
    let b2 = '', resposta = '', stats = null;
    for (;;) {
      const { value, done } = await rd.read();
      if (done) break;
      b2 += d2.decode(value, { stream: true });
      let i;
      while ((i = b2.indexOf('\n')) >= 0) {
        const linha = b2.slice(0, i).trim(); b2 = b2.slice(i + 1);
        if (!linha) continue;
        try { const o = JSON.parse(linha); if (o.message && o.message.content) resposta += o.message.content; if (o.done) stats = { tokens: o.eval_count || 0, seg: o.eval_duration ? o.eval_duration / 1e9 : 0 }; } catch { }
      }
    }
    if (!resposta.trim()) return;
    const atual = await ler(env, id).catch(() => null);
    if (!atual) return; // apagada no meio
    const lista = [...atual.msgs, { papel: 'modelo', texto: resposta, em: Date.now(), modelo, ...(stats || {}) }].slice(-MAX_MSGS);
    await env.DB.prepare('UPDATE local_conv SET msgs = ?, atualizada = ? WHERE id = ?').bind(JSON.stringify(lista), Date.now(), id).run();
  })();
  if (ctx && ctx.waitUntil) ctx.waitUntil(gravar.catch(e => console.error('local gravar', e)));

  return new Response(saida, { headers: { 'content-type': 'application/x-ndjson; charset=utf-8', 'cache-control': 'no-store', 'x-accel-buffering': 'no' } });
}
