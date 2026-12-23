// Minha Vida · a resposta da Rami como uma linha do tempo (funções puras, testadas em node).
//
// Uma resposta é uma lista de blocos, na ordem em que as coisas aconteceram:
//   {t:'texto', texto}
//   {t:'pensou', id, texto}
//   {t:'etapa', id, tool, previa, comando, saida, ini, fim, erro, fundo}
//   {t:'tarefas', id, itens:[{texto, estado}]}            uma por resposta, atualizada no lugar
//   {t:'sub', id, deleg, n, meta, ini, fim, ok, estado, texto}   um por subagente
//   {t:'trabalho', id, trab, titulo, origem}               pedido passado ao Hermes; o estado vem à parte (hermes-linha.js)
//   {t:'voce', texto}                                      orientação mandada durante o trabalho
//   {t:'aprovar', id, run_id, comando, motivo, estado, busy, err}
//   {t:'nota', texto}                                      aviso da máquina
// O histórico (blocosDeMensagem) e o fluxo ao vivo (aplicarEvento) montam os mesmos blocos, e fundir() junta os dois:
// por isso fechar e reabrir o app no meio do trabalho mostra a mesma tela.

const ms = v => (Number(v) > 0 ? Math.round(Number(v) * 1000) : 0);
const compacta = t => String(t || '').replace(/\s+/g, ' ').trim();

export const textoDosBlocos = blocos => (blocos || []).filter(b => b.t === 'texto').map(b => b.texto.trim()).filter(Boolean).join('\n\n');

function porTarefas(blocos, itens, id) {
  const b = blocos.find(x => x.t === 'tarefas');
  if (b) b.itens = itens; else if (itens.length) blocos.push({ t: 'tarefas', id: 'lista-' + id, itens });
}

const cartao = (c, i, em) => {
  const r = c.sub.resultados?.find(x => x.n === i + 1);
  const ini = em || c.fim || 0;
  return { t: 'sub', id: `${c.id}#${i + 1}`, deleg: c.sub.id, n: i + 1, meta: c.sub.metas[i], ini, fim: r ? ini + (r.ms || 1) : 0, ok: r ? r.ok : true, estado: r?.estado || '', texto: r?.texto || '' };
};

// Blocos de uma linha do histórico (ver src/historico.js), acrescentados a `blocos`.
export function blocosDeMensagem(blocos, m) {
  if (m.papel === 'dono') { if (m.texto) blocos.push({ t: 'voce', texto: m.texto }); return blocos; }
  if (m.papel === 'sistema') {
    if (m.sub) entregarSub(blocos, m.sub, m.em);
    else if (m.texto) blocos.push({ t: 'nota', texto: m.texto });
    return blocos;
  }
  if (m.pensamento) blocos.push({ t: 'pensou', id: 'p-' + m.id, texto: m.pensamento });
  if (m.texto && m.texto.trim()) blocos.push({ t: 'texto', texto: m.texto });
  for (const c of m.chamadas || []) {
    if (c.tarefas) { porTarefas(blocos, c.tarefas, c.id); continue; }
    if (c.nome === 'todo_list' && !c.erro) continue; // ainda sem resultado: a lista entra quando ele chegar
    if (c.trabalho) { blocos.push({ t: 'trabalho', id: 'tb-' + c.trabalho.id, trab: c.trabalho.id, titulo: c.trabalho.titulo, origem: c.id }); continue; }
    if (c.sub) { c.sub.metas.forEach((_, i) => blocos.push(cartao(c, i, m.em))); continue; }
    blocos.push({ t: 'etapa', id: c.id, tool: c.nome, previa: c.previa || '', comando: c.comando || '', saida: c.saida || '', ini: m.em || 0, fim: c.fim || 0, erro: !!c.erro, fundo: !!c.fundo });
  }
  return blocos;
}

