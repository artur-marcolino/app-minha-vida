// servidor/voltar.sh inteiro, numa casa de mentira: systemctl e curl são bonecos, e o "servidor" responde com a versão para onde o link "atual" aponta.
import test from 'node:test';
import assert from 'node:assert/strict';
import { execFileSync, spawnSync } from 'node:child_process';
import { appendFileSync, chmodSync, cpSync, existsSync, mkdirSync, mkdtempSync, readFileSync, readlinkSync, rmSync, symlinkSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';

const RAIZ = new URL('../../', import.meta.url).pathname, casa = mkdtempSync(join(tmpdir(), 'voltar-')), CASA = join(casa, 'servidor/minha-vida'), bin = join(casa, 'bin');
const motor = join(casa, '.hermes/plugins/fala-guardada'), py = join(motor, '__init__.py');
test.after(() => rmSync(casa, { recursive: true, force: true }));
mkdirSync(bin, { recursive: true }); mkdirSync(join(casa, '.hermes/plugins'), { recursive: true });
const boneco = (nome, corpo) => { writeFileSync(join(bin, nome), '#!/bin/bash\n' + corpo + '\n'); chmodSync(join(bin, nome), 0o755); };
boneco('systemctl', `echo "$@" >> "$HOME/systemctl.log"`); boneco('sleep', ':');
boneco('curl', '[ -f "$HOME/mudo" ] && exit 7; printf \'{"ok":true,"versao":"%s"}\' "$(basename "$(readlink "$HOME/servidor/minha-vida/atual")")"');
for (const v of ['semmotor', 'aaa', 'bbb']) { mkdirSync(join(CASA, 'versoes', v, 'servidor'), { recursive: true }); writeFileSync(join(CASA, 'versoes', v, 'servidor/index.mjs'), ''); if (v !== 'semmotor') cpSync(join(RAIZ, 'servidor/fala-guardada'), join(CASA, 'versoes', v, 'servidor/fala-guardada'), { recursive: true }); }
appendFileSync(join(CASA, 'versoes/aaa/servidor/fala-guardada/__init__.py'), '# motor da aaa\n'); symlinkSync(join(CASA, 'versoes/bbb'), join(CASA, 'atual')); cpSync(join(CASA, 'versoes/bbb/servidor/fala-guardada'), motor, { recursive: true });
const voltar = v => { const r = spawnSync('bash', [join(RAIZ, 'servidor/voltar.sh'), v], { env: { ...process.env, HOME: casa, PATH: bin + ':' + process.env.PATH }, encoding: 'utf8' }); return { ...r, atual: readlinkSync(join(CASA, 'atual')).split('/').pop() }; };

test('volta, confere a versão que respondeu e diz qual é', () => {
  const r = voltar('semmotor'); assert.equal(r.status, 0, r.stdout + r.stderr); assert.match(r.stdout, /no ar: semmotor\n$/); assert.equal(r.atual, 'semmotor'); assert.match(readFileSync(join(casa, 'systemctl.log'), 'utf8'), /restart minha-vida-app/);
  assert.match(r.stdout, /para desligar/, 'versão sem o motor: ensina a desligar a pausa'); assert.ok(existsSync(py), 'e não apaga o motor que o Hermes pode estar usando');
});
test('cada versão volta com o motor dela, nos dois sentidos', () => {
  let r = voltar('aaa'); assert.equal(r.status, 0, r.stdout + r.stderr); assert.match(r.stdout, /no ar: aaa/); assert.match(readFileSync(py, 'utf8'), /# motor da aaa/);
  r = voltar('bbb'); assert.equal(r.status, 0, r.stdout + r.stderr); assert.doesNotMatch(readFileSync(py, 'utf8'), /# motor da aaa/); assert.deepEqual(execFileSync('ls', [CASA], { encoding: 'utf8' }).trim().split('\n'), ['atual', 'versoes'], 'sem sobras');
});
test('se a versão não responder, diz o nome dela e sai com erro', () => {
  writeFileSync(join(casa, 'mudo'), ''); const r = voltar('aaa'); rmSync(join(casa, 'mudo')); assert.equal(r.status, 1); assert.match(r.stdout, /a versão aaa não respondeu/);
});
test('versão que não existe: lista as que existem e não mexe em nada', () => { const r = voltar('zzz'); assert.equal(r.status, 1); assert.match(r.stdout, /bbb/); assert.equal(r.atual, 'aaa'); });
