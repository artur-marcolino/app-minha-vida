// Minha Vida · Zenless Zone Zero (HoYoLAB Battle Chronicle) no servidor.
// Baseado nas rotas e no cálculo de DS de seriaati/genshin.py.
// Nunca imprime, registra em log ou devolve os segredos (HOYOLAB_LTUID, HOYOLAB_LTOKEN, ZZZ_UID).
import { HttpError } from './http.js';
import { casDoc } from './bank.js';

const DS_SALT_OVERSEAS = '6s25p5ox5y14umn1p61aqyyvbvvl3lrt';
const RECORD_BASE = 'https://sg-act-public-api.hoyolab.com/event/game_record_zzz/api/zzz/';
const CARD_URL = 'https://bbs-api-os.hoyolab.com/game_record/card/wapi/getGameRecordCard';
const CULTIVATE_BASE = 'https://sg-act-public-api.hoyolab.com/event/nap_cultivate_tool/';

/* ---------- MD5 (RFC 1321) em JS puro para Cloudflare Workers ---------- */
const K = new Uint32Array(64);
for (let i = 0; i < 64; i++) K[i] = Math.floor(Math.abs(Math.sin(i + 1)) * 0x100000000) >>> 0;
const S = [
  7, 12, 17, 22, 7, 12, 17, 22, 7, 12, 17, 22, 7, 12, 17, 22,
  5, 9, 14, 20, 5, 9, 14, 20, 5, 9, 14, 20, 5, 9, 14, 20,
  4, 11, 16, 23, 4, 11, 16, 23, 4, 11, 16, 23, 4, 11, 16, 23,
  6, 10, 15, 21, 6, 10, 15, 21, 6, 10, 15, 21, 6, 10, 15, 21,
];
function md5(str) {
  const bytes = new TextEncoder().encode(str);
  const bitLen = bytes.length * 8;
  const padLen = ((56 - ((bytes.length + 1) % 64)) + 64) % 64;
  const buf = new Uint8Array(bytes.length + 1 + padLen + 8);
  buf.set(bytes);
  buf[bytes.length] = 0x80;
  const dv = new DataView(buf.buffer);
  dv.setUint32(buf.length - 8, bitLen >>> 0, true);
  dv.setUint32(buf.length - 4, Math.floor(bitLen / 0x100000000) >>> 0, true);
  let a0 = 0x67452301, b0 = 0xefcdab89, c0 = 0x98badcfe, d0 = 0x10325476;
  for (let off = 0; off < buf.length; off += 64) {
    const M = new Uint32Array(16);
    for (let j = 0; j < 16; j++) M[j] = dv.getUint32(off + j * 4, true);
    let A = a0, B = b0, C = c0, D = d0;
    for (let i = 0; i < 64; i++) {
      let F, g;
      if (i < 16) { F = (B & C) | (~B & D); g = i; }
      else if (i < 32) { F = (D & B) | (~D & C); g = (5 * i + 1) % 16; }
      else if (i < 48) { F = B ^ C ^ D; g = (3 * i + 5) % 16; }
      else { F = C ^ (B | ~D); g = (7 * i) % 16; }
      F = (F + A + K[i] + M[g]) >>> 0;
      A = D; D = C; C = B;
      B = (B + ((F << S[i]) | (F >>> (32 - S[i])))) >>> 0;
    }
    a0 = (a0 + A) >>> 0; b0 = (b0 + B) >>> 0; c0 = (c0 + C) >>> 0; d0 = (d0 + D) >>> 0;
  }
  const out = new Uint8Array(16), odv = new DataView(out.buffer);
  odv.setUint32(0, a0, true); odv.setUint32(4, b0, true); odv.setUint32(8, c0, true); odv.setUint32(12, d0, true);
  return [...out].map(b => b.toString(16).padStart(2, '0')).join('');
}

/* ---------- DS (Dynamic Secret) conforme genshin.py (genshin/utility/ds.py) ---------- */
const LETTERS = 'abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ';
function generateDynamicSecret(salt = DS_SALT_OVERSEAS) {
  const t = Math.floor(Date.now() / 1000);
  const rnd = crypto.getRandomValues(new Uint8Array(6));
  let r = '';
  for (let i = 0; i < 6; i++) r += LETTERS[rnd[i] % LETTERS.length];
  const h = md5(`salt=${salt}&t=${t}&r=${r}`);
  return `${t},${r},${h}`;
}

/* ---------- Servidor por UID conforme genshin.py (recognize_zzz_server) ---------- */
export function recognizeZzzServer(uid) {
  const s = String(uid || '').trim();
  if (!/^\d{8,10}$/.test(s)) throw new HttpError(400, 'invalid_uid', 'UID do ZZZ inválido nos segredos do servidor.');
  if (s.length === 8) return 'prod_gf_cn';
  const pref = s.slice(0, -8);
  const map = { '10': 'prod_gf_us', '13': 'prod_gf_jp', '15': 'prod_gf_eu', '17': 'prod_gf_sg' };
  if (!map[pref]) throw new HttpError(400, 'invalid_uid', 'Região da UID do ZZZ não reconhecida.');
  return map[pref];
}

export function zzzConfigured(env) {
  return !!(env.HOYOLAB_LTUID && env.HOYOLAB_LTOKEN && env.ZZZ_UID);
}

function zzzCfg(env) {
  const ltuid = String(env.HOYOLAB_LTUID || '').trim();
  const ltoken = String(env.HOYOLAB_LTOKEN || '').trim();
  const uid = String(env.ZZZ_UID || '').trim();
  if (!ltuid || !ltoken || !uid) {
    throw new HttpError(400, 'not_configured', 'A sincronização com a HoYoLAB ainda não está configurada no servidor.');
  }
  return { ltuid, ltoken, uid, server: recognizeZzzServer(uid) };
}

function hoyoHeaders(c, lang = 'en-us') {
  const cookie = `ltuid_v2=${c.ltuid}; ltoken_v2=${c.ltoken}; ltuid=${c.ltuid}; ltoken=${c.ltoken}`;
  return {
    'x-rpc-app_version': '1.5.0',
    'x-rpc-client_type': '5',
    'x-rpc-language': lang,
    'x-rpc-lang': lang,
    'ds': generateDynamicSecret(),
    'cookie': cookie,
    'origin': 'https://act.hoyolab.com',
    'referer': 'https://act.hoyolab.com/',
    'user-agent': 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Safari/537.36',
  };
}

