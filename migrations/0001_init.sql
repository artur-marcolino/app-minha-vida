-- Dona do app (uma linha só) e os tokens do Google dela
CREATE TABLE IF NOT EXISTS owner (
  id INTEGER PRIMARY KEY CHECK (id = 1),
  email TEXT NOT NULL,
  name TEXT,
  created INTEGER,
  access_token TEXT,
  access_exp INTEGER,
  refresh_token TEXT,
  calendar INTEGER NOT NULL DEFAULT 0
);
-- Aparelhos conectados (guardamos só o hash do cookie)
CREATE TABLE IF NOT EXISTS sessions (
  hash TEXT PRIMARY KEY,
  created INTEGER NOT NULL,
  expires INTEGER NOT NULL,
  ua TEXT
);
-- Seus dados: um documento por módulo (notes, events, tasks, tx, bills, habits, bank, prefs)
CREATE TABLE IF NOT EXISTS docs (
  mod TEXT PRIMARY KEY,
  data TEXT NOT NULL,
  at INTEGER
);
