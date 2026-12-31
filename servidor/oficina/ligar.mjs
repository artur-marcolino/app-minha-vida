// O que a oficina pode fazer no mundo, e só isto: ler os arquivos da rodada, falar com a Rami na conversa dela, abrir, corrigir e parar o agente que prepara, negar o que ele pedir, e conferir a entrega.
// Não há ação de publicar, de pagar, de mandar para fora, de aprovar um pedido, nem de responder pela Rami ou por ele.
import { execFile } from 'node:child_process';
import { createHash } from 'node:crypto';
import { closeSync, constants, fstatSync, lstatSync, openSync, readFileSync, readdirSync, realpathSync } from 'node:fs';
import { homedir } from 'node:os';
import { join, relative, sep } from 'node:path';
import { HttpError } from '../../src/http.js';
import { paraOficina, tocarFila } from '../../src/hermes.js';
import { seguraAgentes } from '../../src/controle/estado.js';
import { umaRami } from '../../src/una.js';
import { criarOficina } from './crivo.mjs';
import { julgarDiff, lerDiff } from './regras.mjs';

const MAX_ARQUIVO = 4 << 20;
const DA_PROPRIA = /(^|\/)((regras|crivo|ligar|registro|candidatas|sinais|oficina)\.mjs|(gaiola|oficina)\.sh|[^/]*(oficina|crivo)[^/]*\.(sql|service|timer|test\.\w+))$/i;
/** Código ou programa que mexe na oficina por dentro, mesmo sem tocar nos arquivos dela: as tabelas, os gatilhos, o relógio. Texto (.md) pode falar dela à vontade. */
const FALA_DELA = /(?<!plantao\/)\boficina\b|\boficina_[a-z]|(ligar|para|criar)Oficina|DA_OFICINA|sqlite_master|writable_schema/i, E_TEXTO = /\.(md|txt)$/i;
const DO_APP = /\.(m?[jt]s|kts?|sql|css|html|py|json)$/i;
/** Lê um arquivo comum e pequeno, sem seguir atalho. */
function ler(arq) {
  const fd = openSync(arq, constants.O_RDONLY | constants.O_NOFOLLOW);
  try { const s = fstatSync(fd); if (!s.isFile() || s.size > MAX_ARQUIVO) throw new Error('arquivo grande demais ou que não é arquivo'); return readFileSync(fd); } finally { closeSync(fd); }
}

