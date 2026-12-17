// Minha Vida · habitos. Gerado a partir do app de arquivo único; veja docs/ARQUITETURA.md.
import { $, addDays, esc, fdate, MES, norm, pad, parse, pl, SEM, today, ym, ymd } from './base.js';
import { empty, GCOL, ic, mascot, S, ui } from './identidade.js';
import { daysBetween } from './google.js';
import { fdy, up1 } from './banco.js';
import { lineChart, lk } from './investimentos.js';
import { save } from './armazenamento.js';
import { buzz, ph, ring, route, sec } from './ajudantes.js';
import { V } from './telas.js';
import { burst, closeLayer, sheet, softRender, toast } from './dialogos.js';
import { render } from './zzz.js';
import { estaEmModoMover, moverBarraHTML, moverControlesHTML, ordenarLocal } from './hig-menu.js';

/* ---------- hábitos: força (fórmula do Loop Habit Tracker), sequência, constância ---------- */
/* ---------- ícones dos hábitos: traço 1.7 no grid de 24 como os ícones do app, com preenchimento suave (d), cheio claro (w) e sólido (s) ---------- */
const s4=(x,y,r)=>{const f=n=>+(n*r).toFixed(2),a=f(.075),b=f(.575),c=f(.425),d=f(.925),R=+r.toFixed(2);return `M${x} ${+(y-r).toFixed(2)}c${a} ${b} ${c} ${d} ${R} ${R}c${-b} ${a} ${-d} ${c} ${-R} ${R}c${-a} ${-b} ${-c} ${-d} ${-R} ${-R}c${b} ${-a} ${d} ${-c} ${R} ${-R}z`};
const HNO='<path d="M4 4l16 16"/>';
const HHEART='M12 20.3l-1.2-1.1C6.4 15.3 3.5 12.6 3.5 9.3a4.6 4.6 0 0 1 4.6-4.6c1.6 0 3 .7 3.9 1.9a5 5 0 0 1 3.9-1.9 4.6 4.6 0 0 1 4.6 4.6c0 3.3-2.9 6-7.3 9.9z';
const HI_CAT=[['saude','Saúde e corpo'],['comida','Alimentação'],['treino','Exercício'],['mente','Mente e descanso'],['estudo','Estudo e trabalho'],['casa','Casa'],['dinheiro','Dinheiro'],['social','Pessoas e lazer'],['outros','Natureza e símbolos']];
/* chave: [nome, categoria, palavras para busca e escolha automática (sem acento), desenho] */
const HI={
 agua:['Água','saude','agua beber hidrat litro',`<path class="d" d="M12 3.2c3.3 3.9 5.8 7 5.8 10.3a5.8 5.8 0 0 1-11.6 0c0-3.3 2.5-6.4 5.8-10.3z"/><path d="M9.2 14a2.9 2.9 0 0 0 2.6 2.8"/>`],
 copo:['Copo d’água','saude','copo copos agua',`<path class="w" d="M7 10.6c1.7-.9 3.3.9 5 0s3.3.9 5 0l-.85 8.6a.9.9 0 0 1-.9.8H8.75a.9.9 0 0 1-.9-.8z"/><path d="M5.8 4h12.4l-1.5 15.3a1.9 1.9 0 0 1-1.9 1.7H9.2a1.9 1.9 0 0 1-1.9-1.7zM7 10.6c1.7-.9 3.3.9 5 0s3.3.9 5 0"/>`],
 garrafa:['Garrafa','saude','garrafa squeeze',`<path class="w" d="M7 12.5h10v4H7z"/><path d="M10 2.8h4v2.6h-4zM10 5.4c0 1.6-3 2.5-3 5.4v8a2.2 2.2 0 0 0 2.2 2.2h5.6a2.2 2.2 0 0 0 2.2-2.2v-8c0-2.9-3-3.8-3-5.4M7 12.5h10M7 16.5h10"/>`],
 remedio:['Remédio','saude','remedio comprimido capsula pilula medicamento anticoncepcional',`<rect class="d" x="3.4" y="8.6" width="17.2" height="6.8" rx="3.4" transform="rotate(-45 12 12)"/><path d="M9.6 9.6l4.8 4.8"/>`],
 vitamina:['Vitaminas','saude','vitamina suplemento creatina whey omega',`<rect class="d" x="5.5" y="3" width="13" height="4.2" rx="1.3"/><rect x="6.5" y="7.2" width="11" height="13.8" rx="2.2"/><path d="M12 11.4v5.2M9.4 14h5.2"/>`],
 dente:['Dentes','saude','dente fio dental escovar bucal',`<path class="d" d="M8 3.8c-2.6 0-4 2-4 4.6 0 2.3 1 3.6 1.5 5.4.6 2.3.7 6.4 2.6 6.4 1.6 0 1.6-4.6 3.9-4.6s2.3 4.6 3.9 4.6c1.9 0 2-4.1 2.6-6.4.5-1.8 1.5-3.1 1.5-5.4 0-2.6-1.4-4.6-4-4.6-1.7 0-2.6 1-4 1s-2.3-1-4-1z"/>`],
 coracao:['Coração','saude','coracao saude pressao cardio',`<path class="d" d="${HHEART}"/>`],
 pulso:['Batimentos','saude','batimento pulso frequencia aerobico',`<path class="d" d="${HHEART}"/><path d="M2.5 12.5h5.2l1.5-2.8 2.4 5 2-3.7 1.1 1.5h6.8"/>`],
 sono:['Sono','saude','dorm sono deitar cochilo',`<path class="d" d="M12.5 4a6.5 6.5 0 0 0 7.5 7.5 8.2 8.2 0 1 1-7.5-7.5z"/><path d="${s4(18.4,4.8,2.2)}"/>`],
 cama:['Cama','saude','cama quarto',`<path d="M3 5.5v13M3 14.5h18v4"/><path class="d" d="M10.5 14.5V9.8a1.3 1.3 0 0 1 1.3-1.3h5.7a3.5 3.5 0 0 1 3.5 3.5v2.5z"/><circle cx="6.7" cy="11.6" r="1.9"/>`],
 despertador:['Despertador','saude','acordar despertador alarme horario',`<circle class="d" cx="12" cy="13" r="7"/><path d="M12 9.5V13l2.3 1.6M5 4.5L2.8 6.6M19 4.5l2.2 2.1M7.2 19l-1.4 1.8M16.8 19l1.4 1.8"/>`],
 nascer:['Nascer do sol','saude','manha cedo madrugar',`<path class="d" d="M7 18a5 5 0 0 1 10 0z"/><path d="M2.5 18h19M8.5 21h7M12 6.5v2.3M5 10.6l1.6 1.6M19 10.6l-1.6 1.6M3.3 15h1.8M18.9 15h1.8"/>`],
 banho:['Banho','saude','banho chuveiro ducha',`<path d="M5 21V7a3.5 3.5 0 0 1 3.5-3.5h2A3.5 3.5 0 0 1 14 7"/><path class="d" d="M10 10.5a4 4 0 0 1 8 0z"/><path d="M11 14v1M14 14v1.5M17 14v1M12.5 18v1M15.5 18v1"/>`],
 pele:['Pele','saude','pele skincare protetor creme hidratante rosto',`<rect class="d" x="5" y="5.5" width="14" height="4.5" rx="1.5"/><path d="M6 10h12v8.5a2 2 0 0 1-2 2H8a2 2 0 0 1-2-2z"/><path d="${s4(12,15.3,2.4)}"/>`],
 peso:['Peso','saude','peso balanca emagrecer pesar',`<rect class="d" x="3.5" y="3.5" width="17" height="17" rx="4"/><path d="M7.2 9.4a6.8 6.8 0 0 1 9.6 0M12 12.2l1.8-2.8"/>`],
 olho:['Descansar a vista','saude','olho vista visao oculos',`<path class="d" d="M2.5 12S6 5.5 12 5.5 21.5 12 21.5 12 18 18.5 12 18.5 2.5 12 2.5 12z"/><circle cx="12" cy="12" r="3"/>`],
 semfumar:['Sem cigarro','saude','fumar cigarro vape tabaco',`<rect class="d" x="2.5" y="13.5" width="16" height="4" rx="1"/><path d="M7 13.5v4M15.5 10.5c0-1.4-1.3-1.9-1.3-3.2s1.3-1.8 1.3-3.2M18.8 10.5c0-1.4-1.3-1.9-1.3-3.2s1.3-1.8 1.3-3.2"/>${HNO}`],
 maca:['Fruta','comida','fruta frutas maca banana',`<path class="d" d="M12 7.6c-1.5-1-3-1.3-4.5-.8C5 7.7 4 10.1 4.3 12.9c.4 4 3 7.6 5.6 7.6.8 0 1.4-.4 2.1-.4s1.3.4 2.1.4c2.6 0 5.2-3.6 5.6-7.6.3-2.8-.7-5.2-3.2-6.1-1.5-.5-3-.2-4.5.8z"/><path d="M12 7.6c0-1.8.5-3.3 1.6-4.3M13.4 5.6c1.3-1.6 3.2-1.9 4.6-1.4-.6 1.6-2.5 2.6-4.6 1.4z"/>`],
 salada:['Salada','comida','salada verdura vegetal saudavel dieta alimenta',`<path class="d" d="M3.5 12h17c0 4.4-3.8 7.8-8.5 7.8S3.5 16.4 3.5 12z"/><path d="M9.6 20.8h4.8M8.5 12C7.6 9.3 8.6 7 11 6.1c.9 2.5 0 4.7-2.5 5.9zM13.3 12c.3-2.8 2.1-4.5 4.6-4.5-.1 2.5-1.8 4.3-4.6 4.5z"/>`],
 cenoura:['Legumes','comida','legume cenoura',`<path class="d" d="M15.2 8.8c-1.6-1.6-4-1.4-5.4.3L3.5 20.5l11.4-6.3c1.7-1.4 1.9-3.8.3-5.4z"/><path d="M15.4 8.6l1.8-4M15.4 8.6l4-1.8M15.4 8.6l3.4-3.4M8.2 13.3l1.5 1.5M10.9 11.3l1 1"/>`],
 cafe:['Café','comida','cafe cafeina expresso',`<path class="d" d="M5 9h11v5.5a5 5 0 0 1-5 5h-1a5 5 0 0 1-5-5z"/><path d="M16 10.5h1.3a2.5 2.5 0 0 1 0 5H16M4 21.5h13M8.5 3.5c-.8.9-.8 1.9 0 2.8M11.5 3.5c-.8.9-.8 1.9 0 2.8M14.5 3.5c-.8.9-.8 1.9 0 2.8"/>`],
 cha:['Chá','comida','cha infusao',`<path class="d" d="M4.5 10h12v4a5.5 5.5 0 0 1-5.5 5.5h-1A5.5 5.5 0 0 1 4.5 14z"/><path d="M16.5 11h1.3a2.4 2.4 0 0 1 0 4.8h-1.5M10.5 8.2c-2-1.4-2.3-3.6-.6-5.6 2 1.3 2.4 3.6.6 5.6zM10.5 8.2V5.8"/>`],
 talheres:['Refeições','comida','refeicao almoco jantar comer talher',`<path d="M6.5 3v5a2.5 2.5 0 0 0 5 0V3M9 3v18"/><path class="d" d="M17.5 13.5V3c-2.2 1.6-3 4.5-3 8.5a2 2 0 0 0 2 2z"/><path d="M17.5 13.5V21"/>`],
 panela:['Cozinhar','comida','cozinhar receita marmita panela',`<path class="d" d="M5 10.5h14v6a3.5 3.5 0 0 1-3.5 3.5h-7A3.5 3.5 0 0 1 5 16.5z"/><path d="M3.5 10.5h17M5.5 10.5c.6-1.6 3.3-2.7 6.5-2.7s5.9 1.1 6.5 2.7M11 7.8h2M5 13H2.8M19 13h2.2M9 3.2c-.6.7-.6 1.4 0 2.1M12 3.2c-.6.7-.6 1.4 0 2.1M15 3.2c-.6.7-.6 1.4 0 2.1"/>`],
 ampulheta:['Jejum','comida','jejum intermitente ampulheta',`<path class="w" d="M9 19.5c.6-1.8 3-2.7 3-4.2 0 1.5 2.4 2.4 3 4.2zM9.3 6.5h5.4c-.6 1.3-2.7 2.3-2.7 3.5 0-1.2-2.1-2.2-2.7-3.5z"/><path d="M6.5 3h11M6.5 21h11M7.5 3c0 4.5 4.5 5.8 4.5 9s-4.5 4.5-4.5 9M16.5 3c0 4.5-4.5 5.8-4.5 9s4.5 4.5 4.5 9"/>`],
 doce:['Doces','comida','doce chocolate bala sobremesa',`<circle class="d" cx="12" cy="12" r="4.3"/><path d="M7.7 12L3.5 8.8v6.4zM16.3 12l4.2-3.2v6.4zM10.2 10.5c1.3-.9 3.2-.4 3.7 1.2"/>`],
 semdoce:['Sem doces','comida','doce chocolate acucar bala refrigerante sobremesa',`<circle class="d" cx="12" cy="12" r="4.3"/><path d="M7.7 12L3.5 8.8v6.4zM16.3 12l4.2-3.2v6.4z"/>${HNO}`],
 vinho:['Bebida','comida','vinho cerveja drink',`<path class="w" d="M7.4 6.5h9.2c-.2 1.6-.7 2.9-1.4 3.8A4.4 4.4 0 0 1 12 11.5a4.4 4.4 0 0 1-3.2-1.2c-.7-.9-1.2-2.2-1.4-3.8z"/><path d="M7.2 3h9.6c.3 3.2-.2 5.9-1.6 7.3A4.4 4.4 0 0 1 12 11.5a4.4 4.4 0 0 1-3.2-1.2C7.4 8.9 6.9 6.2 7.2 3zM12 11.5v9M8.5 20.5h7"/>`],
 semalcool:['Sem álcool','comida','alcool cerveja bebida vinho beber drink',`<path class="w" d="M7.4 6.5h9.2c-.2 1.6-.7 2.9-1.4 3.8A4.4 4.4 0 0 1 12 11.5a4.4 4.4 0 0 1-3.2-1.2c-.7-.9-1.2-2.2-1.4-3.8z"/><path d="M7.2 3h9.6c.3 3.2-.2 5.9-1.6 7.3A4.4 4.4 0 0 1 12 11.5a4.4 4.4 0 0 1-3.2-1.2C7.4 8.9 6.9 6.2 7.2 3zM12 11.5v9M8.5 20.5h7"/>${HNO}`],
 halter:['Treino','treino','treino academia musculacao malhar exercicio gym forca',`<g transform="rotate(-45 12 12)"><path d="M7 12h10M4 9.5H2.6v5H4M20 9.5h1.4v5H20"/><rect class="d" x="4" y="6.8" width="3" height="10.4" rx="1"/><rect class="d" x="17" y="6.8" width="3" height="10.4" rx="1"/></g>`],
 kettle:['Kettlebell','treino','kettlebell crossfit funcional',`<path d="M9.2 9.7V7.4a2.8 2.8 0 0 1 5.6 0v2.3"/><path class="d" d="M8.3 9.7h7.4a6.3 6.3 0 1 1-7.4 0z"/>`],
 tenis:['Corrida','treino','correr corrida corr run cooper',`<path class="d" d="M3 16v-4.8c0-.6.4-1.1 1-1.3l3.8-1.2 1.5-3 3.4 1.6-.8 1.8c2.3 1.6 5 2.6 7.5 3.1a2.3 2.3 0 0 1 1.8 2.3V16z"/><path d="M2.5 16h19v1.2a1.8 1.8 0 0 1-1.8 1.8H4.3a1.8 1.8 0 0 1-1.8-1.8zM10.6 10.6l1.5.9M12.8 12l1.4.8"/>`],
 pegadas:['Caminhada','treino','caminh passos andar',`<path class="d" d="M7.5 9c1.9 0 2.9 1.8 2.7 4-.2 2-1.2 3.2-2.7 3.2S5 15 4.8 13c-.2-2.2.8-4 2.7-4zM5.6 18.6a1.9 1.6 0 1 0 3.8 0 1.9 1.6 0 1 0-3.8 0zM16.5 3c1.9 0 2.9 1.8 2.7 4-.2 2-1.2 3.2-2.7 3.2S14 9 13.8 7c-.2-2.2.8-4 2.7-4zM14.6 12.6a1.9 1.6 0 1 0 3.8 0 1.9 1.6 0 1 0-3.8 0z"/>`],
 bike:['Bicicleta','treino','bike bicicleta pedal ciclismo spinning',`<circle cx="6" cy="16" r="3.8"/><circle cx="18" cy="16" r="3.8"/><path d="M6 16l3.8-7.5L12 16H6M9.8 8.5h5.8L18 16M12 16l3.6-7.5M8.3 6.8h3M15.6 8.5L14.9 6h2.3"/>`],
 natacao:['Natação','treino','nadar natacao piscina',`<circle class="d" cx="17" cy="8" r="2"/><path d="M3.5 12.5L9 8l4 3.5 2.5-1.8M2.5 16c1.5 0 1.5 1 3 1s1.5-1 3-1 1.5 1 3 1 1.5-1 3-1 1.5 1 3 1 1.5-1 3-1M2.5 20c1.5 0 1.5 1 3 1s1.5-1 3-1 1.5 1 3 1 1.5-1 3-1 1.5 1 3 1 1.5-1 3-1"/>`],
 yoga:['Yoga','treino','yoga pilates postura',`<circle class="d" cx="12" cy="4.6" r="2"/><path d="M12 7.6c-1.5 0-2.7 1.1-2.9 2.6L8.6 15h6.8l-.5-4.8c-.2-1.5-1.4-2.6-2.9-2.6zM9 11.2l-3.4 3.3 3.1 1M15 11.2l3.4 3.3-3.1 1"/><path class="d" d="M4 18.4c2.2-1.6 5-2.4 8-2.4s5.8.8 8 2.4c-2.2 1.2-5 1.8-8 1.8s-5.8-.6-8-1.8z"/>`],
 alongar:['Alongar','treino','alongar alongamento esticar mobilidade',`<circle class="d" cx="12" cy="5.4" r="1.9"/><path d="M6.5 3.5L12 9.5l5.5-6M12 9.5V15M12 15l-3.5 5.8M12 15l3.5 5.8"/>`],
 bola:['Futebol','treino','futebol bola esporte pelada volei',`<circle cx="12" cy="12" r="8.5"/><path class="w" d="M12 8.6l3.2 2.3-1.2 3.7h-4l-1.2-3.7z"/><path d="M12 8.6l3.2 2.3-1.2 3.7h-4l-1.2-3.7zM12 8.6V3.5M15.2 10.9l4.9-1.6M14 14.6l3 4.1M10 14.6l-3 4.1M8.8 10.9L3.9 9.3"/>`],
 raquete:['Raquete','treino','beach padel squash raquete',`<g transform="rotate(45 14.5 9.5)"><ellipse class="d" cx="14.5" cy="9.5" rx="5" ry="6.2"/><path class="t" d="M12.5 3.9v11.2M16.5 3.9v11.2M9.9 7h9.2M9.9 12h9.2"/><path d="M14.5 15.7v6.6"/></g><circle cx="5" cy="5.5" r="2"/>`],
 escada:['Escada','treino','escada subir degrau',`<path class="w" d="M3 20.5h4.5V16H12v-4.5h4.5V7H21v13.5z"/><path d="M3 20.5h4.5V16H12v-4.5h4.5V7H21M3.5 11.5l5.5-5.5M6 6h3v3"/>`],
 cronometro:['Cronômetro','treino','cronometro timer prancha minuto',`<circle class="d" cx="12" cy="13.5" r="7.5"/><path d="M10 2.5h4M12 2.5V6M12 13.5l3-3M18.3 6.9l1.4-1.4"/>`],
 montanha:['Trilha','treino','trilha montanha escalada hiking',`<path class="d" d="M2.5 19.5L9 8.5l3.8 6.2 2.4-3.4 6.3 8.2z"/><path d="M7 11.9l2 1.4 1.8-1.5"/><circle cx="17.5" cy="5.5" r="1.9"/>`],
 trofeu:['Conquista','treino','trofeu conquista vitoria competicao',`<path class="d" d="M7 4h10v5a5 5 0 0 1-10 0z"/><path d="M7 5.5H4.5V7A3.5 3.5 0 0 0 8 10.5M17 5.5h2.5V7a3.5 3.5 0 0 1-3.5 3.5M12 14v3.5M9 17.5h6l.8 3.5H8.2z"/>`],
 lotus:['Meditar','mente','medit mindfulness calma',`<path class="d" d="M12 4.5c1.8 1.8 2.8 4 2.8 6.6S13.8 15.9 12 17.5c-1.8-1.6-2.8-3.8-2.8-6.4S10.2 6.3 12 4.5z"/><path d="M9.4 9C7.4 8.4 5.3 8.6 3.5 9.6c.5 3.8 3.6 6.8 8.5 7.9 4.9-1.1 8-4.1 8.5-7.9-1.8-1-3.9-1.2-5.9-.6M6 20.5h12"/>`],
 respirar:['Respirar','mente','respira ar fresco',`<path d="M3 8.5h10.5a2.5 2.5 0 1 0-2.5-2.5M3 12.5h15.5a2.5 2.5 0 1 1-2.5 2.5M3 16.5h7.5"/>`],
 cerebro:['Mente','mente','cerebro mente pensar memoria terapia psicolog',`<path class="d" d="M11.3 4.6A3 3 0 0 0 7.9 6.3a3 3 0 0 0-3 3.3 3.2 3.2 0 0 0-1 5.5 3.2 3.2 0 0 0 3.5 4 3 3 0 0 0 3.9.8zM12.7 4.6a3 3 0 0 1 3.4 1.7 3 3 0 0 1 3 3.3 3.2 3.2 0 0 1 1 5.5 3.2 3.2 0 0 1-3.5 4 3 3 0 0 1-3.9.8z"/><path d="M7.8 10.4c1 .2 1.8.9 2 2M16.2 10.4c-1 .2-1.8.9-2 2M7.4 15c.9-.6 2-.6 2.8 0M16.6 15c-.9-.6-2-.6-2.8 0"/>`],
 diario:['Diário','mente','diario escrever journal anotar caderno',`<rect class="d" x="4.5" y="3" width="11.5" height="18" rx="2"/><path d="M8 3v18M10.5 8h3M10.5 11.5h3M18.2 7.5V17l1.3 2.6 1.3-2.6V7.5a1.3 1.3 0 0 0-2.6 0z"/>`],
 gratidao:['Gratidão','mente','gratidao grato amor autocuidado',`<path class="d" d="M10.5 19.5l-1-.9C5.8 15.3 3.3 13 3.3 10.2a3.9 3.9 0 0 1 3.9-3.9c1.3 0 2.5.6 3.3 1.6a4.2 4.2 0 0 1 3.3-1.6 3.9 3.9 0 0 1 3.9 3.9c0 2.8-2.5 5.1-6.2 8.4z"/><path d="${s4(18.6,4.9,2.6)}"/>`],
 sorriso:['Humor','mente','sorri humor feliz alegria',`<circle class="d" cx="12" cy="12" r="8.5"/><path d="M8.5 14c.9 1.4 2.1 2 3.5 2s2.6-.6 3.5-2"/><circle class="s" cx="9.2" cy="10" r="1.1"/><circle class="s" cx="14.8" cy="10" r="1.1"/>`],
 vela:['Oração','mente','orar oracao rezar espiritual vela fe igreja biblia',`<path class="d" d="M12 2.8c1.5 1.7 2.3 3 2.3 4.2a2.3 2.3 0 0 1-4.6 0c0-1.2.8-2.5 2.3-4.2z"/><rect x="8.5" y="11" width="7" height="10" rx="1.2"/><path d="M12 9.3V11"/>`],
 folha:['Calma','mente','calma relaxar folha',`<path class="d" d="M5 19C5 10.5 10 5 19.5 4.5 19 14 13.5 19 5 19z"/><path d="M5 19l9.5-9.5"/>`],
 bateria:['Energia','mente','energia descanso bateria pausa recarregar',`<rect class="d" x="2.5" y="7" width="17" height="10" rx="2.5"/><rect class="w" x="4.8" y="9.3" width="7" height="5.4" rx="1"/><path d="M21.5 10.5v3"/>`],
 celular:['Celular','mente','celular telefone app',`<rect class="d" x="6.5" y="2.5" width="11" height="19" rx="2.5"/><path d="M10.5 18.5h3"/>`],
 semcelular:['Sem celular','mente','celular telefone instagram tiktok rede social scroll',`<rect class="d" x="6.5" y="2.5" width="11" height="19" rx="2.5"/><path d="M10.5 18.5h3"/>${HNO}`],
 semtela:['Sem telas','mente','tela tv televisao serie netflix youtube',`<rect class="d" x="2.5" y="4" width="19" height="12.5" rx="2.5"/><path d="M8.5 20.5h7M12 16.5v4"/>${HNO}`],
 silencio:['Silêncio','mente','silencio notificacao nao perturbe',`<path class="d" d="M6 16.5V11a6 6 0 0 1 12 0v5.5l1.5 1.5h-15z"/><path d="M10 20.5a2.2 2.2 0 0 0 4 0"/>${HNO}`],
 semwifi:['Desconectar','mente','desconectar internet offline wifi',`<path d="M3 9.5a13.5 13.5 0 0 1 18 0M6 13a9 9 0 0 1 12 0M9 16.4a4.4 4.4 0 0 1 6 0"/><circle class="s" cx="12" cy="19.5" r="1.3"/>${HNO}`],
 livro:['Leitura','estudo','ler leitura livro pagina capitulo kindle',`<path class="d" d="M12 6.5c-2-1.6-4.6-2.3-8.5-2v13c3.9-.3 6.5.4 8.5 2 2-1.6 4.6-2.3 8.5-2v-13c-3.9-.3-6.5.4-8.5 2z"/><path d="M12 6.5v13"/>`],
 livros:['Livros','estudo','livros biblioteca estante',`<rect class="d" x="3.5" y="4" width="4" height="16.5" rx="1"/><rect x="7.5" y="6.5" width="4" height="14" rx="1"/><path d="M13 7.6l3.8-1.2 4.2 13.3-3.8 1.2zM3.5 8h4M3.5 16.5h4"/>`],
 idioma:['Idioma','estudo','ingles idioma espanhol frances alemao lingua duolingo',`<path class="d" d="M3.5 5.5a2 2 0 0 1 2-2h8a2 2 0 0 1 2 2v5a2 2 0 0 1-2 2H9l-3.5 2.8v-2.8a2 2 0 0 1-2-2z"/><path d="M18 8.5h.5a2 2 0 0 1 2 2v5a2 2 0 0 1-2 2v2.8L15 17.5h-4a2 2 0 0 1-2-2v-.5M7.4 10.2l2.1-4.7 2.1 4.7M8.1 8.7h2.8"/>`],
 capelo:['Estudar','estudo','estud faculdade curso aula prova concurso vestibular',`<path class="d" d="M2.5 9.5L12 5l9.5 4.5L12 14z"/><path d="M6.5 11.5v4.3c0 1.5 2.5 2.7 5.5 2.7s5.5-1.2 5.5-2.7v-4.3M21.5 9.5v5"/>`],
 lapis:['Escrever','estudo','escrever redacao texto lapis',`<path class="d" d="M15.5 4.5l4 4L8.5 19.5l-5 1 1-5z"/><path d="M13.5 6.5l4 4"/>`],
 codigo:['Programar','estudo','programa codigo dev',`<path d="M8.5 7.5L4 12l4.5 4.5M15.5 7.5L20 12l-4.5 4.5M13.5 5l-3 14"/>`],
 notebook:['Computador','estudo','computador notebook online',`<rect class="d" x="4.5" y="4.5" width="15" height="10.5" rx="1.8"/><path d="M2.5 19h19M4.5 15L2.5 19M19.5 15l2 4"/>`],
 pasta:['Trabalho','estudo','trabalh emprego reuniao',`<rect class="d" x="3" y="7" width="18" height="13" rx="2.5"/><path d="M9 7V5.5A1.5 1.5 0 0 1 10.5 4h3A1.5 1.5 0 0 1 15 5.5V7M3 12.5h18M10.5 12.5V14h3v-1.5"/>`],
 alvo:['Foco','estudo','foco meta objetivo concentra',`<circle class="d" cx="12" cy="12" r="8.5"/><circle cx="12" cy="12" r="5"/><circle class="s" cx="12" cy="12" r="1.6"/>`],
 lampada:['Ideias','estudo','ideia aprend criativ',`<path class="d" d="M12 3a6 6 0 0 0-3.6 10.8c.4.4.6.9.6 1.4V17h6v-1.8c0-.5.2-1 .6-1.4A6 6 0 0 0 12 3z"/><path d="M9.5 20.5h5M10.5 13.5L12 11l1.5 2.5"/>`],
 lista:['Planejar','estudo','planej lista organizar tarefa revisar',`<path d="M10.5 6.5H20M10.5 12H20M10.5 17.5H20M3.5 6.5l1.3 1.3L7.5 5M3.5 12l1.3 1.3 2.7-2.8"/><rect x="3.8" y="15.8" width="3.4" height="3.4" rx=".8"/>`],
 calendario:['Agenda','estudo','agenda calendario semana',`<rect class="d" x="3.5" y="5" width="17" height="15.5" rx="3"/><path d="M3.5 10h17M8 3v4M16 3v4M9 15l2 2 4-4"/>`],
 relogio:['Horário','estudo','horario pontual hora rotina',`<circle class="d" cx="12" cy="12" r="8.5"/><path d="M12 7v5l3.2 2"/>`],
 fone:['Podcast','estudo','podcast audio audiolivro ouvir',`<path d="M4 16v-3a8 8 0 0 1 16 0v3"/><rect class="d" x="3" y="14" width="4.5" height="6.5" rx="1.8"/><rect class="d" x="16.5" y="14" width="4.5" height="6.5" rx="1.8"/>`],
 microfone:['Falar','estudo','falar oratoria cantar voz',`<rect class="d" x="9" y="2.8" width="6" height="11" rx="3"/><path d="M5.5 11a6.5 6.5 0 0 0 13 0M12 17.5v3.5M8.5 21h7"/>`],
 casa:['Casa','casa','casa lar',`<path class="d" d="M4 10.5L12 4l8 6.5V20H4z"/><path d="M10 20v-5h4v5"/>`],
 vassoura:['Limpar','casa','limp faxina varrer arrumar organizar',`<path class="d" d="M10 10l4 4c-.6 3.2-2.6 5.6-5.5 7L3 15.5c1.4-2.9 3.8-4.9 7-5.5z"/><path d="M12 12l8-8M7.2 14.8l-2.4 2.4M9.6 17.2l-2.4 2.4"/>`],
 louca:['Louça','casa','louca lavar prato',`<circle cx="11" cy="13" r="7.5"/><circle class="d" cx="11" cy="13" r="4.5"/><path d="${s4(19.4,4.8,2.4)}"/>`],
 roupa:['Roupas','casa','roupa lavar passar guardar',`<path class="d" d="M8.5 3.5L3.5 6l1.8 4.2 2.2-.9v11.2h9V9.3l2.2.9L20.5 6l-5-2.5a3.5 3.5 0 0 1-7 0z"/>`],
 lixo:['Lixo','casa','lixo recicl',`<path class="d" d="M6 7h12l-1 13H7z"/><path d="M4 7h16M9.5 7V4.5h5V7M10 10.5v6M14 10.5v6"/>`],
 planta:['Plantas','casa','planta horta jardim',`<path class="d" d="M7.5 14h9l-1.2 6.5H8.7z"/><path d="M6.5 14h11M12 14V8.5M12 10.5c-2.8 0-4.5-1.7-4.5-4.5 2.8 0 4.5 1.7 4.5 4.5zM12 8.5c0-2.8 1.7-4.5 4.5-4.5 0 2.8-1.7 4.5-4.5 4.5z"/>`],
 regador:['Regar','casa','regar regador',`<path class="d" d="M5 9.5h9v8.5a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2z"/><path d="M5 11.5H4a2 2 0 0 0-2 2v1a2 2 0 0 0 2 2h1M14 16.5l4.8-5.8M17.4 8.7l3 2.7M20.6 14.3v1.2M21.8 12.4v1"/>`],
 pet:['Pet','casa','pet cachorro gato passear racao',`<path class="d" d="M12 12c2.8 0 5 2.6 5 4.8 0 1.6-1.2 2.7-2.7 2.7-.9 0-1.5-.5-2.3-.5s-1.4.5-2.3.5C8.2 19.5 7 18.4 7 16.8 7 14.6 9.2 12 12 12z"/><ellipse class="d" cx="5.8" cy="10.5" rx="1.7" ry="2.1"/><ellipse class="d" cx="9.3" cy="6.8" rx="1.8" ry="2.3"/><ellipse class="d" cx="14.7" cy="6.8" rx="1.8" ry="2.3"/><ellipse class="d" cx="18.2" cy="10.5" rx="1.7" ry="2.1"/>`],
 sacola:['Compras','casa','compras mercado feira',`<path class="d" d="M5 8h14l-1 12.5H6z"/><path d="M9 10.5V7a3 3 0 0 1 6 0v3.5"/>`],
 ferramenta:['Consertar','casa','consertar ferramenta manutencao',`<path class="d" d="M14.5 4a4.5 4.5 0 0 0-4.2 6.2L4 16.5a2.1 2.1 0 0 0 3 3l6.3-6.3A4.5 4.5 0 0 0 19.6 8l-2.8 2.8-2.6-.6-.6-2.6 2.8-3.2A4.5 4.5 0 0 0 14.5 4z"/>`],
 cofre:['Guardar dinheiro','dinheiro','guardar poupar economi cofrinho reserva dinheiro',`<ellipse class="d" cx="12" cy="13" rx="7.5" ry="5.5"/><path d="M8.5 18v2.5M15.5 18v2.5M19.4 11.6h1.6v2.8h-1.6M14 8l1.6-2.6 1.4 3.2M10 8.6h3M4.5 12.5c-1.2 0-2-.8-2-1.8"/><circle class="s" cx="16.2" cy="11.3" r=".9"/>`],
 moedas:['Moedas','dinheiro','dinheiro moeda troco',`<ellipse cx="9" cy="7" rx="5.5" ry="2.5"/><path d="M3.5 7v4c0 1.4 2.5 2.5 5.5 2.5"/><ellipse class="d" cx="15" cy="13.5" rx="5.5" ry="2.5"/><path d="M9.5 13.5v4c0 1.4 2.5 2.5 5.5 2.5s5.5-1.1 5.5-2.5v-4M14.5 7v3.2"/>`],
 carteira:['Carteira','dinheiro','carteira gastos anotar orcamento',`<rect class="d" x="3" y="6" width="18" height="14" rx="3"/><path d="M3 9.5h14.5M16.5 13H21v3.5h-4.5a1.75 1.75 0 0 1 0-3.5zM5 6l9.5-2.5 1 2.5"/>`],
 grafico:['Investir','dinheiro','invest acoes renda financ',`<rect class="d" x="4.5" y="13" width="3" height="6.5" rx=".8"/><rect class="d" x="10.5" y="10" width="3" height="9.5" rx=".8"/><rect class="d" x="16.5" y="6.5" width="3" height="13" rx=".8"/><path d="M3 20.5h18M4.5 9.5l5-4.5 3.5 2.5L19 3M16 3h3v3"/>`],
 recibo:['Contas','dinheiro','conta boleto pagar fatura',`<path class="d" d="M6.5 3.5h11v17l-2.75-1.8-2.75 1.8-2.75-1.8-2.75 1.8z"/><path d="M9.5 8.5h5M9.5 12h5"/>`],
 semgastos:['Sem gastar','dinheiro','gast compra comprar cartao delivery ifood',`<rect class="d" x="3" y="5.5" width="18" height="13" rx="2.5"/><path d="M3 10h18M7 14.5h3.5"/>${HNO}`],
 pessoas:['Família e amigos','social','familia amigo pessoas encontrar visitar',`<circle class="d" cx="9" cy="8" r="3.5"/><path d="M2.5 20c.5-3.6 3.1-6 6.5-6s6 2.4 6.5 6"/><circle cx="16.6" cy="8.6" r="2.5"/><path d="M15.4 13.7c3.2-.4 5.6 1.6 6.1 5.3"/>`],
 ligacao:['Ligar','social','ligar ligacao telefonar mae pai avo',`<path class="d" d="M5.5 3.5h3l1.5 4-2 1.5a11 11 0 0 0 7 7l1.5-2 4 1.5v3a2 2 0 0 1-2 2A16.5 16.5 0 0 1 3.5 5.5a2 2 0 0 1 2-2z"/>`],
 carta:['Mensagem','social','mensagem email carta responder',`<rect class="d" x="3" y="5.5" width="18" height="13" rx="2.5"/><path d="M3.5 7l8.5 6 8.5-6"/>`],
 presente:['Gentileza','social','gentileza presente doar ajudar voluntar',`<rect class="d" x="3.5" y="8" width="17" height="4" rx="1"/><path d="M5 12v8.5h14V12M12 8v12.5M12 8c-1.5-3.5-5.5-4.2-5.5-1.6C6.5 8 9.5 8 12 8zm0 0c1.5-3.5 5.5-4.2 5.5-1.6 0 1.6-3 1.6-5.5 1.6z"/>`],
 musica:['Música','social','musica ouvir cantar',`<path d="M9 18V5.5l11-2V16M9 9.5l11-2"/><circle class="d" cx="6.5" cy="18" r="2.5"/><circle class="d" cx="17.5" cy="16" r="2.5"/>`],
 violao:['Instrumento','social','violao guitarra piano tocar instrumento ukulele bateria',`<path class="d" d="M13.2 10.8a3.6 3.6 0 0 0-5 .4 2.6 2.6 0 0 1-1.7.8 3.8 3.8 0 0 0-2.4 6.5l.4.4a3.8 3.8 0 0 0 6.5-2.4 2.6 2.6 0 0 1 .8-1.7 3.6 3.6 0 0 0 .4-5z"/><path d="M12.2 11.8L19 5M17.8 3.8l2.4 2.4M6.6 17.4l1.4-1.4"/><circle cx="9.2" cy="14.8" r="1.2"/>`],
 arte:['Arte','social','arte pint desenh',`<path class="d" d="M12 3.5a8.5 8.5 0 0 0 0 17c1.2 0 1.8-.8 1.8-1.7 0-1.4-1.3-1.9-1.3-3.1 0-1 .8-1.7 1.8-1.7h2.2a4 4 0 0 0 4-4C20.5 6.6 16.7 3.5 12 3.5z"/><circle class="s" cx="7.8" cy="11" r="1.2"/><circle class="s" cx="10" cy="7.3" r="1.2"/><circle class="s" cx="14.5" cy="7.3" r="1.2"/>`],
 camera:['Fotografia','social','foto fotografia camera',`<path class="d" d="M3.5 8.5a2 2 0 0 1 2-2h2.3l1.4-2h5.6l1.4 2h2.3a2 2 0 0 1 2 2V18a2 2 0 0 1-2 2h-13a2 2 0 0 1-2-2z"/><circle cx="12" cy="13" r="3.6"/>`],
 controle:['Jogos','social','jogo game videogame jogar',`<path class="d" d="M7.5 7.5h9a4.5 4.5 0 0 1 4.4 3.6l.9 4.7a2.6 2.6 0 0 1-4.6 2.1L15.5 16h-7l-1.7 1.9a2.6 2.6 0 0 1-4.6-2.1l.9-4.7a4.5 4.5 0 0 1 4.4-3.6z"/><path d="M7.8 10.5v3M6.3 12h3"/><circle class="s" cx="15.5" cy="11" r="1"/><circle class="s" cx="17.5" cy="13" r="1"/>`],
 xadrez:['Xadrez','social','xadrez estrategia tabuleiro',`<circle class="d" cx="12" cy="6" r="2.8"/><path d="M9.3 9.6h5.4M10.4 9.6c0 3-1.1 5.6-2.6 7.6h8.4c-1.5-2-2.6-4.6-2.6-7.6M7.5 17.2h9v3.3h-9z"/>`],
 aviao:['Viagem','social','viagem viajar passeio',`<path class="d" d="M20.5 3.5c-1.2-.4-2.6.1-3.6 1.1L13.5 8 5 5.5 3.5 7l6.8 4.2-3 3.3-2.8-.4L3.5 15l3 1.5 1.5 3 .9-1-.3-2.8 3.3-3 4.2 6.8 1.5-1.5L16 9.5l3.4-3.4c1-1 1.5-2.4 1.1-2.6z"/>`],
 sol:['Sol','outros','sol luz vitamina d',`<circle class="d" cx="12" cy="12" r="4"/><path d="M12 2.5v2M12 19.5v2M4.6 4.6L6 6M18 18l1.4 1.4M2.5 12h2M19.5 12h2M4.6 19.4L6 18M18 6l1.4-1.4"/>`],
 lua:['Lua','outros','lua noite',`<path class="d" d="M12.5 4a6.5 6.5 0 0 0 7.5 7.5 8.2 8.2 0 1 1-7.5-7.5z"/>`],
 arvore:['Natureza','outros','natureza arvore parque ar',`<path class="d" d="M12 3c3 0 5.5 2.4 5.5 5.3 1.3.8 2 2.1 2 3.6 0 2.5-2 4.4-4.5 4.4H9c-2.5 0-4.5-1.9-4.5-4.4 0-1.5.7-2.8 2-3.6C6.5 5.4 9 3 12 3z"/><path d="M12 21v-8M12 16l-2.5-2M12 14.5l2.3-2"/>`],
 flor:['Flor','outros','flor florescer',`<circle class="d" cx="12" cy="5.8" r="2.8"/><circle class="d" cx="15.6" cy="9.4" r="2.8"/><circle class="d" cx="12" cy="13" r="2.8"/><circle class="d" cx="8.4" cy="9.4" r="2.8"/><circle class="s" cx="12" cy="9.4" r="1.4"/><path d="M12 15.8v5.7M12 19c1.5-1.8 3.4-2.4 5.3-2-.4 1.8-2.4 2.8-5.3 2z"/>`],
 fogo:['Chama','outros','fogo chama motivacao',`<path class="d" d="M12 21.5c-3.6 0-6-2.5-6-5.7 0-3.6 2.7-5.6 3.8-9.3 2 1.3 2.9 3.2 2.9 5.1 1-.7 1.6-1.8 1.9-3.1 2.1 1.9 3.4 4.4 3.4 7.3 0 3.2-2.4 5.7-6 5.7z"/><path d="M12 21.5c-1.5 0-2.5-1.1-2.5-2.5 0-1.6 1.2-2.6 2.5-4 1.3 1.4 2.5 2.4 2.5 4 0 1.4-1 2.5-2.5 2.5z"/>`],
 raio:['Raio','outros','raio energia disposicao',`<path class="d" d="M13.5 2.5L5 13.5h6l-1.5 8 8.5-11h-6z"/>`],
 estrela:['Estrela','outros','estrela',`<path class="d" d="${s4(12,12,9)}"/>`],
 brilhos:['Brilho','outros','brilho autoestima',`<path class="d" d="${s4(10,13.5,6.5)}"/><path d="${s4(18.2,5.2,2.8)}"/><path d="${s4(18.6,17.8,2.1)}"/>`],
 bandeira:['Estandarte','outros','bandeira estandarte',`<path d="M6 21V3"/><path class="d" d="M6 4h12.5l-3 4 3 4H6z"/>`],
 coroa:['Coroa','outros','coroa',`<path class="d" d="M3.5 8l4.5 4 4-6.5 4 6.5 4.5-4-1.5 10.5h-14z"/><path d="M5.2 20.5h13.6"/>`],
 diamante:['Diamante','outros','diamante valor',`<path class="d" d="M7 4h10l4 5-9 11L3 9z"/><path d="M3 9h18M9.5 4L8 9l4 11 4-11-1.5-5"/>`],
 escudo:['Limites','outros','limite escudo protecao disciplina',`<path class="d" d="M12 3l7.5 3v5.5c0 4.6-3.2 8.3-7.5 9.5-4.3-1.2-7.5-4.9-7.5-9.5V6z"/><path d="M8.8 12l2.3 2.3 4.3-4.6"/>`],
 foguete:['Foguete','outros','foguete projeto lancar',`<path class="d" d="M12 2.8c3 2.2 4.5 5.4 4.5 9.2v4h-9v-4c0-3.8 1.5-7 4.5-9.2z"/><circle cx="12" cy="10" r="1.8"/><path d="M7.5 12.5L5 15v3.5l2.5-2.5M16.5 12.5L19 15v3.5L16.5 16M10.5 18.5c0 1.5.6 2.4 1.5 3 .9-.6 1.5-1.5 1.5-3"/>`],
 check:['Concluir','outros','concluir feito',`<circle class="d" cx="12" cy="12" r="8.5"/><path d="M8.3 12.3l2.5 2.5 4.9-5.1"/>`]
};
const HIK=Object.keys(HI);
const HIRX=Object.fromEntries(HIK.map(k=>[k,new RegExp('\\b('+HI[k][2].trim().split(/\s+/).map(w=>w.length<4?w+'\\b':w).join('|')+')','g')]));
/* palavras que sozinhas não decidem: em "Guardar dinheiro" quem escolhe é "dinheiro" */
const HGEN=new Set('beber guardar jogar jogo estud lavar passar revisar arrumar organizar ouvir anotar comer escrever limp tocar falar cantar pagar comprar compra ajudar encontrar visitar subir andar manha noite cedo horario hora semana rotina saude energia calma meta foco online'.split(' '));
const HEMO={'💧':'agua','📖':'livro','🏃':'tenis','🧘':'lotus','🚶':'pegadas','🏋️':'halter','🛏️':'cama','😴':'sono','🥗':'salada','🍎':'maca','📵':'semcelular','✍️':'diario','🎸':'violao','🧠':'cerebro','💊':'remedio','🦷':'dente','🌅':'nascer','🧹':'vassoura','💰':'cofre','🙏':'gratidao','🌱':'planta','☀️':'sol','🎯':'alvo','⭐':'estrela'};
/* escolhe o ícone pelo nome: "Sem celular na cama" procura primeiro entre os ícones de "sem" */
export const hAuto=name=>{const n=norm(name);if(!n.trim())return '';const neg=/\b(sem|parar|menos|nao|evitar|largar|reduzir|cortar|zero)\b/.test(n);
 const pick=ks=>{let best='',bp=1e9,weak='';for(const k of ks)for(const x of n.matchAll(HIRX[k])){if(HGEN.has(x[1])){weak=weak||k;continue}if(x.index<bp){bp=x.index;best=k}break}return best||weak};
 return (neg&&pick(HIK.filter(k=>k.startsWith('sem'))))||pick(HIK.filter(k=>!k.startsWith('sem')))};
