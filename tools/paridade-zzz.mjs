// Casos do ZZZ e dos planos de IA rodando o JavaScript original (zzz.js e planos.js); o Kotlin tem de dar o mesmo resultado.
//   node tools/paridade-zzz.mjs
import { mkdirSync, readFileSync, writeFileSync } from 'node:fs';
process.env.TZ = 'America/Sao_Paulo';
const RAIZ = new URL('../', import.meta.url), ler = p => readFileSync(new URL(p, RAIZ), 'utf8');
const DIR = new URL('android/nucleo/src/test/resources/paridade/', RAIZ);
mkdirSync(DIR, { recursive: true });
const gravar = (nome, casos) => { writeFileSync(new URL(nome + '.json', DIR), JSON.stringify(casos)); console.log(nome, casos.length); };

// relógio parado: cada caso diz que horas são
let AGORA = 0;
class Relogio extends Date { constructor(...a) { a.length ? super(...a) : super(AGORA); } static now() { return AGORA; } }
const pad = n => String(n).padStart(2, '0'), ymd = d => `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
const S = { zzz: [], tasks: [] };
let csv = '';
const base = {
  Date: Relogio, S, pad, px: () => '', rami: () => '', esc: v => String(v ?? ''), empty: () => '', pl: (n, s, p) => n === 1 ? s : (p || s + 's'), rel: s => s,
  norm: s => String(s || '').toLowerCase().normalize('NFD').replace(/[\u0300-\u036f]/g, ''), today: () => ymd(new Relogio()), relTime: () => '', reduce: null,
  addDays: (s, n) => { const [y, m, d] = s.split('-').map(Number); return ymd(new Date(y, m - 1, d + n)); }, dl: t => { csv = t; }, toast() {}, addEventListener() {}, V: {}, ACOES: {},
};
// o arquivo original sem os imports e sem "export": as funções internas também ficam à mão
const carregar = (arquivo, nomes) => {
  const src = ler(arquivo).replace(/^import .*$/gm, '').replace(/^export /gm, '');
  return new Function(...Object.keys(base), `${src}\nreturn {${nomes.join(',')}}`)(...Object.values(base));
};
const Z = carregar('src/client/app/zzz.js', ['ZD', 'zBatteryState', 'zFmtFullClock', 'zResetTimes', 'zFmtCd', 'zCapInfo', 'zPromoForLv', 'zNeedForAgent', 'zTeamMats', 'zBuildFarmPlan', 'zShortStep', 'zCheckAdditional', 'zBanners', 'zBannerStatus', 'zComputePullPity', 'zSinaisView', 'zExportCSV']);
const P = carregar('src/client/app/planos.js', ['telaPlanosHTML', 'fmtAtualizadoHa']);
const json = n => JSON.parse(ler(`public/zzz/${n}.json`)), porId = l => Object.fromEntries(l.map(x => [x.id, x]));
const D = json('dados');
Object.assign(Z.ZD, { st: 'ok', dados: D, regras: json('regras'), banners: json('banners'), farm: json('farm'), obt: json('motores-obtencao'), agMap: porId(D.agentes), wpMap: porId(D.motores), bbMap: porId(D.bangboos), dsMap: porId(D.discos) });

// acaso com semente: o mesmo arquivo sai igual em qualquer máquina
let s = 20261222;
const r = () => { s |= 0; s = s + 0x6D2B79F5 | 0; let t = Math.imul(s ^ s >>> 15, 1 | s); t = t + Math.imul(t ^ t >>> 7, 61 | t) ^ t; return ((t ^ t >>> 14) >>> 0) / 4294967296; };
const n = k => Math.floor(r() * k), um = a => a[n(a.length)], entre = (a, b) => a + n(b - a + 1);
const HORA = 3600e3, DIA = 24 * HORA, T0 = Date.parse('2026-12-22T21:00:00-03:00');
const quando = () => T0 + n(60 * DIA) - 20 * DIA;

const agente = (id, tem = r() < .8) => ({ id: 'ag:' + id, tipo: 'ag', aid: id, owned: tem, lv: um([1, 10, 20, 29, 30, 40, 45, 50, 59, 60]), ...(r() < .8 ? { promo: n(6) } : {}), mind: n(7), sk: [0, 0, 0, 0, 0].map(() => entre(1, 12)), core: n(7), wid: r() < .3 ? 0 : um(D.motores).id, wlv: um([1, 10, 11, 30, 44, 60]), wref: entre(1, 5), d4: r() < .5 ? um(D.discos).id : 0, d2: r() < .5 ? um(D.discos).id : 0, dst: um(['pronto', 'andamento']), ...(r() < .3 ? { src: 'hoyolab' } : {}) });
const cfg = agora => ({ id: 'cfg', interKnot: entre(1, 60), bat: n(241), batAt: agora - n(30 * HORA), cafe: r() < .7,
  ...(r() < .5 ? { nhWk: String(Z.zResetTimes(agora).weeklyAt), nhDone: n(4) } : {}),
  ...(r() < .5 ? { syncNote: { at: agora - n(40 * HORA), restoreSec: n(86400) } } : {}),
  gacha: { poly: n(40000), tapes: n(90), pity: n(90), guar: r() < .5, alvo: r() < .5 ? um(Z.ZD.banners).id : '', ...(r() < .6 ? { mono: n(900), pityW: n(80), guarW: r() < .5, interKnotPass: r() < .6, memberAte: r() < .5 ? agora + n(40 * DIA) - 5 * DIA : 0, syncAt: agora } : {}) },
  inv: Object.fromEntries(Object.keys(D.materiais).filter(() => r() < .15).map(k => [k, n(k === '10' ? 3e6 : 60)])), wish: [], pulls: [] });
const cal = agora => { const ini = agora - n(20 * DIA), ids = [um(D.agentes), um(D.agentes)]; return { id: 'cal', tipo: 'cal',
  banners: ids.map((a, i) => ({ id: `hl:${i}`, versao: '3.4', fase: 'Fase 1', titulo: 'x', inicio: new Date(ini + i * 10 * DIA).toISOString(), fim: new Date(ini + (i + 1) * 21 * DIA).toISOString(), agentesS: [a.id], agentesA: [], motoresS: [D.motores[0].id], wS: r() < .7 ? [a.motorSig] : [], motoresA: [] })),
  eventos: [0, 1, 2, 3].map(i => ({ id: i, nome: 'Evento ' + i, ini: new Date(agora + (n(30) - 15) * DIA).toISOString(), fim: new Date(agora + (n(30) - 5) * DIA).toISOString(), mono: n(900), got: n(500) })),
  temporadas: { shiyu: { fim: new Date(agora + (n(14) - 4) * DIA).toISOString() }, da: r() < .5 ? { fim: new Date(agora + n(14) * DIA).toISOString() } : undefined } }; };

const contas = [];
for (let i = 0; i < 130; i++) {
  AGORA = quando();
  const ags = [...new Set([um(D.agentes).id, um(D.agentes).id, um(D.agentes).id, um(D.agentes).id])];
  const tm = { id: 'tm:' + i, tipo: 'tm', nome: 'Time ' + i, ags: [...new Set([um(ags), um(ags), um(D.agentes).id])], bb: 0, ...(r() < .8 ? { alvos: { lv: um([20, 30, 50, 60]), sk: entre(1, 12), core: n(7), wlv: um([20, 40, 60]) } } : {}) };
  S.zzz = [cfg(AGORA), ...(r() < .5 ? [cal(AGORA)] : []), ...ags.map(a => agente(a)), tm];
  const doc = JSON.parse(JSON.stringify(S.zzz)), bat = Z.zBatteryState(AGORA), rs = Z.zResetTimes(AGORA), mats = Z.zTeamMats(tm), p = Z.zBuildFarmPlan(mats), h = Z.zSinaisView(), a0 = Z.ZD.agMap[ags[0]], cap = Z.zCapInfo(doc[0].interKnot);
  const num = re => { const m = h.match(re); return m ? Number(m[1].replace(/\./g, '')) : null; };
  csv = ''; Z.zExportCSV();
  contas.push({ agora: AGORA, hoje: base.today(), doc, bat: { cur: bat.cur, max: bat.max, fullAt: bat.fullAt, ms: bat.fullInMs, src: bat.src, txt: Z.zFmtFullClock(bat.fullAt, AGORA) },
    resets: { d: rs.dailyAt, w: rs.weeklyAt, s: rs.shiyuAt, a: rs.deadlyAt, sync: rs.seasonSync }, teto: cap.nivelMax, mats,
    agente: Z.zNeedForAgent(a0, S.zzz.find(x => x.aid === a0.id), { lv: cap.nivelMax, sk: 11, core: 6, wlv: cap.nivelMax }),
    plano: { need: p.need, total: p.totalBat, porDia: p.dailyBat, grupos: Object.keys(p.byGroup), tarefas: p.tasks.map(t => ({ id: t.id, t: t.titulo, g: t.grupo, m: t.modo, l: t.local, q: t.qty, r: t.runs, b: t.batTotal, p: t.prio, f: t.farmavel, c: Z.zShortStep(t.titulo) })), dias: p.days.map(d => ({ dia: d.dia, data: d.data, usada: d.usada, passos: d.steps.map(x => [x.titulo, x.runs, x.bat]) })) },
    sinergia: tm.ags.map(id => { const q = Z.zCheckAdditional(Z.ZD.agMap[id], tm.ags.map(x => Z.ZD.agMap[x])); return q.unknown ? 'VERIFICAR' : q.active ? 'ATIVA' : 'INATIVA'; }),
    banners: Z.zBanners().map(b => ({ id: b.id, t: b.titulo, m: b.motoresS, n: b.nota || '', f: { ativo: 'ATIVO', breve: 'BREVE', fim: 'FIM' }[Z.zBannerStatus(b, AGORA).st] })),
    sinais: { tiros: num(/<span>Tiros<\/span><b>(\d+)/), certo: num(/Pity 90<\/span><b>(\d+)/), suave: num(/soft: (\d+)/), garantido: num(/(?:Garantido|50\/50)<\/span><b>(\d+)/), extra: num(/\+(\d+) tiros/), total: num(/total previsto: <b>(\d+)/), dias: num(/(\d+) dias? até o fim/), membro: num(/Membership \((\d+) dias?\)/), eventos: num(/\+ ([\d.]+) de eventos/), falta90: num(/Faltam (\d+) tiros p\/ pity/), faltaG: num(/Faltam (\d+) tiros p\/ garantido/) }, csv });
}
gravar('zzz', contas);

const pity = [];
for (let i = 0; i < 60; i++) { const l = Array.from({ length: n(40) }, (_, j) => ({ id: String(j), tp: um([2001, 3001]), rk: um(['S', 'A', 'B', 'B', 'B']) })), m = Z.zComputePullPity(l); pity.push({ l, r: l.map(x => m.get(x) ?? null) }); }
gravar('zzz-pity', pity);
gravar('zzz-falta', [-5, 0, 999, 1000, 61e3, HORA, 25 * HORA, 3 * DIA + 5e3, 40 * DIA].map(ms => ({ ms, r: Z.zFmtCd(ms) })));

const NOMES = ['Claude Max (Hermes)', 'claude', 'ChatGPT Plus (Hermes)', 'Gemini Pro', 'Claude (Antigravity)', 'Gemini (Antigravity)', 'Codex', 'Outro plano (X)', ''];
const janela = () => ({ ...um([{ id: '5h', nome: '5 horas' }, { id: 'sessao', nome: 'Sessão' }, { id: 'semana', nome: 'Semana' }, { id: 'weekly', nome: '7 d' }, { id: 'dia', nome: 'Diário' }, { id: 'mes', nome: 'Mês' }, { id: 'opus', nome: 'Opus' }]), usado: um([0, 0.4, 12.5, 49.9, 50, 73.2, 89.6, 90, 99, 100]), renova: r() < .15 ? null : new Date(AGORA + n(9 * DIA) - HORA).toISOString() });
const planos = [], tag = (h, re) => [...h.matchAll(re)].map(m => m[1].trim());
for (let i = 0; i < 250; i++) {
  AGORA = quando();
  const perto = r() < .7, uso = { coletado: new Date(AGORA - n(3 * DIA) * (r() < .5 ? .01 : 1)).toISOString(), planos: Array.from({ length: n(5) }, () => ({ id: 'p' + n(9), nome: um(NOMES), ...(r() < .15 ? { erro: um(['rate limit', 'boom', '429 Too Many']) } : {}), janelas: Array.from({ length: n(4) }, janela).map(j => perto && j.renova && /5h|sessao/.test(j.id) ? { ...j, renova: new Date(AGORA + n(5 * HORA)).toISOString() } : j) })) };
  const h = P.telaPlanosHTML({ uso, status: { online: true } });
  planos.push({ agora: AGORA, uso, titulo: tag(h, /hm-planos-ttl">([^<]*)/g)[0], texto: tag(h, /hm-planos-tx">([^<]*)/g)[0], dica: (tag(h, /hm-dica-tx">RAMI&gt; ([^<]*)/g)[0] || ''), ha: P.fmtAtualizadoHa(uso.coletado, AGORA).replace('Atualizado ', ''),
    planos: h.split('role="listitem"').slice(1).map(x => ({ nome: tag(x, /hm-plano-nome">([^<]*)/g)[0], sub: tag(x, /hm-plano-sub">([^<]*)/g)[0] || '', limite: /quase no limite/.test(x), erro: tag(x, /hm-plano-erro"[^>]*>([^<]*)/g)[0] || '', semUso: /hm-plano-vazio/.test(x), janelas: x.split('hm-jan-rot').slice(1).map(y => [tag(y, /so-pc">([^<]*)/g)[0], tag(y, /so-cel">([^<]*)/g)[0], tag(y, /hm-jan-pct">([^<]*)/g)[0], tag(y, /hm-jan-ren">([^<]*)/g)[0]]) })) });
}
gravar('planos', planos);