/** Confere uma entrega e devolve a marca dela: o commit inteiro, ou a soma de todos os arquivos da pasta. É a marca que passa pelo crivo; mudou um byte, é outra. */
export function conferente({ git, entregas, noAr }) {
  const mexeNela = n => new Error(`${n.length > 1 ? 'estes arquivos mexem' : 'este arquivo mexe'} na própria oficina, ou fala dela no código, e isso só o Artur muda: ${n.slice(0, 12).join(', ')}${n.length > 12 ? ` e mais ${n.length - 12}` : ''}. Tire essa parte`);
  const ponta = async r => (await git(['rev-parse', '--verify', '--quiet', `refs/heads/${r}^{commit}`]).catch(e => { if (e.saiu === 1) return ''; throw e; })).trim(); // '' = não existe; outro erro é do git, e se tenta de novo
  async function ramo({ ramo: r, commit }, plano) {
    if (!/^[A-Za-z0-9][\w./-]{0,99}$/.test(r) || r.includes('..') || /^(nativo|main|master)$/.test(r)) throw new Error('o trabalho tem de estar num ramo só dele');
    const base = noAr(); if (!/^[0-9a-f]{7,40}$/.test(base)) throw new Error('não sei que versão está no ar');
    const p = await ponta(r); if (!p) throw new Error(`não achei o ramo ${r}`);
    if (!p.startsWith(commit)) throw new Error(`o ramo ${r} está em ${p.slice(0, 10)}, e não em ${commit}`);
    // o que está no ar pode ter andado enquanto o agente trabalhava: vale o que o ramo tem a mais, desde o ponto em que saiu
    const de = (await git(['merge-base', base, p]).catch(e => { if (e.saiu === 1) throw new Error('o ramo não vem do código que está no ar'); throw e; })).trim();
    const m = lerDiff(await git(['diff', '--raw', '--numstat', '-z', '--no-renames', '--abbrev=40', de, p])); if (!m.length) throw new Error('o ramo não tem mudança nenhuma');
    const novas = (await git(['diff', '--no-renames', '--no-color', '--no-ext-diff', '--text', '-U0', de, p, '--', '.', ':(exclude,icase)*.md', ':(exclude,icase)*.txt', ':(exclude)servidor/oficina'])).split('\n'); let arq = ''; // as que tocam em servidor/oficina já são "nunca" pelo caminho
    let dentroDele = false; const falam = new Set(); for (const x of novas) { if (x.startsWith('diff --git ')) { dentroDele = false; arq = x.split(' b/').at(-1); } else if (x.startsWith('@@')) dentroDele = true; else if (dentroDele && FALA_DELA.test(x)) falam.add(arq); } // apagar uma trava também conta
    if (falam.size) throw mexeNela([...falam]);
    const ditos = (plano.arquivos || []).map(a => a.caminho ?? a).filter(a => !a.endsWith('/')), j = julgarDiff(m, ditos.length === (plano.arquivos || []).length ? ditos : []);
    return { marca: p, classe: j.classe, motivos: j.motivos, mudou: m.map(x => `${x.caminho} (${x.estado === 'A' ? 'novo' : x.estado === 'D' ? 'apagado' : 'mudou'}, +${x.mais ?? '?'} -${x.menos ?? '?'})`), onde: `ramo ${r}, commit ${p.slice(0, 10)}, sobre ${de.slice(0, 10)}; para ver: git -C ~/Documentos/app-minha-vida-nativo diff ${de.slice(0, 10)} ${p.slice(0, 10)}${base.startsWith(de) || de.startsWith(base) ? '' : ` (no ar agora: ${base.slice(0, 10)})`}` };
  }
  function soma({ pasta: p }) {
    const raiz = realpathSync(entregas), d = realpathSync(p); if (lstatSync(p).isSymbolicLink() || !d.startsWith(raiz + sep)) throw new Error(`a pasta tem de ficar dentro de ${entregas}`);
    let peso = 0; const l = [], anda = x => { for (const e of readdirSync(x, { withFileTypes: true })) { const f = join(x, e.name); if (e.isDirectory()) anda(f); else if (e.isFile()) l.push(f); else throw new Error('a pasta tem um atalho'); if (l.length > 200) throw new Error('arquivos demais na pasta'); if ((peso += lstatSync(f).size) > 20 << 20) throw new Error('a pasta passa de 20 MB'); } };
    anda(d); if (!l.length) throw new Error('a pasta está vazia'); l.sort(); const h = createHash('sha256'), tem = [];
    for (const f of l) { const c = ler(f), n = relative(d, f); h.update(`${n}\0${c.length}\0`).update(c); tem.push({ n, c }); }
    return { d, tem, marca: 'pasta:' + h.digest('hex') };
  }
  /** A pasta é para o que mora fora do repositório. Código do app nela escaparia do julgamento arquivo por arquivo: tem de vir num ramo. */
  async function pasta(o) {
    const { d, tem, marca } = soma(o), doApp = new Set((await git(['ls-tree', '-r', '--name-only', '-z', noAr()])).split('\0')), nomes = new Set([...doApp].filter(f => DO_APP.test(f)).map(f => f.split('/').at(-1).toLowerCase()));
    const propria = tem.find(({ n }) => DA_PROPRIA.test(n));
    // o fim de cada caminho, com pasta ("x/servidor/a.js" também é o servidor/a.js do app), o arquivo solto com nome de um do app, e o remendo pronto para aplicar
    const dentro = !propria && tem.find(({ n }) => { const p = n.split('/'); return /\.(patch|diff)$/i.test(n) || nomes.has(p.at(-1).toLowerCase()) || p.some((_, i) => i < p.length - 1 && doApp.has(p.slice(i).join('/'))); }); if (dentro) throw new Error(`${dentro.n} é código do app: entregue num ramo, e não numa pasta`);
    const fala = propria ? [] : tem.filter(({ n, c }) => !E_TEXTO.test(n) && FALA_DELA.test(c.toString('utf8'))); if (fala.length) throw mexeNela(fala.map(x => x.n));
    return { marca, ...(propria ? { classe: 'nunca', motivos: [`mexe na própria oficina (${propria.n})`] } : { classe: 'ok', motivos: ['fica fora do repositório: as regras não conseguem ler a mudança'] }), mudou: tem.map(({ n, c }) => `${n} (${c.length} bytes)`), onde: `pasta ${d}` };
  }
  return {
    conferir: async (o, plano) => (o.pasta ? pasta(o) : ramo(o, plano)),
    /** O que está lá ainda é o que passou pelo crivo? Não importa se a versão no ar mudou nesse meio-tempo. */
    async mesma(o, marca) { if (!o.pasta) return await ponta(o.ramo) === marca; try { return soma(o).marca === marca; } catch { return false; } },
    /** O commit já está no ar? O servidor diz a versão dele; os aplicativos saem do ramo principal. */
    contem: (marca, soApps) => git(['merge-base', '--is-ancestor', marca, soApps ? 'refs/heads/nativo' : noAr()]).then(() => true, e => { if (e.saiu === 1) return false; throw e; }),
  };
}

