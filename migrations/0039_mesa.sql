-- A Mesa (src/pecas.js): o que aparece nela, o que ele mudou com a mão e a arrumação de cada tamanho de tela.
-- Só acrescenta: a versão anterior do servidor continua funcionando com este banco. Para voltar: migrations/volta/0039_mesa.sql.
CREATE TABLE IF NOT EXISTS mesa_pecas (
  id          TEXT PRIMARY KEY,
  fonte       TEXT NOT NULL UNIQUE, -- de onde ela nasceu (agente:, ok:, duvida:, arq:, item:, resp:, mao:): a mesma coisa nunca vira duas peças
  tipo        TEXT NOT NULL,
  titulo      TEXT NOT NULL,
  resumo      TEXT NOT NULL DEFAULT '',
  conv        TEXT,                 -- o assunto em que ela mora; vazio = nenhum
  estado      TEXT NOT NULL CHECK (estado IN ('fazendo', 'esperando_ele', 'pronta', 'parou', 'nao_deu')),
  origem_tipo TEXT NOT NULL,        -- fala | agente | mao | rotina
  origem_id   TEXT NOT NULL,
  run_id      TEXT,                 -- a resposta em que nasceu: trocar a fala de assunto leva a peça junto
  aparelho    TEXT,
  conteudo    TEXT NOT NULL DEFAULT '{}',
  acoes       TEXT NOT NULL DEFAULT '[]',
  antes       TEXT,                 -- JSON: o conteúdo da versão anterior, para ele poder voltar
  edicao      TEXT,                 -- JSON: o que ele mudou com a mão. Nenhuma fonte escreve aqui
  guardada    INTEGER,              -- quando saiu da mesa; vazio = pode estar nela
  em          INTEGER NOT NULL,
  versao      INTEGER NOT NULL DEFAULT 1
);
CREATE INDEX IF NOT EXISTS mesa_pecas_em ON mesa_pecas (em);
CREATE INDEX IF NOT EXISTS mesa_pecas_run ON mesa_pecas (run_id);
CREATE TABLE IF NOT EXISTS mesa_telas (
  tela    TEXT PRIMARY KEY,         -- celular | pc | largo
  lugares TEXT NOT NULL DEFAULT '[]',
  vez     INTEGER NOT NULL DEFAULT 0,
  em      INTEGER NOT NULL
);
CREATE TABLE IF NOT EXISTS mesa_falas ( -- o que estava apontado quando ele falou: "refaz isso" devolve uma versão nova da mesma peça
  run_id TEXT PRIMARY KEY,
  pecas  TEXT NOT NULL,
  em     INTEGER NOT NULL
);
ALTER TABLE porta_falas ADD COLUMN mesa TEXT; -- JSON: o que ele apontou e fez com a mão, até a fala sair
