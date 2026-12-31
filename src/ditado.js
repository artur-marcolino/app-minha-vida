// Ditado: a fala do dono vai aos pedaços ao reconhecedor do notebook (servidor/ditado/motor.py) e volta como texto.
// Aqui só passa quem tem login (api() em worker.js). Nada é gravado: o som não vai para o banco, para os arquivos nem para o registro.
//   POST   /api/ditado/:sessao?de=N[&fim=1][&cima=1]   corpo = PCM de 16 bits, 16 kHz, um canal, a partir da amostra N -> {tem, base, firmes, parcial}; com cima=1 (ele fala por cima da Rami), também ordem
//   DELETE /api/ditado/:sessao                cancela: o reconhecedor esquece o som
import { HttpError } from './http.js';

const MAX = 1_000_000; // uns 30 s de som; o app manda no máximo 10
const cab = { 'content-type': 'application/json; charset=utf-8', 'cache-control': 'no-store', 'x-content-type-options': 'nosniff' };

export async function ditadoRoute(req, env, url) {
  const id = url.pathname.match(/^\/api\/ditado\/([a-z0-9-]{8,40})$/)?.[1];
  if (!id || (req.method !== 'POST' && req.method !== 'DELETE')) throw new HttpError(404, 'not_found', 'Rota desconhecida.');
  let caminho = '/s/' + id, corpo;
  if (req.method === 'POST') {
    const de = url.searchParams.get('de') || '';
    if (!/^\d{1,9}$/.test(de)) throw new HttpError(400, 'bad_request', 'Pedido de ditado inválido.');
    if (Number(req.headers.get('content-length')) > MAX) throw new HttpError(413, 'too_large', 'Som grande demais de uma vez.');
    corpo = await req.arrayBuffer();
    if (corpo.byteLength > MAX) throw new HttpError(413, 'too_large', 'Som grande demais de uma vez.');
    if (corpo.byteLength % 2) throw new HttpError(400, 'bad_request', 'Pedido de ditado inválido.');
    caminho += `?de=${de}${url.searchParams.get('fim') === '1' ? '&fim=1' : ''}${url.searchParams.get('cima') === '1' ? '&cima=1' : ''}`;
  }
  let r, texto;
  try { r = await env.DITADO(caminho, { method: req.method, body: corpo, signal: AbortSignal.timeout(45_000) }); texto = await r.text(); } catch { r = null; }
  if (r?.status === 409) throw new HttpError(409, 'ditado_perdido', 'O ditado recomeçou no servidor.');
  if (!r?.ok) throw new HttpError(503, 'ditado_fora', 'O reconhecimento de voz não respondeu.');
  return new Response(texto, { headers: cab });
}
