// Teste ponta a ponta dos arquivos no chat do Hermes (servidor local 127.0.0.1:8787 com DEV_LOGIN=1 e HERMES_URL
// apontando para o Hermes de verdade; Edge sem janela na 9333). Capturas em tools/dev/shots/arq-*.jpg.
// O dono anexa uma imagem e um .md pelo campo de arquivo; o "Hermes" manda arquivos pela rota do agente e responde
// com os marcadores; confere cartões, visualizador (markdown, imagem, csv), lista de arquivos e CSP.
import { connect } from './cdp.mjs';
import { readFileSync, writeFileSync, mkdirSync } from 'node:fs';
import { fileURLToPath } from 'node:url';

const BASE = 'http://127.0.0.1:8787';
const TOKEN = (readFileSync(new URL('../../.dev.vars', import.meta.url), 'utf8').match(/^AGENT_TOKEN=(.+)$/m) || [])[1]?.trim();
let fails = 0;
const ok = (cond, msg) => { console.log((cond ? 'OK   ' : 'FALHA') + ' ' + msg); if (!cond) fails++; };
const esperar = async (c, expr, ms = 60000) => { const t0 = Date.now(); while (Date.now() - t0 < ms) { if (await c.js(expr).catch(() => false)) return true; await c.sleep(400); } return false; };

// arquivos de teste
const dir = new URL('./shots/arq-entrada/', import.meta.url);
mkdirSync(dir, { recursive: true });
const PNG = Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAEAAAABACAIAAAAlC+aJAAAAS0lEQVR4nO3OMQ0AIBDAQH7/JggEJkyQ4TLNQ1/PmfeBu4FVB2wD2gG0A2gH0A6gHUA7gHYA7QDaAbQDaAfQDqAdQDuAdgDtAPoB+QEyjQP7u8NYuQAAAABJRU5ErkJggg==', 'base64');
writeFileSync(new URL('foto.png', dir), PNG);
writeFileSync(new URL('lista.md', dir), '# Lista\n\n- [x] pão\n- [ ] leite\n');
const caminho = n => fileURLToPath(new URL(n, dir)).replace(/\\/g, '/');

