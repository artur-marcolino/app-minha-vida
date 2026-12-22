// Minha Vida · desenho da linha do tempo de uma resposta (ver hermes-blocos.js para o modelo).
import { esc } from './base.js';
import { renderMarkdown } from './markdown.js';
import { revelarTexto } from './hermes-movimento.js';
import { agrupar, duracaoCurta, nomeDaEtapa, resumoGrupo } from './hermes-blocos.js';

// Detalhes que o dono abriu ou fechou, por bloco: sobrevivem aos redesenhos.
const abertos = new Map();
const aberto = (k, padrao = false) => (abertos.has(k) ? abertos.get(k) : padrao);
export function detalheClicado(b) {
  const det = b.closest('details');
  if (det) abertos.set(b.dataset.k, !det.open);
}
const MAX_VIVAS = 8; // etapas à vista enquanto trabalha; as anteriores ficam atrás de um toque

const relogio = desde => { const s = Math.max(0, Math.floor((Date.now() - desde) / 1000)); return `${Math.floor(s / 60)}:${String(s % 60).padStart(2, '0')}`; };
const sumario = (k, html, cls = '') => `<summary class="${cls}" data-act="hmdet" data-k="${esc(k)}">${html}</summary>`;

function etapaHTML(b, tag = 'li', chave = '') {
  const { nome, detalhe } = nomeDaEtapa(b);
  const est = b.erro ? 'err' : b.fim ? 'ok' : 'run';
  const k = 'e:' + b.id;
  const dur = b.fim && b.ini ? duracaoCurta(b.fim - b.ini) : '';
  const cab = `<span class="hm-et-ic" aria-hidden="true">${{ err: '[ERRO]', ok: '[OK]', run: '[..]' }[est]}</span><span class="hm-et-n">${b.erro ? '<span class="sr">Falhou: </span>' : ''}${esc(nome)}${detalhe ? ` <span class="hm-et-det">${esc(detalhe)}</span>` : ''}</span>${dur ? `<span class="hm-et-d">${dur}</span>` : ''}`;
  const comando = b.comando || b.previa;
  const corpo = `<div class="hm-et-corpo">${comando ? `<pre class="hm-et-cmd"><code>${esc(comando)}</code></pre>` : ''}${b.saida ? `<pre class="hm-et-out"><code>${esc(b.saida)}</code></pre>` : b.fim ? '<p class="hm-et-vazio">Sem texto de resultado.</p>' : '<p class="hm-et-vazio">Ainda em andamento.</p>'}</div>`;
  return `<${tag} class="hm-etapa ${est}"${chave}><details${aberto(k) ? ' open' : ''}>${sumario(k, cab)}${corpo}</details></${tag}>`;
}
function pensouHTML(b, tag = 'li', chave = '') {
  const k = 'p:' + b.id;
  return `<${tag} class="hm-etapa pensou"${chave}><details${aberto(k) ? ' open' : ''}>${sumario(k, '<span class="hm-et-ic" aria-hidden="true">[?]</span><span class="hm-et-n">Raciocínio</span>')}<div class="hm-et-corpo hm-et-pensou">${esc(b.texto)}</div></details></${tag}>`;
}
const itemHTML = (b, tag, chave) => (b.t === 'pensou' ? pensouHTML(b, tag, chave) : etapaHTML(b, tag, chave));

function grupoHTML(g, vivoAgora) {
  const at = ` data-b="${esc(g.id)}"`;
  if (g.itens.length === 1) return itemHTML(g.itens[0], 'div', at);
  const k = 'g:' + g.id, kt = 'gt:' + g.id;
  const sobra = vivoAgora && !aberto(kt) ? g.itens.length - MAX_VIVAS : 0;
  const lista = sobra > 0 ? g.itens.slice(sobra) : g.itens;
  return `<details class="hm-grupo"${at}${aberto(k, vivoAgora) ? ' open' : ''}>
    ${sumario(k, `<span class="hm-gr-m" aria-hidden="true"></span><span>${esc(resumoGrupo(g.itens))}</span>`)}
    <ol class="hm-etapas">${sobra > 0 ? `<li class="hm-gr-mais"><button type="button" class="hm-gr-btn" data-act="hmmaisetapas" data-k="${esc(kt)}">Ver mais ${sobra}</button></li>` : ''}${lista.map(b => itemHTML(b)).join('')}</ol>
  </details>`;
}

