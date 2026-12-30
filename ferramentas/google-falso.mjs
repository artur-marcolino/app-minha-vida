// Google Agenda de mentira, com o que o app usa: lista de agendas, repetição expandida, exceções, id escolhido por quem cria, permissões.
// Não reaproveita nada de src/: se a conta do servidor errar, o teste percebe.
// Conferido com o Google de verdade em 27/12/2026 (tools/prova/google-de-verdade.mjs). O que ele faz e parece estranho:
//   PATCH junta start, end e reminders com o que já havia, em vez de trocar: aviso padrão com avisos antigos, ou data junto de hora, é 400;
//   PATCH num compromisso apagado responde 200 e ele continua apagado (status cancelled); DELETE de novo é 410; criar com o id dele é 409;
//   qualquer PATCH na série, até o do corte, mexe nos dias mudados um a um: o que veio no pedido vale para eles, o aviso próprio dá lugar ao da série
//   (menos quando ela está no padrão), a nota própria some se a série não tem nota, e a duração nova vale; se a série muda de começo, só ficam os dias cuja data original continua nela;
//   dia inteiro não guarda "aviso padrão": vira sem aviso, e continua assim se depois ganhar hora;
//   a série vale no fuso em que nasceu: a hora daqui anda com o horário de verão de lá; as linhas de recurrence voltam em outra ordem.
const DIA = 864e5, SP = 'America/Sao_Paulo';
const relogios = new Map(), relogio = (t, tz) => { let f = relogios.get(tz); if (!f) relogios.set(tz, f = new Intl.DateTimeFormat('en-US', { timeZone: tz, hourCycle: 'h23', year: 'numeric', month: 'numeric', day: 'numeric', hour: 'numeric', minute: 'numeric', second: 'numeric' })); const x = Object.fromEntries(f.formatToParts(t).map(k => [k.type, Number(k.value)])); return Date.UTC(x.year, x.month - 1, x.day, x.hour, x.minute, x.second); };
/** O instante em que o relógio de tz marca w (w = a hora de parede, como se fosse UTC). */
const instante = (w, tz) => { let t = w; for (let i = 0; i < 3; i++) t += w - relogio(t, tz); return t; };
const doc = j => Response.json(j), erro = (status, message, reason = '') => Response.json({ error: { code: status, message, errors: [{ reason }] } }, { status });
const utc = d => d.date ? Date.parse(d.date + 'T00:00:00Z') : /(Z|[+-]\d\d:\d\d)$/.test(d.dateTime) ? Date.parse(d.dateTime) : instante(Date.parse(d.dateTime + 'Z'), d.timeZone || SP);
const deUtc = (t, diaInteiro, timeZone = SP) => { if (diaInteiro) return { date: new Date(t).toISOString().slice(0, 10) }; const x = new Date(t - 3 * 36e5).toISOString(); return { dateTime: x.slice(0, 19) + '-03:00', timeZone }; }; // a hora vem no fuso da agenda; timeZone, no da série
const marca = (t, diaInteiro) => { const x = new Date(t).toISOString().replace(/[-:]/g, ''); return diaInteiro ? x.slice(0, 8) : x.slice(0, 15) + 'Z'; };
const limpo = x => Object.fromEntries(Object.entries(x).filter(([, v]) => v != null));

