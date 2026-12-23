// Porta de entrada do app: tudo o que chega a minha-vida.minha-vida-app.workers.dev vai, pelo túnel, ao servidor no notebook do dono.
// Não guarda dado nenhum. O notebook continua sem endereço público: só este Worker alcança o túnel (Workers VPC).
const PAGINA = `<!doctype html><html lang="pt-BR"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>Minha Vida</title>
<body style="margin:0;min-height:100vh;display:grid;place-items:center;background:#0B0B0F;color:#E7E7FF;font:16px/1.6 monospace"><main style="max-width:30em;padding:24px"><h1 style="font-size:20px;color:#FFD84A">O servidor de casa não respondeu</h1><p>O notebook pode estar desligado, sem internet ou reiniciando. Seus dados estão nele e nada se perde: tente de novo em alguns minutos.</p></main>`;

export default {
  async fetch(req, env) {
    const url = new URL(req.url);
    const headers = new Headers(req.headers);
    headers.set('x-mv-porta', '1');
    const corpo = req.method !== 'GET' && req.method !== 'HEAD';
    try {
      // 'manual': o redirecionamento do login tem de chegar ao navegador, não ser seguido aqui
      const r = await env.CASA.fetch('http://minha-vida.casa' + url.pathname + url.search, { method: req.method, headers, redirect: 'manual', ...(corpo ? { body: req.body } : {}) });
      return new Response(r.body, r);
    } catch (e) {
      console.error('casa fora', e && e.message);
      const h = { 'cache-control': 'no-store', 'retry-after': '60', 'x-content-type-options': 'nosniff' };
      if (url.pathname.startsWith('/api/') || url.pathname.startsWith('/hooks/') || !/text\/html/.test(req.headers.get('accept') || '')) {
        return Response.json({ error: { code: 'casa_fora', message: 'O servidor de casa não respondeu. Tente de novo em alguns minutos.' } }, { status: 503, headers: h });
      }
      return new Response(PAGINA, { status: 503, headers: { ...h, 'content-type': 'text/html; charset=utf-8', 'content-security-policy': "default-src 'none'; style-src 'unsafe-inline'; frame-ancestors 'none'" } });
    }
  },
};
