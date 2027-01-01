/* O título de uma resposta diz o ASSUNTO. Sai do que já está gravado, sem chamar o modelo. Contrato em ../regras/COLUNA-DA-ESQUERDA.md
   ASSUNTO(eu, antes, conversa, vocab, resposta) -> {t, de}. eu: a mensagem que gerou a resposta. antes: o último trabalho citado nesta conversa nas últimas 12 h; só vale se a pergunta ou o começo da resposta citar uma palavra dele. conversa: o nome dela */
const ASSUNTO=(()=>{
  const chao=t=>t.normalize('NFD').replace(/\p{M}/gu,'').toLowerCase()
  // o começo que não diz nada: cumprimento, elogio, muleta de fala
  const MULETA=/^(?:(?:ei|oi|ola|opa|bom dia|boa tarde|boa noite|boa|bom|beleza|blz|otimo|otima|perfeito|top demais|top|show|legal|certo|ok|okay|sim|isso ai|exatamente|entendi|entendo|cara|po|poxa|ah|ahh|eh|e|ai|entao|tipo|assim|tipo assim|alias|bem|calma|rami|ami|hermes|ficou (?:muito |bem )?(?:bom|boa|legal|excelente|otimo|absurdo de bom)|fechado|combinado|pode ser|suave|enfim|agora|mas|por exemplo|uma duvida|duvida|me tira uma duvida|obrigado|valeu|na verdade|eu queria saber|queria saber|eu quero saber|quero saber|voce acha que|acha que|sera que|voce pode|voce consegue|consegue|tem como|pode|me fala|me diz|me explica|me ajuda aqui|me ajuda|me conta|me mostra|me traz|da uma olhada (?:em|no|na|nisso)?|ve se)(?=[\s,.!?:;]|$)[\s,.!?:;]*)+/
  // palavra que não carrega assunto
  const VAZIA=new Set('a o as os um uma uns umas de da do das dos em no na nos nas e ou que se por pra para pro com sem ao aos eu tu ele ela eles elas voce voces gente me te lhe nos meu minha meus minhas seu sua seus suas dele dela deles isso isto esse essa esses essas este esta estes estas aquele aquela nisso disso daqui dali ali aqui ai la ja so tb tambem mais menos muito muita muitos pouco bem mal nao sim como quando onde qual quais quem quanto quanta quantos quantas porque foi vai vou ser era sao esta estao estou to ta tao tem tinha ter ha faz fez fazer feito fica ficou ficar pode podemos poder quero queria quer acho acha sei saber sabe ver vi viu olha da dar deu dei coisa coisas tipo assim entao ainda agora depois antes hoje ontem amanha tudo todos toda todas nada algo alguma algum outro outra outros outras mesmo mesma ate sobre vez vezes hora horas favor pfv bom boa legal melhor pior certo certa errado continua continuar segue seguir vamos vem veio ir indo usar usando precisa preciso precisar esperar espera manda mandar bota botar poe por pega pegar tira tirar falar falando fala disse diz entrega entregar status termino expectativa perfeito aprovado beleza parar roda rodar rodando comeca comecar deixa deixar seguimos'.split(' '))
  const PRONOME=/\b(?:isso|isto|disso|nisso|dele|dela|deles|nele|nela|esse ai|essa ai|dessa|desse|as duas|os dois|as cinco|e quais|e qual)\b/
  const pesa=t=>[...new Set((chao(t).match(/[a-z0-9]{3,}/g)||[]).filter(p=>!VAZIA.has(p)&&!/^\d+$/.test(p)))].length
  const maiuscula=t=>t?t[0].toUpperCase()+t.slice(1):t
  function limpa(f){f=f.trim();for(let v=0;v<3;v++){const m=chao(f).match(MULETA);if(!m||!m[0])break;f=f.slice(m[0].length).trim()}return f}
  // pergunta inteira, curta, que não depende da frase anterior. Fala solta não vira título: ditada, ela sai torta
  const PENDE=/^(?:e|mas|ou|que|entao|ai|so|ja|quais?|quanto falta|como (?:ta|esta|foi|ficou)(?: indo)?)\b.{0,14}$|\b(?:esse|essa|esses|essas|este|esta|ali|la|ai|aqui|tbm|tambem|mesmo assim|ele|ela|eles|elas|mais alguma|outra coisa|voce (?:falou|disse|mandou))\b/
  const inteira=f=>{const n=chao(f);return/\?$/.test(f)&&f.length>=16&&f.length<=64&&f.split(' ').length>=4&&pesa(f)>=2&&!PRONOME.test(n)&&!PENDE.test(n)}
  // vocab: palavras dos nomes de trabalhos e conversas que já existem. Pergunta sem nenhuma delas não diz de que se trata
  const palavras=t=>(chao(t).match(/[a-z0-9]{3,}/g)||[]).filter(p=>!VAZIA.has(p)&&!/^\d+$/.test(p)).map(p=>p.replace(/s$/,''))
  const cita=(tit,tx)=>{const v=new Set(palavras(tx));return palavras(tit).some(p=>p.length>3&&v.has(p))}
  const f=(eu,antes,conversa,vocab,resp='')=>{
    const ag=eu.match(/^\[\[app\]\]\s*O agente "(.+?)" (?:terminou|falhou|parou)/);if(ag)return{t:maiuscula(ag[1].replace(/^Progresso:\s*/,'')),de:'trabalho'}
    const tx=eu.replace(/\[\[[^\]]*\]\]/g,' ').replace(/https?:\/\/\S+/g,' ')
    for(const f0 of tx.split(/(?<=[.!?])\s+|\n+/)){const f=limpa(f0).replace(/\s+/g,' ').replace(/\?+$/,'?');if(inteira(f)&&!/(?:né|ne|entendeu|certo|viu|sabe)\?$/i.test(f)&&(!vocab||palavras(f).some(p=>vocab.has(p))))return{t:maiuscula(f),de:'pergunta'}}
    return antes&&cita(antes,tx+' '+resp.slice(0,260))?{t:antes,de:'trabalho anterior'}:{t:conversa,de:'conversa'}}
  f.vocab=nomes=>new Set(nomes.flatMap(palavras));return f
})()
