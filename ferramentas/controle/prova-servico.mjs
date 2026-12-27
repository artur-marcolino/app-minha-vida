// Prova da mão como serviço: nasce no primeiro pedido, atende o servidor do app trancado como em produção, e sai sozinha quando fica parada.
//   node ferramentas/controle/prova-servico.mjs
import { spawnSync } from 'node:child_process';
import { mkdtempSync, rmSync, writeFileSync } from 'node:fs';
import { homedir, tmpdir } from 'node:os';
import { join } from 'node:path';
import { fileURLToPath } from 'node:url';
import { CASA, dorme, placar } from './bancada.mjs';

const p = placar('mão como serviço'), pasta = mkdtempSync(join(tmpdir(), 'servico-')), amb = join(pasta, 'ambiente.env'), soquete = join(process.env.XDG_RUNTIME_DIR, 'bancada-mao.sock'), raiz = fileURLToPath(new URL('../..', import.meta.url)), sd = (...a) => spawnSync('systemctl', ['--user', ...a], { encoding: 'utf8' }).stdout.trim();
writeFileSync(amb, 'TOKEN_ENC_KEY=base-da-bancada-do-controle\n');
// sem MV_CONTROLE_UNIDADE: esta mão não reinicia ninguém
const r = spawnSync('systemd-run', ['--user', '--collect', '--unit=bancada-mao', '--socket-property=ListenStream=' + soquete, '--socket-property=SocketMode=0600', `--setenv=HERMES_HOME=${CASA}`, `--setenv=MV_AMBIENTE=${amb}`, '--setenv=MV_CONTROLE_UNIDADE=', '--setenv=MV_CONTROLE_PARADA=4000', `--setenv=PATH=${homedir()}/.local/bin:/usr/local/bin:/usr/bin:/bin`, '--property=NoNewPrivileges=yes', '--property=MemoryMax=1G', process.execPath, join(raiz, 'servidor/controle/mao.mjs')], { encoding: 'utf8' });
p.certo(r.status === 0, 'soquete aberto', r.stderr);
try {
  p.certo(sd('is-active', 'bancada-mao.service') === 'inactive', 'parada até alguém pedir');
  // o mesmo aperto de servidor/minha-vida-app.service
  const codigo = `import { ligarControle } from ${JSON.stringify(join(raiz, 'servidor/controle/ligar.mjs'))}; import { writeFileSync } from 'node:fs'; const env = {}; ligarControle(env, { TOKEN_ENC_KEY: 'base-da-bancada-do-controle', MV_HERMES_CASA: ${JSON.stringify(CASA)}, MV_CONTROLE_SOQUETE: ${JSON.stringify(soquete)} });
    let preso = false; try { writeFileSync(${JSON.stringify(join(CASA, 'invasao'))}, 'x'); } catch { preso = true; }
    const t = Date.now(), a = await env.mao('GET', '/config?chaves=approvals.timeout'), t1 = Date.now(), b = await env.mao('POST', '/config', { mudancas: [['approvals.timeout', 420]] }), t2 = Date.now(), c = await env.mao('POST', '/config', { mudancas: [['approvals.timeout', null]] });
    console.log(JSON.stringify({ preso, antes: a.valores['approvals.timeout'].v, depois: b.depois['approvals.timeout'].v, fim: c.depois['approvals.timeout'].v, primeira: t1 - t, mudar: t2 - t1, pausa: env.hermesPausa() }));`;
  const x = spawnSync('systemd-run', ['--user', '--quiet', '--pipe', '--wait', '--collect', ...['NoNewPrivileges=yes', 'ProtectSystem=strict', 'ProtectHome=read-only', 'PrivateTmp=yes', 'RestrictSUIDSGID=yes', 'LockPersonality=yes'].map(v => '--property=' + v), process.execPath, '--input-type=module', '-e', codigo], { encoding: 'utf8' });
  let o = {}; try { o = JSON.parse(x.stdout); } catch { console.log(x.stdout, x.stderr); }
  rmSync(join(CASA, 'invasao'), { force: true }); console.log('nota: o ProtectHome do serviço do app', o.preso ? 'vale: ele não escreve no Hermes' : 'NÃO vale neste computador (AppArmor sem espaço de usuário): ele conseguiria escrever no Hermes');
  p.certo(o.antes === 300 && o.depois === 420 && o.fim === 300, 'a mão muda e volta', JSON.stringify(o)); console.log(`nota: primeiro pedido, com a mão nascendo, ${o.primeira} ms; mudar um ajuste, ${o.mudar} ms`);
  p.certo(sd('is-active', 'bancada-mao.service') === 'active', 'nasceu no pedido'); await dorme(12000); p.certo(sd('is-active', 'bancada-mao.service') === 'inactive', 'saiu sozinha'); p.certo(sd('is-active', 'bancada-mao.socket') === 'active', 'e a porta continua aberta');
} finally { sd('stop', 'bancada-mao.socket', 'bancada-mao.service'); rmSync(pasta, { recursive: true, force: true }); rmSync(soquete, { force: true }); }
p.fim();
