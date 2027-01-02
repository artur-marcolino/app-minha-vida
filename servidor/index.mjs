// Minha Vida no notebook: roda o mesmo código do Worker (src/worker.js) num servidor Node.
//
//   porta de entrada (Cloudflare) -> túnel -> 127.0.0.1:PORTA -> este arquivo -> src/worker.js
//
// Só escuta em 127.0.0.1. Os dados ficam em DADOS (banco.sqlite e arquivos/), os segredos em ambiente.env.
import http from 'node:http';
import { timingSafeEqual } from 'node:crypto';
import { mkdirSync, readFileSync, realpathSync } from 'node:fs';
import { statfs } from 'node:fs/promises';
import { homedir } from 'node:os';
import { basename, join } from 'node:path';
import { Readable } from 'node:stream';
import { pipeline } from 'node:stream/promises';
import { fileURLToPath, pathToFileURL } from 'node:url';
import { abrirBanco, migrar } from './banco.mjs';
import { abrirArquivos } from './arquivos.mjs';
import { abrirEstaticos } from './estaticos.mjs';
import { agendar } from './agenda.mjs';
import { abrirAplicativo } from './aplicativo.mjs';
import { ligarBoca } from './boca/ligar.mjs';
import { ligarCarteiro } from './carteiro/ligar.mjs';
import { ligarVoz } from './voz/ligar.mjs';
import { ligarControle } from './controle/ligar.mjs';
import { ligarOficina } from './oficina/ligar.mjs';
import { ligarFora } from './fora.mjs';
import { ligarLimpeza } from './limpeza.mjs';
import { ligarPedidos } from './pedidos.mjs';

const RAIZ = fileURLToPath(new URL('..', import.meta.url));
const MAX_CORPO = 24 * 1024 * 1024; // o maior pedido válido é um anexo de 20 MB

// O Workers tem esta função em crypto.subtle; o Node a tem em outro lugar.
if (!crypto.subtle.timingSafeEqual) {
  Object.defineProperty(crypto.subtle, 'timingSafeEqual', { value: (a, b) => timingSafeEqual(Buffer.from(a), Buffer.from(b)) });
}

export function lerEnv(texto) {
  const out = {};
  for (const linha of texto.split(/\r?\n/)) {
    const m = linha.match(/^\s*([A-Z][A-Z0-9_]*)\s*=\s*(.*?)\s*$/);
    if (!m) continue;
    let v = m[2];
    if (/^".*"$/.test(v)) { try { v = JSON.parse(v); } catch { v = v.slice(1, -1); } } else if (/^'.*'$/.test(v)) v = v.slice(1, -1);
    out[m[1]] = v;
  }
  return out;
}

