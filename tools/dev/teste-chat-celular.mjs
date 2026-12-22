// Chat da Rami no celular: barra de abas dentro da conversa, teclado, ordem das abas e fim da "Equipe livre".
// API e EventSource simulados no navegador: nada chega à Rami, ao Hermes nem aos dados do dono.
// Antes: npm run build, um servidor do dist (npx wrangler dev --port 8787, ou http.server) e Chrome headless em 9333.
// Uso: node tools/dev/teste-chat-celular.mjs [larguras] [--movimento]     ESTELA_URL=http://127.0.0.1:8787 ESTELA_CDP=9333
// O teclado aqui é simulado de três jeitos (VirtualKeyboard, janela que encolhe, só a área visível); não é aparelho real.
import { connect } from './cdp.mjs';

const URL_APP = process.env.ESTELA_URL || 'http://127.0.0.1:8787';
const PRE = process.env.ESTELA_PRE || 'cel';
const larguras = (process.argv[2] || '360,390').split(',').map(Number);
const ALTURA = { 360: 640, 390: 844 };
const TECLADO = { 360: 270, 390: 330 };
const CURTA = 'api_1797000000_curta1', LONGA = 'api_1797000000_longa1';
const LONGO = 'Preciso reorganizar a semana inteira: mover o dentista para quinta, deixar a sexta livre para estudar regressão, ligar para o seguro do carro antes do almoço e separar a papelada do imposto. Também quero lembrar de comprar o presente da minha mãe. FIM';

const c = await connect(Number(process.env.ESTELA_CDP || 9333));
const { js, send, sleep } = c;
let falhas = 0, total = 0;
const ok = (cond, nome, det) => { total++; if (!cond) falhas++; console.log(`${cond ? 'OK   ' : 'FALHA'} ${nome}${cond || det === undefined ? '' : ' ' + JSON.stringify(det)}`); };

const fake = modo => `
(() => {
  if (location.origin !== '${URL_APP}') return;
  const vk = Object.assign(new EventTarget(), { overlaysContent: false, boundingRect: new DOMRect() });
  Object.defineProperty(Navigator.prototype, 'virtualKeyboard', { configurable: true, get: () => ${modo === 'vk' ? 'vk' : 'undefined'} });
  ${modo === 'visual' ? `const vv = Object.assign(new EventTarget(), { scale: 1, offsetTop: 0, offsetLeft: 0, falta: 0 });
  Object.defineProperty(vv, 'height', { get: () => innerHeight - vv.falta });
  Object.defineProperty(vv, 'width', { get: () => innerWidth });
  Object.defineProperty(window, 'visualViewport', { configurable: true, get: () => vv });` : ''}
  const agora = Date.now(), conv = (id, titulo) => ({ id, titulo, criada: agora - 9e6, atualizada: agora - 5e6, trabalhando: false, fila: 0 });
  const curta = [{ id: 1, papel: 'dono', texto: 'Oi', ferramentas: [], em: agora - 6e5 }, { id: 2, papel: 'hermes', texto: 'Oi! Em que posso ajudar?', ferramentas: [], em: agora - 5e5 }];
  const longa = Array.from({ length: 40 }, (_, i) => ({ id: i + 1, papel: i % 2 ? 'hermes' : 'dono', texto: (i % 2 ? 'Resposta ' : 'Pergunta ') + (i + 1) + '. ' + 'Um texto para encher a conversa. '.repeat(i % 2 ? 4 : 1), ferramentas: [], em: agora - 9e6 + i * 1e4 }));
  const uso = { coletado: new Date().toISOString(), planos: [{ id: 'claude', nome: 'Claude Max (Hermes)', janelas: [{ id: '5h', nome: '5 horas', usado: 23, renova: new Date(agora + 9e6).toISOString() }, { id: 'sem', nome: 'Semana', usado: 41, renova: new Date(agora + 3e8).toISOString() }] }] };
  const equipe = ['opus', 'astra', 'gemini'].map(id => ({ id, nome: id, papel: 'x', estado: 'livre' }));
  const T = window.__t = { pedidos: [], vk };
  const original = window.fetch.bind(window);
  window.fetch = async (req, opts = {}) => {
    const p = new URL(req.url || req, location.href).pathname, m = (opts.method || 'GET').toUpperCase();
    const J = (o, s = 200) => Response.json(o, { status: s });
    if (!p.startsWith('/api/') && !p.startsWith('/auth/')) return original(req, opts);
    T.pedidos.push(m + ' ' + p);
    if (p === '/api/me') return J({ email: 'demo@example.invalid', name: 'Teste' });
    if (p === '/api/hermes/status') return J({ configurado: true, online: true, rami: true, latencia: 30, uso });
    if (p === '/api/hermes/preferencias') return J({});
    if (p === '/api/hermes/orquestra') return J({ atualizado: agora, agentes: equipe, trabalhos: [], linha: [] });
    if (p === '/api/hermes/conversas' && m === 'GET') return J({ conversas: [conv('${CURTA}', 'Conversa curta'), conv('${LONGA}', 'Conversa longa')] });
    for (const [id, titulo, mensagens] of [['${CURTA}', 'Conversa curta', curta], ['${LONGA}', 'Conversa longa', longa]]) {
      if (p === '/api/hermes/conversas/' + id + '/mensagens') return J({ conversa: { id, titulo }, mensagens, arquivos: [], custoTotal: 0 });
      if (p === '/api/hermes/conversas/' + id + '/execucoes') return J({ execucoes: [] });
      if (p === '/api/hermes/conversas/' + id + '/arquivos') return J({ arquivos: [] });
    }
    if (p.endsWith('/enviar') && T.falhar) return J({ error: { code: 'x', message: 'Falha simulada no envio.' } }, 500);
    if (p.endsWith('/enviar')) return J({ run_id: 'run_rami_1', status: 'started' }, 202);
    if (p === '/api/hermes/execucoes/run_rami_1') return J({ run_id: 'run_rami_1', status: 'running', saida: null });
    return J({}, 404);
  };
  window.EventSource = class { constructor() { this.readyState = 1; } addEventListener() {} close() { this.readyState = 2; } };
})();`;

