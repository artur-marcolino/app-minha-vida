// Estela · identidade. Veja docs/ARQUITETURA.md.
import { $, esc, MODS, today, ym } from './base.js';
import { toast } from './dialogos.js';
import estelaAvatarUrl from '../estela/estela-avatar.webp';
import { marca, TRACO_ESTELA } from './marca.js';
import { pxDeIc } from './k98-icones.js';
import { rami } from './k98-rami.js';

export { estelaAvatarUrl, marca, TRACO_ESTELA };

/* ---------- identity: the four-pointed star, icons and Estela ---------- */
export const sp=(x,y,r,fa=.1,fb=.32)=>{const a=r*fa,b=r*fb;return `M${x} ${y-r}C${x+a} ${y-b} ${x+b} ${y-a} ${x+r} ${y}C${x+b} ${y+a} ${x+a} ${y+b} ${x} ${y+r}C${x-a} ${y+b} ${x-b} ${y+a} ${x-r} ${y}C${x-b} ${y-a} ${x-a} ${y-b} ${x} ${y-r}Z`};
const P={
 hoje:'<path d="M4.5 10.5L12 4l7.5 6.5V19a1.5 1.5 0 0 1-1.5 1.5h-4v-5.5h-4v5.5H6A1.5 1.5 0 0 1 4.5 19z"/>',
 grade:'<rect x="4" y="4" width="6.5" height="6.5" rx="1.8"/><rect x="13.5" y="4" width="6.5" height="6.5" rx="1.8"/><rect x="4" y="13.5" width="6.5" height="6.5" rx="1.8"/><rect x="13.5" y="13.5" width="6.5" height="6.5" rx="1.8"/>',
 agenda:'<rect x="3.5" y="5" width="17" height="15.5" rx="3"/><path d="M3.5 10h17M8 3v4M16 3v4"/>',
 tarefas:'<circle cx="12" cy="12" r="8.5"/><path d="M8.5 12.2l2.4 2.4 4.8-5"/>',
 notas:'<path d="M6.5 3.5h8l3.5 3.5v13.5h-11.5z"/><path d="M14 3.5v4h4M9.5 12.5h5M9.5 16h3.5"/>',
 financas:'<rect x="3" y="6" width="18" height="13" rx="3"/><path d="M3 10.5h18M7 15h3.5"/>',
 habitos:'<path d="M5 19.5V13M10 19.5V8M15 19.5v-4.5M20 19.5V5"/>',
 estudos:`<path d="M4.5 7.5v10.5a3 3 0 0 0 3 3h9"/><rect x="8" y="3" width="12.5" height="15" rx="2.5"/><path d="${sp(14.25,10.5,3.6,.16,.4)}"/>`,
 zzz:'<polygon points="12 2.8 20 7.4 20 16.6 12 21.2 4 16.6 4 7.4"/><path d="M8.5 8.5h7l-7 7h7"/>',
 hermes:`<path d="M4 11.5a7.5 7.5 0 0 1 7.5-7.5h1A7.5 7.5 0 0 1 20 11.5v.5a7.5 7.5 0 0 1-7.5 7.5H9l-4.5 2 1-4.2A7.4 7.4 0 0 1 4 11.5z"/><path d="${sp(12,11.5,3.2,.16,.4)}"/>`,
 send:'<path d="M20.5 3.5L10 14M20.5 3.5l-6.5 17-4-6.5-6.5-4z"/>',
 stop:'<rect x="6.5" y="6.5" width="11" height="11" rx="2.5"/>',
 print:'<path d="M7 8.5V4h10v4.5"/><rect x="4" y="8.5" width="16" height="8" rx="2"/><path d="M7.5 14h9v6h-9z"/>',
 bolt:'<path d="M13 2.5L5.5 13h5.8L11 21.5 18.5 11h-5.8z"/>',
 team:'<circle cx="9" cy="8.5" r="3"/><path d="M3.5 18.5a5.5 5.5 0 0 1 11 0"/><circle cx="16.5" cy="9.5" r="2.4"/><path d="M15.5 18.5h5a4 4 0 0 0-4-4"/>',
 x:'<path d="M6 6l12 12M18 6L6 18"/>',undo:'<path d="M9 14L4.5 9.5 9 5"/><path d="M4.5 9.5H15a4.5 4.5 0 0 1 0 9h-3"/>',
 sound:'<path d="M4 9.5h3.5L12 5.5v13l-4.5-4H4z"/><path d="M15.5 9a4 4 0 0 1 0 6M18 6.5a7.5 7.5 0 0 1 0 11"/>',
 edit:'<path d="M4 20h4l10.5-10.5a2.8 2.8 0 0 0-4-4L4 16z"/><path d="M13.5 6.5l4 4"/>',kbd:'<rect x="2.5" y="6.5" width="19" height="11" rx="2.5"/><path d="M6.5 10.5h.5M10 10.5h.5M13.5 10.5h.5M17 10.5h.5M7.5 14h9"/>',info:'<circle cx="12" cy="12" r="8.5"/><path d="M12 11v5.5M12 7.8v.2"/>',
 eye:'<path d="M2.5 12S6 5.5 12 5.5 21.5 12 21.5 12 18 18.5 12 18.5 2.5 12 2.5 12z"/><circle cx="12" cy="12" r="3"/>',
 eyeoff:'<path d="M3 3l18 18M10.6 6.1A9.6 9.6 0 0 1 12 6c6 0 9.5 6 9.5 6a17 17 0 0 1-3.2 3.9M6.6 7.6C4 9.4 2.5 12 2.5 12S6 18 12 18c1.6 0 3-.4 4.3-1.1M9.9 9.9a3 3 0 0 0 4.2 4.2"/>',
 trend:'<path d="M3 17l6-6 4 4 8-8M15 7h6v6"/>',
 mais:'<circle cx="6" cy="12" r="1.3"/><circle cx="12" cy="12" r="1.3"/><circle cx="18" cy="12" r="1.3"/>',
 plus:'<path d="M12 5v14M5 12h14"/>',search:'<circle cx="11" cy="11" r="7"/><path d="M20 20l-3.5-3.5"/>',
 sync:'<path d="M20 11a8 8 0 0 0-14.5-4.5L4 8M4 13a8 8 0 0 0 14.5 4.5L20 16"/><path d="M4 4v4h4M20 20v-4h-4"/>',
 bank:'<path d="M3 10l9-5.5 9 5.5M5 10v8M9.5 10v8M14.5 10v8M19 10v8M3 20h18"/>',card:'<rect x="3" y="5.5" width="18" height="13" rx="2.5"/><path d="M3 10h18"/>',
 imp:'<path d="M12 4v11M7.5 10.5L12 15l4.5-4.5M5 19.5h14"/>',bk:'<path d="M5 5h14v14H5z"/><path d="M9 5v5h6V5"/>',
 ajustes:'<circle cx="12" cy="12" r="3"/><path d="M19.4 15a1.65 1.65 0 0 0 .33 1.82l.06.06a2 2 0 1 1-2.83 2.83l-.06-.06a1.65 1.65 0 0 0-1.82-.33 1.65 1.65 0 0 0-1 1.51V21a2 2 0 1 1-4 0v-.09a1.65 1.65 0 0 0-1-1.51 1.65 1.65 0 0 0-1.82.33l-.06.06a2 2 0 1 1-2.83-2.83l.06-.06a1.65 1.65 0 0 0 .33-1.82 1.65 1.65 0 0 0-1.51-1H3a2 2 0 1 1 0-4h.09a1.65 1.65 0 0 0 1.51-1 1.65 1.65 0 0 0-.33-1.82l-.06-.06a2 2 0 1 1 2.83-2.83l.06.06a1.65 1.65 0 0 0 1.82.33h.01a1.65 1.65 0 0 0 1-1.51V3a2 2 0 1 1 4 0v.09a1.65 1.65 0 0 0 1 1.51 1.65 1.65 0 0 0 1.82-.33l.06-.06a2 2 0 1 1 2.83 2.83l-.06.06a1.65 1.65 0 0 0-.33 1.82v.01a1.65 1.65 0 0 0 1.51 1H21a2 2 0 1 1 0 4h-.09a1.65 1.65 0 0 0-1.51 1z"/>',
 logout:'<path d="M9 4.5H5.5a2 2 0 0 0-2 2v11a2 2 0 0 0 2 2H9M15.5 16l4-4-4-4M19.5 12H9.5"/>',
 trash:'<path d="M5 7h14M9 7V4.5h6V7M6.5 7l1 13h9l1-13M10 11v5.5M14 11v5.5"/>',
 left:'<path d="M14.5 6l-6 6 6 6"/>',right:'<path d="M9.5 6l6 6-6 6"/>',down:'<path d="M6 9l6 6 6-6"/>',bill:'<path d="M6.5 3.5h11v17l-2.75-1.8-2.75 1.8-2.75-1.8-2.75 1.8z"/><path d="M9.5 8.5h5M9.5 12h5"/>',menu:'<path d="M4 7h16M4 12h16M4 17h16"/>'};