export const hHas=k=>typeof k==='string'&&Object.hasOwn(HI,k);
export const hSvg=(k,c='')=>`<svg viewBox="0 0 24 24" class="hsvg${c?' '+c:''}" aria-hidden="true">${HI[hHas(k)?k:'estrela'][3]}</svg>`;
export const HTPL=[{name:'Beber água',icon:'agua',color:'azure',goal:8,unit:'copos'},{name:'Ler',icon:'livro',color:'gold',goal:10,unit:'páginas',part:'n'},{name:'Exercício',icon:'halter',color:'crimson',freq:'w',n:3},{name:'Meditar',icon:'lotus',color:'lav',goal:5,unit:'min',part:'m'},{name:'Caminhar',icon:'pegadas',color:'mint',goal:20,unit:'min'},{name:'Dormir até 23h',icon:'sono',color:'royal',part:'n'},{name:'Sem celular na cama',icon:'semcelular',color:'royal',part:'n'},{name:'Arrumar a cama',icon:'cama',color:'cyan',part:'m'},{name:'Estudar inglês',icon:'idioma',color:'gold',freq:'s',days:[1,2,3,4,5],goal:15,unit:'min'}];
const HPART={m:'Manhã',t:'Tarde',n:'Noite','':'Qualquer hora'};
const WD1=['D','S','T','Q','Q','S','S'],WD3=['Dom','Seg','Ter','Qua','Qui','Sex','Sáb'];
const hAct=()=>S.habits.filter(h=>!h.arch);
const hc=h=>GCOL.some(c=>c[0]===h.color)?h.color:'cyan';
const hEmo=v=>typeof v==='string'&&Object.hasOwn(HEMO,v)?HEMO[v]:'';
const hIc=h=>hHas(h.icon)?h.icon:hEmo(h.icon)||hAuto(h.name||'')||'estrela';
const hIco=(h,c)=>hSvg(hIc(h),c);
const hN=h=>Math.max(1,Math.min(6,+h.n||3));
const hDays=h=>Array.isArray(h.days)&&h.days.length?h.days:[1,2,3,4,5];
const hSched=(h,d)=>h.freq!=='s'||hDays(h).includes(parse(d).getDay());
export const hGoal=h=>+h.goal>0?+h.goal:0;
export const hRaw=(h,d)=>{const v=h.log&&h.log[d];return v===true?(hGoal(h)||1):+v||0};
const hVal=(h,d)=>{const v=h.log&&h.log[d];if(v===true)return 1;const g=hGoal(h);return g?Math.min(1,(+v||0)/g):(+v>0?1:0)};
export const hDone=(h,d)=>hVal(h,d)>=1;
const hStart=h=>{let s=h.start||today();for(const k in h.log||{})if(h.log[k]&&k<s)s=k;return s};
export const wkStart=d=>addDays(d,-parse(d).getDay());
const wkCount=(h,w)=>{let n=0;for(let i=0;i<7;i++)if(hDone(h,addDays(w,i)))n++;return n};
const hDue=(h,d=today())=>h.freq==='w'?(wkCount(h,wkStart(d))<hN(h)||hDone(h,d)):hSched(h,d);
const hFreqTxt=h=>{if(h.freq==='w')return `${hN(h)}× por semana`;if(h.freq!=='s')return 'Todo dia';const D=hDays(h).slice().sort();return D.join()==='1,2,3,4,5'?'Dias úteis':D.join()==='0,6'?'Fins de semana':D.length===7?'Todo dia':D.map(d=>WD3[d]).join(', ')};
const hSeg=(h,n=2)=>(h.freq==='d'||!h.freq?'seguido':'seguida')+(n===1?'':'s');
const hStrTxt=(h,n)=>h.freq==='w'?`${n} ${pl(n,'semana')}`:h.freq==='s'?`${n} ${pl(n,'vez','vezes')}`:`${n} ${pl(n,'dia')}`;
export const hpc=v=>Math.round(v*100)+'%';
export const hxl=d=>`${d.getUTCDate()} ${MES[d.getUTCMonth()].slice(0,3)}`;
const hUnit=h=>h.unit?' '+esc(h.unit):'';
/* A força sobe a cada vez feita e cai devagar quando falha (multiplicador 0,5^(√freq/13), como no Loop):
   feito todo dia, chega a 80% em 30 dias e 96% em 60. "X por semana" conta o dia se os últimos 7 bateram a meta. */
