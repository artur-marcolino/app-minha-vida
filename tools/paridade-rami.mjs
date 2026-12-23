// Casos da conversa (blocos, turnos e textos) rodando o JavaScript original; ConversaTest.kt tem de dar o mesmo resultado.
//   node tools/paridade-rami.mjs
import { mkdirSync, readFileSync, writeFileSync } from 'node:fs';
import { limparMensagens } from '../src/historico.js';
import { aplicarEvento, blocosDeMensagem, fundir, agrupar, resumoGrupo, nomeDaEtapa, fazendoAgora, textoDosBlocos, duracaoCurta } from '../src/client/app/hermes-blocos.js';
import { juntarTurnos, resumoPassos, fmtCusto, fmtTokens, fmtDuracao } from '../src/client/app/hermes-pensamento.js';
import { semTitulo } from '../src/client/app/markdown.js';

const DIR = new URL('../android/nucleo/src/test/resources/paridade/', import.meta.url);
mkdirSync(DIR, { recursive: true });
const gravar = (nome, casos) => { writeFileSync(new URL(nome + '.json', DIR), JSON.stringify(casos)); console.log(nome, casos.length); };
const copia = x => JSON.parse(JSON.stringify(x));

// funções que moram em arquivos com imports do navegador: pega só o trecho delas
const trecho = (arq, de, ate) => { const s = readFileSync(new URL('../src/client/app/' + arq, import.meta.url), 'utf8'); const i = s.indexOf(de), f = s.indexOf(ate, i); if (i < 0 || f < 0) throw new Error('trecho sumiu de ' + arq); return s.slice(i, f).replace(/^export /gm, ''); };
const { textoParaFala, pedacos } = new Function('semTitulo', trecho('hermes-voz.js', 'export function textoParaFala', 'function vozPt') + '; return { textoParaFala, pedacos };')(semTitulo);
const { parseDelimited, fmtBytes } = new Function('MAX_CSV_ROWS', trecho('hermes-arquivos.js', 'export function fmtBytes', 'export function fileUrl') + trecho('hermes-arquivos.js', 'export function parseDelimited', '/* ---------- redução') + '; return { parseDelimited, fmtBytes };')(1000);
const { inicioDe, semRespostaAtual, daOutraVoz, antesDaExecucao } = new Function(trecho('hermes.js', 'function inicioDe', 'export async function hmLoadMessages') + '; return { inicioDe, semRespostaAtual, daOutraVoz, antesDaExecucao };')();

let s = 20261222;
const r = () => { s |= 0; s = s + 0x6D2B79F5 | 0; let t = Math.imul(s ^ s >>> 15, 1 | s); t = t + Math.imul(t ^ t >>> 7, 61 | t) ^ t; return ((t ^ t >>> 14) >>> 0) / 4294967296; };
const n = k => Math.floor(r() * k), um = a => a[n(a.length)];

