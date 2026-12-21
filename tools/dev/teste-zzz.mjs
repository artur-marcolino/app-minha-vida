// Teste de ponta a ponta da aba Zenless Zone Zero (ZZZ) no Edge sem janela (desktop + celular 390 px).
import { connect } from './cdp.mjs';

const BASE = 'http://127.0.0.1:8787';
const assert = (cond, msg) => { if (!cond) throw new Error('FALHA: ' + msg); console.log('OK  ', msg); };

async function checkImgs(c, label) {
  const res = await c.js(`(async () => {
    const imgs = [...document.querySelectorAll('img')];
    imgs.forEach(im => { if (im.loading === 'lazy') im.loading = 'eager'; }); // as fora da tela carregam sob demanda
    await Promise.all(imgs.map(im => im.complete ? Promise.resolve() : new Promise(r => { im.onload = r; im.onerror = r; setTimeout(r, 3000); })));
    const broken = imgs.filter(im => !im.complete || im.naturalWidth === 0).map(im => im.getAttribute('src'));
    return { total: imgs.length, broken };
  })()`);
  assert(res.broken.length === 0, `${label}: imagens carregadas (${res.total}/${res.total})`);
}

async function checkNoOverflow(c, label) {
  const r = await c.js(`({ sw: document.documentElement.scrollWidth, cw: document.documentElement.clientWidth, msw: document.querySelector('#main')?.scrollWidth || 0, mcw: document.querySelector('#main')?.clientWidth || 0 })`);
  assert(r.sw <= r.cw + 2, `${label}: sem overflow horizontal no viewport (${r.sw} <= ${r.cw})`);
}