const MARCA = { completed: '[x]', in_progress: '[>]', cancelled: '[-]', pending: '[ ]' };
const FALA = { completed: 'feita', in_progress: 'fazendo agora', cancelled: 'cancelada', pending: 'a fazer' };
function tarefasHTML(b) {
  const feitas = b.itens.filter(t => t.estado === 'completed').length;
  return `<section class="hm-tarefas" data-b="${esc(b.id)}" aria-label="Lista de tarefas">
    <p class="hm-tar-h"><span>TAREFAS.LST</span><span>${feitas} de ${b.itens.length}</span></p>
    <ul>${b.itens.map(t => `<li class="${t.estado}"><span class="hm-tar-m" aria-hidden="true">${MARCA[t.estado]}</span><span>${esc(t.texto)}<span class="sr">, ${FALA[t.estado]}</span></span></li>`).join('')}</ul>
  </section>`;
}

const SEM_RETORNO = 3 * 3600e3;
function subHTML(b, opts) {
  const k = 's:' + b.id;
  const perdido = !b.fim && Date.now() - b.ini > SEM_RETORNO;
  const est = perdido ? '[SEM RETORNO]' : !b.fim ? `[TRABALHANDO <span data-hm-desde="${b.ini}">${relogio(b.ini)}</span>]`
    : b.ok ? `[PRONTO${duracaoCurta(b.fim - b.ini) ? ' · ' + duracaoCurta(b.fim - b.ini) : ''}]` : '[FALHOU]';
  return `<section class="win hm-sub ${!b.fim ? 'run' : b.ok ? 'ok' : 'err'}" data-b="${esc(b.id)}" aria-label="Subagente ${b.n}">
    <div class="bar${b.fim && !b.ok ? ' err' : b.fim || perdido ? ' off' : ''}"><span>AGENTE-${b.n}.EXE</span><span class="hm-sub-e">${est}</span></div>
    <div class="hm-sub-bd"><p class="hm-sub-meta">${esc(b.meta || 'Tarefa delegada')}</p>
    ${b.texto ? `<details${aberto(k) ? ' open' : ''}>${sumario(k, 'Resultado', 'hm-sub-ver')}<div class="hm-sub-res">${renderMarkdown(b.texto, opts)}</div></details>` : ''}</div>
  </section>`;
}

// Estado dos trabalhos passados ao Hermes, por id; quem busca é o hermes.js.
export const trabalhos = new Map();
const EST_TRAB = { fila: 'NA FILA', rodando: 'TRABALHANDO', pronto: 'PRONTO', falhou: 'FALHOU', parado: 'PARADO' };
export function trabalhoHTML(b, opts) {
  const t = trabalhos.get(b.trab) || { estado: '' };
  const vivo = t.estado === 'rodando' || t.estado === 'fila';
  const tempo = t.estado === 'rodando' && t.inicio ? ` <span data-hm-desde="${t.inicio}">${relogio(t.inicio)}</span>` : t.fim && t.inicio && duracaoCurta(t.fim - t.inicio) ? ' · ' + duracaoCurta(t.fim - t.inicio) : '';
  const est = t.aprovar ? '[ESPERANDO VOCÊ]' : t.estado ? `[${EST_TRAB[t.estado]}${tempo}]` : '';
  const et = t.etapa && t.estado === 'rodando' ? nomeDaEtapa(t.etapa) : null;
  const passo = t.aprovar ? 'Precisa da sua aprovação para continuar.' : et ? [et.nome, et.detalhe].filter(Boolean).join(' ')
    : t.estado === 'fila' ? 'Espera uma vaga: dois trabalhos rodam por vez.' : t.estado === 'rodando' ? 'Começando' : '';
  const k = 'r:' + b.trab;
  const cls = t.aprovar || t.estado === 'falhou' ? ' err' : vivo ? '' : ' off';
  return `<section class="win hm-sub hm-trabalho" data-b="${esc(b.id)}" aria-label="Trabalho do Hermes: ${esc(b.titulo)}">
    <div class="bar${cls}"><span>HERMES.JOB</span><span class="hm-sub-e">${est}</span></div>
    <div class="hm-sub-bd"><p class="hm-sub-meta hm-trabalho-t">${esc(b.titulo)}</p>
    ${passo ? `<p class="hm-trabalho-p">${esc(passo)}</p>` : ''}
    ${t.resultado ? `<details${aberto(k) ? ' open' : ''}>${sumario(k, 'Resultado', 'hm-sub-ver')}<div class="hm-sub-res">${renderMarkdown(t.resultado, opts)}</div></details>` : ''}
    <div class="hm-trabalho-b"><button type="button" class="btn${t.aprovar ? ' pri' : ''}" data-act="hmtrababrir" data-id="${esc(b.trab)}">${t.aprovar ? 'Ver pedido' : 'Ver execução'}</button>${vivo ? `<button type="button" class="btn" data-act="hmtrabparar" data-id="${esc(b.trab)}">Parar</button>` : ''}</div></div>
  </section>`;
}

