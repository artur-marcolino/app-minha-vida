// KŌBŌ 98 · casca do app: ícones da área de trabalho, doca da Rami e barra de tarefas no PC;
// barra de título, faixa da Rami, abas e botão + no celular. O render() (zzz.js) chama syncCasca(rota) a cada desenho.
// O conteúdo de cada área continua vindo de V[rota]() em #main; aqui só a moldura.
import { $, esc, today, ym, brl, pad, pl } from './base.js';
import { S } from './identidade.js';
import { route, lateTasks, sums, pendBills } from './ajudantes.js';
import { allEv } from './google.js';
import { hDone } from './habitos.js';
import { sCnt, allIds } from './estudos-fila.js';
import { px } from './k98-icones.js';
import { rami } from './k98-rami.js';
import { hmDocaResumo, hmDocaCarregar, hmEnviarDaHoje, hmRascunhoEntrada, hmSetRascunhoEntrada, hmChipModeloRotulo, hmIrInicio } from './hermes.js';

// rota → ícone em pixel, nome da janela (barra de tarefas) e rótulo
export const K98_ROTAS = {
  hoje: { ic: 'home', arq: 'HOJE.EXE', nome: 'Hoje' },
  hermes: { ic: 'rami', arq: 'RAMI.SYS', nome: 'Rami' },
  agenda: { ic: 'cal', arq: 'AGENDA.CAL', nome: 'Agenda' },
  tarefas: { ic: 'check', arq: 'TAREFAS.TXT', nome: 'Tarefas' },
  notas: { ic: 'note', arq: 'NOTAS.DIR', nome: 'Notas' },
  financas: { ic: 'coin', arq: 'FINANCAS.DAT', nome: 'Finanças' },
  habitos: { ic: 'bars', arq: 'HABITOS.DAT', nome: 'Hábitos' },
  estudos: { ic: 'cards', arq: 'ESTUDOS.FSRS', nome: 'Estudos' },
  zzz: { ic: 'pad', arq: 'ZZZ.SAV', nome: 'ZZZ' },
};
const ORDEM = ['hoje', 'hermes', 'agenda', 'tarefas', 'notas', 'financas', 'habitos', 'estudos', 'zzz'];
const ABAS = ['hoje', 'hermes', 'agenda', 'tarefas']; // o resto das áreas fica em Mais
const SEM_DOCA = new Set(['hoje', 'hermes']);

export const icoRota = (r, tam = 16) => r === 'hermes' ? rami('neutra', tam === 32 ? 34 : Math.round(tam * 1.25), '', 'Rami') : px(K98_ROTAS[r]?.ic || 'home', tam);

const hhmm = d => `${pad(d.getHours())}:${pad(d.getMinutes())}`;
const umOuN = (n, um, varios) => n === 1 ? um : `${n} ${varios}`;

