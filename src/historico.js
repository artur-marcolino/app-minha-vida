// Minha Vida · histórico do Hermes para a tela do chat (funções puras, testadas em tools/test/historico.test.mjs).
//
// O Hermes grava cada etapa de uma resposta como uma linha: o texto, as ferramentas chamadas e, em linhas "tool",
// o resultado de cada uma. Aqui isso vira o que o chat mostra, na ordem em que aconteceu:
//   dono     {id, papel:'dono', texto, meio?, em}   meio = orientação mandada durante o trabalho
//   hermes   {id, papel:'hermes', texto, pensamento?, ferramentas:[nome], chamadas:[chamada], em}
//   sistema  {id, papel:'sistema', sub?:{id, resultados}, texto?, em}   aviso da máquina, nunca mensagem do dono
//   chamada  {id, nome, previa, comando?, saida?, erro?, fim?, fundo?, tarefas?, sub?, trabalho?}
//
// Comandos e saídas vão cortados e sem segredos: o chat mostra o trabalho, não é um terminal completo.

const MAX_PENSAMENTO = 4000;
const MAX_COMANDO = 800;
const MAX_SAIDA = 700;
const MAX_RESULTADO = 6000;
export const PREVIA_FERRAMENTA = 8000; // tool_preview_chars: cabe a lista de tarefas e o resultado de delegate_task

const str = (v, n) => String(v ?? '').slice(0, n);
const objeto = v => (v && typeof v === 'object' && !Array.isArray(v) ? v : null);
const lerJson = t => { try { return JSON.parse(t); } catch { return null; } };

