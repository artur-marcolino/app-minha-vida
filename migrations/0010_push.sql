-- Inscrições Web Push dos aparelhos do dono, vinculadas à sessão (sessions.hash).
-- O id é o SHA-256 em hex do endpoint (chave curta e única por aparelho).
CREATE TABLE IF NOT EXISTS push_subs (
  id              TEXT PRIMARY KEY,
  session_hash    TEXT NOT NULL,
  endpoint        TEXT NOT NULL,
  p256dh          TEXT NOT NULL,
  auth            TEXT NOT NULL,
  expiration_time INTEGER,
  created         INTEGER NOT NULL,
  updated         INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS push_subs_session ON push_subs (session_hash);
CREATE INDEX IF NOT EXISTS push_subs_updated ON push_subs (updated);

-- Controle de entrega por execução (run_id) e aparelho (sub_id), com claim atômico e retentativa limitada.
CREATE TABLE IF NOT EXISTS push_deliveries (
  run_id      TEXT NOT NULL,
  sub_id      TEXT NOT NULL,
  status      TEXT NOT NULL,
  attempts    INTEGER NOT NULL DEFAULT 0,
  claimed_at  INTEGER NOT NULL DEFAULT 0,
  next_try    INTEGER NOT NULL DEFAULT 0,
  last_status INTEGER,
  updated     INTEGER NOT NULL,
  PRIMARY KEY (run_id, sub_id)
);
CREATE INDEX IF NOT EXISTS push_deliveries_sub ON push_deliveries (sub_id);
CREATE INDEX IF NOT EXISTS push_deliveries_retry ON push_deliveries (status, next_try);
CREATE INDEX IF NOT EXISTS push_deliveries_updated ON push_deliveries (updated);

-- Acelera a busca do cron pelas execuções concluídas recentes.
CREATE INDEX IF NOT EXISTS hermes_runs_status_fim ON hermes_runs (status, fim);