let roteiro = null;
async function abrir(modo, w) {
  if (roteiro) await send('Page.removeScriptToEvaluateOnNewDocument', { identifier: roteiro });
  roteiro = (await send('Page.addScriptToEvaluateOnNewDocument', { source: fake(modo) })).identifier;
  await c.size(w, ALTURA[w] || 844, w < 761, w < 761 ? 2 : 1);
  await c.go('about:blank');
  await send('Storage.clearDataForOrigin', { origin: URL_APP, storageTypes: 'all' });
  await c.go(`${URL_APP}/?teste=ux&t=${Date.now()}#hoje`);
  await sleep(700);
}
const centro = sel => js(`(()=>{const e=[...document.querySelectorAll(${JSON.stringify(sel)})].find(e=>e.getClientRects().length);if(!e)return null;const r=e.getBoundingClientRect();return{x:r.x+r.width/2,y:r.y+r.height/2}})()`);
// Toque real: o que estiver por cima, inerte ou fora da tela não recebe.
async function tocar(sel) { const p = await centro(sel); if (!p) return false; await c.tapXY(p.x, p.y); await sleep(450); return true; }
async function ate(expr, ms = 4000) { for (let t = 0; t < ms; t += 100) { if (await js(expr)) return true; await sleep(100); } return false; }
const abaVisivel = r => js(`(()=>{const e=document.querySelector('#estela-nav [data-r=${r}]');if(!e||!e.getClientRects().length)return false;const b=e.getBoundingClientRect();const p=document.elementFromPoint(b.x+b.width/2,b.y+b.height/2);return b.bottom<=innerHeight+1&&!!p&&e.contains(p)&&!e.closest('[inert]')&&!e.closest('[aria-hidden=true]')})()`);
async function abrirConversa(id) {
  await js(`location.hash='hermes'`); await ate(`!!document.querySelector('[data-act=hmopen][data-id="${id}"]')`);
  await sleep(400); // a lista ainda está entrando em cena (animação de até 280 ms)
  await tocar(`[data-act=hmopen][data-id="${id}"]`);
  await ate(`document.querySelectorAll('#hm-msgs .hm-msg').length>1`); await sleep(400);
}
// Sobe ou desce o teclado. A faixa cinza só aparece nas fotos, no lugar onde o teclado do Android ficaria.
async function teclado(modo, w, h) {
  if (modo === 'vk') await js(`(()=>{const vk=__t.vk;vk.boundingRect=vk.overlaysContent&&${h}?new DOMRect(0,innerHeight-${h},innerWidth,${h}):new DOMRect();vk.dispatchEvent(new Event('geometrychange'))})()`);
  if (modo === 'vk' && !await js(`__t.vk.overlaysContent`)) await c.size(w, ALTURA[w] - h, true, 2);
  if (modo === 'visual') await js(`(()=>{visualViewport.falta=${h};visualViewport.dispatchEvent(new Event('resize'))})()`);
  if (modo === 'resize') await c.size(w, ALTURA[w] - h, true, 2);
  await sleep(450);
  await js(`(()=>{document.querySelector('#teclado-falso')?.remove();if(!${h}||${modo === 'resize'})return;const d=document.createElement('div');d.id='teclado-falso';d.style.cssText='position:fixed;left:0;right:0;bottom:0;height:${h}px;background:#8a8f98;z-index:99999;pointer-events:none;display:grid;place-items:center;font:16px sans-serif;color:#000';d.textContent='teclado simulado';document.body.append(d)})()`);
}
const LIVRE = `(${`()=>{const k=document.querySelector('#teclado-falso');return k?k.getBoundingClientRect().top:innerHeight}`})()`;
const medir = sel => js(`(()=>{const livre=${LIVRE},i=document.querySelector('${sel}'),b=(i.closest('.hm-foot')||i.closest('.hj-rodape')).getBoundingClientRect(),r=i.getBoundingClientRect(),m=document.querySelector('#hm-msgs');
  const u=m&&m.lastElementChild&&m.lastElementChild.getBoundingClientRect(),q=m&&m.getBoundingClientRect(),cab=document.querySelector('.hm-chead')?.getBoundingClientRect();
  return{livre,campo:[Math.round(r.top),Math.round(r.bottom)],caixa:[Math.round(b.top),Math.round(b.bottom)],linhas:Math.round(i.clientHeight/parseFloat(getComputedStyle(i).lineHeight)),rolagem:Math.round(i.scrollHeight-i.clientHeight-i.scrollTop),cabTopo:cab&&Math.round(cab.top),
  msgs:q&&Math.round(q.height),fim:m&&Math.round(m.scrollHeight-m.clientHeight-m.scrollTop),ultima:u&&[Math.round(u.top),Math.round(u.bottom)],caixaMsgs:q&&[Math.round(q.top),Math.round(q.bottom)]}})()`);
