// A voz da Rami: o app manda uma frase da resposta e recebe o som dela, gerado no notebook (servidor/voz/motor.py). Nenhuma empresa de voz recebe o texto.
// Aqui só passa quem tem login (api() em worker.js). Nada é gravado: nem o texto, nem o som.
//   POST /api/voz          {texto, ritmo}  -> PCM de 16 bits, 24 kHz, um canal, em fluxo
//   POST /api/voz/acordar[?boca=1]         -> a conversa por voz abriu: carrega o modelo antes da primeira frase
// Qualquer falha é 503 voz_fora: o app fala com a voz do aparelho.
import { HttpError } from './http.js';

const MAX = 2000;

export async function vozRoute(req, env, url) {
  if (req.method !== 'POST' || !['/api/voz', '/api/voz/acordar'].includes(url.pathname)) throw new HttpError(404, 'not_found', 'Rota desconhecida.');
  const acordar = url.pathname !== '/api/voz'; let corpo = {};
  if (!acordar) {
    if (Number(req.headers.get('content-length')) > 16_000) throw new HttpError(413, 'too_large', 'Frase grande demais.');
    const o = await req.json().catch(() => null), ritmo = o?.ritmo === undefined ? 1 : o.ritmo;
    if (typeof o?.texto !== 'string' || !o.texto.trim() || o.texto.length > MAX || typeof ritmo !== 'number' || !(ritmo >= .5 && ritmo <= 2)) throw new HttpError(400, 'bad_request', 'Pedido de voz inválido.');
    corpo = { texto: o.texto, ritmo };
  }
  if (acordar && url.searchParams.get('boca') === '1') env.BOCA?.acordar?.(); // Boca rápida ligada no aparelho: o Sonnet também fica a postos
  let r;
  try { r = await env.VOZ_DELA(acordar ? '/acordar' : '/falar', corpo, { corta: req.signal }); } catch { r = null; }
  if (!r?.ok) { r?.body?.cancel().catch(() => {}); throw new HttpError(503, 'voz_fora', 'A voz da Rami não respondeu.'); }
  if (acordar) { r.body?.cancel().catch(() => {}); return new Response(null, { status: 204, headers: { 'cache-control': 'no-store' } }); }
  return new Response(r.body, { headers: { 'content-type': r.headers.get('content-type'), 'cache-control': 'no-store, no-transform', 'x-content-type-options': 'nosniff' } });
}
