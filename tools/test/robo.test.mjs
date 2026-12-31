// O robô de cada agente nasce no servidor pelas mesmas regras do elenco aprovado (tools/robos/elenco.js, cópia fiel do que o Artur aprovou em 29/12/2026).
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { createHash } from 'node:crypto';
import { readFileSync } from 'node:fs';
import { CORES, PISTAS, corNova, oficioDe } from '../../src/robo.js';

const arquivo = new URL('../robos/elenco.js', import.meta.url);
const m = {}; new Function('module', readFileSync(arquivo, 'utf8'))(m); const ROBO = m.exports;

test('o elenco guardado é o aprovado, sem um byte de diferença', () => {
  assert.equal(createHash('sha256').update(readFileSync(arquivo)).digest('hex'), '18f31e16b98911794f2475954151a82b56d9391357c7ab67406237f8afd65cac');
});

test('cabeça e cor saem iguais às do elenco, para pedidos de todo tipo e para 0 a 10 vivos', () => {
  assert.deepEqual(CORES, ROBO.ORDEM); assert.deepEqual(PISTAS.map(p => p[0]).sort(), ROBO.OFICIOS.filter(o => o !== 'chaleira').sort());
  const titulos = ['Consertar o lembrete', 'Pesquisar hotel', 'Planilha de gastos', 'Escrever o texto', 'Testar o app', 'Capa do álbum', 'Mandar e-mail', 'Oi', 'Conta de luz', 'Radar de vagas', 'Código do site', 'Orçamento da viagem', 'Ler o artigo', 'Vídeo da viagem', 'Progresso: aula 3', 'Ícone novo', 'Medição da rede', 'Aula de amanhã', 'Arrumar isso', 'Àcaro', ''];
  for (const t of titulos) for (const obj of ['', 'fazer uma pesquisa', 'nada']) for (let n = 0; n <= 10; n++) {
    const vivos = Array.from({ length: n }, (_, i) => ({ cor: ROBO.ORDEM[(i * 3) % 8] })), id = 'api_' + t + n, r = ROBO.nasce({ id, titulo: t, objetivo: obj }, vivos);
    assert.deepEqual([oficioDe(t, obj), corNova(id, vivos.map(v => v.cor))], [r.oficio, r.cor], `${t} | ${obj} | ${n}`);
  }
});
