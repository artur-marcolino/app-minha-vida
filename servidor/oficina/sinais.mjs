// Oficina noturna: os sinais que já existem, lidos sem IA e sem escrever em lugar nenhum.
// Cada leitor devolve sinais { tipo, chave, texto (a prova, em números), desde, gravidade 1 a 3, chega (ele sente?), vezes, ...dados }. Fonte que falha aparece no relatório como "não li".
// Texto de conversa nunca entra: só contagens, títulos do painel e mensagens de erro do sistema, sem segredo.
import { DatabaseSync } from 'node:sqlite';
import { readFileSync } from 'node:fs';
import { semSegredos } from '../../src/historico.js';

const DIA = 864e5;
const dia = t => new Intl.DateTimeFormat('en-CA', { timeZone: 'America/Sao_Paulo' }).format(t), curto = d => { const [, m, x] = String(d).slice(0, 10).split('-'); return `${x}/${m}`; };
const mediana = l => { const s = [...l].sort((a, b) => a - b), m = s.length >> 1; return s.length ? (s.length % 2 ? s[m] : (s[m - 1] + s[m]) / 2) : null; };
const pct = (a, b) => (b ? Math.round(a / b * 100) : 0);
const milhoes = n => (n / 1e6).toFixed(1).replace('.', ',');
const ler = (arq, f) => { const db = new DatabaseSync(arq, { readOnly: true }); try { return f((sql, ...a) => db.prepare(sql).all(...a)); } finally { db.close(); } };
/** Uma linha de registro sem o que muda de uma vez para a outra: números, códigos e caminhos de casa. */
const assinatura = t => semSegredos(t).replace(/\/home\/\w+/g, '~').replace(/[0-9a-f]{8,}/gi, '#').replace(/\d+/g, 'N').replace(/\s+/g, ' ').trim().slice(0, 110);

/* ---------- registro do sistema ---------- */
const FALHOU = 'd9b373ed55a64feb8242e02dbe79a49c', SUBIU = '39f53479d3a045ac8e11786248231fbf'; // marcas do systemd: "terminou com falha" e "começou ou terminou bem"
/** Falha grave: derruba o app ou põe dado dele em risco. Passa na frente em qualquer direção (emOrdem, em candidatas.mjs). O resto da gravidade continua sendo peso, e não vez. */
export const URGENTE = Object.freeze({ app: 'derruba o app', dado: 'põe dado seu em risco' });
const SERVICO_GRAVE = { 'minha-vida-app': URGENTE.app, 'minha-vida-tunel': URGENTE.app, 'minha-vida-backup': URGENTE.dado };
/** Como se chama e o que se perde enquanto falha. Serviço fora desta lista entra com o nome que o sistema dá. */
const SERVICO = { 'minha-vida-ficha': ['A ficha sobre você, que a Rami lê', 'o que você contou de novo não chega às conversas'], 'minha-vida-backup': ['A cópia de segurança', 'a cópia diária pode não existir'], 'minha-vida-tunel': ['O caminho para o app fora de casa', 'o app não abre na rua'], 'minha-vida-app': ['O servidor do app', 'o app fica fora do ar'], 'minha-vida-uso': ['A medida de uso dos planos', 'o app mostra um uso antigo'], 'minha-vida-vigia': ['O vigia do servidor', 'ninguém religa o servidor se ele cair'], 'minha-vida-memoria': ['O vigia da memória', 'o notebook perde a trava'] };
const HORA = 36e5, duracao = ms => (ms < 2 * HORA ? `${Math.round(ms / 6e4)} minutos` : `${Math.round(ms / HORA)} horas`);
/** Serviço que falha e ninguém vê. Conta o trecho sem dar certo, não a falha solta: tropeçar ao ligar o notebook e voltar em segundos é normal.
 *  Ficam de fora a bateria da madrugada (quem conta a noite é o painel) e serviço temporário, aberto à mão por alguém. */