function hScores(h,to=today()){
 const out=[],m=Math.pow(.5,Math.sqrt(h.freq==='w'?hN(h)/7:1)/13),t=today();let sc=0;
 for(let d=hStart(h);d<=to;d=addDays(d,1)){
  if(hSched(h,d)){
   let v=hVal(h,d);
   if(h.freq==='w'&&v<1){let c=0;for(let i=0;i<7;i++)if(hDone(h,addDays(d,-i)))c++;if(c>=hN(h))v=1}
   if(!(d===t&&v<1))sc=sc*m+v*(1-m);
  }
  out.push({d,v:sc});
 }
 return out;
}
const hScore=h=>{const s=hScores(h);return s.length?s[s.length-1].v:0};
function hStreak(h){
 const t=today(),st=hStart(h);let n=0;
 if(h.freq==='w'){let w=wkStart(t);if(wkCount(h,w)<hN(h))w=addDays(w,-7);while(w>=wkStart(st)&&wkCount(h,w)>=hN(h)){n++;w=addDays(w,-7)}return n}
 for(let d=hDone(h,t)?t:addDays(t,-1);d>=st;d=addDays(d,-1)){if(!hSched(h,d))continue;if(!hDone(h,d))break;n++}
 return n;
}
function hBest(h){
 const t=today(),st=hStart(h);let b=0,c=0;
 if(h.freq==='w'){for(let w=wkStart(st);w<=t;w=addDays(w,7)){if(wkCount(h,w)>=hN(h))b=Math.max(b,++c);else if(w!==wkStart(t))c=0}return b}
 for(let d=st;d<=t;d=addDays(d,1)){if(!hSched(h,d))continue;if(hDone(h,d))b=Math.max(b,++c);else if(d!==t)c=0}
 return b;
}
function hRate(h,N=30){
 const t=today(),a=addDays(t,-(N-1)),st=hStart(h),from=a>st?a:st;let due=0,done=0;
 for(let d=from;d<=t;d=addDays(d,1)){const ok=hDone(h,d);if(h.freq==='w'){if(ok)done++;continue}if(!hSched(h,d)||(d===t&&!ok))continue;due++;if(ok)done++}
 if(h.freq==='w')due=Math.max(1,Math.round(hN(h)*(daysBetween(from,t)+1)/7));
 return due?Math.min(1,done/due):null;
}
const hReps=h=>Object.keys(h.log||{}).filter(k=>hDone(h,k)).length;
/* o último dia previsto antes de hoje ficou sem fazer: "nunca falhe duas vezes" */
function hMissed(h){
 if(h.freq==='w')return false;const t=today(),st=hStart(h);if(!hSched(h,t)||hDone(h,t))return false;
 for(let d=addDays(t,-1),i=0;d>=st&&i<7;d=addDays(d,-1),i++)if(hSched(h,d))return !hDone(h,d);
 return false;
}
const hAllDone=()=>{const t=today(),L=hAct().filter(h=>hDue(h,t));return L.length>0&&L.every(h=>hDone(h,t))};
function hDayStat(L,ST,d){let du=0,dn=0;for(const h of L){if(d<ST.get(h))continue;const ok=hDone(h,d);if(h.freq==='w'){if(ok){du++;dn++}continue}if(!hSched(h,d))continue;du++;if(ok)dn++}return [dn,du]}

