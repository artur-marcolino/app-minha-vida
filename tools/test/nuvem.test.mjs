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
case "$1" in aceita) exec python3 -I "${RAIZ}ferramentas/nuvem/nuvem.py" "$@" ;; esac
echo "$@" >>"${d}/chamadas"; case "$1" in pode) exit ${nuvem.pode ?? 0} ;; rodar) mkdir -p "$2"; ${['placar', 'falta', 'passou'].map(k => `cat >"$2/${k}.txt" <<'X'\n${nuvem[k] ? nuvem[k] + '\n' : ''}X`).join('\n')}
exit ${nuvem.sai ?? 0} ;; esac\n`); chmodSync(fake, 0o755);
  const s = readFileSync(join(RAIZ, 'ferramentas/bancada.sh'), 'utf8'), i = s.indexOf('case "${1:-}" in\nrapido)'); assert.ok(i > 0);
  const troca = `NUVEM=("${fake}"); apagar() { echo AQUI-apagar; }; rapido() { echo "AQUI-rapido$([ $# = 0 ] || echo " $*")"; FALHOU=''; return 0; }; montar() { echo AQUI-montar; }; servidor() { echo AQUI-servidor; }; roteiro() { echo "AQUI-roteiro $(basename "$1") [$2]"; }; antigo() { echo "AQUI-antigo $1 $2 [$3]"; }; desligar_antigo() { :; }; soltar_memoria() { :; }; emulador_novo() { :; }; anotar() { :; }; git() { case "$1" in add) ;; diff) echo src/x.js ;; *) command git "$@" ;; esac; }; python3() { case "$*" in *escolher.py*) printf '%s\\n' ${pede.map(x => `'${x}'`).join(' ')} ;; *) command python3 "$@" ;; esac; }\n`;
  const b = join(d, 'bancada.sh'); writeFileSync(b, s.slice(0, i).replace(/^AQUI=.*$/m, `AQUI='${RAIZ.replace(/\/$/, '')}'`) + troca + s.slice(i));
  const r = spawnSync('bash', [b, 'mudanca', 'HEAD'], { encoding: 'utf8', timeout: 170000, input: '', env: { ...process.env, HOME: d, MV_SO_AQUI: '', MV_FOTOS: join(d, 'fotos') } }); let chamadas = ''; try { chamadas = readFileSync(join(d, 'chamadas'), 'utf8'); } catch {}
  return { sai: r.status, tudo: r.stdout + r.stderr, aqui: r.stdout.split('\n').filter(l => l.startsWith('AQUI-') && l !== 'AQUI-apagar'), apagou: r.stdout.includes('AQUI-apagar'), chamadas, provas: spawnSync('cat', [join(d, 'Android/filas/provas.txt')], { encoding: 'utf8' }).stdout };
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
  const r = mudanca(t, { placar: 'passou     59 s  servidor\nNÃO RODOU  70 s  celular avisos-2: parou em «preparar»', falta: 'avisos:vencido,sem_rede\ntrancado@11' }, PEDE); assert.equal(r.sai, 0, r.tudo); assert.deepEqual(r.aqui, ['AQUI-montar', 'AQUI-roteiro avisos.py [vencido,sem_rede]', 'AQUI-antigo 11 trancado.py []']); assert.doesNotMatch(r.tudo.split('\nmudanca:')[0].split('AQUI-antigo')[1], /NÃO RODOU/);
  const s = mudanca(t, { placar: 'passou 300 s  celular avisos', falta: 'servidor' }, PEDE); assert.deepEqual(s.aqui, ['AQUI-servidor']);
  const u = mudanca(t, { placar: 'passou 59 s  servidor', falta: 'app :novo:testDebugUnitTest\ntrancado@11' }, PEDE); assert.deepEqual(u.aqui, ['AQUI-montar', 'AQUI-rapido --so :novo:testDebugUnitTest', 'AQUI-antigo 11 trancado.py []']); assert.match(u.tudo, /o resto roda neste notebook: provas do app/);
});
so('o que a nuvem não roda fica aqui: gestos e voz', t => {
  const r = mudanca(t, { placar: 'passou 300 s  celular avisos' }, ['avisos.py *', 'novo_pecas.py *', 'novo_voz.py@voz *']); assert.match(r.chamadas, /celular avisos$/m); assert.deepEqual(r.aqui, ['AQUI-montar', 'AQUI-roteiro novo_pecas.py []', 'AQUI-antigo voz novo_voz.py []']);
  const s = mudanca(t, { placar: 'passou 60 s  servidor' }, ['novo_pecas.py *']); assert.match(s.chamadas, /rodar \S+ servidor app celular$/m); assert.deepEqual(s.aqui, ['AQUI-montar', 'AQUI-roteiro novo_pecas.py []']); assert.ok(s.apagou, 'o celular simulado daqui desliga no fim');
});
so('sem roteiro do celular também vai: nada roda no notebook', t => { const r = mudanca(t, { placar: 'passou 60 s  servidor' }, ['']); assert.match(r.chamadas, /rodar \S+ servidor app celular$/m); assert.deepEqual(r.aqui, []); });
test('nuvem.py separa o que vai do que fica, e divide roteiro longo em duas máquinas', () => {
  const r = spawnSync('python3', ['-Ic', `import sys, json; sys.dont_write_bytecode = True; sys.path.insert(0, sys.argv[1]); import nuvem as n