// A fala da Rami para cada área, sempre com os dados reais do app. Frases curtas, primeira pessoa.
export function ramiFala(r = route()) {
  try {
    const t = today();
    if (r === 'hoje' || r === 'hermes') {
      const ev = allEv().filter(e => e.date === t).length;
      const abertas = S.tasks.filter(x => !x.done && x.due && x.due <= t);
      const atras = abertas.filter(x => x.due < t).length;
      let s = `Hoje: ${ev} ${pl(ev, 'compromisso')} e ${abertas.length} ${pl(abertas.length, 'tarefa')}.`;
      if (atras) s += ` ${umOuN(atras, 'Uma está atrasada.', 'estão atrasadas.')}`;
      return s;
    }
    if (r === 'agenda') {
      const agora = hhmm(new Date());
      const hoje = allEv().filter(e => e.date === t).sort((a, b) => String(a.time || '').localeCompare(String(b.time || '')));
      if (!hoje.length) return 'Agenda livre hoje.';
      const prox = hoje.find(e => e.time && e.time >= agora);
      return `${hoje.length} ${pl(hoje.length, 'compromisso')} hoje.${prox ? ` O próximo às ${prox.time}.` : ''}`;
    }
    if (r === 'tarefas') {
      const atras = S.tasks.filter(x => !x.done && x.due && x.due < t).length;
      const hoje = S.tasks.filter(x => !x.done && x.due === t).length;
      return `${atras ? `${atras} ${pl(atras, 'atrasada')}.` : 'Nada atrasado.'} Hoje ${hoje === 1 ? 'vence 1' : `vencem ${hoje}`}.`;
    }
    if (r === 'notas') {
      const n = S.notes.length;
      return n ? `${n} ${pl(n, 'nota')}. Toque numa para abrir.` : 'Nenhuma nota ainda. O + cria a primeira.';
    }
    if (r === 'financas') {
      const m = ym(t), s = sums(m), contas = pendBills(m);
      const prox = contas.slice().sort((a, b) => (+a.day || 0) - (+b.day || 0))[0];
      return `Saldo do mês ${brl(s.b)}.${prox ? ` ${prox.name} vence dia ${prox.day}.` : ''}`;
    }
    if (r === 'habitos') {
      const ativos = S.habits.filter(h => !h.arch);
      if (!ativos.length) return 'Nenhum hábito ainda. O + cria o primeiro.';
      const feitos = ativos.filter(h => hDone(h, t)).length;
      return `${feitos} de ${ativos.length} ${pl(ativos.length, 'hábito')} feitos hoje.`;
    }
    if (r === 'estudos') {
      if (!S.decks.length) return 'Nenhum baralho ainda.';
      const c = sCnt(allIds());
      return c.tot ? `${c.tot} ${pl(c.tot, 'card')} para hoje.` : 'Nada para revisar agora.';
    }
    if (r === 'zzz') return 'Bateria, resets e banners do ZZZ.';
  } catch (e) { /* dados ainda carregando */ }
  return 'Estou aqui. Toque para conversar.';
}

/* ---------- montagem (uma vez) ---------- */
function iconesHTML() {
  return ORDEM.map((r, i) => `<a class="dico" href="#${r}" data-r="${r}" style="--d:${80 + i * 40}ms">${icoRota(r, 32)}<span class="lb">${esc(K98_ROTAS[r].nome)}</span></a>`).join('');
}
function abasHTML() {
  return ABAS.map(r => `<a class="mtab" href="#${r}" data-r="${r}">${r === 'hermes' ? `<i aria-hidden="true">${rami('neutra', 24)}</i>` : px(K98_ROTAS[r].ic, 18)}<span>${esc(K98_ROTAS[r].nome)}</span></a>`).join('')
    + `<button class="mtab" type="button" data-act="more" data-r="mais" aria-haspopup="dialog">${px('dots', 18)}<span>Mais</span></button>`;
}
function tarefaHTML() {
  return `<button class="tbtn start" type="button" data-act="menu" aria-haspopup="dialog"><span aria-hidden="true">工房</span> MENU</button>
  <span class="tbtn on" id="k-task-atual"></span>
  <a class="tbtn" id="k-task-rami" href="#hermes">${rami('neutra', 20, '', 'Rami')}<span>RAMI.SYS</span></a>
  <div class="tick" id="k-tick"><div class="sync" id="sync"><i></i><span>Salvando neste navegador</span></div></div>
  <button class="tbtn" type="button" data-act="cmdk">${px('search', 16)}<span>Buscar</span><span class="kbd">Ctrl K</span></button>
  <button class="tbtn" type="button" data-act="newmenu" aria-haspopup="dialog">${px('plus', 16)}<span>Novo</span></button>
  <div class="clock" id="k-clock" role="timer" aria-live="off"></div>`;
}
function docaHTML() {
  return `<section class="win k-doca-win" aria-label="Conversa com a Rami">
  <div class="bar rami"><span>RAMI.SYS · conversa</span><a class="wb" href="#hermes" aria-label="Abrir a conversa inteira"></a></div>
  <div class="screen dscroll k-doca-tela" id="k-doca-tela" aria-live="polite"></div>
  <div class="k-doca-cmd"><label class="vt k-prompt" for="k-doca-in">C:\\HUB&gt;</label><input class="tin" id="k-doca-in" placeholder="Fale com a Rami" aria-label="Fale com a Rami" enterkeyhint="send" autocomplete="off"></div>
  <div class="status k-doca-ctl">
   <button class="btn sq" type="button" data-act="hjanexar" aria-label="Anexar arquivo">${px('plus', 16)}</button>
   <button class="btn k-doca-modelo" type="button" data-act="hmmodelos" id="k-doca-modelo"></button>
   <span class="grow"></span>
   <button class="btn sq rm" type="button" id="k-doca-env" data-act="hjvoz" aria-label="Falar com a Rami">${px('voice', 16)}</button>
  </div>
  <div class="status k-doca-pe">
   <span class="k-ava">${rami('neutra', 36, 'bob', 'Rami, ouvindo')}</span>
   <span class="dg k-doca-estado" id="k-doca-estado">RAMI · OUVINDO</span><span class="sq10 live" aria-hidden="true"></span>
   <span class="grow"></span><button class="btn" type="button" data-act="hmnewgo">Nova conversa</button>
  </div>
 </section>`;
}