export function ligarOficina(env, s, versao) {
  const casa = homedir(), pasta = s.MV_OFICINA || join(casa, 'Documentos/plantao/oficina'), repo = s.MV_GIT || join(casa, 'Documentos/app-minha-vida/.git'), db = env.DB.cru, noAr = () => env.noAr?.() ?? versao, relogio = () => env.relogio?.() ?? Date.now(); // env.noAr e env.relogio: só os testes
  const git = a => new Promise((ok, nao) => execFile('git', ['--git-dir', repo, ...a], { encoding: 'utf8', maxBuffer: 1 << 28, timeout: 60e3, env: { PATH: '/usr/bin:/bin', HOME: casa, GIT_CONFIG_GLOBAL: '/dev/null', GIT_OPTIONAL_LOCKS: '0' } }, (e, saida) => (e ? nao(Object.assign(new Error('git: ' + String(e.message).split('\n')[0].slice(0, 160)), { saiu: e.code, passageiro: e.code !== 1 })) : ok(saida))));
  const acoes = {
    rodadas: hoje => { let l = []; try { l = readdirSync(pasta); } catch { return []; } return l.filter(f => f.startsWith(`noite-${hoje}-`) && /^[\w-]+\.json$/.test(f)).sort().flatMap(nome => { try { return [{ nome, texto: ler(join(pasta, nome)).toString('utf8') }]; } catch { return []; } }); }, // um arquivo torto não esconde os outros
    ensaio: nome => { if (!/^ensaio-[\d-]+\.json$/.test(nome)) throw new HttpError(400, 'bad_request', 'Diga o nome de um ensaio: ensaio-AAAA-MM-DD-HHMM.json.'); try { return ler(join(pasta, nome)).toString('utf8'); } catch { throw new HttpError(404, 'not_found', 'Não achei este ensaio.'); } },
    segura: () => seguraAgentes(env),
    cota: () => { // a mesma medida do aviso de uso: vale se tem menos de uma hora
      try { const r = db.prepare("SELECT v, at FROM kv WHERE k = 'hermes_uso'").get(), j = JSON.parse(r.v).planos.find(p => p.id === 'claude').janelas, de = id => j.find(x => x.id === id).usado; return relogio() - r.at < 36e5 ? { semana: de('semana'), sessao: de('5h') } : null; } catch { return null; }
    },
    novaSessao: () => paraOficina.novaSessao(env), perguntar: (conv, texto, chave) => paraOficina.perguntar(env, conv, texto, chave), execucao: run => paraOficina.execucao(env, run), parar: run => paraOficina.parar(env, run),
    andar: () => tocarFila(env), corrigir: (id, texto) => paraOficina.corrigir(env, id, texto), pararAgente: id => paraOficina.pararAgente(env, id), custo: id => paraOficina.custo(env, id), negar: id => paraOficina.negar(env, id),
    ...conferente({ git, entregas: join(pasta, 'entregas'), noAr }), noAr,
  };
  const o = criarOficina({ db, acoes, relogio });
  env.oficina = {
    tocar: () => (umaRami(env) ? o.tocar() : null),
    /** O que ele pode estar respondendo, para o fim da mensagem dele na conversa da oficina; '' em qualquer outra. */
    estadoPara: o.estadoPara, conversa: o.conversa, porQueNaoVolta: o.porQueNaoVolta, mandaram: o.mandaram,
    /** GET /api/agente/oficina[/:id] e POST /api/agente/oficina/<pedido> { id, ... } */
    async rota(req, url, corpo) {
      const p = url.pathname.slice('/api/agente/oficina'.length).replace(/^\//, ''), nome = req.method === 'GET' ? 'ver' : p.replaceAll('-', '_');
      if (!/^(GET|POST)$/.test(req.method) || !Object.hasOwn(o.pedidos, nome) || (req.method === 'POST' && nome === 'ver')) throw new HttpError(404, 'not_found', 'A oficina não tem este pedido.');
      try { return await o.pedidos[nome](req.method === 'GET' ? { id: decodeURIComponent(p) } : await corpo(req)); } catch (e) {
        if (e instanceof HttpError) throw e; if (e.status) throw new HttpError(e.status, 'oficina', e.message);
        if (e.code === 'ERR_SQLITE_ERROR' && e.errcode === 1811) throw new HttpError(409, 'oficina', `Não pode: ${e.message}.`); // trava do banco (RAISE ABORT)
        throw e;
      }
    },
  };
}
