// Estela · módulo da Constelação (mapa estelar, detalhe de trabalho, linha do dia e uso dos planos).
import { addDays, esc, pad, today, ymd } from './base.js';
import { ic } from './identidade.js';

export const CTL_TELAS = ['constelacao', 'trabalho', 'linha', 'planos'];

const MAX_STR = 200;
const JANELA_5H_MS = 5 * 3600 * 1000;
const DIAS_ABREV = ['dom.', 'seg.', 'ter.', 'qua.', 'qui.', 'sex.', 'sáb.'];
const ESTADOS_AG = new Set(['trabalhando', 'precisa', 'livre']);
const ESTADOS_TRAB = new Set(['andamento', 'precisa', 'fila', 'concluido']);
const ESTADOS_ETAPA = new Set(['feito', 'agora', 'futuro']);
const ORDEM_AGORA = { precisa: 0, andamento: 1, fila: 2 };
const ORDEM_RAIA = { estela: 0, opus: 1, claude: 1, astra: 2, gpt: 2, gemini: 3 };

// Equipe padrão exibida quando não há dados de orquestração
const EQUIPE_PADRAO = [
  { id: 'gemini', nome: 'Gemini 4 Neon', papel: 'Constrói', estado: 'livre', rotulo: 'Constrói', plano: 'gemini' },
  { id: 'opus', nome: 'Opus 5.5', papel: 'Planeja e revisa', estado: 'livre', rotulo: 'Planeja e revisa', plano: 'claude' },
  { id: 'astra', nome: 'Astra', papel: 'Decide', estado: 'livre', rotulo: 'Decide', plano: 'gpt' },
];

// Posições fixas das estrelas orbitando o retrato central (viewBox 390×344, centro 195×156)
const POS_ESTRELAS = [
  { x: 296, y: 82 },
  { x: 88, y: 110 },
  { x: 248, y: 246 },
  { x: 102, y: 242 },
  { x: 195, y: 44 },
];

// Traço compacto da tríade da Estela (100×100) para a sugestão de planos
const ESTELA_TRIADE = 'M 19 43 Q 22 53 27 56 L 37 61 L 27 66 Q 22 69 19 79 Q 16 69 11 66 L 1 61 L 11 56 Q 16 53 19 43 Z M 50 11 Q 52 23 55 29 L 59 33 Q 65 36 77 38 Q 65 40 59 43 L 55 47 Q 52 53 50 65 Q 48 53 45 47 L 41 43 Q 35 40 23 38 Q 35 36 41 33 L 45 29 Q 48 23 50 11 Z M 81 43 Q 84 53 89 56 L 99 61 L 89 66 Q 84 69 81 79 Q 78 69 73 66 L 63 61 L 73 56 Q 78 53 81 43 Z';

/* ==========================================================================
   UTILITÁRIOS DE VALIDAÇÃO, DATA E FORMATAÇÃO
   ========================================================================== */
function isObj(v) {
  return !!v && typeof v === 'object' && !Array.isArray(v);
}

function cortar(v, max = MAX_STR) {
  if (typeof v !== 'string') return '';
  return v.trim().slice(0, max);
}