function servicos({ registro, agora }) {
  const por = new Map();
  for (const l of registro(['MESSAGE_ID=' + FALHOU, 'MESSAGE_ID=' + SUBIU])) {
    const u = String(l.USER_UNIT || '').replace(/\.service$/, ''), t = Number(l.__REALTIME_TIMESTAMP) / 1000; if (!/^(minha-vida|painel)-/.test(u) || u === 'minha-vida-madrugada') continue;
    const s = por.get(u) || por.set(u, { falhas: 0, trechos: [], aberto: null, nome: '' }).get(u);
    s.nome = (String(l.MESSAGE).match(/ - (.+?)\.?$/) || [])[1] || s.nome;
    if (l.MESSAGE_ID === FALHOU) { s.falhas++; s.aberto ??= t; } else if (s.aberto) { s.trechos.push([s.aberto, t]); s.aberto = null; }
  }
  const out = [];
  for (const [u, s] of por) {
    const trechos = [...s.trechos, ...(s.aberto ? [[s.aberto, agora]] : [])].filter(([a, b]) => b - a > HORA); if (!trechos.length || s.nome.startsWith('[systemd-run]')) continue;
    const maior = Math.max(...trechos.map(([a, b]) => b - a)), [nome, efeito] = SERVICO[u] || [s.nome || u, ''];
    const erro = registro(['_SYSTEMD_USER_UNIT=' + u + '.service'], 200).map(l => String(l.MESSAGE)).findLast(m => /erro|error|exception|falh|fail/i.test(m));
    out.push({ tipo: 'servico', chave: 'servico:' + u, unidade: u, nome, efeito, vezes: s.falhas, desde: dia(trechos[0][0]), gravidade: s.aberto ? 3 : 2, chega: !!SERVICO[u], urgente: s.aberto && agora - s.aberto > HORA ? SERVICO_GRAVE[u] || '' : '',
      texto: `${s.falhas} falhas em 7 dias, ${trechos.length} ${trechos.length === 1 ? 'trecho' : 'trechos'} sem funcionar, o maior de ${duracao(maior)}; ${s.aberto ? 'CONTINUA falhando' : `voltou em ${curto(dia(s.trechos.at(-1)[1]))}`}, e nada avisou${erro ? `. Última mensagem de erro: "${semSegredos(erro).replace(/\s+/g, ' ').slice(0, 140)}"` : ''}` });
  }
  return out;
}
/** Erro do servidor do app que volta: a mesma linha, sem os números, em dois dias diferentes. Uma rajada no mesmo minuto (duas versões na mesma porta) conta uma vez. */
function erros({ registro }) {
  const por = new Map();
  for (const l of registro(['_SYSTEMD_USER_UNIT=minha-vida-app.service'])) {
    const m = String(l.MESSAGE); if (!/^(pedido|segundo plano|trabalhos?|agentes|rami|\w+ \((agendado|envio|fila|aviso)\)) .*(erro|error|fail|falh)|Error:/i.test(m) || /"falhas":0\b/.test(m)) continue;
    const t = Number(l.__REALTIME_TIMESTAMP) / 1000, a = assinatura(m), s = por.get(a) || por.set(a, { n: 0, dias: new Set(), minuto: 0, desde: t }).get(a);
    if (t - s.minuto > 60e3) s.n++; s.minuto = t; s.dias.add(dia(t));
  }
  return [...por].filter(([, s]) => s.n >= 3 && s.dias.size >= 2).map(([a, s]) => ({ tipo: 'erro', chave: 'erro:' + a.slice(0, 60), nome: /^estela \(agendado\)/.test(a) ? 'Aviso para o celular que não saiu na primeira tentativa' : 'Erro do servidor que se repete', texto: `${s.n} vezes em ${s.dias.size} dias: "${a}"`, desde: dia(s.desde), vezes: s.n, gravidade: /^estela/.test(a) ? 1 : 2, chega: false }));
}
function copias({ backup, agora }) {
  const L = readFileSync(backup, 'utf8').split('\n'), quando = l => Date.parse(l.slice(0, 19).replace(' ', 'T') + '-03:00'), bom = L.findLast(l => / ok: app no notebook/.test(l)), ruins = L.slice(L.indexOf(bom) + 1).filter(l => / (erro|falh)/i.test(l)); // erro antes de uma cópia boa já se resolveu
  const out = [], horas = bom ? (agora - quando(bom)) / 36e5 : Infinity;
  if (horas > 30) out.push({ tipo: 'servico', chave: 'copia-atrasada', unidade: 'minha-vida-backup', nome: 'A cópia de segurança', efeito: 'a cópia diária pode não existir', texto: bom ? `última cópia boa há ${Math.round(horas)} horas` : 'nenhuma cópia boa no registro', desde: bom ? dia(quando(bom)) : '', vezes: 1, gravidade: 3, chega: true, urgente: URGENTE.dado });
  if (ruins.length) out.push({ tipo: 'servico', chave: 'copia-com-erro', unidade: 'minha-vida-backup', nome: 'A cópia de segurança', efeito: '', texto: `${ruins.length} ${ruins.length === 1 ? 'linha' : 'linhas'} de erro depois da última cópia boa: "${assinatura(ruins.at(-1).slice(20))}"`, desde: dia(quando(ruins[0])), vezes: ruins.length, gravidade: 2, chega: false });
  return out;
}
function quedas({ vigia, agora }) {
  const por = {}; for (const l of readFileSync(vigia, 'utf8').split('\n')) { const m = l.match(/^(\S+ \S+) (\w+) não respondeu \(3 de 3\)/); if (m && agora - Date.parse(m[1].replace(' ', 'T') + '-03:00') < 7 * DIA) (por[m[2]] ||= []).push(m[1].slice(0, 10)); }
  return Object.entries(por).filter(([, l]) => new Set(l).size >= 2).map(([n, l]) => ({ tipo: 'servico', chave: 'queda:' + n, unidade: n, nome: n, efeito: 'o app fica fora do ar', texto: `caiu ${l.length} vezes em ${new Set(l).size} dias`, desde: l[0], vezes: l.length, gravidade: 3, chega: true, urgente: /^(app|tunel)$/.test(n) && agora - Date.parse(l.at(-1) + 'T23:59:59-03:00') < 2 * DIA ? URGENTE.app : '' })); // caiu e não voltou a cair há dias: é problema, não urgência
}