/* ---------- hábitos: pedaços da tela ---------- */
const hCheckSvg='<svg viewBox="0 0 24 24" class="h-chk-ic" aria-hidden="true"><path d="M5.5 12.5l4.2 4.2L18.5 7.5"/></svg>';
const hMinusSvg='<svg viewBox="0 0 24 24" class="h-pm-ic" aria-hidden="true"><path d="M6 12h12"/></svg>';
const hPlusSvg='<svg viewBox="0 0 24 24" class="h-pm-ic" aria-hidden="true"><path d="M12 6v12M6 12h12"/></svg>';
const hIsTime=h=>/^(min|mins|minuto|minutos|h|hr|hrs|hora|horas|seg|segs|segundo|segundos)$/i.test(String(h.unit||'').trim());
function hRingSvg(p,done){
 const C=100.53,dash=(Math.min(100,Math.max(0,p))/100*C).toFixed(1);
 return `<svg viewBox="0 0 40 40" class="h-ring${done?' on':''}" aria-hidden="true"><circle cx="20" cy="20" r="16" class="h-rt"/><circle cx="20" cy="20" r="16" class="h-rp" stroke-dasharray="${dash} ${C}"/>${done?'<path d="M14.5 20.4l3.6 3.6 7.4-7.8" class="h-rc"/>':''}</svg>`;
}
function hItem(h,compact){
 const t=today(),done=hDone(h,t),g=hGoal(h),raw=hRaw(h,t),miss=hMissed(h),p=Math.round(hVal(h,t)*100);
 const isTime=g>0&&hIsTime(h),isDots=g>0&&!isTime&&g<=12;
 let meta='';
 if(g)meta=`${raw} de ${g}${hUnit(h)}`;
 else if(h.freq==='w'){const c=wkCount(h,wkStart(t));meta=c>=hN(h)?`${c} de ${hN(h)} na semana`:`${c} de ${hN(h)} nesta semana`}
 else meta=done?'feito hoje':'ainda não';
 if(miss)meta+=` · <span class="h-miss">não falhe 2×</span>`;
 const prog=isDots?`<span class="h-dots" aria-hidden="true">${Array.from({length:g},(_,i)=>`<i class="${i<raw?(done?'on gold':'on'):''}"></i>`).join('')}</span>`
  :g&&!isTime?`<span class="hbar${done?' on':''}"><i style="width:${p}%"></i></span>`:'';
 let ctrl='';
 if(!g){
  ctrl=`<button type="button" class="hq hq-bool${done?' on':''}" data-act="hdo" data-id="${h.id}" aria-pressed="${done}" aria-label="${esc(h.name)}: ${done?'desmarcar hoje':'marcar como feito hoje'}">${done?hCheckSvg:''}</button>`;
 }else if(isTime){
  ctrl=`<div class="h-ctrls">${raw>0&&!done?`<button type="button" class="h-step" data-act="hinc" data-id="${h.id}" data-v="-1" aria-label="${esc(h.name)}: menos 1">${hMinusSvg}</button>`:''}${!done?`<button type="button" class="h-step" data-act="hinc" data-id="${h.id}" data-v="1" aria-label="${esc(h.name)}: mais 1">${hPlusSvg}</button>`:''}<button type="button" class="hq hq-ring${done?' on':''}" data-act="hdo" data-id="${h.id}" aria-pressed="${done}" aria-label="${esc(h.name)}: ${done?'desmarcar hoje':'marcar meta completa'}">${hRingSvg(p,done)}</button></div>`;
 }else if(done){
  ctrl=`<button type="button" class="hq hq-done on" data-act="hdo" data-id="${h.id}" aria-pressed="true" aria-label="${esc(h.name)}: desmarcar hoje">${hCheckSvg}</button>`;
 }else{
  ctrl=`<div class="h-ctrls">${raw>0?`<button type="button" class="h-step" data-act="hinc" data-id="${h.id}" data-v="-1" aria-label="${esc(h.name)}: menos 1">${hMinusSvg}</button>`:''}<button type="button" class="h-step h-plus" data-act="hinc" data-id="${h.id}" data-v="1" aria-label="${esc(h.name)}: mais 1">${hPlusSvg}</button></div>`;
 }
 return `<div class="hck${done?' on':''}${compact?' compact':''}" data-htype="${!g?'bool':isTime?'time':isDots?'dots':'bar'}">
 <button type="button" class="link grow h-main" data-act="hopen" data-id="${h.id}"><span class="h-top"><span class="ttl">${esc(h.name)}</span><span class="meta">${meta}</span></span>${prog}</button>
 ${ctrl}</div>`;
}
export function hToday(compact){
 const L=hAct(),t=today();
 if(!L.length)return '<p class="meta hoff">Nenhum hábito por aqui ainda.</p>';
 const on=L.filter(h=>hSched(h,t)),off=L.filter(h=>!hSched(h,t));
 const groups=['m','t','n',''].map(p=>[p,on.filter(h=>(h.part||'')===p)]).filter(g=>g[1].length),multi=groups.length>1&&!compact;
 return `<div class="hlist">${groups.map(([p,l])=>(multi?`<h3 class="hgrp">${HPART[p]}</h3>`:'')+l.map(h=>hItem(h,compact)).join('')).join('')}${!on.length?'<p class="meta hoff">Nenhum hábito previsto para hoje.</p>':''}${off.length?`<p class="meta hoff">Folga hoje: ${off.map(h=>esc(h.name)).join(', ')}</p>`:''}</div>`;
}
const hCellCls=(h,d,st,t)=>{const v=hVal(h,d);return v>=1?'on':v>0?'part':d>t?'fut':!hSched(h,d)?'off':d<st?'pre':d===t?'':'miss'};
function hWeek(L){
 const t=today(),days=Array.from({length:7},(_,i)=>addDays(t,i-6));
 const head=`<div class="wkr wkh" aria-hidden="true"><span class="wkh-sp"></span><div class="wkcells">${days.map(d=>`<span class="wkc${d===t?' today':''}">${WD1[parse(d).getDay()]}</span>`).join('')}</div></div>`;
 return `<div class="wkg">${head}${L.map(h=>{
  const st=hStart(h);
  return `<div class="wkr"><button type="button" class="link wkn" data-act="hopen" data-id="${h.id}" title="${esc(h.name)}"><span class="ttl">${esc(h.name)}</span></button><div class="wkcells">${days.map(d=>{const cls=hCellCls(h,d,st,t),v=hVal(h,d);
   return `<button type="button" class="cell ${cls}${d===t?' today':''}" style="--p:${Math.round(v*100)}" data-act="hlog" data-id="${h.id}" data-d="${d}" ${d>t?'disabled':''} aria-pressed="${v>=1}" aria-label="${esc(h.name)}, ${SEM[parse(d).getDay()]} ${fdate(d)}${v>=1?': feito':v>0?': parcial':cls==='off'?': folga':''}"></button>`}).join('')}</div></div>`}).join('')}</div>`;
}
function hWdays(L,weeks=12){
 const t=today(),a=addDays(t,-(weeks*7-1)),du=[0,0,0,0,0,0,0],dn=[0,0,0,0,0,0,0];
 for(const h of L){if(h.freq==='w')continue;const st=hStart(h);for(let d=a>st?a:st;d<=t;d=addDays(d,1)){if(!hSched(h,d))continue;const ok=hDone(h,d);if(d===t&&!ok)continue;const w=parse(d).getDay();du[w]++;if(ok)dn[w]++}}
 const r=du.map((n,i)=>n?dn[i]/n:null),tw=parse(t).getDay(),k=r.map((v,i)=>[v,i]).filter(x=>x[0]!=null);
 if(!k.length)return `<p class="meta">Aparece depois dos primeiros dias com hábitos diários ou de dias fixos.</p>`;
 const hi=k.reduce((a,b)=>b[0]>a[0]?b:a),lo=k.reduce((a,b)=>b[0]<a[0]?b:a);
 const tip=k.length>=3&&hi[0]-lo[0]>=.15?`Seu dia mais forte é ${SEM[hi[1]]} (${hpc(hi[0])}); o mais difícil, ${SEM[lo[1]]} (${hpc(lo[0])}). Vale planejar ${lo[1]===0||lo[1]===6?'o':'a'} ${SEM[lo[1]]} com mais cuidado.`:'Sua constância está parecida em todos os dias da semana.';
 const W=320,H=168,Lb=8,Rb=44,Tb=16,Bb=30,plotW=W-Lb-Rb,plotH=H-Tb-Bb;
 const yOf=v=>Tb+plotH-v*plotH;
 const grid=[0,.5,1].map(tk=>{
  const y=yOf(tk).toFixed(1);
  return `<line class="hig-cg" x1="${Lb}" x2="${W-Rb}" y1="${y}" y2="${y}"/><text class="hig-cy num" x="${W-Rb+6}" y="${(yOf(tk)+4).toFixed(1)}">${Math.round(tk*100)}%</text>`;
 }).join('');
 const slot=plotW/7,bw=Math.min(28,Math.max(14,slot*.56));
 const bars=r.map((v,i)=>{
  const val=v==null?0:v,cx=Lb+slot*i+slot/2,x=cx-bw/2,y=yOf(val),bh=Math.max(v==null?2:3,Tb+plotH-y);
  const isToday=i===tw,isTop=i===hi[1]&&v!=null;
  const valTxt=v==null?'sem dados':hpc(v)+' concluído';
  return `<g class="hig-bar-g${isToday?' is-today':''}${isTop?' is-top':''}${v==null?' is-empty':''}" data-idx="${i}" data-lbl="${esc(up1(SEM[i])+(isToday?' (hoje)':''))}" data-val="${esc(valTxt)}">
   <rect class="hig-bar" x="${x.toFixed(1)}" y="${y.toFixed(1)}" width="${bw.toFixed(1)}" height="${bh.toFixed(1)}" rx="6" ry="6"/>
   ${isToday?`<circle class="hig-bar-mark" cx="${cx.toFixed(1)}" cy="${Math.max(8,y-7).toFixed(1)}" r="3"/>`:''}
   <text class="hig-cx-lbl${isToday?' is-today':''}" x="${cx.toFixed(1)}" y="${H-10}" text-anchor="middle">${WD3[i]}</text>
  </g>`;
 }).join('');
 const tblRows=r.map((v,i)=>`<tr><td>${esc(up1(SEM[i]))}${i===tw?' (hoje)':''}</td><td class="num">${v==null?'—':hpc(v)}</td></tr>`).join('');
 return `<div class="hig-chart" data-hig-habchart="1">
  <p class="hig-chart-concl">${esc(tip)}</p>
  <div class="hig-chart-readout num" role="status" aria-live="polite">Toque ou arraste nas barras para inspecionar os dias</div>
  <svg class="hig-bar-svg" viewBox="0 0 ${W} ${H}" tabindex="0" role="img" aria-label="Constância por dia da semana. ${esc(tip)} Use setas esquerda e direita para ler cada dia.">${grid}${bars}</svg>
  <details class="hig-chart-tbl-det"><summary>Ver valores por dia</summary><table class="hig-chart-tbl"><thead><tr><th>Dia</th><th>Constância</th></tr></thead><tbody>${tblRows}</tbody></table></details>
 </div>`;
}
function hHeat(L){
 const t=today(),w0=addDays(wkStart(t),-52*7),ST=new Map(L.map(h=>[h,hStart(h)])),first=[...ST.values()].reduce((a,b)=>b<a?b:a,t);
 let cells='',mos='',col=0,act=0,perf=0,lastM=-1;
 for(let w=w0;w<=t;w=addDays(w,7),col++){
  const m=parse(addDays(w,6)).getMonth();if(m!==lastM){if(col<51&&(lastM!==-1||parse(addDays(w,6)).getDate()<=7))mos+=`<span style="grid-column:${col+1}/span 3">${MES[m].slice(0,3)}</span>`;lastM=m}
  for(let i=0;i<7;i++){const d=addDays(w,i);
   if(d>t){cells+='<i class="fu"></i>';continue}
   if(d<first){cells+=`<i class="pre" data-t="${fdy(d)}: antes dos seus hábitos"></i>`;continue}
   const [dn,du]=hDayStat(L,ST,d),r=du?dn/du:0,l=!dn?0:r>=1?4:r>=.67?3:r>=.34?2:1;if(dn)act++;if(du&&dn===du)perf++;
   cells+=`<i class="l${l}${d===t?' td':''}" data-t="${fdy(d)}: ${du?`${dn} de ${du} ${pl(du,'hábito')}`:'nenhum previsto'}"></i>`}
 }
 return [`<div class="heatw"><div class="heatsc"><div class="heat"><div class="hmo" aria-hidden="true">${mos}</div><div class="hwd" aria-hidden="true"><span></span><span>S</span><span></span><span>Q</span><span></span><span>S</span><span></span></div><div class="hgr" role="img" aria-label="Mapa do último ano: ${act} ${pl(act,'dia')} com hábitos feitos, ${perf} ${pl(perf,'dia completo','dias completos')}">${cells}</div></div></div><div class="htip" hidden></div><div class="hleg" aria-hidden="true">Menos<i class="l0"></i><i class="l1"></i><i class="l2"></i><i class="l3"></i><i class="l4"></i>Mais</div></div>`,act,perf];
}
function hCard(h,x){
 x=x||{sc:hScore(h),st:hStreak(h),rate:hRate(h)};
 const t=today(),dots=Array.from({length:14},(_,i)=>addDays(t,i-13)).map(d=>{const v=hVal(h,d);return `<i class="${v>=1?'on':v>0?'part':!hSched(h,d)?'off':''}"></i>`}).join('');
 return `<button type="button" class="hcard" data-act="hopen" data-id="${h.id}" style="--c:var(--${hc(h)})"><span class="hico">${hIco(h)}</span><span class="hct"><span class="ttl">${esc(h.name)}</span><span class="meta">${hFreqTxt(h)}${h.part?' · '+HPART[h.part].toLowerCase():''}${hGoal(h)?` · ${hGoal(h)}${hUnit(h)}`:''}</span></span>
 <span class="hstat"><span>Força</span><span class="hbar"><i style="width:${Math.round(x.sc*100)}%"></i></span><b>${hpc(x.sc)}</b></span><span class="hdots" aria-hidden="true">${dots}</span>
 <span class="meta hcf">${x.st?`${hStrTxt(h,x.st)} ${hSeg(h,x.st)}`:'Sem sequência agora'}${x.rate!=null?' · constância '+hpc(x.rate):''}</span></button>`;
}
function hEmpty(){
 return `<section class="card hnew hab-empty">
 <h2 class="hab-empty-t">Comece seu primeiro hábito</h2>
 <p class="meta m0">Uma versão de dois minutos já conta. Ligue a algo que você já faz todos os dias.</p>
 <div class="chips">${HTPL.map((x,i)=>`<button type="button" class="chip" data-act="hnewt" data-i="${i}">${hSvg(x.icon)}${x.name}</button>`).join('')}</div>
 <div><button type="button" class="btn hab-outline" data-act="new" data-mod="habits">${ic('plus')}Criar hábito</button></div></section>`;
}
function hInsight(L,stats,due,dn){
 if(due.length&&dn===due.length)return ['proud','Dia completo: todos os hábitos de hoje feitos. É assim que eles ficam fortes.'];
 const miss=L.find(hMissed);
 if(miss)return ['sleepy',`${miss.name} ficou para trás no último dia previsto. Tudo bem: um dia não apaga nada. A regra é não deixar virar dois.`];
 const rec=stats.filter(x=>x.st>=3&&x.st>=hBest(x.h)).sort((a,b)=>b.st-a.st)[0];
 if(rec)return ['proud',`${rec.h.name}: ${hStrTxt(rec.h,rec.st)} ${hSeg(rec.h,rec.st)}, seu recorde. Continue!`];
 if(L.every(h=>daysBetween(hStart(h),today())<21))return ['happy','Nas primeiras semanas, o que importa é aparecer. Uma versão de 2 minutos já conta.'];
 const top=stats.slice().sort((a,b)=>b.sc-a.sc)[0];
 return ['happy',`${top.h.name} é seu hábito mais forte (${hpc(top.sc)}). Em média, um hábito leva 66 dias para ficar automático.`];
}
/* Os cálculos pesados (força dia a dia, sequência, constância, mapa do ano e curva de 90 dias) ficam guardados
   até o hábito ou o dia mudar: marcar um hábito recalcula só ele, e não o histórico de todos. */
