// Hermes de mentira para testar a conversa do app: imita as rotas que src/hermes.js chama, para os perfis Hermes e Rami (/p/rami).
// Só escuta em 127.0.0.1, em porta livre, e não conhece chave nenhuma de verdade. O servidor-teste.mjs o carrega sozinho.
//
// O que a mensagem diz escolhe o roteiro (sem acento, em qualquer posição):
//   etapas ...... raciocínio, ferramentas (uma falha), lista de tarefas e texto     lento ....... 60 linhas numeradas, uns 25 s ("bem lento": 80 s)
//   aprovar ..... pede aprovação e espera                                           falhar ...... a execução falha no meio
//   subagentes .. dois subagentes que entregam depois da resposta                   trabalho .... a Rami passa um trabalho ao Hermes
//   arquivo ..... manda imagem, .md e .csv                                          mudo ........ a Rami não responde
//   gastos ...... uma tabela de valores ("novembro" muda os números, "refaz" devolve outra versão)
//   pranchas .... duas imagens altas, juntas                                         resumo das frentes .. resposta comprida com tabela e lista
//   crie uma tarefa: X ... cria no app                                              markdown .... títulos, lista, tabela e código
// Por padrão imita a Rami única (RAMI_UNA=1), como na produção: "trabalho" vira um agente. MV_UNA=0 volta às duas vozes.
// O que o pedido do agente diz escolhe o roteiro dele: aprovar (pede o OK), falhar, demorado (fica horas numa etapa, com lista de tarefas).
// POST /teste/agentes no servidor de teste monta a cena da maquete: um pedindo OK, três trabalhando, um na fila e três terminados.
// Mensagem com áudio: transcreve e responde. Qualquer outra: resposta curta.
// Para conferir nos testes: GET /teste/recebidos na porta deste servidor (o endereço sai no log).
import http from 'node:http';
import { deflateSync } from 'node:zlib';
import { readFileSync } from 'node:fs';

const dorme = ms => new Promise(r => setTimeout(r, ms));
const agora = () => Date.now() / 1000;
const semAcento = t => String(t).toLowerCase().normalize('NFD').replace(/[\u0300-\u036f]/g, '');
const UNA = process.env.MV_UNA !== '0';
const TOKEN = 'agente-de-teste-1234567890'; // o mesmo do servidor-teste.mjs
const SEIS = ['Casa', 'Estudo', 'Viagem', 'Jogo', 'Aplicativo', 'Compras'];
/** Um resumo comprido como ela escreve: frase, tabela, seis frentes com lista, e uma pergunta no fim. */
const SEIS_FRENTES = '**Resumo das frentes.** Duas esperam você.\n\n| Frente | Como está | Falta |\n|---|---|---|\n' + SEIS.map(f => `| ${f} | Em andamento desde ontem | Um passo |`).join('\n') + '\n\n' +
  SEIS.map((f, i) => `## ${i + 1}. ${f}\n\n${`Nesta frente, ${f} andou bem e o próximo passo já está escolhido. `.repeat(4).trim()}\n\n- Pronto: a primeira parte de ${f}.\n- Falta: a segunda parte de ${f}.`).join('\n\n') + '\n\nQuer que eu siga com as seis?';
class Parado extends Error {}
class Falha extends Error {}

