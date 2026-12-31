-- A direção do motor da oficina: em que ordem as ideias da noite são postas. Só a ordem: classe, limite, teto, crivo e proibição não passam por aqui.
-- Só acrescenta uma tabela: a versão anterior do servidor funciona com este banco. A última linha é a que vale; a história não se reescreve nem se apaga.
-- Quem muda é a Rami, enquanto responde a uma mensagem dele. O motor só lê (gaiola.sh). A conversa de um agente não serve, nem aquela em que ela ainda responde ao motor ou à notícia de um agente.
CREATE TABLE IF NOT EXISTS oficina_direcao (
  n       INTEGER PRIMARY KEY AUTOINCREMENT,
  em      INTEGER NOT NULL,
  direcao TEXT NOT NULL CHECK (direcao IN ('economia', 'problemas')),
  quem    TEXT NOT NULL,
  porque  TEXT NOT NULL CHECK (length(trim(porque)) >= 10),
  conv    TEXT,   -- a conversa e a mensagem dele que ela respondia quando mudou; vazias só na primeira linha
  run     TEXT,
  frase   TEXT    -- o que ele tinha escrito
);
-- a primeira linha é a decisão dele, por escrito, em 30/12/2026 às 9h45; entra antes da trava de baixo existir
INSERT INTO oficina_direcao (em, direcao, quem, porque, frase) SELECT 1798634700000, 'economia', 'Artur', 'Ao ligar o motor, o dono escolheu economia; procurar problemas fica para quando ele pedir.',
  '(a frase dele está no banco do notebook, onde esta migração já foi aplicada)'
  WHERE NOT EXISTS (SELECT 1 FROM oficina_direcao);

-- 12 horas: execução mais velha que isso ficou aberta por engano (a mesma folga de crivo.mjs)
CREATE TRIGGER IF NOT EXISTS oficina_direcao_so_dela BEFORE INSERT ON oficina_direcao WHEN NOT EXISTS (
  SELECT 1 FROM hermes_runs r JOIN hermes_conv c ON c.id = r.conv_id WHERE r.run_id = NEW.run AND r.conv_id = NEW.conv AND r.fim IS NULL AND r.created > NEW.em - 43200000 AND COALESCE(r.texto, '') <> '' AND r.texto NOT LIKE '[[app]]%'
    AND NOT EXISTS (SELECT 1 FROM hermes_trabalhos t WHERE t.conv_id = r.conv_id)
    AND NOT EXISTS (SELECT 1 FROM hermes_runs x WHERE x.conv_id = r.conv_id AND x.fim IS NULL AND x.created > NEW.em - 43200000 AND x.texto LIKE '[[app]]%'))
BEGIN SELECT RAISE(ABORT, 'a direção só muda pela Rami, enquanto ela responde a uma mensagem dele'); END;
-- INSERT OR REPLACE apagaria a linha antiga sem passar pelo gatilho de DELETE; e linha com data de antes esconderia a troca
CREATE TRIGGER IF NOT EXISTS oficina_direcao_nao_troca BEFORE INSERT ON oficina_direcao WHEN EXISTS (SELECT 1 FROM oficina_direcao WHERE n = NEW.n OR em > NEW.em)
BEGIN SELECT RAISE(ABORT, 'a história da direção não se reescreve'); END;
CREATE TRIGGER IF NOT EXISTS oficina_direcao_fixa BEFORE UPDATE ON oficina_direcao
BEGIN SELECT RAISE(ABORT, 'a história da direção não se reescreve'); END;
CREATE TRIGGER IF NOT EXISTS oficina_direcao_nao_apaga BEFORE DELETE ON oficina_direcao
BEGIN SELECT RAISE(ABORT, 'a história da direção não se apaga'); END;
