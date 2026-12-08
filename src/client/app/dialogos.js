// Minha Vida · dialogos. Gerado a partir do app de arquivo único; veja docs/ARQUITETURA.md.
import { MV } from '../api.js';
import { $, addDays, brl, CATS, esc, norm, pad, pl, reduce, today, TRANSF, uid, ym } from './base.js';
import { estela, ic, mascot, PREF, S, ui } from './identidade.js';
import { G, tools } from './google.js';
import { B, pSkip, relTime } from './banco.js';
import { save } from './armazenamento.js';
import { billDue, buzz, hasEx } from './ajudantes.js';
import { openHabitForm } from './habitos.js';
import { openCardForm } from './estudos-baralho.js';
import { navHTML, render } from './zzz.js';

/* ---------- dialogs and sheets ---------- */
export const sheet=(inner,label,tag='div',attrs='',cls='')=>`<div class="ov" data-act="close"><${tag} class="dlg glass ${cls}" role="dialog" aria-modal="true" aria-label="${esc(label)}" ${attrs}><button type="button" class="grab" aria-label="Fechar" data-act="close"></button>${inner}</${tag}></div>`;
const FORMS={
 events:{t:'Compromisso',f:[['title','Título','text'],['date','Data','date'],['time','Hora (opcional)','time'],['note','Observação','textarea',null,1]]},
 tasks:{t:'Tarefa',f:[['title','Tarefa','text'],['due','Prazo','due'],['prio','Prioridade','seg',[['1','Alta'],['2','Média'],['3','Baixa']],1]]},
 tx:{t:'Lançamento',f:[['type','Tipo','seg',[['out','Gasto'],['in','Receita']]],['amount','Valor (R$)','money'],['desc','Descrição','text'],['cat','Categoria','select',CATS.map(c=>[c,c]),1],['date','Data','date',null,1]]},
 bills:{t:'Conta fixa',f:[['name','Nome da conta','text'],['amount','Valor (R$)','money'],['day','Vence todo dia','number'],['cat','Categoria','select',CATS.map(c=>[c,c]),1]]},
 habits:{t:'Hábito',f:[['name','Hábito','text']]}
};
export const DEF={events:()=>({title:'',date:ui.sel||today(),time:'',note:''}),tasks:()=>({title:'',due:'',prio:2,done:false}),tx:()=>({type:'out',desc:'',amount:'',cat:'Outros',date:today()}),bills:()=>({name:'',amount:'',day:10,cat:'Contas',paid:{}}),habits:()=>({name:'',log:{}})};
function field([k,l,ty,opts],item){
 if(ty==='seg')return `<fieldset><legend>${l}</legend><div class="seg">${opts.map(([v,t])=>`<label><input type="radio" name="${k}" value="${v}" ${String(item[k])===v?'checked':''}>${t}</label>`).join('')}</div></fieldset>`;
 if(ty==='due'){const t=today(),cur=item.due||'';return `<fieldset><legend>${l}</legend><div class="chips">${[['Hoje',t],['Amanhã',addDays(t,1)],['Em 1 semana',addDays(t,7)],['Sem prazo','']].map(([tt,v])=>`<button type="button" class="chip" data-act="duechip" data-v="${v}" aria-pressed="${cur===v}">${tt}</button>`).join('')}<input type="date" id="f-due" name="due" value="${esc(cur)}" aria-label="Data do prazo"></div></fieldset>`}
 if(ty==='textarea')return `<label for="f-${k}">${l}<textarea id="f-${k}" name="${k}" rows="3">${esc(item[k])}</textarea></label>`;
 if(ty==='select')return `<label for="f-${k}">${l}<select id="f-${k}" name="${k}">${opts.map(([v,t])=>`<option value="${v}" ${String(item[k])===v?'selected':''}>${t}</option>`).join('')}</select></label>`;
 return `<label for="f-${k}">${l}<input id="f-${k}" name="${k}" type="${ty==='money'?'text':ty}" value="${esc(ty==='money'&&item[k]!==''?String(item[k]).replace('.',','):item[k])}" ${ty==='number'?'min="1" max="31" step="1" inputmode="numeric"':ty==='money'?'inputmode="decimal" placeholder="0,00" pattern="[0-9]+([.,][0-9]{1,2})?"':''} ${['title','desc','name','amount'].includes(k)?'required':''} ${k==='title'||k==='name'||k==='desc'?'autocomplete="off"':''}></label>`;
}
export function openForm(mod,id,preset,errMsg){
 if(mod==='habits')return openHabitForm(id,preset);
 if(mod==='cards')return openCardForm(id);
 const item=id?S[mod].find(x=>x.id===id):Object.assign(DEF[mod](),preset||{});
 if(!item)return;
 const F=FORMS[mod],main=F.f.filter(f=>!f[4]),adv=F.f.filter(f=>f[4]);
 const g=mod==='events'&&!id&&tools&&G.st!=='off';
 $('#layer').innerHTML=sheet(`<h2>${id?'Editar':'Novo'}: ${F.t.toLowerCase()}</h2>
 ${main.map(f=>field(f,item)).join('')}
 ${adv.length?`<details><summary>Mais opções</summary><div>${adv.map(f=>field(f,item)).join('')}</div></details>`:''}
 ${g?`<label class="inl"><input type="checkbox" class="ck" id="f-google" ${preset&&preset.google===false?'':'checked'} style="--c:var(--azure)"> Salvar no Google Agenda</label>`:''}
 <p class="err" id="f-err">${esc(errMsg||'')}</p>
 <div class="btns">${id?'<button type="button" class="btn danger" data-act="del">Excluir</button>':''}<span class="sp"></span><button type="button" class="btn" data-act="close">Cancelar</button><button class="btn pri">Salvar</button></div>`,F.t,'form',`data-form="item" data-mod="${mod}" data-id="${id||''}" ${id?'':'data-new="1"'}`);
 setTimeout(()=>{const el=$('.dlg input:not([type=radio]):not([type=checkbox]),.dlg select');el&&matchMedia('(pointer:fine)').matches&&el.focus()},40);
}
let closing=null;
export function closeLayer(){
 const L=$('#layer'),o=L.firstElementChild;if(!o)return;
 const d=o.querySelector('.dlg');
 if(reduce.matches||!d){L.innerHTML='';return}
 d.classList.add('out');d.style.transform='';
 setTimeout(()=>{if(L.firstElementChild===o)L.innerHTML=''},190);
}
/* Você mudou a categoria de um lançamento do banco: os parecidos (mesma descrição) vão junto, e os próximos também
   (o servidor aprende com o que você corrigiu). */
