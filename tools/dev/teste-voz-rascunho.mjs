// Voz gravada fica na barra de escrita e só vai quando o dono toca em Enviar. Também confere o ícone e o selo do aviso.
// Servidor próprio (dist + API de mentira): nada chega à Rami, ao Hermes nem aos dados do dono.
// Antes: npm run build e Chrome headless com microfone falso:
//   google-chrome --headless=new --remote-debugging-port=9351 --user-data-dir=<tmp> --use-fake-device-for-media-stream --use-fake-ui-for-media-stream
// Uso: ESTELA_CDP=9351 node tools/dev/teste-voz-rascunho.mjs [larguras]
import { createServer } from 'node:http';
import { readFile } from 'node:fs/promises';
import { extname } from 'node:path';
import { connect } from './cdp.mjs';

const PORTA = Number(process.env.ESTELA_PORT || 8791), BASE = `http://localhost:${PORTA}`;
const larguras = (process.argv[2] || '360,390,1366').split(',').map(Number);
const CONV = 'api_1797000000_voz001', OUTRA = 'api_1797000000_voz002';
const TIPOS = { '.html': 'text/html', '.js': 'text/javascript', '.css': 'text/css', '.png': 'image/png', '.svg': 'image/svg+xml', '.woff2': 'font/woff2', '.webmanifest': 'application/manifest+json' };
const S = { enviados: [], apagados: [], arquivos: new Map(), falhar: false, n: 0 };
const corpo = req => new Promise(r => { const p = []; req.on('data', d => p.push(d)); req.on('end', () => r(Buffer.concat(p))); });