/** Os inícios (em ms) de uma série até o limite. RFC 5545, só o que o app escreve e lê. */
export function inicios(ev, limite) {
  const inteiro = !!ev.start.date, tz = ev.start.timeZone || SP, t0 = utc(ev.start), local = inteiro ? t0 : relogio(t0, tz), hora = local % DIA;
  const r = Object.fromEntries((ev.recurrence.find(l => l.startsWith('RRULE:')) || 'RRULE:').slice(6).split(';').filter(Boolean).map(p => p.split('=')));
  const u = r.UNTIL && (r.UNTIL.length === 8 ? Date.parse(`${r.UNTIL.slice(0, 4)}-${r.UNTIL.slice(4, 6)}-${r.UNTIL.slice(6)}T00:00:00Z`) + (inteiro ? 0 : DIA - 1) : Date.parse(r.UNTIL.replace(/(\d{4})(\d\d)(\d\d)T(\d\d)(\d\d)(\d\d)Z/, '$1-$2-$3T$4:$5:$6Z')));
  const c = Number(r.INTERVAL) || 1, conta = Number(r.COUNT) || Infinity, dia0 = local - hora, D0 = new Date(dia0), BY = ['SU', 'MO', 'TU', 'WE', 'TH', 'FR', 'SA'], wk = BY.indexOf(r.WKST || 'MO');
  const semana = d => (d - ((new Date(d).getUTCDay() - wk + 7) % 7) * DIA) / (7 * DIA), sai = [];
  const ex = new Set(ev.recurrence.filter(l => l.startsWith('EXDATE')).flatMap(l => { const [nome, dias] = l.split(':'), z = nome.match(/TZID=([^;]+)/)?.[1] || tz; return dias.split(',').map(x => { const w = Date.parse(x.replace(/^(\d{4})(\d\d)(\d\d)(?:T(\d\d)(\d\d)(\d\d))?.*$/, (_, a, m, d, h = '00', n = '00', q = '00') => `${a}-${m}-${d}T${h}:${n}:${q}Z`)); return inteiro || x.endsWith('Z') ? w : instante(w, z); }); }));
  let n = 0;
  for (let d = dia0; n < conta; d += DIA) {
    const t = inteiro ? d : instante(d + hora, tz); if (t > limite || (u != null && t > u) || d - dia0 > 4000 * DIA) break;
    const x = new Date(d), meses = (x.getUTCFullYear() - D0.getUTCFullYear()) * 12 + x.getUTCMonth() - D0.getUTCMonth();
    const cai = r.FREQ === 'DAILY' ? Math.round((d - dia0) / DIA) % c === 0
      : r.FREQ === 'WEEKLY' ? (r.BYDAY ? r.BYDAY.split(',') : [BY[D0.getUTCDay()]]).includes(BY[x.getUTCDay()]) && Math.round(semana(d) - semana(dia0)) % c === 0
        : r.FREQ === 'MONTHLY' ? (r.BYDAY ? BY[x.getUTCDay()] === r.BYDAY.slice(-2) && Math.ceil(x.getUTCDate() / 7) === Number(r.BYDAY.slice(0, -2)) : x.getUTCDate() === (Number(r.BYMONTHDAY) || D0.getUTCDate())) && meses % c === 0
          : r.FREQ === 'YEARLY' ? x.getUTCDate() === D0.getUTCDate() && meses % (12 * c) === 0 : d === dia0;
    if (!cai) continue;
    n++; if (!ex.has(t)) sai.push(t);
  }
  return sai;
}

