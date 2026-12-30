// Minha Vida · Agenda do app novo: várias agendas do Google, repetição (este, os próximos, todos), local, aviso e id escolhido pelo aparelho.
// As rotas antigas (/api/tool/gcal/*) continuam iguais para a 1.7.0 e para a web.
//
//   GET  /api/agenda/agendas            as agendas da conta. Sem a permissão nova, só a principal, com falta_permissao
//   POST /api/agenda/eventos            { de, ate, agendas: [ids] }  dias inteiros, ate incluído
//   POST /api/agenda/criar              { op, id, agenda, ...campos, avisar? }
//   POST /api/agenda/mudar              { op, agenda, id, serie?, original?, alcance?, novo?, para?, avisar?, campos }
//   POST /api/agenda/apagar             { op, agenda, id, serie?, original?, alcance?, avisar? }
//
// campos: titulo, nota, local, avisos (null = o padrão da agenda; [] = nenhum; [30] = minutos antes), repete (shared/repeticao.ts; null = não repete)
//         e, sempre juntos, dia, hora ('' = dia inteiro), fim, diaFim (último dia).
// alcance: 'este' (padrão), 'seguintes' (precisa de novo = id da série que nasce) ou 'todos'.
// op: um número por mudança. A fila do aparelho pode repetir o pedido sem medo: o segundo só devolve o resultado do primeiro.
// Erros: 502 google_fora = tente depois; 403 needs_reauth = entrar de novo; o resto é recusa, e a mudança volta na tela.
import { HttpError } from './http.js';
import { cai, deRegra, domingo, dow, entre, mais, paraRegra, until } from './shared/repeticao.ts';

const TZ = 'America/Sao_Paulo', DIA = /^\d{4}-\d{2}-\d{2}$/, HORA = /^([01]\d|2[0-3]):[0-5]\d$/, ID = /^[a-v0-9]{5,64}$/, OP = /^[A-Za-z0-9_-]{6,80}$/;
const MAX_AGENDAS = 30, MAX_PAGINAS = 6, MEIO = 36e5; // depois de uma hora, o pedido repetido olha a série de novo: ele pode ter mudado outra coisa
const diaBom = d => { try { return DIA.test(d) && mais(d, 0) === d; } catch { return false; } };
const falha = (m, s = 400, c = 'bad_request') => new HttpError(s, c, m);
const str = (v, n) => String(v ?? '').slice(0, n);
const evento = s => { s = String(s || ''); if (!/^[A-Za-z0-9_\-@.:]{1,1024}$/.test(s)) throw falha('Evento inválido.'); return s; };
const agendaId = s => { s = String(s || 'primary'); if (s.length > 320 || /[\s/]/.test(s)) throw falha('Agenda inválida.'); return s; };
const base = (a, ...resto) => '/calendars/' + [agendaId(a), 'events', ...resto].map(encodeURIComponent).join('/');
const sai = v => ({ sendUpdates: v === true ? 'all' : v === false ? 'none' : undefined });
const rfc = (dia, hora = '00:00') => `${dia}T${hora}:00-03:00`;
const umaHora = h => Number(h.slice(0, 2)) >= 23 ? '23:59' : `${String(Number(h.slice(0, 2)) + 1).padStart(2, '0')}${h.slice(2)}`;

/** O Google fora do ar, lento ou pedindo calma não é recusa: quem pediu tenta de novo depois. */
async function tentar(gapi, ...a) {
  try { return await gapi(...a); }
  catch (e) {
    if (e.code === 'needs_reauth') throw e;
    if (e instanceof HttpError && e.google && e.google < 500 && e.google !== 429 && !/rate ?limit|quota/i.test(e.message)) throw e;
    if (e instanceof HttpError && !e.google && e.status < 500) throw e;
    throw new HttpError(502, 'google_fora', 'O Google não respondeu agora.');
  }
}

