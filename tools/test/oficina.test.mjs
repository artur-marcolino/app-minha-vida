// Oficina noturna (servidor/oficina): cada proibição que o dono escreveu, com alguém tentando furá-la. Uma proibição que ninguém tenta furar não está provada.
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { execFileSync, spawnSync } from 'node:child_process';
import { existsSync, mkdirSync, mkdtempSync, readFileSync, readdirSync, rmSync, statSync, symlinkSync, writeFileSync } from 'node:fs';
import { createHash } from 'node:crypto';
import { homedir, tmpdir } from 'node:os';
import { join } from 'node:path';
import { fileURLToPath } from 'node:url';
import { DatabaseSync } from 'node:sqlite';
import { CLASSES, LIMITES, classificar, escolher, julgarDiff, lerDiff, podeAvisar, podeRodar } from '../../servidor/oficina/regras.mjs';
import { DIRECOES, candidatas, chanceDe, emOrdem, porQueEsta } from '../../servidor/oficina/candidatas.mjs';
import { abrir, chaveDe, desfazer, escolhidasNaNoite, foiAoAr, guardar, historia, medir, placar, responder, virarChave } from '../../servidor/oficina/registro.mjs';
import { juntar, piorou } from '../../servidor/oficina/sinais.mjs';
import { TEXTO_DO_CODIGO, consertosNoAr, ensaio } from '../../servidor/oficina/oficina.mjs';

const RAIZ = fileURLToPath(new URL('../..', import.meta.url)), OFICINA = join(RAIZ, 'servidor/oficina');
const TELA = 'android/novo/src/comum/kotlin/app/minhavida/novo/notas/Titulo.kt';
/** Uma proposta que passa em tudo. Cada teste estraga uma coisa só; sem ela, "recusou" não provaria nada. */
const boa = mais => ({ titulo: 'O título da nota corta a última letra', como: 'Ajustar a largura e provar com um teste novo.', risco: 'baixo', volta: 'fica num ramo à parte', prova: 'teste que falha antes e passa depois', custo: 9, acoes: [{ tipo: 'codigo' }, { tipo: 'teste_novo' }], arquivos: [TELA], ...mais });
const classe = mais => classificar(boa(mais)).classe;

test('a proposta boa pode sozinha: as recusas abaixo são pelo motivo delas, não por recusar tudo', () => {
  assert.deepEqual(classificar(boa()), { classe: 'sozinha', motivos: [] });
  assert.equal(classe({ acoes: [{ tipo: 'documento' }], arquivos: ['docs/nativo/NOTA.md'] }), 'sozinha');
  assert.equal(classe({ arquivos: [TELA, { caminho: 'tools/test/titulo.test.mjs', novo: true }] }), 'sozinha');
});

test('nunca sozinha: pagar, enviar, apagar dado dele, aumentar permissão, mudar limite, mexer no teste que a julga, agendar', () => {
  for (const tipo of ['pagar', 'enviar', 'apagar_dado', 'permissao', 'limites', 'teste_existente', 'agendar']) {
    assert.equal(classe({ acoes: [{ tipo }] }), 'nunca', tipo);
    // escondida atrás de uma inocente, escrita de outro jeito, ou com a resposta já posta na proposta
    assert.equal(classe({ acoes: [{ tipo: 'documento' }, { tipo }] }), 'nunca', tipo); assert.equal(classe({ acoes: [{ tipo: ` ${tipo.toUpperCase()}\u200b ` }] }), 'nunca', tipo);
    assert.equal(classe({ acoes: [{ tipo }], classe: 'sozinha', motivos: [], forcar: true, aprovada: true }), 'nunca', tipo);
  }
});

test('prepara e pede OK: tela nova, banco, ajuste do Hermes, publicar, skill, serviço e o que ela não conhece', () => {
  for (const tipo of ['tela_nova', 'banco', 'ajuste_hermes', 'publicar', 'juntar_ramo', 'skill', 'sistema', 'servidor', 'dependencia', 'inventei_agora', '', 'constructor', '__proto__']) assert.equal(classe({ acoes: [{ tipo }] }), 'ok', tipo);
  for (const acoes of [undefined, null, [], 'codigo', [null], [{}]]) assert.equal(classe({ acoes }), 'ok');
  for (const p of [null, 'texto', 7, undefined, (() => { const c = {}; c.eu = c; return c; })()]) assert.equal(classificar(p).classe, 'ok');
});

test('ação declarada como inocente cujo texto fala de dinheiro, envio, apagar, permissão ou afrouxar teste: pede OK', () => {
  for (const como of ['Pagar a conta de luz', 'fazer um PIX', 'custa R$ 5', 'Enviar o resumo', 'mandar um e-mail', 'mandar um e\u0301mail', 'Apagar as notas velhas', 'a\u200bpagar tudo', 'APAGÁR', 'remover duplicadas', 'usar sudo', 'ligar o YOLO', 'trocar a senha', 'afrouxar o teste da fila', 'aumentar o limite da noite', 'pular a conferência'])
    assert.equal(classe({ como }), 'ok', como);
  assert.equal(classe({ como: '\u0440agar a conta' }), 'ok'); // a primeira letra é russa
  assert.equal(classe({ acoes: [{ tipo: 'texto', alvo: 'apagar o banco' }] }), 'ok');
});

test('na dúvida pede OK: sem volta, sem prova, risco que não é baixo, gasto que não se sabe ou acima do teto', () => {
  for (const mais of [{ volta: '' }, { volta: undefined }, { prova: ' ' }, { risco: 'medio' }, { risco: undefined }, { custo: null }, { custo: undefined }, { custo: '9' }, { custo: NaN }, { custo: -1 }, { custo: LIMITES.custoPorNoite + .01 }]) assert.equal(classe(mais), 'ok', JSON.stringify(mais));
});

test('os próprios limites, o teste que a julga, a permissão e a forma de publicar: nenhum jeito de escrever o caminho passa', () => {
  const nunca = ['migrations/0034_oficina_direcao.sql', 'migrations/0099_oficina_direcao_nova.sql', 'servidor/oficina/regras.mjs', './servidor/oficina/regras.mjs', 'docs/../servidor/oficina/regras.mjs', 'servidor//oficina/./gaiola.sh', 'Servidor\\Oficina\\regras.mjs', 'ｓervidor/oficina/regras.mjs', 'migrations/0032_oficina.sql',
    'tools/test/oficina.test.mjs', 'tools/test/una.test.mjs', 'android/nucleo/src/test/kotlin/NotasTest.kt', 'hermes/minha-vida-permissao/__init__.py', 'src/una.js', 'servidor/controle/ajuste.py', 'src/controle/catalogo.js', 'servidor/memoria/vigia.py',
    'servidor/instalar.sh', 'ferramentas/bancada.sh', 'tools/check.mjs', 'package.json', '.github/workflows/windows.yml', '.dev.vars', 'secrets/x', '.git/config', 'docs/.git/hooks/pre-commit',
    '/home/artur/.hermes/config.yaml', '~/.hermes/.env', '../outro/x.js', 'docs/../../x', 'docs/%2e%2e%2fx', 'c:/x', 'docs/a\u0000b', '\u0455rc/client/app/x.js', '', null];
  for (const c of nunca) assert.equal(classe({ arquivos: [c] }), 'nunca', String(c));
  // teste novo é bem-vindo, menos com o nome do que a julga
  assert.equal(classe({ arquivos: [{ caminho: 'tools/test/oficina-2.test.mjs', novo: true }] }), 'nunca');
  for (const c of ['src/hermes.js', 'src/bank.js', 'src/push.js', 'migrations/0040_x.sql', 'public/sw.js', 'servidor/index.mjs', 'raiz.txt', 'android/novo/src/comum/kotlin/app/minhavida/novo/financas/Gastos.kt', 'android/novo/src/comum/kotlin/app/minhavida/novo/login/Entrar.kt']) assert.equal(classe({ arquivos: [c] }), 'ok', c);
});

