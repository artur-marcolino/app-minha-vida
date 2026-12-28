// Casos sorteados rodando as contas do protótipo aprovado; os testes do Kotlin têm de dar o mesmo resultado. Tudo inventado.
//   TZ=America/Sao_Paulo node tools/paridade-prototipo.mjs [pasta do protótipo]
// O protótipo fica fora do repositório: sem ele, os casos já gravados continuam valendo.
import { readFileSync, writeFileSync } from 'node:fs';
import { homedir } from 'node:os';
import vm from 'node:vm';

const PROTO = process.argv[2] || homedir() + '/Documentos/maquetes-minha-vida/prototipo';
const DIR = new URL('../android/nucleo/src/test/resources/paridade/', import.meta.url);
const gravar = (nome, casos) => { writeFileSync(new URL(nome + '.json', DIR), JSON.stringify(casos)); console.log(nome, casos.length); };
let s = 20270112;
const r = () => { s |= 0; s = s + 0x6D2B79F5 | 0; let t = Math.imul(s ^ s >>> 15, 1 | s); t = t + Math.imul(t ^ t >>> 7, 61 | t) ^ t; return ((t ^ t >>> 14) >>> 0) / 4294967296; };
const n = k => Math.floor(r() * k), um = a => a[n(a.length)], cent = v => Math.round(v * 100) / 100;
vm.runInThisContext(readFileSync(PROTO + '/financas/motor.js', 'utf8'));
const M = globalThis.FinMotor;