function hoyoErrMsg(retcode, message) {
  const rc = Number(retcode);
  if (rc === -100 || rc === 10001) return 'Cookie da HoYoLAB expirado ou inválido (atualize HOYOLAB_LTOKEN / HOYOLAB_LTUID).';
  if (rc === 10102) return 'Os dados do Battle Chronicle estão privados. Ative a visibilidade pública no app/site da HoYoLAB.';
  if (rc === 10035 || rc === 5003 || rc === 10041 || rc === 1034) return 'A HoYoLAB pediu verificação anti-robô (Geetest). Tente novamente mais tarde ou use a edição manual.';
  if (rc === 10104) return 'UID não encontrada nesta conta HoYoLAB.';
  return `A HoYoLAB recusou (código ${rc}${message ? ': ' + String(message).slice(0, 120) : ''}).`;
}

const EXT_TIMEOUT = 15000; // nenhuma chamada à HoYoLAB segura a execução mais que isso
async function hoyoReq(url, c, { method = 'GET', body = null } = {}) {
  const headers = hoyoHeaders(c);
  if (body != null) headers['content-type'] = 'application/json';
  const r = await fetch(url, { method, headers, body: body != null ? JSON.stringify(body) : undefined, signal: AbortSignal.timeout(EXT_TIMEOUT) });
  if (!r.ok) throw new HttpError(502, 'hoyolab_http', `A HoYoLAB respondeu HTTP ${r.status}.`);
  const j = await r.json().catch(() => null);
  if (!j || typeof j !== 'object') throw new HttpError(502, 'hoyolab_parse', 'Resposta inválida da HoYoLAB.');
  if (Number(j.retcode) !== 0) throw new HttpError(502, 'hoyolab_error', hoyoErrMsg(j.retcode, j.message));
  return j.data || {};
}

function promoForLv(lv) { return lv >= 50 ? 5 : lv >= 40 ? 4 : lv >= 30 ? 3 : lv >= 20 ? 2 : lv >= 10 ? 1 : 0; }

function detectDiscSets(equips) {
  if (!Array.isArray(equips) || !equips.length) return { d4: 0, d2: 0 };
  const counts = {};
  for (const eq of equips) {
    const sid = Number(eq?.equip_suit?.suit_id || 0);
    if (sid) counts[sid] = (counts[sid] || 0) + 1;
  }
  const sorted = Object.entries(counts).sort((a, b) => b[1] - a[1]);
  let d4 = 0, d2 = 0;
  for (const [sid, n] of sorted) {
    if (n >= 4 && !d4) d4 = Number(sid);
    else if (n >= 2 && !d2) d2 = Number(sid);
  }
  return { d4, d2 };
}

function parseSkills(skills) {
  // skill_type: 0=Basic, 2=Dodge, 6=Assist, 1=Special, 3=Chain, 5=Core
  const sk = [1, 1, 1, 1, 1];
  let core = 0;
  const idxMap = { 0: 0, 2: 1, 6: 2, 1: 3, 3: 4 };
  for (const s of Array.isArray(skills) ? skills : []) {
    const t = Number(s.skill_type), lv = Number(s.level) || 1;
    if (t === 5) core = Math.max(0, Math.min(6, lv - 1));
    else if (t in idxMap) sk[idxMap[t]] = Math.max(1, Math.min(12, lv));
  }
  return { sk, core };
}

function extractHoyoTeams(shiyuRes, daRes) {
  const out = [];
  const seen = new Set();
  const pushTeam = (nome, avatars, buddy) => {
    const ags = (Array.isArray(avatars) ? avatars : []).map(a => Number(a?.id)).filter(n => n > 0).slice(0, 3);
    if (!ags.length) return;
    const key = ags.slice().sort((a, b) => a - b).join('-');
    if (seen.has(key)) return;
    seen.add(key);
    out.push({
      id: 'tm:hoyo:' + key,
      tipo: 'tm',
      src: 'hoyolab',
      nome: String(nome || 'Equipe HoYoLAB').slice(0, 50),
      ags,
      bb: Number(buddy?.id || 0),
    });
  };
  // Shiyu Defense (v1 ou v2)
  if (shiyuRes && typeof shiyuRes === 'object') {
    const ver = shiyuRes.hadal_ver;
    const info = ver ? shiyuRes['hadal_info_' + ver] : shiyuRes;
    if (info && typeof info === 'object') {
      if (Array.isArray(info.all_floor_detail) && info.all_floor_detail.length) {
        const floors = info.all_floor_detail.slice().sort((a, b) => (Number(b.layer_index) || 0) - (Number(a.layer_index) || 0));
        const top = floors[0];
        if (top?.node_1) pushTeam(`Shiyu ${top.layer_index || ''} · Lado 1`.trim(), top.node_1.avatars, top.node_1.buddy);
        if (top?.node_2) pushTeam(`Shiyu ${top.layer_index || ''} · Lado 2`.trim(), top.node_2.avatars, top.node_2.buddy);
      }
      const l5 = info.fitfh_layer_detail?.layer_challenge_info_list || info.fifth_layer_detail?.layer_challenge_info_list || [];
      l5.forEach((ly, i) => pushTeam(`Shiyu 5 · Time ${i + 1}`, ly.avatar_list, ly.buddy));
      const l4 = info.fourth_layer_detail?.layer_challenge_info_list || [];
      l4.forEach((ly, i) => pushTeam(`Shiyu 4 · Time ${i + 1}`, ly.avatar_list, ly.buddy));
    }
  }
  // Deadly Assault
  if (daRes && typeof daRes === 'object') {
    const allDa = [...(Array.isArray(daRes.list) ? daRes.list : []), ...(Array.isArray(daRes.hard_list) ? daRes.hard_list : [])];
    for (const ch of allDa) {
      const bossNm = Array.isArray(ch.boss) ? ch.boss[0]?.name : ch.boss?.name;
      pushTeam(bossNm ? `Deadly Assault · ${bossNm}` : 'Deadly Assault', ch.avatar_list, ch.buddy);
    }
  }
  return out;
}

const CHRONICLE_GACHA_TYPES = [
  { key: 'GACHA_TYPE_CHARACTER_UP', tp: 2001 },
  { key: 'GACHA_TYPE_WEAPON_UP', tp: 3001 },
  { key: 'GACHA_TYPE_PERMANENT', tp: 1001 },
  { key: 'GACHA_TYPE_BANGBOO', tp: 5001 },
  { key: 'GACHA_TYPE_CHARACTER_RETURN', tp: 2001 },
  { key: 'GACHA_TYPE_WEAPON_RETURN', tp: 3001 },
];

