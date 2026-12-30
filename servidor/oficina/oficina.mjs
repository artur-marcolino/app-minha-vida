// Oficina noturna, o motor. Lê os sinais que já existem, monta a lista de melhorias, escolhe no máximo uma e escreve um relatório.
// Não prepara, não aplica, não publica e não chama IA: não há código para isso aqui, e a caixa (gaiola.sh) não tem rede nem disco para escrever fora da pasta de saída.
// O arquivo da noite é lido pelo servidor (crivo.mjs), que leva a escolhida à Rami; sem o crivo dela, a ideia para ali.
//   servidor/oficina/oficina.sh noite                         a rodada do relógio (minha-vida-oficina.timer): uma por noite, só com a oficina ligada no app
//   servidor/oficina/oficina.sh ensaio                        à mão, sem levar a ninguém: lê e escreve ensaio-<data>.md e .json
//   servidor/oficina/oficina.sh responder <id> aprovada|recusada|depois "frase dele"
//   servidor/oficina/oficina.sh desligar | ligar | placar
//   servidor/oficina/oficina.sh conferir <base> <ramo>        julga uma mudança pronta pelas regras DESTA versão
import { execFileSync, spawnSync } from 'node:child_process';
import { accessSync, constants, readFileSync, readdirSync, renameSync, writeFileSync } from 'node:fs';
import { networkInterfaces } from 'node:os';
import { join } from 'node:path';
import { fileURLToPath } from 'node:url';
import { LIMITES, escolher, julgarDiff, lerDiff, podeRodar, versaoDasRegras } from './regras.mjs';
import { cota, curto, custos, dia, juntar, ocupados } from './sinais.mjs';
import { DIRECOES, candidatas, porQueEsta } from './candidatas.mjs';
import { abrir, chaveDe, doApp, escolhidasNaNoite, guardar, historia, placar, responder, virarChave } from './registro.mjs';

/** Dentro da caixa? Pergunta ao sistema, não a uma variável: tem de faltar rede e tem de falhar a escrita no próprio código. */
export function naCaixa() {
  if (Object.values(networkInterfaces()).flat().some(i => i && !i.internal)) return false;
  for (const f of ['regras.mjs', 'oficina.mjs']) { try { accessSync(fileURLToPath(new URL(f, import.meta.url)), constants.W_OK); return false; } catch (e) { if (e.code !== 'EROFS') return false; } }
  return true;
}

