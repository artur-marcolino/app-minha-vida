// Avisos push no service worker: um por conversa, com o nome dela, silencioso com o app na tela, e o toque abre a conversa.
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import vm from 'node:vm';

const RAW_SW = readFileSync(new URL('../../public/sw.js', import.meta.url), 'utf8');
const ORIGIN = 'https://minha-vida.minha-vida-app.workers.dev';

function carregar({ janelas = [] } = {}) {
  const listeners = new Map();
  const mostradas = [];
  const abertas = [];
  const sandbox = {
    URL, Headers, Response, setTimeout, clearTimeout,
    location: { origin: ORIGIN, href: ORIGIN + '/sw.js' },
    caches: { open: async () => ({}), keys: async () => [], delete: async () => true },
    fetch: async () => { throw new Error('sem rede'); },
    addEventListener(type, fn) { (listeners.get(type) || listeners.set(type, []).get(type)).push(fn); },
    skipWaiting: async () => {},
    registration: { showNotification: async (titulo, opts) => { mostradas.push({ titulo, ...opts }); } },
    clients: {
      claim: async () => {},
      matchAll: async () => janelas,
      openWindow: async url => { abertas.push(url); return null; },
    },
  };
  sandbox.self = sandbox;
  vm.runInContext(RAW_SW, vm.createContext(sandbox), { filename: 'public/sw.js' });
  async function disparar(type, ev) {
    const esperas = [];
    ev.waitUntil = p => esperas.push(Promise.resolve(p));
    for (const fn of listeners.get(type) || []) fn(ev);
    await Promise.all(esperas);
  }
  return { disparar, mostradas, abertas };
}

const janela = (over = {}) => {
  const msgs = [];
  return { url: ORIGIN + '/#hermes', visibilityState: 'hidden', focused: false, msgs, postMessage: m => msgs.push(m), focus: async function () { this.focused = true; return this; }, ...over };
};
const push = obj => ({ data: { json: () => obj } });
const CONV = 'api_1797000000_demo01';

test('push: título é o nome da conversa e a tag é por conversa (o novo substitui o antigo)', async () => {
  const sw = carregar();
  await sw.disparar('push', push({ conversa: CONV, run: 'run_aaaaaaaa01', titulo: 'Plano de estudos' }));
  await sw.disparar('push', push({ conversa: CONV, run: 'run_aaaaaaaa02', titulo: 'Plano de estudos' }));
  assert.equal(sw.mostradas.length, 2);
  for (const n of sw.mostradas) {
    assert.equal(n.titulo, 'Plano de estudos');
    assert.equal(n.tag, 'estela-conv-' + CONV);
    assert.equal(n.renotify, true);
    assert.equal(n.silent, false);
    assert.equal(n.data.conversa, CONV);
  }
});

test('push: sem título ou com dados inválidos cai no aviso genérico; título limpo e curto', async () => {
  const sw = carregar();
  await sw.disparar('push', push({ conversa: CONV, run: 'run_aaaaaaaa01' }));
  await sw.disparar('push', push({ conversa: 'x', titulo: 42 }));
  await sw.disparar('push', push({ conversa: CONV, titulo: 'a\n'.repeat(5) + 'b'.repeat(90) }));
  assert.equal(sw.mostradas[0].titulo, 'Rami');
  assert.equal(sw.mostradas[0].body, 'Uma resposta ficou pronta.');
  assert.equal(sw.mostradas[1].tag, 'estela-aviso');
  assert.equal(sw.mostradas[1].data.conversa, null);
  assert.ok(!sw.mostradas[2].titulo.includes('\n'));
  assert.equal([...sw.mostradas[2].titulo].length, 60);
});

