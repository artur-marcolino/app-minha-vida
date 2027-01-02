// A noite (ferramentas/madrugada.sh e bancada.sh completo --nuvem): quem prova o quê, a volta quando a nuvem falta, a noite inteira da semana e o que vira aviso.
// Árvore de mentira, com os programas de verdade dentro. A nuvem, os roteiros, o compilador, a data e o avisador são falsos: nada liga, nada sai daqui e ninguém é avisado.
import { describe, test } from 'node:test';
import assert from 'node:assert/strict';
import { execFile, execFileSync } from 'node:child_process';
import { chmodSync, cpSync, existsSync, mkdirSync, mkdtempSync, readFileSync, rmSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { fileURLToPath } from 'node:url';
import { join } from 'node:path';

const RAIZ = fileURLToPath(new URL('../../', import.meta.url));
const le = p => existsSync(p) ? readFileSync(p, 'utf8') : '';
const temRoteiros = existsSync(join(RAIZ, 'ferramentas/roteiros/avisos.py')), so = temRoteiros ? test : test.skip; // a foto que vai ao Windows não leva os roteiros
async function cena(t) {
  const d = mkdtempSync(join(tmpdir(), 'noite-')), app = join(d, 'app'), exe = (p, s) => { writeFileSync(join(d, p), s); chmodSync(join(d, p), 0o755); }; t.after(() => rmSync(d, { recursive: true, force: true }));
  for (const p of ['bin', 'casa/Android/voz/grpc', 'app/public/estela-arte', 'app/android']) mkdirSync(join(d, p), { recursive: true });
  cpSync(join(RAIZ, 'ferramentas'), join(app, 'ferramentas'), { recursive: true, filter: p => !/__pycache__|\.gradle|\/build(\/|$)/.test(p) }); writeFileSync(join(app, 'package-lock.json'), '{}'); writeFileSync(join(app, 'public/estela-arte/x'), ''); writeFileSync(join(app, '.gitignore'), 'node_modules\nbuild\npublic/estela-arte\n__pycache__\n');
  // o que rodaria aqui só escreve o nome. $CTRL/ruim-aqui: "roteiro<tab>pedaço<tab>conferência" que falha neste notebook
  const troca = `NUVEM=("$CTRL/nuvem"); fala() { echo "$*" >>"$CTRL/aqui"; }; emulador_novo() { :; }; soltar_memoria() { :; }; desligar_antigo() { :; }; apagar() { :; }; servidor() { fala servidor; }; timeout() { fala "linux $(basename "$3")"; }; gradlear() { fala "compilar $*"; saida=''; r=0; }
rapido() { fala "rapido $*"; FALHOU=''; echo 'rapido: passou, 1 s'; }; mau() { local a b c r=0; while IFS=$'\\t' read -r a b c; do [ "$a" = "$1" ] || continue; case ",$2," in ,, | *",$b,"*) printf -- '-- %s 12:00:00\\nFALHA  %s\\n' "$b" "$c"; r=1 ;; esac; done <"$CTRL/ruim-aqui"; return $r; }
roteiro() { fala "roteiro $(basename "$1" .py)\${2:+:$2}"; mau "$(basename "$1" .py)" "\${2:-}"; }; antigo() { fala "antigo $1 \${2:-trancado.py}\${3:+:$3}"; }
`; const b = join(app, 'ferramentas/bancada.sh'), s = readFileSync(b, 'utf8'), i = s.indexOf('case "${1:-}" in\nrapido)'); assert.ok(i > 0); writeFileSync(b, s.slice(0, i) + troca + s.slice(i));
  mkdirSync(join(d, 'ctrl')); const ctrl = (n, x) => writeFileSync(join(d, 'ctrl', n), x && x.replace(/\n*$/, '\n')); ctrl('ruim-aqui', ''); ctrl('ruim-la', ''); ctrl('sai', '0');
  // a nuvem: tudo passa, menos o que está em ruim-la: "trecho do pedido<tab>resultado<tab>pedaço<tab>conferência". sai: 75 é não rodou
  exe('ctrl/nuvem', `#!/usr/bin/env python3
import os, sys
C = os.environ['CTRL']; a = sys.argv[1:]; open(C + '/la', 'a').write(' '.join(a) + '\\n'); sai = int(open(C + '/sai').read())
if a[0] == 'pode': sys.exit(75 if sai == 76 else 0)
if sai: print('nuvem: nenhuma máquina do GitHub começou em 5 min. Nada rodou lá: roda aqui'); sys.exit(75)
p = a[1]; os.makedirs(p); o = [x for x in a[2:] if not x.startswith('--')]; i = o.index('celular'); ruins = [l.split('\\t') for l in open(C + '/ruim-la').read().split('\\n') if l]; T = []; mal = 0
for k, r in enumerate([x for x in o[:i] if x == 'servidor'] + (['app :novo:testDebugUnitTest', 'app :desktop:test'] if 'app' in o[:i] else []) + o[i + 1:]):
    m = [x for x in ruins if x[0] in r]; res = m[0][1] if m else 'passou'; mal |= res in ('FALHOU', 'CONFERIR'); T.append('\\t'.join([r, res, '60', '|'.join(x[3] for x in m)])); print(f"{res:<8} {60:4d} s  celular {r.split(':')[0]}-{k}" + (f": {res}   50 s  emulador: {r.split(':')[0]}  ({m[0][3]})" if m else ''))
    if k < 99 and not r.startswith('app') and r != 'servidor':
        os.makedirs(f'{p}/celular-{k}'); open(f'{p}/celular-{k}/roteiro.txt', 'w').write(r); open(f'{p}/celular-{k}/saida.txt', 'w').write(''.join(f'-- {x[2]} 12:00:00\\nFALHA  {x[3]}\\n' for x in m if res != 'NÃO RODOU'))
open(p + '/partes.tsv', 'w').write('\\n'.join(T) + '\\n')
for x in ('debug', 'prova'): os.makedirs(f'{p}/apk/{x}'); open(f'{p}/apk/{x}/novo-{x}.apk', 'w').write('de-la')
sys.exit(1 if mal else 0)
`);
  exe('bin/pgrep', '#!/bin/sh\nexit 1\n'); exe('bin/systemd-run', '#!/bin/sh\n'); exe('bin/npm', '#!/bin/sh\nmkdir -p node_modules\n'); exe('bin/curl', '#!/bin/sh\n'); exe('bin/avisador', '#!/bin/sh\ncase "$2" in criar) printf "%s\\n" "$@" >>"$CTRL/aviso" ;; esac; echo "{}"\n');
  const amb = { ...process.env, HOME: join(d, 'casa'), PATH: `${d}/bin:${process.env.PATH}`, CTRL: join(d, 'ctrl'), GIT_CONFIG_GLOBAL: '/dev/null', GIT_AUTHOR_NAME: 'x', GIT_AUTHOR_EMAIL: 'x@x', GIT_COMMITTER_NAME: 'x', GIT_COMMITTER_EMAIL: 'x@x', ESTADO: join(d, 'estado'), PASTA: join(d, 'noite'), WINDOWS: 'true', MEMORIA: 'true', MV: 'avisador', CONVERSA: 'conversa_de_mentira', FOLGA: '0', QUIETO: '0', DA_NOITE: 'prova' }; for (const k of Object.keys(amb)) if (/^(MV_|GITHUB_ACTIONS|(COMPLETO|RAMO|ENSAIO|UM_SO|HOJE)$)/.test(k)) delete amb[k]; // os ajustes da noite que chamou esta prova não entram na de mentira
  const sh = (c, mais = {}) => new Promise(ok => execFile('bash', ['-c', c], { cwd: app, encoding: 'utf8', timeout: 170000, maxBuffer: 1 << 26, env: { ...amb, ...mais } }, (e, stdout, stderr) => ok({ status: e ? e.code ?? 1 : 0, stdout, stderr })).stdin.end());
  assert.equal((await sh('git init -q -b nativo . && git add -A && git commit -qm x')).status, 0);
  const pega = n => { const x = le(join(d, 'ctrl', n)).trim(); rmSync(join(d, 'ctrl', n), { force: true }); return x ? x.split('\n') : []; };
  return { d, app, sh, ctrl, pega, estado: n => le(join(d, 'estado', n)),
    async completo(...a) { const r = await sh(`ferramentas/bancada.sh completo ${a.join(' ')}`); return { sai: r.status, tudo: r.stdout + r.stderr, aqui: pega('aqui'), la: pega('la') }; },
    async muda() { writeFileSync(join(app, 'android/x.kt'), String(Math.random())); assert.equal((await sh('git add -A && git commit -qm y')).status, 0); },
    async noite(HOJE, mais = {}) { rmSync(join(d, 'estado/registro.log'), { force: true }); const r = await sh(`ferramentas/madrugada.sh; [ ! -e "$ESTADO/ultima" ] || touch -d "${HOJE} 07:00" "$ESTADO/ultima"`, { HOJE, UM_SO: 'ferramentas/bancada.sh roteiros', ...mais }); return { tudo: r.stdout + r.stderr, reg: le(join(d, 'estado/registro.log')), aviso: pega('aviso').join('\n'), aqui: pega('aqui'), la: pega('la') }; } };
}
// a lista do notebook mora em nuvem.py; "fluidez" nem entra na noite, e a voz é conferida à parte
const LISTA = temRoteiros ? execFileSync('python3', ['-Ic', 'import sys; sys.dont_write_bytecode = True; sys.path.insert(0, sys.argv[1]); import nuvem; print("\\n".join([x for x in nuvem.SO_AQUI if x != "novo_voz"] + [f"{r}:{p}" for r, ps in nuvem.PEDACO_AQUI.items() for p in ps if p != "fluidez"]))', join(RAIZ, 'ferramentas/nuvem')], { encoding: 'utf8' }).trim().split('\n').map(x => 'roteiro ' + x).sort() : [];
const roteiros = l => l.filter(x => /^(roteiro|antigo)/.test(x)).sort(), DELA = x => !/essencial|antigo voz/.test(x);

describe('a noite', { concurrency: 4 }, () => {
so('noite comum: lá vai tudo o que pode, com o app encolhido; aqui, só a lista, o app antigo, a voz e o Linux', async t => {
  const c = await cena(t), r = await c.completo('--nuvem', '$CTRL/n1'); assert.equal(r.sai, 0, r.tudo); assert.match(r.tudo, /completo: passou/);
  assert.deepEqual(roteiros(r.aqui).filter(DELA), LISTA, r.tudo); assert.ok(r.aqui.includes('roteiro essencial') && r.aqui.includes('antigo voz novo_voz.py') && r.aqui.some(x => x.startsWith('linux ')));
  assert.ok(!r.aqui.some(x => /^rapido|^servidor|:novo:/.test(x)), 'nem testes pequenos, nem servidor, nem o app novo se compila aqui: ' + r.aqui); assert.ok(!r.aqui.some(x => /linux (novo_compressao|ritmo|voz|voz_fluida)\./.test(x)), 'a que pede argumento ou leva 16 min não entra na noite: ' + r.aqui);
  const la = r.la.find(x => x.startsWith('rodar')); assert.match(la, / app servidor celular /); assert.match(la, /--de-novo --encolhido --inteiros/); assert.match(la, / trancado@11/); assert.doesNotMatch(la, /novo_pecas|fila|imagem|enviar_com_o_app_fechado|novo_voz|essencial/);
  assert.match(r.tudo, /^rapido: passou, 60 s \(nuvem\)$/m, 'é esta linha que solta o Windows'); assert.match(le(join(c.d, 'casa/Android/filas/medidas.jsonl')), /"estacao": "rapido".*"onde": "nuvem"/); assert.equal(le(join(c.app, 'android/novo/build/outputs/apk/prova/novo-prova.apk')), 'de-la');
});
so('nuvem fora: a parte dela roda aqui uma vez só, inteira, e não é falha', async t => {
  for (const sai of ['75', '76']) { const c = await cena(t); c.ctrl('sai', sai); const r = await c.completo('--nuvem', '$CTRL/n1'); assert.equal(r.sai, 0, r.tudo); assert.match(r.tudo, /a nuvem não rodou: a parte dela roda neste notebook/); const x = roteiros(r.aqui);
    assert.equal(new Set(x.map(y => y.split(':')[0])).size, x.length, 'nenhum roteiro em dois pedaços ou duas vezes: ' + x); assert.ok(x.includes('roteiro avisos') && x.includes('roteiro sistema') && x.includes('roteiro novo_chat') && x.includes('antigo 11 trancado.py')); assert.equal(r.aqui.filter(y => y.startsWith('rapido')).length, 1); assert.ok(r.aqui.includes('servidor')); assert.ok(r.aqui.some(y => /compilar :novo:assembleDebug :novo:assembleProva/.test(y))); }
});
so('uma máquina de lá não testou: só a parte dela roda aqui. Na segunda volta, nada que passou se repete, lá nem aqui', async t => {
  const c = await cena(t); c.ctrl('ruim-la', 'avisos:preparar\tNÃO RODOU\t\t\nnovo_controle\tFALHOU\tmudar\tligar grava'); const t0 = Math.floor(Date.now() / 1000), r = await c.completo('--nuvem', '$CTRL/n1'); assert.equal(r.sai, 1); const x = roteiros(r.aqui).filter(DELA);
  assert.deepEqual(x.filter(y => !LISTA.includes(y)).map(y => y.slice(0, 24)), ['roteiro avisos:preparar,'], 'a outra metade passou lá'); assert.match(r.tudo, /FALHOU +60 s  emulador: novo_controle, na nuvem  \(ligar grava\)/);
  c.ctrl('ruim-la', ''); const s = await c.sh('ferramentas/bancada.sh completo --nuvem "$CTRL/n2"', { MV_DESDE: String(t0) }); assert.equal(s.status, 0, s.stdout); const la = c.pega('la').find(y => y.startsWith('rodar')); assert.match(la, /n2\/r celular novo_controle --/); assert.deepEqual(roteiros(c.pega('aqui')), []);
});
so('madrugada: falhou nas duas voltas da nuvem avisa; falhou numa só, fica no registro', async t => {
  const c = await cena(t); await c.sh('mkdir -p "$ESTADO"; echo "2027-01-03 x" >"$ESTADO/inteira"'); c.ctrl('ruim-la', 'novo_controle\tFALHOU\tmudar\tligar grava'); let r = await c.noite('2027-01-05'); assert.match(r.reg, /noite comum/); assert.match(r.reg, /fim: vermelha.*falhou em: emulador: novo_controle$/m); assert.doesNotMatch(r.tudo, /comm:/); assert.match(r.aviso, /emulador: novo_controle, na nuvem  \(ligar grava\)/); assert.doesNotMatch(r.aviso, /NÃO acusou/); assert.equal(r.la.filter(x => x.startsWith('rodar')).length, 2);
  await c.muda(); c.ctrl('ruim-la', 'novo_controle\tCONFERIR\tmudar\tligar grava'); r = await c.noite('2027-01-06'); assert.equal(r.reg.match(/tropeço: .*novo_controle/g).length, 1, r.reg); assert.match(r.reg, /fim: verde/); assert.equal(r.aviso, '');
  await c.muda(); c.ctrl('ruim-la', ''); c.ctrl('sai', '75'); r = await c.noite('2027-01-07'); assert.match(r.reg, /a nuvem não rodou: a parte dela rodou no notebook \(nuvem: nenhuma máquina/); assert.match(r.reg, /fim: verde/); assert.equal(r.aviso, '');
});
so('noite inteira: tudo aqui, a nuvem ao lado; o que ela deixou escapar vai no aviso, e o alarme falso dela fica anotado e depois é decidido aqui', async t => {
  const c = await cena(t); c.ctrl('ruim-aqui', 'avisos\tvencido\tdiz que já não vale  [[1]]\nnovo_chat\tfila\tMandar já entrega\n'); c.ctrl('ruim-la', 'novo_controle\tFALHOU\tmudar\tligar grava'); let r = await c.noite('2027-01-03'); assert.match(r.reg, /noite inteira/, r.tudo);
  assert.ok(roteiros(r.aqui).includes('roteiro novo_controle') && r.aqui.includes('servidor') && r.aqui.some(x => x.startsWith('rapido --de-novo'))); assert.match(r.reg, /a nuvem deixou escapar: emulador: avisos: diz que já não vale/); assert.doesNotMatch(r.reg, /escapar:.*Mandar já/, 'a fila do chat nunca vai à nuvem: ela não a deixou escapar'); assert.match(r.reg, /só na nuvem, passou aqui: emulador: novo_controle: ligar grava/);
  assert.match(r.aviso, /NÃO acusou[^]*emulador: avisos: diz que já não vale/); assert.doesNotMatch(r.aviso.split('NÃO acusou')[0], /novo_controle/); assert.match(c.estado('alarmes-da-nuvem.tsv'), /2027-01-03\temulador: novo_controle\tligar grava/); assert.match(c.estado('inteira'), /^2027-01-03 /);
  await c.muda(); c.ctrl('ruim-aqui', ''); r = await c.noite('2027-01-04'); assert.match(r.reg, /noite comum/); assert.match(r.reg, /alarme falso conhecido da nuvem: emulador: novo_controle falhou lá nas duas voltas e passou aqui/); assert.match(r.reg, /fim: verde/); assert.equal(r.aviso, ''); assert.equal(r.aqui.filter(x => x === 'roteiro novo_controle').length, 1);
  await c.muda(); c.ctrl('ruim-aqui', 'novo_controle\tmudar\tligar grava'); r = await c.noite('2027-01-05'); assert.match(r.reg, /fim: vermelha/); assert.match(r.aviso, /novo_controle/, 'o mesmo alarme, mas falhou aqui também: é defeito');
});
so('domingo pulado, interrompido ou com o código parado: a inteira fica para a primeira noite que der, uma vez só na semana', async t => {
  const c = await cena(t); await c.sh('mkdir -p "$ESTADO"; echo "2027-01-03 x" >"$ESTADO/inteira"'); let r = await c.noite('2027-01-09'); assert.match(r.reg, /noite comum/); assert.match(r.reg, /fim: verde/); // sábado
  r = await c.noite('2027-01-12'); assert.match(r.reg, /noite inteira/, 'domingo e segunda pulados, e nada mudou desde sábado: ' + r.tudo); assert.match(r.reg, /0 escaparam lá/); r = await c.noite('2027-01-13'); assert.equal(r.reg, ''); assert.match(r.tudo, /nada mudou desde a última noite/);
  await c.muda(); r = await c.noite('2027-01-14'); assert.match(r.reg, /noite comum/);
  await c.muda(); r = await c.noite('2027-01-17', { COMPLETO: 'echo caiu' }); assert.match(r.reg, /noite inteira[^]*a bateria parou no meio/); const desde = c.estado('tipo').trim().split(' ')[2]; assert.match(c.estado('inteira'), /^2027-01-12/); r = await c.noite('2027-01-18'); assert.match(r.reg, /noite inteira[^]*fim: verde/); assert.equal(c.estado('tipo').trim(), `2027-01-18 inteira ${desde}`);
  await c.muda(); c.ctrl('sai', '75'); r = await c.noite('2027-01-24'); assert.match(r.reg, /sem comparação: a nuvem não rodou/); assert.match(r.reg, /fim: verde/); assert.equal(r.aviso, '');
});
so('a noite cede a vez a um agente, e não a uma bancada que ela mesma abriu', async t => {
  const c = await cena(t); await c.sh('mkdir -p "$ESTADO"; echo "2027-01-03 x" >"$ESTADO/inteira"'); // o pgrep de mentira devolve o processo anotado em $CTRL/pid, que mora fora da pasta da noite
  writeFileSync(join(c.d, 'bin/pgrep'), '#!/bin/sh\ncat "$CTRL/pid" 2>/dev/null\n'); writeFileSync(join(c.d, 'bateria'), '#!/bin/bash\n(cd / && exec $QUEM sleep 9) & echo $! >"$CTRL/pid"; wait; rm "$CTRL/pid"; echo "rapido: passou, 1 s"; echo "completo: passou, 0 min"\n'); chmodSync(join(c.d, 'bateria'), 0o755);
  let r = await c.noite('2027-01-05', { COMPLETO: join(c.d, 'bateria'), QUEM: 'env' }); assert.doesNotMatch(r.reg, /cedi a vez/, 'é filho da própria noite'); assert.match(r.reg, /fim: verde/);
  await c.muda(); r = await c.noite('2027-01-06', { COMPLETO: join(c.d, 'bateria'), QUEM: 'env -u DA_NOITE' }); assert.match(r.reg, /cedi a vez a \/$/m, 'é de outro agente'); assert.doesNotMatch(r.reg, /fim:/);
});
});
