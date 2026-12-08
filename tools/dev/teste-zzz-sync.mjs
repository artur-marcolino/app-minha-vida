// Teste da sincronização com a HoYoLAB no hub ZZZ (servidor local 127.0.0.1:8787 com os segredos HOYOLAB_* no .dev.vars, Edge sem janela na 9333).
// Usa a conta real: sincroniza o banco LOCAL e confere calendário, bangboos, motores, bateria, sinais, equipes, agente só leitura e celular.
import { connect } from './cdp.mjs';

const BASE = 'http://127.0.0.1:8787';
let fails = 0;
const ok = (cond, msg) => { console.log((cond ? 'OK   ' : 'FALHA') + ' ' + msg); if (!cond) fails++; };

const c = await connect(9333);
try {
  await c.size(1280, 900, false, 1);
  await c.go(`${BASE}/auth/dev`);
  await c.sleep(800);
  await c.go(`${BASE}/#zzz`);
  await c.sleep(2500);

  // 1. Sincronização completa pela tela
  await c.click('[data-act="zsync"]');
  for (let i = 0; i < 40; i++) { await c.sleep(1000); if (!(await c.js(`!!document.querySelector('[data-act="zsync"][disabled]')`))) break; }
  await c.sleep(1500);
  const errBanner = await c.js(`document.querySelector('.banner')?.innerText||''`);
  ok(!/HoYoLAB:/.test(errBanner), 'Sem erro de sincronização ' + (errBanner ? '(' + errBanner.slice(0, 120) + ')' : ''));
  const st = await c.js(`(async()=>{const Z=(await (await fetch('/api/docs',{cache:'no-store'})).json()).docs.zzz.items;return ((()=>{const cal=Z.find(x=>x.id==='cal'),cfg=Z.find(x=>x.id==='cfg');return {ban:cal?.banners?.length||0,ev:cal?.eventos?.length||0,temp:Object.keys(cal?.temporadas||{}),bb:Z.filter(x=>x.tipo==='bb').length,wp:Z.filter(x=>x.tipo==='wp'&&x.owned).length,ag:Z.filter(x=>x.tipo==='ag'&&x.src==='hoyolab').length,ikAt:!!cfg?.ikAt,pass:cfg?.gacha?.interKnotPass,memb:!!cfg?.gacha?.memberAte,guar:cfg?.gacha?.guar}})())})()`);
  console.log('     estado:', JSON.stringify(st));
  ok(st.ban === 4 && st.ev >= 1 && st.temp.includes('shiyu') && st.temp.includes('da'), 'Calendário da conta gravado (banners, eventos, temporadas)');
  ok(st.bb > 0, `Bangboos da conta (${st.bb})`); // a conta ganha Bangboos com o tempo: confere contra o que veio, não um número fixo
  ok(st.wp > 6, `Motores marcados pelo histórico de sinais (${st.wp})`);
  ok(st.ikAt && st.pass === true && st.memb && st.guar === false, 'IK, Membership e garantia vindos da conta');

  // 2. Visão geral
  await c.click('[data-act="ztab"][data-v="visao"]');
  await c.sleep(500);
  const v = await c.js(`({ik:!!document.querySelector('#z-ik'),ikBadge:document.body.innerText.includes('· da conta'),cards:document.querySelectorAll('.zzz-bcard').length,calLbl:document.body.innerText.includes('Calendário da HoYoLAB'),rankA:document.body.innerText.includes('Rank A em destaque'),bbFig:document.body.innerText.includes('Meus Bangboos'),manualBat:!!document.querySelector('[data-act="zbatadd"]'),noteBtn:!!document.querySelector('[data-act="znote"]'),daily:[...document.querySelectorAll('.zzz-badge')].map(b=>b.textContent).filter(t=>/Atividade|Raspadinha|Locadora/.test(t))})`);
  console.log('     visão:', JSON.stringify(v));
  ok(!v.ik && v.ikBadge, 'IK só leitura (veio da conta)');
  ok(v.cards === 4 && v.calLbl && v.rankA, `Banners do calendário da conta (${v.cards}) com rank A`);
  ok(v.bbFig, 'Quadro Meus Bangboos');
  ok(!v.manualBat && v.noteBtn, 'Bateria sem botões manuais, com Atualizar bateria');
  ok(v.daily.length >= 3, 'Diárias da conta: ' + v.daily.join(' | '));
  const shiyu = await c.js(`(()=>{const f=[...document.querySelectorAll('.fig')].find(x=>x.innerText.startsWith('Shiyu'));return f?.querySelector('[data-zcd]')?.dataset.zcd||''})()`);
  ok(shiyu.startsWith('2026-12-11T08:59:59'), 'Contagem do Shiyu pelo fim real da temporada: ' + shiyu);
  const da = await c.js(`(()=>{const f=[...document.querySelectorAll('.fig')].find(x=>x.innerText.startsWith('Deadly'));return f?.querySelector('[data-zcd]')?.dataset.zcd||''})()`);
  ok(da.startsWith('2026-12-18T08:59:59'), 'Contagem do Deadly Assault pelo fim real: ' + da);
  await c.shot('zs-visao');

  // 3. Atualizar bateria (leitura leve das notas)
  await c.click('[data-act="znote"]');
  await c.sleep(4000);
  const nAt = await c.js(`(async()=>{const Z=(await (await fetch('/api/docs',{cache:'no-store'})).json()).docs.zzz.items;return (Z.find(x=>x.id==='cfg').syncNote.at)})()`);
  ok(Date.now() - nAt < 120e3, 'Atualizar bateria leu as notas agora');

  // 4. Sinais
  await c.click('[data-act="ztab"][data-v="sinais"]');
  await c.sleep(600);
  const s = await c.js(`({form:!!document.querySelector('form[data-form="zgacha"]'),alvo:document.querySelectorAll('#z-alvo option').length,badges:[...document.querySelectorAll('.zzz-badge')].map(b=>b.textContent).filter(t=>/garantid|50\\/50|75\\/25|Membership/.test(t)),ev:[...document.querySelectorAll('h2')].some(h=>h.textContent==='Eventos com Policromos'),prev:(document.querySelector('.zzz-ikbar')?.innerText||'').replace(/\\s+/g,' ')})`);
  console.log('     sinais:', JSON.stringify(s));
  ok(!s.form && s.alvo === 5, 'Planejador sem campos manuais, só o banner objetivo');
  ok(s.badges.length >= 3, 'Garantia e Membership mostrados: ' + s.badges.join(' | '));
  ok(s.ev, 'Quadro Eventos com Policromos');
  ok(/eventos ainda por pegar/.test(s.prev) && /Membership/.test(s.prev), 'Previsão conta Membership e eventos');
  await c.js(`(()=>{const e=document.querySelector('#z-alvo');e.value=e.options[3].value;e.dispatchEvent(new Event('change',{bubbles:true}))})()`);
  await c.sleep(3500);
  const alvo = await c.js(`(async()=>{const Z=(await (await fetch('/api/docs',{cache:'no-store'})).json()).docs.zzz.items;return (Z.find(x=>x.id==='cfg').gacha.alvo)})()`);
  ok(/^hl:/.test(alvo), 'Banner objetivo salvo: ' + alvo);
  await c.shot('zs-sinais');

  // 5. Equipes: formulário com ★ e nível
  await c.click('[data-act="ztab"][data-v="equipes"]');
  await c.sleep(500);
  ok(await c.js(`document.body.innerText.includes('A HoYoLAB não mostra os times salvos dentro do jogo')`), 'Texto explica o limite dos times do jogo');
  await c.click('[data-act="ztmnew"]');
  await c.sleep(400);
  const f = await c.js(`({bbStar:[...document.querySelectorAll('select[name="bb"] option')].filter(o=>o.textContent.startsWith('★')).length,agStar:[...document.querySelectorAll('select[name="ag0"] option')].filter(o=>o.textContent.startsWith('★')).length,first:document.querySelector('select[name="ag0"] option:nth-child(2)')?.textContent})`);
  ok(f.bbStar === st.bb && f.agStar === st.ag, `Formulário marca Bangboos (${f.bbStar}) e agentes (${f.agStar}) da conta; 1º: ${f.first}`);
  await c.shot('zs-equipe-form');
  await c.click('[data-act="close"]');
  await c.sleep(300);

  // 6. Agente da conta: campos só leitura, salvar metas não estraga o que veio da HoYoLAB
  await c.click('[data-act="ztab"][data-v="agentes"]');
  await c.sleep(500);
  const before = await c.js(`(async()=>{const Z=(await (await fetch('/api/docs',{cache:'no-store'})).json()).docs.zzz.items;return (JSON.stringify((({lv,sk,core,wid,mind,d4,d2})=>({lv,sk,core,wid,mind,d4,d2}))(Z.find(x=>x.id==='ag:1601'))))})()`);
  await c.click('[data-act="zag"][data-id="1601"]');
  await c.sleep(400);
  const dis = await c.js(`(()=>{const f=document.querySelector('form[data-form="zag"]');return {lv:f.querySelector('[name=lv]').disabled,sk:f.querySelector('[name=sk0]').disabled,d4g:f.querySelector('[name=d4g]').disabled,cap:!!f.querySelector('[data-act=zcapfill]')}})()`);
  ok(dis.lv && dis.sk && !dis.d4g && !dis.cap, 'Agente da conta: nível/habilidades só leitura, metas de disco editáveis');
  await c.shot('zs-agente');
  await c.js(`(()=>{const f=document.querySelector('form[data-form="zag"]');f.querySelector('[name=d4g]').value=f.querySelector('[name=d4g] option:nth-child(3)').value;f.requestSubmit()})()`);
  await c.sleep(3500);
  const after = await c.js(`(async()=>{const Z=(await (await fetch('/api/docs',{cache:'no-store'})).json()).docs.zzz.items;return (JSON.stringify((({lv,sk,core,wid,mind,d4,d2})=>({lv,sk,core,wid,mind,d4,d2}))(Z.find(x=>x.id==='ag:1601'))))})()`);
  const d4g = await c.js(`(async()=>{const Z=(await (await fetch('/api/docs',{cache:'no-store'})).json()).docs.zzz.items;return (Z.find(x=>x.id==='ag:1601').d4g)})()`);
  ok(before === after && d4g > 0, 'Salvar metas manteve os dados da conta: ' + after);

  // 7. Motores do histórico
  await c.click('[data-act="ztab"][data-v="motores"]');
  await c.sleep(500);
  await c.click('[data-act="zwp"][data-id="12009"]');
  await c.sleep(400);
  const obt = await c.js(`(async()=>{const Z=(await (await fetch('/api/docs',{cache:'no-store'})).json()).docs.zzz.items;return Z.find(x=>x.id==='wp:12009')?.obt||0})()`);
  ok(obt > 0 && await c.js(`document.querySelector('#layer').innerText.includes('obtido ${obt}× na Busca de Sinal')`), `Motor mostra cópias obtidas no histórico (${obt})`);
  await c.click('[data-act="close"]');
  await c.sleep(300);

  // 8. Hoje
  await c.go(`${BASE}/#hoje`);
  await c.sleep(1500);
  const hoje = await c.js(`document.querySelector('.h-zzz')?.innerText||''`);
  ok(/Alvorada|Robin/.test(hoje), 'Hoje mostra o banner da conta acabando: ' + hoje.replace(/\s+/g, ' ').slice(0, 120));

  // 9. Celular
  await c.size(390, 844, true, 2);
  for (const tab of ['visao', 'sinais', 'equipes']) {
    await c.go(`${BASE}/#zzz`);
    await c.sleep(1200);
    await c.click(`[data-act="ztab"][data-v="${tab}"]`);
    await c.sleep(600);
    const r = await c.js(`({sw:document.documentElement.scrollWidth,cw:document.documentElement.clientWidth})`);
    ok(r.sw <= r.cw + 2, `Celular 390 px sem rolagem lateral em ${tab} (${r.sw}/${r.cw})`);
    await c.shot('zs-cel-' + tab);
  }
  const errs = await c.js(`window.__errs||[]`);
  ok(!errs.length, 'Sem erros de script ' + JSON.stringify(errs).slice(0, 200));
} catch (e) {
  console.log('ERRO', e.message); fails++;
} finally {
  c.close();
}
console.log(fails ? `${fails} falha(s)` : 'tudo certo');
