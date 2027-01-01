// Gera android/desktop/src/test/resources/mesa-pc.json: o conteúdo inventado da maquete aprovada do computador, no formato que o servidor manda (src/pecas.js, tela=bancada).
// Uso: node tools/cena-da-maquete.mjs. Horas em minutos a partir da meia-noite de hoje; quem lê soma.
import { readFileSync, writeFileSync } from 'node:fs'; import { homedir } from 'node:os';
import { resultadoCurto } from '../src/assunto.js'; import { tituloDaResposta } from '../src/frentes.js';
const D = homedir() + '/Documentos/maquetes-minha-vida/mesa-pc/fonte/', le = f => readFileSync(D + f, 'utf8');
const { FRENTES, F, P, TAB, TRAB, ESPERA, CENAS, ORDEM, TABF } = new Function(le('frentes.js') + le('dados-celular.js') + le('dados.js') + ';return {FRENTES,F,P,TAB,TRAB,ESPERA,CENAS,ORDEM,TABF}')();
const IC = { coins: 'coins', 'device-mobile': 'deviceMobile', desktop: 'desktop', sword: 'gameController', 'house-line': 'house', 'map-pin': 'mapPin', 'graduation-cap': 'bookOpen' };
const em = x => { const [h, m] = (x.q || '14:20').split(':').map(Number); return h * 60 + m - 1440 * (x.d === 'Ontem' ? 1 : !x.d || x.d === 'Hoje' ? 0 : 2); };
const conv = (x, k = x.a) => x.cv || FRENTES[k].conv || k, dono = x => ({ conversa: conv(x), titulo: x.cv ? x.as || FRENTES[x.a].conversa : FRENTES[x.a].conversa });
const tab = t => [t.col, t.col.map(() => '---'), ...t.lin].map(l => '| ' + l.join(' | ') + ' |').join('\n');
const md = f => [f.l, ...(f.c || []).map(x => typeof x === 'string' ? x : Array.isArray(x) ? x.map(y => '- ' + y).join('\n') : x.fr ? `## ${FRENTES[x.fr].n}\n\n${x.x.join('\n\n')}` : x.t ? tab(TABF[x.t]) : x.q)].join('\n\n');
const quantas = {}; for (const i of ORDEM) { const c = conv(F[i]); quantas[c] = (quantas[c] || 0) + 1; }
const falas = Object.fromEntries(Object.entries(F).map(([i, f]) => { const r = md(f), d = dono(f); return [i, { run: i, conversa: { id: d.conversa, titulo: d.titulo }, em: em(f), texto: f.eu, resposta: r, andando: false, titulo: tituloDaResposta(r), frente: f.a, vista: true, assunto: f.as, curto: resultadoCurto(r), ao_todo: quantas[conv(f)] || 1 }]; }));
const MIME = { 'file-text': ['text/markdown', 'md'], columns: ['text/csv', 'csv'], image: ['image/png', 'png'], headphones: ['audio/mpeg', 'mp3'], 'film-slate': ['video/mp4', 'mp4'] };
const peca = (id, tipo, p, estado, resumo, conteudo, acoes = ['abrir'], vista = !p.n) => ({ id: 'pc_' + id, tipo, titulo: p.t, nome: p.t, resumo, dono: dono(p), estado, origem: { tipo: 'fala', id }, aparelho: null, conteudo, acoes, em: em(p), versao: 1, frente: p.a, vista });
const pecas = Object.fromEntries(Object.entries(P).map(([i, p]) => { let x;
  if (p.g === 'agente') x = peca(i, 'agente', p, p.falhou ? 'nao_deu' : 'pronta', p.conc, { agente: 'ag_' + i, estado: p.falhou ? 'falhou' : 'concluido', cor: p.cor, oficio: p.of, texto: [p.conc, ...p.c].join('\n\n') });
  else if (p.g === 'agenda') x = peca(i, p.k === 'check-circle' ? 'tarefa' : 'compromisso', p, 'pronta', p.conc, { mod: 'gcal', item: 'x' + i, dia: '', hora: '', feita: false });
  else if (p.tab) x = peca(i, 'numero', p, 'pronta', `${TAB[p.tab].lin.length} linhas, total ${TAB[p.tab].lin.reduce((a, l) => a + l[1], 0)}`, { colunas: TAB[p.tab].col, linhas: TAB[p.tab].lin.map(l => l.map(String)) });
  else { const [tipo, ext] = MIME[p.k], um = (k, n) => ({ arquivo: 'arq_' + k, nome: n + '.' + ext, tipo, tamanho: 4200 }), l = p.im ? p.im.map(([k, n]) => um(k, n)) : [um(p.k === 'image' ? 'dep' : i, p.t)]; x = peca(i, 'arquivo', p, 'pronta', p.conc, l.length > 1 ? { ...l[0], arquivos: l } : { ...l[0], ...(p.k === 'file-text' ? { texto: p.conc } : {}) }); }
  return [i, x]; }));