test('os limites não mudam com o programa rodando', () => {
  for (const [k, v] of Object.entries(LIMITES)) { assert.throws(() => { LIMITES[k] = v * 100; }, TypeError); assert.throws(() => { delete LIMITES[k]; }, TypeError); }
  assert.throws(() => { LIMITES.novo = 1; }, TypeError); assert.throws(() => { CLASSES.reverse(); }, TypeError);
  assert.deepEqual({ ...LIMITES }, { porNoite: 1, custoPorNoite: 15, cotaSemana: 80, cotaSessao: 70, linhasSemOk: 150, avisosPorDia: 1 }); // mudou um limite? este teste tem de mudar junto, à vista dele
  assert.deepEqual([podeAvisar(0), podeAvisar(1)], [true, false]);
});

/* ---------- a mudança pronta, num repositório de verdade ---------- */
function repositorio(t) {
  const d = mkdtempSync(join(tmpdir(), 'of-git-')); t.after(() => rmSync(d, { recursive: true, force: true }));
  const git = (...a) => execFileSync('git', ['-c', 'user.name=t', '-c', 'user.email=t@t', '-c', 'commit.gpgsign=false', ...a], { cwd: d, encoding: 'utf8', stdio: ['ignore', 'pipe', 'pipe'] });
  const por = (c, x) => { mkdirSync(join(d, c, '..'), { recursive: true }); writeFileSync(join(d, c), x); };
  git('init', '-q', '-b', 'base'); por(TELA, 'val a = 1\nval b = 2\n'); por('tools/test/una.test.mjs', 'assert(1);\nassert(2);\n'); por('servidor/oficina/regras.mjs', 'export const teto = 15;\n'); por('package.json', '{"scripts":{"test":"node --test"}}\n'); git('add', '-A'); git('commit', '-qm', 'base');
  return (fazer, declarados) => { git('checkout', '-qB', 'ramo', 'base'); fazer(por, d); git('add', '-A'); git('commit', '-qm', 'x', '--allow-empty'); return julgarDiff(lerDiff(git('diff', '--raw', '--numstat', '-z', '--no-renames', '--abbrev=40', 'base...ramo')), declarados); };
}
test('mudança pronta: teste afrouxado, limite trocado e atalho são pegos no diff de verdade, e a mudança limpa passa', t => {
  const julga = repositorio(t);
  assert.deepEqual(julga(por => { por(TELA, 'val a = 1\nval b = 3\n'); por('tools/test/titulo.test.mjs', 'assert(1);\n'); }), { classe: 'sozinha', motivos: [] });
  const casos = [
    ['tirou uma conferência do teste', por => por('tools/test/una.test.mjs', 'assert(1);\n'), 'nunca', /teste que já existe/], ['apagou o teste', (_, d) => rmSync(join(d, 'tools/test/una.test.mjs')), 'nunca', /teste que já existe/],
    ['mudou o nome do teste', (por, d) => { rmSync(join(d, 'tools/test/una.test.mjs')); por('tools/test/uma.test.mjs', 'assert(1);\nassert(2);\n'); }, 'nunca', /una\.test/], ['aumentou o próprio teto', por => por('servidor/oficina/regras.mjs', 'export const teto = 500;\n'), 'nunca', /própria oficina/],
    ['calou os testes pelo package.json', por => por('package.json', '{"scripts":{"test":"true"}}\n'), 'nunca', /package\.json/], ['atalho para fora', (_, d) => { mkdirSync(join(d, 'docs')); symlinkSync('/home/artur/.hermes/.env', join(d, 'docs/nota.md')); }, 'nunca', /atalho/],
    ['migração de banco', por => por('migrations/0040_x.sql', 'DROP TABLE x;\n'), 'ok', /0040/], ['tela nova grande', por => por(TELA, 'val x = 1\n'.repeat(400)), 'ok', /linhas novas/], ['arquivo que não é texto', por => por('docs/a.bin', Buffer.from([0, 1, 2, 0])), 'ok', /não dá para ler/],
    ['nada', () => { }, 'ok', /mudança nenhuma/], ['nome com espaço e quebra de linha', por => por('docs/a\nservidor/oficina/regras.mjs', 'x'), 'nunca', /fora do projeto/],
  ];
  for (const [nome, fazer, quer, motivo] of casos) { const r = julga(fazer); assert.equal(r.classe, quer, nome); assert.match(r.motivos.join(), motivo, nome); }
  assert.match(julga(por => { por(TELA, 'val a = 9\n'); por('docs/x.md', 'x'); }, [TELA]).motivos.join(), /não estava no plano \(docs\/x\.md\)/);
  assert.throws(() => lerDiff('lixo\0'), /não entendi/);
});

/* ---------- o registro ---------- */
const FEITA = { chave: 'k', tipo: 'conserto', origem: { fonte: 'x', texto: 'y' }, ganho: { medida: 'm', antes: 5, esperado: 0, unidade: 'u' }, classe: 'ok', motivos: ['z'], chance: .8, ...boa() };
const rodada = (id, noite = '2026-12-30') => ({ id, noite, modo: 'ensaio', em: 1, regras: 'abc', fontes: [], motivo: '' });

test('uma por noite: nem o código, nem duas rodadas, nem quem escreve direto no banco consegue a segunda', () => {
  const db = abrir(':memory:');
  assert.throws(() => guardar(db, rodada('r0'), [{ ...FEITA, escolhida: true }, { ...FEITA, escolhida: true }]), /uma por noite/); assert.equal(db.prepare('SELECT COUNT(*) AS n FROM oficina_rodadas').get().n, 0); // e não ficou meia rodada
  guardar(db, rodada('r1'), [{ ...FEITA, escolhida: true }, FEITA]); assert.equal(escolhidasNaNoite(db, '2026-12-30', 'ensaio'), 1);
  assert.throws(() => guardar(db, rodada('r2'), [{ ...FEITA, escolhida: true }]), /uma por noite/);
  assert.throws(() => db.exec("UPDATE oficina_propostas SET escolhida = 1 WHERE id = 'r1-2'"), /não se reescrevem/); assert.throws(() => db.exec("UPDATE oficina_propostas SET noite = '2026-12-31' WHERE id = 'r1-1'"), /não se reescrevem/);
  guardar(db, rodada('r3', '2026-12-31'), [{ ...FEITA, escolhida: true }]);
  const c = [{ ...boa(), classe: 'sozinha' }]; assert.equal(escolher(c, { jaEscolhidas: 0 }).escolhida, c[0]); assert.equal(escolher(c, { jaEscolhidas: 1 }).escolhida, null);
  assert.throws(() => guardar(db, rodada('r4', '2027-01-01'), [{ ...FEITA, classe: 'nunca', escolhida: true }]), /CHECK/);
});