// KŌBŌ 98: ícone em pixel quando há equivalente (k98-icones.js); senão o traço antigo.
export const ic=(k,c='')=>k==='hermes'?rami('neutra',20,c,'Rami'):pxDeIc(k,c)||`<svg viewBox="0 0 24 24" class="${c}" aria-hidden="true">${P[k]||''}</svg>`;
const BODY=sp(60,60,54,.28,.5);
// KŌBŌ 98: o mascote é a Rami em pixel art; o humor antigo vira uma expressão dela.
const HUMOR_RAMI={happy:'feliz',proud:'comemorando',worried:'confusa',sleepy:'dormindo'};
export function estela(mood='happy',size=96){return rami(HUMOR_RAMI[mood]||'neutra',Math.max(32,Math.round(size/32)*32),'bob')}
export function estelaAntiga(mood='happy',size=96){
 const eyes=mood==='proud'?'<path d="M46.5 59.5q4.5-5.5 9 0" stroke="#d9a63a"/><path d="M64.5 59.5q4.5-5.5 9 0" stroke="#4f9bf0"/>'
  :mood==='sleepy'?'<path d="M46.5 59h9M64.5 59h9" stroke="#3a4682"/>'
  :'<ellipse cx="51" cy="58" rx="4.6" ry="5.8" fill="#e8b84a"/><ellipse cx="69" cy="58" rx="4.6" ry="5.8" fill="#64aef7"/><ellipse cx="51" cy="58.8" rx="2.4" ry="3.4" fill="#5a3d0c"/><ellipse cx="69" cy="58.8" rx="2.4" ry="3.4" fill="#16336e"/><circle cx="52.6" cy="56" r="1.6" fill="#fff"/><circle cx="70.6" cy="56" r="1.6" fill="#fff"/>';
 const mouth=mood==='proud'?'<path d="M54.5 66.5q5.5 6.5 11 0z" fill="#3a2350" stroke="#3a2350" stroke-width="1.2"/>':mood==='worried'?'<ellipse cx="60" cy="68.5" rx="2.2" ry="2.6" fill="#3a2350"/>':mood==='sleepy'?'<path d="M57 68q3 1.6 6 0" stroke="#3a4682"/>':'<path d="M55.5 66.5q4.5 4.5 9 0" stroke="#3a2350"/>';
 const extra=mood==='worried'?'<path d="M45.5 51.5q4-3.2 8-1.6M74.5 51.5q-4-3.2-8-1.6" stroke="#3a4682"/><path d="M82 44c2.2 3.2 3.2 5.4 0 7-3.2-1.6-2.2-3.8 0-7z" fill="#9fd0ff"/>'
  :mood==='proud'?`<path d="${sp(22,30,6)}" fill="#e4c07a"/><path d="${sp(100,24,4.5)}" fill="#dfe5f6"/><path d="${sp(16,84,3.5)}" fill="#7fb2ff"/>`
  :mood==='sleepy'?'<path d="M84 30h7l-7 7h7" stroke="#aab6ec" stroke-width="2"/>':'';
 return `<svg class="estela m-${mood}" viewBox="0 0 120 120" width="${size}" height="${size}" aria-hidden="true"><circle cx="60" cy="62" r="54" fill="url(#eg-glow)"/><path d="M104.5 15V104" stroke="#d6a54c" stroke-width="3.2" stroke-linecap="round"/><path d="M103 16.5H80.5l6.5 9.5-6.5 9.5H103z" fill="url(#eg-cape)" stroke="#e4c07a" stroke-width="1.3" stroke-linejoin="round"/><path d="${sp(93.5,26,5)}" fill="#dfe5f6"/><path d="${sp(104.5,11,5.5)}" fill="url(#eg-gold)"/><path d="${BODY}" fill="url(#eg-body)"/><path d="${BODY}" fill="url(#eg-shade)"/><path d="${BODY}" fill="none" stroke="#fff" stroke-opacity=".75"/><ellipse cx="44.5" cy="66" rx="4" ry="2.4" fill="#ff8fab" opacity=".55"/><ellipse cx="75.5" cy="66" rx="4" ry="2.4" fill="#ff8fab" opacity=".55"/><g stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round" fill="none">${eyes}${mouth}${extra}</g><path d="${sp(60,83,4.2)}" fill="url(#eg-gold)"/></svg>`;
}
export const mascot=(mood,size)=>PREF.img?`<img class="mimg" src="${esc(PREF.img)}" width="${size}" height="${size}" alt="" style="border-radius:${Math.round(size*.28)}px">`:estela(mood,size);
export const empty=(txt,mood='happy')=>`<div class="empty">${mascot(mood,56)}<span>${txt}</span></div>`;
/* (vai para __init_identidade) */
/* (vai para __init_identidade) */