/* ---------- painel de qualidade ---------- */
const GRAVE = { alta: 3, media: 2, baixa: 1 };
/** Defeito de gravidade alta na versão que ele usa: pela parte, ou pelo que o título diz (um dado dele que some, o app que cai). É palpite pelo texto. Entre dado e verbo cabem outras palavras: deixar passar uma perda de dado é pior do que pôr na frente algo menor, e quem lê a proposta vê o motivo. */
const DO_DONO = /\b(notas?|tarefas?|lancamentos?|gastos?|contas?|habitos?|compromissos?|eventos?|lembretes?|mensagens?|mensagem|conversas?|arquivos?|anexos?|fotos?|audios?|dados?|registros?)\b/, SOME = /\b(perd(e|em|eu|eram|ia|iam|er|id[oa]s?)|apag(a|am|ou|aram|ava|ad[oa]s?)|some|somem|sumi(u|ram|a|am)?|desaparec\w*|corromp\w*|sobrescrev\w*)\b/;
const ENFEITE = /\b(botao|icone|menu|aviso|rotulo|titulo|cor|barra) (do|da|de|das|dos)\b|\bperd\w* (a |o |as |os )?(posicao|lugar|foco|cor|negrito|formato|alinhamento|ordem)\b/, MAQUINA = '\\b(app|aplicativo|programa|servidor|notebook)', CAI = new RegExp(`${MAQUINA}( \\w+){0,2} (trava|congela|fecha|cai|caiu)\\b(?! (o|a|os|as|um|uma) )|\\b(derrub\\w*|trava|fecha|congela) (todo )?(o )?${MAQUINA}\\b|${MAQUINA}( \\w+){0,3} nao abre\\b|\\bnao (deixa|consigo) entrar\\b`);
const defeitoUrgente = d => { if (d.gravidade !== 'alta' || d.no_ar !== 1) return ''; const t = String(d.titulo).normalize('NFKD').replace(/\p{M}/gu, '').toLowerCase();
  return d.parte_id === 'dados' || (DO_DONO.test(t) && SOME.test(t) && !ENFEITE.test(t)) || /\bsem (o |a |pedir o |pedir a )?(pin|senha)\b/.test(t) ? URGENTE.dado : ['servidor', 'notebook'].includes(d.parte_id) || CAI.test(t) ? URGENTE.app : ''; };
