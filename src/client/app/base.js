// Minha Vida · base. Gerado a partir do app de arquivo único; veja docs/ARQUITETURA.md.

export const $=s=>document.querySelector(s);
export const esc=v=>String(v??'').replace(/[&<>"']/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
export const pad=n=>String(n).padStart(2,'0');
export const ymd=d=>`${d.getFullYear()}-${pad(d.getMonth()+1)}-${pad(d.getDate())}`;
export const parse=s=>{const[y,m,d]=String(s).split('-').map(Number);return new Date(y,(m||1)-1,d||1)};
export const addDays=(s,n)=>{const d=parse(s);d.setDate(d.getDate()+n);return ymd(d)};
export const today=()=>ymd(new Date());
export const ym=s=>String(s).slice(0,7);
export const uid=()=>Date.now().toString(36)+Math.random().toString(36).slice(2,7);
const BRL=new Intl.NumberFormat('pt-BR',{style:'currency',currency:'BRL'});
export let HIDE=false;/* (vai para __init_base) */
export const brl=v=>HIDE?'R$ •••••':BRL.format(+v||0);
export const MES=['janeiro','fevereiro','março','abril','maio','junho','julho','agosto','setembro','outubro','novembro','dezembro'];
export const SEM=['domingo','segunda','terça','quarta','quinta','sexta','sábado'];
export const fdate=s=>{const d=parse(s);return `${d.getDate()} ${MES[d.getMonth()].slice(0,3)}`};
export const rel=s=>{const t=today();if(s===t)return 'hoje';if(s===addDays(t,1))return 'amanhã';if(s===addDays(t,-1))return 'ontem';return fdate(s)};
export const daysTo=s=>Math.round((parse(s)-parse(today()))/864e5);
export const pl=(n,s,p)=>n===1?s:(p||s+'s');
export const norm=s=>String(s||'').toLowerCase().normalize('NFD').replace(/[̀-ͯ]/g,'');
export const CATS=['Moradia','Mercado','Restaurantes','Transporte','Saúde','Lazer','Compras','Educação','Assinaturas','Contas','Salário','Freelance','Bônus e 13º','Transferências','Outros'];
export const TRANSF='Transferências';
export const MODS=['notes','events','tasks','tx','bills','habits','decks','cards','revlog','hist','zzz'];
export const CORE=['notes','events','tasks','tx','bills','habits'];
export let reduce;



export function __set_HIDE(v) { return (HIDE = v); }

// o que este arquivo executa ao abrir o app, na ordem original (chamado pelo main.js)
export function __init_base() {
 try{HIDE=localStorage.getItem('minhavida.hide')==='1'}catch(e){}
 reduce = matchMedia('(prefers-reduced-motion: reduce)');
}
