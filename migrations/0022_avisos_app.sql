-- Avisos do próprio app no celular (VR que acaba antes da recarga, lembrete na hora), que não vêm de uma conversa.
-- id diz o fato avisado (vr-<início do ciclo>, lem-<lembrete>-<hora>): o mesmo não avisa duas vezes. Só acrescenta: a versão anterior funciona com este banco.
CREATE TABLE IF NOT EXISTS avisos_app (
  id TEXT PRIMARY KEY,
  em INTEGER NOT NULL,
  titulo TEXT NOT NULL,
  texto TEXT NOT NULL,
  abrir TEXT NOT NULL DEFAULT '',
  ate INTEGER NOT NULL -- depois disto já não adianta entregar
);
CREATE INDEX IF NOT EXISTS avisos_app_em ON avisos_app (em);
