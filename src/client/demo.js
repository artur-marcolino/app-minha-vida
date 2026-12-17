/* Estela · versão de demonstração (branch demo-amigo).
   Não existe servidor de verdade: este arquivo responde no próprio navegador tudo o que o app pede em /api e /auth,
   e simula a Estela com respostas prontas. Os dados ficam só neste aparelho (localStorage). Nada sai daqui.
   Precisa ser o primeiro import do main.js, para trocar fetch/EventSource antes da ponte (api.js) rodar. */

import { samples } from './app/exemplo.js';

const CHAVE = 'demo.srv';
const MSG_DEMO = 'Na versão de demonstração isso não funciona.';
const agora = () => Date.now();
const atraso = ms => new Promise(r => setTimeout(r, ms));

/* ---------- "banco de dados" deste aparelho ---------- */
function novoEstado() {
  const t = agora();
  const c1 = 'api_demo_0001', c2 = 'api_demo_0002';
  // começa com os dados de exemplo do app já "na conta", para a Estela enxergar a agenda e as tarefas
  const ex = samples(), docs = {}, revs = {};
  for (const [mod, items] of Object.entries(ex)) { docs[mod] = { items }; revs[mod] = 1; }
  return {
    seq: 100,
    docs,
    revs,
    pref: null,
    conv: [
      { id: c1, titulo: 'O que cabe antes do dentista?', criada: t - 2 * 36e5, atualizada: t - 2 * 36e5 + 30000 },
      { id: c2, titulo: 'Ideias de presente para a Ana', criada: t - 26 * 36e5, atualizada: t - 26 * 36e5 + 40000 },
    ],
    msgs: {
      [c1]: [
        { id: 1, papel: 'dono', texto: 'O que cabe antes do dentista?', ferramentas: [], em: t - 2 * 36e5 },
        { id: 2, papel: 'hermes', texto: '', ferramentas: ['terminal'], em: t - 2 * 36e5 + 8000, pensamento: 'Quer saber o que dá para fazer antes das 16h. Vou olhar a agenda de hoje e as tarefas abertas.' },
        { id: 3, papel: 'hermes', texto: 'Você tem umas **três horas livres** antes do dentista. Cabem bem:\n\n- **13:30 · Renovar a CNH** (está atrasada, leva uns 40 min)\n- **14:30 · Enviar relatório mensal**\n\nQuer que eu reserve esses horários na agenda?', ferramentas: [], em: t - 2 * 36e5 + 22000, pensamento: 'Dentista às 16:00. Há duas tarefas curtas: renovar a CNH (atrasada) e enviar o relatório.', custo: { entrada: 41771, saida: 412, cacheLido: 30000, cacheGravado: 0, modelo: 'claude-opus-5-5', usd: 0.0673 } },
      ],
      [c2]: [
        { id: 4, papel: 'dono', texto: 'Me dá ideias de presente para a Ana, até 150 reais', ferramentas: [], em: t - 26 * 36e5 },
        { id: 5, papel: 'hermes', texto: 'Algumas ideias até **R$ 150**:\n\n1. **Livro** de um autor que ela já curte, com uma dedicatória\n2. **Kit de chás** ou cafés especiais\n3. **Planta** com um vaso bonito\n4. **Experiência**: ingresso de cinema ou show pequeno\n\nPosso criar uma tarefa \"Comprar presente da Ana\" para sábado, se quiser.', ferramentas: [], em: t - 26 * 36e5 + 40000, custo: { entrada: 18200, saida: 260, cacheLido: 12000, cacheGravado: 0, modelo: 'claude-opus-5-5', usd: 0.0381 } },
      ],
    },
    runs: {},
  };
}
let E;
function carregar() {
  try { E = JSON.parse(localStorage.getItem(CHAVE) || 'null'); } catch { E = null; }
  if (!E || typeof E !== 'object' || !E.msgs) { E = novoEstado(); salvar(); }
}
function salvar() { try { localStorage.setItem(CHAVE, JSON.stringify(E)); } catch { /* cheio: segue na memória */ } }
carregar();

