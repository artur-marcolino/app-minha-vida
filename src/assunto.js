// Minha Vida · o assunto de cada resposta: o título que ele lê na lista da Mesa do computador. Regras em docs/nativo/MESA.md, "A Mesa do computador".
// Vale o primeiro que servir: o nome do trabalho que acabou; o que a Rami escreveu em [[assunto: ...]]; a pergunta dele; o último trabalho citado; o nome da conversa. Nada aqui chama o modelo.

/* ---------- as marcas que ela põe no fim da resposta ---------- */
const MARCAS = /[ \t]*\[\[\s*(?:t[íi]tulo|assunto|destaque)\s*:[^\]\n]*\]\][ \t]*/gi, UMA = /\[\[\s*assunto\s*:\s*([^\]\n]{1,200})\]\]/gi;
/** Tira [[titulo]], [[assunto]] e [[destaque]] do texto: nenhum deles é para ler nem para ouvir. */
export const semMarcas = t => String(t ?? '').replace(MARCAS, '').replace(/\s+$/, '');
export const MAX_ASSUNTO = 80;
/** O que ela escreveu, limpo. Vale o último. Vazio: não escreveu, ou não disse nada. */
export function lerAssunto(t) {
  const m = [...String(t ?? '').matchAll(UMA)].at(-1); if (!m) return '';
  const x = m[1].replace(/[*_`#"“”]/g, '').replace(/\s+/g, ' ').trim().replace(/[.;:,!]+$/, ''); if (x.length < 6 || /^\.*$/.test(x) || pesa(x) < 1) return '';
  return maiuscula(x.length <= MAX_ASSUNTO ? x : x.slice(0, MAX_ASSUNTO + 1).replace(/\s+\S*$/, ''));
}
/** Vai junto da instrução do título, em toda conversa, e fica no cache. */
export const INSTRUCAO_ASSUNTO = 'No fim de toda resposta escreva também [[assunto: ...]], com 3 a 8 palavras que digam do que esta resposta trata para quem só lê isso numa lista ("Dificuldade do chefe da segunda fase"); não o resultado, nem o nome da conversa. O app esconde.';

/* ---------- a regra para quando ela não escreveu (aprovada com a maquete em 31/12/2026) ---------- */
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
export const vocabulario = nomes => new Set(nomes.flatMap(palavras));
/** O nome do trabalho, quando a mensagem é o app contando que ele acabou. */
export const trabalhoDe = eu => { const m = String(eu ?? '').match(/^\[\[app\]\]\s*O (?:agente|trabalho) "(.+?)" (?:terminou|falhou|parou)/); return m ? maiuscula(m[1].replace(/^Progresso:\s*/, '')) : ''; };
/** eu: a mensagem que gerou a resposta. antes: o último trabalho contado nesta conversa nas últimas 12 h. dela: o que ela escreveu. Vazio = vale o nome da conversa, que pode mudar depois. */
export function assuntoDe({ eu = '', dela = '', antes = '', vocab = null, resposta = '' }) {
  const t = trabalhoDe(eu); if (t) return t; if (dela) return dela;
  const tx = eu.replace(/\[\[[^\]]*\]\]/g, ' ').replace(/https?:\/\/\S+/g, ' ');
  for (const f0 of tx.split(/(?<=[.!?])\s+|\n+/)) { const f = limpa(f0).replace(/\s+/g, ' ').replace(/\?+$/, '?'); if (inteira(f) && !/(?:né|ne|entendeu|certo|viu|sabe)\?$/i.test(f) && (!vocab || palavras(f).some(p => vocab.has(p)))) return maiuscula(f); }
  return antes && cita(antes, tx + ' ' + resposta.slice(0, 260)) ? antes : '';
}

/* ---------- a linha do resultado ---------- */
const CABE = 42; // letras que cabem na linha, a 15 px, nas três larguras
const SOLTO = /^(?:(?:sim|pronto|feito|certo|claro|isso|exato|ok|beleza|perfeito|entendi|resumo|resposta curta|em resumo|na prática)\s*[:,.!]\s+)+/i;
const VIRA = /^[^\p{L}]*(?:mas|se|só|exceto|porém|menos|desde|quando|enquanto|salvo|contanto|embora|a não ser|sem|ou|nem|e não|e sem|porque|pois|que|o que|onde|para|com ordem|ainda não|até)(?!\p{L})/iu; // tirar o que vem depois mudaria o sentido, ou deixaria a frase no ar
/** A primeira frase, cortada numa pausa quando o resto não muda o sentido. Se não der, vai inteira e a tela põe as reticências. */
export function resultadoCurto(resposta, cabe = CABE) {
  const l = String(resposta ?? '').replace(/\[\[[^\]]*\]\]/g, '').replace(/!?\[([^\]]*)\]\([^)]*\)/g, '$1').split('\n').map(x => x.trim().replace(/^(?:#{1,6}|[-+*>]|\d+[.)])\s+/, '').replace(/[*_`~]+/g, '').replace(/\s+/g, ' ')).filter(x => x && !x.startsWith('|') && !/^[-=:\s]+$/.test(x));
  if (!l.length) return ''; const inteiro = l[0].match(/^.{12,}?[.!?](?=\s|$)/)?.[0] || l[0], semAbre = inteiro.replace(SOLTO, ''), f = maiuscula(semAbre.length >= 12 ? semAbre : inteiro).replace(/[.:;,]+$/, '');
  if (f.length <= cabe) return f;
  let bom = ''; for (const m of f.matchAll(/(?:[,;:]\s+|\s+[(–—-]\s*|(?<!(?:vinte|trinta|quarenta|cinquenta|sessenta|cento))\s+e\s+(?=\p{L}{3,}))/gu)) { if (m.index > cabe) break; const antes = f.slice(0, m.index), depois = f.slice(m.index + m[0].length); if (antes.length >= 16 && antes.split(' ').length >= 3 && !VIRA.test(depois) && !VIRA.test(antes) && (antes.match(/\(/g) || []).length === (antes.match(/\)/g) || []).length) bom = antes; }
  return bom || f;
}
