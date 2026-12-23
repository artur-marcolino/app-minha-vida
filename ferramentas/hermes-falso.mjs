// Hermes de mentira para testar a conversa do app: imita as rotas que src/hermes.js chama, para os perfis Hermes e Rami (/p/rami).
// Só escuta em 127.0.0.1, em porta livre, e não conhece chave nenhuma de verdade. O servidor-teste.mjs o carrega sozinho.
//
// O que a mensagem diz escolhe o roteiro (sem acento, em qualquer posição):
//   etapas ...... raciocínio, ferramentas (uma falha), lista de tarefas e texto     lento ....... 60 linhas numeradas, uns 25 s ("bem lento": 80 s)
//   aprovar ..... pede aprovação e espera                                           falhar ...... a execução falha no meio
//   subagentes .. dois subagentes que entregam depois da resposta                   trabalho .... a Rami passa um trabalho ao Hermes
//   arquivo ..... manda imagem, .md e .csv                                          mudo ........ a Rami não responde
//   crie uma tarefa: X ... cria no app                                              markdown .... títulos, lista, tabela e código
// Mensagem com áudio: transcreve e responde. Qualquer outra: resposta curta.
// Para conferir nos testes: GET /teste/recebidos na porta deste servidor (o endereço sai no log).
import http from 'node:http';
import { deflateSync } from 'node:zlib';

const dorme = ms => new Promise(r => setTimeout(r, ms));
const agora = () => Date.now() / 1000;
const semAcento = t => String(t).toLowerCase().normalize('NFD').replace(/[\u0300-\u036f]/g, '');
const TOKEN = 'agente-de-teste-1234567890'; // o mesmo do servidor-teste.mjs
class Parado extends Error {}
class Falha extends Error {}