function safeId(v) {
  if (typeof v === 'number' && Number.isFinite(v)) return String(v).slice(0, MAX_STR);
  if (typeof v === 'string') return v.trim().slice(0, MAX_STR);
  return '';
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

function fmtDur(ms) {
  const totalMin = Math.max(0, Math.round(ms / 60000));
  if (totalMin < 1) return '< 1 min';
  if (totalMin < 60) return `${totalMin} min`;
  const h = Math.floor(totalMin / 60);
  const m = totalMin % 60;
  return m > 0 ? `${h}h ${pad(m)}min` : `${h}h`;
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

function diaDoTimestamp(ms) {
  const t = parseTs(ms);
  if (!t) return '';
  const d = ymd(new Date(t));
  const hj = today();
  if (d === hj) return 'hoje';
  if (d === addDays(hj, -1)) return 'ontem';
  return '';
}

/* ==========================================================================
   NORMALIZAÇÃO E CARREGAMENTO
   ========================================================================== */
export function ctlNormalizar(json) {
  if (!isObj(json)) return null;
  if (json.error && !Array.isArray(json.agentes) && !Array.isArray(json.trabalhos) && !Array.isArray(json.linha)) {
    return null;
  }

  const atualizado = parseTs(json.atualizado) || 0;

  const agentes = [];
  if (Array.isArray(json.agentes)) {
    for (const a of json.agentes) {
      if (!isObj(a)) continue;
      const id = safeId(a.id);
      const nome = cortar(a.nome);
      if (!id || !nome) continue;
      const estado = ESTADOS_AG.has(a.estado) ? a.estado : 'livre';
      const item = { id, nome, estado };
      const papel = cortar(a.papel);
      if (papel) item.papel = papel;
      const rotulo = cortar(a.rotulo);
      if (rotulo) item.rotulo = rotulo;
      const plano = cortar(a.plano);
      if (plano) item.plano = plano;
      agentes.push(item);
    }
  }

  const trabalhos = [];
  if (Array.isArray(json.trabalhos)) {
    for (const t of json.trabalhos) {
      if (!isObj(t)) continue;
      const id = safeId(t.id);
      const titulo = cortar(t.titulo);
      if (!id || !titulo) continue;
      if (!ESTADOS_TRAB.has(t.estado)) continue;
      const item = {
        id,
        titulo,
        agente: cortar(t.agente),
        estado: t.estado,
      };
      const detalhe = cortar(t.detalhe);
      if (detalhe) item.detalhe = detalhe;
      if (t.progresso != null && t.progresso !== '' && typeof t.progresso !== 'boolean' && Number.isFinite(Number(t.progresso))) {
        item.progresso = clamp(Number(t.progresso), 0, 1);
      }
      const inicio = parseTs(t.inicio);
      if (inicio) item.inicio = inicio;
      const fim = parseTs(t.fim);
      if (fim) item.fim = fim;
      const quando = cortar(t.quando);
      if (quando) item.quando = quando;
      const conversaId = safeId(t.conversa_id);
      if (conversaId) item.conversa_id = conversaId;
      const runId = safeId(t.run_id);
      if (runId) item.run_id = runId;
      if (t.arquivos != null && t.arquivos !== '' && typeof t.arquivos !== 'boolean' && Number.isFinite(Number(t.arquivos)) && Number(t.arquivos) >= 0) {
        item.arquivos = Math.floor(Number(t.arquivos));
      }
      const cota = cortar(t.cota);
      if (cota) item.cota = cota;
      if (Array.isArray(t.etapas)) {
        const etapas = [];
        for (const e of t.etapas) {
          if (!isObj(e)) continue;
          const nome = cortar(e.nome);
          if (!nome || !ESTADOS_ETAPA.has(e.estado)) continue;
          const et = {
            nome,
            agente: cortar(e.agente),
            estado: e.estado,
          };
          const ei = parseTs(e.inicio);
          if (ei) et.inicio = ei;
          const ef = parseTs(e.fim);
          if (ef) et.fim = ef;
          if (Array.isArray(e.sub)) {
            const sub = [];
            for (const s of e.sub) {
              if (!isObj(s)) continue;
              const texto = cortar(s.texto);
              if (!texto) continue;
              sub.push({
                texto,
                estado: ESTADOS_ETAPA.has(s.estado) ? s.estado : 'futuro',
              });
            }
            if (sub.length) et.sub = sub;
          }
          etapas.push(et);
        }
        if (etapas.length) item.etapas = etapas;
      }
      trabalhos.push(item);
    }
  }

  const linha = [];
  if (Array.isArray(json.linha)) {
    for (const b of json.linha) {
      if (!isObj(b)) continue;
      const agente = cortar(b.agente);
      const inicio = parseTs(b.inicio);
      const fim = parseTs(b.fim);
      if (!agente || !inicio || !fim || fim < inicio) continue;
      const item = { agente, inicio, fim };
      const rotulo = cortar(b.rotulo);
      if (rotulo) item.rotulo = rotulo;
      if (b.dia === 'hoje' || b.dia === 'ontem') item.dia = b.dia;
      linha.push(item);
    }
  }

  return { atualizado, agentes, trabalhos, linha };
}

export async function ctlCarregar(req) {
  if (typeof req !== 'function') return null;
  try {
    const res = await req('GET', '/api/hermes/orquestra');
    return ctlNormalizar(res);
  } catch {
    return null;
  }
}

/* ==========================================================================
   PLANOS, JANELAS, MAPEAMENTO AGENTE -> PLANO E PROJEÇÃO
   ========================================================================== */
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

function pesoDuracaoJanela(j) {
  const s = `${j.id || ''} ${j.nome || ''}`.toLowerCase();
  if (/m[eê]s|month|30\s*d/.test(s)) return 720;
  if (/seman|week|7\s*d/.test(s)) return 168;
  if (/dia|day|24\s*h|di[aá]ri/.test(s)) return 24;
  if (/5\s*h|5\s*hora|sess[aã]o|session/.test(s)) return 5;
  if (/hora|hour|1\s*h/.test(s)) return 1;
  return 0;
}

function janelaSemanalOuMaior(janelas) {
  const js = Array.isArray(janelas) ? janelas.filter(isObj) : [];
  if (!js.length) return null;
  const sem = js.find(isJanelaSemanal);
  if (sem) return sem;
  return js.slice().sort((a, b) => {
    const dp = pesoDuracaoJanela(b) - pesoDuracaoJanela(a);
    if (dp !== 0) return dp;
    return (Number(b.usado) || 0) - (Number(a.usado) || 0);
  })[0];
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

function planoDoAgente(agente, uso) {
  const planos = getPlanos(uso);
  if (!planos.length || !agente) return null;
  const pTag = String(agente.plano || '').toLowerCase().trim();
  const ref = `${agente.id || ''} ${agente.nome || ''}`.toLowerCase();

  if (pTag === 'claude-ag') {
    return planos.find(p => /antigravity/i.test(p.nome || '') && !/^\s*gemini\b/i.test(p.nome || '')) || null;
  }
  if (pTag === 'claude' || /\b(opus|claude|sonnet|haiku)\b/.test(ref)) {
    return planos.find(p => /^\s*claude\b/i.test(p.nome || '') && !/antigravity/i.test(p.nome || '')) || null;
  }
  if (pTag === 'gpt' || /\b(astra|gpt|chatgpt|openai|codex|sol|terra|luna)\b/.test(ref)) {
    return (
      planos.find(p => /(chatgpt|\bgpt\b|openai)/i.test(p.nome || '') && !/antigravity/i.test(p.nome || '')) ||
      planos.find(p => /(chatgpt|\bgpt\b|openai)/i.test(p.nome || '')) ||
      null
    );
  }
  if (pTag === 'gemini' || /\b(gemini|neon|carbon|hydrogen)\b/.test(ref)) {
    return planos.find(p => /^\s*gemini\b/i.test(p.nome || '')) || planos.find(p => /gemini/i.test(p.nome || '')) || null;
  }
  return null;
}

function usoAnelAgente(agente, uso) {
  const plano = planoDoAgente(agente, uso);
  if (!plano || plano.erro) return null;
  const j = janelaSemanalOuMaior(plano.janelas);
  if (!j || !Number.isFinite(Number(j.usado))) return null;
  return clamp(Number(j.usado), 0, 100);
}

export function maiorUso5h(uso) {
  const planos = getPlanos(uso);
  let max = null;
  for (const p of planos) {
    if (p.erro) continue;
    const j5 = janela5h(p.janelas);
    if (!j5 || !Number.isFinite(Number(j5.usado))) continue;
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

export function ctlPrevisao(uso) {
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

function nivelUso(pct) {
  if (pct > 95) return 'crit';
  if (pct > 80) return 'warn';
  return 'ok';
}

/* ==========================================================================
   HELPERS DE AGENTES E SVG
   ========================================================================== */
function tipoAgente(ref) {
  const s = String(ref || '').toLowerCase();
  if (/estela/.test(s)) return 'estela';
  if (/opus|claude|sonnet|haiku/.test(s)) return 'opus';
  if (/astra|gpt|chatgpt|openai|codex|sol|terra|luna/.test(s)) return 'astra';
  if (/gemini|neon|carbon|hydrogen/.test(s)) return 'gemini';
  return 'outro';
}

function nomeCurtoAgente(ref, orq) {
  const s = cortar(ref);
  if (!s) return '';
  if (orq && Array.isArray(orq.agentes)) {
    const low = s.toLowerCase();
    const ag = orq.agentes.find(a => a.id.toLowerCase() === low || a.nome.toLowerCase() === low);
    if (ag) return ag.nome;
  }
  const low = s.toLowerCase();
  if (low === 'estela') return 'Estela';
  if (low === 'opus') return 'Opus 5.5';
  if (low === 'astra') return 'Astra';
  if (low === 'gemini') return 'Gemini 4 Neon';
  return s;
}

function estrelaPath(cx, cy, r) {
  const a = r * 0.14;
  const b = r * 0.34;
  const f = n => n.toFixed(1);
  return `M ${f(cx)} ${f(cy - r)} Q ${f(cx + a)} ${f(cy - b)} ${f(cx + b)} ${f(cy - a)} L ${f(cx + r)} ${f(cy)} L ${f(cx + b)} ${f(cy + a)} Q ${f(cx + a)} ${f(cy + b)} ${f(cx)} ${f(cy + r)} Q ${f(cx - a)} ${f(cy + b)} ${f(cx - b)} ${f(cy + a)} L ${f(cx - r)} ${f(cy)} L ${f(cx - b)} ${f(cy - a)} Q ${f(cx - a)} ${f(cy - b)} ${f(cx)} ${f(cy - r)} Z`;
}

function estrelaPeqSVG(cls, sz = 14) {
  return `<svg class="ctl-estrela-ic ${cls}" width="${sz}" height="${sz}" viewBox="0 0 16 16" aria-hidden="true"><path d="${estrelaPath(8, 8, 6.8)}"/></svg>`;
}

function relogioSVG() {
  return '<svg class="ctl-ic ctl-ic-18" viewBox="0 0 24 24" aria-hidden="true"><circle cx="12" cy="12" r="8.5"/><path d="M12 7.8v4.5l3 1.8"/></svg>';
}

function atualizarSVG() {
  return '<svg class="ctl-ic ctl-ic-18" viewBox="0 0 24 24" aria-hidden="true"><path d="M19.2 12a7.2 7.2 0 1 1-2.1-5.1"/><path d="M19.2 4.8v4.3h-4.3"/></svg>';
}

function checkSVG() {
  return '<svg class="ctl-sub-svg ctl-sub-check" width="15" height="15" viewBox="0 0 18 18" aria-hidden="true"><path d="M3.8 9.4l3.3 3.3 7.1-7.2"/></svg>';
}

function circFuturoSVG() {
  return '<svg class="ctl-sub-svg ctl-sub-circ" width="14" height="14" viewBox="0 0 16 16" aria-hidden="true"><circle cx="8" cy="8" r="5"/></svg>';
}

function topbarHTML(titulo, direitaHTML = '', ttlExtraCls = '') {
  return `<header class="ctl-top">
    <button type="button" class="ctl-voltar" data-act="hmvoltar" aria-label="Voltar">${ic('left', 'ctl-ic')}</button>
    <h1 class="ctl-ttl${ttlExtraCls ? ' ' + ttlExtraCls : ''}">${esc(titulo)}</h1>
    ${direitaHTML}
  </header>`;
}

/* ==========================================================================
   PÍLULA DA ENTRADA
   ========================================================================== */
export function ctlPilulaHTML(orq, uso) {
  // Sem dados reais da orquestração (o servidor ainda não registra o trabalho das IAs), a pílula não aparece.
  if (!orq) return '';
  const norm = orq ? ctlNormalizar(orq) : null;
  const agentes = norm ? norm.agentes : [];
  const trabalhos = norm ? norm.trabalhos : [];

  const temPrecisa = trabalhos.some(t => t.estado === 'precisa') || agentes.some(a => a.estado === 'precisa');
  let ativos = agentes.filter(a => a.id !== 'estela' && (a.estado === 'trabalhando' || a.estado === 'precisa')).length;
  if (ativos === 0) {
    ativos = trabalhos.filter(t => t.estado === 'andamento' || t.estado === 'precisa').length;
  }
  const trabalhando = agentes.some(a => a.estado === 'trabalhando') || trabalhos.some(t => t.estado === 'andamento');

  const txtAcao = temPrecisa
    ? 'Precisa de você'
    : ativos > 0
      ? `${ativos} em ação`
      : 'Equipe livre';

  const max5h = maiorUso5h(uso);
  const temPlano = max5h !== null;
  const txtPlano = temPlano ? `${Math.round(max5h)}% do plano` : '';
  const aria = `Abrir Constelação: ${txtAcao}${temPlano ? `, ${txtPlano}` : ''}`;

  const dot3Cls = temPrecisa
    ? 'ctl-mini-ponto-alerta'
    : trabalhando
      ? 'ctl-mini-ponto-gelo ctl-pulso'
      : 'ctl-mini-ponto-livre';
  const auraCls = temPrecisa
    ? 'ctl-mini-aura-alerta ctl-pulso-aura'
    : trabalhando
      ? 'ctl-mini-aura-gelo ctl-pulso-aura'
      : '';

  return `<button type="button" class="ctl-pilula${temPrecisa ? ' ctl-pilula-alerta' : ''}" data-act="hmtela" data-v="constelacao" aria-label="${esc(aria)}">
    <svg class="ctl-mini-svg" viewBox="0 0 24 22" aria-hidden="true">
      <line class="ctl-mini-ln1" x1="6" y1="14" x2="12" y2="6"/>
      <line class="ctl-mini-ln2" x1="12" y1="6" x2="18.5" y2="12.5"/>
      <circle class="ctl-mini-ponto-muted" cx="6" cy="14" r="2"/>
      <circle class="ctl-mini-ponto-estela" cx="12" cy="6" r="2.4"/>
      ${auraCls ? `<circle class="${auraCls}" cx="18.5" cy="12.5" r="4.8"/>` : ''}
      <circle class="${dot3Cls}" cx="18.5" cy="12.5" r="2.4"/>
    </svg>
    <span class="ctl-pilula-acao${temPrecisa ? ' ctl-txt-alerta' : ' ctl-num'}">${esc(txtAcao)}</span>
    ${temPlano ? `<span class="ctl-pilula-sep" aria-hidden="true"></span><span class="ctl-pilula-plano ctl-num">${esc(txtPlano)}</span>` : ''}
    ${ic('right', 'ctl-ic ctl-ic-14 ctl-chev')}
  </button>`;
}

/* ==========================================================================
   TELA 1 · CONSTELAÇÃO
   ========================================================================== */
function poeiraSVG() {
  // Gerador congruencial linear determinístico (sem Math.random)
  let s = 4139;
  const rnd = () => {
    s = (s * 16807) % 2147483647;
    return s / 2147483647;
  };
  const dots = [];
  for (let i = 0; i < 28; i++) {
    const x = 14 + rnd() * 362;
    const y = 14 + rnd() * 296;
    // Evita o retrato central (195, 156)
    if (Math.hypot(x - 195, y - 156) < 58) continue;
    const r = (0.75 + rnd() * 0.35).toFixed(2);
    const op = (0.16 + rnd() * 0.18).toFixed(2);
    dots.push(`<circle cx="${x.toFixed(1)}" cy="${y.toFixed(1)}" r="${r}" opacity="${op}"/>`);
  }
  return dots.join('');
}

const POEIRA_ESTATICA = poeiraSVG();

function metaAgoraTrabalho(t, orq, agoraMs) {
  const ag = nomeCurtoAgente(t.agente, orq);
  const parts = [];
  if (ag) parts.push(ag);

  if (t.estado === 'andamento' && Array.isArray(t.etapas) && t.etapas.length) {
    const idxAgora = t.etapas.findIndex(e => e.estado === 'agora');
    const passo = idxAgora >= 0
      ? idxAgora + 1
      : Math.min(t.etapas.length, t.etapas.filter(e => e.estado === 'feito').length + 1);
    parts.push(`etapa ${passo} de ${t.etapas.length}`);
    const refInicio = (idxAgora >= 0 && t.etapas[idxAgora].inicio) || t.inicio;
    if (refInicio) parts.push(fmtDur(agoraMs - refInicio));
    return parts.join(' · ');
  }

  if (t.detalhe) {
    if (ag && t.detalhe.toLowerCase().startsWith(ag.toLowerCase())) return t.detalhe;
    parts.push(t.detalhe);
  } else if (t.estado === 'precisa') {
    parts.push('aguarda sua aprovação');
  } else if (t.estado === 'fila') {
    parts.push(t.quando ? `na fila, ${t.quando}` : 'na fila');
  } else if (t.inicio) {
    parts.push(fmtDur(agoraMs - t.inicio));
  }
  return parts.join(' · ');
}

function progressoTrabalho(t) {
  if (typeof t.progresso === 'number' && Number.isFinite(t.progresso)) {
    return clamp(t.progresso, 0, 1);
  }
  if (t.estado === 'andamento' && Array.isArray(t.etapas) && t.etapas.length) {
    const feitos = t.etapas.filter(e => e.estado === 'feito').length;
    const ativos = t.etapas.filter(e => e.estado === 'agora').length;
    return clamp((feitos + ativos * 0.5) / t.etapas.length, 0.05, 0.98);
  }
  return null;
}

function telaConstelacaoHTML(ctx) {
  const agoraMs = Date.now();
  const orq = ctx.orq ? ctlNormalizar(ctx.orq) : null;
  const uso = ctx.uso || null;
  const carregando = !!ctx.carregando;

  const estelaAg = orq ? orq.agentes.find(a => a.id === 'estela') : null;
  const outros = orq ? orq.agentes.filter(a => a.id !== 'estela').slice(0, 5) : [];
  const estrelas = outros.length ? outros : EQUIPE_PADRAO;

  const temAtiva = estrelas.some(a => a.estado === 'trabalhando' || a.estado === 'precisa');
  const estelaRotulo = (estelaAg && estelaAg.rotulo) || (temAtiva ? 'coordenando' : 'pronta');

  const cx = 195;
  const cy = 156;
  const defsLuz = [];
  const linhasLuz = [];
  const nosEstrelas = [];
  const nomesAria = [];

  estrelas.forEach((ag, idx) => {
    const pos = POS_ESTRELAS[idx] || POS_ESTRELAS[0];
    const sx = pos.x;
    const sy = pos.y;
    const ativo = ag.estado === 'trabalhando' || ag.estado === 'precisa';
    const precisa = ag.estado === 'precisa';
    const livre = ag.estado === 'livre';
    const pct = usoAnelAgente(ag, uso);
    const circ = 150.8;
    const arc = pct != null ? (pct / 100) * circ : 0;
    const lv = pct != null ? nivelUso(pct) : 'ok';

    const rotulo = ag.rotulo || (precisa ? 'Precisa de você' : ag.estado === 'trabalhando' ? 'Construindo' : (ag.papel || 'Livre'));
    nomesAria.push(`${ag.nome} (${rotulo})`);

    if (ativo) {
      const dx = sx - cx;
      const dy = sy - cy;
      const dist = Math.hypot(dx, dy) || 1;
      const x1 = (cx + (dx / dist) * 38).toFixed(1);
      const y1 = (cy + (dy / dist) * 38).toFixed(1);
      const x2 = (sx - (dx / dist) * 28).toFixed(1);
      const y2 = (sy - (dy / dist) * 28).toFixed(1);
      const gid = `ctl-luz-${idx}`;
      defsLuz.push(`<linearGradient id="${gid}" gradientUnits="userSpaceOnUse" x1="${cx}" y1="${cy}" x2="${sx}" y2="${sy}">
        <stop offset="0%" class="ctl-stop-estela" stop-opacity="0.82"/>
        <stop offset="52%" class="ctl-stop-meio" stop-opacity="0.50"/>
        <stop offset="100%" class="ctl-stop-gelo" stop-opacity="0.88"/>
      </linearGradient>`);
      linhasLuz.push(`<line x1="${x1}" y1="${y1}" x2="${x2}" y2="${y2}" stroke="url(#${gid})" stroke-width="1.5" stroke-linecap="round"/>`);
    }

    const rEstrela = ag.estado === 'trabalhando' ? 13 : precisa ? 12 : 11;
    const starFillCls = ag.estado === 'trabalhando'
      ? 'ctl-svg-star-ativo ctl-pulso'
      : precisa
        ? 'ctl-svg-star-precisa ctl-pulso-atraso'
        : 'ctl-svg-star-livre';

    const ringHTML = `
      <circle class="ctl-svg-trilho" cx="${sx}" cy="${sy}" r="24" stroke-width="3"/>
      ${pct != null && pct > 0
        ? `<circle class="ctl-svg-anel ctl-anel-${lv}" cx="${sx}" cy="${sy}" r="24" stroke-width="3" stroke-linecap="round" stroke-dasharray="${arc.toFixed(1)} ${circ}" transform="rotate(-90 ${sx} ${sy})"/>`
        : ''}
    `;

    const starShapeHTML = `
      <path class="${starFillCls}" d="${estrelaPath(sx, sy, rEstrela)}"/>
      ${ag.estado === 'trabalhando' ? `<circle class="ctl-svg-nucleo ctl-pulso" cx="${sx}" cy="${sy}" r="2.6"/>` : ''}
    `;

    const dotX = Math.max(10, sx - rotulo.length * 2.9 - 5).toFixed(1);
    const labelEstadoHTML = precisa
      ? `<circle class="ctl-svg-dot-alerta" cx="${dotX}" cy="${sy + 51.5}" r="3"/>
         <text class="ctl-svg-sub ctl-svg-sub-alerta" x="${sx + 4}" y="${sy + 55}" text-anchor="middle">${esc(rotulo)}</text>`
      : `<text class="ctl-svg-sub${ag.estado === 'trabalhando' ? ' ctl-svg-sub-ativo' : ''}" x="${sx}" y="${sy + 55}" text-anchor="middle">${esc(rotulo)}</text>`;

    nosEstrelas.push(`<g class="ctl-no-estrela${livre ? ' ctl-no-livre' : ''}" aria-label="${esc(`${ag.nome} ${rotulo}${pct != null ? `, ${Math.round(pct)} por cento` : ''}`)}">
      ${ativo ? `<circle class="ctl-pulso-aura" cx="${sx}" cy="${sy}" r="${ag.estado === 'trabalhando' ? 30 : 28}" fill="url(#ctl-halo-gelo)"/>` : ''}
      ${livre ? `<g class="ctl-estrela-apagada">${ringHTML}${starShapeHTML}</g>` : `${ringHTML}${starShapeHTML}`}
      <text class="ctl-svg-nome${livre ? ' ctl-svg-nome-livre' : ''}" x="${sx}" y="${sy + 39}" text-anchor="middle">${esc(ag.nome)}</text>
      ${labelEstadoHTML}
    </g>`);
  });

  const trabalhosAtivos = (orq ? orq.trabalhos : [])
    .filter(t => t.estado === 'precisa' || t.estado === 'andamento' || t.estado === 'fila')
    .sort((a, b) => (ORDEM_AGORA[a.estado] ?? 9) - (ORDEM_AGORA[b.estado] ?? 9))
    .slice(0, 5);

  let agoraConteudo = '';
  if (carregando && !orq) {
    agoraConteudo = '<p class="ctl-vazio">Carregando…</p>';
  } else if (!trabalhosAtivos.length) {
    agoraConteudo = '<p class="ctl-vazio">Nenhum trabalho em andamento.</p>';
  } else {
    agoraConteudo = `<ul class="ctl-agora-lista">${trabalhosAtivos.map(t => {
      const meta = metaAgoraTrabalho(t, orq, agoraMs);
      const prog = t.estado === 'andamento' ? progressoTrabalho(t) : null;

      if (t.estado === 'precisa') {
        return `<li class="ctl-agora-item ctl-agora-precisa">
          <span class="ctl-agora-marc" aria-hidden="true"><span class="ctl-ponto-alerta"></span></span>
          <span class="ctl-agora-info">
            <span class="ctl-agora-ttl">${esc(t.titulo)}</span>
            ${meta ? `<span class="ctl-agora-meta ctl-num">${esc(meta)}</span>` : ''}
          </span>
          <button type="button" class="ctl-btn-ver" data-act="hmtela" data-v="trabalho" data-id="${esc(t.id)}" aria-label="Ver ${esc(t.titulo)}">Ver</button>
        </li>`;
      }

      const isFila = t.estado === 'fila';
      const marc = isFila
        ? '<span class="ctl-ponto-apagado"></span>'
        : estrelaPeqSVG('ctl-cor-gelo ctl-pulso', 14);

      return `<li class="ctl-agora-item">
        <button type="button" class="ctl-agora-btn${isFila ? ' ctl-agora-fila' : ''}" data-act="hmtela" data-v="trabalho" data-id="${esc(t.id)}">
          <span class="ctl-agora-marc" aria-hidden="true">${marc}</span>
          <span class="ctl-agora-info">
            <span class="ctl-agora-ttl${isFila ? ' ctl-agora-ttl-fila' : ''}">${esc(t.titulo)}</span>
            ${meta ? `<span class="ctl-agora-meta ctl-num${isFila ? ' ctl-agora-meta-fila' : ''}">${esc(meta)}</span>` : ''}
            ${prog !== null ? `<span class="ctl-prog" aria-hidden="true"><span class="ctl-prog-fill" style="--p:${prog.toFixed(3)}"></span></span>` : ''}
          </span>
          ${ic('right', 'ctl-ic ctl-ic-16 ctl-chev')}
        </button>
      </li>`;
    }).join('')}</ul>`;
  }

  const btnLinha = `<button type="button" class="ctl-circ-btn" data-act="hmtela" data-v="linha" aria-label="Linha do dia">
    <span class="ctl-circ-inner">${relogioSVG()}</span>
  </button>`;

  return `<section class="ctl-tela ctl-constelacao">
    ${topbarHTML('Constelação', btnLinha)}
    <div class="ctl-mapa" aria-label="Mapa da constelação de IAs">
      <div class="ctl-mapa-palco">
        <svg class="ctl-mapa-svg" viewBox="0 0 390 344" preserveAspectRatio="xMidYMid meet" role="img" aria-label="${esc(`Estela no centro (${estelaRotulo}) com ${nomesAria.join(', ')}`)}">
          <defs>
            <radialGradient id="ctl-ceu-centro" cx="50%" cy="46%" r="54%">
              <stop offset="0%" class="ctl-stop-ceu1"/>
              <stop offset="55%" class="ctl-stop-ceu2"/>
              <stop offset="100%" class="ctl-stop-ceu3" stop-opacity="0"/>
            </radialGradient>
            <radialGradient id="ctl-halo-estela" cx="50%" cy="50%" r="50%">
              <stop offset="0%" class="ctl-stop-estela" stop-opacity="0.18"/>
              <stop offset="65%" class="ctl-stop-estela" stop-opacity="0.04"/>
              <stop offset="100%" class="ctl-stop-estela" stop-opacity="0"/>
            </radialGradient>
            <radialGradient id="ctl-halo-gelo" cx="50%" cy="50%" r="50%">
              <stop offset="0%" class="ctl-stop-gelo" stop-opacity="0.18"/>
              <stop offset="65%" class="ctl-stop-gelo" stop-opacity="0.04"/>
              <stop offset="100%" class="ctl-stop-gelo" stop-opacity="0"/>
            </radialGradient>
            <linearGradient id="ctl-arco-horizonte" x1="0%" y1="0%" x2="100%" y2="0%">
              <stop offset="0%" class="ctl-stop-gelo" stop-opacity="0"/>
              <stop offset="22%" class="ctl-stop-gelo" stop-opacity="0.28"/>
              <stop offset="50%" class="ctl-stop-estela" stop-opacity="0.28"/>
              <stop offset="78%" class="ctl-stop-gelo" stop-opacity="0.28"/>
              <stop offset="100%" class="ctl-stop-gelo" stop-opacity="0"/>
            </linearGradient>
            ${defsLuz.join('')}
          </defs>

          <rect x="0" y="0" width="390" height="344" fill="url(#ctl-ceu-centro)"/>
          <g class="ctl-svg-poeira" aria-hidden="true">${POEIRA_ESTATICA}</g>

          <g class="ctl-svg-orbitas" fill="none" aria-hidden="true">
            <ellipse cx="195" cy="156" rx="68" ry="48" transform="rotate(12 195 156)" stroke-width="1" stroke-dasharray="2 5" opacity="0.12"/>
            <ellipse cx="195" cy="156" rx="116" ry="96" transform="rotate(-18 195 156)" stroke-width="1" stroke-dasharray="3 5" opacity="0.18"/>
            <ellipse cx="195" cy="156" rx="156" ry="112" transform="rotate(-14 195 156)" stroke-width="1" stroke-dasharray="3 6" opacity="0.14"/>
          </g>

          ${linhasLuz.join('')}

          <path d="M 14 336 Q 195 312 376 336" fill="none" stroke="url(#ctl-arco-horizonte)" stroke-width="1.2" stroke-linecap="round"/>

          <g aria-label="${esc(`Estela · ${estelaRotulo}`)}">
            <circle cx="195" cy="156" r="54" fill="url(#ctl-halo-estela)"/>
            <circle class="ctl-pulso-centro" cx="195" cy="156" r="42" fill="none" stroke-width="1"/>
            <text class="ctl-svg-centro-ttl" x="195" y="212" text-anchor="middle">Estela<tspan class="ctl-svg-centro-sub"> · ${esc(estelaRotulo)}</tspan></text>
          </g>

          ${nosEstrelas.join('')}
        </svg>
        <span class="ctl-retrato" role="img" aria-label="Estela"></span>
      </div>
    </div>

    <div class="ctl-agora" aria-label="Trabalhos agora">
      <h2 class="ctl-sec-ttl">Agora</h2>
      ${agoraConteudo}
    </div>
  </section>`;
}

/* ==========================================================================
   TELA 2 · TRABALHO
   ========================================================================== */
function tempoEtapa(e, agoraMs) {
  if (e.estado === 'futuro') return 'a seguir';
  if (e.estado === 'feito') {
    if (e.inicio && e.fim && e.fim >= e.inicio) return fmtDur(e.fim - e.inicio);
    return 'feito';
  }
  if (e.inicio) return fmtDur(agoraMs - e.inicio);
  return 'agora';
}

function subEtapaTextoHTML(texto, isAgora) {
  if (!isAgora) return esc(texto);
  const limpo = texto.replace(/(?:\.{3}|…)\s*$/, '');
  return `${esc(limpo)}<span class="ctl-reticencias" aria-hidden="true"><span>.</span><span>.</span><span>.</span></span>`;
}

function telaTrabalhoHTML(ctx) {
  const agoraMs = Date.now();
  const orq = ctx.orq ? ctlNormalizar(ctx.orq) : null;
  const trabalhos = orq ? orq.trabalhos : [];
  const sel = ctx.sel != null ? String(ctx.sel) : '';
  const trab = trabalhos.find(t => String(t.id) === sel) || null;

  if (!trab) {
    return `<section class="ctl-tela ctl-trabalho">
      ${topbarHTML('Trabalho', '', 'ctl-ttl-18')}
      <div class="ctl-trab-corpo">
        <p class="ctl-vazio">${ctx.carregando && !orq ? 'Carregando…' : 'Este trabalho não está mais disponível.'}</p>
      </div>
    </section>`;
  }

  const metaParts = [];
  if (trab.inicio) {
    metaParts.push(`Iniciado às ${fmtHora(trab.inicio)}`);
    const fimRef = trab.fim || agoraMs;
    if (fimRef >= trab.inicio) metaParts.push(`${fmtDur(fimRef - trab.inicio)} no total`);
  } else if (trab.quando) {
    metaParts.push(trab.quando);
  } else if (trab.detalhe) {
    metaParts.push(trab.detalhe);
  }

  const etapas = Array.isArray(trab.etapas) ? trab.etapas : [];
  let trilhaHTML = '';

  if (etapas.length) {
    trilhaHTML = `<ol class="ctl-trilha" aria-label="Etapas do trabalho">${etapas.map((e, i) => {
      const next = etapas[i + 1];
      const isFeito = e.estado === 'feito';
      const isAgora = e.estado === 'agora';
      const isFuturo = e.estado === 'futuro';
      const cls = isAgora ? 'ctl-marco-agora' : isFeito ? 'ctl-marco-feito' : 'ctl-marco-futuro';

      let noSVG = '';
      if (isFeito) {
        noSVG = `<svg class="ctl-marco-svg ctl-cor-estela" width="16" height="16" viewBox="0 0 18 18" aria-hidden="true"><path d="${estrelaPath(9, 9, 7.5)}"/></svg>`;
      } else if (isAgora) {
        noSVG = `<svg class="ctl-marco-svg" width="22" height="22" viewBox="0 0 22 22" aria-hidden="true">
          <circle class="ctl-marco-aura ctl-pulso-aura" cx="11" cy="11" r="9.5"/>
          <path class="ctl-cor-gelo ctl-pulso" d="${estrelaPath(11, 11, 8.5)}"/>
        </svg>`;
      } else {
        noSVG = `<svg class="ctl-marco-svg ctl-marco-hollow" width="16" height="16" viewBox="0 0 18 18" aria-hidden="true"><path d="${estrelaPath(9, 9, 6.8)}"/></svg>`;
      }

      let linhaHTML = '';
      if (next) {
        const lnCls = isFeito && next.estado === 'feito'
          ? 'ctl-linha-feita'
          : isFeito && next.estado === 'agora'
            ? 'ctl-linha-ativa'
            : 'ctl-linha-futura';
        linhaHTML = `<span class="ctl-marco-linha ${lnCls}"></span>`;
      }

      const subList = isAgora && Array.isArray(e.sub) ? e.sub : [];
      const rodParts = [];
      if (isAgora && trab.arquivos != null) rodParts.push(`Arquivos: ${trab.arquivos}`);
      if (isAgora && trab.cota) rodParts.push(`Cota: ${trab.cota}`);
      const subBlocoHTML = (subList.length || rodParts.length) ? `<div class="ctl-sub-bloco">
        ${subList.length ? `<ul class="ctl-sub-lista">${subList.map(s => {
          const sCls = s.estado === 'agora' ? 'ctl-sub-agora' : s.estado === 'feito' ? 'ctl-sub-feita' : 'ctl-sub-seguir';
          const icone = s.estado === 'feito'
            ? checkSVG()
            : s.estado === 'agora'
              ? estrelaPeqSVG('ctl-cor-gelo ctl-pulso', 14)
              : circFuturoSVG();
          return `<li class="ctl-sub-item ${sCls}">
            <span class="ctl-sub-ic" aria-hidden="true">${icone}</span>
            <span class="ctl-sub-tx">${subEtapaTextoHTML(s.texto, s.estado === 'agora')}</span>
          </li>`;
        }).join('')}</ul>` : ''}
        ${rodParts.length ? `<p class="ctl-sub-rodape ctl-num">${esc(rodParts.join(' · '))}</p>` : ''}
      </div>` : '';

      const quem = nomeCurtoAgente(e.agente, orq);
      const tempo = tempoEtapa(e, agoraMs);

      return `<li class="ctl-marco ${cls}">
        <span class="ctl-marco-traco" aria-hidden="true">
          <span class="ctl-marco-no">${noSVG}</span>
          ${linhaHTML}
        </span>
        <div class="ctl-marco-cont">
          <div class="ctl-marco-cab">
            <h2 class="ctl-marco-ttl">${esc(e.nome)}</h2>
            <span class="ctl-marco-tempo${isFuturo ? '' : ' ctl-num'}">${esc(tempo)}</span>
          </div>
          ${quem ? `<p class="ctl-marco-quem">${esc(quem)}</p>` : ''}
          ${subBlocoHTML}
        </div>
      </li>`;
    }).join('')}</ol>`;
  } else if (trab.detalhe) {
    trilhaHTML = `<div class="ctl-sub-bloco"><p class="ctl-sub-tx">${esc(trab.detalhe)}</p></div>`;
  }

  const podeParar = !!(trab.run_id && trab.estado === 'andamento');
  const podeAbrir = !!trab.conversa_id;
  const rodapeHTML = (podeParar || podeAbrir) ? `<footer class="ctl-trab-rodape${podeParar && podeAbrir ? '' : ' ctl-trab-rodape-um'}">
    ${podeParar ? `<button type="button" class="ctl-btn-rodape ctl-btn-parar" data-act="hmstop" data-run="${esc(trab.run_id)}">Parar</button>` : ''}
    ${podeAbrir ? `<button type="button" class="ctl-btn-rodape ctl-btn-abrir" data-act="hmopen" data-id="${esc(trab.conversa_id)}">Abrir conversa</button>` : ''}
  </footer>` : '';

  return `<section class="ctl-tela ctl-trabalho">
    ${topbarHTML(trab.titulo, '', 'ctl-ttl-18')}
    <div class="ctl-trab-corpo">
      ${metaParts.length ? `<p class="ctl-trab-meta ctl-num">${esc(metaParts.join(' · '))}</p>` : ''}
      ${trilhaHTML}
    </div>
    ${rodapeHTML}
  </section>`;
}

/* ==========================================================================
   TELA 3 · LINHA DO DIA
   ========================================================================== */
function agentesDoTrabalho(t, orq) {
  if (Array.isArray(t.etapas) && t.etapas.length) {
    const seq = [];
    for (const e of t.etapas) {
      const nm = nomeCurtoAgente(e.agente, orq);
      if (!nm) continue;
      // Mantém sequência sem repetir imediatamente o mesmo agente
      if (seq[seq.length - 1] !== nm) seq.push(nm);
    }
    if (seq.length) return seq.join(' · ');
  }
  return nomeCurtoAgente(t.agente, orq);
}

function telaLinhaHTML(ctx) {
  const agoraMs = Date.now();
  const dia = ctx.dia === 'ontem' ? 'ontem' : 'hoje';
  const orq = ctx.orq ? ctlNormalizar(ctx.orq) : null;
  const carregando = !!ctx.carregando;

  const segHTML = `<div class="ctl-seg" role="group" aria-label="Dia exibido">
    <button type="button" class="ctl-seg-op${dia === 'ontem' ? ' ativo' : ''}" data-act="hmlinhadia" data-v="ontem" aria-pressed="${dia === 'ontem' ? 'true' : 'false'}">Ontem</button>
    <button type="button" class="ctl-seg-op${dia === 'hoje' ? ' ativo' : ''}" data-act="hmlinhadia" data-v="hoje" aria-pressed="${dia === 'hoje' ? 'true' : 'false'}">Hoje</button>
  </div>`;

  const blocosDia = (orq ? orq.linha : []).filter(b => {
    const d = b.dia || diaDoTimestamp(b.inicio);
    return d === dia;
  });

  const concluidosDia = (orq ? orq.trabalhos : [])
    .filter(t => {
      if (t.estado !== 'concluido') return false;
      const ref = t.fim || t.inicio;
      if (ref) return diaDoTimestamp(ref) === dia;
      if (t.quando && /ontem/i.test(t.quando)) return dia === 'ontem';
      return dia === 'hoje';
    })
    .sort((a, b) => (b.fim || b.inicio || 0) - (a.fim || a.inicio || 0));

  if (carregando && !orq) {
    return `<section class="ctl-tela ctl-linha">
      ${topbarHTML('Linha do dia', segHTML)}
      <div class="ctl-dia-corpo"><p class="ctl-vazio">Carregando…</p></div>
    </section>`;
  }

  if (!blocosDia.length && !concluidosDia.length) {
    return `<section class="ctl-tela ctl-linha">
      ${topbarHTML('Linha do dia', segHTML)}
      <div class="ctl-dia-corpo"><p class="ctl-vazio">Nada registrado neste dia.</p></div>
    </section>`;
  }

  let gradeHTML = '';
  if (blocosDia.length) {
    const H_MS = 3600000;
    let minMs = Infinity;
    let maxMs = -Infinity;
    for (const b of blocosDia) {
      if (b.inicio < minMs) minMs = b.inicio;
      if (b.fim > maxMs) maxMs = b.fim;
    }

    const dRef = new Date(minMs);
    const diaBase = new Date(dRef.getFullYear(), dRef.getMonth(), dRef.getDate(), 0, 0, 0, 0).getTime();

    let minH = clamp(Math.floor((minMs - diaBase) / H_MS), 0, 23);
    let maxH = clamp(Math.ceil((maxMs - diaBase) / H_MS), minH + 1, 24);

    if (dia === 'hoje') {
      const agoraH = (agoraMs - diaBase) / H_MS;
      if (agoraH >= 0 && agoraH <= 24) {
        const ceilAgora = clamp(Math.ceil(agoraH), 1, 24);
        if (ceilAgora > maxH && ceilAgora - minH <= 24) maxH = ceilAgora;
      }
    }

    // Mínimo 4 horas, máximo 24 horas
    if (maxH - minH < 4) {
      const falta = 4 - (maxH - minH);
      const addFim = Math.min(falta, 24 - maxH);
      maxH += addFim;
      const resto = falta - addFim;
      if (resto > 0) minH = Math.max(0, minH - resto);
    }

    const spanH = Math.max(4, Math.min(24, maxH - minH));
    const eixoInicio = diaBase + minH * H_MS;
    const eixoFim = eixoInicio + spanH * H_MS;
    const eixoDur = eixoFim - eixoInicio;

    const passo = spanH <= 6 ? 1 : spanH <= 12 ? 2 : spanH <= 18 ? 3 : 4;
    const marcas = [];
    for (let h = minH; h <= minH + spanH; h += passo) {
      const pct = ((h - minH) / spanH) * 100;
      marcas.push({ h: h === 24 ? 0 : h, txt: h === 24 ? '24' : pad(h), pct });
    }

    // Agrupa blocos por agente mantendo ordem lógica
    const porAgente = new Map();
    for (const b of blocosDia) {
      const key = b.agente.toLowerCase();
      if (!porAgente.has(key)) porAgente.set(key, { id: b.agente, blocos: [], totalMs: 0 });
      const g = porAgente.get(key);
      g.blocos.push(b);
      g.totalMs += Math.max(0, b.fim - b.inicio);
    }

    const raias = Array.from(porAgente.values()).sort((a, b) => {
      const oa = ORDEM_RAIA[tipoAgente(a.id)] ?? 9;
      const ob = ORDEM_RAIA[tipoAgente(b.id)] ?? 9;
      return oa - ob;
    });

    const agoraPct = dia === 'hoje' && agoraMs >= eixoInicio && agoraMs <= eixoFim
      ? ((agoraMs - eixoInicio) / eixoDur) * 100
      : null;

    gradeHTML = `<section class="ctl-grade-wrap" aria-label="Atividade por estrela ao longo do dia">
      <div class="ctl-grade-horas" aria-hidden="true">
        <span class="ctl-grade-esp"></span>
        <div class="ctl-horas-trilho ctl-num">
          ${marcas.map((m, i) => `<span class="ctl-hora-marca${i === marcas.length - 1 && m.pct > 92 ? ' ctl-hora-fim' : ''}" style="--x:${m.pct.toFixed(2)}">${esc(m.txt)}</span>`).join('')}
        </div>
      </div>

      <div class="ctl-raias-area">
        <div class="ctl-raias-fundo" aria-hidden="true">
          ${marcas.map(m => `<span class="ctl-vline" style="--x:${m.pct.toFixed(2)}"></span>`).join('')}
          ${agoraPct !== null ? `<span class="ctl-linha-agora" style="--x:${agoraPct.toFixed(2)}"><span class="ctl-linha-agora-rot">agora</span></span>` : ''}
        </div>

        ${raias.map(r => {
          const tipo = tipoAgente(r.id);
          const nome = nomeCurtoAgente(r.id, orq);
          const corCls = `ctl-cor-${tipo}`;
          const blocoCls = `ctl-bloco-${tipo}`;

          return `<div class="ctl-raia">
            <div class="ctl-raia-id">
              <span class="ctl-raia-nome-ln">
                ${estrelaPeqSVG(corCls, 12)}
                <span class="ctl-raia-nome">${esc(nome)}</span>
              </span>
              <span class="ctl-raia-total ctl-num">${esc(fmtDur(r.totalMs))}</span>
            </div>
            <div class="ctl-raia-pista">
              ${r.blocos.map(b => {
                const ini = clamp(b.inicio, eixoInicio, eixoFim);
                const fim = clamp(b.fim, ini, eixoFim);
                const x = ((ini - eixoInicio) / eixoDur) * 100;
                const w = clamp(((fim - ini) / eixoDur) * 100, 1.8, 100 - x);
                const horario = `${fmtHora(b.inicio)}–${fmtHora(b.fim)}`;
                const desc = b.rotulo ? `${b.rotulo} (${horario})` : `${nome} (${horario})`;
                const mostraTxt = !!(b.rotulo && w >= 16);
                return `<span class="ctl-bloco ${blocoCls}" style="--x:${x.toFixed(2)};--w:${w.toFixed(2)}" title="${esc(desc)}" aria-label="${esc(desc)}">${mostraTxt ? esc(b.rotulo) : ''}</span>`;
              }).join('')}
            </div>
          </div>`;
        }).join('')}
      </div>
    </section>`;
  }

  const conclTitulo = dia === 'hoje' ? 'Concluídos hoje' : 'Concluídos ontem';
  const conclHTML = concluidosDia.length ? `<section class="ctl-concl-sec" aria-label="${esc(conclTitulo)}">
    <h2 class="ctl-sec-ttl">${esc(conclTitulo)}</h2>
    <ul class="ctl-concl-lista">
      ${concluidosDia.map(t => {
        const quem = agentesDoTrabalho(t, orq);
        const hora = fmtHora(t.fim || t.inicio) || t.quando || '';
        return `<li class="ctl-concl-item">
          <span class="ctl-concl-esq">
            ${estrelaPeqSVG('ctl-cor-estela', 14)}
            <span class="ctl-concl-info">
              <span class="ctl-concl-ttl">${esc(t.titulo)}</span>
              ${quem ? `<span class="ctl-concl-quem">${esc(quem)}</span>` : ''}
            </span>
          </span>
          ${hora ? `<span class="ctl-concl-hora ctl-num">${esc(hora)}</span>` : ''}
        </li>`;
      }).join('')}
    </ul>
  </section>` : '';

  return `<section class="ctl-tela ctl-linha">
    ${topbarHTML('Linha do dia', segHTML)}
    <div class="ctl-dia-corpo">
      ${gradeHTML}
      ${conclHTML}
    </div>
  </section>`;
}

/* ==========================================================================
   TELA 4 · PLANOS
   ========================================================================== */
function aneisPlanoSVG(extPct, intPct) {
  const cExt = 125.7; // 2 * pi * 20
  const cInt = 81.7;  // 2 * pi * 13
  const extArc = extPct > 0 ? ((extPct / 100) * cExt).toFixed(1) : null;
  const intArc = intPct > 0 ? ((intPct / 100) * cInt).toFixed(1) : null;
  const lvExt = nivelUso(extPct);
  const lvInt = nivelUso(intPct);

  return `<svg class="ctl-aneis-svg" viewBox="0 0 48 48" aria-hidden="true">
    <circle class="ctl-svg-trilho" cx="24" cy="24" r="20" stroke-width="3.2"/>
    ${extArc ? `<circle class="ctl-svg-anel ctl-anel-${lvExt}" cx="24" cy="24" r="20" stroke-width="3.2" stroke-linecap="round" stroke-dasharray="${extArc} ${cExt}" transform="rotate(-90 24 24)"/>` : ''}
    <circle class="ctl-svg-trilho-int" cx="24" cy="24" r="13" stroke-width="3.2"/>
    ${intArc ? `<circle class="ctl-svg-anel ctl-anel-int ctl-anel-${lvInt}" cx="24" cy="24" r="13" stroke-width="3.2" stroke-linecap="round" stroke-dasharray="${intArc} ${cInt}" transform="rotate(-90 24 24)"/>` : ''}
  </svg>`;
}

function sparklineHTML(j5, idx, agoraMs) {
  const info = projetarJanela5h(j5, agoraMs);
  if (info.pts.length < 2) return '';

  const pts = info.pts;
  const renovaMs = info.renovaMs;
  const fimMs = renovaMs && renovaMs > pts[pts.length - 1].t ? renovaMs : pts[pts.length - 1].t;
  const inicioMs = renovaMs ? Math.min(pts[0].t, renovaMs - JANELA_5H_MS) : pts[0].t;
  const span = Math.max(1, fimMs - inicioMs);

  const W = 277;
  const toX = t => clamp(((t - inicioMs) / span) * W, 0, W);
  const toY = u => 22 - (clamp(u, 0, 100) / 100) * 19.5;

  const coords = pts.map(p => ({ x: toX(p.t), y: toY(p.usado) }));
  const dLinha = coords.map((c, i) => `${i === 0 ? 'M' : 'L'} ${c.x.toFixed(1)} ${c.y.toFixed(1)}`).join(' ');
  const ultimo = coords[coords.length - 1];
  const dArea = `${dLinha} L ${ultimo.x.toFixed(1)} 22.5 L ${coords[0].x.toFixed(1)} 22.5 Z`;

  const temProj = !!(renovaMs && renovaMs > pts[pts.length - 1].t);
  const projY = toY(Math.min(100, info.proj));
  const midX = ((ultimo.x + W) / 2).toFixed(1);
  const midY = ((ultimo.y + projY) / 2).toFixed(1);
  const dProj = temProj ? `M ${ultimo.x.toFixed(1)} ${ultimo.y.toFixed(1)} L ${midX} ${midY} L ${W} ${projY.toFixed(1)}` : '';

  const lv = nivelUso(Math.max(info.usado, info.proj));
  const projArred = Math.min(999, Math.round(info.proj));
  const horaRen = renovaMs ? fmtHora(renovaMs) : '';
  const nota = `Projeção: ${projArred}% ao renovar${horaRen ? ` às ${horaRen}` : ''}`;
  const gid = `ctl-spark-area-${idx}`;

  return `<div class="ctl-spark">
    <svg class="ctl-spark-svg ctl-spark-${lv}" viewBox="0 0 280 24" preserveAspectRatio="xMidYMid meet" role="img" aria-label="${esc(`Curva de uso das últimas 5 horas e ${nota}`)}">
      <defs>
        <linearGradient id="${gid}" x1="0%" y1="0%" x2="0%" y2="100%">
          <stop offset="0%" class="ctl-spark-stop" stop-opacity="0.22"/>
          <stop offset="100%" class="ctl-spark-stop" stop-opacity="0"/>
        </linearGradient>
      </defs>
      <line class="ctl-spark-base" x1="0" y1="22.5" x2="280" y2="22.5" stroke-width="1"/>
      <path d="${dArea}" fill="url(#${gid})"/>
      <path class="ctl-spark-ln" d="${dLinha}" fill="none" stroke-width="1.75" stroke-linecap="round" stroke-linejoin="round"/>
      ${dProj ? `<path class="ctl-spark-proj" d="${dProj}" fill="none" stroke-width="1.5" stroke-dasharray="4 3" stroke-linecap="round"/>` : ''}
      <circle class="ctl-spark-pt" cx="${ultimo.x.toFixed(1)}" cy="${ultimo.y.toFixed(1)}" r="2.6"/>
      ${temProj ? `<circle class="ctl-spark-alvo" cx="${W}" cy="${projY.toFixed(1)}" r="2" fill="none" stroke-width="1.4"/>` : ''}
    </svg>
    <p class="ctl-spark-nota ctl-num">${esc(nota)}</p>
  </div>`;
}

function sugestaoPlanosHTML(planos, agoraMs) {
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

  return `<aside class="ctl-sugestao" aria-label="Sugestão da Estela">
    <svg class="ctl-sugestao-ic" viewBox="0 0 100 100" aria-hidden="true"><path d="${ESTELA_TRIADE}"/></svg>
    <p class="ctl-sugestao-tx">Bom momento para revisões longas: o ${esc(melhor.nome)} tem folga até <span class="ctl-num">${esc(hhmm)}</span>.</p>
  </aside>`;
}

function telaPlanosHTML(ctx) {
  const agoraMs = Date.now();
  const uso = ctx.uso || null;
  const status = ctx.status || null;
  const carregando = !!ctx.carregando;
  const planos = getPlanos(uso);

  const online = !!(status && status.online);
  const temStatus = !!status;
  const estadoTxt = !temStatus ? 'Sem leitura' : online ? 'Online' : 'Offline';

  const acoesTopo = `<div class="ctl-planos-acoes">
    <span class="ctl-estado">
      <span class="ctl-ponto-st${online ? ' ctl-ponto-on' : ''}" aria-hidden="true"></span>
      <span>${esc(estadoTxt)}</span>
    </span>
    <button type="button" class="ctl-circ-btn" data-act="hmstatus" aria-label="Atualizar uso dos planos">
      <span class="ctl-circ-inner">${atualizarSVG()}</span>
    </button>
  </div>`;

  const prev = ctlPrevisao(uso);

  let listaHTML = '';
  if (carregando && !planos.length) {
    listaHTML = '<p class="ctl-vazio">Carregando…</p>';
  } else if (!planos.length) {
    listaHTML = '<p class="ctl-vazio">Ainda sem leitura de uso.</p>';
  } else {
    listaHTML = `<ul class="ctl-planos-lista" aria-label="Uso por plano">${planos.map((p, idx) => {
      const nomeCompleto = p.nome || p.id || 'Plano';
      const nomeCurto = nomeCurtoPlano(nomeCompleto);
      const sub = subtituloPlano(nomeCompleto);
      const js = Array.isArray(p.janelas) ? p.janelas.filter(isObj) : [];
      const j5 = janela5h(js);
      const jSem = js.find(isJanelaSemanal) || js.find(j => j !== j5) || null;

      const pct5 = !p.erro && j5 ? clamp(Number(j5.usado) || 0, 0, 100) : 0;
      const pctSem = !p.erro && jSem ? clamp(Number(jSem.usado) || 0, 0, 100) : (!p.erro && !jSem && j5 ? pct5 : 0);
      const todosZero = !p.erro && (!js.length || js.every(j => (Number(j.usado) || 0) <= 0));

      let metricasHTML = '';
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
        metricasHTML = `<span class="ctl-plano-erro"${errDet ? ` title="${esc(errDet)}"` : ''}>${esc(errTxt)}</span>`;
      } else if (todosZero) {
        metricasHTML = '<span class="ctl-plano-vazio">Sem uso</span>';
      } else {
        const linhas = [];
        const ord = [j5, jSem].filter(Boolean);
        if (!ord.length) ord.push(...js.slice(0, 2));
        for (const j of ord) {
          const pct = clamp(Number(j.usado) || 0, 0, 100);
          const lv = nivelUso(pct);
          const rot = labelJanelaCurto(j);
          const ren = fmtRenovaCurto(j.renova, agoraMs);
          const renTxt = ren ? (isJanela5h(j) ? ` · renova ${ren}` : ` · ${ren}`) : '';
          linhas.push(`<span class="ctl-plano-lin">${esc(rot)} <strong class="ctl-pct-${lv}">${Math.round(pct)}%</strong>${esc(renTxt)}</span>`);
        }
        metricasHTML = linhas.join('');
      }

      const spark = !p.erro && j5 ? sparklineHTML(j5, idx, agoraMs) : '';

      return `<li class="ctl-plano-bloco">
        <div class="ctl-plano-linha">
          ${aneisPlanoSVG(pctSem, pct5)}
          <div class="ctl-plano-id">
            <h3 class="ctl-plano-nome">${esc(nomeCurto)}</h3>
            ${sub ? `<span class="ctl-plano-sub">${esc(sub)}</span>` : ''}
          </div>
          <div class="ctl-plano-metricas ctl-num">${metricasHTML}</div>
        </div>
        ${spark}
      </li>`;
    }).join('')}</ul>`;
  }

  const sugestao = planos.length ? sugestaoPlanosHTML(planos, agoraMs) : '';
  const tsAt = (uso && (uso.atualizado || uso.coletado)) || (status && (status.atualizado || status.coletado));
  const rodapeTxt = fmtAtualizadoHa(tsAt, agoraMs);

  return `<section class="ctl-tela ctl-planos">
    ${topbarHTML('Planos', acoesTopo)}
    <div class="ctl-planos-corpo">
      <div class="ctl-previsao" aria-label="Previsão dos planos">
        <h2 class="ctl-previsao-ttl">${esc(prev.titulo)}</h2>
        <p class="ctl-previsao-sub">${esc(prev.texto)}</p>
      </div>
      ${listaHTML}
      ${(sugestao || rodapeTxt) ? `<div class="ctl-planos-fundo">
        ${sugestao}
        ${rodapeTxt ? `<p class="ctl-planos-rodape ctl-num">${esc(rodapeTxt)}</p>` : ''}
      </div>` : ''}
    </div>
  </section>`;
}

/* ==========================================================================
   DISPATCHER PRINCIPAL
   ========================================================================== */
export function ctlTelaHTML(tela, ctx = {}) {
  const safeCtx = isObj(ctx) ? ctx : {};
  switch (tela) {
    case 'trabalho':
      return telaTrabalhoHTML(safeCtx);
    case 'linha':
      return telaLinhaHTML(safeCtx);
    case 'planos':
      return telaPlanosHTML(safeCtx);
    case 'constelacao':
    default:
      return telaConstelacaoHTML(safeCtx);
  }
}
