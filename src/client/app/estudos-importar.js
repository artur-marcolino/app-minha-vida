// Minha Vida · estudos-importar. Gerado a partir do app de arquivo único; veja docs/ARQUITETURA.md.
import { $, esc, norm, pl, uid } from './base.js';
import { ic, S, ui } from './identidade.js';
import { save } from './armazenamento.js';
import { route } from './ajudantes.js';
import { CZ1, czN, nCards, plain, trunc, TYL } from './estudos-fsrs.js';
import { render } from './zzz.js';
import { closeLayer, goHash, sheet, toast } from './dialogos.js';

/* ---------- importar: um card por linha, "pergunta ; resposta" ---------- */
export const STPL=`# Modelo para importar cards no Minha Vida
# Um card por linha: frente ; verso ; etiquetas (as etiquetas são opcionais)
# Também vale separar com | ou com tab. Linhas que começam com # são ignoradas.
Capital da França ; Paris ; geografia
to look forward to ; estar ansioso por ; inglês
Quem escreveu Dom Casmurro? ; Machado de Assis ; literatura
# Para esconder uma parte do texto, use {{c1::...}} (vira um card de omissão):
O coração humano tem {{c1::quatro}} cavidades
`;
function sRows(s,sep,quoted){
 if(!quoted)return s.split('\n').map(l=>sep?l.split(sep):[l]);
 const rows=[];let row=[],f='',i=0,q=false,start=true;
 while(i<s.length){const ch=s[i];
  if(q){if(ch==='"'){if(s[i+1]==='"'){f+='"';i+=2;continue}q=false;i++;continue}f+=ch;i++;continue}
  if(start&&ch==='"'&&!f.trim()){q=true;start=false;f='';i++;continue}
  if(sep&&s.startsWith(sep,i)){row.push(f);f='';i+=sep.length;start=true;continue}
  if(ch==='\n'){row.push(f);rows.push(row);row=[];f='';i++;start=true;continue}
  f+=ch;i++;if(ch!==' ')start=false;
 }
 if(f||row.length){row.push(f);rows.push(row)}
 return rows;
}
const h2t=s=>{try{return (new DOMParser().parseFromString(String(s).replace(/<br\s*\/?>/gi,'\n').replace(/<\/(div|p|li)>/gi,'\n'),'text/html').body.textContent||'').replace(/\n{3,}/g,'\n\n').trim()}catch(e){return String(s)}};
function sParse(txt,csv){
 txt=String(txt||'').replace(/^﻿/,'').replace(/\r\n?/g,'\n');
 const lines=txt.split('\n');let i=0,sep=null,html=false,hdr=false,tagc=0;
 const SEPS={tab:'\t',semicolon:';',comma:',',pipe:'|',space:' ',colon:':'};
 for(;i<lines.length;i++){const m=/^#([a-z ]+):(.*)$/i.exec(lines[i].trim());if(!m){if(lines[i].trim().startsWith('#')||!lines[i].trim())continue;break}
  const k=m[1].trim().toLowerCase(),v=m[2].trim();hdr=true;
  if(k==='separator')sep=SEPS[v.toLowerCase()]||(v.length===1?v:null);else if(k==='html')html=v==='true';else if(k==='tags column')tagc=parseInt(v)||0}
 const rest=lines.slice(i).join('\n');
 let C=null;
 if(!sep){const sample=rest.split('\n').filter(l=>l.trim()&&!l.trim().startsWith('#')).slice(0,80);C=['\t',';','|',' = ',' - ',' – '].concat(csv?[',']:[]);
  let best=0;for(const c of C){const n=sample.filter(l=>l.includes(c)).length;if(n>best){best=n;sep=c}}}
 /* sem cabeçalho, cada linha usa o separador que tiver: dá para misturar ; e | no mesmo texto */
 /* planilha com cabeçalho (pergunta, resposta…): a primeira linha não vira card */
 const HF=/^(pergunta|frente|front|question|termo|palavra|word|term)s?$/,HB=/^(resposta|verso|back|answer|significado|traducao|definicao|meaning|definition)s?$/;
 const rows=C&&sep&&sep!==','?rest.split('\n').map(l=>{const k=l.includes(sep)?sep:C.find(c=>c!==','&&l.includes(c));return k?l.split(k):[l]}):sRows(rest,sep,hdr||sep===',');const items=[],bad=[];
 rows.forEach((r,ri)=>{
  let fs=r.map(x=>html?h2t(x):x.replace(/\[sound:[^\]]*\]/g,'')).map(x=>x.trim());
  if(!fs.some(Boolean)||fs[0].startsWith('#'))return;
  if(ri===0&&fs.length>1&&HF.test(norm(fs[0]))&&HB.test(norm(fs[1])))return;
  let tags=[];if(tagc&&fs[tagc-1]!=null){tags=fs[tagc-1].split(/\s+/).filter(Boolean);fs.splice(tagc-1,1)}
  const [f,b='',tg='']=fs;
  if(!tagc&&tg)tags=tg.split(/[\s,]+/).filter(Boolean);
  tags=tags.map(x=>x.replace(/^#/,'').slice(0,30)).slice(0,12);
  if(CZ1.test(f))items.push({t:'c',f,b,tags});
  else if(f&&b)items.push({t:'',f,b,tags});
  else bad.push(ri+1+i);
 });
 return {items,bad,sep};
}
export function sImport(deck){
 if(!S.decks.length&&deck)deck='';
 const ds=S.decks.slice().sort((a,b)=>a.name.localeCompare(b.name,'pt-BR',{sensitivity:'base'}));
 ui.impcsv=false;
 $('#layer').innerHTML=sheet(`<h2>Importar cards</h2>
 <p class="meta" style="margin:0">Um card por linha, com a <b>pergunta ; resposta</b>. Também vale separar com <b>|</b> ou tab. Uma terceira coluna, se houver, vira etiquetas.</p>
 <pre class="iex">Capital da França ; Paris
to look forward to ; estar ansioso por
O coração tem {{c1::quatro}} cavidades</pre>
 <p class="meta" style="margin:-4px 0 0">Linhas com {{c1::…}} viram cards de omissão. Arquivos exportados do Anki como “Notas em texto simples (.txt)” também funcionam.</p>
 <div class="btns" style="margin:0"><label class="btn sm" for="simpf">${ic('imp')}Escolher arquivo</label><input type="file" id="simpf" accept=".txt,.csv,.tsv,text/plain,text/csv,text/tab-separated-values" style="position:absolute;opacity:0;width:1px;height:1px"><button type="button" class="btn sm" data-act="simptpl">Baixar modelo</button></div>
 <label for="simpt">Ou cole aqui<textarea id="simpt" rows="7" placeholder="pergunta ; resposta" spellcheck="false"></textarea></label>
 <div class="hrow2"><label for="simpd">Baralho<select id="simpd"><option value="__new">Criar um baralho novo</option>${ds.map(d=>`<option value="${d.id}"${d.id===deck?' selected':''}>${esc(d.name)}</option>`).join('')}</select></label><label for="simpn" class="simpn">Nome do baralho novo<input id="simpn" type="text" value="Importados" maxlength="60" autocomplete="off"></label></div>
 <fieldset><legend>Cards de pergunta e resposta</legend><div class="seg"><label><input type="radio" name="simpm" value="b" checked>Só de ida</label><label><input type="radio" name="simpm" value="r">Ida e volta</label><label><input type="radio" name="simpm" value="y">Digitar</label></div></fieldset>
 <div id="simpv" class="ipv" aria-live="polite"><p>Cole o texto ou escolha um arquivo para ver a prévia.</p></div>
 <p class="hhint">Dica: peça a uma IA “crie 20 cards sobre [assunto] no formato pergunta ; resposta, um por linha” e cole aqui.</p>
 <div class="btns"><span class="sp"></span><button type="button" class="btn" data-act="close">Cancelar</button><button type="button" class="btn pri" data-act="simpgo">Importar</button></div>`,'Importar cards','div','','wide');
}
export let impT;
export function sImpPv(){
 const box=$('#simpv'),ta=$('#simpt');if(!box||!ta)return;
 if(!ta.value.trim()){box.innerHTML='<p>Cole o texto ou escolha um arquivo para ver a prévia.</p>';return}
 const P=sParse(ta.value,ui.impcsv),mv=(document.querySelector('input[name=simpm]:checked')||{}).value,mode=mv==='r'||mv==='y'?mv:'b',dk=($('#simpd')||{}).value;
 const have=dk&&dk!=='__new'?new Set(S.cards.filter(n=>n.deck===dk).map(n=>norm(plain(n.f)))):new Set();
 const dup=P.items.filter(x=>have.has(norm(plain(x.f)))).length,ok=P.items.length-dup,cards=P.items.reduce((s,x)=>have.has(norm(plain(x.f)))?s:s+(x.t==='c'?Math.max(1,czN(x.f).length):mode==='r'?2:1),0);
 box.innerHTML=`<p>${ok?`<b>${ok}</b> ${pl(ok,'nota pronta','notas prontas')} (${cards} ${pl(cards,'card')})`:'<b>Nada para importar ainda.</b> Confira se cada linha tem pergunta e resposta separadas por ; ou |.'}${dup?` · ${dup} ${pl(dup,'já existe','já existem')} no baralho e ${pl(dup,'vai ser ignorada','vão ser ignoradas')}`:''}${P.bad.length?` · ${P.bad.length} ${pl(P.bad.length,'linha sem resposta','linhas sem resposta')} (${P.bad.slice(0,6).join(', ')}${P.bad.length>6?'…':''})`:''}</p>
 ${P.items.slice(0,4).map(x=>`<div class="ipr"><span>${esc(trunc(plain(x.f),80))}</span><span>${esc(trunc(plain(x.b),80))||'—'}</span><span class="chip">${x.t==='c'?'Omissão':TYL[mode]}</span></div>`).join('')}${P.items.length>4?`<p class="meta">e mais ${P.items.length-4}…</p>`:''}`;
}
export function sImpGo(){
 const ta=$('#simpt');if(!ta)return;
 const P=sParse(ta.value,ui.impcsv);if(!P.items.length){toast('Nada para importar: cada linha precisa de pergunta ; resposta');return}
 let dk=$('#simpd').value,created=null;
 if(dk==='__new'||!S.decks.some(d=>d.id===dk)){const name=($('#simpn').value||'').trim().replace(/\s+/g,' ').slice(0,60)||'Importados';let d=S.decks.find(x=>norm(x.name)===norm(name));if(!d){d={id:uid(),name,icon:'',color:'mint',desc:'',opt:{},cr:Date.now()};S.decks.push(d);created=d}dk=d.id}
 const mv=(document.querySelector('input[name=simpm]:checked')||{}).value,mode=mv==='r'||mv==='y'?mv:'b';
 const have=new Set(S.cards.filter(n=>n.deck===dk).map(n=>norm(plain(n.f)))),add=[],now=Date.now();let dup=0;
 P.items.forEach((x,i)=>{const k=norm(plain(x.f));if(have.has(k)){dup++;return}have.add(k);add.push(nCards({id:uid()+i.toString(36),deck:dk,t:x.t==='c'?'c':mode,f:x.f.slice(0,4000),b:x.b.slice(0,4000),tags:x.tags,cr:now+i}))});
 S.cards.push(...add);save('cards');if(created)save('decks');
 ui.est='hub';if(route()!=='estudos')goHash('estudos');else{closeLayer();render()}
 const dn=(S.decks.find(d=>d.id===dk)||{}).name||'';
 toast(`${add.length} ${pl(add.length,'nota importada','notas importadas')} em ${dn}${dup?` (${dup} ${pl(dup,'repetida ignorada','repetidas ignoradas')})`:''}`,()=>{const ids=new Set(add.map(n=>n.id));S.cards=S.cards.filter(n=>!ids.has(n.id));save('cards');if(created){S.decks=S.decks.filter(d=>d!==created);save('decks')}render()});
}
export function sImpFile(fl){
 if(!fl)return;
 if(/\.(apkg|colpkg)$/i.test(fl.name)){toast('Arquivos .apkg ainda não abrem aqui. No Anki, exporte como “Notas em texto simples (.txt)” e importe esse arquivo.');return}
 if(fl.size>5e6){toast('Arquivo grande demais (máximo 5 MB)');return}
 fl.text().then(t=>{const ta=$('#simpt');if(!ta)return;ta.value=t;ui.impcsv=/\.csv$/i.test(fl.name);const nm=$('#simpn');if(nm&&!nm.dataset.touched)nm.value=fl.name.replace(/\.[^.]+$/,'').replace(/[_-]+/g,' ').slice(0,60)||'Importados';sImpPv()}).catch(()=>toast('Não consegui ler esse arquivo'));
}



export function __set_impT(v) { return (impT = v); }

// o que este arquivo executa ao abrir o app, na ordem original (chamado pelo main.js)
export function __init_estudos_importar() {

}
