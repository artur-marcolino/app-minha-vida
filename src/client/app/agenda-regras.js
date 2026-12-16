// Estela · regras puras da Agenda (sem DOM), testadas em tools/test/agenda.test.mjs.
import { addDays, norm, pad, parse, ymd } from './base.js';

// Um compromisso é "rotina" quando o mesmo título começa em duas ou mais datas
// diferentes perto do período olhado (academia, aula semanal, reunião fixa).
// Eventos de vários dias do Google contam uma vez só (mesma data de início).
// Aniversários e datas anuais não se repetem nessa janela e continuam aparecendo.
export function rotinas(evs, hoje, raio = 28) {
  const de = addDays(hoje, -raio), ate = addDays(hoje, raio), datas = new Map();
  for (const e of evs) {
    if (!e || !e.date || e.date < de || e.date > ate) continue;
    const k = norm(e.title || '');
    if (!k) continue;
    if (!datas.has(k)) datas.set(k, new Set());
    datas.get(k).add(e.sdate || e.date);
  }
  return new Set([...datas].filter(([, d]) => d.size >= 2).map(([k]) => k));
}

// Compromissos importantes de amanhã até hoje+dias, sem rotina, um por evento
// (o de vários dias aparece só no primeiro dia visível, com a data final).
export function importantes(evs, hoje, dias = 14) {
  const fim = addDays(hoje, dias), rot = rotinas(evs, hoje), vistos = new Set(), out = [];
  const ord = [...evs].filter(e => e && e.date > hoje && e.date <= fim)
    .sort((a, b) => a.date.localeCompare(b.date) || (a.time || '').localeCompare(b.time || ''));
  for (const e of ord) {
    if (rot.has(norm(e.title || ''))) continue;
    const id = e.gid ? 'g:' + e.gid : e.id || e.date + '|' + e.title;
    if (vistos.has(id)) continue;
    vistos.add(id);
    const ultimo = e.allDay && e.edate ? addDays(e.edate, -1) : '';
    out.push({ ...e, ate: ultimo && ultimo > e.date ? ultimo : '' });
  }
  return out;
}

// Agrupa por data, na ordem.
export function porDia(list) {
  const g = [];
  for (const e of list) {
    const u = g[g.length - 1];
    if (u && u.date === e.date) u.items.push(e); else g.push({ date: e.date, items: [e] });
  }
  return g;
}

// Tempo restante até um horário 'HH:MM' no mesmo dia (ex.: 'em 2h50', 'em 25min', 'agora').
export function faltaHM(hm, agoraHM) {
  if (!hm || !agoraHM || !hm.includes(':') || !agoraHM.includes(':')) return '';
  const [h, m] = hm.split(':').map(Number);
  const [ah, am] = agoraHM.split(':').map(Number);
  if (!Number.isFinite(h) || !Number.isFinite(m) || !Number.isFinite(ah) || !Number.isFinite(am)) return '';
  const diff = (h * 60 + m) - (ah * 60 + am);
  if (diff <= 0) return 'agora';
  if (diff < 60) return `em ${diff}min`;
  const hrs = Math.floor(diff / 60);
  const mins = diff % 60;
  return mins ? `em ${hrs}h${pad(mins)}` : `em ${hrs}h`;
}

// Sete dias (domingo a sábado) da semana que contém a data ISO informada.
export function diasSemana(sel) {
  const d = parse(sel);
  const ws = addDays(sel, -d.getDay());
  return Array.from({ length: 7 }, (_, i) => addDays(ws, i));
}

// Células da grade mensal (35 ou 42 dias, sempre começando no domingo).
export function gradeMes(y, mo) {
  const first = new Date(y, mo - 1, 1);
  const lastDay = new Date(y, mo, 0).getDate();
  const lead = first.getDay();
  const total = lead + lastDay > 35 ? 42 : 35;
  const start = addDays(ymd(first), -lead);
  return Array.from({ length: total }, (_, i) => addDays(start, i));
}