const inteiro = d => d.campo[0] >= 0 && d.campo[1] <= d.livre + 1 && d.caixa[1] <= d.livre + 1 && d.caixa[0] >= 0;

try {
  await send('Emulation.setFocusEmulationEnabled', { enabled: true });
  await send('Network.enable');
  await send('Network.setBypassServiceWorker', { bypass: true });
  await send('Network.setCacheDisabled', { cacheDisabled: true });
  await send('Emulation.setEmulatedMedia', { features: [{ name: 'prefers-reduced-motion', value: process.argv.includes('--movimento') ? 'no-preference' : 'reduce' }] });

  for (const w of larguras.filter(x => x < 761)) {
    console.log(`\n== ${w} px ==`);
    await abrir('vk', w);
    // Queixa 3: ordem das abas
    const abas = await js(`[...document.querySelectorAll('#estela-nav .mtab')].map(e=>e.textContent.trim())`);
    ok(abas.join() === 'Hoje,Rami,Agenda,Tarefas,Mais', 'barra: Hoje, Rami, Agenda, Tarefas, Mais', abas);
    const cortadas = await js(`[...document.querySelectorAll('#estela-nav .mtab span')].filter(e=>e.scrollWidth>e.clientWidth+1).length`);
    ok(!cortadas, 'nenhum rótulo cortado na barra');
    await c.shot(`${PRE}-${w}-hoje-barra`);
    await tocar('#estela-nav [data-r=mais]');
    const mais = await js(`[...document.querySelectorAll('#layer .nv[data-r]')].map(e=>e.dataset.r)`);
    ok(['financas', 'notas', 'habitos', 'estudos', 'zzz'].every(r => mais.includes(r)), 'Mais traz Finanças e as outras áreas', mais);
    await c.shot(`${PRE}-${w}-mais`);
    await tocar('#layer .nv[data-r=financas]');
    ok(await js(`location.hash==='#financas'&&document.querySelector('#estela-nav [aria-current=page]')?.dataset.r==='mais'`), 'Finanças abre por Mais e marca a aba Mais');
    await js(`location.hash='hoje'`); await sleep(400);

    // Queixa 4: equipe
    await tocar('#estela-nav [data-r=hermes]');
    ok(await js(`location.hash==='#hermes'&&document.querySelector('#estela-nav [aria-current=page]')?.dataset.r==='hermes'`), 'aba Rami abre a Rami e fica marcada');
    await js(`location.hash='hermes'`); await ate(`!!document.querySelector('[data-act=hmopen]')`); await sleep(900);
    ok(!await js(`/equipe livre|constela/i.test(document.body.textContent)||!!document.querySelector('[class*="ctl-pilula"],[data-v=constelacao]')`), 'sem "Equipe livre" nem Constelação na entrada da Rami');
    ok(!await js(`__t.pedidos.some(p=>p.includes('orquestra'))`), 'não busca mais os dados da equipe');
    await c.shot(`${PRE}-${w}-entrada`);

    // Queixa 1: barra dentro da conversa
    await abrirConversa(LONGA);
    ok(await js(`document.querySelectorAll('#hm-msgs .hm-msg').length===40`), 'conversa longa aberta');
    const vis = []; for (const r of ['hoje', 'hermes', 'agenda', 'tarefas', 'mais']) vis.push(await abaVisivel(r));
    ok(vis.every(Boolean), 'na conversa, as cinco abas aparecem e recebem o toque', vis);
    await c.shot(`${PRE}-${w}-conversa-barra`);
    await tocar('#estela-nav [data-r=agenda]');
    ok(await js(`location.hash==='#agenda'&&!!document.querySelector('.pg-agenda,.limpo-agenda')`), 'tocar em Agenda sai da conversa para a Agenda', await js(`location.hash`));
    await js(`history.back()`); await sleep(900);
    ok(await js(`location.hash==='#hermes'&&!!document.querySelector('.hm-entrada')`), 'Voltar da Agenda cai na Rami', await js(`location.hash+' '+document.querySelector('.hm-wrap')?.dataset.tela`));
    await abrirConversa(LONGA);
    await js(`history.back()`); await sleep(700);
    ok(await js(`location.hash==='#hermes'&&!!document.querySelector('.hm-entrada')`), 'Voltar dentro da conversa vai para a entrada da Rami');
    await abrirConversa(LONGA);
    await tocar('#estela-nav [data-r=mais]');
    ok(await js(`!!document.querySelector('#layer .gav')`), 'Mais abre por cima da conversa');
    await js(`history.back()`); await sleep(700);
    ok(await js(`!document.querySelector('#layer .ov:not([data-closing])')&&!!document.querySelector('#hm-msgs')`), 'Voltar fecha o Mais e continua na conversa');
    ok(await abaVisivel('tarefas'), 'depois do Mais a barra segue ativa');
    await tocar('#hm-chat-pane .hm-cab-pct');
    ok(await js(`document.querySelector('.hm-wrap')?.dataset.tela==='planos'&&!!document.querySelector('.hm-planos .hm-plano')`), 'uso dos planos continua abrindo');
    ok(await abaVisivel('agenda'), 'barra ativa também na tela dos planos');
    await tocar('#estela-nav [data-r=hermes]'); await sleep(500);
    ok(await js(`document.querySelector('.hm-wrap')?.dataset.tela==='entrada'`), 'tocar em Rami de dentro volta para o começo da Rami', await js(`document.querySelector('.hm-wrap')?.dataset.tela`));
    await js(`history.back()`); await sleep(700);
    ok(!await js(`location.hash==='#hermes'`), 'e o Voltar seguinte sai da Rami, sem passo morto', await js(`location.hash+' '+JSON.stringify(history.state)`));

    // Queixa 2: teclado
    for (const modo of ['vk', 'resize', 'visual']) {
      console.log(`-- teclado: ${modo}`);
      await abrir(modo, w);
      for (const [id, nome] of [[CURTA, 'curta'], [LONGA, 'longa']]) {
        await js(`location.hash='hoje'`); await sleep(400);
        await abrirConversa(id);
        const antes = await medir('#hm-input');
        await tocar('#hm-input');
        await teclado(modo, w, TECLADO[w]);
        let d = await medir('#hm-input');
        ok(inteiro(d), `${nome}: caixa de escrita inteira acima do teclado`, d);
        ok(d.cabTopo >= 0 && d.fim <= 2 && d.ultima[1] <= Math.min(d.livre, d.caixa[0]) + 1 && d.ultima[1] > d.caixaMsgs[0] && d.msgs >= 60, `${nome}: última mensagem à vista (${d.msgs} px de conversa)`, d);
        ok(!await js(`!!document.querySelector('#estela-nav')?.getClientRects().length`), `${nome}: barra some com o teclado`);
        await c.type(LONGO); await sleep(300);
        d = await medir('#hm-input');
        ok(inteiro(d) && d.linhas >= 3 && d.rolagem <= 2, `${nome}: rascunho de várias linhas visível até o cursor`, d);
        ok(d.cabTopo >= 0 && d.fim <= 2 && d.msgs >= 40 && d.ultima[1] <= d.livre + 1, `${nome}: conversa ainda à vista com o rascunho longo (${d.msgs} px)`, d);
        await c.shot(`${PRE}-${w}-${modo}-${nome}-teclado`);
        // Voltar do Android fecha o teclado e deixa o campo focado
        await teclado(modo, w, 0);
        d = await medir('#hm-input');
        ok(await js(`document.activeElement?.id==='hm-input'`) && await abaVisivel('agenda') && d.caixa[1] <= ALTURA[w] && d.caixa[1] >= antes.caixa[1] - 2, `${nome}: sem blur, a barra volta e a caixa desce ao lugar`, { d, antes: antes.caixa });
        ok(d.fim <= 2, `${nome}: ao fechar, a conversa segue no fim`, d);
        await teclado(modo, w, TECLADO[w]);
        ok(inteiro(await medir('#hm-input')), `${nome}: abrir de novo sem tirar o foco também funciona`);
        await teclado(modo, w, 0);
        await tocar('#estela-nav [data-r=agenda]');
        ok(await js(`location.hash==='#agenda'`), `${nome}: com o campo focado, a barra leva à Agenda`);
        await abrirConversa(id);
        ok((await js(`document.querySelector('#hm-input').value`)) === LONGO, `${nome}: o rascunho continua lá na volta`);
        await js(`(()=>{const i=document.querySelector('#hm-input');i.value='';i.dispatchEvent(new Event('input',{bubbles:true}));i.blur()})()`);
      }
      // enviar com o teclado aberto: primeiro com erro (o aviso não pode ficar atrás do teclado), depois certo
      await js(`location.hash='hoje'`); await sleep(400); await abrirConversa(CURTA);
      await tocar('#hm-input'); await teclado(modo, w, TECLADO[w]); await c.type('Mensagem de teste');
      // no aparelho, o toque num botão tira o foco do campo e o Android recolhe o teclado
      const recolher = async () => { if (!await js(`document.activeElement?.matches('textarea')`)) await teclado(modo, w, 0); };
      await js(`__t.falhar=true`); await tocar('#hm-send-btn');
      ok(await js(`__t.pedidos.some(p=>p.endsWith('/enviar'))`), 'tocar em Enviar com o teclado aberto envia de fato');
      const aviso = await js(`(()=>{const l=${LIVRE};return [...document.querySelectorAll('.toast,.hm-merr')].filter(e=>e.getClientRects().length).map(e=>{const r=e.getBoundingClientRect();return{t:e.textContent.trim().slice(0,60),topo:Math.round(r.top),fim:Math.round(r.bottom),livre:l}})})()`);
      ok(aviso.length && aviso.every(a => a.topo >= 0 && a.fim <= a.livre), 'erro de envio aparece acima do teclado', aviso);
      await c.shot(`${PRE}-${w}-${modo}-erro`);
      await recolher();
      ok((await js(`document.querySelector('#hm-input').value`)) === 'Mensagem de teste', 'o texto volta para o campo quando o envio falha');
      await js(`__t.falhar=false`);
      await tocar('#hm-input'); await teclado(modo, w, TECLADO[w]);
      await tocar('#hm-send-btn'); await recolher(); await sleep(900);
      const env = await medir('#hm-input');
      ok(inteiro(env) && env.linhas === 1 && env.fim <= 2, 'depois de enviar, a caixa volta a uma linha acima do teclado', env);
      ok(await js(`(()=>{const m=[...document.querySelectorAll('#hm-msgs .hm-msg.me')].at(-1),r=m.getBoundingClientRect();return m.textContent.includes('Mensagem de teste')&&r.bottom<=${LIVRE}&&r.bottom>48})()`), 'a mensagem enviada fica à vista');
      await teclado(modo, w, 0); await js(`document.activeElement.blur()`); await sleep(500);
      // campo da entrada da Rami e do Hoje
      await js(`location.hash='hoje'`); await sleep(500); await js(`location.hash='hermes'`); await sleep(700);
      await tocar('#hm-input'); await teclado(modo, w, TECLADO[w]);
      ok(inteiro(await medir('#hm-input')), 'entrada da Rami: campo acima do teclado', await medir('#hm-input'));
      await teclado(modo, w, 0); await js(`document.activeElement.blur()`); await sleep(500);
      await js(`location.hash='hoje'`); await sleep(700);
      await js(`document.querySelector('.hj-rodape').scrollIntoView({block:'end'})`); await sleep(200);
      await tocar('#hj-input'); await teclado(modo, w, TECLADO[w]);
      if (modo !== 'visual') { // no aparelho o próprio Chrome rola até o campo quando só a área visível encolhe
        const h = await medir('#hj-input');
        ok(inteiro(h), 'Hoje: campo da Rami acima do teclado', h);
        await c.shot(`${PRE}-${w}-${modo}-hoje-teclado`);
      }
      await teclado(modo, w, 0); await js(`document.activeElement.blur()`); await sleep(500);
      ok(await abaVisivel('agenda'), 'Hoje: barra de volta ao fechar');
      await c.size(w, ALTURA[w], true, 2);
    }
  }

  for (const w of larguras.filter(x => x >= 761)) {
    console.log(`\n== ${w} px (computador) ==`);
    ALTURA[w] = 768;
    await abrir('vk', w);
    ok(!await js(`!!document.querySelector('#estela-nav')?.getClientRects().length`), 'sem barra de abas no computador');
    const ic = await js(`[...document.querySelectorAll('#k-icons .dico')].map(e=>e.dataset.r).join()`);
    ok(ic === 'hoje,hermes,agenda,tarefas,notas,financas,habitos,estudos,zzz', 'ícones do computador na mesma ordem', ic);
    await js(`location.hash='hermes'`); await sleep(900);
    ok(!await js(`/equipe livre|constela/i.test(document.body.textContent)`), 'sem equipe no computador');
    await c.click(`[data-act=hmopen][data-id="${LONGA}"]`); await sleep(900);
    const d = await medir('#hm-input');
    ok(d.caixa[1] <= 768 && d.fim <= 2, 'conversa inteira na tela', d);
    await c.shot(`${PRE}-${w}-conversa`);
    await c.click('#hm-plano-chip'); await sleep(500);
    ok(await js(`!!document.querySelector('.hm-planos .hm-plano')&&!!document.querySelector('#hm-cfg')`), 'planos e ajustes abrem no computador');
    await c.shot(`${PRE}-${w}-planos`);
  }
  const erros = c.logs.filter(l => !/404/.test(l));
  ok(!erros.length, 'console sem erros', erros.slice(0, 5));
} finally {
  await send('Emulation.clearDeviceMetricsOverride').catch(() => {});
  c.close();
}
console.log(`\n${total - falhas}/${total} passaram, ${falhas} falha(s)`);
process.exit(falhas ? 1 : 0);