export async function ligar() {
  const APP = `http://127.0.0.1:${Number(process.argv[2] || 8790)}`;
  const CHAVES = { hermes: 'chave-falsa-hermes', rami: 'chave-falsa-rami' };
  let sessoes, runs, recebidos, ultimo = 100, geracao = 0;
  const retomadas = [];
  const limpar = () => { for (const r of runs?.values() || []) { r.parar = true; for (const o of r.ouvintes) o.end(); } geracao++; sessoes = { hermes: new Map(), rami: new Map() }; runs = new Map(); recebidos = []; };
  limpar();
  const novo = p => p + Math.random().toString(16).slice(2, 10) + Math.random().toString(16).slice(2, 10);
  const linha = (l, role, d) => { l.push({ id: ++ultimo, role, timestamp: agora(), ...d }); return l.at(-1); };

  /* ---------- execuções ---------- */
  function evento(run, event, d = {}) {
    const e = { id: run.eventos.length, dados: JSON.stringify({ event, timestamp: agora(), seq: run.eventos.length, run_id: run.id, ...d }), event };
    run.eventos.push(e);
    for (const o of run.ouvintes) mandar(o, e);
    if (/^run\.(completed|failed|cancelled|interrupted)$/.test(event)) { for (const o of run.ouvintes) o.end(); run.ouvintes.clear(); }
  }
  const mandar = (o, e) => o.write(`id: ${e.id}\nevent: ${e.event}\ndata: ${e.dados}\n\n`);
  const vivo = run => { if (run.parar) throw new Parado(); };
  async function espera(run, ms) { for (let t = 0; t < ms; t += 50) { vivo(run); await dorme(Math.min(50, ms - t)); } vivo(run); }

  async function diz(run, texto, ritmo = 35, tamanho = 12) {
    const t = (run.falou ? '\n\n' : '') + texto;
    for (let i = 0; i < t.length; i += tamanho) { vivo(run); evento(run, 'message.delta', { delta: t.slice(i, i + tamanho) }); await dorme(ritmo); }
    run.falou = true; run.saida = texto;
  }
  // um passo: raciocínio, fala e ferramentas, gravados no histórico como o Hermes grava
  async function passo(run, { pensa = '', fala = '', usa = [], ritmo, tamanho }) {
    const l = linhasDe(run);
    if (run.orientacoes.length) { const o = run.orientacoes.splice(0); for (const t of o) linha(l, 'user', { display_kind: 'steer', content: `[OUT-OF-BAND USER MESSAGE — a direct message from the user]\n${t}\n[/OUT-OF-BAND USER MESSAGE]` }); fala = `Certo, mudei: ${o.at(-1)}. ${fala}`; }
    if (pensa) { await espera(run, 500); evento(run, 'reasoning.available', { text: pensa }); }
    if (fala) await diz(run, fala, ritmo, tamanho);
    const ts = usa.map(u => ({ ...u, id: novo('toolu_') }));
    linha(l, 'assistant', { content: fala, ...(pensa ? { reasoning: pensa } : {}), ...(ts.length ? { tool_calls: ts.map(u => ({ id: u.id, type: 'function', function: { name: u.nome, arguments: JSON.stringify(u.args) } })) } : {}) });
    const saidas = [];
    for (const u of ts) {
      evento(run, 'tool.started', { tool: u.nome, tool_call_id: u.id, preview: String(Object.values(u.args)[0] ?? '').slice(0, 80) });
      await espera(run, u.ms ?? 900);
      const s = typeof u.saida === 'function' ? await u.saida() : u.saida;
      evento(run, 'tool.completed', { tool: u.nome, tool_call_id: u.id, error: !!u.erro, preview: '' });
      linha(l, 'tool', { tool_call_id: u.id, content: JSON.stringify(s ?? (u.erro ? { output: '', error: u.erro, exit_code: 2 } : { output: 'ok', exit_code: 0 })) });
      saidas.push(s);
    }
    return saidas;
  }
  async function aprovar(run, comando, motivo) {
    const p = { kind: 'approval', prompt_id: novo('prompt_'), command: comando, description: motivo, choices: ['once', 'deny'], run_id: run.id, session_id: run.sessao, execution_generation: 3 };
    run.pendente = p; run.status = 'waiting_for_approval';
    evento(run, 'approval.request', { request_id: p.prompt_id, command: comando, description: motivo });
    while (!run.escolha) await espera(run, 100);
    const e = run.escolha; run.escolha = null; run.pendente = null; run.status = 'running';
    return e === 'once';
  }
  const linhasDe = run => sessoes[run.perfil].get(run.sessao) || [];
  const doApp = (caminho, corpo, h = {}) => fetch(APP + caminho, { method: 'POST', headers: { authorization: `Bearer ${TOKEN}`, 'content-type': 'application/json', ...h }, body: corpo instanceof Uint8Array ? corpo : JSON.stringify(corpo) }).then(r => r.json());
  const enviarArquivo = async (conv, nome, bytes, tipo) => (await doApp(`/api/agente/arquivos?conversa=${conv}&nome=${encodeURIComponent(nome)}`, bytes, { 'content-type': tipo })).marcador;
  const conversaDe = run => (run.instrucoes.match(/ID desta conversa(?: no app)?: ([\w-]+)\./) || [])[1] || run.sessao;

  async function roteiro(run) {
    const t = semAcento(run.input), quem = run.perfil, conv = conversaDe(run);
    const audios = [...run.instrucoes.matchAll(/Os áudios \(([^)]*)\)/g)].flatMap(m => m[1].split(', '));
    if (run.input.startsWith('[[app]]')) {
      const titulo = (run.input.match(/O trabalho "([^"]+)" (\w+)/) || []);
      return passo(run, { fala: titulo[1] ? `O trabalho “${titulo[1]}” ${titulo[2]}.` : 'Os dois subagentes terminaram: a soma deu **4** e a capital é **Paris**.' });
    }
    if (audios.length) {
      await passo(run, { usa: audios.map(id => ({ nome: 'terminal', args: { command: `minha_vida.py arquivo transcrever ${id}` }, ms: 1500, saida: async () => { await doApp(`/api/agente/arquivos/${id}/transcricao`, { texto: 'Me lembra de comprar café amanhã cedo.' }); return { output: 'Me lembra de comprar café amanhã cedo.', exit_code: 0 }; } })) });
      return passo(run, { fala: 'Ouvi: você quer comprar café amanhã cedo. Quer que eu crie a tarefa?' });
    }
    if (/Este pedido foi escrito pela Rami/.test(run.instrucoes)) {
      const passos = ['Juntar os dados', 'Escrever o relatório', 'Conferir'], lista = i => passos.map((content, k) => ({ id: String(k), content, status: k < i ? 'completed' : k === i ? 'in_progress' : 'pending' }));
      if (/aprov/.test(t) && !await aprovar(run, 'rm -rf ~/relatorio-antigo', 'Apagar a versão antiga')) return passo(run, { fala: 'Parei porque você negou.' });
      for (let i = 0; i < passos.length; i++) await passo(run, { fala: i ? '' : 'Vou juntar os dados e escrever.', usa: [{ nome: 'todo_list', args: { todos: lista(i) }, ms: 60, saida: { todos: lista(i) } }, { nome: 'terminal', args: { command: `python3 passo${i + 1}.py` }, ms: 3000 }] });
      return passo(run, { fala: 'Relatório pronto em `~/relatorio.md`.\n\n- 3 seções\n- conferido' });
    }
    if (quem === 'rami' && /mudo/.test(t)) return espera(run, 600_000);
    if (quem === 'rami' && /trabalho/.test(t)) {
      const titulo = /aprov/.test(t) ? 'Relatório com aprovação' : 'Relatório de gastos';
      await passo(run, { usa: [{ nome: 'mcp__app__passar_ao_hermes', args: { titulo, objetivo: run.input }, ms: 400, saida: async () => { const r = await doApp('/api/agente/trabalhos', { conversa: conv, titulo, objetivo: run.input, nivel: 'simples' }); return { trabalho: r.trabalho, titulo: r.titulo, estado: r.estado }; } }] });
      return passo(run, { fala: 'Passei para o Hermes. Aviso quando ficar pronto.' });
    }
    if (/crie uma tarefa:/.test(t)) {
      const title = run.input.split(/tarefa:/i)[1].trim();
      await passo(run, { usa: [{ nome: 'mcp__app__criar_tarefa', args: { titulo: title }, ms: 500, saida: () => doApp('/api/agente/dados/tasks', { titulo: title }) }] });
      return passo(run, { fala: `Anotei: **${title}**.` });
    }
    if (/aprov/.test(t)) {
      await passo(run, { fala: 'Vou apagar a pasta de rascunhos.' });
      const ok = await aprovar(run, 'rm -rf ~/rascunhos', 'Apagar arquivos sem volta');
      if (ok) await passo(run, { usa: [{ nome: 'terminal', args: { command: 'rm -rf ~/rascunhos' }, ms: 500 }] });
      return passo(run, { fala: ok ? 'Pasta apagada.' : 'Tudo bem, não apaguei nada.' });
    }
    if (/falhar/.test(t)) { if (quem === 'hermes') { await passo(run, { fala: 'Começando a' }); } throw new Falha('O modelo recusou o pedido (teste).'); }
    if (/subagente/.test(t)) {
      const goals = ['Somar 2+2 e responder com o resultado.', 'Dizer qual é a capital da França.'], id = novo('deleg_').slice(0, 14);
      await passo(run, { fala: 'Vou dividir em dois.', usa: [{ nome: 'delegate_task', args: { tasks: goals.map(goal => ({ goal })) }, ms: 300, saida: { status: 'dispatched', delegation_id: id, count: 2, goals } }] });
      const l = linhasDe(run), g = geracao;
      setTimeout(() => { if (g === geracao) linha(l, 'user', { display_kind: 'async_delegation_complete', content: `[ASYNC DELEGATION BATCH COMPLETE — ${id}]\nresultados abaixo\n--- ✓ TASK 1/2: ${goals[0]} (status=completed, 5.2s) ---\nDeu 4.\n--- ✓ TASK 2/2: ${goals[1]} (status=completed, 6.1s) ---\nÉ Paris.` }); }, 11_000);
      return passo(run, { fala: 'Deleguei as duas perguntas. Continuo quando eles terminarem.' });
    }
    if (/arquivo/.test(t)) {
      const md = '# Resumo do mês\n\nGastos **dentro** do previsto.\n\n| Item | Valor |\n|---|---|\n| Mercado | R$ 820 |\n| Luz | R$ 140 |\n\n- [x] conferir\n- [ ] guardar\n';
      const enc = new TextEncoder();
      const [r] = await passo(run, { fala: 'Vou gerar o gráfico e o resumo.', usa: [{ nome: 'terminal', args: { command: 'minha_vida.py arquivo enviar grafico.png' }, ms: 800, saida: async () => ({ output: [await enviarArquivo(conv, 'grafico.png', png(900, 560), 'image/png'), await enviarArquivo(conv, 'resumo.md', enc.encode(md), 'text/markdown'), await enviarArquivo(conv, 'gastos.csv', enc.encode('item;valor\n"Pão; francês";12,50\nLuz;140\n'), 'text/csv')].join('\n'), exit_code: 0 }) }] });
      return passo(run, { fala: `Aqui está o gráfico:\n\n${r.output.split('\n')[0]}\n\nE os textos:\n\n${r.output.split('\n').slice(1).join('\n')}` });
    }
    if (/lento/.test(t)) return passo(run, { fala: Array.from({ length: 60 }, (_, i) => `Linha ${i + 1} de 60 desta resposta comprida.`).join('\n\n'), ritmo: /bem lento/.test(t) ? 420 : 130, tamanho: 14 });
    if (/markdown/.test(t)) return passo(run, { fala: '## Plano\n\nTexto com **negrito**, _ênfase_, `código` e [um link](https://example.com).\n\n1. Primeiro\n2. Segundo\n   - dentro\n\n> Uma citação curta.\n\n| Dia | Aula |\n|---|---|\n| seg | Inferência |\n| qua | Amostragem |\n\n```python\nfor i in range(3):\n    print(i)\n```\n\nFim.' });
    if (/etapas|longo/.test(t)) {
      const passos = ['Ler o projeto', 'Rodar os testes', 'Resumir'], lista = i => passos.map((content, k) => ({ id: String(k), content, status: k < i ? 'completed' : k === i ? 'in_progress' : 'pending' })), todo = i => ({ nome: 'todo_list', args: { todos: lista(i) }, ms: 80, saida: { todos: lista(i) } });
      await passo(run, { pensa: 'Preciso ler o projeto antes de mexer. Depois rodo os testes e resumo.', fala: 'Entendi: leio o projeto, rodo os testes e resumo.', usa: [todo(0), { nome: 'read_file', args: { path: '/projeto/hermes.js' }, saida: { content: '1|import http from "node:http";' } }, { nome: 'search_files', args: { pattern: 'fundir' }, saida: { output: '3 resultados' } }] });
      await passo(run, { fala: 'O código está em ordem. Agora os testes.', usa: [todo(1), { nome: 'terminal', args: { command: 'npm test' }, ms: 2500, saida: { output: 'tests 42\npass 42\nfail 0', exit_code: 0 } }, { nome: 'terminal', args: { command: 'ls /pasta-que-nao-existe' }, ms: 400, erro: 'ls: não é possível acessar: arquivo inexistente' }] });
      await passo(run, { usa: [todo(3)] });
      return passo(run, { fala: 'Tudo certo: os **42 testes** passaram.' });
    }
    return passo(run, { fala: quem === 'rami' ? `Oi! Recebi “${run.input.slice(0, 60)}”. Mais alguma coisa?` : `Recebido: “${run.input.slice(0, 60)}”. Fico à disposição.` });
  }

  async function rodar(run) {
    run.status = 'running';
    linha(linhasDe(run), 'user', { content: run.input, display_kind: 'internal_notification' });
    try {
      await espera(run, 700); await roteiro(run);
      if (/título automático/.test(run.instrucoes) && !run.input.startsWith('[[app]]')) {
        const m = '\n[[titulo: ' + run.input.replace(/\[\[.*?\]\]/g, '').replace(/[^\p{L}\p{N} ]/gu, '').trim().split(/\s+/).slice(0, 4).join(' ') + ']]';
        for (let i = 0; i < m.length; i += 6) { evento(run, 'message.delta', { delta: m.slice(i, i + 6) }); await dorme(30); }
        run.saida += m; linhasDe(run).at(-1).content += m;
      }
      run.uso = { input_tokens: 21000 + run.input.length, output_tokens: 900, cache_read_tokens: 18000, cache_write_tokens: 500 };
      run.status = 'completed'; evento(run, 'run.completed', { output: run.saida, usage: run.uso });
    } catch (e) {
      if (e instanceof Parado) { run.status = 'cancelled'; evento(run, 'run.cancelled'); }
      else { run.status = 'failed'; run.erro = e.message; if (!(e instanceof Falha)) console.error('hermes falso', e); evento(run, 'run.failed', { error: e.message }); }
    }
    run.pendente = null;
    const prox = [...runs.values()].find(r => r.status === 'queued' && r.sessao === run.sessao && r.perfil === run.perfil);
    if (prox) rodar(prox);
  }

  /* ---------- rotas ---------- */
  const ler = q => new Promise(ok => { let s = ''; q.on('data', d => { s += d; }); q.on('end', () => { try { ok(s ? JSON.parse(s) : {}); } catch { ok({}); } }); });
  const sv = http.createServer(async (q, r) => {
    const json = (o, st = 200) => { r.writeHead(st, { 'content-type': 'application/json' }); r.end(JSON.stringify(o)); };
    const u = new URL(q.url, 'http://x'), m = q.method;
    if (u.pathname === '/teste/recebidos') return json(recebidos);
    // corta no meio os fluxos já abertos (o /teste/cair do servidor só recusa pedidos novos); devolve quantos e em que evento estavam
    if (u.pathname === '/teste/derrubar') { const l = []; for (const run of runs.values()) for (const o of run.ouvintes) { l.push(run.eventos.length); o.destroy(); } return json({ cortados: l }); }
    if (u.pathname === '/teste/retomadas') return json(retomadas);
    const perfil = u.pathname.startsWith('/p/rami/') ? 'rami' : 'hermes', p = perfil === 'rami' ? u.pathname.slice(7) : u.pathname;
    if (p === '/health') return json({ ok: true });
    if (q.headers.authorization !== 'Bearer ' + CHAVES[perfil]) return json({ error: { code: 'unauthorized' } }, 401);
    const S = sessoes[perfil], b = m === 'POST' ? await ler(q) : {};
    if (p === '/api/model/options') return json({ model: perfil === 'rami' ? 'claude-sonnet-5-6' : 'claude-opus-5-6', providers: [
      { slug: 'claude-subscription-directsdk-experimental', authenticated: true, models: ['claude-fable-5-2', 'claude-opus-5-6[1m]', 'claude-sonnet-5-6[1m]', 'claude-haiku-5-5', 'claude-opus-5-5', 'claude-sonnet-5-5'] },
      ...(perfil === 'hermes' ? [{ slug: 'openai-codex', authenticated: true, models: ['gpt-6.3-astra', 'gpt-6.2-sol'] }] : [])] });
    if (p === '/api/sessions' && m === 'POST') { const id = b.id || novo('api_'); if (S.has(id)) return json({ error: { code: 'exists' } }, 409); S.set(id, []); return json({ session: { id } }, 201); }
    let x = p.match(/^\/api\/sessions\/([^/]+)(\/messages)?$/);
    if (x && m === 'DELETE') return json({ ok: S.delete(x[1]) });
    if (x && x[2]) {
      const l = S.get(x[1]); if (!l) return json({ error: { code: 'not_found' } }, 404);
      const lim = Number(u.searchParams.get('limit') || 100), fim = u.searchParams.has('before_cursor') ? Number(u.searchParams.get('before_cursor')) : l.length, ini = Math.max(0, fim - lim);
      return json({ data: l.slice(ini, fim), pagination: { has_more: ini > 0, next_cursor: ini > 0 ? String(ini) : null } });
    }
    if (p === '/v1/runs' && m === 'POST') {
      if (!S.has(b.session_id)) S.set(b.session_id, []);
      const run = { id: 'run_' + novo(''), perfil, sessao: b.session_id, input: String(b.input), instrucoes: String(b.instructions || ''), status: 'queued', eventos: [], ouvintes: new Set(), orientacoes: [], saida: '' };
      const ocupada = [...runs.values()].some(o => o.sessao === run.sessao && o.perfil === perfil && /^(running|queued|waiting_for_approval)$/.test(o.status));
      runs.set(run.id, run); recebidos.push({ perfil, input: run.input, model: b.model || null, esforco: b.model_options?.reasoning?.effort || null, modo: /escopo de permissão somente para este envio: (\w+)/i.exec(run.instrucoes)?.[1] || 'smart' });
      json({ run_id: run.id, status: ocupada ? 'queued' : 'started' });
      if (!ocupada) rodar(run);
      return;
    }
    x = p.match(/^\/v1\/runs\/([^/]+)(?:\/(\w+))?$/);
    const run = x && runs.get(x[1]);
    if (!run) return json({ error: { code: 'not_found' } }, 404);
    if (!x[2]) return json({ run_id: run.id, session_id: run.sessao, status: run.status, output: run.status === 'completed' ? run.saida : null, usage: run.uso, error: run.erro, execution_generation: 3, pending_controls: run.pendente ? [run.pendente] : [] });
    if (x[2] === 'events') {
      r.writeHead(200, { 'content-type': 'text/event-stream' }); r.flushHeaders();
      const desde = q.headers['last-event-id'] == null ? -1 : Number(q.headers['last-event-id']);
      retomadas.push({ run: run.id, desde, jaTinha: run.eventos.length });
      for (const e of run.eventos) if (e.id > desde) mandar(r, e);
      if (/^(completed|failed|cancelled)$/.test(run.status)) return r.end();
      run.ouvintes.add(r); const k = setInterval(() => r.write(': keepalive\n\n'), 10_000);
      r.on('close', () => { clearInterval(k); run.ouvintes.delete(r); });
      return;
    }
    if (x[2] === 'stop') { if (run.status === 'queued') { run.status = 'cancelled'; evento(run, 'run.cancelled'); } else run.parar = true; return json({ ok: true }); }
    if (x[2] === 'steer') { if (run.status !== 'running') return json({ error: { code: 'not_running' } }, 409); run.orientacoes.push(String(b.input)); return json({ ok: true }); }
    if (x[2] === 'approval') {
      if (Object.keys(b).sort().join() !== 'choice,execution_generation,request_id') return json({ error: { code: 'invalid_params' } }, 400);
      if (!run.pendente || run.pendente.prompt_id !== b.request_id || b.execution_generation !== 3) return json({ error: { code: 'not_pending' } }, 409);
      run.escolha = b.choice; return json({ ok: true });
    }
    json({ error: { code: 'not_found' } }, 404);
  });
  await new Promise(ok => sv.listen(0, '127.0.0.1', ok));
  const url = `http://127.0.0.1:${sv.address().port}`;
  console.log('hermes falso em ' + url);

  // conversas de demonstração, com histórico
  function zerar(app) {
    limpar();
    const db = app.env.DB.cru, t0 = agora();
    const conversa = (id, titulo, atras, falas, perfil = 'hermes') => {
      const l = []; let t = t0 - atras - falas.length * 20;
      for (const [role, content, extra = {}] of falas) { l.push({ id: ++ultimo, role, timestamp: t += 20, content, ...extra }); }
      sessoes[perfil].set(perfil === 'rami' ? id + '_rami' : id, l);
      db.prepare('INSERT INTO hermes_conv (id, title, created, updated, title_auto) VALUES (?, ?, ?, ?, 0)').run(id, titulo, Math.round((t0 - atras) * 1000), Math.round((t0 - atras) * 1000));
      return l;
    };
    const d = conversa('api_demo_dentista', 'Antes das 16h', 3900, [
      ['user', 'O que cabe antes do dentista?'],
      ['assistant', 'Você tem cerca de **três horas livres** até o dentista. Cabem bem:\n\n- **13:30 · Renovar a CNH** (está atrasada, leva uns 40 min)\n- **14:30 · Enviar relatório mensal**\n\nQuer que eu bloqueie esses horários na agenda?', { reasoning: 'O dentista é às 16h. Sobram três horas depois do almoço.' }]]);
    db.prepare("INSERT INTO hermes_runs (run_id, conv_id, created, texto, status, fim, uso, modelo) VALUES ('run_demodentista1', 'api_demo_dentista', ?, 'O que cabe antes do dentista?', 'completed', ?, '{\"input_tokens\":41771,\"output_tokens\":900,\"cache_read_tokens\":20000,\"cache_write_tokens\":0}', 'claude-opus-5-6')").run(Math.round(d[0].timestamp * 1000), Math.round(d[1].timestamp * 1000));
    conversa('api_demo_mercado', 'Lista do mercado', 90_000, [['user', 'Monte a lista do mercado'], ['assistant', 'Anotei arroz, feijão e café. Falta algo?']], 'rami');
    conversa('api_demo_longa', 'Plano de estudos', 4 * 86400, Array.from({ length: 40 }, (_, i) => [['user', `Pergunta ${i + 1}: o que estudar?`], ['assistant', `Resposta ${i + 1}. Revise o capítulo ${i + 1} e faça os exercícios.\n\n- lista ${i + 1}\n- resumo`]]).flat());
    db.prepare("INSERT OR REPLACE INTO kv (k, v, at) VALUES ('hermes_uso', ?, ?)").run(JSON.stringify({ coletado: new Date().toISOString(), planos: [{ id: 'claude', nome: 'Claude Max', janelas: [{ id: '5h', nome: 'Sessão de 5 horas', usado: 40, renova: null }, { id: 'semana', nome: 'Semana', usado: 22, renova: null }] }] }), Date.now());
  }
  return { env: { HERMES_URL: url, HERMES_KEY: CHAVES.hermes, RAMI_KEY: CHAVES.rami }, zerar, fechar() { limpar(); sv.closeAllConnections(); sv.close(); } };
}