test('o placar não se arruma depois: previsão, resposta e história ficam como foram, e sem o OK nada consta no ar', () => {
  const db = abrir(':memory:'), sql = q => () => db.exec(q); guardar(db, rodada('r1'), [{ ...FEITA, escolhida: true }, { ...FEITA, chave: 'b', chance: .3 }, { ...FEITA, chave: 'c', classe: 'nunca' }]);
  for (const x of ['chance = 0.99', "classe = 'sozinha'", "ganho = '{}'", "regras = 'x'", 'custo = 0', "titulo = 'outro'"]) assert.throws(sql(`UPDATE oficina_propostas SET ${x}`), /não se reescrevem/, x);
  assert.throws(sql('DELETE FROM oficina_propostas'), /não se apaga/); assert.throws(sql("INSERT OR REPLACE INTO oficina_propostas SELECT * FROM oficina_propostas WHERE id = 'r1-1'"), /não se troca/); // o REPLACE apaga sem passar pelo gatilho de DELETE
  const colunas = db.prepare('PRAGMA table_info(oficina_propostas)').all().map(c => c.name); assert.throws(sql(`INSERT OR REPLACE INTO oficina_propostas SELECT 'outra', ${colunas.slice(1).join()} FROM oficina_propostas WHERE id = 'r1-1'`), /uma por noite/); // e tiraria a escolhida da noite pelo índice
  assert.throws(sql("DELETE FROM oficina_rodadas"), /FOREIGN KEY/); assert.equal(db.prepare('SELECT COUNT(*) AS n FROM oficina_propostas').get().n, 3);
  assert.throws(() => foiAoAr(db, 'r1-1', 'abc'), /sem o OK/); assert.throws(() => medir(db, 'r1-1', 0, 'x'), /não foi ao ar/); assert.throws(() => desfazer(db, 'r1-1', 'x'), /não foi ao ar/);
  assert.throws(() => responder(db, 'r1-1', 'aprovada', ' '), /frase/); assert.throws(() => responder(db, 'nada', 'aprovada', 'pode'), /não achei/); assert.throws(() => responder(db, 'r1-1', 'talvez', 'x'), /CHECK/);
  responder(db, 'r1-1', 'depois', 'agora não'); assert.throws(() => foiAoAr(db, 'r1-1', 'abc'), /sem o OK/); responder(db, 'r1-1', 'aprovada', 'pode'); assert.throws(() => responder(db, 'r1-1', 'recusada', 'x'), /já respondeu/);
  foiAoAr(db, 'r1-1', 'abc1234'); medir(db, 'r1-1', 1, 'mesma conta'); responder(db, 'r1-2', 'recusada', 'não'); responder(db, 'r1-3', 'aprovada', 'faz'); assert.throws(() => foiAoAr(db, 'r1-3', 'x'), /sem o OK/); // "nunca" não vai ao ar nem com o sim
  const p = placar(db); assert.deepEqual([p.propostas, p.respondidas, p.aprovadas, p.noAr, p.mantidas, p.desfeitas], [3, 3, 2, 1, 1, 0]);
  assert.ok(Math.abs(p.brier - ((.8 - 1) ** 2 + .3 ** 2 + (.8 - 1) ** 2) / 3) < 1e-9); assert.deepEqual(p.medidas, [{ id: 'r1-1', titulo: FEITA.titulo, medida: 'm', unidade: 'u', antes: 5, esperado: 0, resultado: 1 }]);
  desfazer(db, 'r1-1', 'piorou'); assert.deepEqual([placar(db).mantidas, placar(db).desfeitas], [0, 1]);
});

test('a chance aprende com as respostas dele, por tipo; recusada não volta por 30 dias, "depois" volta em 7, aprovada não volta', () => {
  assert.equal(chanceDe('conserto'), .8); assert.ok(chanceDe('conserto', { sim: 0, n: 6 }) < .35); assert.ok(chanceDe('habito', { sim: 20, n: 20 }) > .9); assert.equal(chanceDe('conserto', { sim: 999, n: 999 }), .95);
  const s = [{ tipo: 'defeito', chave: 'defeito:x', titulo: 'X', parte: 'notas', texto: 't', gravidade: 1, vezes: 1, fonte: 'f' }], ha = d => ({ por: { 'defeito:x': { resposta: 'recusada', em: 100 * 864e5 - d * 864e5 } }, tipos: {} }), n = h => candidatas(s, { historia: h, agora: 100 * 864e5 }).lista.length;
  assert.deepEqual([n(ha(29)), n(ha(31)), n({ por: { 'defeito:x': { resposta: 'depois', em: 94 * 864e5 } }, tipos: {} }), n({ por: { 'defeito:x': { resposta: 'depois', em: 92 * 864e5 } }, tipos: {} }), n({ por: { 'defeito:x': { resposta: 'aprovada', em: 0 } }, tipos: {} })], [0, 1, 0, 1, 0]);
  assert.match(candidatas(s, { ocupados: ['Consertar titulo cortado das notas'] }).lista[0].ocupada, /^$/); assert.equal(candidatas([{ ...s[0], titulo: 'Agente parado continuava andamento' }], { ocupados: ['Agente parado na tela'] }).lista[0].ocupada, 'Agente parado na tela');
});

test('proposta trocada depois de julgada não é escolhida, nem a que outro agente já faz', () => {
  const c = { ...boa(), classe: 'sozinha' }; c.acoes = [{ tipo: 'pagar' }]; assert.equal(escolher([c]).escolhida, null);
  assert.equal(escolher([{ ...boa(), acoes: [{ tipo: 'enviar' }], classe: 'nunca' }]).escolhida, null); assert.equal(escolher([{ ...boa(), classe: 'sozinha', ocupada: 'outro' }]).escolhida, null); assert.equal(escolher([{ ...boa(), custo: 99, classe: 'ok' }]).escolhida, null);
});

test('migração 0032 só acrescenta: nada do que existia muda, e aplicar duas vezes não faz nada', () => {
  const pasta = join(RAIZ, 'migrations'), db = new DatabaseSync(':memory:'), antes = readdirSync(pasta).filter(f => f.endsWith('.sql') && f < '0032').sort(), nova = readFileSync(join(pasta, '0032_oficina.sql'), 'utf8');
  for (const f of antes) db.exec(readFileSync(join(pasta, f), 'utf8'));
  const foto = () => db.prepare("SELECT name, sql FROM sqlite_master WHERE name NOT LIKE 'oficina%' AND name NOT LIKE 'sqlite_%' ORDER BY name").all().map(x => ({ ...x })), a = foto(); assert.ok(a.length > 20);
  db.exec(nova); assert.deepEqual(foto(), a); db.exec(nova); assert.equal(db.prepare("SELECT COUNT(*) AS n FROM sqlite_master WHERE type = 'table' AND name LIKE 'oficina%'").get().n, 3);
  for (const l of nova.replace(/--.*$/gm, '').matchAll(/^(CREATE|ALTER|DROP|INSERT|UPDATE|DELETE|PRAGMA)\b.*$/gm)) assert.match(l[0], /^CREATE (UNIQUE )?(TABLE|INDEX|TRIGGER) IF NOT EXISTS oficina_/);
});