const SEGREDOS = [
  [/\b(bearer\s+)[A-Za-z0-9._~+/=-]{12,}/gi, '$1***'],
  [/\b(sk-|ghp_|gho_|github_pat_|xox[abp]-|AIza|ya29\.|eyJ)[A-Za-z0-9._-]{12,}/g, '$1***'],
  [/((?:api[_-]?key|token|secret|senha|password|passwd)["']?\s*[:=]\s*["']?)[^\s"',;&]{6,}/gi, '$1***'],
  [/(:\/\/[^/\s:@]+:)[^@\s/]+@/g, '$1***@'],
];
export function semSegredos(t) {
  let s = String(t ?? '');
  for (const [re, por] of SEGREDOS) s = s.replace(re, por);
  return s;
}

const nomeArquivo = c => str(String(c || '').split(/[\\/]/).filter(Boolean).pop(), 80);
const umaLinha = t => String(t ?? '').replace(/\s+/g, ' ').trim();

// O que aparece ao lado do nome da ação: arquivo, busca, endereço ou comando.
function previaDe(nome, a) {
  if (!a) return '';
  if (a.path) return nomeArquivo(a.path);
  const lista = v => (Array.isArray(v) ? v[0] : v);
  let v = a.command ?? a.query ?? lista(a.urls) ?? a.url ?? a.pattern ?? a.name ?? a.goal ?? lista(a.queries) ?? a.action ?? '';
  if (nome === 'browser_exec' || nome === 'execute_code' || nome.endsWith('ctx_execute')) v = String(a.code || '').split('\n')[0].replace(/^\s*(#|\/\/)\s*/, '');
  return str(semSegredos(umaLinha(typeof v === 'object' ? '' : v)), 160);
}
function comandoDe(a) {
  if (!a) return '';
  const c = typeof a.command === 'string' ? a.command : typeof a.code === 'string' ? a.code : '';
  if (c) return str(semSegredos(c), MAX_COMANDO);
  const pares = Object.entries(a).filter(([, v]) => v !== '' && v != null).map(([k, v]) => `${k}: ${typeof v === 'string' ? v : JSON.stringify(v)}`);
  return str(semSegredos(pares.join('\n')), MAX_COMANDO);
}

// tool_call embrulha ferramentas carregadas sob demanda: o chat mostra a de dentro.
function chamadaDe(t) {
  let nome = str(t?.function?.name, 80);
  if (!nome) return null;
  let args = t.function.arguments;
  args = objeto(typeof args === 'string' ? lerJson(args) : args);
  if (nome === 'tool_call' && Array.isArray(args?.calls) && args.calls[0]?.name) {
    nome = str(args.calls[0].name, 80);
    const dentro = args.calls[0].arguments;
    args = objeto(typeof dentro === 'string' ? lerJson(dentro) : dentro);
  }
  const c = { id: str(t.id || t.call_id, 120), nome, previa: previaDe(nome, args), comando: comandoDe(args) };
  if (nome === 'terminal' && args?.background === true) c.fundo = true;
  if (nome === 'delegate_task' && Array.isArray(args?.tasks) && (!args.action || args.action === 'spawn')) {
    c.sub = { id: '', metas: args.tasks.slice(0, 10).map(x => str(umaLinha(x?.goal), 240)) };
  }
  return c;
}

const ESTADOS_TAREFA = new Set(['pending', 'in_progress', 'completed', 'cancelled']);
function tarefasDe(o) {
  if (!Array.isArray(o?.todos)) return null;
  return o.todos.slice(0, 60).map(t => ({ texto: str(umaLinha(t?.content), 240), estado: ESTADOS_TAREFA.has(t?.status) ? t.status : 'pending' })).filter(t => t.texto);
}

// Falhou? Mesma regra do Hermes: código de saída diferente de zero, campo error ou success:false.
function falhou(o, texto) {
  if (o) return !!(o.error || (Number.isFinite(o.exit_code) && o.exit_code !== 0) || o.success === false);
  return /^\s*(error|erro|traceback|blocked)\b/i.test(texto) || /"exit_code":\s*-?[1-9]/.test(texto);
}

// O Hermes embrulha o que vem de fora: <untrusted_tool_result source="…">aviso, linha em branco, conteúdo</…>
function semEmbrulho(t) {
  const m = t.match(/^<untrusted_tool_result[^>]*>\n[^\n]*\n\n([^]*?)\n?<\/untrusted_tool_result>/);
  return m ? m[1] : t;
}

function aplicarResultado(c, m) {
  const texto = semEmbrulho(typeof m.content === 'string' ? m.content : JSON.stringify(m.content ?? ''));
  let o = objeto(lerJson(texto));
  // ferramenta de MCP: o resultado de verdade é um texto JSON dentro de result ou error
  const dentro = o && typeof (o.result ?? o.error) === 'string' ? objeto(lerJson(o.result ?? o.error)) : null;
  if (dentro) o = { ...dentro, ...(dentro.erro ? { error: dentro.erro } : {}) };
  c.fim = m.timestamp ? Math.round(m.timestamp * 1000) : 0;
  if (falhou(o, texto)) c.erro = true;
  if (c.nome.endsWith('passar_ao_hermes') && o?.trabalho) { c.trabalho = { id: str(o.trabalho, 80), titulo: str(o.titulo, 80) }; return; }
  if (c.nome === 'terminal' && /minha_vida\.py\S*\s+agente\s+criar\b/.test(c.comando || '')) { const t = objeto(lerJson(String(o?.output || '').trim())); if (t?.trabalho) { c.trabalho = { id: str(t.trabalho, 80), titulo: str(t.titulo, 80) }; return; } }
  if (c.nome === 'todo_list') { const t = tarefasDe(o); if (t) { c.tarefas = t; return; } }
  if (c.sub) {
    if (o?.delegation_id) c.sub.id = str(o.delegation_id, 80);
    if (Array.isArray(o?.goals) && o.goals.length) c.sub.metas = o.goals.slice(0, 10).map(g => str(umaLinha(g), 240));
    // delegação que respondeu na hora: os resultados já vêm aqui
    if (Array.isArray(o?.results)) {
      c.sub.resultados = o.results.slice(0, 10).map((r, i) => ({
        n: i + 1, meta: c.sub.metas[i] || '', ok: r?.status === 'completed', estado: str(r?.status, 30),
        ms: Math.round((Number(r?.duration_seconds) || 0) * 1000), texto: str(semSegredos(r?.summary || r?.error || ''), MAX_RESULTADO),
      }));
    }
    if (o?.delegation_id || c.sub.resultados) return;
    delete c.sub; // a delegação foi recusada: vira uma etapa comum, com o erro
  }
  const saida = typeof o?.output === 'string' && (o.output || !o.error) ? o.output
    : typeof o?.error === 'string' && o.error ? o.error
    : typeof o?.content === 'string' ? o.content : texto;
  c.saida = str(semSegredos(saida).trim(), MAX_SAIDA);
}

// "[ASYNC DELEGATION BATCH COMPLETE — deleg_x]" com um bloco "--- ✓ TASK 1/2: meta (status=…, …s) ---" por subagente.
export function lerDelegacao(texto) {
  const t = String(texto || '');
  const id = (t.match(/\bdeleg_[A-Za-z0-9]+/) || [''])[0];
  const re = /^--- (\S+) TASK (\d+)\/(\d+): (.*?)\s*\(status=([a-z_]+)[^)\n]*?(?:([\d.]+)s)?\) ---$/gm;
  const cab = [...t.matchAll(re)];
  const resultados = cab.slice(0, 10).map((m, i) => ({
    n: Number(m[2]), meta: str(umaLinha(m[4]), 240), ok: m[5] === 'completed', estado: m[5], ms: Math.round((Number(m[6]) || 0) * 1000),
    texto: str(semSegredos(t.slice(m.index + m[0].length, cab[i + 1]?.index ?? t.length)).replace(/^Full live transcript.*$/gm, '').trim(), MAX_RESULTADO),
  }));
  if (!resultados.length) {
    const corpo = t.replace(/^\[[^\]\n]*\]\s*/, '').replace(/^Full live transcript.*$/gm, '').trim();
    const est = (t.match(/\bstatus[=:]\s*([a-z_]+)/i) || [])[1] || '';
    resultados.push({ n: 1, meta: '', ok: !/fail|error|timeout|cancel/i.test(est), estado: est || 'completed', ms: 0, texto: str(semSegredos(corpo), MAX_RESULTADO) });
  }
  return { id, resultados };
}

// As mensagens do próprio dono também chegam marcadas (display_kind = internal_notification quando entram pela API),
// então o campo sozinho não basta: o que decide é o tipo específico ou o cabeçalho que só a máquina escreve.
const CABECALHO_MAQUINA = /^\[(ASYNC DELEGATION|IMPORTANT: Background process|Background process|SYSTEM\b|System note|CONTEXT COMPACTION)/;
const TIPOS_MAQUINA = new Set(['async_delegation_complete', 'auto_continue', 'model_switch', 'personality_switch', 'process_complete']);
export function autorDaMensagem(m) {
  if (m.role !== 'user') return m.role;
  if (m.display_kind === 'hidden') return 'oculta';
  const texto = typeof m.content === 'string' ? m.content : '';
  if (TIPOS_MAQUINA.has(m.display_kind)) return 'sistema';
  if (m.display_kind && CABECALHO_MAQUINA.test(texto)) return 'sistema';
  return 'dono';
}

// Mensagens que o próprio app manda para a conversa continuar (não foram escritas pelo dono).
export const MARCA_APP = '[[app]]';
// Destas, a que conta o fim de um agente (textoDoAviso, em rami.js) ou pede o crivo dela (servidor/oficina/crivo.mjs): a resposta é uma mensagem nova da Rami, não a continuação da anterior.
const NOTICIA = /^\[\[app\]\] (?:O (?:agente|trabalho) "|Oficina noturna: )/;
export const ehNoticia = texto => NOTICIA.test(String(texto || ''));

// O que só vale para uma mensagem (hora, agentes, anexos, voz) vai no fim dela, neste bloco, e nunca nas instruções: elas vêm antes da conversa, e uma letra
// trocada ali faz o modelo regravar a conversa inteira. O Hermes guarda a mensagem como foi mandada, então quem lê o histórico dele tira o bloco com semEstado.
// A primeira linha faz parte da marca: o que o dono escrever ou colar com [[app:estado]] continua aparecendo.
const BLOCO = /\s*\[\[app:estado\]\]\nEscrito pelo app, não pelo dono\.(?:(?!\[\[app:estado\]\])[^])*?\n\[\[\/app:estado\]\]/g;
export const comEstado = (texto, estado) => (estado ? `${texto}\n\n[[app:estado]]\nEscrito pelo app, não pelo dono. ${estado.replace(/app:estado(?=\]\])/g, 'app estado')}\n[[/app:estado]]` : texto);
export const semEstado = texto => String(texto ?? '').replace(BLOCO, '');

// Entre 30/12/2026 e a troca do motor da compressão (servidor/fala-guardada 0.3.0), o Hermes mostrava como mensagem dele as notas de uma conversa que já tinha um resumo comum.
const NOTAS_DO_MOTOR = /^\s*\[ANOTAÇÕES DO TRABALHO ATÉ AQUI\]\n[^]*\n\[O TRABALHO DE CADA RESPOSTA, EM UMA LINHA POR PASSO\]\n[^]*\n\[FIM\]\s*$/;

const pensamentoDe = m => str(typeof m.reasoning === 'string' && m.reasoning.trim() ? m.reasoning
  : typeof m.reasoning_content === 'string' ? m.reasoning_content : '', MAX_PENSAMENTO).trim();

/** @param {any[]} lista linhas cruas, em ordem @param {(t:string)=>string} [limpar] tira marcadores do texto do Hermes */
export function limparMensagens(lista, limpar = t => t) {
  const out = [];
  const porId = new Map();
  let separa = false, emNoticia = false; // a próxima fala da Rami começa uma mensagem nova
  for (const m of Array.isArray(lista) ? lista : []) {
    if (!m) continue;
    if (m.role === 'tool') {
      const c = porId.get(str(m.tool_call_id, 120));
      if (c) aplicarResultado(c, m);
      continue;
    }
    const em = m.timestamp ? Math.round(m.timestamp * 1000) : null;
    if (m.role === 'user') {
      const texto = typeof m.content === 'string' ? semEstado(m.content) : '';
      const autor = autorDaMensagem(m);
      if (!texto.trim() || autor === 'oculta' || NOTAS_DO_MOTOR.test(texto)) continue;
      if (texto.startsWith(MARCA_APP)) { const n = ehNoticia(texto); separa = n || emNoticia; emNoticia = n; continue; }
      if (autor === 'dono') {
        if (m.display_kind !== 'steer') separa = emNoticia = false;
        const item = { id: m.id, papel: 'dono', texto, ferramentas: [], em };
        // orientação mandada no meio do trabalho (/steer): o Hermes grava com uma moldura própria
        if (m.display_kind === 'steer') {
          item.meio = true;
          item.texto = texto.replace(/^\[OUT-OF-BAND USER MESSAGE[^\]]*\]\s*/, '').replace(/\s*\[\/OUT-OF-BAND USER MESSAGE\]\s*$/, '');
        }
        out.push(item);
        continue;
      }
      const item = { id: m.id, papel: 'sistema', texto: '', ferramentas: [], em };
      if (m.display_kind === 'async_delegation_complete' || texto.startsWith('[ASYNC DELEGATION')) item.sub = lerDelegacao(texto);
      else item.texto = str(semSegredos(umaLinha(texto.replace(/^\[([^\]\n]*)\]/, '$1'))), 300);
      out.push(item);
      continue;
    }
    if (m.role !== 'assistant' || m.display_kind === 'hidden') continue;
    const texto = typeof m.content === 'string' ? limpar(m.content) : '';
    const chamadas = (Array.isArray(m.tool_calls) ? m.tool_calls : []).map(chamadaDe).filter(Boolean);
    for (const c of chamadas) if (c.id) porId.set(c.id, c);
    const pensamento = pensamentoDe(m);
    if (!texto.trim() && !chamadas.length && !pensamento) continue;
    const item = { id: m.id, papel: 'hermes', texto, ferramentas: chamadas.map(c => c.nome), em };
    if (chamadas.length) item.chamadas = chamadas;
    if (pensamento) item.pensamento = pensamento;
    if (separa) { item.noticia = true; separa = false; }
    out.push(item);
  }
  return out;
}

/** Põe no lugar as mensagens que o servidor escreveu em nome da Rami (hermes_recados), sem partir uma resposta ao meio. */
export function juntarRecados(msgs, recados) {
  const out = [...msgs];
  for (const r of [...(recados || [])].sort((a, b) => a.em - b.em)) {
    let i = out.findIndex(m => (m.em || 0) > r.em && ((m.papel === 'dono' && !m.meio) || m.noticia));
    if (i < 0) i = out.length;
    const depois = out[i];
    if (depois?.papel === 'hermes') depois.noticia = true;
    out.splice(i, 0, { id: 'rec-' + r.id, papel: 'hermes', texto: r.texto, ferramentas: [], em: r.em, noticia: true });
  }
  return out;
}

// Delegações despachadas nesta lista que ainda não devolveram o resultado.
export function delegacoesAbertas(msgs) {
  const abertas = new Set();
  for (const m of msgs || []) {
    for (const c of m.chamadas || []) if (c.sub?.id && !c.sub.resultados) abertas.add(c.sub.id);
    if (m.sub?.id) abertas.delete(m.sub.id);
  }
  return [...abertas];
}
