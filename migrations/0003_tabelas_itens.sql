-- Tabelas próprias para os três módulos que crescem indefinidamente: lançamentos (tx), cards (cards)
-- e histórico de revisões (hist). A tabela docs continua guardando o número de versão (rev) e o horário (at)
-- de cada módulo (além dos módulos pequenos); para tx, cards e hist, cada item mora em sua própria linha,
-- eliminando o teto de 2 MB por documento e evitando regravar tudo quando poucos itens mudam.

CREATE TABLE IF NOT EXISTS tx_items (
  id TEXT PRIMARY KEY,
  date TEXT NOT NULL DEFAULT '',
  imp TEXT,
  data TEXT NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_tx_date ON tx_items(date);
CREATE INDEX IF NOT EXISTS idx_tx_imp ON tx_items(imp);

CREATE TABLE IF NOT EXISTS card_items (
  id TEXT PRIMARY KEY,
  deck TEXT NOT NULL DEFAULT '',
  data TEXT NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_cards_deck ON card_items(deck);

CREATE TABLE IF NOT EXISTS hist_items (
  id TEXT PRIMARY KEY,
  data TEXT NOT NULL
);
