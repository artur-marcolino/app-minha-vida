// Trabalho do agente feito fora (GPT), pelo programa pedir-fora. O app o enxerga como uma execução do Hermes: /v1/runs/fora_<id> (src/hermes.js, hfetch).
// Roda numa unidade própria do sistema, na caixa de memória dos agentes: não divide o 1 GB deste servidor e não morre quando ele reinicia.
// Cada execução deixa na pasta: .pedido, .pid, .txt (o que o programa disse), .fim (código de saída) e .parar (mandaram parar). O estado se lê daí, então vale também depois de um reinício.
import { execFile, spawn } from 'node:child_process';
import { closeSync, existsSync, mkdirSync, openSync, readFileSync, readSync, rmSync, statSync, writeFileSync } from 'node:fs';
import { join } from 'node:path';

const VALIDO = /^fora_[a-z0-9]{6,30}$/, PRAZO = 2700, NASCENDO = 60e3, LETRAS = 40e3;
const ROTEIRO = 'echo $$ > "$1.novo"; mv "$1.novo" "$1.pid"; [ -e "$1.parar" ] || { "${@:2}" > "$1.txt" 2>&1; echo $? > "$1.fim"; }';
const NAO_DEU = { 2: ': a trava de dados pessoais parou o envio', 3: ': a cota dele também está no limite', 5: ': o teste não passou' };
export function ligarFora(env, { pasta, programa, unidade = true }) {
  if (!programa || !existsSync(programa)) return;
  const arq = (id, x) => join(pasta, id + x), ler = f => { try { return readFileSync(f, 'utf8'); } catch { return ''; } }, por = (id, x, t = '') => writeFileSync(arq(id, x), t, { mode: 0o600 });
  const comeco = f => { let d; try { d = openSync(f, 'r'); const b = Buffer.alloc(LETRAS); return b.toString('utf8', 0, readSync(d, b, 0, LETRAS, 0)).trim(); } catch { return ''; } finally { if (d !== undefined) closeSync(d); } };
  // o número pode ter sido reaproveitado por outro programa: só vale se a linha de comando ainda for a deste trabalho
  const pidVivo = id => { const pid = Number(ler(arq(id, '.pid'))); return pid > 1 && ler(`/proc/${pid}/cmdline`).includes(id) ? pid : 0; };
  const parar = id => { por(id, '.parar'); const pid = pidVivo(id); if (pid) try { process.kill(-pid, 'SIGTERM'); } catch { /* acabou agora */ } }; // a marca vem antes: se ele ainda não nasceu, nasce e sai
  env.fora = {
    preparar({ texto }) {
      mkdirSync(pasta, { recursive: true, mode: 0o700 });
      const id = 'fora_' + Date.now().toString(36) + Math.random().toString(36).slice(2, 6); por(id, '.pedido', texto); return id;
    },
    largar: id => rmSync(arq(id, '.pedido'), { force: true }),
    async comecar(id, { projeto, teste }) {
      const c = ['bash', '-c', ROTEIRO, 'fora', arq(id, ''), programa, 'codigo', '--com', 'gpt', '--projeto', projeto, '--teste', teste, '--prazo', String(PRAZO), '--pedido-arq', arq(id, '.pedido')];
      const foi = unidade
        ? await new Promise(r => execFile('systemd-run', ['--user', '--quiet', '--collect', '--expand-environment=no', '--unit=minha-vida-' + id, '--slice=agentes.slice', '-p', 'MemoryMax=3G', '-p', 'UMask=0077', '-p', `RuntimeMaxSec=${PRAZO + 900}`, '--', ...c], { timeout: 15e3 }, e => r(!e)))
        : await new Promise(r => { const p = spawn(c[0], c.slice(1), { detached: true, stdio: 'ignore' }); p.once('spawn', () => { p.unref(); r(true); }); p.once('error', () => r(false)); });
      for (let i = 0; foi && i < 200; i++) { if (ler(arq(id, '.pid')).trim()) return true; await new Promise(r => setTimeout(r, 50)); }
      parar(id); por(id, '.fim', '4'); por(id, '.txt', 'Não consegui abrir o programa que fala com o GPT.'); return false; // se nascer atrasado, vê a marca e sai
    },
    /** Responde como o Hermes responderia em /v1/runs/<id>[/stop]. */
    responder(caminho) {
      const [, id, acao] = caminho.match(/^\/v1\/runs\/([^/?]+)(?:\/(\w+))?/) || [];
      if (!VALIDO.test(id || '') || !existsSync(arq(id, '.pedido'))) return Response.json({ error: 'não achei' }, { status: 404 });
      if (acao === 'stop') { parar(id); return Response.json({ ok: true }); }
      if (acao) return Response.json({ error: 'não se aplica a trabalho feito fora' }, { status: 409 });
      const nasceu = existsSync(arq(id, '.pid')), pid = pidVivo(id), fim = ler(arq(id, '.fim')).trim(); // nesta ordem: quem morreu já deixou o .fim
      if (!fim && pid) return Response.json({ status: 'running' });
      if (!fim && existsSync(arq(id, '.parar'))) return Response.json({ status: 'cancelled' });
      if (!fim && !nasceu && Date.now() - statSync(arq(id, '.pedido')).mtimeMs < NASCENDO) return Response.json({ status: 'running' });
      const disse = comeco(arq(id, '.txt'));
      if (fim === '0') return Response.json({ status: 'completed', output: `Feito pelo GPT, porque a cota do Claude acabou. Falta o Claude ler o diff inteiro antes de entrar no projeto.\n\n${disse}` });
      return Response.json({ status: 'failed', error: fim ? `O GPT não entregou${NAO_DEU[fim] || ''}. Quando a cota do Claude voltar, peça para continuar.\n\n${disse.slice(0, 4000)}` : 'O trabalho do GPT foi interrompido no meio. Peça para continuar.' });
    },
  };
}
