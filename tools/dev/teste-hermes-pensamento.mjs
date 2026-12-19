// Hermes no redesenho limpo: pensamento e etapas ao vivo, bloco "Pensou por", custo, cápsula de áudio e folha de anexar.
// API e EventSource simulados no navegador (sem Worker, sem login). Execute após npm run build, com Edge em 9333
// e python -m http.server 8799 --bind 127.0.0.1 --directory dist. Uso: node tools/dev/teste-hermes-pensamento.mjs [prefixo-das-capturas]
import { strict as assert } from 'node:assert';
import { connect } from './cdp.mjs';

const pre = process.argv[2] || 'pens';
const c = await connect();
const { js, send, sleep } = c;
const ok = m => console.log('OK', m);
const CONV = 'api_1797000000_vivo01';

const fake = `
(() => {
  if (location.origin !== 'http://127.0.0.1:8799') return;
  const CONV = '${CONV}';
  const agora = Date.now();
  const W = window.__hm = { fase: 'vivo', passos: [], msgs: [{ id: 1, papel: 'dono', texto: 'Oi', ferramentas: [], em: agora - 600000 }, { id: 2, papel: 'hermes', texto: 'Olá! Em que posso ajudar?', ferramentas: [], em: agora - 590000 }], fontes: [] };
  const original = window.fetch.bind(window);
  window.fetch = async (req, opts = {}) => {
    const u = new URL(req.url || req, location.href), path = u.pathname, m = (opts.method || 'GET').toUpperCase();
    const J = (o, s = 200) => Response.json(o, { status: s });
    if (path === '/api/me') return J({ email: 'demo@example.invalid', name: 'Teste' });
    if (path === '/api/hermes/status') return J({ configurado: true, online: true, latencia: 30, uso: null });
    if (path === '/api/hermes/preferencias') return J({});
    if (path === '/api/hermes/conversas' && m === 'GET') return J({ conversas: [{ id: CONV, titulo: 'Plano da semana', criada: agora - 700000, atualizada: agora - 590000, trabalhando: W.fase === 'rodando', fila: 0 }] });
    if (path === '/api/hermes/conversas/' + CONV + '/mensagens') return J({ conversa: { id: CONV, titulo: 'Plano da semana' }, mensagens: W.msgs, arquivos: W.arquivos || [], custoTotal: W.fase === 'fim' ? 0.42 : 0 });
    if (path === '/api/hermes/conversas/' + CONV + '/arquivos') return J({ arquivos: W.arquivos || [] });
    if (path === '/api/hermes/conversas/' + CONV + '/execucoes') return J({ execucoes: W.fase === 'rodando' ? [{ run_id: 'run_1', status: 'running', texto: 'Planeje minha semana', criado: Date.now() }] : [] });
    if (path === '/api/hermes/conversas/' + CONV + '/enviar') { W.fase = 'rodando'; W.msgs.push({ id: 3, papel: 'dono', texto: 'Planeje minha semana', ferramentas: [], em: Date.now() }); return J({ run_id: 'run_1', status: 'started' }, 202); }
    if (path === '/api/hermes/execucoes/run_1/passos') return J({ passos: W.passos });
    if (path === '/api/hermes/execucoes/run_1') return J({ run_id: 'run_1', status: W.fase === 'fim' ? 'completed' : 'running', saida: null });
    if (path.startsWith('/api/hermes/alteracoes')) return J({ mudancas: [] });
    if (path.startsWith('/api/hermes/arquivos/')) return new Response(new Uint8Array(2000), { headers: { 'content-type': 'audio/webm' } });
    if (path.startsWith('/api/')) return J({}, 404);
    return original(req, opts);
  };
  class FakeES {
    constructor(url) { this.url = url; this.readyState = 1; this.ls = {}; W.es = this; setTimeout(() => this.onopen && this.onopen(), 10); }
    addEventListener(n, f) { (this.ls[n] = this.ls[n] || []).push(f); }
    emit(n, data, id) { const e = { data: JSON.stringify({ event: n, ...data }), lastEventId: String(id) }; (this.ls[n] || []).forEach(f => f(e)); }
    close() { this.readyState = 2; }
  }
  FakeES.CLOSED = 2;
  window.EventSource = FakeES;
})();`;