function parseChroniclePull(it, tp, gk) {
  const id = String(it?.id || '');
  if (!id) return null;
  const d = it.date || {};
  const p2 = n => String(Number(n) || 0).padStart(2, '0');
  const tm = d.year ? `${d.year}-${p2(d.month)}-${p2(d.day)} ${p2(d.hour)}:${p2(d.minute)}:${p2(d.second)}` : '';
  const rk = ['S', 'A', 'B'].includes(it.rarity) ? it.rarity : (Number(it.rank_type) === 4 ? 'S' : Number(it.rank_type) === 3 ? 'A' : 'B');
  return {
    id,
    tp,
    rk,
    nm: String(it.item_name || it.name || '').slice(0, 60),
    tm,
    itemId: Number(it.item_id) || 0,
    itemType: String(it.item_type || '').slice(0, 24),
    gk: gk || '',
  };
}

function parseCurGachaDetail(d) {
  if (!d || typeof d !== 'object') return null;
  const ticketMap = {
    GACHA_TICKET_TYPE_RECHARGE_MONOCHROME: 'mono',
    GACHA_TICKET_TYPE_POLYCHROME: 'poly',
    GACHA_TICKET_TYPE_ENCRYPTED_MASTER_TAPE: 'tapes',
    GACHA_TICKET_TYPE_MASTER_TAPE: 'stdTapes',
    GACHA_TICKET_TYPE_BOOPON: 'boopon',
  };
  const out = {};
  for (const tk of Array.isArray(d.tickets) ? d.tickets : []) {
    const k = ticketMap[tk.ticket_type];
    if (k) out[k] = Math.max(0, Number(tk.ticket_cnt) || 0);
  }
  for (const b of Array.isArray(d.gacha_info_list) ? d.gacha_info_list : []) {
    // sup_lock_show: a HoYoLAB mostra o "cadeado" quando o próximo S do canal é garantido (perdeu o 50/50 antes)
    if (typeof b.sup_lock_show === 'boolean') {
      if (b.gacha_type === 'GACHA_TYPE_CHARACTER_UP') out.guar = b.sup_lock_show;
      else if (b.gacha_type === 'GACHA_TYPE_WEAPON_UP') out.guarW = b.sup_lock_show;
    }
    const need = Number(b.more_s_need_cnt);
    if (!Number.isFinite(need)) continue;
    if (b.gacha_type === 'GACHA_TYPE_CHARACTER_UP') out.pity = Math.max(0, Math.min(89, 90 - need));
    else if (b.gacha_type === 'GACHA_TYPE_WEAPON_UP') out.pityW = Math.max(0, Math.min(79, 80 - need));
    else if (b.gacha_type === 'GACHA_TYPE_PERMANENT') out.pityStd = Math.max(0, Math.min(89, 90 - need));
    else if (b.gacha_type === 'GACHA_TYPE_BANGBOO') out.pityBb = Math.max(0, Math.min(79, 80 - need));
  }
  return Object.keys(out).length ? out : null;
}

const tsIso = s => { const n = Number(s) || 0; return n > 0 ? new Date(n * 1000).toISOString() : ''; };

/* Calendário de banners (gacha_calendar): um cartão por agente S, com os A e os motores da mesma janela */
function parseGachaCalendar(d) {
  if (!d || typeof d !== 'object') return null;
  const av = Array.isArray(d.avatar_gacha_schedule_list) ? d.avatar_gacha_schedule_list : [];
  const wp = Array.isArray(d.weapon_gacha_schedule_list) ? d.weapon_gacha_schedule_list : [];
  if (!av.length) return null;
  const starts = [...new Set(av.map(s => Number(s.start_ts) || 0).filter(Boolean))].sort((a, b) => a - b);
  const nomes = {}, banners = [];
  for (const s of av) {
    const ini = Number(s.start_ts) || 0, fim = Number(s.end_ts) || 0;
    if (!ini || !fim) continue;
    const list = Array.isArray(s.avatar_list) ? s.avatar_list : [];
    for (const a of list) if (Number(a.avatar_id) && a.avatar_name) nomes[Number(a.avatar_id)] = String(a.avatar_name).slice(0, 40);
    const ids = rk => list.filter(a => a.rarity === rk).map(a => Number(a.avatar_id)).filter(Boolean);
    const sIds = ids('S'), aIds = ids('A');
    const w = wp.find(x => Number(x.start_ts) === ini && Number(x.end_ts) === fim);
    const wl = Array.isArray(w?.weapon_list) ? w.weapon_list : [];
    const wS = wl.filter(x => x.rarity === 'S').map(x => Number(x.weapon_id)).filter(Boolean);
    const wA = wl.filter(x => x.rarity === 'A').map(x => Number(x.weapon_id)).filter(Boolean);
    sIds.forEach((sid, i) => banners.push({
      id: `hl:${ini}:${sid}`,
      versao: String(s.version || '').replace(/^v/i, '').slice(0, 12),
      fase: `Fase ${starts.indexOf(ini) + 1}`,
      titulo: nomes[sid] || '',
      inicio: tsIso(ini),
      fim: tsIso(fim),
      agentesS: [sid],
      agentesA: aIds,
      motoresS: wS[i] ? [wS[i]] : [],
      wS,
      motoresA: wA,
    }));
  }
  return banners.length ? { banners, nomes } : null;
}

/* Eventos com Policromos (activity_calendar) */
function parseActivities(d) {
  const list = Array.isArray(d?.activity_list) ? d.activity_list : null;
  if (!list) return null;
  return list.map(e => ({
    id: Number(e.activity_id) || 0,
    nome: String(e.name || '').slice(0, 80),
    ini: tsIso(e.start_ts),
    fim: tsIso(e.end_ts),
    mono: Math.max(0, Number(e.monochrome_cnt) || 0),
    got: Math.max(0, Number(e.monochrome_got_cnt) || 0),
  })).filter(e => e.id && e.fim);
}

/* Início e fim das temporadas (Shiyu Defense e Deadly Assault) direto da conta */
function parseSeasons(indexRes) {
  const out = {};
  for (const ch of Array.isArray(indexRes?.challenge_schedule_list) ? indexRes.challenge_schedule_list : []) {
    const k = ch.challenge_type === 'ChallengeTypeHadal' ? 'shiyu' : ch.challenge_type === 'ChallengeTypeMemBattle' ? 'da' : '';
    if (k && Number(ch.end_ts)) out[k] = { ini: tsIso(ch.start_ts), fim: tsIso(ch.end_ts) };
  }
  return Object.keys(out).length ? out : null;
}

