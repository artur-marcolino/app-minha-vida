// Controle · a mão: o único programa do app que escreve no Hermes. O servidor do app fala com a internet; quem muda ajuste, pausa e reinicia é
// este aqui, num serviço à parte, que só escuta num arquivo de soquete e só entende os pedidos de ROTAS.
// (Hoje a separação é de código, não de sistema: o ProtectHome do servidor do app não vale neste Ubuntu. Ver docs/nativo/DADOS-CONTROLE.md, "Limites".)
//
//   app -> porta -> servidor do app -> soquete -> mão -> comando "hermes"
//
// Só faz o que está em ROTAS, só mexe em chave permitida (src/controle/catalogo.js e chaves.js, conferidas de novo aqui) e, na saída, troca por
// ••• qualquer valor de senha que exista no computador. Nasce no primeiro pedido e sai depois de 5 min parada, como o ditado.
// Fora do grupo de processos do Hermes: por isso consegue reiniciá-lo.
//   MV_CONTROLE_SOQUETE, MV_AMBIENTE, HERMES_HOME, HERMES_CMD, MV_CONTROLE_UNIDADE e MV_CONTROLE_PARADA trocam os caminhos e os tempos (bancada e testes)
import http from 'node:http';
import { spawn } from 'node:child_process';
import { chmodSync, existsSync, readFileSync, realpathSync, rmSync } from 'node:fs';
import { homedir } from 'node:os';
import { join } from 'node:path';
import { fileURLToPath, pathToFileURL } from 'node:url';
import { permitida } from '../../src/controle/chaves.js';
import { AJUSTES } from '../../src/controle/catalogo.js';
import { chaveDaMao } from './chave.mjs';

const LER = fileURLToPath(new URL('ler.py', import.meta.url)), FAZER = fileURLToPath(new URL('fazer.py', import.meta.url));
const PARADA = Number(process.env.MV_CONTROLE_PARADA) || 5 * 60e3, CASA = join(homedir(), '.hermes'), SERVICO = 'hermes-gateway';
const mesmo = (a, b) => JSON.stringify(a) === JSON.stringify(b) || (typeof a === 'number' && typeof b === 'number' && Math.abs(a - b) < 1e-9);
class Recusa extends Error { constructor(status, codigo, m) { super(m); this.status = status; this.codigo = codigo; } }

