// Gera casos de Hábitos e Notas rodando o JavaScript original; HabitosTest e NotasTest têm de dar o mesmo resultado.
//   node tools/paridade-habitos-notas.mjs
import { mkdirSync, readFileSync, writeFileSync } from 'node:fs';
import { addDays, MES, norm, pad, parse } from '../src/client/app/base.js';
import { renderMarkdown } from '../src/client/app/markdown.js';
import { habitosDoWeb, recorte } from './habitos-fonte.mjs';

const DIR = new URL('../android/nucleo/src/test/resources/paridade/', import.meta.url);
mkdirSync(DIR, { recursive: true });
const gravar = (nome, casos) => { writeFileSync(new URL(nome + '.json', DIR), JSON.stringify(casos)); console.log(nome, casos.length); };
let s = 98;
const r = () => { s |= 0; s = s + 0x6D2B79F5 | 0; let t = Math.imul(s ^ s >>> 15, 1 | s); t = t + Math.imul(t ^ t >>> 7, 61 | t) ^ t; return ((t ^ t >>> 14) >>> 0) / 4294967296; };
const n = k => Math.floor(r() * k), um = a => a[n(a.length)];

/* ---------- hábitos ---------- */
let hj = '2026-12-22'; const S = { habits: [] }, H = habitosDoWeb(() => hj, S);
const habito = i => {
  const goal = r() < .45 ? um([1, 2.5, 8, 20, '8']) : um([0, undefined]), dias = 1 + n(um([5, 40, 130])), chance = um([.2, .6, .9, 1]), log = {};
  for (let k = 0; k < dias; k++) if (r() < chance) log[addDays(hj, -k)] = goal ? um([true, 1, 2, 5, 8, 8, 20, '8', 0]) : um([true, true, true, 1, false]);
  if (r() < .1) log[addDays(hj, 2)] = true;
  return { id: 'h' + i, name: um(['Ler', 'Meditar']), log, ...(goal === undefined ? {} : { goal }), ...(r() < .8 ? { freq: um(['d', 's', 'w']) } : {}), ...(r() < .7 ? { days: [0, 1, 2, 3, 4, 5, 6].filter(() => r() < .5) } : {}), ...(r() < .7 ? { n: um([0, 1, 2, 3, 6, 9, '4']) } : {}), ...(r() < .8 ? { start: addDays(hj, -n(dias + 20) + (r() < .05 ? 9 : 0)) } : {}), ...(r() < .1 ? { arch: 1 } : {}) };
};
const contas = [];
for (let i = 0; i < 400; i++) {
  hj = um(['2026-12-22', '2026-12-20', '2026-12-26', '2027-01-01', '2028-02-29', '2026-03-02']);
  const h = habito(i), sc = H.hScores(h), dias = [0, 1, 2, 6, 7, 30, -2].map(k => addDays(hj, -k));
  contas.push({ hoje: hj, h, r: { inicio: H.hStart(h), seq: H.hStreak(h), recorde: H.hBest(h), taxa: H.hRate(h), reps: H.hReps(h), faltou: H.hMissed(h), forca: sc.length ? sc.at(-1).v : 0, serie: sc.length, freq: H.hFreqTxt(h), seqTxt: H.hStrTxt(h, H.hStreak(h)) + ' ' + H.hSeg(h, H.hStreak(h)),
    dias: dias.map(d => ({ d, bruto: H.hRaw(h, d), parte: H.hVal(h, d), feito: H.hDone(h, d), previsto: H.hSched(h, d), devido: H.hDue(h, d), semana: H.wkCount(h, H.wkStart(d)) })) } });
}
gravar('habitos', contas);
const grupos = [];
for (let i = 0; i < 20; i++) {
  hj = um(['2026-12-22', '2026-12-20', '2026-12-26', '2028-02-29']);
  const L = Array.from({ length: 1 + n(5) }, (_, k) => habito(k)); S.habits = L;
  const A = L.filter(h => !h.arch), [mapa] = A.length ? H.hHeat(A) : [''];
  const sem = [...H.hWdays(A).matchAll(/<td class="num">([^<]*)<\/td>/g)].map(m => m[1]);
  grupos.push({ hoje: hj, L, r: { completo: H.hAllDone(), semana: sem, mapa: [...mapa.matchAll(/<i class="(\w+)(?: td)?"(?: data-t="([^:]+): ([^"]*)")?><\/i>/g)].filter(m => m[2]).map(m => [m[2], m[1], m[3]]) } });
}
gravar('habitos-grupos', grupos);
const NOMES = ['Sem celular na cama', 'Guardar dinheiro', 'Beber água', 'beber menos café', 'Não fumar', 'Ler', 'Leitura', 'Ler antes de dormir', 'Correr 5 km', 'Academia', 'Caminhar', 'Estudar inglês', 'Estudar', 'Parar de comer doce', 'Zero álcool', 'Tomar remédio', 'Vitamina D', 'Escovar os dentes', 'Ligar para a mãe', 'Pagar contas', 'Lavar louça', 'Lavar roupa', 'Regar plantas', 'Jogar xadrez', 'Jogar', 'Tocar violão', 'Orar', 'Meditação', 'Acordar cedo', 'Dormir até 23h', '', '   ', 'xyz', 'Ar', 'Fé', 'Arrumar a cama', 'Evitar rede social', 'Investir', 'Passear com o cachorro', 'Rotina da manhã', 'limpar a casa', 'NADAR', 'Pilates', 'Prancha 1 minuto', 'cortar gastos', 'Chá sem açúcar', 'menos tela', 'pressão', 'Escrever diário', 'Programar', 'corr', 'app do banco'];
gravar('habitos-icones', NOMES.map(t => ({ t, r: H.hAuto(t) })));

/* ---------- notas: datas da lista, prévia, nome do arquivo e formatação ---------- */
const fonte = readFileSync(new URL('../src/client/app/pagina-notas.js', import.meta.url), 'utf8');
const N = new Function('parse', 'addDays', 'pad', 'MES', recorte(fonte, 'const SEM_CURTO', 'const IC = {') + recorte(fonte, 'function notaDataInfo', 'function notaAtual') + 'return {fmtDataLista,fmtDataEditor,notaPreview,nomeArquivoNota,weekStartIso,notaDataInfo}')(parse, addDays, pad, MES);
const ta = { value: '', selectionStart: 0, focus() {}, setSelectionRange(a) { this.pos = a; }, dispatchEvent() {} }, ACOES = {};
new Function('ACOES', '$', 'Event', recorte(fonte, 'ACOES.ntsfmt = ', 'ACOES.ntskbd'))(ACOES, () => ta, class {});
const datas = [];
for (const hoje of ['2026-12-22', '2026-12-20', '2027-01-02']) for (const d of [0, 1, 2, 3, 6, 8, 40, 400, -1]) {
  const dia = addDays(hoje, -d), hm = um(['00:05', '09:30', '23:59']), ts = +new Date(dia + 'T' + hm), ws = N.weekStartIso(hoje), sec = dia >= hoje ? 'hoje' : dia >= ws ? 'semana' : 'antes';
  datas.push({ hoje, dia, hm, sec, lista: N.fmtDataLista(ts, sec, hoje, ws, +hoje.slice(0, 4)), fixa: N.fmtDataLista(ts, 'fixadas', hoje, ws, +hoje.slice(0, 4)), ed: N.fmtDataEditor(ts, +hoje.slice(0, 4)) });
}
gravar('notas-datas', datas);
gravar('notas-nomes', ['', '  ', 'Lista do mercado', ' ideias  para\tférias ', 'ação', 'a\nb'].map(t => ({ t, nome: N.nomeArquivoNota(t), previa: N.notaPreview(t.repeat(30)) })));
const linhas = ['', 'texto', '- item', '- [ ] fazer', '- [x] feito', '- [X] feito', '## título', '# outro', '  - recuado', '-', '- '];
gravar('notas-formatar', ['h', 'ul', 'ck'].flatMap(f => linhas.flatMap(l => [[l, l.length], ['antes\n' + l + '\ndepois', 6], ['antes\n' + l + '\ndepois', 6 + l.length]].map(([t, p]) => { ta.value = t; ta.selectionStart = p; ACOES.ntsfmt({ dataset: { fmt: f } }); return { f, t, p, r: ta.value, pos: ta.pos }; }))));

/* ---------- markdown ---------- */
const MD = ['', 'texto simples', '# Um\n## Dois ##\n###### Seis\n####### nada', 'a\nb  \nc\n\nd', '**n** *i* ***ni*** ~~r~~ __n__ _i_ `c` ``a ` b``', 'snake_case_nome e __init__ 2*3*4 e 5 * 6 * 7', '**negrito com *itálico* dentro** fim', '- a\n- b\n  - c\n    1. d\n    2. e\n- f', '3. três\n4. quatro', '- [ ] fazer\n- [x] **feito**\n  - [X] dentro\n1. [ ] não é caixa', '* a\n+ b\n- c', '- a\n1. b\n- c', '- item\n  continua\nfora', '- a\n\n- b\n\nfim', '\t- com tab\n\t\t- dois', '> citação\n> **forte**\n>> dentro\nfora', '> - [ ] caixa na citação\n> - b', '---\n***\n_ _ _\n--', '```js\nconst a = 1;\n**não**\n```\ndepois', '~~~\naberto\n# x', '````\n```\n````', '| a | b |\n|---|:-:|\n| 1 | **2** |\n| x \\| y | `a|b` | sobra |\nfim', 'a | b\n--|--:\n1 | 2', '| só uma |\n| texto |', '[site](https://a.com/x_(y)) e [mal](javascript:alert) e [tel](tel:1) [m](mailto:a@b.c)', '[**forte**](http://a.com "título") [`cod`](https://b.com)', 'veja https://a.com/b?c=1&d=2. (https://b.com/x) mailto:eu@x.com, fim', 'https://a.com/_x_/**y**', '![foto](https://a.com/i.png) ![x](data:abc)', '[sem fim](https://a.com', '[a [b] c](https://x.com)', '<b>html</b> & "aspas" \'simples\'', 'a * b\n*sozinho', '**\n****\n** a **', 'R$ 4.000 #não é título', '#não', '-não é lista', '- ', '1) um\n2) dois', 'texto\n- lista logo\n# título logo\nmais\n> cita', '[arq [[arquivo:arq_aaaaaaaaaaaaaaaaaaaa]]', 'a\\*b', '- a\n    - fundo\n  - meio\n- b', '1. a\n   - b\n   - c\n2. d', '~~a~~b~~c~~', '*a**b*', '**a*b**', 'x*a*', '`**a**` **`b`**'];
const PED = ['**', '*', '_', '__', '~~', '`', ' ', ' ', 'a', 'bc', 'ção', '1', '[x](https://q.w)', '\n', '\n- ', '\n  - ', '\n1. ', '\n> ', '\n# ', '\n\n', '- [ ] ', '|', '.', '\n```\n', '\n---\n', '(', ']'];
for (let i = 0; i < 1500; i++) MD.push(Array.from({ length: 2 + n(14) }, () => um(PED)).join(''));
gravar('markdown', MD.map(t => ({ t, r: renderMarkdown(t) })));
