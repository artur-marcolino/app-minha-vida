// O servidor do notebook (servidor/) de ponta a ponta: HTTP de verdade, SQLite e arquivos em pasta temporária.
import { test, before, after } from 'node:test';
import assert from 'node:assert/strict';
import { createHash, randomBytes } from 'node:crypto';
import { spawnSync } from 'node:child_process';
import http from 'node:http';
import { fileURLToPath } from 'node:url';
import { mkdtempSync, mkdirSync, readdirSync, rmSync, symlinkSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { montar, lerEnv } from '../../servidor/index.mjs';
import { quais } from '../../servidor/agenda.mjs';
import { abrirBanco, migrar } from '../../servidor/banco.mjs';
import { copiar } from '../../servidor/copia.mjs';

const ORIGEM = 'https://exemplo.test';
let raiz, app, base, hermes, soltarEvento, cortado = false;
const fetchReal = globalThis.fetch;

const ouvir = s => new Promise(r => s.listen(0, '127.0.0.1', () => r(`http://127.0.0.1:${s.address().port}`)));
const sha = s => createHash('sha256').update(s).digest('hex');
const desafioDe = v => createHash('sha256').update(v).digest('base64url');

before(async () => {
  raiz = mkdtempSync(join(tmpdir(), 'mv-'));
  mkdirSync(join(raiz, 'dist/assets'), { recursive: true });
  writeFileSync(join(raiz, 'dist/index.html'), '<!doctype html><title>oi</title>');
  writeFileSync(join(raiz, 'dist/assets/a.js'), 'export {}');
  writeFileSync(join(raiz, 'dist/_headers'), '/*\n  X-Frame-Options: DENY\n/assets/*\n  Cache-Control: public, max-age=31536000, immutable\n');
  writeFileSync(join(raiz, 'segredo.txt'), 'fora do dist');
  hermes = http.createServer((q, r) => {
    r.writeHead(200, { 'content-type': 'text/event-stream' });
    r.write('data: um\n\n');
    soltarEvento = () => r.end('data: dois\n\n');
    r.on('close', () => { if (!r.writableFinished) cortado = true; });
  });
  const urlHermes = await ouvir(hermes);
  app = await montar({
    dados: join(raiz, 'dados'), dist: join(raiz, 'dist'), origem: ORIGEM,
    segredos: { DEV_LOGIN: '1', GOOGLE_CLIENT_ID: 'cli', GOOGLE_CLIENT_SECRET: 'seg', AGENT_TOKEN: 'token-do-agente-de-teste', HERMES_URL: urlHermes, HERMES_KEY: 'k' },
  });
  base = await ouvir(app.servidor);
});
after(async () => { globalThis.fetch = fetchReal; await app.fechar(1000); hermes.closeAllConnections(); hermes.close(); rmSync(raiz, { recursive: true, force: true }); });

async function entrar() {
  const r = await fetchReal(base + '/auth/dev', { redirect: 'manual' });
  assert.equal(r.status, 302);
  return r.headers.get('set-cookie').split(';')[0];
}
const muda = (c, extra = {}) => ({ cookie: c, origin: base, 'content-type': 'application/json', ...extra });

test('estáticos: tipo, cabeçalhos, 304, 404 e nada fora da pasta', async () => {
  const r = await fetchReal(base + '/');
  assert.equal(r.status, 200);
  assert.match(r.headers.get('content-type'), /text\/html/);
  assert.equal(r.headers.get('x-frame-options'), 'DENY');
  const j = await fetchReal(base + '/assets/a.js');
  assert.match(j.headers.get('cache-control'), /immutable/);
  assert.equal((await fetchReal(base + '/', { headers: { 'if-none-match': r.headers.get('etag') } })).status, 304);
  assert.equal((await fetchReal(base + '/nao-existe')).status, 404);
  assert.equal((await fetchReal(base + '/_headers')).status, 404);
  for (const p of ['/..%2fsegredo.txt', '/%2e%2e/segredo.txt', '/assets/..%2f..%2fsegredo.txt', '/%00']) {
    const x = await fetchReal(base + p);
    assert.ok(x.status >= 400, p); assert.doesNotMatch(await x.text(), /fora do dist/);
  }
});

test('sem sessão a API recusa; com sessão grava, devolve e acusa conflito', async () => {
  assert.equal((await fetchReal(base + '/api/me')).status, 401);
  const c = await entrar();
  assert.equal((await (await fetchReal(base + '/api/me', { headers: { cookie: c } })).json()).email, 'teste@local');
  const put = (corpo, rev) => fetchReal(base + '/api/docs/tasks', { method: 'PUT', headers: muda(c, { 'x-base-rev': String(rev) }), body: JSON.stringify(corpo) });
  assert.deepEqual((({ ok, rev }) => ({ ok, rev }))(await (await put({ items: [{ id: 'a', t: 'ção' }], at: 1 }, 0)).json()), { ok: true, rev: 1 });
  assert.equal((await put({ items: [], at: 2 }, 0)).status, 409);
  const d = await (await fetchReal(base + '/api/docs', { headers: { cookie: c } })).json();
  assert.equal(d.docs.tasks.items[0].t, 'ção');
  const tx = { items: Array.from({ length: 1500 }, (_, i) => ({ id: 't' + i, date: '2026-12-01', v: i })), at: 3 };
  assert.equal((await fetchReal(base + '/api/docs/tx', { method: 'PUT', headers: muda(c, { 'x-base-rev': '0' }), body: JSON.stringify(tx) })).status, 200);
  assert.equal(app.env.DB.cru.prepare('SELECT count(*) n FROM tx_items').get().n, 1500);
});

test('pedido de outra origem não grava', async () => {
  const c = await entrar();
  const r = await fetchReal(base + '/api/docs/tasks', { method: 'PUT', headers: muda(c, { origin: 'https://mau.test' }), body: '{"items":[]}' });
  assert.equal(r.status, 403);
});

test('pela porta de entrada valem o endereço público e nunca o login de teste', async () => {
  const porta = { 'x-mv-porta': '1' };
  assert.equal((await fetchReal(base + '/auth/dev', { headers: porta, redirect: 'manual' })).status, 404);
  const c = await entrar();
  const put = origin => fetchReal(base + '/api/docs/notes', { method: 'PUT', headers: { ...muda(c), ...porta, origin }, body: '{"items":[]}' });
  assert.equal((await put(base)).status, 403);
  assert.equal((await put(ORIGEM)).status, 200);
  const l = await fetchReal(base + '/auth/login', { headers: porta, redirect: 'manual' });
  assert.equal(new URL(l.headers.get('location')).searchParams.get('redirect_uri'), ORIGEM + '/auth/callback');
});

test('arquivo da conversa vai e volta igual, e some do disco ao apagar', async () => {
  const c = await entrar(), dados = randomBytes(300_000);
  app.env.DB.cru.prepare('INSERT INTO hermes_conv (id, title, created, updated) VALUES (?, ?, ?, ?)').run('api_teste_1', 'x', 1, 1);
  const r = await fetchReal(base + '/api/hermes/conversas/api_teste_1/arquivos', { method: 'POST', headers: muda(c, { 'content-type': 'image/png', 'x-nome': encodeURIComponent('foto ção.png') }), body: dados });
  assert.equal(r.status, 201);
  const a = await r.json();
  const v = await fetchReal(base + '/api/hermes/arquivos/' + a.id, { headers: { cookie: c } });
  assert.deepEqual(Buffer.from(await v.arrayBuffer()), dados);
  assert.deepEqual(readdirSync(join(raiz, 'dados/arquivos')), [a.id]);
  assert.equal((await fetchReal(base + '/api/hermes/arquivos/' + a.id, { method: 'DELETE', headers: muda(c) })).status, 200);
  assert.deepEqual(readdirSync(join(raiz, 'dados/arquivos')), []);
});

test('eventos ao vivo chegam na hora e a queda do celular fecha a ligação com o Hermes', async () => {
  const c = await entrar();
  app.env.DB.cru.prepare('INSERT INTO hermes_runs (run_id, conv_id, created) VALUES (?, ?, ?)').run('run_abcdef12', 'api_teste_1', Date.now());
  const abrir = async signal => {
    const r = await fetchReal(base + '/api/hermes/execucoes/run_abcdef12/eventos', { headers: { cookie: c }, signal });
    assert.equal(r.status, 200, await (r.ok ? '' : r.text()));
    const l = r.body.getReader();
    assert.match(new TextDecoder().decode((await l.read()).value), /um/);
    return l;
  };
  const l = await abrir();
  soltarEvento();
  assert.match(new TextDecoder().decode((await l.read()).value), /dois/);
  const corta = new AbortController();
  await abrir(corta.signal);
  cortado = false; corta.abort();
  for (let i = 0; i < 100 && !cortado; i++) await new Promise(r => setTimeout(r, 20));
  assert.ok(cortado);
});

test('login do app: código vale uma vez, só com o verificador certo, e vence', async () => {
  const porta = { 'x-mv-porta': '1' };
  globalThis.fetch = async (u, o) => String(u).startsWith('https://oauth2.googleapis.com/') ? Response.json({
    access_token: 'at', refresh_token: 'rt', expires_in: 3600, scope: 'openid https://www.googleapis.com/auth/calendar.events',
    id_token: 'x.' + Buffer.from(JSON.stringify({ iss: 'https://accounts.google.com', aud: 'cli', exp: Date.now() / 1000 + 600, email: 'teste@local', email_verified: true })).toString('base64url') + '.x',
  }) : fetchReal(u, o);
  const verificador = randomBytes(32).toString('base64url');
  const pegarCodigo = async (extra = '', volta = /^app\.minhavida:\/entrar\?codigo=/) => {
    const l = await fetchReal(base + '/auth/login?desafio=' + desafioDe(verificador) + extra, { headers: porta, redirect: 'manual' });
    const biscoitos = l.headers.getSetCookie().map(x => x.split(';')[0]).join('; ');
    const state = new URL(l.headers.get('location')).searchParams.get('state');
    const v = await fetchReal(`${base}/auth/callback?code=c&state=${state}`, { headers: { ...porta, cookie: biscoitos }, redirect: 'manual' });
    const alvo = v.headers.get('location');
    assert.match(alvo, volta);
    assert.ok(!v.headers.getSetCookie().some(x => x.startsWith('mv_s=')), 'o navegador não ganha sessão');
    return alvo.split('codigo=')[1];
  };
  const trocar = (codigo, ver = verificador) => fetchReal(base + '/auth/app/trocar', { method: 'POST', headers: porta, body: JSON.stringify({ codigo, verificador: ver }) });

  const c1 = await pegarCodigo(), r1 = await trocar(c1);
  assert.equal(r1.status, 200);
  const { sessao } = await r1.json();
  assert.equal((await fetchReal(base + '/api/me', { headers: { cookie: 'mv_s=' + sessao } })).status, 200);
  assert.equal((await trocar(c1)).status, 401, 'segunda vez');
  const c2 = await pegarCodigo();
  assert.equal((await trocar(c2, 'errado')).status, 401);
  assert.equal((await trocar(c2)).status, 401, 'tentativa errada queima o código');
  const c3 = await pegarCodigo();
  app.env.DB.cru.prepare('UPDATE kv SET at = ? WHERE k = ?').run(Date.now() - 1, 'app_login:' + sha(c3));
  assert.equal((await trocar(c3)).status, 401, 'vencido');
  assert.equal((await fetchReal(base + '/auth/login?desafio=curto', { headers: porta, redirect: 'manual' })).status, 400);
  // app de computador: volta só para esta máquina, na porta que ele abriu
  assert.equal((await trocar(await pegarCodigo('&porta=41234', /^http:\/\/127\.0\.0\.1:41234\/entrar\?codigo=/))).status, 200);
  for (const p of ['80', '99999', '41234.x.com', '1@x.com', '']) assert.equal((await fetchReal(base + '/auth/login?desafio=' + desafioDe(verificador) + '&porta=' + encodeURIComponent(p), { headers: porta, redirect: 'manual' })).status, 400, p);
  assert.equal((await fetchReal(base + '/auth/login?porta=41234', { headers: porta, redirect: 'manual' })).status, 400);
  // app novo, instalado ao lado do atual: a volta abre ele, e só nomes conhecidos valem
  assert.equal((await trocar(await pegarCodigo('&app=novo', /^app\.minhavida\.novo:\/entrar\?codigo=/))).status, 200);
  for (const a of ['outro', 'constructor', 'https://x.com', '']) assert.equal((await fetchReal(base + '/auth/login?desafio=' + desafioDe(verificador) + '&app=' + encodeURIComponent(a), { headers: porta, redirect: 'manual' })).status, 400, a);
  assert.equal((await fetchReal(base + '/auth/login?app=novo', { headers: porta, redirect: 'manual' })).status, 400);
  assert.equal((await fetchReal(base + '/auth/login?desafio=' + desafioDe(verificador) + '&app=novo&porta=41234', { headers: porta, redirect: 'manual' })).status, 400);
  globalThis.fetch = fetchReal;
});

test('banco: lote é tudo ou nada, e migração não roda duas vezes', async () => {
  const b = abrirBanco(':memory:');
  const pasta = new URL('../../migrations', import.meta.url).pathname;
  assert.equal(migrar(b, pasta).length, readdirSync(pasta).filter(f => f.endsWith('.sql')).length);
  assert.deepEqual(migrar(b, pasta), []);
  const put = k => b.prepare('INSERT INTO kv (k, v, at) VALUES (?, ?, ?)').bind(k, 'v', 1);
  await assert.rejects(b.batch([put('a'), put('a')]));
  assert.equal((await b.prepare('SELECT count(*) n FROM kv').first()).n, 0);
  assert.equal((await put('a').run()).meta.changes, 1);
  assert.equal(await b.prepare('SELECT v FROM kv WHERE k = ?').bind('nada').first(), null);
  b.fechar();
});

test('agenda e ambiente', () => {
  assert.deepEqual(quais(new Date('2026-12-23T04:17:00Z')), ['* * * * *', '17 */4 * * *']);
  assert.deepEqual(quais(new Date('2026-12-23T08:47:00Z')), ['* * * * *', '47 */4 * * *']);
  assert.deepEqual(quais(new Date('2026-12-23T05:17:00Z')), ['* * * * *']);
  assert.deepEqual(lerEnv('# c\nA=1\nB="x \\"y\\""\nC=a=b\n\nd=não'), { A: '1', B: 'x "y"', C: 'a=b' });
});

test('app publicado: só com sessão, e a versão bate com o arquivo', async () => {
  const c = await entrar(), pasta = join(raiz, 'dados/aplicativo'), apk = randomBytes(5000);
  assert.equal((await fetchReal(base + '/api/app/versao', { headers: { cookie: c } })).status, 404);
  mkdirSync(pasta, { recursive: true });
  writeFileSync(join(pasta, 'a-1.apk'), apk);
  writeFileSync(join(pasta, 'versao.json'), JSON.stringify({ codigo: 2, nome: '1.0.1', tamanho: 5000, sha256: createHash('sha256').update(apk).digest('hex'), arquivo: 'a-1.apk' }));
  assert.equal((await fetchReal(base + '/api/app/apk')).status, 401);
  const v = await (await fetchReal(base + '/api/app/versao', { headers: { cookie: c } })).json();
  assert.equal(v.codigo, 2); assert.equal(v.arquivo, undefined);
  const r = await fetchReal(base + '/api/app/apk', { headers: { cookie: c } });
  assert.equal(createHash('sha256').update(Buffer.from(await r.arrayBuffer())).digest('hex'), v.sha256);
  // o do Windows é outra publicação: sem ela, 404, e nunca o APK
  const w = '/api/app/versao?para=windows', pede = x => fetchReal(base + x, { headers: { cookie: c } });
  assert.equal((await pede(w)).status, 404); assert.equal((await pede('/api/app/instalador')).status, 404);
  const msi = randomBytes(6000);
  writeFileSync(join(pasta, 'w-7.msi'), msi);
  writeFileSync(join(pasta, 'versao-windows.json'), JSON.stringify({ codigo: 7, nome: '1.4.0', tamanho: 6000, sha256: createHash('sha256').update(msi).digest('hex'), arquivo: 'w-7.msi' }));
  assert.equal((await fetchReal(base + '/api/app/instalador')).status, 401);
  const vw = await (await pede(w)).json(); assert.equal(vw.para, 'windows'); assert.equal(vw.codigo, 7); assert.equal(v.para, undefined);
  assert.equal(createHash('sha256').update(Buffer.from(await (await pede('/api/app/instalador')).arrayBuffer())).digest('hex'), vw.sha256);
  writeFileSync(join(pasta, 'versao-windows.json'), JSON.stringify({ codigo: 8, nome: 'x', tamanho: 1, sha256: '', arquivo: 'a-1.apk' }));
  assert.equal((await pede('/api/app/instalador')).status, 404);
  // o app novo, instalado ao lado: sem publicação dele, 404, e nunca o arquivo do atual
  const n = '/api/app/versao?para=novo', na = '/api/app/apk?para=novo';
  assert.equal((await pede(n)).status, 404); assert.equal((await pede(na)).status, 404);
  const novo = randomBytes(7000);
  writeFileSync(join(pasta, 'novo-3.apk'), novo);
  writeFileSync(join(pasta, 'versao-novo.json'), JSON.stringify({ codigo: 3, nome: '2.0.0-teste.3', tamanho: 7000, sha256: createHash('sha256').update(novo).digest('hex'), arquivo: 'novo-3.apk' }));
  assert.equal((await fetchReal(base + na)).status, 401);
  const vn = await (await pede(n)).json(); assert.equal(vn.para, 'novo'); assert.equal(vn.codigo, 3);
  assert.equal(createHash('sha256').update(Buffer.from(await (await pede(na)).arrayBuffer())).digest('hex'), vn.sha256);
  // e o atual continua recebendo o dele
  assert.equal((await (await pede('/api/app/versao')).json()).codigo, 2);
  assert.equal(createHash('sha256').update(Buffer.from(await (await pede('/api/app/apk')).arrayBuffer())).digest('hex'), v.sha256);
});

test('cópia de segurança: com o servidor ligado, abre sozinha, leva anexos e guarda só as mais novas', async () => {
  const c = await entrar(), fim = join(raiz, 'copias');
  const r = await fetchReal(base + '/api/hermes/conversas/api_teste_1/arquivos', { method: 'POST', headers: muda(c, { 'content-type': 'text/plain', 'x-nome': 'a.txt' }), body: 'anexo' });
  const a = await r.json();
  for (let d = 1; d <= 4; d++) copiar(join(raiz, 'dados'), fim, 2, new Date(2026, 0, d));
  assert.deepEqual(readdirSync(fim).sort(), ['app-arquivos', 'app-banco-20260103-0000.sqlite', 'app-banco-20260104-0000.sqlite']);
  assert.deepEqual(readdirSync(join(fim, 'app-arquivos')), [a.id]);
  const b = abrirBanco(join(fim, 'app-banco-20260104-0000.sqlite'));
  assert.equal((await b.prepare('SELECT count(*) n FROM tx_items').first()).n, 1500);
  b.fechar();
});

test('cópia de segurança pela linha de comando, chamada pelo atalho "atual" como no backup diário', () => {
  const atalho = join(raiz, 'atual'), fim = join(raiz, 'copias-atalho');
  symlinkSync(fileURLToPath(new URL('../..', import.meta.url)), atalho);
  const r = spawnSync(process.execPath, [join(atalho, 'servidor/copia.mjs'), fim], { env: { ...process.env, MV_DADOS: join(raiz, 'dados') }, encoding: 'utf8' });
  assert.equal(r.status, 0, r.stderr);
  assert.ok(readdirSync(fim).includes(JSON.parse(r.stdout).banco)); // já saiu com 0 sem copiar nada
});