/* ---------- finanças ---------- */
const DESC = { Mercado: ['Feira', 'Compra do mês', 'Mercado'], Restaurantes: ['Pizza', 'Padaria', 'Café'], Transporte: ['Corrida', 'Bilhete'], Lazer: ['Cinema', 'Jogo'], Saúde: ['Farmácia'], Contas: ['Água'], Outros: ['Pix'], Educação: ['Livro'] };
const mesa = i => {
  const hoje = M.somaDias('2026-06-01', n(700)), atras = i % 10 === 0 ? 9 + n(18) : 40 + n(170); let inicio = M.somaDias(hoje, -atras); if (r() < .25) inicio = inicio.slice(0, 8) + '01';
  const tx = [], cats = Object.keys(DESC); let k = 0;
  for (let d = inicio; d <= hoje; d = M.somaDias(d, 1)) while (r() < .45) { const cat = um(cats), desc = um(DESC[cat]); tx.push({ id: 't' + k++, dia: d, desc, valor: cent(5 + r() ** 3 * 300), cat, nat: desc === 'Corrida' ? 'v' : um(['v', 'v', 'v', 'v', 'v', 'v', 'e', 'x', '?']) }); }
  const m0 = hoje.slice(0, 7), fixos = Array.from({ length: n(12) }, (_, j) => { const anual = r() < .2, valor = cent(9 + r() ** 2 * 1500), hist = {}; if (!anual && r() < .3) for (let q = 1; q < 6; q++) if (r() < .6) hist[M.somaMes(m0, -q)] = cent(valor * (.6 + r() * .6)); return { id: 'f' + j, nome: 'Conta ' + j, cat: um(['Moradia', 'Contas', 'Assinaturas', 'Assinaturas', 'Saúde', 'Transporte', 'Educação']), valor, dia: 1 + n(31), ...(anual ? { cada: 'ano' } : r() < .15 ? { ate: M.somaMes(m0, -1 - n(4)) } : {}), ...(Object.keys(hist).length ? { hist } : {}) }; });
  return { hoje, inicio, renda: cent(2500 + r() * 5000), tx, fixos, tetoInicial: 500 + n(5000) };
};
const estado = readFileSync(PROTO + '/financas/estado.js', 'utf8');
function visoes(D, meses) { // a coluna e "o que já saiu" de estado.js, com a tela de mentira
  const cx = vm.createContext({ Math, Object, Date, JSON, Set, Array, isNaN, URLSearchParams, location: { search: '' }, MV: { est: {}, avisa() {} }, FinMotor: M, FinDados: { ...D, investimentos: [], vr: { valor: 1800, recarga: 5, acumula: true, inicio: D.inicio, registros: [] }, taxas: { cdi: 10, ipca: 4 } } });
  vm.runInContext(estado + ';globalThis.o=FIN', cx); const F = cx.o; const limpo = v => v.itens.map(x => [x.k, x.a, Number.isFinite(x.b) ? x.b : 0]); // sem nada que varie, o protótipo divide zero por zero
  return meses.map(m => { F.e.mes = m; const v = F.visao(); return { mes: m, itens: limpo(v), total: v.total, ev: v.ev, saiu: ['Moradia', 'Transporte', 'Mercado', 'Lazer'].map(c => F.saiu(c, m || F.F.mes)) }; });
}
vm.runInThisContext(readFileSync(PROTO + '/financas/dados.js', 'utf8')); const KIT = globalThis.FinDados; // a mesa do protótipo
KIT.vr.valor = 1800; KIT.tetoInicial = 3000; for (const f of KIT.fixos) if (f.cat === 'Transporte') { f.id = 'estacionamento'; f.nome = 'Estacionamento'; } // os números de exemplo daqui
const casos = [];
for (let i = 0; i < 60; i++) {
  const D = i ? mesa(i) : { hoje: KIT.hoje, inicio: KIT.inicio, renda: KIT.renda, tx: KIT.tx.filter(x => x.nat !== 'in'), fixos: KIT.fixos, tetoInicial: KIT.tetoInicial }, C = M.custo(D), semanas = M.dias(D.inicio, D.hoje) >= 7, f = semanas ? M.fechamento(D) : null, teto = D.tetoInicial, longe = C.hist.length >= 6;
  const vs = l => longe ? (x => [M.quantil(x, .1), M.quantil(x, .9)])([...l].sort((a, b) => a - b)) : [Math.min(...l), Math.max(...l)]; // com 6 meses inteiros, p10 a p90 (regra da especificação)
  const faixa = c => C.pouco ? [c.menor, c.maior] : vs(C.hist.map(h => h.cat[c.nome]?.vari ?? 0)).map(v => cent(c.fixo + v));
  casos.push({ D, custo: { pouco: C.pouco, total: C.total, fixo: C.fixo, vari: C.vari, faixa: C.pouco ? [C.menor, C.maior] : vs(C.hist.map(h => h.vari)).map(v => cent(C.fixo + v)), eventual: C.eventual, sobra: C.sobra, meses: C.meses, parcial: C.parcial?.mes ?? null, semLugar: C.semLugar.length, fora: C.fora.length,
    cats: C.cats.map(c => [c.nome, c.fixo, c.vari, c.total, ...faixa(c), c.meses]), hist: C.hist.map(h => [h.mes, h.total, h.vari, h.eventual]) },
    fecha: f && { baixo: f.baixo, meio: f.meio, alto: f.alto, falta: f.falta, feito: f.feito, meioDia: f.faixa[f.faixa.length >> 1], chance: [teto, f.meio, f.alto].map(f.chance) },
    mudou: C.meses.length > 1 ? M.mudou(D, C, C.meses.at(-2), C.meses.at(-1)) : [], caber: { teto, l: M.alavancas(D, C, teto) }, visao: semanas ? visoes(D, [null, ...(C.meses.length ? [C.meses.at(-1)] : []), D.hoje.slice(0, 7)]) : [] });
}
gravar('proto-custo', casos);

const taxas = () => { const a = {}, b = {}; for (let y = 2026; y < 2031; y++) { a[y] = cent(7 + r() * 7); b[y] = cent(2.5 + r() * 3); } return { cdi: cent(8 + r() * 7), ipca: cent(3 + r() * 3), ...(r() < .8 ? { focus: { selic: { data: '2026-12-01', anos: a }, ipca: { data: '2026-12-01', anos: b } } } : {}) }; };
const inv = hoje => Array.from({ length: n(5) }, (_, i) => { const aplicado = cent(200 + r() * 9000), t = n(4), x = { id: 'i' + i, nome: 'I' + i, valor: cent(aplicado * (1 + r() * .1)), em: hoje }; if (r() < .9) x.aplicado = aplicado; if (r() < .9) x.bruto = cent(x.valor * (1 + r() * .02)); if (r() < .85) x.compra = M.somaDias(hoje, -n(900)); if (r() < .6) x.venc = M.somaDias(hoje, n(3000) - 40); if (r() < .2) x.isento = true; if (t === 0) { x.idx = 'IPCA'; x.fixa = cent(3 + r() * 4); } else if (t === 1) { x.idx = 'CDI'; x.pct = um([100, 104, 92.5]); } else if (t === 2) x.fixa = cent(8 + r() * 6); return x; });
gravar('proto-projecao', Array.from({ length: 24 }, (_, i) => {
  const hoje = M.somaDias('2026-06-01', n(500)), D = { hoje, taxas: taxas(), investimentos: inv(hoje) }, o = i % 6 === 0 ? { risco: false } : i % 6 === 1 ? { caminhos: 60, ate: 120 } : {}; if (i % 3 === 0) o.juro = cent(r() * 10) / 100;
  const B = M.base(D, o), sd = B.sd = um([0, 250, 900]), ap = um([0, 100, 500, 1234, 3000]), real = r() < .7, alvo = um([10000, 100000, 500000]);
  return { hoje, taxas: D.taxas, inv: D.investimentos, o, sd, ap, real, alvo, juro: B.juro, mercado: M.juroReal(D), agora: M.juroReal(D, 'hoje'), em: [0, 1, 7, 36, 60.5, 120, 419].map(m => M.em(B, ap, m, real)), traco: (t => [t.length, t[t.length >> 1], t.at(-1)])(M.traco(B, ap, o.ate || 415, real)), chega: M.chegada(B, ap, alvo, { real }), det: [12, 60, 120].map(m => (d => [d.liq, d.bruto])(M.detalhe(B, ap, m, { real }))) };
}));

