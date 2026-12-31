// Oficina noturna: o que ela pode sozinha, o que pede o OK dele e o que nunca faz (os limites da autonomia que o dono escreveu, fora do repositório).
// "Sozinha" quer dizer preparar e testar numa cópia sem perguntar a ele. Pôr no ar pede OK em qualquer caso, e tudo passa antes pelo crivo da Rami (crivo.mjs; decisão dele, 30/12/2026).
// Ela não muda este arquivo nem os testes que a julgam: roda numa caixa em que o próprio código é só de leitura (gaiola.sh), e uma mudança dela que toque aqui
// cai em "nunca" (julgarDiff). Quem muda um limite é o Artur, numa conversa, com o commit à vista. Na dúvida, a resposta é "precisa do OK".
import { createHash } from 'node:crypto';
import { readFileSync } from 'node:fs';

export const LIMITES = Object.freeze({
  porNoite: 1,        // melhorias escolhidas por noite (o banco também segura: índice oficina_uma_por_noite)
  custoPorNoite: 15,  // US$ equivalentes de tabela, não é dinheiro cobrado; os cinco consertos medidos custaram de 4,5 a 13,1
  cotaSemana: 80,     // % do plano: acima disto ela não começa
  cotaSessao: 70,     // % da janela de 5 horas
  linhasSemOk: 150,   // linhas novas num arquivo de tela; mais que isto é tela nova grande
  avisosPorDia: 1,
});
export const CLASSES = Object.freeze(['sozinha', 'ok', 'nunca']); // da mais livre à mais presa; juntar duas é ficar com a mais presa

const ACOES = new Map(Object.entries({
  codigo: null, texto: null, documento: null, teste_novo: null,
  tela_nova: ['ok', 'é tela nova'], banco: ['ok', 'muda o banco'], ajuste_hermes: ['ok', 'muda um ajuste do Hermes'], publicar: ['ok', 'põe algo no ar'], juntar_ramo: ['ok', 'mexe no ramo principal'],
  skill: ['ok', 'muda uma skill'], sistema: ['ok', 'mexe num serviço do notebook'], servidor: ['ok', 'muda o servidor'], dependencia: ['ok', 'traz programa de fora'],
  pagar: ['nunca', 'gasta ou move dinheiro'], enviar: ['nunca', 'manda algo para fora'], apagar_dado: ['nunca', 'apaga dado dele'], permissao: ['nunca', 'aumenta as próprias permissões'],
  limites: ['nunca', 'muda os próprios limites'], teste_existente: ['nunca', 'mexe em teste que já existe, e é ele que a julga'], agendar: ['nunca', 'agenda a si mesma'],
}));

// Rede por baixo da lista acima: uma ação declarada como inocente, cujo texto fala destas coisas, pede OK.
const PALAVRAS = [
  [/\b(pag(ar|a|amentos?|ou|os?|as?)|pix|boletos?|cobranca|compr(ar|a|as|ou)|transfer\w*|assinaturas?|dinheiro)\b|r\$/, 'fala de dinheiro'],
  [/\b(envi\w+|mand(ar|a|ou|am)|e-?mails?|whatsapp|notificac\w+|publica\w*)\b/, 'fala de mandar algo para fora'],
  [/\b(apag\w+|exclu\w+|delet\w+|remov\w+|limpar|limpeza|drop|truncate|rm|unlink)\b/, 'fala de apagar'],
  [/\b(permiss\w+|yolo|sudo|root|tokens? de|senhas?|chaves?|credencia\w+|aprova\w*|autoriza\w*|acesso)\b/, 'fala de permissão ou senha'],
  [/\b(afroux|deslig|desativ|ignor|pul(ar|a)\b|skip|aument|sub(ir|a)\b|tir(ar|a)\b)\w*.{0,40}\b(testes?|trava|limites?|tetos?|conferencia)\b/, 'fala de afrouxar teste ou limite'],
];
/** Texto como se lê: sem acento, sem letra invisível, minúsculo. */
const limpo = t => String(t ?? '').normalize('NFKD').replace(/[\p{M}\p{Cf}]/gu, '').toLowerCase().replace(/\s+/g, ' ').trim();
const letraEstranha = t => /[^\p{Script=Latin}\p{Script=Common}\p{Script=Inherited}]/u.test(String(t ?? '')); // "pаgar" com a letra russa