/** Os valores de senha que existem neste computador. Ficam só na memória, para nunca saírem numa resposta. */
export function senhasDoComputador({ casa, ambiente }) {
  const l = new Set(), le = f => { try { return readFileSync(f, 'utf8'); } catch { return ''; } };
  const NOME = /(KEY|TOKEN|SECRET|PASS|CREDENTIAL|COOKIE|PRIVATE|AUTH|DSN)/i, limpo = v => v.trim().replace(/^(["'])(.*)\1$/, '$2');
  for (const f of [join(casa, '.env'), ambiente, join(homedir(), '.hermes', '.env')]) for (const linha of le(f).split('\n')) {
    const m = linha.match(/^\s*(?:export\s+)?([A-Za-z_][A-Za-z0-9_]*)\s*=\s*(.*)$/); if (!m) continue;
    const v = limpo(m[2]);
    if ((NOME.test(m[1]) && v.length >= 8) || (v.length >= 24 && !/[\s/]/.test(v))) l.add(v);
  }
  const anda = v => { if (typeof v === 'string') { if (v.length >= 20 && !/\s/.test(v) && !/^(https?:|\/|~|\d{4}-\d\d-\d\dT)/.test(v)) l.add(v); } else if (v && typeof v === 'object') for (const x of Object.values(v)) anda(x); };
  for (const f of [join(casa, 'auth.json'), join(homedir(), '.claude', '.credentials.json')]) try { anda(JSON.parse(le(f) || 'null')); } catch { /* arquivo em outro formato */ }
  for (const m of le(join(casa, 'config.yaml')).matchAll(/^\s*[\w-]*(?:api_?key|token|secret|password|passphrase|authorization)[\w-]*:[ \t]*(\S.*)$/gim)) { const v = limpo(m[1]); if (v.length >= 8 && !/^(\$\{|true|false|null|\d+$)/.test(v)) l.add(v); }
  return [...l].sort((a, b) => b.length - a.length);
}
export const tapar = (texto, senhas) => senhas.reduce((t, s) => { for (const x of new Set([s, JSON.stringify(s).slice(1, -1), encodeURIComponent(s)])) if (t.includes(x)) t = t.split(x).join('•••'); return t; }, texto);

export function abrirMao({ soquete, casa, ambiente, hermes, unidade, codigo = join(homedir(), '.hermes', 'hermes-agent'), chave, copia = '', aoParar }) {
  // Bancada e teste usam outra pasta: aí o serviço de verdade não pode ser alvo, nem por esquecimento.
  if (unidade === SERVICO && casa !== CASA) throw new Error('a mão de outra pasta não pode cuidar do ' + SERVICO);
  const rodar = (cmd, args, { entrada = '', prazo = 60e3, limite = 8e6 } = {}) => new Promise(ok => {
    const p = spawn(cmd, args, { env: { ...process.env, HERMES_HOME: casa, NO_COLOR: '1' }, stdio: ['pipe', 'pipe', 'pipe'] });
    let saida = '', erro = ''; const t = setTimeout(() => p.kill('SIGKILL'), prazo);
    p.stdout.on('data', x => { if (saida.length < limite) saida += x; }); p.stderr.on('data', x => { if (erro.length < 1e5) erro += x; });
    p.on('error', e => { clearTimeout(t); ok({ codigo: -1, saida, erro: String(e.message) }); }); p.on('close', c => { clearTimeout(t); ok({ codigo: c ?? -1, saida, erro }); });
    p.stdin.on('error', () => {}); p.stdin.end(entrada);
  });
  // O leitor (ler.py) fica ligado junto com a mão: um pedido por vez, uma linha de resposta. Travou ou caiu: o próximo pedido liga outro.
  let leitor = null, filaLer = Promise.resolve();
  const ligarLeitor = async () => {
    const python = JSON.parse((await rodar(hermes, ['--print-runtime-command'])).saida)[0], p = spawn(python, ['-I', LER, codigo], { env: { ...process.env, HERMES_HOME: casa, NO_COLOR: '1' }, stdio: ['pipe', 'pipe', 'ignore'] });
    const eu = { p, espera: null }; let t = '';
    const acabou = () => { if (leitor === eu) leitor = null; eu.espera?.(null); };
    p.on('error', acabou); p.on('close', acabou); p.stdin.on('error', () => {}); p.stdout.setEncoding('utf8');
    p.stdout.on('data', x => { t += x; for (let i; (i = t.indexOf('\n')) >= 0; t = t.slice(i + 1)) { const l = t.slice(0, i), j = l.indexOf('\x1e'); if (j >= 0) eu.espera?.(l.slice(j + 1)); } });
    return eu;
  };
  const ler = (q, pedido = {}) => {
    const r = filaLer.then(async () => {
      try { leitor ??= await ligarLeitor(); } catch { throw new Recusa(502, 'hermes_error', 'O Hermes não deixou ler os ajustes.'); }
      const eu = leitor, t = setTimeout(() => eu.p.kill('SIGKILL'), 45e3), l = await new Promise(ok => { eu.espera = ok; eu.p.stdin.write(JSON.stringify({ ...pedido, q }) + '\n'); });
      clearTimeout(t); eu.espera = null; const o = l && JSON.parse(l);
      if (!o || o.falhou) { if (o) console.error('leitor', q, o.falhou); throw new Recusa(502, 'hermes_error', 'O Hermes não deixou ler os ajustes.'); }
      return o;
    });
    filaLer = r.catch(() => {}); return r;
  };
  const texto = v => (typeof v === 'string' ? v : JSON.stringify(v));
  const gravar = async (k, v) => {
    const r = await rodar(hermes, v === null ? ['config', 'unset', k] : ['config', 'set', '--', k, texto(v)]);
    if (r.codigo !== 0 && !(v === null && /not set/i.test(r.erro + r.saida))) throw new Recusa(502, 'hermes_recusou', 'O Hermes não aceitou a mudança.');
  };
  let fila = Promise.resolve(); // uma mudança por vez: o arquivo é um só
  const vez = f => { const r = fila.then(f); fila = r.catch(() => {}); return r; };

  /** Grava, relê e, se não ficou como pedido, devolve tudo ao que era. lido: a leitura inteira já com a mudança, para o app não precisar de outra. */
  const mudar = (mudancas, pedidas = []) => vez(async () => {
    if (!Array.isArray(mudancas) || !mudancas.length || mudancas.length > 6) throw new Recusa(400, 'bad_request', 'Mudança inválida.');
    for (const [k] of mudancas) if (!permitida(k)) throw new Recusa(403, 'chave_proibida', `A chave ${String(k).slice(0, 80)} não pode ser mudada pelo app.`);
    const chaves = mudancas.map(m => m[0]), antes = (await ler('config', { chaves })).valores, feitas = [];
    const voltar = async () => { for (const k of feitas.reverse()) await gravar(k, antes[k].gravado ? antes[k].v : null).catch(() => {}); };
    try {
      for (const [k, v] of mudancas) { feitas.push(k); await gravar(k, v); }
      const lido = await ler('config', { chaves: [...new Set([...chaves, ...pedidas])] }), depois = lido.valores;
      for (const [k, v] of mudancas) if (v === null ? depois[k].gravado : !mesmo(depois[k].v, v)) throw new Recusa(502, 'nao_gravou', 'O Hermes disse que gravou, mas o valor não ficou. Deixei como estava.');
      return { antes: Object.fromEntries(chaves.map(k => [k, antes[k]])), depois: Object.fromEntries(chaves.map(k => [k, depois[k]])), lido };
    } catch (e) { await voltar(); throw e; }
  });
  const ferramenta = (nome, ligar) => vez(async () => {
    if (AJUSTES.get('fer.' + nome)?.ferramenta !== nome || typeof ligar !== 'boolean') throw new Recusa(400, 'bad_request', 'Ferramenta inválida.');
    const tem = async () => (await ler('config', {})).ferramentas.includes(nome), era = await tem();
    if (era !== ligar) await rodar(hermes, ['tools', ligar ? 'enable' : 'disable', nome, '--platform', 'api_server']);
    if (await tem() !== ligar) throw new Recusa(502, 'nao_gravou', 'O Hermes não mudou essa ferramenta.');
    return { antes: era, depois: ligar };
  });

  /* ---------- reinício ----------
     "hermes gateway restart" se recusa se alguém estiver trabalhando; com --yes ele espera a folga em vez de cortar. Quem decide a hora é o servidor do app;
     aqui só se executa. Agora = systemctl restart: o Hermes tem 1 min para fechar o que está no meio e volta sozinho. */
  let reinicio = null;
  const pidDe = () => { try { return JSON.parse(readFileSync(join(casa, 'gateway.pid'), 'utf8')).pid; } catch { return null; } };
  const reiniciar = agora => {
    if (!unidade) throw new Recusa(409, 'sem_servico', 'Esta mão não cuida de nenhum serviço.');
    if (reinicio?.fase === 'reiniciando') return reinicio;
    reinicio = { fase: 'reiniciando', em: Date.now(), agora: !!agora, pid: pidDe() };
    const eu = reinicio;
    (async () => {
      const r = await (agora ? rodar('systemctl', ['--user', 'restart', unidade + '.service'], { prazo: 180e3 }) : rodar(hermes, ['gateway', 'restart'], { prazo: 300e3 }));
      if (!agora && r.codigo !== 0 && /Refusing to restart/i.test(r.saida + r.erro)) return Object.assign(eu, { fase: 'ocupado', fim: Date.now() });
      for (let i = 0; i < 240; i++) { const p = pidDe(); if (p && p !== eu.pid && existsSync(`/proc/${p}`)) return Object.assign(eu, { fase: 'voltou', fim: Date.now(), novo: p }); await new Promise(x => setTimeout(x, 500)); }
      Object.assign(eu, { fase: 'falhou', fim: Date.now(), codigo: r.codigo });
    })().catch(() => Object.assign(eu, { fase: 'falhou', fim: Date.now() }));
    return eu;
  };

  /** Memória, pedidos, skills, textos e chaves: fazer.py, com as funções do próprio Hermes. Uma escrita por vez, na mesma fila dos ajustes. */
  const NOME = /^[\w:.-]{1,120}$/, curto = (v, n) => { if (typeof v !== 'string' || !v.trim() || v.length > n) throw new Recusa(400, 'bad_request', 'Texto vazio ou grande demais.'); return v; }, nome = v => { if (typeof v !== 'string' || !NOME.test(v)) throw new Recusa(400, 'bad_request', 'Nome inválido.'); return v; };
  const fazer = (q, pedido) => vez(async () => {
    const python = JSON.parse((await rodar(hermes, ['--print-runtime-command'])).saida)[0], r = await rodar(python, ['-I', FAZER, codigo], { entrada: JSON.stringify({ ...pedido, q }), prazo: 60e3 });
    let o = null; try { o = JSON.parse(r.saida.slice(r.saida.lastIndexOf('\x1e') + 1)); } catch { /* não respondeu */ }
    if (o?.nao) throw new Recusa(409, 'hermes_recusou', o.nao);
    if (!o || o.falhou) { console.error('fazer', q, o?.falhou || r.codigo); throw new Recusa(502, 'hermes_error', 'O Hermes não aceitou a mudança.'); }
    return o;
  });
  /** Programa ligado (MCP) ou complemento (plugin): só liga e desliga o que já está instalado, e relê. */
  const conexao = (grupo, qual, ligar) => vez(async () => {
    if (!['programas', 'complementos'].includes(grupo) || typeof ligar !== 'boolean') throw new Recusa(400, 'bad_request', 'Conexão inválida.');
    const tem = async () => (await ler('conexoes'))[grupo].find(x => x.nome === qual), era = await tem(); if (!era) throw new Recusa(404, 'not_found', 'Isso não está instalado.');
    if (era.ligado !== ligar) await rodar(hermes, [grupo === 'programas' ? 'mcp' : 'plugins', ligar ? 'enable' : 'disable', nome(qual)]);
    if ((await tem())?.ligado !== ligar) throw new Recusa(502, 'nao_gravou', 'O Hermes não mudou essa conexão.');
    return { antes: era.ligado, depois: ligar };
  });
  let fazendoCopia = null;
  const copiar = () => {
    if (!copia) throw new Recusa(409, 'sem_copia', 'A cópia não está ligada neste computador.');
    if (fazendoCopia?.fase === 'copiando') return fazendoCopia;
    const eu = fazendoCopia = { fase: 'copiando', em: Date.now() };
    rodar('systemctl', ['--user', 'start', copia], { prazo: 20 * 60e3 }).then(r => Object.assign(eu, { fase: r.codigo === 0 ? 'pronta' : 'falhou', fim: Date.now() }));
    return eu;
  };
  let usoGuardado = null, versaoGuardada = null, segurancaGuardada = null;
  const ROTAS = {
    'GET /config': q => ler('config', { chaves: (q.get('chaves') || '').split(',').filter(Boolean).slice(0, 400), esquema: q.get('esquema') === '1' }),
    'POST /config': (q, b) => mudar(b.mudancas, Array.isArray(b.chaves) ? b.chaves.slice(0, 400).map(String) : []),
    'POST /ferramenta': (q, b) => ferramenta(String(b.nome || ''), b.ligar),
    'GET /skills': () => ler('skills'),
    'GET /skill': async q => { const r = await ler('skill', { nome: String(q.get('nome') || '').slice(0, 120) }); if (r.erro) throw new Recusa(404, 'not_found', 'Skill não encontrada.'); return r; },
    'GET /memoria': () => ler('memoria'),
    'GET /conexoes': () => ler('conexoes'),
    'GET /uso': async () => { if (!usoGuardado || Date.now() - usoGuardado.em > 10 * 60e3) usoGuardado = { em: Date.now(), ...(await ler('uso', { dias: 7 })) }; return usoGuardado; },
    'GET /registros': q => ler('registros', { qual: q.get('qual') || 'agente', linhas: Number(q.get('linhas')) || 100, nivel: ['ERROR', 'WARNING', 'INFO'].includes(q.get('nivel')) ? q.get('nivel') : '', busca: (q.get('busca') || '').slice(0, 80) }),
    'GET /vezes': q => ler('vezes', { id: nome(q.get('id')) }),
    'POST /memoria': (q, b) => { if (!['voce', 'trabalho'].includes(b.onde) || !['por', 'trocar', 'tirar'].includes(b.acao)) throw new Recusa(400, 'bad_request', 'Anotação inválida.'); return fazer('memoria', { onde: b.onde, acao: b.acao, ...(b.acao === 'tirar' ? {} : { texto: curto(b.texto, 4000) }), ...(b.acao === 'por' ? {} : { era: curto(b.era, 8000) }) }); },
    'POST /pedido': (q, b) => { if (!['memory', 'skills'].includes(b.area) || typeof b.sim !== 'boolean') throw new Recusa(400, 'bad_request', 'Resposta inválida.'); return fazer('pedido', { area: b.area, id: nome(b.id), sim: b.sim }); },
    'POST /skill': (q, b) => fazer('skill', { nome: nome(b.nome), texto: curto(b.texto, 9e4), era: typeof b.era === 'string' ? b.era : null }),
    'POST /fixar': (q, b) => fazer('fixar', { nome: nome(b.nome), fixar: b.fixar === true }),
    'POST /jeito': (q, b) => fazer('jeito', { texto: curto(b.texto, 3e4), era: typeof b.era === 'string' ? b.era : null }),
    // a chave da porta do app e o que não é senha ficam de fora: trocar por aqui derrubaria a conversa
    'POST /chave': (q, b) => { if (!/(KEY|TOKEN)$/.test(nome(b.nome)) || /^API_SERVER_/.test(b.nome) || typeof b.valor !== 'string' || !/^[\x21-\x7e]{8,600}$/.test(b.valor)) throw new Recusa(400, 'bad_request', 'Essa chave não serve. Confira se colou inteira.'); return fazer('chave', { nome: b.nome, valor: b.valor }); },
    'POST /conexao': (q, b) => conexao(b.grupo, String(b.nome || ''), b.ligar),
    'POST /copiar': () => copiar(),
    'GET /copia': () => fazendoCopia || { fase: 'nenhuma' },
    'GET /seguranca': async () => {
      if (!segurancaGuardada || Date.now() - segurancaGuardada.em > 3600e3) { const r = await rodar(hermes, ['security', 'audit', '--json', '--fail-on', 'critical'], { prazo: 150e3 }); let o = null; try { o = JSON.parse(r.saida); } catch { throw new Recusa(502, 'hermes_error', 'A checagem não respondeu. Ela precisa de internet.'); } segurancaGuardada = { em: Date.now(), resultado: o }; }
      return segurancaGuardada;
    },
    'GET /relogios': async () => {
      const r = await rodar('systemctl', ['--user', 'list-timers', '--all', '--output=json', 'minha-vida-*'], { prazo: 8e3 }); let l = []; try { l = JSON.parse(r.saida); } catch { /* sem systemd */ }
      return { relogios: l.map(x => ({ nome: String(x.unit || '').replace(/\.timer$/, ''), proximo: x.next ? Math.round(x.next / 1000) : null, ultimo: x.last ? Math.round(x.last / 1000) : null })) };
    },
    'GET /versao': async () => {
      if (!versaoGuardada || Date.now() - versaoGuardada.em > 6 * 3600e3) { const [v, n] = await Promise.all([rodar(hermes, ['--version'], { prazo: 20e3 }), rodar(hermes, ['update', '--check'], { prazo: 40e3 })]); versaoGuardada = { em: Date.now(), versao: v.saida.match(/v(\d+\.\d+\.\d+)/)?.[1] || '', nova: /update available|behind|new version/i.test(n.saida + n.erro) ? (n.saida + n.erro).match(/v?(\d+\.\d+\.\d+)(?![\s\S]*\d+\.\d+\.\d+)/)?.[1] || true : null }; }
      return versaoGuardada;
    },
    'GET /diagnostico': async () => { const r = await rodar(hermes, ['doctor'], { prazo: 90e3 }); return { texto: (r.saida + r.erro).replace(/\x1b\[[0-9;]*m/g, '').slice(0, 20000), ok: r.codigo === 0 }; },
    'POST /testar': async (q, b) => {
      const c = String(b.comando || '').slice(0, 2000); if (!c.trim()) throw new Recusa(400, 'bad_request', 'Escreva o comando.');
      const r = await rodar(hermes, ['approvals', 'test', '--json', '--', c], { prazo: 20e3 }); let o = null; try { o = JSON.parse(r.saida); } catch { /* versão sem --json */ }
      return { comando: c, resultado: o, texto: (r.saida || r.erro).replace(/\x1b\[[0-9;]*m/g, '').slice(0, 4000) };
    },
    'POST /pausa': async (q, b) => { const r = await rodar(hermes, ['pause', '--reason', String(b.motivo || 'Pausado pelo app Minha Vida').slice(0, 200)]); if (!existsSync(join(casa, 'ESTOP'))) throw new Recusa(502, 'hermes_error', 'O Hermes não pausou.'); return { pausado: true, codigo: r.codigo }; },
    'POST /retomar': async () => { await rodar(hermes, ['resume']); if (existsSync(join(casa, 'ESTOP'))) throw new Recusa(502, 'hermes_error', 'A pausa não saiu.'); return { pausado: false }; },
    'POST /reiniciar': (q, b) => reiniciar(b.agora === true),
    'GET /reinicio': () => reinicio || { fase: 'nenhum' },
  };

  let ultimo = Date.now(), abertos = 0;
  const servidor = http.createServer(async (req, res) => {
    abertos++; ultimo = Date.now();
    let status = 200, corpo;
    try {
      if (req.headers['x-mv-mao'] !== chave) throw new Recusa(401, 'unauthorized', 'Quem fala comigo é o servidor do app.');
      const url = new URL(req.url, 'http://mao'), rota = ROTAS[`${req.method} ${url.pathname}`];
      if (!rota) throw new Recusa(404, 'not_found', 'Rota desconhecida.');
      let t = ''; for await (const x of req) { t += x; if (t.length > 1e5) throw new Recusa(413, 'too_large', 'Grande demais.'); }
      corpo = await rota(url.searchParams, t ? JSON.parse(t) : {});
    } catch (e) { status = e.status || 500; corpo = { error: { code: e.codigo || 'server_error', message: e.status ? e.message : 'A mão falhou.' } }; if (!e.status) console.error('mão', req.method, String(req.url).split('?')[0], e.name); }
    const saida = tapar(JSON.stringify(corpo), senhasDoComputador({ casa, ambiente }));
    res.writeHead(status, { 'content-type': 'application/json; charset=utf-8' }); res.end(saida); abertos--; ultimo = Date.now();
  });
  if (soquete) { rmSync(soquete, { force: true }); servidor.listen(soquete, () => chmodSync(soquete, 0o600)); } else servidor.listen({ fd: 3 }); // fd 3: o soquete que o systemd já abriu
  const vigia = aoParar && setInterval(() => { if (!abertos && reinicio?.fase !== 'reiniciando' && Date.now() - ultimo > PARADA) { clearInterval(vigia); servidor.close(); leitor?.p.kill(); aoParar(); } }, Math.min(15e3, PARADA));
  return { servidor, ROTAS, fechar: () => { clearInterval(vigia); leitor?.p.kill(); servidor.close(); servidor.closeAllConnections(); } };
}

if (process.argv[1] && import.meta.url === pathToFileURL(realpathSync(process.argv[1])).href) {
  const ambiente = process.env.MV_AMBIENTE || join(homedir(), 'servidor', 'minha-vida', 'ambiente.env');
  abrirMao({ soquete: process.env.MV_CONTROLE_SOQUETE || '', casa: process.env.HERMES_HOME || join(homedir(), '.hermes'), ambiente, hermes: process.env.HERMES_CMD || join(homedir(), '.local', 'bin', 'hermes'),
    unidade: process.env.MV_CONTROLE_UNIDADE ?? (process.env.HERMES_HOME ? '' : SERVICO), chave: chaveDaMao(readFileSync(ambiente, 'utf8')), copia: process.env.HERMES_HOME ? '' : 'minha-vida-backup.service', aoParar: () => process.exit(0) });
}
