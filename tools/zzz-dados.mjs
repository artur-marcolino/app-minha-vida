// Baixa os dados do Zenless Zone Zero da Hakushin (versão live) + nomes em português da Enka,
// baixa e redimensiona as imagens (.webp, ícones <= 128 px, retratos <= 512 px) para public/zzz/img/
// e gera public/zzz/dados.json.
// Uso: node tools/zzz-dados.mjs [--force-img]
import { existsSync, mkdirSync, writeFileSync, statSync } from 'node:fs';
import { spawnSync } from 'node:child_process';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

const ROOT = fileURLToPath(new URL('..', import.meta.url));
const OUT_DIR = join(ROOT, 'public', 'zzz');
const IMG_DIR = join(OUT_DIR, 'img');
const FORCE_IMG = process.argv.includes('--force-img');

const HAKUSHIN = 'https://static.nanoka.cc';
const ENKA = 'https://raw.githubusercontent.com/EnkaNetwork/API-docs/master/store/zzz';
const EXCLUDE_CHARS = new Set(['2011', '2021']); // Protagonistas (Wise / Belle)
const CORE_EXP_ITEMS = ['10', '501', '100941', '300001', '300002', '300003', '301001', '301002', '301003'];

const EL_PT = {
  200: 'Físico',
  201: 'Fogo',
  202: 'Gelo',
  203: 'Elétrico',
  204: 'Vento',
  205: 'Éter',
  300: 'Lumifluxo',
};
const ESP_PT = {
  1: 'Atacante',
  2: 'Atordoador',
  3: 'Anomalia',
  4: 'Suporte',
  5: 'Defesa',
  6: 'Ruptura',
  7: 'Armeiro',
};
const CAMP_PT = {
  1: 'Lebres Astutas',
  2: 'Serviços Domésticos Victoria',
  3: 'Indústrias Pesadas Belobog',
  4: 'Filhos de Calydon',
  5: 'Força de Defesa de Nova Eridu',
  6: 'Seção 6 de Operações Especiais',
  7: 'Segurança Pública de Nova Eridu',
  8: 'Estrelas de Lyra',
  9: 'Mockingbird',
  10: 'Pico Yunkui',
  11: 'Cabana Assombrada',
  12: 'Autoridade Krampus',
  13: 'Anjos da Ilusão',
  15: 'Phaethon',
};
const RANK_LETTER = { 2: 'B', 3: 'A', 4: 'S' };

const clean = s => String(s || '').replace(/<[^>]+>/g, '').replace(/\u00a0/g, ' ').replace(/\s+\n/g, '\n').trim();

async function fetchJson(url, retries = 3) {
  let lastErr;
  for (let i = 0; i < retries; i++) {
    try {
      const r = await fetch(url, { headers: { 'user-agent': 'minha-vida-app/zzz-sync' } });
      if (!r.ok) throw new Error(`HTTP ${r.status} em ${url}`);
      return await r.json();
    } catch (e) {
      lastErr = e;
      if (i < retries - 1) await new Promise(res => setTimeout(res, 400 * (i + 1)));
    }
  }
  throw lastErr;
}

async function mapPool(items, limit, fn) {
  const out = new Array(items.length);
  let next = 0;
  async function worker() {
    while (next < items.length) {
      const idx = next++;
      out[idx] = await fn(items[idx], idx);
    }
  }
  await Promise.all(Array.from({ length: Math.min(limit, items.length) }, worker));
  return out;
}

function assetBase(p) {
  if (!p) return '';
  const name = String(p).split('/').pop();
  return name.replace(/\.(png|webp|jpg|jpeg)$/i, '');
}

// Parseia a condição da Habilidade Adicional a partir do texto da Hakushin
function parseAdditional(rawText, elEnMap, espEnMap) {
  const txt = clean(rawText);
  if (!txt) return null;
  const condLine = txt.split(':')[0] || txt;
  const low = condLine.toLowerCase();
  const sameEl = /same attribute|same element/.test(low);
  const sameFac = /same faction/.test(low);
  const esps = [];
  for (const [id, name] of Object.entries(espEnMap)) {
    if (new RegExp(`\\b${reEsc(name.toLowerCase())}\\b`).test(low)) esps.push(Number(id));
  }
  const els = [];
  for (const [id, name] of Object.entries(elEnMap)) {
    if (new RegExp(`\\b${reEsc(name.toLowerCase())}\\b`).test(low)) els.push(Number(id));
  }
  // Sinônimos de atributos especiais
  if (/\bfrost\b/.test(low) && !els.includes(202)) els.push(202);
  if (/\bauric ink\b/.test(low) && !els.includes(205)) els.push(205);
  if (/\bgenesis flare\b/.test(low) && !els.includes(201)) els.push(201);
  return {
    texto: condLine,
    sameEl,
    sameFac,
    esps,
    els,
  };
}

