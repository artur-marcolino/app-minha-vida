// Minha Vida · a Mesa do celular: de que frente é cada coisa, o título que diz o que ela é, o que ele já viu, o que precisa dele e o destaque.
// Regras em docs/nativo/MESA.md, "A Mesa do celular". Nada aqui chama o modelo. Tudo é acréscimo: só vai a quem pede (v=2).
import { aberto } from './rascunho.js';
import { HttpError } from './http.js';
import { MARCA_APP } from './historico.js';

const DIA = 864e5, DE_AGENTE = 'IN (SELECT conv_id FROM hermes_trabalhos)', ID_RUN = /^[A-Za-z0-9_-]{4,57}$/, ID_FALA = /^fl_[A-Za-z0-9_-]{4,57}$/, ID_PECA = /^pc_[a-z0-9]{4,40}$/;
const linha = t => String(t ?? '').replace(/\s+/g, ' ').trim(), chao = t => linha(t).normalize('NFD').replace(/\p{M}/gu, '').toLowerCase();
const hash = s => { let a = 2166136261, b = 5381; for (const c of String(s)) { const k = c.codePointAt(0); a = Math.imul(a ^ k, 16777619); b = Math.imul(b, 33) ^ k; } return (a >>> 0).toString(36) + (b >>> 0).toString(36); };
const erro = (status, codigo, texto) => new HttpError(status, codigo, texto), rows = async (env, sql, ...a) => (await env.DB.prepare(sql).bind(...a).all()).results || [];

