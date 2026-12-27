// Prova dos ajustes contra um Hermes de verdade, na bancada: cada ajuste é trocado pela porta do app, conferido no arquivo do Hermes e desfeito.
//   node ferramentas/controle/prova.mjs [só este ajuste]
import { execFileSync } from 'node:child_process';
import { readFileSync } from 'node:fs';
import { join } from 'node:path';
import { AJUSTES } from '../../src/controle/catalogo.js';
import { CASA, ligar, placar } from './bancada.mjs';

const so = process.argv[2], p = placar('ajustes'), c = await ligar();
const hermes = (...a) => { try { return execFileSync('hermes', a, { env: { ...process.env, HERMES_HOME: CASA }, encoding: 'utf8', stdio: ['ignore', 'pipe', 'ignore'] }).trim(); } catch (e) { return 'erro ' + e.status; } };
const arquivo = () => readFileSync(join(CASA, 'config.yaml'), 'utf8');
try {
  const antes = arquivo(), { j } = await c.ctl('GET', '');
  p.certo(j.hermes.ok, 'lê os ajustes do Hermes', JSON.stringify(j.hermes)); p.certo(j.ajustes.length === AJUSTES.size, 'todos os ajustes');
  for (const a of j.ajustes) if (a.valor === null) p.certo(false, a.id + ' sem valor');
  for (const a of j.ajustes.filter(x => !x.fixo && (!so || x.id === so))) {
    const outro = a.tipo === 'lig' ? !a.valor : a.tipo === 'num' ? (a.valor + a.passo <= a.max ? a.valor + a.passo : a.valor - a.passo) : a.tipo === 'lista' ? (a.id === 'regras.sempre' ? ['apagar', 'publicar'] : a.id === 'security.website_blocklist' ? ['exemplo.com'] : ['--forca $HOME "aspas"*']) : a.opcoes.findLast(o => o.v !== a.valor)?.v;
    if (outro === undefined) continue; // uma opção só
    const r = await c.ctl('PUT', '/ajuste/' + a.id, { valor: outro, confirmado: true });
    if (!p.certo(r.status === 200 && JSON.stringify(r.j.ajuste.valor) === JSON.stringify(outro), a.id + ' muda para ' + JSON.stringify(outro), JSON.stringify(r.j).slice(0, 300))) continue;
    if (a.origem === 'hermes') p.certo(arquivo() !== antes, a.id + ' está no arquivo do Hermes');
    const d = await c.ctl('POST', `/historico/${r.j.n}/desfazer`, { confirmado: true });
    p.certo(d.status === 200 && JSON.stringify((await c.ctl('GET', '/ajuste/' + a.id)).j.ajuste.valor) === JSON.stringify(a.valor), a.id + ' desfaz', JSON.stringify(d.j).slice(0, 200));
  }
  if (!so) {
    // o mesmo valor visto pelo comando oficial, e mudança por fora
    await c.ctl('PUT', '/ajuste/approvals.timeout', { valor: 7 }); p.certo(hermes('config', 'get', 'approvals.timeout') === '420', 'o Hermes lê o que o app gravou'); await c.ctl('PUT', '/ajuste/approvals.timeout', { padrao: true });
    hermes('config', 'set', 'approvals.timeout', '660'); const { j: h } = await c.ctl('GET', '/ajuste/approvals.timeout'); p.certo(h.ajuste.valor === 11, 'vê o que mudou no terminal');
    const l = (await c.ctl('GET', '/historico?quem=fora')).j.mudancas; p.certo(l.length === 1 && l[0].para === '11 minutos', 'terminal aparece como fora do app, uma vez', JSON.stringify(l.map(x => [x.ajuste, x.de, x.para])));
    p.certo((await c.ctl('POST', `/historico/${l[0]?.n}/desfazer`, {})).status === 200 && hermes('config', 'get', 'approvals.timeout') === '300', 'e se desfaz pelo app');
    // avançado: uma de cada tipo
    for (const [k, v] of [['web.cache_enabled', false], ['tool_output.max_lines', 1234]]) { const r = await c.ctl('PUT', '/ajuste/' + k, { valor: v }); p.certo(r.status === 200 && hermes('config', 'get', k).toLowerCase() === String(v), k + ' pelo Avançado', JSON.stringify(r.j).slice(0, 200)); await c.ctl('PUT', '/ajuste/' + k, { padrao: true }); }
    const ruim = await c.ctl('PUT', '/ajuste/model.base_url', { valor: 'http://x' }); p.certo(ruim.status === 404, 'chave proibida não entra');
  }
} finally { await c.fechar(); }
p.fim();
