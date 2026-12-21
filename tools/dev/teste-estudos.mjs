// Teste de ponta a ponta de Estudos: estatísticas, ajuste do FSRS, histórico de respostas e modo "escrever a resposta".
// Pré-requisitos (detalhes em docs/OPERACAO.md, seção Testes):
//   1. node tools/dev/gen-data.cjs          (gera tools/dev/simdata.json: 900 cards, 2 baralhos, 120 dias)
//   2. npx wrangler dev --port 8787 --ip 127.0.0.1   (com DEV_LOGIN=1 no .dev.vars)
//   3. Edge sem janela na porta 9333, com perfil descartável
//   4. node tools/dev/teste-estudos.mjs     (ATENÇÃO: substitui decks, cards, revlog e hist do banco LOCAL)
// As capturas de tela vão para tools/dev/shots/.
import { connect } from './cdp.mjs';
import { readFileSync } from 'node:fs';
const O = 'http://127.0.0.1:8787';
const sim = readFileSync(new URL('./simdata.json', import.meta.url), 'utf8');
const c = await connect();
await c.send('Network.enable'); await c.send('Network.setBypassServiceWorker', { bypass: true });
await c.size(1280, 900, false, 1);
await c.go(O + '/auth/dev'); await c.sleep(1200);
// grava os dados simulados direto no servidor local e recarrega
window_put: {
  const r = await c.js(`(async()=>{const D=${sim};const at=Date.now();const out=[];for(const m of ['decks','cards','revlog','hist']){const r=await fetch('/api/docs/'+m,{method:'PUT',headers:{'content-type':'application/json'},body:JSON.stringify({items:D[m],at})});out.push(m+':'+r.status)}await MVStore.clear();return out.join(' ')})()`);
  console.log('PUT', r);
}
await c.js(`location.hash='estudos';1`); await c.send('Page.reload'); await c.sleep(3500);
const st = () => c.js(`MVStore.get('minhavida')`);
let s = await st();
console.log('carregou: cards', s.cards.length, 'hist', s.hist.length, 'revlog', s.revlog.length);
// No redesenho, Estatísticas fica no menu '…' da página.
await c.click('[data-act=estmais]'); await c.sleep(500);
await c.click('[data-act=esttab][data-v=stats]'); await c.sleep(900);
const secs = await c.js(`[...document.querySelectorAll('#main section .bar > span:first-child')].map(x=>x.textContent).join(' | ')`);
console.log('seções:', secs);
console.log('resumo:', await c.js(`document.querySelector('.sst').innerText.replace(/\\s+/g,' ')`));
console.log('gráfico de linha:', await c.js(`!!document.querySelector('#sret svg .cline')`), '| barras empilhadas:', await c.js(`document.querySelectorAll('.sbg.stk i span').length`));
await c.shot('t46-stats', true);
// tooltip de uma barra empilhada
const tip = await c.js(`(()=>{const i=[...document.querySelectorAll('.sbg.stk i')].filter(x=>!x.classList.contains('z')).pop();i.dispatchEvent(new PointerEvent('pointerover',{bubbles:true}));const t=i.closest('.sbars').querySelector('.htip');return t.hidden?'(oculta)':t.textContent})()`);
console.log('tooltip barra:', tip);
// períodos e filtro de baralho
for (const p of ['7', '90', '365', '0']) { await c.click(`[data-act=ssp][data-v="${p}"]`); await c.sleep(400); console.log(`período ${p}:`, await c.js(`document.querySelector('.sst .ring span').innerText+' | respostas '+[...document.querySelectorAll('.sst .fig')].find(f=>f.querySelector('.k').textContent==='Respostas').querySelector('.v').textContent+' | título barras: '+[...document.querySelectorAll('#main section .bar > span:first-child')].find(h=>h.textContent.startsWith('Respostas por')).textContent`)); }
await c.click(`[data-act=ssp][data-v="90"]`); await c.sleep(300);
await c.js(`(()=>{const s=document.querySelector('#ssd');s.value='dkB';s.dispatchEvent(new Event('change',{bubbles:true}));return 1})()`); await c.sleep(500);
console.log('só Anatomia:', await c.js(`document.querySelector('.sst .ring span').innerText+' | por baralho visível: '+!!document.querySelector('.sdkl')`));
await c.js(`(()=>{const s=document.querySelector('#ssd');s.value='';s.dispatchEvent(new Event('change',{bubbles:true}));return 1})()`); await c.sleep(500);
console.log('por baralho:', await c.js(`[...document.querySelectorAll('.sdkr')].map(r=>r.innerText.replace(/\\s+/g,' ')).join(' || ')`));
console.log('horário:', await c.js(`(document.querySelector('.sbg[aria-label="Respostas por hora do dia"]')?'barras ok · ':'')+[...document.querySelectorAll('#main section')].find(s=>s.querySelector('.bar > span')?.textContent==='Horário').querySelector('p').textContent`));
console.log('ajuste (antes):', await c.js(`document.querySelector('.sopt').innerText.replace(/\\s+/g,' ').slice(0,260)`));
// roda o ajuste
const t0 = Date.now();
await c.click('[data-act=sopt]'); await c.sleep(300);
console.log('durante:', await c.js(`document.querySelector('.sopt').innerText.replace(/\\s+/g,' ')`));
for (let i = 0; i < 120; i++) { await c.sleep(500); if (await c.js(`!!MVStore.get('minhavida').hist.find(x=>x.id==='_w')||!document.querySelector('.sopb')`)) break; }
await c.sleep(400);
console.log(`ajuste levou ~${((Date.now() - t0) / 1000).toFixed(1)} s | toast:`, await c.js(`[...document.querySelectorAll('.toast')].map(t=>t.innerText.replace(/\\s+/g,' ')).join(' / ')`));
s = await st(); const w = s.hist.find(x => x.id === '_w');
console.log('pesos guardados:', w && { n: w.n, e0: w.e0, e1: w.e1, w0_3: w.w.slice(0, 4), w8: w.w[8] }, '| wNow()[3]:', await c.js(`wNow()[3]`));
console.log('ajuste (depois):', await c.js(`document.querySelector('.sopt').innerText.replace(/\\s+/g,' ').slice(0,300)`));
await c.shot('t46-opt');
// estudo com "escrever a resposta"
await c.js(`localStorage.removeItem('mv.swr');sOpen('dkA');1`); await c.sleep(700);
const q1 = await c.js(`({q:document.querySelector('.stdy .sq').innerText,inp:!!document.querySelector('#sty'),pressed:localStorage.getItem('mv.swr')==='1',dis:false})`);
console.log('card 1:', q1);
if (q1.inp) { await c.key('Enter'); await c.sleep(300); await c.key('Enter'); await c.sleep(400); } // card de digitar: passa
const q2 = await c.js(`({q:document.querySelector('.stdy .sq')?.innerText,inp:!!document.querySelector('#sty')})`);
if (q2.inp) console.log('aviso: card de digitar de novo');
// No redesenho, "Escrever resposta" fica no menu … do cartão.
await c.click('[data-act=smenu]'); await c.sleep(400); await c.click('[data-act=estwr]'); await c.sleep(400);
console.log('ligou escrever:', await c.js(`({inp:!!document.querySelector('#sty'),ph:document.querySelector('#sty')?.placeholder,pressed:localStorage.getItem('mv.swr')==='1',foco:document.activeElement?.id,mv:localStorage.getItem('mv.swr')})`));
await c.type('minha tentativa'); await c.key('Enter'); await c.sleep(400);
console.log('mostrou:', await c.js(`({me:document.querySelector('.tyme')?.innerText.replace(/\\s+/g,' '),sug:!!document.querySelector('.sgb.sug'),sa:!!document.querySelector('.sa'),veredito:!!document.querySelector('.tyv')})`));
await c.shot('t46-write');
const cur = await c.js(`(()=>{const q=document.querySelector('.stdy .sq').innerText;const n=MVStore.get('minhavida').cards.find(n=>n.f===q);return n&&n.id})()`);
const before = (await st()).hist.find(x => x.id === cur + '.0')?.h.length || 0;
await c.key('Enter'); await c.sleep(500);
await c.js(`flushSaves();1`); await c.sleep(300);
let after = (await st()).hist.find(x => x.id === cur + '.0')?.h.length || 0;
console.log(`histórico do card ${cur}: ${before} → ${after} (respondeu Bom com Enter)`);
await c.key('z'); await c.sleep(500);
after = (await st()).hist.find(x => x.id === cur + '.0')?.h.length || 0;
console.log('depois de desfazer:', after, '| card voltou:', await c.js(`document.querySelector('.stdy .sq').innerText`));
await c.key('w'); await c.sleep(300);
console.log('W desliga:', await c.js(`({inp:!!document.querySelector('#sty'),mv:localStorage.getItem('mv.swr')})`));
await c.key('Escape'); await c.sleep(600);
// detalhes do card mostram as respostas guardadas; recomeçar marca o histórico
await c.js(`sInfo(${JSON.stringify(cur)});1`); await c.sleep(400);
console.log('detalhes:', await c.js(`document.querySelector('.shist summary')?.textContent`));
await c.js(`document.querySelector('.shist').open=true;1`); await c.shot('t46-info');
await c.js(`closeLayer();openCardForm(${JSON.stringify(cur)});1`); await c.sleep(400);
await c.click('[data-act=cforget]'); await c.sleep(400);
s = await st(); let it = s.hist.find(x => x.id === cur + '.0');
console.log('recomeçar: última entrada', it.h[it.h.length - 1], '| card st', s.cards.find(n => n.id === cur).c[0].st);
await c.js(`document.querySelector('.toast button')?.click();1`); await c.sleep(500);
s = await st(); it = s.hist.find(x => x.id === cur + '.0');
console.log('desfez recomeçar: última entrada', it.h[it.h.length - 1], '| card st', s.cards.find(n => n.id === cur).c[0].st);
// voltar ao padrão
await c.js(`location.hash='estudos';1`); await c.sleep(300); await c.js(`ui.est='stats';render();1`).catch(() => c.click('[data-act=stab][data-v=stats]')); await c.sleep(600);
await c.click('[data-act=soptreset]'); await c.sleep(500);
console.log('voltou ao padrão:', !(await st()).hist.find(x => x.id === '_w'), '| wNow()[3]:', await c.js(`wNow()[3]`));
// celular
await c.size(390, 844, true, 2); await c.sleep(600);
await c.js(`window.scrollTo(0,0);1`); await c.shot('t46-mobile', true);
console.log('celular: largura do conteúdo', await c.js(`document.documentElement.scrollWidth`));
console.log('logs:', c.logs.filter(l => !/LavaMoat|ObjectMultiplex|Translator|MaxListeners|Rive/.test(l)).join('\n') || '(nenhum erro)');
c.close();