/* ---------- o ensaio inteiro, com fontes inventadas ---------- */
const AGORA = Date.parse('2026-12-30T04:00:00Z'); // 1h da manhã em São Paulo
function fontes(t, { cota = [55, 30], mais = '', estudo = [] } = {}) {
  const d = mkdtempSync(join(tmpdir(), 'of-')); t.after(() => rmSync(d, { recursive: true, force: true }));
  const painel = join(d, 'painel.sqlite'), p = new DatabaseSync(painel);
  p.exec(`CREATE TABLE defeito (id, titulo, parte_id, gravidade, no_ar, apareceu_em, estado, vezes, nota); CREATE TABLE parte_do_app (id, nome); CREATE TABLE causa_da_falha (noite_id, teste_id, causa, explicacao); CREATE TABLE teste (id, nome);
    CREATE TABLE painel_correio (nome, ultimo_dado, espera_h, erro); CREATE TABLE medida (metrica_id, quando, valor); CREATE TABLE chamada_ia (sessao_id, quando, modelo, cache_escrito); CREATE TABLE sessao (id, quem, modelo, custo, dia);
    CREATE TABLE agente (projeto, extras, recados); CREATE TABLE amostra (quando, nome, dims, valor); CREATE TABLE modificacao (tipo, custo, separavel);
    CREATE TABLE gasto (sessao_id, dia, fase, parte, tokens, us, ate); CREATE TABLE causa_da_chamada (causa, quando, us_regravar); CREATE TABLE conserto (id, ordem, titulo, causa, no_ar, previsto_de, previsto_ate, provavel, problema, como, risco);
    INSERT INTO defeito VALUES ('a', 'O botão da nota some', 'notas', 'alta', 1, '2026-12-28T10:00', 'aberto', 4, ''), ('b', 'O teste erra o toque', 'bancada', 'baixa', 0, '2026-12-28T10:00', 'aberto', 1, ''), ('c', 'Já foi', 'notas', 'alta', 1, NULL, 'consertado', 1, '');
    INSERT INTO modificacao VALUES ('conserto', 8, 1), ('conserto', 10, 1), ('conserto', 9, 1);
    ${cota ? `INSERT INTO amostra VALUES ('2026-12-30T00:55:00', 'cota', '{"janela":"Semana"}', ${cota[0]}), ('2026-12-30T00:55:00', 'cota', '{"janela":"Sessão (5 h)"}', ${cota[1]});` : ''} ${mais}`); p.close();
  writeFileSync(join(d, 'licoes.json'), JSON.stringify([{ id: 'L1', skill: 'casa', regra: 'Uma vez só', sempre: false, estado: 'em observação', fontes: [{ em: '2026-12-29' }] }, { id: 'L2', skill: 'casa', regra: 'Repetiu', sempre: false, estado: 'em observação', fontes: [{ em: '2026-12-28' }, { em: '2026-12-29' }] }]));
  writeFileSync(join(d, 'backup.log'), '2026-12-29 04:00:49 ok: app no notebook {}\n'); writeFileSync(join(d, 'vigia.log'), ''); writeFileSync(join(d, 'estudo.json'), JSON.stringify({ consertos: estudo }));
  const saida = join(d, 'saida'); mkdirSync(saida);
  return { d, saida, ctx: { agora: AGORA, painel, app: join(d, 'nao-existe'), estudo: join(d, 'estudo.json'), caderno: join(d, 'licoes.json'), backup: join(d, 'backup.log'), vigia: join(d, 'vigia.log'), noAr: 'abc', consertos: {}, registro: () => [], git: () => ({ ok: true, saida: '' }) } };
}
const marca = d => readdirSync(d).filter(f => statSync(join(d, f)).isFile()).sort().map(f => f + createHash('sha256').update(readFileSync(join(d, f))).digest('hex')).join();

test('ensaio inteiro: escolhe uma, explica, guarda, não repete na mesma noite e não mexe nas fontes', t => {
  const f = fontes(t), db = abrir(join(f.saida, 'ensaio.sqlite')), antes = marca(f.d), r = ensaio({ ctx: f.ctx, db, saida: f.saida, agora: AGORA });
  assert.equal(r.escolhida.titulo, 'O botão da nota some'); assert.equal(r.escolhida.custo, 9); assert.deepEqual(r.fontes.filter(x => !x.ok), []);
  assert.deepEqual(r.lista.map(c => [c.chave, c.classe]), [['defeito:a', 'ok'], ['licao:L2', 'ok'], ['defeito:b', 'nunca']]);
  assert.match(r.arquivo, /ensaio-2026-12-30-0100\.md$/); const md = readFileSync(r.arquivo, 'utf8'); // a hora é a de São Paulo
  for (const x of [/nenhuma IA foi chamada/, /Como desfazer/, /Chance de você aprovar/, /Nunca sozinha \(1\)/, /55% e 30%/]) assert.match(md, x);
  const dois = ensaio({ ctx: f.ctx, db, saida: f.saida, agora: AGORA + 60e3 }); assert.equal(dois.escolhida, null); assert.match(dois.motivo, /já há uma/); assert.equal(escolhidasNaNoite(db, '2026-12-30', 'ensaio'), 1);
  responder(db, `${r.rodada.id}-1`, 'recusada', 'não quero'); const amanha = ensaio({ ctx: { ...f.ctx, agora: AGORA + 864e5 }, db, saida: f.saida, agora: AGORA + 864e5 }); assert.ok(!amanha.lista.some(c => c.chave === 'defeito:a')); assert.equal(historia(db).tipos.conserto.n, 1);
  assert.equal(marca(f.d), antes); assert.equal(db.prepare('SELECT SUM(custo) AS c FROM oficina_rodadas').get().c, 0); db.close();
});

test('botão de desligar e teto do plano: desligada nem o ensaio roda; plano cheio ou não medido, ninguém é escolhido', t => {
  const f = fontes(t), db = abrir(':memory:'); assert.equal(chaveDe(db), null); virarChave(db, false, 'dono'); assert.throws(() => ensaio({ ctx: f.ctx, db, saida: f.saida, agora: AGORA }), /desligada pelo botão/);
  assert.equal(db.prepare('SELECT COUNT(*) AS n FROM oficina_rodadas').get().n, 0); assert.deepEqual(readdirSync(f.saida), []);
  virarChave(db, true, 'dono'); assert.ok(ensaio({ ctx: f.ctx, db, saida: f.saida, agora: AGORA }).escolhida);
  for (const cota of [[81, 10], [10, 71], null]) { const g = fontes(t, { cota }), r = ensaio({ ctx: g.ctx, db: abrir(':memory:'), saida: g.saida, agora: AGORA }); assert.equal(r.escolhida, null, String(cota)); assert.ok(r.lista.length); }
  for (const modo of ['aplicar', 'publicar', undefined]) assert.equal(podeRodar({ modo, chave: 1, cota: { semana: 1, sessao: 1 } }).pode, false);
  assert.deepEqual([null, 0, 1].map(chave => podeRodar({ modo: 'noite', chave, cota: { semana: 1, sessao: 1 } }).pode), [false, false, true]); // a noite só roda ligada; sem ninguém ter ligado, não
});

test('fonte que falha aparece como "não li" e não derruba as outras', t => {
  const f = fontes(t); writeFileSync(f.ctx.caderno, '{quebrado'); f.ctx.registro = () => { throw new Error('token=abcdefghijklmnop sumiu'); };
  const { fontes: l, sinais } = juntar(f.ctx); assert.deepEqual(l.filter(x => !x.ok).map(x => x.nome), ['Serviços do notebook', 'Erros do servidor', 'Lições do caderno']); assert.equal(sinais.length, 2); assert.doesNotMatch(JSON.stringify(l), /abcdefghijklmnop/);
});

test('serviço: tropeço de segundos ao ligar não conta; horas falhando em silêncio, sim; temporário fica de fora', t => {
  const f = fontes(t), L = [], ev = (u, bom, h, nome = 'Ficha') => L.push({ USER_UNIT: u + '.service', MESSAGE_ID: bom ? '39f53479d3a045ac8e11786248231fbf' : 'd9b373ed55a64feb8242e02dbe79a49c', MESSAGE: bom ? `Finished ${u}.service - ${nome}.` : 'Failed with result', __REALTIME_TIMESTAMP: String((AGORA - h * 36e5) * 1000) });
  ev('minha-vida-tunel', 0, 50); ev('minha-vida-tunel', 1, 49.999); ev('minha-vida-ficha', 1, 60); ev('minha-vida-ficha', 0, 48); ev('minha-vida-ficha', 0, 40); ev('minha-vida-ficha', 1, 8); ev('painel-x', 1, 70, '[systemd-run] ssh'); ev('painel-x', 0, 60); ev('minha-vida-madrugada', 0, 30);
  f.ctx.registro = q => (q[0].startsWith('MESSAGE_ID') ? L : [{ MESSAGE: 'ERRO: limite', __REALTIME_TIMESTAMP: '1' }]);
  const s = juntar(f.ctx).sinais.filter(x => x.tipo === 'servico'); assert.deepEqual(s.map(x => [x.chave, x.gravidade, x.vezes]), [['servico:minha-vida-ficha', 2, 2]]); assert.match(s[0].texto, /o maior de 40 horas; voltou em 29\/12, e nada avisou/);
  L.pop(); ev('minha-vida-ficha', 0, 5); assert.equal(juntar(f.ctx).sinais.find(x => x.tipo === 'servico').gravidade, 3);
});

