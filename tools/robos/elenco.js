// O ELENCO em arte de terminal. Cada robo e um punhado de caracteres de bloco: um caractere tem 2 x 2 pedacos, e cada pedaco e duas vezes mais alto que largo.
// Quem e quem: ALTO DA CABECA = tipo de trabalho  |  COR = equipe  |  PES = modelo  |  TAMANHO e bracos = agente (o ajudante e pequeno e sem bracos)
// O que ele faz AGORA e o simbolo ao lado. Nada desliza nem gira de verdade: tudo e troca de quadros.
const ROBO=(()=>{
  const h2=x=>[1,3,5].map(i=>parseInt(x.slice(i,i+2),16)),mix=(a,b,t)=>'#'+h2(a).map((v,i)=>Math.round(v+(h2(b)[i]-v)*t).toString(16).padStart(2,'0')).join('')
  // cores chapadas; todas com contraste de 3 para 1 ou mais no claro e no carvao
  const TINTA='#2B1A25',ROSA='#D4176A',CORES={anil:'#5570D6',mostarda:'#AD7F1E',coral:'#D35C68',ceu:'#3787BE',ameixa:'#A45FA0',lilas:'#8D74D8',ardosia:'#6F7D9E',cacau:'#9A7159'},ORDEM=Object.keys(CORES),R=Object.fromEntries(ORDEM.map(k=>[k,{c:CORES[k]}]))
  // ---------- desenho. '#' corpo, 'o' tinta, '+' traco (muda com o tema), 'r' rosa de acao, 'w' o que vai sobre o rosa. x em pedacos (1), y em pedacos (2)
  const COR=(k,r)=>({'#':r?.c,o:TINTA,'+':'var(--rt)',r:'var(--ac)',w:'var(--on)'})[k]
  function pinta(lin,r,x0=0,y0=0){const d={};lin.forEach((l,j)=>{for(let i=0;i<l.length;){const k=l[i];if(k==='.'){i++;continue}let n=1;while(l[i+n]===k)n++;d[k]=(d[k]||'')+`M${x0+i} ${(y0+j)*2}h${n}v2h${-n}z`;i+=n}});return Object.entries(d).map(([k,p])=>`<path d="${p}" fill="${COR(k,r)}"/>`).join('')}
  const caixa=(x,y,w,h,k,r)=>`<path d="M${x} ${y*2}h${w}v${h*2}h${-w}z" fill="${COR(k,r)}"/>`
  const risco=(d,k,r,w=1)=>`<path d="${d}" fill="none" stroke="${COR(k,r)}" stroke-width="${w}" stroke-linecap="square"/>`
  // quadros de uma peca, com o tempo do ciclo inteiro. FIXO = um quadro so (prancha)
  let FIXO=null;const q=(fs,ms,cl='')=>fs.length===1?fs[0]:FIXO!=null?fs[FIXO%fs.length]:`<g class="q q${fs.length} ${cl}" style="--ms:${ms}ms">${fs.map((f,i)=>`<g class="i${i}">${f}</g>`).join('')}</g>`
  // ---------- alto da cabeca: linhas 0 e 1, mais a linha 2 quando ela muda. 26 de largura; o corpo vai de 4 a 21
  const CHEIA='....##################....',hastes=(a,x,w,L)=>[2,1].map(n=>{const l=Array(L).fill('.');x.forEach((p,i)=>{if(a[i]>=n)l.fill('#',p,p+w)});return l.join('')})
  const barras=(a,x,w,passo,r)=>a.map((h,i)=>caixa(x+i*passo,2-h,w,h,'+',r)).join(''),folha=(x,w,a,y=0)=>caixa(x,y-.4,w,2.4-y,'+')+a.map((l,i)=>`<path d="M${x+1.4} ${y*2+.5+i*1.7}h${l}v.8h${-l}z" fill="var(--bg)"/>`).join('')
  const CAB={
    luneta:{nome:'Luneta',faz:'pesquisa',um:1,alto:[['................####++....','..............######......',CHEIA],['..................####++..','................######....',CHEIA]],mini:['........###+..','......####....']},
    chave:{nome:'Chave',faz:'código e consertos',alto:[['....#######....#######....','....######......######....','....#######....#######....'],['....########..########....','....#######....#######....','....########..########....']],mini:['..####..####..','..###....###..']},
    datilo:{nome:'Datilo',faz:'textos e relatórios',alto:[['','','..#####################+..'],['','','..#####################+..'],['','','..#####################+..']],enf:[[7,5],[4,7],[7,3]].map(a=>folha(8,10,a)),mini:['','.############.'],enfm:folha(4,6,[])},
    barras:{nome:'Barras',faz:'planilhas e dinheiro',alto:[['','',CHEIA],['','',CHEIA],['','',CHEIA]],enf:[[.5,1,1.5,2],[1,.5,2,1.5],[.5,1.5,1,2]].map(a=>barras(a,5,3,4.4)),mini:['',''],enfm:barras([.7,1.3,2],2.5,2,3.5)},
    ponteiro:{nome:'Ponteiro',faz:'testes e conferências',alto:[['.........########.........','......##############......',CHEIA]],visor:1,mini:['....######....','..##########..']},
    lapis:{nome:'Lápis',faz:'imagem e desenho',fino:1,alto:[['............++............','..........++++++..........','........##########........']],mini:['......++......','....######....']},
    carteiro:{nome:'Carteiro',faz:'sites, contas e recados',fenda:1,alto:[['+++++.....................','....+.##############......',CHEIA],['..........................','+++++.##############......',CHEIA]],mini:['+++...........','..+########...']},
    chaleira:{nome:'Chaleira',faz:'um pouco de tudo',bico:1,alto:[['........##########........','......##..........##......',CHEIA]],mini:['....######....','..##......##..']}
  },OFICIOS=Object.keys(CAB),FINA='......##############......',cabeca=(c,r)=>pinta(Array(3).fill(c.fino?FINA:CHEIA),r,0,3),tronco=(c,r)=>c.fino?caixa(8,6.5,10,1.5,'#',r):caixa(6,6.5,14,1.5,'#',r)
  // ---------- olhos, em tinta direto no corpo. Altos e separados; a Luneta tem um so, em forma de lente
  function olhos(t,r,c,k=0){const um=c.um;if(um){const v={vivo:3.5,baixo:3.85,cima:2.9,pede:3.5}[t];if(v){const dx=t==='vivo'?[0,2,0,-2][k]:0;return caixa(10,2.5,6,3,'o')+caixa(9,3,8,2,'o')+caixa(12+dx,v,2,1,'#',r)}}
    const xs=um?[13]:c.fino?[10,16]:[9,17],sb=c.fenda?.45:0,e=(y,h)=>xs.map(x=>caixa(x-(um?3:1),y-sb,um?6:2,h,'o')).join('')
    return {vivo:()=>e(3,2),baixo:()=>e(4,1.4),cima:()=>e(2.7,1.6),pede:()=>e(2.7,2.6),pisca:()=>e(4,.5),meio:()=>e(4,1),dorme:()=>e(4.5,.5),feliz:()=>xs.map(x=>risco(um?`M10.6 9.8L13 6.6L15.4 9.8`:`M${x-1.7} ${9.2-sb*2}L${x} ${6.8-sb*2}L${x+1.7} ${9.2-sb*2}`,'o',r,1.2)).join(''),xis:()=>xs.map(x=>risco(`M${x-1.4} ${6.6-sb*2}l2.8 2.8M${x+1.4} ${6.6-sb*2}l-2.8 2.8`,'o',r,1.2)).join('')}[t]()}
  // ---------- pes, linhas 8 e 9: pesado anda, medio roda, leve flutua, de outra casa vem de esteira
  const pe=(l,y=8)=>r=>pinta(l,r,0,y),PES={opus:[['.......###......###.......','.......###......###.......'],['.......###......###.......','.......###................'],['.......###......###.......','.......###......###.......'],['.......###......###.......','................###.......']].map(l=>pe(l)),sonnet:[['......++.++....++.++......','......+++++....+++++......'],['......+++++....+++++......','......++.++....++.++......']].map(l=>pe(l)),haiku:[pe(['.........++....++.........'],8),pe(['.........++....++.........'],9)],outro:[['.....++.+++.+++.+++.+.....','......++++++++++++++......'],['.....+.+++.+++.+++.++.....','......++++++++++++++......']].map(l=>pe(l))}
  const PMS={opus:720,sonnet:420,haiku:560,outro:480},familia=m=>/opus|fable/i.test(m)?'opus':/sonnet/i.test(m)?'sonnet':/haiku/i.test(m)?'haiku':'outro',PASSO={opus:'anda',sonnet:'roda',haiku:'flutua',outro:'esteira'}
  const pes=(f,r,anda)=>anda?q(PES[f].map(p=>p(r)),PMS[f]):PES[f][0](r)
  // ---------- o simbolo ao lado: o que ele faz agora. Em x 24 a 31, y 4 a 7
  const X=24,lin=(y,w,x=X)=>risco(`M${x+.5} ${y}h${w-1}`,'+',null,.9),VISTO=['.......++','.....++..','++.++....','..++.....']
  const giro=k=>{const p=[[0,0],[2,0],[4,0],[4,1],[4,2],[2,2],[0,2],[0,1]];return p.map(([x,y],i)=>(i-k+8)%8<4?caixa(X+1+x,4+y,2,1,'+'):caixa(X+1.6+x,4.3+y,.8,.4,'+')).join('')}
  const moldura=risco(`M${X+.5} 6.5h7v9h-7z`,'+',null,.9)
  const ACAO={
    lendo:()=>q([0,1,2].map(k=>[0,1,2].map(i=>i===k?caixa(X,4+i*1.4,8,1,'+'):lin(9+i*2.8,[8,6,7][i])).join('')),1500),
    escrevendo:()=>q([[1,3],[0,0],[0,3],[0,6],[1,0]].map(([l,w])=>(l?lin(9,8):w?lin(9,w):'')+(l&&w?lin(13,w):'')+caixa(X+w+(w?.6:0),l?5.5:3.5,2,2,'+')).concat(),1600),
    pesquisando:()=>q([[0,0],[1,0],[1,.5],[0,.5]].map(([x,y])=>pinta(['.++++...','++..++..','.++++...','....+++.'],null,X+x,3.75+y)),1600),
    rodando:()=>q([0,1,2,3,4,5,6,7].map(giro),960),
    testando:()=>q([2,3,0,1].map(n=>[0,1,2].map(i=>(i<n?caixa(X,4+i*1.4,2,1,'+'):lin(9+i*2.8,2))+lin(9+i*2.8,5,X+3)).join('')),1800),
    navegando:()=>q([3,5,1.5].map(w=>moldura+caixa(X,3,8,1,'+')+caixa(X+1.5,5.4,w,.9,'+')),1500),
    olhando:()=>q([5.2,2].map(x=>moldura+caixa(X+x,4,1.3,.6,'+')+pinta(['...+....','..+++.+.','.++++++.'],null,X,4.8)),1500),
    pensando:()=>q([3,0,1,2].map(n=>[0,1,2].map(i=>i<n?caixa(X+i*3,5.5,2,1,'+'):'').join('')),1600),
    chamando:()=>q([0,.5,1].map(y=>pinta(['.++++++.','..++++..','...++...'],null,X,4+y)),1100)}
  const SIN={vez:()=>q([pinta(['++++++++','..++++..','..+..+..','++++++++'],null,X,4),pinta(['++++++++','..+..+..','..++++..','++++++++'],null,X,4)],2200),
    pede:()=>q([0,.5].map(y=>caixa(X,y,8,4,'r')+risco(`M${X+2.2} ${y*2+2.8}V${y*2+1.7}H${X+5.8}V${y*2+3.9}H${X+4}V${y*2+4.9}`,'w',null,1.2)+caixa(X+3.4,y+3,1.2,.6,'w')+caixa(X,y+4,1.5,1.6-y,'+')),1000),
    pronto:()=>pinta(VISTO,null,X-1,3),falhou:()=>q([pinta(['++','++','..','++'],null,X+4,3.5),''],1300),parado:()=>pinta(['++..++','++..++'],null,X,7.5),quieto:()=>q([caixa(X,7,4,1,'+'),''],1200)}
  // ---------- estados: o = olhos, s = sinal ao lado, ac = acao fixa
  const EST={trabalhando:{o:'vivo'},pensando:{o:'cima',ac:'pensando'},esperando:{o:'baixo',ac:'chamando',porta:1},vez:{o:'meio',s:'vez',imovel:1},pede:{o:'pede',s:'pede'},pronto:{o:'feliz',s:'pronto',imovel:1},falhou:{o:'xis',s:'falhou',imovel:1},parado:{o:'dorme',s:'parado',imovel:1,senta:1},quieto:{o:'meio',s:'quieto',imovel:1}}
  const OLHO_ACAO={lendo:'baixo',escrevendo:'baixo',testando:'baixo',navegando:'baixo',olhando:'baixo'},W=32,H=21
  const casca=(cls,o,w,h,dentro)=>`<svg class="${cls}" ${o.w?`width="${o.w}" height="${(o.w*h/w).toFixed(1)}"`:''} viewBox="0 -1 ${w} ${h}" shape-rendering="crispEdges" ${o.alt?`role="img" aria-label="${o.alt}"`:'aria-hidden="true"'}>${dentro}</svg>`
  const comQuadro=(o,f)=>{const a=FIXO;FIXO=o.quadro??null;try{return f()}finally{FIXO=a}}
  const agente=(o={})=>comQuadro(o,()=>{const r=R[o.cor]||R.anil,cab=CAB[o.oficio]||CAB.chaleira,fam=familia(o.modelo||'opus'),st=EST[o.est]?o.est:'trabalhando',e=EST[st],mexe=st==='trabalhando',ac=mexe?(ACAO[o.acao]?o.acao:'rodando'):e.ac,ol=o.olho||(mexe?OLHO_ACAO[ac]||'vivo':e.o)
    const cls=`bot bot-a est-${st} ac-${ac||'nada'} pe-${fam} of-${o.oficio}`,bico=cab.bico?pinta(['##....','.##...','..##..'],r,0,1.5):''
    const cb=cabeca(cab,r),tr=tronco(cab,r),fenda=cab.fenda?caixa(9,5.15,8,.4,'o'):'',al=i=>pinta(cab.alto[i],r)+(cab.enf?cab.enf[i]:'')
    if(o.fraco)return casca(cls,o,W,H,`<g class="fraco">${al(0)}${cb}${tr}${bico}${olhos('dorme',r,cab)}${pes(fam,r,false)}</g>`)
    const alto=q((mexe?cab.alto:[0]).map((_,i)=>al(i)),cab.alto.length*430),pisca=FIXO==null&&['vivo','baixo','cima','pede'].includes(ol)
    const aberto=cab.um&&mexe&&ol==='vivo'?q([0,1,2,3].map(k=>olhos('vivo',r,cab,k)),2400):olhos(ol,r,cab),cara=pisca?`<g class="q qb"><g class="i0">${aberto}</g><g class="i1">${olhos('pisca',r,cab)}</g></g>`:aberto
    const extra=fenda+(cab.visor?caixa(9,.9,8,1.2,'o')+q((mexe?[14,12.4,10,12.4]:[12.4]).map(x=>caixa(x,.9,1.3,1.2,'#',r)),1700):cab.bico&&mexe?q([caixa(0,.5,1,.7,'+'),caixa(1,-.3,1,.7,'+'),''],1300):'')
    const mx=cab.fino?2:0,b=(a,c,x=3+mx)=>caixa(x,a,2,1,'#',r)+caixa(24-x,c,2,1,'#',r),bracos=st==='pronto'?q([2.5,3.5].map(y=>b(y,y,1+mx)),760,'fim'):st==='pede'?caixa(3+mx,6.5,2,1,'#',r)+caixa(22.5,5,1.5,1,'#',r):mexe?q([b(7,6.3),b(6.3,7)],ac==='escrevendo'?320:640):['falhou','parado'].includes(st)?b(7,7):b(6.6,6.6)
    const porta=e.porta||o.porta?caixa(10,6.9,6,1.1,'o')+(o.cap?caixa(12,7.1,2,.7,'+'):''):''
    // falhou: as linhas de cima saem do lugar, como tela com defeito
    const fig=st==='falhou'?`${tr}${bracos}<g transform="translate(3 0)">${al(0)}${bico}${cb}${cara}${extra}</g>`:`${tr}${bracos}${alto}${cb}${bico}${cara}${extra}${porta}`
    const corpo=e.senta?`<g transform="translate(0 4)">${fig}</g>`:pes(fam,r,!e.imovel)+(fam==='haiku'?`<g class="${e.imovel||FIXO!=null?'':'sobe'}" transform="translate(0 -1)">${fig}</g>`:fig)
    return casca(cls,o,W,H,corpo+(e.s?SIN[e.s]():ac?ACAO[ac]():''))})
  // ---------- ajudante: tres linhas de caracteres, sem bracos. A celula e a mesma do agente
  const PM={opus:['...##....##...','...##.........','...##....##...','.........##...'],sonnet:['...++....++...','..+++....+++..'],haiku:['....+.........','........+.....'],outro:['..+.++.++.++..','..++.++.++.+..']},mw=14,mh=13
  const mini=(o={})=>comQuadro(o,()=>{const r=R[o.cor]||R.anil,cab=CAB[o.oficio]||CAB.chaleira,fam=familia(o.modelo||'haiku'),st=o.est||'trabalhando',anda=st==='trabalhando',xs=cab.um?[7]:[4.5,9.5],w=cab.um?4:2
    const ab=(y,h)=>xs.map(x=>caixa(x-w/2,y,w,h,'o')).join(''),cara={recebe:()=>ab(2.3,1.3),entrega:()=>xs.map(x=>risco(`M${x-1.2} 7.6L${x} 5.8L${x+1.2} 7.6`,'o',r,1)).join(''),falhou:()=>xs.map(x=>risco(`M${x-1} 5.6l2 2M${x+1} 5.6l-2 2`,'o',r,1)).join(''),fila:()=>ab(3.4,.5),parado:()=>ab(3.4,.5)}[st==='pronto'?'entrega':st]?.()||(FIXO==null?`<g class="q qb"><g class="i0">${ab(2.7,1.4)}</g><g class="i1">${ab(3.4,.5)}</g></g>`:ab(2.7,1.4))
    const corpo=pinta(['..##########..','..##########..','..##########..'],r,0,2),alto=pinta(cab.mini,r)+(cab.enfm||''),pe=fam==='haiku'?q((anda?[10.6,11.4]:[10.6]).map(y=>risco(`M4.5 ${y}h1M8.5 ${y}h1`,'+',r,.9)),560):anda?q(PM[fam].map(l=>pinta([l],r,0,5)),PMS[fam]):pinta([PM[fam][0]],r,0,5),leve=fam==='haiku'&&!['fila','parado'].includes(st)
    const fig=(st==='falhou'?`${corpo}<g transform="translate(2 0)">${alto}${pinta(['..##########..'],r,0,2)}</g>`:alto+corpo)+cara,cls=`bot bot-m est-${st} pe-${fam} of-${o.oficio}`
    return casca(cls,o,mw,mh,st==='fila'?`<g class="fraco">${fig}</g>`:pe+(leve?`<g class="${anda&&FIXO==null?'sobe':''}" transform="translate(0 -1)">${fig}</g>`:fig))})
  // ---------- na fila: ainda nao foi escrito na tela, so a sombra chapada dele
  const ovo=(o={})=>agente({...o,est:'quieto',fraco:1,quadro:0})
  // ---------- programa sem IA: o proprio terminal, com cursor. Nao tem olho: nao pensa
  const programa=({w,quadro}={})=>comQuadro({quadro},()=>casca('bot bot-p',{w},mw,mh,`${pinta(['++++++++++++++','+............+','+............+','+............+','+............+','++++++++++++++'])}${risco('M3 4l2 1.9l-2 1.9','+',null,1)}${q([caixa(6.5,3.4,3.5,.6,'+'),''],1100)}`))
  // ---------- a tarefa: um pacotinho de blocos. Fechado desce, aberto sobe com o visto
  const capsula=({cor='anil',aberta=false,w=26}={})=>`<svg class="cap" width="${w}" height="${w}" viewBox="-1 -1 10 10" shape-rendering="crispEdges" aria-hidden="true">${aberta?pinta(['##....##','########','.######.'],R[cor],0,1.4)+pinta(['....++','+.++..','.+....'],null,1,-.4):pinta(['.######.','########','########','.######.'],R[cor])+caixa(0,1.8,8,.45,'o')}</svg>`
  // ---------- nascimento: tipo pelo pedido, cor livre na ordem, pes pelo modelo. Nunca muda depois
  const PISTAS=[['carteiro',/^progresso|e-?mail|mandar|reserv|login|conta\b|cadastr|banco|comprar|agendar|recado|mensagem/i],['ponteiro',/test|confer|valid|revis|audit|medi[rç]|prova\b|ensai/i],['chave',/consert|corrig|bug|erro|c[oó]digo|program|servidor|instala(dor|r o)|app\b|api\b|site novo|publicar|implement/i],['lapis',/imagem|desenh|arte|maquete|visual|[ií]cone|capa|tela|v[ií]deo|anima/i],['luneta',/pesquis|procur|busc|ach(ar|a)\b|barat|hotel|compar|vaga|radar|levantar|refer[eê]ncia|\bler\b/i],['barras',/planilha|gasto|extrato|dinheiro|finan|soma|tabela|dados|estat|calcul|or[cç]amento/i],['datilo',/resum|escrev|texto|relat[oó]rio|plano|nota|roteiro|proposta|documento|aula/i]]
  const oficioDe=(t='',obj='')=>{for(const s of [t,obj])for(const [k,re] of PISTAS)if(re.test(s))return k;return 'chaleira'}
  const hash=s=>{let h=2166136261;for(const c of String(s)){h^=c.charCodeAt(0);h=Math.imul(h,16777619)}return h>>>0}
  const nasce=({id,titulo='',objetivo='',modelo='opus'},vivos=[])=>{const usadas=vivos.map(v=>v.cor);return {oficio:oficioDe(titulo,objetivo),cor:ORDEM.find(c=>!usadas.includes(c))||ORDEM[hash(id)%ORDEM.length],pes:familia(modelo)}}
  const CHEIO={datilo:['........##########........','........##########........'],barras:['..................###.....','.........###..###.###.....']},inteiro=of=>[...(CHEIO[of]?[...CHEIO[of],CAB[of].alto[0][2]]:CAB[of].alto[0]).map(l=>l.replace(/\+/g,'#')),...Array(3).fill(CAB[of].fino?FINA:CHEIA),'......##############......','......##############......','.......###......###.......','.......###......###.......']
  const silhueta=(of,w=70,f='var(--vg)',justa=0)=>`<svg class="bot-s" width="${w}" height="${(w*H/(justa?26:W)).toFixed(1)}" viewBox="0 -1 ${justa?26:W} ${H}" shape-rendering="crispEdges" aria-hidden="true">${pinta(inteiro(of),{c:f})}${CAB[of].bico?pinta(['##....','.##...','..##..'],{c:f},0,1.5):''}</svg>`
  // o mesmo desenho em caracteres de verdade, como sairia num terminal
  const emTexto=of=>{const l=inteiro(of).map(x=>[...x]);for(const y of [3,4])for(const x of CAB[of].um?[10,11,12,13,14,15]:CAB[of].fino?[9,10,15,16]:[8,9,16,17])l[y][x]='.';const s=[];for(let y=0;y<l.length;y+=2){let t='';for(let x=0;x<26;x+=2)t+=' ▘▝▀▖▌▞▛▗▚▐▜▄▙▟█'[[l[y][x],l[y][x+1],l[y+1][x],l[y+1][x+1]].reduce((a,c,i)=>a+(c!=='.'?1<<i:0),0)];s.push(t.trimEnd())}return s.join('\n')}
  return {agente,mini,ovo,programa,capsula,silhueta,nasce,oficioDe,familia,PASSO,CAB,OFICIOS,CORES,ORDEM,R,mix,TINTA,ROSA,ACAO,EST,emTexto,RAZAO:H/W,MEIO:13/W,PEITO:[13/W,.71]}
})()
if(typeof module!=='undefined')module.exports=ROBO
