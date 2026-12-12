-- Conversas com o Hermes criadas pelo app. O histórico mesmo fica no Hermes (no computador);
-- aqui só a lista, para o app mostrar e para o servidor saber quais conversas são do app.
CREATE TABLE IF NOT EXISTS hermes_conv (
  id      TEXT PRIMARY KEY,
  title   TEXT NOT NULL,
  created INTEGER NOT NULL,
  updated INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS hermes_conv_updated ON hermes_conv (updated);

-- Execuções (cada mensagem enviada): para conferir que a execução é de uma conversa do app
-- e para o limite de mensagens por minuto e por dia. Apagadas depois de 7 dias.
CREATE TABLE IF NOT EXISTS hermes_runs (
  run_id  TEXT PRIMARY KEY,
  conv_id TEXT NOT NULL,
  created INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS hermes_runs_created ON hermes_runs (created);