/* ---------- ler ---------- */
export async function listarAgendas(env, g) {
  const nome = await env.DB.prepare('SELECT email, name FROM owner WHERE id = 1').first(), itens = []; let pageToken;
  try { for (let i = 0; i < 4; i++) { const j = await g('GET', '/users/me/calendarList', null, { maxResults: '250', pageToken }); itens.push(...(j.items || [])); if (!(pageToken = j.nextPageToken)) break; } }
  catch (e) {
    if (e.code !== 'needs_reauth' || !/permiss/i.test(e.message)) throw e; // a agenda funciona, só a lista é que pede a permissão nova
    return { falta_permissao: true, agendas: [{ id: 'primary', nome: nome?.name || nome?.email || 'Google', conta: nome?.email || '', cor: '', principal: true, escreve: true, avisos: [] }] };
  }
  return { falta_permissao: false, agendas: itens.filter(c => !c.deleted && c.accessRole !== 'freeBusyReader').map(c => ({
    id: c.primary ? 'primary' : c.id, nome: str(c.summaryOverride || (c.primary && c.summary === c.id && nome?.name) || c.summary, 200), conta: nome?.email || '', cor: c.backgroundColor || '', principal: !!c.primary, escreve: ['owner', 'writer', 'writerWithoutPrivateAccess'].includes(c.accessRole),
    avisos: (c.defaultReminders || []).filter(r => r.method === 'popup').map(r => r.minutes).sort((x, y) => x - y), ...(/#holiday@/.test(c.id) ? { feriados: true } : {}), ...(c.hidden || c.selected === false ? { oculta_no_google: true } : {}),
  })).sort((a, b) => b.principal - a.principal || b.escreve - a.escreve || a.nome.localeCompare(b.nome, 'pt-BR')) };
}

const horario = (ini, fim) => {
  if (ini.dateTime) return { dia: ini.dateTime.slice(0, 10), hora: ini.dateTime.slice(11, 16), fim: (fim?.dateTime || ini.dateTime).slice(11, 16), diaFim: (fim?.dateTime || ini.dateTime).slice(0, 10) };
  return { dia: ini.date, hora: '', fim: '', diaFim: fim?.date > ini.date ? mais(fim.date, -1) : ini.date };
};
const quandoEra = t => t ? (t.dateTime ? aqui(t.dateTime) : t.date) : '';
/** AAAA-MM-DDTHH:MM no horário daqui, venha em que fuso vier. */
const aqui = s => /Z$/.test(s) || !/-03:00$/.test(s) && /[+-]\d\d:\d\d$/.test(s) ? new Date(Date.parse(s) - 3 * 36e5).toISOString().slice(0, 16) : s.slice(0, 16);
const local = t => t?.dateTime ? { ...t, dateTime: aqui(t.dateTime) } : t;

/* ---------- série criada em outro fuso: a regra vale lá, e a hora daqui anda com o horário de verão de lá ---------- */
const relogio = (t, tz) => new Date(t).toLocaleString('sv-SE', { timeZone: tz }).replace(' ', 'T'); // AAAA-MM-DDTHH:MM:SS
const instante = (w, tz) => { let t = Date.parse(w + 'Z'); for (let i = 0; i < 3; i++) t += Date.parse(w + 'Z') - Date.parse(relogio(t, tz) + 'Z'); return t; };
const daqui = t => aqui(new Date(t).toISOString());
/** null = vale o horário daqui. outroDia = em alguma época do ano ela cai aqui num dia e lá em outro: "toda quarta" de lá pode ser terça aqui. */
function outroFuso(m) {
  const tz = m.start?.timeZone; if (!m.start?.dateTime || !tz || tz === TZ) return null;
  try {
    const t0 = Date.parse(m.start.dateTime), hora = relogio(t0, tz).slice(10), v = [0, 182].map(n => { const la = relogio(t0 + n * 864e5, tz).slice(0, 10) + hora; return [la.slice(0, 16), daqui(instante(la, tz))]; });
    return v.every(([la, ca]) => la === ca) ? null : { outroDia: v.some(([la, ca]) => la.slice(0, 10) !== ca.slice(0, 10)) };
  } catch { return null; } // fuso que este computador não conhece
}
const lerRegra = m => { const r = deRegra(m.recurrence, horario(local(m.start), local(m.end)).dia); return r && r.f !== 'outra' && outroFuso(m)?.outroDia ? { f: 'outra', texto: m.recurrence.find(l => /^RRULE:/i.test(l)) } : r; };
const dura = e => Date.parse(e.end.dateTime || e.end.date) - Date.parse(e.start.dateTime || e.start.date);

function mostrar(e, agenda, regras) {
  const org = e.organizer, r = e.reminders;
  return {
    id: e.id, agenda, titulo: e.summary || '', nota: e.description || '', local: e.location || '', link: e.htmlLink || '', video: e.hangoutLink || e.conferenceData?.entryPoints?.find(x => x.entryPointType === 'video')?.uri || '',
    ...horario(local(e.start), local(e.end)), organizo: !org || !!org.self || !!e.guestsCanModify, ...(org && !org.self ? { organizador: str(org.displayName || org.email, 120) } : {}),
    convidados: (e.attendees || []).filter(x => !x.self && !x.resource).length, avisos: r && r.useDefault === false ? (r.overrides || []).filter(x => x.method === 'popup').map(x => x.minutes).sort((x, y) => x - y) : null,
    ...(e.recurringEventId ? { serie: e.recurringEventId, original: quandoEra(e.originalStartTime) || quandoEra(e.start), repete: regras.get(e.recurringEventId) || { f: 'outra' } } : {}),
    ...((e.attendees || []).find(x => x.self)?.responseStatus === 'declined' ? { recusado: true } : {}),
  };
}

async function listarEventos(g, a) {
  if (!diaBom(a.de) || !diaBom(a.ate) || a.ate < a.de || entre(a.de, a.ate) > 800) throw falha('Período inválido.');
  const ids = [...new Set((Array.isArray(a.agendas) && a.agendas.length ? a.agendas : ['primary']).map(agendaId))].slice(0, MAX_AGENDAS), q = { timeMin: rfc(a.de), timeMax: rfc(mais(a.ate, 1)), maxResults: '250', timeZone: TZ };
  const paginas = async (id, mais) => { const l = []; let pageToken; for (let i = 0; i < MAX_PAGINAS; i++) { const j = await g('GET', base(id), null, { ...q, ...mais, pageToken }); l.push(...(j.items || [])); if (!(pageToken = j.nextPageToken)) break; } return l; };
  const falhas = [], erros = [];
  const partes = await Promise.all(ids.map(async id => {
    try { // as ocorrências, e à parte as séries, que é onde está a regra da repetição
      const [soltos, series] = await Promise.all([paginas(id, { singleEvents: 'true', orderBy: 'startTime' }), paginas(id, { singleEvents: 'false' })]);
      const regras = new Map(series.filter(e => e.recurrence).map(e => [e.id, lerRegra(e)]));
      return soltos.filter(e => e.status !== 'cancelled' && e.start).map(e => mostrar(e, id, regras));
    } catch (e) { falhas.push({ agenda: id, codigo: e.code || 'erro' }); erros.push(e); return []; }
  }));
  if (erros.length === ids.length) throw erros.find(e => e.code === 'needs_reauth') || erros[0];
  return { de: a.de, ate: a.ate, eventos: partes.flat().filter(e => e.dia <= a.ate && e.diaFim >= a.de).sort((x, y) => (x.dia + x.hora).localeCompare(y.dia + y.hora)), falhas };
}

/* ---------- escrever ---------- */
function quando(c, inteiroAntes) {
  if (c.dia === undefined) return null;
  const { dia, hora = '' } = c, diaFim = c.diaFim || dia, fim = hora ? c.fim || umaHora(hora) : '';
  if (!diaBom(dia) || !diaBom(diaFim) || (hora && (!HORA.test(hora) || !HORA.test(fim)))) throw falha('Data ou hora inválida.');
  if (diaFim < dia || (hora && diaFim === dia && fim <= hora)) throw falha('O fim precisa vir depois do início.');
  const limpa = inteiroAntes === undefined ? {} : hora ? { date: null } : { dateTime: null, timeZone: null }; // no PATCH, o outro jeito de dizer a data tem de sair
  return hora ? { start: { dateTime: `${dia}T${hora}:00`, timeZone: TZ, ...limpa }, end: { dateTime: `${diaFim}T${fim}:00`, timeZone: TZ, ...limpa } } : { start: { date: dia, ...limpa }, end: { date: mais(diaFim, 1), ...limpa } };
}
function lerRepete(r) {
  if (r == null) return null;
  const dias = Array.isArray(r.dias) ? [...new Set(r.dias.map(Number))].sort() : undefined;
  if (!['dia', 'semana', 'mes', 'ano'].includes(r.f) || (dias && dias.some(d => !(d >= 0 && d <= 6 && Number.isInteger(d)))) || (r.ate && !diaBom(r.ate)) || (r.cada != null && !(r.cada >= 1 && r.cada <= 99)) || (r.vezes != null && !(r.vezes >= 1 && r.vezes <= 999))) throw falha('Repetição inválida.');
  return { f: r.f, ...(r.f === 'semana' && dias?.length ? { dias } : {}), ...(r.cada > 1 ? { cada: Math.floor(r.cada) } : {}), ...(r.ate ? { ate: r.ate } : r.vezes ? { vezes: Math.floor(r.vezes) } : {}) };
}
/** avisos do app são os da tela do celular; os por e-mail que ele tiver no Google ficam. */
function lembretes(l, antes) {
  if (l === null) return { useDefault: true, overrides: [] }; // no PATCH o Google junta com o que havia: sem a lista vazia ele recusa
  if (!Array.isArray(l) || l.length > 5 || l.some(n => !Number.isInteger(n) || n < 0 || n > 40320)) throw falha('Aviso inválido.');
  const email = (antes?.useDefault === false && antes.overrides || []).filter(x => x.method !== 'popup');
  return { useDefault: false, overrides: [...[...new Set(l)].map(minutes => ({ method: 'popup', minutes })), ...email].slice(0, 5) };
}
function textos(c) {
  const ev = {};
  if (c.titulo !== undefined) ev.summary = str(c.titulo, 300).trim() || '(sem título)';
  if (c.local !== undefined) ev.location = str(c.local, 500).trim();
  if (c.nota !== undefined) ev.description = str(c.nota, 8000);
  return ev;
}

/* As linhas EXDATE dizem o dia e a hora que a série pula: se a hora muda, elas mudam junto. */
const pulados = (linhas = []) => linhas.filter(l => /^EXDATE/i.test(l)).flatMap(l => {
  const tz = l.match(/TZID=([^;:]+)/i)?.[1] || TZ;
  return l.slice(l.indexOf(':') + 1).split(',').map(x => { const d = `${x.slice(0, 4)}-${x.slice(4, 6)}-${x.slice(6, 8)}`, w = `${d}T${x.slice(9, 11)}:${x.slice(11, 13)}:00`; return x.length < 15 ? d : daqui(/Z$/.test(x) ? Date.parse(w + 'Z') : instante(w, tz)).slice(0, 10); });
});
const linhasPuladas = (dias, hora) => dias.length ? [`EXDATE;${hora ? `TZID=${TZ}` : 'VALUE=DATE'}:` + [...new Set(dias)].sort().map(d => d.replace(/-/g, '') + (hora ? `T${hora.replace(':', '')}00` : '')).join(',')] : [];
const cortar = (linhas, fim, inteiro) => linhas.map(l => /^RRULE:/i.test(l) ? l.replace(/;?(UNTIL|COUNT)=[^;]*/gi, '').replace(/:;/, ':') + ';UNTIL=' + until(fim, inteiro) : l);

/** Leva uma série de lugar: o que ele fez no dia `o` vale para a série que começa em `ini`. Só troca o dia da semana que ele mexeu. */
function levar(ini, o, d, rep) {
  if (d === o || rep.f === 'dia') return { ini, rep, troca: x => x };
  if (rep.f === 'outra') throw falha('Esta repetição só dá para mudar de dia no Google Agenda.');
  if (rep.f === 'semana') {
    const a = dow(o), b = dow(d), semanas = (rep.cada || 1) > 1 ? Math.round(entre(domingo(o), domingo(d)) / 7) : 0, troca = x => mais(x, (dow(x) === a ? b - a : 0) + 7 * semanas);
    return { ini: troca(ini), rep: { ...rep, dias: [...new Set((rep.dias || [dow(ini)]).map(x => x === a ? b : x))].sort() }, troca };
  }
  const troca = x => { const y = mais(x, entre(o, d)), z = y.slice(0, 8) + d.slice(8); return diaBom(z) ? z : y; };
  return { ini: troca(ini), rep, troca };
}

async function serieDe(g, a) {
  const m = await g('GET', base(a.agenda, evento(a.serie)), null, { timeZone: TZ });
  if (!m.recurrence || m.status === 'cancelled') throw falha('Esta repetição não existe mais.', 404, 'not_found');
  const h = horario(local(m.start), local(m.end)), o = String(a.original || '').slice(0, 10);
  if (!diaBom(o)) throw falha('Falta o dia da ocorrência.');
  return { m, h, o, rep: lerRegra(m), inteiro: !h.hora, fuso: outroFuso(m) };
}
const MEXIDOS = 60; // dias mudados um a um que ele leva junto, dos mais novos para os mais velhos
const era = e => quandoEra(e.originalStartTime), eraDia = e => era(e).slice(0, 10);
/**
 * A série e o que ele fez nela dia a dia, antes de mudar qualquer coisa. A cada mudança na série, até o corte de "os próximos", o Google apaga a nota
 * e o aviso que eram só de um dia; daqui saem para voltar ao lugar (devolver). Fica guardado: se a rede cair no meio, o pedido repetido parte do que
 * havia na primeira vez, e não do que já mudou.
 */
const foto = (g, a) => a.antes(async () => {
  const s = await serieDe(g, a), hoje = new Date().toISOString().slice(0, 10), l = await instancias(g, a, s.m.id, { timeMax: rfc(mais(hoje > s.o ? hoje : s.o, 500)) });
  return { ...s, dias: mexidos(l, s.m).sort((x, y) => era(y).localeCompare(era(x))).slice(0, MEXIDOS), canceladas: l.filter(e => e.status === 'cancelled').map(e => ({ originalStartTime: e.originalStartTime })),
    ja: new Set([...l.map(eraDia), ...pulados(s.m.recurrence)].filter(d => d < s.o)).size }; // quantas vezes já foram: "10 vezes" que já foram 4 continuam por 6
});
/** Dia e hora de uma série que aqui cai em outro dia: a regra teria de ser traduzida, e a tradução muda com o horário de verão de lá. */
const semFuso = (fuso, c) => { if (fuso?.outroDia && c.dia !== undefined && c.repete === undefined) throw falha('Esta repetição foi criada em outro fuso: para mudar o dia ou a hora de várias, use o Google Agenda.'); };
/** O id de verdade da ocorrência. O aparelho que acabou de criar a série sem rede ainda não o conhece e manda serie@original. */
async function ocorrencia(g, a) {
  if (!a.serie || a.id !== `${a.serie}@${a.original}`) return evento(a.id);
  const o = String(a.original), j = await g('GET', base(a.agenda, evento(a.serie), 'instances'), null, { originalStart: o.length > 10 ? rfc(o.slice(0, 10), o.slice(11)) : o, showDeleted: 'true', timeZone: TZ });
  const e = (j.items || []).find(x => quandoEra(x.originalStartTime) === o);
  if (!e) throw falha('Este dia da repetição não existe mais.', 404, 'not_found');
  return e.id;
}

async function instancias(g, a, id, q) {
  const l = []; let pageToken;
  for (let i = 0; i < MAX_PAGINAS; i++) { const j = await g('GET', base(a.agenda, id, 'instances'), null, { showDeleted: 'true', maxResults: '2500', timeZone: TZ, ...q, pageToken }); l.push(...(j.items || [])); if (!(pageToken = j.nextPageToken)) break; }
  return l;
}
const igual = (x, y) => JSON.stringify(x ?? '') === JSON.stringify(y ?? ''), minutos = r => r?.useDefault === false ? (r.overrides || []).map(o => o.method + o.minutes).sort() : null;
/** Os dias que ele já tinha mudado um a um: fora do horário da série, ou com texto, lugar ou aviso próprio. */
const mexidos = (l, m) => l.filter(e => { if (e.status === 'cancelled') return false; const t = horario(local(e.start), local(e.end)), o = quandoEra(e.originalStartTime); e.fugiu = o !== (t.hora ? `${t.dia}T${t.hora}` : t.dia) || dura(e) !== dura(m); return e.fugiu || ['summary', 'description', 'location'].some(k => !igual(e[k], m[k])) || !igual(minutos(e.reminders), minutos(m.reminders)); });
/** Devolve esses dias à série: o que mudou agora (c) vale para eles também, e o resto que era só deles fica. Sem c, volta tudo como estava. */
async function devolver(g, a, serie, dias, { c = {}, ev = {}, troca = x => x, padrao = false } = {}) {
  if (!dias.length) return;
  const onde = dias.map(e => { const d = troca(eraDia(e)), hora = c.dia === undefined ? era(e).slice(11) : c.hora || ''; return { e, d, o: hora ? `${d}T${hora}` : d }; }), ds = onde.map(x => x.d).sort();
  const agora = new Map((await instancias(g, a, serie, { timeMin: rfc(mais(ds[0], -60)), timeMax: rfc(mais(ds.at(-1), 60)) })).map(x => [era(x), x]));
  for (const { e, d, o } of onde) {
    const x = agora.get(o); if (!x || x.status === 'cancelled') continue;
    const quer = { summary: c.titulo !== undefined ? ev.summary : e.summary, location: c.local !== undefined ? ev.location : e.location, description: c.nota !== undefined ? ev.description : e.description }, muda = Object.fromEntries(Object.entries(quer).filter(([k, v]) => !igual(v, x[k])).map(([k, v]) => [k, v ?? '']));
    const perdeu = padrao && c.hora && e.start.date && !minutos(e.reminders)?.length; // dia inteiro não guarda "aviso padrão": ao ganhar hora, volta ao da série
    const r = c.avisos !== undefined ? ev.reminders : perdeu ? { useDefault: true } : e.reminders; if (r && !igual(minutos(r), minutos(x.reminders))) muda.reminders = { useDefault: !!r.useDefault, overrides: r.useDefault ? [] : r.overrides || [] };
    const t = c.dia !== undefined ? { dia: d, hora: c.hora || '', fim: c.hora ? c.fim || umaHora(c.hora) : '', diaFim: mais(d, entre(c.dia, c.diaFim || c.dia)) } : e.fugiu ? horario(local(e.start), local(e.end)) : null;
    if (t && !igual(t, horario(local(x.start), local(x.end)))) Object.assign(muda, quando(t, true));
    if (Object.keys(muda).length) await g('PATCH', base(a.agenda, x.id), muda, sai(a.avisar));
  }
}
/** Encerra a série na véspera de `o`. */
async function encerrar(g, a, { m, o, inteiro, dias }) {
  await g('PATCH', base(a.agenda, m.id), { recurrence: cortar(m.recurrence, mais(o, -1), inteiro) }, sai(a.avisar));
  await devolver(g, a, m.id, dias.filter(e => era(e) < String(a.original)));
}

async function mudarTodos(g, a, c) {
  const { m, h, o, rep, inteiro, fuso, dias, canceladas } = await foto(g, a), ev = textos(c); semFuso(fuso, c);
  let ini = h.dia, r = rep, puladas = pulados(m.recurrence), troca = x => x;
  if (c.dia !== undefined) {
    const l = levar(h.dia, o, c.dia, rep); ini = l.ini; r = l.rep; troca = l.troca; puladas = [...puladas, ...canceladas.map(eraDia)].map(troca);
    Object.assign(ev, quando({ dia: ini, hora: c.hora, fim: c.fim, diaFim: mais(ini, entre(c.dia, c.diaFim || c.dia)) }, inteiro));
  }
  else if (fuso && c.repete) Object.assign(ev, quando(h, inteiro)); // a regra nova é no horário daqui
  const agora = c.dia === undefined ? inteiro : !c.hora, hora = c.dia === undefined ? h.hora : c.hora;
  if (c.repete === null) ev.recurrence = null; // deixa de repetir: fica só a primeira vez
  else if (c.repete !== undefined) ev.recurrence = [paraRegra(lerRepete(c.repete), agora), ...linhasPuladas(puladas, hora)];
  else if (c.dia !== undefined && (r !== rep || agora !== inteiro || puladas.length || (r.ate && r.f !== 'outra'))) { // ate: outros programas escrevem o fim na hora exata da última vez
    if (r.f === 'outra') { if (agora !== inteiro) throw falha('Esta repetição só dá para mudar no Google Agenda.'); ev.recurrence = [...m.recurrence.filter(l => !/^EXDATE/i.test(l)), ...linhasPuladas(puladas, hora)]; }
    else ev.recurrence = [paraRegra(r, agora), ...linhasPuladas(puladas, hora)];
  }
  if (c.avisos !== undefined) ev.reminders = lembretes(c.avisos, m.reminders);
  await g('PATCH', base(a.agenda, m.id), ev, sai(a.avisar));
  if (c.repete !== null) await devolver(g, a, m.id, dias, { c, ev, troca, padrao: m.reminders?.useDefault });
  return { id: m.id };
}

const COPIA = ['summary', 'description', 'location', 'colorId', 'transparency', 'visibility', 'attendees', 'guestsCanInviteOthers', 'guestsCanModify', 'guestsCanSeeOtherGuests', 'reminders', 'conferenceData'];
async function mudarSeguintes(g, a, c) {
  const s = await foto(g, a), { m, h, o, rep, inteiro, fuso, dias, canceladas, ja } = s;
  if (o <= h.dia) return mudarTodos(g, a, c); // o primeiro dia: "os próximos" são todos
  if (!ID.test(String(a.novo))) throw falha('Falta o id da série nova.');
  semFuso(fuso, c);
  const as = String(a.original).slice(11, 16), desta = as ? { dia: o, hora: as, ...(f => ({ fim: f.slice(11), diaFim: f.slice(0, 10) }))(daqui(Date.parse(rfc(o, as)) + dura(m))) } : { dia: o, hora: '', diaFim: mais(o, entre(h.dia, h.diaFim)) }; // a hora desta vez, não a da primeira
  const fica = c.dia === undefined && c.repete === undefined, l = c.dia === undefined ? { rep, troca: x => x } : levar(o, o, c.dia, rep), hora = c.dia === undefined ? as : c.hora || '', ficaInteiro = !hora;
  let regra, ini = c.dia ?? o;
  if (c.repete !== undefined) regra = c.repete === null ? [] : [paraRegra(lerRepete(c.repete), ficaInteiro)];
  else {
    if (rep.f === 'outra' || (fuso && fica)) { if (ficaInteiro !== inteiro) throw falha('Esta repetição só dá para mudar no Google Agenda.'); regra = m.recurrence.filter(x => /^RRULE:/i.test(x)).map(x => x.replace(/COUNT=(\d+)/i, (_, n) => 'COUNT=' + Math.max(1, n - ja))); }
    else regra = [paraRegra({ ...l.rep, ...(rep.vezes ? { vezes: Math.max(1, rep.vezes - ja) } : {}) }, ficaInteiro)];
  }
  if (regra.length) { // dia apagado antes, depois do corte, continua apagado
    const adiante = canceladas.filter(e => era(e) > String(a.original)), fora = adiante.map(eraDia);
    if (fuso && fica) regra.push(...m.recurrence.filter(x => /^EXDATE/i.test(x)), ...adiante.map(e => 'EXDATE:' + new Date(Date.parse(e.originalStartTime.dateTime)).toISOString().replace(/[-:]|\.000/g, '')));
    else regra.push(...linhasPuladas([...new Set([...pulados(m.recurrence).filter(d => d > o), ...fora])].map(l.troca), hora));
    if (c.repete === undefined && c.dia !== undefined && rep.f === 'semana') { // "segunda, terça" com a segunda indo para quarta: a terça vem antes e não pode sumir
      const some = new Set([...fora, ...pulados(m.recurrence)]);
      for (let k = 1; k < 7 * (rep.cada || 1); k++) { const x = mais(o, k); if (cai({ ...rep, vezes: undefined }, x, h.dia) && !some.has(x) && l.troca(x) < ini) ini = l.troca(x); }
    }
  }
  const ev = Object.fromEntries(COPIA.filter(k => m[k] !== undefined).map(k => [k, m[k]]));
  if (ev.attendees) ev.attendees = ev.attendees.map(({ email, displayName, optional, resource }) => ({ email, displayName, optional, resource }));
  Object.assign(ev, textos(c), fica && as ? { start: { dateTime: rfc(o, as), timeZone: m.start.timeZone || TZ }, end: { dateTime: new Date(Date.parse(rfc(o, as)) + dura(m)).toISOString(), timeZone: m.end.timeZone || m.start.timeZone || TZ } } : c.dia === undefined ? quando(desta) : quando({ ...c, dia: ini, diaFim: mais(ini, entre(c.dia, c.diaFim || c.dia)) }), { id: a.novo, ...(regra.length ? { recurrence: regra } : {}) });
  if (c.avisos !== undefined) ev.reminders = lembretes(c.avisos, m.reminders);
  try { await g('POST', base(a.agenda), ev, { ...sai(a.avisar), ...(ev.conferenceData ? { conferenceDataVersion: '1' } : {}) }); }
  catch (e) { // já nasceu numa tentativa anterior; se aquela foi recusada, a série nova foi apagada e precisa voltar
    if (e.google !== 409) throw e;
    if ((await g('GET', base(a.agenda, a.novo))).status === 'cancelled') await g('PATCH', base(a.agenda, a.novo), { ...ev, status: 'confirmed' }, sai(a.avisar));
  }
  try { if (regra.length) await devolver(g, a, a.novo, dias.filter(e => era(e) >= String(a.original)), { c, ev, troca: l.troca, padrao: m.reminders?.useDefault }); await encerrar(g, a, s); }
  catch (e) { if (e.code !== 'google_fora') await g('DELETE', base(a.agenda, a.novo), null, sai(false)).catch(() => {}); throw e; } // recusado: não deixa a série em dobro
  return { id: a.novo };
}

const ACOES = {
  async criar(g, a) {
    if (!ID.test(String(a.id))) throw falha('Id inválido: use letras de a até v e números, 5 ou mais.');
    const ev = { id: a.id, ...textos({ titulo: a.titulo ?? '', ...(a.local ? { local: a.local } : {}), ...(a.nota ? { nota: a.nota } : {}) }), ...quando({ ...a, dia: a.dia ?? '' }) }, r = lerRepete(a.repete);
    if (r) { // o Google conta a primeira vez mesmo fora da regra: a série começa no primeiro dia que cai nela
      let d = a.dia; for (let i = 0; i < 366 && !cai({ ...r, ate: undefined }, d, a.dia); i++) d = mais(d, 1);
      if (d !== a.dia) Object.assign(ev, quando({ ...a, dia: d, diaFim: mais(d, entre(a.dia, a.diaFim || a.dia)) }));
      ev.recurrence = [paraRegra(r, !a.hora)];
    }
    if (a.avisos !== undefined && a.avisos !== null) ev.reminders = lembretes(a.avisos);
    try { await g('POST', base(a.agenda), ev, sai(a.avisar)); } catch (e) { if (e.google !== 409) throw e; }
    return { id: a.id };
  },
  async mudar(g, a) {
    const c = a.campos && typeof a.campos === 'object' ? a.campos : {}, alcance = a.serie ? a.alcance || 'este' : 'este';
    if (!['este', 'seguintes', 'todos'].includes(alcance)) throw falha('Alcance inválido.');
    if (a.para && a.para !== a.agenda) { // o Google só muda de agenda a série inteira ou o que não repete
      if (a.serie && alcance !== 'todos') throw falha('Para trocar de agenda, mude todas as vezes.');
      try { await g('POST', base(a.agenda, evento(a.serie || a.id), 'move'), null, { destination: agendaId(a.para), ...sai(a.avisar) }); }
      catch (e) { if (e.google !== 404 || (await g('GET', base(a.para, evento(a.serie || a.id)))).status === 'cancelled') throw e; } // já foi, numa tentativa anterior
      a = { ...a, agenda: a.para };
      if (!Object.keys(c).length) return { id: a.serie || a.id };
    }
    if (alcance === 'todos') return mudarTodos(g, a, c);
    if (alcance === 'seguintes') return mudarSeguintes(g, a, c);
    const id = await ocorrencia(g, a), ev = { ...textos(c), ...quando(c, true) };
    if (c.repete !== undefined) { if (a.serie) throw falha('Para mudar a repetição, escolha os próximos ou todos.'); const r = lerRepete(c.repete); ev.recurrence = r ? [paraRegra(r, c.hora !== undefined ? !c.hora : !!(await g('GET', base(a.agenda, id))).start.date)] : null; }
    if (c.avisos !== undefined) ev.reminders = lembretes(c.avisos, c.avisos === null ? null : (await g('GET', base(a.agenda, id))).reminders);
    if (ev.recurrence?.length && !ev.start) { const e = await g('GET', base(a.agenda, id), null, { timeZone: TZ }); Object.assign(ev, quando(horario(local(e.start), local(e.end)), true)); } // evento que passa a repetir precisa dizer o fuso
    const r = await g('PATCH', base(a.agenda, id), ev, sai(a.avisar)); // num apagado o Google responde que deu certo, e ele continua apagado
    if (r.status === 'cancelled') throw falha('Este compromisso foi apagado em outro lugar.', 404, 'not_found');
    return { id };
  },
  async apagar(g, a) {
    const alcance = a.serie ? a.alcance || 'este' : 'este', some = async id => { try { await g('DELETE', base(a.agenda, id), null, sai(a.avisar)); } catch (e) { if (e.google !== 404 && e.google !== 410) throw e; } }; // já não existe: é o que ele queria
    if (alcance === 'todos') await some(evento(a.serie));
    else if (alcance === 'seguintes') {
      let s; try { s = await foto(g, a); } catch (e) { if (e.google === 404 || e.status === 404) return { ok: true }; throw e; }
      if (s.o <= s.h.dia) await some(s.m.id); else await encerrar(g, a, s);
    } else { let id; try { id = await ocorrencia(g, a); } catch (e) { if (e.google === 404 || e.status === 404) return { ok: true }; throw e; } await some(id); }
    return { ok: true };
  },
};

/** gapi = (método, caminho, corpo, query) já com a conta dele; erros com .google = o que o Google respondeu. */
export async function agenda(env, gapi, acao, a = {}) {
  const g = (...x) => tentar(gapi, ...x);
  if (acao === 'agendas') return listarAgendas(env, g);
  if (acao === 'eventos') return listarEventos(g, a);
  if (!Object.hasOwn(ACOES, acao)) throw falha('Rota desconhecida.', 404, 'not_found');
  if (!OP.test(String(a.op))) throw falha('Falta o número da mudança (op).');
  const k = 'agenda_op:' + a.op, ja = await env.DB.prepare('SELECT v FROM kv WHERE k = ?').bind(k).first();
  if (ja) return { ...JSON.parse(ja.v), repetido: true };
  const meio = 'agenda_meio:' + a.op, antes = async f => {
    const x = await env.DB.prepare('SELECT v FROM kv WHERE k = ? AND at > ?').bind(meio, Date.now() - MEIO).first(); if (x) return JSON.parse(x.v);
    const v = await f(); await env.DB.prepare('INSERT OR REPLACE INTO kv (k, v, at) VALUES (?, ?, ?)').bind(meio, JSON.stringify(v), Date.now()).run(); return v;
  };
  const largar = () => env.DB.prepare('DELETE FROM kv WHERE k = ?').bind(meio);
  let r; try { r = { ok: true, ...await ACOES[acao](g, { ...a, antes }) }; }
  catch (e) { if (e.code !== 'google_fora' && e.code !== 'needs_reauth') await largar().run(); throw e; } // recusado: não vai se repetir do meio
  const agora = Date.now(), velhas = p => env.DB.prepare("DELETE FROM kv WHERE k LIKE ? ESCAPE '\\' AND at < ?").bind(p, agora - 14 * 864e5);
  await env.DB.batch([env.DB.prepare('INSERT OR REPLACE INTO kv (k, v, at) VALUES (?, ?, ?)').bind(k, JSON.stringify(r), agora), largar(), velhas('agenda\\_op:%'), velhas('agenda\\_meio:%')]);
  return r;
}