export function criarGoogle({ agendas = [{ id: 'teste@local', summary: 'Teste', primary: true, accessRole: 'owner', backgroundColor: '#9fe1e7', defaultReminders: [{ method: 'popup', minutes: 30 }] }], escopos = ['calendar.events', 'calendar.calendarlist.readonly'] } = {}) {
  const G = { agendas, escopos, fora: false, lento: null, depois: null, eventos: new Map(agendas.map(a => [a.id, []])), pedidos: [] };
  const achaAgenda = id => G.agendas.find(a => a.id === id || (id === 'primary' && a.primary));
  const lista = id => { const a = achaAgenda(id); if (!G.eventos.has(a.id)) G.eventos.set(a.id, []); return G.eventos.get(a.id); };
  G.lista = lista;
  const instancia = (m, t) => { const inteiro = !!m.start.date, dura = utc(m.end) - utc(m.start); const { recurrence, ...r } = m; return { ...r, id: `${m.id}_${marca(t, inteiro)}`, recurringEventId: m.id, originalStartTime: deUtc(t, inteiro, m.start.timeZone), start: deUtc(t, inteiro, m.start.timeZone), end: deUtc(t + dura, inteiro, m.end.timeZone) }; };
  /** Todas as ocorrências de uma série, com as exceções no lugar. */
  const ocorrencias = (l, m, limite, canceladas) => inicios(m, limite).map(t => l.find(e => e.recurringEventId === m.id && e.originalStartTime && utc(e.originalStartTime) === t) || instancia(m, t)).filter(e => canceladas || e.status !== 'cancelled');
  const achar = (l, id) => { const e = l.find(x => x.id === id); if (e) return e; const i = id.lastIndexOf('_'), m = i > 0 && l.find(x => x.id === id.slice(0, i) && x.recurrence), o = m && ocorrencias(l, m, Infinity, true).find(x => x.id === id); return o ? { ...o, status: m.status === 'cancelled' ? 'cancelled' : o.status } : null; };
  const conferir = b => { for (const k of ['start', 'end']) { if (!b[k]) return `Missing ${k} time.`; if (!b[k].date === !b[k].dateTime) return `Invalid ${k} time.`; if (b.recurrence?.length && b[k].dateTime && !b[k].timeZone) return 'Missing time zone definition for ' + k; } if (b.reminders?.useDefault && b.reminders.overrides?.length) return 'Cannot specify both default reminders and overrides at the same time.'; return utc(b.end) <= utc(b.start) ? 'The specified time range is empty.' : (b.recurrence || []).some(x => !/^(RRULE|EXDATE|RDATE)[:;]/.test(x)) ? 'Invalid recurrence rule.' : ''; };
  const arruma = d => { d = limpo(d); return d.dateTime && !d.date ? deUtc(utc(d), false, d.timeZone) : d; };
  const ORDEM = ['FREQ', 'WKST', 'UNTIL', 'COUNT', 'INTERVAL'], lugar = p => (ORDEM.indexOf(p.split('=')[0]) + 9) % 9;
  const regras = l => l && [...l.filter(x => !x.startsWith('RRULE')), ...l.filter(x => x.startsWith('RRULE')).map(x => 'RRULE:' + x.slice(6).split(';').sort((a, c) => lugar(a) - lugar(c)).join(';'))];

  const avisos = e => { const { useDefault, overrides } = e.reminders || {}; return { ...e, reminders: useDefault && !e.start.date ? { useDefault: true } : { useDefault: false, ...(overrides?.length ? { overrides } : {}) } }; };
  /** A série mudou de `e` para `n` com o pedido `b`: o que acontece com os dias mudados um a um. */
  const espalhar = (l, e, n, b) => {
    const comecou = utc(e.start) !== utc(n.start) || !e.start.date !== !n.start.date, d0 = utc(e.end) - utc(e.start), d1 = utc(n.end) - utc(n.start), originais = l.filter(x => x.recurringEventId === e.id && x.originalStartTime).map(x => utc(x.originalStartTime)), ficam = new Set(n.recurrence ? inicios(n, Math.max(0, ...originais)) : []);
    for (let i = l.length - 1; i >= 0; i--) {
      const x = l[i]; if (x.recurringEventId !== e.id || !x.originalStartTime) continue;
      if (comecou && !ficam.has(utc(x.originalStartTime))) { l.splice(i, 1); continue; }
      for (const k of ['summary', 'location', 'description']) if (k in b) { if (n[k] == null) delete x[k]; else x[k] = n[k]; }
      if (!n.description) delete x.description;
      if (b.reminders || !n.reminders.useDefault) x.reminders = avisos({ ...x, reminders: n.reminders }).reminders;
      if (d0 !== d1) x.end = deUtc(utc(x.start) + d1, !!x.start.date, x.end.timeZone);
    }
  };

  /** depois(metodo) pode lançar: a mudança foi feita, mas a resposta se perdeu. */
  G.atender = async (url, o) => { const r = await fazer(url, o); G.depois?.(o?.method || 'GET'); return r; };
  const fazer = async (url, o = {}) => {
    const m = o.method || 'GET', b = o.body ? JSON.parse(o.body) : {}, q = url.searchParams, parte = decodeURIComponent(url.pathname).replace('/calendar/v3', '');
    G.pedidos.push(m + ' ' + (url.pathname.split('/events')[1] ?? parte) + ' ' + ['sendUpdates', 'timeMin', 'timeMax'].map(k => q.get(k)).filter(Boolean).join(' ') + ' ' + (o.body || ''));
    if (G.lento) await G.lento(m, url);
    if (G.fora) return erro(503, 'fora', 'backendError');
    if (parte === '/users/me/calendarList') return G.escopos.includes('calendar.calendarlist.readonly') ? doc({ items: G.agendas }) : erro(403, 'Request had insufficient authentication scopes.', 'insufficientPermissions');
    const r = parte.match(/^\/calendars\/([^/]+)\/events(?:\/([^/]+))?(?:\/(instances|move))?$/), ag = r && achaAgenda(r[1]);
    if (!ag) return erro(404, 'Not Found', 'notFound');
    const l = lista(ag.id), id = r[2];
    if (m !== 'GET' && !['owner', 'writer'].includes(ag.accessRole)) return erro(403, 'You need to have writer access to this calendar.', 'requiredAccessLevel');
    if (m === 'GET' && r[3] === 'instances') {
      const s = l.find(x => x.id === id && x.recurrence); if (!s) return erro(404, 'Not Found', 'notFound');
      const ate = q.get('timeMax') ? Date.parse(q.get('timeMax')) : Date.now() + 800 * DIA; let v = ocorrencias(l, s, ate, q.get('showDeleted') === 'true'); if (q.get('timeMin')) v = v.filter(e => utc(e.end) > Date.parse(q.get('timeMin')));
      if (q.get('originalStart')) v = v.filter(e => utc(e.originalStartTime) === Date.parse(q.get('originalStart').length === 10 ? q.get('originalStart') + 'T00:00:00Z' : q.get('originalStart')));
      return doc({ items: v.slice(0, Number(q.get('maxResults')) || 250) });
    }
    if (m === 'GET' && !id) {
      const de = Date.parse(q.get('timeMin')), ate = Date.parse(q.get('timeMax')), fuso = e => e.start.date ? 3 * 36e5 : 0, dentro = e => utc(e.start) + fuso(e) < ate && utc(e.end) + fuso(e) > de, soltos = l.filter(e => e.status !== 'cancelled' && !e.recurrence && !(e.originalStartTime && l.some(s => s.id === e.recurringEventId)));
      const series = l.filter(e => e.recurrence && e.status !== 'cancelled');
      const v = q.get('singleEvents') === 'true' ? [...soltos, ...series.flatMap(s => ocorrencias(l, s, ate))].filter(dentro).sort((a, c) => utc(a.start) - utc(c.start)) : [...soltos.filter(dentro), ...series.filter(s => ocorrencias(l, s, ate).some(dentro))];
      const n = Number(q.get('maxResults')) || 250, i = Number(q.get('pageToken')) || 0; return doc({ items: v.slice(i, i + n), ...(i + n < v.length ? { nextPageToken: String(i + n) } : {}) });
    }
    if (m === 'GET') { const e = achar(l, id); return e ? doc(e) : erro(404, 'Not Found', 'notFound'); }
    if (m === 'POST' && r[3] === 'move') { const i = l.findIndex(x => x.id === id && x.status !== 'cancelled'), dest = achaAgenda(q.get('destination')); if (i < 0 || !dest) return erro(404, 'Not Found', 'notFound'); const [e] = l.splice(i, 1); lista(dest.id).push(e); return doc(e); }
    if (m === 'POST') {
      if (b.id && !/^[a-v0-9]{5,1024}$/.test(b.id)) return erro(400, 'Invalid resource id value.', 'invalid');
      if (b.id && l.some(x => x.id === b.id)) return erro(409, 'The requested identifier already exists.', 'duplicate');
      const f = conferir(b); if (f) return erro(400, f, 'invalid');
      const e = avisos({ id: 'g' + Date.now().toString(36) + l.length, status: 'confirmed', organizer: { self: true }, reminders: { useDefault: true }, ...b, start: arruma(b.start), end: arruma(b.end), ...(b.recurrence ? { recurrence: regras(b.recurrence) } : {}) }); l.push(e); return doc(e);
    }
    let e = achar(l, id); if (!e) return erro(404, 'Not Found', 'notFound');
    if (e.status === 'cancelled' && m === 'DELETE') return erro(410, 'Resource has been deleted', 'deleted');
    const guarda = x => { const i = l.findIndex(y => y.id === x.id); if (i < 0) l.push(x); else l[i] = x; return x; };
    if (m === 'DELETE') { if (e.originalStartTime && l.some(s => s.id === e.recurringEventId)) guarda({ ...e, status: 'cancelled' }); else { guarda({ ...e, status: 'cancelled' }); if (e.recurrence) for (const x of l.filter(y => y.recurringEventId === e.id)) x.status = 'cancelled'; } return new Response(null, { status: 204 }); }
    if (e.organizer && !e.organizer.self && Object.keys(b).some(k => k !== 'reminders')) return erro(403, 'Shared properties can only be changed by the organizer of the event.', 'forbiddenForNonOrganizer');
    const n = { ...e }; for (const [k, v] of Object.entries(b)) if (v === null) delete n[k]; else n[k] = k === 'start' || k === 'end' ? arruma({ ...e[k], ...v }) : k === 'reminders' ? limpo({ ...e[k], ...v }) : k === 'recurrence' ? regras(v) : v;
    if (e.recurringEventId && b.recurrence) return erro(400, 'Invalid recurrence on an instance.', 'invalid');
    const f = conferir(n); if (f) return erro(400, f, 'invalid');
    const fim = avisos(n); if (e.recurrence && !e.recurringEventId) espalhar(l, e, fim, b);
    return doc(guarda(fim));
  };
  return G;
}
