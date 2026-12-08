// Gera public/index.html a partir de src/app.html (o app do Claude), trocando só o que falava com o Claude.
// Cada troca precisa acontecer exatamente uma vez; se o app mudar e uma troca não achar o trecho, o build para.
import { readFileSync, writeFileSync } from 'node:fs';
const root = new URL('..', import.meta.url);
let s = readFileSync(new URL('src/app.html', root), 'utf8');
const rep = (a, b) => {
  const n = s.split(a).length - 1;
  if (n !== 1) { console.error(`Troca falhou (${n} ocorrências): ${a.slice(0, 80)}`); process.exit(1); }
  s = s.replace(a, () => b);
};

// cabeçalho: app instalável
rep('<meta name="theme-color" content="#070b1d">', `<meta name="theme-color" content="#070b1d">
<meta name="description" content="Agenda, tarefas, notas, finanças e hábitos num lugar só.">
<link rel="manifest" href="/manifest.webmanifest">
<link rel="icon" href="/icons/icon-192.png" type="image/png">
<link rel="apple-touch-icon" href="/icons/apple-touch-icon.png">
<meta name="mobile-web-app-capable" content="yes">
<meta name="apple-mobile-web-app-capable" content="yes">
<meta name="apple-mobile-web-app-title" content="Minha Vida">
<meta name="apple-mobile-web-app-status-bar-style" content="black-translucent">`);

// a ponte com o servidor entra antes do app
rep('<div id="layer"></div>\n<script>', '<div id="layer"></div>\n<script src="/api.js"></script>\n<script>');

// Google Agenda: conectar pelo login do próprio app
rep(`needs_reauth:'Reconecte o Google Calendar em claude.ai → Configurações → Conectores.'`, `needs_reauth:'Conecte sua agenda do Google para ver e criar eventos aqui.'`);
rep(`G.st=c==='approval_required'||c==='not_in_manifest'?'ask':'deny'`, `G.st=c==='approval_required'||c==='not_in_manifest'||c==='needs_reauth'?'ask':'deny'`);
rep(`if(GDENY[c])return GDENY[c];`, `if(c==='offline')return 'Sem internet agora. Tente de novo quando voltar.';if(GDENY[c])return GDENY[c];`);
rep(`if(a==='gask')return gAsk();`, `if(a==='gask'){MV.login();return}
 if(a==='logout')return MV.logout();
 if(a==='logoutall'){const b=e.target.closest('[data-act]');if(b.dataset.armed){MV.logout(true);return}b.dataset.armed='1';const t=b.textContent;b.textContent='Toque de novo para sair de todos';b.classList.add('danger');setTimeout(()=>{if(b.isConnected){delete b.dataset.armed;b.textContent=t;b.classList.remove('danger')}},4000);return}
 if(a==='install')return MV.install().then(r=>{if(r==='ios')toast('No iPhone: toque em Compartilhar e depois em “Adicionar à Tela de Início”.')});`);

// Banco: agora pelo seu servidor, no PC e no celular
rep(`via servidor local "pluggy" no app do Claude do PC`, `pelo seu servidor (somente leitura)`);
rep(`const PDENY={server_not_connected:'A sincronização roda no app do Claude do seu PC, com o servidor da Pluggy instalado. Aqui você vê o que já foi sincronizado.'`,
    `const PDENY={not_configured:'O banco ainda não foi configurado no servidor.',offline:'Sem internet agora. Tente de novo quando voltar.',server_not_connected:'O banco ainda não foi configurado no servidor.'`);
rep(`const btn=mcp?\`<button class="btn sm" data-act="psync"`, `const btn=mcp&&(MV.me()||{}).bank?\`<button class="btn sm" data-act="psync"`);
rep(`if(mcp)base.push({t:'Sincronizar banco'`, `if(mcp&&(MV.me()||{}).bank)base.push({t:'Sincronizar banco'`);

// salvar: mensagens de quem está sem internet
rep(`setSync('',e&&e.code==='quota_exceeded'?'Espaço cheio: apague itens antigos':'Não salvou na conta; salvo neste navegador')`,
    `setSync('',e&&e.code==='offline'?'Sem internet: envio quando voltar':e&&e.code==='too_large'?'Dados grandes demais para salvar':'Não salvou na conta; salvo neste aparelho')`);

// ajustes: conta, instalar e sair
rep(`<div class="prow"><span>Google Agenda</span><span>\${G.st==='ok'?'conectado':G.st==='off'?'indisponível aqui':G.st==='ask'?'aguardando permissão':'com aviso'}</span></div>`,
    `<div class="prow"><span>Google Agenda</span><span>\${G.st==='ok'?'conectado':G.st==='off'?'indisponível':G.st==='ask'?'<button type="button" class="btn sm" data-act="gask">Conectar</button>':'com aviso'}</span></div>`);
rep(`<div class="prow"><span>Banco (Pluggy)</span><span>\${B.at?'sincronizado '+relTime(B.at):'ainda não sincronizado'}</span></div>`,
    `<div class="prow"><span>Banco (Pluggy)</span><span>\${B.at?'sincronizado '+relTime(B.at):'ainda não sincronizado'}</span></div>
 <div class="prow"><span>Conta</span><span>\${esc((MV.me()||{}).email||'')}</span></div>
 <div class="btns">\${MV.canInstall()?'<button type="button" class="btn" data-act="install">Instalar app</button>':''}<button type="button" class="btn" data-act="logout">Sair da conta</button><button type="button" class="btn" data-act="logoutall" title="Encerra a sessão no computador, no celular e em qualquer outro aparelho">Sair de todos os aparelhos</button></div>`);
rep(`<button class="nv" type="button" data-act="backup">\${ic('bk')}<span class="lb">Backup dos dados</span></button></div>`,
    `<button class="nv" type="button" data-act="backup">\${ic('bk')}<span class="lb">Backup dos dados</span></button>\${MV.canInstall()?\`<button class="nv" type="button" data-act="install">\${ic('plus')}<span class="lb">Instalar no celular</span></button>\`:''}</div>`);

// início: sincroniza o banco sozinho (a cada 3 h) e recarrega ao voltar para o app
rep(`Promise.all([connect(),connectGoogle()]).then(()=>{let ok=false;try{ok=localStorage.getItem(POK)==='1'}catch(e){}if(mcp&&ok&&Date.now()-(B.at||0)>3*36e5)pSync(false)});`,
    `const autoBank=()=>{const me=MV.me();if(mcp&&me&&me.bank&&Date.now()-(B.at||0)>3*36e5)pSync(false)};
Promise.all([connect(),connectGoogle()]).then(autoBank);
addEventListener('mv:synced',()=>{if(backend)setSync('ok','Salvo na sua conta')});
let lastLoad=Date.now();
document.addEventListener('visibilitychange',()=>{
 if(document.visibilityState!=='visible'||!backend||MV.busy()||Date.now()-lastLoad<30000||$('#layer').firstElementChild||document.activeElement&&/^(INPUT|TEXTAREA)$/.test(document.activeElement.tagName))return;
 lastLoad=Date.now();connect().then(autoBank);
});`);

// primeira sincroniza\u00E7\u00E3o do banco busca 90 dias de hist\u00F3rico
rep(`addDays(B.last,-10):addDays(today(),-60);`, `addDays(B.last,-10):addDays(today(),-90);`);

if (s.includes('\uFFFD')) { console.error('Caractere inválido (U+FFFD) no resultado'); process.exit(1); }
writeFileSync(new URL('public/index.html', root), s);
console.log('public/index.html gerado,', s.length, 'bytes');