const dkey=s=>norm(s).replace(/\(\d+\/\d+\)/g,'').replace(/[^a-z]+/g,'');
export function learnCat(it){
 const k=dkey(it.desc);if(!k)return;
 const sim=S.tx.filter(x=>x!==it&&x.imp&&x.imp.startsWith('p:')&&!x.man&&x.cat!==it.cat&&dkey(x.desc)===k);
 if(!sim.length)return;
 const old=sim.map(x=>[x,x.cat]);sim.forEach(x=>{x.cat=it.cat});
 setTimeout(()=>toast(`Mudei também ${sim.length} ${pl(sim.length,'parecido')} para ${it.cat}. Os próximos virão assim.`,()=>{old.forEach(([x,c])=>{x.cat=c;x.man=1});save('tx');render()}),350);
}
let undoT;
export function toast(msg,undo,mood){
 clearTimeout(undoT);const el=document.createElement('div');el.className='toast glass'+(mood?' m':'');el.setAttribute('role','status');
 el.innerHTML=`${mood?mascot(mood,40):''}<span class="tx"></span>${undo?'<button type="button">Desfazer</button>':''}`;el.querySelector('.tx').textContent=msg;
 document.querySelectorAll('.toast').forEach(t=>t.remove());document.body.appendChild(el);
 if(undo)el.querySelector('button').onclick=()=>{undo();el.remove()};
 undoT=setTimeout(()=>el.remove(),mood?3600:5000);
}
export function burst(el,color,n=10){
 if(reduce.matches||!el)return;
 const r=el.getBoundingClientRect(),x=r.left+r.width/2,y=r.top+r.height/2;
 for(let i=0;i<n;i++){const a=(i/n)*Math.PI*2+Math.random()*.5,d=26+Math.random()*30,s=document.createElement('span');s.className='spark';
  s.style.cssText=`left:${x}px;top:${y}px;--dx:${(Math.cos(a)*d).toFixed(1)}px;--dy:${(Math.sin(a)*d).toFixed(1)}px;--r:${(Math.random()*180).toFixed(0)}deg;--s:${(6+Math.random()*7).toFixed(1)}px;--c:${i%3===0?'#e4c07a':color}`;
  document.body.appendChild(s);setTimeout(()=>s.remove(),850)}
}
export function remove(mod,id){
 const i=S[mod].findIndex(x=>x.id===id);if(i<0)return;
 const [it]=S[mod].splice(i,1);
 let gone=[];
 if(mod==='bills'){const ofBill=x=>x.bill===id||String(x.bill||'').startsWith(id+'@');gone=S.tx.filter(ofBill);if(gone.length){S.tx=S.tx.filter(x=>!ofBill(x));save('tx')}}
 if(mod==='tx'&&it.imp)pSkip([it.imp],true);
 save(mod);render();buzz(12);toast('Item excluído',()=>{S[mod].splice(i,0,it);save(mod);if(gone.length){S.tx.push(...gone);save('tx')}if(mod==='tx'&&it.imp)pSkip([it.imp],false);render()});
}
/* Redesenho adiado (deixa a animação do check terminar). Se nesse meio-tempo o usuário começou a digitar num campo
   da página, espera ele sair do campo em vez de redesenhar por cima do que está escrevendo. */
