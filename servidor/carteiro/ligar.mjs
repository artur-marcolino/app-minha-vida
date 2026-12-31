// O que o servidor do app usa do carteiro: o soquete dele e o registro das decisões, que fica só no notebook (fora do banco, da cópia que sai de casa e sem o texto das falas).
import http from 'node:http';
import { appendFileSync } from 'node:fs';
import { join } from 'node:path';

export function ligarCarteiro(env, s, { dados }) {
  const soquete = s.MV_CARTEIRO_SOQUETE || join(process.env.XDG_RUNTIME_DIR || `/run/user/${process.getuid?.()}`, 'minha-vida-carteiro.sock');
  const pedir = (caminho, corpo, prazo) => new Promise((ok, falha) => {
    const p = http.request({ socketPath: soquete, path: caminho, method: 'POST', headers: { 'content-type': 'application/json' }, signal: AbortSignal.timeout(prazo) }, r => {
      let t = ''; r.setEncoding('utf8'); r.on('data', x => { t += x; }); r.on('error', falha);
      r.on('end', () => { if (r.statusCode === 204) return ok(null); let o; try { o = JSON.parse(t); } catch { return falha(new Error('resposta estranha')); } if (r.statusCode === 200) ok(o); else falha(new Error(o.erro || 'recusou')); });
    });
    p.on('error', e => falha(new Error(e.name === 'TimeoutError' || e.name === 'AbortError' ? 'demorou' : e.code || 'fora'))); p.end(corpo ? JSON.stringify(corpo) : undefined);
  });
  env.CARTEIRO ??= Object.assign((pedido, prazo = 4500) => pedir('/decidir', pedido, prazo), { acordar: () => { pedir('/acordar', null, 3000).catch(() => null); } });
  env.portaLog ??= o => appendFileSync(join(dados, 'porta.jsonl'), JSON.stringify(o) + '\n', { mode: 0o600 });
}
