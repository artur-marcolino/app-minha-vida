// A trava da prova no Google de verdade: só passa pedido para os eventos da agenda de teste, pelo id exato. Todo o resto é recusado ANTES de sair,
// inclusive leitura: "primary", outra agenda, a lista de agendas, mover para outra, convidados, link de chamada, e-mail.
// Datas só a mais de 30 dias: a agenda é apagada no mesmo dia, então nenhum aviso chega a tocar no celular dele.
export const NOME = 'Teste Minha Vida';
const ID = /^[a-z0-9_-]{16,}@group\.calendar\.google\.com$/, DIA = 864e5;
const CAMPOS = new Set(['id', 'status', 'summary', 'location', 'description', 'start', 'end', 'recurrence', 'reminders', 'transparency', 'visibility', 'guestsCanInviteOthers', 'guestsCanModify', 'guestsCanSeeOtherGuests']);
const CONSULTA = new Set(['timeMin', 'timeMax', 'maxResults', 'timeZone', 'singleEvents', 'orderBy', 'pageToken', 'showDeleted', 'originalStart', 'sendUpdates']);
const nao = m => { throw new Error('TRAVA: ' + m); };

/** Devolve conferir(metodo, url, corpo): lança se o pedido não for só da agenda de teste. */
export function trava(id, agora = Date.now()) {
  if (typeof id !== 'string' || !ID.test(id)) nao('isto não é o id de uma agenda criada para o teste');
  const raiz = `/calendar/v3/calendars/${encodeURIComponent(id)}/events`;
  return (metodo, endereco, corpo) => {
    const u = new URL(endereco), resto = u.pathname.startsWith(raiz) ? u.pathname.slice(raiz.length) : null;
    if (u.origin !== 'https://www.googleapis.com' || u.username || u.password || u.hash) nao('só o endereço do Google Agenda');
    if (resto === null) nao('outra agenda, ou nenhuma');
    const m = resto.match(/^(?:\/([A-Za-z0-9_]{5,200})(\/instances)?)?$/); if (!m) nao('caminho que a prova não usa'); // mover, importar e observar ficam de fora
    if (!['GET', 'POST', 'PATCH', 'DELETE'].includes(metodo)) nao('método ' + metodo);
    if (metodo === 'POST' ? m[1] : metodo !== 'GET' && (!m[1] || m[2])) nao('escrita sem evento certo');
    for (const [k, v] of u.searchParams) { if (!CONSULTA.has(k)) nao('parâmetro ' + k); if (k === 'sendUpdates' && v !== 'none') nao('aviso a convidados'); }
    if (metodo === 'GET' || metodo === 'DELETE') { if (corpo) nao('corpo onde não cabe'); return; }
    let b; try { b = JSON.parse(corpo); } catch { nao('corpo ilegível'); }
    if (!b || typeof b !== 'object' || Array.isArray(b)) nao('corpo ilegível');
    for (const k of Object.keys(b)) if (!CAMPOS.has(k)) nao('campo ' + k);
    if (metodo === 'POST' && (!b.start || !b.end)) nao('evento sem data');
    for (const k of ['start', 'end']) if (b[k]) { const d = Date.parse(String(b[k].dateTime || b[k].date).slice(0, 10) + 'T00:00:00Z'); if (!(d - agora > 30 * DIA)) nao('data a menos de 30 dias'); }
    if ('status' in b && b.status !== 'confirmed') nao('status'); // só para trazer de volta o que a própria prova apagou
    if (/\bmeet\.google|https?:/i.test(JSON.stringify(b))) nao('link');
    if ((b.reminders?.overrides || []).some(r => r.method !== 'popup')) nao('aviso por e-mail');
  };
}

/** fetch que só fala com a agenda de teste. chave() entrega a credencial, que fica só na memória; perder(metodo) = true finge que a resposta se perdeu na volta. */
export function fetchTravado({ id, chave, real, agora, perder = () => false, anotar = () => {} }) {
  const conferir = trava(id, agora);
  return async (endereco, o = {}) => {
    const metodo = o.method || 'GET'; conferir(metodo, String(endereco), o.body);
    const r = await real(String(endereco), { method: metodo, body: o.body, redirect: 'error', signal: o.signal, headers: { ...(o.body ? { 'content-type': 'application/json' } : {}), authorization: 'Bearer ' + await chave() } });
    anotar(metodo, r.status);
    if (metodo !== 'GET' && perder(metodo)) { await r.arrayBuffer(); throw new TypeError('a resposta se perdeu (de propósito)'); }
    return r;
  };
}