let montada = false;
export function montarCasca() {
  if (montada) return;
  montada = true;
  const ic = $('#k-icons'); if (ic) ic.innerHTML = iconesHTML();
  const ab = $('#estela-nav'); if (ab) { ab.innerHTML = abasHTML(); ab.dataset.ready = '1'; }
  const tk = $('#k-task'); if (tk) tk.innerHTML = tarefaHTML();
  const dk = $('#k-dock'); if (dk) dk.innerHTML = docaHTML();
  const fab = $('#tb-add'); if (fab) fab.innerHTML = px('plus', 24);
  relogio(); setInterval(relogio, 15000);
  // tocar de novo na aba atual volta ao topo; na Rami, volta ao começo dela
  ab && ab.addEventListener('click', e => {
    const a = e.target.closest('a.mtab');
    if (!a || a.getAttribute('aria-current') !== 'page') return;
    if (a.dataset.r === 'hermes') { e.preventDefault(); hmIrInicio(); return; }
    const m = $('#main'); if (m) m.scrollTo({ top: 0 });
  });
  // doca: mesmo caminho e mesmo rascunho da barra do Hoje
  const inp = $('#k-doca-in');
  if (inp) {
    inp.value = hmRascunhoEntrada();
    inp.addEventListener('input', () => { hmSetRascunhoEntrada(inp.value); botaoDoca(); });
    inp.addEventListener('keydown', e => {
      if (e.key !== 'Enter' || e.shiftKey || e.isComposing || e.repeat) return;
      e.preventDefault();
      const v = inp.value;
      if (!v.trim()) return;
      inp.value = '';
      hmEnviarDaHoje(v);
      botaoDoca();
    });
  }
  const env = $('#k-doca-env');
  if (env) env.addEventListener('click', e => {
    if (env.dataset.act !== 'k98enviar') return;
    e.stopPropagation();
    const v = inp ? inp.value : '';
    if (!v.trim()) return;
    if (inp) inp.value = '';
    hmEnviarDaHoje(v);
    botaoDoca();
  }, true);
  addEventListener('focus', () => { if (inp && document.activeElement !== inp) inp.value = hmRascunhoEntrada(); botaoDoca(); });
}
/* Troca o HTML só quando ele mudou: cada render() passa por aqui e recriar o mesmo desenho reinicia as animações. */
function poe(el, html) { if (!el || el.__h === html) return false; el.__h = html; el.innerHTML = html; return true; }
function botaoDoca() {
  const inp = $('#k-doca-in'), b = $('#k-doca-env');
  if (!b) return;
  const tem = !!(inp && inp.value.trim());
  b.dataset.act = tem ? 'k98enviar' : 'hjvoz';
  b.setAttribute('aria-label', tem ? 'Enviar para a Rami' : 'Falar com a Rami');
  poe(b, px(tem ? 'left' : 'voice', 16, tem ? 'px-dir' : ''));
}
function relogio() {
  const c = $('#k-clock'); if (!c) return;
  const d = new Date();
  c.innerHTML = `${pad(d.getHours())}<b>:</b>${pad(d.getMinutes())}`;
  c.setAttribute('aria-label', hhmm(d));
}