/* Notas em tempo real (note): bateria, diárias e Inter-Knot Membership */
function parseNote(n, now) {
  if (!n || typeof n !== 'object') return null;
  const e = n.energy || {};
  const pair = (o, a, b) => (o && Number.isFinite(Number(o[a])) && Number.isFinite(Number(o[b])) ? { cur: Number(o[a]), max: Number(o[b]) } : null);
  const mc = n.member_card;
  return {
    bat: Number(e.progress?.current ?? 0),
    batMax: Number(e.progress?.max ?? 240),
    restoreSec: Number(e.restore ?? 0),
    vit: Number(n.vitality?.current ?? 0),
    vitMax: Number(n.vitality?.max ?? 400),
    vhs: String(n.vhs_sale?.sale_state || ''),
    cardSign: String(n.card_sign || ''),
    bounty: pair(n.bounty_commission, 'num', 'total'),
    weekly: pair(n.weekly_task, 'cur_point', 'max_point'),
    survey: pair(n.survey_points, 'num', 'total'),
    member: mc && typeof mc === 'object' ? { open: !!mc.is_open, ate: mc.is_open && Number(mc.exp_time) > 0 ? now + Number(mc.exp_time) * 1000 : 0 } : null,
    at: now,
  };
}

function applyNote(cfg, ns, at) {
  if (!ns) return;
  cfg.bat = ns.bat;
  cfg.batAt = at;
  cfg.syncNote = ns;
  if (ns.member) cfg.gacha = Object.assign({}, cfg.gacha || {}, { interKnotPass: ns.member.open, memberAte: ns.member.ate });
}

/* Motores obtidos no histórico de sinais: ids 12xxx (B), 13xxx (A) e 14xxx (S) */
function applyPullDerived(cfg, items, byId) {
  const cnt = {};
  for (const p of Array.isArray(cfg.pulls) ? cfg.pulls : []) {
    const id = Number(p?.itemId) || 0;
    if (id >= 12000 && id < 15000) cnt[id] = (cnt[id] || 0) + 1;
  }
  for (const [k, n] of Object.entries(cnt)) {
    const wid = Number(k);
    let wr = byId.get('wp:' + wid);
    if (!wr) { wr = { id: 'wp:' + wid, tipo: 'wp', wid, owned: true, lv: 1, ref: 1, qty: Math.min(20, n) }; items.push(wr); byId.set(wr.id, wr); }
    wr.owned = true;
    wr.obt = n;
  }
}

/* Histórico de sinais pelo Battle Chronicle (gacha_record, 20 por página, do mais novo para o mais antigo).
   Para cada canal: 1) cabeça: do mais novo até achar uma puxada já salva; 2) cauda: se o canal ainda não foi lido
   até o fim (cfg.pullsCur[canal].fim), continua do ponto mais antigo já salvo até has_more=false. O cursor
   guarda onde parou, então nenhum trecho fica para trás mesmo com o limite de páginas por execução. */
const PRIMARY_GK = { 2001: 'CHARACTER_UP', 3001: 'WEAPON_UP', 1001: 'PERMANENT', 5001: 'BANGBOO' };
const idLess = (a, b) => { try { return BigInt(a) < BigInt(b); } catch { return String(a) < String(b); } };

async function fetchChronicleGacha(c, prevPulls, prevCur, budget) {
  const fresh = [], cur = {};
  for (const [k, v] of Object.entries(prevCur && typeof prevCur === 'object' ? prevCur : {})) if (v && typeof v === 'object') cur[k] = { ...v };
  const known = new Set((prevPulls || []).map(p => String(p.id)));
  const oldest = {};
  for (const p of prevPulls || []) {
    const gk = p?.gk || PRIMARY_GK[Number(p?.tp)];
    if (!gk || !p.id) continue;
    if (!oldest[gk] || idLess(p.id, oldest[gk])) oldest[gk] = String(p.id);
  }
  const uqs = `uid=${encodeURIComponent(c.uid)}&region=${encodeURIComponent(c.server)}`;
  const types = CHRONICLE_GACHA_TYPES.map(ch => ({ ...ch, gk: ch.key.replace('GACHA_TYPE_', '') }));
  let used = 0;
  const page = async (ch, endId) => {
    used++;
    const d = await hoyoReq(`${RECORD_BASE}gacha_record?${uqs}&gacha_type=${ch.key}&end_id=${encodeURIComponent(endId)}`, c);
    return { list: Array.isArray(d?.gacha_item_list) ? d.gacha_item_list : [], more: !!d?.has_more };
  };
  const take = (list, ch) => {
    let hit = false;
    for (const it of list) {
      const p = parseChroniclePull(it, ch.tp, ch.gk);
      if (!p) continue;
      if (known.has(p.id)) { hit = true; continue; }
      known.add(p.id); fresh.push(p);
    }
    return hit;
  };
  // 1) Cabeça de todos os canais primeiro (puxadas novas têm prioridade sobre completar o passado)
  for (const ch of types) {
    let endId = '0';
    while (used < budget) {
      let r;
      try { r = await page(ch, endId); } catch { break; }
      const hit = take(r.list, ch);
      if (!r.list.length || !r.more) { cur[ch.gk] = { fim: true }; break; }
      endId = String(r.list[r.list.length - 1].id || '0');
      if (hit) break;
      // acabou o orçamento antes de encostar no que já estava salvo: a cauda continua daqui na próxima vez
      if (used >= budget) cur[ch.gk] = { fim: false, end: endId };
    }
  }
  // 2) Cauda dos canais que ainda não foram lidos até o fim
  for (const ch of types) {
    if (cur[ch.gk]?.fim) continue;
    let endId = cur[ch.gk]?.end || oldest[ch.gk] || '';
    if (!endId) continue;
    while (used < budget) {
      let r;
      try { r = await page(ch, endId); } catch { break; }
      take(r.list, ch);
      if (!r.list.length || !r.more) { cur[ch.gk] = { fim: true }; break; }
      endId = String(r.list[r.list.length - 1].id || '0');
      cur[ch.gk] = { fim: false, end: endId };
    }
  }
  return { fresh, cur, pend: types.filter(ch => !cur[ch.gk]?.fim).length, used };
}

function mergePulls(cfg, fresh, cur, at) {
  const merged = [...fresh, ...(Array.isArray(cfg.pulls) ? cfg.pulls : [])];
  const seen = new Set(), dedup = [];
  for (const p of merged) {
    if (!p || !p.id || seen.has(p.id)) continue;
    seen.add(p.id); dedup.push(p);
  }
  dedup.sort((a, b) => idLess(b.id, a.id) ? -1 : idLess(a.id, b.id) ? 1 : 0); // ids são números grandes: compara como número
  cfg.pulls = dedup.slice(0, 2000);
  if (cur) cfg.pullsCur = cur;
  cfg.pullsAt = at;
}