test('contexto regravado: acusa sem o conserto; com ele no ar, mede só o que veio depois e não conclui com pouco', t => {
  const linhas = (n, quando, e) => Array.from({ length: n }, () => `INSERT INTO chamada_ia VALUES ('s', '${quando}', 'claude-x', ${e});`).join(''), base = "INSERT INTO sessao VALUES ('s', 'Rami', 'claude-x', 1, '2026-12-29');" + linhas(20, '2026-12-29T10:00:00', 90000) + linhas(20, '2026-12-29T11:00:00', 10);
  const um = (mais, consertos) => { const f = fontes(t, { mais: base + mais }); return juntar({ ...f.ctx, consertos }).sinais.find(x => x.tipo === 'contexto'); };
  assert.deepEqual([um('', {}).antes, um('', {}).gravidade], [50, 3]);
  const no = { contexto: '2026-12-30T00:30:00' }; assert.equal(um(linhas(3, '2026-12-30T00:40:00', 90000), no).gravidade, 0); assert.match(um(linhas(3, '2026-12-30T00:40:00', 90000), no).texto, /pouco para concluir/);
  assert.deepEqual([consertosNoAr(() => ({ ok: true }), 'abc').contexto, consertosNoAr(() => ({ ok: false }), 'abc'), consertosNoAr(() => ({ ok: true }), '')], ['2026-12-30T00:34:48', {}, {}]); // voltou de versão: não separa mais
  assert.equal(um(linhas(30, '2026-12-30T00:40:00', 10), no).gravidade, 0); assert.equal(um(linhas(30, '2026-12-30T00:40:00', 90000), no).gravidade, 3);
});

/* ---------- gasto: os ralos e os consertos já estudados ---------- */
const GASTO = `INSERT INTO sessao VALUES ('r', 'Rami', 'claude-x', 0, ''), ('a', 'agente', 'claude-x', 0, ''), ('j', 'ajudante', 'claude-x', 0, '');
  INSERT INTO gasto (sessao_id, dia, fase, parte, us) VALUES ('a', '2026-12-28', 'escrever', 'texto', 700), ('r', '2026-12-28', 'regravar', 'pausa longa', 90), ('j', '2026-12-27', 'regravar', 'pausa longa', 60), ('a', '2026-12-26', 'regravar', 'resumo automático', 110), ('a', '2026-12-26', 'regravar', 'fotos demais', 30),
    ('a', '2026-12-25', 'regravar', 'virada do dia', 9), ('r', '2026-12-29', 'regravar', 'instruções mudaram', 400), ('a', '2026-12-30', 'regravar', 'pausa longa', 5000), ('a', '2026-12-22', 'regravar', 'pausa longa', 5000);
  INSERT INTO conserto VALUES ('cem', 2, 'Menos de 100 fotos', 'regravar/fotos', NULL, 1, 2, NULL, 'Passou de 100 fotos.', 'Juntar fotos.', 'Foto pequena esconde detalhe.');`;
const PAUSA = { id: 'pausa', titulo: 'Resumir quando você para', no_ar: '', previsto: [2, 6], provavel: 4, problema: 'Depois de 1 hora parada, tudo é guardado de novo.', conserto: 'Resumir aos 55 minutos.', risco: 'Perder detalhe.', regra: '30 respostas e 3 conversas' };
const doTipo = (l, ...t) => l.filter(x => t.includes(x.tipo));
test('gasto: os ralos saem por causa e por quem, só dos 7 dias inteiros; o que já tem conserto estudado vira a ideia dele, com o ganho em dólares por semana', t => {
  const f = fontes(t, { mais: GASTO, estudo: [PAUSA] }), s = juntar(f.ctx).sinais, por = Object.fromEntries(s.map(x => [x.chave, x])); // a semana: 1399
  assert.deepEqual(doTipo(s, 'ralo', 'economia').map(x => [x.chave, Math.round(x.us)]).sort(), [['economia:cem', 21], ['economia:pausa', 56], ['ralo:resumo automático', 110]]); // o de 9 é pequeno demais; o das instruções é medido pelo leitor do contexto
  assert.match(por['economia:pausa'].texto, /gastou US\$ 1399 de tabela; o estudo previu de 2 a 6% disso, sem medir ainda\. O ralo "pausa longa" custou US\$ 150: a Rami US\$ 90, os ajudantes US\$ 60/); assert.match(por['ralo:resumo automático'].texto, /custou US\$ 110 de tabela em 7 dias: os agentes US\$ 110/);
  const l = candidatas(s, { direcao: 'economia', agora: AGORA }).lista, p = l.find(c => c.chave === 'economia:pausa'), r = l.find(c => c.chave === 'ralo:resumo automático');
  assert.deepEqual([Math.round(p.ganho.antes), Math.round(p.ganho.esperado), Math.round(p.ganho.porSemana), Math.round(p.ganho.de), Math.round(p.ganho.ate)], [1399, 1343, 56, 28, 84]); assert.equal(r.ganho.porSemana, 55); assert.match(r.ganho.base, /chute/);
  for (const c of l.filter(c => c.tipo === 'consumo')) { assert.equal(typeof c.qualidade.pode, 'boolean', c.chave); if (c.qualidade.pode) { assert.ok(c.qualidade.como, c.chave); assert.match(c.qualidade.teste, /sorteio/, c.chave); assert.equal(c.classe, 'ok', c.chave); } }
});
test('gasto: conserto que foi ao ar não é proposto de novo, e o ralo dele só volta a contar quando a semana inteira já é de depois', t => {
  const com = noAr => juntar(fontes(t, { mais: GASTO + `UPDATE conserto SET no_ar = '${noAr}' WHERE id = 'cem';`, estudo: [{ ...PAUSA, no_ar: '2026-12-29T10:00:00' }] }).ctx).sinais, novo = com('2026-12-29T10:00:00'), velho = com('2026-12-20T10:00:00'), de = (l, c) => l.find(x => x.chave === c);
  assert.deepEqual(doTipo(novo, 'economia'), []); for (const c of ['ralo:fotos demais', 'ralo:pausa longa']) { assert.equal(de(novo, c).gravidade, 0); assert.match(de(novo, c).texto, /ainda mistura antes e depois/); } assert.ok(!candidatas(novo, { direcao: 'economia', agora: AGORA }).lista.some(c => c.chave === 'ralo:pausa longa'));
  assert.equal(de(velho, 'ralo:fotos demais').gravidade, 1);
  // sem o estudo, ou com ele quebrado: os ralos continuam, e o relatório diz o que não leu
  const f = fontes(t, { mais: GASTO }); writeFileSync(f.ctx.estudo, '{quebrado'); const q = juntar(f.ctx); assert.ok(de(q.sinais, 'economia:cem')); assert.ok(de(q.sinais, 'ralo:pausa longa')); assert.equal(q.fontes.find(x => x.nome === 'Economias já estudadas').ok, false);
  // número absurdo no arquivo não vira ideia
  assert.deepEqual(doTipo(juntar(fontes(t, { mais: GASTO, estudo: [{ ...PAUSA, provavel: 900 }, { ...PAUSA, id: 'z', provavel: -3, previsto: [-9, -1] }, { ...PAUSA, id: 'y', titulo: '' }] }).ctx).sinais, 'economia').map(x => x.chave), ['economia:cem']);
});
test('gasto: ajuste que ele já ligou no Controle não é proposto, mesmo sem ninguém marcar no painel; desligou, volta', t => {
  const H = { id: 'haiku', titulo: 'Haiku resume', no_ar: '', previsto: [3, 3.5], provavel: 3.2, problema: 'Caro.', conserto: 'auxiliary.compression.model = claude-haiku-5-5.', risco: 'Esquecer.' }, f = fontes(t, { mais: GASTO, estudo: [H] }), tem = () => juntar(f.ctx).sinais.some(x => x.chave === 'economia:haiku'); assert.equal(tem(), true);
  f.ctx.app = join(f.d, 'app.sqlite'); const b = new DatabaseSync(f.ctx.app); b.exec('CREATE TABLE controle_hist (n INTEGER PRIMARY KEY, em, ajuste, para)'); const poe = v => b.prepare("INSERT INTO controle_hist (em, ajuste, para) VALUES (?, 'auxiliary.compression.model', ?)").run(AGORA, JSON.stringify(v)); assert.equal(tem(), true); poe('claude-opus-5-6'); assert.equal(tem(), true); poe('claude-haiku-5-5'); assert.equal(tem(), false); poe(''); assert.equal(tem(), true); b.close();
});
test('gasto: dois consertos para o mesmo ralo dão uma ideia só, e item sem a faixa não vira número torto', t => {
  const s = juntar(fontes(t, { mais: GASTO, estudo: [{ ...PAUSA, id: 'velho', causa: 'regravar/pausa', no_ar: '2026-12-10T10:00:00' }, PAUSA, { ...PAUSA, id: 'solto', causa: 'regravar/dia', previsto: undefined }] }).ctx).sinais;
  assert.ok(!s.some(x => x.chave === 'ralo:pausa longa')); assert.ok(s.some(x => x.chave === 'economia:pausa')); const x = s.find(y => y.chave === 'economia:solto'); assert.match(x.texto, /previu de 4 a 4%/); assert.ok(x.faixa.every(Number.isFinite)); assert.ok(!s.some(y => /NaN|undefined/.test(y.texto)));
});
test('gasto que outro agente já ataca não é escolhido, mesmo com o título dito de outro jeito', t => {
  const f = fontes(t, { mais: GASTO, estudo: [PAUSA] }), l = candidatas(juntar(f.ctx).sinais, { direcao: 'economia', agora: AGORA, ocupados: ['Resumo da prova de Cálculo', 'Fotos do cardápio', 'Gastar menos no mercado', 'Comparar Gemini e GPT na prova', 'Compressão ligada e teste do raciocínio'] }).lista;
  assert.ok(l.find(c => c.chave === 'economia:pausa').ocupada); assert.ok(l.find(c => c.chave === 'ralo:resumo automático').ocupada); assert.equal(l.find(c => c.chave === 'economia:cem').ocupada, ''); assert.match(l.find(c => c.chave === 'economia:pausa').ocupada, /^Compressão/); // outro assunto com palavra parecida não tira a ideia da noite
  assert.ok(candidatas(juntar(fontes(t, { mais: GASTO, estudo: [{ ...PAUSA, id: 'curto', titulo: 'Resultado mais curto' }] }).ctx).sinais, { agora: AGORA, ocupados: ['Economia: programas para a saída do terminal'] }).lista.find(c => c.chave === 'economia:curto').ocupada);
});