const DECISAO = { aprovado: '[APROVADO]', negado: '[NEGADO]', fechado: '[PEDIDO ENCERRADO]' };
function aprovarHTML(b) {
  const at = ` data-b="${esc('ap-' + b.id)}"`;
  if (b.estado !== 'pendente') return `<p class="hm-decisao ${b.estado}"${at}>${DECISAO[b.estado]} <span>${esc(b.comando || b.motivo)}</span></p>`;
  const dis = b.busy ? ' disabled' : '';
  const bt = (escolha, nome, cls) => `<button type="button" class="btn lg${cls}" data-act="hmappr" data-run="${esc(b.run_id)}" data-req="${esc(b.id)}" data-choice="${escolha}"${dis}>${nome}</button>`;
  return `<section class="win hm-aprovar"${at} role="region" aria-label="Pedido de aprovação">
    <div class="bar err"><span class="t1">APROVAR.DLG</span><span class="wb" aria-hidden="true"></span></div>
    <div class="bd hm-aprovar-bd">
      <p class="hm-aprovar-ttl">A Rami quer rodar este comando:</p>
      ${b.comando ? `<pre class="hm-aprovar-cmd" tabindex="0"><code>${esc(b.comando)}</code></pre>` : ''}
      ${b.motivo ? `<p class="hm-aprovar-tx">Motivo: ${esc(b.motivo)}</p>` : ''}
      ${b.err ? `<p class="hm-aprovar-erro" role="alert">${esc(b.err)}</p>` : ''}
      <div class="hm-aprovar-btns">${bt('once', 'Aprovar', ' pri')}${bt('deny', 'Negar', '')}</div>
    </div>
  </section>`;
}

// [{k, h}] na ordem da tela; k identifica o bloco entre um redesenho e outro
function vistas(m, opts) {
  const v = agrupar(m.blocos && m.blocos.length ? m.blocos : m.texto ? [{ t: 'texto', texto: m.texto }] : []);
  let nt = 0;
  const out = v.map((b, i) => {
    if (b.t === 'texto') { const k = 'tx' + nt++; return { k, texto: renderMarkdown(b.texto, opts), h: `<div class="hm-mtxt" data-b="${k}">${renderMarkdown(b.texto, opts)}</div>` }; }
    if (b.t === 'grupo') return { k: b.id, h: grupoHTML(b, !!m.live && i === v.length - 1) };
    if (b.t === 'tarefas') return { k: b.id, h: tarefasHTML(b) };
    if (b.t === 'sub') return { k: b.id, h: subHTML(b, opts) };
    if (b.t === 'trabalho') return { k: b.id, h: trabalhoHTML(b, opts) };
    if (b.t === 'aprovar') return { k: 'ap-' + b.id, h: aprovarHTML(b) };
    const k = b.t + i;
    if (b.t === 'voce') return { k, h: `<div class="hm-voce" data-b="${k}"><span class="sr">Você, durante o trabalho: </span>${esc(b.texto)}</div>` };
    return { k, h: `<p class="hm-nota" data-b="${k}">${esc(b.texto)}</p>` };
  });
  if (m.live && !out.length) out.push({ k: 'cursor', h: '<span class="hm-cursor" data-b="cursor" aria-hidden="true"></span>' });
  return out;
}

export const linhaHTML = (m, opts) => vistas(m, opts).map(v => v.h).join('');

// Troca só o que mudou, sem mexer no resto da resposta.
export function atualizarLinha(el, m, opts) {
  const novas = vistas(m, opts);
  const filhos = new Map([...el.children].map(c => [c.dataset.b, c]));
  let antes = null;
  for (const v of novas) {
    let c = filhos.get(v.k);
    filhos.delete(v.k);
    if (c && c.desenho !== v.h) {
      if (v.texto != null && c.classList.contains('hm-mtxt')) {
        const anterior = c.textContent;
        c.innerHTML = v.texto;
        if (c.textContent !== anterior) revelarTexto(c, anterior);
      } else {
        const novo = criar(v.h);
        const foco = c.contains(document.activeElement) ? document.activeElement.dataset.k : null;
        c.replaceWith(novo);
        c = novo;
        if (foco) c.querySelector(`[data-k="${CSS.escape(foco)}"]`)?.focus({ preventScroll: true });
      }
    } else if (!c) c = criar(v.h);
    c.desenho = v.h;
    if (antes ? antes.nextSibling !== c : el.firstChild !== c) el.insertBefore(c, antes ? antes.nextSibling : el.firstChild);
    antes = c;
  }
  for (const sobra of filhos.values()) sobra.remove();
}
function criar(h) { const t = document.createElement('template'); t.innerHTML = h.trim(); return t.content.firstElementChild; }
export function mostrarTodas(k) { abertos.set(k, true); }