test('push: só fica sem som quando essa conversa está na tela (nunca silent+renotify) e o app é avisado para fechar', async () => {
  const j = janela({ id: 'j1', visibilityState: 'visible' });
  const sw = carregar({ janelas: [j] });
  // app visível mas em outra tela (ex.: Hoje): toca normalmente
  await sw.disparar('push', push({ conversa: CONV, run: 'run_aaaaaaaa01', titulo: 'X' }));
  assert.equal(sw.mostradas[0].silent, false);
  assert.equal(sw.mostradas[0].renotify, true);
  // app informa que a conversa está aberta: sem som
  await sw.disparar('message', { data: { type: 'estela:tela', conversa: CONV }, source: { id: 'j1' } });
  await sw.disparar('push', push({ conversa: CONV, run: 'run_aaaaaaaa02', titulo: 'X' }));
  assert.equal(sw.mostradas[1].silent, true);
  assert.equal(sw.mostradas[1].renotify, false);
  // outra conversa continua tocando
  await sw.disparar('push', push({ conversa: 'api_1797000000_outra1', run: 'run_aaaaaaaa03', titulo: 'Y' }));
  assert.equal(sw.mostradas[2].silent, false);
  // app saiu da conversa: volta a tocar
  await sw.disparar('message', { data: { type: 'estela:tela', conversa: null }, source: { id: 'j1' } });
  await sw.disparar('push', push({ conversa: CONV, run: 'run_aaaaaaaa04', titulo: 'X' }));
  assert.equal(sw.mostradas[3].silent, false);
  assert.deepEqual(JSON.parse(JSON.stringify(j.msgs[0])), { type: 'estela:aviso-mostrado', conversa: CONV });
});

test('toque: app aberto recebe foco e a ordem de abrir a conversa; app fechado abre a URL da conversa', async () => {
  const fechar = { n: 0 };
  const notif = d => ({ notification: { data: d, close: () => fechar.n++ } });
  const j = janela();
  const sw = carregar({ janelas: [j] });
  await sw.disparar('notificationclick', notif({ conversa: CONV, run: 'run_aaaaaaaa01' }));
  assert.equal(fechar.n, 1);
  assert.equal(j.focused, true);
  assert.deepEqual(JSON.parse(JSON.stringify(j.msgs)), [{ type: 'estela:abrir-conversa', conversa: CONV, run: 'run_aaaaaaaa01' }]);
  assert.deepEqual(sw.abertas, []);

  const vazio = carregar();
  await vazio.disparar('notificationclick', notif({ conversa: CONV }));
  assert.deepEqual(vazio.abertas, ['/?conversa=' + CONV + '#hermes']);
});

test('trabalho: diz se ficou pronto ou falhou, tem aviso próprio e abre a conversa de onde saiu', async () => {
  const sw = carregar();
  await sw.disparar('push', push({ conversa: CONV, titulo: 'Arrumar o chat', trabalho: { id: 'api_1797000000_trab01', estado: 'pronto' } }));
  await sw.disparar('push', push({ conversa: CONV, titulo: 'Pesquisa', trabalho: { id: 'api_1797000000_trab02', estado: 'falhou' } }));
  await sw.disparar('push', push({ conversa: CONV, run: 'run_aaaaaaaa01', titulo: 'Papo' }));
  assert.deepEqual(sw.mostradas.map(n => n.titulo), ['Trabalho pronto: Arrumar o chat', 'Trabalho falhou: Pesquisa', 'Papo']);
  assert.equal(new Set(sw.mostradas.map(n => n.tag)).size, 3);
  assert.ok(sw.mostradas.every(n => n.tag.startsWith('estela-') && n.data.conversa === CONV && !n.silent));
});

test('aviso: o selo da barra do Android tem fundo transparente e é diferente do ícone colorido; os arquivos existem', async () => {
  const sw = carregar();
  await sw.disparar('push', push({ conversa: CONV, titulo: 'Papo' }));
  await sw.disparar('push', push({ conversa: CONV, titulo: 'X', trabalho: { id: 'api_1797000000_trab02', estado: 'falhou' } }));
  const [a, b] = sw.mostradas;
  assert.notEqual(a.icon, b.icon);
  for (const n of [a, b]) {
    assert.notEqual(n.badge, n.icon);
    const png = p => readFileSync(new URL('../../public' + p, import.meta.url));
    assert.ok(png(n.icon).length > 200);
    const selo = png(n.badge); // PNG: byte 25 = tipo de cor; 6 = RGBA, ou paleta/cinza com transparência em tRNS
    assert.ok(selo[25] === 6 || selo[25] === 4 || selo.includes('tRNS'));
  }
});
