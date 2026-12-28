// Minha Vida · o VR pela Rami (conversa e voz). As contas estão em shared/vr.ts, as mesmas do app.
//
//   GET    /api/agente/vr                 como está: resta, dá por dia, dia em que acaba, registros do ciclo
//   POST   /api/agente/vr                 registra um gasto { valor, descricao?, dia? }
//   PATCH  /api/agente/vr/:id             muda um registro; DELETE apaga
//   POST   /api/agente/vr/saldo           { saldo }: o que o aplicativo do VR mostra; a diferença entra como "Não registrado"
//   PATCH  /api/agente/vr/ajustes         { valor?, dia_da_recarga? (1 a 31, ou "ultimo-util"), acumula? }
//   POST   /api/agente/vr/recarga         { dia }: uma recarga só caiu nesse dia e a regra não muda; o dia da própria regra tira a correção
//
// Desfazer é o de sempre: POST /api/agente/desfazer/:n.
import { HttpError } from './http.js';
import { readDoc } from './store.js';
import { VR_VALOR, acerto, ajustesVr, jaNoBanco, mesDaRecarga, mesDoVr, recargaDaRegra, registrosVr, somaDias, vale } from './shared/vr.ts';

const json = (o, status = 200) => new Response(JSON.stringify(o), { status, headers: { 'content-type': 'application/json; charset=utf-8', 'cache-control': 'no-store' } });
const falha = (m, s = 400) => new HttpError(s, s === 404 ? 'not_found' : 'bad_request', m);
const SEM = ['domingo', 'segunda', 'terça', 'quarta', 'quinta', 'sexta', 'sábado'], MES = ['janeiro', 'fevereiro', 'março', 'abril', 'maio', 'junho', 'julho', 'agosto', 'setembro', 'outubro', 'novembro', 'dezembro'];
export const reais = v => 'R$ ' + (Math.round(Math.abs(v) * 100) / 100).toFixed(2).replace('.', ',').replace(/\B(?=(\d{3})+(?!\d))/g, '.');
export const diaPorExtenso = d => { const x = new Date(d + 'T00:00:00Z'), n = x.getUTCDay(); return `${n === 0 || n === 6 ? 'no' : 'na'} ${SEM[n]}, ${x.getUTCDate()} de ${MES[x.getUTCMonth()]}`; };

const nomeDoMes = m => `${MES[+m.slice(5) - 1]} de ${m.slice(0, 4)}`;
const mostrar = r => ({ id: r.id, dia: r.dia, descricao: r.desc, valor: r.valor, ...(r.acerto ? { acerto: true } : {}) });

/** O que a Rami lê: números prontos e uma frase, para ela não fazer conta. */
export function retrato(items, hoje) {
  const a = ajustesVr(items, hoje), v = vale(items, hoje), base = { valor_por_mes: a.valor, sobra_acumula: a.acumula };
  if (!v) { const r = registrosVr(items); return { ...base, falta_dia_da_recarga: true, frase: 'Ele ainda não disse em que dia o VR recarrega: pergunte e grave com vr ajustes. Até lá não há saldo nem ritmo.', registros: r.slice(-10).reverse().map(mostrar) }; }
  const cedo = v.fim && v.chance < .5, acaba = v.fim ? somaDias(hoje, v.fim[1]) : null, antes = acaba && acaba < v.ate ? Math.round((Date.parse(v.ate) - Date.parse(acaba)) / 864e5) : 0;
  const frase = v.estado === 'vazio' ? `Nada registrado ainda: ${reais(v.credito)} para ${v.faltam} dias.`
    : v.estado === 'acabou' ? `Acabou ${diaPorExtenso(v.acabou)}. Faltam ${v.faltam} ${v.faltam === 1 ? 'dia' : 'dias'} para a recarga.`
      : v.estado === 'parado' ? `${v.parado} dias sem registro: peça o saldo que o aplicativo do VR mostra (vr saldo).`
        : cedo ? `Neste ritmo, acaba ${diaPorExtenso(acaba)}, ${antes} ${antes === 1 ? 'dia' : 'dias'} antes da recarga.`
          : `No ritmo de ${reais(v.ritmo)} por dia, chega até a recarga.`;
  const falta_o_saldo = v.pedirSaldo && 'Ele nunca disse quanto o aplicativo do VR mostra, então o que resta é um chute: peça e grave com vr saldo.';
  return { ...base, vr_de: nomeDoMes(v.mes), dia_da_recarga: a.recarga === 'util' ? 'último dia útil do mês' : a.recarga, ...(falta_o_saldo ? { falta_o_saldo } : {}), caiu_em: v.de, resta: v.saldo, da_por_dia: Math.round(v.porDia * 100) / 100, ritmo_por_dia: Math.round(v.ritmo * 100) / 100, proxima_recarga: v.ate, faltam_dias: v.faltam, acaba_em: v.estado === 'acabou' ? v.acabou : cedo ? acaba : null, estado: v.estado, frase,
    registros: v.reg.slice(-10).reverse().map(mostrar) };
}