/* ---------- respostas inventadas: a mesma história contada pelo fluxo e pelo histórico ---------- */
const real = JSON.parse(readFileSync(new URL('./test/dados/hermes-real.json', import.meta.url)));
const FRASES = ['Vou olhar isso.', 'Entendi: primeiro leio o arquivo, depois rodo os testes.', 'Achei o problema.\n\n- item um\n- item dois', 'Pronto.', ' Falta pouco ', 'Ficou assim: **ok**.', 'Isso mesmo.'];
const FERR = [['read_file', { path: '/a/hermes.js' }], ['terminal', { command: 'npm test' }], ['terminal', { command: 'sleep 5', background: true }], ['web_search', { query: 'preço do ingresso' }], ['web_extract', { urls: ['https://www.site.com/a?b=1#c'] }], ['memory', { action: 'add' }], ['mcp__app__criar_tarefa', { titulo: 'x' }], ['mcp__codegraph__codegraph_explore', { query: 'y' }], ['ferramenta_nova', { a: 1 }]];
let hora = 1797914670, idm = 1;
function historia() {
  const linhas = [], evs = []; let seq = 0;
  const ev = (event, d = {}) => evs.push({ event, timestamp: hora += r() * 2, seq: seq++, ...d });
  const linha = (role, d) => linhas.push({ id: idm++, role, timestamp: hora += .01, ...d });
  linha('user', { content: 'pedido ' + idm });
  const passos = 1 + n(5);
  for (let p = 0; p < passos; p++) {
    const pensa = r() < .3 ? um(['Preciso ver o código antes.', 'Talvez falte um teste.']) : '';
    if (pensa && r() < .5) ev('reasoning.available', { text: pensa });
    const fala = r() < .7 || p === passos - 1 ? um(FRASES) + (r() < .3 ? ' ' + idm : '') : '';
    for (let i = 0; i < fala.length;) { const k = 1 + n(14); ev('message.delta', { delta: (i === 0 && p ? '\n\n' : '') + fala.slice(i, i + k) }); i += k; }
    if (fala && r() < .2) ev('message.interim', { text: fala, already_streamed: r() < .5 });
    const ch = [], res = [];
    if (p < passos - 1) for (let k = n(4); k--;) {
      const id = 'toolu_' + idm++ + n(99);
      if (r() < .2) { const todos = [1, 2, 3].map(i => ({ content: 'Passo ' + i, status: um(['pending', 'in_progress', 'completed', 'cancelled']) })); ch.push({ id, function: { name: 'todo_list', arguments: JSON.stringify({ todos }) } }); res.push([id, JSON.stringify({ todos })]); ev('tool.started', { tool: 'todo_list', tool_call_id: id }); ev('tool.completed', { tool: 'todo_list', tool_call_id: id }); continue; }
      if (r() < .1) { ch.push({ id, function: { name: 'mcp__app__passar_ao_hermes', arguments: '{"titulo":"Relatório"}' } }); res.push([id, JSON.stringify({ trabalho: 'trab' + idm, titulo: 'Relatório' })]); ev('tool.started', { tool: 'mcp__app__passar_ao_hermes', tool_call_id: id }); ev('tool.completed', { tool: 'mcp__app__passar_ao_hermes', tool_call_id: id }); continue; }
      if (r() < .1) { const goals = ['Somar', 'Dizer a capital'], d = 'deleg_' + idm; ch.push({ id, function: { name: 'delegate_task', arguments: JSON.stringify({ tasks: goals.map(goal => ({ goal })) }) } }); res.push([id, JSON.stringify({ delegation_id: d, goals, ...(r() < .4 ? { results: [{ status: 'completed', duration_seconds: 2.5, summary: 'quatro' }, { status: 'failed', error: 'caiu' }] } : {}) })]); ev('tool.started', { tool: 'delegate_task', tool_call_id: id }); ev('tool.completed', { tool: 'delegate_task', tool_call_id: id }); continue; }
      const [nome, a] = um(FERR), falha = r() < .2;
      ch.push({ id, function: { name: nome, arguments: JSON.stringify(a) } });
      ev('tool.started', { tool: nome, tool_call_id: id, preview: Object.values(a)[0] + '' });
      ev(falha && r() < .3 ? 'tool.failed' : 'tool.completed', { tool: nome, tool_call_id: r() < .05 ? null : id, error: falha, preview: r() < .2 ? 'saída curta' : '' });
      res.push([id, JSON.stringify(falha ? { output: '', error: 'não deu', exit_code: 1 } : { output: 'feito ' + idm, exit_code: 0, error: null })]);
    }
    if (fala || ch.length || pensa) linha('assistant', { content: fala, ...(ch.length ? { tool_calls: ch } : {}), ...(pensa ? { reasoning: pensa } : {}) });
    for (const [id, content] of res) linha('tool', { tool_call_id: id, content });
    if (r() < .15 && p < passos - 1) { const t = um(['Em maiúsculas.', 'Mais curto, por favor']); linhas.push({ id: idm++, role: 'user', display_kind: 'steer', timestamp: hora += .01, content: '[OUT-OF-BAND USER MESSAGE — direta]\n' + t + '\n[/OUT-OF-BAND USER MESSAGE]' }); }
  }
  return { linhas, evs };
}
const gravado = l => limparMensagens(l.filter(x => x.role !== 'user' || x.display_kind === 'steer'));
const blocos = ms => ms.reduce((b, m) => blocosDeMensagem(b, m), []);

const casos = [];
const historias = [real.ferramentas, real.subagentes].map(x => ({ linhas: x.historico, evs: x.eventos })).concat(Array.from({ length: 70 }, historia));
for (const { linhas, evs } of historias) for (let k = 0; k < 3; k++) {
  const corteH = n(linhas.length + 1), de = r() < .5 ? 0 : n(evs.length), ate = de + n(evs.length - de + 1);
  const ms = gravado(linhas.slice(0, corteH)), vivos = evs.slice(de, ate);
  const v = [];
  vivos.forEach((e, i) => { aplicarEvento(v, e.event, e); if (i === (vivos.length >> 1) && r() < .2) v.push({ t: 'aprovar', id: 'ap1', run_id: 'run_1', comando: 'rm x', motivo: '', estado: 'pendente', busy: false, err: '' }); else if (i === (vivos.length >> 1) && r() < .2) v.push({ t: 'voce', texto: 'Mais curto, por favor' }); });
  const comMais = v.some(b => b.t === 'aprovar') ? 'aprovar' : v.some(b => b.t === 'voce') ? 'voce' : '';
  const g = blocos(ms), f = fundir(copia(g), copia(v));
  casos.push({ ms, vivos, v: copia(v), comMais, g: copia(g), f, texto: textoDosBlocos(f), agora: fazendoAgora(f), grupos: agrupar(f).map(b => (b.t === 'grupo' ? [b.id, b.itens.length, resumoGrupo(b.itens)] : [b.t])), nomes: f.filter(b => b.t === 'etapa').map(b => nomeDaEtapa(b)) });
}
gravar('conversa-blocos', casos);

