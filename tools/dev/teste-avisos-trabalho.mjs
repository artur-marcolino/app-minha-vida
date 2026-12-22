// Trabalho do Hermes: a Rami conta as etapas quando perguntam, e o fim ou a falha chega ao aparelho com o app fechado.
// Notificação de verdade (o Chrome se inscreve no serviço de push do Google). Precisa de:
//   - wrangler dev na 8787, com VAPID_* no .dev.vars, e Chrome sem janela na 9333;
//   - RAMI_KEY e HERMES_URL apontando para um perfil de teste SEM ferramentas: as da Rami gravam no app de produção;
//   - ESTELA_FALHAR=<arquivo>: um proxy na frente do Hermes devolve "failed" para a execução escrita nele.
// Uso: AGENT_TOKEN=… ESTELA_FALHAR=… node tools/dev/teste-avisos-trabalho.mjs
import { writeFileSync, rmSync } from 'node:fs';
import { connect } from './cdp.mjs';

const BASE = 'http://127.0.0.1:8787';
const { AGENT_TOKEN, ESTELA_FALHAR } = process.env;
let fails = 0;
const ok = (cond, msg) => { console.log((cond ? 'OK   ' : 'FALHA') + ' ' + msg); if (!cond) fails++; return cond; };
const c = await connect(9333);
const esperar = async (f, ms = 60000, passo = 500) => { const t0 = Date.now(); while (Date.now() - t0 < ms) { const r = await f().catch(() => null); if (r) return r; await c.sleep(passo); } return null; };
const api = (m, p, b) => c.js(`fetch(${JSON.stringify('/api/hermes/' + p)},{method:'${m}',headers:{'content-type':'application/json'}${b ? `,body:JSON.stringify(${JSON.stringify(b)})` : ''}}).then(r=>r.json())`);
const minuto = () => fetch(`${BASE}/cdn-cgi/handler/scheduled?cron=${encodeURIComponent('* * * * *')}`).then(r => r.text());
const trabalho = async (conversa, titulo, objetivo) => (await (await fetch(`${BASE}/api/agente/trabalhos`, { method: 'POST', headers: { authorization: 'Bearer ' + AGENT_TOKEN, 'content-type': 'application/json' },
  body: JSON.stringify({ conversa, titulo, objetivo, pronto_quando: 'a frase final foi escrita', nivel: 'simples' }) })).json()).trabalho;
// página da mesma origem que não é o app: dá para ler os avisos sem que ele os feche
const foraDoApp = () => c.go(`${BASE}/icons/icon-192.png`);
const avisos = () => c.js(`navigator.serviceWorker.getRegistration('/').then(r=>r.getNotifications()).then(l=>l.map(n=>({titulo:n.title,corpo:n.body,tag:n.tag,conversa:n.data?.conversa})))`);
const falas = async id => (await api('GET', `conversas/${id}/mensagens`)).mensagens.filter(m => m.papel === 'hermes' && m.com === 'rami' && m.texto).map(m => m.texto);

await c.send('Browser.grantPermissions', { origin: BASE, permissions: ['notifications'] });
await c.size(390, 844, true, 2);
await c.go(`${BASE}/auth/dev`); await c.sleep(800);
await c.go(`${BASE}/?n=${Date.now()}#hermes`);
const { chave } = await api('GET', 'push');
const inscrito = await c.js(`(async()=>{const r=await navigator.serviceWorker.register('/sw.js');await navigator.serviceWorker.ready;for(const n of await r.getNotifications())n.close();
  const b=Uint8Array.from(atob(${JSON.stringify(chave)}.replace(/-/g,'+').replace(/_/g,'/')),x=>x.charCodeAt(0));
  const s=await r.pushManager.subscribe({userVisibleOnly:true,applicationServerKey:b});
  const p=await fetch('/api/hermes/push',{method:'PUT',headers:{'content-type':'application/json'},body:JSON.stringify(s)});return p.status+' '+new URL(s.endpoint).host})()`).catch(e => e.message);
ok(/^200 /.test(inscrito), 'aparelho inscrito nas notificações: ' + inscrito);

const { id } = await api('POST', 'conversas', { titulo: 'Teste de avisos' });

// 1. etapas quando perguntam
const t1 = await trabalho(id, 'Contar até três', 'Teste, sem mexer em nada. Primeiro crie com todo_list três itens: "Medir a sala", "Pintar a parede" (em andamento) e "Pendurar o quadro"; marque "Medir a sala" como concluído. '
  + 'Escreva a frase "Estou na segunda demão de tinta." e, no mesmo passo, rode no terminal `sleep 45`. Depois marque tudo como concluído e termine com a frase "Parede pintada."');
ok(!!t1, 'trabalho começou');
await esperar(async () => (await api('GET', `conversas/${t1}/mensagens`)).mensagens.some(m => (m.chamadas || []).some(x => x.nome === 'terminal')), 60000);
const { run_id } = await api('POST', `conversas/${id}/enviar`, { texto: 'Como está o trabalho? Em que etapa ele está?', para: 'rami' });
ok(/^run_rami_/.test(run_id || ''), 'a pergunta foi para a Rami');
const resposta = await esperar(async () => (await falas(id)).at(-1), 40000);
console.log('     Rami: ' + resposta);
ok(/pint|parede|demão/i.test(resposta || '') && /quadro/i.test(resposta || ''), 'ela disse a etapa atual e o que falta');