let softT=null;
export function softRender(ms){clearTimeout(softT);softT=setTimeout(()=>{const a=document.activeElement;if(a&&/^(INPUT|TEXTAREA|SELECT)$/.test(a.tagName)&&a.closest('#main')){a.addEventListener('blur',()=>softRender(0),{once:true});return}render()},ms)}
export function doneTask(id,on,el){
 const t=S.tasks.find(x=>x.id===id);if(!t)return;
 const was=S.tasks.filter(x=>x.due&&x.due<=today()&&!x.done).length;
 t.done=on;save('tasks');
 const row=el&&el.closest('.row');if(row)row.classList.toggle('done',on);
 if(on){buzz([8,40,14]);burst(el,'#ff8a9a');const left=S.tasks.filter(x=>x.due&&x.due<=today()&&!x.done).length;if(was>0&&left===0&&t.due&&t.due<=today())setTimeout(()=>toast('Tudo feito por hoje. Brilhou!',null,'proud'),380)}else buzz(6);
 softRender(420);
}
export function payBill(id,m,on,el){
 const bl=S.bills.find(x=>x.id===id);if(!bl)return;bl.paid=Object.assign({},bl.paid);
 if(on){bl.paid[m]=true;S.tx.push({id:uid(),type:'out',desc:bl.name,amount:+bl.amount,cat:bl.cat,date:m===ym(today())?today():billDue(bl,m),bill:bl.id+'@'+m,ex:bl.ex});buzz(10);burst(el,'#e4c07a',8)}
 else{delete bl.paid[m];S.tx=S.tx.filter(x=>x.bill!==bl.id+'@'+m)}
 save('bills');save('tx');softRender(on?300:0);
}
/* Valor de extrato: com ponto e vírgula, o último é o decimal (1.234,56 e 1,234.56); só vírgula é decimal (12,5 e 1,234),
   a não ser que se repita (1,234,567 é milhar); só ponto fica como está (OFX usa 1234.56), menos quando é claramente milhar
   (1.234 e 1.234.567: grupos de 3 dígitos), fora do OFX. Negativo contábil também vale: (30,00) e 30,00-. */
export const num=(v,ofx)=>{let t=String(v??'').trim().replace(/[R$\s ]/g,'');let neg=false;
 if(/^\(.*\)$/.test(t)){neg=true;t=t.slice(1,-1)}if(/-$/.test(t)){neg=true;t=t.slice(0,-1)}
 const lc=t.lastIndexOf(','),ld=t.lastIndexOf('.');
 if(lc>=0&&ld>=0)t=lc>ld?t.replace(/\./g,'').replace(',','.'):t.replace(/,/g,'');
 else if(lc>=0)t=(t.match(/,/g)||[]).length>1?t.replace(/,/g,''):t.replace(',','.');
 else if(!ofx&&/^-?\d{1,3}(\.\d{3})+$/.test(t))t=t.replace(/\./g,'');
 const n=Math.round((parseFloat(t)||0)*100)/100;return neg?-Math.abs(n):n};