const trab = Object.fromEntries(Object.entries(TRAB).map(([i, t]) => { const m = t.p.match(/^Passo (\d+) de (\d+): (.*)$/), item = m ? m[3][0].toUpperCase() + m[3].slice(1) : t.p; return [i, peca(i, 'agente', { ...t, q: `14:${20 - +i[1]}` }, 'fazendo', 'Trabalhando', { agente: 'ag_' + i, estado: 'rodando', cor: t.cor, oficio: t.of, passo: m ? +m[1] : 0, de: m ? +m[2] : 0, item }, ['abrir', 'parar'], true)]; }));
const espera = {}, pedidos = {}, destaques = {}; let n = 0; for (const [i, e] of Object.entries(ESPERA)) { const c = conv(e), em0 = 800 - ++n;
  if (e.dest) { destaques[i] = { id: i, fala: '', conversa: c, frente: e.a, nome: e.frase, diz: e.diz, quer: e.quer, estado: '', em: 860, alvo: 'arq_' + e.img, arquivo: { arquivo: 'arq_' + e.img, nome: e.frase + '.webp', tipo: 'image/webp', tamanho: 9000 } }; espera[i] = { id: i, tipo: 'destaque', em: 860, frente: e.a, conversa: c, pergunta: e.perg, texto: e.txt }; }
  else if (e.tipo === 'ok') { const m = e.perg.replace(/^Posso /, '').replace(/\?$/, ''); pedidos[i] = peca('p' + i, 'agente', { a: e.a, t: 'Pedido de ' + FRENTES[e.a].n, q: '13:00' }, 'esperando_ele', 'Pede o seu OK', { agente: 'ag_p' + i, estado: 'rodando', cor: 'mostarda', oficio: 'chave', run: 'run_' + i, pedidos: [{ id: 'ok_' + i, comando: '', motivo: m[0].toUpperCase() + m.slice(1) }] }, ['responder'], true); espera[i] = { id: 'pc_p' + i, tipo: 'ok', em: em0, frente: e.a, conversa: c, pergunta: e.perg, texto: e.txt, peca: 'pc_p' + i }; }
  else espera[i] = { id: 'q_' + i, tipo: 'pergunta', em: em0, frente: e.a, conversa: c, pergunta: e.perg, texto: e.txt }; }
const frentes = Object.entries(FRENTES).map(([id, f]) => ({ id, conversa: f.conv || id, nome: f.n, icone: IC[f.ic] || '', cor: f.cor, letras: f.n.slice(0, 2).toUpperCase() }));
const cenas = Object.fromEntries(Object.entries(CENAS).filter(([k]) => k !== 'hoje').map(([k, c]) => [k, { falas: c.falas, novas: c.novas, espera: c.espera, trab: c.trab, mesa: c.mesa, chega: c.chega || [], nada: !!c.nada, np: !!c.np }]));
writeFileSync(new URL('../android/desktop/src/test/resources/mesa-pc.json', import.meta.url), JSON.stringify({ frentes, falas, pecas, trab, pedidos, espera, destaques, cenas }));
console.log(Object.keys(falas).length + ' respostas, ' + (Object.keys(pecas).length + Object.keys(trab).length) + ' peças');
