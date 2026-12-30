// O que poupa voltas do emulador: o roteiro é lido antes de ligar qualquer coisa, e depois de uma falha só o pedaço dela roda de novo.
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { execFileSync, spawnSync } from 'node:child_process';
import { mkdtempSync, readFileSync, readdirSync, rmSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { fileURLToPath } from 'node:url';

const PASTA = fileURLToPath(new URL('../../ferramentas/roteiros/', import.meta.url)), BANCADA = readFileSync(join(PASTA, '../bancada.sh'), 'utf8');
const pasta = t => { const d = mkdtempSync(join(tmpdir(), 'roteiros-')); t.after(() => rmSync(d, { recursive: true, force: true })); return d; };
const conferir = (...a) => { const r = spawnSync('python3', ['-I', join(PASTA, 'conferir.py'), ...a], { encoding: 'utf8' }); return { saida: r.status, texto: r.stdout + r.stderr }; };

test('nenhum roteiro da pasta tem erro de escrita', () => {
  const l = readdirSync(PASTA).filter(f => f.endsWith('.py')); assert.ok(l.length > 15); assert.deepEqual(conferir(...l.map(f => join(PASTA, f))), { saida: 0, texto: '' });
});
test('os erros que já custaram voltas inteiras são ditos antes de ligar', t => {
  const d = pasta(t), casos = [
    ['nome que não existe', 'from comum import *\n@bloco\ndef um(): levantar_so_versao()\nfim()\n', /linha 3: «levantar_so_versao» não existe/],
    ['busca quebrada', "from novo_comum import *\nok(re.search('(', textos()[0]), 'acha')\nfim()\n", /linha 2: busca quebrada/],
    ['\\b fora de r"..."', "from novo_comum import *\nok(re.search('\\bum\\b', textos()[0]), 'acha')\nfim()\n", /linha 2: a busca tem \\b/],
    ['ok trocado no app novo', "from novo_comum import *\nok('a frase', achar('x'))\nfim()\n", /linha 2: ok\(\) com os argumentos trocados/],
    ['ok trocado no comum', "from comum import *\n@bloco\ndef um(): ok(tem('x'), 'a frase')\nfim()\n", /linha 3: ok\(\) com os argumentos trocados/],
    ['função criada depois do pedaço que a usa', 'from comum import *\n@bloco\ndef um(): ok("x", depois())\ndef depois(): return 1\nfim()\n', /«depois» só é criado na linha 4/],
    ['não é Python', 'from comum import *\ndef um(:\n', /linha 2: não é Python/],
  ];
  for (const [nome, texto, diz] of casos) { const f = join(d, 'r.py'); writeFileSync(f, texto); const r = conferir(f); assert.equal(r.saida, 1, nome); assert.match(r.texto, diz, nome); }
  writeFileSync(join(d, 'bom.py'), "from novo_comum import *\nBLOCOS = []\ndef bloco(f): BLOCOS.append(f); return f\n@bloco\ndef um():\n    ok(achar('x'), f'acha {depois()}')\ndef depois(): return 1\nfor b in BLOCOS: b()\nfim()\n");
  assert.deepEqual(conferir(join(d, 'bom.py')), { saida: 0, texto: '' }, 'aqui os pedaços só rodam no fim: usar o que vem depois é certo');
});
test('depois de uma falha, a bancada sabe que pedaço repetir, e quando não dá para saber', t => {
  const f = join(pasta(t), 's.txt'), funcoes = BANCADA.match(/^pedacos_ruins\(\) \{[\s\S]*?^mesmas\(\) \{[\s\S]*?null; \}/m)[0];
  const ruins = s => { writeFileSync(f, s); return execFileSync('bash', ['-c', funcoes + '\npedacos_ruins "$1"', '_', f], { encoding: 'utf8' }).trim(); };
  assert.equal(ruins('== preparar\nok    a\n== aprovar com toque duplo\nFALHA uma vez só  [2]\n      20 s\n== recusar\nok    c\nREPETIR\nok    sem quedas\n'), 'aprovar_com_toque_duplo\tpreparar,aprovar_com_toque_duplo');
  assert.equal(ruins('-- fila 12:00:01\nFALHA  presos 3 de 6\n-- anexos 12:00:09\nok     y\n--- rede\nTraceback (most recent call last):\n'), 'fila,rede\tfila,anexos,rede');
  assert.equal(ruins('FALHA  o app abre\n== a\nFALHA  b\nREPETIR\n'), '', 'falhou antes do primeiro pedaço: roda tudo');
  assert.equal(ruins('== a\nok     b\nREPETIR\nFALHA  nenhuma queda\n'), '', 'queda do app não é de um pedaço');
  const mesma = (a, b) => { writeFileSync(f, a); writeFileSync(f + '2', b); return spawnSync('bash', ['-o', 'pipefail', '-c', funcoes + '\nmesmas "$1" "$2"', '_', f, f + '2']).status === 0; };
  assert.ok(mesma('FALHA presos: 3 de 6  [x]\n', 'FALHA presos: 5 de 6  [y]\n')); assert.ok(!mesma('FALHA presos\n', 'FALHA outra coisa\n'));
  const a = ['o aviso some sozinho', 'noutra área: tocar abre a conversa', 'Aprovar no aviso de Alfa vale para Alfa', 'botão Recusar à vista', 'Recusar no aviso de Beta vale para Beta', '«Sem conexão» sai', 'desligado não avisa'].map(f => `FALHA ${f}  [1]\n`);
  assert.ok(mesma(a.join(''), [a[6], a[0], a[4], a[3]].join('')), 'várias falhas, com acento e em outra ordem');
  // começar pelo pedaço que falhou só compensa quando ele é bem mais curto que o caminho até ele
  const vale = (l, r) => { writeFileSync(f, l.map(([s, x]) => `${s}\t${x}\n`).join('')); return execFileSync('bash', ['-c', funcoes + '\npor_ele "$1" "$2"', '_', f, r], { encoding: 'utf8' }).trim(); };
  assert.equal(vale([[0, '-- a 12:00:00'], [100, '-- b 12:01:40'], [200, '-- c 12:03:20'], [230, 'FALHA x'], [240, 'REPETIR']], 'c'), 'sim', '40 s contra 240');
  assert.equal(vale([[0, '== a'], [15, '== b c'], [100, 'FALHA x'], [105, 'REPETIR']], 'b_c'), 'nao', '90 s contra 105');
  assert.equal(vale([[0, '== a'], [100, '== b'], [110, '== c'], [230, 'REPETIR']], 'b,c'), 'nao', 'os dois juntos passam da metade do caminho até o primeiro');
});