export const PFIX=[[/pagamento (de )?fatura|pgto\.? fatura|pag\.? fatura|aplica[cç][aã]o|resgate|mesma titularidade|entre contas|conta investimento|\bcdb\b|\blci\b|\blca\b|tesouro direto|compra de t[ií]tulo/i,TRANSF],[/keeta|99food|nutricar|rold[aã]o|ifood/i,'Mercado']];
export const AUTO=[...PFIX,[/uber|99app|99 |cabify|posto|combust|ipiranga|shell|estaciona|metr[oô]|bilhete/i,'Transporte'],[/restaurante|lanchonete|pizzaria|hamburg|burger|sushi|cafeteria|coffee|sorveteria|\bbar\b/i,'Restaurantes'],[/aliexpress|amazon|shopee|mercado ?livre|magalu|magazine luiza|americanas|zara|inditex|renner|riachuelo|shein|kabum|decathlon|centauro|netshoes/i,'Compras'],[/ifood|rappi|mercado|supermerc|carrefour|assa[ií]|atacad|padaria|hortifr|p[aã]o de a/i,'Mercado'],[/netflix|spotify|prime|disney|hbo|max\.com|youtube|apple\.com|google one|deezer|globoplay|claude|openai|chatgpt/i,'Assinaturas'],[/farm[aá]c|drog|hospital|cl[ií]nica|laborat|unimed|amil|dentist/i,'Saúde'],[/aluguel|condom[ií]nio|iptu|imobili/i,'Moradia'],[/luz|energia|enel|cemig|copel|sabesp|[aá]gua|internet|vivo|claro|tim |oi |net |g[aá]s|\biof\b|tarifa|anuidade/i,'Contas'],[/sal[aá]rio|folha|pagto sal|proventos/i,'Salário'],[/escola|faculdade|universidade|curso|udemy|alura|livraria/i,'Educação'],[/cinema|show|ingresso|steam|playstation|viagem|hotel|airbnb/i,'Lazer']];
export const autoCat=(d,type)=>{for(const[r,c]of AUTO)if(r.test(d))return c;return type==='in'?'Freelance':'Outros'};
function parseDate(t){t=String(t).trim();let m=t.match(/^(\d{4})-?(\d{2})-?(\d{2})/);if(m)return `${m[1]}-${m[2]}-${m[3]}`;m=t.match(/^(\d{1,2})[\/.-](\d{1,2})[\/.-](\d{2,4})/);if(m){const y=m[3].length===2?'20'+m[3]:m[3];return `${y}-${pad(m[2])}-${pad(m[1])}`}return ''}
function parseOFX(txt){return txt.split(/<STMTTRN>/i).slice(1).map(b=>{const g=t=>{const m=b.match(new RegExp('<'+t+'>([^<\\r\\n]*)','i'));return m?m[1].trim():''};const a=num(g('TRNAMT'),1);return{date:parseDate(g('DTPOSTED')),amount:a,desc:g('MEMO')||g('NAME')||'Sem descrição',fit:g('FITID')}}).filter(r=>r.date&&r.amount)}
// campo entre aspas pode ter o separador e aspas escapadas ("" vira ")
function splitCSV(line,sep){const out=[];let cur='',q=false;for(let i=0;i<line.length;i++){const ch=line[i];if(ch==='"'){if(q&&line[i+1]==='"'){cur+='"';i++;continue}q=!q;continue}if(ch===sep&&!q){out.push(cur);cur='';continue}cur+=ch}out.push(cur);return out.map(x=>x.trim())}
function parseCSV(txt,cardMode){const lines=txt.split(/\r?\n/).filter(l=>l.trim());if(lines.length<2)return[];const sep=(lines[0].match(/;/g)||[]).length>(lines[0].match(/,/g)||[]).length?';':',';const h=splitCSV(lines[0],sep).map(x=>x.toLowerCase().normalize('NFD').replace(/[̀-ͯ]/g,''));const fi=re=>h.findIndex(x=>re.test(x));const di=fi(/^data|date/),vi=fi(/valor|amount|quantia|montante/),ti=fi(/descri|title|historico|estabelecimento|lancamento|memo/),ii=fi(/identificador|id$/);if(di<0||vi<0)return null;return lines.slice(1).map(l=>{const c=splitCSV(l,sep);let a=num(c[vi]);if(cardMode)a=-a;return{date:parseDate(c[di]),amount:a,desc:(ti>=0?c[ti]:'')||'Sem descrição',fit:ii>=0?c[ii]:''}}).filter(r=>r.date&&r.amount)}
export let imp={rows:[]};
// extrato salvo em outra codifica\u00E7\u00E3o (bancos antigos usam windows-1252): o UTF-8 deixa U+FFFD no lugar dos acentos.
// Regex com escape para o caractere n\u00E3o sair literal no build (o minificador desfaz '\uFFFD' em string, e o check
// recusa U+FFFD como acento corrompido)
async function readFile(f){const buf=await f.arrayBuffer();let t=new TextDecoder('utf-8').decode(buf);if(/\uFFFD/.test(t))t=new TextDecoder('windows-1252').decode(buf);return t}
export function importDlg(){
 imp={rows:[]};
 $('#layer').innerHTML=sheet(`<h2>Importar extrato do banco</h2>
 <p class="meta" style="margin:0">No app ou site do seu banco, exporte o extrato em <b>OFX</b> (Money/Quicken) ou <b>CSV</b> e escolha o arquivo aqui. Lançamentos repetidos são ignorados.</p>
 <label for="impf">Arquivo do extrato<input type="file" id="impf" accept=".ofx,.csv,.txt,.qfx"></label>
 <label class="inl"><input type="checkbox" id="impcard" class="ck"> É fatura de cartão (valores positivos são gastos)</label>
 <div id="impprev" class="meta"></div>
 <div class="btns"><span class="sp"></span><button type="button" class="btn" data-act="close">Cancelar</button><button type="button" class="btn pri" data-act="impgo" id="impgo" disabled>Importar</button></div>`,'Importar extrato');
}
export async function previewImport(){
 const f=$('#impf')?.files?.[0],prev=$('#impprev'),go2=$('#impgo');if(!f)return;
 const txt=await readFile(f),card=$('#impcard').checked;
 let rows=/<OFX>|<STMTTRN>/i.test(txt)?parseOFX(txt):parseCSV(txt,card);
 if(rows===null){prev.textContent='Não reconheci as colunas. O CSV precisa ter colunas de data e valor.';go2.disabled=true;return}
 if(/<OFX>|<STMTTRN>/i.test(txt)&&card)rows=rows.map(r=>({...r,amount:-r.amount}));
 const have=new Set(S.tx.map(x=>x.imp).filter(Boolean));
 imp.rows=rows.map(r=>{const key=r.fit?'f:'+r.fit:`k:${r.date}|${r.amount}|${r.desc}`;const type=r.amount<0?'out':'in';return{key,type,amount:Math.abs(r.amount),desc:r.desc.replace(/\s+/g,' ').slice(0,80),date:r.date,cat:autoCat(r.desc,type),dup:have.has(key)}});
 const nw=imp.rows.filter(r=>!r.dup),o=nw.filter(r=>r.type==='out').reduce((a,r)=>a+r.amount,0),i=nw.filter(r=>r.type==='in').reduce((a,r)=>a+r.amount,0);
 prev.textContent=imp.rows.length?`${nw.length} novos lançamentos (${imp.rows.length-nw.length} já importados): ${brl(i)} em entradas e ${brl(o)} em saídas. As categorias são sugeridas e você pode editar depois.`:'Nenhum lançamento encontrado nesse arquivo.';
 go2.disabled=!nw.length;go2.textContent=nw.length?`Importar ${nw.length}`:'Importar';
}
export function backupDlg(){
 $('#layer').innerHTML=sheet(`<h2>Backup dos dados</h2>
 <p class="meta" style="margin:0">Copie o texto para guardar uma cópia. Para restaurar, cole um backup e toque em Restaurar (substitui tudo).</p>
 <textarea id="bk" rows="8" aria-label="Dados em texto">${esc(JSON.stringify(S))}</textarea>
 <div class="btns"><button type="button" class="btn" data-act="bkcopy">Copiar</button><button type="button" class="btn danger" data-act="bkload">Restaurar</button><span class="sp"></span><button type="button" class="btn pri" data-act="close">Fechar</button></div>`,'Backup');
}
export function newMenu(){
 const T=[['tasks','Tarefa','tarefas','crimson'],['events','Compromisso','agenda','azure'],['tx','Gasto','financas','gold'],['note','Nota','notas','lav'],['habits','Hábito','habitos','cyan'],['bills','Conta fixa','bill','gold'],['cards','Card de estudo','estudos','mint']];
 $('#layer').innerHTML=sheet(`<h2>Criar</h2><div class="tiles">${T.map(([m,l,i,c])=>`<button type="button" class="tile" style="--c:var(--${c})" ${m==='note'?'data-act="newnote"':`data-act="new" data-mod="${m}"`}>${ic(i)}${l}</button>`).join('')}</div>`,'Criar');
}
export function moreMenu(){
 const sy=$('#sync').lastElementChild.textContent;
 $('#layer').innerHTML=sheet(`<h2>Mais</h2><div class="menu">${navHTML(['notas','habitos','estudos','zzz'],false)}<button class="nv" type="button" data-act="prefs">${ic('hoje')}<span class="lb">Mascote e ajustes</span></button><button class="nv" type="button" data-act="import">${ic('imp')}<span class="lb">Importar extrato</span></button><button class="nv" type="button" data-act="backup">${ic('bk')}<span class="lb">Backup dos dados</span></button>${MV.canInstall()?`<button class="nv" type="button" data-act="install">${ic('plus')}<span class="lb">Instalar no celular</span></button>`:''}</div><p class="meta" style="margin:0 10px">${esc(sy)}</p>`,'Mais');
}
export function prefsDlg(){
 const sy=$('#sync').lastElementChild.textContent;
 $('#layer').innerHTML=sheet(`<h2>Mascote e ajustes</h2>
 <div class="mp">${PREF.img?`<img src="${esc(PREF.img)}" alt="Sua mascote">`:estela('happy',96)}<div><b>${PREF.img?'Sua imagem':'Estela'}</b><p class="meta" style="margin:4px 0 0">${PREF.img?'Aparece no topo do Hoje. Fica salva só na sua conta.':'A estrela do estandarte, mascote do app. Você pode trocar por uma imagem sua; ela fica salva só na sua conta.'}</p>
 <div class="btns"><label class="btn sm" for="mimg">Escolher imagem</label><input type="file" id="mimg" accept="image/png,image/jpeg,image/webp" style="position:absolute;opacity:0;width:1px;height:1px">${PREF.img?'<button type="button" class="btn sm" data-act="mreset">Voltar para a Estela</button>':''}</div></div></div>
 <div class="prow"><span>Sincronização</span><span>${esc(sy)}</span></div>
 <div class="prow"><span>Google Agenda</span><span>${G.st==='ok'?'conectado':G.st==='off'?'indisponível':G.st==='ask'?'<button type="button" class="btn sm" data-act="gask">Conectar</button>':'com aviso'}</span></div>
 <div class="prow"><span>Banco (Pluggy)</span><span>${B.at?'sincronizado '+relTime(B.at):'ainda não sincronizado'}</span></div>
 <div class="prow"><span>Conta</span><span>${esc((MV.me()||{}).email||'')}</span></div>
 <div class="btns">${MV.canInstall()?'<button type="button" class="btn" data-act="install">Instalar app</button>':''}<button type="button" class="btn" data-act="logout">Sair da conta</button><button type="button" class="btn" data-act="logoutall" title="Encerra a sessão no computador, no celular e em qualquer outro aparelho">Sair de todos os aparelhos</button></div>
 <div class="btns"><button type="button" class="btn" data-act="backup">${ic('bk')}Backup</button><button type="button" class="btn" data-act="import">${ic('imp')}Importar extrato</button>${hasEx()?'<button type="button" class="btn danger" data-act="clearex">Apagar exemplos</button>':''}<span class="sp"></span><button type="button" class="btn pri" data-act="close">Fechar</button></div>`,'Mascote e ajustes');
}
export function shrink(f){return new Promise((res,rej)=>{const u=URL.createObjectURL(f),img=new Image();img.onload=()=>{const Z=320,c=document.createElement('canvas');c.width=Z;c.height=Z;const x=c.getContext('2d'),s=Math.max(Z/img.width,Z/img.height),w=img.width*s,h=img.height*s;x.drawImage(img,(Z-w)/2,h>Z?-(h-Z)*.06:(Z-h)/2,w,h);URL.revokeObjectURL(u);let d=c.toDataURL('image/webp',.84);if(!d.startsWith('data:image/webp'))d=c.toDataURL('image/png');res(d)};img.onerror=()=>{URL.revokeObjectURL(u);rej()};img.src=u})}



// o que este arquivo executa ao abrir o app, na ordem original (chamado pelo main.js)
export function __init_dialogos() {

}