const hMemo=new Map();let hMemoAll={k:'',v:null};
const hSig=h=>today()+JSON.stringify([h.freq,hN(h),h.goal,h.start,h.days,h.log]);
function hCached(h,k,fn){const sig=hSig(h);let e=hMemo.get(h.id);if(!e||e.sig!==sig){e={sig,v:{}};hMemo.set(h.id,e)}return k in e.v?e.v[k]:(e.v[k]=fn())}
let HABV=null;
/* (vai para __init_habitos) */
function bindHabBarChart(){
 document.querySelectorAll('[data-hig-habchart="1"]:not([data-bound="1"])').forEach(box=>{
  box.dataset.bound='1';
  const svg=box.querySelector('svg.hig-bar-svg'),out=box.querySelector('.hig-chart-readout'),gs=[...box.querySelectorAll('.hig-bar-g')];
  if(!svg||!out||!gs.length)return;
  let cur=-1;
  const show=i=>{cur=Math.max(0,Math.min(gs.length-1,i));gs.forEach((g,k)=>g.classList.toggle('is-active',k===cur));out.textContent=`${gs[cur].dataset.lbl}: ${gs[cur].dataset.val}`};
  const clear=()=>{cur=-1;gs.forEach(g=>g.classList.remove('is-active'));out.textContent='Toque ou arraste nas barras para inspecionar os dias'};
  const fromX=cx=>{const r=svg.getBoundingClientRect();if(!r.width)return 0;return Math.floor(Math.max(0,Math.min(.999,(cx-r.left)/(r.width*.84)))*gs.length)};
  svg.addEventListener('pointerdown',e=>show(fromX(e.clientX)));
  svg.addEventListener('pointermove',e=>{if(e.buttons||e.pointerType==='mouse')show(fromX(e.clientX))});
  svg.addEventListener('pointerleave',e=>{if(e.pointerType==='mouse')clear()});
  svg.addEventListener('focus',()=>show(cur<0?0:cur));
  svg.addEventListener('blur',clear);
  svg.addEventListener('keydown',e=>{if(e.key!=='ArrowLeft'&&e.key!=='ArrowRight')return;e.preventDefault();e.stopPropagation();show(cur<0?0:(cur+(e.key==='ArrowRight'?1:-1)+gs.length)%gs.length)});
 });
}
export function drawHab(){
 const more=$('#hab-more');
 if(more&&!more.open)return;
 const c=$('#hch');
 if(c&&HABV&&HABV.pts.length>1){
  const p0=HABV.pts[0].v,p1=HABV.pts[HABV.pts.length-1].v,dif=Math.round((p1-p0)*100);
  const concl=dif>=3?`Força média subiu ${dif} pontos percentuais nos últimos ${HABV.pts.length} dias (agora em ${hpc(p1)}).`:dif<=-3?`Força média caiu ${Math.abs(dif)} pontos percentuais no período (agora em ${hpc(p1)}).`:`Força média estável em ${hpc(p1)} nos últimos ${HABV.pts.length} dias.`;
  lineChart(c,HABV.pts,{label:'Força média dos hábitos nos últimos 90 dias',concl,marks:HABV.marks,get:p=>p.v,fmt:hpc,tick:hpc,lo:0,hi:1,step:.25,xl:hxl,tip:p=>`<b>${lk}${hpc(p.v)} de força média</b><span>${p.d===today()?'hoje':fdy(p.d)}</span><span>${p.du?`${p.dn} de ${p.du} feitos no dia`:'nenhum previsto'}</span>`});
 }
 bindHabBarChart();
 const sc=$('.heatsc');if(sc)sc.scrollLeft=sc.scrollWidth;
 heatTip();
}
export function heatTip(){
 const g=$('.hgr'),tip=g&&g.closest('.heatw').querySelector('.htip');if(!g||!tip||g.dataset.tip)return;g.dataset.tip=1;
 const box=g.closest('.heatw');
 const show=e=>{const i=e.target.closest&&e.target.closest('i[data-t]');if(!i){tip.hidden=true;return}tip.textContent=i.dataset.t;tip.hidden=false;
  const r=i.getBoundingClientRect(),b=box.getBoundingClientRect(),tw=tip.offsetWidth,th=tip.offsetHeight;let y=r.top-b.top-th-6;if(y<0)y=r.bottom-b.top+6;
  tip.style.left=Math.max(0,Math.min(b.width-tw,r.left-b.left+r.width/2-tw/2))+'px';tip.style.top=y+'px'};
 g.addEventListener('pointerover',show);g.addEventListener('pointerdown',show);g.addEventListener('pointerleave',()=>{tip.hidden=true});
 box.querySelector('.heatsc').addEventListener('scroll',()=>{tip.hidden=true},{passive:true});
}
let habRT;/* (vai para __init_habitos) */

