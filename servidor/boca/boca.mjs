// A boca rápida: o Sonnet que responde o papo leve da conversa por voz. Roda à parte porque precisa da conta do Claude Code, que o servidor do app não enxerga (como o carteiro).
// O que ele lê e o que pode dizer está em src/boca.js; aqui só há o processo. Sem ferramenta, sem ajustes e sem memória: cada pergunta tem o seu, que morre com ela. A que foi largada não deixa rastro.
// Dois processos já abertos esperam pela próxima fala (abrir na hora custaria uns 2 s; com a resposta adiantada, duas falas podem vir coladas). Sai sozinho depois de 10 minutos sem uso.
//   POST /dizer { sistema, blocos } -> { texto, uso, ms }; fechar a conexão encerra o processo      POST /acordar -> 204
import http from 'node:http';
import { spawn } from 'node:child_process';
import { chmodSync, mkdtempSync, realpathSync, rmSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { pathToFileURL } from 'node:url';
import { MODELO, SISTEMA } from '../../src/boca.js';

const PARADA = 10 * 60e3, PRAZO = 8e3, MAX = 60e3, VELHO = 30 * 60e3, PRONTOS = 2;
export const ARGS = ['-p', '--model', MODELO, '--effort', 'low', '--tools', '', '--setting-sources', '', '--strict-mcp-config', '--disable-slash-commands', '--no-session-persistence', '--input-format', 'stream-json', '--output-format', 'stream-json', '--verbose', '--system-prompt'];

export function criar({ programa = 'claude', soquete = '', aoParar = null, parada = PARADA, prazo = PRAZO } = {}) {
  const pasta = mkdtempSync(join(tmpdir(), 'boca-')); // vazia: nenhum projeto por perto para ele ler
  const { PATH, HOME, USER, LANG, XDG_RUNTIME_DIR, CLAUDE_CONFIG_DIR } = process.env, ambiente = Object.fromEntries(Object.entries({ PATH, HOME, USER, LANG, XDG_RUNTIME_DIR, CLAUDE_CONFIG_DIR, DISABLE_AUTOUPDATER: '1', CLAUDE_CODE_DISABLE_NONESSENTIAL_TRAFFIC: '1', CLAUDE_CODE_DISABLE_AUTO_MEMORY: '1', CLAUDE_CODE_DISABLE_CLAUDE_MDS: '1', DISABLE_PROMPT_CACHING: '1' }).filter(([, v]) => v));
  let prontos = [], abertos = 0, ultimo = Date.now(), fim = false; const vivos = new Set();
  const abrir = sistema => {
    const p = spawn(programa, [...ARGS, sistema], { cwd: pasta, env: ambiente, stdio: ['pipe', 'pipe', 'ignore'] }), o = { p, sistema, em: Date.now(), morto: false }; vivos.add(p);
    p.on('error', () => { o.morto = true; o.aoCair?.(); }); p.on('close', () => { o.morto = true; vivos.delete(p); o.aoCair?.(); }); p.stdin.on('error', () => {}); return o;
  };
  const deixarPronto = (sistema = SISTEMA) => { if (fim) return; prontos = prontos.filter(o => { if (!o.morto && o.sistema === sistema && Date.now() - o.em < VELHO) return true; o.p.kill(); return false; }); while (prontos.length < PRONTOS) prontos.push(abrir(sistema)); };
  const dizer = ({ sistema, blocos }, aoCortar) => new Promise((ok, falha) => {
    deixarPronto(sistema); const o = prontos.shift(), t0 = Date.now(); let s = '';
    const acabar = (f, v) => { clearTimeout(relogio); o.aoCair = null; o.p.kill(); f(v); }, relogio = setTimeout(() => acabar(falha, new Error('demorou')), prazo);
    o.aoCair = () => acabar(falha, new Error('caiu')); aoCortar(() => acabar(falha, new Error('largada'))); if (o.morto) return o.aoCair();
    o.p.stdout.setEncoding('utf8'); o.p.stdout.on('data', d => {
      s += d; let i;
      while ((i = s.indexOf('\n')) >= 0) {
        const l = s.slice(0, i); s = s.slice(i + 1); let j; try { j = JSON.parse(l); } catch { continue; }
        if (j.type !== 'result') continue;
        if (j.is_error || typeof j.result !== 'string') return acabar(falha, new Error(/limit/i.test(String(j.result)) ? 'cota' : 'recusou'));
        const u = j.usage || {}; return acabar(ok, { texto: j.result, ms: Date.now() - t0, uso: { entrada: u.input_tokens || 0, cache_lido: u.cache_read_input_tokens || 0, cache_escrito: u.cache_creation_input_tokens || 0, saida: u.output_tokens || 0, usd: j.total_cost_usd } });
      }
    });
    o.p.stdin.write(JSON.stringify({ type: 'user', message: { role: 'user', content: blocos.map(text => ({ type: 'text', text })) } }) + '\n');
    setTimeout(() => deixarPronto(), 50); // o da próxima fala abre já, sem disputar o começo desta
  });
  const servidor = http.createServer(async (req, res) => {
    abertos++; ultimo = Date.now(); let status = 200, corpo = null, corta = null, foi = false; res.on('close', () => { if (!res.writableFinished) { foi = true; corta?.(); } });
    try {
      let t = ''; req.setEncoding('utf8'); for await (const x of req) { t += x; if (t.length > MAX) throw Object.assign(new Error('grande'), { status: 413 }); }
      if (req.method !== 'POST') throw Object.assign(new Error('rota'), { status: 404 });
      if (req.url === '/acordar') { deixarPronto(); status = 204; }
      else if (req.url === '/dizer') { const b = JSON.parse(t); if (typeof b.sistema !== 'string' || !Array.isArray(b.blocos) || !b.blocos.every(x => typeof x === 'string')) throw Object.assign(new Error('pedido'), { status: 400 }); corpo = await dizer(b, f => { corta = f; if (foi) f(); }); }
      else throw Object.assign(new Error('rota'), { status: 404 });
    } catch (e) { status = e.status || 503; corpo = { erro: e.message }; if (!e.status && e.message !== 'largada') console.error('boca:', e.message); }
    abertos--; ultimo = Date.now(); if (foi) return; res.writeHead(status, corpo ? { 'content-type': 'application/json' } : {}); res.end(corpo ? JSON.stringify(corpo) : undefined);
  });
  if (soquete) { rmSync(soquete, { force: true }); servidor.listen(soquete, () => chmodSync(soquete, 0o600)); } else servidor.listen({ fd: 3 }); // o soquete que o systemd já abriu
  const fechar = () => { fim = true; clearInterval(vigia); for (const p of vivos) p.kill(); servidor.close(); servidor.closeAllConnections(); rmSync(pasta, { recursive: true, force: true }); };
  const vigia = setInterval(() => { if (!abertos && Date.now() - ultimo > parada) { fechar(); aoParar?.(); } }, Math.min(15e3, parada));
  deixarPronto();
  return { servidor, fechar, vivos };
}

if (process.argv[1] && import.meta.url === pathToFileURL(realpathSync(process.argv[1])).href) {
  const c = criar({ soquete: process.env.MV_BOCA_SOQUETE || '', programa: process.env.MV_CLAUDE || 'claude', aoParar: () => process.exit(0) });
  for (const s of ['SIGTERM', 'SIGINT']) process.on(s, () => { c.fechar(); process.exit(0); });
}