const defeitos = ({ painel }) => ler(painel, q => q("SELECT d.*, p.nome AS parte FROM defeito d LEFT JOIN parte_do_app p ON p.id = d.parte_id WHERE d.estado LIKE 'aberto%' OR d.estado LIKE '%falta publicar%'")).map(d => {
  const pronto = /falta publicar/.test(d.estado);
  return { tipo: pronto ? 'pronto' : 'defeito', chave: 'defeito:' + d.id, titulo: d.titulo, parte: d.parte_id, nomeParte: d.parte || d.parte_id, gravidade: GRAVE[d.gravidade] || 1, chega: d.no_ar === 1, vezes: d.vezes || 1, desde: (d.apareceu_em || '').slice(0, 10), nota: d.nota || '', urgente: defeitoUrgente(d),
    texto: `defeito ${pronto ? 'consertado e não publicado' : 'aberto'}${d.apareceu_em ? ` desde ${curto(d.apareceu_em)}` : ''}, gravidade ${d.gravidade === 'media' ? 'média' : d.gravidade}, visto ${d.vezes || 1} ${d.vezes > 1 ? 'vezes' : 'vez'}, ${d.no_ar === 1 ? 'na versão que você usa' : 'só nos testes'}` };
});
const noites = ({ painel }) => ler(painel, q => q("SELECT c.noite_id AS noite, c.explicacao, t.nome FROM causa_da_falha c JOIN teste t ON t.id = c.teste_id WHERE c.causa = 'desconhecida' ORDER BY c.noite_id")).map(x => ({ tipo: 'noite', chave: `noite:${x.noite}:${x.nome}`, nome: x.nome, texto: `noite de ${curto(x.noite)}, sem causa conhecida: ${x.explicacao}`, desde: x.noite, vezes: 1, gravidade: 1, chega: false }));
const caladas = ({ painel, agora }) => ler(painel, q => q('SELECT nome, ultimo_dado, espera_h, erro FROM painel_correio')).filter(x => x.erro || !x.ultimo_dado || agora - Date.parse(x.ultimo_dado + '-03:00') > x.espera_h * 36e5)
  .map(x => ({ tipo: 'servico', chave: 'fonte:' + x.nome, unidade: 'painel', nome: `Medida "${x.nome}"`, efeito: 'o painel fica cego nessa parte', texto: x.erro ? `erro: ${assinatura(x.erro)}` : `sem dado novo desde ${x.ultimo_dado || 'nunca'}`, desde: (x.ultimo_dado || '').slice(0, 10), vezes: 1, gravidade: 2, chega: false }));
/** Só acusa piora que não cabe no acaso: 20 respostas de cada lado e o teste de postos com folga (z de 2,6, como no painel). */
export function piorou(antes, depois) {
  if (antes.length < 20 || depois.length < 20) return false;
  const t = [...antes.map(v => [v, 0]), ...depois.map(v => [v, 1])].sort((a, b) => a[0] - b[0]); let r = 0;
  for (let i = 0; i < t.length;) { let j = i; while (j < t.length && t[j][0] === t[i][0]) j++; for (let k = i; k < j; k++) if (t[k][1]) r += (i + j + 1) / 2; i = j; }
  const n = antes.length, m = depois.length, z = (r - m * (n + m + 1) / 2) / Math.sqrt(n * m * (n + m + 1) / 12);
  return z > 2.6 && mediana(depois) > mediana(antes) * 1.2;
}
const lentidao = ({ painel, agora }) => ler(painel, q => {
  const L = q("SELECT quando, valor FROM medida WHERE metrica_id = 'primeira_resposta' ORDER BY quando"), corte = dia(agora - 2 * DIA), antes = L.filter(x => x.quando < corte).map(x => x.valor), depois = L.filter(x => x.quando >= corte).map(x => x.valor);
  return piorou(antes, depois) ? [{ tipo: 'lentidao', chave: 'lentidao:primeira_resposta', antes: mediana(antes), depois: mediana(depois), texto: `a Rami começa a responder em ${mediana(depois).toFixed(1)} s nos últimos 2 dias; antes eram ${mediana(antes).toFixed(1)} s (${depois.length} e ${antes.length} respostas)`, desde: corte, vezes: 1, gravidade: 2, chega: true }] : [];
});

