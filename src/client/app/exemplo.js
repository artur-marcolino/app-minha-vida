// Minha Vida · exemplo. Gerado a partir do app de arquivo único; veja docs/ARQUITETURA.md.
import { addDays, parse, today, uid, ym } from './base.js';

/* ---------- sample data, shown on first visit ---------- */
export function samples(){
 const t=today(),m=ym(t),D=n=>addDays(t,n);
 return {
  events:[{id:uid(),title:'Academia',date:t,time:'07:00',note:'Treino de pernas',ex:1},{id:uid(),title:'Reunião com o time',date:t,time:'10:30',note:'',ex:1},{id:uid(),title:'Dentista',date:t,time:'16:00',note:'Dr. Paulo, sala 304',ex:1},{id:uid(),title:'Jantar com a família',date:D(2),time:'20:00',note:'',ex:1},{id:uid(),title:'Aniversário da Ana',date:D(6),time:'',note:'Comprar presente',ex:1}],
  tasks:[{id:uid(),title:'Renovar a CNH',due:D(-1),prio:1,done:false,ex:1},{id:uid(),title:'Enviar relatório mensal',due:t,prio:1,done:false,ex:1},{id:uid(),title:'Comprar presente da Ana',due:D(4),prio:2,done:false,ex:1},{id:uid(),title:'Ler 20 páginas',due:t,prio:3,done:true,ex:1},{id:uid(),title:'Organizar o guarda-roupa',due:'',prio:3,done:false,ex:1}],
  notes:[{id:uid(),title:'Ideias para as férias',body:'- Chapada Diamantina em julho\n- Pesquisar passagens com antecedência\n- Orçamento: R$ 4.000',pinned:true,updated:Date.now(),ex:1},{id:uid(),title:'Lista do mercado',body:'Arroz, feijão, ovos, café, frutas, sabão em pó',pinned:false,updated:Date.now()-864e5,ex:1}],
  tx:[{id:uid(),type:'in',desc:'Salário',amount:5200,cat:'Salário',date:m+'-05',ex:1},{id:uid(),type:'out',desc:'Supermercado',amount:486.3,cat:'Mercado',date:D(-2),ex:1},{id:uid(),type:'out',desc:'Uber',amount:38.9,cat:'Transporte',date:D(-1),ex:1},{id:uid(),type:'out',desc:'Cinema',amount:64,cat:'Lazer',date:D(-3),ex:1},{id:uid(),type:'in',desc:'Projeto freelance',amount:900,cat:'Freelance',date:D(-4),ex:1}],
  bills:[{id:uid(),name:'Aluguel',amount:1500,day:10,cat:'Moradia',paid:{},ex:1},{id:uid(),name:'Internet',amount:99.9,day:Math.min(28,parse(t).getDate()+2),cat:'Contas',paid:{},ex:1},{id:uid(),name:'Luz',amount:180,day:15,cat:'Contas',paid:{},ex:1},{id:uid(),name:'Streaming',amount:39.9,day:1,cat:'Assinaturas',paid:{[m]:true},ex:1}],
  habits:[{id:uid(),name:'Beber água',icon:'agua',color:'azure',goal:8,unit:'copos',start:D(-40),log:Object.fromEntries(Array.from({length:40},(_,i)=>[D(-i-1),[8,8,6,8,8,5,8,8,8,3,8,8,7,8][i%14]])),ex:1},{id:uid(),name:'Exercício',icon:'halter',color:'crimson',freq:'w',n:3,start:D(-40),log:Object.fromEntries([1,3,5,8,10,12,15,17,20,22,24,27,29,31,34,36,38].map(n=>[D(-n),true])),ex:1},{id:uid(),name:'Meditar',icon:'lotus',color:'lav',part:'m',cue:'escovar os dentes de manhã',start:D(-25),log:Object.fromEntries([1,2,4,5,6,8,9,11,12,13,15,16,19,20,22].map(n=>[D(-n),true])),ex:1}]
 };
}



// o que este arquivo executa ao abrir o app, na ordem original (chamado pelo main.js)
export function __init_exemplo() {

}
