// Prova de que nenhum segredo sai: lê TODAS as leituras do Controle com o Hermes de verdade dele (só leitura) e procura, em cada resposta, os valores
// reais de senha que existem neste computador. Nada é gravado e nenhum valor é impresso: só o nome da rota e quantos apareceram.
//   node ferramentas/controle/segredos.mjs             o Hermes dele, só leitura
//   MV_PLANTAR=1 node ferramentas/controle/segredos.mjs   confere o conferidor: planta uma senha falsa no caminho e tem de achar
import { execFileSync } from 'node:child_process';
import { existsSync, readFileSync, statSync } from 'node:fs';
import { homedir } from 'node:os';
import { join } from 'node:path';
import { fileURLToPath } from 'node:url';
import { lerEnv } from '../../servidor/index.mjs';
import { senhasDoComputador } from '../../servidor/controle/mao.mjs';
import { ligar, placar } from './bancada.mjs';

const casa = join(homedir(), '.hermes'), ambiente = join(homedir(), 'servidor', 'minha-vida', 'ambiente.env'), amb = lerEnv(readFileSync(ambiente, 'utf8')), p = placar('segredos'), mtime = () => statSync(join(casa, 'config.yaml')).mtimeMs, antes = mtime();
// os reais: os que a mão conhece, mais todos os do ambiente do servidor, sem passar pelo filtro que está sendo testado
const reais = new Set(senhasDoComputador({ casa, ambiente })); for (const [k, v] of Object.entries(amb)) if (/(KEY|TOKEN|SECRET|PASS|PRIVATE)/.test(k) && v.length >= 8) reais.add(v);
for (const f of [join(casa, '.env'), join(homedir(), 'servidor', 'senha-da-chave.txt')]) try { for (const l of readFileSync(f, 'utf8').split('\n')) { const v = l.replace(/^\s*(export\s+)?[A-Za-z_][A-Za-z0-9_]*\s*=/, '').trim().replace(/^["']|["']$/g, ''); if (v.length >= 12 && /[A-Za-z]/.test(v) && /\d/.test(v) && !/[\s/]/.test(v) && !/^[a-z0-9.-]+\.[a-z]{2,}$/i.test(v)) reais.add(v); } } catch { /* não existe */ }
const formas = s => [s, JSON.stringify(s).slice(1, -1), encodeURIComponent(s), Buffer.from(s).toString('base64')];
// O servidor de teste leva os segredos de verdade só na memória, como o de produção; a pasta de dados dele é nova e some no fim. Sem HERMES_URL do real: as rotas do Hermes vão ao da bancada.
const c = await ligar({ casa, ambiente, segredos: { TOKEN_ENC_KEY: amb.TOKEN_ENC_KEY, GOOGLE_CLIENT_SECRET: amb.GOOGLE_CLIENT_SECRET || 'x' } });
if (process.env.MV_PLANTAR) { const m = c.app.env.mao, falsa = 'senha-plantada-0123456789'; reais.add(falsa); c.app.env.mao = async (...a) => { const o = await m(...a); return a[1].startsWith('/memoria') ? { ...o, x: falsa } : o; }; }
try {
  const skills = (await c.ctl('GET', '/skills')).j.skills || [], rotas = ['', '/historico', '/pedidos', '/modelos', '/permissoes', '/ferramentas', '/skills', '/memoria', '/conexoes', '/agendadas', '/agentes', '/saude', '/versao', '/diagnostico', '/avancado', '/avancado?so=mudadas', '/avancado?q=key', '/avancado?q=token', '/ajuste/model.default',
    ...['agente', 'erros', 'servidor'].flatMap(q => ['', 'ERROR', 'WARNING'].map(n => `/registros?linhas=500&qual=${q}&nivel=${n}`)), ...['key', 'token', 'password', 'secret', 'bearer', 'authorization'].map(b => `/registros?linhas=500&busca=${b}`), ...skills.map(s => '/skills/' + encodeURIComponent(s.nome))];
  p.certo(reais.size >= 5, 'há segredos reais para procurar', String(reais.size)); let bytes = 0, vazias = 0;
  for (const r of rotas) {
    const o = await c.ctl('GET', r); bytes += o.texto.length; if (o.status !== 200) { vazias++; p.certo(false, r + ' respondeu ' + o.status, o.j?.error?.code); continue; }
    if (o.j.faltou) p.certo(r === '/agendadas' && o.j.faltou.length === 0, r + ' veio incompleta', JSON.stringify(o.j.faltou));
    const achou = [...reais].filter(s => formas(s).some(f => o.texto.includes(f))).length; p.certo(achou === 0, `${r}: ${achou} segredo(s) na resposta`);
  }
  const con = (await c.ctl('GET', '/conexoes')).j.conexoes; for (const l of [con.contas, con.chaves]) for (const x of l) p.certo(['configurado', 'faltando'].includes(x.estado) && Object.keys(x).length === 2, 'conexão só com nome e estado');
  const av = (await c.ctl('GET', '/avancado')).j.chaves.chaves.filter(x => x.tipo === 'senha'); p.certo(av.length > 20 && av.every(x => ['configurado', 'faltando'].includes(x.valor) && !x.muda), 'chaves de senha do Avançado', String(av.length));
  const raiz = fileURLToPath(new URL('../..', import.meta.url)), arquivos = execFileSync('git', ['ls-files', '-co', '--exclude-standard'], { cwd: raiz, encoding: 'utf8' }).split('\n').filter(f => /\.(m?js|ts|py|sh|sql|md|kt|json|yaml|service|socket)$/.test(f) && existsSync(join(raiz, f)));
  let sujos = 0; for (const f of arquivos) { const t = readFileSync(join(raiz, f), 'utf8'); if ([...reais].some(s => t.includes(s))) { sujos++; p.certo(false, 'segredo real escrito em ' + f); } } p.certo(!sujos && arquivos.length > 300, `nenhum dos ${arquivos.length} arquivos do projeto tem segredo real`);
  p.certo(mtime() === antes, 'a configuração dele não foi tocada');
  console.log(`${rotas.length} leituras, ${Math.round(bytes / 1024)} KB, ${reais.size} segredos procurados em 4 formas, ${skills.length} skills, ${con.chaves.length} chaves e ${con.contas.length} contas`);
} finally { await c.fechar(); }
p.fim();
