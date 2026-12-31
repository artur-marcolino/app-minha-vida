// Dados inventados de Finanças no servidor de demonstração, para ver as telas novas cheias: node ferramentas/roteiros/novo-cena.mjs http://127.0.0.1:8790 [sem-vr] [teto=4100] [nota] [vespera]
// Quatro meses de banco até hoje, contas que se repetem e o VR com o dia da recarga (sem-vr: ele ainda não disse nada; vespera: a regra manda o VR cair amanhã, seja qual for o dia da prova); teto: o que a conta já guarda; nota: mais uma, antiga. Serve ao roteiro do Windows (novo.ps1) e ao mesmo percurso no Linux.
const [B, ...quer] = process.argv.slice(2), semVr = quer.includes('sem-vr'), teto = Number(quer.find(x => x.startsWith('teto='))?.slice(5)), iso = d => d.toISOString().slice(0, 10), agora = new Date(Date.now() - 3 * 36e5), hoje = iso(agora);
const dia = (m, d) => { const x = new Date(Date.UTC(agora.getUTCFullYear(), agora.getUTCMonth() + m + 1, 0)); return iso(new Date(Date.UTC(x.getUTCFullYear(), x.getUTCMonth(), Math.min(d, x.getUTCDate())))); };
const somar = (d, n) => iso(new Date(Date.parse(d + 'T12:00:00Z') + n * 864e5));
const cookie = (await fetch(B + '/auth/dev', { redirect: 'manual' })).headers.getSetCookie().map(c => c.split(';')[0]).find(c => c.startsWith('mv_s='));
const FIXOS = [['aluguel', 'Aluguel', 'PIX IMOBILIARIA CASA BOA', 1450, 10, 'Moradia'], ['condominio', 'Condomínio', 'BOLETO COND EDIFICIO SOL', 325.5, 10, 'Moradia'], ['energia', 'Energia', 'DEB AUT ENERGIA', 118.9, 15, 'Contas'], ['internet', 'Internet', 'DEB AUT INTERNET FIBRA', 99.9, 12, 'Contas'], ['video', 'Streaming de vídeo', 'STREAMING VIDEO', 39.9, 5, 'Assinaturas'], ['estacionamento', 'Estacionamento', 'ESTACIONAMENTO CENTRAL', 260, 3, 'Transporte']];
const tx = [], banco = (d, desc, v, cat, type = 'out') => { if (d <= hoje) tx.push({ id: 't' + tx.length, type, desc, amount: Math.round(v * 100) / 100, cat, date: d, imp: 'p:cena-' + tx.length, bank: 'Banco Teste' }); };
for (let m = -3; m <= 0; m++) {
  const p = [1, .92, 1.08, 1.2][m + 3];
  banco(dia(m, 7), 'SALARIO EMPRESA TESTE', 4200, 'Salário', 'in');
  for (const [, , desc, v, d, cat] of FIXOS) banco(dia(m, d), desc, v, cat);
  [18.4, 23.9, 15.7, 31.2, 19.8, 26.5, 17.3, 22.6].forEach((v, k) => banco(dia(m, 2 + k * 3), 'CORRIDA APP ' + k, v * p, 'Transporte'));
  [86.3, 142.7, 64.9, 118.2, 97.4].forEach((v, k) => banco(dia(m, 3 + k * 5), 'MERCADO BOA PRACA', v * p, 'Mercado'));
  [38.5, 27.9, 61.8, 33.2, 47.6].forEach((v, k) => banco(dia(m, 4 + k * 4), ['PIZZARIA DO LARGO', 'PADARIA NOVA', 'ENTREGA DE COMIDA'][k % 3], v * p, 'Restaurantes'));
  banco(dia(m, 11), 'FARMACIA SAUDE', 42.6 * p, 'Saúde'); banco(dia(m, 18), 'CINEMA CENTRO', 58 * p, 'Lazer'); banco(dia(m, 19), 'TENIS ESPORTIVO', 189.9, 'Compras');
}
const chave = s => s.toLowerCase().replace(/[^a-z]+/g, ''), inicio = dia(-1, 31), vr = [], amanha = somar(hoje, 1), util = d => ![0, 6].includes(new Date(d + 'T12:00:00Z').getUTCDay());
const ultimoUtil = util(amanha) && [1, 2, 3].map(n => somar(amanha, n)).every(d => d.slice(0, 7) !== amanha.slice(0, 7) || !util(d)), recarga = quer.includes('vespera') && !ultimoUtil ? Number(amanha.slice(8)) : 'util';
if (!semVr) { vr.push({ id: 'ajustes', valor: 1800, recarga, acumula: true, inicio, saldoEm: inicio }); for (let k = 0, d = inicio; d <= hoje; d = somar(d, 1), k++) { vr.push({ id: 'v' + k, dia: d, desc: 'Almoço', valor: 33 + k * 7 % 9, origem: 'app' }); if (k % 7 === 3) vr.push({ id: 'm' + k, dia: d, desc: 'Mercado', valor: 141.5, origem: 'app' }); } }
const DOCS = {
  tx: { items: tx }, bills: { items: FIXOS.map(([id, name, desc, amount, day, cat]) => ({ id, name, amount, day, cat, paid: {}, chaves: { [chave(desc)]: 1 } })) }, fixos: { items: [] }, vr: { items: vr }, ajustes: { items: teto ? [{ id: 'financas', teto }] : [] },
  bank: { con: [{ banco: 'Banco Teste', status: 'UPDATED', atualizadoEm: new Date().toISOString() }], items: [{ id: 'c1', nome: 'Conta Banco Teste', tipo: 'conta', final: '0001', saldo: 1286.4 }, { id: 'k1', nome: 'Cartão Banco Teste', tipo: 'cartao', final: '0002', saldo: 934.7, vencimento: somar(hoje, 9) }], inv: [{ id: 'i1', nome: 'CDB Banco Teste', tipo: 'Renda fixa', sub: 'CDB', taxa: '105% do CDI', idx: 'CDI', pct: 105, valor: 6240.35, bruto: 6318.2, aplicado: 5900, ir: 77.85, iof: 0, compra: somar(hoje, -253), venc: somar(hoje, 473), em: hoje, liq: hoje }] },
};
if (quer.includes('nota')) DOCS.notes = d => ({ ...d, items: [{ id: 'nvelha', title: 'Nota de antes da troca', body: 'fica igual', pinned: false, grp: null, updated: Date.now() }, ...(d?.items || [])] });
for (const [mod, novo] of Object.entries(DOCS)) {
  const { revs = {}, docs = {} } = await (await fetch(B + '/api/docs', { headers: { cookie } })).json();
  const r = await fetch(`${B}/api/docs/${mod}`, { method: 'PUT', headers: { cookie, origin: B, 'content-type': 'application/json', 'x-base-rev': String(revs[mod] || 0) }, body: JSON.stringify({ ...(typeof novo === 'function' ? novo(docs[mod]) : novo), at: Date.now() }) });
  if (!r.ok) { console.error(mod, r.status, (await r.text()).slice(0, 200)); process.exit(1); }
}
const ano = agora.getUTCFullYear(), anos = v => ({ data: hoje, anos: Object.fromEntries(v.map((x, i) => [ano + 1 + i, x])) });
await fetch(B + '/teste/taxas', { method: 'POST', body: JSON.stringify({ cdi: 13.15, cdiEm: hoje, selic: 13.25, ipca: 4.4, em: Date.now(), focus: { selic: anos([11.5, 10, 9.5]), ipca: anos([4.1, 3.8, 3.6]) } }) });
console.log('cena pronta:', tx.length, 'lançamentos,', vr.length, 'do VR');
