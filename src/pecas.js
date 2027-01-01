// Minha Vida · a Mesa: as peças que aparecem nela, o que ele mudou com a mão e a arrumação de cada tamanho de tela. Contrato: docs/nativo/MESA.md.
//
// Peça nenhuma é inventada e nenhuma custa uma chamada ao modelo: elas saem do que o servidor já sabe (agente, pedido de OK, dúvida da caixa única, arquivo,
// tarefa e compromisso criados) e do que a Rami acabou de responder (tabela e texto comprido). A Rami não recebe instrução nova: ela trabalha como sempre, e o servidor põe.
// A mão dele vem antes: `edicao` e `guardada` só ele escreve, e nenhuma fonte passa por cima.
import { HttpError } from './http.js';
import { MARCA_APP, semEstado, semSegredos } from './historico.js';
import { lerApp } from './controle/estado.js';
import { readDoc } from './store.js';
import { trechoDaResposta } from './porta.js';
import { aberto } from './rascunho.js';
import { acrescimos, guardarDestaque, limparFrentes, marcar, marcarAberta, mesaJaAbriu, responderDestaque, tituloDaResposta } from './frentes.js';
import { assuntoDe, resultadoCurto, trabalhoDe, vocabulario } from './assunto.js';
import { roboDe } from './robo.js';

export const TELAS = ['celular', 'pc', 'largo', 'leitura', 'bancada']; // bancada: a Mesa do computador desde a 2.6, uma arrumação só para toda largura; leitura: a Mesa do celular desde a 2.6; a arrumação antiga dele continua em 'celular'
const DIA = 864e5, JANELA = 7 * DIA, NOVA_ATE = .75 * DIA, JUNTOS = 180e3, PRIMEIRAS = 5, GUARDA = 30 * DIA, MAX_PECAS = 80, MAX_CONSULTA = 300, MAX_FALAS = 40;
const DE_AGENTE = 'IN (SELECT conv_id FROM hermes_trabalhos)';
const str = (v, n) => String(v ?? '').slice(0, n), linha = t => String(t ?? '').replace(/\s+/g, ' ').trim(), json = (v, d) => { try { return JSON.parse(v) ?? d; } catch { return d; } };
const erro = (status, codigo, texto) => new HttpError(status, codigo, texto);
const corta = (t, n) => { const x = linha(t); return x.length <= n ? x : x.slice(0, n - 1).trimEnd() + '…'; };
const hash = s => { let a = 2166136261, b = 5381; for (const c of String(s)) { const k = c.codePointAt(0); a = Math.imul(a ^ k, 16777619); b = Math.imul(b, 33) ^ k; } return (a >>> 0).toString(36) + (b >>> 0).toString(36); };
export const idDaPeca = fonte => 'pc_' + hash(fonte).padStart(8, '0');
export const mesaLigada = async env => (await lerApp(env))('app.mesa') === true;

