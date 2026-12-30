// bancada.sh mudanca com a nuvem (ferramentas/nuvem): o que passou lá não roda aqui, o que faltou roda, e nuvem fora do ar nunca vira falha do app.
// A nuvem é de mentira, e o que rodaria no notebook só escreve o nome: aqui se prova quem faz o quê.
import test from 'node:test';
import assert from 'node:assert/strict';
import { spawnSync } from 'node:child_process';
import { chmodSync, mkdirSync, mkdtempSync, readFileSync, rmSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { fileURLToPath } from 'node:url';
import { join } from 'node:path';

const RAIZ = fileURLToPath(new URL('../../', import.meta.url)), temGit = spawnSync('git', ['-C', RAIZ, 'rev-parse', 'HEAD^{commit}']).status === 0;
/** Roda o mudanca. nuvem: { pode, sai, placar, falta, passou }; pede: o que escolher.py diria. */
function mudanca(t, nuvem, pede) {
  const d = mkdtempSync(join(tmpdir(), 'nuvem-')); t.after(() => rmSync(d, { recursive: true, force: true })); mkdirSync(join(d, 'Android/filas'), { recursive: true });
  const fake = join(d, 'fake.sh'); writeFileSync(fake, `#!/bin/bash
echo "$@" >>"${d}/chamadas"; case "$1" in pode) exit ${nuvem.pode ?? 0} ;; rodar) mkdir -p "$2"; ${['placar', 'falta', 'passou'].map(k => `cat >"$2/${k}.txt" <<'X'\n${nuvem[k] ? nuvem[k] + '\n' : ''}X`).join('\n')}
exit ${nuvem.sai ?? 0} ;; esac\n`); chmodSync(fake, 0o755);
  const s = readFileSync(join(RAIZ, 'ferramentas/bancada.sh'), 'utf8'), i = s.indexOf('case "${1:-}" in\nrapido)'); assert.ok(i > 0);
  const troca = `NUVEM=("${fake}"); rapido() { echo AQUI-rapido; FALHOU=''; return 0; }; servidor() { echo AQUI-servidor; }; roteiro() { echo "AQUI-roteiro $(basename "$1") [$2]"; }; antigo() { echo "AQUI-antigo $1 $2 [$3]"; }; desligar_antigo() { :; }; soltar_memoria() { :; }; emulador_novo() { :; }; anotar() { :; }; git() { case "$1" in add) ;; diff) echo src/x.js ;; *) command git "$@" ;; esac; }; python3() { case "$*" in *escolher.py*) printf '%s\\n' ${pede.map(x => `'${x}'`).join(' ')} ;; *) command python3 "$@" ;; esac; }\n`;
  const b = join(d, 'bancada.sh'); writeFileSync(b, s.slice(0, i).replace(/^AQUI=.*$/m, `AQUI='${RAIZ.replace(/\/$/, '')}'`) + troca + s.slice(i));
  const r = spawnSync('bash', [b, 'mudanca', 'HEAD'], { encoding: 'utf8', timeout: 170000, input: '', env: { ...process.env, HOME: d, MV_SO_AQUI: '', MV_FOTOS: join(d, 'fotos') } }); let chamadas = ''; try { chamadas = readFileSync(join(d, 'chamadas'), 'utf8'); } catch {}
  return { sai: r.status, tudo: r.stdout + r.stderr, aqui: r.stdout.split('\n').filter(l => l.startsWith('AQUI-')), chamadas, provas: spawnSync('cat', [join(d, 'Android/filas/provas.txt')], { encoding: 'utf8' }).stdout };
}
const PEDE = ['avisos.py *', 'novo_chat.py aprovar,agentes', 'trancado.py@11 *'];
const so = temGit ? test : test.skip;

so('passou tudo na nuvem: nada roda no notebook, e o roteiro inteiro fica anotado como passado', t => {
  const r = mudanca(t, { placar: 'passou     59 s  servidor\npassou    300 s  celular avisos-1', passou: 'avisos\nnovo_chat:aprovar,agentes\ntrancado@11' }, PEDE);
  assert.equal(r.sai, 0, r.tudo); assert.deepEqual(r.aqui, []); assert.match(r.chamadas, /rodar \S+ servidor app celular avisos novo_chat:aprovar,agentes trancado@11/); assert.match(r.tudo, /celular avisos-1 \(nuvem\)/); assert.match(r.tudo, /mudanca: passou/); assert.match(r.provas, /\tprova: avisos\t/); assert.doesNotMatch(r.provas, /novo_chat/); // só pedaços não valem como inteiro
});
so('nuvem desligada, atrasada ou barrada pela trava: tudo roda aqui, e não conta como falha', t => {
  for (const n of [{ pode: 75 }, { sai: 75 }, { sai: 2 }]) { const r = mudanca(t, n, PEDE); assert.equal(r.sai, 0, r.tudo); assert.deepEqual(r.aqui, ['AQUI-rapido', 'AQUI-servidor', 'AQUI-roteiro avisos.py []', 'AQUI-roteiro novo_chat.py [aprovar,agentes]', 'AQUI-antigo 11 trancado.py []']); }
});
so('falhou na nuvem: a mudança falha, e o notebook não repete', t => {
  const r = mudanca(t, { sai: 1, placar: 'FALHOU    300 s  celular avisos-1: FALHOU   200 s  emulador: avisos  (o aviso some sozinho)\npassou     59 s  servidor' }, PEDE); assert.equal(r.sai, 1); assert.deepEqual(r.aqui, []); assert.match(r.tudo, /mudanca: FALHOU/); assert.match(r.tudo, /o aviso some sozinho/); assert.equal(r.provas, '');
});
so('o que só se repetiu uma vez sai como CONFERIR', t => { const r = mudanca(t, { sai: 1, placar: 'CONFERIR  300 s  celular avisos-1: CONFERIR  200 s  emulador: avisos' }, PEDE); assert.equal(r.sai, 1); assert.match(r.tudo, /mudanca: CONFERIR/); });
so('uma máquina não chegou a testar: só a parte dela roda aqui, com o app montado aqui', t => {
  const r = mudanca(t, { placar: 'passou     59 s  servidor\nNÃO RODOU  70 s  celular avisos-2: parou em «preparar»', falta: 'avisos:vencido,sem_rede\ntrancado@11' }, PEDE); assert.equal(r.sai, 0, r.tudo); assert.deepEqual(r.aqui, ['AQUI-rapido', 'AQUI-roteiro avisos.py [vencido,sem_rede]', 'AQUI-antigo 11 trancado.py []']); assert.doesNotMatch(r.tudo.split('\nmudanca:')[0].split('AQUI-antigo')[1], /NÃO RODOU/);
  const s = mudanca(t, { placar: 'passou 300 s  celular avisos', falta: 'servidor' }, PEDE); assert.deepEqual(s.aqui, ['AQUI-servidor']);
});
so('o que a nuvem não roda fica aqui: gestos e voz', t => {
  const r = mudanca(t, { placar: 'passou 300 s  celular avisos' }, ['avisos.py *', 'novo_pecas.py *', 'novo_voz.py@voz *']); assert.match(r.chamadas, /celular avisos$/m); assert.deepEqual(r.aqui, ['AQUI-rapido', 'AQUI-roteiro novo_pecas.py []', 'AQUI-antigo voz novo_voz.py []']);
  const s = mudanca(t, {}, ['novo_pecas.py *']); assert.doesNotMatch(s.chamadas, /rodar/); assert.equal(s.aqui.length, 3);
});
so('sem roteiro do celular, a mudança não vai para a nuvem', t => { const r = mudanca(t, {}, ['']); assert.equal(r.chamadas, ''); assert.deepEqual(r.aqui, ['AQUI-rapido', 'AQUI-servidor']); });
