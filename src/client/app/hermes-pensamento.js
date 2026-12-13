// Minha Vida · Hermes: pensamento, etapas e custo (funções puras, testadas em node).
// O histórico do Hermes grava cada etapa de uma resposta como uma mensagem própria (pensamento, ferramenta, texto).
// Aqui elas viram um turno só, com a lista de passos para o bloco "Pensou por…" e o custo de referência na API.

const num = v => (typeof v === 'number' && Number.isFinite(v) ? v : null);

// "≈ US$ 0,18" · "< US$ 0,01" · '' quando não há dado (nunca "US$ 0,00")
export function fmtCusto(usd) {
  const v = num(usd);
  if (v == null || v <= 0) return '';
  if (v < 0.01) return '< US$ 0,01';
  return '≈ US$ ' + v.toLocaleString('pt-BR', { minimumFractionDigits: 2, maximumFractionDigits: 2 });
}

// tokens: 41771 -> "41,8 mil"; 980 -> "980"; 1250000 -> "1,25 mi"
export function fmtTokens(n) {
  const v = num(n);
  if (v == null || v <= 0) return '0';
  if (v < 1000) return String(Math.round(v));
  if (v < 1e6) return (v / 1000).toLocaleString('pt-BR', { maximumFractionDigits: 1 }) + ' mil';
  return (v / 1e6).toLocaleString('pt-BR', { maximumFractionDigits: 2 }) + ' mi';
}

// 800 -> "1 s"; 12000 -> "12 s"; 72000 -> "1 min 12 s"; 3600000 -> "60 min"
export function fmtDuracao(ms) {
  const v = num(ms);
  if (v == null || v < 0) return '';
  const s = Math.max(1, Math.round(v / 1000));
  if (s < 60) return s + ' s';
  const m = Math.floor(s / 60), r = s % 60;
  return r ? `${m} min ${r} s` : `${m} min`;
}

// Junta mensagens seguidas do Hermes num turno: texto emendado, ferramentas sem repetir, passos em ordem
// (cada passo = o que o modelo pensou e as ferramentas que chamou naquela etapa), custo da última que tiver,
// e a duração desde a mensagem do dono que começou o turno. Bolhas ao vivo não se misturam.
export function juntarTurnos(list) {
  const out = [];
  let donoEm = null;
  for (const m of Array.isArray(list) ? list : []) {
    if (!m) continue;
    if (m.papel === 'dono') { donoEm = num(m.em); out.push({ ...m }); continue; }
    const passo = (m.pensamento || (m.ferramentas && m.ferramentas.length))
      ? { pensamento: m.pensamento || '', ferramentas: [...(m.ferramentas || [])], em: num(m.em) }
      : null;
    const prev = out[out.length - 1];
    if (prev && prev.papel === 'hermes' && !prev.live && !m.live) {
      prev.texto = [String(prev.texto || '').trim(), String(m.texto || '').trim()].filter(Boolean).join('\n\n');
      for (const f of m.ferramentas || []) if (!prev.ferramentas.includes(f)) prev.ferramentas.push(f);
      if (passo) prev.passos.push(passo);
      if (m.custo) prev.custo = m.custo;
      prev.em = m.em || prev.em;
      prev.id = m.id;
    } else {
      const novo = { ...m, ferramentas: [...(m.ferramentas || [])], passos: passo ? [passo] : [] };
      if (!m.live) novo.inicioTurno = donoEm;
      out.push(novo);
    }
    const ult = out[out.length - 1];
    if (!ult.live && ult.inicioTurno != null && num(ult.em) != null) ult.duracao = Math.max(0, ult.em - ult.inicioTurno);
  }
  return out;
}

// Linha do tempo ao vivo: pensamentos vindos da sondagem de /passos + etapas de ferramenta do fluxo (SSE).
// O fluxo é a fonte das ferramentas; as ferramentas da sondagem só entram se o fluxo não trouxe nenhuma
// (ex.: reabriu o app no meio da resposta). Ordenado pelo tempo.
export function linhaDoTempo(etapas, passos) {
  const itens = [];
  const sse = Array.isArray(etapas) ? etapas : [];
  for (const e of sse) itens.push({ tipo: 'ferramenta', tool: e.tool, prev: e.prev || '', ini: num(e.ini), fim: num(e.fim), erro: !!e.erro, t: num(e.ini) ?? 0 });
  for (const p of Array.isArray(passos) ? passos : []) {
    const t = num(p.em) ?? 0;
    if (p.pensamento) itens.push({ tipo: 'pensamento', texto: p.pensamento, t: t - 1 }); // o pensamento vem antes da ferramenta da mesma etapa
    if (!sse.length) for (const f of p.ferramentas || []) itens.push({ tipo: 'ferramenta', tool: f, prev: '', ini: t, fim: t, erro: false, t });
  }
  return itens.sort((a, b) => a.t - b.t);
}

// Texto do resumo recolhido: "Pensou por 42 s · 5 etapas" / "Pensamento e etapas"
export function resumoPassos(passos, duracaoMs) {
  const lista = Array.isArray(passos) ? passos : [];
  const etapas = lista.reduce((n, p) => n + ((p.ferramentas && p.ferramentas.length) || 0), 0);
  const pensou = lista.some(p => p.pensamento);
  const dur = num(duracaoMs) != null && duracaoMs > 0 ? fmtDuracao(duracaoMs) : '';
  const base = dur ? (pensou ? 'Pensou por ' : 'Trabalhou por ') + dur : (pensou ? 'Pensamento' : 'Etapas');
  return etapas ? `${base} · ${etapas} ${etapas === 1 ? 'etapa' : 'etapas'}` : base;
}

// O último trecho do pensamento, para a linha "pensando agora" (sem quebras, curto)
export function ultimoPensamento(passos, max = 220) {
  const lista = Array.isArray(passos) ? passos : [];
  for (let i = lista.length - 1; i >= 0; i--) {
    const t = String(lista[i].pensamento || '').replace(/\s+/g, ' ').trim();
    if (t) return t.length > max ? '…' + t.slice(t.length - max + 1) : t;
  }
  return '';
}
