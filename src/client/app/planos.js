// Uso dos planos de IA: leitura das janelas (5 horas e semana), previsão e a tela PLANOS.DAT.
import { esc, pad } from './base.js';
import { px } from './k98-icones.js';
import { rami } from './k98-rami.js';

const MAX_STR = 200;
const JANELA_5H_MS = 5 * 3600 * 1000;
const DIAS_ABREV = ['dom.', 'seg.', 'ter.', 'qua.', 'qui.', 'sex.', 'sáb.'];

function isObj(v) {
  return !!v && typeof v === 'object' && !Array.isArray(v);
}

function cortar(v, max = MAX_STR) {
  if (typeof v !== 'string') return '';
  return v.trim().slice(0, max);
}

function parseTs(v) {
  if (typeof v === 'number' && Number.isFinite(v) && v > 0) return v;
  if (typeof v === 'string' && v.trim()) {
    const t = Date.parse(v);
    if (Number.isFinite(t) && t > 0) return t;
  }
  return null;
}

function clamp(n, min, max) {
  return Math.max(min, Math.min(max, n));
}

function fmtHora(ms) {
  const t = parseTs(ms);
  if (!t) return '';
  const d = new Date(t);
  return `${pad(d.getHours())}:${pad(d.getMinutes())}`;
}

function fmtRenovaCurto(iso, agoraMs) {
  const t = parseTs(iso);
  if (!t) return '';
  const dt = new Date(t);
  const hj = new Date(agoraMs);
  const hm = `${pad(dt.getHours())}:${pad(dt.getMinutes())}`;
  const d0 = new Date(hj.getFullYear(), hj.getMonth(), hj.getDate());
  const d1 = new Date(dt.getFullYear(), dt.getMonth(), dt.getDate());
  const dias = Math.round((d1 - d0) / 86400000);
  if (dias <= 0) return hm;
  if (dias < 7) return `${DIAS_ABREV[dt.getDay()]} ${hm}`;
  return `${pad(dt.getDate())}/${pad(dt.getMonth() + 1)} ${hm}`;
}

function fmtAtualizadoHa(tsVal, agoraMs) {
  const t = parseTs(tsVal);
  if (!t) return '';
  const min = Math.max(0, Math.floor((agoraMs - t) / 60000));
  if (min < 1) return 'Atualizado agora';
  if (min < 60) return `Atualizado há ${min} min`;
  const h = Math.floor(min / 60);
  const rm = min % 60;
  if (h < 24) return `Atualizado há ${h} h${rm ? ` ${rm} min` : ''}`;
  const d = Math.floor(h / 24);
  return `Atualizado há ${d} d`;
}

function getPlanos(uso) {
  return uso && Array.isArray(uso.planos) ? uso.planos.filter(isObj) : [];
}

function isJanelaSemanal(j) {
  const s = `${j.id || ''} ${j.nome || ''}`.toLowerCase();
  return /seman|week|7\s*d/.test(s);
}

function isJanela5h(j) {
  const s = `${j.id || ''} ${j.nome || ''}`.toLowerCase();
  return /5\s*h|5\s*hora|sess[aã]o|session/.test(s);
}

export function janela5h(janelas) {
  const js = Array.isArray(janelas) ? janelas.filter(isObj) : [];
  return js.find(isJanela5h) || null;
}

function labelJanelaCurto(j) {
  const s = `${j.id || ''} ${j.nome || ''}`.toLowerCase();
  if (/seman|week|7\s*d/.test(s)) return 'sem.';
  if (/5\s*h|5\s*hora|sess[aã]o|session/.test(s)) return '5h';
  if (/dia|day|24\s*h|di[aá]ri/.test(s)) return 'dia';
  if (/m[eê]s|month|30\s*d/.test(s)) return 'mês';
  if (/hora|hour|1\s*h/.test(s)) return '1h';
  const n = cortar(j.nome || j.id || '', 12);
  return n || 'uso';
}

function nomeCurtoPlano(nome) {
  const s = cortar(nome) || 'Plano';
  if (/antigravity/i.test(s) && !/^\s*gemini\b/i.test(s)) return 'Claude no Antigravity';
  if (/^\s*claude\b/i.test(s)) return 'Claude';
  if (/^\s*(chatgpt|gpt|openai|codex)\b/i.test(s)) return 'ChatGPT';
  if (/^\s*gemini\b/i.test(s)) return 'Gemini';
  return s.replace(/\s*\([^)]*\)\s*$/, '').trim() || s;
}