// O cron do ZZZ tem gatilho próprio a cada 4 h (wrangler.jsonc), então pode sincronizar em todas as rodadas
const GAP = { manual: 30e3, cron: 3.5 * 3600e3 };
// Orçamento de subrequests (plano grátis: 50 por execução): 9 em paralelo + 2 da temporada anterior
// + até MAX_DETAIL de avatar/info + até MAX_PULL_PAGES páginas de sinais = 43 no pior caso
const MAX_DETAIL = 20;
const MAX_PULL_PAGES = 12;
// "Atualizar histórico" (e a leitura automática ao abrir o hub): 1 cur_gacha_detail + até 40 páginas
const MAX_PULL_PAGES_FULL = 40;

// Trava compartilhada pela sincronização completa e pelo histórico de sinais (não leem e gravam o doc ao mesmo tempo).
// Vence sozinha em 120 s; cada execução só solta a própria (o valor guarda um id único).
async function takeZzzLock(env, reason, now) {
  const lockId = reason + '#' + crypto.randomUUID().slice(0, 8);
  const lock = await env.DB.prepare("INSERT INTO kv (k, v, at) VALUES ('zzz_lock', ?, ?) ON CONFLICT(k) DO UPDATE SET v = excluded.v, at = excluded.at WHERE kv.at < ?").bind(lockId, now, now - 120e3).run();
  return lock.meta.changes ? lockId : null;
}

