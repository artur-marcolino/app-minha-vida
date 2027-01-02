// Fica na frente do servidor de teste e responde só pela Mesa, com o conteúdo da maquete aprovada (tools/cena-da-maquete.mjs). O resto passa direto.
//   node cena_mesa_pc.mjs <porta> <porta do servidor de teste> [pasta das figuras]
// GET /cena?nome=cheia&chega=1&muitas=20 troca a cena; GET /cena/estado devolve o que o programa mandou guardar.
import http from 'node:http'; import { readFileSync, existsSync } from 'node:fs'; import { homedir } from 'node:os';
const [porta, atras, img = homedir() + '/Documentos/maquetes-minha-vida/mesa-pc/fonte/img'] = process.argv.slice(2);
const J = JSON.parse(readFileSync(new URL('../../android/desktop/src/test/resources/mesa-pc.json', import.meta.url)));
let S, vez = 1; const hora = o => JSON.parse(JSON.stringify(o), (k, v) => k === 'em' && typeof v === 'number' ? new Date().setHours(0, 0, 0, 0) + v * 60000 : v);
function monta(nome, chega, muitas) { const c = J.cenas[nome], vem = chega ? c.chega : [], pecas = {}; for (const i of c.trab) pecas[J.trab[i].id] = J.trab[i]; for (const i of c.espera) if (J.pedidos[i]) pecas[J.pedidos[i].id] = J.pedidos[i];
  if (!c.nada) for (const p of Object.values(J.pecas)) pecas[p.id] = { ...p, vista: p.vista || !c.np }; for (let i = 1; i <= muitas; i++) pecas['pc_x' + i] = { ...J.pecas.r7, id: 'pc_x' + i, titulo: 'Anotações da aula ' + i, nome: 'Anotações da aula ' + i, em: J.pecas.r7.em - i * 30 };
  S = hora({ ligada: true, marca: '', vez: ++vez, pecas, lugares: c.mesa.map((i, o) => ({ id: 'pc_' + i, on: true, fix: true, o, c: 0, r: 0, t: 'm' })), falas: c.falas.map(i => ({ ...J.falas[i], vista: !c.novas.includes(i) })), pede: [...vem, ...c.espera].map(i => J.espera[i]), frentes: J.frentes, destaques: vem.map(i => ({ ...J.destaques[i] })), maos: false, voz: false }); S.marcas = []; S.mandou = []; S.telas = {}; }
monta('cheia', false, 0);
const corpo = q => new Promise(f => { let b = ''; q.on('data', x => b += x).on('end', () => { try { f(JSON.parse(b || '{}')); } catch { f({}); } }); });
http.createServer(async (q, r) => { const u = new URL(q.url, 'http://x'), p = u.pathname, diz = (o, s = 200) => { r.writeHead(s, { 'content-type': 'application/json' }); r.end(JSON.stringify(o)); };
  if (p === '/cena') { monta(u.searchParams.get('nome') || 'cheia', u.searchParams.get('chega') === '1', +(u.searchParams.get('muitas') || 0)); return diz({ pecas: Object.keys(S.pecas).length, falas: S.falas.length }); }
  if (p === '/cena/estado') return diz({ lugares: S.lugares, marcas: S.marcas, mandou: S.mandou, pecas: S.pecas, destaques: S.destaques });
  const fig = p.match(/^\/api\/hermes\/arquivos\/arq_(\w+)/); if (fig && existsSync(`${img}/${fig[1]}.webp`)) { r.writeHead(200, { 'content-type': 'image/webp' }); return r.end(readFileSync(`${img}/${fig[1]}.webp`)); }
  if (p.startsWith('/api/hermes/mesa')) { const id = p.split('/').at(-1); if (q.method === 'GET') { const t = u.searchParams.get('tela'); return diz({ ...S, lugares: t === 'bancada' ? S.lugares : S.telas[t] || [], telas: undefined, marcas: undefined, mandou: undefined, pecas: Object.values(S.pecas), destaques: S.destaques.filter(d => d.estado !== 'recolhido') }); } const b = await corpo(q); S.mandou.push([q.method, p, b]);
    if (p.endsWith('/marcas')) { S.marcas.push(b); for (const i of b.ids || []) { if ('vista' in b) { S.falas.forEach(f => { if ('fl_' + f.run === i) f.vista = b.vista; }); if (S.pecas[i]) S.pecas[i].vista = b.vista; } if (b.fora) S.pede = S.pede.filter(x => x.id !== i); } return diz({ ok: true }); }
    if (p.includes('/destaques/')) { S.destaques.forEach(d => { if (d.id === id) d.estado = b.estado; }); S.pede = S.pede.filter(x => x.id !== id); const volta = b.estado === null && Object.values(J.espera).find(x => x.id === id); if (volta) S.pede.unshift(hora(volta)); return diz({ ok: true }); }
    if (q.method === 'PUT') { if (id === 'bancada') S.lugares = b.lugares; else S.telas[id] = b.lugares; // como no servidor: uma arrumação por tela
      S.vez = ++vez; return diz({ ok: true, vez }); }
    if (S.pecas[id]) { if ('edicao' in b) S.pecas[id].edicao = b.edicao || undefined; S.pecas[id].versao++; return diz({ ok: true, versao: S.pecas[id].versao }); } return diz({ error: { code: 'not_found', message: 'Essa peça não existe mais.' } }, 404); }
  const x = http.request({ host: '127.0.0.1', port: atras, path: q.url, method: q.method, headers: q.headers }, y => { r.writeHead(y.statusCode, y.headers); y.pipe(r); }); x.on('error', () => r.destroy()); r.on('close', () => x.destroy()); q.pipe(x);
}).listen(+porta, '127.0.0.1', () => console.log('cena em ' + porta));