v, f = n.separar(['novo_notas', 'avisos', 'novo_notas:imagem', 'sistema:restaurar', 'trancado@11'])
print(json.dumps([v, f, [m['nome'] for _, m in n.maquinas(['avisos', 'trancado@11', 'sistema:restaurar'])], sorted(sum((m['roteiros'][0].split(':')[1].split(',') for _, m in n.maquinas(['avisos'])), [])) == sorted(n.pedacos('avisos'))]))
for ruim in ('novo_pecas', 'nao_existe', 'avisos:a;b'):
    try: n.maquinas([ruim]); print('ACEITOU', ruim)
    except n.Nao: pass`, join(RAIZ, 'ferramentas/nuvem')], { encoding: 'utf8' });
  assert.equal(r.stderr, ''); assert.doesNotMatch(r.stdout, /ACEITOU/); const [vai, fica, nomes, todos] = JSON.parse(r.stdout);
  assert.match(vai[0], /^novo_notas:/); assert.doesNotMatch(vai[0], /imagem/); assert.deepEqual(vai.slice(1), ['avisos', 'sistema:restaurar', 'trancado@11']); assert.deepEqual(fica, ['novo_notas:imagem', 'novo_notas:imagem']);
  assert.deepEqual(nomes, ['avisos-1', 'avisos-2', 'trancado-11', 'sistema']); assert.ok(todos, 'as duas metades somam o roteiro inteiro');
});
test('rodada com partes ainda na fila não é cancelada se alguma máquina já trabalha; sem nenhuma, volta para o notebook', () => {
  const r = spawnSync('python3', ['-Ic', `import sys, tempfile, types; sys.dont_write_bytecode = True; sys.path.insert(0, sys.argv[1]); import nuvem as n
def cena(partes):
    hora = [1000.0]; cancelou = []; n.time = types.SimpleNamespace(time=lambda: hora[0], sleep=lambda s: hora.__setitem__(0, hora[0] + s), strftime=lambda *a: ''); n.pode = lambda: None; n.anotar = lambda **d: None; n.diz = lambda *a: None
    n.cancelar = lambda p: cancelou.append(p); n.subprocess = types.SimpleNamespace(run=lambda a, **k: types.SimpleNamespace(returncode=0, stdout='enviado ' + 'a' * 40, stderr=''), TimeoutExpired=TimeoutError)
    def gh(c, prazo=60):
        fim = hora[0] > 2000; quando = {'created_at': '2027-01-02T08:00:00Z', 'started_at': '2027-01-02T08:00:00Z', 'completed_at': '2027-01-02T08:01:00Z'}
        if '/jobs' in c: return {'jobs': [dict(quando, name=x, status='completed' if fim else s, conclusion='success', steps=[]) for x, s in partes]}
        return {'workflow_runs': [] if 'status=' in c else [dict(quando, id=1, name='nuvem', html_url='', status='completed' if fim else 'queued', conclusion='success')]}
    n.gh = gh
    try: return n.rodar(tempfile.mkdtemp() + '/r', servidor=True), len(cancelou)
    except n.Fora as e: return str(e), len(cancelou)