try {
  await c.size(390, 844, true, 2);
  await send('Network.enable');
  await send('Network.setBypassServiceWorker', { bypass: true });
  await send('Network.setCacheDisabled', { cacheDisabled: true });
  await send('Emulation.setEmulatedMedia', { features: [{ name: 'prefers-reduced-motion', value: 'reduce' }] });
  await send('Page.addScriptToEvaluateOnNewDocument', { source: fake });
  await c.go('http://127.0.0.1:8799/?teste=ux#hermes');
  await send('Page.reload', { ignoreCache: true });
  await sleep(1500);
  await js(`document.querySelector('[data-act="hmopen"][data-id="${CONV}"]').click()`); await sleep(1200);
  await js(`(()=>{const i=document.querySelector('#hm-input');i.value='Planeje minha semana';i.dispatchEvent(new Event('input',{bubbles:true}))})()`);
  await sleep(200);
  await js(`(()=>{const b=document.querySelector('[data-act="hmsend"]');if(!b)throw new Error('sem botão de enviar');b.click()})()`);
  await sleep(900);
  assert(await js(`!!document.querySelector('.hm-msg.live .hm-work')`), 'sem bolha ao vivo');
  ok('bolha ao vivo');

  const t0 = await js('Date.now()');
  await js(`__hm.es.emit('tool.started', { tool: 'terminal', preview: 'minha_vida.py agenda --semana', timestamp: ${t0 / 1000} }, 1)`);
  await js(`__hm.passos = [{ em: ${t0 - 500}, pensamento: 'O dono quer um plano para a semana. Vou ver a agenda e as tarefas abertas antes de sugerir horários.', ferramentas: ['terminal'] }]`);
  await sleep(3200); // a sondagem de /passos roda a cada 2,5 s
  assert(/plano para a semana/.test(await js(`document.querySelector('.hm-msg.live .hm-work-pens')?.textContent||''`)), 'pensamento ao vivo não apareceu');
  ok('pensamento ao vivo aparece');
  await c.shot(`${pre}-1-vivo`);

  // o dono abre o bloco; novos eventos não podem fechá-lo
  const abriu = await js(`(()=>{const s=document.querySelector('.hm-msg.live .hm-pensou summary');if(!s)return false;s.click();return true})()`);
  assert(abriu, 'sem details ao vivo');
  await sleep(300);
  await js(`__hm.es.emit('tool.completed', { tool: 'terminal', timestamp: ${(t0 + 2000) / 1000} }, 2)`);
  await js(`__hm.es.emit('message.delta', { delta: 'Aqui vai um plano leve para a semana.' }, 3)`);
  await sleep(400);
  assert(await js(`!!document.querySelector('.hm-msg.live .hm-pensou[open]')`), 'o bloco aberto fechou sozinho');
  ok('bloco aberto continua aberto durante a transmissão');
  await c.shot(`${pre}-2-vivo-aberto`);

  // termina: o histórico passa a ter pensamento, etapas e custo
  await js(`__hm.fase='fim'; __hm.msgs.push(
    { id: 4, papel: 'hermes', texto: '', ferramentas: ['terminal'], pensamento: 'O dono quer um plano para a semana. Vou ver a agenda e as tarefas abertas antes de sugerir horários.', em: ${t0 + 2000} },
    { id: 5, papel: 'hermes', texto: 'Aqui vai um plano leve para a semana.', ferramentas: [], em: ${t0 + 9000}, custo: { entrada: 52000, saida: 900, cacheLido: 40000, cacheGravado: 0, modelo: 'gpt-6.3-astra', usd: 0.42 } })`);
  await js(`__hm.es.emit('run.completed', { output: 'Aqui vai um plano leve para a semana.' }, 4)`);
  await sleep(1500);
  assert(await js(`!document.querySelector('.hm-msg.live')`), 'bolha ao vivo não fechou');
  const resumo = await js(`[...document.querySelectorAll('.hm-pensou-btn')].map(s=>s.textContent.trim()).pop()||''`);
  assert(/Pensou por/.test(resumo) && /1 etapa/.test(resumo), 'resumo: ' + resumo);
  await js(`[...document.querySelectorAll('[data-act=hmmsgmenu]')].at(-1).click()`); await sleep(460);
  const custo = await js(`document.querySelector('#layer [data-act=hmcusto] .hm-menu-cnt')?.textContent.trim()`);
  assert.equal(custo, '≈ US$ 0,42');
  await js('history.back()'); await sleep(550);
  ok('histórico: ' + resumo + ' · ' + custo);
  await c.shot(`${pre}-3-pronto`);

  // folha de anexar: abre, tem as 3 opções, fecha com Voltar
  const h0 = await js('history.length');
  await js(`(()=>{const b=document.querySelector('[data-act="hmattach"]')||document.querySelector('.hm-comp [aria-label*="nexar"]');if(!b)throw new Error('sem botão de anexar');b.click()})()`);
  await sleep(600);
  const opcoes = await js(`[...document.querySelectorAll('#layer [data-act="hmattpick"]')].map(b=>b.textContent.trim())`);
  assert(opcoes.join('|') === 'Câmera|Fotos|Vídeos|Arquivo', 'opções de anexar: ' + JSON.stringify(opcoes));
  await c.shot(`${pre}-4-anexar`);
  assert(await js('!!(history.state && history.state.mvLayer)') || await js('history.length') === h0 + 1, 'folha sem entrada no histórico');
  await js('history.back()'); await sleep(500);
  assert(await js(`!document.querySelector('#layer [data-act="hmattpick"]')`), 'Voltar não fechou a folha de anexar');
  ok('folha de anexar: ' + opcoes.join(', ') + '; Voltar fecha');

  // cápsula de áudio: sem <audio controls> visível
  await js(`__hm.arquivos=[{ id:'arq_audio000000000000001', nome:'Áudio 14h13.webm', tipo:'audio/webm', tamanho: 107000, origem:'dono', criado: Date.now()-60000, transcricao:'Coloca leite, pão e café na lista' }];
    __hm.msgs.push({ id: 6, papel: 'dono', texto: '[[arquivo:arq_audio000000000000001]]', ferramentas: [], em: Date.now()-60000 })`);
  await js(`location.hash='hoje'`); await sleep(400); await js(`location.hash='hermes'`); await sleep(400);
  await js(`document.querySelector('[data-act="hmopen"][data-id="${CONV}"]')?.click()`); await sleep(1500);
  await js(`document.querySelector('#hm-msgs').scrollTop=1e6`); await sleep(300);
  const audio = await js(`({ caps: document.querySelectorAll('[data-act="hmaudio"]').length, nativo: [...document.querySelectorAll('audio')].filter(a=>a.controls&&a.offsetParent).length, tr: document.querySelector('.hm-voz-tr')?.textContent.trim()||'' })`);
  assert(audio.caps >= 1 && audio.nativo === 0, 'áudio: ' + JSON.stringify(audio));
  ok('cápsula de áudio própria (sem player nativo); transcrição: ' + audio.tr);
  await c.shot(`${pre}-5-audio`);

  const exc = c.logs.filter(l => l.startsWith('EXC'));
  assert.deepEqual(exc, []);
  console.log('OK: Hermes limpo');
} finally { c.close(); }