function subtituloPlano(nome) {
  const s = cortar(nome);
  if (!s) return '';
  const origem = (s.match(/\(([^)]+)\)\s*$/) || [])[1] || '';
  if (/antigravity/i.test(s) && !/^\s*gemini\b/i.test(s)) return 'Conta conectada';
  const semOrigem = s.replace(/\s*\([^)]*\)\s*$/, '').trim();
  const resto = semOrigem.replace(/^(claude|chatgpt|gpt|openai|codex|gemini)\b/i, '').trim();
  return [resto, origem].filter(Boolean).join(' · ');
}

// Leitura com mais de 30 min (o computador pode estar desligado): "há 2 h 10 min"; recente ou sem data: ''.
export function idadeDoUso(uso, agoraMs = Date.now()) {
  const t = parseTs(uso && uso.coletado);
  return t && agoraMs - t > 30 * 60000 ? fmtAtualizadoHa(t, agoraMs).replace(/^Atualizado\s+/, '') : '';
}

// Janela que já renovou depois da leitura não conta: o número dela não vale mais.
export function maiorUso5h(uso, agoraMs = Date.now()) {
  const planos = getPlanos(uso);
  let max = null;
  for (const p of planos) {
    if (p.erro) continue;
    const j5 = janela5h(p.janelas);
    if (!j5 || !Number.isFinite(Number(j5.usado))) continue;
    const renova = parseTs(j5.renova);
    if (renova && renova <= agoraMs) continue;
    const u = clamp(Number(j5.usado), 0, 100);
    if (max === null || u > max) max = u;
  }
  return max;
}

function pontosSerie(j) {
  if (!j || !Array.isArray(j.serie)) return [];
  const pts = [];
  for (const pt of j.serie) {
    if (!isObj(pt)) continue;
    const t = parseTs(pt.t);
    const u = Number(pt.usado);
    if (t && Number.isFinite(u)) pts.push({ t, usado: clamp(u, 0, 100) });
  }
  pts.sort((a, b) => a.t - b.t);
  return pts;
}

function projetarJanela5h(j, agoraMs) {
  const usado = clamp(Number(j && j.usado) || 0, 0, 100);
  const renovaMs = parseTs(j && j.renova);
  const todosPts = pontosSerie(j);
  const pts = renovaMs ? todosPts.filter(p => p.t >= renovaMs - JANELA_5H_MS) : todosPts;

  if (!renovaMs || renovaMs <= agoraMs) {
    return { usado, proj: usado, renovaMs, pts };
  }

  let proj = usado;
  if (pts.length >= 2) {
    const p0 = pts[0];
    const pN = pts[pts.length - 1];
    const dt = pN.t - p0.t;
    if (dt > 0) {
      const taxa = (pN.usado - p0.usado) / dt;
      proj = taxa > 0 ? pN.usado + taxa * Math.max(0, renovaMs - pN.t) : Math.max(usado, pN.usado);
    }
  } else {
    const inicioMs = renovaMs - JANELA_5H_MS;
    const decorrido = agoraMs - inicioMs;
    if (decorrido > 0 && usado > 0) {
      proj = usado * (JANELA_5H_MS / decorrido);
    }
  }

  return { usado, proj: Math.max(usado, proj), renovaMs, pts };
}

function previsao(uso) {
  const planos = getPlanos(uso).filter(p => !p.erro && Array.isArray(p.janelas) && p.janelas.length > 0);
  if (!planos.length) {
    return { titulo: 'Sem leitura de uso', texto: 'Atualize para ver os planos.' };
  }

  const agoraMs = Date.now();
  let pior = null;
  let temJ5 = false;

  for (const p of planos) {
    const j5 = janela5h(p.janelas);
    if (!j5) continue;
    temJ5 = true;
    const info = projetarJanela5h(j5, agoraMs);
    if (info.proj >= 100) {
      if (!pior || info.proj > pior.info.proj) {
        pior = { plano: p, info };
      }
    }
  }

  if (!temJ5) {
    return { titulo: 'Sem leitura de uso', texto: 'Atualize para ver os planos.' };
  }

  if (pior) {
    const nome = nomeCurtoPlano(pior.plano.nome || pior.plano.id);
    const hhmm = pior.info.renovaMs ? fmtHora(pior.info.renovaMs) : '';
    const titulo = hhmm
      ? `Atenção: o ${nome} pode acabar antes das ${hhmm}.`
      : `Atenção: o ${nome} pode acabar antes de renovar.`;
    const texto = pior.info.usado >= 100
      ? (hhmm ? `A janela de 5 horas já atingiu o limite e renova às ${hhmm}.` : 'A janela de 5 horas já atingiu o limite.')
      : `No ritmo atual (${Math.round(pior.info.usado)}% usados), a projeção passa de 100% antes da renovação.`;
    return { titulo, texto };
  }

  return {
    titulo: 'Folga até o fim do dia.',
    texto: 'No ritmo atual, nenhuma janela de 5 horas acaba antes de renovar.',
  };
}