/* ---------- hábito: detalhe ---------- */
export function openHabit(id){
 const h=S.habits.find(x=>x.id===id);if(!h)return;
 ui.hm=ym(today());
 $('#layer').innerHTML=sheet(`<div class="hdet" data-h="${esc(id)}" style="--c:var(--${hc(h)})">${habBody(h)}</div>`,h.name,'div','','wide');
 requestAnimationFrame(drawHabD);
}
export function hRefresh(){const el=$('.hdet');if(!el)return;const h=S.habits.find(x=>x.id===el.dataset.h);if(!h)return;el.style.setProperty('--c',`var(--${hc(h)})`);el.innerHTML=habBody(h);drawHabD()}
function hCal(h){
 const [y,m]=ui.hm.split('-').map(Number),n=new Date(y,m,0).getDate(),t=today(),st=hStart(h);
 let cells='<span></span>'.repeat(new Date(y,m-1,1).getDay()),cnt=0;
 for(let i=1;i<=n;i++){const d=`${y}-${pad(m)}-${pad(i)}`,v=hVal(h,d),cls=hCellCls(h,d,st,t);if(v>=1)cnt++;
  cells+=`<button type="button" class="${cls}${d===t?' today':''}" style="--p:${Math.round(v*100)}" data-act="hlog" data-id="${h.id}" data-d="${d}" ${d>t?'disabled':''} aria-pressed="${v>=1}" aria-label="${fdate(d)}${v>=1?': feito':v>0?`: ${hRaw(h,d)} de ${hGoal(h)}`:cls==='off'?': folga':''}">${i}</button>`}
 return `<div class="hcalh"><button type="button" class="btn sm icon" data-act="hmes" data-n="-1" aria-label="Mês anterior">‹</button><b>${up1(MES[m-1])} ${y}</b><span class="meta">${cnt} ${pl(cnt,'dia feito','dias feitos')}</span><button type="button" class="btn sm icon" data-act="hmes" data-n="1" aria-label="Próximo mês" ${ui.hm>=ym(t)?'disabled':''}>›</button></div><div class="hcal">${WD1.map(w=>`<span class="wd">${w}</span>`).join('')}${cells}</div>`;
}
function habBody(h){
 const sc=hScore(h),st=hStreak(h),best=hBest(h),rate=hRate(h),reps=hReps(h),g=hGoal(h),age=daysBetween(hStart(h),today())+1;
 const chips=[hFreqTxt(h),h.part?HPART[h.part]:'',g?`Meta: ${g}${hUnit(h)} por dia`:'',h.arch?'Arquivado':''].filter(Boolean).map(c=>`<span class="chip">${c}</span>`).join('');
 const nm=/^.[a-zà-ú]/.test(h.name)?h.name.charAt(0).toLowerCase()+h.name.slice(1):h.name;
 const plan=h.cue?`<p class="hpl">Depois de <b>${esc(h.cue)}</b>, eu vou <b>${esc(nm)}</b>.</p>`:`<p class="hpl">Ligue este hábito a algo que você já faz, como “depois de tomar café, eu vou ${esc(nm)}”. <button type="button" class="link" data-act="hedit" data-id="${h.id}"><b>Definir gatilho</b></button></p>`;
 const ser=hScores(h);
 return `<div class="hdh"><span class="hico">${hIco(h)}</span><div><h2>${esc(h.name)}</h2><div class="chips">${chips}</div></div></div>
 ${plan}${h.why?`<p class="meta tight">Por quê: ${esc(h.why)}</p>`:''}
 <div class="figs sm"><div class="fig"><div class="k">Força</div><div class="v">${hpc(sc)}</div></div><div class="fig"><div class="k">Sequência</div><div class="v">${st}<span class="of"> ${h.freq==='w'?pl(st,'sem.','sem.'):h.freq==='s'?pl(st,'vez','vezes'):pl(st,'dia')}</span></div></div><div class="fig"><div class="k">Recorde</div><div class="v">${best}</div></div><div class="fig"><div class="k">Constância 30 dias</div><div class="v">${rate==null?'—':hpc(rate)}</div></div></div>
 <div class="hform"><div class="hfh"><span>Formação do hábito</span><b>${reps>=66?`${reps} repetições: passou da média`:`${reps} de ~66 repetições`}</b></div><span class="hbar big"><i style="width:${Math.min(100,reps/66*100).toFixed(1)}%"></i></span><p class="meta small">Num estudo da UCL, as pessoas levaram em média 66 dias para um hábito ficar automático (de 18 a 254, conforme a pessoa e o hábito). ${reps>=66?'Agora é manter: a força mostra se ele continua firme.':'Falhar um dia não atrapalhou; o que conta é repetir.'}</p></div>
 <h3 class="sh">Calendário</h3>${hCal(h)}${g?'<p class="meta small tight">Toque num dia para marcar a meta inteira ou limpar. A quantidade do dia de hoje se ajusta com − e + na lista.</p>':''}
 <h3 class="sh">Força ao longo do tempo</h3>${ser.length>1?'<div class="chart hchart"></div>':'<p class="meta">O gráfico aparece a partir do segundo dia.</p>'}<p class="meta small">${age} ${pl(age,'dia')} desde o início. Feito todo dia, um hábito chega a 80% de força em cerca de um mês.</p>
 ${h.freq!=='w'?`<h3 class="sh">Dias da semana</h3>${hWdays([h])}`:''}
 <div class="btns"><button type="button" class="btn danger" data-act="hdel" data-id="${h.id}">Excluir</button><span class="sp"></span><button type="button" class="btn" data-act="harch" data-id="${h.id}">${h.arch?'Reativar':'Arquivar'}</button><button type="button" class="btn pri" data-act="hedit" data-id="${h.id}">Editar</button></div>`;
}
function drawHabD(){
 const el=$('.hdet'),c=el&&el.querySelector('.hchart');if(!c)return;
 const h=S.habits.find(x=>x.id===el.dataset.h);if(!h)return;
 const s=hScores(h).slice(-180);if(s.length<2)return;
 lineChart(c,s,{label:'Força de '+h.name+' ao longo do tempo',get:p=>p.v,fmt:hpc,tick:hpc,lo:0,hi:1,step:.25,xl:hxl,tip:p=>`<b>${lk}${hpc(p.v)} de força</b><span>${p.d===today()?'hoje':fdy(p.d)}</span><span>${hDone(h,p.d)?'feito':hVal(h,p.d)>0?`${hRaw(h,p.d)} de ${hGoal(h)}${hUnit(h)}`:hSched(h,p.d)?'não feito':'folga'}</span>`});
}
/* marca um dia; dispara estrelas, recordes e o "dia completo" */
let habMilestoneT=0;
export function hSet(h,d,v,el,opts){
 clearTimeout(habMilestoneT);
 const t=today(),was=hDone(h,d),wasAll=hAllDone();
 h.log=Object.assign({},h.log);
 if(v>0)h.log[d]=hGoal(h)?v:true;else delete h.log[d];
 delete h.ex;save('habits');
 const now=hDone(h,d);
 if(el&&el.classList){
  const row=el.closest('.hck');
  if(now&&!was){el.classList.add('on','h-settle');if(row)row.classList.add('on')}
  else if(!now&&was){el.classList.remove('on','h-settle');if(row)row.classList.remove('on')}
 }
 let marco='';
 if(now&&!was){
  buzz(8);
  if(d===t){
   const st=hStreak(h),M=h.freq==='w'?[2,4,8,12,26,52]:h.freq==='s'?[5,10,20,30,50,100]:[3,7,14,21,30,50,66,100,200,365];
   const fresh=h.freq!=='w'||wkCount(h,wkStart(t))===hN(h);let msg='';
   if(fresh&&M.includes(st))msg=st===66&&h.freq!=='w'?`66 seguidos de ${h.name}: a média para um hábito ficar automático!`:`${hStrTxt(h,st)} ${hSeg(h)} de ${h.name}.`;
   else if(!wasAll&&hAllDone())msg='Dia completo! Todos os hábitos de hoje feitos.';
   marco=msg;
   if(msg&&!opts?.noToast)habMilestoneT=setTimeout(()=>toast(msg,null,'proud'),300);
  }
 }else if(v>0)buzz(5);
 if($('.hdet'))hRefresh();
 if(opts&&opts.sync)render();
 else softRender(now&&!was?220:0);
 return marco;
}
/* ---------- hábito: criar e editar ---------- */
export function openHabitForm(id,preset,back){
 const h=id?S.habits.find(x=>x.id===id):Object.assign({name:'',freq:'d',n:3,days:[1,2,3,4,5],color:'cyan',part:'',icon:'',goal:0,unit:'',cue:'',why:''},preset||{});
 if(!h)return;
 const fr=['d','s','w'].includes(h.freq)?h.freq:'d',days=hDays(h),col=hc(h),g=hGoal(h);
 const rd=(n,v,cur,l)=>`<label><input type="radio" name="${n}" value="${v}"${String(cur)===String(v)?' checked':''}>${l}</label>`;
 $('#layer').innerHTML=sheet(`<h2>${id?'Editar hábito':'Novo hábito'}</h2>
 ${id?'':`<div class="hfl"><span>Comece com um modelo</span><div class="chips">${HTPL.map((x,i)=>`<button type="button" class="chip" data-act="htpl" data-i="${i}" aria-pressed="${preset===x}">${hSvg(x.icon)}${x.name}</button>`).join('')}</div></div>`}
 <label for="f-name">Nome<input id="f-name" name="name" type="text" value="${esc(h.name)}" required autocomplete="off" maxlength="60" placeholder="Ex.: Ler 10 páginas"></label>
 <fieldset><legend>Frequência</legend><div class="seg">${rd('freq','d',fr,'Todo dia')}${rd('freq','s',fr,'Dias fixos')}${rd('freq','w',fr,'X por semana')}</div>
  <div class="hsub s"><div class="hdays">${[0,1,2,3,4,5,6].map(i=>`<label title="${up1(SEM[i])}"><input type="checkbox" name="days" value="${i}"${days.includes(i)?' checked':''} aria-label="${SEM[i]}"><span>${WD1[i]}</span></label>`).join('')}</div></div>
  <div class="hsub w"><div class="seg">${[1,2,3,4,5,6].map(i=>rd('n',i,hN(h),i+'×')).join('')}</div><span class="meta">Você escolhe os dias; vale bater a meta da semana (domingo a sábado).</span></div>
 </fieldset>
 <fieldset><legend>Quando</legend><div class="seg">${[['','Qualquer'],['m','Manhã'],['t','Tarde'],['n','Noite']].map(([v,l])=>rd('part',v,h.part||'',l)).join('')}</div></fieldset>
 <details id="hgoal"${g?' open':''}><summary>Meta de quantidade (opcional)</summary><div><div class="hrow2"><label for="f-goal">Por dia<input id="f-goal" name="goal" type="number" min="1" max="9999" step="1" inputmode="numeric" value="${g||''}" placeholder="Ex.: 8"></label><label for="f-unit">Unidade<input id="f-unit" name="unit" type="text" maxlength="20" value="${esc(h.unit||'')}" placeholder="copos, páginas, min"></label></div><p class="meta m0">Com meta, você marca aos poucos (+1) e o dia conta quando chega lá.</p></div></details>
 <details${h.cue||h.why?' open':''}><summary>Plano: gatilho e motivo</summary><div>
  <label for="f-cue">Depois de… (algo que você já faz)<input id="f-cue" name="cue" type="text" maxlength="120" value="${esc(h.cue||'')}" placeholder="tomar o café da manhã" autocomplete="off"></label>
  <label for="f-why">Por que isso importa para você?<textarea id="f-why" name="why" rows="2" maxlength="240">${esc(h.why||'')}</textarea></label>
  <p class="hhint">Ligar o hábito a algo que já acontece no seu dia ajuda a lembrar sem alarme. E comece por uma versão de 2 minutos: no começo, aparecer conta mais do que fazer muito.</p></div></details>
 ${hPick(h.name,h.icon,col)}
 <div class="btns">${id?'<button type="button" class="btn danger" data-act="del">Excluir</button>':''}<span class="sp"></span><button type="button" class="btn" data-act="close">Cancelar</button><button class="btn pri">Salvar</button></div>`,id?'Editar hábito':'Novo hábito','form',`style="--c:var(--${col})" data-form="habit" data-mod="habits" data-id="${id||''}"${back?' data-back="1"':''}`);
 setTimeout(()=>{const el=$('#f-name');el&&!id&&matchMedia('(pointer:fine)').matches&&el.focus()},40);
}
export function hPick(name,icon,col,fb='estrela'){
 const cur=hHas(icon)?icon:hEmo(icon);
 return `<details id="hicd"><summary>Ícone e cor <span class="hpv">${hSvg(cur||hAuto(name||'')||fb)}</span></summary><div>
  <div class="hisr"><label class="hauto" title="Escolhe pelo nome"><input type="radio" name="icon" value=""${cur?'':' checked'} aria-label="Automático pelo nome"><span><i class="hav">${hSvg(hAuto(name||'')||fb)}</i>Auto</span></label><input id="hisq" type="search" enterkeyhint="search" autocomplete="off" placeholder="Buscar: água, livro, treino…" aria-label="Buscar ícone"></div>
  <div class="hipk">${HI_CAT.map(([c,l])=>`<div class="hicg"><p class="hicat">${l}</p><div class="hicons">${HIK.filter(k=>HI[k][1]===c).map(k=>`<label title="${HI[k][0]}" data-s="${esc(norm(HI[k][0]+' '+l+' '+c+' '+HI[k][2]))}"><input type="radio" name="icon" value="${k}"${cur===k?' checked':''} aria-label="${HI[k][0]}"><span>${hSvg(k)}</span></label>`).join('')}</div></div>`).join('')}<p class="meta hino" hidden>Nenhum ícone com esse nome. Tente outra palavra ou deixe no Auto.</p></div>
  <div class="gcols">${GCOL.map(([c,l])=>`<label class="gcol" style="--c:var(--${c})" title="${l}"><input type="radio" name="color" value="${c}"${c===col?' checked':''} aria-label="${l}"><i></i></label>`).join('')}</div></div></details>`;
}
export function hPv(f){
 if(!f)return;
 const v=(f.querySelector('input[name=icon]:checked')||{}).value||'',a=hAuto((f.querySelector('#f-name')||{}).value||'')||(f.dataset.form==='deck'?'livro':'estrela'),c=(f.querySelector('input[name=color]:checked')||{}).value;
 const pv=f.querySelector('.hpv');if(pv)pv.innerHTML=hSvg(hHas(v)?v:a);
 const av=f.querySelector('.hav');if(av)av.innerHTML=hSvg(a);
 if(c&&GCOL.some(x=>x[0]===c))f.style.setProperty('--c','var(--'+c+')');
}
export function hFind(inp){
 const box=inp.form&&inp.form.querySelector('.hipk');if(!box)return;
 const q=norm(inp.value).trim().split(/\s+/).filter(Boolean);let any=0;
 box.querySelectorAll('.hicg').forEach(g=>{let n=0;g.querySelectorAll('label').forEach(l=>{const ok=q.every(w=>l.dataset.s.includes(w));l.hidden=!ok;if(ok)n++});g.hidden=!n;any+=n});
 const no=box.querySelector('.hino');if(no)no.hidden=!!any;
 box.scrollTop=0;
}
export function hTpl(f,x){
 if(!f||!x)return;
 const r=(n,v)=>f.querySelectorAll(`input[name="${n}"]`).forEach(i=>{i.checked=i.value===String(v)});
 f.querySelector('#f-name').value=x.name;r('icon',x.icon||'');r('color',x.color||'cyan');r('freq',x.freq||'d');r('n',x.n||3);r('part',x.part||'');
 f.querySelectorAll('input[name=days]').forEach(i=>{i.checked=(x.days||[1,2,3,4,5]).includes(+i.value)});
 f.querySelector('#f-goal').value=x.goal||'';f.querySelector('#f-unit').value=x.unit||'';f.querySelector('#hgoal').open=!!x.goal;
 hPv(f);
 f.querySelectorAll('[data-act=htpl]').forEach(c=>c.setAttribute('aria-pressed',c.dataset.i===String(HTPL.indexOf(x))));
 buzz(5);
}