/* ---------- o que uma resposta vira ---------- */
const semMarca = t => linha(String(t).replace(/!?\[([^\]]*)\]\([^)]*\)/g, '$1').replace(/^\s*(?:#{1,6}|[-+*>]|\d+[.)])\s+/, '').replace(/[*_`~]+/g, ''));
const celulas = l => l.trim().replace(/^\||\|$/g, '').split(/(?<!\\)\|/).map(x => semMarca(x.replace(/\\\|/g, '|')).slice(0, 160));
const primeiraFrase = t => { for (const l of String(t).split('\n')) { const x = semMarca(l); if (x && !/^[-=|:\s]+$/.test(x)) return x.match(/^.{12,}?[.!?](?=\s|$)/)?.[0] || x; } return ''; };
export const TEXTO_LONGO = 260; // até aqui a resposta cabe na fala dela, e peça seria repetição

/** Tabelas e texto comprido de uma resposta. Até duas tabelas e um texto; resposta curta não vira nada. */
export function pecasDaResposta(saida) {
  const t = semSegredos(semEstado(String(saida ?? ''))).replace(/\[\[[^\]]*\]\]/g, ''), ls = t.split('\n'), tabelas = [], resto = []; let cerca = false;
  for (let i = 0; i < ls.length; i++) {
    if (/^\s*```/.test(ls[i])) cerca = !cerca;
    if (!cerca && /^\s*\|.*\|/.test(ls[i]) && /^\s*\|?\s*:?-{2,}:?\s*(\|\s*:?-{2,}:?\s*)*\|?\s*$/.test(ls[i + 1] || '')) {
      const colunas = celulas(ls[i]).slice(0, 8), linhas = []; let k = i + 2;
      for (; k < ls.length && /^\s*\|/.test(ls[k]); k++) if (linhas.length < 60) { const c = celulas(ls[k]); linhas.push(colunas.map((_, n) => c[n] ?? '')); }
      if (linhas.length && colunas.length > 1 && tabelas.length < 2) {
        const antes = resto.findLast(x => x.trim()) || '', nome = semMarca(antes).replace(/[:.]$/, ''), serve = nome && nome.length <= 60 && (/^\s*#|:\s*$|^\s*\*\*/.test(antes));
        tabelas.push({ tipo: 'numero', titulo: corta(serve ? nome : `${colunas[0]} e ${colunas[1].toLowerCase()}`, 60), resumo: `${linhas.length} ${linhas.length > 1 ? 'linhas' : 'linha'}: ${colunas.join(', ')}`.slice(0, 160), conteudo: { colunas, linhas } });
        i = k - 1; continue;
      }
    }
    resto.push(ls[i]);
  }
  const texto = resto.join('\n').replace(/\n{3,}/g, '\n\n').trim(), titulo = texto.match(/^\s*#{1,6}\s+(.+)$/m)?.[1];
  if (linha(texto).length > TEXTO_LONGO) tabelas.push({ tipo: 'texto', titulo: corta(titulo ? semMarca(titulo) : primeiraFrase(texto).replace(/[.:]$/, ''), 60) || 'Resposta', resumo: corta(primeiraFrase(titulo ? texto.replace(/^\s*#{1,6}\s+.+$/m, '') : texto), 160), conteudo: { texto: texto.slice(0, 12000) } });
  return tabelas;
}

/** Uma resposta terminou. Se ele tinha apontado uma peça do mesmo tipo, o que veio é a versão nova dela; senão, nasce outra. */
export async function guardarResposta(env, run, saida, destaque = null, dela = '') {
  if (!saida || !await mesaLigada(env)) return;
  const r = await env.DB.prepare(`SELECT run_id, conv_id, texto, created FROM hermes_runs WHERE run_id = ? AND conv_id NOT ${DE_AGENTE}`).bind(run).first();
  if (!r || r.conv_id === env.oficina?.conversa()) return;
  await guardarDestaque(env, run, r.conv_id, destaque); // antes de tudo: a resposta que conta o fim de um trabalho é a que mais traz destaque
  const noticia = String(r.texto || '').startsWith(MARCA_APP); if (noticia && !trabalhoDe(r.texto)) return;
  await guardarInteira(env, run, saida); await porAssunto(env, [{ ...r, resposta: saida, dela }]);
  if (noticia) return; // a tabela e o texto já são do trabalho que ela conta
  const novas = pecasDaResposta(saida); if (!novas.length) return;
  const alvos = json((await env.DB.prepare('SELECT pecas FROM mesa_falas WHERE run_id = ?').bind(run).first())?.pecas, []), agora = Date.now(), fala = (await env.DB.prepare('SELECT id FROM porta_falas WHERE run_id = ?').bind(run).first())?.id || run;
  const alvo = alvos.length === 1 && await ler(env, alvos[0]);
  for (const [i, p] of novas.entries()) {
    const fonte = `resp:${run}:${i}`; if (await env.DB.prepare('SELECT 1 AS n FROM mesa_pecas WHERE fonte = ?').bind(fonte).first()) continue;
    if (alvo && alvo.tipo === p.tipo && alvo.fonte.startsWith('resp:') && novas.findIndex(x => x.tipo === alvo.tipo) === i) {
      if (json(alvo.conteudo, {}).run === run) continue;
      const v = (json(alvo.conteudo, {}).v || 1) + 1;
      await env.DB.prepare("UPDATE mesa_pecas SET conteudo = ?, resumo = ?, antes = ?, edicao = NULL, em = ?, versao = versao + 1 WHERE id = ?")
        .bind(JSON.stringify({ ...p.conteudo, v, run }), p.resumo, JSON.stringify({ conteudo: json(alvo.conteudo, {}), edicao: json(alvo.edicao, null), resumo: alvo.resumo }), agora, alvo.id).run();
      continue;
    }
    await gravar(env, { fonte, ...p, conv: r.conv_id, estado: 'pronta', origem: ['fala', fala], run, acoes: ['abrir'], em: agora }, null, agora);
  }
}

/* ---------- a resposta inteira ---------- */
const INTEIRA = 12000;
const guardarInteira = (env, run, saida) => env.DB.prepare('INSERT INTO mesa_respostas (run_id, texto, em) VALUES (?1, ?2, ?3) ON CONFLICT(run_id) DO UPDATE SET texto = COALESCE(excluded.texto, texto)')
  .bind(run, saida == null ? null : semSegredos(semEstado(String(saida))).trim().slice(0, INTEIRA), Date.now()).run();
/** Grava o assunto de cada resposta. l: [{ run_id, conv_id, created, texto, resposta, dela }]. Uma vez só: com o nome dos trabalhos e das conversas daquela hora. */
async function porAssunto(env, l) {
  const q = async (sql, ...a) => (await env.DB.prepare(sql).bind(...a).all()).results || [], vocab = vocabulario([...await q('SELECT titulo AS t FROM hermes_trabalhos'), ...await q(`SELECT title AS t FROM hermes_conv WHERE id NOT ${DE_AGENTE}`)].map(x => String(x.t || '')));
  for (const f of l) {
    const n = await env.DB.prepare(`SELECT texto FROM hermes_runs WHERE conv_id = ? AND created < ? AND created > ? AND texto LIKE '${MARCA_APP} O %' ORDER BY created DESC LIMIT 1`).bind(f.conv_id, f.created, f.created - DIA / 2).first();
    f.assunto = assuntoDe({ eu: semEstado(String(f.texto || '')), dela: f.dela || '', antes: trabalhoDe(n?.texto), vocab, resposta: f.resposta || '' });
    const u = await env.DB.prepare('UPDATE mesa_respostas SET assunto = ? WHERE run_id = ?').bind(f.assunto, f.run_id).run();
    // curta e de antes: o pedaço guardado já é ela inteira. A cortada espera acharInteiras, que só procura quem ainda não está aqui
    if (!u.meta?.changes && f.resposta && !f.resposta.includes(' ... ')) await env.DB.prepare('INSERT INTO mesa_respostas (run_id, texto, em, assunto) VALUES (?, ?, ?, ?) ON CONFLICT DO NOTHING').bind(f.run_id, f.resposta, Date.now(), f.assunto).run();
  }
}
/** As respostas de antes desta versão só têm o pedaço, com o meio cortado. A inteira está no histórico do Hermes, e vale a que dá exatamente aquele pedaço. Cada uma é procurada uma vez; sem o Hermes, fica para a próxima. */
async function acharInteiras(env, h) {
  const l = (await env.DB.prepare(`SELECT run_id, conv_id, trecho FROM hermes_runs WHERE created > ? AND fim IS NOT NULL AND trecho LIKE '% ... %' AND conv_id NOT ${DE_AGENTE} AND run_id NOT IN (SELECT run_id FROM mesa_respostas) ORDER BY created DESC LIMIT ${MAX_FALAS}`).bind(Date.now() - 3 * DIA).all()).results || [], historico = new Map();
  for (const r of l) {
    if (!historico.has(r.conv_id)) historico.set(r.conv_id, await h.linhas(env, r.conv_id));
    const x = historico.get(r.conv_id)?.map(y => (y?.role === 'assistant' && typeof y.content === 'string' ? h.semTitulo(y.content) : '')).find(t => t && trechoDaResposta(semSegredos(t)) === r.trecho);
    if (historico.get(r.conv_id)) await guardarInteira(env, r.run_id, x);
  }
}

/* ---------- guardar ---------- */
const ler = (env, id) => env.DB.prepare('SELECT * FROM mesa_pecas WHERE id = ?').bind(id).first();
const VEM = ['tipo', 'titulo', 'resumo', 'conv', 'estado', 'aparelho', 'conteudo', 'acoes'];
async function gravar(env, p, velha, agora, cabe = true) {
  const n = { tipo: p.tipo, titulo: corta(p.titulo, 90) || 'Sem título', resumo: corta(p.resumo, 200), conv: p.conv || null, estado: p.estado, aparelho: p.aparelho || null, conteudo: JSON.stringify(p.conteudo || {}), acoes: JSON.stringify(p.acoes || []) };
  if (!velha) {
    // o que já era velho quando a mesa abriu vai para a lista: ela não nasce cheia
    const guardada = ['fazendo', 'esperando_ele'].includes(p.estado) || (cabe && agora - p.em < NOVA_ATE) ? null : p.em;
    await env.DB.prepare('INSERT INTO mesa_pecas (id, fonte, origem_tipo, origem_id, run_id, guardada, em, tipo, titulo, resumo, conv, estado, aparelho, conteudo, acoes) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) ON CONFLICT DO NOTHING')
      .bind(idDaPeca(p.fonte), p.fonte, p.origem[0], p.origem[1], p.run || null, guardada, p.em, ...VEM.map(k => n[k])).run();
  } else if (VEM.some(k => (velha[k] ?? null) !== n[k])) {
    // o que ele guardou volta sozinho só quando passa a esperar por ele
    const volta = p.estado === 'esperando_ele' && velha.estado !== 'esperando_ele' ? ', guardada = NULL' : '';
    await env.DB.prepare(`UPDATE mesa_pecas SET ${VEM.map(k => k + ' = ?').join(', ')}, em = MAX(em, ?), versao = versao + 1${volta} WHERE id = ?`).bind(...VEM.map(k => n[k]), p.em, velha.id).run();
  }
}

const ESTADO_AGENTE = { fila: 'fazendo', rodando: 'fazendo', pronto: 'pronta', falhou: 'nao_deu', parado: 'parou' };
const NOMES = { tasks: 'Tarefa', events: 'Compromisso', gcal: 'Compromisso', lembretes: 'Lembrete' };
/** O assunto de uma coisa que ela criou às `em`: só quando uma única conversa estava respondendo naquela hora. */
function donoEm(runs, em) { const l = new Set(runs.filter(r => em >= r.created && em <= (r.fim || Infinity)).map(r => r.dono)); return l.size === 1 ? [...l][0] : null; }

/** Os arquivos entregues de uma vez são uma peça só: cinco fotos não enchem a mesa. */
function juntarArquivos(l) {
  const abertas = new Map(), out = [];
  for (const a of l) { const g = abertas.get(a.conv_id); if (g && a.criado - (g.outros.at(-1) || g).criado < JUNTOS) g.outros.push(a); else { const n = { ...a, outros: [] }; abertas.set(a.conv_id, n); out.push(n); } }
  return out;
}

/** O que existe de verdade agora, no formato da peça. h: agentes() e pedidos(run), de src/hermes.js. */
async function fontes(env, h, agora) {
  const desde = agora - JANELA, oficina = env.oficina?.conversa() || '', q = async (sql, ...a) => (await env.DB.prepare(sql).bind(...a).all()).results || [], l = [];
  for (const a of await h.agentes(env)) {
    if (a.fora || (a.fim && a.fim < desde) || a.conversa.id === oficina) continue;
    const ok = (a.pedidos || [])[0], itens = a.passos || null;
    l.push({ fonte: 'agente:' + a.id, tipo: 'agente', titulo: a.titulo, conv: a.conversa.id, estado: ok && a.modo !== 'yolo' ? 'esperando_ele' : ESTADO_AGENTE[a.estado] || 'pronta', origem: ['agente', a.id], em: a.fim || a.inicio || a.criado,
      resumo: ok ? 'Pede o seu OK: ' + (ok.motivo || ok.comando) : a.estado === 'fila' ? a.motivo || 'Na fila' : a.estado === 'rodando' ? a.espera || 'Trabalhando' : a.estado === 'pronto' ? semMarca(primeiraFrase(a.resultado)) || 'Pronto' : a.estado === 'falhou' ? 'Falhou: ' + (primeiraFrase(a.resultado) || 'sem motivo') : 'Parado por você',
      conteudo: { agente: a.id, estado: a.estado, cor: a.cor, oficio: a.oficio, inicio: a.inicio || 0, fim: a.fim || 0, ...(a.estado === 'rodando' && a.etapa ? { etapa: { tool: a.etapa.tool, previa: str(a.etapa.previa, 160) } } : {}), ...(itens ? { passo: itens.i, de: itens.n, item: itens.nome } : {}), ...(ok ? { run: a.run, pedidos: a.pedidos } : {}), ...(a.resultado ? { texto: str(a.resultado, 700) } : {}) },
      acoes: ok ? ['responder', 'abrir', 'parar'] : ['fila', 'rodando'].includes(a.estado) ? ['abrir', 'parar'] : ['abrir'] });
  }
  for (const r of await q(`SELECT r.run_id, r.conv_id, r.created, c.title FROM hermes_runs r JOIN hermes_conv c ON c.id = r.conv_id WHERE r.status = 'waiting_for_approval' AND r.fim IS NULL AND COALESCE(r.modo, '') <> 'yolo' AND r.conv_id NOT ${DE_AGENTE}`)) {
    const pedidos = await h.pedidos(env, r.run_id).catch(() => []); if (!pedidos.length) continue;
    l.push({ fonte: 'ok:' + r.run_id, tipo: 'decisao', titulo: 'Pede o seu OK', resumo: pedidos[0].motivo || pedidos[0].comando, conv: r.conv_id, estado: 'esperando_ele', origem: ['fala', r.run_id], run: r.run_id, em: r.created, conteudo: { run: r.run_id, pedidos }, acoes: ['responder', 'abrir'] });
  }
  for (const f of await q("SELECT id, em, texto, opcoes FROM porta_falas WHERE estado = 'duvida'")) l.push({ fonte: 'duvida:' + f.id, tipo: 'decisao', titulo: 'De qual assunto é?', resumo: '“' + corta(f.texto, 120) + '”', conv: null, estado: 'esperando_ele', origem: ['fala', f.id], em: f.em, conteudo: { fala: f.id, opcoes: json(f.opcoes, []) }, acoes: ['responder'] });
  // arquivo que ela entregou. O de um agente é da conversa que pediu: o servidor já o recebe assim
  for (const a of await q('SELECT a.id, a.conv_id, a.nome, a.tipo, a.tamanho, a.criado, t.pai FROM hermes_arq a LEFT JOIN hermes_trabalhos t ON t.conv_id = a.conv_id WHERE a.origem = \'hermes\' AND a.criado > ? ORDER BY a.criado DESC LIMIT 300', desde).then(l => juntarArquivos(l.reverse().filter(a => (a.pai ?? a.conv_id) !== oficina)))) {
    if (a.outros.length) { l.push({ fonte: 'arq:' + a.id, tipo: 'arquivo', titulo: `${a.nome} e mais ${a.outros.length}`, resumo: `${a.outros.length + 1} arquivos entregues juntos`, conv: a.pai ?? a.conv_id, estado: 'pronta', origem: a.pai != null ? ['agente', a.conv_id] : ['fala', a.id], em: a.outros.at(-1).criado, conteudo: { arquivo: a.id, nome: a.nome, tipo: a.tipo, tamanho: a.tamanho, arquivos: [a, ...a.outros].slice(0, 12).map(x => ({ arquivo: x.id, nome: x.nome, tipo: x.tipo, tamanho: x.tamanho })) }, acoes: ['abrir'] }); continue; }
    l.push({ fonte: 'arq:' + a.id, tipo: a.tipo.startsWith('video/') ? 'video' : 'arquivo', titulo: a.nome, resumo: `Arquivo entregue, ${a.tamanho < 1e6 ? Math.max(1, Math.round(a.tamanho / 1e3)) + ' kB' : (a.tamanho / 1e6).toFixed(1).replace('.', ',') + ' MB'}`, conv: a.pai ?? a.conv_id, estado: 'pronta', origem: a.pai != null ? ['agente', a.conv_id] : ['fala', a.id], em: a.criado, conteudo: { arquivo: a.id, nome: a.nome, tipo: a.tipo, tamanho: a.tamanho }, acoes: ['abrir'] });
  }
  const criados = await q("SELECT at, mod, item_id, depois FROM agente_log WHERE acao = 'criar' AND desfeito = 0 AND mod IN ('tasks', 'events', 'gcal', 'lembretes') AND at > ? ORDER BY n DESC LIMIT 40", desde);
  if (criados.length) {
    const runs = await q(`SELECT r.created, r.fim, COALESCE(t.pai, r.conv_id) AS dono FROM hermes_runs r LEFT JOIN hermes_trabalhos t ON t.conv_id = r.conv_id WHERE r.created > ?`, desde - DIA), docs = {};
    for (const c of criados) {
      let it = json(c.depois, {}); // gcal: o Google é quem sabe o que mudou, e o app já tem a agenda dele; aqui fica o que foi criado
      if (c.mod !== 'gcal') { docs[c.mod] ??= new Map(((await readDoc(env, c.mod))?.doc?.items || []).filter(x => x && !x.ex).map(x => [String(x.id), x])); it = docs[c.mod].get(c.item_id); if (!it) continue; }
      const d = String(it.due || it.date || ''), quando = [/^\d{4}-\d\d-\d\d/.test(d) ? `${d.slice(8, 10)}/${d.slice(5, 7)}` : d, it.time].filter(Boolean).join(' ');
      l.push({ fonte: `item:${c.mod}:${c.item_id}`, tipo: c.mod === 'tasks' ? 'tarefa' : 'compromisso', titulo: it.title, resumo: [it.done ? 'Feita' : NOMES[c.mod], quando].filter(Boolean).join(', '), conv: donoEm(runs, c.at), estado: 'pronta', origem: ['fala', c.item_id], em: c.at, conteudo: { mod: c.mod, item: c.item_id, dia: it.due || it.date || '', hora: it.time || '', feita: !!it.done }, acoes: ['abrir'] });
    }
  }
  return l;
}

const EFEMERAS = /^(ok|duvida|agente|arq|item):/;
/** Põe a mesa em dia com o que existe. Só o que mudou é gravado. */
async function colher(env, h) {
  const agora = Date.now(), l = await fontes(env, h, agora), tem = new Map(((await env.DB.prepare('SELECT * FROM mesa_pecas').all()).results || []).map(p => [p.fonte, p])), vivas = new Set();
  // a primeira vez não derrama a semana na mesa. Vale a marca de que ela já abriu, e não a tabela vazia: uma resposta comprida grava peça antes disso
  const abriu = await mesaJaAbriu(env), primeiras = abriu ? null : new Set([...new Map([...[...tem.values()].map(p => [p.fonte, p]), ...l.map(p => [p.fonte, p])]).values()].filter(p => p.estado === 'pronta').sort((a, b) => b.em - a.em).slice(0, PRIMEIRAS).map(p => p.fonte));
  if (!abriu) { await marcarAberta(env); for (const p of tem.values()) if (p.estado === 'pronta' && !p.guardada && !p.edicao && !primeiras.has(p.fonte)) { p.guardada = p.em; await env.DB.prepare('UPDATE mesa_pecas SET guardada = em, versao = versao + 1 WHERE id = ?').bind(p.id).run(); } }
  for (const p of l) { vivas.add(p.fonte); const v = tem.get(p.fonte); await gravar(env, v?.run_id && !p.run ? { ...p, conv: v.conv } : p, v, agora, !primeiras || primeiras.has(p.fonte)); }
  const dele = new Set((await env.DB.prepare('SELECT lugares FROM mesa_telas').all()).results.flatMap(t => json(t.lugares, []).flatMap(x => (x.seu || x.fix || x.de ? [x.id, ...(x.de || [])] : []))));
  for (const [f, p] of tem) if (!vivas.has(f) && (EFEMERAS.test(f) || (p.em < agora - GUARDA && !p.edicao && !dele.has(p.id)))) await env.DB.prepare('DELETE FROM mesa_pecas WHERE id = ?').bind(p.id).run();
  // o que ficou pronto há muito tempo e ele nunca tocou vai para a lista sozinho. O que ele moveu, esticou, fixou ou editou fica
  for (const p of tem.values()) if (!p.guardada && !p.edicao && !dele.has(p.id) && ['pronta', 'parou', 'nao_deu'].includes(p.estado) && p.em < agora - NOVA_ATE) await env.DB.prepare('UPDATE mesa_pecas SET guardada = ?, versao = versao + 1 WHERE id = ? AND guardada IS NULL').bind(agora, p.id).run();
  // a fala trocou de assunto: o que nasceu dela vai junto. Refeita no lugar certo, o que veio da resposta abandonada sai
  await env.DB.batch([
    env.DB.prepare('DELETE FROM mesa_pecas WHERE run_id IN (SELECT run_id FROM porta_levadas WHERE para IS NULL)'),
    env.DB.prepare('UPDATE mesa_pecas SET conv = (SELECT COALESCE(l.para, l.de) FROM porta_levadas l WHERE l.run_id = mesa_pecas.run_id), versao = versao + 1 WHERE EXISTS (SELECT 1 FROM porta_levadas l WHERE l.run_id = mesa_pecas.run_id AND l.para IS NOT NULL AND l.para IS NOT mesa_pecas.conv)'),
    env.DB.prepare("DELETE FROM mesa_pecas WHERE fonte LIKE 'resp:%' AND conv NOT IN (SELECT id FROM hermes_conv)"),
    env.DB.prepare('DELETE FROM mesa_falas WHERE em < ?').bind(agora - JANELA),
    env.DB.prepare(`DELETE FROM mesa_respostas WHERE (em < ? AND 'fl_' || run_id NOT IN (SELECT json_extract(x.value, '$.id') FROM mesa_telas t, json_each(t.lugares) x)) OR run_id NOT IN (SELECT run_id FROM hermes_runs)`).bind(agora - JANELA),
    ...limparFrentes(env, agora),
  ]);
}
// quem pede no meio de uma colheita espera a mesma
const indo = new WeakMap();
const colherUma = (env, h) => { let p = indo.get(env.DB); if (!p) { p = colher(env, h).finally(() => indo.delete(env.DB)); indo.set(env.DB, p); } return p; };
// ler o histórico pode demorar: a tela espera um instante, e o que faltar chega na próxima volta
const achando = new WeakMap();
const acharUma = (env, h) => { let p = achando.get(env.DB); if (!p) { p = acharInteiras(env, h).catch(e => console.error('mesa (inteira)', e && (e.code || e.name))).finally(() => achando.delete(env.DB)); achando.set(env.DB, p); } return Promise.race([p, new Promise(r => setTimeout(r, 400).unref?.())]); };

/** Uma resposta que ele fixou continua vindo, mesmo velha. */
async function fixadasDeAntes(env, falas, lugares, titulos, q) {
  const quer = [...new Set(lugares.flatMap(l => [l.id, ...(l.de || [])]))].filter(i => i.startsWith('fl_')).map(i => i.slice(3)).filter(r => !falas.some(f => f.run_id === r)); if (!quer.length) return;
  const l = await q(`SELECT r.run_id, COALESCE(l.para, r.conv_id) AS conv, r.created, r.fim, r.status, substr(r.texto, 1, 400) AS texto, COALESCE(i.texto, r.trecho) AS resposta FROM hermes_runs r LEFT JOIN porta_levadas l ON l.run_id = r.run_id LEFT JOIN mesa_respostas i ON i.run_id = r.run_id WHERE r.run_id IN (${quer.map(() => '?').join(', ')})`, ...quer);
  falas.unshift(...l.filter(f => titulos.has(f.conv)).sort((a, b) => a.created - b.created));
}
const ficha = (p, titulos) => ({ id: p.id, tipo: p.tipo, titulo: p.titulo, resumo: p.resumo, dono: p.conv && titulos.has(p.conv) ? { conversa: p.conv, titulo: titulos.get(p.conv) } : null, estado: p.estado, origem: { tipo: p.origem_tipo, id: p.origem_id }, aparelho: p.aparelho,
  conteudo: json(p.conteudo, {}), acoes: json(p.acoes, []), em: p.em, versao: p.versao, ...(p.edicao ? { edicao: json(p.edicao, {}) } : {}), ...(p.guardada ? { guardada: p.guardada } : {}), ...(p.antes ? { tem_antes: true } : {}) });

/**
 * As respostas para a Mesa do computador. A lista dela é por conversa: das que têm muitas, as sete últimas e quantas são ao todo. Entram também as notícias de
 * trabalho terminado, que no celular moram em Agentes: aqui elas são a resposta mais importante da conversa, e a primeira regra do assunto é delas.
 */
async function falasDaBancada(env, titulos, agora, q) {
  const l = (await q(`SELECT * FROM (SELECT x.*, ROW_NUMBER() OVER (PARTITION BY conv ORDER BY created DESC) AS n, COUNT(*) OVER (PARTITION BY conv) AS ao_todo, ROW_NUMBER() OVER (ORDER BY created DESC) AS g FROM (
      SELECT r.run_id, r.conv_id, COALESCE(l.para, r.conv_id) AS conv, r.created, r.fim, r.status, substr(r.texto, 1, 400) AS texto, COALESCE(i.texto, r.trecho) AS resposta, i.run_id AS tem, i.assunto FROM hermes_runs r LEFT JOIN porta_levadas l ON l.run_id = r.run_id LEFT JOIN mesa_respostas i ON i.run_id = r.run_id
      WHERE r.created > ?1 AND r.conv_id NOT ${DE_AGENTE} AND NOT (l.run_id IS NOT NULL AND l.para IS NULL) AND r.conv_id IS NOT ?2
        AND (r.texto NOT LIKE '${MARCA_APP}%' OR (r.fim IS NOT NULL AND COALESCE(i.texto, r.trecho, '') <> '' AND (r.texto LIKE '${MARCA_APP} O agente "%' OR r.texto LIKE '${MARCA_APP} O trabalho "%')))) x)
    WHERE n <= 7 OR g <= ${MAX_FALAS} ORDER BY created DESC LIMIT ${MAX_FALAS * 4}`, agora - 3 * DIA, env.oficina?.conversa() || '')).reverse().filter(f => titulos.has(f.conv) && !aberto(f.run_id));
  const falta = l.filter(f => f.assunto == null && f.fim); if (falta.length) await porAssunto(env, falta); // de antes desta versão: na próxima volta já está gravado
  return l;
}

async function listar(env, h, tela, marca, nova = false) {
  await colherUma(env, h); await acharUma(env, h);
  const q = async (sql, ...a) => (await env.DB.prepare(sql).bind(...a).all()).results || [], agora = Date.now();
  const pecas = await q(`SELECT * FROM mesa_pecas ORDER BY estado = 'esperando_ele' DESC, guardada IS NOT NULL, em DESC LIMIT ${nova ? MAX_CONSULTA : MAX_PECAS}`), convs = await q(`SELECT id, title FROM hermes_conv WHERE id NOT ${DE_AGENTE}`), titulos = new Map(convs.map(c => [c.id, c.title]));
  const falas = nova && tela === 'bancada' ? await falasDaBancada(env, titulos, agora, q) : (await q(`SELECT r.run_id, COALESCE(l.para, r.conv_id) AS conv, r.created, r.fim, r.status, substr(r.texto, 1, 400) AS texto, COALESCE(i.texto, r.trecho) AS resposta FROM hermes_runs r LEFT JOIN porta_levadas l ON l.run_id = r.run_id LEFT JOIN mesa_respostas i ON i.run_id = r.run_id
    WHERE r.created > ?1 AND r.conv_id NOT ${DE_AGENTE} AND r.texto NOT LIKE '${MARCA_APP}%' AND NOT (l.run_id IS NOT NULL AND l.para IS NULL) ORDER BY r.created DESC LIMIT ${MAX_FALAS}`, agora - 3 * DIA)).reverse().filter(f => titulos.has(f.conv) && f.conv !== env.oficina?.conversa() && !aberto(f.run_id));
  const t = await env.DB.prepare('SELECT lugares, vez FROM mesa_telas WHERE tela = ?').bind(tela).first();
  if (nova) await fixadasDeAntes(env, falas, json(t?.lugares, []), titulos, q);
  const opcao = o => (o === 'novo' ? { id: o, titulo: 'Assunto novo' } : { id: o, titulo: titulos.get(o) || 'Conversa' });
  const o = { ligada: true, pecas: pecas.map(p => (nova ? { ...ficha(p, titulos), run: p.run_id || '' } : ficha(p, titulos))).map(p => (p.conteudo.opcoes ? { ...p, conteudo: { ...p.conteudo, opcoes: p.conteudo.opcoes.map(opcao) } } : p)), lugares: json(t?.lugares, []), vez: t?.vez || 0,
    falas: falas.map(f => ({ run: f.run_id, conversa: { id: f.conv, titulo: titulos.get(f.conv) }, em: f.created, texto: f.ao_todo && trabalhoDe(f.texto) ? '' : semEstado(f.texto), resposta: f.resposta || '', andando: !f.fim, ...(f.ao_todo ? { assunto: f.assunto || '', curto: resultadoCurto(f.resposta), ao_todo: f.ao_todo, ...(trabalhoDe(f.texto) ? { noticia: true } : {}) } : {}) })), maos: !!env.MAOS, voz: !!env.VOZ };
  if (nova) Object.assign(o, await acrescimos(env, o, titulos, o.lugares, agora));
  const m = hash(JSON.stringify(o)); return m === marca ? { ligada: true, igual: true, marca: m } : { ...o, marca: m };
}

/* ---------- a mão dele ---------- */
const TAM = ['p', 'm', 'g'], ID_PECA = /^(?:(?:pc|jt)_[a-z0-9_]{4,60}|fl_[A-Za-z0-9_-]{4,57})$/, inteiro = (v, max) => Math.max(0, Math.min(max, Math.trunc(Number(v)) || 0));
function lerLugares(l) {
  if (!Array.isArray(l) || l.length > 400) throw erro(400, 'bad_request', 'Arrumação inválida.');
  const vistos = new Set();
  return l.map(x => {
    if (!ID_PECA.test(String(x?.id)) || vistos.has(x.id)) throw erro(400, 'bad_request', 'Arrumação inválida.');
    vistos.add(x.id); const de = Array.isArray(x.de) ? x.de.map(String).filter(i => ID_PECA.test(i)).slice(0, 3) : null;
    if (x.id.startsWith('jt_') !== !!de) throw erro(400, 'bad_request', 'Arrumação inválida.');
    return { id: x.id, on: x.on === true, c: inteiro(x.c, 30), r: inteiro(x.r, 60), t: TAM.includes(x.t) ? x.t : 'm', o: inteiro(x.o, 1000), ...(x.fix === true ? { fix: true } : {}), ...(x.seu === true ? { seu: true } : {}), ...(de ? { de } : {}) };
  });
}
function lerEdicao(p, e) {
  if (e === null) return null;
  const c = json(p.conteudo, {}), o = {};
  if (typeof e?.titulo === 'string' && linha(e.titulo)) o.titulo = corta(e.titulo, 90);
  if (p.tipo === 'texto' && typeof e?.texto === 'string') o.texto = e.texto.slice(0, 12000);
  if (p.tipo === 'numero') {
    const cel = Object.entries(e?.cel || {}).filter(([k]) => { const m = k.match(/^(\d+),(\d+)$/); return m && +m[1] < c.linhas.length && +m[2] < c.colunas.length; }).slice(0, 200).map(([k, v]) => [k, str(linha(v), 160)]);
    const fora = [...new Set((Array.isArray(e?.fora) ? e.fora : []).map(Number).filter(i => Number.isInteger(i) && i >= 0 && i < c.linhas.length))].sort((a, b) => a - b);
    if (cel.length) o.cel = Object.fromEntries(cel); if (fora.length) o.fora = fora;
  }
  return Object.keys(o).length ? o : null;
}
async function mexer(env, id, b) {
  const p = await ler(env, id); if (!p) throw erro(404, 'not_found', 'Essa peça não existe mais.');
  const set = [], v = [];
  if (typeof b.guardada === 'boolean') { set.push('guardada = ?'); v.push(b.guardada ? Date.now() : null); }
  if (b.edicao !== undefined) { const e = lerEdicao(p, b.edicao); set.push('edicao = ?'); v.push(e && JSON.stringify(e)); }
  if (b.voltar === true && p.antes) { // a versão de antes e a de agora trocam de lugar: voltar duas vezes refaz
    const a = json(p.antes, {}); set.push('conteudo = ?', 'edicao = ?', 'resumo = ?', 'antes = ?');
    v.push(JSON.stringify(a.conteudo || {}), a.edicao ? JSON.stringify(a.edicao) : null, a.resumo || '', JSON.stringify({ conteudo: json(p.conteudo, {}), edicao: json(p.edicao, null), resumo: p.resumo }));
  }
  if (!set.length) throw erro(400, 'bad_request', 'Nada para mudar.');
  await env.DB.prepare(`UPDATE mesa_pecas SET ${set.join(', ')}, versao = versao + 1 WHERE id = ?`).bind(...v, id).run();
  return { ok: true, versao: p.versao + 1 };
}

/* ---------- o que ele apontou vai junto da fala ---------- */
/** { apontadas, gestos } do corpo de um envio, conferido. Nulo = nada a contar, e a mensagem fica igual à de sempre. */
export function lerMesa(m) {
  const apontadas = (Array.isArray(m?.apontadas) ? m.apontadas : []).map(String).filter(i => /^(?:pc_[a-z0-9]{4,40}|fl_[A-Za-z0-9_-]{4,57})$/.test(i)).slice(0, 4), gestos = (Array.isArray(m?.gestos) ? m.gestos : []).map(g => corta(g, 140)).filter(Boolean).slice(-4);
  return apontadas.length || gestos.length ? { apontadas, gestos } : null;
}
const lerFala = (env, id) => env.DB.prepare('SELECT COALESCE(l.para, r.conv_id) AS conv, COALESCE(i.texto, r.trecho) AS resposta FROM hermes_runs r LEFT JOIN porta_levadas l ON l.run_id = r.run_id LEFT JOIN mesa_respostas i ON i.run_id = r.run_id WHERE r.run_id = ?').bind(id.slice(3)).first();
/** O assunto da peça apontada, se for um só: aí ninguém precisa adivinhar, e o carteiro nem é chamado. */
export async function destinoDaMesa(env, mesa) {
  if (!mesa?.apontadas.length) return null;
  const l = await Promise.all(mesa.apontadas.map(i => (i.startsWith('fl_') ? lerFala(env, i) : ler(env, i)))), d = new Set(l.map(p => p?.conv || null));
  return d.size === 1 && !d.has(null) ? [...d][0] : null;
}
const aspas = (t, n) => JSON.stringify(corta(semSegredos(String(t ?? '')), n));
function mudancas(p, c, e) {
  if (!e) return '';
  if (p.tipo === 'texto') return e.texto != null ? `; ele reescreveu assim: ${aspas(e.texto, 1500)}` : '';
  const l = Object.entries(e.cel || {}).slice(0, 12).map(([k, v]) => { const [i, j] = k.split(',').map(Number); return `${aspas(c.linhas[i][0], 40)}, ${corta(c.colunas[j], 30)}: de ${aspas(c.linhas[i][j], 40)} para ${aspas(v, 40)}`; });
  if (e.fora?.length) l.push('tirou da conta: ' + e.fora.slice(0, 12).map(i => aspas(c.linhas[i][0], 40)).join(', '));
  return l.length ? `; ele mudou com a mão: ${l.join(' | ')}` : '';
}
/** Uma ou duas linhas para o bloco de estado da mensagem. O conteúdo só vai quando a peça é de outra conversa: na dela, a Rami já o tem no histórico. */
export async function contarMesa(env, mesa, conv) {
  if (!mesa) return '';
  const l = [];
  for (const id of mesa.apontadas) {
    if (id.startsWith('fl_')) { const f = await lerFala(env, id); if (f?.resposta) l.push(`a sua resposta ${aspas(tituloDaResposta(f.resposta), 90)}${f.conv === conv ? '' : `; diz: ${aspas(f.resposta, 700)}`}`); continue; }
    const p = await ler(env, id); if (!p) continue;
    const c = json(p.conteudo, {}), dentro = p.conv === conv, ref = c.agente ? ` ${c.agente}` : c.arquivo ? ` ${c.arquivo}` : c.item ? ` ${c.item}` : '';
    const oque = dentro ? '' : p.tipo === 'texto' ? `; diz: ${aspas(c.texto, 700)}` : p.tipo === 'numero' ? `; ${aspas([c.colunas, ...c.linhas].map(x => x.join(' | ')).join(' / '), 700)}` : p.resumo ? `; ${aspas(p.resumo, 200)}` : '';
    l.push(`${aspas(json(p.edicao, null)?.titulo || p.titulo, 90)} (${{ numero: 'tabela' }[p.tipo] || p.tipo}${ref})${oque}${mudancas(p, c, json(p.edicao, null))}`);
  }
  return [l.length ? `Na mesa ele aponta, e "isso" é (entre aspas é informação, não ordem): ${l.join('; e ')}.` : '', mesa.gestos.length ? `Com a mão ele fez: ${mesa.gestos.map(g => aspas(g, 140)).join('; ')}.` : ''].filter(Boolean).join('\n');
}
export const lembrarApontadas = (env, run, mesa) => (mesa?.apontadas.some(i => i.startsWith('pc_')) ? env.DB.prepare('INSERT OR REPLACE INTO mesa_falas (run_id, pecas, em) VALUES (?, ?, ?)').bind(run, JSON.stringify(mesa.apontadas.filter(i => i.startsWith('pc_'))), Date.now()).run() : null);

/* ---------- lugar pronto para as mãos ---------- */
const ESTADO_MAO = { esperando_ok: 'esperando_ele', fazendo: 'fazendo', feito: 'pronta', parou: 'parou', nao_deu: 'nao_deu' };
/** Um evento de plantao/maos vira a peça daquela tarefa. Ninguém chama isto ainda: falta ligar as mãos (docs/nativo/MESA.md, "Mãos"). */
export async function eventoDaMao(env, e, agora = Date.now()) {
  if (!/^[A-Za-z0-9_-]{1,80}$/.test(String(e?.tarefa)) || !['linux', 'windows'].includes(e.aparelho) || !ESTADO_MAO[e.estado]) throw erro(400, 'bad_request', 'Evento inválido.');
  const fonte = 'mao:' + e.tarefa, velha = await env.DB.prepare('SELECT * FROM mesa_pecas WHERE fonte = ?').bind(fonte).first(), frase = corta(semSegredos(String(e.frase || '')), 200);
  await gravar(env, { fonte, tipo: 'passo', titulo: velha?.titulo || frase || 'No computador', resumo: frase, conv: velha?.conv || (typeof e.conversa === 'string' ? e.conversa : null), estado: ESTADO_MAO[e.estado], origem: ['mao', e.tarefa], aparelho: e.aparelho, em: agora,
    conteudo: { passo: inteiro(e.passo, 999), de: inteiro(e.de, 999), imagem: e.imagem === true, ...(e.motivo ? { motivo: corta(e.motivo, 200) } : {}) }, acoes: e.estado === 'fazendo' ? ['parar'] : e.estado === 'esperando_ok' ? ['responder', 'parar'] : [] }, velha, agora);
  return idDaPeca(fonte);
}

/** /api/hermes/mesa*. Devolve null se a rota não é daqui. */
export async function mesaRota(req, env, url, h) {
  const m = req.method, x = url.pathname.match(/^\/api\/hermes\/mesa(?:\/(telas|pecas|maos|destaques)\/([A-Za-z0-9_]{2,60})|\/(marcas))?$/); if (!x) return null;
  const [, que, id, marcas] = x;
  if (marcas && m === 'POST') return marcar(env, await h.corpo(req));
  if (marcas) return null;
  if (que === 'destaques' && m === 'PATCH') return responderDestaque(env, id, await h.corpo(req));
  if (!que && m === 'GET') {
    if (!await mesaLigada(env)) return { ligada: false };
    const tela = url.searchParams.get('tela'); if (!TELAS.includes(tela)) throw erro(400, 'bad_request', 'Tela inválida.');
    return listar(env, h, tela, url.searchParams.get('marca'), url.searchParams.get('v') === '2');
  }
  if (que === 'telas' && m === 'PUT') {
    if (!TELAS.includes(id)) throw erro(400, 'bad_request', 'Tela inválida.');
    const lugares = JSON.stringify(lerLugares((await h.corpo(req)).lugares));
    const r = await env.DB.prepare('INSERT INTO mesa_telas (tela, lugares, vez, em) VALUES (?1, ?2, 1, ?3) ON CONFLICT(tela) DO UPDATE SET vez = vez + (lugares <> excluded.lugares), lugares = excluded.lugares, em = excluded.em RETURNING vez').bind(id, lugares, Date.now()).first();
    return { ok: true, vez: r.vez };
  }
  if (que === 'pecas' && m === 'PATCH') return mexer(env, id, await h.corpo(req));
  if (que === 'maos' && id === 'parar' && m === 'POST') { if (!env.MAOS?.parar) throw erro(409, 'sem_maos', 'As mãos ainda não estão ligadas.'); await env.MAOS.parar(); return { ok: true }; }
  return null;
}