function linhaTela(cls, txt) { return `<span class="ln${cls ? ' ' + cls : ''}">${esc(txt)}</span>`; }
function resumir(t, max = 220) { const s = String(t).replace(/\[\[[^\]]*\]\]/g, '').replace(/[*_`#>]+/g, '').replace(/\s+/g, ' ').trim(); return s.length > max ? s.slice(0, max - 1) + '…' : s; }
function docaTela(r) {
  const el = $('#k-doca-tela'); if (!el) return;
  hmDocaCarregar();
  const d = hmDocaResumo(6);
  const linhas = [];
  linhas.push(linhaTela('ra', 'RAMI> ' + ramiFala(r)));
  if (d.msgs.length) {
    if (d.titulo) linhas.push(linhaTela('sy', `[${d.titulo.toUpperCase()}]`));
    for (const m of d.msgs) linhas.push(m.papel === 'dono' ? linhaTela('', 'C:\\HUB> ' + resumir(m.texto, 140)) : linhaTela('ra', 'RAMI> ' + resumir(m.texto)));
  } else if (d.convs.length) {
    linhas.push(linhaTela('sy', '[CONVERSAS RECENTES]'));
    for (const c of d.convs) linhas.push(`<a class="ln k-doca-conv" href="#hermes" data-act="hmopen" data-id="${esc(c.id)}">&gt; ${esc(c.titulo)}</a>`);
  }
  if (d.online === false) linhas.push(linhaTela('wa', '[ERRO] Rami fora do ar. O PC de casa está desligado?'));
  if (d.trabalhando) linhas.push(`<span class="ln ra">RAMI&gt; pensando<span class="cur" aria-hidden="true"></span></span>`);
  // quem rolou a doca para reler fica onde está; só acompanha o fim quem já estava nele
  const noFim = el.scrollHeight - el.scrollTop - el.clientHeight < 24;
  if (poe(el, linhas.join('')) && noFim) el.scrollTop = el.scrollHeight;
  const est = $('#k-doca-estado'); if (est) est.textContent = d.trabalhando ? 'RAMI · PENSANDO' : d.agentes ? 'RAMI · ' + d.agentes.toUpperCase() : d.online === false ? 'RAMI · FORA DO AR' : 'RAMI · OUVINDO';
  const mod = $('#k-doca-modelo');
  if (mod) { try { const chip = hmChipModeloRotulo(); poe(mod, chip.html); mod.setAttribute('aria-label', chip.ariaLabel); } catch (e) { } }
}

/* ---------- a cada desenho ---------- */
export function syncCasca(r = route()) {
  montarCasca();
  const info = K98_ROTAS[r] || K98_ROTAS.hoje;
  const raiz = document.documentElement;
  raiz.dataset.k98Rota = r;
  const app = $('.app');
  if (app) app.classList.toggle('solo', SEM_DOCA.has(r));
  for (const a of document.querySelectorAll('#k-icons .dico')) {
    const on = a.dataset.r === r;
    a.classList.toggle('on', on);
    if (on) a.setAttribute('aria-current', 'page'); else a.removeAttribute('aria-current');
  }
  const atual = ABAS.includes(r) ? r : 'mais';
  for (const a of document.querySelectorAll('#estela-nav .mtab')) {
    const on = a.dataset.r === atual;
    a.classList.toggle('on', on);
    if (on) a.setAttribute('aria-current', 'page'); else a.removeAttribute('aria-current');
  }
  const ta = $('#k-task-atual'); poe(ta, `${icoRota(r, 16)}<span>${info.arq}</span>`);
  const tr = $('#k-task-rami'); if (tr) tr.hidden = r === 'hermes';
  const mb = $('#k-mbar-t'); if (mb) mb.textContent = r === 'hermes' ? 'RAMI.SYS · conversa' : `工房 · ${info.nome}`;
  const bar = $('#k-mbar'); if (bar) bar.classList.toggle('rami', r === 'hermes');
  const mr = $('#k-mrami');
  if (mr) {
    mr.hidden = r === 'hermes';
    poe(mr, `${rami('neutra', 32, 'bob', 'Rami')}<span class="grow t1">RAMI&gt; ${esc(ramiFala(r))}</span>${px('left', 16, 'px-dir')}`);
  }
  if (!SEM_DOCA.has(r)) docaTela(r);
  botaoDoca();
}
