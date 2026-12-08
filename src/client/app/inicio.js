// Minha Vida · inicio. Gerado a partir do app de arquivo único; veja docs/ARQUITETURA.md.
import { MV, MVStore } from '../api.js';
import { $, CORE } from './base.js';
import { __set_S, backend, fixNG, fixS } from './identidade.js';
import { connectGoogle } from './google.js';
import { B, pSync } from './banco.js';
import { samples } from './exemplo.js';
import { __set_booted, connect, local, setSync } from './armazenamento.js';
import { render } from './zzz.js';

/* ---------- start ---------- */
// Os dados deste aparelho ficam no IndexedDB (via MVStore da ponte); a leitura termina antes do primeiro desenho.
/* (vai para __init_inicio) */


// o que este arquivo executa ao abrir o app, na ordem original (chamado pelo main.js)
export function __init_inicio() {
 (window.MVStore?MVStore.ready:Promise.resolve()).then(()=>{
 const saved=local.load();
 if(saved&&CORE.every(m=>Array.isArray(saved[m])))__set_S(saved);else __set_S(samples());
 __set_booted(true);
 fixS();fixNG();
 render();
 const autoBank=()=>{const me=MV.me();if(me&&me.bank&&Date.now()-(B.at||0)>3*36e5)pSync(false)};
 Promise.all([connect(),connectGoogle()]).then(autoBank);
 addEventListener('mv:synced',()=>{if(backend)setSync('ok','Salvo na sua conta')});
 let lastLoad=Date.now();
 document.addEventListener('visibilitychange',()=>{
  if(document.visibilityState!=='visible'||!backend||MV.busy()||Date.now()-lastLoad<30000||$('#layer').firstElementChild||document.activeElement&&/^(INPUT|TEXTAREA)$/.test(document.activeElement.tagName))return;
  lastLoad=Date.now();connect().then(autoBank);
 });
 });
}
