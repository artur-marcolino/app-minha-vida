// Lista de modelos da Rami, montada a partir do que o Hermes do computador diz que a conta do dono pode usar
// (GET /api/model/options). Modelo novo na assinatura aparece no app sem publicar de novo.
// Só entram provedores de plano (assinatura). Os cobrados por uso, como a chave de API da Anthropic, ficam de fora de propósito.
const PLANOS = {
  'claude-subscription-directsdk-experimental': { prov: 'anthropic', grupo: 'Claude' },
  'openai-codex': { prov: 'openai-codex', grupo: 'GPT' },
};
const FAMILIAS = {
  fable: 'O mais capaz, para trabalho pesado',
  opus: 'Forte para o dia a dia',
  sonnet: 'Rápido e bom no dia a dia',
  haiku: 'O mais rápido e econômico',
  astra: 'O mais capaz da OpenAI',
  sol: 'Equilibrado',
  terra: 'Rápido',
  luna: 'O mais rápido e econômico',
};
const ORDEM = Object.keys(FAMILIAS);
const maiuscula = s => s.charAt(0).toUpperCase() + s.slice(1);

// "claude-opus-5-6[1m]" -> "claude-opus-5-6": o sufixo da janela longa só interessa ao Hermes
export const idModelo = rota => String(rota || '').replace(/\[1m\]$/, '');

// id -> { familia, versao: [5, 6], nome: 'Claude Opus 5.6' }
export function lerModelo(id) {
  let m = id.match(/^claude-([a-z]+)((?:-\d{1,3})*)(?:-\d{8})?$/);
  if (m) {
    const versao = m[2].split('-').filter(Boolean).map(Number);
    return { familia: m[1], versao, nome: ['Claude', maiuscula(m[1]), versao.join('.')].filter(Boolean).join(' ') };
  }
  m = id.match(/^gpt-(\d+(?:\.\d+)*)(?:-([a-z0-9-]+))?$/);
  if (m) {
    const resto = m[2] ? ' ' + m[2].split('-').map(maiuscula).join(' ') : '';
    return { familia: m[2] || 'gpt', versao: m[1].split('.').map(Number), nome: `GPT-${m[1]}${resto}` };
  }
  return { familia: id, versao: [], nome: id };
}

// O raciocínio que cada modelo aceita, do mais rápido ao mais lento, como o Hermes manda adiante para o plano (plugin do plano Claude
// e agent/reasoning_effort.py). "none" é o padrão da Rami. Do Claude 5.5 em diante, e em toda a família Fable, o raciocínio não desliga:
// "none" sai como o nível mais baixo, igual a "low", que por isso não aparece. Modelo novo segue os mais novos da família.
export function raciocinioDe({ id, prov, raciocina }) {
  const { familia, versao } = lerModelo(idModelo(id)), v = (versao[0] || 99) * 100 + (versao[1] || 0), claude = prov === 'anthropic';
  const sempre = claude && (v >= 505 || familia === 'fable' || familia === 'mythos');
  const lenta = 'Mais raciocínio deixa a resposta mais lenta.';
  const primeiro = sempre ? { id: 'none', nome: 'Mínimo', nota: 'O mais rápido; este modelo sempre pensa um pouco. ' + lenta } : { id: 'none', nome: 'Sem raciocínio', nota: 'O mais rápido. ' + lenta };
  if (raciocina === false || (familia === 'haiku' && v < 500)) return [{ ...primeiro, nota: 'Este modelo não tem níveis de raciocínio.' }];
  const niveis = [['low', 'Baixo'], ['medium', 'Médio'], ['high', 'Alto'], ['xhigh', 'Muito alto'], ['max', 'Máximo']]
    .filter(([n]) => !(n === 'low' && sempre) && !(n === 'xhigh' && claude && v <= 406) && !(n === 'max' && !claude));
  return [primeiro, ...niveis.map(([n, nome]) => ({ id: n, nome, nota: lenta }))];
}
export const NIVEIS = ['none', 'low', 'medium', 'high', 'xhigh', 'max'];
// O nível pedido ou, se o modelo não o tem, o mais próximo abaixo dele.
export function ajustarRaciocinio(modelo, nivel) {
  const tem = raciocinioDe(modelo).map(x => x.id);
  return tem.findLast(n => NIVEIS.indexOf(n) <= NIVEIS.indexOf(nivel)) || 'none';
}

function maisNovo(a, b) {
  for (let i = 0; i < Math.max(a.length, b.length); i++) {
    const d = (b[i] || 0) - (a[i] || 0);
    if (d) return d;
  }
  return 0;
}

// Resposta do Hermes -> { padrao: id do modelo padrão do computador, modelos: [...] }; null se não houver nenhum.
// principal = o mais novo de cada família; os outros ficam em "Mais modelos".
export function montarCatalogo(o) {
  const modelos = [];
  for (const [slug, plano] of Object.entries(PLANOS)) {
    const p = (o && Array.isArray(o.providers) ? o.providers : []).find(x => x && x.slug === slug && x.authenticated === true);
    if (!p || !Array.isArray(p.models)) continue;
    const vistos = new Map();
    for (const rota of p.models.slice(0, 60)) {
      if (typeof rota !== 'string' || !/^[a-z0-9][a-z0-9._-]{1,79}(\[1m\])?$/i.test(rota)) continue;
      const id = idModelo(rota);
      if (!vistos.has(id) || rota !== id) vistos.set(id, { id, rota, ...lerModelo(id) });
    }
    // família que o app ainda não conhece vem primeiro: é novidade
    const lista = [...vistos.values()].sort((a, b) => ORDEM.indexOf(a.familia) - ORDEM.indexOf(b.familia) || a.familia.localeCompare(b.familia) || maisNovo(a.versao, b.versao));
    const familias = new Set();
    const novos = [], antigos = [];
    for (const { id, rota, nome, familia } of lista) {
      const principal = !familias.has(familia);
      familias.add(familia);
      (principal ? novos : antigos).push({ id, rota, nome, nota: principal ? FAMILIAS[familia] || '' : 'Versão anterior', prov: plano.prov, grupo: plano.grupo, principal, ...(p.capabilities?.[rota]?.reasoning === false ? { raciocina: false } : {}) });
    }
    modelos.push(...novos, ...antigos);
  }
  if (!modelos.length) return null;
  const padrao = idModelo(o.model);
  return { padrao: modelos.some(m => m.id === padrao) ? padrao : null, modelos };
}

// Usada só até o computador responder pela primeira vez.
export const CATALOGO_RESERVA = montarCatalogo({
  model: 'claude-opus-5-6',
  providers: [{
    slug: 'claude-subscription-directsdk-experimental', authenticated: true,
    models: ['claude-fable-5-2', 'claude-opus-5-6', 'claude-sonnet-5-6', 'claude-haiku-5-5', 'claude-opus-5-5', 'claude-sonnet-5-5'],
  }],
});