/* ---------- consumo ---------- */
/** Resposta que regravou a conversa: mais de 50 mil tokens novos no cache. Se o conserto já está no ar, só conta o que veio depois dele. */
const contexto = ({ painel, consertos, agora }) => ler(painel, q => {
  const L = q("SELECT k.quando, k.cache_escrito AS e FROM chamada_ia k JOIN sessao s ON s.id = k.sessao_id WHERE s.quem = 'Rami' AND k.modelo LIKE 'claude%' ORDER BY k.quando"), noAr = consertos?.contexto || '';
  const conta = l => ({ n: l.length, regravou: l.filter(x => x.e > 50e3).length, tokens: l.reduce((a, x) => a + (x.e > 50e3 ? x.e : 0), 0) });
  const antes = conta(noAr ? L.filter(x => x.quando < noAr) : L), depois = noAr ? conta(L.filter(x => x.quando >= noAr)) : null, frase = x => `${x.regravou} de ${x.n} idas da Rami ao modelo regravaram a conversa (${pct(x.regravou, x.n)}%), ${milhoes(x.tokens)} milhões de tokens`;
  if (!antes.n) return [];
  // o que esse ralo custa por semana, de tabela: sem conserto, os 7 dias inteiros; com ele no ar, só o que veio depois, na mesma proporção
  const us = () => { try { if (!noAr) return ralosDe(q, agora).get('instruções mudaram')?.us || 0; const dias = Math.max(1, (agora - Date.parse(noAr + '-03:00')) / DIA); return (q("SELECT SUM(us_regravar) AS us FROM causa_da_chamada WHERE causa = 'instruções mudaram' AND quando >= ?", noAr)[0].us || 0) / dias * 7; } catch { return 0; } };
  const base = { tipo: 'contexto', chave: 'consumo:contexto', antes: pct(antes.regravou, antes.n), desde: L[0].quando.slice(0, 10), vezes: antes.regravou, chega: false };
  if (!noAr) return antes.n >= 20 && pct(antes.regravou, antes.n) > 10 ? [{ ...base, gravidade: 3, us: us(), texto: frase(antes) }] : [];
  const piso = depois.n < 20;
  return [{ ...base, gravidade: piso || pct(depois.regravou, depois.n) <= 10 ? 0 : 3, us: us(), medindo: true, depois: depois.n ? pct(depois.regravou, depois.n) : null, texto: `conserto no ar desde ${noAr.replace('T', ' às ').slice(0, 19)}. Antes: ${frase(antes)}. Depois: ${depois.n ? frase(depois) : 'nenhuma ida medida ainda'}${piso ? '. Ainda é pouco para concluir' : ''}` }];
});
const ajudantes = ({ painel, agora }) => ler(painel, q => {
  const L = q('SELECT quem, modelo, SUM(custo) AS c, COUNT(*) AS n FROM sessao WHERE dia >= ? GROUP BY 1, 2', dia(agora - 7 * DIA)), soma = f => L.filter(f).reduce((a, x) => a + (x.c || 0), 0), total = soma(() => true), caro = soma(x => x.quem === 'ajudante' && /opus|fable/.test(x.modelo || ''));
  return total && caro / total > .1 ? [{ tipo: 'ajudantes', chave: 'consumo:ajudantes', parcela: pct(caro, total), desde: dia(agora - 7 * DIA), vezes: L.filter(x => x.quem === 'ajudante').reduce((a, x) => a + x.n, 0), gravidade: 2, us: caro, chega: false, texto: `os ajudantes rodam no modelo mais caro e são ${pct(caro, total)}% do custo de tabela dos últimos 7 dias` }] : [];
});