export async function syncZzz(env, { reason = 'manual' } = {}) {
  const c = zzzCfg(env);
  const now = Date.now(), kind = reason.split(':')[0];
  const last = await env.DB.prepare("SELECT at FROM kv WHERE k = 'zzz_sync'").first();
  if (last && now - last.at < (GAP[kind] ?? GAP.cron)) {
    return { ok: true, skipped: true, at: last.at };
  }
  const lockId = await takeZzzLock(env, reason, now);
  if (!lockId) return { ok: true, busy: true };

  const release = async (ok) => {
    const ops = [env.DB.prepare("DELETE FROM kv WHERE k = 'zzz_lock' AND v = ?").bind(lockId)];
    if (ok) ops.unshift(env.DB.prepare("INSERT INTO kv (k, v, at) VALUES ('zzz_sync', ?, ?) ON CONFLICT(k) DO UPDATE SET v = excluded.v, at = excluded.at").bind(reason, Date.now()));
    await env.DB.batch(ops);
  };

  try {
    const qs = `role_id=${encodeURIComponent(c.uid)}&server=${encodeURIComponent(c.server)}`;
    const uqs = `uid=${encodeURIComponent(c.uid)}&region=${encodeURIComponent(c.server)}`;
    const [cardRes, indexRes, noteRes, basicRes, shiyuRes, daRes, gachaDetailRes, calRes, actRes] = await Promise.all([
      hoyoReq(`${CARD_URL}?uid=${encodeURIComponent(c.ltuid)}`, c).catch(() => null),
      hoyoReq(`${RECORD_BASE}index?${qs}`, c),
      hoyoReq(`${RECORD_BASE}note?${qs}`, c).catch(() => null),
      hoyoReq(`${RECORD_BASE}avatar/basic?${qs}`, c),
      hoyoReq(`${RECORD_BASE}hadal_info_v2?${qs}&schedule_type=1`, c).catch(() => null),
      hoyoReq(`${RECORD_BASE}hadal_mem_detail_v2?${uqs}&schedule_type=1`, c).catch(() => null),
      hoyoReq(`${RECORD_BASE}cur_gacha_detail?${uqs}`, c).catch(() => null),
      hoyoReq(`${RECORD_BASE}gacha_calendar?${uqs}`, c).catch(() => null),
      hoyoReq(`${RECORD_BASE}activity_calendar?${uqs}`, c).catch(() => null),
    ]);
    const cal = parseGachaCalendar(calRes);
    const eventos = parseActivities(actRes);
    const temporadas = parseSeasons(indexRes);
    const buddies = Array.isArray(indexRes?.buddy_list) ? indexRes.buddy_list : null;

    // Se a temporada atual de Shiyu ou Deadly Assault não tiver times ainda, tenta a anterior
    let hoyoTeams = extractHoyoTeams(shiyuRes, daRes);
    if (!hoyoTeams.length) {
      const [prevShiyu, prevDa] = await Promise.all([
        hoyoReq(`${RECORD_BASE}hadal_info_v2?${qs}&schedule_type=2`, c).catch(() => null),
        hoyoReq(`${RECORD_BASE}hadal_mem_detail_v2?${uqs}&schedule_type=2`, c).catch(() => null),
      ]);
      hoyoTeams = extractHoyoTeams(prevShiyu, prevDa);
    }

    const gachaCur = parseCurGachaDetail(gachaDetailRes);

    // Nível Inter-Knot via GameRecordCard (game_id === 8) ou fallback
    let interKnot = null;
    const zzzCard = (cardRes?.list || []).find(g => Number(g.game_id) === 8);
    if (zzzCard && Number(zzzCard.level) > 0) interKnot = Math.min(60, Number(zzzCard.level));

    // Lista básica de agentes
    const basicList = Array.isArray(basicRes?.avatar_list) ? basicRes.avatar_list : [];
    const agentIds = basicList.map(a => Number(a.id)).filter(n => n > 0);

    // Doc atual: ids de puxadas já salvas e quando cada agente teve o detalhe lido pela última vez
    const curRow = await env.DB.prepare("SELECT data FROM docs WHERE mod = 'zzz'").first();
    let prevPulls = [], prevCur = {};
    const prevAg = new Map();
    try {
      const parsedCur = curRow ? JSON.parse(curRow.data) : null;
      const prevItems = Array.isArray(parsedCur?.items) ? parsedCur.items : [];
      const prevCfg = prevItems.find(x => x.id === 'cfg');
      prevPulls = Array.isArray(prevCfg?.pulls) ? prevCfg.pulls : [];
      prevCur = prevCfg?.pullsCur || {};
      for (const x of prevItems) if (x && x.tipo === 'ag') prevAg.set(Number(x.aid), x);
    } catch { /* ignora */ }

    // Buscar detalhes (habilidades, núcleo, motor, discos) 1 agente por chamada (a HoYoLAB recusa múltiplos id_list[] juntos).
    // Ordem: nunca lidos, depois os que mudaram de nível/mindscape, depois os lidos há mais tempo (rodízio).
    // Limite de MAX_DETAIL por execução para caber no limite de subrequests do Workers.
    const prio = b => {
      const r = prevAg.get(Number(b.id));
      if (!r || !r.detAt || !Array.isArray(r.sk)) return [0, 0];
      if (Number(r.lv) !== Number(b.level) || Number(r.mind || 0) !== Number(b.rank || 0)) return [1, r.detAt];
      return [2, r.detAt];
    };
    const sortedIds = basicList
      .filter(a => Number(a.id) > 0)
      .map(a => ({ id: Number(a.id), p: prio(a), lv: Number(a.level) || 0 }))
      .sort((a, b) => a.p[0] - b.p[0] || a.p[1] - b.p[1] || b.lv - a.lv)
      .map(a => a.id)
      .slice(0, MAX_DETAIL);
    const fullMap = new Map();
    for (let i = 0; i < sortedIds.length; i += 6) {
      const slice = sortedIds.slice(i, i + 6);
      await Promise.all(slice.map(async id => {
        try {
          const det = await hoyoReq(`${RECORD_BASE}avatar/info?${qs}&id_list[]=${id}`, c);
          for (const av of det?.avatar_list || []) fullMap.set(Number(av.id), av);
        } catch { /* mantém dados básicos */ }
      }));
    }

    // Buscar puxadas recentes direto pelo Battle Chronicle (sem precisar de authkey)
    const gr = await fetchChronicleGacha(c, prevPulls, prevCur, MAX_PULL_PAGES);
    const freshPulls = gr.fresh;

    // Gravar no doc 'zzz' preservando equipes manuais, inventário manual, lista de desejos, etc.
    const syncedAt = Date.now();
    // Bateria, diárias e Inter-Knot Membership em tempo real
    const noteSummary = parseNote(noteRes, syncedAt);
    let totalPulls = 0;
    await casDoc(env, 'zzz', cur => {
      const items = Array.isArray(cur?.items) ? cur.items.slice() : [];
      const byId = new Map(items.map(x => [x.id, x]));

      let cfg = byId.get('cfg');
      if (!cfg) {
        cfg = { id: 'cfg', interKnot: 50, uid: '', bat: 180, batAt: syncedAt, cafe: true, syncAt: 0, syncErr: '', gacha: { poly: 0, tapes: 0, pity: 0, guar: false, pityW: 0, guarW: false, alvo: '' }, wish: [], inv: {}, pulls: [] };
        items.push(cfg); byId.set('cfg', cfg);
      }
      if (interKnot) { cfg.interKnot = interKnot; cfg.ikAt = syncedAt; }
      cfg.syncAt = syncedAt;
      cfg.syncErr = '';
      const st = indexRes?.stats || {};
      cfg.activeDays = Number(st.active_days || cfg.activeDays || 0);
      cfg.reputation = String(st.world_level_name || cfg.reputation || '');
      cfg.stats = { conquistas: Number(st.achievement_count) || 0, agentes: Number(st.avatar_num) || 0, bangboos: Number(st.buddy_num) || 0 };
      applyNote(cfg, noteSummary, syncedAt);
      if (gachaCur) {
        cfg.gacha = Object.assign({}, cfg.gacha || {}, gachaCur, { syncAt: syncedAt });
      }

      // Calendário (banners, eventos com Policromos, temporadas): só troca o que veio nesta leitura
      let calRec = byId.get('cal');
      if (!calRec) { calRec = { id: 'cal', tipo: 'cal' }; items.push(calRec); byId.set('cal', calRec); }
      if (cal) { calRec.banners = cal.banners; calRec.nomes = cal.nomes; }
      if (eventos) calRec.eventos = eventos;
      if (temporadas) calRec.temporadas = temporadas;
      calRec.at = syncedAt;

      // Bangboos da conta (nível e estrelas)
      if (buddies) {
        for (const b of buddies) {
          const bid = Number(b?.id);
          if (!bid) continue;
          let br = byId.get('bb:' + bid);
          if (!br) { br = { id: 'bb:' + bid, tipo: 'bb', bid }; items.push(br); byId.set(br.id, br); }
          br.owned = true;
          br.lv = Math.max(1, Number(b.level) || 1);
          br.star = Math.max(0, Number(b.star) || 0);
        }
      }
      mergePulls(cfg, freshPulls, gr.cur, syncedAt);
      totalPulls = (cfg.pulls || []).length;
      applyPullDerived(cfg, items, byId);

      // Sincronizar agentes e motores equipados
      for (const b of basicList) {
        const aid = Number(b.id);
        if (!aid) continue;
        const full = fullMap.get(aid);
        const lv = Math.max(1, Math.min(60, Number(full?.level ?? b.level) || 1));
        const mind = Math.max(0, Math.min(6, Number(full?.rank ?? b.rank) || 0));
        let rec = byId.get('ag:' + aid);
        if (!rec) { rec = { id: 'ag:' + aid, tipo: 'ag', aid }; items.push(rec); byId.set(rec.id, rec); }
        rec.owned = true;
        rec.src = 'hoyolab';
        rec.lv = lv;
        rec.promo = promoForLv(lv - 1);
        rec.mind = mind;
        if (full) {
          const { sk, core } = parseSkills(full.skills);
          rec.sk = sk;
          rec.core = core;
          rec.detAt = syncedAt;
          if (full.weapon && Number(full.weapon.id)) {
            const wid = Number(full.weapon.id), wlv = Number(full.weapon.level) || 1, wref = Number(full.weapon.star) || 1;
            rec.wid = wid; rec.wlv = wlv; rec.wref = wref;
            let wr = byId.get('wp:' + wid);
            if (!wr) { wr = { id: 'wp:' + wid, tipo: 'wp', wid, owned: true, lv: wlv, ref: wref, qty: 1 }; items.push(wr); byId.set(wr.id, wr); }
            else { wr.owned = true; if (wlv > (wr.lv || 0)) wr.lv = wlv; if (wref > (wr.ref || 0)) wr.ref = wref; }
          }
          const ds = detectDiscSets(full.equip);
          if (ds.d4) rec.d4 = ds.d4;
          if (ds.d2) rec.d2 = ds.d2;
        }
      }

      // Sincronizar times de Shiyu Defense e Deadly Assault sem tocar nos times manuais
      const capLv = (cfg.interKnot || 50) >= 50 ? 60 : (cfg.interKnot || 50) >= 40 ? 50 : (cfg.interKnot || 50) >= 30 ? 40 : (cfg.interKnot || 50) >= 20 ? 30 : 20;
      for (const tm of hoyoTeams) {
        const ex = byId.get(tm.id);
        if (ex) {
          ex.ags = tm.ags;
          if (tm.bb) ex.bb = tm.bb;
          ex.src = 'hoyolab';
        } else {
          const novo = { ...tm, alvos: { lv: capLv, sk: 11, core: 6, wlv: capLv } };
          items.push(novo); byId.set(novo.id, novo);
        }
      }

      return { items, at: syncedAt };
    });

    await release(true);
    return {
      ok: true,
      at: syncedAt,
      agents: agentIds.length,
      detailed: fullMap.size,
      interKnot,
      note: !!noteSummary,
      teams: hoyoTeams.length,
      gachaCur: !!gachaCur,
      pullsAdded: freshPulls.length,
      pullsTotal: totalPulls,
      pullsPend: gr.pend,
      banners: cal ? cal.banners.length : 0,
      eventos: eventos ? eventos.length : 0,
      bangboos: buddies ? buddies.length : 0,
    };
  } catch (e) {
    await release(false);
    const msg = e?.message || 'Erro ao sincronizar com a HoYoLAB.';
    try {
      await casDoc(env, 'zzz', cur => {
        const items = Array.isArray(cur?.items) ? cur.items.slice() : [];
        let cfg = items.find(x => x.id === 'cfg');
        if (!cfg) { cfg = { id: 'cfg', interKnot: 50, bat: 180, batAt: Date.now(), cafe: true, gacha: {}, wish: [], inv: {}, pulls: [] }; items.push(cfg); }
        cfg.syncErr = String(msg).slice(0, 240);
        cfg.syncErrAt = Date.now();
        return { items, at: Date.now() };
      });
    } catch { /* ignora erro secundário */ }
    throw e;
  }
}

