// A mão do Controle (servidor/controle/mao.mjs) pelo soquete de verdade, com um comando "hermes" de mentira: o que ela aceita, o que devolve se der errado e o que nunca sai.
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { chmodSync, existsSync, mkdirSync, mkdtempSync, readFileSync, rmSync, statSync, writeFileSync } from 'node:fs';
import { homedir, tmpdir } from 'node:os';
import { join } from 'node:path';
import { abrirMao, senhasDoComputador, tapar } from '../../servidor/controle/mao.mjs';
import { chaveDaMao } from '../../servidor/controle/chave.mjs';
import { ligarControle } from '../../servidor/controle/ligar.mjs';

const SENHA = 'segredo-de-mentira-"com"-aspas-123', LOGIN = 'login-falso-abcdefghijklmnop';
// Faz as vezes do hermes e do Python dele. config.json é o que está gravado; defeito.txt liga as falhas.
const FALSO = `#!${process.execPath}
import { readFileSync, writeFileSync, existsSync, rmSync } from 'node:fs'; import { createInterface } from 'node:readline';
const casa = process.env.HERMES_HOME, f = casa + '/config.json', a = process.argv.slice(2), le = () => JSON.parse(readFileSync(f, 'utf8')), PADRAO = { 'approvals.timeout': 300, 'curator.enabled': true, 'curator.interval_hours': 168 };
const defeito = existsSync(casa + '/defeito.txt') ? readFileSync(casa + '/defeito.txt', 'utf8') : '';
writeFileSync(casa + '/chamadas.txt', JSON.stringify(a) + '\\n', { flag: 'a' });
if (a[0] === '--print-runtime-command') console.log(JSON.stringify([process.argv[1]]));
else if (a[0] === '-I') { for await (const linha of createInterface({ input: process.stdin })) { const c = le(), p = JSON.parse(linha); if (existsSync(casa + '/cai')) { rmSync(casa + '/cai'); process.exit(1); } if (p.q === 'config') console.log('lixo antes\\x1e' + JSON.stringify({ valores: Object.fromEntries((p.chaves || []).map(k => [k, { v: k in c ? c[k] : PADRAO[k] ?? null, gravado: k in c }])), foto: c, ferramentas: c._fer || [] })); else console.log('\\x1e' + JSON.stringify({ linhas: ['entrou com ' + ${JSON.stringify(SENHA)}, ${JSON.stringify(LOGIN)}] })); } }
else if (a[0] === 'config' && a[1] === 'set') { if (defeito === 'recusa:' + a[3]) process.exit(1); if (defeito !== 'mente:' + a[3]) { const c = le(); let v = a[4]; try { v = JSON.parse(v); } catch {} c[a[3]] = v; writeFileSync(f, JSON.stringify(c)); } }
else if (a[0] === 'config' && a[1] === 'unset') { const c = le(); if (!(a[2] in c)) { console.error('not set'); process.exit(1); } delete c[a[2]]; writeFileSync(f, JSON.stringify(c)); }
else if (a[0] === 'tools') { const c = le(); c._fer = (c._fer || []).filter(x => x !== a[2]); if (a[1] === 'enable') c._fer.push(a[2]); writeFileSync(f, JSON.stringify(c)); }
else if (a[0] === 'pause') writeFileSync(casa + '/ESTOP', '{}'); else if (a[0] === 'resume') rmSync(casa + '/ESTOP', { force: true });
else process.exit(1);
`;
async function abrir(t) {
  const pasta = mkdtempSync(join(tmpdir(), 'mao-')), casa = join(pasta, 'casa'), hermes = join(pasta, 'hermes.mjs'), ambiente = join(pasta, 'ambiente.env'), soquete = join(pasta, 's.sock');
  mkdirSync(casa); writeFileSync(join(casa, 'config.json'), '{}'); writeFileSync(hermes, FALSO); chmodSync(hermes, 0o700);
  writeFileSync(ambiente, `TOKEN_ENC_KEY="base-de-teste"\nHERMES_KEY='${SENHA}'\nMV_PORTA=8795\n`); writeFileSync(join(casa, 'auth.json'), JSON.stringify({ providers: { x: { access_token: LOGIN } } }));
  const mao = abrirMao({ soquete, casa, ambiente, hermes, codigo: '/nada', chave: chaveDaMao(readFileSync(ambiente, 'utf8')) }); await new Promise(r => mao.servidor.once('listening', r));
  t.after(() => { mao.fechar(); rmSync(pasta, { recursive: true, force: true }); });
  const env = {}; ligarControle(env, { TOKEN_ENC_KEY: 'base-de-teste', MV_HERMES_CASA: casa, MV_CONTROLE_SOQUETE: soquete, MV_COPIAS: pasta });
  const estranho = {}; ligarControle(estranho, { TOKEN_ENC_KEY: 'outra', MV_HERMES_CASA: casa, MV_CONTROLE_SOQUETE: soquete });
  return { env, estranho, casa, soquete, gravado: () => JSON.parse(readFileSync(join(casa, 'config.json'), 'utf8')), chamadas: () => readFileSync(join(casa, 'chamadas.txt'), 'utf8').trim().split('\n').map(x => JSON.parse(x)), defeito: d => writeFileSync(join(casa, 'defeito.txt'), d) };
}