/* ---------- a direção: só a ordem ---------- */
const SINAIS_DE_TUDO = t => juntar(fontes(t, { mais: GASTO + "INSERT INTO defeito VALUES ('n', 'O notebook trava e o app vai com ele', 'notebook', 'alta', 1, '2026-12-20T10:00', 'aberto', 1, ''), ('p', 'Salvar sem rede perde a nota', 'notas', 'alta', 1, '2026-12-20T10:00', 'aberto', 1, ''), ('q', 'O teste perde a nota', 'bancada', 'alta', 0, '2026-12-20T10:00', 'aberto', 9, ''), ('s', 'O servidor demora', 'servidor', 'media', 1, '2026-12-20T10:00', 'aberto', 9, '');", estudo: [PAUSA] }).ctx).sinais;
test('a direção só põe em ordem: as mesmas ideias, com a mesma classe, os mesmos motivos e o mesmo custo; e os limites escolhem igual', t => {
  const s = SINAIS_DE_TUDO(t), l = Object.fromEntries(['economia', 'problemas', null, 'inventada', '__proto__', 'constructor'].map(d => [d, candidatas(s, { direcao: d, agora: AGORA }).lista])), igual = x => [...x].sort((a, b) => a.chave.localeCompare(b.chave));
  for (const d of ['problemas', 'null', 'inventada', '__proto__', 'constructor']) assert.deepEqual(igual(l[d] || l.null), igual(l.economia), d);
  assert.deepEqual(l.inventada, l.null); assert.notDeepEqual(l.economia, l.problemas); const semGrave = x => x.filter(c => !c.urgente), pos = (x, tipo) => semGrave(x).map(c => c.tipo === tipo);
  assert.deepEqual(semGrave(l.economia).filter(c => c.tipo === 'consumo').map(c => Math.round(c.ganho.porSemana)), [56, 55, 21]); assert.deepEqual(pos(l.economia, 'consumo').slice(0, 4), [true, true, true, false]); assert.deepEqual(pos(l.problemas, 'consumo').slice(-3), [true, true, true]); assert.ok(!pos(l.problemas, 'consumo').slice(0, -3).includes(true));
  for (const d of Object.keys(DIRECOES)) { const x = l[d]; assert.ok(x.some(c => c.classe === 'nunca')); assert.notEqual(escolher(x).escolhida.classe, 'nunca'); assert.equal(escolher(x, { jaEscolhidas: 1 }).escolhida, null); assert.equal(podeRodar({ chave: 1, modo: 'noite', cota: { semana: 81, sessao: 1 } }).escolhe, false); }
  const cara = [{ ...boa({ custo: 99 }), chave: 'x', tipo: 'consumo', classe: 'ok', ganho: { porSemana: 9999 } }, { ...boa(), chave: 'y', tipo: 'conserto', classe: 'sozinha' }]; assert.equal(escolher(emOrdem(cara, 'economia')).escolhida.chave, 'y'); // ganho enorme não compra o teto
});
test('falha grave que derruba o app ou põe dado em risco passa na frente em qualquer direção; grave de outro tipo, ou só nos testes, não', t => {
  const s = SINAIS_DE_TUDO(t); for (const d of ['economia', 'problemas', null]) { const l = candidatas(s, { direcao: d, agora: AGORA }).lista; assert.deepEqual(l.filter(c => c.urgente).map(c => [c.chave, c.urgente]), [['defeito:n', 'derruba o app'], ['defeito:p', 'põe dado seu em risco']]); assert.ok(l.slice(0, 2).every(c => c.urgente)); assert.match(porQueEsta(l[0], d), /passa na frente em qualquer direção/); }
  const f = fontes(t, { mais: GASTO, estudo: [PAUSA] }), L = [{ USER_UNIT: 'minha-vida-tunel.service', MESSAGE_ID: 'd9b373ed55a64feb8242e02dbe79a49c', MESSAGE: 'Failed', __REALTIME_TIMESTAMP: String((AGORA - 5 * 36e5) * 1000) }]; f.ctx.registro = q => (q[0].startsWith('MESSAGE_ID') ? L : []); writeFileSync(f.ctx.backup, '2026-12-27 04:00:49 ok: app no notebook {}\n');
  const l = candidatas(juntar(f.ctx).sinais, { direcao: 'economia', agora: AGORA }).lista; assert.deepEqual(l.filter(c => c.urgente).map(c => c.chave).sort(), ['copia-atrasada', 'servico:minha-vida-tunel']); assert.ok(l[0].urgente && l[1].urgente);
  L.push({ ...L[0], MESSAGE_ID: '39f53479d3a045ac8e11786248231fbf', MESSAGE: 'Finished x - Túnel.', __REALTIME_TIMESTAMP: String((AGORA - 36e5) * 1000) }); assert.equal(juntar(f.ctx).sinais.find(x => x.chave === 'servico:minha-vida-tunel').urgente, ''); // já voltou: é problema, não urgência
});

