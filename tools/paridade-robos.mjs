// Gera android/nucleo/src/test/resources/paridade/robos.json a partir do elenco aprovado (tools/robos/elenco.js): o que o original desenha em cada
// combinação de cabeça, pés, estado e ação. O teste RoboTest.kt compara, letra por letra, com o que o app desenha. Rode: node tools/paridade-robos.mjs
import { createHash } from 'node:crypto';
import { readFileSync, writeFileSync } from 'node:fs';

const m = {}; new Function('module', readFileSync(new URL('./robos/elenco.js', import.meta.url), 'utf8'))(m); const R = m.exports;
// o miolo do SVG, sem a casca; "v.8" e "v0.8" são o mesmo número
const miolo = s => s.replace(/^<svg[^>]*>/, '').replace(/<\/svg>$/, '').replaceAll('v.8', 'v0.8');
const soma = s => createHash('sha256').update(s).digest('hex').slice(0, 20);
const PES = ['opus', 'sonnet', 'haiku', 'outro'], ACOES = Object.keys(R.ACAO), EST = Object.keys(R.EST), MINI = ['trabalhando', 'pronto', 'falhou', 'fila', 'parado', 'recebe'];
const casos = {}, inteiro = {};
const poe = (k, svg) => { casos[k] = soma(miolo(svg)); };
R.OFICIOS.forEach((of, i) => {
  const cor = R.ORDEM[i % 8];
  for (const pe of PES) {
    for (const est of EST) for (const ac of est === 'trabalhando' ? ACOES : ['']) for (const qd of [undefined, 0, 1]) poe(['a', of, cor, pe, est, ac, qd ?? '-'].join('|'), R.agente({ oficio: of, cor, modelo: pe, est, acao: ac, quadro: qd }));
    for (const est of MINI) for (const qd of [undefined, 0]) poe(['m', of, cor, pe, est, '', qd ?? '-'].join('|'), R.mini({ oficio: of, cor, modelo: pe, est, quadro: qd }));
    poe(['o', of, cor, pe, '', '', 0].join('|'), R.ovo({ oficio: of, cor, modelo: pe }));
  }
  poe(['s', of, '', '', '', '', 0].join('|'), R.silhueta(of, 70, 'F'));
});
// alguns por extenso, para o erro dizer onde está
for (const [of, est, ac] of [['luneta', 'trabalhando', 'pesquisando'], ['datilo', 'trabalhando', 'escrevendo'], ['chaleira', 'falhou', ''], ['carteiro', 'pede', '']]) inteiro[['a', of, R.ORDEM[R.OFICIOS.indexOf(of)], 'opus', est, ac, '-'].join('|')] = miolo(R.agente({ oficio: of, cor: R.ORDEM[R.OFICIOS.indexOf(of)], modelo: 'opus', est, acao: ac }));
const titulos = ['Consertar o lembrete', 'Pesquisar hotel', 'Planilha de gastos', 'Escrever o texto', 'Testar o app', 'Capa do álbum', 'Mandar e-mail', 'Oi', 'Conta de luz', 'Radar de vagas', 'Código do site', 'Orçamento da viagem', 'Ler o artigo', 'Vídeo da viagem', 'Progresso: aula 3', 'Ícone novo', 'Medição da rede', 'Arrumar isso', 'Àcaro', 'achar internet mais barata', ''];
const oficios = titulos.flatMap(t => ['', 'fazer uma pesquisa', 'nada'].map(o => [t, o, R.oficioDe(t, o)]));
const cores = Array.from({ length: 24 }, (_, i) => { const id = 'api_178' + i * 7919; return [id, R.nasce({ id }, R.ORDEM.map(cor => ({ cor }))).cor]; });
writeFileSync(new URL('../android/nucleo/src/test/resources/paridade/robos.json', import.meta.url), JSON.stringify({ casos, inteiro, oficios, cores, hex: R.CORES, tinta: R.TINTA }) + '\n');
console.log(Object.keys(casos).length, 'desenhos,', new Set(Object.values(casos)).size, 'diferentes');
