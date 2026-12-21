// KŌBŌ 98 · fotos do app (dist estático, sem Worker e sem login, dados de exemplo do ?teste=ux).
// Uso: npm run build
//      python -m http.server <PORTA> --bind 127.0.0.1 --directory dist   (em segundo plano)
//      Edge headless com --remote-debugging-port=<CDP> (perfil descartável)
//      K98_PORTA=8799 K98_CDP=9333 node tools/dev/k98/fotos.mjs <prefixo> <larguras> [rotas] [--movimento]
// Exemplo: node tools/dev/k98/fotos.mjs agenda 390,1440 agenda
// As fotos vão para tools/dev/shots/<prefixo>-<largura>-<rota>.jpg (pasta ignorada pelo git).
// No fim imprime medidas: rolagem lateral, textos cortados, fonte pequena e erros do console.
// Rotas aceitas: hoje agenda tarefas notas financas habitos estudos zzz hermes, e as extras:
//   hermes-conversa (abre a conversa de exemplo), estudos-sessao (abre uma sessão), notas-aberta (abre a 1ª nota),
//   gaveta (MENU/Mais), novo (menu Novo), busca (Ctrl K), form-<rota> (o + da rota).
import { connect } from '../cdp.mjs';

const pre = process.argv[2] || 'k98';
const larguras = (process.argv[3] || '390,1440').split(',').map(Number);
const ROTAS = (process.argv[4] && !process.argv[4].startsWith('--') ? process.argv[4] : 'hoje,hermes,agenda,tarefas,notas,financas,habitos,estudos,zzz').split(',');
const movimento = process.argv.includes('--movimento');
const PORTA = +(process.env.K98_PORTA || 8799), CDP = +(process.env.K98_CDP || 9333);
const ORIGEM = `http://127.0.0.1:${PORTA}`;
const c = await connect(CDP);
const { js, send, sleep } = c;

const agora = Date.now();
const CONV = 'api_1797000000_demo01';
const MSGS = [
  { id: 1, papel: 'dono', texto: 'O que cabe antes do dentista?', ferramentas: [], em: agora - 120000 },
  { id: 2, papel: 'hermes', texto: '', ferramentas: ['terminal'], em: agora - 112000, pensamento: 'O dono quer saber o que dá para fazer antes das 16h. Vou olhar a agenda de hoje e as tarefas abertas.' },
  { id: 4, papel: 'hermes', texto: 'Você tem cerca de **três horas livres** até o dentista. Cabem bem:\n\n- **13:30 · Renovar a CNH** (está atrasada, leva uns 40 min)\n- **14:30 · Enviar relatório mensal**\n\nQuer que eu bloqueie esses horários na agenda?', ferramentas: [], em: agora - 98000, custo: 0.0673 },
];
const mock = {
  '/api/me': { email: 'demo@example.invalid', name: 'Teste' },
  '/api/hermes/status': { configurado: true, online: true, latencia: 40, uso: null },
  '/api/hermes/preferencias': {},
  '/api/hermes/conversas': { conversas: [{ id: CONV, titulo: 'Antes das 16h', criada: agora - 200000, atualizada: agora - 98000, trabalhando: false, fila: 0 }, { id: 'api_1797000000_demo02', titulo: 'Lista do mercado', criada: agora - 900000, atualizada: agora - 800000, trabalhando: false, fila: 0 }] },
  [`/api/hermes/conversas/${CONV}/mensagens`]: { conversa: { id: CONV, titulo: 'Antes das 16h' }, mensagens: MSGS, arquivos: [], custoTotal: 0.0673 },
  [`/api/hermes/conversas/${CONV}/execucoes`]: { execucoes: [] },
  [`/api/hermes/conversas/${CONV}/arquivos`]: { arquivos: [] },
};

const clicar = sel => js(`(()=>{const b=[...document.querySelectorAll(${JSON.stringify(sel)})].find(e=>e.offsetParent||e.getClientRects().length);if(!b)return false;b.click();return true})()`);
const fechar = async () => { await js(`document.dispatchEvent(new KeyboardEvent('keydown',{key:'Escape',bubbles:true}))`); await sleep(300); await js(`history.state&&history.state.mvLayer&&history.back()`); await sleep(400); };

