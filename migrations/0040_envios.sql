-- A mensagem que ele mandou tem nome (src/envios.js): o aparelho repete até ter resposta, e a repetida não vira outra.
-- Só acrescenta: a versão anterior do servidor continua funcionando com este banco. Para voltar: migrations/volta/0040_envios.sql.
CREATE TABLE IF NOT EXISTS envios (
  id     TEXT PRIMARY KEY,     -- escolhido pelo aparelho
  em     INTEGER NOT NULL,     -- apagado em 90 dias; não guarda o texto
  estado TEXT NOT NULL CHECK (estado IN ('novo', 'indo', 'recebida', 'desistiu')), -- indo = pode ter chegado ao Hermes, e o aceite não voltou
  conv   TEXT,                 -- a conversa que nasceu com ela, ou em que entrou
  run_id TEXT,                 -- a execução que começou, ou a que ela orientou
  meio   INTEGER NOT NULL DEFAULT 0 -- entrou no meio de uma resposta
);
CREATE INDEX IF NOT EXISTS envios_em ON envios (em);
CREATE TABLE IF NOT EXISTS hermes_pedidos ( -- pedido com chave: o corpo exato até o Hermes aceitar (com outro corpo ele recusa a repetição) e, depois, só a execução. Apagado em 7 dias
  chave  TEXT PRIMARY KEY,
  corpo  TEXT NOT NULL,
  em     INTEGER NOT NULL,
  run_id TEXT
);