export const ROUTES=[['hoje','Hoje','royal','#5a6cff'],['hermes','Rami','violet','#a87dff'],['agenda','Agenda','azure','#4f9dff'],['tarefas','Tarefas','crimson','#ff5a6e'],['notas','Notas','lav','#8d9de6'],['financas','Finanças','gold','#d9ad5c'],['habitos','Hábitos','cyan','#3fc6dc'],['estudos','Estudos','mint','#56dcab'],['zzz','ZZZ','amber','#f28c38']];
export const TABS=['hoje','agenda','hermes','tarefas','mais'];

export let S={notes:[],events:[],tasks:[],tx:[],bills:[],habits:[],decks:[],cards:[],revlog:[],hist:[],zzz:[],ngroups:[]};
/* módulos novos (estudos) chegam vazios em dados e backups antigos */
export function fixS(){for(const m of MODS)if(!Array.isArray(S[m]))S[m]=[];cleanS()}
/* Dados vindos de backup, de outro aparelho ou do armazenamento local entram em atributos HTML (data-id, style).
   Ids e referências só podem ter caracteres seguros; cor só vale se for da paleta. Assim um backup adulterado
   não consegue injetar código na página. */
const SAFEID=/^[\w.:@|+-]{1,200}$/;
const safeId=v=>typeof v==='number'?String(v):typeof v!=='string'?v:SAFEID.test(v)?v:v.replace(/[^\w.:@|+-]/g,'_').slice(0,200)||'_';
export function cleanItems(a){if(!Array.isArray(a))return [];return a.filter(x=>x&&typeof x==='object'&&!Array.isArray(x)).map(x=>{for(const k of ['id','deck','grp','k'])if(k in x&&x[k]!=null)x[k]=safeId(x[k]);if('color' in x&&!GCOL.some(c=>c[0]===x.color))delete x.color;return x})}
export function cleanS(){for(const m of MODS)S[m]=cleanItems(S[m])}
export let ui={cal:ym(today()),sel:today(),fin:ym(today()),tf:'pend',tkFeitas:false,finPagas:false,finPat:false,note:null,q:'',txAll:false,ng:'all',agMes:false,agAnos:false,hModo:'dia',hDia:null};
/* (vai para __init_identidade) */
/* grupos de notas: ficam no documento das notas ({items, groups}); cada nota guarda o id do grupo em grp */
export const GCOL=[['lav','Lavanda'],['azure','Azul'],['cyan','Ciano'],['mint','Verde'],['gold','Dourado'],['crimson','Vermelho'],['royal','Anil']];
export function fixNG(){if(!Array.isArray(S.ngroups))S.ngroups=[];S.ngroups=S.ngroups.filter(g=>g&&typeof g.id==='string'&&typeof g.name==='string'&&g.name.trim());S.ngroups.forEach(g=>{if(!GCOL.some(c=>c[0]===g.color))g.color='lav'})}
export const ngOf=n=>n&&n.grp?S.ngroups.find(g=>g.id===n.grp)||null:null;
export const ngSorted=()=>S.ngroups.slice().sort((a,b)=>a.name.localeCompare(b.name,'pt-BR',{sensitivity:'base'}));
export const gdot=c=>`<i class="gdot" style="--c:var(--${c})"></i>`;
export const setNG=v=>{ui.ng=v;try{localStorage.setItem('minhavida.ng',v)}catch(e){}};
export let backend=null;
export let PREF={img:''};
/* (vai para __init_identidade) */
export function prefSave(){try{localStorage.setItem('minhavida.prefs',JSON.stringify(PREF))}catch(e){}if(backend)backend.col.doc('prefs').set({img:PREF.img,at:Date.now()}).catch(()=>toast('Não consegui salvar a imagem na conta; ficou neste aparelho'))}



