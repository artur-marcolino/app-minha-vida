// Oficina noturna: de sinal a proposta, por receita fixa e sem IA. Cada receita diz o que faria, o ganho esperado, o risco, como se confere e como se desfaz.
// Peso: gravidade × (chega nele? 2 : 1) × quantas vezes (em escala de log). A ordem sai do peso e da direção em vigor (emOrdem). Quem julga a classe é regras.mjs, nunca a receita nem a direção.
import { classificar } from './regras.mjs';
import { curto } from './sinais.mjs';

const cortar = (t, n) => (t.length > n ? t.slice(0, n - 1).trimEnd() + '…' : t);
const RAMO = 'fica num ramo à parte; antes de ir ao ar, basta não juntar. Depois: servidor/voltar.sh para o servidor, ou versão nova com o código anterior para o app';
/** Onde costuma estar o conserto de cada parte. Palpite para julgar o plano; o que vale é o julgamento da mudança pronta (julgarDiff). */
const LUGAR = { chat: 'android/novo/src/comum/kotlin/app/minhavida/novo/chat/', agenda: 'android/novo/src/comum/kotlin/app/minhavida/novo/agenda/', notas: 'android/novo/src/comum/kotlin/app/minhavida/novo/notas/', voz: 'android/novo/src/comum/kotlin/app/minhavida/novo/chat/', menus: 'android/novo/src/comum/kotlin/app/minhavida/novo/',
  computador: 'android/desktop/src/main/', windows: 'android/desktop/src/main/', agentes: 'src/agente.js', servidor: 'src/', financas: 'android/novo/src/comum/kotlin/app/minhavida/novo/financas/', controle: 'src/controle/', conta: 'src/worker.js', dados: 'android/nucleo/src/main/kotlin/app/minhavida/dados/', avisos: 'src/push.js' };

const TESTE_DE_QUALIDADE = 'antes de valer para tudo, o mesmo trabalho dos dois jeitos, por sorteio, com os acertos contados por quem não sabe qual é qual';
/** Conta de economia, em US$ de tabela por semana: quanto custa hoje, quanto custaria e a diferença. É estimativa, e o texto diz de onde veio. */
const economia = (antes, us, mais = {}) => ({ medida: 'gasto de tabela por semana', antes, esperado: Math.max(0, antes - us), unidade: 'US$', porSemana: Math.min(us, antes), ...mais });
const METADE = 'chute do motor: metade do ralo'; // sem estudo, não se sabe quanto dá para recuperar
const RALO = {
  'resumo automático': { titulo: 'Cada resumo automático faz a conversa inteira ser guardada de novo', como: 'Medir em que tamanho o resumo começa e quantas vezes ele roda, e testar resumir menos vezes ou na hora em que a conversa já ia ser guardada de novo.', acoes: [{ tipo: 'ajuste_hermes' }], qualidade: { pode: true, como: 'resumo em outra hora ou de outro tamanho pode perder um detalhe do trabalho', teste: TESTE_DE_QUALIDADE } },
  'virada do dia': { titulo: 'A data nas instruções faz guardar a conversa toda de novo quando o dia vira', como: 'Tirar do começo das instruções a data que muda à meia-noite. Ela passa a ir no fim da mensagem.', acoes: [{ tipo: 'ajuste_hermes' }], qualidade: { pode: false, como: 'a IA lê a mesma coisa, só que no fim' } },
  'sem causa achada': { tipoDoTrabalho: 'investigar', titulo: 'Descobrir para onde vai o gasto sem causa conhecida', como: 'Cruzar essas idas ao modelo com o registro e dar nome à causa, num documento. Nenhum ajuste muda.', acoes: [{ tipo: 'documento' }], arquivos: ['docs/nativo/'], risco: 'baixo', volta: 'apagar o documento', prova: 'cada causa aponta as idas dela, e a soma bate com a do painel', nada: true, qualidade: { pode: false, como: 'só lê registros' } },
};