/** A semana de gasto: os 7 dias inteiros antes de hoje, a preço de tabela. */
const janela = agora => [dia(agora - 7 * DIA), dia(agora)];
/** Os ralos: o que foi pago de novo para guardar a mesma conversa, por causa e por quem. É a conta da tela Tokens (fase "regravar"). */
const ralosDe = (q, agora) => { const m = new Map(); for (const x of q("SELECT g.parte AS causa, COALESCE(s.quem, 'sem') AS quem, SUM(g.us) AS us FROM gasto g LEFT JOIN sessao s ON s.id = g.sessao_id WHERE g.fase = 'regravar' AND g.dia >= ? AND g.dia < ? GROUP BY 1, 2 ORDER BY 3 DESC", ...janela(agora))) { const r = m.get(x.causa) || m.set(x.causa, { us: 0, quem: [] }).get(x.causa); r.us += x.us; r.quem.push([x.quem, x.us]); } return m; };
const QUEM = { Rami: 'a Rami', agente: 'os agentes', ajudante: 'os ajudantes', avulso: 'conversas avulsas', rotina: 'as rotinas', sem: 'conversas apagadas' }, us = x => `US$ ${Math.round(x)}`;
const porQuem = l => l.filter(([, v]) => v >= 1).slice(0, 4).map(([n, v]) => `${QUEM[n] || n} ${us(v)}`).join(', ');
const RALO_MINIMO = 20; // US$ de tabela por semana; abaixo disto, preparar o conserto custa quase o mesmo que ele economiza
const CAUSA = { pausa: 'pausa longa', resumo: 'resumo automático', fotos: 'fotos demais', dia: 'virada do dia', instrucoes: 'instruções mudaram', semcausa: 'sem causa achada' }; // o nome curto que o painel usa num conserto -> a causa
const TAMPA = { pausa: 'pausa longa', cem: 'fotos demais' }; // conserto estudado -> o ralo que ele tampa, quando o painel ainda não diz
/** Os consertos de gasto já estudados: os do painel e os que a missão da economia deixou para ele. O do painel vale mais: é lá que se marca o que foi ao ar. */
const faixaDe = (x, [a, b]) => { const n = v => (v != null && v !== '' && Number.isFinite(Number(v)) ? Number(v) : null), de = n(a), ate = n(b), p = n(x.provavel) ?? (de != null && ate != null ? (de + ate) / 2 : NaN); return { de: de ?? p, ate: ate ?? p, provavel: p }; };
/** O conserto é um ajuste do Hermes ("auxiliary.compression.model = claude-haiku-5-5") que ele já ligou pelo Controle? Então está no ar desde aquela hora, mesmo que ninguém tenha marcado no painel. */
const ligadoNoControle = (app, como) => { const m = como.match(/\b([a-z_]+(?:\.[a-z_]+)+) = ([\w.-]*\w)/i); if (!m) return ''; try { const r = ler(app, q => q('SELECT para, em FROM controle_hist WHERE ajuste = ? ORDER BY n DESC LIMIT 1', m[1]))[0]; return r && JSON.parse(r.para) === m[2] ? new Intl.DateTimeFormat('sv-SE', { timeZone: 'America/Sao_Paulo', dateStyle: 'short', timeStyle: 'medium' }).format(r.em).replace(' ', 'T') : ''; } catch { return ''; } };
function estudados({ painel, estudo, app }) {
  const de = (x, previsto) => ({ id: String(x.id), titulo: String(x.titulo || ''), noAr: String(x.no_ar || ''), ...faixaDe(x, previsto), problema: String(x.problema || ''), como: String(x.conserto || x.como || ''), risco: String(x.risco || ''), regra: String(x.regra || ''), tampa: CAUSA[String(x.causa || '').split('/')[1]] || TAMPA[x.id] || '' });
  const por = new Map(), erros = [];
  try { for (const x of JSON.parse(readFileSync(estudo, 'utf8')).consertos) por.set(String(x.id), de(x, Array.isArray(x.previsto) ? x.previsto : [])); } catch (e) { erros.push(e); }
  try { for (const x of ler(painel, q => q('SELECT * FROM conserto ORDER BY ordem'))) { const y = de(x, [x.previsto_de, x.previsto_ate]), a = por.get(y.id); por.set(y.id, { ...y, noAr: y.noAr || a?.noAr || '', regra: y.regra || a?.regra || '' }); } } catch (e) { erros.push(e); }
  for (const c of por.values()) c.noAr ||= ligadoNoControle(app, c.como);
  return { lista: [...por.values()].filter(c => c.titulo && c.provavel > 0 && c.provavel <= 100), erros };
}
const ralos = ({ painel, estudo, app, agora }) => {
  const cura = estudados({ painel, estudo, app }).lista, [inicio] = janela(agora);
  return [...ler(painel, q => ralosDe(q, agora))].filter(([causa, r]) => r.us >= RALO_MINIMO && causa !== 'instruções mudaram').flatMap(([causa, r]) => { // instruções: o leitor de cima mede, antes e depois do conserto
    const dele = cura.filter(x => x.tampa === causa); if (dele.some(x => !x.noAr)) return []; // já há conserto estudado e não feito: a ideia é ele, com este número de prova
    const c = dele.sort((a, b) => b.noAr.localeCompare(a.noAr))[0], medindo = !!c && c.noAr.slice(0, 10) >= inicio;
    return [{ tipo: 'ralo', chave: 'ralo:' + causa, causa, nome: `Ralo "${causa}"`, us: r.us, desde: inicio, vezes: 1, gravidade: medindo ? 0 : r.us >= 100 ? 2 : 1, chega: false, ...(medindo ? { medindo } : {}), texto: `guardar de novo a conversa por "${causa}" custou ${us(r.us)} de tabela em 7 dias: ${porQuem(r.quem)}${medindo ? `. Conserto no ar desde ${curto(c.noAr)}: a semana ainda mistura antes e depois` : ''}` }];
  });
};
const estudadas = ({ painel, estudo, app, agora }) => {
  const { lista, erros } = estudados({ painel, estudo, app }), [inicio, hoje] = janela(agora);
  const l = ler(painel, q => { const total = q('SELECT SUM(us) AS us FROM gasto WHERE dia >= ? AND dia < ?', inicio, hoje)[0].us || 0, r = ralosDe(q, agora);
    return total ? lista.filter(c => !c.noAr).map(c => { const x = c.tampa && r.get(c.tampa); return { tipo: 'economia', chave: 'economia:' + c.id, titulo: c.titulo, como: c.como, risco: c.risco, regra: c.regra, total, us: total * c.provavel / 100, faixa: [total * c.de / 100, total * c.ate / 100], desde: inicio, vezes: 1, gravidade: 2, chega: false,
      texto: `${c.problema.replace(/\.$/, '')}. A semana gastou ${us(total)} de tabela; o estudo previu de ${String(c.de).replace('.', ',')} a ${String(c.ate).replace('.', ',')}% disso, sem medir ainda${x ? `. O ralo "${c.tampa}" custou ${us(x.us)}: ${porQuem(x.quem)}` : ''}` }; }) : []; });
  if (erros.length) throw Object.assign(erros[0], { sinais: l }); return l;
};