/* ---------- Histórico de Sinais (Signal Search via link authkey) ---------- */
const GACHA_ENDPOINTS = [
  { tp: 2001, gt: 2, nome: 'Canal Exclusivo' },
  { tp: 3001, gt: 3, nome: 'Canal de Motor' },
  { tp: 1001, gt: 1, nome: 'Canal Estável' },
  { tp: 5001, gt: 5, nome: 'Canal Bangboo' },
];

export async function importZzzGacha(env, rawUrl) {
  let u;
  try { u = new URL(String(rawUrl || '').trim()); } catch { throw new HttpError(400, 'invalid_url', 'Cole um link válido de histórico do ZZZ.'); }
  if (u.protocol !== 'https:' || !/(^|\.)(hoyoverse|mihoyo)\.com$/i.test(u.hostname)) {
    throw new HttpError(400, 'invalid_host', 'O link precisa ser do domínio oficial hoyoverse.com ou mihoyo.com.');
  }
  const authkey = u.searchParams.get('authkey');
  if (!authkey) throw new HttpError(400, 'missing_authkey', 'Não encontrei o parâmetro authkey no link colado.');

  const baseParams = {
    authkey_ver: u.searchParams.get('authkey_ver') || '1',
    sign_type: u.searchParams.get('sign_type') || '2',
    auth_appid: u.searchParams.get('auth_appid') || 'webview_gacha',
    game_biz: u.searchParams.get('game_biz') || 'nap_global',
    lang: u.searchParams.get('lang') || 'en',
    authkey,
    size: '20',
  };
  const apiBase = u.hostname.includes('mihoyo.com')
    ? 'https://public-operation-nap.mihoyo.com/common/gacha_record/api/getGachaLog'
    : 'https://public-operation-nap-sg.hoyoverse.com/common/gacha_record/api/getGachaLog';

  // Ler IDs já salvos para parar a paginação assim que alcançar puxadas antigas
  const row = await env.DB.prepare("SELECT data FROM docs WHERE mod = 'zzz'").first();
  let existingIds = new Set(), prevCur = {};
  const oldest = {}; // puxada mais antiga já salva de cada canal: daqui a paginação pula o trecho que já conhece
  try {
    const cur = row ? JSON.parse(row.data) : null;
    const cfg = (cur?.items || []).find(x => x.id === 'cfg');
    existingIds = new Set((cfg?.pulls || []).map(p => String(p.id)));
    prevCur = cfg?.pullsCur || {};
    for (const p of cfg?.pulls || []) { const tp = Number(p?.tp); if (p?.id && (!oldest[tp] || idLess(p.id, oldest[tp]))) oldest[tp] = String(p.id); }
  } catch { /* ignora */ }

  const fresh = [];
  let used = 0, pend = false; // cada página é uma chamada externa, e o plano grátis permite 50 por execução
  for (const ch of GACHA_ENDPOINTS) {
    if (pend) break;
    let endId = '0', pulou = false;
    for (let page = 0; page < 50; page++) {
      if (used >= 45) { pend = true; break; }
      used++;
      const qs = new URLSearchParams({
        ...baseParams,
        gacha_type: String(ch.gt),
        real_gacha_type: String(ch.tp),
        page: String(page + 1),
        end_id: endId,
      });
      const r = await fetch(`${apiBase}?${qs}`, { headers: { 'user-agent': 'Mozilla/5.0' }, signal: AbortSignal.timeout(EXT_TIMEOUT) });
      if (!r.ok) throw new HttpError(502, 'gacha_http', `HoYoverse respondeu HTTP ${r.status} ao ler o histórico.`);
      const j = await r.json().catch(() => null);
      if (!j || Number(j.retcode) !== 0) {
        const rc = Number(j?.retcode);
        if (rc === -101) throw new HttpError(400, 'authkey_expired', 'O link (authkey) expirou. Abra o histórico no jogo novamente para gerar um link novo.');
        throw new HttpError(502, 'gacha_error', `HoYoverse recusou o histórico (código ${rc}: ${String(j?.message || '').slice(0, 100)}).`);
      }
      const list = j.data?.list || [];
      if (!list.length) break;
      let hitOld = false;
      for (const it of list) {
        const id = String(it.id || '');
        if (!id) continue;
        if (existingIds.has(id)) { hitOld = true; continue; }
        existingIds.add(id);
        const rkNum = Number(it.rank_type);
        fresh.push({
          id,
          tp: ch.tp,
          rk: rkNum === 4 ? 'S' : rkNum === 3 ? 'A' : 'B',
          nm: String(it.name || '').slice(0, 60),
          tm: String(it.time || '').slice(0, 19),
          itemId: Number(it.item_id) || 0,
        });
      }
      if (list.length < 20) break;
      endId = String(list[list.length - 1].id || '0');
      if (hitOld) {
        // achou puxada conhecida: só continua para trás se o histórico deste canal ainda não estiver completo,
        // e aí salta direto para a mais antiga já salva em vez de reler o meio
        if (prevCur[PRIMARY_GK[ch.tp]]?.fim) break;
        if (!pulou && oldest[ch.tp] && idLess(oldest[ch.tp], endId)) { endId = oldest[ch.tp]; pulou = true; }
      }
      await new Promise(res => setTimeout(res, 220));
    }
  }

  let totalPulls = 0, pityEx = null;
  await casDoc(env, 'zzz', cur => {
    const items = Array.isArray(cur?.items) ? cur.items.slice() : [];
    let cfg = items.find(x => x.id === 'cfg');
    if (!cfg) { cfg = { id: 'cfg', interKnot: 50, bat: 180, batAt: Date.now(), cafe: true, gacha: {}, wish: [], inv: {}, pulls: [] }; items.push(cfg); }
    const keepCur = cfg.pullsCur, keepAt = cfg.pullsAt;
    mergePulls(cfg, fresh, null, Date.now());
    if (keepCur) cfg.pullsCur = keepCur; if (keepAt) cfg.pullsAt = keepAt; // os cursores são do Battle Chronicle: a importação não mexe
    totalPulls = cfg.pulls.length;
    applyPullDerived(cfg, items, new Map(items.map(x => [x.id, x])));
    // Pity de cada canal pelo histórico, só quando a HoYoLAB ainda não informou (cur_gacha_detail é mais exato)
    if (!cfg.gacha?.syncAt) {
      const pityOf = (tp, cap) => { const l = cfg.pulls.filter(p => Number(p.tp) === tp); if (!l.length) return null; const i = l.findIndex(p => p.rk === 'S'); return i < 0 ? Math.min(cap - 1, l.length) : i; };
      const pit = { pity: pityOf(2001, 90), pityW: pityOf(3001, 80), pityStd: pityOf(1001, 90), pityBb: pityOf(5001, 80) };
      for (const k of Object.keys(pit)) if (pit[k] == null) delete pit[k];
      cfg.gacha = Object.assign({}, cfg.gacha, pit);
      pityEx = pit.pity ?? null;
    }
    return { items, at: Date.now() };
  });

  return { ok: true, added: fresh.length, total: totalPulls, pity: pityEx, pend };
}