const srv = createServer(async (req, res) => {
  const p = new URL(req.url, BASE).pathname, m = req.method, dados = await corpo(req);
  const J = (o, s = 200) => { res.writeHead(s, { 'content-type': 'application/json' }); res.end(JSON.stringify(o)); };
  const agora = Date.now();
  if (p === '/api/me') return J({ email: 'demo@example.invalid', name: 'Teste' });
  if (p === '/api/hermes/status') return J({ configurado: true, online: true, rami: true, latencia: 30, uso: null });
  if (p === '/api/hermes/preferencias') return J({});
  if (p === '/api/hermes/conversas' && m === 'GET') return J({ conversas: [CONV, OUTRA].map((id, i) => ({ id, titulo: 'Conversa ' + (i + 1), criada: agora - 9e6, atualizada: agora - 5e6 - i, trabalhando: false, fila: 0 })) });
  const c = p.match(/^\/api\/hermes\/conversas\/([^/]+)\/(\w+)$/);
  if (c && c[2] === 'mensagens') return J({ conversa: { id: c[1], titulo: 'Conversa' }, mensagens: [{ id: 1, papel: 'dono', texto: 'Oi', ferramentas: [], em: agora - 6e5 }, { id: 2, papel: 'hermes', texto: 'Oi! Em que posso ajudar?', ferramentas: [], em: agora - 5e5 }], arquivos: [], custoTotal: 0 });
  if (c && c[2] === 'execucoes') return J({ execucoes: [] });
  if (c && c[2] === 'arquivos' && m === 'POST') {
    const id = 'arq_' + String(++S.n).padStart(20, 'a'), meta = { id, nome: decodeURIComponent(req.headers['x-nome']), tipo: req.headers['content-type'], tamanho: dados.length, origem: 'dono', criado: agora };
    S.arquivos.set(id, { meta, dados });
    return J(meta, 201);
  }
  if (c && c[2] === 'arquivos') return J({ arquivos: [] });
  if (c && c[2] === 'enviar') {
    if (S.falhar) return J({ error: { code: 'x', message: 'Falha simulada no envio.' } }, 500);
    S.enviados.push(JSON.parse(dados));
    return J({ run_id: 'run_teste00001', status: 'started' }, 202);
  }
  const a = p.match(/^\/api\/hermes\/arquivos\/(arq_\w+)/);
  if (a && m === 'DELETE') { S.apagados.push(a[1]); S.arquivos.delete(a[1]); return J({ ok: true }); }
  if (a && S.arquivos.has(a[1])) { const f = S.arquivos.get(a[1]); res.writeHead(200, { 'content-type': f.meta.tipo, 'content-length': f.dados.length }); return res.end(f.dados); }
  if (/\/eventos$/.test(p)) { res.writeHead(200, { 'content-type': 'text/event-stream' }); return res.write(': ok\n\n'); }
  if (/^\/api\/hermes\/execucoes\//.test(p)) return J({ run_id: 'run_teste00001', status: 'running', saida: null });
  if (p.startsWith('/api/') || p.startsWith('/auth/')) return J({}, 404);
  try { const arq = p === '/' ? '/index.html' : p; const b = await readFile(new URL('../../dist' + arq, import.meta.url)); res.writeHead(200, { 'content-type': TIPOS[extname(arq)] || 'application/octet-stream' }); res.end(b); }
  catch { res.writeHead(404); res.end(); }
}).listen(PORTA);

const c = await connect(Number(process.env.ESTELA_CDP || 9351));
const { js, send, sleep } = c;
let falhas = 0, total = 0;
const ok = (cond, nome, det) => { total++; if (!cond) falhas++; console.log(`${cond ? 'OK   ' : 'FALHA'} ${nome}${cond || det === undefined ? '' : ' ' + JSON.stringify(det)}`); };
async function ate(expr, ms = 6000) { for (let t = 0; t < ms; t += 100) { if (await js(expr).catch(() => false)) return true; await sleep(100); } return false; }
async function tocar(sel) {
  const p = await js(`(()=>{const e=[...document.querySelectorAll(${JSON.stringify(sel)})].find(e=>e.getClientRects().length);if(!e)return null;const r=e.getBoundingClientRect();return{x:r.x+r.width/2,y:r.y+r.height/2,w:r.width,h:r.height}})()`);
  if (!p) return null;
  await c.tapXY(p.x, p.y); await sleep(250); return p;
}
const abrir = async id => { await js(`location.hash='hoje'`); await sleep(300); await js(`location.hash='hermes'`); await ate(`!!document.querySelector('[data-act=hmopen][data-id="${id}"]')`); await sleep(500); await tocar(`[data-act=hmopen][data-id="${id}"]`); await ate(`document.querySelectorAll('#hm-msgs .hm-msg').length>1`); await sleep(300); };
const VOZ = `document.querySelector('.hm-att-voz .hm-aud')`;
const gravar = async (ms = 1600) => { const p = await tocar('#hm-send-btn.is-voice, #hm-mic-btn'); await ate(`!!document.querySelector('#hm-rec')`); await sleep(ms); return p; };

try {
  await send('Emulation.setFocusEmulationEnabled', { enabled: true });
  for (const w of larguras) {
    console.log(`\n== ${w} px ==`);
    const toque = w < 761;
    S.enviados.length = S.apagados.length = 0; S.falhar = false;
    await c.size(w, toque ? 800 : 860, true, toque ? 2 : 1);
    await c.go('about:blank');
    await send('Storage.clearDataForOrigin', { origin: BASE, storageTypes: 'all' });
    await c.go(`${BASE}/?t=${Date.now()}#hoje`);
    await abrir(CONV);

    await gravar();
    ok(await js(`document.querySelector('.hm-rec-ok').getAttribute('aria-label')==='Concluir gravação'`), 'o botão da gravação conclui, não envia');
    await c.shot(`voz-${w}-gravando`);
    await tocar('.hm-rec-ok');
    ok(await ate(`!!${VOZ}`), 'o áudio aparece na barra de escrita');
    await sleep(1200);
    ok(!S.enviados.length && await js(`document.querySelectorAll('#hm-msgs .hm-msg').length===2`), 'nada foi enviado sozinho', S.enviados);
    ok(await js(`/^0:0[1-3]$/.test(document.querySelector('.hm-att-voz .hm-aud-t').textContent)`), 'mostra a duração', await js(`document.querySelector('.hm-att-voz .hm-aud-t').textContent`));
    ok(await js(`(()=>{const b=document.querySelector('#hm-send-btn');return b.dataset.act==='hmsend'&&!b.disabled})()`), 'o botão principal vira Enviar');
    const corte = await js(`(()=>{const v=document.querySelector('.hm-att-voz').getBoundingClientRect(),x=document.querySelector('.hm-att-voz .hm-att-x').getBoundingClientRect(),p=document.querySelector('.hm-att-voz .hm-aud-btn').getBoundingClientRect();return{fora:v.right>innerWidth||v.left<0||x.right>v.right+1,larg:document.documentElement.scrollWidth>innerWidth,x:[x.width,x.height],p:[p.width,p.height]}})()`);
    ok(!corte.fora && !corte.larg && Math.min(...corte.x, ...corte.p) >= 44, 'cabe na tela com alvos de 44 px', corte);
    await c.shot(`voz-${w}-na-barra`);
    await tocar('.hm-att-voz .hm-aud-btn');
    ok(await ate(`(()=>{const a=document.querySelector('.hm-att-voz audio');return a.currentTime>0.1})()`, 3000), 'dá para ouvir antes de enviar');

    // não se perde ao trocar de conversa nem ao fechar o app, e não aparece na conversa errada
    await abrir(OUTRA);
    ok(!await js(`!!document.querySelector('.hm-att-voz')`), 'o áudio não aparece em outra conversa');
    await c.go(`${BASE}/?t=${Date.now()}#hoje`);
    await abrir(CONV);
    ok(await js(`document.querySelectorAll('.hm-att-voz').length===1`), 'depois de reabrir o app o áudio continua lá');

    // falha no envio devolve; depois envia junto com texto
    await js(`(()=>{const i=document.querySelector('#hm-input');i.value='segue o áudio';i.dispatchEvent(new Event('input',{bubbles:true}))})()`);
    S.falhar = true; await tocar('#hm-send-btn'); await sleep(700);
    ok(await js(`document.querySelectorAll('.hm-att-voz').length===1&&document.querySelector('#hm-input').value==='segue o áudio'`), 'se o envio falha, áudio e texto voltam para a barra');
    S.falhar = false; await tocar('#hm-send-btn'); await sleep(900);
    ok(S.enviados.length === 1 && S.enviados[0].texto === 'segue o áudio' && S.enviados[0].anexos?.length === 1, 'ao tocar em Enviar vai uma mensagem com texto e áudio', S.enviados);
    ok(await js(`!document.querySelector('.hm-att-voz')&&!!document.querySelector('#hm-msgs .hm-msg.me .hm-voz')&&!localStorage.getItem('mv.hermes.vozes').includes('arq_')`), 'a barra fica livre e o áudio vai para a conversa');

    // descartar e cancelar
    await abrir(OUTRA);
    await gravar(); await tocar('.hm-rec-ok'); await ate(`!!${VOZ}`);
    await tocar('.hm-att-voz .hm-att-x'); await sleep(300);
    ok(!await js(`!!document.querySelector('.hm-att-voz')`) && S.apagados.length === 1, 'descartar tira da barra e apaga o arquivo', S.apagados);
    await gravar(900); await tocar('.hm-rec-x'); await sleep(600);
    ok(!await js(`!!document.querySelector('.hm-att-voz,#hm-rec')`) && S.enviados.length === 1, 'cancelar a gravação não deixa nada');
  }

  // aviso de verdade no service worker
  await send('Browser.grantPermissions', { origin: BASE, permissions: ['notifications'] });
  const avisos = await js(`(async()=>{const r=await navigator.serviceWorker.ready;await r.showNotification('x',{tag:'sonda'});const m=await (await fetch('/manifest.webmanifest')).json();return{nome:[m.name,m.short_name],icones:await Promise.all(m.icons.map(async i=>[i.src,(await fetch(i.src)).status]))}})()`);
  ok(avisos.nome.every(n => n === 'Rami') && avisos.icones.every(([u, s]) => s === 200 && u.startsWith('/icons/rami-')), 'manifesto: nome Rami e ícones com endereço novo', avisos);
  await send('ServiceWorker.enable');
  let reg = null;
  c.logs.length = 0;
  reg = await js(`navigator.serviceWorker.ready.then(r=>r.active.state)`);
  ok(reg === 'activated', 'service worker novo ativo', reg);
  ok(!c.logs.some(l => l.startsWith('EXC')), 'sem erros de JavaScript', c.logs);
} catch (e) { falhas++; console.log('ERRO', e.message); }
c.close(); srv.closeAllConnections(); srv.close();
console.log(`\n${total - falhas} de ${total}`);
process.exit(falhas ? 1 : 0);