// Dica da Rami: o plano de Claude ou GPT com mais folga na janela de 5 horas.
function sugestaoPlanosTexto(planos, agoraMs) {
  let melhor = null;
  for (const p of planos) {
    if (p.erro) continue;
    const nm = String(p.nome || p.id || '');
    const isClaudeOuGpt = (/^\s*claude\b/i.test(nm) || /(chatgpt|\bgpt\b|openai)/i.test(nm)) && !/antigravity/i.test(nm);
    if (!isClaudeOuGpt) continue;
    const j5 = janela5h(p.janelas);
    if (!j5 || !Number.isFinite(Number(j5.usado))) continue;
    const usado = clamp(Number(j5.usado), 0, 100);
    const renovaMs = parseTs(j5.renova);
    if (!renovaMs || renovaMs - agoraMs < 30 * 60000) continue;
    if (usado >= 50) continue;
    if (!melhor || usado < melhor.usado || (usado === melhor.usado && renovaMs > melhor.renovaMs)) {
      melhor = { nome: nomeCurtoPlano(nm), usado, renovaMs };
    }
  }
  if (!melhor) return '';
  const hhmm = fmtHora(melhor.renovaMs);
  if (!hhmm) return '';
  return `Bom momento para revisões longas: o ${melhor.nome} tem folga até ${hhmm}.`;
}

// Quando a janela renova: "renova 12:40", "renova sáb 21:38"; no mesmo dia, depois de amanhecer, "renova hoje 20:27".
function fmtRenovaPlano(j, agoraMs) {
  const ren = fmtRenovaCurto(j.renova, agoraMs);
  if (!ren) return (Number(j.usado) || 0) > 0 ? '' : 'sem uso';
  const t = parseTs(j.renova);
  const mesmoDia = /^\d\d:\d\d$/.test(ren);
  return `renova ${mesmoDia && !isJanela5h(j) && t - agoraMs > 0 ? 'hoje ' : ''}${ren}`;
}

// Uma janela de uso (5 horas ou semana): rótulo, barra, porcentagem e quando renova. A partir de 90% a barra fica âmbar.
function janelaPlanoHTML(j, agoraMs) {
  const pct = clamp(Number(j.usado) || 0, 0, 100);
  const curto = labelJanelaCurto(j);
  const longo = curto === '5h' ? '5 horas' : curto === 'sem.' ? 'semana' : curto;
  return `<div class="rowx hm-jan">
    <span class="dg mut hm-jan-rot"><span class="so-pc">${esc(longo)}</span><span class="so-cel">${esc(curto)}</span></span>
    <div class="pbar hm-jan-bar" role="img" aria-label="${esc(`${longo}: ${Math.round(pct)}%`)}"><div class="fill${pct >= 90 ? ' am' : ''}" style="width:${pct}%"></div></div>
    <span class="dg hm-jan-pct">${Math.round(pct)}%</span>
    <span class="mut hm-jan-ren">${esc(fmtRenovaPlano(j, agoraMs))}</span>
  </div>`;
}

