// Leva as medidas da bancada (quando-vale.mjs e quando-vale-lento.mjs) para src/controle/vale.js e para a tabela de docs/nativo/DADOS-CONTROLE.md. Leia o diff antes de aceitar.
//   node ferramentas/controle/gerar-vale.mjs
import { readFileSync, writeFileSync } from 'node:fs';
import { join } from 'node:path';
import { fileURLToPath } from 'node:url';
import { PASTA } from './bancada.mjs';

const t = JSON.parse(readFileSync(join(PASTA, 'quando-vale.json'), 'utf8')), aspas = s => "'" + s.replaceAll("'", "\\'") + "'";
const l = Object.entries(t).filter(([, o]) => o.vale !== '?').sort(([a], [b]) => (a < b ? -1 : 1)).map(([k, o]) => `  ${aspas(k)}: [${[o.vale, o.em, ...(o.como ? [o.como] : [])].map(aspas).join(', ')}],`);
writeFileSync(fileURLToPath(new URL('../../src/controle/vale.js', import.meta.url)), `// Controle · quando cada chave passa a valer, medido num Hermes de verdade na bancada (ferramentas/controle/quando-vale.mjs). [quando, dia da medida, detalhe]
// H no meio da resposta que já corria · M na mensagem seguinte · C só em conversa nova · R só depois de reiniciar. O que não está aqui aparece na tela como "sem confirmação".
export const MEDIDO = {
${l.join('\n')}
};
export const valeDaChave = k => MEDIDO[k]?.[0] || '?';
`);
const { AJUSTES, VALE } = await import('../../src/controle/catalogo.js'), doc = fileURLToPath(new URL('../../docs/nativo/DADOS-CONTROLE.md', import.meta.url)), por = {};
const nome = k => (k.startsWith('fer.') ? 'Ferramenta: ' + AJUSTES.get(k).nome : [...AJUSTES.values()].find(x => x.id === k || x.chaves.includes(k))?.nome || k);
for (const [k, o] of Object.entries(t)) if (o.vale !== '?') (por[o.vale] ??= []).push(`| ${nome(k)} | \`${k}\` | ${VALE[o.vale]}${o.como ? ` (${o.como.replace(/ \(aqui.*?\)/, '')})` : ''} |`);
const tabela = ['| Ajuste | Chave | Vale |', '|---|---|---|', ...['H', 'M', 'C', 'R'].flatMap(v => (por[v] || []).sort())].join('\n'), d = readFileSync(doc, 'utf8');
if (!/<!-- tabela -->[\s\S]*<!-- fim da tabela -->/.test(d)) throw new Error('falta a marca da tabela em DADOS-CONTROLE.md');
writeFileSync(doc, d.replace(/<!-- tabela -->[\s\S]*<!-- fim da tabela -->/, () => `<!-- tabela -->\n${tabela}\n<!-- fim da tabela -->`));
console.log(l.length + ' chaves medidas');