/* um PNG de verdade: barras azuis e rosa sobre fundo escuro */
function png(w, h) {
  const crc = b => { let c = ~0; for (const x of b) { c ^= x; for (let k = 8; k--;) c = c >>> 1 ^ (c & 1 ? 0xEDB88320 : 0); } return ~c >>> 0; };
  const bloco = (tipo, d) => { const b = Buffer.alloc(12 + d.length); b.writeUInt32BE(d.length); b.write(tipo, 4, 'latin1'); d.copy(b, 8); b.writeUInt32BE(crc(b.subarray(4, 8 + d.length)), 8 + d.length); return b; };
  const px = Buffer.alloc(h * (1 + w * 3));
  for (let y = 0; y < h; y++) for (let x = 0; x < w; x++) {
    const barra = Math.floor((x - 60) / 110), alto = 120 + (barra * 137) % 320, dentro = barra >= 0 && barra < 7 && (x - 60) % 110 < 80 && y > h - 40 - alto && y < h - 40;
    const c = dentro ? (barra === 4 ? [255, 46, 136] : [43, 45, 255]) : (x + y) % 40 < 1 ? [40, 36, 80] : [11, 11, 15], o = y * (1 + w * 3) + 1 + x * 3;
    px[o] = c[0]; px[o + 1] = c[1]; px[o + 2] = c[2];
  }
  const ihdr = Buffer.alloc(13); ihdr.writeUInt32BE(w); ihdr.writeUInt32BE(h, 4); ihdr[8] = 8; ihdr[9] = 2;
  return new Uint8Array(Buffer.concat([Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]), bloco('IHDR', ihdr), bloco('IDAT', deflateSync(px)), bloco('IEND', Buffer.alloc(0))]));
}
