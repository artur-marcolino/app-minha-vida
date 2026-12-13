// Capturas e medidas do redesenho "limpo" (dist estático, sem Worker e sem login).
// Uso: npm run build; python -m http.server 8799 --bind 127.0.0.1 --directory dist; Edge headless em 9333;
//      node tools/dev/shots-limpo.mjs [prefixo] [larguras, ex. 390,360,1366]
// Simula a API (/api/me e /api/hermes/*) com uma conversa que tem pensamento, etapas e custo.
import { connect } from './cdp.mjs';

const pre = process.argv[2] || 'limpo';
const larguras = (process.argv[3] || '390').split(',').map(Number);
const ROTAS = ['hoje', 'agenda', 'tarefas', 'notas', 'financas', 'habitos', 'estudos', 'zzz', 'hermes'];
const c = await connect(9333);
const { js, send, sleep } = c;

const agora = Date.now();
const CONV = 'api_1797000000_demo01';
const MSGS = [
  { id: 1, papel: 'dono', texto: 'O que cabe antes do dentista?', ferramentas: [], em: agora - 120000 },
  { id: 2, papel: 'hermes', texto: '', ferramentas: ['terminal'], em: agora - 112000, pensamento: 'O dono quer saber o que dá para fazer antes das 16h. Vou olhar a agenda de hoje e as tarefas abertas.\nPrimeiro a agenda.' },
  { id: 3, papel: 'hermes', texto: '', ferramentas: ['terminal'], em: agora - 104000, pensamento: 'Dentista às 16:00. Há duas tarefas curtas: renovar a CNH (atrasada) e enviar o relatório.' },
  { id: 4, papel: 'hermes', texto: 'Você tem cerca de **três horas livres** até o dentista. Cabem bem:\n\n- **13:30 · Renovar a CNH** (está atrasada, leva uns 40 min)\n- **14:30 · Enviar relatório mensal**\n\nQuer que eu reserve esses horários na agenda?', ferramentas: [], em: agora - 98000, custo: { entrada: 41771, saida: 412, cacheLido: 30000, cacheGravado: 0, modelo: 'claude-opus-5-5', usd: 0.0673 } },
];
const mock = {
  '/api/me': { email: 'demo@example.invalid', name: 'Teste' },
  '/api/hermes/status': { configurado: true, online: true, latencia: 40, uso: null },
  '/api/hermes/preferencias': {},
  '/api/hermes/conversas': { conversas: [{ id: CONV, titulo: 'Antes das 16h', criada: agora - 200000, atualizada: agora - 98000, trabalhando: false, fila: 0 }, { id: 'api_1797000000_demo02', titulo: 'Lista do mercado', criada: agora - 9e6, atualizada: agora - 8e6, trabalhando: false, fila: 0 }] },
  [`/api/hermes/conversas/${CONV}/mensagens`]: { conversa: { id: CONV, titulo: 'Antes das 16h' }, mensagens: MSGS, arquivos: [], custoTotal: 0.0673 },
  [`/api/hermes/conversas/${CONV}/execucoes`]: { execucoes: [] },
  [`/api/hermes/conversas/${CONV}/arquivos`]: { arquivos: [] },
};