export async function ligar() {
  const APP = `http://127.0.0.1:${Number(process.argv[2] || 8790)}`;
  const CHAVES = { hermes: 'chave-falsa-hermes', rami: 'chave-falsa-rami' };
  let sessoes, runs, recebidos, chaves, ultimo = 100, geracao = 0, falharNoticias = 0, demora = 700, falaFixa = ''; const decisoes = [];
  const retomadas = [];
  const limpar = () => { demora = 700; falaFixa = ''; for (const r of runs?.values() || []) { r.parar = true; for (const o of r.ouvintes) o.end(); } geracao++; sessoes = { hermes: new Map(), rami: new Map() }; runs = new Map(); recebidos = []; chaves = new Map(); };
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
    for (let i = 0; i < t.length; i += tamanho) { vivo(run); evento(run, 'message.delta', { delta: t.slice(i, i + tamanho) }); await dorme(run.pressa ? 15 : ritmo); }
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
    const dito = run.input.split('[[app:estado]]')[0].trim(), t = semAcento(dito), quem = run.perfil, conv = conversaDe(run);
    if (/está com uma nota aberta/.test(run.instrucoes)) { // src/notas.js: "põe X e Y", "tira Z", "resume", "mude o título para T"; "enrolar" devolve o que não é JSON
      const [, pedido] = run.input.match(/Pedido dele: ([^\n]*)/), l = run.input.split('Linhas da nota:\n')[1].split('\n').map(x => x.replace(/^\d+\| /, '')), k = semAcento(pedido);
      if (/falhar/.test(k)) throw new Falha('O modelo recusou (teste).');
      if (/enrolar/.test(k)) return passo(run, { fala: 'Claro! Vou fazer isso.' });
      if (/aprovar/.test(k)) return aprovar(run, 'x', 'x');
      const p = k.match(/^(?:poe|coloca|inclui) (.+?)(?: na .*)?$/), ult = l.findLastIndex(x => /^- \[/.test(x)), tira = k.match(/^tira (.+)$/), ti = pedido.match(/t[íi]tulo para (.+)$/i);
      const r = ti ? { diz: 'Título novo', titulo: ti[1], mudancas: [] } : p ? { diz: `Mais ${p[1].split(/,| e /).length}`, titulo: null, mudancas: [{ depois: ult < 0 ? 0 : ult + 1, linhas: p[1].split(/,| e /).map(x => '- [ ] ' + x.trim().replace(/^./, c => c.toUpperCase())) }] }
        : tira ? { diz: 'Sai uma linha', mudancas: l.flatMap((x, i) => semAcento(x).includes(tira[1]) ? [{ de: i + 1, ate: i + 1, linhas: [] }] : []) } : /resum/.test(k) ? { diz: 'Entra um resumo no começo', mudancas: [{ depois: 0, linhas: ['## Resumo', 'Em uma linha.'] }] } : { diz: 'São ' + l.length + ' linhas.', mudancas: [] };
      return passo(run, { fala: (/cerca/.test(k) ? '```json\n' : '') + JSON.stringify(r) + (/cerca/.test(k) ? '\n```' : ''), ritmo: 1, tamanho: 400 });
    }
    const audios = [...run.instrucoes.matchAll(/Os áudios \(([^)]*)\)/g)].flatMap(m => m[1].split(', '));
    if (run.input.startsWith('[[app]]')) {
      const titulo = (run.input.match(/O (?:trabalho|agente) "([^"]+)" (\w+)/) || []);
      if (titulo[1] && falharNoticias > 0) { falharNoticias--; throw new Falha('Limite do plano (teste).'); }
      return passo(run, { fala: titulo[1] ? (titulo[2] === 'falhou' ? `O agente do “${titulo[1]}” **falhou**: o site pediu login. Me passa o acesso?` : `Terminou o “${titulo[1]}”: está em \`~/relatorio.md\`, com 3 seções **conferidas**.`) : 'Os dois subagentes terminaram: a soma deu **4** e a capital é **Paris**.' });
    }
    if (audios.length) {
      await passo(run, { usa: audios.map(id => ({ nome: 'terminal', args: { command: `minha_vida.py arquivo transcrever ${id}` }, ms: 1500, saida: async () => { await doApp(`/api/agente/arquivos/${id}/transcricao`, { texto: 'Me lembra de comprar café amanhã cedo.' }); return { output: 'Me lembra de comprar café amanhã cedo.', exit_code: 0 }; } })) });
      return passo(run, { fala: 'Ouvi: você quer comprar café amanhã cedo. Quer que eu crie a tarefa?' });
    }
    const agente = /Este pedido foi escrito pela Rami|Você é um agente em segundo plano/.test(run.instrucoes), rami = quem === 'rami' || (UNA && !agente);
    if (agente && /falhar/.test(t)) { await passo(run, { fala: 'Abrindo o site do banco.', usa: [{ nome: 'browser_navigate', args: { url: 'https://banco.exemplo/extrato' }, ms: 600 }] }); throw new Falha('O site pediu login'); }
    if (agente && /demorado/.test(t)) {
      const passos = ['Ler como Finanças soma os gastos', 'Montar o gráfico', 'Testar no celular', 'Juntar ao app'], lista = i => passos.map((content, k) => ({ id: String(k), content, status: k < i ? 'completed' : k === i ? 'in_progress' : 'pending' })), todo = i => ({ nome: 'todo_list', args: { todos: lista(i) }, ms: 40, saida: { todos: lista(i) } });
      await passo(run, { fala: 'Vou ler o projeto antes.', usa: [todo(0), { nome: 'read_file', args: { path: '/projeto/Financas.kt' }, ms: 200 }] });
      for (let i = 0; ; i++) await passo(run, { usa: [todo(2), { nome: 'web_extract', args: { urls: [`https://exemplo.com/pagina-${i + 1}`] }, ms: 20_000 }] }); // só para quando mandarem, ou com a orientação
    }
    if (agente) {
      const passos = ['Juntar os dados', 'Escrever o relatório', 'Conferir'], lista = i => passos.map((content, k) => ({ id: String(k), content, status: k < i ? 'completed' : k === i ? 'in_progress' : 'pending' }));
      if (/aprov/.test(t) && !(UNA ? await aprovar(run, '<terminal> (plugin approval rule)', 'Publicar\nservidor/instalar.sh') : await aprovar(run, 'rm -rf ~/relatorio-antigo', 'Apagar a versão antiga'))) return passo(run, { fala: 'Parei porque você negou.' });
      for (let i = 0; i < passos.length; i++) await passo(run, { fala: i ? '' : 'Vou juntar os dados e escrever.', usa: [{ nome: 'todo_list', args: { todos: lista(i) }, ms: 60, saida: { todos: lista(i) } }, { nome: 'terminal', args: { command: `python3 passo${i + 1}.py` }, ms: 1200 }] });
      return passo(run, { fala: 'Relatório pronto em `~/relatorio.md`.\n\n- 3 seções\n- conferido' });
    }
    if (quem === 'rami' && /mudo/.test(t)) return espera(run, 600_000);
    if (rami && falaFixa) return passo(run, { fala: falaFixa }); // POST /teste/resposta: a próxima resposta, e as outras, são este texto
    if (UNA && rami && /trabalho/.test(t)) {
      const titulo = t.match(/chamado (\p{L}+)/u)?.[1].replace(/^./, x => x.toUpperCase()) || (/aprov/.test(t) ? 'Relatório com aprovação' : 'Relatório de gastos');
      await passo(run, { usa: [{ nome: 'terminal', args: { command: `python3 ~/.hermes/hub/minha_vida.py agente criar --conversa ${conv} --titulo '${titulo}' --objetivo 'x'` }, ms: 400, saida: async () => { const r = await doApp('/api/agente/trabalhos', { conversa: conv, titulo, objetivo: run.input }); return { output: JSON.stringify({ ok: true, trabalho: r.trabalho, titulo: r.titulo, estado: r.estado }), exit_code: 0 }; } }] });
      return passo(run, { fala: 'Pus um agente nisso. Aviso quando ficar pronto.' });
    }
    if (quem === 'rami' && /trabalho/.test(t)) {
      const titulo = t.match(/chamado (\p{L}+)/u)?.[1].replace(/^./, x => x.toUpperCase()) || (/aprov/.test(t) ? 'Relatório com aprovação' : 'Relatório de gastos');
      await passo(run, { usa: [{ nome: 'mcp__app__passar_ao_hermes', args: { titulo, objetivo: run.input }, ms: 400, saida: async () => { const r = await doApp('/api/agente/trabalhos', { conversa: conv, titulo, objetivo: run.input, nivel: 'simples' }); return { trabalho: r.trabalho, titulo: r.titulo, estado: r.estado }; } }] });
      return passo(run, { fala: 'Passei para o Hermes. Aviso quando ficar pronto.' });
    }
    if (/crie uma tarefa:/.test(t)) {
      const title = dito.split(/tarefa:/i)[1].trim();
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
    if (/pranchas/.test(t)) { // duas imagens altas, entregues juntas. MV_PRANCHAS=a.png,b.png: as de verdade, só no notebook
      const l = process.env.MV_PRANCHAS ? process.env.MV_PRANCHAS.split(',').map(f => readFileSync(f)) : [png(1000, 2400), png(1200, 5600)];
      const [r] = await passo(run, { fala: 'Vou mandar as duas.', usa: [{ nome: 'terminal', args: { command: 'minha_vida.py arquivo enviar prancha-1.png' }, ms: 300, saida: async () => ({ output: [await enviarArquivo(conv, 'prancha-1.png', l[0], 'image/png'), await enviarArquivo(conv, 'prancha-2.png', l[1], 'image/png')].join('\n'), exit_code: 0 }) }] });
      return passo(run, { fala: `As duas pranchas:\n\n${r.output}` });
    }
    if (/resumo das frentes/.test(t)) return passo(run, { fala: SEIS_FRENTES, tamanho: 200, ritmo: 30 });
    if (/arquivo/.test(t)) {
      const md = '# Resumo do mês\n\nGastos **dentro** do previsto.\n\n| Item | Valor |\n|---|---|\n| Mercado | R$ 820 |\n| Luz | R$ 140 |\n\n- [x] conferir\n- [ ] guardar\n';
      const enc = new TextEncoder();
      const [r] = await passo(run, { fala: 'Vou gerar o gráfico e o resumo.', usa: [{ nome: 'terminal', args: { command: 'minha_vida.py arquivo enviar grafico.png' }, ms: 800, saida: async () => ({ output: [await enviarArquivo(conv, 'grafico.png', png(900, 560), 'image/png'), await enviarArquivo(conv, 'resumo.md', enc.encode(md), 'text/markdown'), await enviarArquivo(conv, 'gastos.csv', enc.encode('item;valor\n"Pão; francês";12,50\nLuz;140\n'), 'text/csv')].join('\n'), exit_code: 0 }) }] });
      return passo(run, { fala: `Aqui está o gráfico:\n\n${r.output.split('\n')[0]}\n\nE os textos:\n\n${r.output.split('\n').slice(1).join('\n')}` });
    }
    if (/lento/.test(t)) return passo(run, { fala: Array.from({ length: 60 }, (_, i) => `Linha ${i + 1} de 60 desta resposta comprida.`).join('\n\n'), ritmo: /bem lento/.test(t) ? 420 : 130, tamanho: 14 });
    if (/gastos/.test(t)) return passo(run, { fala: /refaz/.test(t) ? 'Refiz com a luz de dezembro.\n\n**Gastos do mês:**\n\n| Item | Valor |\n|---|---|\n| Mercado | R$ 820,00 |\n| Luz | R$ 180,00 |\n| Internet | R$ 99,90 |' : `O mercado pesa mais.\n\n**${/novembro/.test(t) ? 'Gastos de novembro' : 'Gastos do mês'}:**\n\n| Item | Valor |\n|---|---|\n| Mercado | R$ ${/novembro/.test(t) ? '760,00' : '820,00'} |\n| Luz | R$ 140,00 |\n| Internet | R$ 99,90 |` });
    if (/markdown/.test(t)) return passo(run, { fala: '## Plano\n\nTexto com **negrito**, _ênfase_, `código` e [um link](https://example.com).\n\n1. Primeiro\n2. Segundo\n   - dentro\n\n> Uma citação curta.\n\n| Dia | Aula |\n|---|---|\n| seg | Inferência |\n| qua | Amostragem |\n\n```python\nfor i in range(3):\n    print(i)\n```\n\nFim.' });
    if (/etapas|longo/.test(t)) {
      const passos = ['Ler o projeto', 'Rodar os testes', 'Resumir'], lista = i => passos.map((content, k) => ({ id: String(k), content, status: k < i ? 'completed' : k === i ? 'in_progress' : 'pending' })), todo = i => ({ nome: 'todo_list', args: { todos: lista(i) }, ms: 80, saida: { todos: lista(i) } });
      await passo(run, { pensa: 'Preciso ler o projeto antes de mexer. Depois rodo os testes e resumo.', fala: 'Entendi: leio o projeto, rodo os testes e resumo.', usa: [todo(0), { nome: 'read_file', args: { path: '/projeto/hermes.js' }, saida: { content: '1|import http from "node:http";' } }, { nome: 'search_files', args: { pattern: 'fundir' }, saida: { output: '3 resultados' } }] });
      await passo(run, { fala: 'O código está em ordem. Agora os testes.', usa: [todo(1), { nome: 'terminal', args: { command: 'npm test' }, ms: 2500, saida: { output: 'tests 42\npass 42\nfail 0', exit_code: 0 } }, { nome: 'terminal', args: { command: 'ls /pasta-que-nao-existe' }, ms: 400, erro: 'ls: não é possível acessar: arquivo inexistente' }] });
      await passo(run, { usa: [todo(3)] });
      return passo(run, { fala: 'Tudo certo: os **42 testes** passaram.' });
    }
    return passo(run, { fala: rami ? `Oi! Recebi “${dito.slice(0, 60)}”. Mais alguma coisa?` : `Recebido: “${run.input.slice(0, 60)}”. Fico à disposição.` });
  }

  async function rodar(run) {
    run.status = 'running';
    linha(linhasDe(run), 'user', { content: run.bruto, display_kind: 'internal_notification' });
    try {
      await espera(run, demora); await roteiro(run);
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
      { slug: 'claude-subscription-directsdk-experimental', authenticated: true, models: ['claude-fable-5-2', 'claude-opus-5-6[1m]', 'claude-sonnet-5-6[1m]', 'claude-haiku-5-5', 'claude-opus-5-5', 'claude-sonnet-5-5', 'claude-sonnet-5'] },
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
      // a mesma chave com o mesmo corpo devolve a execução que já existe; com outro corpo, recusa: como o de verdade
      const chave = q.headers['idempotency-key'], corpo = JSON.stringify(b), ja = chave && chaves.get(chave);
      if (ja) return ja.corpo === corpo ? json({ run_id: ja.id, status: runs.get(ja.id).status }) : json({ error: { code: 'idempotency_key_conflict' } }, 409);
      if (!S.has(b.session_id)) S.set(b.session_id, []);
      const [, dito, bloco = ''] = String(b.input).match(/^([^]*?)(\n\n\[\[app:estado\]\]\n[^]*\[\[\/app:estado\]\])?$/); // o que o app põe no fim da mensagem (src/historico.js) vale como instrução; na sessão fica como chegou, para provar que o app o esconde
      const run = { id: 'run_' + novo(''), perfil, sessao: b.session_id, bruto: String(b.input), input: dito, instrucoes: String(b.instructions || '') + bloco, modelo: b.model || null, esforco: b.model_options?.reasoning?.effort || null, status: 'queued', eventos: [], ouvintes: new Set(), orientacoes: [], recebidas: [], saida: '' };
      const ocupada = [...runs.values()].some(o => o.sessao === run.sessao && o.perfil === perfil && /^(running|queued|waiting_for_approval)$/.test(o.status));
      if (chave) chaves.set(chave, { id: run.id, corpo });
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
    if (x[2] === 'steer') { if (run.status !== 'running') return json({ error: { code: 'not_running' } }, 409); run.orientacoes.push(String(b.input)); run.recebidas.push(String(b.input)); return json({ ok: true }); }
    if (x[2] === 'approval') {
      if (Object.keys(b).sort().join() !== 'choice,execution_generation,request_id') return json({ error: { code: 'invalid_params' } }, 400);
      if (!run.pendente || run.pendente.prompt_id !== b.request_id || b.execution_generation !== 3) return json({ error: { code: 'not_pending' } }, 409);
      run.escolha = b.choice; decisoes.push(b.choice); return json({ ok: true });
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
    uso(app);
  }
  /** Uso do plano: bom | cheio | renovou (a janela de 5 horas acabou e o computador não leu de novo) | vazio | erro. */
  function uso(app, cena = 'bom') {
    const db = app.env.DB.cru, em = h => new Date(Date.now() + h * 3600e3).toISOString();
    if (cena === 'vazio') return db.exec("DELETE FROM kv WHERE k = 'hermes_uso'");
    const [cinco, semana, lido] = { cheio: [[96, em(1.2)], [91, em(100)], 0], renovou: [[40, em(-1)], [22, em(100)], -2.2] }[cena] || [[40, em(2.6)], [22, em(100)], 0];
    const plano = { id: 'claude', nome: 'Claude Max', janelas: [{ id: '5h', nome: 'Sessão de 5 horas', usado: cinco[0], renova: cinco[1] }, { id: 'semana', nome: 'Semana', usado: semana[0], renova: semana[1] }] };
    if (cena === 'erro') Object.assign(plano, { erro: 'Não consegui ler o uso: timeout', janelas: [] });
    db.prepare("INSERT OR REPLACE INTO kv (k, v, at) VALUES ('hermes_uso', ?, ?)").run(JSON.stringify({ coletado: em(lido), planos: [plano] }), Date.now());
  }
  /** A cena da maquete. Os agentes vivos passam pela rota de verdade; os terminados entram direto no banco, com data de ontem. */
  async function agentes(app) {
    const db = app.env.DB.cru, t = Date.now(), pai = 'api_demo_ideias', min = 60_000, novos = {};
    const nova = (id, titulo, linhas) => { sessoes.hermes.set(id, linhas.map(([role, content, extra = {}], i) => ({ id: ++ultimo, role, timestamp: t / 1000 - 900 + i * 5, content, ...extra }))); db.prepare('INSERT OR REPLACE INTO hermes_conv (id, title, created, updated, title_auto) VALUES (?, ?, ?, ?, 0)').run(id, titulo, t - 15 * min, t); };
    nova(pai, 'Ideias para Finanças', []); nova('api_demo_agenda', 'Correção da Agenda', [['user', 'Arruma a Agenda e publica'], ['assistant', 'Pus um agente nisso.']]);
    const criar = async (conversa, titulo, objetivo, atras) => { const { trabalho } = await doApp('/api/agente/trabalhos', { conversa, titulo, objetivo }); novos[titulo] = trabalho; if (atras) db.prepare('UPDATE hermes_trabalhos SET criado = ?1, inicio = ?1 WHERE conv_id = ?2').run(t - atras * min, trabalho); return trabalho; };
    const grafico = await criar(pai, 'Gráfico de gastos por categoria', 'Criar na aba Finanças um gráfico de gastos por categoria, com o mês atual e o anterior. (demorado)', 12);
    await criar('api_demo_agenda', 'Publicar a correção da Agenda', 'Publicar a correção da Agenda no servidor. (aprovar)', 6);
    await criar(pai, 'Pesquisar fretado mais barato', 'Pesquisar fretado de Santos a São Paulo. (demorado)', 3);
    await criar(pai, 'Conferir os backups', 'Conferir os backups da semana. (demorado)', 1);
    await criar(pai, 'Organizar notas da faculdade', 'Organizar as notas da faculdade por matéria.', 0);
    const fim = (id, titulo, estado, resultado, quando, passos) => {
      nova(id, titulo, [['user', 'Pedido: ' + titulo], ['assistant', '', { tool_calls: [{ id: 'tl' + id, type: 'function', function: { name: 'todo_list', arguments: '{}' } }] }], ['tool', JSON.stringify({ todos: passos.map((content, i) => ({ id: String(i), content, status: estado === 'pronto' || i === 0 ? 'completed' : 'pending' })) }), { tool_call_id: 'tl' + id }], ['assistant', resultado]]);
      db.prepare("INSERT OR REPLACE INTO hermes_trabalhos (conv_id, pai, titulo, pedido, nivel, estado, criado, inicio, fim, resultado, modelo, esforco, ultima) VALUES (?, ?, ?, ?, 'dificil', ?, ?, ?, ?, ?, 'claude-opus-5-6', 'high', ?)").run(id, pai, titulo, 'Fazer: ' + titulo, estado, quando - 9 * min, quando - 9 * min, quando, resultado, quando);
    };
    fim('api_demo_planilha', 'Planilha do aluguel', 'pronto', 'A planilha está em `~/aluguel.xlsx`.\n\n- 12 meses lançados\n- reajuste de março conferido', t - 5 * min, ['Juntar os recibos', 'Montar a planilha']);
    fim('api_demo_extrato', 'Baixar extrato de novembro', 'falhou', 'O site pediu login', t - 26 * 60 * min, ['Abrir o banco', 'Baixar o extrato']);
    fim('api_demo_fotos', 'Separar as fotos da viagem', 'parado', '', t - 3 * 24 * 60 * min, ['Listar as fotos', 'Separar por dia']);
    const l = sessoes.hermes.get(pai);
    linha(l, 'user', { content: 'faz um gráfico dos meus gastos por categoria' });
    linha(l, 'assistant', { content: '', tool_calls: [{ id: 'tb1', type: 'function', function: { name: 'terminal', arguments: JSON.stringify({ command: `python3 ~/.hermes/hub/minha_vida.py agente criar --conversa ${pai} --titulo 'Gráfico'` }) } }] });
    linha(l, 'tool', { tool_call_id: 'tb1', content: JSON.stringify({ output: JSON.stringify({ ok: true, trabalho: grafico, titulo: 'Gráfico de gastos por categoria' }), exit_code: 0 }) });
    linha(l, 'user', { content: 'e aí, como tá?' });
    linha(l, 'assistant', { content: 'O gráfico já existe, agora ele está testando na tela. Falta juntar ao app. Calma, artista não se apressa.' });
    return novos;
  }
  return { demorar: ms => { demora = ms; }, dizer: t => { falaFixa = t; }, parar: () => { for (const r of runs.values()) { r.parar = true; if (r.status === 'queued') { r.status = 'cancelled'; evento(r, 'run.cancelled'); } } }, apressar: () => { for (const r of runs.values()) r.pressa = true; }, noticias: n => { falharNoticias = n; }, decisoes, env: { HERMES_URL: url, HERMES_KEY: CHAVES.hermes, RAMI_KEY: CHAVES.rami, ...(UNA ? { RAMI_UNA: '1' } : {}) }, zerar, agentes, uso, estado: () => [...runs.values()].map(r => ({ id: r.id, sessao: r.sessao, status: r.status, input: r.input, doApp: String(r.bruto || '').slice(r.input.length), orientacoes: r.recebidas, modelo: r.modelo, esforco: r.esforco })), fechar() { limpar(); sv.closeAllConnections(); sv.close(); } };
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