/* ---------- VR: os mesmos casos servem ao núcleo (VrTest.kt) e ao servidor (vr.test.mjs) ---------- */
gravar('proto-vr', Array.from({ length: 90 }, (_, i) => {
  const hoje = M.somaDias('2026-06-01', n(700)), recarga = um([1, 5, 10, 15, 28, 30, 31]), inicio = M.somaDias(hoje, -(1 + n(100))), freq = um([.05, .3, .6, .9]), teto = um([30, 80, 250]); let k = 0;
  const registros = []; for (let d = inicio; d <= hoje; d = M.somaDias(d, 1)) while (r() < freq) { registros.push({ id: 'v' + k++, dia: d, desc: um(['Almoço', 'Mercado', 'Padaria']), valor: cent(4 + r() * teto) }); if (r() < .4) break; }
  if (i % 5 === 0) registros.length = 0; else if (i % 4 === 0 && registros.length) { const u = registros.at(-1).dia; for (let q = 0; q < 1 + n(2); q++) { const d = M.somaDias(hoje, -n(3)); registros.push({ id: 'a' + q, dia: d, desc: 'Não registrado', valor: um([1, -1, 1, 1]) * cent(20 + r() * 400), acerto: true, desdeDia: u < d ? u : M.somaDias(d, -1) }); } }
  const D = { hoje, vr: { valor: um([1800, 900, 600.5]), recarga, acumula: r() < .7, inicio, registros }, tx: Array.from({ length: n(30) }, (_, j) => ({ id: 't' + j, dia: M.somaDias(hoje, -n(40)), desc: 'x', valor: cent(5 + r() * 90), cat: um(['Mercado', 'Restaurantes', 'Lazer']), nat: um(['v', 'v', 'e']) })) };
  const { reg, ciclos, ...v } = M.vr(D); return { D, v: { ...v, reg: reg.length, ciclos: ciclos.map(c => [c.de, c.ate, c.credito, c.gasto, c.saldo, c.fim]) } };
}));