// Resultado que chegou depois: preenche os cartões da mesma delegação ou, se eles não estão aqui, cria os seus.
// Devolve true quando encontrou os cartões.
export function entregarSub(blocos, sub, em, criar = true) {
  let achou = false;
  for (const r of sub.resultados || []) {
    const b = blocos.find(x => x.t === 'sub' && x.deleg === sub.id && (x.n === r.n) && !x.fim)
      || blocos.find(x => x.t === 'sub' && x.deleg === sub.id && x.n === r.n);
    if (b) {
      achou = true;
      Object.assign(b, { ok: r.ok, estado: r.estado, texto: r.texto, fim: r.ms && b.ini ? b.ini + r.ms : em || b.ini || 1 });
      if (!b.meta) b.meta = r.meta;
    } else if (criar) {
      blocos.push({ t: 'sub', id: `${sub.id}#${r.n}`, deleg: sub.id, n: r.n, meta: r.meta, ini: em && r.ms ? em - r.ms : em || 1, fim: em || 1, ok: r.ok, estado: r.estado, texto: r.texto });
    }
  }
  return achou;
}

// Um evento do fluxo ao vivo. Devolve true se algo mudou.
export function aplicarEvento(blocos, ev, d) {
  const ult = blocos[blocos.length - 1];
  if (ev === 'message.delta') {
    const delta = typeof d.delta === 'string' ? d.delta : typeof d.text === 'string' ? d.text : '';
    if (!delta) return false;
    if (ult?.t === 'texto') ult.texto += delta;
    else if (delta.trim()) blocos.push({ t: 'texto', texto: delta.replace(/^\s+/, '') });
    else return false;
    return true;
  }
  if (ev === 'message.interim') {
    const texto = String(d.text || '').trim();
    // already_streamed: o mesmo texto já veio em message.delta
    if (!texto || d.already_streamed || (ult?.t === 'texto' && compacta(ult.texto).endsWith(compacta(texto)))) return false;
    blocos.push({ t: 'texto', texto });
    return true;
  }
  if (ev === 'reasoning.available') {
    const texto = String(d.text || '').trim();
    if (!texto || blocos.some(b => b.t === 'pensou' && compacta(b.texto).startsWith(compacta(texto)))) return false;
    blocos.push({ t: 'pensou', id: 'pv-' + (d.seq ?? blocos.length), texto });
    return true;
  }
  if (ev === 'tool.started') {
    const tool = String(d.tool || d.name || 'ferramenta');
    const id = String(d.tool_call_id || `sem-id-${d.seq ?? blocos.length}`);
    if (blocos.some(b => b.id === id || b.origem === id || String(b.id).startsWith(id + '#'))) return false;
    // a lista de tarefas aparece como lista, não como etapa; o conteúdo vem do histórico logo em seguida
    if (tool === 'todo_list') return false;
    blocos.push({ t: 'etapa', id, tool, previa: compacta(d.preview).slice(0, 160), comando: '', saida: '', ini: ms(d.timestamp) || Date.now(), fim: 0, erro: false, fundo: false });
    return true;
  }
  if (ev === 'tool.completed' || ev === 'tool.failed') {
    const id = d.tool_call_id && String(d.tool_call_id);
    // Sem id (Hermes antigo), sobra o nome: fecha a mais antiga ainda aberta.
    const b = id ? blocos.find(x => x.t === 'etapa' && x.id === id) : blocos.find(x => x.t === 'etapa' && !x.fim && x.tool === (d.tool || d.name));
    if (!b) return false;
    b.fim = ms(d.timestamp) || Date.now();
    b.erro = ev === 'tool.failed' || d.error === true || (typeof d.error === 'string' && !!d.error);
    if (d.preview && !b.saida) b.saida = String(d.preview).slice(0, 700);
    return true;
  }
  return false;
}

