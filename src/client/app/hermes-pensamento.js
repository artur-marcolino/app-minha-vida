// Minha Vida · Hermes: pensamento, etapas e custo (funções puras, testadas em node).
// O histórico do Hermes grava cada etapa de uma resposta como uma mensagem própria (pensamento, ferramenta, texto).
// Aqui elas viram um turno só, com a lista de passos para o bloco "Pensou por…" e o custo de referência na API.

import { blocosDeMensagem, entregarSub } from './hermes-blocos.js';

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

// `noticia` = a Rami contando o fim de um agente: começa um turno novo, com a hora dela, em vez de grudar na resposta anterior.
// Junta mensagens seguidas do Hermes num turno: texto emendado, ferramentas sem repetir, passos em ordem
// (cada passo = o que o modelo pensou e as ferramentas que chamou naquela etapa), custo da última que tiver,
// e a duração desde a mensagem do dono que começou o turno. Bolhas ao vivo não se misturam.
// Cada turno leva também `blocos`, a linha do tempo que a tela desenha (hermes-blocos.js).
export function juntarTurnos(list) {
  const out = [];
  const donoEm = {}; // por voz: Rami e Hermes respondem ao mesmo tempo
  for (const m of Array.isArray(list) ? list : []) {
    if (!m) continue;
    let prev = out[out.length - 1];
    // a outra voz falou no meio desta resposta (a última etapa dela foi uma ferramenta, então ainda não tinha acabado):
    // a resposta segue inteira, no fim, como apareceu ao vivo
    if (m.papel === 'hermes' && !m.live && m.com && prev && prev.com && prev.com !== m.com) {
      const i = out.findLastIndex(t => t.com === m.com);
      if (i >= 0 && out[i].papel === 'hermes' && !out[i].live && out[i].aberta) { prev = out.splice(i, 1)[0]; out.push(prev); }
    }
    // Rami e Hermes em seguida são duas respostas, cada uma com o seu nome
    const continua = prev && prev.papel === 'hermes' && !prev.live && !m.live && !m.noticia && (m.papel === 'sistema' || prev.com === m.com);
    // orientação no meio do trabalho faz parte da resposta em andamento
    if (m.papel === 'dono' && m.meio && continua) { blocosDeMensagem(prev.blocos, m); continue; }
    if (m.papel === 'dono') { donoEm[m.com || ''] = num(m.em); out.push({ ...m }); continue; }
    if (m.papel === 'sistema' && m.sub) {
      // o resultado de um subagente volta para o cartão dele, mesmo que a conversa já tenha andado
      const dono = out.findLast(t => t.blocos && entregarSub(t.blocos, m.sub, m.em, false));
      if (dono) continue;
    }
    const passo = (m.pensamento || (m.ferramentas && m.ferramentas.length))
      ? { pensamento: m.pensamento || '', ferramentas: [...(m.ferramentas || [])], em: num(m.em) }
      : null;
    if (continua) {
      prev.texto = [String(prev.texto || '').trim(), m.papel === 'sistema' ? '' : String(m.texto || '').trim()].filter(Boolean).join('\n\n');
      for (const f of m.ferramentas || []) if (!prev.ferramentas.includes(f)) prev.ferramentas.push(f);
      if (passo) prev.passos.push(passo);
      if (m.custo) prev.custo = m.custo;
      prev.em = m.em || prev.em;
      prev.id = m.id;
      blocosDeMensagem(prev.blocos, m);
    } else {
      const novo = { ...m, papel: 'hermes', texto: m.papel === 'sistema' ? '' : m.texto, ferramentas: [...(m.ferramentas || [])], passos: passo ? [passo] : [] };
      novo.blocos = m.live ? m.blocos || [] : blocosDeMensagem([], m);
      if (!m.live) novo.inicioTurno = m.noticia ? null : donoEm[m.com || ''] ?? null;
      out.push(novo);
    }
    const ult = out[out.length - 1];
    if (m.papel === 'hermes') ult.aberta = !!(m.ferramentas && m.ferramentas.length);
    if (!ult.live && ult.inicioTurno != null && num(ult.em) != null) ult.duracao = Math.max(0, ult.em - ult.inicioTurno);
  }
  return out;
}

// Texto do resumo recolhido: "Pensou por 42 s · 5 etapas" / "Pensamento e etapas"
export function resumoPassos(passos, duracaoMs, blocos) {
  const lista = Array.isArray(passos) ? passos : [];
  // o mesmo número que a linha do tempo mostra: a lista de tarefas e os subagentes não são etapas
  const etapas = blocos ? blocos.filter(b => b.t === 'etapa').length : lista.reduce((n, p) => n + ((p.ferramentas && p.ferramentas.length) || 0), 0);
  const pensou = lista.some(p => p.pensamento);
  const dur = num(duracaoMs) != null && duracaoMs > 0 ? fmtDuracao(duracaoMs) : '';
  const base = dur ? (pensou ? 'Pensou por ' : 'Trabalhou por ') + dur : (pensou ? 'Pensamento' : 'Etapas');
  return etapas ? `${base} · ${etapas} ${etapas === 1 ? 'etapa' : 'etapas'}` : base;
}
