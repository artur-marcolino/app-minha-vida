-- Número de versão em cada documento: quem grava diz em qual versão se baseou, e o servidor
-- recusa (409) se outro aparelho ou a sincronização do banco gravou antes. Assim nada se perde.
ALTER TABLE docs ADD COLUMN rev INTEGER NOT NULL DEFAULT 1;

-- Pequenos valores do servidor: trava e horário da última sincronização do banco.
CREATE TABLE IF NOT EXISTS kv (
  k  TEXT PRIMARY KEY,
  v  TEXT,
  at INTEGER NOT NULL DEFAULT 0
);