async function main() {
  const c = await connect(9333);
  try {
    await c.size(1280, 900, false, 1);
    await c.go(`${BASE}/auth/dev`);
    await c.sleep(800);

    // 1. Visão geral do ZZZ (seletores do visual KŌBŌ 98: kz-*, .tbl, .hoje-wrap; textContent porque as etiquetas .tag são em maiúsculas por CSS)
    await c.go(`${BASE}/#zzz`);
    await c.sleep(1500);
    const title = await c.js(`document.querySelector('h1')?.textContent`);
    assert(/^Zenless Zone Zero/.test(title || ''), 'Título da aba ZZZ renderizado');
    const banners = await c.js(`document.querySelectorAll('.kz-ban-item').length`);
    assert(banners >= 2, `Banners atual e próxima fase exibidos (${banners})`);
    const cdText = await c.js(`document.querySelector('.kz-cd')?.textContent || ''`);
    assert(/Termina em|Começa em/.test(cdText), `Contagem regressiva do banner ativa: ${cdText}`);
    const rsText = await c.js(`document.querySelector('[data-zmode="reset"]')?.textContent || ''`);
    assert(/\d+h|\d+d/.test(rsText), `Contagem regressiva do reset diário ativa: ${rsText}`);
    await checkImgs(c, 'Visão geral');
    await c.shot('zzz-desktop-visao');

    // Ajustar Inter-Knot para 50 e bateria
    await c.js(`(()=>{const i=document.querySelector('#z-ik');i.value='50';i.dispatchEvent(new Event('change',{bubbles:true}))})()`);
    await c.sleep(300);
    await c.click('[data-act="znh"][data-n="1"]');
    const nhTxt = await c.js(`/1 (\\/|de) 3/i.test(document.body.innerText)`);
    assert(nhTxt, 'Contador semanal Caça Notória atualizado (1 / 3)');

    // 2. Agentes: abrir, marcar 3 agentes com níveis, habilidades, motor e discos
    await c.click('[data-act="ztab"][data-v="agentes"]');
    await c.sleep(600);
    const agCount = await c.js(`document.querySelectorAll('.kz-card').length`);
    assert(agCount === 65, `Catálogo completo de agentes (${agCount})`);
    await checkImgs(c, 'Catálogo de agentes');

    // Editar Sunbringer (1601): Nv 50 (abaixo do teto 60), motor assinatura, discos 4+2
    await c.click('[data-act="zag"][data-id="1601"]');
    await c.sleep(400);
    await checkImgs(c, 'Modal detalhe agente');
    await c.js(`(()=>{
      const f = document.querySelector('form[data-form="zag"]');
      f.querySelector('input[name="owned"]').checked = true;
      f.querySelector('input[name="lv"]').value = '50';
      f.querySelector('input[name="promo"]').value = '4';
      f.querySelector('input[name="mind"]').value = '1';
      f.querySelector('select[name="core"]').value = '4';
      f.querySelector('select[name="wid"]').value = '14160';
      f.querySelector('input[name="wlv"]').value = '50';
      f.querySelector('select[name="d4"]').value = '31000';
      f.querySelector('select[name="d2"]').value = '31200';
      f.querySelector('input[name="dst"][value="pronto"]').checked = true;
      f.requestSubmit();
    })()`);
    await c.sleep(500);
    const belowBadge = await c.js(`document.querySelector('[data-act="zag"][data-id="1601"]')?.textContent || ''`);
    assert(belowBadge.includes('Falta p/ 60') && belowBadge.includes('Discos prontos'), 'Agente salvo com indicador abaixo do teto e discos prontos');

    // Marcar Robin (1661) no teto (Nv 60) e Anby (1011) no Nv 40
    for (const [aid, lv] of [[1661, 60], [1011, 40]]) {
      await c.click(`[data-act="zag"][data-id="${aid}"]`);
      await c.sleep(300);
      await c.js(`(()=>{
        const f = document.querySelector('form[data-form="zag"]');
        f.querySelector('input[name="owned"]').checked = true;
        f.querySelector('input[name="lv"]').value = '${lv}';
        f.querySelector('input[name="promo"]').value = '${lv >= 50 ? 5 : 3}';
        f.requestSubmit();
      })()`);
      await c.sleep(400);
    }
    const robinTxt = await c.js(`document.querySelector('[data-act="zag"][data-id="1661"]')?.textContent || ''`);
    assert(robinTxt.includes('No teto IK'), 'Indicador No teto IK exibido para agente no nível máximo');
    await c.shot('zzz-desktop-agentes');

    // 3. Motores
    await c.click('[data-act="ztab"][data-v="motores"]');
    await c.sleep(600);
    const wpCount = await c.js(`document.querySelectorAll('.kz-card').length`);
    assert(wpCount === 106, `Catálogo completo de motores (${wpCount})`);
    await c.click('[data-act="zwp"][data-id="14160"]');
    await c.sleep(300);
    const obtTxt = await c.js(`document.querySelector('.dlg')?.innerText || ''`);
    assert(obtTxt.includes('Como obter') && obtTxt.includes('Canal Exclusivo'), 'Modal do motor exibe forma de obtenção');
    await c.click('[data-act="close"]');
    await c.sleep(300);

    // 4. Equipes e Farm
    await c.click('[data-act="ztab"][data-v="equipes"]');
    await c.sleep(500);
    await c.click('[data-act="ztmnew"]');
    await c.sleep(400);
    await c.js(`(()=>{
      const f = document.querySelector('form[data-form="ztm"]');
      f.querySelector('input[name="nome"]').value = 'Time Alvorada';
      f.querySelector('select[name="ag0"]').value = '1601';
      f.querySelector('select[name="ag1"]').value = '1661';
      f.querySelector('select[name="ag2"]').value = '1011';
      const bb = f.querySelector('select[name="bb"]');
      if (bb.options.length > 1) bb.selectedIndex = 1;
      f.requestSubmit();
    })()`);
    await c.sleep(600);
    const synOk = await c.js(`(document.body.textContent.includes('Sinergia da equipe') || !!document.querySelector('[aria-label="Sinergia da equipe"]')) && document.querySelectorAll('.kz-day').length > 0`);
    assert(synOk, 'Equipe criada com sinergia da Habilidade Adicional e rotina de farm diária');
    await checkImgs(c, 'Equipes e Farm');
    await c.shot('zzz-desktop-equipes');

    // Enviar Dia 1 para Tarefas
    await c.click('[data-act="zsendfarm"][data-days="1"]');
    await c.sleep(500);
    await c.go(`${BASE}/#tarefas`);
    await c.sleep(800);
    const hasFarmTask = await c.js(`document.body.textContent.includes('[ZZZ · Time Alvorada]')`);
    assert(hasFarmTask, 'Rotina de farm enviada para o módulo Tarefas');

    // 5. Sinais e Desejos
    await c.go(`${BASE}/#zzz`);
    await c.sleep(600);
    await c.click('[data-act="ztab"][data-v="sinais"]');
    await c.sleep(500);
    await c.js(`(()=>{
      const f = document.querySelector('form[data-form="zgacha"]');
      f.querySelector('input[name="poly"]').value = '8000';
      f.querySelector('input[name="tapes"]').value = '20';
      f.querySelector('input[name="pity"]').value = '35';
      f.requestSubmit();
    })()`);
    await c.sleep(400);
    const tirosTxt = await c.js(`document.body.textContent.includes('70') && document.body.textContent.includes('55')`);
    assert(tirosTxt, 'Planejador de tiros calcula tiros (70) e falta p/ pity 90 (55)');

    // 6. Relatório
    await c.click('[data-act="ztab"][data-v="relatorio"]');
    await c.sleep(500);
    const relRows = await c.js(`document.querySelectorAll('.tbl tbody tr').length`);
    assert(relRows === 3, `Relatório lista os 3 agentes possuídos (${relRows})`);
    await c.shot('zzz-desktop-relatorio');

    // 7. Quadro ZZZ em Hoje + Ctrl K
    await c.go(`${BASE}/#hoje`);
    await c.sleep(1000);
    // A Hoje limpa (B1) não tem mais o quadro do ZZZ: só confere que ela abre.
    const hojeOk = await c.js(`!!document.querySelector('.hoje-wrap')`);
    assert(hojeOk, 'Hoje abre sem o quadro do ZZZ');
    await c.shot('zzz-desktop-hoje');

    await c.click('[data-act="cmdk"]');
    await c.sleep(300);
    await c.type('Alvorada');
    await c.sleep(300);
    const ckHit = await c.js(`document.querySelector('#cklist')?.innerText || ''`);
    assert(ckHit.includes('Alvorada'), 'Paleta Ctrl K encontra agente do ZZZ');
    await c.key('Escape');
    await c.sleep(300);

    // 8. Teste em celular 390 px de largura
    await c.size(390, 844, true, 2);
    await c.go(`${BASE}/#hoje`);
    await c.sleep(800);
    await checkNoOverflow(c, 'Celular 390px Hoje');
    await c.go(`${BASE}/#zzz`);
    await c.sleep(800);
    for (const tab of ['visao', 'agentes', 'motores', 'equipes', 'sinais', 'relatorio']) {
      await c.click(`[data-act="ztab"][data-v="${tab}"]`);
      await c.sleep(450);
      await checkNoOverflow(c, `Celular 390px ZZZ/${tab}`);
      if (tab === 'visao' || tab === 'equipes') await c.shot(`zzz-mobile-${tab}`);
    }

    const errs = c.logs.filter(l => /^EXC|^error/i.test(l));
    assert(errs.length === 0, `Zero erros no console (${errs.join('; ')})`);
    console.log('\nTODOS OS TESTES DO HUB ZZZ PASSARAM!');
  } finally {
    c.close();
  }
}

main().catch(e => { console.error(e); process.exit(1); });