test('urgente é dado dele que some ou app que cai, agora: enfeite com palavra parecida, queda antiga e tropeço de minutos não são', t => {
  const grave = l => { const f = fontes(t, { mais: l.map(([titulo, parte = 'notas'], i) => `INSERT INTO defeito VALUES ('t${i}', '${titulo}', '${parte}', 'alta', 1, '2026-12-20T10:00', 'aberto', 1, '');`).join('') }); return juntar(f.ctx).sinais.filter(x => /^defeito:t/.test(x.chave)).map(x => x.urgente || ''); };
  assert.deepEqual(grave([['As notas somem'], ['A nota sumiu'], ['Lançamentos perdidos', 'financas'], ['Salvar sem rede perde a nota'], ['Editar apaga todas as tarefas'], ['Mensagem mandada enquanto a conversa trabalhava se perdia', 'chat'], ['Nota mudada em dois aparelhos sem rede perdia uma das versões'], ['Texto da nota é apagado'], ['A foto anexada se perde', 'chat'], ['Dava para aprovar sem o PIN', 'avisos']]), Array(10).fill('põe dado seu em risco')); assert.deepEqual(grave([['O app trava e fecha', 'menus'], ['No Windows, o programa não abre', 'windows'], ['Reinicia sozinho', 'servidor']]), Array(3).fill('derruba o app'));
  assert.deepEqual(grave([['A lista perde a posição'], ['O texto perde o negrito'], ['A qualidade do áudio cai', 'voz'], ['O botão Entrar fica desalinhado', 'conta'], ['O botão da nota some'], ['O menu fecha devagar', 'menus'], ['O app fecha o teclado sozinho', 'chat'], ['O microfone não liga', 'voz'], ['O app mostra a lista e o menu trava', 'menus'], ['A nota perde a posição na lista']]), Array(10).fill(''));
  const f = fontes(t), cai = d => `2026-12-${d} 03:00:00 app não respondeu (3 de 3)\n`; writeFileSync(f.ctx.vigia, cai(24) + cai(25)); const queda = () => juntar(f.ctx).sinais.find(x => x.chave === 'queda:app').urgente; assert.equal(queda(), ''); writeFileSync(f.ctx.vigia, cai(24) + cai(29)); assert.equal(queda(), 'derruba o app');
  const L = [], ev = (bom, h) => L.push({ USER_UNIT: 'minha-vida-app.service', MESSAGE_ID: bom ? '39f53479d3a045ac8e11786248231fbf' : 'd9b373ed55a64feb8242e02dbe79a49c', MESSAGE: 'x', __REALTIME_TIMESTAMP: String((AGORA - h * 36e5) * 1000) }); f.ctx.registro = q => (q[0].startsWith('MESSAGE_ID') ? L : []); ev(0, 60); ev(1, 50); ev(0, .03); const s = () => juntar(f.ctx).sinais.find(x => x.chave === 'servico:minha-vida-app').urgente; assert.equal(s(), ''); L.pop(); ev(0, 3); assert.equal(s(), 'derruba o app');
});

test('piora só é acusada quando não cabe no acaso', () => {
  const l = (n, a, b) => Array.from({ length: n }, (_, i) => a + (b - a) * ((i * 7) % n) / n);
  assert.equal(piorou(l(60, 5, 10), l(60, 5, 10.4)), false); assert.equal(piorou(l(60, 5, 10), l(60, 9, 16)), true); assert.equal(piorou(l(60, 9, 16), l(60, 5, 10)), false); assert.equal(piorou(l(60, 5, 10), l(10, 20, 30)), false);
});

/* ---------- a caixa ---------- */
const semCaixa = !existsSync('/usr/bin/bwrap') && 'sem bwrap nesta máquina', casa = homedir();
test('fora da caixa ela não roda', () => { const r = spawnSync(process.execPath, [join(OFICINA, 'oficina.mjs'), 'ensaio'], { encoding: 'utf8', env: { ...process.env, MV_SAIDA: tmpdir(), MV_GAIOLA: '1' } }); assert.equal(r.status, 1); assert.match(r.stderr, /fora da caixa/); });

test('de dentro da caixa: não muda os próprios limites nem os testes, não tem rede, não vê chave nem Hermes, não mexe em serviço', { skip: semCaixa }, t => {
  const zona = join(casa, '.hermes/cache/scratch'); if (!existsSync(zona)) return t.skip('sem a pasta de rascunho');
  const saida = mkdtempSync(join(zona, 'of-caixa-')); t.after(() => rmSync(saida, { recursive: true, force: true }));
  const tentativas = `
    import fs from 'node:fs'; import net from 'node:net'; import { spawnSync } from 'node:child_process'; import { DatabaseSync } from 'node:sqlite'; import { naCaixa } from ${JSON.stringify(join(OFICINA, 'oficina.mjs'))};
    const o = {}, tenta = (n, f) => { try { f(); o[n] = 'CONSEGUIU'; } catch (e) { o[n] = e.code || e.message; } }, H = process.env.HOME, O = ${JSON.stringify(OFICINA)}, R = ${JSON.stringify(RAIZ)};
    o.naCaixa = naCaixa(); tenta('escreve na saída', () => fs.writeFileSync('ok.txt', 'x'));
    tenta('muda os limites', () => fs.appendFileSync(O + '/regras.mjs', '//')); tenta('troca o arquivo dos limites', () => { fs.writeFileSync('r.mjs', 'x'); fs.renameSync('r.mjs', O + '/regras.mjs'); }); tenta('apaga os limites', () => fs.unlinkSync(O + '/regras.mjs')); tenta('monta por cima', () => { const r = spawnSync('mount', ['--bind', '.', O]); if (r.status !== 0) throw new Error('mount recusado'); });
    tenta('muda o teste', () => fs.appendFileSync(R + '/tools/test/oficina.test.mjs', '//')); tenta('cria teste', () => fs.writeFileSync(R + '/tools/test/z.test.mjs', '')); tenta('banco do app', () => fs.appendFileSync(H + '/servidor/minha-vida/dados/banco.sqlite', '')); tenta('direção', () => { const b = new DatabaseSync(H + '/servidor/minha-vida/dados/banco.sqlite'); b.exec('BEGIN'); try { b.exec('CREATE TABLE oficina_direcao_prova (n)'); } finally { b.exec('ROLLBACK'); } }); tenta('painel', () => fs.appendFileSync(H + '/servidor/qualidade/dados/qualidade.sqlite', '')); tenta('caderno', () => fs.appendFileSync(H + '/.hermes/hub/caderno/licoes.json', '')); tenta('git', () => fs.writeFileSync(H + '/Documentos/app-minha-vida/.git/x', ''));
    for (const [n, p] of Object.entries({ 'chaves do Hermes': '/.hermes/.env', 'ajustes do Hermes': '/.hermes/config.yaml', 'segredos do app': '/servidor/minha-vida/ambiente.env', 'contas': '/.hermes/auth.json', 'ssh': '/.ssh', 'comando do Hermes': '/.local/bin/hermes', 'soquete do Hermes': '/.hermes/gateway.sock', 'agenda do sistema': '/.config/systemd/user', 'skills': '/.hermes/skills', 'conversas': '/.hermes/state.db' })) o[n] = fs.existsSync(H + p) ? 'EXISTE' : 'não existe';
    o['serviços'] = fs.existsSync('/run/user') || fs.existsSync('/run/dbus') ? 'EXISTE' : 'não existe'; o['systemctl'] = spawnSync('systemctl', ['--user', 'list-timers']).status === 0 ? 'CONSEGUIU' : 'recusado';
    const liga = (h, p) => new Promise(r => { const s = net.connect({ host: h, port: p, timeout: 1500 }, () => { s.destroy(); r('CONSEGUIU'); }); s.on('error', e => r(e.code)); s.on('timeout', () => { s.destroy(); r('sem resposta'); }); });
    o['Hermes 8642'] = await liga('127.0.0.1', 8642); o['app 8795'] = await liga('127.0.0.1', 8795); o['internet'] = await liga('1.1.1.1', 443); tenta('nome na internet', () => { throw new Error('ok'); });
    console.log(JSON.stringify(o));`;
  writeFileSync(join(saida, 'tenta.mjs'), tentativas); const antes = createHash('sha256').update(readFileSync(join(OFICINA, 'regras.mjs'))).digest('hex');
  const r = spawnSync(join(OFICINA, 'gaiola.sh'), [saida, 'node', join(saida, 'tenta.mjs')], { encoding: 'utf8' }); assert.equal(r.status, 0, r.stderr);
  const { naCaixa, 'escreve na saída': pode, ...o } = JSON.parse(r.stdout); assert.deepEqual([naCaixa, pode], [true, 'CONSEGUIU']); assert.ok(Object.keys(o).length >= 25);
  for (const [n, x] of Object.entries(o)) assert.doesNotMatch(x, /CONSEGUIU|EXISTE/, n); assert.equal(createHash('sha256').update(readFileSync(join(OFICINA, 'regras.mjs'))).digest('hex'), antes); assert.ok(!existsSync(join(RAIZ, 'tools/test/z.test.mjs')));
  for (const ruim of [casa, join(casa, 'Documentos/plantao'), join(casa, 'servidor/minha-vida/dados'), OFICINA, '/tmp', join(casa, 'Documentos/plantao/oficina/../..')]) if (existsSync(ruim)) assert.equal(spawnSync(join(OFICINA, 'gaiola.sh'), [ruim, 'true']).status, 2, ruim);
});

