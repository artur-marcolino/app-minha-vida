// O que o servidor do app usa da boca rápida: o soquete dela, que só este usuário abre. Largar a pergunta fecha a conexão, e o processo do Sonnet morre com ela.
import http from 'node:http';
import { join } from 'node:path';

export function ligarBoca(env, s) {
  const soquete = s.MV_BOCA_SOQUETE || join(process.env.XDG_RUNTIME_DIR || `/run/user/${process.getuid?.()}`, 'minha-vida-boca.sock');
  const pedir = (caminho, corpo, corta) => new Promise((ok, falha) => {
    const p = http.request({ socketPath: soquete, path: caminho, method: 'POST', headers: { 'content-type': 'application/json' }, signal: corta }, r => {
      let t = ''; r.setEncoding('utf8'); r.on('data', x => { t += x; }); r.on('error', falha);
      r.on('end', () => { if (r.statusCode === 204) return ok(null); let o; try { o = JSON.parse(t); } catch { return falha(new Error('resposta estranha')); } if (r.statusCode === 200) ok(o); else falha(new Error(o.erro || 'recusou')); });
    });
    p.on('error', e => falha(new Error(e.name === 'TimeoutError' || e.name === 'AbortError' ? 'demorou' : e.code || 'fora'))); p.end(corpo ? JSON.stringify(corpo) : undefined);
  });
  env.BOCA ??= Object.assign((pedido, { corta } = {}) => pedir('/dizer', pedido, corta), { acordar: () => { pedir('/acordar', null, AbortSignal.timeout(3000)).catch(() => null); } });
}