try {
  await send('Network.enable');
  await send('Network.setBypassServiceWorker', { bypass: true });
  await send('Network.setCacheDisabled', { cacheDisabled: true });
  await send('Emulation.setEmulatedMedia', { features: [{ name: 'prefers-reduced-motion', value: movimento ? 'no-preference' : 'reduce' }] });
  await send('Page.addScriptToEvaluateOnNewDocument', { source: `
    if (location.origin === '${ORIGEM}') {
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
    const h = w >= 1000 ? 900 : (w === 360 ? 640 : 844);
    await c.size(w, h, w < 1000, w < 1000 ? 2 : 1);
    await c.go(`${ORIGEM}/?teste=ux#hoje`);
    await send('Page.reload', { ignoreCache: true });
    await sleep(1800);
    for (const r of ROTAS) {
      const [base, extra] = r.includes('-') ? r.split(/-(.+)/) : [r, ''];
      const rota = base === 'gaveta' || base === 'novo' || base === 'busca' || base === 'ajustes' ? 'hoje' : base === 'form' ? extra : base;
      await js(`location.hash='${rota}'`); await sleep(movimento ? 1600 : 700);
      let ok = true;
      if (r === 'hermes-conversa') { ok = await js(`(()=>{const b=document.querySelector('[data-act="hmopen"][data-id="${CONV}"]')||document.querySelector('[data-act="hmopen"]');if(!b)return false;b.click();return true})()`); await sleep(1500); }
      else if (r === 'estudos-sessao') { ok = await clicar('[data-act="sstudy"],[data-act="study"],[data-act="studyall"],[data-act="sstart"]'); await sleep(900); }
      else if (r === 'notas-aberta') { ok = await clicar('[data-act="nopen"],[data-act="note"],.nrow,[data-act="opennote"]'); await sleep(700); }
      else if (base === 'gaveta') { ok = await clicar(w < 761 ? '#estela-nav [data-act="more"]' : '.task [data-act="menu"]'); await sleep(600); }
      else if (base === 'novo') { ok = await clicar(w < 761 ? '#tb-add' : '.task [data-act="newmenu"]'); await sleep(600); }
      else if (base === 'busca') { ok = await clicar(w < 761 ? '.mbar [data-act="cmdk"]' : '.task [data-act="cmdk"]'); await sleep(600); }
      else if (base === 'form') {
        const mod = { tarefas: 'tasks', agenda: 'events', financas: 'tx', habitos: 'habits', estudos: 'cards' }[extra] || 'tasks';
        await js(`window.scrollTo(0,0)`); ok = await clicar(w < 761 ? '#tb-add' : '.task [data-act="newmenu"]'); await sleep(600);
        if (!(await js(`!!document.querySelector('#layer form')`))) { await fechar(); await clicar(w < 761 ? '#tb-add' : '.task [data-act="newmenu"]'); await sleep(400); }
        if (!(await js(`!!document.querySelector('#layer form')`))) { ok = await clicar(`#layer [data-act="new"][data-mod="${mod}"]`); await sleep(700); }
        ok = await js(`!!document.querySelector('#layer form')`);
      }
      else if (base === 'ajustes') { ok = await clicar(w < 761 ? '#estela-nav [data-act="more"]' : '.task [data-act="menu"]'); await sleep(500); ok = await clicar('#layer [data-act="prefs"]'); await sleep(700); }
      await c.shot(`${pre}-${w}-${r}`);
      medidas.push({ onde: `${w} ${r}`, abriu: ok, ...(await medir()) });
      if (['gaveta', 'novo', 'busca', 'form', 'ajustes'].includes(base) || r === 'estudos-sessao' || r === 'notas-aberta') await fechar();
    }
  }
  for (const m of medidas) console.log(JSON.stringify(m));
  const erros = c.logs.filter(l => /error|Error|TypeError|ReferenceError/.test(JSON.stringify(l))).slice(0, 10);
  console.log('erros do console', JSON.stringify(erros));
} finally { c.close(); }

async function medir() {
  return await js(`(()=>{
    const W = innerWidth, out = { rolagemLateral: document.documentElement.scrollWidth > W + 1 || document.querySelector('#main')?.scrollWidth > document.querySelector('#main')?.clientWidth + 1, cortados: [], pequenos: 0 };
    const vis = e => { const r = e.getBoundingClientRect(); const s = getComputedStyle(e); return r.width > 0 && r.height > 0 && s.visibility !== 'hidden' && s.display !== 'none' && r.bottom > 0 && r.top < innerHeight; };
    for (const e of document.querySelectorAll('body *')) {
      if (!vis(e) || e.closest('[inert],[aria-hidden="true"],.asc')) continue;
      const s = getComputedStyle(e);
      const temTexto = [...e.childNodes].some(n => n.nodeType === 3 && n.textContent.trim());
      if (temTexto && parseFloat(s.fontSize) < 11.5) out.pequenos++;
      if (temTexto && e.scrollWidth > e.clientWidth + 1 && s.overflow !== 'visible' && s.textOverflow !== 'ellipsis' && out.cortados.length < 6) out.cortados.push((typeof e.className === 'string' ? e.className : e.tagName) + ': ' + e.textContent.trim().slice(0, 40));
    }
    return out;
  })()`);
}