const RECEITAS = {
  economia: s => ({ tipo: 'consumo', titulo: `Gastar menos: ${s.titulo}`, como: `${s.como || 'O estudo não diz como.'}${s.regra ? ` Regra combinada antes de medir: ${s.regra}.` : ''}`, ganho: economia(s.total, s.us, { de: s.faixa[0], ate: s.faixa[1], base: 'previsto no estudo da economia, sem medir ainda' }), risco: 'medio',
    qualidade: { pode: true, como: s.risco || 'o estudo não disse', teste: TESTE_DE_QUALIDADE }, prova: `o gasto da semana na tela Tokens, antes e depois${s.regra ? `, pela regra combinada (${s.regra})` : ''}, e o teste de qualidade`, volta: 'devolver o ajuste de antes, ou não juntar o ramo', acoes: [{ tipo: 'ajuste_hermes' }], custo: null }),
  ralo: s => { const { nada, tipoDoTrabalho, ...r } = RALO[s.causa] || { titulo: `Tampar o ralo "${s.causa}"`, como: `Achar o que faz a conversa ser guardada de novo por "${s.causa}" e evitar.`, acoes: [{ tipo: 'ajuste_hermes' }], qualidade: { pode: true, como: 'ainda não se sabe o que muda para a IA', teste: TESTE_DE_QUALIDADE } };
    return { tipo: 'consumo', risco: 'medio', prova: 'o ralo na tela Tokens, uma semana antes e uma depois', volta: 'devolver o ajuste de antes, ou não juntar o ramo', custo: tipoDoTrabalho ? 'conserto' : null, ...r, ganho: economia(s.us, nada ? 0 : s.us / 2, { de: 0, ate: s.us, base: nada ? 'investigar não economiza sozinho; o que se achar é que pode' : METADE }) }; },
  servico: s => ({ tipo: 'servico', titulo: `${s.nome} ${s.gravidade === 3 ? 'parou de funcionar' : 'falha e ninguém fica sabendo'}`, como: `Achar a causa pela mensagem de erro, consertar o programa numa cópia, rodar uma vez de verdade e avisar quando falhar de novo.${s.efeito ? ` Enquanto falha, ${s.efeito}.` : ''}`,
    ganho: { medida: 'falhas em 7 dias', antes: s.vezes, esperado: 0, unidade: '' }, risco: 'medio', prova: 'uma rodada pelo mesmo caminho do relógio, e o resultado aberto', volta: 'devolver o arquivo anterior do programa, guardado em ~/servidor/antes', acoes: [{ tipo: 'sistema', alvo: s.unidade }], custo: 'conserto' }),
  erro: s => ({ tipo: 'conserto', titulo: s.nome, como: 'Reproduzir com um teste, consertar e provar que a linha some do registro.', ganho: { medida: 'vezes que o erro aparece', antes: s.vezes, esperado: 0, unidade: 'vezes em 7 dias' }, risco: 'medio', prova: 'teste que falha antes e passa depois', volta: RAMO, acoes: [{ tipo: 'servidor' }, { tipo: 'teste_novo' }], custo: 'conserto' }),
  defeito: s => ({ tipo: 'conserto', titulo: s.titulo, como: `Escrever um teste que mostra o defeito, consertar numa cópia e provar.${s.nota ? ` Nota do painel: ${s.nota}` : ''}`, ganho: { medida: 'vezes que o defeito aparece', antes: s.vezes, esperado: 0, unidade: 'vezes em 14 dias' },
    risco: s.gravidade === 3 ? 'medio' : 'baixo', prova: 'teste que falha antes e passa depois', volta: RAMO, custo: 'conserto',
    ...(s.parte === 'bancada' ? { acoes: [{ tipo: 'teste_existente' }] } : s.parte === 'notebook' ? { acoes: [{ tipo: 'sistema' }] } : { acoes: [{ tipo: 'codigo' }, { tipo: 'teste_novo' }], arquivos: [LUGAR[s.parte] || 'src/'] }) }),
  pronto: s => ({ tipo: 'publicar', titulo: `Pôr no ar: ${s.titulo}`, como: 'O código já existe. Falta ensaiar e publicar.', ganho: { medida: 'mudanças prontas fora do ar', antes: s.vezes, esperado: 0, unidade: 'mudanças' }, risco: 'medio', prova: 'a versão que responde é a nova, e os dados ficam iguais', volta: 'servidor/voltar.sh com a versão anterior', acoes: [{ tipo: 'publicar' }], custo: 'publicação' }),
  ramo: s => ({ tipo: 'publicar', titulo: 'Juntar ao ramo principal o que já está no ar', como: `Juntar ${s.onde} ao nativo e rodar os testes.`, ganho: { medida: 'versão no ar fora do ramo principal', antes: 1, esperado: 0, unidade: 'versões' }, risco: 'baixo', prova: 'git merge-base --is-ancestor passa, e os testes do servidor também', volta: 'git revert da junção', acoes: [{ tipo: 'juntar_ramo' }], custo: 'publicação' }),
  noite: s => ({ tipo: 'investigar', titulo: `Entender por que "${s.nome}" falhou uma vez em ${curto(s.desde)}`, como: 'Ler o registro daquela noite e escrever a causa num documento. Nenhum código muda.', ganho: { medida: 'falhas sem causa conhecida', antes: 1, esperado: 0, unidade: 'falhas' }, risco: 'baixo', prova: 'a causa aponta uma linha do registro', volta: 'apagar o documento', acoes: [{ tipo: 'documento' }], arquivos: ['docs/nativo/'], custo: 'conserto' }),
  lentidao: s => ({ tipo: 'conserto', titulo: 'A Rami ficou mais lenta para começar a responder', como: 'Separar o tempo por etapa nas respostas lentas e atacar a maior.', ganho: { medida: 'até começar a responder', antes: s.depois, esperado: s.antes, unidade: 's (mediana)' }, risco: 'medio', prova: 'mesma medida, 7 dias antes e depois', volta: RAMO, acoes: [{ tipo: 'servidor' }], custo: 'desempenho' }),
  contexto: s => ({ tipo: 'consumo', titulo: s.medindo ? 'O conserto do contexto não segurou: a conversa continua sendo regravada' : 'A conversa inteira é regravada em quase toda mensagem', como: 'Achar o que ainda muda nas instruções entre duas mensagens.', ganho: { medida: 'idas que regravam a conversa', antes: s.medindo ? s.depois : s.antes, esperado: 10, unidade: '%', porSemana: Math.max(0, (s.us || 0) * (1 - 10 / Math.max(10, s.medindo ? s.depois : s.antes))), base: 'se cair para 10% das idas' }, qualidade: { pode: false, como: 'a IA lê a mesma coisa' }, risco: 'medio', prova: 'a mesma conta, antes e depois', volta: RAMO, acoes: [{ tipo: 'servidor' }], custo: 'servidor' }),
  ajudantes: s => ({ tipo: 'consumo', titulo: 'Ajudantes simples num modelo mais barato', como: 'Usar o Sonnet só em coleta e conferência; o trabalho difícil continua no Opus.', ganho: { medida: 'parte do custo que é de ajudantes', antes: s.parcela, esperado: Math.round(s.parcela / 2), unidade: '% do custo de tabela, no máximo', porSemana: (s.us || 0) / 4, base: 'metade dos ajudantes num modelo que custa a metade' }, qualidade: { pode: true, como: 'o modelo mais barato pode errar mais', teste: TESTE_DE_QUALIDADE }, risco: 'medio', prova: 'mesmo tipo de trabalho, antes e depois, com os erros contados', volta: 'devolver o ajuste no Controle', acoes: [{ tipo: 'ajuste_hermes' }], custo: null }),
  correcoes: s => ({ tipo: 'habito', titulo: `Aprender com as correções do ${s.projeto}`, como: 'Ler os recados desses trabalhos, juntar os que se repetem e levar ao caderno de lições.', ganho: { medida: 'trabalhos com 3 recados ou mais', antes: s.parcela, esperado: Math.round(s.parcela / 2), unidade: '% dos trabalhos' }, risco: 'baixo', prova: 'a mesma conta nos próximos 10 trabalhos', volta: 'arquivar as lições', acoes: [{ tipo: 'skill' }], custo: null }),
  licao: s => ({ tipo: 'habito', titulo: `Levar para a skill ${s.skill}: ${cortar(s.regra, 60)}`, como: 'Escrever a regra em até duas linhas na skill, com o motivo.', ganho: { medida: 'vezes que o erro volta', antes: s.vezes, esperado: 0, unidade: 'vezes em 60 dias' }, risco: 'baixo', prova: 'a skill continua pequena e o erro não volta', volta: 'tirar a linha e arquivar a lição', acoes: [{ tipo: 'skill' }], custo: null }),
};

