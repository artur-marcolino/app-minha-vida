// Minha Vida · banco. Gerado a partir do app de arquivo único; veja docs/ARQUITETURA.md.
import { MV } from '../api.js';
import { fdate, today, ymd } from './base.js';
import { backend, S } from './identidade.js';
import { connect, save } from './armazenamento.js';
import { route } from './ajudantes.js';
import { render } from './zzz.js';
import { toast } from './dialogos.js';

/* ---------- Banco: Open Finance pela Pluggy, pelo seu servidor (somente leitura) ---------- */
export const PKEY='minhavida.bank';
export let B={acc:[],con:[],at:0,last:'',skip:[],inv:[],bills:[],v:0,err:''},Pb={st:'idle',msg:''};
/* (vai para __init_banco) */
/* (vai para __init_banco) */
/* doc 'bank' gravado pelo servidor: contas (items), conexões, investimentos, faturas, quando e se deu erro */
export function bankFrom(d){const A=k=>Array.isArray(d[k])?d[k]:[];return{acc:A('items'),con:A('con'),at:+d.at||0,last:String(d.last||''),skip:A('skip').filter(k=>typeof k==='string'),inv:A('inv'),bills:A('bills'),v:+d.v||0,err:String(d.err||'').slice(0,200)}}
export function pSkip(keys,on){const s=new Set(B.skip);keys.forEach(k=>{if(k&&k.startsWith('p:')){if(on)s.add(k);else s.delete(k)}});B.skip=[...s].slice(-3000);bankSave()}
function bankSave(){try{localStorage.setItem(PKEY,JSON.stringify(B))}catch(e){}
 if(!backend)return;const d={items:B.acc,con:B.con,at:B.at,last:B.last,skip:B.skip};if(B.v){d.inv=B.inv;d.bills=B.bills;d.v=B.v;d.err=B.err}
 backend.col.doc('bank').set(d).catch(()=>{})}
const PDENY={not_configured:'O banco ainda não foi configurado no servidor.',offline:'Sem internet agora. Tente de novo quando voltar.'};
function pErr(e){const c=e&&e.code;if(PDENY[c])return PDENY[c];if(c==='tool_error')return String(e.message||'A Pluggy recusou.').slice(0,180);return 'Não consegui falar com o servidor da Pluggy agora.'}
export const pSync=manual=>pSyncServer(manual);
/* Quem busca o banco é o servidor (sozinho a cada 4 h, quando a Pluggy avisa, ou quando você pede);
   as regras de categoria e as transferências entre contas também ficam lá (src/bank.js). */
async function pSyncServer(manual){
 if(Pb.st==='sync')return;
 Pb.st='sync';Pb.msg='';if(route()==='financas')render();
 try{
  const r=await MV.bankSync();
  await connect();
  Pb.st='ok';
  const add=Array.isArray(r.added)?r.added:[];
  if(r.busy){if(manual)toast('O servidor já está buscando seu banco. Já já aparece.')}
  else if(add.length)toast(add.length+(add.length===1?' lançamento novo':' lançamentos novos')+' do banco',()=>{const ks=new Set(add);S.tx=S.tx.filter(x=>!ks.has(x.imp));save('tx');pSkip([...ks],true);render()});
  else if(manual)toast(r.skipped?'Banco em dia: buscado agora há pouco':'Banco em dia: nada novo');
 }catch(e){Pb.st='err';Pb.msg=pErr(e)}
 if(['financas','hoje'].includes(route()))render();
}
export function relTime(ts){if(!ts)return '';const m=Math.round((Date.now()-ts)/6e4);if(m<1)return 'agora';if(m<60)return `há ${m} min`;const h=Math.round(m/60);if(h<24)return `há ${h} h`;return new Date(ts).toLocaleDateString('pt-BR',{day:'2-digit',month:'2-digit'})}
export function bankTotals(){let c=0,k=0,i=0;for(const a of B.acc){if(a.saldo==null)continue;if(a.tipo==='cartao')k+=+a.saldo;else c+=+a.saldo}for(const x of B.inv)i+=+x.valor||0;return{c,k,i,p:c+i-k}}
export const up1=s=>s.charAt(0).toUpperCase()+s.slice(1);
export const nextDue=s=>{if(!/^\d{4}-\d{2}-\d{2}$/.test(s||''))return '';const t=today(),[y,m,d]=s.split('-').map(Number);let i=0,r=s;while(r<t&&i<24){i++;r=ymd(new Date(y,m-1+i,Math.min(d,28)))}return r};
export const fdy=s=>fdate(s)+(s.slice(0,4)!==today().slice(0,4)?' '+s.slice(0,4):'');


export function __set_B(v) { return (B = v); }

// o que este arquivo executa ao abrir o app, na ordem original (chamado pelo main.js)
export function __init_banco() {
 try{const r=JSON.parse(localStorage.getItem(PKEY)||'null');if(r&&Array.isArray(r.acc))B=Object.assign(B,r)}catch(e){}
 ['skip','inv','bills','con'].forEach(k=>{if(!Array.isArray(B[k]))B[k]=[]});
}