/* ---------- correções e lições ---------- */
const correcoes = ({ painel }) => ler(painel, q => q('SELECT projeto, COUNT(*) AS n, SUM(extras + recados >= 3) AS m FROM agente GROUP BY 1')).filter(x => x.m >= 3 && x.projeto !== 'outro assunto').map(x => ({ tipo: 'correcoes', chave: 'correcoes:' + x.projeto, projeto: x.projeto, parcela: pct(x.m, x.n), vezes: x.m, desde: '', gravidade: pct(x.m, x.n) >= 40 ? 2 : 1, chega: true, texto: `${x.m} de ${x.n} trabalhos precisaram de 3 recados ou mais (recado pode ser correção ou ideia nova: a contagem não separa)` }));
const licoes = ({ caderno }) => JSON.parse(readFileSync(caderno, 'utf8')).filter(l => l.estado === 'em observação' && (l.sempre || l.fontes.length >= 2)).map(l => ({ tipo: 'licao', chave: 'licao:' + l.id, skill: l.skill, regra: l.regra, vezes: l.fontes.length, desde: l.fontes[0].em, gravidade: 2, chega: true, texto: `lição ${l.id} do caderno, ${l.sempre ? 'você disse "sempre"' : `repetiu ${l.fontes.length} vezes`}: ${l.regra}` }));

