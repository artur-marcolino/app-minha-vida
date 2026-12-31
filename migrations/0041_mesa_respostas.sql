-- A Mesa (src/pecas.js): a resposta inteira de cada fala. Antes ela só tinha o pedaço que o carteiro usa (hermes_runs.trecho, com o meio cortado).
-- Só acrescenta: a versão anterior do servidor continua funcionando com este banco. Para voltar: migrations/volta/0041_mesa_respostas.sql.
CREATE TABLE IF NOT EXISTS mesa_respostas (
  run_id TEXT PRIMARY KEY,
  texto  TEXT,                 -- até 12.000 letras, sem segredos. Vazio = é de antes desta versão e não foi achada no histórico
  em     INTEGER NOT NULL      -- apagada em 7 dias, ou com a conversa
);