// Chute inicial por tipo, valendo como 4 respostas; cada resposta dele puxa a conta para o que ele faz de verdade. Só dá para confiar depois de umas 20.
export const CHUTE = Object.freeze({ servico: .85, conserto: .8, consumo: .7, publicar: .7, investigar: .6, habito: .5 });
export const chanceDe = (tipo, h = { sim: 0, n: 0 }) => Math.min(.95, Math.max(.05, ((CHUTE[tipo] ?? .5) * 4 + h.sim) / (4 + h.n)));

const palavras = t => new Set(String(t).normalize('NFKD').replace(/\p{M}/gu, '').toLowerCase().match(/[a-z]{5,}/g) || []);
/** Assunto de gasto que o título de um agente costuma dizer com outras palavras. */
const ASSUNTO = { 'economia:haiku-resume': /compress|haiku|resumo automatico/, 'economia:pausa': /compress|pausa longa|conversa parada/, 'ralo:pausa longa': /compress|pausa longa|conversa parada/, 'ralo:resumo automático': /compress|resumo automatico/, 'economia:alto': /raciocinio/, 'economia:cem': /fotos (demais|por conversa)|(100|cem|menos) fotos/, 'ralo:fotos demais': /fotos (demais|por conversa)|(100|cem|menos) fotos/, 'economia:curto': /saida do terminal|resultados? de comando/, 'consumo:ajudantes': /ajudantes|sonnet|dividindo o trabalho/ };
const simples = t => String(t).normalize('NFKD').replace(/\p{M}/gu, '').toLowerCase();
const semRotulo = t => String(t).replace(/^gastar menos:?/i, ''); // o começo que toda ideia de gasto tem não é assunto
/** Agente que já trabalha nisso: duas palavras compridas em comum no título, ou o assunto. */
const comQuem = (titulo, ocupados, chave) => { const a = palavras(semRotulo(titulo)); return ocupados.find(o => ASSUNTO[chave]?.test(simples(o)) || [...palavras(semRotulo(o))].filter(p => a.has(p)).length >= 2) || ''; };
// Dias até a mesma ideia poder voltar; aprovada não volta. Os quatro últimos vêm do crivo (historia, em registro.mjs).
const ESPERA = { recusada: 30, depois: 7, 'recusada pela Rami': 30, 'sem o crivo da Rami': 3, 'em aberto': 30, 'não foi adiante': 7 };
/** Por que esta ideia não se repete agora; '' = pode voltar. */
export const calada = (historia, chave, agora) => { const r = historia.por[chave]; return r && (r.resposta === 'aprovada' || agora - r.em < ESPERA[r.resposta] * 864e5) ? r.resposta : ''; };