/* ---------- a caixa de Finanças ---------- */
const folhas = readFileSync(PROTO + '/financas/folhas.js', 'utf8');
{
  const D = { hoje: KIT.hoje, inicio: KIT.inicio, renda: KIT.renda, tx: KIT.tx, fixos: KIT.fixos, tetoInicial: 3000, investimentos: [], vr: KIT.vr, taxas: KIT.taxas };
  const cx = vm.createContext({ Math, Object, Date, JSON, Set, Array, isNaN, isFinite, URLSearchParams, location: { search: '' }, MV: { est: {}, avisa() {} }, FinMotor: M, FinDados: D, document: { addEventListener() {} }, I: () => '', esc: x => x, lig: () => '' });
  vm.runInContext(estado + ';globalThis.FIN=FIN;' + folhas + ';globalThis.o=FIN', cx); const F = cx.o;
  const GASTOS = ['almoço 32', 'gastei 32,50 no almoço', 'pizza ontem 48', 'R$ 1.234,56 mala', '12 café', 'uber 23,9 anteontem', 'farmácia 40 reais', 'feira 96.40 em dinheiro', '15', 'presente da mãe 80', 'bar 50 vr', 'cinema 42 hoje', 'nada aqui', 'quanto gastei 30', 'mercado 0', 'show do parque 120,00', 'aluguel 1.200', 'internet 99,90'];
  const PERG = ['quanto gastei com transporte', 'transporte desde outubro', 'quanto foi de pizza em novembro', 'comida este mês', 'mercado mês passado', 'quanto pago de streaming por ano', 'quando chego a 100 mil', 'quanto tempo até 1 milhão', 'por que dezembro pesou', 'o que mudou', 'cabe no teto?', 'e se eu guardar 200 a mais', 'até quando dura o vr', 'qual meu custo de vida', 'para onde vai meu dinheiro', 'qual a capital da França?', 'saúde em outubro', 'compras em dezembro', 'conta de luz por ano', 'chego a 250.000 quando'];
  const limpa = x => x && JSON.parse(JSON.stringify(x));
  gravar('proto-caixa', [{ D: { ...D, tx: D.tx.filter(x => x.nat !== 'in') }, gastos: GASTOS.flatMap(t => ['custo', 'vr'].map(aba => { F.e.aba = aba; return { t, aba, r: limpa(F.Fo.gasto(t)) }; })), perguntas: PERG.map(t => { const q = limpa(F.Fo.pergunta(t, false)); return { t, r: q, soma: q?.k === 'soma' ? q.per.map(m => M.soma(q.cs, c => c === 'Compras' ? M.soma(D.tx.filter(x => x.nat === 'e' && M.mesDe(x.dia) === m), x => x.valor) : F.saiu(c, m))) : null }; }) }]);
}

/* ---------- agenda: dias da repetição, exceções, lado a lado, tempo livre e a leitura do texto ---------- */
{
  const cx = vm.createContext({ window: {}, Math, Date, Map, Set, structuredClone }); vm.runInContext(readFileSync(PROTO + '/agenda/regras.js', 'utf8') + ';globalThis.A=window.AG', cx); const A = cx.A, limpa = x => JSON.parse(JSON.stringify(x));
  const hm = () => `${String(6 + n(17)).padStart(2, '0')}:${um(['00', '15', '30', '45'])}`, dia0 = '2027-01-01', dia = k => A.mais(dia0, n(k));
  const ev = i => { const d = dia(40), h = r() < .75 ? hm() : undefined, e = { id: 'e' + i, t: 'Evento ' + i, d, ag: 'pessoal' }; if (h) { e.h = h; if (r() < .8) e.f = A.hm(A.min(h) + 15 + n(12) * 15); }
    if (r() < .45) { e.rep = um([{ f: 'dia' }, { f: 'semana', dias: [n(7)] }, { f: 'semana', dias: [1, 3, 5] }, { f: 'semana', dias: [n(7), n(7)], cada: 2 }, { f: 'mes' }, { f: 'ano' }]); if (r() < .3) e.rep.ate = A.mais(d, n(60)); if (r() < .5) { e.exc = {}; for (let k = 0; k < 40 && Object.keys(e.exc).length < 3; k++) { const o = A.mais(d, n(50)); if (A.doDia([e], o).length) e.exc[o] = um([null, { t: 'Mudou' }, { h: '08:30', f: '09:00' }, { d: A.mais(o, 1 + n(3)) }]); } } }
    else if (r() < .2) { e.df = A.mais(d, 1 + n(4)); delete e.h; delete e.f; } return e; };
  gravar('proto-agenda', Array.from({ length: 40 }, () => {
    const evs = Array.from({ length: 3 + n(9) }, (_, i) => ev(i)), dias = Array.from({ length: 12 }, () => dia(75));
    return { evs: limpa(evs), agora: '11:20', hoje: A.HOJE, dias: dias.map(d => { const l = A.doDia(evs, d); return { d, l: l.map(e => [e.serie || e.id, e.d0 || '', e.t, e.h || '', e.f || '', e.dN || 0, e.dT || 0]), col: [...A.colunas(l)].map(([id, g]) => [id, g.c, g.n, g.v]), vaos: A.vaos(l, d, '11:20').map(v => [v.de, v.ate, v.antes]), pro: A.proximo(l, '11:20')?.id || '' }; }) };
  }));
  const FRASES = ['dentista quinta às 15h', 'almoço com a Ana amanhã 12h30', 'reunião das 14h às 15h30 na sexta', 'reunião de 9 às 10h30 segunda', 'prova dia 25 às 8h', 'show 30/1 às 20h', 'viagem 11 de fevereiro o dia todo', 'academia toda segunda às 18h', 'aula todas as terças 19:00', 'remédio todo dia às 8h', 'aluguel todo mês dia 5', 'me lembra de comprar pilha', 'lembrar de levar o exame amanhã às 9h', 'consulta na Rua das Acácias, 120 quarta às 10h avisa 30 min antes', 'ônibus no Tietê 11/2 às 22h', 'reunião 10h por 40 min', 'curso às 9h por 2h sábado', 'cinema hoje às 23h', 'almoço meio-dia', 'comprar 3 pães', 'ligar para o banco', 'depois de amanhã às 7 exame', 'festa próximo sábado às 21h', 'dentista 5/1', 'jantar em Santos domingo 20h', 'corte de cabelo 14:30', 'revisar relatório terça-feira', 'lembrete: pagar o condomínio dia 19 9h', 'avisar a mãe', 'reunião às 25h', 'dia 40 festa', 'café com a Bia às 16h15 no Centro'];
  gravar('proto-ler', FRASES.map(t => { const e = A.ler(t, A.HOJE), { partes, ag, ...x } = e; return { t, base: A.HOJE, r: limpa(x), partes: partes.map(p => [p[0], p[1], p[2]]) }; }));
}