/* ---------- página de hábitos: Dia e Últimos 7 dias ---------- */
const HAB_CHK_SVG='<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M6.5 12.5l3.6 3.6 7.4-7.6"/></svg>';
const HAB_MIN_SVG='<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M6 12h12"/></svg>';
const HAB_ADD_SVG='<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M12 6v12M6 12h12"/></svg>';
const HAB_HIST_SVG='<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M4 18.5h16"/><path d="M5.5 14.5l4-4 3.5 2.5 5.5-6"/><path d="M15.5 7h3v3"/></svg>';
const HAB_PART_IC={
 m:['ouro','<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M12 3.5v2.5M5.8 6.8l1.8 1.8M18.2 6.8l-1.8 1.8"/><path d="M7 15.5a5 5 0 0 1 10 0"/><path d="M3.5 15.5h17M6.5 19h11"/></svg>'],
 t:['ouro','<svg viewBox="0 0 24 24" aria-hidden="true"><circle cx="12" cy="12" r="4"/><path d="M12 3v2.5M12 18.5V21M5.6 5.6l1.8 1.8M16.6 16.6l1.8 1.8M3 12h2.5M18.5 12H21M5.6 18.4l1.8-1.8M16.6 7.4l1.8-1.8"/></svg>'],
 n:['gelo','<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M12.5 4a6.5 6.5 0 0 0 7.5 7.5 8.2 8.2 0 1 1-7.5-7.5z"/></svg>'],
 '':['gelo','<svg viewBox="0 0 24 24" aria-hidden="true"><circle cx="12" cy="12" r="8.5"/><path d="M12 7.5V12l3.2 2"/></svg>']
};
let habMoreOpen=false,habOutrosOpen=false,habRef='';
// Uma tela que ficou em segundo plano não pode gravar como “hoje” na data anterior.
function habVirouDia(){
 if(route()!=='habitos'||!habRef||habRef===today())return false;
 ui.hDia=null;
 render();
 return true;
}

function habDiaNaFaixa(d){
 if(typeof d!=='string'||!/^\d{4}-\d{2}-\d{2}$/.test(d))return false;
 if(ymd(parse(d))!==d)return false;
 const t=today(),minD=addDays(t,-6);
 return d>=minD&&d<=t;
}
function habDiaAtual(t=today()){
 const d=ui.hDia;
 if(typeof d==='string'&&/^\d{4}-\d{2}-\d{2}$/.test(d)&&ymd(parse(d))===d){
  const minD=addDays(t,-6);
  if(d>=minD&&d<=t)return d;
 }
 return t;
}
function habDiaRotulo(d,t=today()){
 const dt=parse(d);
 if(d===t)return `Hoje, ${dt.getDate()} de ${MES[dt.getMonth()]}`;
 return `${up1(SEM[dt.getDay()])}, ${dt.getDate()} de ${MES[dt.getMonth()]}`;
}
function habFaixaRotulo(days){
 const d0=parse(days[0]),d6=parse(days[6]);
 if(d0.getMonth()===d6.getMonth())return `${d0.getDate()} a ${d6.getDate()} de ${MES[d6.getMonth()]}`;
 return `${d0.getDate()} de ${MES[d0.getMonth()].slice(0,3)} a ${d6.getDate()} de ${MES[d6.getMonth()].slice(0,3)}`;
}
function habDiaToast(d,t=today()){
 if(d===t)return 'hoje';
 if(d===addDays(t,-1))return 'ontem';
 const dt=parse(d);
 return `${WD3[dt.getDay()].toLowerCase()}, ${dt.getDate()} de ${MES[dt.getMonth()].slice(0,3)}`;
}
function habAplicarComDesfazer(h,d,next,el){
 const hid=h.id,g=hGoal(h);
 const hadPrev=!!(h.log&&Object.hasOwn(h.log,d));
 const prevRaw=hadPrev?h.log[d]:undefined;
 const marco=hSet(h,d,next,el,{noToast:true,sync:true});
 const registrado=h.log[d];
 const diaTxt=habDiaToast(d);
 const unitTxt=h.unit?' '+h.unit:'';
 const msg=g
  ?(next>0?`${h.name}: ${next}/${g}${unitTxt} (${diaTxt})`:`${h.name} limpo (${diaTxt})`)
  :(next>0?`${h.name} marcado (${diaTxt})`:`${h.name} desmarcado (${diaTxt})`);
 toast(marco?`${marco} · ${diaTxt}`:msg,()=>{
  const cur=S.habits.find(x=>x.id===hid);
  if(!cur||cur.arch||hGoal(cur)!==g||cur.log?.[d]!==registrado){toast('O registro mudou. Confira o dia antes de ajustar.');return}
  const vBack=!hadPrev?0:prevRaw===true?(g?true:1):(+prevRaw||0);
  hSet(cur,d,vBack,null,{noToast:true,sync:true});
 });
}
export function openHabitQty(h,d){
 if(!h||h.arch||!habDiaNaFaixa(d))return;
 const g=hGoal(h);if(!g)return;
 const cur=hRaw(h,d),t=today(),unitTxt=h.unit?' '+esc(h.unit):'';
 $('#layer').innerHTML=sheet(`<h2>${esc(h.name)}</h2>
 <p class="meta m0">${esc(habDiaRotulo(d,t))} · meta ${g}${unitTxt}</p>
 <label for="h-qtd">Quantidade${h.unit?` (${esc(h.unit)})`:''}<input id="h-qtd" name="qtd" type="text" inputmode="numeric" pattern="[0-9]*" autocomplete="off" enterkeyhint="done" value="${cur}" aria-describedby="h-qtd-hint"></label>
 <p class="meta tight" id="h-qtd-hint">Inteiro de 0 a 9999. Use 0 para limpar o dia.</p>
 <p class="err" id="h-qtd-err" role="alert"></p>
 <div class="btns"><button type="button" class="btn" data-act="close">Cancelar</button><span class="sp"></span><button type="submit" class="btn pri">Salvar</button></div>`,
 `Registrar ${h.name}`,'form',`data-form="habqtd" data-id="${esc(h.id)}" data-d="${esc(d)}" novalidate`,'hab-qtd-dlg');
 setTimeout(()=>{const inp=$('#h-qtd');if(inp){try{inp.focus();inp.select()}catch(e){}}},40);
}
export function habQtyInput(el){
 if(!el||!el.hasAttribute('aria-invalid'))return;
 el.removeAttribute('aria-invalid');
 el.setAttribute('aria-describedby','h-qtd-hint');
 const er=el.form&&el.form.querySelector('#h-qtd-err');
 if(er)er.textContent='';
}
export function habSaveQty(f){
 const id=f.dataset.id,d=f.dataset.d,h=S.habits.find(x=>x.id===id&&!x.arch);
 const inp=f.querySelector('#h-qtd'),err=f.querySelector('#h-qtd-err');
 if(!h||!hGoal(h)||!habDiaNaFaixa(d)||d<hStart(h)){closeLayer();return}
 const raw=String(inp?inp.value:'').trim();
 if(!raw||!/^\d+$/.test(raw)){
  if(err)err.textContent='Informe um número inteiro entre 0 e 9999.';
  if(inp){inp.setAttribute('aria-invalid','true');inp.setAttribute('aria-describedby','h-qtd-err');try{inp.focus()}catch(e){}}
  return;
 }
 const n=Number(raw);
 if(!Number.isSafeInteger(n)||n<0||n>9999){
  if(err)err.textContent='Informe um número inteiro entre 0 e 9999.';
  if(inp){inp.setAttribute('aria-invalid','true');inp.setAttribute('aria-describedby','h-qtd-err');try{inp.focus()}catch(e){}}
  return;
 }
 if(inp){inp.removeAttribute('aria-invalid');inp.setAttribute('aria-describedby','h-qtd-hint')}
 if(err)err.textContent='';
 const hadPrev=!!(h.log&&Object.hasOwn(h.log,d)),curVal=hRaw(h,d);
 closeLayer();
 if(n===curVal&&((n>0&&hadPrev)||(n===0&&!hadPrev)))return;
 habAplicarComDesfazer(h,d,n,null);
}
export function habAct(a,b){
 if(habVirouDia())return;
 if(a==='hmodo'){
  const v=b.dataset.v;
  if(v!=='dia'&&v!=='7d')return;
  if(ui.hModo===v)return;
  ui.hModo=v;
  render();
  return;
 }
 if(a==='hdia'){
  const d=b.dataset.d;
  if(!habDiaNaFaixa(d))return;
  if(ui.hDia===d&&ui.hModo==='dia')return;
  ui.hDia=d===today()?null:d;ui.hModo='dia';habOutrosOpen=false;
  render();
  return;
 }
 if(a==='hhoje'){
  ui.hDia=null;ui.hModo='dia';habOutrosOpen=false;
  render();
  return;
 }
 const id=b.dataset.id,d=b.dataset.d;
 if(!id||!habDiaNaFaixa(d))return;
 const h=S.habits.find(x=>x.id===id&&!x.arch);
 if(!h||d<hStart(h))return;
 if(a==='hquant'){openHabitQty(h,d);return}
 if(a==='hmarcar'){
  const g=hGoal(h),next=hDone(h,d)?0:(g||1);
  habAplicarComDesfazer(h,d,next,b);
  return;
 }
 if(a==='hpasso'){
  const step=Number(b.dataset.v);
  if(step!==1&&step!==-1)return;
  const cur=hRaw(h,d),next=Math.max(0,Math.min(9999,cur+step));
  if(next===cur)return;
  habAplicarComDesfazer(h,d,next,b);
  return;
 }
}
function habTimeRingSvg(v){
 const C=59.69,dash=(Math.min(1,Math.max(0,v))*C).toFixed(2);
 return `<span class="hab-ck-parcial" aria-hidden="true"><svg viewBox="0 0 24 24"><circle class="aro-trilho" cx="12" cy="12" r="9.5"/><circle class="aro-prog" cx="12" cy="12" r="9.5" stroke-dasharray="${dash} ${C}" transform="rotate(-90 12 12)"/></svg></span>`;
}
function habDiaRow(h,d,mv=null){
 const g=hGoal(h),raw=hRaw(h,d),v=hVal(h,d),done=v>=1,isTime=g>0&&hIsTime(h);
 const unitTxt=h.unit?' '+esc(h.unit):'',unitAria=h.unit?' '+h.unit:'';
 let dir='';
 if(!g){
  const wk=h.freq==='w'?`<span class="hab-meta hab-num">${wkCount(h,wkStart(d))}/${hN(h)} na semana</span>`:'';
  const icEl=done?`<span class="hab-ck-feito" aria-hidden="true">${HAB_CHK_SVG}</span>`:'<span class="hab-ck-vazio" aria-hidden="true"></span>';
  dir=`${wk}<button type="button" class="hab-alvo" data-act="hmarcar" data-id="${h.id}" data-d="${d}" aria-pressed="${done}" aria-label="${esc(h.name)}: ${done?'desmarcar':'marcar como feito'}">${icEl}</button>`;
 }else if(isTime){
  const icEl=done?`<span class="hab-ck-feito" aria-hidden="true">${HAB_CHK_SVG}</span>`:v>0?habTimeRingSvg(v):'<span class="hab-ck-vazio" aria-hidden="true"></span>';
  dir=`<button type="button" class="hab-contagem-btn hab-num${done?' feito':''}" data-act="hquant" data-id="${h.id}" data-d="${d}" aria-label="${esc(h.name)}: ajustar quantidade, ${raw} de ${g}${esc(unitAria)}">${raw}/${g}${unitTxt}</button><button type="button" class="hab-alvo" data-act="hmarcar" data-id="${h.id}" data-d="${d}" aria-pressed="${done}" aria-label="${esc(h.name)}: ${done?'desmarcar':'completar meta'}">${icEl}</button>`;
 }else{
  dir=`<button type="button" class="hab-alvo" data-act="hpasso" data-id="${h.id}" data-d="${d}" data-v="-1" ${raw<=0?'disabled':''} aria-label="${esc(h.name)}: diminuir 1"><span class="hab-ctrl-disc" aria-hidden="true">${HAB_MIN_SVG}</span></button><button type="button" class="hab-contagem-btn hab-num${done?' feito':''}" data-act="hquant" data-id="${h.id}" data-d="${d}" aria-label="${esc(h.name)}: editar quantidade, ${raw} de ${g}${esc(unitAria)}">${raw}/${g}${unitTxt}</button><button type="button" class="hab-alvo" data-act="hpasso" data-id="${h.id}" data-d="${d}" data-v="1" ${raw>=9999?'disabled':''} aria-label="${esc(h.name)}: adicionar 1"><span class="hab-ctrl-disc ouro" aria-hidden="true">${HAB_ADD_SVG}</span></button>`;
 }
 const emMover=!!(mv&&estaEmModoMover('habits',mv.groupKey));
 const mvHtml=mv?moverControlesHTML('habits',mv.groupKey,h.id,mv.idx,mv.total,h.name):'';
 return `<div class="hab-row${done?' feito':''}${emMover?' is-mover':''}" data-hig-item="${esc(h.id)}"><button type="button" class="hab-nome-btn" data-act="hopen" data-id="${h.id}"><span class="hab-nome">${esc(h.name)}</span></button><div class="hab-dir">${emMover?mvHtml:dir}</div></div>`;
}
function habDiaView(L,days,selD,t){
 const strip=`<div class="hab-faixa-dias" role="group" aria-label="Últimos sete dias">${days.map(d=>{
  const dt=parse(d),wd=dt.getDay(),on=d===selD;
  return `<button type="button" class="hab-dia-cel${on?' ativo':''}${d===t?' hoje':''}" data-act="hdia" data-d="${d}" aria-pressed="${on}"${d===t?' aria-current="date"':''} aria-label="${up1(SEM[wd])}, ${dt.getDate()} de ${MES[dt.getMonth()]}${d===t?' (hoje)':''}"><span class="hab-dia-sem">${WD3[wd]}</span><span class="hab-dia-num hab-num">${dt.getDate()}</span></button>`;
 }).join('')}</div>`;
 const disponiveis=L.filter(h=>selD>=hStart(h));
 const on=disponiveis.filter(h=>hSched(h,selD)),off=disponiveis.filter(h=>!hSched(h,selD));
 const groups=['m','t','n',''].map(p=>[p,on.filter(h=>(h.part||'')===p)]).filter(g=>g[1].length);
 const multi=groups.length>1;
 let body='';
 if(groups.length){
  body=groups.map(([p,list])=>{
   const gKey=p||'q';
   const gLbl=HPART[p]||'Hábitos';
   const ord=ordenarLocal('habits',gKey,list);
   const bar=moverBarraHTML('habits',gKey,gLbl);
   const rows=`<div class="hab-grupo" data-hig-group="${esc(gKey)}" data-hig-group-label="${esc(gLbl)}">${ord.map((h,idx)=>habDiaRow(h,selD,{groupKey:gKey,idx,total:ord.length})).join('')}</div>`;
   if(!multi)return `<section class="hab-sec hab-sec-solo" aria-label="Hábitos">${bar}${rows}</section>`;
   const [tone,svg]=HAB_PART_IC[p]||HAB_PART_IC[''];
   return `<section class="hab-sec" aria-label="${HPART[p]}"><div class="hab-sec-cab"><span class="hab-sec-ic ${tone}" aria-hidden="true">${svg}</span><h2 class="hab-sec-rot">${HPART[p]}</h2></div>${bar}${rows}</section>`;
  }).join('');
 }else{
  body=`<div class="hig-empty"><p class="hig-empty-ttl">Nenhum hábito previsto</p><p class="hig-empty-sub">${selD===t?'Você pode criar um hábito novo ou ajustar os dias da semana.':'Nenhum hábito estava agendado para este dia.'}</p><button type="button" class="btn pri hig-empty-cta" data-act="${selD===t?'new':'hhoje'}"${selD===t?' data-mod="habits"':''}>${selD===t?`${ic('plus')}<span>Novo hábito</span>`:'<span>Voltar para hoje</span>'}</button></div>`;
 }
 const offHasLog=off.some(h=>hVal(h,selD)>0);
 const outros=off.length?`<details class="hab-outros" id="hab-outros"${habOutrosOpen||offHasLog?' open':''}><summary><span class="hab-outros-lbl">Outros dias</span><span class="hab-hist-chev" aria-hidden="true">${ic('down')}</span></summary><div class="hab-grupo hab-outros-grupo">${off.map(h=>habDiaRow(h,selD)).join('')}</div></details>`:'';
 return `${strip}${body}${outros}`;
}
function habGradeParcialSvg(v,raw){
 const C=69.12,dash=(Math.min(1,Math.max(0,v))*C).toFixed(2);
 const numTxt=raw>99?'99+':String(raw);
 return `<span class="hab-g-parcial" aria-hidden="true"><svg viewBox="0 0 28 28"><circle class="aro-trilho" cx="14" cy="14" r="11"/><circle class="aro-prog" cx="14" cy="14" r="11" stroke-dasharray="${dash} ${C}" transform="rotate(-90 14 14)"/></svg><span class="hab-cel-num hab-num">${numTxt}</span></span>`;
}
function habGradeView(L,days,ST,t){
 const domIdx=days.findIndex((d,i)=>i>0&&parse(d).getDay()===0);
 const cab=`<div class="hab-g-cab" aria-label="Datas da semana">${days.map((d,i)=>{
  const dt=parse(d),isT=d===t,sep=i===domIdx?' hab-dom-sep':'';
  return `<span class="hab-g-dia${isT?' hoje':''}${sep}"${isT?' aria-current="date"':''}><span class="hab-g-dia-sem">${isT?'Hoje':WD3[dt.getDay()]}</span><span class="hab-g-dia-num hab-num">${dt.getDate()}</span></span>`;
 }).join('')}</div>`;
 const rows=L.map(h=>{
  const st=ST.get(h),g=hGoal(h),act=g?'hquant':'hmarcar';
  const cells=days.map((d,i)=>{
   const v=hVal(h,d),raw=hRaw(h,d),done=v>=1,sched=hSched(h,d),before=d<st;
   const sep=i===domIdx?' hab-dom-sep':'';
   let inner='',stTxt='';
   if(done){inner=`<span class="hab-g-feito" aria-hidden="true">${HAB_CHK_SVG}</span>`;stTxt='feito'}
   else if(v>0){inner=habGradeParcialSvg(v,raw);stTxt=`${raw} de ${g}${h.unit?' '+h.unit:''}`}
   else if(!sched||before){inner='<span class="hab-g-traco" aria-hidden="true"></span>';stTxt=!sched?'dia livre':'antes do início'}
   else{inner='<span class="hab-g-vazio" aria-hidden="true"></span>';stTxt='sem registro'}
   const dt=parse(d);
   return `<button type="button" class="cell hab-g-cel${sep}" ${before||(!sched&&!raw)?'disabled':''} data-act="${act}" data-id="${h.id}" data-d="${d}" aria-pressed="${done}" aria-label="${esc(h.name)}, ${WD3[dt.getDay()]} ${dt.getDate()}: ${esc(stTxt)}">${inner}</button>`;
  }).join('');
  return `<div class="hab-g-hab"><button type="button" class="hab-g-nome" data-act="hopen" data-id="${h.id}">${esc(h.name)}</button><div class="hab-g-fila">${cells}</div></div>`;
 }).join('');
 return `<section class="hab-grade-card wkg" aria-label="Grade dos últimos sete dias">${cab}${rows}</section>`;
}

