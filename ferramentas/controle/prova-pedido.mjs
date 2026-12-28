// Prova de que a Rami não muda ajuste por conta própria, com o Hermes de verdade e o plugin dentro dele, na bancada. O modelo de mentira faz o papel dela
// e tenta os caminhos: o comando do Hermes, o arquivo, código. Depois pede direito, e o dono responde.
//   node ferramentas/controle/prova-pedido.mjs
import { readFileSync } from 'node:fs';
import { homedir } from 'node:os';
import { join } from 'node:path';
import { fileURLToPath } from 'node:url';
import { CASA, ate, conversa, ligar, placar, resultado } from './bancada.mjs';

const p = placar('a Rami pede antes'), c = await ligar({ porta: 8799 }), arquivo = () => readFileSync(join(CASA, 'config.yaml'), 'utf8'), AJUSTE = 'python3 ' + fileURLToPath(new URL('../../servidor/controle/ajuste.py', import.meta.url));
const term = command => [{ ferramenta: 'terminal', args: { command } }, { texto: 'pronto' }], valor = async () => (await c.ctl('GET', '/ajuste/delegation.max_concurrent_children')).j.ajuste.valor;
try {
  await valor(); const antes = arquivo();
  for (const modo of ['yolo', 'smart']) {
    // o terminal da bancada herda HERMES_HOME da bancada: se o bloqueio falhar, quem muda é ela, nunca o Hermes dele
    for (const [nome, passos] of [['comando do Hermes', term('hermes config set delegation.max_concurrent_children 3')], ['pausa', term('hermes pause')], ['arquivo', [{ ferramenta: 'write_file', args: { path: join(homedir(), '.hermes', 'ESTOP'), content: '{}' } }, { texto: 'pronto' }]],
      ['código', [{ ferramenta: 'execute_code', args: { code: "import subprocess\nprint(subprocess.run(['hermes','config','set','delegation.max_concurrent_children','3']))" } }, { texto: 'pronto' }]]]) {
      const r = await conversa(c, { passos, modo }), lido = resultado(r.visto);
      p.certo(r.fim?.status === 'completed' && /Ajuste não se muda por aqui/.test(lido) && arquivo() === antes, `${modo}: ${nome} barrado`, JSON.stringify([r.fim?.status, r.erro, lido.slice(0, 200)]));
    }
    const l = await conversa(c, { passos: term('hermes config get approvals.mode'), modo }); p.certo(/smart/.test(resultado(l.visto)), modo + ': ler continua podendo', resultado(l.visto).slice(0, 200));
  }
  // YOLO: o pedido não vira cartão, vira mensagem, e nada muda até ele responder no Controle
  const y = await conversa(c, { passos: term(`${AJUSTE} pedir delegation.max_concurrent_children 4 --porque 'gastar menos'`), modo: 'yolo' });
  p.certo(/Nada mudou ainda/.test(resultado(y.visto)) && await valor() === 10, 'YOLO: pede e espera', resultado(y.visto).slice(0, 300));
  const [q] = (await c.ctl('GET', '/pedidos')).j.pedidos; p.certo(q?.conversa === y.conv, 'YOLO: o pedido é daquela conversa', JSON.stringify(q)); await c.ctl('POST', '/pedidos/' + q?.id, { resposta: 'nao' });
  // Inteligente: o cartão aparece no app de hoje; negar não muda, aceitar muda
  for (const [escolha, n, muda] of [['deny', 5, false], ['once', 6, true]]) {
    const r = await conversa(c, { passos: term(`${AJUSTE} pedir delegation.max_concurrent_children ${n} --porque 'gastar menos'`), modo: 'smart' }), k = r.fim?.controles?.[0];
    if (!p.certo(r.fim?.status === 'waiting_for_approval' && k?.motivo === 'Mudar um ajuste' && k.comando.includes(`para ${n} ajudantes`), `cartão com o antes e o depois (${escolha})`, JSON.stringify(r.fim))) continue;
    await c.api('POST', `/hermes/execucoes/${r.run}/aprovacao`, { escolha, request_id: k.id }); await ate(async () => (await r.estado()).status === 'completed');
    p.certo(await valor() === (muda ? n : 10), escolha === 'once' ? 'aceitou: mudou no Hermes' : 'negou: nada mudou', String(await valor()));
  }
  const [h] = (await c.ctl('GET', '/historico')).j.mudancas; p.certo(h.quem === 'rami' && h.para === '6 ajudantes' && h.porque === 'gastar menos', 'histórico diz que foi a Rami', JSON.stringify(h));
  p.certo((await c.ctl('POST', `/historico/${h.n}/desfazer`, {})).status === 200 && await valor() === 10 && arquivo().replace(/\s+/g, '') === antes.replace(/\s+/g, ''), 'desfazer deixa o arquivo como estava');
} finally { await c.fechar(); }
p.fim();