// Monta o servidor sem ligar a porta (os testes usam isto).
export async function montar({ dados, dist = join(RAIZ, 'dist'), segredos = {}, origem = '', versao = '' }) {
  mkdirSync(dados, { recursive: true, mode: 0o700 });
  const banco = abrirBanco(join(dados, 'banco.sqlite'));
  const novas = migrar(banco, join(RAIZ, 'migrations'));
  if (novas.length) console.log('migrações aplicadas:', novas.join(', '));
  const env = { ...segredos, DB: banco, ARQUIVOS: abrirArquivos(join(dados, 'arquivos')), ASSETS: abrirEstaticos(dist), APLICATIVO: abrirAplicativo(join(dados, 'aplicativo')),
    DITADO: (caminho, o) => fetch(`http://127.0.0.1:${Number(segredos.MV_DITADO) || 8798}${caminho}`, o) }; // o reconhecedor de voz (servidor/ditado)
  // A ficha do dono (hub/ficha_rami.py monta a partir das skills perfil-*): lida na hora, para valer sem reiniciar.
  if (segredos.MV_FICHA) env.lerFicha = () => { try { return readFileSync(segredos.MV_FICHA, 'utf8'); } catch { return ''; } };
  // Memória disponível no notebook, em MB: agente nenhum começa quando ela está baixa (src/una.js).
  env.memoriaTotal ??= () => { try { return Math.floor(Number(readFileSync('/proc/meminfo', 'utf8').match(/^MemTotal:\s+(\d+)/m)[1]) / 1024); } catch { return null; } };
  env.memoriaLivre ??= () => { try { return Math.floor(Number(readFileSync('/proc/meminfo', 'utf8').match(/^MemAvailable:\s+(\d+)/m)[1]) / 1024); } catch { return NaN; } };
  // De quem é a vez do programa pesado e quem está pausado esperando (o vigia escreve a cada segundo: servidor/memoria/vigia.py). Velho = o vigia parou: não vale.
  env.vezDoPesado ??= () => { try { const o = JSON.parse(readFileSync(segredos.MV_VIGIA || `/run/user/${process.getuid()}/minha-vida-memoria.json`, 'utf8')); return Date.now() / 1000 - o.em < 15 ? o.vez || null : null; } catch { return null; } };
  ligarVoz(env, segredos); // a voz da Rami na conversa por voz (servidor/voz)
  ligarBoca(env, segredos); // boca rápida: o Sonnet do papo leve na conversa por voz (servidor/boca)
  ligarCarteiro(env, segredos, { dados }); // a caixa única: de qual assunto é cada fala (servidor/carteiro)
  ligarControle(env, segredos); // Controle: o que este servidor enxerga do Hermes e o soquete da mão (servidor/controle)
  if (segredos.MV_FORA !== 'nao') ligarFora(env, { pasta: join(dados, 'fora'), programa: segredos.MV_FORA || join(homedir(), '.local/bin/pedir-fora') }); // agente de código no GPT quando a cota do Claude acaba
  ligarOficina(env, segredos, versao); // Oficina noturna: a ideia que o motor deixou na pasta, o crivo da Rami e o que vem depois dele (servidor/oficina)
  ligarLimpeza(env, segredos, { dados }); // conversa de agente sai do Hermes 7 dias depois do fim (servidor/limpeza.mjs)
  const pedidos = ligarPedidos(env, segredos, { dados }); // quantos pedidos passaram pela Cloudflare hoje, e o aviso antes do limite (servidor/pedidos.mjs)
  const { default: worker } = await import(pathToFileURL(join(RAIZ, 'src/worker.js')).href);

  const pendentes = new Set(); // trabalhos em segundo plano: o desligamento espera por eles
  const ctx = {
    waitUntil(p) { const q = Promise.resolve(p).catch(e => console.error('segundo plano', e)).finally(() => pendentes.delete(q)); pendentes.add(q); },
    passThroughOnException() {},
  };

  async function atender(req, res) {
    const corta = new AbortController();
    res.on('close', () => { if (!res.writableFinished) corta.abort(); });
    try {
      const daPorta = !!origem && req.headers['x-mv-porta'] === '1'; if (daPorta) pedidos.contar(req);
      if (req.url === '/saude') {
        banco.cru.prepare('SELECT 1').get();
        res.writeHead(200, { 'content-type': 'application/json', 'cache-control': 'no-store' });
        return res.end(JSON.stringify({ ok: true, versao }));
      }
      if (Number(req.headers['content-length']) > MAX_CORPO) { res.writeHead(413, { connection: 'close' }); return res.end(); }
      // Pela porta de entrada o endereço de verdade é o público; direto na máquina, é o próprio Host.
      const url = new URL(req.url, daPorta ? origem : `http://${req.headers.host || '127.0.0.1'}`);
      const headers = new Headers();
      for (let i = 0; i < req.rawHeaders.length; i += 2) {
        const k = req.rawHeaders[i].toLowerCase();
        if (k !== 'host' && k !== 'connection' && k !== 'x-mv-porta' && k !== 'transfer-encoding' && k !== 'upgrade') headers.append(k, req.rawHeaders[i + 1]);
      }
      const corpo = req.method !== 'GET' && req.method !== 'HEAD';
      const pedido = new Request(url, { method: req.method, headers, signal: corta.signal, ...(corpo ? { body: Readable.toWeb(req), duplex: 'half' } : {}) });
      const r = await worker.fetch(pedido, env, ctx);
      const h = {};
      for (const [k, v] of r.headers) if (k !== 'set-cookie') h[k] = v;
      const biscoitos = r.headers.getSetCookie();
      if (biscoitos.length) h['set-cookie'] = biscoitos;
      res.writeHead(r.status, h);
      if (!r.body || req.method === 'HEAD') return res.end();
      if (/event-stream/.test(h['content-type'] || '')) res.flushHeaders();
      await pipeline(Readable.fromWeb(r.body), res);
    } catch (e) {
      if (corta.signal.aborted) return; // o celular fechou a conexão: normal
      console.error('pedido', req.method, String(req.url).split('?')[0].replace(/^(\/hooks\/pluggy\/).*/, '$1...'), e);
      if (!res.headersSent) { res.writeHead(500, { 'content-type': 'application/json; charset=utf-8' }); res.end('{"error":{"code":"server_error","message":"Erro no servidor. Tente de novo."}}'); } else res.destroy();
    }
  }

  const servidor = http.createServer({ requestTimeout: 120_000, headersTimeout: 20_000 }, atender);
  return {
    servidor, env, worker, ctx,
    rodarAgendado: cron => {
      if (cron === '* * * * *') { ctx.waitUntil(env.oficina.tocar()); ctx.waitUntil(env.limpeza.tocar()); ctx.waitUntil(pedidos.tocar()); }
      return worker.scheduled({ cron, scheduledTime: Date.now() }, env, ctx);
    },
    async esperar() { while (pendentes.size) await Promise.all(pendentes); },
    async fechar(prazo = 20_000) {
      env.limpeza.parada = true; // a rodada em andamento não começa outra conversa
      servidor.close(); servidor.closeIdleConnections();
      await Promise.race([Promise.all(pendentes), new Promise(r => setTimeout(r, prazo).unref())]);
      servidor.closeAllConnections(); pedidos.gravar();
      banco.fechar();
    },
  };
}