const id = () => ++E.seq;
const resp = (obj, status = 200) => new Response(JSON.stringify(obj), { status, headers: { 'content-type': 'application/json' } });
const erro = (status, code, message) => resp({ error: { code, message } }, status);

/* ---------- Estela de mentira: respostas prontas ---------- */
const hojeISO = () => { const d = new Date(); return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`; };
const itens = mod => { const d = E.docs[mod]; return d && Array.isArray(d.items) ? d.items : []; };
const brl = n => 'R$ ' + Number(n || 0).toLocaleString('pt-BR', { minimumFractionDigits: 2, maximumFractionDigits: 2 });

function respostaPara(texto) {
  const t = String(texto || '').toLowerCase().normalize('NFD').replace(/[\u0300-\u036f]/g, '');
  const tem = (...ps) => ps.some(p => t.includes(p));
  if (tem('agenda', 'compromisso', 'hoje', 'dia', 'horario')) {
    const ev = itens('events').filter(e => e.date === hojeISO()).sort((a, b) => String(a.time).localeCompare(String(b.time)));
    const lista = ev.length ? ev.map(e => `- **${e.time || 'Dia todo'}** · ${e.title}`).join('\n') : '- Nada marcado para hoje.';
    return { ferramenta: 'terminal', pensamento: 'Pediu um resumo do dia. Vou ler a agenda de hoje no app.', texto: `Seu dia hoje:\n\n${lista}\n\nQuer que eu encaixe alguma tarefa nos horários livres?` };
  }
  if (tem('tarefa', 'fazer', 'pendente', 'lembrar')) {
    const ts = itens('tasks').filter(x => !x.done).slice(0, 6);
    const lista = ts.length ? ts.map(x => `- ${x.title}${x.due ? ` (${x.due.split('-').reverse().slice(0, 2).join('/')})` : ''}`).join('\n') : '- Nenhuma tarefa aberta.';
    return { ferramenta: 'terminal', pensamento: 'Vou olhar as tarefas abertas no app.', texto: `Tarefas abertas:\n\n${lista}\n\nNo app de verdade eu também crio, marco e reorganizo tarefas por aqui. Nesta demonstração eu só mostro.` };
  }
  if (tem('gasto', 'gastei', 'dinheiro', 'financ', 'conta', 'saldo', 'mes')) {
    const m = hojeISO().slice(0, 7);
    const tx = itens('tx').filter(x => String(x.date || '').startsWith(m));
    const sai = tx.filter(x => x.type === 'out').reduce((s, x) => s + (+x.amount || 0), 0);
    const entra = tx.filter(x => x.type === 'in').reduce((s, x) => s + (+x.amount || 0), 0);
    return { ferramenta: 'terminal', pensamento: 'Vou somar os lançamentos deste mês.', texto: `Neste mês:\n\n| | Valor |\n|---|---:|\n| Entradas | ${brl(entra)} |\n| Saídas | ${brl(sai)} |\n| **Sobra** | **${brl(entra - sai)}** |` };
  }
  if (tem('quem e voce', 'quem voce', 'o que voce faz', 'ajuda', 'consegue')) {
    return { pensamento: 'Quer saber o que eu faço.', texto: 'Eu sou a **Estela**, a assistente do app. No app de verdade eu:\n\n- leio e mudo tarefas, agenda, notas, hábitos e finanças\n- pesquiso na internet e mando arquivos aqui no chat\n- trabalho mesmo com o app fechado e aviso quando termino\n\nEsta é uma **versão de demonstração**: respondo com falas prontas. Tente perguntar *como está meu dia*, *minhas tarefas* ou *quanto gastei este mês*.' };
  }
  if (tem('oi', 'ola', 'bom dia', 'boa tarde', 'boa noite', 'eai', 'e ai')) {
    return { pensamento: 'Um cumprimento. Respondo e explico a demonstração.', texto: 'Oi! Eu sou a **Estela**. Esta é uma versão de demonstração do app, então minhas respostas são prontas. Tente: *como está meu dia?*, *minhas tarefas* ou *quanto gastei este mês?*' };
  }
  return { pensamento: 'Pedido fora das respostas prontas desta demonstração.', texto: 'Nesta **versão de demonstração** eu só tenho respostas prontas, então não consigo fazer isso agora. No app de verdade eu faria isso por você.\n\nTente: *como está meu dia?*, *minhas tarefas* ou *quanto gastei este mês?*' };
}

// monta a linha do tempo de uma execução: tempo (ms desde o início) de cada evento do fluxo
function eventosDaRun(r) {
  const ev = [];
  let ms = 900;
  if (r.ferramenta) {
    ev.push({ ms, nome: 'tool.started', dados: { tool: r.ferramenta, preview: 'minha_vida.py resumo' } });
    ms += 1400;
    ev.push({ ms, nome: 'tool.completed', dados: { tool: r.ferramenta } });
    ms += 300;
  }
  const pedacos = r.resposta.match(/\S+\s*/g) || [r.resposta];
  for (let i = 0; i < pedacos.length; i += 3) { ms += 70; ev.push({ ms, nome: 'message.delta', dados: { delta: pedacos.slice(i, i + 3).join('') } }); }
  ms += 200;
  ev.push({ ms, nome: 'run.completed', dados: { output: r.resposta } });
  return ev.map((e, i) => ({ ...e, id: i + 1 }));
}

// fecha execuções cujo tempo já passou (vale também depois de recarregar a página)
function assentar() {
  let mudou = false;
  for (const r of Object.values(E.runs)) {
    if (r.fim) continue;
    if (agora() >= r.criado + r.duracao) {
      r.fim = r.criado + r.duracao; r.status = 'completed'; mudou = true;
      const lista = E.msgs[r.conv] || (E.msgs[r.conv] = []);
      lista.push({ id: id(), papel: 'hermes', texto: r.resposta, ferramentas: r.ferramenta ? [r.ferramenta] : [], em: r.fim, pensamento: r.pensamento, custo: r.custo });
      const c = E.conv.find(x => x.id === r.conv); if (c) c.atualizada = r.fim;
    }
  }
  if (mudou) salvar();
}
const abertas = cid => Object.values(E.runs).filter(r => !r.fim && (!cid || r.conv === cid))
  .map(r => ({ run_id: r.id, conversa: r.conv, criado: r.criado, texto: r.texto, status: 'running', modo: r.modo || 'smart', offline: false }));

/* ---------- respostas de /api ---------- */
const USO = () => {
  const em = h => new Date(agora() + h * 36e5).toISOString();
  return {
    coletado: new Date().toISOString(), recebido: agora(), planos: [
      { id: 'claude', nome: 'Claude Max', janelas: [{ id: '5h', nome: '5 horas', usado: 18, renova: em(3) }, { id: 'semana', nome: 'Semana', usado: 42, renova: em(70) }] },
      { id: 'gpt', nome: 'ChatGPT Pro', janelas: [{ id: '5h', nome: '5 horas', usado: 6, renova: em(4) }, { id: 'semana', nome: 'Semana', usado: 23, renova: em(90) }] },
      { id: 'gemini', nome: 'Gemini Pro', janelas: [{ id: '5h', nome: '5 horas', usado: 11, renova: em(2) }, { id: 'semana', nome: 'Semana', usado: 30, renova: em(110) }] },
    ],
  };
};
const MODELOS = [
  { id: 'claude-opus-5-5', nome: 'Claude Opus 5.5', nota: 'O mais capaz', prov: 'anthropic', grupo: 'Claude' },
  { id: 'claude-sonnet-5-5', nome: 'Claude Sonnet 5.5', nota: 'Rápido e bom no dia a dia', prov: 'anthropic', grupo: 'Claude' },
  { id: 'claude-haiku-5-5', nome: 'Claude Haiku 5.5', nota: 'O mais rápido e econômico', prov: 'anthropic', grupo: 'Claude' },
  { id: 'gpt-6.3-astra', nome: 'GPT-6.3 Astra', nota: 'O mais capaz da OpenAI', prov: 'openai-codex', grupo: 'GPT' },
  { id: 'gpt-6.2-sol', nome: 'GPT-6.2 Sol', nota: 'Equilibrado', prov: 'openai-codex', grupo: 'GPT' },
  { id: 'gpt-6.1-terra', nome: 'GPT-6.1 Terra', nota: 'Rápido', prov: 'openai-codex', grupo: 'GPT' },
  { id: 'gpt-6-luna', nome: 'GPT-6 Luna', nota: 'O mais rápido e econômico', prov: 'openai-codex', grupo: 'GPT' },
];
const OPCOES = {
  claude: {
    modelos: [{ id: 'padrao', nome: 'Padrão do computador' }, ...MODELOS],
    esforcos: [{ id: 'padrao', nome: 'Padrão' }, { id: 'low', nome: 'Baixo' }, { id: 'medium', nome: 'Médio' }, { id: 'high', nome: 'Alto' }, { id: 'xhigh', nome: 'Muito alto' }, { id: 'max', nome: 'Máximo', so: 'anthropic' }],
  },
  gemini: {
    modelos: [{ id: 'auto', nome: 'Automático', nota: 'O Hermes escolhe' }, { id: 'neon', nome: 'Gemini 4 Neon', nota: 'Equilibrado, bom para código' }, { id: 'carbon', nome: 'Gemini 4 Carbon', nota: 'Mais leve' }, { id: 'hydrogen', nome: 'Gemini 4 Hydrogen', nota: 'O mais forte' }],
    esforcos: [{ id: 'low', nome: 'Baixo' }, { id: 'medium', nome: 'Médio' }, { id: 'high', nome: 'Alto' }, { id: 'xhigh', nome: 'Muito alto' }],
  },
  papeis: {
    funcoes: [{ id: 'planejar', nome: 'Planejar', nota: 'Entende o pedido e monta o plano' }, { id: 'revisar', nome: 'Revisar', nota: 'Confere o que o Gemini construiu' }],
    modelos: [{ id: 'auto', nome: 'Automático' }, ...MODELOS.map(({ id: i, nome, grupo }) => ({ id: i, nome, grupo }))],
  },
};
const PREF_PADRAO = { claude: { modelo: 'padrao', esforco: 'padrao' }, gemini: { modelo: 'auto', esforco: 'high' }, papeis: { planejar: 'auto', revisar: 'auto' } };

async function api(metodo, p, q, corpo) {
  assentar();
  let b = {};
  if (typeof corpo === 'string' && corpo) { try { b = JSON.parse(corpo); } catch { b = {}; } }

  if (p === '/api/me') return resp({ email: 'visitante@exemplo.invalid', name: 'Visitante', calendar: false, bank: false, zzz: false, hermes: true });

  // documentos do app (tarefas, agenda, notas...): guarda tudo aqui, sem conflito
  if (p === '/api/docs' && metodo === 'GET') return resp({ docs: E.docs, revs: E.revs, same: [] });
  let r = p.match(/^\/api\/docs\/([a-z]+)$/);
  if (r && metodo === 'PUT') {
    E.docs[r[1]] = b; E.revs[r[1]] = (E.revs[r[1]] || 0) + 1; salvar();
    return resp({ ok: true, rev: E.revs[r[1]] });
  }

  if (p === '/api/hermes/status') return resp({ configurado: true, online: true, latencia: 42, uso: USO() });
  if (p === '/api/hermes/alteracoes') return resp({ mudancas: [] });
  if (p === '/api/hermes/preferencias') {
    if (metodo === 'PUT') {
      const a = E.pref || PREF_PADRAO;
      E.pref = { claude: { ...a.claude, ...(b.claude || {}) }, gemini: { ...a.gemini, ...(b.gemini || {}) }, papeis: { ...a.papeis, ...(b.papeis || {}) } };
      salvar();
    }
    return resp({ preferencias: E.pref || PREF_PADRAO, opcoes: OPCOES });
  }
  if (p === '/api/hermes/push') return erro(503, 'demo', 'Avisos não funcionam na versão de demonstração.');
  if (p === '/api/hermes/orquestra') return erro(404, 'not_found', 'Não encontrado.');

  if (p === '/api/hermes/conversas' && metodo === 'GET') {
    const lista = [...E.conv].sort((a, c) => c.atualizada - a.atualizada).map(c => {
      const ab = abertas(c.id);
      return { ...c, trabalhando: ab.length > 0, fila: 0 };
    });
    return resp({ conversas: lista });
  }
  if (p === '/api/hermes/conversas' && metodo === 'POST') {
    const c = { id: 'api_demo_' + agora().toString(36), titulo: String(b.titulo || '').trim().slice(0, 80) || 'Nova conversa', criada: agora(), atualizada: agora() };
    E.conv.push(c); E.msgs[c.id] = []; salvar();
    return resp(c, 201);
  }
  r = p.match(/^\/api\/hermes\/conversas\/([^/]+)(\/[a-z]+)?$/);
  if (r) {
    const c = E.conv.find(x => x.id === decodeURIComponent(r[1]));
    if (!c) return erro(404, 'conversa_sumiu', 'Esta conversa não existe mais.');
    const sub = r[2] || '';
    if (!sub && metodo === 'PATCH') { c.titulo = String(b.titulo || '').trim().slice(0, 80) || c.titulo; salvar(); return resp({ ok: true }); }
    if (!sub && metodo === 'DELETE') { E.conv = E.conv.filter(x => x !== c); delete E.msgs[c.id]; salvar(); return resp({ ok: true }); }
    if (sub === '/mensagens') {
      const ms = E.msgs[c.id] || [];
      const total = ms.reduce((s, m) => s + (m.custo ? m.custo.usd : 0), 0);
      return resp({ conversa: { id: c.id, titulo: c.titulo }, mensagens: ms, arquivos: [], custoTotal: Math.round(total * 10000) / 10000 });
    }
    if (sub === '/execucoes') return resp({ execucoes: abertas(c.id) });
    if (sub === '/arquivos') return metodo === 'GET' ? resp({ arquivos: [] }) : erro(403, 'demo', 'Anexos não funcionam na versão de demonstração.');
    if (sub === '/enviar' && metodo === 'POST') {
      const texto = String(b.texto || '').trim();
      if (!texto) return erro(400, 'bad_request', b.anexos ? 'Anexos não funcionam na versão de demonstração.' : 'Mensagem vazia.');
      const resposta = respostaPara(texto);
      const run = {
        id: 'run_demo_' + agora().toString(36), conv: c.id, texto: texto.slice(0, 200), criado: agora(), modo: b.modo || 'smart',
        resposta: resposta.texto, pensamento: resposta.pensamento, ferramenta: resposta.ferramenta || null,
        custo: { entrada: 20000 + texto.length * 40, saida: Math.round(resposta.texto.length / 3.5), cacheLido: 15000, cacheGravado: 0, modelo: 'claude-opus-5-5', usd: Math.round((0.04 + resposta.texto.length * 0.00002) * 10000) / 10000 },
      };
      run.eventos = eventosDaRun({ resposta: run.resposta, ferramenta: run.ferramenta });
      run.duracao = run.eventos[run.eventos.length - 1].ms;
      E.runs[run.id] = run;
      (E.msgs[c.id] || (E.msgs[c.id] = [])).push({ id: id(), papel: 'dono', texto, ferramentas: [], em: run.criado });
      if (c.titulo === 'Nova conversa') c.titulo = texto.replace(/\s+/g, ' ').slice(0, 60);
      c.atualizada = run.criado;
      // guarda só as execuções recentes
      for (const k of Object.keys(E.runs)) if (E.runs[k].fim && agora() - E.runs[k].fim > 864e5) delete E.runs[k];
      salvar();
      return resp({ run_id: run.id, status: 'started', modo: run.modo }, 202);
    }
    return erro(404, 'not_found', 'Não encontrado.');
  }

  r = p.match(/^\/api\/hermes\/execucoes\/([^/]+)(\/[a-z]+)?$/);
  if (r) {
    const run = E.runs[decodeURIComponent(r[1])];
    if (!run) return erro(404, 'not_found', 'Execução não encontrada.');
    const sub = r[2] || '';
    if (!sub) return resp({ run_id: run.id, conversa: run.conv, status: run.fim ? run.status : 'running', saida: run.fim ? run.resposta : null, custo: run.fim ? run.custo : null });
    if (sub === '/passos') {
      const passou = agora() - run.criado;
      return resp({ passos: passou > 600 ? [{ em: run.criado + 600, pensamento: run.pensamento || '', ferramentas: run.ferramenta && passou > 900 ? [run.ferramenta] : [] }] : [] });
    }
    if (sub === '/parar') {
      if (!run.fim) { run.fim = agora(); run.status = 'cancelled'; salvar(); }
      for (const es of fontes) if (es._run === run.id) es._emitir({ id: 9999, nome: 'run.cancelled', dados: {} });
      return resp({ ok: true });
    }
    if (sub === '/aprovacao') return resp({ ok: true });
  }

  if (p === '/auth/logout' || p === '/auth/logout-all') { try { localStorage.removeItem(CHAVE); } catch { } carregar(); return resp({ ok: true }); }
  if (p.startsWith('/auth/')) return erro(403, 'demo', MSG_DEMO);
  if (p === '/api/rates') return erro(404, 'not_found', 'Sem taxas no servidor.'); // o app busca direto no Banco Central
  // Google Agenda de mentira: guarda os eventos aqui, no formato que a API do Google devolve
  r = p.match(/^\/api\/tool\/gcal\/([a-z_]+)$/);
  if (r) {
    const g = E.gcal || (E.gcal = []);
    const quando = (s, dia) => dia ? { date: String(s).slice(0, 10) } : { dateTime: String(s) };
    if (r[1] === 'list_events') return resp({ events: g });
    if (r[1] === 'create_event') {
      const ev = { id: 'demo' + agora().toString(36), summary: b.summary || '(sem título)', description: b.description || '', start: quando(b.startTime, b.allDay), end: quando(b.endTime, b.allDay), organizer: { self: true }, status: 'confirmed' };
      g.push(ev); salvar(); return resp(ev);
    }
    const ev = g.find(x => x.id === b.eventId);
    if (!ev) return erro(404, 'tool_error', 'Evento não encontrado.');
    if (r[1] === 'delete_event') { E.gcal = g.filter(x => x !== ev); salvar(); return resp({ ok: true }); }
    if (r[1] === 'update_event') {
      if (b.summary != null) ev.summary = b.summary;
      if (b.description != null) ev.description = b.description;
      if (b.startTime) { const dia = b.allDay ?? !!ev.start.date; ev.start = quando(b.startTime, dia); ev.end = quando(b.endTime || b.startTime, dia); }
      salvar(); return resp(ev);
    }
  }
  // banco, ZZZ, Google Agenda, arquivos: não existem aqui
  return erro(403, 'demo', MSG_DEMO);
}

/* ---------- troca o fetch ---------- */
const fetchOriginal = window.fetch.bind(window);
window.fetch = async (entrada, opts = {}) => {
  let url;
  try { url = new URL(typeof entrada === 'string' ? entrada : (entrada && entrada.url) || String(entrada), location.href); } catch { return fetchOriginal(entrada, opts); }
  if (url.origin !== location.origin || !/^\/(api|auth)\//.test(url.pathname)) return fetchOriginal(entrada, opts);
  const metodo = String(opts.method || (entrada && entrada.method) || 'GET').toUpperCase();
  await atraso(60 + Math.random() * 120);
  try { return await api(metodo, url.pathname, url.searchParams, opts.body); }
  catch (e) { return erro(500, 'demo_erro', 'Erro na demonstração: ' + (e && e.message)); }
};

/* ---------- troca o EventSource (fluxo ao vivo da resposta) ---------- */
const ESOriginal = window.EventSource;
const fontes = new Set();
class FonteDemo extends EventTarget {
  constructor(u) {
    super();
    this.url = String(u); this.readyState = 0; this.onopen = null; this.onmessage = null; this.onerror = null; this.withCredentials = false;
    const m = new URL(this.url, location.href).pathname.match(/^\/api\/hermes\/execucoes\/([^/]+)\/eventos$/);
    const desde = Number(new URL(this.url, location.href).searchParams.get('desde')) || 0;
    this._run = m ? decodeURIComponent(m[1]) : '';
    this._timers = [];
    fontes.add(this);
    setTimeout(() => this._abrir(desde), 30);
  }
  _abrir(desde) {
    if (this.readyState === 2) return;
    const run = E.runs[this._run];
    if (!run) { this.readyState = 2; this._evento('error', new Event('error')); return; }
    this.readyState = 1; this._evento('open', new Event('open'));
    for (const ev of run.eventos) {
      if (ev.id <= desde) continue;
      const espera = Math.max(0, run.criado + ev.ms - agora());
      this._timers.push(setTimeout(() => {
        if (ev.nome === 'run.completed') assentar();
        this._emitir(ev);
      }, espera));
    }
  }
  _emitir(ev) {
    if (this.readyState === 2) return;
    const me = new MessageEvent(ev.nome, { data: JSON.stringify({ event: ev.nome, timestamp: agora() / 1000, ...ev.dados }), lastEventId: String(ev.id) });
    this.dispatchEvent(me);
    if (/^run\./.test(ev.nome)) this.close();
  }
  _evento(tipo, e) { this.dispatchEvent(e); const h = this['on' + tipo]; if (typeof h === 'function') h.call(this, e); }
  close() { this.readyState = 2; for (const t of this._timers) clearTimeout(t); this._timers = []; fontes.delete(this); }
}
FonteDemo.CONNECTING = 0; FonteDemo.OPEN = 1; FonteDemo.CLOSED = 2;
window.EventSource = function (u, cfg) {
  const p = new URL(String(u), location.href);
  if (p.origin === location.origin && p.pathname.startsWith('/api/')) return new FonteDemo(u);
  return new ESOriginal(u, cfg);
};
Object.assign(window.EventSource, { CONNECTING: 0, OPEN: 1, CLOSED: 2 });

/* ---------- uploads (anexos e áudio vão por XMLHttpRequest): respondem que não funcionam aqui ---------- */
const XHROriginal = window.XMLHttpRequest;
window.XMLHttpRequest = function () {
  const x = new XHROriginal();
  const abrir = x.open;
  x.open = function (metodo, u, ...resto) {
    const p = new URL(String(u), location.href);
    if (p.origin === location.origin && /^\/(api|auth)\//.test(p.pathname)) {
      x.send = () => setTimeout(() => {
        Object.defineProperty(x, 'status', { value: 403 });
        Object.defineProperty(x, 'readyState', { value: 4 });
        Object.defineProperty(x, 'responseText', { value: JSON.stringify({ error: { code: 'demo', message: 'Anexos não funcionam na versão de demonstração.' } }) });
        Object.defineProperty(x, 'response', { value: x.responseText });
        x.dispatchEvent(new Event('load'));
        x.dispatchEvent(new Event('loadend'));
      }, 300);
      x.setRequestHeader = () => { };
      return;
    }
    return abrir.call(x, metodo, u, ...resto);
  };
  return x;
};