// 2. termina com o app fechado
await c.go('about:blank');
let saiu = false;
for (let i = 0; i < 14 && !saiu; i++) { await c.sleep(6000); await minuto(); await foraDoApp(); saiu = (await avisos()).some(a => a.tag === 'estela-trab-' + t1); await c.go('about:blank'); }
await foraDoApp();
let l = await avisos();
console.log('     avisos: ' + JSON.stringify(l));
ok(l.some(a => a.titulo === 'Trabalho pronto: Contar até três' && a.conversa === id), 'notificação de trabalho pronto chegou com o app fechado');
await c.go('about:blank'); await c.sleep(9000); await minuto(); await c.sleep(1500); await minuto(); await c.sleep(2500); await foraDoApp();
const noticia = await esperar(async () => { const f = await falas(id); return f.length > 1 && f.at(-1); }, 30000);
console.log('     Rami: ' + noticia);
ok(!!noticia, 'a Rami deu a notícia na conversa sem ninguém perguntar');
l = await avisos();
ok(l.filter(a => a.tag.startsWith('estela-trab-')).length === 1 && !l.some(a => a.titulo === 'Teste de avisos' && a.tag !== 'estela-conv-' + id), 'um aviso só para o trabalho: ' + JSON.stringify(l.map(a => a.titulo)));

// 3. falha com o app fechado
if (ESTELA_FALHAR) {
  const t2 = await trabalho(id, 'Baixar o vídeo', 'Teste, sem mexer em nada. Rode no terminal `sleep 20` e termine com a palavra FIM.');
  const { execucoes } = await api('GET', `conversas/${t2}/execucoes`);
  writeFileSync(ESTELA_FALHAR, execucoes[0].run_id);
  await c.go('about:blank'); await minuto(); await c.sleep(2500); await foraDoApp();
  l = await avisos();
  ok(l.some(a => a.titulo === 'Trabalho falhou: Baixar o vídeo'), 'notificação de falha chegou com o app fechado');
  const antes = (await falas(id)).length;
  const f = await esperar(async () => { const x = await falas(id); return (x.length > antes || /falh|disco/i.test(x.at(-1))) && x.at(-1); }, 30000);
  console.log('     Rami: ' + f);
  ok(/falh|disco/i.test(f || ''), 'a Rami contou a falha e o motivo');
  rmSync(ESTELA_FALHAR);
}

// 4. com a conversa na tela (cartão simulado: só a Rami de verdade cria um): vibra e mostra uma faixa
for (const [estado, espera] of [['pronto', 'Trabalho pronto: '], ['falhou', 'Trabalho falhou: ']]) {
  const titulo = 'Chat da Rami: escolher modelos e alternar com Hermes';
  const { identifier } = await c.send('Page.addScriptToEvaluateOnNewDocument', { source: `(()=>{const f0=fetch;let n=0;window.__v=[];navigator.vibrate=p=>{__v.push(p);return true};
    const t=()=>({id:'trab_simulado1',titulo:${JSON.stringify(titulo)},estado:n>1?${JSON.stringify(estado)}:'rodando',criado:Date.now()-6e4,inicio:Date.now()-6e4,fim:n>1?Date.now():null,resultado:n>1?'Fim.':''});
    window.fetch=async(u,o)=>{const p=new URL(u,location.origin).pathname;if(/\\/conversas\\/[^/]+\\/trabalhos$/.test(p)){n++;return Response.json({trabalhos:[t()]})}
      const r=await f0(u,o);if(!/\\/conversas\\/[^/]+\\/mensagens$/.test(p)||!r.ok)return r;const d=await r.json();
      d.trabalhos=[t()];d.mensagens.push({id:'r999999',papel:'hermes',com:'rami',texto:'Passei ao Hermes.',ferramentas:['mcp__app__passar_ao_hermes'],em:Date.now(),chamadas:[{id:'cx',nome:'mcp__app__passar_ao_hermes',previa:'',fim:Date.now(),trabalho:{id:'trab_simulado1',titulo:t().titulo}}]});return Response.json(d)}})()`.replaceAll('\\\\', '\\') });
  for (const w of estado === 'pronto' ? [360] : [1366]) {
    await c.size(w, w === 360 ? 780 : 860, w === 360, w === 360 ? 2 : 1);
    await c.go(`${BASE}/?conversa=${id}&n=${Date.now()}#hermes`);
    const visto = await esperar(() => c.js(`(()=>{const e=[...document.querySelectorAll('body *')].find(e=>!e.children.length&&e.textContent.startsWith(${JSON.stringify(espera)}));if(!e)return null;const r=e.getBoundingClientRect();return {t:e.textContent,dentro:r.left>=0&&r.right<=innerWidth&&r.top>=0&&r.bottom<=innerHeight&&r.width>0,corte:e.scrollWidth>e.clientWidth+1,vibrou:__v.length}})()`), 20000, 200);
    await c.sleep(350); await c.shot('aviso-trabalho-' + w);
    ok(visto && visto.t === espera + titulo && visto.dentro && !visto.corte, `na tela (${w}px): ${JSON.stringify(visto)}`);
  }
  await c.send('Page.removeScriptToEvaluateOnNewDocument', { identifier });
}
console.log(fails ? `${fails} falha(s)` : 'tudo certo');
c.close();
process.exit(fails ? 1 : 0);
