// Servidor do app com dados de demonstração, para testar o app Android no emulador. Nada aqui toca em dados, contas ou no Hermes de verdade.
// (única saída para a internet: o aviso de POST /teste/avisar, que vai pelo Google ao emulador).
//   node ferramentas/servidor-teste.mjs [porta] [pasta]      porta 8790; a pasta é recriada a cada vez
// Controles para os testes: POST /teste/{noticias?falhar=N (a Rami não consegue contar o fim dos próximos N)|avisos?v=1 (as notificações saem de verdade, pelo Google, para o emulador)|decisoes|zerar|google-fora|google-ok|cair?ms=N[&menos=instalador]|agentes|hermes|uso?cena=bom,cheio,renovou,vazio,erro}
import http from 'node:http';
import { appendFileSync, mkdtempSync, rmSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { montar } from '../servidor/index.mjs';
import { criarGoogle } from './google-falso.mjs';

globalThis.localStorage ??= { getItem: () => null, setItem() {}, removeItem() {} };
globalThis.matchMedia ??= () => ({ matches: false });
const { samples } = await import('../src/client/app/exemplo.js');
const { addDays, today } = await import('../src/client/app/base.js');

const porta = Number(process.argv[2] || 8790);
const pasta = process.argv[3] || mkdtempSync(join(tmpdir(), 'mv-teste-'));

/* ---------- Google Agenda simulado (ferramentas/google-falso.mjs) ---------- */
let G = null, escopos = ['calendar.events', 'calendar.calendarlist.readonly'], avisosDeVerdade = false; // o aviso só sai para o emulador, e só em /teste/avisar
// A principal tem os mesmos compromissos de sempre; o que repete está nas outras, que a 1.7.0 e a web não veem.
const novoGoogle = () => { const t = today(), seg = addDays(t, -((new Date(t + 'T00:00:00Z').getUTCDay() + 6) % 7) - 28), eu = { self: true }, timeZone = 'America/Sao_Paulo', FERIADOS = 'pt.brazilian#holiday@group.v.calendar.google.com';
  G = criarGoogle({ escopos, agendas: [
    { id: 'teste@local', summary: 'teste@local', primary: true, accessRole: 'owner', backgroundColor: '#9fe1e7', defaultReminders: [{ method: 'popup', minutes: 30 }] },
    { id: 'trabalho@group', summary: 'Trabalho', accessRole: 'owner', backgroundColor: '#4285f4', defaultReminders: [{ method: 'popup', minutes: 10 }] },
    { id: 'curso@group', summary: 'Curso', accessRole: 'writer', backgroundColor: '#a479e2', defaultReminders: [] },
    { id: FERIADOS, summary: 'Feriados no Brasil', accessRole: 'reader', backgroundColor: '#d06b64' }] });
  G.lista('primary').push(
    { id: 'gaula', status: 'confirmed', summary: 'Aula de desenho', location: 'Sala 5', start: { dateTime: `${t}T19:00:00-03:00` }, end: { dateTime: `${t}T21:00:00-03:00` }, organizer: { self: true } },
    { id: 'gferias', status: 'confirmed', summary: 'Viagem', start: { date: addDays(t, 3) }, end: { date: addDays(t, 6) }, organizer: { self: true } },
    { id: 'greuniao', status: 'confirmed', summary: 'Reunião de planejamento', description: 'Pauta:<br>1. metas', hangoutLink: 'https://meet.google.com/abc', start: { dateTime: `${addDays(t, 1)}T10:00:00-03:00` }, end: { dateTime: `${addDays(t, 1)}T11:00:00-03:00` }, organizer: { self: false }, attendees: [{ self: true }, {}, {}] },
    { id: 'gsem', status: 'confirmed', summary: 'Orientação semanal com o grupo de fotografia da associação do bairro', description: '<b>Levar</b> notas<br>e café', htmlLink: 'https://calendar.google.com/x', recurringEventId: 'gs', start: { dateTime: `${addDays(t, 4)}T21:00:00-03:00` }, end: { dateTime: `${addDays(t, 4)}T22:00:00-03:00` }, organizer: { self: true }, attendees: [{ self: true }, {}, {}] },
    { id: 'glonge', status: 'confirmed', summary: 'Congresso longe', start: { date: addDays(t, 150) }, end: { date: addDays(t, 152) }, organizer: { self: true } },
  );
  const ev = (id, summary, d, a, b, mais = {}) => ({ id, status: 'confirmed', summary, organizer: eu, reminders: { useDefault: true }, start: { dateTime: `${d}T${a}:00-03:00`, timeZone }, end: { dateTime: `${d}T${b}:00-03:00`, timeZone }, ...mais });
  G.lista('trabalho@group').push(
    ev('tproj', 'Reunião do projeto', seg, '10:00', '11:00', { recurrence: ['RRULE:FREQ=WEEKLY;BYDAY=MO,WE,FR'], hangoutLink: 'https://meet.google.com/abc-defg-hij', attendees: [{ self: true, email: 'teste@local' }, { email: 'b@exemplo' }, { email: 'c@exemplo' }] }),
    ev('tnata', 'Natação', seg, '07:30', '08:20', { recurrence: ['RRULE:FREQ=WEEKLY;BYDAY=MO,TU,FR'], location: 'Clube da praça', reminders: { useDefault: false, overrides: [{ method: 'popup', minutes: 10 }] } }),
    ev('talmoco', 'Almoço com a equipe', addDays(t, 1), '12:30', '13:30', { organizer: { self: false, displayName: 'Bia' }, attendees: [{ self: true, email: 'teste@local' }, { email: 'b@exemplo' }] }));
  G.lista('curso@group').push(ev('fviolao', 'Aula de violão', seg, '19:00', '20:40', { recurrence: ['RRULE:FREQ=WEEKLY;BYDAY=MO'], location: 'Sala 3' }));
  G.lista(FERIADOS).push({ id: 'ffer1', status: 'confirmed', summary: 'Feriado de exemplo', start: { date: addDays(t, 8) }, end: { date: addDays(t, 9) }, organizer: { self: false } });
};
const real = globalThis.fetch;
let inventado = null; // a saúde e as agendadas do Hermes, para o Controle (controle/hermes-inventado.mjs)
globalThis.fetch = async (u, o = {}) => {
  const url = new URL(typeof u === 'string' || u instanceof URL ? u : u.url);
  { const r = inventado && app.env.HERMES_URL && url.href.startsWith(app.env.HERMES_URL) && inventado(url, o); if (r) return r; }
  if (url.hostname === '127.0.0.1') return real(u, o);
  if (avisosDeVerdade && url.hostname === 'fcm.googleapis.com') { const r = await real(u, o); if (!r.ok) console.error(new Date().toLocaleTimeString('pt-BR'), 'o Google recusou o aviso:', r.status, url.pathname.slice(10, 21)); return r; }
  if (url.hostname === 'www.googleapis.com' && url.pathname.startsWith('/calendar/')) return G.atender(url, o);
  // a conta que "entrou" pelo Google de mentira (ver /auth/login embaixo)
  if (url.hostname === 'oauth2.googleapis.com') return Response.json({ access_token: 'x', refresh_token: 'x', expires_in: 3600, scope: 'openid ' + escopos.map(e => 'https://www.googleapis.com/auth/' + e).join(' '),
    id_token: 'x.' + Buffer.from(JSON.stringify({ iss: 'https://accounts.google.com', aud: 'x', exp: Date.now() / 1000 + 600, email: 'teste@local', email_verified: true, name: 'Artur Teste' })).toString('base64url') + '.x' });
  return new Response('{}', { status: 503 }); // nenhum serviço de verdade é chamado
};

const par = await crypto.subtle.generateKey({ name: 'ECDSA', namedCurve: 'P-256' }, true, ['sign', 'verify']);
const VAPID_PUBLIC_KEY = Buffer.from(await crypto.subtle.exportKey('raw', par.publicKey)).toString('base64url'), VAPID_PRIVATE_KEY = (await crypto.subtle.exportKey('jwk', par.privateKey)).d;
const { processarPushPendentes } = await import('../src/push.js');

const app = await montar({ dados: pasta, segredos: { DEV_LOGIN: '1', VAPID_PUBLIC_KEY, VAPID_PRIVATE_KEY, GOOGLE_CLIENT_ID: 'x', GOOGLE_CLIENT_SECRET: 'x', AGENT_TOKEN: 'agente-de-teste-1234567890', MV_BOCA_SOQUETE: process.env.MV_BOCA_SOQUETE || join(pasta, 'sem-boca.sock') /* nunca a do ar */ } });
app.env.memoriaLivre = () => 16384; // de mentira, como o resto: com a memória da máquina, no Windows (sem /proc/meminfo) ou no notebook cheio nenhum agente sairia da fila
const db = app.env.DB.cru;
let hermesFalso = null;
try { hermesFalso = await (await import('./hermes-falso.mjs')).ligar(); Object.assign(app.env, hermesFalso.env); } catch (e) { if (e.code !== 'ERR_MODULE_NOT_FOUND') throw e; }
if (process.env.MV_HERMES) app.env.HERMES_URL = `http://127.0.0.1:${process.env.MV_HERMES}`; else inventado = (await import('./controle/hermes-inventado.mjs')).ligarInventado(app.env); // o Controle lê, grava e desfaz, sem Hermes
app.env.memoriaLivre = () => 9000; app.env.memoriaTotal = () => 16000; // igual em todo computador: no Windows não há /proc/meminfo, e sem medida nenhum agente começa

// O reconhecedor de voz de mentira: "ouve" uma palavra a cada meio segundo de som, qualquer som, e firma de 4 em 4. MV_DITADO=porta usa o de verdade (servidor/ditado/motor.py).
const FALA = 'um dois três quatro cinco seis sete oito nove dez onze doze treze catorze quinze dezesseis dezessete dezoito dezenove vinte'.split(' ');
const ditado = { sessoes: new Map(), firmadas: 0, falhar: 0, pedidos: 0, som: 0, apagadas: 0 };
if (process.env.MV_DITADO) app.env.DITADO = (c, o) => real(`http://127.0.0.1:${process.env.MV_DITADO}${c}`, o);
else app.env.DITADO = async (caminho, o) => {
  const u = new URL(caminho, 'http://x'), id = u.pathname.slice(3);
  if (o.method === 'DELETE') { ditado.apagadas++; ditado.sessoes.delete(id); return Response.json({ ok: true }); }
  ditado.pedidos++; if (ditado.falhar > 0) { ditado.falhar--; return new Response('fora', { status: 500 }); }
  const de = Number(u.searchParams.get('de')), n = o.body.byteLength / 2, s = ditado.sessoes.get(id) || (de === 0 && { desde: ditado.firmadas, tem: 0 });
  if (!s || de > s.tem) return Response.json({ erro: 'perdida' }, { status: 409 });
  ditado.som += Math.max(0, de + n - s.tem); s.tem = Math.max(s.tem, de + n); ditado.sessoes.set(id, s); await new Promise(r => setTimeout(r, 120));
  const p = Array.from({ length: Math.floor(s.tem / 8000) }, (_, i) => FALA[(s.desde + i) % FALA.length]), fim = u.searchParams.get('fim') === '1', f = fim ? p.length : p.length - p.length % 4; ditado.firmadas = fim ? 0 : s.desde + f;
  const firmes = []; for (let i = 0; i < f; i += 4) firmes.push(p.slice(i, Math.min(f, i + 4)).join(' '));
  return Response.json({ tem: s.tem, base: fim ? s.tem : f * 8000, firmes, parcial: p.slice(f).join(' ') });
};

// A voz da Rami de mentira: um tom do tamanho da frase. MV_VOZ=1 usa a de verdade (servidor/voz/motor.py).
const voz = { pedidos: 0, acordadas: 0, falhar: 0, demora: 60, cortar: 0, textos: [] }, vozDeVerdade = app.env.VOZ_DELA;
app.env.VOZ_DELA = async (caminho, corpo, o) => {
  if (caminho === '/acordar') voz.acordadas++; else { voz.pedidos++; voz.textos.push(corpo.texto); }
  if (voz.falhar > 0) { voz.falhar--; throw new Error('fora'); }
  if (voz.demora > 60) await new Promise(r => setTimeout(r, voz.demora));
  if (process.env.MV_VOZ) return vozDeVerdade(caminho, corpo, o);
  if (caminho === '/acordar') return Response.json({ ok: true });
  const n = Math.round(corpo.texto.length * 65 * 24), som = Buffer.alloc(n * 2); for (let i = 0; i < n; i++) som.writeInt16LE(Math.round(6000 * Math.sin(i / 24000 * 2 * Math.PI * 330)), i * 2);
  const partes = [som.subarray(0, n & ~1), som.subarray(n & ~1)], cortar = voz.cortar > 0 && voz.cortar--;
  return new Response(new ReadableStream({ start(c) { c.enqueue(partes[0]); if (cortar) return setTimeout(() => c.error(new Error('caiu')), 50); c.enqueue(partes[1]); c.close(); } }), { headers: { 'content-type': 'audio/L16;rate=24000;channels=1' } });
};

// O carteiro de mentira da caixa única: leva pela palavra do título que aparecer na fala; "caro" deixa em dúvida; "violão" é assunto novo; sem pista, o assunto mais recente.
const caixa = { fora: false, demora: 300, pedidos: 0 }, semAcento = t => t.toLowerCase().normalize('NFD').replace(/[\u0300-\u036f]/g, '');
app.env.CARTEIRO = async ({ blocos }) => {
  caixa.pedidos++; await new Promise(r => setTimeout(r, caixa.demora)); if (caixa.fora) throw new Error('cota');
  const l = blocos.slice(0, -1).map(b => b.match(/\[#(\d+)\] (.*)/)).map(m => ({ n: m[1], titulo: semAcento(m[2]) })).reverse(), fala = semAcento(blocos.at(-1).split('FALA NOVA: ')[1]), outro = x => l.find(a => a !== x)?.n || 0;
  if (/violao/.test(fala)) return { texto: `#0 90 #${l[0].n} 90` }; if (/caro/.test(fala)) return { texto: `#${l[0].n} 40 #${outro(l[0])} 10` };
  const a = l.find(a => a.titulo.split(/\s+/).some(p => p.length > 3 && fala.includes(p))) || l[0]; return { texto: `#${a.n} 90 #${outro(a)} 3` };
};
app.env.portaLog = () => {};

/** Peças de mentira na quantidade de verdade: dois terços são arquivos entregues, um terço são tabelas de respostas. O nome do arquivo é o que o servidor tem de virar título. */
const TEMAS = ['mapa das praias de Paraty', 'preço da passagem de volta', 'medidas da sala com a tomada', 'horários do ônibus na volta às aulas', 'planos de internet lado a lado', 'letra da música da caverna', 'desenhos da segunda fase', 'livros emprestados', 'passeios em Paraty com chuva', 'capa e sumário do trabalho'];
function encherMesa(n, convs) {
  const t = Date.now(), arq = db.prepare('INSERT OR IGNORE INTO hermes_arq (id, conv_id, origem, nome, tipo, tamanho, criado) VALUES (?, ?, ?, ?, ?, ?, ?)'), peca = db.prepare("INSERT OR IGNORE INTO mesa_pecas (id, fonte, tipo, titulo, resumo, conv, estado, origem_tipo, origem_id, conteudo, acoes, em) VALUES (?, ?, 'numero', ?, '3 linhas: Dia, Valor', ?, 'pronta', 'fala', ?, ?, '[]', ?)");
  for (let i = 0; i < n; i++) { const em = t - 2 * 36e5 - i * 57 * 6e4, conv = convs[i % convs.length], nome = `${TEMAS[i % 10]}, parte ${Math.floor(i / 10) + 1}`, id = String(i).padStart(4, '0');
    if (i % 3 < 2) arq.run(`arq_${id.padStart(20, 'x')}`, conv, 'hermes', nome.replace(/[ ,]+/g, '-') + '.pdf', 'application/pdf', 40000 + i, em);
    else peca.run(`pc_muitas${id}`, `resp:muitas${id}`, nome[0].toUpperCase() + nome.slice(1), conv, `muitas${id}`, JSON.stringify({ colunas: ['Dia', 'Valor'], linhas: [['Segunda', String(100 + i)], ['Terça', String(80 + i)], ['Quarta', '60']] }), em); }
}
function semear() {
  for (const t of ['docs', 'tx_items', 'card_items', 'hist_items', 'hermes_conv', 'hermes_runs', 'hermes_arq', 'hermes_trabalhos', 'hermes_recados', 'agente_log', 'nota_img', 'quadro_ideias']) db.exec(`DELETE FROM ${t}`);
  db.exec("DELETE FROM kv; INSERT OR REPLACE INTO owner (id, email, name, created, access_token, access_exp, refresh_token, calendar) VALUES (1, 'teste@local', 'Artur Teste', 1, 'x', 9999999999999, 'x', 2)");
  const s = samples();
  for (const [mod, items] of Object.entries(s)) {
    if (!Array.isArray(items)) continue;
    db.prepare('INSERT INTO docs (mod, data, at, rev) VALUES (?, ?, ?, 1)').run(mod, JSON.stringify({ items, ...(mod === 'notes' && s.ngroups ? { groups: s.ngroups } : {}), at: Date.now() }), Date.now());
  }
  novoGoogle(); hermesFalso?.zerar?.(app);
  for (const x of ['porta_falas', 'porta_levadas', 'porta_avisos', 'mesa_pecas', 'mesa_telas', 'mesa_falas', 'mesa_respostas']) db.exec(`DELETE FROM ${x}`);
  db.prepare("INSERT INTO kv (k, v, at) VALUES ('controle_app', '{\"app.porta\":false,\"app.mesa\":false}', 1)").run(); Object.assign(caixa, { fora: false, demora: 300, pedidos: 0 }); // desligada: os outros roteiros contam com a conversa que nasce a cada começo
}
if (!process.env.MV_SEM_SEMEAR) semear(); // a mesma pasta de dados de outro servidor (roteiros/novo_no_antigo.py)
// o mesmo trabalho da ronda da produção: descobre pedidos de aprovação, fecha agentes, faz a Rami contar e notifica
const { cronEstela } = await import('../src/push.js'), { noticiasAbertas } = await import('../src/hermes.js');
const ronda = () => cronEstela(app.env).catch(e => console.error('ronda', e.message));
setInterval(ronda, 1500).unref(); // na produção, de 8 em 8 s: aqui ninguém precisa esperar

let trava = '', presos = 0; // /teste/travar
let cairAte = 0, recusados = 0, menosOInstalador = false;
const atender = app.servidor.listeners('request')[0];
app.servidor.removeAllListeners('request');
app.servidor.on('request', async (q, r) => {
  // POST /teste/avisar?conversa=ID&titulo=T[&trabalho=pronto|falhou]: uma resposta pronta vira notificação de verdade no aparelho registrado
  if (q.method === 'POST' && q.url.startsWith('/teste/avisar')) {
    const u = new URL(q.url, 'http://x').searchParams, id = u.get('conversa') || 'api_teste_aviso', agora = Date.now();
    db.prepare('INSERT INTO hermes_conv (id, title, created, updated) VALUES (?, ?, ?, ?) ON CONFLICT(id) DO UPDATE SET title = excluded.title').run(id, u.get('titulo') || 'Teste', agora, agora);
    db.prepare("INSERT INTO hermes_runs (run_id, conv_id, created, status, fim) VALUES (?, ?, ?, 'completed', ?)").run('run_' + agora.toString(16).padStart(12, '0'), id, agora, agora);
    avisosDeVerdade = true;
    try { r.writeHead(200, { 'content-type': 'application/json' }); r.end(JSON.stringify({ aparelhos: db.prepare('SELECT count(*) n FROM push_subs').get().n, ...await processarPushPendentes(app.env), entregas: db.prepare('SELECT status, last_status FROM push_deliveries').all() })); } finally { avisosDeVerdade = false; }
    return;
  }
  // MV_MARCAS=arquivo: a hora de cada passo da conversa por voz, para a medição (ferramentas/voz/etapas.py)
  if (process.env.MV_MARCAS && /^\/api\/(ditado|voz|hermes\/(conversas\/[^/]+\/(?:enviar|rascunho)|execucoes\/[^/]+\/(firmar|largar|orientar|parar)))/.test(q.url)) { const de = Date.now(), o = q.method + ' ' + q.url; let t1 = 0; const w = r.write.bind(r); r.write = (...a) => { t1 ||= Date.now(); return w(...a); }; r.once('close', () => appendFileSync(process.env.MV_MARCAS, JSON.stringify({ t: de, t1: t1 || Date.now(), fim: Date.now(), o, s: r.statusCode }) + '\n')); }
  if (q.method === 'POST' && q.url.startsWith('/teste/')) {
    const u = new URL(q.url, 'http://x');
    if (u.pathname === '/teste/zerar') semear();
    else if (u.pathname === '/teste/decisoes') { r.writeHead(200, { 'content-type': 'text/plain' }); return r.end(hermesFalso.decisoes.join(' ')); } // aprovações que chegaram ao Hermes de mentira, na ordem
    else if (u.pathname === '/teste/voz') { // ?falhar=N recusa os próximos N; ?cortar=N para no meio do som; ?demora=ms; ?zerar=1. Devolve o que foi pedido
      for (const k of ['falhar', 'cortar', 'demora']) if (u.searchParams.has(k)) voz[k] = Number(u.searchParams.get(k)); if (u.searchParams.has('zerar')) Object.assign(voz, { pedidos: 0, acordadas: 0, falhar: 0, demora: 60, cortar: 0, textos: [] });
      r.writeHead(200, { 'content-type': 'application/json' }); return r.end(JSON.stringify(voz));
    }
    else if (u.pathname === '/teste/ditado') { // ?falhar=N recusa os próximos N; ?esquecer=1 como se tivesse reiniciado; ?zerar=1. Devolve o que ouviu
      if (u.searchParams.get('falhar')) ditado.falhar = Number(u.searchParams.get('falhar')); if (u.searchParams.get('esquecer')) ditado.sessoes.clear();
      if (u.searchParams.get('zerar')) { ditado.sessoes.clear(); Object.assign(ditado, { firmadas: 0, falhar: 0, pedidos: 0, som: 0, apagadas: 0 }); }
      r.writeHead(200, { 'content-type': 'application/json' }); return r.end(JSON.stringify({ ...ditado, sessoes: ditado.sessoes.size }));
    }
    else if (u.pathname === '/teste/noticias') hermesFalso.noticias(Number(u.searchParams.get('falhar') || 0));
    else if (u.pathname === '/teste/resposta') hermesFalso.dizer(u.searchParams.get('texto') || ''); // o que a Rami de mentira responde daqui em diante; vazio = o de sempre
    else if (u.pathname === '/teste/demora') hermesFalso.demorar(Number(u.searchParams.get('ms') || 700)); // quanto a Rami de mentira pensa antes de falar
    else if (u.pathname === '/teste/porta') { // ?v=1 liga a caixa única; &fora=1 o carteiro não responde; &demora=ms. Devolve o que ela guardou
      const v = u.searchParams.get('v'); if (v) db.prepare("UPDATE kv SET v = json_set(v, '$.\"app.porta\"', json(?)) WHERE k = 'controle_app'").run(v === '1' ? 'true' : 'false');
      if (u.searchParams.has('fora')) caixa.fora = u.searchParams.get('fora') === '1'; if (u.searchParams.has('demora')) caixa.demora = Number(u.searchParams.get('demora'));
      r.writeHead(200, { 'content-type': 'application/json' }); return r.end(JSON.stringify({ ...caixa, falas: db.prepare('SELECT * FROM porta_falas ORDER BY em').all(), levadas: db.prepare('SELECT run_id, de, para FROM porta_levadas').all() }));
    }
    else if (u.pathname === '/teste/mesa') { // ?v=1 liga a Mesa, que como a caixa única começa desligada aqui. ?muitas=62&convs=id,id: a quantidade de coisas de um uso de verdade, das últimas 60 h. Devolve o que ela guardou
      const muitas = Number(u.searchParams.get('muitas') || 0); if (muitas) encherMesa(muitas, u.searchParams.get('convs').split(','));
      const v = u.searchParams.get('v'); if (v) db.prepare("UPDATE kv SET v = json_set(v, '$.\"app.mesa\"', json(?)) WHERE k = 'controle_app'").run(v === '1' ? 'true' : 'false');
      r.writeHead(200, { 'content-type': 'application/json' }); return r.end(JSON.stringify({ pecas: db.prepare('SELECT * FROM mesa_pecas ORDER BY em').all(), telas: db.prepare('SELECT * FROM mesa_telas').all(), falas: db.prepare('SELECT * FROM mesa_falas').all(), marcas: db.prepare('SELECT * FROM mesa_marcas').all(), destaques: db.prepare('SELECT * FROM mesa_destaques').all() }));
    }
    else if (u.pathname === '/teste/avisos') avisosDeVerdade = u.searchParams.get('v') === '1';
    else if (u.pathname === '/teste/push') { r.writeHead(200, { 'content-type': 'application/json' }); return r.end(JSON.stringify({ versoes: db.prepare('SELECT DISTINCT versao FROM push_subs ORDER BY versao').all().map(x => x.versao), entregas: db.prepare('SELECT run_id, status, last_status FROM push_deliveries ORDER BY updated').all() })); } // quem se registrou e o que saiu
    else if (u.pathname === '/teste/google-fora') G.fora = true;
    else if (u.pathname === '/teste/google-ok') G.fora = false;
    else if (u.pathname === '/teste/google-dono') { const e = G.lista('primary').find(e => e.id === u.searchParams.get('id')); if (e) e.organizer = { self: u.searchParams.get('eu') === '1' }; } // ?id=gaula: outra pessoa passa a ser quem organizou, e o Google recusa a mudança que o app já fez na tela; &eu=1 volta
    else if (u.pathname === '/teste/google-permissao') G.escopos = escopos = ['calendar.events', ...(u.searchParams.get('lista') === '0' ? [] : ['calendar.calendarlist.readonly'])]; // ?lista=0: a conta ainda sem a permissão nova
    else if (u.pathname === '/teste/taxas') { let b = ''; for await (const x of q) b += x; db.prepare("INSERT INTO kv (k, v, at) VALUES ('rates', ?, ?) ON CONFLICT(k) DO UPDATE SET v = excluded.v, at = excluded.at").run(b, Date.now()); } // CDI, IPCA e previsões inventadas no corpo: o Banco Central não é chamado daqui
    else if (u.pathname === '/teste/cair') { recusados = 0; menosOInstalador = u.searchParams.get('menos') === 'instalador'; cairAte = Date.now() + Number(u.searchParams.get('ms') || 5000); if (cairAte > Date.now()) setTimeout(() => app.servidor.closeAllConnections(), 60); } // a resposta ao vivo, já aberta, cai junto
    else if (u.pathname === '/teste/travar') { // ?v=antes a conexão é aceita e o pedido nem é lido; ?v=depois o servidor faz tudo e a resposta não volta; ?v= destrava. Só o que manda mensagem. Devolve quantos ficaram presos
      if (u.searchParams.has('v')) { trava = u.searchParams.get('v'); presos = 0; } r.writeHead(200, { 'content-type': 'application/json' }); return r.end(JSON.stringify({ trava, presos }));
    }
    else if (u.pathname === '/teste/google') { r.writeHead(200); return r.end(JSON.stringify({ eventos: G.lista('primary').filter(e => e.status !== 'cancelled'), agendas: Object.fromEntries(G.eventos), pedidos: G.pedidos.splice(0) })); }
    else if (u.pathname === '/teste/agentes') { r.writeHead(200, { 'content-type': 'application/json' }); return r.end(JSON.stringify(await hermesFalso.agentes(app))); }
    else if (u.pathname === '/teste/hermes') { r.writeHead(200, { 'content-type': 'application/json' }); return r.end(JSON.stringify(hermesFalso.estado())); } // o que o Hermes de mentira recebeu e como está
    else if (u.pathname === '/teste/recusados') { r.writeHead(200, { 'content-type': 'application/json' }); return r.end(String(recusados)); } // pedidos que bateram na porta desde o último cair
    else if (u.pathname === '/teste/apressar') hermesFalso.apressar(); // o que está sendo escrito agora termina logo
    else if (u.pathname === '/teste/parar') hermesFalso.parar(); // quem ainda trabalha ou espera um OK para já
    else if (u.pathname === '/teste/ronda') await ronda(); // agora, sem esperar a próxima
    else if (u.pathname === '/teste/sossego') { // livre: ninguém trabalhando, nada na fila e nenhuma notícia por contar
      const e = { vivos: hermesFalso.estado().filter(x => !/^(completed|failed|cancelled)$/.test(x.status)).length, trabalhos: db.prepare("SELECT count(*) n FROM hermes_trabalhos WHERE estado IN ('rodando', 'fila')").get().n, noticias: Number(await noticiasAbertas(app.env)) || 0 };
      r.writeHead(200, { 'content-type': 'application/json' }); return r.end(JSON.stringify({ ...e, livre: !e.vivos && !e.trabalhos && !e.noticias }));
    }
    else if (u.pathname === '/teste/uso') hermesFalso.uso(app, u.searchParams.get('cena') || 'bom');
    else if (u.pathname === '/teste/agenda') db.exec('UPDATE owner SET calendar = ' + (u.searchParams.get('v') === '1' ? 2 : 0));
    else { r.writeHead(404); return r.end(); }
    r.writeHead(200); return r.end('ok');
  }
  if (Date.now() < cairAte && !(menosOInstalador && q.url.startsWith('/api/app/'))) { recusados++; return q.socket.destroy(); } // rede caída
  if (trava && (/^\/api\/hermes\/envios\//.test(q.url) || q.method === 'POST' && /^\/api\/hermes\/(conversas(\/[^/]+\/enviar)?|execucoes\/[^/]+\/(orientar|ja)|porta)$/.test(q.url))) { presos++; if (trava === 'antes') return; r.writeHead = () => r; r.write = r.end = () => true; }
  // no lugar da página do Google, volta direto com o código: prova o caminho inteiro do login, menos o Google
  if (q.url.startsWith('/auth/login')) { const w = r.writeHead.bind(r); r.writeHead = (s, h) => { const n = Object.keys(h).find(k => k.toLowerCase() === 'location'); if (s === 302 && n) { const g = new URL(h[n]); h[n] = g.searchParams.get('redirect_uri') + '?code=c&state=' + g.searchParams.get('state'); } return w(s, h); }; }
  atender(q, r);
});
app.servidor.listen(porta, '127.0.0.1', () => console.log(`teste em http://127.0.0.1:${porta}, dados em ${pasta}`));
for (const s of ['SIGTERM', 'SIGINT']) process.on(s, async () => { await app.fechar(500); hermesFalso?.fechar?.(); if (!process.argv[3]) rmSync(pasta, { recursive: true, force: true }); process.exit(0); });
