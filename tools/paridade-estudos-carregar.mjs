// Carrega os módulos de Estudos do app web dentro do Node, sem navegador, para gerar casos de paridade.
// O que mexe com tela, rede ou navegação vira função vazia; a conta (FSRS, fila, sessão, importação) é a original, sem cópia.
import { registerHooks } from 'node:module';
import { readFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';

const VAZIOS = ['api.js', 'armazenamento.js', 'dialogos.js', 'ajudantes.js', 'zzz.js', 'acoes.js', 'estudos-baralho.js'];
const EXTRAS = { 'estudos-sessao.js': 'tyJudge', 'estudos-importar.js': 'sParse', 'estudos-estatisticas.js': 'sAgg, sBk', 'estudos-historico.js': 'hSegs', 'estudos-baralho.js': '' };
const fonte = u => readFileSync(fileURLToPath(u), 'utf8');
registerHooks({
  load(u, c, n) {
    const semQuery = u.split('?')[0];
    if (u.includes('/src/client/') && semQuery.endsWith('.json')) return { format: 'module', source: 'export default ' + readFileSync(fileURLToPath(semQuery), 'utf8'), shortCircuit: true };
    if (u.startsWith('file:') && !/\.(js|mjs|cjs|ts|json)$/.test(semQuery)) return { format: 'module', source: 'export default ' + JSON.stringify(semQuery.endsWith('.txt') ? readFileSync(fileURLToPath(semQuery), 'utf8') : ''), shortCircuit: true };
    const m = /\/client\/(?:app\/)?([\w-]+\.js)$/.exec(u); if (!m) return n(u, c);
    if (VAZIOS.includes(m[1]) || /^(hig|hermes|k98|estela|movimento|google)/.test(m[1])) {
      const nomes = new Set([...fonte(u).matchAll(/^export (?:async )?(?:function\*?|const|let|var) ([\w$]+)(.*)$/gm)].flatMap(x => [x[1], ...(/^(?:const|let|var)/.test(x[0].slice(7)) ? [...x[2].matchAll(/,\s*([\w$]+)\s*=/g)].map(y => y[1]) : [])]));
      return { format: 'module', source: [...nomes].map(k => `export let ${k} = ${k === 'ACOES' ? '{}' : '() => {}'};`).join('\n'), shortCircuit: true };
    }
    if (EXTRAS[m[1]]) return { format: 'module', source: fonte(u) + `\nexport { ${EXTRAS[m[1]]} };`, shortCircuit: true };
    return n(u, c);
  },
});
globalThis.localStorage ??= { getItem: () => null, setItem() {}, removeItem() {} };
globalThis.matchMedia ??= () => ({ matches: false, addEventListener() {} });
const el = () => new Proxy(function () {}, { get: (t, k) => k === Symbol.toPrimitive ? () => '' : k === 'length' ? 0 : k in t ? t[k] : el(), apply: () => el(), set: () => true });
globalThis.document ??= { querySelector: () => null, querySelectorAll: () => [], createElement: () => ({ appendChild() {}, setAttribute() {}, classList: { add() {}, remove() {} } }), body: { appendChild() {} }, documentElement: { classList: { add() {}, remove() {}, contains: () => false }, style: {} }, addEventListener() {} };
globalThis.addEventListener ??= () => {};

const app = f => import(new URL('../src/client/app/' + f, import.meta.url));
export const identidade = await app('identidade.js');
export const fsrs = await app('estudos-fsrs.js');
export const historico = await app('estudos-historico.js');
export const fila = await app('estudos-fila.js');
export const sessao = await app('estudos-sessao.js');
export const estat = await app('estudos-estatisticas.js');
export const importar = await app('estudos-importar.js');
export const opt = await import('../src/shared/fsrs-opt.ts');
