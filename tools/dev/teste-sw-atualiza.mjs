// Atualização do SW: com o app aberto há pouco, publicar um sw.js novo deve recarregar a página sozinho.
// Usa o dist estático em 8799 (o teste reescreve dist/sw.js e depois restaura).
import { strict as assert } from 'node:assert';
import fs from 'node:fs';
import { connect } from './cdp.mjs';
const c = await connect();
const { js, sleep } = c;
const p = new URL('../../dist/sw.js', import.meta.url);
const orig = fs.readFileSync(p, 'utf8');
try {
  await c.send('Network.enable');
  await c.send('Network.setBypassServiceWorker', { bypass: false });
  await c.go('http://127.0.0.1:8799/?teste=ux#hoje'); await sleep(2500);
  await js('navigator.serviceWorker.ready.then(()=>1)'); await sleep(800);
  await c.send('Page.reload', {}); await sleep(2500); // recarga de verdade (navegar só no # não troca o documento)
  assert(await js('!!navigator.serviceWorker.controller'), 'sem SW controlando');
  await js('window.__marca = 1');
  fs.writeFileSync(p, orig.replace(/const V = '([^']+)'/, "const V = '$1-teste'"));
  await js(`document.dispatchEvent(new Event('visibilitychange'))`); // visível: pede update()
  let recarregou = false;
  for (let i = 0; i < 20 && !recarregou; i++) { await sleep(500); recarregou = await js('typeof window.__marca === "undefined"').catch(() => false); }
  assert(recarregou, 'não recarregou com o SW novo');
  console.log('OK: SW novo recarrega o app aberto');
} finally { fs.writeFileSync(p, orig); c.close(); }
