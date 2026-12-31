// Modelo de mentira para a bancada do Controle: fala o protocolo da OpenAI, não gasta plano e guarda cada pedido que o Hermes mandou.
// É o que deixa provar "quando passa a valer": o pedido mostra o modelo, o raciocínio, as ferramentas e as instruções daquela resposta.
//   node ferramentas/controle/modelo-falso.mjs [porta]      MV_TOKENS=reais: diz quantos tokens leu de verdade (sem isto diz 100, e o Hermes, que acredita, nunca comprime)
//   GET /visto            os pedidos, em resumo (?inteiro=1: tudo)      POST /zerar
//   POST /roteiro {apoio: o que dizer nos pedidos de apoio (título, resumo, julgar comando), apoioDemora: ms, passos:[{ferramenta, args}|{texto, pensa: o raciocínio}|{erro}|{demora}]}   o que responder a seguir, um passo por pedido; acabou, responde "ok"
import http from 'node:http';

const porta = Number(process.argv[2] || 8791);
let visto = [], roteiro = [], apoio = 'ok', apoioDemora = 0, n = 0;
const ler = req => new Promise(r => { let t = ''; req.on('data', x => { t += x; }).on('end', () => r(t)); });
const dorme = ms => new Promise(r => setTimeout(r, ms));

http.createServer(async (req, res) => {
  const url = new URL(req.url, 'http://x'), diz = (o, s = 200) => { res.writeHead(s, { 'content-type': 'application/json' }); res.end(JSON.stringify(o)); };
  if (url.pathname === '/visto') return diz(url.searchParams.get('inteiro') ? visto : visto.map(v => ({ n: v.n, em: v.em, modelo: v.corpo.model, esforco: v.corpo.reasoning_effort ?? v.corpo.reasoning ?? v.corpo.extra_body ?? null, camada: v.corpo.service_tier ?? null, ferramentas: (v.corpo.tools || []).map(t => t.function?.name || t.name).sort(), mensagens: (v.corpo.messages || []).length, ultima: String(JSON.stringify(v.corpo.messages?.at(-1)?.content) || '').slice(0, 300) })));
  if (url.pathname === '/zerar') { visto = []; roteiro = []; apoio = 'ok'; apoioDemora = 0; return diz({ ok: true }); }
  if (url.pathname === '/roteiro') { const o = JSON.parse(await ler(req)); roteiro = o.passos || []; apoio = o.apoio || 'ok'; apoioDemora = o.apoioDemora || 0; return diz({ ok: true }); }
  if (url.pathname.endsWith('/models')) return diz({ object: 'list', data: ['falso-1', 'falso-2', 'falso-3'].map(id => ({ id, object: 'model', context_length: 200000 })) });
  if (!url.pathname.endsWith('/chat/completions')) return diz({ error: { message: 'rota ' + url.pathname } }, 404);
  const corpo = JSON.parse(await ler(req)), id = 'chatcmpl-' + (++n);
  visto.push({ n, em: Date.now(), corpo });
  const principal = (corpo.tools || []).length > 0; // pedido de apoio (título, resumo, julgar comando) não consome o roteiro
  // passo com "so": espera o pedido que tem esse texto na mensagem de quem pede (ex.: o do ajudante, e não o do agente que o abriu)
  const pede = JSON.stringify((corpo.messages || []).filter(m => m.role === 'user').at(-1)?.content || ''), i = roteiro.findIndex(x => (x.so ? pede.includes(x.so) : true));
  let p = principal && i >= 0 ? roteiro.splice(i, 1)[0] : null;
  while (p?.demora) { await dorme(p.demora); p = p.texto || p.ferramenta ? { ...p, demora: 0 } : roteiro.shift(); }
  if (!principal && apoioDemora) await dorme(apoioDemora);
  if (p?.erro) return diz({ error: { message: 'falha pedida pelo teste', type: 'server_error' } }, p.erro);
  const lidos = p?.tokens || (process.env.MV_TOKENS === 'reais' ? Math.round(JSON.stringify(corpo).length / 4) : 100), conta = { prompt_tokens: lidos, completion_tokens: 5, total_tokens: lidos + 5 };
  const texto = p?.ferramenta ? null : p?.texto || (principal ? 'ok' : apoio);
  const chamadas = p?.ferramenta ? [{ id: 'call_' + n, type: 'function', function: { name: p.ferramenta, arguments: JSON.stringify(p.args || {}) } }] : null, fim = chamadas ? 'tool_calls' : 'stop';
  if (!corpo.stream) return diz({ id, object: 'chat.completion', created: 1, model: corpo.model, choices: [{ index: 0, finish_reason: fim, message: { role: 'assistant', content: texto, ...(p?.pensa ? { reasoning_content: p.pensa } : {}), ...(chamadas ? { tool_calls: chamadas } : {}) } }], usage: conta });
  res.writeHead(200, { 'content-type': 'text/event-stream' });
  const manda = o => res.write('data: ' + JSON.stringify({ id, object: 'chat.completion.chunk', created: 1, model: corpo.model, ...o }) + '\n\n');
  manda({ choices: [{ index: 0, delta: { role: 'assistant', ...(p?.pensa ? { reasoning_content: p.pensa } : {}), ...(chamadas ? { tool_calls: chamadas.map((c, index) => ({ index, ...c })) } : { content: texto }) }, finish_reason: null }] });
  manda({ choices: [{ index: 0, delta: {}, finish_reason: fim }] }); manda({ choices: [], usage: conta });
  res.end('data: [DONE]\n\n');
}).listen(porta, '127.0.0.1', () => console.log('modelo falso em ' + porta));