const numero = (v, zero = false) => { const n = Math.round(Number(typeof v === 'string' ? v.trim().replace(/^R\$\s*/i, '').replace(/\.(?=\d{3}(\D|$))/g, '').replace(',', '.') : v) * 100) / 100; if (v == null || v === '' || !Number.isFinite(n) || n < 0 || n > 1e5 || (!zero && !n)) throw falha('Valor inválido: use um número positivo, como 32.50.'); return n; };
const dia = (v, hoje) => { if (v == null || v === '') return hoje; if (!/^\d{4}-\d{2}-\d{2}$/.test(v) || !Number.isFinite(Date.parse(v + 'T00:00:00Z'))) throw falha('Dia inválido: use AAAA-MM-DD.'); if (v > hoje) throw falha('Esse dia ainda não chegou.'); return v; };
const ULTIMO_UTIL = /^(ultimo[- ]?)?(dia[- ]?)?util( do mes)?$/i;
const desc = v => String(v ?? '').trim().slice(0, 80);

/** mudar = o de agente.js: grava com o histórico para desfazer. */
export async function vrRoute(req, env, url, { mudar, corpoJson, uid, hoje }) {
  const m = req.method, id = decodeURIComponent(url.pathname.slice('/api/agente/vr/'.length)), h = hoje();
  const ler = async mod => { const r = await readDoc(env, mod); return Array.isArray(r?.doc?.items) ? r.doc.items : []; };
  const volta = async (s, status = 200, mais = {}) => json({ ok: true, n: s?.n ?? null, ...(s?.depois && s.id !== 'ajustes' ? { registro: mostrar(s.depois) } : {}), ...mais, ...retrato(await ler('vr'), h) }, status);
  const trocar = (acao, alvo, fn) => mudar(env, 'vr', doc => {
    const i = doc.items.findIndex(x => x && String(x.id) === alvo), antes = i < 0 ? null : doc.items[i];
    const depois = fn(antes, doc.items);
    if (depois === undefined || JSON.stringify(antes) === JSON.stringify(depois)) return null;
    if (depois === null) doc.items.splice(i, 1); else if (i < 0) doc.items.push(depois); else doc.items[i] = depois;
    return { id: alvo, acao: antes ? acao : 'criar', antes, depois };
  });

  if (!id && m === 'GET') return json(retrato(await ler('vr'), h));
  if (!id && m === 'POST') {
    const c = await corpoJson(req), novo = { id: uid(), dia: dia(c.dia, h), desc: desc(c.descricao) || 'Comida', valor: numero(c.valor), origem: 'rami' };
    const rep = jaNoBanco(await ler('tx'), novo);
    return volta(await trocar('criar', novo.id, () => novo), 201, rep ? { o_banco_ja_trouxe: { descricao: rep.desc, valor: rep.amount } } : {});
  }
  if (id === 'saldo' && m === 'POST') {
    const alvo = numero((await corpoJson(req)).saldo, true), novo = uid();
    if (!vale(await ler('vr'), h)) throw falha('Falta o dia da recarga: pergunte a ele e grave com vr ajustes.');
    const s = await trocar('criar', novo, (_, items) => { const a = acerto(vale(items, h), alvo, h); return a ? { id: novo, ...a, origem: 'rami' } : undefined; });
    if (!s) await trocar('editar', 'ajustes', a => a.saldoEm ? undefined : { ...a, saldoEm: h }); // já batia: fica dito que ele conferiu
    return volta(s, 200, s ? {} : { ja_batia: true });
  }
  if (id === 'recarga' && m === 'POST') {
    const d = String((await corpoJson(req)).dia ?? ''), V = ajustesVr(await ler('vr'), h);
    if (!/^\d{4}-\d{2}-\d{2}$/.test(d) || !Number.isFinite(Date.parse(d + 'T00:00:00Z')) || somaDias(d, 0) !== d) throw falha('Dia inválido: use AAAA-MM-DD.');
    if (!V.recarga) throw falha('Falta o dia da recarga: pergunte a ele e grave com vr ajustes.');
    const mes = mesDaRecarga(V, d), deste = d.slice(0, 7);
    if (!mes) throw falha(`Nenhuma recarga cai perto desse dia. Pela regra, a de ${nomeDoMes(deste)} cai em ${recargaDaRegra(V, deste)}.`);
    const s = await trocar('editar', 'ajustes', a => {
      const { datas: velhas, ...resto } = a, datas = { ...velhas }; delete datas[mes];
      if (d !== recargaDaRegra(V, mes)) datas[mes] = d;
      return Object.keys(datas).length ? { ...resto, datas } : resto;
    });
    return volta(s, 200, { recarga_corrigida: { vr_de: nomeDoMes(mesDoVr(V, mes)), dia: d } });
  }
  if (id === 'ajustes' && m === 'PATCH') {
    const c = await corpoJson(req), novo = {};
    if (c.valor != null) novo.valor = numero(c.valor);
    if (c.dia_da_recarga != null) { novo.recarga = ULTIMO_UTIL.test(String(c.dia_da_recarga).normalize('NFD').replace(/[\u0300-\u036f]/g, '').trim()) ? 'util' : Number(c.dia_da_recarga); if (novo.recarga !== 'util' && (!Number.isInteger(novo.recarga) || novo.recarga < 1 || novo.recarga > 31)) throw falha('O dia da recarga vai de 1 a 31, ou "ultimo-util" para o último dia útil do mês.'); }
    if (c.acumula != null) novo.acumula = c.acumula === true || c.acumula === 'sim' || c.acumula === 'true';
    if (!Object.keys(novo).length) throw falha('Diga o que mudar: valor, dia_da_recarga ou acumula.');
    return volta(await trocar('editar', 'ajustes', (a, items) => ({ ...(a || { id: 'ajustes', valor: VR_VALOR, acumula: true, inicio: registrosVr(items)[0]?.dia || h }), ...novo })));
  }
  if (id && id !== 'ajustes' && (m === 'PATCH' || m === 'DELETE')) {
    const c = m === 'PATCH' ? await corpoJson(req) : {};
    return volta(await trocar(m === 'PATCH' ? 'editar' : 'apagar', id, a => {
      if (!a) throw falha('Registro do VR não encontrado.', 404);
      if (m === 'DELETE') return null;
      return { ...a, ...(c.valor != null ? { valor: numero(c.valor) * (a.valor < 0 ? -1 : 1) } : {}), ...(desc(c.descricao) ? { desc: desc(c.descricao) } : {}), ...(c.dia ? { dia: dia(c.dia, h) } : {}) };
    }));
  }
  throw falha('Rota do VR desconhecida.', 404);
}
