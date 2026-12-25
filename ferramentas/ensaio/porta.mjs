// Faz o papel do endereço público dentro do emulador: HTTPS com o nome de verdade, entregue ao servidor de demonstração (8790).
import https from 'node:https'; import http from 'node:http'; import { readFileSync } from 'node:fs';
const t = process.argv[2], FORA = 'https://minha-vida.minha-vida-app.workers.dev', DENTRO = 'http://127.0.0.1:8790';
https.createServer({ key: readFileSync(t + '/s.key'), cert: readFileSync(t + '/s.pem') }, (q, r) => {
  const h = { ...q.headers, host: '127.0.0.1:8790' }; if (h.origin === FORA) h.origin = DENTRO;
  console.log(q.method, q.url.split('?')[0]);
  const p = http.request({ host: '127.0.0.1', port: 8790, method: q.method, path: q.url, headers: h }, x => {
    const c = { ...x.headers }; if (c.location) c.location = c.location.replaceAll(DENTRO, FORA).replaceAll(encodeURIComponent(DENTRO), encodeURIComponent(FORA));
    r.writeHead(x.statusCode, c); r.flushHeaders(); x.pipe(r);
  });
  p.on('error', () => r.destroy()); r.on('close', () => p.destroy()); q.pipe(p);
}).listen(8443, '127.0.0.1');
