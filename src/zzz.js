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

async function hoyoReq(url, c, { method = 'GET', body = null } = {}) {
  const headers = hoyoHeaders(c);
  if (body != null) headers['content-type'] = 'application/json';
  const r = await fetch(url, { method, headers, body: body != null ? JSON.stringify(body) : undefined });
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

function parseChroniclePull(it, tp) {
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
    const need = Number(b.more_s_need_cnt);
    if (!Number.isFinite(need)) continue;
    if (b.gacha_type === 'GACHA_TYPE_CHARACTER_UP') out.pity = Math.max(0, Math.min(89, 90 - need));
    else if (b.gacha_type === 'GACHA_TYPE_WEAPON_UP') out.pityW = Math.max(0, Math.min(79, 80 - need));
    else if (b.gacha_type === 'GACHA_TYPE_PERMANENT') out.pityStd = Math.max(0, Math.min(89, 90 - need));
    else if (b.gacha_type === 'GACHA_TYPE_BANGBOO') out.pityBb = Math.max(0, Math.min(79, 80 - need));
  }
  return Object.keys(out).length ? out : null;
}

async function fetchChronicleGacha(c, existingIds, maxPagesByType) {
  const fresh = [];
  const uqs = `uid=${encodeURIComponent(c.uid)}&region=${encodeURIComponent(c.server)}`;
  for (const ch of CHRONICLE_GACHA_TYPES) {
    const maxPages = maxPagesByType[ch.key] || 0;
    if (!maxPages) continue;
    let endId = '0';
    for (let page = 0; page < maxPages; page++) {
      let data;
      try {
        data = await hoyoReq(`${RECORD_BASE}gacha_record?${uqs}&gacha_type=${ch.key}&end_id=${encodeURIComponent(endId)}`, c);
      } catch {
        break;
      }
      const list = Array.isArray(data?.gacha_item_list) ? data.gacha_item_list : [];
      if (!list.length) break;
      let hitOld = false;
      for (const it of list) {
        const parsed = parseChroniclePull(it, ch.tp);
        if (!parsed) continue;
        if (existingIds.has(parsed.id)) { hitOld = true; continue; }
        existingIds.add(parsed.id);
        fresh.push(parsed);
      }
      if (hitOld || list.length < 10) break;
      endId = String(list[list.length - 1].id || '0');
      if (endId === '0') break;
    }
  }
  return fresh;
}

const GAP = { manual: 30e3, cron: 20 * 3600e3 };