/* ---------- código ---------- */
/** O que está no ar tem de estar no ramo principal: sem isso, a próxima publicação por ele desfaz o que já foi ao ar. */
function ramo({ git, noAr }) {
  if (!noAr || noAr === '-') throw new Error('não sei que versão está no ar');
  if (git(['merge-base', '--is-ancestor', noAr, 'nativo']).ok) {
    const l = git(['log', '--no-merges', '--format=%s', `${noAr}..nativo`, '--', 'src', 'public', 'migrations']).saida.split('\n').filter(Boolean);
    return l.length ? [{ tipo: 'pronto', chave: 'ramo:falta-publicar', titulo: `${l.length} ${l.length === 1 ? 'mudança' : 'mudanças'} do servidor no ramo principal`, nomeParte: 'servidor', texto: `no nativo e fora do ar: ${l.slice(0, 3).map(x => `"${x.slice(0, 80)}"`).join(', ')}`, desde: '', vezes: l.length, gravidade: 1, chega: false }] : [];
  }
  const onde = git(['branch', '-a', '--contains', noAr, '--format=%(refname:short)']).saida.split('\n').filter(Boolean);
  return [{ tipo: 'ramo', chave: 'ramo:ar-fora-do-principal', noAr, onde: onde[0] || '?', texto: `a versão no ar (${noAr}) não está no ramo nativo, só em ${onde.slice(0, 3).join(', ') || 'nenhum ramo'}: publicar pelo nativo agora desfaria o que ela trouxe`, desde: '', vezes: 1, gravidade: 3, chega: true }];
}

export const LEITORES = {
  'Serviços do notebook': servicos, 'Erros do servidor': erros, 'Cópia de segurança': copias, 'Quedas vistas pelo vigia': quedas, 'Defeitos do painel': defeitos, 'Noites de teste': noites, 'Medidas caladas': caladas,
  'Lentidão da Rami': lentidao, 'Contexto regravado': contexto, 'Custo dos ajudantes': ajudantes, 'Ralos por causa e por quem': ralos, 'Economias já estudadas': estudadas, 'Correções por projeto': correcoes, 'Lições do caderno': licoes, 'Ramo contra o que está no ar': ramo,
};
/** Lê tudo. @returns {{ fontes: {nome:string, ok:boolean, sinais:number, erro?:string}[], sinais: any[] }} */
export function juntar(ctx) {
  const fontes = [], sinais = [];
  for (const [nome, f] of Object.entries(LEITORES)) {
    try { const l = f(ctx); sinais.push(...l.map(s => ({ fonte: nome, ...s }))); fontes.push({ nome, ok: true, sinais: l.length }); }
    catch (e) { const l = e.sinais || []; sinais.push(...l.map(s => ({ fonte: nome, ...s }))); fontes.push({ nome, ok: false, sinais: l.length, erro: semSegredos(e.message).slice(0, 160) }); }
  }
  return { fontes, sinais };
}
/** Quanto do plano já foi usado; null = ninguém mediu na última hora. */
export function cota({ painel, agora }) {
  try {
    const L = ler(painel, q => q("SELECT quando, dims, valor FROM amostra WHERE nome = 'cota' ORDER BY quando DESC LIMIT 30")).filter(x => agora - Date.parse(x.quando + '-03:00') < 36e5), de = re => L.find(x => re.test(JSON.parse(x.dims).janela))?.valor;
    const semana = de(/^Semana$/), sessao = de(/^Sess/); return semana == null || sessao == null ? null : { semana, sessao };
  } catch { return null; }
}
/** Custo mediano por tipo de trabalho, medido no painel. */
export const custos = ({ painel }) => { const por = {}; for (const x of ler(painel, q => q('SELECT tipo, custo FROM modificacao WHERE separavel = 1 AND custo > 0'))) (por[x.tipo] ||= []).push(x.custo); return Object.fromEntries(Object.entries(por).map(([t, l]) => [t, { mediana: mediana(l), n: l.length }])); };
/** Títulos dos agentes que trabalham agora, para não propor o que já está em outra mão. */
export const ocupados = ({ app }) => { try { return ler(app, q => q("SELECT titulo FROM hermes_trabalhos WHERE estado IN ('fila', 'rodando')")).map(x => x.titulo); } catch { return []; } };
export { curto, dia };
