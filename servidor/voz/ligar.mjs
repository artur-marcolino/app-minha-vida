// O que o servidor do app usa da voz da Rami: o soquete dela, que só este usuário abre. A resposta volta em fluxo, sem esperar o som inteiro.
import http from 'node:http';
import { join } from 'node:path';
import { Readable } from 'node:stream';

export function ligarVoz(env, s) {
  const soquete = s.MV_VOZ_SOQUETE || join(process.env.XDG_RUNTIME_DIR || `/run/user/${process.getuid?.()}`, 'minha-vida-voz.sock');
  /** corta: quem pediu foi embora. prazo: ms até a primeira parte do som. */
  env.VOZ_DELA ??= (caminho, corpo, { corta, prazo = 6000 } = {}) => new Promise((ok, falha) => {
    const p = http.request({ socketPath: soquete, path: caminho, method: 'POST', headers: { 'content-type': 'application/json' } }, r => {
      clearTimeout(t); r.once('close', limpar);
      ok(new Response(Readable.toWeb(r), { status: r.statusCode, headers: { 'content-type': String(r.headers['content-type'] || '') } }));
    });
    const t = setTimeout(() => p.destroy(new Error('demorou')), prazo), cortar = () => p.destroy(), limpar = () => { clearTimeout(t); corta?.removeEventListener('abort', cortar); };
    corta?.addEventListener('abort', cortar); if (corta?.aborted) cortar();
    p.on('error', e => { limpar(); falha(e); }); p.end(JSON.stringify(corpo || {}));
  });
}