/* ---------- turnos: várias perguntas, duas vozes, avisos da máquina ---------- */
const turnos = [];
for (let i = 0; i < 120; i++) {
  let l = [];
  const duas = r() < .6;
  for (let k = 1 + n(4); k--;) { const h = limparMensagens(historia().linhas), com = duas ? um(['rami', 'hermes']) : undefined; for (const m of h) if (com) m.com = com; l.push(...h); }
  // a outra voz fala no meio
  if (duas && r() < .5) for (let k = n(4); k--;) { const a = n(l.length), [m] = l.splice(a, 1); l.splice(Math.max(0, a - 1 - n(3)), 0, m); }
  const d = l.flatMap(m => m.chamadas || []).find(c => c.sub && !c.sub.resultados);
  if (d) l.push({ id: 'z' + i, papel: 'sistema', texto: '', ferramentas: [], em: l.at(-1).em + 900, sub: { id: d.sub.id, resultados: [{ n: 1, meta: 'Somar', ok: true, estado: 'completed', ms: 1200, texto: 'quatro' }, { n: 2, meta: '', ok: false, estado: 'failed', ms: 0, texto: 'caiu' }] } });
  if (r() < .2) l.splice(n(l.length + 1), 0, { id: 'n' + i, papel: 'sistema', texto: 'Aviso da máquina', ferramentas: [], em: r() < .5 ? null : 5 });
  if (r() < .5) for (const m of l) if (m.papel === 'hermes' && r() < .3) m.custo = { usd: r() };
  l = l.map((m, j) => ({ ...m, id: String(m.id), em: m.em || null, custo: m.custo || null }));
  const t = juntarTurnos(copia(l)), alvo = um(l.filter(m => m.papel === 'dono')), com = duas ? alvo?.com : undefined, interno = r() < .2, desde = alvo?.em || 0, inicio = r() < .8 ? alvo?.texto || '' : 'outra coisa';
  turnos.push({ l, t: t.map(x => ({ id: x.id, papel: x.papel, com: x.com ?? null, texto: x.texto, ferramentas: x.papel === 'dono' ? [] : x.ferramentas, blocos: x.blocos || [], em: x.em ?? null, custo: x.custo ?? null, duracao: x.duracao ?? null, resumo: x.papel === 'dono' ? '' : resumoPassos(x.passos, x.duracao, x.blocos) })),
    run: { com: com ?? null, inicio, desde, interno }, antes: antesDaExecucao(l, { com, inicio, desde, interno }).map(m => m.id) });
}
gravar('conversa-turnos', turnos);

const TX = ['Olá', '# Título\n\nTexto com **negrito**, _ênfase_ e `código`.\n\n```js\nconst a = 1;\n```\nfim', '- [ ] fazer\n- [x] feito\n- item\n> citação', '| a | b |\n|---|---|\n| 1 | 2 |', 'Veja [o site](https://x.com/a) e https://y.com/b?c=1 agora! Certo?', 'Custa R$50 e R$ 12,30.', '[[arquivo:arq_abcdefghij0123456789]]\n\nSegue o arquivo.', 'Fim.\n[[titulo: Plano da semana]]', 'Fim [[tit', 'Fim [[título: ab', 'a\n\n\n\nb\n---\nc', '', '   ', 'Frase um. ' .repeat(60), 'x '.repeat(300), '***muito*** ~~riscado~~ __forte__', 'Linha\u00a0dura [[ Titulo : X ]] resto', '```\nsem fim', '![foto](a.png) e *uma* coisa'];
gravar('conversa-textos', TX.map(t => ({ t, sem: semTitulo(t), fala: textoParaFala(t), pedacos: pedacos(textoParaFala(t)) })));
const NUM = [null, 0, .004, .01, .0149, .015, .1832, .185, 1.5, 12.345, 999, 1000, 1049, 1050, 41771, 999949, 1e6, 1250000, 1255000, 59499, 59500, 72000, 120000, 3600000, -5];
gravar('conversa-numeros', NUM.map(v => ({ v, custo: fmtCusto(v), tokens: fmtTokens(v), duracao: fmtDuracao(v), curta: duracaoCurta(v || 0), bytes: fmtBytes(v || 0) })));
const CSV = ['a,b\n1,2\n', 'nome;valor\n"Pão; francês";"1,50"\nLeite;4', '"a ""b""",c\r\n\r\nd,e', 'só uma', '', '\ufeffx,y\n,\n'];
gravar('conversa-csv', CSV.flatMap(t => [false, true].map(tsv => { const o = parseDelimited(t, tsv); return { t, tsv, r: [o.header, ...o.body].filter(l => l.length) }; })));
