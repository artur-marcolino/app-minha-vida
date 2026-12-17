// Minha Vida · telas. Gerado a partir do app de arquivo único; veja docs/ARQUITETURA.md.
import { MV } from '../api.js';
import { $, addDays, brl, daysTo, esc, fdate, HIDE, MES, norm, pad, parse, pl, rel, SEM, today, TRANSF, ym, ymd } from './base.js';
import { gdot, ic, ngOf, ngSorted, ROUTES, S, ui } from './identidade.js';
import { allEv, G, gWatch } from './google.js';
import { bankAlertsHtml, cardDueItems, patrimonioSec } from './investimentos.js';
import { billDue, billRow, byTime, ckBox, evList, exBanner, fmtShortDate, icExtra, monthTx, pendBills, sums, taskRow, up1 } from './ajudantes.js';
import { hmChipModeloRotulo, hmRascunhoEntrada } from './hermes.js';
import { descartarNotasVazias } from './comandos.js';
import { importantes, porDia } from './agenda-regras.js';
import { vAgenda } from './pagina-agenda.js';
import { vTarefas } from './pagina-tarefas.js';
import { vNotas } from './pagina-notas.js';
import { vFinancas } from './pagina-financas.js';

const HJ_ATALHOS_ORDEM=['agenda','tarefas','notas','habitos','financas','estudos'];
const HJ_IC_ONDA='<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M5.5 10v4M8.75 7v10M12 4.5v15M15.25 7.5v9M18.5 10v4"/></svg>';
const HJ_IC_SETA='<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M12 19V5M6.5 10.5L12 5l5.5 5.5"/></svg>';

export function hjResizeInput(el){
 if(!el||!el.isConnected||el.clientWidth===0)return;
 const prevScroll=el.scrollTop;
 el.style.height='auto';
 el.style.overflowY='hidden';
 const cs=getComputedStyle(el);
 const lh=parseFloat(cs.lineHeight)||24;
 const padY=(parseFloat(cs.paddingTop)||0)+(parseFloat(cs.paddingBottom)||0);
 const cssBorderY=(parseFloat(cs.borderTopWidth)||0)+(parseFloat(cs.borderBottomWidth)||0);
 const boxBorderY=Math.max(0,el.offsetHeight-el.clientHeight);
 const borderY=Math.max(Math.ceil(cssBorderY),boxBorderY);
 const maxH=Math.ceil(lh*4+padY+borderY);
 const needH=Math.ceil(el.scrollHeight+borderY);
 const h=Math.min(needH,maxH);
 el.style.height=h+'px';
 const overflow=needH>maxH;
 el.style.overflowY=overflow?'auto':'hidden';
 if(overflow)el.scrollTop=prevScroll;
}

export function hjSyncBarra(el){
 hjResizeInput(el);
 const btn=$('#hj-send-btn');
 if(!btn)return;
 const temTexto=!!String(el?el.value:'').trim();
 const circ=btn.querySelector('.hm-barra-circ-prim');
 if(temTexto){
  btn.dataset.act='hjenviar';
  btn.classList.remove('is-voice');
  btn.setAttribute('aria-label','Enviar mensagem');
  btn.removeAttribute('title');
  if(circ)circ.innerHTML=HJ_IC_SETA;
 }else{
  btn.dataset.act='hjvoz';
  btn.classList.add('is-voice');
  btn.setAttribute('aria-label','Gravar áudio');
  btn.title='Gravar áudio';
  if(circ)circ.innerHTML=HJ_IC_ONDA;
 }
}

/* ---------- views ---------- */
export const V={};

// o que este arquivo executa ao abrir o app, na ordem original (chamado pelo main.js)
export function __init_telas() {
 V.hoje=()=>{
  const h=new Date().getHours();
  const greet=h<5?'Boa noite':h<12?'Bom dia':h<18?'Boa tarde':'Boa noite';
  const rawName=String((MV&&MV.me&&MV.me()?.name)||'').trim();
  const firstName=rawName?rawName.split(/\s+/)[0]:'';
  const greetHtml=firstName?`${esc(greet)},<br>${esc(firstName)}.`:`${esc(greet)}.`;

  const rotasMap=new Map(ROUTES.map(r=>[r[0],r[1]]));
  const atalhos=HJ_ATALHOS_ORDEM.filter(k=>rotasMap.has(k));
  const atalhosHtml=atalhos.map(k=>{
   const rotulo=rotasMap.get(k);
   return `<a href="#${esc(k)}" class="hj-atalho">${ic(k,'hj-atalho-ic')}<span class="hj-atalho-lb">${esc(rotulo)}</span></a>`;
  }).join('');

  const draft=hmRascunhoEntrada();
  const temTexto=!!draft.trim();
  const chip=hmChipModeloRotulo();
  const primAct=temTexto?'hjenviar':'hjvoz';
  const primIcon=temTexto?HJ_IC_SETA:HJ_IC_ONDA;
  const primAria=temTexto?'Enviar mensagem':'Gravar áudio';

  requestAnimationFrame(()=>{
   const inp=$('#hj-input');
   if(inp)hjResizeInput(inp);
  });

  return `<div class="wrap hoje-wrap limpo-tela limpo-hoje">
   <header class="hj-topo">
    <button type="button" class="tb-btn hj-topo-btn" data-act="menu" aria-label="Abrir menu">${ic('menu')}</button>
    <button type="button" class="tb-btn hj-topo-btn" data-act="cmdk" aria-label="Buscar ou criar" title="Buscar ou criar">${ic('search')}</button>
   </header>
   <div class="hj-faixa">
    <h1 class="hj-saudacao">${greetHtml}</h1>
   </div>
   <div class="hj-corpo">
    <nav class="hj-atalhos" aria-label="Atalhos das áreas">${atalhosHtml}</nav>
    ${exBanner()}
   </div>
   <footer class="hm-foot hj-rodape">
    <div class="hm-barra hm-comp hm-composer hj-barra" role="group" aria-label="Nova mensagem">
     <textarea id="hj-input" class="hm-input hj-input" rows="1" placeholder="Fale com a Estela" aria-label="Fale com a Estela" enterkeyhint="send">${esc(draft)}</textarea>
     <div class="hm-barra-acoes">
      <div class="hm-barra-esq">
       <button type="button" class="hm-barra-alvo hm-abtn" data-act="hjanexar" aria-label="Anexar arquivo" title="Anexar arquivo">
        <span class="hm-barra-circ" aria-hidden="true">${ic('plus')}</span>
       </button>
       <button type="button" id="hj-model-chip" class="hm-barra-chip-alvo hm-mchip" data-act="hmmodelos" aria-label="${esc(chip.ariaLabel)}">
        ${chip.html}
       </button>
      </div>
      <div class="hm-barra-dir">
       <button type="button" id="hj-send-btn" class="hm-barra-alvo hj-send${temTexto?'':' is-voice'}" data-act="${primAct}" aria-label="${esc(primAria)}"${temTexto?'':' title="Gravar áudio"'}>
        <span class="hm-barra-circ-prim" aria-hidden="true">${primIcon}</span>
       </button>
      </div>
     </div>
    </div>
   </footer>
  </div>`;
 };

  V.agenda=()=>vAgenda();

  V.tarefas=()=>vTarefas();

  V.notas=()=>vNotas();

  V.financas=()=>vFinancas();
}
