-- Mudanças que o Hermes fez nos dados do app, com o antes e o depois (para mostrar no app e poder desfazer).
-- Ficam as 500 mais recentes.
CREATE TABLE IF NOT EXISTS agente_log (
  n        INTEGER PRIMARY KEY AUTOINCREMENT,
  at       INTEGER NOT NULL,
  mod      TEXT NOT NULL,
  item_id  TEXT NOT NULL,
  acao     TEXT NOT NULL,
  antes    TEXT,
  depois   TEXT,
  desfeito INTEGER NOT NULL DEFAULT 0
);
CREATE INDEX IF NOT EXISTS agente_log_at ON agente_log (at);