export function __set_S(v) { return (S = v); }
export function __set_backend(v) { return (backend = v); }

// o que este arquivo executa ao abrir o app, na ordem original (chamado pelo main.js)
export function __init_identidade() {
 (function stars(){const st=$('#stars');if(!st)return;let s=7,r=()=>(s=s*16807%2147483647)/2147483647,h='';for(let i=0;i<46;i++){const z=r()<.15?9+r()*6:2.5+r()*4;h+=`<use href="#spk" x="${(r()*1000).toFixed(0)}" y="${(r()*700).toFixed(0)}" width="${z.toFixed(1)}" height="${z.toFixed(1)}" color="${r()<.2?'#e4c07a':'#c9d6ff'}" opacity="${(.15+r()*.45).toFixed(2)}"/>`}st.innerHTML=h})();
 const kbd=$('#kbd');if(kbd&&/Mac|iPhone|iPad/.test(navigator.platform||navigator.userAgent))kbd.textContent='⌘K';
 try{ui.ng=localStorage.getItem('minhavida.ng')||'all'}catch(e){}
 try{const r=JSON.parse(localStorage.getItem('minhavida.prefs')||'null');if(r&&typeof r.img==='string'&&/^data:image\/(png|jpeg|webp);base64,/.test(r.img))PREF.img=r.img}catch(e){}
}