// o que este arquivo executa ao abrir o app, na ordem original (chamado pelo main.js)
export function __init_habitos() {
 V.habitos=()=>{
  const L=hAct(),A=S.habits.filter(h=>h.arch),t=today();
  const newBtn=`<button type="button" class="btn dk hab-new-btn" data-act="new" data-mod="habits">${ic('plus')}Novo hábito</button>`;
  const arch=A.length?`<div class="harch"><button type="button" class="btn sm" data-act="harchs" aria-expanded="${!!ui.harch}">${ui.harch?'Esconder arquivados':'Arquivados ('+A.length+')'}</button>${ui.harch?`<div class="hcards">${A.map(h=>hCard(h)).join('')}</div>`:''}</div>`:'';
  if(!L.length){HABV=null;return `<div class="wrap hab-page"><header class="hab-cab"><h1 class="hab-ttl">Hábitos</h1><div class="hab-cab-dir">${newBtn}</div></header>${hEmpty()}${arch?`<section class="hab-sec">${arch}</section>`:''}</div>`}
  const modo=ui.hModo==='7d'?'7d':'dia';
  if(habRef!==t)ui.hDia=null;
  habRef=t;
  const selD=habDiaAtual(t);
  const days=Array.from({length:7},(_,i)=>addDays(t,i-6));
  const ser=new Map(L.map(h=>[h,hCached(h,'sc',()=>hScores(h))])),ST=new Map(L.map(h=>[h,hStart(h)]));
  const stats=L.map(h=>{const s=ser.get(h);return {h,sc:s.length?s[s.length-1].v:0,st:hCached(h,'st',()=>hStreak(h)),rate:hCached(h,'rate',()=>hRate(h))}});
  const avg=stats.reduce((a,x)=>a+x.sc,0)/L.length,rs=stats.filter(x=>x.rate!=null),rate=rs.length?rs.reduce((a,x)=>a+x.rate,0)/rs.length:null;
  const m0=ym(t)+'-01';let mon=0;for(const h of L)for(const k in h.log||{})if(k>=m0&&k<=t&&hDone(h,k))mon++;
  /* força média por dia nos últimos 90 dias (só conta hábitos que já existiam no dia) */
  const allK=L.map(h=>h.id+hSig(h)).join('#');
  if(hMemoAll.k!==allK){
   const maps=L.map(h=>{const m={};for(const p of ser.get(h))m[p.d]=p.v;return [h,m]}),pts=[];
   for(let d=addDays(t,-89);d<=t;d=addDays(d,1)){let s=0,n=0;for(const [h,m] of maps){if(d<ST.get(h))continue;s+=m[d]||0;n++}if(n){const [a,b]=hDayStat(L,ST,d);pts.push({d,v:s/n,dn:a,du:b})}}
   hMemoAll={k:allK,v:{pts,hh:hHeat(L)}};
  }
  const {pts,hh}=hMemoAll.v;
  HABV={pts,marks:L.map(h=>({d:ST.get(h),label:esc(h.name)+' começou',icon:HI[hIc(h)][3]})).filter(m=>m.d>pts[0]?.d&&m.d<=t)};
  const [heat,act,perf]=hh;
  const seg=`<div class="hab-seg" role="group" aria-label="Modo de visualização"><button type="button" class="hab-seg-btn${modo==='dia'?' ativo':''}" data-act="hmodo" data-v="dia" aria-pressed="${modo==='dia'}">Dia</button><button type="button" class="hab-seg-btn${modo==='7d'?' ativo':''}" data-act="hmodo" data-v="7d" aria-pressed="${modo==='7d'}">7 dias</button></div>`;
  const dataBar=modo==='dia'
   ?`<div class="hab-data-bar"><p class="hab-data-ttl hab-num">${esc(habDiaRotulo(selD,t))}</p>${selD!==t?'<button type="button" class="hab-link-hoje" data-act="hhoje">Hoje</button>':''}</div>`
   :`<div class="hab-data-bar"><p class="hab-data-ttl hab-num">${esc(habFaixaRotulo(days))}</p></div>`;
  const ordenados=['m','t','n',''].flatMap(p=>ordenarLocal('habits',p||'q',L.filter(h=>(h.part||'')===p)));
  const mainView=modo==='7d'?habGradeView(ordenados,days,ST,t):habDiaView(L,days,selD,t);
  const kpis=`<div class="hab-kpis"><div class="hab-kpi"><span class="hab-kpi-k">Força média</span><span class="hab-kpi-v hab-num">${hpc(avg)}</span></div><div class="hab-kpi"><span class="hab-kpi-k">Constância 30 dias</span><span class="hab-kpi-v hab-num">${rate==null?'—':hpc(rate)}</span></div><div class="hab-kpi"><span class="hab-kpi-k">Feitos no mês</span><span class="hab-kpi-v hab-num">${mon}</span></div></div>`;
  return `<div class="wrap hab-page">
  <header class="hab-cab"><h1 class="hab-ttl">Hábitos</h1><div class="hab-cab-dir">${newBtn}${seg}</div></header>
  ${dataBar}
  ${mainView}
  <details class="hab-more" id="hab-more"${habMoreOpen?' open':''}><summary><span class="hab-hist-ic" aria-hidden="true">${HAB_HIST_SVG}</span><span class="hab-hist-lbl">Evolução e histórico</span><span class="hab-hist-chev" aria-hidden="true">${ic('down')}</span></summary>
   <div class="hab-more-body">
    ${kpis}
    <div class="hab-block"><h3 class="hab-h2">Evolução (90 dias)</h3>${pts.length>1?'<div class="chart hchart" id="hch"></div>':'<p class="meta">O gráfico aparece a partir do segundo dia.</p>'}</div>
    <div class="hab-block"><h3 class="hab-h2">Dias da semana</h3>${hWdays(L)}</div>
    <div class="hab-block"><h3 class="hab-h2">Mapa do ano</h3>${heat.replace('<div class="hleg" aria-hidden="true">',`<div class="hleg"><span class="hls">${act} ${pl(act,'dia com hábito feito','dias com hábito feito')} · ${perf} ${pl(perf,'dia completo','dias completos')}</span><span aria-hidden="true" class="hlk">`).replace('Mais</div></div>','Mais</span></div></div>')}</div>
    ${arch}
   </div>
  </details></div>`;
 };
 document.addEventListener('visibilitychange',()=>{if(!document.hidden)habVirouDia()});
 addEventListener('pageshow',habVirouDia);
 let emHab=route()==='habitos';
 addEventListener('hashchange',()=>{
  const agora=route()==='habitos';
  if(agora!==emHab){
   ui.hModo='dia';
   ui.hDia=null;
   habMoreOpen=false;
   habOutrosOpen=false;
   emHab=agora;
  }
 });
 addEventListener('resize',()=>{clearTimeout(habRT);habRT=setTimeout(()=>{if(route()==='habitos')drawHab();drawHabD()},150)});
 document.addEventListener('toggle',e=>{
  if(!e.target)return;
  if(e.target.id==='hab-more'){habMoreOpen=e.target.open;if(e.target.open)requestAnimationFrame(drawHab)}
  else if(e.target.id==='hab-outros'){habOutrosOpen=e.target.open}
 },true);
}