print(cena([('plano', 'completed'), ('servidor', 'in_progress'), ('celular avisos', 'queued')]))
print(cena([('plano', 'completed'), ('servidor', 'queued')]))`, join(RAIZ, 'ferramentas/nuvem')], { encoding: 'utf8' });
  assert.equal(r.stderr, ''); assert.deepEqual(r.stdout.trim().split('\n'), ['(0, 0)', "('nenhuma máquina do GitHub começou em 5 min', 1)"]);
});

/** Uma função da bancada, com nuvem, PC e Gradle de mentira: por onde tenta, e em que ordem. */
function gradlear(t, { nuvem = 0, pc = 75, falta = '', ordem = 'nuvem pc', aqui = '' }, ...args) {
  const d = mkdtempSync(join(tmpdir(), 'nuvem-')); t.after(() => rmSync(d, { recursive: true, force: true })); for (const p of ['Android/filas', 'r/android', 'r/ferramentas/pc']) mkdirSync(join(d, p), { recursive: true });
  const exe = (p, s) => { writeFileSync(join(d, p), s); chmodSync(join(d, p), 0o755); };
  exe('nuvem', `#!/bin/bash\n[ "$1" = pode ] && exit 0; echo "NUVEM \${*:3}" >>${d}/ordem; [ ${nuvem} = 75 ] && exit 75; mkdir -p "$2/app-celular"; echo da-nuvem >"$2/app-celular/saida.txt"; echo x >"$2/placar.txt"; printf '%s' '${falta}' >"$2/falta.txt"; exit ${nuvem}\n`);
  writeFileSync(join(d, 'r/ferramentas/pc/pc.py'), `import sys\nopen('${d}/ordem', 'a').write('PC ' + ' '.join(sys.argv[3:]) + '\\n')\nfor f, x in (('saida.txt', 'do-pc'), ('conferir.txt', ''), ('falta.txt', '')): open(sys.argv[2] + '/' + f, 'w').write(x)\nsys.exit(${pc})\n`);
  exe('r/android/gradlew', `#!/bin/bash\necho "AQUI $*" >>${d}/ordem; echo daqui\n`);
  const s = readFileSync(join(RAIZ, 'ferramentas/bancada.sh'), 'utf8'), i = s.indexOf('case "${1:-}" in\nrapido)'); exe('b.sh', s.slice(0, i).replace(/^AQUI=.*$/m, `AQUI='${d}/r'`) + `NUVEM=(${d}/nuvem); ORDEM='${ordem}' gradlear ${args.map(a => `'${a}'`).join(' ')}; echo "r=$r onde=$ONDE saida=$(tr '\\n' ' ' <<<"$saida")"\n`);
  const r = spawnSync('bash', [join(d, 'b.sh')], { encoding: 'utf8', timeout: 60000, input: '', env: { ...process.env, HOME: d, MV_SO_AQUI: aqui } }); return { fim: r.stdout.trim().split('\n').at(-1).trim(), erro: r.stderr, ordem: readFileSync(join(d, 'ordem'), 'utf8').trim().split('\n') };
}
test('provas do app: nuvem primeiro, mesmo com o notebook livre; ela não rodou, PC; ele não pode, notebook', t => {
  const x = ['--continue', ':desktop:test']; let r = gradlear(t, {}, ...x); assert.equal(r.fim, 'r=0 onde=nuvem saida=da-nuvem', r.erro); assert.equal(r.ordem.length, 1); assert.match(r.ordem[0], /^NUVEM app --tarefas=\[":desktop:test"\]$/);
  r = gradlear(t, { nuvem: 1 }, ...x); assert.equal(r.fim, 'r=1 onde=nuvem saida=da-nuvem'); assert.equal(r.ordem.length, 1, 'falhou lá: não se refaz aqui');
  r = gradlear(t, { nuvem: 75, pc: 0 }, ...x); assert.equal(r.fim, 'r=0 onde=pc saida=do-pc'); r = gradlear(t, { nuvem: 75 }, ...x); assert.equal(r.fim, 'r=0 onde=notebook saida=daqui'); assert.deepEqual(r.ordem.map(l => l.split(' ')[0]), ['NUVEM', 'PC', 'AQUI']);
  r = gradlear(t, { falta: 'app :novo:testDebugUnitTest\n' }, ...x); assert.equal(r.fim, 'r=0 onde=nuvem+notebook saida=da-nuvem daqui'); assert.equal(r.ordem.at(-1), 'AQUI --continue :novo:testDebugUnitTest', 'só a parte que faltou');
  r = gradlear(t, { ordem: 'pc nuvem', pc: 0 }, ...x); assert.deepEqual(r.ordem.length, 1); assert.match(r.fim, /onde=pc/); r = gradlear(t, { aqui: '1' }, ...x); assert.deepEqual(r.ordem, ['AQUI --continue :desktop:test']);
});
test('queda contada nas provas do celular é a do nosso app: a de outro programa não reprova, e a sem dono escrito reprova', () => {
  const r = spawnSync('python3', ['-I', join(RAIZ, 'tools/test/emu_quedas_test.py')], { encoding: 'utf8' }); assert.equal(r.status, 0, r.stderr); assert.match(r.stderr, /Ran 5 tests/);
});
test('palavra que o corretor do teclado trocou volta a ser a digitada, e o dia 1 não é o dia 11', () => {
  const r = spawnSync('python3', ['-I', join(RAIZ, 'tools/test/emu_teclado_test.py')], { encoding: 'utf8' }); assert.equal(r.status, 0, r.stderr); assert.match(r.stderr, /Ran 7 tests/);
});
test('o desligar atrasado do emulador não fica com a trava dele', () => {
  const r = spawnSync('bash', ['-c', `d=$(mktemp -d); FILAS=$d; AQUI=$d; sleep() { :; }; mkdir $d/bin; printf '#!/bin/sh\\nexec /bin/sleep 3\\n' >$d/bin/sleep; chmod +x $d/bin/sleep; PATH=$d/bin:$PATH; unset GITHUB_ACTIONS; eval "$(grep '^depois()' "$1")"
    exec 8>$d/trava; flock 8; depois; exec 8>&-; /bin/sleep .5; flock -n $d/trava true; r=$?; /bin/sleep 3; rm -rf $d; exit $r`, '_', join(RAIZ, 'ferramentas/bancada.sh')], { encoding: 'utf8' }); assert.equal(r.status, 0, r.stderr);
});
