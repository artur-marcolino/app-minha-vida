// Controle · o que o servidor do app enxerga do Hermes sem escrever nele: arquivos que ele pode ler e o soquete da mão (mao.mjs).
import http from 'node:http';
import { readFileSync, readdirSync, statSync } from 'node:fs';
import { homedir } from 'node:os';
import { join } from 'node:path';
import { HttpError } from '../../src/http.js';
import { chaveDaMao } from './chave.mjs';

export function ligarControle(env, s) {
  const casa = s.MV_HERMES_CASA || join(homedir(), '.hermes'), soquete = s.MV_CONTROLE_SOQUETE || join(process.env.XDG_RUNTIME_DIR || `/run/user/${process.getuid?.()}`, 'minha-vida-controle.sock'), copias = s.MV_COPIAS || join(homedir(), 'backups');
  const mtime = f => { try { return statSync(f).mtimeMs; } catch { return 0; } };
  env.hermesPausa ??= () => {
    const em = mtime(join(casa, 'ESTOP')); if (!em) return null;
    try { const o = JSON.parse(readFileSync(join(casa, 'ESTOP'), 'utf8')); return { em: Date.parse(o.engaged_at) || em, motivo: String(o.reason || '').slice(0, 200) }; } catch { return { em, motivo: '' }; }
  };
  env.hermesMudou ??= () => mtime(join(casa, 'config.yaml'));
  env.hermesLigado ??= () => { try { const { pid } = JSON.parse(readFileSync(join(casa, 'gateway.pid'), 'utf8')); return { pid, desde: Math.round(mtime(join(casa, 'gateway.pid'))) }; } catch { return null; } };
  env.copias ??= () => { try { return readdirSync(copias).filter(f => /^diario-hermes-\d{8}-\d{4}\.zip$/.test(f)).sort().reverse().map(f => { const x = statSync(join(copias, f)); return { em: Math.round(x.mtimeMs), tamanho: x.size }; }); } catch { return []; } };
  env.mao ??= (metodo, caminho, corpo, prazo = 90e3) => new Promise((ok, falha) => {
    let chave; try { chave = chaveDaMao(s); } catch { return falha(new HttpError(503, 'controle_off', 'O Controle ainda não foi ligado neste computador.')); }
    const fora = () => falha(new HttpError(503, 'controle_off', 'O programa que muda os ajustes não respondeu.'));
    const p = http.request({ socketPath: soquete, path: caminho, method: metodo, timeout: prazo, headers: { 'x-mv-mao': chave, 'content-type': 'application/json' } }, r => {
      let t = ''; r.setEncoding('utf8'); r.on('data', x => { t += x; }); r.on('error', fora);
      r.on('end', () => { let o; try { o = JSON.parse(t); } catch { return fora(); } if (r.statusCode < 300) ok(o); else falha(new HttpError(r.statusCode === 401 ? 503 : r.statusCode, o.error?.code || 'server_error', o.error?.message || 'Não consegui mudar.')); });
    });
    p.on('timeout', () => p.destroy()); p.on('error', fora); p.end(corpo ? JSON.stringify(corpo) : undefined);
  });
}