/* ---------- títulos: vale o primeiro que servir ---------- */
const limpa = t => linha(String(t ?? '').replace(/\[\[[^\]]*\]\]/g, '').replace(/!?\[([^\]]*)\]\([^)]*\)/g, '$1').replace(/^\s*(?:#{1,6}|[-+*>]|\d+[.)])\s+/, '').replace(/[*_`~]+/g, ''));
/** Até n letras, cortadas numa vírgula ou palavra inteira, nunca com reticências. */
export function cortaTitulo(t, n = 90) { const x = linha(t); if (x.length <= n) return x; const y = x.slice(0, n + 1), f = Math.max(...[...',:;('].map(c => y.lastIndexOf(c))), e = y.lastIndexOf(' '); return (f >= n / 3 ? y.slice(0, f) : e > 0 ? y.slice(0, e) : y.slice(0, n)).replace(/[ ,:;(]+$/, ''); }
const MUDAS = new Set(['resultado', 'relatorio', 'proposta', 'final', 'readme', 'novo', 'nova', 'notas', 'index', 'captura', 'screenshot', 'image', 'img', 'tela', 'arquivo', 'documento', 'resumo', 'plano', 'teste', 'saida']);
/** O nome do arquivo sem hífen nem extensão, se tiver duas palavras que digam algo. */
export function nomeLimpo(n) { const x = linha(String(n).replace(/\.[A-Za-z0-9]{1,5}$/, '').replace(/[-_]+/g, ' ')), p = (chao(x).match(/\p{L}{3,}/gu) || []).filter(w => !MUDAS.has(w)); return p.length >= 2 ? x[0].toUpperCase() + x.slice(1) : ''; }
/** O título que um .md ou .html traz dentro. */
export function tituloDeDentro(nome, texto) { const m = /\.md$/i.test(nome) ? texto.match(/^\s*#{1,3}\s+(.+)$/m) : /\.html?$/i.test(nome) ? texto.match(/<title>([\s\S]*?)<\/title>/i) : null, x = m ? limpa(m[1]) : ''; return x.length >= 12 ? x : ''; }
/** "3 áudios", "2 imagens e 1 vídeo". */
export function especie(l) { const k = new Map(); for (const a of l) { const t = String(a.tipo || ''), n = t.startsWith('audio/') ? ['áudio', 'áudios'] : t.startsWith('video/') ? ['vídeo', 'vídeos'] : t.startsWith('image/') ? ['imagem', 'imagens'] : ['arquivo', 'arquivos']; k.set(n[0], [n, (k.get(n[0])?.[1] || 0) + 1]); } const p = [...k.values()].sort((a, b) => b[1] - a[1]).map(([n, q]) => (q > 1 ? `${q} ${n[1]}` : l.length === 1 ? n[0][0].toUpperCase() + n[0].slice(1) : `1 ${n[0]}`)); return p.join(' e '); }
const SOLTA = /^(isso|isto|sim|n[aã]o|agora|por causa|os dois|as duas|d[aá] para|pronto|feito|claro|certo|exato|você (tem|est[aá]|acertou)|est[aá] (certo|funcionando)|para n[oó]s|antes|começou)(?![\p{L}\d])/iu;
const frase1 = t => { for (const l of String(t || '').split('\n')) { const x = limpa(l); if (x && !/^[-=|:\s]+$/.test(x) && !l.trim().startsWith('|')) return x.match(/^.{12,}?[.!?](?=\s|$)/)?.[0] || x; } return ''; };
/** O título de uma resposta: o cabeçalho; sem ele, a primeira frase sem o abre-alas; solta demais, leva a seguinte. */
export function tituloDaResposta(t) {
  const c = String(t || '').match(/^\s*#{1,6}\s+(.+)$/m); if (c) return cortaTitulo(limpa(c[1]).replace(/^\d+[.)]\s+/, ''));
  let f = frase1(t); const m = f.match(/^([^:]{2,40}):\s+(.{24,})$/); if (m && SOLTA.test(f)) f = m[2][0].toUpperCase() + m[2].slice(1);
  if (f.split(' ').length >= 5 && !SOLTA.test(f)) return cortaTitulo(f.replace(/[.:]+$/, ''));
  const tudo = limpa(String(t || '').split('\n').filter(l => !l.trim().startsWith('|')).map(limpa).join(' ')), d = tudo.match(/^.{12,}?[.!?](?=\s)\s+.+?[.!?](?=\s|$)/)?.[0]; return d && d.length <= 90 ? d.replace(/\.$/, '') : cortaTitulo(f.replace(/[.:]+$/, ''));
}
/** A pergunta que ela deixou: "?" na última linha, sem contar endereços. */
export function perguntaDe(t) { const l = String(t || '').replace(/\[\[[^\]]*\]\]/g, '').trim().split('\n').filter(x => x.trim()).at(-1); if (!l) return ''; const x = limpa(l), s = x.replace(/https?:\/\/\S+/g, ''); if (!s.includes('?')) return ''; const p = (s.match(/[^.!?]+[.!?]+/g) || [s]).filter(y => y.includes('?')).at(-1); return cortaTitulo(linha(p || s), 160); }

/* ---------- frentes ---------- */
const CORES = ['#A0741A', '#5570D6', '#A45FA0', '#9A7159', '#3787BE', '#6F7D9E', '#8D74D8'];
const ICONES = [['deviceMobile', 'celular|telefone|android'], ['desktop', 'computador|pc|windows|linux|notebook'], ['gameController', 'jogos?|rpg|poe|game'], ['coins', 'gastos?|tokens?|economia|dinheiro|financas|contas?|orcamento|banco'], ['house', 'casa|aluguel|apartamento|estante|moveis|reforma'], ['mapPin', 'viagem|viagens|hotel|pousada|passagens?|roteiro'],
  ['bookOpen', 'aulas?|usp|provas?|faculdade|curso|estudos?|estatistica|disciplinas?'], ['heartbeat', 'saude|medico|dentista|exames?|treino|academia'], ['headphones', 'musicas?|audios?|som|voz|canto'], ['shoppingCart', 'compras?|loja|mercado'], ['palette', 'design|desenhos?|maquetes?|mesa'], ['calendarBlank', 'agenda|dia|semana']].map(([i, r]) => [i, new RegExp(`\\b(?:${r})\\b`)]);
const iconeDe = nome => ICONES.find(([, r]) => r.test(chao(nome)))?.[0] || '';
/** Até 16 letras, na última palavra inteira. */
export const nomeDaFrente = t => { const x = limpa(t); if (x.length <= 16) return x; const y = x.slice(0, 17), e = y.lastIndexOf(' '); return (e > 2 ? y.slice(0, e) : y.slice(0, 16)).replace(/(?:\s+(?:a|o|as|os|de|da|do|das|dos|e|em|na|no|para|por|com))+$/i, '').replace(/[ ,:;.(-]+$/, ''); };
const letras = nome => [...chao(nome).replace(/[^a-z0-9]/g, '')].slice(0, 2).join('').toUpperCase();
/**
 * O sinal de cada frente. quero: [{ id, conv, nome, em }]. Uma vez dado, o par não muda, e duas frentes vivas nunca têm o mesmo.
 * A conversa que ainda não tinha palavra conhecida ganha o ícone quando o título dela passa a ter.
 */
export async function frentes(env, quero, titulos, agora = Date.now()) {
  const tem = new Map((await rows(env, 'SELECT * FROM mesa_frentes')).map(f => [f.id, f])), nomeDe = f => f.nome || nomeDaFrente(titulos.get(f.conv) || 'Conversa'), chave = f => (f.icone || letras(nomeDe(f))) + f.cor, sqls = [];
  for (const q of quero) {
    let f = tem.get(q.id); const nome = q.nome || nomeDaFrente(titulos.get(q.conv) || 'Conversa'), vivas = [...tem.values()].filter(x => x.id !== q.id && x.cor && x.em > agora - 7 * DIA), usados = new Set(vivas.map(chave));
    const cor = ic => { const conta = c => vivas.filter(x => x.cor === c).length, ordem = CORES.map((c, i) => [c, conta(c), (i + parseInt(hash(q.id).slice(-4), 36)) % CORES.length]).sort((a, b) => a[1] - b[1] || a[2] - b[2]); return (ordem.find(([c]) => !usados.has((ic || letras(nome)) + c)) || ordem[0])[0]; };
    if (f && !f.cor) { f.icone = iconeDe(f.nome); f.cor = cor(f.icone); f.em = q.em; sqls.push(env.DB.prepare('UPDATE mesa_frentes SET icone = ?, cor = ?, em = ? WHERE id = ?').bind(f.icone, f.cor, f.em, f.id)); }
    else if (!f) { const icone = iconeDe(nome) || iconeDe(titulos.get(q.conv)); f = { id: q.id, conv: q.conv, nome: q.nome || null, icone, cor: cor(icone), em: q.em }; tem.set(q.id, f); sqls.push(env.DB.prepare('INSERT INTO mesa_frentes (id, conv, nome, icone, cor, em) VALUES (?, ?, ?, ?, ?, ?) ON CONFLICT DO NOTHING').bind(f.id, f.conv, f.nome, f.icone, f.cor, f.em)); }
    else { const novo = !f.icone && (iconeDe(nome) || iconeDe(titulos.get(q.conv))); if (novo) { f.icone = novo; if (usados.has(chave(f))) f.cor = cor(novo); } if (novo || q.em > f.em + 36e5) { f.em = Math.max(f.em, q.em); sqls.push(env.DB.prepare('UPDATE mesa_frentes SET icone = ?, cor = ?, em = ? WHERE id = ?').bind(f.icone, f.cor, f.em, f.id)); } }
  }
  if (sqls.length) await env.DB.batch(sqls);
  return quero.map(q => tem.get(q.id)).map(f => ({ id: f.id, conversa: f.conv, nome: nomeDe(f), icone: f.icone, cor: f.cor, ...(f.icone ? {} : { letras: letras(nomeDe(f)) }) }));
}

/* ---------- o destaque ---------- */
const DESTAQUE = /[ \t]*\[\[\s*destaque\s*:([^\]\n]*)\]\][ \t]*/gi;
export const semDestaque = t => String(t ?? '').replace(DESTAQUE, '').replace(/\s+$/, '');
/** A linha [[destaque: ...]] de uma resposta: vale a primeira. */
export function lerDestaque(t) {
  const m = [...String(t ?? '').matchAll(DESTAQUE)][0]; if (!m) return null;
  const [alvo, ...resto] = m[1].split('|').map(linha), o = {}; for (const x of resto) { const k = x.match(/^(frente|nome|diz|quer|troca)\s*:\s*(.+)$/i); if (k) o[k[1].toLowerCase()] ??= /^troca$/i.test(k[1]) ? k[2] : limpa(k[2]); }
  return { alvo, frente: nomeDaFrente(o.frente || ''), nome: cortaTitulo(o.nome || '', 60), diz: cortaTitulo(o.diz || '', 90), quer: cortaTitulo(o.quer || '', 60), ...(o.troca ? { troca: o.troca } : {}) };
}
/** Só entra o que existe nesta conversa: arquivo dela (ou de um agente dela), peça dela, agente dela. O resto vai para o registro. */
export async function guardarDestaque(env, run, conv, d, agora = Date.now()) {
  if (!d) return null;
  const a = d.alvo, um = (sql, ...v) => env.DB.prepare(sql).bind(...v).first(), r = /^arq_/.test(a) ? await um('SELECT a.nome AS nome FROM hermes_arq a LEFT JOIN hermes_trabalhos t ON t.conv_id = a.conv_id WHERE a.id = ? AND COALESCE(t.pai, a.conv_id) = ?', a, conv)
    : /^pc_/.test(a) ? await um('SELECT titulo AS nome FROM mesa_pecas WHERE id = ? AND conv = ?', a, conv) : await um('SELECT titulo AS nome FROM hermes_trabalhos WHERE conv_id = ? AND pai = ?', a, conv);
  if (!r) { console.warn('mesa: destaque de algo que não é desta conversa', a.slice(0, 40)); return null; }
  const nome = d.nome || cortaTitulo(/^arq_/.test(a) ? nomeLimpo(r.nome) || r.nome.replace(/\.[A-Za-z0-9]{1,5}$/, '') : r.nome, 60), id = 'dq_' + hash(conv + '\n' + chao(nome)), frente = d.frente ? conv + ':' + chao(d.frente).replace(/[^a-z0-9]+/g, '-') : conv;
  const ja = d.troca && await um('SELECT 1 AS n FROM mesa_destaques WHERE run_id = ?', run);
  if (d.frente) await env.DB.prepare("INSERT INTO mesa_frentes (id, conv, nome, icone, cor, em) VALUES (?, ?, ?, '', '', 0) ON CONFLICT DO NOTHING").bind(frente, conv, d.frente).run(); // sem cor: o sinal é escolhido na próxima leitura
  await env.DB.prepare('INSERT INTO mesa_destaques (id, run_id, conv, frente, alvo, nome, diz, quer, estado, em) VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, NULL, ?9) ON CONFLICT(id) DO UPDATE SET run_id = excluded.run_id, frente = excluded.frente, alvo = excluded.alvo, nome = excluded.nome, diz = excluded.diz, quer = excluded.quer, estado = CASE WHEN run_id = excluded.run_id THEN estado END, em = excluded.em')
    .bind(id, run, conv, frente, a, nome, d.diz, d.quer, agora).run();
  // só fecha o que a linha aponta: uma frente pode ter mais de um aberto. Gravado de novo, não fecha outra vez o que ele reabriu
  if (d.troca && !ja) await env.DB.prepare(`UPDATE mesa_destaques SET estado = 'recolhido' WHERE conv = ?1 AND frente = ?2 AND id <> ?3 AND (alvo = ?4 OR id = ?4) AND estado IS NULL`).bind(conv, frente, id, d.troca).run();
  return id;
}
/** O que a Rami lê sobre isto. Curto: vai em toda conversa, e fica no cache. */
export const INSTRUCAO_DESTAQUE = 'Quando chegar algo que ele pediu para ver ou aprovar (imagem, prancha, página), ponha no fim da resposta uma linha [[destaque: ID | frente: até 16 letras | nome: o que é | diz: uma frase | quer: o que ele precisa dizer]]. ID é o arq_ do arquivo, já enviado nesta conversa. Sem quer, só informa. Se substitui um de antes, some | troca: arq_ dele. Ele já respondeu falando: `minha_vida.py destaque fechar <arq_...>` (`destaque listar` mostra os abertos). Um por resposta; trabalho terminado sem nada para ver não leva.';

/* ---------- o que vai a mais para quem pede v=2 ---------- */
const kv = async (env, k) => (await env.DB.prepare('SELECT v FROM kv WHERE k = ?').bind(k).first())?.v ?? null;
const poeKv = (env, k, v) => env.DB.prepare('INSERT INTO kv (k, v, at) VALUES (?, ?, ?) ON CONFLICT DO NOTHING').bind(k, String(v), Date.now()).run();
/** Quando a tela nova abriu pela primeira vez. O que é de antes já conta como visto, e só as perguntas dos 3 dias anteriores esperam por ele; daí em diante, sem prazo. */
async function estreia(env, agora) { const v = Number(await kv(env, 'mesa_estreia')); if (v) return v; await poeKv(env, 'mesa_estreia', agora); return Number(await kv(env, 'mesa_estreia')); }
/** Uma das telas novas (celular ou computador) já abriu: daí em diante há quem esconda as marcas dela. */
export const telaNovaAbriu = async env => !!await kv(env, 'mesa_estreia');
export const mesaJaAbriu = async env => !!await kv(env, 'mesa_aberta') || !!await env.DB.prepare('SELECT 1 AS n FROM mesa_telas LIMIT 1').first();
export const marcarAberta = env => poeKv(env, 'mesa_aberta', Date.now());

const POR_VOLTA = 6; // quantos .md e .html ele abre por volta, para ler o título: os outros ficam para a próxima
async function titulosDeDentro(env, pecas, marcas) {
  const l = pecas.filter(p => p.tipo === 'arquivo' && marcas.get(p.id)?.nome == null && [p.conteudo, ...(p.conteudo.arquivos || [])].some(a => /\.(md|html?)$/i.test(a.nome || ''))).slice(0, POR_VOLTA);
  for (const p of l) { let nome = ''; for (const a of p.conteudo.arquivos || [p.conteudo]) { if (nome || !/\.(md|html?)$/i.test(a.nome || '')) continue; const b = await env.ARQUIVOS?.get(a.arquivo, 'arrayBuffer').catch(() => null); if (b) nome = cortaTitulo(tituloDeDentro(a.nome, new TextDecoder().decode(b.slice(0, 60000)))); }
    marcas.set(p.id, { ...marcas.get(p.id), nome }); await env.DB.prepare('INSERT INTO mesa_marcas (id, nome, em) VALUES (?, ?, ?) ON CONFLICT(id) DO UPDATE SET nome = excluded.nome').bind(p.id, nome, Date.now()).run(); }
}
/** De quem é cada arquivo: do trabalho ou da resposta que o cita. */
const CITA = /\[\[arquivo:(arq_[a-z0-9]{20})\]\]/g;

/** o: o que listar() já montou. Devolve os acréscimos. */
export async function acrescimos(env, o, titulos, lugares, agora = Date.now()) {
  const desde = await estreia(env, agora), marcas = new Map((await rows(env, 'SELECT * FROM mesa_marcas')).map(m => [m.id, m]));
  await titulosDeDentro(env, o.pecas, marcas);
  // a última vez que ele falou em cada conversa: o que é de antes disso, ele leu
  const falou = new Map((await rows(env, `SELECT COALESCE(l.para, r.conv_id) AS conv, MAX(r.created) AS em FROM hermes_runs r LEFT JOIN porta_levadas l ON l.run_id = r.run_id WHERE r.conv_id NOT ${DE_AGENTE} AND COALESCE(r.texto, '') NOT LIKE '${MARCA_APP}%' GROUP BY 1`)).map(x => [x.conv, x.em]));
  const vista = (id, em, conv) => (marcas.get(id)?.vista || 0) >= em || em < desde || (falou.get(conv) || 0) > em;
  const trabalhos = await rows(env, 'SELECT conv_id, titulo, resultado FROM hermes_trabalhos WHERE criado > ?', agora - 30 * DIA), dono = new Map();
  for (const t of trabalhos) for (const m of String(t.resultado || '').matchAll(CITA)) if (!dono.has(m[1])) dono.set(m[1], { tipo: 'agente', id: t.conv_id, titulo: t.titulo });
  for (const f of o.falas) for (const m of f.resposta.matchAll(CITA)) if (!dono.has(m[1])) dono.set(m[1], { tipo: 'fala', id: f.run, titulo: '' });
  const inteiras = new Map(o.falas.map(f => [f.run, f.resposta]));

  const destaques = (await rows(env, 'SELECT * FROM mesa_destaques WHERE em > ? AND conv IN (SELECT id FROM hermes_conv) ORDER BY em', agora - 7 * DIA)).filter(d => titulos.has(d.conv)), frenteDoRun = new Map(destaques.map(d => [d.run_id, d.frente]));
  const nomes = new Map((await rows(env, 'SELECT id, nome FROM mesa_frentes WHERE nome IS NOT NULL')).map(f => [f.id, f.nome])), quero = new Map();
  const frente = (id, conv, em) => { const q = quero.get(id); if (!q) quero.set(id, { id, conv, nome: id === conv ? '' : nomes.get(id) || id.slice(conv.length + 1), em }); else q.em = Math.max(q.em, em); return id; };

  const falas = o.falas.map(f => ({ ...f, frente: frente(frenteDoRun.get(f.run) || f.conversa.id, f.conversa.id, f.em), titulo: tituloDaResposta(f.resposta), vista: vista('fl_' + f.run, f.em, f.conversa.id), ...(marcas.get('fl_' + f.run)?.guardada ? { guardada: true } : {}) }));
  const pecas = o.pecas.map(p => {
    const c = p.conteudo, l = c.arquivos || (c.arquivo ? [c] : []), de = l.map(a => dono.get(a.arquivo)).find(Boolean) || (p.origem.tipo === 'agente' && p.tipo !== 'agente' ? { tipo: 'agente', id: p.origem.id, titulo: trabalhos.find(t => t.conv_id === p.origem.id)?.titulo || '' } : null);
    const f = p.dono ? frente(p.dono.conversa, p.dono.conversa, p.em) : '', nomeF = p.dono ? nomeDaFrente(p.dono.titulo) : '';
    const nome = l.length ? marcas.get(p.id)?.nome || l.map(a => nomeLimpo(a.nome)).find(Boolean) || `${especie(l)}${de?.titulo ? ': ' + de.titulo : nomeF ? ' de ' + nomeF : ''}`
      : p.tipo === 'numero' && p.titulo === `${c.colunas?.[0]} e ${String(c.colunas?.[1] || '').toLowerCase()}`.slice(0, 60) && inteiras.get(p.run) ? 'Tabela: ' + tituloDaResposta(inteiras.get(p.run)) : p.titulo.endsWith('…') && p.tipo !== 'agente' ? tituloDaResposta(c.texto || inteiras.get(p.run) || p.titulo.slice(0, -1)) : p.titulo.replace(/…$/, '');
    return { ...p, nome: cortaTitulo(nome) || p.titulo, frente: f, vista: vista(p.id, p.em, p.dono?.conversa), ...(de ? { de: { tipo: de.tipo, id: de.id } } : {}) };
  });

  /* o que precisa dele */
  const pede = [];
  for (const p of pecas) if (p.estado === 'esperando_ele') { const x = (p.conteudo.pedidos || [])[0]; pede.push({ id: p.id, tipo: p.conteudo.opcoes ? 'duvida' : 'ok', em: p.em, frente: p.frente, conversa: p.dono?.conversa || '', pergunta: x ? cortaTitulo(x.motivo || x.comando || 'Posso continuar?', 160) : 'De qual assunto é?', texto: p.tipo === 'agente' ? `O agente “${p.nome}” espera isto para seguir.` : p.resumo, peca: p.id }); }
  const ultimas = await rows(env, `SELECT * FROM (SELECT r.run_id, COALESCE(l.para, r.conv_id) AS conv, r.created, r.fim, r.texto, COALESCE(i.texto, r.trecho) AS resposta, ROW_NUMBER() OVER (PARTITION BY COALESCE(l.para, r.conv_id) ORDER BY r.created DESC) AS n FROM hermes_runs r LEFT JOIN porta_levadas l ON l.run_id = r.run_id LEFT JOIN mesa_respostas i ON i.run_id = r.run_id
    WHERE r.created > ?1 AND r.conv_id NOT ${DE_AGENTE} AND NOT (l.run_id IS NOT NULL AND l.para IS NULL)) WHERE n = 1`, desde - 3 * DIA);
  for (const r of ultimas) { if (!r.fim || aberto(r.run_id) || !titulos.has(r.conv) || r.conv === env.oficina?.conversa() || marcas.get('fl_' + r.run_id)?.fora || destaques.some(d => d.run_id === r.run_id && d.quer)) continue; const pergunta = perguntaDe(r.resposta); if (!pergunta) continue;
    const t = tituloDaResposta(r.resposta); pede.push({ id: 'fl_' + r.run_id, tipo: 'pergunta', em: r.fim, frente: frente(frenteDoRun.get(r.run_id) || r.conv, r.conv, r.created), conversa: r.conv, pergunta, texto: chao(t).startsWith(chao(pergunta).slice(0, 30)) ? '' : t, fala: r.run_id }); }

  /* destaques, com a figura */
  const arqs = new Map((await rows(env, `SELECT id, nome, tipo, tamanho FROM hermes_arq WHERE id IN (SELECT alvo FROM mesa_destaques)`)).map(a => [a.id, a])), porId = new Map(pecas.map(p => [p.id, p]));
  const dq = destaques.filter(d => d.estado !== 'recolhido' && (!d.alvo.startsWith('arq_') || arqs.has(d.alvo))).map(d => { const a = arqs.get(d.alvo) || porId.get(d.alvo)?.conteudo; const x = { id: d.id, fala: d.run_id, conversa: d.conv, frente: frente(d.frente, d.conv, d.em), nome: d.nome, diz: d.diz, quer: d.quer, estado: d.estado || '', em: d.em, alvo: d.alvo, ...(a?.id || a?.arquivo ? { arquivo: { arquivo: a.id || a.arquivo, nome: a.nome, tipo: a.tipo, tamanho: a.tamanho } } : {}) };
    if (d.quer && !d.estado) pede.push({ id: d.id, tipo: 'destaque', em: d.em, frente: x.frente, conversa: d.conv, pergunta: `${d.nome}. ${d.quer}`, texto: d.diz }); return x; });
  pede.sort((a, b) => b.em - a.em || (a.id < b.id ? -1 : 1));
  return { pecas, falas, pede, destaques: dq, frentes: await frentes(env, [...quero.values()], titulos, agora) };
}

/** Limpeza: o que não existe mais não fica marcado. */
export const limparFrentes = (env, agora) => [
  env.DB.prepare("DELETE FROM mesa_marcas WHERE em < ?1 AND ((id LIKE 'pc\\_%' ESCAPE '\\' AND id NOT IN (SELECT id FROM mesa_pecas)) OR (id LIKE 'fl\\_%' ESCAPE '\\' AND substr(id, 4) NOT IN (SELECT run_id FROM hermes_runs)))").bind(agora - DIA),
  env.DB.prepare('DELETE FROM mesa_destaques WHERE conv NOT IN (SELECT id FROM hermes_conv)'), env.DB.prepare('DELETE FROM mesa_frentes WHERE conv NOT IN (SELECT id FROM hermes_conv)'),
];

/** POST /api/hermes/mesa/marcas { ids, vista | fora | guardada: true|false } e PATCH /mesa/destaques/:id { estado }. recolhido: ele já falou disso; some de todos os aparelhos, sem mensagem. */
export async function marcar(env, b, agora = Date.now()) {
  const ids = [...new Set((Array.isArray(b?.ids) ? b.ids : []).map(String))].filter(i => ID_FALA.test(i) || ID_PECA.test(i)).slice(0, 200), k = ['vista', 'fora', 'guardada'].find(x => typeof b?.[x] === 'boolean'); if (!ids.length || !k) throw erro(400, 'bad_request', 'Nada para marcar.');
  await env.DB.batch(ids.map(i => env.DB.prepare(`INSERT INTO mesa_marcas (id, ${k}, em) VALUES (?1, ?2, ?3) ON CONFLICT(id) DO UPDATE SET ${k} = excluded.${k}, em = excluded.em`).bind(i, b[k] ? agora : null, agora)));
  return { ok: true };
}
export async function responderDestaque(env, id, b) {
  const e = b?.estado; if (e !== null && !['aprovado', 'mudar', 'recolhido'].includes(e)) throw erro(400, 'bad_request', 'Resposta inválida.');
  const r = await env.DB.prepare('UPDATE mesa_destaques SET estado = ? WHERE id = ?').bind(e, id).run(); if (!r.meta?.changes) throw erro(404, 'not_found', 'Este destaque não existe mais.');
  return { ok: true };
}
/** Os que continuam na Mesa sem resposta, para a Rami fechar o que ele já respondeu falando. Sem quer, só informa. */
export async function destaquesAbertos(env, conv, agora = Date.now()) {
  const l = await rows(env, 'SELECT d.id, d.nome, d.quer, d.alvo, d.em, f.nome AS frente FROM mesa_destaques d LEFT JOIN mesa_frentes f ON f.id = d.frente WHERE d.conv = ? AND d.estado IS NULL AND d.em > ? ORDER BY d.em', conv, agora - 7 * DIA);
  return { destaques: l.map(d => ({ id: d.id, nome: d.nome, frente: d.frente || '', quer: d.quer, arquivo: d.alvo, em: new Date(d.em).toISOString() })) };
}
/** ids: o dq_ do destaque ou o arq_ que ele mostra. Só desta conversa, e só o que ainda estava aberto. Nenhuma mensagem sai. */
export async function fecharDestaques(env, conv, ids) {
  const quer = [...new Set((Array.isArray(ids) ? ids : []).map(String))].slice(0, 50); if (!quer.length) throw erro(400, 'bad_request', 'Diga quais destaques fechar.');
  const fechados = [], nao_achei = [];
  for (const i of quer) { const l = await rows(env, "UPDATE mesa_destaques SET estado = 'recolhido' WHERE conv = ?1 AND (id = ?2 OR alvo = ?2) AND estado IS NULL RETURNING id, nome", conv, i); if (l.length) fechados.push(...l); else nao_achei.push(i); }
  return { ok: true, fechados, nao_achei };
}
export const falaValida = i => ID_FALA.test(i), runValido = i => ID_RUN.test(i);
