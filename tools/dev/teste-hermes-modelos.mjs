// Escolha de modelos e esforço na aba Hermes (servidor local + Hermes de verdade; Edge sem janela na 9333).
// Troca o Claude para Haiku/Baixo pelo sheet, confere que salvou, que a próxima resposta veio do Haiku, testa as
// regras do Gemini (Automático desabilita esforço; Carbon sem "Muito alto") e volta tudo para o padrão.
import { connect } from './cdp.mjs';
const BASE = 'http://127.0.0.1:8787';
let fails = 0;
const ok = (cond, msg) => { console.log((cond ? 'OK   ' : 'FALHA') + ' ' + msg); if (!cond) fails++; };
const esperar = async (c, expr, ms = 60000) => { const t0 = Date.now(); while (Date.now() - t0 < ms) { if (await c.js(expr).catch(() => false)) return true; await c.sleep(400); } return false; };
const pref = c => c.js(`fetch('/api/hermes/preferencias').then(r=>r.json()).then(j=>j.preferencias)`);

const c = await connect(9333);
try {
  await c.send('Page.addScriptToEvaluateOnNewDocument', { source: `window.__csp=[];document.addEventListener('securitypolicyviolation',e=>window.__csp.push(e.violatedDirective+' '+e.blockedURI))` });
  await c.size(390, 844, true, 2);
  await c.go(`${BASE}/auth/dev`); await c.sleep(1000);
  await c.js(`fetch('/api/hermes/preferencias',{method:'PUT',headers:{'content-type':'application/json'},body:JSON.stringify({claude:{modelo:'padrao',esforco:'padrao'},gemini:{modelo:'auto',esforco:'high'}})})`);
  await c.go(`${BASE}/?m=${Date.now()}#hermes`);
  await esperar(c, `!!document.querySelector('[data-act="hmnew"]')`, 15000);
  await c.click('[data-act="hmnew"]');
  ok(await esperar(c, `!!document.querySelector('[data-act="hmmodelos"]')`, 15000), 'Chip de modelo aparece na caixa de mensagem');
  ok(await c.js(`/Padrão/.test(document.querySelector('[data-act="hmmodelos"]').innerText)`), 'Chip mostra "Padrão"');
  await c.click('[data-act="hmmodelos"]');
  ok(await esperar(c, `!!document.querySelector('[data-act="hmsetpref"]')`, 5000), 'Sheet de modelos abre');
  await c.shot('mod-1-sheet');
  const btn = (k, campo, v) => `[data-act="hmsetpref"][data-prov="${k}"][data-field="${campo}"][data-val="${v}"]`;
  const temAttrs = await c.js(`!!document.querySelector('${btn('claude', 'modelo', 'claude-haiku-5-5')}')`);
  if (!temAttrs) console.log('atributos dos botões:', await c.js(`[...document.querySelectorAll('[data-act="hmsetpref"]')].slice(0,4).map(b=>JSON.stringify(b.dataset)).join(' ')`));
  await c.click(btn('claude', 'modelo', 'claude-haiku-5-5'));
  await c.click(btn('claude', 'esforco', 'low'));
  ok(await esperar(c, `fetch('/api/hermes/preferencias').then(r=>r.json()).then(j=>j.preferencias.claude.modelo==='claude-haiku-5-5'&&j.preferencias.claude.esforco==='low')`, 8000), 'Claude Haiku / Baixo salvo no servidor');
  // Gemini: Automático deixa esforço desabilitado; Carbon desabilita "Muito alto"
  ok(await c.js(`document.querySelector('${btn('gemini', 'esforco', 'high')}').disabled`), 'Gemini Automático: esforço desabilitado');
  await c.click(btn('gemini', 'modelo', 'carbon'));
  ok(await c.js(`document.querySelector('${btn('gemini', 'esforco', 'xhigh')}').disabled && !document.querySelector('${btn('gemini', 'esforco', 'high')}').disabled`), 'Gemini Carbon: "Muito alto" desabilitado');
  await c.click(btn('gemini', 'modelo', 'hydrogen'));
  await c.click(btn('gemini', 'esforco', 'xhigh'));
  ok(await esperar(c, `fetch('/api/hermes/preferencias').then(r=>r.json()).then(j=>j.preferencias.gemini.modelo==='hydrogen'&&j.preferencias.gemini.esforco==='xhigh')`, 8000), 'Gemini Hydrogen / Muito alto salvo');
  await c.shot('mod-2-sheet-escolhido');
  await c.key('Escape');
  await c.sleep(500);
  ok(await c.js(`/Haiku/.test(document.querySelector('[data-act="hmmodelos"]').innerText)`), 'Chip mostra Haiku');

  // a próxima resposta vem do Haiku
  await c.js(`document.querySelector('#hm-input').focus()`);
  await c.type('Sem usar ferramentas: qual é o id exato do modelo que você é? Responda só o id.');
  await c.click('[data-act="hmsend"]');
  ok(await esperar(c, `/haiku/i.test([...document.querySelectorAll('#hm-msgs .hm-msg.bot')].map(m=>m.innerText).join(' ')) && !document.querySelector('.hm-msg.bot.live')`, 90000), 'Resposta veio do Haiku');
  await c.shot('mod-3-resposta');

  // recarregar mantém a escolha (cache + servidor)
  await c.go(`${BASE}/?m2=${Date.now()}#hermes`);
  ok(await esperar(c, `/Haiku/.test(document.querySelector('[data-act="hmmodelos"]')?.innerText||'')`, 10000), 'Depois de recarregar o chip continua Haiku');

  // volta ao padrão
  await c.js(`fetch('/api/hermes/preferencias',{method:'PUT',headers:{'content-type':'application/json'},body:JSON.stringify({claude:{modelo:'padrao',esforco:'padrao'},gemini:{modelo:'auto',esforco:'high'}})})`);
  ok(!(await c.js('window.__csp')).length, 'Sem violações de CSP');
  ok(!c.logs.filter(l => l.startsWith('EXC')).length, 'Sem exceções JS ' + JSON.stringify(c.logs.slice(0, 3)));
} catch (e) { fails++; console.log('ERRO', e.message); }
c.close();
console.log(fails ? `\n${fails} falha(s)` : '\ntudo certo');
process.exit(fails ? 1 : 0);
