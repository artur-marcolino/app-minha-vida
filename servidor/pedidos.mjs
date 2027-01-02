// O plano grátis da Cloudflare deixa passar 100 mil pedidos por dia, contados da meia-noite UTC (21h de Brasília). Estourou, o endereço
// público responde 429 até a virada. Todo pedido que vem da porta de entrada passa por aqui: a conta é feita no notebook, por hora, rota e
// aparelho, e o dono é avisado antes. Só número: nada de id, texto ou endereço de quem pediu.
//   ver o dia:  node servidor/pedidos.mjs [AAAA-MM-DD]
import { mkdirSync, readFileSync, readdirSync, realpathSync, renameSync, rmSync, writeFileSync } from 'node:fs';
import { homedir } from 'node:os';
import { join } from 'node:path';
import { pathToFileURL } from 'node:url';
import { avisar } from '../src/avisos-app.js';

export const LIMITE = 100_000;
const AVISOS = [90, 70]; // por cento
const GUARDA = 35, MAX_ROTAS = 400, HORA = 3600e3;
const diaDe = t => new Date(t).toISOString().slice(0, 10);

/** /api/hermes/conversas/api_17_ab/execucoes → /api/hermes/conversas/:id/execucoes */
export function rotaDe(url) {
  const p = String(url || '/').split(/[?#]/)[0].split('/').slice(1, 7);
  return '/' + p.map((s, i) => (/^[a-z][a-z-]{0,23}$/.test(s) ? s : i === p.length - 1 && /\.[a-z0-9]{2,5}$/i.test(s) ? ':arquivo' : s && ':id')).join('/');
}
export function quemPede(ua) {
  const s = String(ua || '');
  return s.match(/^minha-vida\/[\d.]+[^ ]* \((celular|windows|linux)\)/)?.[1] || (/^hermes-/.test(s) ? 'agentes' : /^okhttp/.test(s) ? 'app antigo' : /^Mozilla/.test(s) ? 'navegador' : 'outro');
}

export function ligarPedidos(env, segredos, { dados, relogio = Date.now }) {
  const pasta = join(dados, 'pedidos'), limite = Number(segredos.MV_LIMITE_PEDIDOS) || LIMITE;
  mkdirSync(pasta, { recursive: true, mode: 0o700 });
  let dia = '', conta = {}, total = 0, mudou = false, rotas = new Set();
  const abrir = d => {
    dia = d; conta = {}; total = 0; mudou = false; rotas = new Set();
    try { conta = JSON.parse(readFileSync(join(pasta, d + '.json'), 'utf8')); } catch { }
    for (const h of Object.values(conta)) for (const [k, n] of Object.entries(h)) { total += n; rotas.add(k); }
  };
  const gravar = () => {
    if (!mudou) return;
    const f = join(pasta, dia + '.json'); // troca de uma vez: uma queda no meio não deixa arquivo pela metade
    writeFileSync(f + '.novo', JSON.stringify(conta), { mode: 0o600 }); renameSync(f + '.novo', f); mudou = false;
  };
  const virar = () => { const d = diaDe(relogio()); if (d !== dia) { if (dia) gravar(); abrir(d); for (const f of readdirSync(pasta)) if (f.slice(0, 10) < diaDe(relogio() - GUARDA * 864e5)) rmSync(join(pasta, f)); } };
  virar();
  /** Pedidos por minuto nesta hora e na anterior. */
  const ritmo = () => {
    const t = relogio(), h = new Date(t).getUTCHours(), soma = x => Object.values(conta[x] || {}).reduce((a, b) => a + b, 0);
    return (soma(h) + (h ? soma(h - 1) : 0)) / Math.max(1, (t % HORA) / 60e3 + (h ? 60 : 0));
  };
  env.pedidos = {
    get total() { return total; }, ritmo, gravar,
    contar(req) {
      try {
        virar();
        const h = new Date(relogio()).getUTCHours(); let k = `${quemPede(req.headers['user-agent'])} ${req.method} ${rotaDe(req.url)}`;
        if (!rotas.has(k)) { if (rotas.size >= MAX_ROTAS) k = 'outro GET /outras'; rotas.add(k); }
        (conta[h] ??= {})[k] = (conta[h][k] || 0) + 1; total++; mudou = true;
      } catch (e) { console.error('pedidos', e && e.message); } // contar nunca derruba um pedido
    },
    /** A cada minuto: guarda a conta e avisa. De 23h às 7h o aviso espera: ele não teria o que fazer dormindo. */
    async tocar() {
      virar(); gravar();
      const t = relogio(), aqui = new Date(t - 3 * HORA).getUTCHours(), p = AVISOS.find(x => total >= limite * x / 100);
      if (!p || aqui >= 23 || aqui < 7) return;
      const vira = Date.parse(dia) + 864e5, falta = (limite - total) / Math.max(ritmo(), .1), acaba = t + falta * 60e3;
      const hora = x => new Date(x - 3 * HORA).toISOString().slice(11, 16).replace(/^0/, '').replace(':', 'h').replace(/h00$/, 'h');
      await avisar(env, {
        id: `limite-${dia}-${p}`, titulo: 'Limite do endereço do app', ate: vira,
        texto: `Já foram ${Math.floor(100 * total / limite)}% dos pedidos que a Cloudflare deixa passar por dia. ${total >= limite ? 'O app pode ficar sem conexão até as 21h.' : acaba < vira ? `Neste ritmo, acaba perto das ${hora(acaba)}, e o app fica sem conexão até as 21h.` : 'Neste ritmo, dá até a virada, às 21h.'} Fechar o app no computador que você não está usando ajuda.`,
      }, t);
    },
  };
  return env.pedidos;
}

/** Soma por origem, por rota e por hora de Brasília. */
export function resumo(conta) {
  const r = { total: 0, quem: {}, rota: {}, hora: {} }, mais = (o, k, n) => { o[k] = (o[k] || 0) + n; };
  for (const [h, l] of Object.entries(conta)) for (const [k, n] of Object.entries(l)) {
    const [, quem, rota] = k.match(/^(.*?) ([A-Z]+ \/.*)$/); r.total += n; mais(r.quem, quem, n); mais(r.rota, rota, n); mais(r.hora, String((Number(h) + 21) % 24).padStart(2, '0') + 'h', n);
  }
  return r;
}
if (process.argv[1] && import.meta.url === pathToFileURL(realpathSync(process.argv[1])).href) {
  const dia = process.argv[2] || diaDe(Date.now()), f = join(process.env.MV_DADOS || join(homedir(), 'servidor/minha-vida/dados'), 'pedidos', dia + '.json');
  let c; try { c = JSON.parse(readFileSync(f, 'utf8')); } catch { console.error('Sem conta de', dia); process.exit(1); }
  const r = resumo(c), linhas = (o, n = 99) => Object.entries(o).sort((a, b) => b[1] - a[1]).slice(0, n).map(([k, v]) => `  ${String(v).padStart(7)}  ${k}`).join('\n');
  console.log(`Dia ${dia} (das 21h da véspera às 21h): ${r.total} de ${LIMITE} pedidos\nPor aparelho\n${linhas(r.quem)}\nPor rota\n${linhas(r.rota, 20)}\nPor hora\n${Object.entries(r.hora).map(([k, v]) => `  ${String(v).padStart(7)}  ${k}`).join('\n')}`);
}