export async function syncZzz(env, { reason = 'manual' } = {}) {
  const c = zzzCfg(env);
  const now = Date.now(), kind = reason.split(':')[0];
  const last = await env.DB.prepare("SELECT at FROM kv WHERE k = 'zzz_sync'").first();
  if (last && now - last.at < (GAP[kind] ?? GAP.cron)) {
    return { ok: true, skipped: true, at: last.at };
  }
  const lock = await env.DB.prepare("INSERT INTO kv (k, v, at) VALUES ('zzz_lock', ?, ?) ON CONFLICT(k) DO UPDATE SET v = excluded.v, at = excluded.at WHERE kv.at < ?").bind(reason, now, now - 120e3).run();
  if (!lock.meta.changes) return { ok: true, busy: true };

  const release = async (ok) => {
    const ops = [env.DB.prepare("DELETE FROM kv WHERE k = 'zzz_lock'")];
    if (ok) ops.unshift(env.DB.prepare("INSERT INTO kv (k, v, at) VALUES ('zzz_sync', ?, ?) ON CONFLICT(k) DO UPDATE SET v = excluded.v, at = excluded.at").bind(reason, Date.now()));
    await env.DB.batch(ops);
  };

  try {
    const qs = `role_id=${encodeURIComponent(c.uid)}&server=${encodeURIComponent(c.server)}`;
    const uqs = `uid=${encodeURIComponent(c.uid)}&region=${encodeURIComponent(c.server)}`;
    const [cardRes, indexRes, noteRes, basicRes, shiyuRes, daRes, gachaDetailRes] = await Promise.all([
      hoyoReq(`${CARD_URL}?uid=${encodeURIComponent(c.ltuid)}`, c).catch(() => null),
      hoyoReq(`${RECORD_BASE}index?${qs}`, c),
      hoyoReq(`${RECORD_BASE}note?${qs}`, c).catch(() => null),
      hoyoReq(`${RECORD_BASE}avatar/basic?${qs}`, c),
      hoyoReq(`${RECORD_BASE}hadal_info_v2?${qs}&schedule_type=1`, c).catch(() => null),
      hoyoReq(`${RECORD_BASE}hadal_mem_detail_v2?${uqs}&schedule_type=1`, c).catch(() => null),
      hoyoReq(`${RECORD_BASE}cur_gacha_detail?${uqs}`, c).catch(() => null),
    ]);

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

    // Buscar detalhes (habilidades, núcleo, motor, discos) 1 agente por chamada (a HoYoLAB recusa múltiplos id_list[] juntos)
    // Prioriza os de nível mais alto e limita a 28 chamadas para caber com folga no limite de subrequests do Workers
    const sortedIds = basicList
      .slice()
      .sort((a, b) => (Number(b.level) || 0) - (Number(a.level) || 0))
      .map(a => Number(a.id))
      .filter(n => n > 0)
      .slice(0, 28);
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
    const curRow = await env.DB.prepare("SELECT data FROM docs WHERE mod = 'zzz'").first();
    let existingPullIds = new Set();
    try {
      const parsedCur = curRow ? JSON.parse(curRow.data) : null;
      const prevCfg = (parsedCur?.items || []).find(x => x.id === 'cfg');
      existingPullIds = new Set((prevCfg?.pulls || []).map(p => String(p.id)));
    } catch { /* ignora */ }
    const freshPulls = await fetchChronicleGacha(c, existingPullIds, {
      GACHA_TYPE_CHARACTER_UP: 2,
      GACHA_TYPE_WEAPON_UP: 1,
      GACHA_TYPE_PERMANENT: 1,
      GACHA_TYPE_BANGBOO: 1,
    });

    // Bateria e notas em tempo real
    const energy = noteRes?.energy || null;
    const noteSummary = noteRes ? {
      bat: Number(energy?.progress?.current ?? 0),
      batMax: Number(energy?.progress?.max ?? 240),
      restoreSec: Number(energy?.restore ?? 0),
      vit: Number(noteRes?.vitality?.current ?? 0),
      vitMax: Number(noteRes?.vitality?.max ?? 400),
      vhs: String(noteRes?.vhs_sale?.sale_state || ''),
      cardSign: String(noteRes?.card_sign || ''),
      at: Date.now(),
    } : null;

    // Gravar no doc 'zzz' preservando equipes manuais, inventário manual, lista de desejos, etc.
    const syncedAt = Date.now();
    let totalPulls = 0;
    await casDoc(env, 'zzz', cur => {
      const items = Array.isArray(cur?.items) ? cur.items.slice() : [];
      const byId = new Map(items.map(x => [x.id, x]));

      let cfg = byId.get('cfg');
      if (!cfg) {
        cfg = { id: 'cfg', interKnot: 50, uid: '', bat: 180, batAt: syncedAt, cafe: true, syncAt: 0, syncErr: '', gacha: { poly: 0, tapes: 0, pity: 0, guar: false, pityW: 0, guarW: false, alvo: '' }, wish: [], inv: {}, pulls: [] };
        items.push(cfg); byId.set('cfg', cfg);
      }
      if (interKnot) cfg.interKnot = interKnot;
      cfg.syncAt = syncedAt;
      cfg.syncErr = '';
      cfg.activeDays = Number(indexRes?.stats?.active_days || cfg.activeDays || 0);
      cfg.reputation = String(indexRes?.stats?.world_level_name || cfg.reputation || '');
      if (noteSummary) {
        cfg.bat = noteSummary.bat;
        cfg.batAt = syncedAt;
        cfg.syncNote = noteSummary;
      }
      if (gachaCur) {
        cfg.gacha = Object.assign({}, cfg.gacha || {}, gachaCur, { syncAt: syncedAt });
      }
      if (freshPulls.length) {
        const merged = [...freshPulls, ...(Array.isArray(cfg.pulls) ? cfg.pulls : [])];
        const seenP = new Set(), dedup = [];
        for (const p of merged) {
          if (!p || !p.id || seenP.has(p.id)) continue;
          seenP.add(p.id); dedup.push(p);
        }
        dedup.sort((a, b) => String(b.id).localeCompare(String(a.id)));
        cfg.pulls = dedup.slice(0, 2000);
      }
      totalPulls = (cfg.pulls || []).length;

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
        rec.lv = lv;
        rec.promo = promoForLv(lv - 1);
        rec.mind = mind;
        if (full) {
          const { sk, core } = parseSkills(full.skills);
          rec.sk = sk;
          rec.core = core;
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
  let existingIds = new Set();
  try {
    const cur = row ? JSON.parse(row.data) : null;
    const cfg = (cur?.items || []).find(x => x.id === 'cfg');
    existingIds = new Set((cfg?.pulls || []).map(p => String(p.id)));
  } catch { /* ignora */ }

  const fresh = [];
  for (const ch of GACHA_ENDPOINTS) {
    let endId = '0';
    for (let page = 0; page < 10; page++) {
      const qs = new URLSearchParams({
        ...baseParams,
        gacha_type: String(ch.gt),
        real_gacha_type: String(ch.tp),
        page: String(page + 1),
        end_id: endId,
      });
      const r = await fetch(`${apiBase}?${qs}`, { headers: { 'user-agent': 'Mozilla/5.0' } });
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
      if (hitOld || list.length < 20) break;
      endId = String(list[list.length - 1].id || '0');
      await new Promise(res => setTimeout(res, 220));
    }
  }

  let totalPulls = 0, pityEx = null;
  await casDoc(env, 'zzz', cur => {
    const items = Array.isArray(cur?.items) ? cur.items.slice() : [];
    let cfg = items.find(x => x.id === 'cfg');
    if (!cfg) { cfg = { id: 'cfg', interKnot: 50, bat: 180, batAt: Date.now(), cafe: true, gacha: {}, wish: [], inv: {}, pulls: [] }; items.push(cfg); }
    const merged = [...fresh, ...(Array.isArray(cfg.pulls) ? cfg.pulls : [])];
    const seen = new Set();
    const dedup = [];
    for (const p of merged) {
      if (!p || !p.id || seen.has(p.id)) continue;
      seen.add(p.id);
      dedup.push(p);
    }
    dedup.sort((a, b) => String(b.id).localeCompare(String(a.id)));
    cfg.pulls = dedup.slice(0, 2000);
    totalPulls = cfg.pulls.length;
    // Calcular pity atual no Canal Exclusivo (2001)
    const ex = cfg.pulls.filter(p => Number(p.tp) === 2001);
    if (ex.length) {
      const idxS = ex.findIndex(p => p.rk === 'S');
      pityEx = idxS < 0 ? Math.min(89, ex.length) : idxS;
      cfg.gacha = Object.assign({}, cfg.gacha, { pity: pityEx });
    }
    return { items, at: Date.now() };
  });

  return { ok: true, added: fresh.length, total: totalPulls, pity: pityEx };
}

/* ---------- Histórico completo de Sinais direto pelo Battle Chronicle (sem authkey) ---------- */
export async function syncZzzChronicleGacha(env) {
  const c = zzzCfg(env);
  const row = await env.DB.prepare("SELECT data FROM docs WHERE mod = 'zzz'").first();
  let existingIds = new Set();
  try {
    const cur = row ? JSON.parse(row.data) : null;
    const cfg = (cur?.items || []).find(x => x.id === 'cfg');
    existingIds = new Set((cfg?.pulls || []).map(p => String(p.id)));
  } catch { /* ignora */ }

  const uqs = `uid=${encodeURIComponent(c.uid)}&region=${encodeURIComponent(c.server)}`;
  const [gachaDetailRes, fresh] = await Promise.all([
    hoyoReq(`${RECORD_BASE}cur_gacha_detail?${uqs}`, c).catch(() => null),
    fetchChronicleGacha(c, existingIds, {
      GACHA_TYPE_CHARACTER_UP: 12,
      GACHA_TYPE_WEAPON_UP: 8,
      GACHA_TYPE_PERMANENT: 8,
      GACHA_TYPE_BANGBOO: 6,
      GACHA_TYPE_CHARACTER_RETURN: 4,
      GACHA_TYPE_WEAPON_RETURN: 4,
    }),
  ]);
  const gachaCur = parseCurGachaDetail(gachaDetailRes);
  const syncedAt = Date.now();
  let total = 0;

  await casDoc(env, 'zzz', cur => {
    const items = Array.isArray(cur?.items) ? cur.items.slice() : [];
    let cfg = items.find(x => x.id === 'cfg');
    if (!cfg) { cfg = { id: 'cfg', interKnot: 50, bat: 180, batAt: syncedAt, cafe: true, gacha: {}, wish: [], inv: {}, pulls: [] }; items.push(cfg); }
    if (gachaCur) cfg.gacha = Object.assign({}, cfg.gacha || {}, gachaCur, { syncAt: syncedAt });
    const merged = [...fresh, ...(Array.isArray(cfg.pulls) ? cfg.pulls : [])];
    const seen = new Set(), dedup = [];
    for (const p of merged) {
      if (!p || !p.id || seen.has(p.id)) continue;
      seen.add(p.id); dedup.push(p);
    }
    dedup.sort((a, b) => String(b.id).localeCompare(String(a.id)));
    cfg.pulls = dedup.slice(0, 2000);
    total = cfg.pulls.length;
    return { items, at: syncedAt };
  });

  return { ok: true, added: fresh.length, total, gachaCur: !!gachaCur, at: syncedAt };
}