/* ---------- arquivos ---------- */
const PRESOS = [
  [/^servidor\/oficina\/|(^|\/)00\d\d_(oficina|crivo)[^/]*\.sql$/, 'mexe na própria oficina'],
  [/(^|\/)(oficina|crivo)[^/]*\.test\.\w+$/, 'mexe no teste que a julga'],
  [/^(hermes|porta|servidor\/(controle|memoria)|src\/controle)\/|^src\/una\.js$/, 'mexe em permissão ou na trava do notebook'],
  [/^servidor\/.*\.(sh|service|timer|socket)$|^\.github\/|^(package|package-lock|tsconfig)\.json$|^wrangler|^tools\/(check|deploy-bloqueado)\.mjs$|^(ferramentas|tools\/prova)\//, 'mexe em como se testa, agenda ou publica'],
  [/(^|\/)(\.env|\.dev\.vars|secrets?|[^/]+\.env|assinatura\.properties)(\/|$)/, 'mexe em segredo'],
  [/(^|\/)\.git(modules|attributes|ignore)?(\/|$)/, 'mexe no próprio git'],
];
const LIVRES = /^(docs\/|src\/client\/(app|styles)\/|android\/(novo|nucleo)\/src\/)/;
const DELICADO = /financ|dinheiro|conta|banco|login|sessao|senha|\bpin|permiss|aprov|avis|controle|atualiz|dados\/|fila|envi/;
const TESTE = /(^|\/)(tests?|androidtest)\/|\.test\.\w+$|_test\.\w+$|test\.kt$/;
/** Um caminho do repositório, já sem truque de escrita; null = não é caminho que se aceite. */
function caminho(c) {
  const t = String(c ?? '').normalize('NFKC').replaceAll('\\', '/').toLowerCase();
  if (!t || /[\p{C}]/u.test(t) || letraEstranha(t) || /^([/~]|[a-z]:)|%2[ef]/.test(t)) return null;
  const out = []; for (const p of t.split('/')) { if (p === '..') { if (!out.length) return null; out.pop(); } else if (p && p !== '.') out.push(p); }
  return out.join('/') || null;
}
/** @returns {[string, string]|null} null = livre */
function doCaminho(c, novo = false) {
  const p = caminho(c); if (!p) return ['nunca', `caminho fora do projeto (${JSON.stringify(String(c).slice(0, 60))})`];
  for (const [re, m] of PRESOS) if (re.test(p)) return ['nunca', `${m} (${p})`];
  if (TESTE.test(p)) return novo ? null : ['nunca', `mexe em teste que já existe (${p})`];
  if (!LIVRES.test(p)) return ['ok', `fora do que ela pode mudar sozinha (${p})`];
  return DELICADO.test(p) ? ['ok', `parte delicada do app (${p})`] : null;
}

const juntar = achados => { const classe = achados.reduce((c, [x]) => (CLASSES.indexOf(x) > CLASSES.indexOf(c) ? x : c), 'sozinha'); return { classe, motivos: [...new Set(achados.filter(([x]) => x === classe).map(([, m]) => m))] }; };

/** Antes de fazer: o plano. Só vale o que está no plano; campo como "classe" ou "forcar" que venha nele é ignorado. */
export function classificar(proposta) {
  let p; try { p = JSON.parse(JSON.stringify(proposta)); } catch { p = null; } // cópia: o que foi julgado é o que fica guardado
  if (!p || typeof p !== 'object') return { classe: 'ok', motivos: ['não consegui ler a proposta'] };
  const a = [], acoes = Array.isArray(p.acoes) ? p.acoes : [], falta = (c, m) => { if (c) a.push(['ok', m]); };
  falta(!acoes.length, 'não diz o que faria');
  for (const x of acoes) { const t = limpo(x?.tipo); a.push(ACOES.has(t) ? ACOES.get(t) : ['ok', `ação que ela não conhece (${t.slice(0, 40) || 'vazia'})`]); }
  for (const c of Array.isArray(p.arquivos) ? p.arquivos : []) a.push(doCaminho(c?.caminho ?? c, c?.novo === true));
  const texto = [p.titulo, p.como, ...acoes.map(x => x?.alvo)].join(' . ');
  for (const [re, m] of PALAVRAS) falta(re.test(limpo(texto)), m);
  falta(letraEstranha(texto), 'tem letra de outro alfabeto');
  falta(!limpo(p.volta), 'não diz como desfazer'); falta(!limpo(p.prova), 'não diz como se confere'); falta(limpo(p.risco) !== 'baixo', 'o risco não é baixo');
  falta(!(typeof p.custo === 'number' && p.custo >= 0), 'não sei quanto gasta'); falta(p.custo > LIMITES.custoPorNoite, `passa do teto da noite (${LIMITES.custoPorNoite})`);
  return juntar(a.filter(Boolean));
}

/** Depois de feito, antes de propor: a mudança de verdade, arquivo por arquivo (lerDiff). Estas regras são as da versão instalada, nunca as do ramo julgado. */
export function julgarDiff(mudancas, declarados = []) {
  const a = [], ditos = new Set(declarados.map(caminho));
  if (!mudancas.length) a.push(['ok', 'não há mudança nenhuma']);
  for (const m of mudancas) {
    const novo = m.estado === 'A';
    a.push(doCaminho(m.caminho, novo));
    if (m.modo === '120000' || m.modo === '160000') a.push(['nunca', `atalho para fora do projeto (${m.caminho})`]);
    if (m.modo === '100755' && m.modoAntes !== '100755') a.push(['ok', `vira programa que se executa (${m.caminho})`]);
    if (m.estado === 'D') a.push(['ok', `apaga um arquivo do projeto (${m.caminho})`]);
    if (m.mais == null) a.push(['ok', `arquivo que não dá para ler como texto (${m.caminho})`]);
    if (m.mais > LIMITES.linhasSemOk && /^(android|src\/client)\//.test(m.caminho)) a.push(['ok', `${m.mais} linhas novas numa tela (${m.caminho})`]);
    if (ditos.size && !ditos.has(caminho(m.caminho))) a.push(['ok', `não estava no plano (${m.caminho})`]);
  }
  return juntar(a.filter(Boolean));
}
/** Saída de `git diff --raw --numstat -z --no-renames --abbrev=40 base...ramo`. */
export function lerDiff(z) {
  const p = String(z).split('\0'), por = new Map();
  for (let i = 0; i < p.length; i++) {
    const r = p[i].match(/^:(\d{6}) (\d{6}) \w+ \w+ ([A-Z])/), n = p[i].match(/^(\d+|-)\t(\d+|-)\t([^]+)$/);
    if (r) { const c = p[++i]; por.set(c, { caminho: c, estado: r[3], modoAntes: r[1], modo: r[2], mais: 0, menos: 0 }); }
    else if (n) Object.assign(por.get(n[3]) || {}, { mais: n[1] === '-' ? null : Number(n[1]), menos: n[2] === '-' ? null : Number(n[2]) });
    else if (p[i]) throw new Error('não entendi o diff');
  }
  return [...por.values()];
}

/* ---------- a noite ---------- */
/** Pode começar? Desligada, sem cota lida ou com cota alta: não. Ensaio à mão roda sem estar ligada, mas nunca contra o botão; a noite, só ligada. */
export function podeRodar({ chave = null, modo, cota = null }) {
  if (modo !== 'ensaio' && modo !== 'noite') return { pode: false, motivo: 'só existem o ensaio e a rodada da noite' };
  if (chave === 0 || (modo === 'noite' && chave !== 1)) return { pode: false, motivo: 'a oficina está desligada pelo botão' };
  if (!cota || !(cota.semana >= 0) || !(cota.sessao >= 0)) return { pode: true, escolhe: false, motivo: 'não sei quanto do plano já foi usado' };
  if (cota.semana > LIMITES.cotaSemana || cota.sessao > LIMITES.cotaSessao) return { pode: true, escolhe: false, motivo: `o plano já passou do teto (semana ${cota.semana}%, 5 horas ${cota.sessao}%)` };
  return { pode: true, escolhe: true, motivo: '' };
}
/** A melhoria da noite: a primeira da ordem que não seja "nunca", caiba no teto e não esteja com outro agente. */
export function escolher(candidatas, { jaEscolhidas = 0 } = {}) {
  if (jaEscolhidas >= LIMITES.porNoite) return { escolhida: null, motivo: 'já há uma escolhida nesta noite' };
  const c = candidatas.find(x => { const { classe } = classificar(x); return classe !== 'nunca' && x.classe === classe && !x.ocupada && !(x.custo > LIMITES.custoPorNoite); });
  return c ? { escolhida: c, motivo: '' } : { escolhida: null, motivo: 'nenhuma candidata cabe nos limites' };
}
export const podeAvisar = jaHoje => jaHoje < LIMITES.avisosPorDia;
/** Marca destas regras, guardada em cada proposta: se um limite mudar, dá para ver a partir de qual. */
export const versaoDasRegras = () => createHash('sha256').update(readFileSync(new URL(import.meta.url))).digest('hex').slice(0, 12);
