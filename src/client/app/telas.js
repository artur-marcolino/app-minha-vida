// Minha Vida · telas. Gerado a partir do app de arquivo único; veja docs/ARQUITETURA.md.
import { MV } from '../api.js';
import { $, addDays, brl, daysTo, esc, fdate, HIDE, MES, norm, pad, parse, pl, rel, SEM, today, TRANSF, ym, ymd } from './base.js';
import { gdot, ngOf, ngSorted, S, ui } from './identidade.js';
import { allEv, G, gWatch } from './google.js';
import { bankAlertsHtml, cardDueItems, patrimonioSec } from './investimentos.js';
import { billDue, billRow, byTime, ckBox, evList, exBanner, fmtShortDate, icExtra, monthTx, nowHM, pendBills, sums, taskRow, up1 } from './ajudantes.js';
import { hmChipModeloRotulo, hmRascunhoEntrada } from './hermes.js';
import { descartarNotasVazias } from './comandos.js';
import { importantes, porDia } from './agenda-regras.js';
import { vAgenda } from './pagina-agenda.js';
import { vTarefas } from './pagina-tarefas.js';
import { vNotas } from './pagina-notas.js';
import { vFinancas } from './pagina-financas.js';
import { px } from './k98-icones.js';
import { ramiAsc } from './k98-asc.js';
import { ramiFala } from './k98-casca.js';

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
  if(circ)circ.innerHTML=px('left',16,'px-dir');
 }else{
  btn.dataset.act='hjvoz';
  btn.classList.add('is-voice');
  btn.setAttribute('aria-label','Gravar áudio');
  btn.title='Gravar áudio';
  if(circ)circ.innerHTML=px('voice');
 }
}

/* ---------- views ---------- */
export const V={};

// o que este arquivo executa ao abrir o app, na ordem original (chamado pelo main.js)
export function __init_telas() {
 V.hoje=()=>{
  const agora=new Date();
  const t=today();
  const h=agora.getHours();
  const greet=h<5?'Boa noite':h<12?'Bom dia':h<18?'Boa tarde':'Boa noite';
  const rawName=String((MV&&MV.me&&MV.me()?.name)||'').trim();
  const firstName=rawName?rawName.split(/\s+/)[0]:'';
  const greetHtml=firstName?`${esc(greet)},<br>${esc(firstName)}.`:`${esc(greet)}.`;
  const dataTxt=`${SEM[agora.getDay()].slice(0,3)} · ${agora.getDate()} ${MES[agora.getMonth()].slice(0,3)} ${agora.getFullYear()}`;

  // próximo compromisso: o primeiro evento de hoje cujo fim (ou início) ainda não passou
  const hora=nowHM();
  const prox=allEv().filter(e=>e.date===t&&e.time&&(e.end||e.time)>=hora).sort((a,b)=>a.time.localeCompare(b.time))[0];
  // próxima tarefa: a aberta mais urgente (atrasadas primeiro, depois as de hoje)
  const tarefa=S.tasks.filter(x=>!x.done&&x.due&&x.due<=t).sort((a,b)=>String(a.due).localeCompare(String(b.due)))[0];
  const evHtml=prox
   ?`<span class="hj-item-txt"><span class="hj-rot">Próximo compromisso</span><span class="hj-tit">${esc(prox.title)}</span></span><span class="vt hj-hora">${esc(prox.time)}</span>`
   :`<span class="hj-item-txt"><span class="hj-rot">Próximo compromisso</span><span class="hj-tit">Agenda livre hoje.</span></span>`;
  const atrasada=!!tarefa&&tarefa.due<t;
  const tarHtml=tarefa
   ?`<span class="hj-item-txt"><span class="hj-rot">Próxima tarefa${atrasada?' <span class="tag am">atrasada</span>':''}</span><span class="hj-tit">${esc(tarefa.title)}</span></span>`
   :`<span class="hj-item-txt"><span class="hj-rot">Próxima tarefa</span><span class="hj-tit">Não há tarefas para hoje.</span></span>`;

  const draft=hmRascunhoEntrada();
  const temTexto=!!draft.trim();
  const chip=hmChipModeloRotulo();
  const primAct=temTexto?'hjenviar':'hjvoz';
  const primIcon=temTexto?px('left',16,'px-dir'):px('voice');
  const primAria=temTexto?'Enviar mensagem':'Gravar áudio';
  const aviso=exBanner();

  requestAnimationFrame(()=>{
   const inp=$('#hj-input');
   if(inp)hjResizeInput(inp);
  });

  return `<div class="wrap hoje-wrap">
   <section class="win hj-janela k-anim" aria-label="HOJE.EXE">
    <div class="bar"><span>HOJE.EXE</span><span class="wb" aria-hidden="true"></span></div>
    <div class="bd hj-bd">
     <a href="#hermes" class="hj-ret" aria-label="Conversar com a Rami">${ramiAsc(1.05,'fluid hd')}</a>
     <div class="hj-esq">
      <span class="cap hj-data">${esc(dataTxt)}</span>
      <h1 class="dg hj-saudacao">${greetHtml}</h1>
      <p class="hj-fala"><span class="ln ra">RAMI&gt; ${esc(ramiFala('hoje'))}</span></p>
      <span class="cap hj-cap">A seguir</span>
      <div class="hj-itens">
       <a class="hj-item" href="#agenda"><span class="hj-item-ic">${px('cal',24)}</span>${evHtml}</a>
       <a class="hj-item" href="#tarefas"><span class="hj-item-ic">${px('check',24)}</span>${tarHtml}</a>
      </div>
      <div class="hj-rodape">
       <div class="hj-linha">
        <label class="vt hj-prompt" for="hj-input">C:\\HUB&gt;</label>
        <textarea id="hj-input" class="hj-input" rows="1" placeholder="Fale com a Rami" aria-label="Fale com a Rami" enterkeyhint="send">${esc(draft)}</textarea>
       </div>
       <div class="hj-ctl" role="group" aria-label="Nova mensagem">
        <button type="button" class="hj-ctl-btn" data-act="hjanexar" aria-label="Anexar arquivo" title="Anexar arquivo">${px('plus',16)}</button>
        <button type="button" id="hj-model-chip" class="hj-chip" data-act="hmmodelos" aria-label="${esc(chip.ariaLabel)}">${chip.html}</button>
        <span class="grow"></span>
        <button type="button" id="hj-send-btn" class="hj-send${temTexto?'':' is-voice'}" data-act="${primAct}" aria-label="${esc(primAria)}"${temTexto?'':' title="Gravar áudio"'}><span class="hm-barra-circ-prim" aria-hidden="true">${primIcon}</span></button>
       </div>
      </div>
      ${aviso?`<div class="hj-aviso">${aviso}</div>`:''}
     </div>
    </div>
   </section>
  </div>`;
 };

  V.agenda=()=>vAgenda();

  V.tarefas=()=>vTarefas();

  V.notas=()=>vNotas();

  V.financas=()=>vFinancas();
}