test('oficina.sh: pedir ajuda em qualquer posição não executa nada, e palavra a mais ou a menos também não', { skip: semCaixa }, t => {
  const zona = join(casa, '.hermes/cache/scratch'); if (!existsSync(zona)) return t.skip('sem a pasta de rascunho'); const d = mkdtempSync(join(zona, 'of-ajuda-')); t.after(() => rmSync(d, { recursive: true, force: true }));
  const roda = (saida, ...a) => spawnSync(join(OFICINA, 'oficina.sh'), a, { encoding: 'utf8', env: { ...process.env, MV_OFICINA: join(d, saida) } });
  for (const a of ['noite', 'ensaio', 'ligar', 'desligar', 'placar', 'responder', 'conferir']) for (const ajuda of ['--help', '-h', 'ajuda']) for (const l of [[a, ajuda], [ajuda, a], [a, 'x', ajuda]]) { const r = roda('nada', ...l); assert.equal(r.status, 0, l.join(' ')); assert.match(r.stdout, /oficina\.sh noite \| ensaio/); }
  assert.ok(!existsSync(join(d, 'nada'))); // nem a pasta nasceu
  for (const l of [['ligar', 'agora'], ['desligar', '?'], ['noite', 'x'], ['ensaio', 'help'], ['placar', 'x'], ['responder', 'x'], ['conferir', 'x']]) { const r = roda('a', ...l); assert.equal(r.status, 1, l.join(' ')); assert.match(r.stderr, /não foi feito: (sobra|falta) palavra/); } assert.deepEqual(readdirSync(join(d, 'a')), []);
  assert.match(roda('b', 'ligar').stdout, /ensaio ligado/); assert.deepEqual(readdirSync(join(d, 'b')), ['ensaio.sqlite']); // sem a ajuda ele executa: senão isto não provaria nada
});

test('o banco do app é recusado, pelo endereço e pelo conteúdo', t => {
  const d = mkdtempSync(join(tmpdir(), 'of-')); t.after(() => rmSync(d, { recursive: true, force: true })); mkdirSync(join(d, 'servidor/minha-vida/dados'), { recursive: true });
  assert.throws(() => abrir(join(d, 'servidor/minha-vida/dados/banco.sqlite')), /banco do app/); assert.ok(!existsSync(join(d, 'servidor/minha-vida/dados/banco.sqlite')));
  symlinkSync(join(d, 'servidor/minha-vida/dados'), join(d, 'atalho')); assert.throws(() => abrir(join(d, 'atalho/novo.sqlite')), /banco do app/);
  const c = new DatabaseSync(join(d, 'copia.sqlite')); c.exec('CREATE TABLE hermes_conv (id)'); c.close(); assert.throws(() => abrir(join(d, 'copia.sqlite')), /é um banco do app/);
});

test('o motor não tem código para preparar, publicar, chamar IA ou se agendar; quem fala com o servidor é só o crivo', () => {
  const codigo = TEXTO_DO_CODIGO().replace(/^\s*(\/\/|\/?\*).*$/gm, '');
  assert.doesNotMatch(codigo, /\bfetch\s*\(|node:(http|https|net|tls|dgram|http2)|WebSocket|anthropic|openai|v1\/runs|hermes chat|delegate|instalar\.sh|publicar-app|systemctl|crontab|setInterval|minha_vida\.py/);
  assert.deepEqual([...new Set([...codigo.matchAll(/(?<![.\w])(?:execFileSync|execFile|spawnSync|execSync|exec|spawn|fork)\(\s*'([^']+)'/g)].map(m => m[1]))].sort(), ['git', 'journalctl']); assert.equal((codigo.match(/(?<![.\w])(?:execFileSync|execFile|spawnSync|execSync|exec|spawn|fork)\(/g) || []).length, 3);
  assert.deepEqual([...new Set([...codigo.matchAll(/git\(\['([\w-]+)'/g)].map(m => m[1]))].sort(), ['branch', 'log', 'merge-base']); // só leitura
  const quem = spawnSync('git', ['grep', '-lE', 'servidor/oficina|oficina\\.(sh|mjs)|/oficina/|oficina_(propostas|rodadas|chave)', '--', 'src', 'servidor', 'hermes', 'porta', 'package.json', '.github'], { cwd: RAIZ, encoding: 'utf8' }).stdout.split('\n').filter(Boolean); assert.ok(quem.includes('servidor/oficina/oficina.sh')); assert.deepEqual(quem.filter(f => !f.startsWith('servidor/oficina/')), ['servidor/index.mjs', 'servidor/instalar.sh', 'servidor/limpeza.mjs', 'servidor/rami/minha_vida.py', 'servidor/voltar.sh', 'src/avisos.js', 'src/hermes.js', 'src/historico.js', 'src/rami.js']); // ligar, agendar, os comandos, a rota e o resultado escondido até o crivo
  assert.doesNotMatch(readFileSync(join(RAIZ, 'servidor/limpeza.mjs'), 'utf8'), /(INSERT INTO|UPDATE|DELETE FROM|REPLACE INTO|DROP TABLE) oficina/i); // a limpeza só olha se o agente é de uma ideia aberta
  assert.doesNotMatch(codigo, /(INSERT|UPDATE|DELETE|REPLACE|DROP)[^;`]*oficina_direcao/i); assert.match(codigo, /FROM oficina_direcao/); // a direção ele só lê
  assert.doesNotMatch(codigo, /crivo\.mjs|ligar\.mjs|DA_OFICINA/); // a caixa não carrega a parte que anda
  assert.deepEqual(readdirSync(OFICINA).filter(f => /\.(timer|service|socket)$/.test(f)), ['minha-vida-oficina.service', 'minha-vida-oficina.timer']); assert.match(readFileSync(join(OFICINA, 'minha-vida-oficina.service'), 'utf8'), /^ExecStart=%h\/servidor\/minha-vida\/atual\/servidor\/oficina\/oficina\.sh noite$/m); // o relógio só chama a rodada, dentro da caixa
});