/* ---------- Histórico completo de Sinais direto pelo Battle Chronicle (sem authkey) ---------- */
export async function syncZzzChronicleGacha(env) {
  const c = zzzCfg(env);
  const now = Date.now();
  // intervalo mínimo de 20 s (o app chama sozinho ao abrir o hub e pelo botão; evita leitura dobrada)
  const last = await env.DB.prepare("SELECT at FROM kv WHERE k = 'zzz_gacha'").first();
  if (last && now - last.at < 20e3) return { ok: true, skipped: true, at: last.at, added: 0 };
  const lockId = await takeZzzLock(env, 'gacha', now);
  if (!lockId) return { ok: true, busy: true, added: 0 };
  try {
    return await chronicleGachaLocked(env, c, now);
  } finally {
    await env.DB.prepare("DELETE FROM kv WHERE k = 'zzz_lock' AND v = ?").bind(lockId).run();
  }
}
async function chronicleGachaLocked(env, c, now) {
  await env.DB.prepare("INSERT INTO kv (k, v, at) VALUES ('zzz_gacha', 'gacha', ?) ON CONFLICT(k) DO UPDATE SET v = excluded.v, at = excluded.at").bind(now).run();
  const row = await env.DB.prepare("SELECT data FROM docs WHERE mod = 'zzz'").first();
  let prevPulls = [], prevCur = {};
  try {
    const cur = row ? JSON.parse(row.data) : null;
    const cfg = (cur?.items || []).find(x => x.id === 'cfg');
    prevPulls = Array.isArray(cfg?.pulls) ? cfg.pulls : [];
    prevCur = cfg?.pullsCur || {};
  } catch { /* ignora */ }

  const uqs = `uid=${encodeURIComponent(c.uid)}&region=${encodeURIComponent(c.server)}`;
  const [gachaDetailRes, gr] = await Promise.all([
    hoyoReq(`${RECORD_BASE}cur_gacha_detail?${uqs}`, c).catch(() => null),
    fetchChronicleGacha(c, prevPulls, prevCur, MAX_PULL_PAGES_FULL),
  ]);
  const fresh = gr.fresh;
  const gachaCur = parseCurGachaDetail(gachaDetailRes);
  const syncedAt = Date.now();
  let total = 0;

  await casDoc(env, 'zzz', cur => {
    const items = Array.isArray(cur?.items) ? cur.items.slice() : [];
    let cfg = items.find(x => x.id === 'cfg');
    if (!cfg) { cfg = { id: 'cfg', interKnot: 50, bat: 180, batAt: syncedAt, cafe: true, gacha: {}, wish: [], inv: {}, pulls: [] }; items.push(cfg); }
    if (gachaCur) cfg.gacha = Object.assign({}, cfg.gacha || {}, gachaCur, { syncAt: syncedAt });
    mergePulls(cfg, fresh, gr.cur, syncedAt);
    total = cfg.pulls.length;
    applyPullDerived(cfg, items, new Map(items.map(x => [x.id, x])));
    return { items, at: syncedAt };
  });

  return { ok: true, added: fresh.length, total, pend: gr.pend, gachaCur: !!gachaCur, at: syncedAt };
}

/* ---------- Leitura leve só das notas (bateria, diárias, Membership): 1 chamada à HoYoLAB ---------- */
export async function refreshZzzNote(env) {
  const c = zzzCfg(env);
  const now = Date.now();
  const last = await env.DB.prepare("SELECT at FROM kv WHERE k = 'zzz_note'").first();
  if (last && now - last.at < 60e3) return { ok: true, skipped: true, at: last.at };
  await env.DB.prepare("INSERT INTO kv (k, v, at) VALUES ('zzz_note', 'note', ?) ON CONFLICT(k) DO UPDATE SET v = excluded.v, at = excluded.at").bind(now).run();
  const qs = `role_id=${encodeURIComponent(c.uid)}&server=${encodeURIComponent(c.server)}`;
  const ns = parseNote(await hoyoReq(`${RECORD_BASE}note?${qs}`, c), now);
  if (!ns) return { ok: false, at: now };
  await casDoc(env, 'zzz', cur => {
    const items = Array.isArray(cur?.items) ? cur.items.slice() : [];
    const cfg = items.find(x => x.id === 'cfg');
    if (!cfg) return null; // sem a primeira sincronização completa não há o que atualizar
    applyNote(cfg, ns, now);
    return { items, at: now };
  });
  return { ok: true, at: now, bat: ns.bat, batMax: ns.batMax };
}
