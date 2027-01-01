// Só para medir a conversa por voz com o Claude de verdade: fica entre o servidor de teste e o Hermes deste notebook, em sessões descartáveis (apagadas no fim).
// Nenhuma ferramenta pode agir: a instrução proíbe, e a primeira que aparecer para a execução na hora. Nenhum dado do dono vai: as instruções do app são trocadas por uma curta.
//   MV_HERMES_ALVO e MV_HERMES_CHAVE (arquivo): outro Hermes, de bancada, no lugar do que está no ar
//   node ferramentas/voz/hermes-com-guarda.mjs <porta> <marcas.jsonl>       no servidor de teste: MV_HERMES=<porta>
import http from 'node:http';
import { appendFileSync, readFileSync } from 'node:fs';
import { homedir } from 'node:os';
const [, , porta, marcas] = process.argv, V = process.env.MV_HERMES_ALVO || 'http://127.0.0.1:8642', chave = process.env.MV_HERMES_CHAVE ? readFileSync(process.env.MV_HERMES_CHAVE, 'utf8').trim() : readFileSync(homedir() + '/.hermes/.env', 'utf8').match(/^API_SERVER_KEY=(.*)$/m)[1].trim().replace(/^["']|["']$/g, '');
const H = { authorization: 'Bearer ' + chave, 'content-type': 'application/json' }, sessoes = new Set(), marcar = (o, d = {}) => appendFileSync(marcas, JSON.stringify({ t: Date.now(), o, ...d }) + '\n');
const INST = 'Você é a Rami, assistente pessoal de um estudante, espirituosa e direta. Isto é um teste de tempo: não use nenhuma ferramenta e não invente dados; o que não souber, brinque e diga que não sabe.';
http.createServer(async (q, r) => {
  const partes = []; for await (const p of q) partes.push(p); let b = Buffer.concat(partes), run = null;
  try {
    const da = q.url.split('?')[0].split('/'); // de sessão que não nasceu aqui, só leitura; e nada além de conversas e execuções se escreve
    if (q.method !== 'GET' && !(q.url === '/v1/runs' || q.url === '/api/sessions' && q.method === 'POST' || da[1] === 'v1' && da[2] === 'runs' || da[2] === 'sessions' && sessoes.has(da[3]))) { r.writeHead(403); return r.end('{}'); }
    if (q.method === 'POST' && q.url === '/v1/runs') { const c = JSON.parse(b); if (!sessoes.has(c.session_id)) throw new Error('sessão de fora'); b = Buffer.from(JSON.stringify({ input: c.input, session_id: c.session_id, instructions: INST, model: process.env.MV_MODELO || 'claude-opus-5-6', provider: 'claude-subscription-directsdk-experimental', model_options: { reasoning: { effort: process.env.MV_ESFORCO || 'high' } } })); run = c.input.split('[[app:estado]]')[0].trim().slice(0, 3000); }
    const x = await fetch(V + q.url, { method: q.method, headers: H, body: b.length ? b : undefined }), eventos = q.url.endsWith('/events') || /\/events\?/.test(q.url), id = q.url.split('/')[3];
    if (!eventos) { const t = Buffer.from(await x.arrayBuffer()); if (run) marcar('claude: pedido', { run: JSON.parse(t).run_id, texto: run }); if (q.url === '/api/sessions' && q.method === 'POST') { const s = JSON.parse(t).session?.id; if (s) sessoes.add(s); } if (q.url.endsWith('/stop')) marcar('claude: parado', { run: id }); r.writeHead(x.status, { 'content-type': x.headers.get('content-type') || 'application/json' }); return r.end(t); }
    r.writeHead(x.status, { 'content-type': 'text/event-stream' }); let viu = false, resto = '';
    for await (const p of x.body) { r.write(p); resto += Buffer.from(p); const l = resto.split('\n'); resto = l.pop(); for (const y of l) if (y.startsWith('data:')) { const e = JSON.parse(y.slice(5)); if (e.event === 'message.delta' && !viu) { viu = true; marcar('claude: primeira palavra', { run: id }); } if (/^tool\./.test(e.event)) { marcar('FERRAMENTA', { run: id }); fetch(`${V}/v1/runs/${id}/stop`, { method: 'POST', headers: H, body: '{}' }); } if (/^run\./.test(e.event)) marcar('claude: ' + e.event, { run: id }); } }
    r.end();
  } catch (e) { r.writeHead(500, { 'content-type': 'application/json' }); r.end(JSON.stringify({ error: String(e.message) })); }
}).listen(+porta, '127.0.0.1');
let saindo = false; const sair = async () => { if (saindo) return; saindo = true; for (const s of sessoes) { const x = await fetch(V + '/api/sessions/' + s, { method: 'DELETE', headers: H }).catch(() => ({ status: 0 })); console.log('sessão apagada', x.status); } process.exit(0); };
process.on('SIGTERM', sair); process.on('SIGINT', sair);