function parseWeaponMats(str) {
  if (!str || typeof str !== 'string') return [];
  return str.split('|').map(stage => {
    const obj = {};
    for (const pair of stage.split(',')) {
      const [id, qty] = pair.split(':');
      if (id && qty) obj[id.trim()] = Number(qty);
    }
    return obj;
  });
}

function numKeysObj(obj) {
  const out = {};
  if (!obj || typeof obj !== 'object') return out;
  for (const [k, v] of Object.entries(obj)) {
    const n = Number(v);
    if (n > 0) out[String(k)] = n;
  }
  return out;
}

const reEsc = s => String(s).replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
async function downloadImg(urls, destRel, maxSize, stats, toResize) {
  const full = join(IMG_DIR, destRel);
  if (!FORCE_IMG && existsSync(full) && statSync(full).size > 0) {
    stats.puladas++;
    return destRel;
  }
  mkdirSync(dirname(full), { recursive: true });
  for (const u of urls) {
    if (!u) continue;
    try {
      const r = await fetch(u, { headers: { 'user-agent': 'minha-vida-app/zzz-sync' } });
      if (!r.ok) continue;
      const buf = Buffer.from(await r.arrayBuffer());
      if (buf.length < 100) continue;
      writeFileSync(full, buf);
      toResize.push({ path: full, max: maxSize });
      stats.baixadas++;
      return destRel;
    } catch { /* tenta a próxima URL */ }
  }
  stats.faltando.push({ dest: destRel, urls });
  return '';
}

function resizeBatchWithPillow(items) {
  if (!items.length) return { ok: true, count: 0 };
  const pyCode = `
import sys, json
from concurrent.futures import ThreadPoolExecutor
from PIL import Image
items = json.loads(sys.stdin.read())
errs = []
def proc(it):
    p, mx = it["path"], int(it["max"])
    try:
        with Image.open(p) as im:
            w, h = im.size
            if max(w, h) <= mx and im.format == "WEBP":
                return 0
            im = im.convert("RGBA")
            if max(w, h) > mx:
                im.thumbnail((mx, mx), Image.Resampling.LANCZOS)
            im.save(p, "WEBP", quality=82, method=4)
            return 1
    except Exception as e:
        errs.append([p, str(e)])
        return 0
with ThreadPoolExecutor(max_workers=8) as ex:
    done = sum(ex.map(proc, items))
print(json.dumps({"done": done, "errs": errs}))
`;
  const r = spawnSync('python', ['-c', pyCode], {
    input: JSON.stringify(items),
    encoding: 'utf8',
    maxBuffer: 10 * 1024 * 1024,
  });
  if (r.status !== 0) {
    console.warn('Aviso: redimensionamento com Pillow falhou (mantendo originais):', (r.stderr || r.stdout || '').slice(0, 300));
    return { ok: false, count: 0 };
  }
  try {
    const res = JSON.parse(r.stdout.trim());
    if (res.errs?.length) console.warn('Alguns arquivos falharam no redimensionamento:', res.errs.slice(0, 5));
    return { ok: true, count: res.done || 0 };
  } catch {
    return { ok: false, count: 0 };
  }
}

