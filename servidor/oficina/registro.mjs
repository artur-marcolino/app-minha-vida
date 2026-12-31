// O caderno da oficina: propostas, previsões, respostas e resultados (tabelas da migração 0032).
// Em ensaio é um arquivo à parte, aberto por `abrir`, que recusa o banco do app. A rodada da noite só LÊ o banco do app (doApp); quem grava lá é o servidor (crivo.mjs).
import { DatabaseSync } from 'node:sqlite';
import { existsSync, readFileSync, realpathSync } from 'node:fs';
import { basename, dirname, join } from 'node:path';

const MIGRACAO = new URL('../../migrations/0032_oficina.sql', import.meta.url);
const real = p => (existsSync(p) ? realpathSync(p) : join(realpathSync(dirname(p)), basename(p)));

export function abrir(arquivo) {
  if (arquivo !== ':memory:' && /\/servidor\/minha-vida\//.test(real(arquivo))) throw new Error('o banco do app não: a oficina só guarda no arquivo de ensaio dela');
  const db = new DatabaseSync(arquivo);
  db.exec('PRAGMA foreign_keys = ON');
  if (db.prepare("SELECT 1 FROM sqlite_master WHERE name = 'hermes_conv'").get()) { db.close(); throw new Error('este arquivo é um banco do app: a oficina não escreve nele'); }
  db.exec(readFileSync(MIGRACAO, 'utf8'));
  return db;
}

export const chaveDe = db => db.prepare('SELECT ligada FROM oficina_chave ORDER BY n DESC LIMIT 1').get()?.ligada ?? null;
export const virarChave = (db, ligada, quem, agora = Date.now()) => db.prepare('INSERT INTO oficina_chave (em, ligada, quem) VALUES (?, ?, ?)').run(agora, ligada ? 1 : 0, quem);
export const escolhidasNaNoite = (db, noite, modo) => db.prepare('SELECT COUNT(*) AS n FROM oficina_propostas WHERE noite = ? AND modo = ? AND escolhida = 1').get(noite, modo).n;

const tem = (db, tabela) => !!db.prepare('SELECT 1 FROM sqlite_master WHERE name = ?').get(tabela), temCrivo = db => tem(db, 'oficina_crivos'); // o arquivo de ensaio não tem
/** A direção em vigor: { direcao, em, quem, porque }, ou null. Só muda a ordem das ideias (emOrdem, em candidatas.mjs). */
export const direcaoDe = db => (tem(db, 'oficina_direcao') && db.prepare('SELECT direcao, em, quem, porque FROM oficina_direcao ORDER BY n DESC LIMIT 1').get()) || null;
/** O que ele já respondeu, para não repetir a pergunta e para a chance aprender. */
export function historia(db) {
  const por = {}, tipos = {};
  for (const r of db.prepare("SELECT chave, tipo, resposta, respondida FROM oficina_propostas WHERE resposta IS NOT NULL ORDER BY respondida").all()) {
    por[r.chave] = { resposta: r.resposta, em: r.respondida };
    if (r.resposta !== 'depois') { const t = tipos[r.tipo] ||= { sim: 0, n: 0 }; t.n++; t.sim += r.resposta === 'aprovada'; }
  }
  // Sem preparo em um dia o sim vence: VALIDADE, em crivo.mjs.
  // Com o crivo (0033): a ideia que está andando não é proposta de novo, e a que a Rami recusou espera como a que ele recusou. A que ele aprovou e não foi adiante pode voltar.
  if (temCrivo(db)) for (const r of db.prepare(`SELECT p.chave, p.criada, p.tipo, p.resposta, p.respondida, (SELECT decisao FROM oficina_crivos c WHERE c.proposta = p.id ORDER BY pedido DESC, rowid DESC LIMIT 1) AS ultimo,
      (SELECT encerrado FROM oficina_preparos x WHERE x.proposta = p.id ORDER BY aberto DESC LIMIT 1) AS encerrado, NOT EXISTS (SELECT 1 FROM oficina_preparos x WHERE x.proposta = p.id) AS semPreparo,
      (SELECT CASE diz WHEN 'nao' THEN em END FROM oficina_palavras w WHERE w.proposta = p.id ORDER BY n DESC LIMIT 1) AS voltou
      FROM oficina_propostas p WHERE p.escolhida = 1 AND p.modo = 'noite' AND p.aplicada IS NULL ORDER BY p.criada`).all()) {
    if (r.voltou) { if (!(por[r.chave]?.em > r.voltou)) por[r.chave] = { resposta: 'recusada', em: r.voltou }; const t = tipos[r.tipo] ||= { sim: 0, n: 0 }; if (r.resposta === 'aprovada') t.sim--; else t.n++; continue; } // a última palavra dele foi não
    if (r.resposta === 'depois') continue;
    const parou = r.encerrado || (r.resposta && r.semPreparo && r.respondida);
    if (parou && !(por[r.chave]?.em > parou)) { por[r.chave] = { resposta: 'não foi adiante', em: parou }; continue; }
    if (r.resposta || por[r.chave]?.em > r.criada) continue;
    por[r.chave] = { resposta: r.ultimo === 'recusa' ? 'recusada pela Rami' : r.ultimo === 'nada' ? 'sem o crivo da Rami' : 'em aberto', em: r.criada };
  }
  return { por, tipos };
}
/** O que a noite precisa saber do banco do app, só lendo: o botão, o que já foi respondido e se já houve rodada. */
export function doApp(arquivo, noite) {
  const db = new DatabaseSync(arquivo, { readOnly: true });
  try { return { chave: chaveDe(db), direcao: direcaoDe(db)?.direcao || null, historia: historia(db), escolhidas: escolhidasNaNoite(db, noite, 'noite'), rodadas: db.prepare("SELECT COUNT(*) AS n FROM oficina_rodadas WHERE noite = ? AND modo = 'noite'").get(noite).n }; } finally { db.close(); }
}

/** Guarda a rodada inteira ou nada. */
export function guardar(db, rodada, propostas) {
  db.exec('BEGIN IMMEDIATE');
  try {
    db.prepare('INSERT INTO oficina_rodadas (id, noite, modo, em, regras, fontes, candidatas, custo, motivo) VALUES (?, ?, ?, ?, ?, ?, ?, 0, ?)').run(rodada.id, rodada.noite, rodada.modo, rodada.em, rodada.regras, JSON.stringify(rodada.fontes), propostas.length, rodada.motivo);
    const por = db.prepare(`INSERT INTO oficina_propostas (id, rodada, noite, modo, chave, tipo, titulo, origem, ganho, risco, volta, prova, plano, classe, motivos, regras, chance, custo, posicao, escolhida, criada) VALUES (${Array(21).fill('?').join()})`);
    propostas.forEach((p, i) => por.run(`${rodada.id}-${i + 1}`, rodada.id, rodada.noite, rodada.modo, p.chave, p.tipo, p.titulo, JSON.stringify(p.origem), JSON.stringify(p.ganho), p.risco, p.volta, p.prova,
      JSON.stringify({ como: p.como, acoes: p.acoes, arquivos: p.arquivos || [] }), p.classe, JSON.stringify(p.motivos), rodada.regras, p.chance, p.custo ?? null, i + 1, p.escolhida ? 1 : 0, rodada.em));
    db.exec('COMMIT');
  } catch (e) { db.exec('ROLLBACK'); throw e; }
}

const mudou = (r, id) => { if (!r.changes) throw new Error(`não achei a proposta ${id}`); };
export const responder = (db, id, resposta, frase, agora = Date.now()) => { if (!String(frase || '').trim()) throw new Error('guarde a frase dele junto da resposta'); mudou(db.prepare('UPDATE oficina_propostas SET resposta = ?, respondida = ?, frase = ? WHERE id = ?').run(resposta, agora, frase, id), id); };
export const foiAoAr = (db, id, mudanca, agora = Date.now()) => mudou(db.prepare('UPDATE oficina_propostas SET aplicada = ?, mudanca = ? WHERE id = ?').run(agora, mudanca, id), id);
export const medir = (db, id, resultado, como, agora = Date.now()) => mudou(db.prepare('UPDATE oficina_propostas SET resultado = ?, medido = ?, como = ? WHERE id = ?').run(resultado, agora, como, id), id);
export const desfazer = (db, id, porque, agora = Date.now()) => mudou(db.prepare('UPDATE oficina_propostas SET desfeita = ?, desfeita_porque = ? WHERE id = ?').run(agora, porque, id), id);

/** Placar: o que foi previsto contra o que aconteceu. brier = média de (chance - resposta)²; dizer sempre 50% dá 0,25, e menos é melhor. */
export function placar(db) {
  const L = db.prepare('SELECT * FROM oficina_propostas ORDER BY criada, posicao').all(), nao = new Set(temCrivo(db) ? db.prepare("SELECT proposta FROM oficina_palavras w WHERE diz = 'nao' AND n = (SELECT MAX(n) FROM oficina_palavras WHERE proposta = w.proposta)").all().map(x => x.proposta) : []);
  const resp = L.filter(p => nao.has(p.id) || p.resposta === 'aprovada' || p.resposta === 'recusada'), sim = p => Number(p.resposta === 'aprovada' && (p.aplicada > 0 || !nao.has(p.id))); // a última palavra dele, quando há
  const media = l => (l.length ? l.reduce((a, b) => a + b, 0) / l.length : null);
  return {
    propostas: L.length, respondidas: resp.length, aprovadas: resp.filter(sim).length, chanceMedia: media(resp.map(p => p.chance)), brier: media(resp.map(p => (p.chance - sim(p)) ** 2)),
    noAr: L.filter(p => p.aplicada).length, mantidas: L.filter(p => p.aplicada && !p.desfeita).length, desfeitas: L.filter(p => p.desfeita).length,
    medidas: L.filter(p => p.medido).map(p => { const g = JSON.parse(p.ganho); return { id: p.id, titulo: p.titulo, medida: g.medida, unidade: g.unidade, antes: g.antes, esperado: g.esperado, resultado: p.resultado }; }),
  };
}
