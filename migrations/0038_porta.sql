-- A porta única (src/porta.js): a fala que entra sem conversa, a que foi levada para outro assunto e o que as duas conversas precisam saber disso.
-- Só acrescenta: a versão anterior do servidor continua funcionando com este banco. Para voltar: migrations/volta/0038_porta.sql.
-- (0037 é da oficina, no ramo nativo-manha.)
CREATE TABLE IF NOT EXISTS porta_falas (
  id       TEXT PRIMARY KEY,   -- escolhido pelo aparelho: o mesmo envio duas vezes é uma fala só
  em       INTEGER NOT NULL,
  texto    TEXT NOT NULL,      -- apagado em 7 dias, como hermes_runs
  voz      INTEGER NOT NULL DEFAULT 0,
  aberta   TEXT,               -- a conversa que estava na tela
  estado   TEXT NOT NULL CHECK (estado IN ('decidindo', 'duvida', 'indo', 'levada', 'espera')),
  por      TEXT,               -- carteiro | ele | reserva
  opcoes   TEXT NOT NULL DEFAULT '[]',
  conv     TEXT,               -- o assunto em que ela está
  nova     INTEGER NOT NULL DEFAULT 0,
  run_id   TEXT,
  vai_para TEXT                -- em 'espera': para onde muda quando a resposta terminar
);
CREATE INDEX IF NOT EXISTS porta_falas_estado ON porta_falas (estado, em);
CREATE INDEX IF NOT EXISTS porta_falas_run ON porta_falas (run_id);
CREATE TABLE IF NOT EXISTS porta_levadas (
  run_id TEXT PRIMARY KEY,
  fala   TEXT NOT NULL,
  de     TEXT NOT NULL,        -- onde a resposta foi escrita: lá ela deixa de aparecer
  para   TEXT,                 -- onde ela aparece; vazio = foi respondida de novo no lugar certo
  desde  INTEGER NOT NULL,     -- o que hermes_runs sabia dela (ele guarda 7 dias)
  texto  TEXT NOT NULL,
  linhas TEXT NOT NULL DEFAULT '[]', -- JSON: a fala e a resposta como o Hermes gravou
  em     INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS porta_levadas_de ON porta_levadas (de);
CREATE INDEX IF NOT EXISTS porta_levadas_para ON porta_levadas (para);
CREATE TABLE IF NOT EXISTS porta_avisos ( -- o que a Rami precisa saber em cada conversa; vai junto da próxima mensagem dela, uma vez
  run_id TEXT NOT NULL,
  conv   TEXT NOT NULL,
  texto  TEXT NOT NULL,
  em     INTEGER NOT NULL,
  dito   TEXT,                 -- a execução que levou o aviso
  PRIMARY KEY (run_id, conv)
);
ALTER TABLE hermes_runs ADD COLUMN trecho TEXT; -- começo e fim da resposta, o que o carteiro lê