async function main() {
  console.log('1. Lendo manifesto da Hakushin...');
  const manifest = await fetchJson(`${HAKUSHIN}/manifest.json`);
  const versao = manifest?.zzz?.live;
  if (!versao) throw new Error('Não encontrei zzz.live no manifest.json da Hakushin.');
  console.log(`   Versão live do ZZZ: ${versao}`);

  const base = `${HAKUSHIN}/zzz/${versao}`;
  console.log('2. Baixando listas da Hakushin e traduções da Enka...');
  const [
    charsList, weaponsList, bangboosList, equipsList, itemsList,
    enkaAvatars, enkaWeapons, enkaEquips, enkaLocs,
  ] = await Promise.all([
    fetchJson(`${base}/character.json`),
    fetchJson(`${base}/weapon.json`),
    fetchJson(`${base}/bangboo.json`),
    fetchJson(`${base}/equipment.json`),
    fetchJson(`${base}/en/item.json`),
    fetchJson(`${ENKA}/avatars.json`).catch(() => ({})),
    fetchJson(`${ENKA}/weapons.json`).catch(() => ({})),
    fetchJson(`${ENKA}/equipments.json`).catch(() => ({})),
    fetchJson(`${ENKA}/locs.json`).catch(() => ({})),
  ]);

  const pt = enkaLocs?.pt || {};
  const charIds = Object.keys(charsList).filter(id => !EXCLUDE_CHARS.has(id));
  const weaponIds = Object.keys(weaponsList);
  console.log(`   Encontrados: ${charIds.length} agentes, ${weaponIds.length} motores, ${Object.keys(bangboosList).length} bangboos, ${Object.keys(equipsList).length} conjuntos de discos.`);

  console.log('3. Baixando detalhes de agentes e motores da Hakushin...');
  const charDetails = await mapPool(charIds, 10, id => fetchJson(`${base}/en/character/${id}.json`));
  const weaponDetails = await mapPool(weaponIds, 10, id => fetchJson(`${base}/en/weapon/${id}.json`));

  // Mapas de elementos, especialidades e facções descobertos nos detalhes
  const elEnMap = {}, espEnMap = {}, campEnMap = {};
  for (const d of charDetails) {
    Object.assign(elEnMap, d.element_type || {});
    Object.assign(espEnMap, d.weapon_type || {});
    Object.assign(campEnMap, d.camp || {});
  }

  const elementos = {};
  for (const [id, en] of Object.entries(elEnMap)) {
    elementos[id] = { nome: EL_PT[id] || en, en };
  }
  const especialidades = {};
  for (const [id, en] of Object.entries(espEnMap)) {
    especialidades[id] = { nome: ESP_PT[id] || en, en };
  }
  const faccoes = {};
  for (const [id, en] of Object.entries(campEnMap)) {
    faccoes[id] = { nome: CAMP_PT[id] || en, en };
  }

  // Coletor de itens usados na evolução
  const usedItems = new Set(CORE_EXP_ITEMS);
  const markMats = m => { if (m) for (const k of Object.keys(m)) usedItems.add(String(k)); };

  // Tabela compartilhada de EXP por nível de agente (verificando se todos compartilham)
  const expAgente = charDetails[0]?.level_exp || [];

  // Processar agentes
  const agentes = charDetails.map(d => {
    const id = Number(d.id);
    const idStr = String(id);
    const enkaA = enkaAvatars[idStr];
    const nomePt = (enkaA?.Name && pt[enkaA.Name]) || d.name || charsList[idStr]?.en || idStr;
    const elId = Number(Object.keys(d.element_type || {})[0] || charsList[idStr]?.element || 0);
    const espId = Number(Object.keys(d.weapon_type || {})[0] || charsList[idStr]?.type || 0);
    const facId = Number(Object.keys(d.camp || {})[0] || charsList[idStr]?.camp || 0);
    const spEl = d.special_element_type && d.special_element_type.name ? clean(d.special_element_type.name) : null;

    // Promoção (níveis 1..5 -> promoções 10->20, 20->30, 30->40, 40->50, 50->60)
    const promocao = [];
    for (let p = 1; p <= 5; p++) {
      const m = numKeysObj(d.level?.[String(p)]?.materials);
      markMats(m);
      promocao.push(m);
    }

    // Habilidades (1->2 .. 11->12; basic representa as 5 habilidades iguais)
    const skMat = d.skill?.basic?.material || {};
    const skillCustos = [];
    for (let lv = 1; lv <= 11; lv++) {
      const m = numKeysObj(skMat[String(lv)]);
      markMats(m);
      skillCustos.push(m);
    }

    // Core Skill (A=1 .. F=6)
    const core = [];
    for (let c = 1; c <= 6; c++) {
      const m = numKeysObj(d.passive?.materials?.[String(c)]);
      markMats(m);
      core.push(m);
    }

    // Habilidade adicional (condição para dicas de time)
    const pLv1 = d.passive?.level ? Object.values(d.passive.level)[0] : null;
    const addRaw = pLv1?.desc?.[1] || '';
    const adicional = parseAdditional(addRaw, elEnMap, espEnMap);

    const iconKey = d.icon || charsList[idStr]?.icon || '';
    return {
      id,
      nome: nomePt,
      en: d.name || charsList[idStr]?.en || nomePt,
      rank: RANK_LETTER[d.rarity] || 'A',
      el: elId,
      elEsp: spEl,
      esp: espId,
      fac: facId,
      motorSig: enkaA?.WeaponId || null,
      adicional,
      promocao,
      skillCustos,
      core,
      _iconKey: iconKey,
      _enkaIcon: enkaA?.CircleIcon || enkaA?.Image || '',
    };
  }).sort((a, b) => (a.rank === b.rank ? a.nome.localeCompare(b.nome, 'pt-BR') : a.rank === 'S' ? -1 : 1));

  // Tabela de EXP por nível de motor por raridade (B=2, A=3, S=4)
  const expMotor = {};
  const motores = weaponDetails.map(w => {
    const id = Number(w.id);
    const idStr = String(id);
    const enkaW = enkaWeapons[idStr];
    const nomePt = (enkaW?.ItemName && pt[enkaW.ItemName]) || w.name || weaponsList[idStr]?.en || idStr;
    const rank = RANK_LETTER[w.rarity] || 'A';
    const espId = Number(Object.keys(w.weapon_type || {})[0] || weaponsList[idStr]?.type || 0);

    if (!expMotor[rank] && w.level) {
      const arr = [];
      for (let lv = 0; lv < 60; lv++) {
        arr.push(Number(w.level[String(lv)]?.exp) || 0);
      }
      expMotor[rank] = arr;
    }

    const promocao = parseWeaponMats(w.materials);
    promocao.forEach(markMats);

    const atkMax = weaponsList[idStr]?.atk || w.base_property?.value || 0;
    const subStat = weaponsList[idStr]?.sub || w.rand_property?.name || '';
    const passiva = w.talents?.['1'] ? { nome: w.talents['1'].name || '', desc: clean(w.talents['1'].desc || '') } : null;

    return {
      id,
      nome: nomePt,
      en: w.name || weaponsList[idStr]?.en || nomePt,
      rank,
      esp: espId,
      atk: atkMax,
      sub: subStat,
      passiva,
      promocao,
      _icon: assetBase(w.icon || weaponsList[idStr]?.icon),
      _enkaIcon: enkaW?.ImagePath || '',
    };
  }).sort((a, b) => {
    const ord = { S: 0, A: 1, B: 2 };
    return ord[a.rank] !== ord[b.rank] ? ord[a.rank] - ord[b.rank] : a.nome.localeCompare(b.nome, 'pt-BR');
  });

  // Bangboos
  const bangboos = Object.entries(bangboosList)
    .filter(([, b]) => b.en && b.icon)
    .map(([id, b]) => ({
      id: Number(id),
      nome: b.en,
      rank: RANK_LETTER[b.rank] || 'A',
      desc: clean(b.desc),
      _icon: assetBase(b.icon),
    }))
    .sort((a, b) => (a.rank === b.rank ? a.nome.localeCompare(b.nome, 'pt-BR') : a.rank === 'S' ? -1 : 1));

  // Conjuntos de discos (Drive Discs)
  const enkaSuits = enkaEquips?.Suits || {};
  const discos = Object.entries(equipsList)
    .map(([id, d]) => {
      const suitKey = enkaSuits[id]?.Name || `EquipmentSuit_${id}_name`;
      const nomePt = pt[suitKey] || d.en?.name || id;
      return {
        id: Number(id),
        nome: nomePt,
        en: d.en?.name || nomePt,
        p2: clean(d.en?.desc2),
        p4: clean(d.en?.desc4),
        _icon: assetBase(d.icon),
      };
    })
    .sort((a, b) => a.nome.localeCompare(b.nome, 'pt-BR'));

  // Materiais usados na evolução
  const materiais = {};
  for (const id of [...usedItems].sort((a, b) => Number(a) - Number(b))) {
    const it = itemsList[id];
    if (!it) continue;
    materiais[id] = {
      id: Number(id),
      nome: it.name || `Item ${id}`,
      rank: it.rank || 1,
      cls: it.class || 0,
      boss: !!it.boss,
      _icon: assetBase(it.icon),
    };
  }

  console.log(`4. Baixando imagens faltantes para public/zzz/img/ (${agentes.length} agentes, ${motores.length} motores, ${bangboos.length} bangboos, ${discos.length} discos, ${Object.keys(materiais).length} materiais)...`);
  const imgStats = { baixadas: 0, puladas: 0, faltando: [] };
  const downloaded = [];
  const tasks = [];

  for (const ag of agentes) {
    const ic = ag._iconKey;
    const sel = ic ? ic.replace('Role', 'RoleSelect') : '';
    const cir = ic ? ic.replace('Role', 'RoleCircle') : '';
    const enkaUrl = ag._enkaIcon ? `https://enka.network${ag._enkaIcon}` : '';
    tasks.push(async () => {
      ag.icone = await downloadImg(
        [sel && `${HAKUSHIN}/assets/zzz/${sel}.webp`, cir && `${HAKUSHIN}/assets/zzz/${cir}.webp`, enkaUrl],
        `ag/${ag.id}.webp`, 128, imgStats, downloaded,
      );
      ag.retrato = await downloadImg(
        [ic && `${HAKUSHIN}/assets/zzz/${ic}.webp`, ic && `${HAKUSHIN}/assets/zzz/${ic.replace('Role', 'RoleCrop')}.webp`, enkaUrl],
        `ag/${ag.id}_p.webp`, 512, imgStats, downloaded,
      );
      delete ag._iconKey; delete ag._enkaIcon;
    });
  }

  for (const wp of motores) {
    const enkaUrl = wp._enkaIcon ? `https://enka.network${wp._enkaIcon}` : '';
    tasks.push(async () => {
      wp.icone = await downloadImg(
        [wp._icon && `${HAKUSHIN}/assets/zzz/${wp._icon}.webp`, enkaUrl],
        `wp/${wp.id}.webp`, 128, imgStats, downloaded,
      );
      delete wp._icon; delete wp._enkaIcon;
    });
  }

  for (const bb of bangboos) {
    tasks.push(async () => {
      bb.icone = await downloadImg(
        [bb._icon && `${HAKUSHIN}/assets/zzz/${bb._icon}.webp`],
        `bb/${bb.id}.webp`, 128, imgStats, downloaded,
      );
      delete bb._icon;
    });
  }

  for (const ds of discos) {
    tasks.push(async () => {
      ds.icone = await downloadImg(
        [ds._icon && `${HAKUSHIN}/assets/zzz/${ds._icon}.webp`],
        `ds/${ds.id}.webp`, 128, imgStats, downloaded,
      );
      delete ds._icon;
    });
  }

  for (const mat of Object.values(materiais)) {
    tasks.push(async () => {
      mat.icone = await downloadImg(
        [mat._icon && `${HAKUSHIN}/assets/zzz/${mat._icon}.webp`],
        `it/${mat.id}.webp`, 128, imgStats, downloaded,
      );
      delete mat._icon;
    });
  }

  await mapPool(tasks, 16, fn => fn());

  if (downloaded.length) {
    console.log(`5. Redimensionando ${downloaded.length} imagens recém-baixadas para WebP compacto...`);
    const rr = resizeBatchWithPillow(downloaded);
    console.log(`   Redimensionadas: ${rr.count}/${downloaded.length}`);
  }

  mkdirSync(OUT_DIR, { recursive: true });
  const dados = {
    versao,
    geradoEm: new Date().toISOString(),
    elementos,
    especialidades,
    faccoes,
    expAgente,
    expMotor,
    agentes,
    motores,
    bangboos,
    discos,
    materiais,
  };
  const outPath = join(OUT_DIR, 'dados.json');
  const jsonStr = JSON.stringify(dados);
  writeFileSync(outPath, jsonStr, 'utf8');

  console.log('\nResumo:');
  console.log(`  Arquivo: public/zzz/dados.json (${(jsonStr.length / 1024).toFixed(1)} KB)`);
  console.log(`  Versão: ${versao} | Agentes: ${agentes.length} | Motores: ${motores.length} | Bangboos: ${bangboos.length} | Discos: ${discos.length} | Materiais: ${Object.keys(materiais).length}`);
  console.log(`  Imagens: ${imgStats.baixadas} baixadas, ${imgStats.puladas} já existiam, ${imgStats.faltando.length} faltando`);
  if (imgStats.faltando.length) {
    console.log('  Imagens faltando:', imgStats.faltando.map(x => x.dest).join(', '));
  }
}

main().catch(e => { console.error(e); process.exit(1); });
