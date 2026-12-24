// O comando antigo de publicar tem de se recusar a rodar. A prova é feita numa pasta de mentira, com wrangler, vite e npx falsos
// que só deixam uma marca: se a trava sumir, o teste falha sem nunca chegar perto da conta de verdade.
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { spawnSync } from 'node:child_process';
import { chmodSync, copyFileSync, existsSync, mkdirSync, mkdtempSync, readFileSync, rmSync, writeFileSync } from 'node:fs';
import { delimiter, dirname, join } from 'node:path';
import { tmpdir } from 'node:os';
import { fileURLToPath } from 'node:url';

const RAIZ = join(dirname(fileURLToPath(import.meta.url)), '..', '..');
const ANTIGO = 'vite build && wrangler deploy';

function rodar(deploy) {
  const pasta = mkdtempSync(join(tmpdir(), 'deploy-'));
  try {
    const bin = join(pasta, 'node_modules', '.bin'), marca = join(pasta, 'PUBLICOU');
    mkdirSync(bin, { recursive: true }); mkdirSync(join(pasta, 'tools'));
    copyFileSync(join(RAIZ, 'tools', 'deploy-bloqueado.mjs'), join(pasta, 'tools', 'deploy-bloqueado.mjs'));
    writeFileSync(join(pasta, 'package.json'), JSON.stringify({ name: 'falso', private: true, scripts: { deploy } }));
    for (const n of ['wrangler', 'vite', 'npx']) {
      const f = join(bin, n);
      writeFileSync(f, `#!/bin/sh\necho ${n} >> "${marca}"\n`); chmodSync(f, 0o755);
    }
    const env = { ...process.env, HOME: pasta, PATH: bin + delimiter + process.env.PATH, CLOUDFLARE_API_TOKEN: 'falso', npm_config_update_notifier: 'false' };
    const r = spawnSync('npm', ['run', 'deploy'], { cwd: pasta, env, encoding: 'utf8', timeout: 60000 });
    return { codigo: r.status, saida: r.stdout + r.stderr, publicou: existsSync(marca) };
  } finally { rmSync(pasta, { recursive: true, force: true }); }
}

test('npm run deploy se recusa a rodar e não chama nada', { skip: process.platform === 'win32' }, () => {
  const { scripts } = JSON.parse(readFileSync(join(RAIZ, 'package.json'), 'utf8'));
  // Primeiro o texto: se alguém devolver o comando antigo, para aqui.
  assert.equal(scripts.deploy, 'node tools/deploy-bloqueado.mjs');
  for (const n of ['predeploy', 'postdeploy']) assert.equal(scripts[n], undefined);
  const r = rodar(scripts.deploy);
  assert.equal(r.codigo, 1);
  assert.equal(r.publicou, false);
  assert.match(r.saida, /DESLIGADO\. Nada foi publicado/);
});

test('a prova acima enxerga uma publicação quando ela acontece', { skip: process.platform === 'win32' }, () => {
  assert.equal(rodar(ANTIGO).publicou, true);
});