/* ---------- a direção: só a ORDEM das ideias ---------- */
export const DIRECOES = Object.freeze({ economia: 'primeiro o que mais baixa o gasto de tabela por semana', problemas: 'primeiro os problemas e as fragilidades; economia vem depois' });
const deGasto = c => c.tipo === 'consumo', porSemana = c => (deGasto(c) && c.ganho?.porSemana > 0 ? c.ganho.porSemana : 0);
/** A mesma lista, em outra ordem: falha grave sempre na frente, depois a direção, depois o peso. Não tira, não põe e não muda nenhuma ideia. Direção que não existe: só o peso. */
export function emOrdem(lista, direcao) {
  const vez = c => (direcao === 'economia' ? Number(deGasto(c)) : direcao === 'problemas' ? Number(!deGasto(c)) : 0), ganho = direcao === 'economia' ? porSemana : () => 0;
  return [...lista].sort((a, b) => Number(!!b.urgente) - Number(!!a.urgente) || vez(b) - vez(a) || ganho(b) - ganho(a) || (b.pontos || 0) - (a.pontos || 0) || a.chave.localeCompare(b.chave));
}
/** Por que foi esta, em uma frase, para quem dá o crivo. */
export function porQueEsta(c, direcao) {
  if (c.urgente) return `falha grave, que ${c.urgente}: passa na frente em qualquer direção`; // no passado: a direção pode mudar entre a escolha e o crivo
  if (direcao === 'economia') return deGasto(c) ? 'na escolha a direção era economia, e esta era a de maior ganho entre as que cabiam nos limites e ninguém estava fazendo' : 'na escolha a direção era economia, mas nenhuma ideia de economia cabia hoje: veio a de maior peso entre as outras';
  if (direcao === 'problemas') return deGasto(c) ? 'na escolha a direção era problemas, mas nenhum problema cabia hoje: veio uma de economia' : 'na escolha a direção era problemas, e esta era a de maior peso entre as que cabiam nos limites e ninguém estava fazendo';
  return 'na escolha não havia direção definida: veio a de maior peso';
}

/** @param {{ direcao?: string|null, custos?: any, historia?: any, ocupados?: string[], agora?: number }} o */
export function candidatas(sinais, { direcao = null, custos = {}, historia = { por: {}, tipos: {} }, ocupados = [], agora = Date.now() } = {}) {
  const out = [], caladas = [];
  for (const s of sinais) {
    if (!s.gravidade) continue; // ainda medindo, ou o conserto segurou
    const r = calada(historia, s.chave, agora);
    if (r) { caladas.push({ chave: s.chave, porque: /Rami|aberto|adiante/.test(r) ? r : `ele já respondeu: ${r}` }); continue; }
    const { custo, ...p } = RECEITAS[s.tipo](s), c = { ...p, chave: s.chave, urgente: s.urgente || '', origem: { fonte: s.fonte, texto: s.texto, desde: s.desde || '' }, custo: custos[custo]?.mediana ?? null, custoDe: custo ? `mediana de ${custos[custo]?.n || 0} trabalhos do tipo ${custo}` : 'sem trabalho parecido medido' };
    c.pontos = Math.round(s.gravidade * (s.chega ? 2 : 1) * (1 + Math.log2(Math.max(1, s.vezes)) / 4) * 10) / 10;
    Object.assign(c, classificar(c), { chance: chanceDe(c.tipo, historia.tipos[c.tipo]), ocupada: comQuem(c.titulo, ocupados, c.chave) });
    out.push(c);
  }
  return { lista: emOrdem(out, direcao), caladas };
}