const c = await connect(9333);
try {
  await c.send('Page.addScriptToEvaluateOnNewDocument', { source: `window.__csp=[];document.addEventListener('securitypolicyviolation',e=>window.__csp.push(e.violatedDirective+' '+e.blockedURI))` });
  await c.send('DOM.enable');
  await c.size(1280, 900, false, 1);
  await c.go(`${BASE}/auth/dev`);
  await c.sleep(1500);
  await c.go(`${BASE}/?a=1#hermes`);
  await esperar(c, `!!document.querySelector('[data-act="hmnew"]')`, 15000);
  await c.click('[data-act="hmnew"]');
  ok(await esperar(c, `!!document.querySelector('#hm-input') && !!document.querySelector('#hm-file-in')`, 15000), 'Conversa aberta com campo de anexo');
  const conv = await c.js(`(location.hash.match(/api_[A-Za-z0-9_-]+/)||[])[0] || (document.querySelector('[data-act="hmfiles"]')||{}).dataset?.id || ''`);

  // 1. anexar pelo campo de arquivo
  const { root } = await c.send('DOM.getDocument', { depth: -1, pierce: true });
  const { nodeId } = await c.send('DOM.querySelector', { nodeId: root.nodeId, selector: '#hm-file-in' });
  await c.send('DOM.setFileInputFiles', { nodeId, files: [caminho('foto.png'), caminho('lista.md')] });
  ok(await esperar(c, `document.querySelectorAll('.hm-att').length === 2`, 10000), 'Dois chips de anexo aparecem');
  ok(await esperar(c, `!document.querySelector('.hm-att.up') && !document.querySelector('#hm-send-btn').disabled`, 20000), 'Anexos sobem e Enviar fica liberado');
  ok(await c.js(`!!document.querySelector('.hm-att img.hm-att-th')`), 'Chip da imagem tem miniatura');
  await c.shot('arq-1-chips');

  // descobre a conversa pelo servidor
  const convs = await c.js(`fetch('/api/hermes/conversas').then(r=>r.json())`);
  const convId = conv || convs.conversas[0].id;
  // "Hermes" manda arquivos pela rota do agente (como o minha_vida.py faz)
  const up = async (nome, tipo, corpo) => (await fetch(`${BASE}/api/agente/arquivos?conversa=${convId}&nome=${encodeURIComponent(nome)}`, { method: 'POST', headers: { authorization: 'Bearer ' + TOKEN, 'content-type': tipo }, body: corpo })).json();
  const md = await up('Relatório da semana.md', 'text/markdown', '# Relatório\n\nTexto com **negrito** e `código`.\n\n| Dia | Gasto |\n|:--|--:|\n| Seg | R$ 10,00 |\n| Ter | R$ 25,50 |\n\n```python\nprint("oi")\n```\n\n- [x] feito\n- [ ] pendente\n');
  const img = await up('grafico.png', 'image/png', PNG);
  const csv = await up('gastos.csv', 'text/csv', 'dia;valor;obs\n2026-12-01;10,00;"pão; leite"\n2026-12-02;25,50;mercado\n');
  ok(md.id && img.id && csv.id, 'Hermes (rota do agente) mandou 3 arquivos');

  // 2. envia a mensagem com anexos; o Hermes real responde com os marcadores
  await c.js(`(()=>{const i=document.querySelector('#hm-input');i.focus();return 1})()`);
  await c.type(`Não use ferramentas nem baixe nada. Responda exatamente, sem mudar nada, com estas 4 linhas:\nSegue o relatório:\n[[arquivo:${md.id}]]\n[[arquivo:${img.id}]]\n[[arquivo:${csv.id}]]`);
  await c.click('[data-act="hmsend"]');
  ok(await esperar(c, `document.querySelectorAll('.hm-att').length === 0`, 10000), 'Chips somem depois de enviar');
  ok(await esperar(c, `document.querySelectorAll('#hm-msgs .hm-fcard, #hm-msgs img[src*="/api/hermes/arquivos/"]').length >= 2`, 15000), 'Bolha do dono mostra os anexos');
  ok(await esperar(c, `/Relatório da semana\\.md/.test(document.querySelector('#hm-msgs').innerText) && /gastos\\.csv/.test(document.querySelector('#hm-msgs').innerText)`, 120000), 'Resposta do Hermes vira cartões (md, csv)');
  ok(await esperar(c, `[...document.querySelectorAll('#hm-msgs img')].some(i => i.src.includes('${img.id}') && i.complete && i.naturalWidth > 0)`, 20000), 'Imagem do Hermes aparece em miniatura');
  ok(!(await c.js(`/\\[\\[arquivo:/.test(document.querySelector('#hm-msgs').innerText)`)), 'Nenhum marcador cru na tela');
  await c.sleep(1500);
  await c.shot('arq-2-conversa');

  // 3. visualizador: markdown
  await c.click(`[data-act="hmview"][data-id="${md.id}"]`);
  ok(await esperar(c, `!!document.querySelector('#hm-viewer-pane table, .hm-vbody table')`, 10000), 'Visualizador mostra o .md com tabela');
  ok(await c.js(`!!document.querySelector('.hm-vbody strong') && !!document.querySelector('.hm-vbody pre')`), 'Markdown com negrito e bloco de código');
  await c.shot('arq-3-md-desktop');
  await c.key('Escape');
  ok(await esperar(c, `!document.querySelector('.hm-vbody')`, 5000), 'Esc fecha o visualizador');

  // 4. csv
  await c.click(`[data-act="hmview"][data-id="${csv.id}"]`);
  ok(await esperar(c, `[...document.querySelectorAll('.hm-vbody td')].some(td => td.innerText.trim() === 'pão; leite')`, 10000), 'CSV vira tabela respeitando aspas');
  await c.key('Escape');

  // 5. celular: imagem em tela cheia e voltar
  await c.size(390, 844, true, 2);
  await c.sleep(800);
  await c.click(`[data-act="hmview"][data-id="${img.id}"]`);
  ok(await esperar(c, `!!document.querySelector('.hm-vbody img') && document.querySelector('.hm-vbody img').naturalWidth > 0`, 10000), 'Imagem abre no visualizador (celular)');
  await c.shot('arq-4-img-mobile');
  await c.js(`history.back()`);
  ok(await esperar(c, `!document.querySelector('.hm-vbody')`, 5000), 'Voltar do navegador fecha o visualizador');
  ok(await c.js(`/#hermes/.test(location.hash) || location.hash === ''`), 'Continua na aba Hermes depois de voltar');

  await c.click(`[data-act="hmview"][data-id="${md.id}"]`);
  await esperar(c, `!!document.querySelector('.hm-vbody table')`, 10000);
  await c.shot('arq-5-md-mobile');
  await c.key('Escape');

  // 6. lista de arquivos da conversa
  await c.click('[data-act="hmfiles"]');
  ok(await esperar(c, `(document.querySelector('#hm-files-list')||{}).innerText?.includes('gastos.csv') && document.querySelector('#hm-files-list').innerText.includes('foto.png')`, 10000), 'Lista "Arquivos" mostra os do Hermes e os do dono');
  await c.shot('arq-6-lista-mobile');
  await c.key('Escape');

  // 7. recarregar: cartões continuam
  await c.go(`${BASE}/?b=1#hermes`);
  await esperar(c, `!!document.querySelector('#hm-msgs')`, 10000);
  ok(await esperar(c, `/Relatório da semana\\.md/.test((document.querySelector('#hm-msgs')||{}).innerText||'')`, 15000), 'Depois de recarregar, os cartões continuam');

  const csp = await c.js('window.__csp');
  ok(!csp.length, 'Sem violações de CSP ' + JSON.stringify(csp));
  const exc = c.logs.filter(l => l.startsWith('EXC'));
  ok(!exc.length, 'Sem exceções JS ' + JSON.stringify(exc.slice(0, 3)));
  if (c.logs.length) console.log('logs:', c.logs.slice(0, 8));
  console.log('conversa:', convId);
} catch (e) { fails++; console.log('ERRO', e.message); console.log('logs:', c.logs.slice(0, 8)); }
c.close();
console.log(fails ? `\n${fails} falha(s)` : '\ntudo certo');
process.exit(fails ? 1 : 0);