try {
  await send('Network.enable');
  await send('Network.setBypassServiceWorker', { bypass: true });
  await send('Network.setCacheDisabled', { cacheDisabled: true });
  await send('Emulation.setEmulatedMedia', { features: [{ name: 'prefers-reduced-motion', value: 'reduce' }] });
  await send('Page.addScriptToEvaluateOnNewDocument', { source: `
    if (location.origin === 'http://127.0.0.1:8799') {
      const MOCK = ${JSON.stringify(mock)};
      const original = window.fetch.bind(window);
      window.fetch = async (req, opts) => {
        const path = new URL(req.url || req, location.href).pathname;
        if (MOCK[path]) return Response.json(MOCK[path]);
        if (path.startsWith('/api/')) return Response.json({}, { status: 404 });
        return original(req, opts);
      };
      try { localStorage.setItem('mv.hermes.conv', ''); } catch {}
    }` });
  const medidas = [];
  for (const w of larguras) {
    const h = w >= 1000 ? 860 : (w === 360 ? 640 : 844);
    await c.size(w, h, w < 1000, w < 1000 ? 2 : 1);
    await c.go('http://127.0.0.1:8799/?teste=ux#hoje');
    await send('Page.reload', { ignoreCache: true });
    await sleep(1600);
    for (const r of ROTAS) {
      await js(`location.hash='${r}'`); await sleep(700);
      await c.shot(`${pre}-${w}-${r}`);
      medidas.push(await medir(`${w} ${r}`));
    }
    // conversa aberta + pensamento aberto + folha de custo + gaveta
    await js(`location.hash='hermes'`); await sleep(500);
    const abriu = await js(`(()=>{const b=document.querySelector('[data-act="hmopen"][data-id="${CONV}"]')||document.querySelector('[data-act="hmopen"]');if(!b)return false;b.click();return true})()`);
    await sleep(1500);
    if (abriu) {
      await c.shot(`${pre}-${w}-hermes-conversa`);
      medidas.push(await medir(`${w} hermes-conversa`));
      await js(`document.querySelector('.hm-pensou')?.setAttribute('open','')`); await sleep(300);
      await c.shot(`${pre}-${w}-hermes-pensou`);
      const temCusto = await js(`!!document.querySelector('[data-act="hmcusto"]')`);
      if (temCusto) { await js(`document.querySelector('[data-act="hmcusto"]').click()`); await sleep(600); await c.shot(`${pre}-${w}-hermes-custo`); await js(`history.back()`); await sleep(500); }
      medidas.push({ onde: `${w} hermes extras`, pensou: await js(`!!document.querySelector('.hm-pensou')`), custo: temCusto });
    }
    const menu = await js(`(()=>{const b=document.querySelector('[data-act="menu"]');if(!b||!b.offsetParent)return false;b.click();return true})()`);
    if (menu) { await sleep(600); await c.shot(`${pre}-${w}-gaveta`); await js(`history.back()`); await sleep(400); }
  }
  for (const m of medidas) console.log(JSON.stringify(m));
  console.log('logs', JSON.stringify(c.logs.slice(0, 8)));
} finally { c.close(); }

async function medir(onde) {
  return { onde, ...(await js(`(()=>{
    const W = innerWidth, out = { hscroll: document.documentElement.scrollWidth > W + 1, cortados: [], pequenos: 0, ouro: 0, fontes: [] };
    const vis = e => { const r = e.getBoundingClientRect(); const s = getComputedStyle(e); return r.width > 0 && r.height > 0 && s.visibility !== 'hidden' && s.display !== 'none' && r.bottom > 0 && r.top < innerHeight; };
    for (const e of document.querySelectorAll('body *')) {
      if (!vis(e) || e.closest('[inert],[aria-hidden="true"]')) continue;
      const s = getComputedStyle(e);
      const temTexto = [...e.childNodes].some(n => n.nodeType === 3 && n.textContent.trim());
      if (temTexto && parseFloat(s.fontSize) < 12.5) out.pequenos++;
      if (temTexto && e.scrollWidth > e.clientWidth + 1 && s.overflow !== 'visible' && s.textOverflow !== 'ellipsis' && out.cortados.length < 6) out.cortados.push((e.className || e.tagName) + ': ' + e.textContent.trim().slice(0, 30));
      const bg = s.backgroundColor;
      if (/rgb\\(232, 194, 122\\)/.test(bg)) out.ouro++;
    }
    out.fontes = [...new Set([...document.querySelectorAll('h1,h2,.ph h1,.hm-mtxt,body')].map(e => getComputedStyle(e).fontFamily.split(',')[0]))].slice(0, 4);
    return out;
  })()`)) };
}