// PLANOS.DAT · uso dos planos: resumo em cima, um bloco por plano, a dica da Rami e, embaixo, a conexão e o Atualizar.
export function telaPlanosHTML(ctx = {}) {
  const agoraMs = Date.now();
  const uso = ctx.uso || null;
  const status = ctx.status || null;
  const carregando = !!ctx.carregando;
  const planos = getPlanos(uso);

  const online = !!(status && status.online);
  const estadoTxt = !status ? 'Sem leitura' : online ? 'Online' : 'Offline';
  const prev = previsao(uso);

  let listaHTML = '';
  if (carregando && !planos.length) {
    listaHTML = '<p class="mut hm-planos-vazio">Carregando…</p>';
  } else if (!planos.length) {
    listaHTML = '<p class="mut hm-planos-vazio">Ainda sem leitura de uso.</p>';
  } else {
    listaHTML = `<div class="col hm-planos-lista" role="list" aria-label="Uso por plano">${planos.map(p => {
      const nomeCompleto = p.nome || p.id || 'Plano';
      const sub = subtituloPlano(nomeCompleto);
      const js = Array.isArray(p.janelas) ? p.janelas.filter(isObj) : [];
      const j5 = janela5h(js);
      const jSem = js.find(isJanelaSemanal) || js.find(j => j !== j5) || null;
      const todosZero = !p.erro && (!js.length || js.every(j => (Number(j.usado) || 0) <= 0));
      const ord = [j5, jSem].filter(Boolean);
      if (!ord.length) ord.push(...js.slice(0, 2));
      const noLimite = !p.erro && ord.some(j => (Number(j.usado) || 0) >= 90);

      let corpo = '';
      if (p.erro) {
        const errRaw = typeof p.erro === 'string'
          ? p.erro
          : isObj(p.erro)
            ? (typeof p.erro.message === 'string' ? p.erro.message : '')
            : typeof p.erro === 'boolean'
              ? ''
              : String(p.erro);
        // O texto cru do coletor é longo e em inglês: mostra uma linha curta e guarda o detalhe no title.
        const errDet = cortar(errRaw);
        const errTxt = /cool|disabled|rate.?limit|429|quota|exhaust/i.test(errDet)
          ? 'Conta em pausa agora'
          : 'Leitura indisponível';
        corpo = `<span class="hm-plano-erro"${errDet ? ` title="${esc(errDet)}"` : ''}>${esc(errTxt)}</span>`;
      } else if (todosZero) {
        corpo = '<span class="mut hm-plano-vazio">Sem uso</span>';
      } else {
        corpo = ord.map(j => janelaPlanoHTML(j, agoraMs)).join('');
      }

      return `<div class="col hm-plano" role="listitem">
        <div class="rowx hm-plano-cab">
          <h3 class="dg t1 hm-plano-nome">${esc(nomeCurtoPlano(nomeCompleto))}</h3>
          ${sub ? `<span class="mut t1 hm-plano-sub">${esc(sub)}</span>` : ''}
          <span class="grow"></span>
          ${noLimite ? '<span class="tag am">quase no limite</span>' : ''}
        </div>
        ${corpo}
      </div>`;
    }).join('')}</div>`;
  }

  const dica = planos.length ? sugestaoPlanosTexto(planos, agoraMs) : '';
  const tsAt = (uso && (uso.atualizado || uso.coletado)) || (status && (status.atualizado || status.coletado));
  const atualizado = fmtAtualizadoHa(tsAt, agoraMs);
  const haTxt = atualizado.replace(/^Atualizado\s+/, '');

  return `<section class="win hm-planos" aria-label="Uso dos planos">
    <div class="bar"><span class="t1">PLANOS.DAT · uso dos planos</span><button type="button" class="wb hm-wb-fechar" data-act="hmvoltar" aria-label="Fechar os planos e voltar para a conversa"></button></div>
    <div class="bd hm-planos-bd">
      <div class="col hm-planos-resumo" aria-label="Previsão dos planos">
        <h2 class="dg hm-planos-ttl">${esc(prev.titulo)}</h2>
        <p class="hm-planos-tx">${esc(prev.texto)}</p>
      </div>
      ${listaHTML}
      ${dica ? `<div class="rowx hm-dica" aria-label="Dica da Rami">${rami('neutra', 32, '', 'Rami')}<span class="vt hm-dica-tx">RAMI&gt; ${esc(dica)}</span></div>` : ''}
    </div>
    <div class="status hm-planos-pe">
      <span class="sq10${online ? ' live hm-sq-on' : ' hm-sq-off'}" aria-hidden="true"></span>
      <span class="grow t1">${esc(estadoTxt)}${haTxt ? `<span class="so-pc"> · ${esc(atualizado.charAt(0).toLowerCase() + atualizado.slice(1))}</span><span class="so-cel"> · ${esc(haTxt)}</span>` : ''}</span>
      <button type="button" class="btn" data-act="hmstatus" aria-label="Atualizar uso dos planos"${carregando ? ' disabled' : ''}>${px('sync', 16)}<span>${carregando ? 'Atualizando…' : 'Atualizar'}</span></button>
    </div>
  </section>`;
}