// Junta o que já foi gravado (H) com o que chegou ao vivo (V). O gravado manda na ordem e nos detalhes;
// do vivo sobra o que ainda não foi gravado, mais o que só existe nele (pedidos de aprovação).
export function fundir(gravados, vivos) {
  const out = gravados.map(b => ({ ...b }));
  if (!out.length) return vivos;
  const casa = v => {
    if (v.t === 'texto') {
      const t = compacta(v.texto);
      // reaberto no meio de uma frase, o fluxo traz só o final dela: também vale estar contido
      return out.findLastIndex(h => { const g = compacta(h.texto); return h.t === 'texto' && t && (g.startsWith(t) || t.startsWith(g) || (t.length > 3 && g.includes(t))); });
    }
    if (v.t === 'pensou') return out.findIndex(h => h.t === 'pensou' && compacta(h.texto).startsWith(compacta(v.texto).slice(0, 80)));
    if (v.t === 'voce') return out.findIndex(h => h.t === 'voce' && compacta(h.texto) === compacta(v.texto));
    if (v.t === 'tarefas') return out.findIndex(h => h.t === 'tarefas');
    return out.findIndex(h => h.id === v.id || h.origem === v.id || String(h.id).startsWith(v.id + '#') || (h.t === 'tarefas' && h.id === 'lista-' + v.id));
  };
  let pos = 0;
  for (const v of vivos) {
    const i = casa(v);
    if (i < 0) { out.splice(pos, 0, v); pos++; continue; }
    const h = out[i];
    if (h.t === 'etapa' && v.t === 'etapa') {
      if (!h.fim) h.fim = v.fim;
      if (v.erro) h.erro = true;
      if (!h.saida) h.saida = v.saida;
      if (v.ini) h.ini = v.ini;
    }
    if (h.t === 'sub' && v.t === 'sub' && !h.fim && v.fim) out[i] = { ...v };
    if (h.t === 'texto' && v.texto.length > h.texto.length) h.texto = v.texto;
    // os cartões de uma delegação entram todos no lugar da etapa que os criou
    let f = i;
    while (h.t === 'sub' && out[f + 1]?.t === 'sub' && out[f + 1].deleg === h.deleg) f++;
    pos = Math.max(pos, f + 1);
  }
  return out;
}

// Agrupa para desenhar: ações e raciocínios seguidos viram um grupo que se recolhe.
export function agrupar(blocos) {
  const out = [];
  for (const b of blocos || []) {
    const junta = b.t === 'etapa' || b.t === 'pensou';
    const g = out[out.length - 1];
    if (junta && g?.t === 'grupo') g.itens.push(b);
    else if (junta) out.push({ t: 'grupo', id: b.id, itens: [b] });
    else out.push(b);
  }
  return out;
}

const plural = (n, um, varios) => `${n} ${n === 1 ? um : varios}`;
export function duracaoCurta(v) {
  const s = Math.round((v || 0) / 1000);
  if (s < 1) return '';
  if (s < 60) return `${s} s`;
  if (s < 3600) return `${Math.floor(s / 60)} min${s % 60 && s < 600 ? ` ${s % 60} s` : ''}`;
  return `${Math.floor(s / 3600)} h ${Math.floor(s % 3600 / 60)} min`;
}
// "12 etapas, 3 min, 1 falhou"
export function resumoGrupo(itens) {
  const et = itens.filter(b => b.t === 'etapa');
  if (!et.length) return 'Raciocínio';
  const ini = Math.min(...et.map(b => b.ini || Infinity)), fim = Math.max(...et.map(b => b.fim || 0));
  const falhas = et.filter(b => b.erro).length;
  return [plural(et.length, 'etapa', 'etapas'), Number.isFinite(ini) && fim > ini ? duracaoCurta(fim - ini) : '', falhas ? plural(falhas, 'falhou', 'falharam') : ''].filter(Boolean).join(', ');
}

