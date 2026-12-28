// Minha Vida · os avisos do próprio app no celular, que não vêm de uma conversa. A ronda (src/push.js) confere a cada minuto e entrega.
// Só o app novo entende (versao >= 3 no registro do aparelho): { aviso: { id, titulo, texto, abrir } }. A 1.7.0 não recebe.
import { readDoc } from './store.js';
import { hoje } from './agente.js';
import { somaDias, vale } from './shared/vr.ts';
import { ocorrencias } from './shared/compromissos.ts';
import { diaPorExtenso, reais } from './vr.js';

const HORA = 3600e3;
const horaAqui = agora => new Date(agora - 3 * HORA).getUTCHours(); // Brasília não tem horário de verão desde 2019
const AMOSTRA = 7; // com menos de uma semana de registro o ritmo ainda não diz nada

/** Guarda o aviso, se este fato ainda não foi avisado. */
export async function avisar(env, { id, titulo, texto, abrir = '', ate }, agora) {
  const r = await env.DB.prepare('INSERT INTO avisos_app (id, em, titulo, texto, abrir, ate) VALUES (?, ?, ?, ?, ?, ?) ON CONFLICT(id) DO NOTHING').bind(id, agora, titulo, texto, abrir, ate).run();
  return !!r.meta.changes;
}

async function vr(env, agora) {
  const h = horaAqui(agora), dia = hoje(new Date(agora));
  if (h < 8 || h >= 22) return;
  const items = (await readDoc(env, 'vr'))?.doc?.items;
  const v = Array.isArray(items) && vale(items, dia); // null = ele ainda não disse o dia da recarga
  if (!v || v.estado !== 'acima' || v.amostra < AMOSTRA) return;
  const acaba = somaDias(dia, v.fim[1]), antes = Math.round((Date.parse(v.ate) - Date.parse(acaba)) / 864e5);
  await avisar(env, { id: 'vr-' + v.mes, titulo: 'VR', abrir: 'vr', ate: agora + 24 * HORA, texto: `Neste ritmo, acaba ${diaPorExtenso(acaba)}, ${antes} ${antes === 1 ? 'dia' : 'dias'} antes da recarga. Restam ${reais(v.saldo)}: dá ${reais(v.porDia)} por dia.` }, agora);
}

const TARDE = 12 * HORA; // o servidor ficou fora do ar na hora: ainda vale avisar até meio dia depois
const horaDe = (dia, hora) => Date.parse(`${dia}T${hora}:00-03:00`);
const porExtenso = h => h.replace(/^0/, '').replace(':00', 'h').replace(':', 'h');
const lista = async (env, mod) => { const l = (await readDoc(env, mod))?.doc?.items; return Array.isArray(l) ? l.filter(x => x && !x.ex) : []; };

/** Lembrete com hora: avisa na hora. Mudou a hora, avisa de novo; já feito ou criado depois da hora, não avisa. */
async function lembretes(env, agora) {
  for (const l of await lista(env, 'lembretes')) {
    if (l.done || !l.date || !l.time) continue;
    const t = horaDe(l.date, l.time);
    if (t <= agora && t > agora - TARDE && !(l.criado > t)) await avisar(env, { id: `lem-${l.id}-${l.date}T${l.time}`, titulo: 'Lembrete', texto: String(l.title || 'Lembrete').slice(0, 300), abrir: 'dia:' + l.date, ate: agora + TARDE }, agora);
  }
}

/** Compromisso que está só no app: o Google não conhece, então o aviso é nosso. Os do Google quem avisa é o Google Agenda. */
async function compromissos(env, agora) {
  for (const e of await lista(env, 'events')) {
    if (!Array.isArray(e.avisos) && !e.exc) continue;
    const longe = Math.max(0, ...(e.avisos || []), ...Object.values(e.exc || {}).flatMap(x => x?.avisos || []));
    for (const o of ocorrencias(e, hoje(new Date(agora - HORA)), hoje(new Date(agora + longe * 60e3 + HORA)))) {
      if (!o.time || !Array.isArray(o.avisos)) continue;
      const t = horaDe(o.date, o.time);
      for (const n of o.avisos) { const em = t - n * 60e3; if (em <= agora && em > agora - 15 * 60e3 && agora < t + 60e3) await avisar(env, { id: `ev-${e.id}-${o.date}T${o.time}-${n}`, titulo: String(o.title || 'Compromisso').slice(0, 120), texto: `${o.date === hoje(new Date(agora)) ? 'Às' : `${diaPorExtenso(o.date).replace(/^n[ao] /, '')}, às`} ${porExtenso(o.time)}${o.local ? `, ${o.local}` : ''}`.replace(/^./, c => c.toUpperCase()), abrir: 'dia:' + o.date, ate: t + 15 * 60e3 }, agora); }
    }
  }
}

const CONFERE = [vr, lembretes, compromissos];
export async function conferirAvisos(env, agora = Date.now()) {
  for (const f of CONFERE) try { await f(env, agora); } catch (e) { console.error('aviso do app', f.name, e && (e.code || e.message) || 'erro'); }
}