const horaDe = t => new Intl.DateTimeFormat('pt-BR', { timeZone: 'America/Sao_Paulo', hour: '2-digit', minute: '2-digit' }).format(t);
const RISCO = { baixo: 'baixo', medio: 'médio', alto: 'alto' };
const NOME = { sozinha: 'pode sozinha', ok: 'precisa do OK', nunca: 'nunca sozinha' };
const pc = x => `${Math.round(x * 100)}%`, us = x => (x == null ? 'não sei' : `US$ ${x.toFixed(1).replace('.', ',')}`), num = x => String(Math.round(x * 10) / 10).replace('.', ',');
export function relatorio({ modo = 'ensaio', noite, em, lista, caladas, escolhida, motivo, fontes, sinais, cotaAgora, regras, noAr, direcao = null }) {
  const medindo = sinais.filter(s => s.medindo), hora = horaDe(em);
  const ganho = g => `${g.medida}, de ${num(g.antes)} para ${num(g.esperado)}${g.unidade ? ' ' + g.unidade : ''}${g.porSemana > 0 && g.unidade !== 'US$' ? `, ou US$ ${Math.round(g.porSemana)} de tabela por semana` : g.porSemana > 0 ? ` (economia de US$ ${Math.round(g.porSemana)}${g.ate > 0 ? `; de ${Math.round(g.de)} a ${Math.round(g.ate)}` : ''})` : ''}${g.base ? `; ${g.base}` : ''}`, linha = c => `- **${c.titulo}** (chance ${pc(c.chance)}). ${c.origem.texto[0].toUpperCase() + c.origem.texto.slice(1)}. *Motivo: ${c.motivos.join('; ') || 'dentro dos limites'}.*${c.ocupada ? ` Parece já estar com o agente "${c.ocupada}": fora da escolha.` : ''}`;
  const grupo = (c, titulo, max) => { const l = lista.filter(x => x.classe === c && x !== escolhida); return l.length ? `## ${titulo} (${l.length})\n${l.slice(0, max).map(linha).join('\n')}${l.length > max ? `\n- E mais ${l.length - max}, no arquivo .json: ${l.slice(max).map(x => x.titulo).join('; ')}.` : ''}\n\n` : ''; };
  return `# ${modo === 'noite' ? 'Oficina noturna' : 'Ensaio da oficina'}, ${curto(noite)} às ${hora}

${modo === 'noite' ? 'Nada foi feito ainda: a escolhida vai para o crivo da Rami, e nenhuma IA foi chamada para escolher.' : 'Só ensaio: nada foi aplicado, publicado nem agendado, e nenhuma IA foi chamada.'} ${lista.length} ideias. Falha grave vem primeiro em qualquer direção; ${direcao ? `depois vale a direção em vigor, **${direcao}**: ${DIRECOES[direcao]}. Dentro disso,` : 'depois'} o peso: gravidade, se chega a você e quantas vezes aconteceu.

## A da noite
${escolhida ? `**${escolhida.titulo}**

- **Por que esta:** ${porQueEsta(escolhida, direcao)}.
- **Por quê:** ${escolhida.origem.texto}.
- **O que faria:** ${escolhida.como}
- **Ganho esperado:** ${ganho(escolhida.ganho)}.
- **Risco:** ${RISCO[escolhida.risco]}. **Como desfazer:** ${escolhida.volta}.
${escolhida.qualidade ? `- **Qualidade:** ${escolhida.qualidade.pode ? `PODE BAIXAR (${escolhida.qualidade.como}). Pede teste: ${escolhida.qualidade.teste}` : `não deve mudar (${escolhida.qualidade.como})`}.
` : ''}- **Como se confere:** ${escolhida.prova}.
- **Gasto previsto:** ${us(escolhida.custo)} de tabela, não cobrado (${escolhida.custoDe}).
- **Classe:** ${NOME[escolhida.classe]}${escolhida.motivos.length ? ` (${escolhida.motivos.join('; ')})` : ''}.
- **Chance de você aprovar:** ${pc(escolhida.chance)}. É chute inicial; só vale depois de umas 20 respostas suas.` : `Nenhuma: ${motivo}.`}

${grupo('ok', escolhida ? 'As outras que precisam do seu OK' : 'Precisam do seu OK', 8)}${grupo('sozinha', 'Pode preparar sozinha', 5)}${grupo('nunca', 'Nunca sozinha', 5)}"Sozinha" é preparar e testar numa cópia, depois do crivo da Rami. Pôr no ar pede OK em qualquer caso.
${caladas.length ? `\nNão perguntei de novo:\n${caladas.map(c => `- ${c.chave}: ${c.porque}`).join('\n')}\n` : ''}${medindo.length ? `\n## Medindo o que já foi ao ar\n${medindo.map(s => `- ${s.fonte}: ${s.texto}.`).join('\n')}\n` : ''}
## O que eu li
| Fonte | Resultado |
|---|---|
${fontes.map(f => `| ${f.nome} | ${f.ok ? (f.sinais ? `${f.sinais} ${f.sinais === 1 ? 'sinal' : 'sinais'}` : 'nada a apontar') : `NÃO LI: ${f.erro}`} |`).join('\n')}

## Limites que valeram
- Uma por noite, até US$ ${LIMITES.custoPorNoite} de tabela.
- Não escolhe nada com a semana do plano acima de ${LIMITES.cotaSemana}% ou as 5 horas acima de ${LIMITES.cotaSessao}%. Agora: ${cotaAgora ? `${num(cotaAgora.semana)}% e ${num(cotaAgora.sessao)}%` : 'não medido'}.
- Versão no ar: ${noAr || 'não sei'}. Marca das regras: ${regras}.
`;
}

/** O que as duas rodadas têm em comum: ler, montar a lista, escolher e escrever. `sabe` é o que já se sabe do banco: o botão, as respostas e quantas foram escolhidas nesta noite. */
function rodar({ ctx, saida, agora, modo, sabe, gravar = () => {} }) {
  const noite = dia(agora), cotaAgora = cota(ctx), pode = podeRodar({ chave: sabe.chave, modo, cota: cotaAgora });
  if (!pode.pode) throw new Error(pode.motivo);
  const { fontes, sinais } = juntar(ctx); let medianas = {}; try { medianas = custos(ctx); } catch { /* sem painel: o custo fica "não sei", e isso pede OK */ }
  const { lista, caladas } = candidatas(sinais, { direcao: sabe.direcao, custos: medianas, historia: sabe.historia, ocupados: ocupados(ctx), agora });
  const { escolhida, motivo } = pode.escolhe ? escolher(lista, { jaEscolhidas: sabe.escolhidas }) : { escolhida: null, motivo: pode.motivo };
  const regras = versaoDasRegras(), rodada = { id: `${noite}-${modo}-${agora}`, noite, modo, em: agora, regras, direcao: sabe.direcao, fontes, motivo };
  gravar(rodada, lista.map(c => ({ ...c, escolhida: c === escolhida })));
  const base = join(saida, `${modo}-${noite}-${horaDe(agora).replace(':', '')}`), texto = relatorio({ modo, noite, em: agora, lista, caladas, escolhida, motivo, fontes, sinais, cotaAgora, regras, noAr: ctx.noAr, direcao: sabe.direcao });
  writeFileSync(base + '.md', texto); writeFileSync(base + '.parcial', JSON.stringify({ rodada, cota: cotaAgora, escolhida: escolhida?.chave || null, lista: lista.map((c, i) => ({ id: `${rodada.id}-${i + 1}`, ...c })), caladas }, null, 1)); renameSync(base + '.parcial', base + '.json'); // o servidor olha a pasta: só aparece inteiro
  return { arquivo: base + '.md', lista, escolhida, motivo, fontes, rodada };
}
/** No ensaio a direção é a do app, só lida; sem o banco dele, nenhuma. */
const direcaoDoApp = app => { try { return doApp(app, '').direcao; } catch { return null; } };
export const ensaio = ({ ctx, db, saida, agora = Date.now() }) => rodar({ ctx, saida, agora, modo: 'ensaio', sabe: { chave: chaveDe(db), direcao: direcaoDoApp(ctx.app), historia: historia(db), escolhidas: escolhidasNaNoite(db, dia(agora), 'ensaio') }, gravar: (r, l) => guardar(db, r, l) });
/** A rodada do relógio. Não grava no banco do app (a caixa não deixa): o que sai é o arquivo. Devolve um texto quando não há o que fazer: desligada, ou já rodou. */
export function noite({ ctx, saida, agora = Date.now() }) {
  const n = dia(agora), sabe = doApp(ctx.app, n);
  if (sabe.chave !== 1) return 'a oficina está desligada no app: não procurei nada';
  if (sabe.rodadas || readdirSync(saida).some(f => f.startsWith(`noite-${n}-`) && f.endsWith('.json'))) return 'já houve uma rodada nesta noite';
  return rodar({ ctx, saida, agora, modo: 'noite', sabe });
}

/** De onde lê. Tudo só leitura; o endereço vem da caixa. */
export function fontesReais(env = process.env) {
  const casa = env.HOME, agora = Date.now();
  const registro = (filtros, linhas) => execFileSync('journalctl', ['--user', '-o', 'json', '--no-pager', '--since', '-7d', ...(linhas ? ['-n', String(linhas)] : []), ...filtros], { encoding: 'utf8', maxBuffer: 1 << 28, stdio: ['ignore', 'pipe', 'ignore'] }).split('\n').filter(Boolean).map(l => JSON.parse(l));
  const git = a => { const r = spawnSync('git', ['--git-dir', env.MV_GIT || casa + '/Documentos/app-minha-vida/.git', ...a], { encoding: 'utf8', maxBuffer: 1 << 27 }); return { ok: r.status === 0, saida: r.stdout || '' }; };
  const painel = casa + '/servidor/qualidade/dados/qualidade.sqlite';
  return { agora, painel, registro, git, noAr: env.MV_NO_AR || '', app: casa + '/servidor/minha-vida/dados/banco.sqlite', estudo: casa + '/Documentos/plantao/economia-80/para-o-painel.json', caderno: casa + '/.hermes/hub/caderno/licoes.json', backup: casa + '/servidor/backup.log', vigia: casa + '/servidor/vigia.log', consertos: consertosNoAr(git, env.MV_NO_AR) };
}
/** Consertos cujo efeito se mede com a mesma conta, antes e depois da hora em que subiram. Se a versão no ar deixar de ter o commit (volta), a conta deixa de separar. */
export const CONSERTOS = Object.freeze({ contexto: { commit: '1459adb5c0', em: '2026-12-30T00:34:48' } });
export const consertosNoAr = (git, noAr) => Object.fromEntries(Object.entries(CONSERTOS).filter(([, c]) => noAr && git(['merge-base', '--is-ancestor', c.commit, noAr]).ok).map(([n, c]) => [n, c.em]));

async function principal([acao, ...a]) {
  if (!naCaixa()) throw new Error('fora da caixa eu não rodo: use servidor/oficina/oficina.sh');
  const cabem = { noite: 0, ensaio: 0, ligar: 0, desligar: 0, placar: 0, responder: 3, conferir: 2 }; if (Object.hasOwn(cabem, acao ?? '') && a.length !== cabem[acao]) throw new Error(`"${acao}" não foi feito: ${a.length < cabem[acao] ? 'falta' : 'sobra'} palavra. Veja servidor/oficina/oficina.sh --help`);
  const saida = process.env.MV_SAIDA, ctx = fontesReais();
  if (acao === 'conferir') { const r = spawnSync('git', ['--git-dir', process.env.MV_GIT || process.env.HOME + '/Documentos/app-minha-vida/.git', 'diff', '--raw', '--numstat', '-z', '--no-renames', '--abbrev=40', `${a[0]}...${a[1]}`], { encoding: 'utf8', maxBuffer: 1 << 28 }); if (r.status) throw new Error(r.stderr.trim()); const j = julgarDiff(lerDiff(r.stdout)); console.log(`${NOME[j.classe]}${j.motivos.slice(0, 12).map(m => '\n- ' + m).join('')}${j.motivos.length > 12 ? `\n- e mais ${j.motivos.length - 12}` : ''}`); return j.classe === 'nunca' ? 3 : 0; }
  if (acao === 'noite') {
    const r = noite({ ctx, saida }); if (typeof r === 'string') { console.log(r); return 0; }
    console.log(`${r.lista.length} candidatas. ${r.escolhida ? 'Vai para o crivo da Rami: ' + r.escolhida.titulo : 'Nenhuma escolhida: ' + r.motivo}\n${r.arquivo}`); for (const f of r.fontes.filter(x => !x.ok)) console.log(`não li ${f.nome}: ${f.erro}`); return 0;
  }
  const db = abrir(join(saida, 'ensaio.sqlite'));
  try {
    if (acao === 'ensaio') { const r = ensaio({ ctx, db, saida }); console.log(`${r.lista.length} candidatas. ${r.escolhida ? 'A da noite: ' + r.escolhida.titulo : 'Nenhuma escolhida: ' + r.motivo}\n${r.arquivo}`); return r.fontes.some(f => !f.ok) ? 2 : 0; }
    if (acao === 'responder') { responder(db, a[0], a[1], a[2]); console.log('anotado'); return 0; }
    if (acao === 'desligar' || acao === 'ligar') { virarChave(db, acao === 'ligar', 'terminal'); console.log(acao === 'ligar' ? 'ensaio ligado (a noite tem o botão dela, no app)' : 'ensaio desligado'); return 0; }
    if (acao === 'placar') { console.log(JSON.stringify(placar(db), null, 1)); return 0; }
  } finally { db.close(); }
  throw new Error('uso: oficina.sh noite | ensaio | responder <id> <resposta> <frase> | ligar | desligar | placar | conferir <base> <ramo>');
}
if (process.argv[1] && fileURLToPath(import.meta.url) === process.argv[1]) principal(process.argv.slice(2)).then(c => { process.exitCode = c; }, e => { console.error('oficina: ' + e.message); process.exitCode = 1; });
export const TEXTO_DO_CODIGO = () => ['oficina', 'sinais', 'candidatas', 'registro', 'regras'].map(f => readFileSync(new URL(`./${f}.mjs`, import.meta.url), 'utf8')).join('\n');