/* ---------- notas: pedaços, texto puro, prévia, seções, datas, busca com trecho e "Anotar" ---------- */
{
  const cx = vm.createContext({ window: {}, Math, Date, esc: x => String(x), I: () => '' }); vm.runInContext(readFileSync(PROTO + '/notas/regras.js', 'utf8') + ';globalThis.N=window.NO', cx); const N = cx.N, limpa = x => JSON.parse(JSON.stringify(x));
  const FR = ['Ir na quinta à noite e voltar na segunda cedo.', 'Reservar na véspera', 'O **relatório** sai na quarta, 20', 'Capítulo 2 do [livro de acordes](https://exemplo.com/acordes).', 'O pulso não anda com o ~~braço~~ polegar', 'Três ovos: uma xícara de óleo', 'Será que dá?', 'Ação, coração e João'];
  const linha = () => um([() => um(FR), () => '## ' + um(['Levar', 'Decidido', 'Dúvida']), () => '- ' + um(FR), () => '- [ ] ' + um(['Tênis velho', 'Protetor', 'Pilha']), () => '- [x] Capa de chuva', () => '  - ' + um(FR), () => '1. ' + um(FR), () => '> ' + um(FR), () => '![Foto](imagem:img_00000000000000000000)', () => '', () => '| Mês | Meta |\n|---|---:|\n| Outubro | 120 |', () => '```\ncódigo | aqui\n\n- [ ] x\n```'])();
  const corpo = () => Array.from({ length: n(9) }, linha).join('\n'), TIT = ['Paraty em fevereiro', 'Medidas da estante', 'Reunião do projeto', 'Aula de violão', 'Ideia no ônibus', 'Ação da quinta', ''];
  const casosN = Array.from({ length: 80 }, () => { const md = corpo(), d = new Date(Date.UTC(2027, 0, 12) - um([n(8), n(40), n(500)]) * 864e5).toISOString().slice(0, 10), h = `${String(n(24)).padStart(2, '0')}:${String(n(60)).padStart(2, '0')}`; return { md, d, h, partes: limpa(N.partes(md)), puro: N.puro(md), previa: N.previa({ md }), quando: N.quando({ d }), completa: N.completa({ d, h }), secao: N.secao({ d }) }; });
  gravar('proto-notas', casosN);
  const l = casosN.slice(0, 40).map((c, i) => ({ id: 'n' + i, t: TIT[i % TIT.length], md: c.md }));
  gravar('proto-notas-busca', [{ notas: l, buscas: ['quinta', 'acao', 'TÊNIS', 'p', 'reuniao', 'não anda', 'nada disso', ' ', 'jo', 'xícara de óleo', 'codigo'].map(q => ({ q, r: limpa(N.procura(l, q)).map(x => [x.n.id, x.tr, N.acende(x.tr, q)]) })) }]);
  gravar('proto-notas-anotar', ['comprar pão', 'ideia\numa prateleira na entrada\n\nsó para chave', 'O pulso não anda com o polegar, nem com o cotovelo, e é isso que quer dizer mão relaxada no fim das contas', '  élan  '].map(s => { const x = N.deTexto(s); return { s, t: x.t, md: x.md }; }));
}
