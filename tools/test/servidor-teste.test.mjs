// O servidor de demonstração (ferramentas/servidor-teste.mjs) não pode depender da máquina em que roda: a prova do Windows e a do emulador usam o mesmo.
import { test } from 'node:test';
import assert from 'node:assert/strict';
import http from 'node:http';
import { spawn } from 'node:child_process';
import { mkdtempSync, rmSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { fileURLToPath } from 'node:url';

const RAIZ = fileURLToPath(new URL('../../', import.meta.url));
const portaLivre = () => new Promise(r => { const s = http.createServer().listen(0, '127.0.0.1', () => { const { port } = s.address(); s.close(() => r(port)); }); });
const dorme = ms => new Promise(r => setTimeout(r, ms));
async function ate(f, s = 20) { for (const fim = Date.now() + s * 1000; Date.now() < fim; await dorme(150)) { const r = await f().catch(() => null); if (r) return r; } return null; }
// o /proc/meminfo que a máquina teria: null é o Windows, que não tem esse arquivo
const comMemoria = texto => 'data:text/javascript,' + encodeURIComponent(`import fs from 'node:fs'; import { syncBuiltinESMExports } from 'node:module';
  const ler = fs.readFileSync, t = ${JSON.stringify(texto)}; fs.readFileSync = (f, ...r) => { if (f !== '/proc/meminfo') return ler(f, ...r); if (t === null) throw new Error('ENOENT'); return t; }; syncBuiltinESMExports();`);

for (const [maquina, meminfo] of [['sem /proc/meminfo, como o Windows', null], ['com pouca memória livre, como o notebook com o emulador ligado', 'MemAvailable:    1048576 kB\n']])
  test(`agente de demonstração começa e pede aprovação numa máquina ${maquina}`, async () => {
    const porta = await portaLivre(), base = `http://127.0.0.1:${porta}`, pasta = mkdtempSync(join(tmpdir(), 'mv-prova-'));
    const p = spawn(process.execPath, ['--import', comMemoria(meminfo), 'ferramentas/servidor-teste.mjs', String(porta), join(pasta, 'dados')], { cwd: RAIZ, stdio: ['ignore', 'pipe', 'pipe'] });
    let saida = ''; for (const s of [p.stdout, p.stderr]) s.on('data', d => { saida += d; });
    try {
      assert.ok(await ate(async () => (await fetch(base + '/saude')).ok), 'o servidor não subiu: ' + saida);
      const cookie = (await fetch(base + '/auth/dev', { redirect: 'manual' })).headers.get('set-cookie').split(';')[0];
      const api = async (m, u, b) => (await fetch(base + u, { method: m, headers: { cookie, origin: base, 'content-type': 'application/json' }, body: b && JSON.stringify(b) })).json();
      const { id } = await api('POST', '/api/hermes/conversas', {});
      await api('POST', `/api/hermes/conversas/${id}/enviar`, { texto: 'trabalho aprovar um', modoDaConversa: true });
      const pedido = await ate(async () => (await api('GET', '/api/hermes/avisos?desde=1')).pedidos?.[0]);
      assert.ok(pedido, 'o pedido não apareceu; agentes: ' + JSON.stringify((await api('GET', '/api/hermes/agentes')).agentes?.map(a => a.estado)));
    } finally { const fim = new Promise(r => p.once('exit', r)); p.kill(); await fim; rmSync(pasta, { recursive: true, force: true }); }
  });