if (process.argv[1] && import.meta.url === pathToFileURL(realpathSync(process.argv[1])).href) {
  const dados = process.env.MV_DADOS || join(homedir(), 'servidor', 'minha-vida', 'dados');
  const arq = process.env.MV_AMBIENTE || join(homedir(), 'servidor', 'minha-vida', 'ambiente.env');
  const segredos = lerEnv(readFileSync(arq, 'utf8'));
  const { MV_ORIGEM: origem = '', MV_PORTA, MV_AGENDA, ...resto } = segredos;
  const porta = Number(process.env.MV_PORTA || MV_PORTA || 8795);
  const app = await montar({ dados, segredos: resto, origem, versao: basename(realpathSync(RAIZ)), ...(process.env.MV_DIST ? { dist: process.env.MV_DIST } : {}) });
  app.env.discoLivre = () => statfs(dados).then(s => s.bavail * s.bsize).catch(() => undefined); // anexo novo não entra com o disco quase cheio (src/arquivos.js)
  app.servidor.listen(porta, '127.0.0.1', () => console.log(`Minha Vida em http://127.0.0.1:${porta}`));
  // Antes da virada a agenda fica desligada: dois servidores não podem sincronizar o banco e mandar avisos ao mesmo tempo.
  const parar = (process.env.MV_AGENDA ?? MV_AGENDA) === '1' ? agendar(app.rodarAgendado) : () => {};
  let saindo = false;
  for (const s of ['SIGTERM', 'SIGINT']) process.on(s, async () => {
    if (saindo) return;
    saindo = true; parar();
    await app.fechar();
    process.exit(0);
  });
}