test('grava, relê e devolve o antes e o depois; sem a chave certa não entra', async t => {
  const c = await abrir(t), r = await c.env.mao('POST', '/config', { mudancas: [['approvals.timeout', 600]] });
  assert.deepEqual([r.antes['approvals.timeout'].v, r.depois['approvals.timeout'].v], [300, 600]); assert.deepEqual(c.gravado(), { 'approvals.timeout': 600 });
  await c.env.mao('POST', '/config', { mudancas: [['approvals.timeout', null]] }); assert.deepEqual(c.gravado(), {});
  await assert.rejects(c.estranho.mao('GET', '/config'), e => e.status === 503); assert.equal(statSync(c.soquete).mode & 0o777, 0o600);
});

test('confere a lista de novo, mesmo que o servidor do app peça errado', async t => {
  const c = await abrir(t);
  for (const k of ['model.base_url', 'model.api_key', 'hooks', 'mcp_servers.x.command', '--force', 'OPENAI_API_KEY', null]) await assert.rejects(c.env.mao('POST', '/config', { mudancas: [['approvals.timeout', 60], [k, 'x']] }), e => e.code === 'chave_proibida', String(k));
  await assert.rejects(c.env.mao('POST', '/ferramenta', { nome: 'inventada', ligar: true }), e => e.status === 400); await assert.rejects(c.env.mao('POST', '/qualquer', {}), e => e.status === 404);
  assert.deepEqual(c.gravado(), {});
});

test('o Hermes recusa ou diz que gravou sem gravar: avisa e deixa como estava', async t => {
  const c = await abrir(t);
  for (const d of ['recusa', 'mente']) { c.defeito(d + ':curator.interval_hours'); await assert.rejects(c.env.mao('POST', '/config', { mudancas: [['curator.enabled', true], ['curator.interval_hours', 720]] }), e => e.status === 502, d); assert.deepEqual(c.gravado(), {}, d); }
});

test('valor que parece comando chega inteiro ao Hermes, sem passar por shell', async t => {
  const c = await abrir(t), v = ['rm -rf $HOME; echo `id`', '--force'];
  await c.env.mao('POST', '/config', { mudancas: [['approvals.deny', v]] }); assert.deepEqual(c.gravado()['approvals.deny'], v);
  assert.deepEqual(c.chamadas().find(a => a[1] === 'set').slice(0, 4), ['config', 'set', '--', 'approvals.deny']);
});

test('senha do computador nunca sai, nem com aspas, nem dentro de texto', async t => {
  const c = await abrir(t), r = JSON.stringify(await c.env.mao('GET', '/registros'));
  assert.ok(!r.includes(LOGIN) && !r.includes('segredo-de-mentira')); assert.match(r, /•••/);
  assert.ok(senhasDoComputador({ casa: c.casa, ambiente: '/nao/existe' }).includes(LOGIN));
  assert.equal(tapar('a=' + encodeURIComponent('se/gredo+1'), ['se/gredo+1']), 'a=•••');
});

test('o leitor caiu no meio: o pedido falha com aviso e o próximo já funciona', async t => {
  const c = await abrir(t); await c.env.mao('GET', '/config'); writeFileSync(join(c.casa, 'cai'), '');
  await assert.rejects(c.env.mao('GET', '/config'), e => e.status === 502); assert.ok((await c.env.mao('GET', '/config?chaves=approvals.timeout')).valores['approvals.timeout'].v === 300);
});

test('ferramenta, pausa e soltar', async t => {
  const c = await abrir(t);
  assert.deepEqual(await c.env.mao('POST', '/ferramenta', { nome: 'browser', ligar: true }), { antes: false, depois: true });
  assert.equal(c.env.hermesPausa(), null); await c.env.mao('POST', '/pausa', {}); assert.ok(c.env.hermesPausa().em); assert.ok(existsSync(join(c.casa, 'ESTOP'))); await c.env.mao('POST', '/retomar', {}); assert.equal(c.env.hermesPausa(), null);
});

test('mão de outra pasta nunca cuida do serviço de verdade', async t => {
  const c = await abrir(t); await assert.rejects(c.env.mao('POST', '/reiniciar', { agora: true }), e => e.code === 'sem_servico');
  assert.throws(() => abrirMao({ soquete: '/nao/usa', casa: '/outra', unidade: 'hermes-gateway' }), /outra pasta/); assert.notEqual(c.casa, join(homedir(), '.hermes'));
});

test('mão desligada: o servidor do app diz isso, não trava', async () => {
  const env = {}; ligarControle(env, { TOKEN_ENC_KEY: 'x', MV_CONTROLE_SOQUETE: '/nao/existe.sock', MV_HERMES_CASA: '/nao/existe', MV_COPIAS: '/nao/existe' });
  await assert.rejects(env.mao('GET', '/config'), e => e.status === 503 && e.code === 'controle_off'); assert.deepEqual([env.hermesPausa(), env.hermesMudou(), env.hermesLigado(), env.copias()], [null, 0, null, []]);
  const semChave = {}; ligarControle(semChave, {}); await assert.rejects(semChave.mao('GET', '/config'), e => e.code === 'controle_off');
});
