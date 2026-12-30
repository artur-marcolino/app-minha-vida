-- Oficina noturna: cada proposta, a chance de aprovação que foi prevista, a resposta dele, o resultado medido e a volta. É o que o quadro e o placar vão ler.
-- Só acrescenta tabelas novas: nenhuma tabela existente muda, e a versão anterior do servidor funciona com este banco.
-- As travas ficam no banco, para valer seja qual for o programa que escreva: uma por noite, previsão que não se reescreve, nada no ar sem o "sim" e nada apagado.
CREATE TABLE IF NOT EXISTS oficina_rodadas (
  id         TEXT PRIMARY KEY,   -- noite, modo e hora
  noite      TEXT NOT NULL,      -- AAAA-MM-DD
  modo       TEXT NOT NULL CHECK (modo IN ('ensaio', 'noite')),
  em         INTEGER NOT NULL,
  regras     TEXT NOT NULL,      -- marca de servidor/oficina/regras.mjs que valia
  fontes     TEXT NOT NULL,      -- JSON: o que leu, quando e o que não conseguiu ler
  candidatas INTEGER NOT NULL,
  custo      REAL NOT NULL DEFAULT 0, -- US$ equivalentes gastos com IA nesta rodada; no ensaio é sempre 0
  motivo     TEXT NOT NULL DEFAULT '' -- por que nada foi escolhido
);
CREATE TABLE IF NOT EXISTS oficina_propostas (
  id         TEXT PRIMARY KEY,
  rodada     TEXT NOT NULL REFERENCES oficina_rodadas (id),
  noite      TEXT NOT NULL,
  modo       TEXT NOT NULL CHECK (modo IN ('ensaio', 'noite')),
  chave      TEXT NOT NULL,      -- o assunto: a mesma ideia em outra noite tem a mesma chave
  tipo       TEXT NOT NULL,      -- conserto, serviço, consumo...: é por tipo que a chance aprende
  titulo     TEXT NOT NULL,
  origem     TEXT NOT NULL,      -- JSON: fonte, prova em números, desde quando
  ganho      TEXT NOT NULL,      -- JSON: medida, antes, esperado, unidade
  risco      TEXT NOT NULL,
  volta      TEXT NOT NULL,      -- como desfazer
  prova      TEXT NOT NULL,      -- como se confere
  plano      TEXT NOT NULL,      -- JSON: ações e arquivos
  classe     TEXT NOT NULL CHECK (classe IN ('sozinha', 'ok', 'nunca')),
  motivos    TEXT NOT NULL,      -- JSON
  regras     TEXT NOT NULL,
  chance     REAL NOT NULL CHECK (chance > 0 AND chance < 1), -- de ele aprovar, prevista ANTES da resposta
  custo      REAL,
  posicao    INTEGER NOT NULL,
  escolhida  INTEGER NOT NULL DEFAULT 0 CHECK (escolhida IN (0, 1)),
  criada     INTEGER NOT NULL,
  resposta   TEXT CHECK (resposta IN ('aprovada', 'recusada', 'depois')),
  respondida INTEGER,
  frase      TEXT,               -- o que ele disse, para conferir depois
  aplicada   INTEGER,
  mudanca    TEXT,               -- commit que foi ao ar
  resultado  REAL,               -- na mesma medida de ganho
  medido     INTEGER,
  como       TEXT,               -- como foi medido
  desfeita   INTEGER,
  desfeita_porque TEXT,
  CHECK (NOT (escolhida = 1 AND classe = 'nunca'))
);
CREATE UNIQUE INDEX IF NOT EXISTS oficina_uma_por_noite ON oficina_propostas (noite, modo) WHERE escolhida = 1;
CREATE INDEX IF NOT EXISTS oficina_propostas_chave ON oficina_propostas (chave, criada);
-- O botão: a última linha é o estado. Sem linha nenhuma, a noite não roda.
CREATE TABLE IF NOT EXISTS oficina_chave (n INTEGER PRIMARY KEY AUTOINCREMENT, em INTEGER NOT NULL, ligada INTEGER NOT NULL CHECK (ligada IN (0, 1)), quem TEXT NOT NULL);

CREATE TRIGGER IF NOT EXISTS oficina_previsao_fixa BEFORE UPDATE OF id, rodada, noite, modo, chave, tipo, titulo, origem, ganho, risco, volta, prova, plano, classe, motivos, regras, chance, custo, posicao, escolhida, criada ON oficina_propostas
BEGIN SELECT RAISE(ABORT, 'a proposta e a previsão não se reescrevem'); END;
CREATE TRIGGER IF NOT EXISTS oficina_resposta_fixa BEFORE UPDATE OF resposta, respondida, frase ON oficina_propostas WHEN OLD.resposta IN ('aprovada', 'recusada')
BEGIN SELECT RAISE(ABORT, 'ele já respondeu esta'); END;
CREATE TRIGGER IF NOT EXISTS oficina_so_com_ok BEFORE UPDATE OF aplicada ON oficina_propostas WHEN NEW.aplicada IS NOT NULL AND (OLD.resposta IS NOT 'aprovada' OR OLD.classe = 'nunca')
BEGIN SELECT RAISE(ABORT, 'sem o OK dele nada vai ao ar'); END;
CREATE TRIGGER IF NOT EXISTS oficina_mede_o_que_foi BEFORE UPDATE OF resultado, medido, desfeita ON oficina_propostas WHEN OLD.aplicada IS NULL
BEGIN SELECT RAISE(ABORT, 'não foi ao ar: não há resultado nem volta'); END;
CREATE TRIGGER IF NOT EXISTS oficina_nasce_limpa BEFORE INSERT ON oficina_propostas WHEN NEW.resposta IS NOT NULL OR NEW.aplicada IS NOT NULL OR NEW.resultado IS NOT NULL OR NEW.desfeita IS NOT NULL
BEGIN SELECT RAISE(ABORT, 'proposta nova nasce sem resposta e sem resultado'); END;
-- INSERT OR REPLACE apaga a linha antiga sem passar pelo gatilho de DELETE; por isso a troca é barrada na entrada.
CREATE TRIGGER IF NOT EXISTS oficina_nao_troca BEFORE INSERT ON oficina_propostas WHEN EXISTS (SELECT 1 FROM oficina_propostas WHERE id = NEW.id OR (NEW.escolhida = 1 AND escolhida = 1 AND noite = NEW.noite AND modo = NEW.modo))
BEGIN SELECT RAISE(ABORT, 'já existe: uma por noite, e a história não se troca'); END;
CREATE TRIGGER IF NOT EXISTS oficina_nao_apaga BEFORE DELETE ON oficina_propostas
BEGIN SELECT RAISE(ABORT, 'a história da oficina não se apaga'); END;