/* ---------- o nome de cada ação em português ---------- */
// [fazendo, feito]; o detalhe (arquivo, busca, comando) vai ao lado.
const VERBOS = {
  read_file: ['Lendo', 'Leu'], write_file: ['Escrevendo', 'Escreveu'], patch: ['Editando', 'Editou'], edit_file: ['Editando', 'Editou'],
  search_files: ['Procurando', 'Procurou'], list_files: ['Listando', 'Listou'],
  web_search: ['Pesquisando', 'Pesquisou'], web_extract: ['Lendo a página', 'Leu a página'], fetch: ['Consultando', 'Consultou'],
  browser_exec: ['Usando o navegador', 'Usou o navegador'], browser_navigate: ['Abrindo', 'Abriu'], browser_snapshot: ['Lendo a página', 'Leu a página'],
  browser_click: ['Clicando na página', 'Clicou na página'], browser_cdp: ['Conferindo a página', 'Conferiu a página'], browser_vault: ['Preenchendo o login', 'Preencheu o login'],
  terminal: ['Rodando', 'Rodou'], execute_code: ['Processando dados', 'Processou os dados'], process_manage: ['Acompanhando o processo', 'Acompanhou o processo'],
  skill_view: ['Consultando o guia', 'Consultou o guia'], skills_list: ['Vendo os guias', 'Viu os guias'], skill_manage: ['Atualizando um guia', 'Atualizou um guia'],
  memory: ['Atualizando a memória', 'Atualizou a memória'], session_search: ['Procurando em conversas antigas', 'Procurou em conversas antigas'],
  delegate_task: ['Chamando subagentes', 'Chamou subagentes'], vision_analyze: ['Olhando a imagem', 'Olhou a imagem'], computer_use: ['Usando o computador', 'Usou o computador'],
  cronjob_manage: ['Agendando', 'Agendou'], schedule_cronjob: ['Agendando', 'Agendou'], tool_search: ['Procurando a ferramenta certa', 'Procurou a ferramenta certa'],
  tool_describe: ['Preparando a ferramenta', 'Preparou a ferramenta'], text_to_speech: ['Gerando áudio', 'Gerou o áudio'], todo_list: ['Atualizando a lista', 'Atualizou a lista'],
};
const SEM_DETALHE = new Set(['memory', 'browser_click', 'browser_snapshot', 'browser_cdp', 'browser_vault', 'delegate_task', 'vision_analyze', 'computer_use', 'tool_describe', 'tool_search', 'process_manage', 'skills_list', 'todo_list']);
// Conversa da Rami com os agentes dela: o comando cru não interessa a ninguém (toque na linha para vê-lo).
const SO_NOME = /minha_vida\.py["']?\s+(?:agente|anotar)\b/;
const COMANDOS = [
  [/minha_vida\.py["']?\s+agente\s+criar\b/, 'Chamando um agente', 'Chamou um agente'],
  [/minha_vida\.py["']?\s+agente\s+corrigir\b/, 'Corrigindo o agente', 'Corrigiu o agente'],
  [/minha_vida\.py["']?\s+agente\s+parar\b/, 'Parando o agente', 'Parou o agente'],
  [/minha_vida\.py["']?\s+agente\s+(?:ver|listar)\b/, 'Vendo os agentes', 'Viu os agentes'],
  [/minha_vida\.py["']?\s+anotar\b/, 'Anotando sobre você', 'Anotou sobre você'],
  [/minha_vida\.py["']?\s+agenda-criar\b/i, 'Agendando o compromisso', 'Agendou o compromisso'],
  [/minha_vida\.py["']?\s+agenda\b/i, 'Consultando a agenda', 'Consultou a agenda'],
  [/arquivo transcrever\b/i, 'Transcrevendo o áudio', 'Transcreveu o áudio'],
  [/arquivo enviar\b/i, 'Enviando o arquivo', 'Enviou o arquivo'],
  [/arquivo baixar\b/i, 'Abrindo o anexo', 'Abriu o anexo'],
  [/\blistar tasks\b/i, 'Conferindo as tarefas', 'Conferiu as tarefas'],
  [/\blistar notes\b/i, 'Lendo as notas', 'Leu as notas'],
  [/\blistar (tx|bills)\b/i, 'Conferindo as finanças', 'Conferiu as finanças'],
  [/\bcriar tasks\b/i, 'Criando a tarefa', 'Criou a tarefa'],
  [/\bcriar notes\b/i, 'Salvando a nota', 'Salvou a nota'],
  [/\b(?:npm (?:run )?test|pytest|node --test)\b/, 'Rodando os testes', 'Rodou os testes'],
  [/\bnpm run build\b/, 'Montando o app', 'Montou o app'],
  [/\b(?:npm run deploy|wrangler deploy)\b/, 'Publicando o app', 'Publicou o app'],
  [/\bgit (?:commit|push)\b/, 'Guardando as mudanças', 'Guardou as mudanças'],
  [/\bgit (?:status|diff|log)\b/, 'Conferindo as mudanças', 'Conferiu as mudanças'],
  [/\bff(?:mpeg|probe)\b/, 'Analisando a mídia', 'Analisou a mídia'],
];
const DO_APP = {
  resumo_do_dia: ['Vendo o seu dia', 'Viu o seu dia'], consultar: ['Consultando o app', 'Consultou o app'], agenda: ['Consultando a agenda', 'Consultou a agenda'],
  criar_evento: ['Criando o evento', 'Criou o evento'], criar_tarefa: ['Anotando a tarefa', 'Anotou a tarefa'], passar_ao_hermes: ['Passando ao Hermes', 'Passou ao Hermes'],
};
const MCP = { codegraph: ['Consultando o mapa do código', 'Consultou o mapa do código'], context_mode: ['Processando dados', 'Processou os dados'] };

// {nome, detalhe} de uma etapa: "Lendo" + "hermes.js", "Rodando os testes" + "npm test"
export function nomeDaEtapa(b) {
  const feito = b.fim || b.erro ? 1 : 0;
  let par = VERBOS[b.tool], detalhe = b.previa || '';
  if (['terminal', 'bash', 'shell'].includes(b.tool)) {
    const c = COMANDOS.find(([re]) => re.test(b.comando || detalhe));
    par = c ? [c[1], c[2]] : VERBOS.terminal;
    if (SO_NOME.test(b.comando || detalhe)) detalhe = '';
    if (b.fundo) par = ['Deixando em segundo plano', 'Deixou em segundo plano'];
  }
  const doApp = String(b.tool).match(/^mcp__app__(\w+)$/);
  if (doApp && DO_APP[doApp[1]]) { par = DO_APP[doApp[1]]; detalhe = ''; }
  if (!par) {
    const mcp = Object.keys(MCP).find(k => String(b.tool).startsWith('mcp__' + k));
    par = mcp ? MCP[mcp] : ['Usando ' + String(b.tool).replace(/^mcp__/, '').replace(/_+/g, ' '), 'Usou ' + String(b.tool).replace(/^mcp__/, '').replace(/_+/g, ' ')];
  }
  if (SEM_DETALHE.has(b.tool)) detalhe = '';
  if (/^web_extract|^fetch|^browser_navigate/.test(b.tool)) detalhe = detalhe.replace(/^https?:\/\/(www\.)?/, '').replace(/[?#].*$/, '');
  if (b.tool === 'web_search' || b.tool === 'search_files') detalhe = detalhe ? `“${detalhe}”` : '';
  return { nome: par[feito], detalhe };
}

// O que a linha "trabalhando" diz agora, olhando os blocos de trás para a frente.
export function fazendoAgora(blocos) {
  const abertas = (blocos || []).filter(b => b.t === 'etapa' && !b.fim);
  if (abertas.length) {
    const { nome, detalhe } = nomeDaEtapa(abertas[abertas.length - 1]);
    return [nome, detalhe].filter(Boolean).join(' ') + (abertas.length > 1 ? ` e mais ${abertas.length - 1}` : '');
  }
  const ult = (blocos || [])[blocos.length - 1];
  return ult?.t === 'texto' ? 'Escrevendo' : 'Pensando';
}
export const subsAbertos = blocos => (blocos || []).filter(b => b.t === 'sub' && !b.fim);
