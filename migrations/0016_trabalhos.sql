-- Trabalhos que a Rami passou ao Hermes. Cada um é uma conversa própria (conv_id), ligada à de origem (pai).
CREATE TABLE IF NOT EXISTS hermes_trabalhos (
  conv_id   TEXT PRIMARY KEY,
  pai       TEXT NOT NULL,
  titulo    TEXT NOT NULL,
  pedido    TEXT NOT NULL,
  nivel     TEXT NOT NULL DEFAULT 'dificil',
  estado    TEXT NOT NULL DEFAULT 'fila',   -- fila | rodando | pronto | falhou | parado
  run_id    TEXT,
  criado    INTEGER NOT NULL,
  inicio    INTEGER,
  fim       INTEGER,
  resultado TEXT
);
CREATE INDEX IF NOT EXISTS hermes_trabalhos_pai ON hermes_trabalhos (pai, criado);
CREATE INDEX IF NOT EXISTS hermes_trabalhos_estado ON hermes_trabalhos (estado, criado);
